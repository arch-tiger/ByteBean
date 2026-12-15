package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 R：方法体分别抛出运行时异常、严重错误与受检异常，用于 FT-058 / FT-059 / EB-062。
 */
public class ExplodingVariantsEntity {

    private final BusinessCheckedException checked = new BusinessCheckedException("checked-boom");

    /**
     * @return 受检异常方法抛出的同一实例，供实例身份断言
     */
    public BusinessCheckedException checkedInstance() {
        return checked;
    }

    /**
     * 抛出运行时异常。
     *
     * @return 正常路径返回值；本夹具始终抛异常
     */
    public String boomRuntime() {
        throw new BusinessBoomException("runtime-boom");
    }

    /**
     * 抛出严重错误。
     *
     * @return 正常路径返回值；本夹具始终抛错误
     */
    public String boomError() {
        throw new BusinessBoomError("error-boom");
    }

    /**
     * 抛出受检异常。
     *
     * @return 正常路径返回值；本夹具始终抛异常
     * @throws BusinessCheckedException 受检异常
     */
    public String boomChecked() throws BusinessCheckedException {
        throw checked;
    }
}
