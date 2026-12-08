package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

@Setter
@Getter
public class ComplexTypeSourceEntity {

    private String name;
    private List<String> tags;
    private Map<String, String> metadata;

}
