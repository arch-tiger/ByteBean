package com.github.archtiger.bytebean.extensions.fixtures.entity;

/**
 * 规范构造器之外还声明了更大参数量 public 构造器的 Record，
 * 验证重建走规范构造器而非「参数最多的构造器」。
 *
 * @param name 名称
 */
public record WideCtorRecordTargetEntity(String name) {

    public WideCtorRecordTargetEntity(String name, Integer extra) {
        this(name);
    }
}
