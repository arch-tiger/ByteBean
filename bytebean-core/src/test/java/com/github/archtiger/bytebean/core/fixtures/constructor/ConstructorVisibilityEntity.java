package com.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 夹具 B：四权限构造器实体，用于 FT-006 ~ FT-009 验证
 * 「当前类全部权限构造器均可索引、可创建」的 README 规则。
 * <p>
 * 4 个构造器参数类型互异（int / long / String / boolean），
 * 避免按参数类型查询时相互混淆；每个构造器将「权限标记」与「参数值」
 * 写入实例字段，供测试断言「实例化成功且标记字段为传入值」。
 */
public class ConstructorVisibilityEntity {

    /** 记录实例化所经构造器的权限标记：public / protected / default / private。 */
    private final String visibilityMarker;

    /** 记录构造器收到的参数值，供断言「标记字段为传入值」。 */
    private final Object markerValue;

    /**
     * public 构造器（参数类型 int）。
     *
     * @param marker 传入值，断言时读回
     */
    public ConstructorVisibilityEntity(int marker) {
        this.visibilityMarker = "public";
        this.markerValue = marker;
    }

    /**
     * protected 构造器（参数类型 long）。
     *
     * @param marker 传入值，断言时读回
     */
    protected ConstructorVisibilityEntity(long marker) {
        this.visibilityMarker = "protected";
        this.markerValue = marker;
    }

    /**
     * 包私有（default）构造器（参数类型 String）。
     *
     * @param marker 传入值，断言时读回
     */
    ConstructorVisibilityEntity(String marker) {
        this.visibilityMarker = "default";
        this.markerValue = marker;
    }

    /**
     * private 构造器（参数类型 boolean）。
     *
     * @param marker 传入值，断言时读回
     */
    private ConstructorVisibilityEntity(boolean marker) {
        this.visibilityMarker = "private";
        this.markerValue = marker;
    }

    /**
     * 读取实例化所经构造器的权限标记。
     *
     * @return public / protected / default / private 之一
     */
    public String getVisibilityMarker() {
        return visibilityMarker;
    }

    /**
     * 读取构造器收到的参数值。
     *
     * @return 构造时传入的值
     */
    public Object getMarkerValue() {
        return markerValue;
    }
}
