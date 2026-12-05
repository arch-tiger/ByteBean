package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * record 来源夹具，extra 组件在多数目标中无对应属性。
 *
 * @param name    名称
 * @param age     年龄
 * @param enabled 是否启用
 * @param extra   额外字段
 */
public record SourceRecordEntity(String name, Integer age, Boolean enabled, String extra) {
}
