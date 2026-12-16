package io.github.archtiger.bytebean.benchmarks.core.mechanism;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.HandleVsReflectEntity;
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
import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * JDK 访问机制横向对照基准（JMH 用例 PF-017）：直接访问 / 传统反射 / VarHandle / MethodHandle。
 * <p>
 * 四类被测点各自成组：字段读、字段写、方法调用、构造器实例化。MethodHandle 组按调用形态分列
 * 精确签名（{@code invokeExact}）、签名多态（{@code invoke}，调用点类型已匹配）、
 * 泛型转换（{@code asType} 到 {@code (Object...)Object}）与变长（{@code invokeWithArguments}）；
 * 后两种含装箱与 {@code Object[]} 装配，只作对照，不代表 MethodHandle 的代表性能。
 * <p>
 * 全部访问入口都是 {@code static final} 常量：句柄只有在调用点能被当作编译期常量时才会被 JIT
 * 内联为字段 / 方法指令，非 final 的句柄字段会把句柄调用退化为通用 invoke 路径，从而不公平地
 * 压低句柄成绩。反射对象同样固化为常量，符合框架缓存后的真实形态。
 * 用例定义见 {@code docs/core/性能基准/HandleVsReflectJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 3, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class HandleVsReflectBenchmark {

    private static final int WRITE_INT = 7;
    private static final long WRITE_LONG = 7L;
    private static final Object WRITE_REF = "v";
    private static final int INITIAL_INT = 5;

    private static final Field INT_FIELD;
    private static final Field LONG_FIELD;
    private static final Field REF_FIELD;
    private static final Method ZERO_ARG_METHOD;
    private static final Method ONE_ARG_METHOD;
    private static final Constructor<HandleVsReflectEntity> NO_ARG_CONSTRUCTOR;
    private static final Constructor<HandleVsReflectEntity> ONE_ARG_CONSTRUCTOR;

    private static final VarHandle INT_HANDLE;
    private static final VarHandle LONG_HANDLE;
    private static final VarHandle REF_HANDLE;

    private static final MethodHandle INT_GETTER;
    private static final MethodHandle INT_SETTER;
    private static final MethodHandle REF_GETTER;

    private static final MethodHandle EXACT_ZERO_ARG;
    private static final MethodHandle EXACT_ONE_ARG;
    private static final MethodHandle INVOKE_ZERO_ARG;
    private static final MethodHandle INVOKE_ONE_ARG;
    private static final MethodHandle GENERIC_ZERO_ARG;
    private static final MethodHandle GENERIC_ONE_ARG;

    private static final MethodHandle EXACT_NEW_NO_ARG;
    private static final MethodHandle EXACT_NEW_ONE_ARG;
    private static final MethodHandle INVOKE_NEW_NO_ARG;
    private static final MethodHandle INVOKE_NEW_ONE_ARG;
    private static final MethodHandle GENERIC_NEW_ONE_ARG;

    static {
        try {
            INT_FIELD = accessible(HandleVsReflectEntity.class.getDeclaredField("intValue"));
            LONG_FIELD = accessible(HandleVsReflectEntity.class.getDeclaredField("longValue"));
            REF_FIELD = accessible(HandleVsReflectEntity.class.getDeclaredField("refValue"));
            ZERO_ARG_METHOD = accessible(HandleVsReflectEntity.class.getDeclaredMethod("zeroArg"));
            ONE_ARG_METHOD = accessible(HandleVsReflectEntity.class.getDeclaredMethod("oneArg", int.class));
            NO_ARG_CONSTRUCTOR = accessible(HandleVsReflectEntity.class.getDeclaredConstructor());
            ONE_ARG_CONSTRUCTOR = accessible(HandleVsReflectEntity.class.getDeclaredConstructor(int.class));

            final MethodHandles.Lookup lookup =
                    MethodHandles.privateLookupIn(HandleVsReflectEntity.class, MethodHandles.lookup());
            INT_HANDLE = lookup.findVarHandle(HandleVsReflectEntity.class, "intValue", int.class);
            LONG_HANDLE = lookup.findVarHandle(HandleVsReflectEntity.class, "longValue", long.class);
            REF_HANDLE = lookup.findVarHandle(HandleVsReflectEntity.class, "refValue", Object.class);

            INT_GETTER = lookup.findGetter(HandleVsReflectEntity.class, "intValue", int.class);
            INT_SETTER = lookup.findSetter(HandleVsReflectEntity.class, "intValue", int.class);
            REF_GETTER = lookup.findGetter(HandleVsReflectEntity.class, "refValue", Object.class);

            EXACT_ZERO_ARG = lookup.findVirtual(HandleVsReflectEntity.class, "zeroArg",
                    MethodType.methodType(int.class));
            EXACT_ONE_ARG = lookup.findVirtual(HandleVsReflectEntity.class, "oneArg",
                    MethodType.methodType(int.class, int.class));
            INVOKE_ZERO_ARG = EXACT_ZERO_ARG;
            INVOKE_ONE_ARG = EXACT_ONE_ARG;
            GENERIC_ZERO_ARG = EXACT_ZERO_ARG.asType(MethodType.methodType(Object.class, Object.class));
            GENERIC_ONE_ARG = EXACT_ONE_ARG.asType(
                    MethodType.methodType(Object.class, Object.class, Object.class));

            EXACT_NEW_NO_ARG = lookup.findConstructor(HandleVsReflectEntity.class,
                    MethodType.methodType(void.class));
            EXACT_NEW_ONE_ARG = lookup.findConstructor(HandleVsReflectEntity.class,
                    MethodType.methodType(void.class, int.class));
            INVOKE_NEW_NO_ARG = EXACT_NEW_NO_ARG;
            INVOKE_NEW_ONE_ARG = EXACT_NEW_ONE_ARG;
            GENERIC_NEW_ONE_ARG = EXACT_NEW_ONE_ARG.asType(
                    MethodType.methodType(Object.class, Object.class));
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private HandleVsReflectEntity entity;
    private Object entityAsObject;

    /**
     * 反射成员统一打开访问检查：private 字段必须，方法与构造器同样打开以保持三条路径口径一致。
     *
     * @param member 待打开访问检查的成员
     * @param <T>    成员类型
     * @return 原成员
     */
    private static <T extends AccessibleObject> T accessible(T member) {
        member.setAccessible(true);
        return member;
    }

    /**
     * 建立被测实例并校验各入口一致：三条路径读写同一字段、方法与构造器入口均可用。
     *
     * @throws Throwable 反射或句柄调用失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new HandleVsReflectEntity();
        entityAsObject = entity;
        entity.directWriteInt(INITIAL_INT);
        entity.directWriteLong(INITIAL_INT);
        entity.directWriteRef(WRITE_REF);

        if (INT_FIELD.getInt(entity) != INITIAL_INT || (int) INT_GETTER.invokeExact(entity) != INITIAL_INT) {
            throw new IllegalStateException("field read mismatch");
        }
        INT_FIELD.setInt(entity, WRITE_INT);
        if ((int) INT_HANDLE.get(entity) != WRITE_INT) {
            throw new IllegalStateException("field write mismatch");
        }
        entity.directWriteInt(INITIAL_INT);
        if ((int) ZERO_ARG_METHOD.invoke(entity) != (int) EXACT_ZERO_ARG.invokeExact(entity)) {
            throw new IllegalStateException("method call mismatch");
        }
        if (NO_ARG_CONSTRUCTOR.newInstance() == null) {
            throw new IllegalStateException("no-arg constructor mismatch");
        }
        final HandleVsReflectEntity created = (HandleVsReflectEntity) EXACT_NEW_ONE_ARG.invokeExact(WRITE_INT);
        if (created.directReadInt() != WRITE_INT) {
            throw new IllegalStateException("one-arg constructor mismatch");
        }
    }

    // ===== 字段读 =====

    /** PF-017-01：类内直读 int 字段，理论下界。 */
    @Benchmark
    public int directReadInt() {
        return entity.directReadInt();
    }

    /** PF-017-02：传统反射读 int 字段（{@code Field.getInt}）。 */
    @Benchmark
    public int reflectReadInt() throws IllegalAccessException {
        return INT_FIELD.getInt(entity);
    }

    /** PF-017-03：VarHandle 精确签名读 int 字段（{@code VarHandle.get}，字节码签名 {@code (LEntity;)I}）。 */
    @Benchmark
    public int varHandleReadInt() {
        return (int) INT_HANDLE.get(entity);
    }

    /** PF-017-07：MethodHandle 读 int 字段，{@code invokeExact} 精确签名（{@code (LEntity;)I}）。 */
    @Benchmark
    public int mhExactReadInt() throws Throwable {
        return (int) INT_GETTER.invokeExact(entity);
    }

    /** PF-017-01：类内直读 long 字段，理论下界。 */
    @Benchmark
    public long directReadLong() {
        return entity.directReadLong();
    }

    /** PF-017-02：传统反射读 long 字段（{@code Field.getLong}）。 */
    @Benchmark
    public long reflectReadLong() throws IllegalAccessException {
        return LONG_FIELD.getLong(entity);
    }

    /** PF-017-03：VarHandle 精确签名读 long 字段。 */
    @Benchmark
    public long varHandleReadLong() {
        return (long) LONG_HANDLE.get(entity);
    }

    /** PF-017-01：类内直读引用字段，理论下界。 */
    @Benchmark
    public Object directReadRef() {
        return entity.directReadRef();
    }

    /** PF-017-02：传统反射读引用字段（{@code Field.get}，无装箱）。 */
    @Benchmark
    public Object reflectReadRef() throws IllegalAccessException {
        return REF_FIELD.get(entity);
    }

    /** PF-017-03：VarHandle 精确签名读引用字段。 */
    @Benchmark
    public Object varHandleReadRef() {
        return REF_HANDLE.get(entity);
    }

    /** PF-017-07：MethodHandle 读引用字段，{@code invokeExact} 精确签名。 */
    @Benchmark
    public Object mhExactReadRef() throws Throwable {
        return (Object) REF_GETTER.invokeExact(entity);
    }

    /** PF-017-07：MethodHandle 读 int 字段，{@code invokeWithArguments} 变长形态（装配 Object[]、返回装箱）。 */
    @Benchmark
    public int mhVarargsReadInt() throws Throwable {
        return (Integer) INT_GETTER.invokeWithArguments(entity);
    }

    // ===== 字段写 =====

    /** PF-017-04：类内直写 int 字段并回读，理论下界。 */
    @Benchmark
    public void directWriteInt(Blackhole blackhole) {
        entity.directWriteInt(WRITE_INT);
        blackhole.consume(entity.directReadInt());
    }

    /** PF-017-05：传统反射写 int 字段（{@code Field.setInt}）并回读。 */
    @Benchmark
    public void reflectWriteInt(Blackhole blackhole) throws IllegalAccessException {
        INT_FIELD.setInt(entity, WRITE_INT);
        blackhole.consume(entity.directReadInt());
    }

    /** PF-017-06：VarHandle 精确签名写 int 字段并回读。 */
    @Benchmark
    public void varHandleWriteInt(Blackhole blackhole) {
        INT_HANDLE.set(entity, WRITE_INT);
        blackhole.consume(entity.directReadInt());
    }

    /** PF-017-07：MethodHandle 写 int 字段，{@code invokeExact} 精确签名（{@code (LEntity;I)V}）并回读。 */
    @Benchmark
    public void mhExactWriteInt(Blackhole blackhole) throws Throwable {
        INT_SETTER.invokeExact(entity, WRITE_INT);
        blackhole.consume(entity.directReadInt());
    }

    /** PF-017-04：类内直写 long 字段并回读，理论下界。 */
    @Benchmark
    public void directWriteLong(Blackhole blackhole) {
        entity.directWriteLong(WRITE_LONG);
        blackhole.consume(entity.directReadLong());
    }

    /** PF-017-05：传统反射写 long 字段（{@code Field.setLong}）并回读。 */
    @Benchmark
    public void reflectWriteLong(Blackhole blackhole) throws IllegalAccessException {
        LONG_FIELD.setLong(entity, WRITE_LONG);
        blackhole.consume(entity.directReadLong());
    }

    /** PF-017-06：VarHandle 精确签名写 long 字段并回读。 */
    @Benchmark
    public void varHandleWriteLong(Blackhole blackhole) {
        LONG_HANDLE.set(entity, WRITE_LONG);
        blackhole.consume(entity.directReadLong());
    }

    /** PF-017-04：类内直写引用字段并回读，理论下界。 */
    @Benchmark
    public void directWriteRef(Blackhole blackhole) {
        entity.directWriteRef(WRITE_REF);
        blackhole.consume(entity.directReadRef());
    }

    /** PF-017-05：传统反射写引用字段（{@code Field.set}，入参已是 Object，无装箱）并回读。 */
    @Benchmark
    public void reflectWriteRef(Blackhole blackhole) throws IllegalAccessException {
        REF_FIELD.set(entity, WRITE_REF);
        blackhole.consume(entity.directReadRef());
    }

    /** PF-017-06：VarHandle 精确签名写引用字段并回读。 */
    @Benchmark
    public void varHandleWriteRef(Blackhole blackhole) {
        REF_HANDLE.set(entity, WRITE_REF);
        blackhole.consume(entity.directReadRef());
    }

    // ===== 方法调用 =====

    /** PF-017-08：直接调用零参方法，理论下界。 */
    @Benchmark
    public int directCallZeroArg() {
        return entity.zeroArg();
    }

    /** PF-017-08：直接调用一参方法，理论下界。 */
    @Benchmark
    public int directCallOneArg() {
        return entity.oneArg(WRITE_INT);
    }

    /** PF-017-09：传统反射调用零参方法（{@code Method.invoke}，无参时不装配 Object[]）。 */
    @Benchmark
    public int reflectCallZeroArg() throws ReflectiveOperationException {
        return (Integer) ZERO_ARG_METHOD.invoke(entity);
    }

    /** PF-017-09：传统反射调用一参方法（每次装配 {@code Object[]}，int 入参装箱）。 */
    @Benchmark
    public int reflectCallOneArg() throws ReflectiveOperationException {
        return (Integer) ONE_ARG_METHOD.invoke(entity, WRITE_INT);
    }

    /** PF-017-10：MethodHandle 零参方法，{@code invokeExact} 精确签名。 */
    @Benchmark
    public int mhExactZeroArg() throws Throwable {
        return (int) EXACT_ZERO_ARG.invokeExact(entity);
    }

    /** PF-017-10：MethodHandle 一参方法，{@code invokeExact} 精确签名。 */
    @Benchmark
    public int mhExactOneArg() throws Throwable {
        return (int) EXACT_ONE_ARG.invokeExact(entity, WRITE_INT);
    }

    /** PF-017-11：MethodHandle 零参方法，{@code invoke} 签名多态，调用点类型与句柄一致。 */
    @Benchmark
    public int mhInvokeZeroArg() throws Throwable {
        return (int) INVOKE_ZERO_ARG.invoke(entity);
    }

    /** PF-017-11：MethodHandle 一参方法，{@code invoke} 签名多态，调用点类型与句柄一致。 */
    @Benchmark
    public int mhInvokeOneArg() throws Throwable {
        return (int) INVOKE_ONE_ARG.invoke(entity, WRITE_INT);
    }

    /** PF-017-12：MethodHandle 零参方法，{@code asType} 到 {@code (Object)Object} 的泛型形态。 */
    @Benchmark
    public Object mhGenericZeroArg() throws Throwable {
        return GENERIC_ZERO_ARG.invoke(entityAsObject);
    }

    /** PF-017-12：MethodHandle 一参方法，泛型形态叠加 int 入参装箱与返回值装箱。 */
    @Benchmark
    public Object mhGenericOneArg() throws Throwable {
        return GENERIC_ONE_ARG.invoke(entity, WRITE_INT);
    }

    /** PF-017-13：MethodHandle 零参方法，{@code invokeWithArguments} 变长形态（装配空 Object[]）。 */
    @Benchmark
    public int mhVarargsZeroArg() throws Throwable {
        return (Integer) EXACT_ZERO_ARG.invokeWithArguments(entity);
    }

    /** PF-017-13：MethodHandle 一参方法，{@code invokeWithArguments} 变长形态（装配 Object[]、入参装箱）。 */
    @Benchmark
    public int mhVarargsOneArg() throws Throwable {
        return (Integer) EXACT_ONE_ARG.invokeWithArguments(entity, WRITE_INT);
    }

    // ===== 构造器实例化 =====

    /** PF-017-14：直接 {@code new} 无参构造器，理论下界。 */
    @Benchmark
    public HandleVsReflectEntity directNewNoArg() {
        return new HandleVsReflectEntity();
    }

    /** PF-017-14：直接 {@code new} 一参构造器，理论下界。 */
    @Benchmark
    public HandleVsReflectEntity directNewOneArg() {
        return new HandleVsReflectEntity(WRITE_INT);
    }

    /** PF-017-15：传统反射无参构造器（{@code Constructor.newInstance}）。 */
    @Benchmark
    public HandleVsReflectEntity reflectNewNoArg() throws ReflectiveOperationException {
        return NO_ARG_CONSTRUCTOR.newInstance();
    }

    /** PF-017-15：传统反射一参构造器（int 入参装箱）。 */
    @Benchmark
    public HandleVsReflectEntity reflectNewOneArg() throws ReflectiveOperationException {
        return ONE_ARG_CONSTRUCTOR.newInstance(WRITE_INT);
    }

    /** PF-017-16：MethodHandle 无参构造器，{@code invokeExact} 精确签名。 */
    @Benchmark
    public HandleVsReflectEntity mhExactNewNoArg() throws Throwable {
        return (HandleVsReflectEntity) EXACT_NEW_NO_ARG.invokeExact();
    }

    /** PF-017-16：MethodHandle 一参构造器，{@code invokeExact} 精确签名。 */
    @Benchmark
    public HandleVsReflectEntity mhExactNewOneArg() throws Throwable {
        return (HandleVsReflectEntity) EXACT_NEW_ONE_ARG.invokeExact(WRITE_INT);
    }

    /** PF-017-17：MethodHandle 无参构造器，{@code invoke} 签名多态。 */
    @Benchmark
    public HandleVsReflectEntity mhInvokeNewNoArg() throws Throwable {
        return (HandleVsReflectEntity) INVOKE_NEW_NO_ARG.invoke();
    }

    /** PF-017-17：MethodHandle 一参构造器，{@code invoke} 签名多态。 */
    @Benchmark
    public HandleVsReflectEntity mhInvokeNewOneArg() throws Throwable {
        return (HandleVsReflectEntity) INVOKE_NEW_ONE_ARG.invoke(WRITE_INT);
    }

    /** PF-017-18：MethodHandle 一参构造器，{@code asType} 到 {@code (Object)Object} 的泛型形态。 */
    @Benchmark
    public Object mhGenericNewOneArg() throws Throwable {
        return GENERIC_NEW_ONE_ARG.invoke(WRITE_INT);
    }

    /** PF-017-19：MethodHandle 无参构造器，{@code invokeWithArguments} 变长形态（装配空 Object[]）。 */
    @Benchmark
    public Object mhVarargsNewNoArg() throws Throwable {
        return EXACT_NEW_NO_ARG.invokeWithArguments();
    }

    /** PF-017-19：MethodHandle 一参构造器，{@code invokeWithArguments} 变长形态（入参装箱、装配 Object[]）。 */
    @Benchmark
    public Object mhVarargsNewOneArg() throws Throwable {
        return EXACT_NEW_ONE_ARG.invokeWithArguments(WRITE_INT);
    }

    /**
     * 独立运行本基准。
     *
     * @param args JMH 参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{HandleVsReflectBenchmark.class.getName()});
    }
}
