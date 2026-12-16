package io.github.archtiger.bytebean.extensions.copier.internal;

import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;

/**
 * 复制函数：执行已解析的复制计划，是缓存内部承载复制操作的唯一函数式类型。
 * <p>
 * 参数约定：
 * <ul>
 *   <li>{@code origin}：来源对象，非 null；</li>
 *   <li>{@code target}：就地写模型传入待写入的 Bean 实例；重建模型不使用该参数，传 null 占位；</li>
 *   <li>{@code registry}：类型转换器注册表；为 null 时走严格匹配快路径（与无 registry 语义一致），
 *       非 null 时执行期动态查表救回类型 mismatch、覆盖严格匹配。</li>
 * </ul>
 * 返回值：就地写模型返回原 target，重建模型返回新建的 Record 实例。
 * <p>
 * 设计说明：lambda 闭包内不再捕获 converter——converter 查表由 registry 参数驱动，
 * 使得同一条缓存条目可同时服务「有 registry」与「无 registry」两种调用场景，
 * 消除了 converter 路径绕开缓存重复解析配对的开销。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @param <O> 来源类型
 * @param <T> 目标类型
 * @author ZIJIDELU
 */
@Internal
@FunctionalInterface
public interface CopyFunction<O, T> {

    /**
     * 执行复制。
     *
     * @param origin   来源对象，非 null
     * @param target   就地写目标实例；重建模型传 null 占位
     * @param registry 类型转换器注册表；为 null 时严格匹配快路径，非 null 时动态查表救回 mismatch
     * @return 就地写返回原 target，重建返回新建的目标实例
     */
    T copy(O origin, T target, ConverterRegistry registry);
}
