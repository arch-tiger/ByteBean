package io.github.archtiger.bytebean.core.invoker.constructor;

/**
 * 构造器访问器接口，提供通过索引快速调用构造器的能力。
 * 支持带参数和无参数的构造器调用。
 */
public interface ConstructorInvoker {

    /**
     * 使用指定索引和参数调用构造器创建新实例。
     *
     * @param index 构造器索引
     * @param args  构造器参数数组，可为null表示无参构造器
     * @return 新创建的对象实例
     * @throws IllegalArgumentException 如果索引超出范围或参数类型不匹配
     * @throws RuntimeException       如果构造器调用失败
     */
    Object newInstance(int index, Object... args);

    /**
     * 调用索引 0 对应的构造器创建新实例。
     * <p>
     * 构造器按同类内声明顺序排列，索引 0 为声明在首位的构造器；仅当它无参时可直接创建实例，
     * 否则按参数数量不符抛 {@link IllegalArgumentException}。
     * </p>
     *
     * @return 新创建的对象实例
     * @throws IllegalArgumentException 索引 0 对应构造器需要参数时
     * @throws RuntimeException         如果构造器调用失败
     */
    Object newInstance();
}
