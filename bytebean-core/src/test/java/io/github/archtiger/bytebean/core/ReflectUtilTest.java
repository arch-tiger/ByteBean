package io.github.archtiger.bytebean.core;

import io.github.archtiger.bytebean.core.fixtures.loader.DetachedClassLoader;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeclarationOrderEntity;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ReflectUtil} 行为测试：验证 Hutool 口径的原始视图语义、getDeclared 过滤入口、
 * 缓存复用与不可变返回、弱键弱值不钉住目标 Class。
 * <p>
 * 通过「原始视图」和「过滤视图」的对比，确认实现没有把过滤结果误当成缓存源。
 */
class ReflectUtilTest {

    /**
     * 提供默认方法，用于验证 {@link ReflectUtil#getMethods(Class)} 会收集接口默认方法。
     */
    interface DefaultMethodHolder {
        default void defaultMethod() {
        }
    }

    /**
     * 接口目标类型夹具：
     * 接口类型的方法原始视图直接使用 JDK {@code Class#getMethods()}。
     */
    interface TargetInterface {
        void abstractMethod();

        default void defaultMethod() {
        }
    }

    /**
     * 父类字段夹具：覆盖不同可见性、static、transient，以及会被子类遮蔽的同名字段。
     */
    static class ParentFields {
        public String publicField;
        protected int protectedField;
        String packageField;
        private String privateField;
        public static int staticField;
        public transient int transientField;
    }

    /**
     * 子类字段夹具：
     * 自身声明 private 字段，并遮蔽父类 publicField。
     */
    static class ChildFields extends ParentFields {
        public String publicField;
        private String childField;
    }

    /**
     * 父类方法夹具：
     * 实现接口以提供默认方法；同时声明 public/protected/default/private/static 方法，
     * 并声明可被子类覆写的 getValue。
     */
    static class ParentMethods implements DefaultMethodHolder {
        public String getValue() {
            return "parent";
        }

        public void parentPublic() {
        }

        protected void parentProtected() {
        }

        void parentPackage() {
        }

        private void parentPrivate() {
        }

        public static void parentStatic() {
        }
    }

    /**
     * 子类方法夹具：
     * 覆写 getValue，声明 private/static 方法，并声明两个重载方法。
     */
    static class ChildMethods extends ParentMethods {
        @Override
        public String getValue() {
            return "child";
        }

        public void childPublic() {
        }

        private void childPrivate() {
        }

        public static void childStatic() {
        }

        public int overloaded(int value) {
            return value;
        }

        public int overloaded(String value) {
            return value.length();
        }
    }

    /**
     * 构造器夹具：覆盖 public/protected/default/private 四种可见性。
     */
    static class ConstructorFixture {
        public ConstructorFixture() {
        }

        protected ConstructorFixture(int value) {
        }

        ConstructorFixture(String value) {
        }

        private ConstructorFixture(double value) {
        }
    }

    /**
     * 验证 {@link ReflectUtil#getFields(Class)} 的 Hutool 语义：父子链字段全量保留
     * （含 private/static/transient、同名字段不去重），子类在前。
     */
    @Test
    void getFieldsReturnsWholeInheritanceChain() {
        List<Field> fields = ReflectUtil.getFields(ChildFields.class);
        Set<String> names = names(fields);

        assertTrue(names.containsAll(Set.of(
                "childField",
                "publicField",
                "protectedField",
                "packageField",
                "privateField",
                "staticField",
                "transientField"
        )));

        Field firstPublicField = fields.stream()
                .filter(field -> field.getName().equals("publicField"))
                .findFirst()
                .orElseThrow();
        assertSame(ChildFields.class, firstPublicField.getDeclaringClass());
        // 父类同名字段未被去重，仍在视图中
        assertTrue(fields.stream().anyMatch(field ->
                field.getName().equals("publicField") && field.getDeclaringClass() == ParentFields.class));
    }

    /**
     * 验证 {@code getDeclaredFields} 只保留目标类自身声明字段，是全量视图的子集。
     */
    @Test
    void getDeclaredFieldsFiltersToTargetClass() {
        Set<String> declaredNames = names(ReflectUtil.getDeclaredFields(ChildFields.class));
        assertEquals(Set.of("childField", "publicField"), declaredNames);
        assertTrue(names(ReflectUtil.getFields(ChildFields.class)).containsAll(declaredNames));
    }

    /**
     * 验证字段缓存约定：条目存活期间同一目标类命中同一份缓存实例，且缓存内容不可被外部修改。
     */
    @Test
    void fieldsCacheReturnsImmutableSameInstance() {
        List<Field> fields = ReflectUtil.getFields(ChildFields.class);
        assertSame(fields, ReflectUtil.getFields(ChildFields.class));
        assertThrows(UnsupportedOperationException.class, fields::clear);
    }

