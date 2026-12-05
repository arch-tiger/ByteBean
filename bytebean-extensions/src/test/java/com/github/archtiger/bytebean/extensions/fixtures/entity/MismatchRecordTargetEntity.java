package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 含 Integer value 组件的 Record 目标，与 String value 来源构成类型不匹配。
 *
 * @param name  名称
 * @param value 数值组件
 */
public record MismatchRecordTargetEntity(String name, Integer value) {
}
