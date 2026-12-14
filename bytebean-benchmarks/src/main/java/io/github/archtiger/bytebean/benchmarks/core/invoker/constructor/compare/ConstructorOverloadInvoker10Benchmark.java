package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.ConstructorOverload10Entity;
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
 * 10 个重载构造器遍历实例化性能对比（JMH PF-003 多构造器补充）。
 * <p>
 * 遍历全部 10 个不同签名的构造器（参数类型与个数各异），触发 {@code tableswitch} 全量分派路径。
 * 四种方式横向对比：DIRECT（硬编码 new，编译期静态绑定）、REFLECT（Constructor.newInstance）、
 * METHODHANDLE（invokeExact）、BYTEBEAN（ConstructorAccessors 索引分派）。
 * <p>
 * 与单构造器基准的差异：本 fixture 含 C 个重载构造器，newInstance(int, Object...) 生成类有真实 tableswitch，
 * 可验证分片对构造器域是否有性能收益。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class ConstructorOverloadInvoker10Benchmark {

    /** fixture 重载构造器总数。 */
    private static final int CONSTRUCTOR_COUNT = 10;

    /** 手写实体 Class。 */
    private Class<?> entityClass;

    /** 全部 C 个构造器的反射对象（与 fixture 声明顺序一致）。 */
    private Constructor<?>[] constructors;

    /** 预生成的 MethodHandle 数组，每个构造器一个 invokeExact。 */
    private MethodHandle[] handles;

    /** 预生成的 spreader 数组，每个构造器一个。 */
    private MethodHandle[] spreaders;

    /** 每个构造器对应的参数数组（按参数类型预填值）。 */
    private Object[][] argsConfig;

    /** 全部 C 个构造器的 ByteBean 索引（与 constructors 下标一致）。 */
    private int[] byteBeanIndexes;

    /** ByteBean 聚合构造器访问器。 */
    private ConstructorAccessors byteBeanAccessors;

    /** 全部实例的 sum 字段句柄。 */
    private VarHandle sumHandle;

    /**
     * 一次性准备全部构造器对象、句柄、参数配置与 ByteBean 索引。
     */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entityClass = ConstructorOverload10Entity.class;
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

        handles = new MethodHandle[CONSTRUCTOR_COUNT];
        spreaders = new MethodHandle[CONSTRUCTOR_COUNT];
        argsConfig = new Object[CONSTRUCTOR_COUNT][];

        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            Constructor<?> c = constructors[i];
            c.setAccessible(true);

            Class<?>[] paramTypes = c.getParameterTypes();
            int paramCount = paramTypes.length;

            // 构造参数配置
            argsConfig[i] = new Object[paramCount];
            for (int j = 0; j < paramCount; j++) {
                argsConfig[i][j] = defaultValue(paramTypes[j], j);
            }

            // MethodHandle：asSpreader + invokeExact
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
    }

    /**
     * 按参数类型生成基准参数值：基本类型用序号 + 1，String 用固定内容，引用类型用 null。
     */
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

    // ===================== DIRECT =====================

    /** DIRECT：硬编码调用每个构造器（编译期静态绑定，理论下界）。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        ConstructorOverload10Entity instance;
        int idx = 0;

        // idx 0: ()
        instance = new ConstructorOverload10Entity();
        blackhole.consume((int) sumHandle.get(instance));

        // idx 1: (int)
        idx++;
        instance = new ConstructorOverload10Entity(1);
        blackhole.consume((int) sumHandle.get(instance));

        // idx 2: (long)
        idx++;
        instance = new ConstructorOverload10Entity(2L);
        blackhole.consume((int) sumHandle.get(instance));

        // idx 3: (String)
        idx++;
        instance = new ConstructorOverload10Entity("s4");
        blackhole.consume((int) sumHandle.get(instance));

        // idx 4: (int, String)
        idx++;
        instance = new ConstructorOverload10Entity(4, "s5");
        blackhole.consume((int) sumHandle.get(instance));

        // idx 5: (int, long)
        idx++;
        instance = new ConstructorOverload10Entity(5, 5L);
        blackhole.consume((int) sumHandle.get(instance));

        // idx 6: (int, long, double)
        idx++;
        instance = new ConstructorOverload10Entity(6, 6L, 6.0);
        blackhole.consume((int) sumHandle.get(instance));

        // idx 7: (boolean, long)
        idx++;
        instance = new ConstructorOverload10Entity(true, 7L);
        blackhole.consume((int) sumHandle.get(instance));

        // idx 8: (String, int, boolean)
        idx++;
        instance = new ConstructorOverload10Entity("s9", 9, false);
        blackhole.consume((int) sumHandle.get(instance));

        // idx 9: (Object)
        instance = new ConstructorOverload10Entity((Object) null);
        blackhole.consume((int) sumHandle.get(instance));
    }

    // ===================== REFLECT =====================

    /** REFLECT：用预解析的 Constructor 对象遍历调用。 */
    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            Object instance = constructors[i].newInstance(argsConfig[i]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    // ===================== METHODHANDLE =====================

    /** METHODHANDLE：用预生成的 spreader 遍历 invokeExact。 */
    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            Object instance = spreaders[i].invokeExact(argsConfig[i]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    // ===================== BYTEBEAN =====================

    /** BYTEBEAN：ConstructorAccessors 按索引遍历 newInstance。 */
    @Benchmark
    public void byteBean(Blackhole blackhole) {
        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            Object instance = byteBeanAccessors.newInstance(byteBeanIndexes[i], argsConfig[i]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    /** 以完整类名运行该基准。 */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{ConstructorOverloadInvoker10Benchmark.class.getName()});
    }
}
