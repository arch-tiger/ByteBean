package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class PrivateNoArgCtorBeanEntity {

    private String name;

    private PrivateNoArgCtorBeanEntity() {
    }

}
