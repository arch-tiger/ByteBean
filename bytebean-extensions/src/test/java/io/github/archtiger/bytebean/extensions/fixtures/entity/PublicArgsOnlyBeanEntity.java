package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class PublicArgsOnlyBeanEntity {

    private String name;

    public PublicArgsOnlyBeanEntity(String name) {
        this.name = name;
    }

}
