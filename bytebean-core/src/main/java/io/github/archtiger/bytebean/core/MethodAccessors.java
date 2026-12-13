package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodInvoker;
import io.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.lang.reflect.Method;
import java.util.*;

/**
 * 方法访问器集合，聚合目标类及其继承链上的全部可访问方法，
 * 维护统一索引空间并委托给对应声明类的 {@link MethodInvoker} 执行调用。
 * <p>
 * 调用方传入继承链统一索引，基础 invoker 只接受声明类内局部索引；
 * 本类在转发前完成「统一索引 → 声明类 + 局部索引」的转换。
 * 统一索引按声明类分组（子类在前），当前类方法占前缀段且局部索引与统一索引相同，
 * 可直接转发当前类 invoker；其余索引经 {@link Method} 键映射的局部索引转发。
 * <p>
 * 不可变：全部字段为 final，可安全跨线程共享。
 * 使用 Caffeine 弱引用缓存，目标 Class 被卸载时自动清除。
 *
 * @author archtiger
 */
public final class MethodAccessors implements MethodInvoker {

    /**
     * 全局缓存，按目标 Class 索引。Caffeine 弱引用，目标 Class 被卸载时自动清除。
     */
    private static final Cache<Class<?>, Holder<MethodAccessors>> METHOD_ACCESSORS_CACHE =
            Caffeine.newBuilder()
                    .weakKeys()
                    .weakValues()
                    .build();

    /**
     * 按声明类路由的基础访问器数组，同一声明类的方法共享同一个 invoker 实例。
     */
    private final MethodInvoker[] methodInvokers;

    /** 声明方法总数，等于 methodInvokers.length，缓存以避免每次 arraylength。 */
    private final int totalCount;

    /**
     * 当前类（primary 段）专用 invoker。
     * 构造时按实际类型分别存进 primaryByteCode（99% 情况）或 primaryHandle（回退），
     * hot path 用具体类而非接口调用，JIT 可生成 invokespecial 跳过虚表查找。
     * 两个字段必有一个非 null，由 primaryIsByteCode 标志位指示。
     */
    private final MethodByteCodeInvoker primaryByteCode;
    private final MethodHandleInvoker primaryHandle;

    /** primary invoker 是否为字节码实现；JIT 对 final 字段常量传播后折叠分支。 */
    private final boolean primaryIsByteCode;

    /**
     * 当前类声明的方法数，即统一索引前缀段长度。
     */
    private final int primaryCount;

    /**
     * 所有方法均来自当前类（primaryCount == totalCount），isPrimaryIndex 恒返回 true。
     * 无继承的常规业务类命中此路径，JIT 常量传播后短路条件消失，直接走 primary 分支。
     */
    private final boolean primaryFastPath;

    /**
     * 当前类无任何方法（primaryCount == 0），全靠父类，isPrimaryIndex 恒返回 false。
     */
    private final boolean inheritedOnly;

    /**
     * 统一索引对应的声明类内局部索引数组。
     */
    private final int[] localIndexes;

    /**
     * 反射方法对象到统一索引的精确映射，键为 Method.equals 语义。
     */
    private final Map<Method, Integer> methodIndexes;

    /**
     * 私有构造器，由 {@link #of(Class)} 工厂方法调用。
     *
     * @param methodInvokers 按声明类路由的基础访问器数组
     * @param primaryCount   当前类声明的方法数
     * @param localIndexes   声明类内局部索引数组
     * @param methodIndexes  反射方法对象到统一索引的映射
     */
    private MethodAccessors(MethodInvoker[] methodInvokers,
                            int primaryCount,
                            int[] localIndexes,
                            Map<Method, Integer> methodIndexes) {
        this.methodInvokers = methodInvokers;
        this.totalCount = methodInvokers.length;

        // primary invoker 按具体类型分别存储，hot path 走 invokespecial
        final MethodInvoker rawPrimary = methodInvokers[0];
        if (rawPrimary instanceof MethodByteCodeInvoker) {
            this.primaryByteCode = (MethodByteCodeInvoker) rawPrimary;
            this.primaryHandle = null;
            this.primaryIsByteCode = true;
        } else {
            this.primaryByteCode = null;
            this.primaryHandle = (MethodHandleInvoker) rawPrimary;
            this.primaryIsByteCode = false;
        }

        this.primaryCount = primaryCount;
        this.primaryFastPath = primaryCount == this.totalCount;
        this.inheritedOnly = primaryCount == 0;
        this.localIndexes = localIndexes;
        this.methodIndexes = methodIndexes;
    }

