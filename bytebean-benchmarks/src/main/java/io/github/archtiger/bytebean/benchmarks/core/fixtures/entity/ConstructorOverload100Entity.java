package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 100 个重载构造器基准夹具（JMH PF-003 多构造器补充）。
 * <p>
 * 含 100 个参数类型与个数各异的重载构造器，触发 {@code tableswitch} 全量分派路径。
 * 每个构造器把参数折叠写入 {@code sum} 字段（基本类型直接累加，引用类型取 length），
 * 供基准消费实例状态确认构造执行。
 */
public class ConstructorOverload100Entity {

    /** 参数折叠和，基准消费此字段确认构造执行。 */
    public final int sum;

    // ========== 0-9 ==========

    public ConstructorOverload100Entity() {
        this.sum = 0;
    }

    public ConstructorOverload100Entity(int p1) {
        this.sum = p1;
    }

    public ConstructorOverload100Entity(long p1) {
        this.sum = (int) p1;
    }

    public ConstructorOverload100Entity(String p1) {
        this.sum = p1.length();
    }

    public ConstructorOverload100Entity(double p1) {
        this.sum = (int) p1;
    }

    public ConstructorOverload100Entity(int p1, String p2) {
        this.sum = p1 + p2.length();
    }

    public ConstructorOverload100Entity(int p1, long p2) {
        this.sum = p1 + (int) p2;
    }

    public ConstructorOverload100Entity(int p1, double p2) {
        this.sum = p1 + (int) p2;
    }

    public ConstructorOverload100Entity(int p1, long p2, double p3) {
        this.sum = p1 + (int) p2 + (int) p3;
    }

    public ConstructorOverload100Entity(String p1, int p2) {
        this.sum = p1.length() + p2;
    }

    // ========== 10-19 ==========

    public ConstructorOverload100Entity(boolean p1, long p2) {
        this.sum = (p1 ? 1 : 0) + (int) p2;
    }

    public ConstructorOverload100Entity(String p1, int p2, boolean p3) {
        this.sum = p1.length() + p2 + (p3 ? 1 : 0);
    }

    public ConstructorOverload100Entity(Object p1) {
        this.sum = 0;
    }

    public ConstructorOverload100Entity(float p1) {
        this.sum = (int) p1;
    }

    public ConstructorOverload100Entity(float p1, int p2) {
        this.sum = (int) p1 + p2;
    }

    public ConstructorOverload100Entity(double p1, String p2) {
        this.sum = (int) p1 + p2.length();
    }

    public ConstructorOverload100Entity(long p1, long p2) {
        this.sum = (int) p1 + (int) p2;
    }

    public ConstructorOverload100Entity(int p1, int p2, int p3) {
        this.sum = p1 + p2 + p3;
    }

    public ConstructorOverload100Entity(String p1, String p2) {
        this.sum = p1.length() + p2.length();
    }

    public ConstructorOverload100Entity(char p1) {
        this.sum = p1;
    }

    // ========== 20-29 ==========

    public ConstructorOverload100Entity(boolean p1) {
        this.sum = p1 ? 1 : 0;
    }

    public ConstructorOverload100Entity(int p1, float p2, double p3) {
        this.sum = p1 + (int) p2 + (int) p3;
    }

    public ConstructorOverload100Entity(long p1, String p2, boolean p3) {
        this.sum = (int) p1 + p2.length() + (p3 ? 1 : 0);
    }

    public ConstructorOverload100Entity(byte p1) {
        this.sum = p1;
    }

    public ConstructorOverload100Entity(byte p1, int p2) {
        this.sum = p1 + p2;
    }

    public ConstructorOverload100Entity(char p1, String p2) {
        this.sum = p1 + p2.length();
    }

    public ConstructorOverload100Entity(float p1, float p2, float p3) {
        this.sum = (int) p1 + (int) p2 + (int) p3;
    }

    public ConstructorOverload100Entity(double p1, long p2, int p3) {
        this.sum = (int) p1 + (int) p2 + p3;
    }

    public ConstructorOverload100Entity(int p1, String p2, double p3, boolean p4) {
        this.sum = p1 + p2.length() + (int) p3 + (p4 ? 1 : 0);
    }

    public ConstructorOverload100Entity(Object p1, Object p2) {
        this.sum = 0;
    }

    // ========== 30-39 ==========

    public ConstructorOverload100Entity(short p1) {
        this.sum = p1;
    }

    public ConstructorOverload100Entity(short p1, int p2) {
        this.sum = p1 + p2;
    }

    public ConstructorOverload100Entity(int p1, boolean p2) {
        this.sum = p1 + (p2 ? 1 : 0);
    }

    public ConstructorOverload100Entity(String p1, double p2) {
        this.sum = p1.length() + (int) p2;
    }

    public ConstructorOverload100Entity(long p1, String p2) {
        this.sum = (int) p1 + p2.length();
    }

