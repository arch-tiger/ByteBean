package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;

/**
 * 无 setter 目标夹具：仅有 getter，属性恒为构造时的 keep 值。
 */
@Getter
public class NoSetterTargetEntity {

    private String title = "keep";

}
