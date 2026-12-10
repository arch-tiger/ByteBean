package io.github.archtiger.bytebean.extensions.fixtures.entity;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class IdNameTargetEntity {

    private Integer id;
    private String name;

    /**
     * 场景用例通过 age 同名属性写入 id，验证冷缓存并发计划稳定。
     *
     * @param age 来源分量值
     */
    public void setAge(Integer age) {
        this.id = age;
    }

}
