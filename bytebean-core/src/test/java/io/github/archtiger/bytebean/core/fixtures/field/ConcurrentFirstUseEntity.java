package io.github.archtiger.bytebean.core.fixtures.field;

/**
 * 并发首次使用夹具：仅由并发用例触达，保证首次生成访问器发生在多线程竞争下。
 */
public class ConcurrentFirstUseEntity {

    private int value = 1;

    public int getValue() {
        return value;
    }
}
