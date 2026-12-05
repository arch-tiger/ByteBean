package com.github.archtiger.bytebean.core.fixtures.method;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.MethodManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.FixedValue;

import java.lang.invoke.MethodHandles;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 阈值边界方法夹具工厂：按方法数量在运行时生成实体类，替代逐数量硬编码的静态夹具文件。
 * <p>
 * 生成的类与工厂同包，方法名固定为 {@code method0} ~ {@code method(N-1)}，全部为 public 无参实例方法，
 * 返回值固定为 {@code "v" + 序号}，因此统一索引调用结果可直接断言。
 * 使用 {@link ClassLoadingStrategy.UsingLookup} 把类定义到工厂所在包与类加载器，避免 WRAPPER 策略
 * 导致同包名不同运行时包的可见性语义偏差。
 */
public final class DynamicMethodFixtureFactory {

    /** 生成类所在包名与工厂一致，UsingLookup 要求定义目标与 lookup 同包。 */
    private static final String CLASS_NAME_PREFIX =
            "com.github.archtiger.bytebean.core.fixtures.method.DynamicMethodEntity";

    /** 按方法数量缓存已生成的 Class，保证同一规模在单次测试运行内只定义一次。 */
    private static final Map<Integer, Class<?>> GENERATED_CLASSES = new ConcurrentHashMap<>();

    /** 工具类不允许实例化。 */
    private DynamicMethodFixtureFactory() {
    }

    /**
     * 获取含指定数量 public 无参实例方法的实体类。
     *
     * @param methodCount 方法数量，方法名依次为 method0 ~ method(N-1)，返回值为 v0 ~ v(N-1)
     * @return 运行时生成的实体类，同一数量返回同一 Class
     * @throws IllegalArgumentException 方法数量为负数时拒绝生成
     */
    public static Class<?> methodEntity(int methodCount) {
        if (methodCount < 0) {
            throw new IllegalArgumentException("方法数量不能为负数: " + methodCount);
        }
        return GENERATED_CLASSES.computeIfAbsent(methodCount, DynamicMethodFixtureFactory::generate);
    }

    /**
     * 用 ByteBuddy DSL 逐方法生成类并定义到当前包。
     * <p>
     * 显式声明 {@link MethodManifestation#PLAIN}，避免生成方法带 synthetic 标记被成员解析器过滤；
     * 用 {@link FixedValue} 写入返回值，使聚合层调用结果可验证而非仅断言「未抛异常」。
     *
     * @param methodCount 方法数量
     * @return 定义完成的实体类
     */
    private static Class<?> generate(int methodCount) {
        DynamicType.Builder<?> builder = new ByteBuddy()
                .subclass(Object.class)
                .name(CLASS_NAME_PREFIX + methodCount);

        // 方法数量即索引规模：逐个定义保证命名与返回值中的序号与用例声明一一对应
        for (int i = 0; i < methodCount; i++) {
            builder = builder.defineMethod("method" + i, String.class,
                            MethodManifestation.PLAIN, Visibility.PUBLIC)
                    .intercept(FixedValue.value("v" + i));
        }

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        return builder.make()
                .load(DynamicMethodFixtureFactory.class.getClassLoader(),
                        ClassLoadingStrategy.UsingLookup.of(lookup))
                .getLoaded();
    }
}
