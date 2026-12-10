package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * value 属性类型为 Number 的目标夹具，验证严格匹配仅接受完全相等类型。
 */
@Setter
@Getter
public class SubTypeValueTargetEntity {

    private String name;
    private Number value;
}