    /**
     * 验证 {@link ReflectUtil#getMethods(Class)} 的 Hutool 口径：父类链、Object、接口默认方法
     * 全量收录，按「返回类型#方法名#参数类型」去重。
     */
    @Test
    void getMethodsReturnsHutoolRawView() {
        List<Method> methods = ReflectUtil.getMethods(ChildMethods.class);
        Set<String> names = names(methods);

        assertTrue(names.containsAll(Set.of(
                "childPublic",
                "childPrivate",
                "childStatic",
                "getValue",
                "overloaded",
                "parentPublic",
                "parentProtected",
                "parentPackage",
                "parentPrivate",
                "parentStatic",
                "defaultMethod",
                "toString"
        )));

        // 父子同签名同返回值只留先出现的子类声明
        List<Method> getValueMethods = methods.stream()
                .filter(method -> method.getName().equals("getValue"))
                .toList();
        assertEquals(1, getValueMethods.size());
        assertSame(ChildMethods.class, getValueMethods.get(0).getDeclaringClass());
        // 同名不同参的重载键不同，两份都保留
        assertEquals(2, methods.stream()
                .filter(method -> method.getName().equals("overloaded"))
                .count());
    }

    /**
     * 验证 {@link ReflectUtil#getDeclaredMethods(Class)} 只保留目标类自身声明方法：
     * 不包含父类方法、Object 方法和接口默认方法，但两个重载方法都应保留。
     */
    @Test
    void getDeclaredMethodsFiltersToTargetClass() {
        List<Method> methods = ReflectUtil.getDeclaredMethods(ChildMethods.class);
        Set<String> names = names(methods);

        assertEquals(Set.of(
                "childPublic",
                "childPrivate",
                "childStatic",
                "getValue",
                "overloaded"
        ), names);
        assertEquals(2, methods.stream()
                .filter(method -> method.getName().equals("overloaded"))
                .count());
    }

    /**
     * 验证目标类型为接口时，原始视图来自 JDK {@code Class#getMethods()}；
     * 接口自身声明的抽象方法与默认方法都在结果中。
     */
    @Test
    void getMethodsForInterfaceUsesJdkMethodView() {
        Set<String> all = names(ReflectUtil.getMethods(TargetInterface.class));
        assertTrue(all.containsAll(Set.of("abstractMethod", "defaultMethod")));
        assertEquals(all, names(ReflectUtil.getDeclaredMethods(TargetInterface.class)));
    }

    /**
     * 验证构造器视图对齐 Hutool 口径：全部声明构造器含 private、不按可见性过滤，
     * 条目存活期间复用同一份缓存且列表不可变。
     */
    @Test
    void constructorsFollowHutoolSemantics() {
        List<Constructor<?>> constructors = ReflectUtil.getConstructors(ConstructorFixture.class);

        assertSame(constructors, ReflectUtil.getConstructors(ConstructorFixture.class));
        assertThrows(UnsupportedOperationException.class, constructors::clear);

        assertTrue(constructors.stream().anyMatch(c -> Modifier.isPrivate(c.getModifiers())));
        assertEquals(4, constructors.size());
        assertEquals(Set.of(0, 1), constructors.stream()
                .map(Constructor::getParameterCount)
                .collect(Collectors.toSet()));
    }

    /**
     * 验证所有对外入口对 null 入参统一抛出 NullPointerException。
     */
    @Test
    void nullInputThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> ReflectUtil.getFields(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getDeclaredFields(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getMethods(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getDeclaredMethods(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getConstructors(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getNoArgConstructor(null));
    }

    /**
     * 验证三个弱键弱值缓存都不经值反向钉住目标 Class：只经 {@link ReflectUtil} 访问过的类，
     * 脱离引用后 Class 与其 ClassLoader 均可回收。
     */
    @Test
    void cachesDoNotPinTargetClass() throws Exception {
        DetachedClassLoader loader = DetachedClassLoader.blockingResources();
        WeakReference<Class<?>> classReference = new WeakReference<>(touchAllCaches(loader));
        WeakReference<ClassLoader> loaderReference = new WeakReference<>(loader);
        loader = null;

        assertTrue(awaitCleared(classReference), "缓存不应阻止目标 Class 回收");
        assertTrue(awaitCleared(loaderReference), "目标 ClassLoader 应可回收");
    }

    /**
     * 提取成员名称集合，忽略 JVM 未定义的反射顺序，只断言集合内容。
     */
    private static Set<String> names(List<? extends Member> members) {
        return members.stream()
                .map(Member::getName)
                .collect(Collectors.toSet());
    }

    // 目标类只经三个缓存访问，不触碰解析器与其他按类缓存
    private static Class<?> touchAllCaches(DetachedClassLoader loader) {
        Class<?> loaded = loader.define(ResolverDeclarationOrderEntity.class);
        ReflectUtil.getFields(loaded);
        ReflectUtil.getMethods(loaded);
        ReflectUtil.getConstructors(loaded);
        return loaded;
    }

    private static boolean awaitCleared(WeakReference<?> reference) throws InterruptedException {
        for (int i = 0; i < 60; i++) {
            System.gc();
            Thread.sleep(50);
            if (reference.get() == null) {
                return true;
            }
        }
        return false;
    }
}
