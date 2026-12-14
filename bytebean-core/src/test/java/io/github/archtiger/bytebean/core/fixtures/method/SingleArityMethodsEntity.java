package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 P：0～5 参方法各一个，使每个参数桶都形成单成员直接分派路径。
 */
public class SingleArityMethodsEntity {

    /** 0 参方法。 */
    public String zeroArg() {
        return "zero";
    }

    /** 1 参方法。 */
    public String oneArg(String value) {
        return value;
    }

    /** 2 参方法。 */
    public String twoArg(String first, String second) {
        return first + second;
    }

    /** 3 参方法。 */
    public String threeArg(String first, String second, String third) {
        return first + second + third;
    }

    /** 4 参方法。 */
    public String fourArg(String first, String second, String third, String fourth) {
        return first + second + third + fourth;
    }

    /** 5 参方法。 */
    public String fiveArg(String first, String second, String third, String fourth, String fifth) {
        return first + second + third + fourth + fifth;
    }
}
