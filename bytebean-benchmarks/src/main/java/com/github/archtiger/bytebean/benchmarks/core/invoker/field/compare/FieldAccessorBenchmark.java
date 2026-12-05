package com.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import cn.hutool.core.util.ReflectUtil;
import com.github.archtiger.bytebean.core.FieldAccessors;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.dynamic.scaffold.InstrumentedType;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.implementation.bytecode.ByteCodeAppender;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;
import net.bytebuddy.matcher.ElementMatchers;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import java.lang.invoke.*;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 私有字段读写访问器性能对比（JMH 用例 PF-001）。
 * <p>
 * 六种访问方式横向对比：直接调用、传统反射、Hutool ReflectUtil、VarHandle、MethodHandle、ByteBean Accessor；
 * 另保留 ByteBuddy 生成访问器与 LambdaMetafactory 作为历史对照。
 * 用例编号、规模与判定标准见 {@code docs/性能基准/FieldInvokerJMH性能基准用例.md}。
 */
@BenchmarkMode(Mode.AverageTime) // 测试平均耗时
@OutputTimeUnit(TimeUnit.NANOSECONDS) // 单位：纳秒
@State(Scope.Thread)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(1) // 派生1个独立JVM进程执行
@SuppressWarnings("unchecked")
public class FieldAccessorBenchmark {

    private static final String FIELD_NAME = "content";
    private static final String FIELD_DESCRIPTOR = "Ljava/lang/String;";
    private static final String DOCUMENT_INTERNAL_NAME = Type.getInternalName(Document.class);

    /**
     * 模拟业务文档实体，字段为 private，用于对比不同私有字段访问方式。
     */
    public static class Document {
        private String content;
        private int vectorId;

        public Document(String content, int vectorId) {
            this.content = content;
            this.vectorId = vectorId;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }
    }

    // ByteBuddy 生成的访问器需要实现的抽象协议
    public abstract static class ContentAccessor {
        public abstract String get(Document document);

        public abstract void set(Document document, String value);
    }

    private Document document;

    // 1. ByteBuddy 生成的访问器
    private ContentAccessor byteBuddyAccessor;

    // 2. 传统反射
    private Field reflectiveField;

    // 3. VarHandle
    private VarHandle contentVarHandle;

    // 4. LambdaMetafactory（历史对照）
    private Function<Document, String> lambdaGetter;
    private BiConsumer<Document, String> lambdaSetter;

    // 5. MethodHandle：JDK 9+ 方法句柄，绑定 getter / setter 方法
    private MethodHandle contentGetterHandle;
    private MethodHandle contentSetterHandle;

    // 6. Hutool ReflectUtil：按字段名反射，无需预置字段对象

    // 7. ByteBean Accessor：聚合工厂持有统一索引并路由到基础访问器
    private FieldAccessors byteBeanAccessors;
    private int byteBeanContentIndex;

    @Setup
    public void setup() throws Throwable {
        document = new Document("AI检索系统底层架构设计", 1001);

        // 初始化 ByteBuddy 访问器：
        // 私有字段只有嵌套类（nestmate）才能直接访问，
        // 因此用 defineHiddenClass(NESTMATE) 让生成的类与 Document 处于同一 nest。
        byte[] accessorBytes = new ByteBuddy()
                .subclass(ContentAccessor.class)
                .name(FieldAccessorBenchmark.class.getName() + "$GeneratedAccessor")
                .method(ElementMatchers.named("get")).intercept(fieldAccess(true))
                .method(ElementMatchers.named("set")).intercept(fieldAccess(false))
                .make()
                .getBytes();
        MethodHandles.Lookup documentLookup = MethodHandles.privateLookupIn(Document.class, MethodHandles.lookup());
        byteBuddyAccessor = (ContentAccessor) documentLookup
                .defineHiddenClass(accessorBytes, true, MethodHandles.Lookup.ClassOption.NESTMATE)
                .lookupClass()
                .getDeclaredConstructor()
                .newInstance();

        // 初始化反射
        reflectiveField = Document.class.getDeclaredField(FIELD_NAME);
        reflectiveField.setAccessible(true);

        // 初始化 VarHandle
        contentVarHandle = documentLookup.findVarHandle(Document.class, FIELD_NAME, String.class);

        // 初始化 MethodHandle：绑定公开 getter / setter，调用时用 invokeExact 保持精确类型
        final MethodHandles.Lookup publicLookup = MethodHandles.lookup();
        contentGetterHandle = publicLookup.findVirtual(
                Document.class, "getContent", MethodType.methodType(String.class));
        contentSetterHandle = publicLookup.findVirtual(
                Document.class, "setContent", MethodType.methodType(void.class, String.class));

        // 初始化 ByteBean Accessor：Document 无父类，统一索引与局部索引一致
        byteBeanAccessors = FieldAccessors.of(Document.class);
        byteBeanContentIndex = byteBeanAccessors.getFieldGetterIndex(FIELD_NAME);
        // 查询入口只返回 -1；初始化阶段显式快速失败，避免基准使用无效索引
        if (byteBeanContentIndex < 0) {
            throw new IllegalStateException("Cannot find field: " + FIELD_NAME);
        }

        // 初始化 LambdaMetafactory
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        MethodHandle getterHandle = lookup.findVirtual(
                Document.class, "getContent", MethodType.methodType(String.class));
        CallSite getterSite = LambdaMetafactory.metafactory(
                lookup,
                "apply",
                MethodType.methodType(Function.class),
                MethodType.methodType(Object.class, Object.class),
                getterHandle,
                MethodType.methodType(String.class, Document.class)
        );
        lambdaGetter = (Function<Document, String>) getterSite.getTarget().invokeExact();

        MethodHandle setterHandle = lookup.findVirtual(
                Document.class, "setContent", MethodType.methodType(void.class, String.class));
        CallSite setterSite = LambdaMetafactory.metafactory(
                lookup,
                "accept",
                MethodType.methodType(BiConsumer.class),
                MethodType.methodType(void.class, Object.class, Object.class),
                setterHandle,
                MethodType.methodType(void.class, Document.class, String.class)
        );
        lambdaSetter = (BiConsumer<Document, String>) setterSite.getTarget().invokeExact();
    }

