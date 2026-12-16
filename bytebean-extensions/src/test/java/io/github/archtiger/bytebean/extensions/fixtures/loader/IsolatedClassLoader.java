package io.github.archtiger.bytebean.extensions.fixtures.loader;

/**
 * 隔离类加载器夹具：自行定义测试期生成的类，不向父加载器委派。
 */
public final class IsolatedClassLoader extends ClassLoader {

    public IsolatedClassLoader() {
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
