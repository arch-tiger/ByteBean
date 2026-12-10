package io.github.archtiger.bytebean.extensions.fixtures.entity;

import java.lang.invoke.MethodHandles;
import java.util.Base64;

/**
 * synthetic getter 来源夹具工厂：加载仅含 public synthetic 无参 getToken() 的类。
 * <p>
 * javac 源码无法直接声明 synthetic 方法，故内嵌预生成的类字节，确保该入口只能靠 synthetic 放开规则进入复制。
 */
public final class SyntheticGetterSourceEntity {

    private static final String CLASS_BYTES =
            "yv66vgAAAD0AEwEAUmlvL2dpdGh1Yi9hcmNodGlnZXIvYnl0ZWJlYW4vZXh0ZW5zaW9ucy9maXh0dXJlcy9lbnRpdHkvU3ludGhldGljR2V0dGVyVG9rZW5FbnRpdHkHAAEBABBqYXZhL2xhbmcvT2JqZWN0BwADAQAFdG9rZW4BABJMamF2YS9sYW5nL1N0cmluZzsBAAY8aW5pdD4BABUoTGphdmEvbGFuZy9TdHJpbmc7KVYBAAMoKVYMAAcACQoABAAKDAAFAAYJAAIADAEACGdldFRva2VuAQAUKClMamF2YS9sYW5nL1N0cmluZzsBAAZtYXJrZXIIABABAARDb2RlAAEAAgAEAAAAAQACAAUABgAAAAMAAQAHAAgAAQASAAAAFgACAAIAAAAKKrcACyortQANsQAAAAAQAQAOAA8AAQASAAAAEQABAAEAAAAFKrQADbAAAAAAAAEAEAAPAAEAEgAAAA8AAQABAAAAAxIRsAAAAAAAAA==";
    private static final Class<?> GENERATED_TYPE = defineType();

    private SyntheticGetterSourceEntity() {
    }

    /**
     * 取得生成的来源类型。
     *
     * @return 仅含 synthetic getter 的类对象
     */
    public static Class<?> entityType() {
        return GENERATED_TYPE;
    }

    /**
     * 创建来源实例。
     *
     * @param token synthetic getter 返回值
     * @return 生成的来源实例
     */
    public static Object newInstance(String token) {
        try {
            return GENERATED_TYPE.getDeclaredConstructor(String.class).newInstance(token);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Cannot instantiate synthetic getter fixture", exception);
        }
    }

    private static Class<?> defineType() {
        try {
            return MethodHandles.lookup().defineClass(Base64.getDecoder().decode(CLASS_BYTES));
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot define synthetic getter fixture", exception);
        }
    }
}
