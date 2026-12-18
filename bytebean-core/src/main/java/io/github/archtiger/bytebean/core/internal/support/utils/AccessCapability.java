package io.github.archtiger.bytebean.core.internal.support.utils;

import io.github.archtiger.bytebean.core.Internal;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * 目标类与成员的访问能力探针，决定访问器走字节码、句柄回退还是整体排除。
 * <p>
 * 三档语义：
 * <ul>
 *   <li>{@link Level#PRIVATE}：{@code privateLookupIn} 成功，可访问全部实例成员，走字节码策略；</li>
 *   <li>{@link Level#PUBLIC_ONLY}：仅 public 成员可访问（如 JDK 未开放模块中的公开类），
 *       先生成只访问 public 成员的字节码，失败再用 {@link MethodHandles#publicLookup()} 建句柄；</li>
 *   <li>{@link Level#NONE}：整体排除，包括 primitive、数组与隐藏类。</li>
 * </ul>
 * 成员准入按声明类判定：{@code PRIVATE} 声明类的成员全部可用，{@code PUBLIC_ONLY} 声明类只保留
 * public 且签名类型可公开访问的成员，{@code NONE} 声明类的成员全部不可用。
 * <p>
 * 探测结果按 Class 弱键缓存，目标类卸载时自动清除。
 *
 * @author archtiger
 */
@Internal
public final class AccessCapability {

    /**
     * 访问能力分档。
     */
    public enum Level {
        /** 具备私有访问权，可访问全部实例成员。 */
        PRIVATE,
        /** 仅 public 成员可访问，字节码只发射 public 成员，句柄由 {@link MethodHandles#publicLookup()} 建立。 */
        PUBLIC_ONLY,
        /** 无可访问成员，聚合入口直接返回空 Optional。 */
        NONE
    }

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 探测结果缓存；值只含 enum，不引用目标 Class，属小元数据，用 ClassValue 随 Class 生命周期回收。
     */
    private static final ClassValue<Level> LEVEL_CACHE = new ClassValue<>() {
        @Override
        protected Level computeValue(Class<?> type) {
            return probe(type);
        }
    };

    private AccessCapability() {
    }

    /**
     * 返回目标类的访问能力档位。
     *
     * @param type 目标类，不能为 null
     * @return 访问能力档位，探测结果按 Class 缓存
     */
    public static Level levelOf(Class<?> type) {
        return LEVEL_CACHE.get(type);
    }

    /**
     * 字段是否可在当前访问能力下读写。
     * <p>
     * {@code PUBLIC_ONLY} 声明类只保留 public 字段，且字段类型必须可公开访问，
     * 否则 {@code publicLookup} 建不出 VarHandle。
     *
     * @param field 字段，不能为 null
     * @return 可访问返回 true
     */
    public static boolean isUsable(Field field) {
        final Level level = levelOf(field.getDeclaringClass());
        if (level == Level.PRIVATE) {
            return true;
        }
        if (level == Level.NONE) {
            return false;
        }
        return Modifier.isPublic(field.getModifiers()) && isPubliclyAccessible(field.getType());
    }

    /**
     * 方法是否可在当前访问能力下调用。
     * <p>
     * {@code PUBLIC_ONLY} 声明类只保留 public 方法，且返回类型、参数类型必须可公开访问；
     * 再以 {@code publicLookup} 试取句柄，取不到的方法（如 caller-sensitive）一并排除。
     *
     * @param method 方法，不能为 null
     * @return 可调用返回 true
     */
    public static boolean isUsable(Method method) {
        final Level level = levelOf(method.getDeclaringClass());
        if (level == Level.PRIVATE) {
            return true;
        }
        if (level == Level.NONE) {
            return false;
        }
        if (!Modifier.isPublic(method.getModifiers())
                || !isPubliclyAccessible(method.getReturnType())
                || !arePubliclyAccessible(method.getParameterTypes())) {
            return false;
        }
        try {
            MethodHandles.publicLookup().unreflect(method);
            return true;
        } catch (IllegalAccessException | RuntimeException e) {
            return false;
        }
    }

    /**
     * 构造器是否可在当前访问能力下调用。
     *
     * @param constructor 构造器，不能为 null
     * @return 可调用返回 true
     */
    public static boolean isUsable(Constructor<?> constructor) {
        final Level level = levelOf(constructor.getDeclaringClass());
        if (level == Level.PRIVATE) {
            return true;
        }
        if (level == Level.NONE) {
            return false;
        }
        if (!Modifier.isPublic(constructor.getModifiers())
                || !arePubliclyAccessible(constructor.getParameterTypes())) {
            return false;
        }
        try {
            MethodHandles.publicLookup().unreflectConstructor(constructor);
            return true;
        } catch (IllegalAccessException | RuntimeException e) {
            return false;
        }
    }

    /**
     * core 内定义的类能否引用目标类。
     * <p>
     * public 模式的生成类落在 core 模块，符号引用要求 core 已读取目标模块，且 core 自身的加载器
     * 能把目标类名解析为同一个 Class；任一条不满足时生成类会在首次调用解析处失败或指向另一份类，
     * 因此应在生成前判定并交给句柄回退。
     *
     * @param type 目标类，不能为 null
     * @return 可引用返回 true
     */
    public static boolean canReference(Class<?> type) {
        if (!AccessCapability.class.getModule().canRead(type.getModule())) {
            return false;
        }
        try {
            return Class.forName(type.getName(), false, AccessCapability.class.getClassLoader()) == type;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * 类型本身是否可被 {@code publicLookup} 引用。
     * <p>
     * 要求类型及其全部外层类为 public，且所在包对当前模块已导出；数组递归判定组件类型，
     * 基本类型无访问限制。隐藏类不可被外部引用，视为不可访问。
     *
     * @param type 类型，不能为 null
     * @return 可公开访问返回 true
     */
    public static boolean isPubliclyAccessible(Class<?> type) {
        if (type.isPrimitive()) {
            return true;
        }
        if (type.isArray()) {
            return isPubliclyAccessible(type.getComponentType());
        }
        if (type.isHidden()) {
            return false;
        }
        for (Class<?> current = type; current != null; current = current.getEnclosingClass()) {
            if (!Modifier.isPublic(current.getModifiers())) {
                return false;
            }
        }
        return type.getModule().isExported(type.getPackageName());
    }

    // 探测一次并缓存：隐藏类与基本类型、数组无实例成员；privateLookupIn 失败后按公开可访问性降档
    private static Level probe(Class<?> type) {
        if (type.isPrimitive() || type.isArray() || type.isHidden()) {
            return Level.NONE;
        }
        if (hasPrivateAccess(type)) {
            return Level.PRIVATE;
        }
        return isPubliclyAccessible(type) ? Level.PUBLIC_ONLY : Level.NONE;
    }

    /**
     * 私有访问探测：模块路径下缺读边时先补读边再重试。
     * <p>
     * {@code privateLookupIn} 要求本模块读取目标类所在模块。core 在模块路径上是显式模块，
     * 默认不读取调用方模块，缺读边时对调用方模块的成员一律不可见；自动模块则默认读取所有模块。
     * 这里在探测失败后补一条到目标模块的读边，使显式模块与自动模块的行为一致。
     * 读边只补模块可见性，私有访问权仍由调用方的 {@code --add-opens} 授予，不会扩大可访问范围。
     *
     * @param type 目标类
     * @return 具备私有访问权返回 true
     */
    private static boolean hasPrivateAccess(Class<?> type) {
        try {
            MethodHandles.privateLookupIn(type, LOOKUP);
            return true;
        } catch (IllegalAccessException e) {
            return addReadEdge(type) && hasPrivateAccessAfterReadEdge(type);
        }
    }

    /**
     * 补本模块到目标模块的读边。
     *
     * @param type 目标类
     * @return 实际新增读边返回 true；已是自动模块、目标在未命名模块或已可读时返回 false
     */
    private static boolean addReadEdge(Class<?> type) {
        final Module self = AccessCapability.class.getModule();
        final Module target = type.getModule();
        if (!self.isNamed() || !target.isNamed() || self.canRead(target)) {
            return false;
        }
        try {
            self.addReads(target);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean hasPrivateAccessAfterReadEdge(Class<?> type) {
        try {
            MethodHandles.privateLookupIn(type, LOOKUP);
            return true;
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    private static boolean arePubliclyAccessible(Class<?>[] types) {
        for (Class<?> type : types) {
            if (!isPubliclyAccessible(type)) {
                return false;
            }
        }
        return true;
    }
}
