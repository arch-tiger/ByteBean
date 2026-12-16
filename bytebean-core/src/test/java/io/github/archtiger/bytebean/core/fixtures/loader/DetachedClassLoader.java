package io.github.archtiger.bytebean.core.fixtures.loader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * 隔离类加载器夹具：自行定义目标类的副本，并按模式改写 class 资源读取行为。
 * <p>
 * 用于验证「读不到 class 资源」与「资源体积异常」两种不可信 ClassLoader 场景。
 */
public final class DetachedClassLoader extends ClassLoader {

    private final int fakeClassBytes;

    private DetachedClassLoader(int fakeClassBytes) {
        super(null);
        this.fakeClassBytes = fakeClassBytes;
    }

    /**
     * 阻止读取任何 class 资源。
     *
     * @return 资源恒为 null 的加载器
     */
    public static DetachedClassLoader blockingResources() {
        return new DetachedClassLoader(0);
    }

    /**
     * 返回指定长度的伪 class 资源。
     *
     * @param size 伪资源字节数
     * @return 资源体积被放大的加载器
     */
    public static DetachedClassLoader fakeClassResource(int size) {
        return new DetachedClassLoader(size);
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
        if (fakeClassBytes > 0) {
            return new ByteArrayInputStream(new byte[fakeClassBytes]);
        }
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
