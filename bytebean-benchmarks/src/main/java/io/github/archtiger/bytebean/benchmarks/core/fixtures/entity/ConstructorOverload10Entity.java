package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 10 个重载构造器基准夹具（JMH PF-003 多构造器补充）。
 * <p>
 * 含 10 个参数类型与个数各异的重载构造器，触发 {@code tableswitch} 全量分派路径。
 * 每个构造器把参数折叠写入 {@code sum} 字段（基本类型直接累加，引用类型取 length），
 * 供基准消费实例状态确认构造执行。与单构造器夹具的唯一差异是本类有多个重载入口。
 */
public class ConstructorOverload10Entity {

    /** 参数折叠和，基准消费此字段确认构造执行。 */
    public final int sum;

    /** 隐式构造器：零参数。 */
    public ConstructorOverload10Entity() {
        this.sum = 0;
    }

    /** 单 int 构造器。 */
    public ConstructorOverload10Entity(int p1) {
        this.sum = p1;
    }

    /** 单 long 构造器。 */
    public ConstructorOverload10Entity(long p1) {
        this.sum = (int) p1;
    }

    /** 单 String 构造器。 */
    public ConstructorOverload10Entity(String p1) {
        this.sum = p1.length();
    }

    /** int + String 构造器。 */
    public ConstructorOverload10Entity(int p1, String p2) {
        this.sum = p1 + p2.length();
    }

    /** int + long 构造器。 */
    public ConstructorOverload10Entity(int p1, long p2) {
        this.sum = p1 + (int) p2;
    }

    /** int + long + double 构造器。 */
    public ConstructorOverload10Entity(int p1, long p2, double p3) {
        this.sum = p1 + (int) p2 + (int) p3;
    }

    /** boolean + long 构造器。 */
    public ConstructorOverload10Entity(boolean p1, long p2) {
        this.sum = (p1 ? 1 : 0) + (int) p2;
    }

    /** String + int + boolean 构造器。 */
    public ConstructorOverload10Entity(String p1, int p2, boolean p3) {
        this.sum = p1.length() + p2 + (p3 ? 1 : 0);
    }

    /** Object 兜底构造器。 */
    public ConstructorOverload10Entity(Object p1) {
        this.sum = 0;
    }
}
