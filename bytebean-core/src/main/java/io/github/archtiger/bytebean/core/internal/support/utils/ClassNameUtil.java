package io.github.archtiger.bytebean.core.internal.support.utils;

import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.internal.support.constant.ByteBeanConstant;

/**
 * 名称工具类，提供生成调用器类名称的工具方法。
 *
 * @author ZIJIDELU
 */
@Internal
public class ClassNameUtil {

    private ClassNameUtil() {
    }

    /**
     * 计算调用器名称。
     * example: io.github.archtiger.User$ByteBean$FieldInvoker
     *
     * @param targetClass  目标类
     * @param invokerClass 调用器类
     * @return 调用器名称
     */
    public static String calcInvokerName(Class<?> targetClass, Class<?> invokerClass) {
        return targetClass.getName() + "$" + ByteBeanConstant.INVOKER_NAME_PREFIX + "$" + invokerClass.getSimpleName();
    }
}
