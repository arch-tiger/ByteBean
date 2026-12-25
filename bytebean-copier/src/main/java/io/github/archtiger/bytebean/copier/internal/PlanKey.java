package io.github.archtiger.bytebean.copier.internal;

import org.jspecify.annotations.NonNull;

/**
 * 复制计划缓存键：由来源/目标类各自的身份令牌组成，不持有 Class 引用。
 * <p>
 * 令牌由 {@link ClassValue} 按类分配，同一类恒得同一令牌；类不可达时令牌随类消亡，
 * 缓存中的残留键不钉住类型与类加载器。令牌按对象身份相等，因此新建的相等键可命中同一计划。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @param originToken 来源类身份令牌
 * @param targetToken 目标类身份令牌
 * @author ZIJIDELU
 */
public record PlanKey(Object originToken, Object targetToken) {

    private static final ClassValue<Object> CLASS_TOKENS = new ClassValue<>() {
        @Override
        protected Object computeValue(@NonNull Class<?> type) {
            return new Object();
        }
    };

    /**
     * 按来源/目标类构造缓存键。
     *
     * @param originClass 来源类
     * @param targetClass 目标类
     * @return 对应类型对的缓存键
     */
    public static PlanKey of(Class<?> originClass, Class<?> targetClass) {
        return new PlanKey(CLASS_TOKENS.get(originClass), CLASS_TOKENS.get(targetClass));
    }
}
