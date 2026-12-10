package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * 含与 Object 通用方法同名写入入口的目标夹具。
 */
@Setter
@Getter
public class ObjectMethodTargetEntity {

    private String toString;
    private String name;
}
