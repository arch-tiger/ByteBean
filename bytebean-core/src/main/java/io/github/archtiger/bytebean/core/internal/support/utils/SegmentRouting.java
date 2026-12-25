package io.github.archtiger.bytebean.core.internal.support.utils;

import java.util.List;
import java.util.Map;

/**
 * 声明类段号分配工具，供字段与方法访问器共用。
 * 段号按声明类首次出现的顺序递增，同时把对应基础访问器追加到列表，保持段号与列表下标一致。
 */
public final class SegmentRouting {

    private SegmentRouting() {
    }

    /**
     * 返回声明类对应的段号，首次出现时追加其基础访问器。
     *
     * @param <I>             基础访问器类型
     * @param declaringClass  成员声明类
     * @param invokersByClass 声明类到基础访问器的映射
     * @param invokerList     按段号排列的基础访问器列表
     * @param segmentByClass  声明类到段号的映射
     * @return 声明类段号
     */
    public static <I> int segmentOf(Class<?> declaringClass,
                                    Map<Class<?>, I> invokersByClass,
                                    List<I> invokerList,
                                    Map<Class<?>, Integer> segmentByClass) {
        return segmentByClass.computeIfAbsent(declaringClass, declaring -> {
            invokerList.add(invokersByClass.get(declaring));
            return invokerList.size() - 1;
        });
    }
}
