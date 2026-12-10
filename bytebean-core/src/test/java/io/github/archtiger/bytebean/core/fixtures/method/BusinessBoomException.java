package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 目标方法主动抛出的业务异常，用于验证 ByteBean 不包装、不转换目标方法异常。
 */
public class BusinessBoomException extends RuntimeException {

    /**
     * @param message 业务异常消息
     */
    public BusinessBoomException(String message) {
        super(message);
    }
}
