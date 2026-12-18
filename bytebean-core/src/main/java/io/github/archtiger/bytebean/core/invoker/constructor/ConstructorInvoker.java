package io.github.archtiger.bytebean.core.invoker.constructor;

import io.github.archtiger.bytebean.core.ConstructorAccessors;

/**
 * 构造器访问器接口，提供通过索引快速调用构造器的能力。
 * 支持带参数和无参数的构造器调用。
 * <p>
 * 定位：公开调用入口，以 {@code sealed} 声明、仅 permits 聚合层 {@link ConstructorAccessors}，索引语义为统一索引；
 * 基础实现只实现机制接口 {@link RawConstructorInvoker}，两个接口不互相继承。本接口不是扩展点，
 * 不保证外部实现兼容；调用方应经聚合层使用。
 */
public sealed interface ConstructorInvoker permits ConstructorAccessors {

    /**
     * 使用指定索引和参数调用构造器创建新实例。
     *
     * @param index 构造器索引
     * @param args  构造器参数数组，可为null表示无参构造器
     * @return 新创建的对象实例
     * @throws IllegalArgumentException 如果索引超出范围或参数类型不匹配
     * @throws RuntimeException         如果构造器调用失败
     */
    Object newInstance(int index, Object... args);

    /**
     * 调用目标类的无参构造器创建新实例。
     * <p>
     * 目标类不存在无参构造器时抛 {@link IllegalArgumentException}，消息为
     * {@code No no-arg constructor: <目标类全限定名>}。
     * </p>
     *
     * @return 新创建的对象实例
     * @throws IllegalArgumentException 目标类不存在无参构造器时
     * @throws RuntimeException         如果构造器调用失败
     */
    Object newInstance();
}
