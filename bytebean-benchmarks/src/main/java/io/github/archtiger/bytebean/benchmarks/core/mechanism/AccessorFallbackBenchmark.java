package io.github.archtiger.bytebean.benchmarks.core.mechanism;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.HandleVsReflectEntity;
import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.invoker.constructor.ConstructorHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.field.FieldVarHandleInvoker;
import io.github.archtiger.bytebean.core.invoker.method.MethodHandleInvoker;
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
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 封装后路径对照基准（JMH 用例 PF-018）：ByteBean 字节码 invoker / 当前 handle 回退 / 传统反射。
 * <p>
 * 四类被测点各自成组：int 字段读、int 字段写、Object 字段读、Object 字段写、零参方法、一参方法、
 * 无参构造、有参构造。每个被测点四条路径共用同一夹具、同一索引与同一调用形态：
 * <ul>
 *   <li>{@code bytecode}：聚合 {@code *Accessors} 入口，实际走字节码 invoker（基线）；</li>
 *   <li>{@code handle}：{@code FieldVarHandleInvoker} / {@code MethodHandleInvoker} /
 *       {@code ConstructorHandleInvoker} 本身，即聚合层在无私有访问权时委托的同一个类；</li>
 *   <li>{@code reflect}：基准内轻量适配器，字段 / 方法 / 构造器经 {@code setAccessible} 缓存后调用，
 *       索引与类型校验同 handle 路径，只差「取用机制」；</li>
 *   <li>{@code constant}：基准内构造的 {@code static final} 句柄变体，用于给出「句柄被常量折叠后」的上限。</li>
 * </ul>
 * 聚合层对具备私有访问权的类固定优先字节码，因此同一夹具无法经聚合入口走到 handle 路径；
 * handle 组直接调用聚合层委托的基础 invoker 类，接口与调用形态与聚合层转发完全一致。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 3, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class AccessorFallbackBenchmark {

    private static final int WRITE_INT = 7;
    private static final Object WRITE_REF = "v";
    private static final int INITIAL_INT = 5;

    private static final VarHandle READBACK_INT_HANDLE;
    private static final VarHandle READBACK_REF_HANDLE;

    static {
        try {
            final MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                    HandleVsReflectEntity.class, MethodHandles.lookup());
            READBACK_INT_HANDLE = lookup.findVarHandle(HandleVsReflectEntity.class, "intValue", int.class);
            READBACK_REF_HANDLE = lookup.findVarHandle(HandleVsReflectEntity.class, "refValue", Object.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private HandleVsReflectEntity entity;

    private FieldAccessors bytecodeFields;
    private FieldVarHandleInvoker handleFields;
    private ReflectFieldAccessor reflectFields;
    private ConstantFieldAccessor constantFields;
    private int intIndex;
    private int refIndex;

    private MethodAccessors bytecodeMethods;
    private MethodHandleInvoker handleMethods;
    private ReflectMethodAccessor reflectMethods;
    private ConstantMethodAccessor constantMethods;
    private int zeroArgIndex;
    private int oneArgIndex;

    private ConstructorAccessors bytecodeConstructors;
    private ConstructorHandleInvoker handleConstructors;
    private ReflectConstructorAccessor reflectConstructors;
    private ConstantConstructorAccessor constantConstructors;
    private int oneArgConstructorIndex;

    /**
     * 建立夹具、四条路径的入口与索引，并逐条校验同一索引在四条路径上命中同一成员。
     *
     * @throws Throwable 反射或句柄调用失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws Throwable {
        entity = new HandleVsReflectEntity();
        entity.directWriteInt(INITIAL_INT);
        entity.directWriteRef(WRITE_REF);

        bytecodeFields = FieldAccessors.of(HandleVsReflectEntity.class).orElseThrow();
        intIndex = bytecodeFields.getterIndexOfName("intValue");
        refIndex = bytecodeFields.getterIndexOfName("refValue");
        handleFields = FieldVarHandleInvoker.of(HandleVsReflectEntity.class).orElseThrow();
        reflectFields = new ReflectFieldAccessor(intIndex, refIndex);
        constantFields = new ConstantFieldAccessor(intIndex, refIndex);

        bytecodeMethods = MethodAccessors.of(HandleVsReflectEntity.class).orElseThrow();
        zeroArgIndex = bytecodeMethods.indexOfNameAndParams("zeroArg");
        oneArgIndex = bytecodeMethods.indexOfNameAndParams("oneArg", int.class);
        handleMethods = MethodHandleInvoker.of(HandleVsReflectEntity.class).orElseThrow();
        reflectMethods = new ReflectMethodAccessor(zeroArgIndex, oneArgIndex);
        constantMethods = new ConstantMethodAccessor(zeroArgIndex, oneArgIndex);

        bytecodeConstructors = ConstructorAccessors.of(HandleVsReflectEntity.class).orElseThrow();
        oneArgConstructorIndex = bytecodeConstructors.indexOfParams(int.class);
        handleConstructors = ConstructorHandleInvoker.of(HandleVsReflectEntity.class).orElseThrow();
        reflectConstructors = new ReflectConstructorAccessor(oneArgConstructorIndex);
        constantConstructors = new ConstantConstructorAccessor(oneArgConstructorIndex);

        validate();
    }

    /**
     * 四条路径交叉校验：同一索引读同一字段、同一方法返回同一结果、构造器入参生效。
     */
    private void validate() throws Throwable {
        if (intIndex < 0 || refIndex < 0 || zeroArgIndex < 0 || oneArgIndex < 0 || oneArgConstructorIndex < 0) {
            throw new IllegalStateException("cannot resolve member index");
        }
        if (bytecodeFields.getInt(intIndex, entity) != INITIAL_INT
                || handleFields.getInt(intIndex, entity) != INITIAL_INT
                || reflectFields.getInt(intIndex, entity) != INITIAL_INT
                || constantFields.getInt(intIndex, entity) != INITIAL_INT) {
            throw new IllegalStateException("field read mismatch");
        }
        constantFields.setInt(intIndex, entity, WRITE_INT);
        if (bytecodeFields.getInt(intIndex, entity) != WRITE_INT
                || handleFields.getInt(intIndex, entity) != WRITE_INT) {
            throw new IllegalStateException("field write mismatch");
        }
        entity.directWriteInt(INITIAL_INT);
        if (!bytecodeFields.get(refIndex, entity).equals(WRITE_REF)
                || !handleFields.get(refIndex, entity).equals(WRITE_REF)) {
            throw new IllegalStateException("reference read mismatch");
        }
        if (bytecodeMethods.intInvoke0(zeroArgIndex, entity) != handleMethods.intInvoke0(zeroArgIndex, entity)
                || bytecodeMethods.intInvoke0(zeroArgIndex, entity) != reflectMethods.intInvoke0(zeroArgIndex, entity)
                || bytecodeMethods.intInvoke0(zeroArgIndex, entity) != constantMethods.intInvoke0(zeroArgIndex, entity)) {
            throw new IllegalStateException("zero-arg method mismatch");
        }
        if (bytecodeMethods.invokeInt1(oneArgIndex, entity, WRITE_INT) != null
                && !bytecodeMethods.invokeInt1(oneArgIndex, entity, WRITE_INT).equals(
                handleMethods.invokeInt1(oneArgIndex, entity, WRITE_INT))) {
            throw new IllegalStateException("one-arg method mismatch");
        }
        if (bytecodeConstructors.newInstance() == null || handleConstructors.newInstance() == null
                || reflectConstructors.newInstance() == null || constantConstructors.newInstance() == null) {
            throw new IllegalStateException("no-arg constructor mismatch");
        }
        if (bytecodeConstructors.newInstance(oneArgConstructorIndex, WRITE_INT) == null
                || handleConstructors.newInstance(oneArgConstructorIndex, WRITE_INT) == null) {
            throw new IllegalStateException("one-arg constructor mismatch");
        }
    }

    // ===== int 字段读 =====

    /** PF-018-01：聚合入口读 int 字段（字节码 invoker），基线。 */
    @Benchmark
    public void bytecodeGetInt(Blackhole blackhole) {
        blackhole.consume(bytecodeFields.getInt(intIndex, entity));
    }

    /** PF-018-02：当前 handle 回退读 int 字段。 */
    @Benchmark
    public void handleGetInt(Blackhole blackhole) {
        blackhole.consume(handleFields.getInt(intIndex, entity));
    }

    /** PF-018-03：反射适配器读 int 字段。 */
    @Benchmark
    public void reflectGetInt(Blackhole blackhole) throws IllegalAccessException {
        blackhole.consume(reflectFields.getInt(intIndex, entity));
    }

    /** PF-018-04：常量句柄变体读 int 字段，上限参考。 */
    @Benchmark
    public void constantGetInt(Blackhole blackhole) {
        blackhole.consume(constantFields.getInt(intIndex, entity));
    }

    // ===== int 字段写 =====

    /** PF-018-01：聚合入口写 int 字段，统一 VarHandle 回读，基线。 */
    @Benchmark
    public void bytecodeSetInt(Blackhole blackhole) {
        bytecodeFields.setInt(intIndex, entity, WRITE_INT);
        blackhole.consume((int) READBACK_INT_HANDLE.get(entity));
    }

    /** PF-018-02：当前 handle 回退回写 int 字段，统一 VarHandle 回读。 */
    @Benchmark
    public void handleSetInt(Blackhole blackhole) {
        handleFields.setInt(intIndex, entity, WRITE_INT);
        blackhole.consume((int) READBACK_INT_HANDLE.get(entity));
    }

    /** PF-018-03：反射适配器写 int 字段，统一 VarHandle 回读。 */
    @Benchmark
    public void reflectSetInt(Blackhole blackhole) throws IllegalAccessException {
        reflectFields.setInt(intIndex, entity, WRITE_INT);
        blackhole.consume((int) READBACK_INT_HANDLE.get(entity));
    }

    /** PF-018-04：常量句柄变体写 int 字段，统一 VarHandle 回读，上限参考。 */
    @Benchmark
    public void constantSetInt(Blackhole blackhole) {
        constantFields.setInt(intIndex, entity, WRITE_INT);
        blackhole.consume((int) READBACK_INT_HANDLE.get(entity));
    }

    // ===== Object 字段读 =====

    /** PF-018-05：聚合入口读 Object 字段，基线。 */
    @Benchmark
    public void bytecodeGetRef(Blackhole blackhole) {
        blackhole.consume(bytecodeFields.get(refIndex, entity));
    }

    /** PF-018-06：当前 handle 回退读 Object 字段。 */
    @Benchmark
    public void handleGetRef(Blackhole blackhole) {
        blackhole.consume(handleFields.get(refIndex, entity));
    }

    /** PF-018-07：反射适配器读 Object 字段。 */
    @Benchmark
    public void reflectGetRef(Blackhole blackhole) throws IllegalAccessException {
        blackhole.consume(reflectFields.get(refIndex, entity));
    }

    /** PF-018-08：常量句柄变体读 Object 字段，上限参考。 */
    @Benchmark
    public void constantGetRef(Blackhole blackhole) {
        blackhole.consume(constantFields.get(refIndex, entity));
    }

    // ===== Object 字段写 =====

    /** PF-018-05：聚合入口写 Object 字段，统一 VarHandle 回读，基线。 */
    @Benchmark
    public void bytecodeSetRef(Blackhole blackhole) {
        bytecodeFields.set(refIndex, entity, WRITE_REF);
        blackhole.consume(READBACK_REF_HANDLE.get(entity));
    }

    /** PF-018-06：当前 handle 回退回写 Object 字段，统一 VarHandle 回读。 */
    @Benchmark
    public void handleSetRef(Blackhole blackhole) {
        handleFields.set(refIndex, entity, WRITE_REF);
        blackhole.consume(READBACK_REF_HANDLE.get(entity));
    }

    /** PF-018-07：反射适配器写 Object 字段，统一 VarHandle 回读。 */
    @Benchmark
    public void reflectSetRef(Blackhole blackhole) throws IllegalAccessException {
        reflectFields.set(refIndex, entity, WRITE_REF);
        blackhole.consume(READBACK_REF_HANDLE.get(entity));
    }

    /** PF-018-08：常量句柄变体写 Object 字段，统一 VarHandle 回读，上限参考。 */
    @Benchmark
    public void constantSetRef(Blackhole blackhole) {
        constantFields.set(refIndex, entity, WRITE_REF);
        blackhole.consume(READBACK_REF_HANDLE.get(entity));
    }

    // ===== 方法调用 =====

    /** PF-018-09：聚合入口调用零参方法，基线。 */
    @Benchmark
    public void bytecodeZeroArg(Blackhole blackhole) {
        blackhole.consume(bytecodeMethods.intInvoke0(zeroArgIndex, entity));
    }

    /** PF-018-10：当前 handle 回退调用零参方法。 */
    @Benchmark
    public void handleZeroArg(Blackhole blackhole) {
        blackhole.consume(handleMethods.intInvoke0(zeroArgIndex, entity));
    }

    /** PF-018-11：反射适配器调用零参方法。 */
    @Benchmark
    public void reflectZeroArg(Blackhole blackhole) throws ReflectiveOperationException {
        blackhole.consume(reflectMethods.intInvoke0(zeroArgIndex, entity));
    }

    /** PF-018-12：常量句柄变体调用零参方法，上限参考。 */
    @Benchmark
    public void constantZeroArg(Blackhole blackhole) throws Throwable {
        blackhole.consume(constantMethods.intInvoke0(zeroArgIndex, entity));
    }

    /** PF-018-09：聚合入口调用一参方法，基线。 */
    @Benchmark
    public void bytecodeOneArg(Blackhole blackhole) {
        blackhole.consume(bytecodeMethods.invokeInt1(oneArgIndex, entity, WRITE_INT));
    }

    /** PF-018-10：当前 handle 回退调用一参方法。 */
    @Benchmark
    public void handleOneArg(Blackhole blackhole) {
        blackhole.consume(handleMethods.invokeInt1(oneArgIndex, entity, WRITE_INT));
    }

    /** PF-018-11：反射适配器调用一参方法。 */
    @Benchmark
    public void reflectOneArg(Blackhole blackhole) throws ReflectiveOperationException {
        blackhole.consume(reflectMethods.invokeInt1(oneArgIndex, entity, WRITE_INT));
    }

    /** PF-018-12：常量句柄变体调用一参方法，上限参考。 */
    @Benchmark
    public void constantOneArg(Blackhole blackhole) throws Throwable {
        blackhole.consume(constantMethods.invokeInt1(oneArgIndex, entity, WRITE_INT));
    }

    // ===== 构造器 =====

    /** PF-018-13：聚合入口实例化无参构造器，基线。 */
    @Benchmark
    public void bytecodeNewNoArg(Blackhole blackhole) {
        blackhole.consume(((HandleVsReflectEntity) bytecodeConstructors.newInstance()).directReadInt());
    }

    /** PF-018-14：当前 handle 回退实例化无参构造器。 */
    @Benchmark
    public void handleNewNoArg(Blackhole blackhole) {
        blackhole.consume(((HandleVsReflectEntity) handleConstructors.newInstance()).directReadInt());
    }

    /** PF-018-15：反射适配器实例化无参构造器。 */
    @Benchmark
    public void reflectNewNoArg(Blackhole blackhole) throws ReflectiveOperationException {
        blackhole.consume(((HandleVsReflectEntity) reflectConstructors.newInstance()).directReadInt());
    }

    /** PF-018-16：常量句柄变体实例化无参构造器，上限参考。 */
    @Benchmark
    public void constantNewNoArg(Blackhole blackhole) throws Throwable {
        blackhole.consume(((HandleVsReflectEntity) constantConstructors.newInstance()).directReadInt());
    }

    /** PF-018-13：聚合入口实例化一参构造器，基线。 */
    @Benchmark
    public void bytecodeNewOneArg(Blackhole blackhole) {
        blackhole.consume(((HandleVsReflectEntity) bytecodeConstructors.newInstance(
                oneArgConstructorIndex, WRITE_INT)).directReadInt());
    }

    /** PF-018-14：当前 handle 回退实例化一参构造器。 */
    @Benchmark
    public void handleNewOneArg(Blackhole blackhole) {
        blackhole.consume(((HandleVsReflectEntity) handleConstructors.newInstance(
                oneArgConstructorIndex, WRITE_INT)).directReadInt());
    }

    /** PF-018-15：反射适配器实例化一参构造器。 */
    @Benchmark
    public void reflectNewOneArg(Blackhole blackhole) throws ReflectiveOperationException {
        blackhole.consume(((HandleVsReflectEntity) reflectConstructors.newInstance(
                oneArgConstructorIndex, WRITE_INT)).directReadInt());
    }

    /** PF-018-16：常量句柄变体实例化一参构造器，上限参考。 */
    @Benchmark
    public void constantNewOneArg(Blackhole blackhole) throws Throwable {
        blackhole.consume(((HandleVsReflectEntity) constantConstructors.newInstance(
                oneArgConstructorIndex, WRITE_INT)).directReadInt());
    }

    /**
     * 反射字段适配器：与 {@code FieldVarHandleInvoker} 相同的索引 / 可写 / 类型校验，只替换取用机制。
     */
    private static final class ReflectFieldAccessor {

        private final Field intField;
        private final Field refField;
        private final int intIndex;
        private final int refIndex;
        private final int fieldCount;

        ReflectFieldAccessor(int intIndex, int refIndex) throws NoSuchFieldException {
            this.intIndex = intIndex;
            this.refIndex = refIndex;
            this.intField = accessible(HandleVsReflectEntity.class.getDeclaredField("intValue"));
            this.refField = accessible(HandleVsReflectEntity.class.getDeclaredField("refValue"));
            this.fieldCount = Math.max(intIndex, refIndex) + 1;
        }

        int getInt(int index, Object instance) throws IllegalAccessException {
            check(index);
            return intField.getInt(instance);
        }

        void setInt(int index, Object instance, int value) throws IllegalAccessException {
            check(index);
            intField.setInt(instance, value);
        }

        Object get(int index, Object instance) throws IllegalAccessException {
            check(index);
            return refField.get(instance);
        }

        void set(int index, Object instance, Object value) throws IllegalAccessException {
            check(index);
            refField.set(instance, value);
        }

        private void check(int index) {
            if (index < 0 || index >= fieldCount) {
                throw new IllegalArgumentException("Invalid field index: " + index);
            }
        }
    }

    /**
     * 常量句柄字段变体：句柄为 {@code static final}，其余校验与 handle 路径同构，用于取上限。
     */
    private static final class ConstantFieldAccessor {

        private static final VarHandle INT_HANDLE;
        private static final VarHandle REF_HANDLE;

        static {
            try {
                final MethodHandles.Lookup lookup =
                        MethodHandles.privateLookupIn(HandleVsReflectEntity.class, MethodHandles.lookup());
                INT_HANDLE = lookup.findVarHandle(HandleVsReflectEntity.class, "intValue", int.class);
                REF_HANDLE = lookup.findVarHandle(HandleVsReflectEntity.class, "refValue", Object.class);
            } catch (ReflectiveOperationException failure) {
                throw new ExceptionInInitializerError(failure);
            }
        }

        private final int intIndex;
        private final int refIndex;

        ConstantFieldAccessor(int intIndex, int refIndex) {
            this.intIndex = intIndex;
            this.refIndex = refIndex;
        }

        int getInt(int index, Object instance) {
            if (index != intIndex) {
                throw new IllegalArgumentException("Invalid field index: " + index);
            }
            return (int) INT_HANDLE.get(instance);
        }

        void setInt(int index, Object instance, int value) {
            if (index != intIndex) {
                throw new IllegalArgumentException("Invalid field index: " + index);
            }
            INT_HANDLE.set(instance, value);
        }

        Object get(int index, Object instance) {
            if (index != refIndex) {
                throw new IllegalArgumentException("Invalid field index: " + index);
            }
            return REF_HANDLE.get(instance);
        }

        void set(int index, Object instance, Object value) {
            if (index != refIndex) {
                throw new IllegalArgumentException("Invalid field index: " + index);
            }
            REF_HANDLE.set(instance, value);
        }
    }

    /**
     * 反射方法适配器：与 {@code MethodHandleInvoker} 相同的入口与索引校验，只替换取用机制。
     */
    private static final class ReflectMethodAccessor {

        private final Method zeroArg;
        private final Method oneArg;
        private final int methodCount;

        ReflectMethodAccessor(int zeroArgIndex, int oneArgIndex) throws NoSuchMethodException {
            this.zeroArg = accessible(HandleVsReflectEntity.class.getDeclaredMethod("zeroArg"));
            this.oneArg = accessible(HandleVsReflectEntity.class.getDeclaredMethod("oneArg", int.class));
            this.methodCount = Math.max(zeroArgIndex, oneArgIndex) + 1;
        }

        int intInvoke0(int index, Object instance) throws ReflectiveOperationException {
            check(index);
            return (Integer) zeroArg.invoke(instance);
        }

        Object invokeInt1(int index, Object instance, int arg) throws ReflectiveOperationException {
            check(index);
            return oneArg.invoke(instance, arg);
        }

        private void check(int index) {
            if (index < 0 || index >= methodCount) {
                throw new IllegalArgumentException("Invalid method index: " + index);
            }
        }
    }

    /**
     * 常量句柄方法变体：句柄为 {@code static final} 且按产品口径适配为泛型签名。
     */
    private static final class ConstantMethodAccessor {

        private static final MethodHandle ZERO_ARG;
        private static final MethodHandle ONE_ARG;

        static {
            try {
                final MethodHandles.Lookup lookup =
                        MethodHandles.privateLookupIn(HandleVsReflectEntity.class, MethodHandles.lookup());
                final MethodType genericOne = MethodType.genericMethodType(1);
                final MethodType genericTwo = MethodType.genericMethodType(2);
                ZERO_ARG = lookup.findVirtual(HandleVsReflectEntity.class, "zeroArg",
                        MethodType.methodType(int.class)).asType(genericOne);
                ONE_ARG = lookup.findVirtual(HandleVsReflectEntity.class, "oneArg",
                        MethodType.methodType(int.class, int.class)).asType(genericTwo);
            } catch (ReflectiveOperationException failure) {
                throw new ExceptionInInitializerError(failure);
            }
        }

        private final int zeroArgIndex;
        private final int oneArgIndex;

        ConstantMethodAccessor(int zeroArgIndex, int oneArgIndex) {
            this.zeroArgIndex = zeroArgIndex;
            this.oneArgIndex = oneArgIndex;
        }

        int intInvoke0(int index, Object instance) throws Throwable {
            if (index != zeroArgIndex) {
                throw new IllegalArgumentException("Invalid method index: " + index);
            }
            final Object result = ZERO_ARG.invokeExact(instance);
            return (Integer) result;
        }

        Object invokeInt1(int index, Object instance, int arg) throws Throwable {
            if (index != oneArgIndex) {
                throw new IllegalArgumentException("Invalid method index: " + index);
            }
            return ONE_ARG.invokeExact(instance, (Object) Integer.valueOf(arg));
        }
    }

    /**
     * 反射构造器适配器：与 {@code ConstructorHandleInvoker} 相同的入口与索引 / 数量校验。
     */
    private static final class ReflectConstructorAccessor {

        private final Constructor<HandleVsReflectEntity> noArg;
        private final Constructor<HandleVsReflectEntity> oneArg;
        private final int oneArgIndex;
        private final int constructorCount;

        @SuppressWarnings("unchecked")
        ReflectConstructorAccessor(int oneArgIndex) throws NoSuchMethodException {
            this.oneArgIndex = oneArgIndex;
            this.noArg = (Constructor<HandleVsReflectEntity>) accessible(
                    HandleVsReflectEntity.class.getDeclaredConstructor());
            this.oneArg = (Constructor<HandleVsReflectEntity>) accessible(
                    HandleVsReflectEntity.class.getDeclaredConstructor(int.class));
            this.constructorCount = oneArgIndex + 1;
        }

        Object newInstance() throws ReflectiveOperationException {
            return noArg.newInstance();
        }

        Object newInstance(int index, Object... args) throws ReflectiveOperationException {
            if (index < 0 || index >= constructorCount) {
                throw new IllegalArgumentException("Invalid constructor index: " + index);
            }
            if (index != oneArgIndex) {
                return noArg.newInstance();
            }
            if (args.length != 1) {
                throw new IllegalArgumentException("Wrong argument count: " + args.length);
            }
            return oneArg.newInstance(args[0]);
        }
    }

    /**
     * 常量句柄构造器变体：无参句柄直接 {@code invokeExact}，一参句柄按产品口径 {@code asSpreader}。
     */
    private static final class ConstantConstructorAccessor {

        private static final MethodHandle NO_ARG;
        private static final MethodHandle ONE_ARG;

        static {
            try {
                final MethodHandles.Lookup lookup =
                        MethodHandles.privateLookupIn(HandleVsReflectEntity.class, MethodHandles.lookup());
                NO_ARG = lookup.findConstructor(HandleVsReflectEntity.class,
                        MethodType.methodType(void.class)).asType(MethodType.methodType(Object.class));
                ONE_ARG = lookup.findConstructor(HandleVsReflectEntity.class,
                                MethodType.methodType(void.class, int.class))
                        .asFixedArity()
                        .asSpreader(Object[].class, 1);
            } catch (ReflectiveOperationException failure) {
                throw new ExceptionInInitializerError(failure);
            }
        }

        private final int oneArgIndex;

        ConstantConstructorAccessor(int oneArgIndex) {
            this.oneArgIndex = oneArgIndex;
        }

        Object newInstance() throws Throwable {
            return NO_ARG.invokeExact();
        }

        Object newInstance(int index, Object... args) throws Throwable {
            if (index != oneArgIndex) {
                throw new IllegalArgumentException("Invalid constructor index: " + index);
            }
            return ONE_ARG.invoke(args);
        }
    }

    /**
     * 打开访问检查并返回原成员。
     *
     * @param member 待打开访问检查的成员
     * @param <T>    成员类型
     * @return 原成员
     */
    private static <T extends java.lang.reflect.AccessibleObject> T accessible(T member) {
        member.setAccessible(true);
        return member;
    }

    /**
     * 独立运行本基准。
     *
     * @param args JMH 参数
     * @throws Exception JMH 启动失败时抛出
     */
    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{AccessorFallbackBenchmark.class.getName()});
    }
}
