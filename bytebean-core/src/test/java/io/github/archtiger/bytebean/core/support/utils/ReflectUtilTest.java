package io.github.archtiger.bytebean.core.support.utils;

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
 * {@link ReflectUtil} 行为测试。
 * <p>
 * 本类验证的核心约定：
 * <ol>
 *   <li>字段、方法、构造器各自只有一份原始缓存，条目存活期间重复调用返回同一不可变列表；</li>
 *   <li>对外方法只做过滤，不重新反射；</li>
 *   <li>行为对齐 Hutool ReflectUtil：字段/方法包含父类链，方法还包含 Object 与接口默认方法；</li>
 *   <li>构造器包含 private，构造器不继承；</li>
 *   <li>缓存为弱键弱值，不阻止目标 Class 与 ClassLoader 回收。</li>
 * </ol>
 * 测试通过“原始视图”和“过滤视图”的对比，确认实现没有把过滤结果误当成缓存源。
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
     * 验证 {@link ReflectUtil#getFields(Class)} 返回 Hutool 语义的完整字段视图：
     * 目标类与父类链字段都在结果中，并且子类字段排在父类字段之前。
     */
    @Test
    void getFieldsReturnsWholeInheritanceChain() {
        List<Field> fields = ReflectUtil.getFields(ChildFields.class);
        Set<String> names = names(fields);

        // private、static、transient 字段也保留在原始视图中，过滤交给调用方完成
        assertTrue(names.containsAll(Set.of(
                "childField",
                "publicField",
                "protectedField",
                "packageField",
                "privateField",
                "staticField",
                "transientField"
        )));

        // 子类在前：第一个 publicField 必须来自 ChildFields
        Field firstPublicField = fields.stream()
                .filter(field -> field.getName().equals("publicField"))
                .findFirst()
                .orElseThrow();
        assertSame(ChildFields.class, firstPublicField.getDeclaringClass());
        // 父类同名字段没有被去重，仍然保留在原始视图中
        assertTrue(fields.stream().anyMatch(field ->
                field.getName().equals("publicField") && field.getDeclaringClass() == ParentFields.class));
    }

    /**
     * 验证字段过滤视图：
     * <ul>
     *   <li>{@code getDeclaredFields} 只保留目标类自身声明字段；</li>
     *   <li>{@code getFieldsDirectly(false)} 与之一致；</li>
     *   <li>{@code getFieldsDirectly(true)} 与原始全量视图一致。</li>
     * </ul>
     */
    @Test
    void getDeclaredFieldsAndGetFieldsDirectlyFilterRawView() {
        Set<String> declaredNames = names(ReflectUtil.getDeclaredFields(ChildFields.class));
        assertEquals(Set.of("childField", "publicField"), declaredNames);

        assertEquals(declaredNames, names(ReflectUtil.getFieldsDirectly(ChildFields.class, false)));
        assertEquals(names(ReflectUtil.getFields(ChildFields.class)),
                names(ReflectUtil.getFieldsDirectly(ChildFields.class, true)));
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
     * 验证 {@link ReflectUtil#getMethods(Class)} 返回原始方法视图：
     * 包含目标类、父类链、Object 方法和接口默认方法；同一方法对象只保留首次出现。
     */
    @Test
    void getMethodsReturnsHutoolRawView() {
        List<Method> methods = ReflectUtil.getMethods(ChildMethods.class);
        Set<String> names = names(methods);

        // 不同可见性、static、Object、接口默认方法都保留在原始视图中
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

        // 子类覆写的 getValue 与父类 getValue 是不同方法对象，两者都在原始视图中，子类在前
        List<Method> getValueMethods = methods.stream()
                .filter(method -> method.getName().equals("getValue"))
                .toList();
        assertEquals(2, getValueMethods.size());
        assertSame(ChildMethods.class, getValueMethods.get(0).getDeclaringClass());
        assertSame(ChildMethods.class.getSuperclass(), getValueMethods.get(1).getDeclaringClass());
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
     * 验证 {@link ReflectUtil#getMethodsDirectly(Class, boolean, boolean)} 的两个开关：
     * <ul>
     *   <li>{@code withSupers=false} 只看目标类自身声明方法；</li>
     *   <li>{@code withSupers=true} 额外包含父类链与接口方法；</li>
     *   <li>{@code withMethodFromObject=false} 移除 Object 方法。</li>
     * </ul>
     */
    @Test
    void getMethodsDirectlyHonorsFlags() {
        Set<String> declaredOnly = names(ReflectUtil.getMethodsDirectly(ChildMethods.class, false, false));
        assertTrue(declaredOnly.contains("childPublic"));
        assertFalse(declaredOnly.contains("parentPublic"));
        assertFalse(declaredOnly.contains("toString"));

        Set<String> withSupersWithoutObject = names(ReflectUtil.getMethodsDirectly(ChildMethods.class, true, false));
        assertTrue(withSupersWithoutObject.contains("parentPublic"));
        assertTrue(withSupersWithoutObject.contains("defaultMethod"));
        assertFalse(withSupersWithoutObject.contains("toString"));

        Set<String> withObject = names(ReflectUtil.getMethodsDirectly(ChildMethods.class, true, true));
        assertTrue(withObject.contains("toString"));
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
     * 验证构造器缓存约定：
     * <ul>
     *   <li>{@code getConstructors} 与 {@code getDeclaredConstructors} 共用同一份缓存；</li>
     *   <li>构造器原始视图包含 private；</li>
     *   <li>缓存列表不可变；</li>
     *   <li>{@code getConstructorsDirectly} 每次直接反射获取，不复用缓存实例。</li>
     * </ul>
     */
    @Test
    void constructorsUseSingleCacheAndIncludePrivate() {
        List<Constructor<?>> constructors = ReflectUtil.getConstructors(ConstructorFixture.class);

        assertSame(constructors, ReflectUtil.getConstructors(ConstructorFixture.class));
        assertSame(constructors, ReflectUtil.getDeclaredConstructors(ConstructorFixture.class));
        assertThrows(UnsupportedOperationException.class, constructors::clear);

        // Hutool 语义：private 构造器也保留在原始视图中
        assertTrue(constructors.stream().anyMatch(c -> Modifier.isPrivate(c.getModifiers())));
        assertEquals(Set.of(0, 1), constructors.stream()
                .map(Constructor::getParameterCount)
                .collect(Collectors.toSet()));

        List<Constructor<?>> direct = ReflectUtil.getConstructorsDirectly(ConstructorFixture.class);
        assertNotSame(constructors, direct);
        assertEquals(constructors.size(), direct.size());
    }

    /**
     * 验证所有对外入口对 null 入参统一抛出 NullPointerException。
     */
    @Test
    void nullInputThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> ReflectUtil.getFields(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getDeclaredFields(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getFieldsDirectly(null, true));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getMethods(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getDeclaredMethods(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getMethodsDirectly(null, true, true));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getConstructors(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getDeclaredConstructors(null));
        assertThrows(NullPointerException.class, () -> ReflectUtil.getConstructorsDirectly(null));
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
     * 提取成员名称集合，用于忽略 JVM 未定义的反射顺序，只断言成员集合是否符合预期。
     *
     * @param members 字段/方法/构造器列表
     * @return 成员名称集合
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
