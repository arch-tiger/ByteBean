package com.github.archtiger.bytebean.core.invoker.constructor;

/**
 * 构造器访问器接口，提供通过索引快速调用构造器的能力。
 * <p>
 * 该接口定义了构造器调用的标准方法，支持带参数和无参数的构造器调用。
 * 实现类通常会根据构造器数量选择不同的策略（字节码生成或MethodHandle）来优化性能。
 * </p>
 *
 * @author ZIJIDELU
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
     * 构造器按参数数量排序，索引 0 通常为无参构造器；若目标类没有无参构造器，
     * 则以首个构造器调用，缺少参数时调用会失败。
     * </p>
     *
     * @return 新创建的对象实例
     * @throws RuntimeException 如果构造器调用失败
     */
    Object newInstance();
}
