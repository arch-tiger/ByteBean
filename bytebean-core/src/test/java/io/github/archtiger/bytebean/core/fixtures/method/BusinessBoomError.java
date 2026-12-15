package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 目标方法主动抛出的严重错误，用于验证 ByteBean 不包装、不转换 Error。
 */
public class BusinessBoomError extends Error {

    /**
     * @param message 错误消息
     */
    public BusinessBoomError(String message) {
        super(message);
    }
}
