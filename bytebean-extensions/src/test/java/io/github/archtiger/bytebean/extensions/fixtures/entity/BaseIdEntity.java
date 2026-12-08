package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * 继承链父类夹具：id 与 Object 形态的 data，供子类遮蔽/协变场景使用。
 */
@Setter
@Getter
public class BaseIdEntity {

    private Integer id;
    private Object data;

}
