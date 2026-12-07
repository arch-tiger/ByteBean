package com.github.archtiger.bytebean.core.fixtures.method;

/**
 * 夹具 N：自行覆写共享约定的默认行为，用于验证同签名只保留实体声明。
 */
public class DefaultMethodOverrideEntity implements DefaultMethodHolderFixture {

    /**
     * 覆写默认行为。
     *
     * @return 实体覆写结果
     */
    @Override
    public String defaultMethod() {
        return "override-method";
    }
}
