package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.ConstructorOverload50Entity;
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
 * 50 个重载构造器遍历实例化性能对比（JMH PF-003 多构造器补充）。
 * <p>
 * 遍历全部 50 个不同签名的构造器，触发 {@code tableswitch} 全量分派路径。
 * 公平性约定与 Overload10 / Overload30 基准一致。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class ConstructorOverloadInvoker50Benchmark {

    private static final int CONSTRUCTOR_COUNT = 50;

    private Class<?> entityClass;
    private Constructor<?>[] constructors;
    private MethodHandle[] spreaders;
    private Object[][] argsConfig;
    private int[] byteBeanIndexes;
    private ConstructorAccessors byteBeanAccessors;
    private VarHandle sumHandle;

    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entityClass = ConstructorOverload50Entity.class;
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

    /** DIRECT：硬编码调用全部 50 个构造器。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        ConstructorOverload50Entity e;

        // 0-9
        e = new ConstructorOverload50Entity();                        blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(1);                       blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(2L);                      blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity("s4");                     blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(4.0);                     blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(5, "s6");                 blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(6, 6L);                   blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(7, 7.0);                  blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(8, 8L, 8.0);              blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity("s10", 10);               blackhole.consume((int) sumHandle.get(e));

        // 10-19
        e = new ConstructorOverload50Entity(true, 10L);               blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity("s12", 12, false);        blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity((Object) null);            blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(13.0f);                   blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(14.0f, 14);               blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(15.0, "s16");             blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(16L, 16L);                blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(17, 17, 17);              blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity("s19", "s20");             blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity('t');                     blackhole.consume((int) sumHandle.get(e));

        // 20-29
        e = new ConstructorOverload50Entity(false);                   blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(22, 22.0f, 22.0);         blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(23L, "s24", true);        blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity((byte) 24);               blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity((byte) 25, 25);          blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity('x', "s26");              blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(27.0f, 27.0f, 27.0f);    blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(28.0, 28L, 28);          blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(29, "s30", 30.0, true);  blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity((Object) null, (Object) null); blackhole.consume((int) sumHandle.get(e));

        // 30-39
        e = new ConstructorOverload50Entity((short) 31);             blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity((short) 32, 32);         blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(33, false);               blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity("s34", 34.0);             blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(35L, "s36");               blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(36.0, 36.0);             blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(37.0f, 37.0);             blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(true, false, true);      blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity('a', 'b');                blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity((byte) 39, (byte) 40, (byte) 41); blackhole.consume((int) sumHandle.get(e));

        // 40-49
        e = new ConstructorOverload50Entity((short) 41, 41L, "s42");  blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(42, 43, 44, 45);         blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity("s44", "s45", "s46");     blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(true, 46, 47L, 47.0);    blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(48.0f, 48L);              blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(49.0, false);              blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(50, (Object) null);        blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity((Object) null, 51);        blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(52L, 53L, 54L);           blackhole.consume((int) sumHandle.get(e));
        e = new ConstructorOverload50Entity(55, "s56", 56L, 57.0, true); blackhole.consume((int) sumHandle.get(e));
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
        org.openjdk.jmh.Main.main(new String[]{ConstructorOverloadInvoker50Benchmark.class.getName()});
    }
}
