package com.github.archtiger.bytebean.extensions.copier.internal.model;

import java.util.function.BiFunction;

/**
 * 复制函数：执行已解析的复制计划，是复制缓存内部承载复制操作的唯一函数式类型。
 * <p>
 * 参数约定：
 * <ul>
 *   <li>{@code origin}：来源对象，非 null；</li>
 *   <li>{@code target}：就地写模型传入待写入的 Bean 实例；重建模型不使用该参数，传 null 占位。</li>
 * </ul>
 * 返回值：就地写模型返回原 target，重建模型返回新建的 Record 实例。
 * <p>
 * 方法名用 {@code copy} 而非 {@code apply} 直接声明参数语义；同时继承 {@link BiFunction}，
 * 需要按标准函数式接口互操作时可无缝传递。模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 * @param <O> 来源类型
 * @param <T> 目标类型
 */
@FunctionalInterface
public interface CopyFunction<O, T> extends BiFunction<O, T, T> {

    /**
     * 执行复制。
     *
     * @param origin 来源对象，非 null
     * @param target 就地写目标实例；重建模型传 null 占位
     * @return 就地写返回原 target，重建返回新建的目标实例
     */
    T copy(O origin, T target);

    /**
     * 以标准 {@link BiFunction#apply} 语义转发到 {@link #copy}。
     *
     * @param origin 来源对象
     * @param target 就地写目标实例；重建模型传 null 占位
     * @return 复制结果
     */
    @Override
    default T apply(O origin, T target) {
        return copy(origin, target);
    }
}
