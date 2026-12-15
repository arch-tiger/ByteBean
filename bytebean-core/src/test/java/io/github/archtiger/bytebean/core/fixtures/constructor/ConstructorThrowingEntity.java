package io.github.archtiger.bytebean.core.fixtures.constructor;

/**
 * 构造器主动抛运行时异常的夹具：验证两条实现路径都原样透出，不做包装。
 * <p>
 * 带参与无参两个构造器抛同一异常类型，分别覆盖 {@code newInstance(int, Object...)} 与
 * {@code newInstance()} 两个入口。
 *
 * @author ZIJIDELU
 */
public class ConstructorThrowingEntity {

    /** 抛出的固定消息，供用例断言未被改写 */
    public static final String MESSAGE = "constructor-boom";

    /**
     * 无参构造器：直接抛运行时异常，用于零参创建入口。
     */
    public ConstructorThrowingEntity() {
        throw new IllegalStateException(MESSAGE);
    }

    /**
     * 带参构造器：直接抛运行时异常，用于带参创建入口。
     *
     * @param ignored 占位参数，不参与逻辑
     */
    public ConstructorThrowingEntity(int ignored) {
        throw new IllegalStateException(MESSAGE);
    }
}
