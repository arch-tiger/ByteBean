package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * 仅以 Boolean 包装类型 isXxx 暴露 enabled 的来源夹具，验证其被识别为 getter 并参与配对。
 */
@Setter
public class WrapperIsGetterSourceEntity {

    @Getter
    private String name;
    private Boolean enabled;

    public Boolean isEnabled() {
        return enabled;
    }

}
