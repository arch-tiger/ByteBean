package com.github.archtiger.bytebean.core.support.model;

import java.util.List;

/**
 * 字段 invoker 生成的输入上下文。
 * <p>
 * 封装「字段声明类 + 该类声明的一组字段」，作为 invoker.of() 的唯一入口参数。
 * 每个 instance 对应一个 {@link FieldByteCodeInvokerGenerator} / VarHandle 构建单元，
 * 保证 generator 内部只需处理「传入类自己声明的字段」，不会因父类 private 字段访问权限而炸掉。
 * <p>
 * 字段列表由上层（Factory）从 {@link ByteBeanMemberResolver#resolveFields(Class)} 全量结果中
 * 按 {@link FieldAccessMeta#field()}.getDeclaringClass() 过滤后传入。generator 不感知继承链。
 *
 * @param declaringClass 字段声明类——也是 generator 内部用来拿 lookup 的类
 * @param fields         该类声明的、需要生成 invoker 的字段列表（顺序即局部索引顺序）
 * @author archtiger
 */
public record FieldInvokerInput(Class<?> declaringClass, List<FieldAccessMeta> fields) {
}
