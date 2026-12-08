package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * 仅含 static getter/setter 的来源夹具，验证 static 方法不参与配对。
 */
public class StaticAccessorSourceEntity {

    @Setter
    @Getter
    private static String name = "static-name";

}
