package io.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 包私有 Record，规范构造器非 public，验证 Record 目标任意权限均可重建。
 *
 * @param name 名称
 */
record NonPublicCanonicalRecordTargetEntity(String name) {
}
