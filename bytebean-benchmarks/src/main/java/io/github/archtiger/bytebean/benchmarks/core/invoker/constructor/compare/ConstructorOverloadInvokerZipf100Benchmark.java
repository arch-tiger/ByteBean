package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import io.github.archtiger.bytebean.benchmarks.core.ZipfSampler;
import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.ConstructorOverload100Entity;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Constructor;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 10 个重载构造器 Zipf 分布访问实例化性能对比。
 * <p>
 * 与 ConstructorOverloadInvoker10Benchmark 的唯一差异：访问模式从「顺序遍历全部 C 个」
 * 改为「按 Zipf(s=1.0) 分布的 pattern 数组」。pattern 在 Setup 阶段一次性预生成，
 * 长度 10000，包含对索引 0..9 的热点集中访问（经典 Zipf：前 10% 索引约占 50% 调用）。
 * <p>
 * 三种动态路径：REFLECT（Constructor.newInstance）、METHODHANDLE（invokeExact + spreader 数组）、
 * BYTEBEAN（ConstructorAccessors 索引分派）。DIRECT 路径排除——它是编译期静态绑定，
 * 不支持运行时按索引选择不同签名的构造器。
 * <p>
 * 公平性：所有路径共用同一个 Zipf pattern 数组；benchmark 循环遍历 pattern 数组，
 * 用每个 pattern[i] 作为索引选择对应的构造器调用。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class ConstructorOverloadInvokerZipf100Benchmark {

    /** fixture 重载构造器总数。 */
    private static final int CONSTRUCTOR_COUNT = 100;

    /** Zipf 形状参数 s = 1.0（经典 Zipf，真实业务场景典型值）。 */
    private static final double ZIPF_S = 1.0;

    /** pattern 数组长度，足够覆盖所有索引多次且热点集中。 */
    private static final int PATTERN_LEN = 10000;

    /** Random 种子，保证 pattern 稳定可复现。 */
    private static final long SEED = 0xDA05BEEFL;

    /** fixture Class。 */
    private Class<?> entityClass;

    /** 全部 C 个构造器的反射对象。 */
    private Constructor<?>[] constructors;

    /** 预生成的 spreader 数组，每个构造器一个 invokeExact。 */
    private MethodHandle[] spreaders;

    /** 每个构造器对应的参数数组。 */
    private Object[][] argsConfig;

    /** ByteBean 聚合构造器访问器。 */
    private ConstructorAccessors byteBeanAccessors;

    /** 全部 C 个构造器的 ByteBean 索引。 */
    private int[] byteBeanIndexes;

    /** 全部实例的 sum 字段句柄。 */
    private VarHandle sumHandle;

    /** Zipf 分布的访问 pattern，长度 PATTERN_LEN，元素 ∈ [0, CONSTRUCTOR_COUNT)。 */
    private int[] pattern;

    /** 一次性准备反射对象、句柄、参数、ByteBean 索引与 Zipf pattern。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entityClass = ConstructorOverload100Entity.class;
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        sumHandle = entityLookup.findVarHandle(entityClass, "sum", int.class);

        final Constructor<?>[] declaredConstructors = entityClass.getDeclaredConstructors();
        byteBeanAccessors = Objects.requireNonNull(ConstructorAccessors.of(entityClass)).value();
        constructors = new Constructor<?>[CONSTRUCTOR_COUNT];
        for (Constructor<?> constructor : declaredConstructors) {
            final int index = byteBeanAccessors.indexOfConstructor(constructor);
            if (index < 0 || index >= CONSTRUCTOR_COUNT || constructors[index] != null) {
                throw new IllegalStateException("Invalid constructor index: " + constructor + " -> " + index);
            }
            constructors[index] = constructor;
        }
        spreaders = new MethodHandle[CONSTRUCTOR_COUNT];
        argsConfig = new Object[CONSTRUCTOR_COUNT][];

        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            Constructor<?> c = constructors[i];
            c.setAccessible(true);
            Class<?>[] paramTypes = c.getParameterTypes();
            int paramCount = paramTypes.length;
            argsConfig[i] = new Object[paramCount];
            for (int j = 0; j < paramCount; j++) {
                argsConfig[i][j] = defaultValue(paramTypes[j], j);
            }
            MethodType mt = MethodType.methodType(void.class, paramTypes);
            MethodHandle raw = entityLookup.findConstructor(entityClass, mt);
            MethodType boxed = MethodType.methodType(Object.class,
                    java.util.Collections.nCopies(paramCount, Object.class));
            spreaders[i] = raw.asType(boxed).asSpreader(Object[].class, paramCount);
        }

        byteBeanIndexes = new int[CONSTRUCTOR_COUNT];
        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            if (constructors[i] == null) {
                throw new IllegalStateException("Missing constructor at ByteBean index " + i);
            }
            byteBeanIndexes[i] = i;
        }

        pattern = ZipfSampler.generate(CONSTRUCTOR_COUNT, PATTERN_LEN, ZIPF_S, SEED);
    }

    private static Object defaultValue(Class<?> type, int idx) {
        if (type == int.class || type == Integer.class) return idx + 1;
        if (type == long.class || type == Long.class) return (long) (idx + 1);
        if (type == double.class || type == Double.class) return (double) (idx + 1);
        if (type == float.class || type == Float.class) return (float) (idx + 1);
        if (type == boolean.class || type == Boolean.class) return idx % 2 == 0;
        if (type == char.class || type == Character.class) return (char) ('a' + idx);
        if (type == byte.class || type == Byte.class) return (byte) (idx + 1);
        if (type == short.class || type == Short.class) return (short) (idx + 1);
        if (type == String.class) return "s" + (idx + 1);
        return null;
    }

    // ===================== REFLECT =====================

    /** REFLECT：按 Zipf pattern 索引选择构造器调用。 */
    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        final int[] p = pattern;
        final int len = p.length;
        for (int i = 0; i < len; i++) {
            final int idx = p[i];
            Object instance = constructors[idx].newInstance(argsConfig[idx]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    // ===================== METHODHANDLE =====================

    /** METHODHANDLE：按 Zipf pattern 索引选择 spreader 调用。 */
    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        final int[] p = pattern;
        final int len = p.length;
        for (int i = 0; i < len; i++) {
            final int idx = p[i];
            Object instance = spreaders[idx].invokeExact(argsConfig[idx]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    // ===================== BYTEBEAN =====================

    /** BYTEBEAN：按 Zipf pattern 索引调用 ConstructorAccessors.newInstance。 */
    @Benchmark
    public void byteBean(Blackhole blackhole) {
        final int[] p = pattern;
        final int len = p.length;
        for (int i = 0; i < len; i++) {
            final int idx = p[i];
            Object instance = byteBeanAccessors.newInstance(byteBeanIndexes[idx], argsConfig[idx]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{ConstructorOverloadInvokerZipf100Benchmark.class.getName()});
    }
}