    public ConstructorOverload100Entity(double p1, double p2) {
        this.sum = (int) p1 + (int) p2;
    }

    public ConstructorOverload100Entity(float p1, double p2) {
        this.sum = (int) p1 + (int) p2;
    }

    public ConstructorOverload100Entity(boolean p1, boolean p2, boolean p3) {
        this.sum = (p1 ? 1 : 0) + (p2 ? 1 : 0) + (p3 ? 1 : 0);
    }

    public ConstructorOverload100Entity(char p1, char p2) {
        this.sum = p1 + p2;
    }

    public ConstructorOverload100Entity(byte p1, byte p2, byte p3) {
        this.sum = p1 + p2 + p3;
    }

    // ========== 40-49 ==========

    public ConstructorOverload100Entity(short p1, long p2, String p3) {
        this.sum = p1 + (int) p2 + p3.length();
    }

    public ConstructorOverload100Entity(int p1, int p2, int p3, int p4) {
        this.sum = p1 + p2 + p3 + p4;
    }

    public ConstructorOverload100Entity(String p1, String p2, String p3) {
        this.sum = p1.length() + p2.length() + p3.length();
    }

    public ConstructorOverload100Entity(boolean p1, int p2, long p3, double p4) {
        this.sum = (p1 ? 1 : 0) + p2 + (int) p3 + (int) p4;
    }

    public ConstructorOverload100Entity(float p1, long p2) {
        this.sum = (int) p1 + (int) p2;
    }

    public ConstructorOverload100Entity(double p1, boolean p2) {
        this.sum = (int) p1 + (p2 ? 1 : 0);
    }

    public ConstructorOverload100Entity(int p1, Object p2) {
        this.sum = p1;
    }

    public ConstructorOverload100Entity(Object p1, int p2) {
        this.sum = p2;
    }

    public ConstructorOverload100Entity(long p1, long p2, long p3) {
        this.sum = (int) p1 + (int) p2 + (int) p3;
    }

    public ConstructorOverload100Entity(int p1, String p2, long p3, double p4, boolean p5) {
        this.sum = p1 + p2.length() + (int) p3 + (int) p4 + (p5 ? 1 : 0);
    }

    // ========== 50-59 ==========

    public ConstructorOverload100Entity(int p1, int p2, String p3) {
        this.sum = p1 + p2 + p3.length();
    }

    public ConstructorOverload100Entity(long p1, boolean p2) {
        this.sum = (int) p1 + (p2 ? 1 : 0);
    }

    public ConstructorOverload100Entity(String p1, long p2) {
        this.sum = p1.length() + (int) p2;
    }

    public ConstructorOverload100Entity(short p1, short p2) {
        this.sum = p1 + p2;
    }

    public ConstructorOverload100Entity(byte p1, long p2) {
        this.sum = p1 + (int) p2;
    }

    public ConstructorOverload100Entity(char p1, int p2) {
        this.sum = p1 + p2;
    }

    public ConstructorOverload100Entity(float p1, String p2) {
        this.sum = (int) p1 + p2.length();
    }

    public ConstructorOverload100Entity(double p1, int p2) {
        this.sum = (int) p1 + p2;
    }

    public ConstructorOverload100Entity(boolean p1, String p2) {
        this.sum = (p1 ? 1 : 0) + p2.length();
    }

    public ConstructorOverload100Entity(long p1, int p2) {
        this.sum = (int) p1 + p2;
    }

    // ========== 60-69 ==========

    public ConstructorOverload100Entity(int p1, int p2, int p3, int p4, int p5) {
        this.sum = p1 + p2 + p3 + p4 + p5;
    }

    public ConstructorOverload100Entity(String p1, boolean p2) {
        this.sum = p1.length() + (p2 ? 1 : 0);
    }

    public ConstructorOverload100Entity(int p1, byte p2) {
        this.sum = p1 + p2;
    }

    public ConstructorOverload100Entity(long p1, double p2) {
        this.sum = (int) p1 + (int) p2;
    }

    public ConstructorOverload100Entity(String p1, float p2) {
        this.sum = p1.length() + (int) p2;
    }

    public ConstructorOverload100Entity(boolean p1, char p2) {
        this.sum = (p1 ? 1 : 0) + p2;
    }

    public ConstructorOverload100Entity(float p1, float p2) {
        this.sum = (int) p1 + (int) p2;
    }

    public ConstructorOverload100Entity(byte p1, boolean p2) {
        this.sum = p1 + (p2 ? 1 : 0);
    }

    public ConstructorOverload100Entity(double p1, double p2, double p3) {
        this.sum = (int) p1 + (int) p2 + (int) p3;
    }

    public ConstructorOverload100Entity(int p1, long p2, boolean p3) {
        this.sum = p1 + (int) p2 + (p3 ? 1 : 0);
    }

    // ========== 70-79 ==========