    /**
     * 为目标类创建 MethodAccessors 实例（有缓存）。
     *
     * @param targetClass 目标类，不能为 null
     * @return MethodAccessors 实例；无可用方法时返回空 Holder（Holder.empty()）
     */
    public static Holder<MethodAccessors> of(Class<?> targetClass) {
        return METHOD_ACCESSORS_CACHE.get(targetClass, k -> {
            final MethodGroup methodGroup = MethodGroup.of(targetClass);
            if (!methodGroup.ok()) {
                return Holder.empty();
            }
            final int methodCount = methodGroup.methodAllList().size();

            int primaryCount = 0;
            for (MethodIdentify identify : methodGroup.methodAllList()) {
                if (identify.access().method().getDeclaringClass() != targetClass) {
                    break;
                }
                primaryCount++;
            }
            final MethodInvoker[] methodInvokers = new MethodInvoker[methodCount];
            final int[] localIndexes = new int[methodCount];
            final Map<Method, Integer> methodIndexes = new LinkedHashMap<>(methodCount);

            final Map<Class<?>, MethodInvoker> invokerCache = new LinkedHashMap<>();
            final Map<Class<?>, Map<Method, Integer>> localIndexCache = new LinkedHashMap<>();

            for (int i = 0; i < methodCount; i++) {
                final MethodAccessMeta access = methodGroup.methodAllList().get(i).access();
                final Method method = access.method();
                final Class<?> declaringClass = method.getDeclaringClass();

                final MethodInvoker invoker = invokerCache.computeIfAbsent(declaringClass, MethodAccessors::invokerFor);
                final Map<Method, Integer> localIndexMap = localIndexCache.computeIfAbsent(
                        declaringClass, MethodAccessors::createLocalIndexMap);

                final Integer localIndex = localIndexMap.get(method);
                if (localIndex == null) {
                    throw new IllegalStateException("Method not found in declared group: " + method);
                }

                methodInvokers[i] = invoker;
                localIndexes[i] = localIndex;
                methodIndexes.put(method, i);
            }

            return Holder.of(new MethodAccessors(methodInvokers, primaryCount,
                    localIndexes, Collections.unmodifiableMap(methodIndexes)));
        });
    }

    // 按 Method 对象为键建立声明类的局部索引映射
    private static Map<Method, Integer> createLocalIndexMap(Class<?> declaringClass) {
        Map<Method, Integer> localIndexMap = new LinkedHashMap<>();
        for (MethodIdentify identify : MethodGroup.of(declaringClass).filterDeclared(declaringClass).methodAllList()) {
            localIndexMap.put(identify.access().method(), identify.index());
        }
        return localIndexMap;
    }

    // 优先字节码，失败回退 MethodHandle
    private static MethodInvoker invokerFor(Class<?> declaringClass) {
        MethodByteCodeInvoker byteCodeInvoker = MethodByteCodeInvoker.of(declaringClass);
        return Objects.requireNonNullElseGet(byteCodeInvoker, () -> MethodHandleInvoker.of(declaringClass));
    }

