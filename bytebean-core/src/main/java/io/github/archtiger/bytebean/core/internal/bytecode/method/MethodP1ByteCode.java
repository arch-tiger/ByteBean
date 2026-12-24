package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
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
 */
final class MethodP1ByteCode implements MethodBodyWriter {

    /** 目标类。 */
    private final Class<?> targetClass;

    /** 本分片首个声明类局部索引；非分片的整桶为 1 参桶首索引。 */
    private final int low;

    /** 本分片内 1 参数方法列表，按参数类型已排序。 */
    private final List<MethodIdentify> methodIdentifyList;

    /** true 表示叶子模式：实例已经由 router 强转为 TargetClass 放在 slot 2；参数仍为 slot 3 的 Object。 */
    private final boolean adaptedMode;

    public MethodP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList) {
        this(targetClass, low, methodIdentifyList, false);
    }

    public MethodP1ByteCode(Class<?> targetClass, int low, List<MethodIdentify> methodIdentifyList,
                            boolean adaptedMode) {
        this.targetClass = targetClass;
        this.low = low;
        this.methodIdentifyList = methodIdentifyList;
        this.adaptedMode = adaptedMode;
    }

    /** tableswitch 指令头与对齐的最坏字节开销。 */
    private static final int TABLE_SWITCH_HEADER_BYTES = 19;

    @Override
    public void write(ByteCodeEmitter e) {
        if (methodIdentifyList.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

        // N=1 直接路径：跳过 tableswitch，仅比较唯一合法索引
        if (methodIdentifyList.size() == 1) {
            MethodIdentify sole = methodIdentifyList.get(0);
            writeSingle(e, sole, sole.index());
            return;
        }

        ByteCodeLabel defaultLabel = e.newLabel();
        int instanceSlot = 2;
        if (!adaptedMode) {
            // 公开入口：checkcast 实例到 slot 4，参数保持在 slot 3
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
            instanceSlot = 4;
        }

        boolean voidLeaf = adaptedMode && allVoid(methodIdentifyList);
        int adaptedSlot = adaptedMode ? 4 : 5;

        List<ParamRun> runs = splitParamRuns();
        if (runs.size() > 1 && shouldHoistRuns(runs, adaptedSlot)) {
            writeParamRuns(e, runs, defaultLabel, instanceSlot, adaptedSlot, voidLeaf);
            return;
        }
        writeUniform(e, defaultLabel, instanceSlot, adaptedSlot, voidLeaf);
    }

    /** 参数类型相同的连续方法段。 */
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

    /** 仅当按类型段分块外提的真实估算字节低于整片统一写法时启用；tableswitch 表项数两路径相同。 */
    private static boolean shouldHoistRuns(List<ParamRun> runs, int adaptedSlot) {
        int oldBytes = TABLE_SWITCH_HEADER_BYTES;
        int newBytes = runs.size() * TABLE_SWITCH_HEADER_BYTES;
        for (ParamRun run : runs) {
            int perCase = 1 + unboxOrCastBytes(run.paramType());
            oldBytes += run.size() * perCase;
            newBytes += shouldHoistRun(run, adaptedSlot)
                    ? rangeGuardBytes(run) + perCase + varInsnBytes(adaptedSlot)
                    : run.size() * perCase;
        }
        return newBytes < oldBytes;
    }

    private static boolean shouldHoistRun(ParamRun run, int adaptedSlot) {
        int perCase = 1 + unboxOrCastBytes(run.paramType());
        return run.size() * perCase > rangeGuardBytes(run) + perCase + varInsnBytes(adaptedSlot);
    }

    private static int rangeGuardBytes(ParamRun run) {
        return (1 + pushIntBytes(run.low()) + 3) + (1 + pushIntBytes(run.high()) + 3);
    }

    /**
     * 按参数类型段分别分派：可外提段先用区间守卫确认索引合法再做一次参数适配，
     * 保证索引校验先于参数适配；每段独立 tableswitch 使 adaptedSlot 在帧合并时类型确定。
     */
    private void writeParamRuns(ByteCodeEmitter e, List<ParamRun> runs, ByteCodeLabel defaultLabel,
                                int instanceSlot, int adaptedSlot, boolean voidLeaf) {
        ByteCodeLabel entryLabel = null;
        for (int r = 0; r < runs.size(); r++) {
            ParamRun run = runs.get(r);
            ByteCodeLabel nextEntry = r + 1 < runs.size() ? e.newLabel() : defaultLabel;
            if (entryLabel != null) {
                e.mark(entryLabel);
            }
            boolean hoist = shouldHoistRun(run, adaptedSlot);
            if (hoist) {
                e.load(1, int.class);
                e.pushInt(run.low());
                e.ifIntLessThan(nextEntry);
                e.load(1, int.class);
                e.pushInt(run.high());
                e.ifIntGreaterThan(nextEntry);

                e.load(3, Object.class);
                e.unboxOrCast(run.paramType());
                e.store(adaptedSlot, run.paramType());
            }

            ByteCodeLabel[] labels = new ByteCodeLabel[run.size()];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = e.newLabel();
            }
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
            entryLabel = nextEntry;
        }
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }

    /** 整片统一分派：相同参数类型且外提收益为正时在 [low, high] 守卫内适配一次。 */
    private void writeUniform(ByteCodeEmitter e, ByteCodeLabel defaultLabel,
                              int instanceSlot, int adaptedSlot, boolean voidLeaf) {
        ByteCodeLabel[] labels = new ByteCodeLabel[methodIdentifyList.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = e.newLabel();
        }

        Class<?> commonParamType = commonParamType(methodIdentifyList);
        boolean hoistParam = commonParamType != null
                && shouldHoistParam(adaptedMode, methodIdentifyList.size(), low, commonParamType);

        ByteCodeLabel guardLabel = hoistParam ? e.newLabel() : defaultLabel;
        if (hoistParam) {
            int high = low + methodIdentifyList.size() - 1;
            e.load(1, int.class);
            e.pushInt(low);
            e.ifIntLessThan(guardLabel);
            e.load(1, int.class);
            e.pushInt(high);
            e.ifIntGreaterThan(guardLabel);

            e.load(instanceSlot, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(commonParamType);
            e.store(adaptedSlot, commonParamType);
        }

        e.load(1, int.class);
        e.tableSwitch(low, low + methodIdentifyList.size() - 1, defaultLabel, labels);

        for (int i = 0; i < methodIdentifyList.size(); i++) {
            Method method = methodIdentifyList.get(i).access().method();
            e.mark(labels[i]);

            if (hoistParam) {
                e.load(instanceSlot, targetClass);
                e.load(adaptedSlot, commonParamType);
            } else {
                Class<?> paramType = method.getParameterTypes()[0];
                e.load(instanceSlot, targetClass);
                e.load(3, Object.class);
                e.unboxOrCast(paramType);
            }

            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
            writeReturn(e, method, voidLeaf);
        }

        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);

        if (hoistParam) {
            e.mark(guardLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        }
    }

    private void writeSingle(ByteCodeEmitter e, MethodIdentify sole, int expectedIndex) {
        Method method = sole.access().method();
        Class<?> paramType = method.getParameterTypes()[0];
        if (adaptedMode) {
            ByteCodeLabel invalidLabel = e.newLabel();
            e.load(1, int.class);
            e.pushInt(expectedIndex);
            e.ifIntNotEqual(invalidLabel);

            e.load(2, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(paramType);
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
            writeReturn(e, method, method.getReturnType() == void.class);

            e.mark(invalidLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        } else {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);

            ByteCodeLabel invalidLabel = e.newLabel();
            e.load(1, int.class);
            e.pushInt(expectedIndex);
            e.ifIntNotEqual(invalidLabel);

            e.load(4, targetClass);
            e.load(3, Object.class);
            e.unboxOrCast(paramType);
            e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
            writeReturn(e, method, false);

            e.mark(invalidLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        }
    }

    private static void writeReturn(ByteCodeEmitter e, Method method, boolean voidLeaf) {
        if (voidLeaf) {
            e.returnValue(void.class);
            return;
        }
        if (method.getReturnType() == void.class) {
            e.pushNull();
        } else {
            e.box(method.getReturnType());
        }
        e.returnValue(Object.class);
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

    private static boolean shouldHoistParam(boolean adaptedMode, int size, int low, Class<?> paramType) {
        int high = low + size - 1;
        int guardCost = (1 + pushIntBytes(low) + 3) + (1 + pushIntBytes(high) + 3) + 8;
        int instanceSlot = adaptedMode ? 2 : 4;
        int adaptedSlot = adaptedMode ? 4 : 5;
        int castCost = unboxOrCastBytes(paramType);
        int oldPerCase = varInsnBytes(instanceSlot) + 1 + castCost;
        int newPerCase = varInsnBytes(instanceSlot) + varInsnBytes(adaptedSlot);
        int adaptCost = varInsnBytes(instanceSlot) + 1 + castCost + varInsnBytes(adaptedSlot);
        return size * (oldPerCase - newPerCase) > guardCost + adaptCost;
    }

    private static int pushIntBytes(int value) {
        if (value >= -1 && value <= 5) {
            return 1;
        }
        if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE) {
            return 2;
        }
        return 3;
    }

    private static int unboxOrCastBytes(Class<?> type) {
        if (type.isPrimitive()) {
            return 6;
        }
        return type == Object.class ? 0 : 3;
    }

    private static int varInsnBytes(int slot) {
        if (slot > 255) {
            return 4;
        }
        return slot <= 3 ? 1 : 2;
    }
}
