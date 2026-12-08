package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * 提供 primitive int getValue 的来源夹具，与 primitive 组件 Record 精确匹配。
 */
@Setter
@Getter
public class IntValueSourceEntity {

    private int value;

}
