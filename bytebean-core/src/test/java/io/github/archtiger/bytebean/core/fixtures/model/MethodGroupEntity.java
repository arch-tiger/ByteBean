package io.github.archtiger.bytebean.core.fixtures.model;

/**
 * 方法分组夹具：覆盖 0~5 参、八种基本类型返回值与重载同名方法。
 */
public class MethodGroupEntity {
    public void noArgs() {}

    public void oneArg(int a) {}

    public void oneArgLong(long a) {}

    public void oneArgDouble(double a) {}

    public void oneArgFloat(float a) {}

    public void oneArgBoolean(boolean a) {}

    public void oneArgChar(char a) {}

    public void oneArgByte(byte a) {}

    public void oneArgShort(short a) {}

    public void twoArgs(int a, int b) {}

    public void threeArgs(int a, int b, int c) {}

    public void fourArgs(int a, int b, int c, int d) {}

    public void fiveArgs(int a, int b, int c, int d, int e) {}

    public int returnInt() { return 0; }

    public long returnLong() { return 0L; }

    public double returnDouble() { return 0.0; }

    public float returnFloat() { return 0.0f; }

    public boolean returnBoolean() { return true; }

    public char returnChar() { return 'c'; }

    public byte returnByte() { return 0; }

    public short returnShort() { return 0; }

    public int overloaded(int a) { return a; }

    public int overloaded(int a, int b) { return a + b; }
}
