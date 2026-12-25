package io.github.archtiger.bytebean.benchmarks.core.threshold;

import io.github.archtiger.bytebean.core.invoker.field.FieldByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.FieldManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 字段域回退阈值（{@code FIELD_SHARDING_THRESHOLD_VALUE = 450}）分片后回归基准（JMH 用例 PF-019）。
 * <p>
 * 同一动态生成类上并存两条路径：{@link FieldByteCodeInvoker}（分片后的字节码）与
 * {@link FieldVarHandleInvoker}（回退路径）。字段数 N 覆盖阈值两侧：阈值以内字节码路径可生成，
 * 阈值以上 generator 主动返回 null（生产降级），该规模点的字节码基准只返回哨兵值 {@code -1}，
 * 报告中的曲线与比值必须剔除这些行。
 * <p>
 * 同一规模点并列两套入口口径：定长入口 {@code getInt} / {@code setInt}（不装箱）与
 * {@code Object get} / {@code set}（含装箱，与历史字段降级校准口径一致）；两套口径都同时测两条路径，
 * 用于判断历史拐点是否来自装箱口径而非分派结构。写基准统一使用 VarHandle 回退路径回读末端字段，
 * 避免字节码写后再接字节码读形成双调用偏置。
 * <p>
 * 分片开关由生产侧系统属性 {@code bytebean.shard.threshold} 控制：默认走
 * {@code FieldSharding} 的动态决策（N ≥ 34 起自动分片）；传入 {@code -Dbytebean.shard.threshold=100000}
 * 则强制不分片，等价于分片布局引入前的单片 tableswitch 形态。两种配置必须分两次 JVM 运行，
 * 因为该属性在类初始化时读取。@Setup 会打印每个规模点的分片叶子方法数，用于确认配置生效。
 * <p>
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 3, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class FieldShardThresholdBenchmark {

    /** 全局自增序号：拼入动态类名，避免同一 JVM 内 INJECTION 重复注入同类名。 */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /** 预装箱写入值，避免基准方法内构造临时对象。 */
    private static final Integer WRITE_VALUE = 42;

    /** 降级不可测哨兵值；报告与比值必须剔除该值。 */
    private static final int DEGRADED = -1;

    /** 字段数规模点：450 为现行阈值，451 取略超点，其上取生产实际降级区。 */
    @Param({"50", "150", "300", "450", "451", "1000", "2000", "5000"})
    public int fieldCount;

    /** 字节码路径访问器；N > 450 时为 null，属生产降级行为。 */
    private FieldInvoker byteCodeInvoker;

    /** VarHandle 回退路径访问器，所有规模点都可建立。 */
    private FieldVarHandleInvoker handleInvoker;

    /** 两条路径共用的实体实例。 */
    private Object entity;

    /** 末端字段索引，覆盖最宽分派分支。 */
    private int targetIndex;

    /**
     * 生成目标类并建立两条访问路径，同时打印分片生效状态。
     */
    @Setup(Level.Trial)
    public void setup() {
        final Class<?> entityClass = generateFieldClass(fieldCount);
        byteCodeInvoker = FieldByteCodeInvoker.of(entityClass).orElseThrow();
        handleInvoker = FieldVarHandleInvoker.of(entityClass).orElseThrow();
        entity = newInstance(entityClass);
        targetIndex = fieldCount - 1;
        System.out.println("[PF-019][field] N=" + fieldCount
                + " bytecode=" + (byteCodeInvoker != null)
                + " accessorMethods=" + (byteCodeInvoker == null ? 0 : countAccessorMethods(byteCodeInvoker))
                + " getShardLeaves=" + (byteCodeInvoker == null ? 0 : countLeaves(byteCodeInvoker, "bytebean$fieldget$"))
                + " setShardLeaves=" + (byteCodeInvoker == null ? 0 : countLeaves(byteCodeInvoker, "bytebean$fieldset$"))
                + " classBytes≈" + (byteCodeInvoker == null ? 0 : estimateClassBytes(fieldCount)));
    }

    /** PF-019-F1：分片后字节码路径读末端 int 字段。 */
    @Benchmark
    public void byteCodeGetInt(Blackhole blackhole) {
        blackhole.consume(byteCodeInvoker == null ? DEGRADED : byteCodeInvoker.getInt(targetIndex, entity));
    }

    /** PF-019-F2：分片后字节码路径写末端 int 字段，统一 VarHandle 回读。 */
    @Benchmark
    public void byteCodeSetInt(Blackhole blackhole) {
        if (byteCodeInvoker == null) {
            blackhole.consume(DEGRADED);
            return;
        }
        byteCodeInvoker.setInt(targetIndex, entity, WRITE_VALUE);
        blackhole.consume(handleInvoker.getInt(targetIndex, entity));
    }

    /** PF-019-F3：VarHandle 回退路径读末端 int 字段。 */
    @Benchmark
    public void handleGetInt(Blackhole blackhole) {
        blackhole.consume(handleInvoker.getInt(targetIndex, entity));
    }

    /** PF-019-F4：VarHandle 回退路径写末端 int 字段，统一 VarHandle 回读。 */
    @Benchmark
    public void handleSetInt(Blackhole blackhole) {
        handleInvoker.setInt(targetIndex, entity, WRITE_VALUE);
        blackhole.consume(handleInvoker.getInt(targetIndex, entity));
    }

    /** PF-019-F5：字节码路径 Object 读——与历史字段降级校准口径对齐（含装箱）。 */
    @Benchmark
    public void byteCodeGetObject(Blackhole blackhole) {
        blackhole.consume(byteCodeInvoker == null ? null : byteCodeInvoker.get(targetIndex, entity));
    }

    /** PF-019-F6：VarHandle 回退路径 Object 读，口径同上。 */
    @Benchmark
    public void handleGetObject(Blackhole blackhole) {
        blackhole.consume(handleInvoker.get(targetIndex, entity));
    }

    /** PF-019-F7：字节码路径 Object 写，统一 VarHandle Object 回读。 */
    @Benchmark
    public void byteCodeSetObject(Blackhole blackhole) {
        if (byteCodeInvoker == null) {
            blackhole.consume(null);
            return;
        }
        byteCodeInvoker.set(targetIndex, entity, WRITE_VALUE);
        blackhole.consume(handleInvoker.get(targetIndex, entity));
    }

    /** PF-019-F8：VarHandle 回退路径 Object 写，统一 VarHandle Object 回读。 */
    @Benchmark
    public void handleSetObject(Blackhole blackhole) {
        handleInvoker.set(targetIndex, entity, WRITE_VALUE);
        blackhole.consume(handleInvoker.get(targetIndex, entity));
    }

    /** 统计生成类的全部方法数（公开入口 + 私有分片叶子 + 兜底异常工厂）。 */
    private static int countAccessorMethods(FieldInvoker invoker) {
        return invoker.getClass().getDeclaredMethods().length;
    }

    /** 统计指定前缀的私有分片叶子方法数。 */
    private static int countLeaves(FieldInvoker invoker, String prefix) {
        int count = 0;
        for (Method method : invoker.getClass().getDeclaredMethods()) {
            if (method.getName().startsWith(prefix)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 按 generator 自身体积模型估算生成类字节数，仅作量级参考。
     * <p>
     * 模型取自 {@code FieldSharding.estimateSingleBody}：get 每 case 9 字节、set 每 case 11 字节，
     * 分片后为 router + 最大叶子；另加 9 种基本类型特化 getter / setter 的单片体。估算不含常量池，
     * 实际类文件更大。
     */
    private static int estimateClassBytes(int n) {
        final int getCase = 9;
        final int setCase = 11;
        final int shardedGet = 27 + 11 * ((n + 31) / 32) + 21 + 32 * getCase;
        final int shardedSet = 33 + 12 * ((n + 31) / 32) + 21 + 32 * setCase;
        final int monoGet = 4 + 20 + n * getCase;
        final int monoSet = 5 + 20 + n * setCase;
        final int specialized = 20 * 2 * (4 + 20 + n * getCase);
        return shardedGet + shardedSet + monoGet + monoSet + specialized;
    }

    /** 生成拥有 N 个 public int 字段的动态类。 */
    private static Class<?> generateFieldClass(int fieldCount) {
        final String className = "io.github.archtiger.bytebean.benchmarks.gen.ThresholdField"
                + fieldCount + "$" + CLASS_SEQ.incrementAndGet();
        DynamicType.Builder<?> builder = new ByteBuddy().subclass(Object.class).name(className);
        for (int i = 0; i < fieldCount; i++) {
            builder = builder.defineField("field" + i, int.class, FieldManifestation.PLAIN, Visibility.PUBLIC);
        }
        return builder.make()
                .load(FieldShardThresholdBenchmark.class.getClassLoader(),
                        ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();
    }

    /** 实例化动态类。 */
    private static Object newInstance(Class<?> type) {
        try {
            return type.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot instantiate " + type.getName(), e);
        }
    }
}
