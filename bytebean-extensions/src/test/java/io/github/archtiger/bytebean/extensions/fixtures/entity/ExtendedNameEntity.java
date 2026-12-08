package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

/**
 * 继承链子类夹具：自有 name，协变覆写 getData()/setData(String) 遮蔽父类 Object 版本。
 */
@Setter
public class ExtendedNameEntity extends BaseIdEntity {

    @Getter
    private String name;
    private String data;

    @Override
    public String getData() {
        return data;
    }

}
