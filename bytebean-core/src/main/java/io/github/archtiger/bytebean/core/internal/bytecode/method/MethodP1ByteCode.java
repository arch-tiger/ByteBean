package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code MethodInvoker.invoke1(int, Object, Object)} 的字节码实现，处理 1 参数方法。
 * <p>
 * 两种模式：
 * <ul>
 *   <li><b>公开入口模式</b>：接收 Object 实例与 Object 参数，方法体内先 checkcast 实例到 slot 4，
 *       分支内对参数 unboxOrCast。
 *   <li><b>叶子模式</b>：由 MethodSharding 的 router 调用，实例已在 slot 2 强转为 TargetClass，
 *       参数仍为 slot 3 的 Object，分支内只做参数 unboxOrCast，不再 checkcast 实例。
 *       此时方法签名为 {@code leaf(int, TargetClass, Object)}。
 * </ul>
 * 参数适配外提与按类型段拆分均以 {@link ShardingSupport#measure} 的实测字节数择优。
 */
final class MethodP1ByteCode implements MethodBodyWriter {

    private final Class<?> targetClass;

    /**
     * 本分片首个声明类局部索引；非分片的整桶为 1 参桶首索引。
     */
    private final int low;

    /**
     * 本分片内 1 参数方法列表，按参数类型已排序。
     */
    private final List<MethodIdentify> methodIdentifyList;

    /**
     * true 表示 slot 2 已是目标类型（router 传入），跳过 checkcast；参数仍为 slot 3 的 Object。
     */
    private final boolean targetInstanceAtSlot2;

    public MethodP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList) {
        this(targetClass, low, methodIdentifyList, false);
    }

    public MethodP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList,
                            boolean targetInstanceAtSlot2) {
        this.targetClass = targetClass;
        this.low = low;
        this.methodIdentifyList = methodIdentifyList;
        this.targetInstanceAtSlot2 = targetInstanceAtSlot2;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        if (MethodByteCode.writeEmptyOrSingle(e, methodIdentifyList, sole -> writeSingle(e, sole, sole.index()))) {
            return;
        }

        int instanceSlot = e.castInstanceIfNeeded(2, 4, targetClass, targetInstanceAtSlot2);
        int adaptedSlot = targetInstanceAtSlot2 ? 4 : 5;
        boolean voidLeaf = targetInstanceAtSlot2 && allVoid(methodIdentifyList);
        Class<?> commonParamType = commonParamType(methodIdentifyList);
        List<ParamRun> runs = splitParamRuns();

        MethodBodyWriter best = uniformBody(instanceSlot, adaptedSlot, commonParamType, voidLeaf, false);
        if (commonParamType != null) {
            best = smaller(best, uniformBody(instanceSlot, adaptedSlot, commonParamType, voidLeaf, true));
        }
        if (runs.size() > 1) {
            best = smaller(best, paramRunsBody(runs, instanceSlot, adaptedSlot, voidLeaf));
        }
        best.write(e);
    }

    private static MethodBodyWriter smaller(MethodBodyWriter a, MethodBodyWriter b) {
        return ShardingSupport.measure(a) <= ShardingSupport.measure(b) ? a : b;
    }

    /**
     * 参数类型相同的连续方法段。
     */
    private record ParamRun(int low, int high, int from, int to, Class<?> paramType) {
        int size() {
            return to - from;
        }
    }

    private List<ParamRun> splitParamRuns() {
        List<ParamRun> runs = new ArrayList<>();
        int from = 0;
        Class<?> current = methodIdentifyList.get(0).access().method().getParameterTypes()[0];
        for (int i = 1; i <= methodIdentifyList.size(); i++) {
            Class<?> type = i < methodIdentifyList.size()
                    ? methodIdentifyList.get(i).access().method().getParameterTypes()[0] : null;
            if (type != current) {
                runs.add(new ParamRun(methodIdentifyList.get(from).index(),
                        methodIdentifyList.get(i - 1).index(), from, i, current));
                from = i;
                current = type;
            }
        }
        return runs;
    }

    /**
     * 整片统一分派：hoist 为 true 时在 [low, high] 守卫内适配一次参数。
     */
    private MethodBodyWriter uniformBody(int instanceSlot, int adaptedSlot, Class<?> commonParamType,
                                         boolean voidLeaf, boolean hoist) {
        return e -> {
            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = ShardingSupport.newLabels(e, methodIdentifyList.size());
            ByteCodeLabel guardLabel = hoist ? e.newLabel() : defaultLabel;
            if (hoist) {
                emitRangeGuard(e, low, low + methodIdentifyList.size() - 1, guardLabel);
                e.load(3, Object.class);
                e.unboxOrCast(commonParamType);
                e.store(adaptedSlot, commonParamType);
            }

            e.load(1, int.class);
            e.tableSwitch(low, low + methodIdentifyList.size() - 1, defaultLabel, labels);

            for (int i = 0; i < methodIdentifyList.size(); i++) {
                Method method = methodIdentifyList.get(i).access().method();
                e.mark(labels[i]);
                e.load(instanceSlot, targetClass);
                if (hoist) {
                    e.load(adaptedSlot, commonParamType);
                } else {
                    e.load(3, Object.class);
                    e.unboxOrCast(method.getParameterTypes()[0]);
                }
                e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
                writeReturn(e, method, voidLeaf);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            if (hoist) {
                e.mark(guardLabel);
                e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            }
        };
    }

    /**
     * 按参数类型段分别分派：逐段实测决定是否外提参数适配，
     * 保证索引校验先于参数适配；每段独立 tableswitch 使 adaptedSlot 在帧合并时类型确定。
     */
    private MethodBodyWriter paramRunsBody(List<ParamRun> runs, int instanceSlot, int adaptedSlot, boolean voidLeaf) {
        return e -> {
            ByteCodeLabel defaultLabel = e.newLabel();
            boolean[] hoists = new boolean[runs.size()];
            for (int r = 0; r < runs.size(); r++) {
                ParamRun run = runs.get(r);
                hoists[r] = ShardingSupport.measure(runBody(run, true, e.newLabel(), defaultLabel,
                        instanceSlot, adaptedSlot, voidLeaf))
                        < ShardingSupport.measure(runBody(run, false, e.newLabel(), defaultLabel,
                        instanceSlot, adaptedSlot, voidLeaf));
            }

            ByteCodeLabel entryLabel = null;
            for (int r = 0; r < runs.size(); r++) {
                ParamRun run = runs.get(r);
                ByteCodeLabel nextEntry = r + 1 < runs.size() ? e.newLabel() : defaultLabel;
                if (entryLabel != null) {
                    e.mark(entryLabel);
                }
                runBody(run, hoists[r], nextEntry, defaultLabel, instanceSlot, adaptedSlot, voidLeaf).write(e);
                entryLabel = nextEntry;
            }
            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        };
    }

    private MethodBodyWriter runBody(ParamRun run, boolean hoist, ByteCodeLabel nextEntry,
                                     ByteCodeLabel defaultLabel, int instanceSlot, int adaptedSlot, boolean voidLeaf) {
        return e -> {
            if (hoist) {
                emitRangeGuard(e, run.low(), run.high(), nextEntry);
                e.load(3, Object.class);
                e.unboxOrCast(run.paramType());
                e.store(adaptedSlot, run.paramType());
            }

            ByteCodeLabel[] labels = ShardingSupport.newLabels(e, run.size());
            e.load(1, int.class);
            e.tableSwitch(run.low(), run.high(), defaultLabel, labels);

            for (int i = 0; i < run.size(); i++) {
                Method method = methodIdentifyList.get(run.from() + i).access().method();
                e.mark(labels[i]);
                e.load(instanceSlot, targetClass);
                if (hoist) {
                    e.load(adaptedSlot, run.paramType());
                } else {
                    e.load(3, Object.class);
                    e.unboxOrCast(run.paramType());
                }
                e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
                writeReturn(e, method, voidLeaf);
            }
        };
    }

    private static void emitRangeGuard(ByteCodeEmitter e, int low, int high, ByteCodeLabel outOfRange) {
        e.load(1, int.class);
        e.pushInt(low);
        e.ifIntLessThan(outOfRange);
        e.load(1, int.class);
        e.pushInt(high);
        e.ifIntGreaterThan(outOfRange);
    }

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole, int expectedIndex) {
        Method method = sole.access().method();
        Class<?> paramType = method.getParameterTypes()[0];
        int instanceSlot = e.castInstanceIfNeeded(2, 4, targetClass, targetInstanceAtSlot2);
        ByteCodeLabel invalidLabel = ShardingSupport.emitSingleIndexCheck(e, expectedIndex);

        e.load(instanceSlot, targetClass);
        e.load(3, Object.class);
        e.unboxOrCast(paramType);
        e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
        writeReturn(e, method, targetInstanceAtSlot2 && method.getReturnType() == void.class);

        e.mark(invalidLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }

    private static void writeReturn(ByteCodeEmitter e, Method method, boolean voidLeaf) {
        if (voidLeaf) {
            e.returnValue(void.class);
            return;
        }
        e.returnBoxed(method.getReturnType());
    }

    private static Class<?> commonParamType(List<MethodIdentify> methods) {
        Class<?> first = methods.get(0).access().method().getParameterTypes()[0];
        for (int i = 1; i < methods.size(); i++) {
            if (methods.get(i).access().method().getParameterTypes()[0] != first) {
                return null;
            }
        }
        return first;
    }

    private static boolean allVoid(List<MethodIdentify> methods) {
        for (MethodIdentify id : methods) {
            if (id.access().method().getReturnType() != void.class) {
                return false;
            }
        }
        return true;
    }
}
