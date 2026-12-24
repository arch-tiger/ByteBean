package io.github.archtiger.bytebean.core.invoker.constructor;

/**
 * 机制层构造器调用器：只接受声明类内的局部索引，由聚合层完成统一索引 → 局部索引的唯一映射。
 * <p>
 * 与公开接口 {@link ConstructorInvoker} 不互相继承：基础实现（生成类 / {@code ConstructorHandleInvoker} /
 * {@code ConstructorByteCodeInvoker}）只实现本接口，聚合层 {@code ConstructorAccessors} 只实现公开接口。
 * 所有入口的共同异常行为：索引越界、参数数量不符、不存在无参构造器抛 {@link IllegalArgumentException}；
 * 引用类型不兼容抛 {@link ClassCastException}；参数数组为 {@code null} 且构造器有参、或基本类型参数为 {@code null}
 * 抛 {@link NullPointerException}；目标构造器自身抛出的运行时异常与 {@link Error} 原样透出。
 */
public interface RawConstructorInvoker {

    /**
     * 按声明类局部索引调用构造器创建新实例。
     *
     * @param index 声明类内局部构造器索引
     * @param args  构造器参数数组，可为null表示无参构造器
     * @return 新创建的对象实例
     * @throws IllegalArgumentException 如果索引超出范围或参数数量不符
     * @throws ClassCastException       如果引用类型参数不兼容
     * @throws NullPointerException     如果参数数组为null且构造器有参，或基本类型参数为null
     */
    Object newInstance(int index, Object... args);

    /**
     * 调用目标类的无参构造器创建新实例。
     *
     * @return 新创建的对象实例
     * @throws IllegalArgumentException 目标类不存在无参构造器时
     */
    Object newInstance();
}
