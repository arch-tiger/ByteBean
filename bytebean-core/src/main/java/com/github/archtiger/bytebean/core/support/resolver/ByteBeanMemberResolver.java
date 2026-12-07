package com.github.archtiger.bytebean.core.support.resolver;

import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import com.github.archtiger.bytebean.core.support.utils.ReflectUtil;
import org.objectweb.asm.Type;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * ByteBean 成员解析器。
 * <p>
 * 将 {@link ReflectUtil} 收集的原始反射数据按 ByteBean 规则解析为带稳定索引的成员列表：
 * 字段附带读写权限（{@link FieldAccessMeta}），方法附带调用权限（{@link MethodAccessMeta}），构造器按固定规则排序。
 * 同一目标类的索引空间跨调用一致。
 *
 * <h3>规则分层</h3>
 * <ul>
 *   <li><b>校验层</b>（{@code validateXxx}）：类本身不合格 → 入口前置，直接抛异常；</li>
 *   <li><b>过滤层</b>（{@code shouldSkipXxx}）：单个成员不合格 → 遍历中跳过当前成员，继续处理下一个。</li>
 * </ul>
 *
 * <h3>规则总览</h3>
 * <pre>
 *  resolver             校验层                    过滤层（成员级）
 *  ──────────────       ─────────────────────    ───────────────────────────────
 *  resolveFields        validateCommon            shouldSkipField:
 *                      (primitive/void/数组)      ├─ static 字段
 *                                                 ├─ synthetic 字段（编译器合成，非业务属性）
 *                                                 └─ 同名字段（父类被遮蔽）
 *
 *  resolveMethods       validateCommon            shouldSkipMethod:
 *                      (primitive/void/数组)      ├─ static 方法
 *                                                 ├─ Object 类声明的方法
 *                                                 ├─ synthetic 方法（编译器合成）
 *                                                 └─ 桥接方法（泛型擦除生成）
 *
 *  resolveConstructors  validateCommon            shouldSkipConstructor:
 *                      + validateConstructable     ├─ synthetic 构造器（编译器合成）
 *                      (abstract/enum)             └─ 非静态成员内部类的外部实例首参构造器
 * </pre>
 *
 * @author ZIJIDELU
 */
public final class ByteBeanMemberResolver {

    private ByteBeanMemberResolver() {
    }

    // ══════════════════════════════════════════════════════════════
    // 字段解析
    // ══════════════════════════════════════════════════════════════

