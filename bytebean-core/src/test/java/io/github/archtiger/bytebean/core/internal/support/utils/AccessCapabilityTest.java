package io.github.archtiger.bytebean.core.internal.support.utils;

import io.github.archtiger.bytebean.core.fixtures.loader.DetachedClassLoader;
import io.github.archtiger.bytebean.core.fixtures.method.MethodEntity;
import org.junit.jupiter.api.Test;

import java.awt.Point;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AccessCapability} 访问能力探针测试（AC-001 ~ AC-008）。
 * <p>
 */
class AccessCapabilityTest {

    /** AC-001：普通 Bean 具备私有访问权，JDK 未开放模块中的公开类降为仅 public。 */
    @Test
    void ac001LevelOfThreeTiers() {
        assertSame(AccessCapability.Level.PRIVATE, AccessCapability.levelOf(MethodEntity.class));
        assertSame(AccessCapability.Level.PUBLIC_ONLY, AccessCapability.levelOf(String.class));
        assertSame(AccessCapability.Level.PUBLIC_ONLY, AccessCapability.levelOf(ArrayList.class));
        assertSame(AccessCapability.Level.PUBLIC_ONLY, AccessCapability.levelOf(Runnable.class));
    }

    /** AC-002：primitive、数组、隐藏类与包私有类整体排除。 */
    @Test
    void ac002UnsupportedTargetsAreNone() {
        assertSame(AccessCapability.Level.NONE, AccessCapability.levelOf(int.class));
        assertSame(AccessCapability.Level.NONE, AccessCapability.levelOf(String[].class));
        assertSame(AccessCapability.Level.NONE, AccessCapability.levelOf(Collections.emptyList().getClass()));

        Runnable lambda = () -> {
        };
        assertTrue(lambda.getClass().isHidden());
        assertSame(AccessCapability.Level.NONE, AccessCapability.levelOf(lambda.getClass()));
    }

    /** AC-003：字段准入按声明类档位判定，仅 public 且类型可公开访问的字段可用。 */
    @Test
    void ac003FieldUsability() throws Exception {
        Field privateField = String.class.getDeclaredField("value");
        assertFalse(AccessCapability.isUsable(privateField));

        Field publicField = Point.class.getField("x");
        assertTrue(AccessCapability.isUsable(publicField));

        Field ownField = MethodEntity.class.getDeclaredField("intValue");
        assertTrue(AccessCapability.isUsable(ownField));
    }

    /** AC-004：方法准入排除非 public 方法与签名不可公开访问的方法。 */
    @Test
    void ac004MethodUsability() throws Exception {
        assertTrue(AccessCapability.isUsable(ArrayList.class.getMethod("size")));
        assertTrue(AccessCapability.isUsable(String.class.getMethod("length")));

        Method privateMethod = ArrayList.class.getDeclaredMethod("grow", int.class);
        assertFalse(AccessCapability.isUsable(privateMethod));

        Method typeVariableMethod = List.class.getMethod("toArray", Object[].class);
        assertTrue(AccessCapability.isUsable(typeVariableMethod));
    }

    /** AC-005：构造器准入只保留 public 构造器。 */
    @Test
    void ac005ConstructorUsability() throws Exception {
        assertTrue(AccessCapability.isUsable(String.class.getConstructor()));
        assertTrue(AccessCapability.isUsable(String.class.getConstructor(String.class)));
        assertFalse(AccessCapability.isUsable(Collections.class.getDeclaredConstructor()));

        for (java.lang.reflect.Constructor<?> constructor : String.class.getDeclaredConstructors()) {
            assertEquals(java.lang.reflect.Modifier.isPublic(constructor.getModifiers()),
                    AccessCapability.isUsable(constructor), constructor.toString());
        }
    }

    /** AC-006：类型可公开访问要求全部外层类 public、包已导出，数组递归判定组件类型。 */
    @Test
    void ac006PubliclyAccessibleType() {
        assertTrue(AccessCapability.isPubliclyAccessible(String.class));
        assertTrue(AccessCapability.isPubliclyAccessible(int.class));
        assertTrue(AccessCapability.isPubliclyAccessible(String[].class));
        assertTrue(AccessCapability.isPubliclyAccessible(java.util.Map.Entry.class));

        assertFalse(AccessCapability.isPubliclyAccessible(Collections.emptyList().getClass()));

        Runnable lambda = () -> {
        };
        assertFalse(AccessCapability.isPubliclyAccessible(lambda.getClass()));
    }

    /** AC-008：core 已读取模块且能解析为同一个 Class 的目标可引用；隔离加载器里的副本不可引用。 */
    @Test
    void ac008ModuleReference() {
        assertTrue(AccessCapability.canReference(String.class));
        assertTrue(AccessCapability.canReference(Point.class));
        assertTrue(AccessCapability.canReference(AccessCapability.class));

        Class<?> copy = DetachedClassLoader.blockingResources().define(MethodEntity.class);
        assertFalse(AccessCapability.canReference(copy), "core 加载器解析到的是另一份类，不得引用");
    }

    /** AC-007：探测结果按 Class 缓存，多次调用返回同一档位。 */
    @Test
    void ac007LevelIsCached() {
        for (int i = 0; i < 3; i++) {
            assertSame(AccessCapability.Level.PUBLIC_ONLY, AccessCapability.levelOf(String.class));
            assertSame(AccessCapability.Level.PRIVATE, AccessCapability.levelOf(MethodEntity.class));
            assertEquals(AccessCapability.Level.NONE, AccessCapability.levelOf(int.class));
        }
    }
}
