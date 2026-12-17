package io.github.archtiger.bytebean.core.fixtures.loader;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * 隔离类加载器夹具：自行定义目标类的副本，阻断 class 资源读取。
 */
public final class DetachedClassLoader extends ClassLoader {

    private DetachedClassLoader() {
        super(null);
    }

    /**
     * 创建阻断资源读取的加载器。
     *
     * @return 资源恒为 null 的加载器
     */
    public static DetachedClassLoader blockingResources() {
        return new DetachedClassLoader();
    }

    /**
     * 以父加载器可见的字节定义目标类的副本。
     *
     * @param source 源类
     * @return 由本加载器定义的副本类
     */
    public Class<?> define(Class<?> source) {
        final byte[] bytes = readBytes(source);
        return defineClass(source.getName(), bytes, 0, bytes.length);
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        return null;
    }

    private static byte[] readBytes(Class<?> source) {
        final String path = "/" + source.getName().replace('.', '/') + ".class";
        try (InputStream in = source.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Cannot read class resource: " + path);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