    /**
     * 解析字段访问元数据，按索引顺序排列。
     * <p>
     * 数据来源：{@link ReflectUtil#getFields(Class)} 的缓存结果（含目标类及全部父类的字段）。
     * <p>
     * 规则：
     * <ul>
     *   <li>校验：{@link #validateCommon(Class)} 拦截 primitive/void/数组；</li>
     *   <li>过滤：{@link #shouldSkipField(Field, Set)} 排除 static、synthetic + 同名字段（当前类优先、替换父类）；</li>
     *   <li>属性：final 字段 {@link FieldAccessMeta#writable()} 为 false，其余均为 true；</li>
     *   <li>所有权限（含父类 private）、transient 字段全部收录；synthetic 字段是编译器实现细节，排除在索引之外。</li>
     * </ul>
     * 排序三级原则：类层级优先（子类在前）→ 类型描述符升序 → 字段名升序。
     * 同一声明类的字段因此连续排列。
     *
     * @param targetClass 目标类
     * @return 字段访问元数据列表；无可用字段时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    public static List<FieldAccessMeta> resolveFields(Class<?> targetClass) {
        validateCommon(targetClass);

        final List<Field> rawFields = ReflectUtil.getFields(targetClass);
        if (rawFields.isEmpty()) {
            return Collections.emptyList();
        }

        final Set<String> seenNames = new HashSet<>();
        final List<FieldAccessMeta> result = new ArrayList<>();

        for (Field field : rawFields) {
            if (shouldSkipField(field, seenNames)) {
                continue;
            }
            boolean writable = !Modifier.isFinal(field.getModifiers());
            result.add(new FieldAccessMeta(field, writable));
        }

        // 描述符统一用模块自带 ASM Type 生成（方法/构造器排序同理），避免主代码依赖 ByteBuddy
        result.sort(Comparator
                .comparingInt((FieldAccessMeta access) ->
                        declaringClassDepth(targetClass, access.field().getDeclaringClass()))
                .thenComparing(access -> Type.getDescriptor(access.field().getType()))
                .thenComparing(access -> access.field().getName())
        );

        return result;
    }

    // 计算声明类在目标类继承链中的层级深度，目标类自身为 0
    private static int declaringClassDepth(Class<?> targetClass, Class<?> declaringClass) {
        int depth = 0;
        Class<?> current = targetClass;
        while (current != null && current != declaringClass) {
            current = current.getSuperclass();
            depth++;
        }
        return current == null ? Integer.MAX_VALUE : depth;
    }

    // ══════════════════════════════════════════════════════════════
    // 方法解析
    // ══════════════════════════════════════════════════════════════

    /**
     * 解析方法访问元数据，按索引顺序排列。
     * <p>
     * 数据来源：{@link ReflectUtil#getMethods(Class)} 的原始视图（含当前类、父类链的全部实例方法以及接口默认方法）。
     * <p>
     * 规则：
     * <ul>
     *   <li>校验：{@link #validateCommon(Class)} 拦截 primitive/void/数组；</li>
     *   <li>过滤：{@link #shouldSkipMethod(Method)} 排除 static 方法、Object 类声明的方法、synthetic 方法和桥接方法；</li>
     *   <li>所有权限（含 private）、final、abstract、native 方法均收录，标记为可调用；</li>
     *   <li>synthetic 方法和桥接方法由编译器生成（泛型擦除、lambda 等场景），不属于业务代码，排除在索引之外；</li>
     *   <li>同签名方法去重由 ReflectUtil 原始视图自动完成。</li>
     * </ul>
     * 排序：按方法名 → 方法描述符。返回列表顺序是下游 MethodGroup 分桶和索引分配的基础，不可调整。
     *
     * @param targetClass 目标类
     * @return 方法访问元数据列表；无可用方法时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    public static List<MethodAccessMeta> resolveMethods(Class<?> targetClass) {
        validateCommon(targetClass);

        final List<Method> rawMethods = ReflectUtil.getMethods(targetClass);
        if (rawMethods.isEmpty()) {
            return Collections.emptyList();
        }

        final List<MethodAccessMeta> result = new ArrayList<>();
        for (Method method : rawMethods) {
            if (shouldSkipMethod(method)) {
                continue;
            }
            result.add(new MethodAccessMeta(method, true));
        }

        result.sort(Comparator
                .comparing((MethodAccessMeta access) -> access.method().getName())
                .thenComparing(access -> Type.getMethodDescriptor(access.method()))
        );

        return result;
    }

    // ══════════════════════════════════════════════════════════════
    // 构造器解析
    // ══════════════════════════════════════════════════════════════

    /**
     * 解析构造器访问元数据，按索引顺序排列。
     * <p>
     * 数据来源：{@link ReflectUtil#getDeclaredConstructors(Class)}（仅当前类自身声明的构造器；构造器不继承）。
     * <p>
     * 规则：
     * <ul>
     *   <li>校验 1：{@link #validateCommon(Class)} 拦截 primitive/void/数组；</li>
     *   <li>校验 2：{@link #validateConstructable(Class)} 拦截 abstract 类和 enum 类；</li>
     *   <li>过滤：{@link #shouldSkipConstructor(Constructor)} 排除 synthetic 构造器与非静态成员内部类的外部实例首参构造器；</li>
     *   <li>所有权限（public/protected/包私有/private）和 varargs 构造器全部收录；</li>
     *   <li>private/protected 构造器能否成功创建取决于运行时模块开放与反射授权，失败由调用方处理。</li>
     * </ul>
     * 排序：先按参数数量，再按构造器描述符；无参构造器排在最前，索引为 0。
     *
     * @param targetClass 目标类
     * @return 构造器访问元数据列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void、数组、abstract 或 enum 类型时抛出
     */
    public static List<ConstructorAccessMeta> resolveConstructors(Class<?> targetClass) {
        validateCommon(targetClass);
        validateConstructable(targetClass);

        final List<Constructor<?>> rawConstructors = ReflectUtil.getDeclaredConstructors(targetClass);
        final List<ConstructorAccessMeta> result = new ArrayList<>();

        for (Constructor<?> ctor : rawConstructors) {
            if (shouldSkipConstructor(ctor)) {
                continue;
            }
            result.add(new ConstructorAccessMeta(ctor, true));
        }

        result.sort(Comparator
                .comparing((ConstructorAccessMeta access) -> access.constructor().getParameterTypes().length)
                .thenComparing(access -> Type.getConstructorDescriptor(access.constructor()))
        );

        return result;
    }

    // ══════════════════════════════════════════════════════════════
    // 校验规则（类级别，抛异常）
    // ══════════════════════════════════════════════════════════════

