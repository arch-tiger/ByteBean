package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * 与常见目标属性完全无交集的来源夹具（只有 label）。
 */
@Setter
@Getter
public class UnmatchedSourceEntity {

    private String label;

}
