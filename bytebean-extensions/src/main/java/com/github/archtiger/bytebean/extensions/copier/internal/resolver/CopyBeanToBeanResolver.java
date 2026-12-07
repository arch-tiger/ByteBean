package com.github.archtiger.bytebean.extensions.copier.internal.resolver;

import com.github.archtiger.bytebean.extensions.copier.internal.builder.CopyPlanBuilder;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyFunction;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import com.github.archtiger.bytebean.extensions.support.BeanNamingUtil;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * Bean → Bean 复制解析器：来源按 JavaBean getter 视图（get/is 前缀）取值，
 * 目标以 setter 就地写，执行后返回原 target 实例。
 * <p>
 * 来源缺失或类型不匹配的 setter 跳过，目标保持原值；来源值为 null 时不覆盖目标（设计规范 3.2）。
 * 目标实例由 {@code BeanCopier.copy} 入口创建，或由 {@code copyInto} 调用方传入，本解析器只负责填充。
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
final class CopyBeanToBeanResolver {

    private CopyBeanToBeanResolver() {
        // 静态解析入口，不允许实例化。
    }

    /**
     * 以目标 setter 列表为主序配对来源 JavaBean getter，产出就地写执行函数。
     *
     * @param key 复制键，来源与目标均为 Bean
     * @param <O> 来源类型（Bean）
     * @param <T> 目标类型（Bean）
     * @return 就地写复制函数，返回原 target 实例
     */
    static <O, T> CopyFunction<O, T> resolve(CopyKey key) {
        // 目标侧字段名需映射为 get/is 前缀名才能命中 Bean 来源的 getter，因此选 JavaBean getter 视图。
        final Map<String, Method> originGetterMap = BeanNamingUtil.getterMap(key.originClass());
        return CopyPlanBuilder.buildInPlaceCopier(key, originGetterMap);
    }
}
