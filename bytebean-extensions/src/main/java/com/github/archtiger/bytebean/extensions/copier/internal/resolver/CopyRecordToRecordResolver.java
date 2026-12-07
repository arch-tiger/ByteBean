package com.github.archtiger.bytebean.extensions.copier.internal.resolver;

import com.github.archtiger.bytebean.extensions.copier.ConverterRegistry;
import com.github.archtiger.bytebean.extensions.copier.internal.builder.CopyPlanBuilder;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyFunction;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import com.github.archtiger.bytebean.extensions.support.BeanNamingUtil;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * Record → Record 复制解析器：来源按无参访问器视图取值（分量同名，无 get/is 前缀），
 * 目标按 Record 组件位经规范构造器重建，每次执行返回新 Record 实例。
 * <p>
 * 不做部分字段合并：来源缺失或类型不匹配的组件传 null（设计规范 6）。
 * Record 不可就地写，本模型只适用于 {@code BeanCopier.copy} 创建入口。
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
final class CopyRecordToRecordResolver {

    private CopyRecordToRecordResolver() {
        // 静态解析入口，不允许实例化。
    }

    /**
     * 以目标 Record 组件列表为主序配对来源 Record 分量访问器，产出重建执行函数（缓存路径）。
     *
     * @param key 复制键，来源与目标均为 Record
     * @param <O> 来源类型（Record）
     * @param <T> 目标类型（Record）
     * @return 重建复制函数，每次返回新 Record 实例
     * @throws IllegalStateException 目标 Record 的规范构造器在 core 索引中缺失时抛出
     */
    static <O, T> CopyFunction<O, T> resolve(CopyKey key) {
        final Map<String, Method> originGetterMap = BeanNamingUtil.noArgAccessorMap(key.originClass());
        return CopyPlanBuilder.buildRecordRebuildCopier(key, originGetterMap);
    }

    /**
     * 带 ConverterRegistry 的 resolve 重载（converter 路径，绕开缓存）。
     *
     * @param registry ConverterRegistry，非 null 且 entries 非空
     * @param key      复制键
     * @param <O>      来源类型（Record）
     * @param <T>      目标类型（Record）
     * @return 重建复制函数
     */
    static <O, T> CopyFunction<O, T> resolve(ConverterRegistry registry, CopyKey key) {
        final Map<String, Method> originGetterMap = BeanNamingUtil.noArgAccessorMap(key.originClass());
        return CopyPlanBuilder.buildRecordRebuildCopier(registry, key, originGetterMap);
    }
}
