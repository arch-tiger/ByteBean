package io.github.archtiger.bytebean.core.internal.support.utils;

import io.github.archtiger.bytebean.core.internal.support.constant.ByteBeanConstant;

/**
 * 名称工具类，提供生成调用器类名与基本类型名后缀的工具方法。
 *
 * @author ZIJIDELU
 */
public class ClassNameUtil {

    private ClassNameUtil() {
    }

    /**
     * 计算调用器名称。
     *
     * @param targetClass  目标类
     * @param invokerClass 调用器类
     * @return 调用器名称
     */
    public static String calcInvokerName(Class<?> targetClass, Class<?> invokerClass) {
        return targetClass.getName() + "$" + ByteBeanConstant.INVOKER_NAME_PREFIX + "$" + invokerClass.getSimpleName();
    }

    /**
     * 计算 public 模式调用器名称，类名必须落在锚点类所在包内。
     * <p>
     * 隐藏类只能定义在与 lookup 类相同的包里，public 模式不取得目标类的 lookup，
     * 因此生成类名取锚点类（生成器自身）所在包，并以目标类简单名区分，便于排查。
     *
     * @param anchorClass  定义隐藏类所用 lookup 的宿主类
     * @param targetClass  目标类
     * @param invokerClass 调用器类
     * @return 调用器名称
     */
    public static String calcPublicInvokerName(Class<?> anchorClass, Class<?> targetClass, Class<?> invokerClass) {
        return anchorClass.getPackageName() + "." + ByteBeanConstant.INVOKER_NAME_PREFIX + "$Public$"
                + invokerClass.getSimpleName() + "$" + targetClass.getSimpleName();
    }

    /**
     * 基本类型名转方法名后缀，如 {@code int -> Int}。
     *
     * @param primitiveType 基本类型
     * @return 首字母大写的类型名
     */
    public static String capitalizedPrimitiveName(Class<?> primitiveType) {
        String name = primitiveType.getName();
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
