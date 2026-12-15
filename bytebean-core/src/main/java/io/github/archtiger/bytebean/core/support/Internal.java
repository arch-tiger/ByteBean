package io.github.archtiger.bytebean.core.support;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记不属于对外契约的内部类型。
 * <p>
 * 被标记的类型仍需跨模块可见（如供 {@code bytebean-extensions} 复用），但 README「公共 API」未列出，
 * 因此其签名、行为与可见性可随版本演进，调用方不应依赖。
 * <p>
 * 仅保留在源码期：这是给读者与评审的信号，不进入字节码，避免引入运行时依赖。
 */
@Documented
@Retention(RetentionPolicy.SOURCE)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.FIELD})
public @interface Internal {
}