    @Benchmark
    public Object byteBuddyGet() {
        return byteBuddyAccessor.get(document);
    }

    @Benchmark
    public Object byteBuddySet() {
        byteBuddyAccessor.set(document, "AI检索系统底层架构设计");
        // 返回 document 阻止 JIT 消除 set 操作（公平性：所有 setter 路径统一消费）
        return document;
    }

    @Benchmark
    public Object reflectionGet() throws IllegalAccessException {
        return (String) reflectiveField.get(document);
    }

    @Benchmark
    public Object reflectionSet() throws IllegalAccessException {
        reflectiveField.set(document, "AI检索系统底层架构设计");
        return document;
    }

    @Benchmark
    public Object varHandleGet() {
        return (String) contentVarHandle.get(document);
    }

    @Benchmark
    public Object varHandleSet() {
        contentVarHandle.set(document, "AI检索系统底层架构设计");
        return document;
    }

    @Benchmark
    public Object lambdaMetafactoryGet() {
        return lambdaGetter.apply(document);
    }

    @Benchmark
    public Object lambdaMetafactorySet() {
        lambdaSetter.accept(document, "AI检索系统底层架构设计");
        return document;
    }

    @Benchmark
    public Object directGet() {
        return document.getContent();
    }

    @Benchmark
    public Object directSet() {
        document.setContent("AI检索系统底层架构设计");
        return document;
    }

    @Benchmark
    public Object hutoolGet() {
        return (String) ReflectUtil.getFieldValue(document, FIELD_NAME);
    }

    @Benchmark
    public Object hutoolSet() {
        ReflectUtil.setFieldValue(document, FIELD_NAME, "AI检索系统底层架构设计");
        return document;
    }

    @Benchmark
    public String methodHandleGet() throws Throwable {
        return (String) contentGetterHandle.invokeExact(document);
    }

    @Benchmark
    public Object methodHandleSet() throws Throwable {
        contentSetterHandle.invokeExact(document, "AI检索系统底层架构设计");
        return document;
    }

    @Benchmark
    public String byteBeanGet() {
        return (String) byteBeanAccessors.get(byteBeanContentIndex, document);
    }

    @Benchmark
    public Object byteBeanSet() {
        byteBeanAccessors.set(byteBeanContentIndex, document, "AI检索系统底层架构设计");
        return document;
    }

    /**
     * 生成直接读写私有字段的字节码：get 走 GETFIELD，set 走 PUTFIELD。
     */
    private static Implementation fieldAccess(boolean getter) {
        return new Implementation() {
            @Override
            public InstrumentedType prepare(InstrumentedType instrumentedType) {
                return instrumentedType;
            }

            @Override
            public ByteCodeAppender appender(Target implementationTarget) {
                return (methodVisitor, context, methodDescription) -> {
                    methodVisitor.visitCode();
                    methodVisitor.visitVarInsn(Opcodes.ALOAD, 1);
                    if (getter) {
                        methodVisitor.visitFieldInsn(Opcodes.GETFIELD,
                                DOCUMENT_INTERNAL_NAME, FIELD_NAME, FIELD_DESCRIPTOR);
                        methodVisitor.visitInsn(Opcodes.ARETURN);
                        methodVisitor.visitMaxs(1, 2);
                        return new ByteCodeAppender.Size(1, 2);
                    }
                    methodVisitor.visitVarInsn(Opcodes.ALOAD, 2);
                    methodVisitor.visitFieldInsn(Opcodes.PUTFIELD,
                            DOCUMENT_INTERNAL_NAME, FIELD_NAME, FIELD_DESCRIPTOR);
                    methodVisitor.visitInsn(Opcodes.RETURN);
                    methodVisitor.visitMaxs(2, 3);
                    return new ByteCodeAppender.Size(2, 3);
                };
            }
        };
    }

    public static void main(String[] args) throws Exception {
        Options opt = new OptionsBuilder()
                .include(FieldAccessorBenchmark.class.getSimpleName())
                .build();
        new Runner(opt).run();
    }
}
