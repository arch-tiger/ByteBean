package io.github.archtiger.bytebean.extensions.fixtures.entity;

import java.lang.invoke.MethodHandles;
import java.util.Base64;

/**
 * synthetic / 桥接命名入口夹具工厂：加载仅含 public synthetic getter 与 public 桥接 getter 的类。
 * <p>
 * 两个入口在源码中均无真实声明，用于验证视图不因产生方式过滤。
 */
public final class SyntheticBridgeNamingEntity {

    private static final String CLASS_BYTES =
            "yv66vgAAAD0ADQEAXGlvL2dpdGh1Yi9hcmNodGlnZXIvYnl0ZWJlYW4vZXh0ZW5zaW9ucy9maXh0dXJlcy9lbnRpdHkvU3ludGhldGljQnJpZGdlTmFtaW5nR2VuZXJhdGVkRW50aXR5BwABAQAQamF2YS9sYW5nL09iamVjdAcAAwEADGdldFN5bnRoZXRpYwEAFCgpTGphdmEvbGFuZy9TdHJpbmc7AQADc3luCAAHAQAJZ2V0QnJpZGdlAQAGYnJpZGdlCAAKAQAEQ29kZQABAAIABAAAAAAAAhABAAUABgABAAwAAAAPAAEAAQAAAAMSCLAAAAAAEEEACQAGAAEADAAAAA8AAQABAAAAAxILsAAAAAAAAA==";
    private static final Class<?> GENERATED_TYPE = defineType();

    private SyntheticBridgeNamingEntity() {
    }

    /**
     * 取得生成的命名视图类型。
     *
     * @return 含 synthetic 与桥接入口的类对象
     */
    public static Class<?> entityType() {
        return GENERATED_TYPE;
    }

    private static Class<?> defineType() {
        try {
            return MethodHandles.lookup().defineClass(Base64.getDecoder().decode(CLASS_BYTES));
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot define synthetic/bridge fixture", exception);
        }
    }
}
