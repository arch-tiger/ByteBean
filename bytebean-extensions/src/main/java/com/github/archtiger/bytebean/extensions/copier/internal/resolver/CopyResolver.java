package com.github.archtiger.bytebean.extensions.copier.internal.resolver;

import com.github.archtiger.bytebean.extensions.copier.internal.builder.CopyPlanBuilder;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyFunction;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;

/**
 * 复制计划解析入口：负责「模型判定 → 分派」两步，为类型对选定对应的模型解析器。
 * <p>
 * 四种复制模型由来源 × 目标是否为 Record 决定（设计规范第 3 节）：
 * <table>
 *   <tr><th>模型</th><th>写入方式</th><th>返回值</th><th>解析器</th></tr>
 *   <tr><td>BEAN_TO_BEAN</td><td>目标 setter 就地写</td><td>原 target 实例</td><td>{@link CopyBeanToBeanResolver}</td></tr>
 *   <tr><td>RECORD_TO_BEAN</td><td>目标 setter 就地写</td><td>原 target 实例</td><td>{@link CopyRecordToBeanResolver}</td></tr>
 *   <tr><td>BEAN_TO_RECORD</td><td>规范构造器重建</td><td>新 Record 实例</td><td>{@link CopyBeanToRecordResolver}</td></tr>
 *   <tr><td>RECORD_TO_RECORD</td><td>规范构造器重建</td><td>新 Record 实例</td><td>{@link CopyRecordToRecordResolver}</td></tr>
 * </table>
 * 本类不实现配对逻辑：来源 getter 视图由各解析器自行选择，写入骨架收敛在 {@link CopyPlanBuilder}。
 * 统一入口：解析仅在每个类型对首次调用时执行一次（缓存路径），产出不可变执行计划；
 * converter 效果由执行期传入的 registry 参数动态驱动，不需要额外的缓存键。
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
public final class CopyResolver {

    /**
     * 四种复制模型，由来源/目标是否为 Record 纯函数推导。
     * 写入策略分两类：BEAN_TO_BEAN 与 RECORD_TO_BEAN 走 setter 就地写，
     * BEAN_TO_RECORD 与 RECORD_TO_RECORD 走规范构造器重建。
     */
    enum CopyModel {
        BEAN_TO_BEAN,
        RECORD_TO_BEAN,
        BEAN_TO_RECORD,
        RECORD_TO_RECORD;

        /**
         * 根据来源/目标类型是否为 Record 推导模型。
         * 推导逻辑仅依赖两个 Class.isRecord() 布尔值。
         *
         * @param originClass 来源类型
         * @param targetClass 目标类型
         * @return 对应的复制模型
         */
        static CopyModel of(Class<?> originClass, Class<?> targetClass) {
            final boolean originIsRecord = originClass.isRecord();
            final boolean targetIsRecord = targetClass.isRecord();
            if (targetIsRecord) {
                return originIsRecord ? RECORD_TO_RECORD : BEAN_TO_RECORD;
            }
            return originIsRecord ? RECORD_TO_BEAN : BEAN_TO_BEAN;
        }
    }

    private CopyResolver() {
        // 静态解析入口，不允许实例化。
    }

    /**
     * 为来源/目标类型对解析复制函数：先推导模型，再分派到对应的独立解析器。
     * 统一入口：产出的 CopyFunction 缓存在 BeanCopier 的 CopyKey 级别复用，
     * converter 效果由执行期 registry 参数动态驱动，所有调用场景共享同一条缓存条目。
     *
     * @param key 复制键（来源类 + 目标类）
     * @param <O> 来源类型
     * @param <T> 目标类型
     * @return 可复用的复制函数（就地写返回原 target，重建返回新 Record 实例）
     * @throws IllegalStateException 目标 Record 的规范构造器在 core 索引中缺失时抛出
     */
    public static <O, T> CopyFunction<O, T> resolve(CopyKey key) {
        final CopyModel model = CopyModel.of(key.originClass(), key.targetClass());
        return switch (model) {
            case BEAN_TO_BEAN -> CopyBeanToBeanResolver.resolve(key);
            case RECORD_TO_BEAN -> CopyRecordToBeanResolver.resolve(key);
            case BEAN_TO_RECORD -> CopyBeanToRecordResolver.resolve(key);
            case RECORD_TO_RECORD -> CopyRecordToRecordResolver.resolve(key);
        };
    }
}
