package com.github.archtiger.bytebean.extensions.copier.internal.resolver;

import com.github.archtiger.bytebean.extensions.copier.ConverterRegistry;
import com.github.archtiger.bytebean.extensions.copier.internal.builder.CopyPlanBuilder;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyFunction;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import com.github.archtiger.bytebean.extensions.support.BeanNamingUtil;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * Record → Bean 复制解析器：来源按无参访问器视图取值（分量同名，无 get/is 前缀），
 * 目标以 setter 就地写，执行后返回原 target 实例。
 * <p>
 * 来源缺失或类型不匹配的 setter 跳过，目标保持原值；来源值为 null 时不覆盖目标（设计规范 3.2）。
 * 目标实例由 {@code BeanCopier.copy} 入口创建，或由 {@code copyInto} 调用方传入，本解析器只负责填充。
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
final class CopyRecordToBeanResolver {

    private CopyRecordToBeanResolver() {
        // 静态解析入口，不允许实例化。
    }

    /**
     * 以目标 setter 列表为主序配对来源 Record 分量访问器，产出就地写执行函数（缓存路径）。
     *
     * @param key 复制键，来源为 Record、目标为 Bean
     * @param <O> 来源类型（Record）
     * @param <T> 目标类型（Bean）
     * @return 就地写复制函数，返回原 target 实例
     */
    static <O, T> CopyFunction<O, T> resolve(CopyKey key) {
        final Map<String, Method> originGetterMap = BeanNamingUtil.noArgAccessorMap(key.originClass());
        return CopyPlanBuilder.buildInPlaceCopier(key, originGetterMap);
    }

    /**
     * 带 ConverterRegistry 的 resolve 重载（converter 路径，绕开缓存）。
     *
     * @param registry ConverterRegistry，非 null 且 entries 非空
     * @param key      复制键
     * @param <O>      来源类型（Record）
     * @param <T>      目标类型（Bean）
     * @return 就地写复制函数
     */
    static <O, T> CopyFunction<O, T> resolve(ConverterRegistry registry, CopyKey key) {
        final Map<String, Method> originGetterMap = BeanNamingUtil.noArgAccessorMap(key.originClass());
        return CopyPlanBuilder.buildInPlaceCopier(registry, key, originGetterMap);
    }
}
