package com.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 夹具 D：varargs 构造器实体，用于 FT-010、FT-011 验证
 * 「varargs 构造器按数组类型整体匹配」的 README 规则。
 * <p>
 * 故意不声明无参构造器，同时承载 FT-015：
 * 无无参构造器时 {@code newInstance()} 固定调用索引 0
 * （参数数量最少的 {@code (String...)} 构造器），因缺参调用必然失败。
 */
public class ConstructorVarargsEntity {

    /** {@code (String...)} 构造器收到的数组（按数组类型整体传递，不展开）。 */
    private final String[] values;

    /** {@code (int, String...)} 构造器收到的 count 值，varargs 未选中时为 -1。 */
    private final int count;

    /** {@code (int, String...)} 构造器收到的数组；仅该构造器赋值。 */
    private final String[] mixed;

    /**
     * varargs 构造器：{@code (String...)} 反射参数类型为 {@code String[]}。
     *
     * @param values 按数组类型整体传入
     */
    public ConstructorVarargsEntity(String... values) {
        this.values = values;
        this.count = -1;
        this.mixed = null;
    }

    /**
     * 混合参数 varargs 构造器：首参 int、末参 {@code (String...)}。
     *
     * @param count  首参值
     * @param values varargs 数组
     */
    public ConstructorVarargsEntity(int count, String... values) {
        this.values = null;
        this.count = count;
        this.mixed = values;
    }

    /**
     * 读取 {@code (String...)} 构造器收到的数组。
     *
     * @return varargs 数组；另一构造器实例化时为 null
     */
    public String[] getValues() {
        return values;
    }

    /**
     * 读取 {@code (int, String...)} 构造器的 count 值。
     *
     * @return count 值；另一构造器实例化时为 -1
     */
    public int getCount() {
        return count;
    }

    /**
     * 读取 {@code (int, String...)} 构造器收到的数组。
     *
     * @return varargs 数组；另一构造器实例化时为 null
     */
    public String[] getMixed() {
        return mixed;
    }
}
