package com.github.archtiger.bytebean.extensions.fixtures.entity;

import java.util.List;
import java.util.Map;

public class ComplexTypeSourceEntity {

    private String name;
    private List<String> tags;
    private Map<String, String> metadata;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
    }
}
