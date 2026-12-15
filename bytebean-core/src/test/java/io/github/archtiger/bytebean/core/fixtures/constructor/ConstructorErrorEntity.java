package io.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 构造器主动抛 {@link AssertionError} 的夹具：验证两条实现路径都不把 {@link Error} 包成运行时异常。
 *
 * @author ZIJIDELU
 */
public class ConstructorErrorEntity {

    /** 抛出的固定消息，供用例断言未被改写 */
    public static final String MESSAGE = "constructor-error";

    /**
     * 带参构造器：直接抛 Error，用于带参创建入口。
     *
     * @param ignored 占位参数，不参与逻辑
     */
    public ConstructorErrorEntity(int ignored) {
        throw new AssertionError(MESSAGE);
    }
}
