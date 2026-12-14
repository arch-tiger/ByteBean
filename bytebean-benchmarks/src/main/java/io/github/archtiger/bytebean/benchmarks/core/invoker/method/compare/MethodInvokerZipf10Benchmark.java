package io.github.archtiger.bytebean.benchmarks.core.invoker.method.compare;

import com.esotericsoftware.reflectasm.MethodAccess;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.benchmarks.core.ZipfSampler;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field10Entity;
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
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 10 字段实体全部 getter/setter Zipf(s=1.0) 分布热点集中访问性能对比。
 * <p>
 * 与 MethodInvoker10Benchmark（顺序遍历全部 20 个方法）的唯一差异：
 * 访问模式改为 Zipf(pattern)。pattern 在 Setup 阶段一次性预生成，长度 10000，
 * 元素 ∈ [0, 20)，前 10% 索引约占 50% 调用（经典 Zipf，贴近 AOP/工厂场景的真实访问分布）。
 * <p>
 * 四种动态路径横向对比：REFLECT（Method.invoke）、METHODHANDLE（invokeExact）、
 * REFLECTASM（MethodAccess）、BYTEBEAN（MethodAccessors 索引分派）。DIRECT 排除——
 * 硬编码 switch-case 绕过 tableswitch 不具备可比性。
 * <p>
 * 公平性：所有路径共用同一个 Zipf pattern 数组、同一个参数值数组。
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodInvokerZipf10Benchmark {

    /** fixture 字段数。 */
    private static final int FIELD_COUNT = 10;

    /** 全部方法数 = 2×FIELD_COUNT（getter + setter 各 N 个）。 */
    private static final int METHOD_COUNT = 2 * FIELD_COUNT;

    /** Zipf 形状参数 s = 1.0（经典 Zipf）。 */
    private static final double ZIPF_S = 1.0;

    /** pattern 数组长度。 */
    private static final int PATTERN_LEN = 10000;

    /** 种子，保证 pattern 稳定。 */
    private static final long SEED = 0xBA5EBEA5L;

    /** 空参数（getter 用）。 */
    private static final Object[] NO_ARGS = new Object[0];

    private Field10Entity entity;

    // ====== 动态路径共享的方法索引 ======

    /** 2N 个方法：前 N 个 getter，后 N 个 setter。 */
    private Method[] reflectMethods;

    private MethodHandle[] methodHandles;

    /** 所有 setter 路径共用的逐字段回读句柄，防止写操作被消除。 */
    private VarHandle[] readBackHandles;

    private int[] reflectasmIndexes;
    private MethodAccess reflectasmAccess;

    private int[] byteBeanIndexes;
    private MethodAccessors byteBeanAccessors;

    /** setter 调用参数数组（每位置为对应字段类型的值）。 */
    private Object[][] args;

    /** Zipf 分布访问 pattern。元素 ∈ [0, METHOD_COUNT)。 */
    private int[] pattern;

    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new Field10Entity();

        reflectMethods = new Method[METHOD_COUNT];
        methodHandles = new MethodHandle[METHOD_COUNT];
        reflectasmIndexes = new int[METHOD_COUNT];
        args = new Object[METHOD_COUNT][];
        byteBeanIndexes = new int[METHOD_COUNT];

        final Class<?> entityClass = Field10Entity.class;
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(entityClass, lookup);
        readBackHandles = new VarHandle[FIELD_COUNT];

        reflectasmAccess = MethodAccess.get(entityClass);
        byteBeanAccessors = Objects.requireNonNull(MethodAccessors.of(entityClass)).value();

        for (int i = 0; i < FIELD_COUNT; i++) {
            final String fieldName = "field" + (i + 1);
            final String capitalized = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            final Class<?> fieldType = entityClass.getDeclaredField(fieldName).getType();
            readBackHandles[i] = entityLookup.findVarHandle(entityClass, fieldName, fieldType);
            final Method getter = entityClass.getMethod("get" + capitalized);
            final Method setter = entityClass.getMethod("set" + capitalized, fieldType);
            reflectMethods[i] = getter;
            reflectMethods[FIELD_COUNT + i] = setter;

            methodHandles[i] = lookup.unreflect(getter)
                    .asType(MethodType.methodType(Object.class, entityClass));
            methodHandles[FIELD_COUNT + i] = lookup.unreflect(setter)
                    .asType(MethodType.methodType(void.class, entityClass, Object.class));

            reflectasmIndexes[i] = reflectasmAccess.getIndex(getter.getName());
            reflectasmIndexes[FIELD_COUNT + i] = reflectasmAccess.getIndex(setter.getName(), fieldType);

            byteBeanIndexes[i] = byteBeanAccessors.indexOfNameAndParams(getter.getName());
            byteBeanIndexes[FIELD_COUNT + i] = byteBeanAccessors.indexOfNameAndParams(setter.getName(), fieldType);

            args[i] = NO_ARGS;
            args[FIELD_COUNT + i] = new Object[]{valueForType(fieldType, i)};
            readBackHandles[i].set(entity, args[FIELD_COUNT + i][0]);
        }

        pattern = ZipfSampler.generate(METHOD_COUNT, PATTERN_LEN, ZIPF_S, SEED);
    }

    private static Object valueForType(Class<?> fieldType, int idx) {
        if (fieldType == Integer.class) return idx + 1;
        if (fieldType == Long.class) return (long) (idx + 1);
        if (fieldType == String.class) return "s" + (idx + 1);
        if (fieldType == Double.class) return (double) (idx + 1);
        if (fieldType == Boolean.class) return idx % 2 == 0;
        if (fieldType == Float.class) return (float) (idx + 1);
        if (fieldType == Character.class) return (char) ('a' + idx);
        if (fieldType == Short.class) return (short) (idx + 1);
        if (fieldType == Byte.class) return (byte) (idx + 1);
        if (fieldType == Object.class) return idx + 1;
        throw new IllegalStateException("Unsupported field type: " + fieldType);
    }

    // ====== REFLECT ======

    @Benchmark
    public void reflect(Blackhole blackhole) throws Throwable {
        final int[] p = pattern;
        for (int i = 0; i < p.length; i++) {
            final int idx = p[i];
            if (idx < FIELD_COUNT) {
                blackhole.consume(reflectMethods[idx].invoke(entity, args[idx]));
            } else {
                reflectMethods[idx].invoke(entity, args[idx]);
                blackhole.consume(readBackHandles[idx - FIELD_COUNT].get(entity));
            }
        }
    }

    // ====== METHODHANDLE ======

    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        final int[] p = pattern;
        for (int i = 0; i < p.length; i++) {
            final int idx = p[i];
            final MethodHandle mh = methodHandles[idx];
            if (idx < FIELD_COUNT) {
                blackhole.consume(mh.invokeExact(entity));
            } else {
                mh.invokeExact(entity, args[idx][0]);
                blackhole.consume(readBackHandles[idx - FIELD_COUNT].get(entity));
            }
        }
    }

    // ====== REFLECTASM ======

    @Benchmark
    public void reflectasm(Blackhole blackhole) {
        final int[] p = pattern;
        for (int i = 0; i < p.length; i++) {
            final int idx = p[i];
            if (idx < FIELD_COUNT) {
                blackhole.consume(reflectasmAccess.invoke(entity, reflectasmIndexes[idx], args[idx]));
            } else {
                reflectasmAccess.invoke(entity, reflectasmIndexes[idx], args[idx]);
                blackhole.consume(readBackHandles[idx - FIELD_COUNT].get(entity));
            }
        }
    }

    // ====== BYTEBEAN ======

    @Benchmark
    public void byteBean(Blackhole blackhole) {
        final int[] p = pattern;
        for (int i = 0; i < p.length; i++) {
            final int idx = p[i];
            if (idx < FIELD_COUNT) {
                blackhole.consume(byteBeanAccessors.invoke(byteBeanIndexes[idx], entity));
            } else {
                byteBeanAccessors.invoke1(byteBeanIndexes[idx], entity, args[idx][0]);
                blackhole.consume(readBackHandles[idx - FIELD_COUNT].get(entity));
            }
        }
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodInvokerZipf10Benchmark.class.getName()});
    }
}
