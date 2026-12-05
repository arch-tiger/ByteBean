package com.github.archtiger.bytebean.core.fixtures.field;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.FieldManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;

import java.lang.invoke.MethodHandles;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 阈值边界字段夹具工厂：按字段数量在运行时生成实体类，替代逐数量硬编码的静态夹具文件。
 * <p>
 * 生成的类与工厂同包，字段名固定为 {@code field0} ~ {@code field(N-1)}，全部为 public int 实例字段；
 * 字段清单完全由数量参数决定，可直接写入 {@code docs/core/测试用例/FieldAccessors测试用例.md} 的用例前置条件。
 * 使用 {@link ClassLoadingStrategy.UsingLookup} 把类定义到工厂所在包与类加载器，避免 WRAPPER 策略
 * 导致同包名不同运行时包的可见性语义偏差。
 */
public final class DynamicFieldFixtureFactory {

    /** 生成类所在包名与工厂一致，UsingLookup 要求定义目标与 lookup 同包。 */
    private static final String CLASS_NAME_PREFIX =
            "com.github.archtiger.bytebean.core.fixtures.field.DynamicFieldEntity";

    /** 按字段数量缓存已生成的 Class，保证同一规模在单次测试运行内只定义一次。 */
    private static final Map<Integer, Class<?>> GENERATED_CLASSES = new ConcurrentHashMap<>();

    /** 工具类不允许实例化。 */
    private DynamicFieldFixtureFactory() {
    }

    /**
     * 获取含指定数量 public int 实例字段的实体类。
     *
     * @param fieldCount 字段数量，字段名依次为 field0 ~ field(N-1)
     * @return 运行时生成的实体类，同一数量返回同一 Class
     * @throws IllegalArgumentException 字段数量为负数时拒绝生成
     */
    public static Class<?> fieldEntity(int fieldCount) {
        if (fieldCount < 0) {
            throw new IllegalArgumentException("字段数量不能为负数: " + fieldCount);
        }
        return GENERATED_CLASSES.computeIfAbsent(fieldCount, DynamicFieldFixtureFactory::generate);
    }

    /**
     * 用 ByteBuddy DSL 逐字段生成类并定义到当前包。
     * <p>
     * 显式声明 {@link FieldManifestation#PLAIN}，避免生成字段带 synthetic 标记被成员解析器过滤，
     * 导致实际进入索引的字段数与用例声明不一致。
     *
     * @param fieldCount 字段数量
     * @return 定义完成的实体类
     */
    private static Class<?> generate(int fieldCount) {
        DynamicType.Builder<?> builder = new ByteBuddy()
                .subclass(Object.class)
                .name(CLASS_NAME_PREFIX + fieldCount);

        // 字段数量即索引规模：逐个定义保证字段声明顺序与用例中的 fieldN 命名一一对应
        for (int i = 0; i < fieldCount; i++) {
            builder = builder.defineField("field" + i, int.class,
                    FieldManifestation.PLAIN, Visibility.PUBLIC);
        }

        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        return builder.make()
                .load(DynamicFieldFixtureFactory.class.getClassLoader(),
                        ClassLoadingStrategy.UsingLookup.of(lookup))
                .getLoaded();
    }
}
