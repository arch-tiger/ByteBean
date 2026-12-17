package io.github.archtiger.bytebean.core.internal.support.constant;

import io.github.archtiger.bytebean.core.Internal;

/**
 * ByteBean 核心常量定义。
 *
 * @author ZIJIDELU
 */
@Internal
public interface ByteBeanConstant {
    /** 调用器类名前缀。 */
    String INVOKER_NAME_PREFIX = "ByteBean";

    /** 字段分片阈值：字段数超过此值时字节码路径首次比 VarHandle 慢，回退 VarHandle。 */
    int FIELD_SHARDING_THRESHOLD_VALUE = 450;

    /** 方法字节码降级评分阈值：评分超过此值时字节码路径首次比 MethodHandle 慢，回退 MethodHandle。 */
    double METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD = 0.13;

    /** 构造器字节码降级评分阈值：评分超过此值时字节码路径首次比 MethodHandle 慢，回退 MethodHandle。 */
    double CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD = 0.12;

    /** 解析防护：单个类文件资源读取上限（字节），超过即按名称回退声明顺序。 */
    int MAX_CLASS_RESOURCE_BYTES = 1024 * 1024;

    /** 解析防护：继承链深度上限，超过即拒绝解析。 */
    int MAX_HIERARCHY_DEPTH = 128;

    /** 解析防护：单域成员数上限（目标类及继承链原始反射视图合计），超过即拒绝解析。 */
    int MAX_RESOLVED_MEMBERS = 10_000;
}
