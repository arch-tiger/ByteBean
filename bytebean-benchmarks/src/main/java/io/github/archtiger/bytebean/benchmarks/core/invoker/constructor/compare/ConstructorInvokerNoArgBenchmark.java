package io.github.archtiger.bytebean.benchmarks.core.invoker.constructor.compare;

import com.esotericsoftware.reflectasm.ConstructorAccess;
import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorByteCodeInvoker;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorInvoker;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.ConstructorNoArgEntity;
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
import java.util.concurrent.TimeUnit;

/**
 * 无参构造器实例化性能对比（JMH 用例 PF-003 的无参补充点）。
 * <p>
 * 五类方式横向对比：DIRECT（直接 {@code new}）、REFLECT（传统反射）、
 * METHODHANDLE（{@code MethodHandle}）、REFLECTASM（{@code ConstructorAccess}）、
 * BYTEBEAN（{@code ConstructorAccessors}）。
 * <p>
 * ReflectASM 的 {@code ConstructorAccess} 只支持无参构造，这是该库在构造器域唯一可接入的对比点；
 * 因此单列无参基准承接五类对照，N 参数基准（10 / 100 / 200 / 250）延续四类对照。
 * <p>
 * <b>公平性约定</b>：所有路径构造完成后统一用同一个 {@code sum} 字段句柄回读交给 {@code Blackhole}，
 * 强制 JIT 完成对象构造与字段写入，避免直接调用被标量替换优化成近乎零成本；
 * DIRECT 为编译期静态绑定的理论下界，只作参考标尺。构造器对象、方法句柄、
 * ReflectASM 访问器与 ByteBean 访问器都在 {@code @Setup} 中准备一次，基准方法内不做准备工作。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class ConstructorInvokerNoArgBenchmark {

    /** 手写实体 Class。 */
    private Class<?> entityClass;

    /** 所有路径共用的 sum 字段句柄，保证状态消费口径一致。 */
    private VarHandle sumHandle;

    /** 传统反射无参构造器。 */
    private Constructor<?> reflectiveConstructor;

    /** 无参构造器方法句柄，asType 成返回 Object 的精确调用点。 */
    private MethodHandle constructorHandle;

    /** ReflectASM 无参构造访问器。 */
    private ConstructorAccess<ConstructorNoArgEntity> reflectasmConstructorAccess;

    /** ByteBean 构造器访问器。 */
    private ConstructorAccessors byteBeanAccessors;

    /** ByteBean 基础 invoker 直调。 */
    private ConstructorInvoker rawConstructorInvoker;

    /** 一次性准备所有访问句柄，基准方法内不做准备工作。 */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entityClass = ConstructorNoArgEntity.class;
        final MethodHandles.Lookup entityLookup = MethodHandles.privateLookupIn(
                entityClass, MethodHandles.lookup());
        sumHandle = entityLookup.findVarHandle(entityClass, "sum", int.class);

        reflectiveConstructor = entityClass.getConstructor();
        reflectiveConstructor.setAccessible(true);

        constructorHandle = entityLookup
                .findConstructor(entityClass, MethodType.methodType(void.class))
                .asType(MethodType.methodType(Object.class));

        reflectasmConstructorAccess = ConstructorAccess.get(ConstructorNoArgEntity.class);

        byteBeanAccessors = ConstructorAccessors.of(entityClass).orElseThrow();
        rawConstructorInvoker = ConstructorByteCodeInvoker.of(entityClass).orElseThrow();
    }

    /** 直接调用：编译期静态绑定到无参构造器，理论下界。 */
    @Benchmark
    public void direct(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(new ConstructorNoArgEntity()));
    }

    /** 传统反射：使用预先解析并 setAccessible 的无参构造器。 */
    @Benchmark
    public void reflect(Blackhole blackhole) throws Exception {
        blackhole.consume((int) sumHandle.get(reflectiveConstructor.newInstance()));
    }

    /** MethodHandle：无参构造的 invokeExact 精确调用。 */
    @Benchmark
    public void methodHandle(Blackhole blackhole) throws Throwable {
        blackhole.consume((int) sumHandle.get(constructorHandle.invokeExact()));
    }

    /** ReflectASM：ConstructorAccess 只支持无参构造，newInstance 直接创建。 */
    @Benchmark
    public void reflectasm(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(reflectasmConstructorAccess.newInstance()));
    }

    /** ByteBean：无参构造的特化入口 newInstance()。 */
    @Benchmark
    public void byteBean(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(byteBeanAccessors.newInstance()));
    }

    /** ByteBean 基础 invoker 直调（无聚合路由）。 */
    @Benchmark
    public void byteBeanRaw(Blackhole blackhole) {
        blackhole.consume((int) sumHandle.get(rawConstructorInvoker.newInstance()));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{ConstructorInvokerNoArgBenchmark.class.getName()});
    }
}
