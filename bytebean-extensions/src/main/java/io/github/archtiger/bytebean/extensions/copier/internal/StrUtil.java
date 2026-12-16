package io.github.archtiger.bytebean.extensions.copier.internal;

/**
 * 字符串大小写工具：extensions 内仅需的首字母大小写操作，替代重构前对 hutool
 * {@code StrUtil} 的依赖（docs/extensions/规范/ai-BeanCopier设计规范.md 第 8 节，
 * hutool 已从 compile 依赖降级为 test scope）。
 * <p>
 * 约束：与 hutool {@code upperFirst/lowerFirst} 行为一致——只处理首字母，
 * 空串与 null 原样语义由调用方保证（本模块调用点传入的方法名/字段名恒非空）。
 *
 * @author ZIJIDELU
 */
final class StrUtil {

    private StrUtil() {
        // 工具类不允许实例化。
    }

    /**
     * 首字母大写，其余字符不变。例如 name -> Name。
     *
     * @param str 源字符串，非 null
     * @return 首字母大写后的字符串；空串原样返回
     */
    public static String upperFirst(String str) {
        if (str.isEmpty()) {
            return str;
        }
        return Character.toUpperCase(str.charAt(0)) + str.substring(1);
    }

    /**
     * 首字母小写，其余字符不变。例如 Name -> name。
     *
     * @param str 源字符串，非 null
     * @return 首字母小写后的字符串；空串原样返回
     */
    public static String lowerFirst(String str) {
        if (str.isEmpty()) {
            return str;
        }
        return Character.toLowerCase(str.charAt(0)) + str.substring(1);
    }

}