    // 上界检查保护自身路由数组访问；totalCount 缓存避免每次 arraylength；
    // primaryFastPath / inheritedOnly 由构造期算好，JIT 常量传播后短路条件消失
    private boolean isPrimaryIndex(int index) {
        if (index >= totalCount) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
        }
        if (primaryFastPath) {
            return true;
        }
        if (inheritedOnly) {
            return false;
        }
        return index < primaryCount;
    }

    /**
     * 按方法名与参数类型精确匹配统一索引。
     *
     * @param methodName 方法名，非 null
     * @param paramTypes 参数类型列表，非 null，按声明顺序精确匹配
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException methodName 或 paramTypes 为 null
     */
    public int indexOfNameAndParams(String methodName, Class<?>... paramTypes) {
        Objects.requireNonNull(methodName, "methodName must not be null");
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");

        for (Map.Entry<Method, Integer> entry : methodIndexes.entrySet()) {
            final Method method = entry.getKey();
            final Integer index = entry.getValue();
            if (method.getName().equals(methodName) && Arrays.equals(paramTypes, method.getParameterTypes())) {
                return index;
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按方法名、返回类型与参数类型精确匹配统一索引。
     *
     * @param methodName 方法名，非 null
     * @param returnType 返回类型，非 null，按 Class 引用相等判定
     * @param paramTypes 参数类型列表，非 null，按声明顺序精确匹配
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException methodName、returnType 或 paramTypes 为 null
     */
    public int indexOfNameAndReturnType(String methodName, Class<?> returnType, Class<?>... paramTypes) {
        Objects.requireNonNull(methodName, "methodName must not be null");
        Objects.requireNonNull(returnType, "returnType must not be null");
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");

        for (Map.Entry<Method, Integer> entry : methodIndexes.entrySet()) {
            final Method method = entry.getKey();
            if (method.getName().equals(methodName)
                    && method.getReturnType() == returnType
                    && Arrays.equals(paramTypes, method.getParameterTypes())) {
                return entry.getValue();
            }
        }

        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按反射方法对象（Method.equals）精确匹配统一索引。
     *
     * @param method 目标方法，非 null
     * @return 匹配的统一索引；未匹配到时返回 {@link ExceptionCode#INVALID_INDEX}（-1）
     * @throws NullPointerException method 为 null
     */
    public int indexOfMethod(Method method) {
        Objects.requireNonNull(method, "method must not be null");
        final Integer index = methodIndexes.get(method);
        return index == null ? ExceptionCode.INVALID_INDEX : index;
    }

    @Override
    public Object invoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invoke(index, instance, args);
            }
            return primaryHandle.invoke(index, instance, args);
        }
        return methodInvokers[index].invoke(localIndexes[index], instance, args);
    }

    @Override
    public Object invoke(int index, Object instance) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invoke(index, instance);
            }
            return primaryHandle.invoke(index, instance);
        }
        return methodInvokers[index].invoke(localIndexes[index], instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invoke1(index, instance, arg0);
            }
            return primaryHandle.invoke1(index, instance, arg0);
        }
        return methodInvokers[index].invoke1(localIndexes[index], instance, arg0);
    }

    @Override
    public int intInvoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.intInvoke(index, instance, args);
            }
            return primaryHandle.intInvoke(index, instance, args);
        }
        return methodInvokers[index].intInvoke(localIndexes[index], instance, args);
    }

    @Override
    public long longInvoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.longInvoke(index, instance, args);
            }
            return primaryHandle.longInvoke(index, instance, args);
        }
        return methodInvokers[index].longInvoke(localIndexes[index], instance, args);
    }

    @Override
    public float floatInvoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.floatInvoke(index, instance, args);
            }
            return primaryHandle.floatInvoke(index, instance, args);
        }
        return methodInvokers[index].floatInvoke(localIndexes[index], instance, args);
    }

    @Override
    public double doubleInvoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.doubleInvoke(index, instance, args);
            }
            return primaryHandle.doubleInvoke(index, instance, args);
        }
        return methodInvokers[index].doubleInvoke(localIndexes[index], instance, args);
    }

    @Override
    public boolean booleanInvoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.booleanInvoke(index, instance, args);
            }
            return primaryHandle.booleanInvoke(index, instance, args);
        }
        return methodInvokers[index].booleanInvoke(localIndexes[index], instance, args);
    }

    @Override
    public byte byteInvoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.byteInvoke(index, instance, args);
            }
            return primaryHandle.byteInvoke(index, instance, args);
        }
        return methodInvokers[index].byteInvoke(localIndexes[index], instance, args);
    }

    @Override
    public short shortInvoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.shortInvoke(index, instance, args);
            }
            return primaryHandle.shortInvoke(index, instance, args);
        }
        return methodInvokers[index].shortInvoke(localIndexes[index], instance, args);
    }

    @Override
    public char charInvoke(int index, Object instance, Object... args) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.charInvoke(index, instance, args);
            }
            return primaryHandle.charInvoke(index, instance, args);
        }
        return methodInvokers[index].charInvoke(localIndexes[index], instance, args);
    }

    @Override
    public Object invokeInt1(int index, Object instance, int arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invokeInt1(index, instance, arg0);
            }
            return primaryHandle.invokeInt1(index, instance, arg0);
        }
        return methodInvokers[index].invokeInt1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeLong1(int index, Object instance, long arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invokeLong1(index, instance, arg0);
            }
            return primaryHandle.invokeLong1(index, instance, arg0);
        }
        return methodInvokers[index].invokeLong1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeFloat1(int index, Object instance, float arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invokeFloat1(index, instance, arg0);
            }
            return primaryHandle.invokeFloat1(index, instance, arg0);
        }
        return methodInvokers[index].invokeFloat1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeDouble1(int index, Object instance, double arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invokeDouble1(index, instance, arg0);
            }
            return primaryHandle.invokeDouble1(index, instance, arg0);
        }
        return methodInvokers[index].invokeDouble1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeBoolean1(int index, Object instance, boolean arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invokeBoolean1(index, instance, arg0);
            }
            return primaryHandle.invokeBoolean1(index, instance, arg0);
        }
        return methodInvokers[index].invokeBoolean1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeByte1(int index, Object instance, byte arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invokeByte1(index, instance, arg0);
            }
            return primaryHandle.invokeByte1(index, instance, arg0);
        }
        return methodInvokers[index].invokeByte1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeShort1(int index, Object instance, short arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invokeShort1(index, instance, arg0);
            }
            return primaryHandle.invokeShort1(index, instance, arg0);
        }
        return methodInvokers[index].invokeShort1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invokeChar1(int index, Object instance, char arg0) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invokeChar1(index, instance, arg0);
            }
            return primaryHandle.invokeChar1(index, instance, arg0);
        }
        return methodInvokers[index].invokeChar1(localIndexes[index], instance, arg0);
    }

    @Override
    public Object invoke2(int index, Object instance, Object arg0, Object arg1) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invoke2(index, instance, arg0, arg1);
            }
            return primaryHandle.invoke2(index, instance, arg0, arg1);
        }
        return methodInvokers[index].invoke2(localIndexes[index], instance, arg0, arg1);
    }

    @Override
    public Object invoke3(int index, Object instance, Object arg0, Object arg1, Object arg2) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invoke3(index, instance, arg0, arg1, arg2);
            }
            return primaryHandle.invoke3(index, instance, arg0, arg1, arg2);
        }
        return methodInvokers[index].invoke3(localIndexes[index], instance, arg0, arg1, arg2);
    }

    @Override
    public Object invoke4(int index, Object instance, Object arg0, Object arg1, Object arg2, Object arg3) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invoke4(index, instance, arg0, arg1, arg2, arg3);
            }
            return primaryHandle.invoke4(index, instance, arg0, arg1, arg2, arg3);
        }
        return methodInvokers[index].invoke4(localIndexes[index], instance, arg0, arg1, arg2, arg3);
    }

    @Override
    public Object invoke5(int index, Object instance, Object arg0, Object arg1, Object arg2, Object arg3, Object arg4) {
        if (isPrimaryIndex(index)) {
            if (primaryIsByteCode) {
                return primaryByteCode.invoke5(index, instance, arg0, arg1, arg2, arg3, arg4);
            }
            return primaryHandle.invoke5(index, instance, arg0, arg1, arg2, arg3, arg4);
        }
        return methodInvokers[index].invoke5(localIndexes[index], instance, arg0, arg1, arg2, arg3, arg4);
    }
}