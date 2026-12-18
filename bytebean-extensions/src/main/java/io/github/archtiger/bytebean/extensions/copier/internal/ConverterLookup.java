package io.github.archtiger.bytebean.extensions.copier.internal;

import io.github.archtiger.bytebean.extensions.copier.Converter;
import io.github.archtiger.bytebean.extensions.copier.ConverterKey;

/**
 * 转换器查找函数：把「注册表」抽象成一次纯查表，供复制计划在执行期取 converter。
 * <p>
 * 由同包的 {@code BeanCopier} 用 {@code ConverterRegistry} 的包内查表方法构造，
 * 因此 {@code copier/internal} 无需接触注册表本身，也无需它对外暴露查表入口。
 * 传入 {@link #NONE} 表示本次调用没有可用 converter，计划走严格匹配快路径。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
@FunctionalInterface
public interface ConverterLookup {

    /** 空查找：恒未命中，等价于「本次调用不带注册表」。 */
    ConverterLookup NONE = key -> null;

    /**
     * 按类型对查找 converter。
     *
     * @param key 类型对键，非 null
     * @return 命中的 converter，未命中返回 null
     */
    Converter<?, ?> lookup(ConverterKey key);
}
