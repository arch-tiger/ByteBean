package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.ConstructorOverload30Entity;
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
 * 30 个重载构造器遍历实例化性能对比（JMH PF-003 多构造器补充）。
 * <p>
 * 遍历全部 30 个不同签名的构造器，触发 {@code tableswitch} 全量分派路径。
 * 公平性约定与 Overload10 基准一致；DIRECT 路径硬编码全部 30 个 new 调用。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class ConstructorOverloadInvoker30Benchmark {

    /** fixture 重载构造器总数。 */
    private static final int CONSTRUCTOR_COUNT = 30;

    /** 手写实体 Class。 */
    private Class<?> entityClass;

    /** 全部 C 个构造器的反射对象。 */
    private Constructor<?>[] constructors;

    /** 预生成的 spreader 数组。 */
    private MethodHandle[] spreaders;

    /** 每个构造器对应的参数数组。 */
    private Object[][] argsConfig;

    /** 全部 C 个构造器的 ByteBean 索引。 */
    private int[] byteBeanIndexes;

    /** ByteBean 聚合构造器访问器。 */
    private ConstructorAccessors byteBeanAccessors;

    /** 全部实例的 sum 字段句柄。 */
    private VarHandle sumHandle;

    /** 一次性准备全部构造器对象、句柄、参数配置与 ByteBean 索引。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entityClass = ConstructorOverload30Entity.class;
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

    // ===================== DIRECT =====================

    /** DIRECT：硬编码调用全部 30 个构造器（编译期静态绑定，理论下界）。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        ConstructorOverload30Entity e;

        // 0: ()
        e = new ConstructorOverload30Entity();          blackhole.consume((int) sumHandle.get(e));
        // 1: (int)
        e = new ConstructorOverload30Entity(1);         blackhole.consume((int) sumHandle.get(e));
        // 2: (long)
        e = new ConstructorOverload30Entity(2L);        blackhole.consume((int) sumHandle.get(e));
        // 3: (String)
        e = new ConstructorOverload30Entity("s4");       blackhole.consume((int) sumHandle.get(e));
        // 4: (double)
        e = new ConstructorOverload30Entity(4.0);       blackhole.consume((int) sumHandle.get(e));
        // 5: (int, String)
        e = new ConstructorOverload30Entity(5, "s6");   blackhole.consume((int) sumHandle.get(e));
        // 6: (int, long)
        e = new ConstructorOverload30Entity(6, 6L);     blackhole.consume((int) sumHandle.get(e));
        // 7: (int, double)
        e = new ConstructorOverload30Entity(7, 7.0);    blackhole.consume((int) sumHandle.get(e));
        // 8: (int, long, double)
        e = new ConstructorOverload30Entity(8, 8L, 8.0); blackhole.consume((int) sumHandle.get(e));
        // 9: (String, int)
        e = new ConstructorOverload30Entity("s10", 10); blackhole.consume((int) sumHandle.get(e));
        // 10: (boolean, long)
        e = new ConstructorOverload30Entity(true, 10L); blackhole.consume((int) sumHandle.get(e));
        // 11: (String, int, boolean)
        e = new ConstructorOverload30Entity("s12", 12, false); blackhole.consume((int) sumHandle.get(e));
        // 12: (Object)
        e = new ConstructorOverload30Entity((Object) null); blackhole.consume((int) sumHandle.get(e));
        // 13: (float)
        e = new ConstructorOverload30Entity(13.0f);    blackhole.consume((int) sumHandle.get(e));
        // 14: (float, int)
        e = new ConstructorOverload30Entity(14.0f, 14); blackhole.consume((int) sumHandle.get(e));
        // 15: (double, String)
        e = new ConstructorOverload30Entity(15.0, "s16"); blackhole.consume((int) sumHandle.get(e));
        // 16: (long, long)
        e = new ConstructorOverload30Entity(16L, 16L); blackhole.consume((int) sumHandle.get(e));
        // 17: (int, int, int)
        e = new ConstructorOverload30Entity(17, 17, 17); blackhole.consume((int) sumHandle.get(e));
        // 18: (String, String)
        e = new ConstructorOverload30Entity("s19", "s20"); blackhole.consume((int) sumHandle.get(e));
        // 19: (char)
        e = new ConstructorOverload30Entity('t');        blackhole.consume((int) sumHandle.get(e));
        // 20: (boolean)
        e = new ConstructorOverload30Entity(false);      blackhole.consume((int) sumHandle.get(e));
        // 21: (int, float, double)
        e = new ConstructorOverload30Entity(22, 22.0f, 22.0); blackhole.consume((int) sumHandle.get(e));
        // 22: (long, String, boolean)
        e = new ConstructorOverload30Entity(23L, "s24", true); blackhole.consume((int) sumHandle.get(e));
        // 23: (byte)
        e = new ConstructorOverload30Entity((byte) 24);  blackhole.consume((int) sumHandle.get(e));
        // 24: (byte, int)
        e = new ConstructorOverload30Entity((byte) 25, 25); blackhole.consume((int) sumHandle.get(e));
        // 25: (char, String)
        e = new ConstructorOverload30Entity('x', "s26"); blackhole.consume((int) sumHandle.get(e));
        // 26: (float, float, float)
        e = new ConstructorOverload30Entity(27.0f, 27.0f, 27.0f); blackhole.consume((int) sumHandle.get(e));
        // 27: (double, long, int)
        e = new ConstructorOverload30Entity(28.0, 28L, 28); blackhole.consume((int) sumHandle.get(e));
        // 28: (int, String, double, boolean)
        e = new ConstructorOverload30Entity(29, "s30", 30.0, true); blackhole.consume((int) sumHandle.get(e));
        // 29: (Object, Object)
        e = new ConstructorOverload30Entity((Object) null, (Object) null); blackhole.consume((int) sumHandle.get(e));
    }

    // ===================== REFLECT =====================

    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            Object instance = constructors[i].newInstance(argsConfig[i]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    // ===================== METHODHANDLE =====================

    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            Object instance = spreaders[i].invokeExact(argsConfig[i]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    // ===================== BYTEBEAN =====================

    @Benchmark
    public void byteBean(Blackhole blackhole) {
        for (int i = 0; i < CONSTRUCTOR_COUNT; i++) {
            Object instance = byteBeanAccessors.newInstance(byteBeanIndexes[i], argsConfig[i]);
            blackhole.consume((int) sumHandle.get(instance));
        }
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{ConstructorOverloadInvoker30Benchmark.class.getName()});
    }
}
