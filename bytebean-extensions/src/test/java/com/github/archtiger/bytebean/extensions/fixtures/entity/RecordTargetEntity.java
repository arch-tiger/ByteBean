package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * bean → record / record → bean 目标夹具，含来源不存在的 city 组件。
 *
 * @param name 名称
 * @param age  年龄
 * @param city 城市
 */
public record RecordTargetEntity(String name, Integer age, String city) {
}
