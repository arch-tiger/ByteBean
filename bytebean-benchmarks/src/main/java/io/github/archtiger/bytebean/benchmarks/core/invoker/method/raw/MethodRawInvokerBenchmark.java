package io.github.archtiger.bytebean.benchmarks.core.invoker.method.raw;

import com.esotericsoftware.reflectasm.MethodAccess;
import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.bytecode.method.MethodByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.invoker.method.RawMethodInvoker;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;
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
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 单次 getter / setter 裸调用机制基准（JMH 用例 PF-009，机制层）。
 * <p>
 * ByteBean 侧用 {@link MethodByteCodeInvokerGenerator} 产出的裸 {@link RawMethodInvoker}：
 * 方法体只含实例 checkcast + tableswitch，不经过 {@code MethodAccessors} 的统一索引路由、
 * 入口归属校验与 ClassCastException 包装。一次基准只做一次调用，与 REFLECT / METHODHANDLE /
 * REFLECTASM 同构对比，回答「方法分派机制本身是否比反射慢」。
 * <p>
 * 与 API 层 {@code MethodInvoker100Benchmark} 的数据不得混比；差值即聚合层功能开销。
 * 用例定义见 {@code docs/core/性能基准/MethodRawInvokerJMH性能基准用例.md}。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class MethodRawInvokerBenchmark {

    private static final String FIELD_NAME = "field5";
    private static final String GETTER_NAME = "getField5";
    private static final String SETTER_NAME = "setField5";
    /** field5 为 Integer 类型，写入值预装箱避免基准内构造临时对象。 */
    private static final Integer WRITE_VALUE = 100;

    private Field100Entity entity;
    private Method reflectGetter;
    private Method reflectSetter;
    private Object[] setterArgs;
    private static final Object[] NO_ARGS = new Object[0];
    private MethodHandle getterHandle;
    private MethodHandle setterHandle;
    private VarHandle readBackHandle;
    private MethodAccess reflectasmMethodAccess;
    private int reflectasmGetterIndex;
    private int reflectasmSetterIndex;
    private RawMethodInvoker rawMethodInvoker;
    private int rawGetterIndex;
    private int rawSetterIndex;

    /**
     * 准备实体、反射方法、句柄、ReflectASM 索引与 ByteBean 裸生成类实例。
     * getter / setter 的裸局部索引分别取自 method0List / method1List 的下标，与生成器同源。
     *
     * @throws ReflectiveOperationException 方法解析或裸类实例化失败时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        final Class<?> entityClass = Field100Entity.class;
        entity = new Field100Entity();
        final Class<?> fieldType = entityClass.getDeclaredField(FIELD_NAME).getType();
        readBackHandle = MethodHandles.privateLookupIn(entityClass, MethodHandles.lookup())
                .findVarHandle(entityClass, FIELD_NAME, fieldType);

        reflectGetter = entityClass.getMethod(GETTER_NAME);
        reflectSetter = entityClass.getMethod(SETTER_NAME, fieldType);
        setterArgs = new Object[]{WRITE_VALUE};

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        getterHandle = lookup.unreflect(reflectGetter)
                .asType(MethodType.methodType(Object.class, entityClass));
        setterHandle = lookup.unreflect(reflectSetter)
                .asType(MethodType.methodType(void.class, entityClass, Object.class));

        reflectasmMethodAccess = MethodAccess.get(entityClass);
        reflectasmGetterIndex = reflectasmMethodAccess.getIndex(GETTER_NAME);
        reflectasmSetterIndex = reflectasmMethodAccess.getIndex(SETTER_NAME, fieldType);
        if (reflectasmGetterIndex < 0 || reflectasmSetterIndex < 0) {
            throw new IllegalStateException("Cannot find getter/setter by ReflectASM: " + FIELD_NAME);
        }

        final ByteCodeGenerateResult<Class<? extends RawMethodInvoker>> result =
                MethodByteCodeInvokerGenerator.generateClass(entityClass);
        if (!result.ok()) {
            throw new IllegalStateException("Cannot generate raw MethodInvoker for " + entityClass.getName());
        }
        rawMethodInvoker = result.invokerClass().getDeclaredConstructor().newInstance();

        final MethodGroup group = MethodGroup.of(entityClass).filterDeclared(entityClass);
        rawGetterIndex = indexOfMethod(group.method0List(), GETTER_NAME);
        rawSetterIndex = indexOfMethod(group.method1List(), SETTER_NAME);
        if (rawGetterIndex < 0 || rawSetterIndex < 0) {
            throw new IllegalStateException("Cannot resolve raw local index for: " + FIELD_NAME);
        }
        // 校验裸类入口索引确实指向被测 getter，解析错位时快速失败，避免产出误导性数据
        entity.setField5(WRITE_VALUE);
        if (!WRITE_VALUE.equals(rawMethodInvoker.invoke(rawGetterIndex, entity))) {
            throw new IllegalStateException("Raw getter index mismatch for: " + GETTER_NAME);
        }
    }

    /**
     * 在条目列表中按方法名查下标，下标即生成器 tableswitch 的局部入口序号。
     *
     * @param list       方法条目列表
     * @param methodName 目标方法名
     * @return 列表下标；未找到返回 -1
     */
    private static int indexOfMethod(List<MethodIdentify> list, String methodName) {
        for (int i = 0; i < list.size(); i++) {
            if (methodName.equals(list.get(i).access().method().getName())) {
                return i;
            }
        }
        return -1;
    }

    /** PF-009-06：直接调用 getter，理论下界。 */
    @Benchmark
    public Object directGet() {
        return entity.getField5();
    }

    /** PF-009-06：直接调用 setter，统一句柄回读。 */
    @Benchmark
    public void directSet(Blackhole blackhole) {
        entity.setField5(WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /** PF-009-03：传统反射读。 */
    @Benchmark
    public Object reflectGet() throws ReflectiveOperationException {
        return reflectGetter.invoke(entity, NO_ARGS);
    }

    /** PF-009-03：传统反射写。 */
    @Benchmark
    public void reflectSet(Blackhole blackhole) throws ReflectiveOperationException {
        reflectSetter.invoke(entity, setterArgs);
        blackhole.consume(readBackHandle.get(entity));
    }

    /** PF-009-04：MethodHandle 读，invokeExact 与句柄签名精确匹配。 */
    @Benchmark
    public Object methodHandleGet() throws Throwable {
        return getterHandle.invokeExact(entity);
    }

    /** PF-009-04：MethodHandle 写，invokeExact 与句柄签名精确匹配。 */
    @Benchmark
    public void methodHandleSet(Blackhole blackhole) throws Throwable {
        setterHandle.invokeExact(entity, (Object) WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    /** PF-009-05：ReflectASM 按索引读。 */
    @Benchmark
    public Object reflectasmGet() {
        return reflectasmMethodAccess.invoke(entity, reflectasmGetterIndex, NO_ARGS);
    }

    /** PF-009-05：ReflectASM 按索引写，复用预分配参数数组。 */
    @Benchmark
    public void reflectasmSet(Blackhole blackhole) {
        reflectasmMethodAccess.invoke(entity, reflectasmSetterIndex, setterArgs);
        blackhole.consume(readBackHandle.get(entity));
    }

    /** PF-009-01：ByteBean 裸生成类 0 参入口调用 getter。 */
    @Benchmark
    public Object byteBeanRawGet() {
        return rawMethodInvoker.invoke(rawGetterIndex, entity);
    }

    /** PF-009-02：ByteBean 裸生成类 1 参入口调用 setter，统一句柄回读。 */
    @Benchmark
    public void byteBeanRawSet(Blackhole blackhole) {
        rawMethodInvoker.invoke1(rawSetterIndex, entity, WRITE_VALUE);
        blackhole.consume(readBackHandle.get(entity));
    }

    public static void main(String[] args) throws Exception {
        org.openjdk.jmh.Main.main(new String[]{MethodRawInvokerBenchmark.class.getName()});
    }
}
