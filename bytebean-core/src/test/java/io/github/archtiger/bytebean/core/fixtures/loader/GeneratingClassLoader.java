package io.github.archtiger.bytebean.core.fixtures.loader;

/**
 * 生成类加载器夹具：仅提供 {@code defineClass} 入口，用于加载测试期生成的字节码。
 */
public final class GeneratingClassLoader extends ClassLoader {

    public GeneratingClassLoader() {
        super(null);
    }

    /**
     * 定义测试期生成的类。
     *
     * @param name  二进制类名
     * @param bytes class 字节码
     * @return 定义的类
     */
    public Class<?> define(String name, byte[] bytes) {
        return defineClass(name, bytes, 0, bytes.length);
    }
}
