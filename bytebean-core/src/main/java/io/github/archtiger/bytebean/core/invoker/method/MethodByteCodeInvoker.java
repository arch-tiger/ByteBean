package io.github.archtiger.bytebean.core.invoker.method;

import io.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 基于字节码生成实现的方法访问器，通过 {@link MethodByteCodeInvokerGenerator} 获取生成类并委托。
 * 只处理目标类自身声明的方法。生成失败时 {@link #of(Class)} 返回 null，上层应回退到 MethodHandle 路径。
 * <p>
 * 入口归属校验与入口序号换算在本类完成：构造时按与生成器同源的局部方法列表算出各入口的合法索引区间
 * （返回类型特化用映射表），委托前校验局部索引并换算成入口内连续的 {@code 0..k-1}；
 * 生成方法只按该序号分派，其 default 分支仅作不可达兜底。
 * 参数适配阶段的 ClassCastException 在调用点直接转 IAE，避免热路径 lambda 包装。
 */
public final class MethodByteCodeInvoker implements MethodInvoker {

    /**
     * 访问器实例缓存，按目标 Class 索引。Caffeine 弱键弱值，失败以空 Holder 缓存。
     */
    private static final Cache<Class<?>, Holder<MethodByteCodeInvoker>> INVOKER_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 八种基本类型的顺序，与生成器一致，供特化入口元数据按序寻址
     */
    private static final Class<?>[] PRIMITIVE_TYPES = {
            int.class, long.class, float.class, double.class,
            boolean.class, byte.class, short.class, char.class
    };

    private final MethodInvoker methodInvoker;

    /**
     * 局部方法总数 N，通用 invoke 接受 [0, N)
     */
    private final int methodCount;

    /**
     * 定长入口的局部索引区间 [lo, hi]，空桶用 lo > hi 表示；下标 0~5 对应 0~5 参
     */
    private final int[][] fixedRanges;

    /**
     * 单参特化入口的参数类型段 [lo, hi]，无命中用 lo > hi 表示；下标对应 PRIMITIVE_TYPES
     */
    private final int[][] primitiveParamRanges;

    /**
     * 返回类型特化的局部索引 → 入口序号映射，未命中为 -1；下标对应 PRIMITIVE_TYPES
     */
    private final int[][] primitiveReturnMaps;

    private MethodByteCodeInvoker(MethodInvoker methodInvoker, MethodGroup group) {
        this.methodInvoker = methodInvoker;
        final List<MethodIdentify> allMethods = group.methodAllList();
        this.methodCount = allMethods.size();

        final List<List<MethodIdentify>> buckets = List.of(
                group.method0List(), group.method1List(), group.method2List(),
                group.method3List(), group.method4List(), group.method5List());
        this.fixedRanges = new int[buckets.size()][2];
        for (int i = 0; i < buckets.size(); i++) {
            List<MethodIdentify> bucket = buckets.get(i);
            fixedRanges[i][0] = bucket.isEmpty() ? 1 : bucket.get(0).index();
            fixedRanges[i][1] = bucket.isEmpty() ? 0 : bucket.get(bucket.size() - 1).index();
        }

        this.primitiveParamRanges = new int[PRIMITIVE_TYPES.length][2];
        for (int t = 0; t < PRIMITIVE_TYPES.length; t++) {
            int low = -1;
            int high = -1;
            for (MethodIdentify identify : group.method1List()) {
                if (identify.access().method().getParameterTypes()[0] == PRIMITIVE_TYPES[t]) {
                    if (low < 0) {
                        low = identify.index();
                    }
                    high = identify.index();
                }
            }
            primitiveParamRanges[t][0] = low < 0 ? 1 : low;
            primitiveParamRanges[t][1] = low < 0 ? 0 : high;
        }

        this.primitiveReturnMaps = new int[PRIMITIVE_TYPES.length][];
        for (int t = 0; t < PRIMITIVE_TYPES.length; t++) {
            int[] mapping = new int[methodCount];
            Arrays.fill(mapping, -1);
            int ordinal = 0;
            for (MethodIdentify identify : allMethods) {
                if (identify.access().method().getReturnType() == PRIMITIVE_TYPES[t]) {
                    mapping[identify.index()] = ordinal++;
                }
            }
            primitiveReturnMaps[t] = mapping;
        }
    }

    /**
     * 返回目标声明类的方法访问器，缓存有效期内同一 Class 复用同一实例。
     *
     * @param targetClass 声明类，仅处理其自身声明的方法
     * @return 方法访问器；无法生成时为 null
     */
    @Nullable
    public static MethodByteCodeInvoker of(Class<?> targetClass) {
        return INVOKER_CACHE.get(targetClass, MethodByteCodeInvoker::create).value();
    }

    /**
     * 生成并实例化目标类的方法访问器。
     *
     * @param targetClass 声明类
     * @return 访问器 Holder；生成失败时为空 Holder
     */
    private static Holder<MethodByteCodeInvoker> create(Class<?> targetClass) {
        final ByteCodeGenerateResult<Class<? extends MethodInvoker>> generateResult =
                MethodByteCodeInvokerGenerator.generateClass(targetClass);
        if (!generateResult.ok()) {
            return Holder.empty();
        }
        try {
            final Class<? extends MethodInvoker> invokerClass = generateResult.invokerClass();
            final MethodInvoker methodInvoker = Objects.requireNonNull(invokerClass).getDeclaredConstructor().newInstance();
            // 与生成器同源：过滤出目标类自身声明的方法，局部索引即该分组下标
            final MethodGroup group = MethodGroup.of(targetClass).filterDeclared(targetClass);
            return Holder.of(new MethodByteCodeInvoker(methodInvoker, group));
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    // 校验局部索引落在 [low, high]，并换算成入口内连续序号
    private static int toEntryIndex(int index, int low, int high) {
        if (index < low || index > high) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
        }
        return index - low;
    }

    // 返回类型特化：映射表未命中即该索引不属于本入口
    private int checkReturnType(int index, int typeOrdinal) {
        final int[] mapping = primitiveReturnMaps[typeOrdinal];
        if (index < 0 || index >= mapping.length || mapping[index] < 0) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
        }
        return mapping[index];
    }

    /**
     * 把生成字节码的 CHECKCAST 失败转成公开契约约定的参数 / 返回类型不符异常。
     *
     * @param cause 生成类抛出的类型转换异常
     * @return 对外抛出的异常
     */
    private static IllegalArgumentException typeMismatch(ClassCastException cause) {
        return new IllegalArgumentException("Method argument or return type mismatch: " + cause.getMessage(), cause);
    }

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        final int entryIndex = toEntryIndex(index, 0, methodCount - 1);
        try {
            return methodInvoker.invoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke(int index, Object instance) {
        final int entryIndex = toEntryIndex(index, fixedRanges[0][0], fixedRanges[0][1]);
        try {
            return methodInvoker.invoke(entryIndex, instance);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg1) {
        final int entryIndex = toEntryIndex(index, fixedRanges[1][0], fixedRanges[1][1]);
        try {
            return methodInvoker.invoke1(entryIndex, instance, arg1);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg1, Object arg2) {
        final int entryIndex = toEntryIndex(index, fixedRanges[2][0], fixedRanges[2][1]);
        try {
            return methodInvoker.invoke2(entryIndex, instance, arg1, arg2);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg1, Object arg2, Object arg3) {
        final int entryIndex = toEntryIndex(index, fixedRanges[3][0], fixedRanges[3][1]);
        try {
            return methodInvoker.invoke3(entryIndex, instance, arg1, arg2, arg3);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4) {
        final int entryIndex = toEntryIndex(index, fixedRanges[4][0], fixedRanges[4][1]);
        try {
            return methodInvoker.invoke4(entryIndex, instance, arg1, arg2, arg3, arg4);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
        final int entryIndex = toEntryIndex(index, fixedRanges[5][0], fixedRanges[5][1]);
        try {
            return methodInvoker.invoke5(entryIndex, instance, arg1, arg2, arg3, arg4, arg5);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public int intInvoke(int index, Object instance, Object... arguments) {
        final int entryIndex = checkReturnType(index, 0);
        try {
            return methodInvoker.intInvoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public long longInvoke(int index, Object instance, Object... arguments) {
        final int entryIndex = checkReturnType(index, 1);
        try {
            return methodInvoker.longInvoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... arguments) {
        final int entryIndex = checkReturnType(index, 2);
        try {
            return methodInvoker.floatInvoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... arguments) {
        final int entryIndex = checkReturnType(index, 3);
        try {
            return methodInvoker.doubleInvoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... arguments) {
        final int entryIndex = checkReturnType(index, 4);
        try {
            return methodInvoker.booleanInvoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... arguments) {
        final int entryIndex = checkReturnType(index, 5);
        try {
            return methodInvoker.byteInvoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... arguments) {
        final int entryIndex = checkReturnType(index, 6);
        try {
            return methodInvoker.shortInvoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public char charInvoke(int index, Object instance, Object... arguments) {
        final int entryIndex = checkReturnType(index, 7);
        try {
            return methodInvoker.charInvoke(entryIndex, instance, arguments);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg) {
        final int entryIndex = toEntryIndex(index, primitiveParamRanges[0][0], primitiveParamRanges[0][1]);
        try {
            return methodInvoker.invokeInt1(entryIndex, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg) {
        final int entryIndex = toEntryIndex(index, primitiveParamRanges[1][0], primitiveParamRanges[1][1]);
        try {
            return methodInvoker.invokeLong1(entryIndex, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg) {
        final int entryIndex = toEntryIndex(index, primitiveParamRanges[2][0], primitiveParamRanges[2][1]);
        try {
            return methodInvoker.invokeFloat1(entryIndex, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg) {
        final int entryIndex = toEntryIndex(index, primitiveParamRanges[3][0], primitiveParamRanges[3][1]);
        try {
            return methodInvoker.invokeDouble1(entryIndex, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg) {
        final int entryIndex = toEntryIndex(index, primitiveParamRanges[4][0], primitiveParamRanges[4][1]);
        try {
            return methodInvoker.invokeBoolean1(entryIndex, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg) {
        final int entryIndex = toEntryIndex(index, primitiveParamRanges[5][0], primitiveParamRanges[5][1]);
        try {
            return methodInvoker.invokeByte1(entryIndex, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg) {
        final int entryIndex = toEntryIndex(index, primitiveParamRanges[6][0], primitiveParamRanges[6][1]);
        try {
            return methodInvoker.invokeShort1(entryIndex, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg) {
        final int entryIndex = toEntryIndex(index, primitiveParamRanges[7][0], primitiveParamRanges[7][1]);
        try {
            return methodInvoker.invokeChar1(entryIndex, instance, arg);
        } catch (ClassCastException e) {
            throw typeMismatch(e);
        }
    }
}
