package io.github.archtiger.bytebean.core.internal.support.constant;

/**
 * 两族实现（生成类 / 句柄类）共用的零长参数数组。
 * <p>
 * 零长数组不可写元素，可安全共享给任意调用方；集中一份，避免各调用点或各实现各自 new。
 *
 * @author archtiger
 */
public final class SharedArgs {

    /** 共享零长参数数组，禁止替换为可变数组。 */
    public static final Object[] EMPTY_PARAMS = new Object[0];

    private SharedArgs() {
    }
}
