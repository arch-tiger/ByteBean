package io.github.archtiger.bytebean.core.internal.support.resolver;

/**
 * 继承链结构查询：供各域解析器计算声明类在目标类继承链中的层级位置。
 *
 * @author ZIJIDELU
 */
final class ClassHierarchy {

    private ClassHierarchy() {
    }

    /**
     * 计算声明类在目标类继承链中的层级深度，目标类自身为 0。
     * <p>
     * 声明类不在继承链上（如接口默认方法的声明类）时返回 {@link Integer#MAX_VALUE}，
     * 排序兜底将其置于末位。
     *
     * @param targetClass    目标类
     * @param declaringClass 成员的声明类
     * @return 层级深度，越小越靠近目标类
     */
    static int declaringClassDepth(Class<?> targetClass, Class<?> declaringClass) {
        int depth = 0;
        Class<?> current = targetClass;
        while (current != null && current != declaringClass) {
            current = current.getSuperclass();
            depth++;
        }
        return current == null ? Integer.MAX_VALUE : depth;
    }
}
