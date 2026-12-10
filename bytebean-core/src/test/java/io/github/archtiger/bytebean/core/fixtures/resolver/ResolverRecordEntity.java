package io.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 记录类夹具，用于验证 {@code java.lang.Record} 声明的方法被过滤，记录类自身生成的覆写保留。
 */
public record ResolverRecordEntity(String name, int age) {
}
