package io.github.archtiger.bytebean.benchmarks.extensions.copier;

import io.github.archtiger.bytebean.benchmarks.extensions.fixtures.entity.CopierTyped10Entity;
import io.github.archtiger.bytebean.benchmarks.extensions.fixtures.entity.CopierTyped100Entity;
import io.github.archtiger.bytebean.extensions.copier.BeanCopier;
import io.github.archtiger.bytebean.extensions.copier.Converter;
import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;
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

import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * 类型化入口与 Object 路径的复制对照基准（JMH 用例 PF-015）。
 * <p>
 * 两条路径共用同一来源、同一目标与同一份缓存计划：无 registry 调用命中类型化定长入口，
 * 非空 registry（只注册一个与夹具无关的转换器，不触发转换）使执行期走 Object 路径。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class BeanCopierTypedEntryBenchmark {

    private CopierTyped10Entity origin10;
    private CopierTyped10Entity target10;
    private CopierTyped100Entity origin100;
    private CopierTyped100Entity target100;
    private ConverterRegistry noMatchRegistry;

    /**
     * 准备来源 / 目标与受控 registry，并在正式测量前校验两条路径结果一致。
     */
    @Setup(Level.Trial)
    public void setup() {
        // 非空但与本夹具类型对无关：保证规范化不退化为快路径，且不触发任何转换。
        noMatchRegistry = new ConverterRegistry()
                .register(Converter.of(Date.class, Date.class, date -> date));

        origin10 = new CopierTyped10Entity();
        origin10.setIntA(1000);
        origin10.setIntB(2000);
        origin10.setIntC(3000);
        origin10.setLongA(4000L);
        origin10.setBooleanA(true);
        origin10.setDoubleA(5.5d);
        origin10.setTextA("alpha");
        origin10.setBoxedA(6000);
        origin10.setTextB("beta");
        origin10.setBoxedB(7000);
        target10 = new CopierTyped10Entity();
        target100 = new CopierTyped100Entity();

        origin100 = new CopierTyped100Entity();
        origin100.setInt0(1000);
        origin100.setInt1(1001);
        origin100.setInt2(1002);
        origin100.setInt3(1003);
        origin100.setInt4(1004);
        origin100.setInt5(1005);
        origin100.setInt6(1006);
        origin100.setInt7(1007);
        origin100.setInt8(1008);
        origin100.setInt9(1009);
        origin100.setInt10(1010);
        origin100.setInt11(1011);
        origin100.setInt12(1012);
        origin100.setInt13(1013);
        origin100.setInt14(1014);
        origin100.setInt15(1015);
        origin100.setInt16(1016);
        origin100.setInt17(1017);
        origin100.setInt18(1018);
        origin100.setInt19(1019);
        origin100.setInt20(1020);
        origin100.setInt21(1021);
        origin100.setInt22(1022);
        origin100.setInt23(1023);
        origin100.setInt24(1024);
        origin100.setLong0(2000L);
        origin100.setLong1(2001L);
        origin100.setLong2(2002L);
        origin100.setLong3(2003L);
        origin100.setLong4(2004L);
        origin100.setLong5(2005L);
        origin100.setLong6(2006L);
        origin100.setLong7(2007L);
        origin100.setLong8(2008L);
        origin100.setLong9(2009L);
        origin100.setBoolean0(true);
        origin100.setBoolean1(true);
        origin100.setDouble0(1.5d);
        origin100.setDouble1(2.5d);
        origin100.setText0("alpha");
        origin100.setText1("beta");
        origin100.setBoxed0(3000);
        origin100.setBoxed1(3001);

        // 预热并校验两条路径结果一致，避免把错误实现当收益。
        BeanCopier.copyInto(origin10, target10);
        final CopierTyped10Entity objectTarget10 = new CopierTyped10Entity();
        BeanCopier.copyInto(origin10, objectTarget10, noMatchRegistry);
        assertSameValues(target10, objectTarget10);

        BeanCopier.copyInto(origin100, target100);
        final CopierTyped100Entity objectTarget100 = new CopierTyped100Entity();
        BeanCopier.copyInto(origin100, objectTarget100, noMatchRegistry);
        assertSameValues(target100, objectTarget100);
    }

    /**
     * 校验 10 属性夹具两条路径的关键字段一致。
     *
     * @param left  无 registry 的结果
     * @param right 非空 registry 的结果
     */
    private static void assertSameValues(CopierTyped10Entity left, CopierTyped10Entity right) {
        if (left.getIntA() != right.getIntA() || left.getLongA() != right.getLongA()
                || left.isBooleanA() != right.isBooleanA() || left.getDoubleA() != right.getDoubleA()
                || !left.getTextA().equals(right.getTextA()) || !left.getBoxedA().equals(right.getBoxedA())) {
            throw new IllegalStateException("Typed and object copy results differ (10)");
        }
    }

    /**
     * 校验 100 属性夹具两条路径的关键字段一致。
     *
     * @param left  无 registry 的结果
     * @param right 非空 registry 的结果
     */
    private static void assertSameValues(CopierTyped100Entity left, CopierTyped100Entity right) {
        if (left.getInt0() != right.getInt0() || left.getInt24() != right.getInt24()
                || left.getLong9() != right.getLong9() || left.isBoolean0() != right.isBoolean0()
                || left.getDouble1() != right.getDouble1()
                || !left.getText0().equals(right.getText0()) || !left.getBoxed1().equals(right.getBoxed1())) {
            throw new IllegalStateException("Typed and object copy results differ (100)");
        }
    }

    /** PF-015：10 属性，无 registry，走类型化定长入口。 */
    @Benchmark
    public void typedCopy10(Blackhole blackhole) {
        blackhole.consume(BeanCopier.copyInto(origin10, target10));
    }

    /** PF-015：10 属性，非空受控 registry，强制走 Object 路径。 */
    @Benchmark
    public void objectCopy10(Blackhole blackhole) {
        blackhole.consume(BeanCopier.copyInto(origin10, target10, noMatchRegistry));
    }

    /** PF-015：100 属性，无 registry，走类型化定长入口。 */
    @Benchmark
    public void typedCopy100(Blackhole blackhole) {
        blackhole.consume(BeanCopier.copyInto(origin100, target100));
    }

    /** PF-015：100 属性，非空受控 registry，强制走 Object 路径。 */
    @Benchmark
    public void objectCopy100(Blackhole blackhole) {
        blackhole.consume(BeanCopier.copyInto(origin100, target100, noMatchRegistry));
    }

    /**
     * 独立运行本基准。
     *
     * @param args JMH 参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{BeanCopierTypedEntryBenchmark.class.getName()});
    }
}
