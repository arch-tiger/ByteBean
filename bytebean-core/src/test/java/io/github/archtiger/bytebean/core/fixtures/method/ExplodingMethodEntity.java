package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 M：方法体主动抛出业务异常，用于 FT-045 三入口异常原样透出验证。
 */
public class ExplodingMethodEntity {

    /**
     * 抛出业务异常。
     *
     * @return 正常路径返回值；本夹具始终抛异常
     */
    public String boom() {
        throw new BusinessBoomException("business-boom");
    }
}
