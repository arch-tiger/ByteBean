package com.github.archtiger.bytebean.benchmarks.core.invoker.field.compare;

import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import java.lang.invoke.*;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * 文档实体 getter 调用性能基准。
 * <p>
 * 对比反射、MethodHandle、LambdaMetafactory 等方式读取 getter 的平均耗时。
 */
@BenchmarkMode(Mode.AverageTime) // 测试平均耗时
@OutputTimeUnit(TimeUnit.NANOSECONDS) // 单位：纳秒
@State(Scope.Thread)
@Warmup(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(1) // 派生1个独立JVM进程执行
public class DocumentGetterBenchmark {

    /**
     * 模拟业务文档实体，提供 String 与 int 两个字段的 getter。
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
    }

    private Document document;
    
    // 1. 传统反射
    private Field contentField;
    
    // 2. MethodHandle
    private MethodHandle contentHandle;
    
    // 3. LambdaMetafactory (生成 Function)
    private Function<Document, String> lambdaGetter;

    @Setup
    public void setup() throws Throwable {
        document = new Document("AI检索系统底层架构设计", 1001);

        // 初始化反射
        contentField = Document.class.getDeclaredField("content");
        contentField.setAccessible(true);

        // 初始化 MethodHandle
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        contentHandle = lookup.findGetter(Document.class, "content", String.class);

        // 初始化 LambdaMetafactory（implMethod 必须是方法句柄，字段 getter 句柄不被支持）
        MethodHandle contentGetter = lookup.findVirtual(
                Document.class, "getContent", MethodType.methodType(String.class));
        CallSite callSite = LambdaMetafactory.metafactory(
                lookup,
                "apply",
                MethodType.methodType(Function.class),
                MethodType.methodType(Object.class, Object.class),
                contentGetter,
                MethodType.methodType(String.class, Document.class)
        );
        lambdaGetter = (Function<Document, String>) callSite.getTarget().invokeExact();
    }

    // 基准测试 0：直接调用 (作为性能天花板参考)
    @Benchmark
    public String directCall() {
        return document.content;
    }

    // 基准测试 1：传统反射
    @Benchmark
    public String reflectionCall() throws IllegalAccessException {
        return (String) contentField.get(document);
    }

    // 基准测试 2：MethodHandle
    @Benchmark
    public String methodHandleCall() throws Throwable {
        return (String) contentHandle.invokeExact(document);
    }

    // 基准测试 3：LambdaMetafactory
    @Benchmark
    public String lambdaMetafactoryCall() {
        return lambdaGetter.apply(document);
    }

    public static void main(String[] args) throws Exception {
        Options opt = new OptionsBuilder()
                .include(DocumentGetterBenchmark.class.getSimpleName())
                .build();
        new Runner(opt).run();
    }
}