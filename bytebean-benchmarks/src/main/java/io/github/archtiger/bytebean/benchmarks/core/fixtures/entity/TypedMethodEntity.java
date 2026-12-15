package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 基本类型返回值零参入口基准夹具（JMH 用例 PF-013）。
 * <p>
 * 提供一个零参、返回 {@code int} 的 getter：{@code RawMethodInvoker} 的 8 个定长入口只对基本类型返回值开放，
 * 而现有夹具的 getter 一律返回包装类型，故单独声明本夹具。
 * 字段非 final 且由基准 {@code @Setup} 写入，避免 getter 返回值被 JIT 常量折叠。
 */
public class TypedMethodEntity {

    private int intValue;

    /**
     * 读取 int 字段。
     *
     * @return 当前字段值
     */
    public int getIntValue() {
        return intValue;
    }

    /**
     * 写入 int 字段，供基准准备真实状态。
     *
     * @param intValue 写入值
     */
    public void setIntValue(int intValue) {
        this.intValue = intValue;
    }
}
