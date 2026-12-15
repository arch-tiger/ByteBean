package io.github.archtiger.bytebean.core.fixtures.method;

/**
 * 目标方法声明并抛出的受检异常，用于验证两条路径的受检异常呈现差异。
 */
public class BusinessCheckedException extends Exception {

    /**
     * @param message 异常消息
     */
    public BusinessCheckedException(String message) {
        super(message);
    }
}
