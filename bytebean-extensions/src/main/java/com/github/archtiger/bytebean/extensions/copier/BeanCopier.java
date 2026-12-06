package com.github.archtiger.bytebean.extensions.copier;

import com.github.archtiger.bytebean.extensions.copier.internal.BeanCopierIdentifier;
import com.github.archtiger.bytebean.extensions.copier.internal.CopierResolver;
import com.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import com.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.util.Objects;
import java.util.function.BiFunction;

/**
 * Bean/Record 属性复制器门面，基于 bytebean-core 的索引化访问提供高性能对象复制。
 * <p>
 * 场景与语义（docs/extensions/规范/BeanCopier设计规范.md 第 3 节）：
 * <ul>
 *   <li>目标非 Record：通过 setter 就地写，返回原 target，来源值 null <b>不覆盖</b>目标；</li>
 *   <li>目标为 Record：以规范构造器重建<b>新实例</b>，来源缺失或为 null 的组件传 null；</li>
 *   <li>复制为<b>浅拷贝</b>：只搬运 getter 返回值引用，不克隆可变对象。</li>
 * </ul>
 * 实现说明：属性配对与计划执行收敛在 {@link CopierResolver}（一次解析、反复执行），
 * 本类仅负责入口校验与按类型对缓存复制函数。
 *
 * @author ZIJIDELU
 */
public final class BeanCopier {

    /**
     * 复制函数缓存，按来源/目标类型组合索引。
     * <p>
     * 键是每次调用新建的 Record，而 Caffeine 的 weakKeys() 使用引用相等，
     * 会导致缓存永远无法命中，因此这里只使用 weakValues()。
     * 复制函数被回收时对应条目会被移除，从而释放键中的 Class 引用。
     */
    private static final Cache<BeanCopierIdentifier, BiFunction<?, ?, ?>> BEAN_COPIER_CACHE =
            Caffeine.newBuilder()
                    .weakValues()
                    .build();

    private BeanCopier() {
        // 工具类不允许实例化。
    }

    /**
     * 执行对象属性复制。
     * <p>
     * 按「来源是否 Record × 目标是否 Record」自动分派四场景；同一类型对仅在首次调用时
     * 解析执行计划，后续调用命中缓存的复制函数。
     *
     * @param origin 来源对象，非 null
     * @param target 目标对象，非 null；目标为 Record 时仅作类型参照，不参与取值
     * @param <O>    来源类型
     * @param <T>    目标类型
     * @return 目标非 Record 时返回原 target（已就地写入）；目标为 Record 时返回重建的新实例
     * @throws NullPointerException origin 或 target 为 null 时抛出
     */
    @SuppressWarnings("unchecked")
    public static <O, T> T copy(O origin, T target) {
        // 入口显式判空：旧实现依赖 origin.getClass() 隐式 NPE，现统一在复制前拦截，语义不变但消息可辨。
        Objects.requireNonNull(origin, "origin must not be null");
        Objects.requireNonNull(target, "target must not be null");

        final BeanCopierIdentifier identifier = new BeanCopierIdentifier(origin.getClass(), target.getClass());
        final BiFunction<O, T, T> copier = (BiFunction<O, T, T>) BEAN_COPIER_CACHE.get(identifier, CopierResolver::resolve);
        return copier.apply(origin, target);
    }

}