    public ConstructorOverload100Entity(Object p1, String p2) {
        this.sum = p2.length();
    }

    public ConstructorOverload100Entity(int p1, Object p2, Object p3) {
        this.sum = p1;
    }

    public ConstructorOverload100Entity(boolean p1, long p2, int p3, String p4) {
        this.sum = (p1 ? 1 : 0) + (int) p2 + p3 + p4.length();
    }

    public ConstructorOverload100Entity(char p1, char p2, char p3) {
        this.sum = p1 + p2 + p3;
    }

    public ConstructorOverload100Entity(short p1, int p2, boolean p3) {
        this.sum = p1 + p2 + (p3 ? 1 : 0);
    }

    public ConstructorOverload100Entity(float p1, int p2, String p3) {
        this.sum = (int) p1 + p2 + p3.length();
    }

    public ConstructorOverload100Entity(double p1, int p2, int p3, String p4, boolean p5) {
        this.sum = (int) p1 + p2 + p3 + p4.length() + (p5 ? 1 : 0);
    }

    public ConstructorOverload100Entity(String p1, String p2, boolean p3) {
        this.sum = p1.length() + p2.length() + (p3 ? 1 : 0);
    }

    public ConstructorOverload100Entity(long p1, long p2, boolean p3, String p4) {
        this.sum = (int) p1 + (int) p2 + (p3 ? 1 : 0) + p4.length();
    }

    public ConstructorOverload100Entity(byte p1, byte p2) {
        this.sum = p1 + p2;
    }

    // ========== 80-89 ==========

    public ConstructorOverload100Entity(Object p1, Object p2, Object p3) {
        this.sum = 0;
    }

    public ConstructorOverload100Entity(int p1, long p2, double p3, boolean p4, char p5) {
        this.sum = p1 + (int) p2 + (int) p3 + (p4 ? 1 : 0) + p5;
    }

    public ConstructorOverload100Entity(short p1, short p2, short p3) {
        this.sum = p1 + p2 + p3;
    }

    public ConstructorOverload100Entity(String p1, int p2, double p3, long p4) {
        this.sum = p1.length() + p2 + (int) p3 + (int) p4;
    }

    public ConstructorOverload100Entity(boolean p1, boolean p2) {
        this.sum = (p1 ? 1 : 0) + (p2 ? 1 : 0);
    }

    public ConstructorOverload100Entity(float p1, float p2, boolean p3) {
        this.sum = (int) p1 + (int) p2 + (p3 ? 1 : 0);
    }

    public ConstructorOverload100Entity(char p1, String p2, int p3) {
        this.sum = p1 + p2.length() + p3;
    }

    public ConstructorOverload100Entity(long p1, int p2, byte p3) {
        this.sum = (int) p1 + p2 + p3;
    }

    public ConstructorOverload100Entity(double p1, double p2, double p3, double p4) {
        this.sum = (int) p1 + (int) p2 + (int) p3 + (int) p4;
    }

    public ConstructorOverload100Entity(int p1, int p2, int p3, String p4, boolean p5, long p6) {
        this.sum = p1 + p2 + p3 + p4.length() + (p5 ? 1 : 0) + (int) p6;
    }

    // ========== 90-99 ==========

    public ConstructorOverload100Entity(String p1, String p2, String p3, String p4) {
        this.sum = p1.length() + p2.length() + p3.length() + p4.length();
    }

    public ConstructorOverload100Entity(short p1, boolean p2, String p3) {
        this.sum = p1 + (p2 ? 1 : 0) + p3.length();
    }

    public ConstructorOverload100Entity(long p1, double p2, boolean p3) {
        this.sum = (int) p1 + (int) p2 + (p3 ? 1 : 0);
    }

    public ConstructorOverload100Entity(byte p1, char p2, int p3) {
        this.sum = p1 + p2 + p3;
    }

    public ConstructorOverload100Entity(boolean p1, char p2, byte p3, short p4, int p5) {
        this.sum = (p1 ? 1 : 0) + p2 + p3 + p4 + p5;
    }

    public ConstructorOverload100Entity(float p1, long p2, double p3, char p4) {
        this.sum = (int) p1 + (int) p2 + (int) p3 + p4;
    }

    public ConstructorOverload100Entity(Object p1, int p2, int p3) {
        this.sum = p2 + p3;
    }

    public ConstructorOverload100Entity(String p1, long p2, boolean p3, byte p4) {
        this.sum = p1.length() + (int) p2 + (p3 ? 1 : 0) + p4;
    }

    public ConstructorOverload100Entity(double p1, double p2, String p3, boolean p4, long p5) {
        this.sum = (int) p1 + (int) p2 + p3.length() + (p4 ? 1 : 0) + (int) p5;
    }

    public ConstructorOverload100Entity(int p1, int p2, int p3, int p4, int p5, int p6) {
        this.sum = p1 + p2 + p3 + p4 + p5 + p6;
    }
}