    /**
     * 公共边界校验：拦截不存在任何实例成员的类型。
     * <p>
     * primitive、void、数组类型没有实例字段、实例方法和构造器，
     * 三个 resolver 入口统一快速失败，避免下游把「类型不支持」误判为「类恰好没有成员」。
     *
     * @param targetClass 目标类
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    private static void validateCommon(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");

        if (targetClass.isPrimitive() || targetClass.isArray()) {
            throw new IllegalArgumentException(
                    "ByteBean does not support target class: " + targetClass.getName()
                            + " (primitive, void or array type has no instance members)");
        }
    }

    /**
     * 构造器专属校验：abstract 类与 enum 类不可实例化。
     * <p>
     * abstract 类构造器必然抛 {@link InstantiationException}，
     * enum 类构造器由 JVM 禁止通过反射或 MethodHandle 调用，
     * 因此直接抛异常。三个 resolver 独立入口，构造器 resolver 抛异常不影响字段/方法解析。
     *
     * @param targetClass 目标类（已通过 {@link #validateCommon(Class)}）
     * @throws IllegalArgumentException targetClass 为 abstract 类或 enum 类时抛出
     */
    private static void validateConstructable(Class<?> targetClass) {
        final int modifiers = targetClass.getModifiers();
        if (Modifier.isAbstract(modifiers) || Enum.class.isAssignableFrom(targetClass)) {
            throw new IllegalArgumentException(
                    "ByteBean constructor resolver does not support target class: "
                            + targetClass.getName()
                            + " (abstract class has no usable constructor; enum instantiation is forbidden by JVM)");
        }
    }

    // ══════════════════════════════════════════════════════════════
    // 过滤规则（成员级别，返回 boolean）
    // ══════════════════════════════════════════════════════════════

    /**
     * 字段成员过滤：判断单个字段是否应跳过。
     * <p>
     * 三条规则（按判断顺序）：
     * <ul>
     *   <li>static 字段不属于实例成员，直接跳过；</li>
     *   <li>synthetic 字段是编译器合成的实现细节（如非静态内部类的 {@code this$0}），不属于业务属性，直接跳过；</li>
     *   <li>同名字段（父类被遮蔽的）跳过：原始视图按继承链排列（子类在前），{@code seenNames} 记录已收录的字段名，
     *       首次出现的就是子类声明；后续同名字段（父类的）被跳过。</li>
     * </ul>
     * synthetic 判断必须在 {@code seenNames.add} 之前执行，否则被排除的合成字段会先占用名字。
     *
     * @param field     当前遍历到的字段
     * @param seenNames 已收录的字段名集合
     * @return {@code true} 表示跳过当前字段，{@code false} 表示应收录
     */
    private static boolean shouldSkipField(Field field, Set<String> seenNames) {
        if (Modifier.isStatic(field.getModifiers())) {
            return true;
        }
        // synthetic 字段由编译器生成，放在 seenNames.add 之前避免占用名字空间
        if (field.isSynthetic()) {
            return true;
        }
        // seenNames.add 返回 true 表示首次出现 → 收录；false 表示已见过 → 跳过
        return !seenNames.add(field.getName());
    }

    /**
     * 方法成员过滤：判断单个方法是否应跳过。
     * <p>
     * 四条规则（按判断顺序）：
     * <ul>
     *   <li>static 方法不属于实例成员，直接跳过；</li>
     *   <li>synthetic 方法是编译器合成的实现细节，源码中无对应声明，跳过；</li>
     *   <li>桥接方法是泛型擦除生成的适配层，签名和返回类型被擦除，调用行为不符合用户预期，跳过；</li>
     *   <li>Object 类声明的方法因 JVM 字节码/MethodHandle 校验限制无法有效处理，跳过；
     *       子类自行覆写的 toString()/hashCode() 等 declaringClass 是子类，仍按普通实例方法收录。</li>
     * </ul>
     *
     * @param method 当前遍历到的方法
     * @return {@code true} 表示跳过当前方法，{@code false} 表示应收录
     */
    private static boolean shouldSkipMethod(Method method) {
        if (Modifier.isStatic(method.getModifiers())) {
            return true;
        }
        // synthetic 方法由编译器生成（如 lambda 的 invoke 方法、switch 表达式合成的辅助方法等）
        if (method.isSynthetic()) {
            return true;
        }
        // 桥接方法一定带 synthetic 标志，这里显式单独判断，语义更清晰
        if (method.isBridge()) {
            return true;
        }
        return method.getDeclaringClass() == Object.class;
    }

    /**
     * 构造器成员过滤：判断单个构造器是否应跳过。
     * <p>
     * 两条规则：synthetic 构造器是编译器合成的实现细节，源码中无对应声明；
     * 非静态成员内部类构造器首参为外部实例时同样是编译器生成，但 javac 不设置
     * {@code ACC_SYNTHETIC}，因此需按声明类与外部类显式识别，避免误伤普通构造器。
     *
     * @param ctor 当前遍历到的构造器
     * @return {@code true} 表示跳过当前构造器，{@code false} 表示应收录
     */
    private static boolean shouldSkipConstructor(Constructor<?> ctor) {
        if (ctor.isSynthetic()) {
            return true;
        }

        // javac 不为非静态成员内部类的外部实例首参构造器设置 synthetic，需显式识别
        final Class<?> declaringClass = ctor.getDeclaringClass();
        final Class<?> enclosingClass = declaringClass.getEnclosingClass();
        return declaringClass.isMemberClass()
                && !Modifier.isStatic(declaringClass.getModifiers())
                && enclosingClass != null
                && ctor.getParameterCount() > 0
                && ctor.getParameterTypes()[0] == enclosingClass;
    }
}
