package io.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 包私有 Record，规范构造器非 public：验证 Record 目标必须以 public 规范构造器为前提。
 *
 * @param name 名称
 */
record NonPublicCanonicalRecordTargetEntity(String name) {
}
