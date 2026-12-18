package io.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 字段排序夹具子类：子类 final 字段与父类可写字段并存。
 * <p>
 * 用于验证排序键优先级「声明类层级 > 可写性」，以及 final 段内部仍按类型段位排序。
 *
 * @author ByteBean Dev
 */
public class FieldRankChildEntity extends FieldRankParentEntity {

    private final String finalRef = "ref";

    private final int finalInt = 1;

    public int childInt;
}
