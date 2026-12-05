package com.github.archtiger.bytebean.core.support.resolver;

import com.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import com.github.archtiger.bytebean.core.support.utils.ReflectUtil;
import net.bytebuddy.jar.asm.Type;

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
 *  resolver         校验层                    过滤层（成员级）
 *  ─────────────    ─────────────────────    ───────────────────────────────
 *  resolveFields    validateCommon            shouldSkipField:
 *                  (primitive/void/数组)        ├─ static 字段
 *                                               ├─ synthetic 字段（编译器合成，非业务属性）
 *                                               └─ 同名字段（父类被遮蔽）
 *
 *  resolveMethods   validateCommon            shouldSkipMethod:
 *                  (primitive/void/数组)        ├─ static 方法
 *                                               └─ Object 类声明的方法
 *
 *  resolveConstructors  validateCommon        （无成员级过滤）
 *                    + validateConstructable
 *                    (abstract/enum)
 * </pre>
 *
 * @author ZIJIDELU
 */
public final class ByteBeanMemberResolver {

    /**
     * 私有构造：工具类不允许实例化
     */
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
     *   <li>过滤：{@link #shouldSkipField(Field, Set)} 排除 static 字段、synthetic 字段 + 同名字段（当前类优先、替换父类）；</li>
     *   <li>属性：final 字段 {@link FieldAccessMeta#writable()} 为 false，其余均为 true；</li>
     *   <li>所有权限（含父类 private）、transient 字段全部收录；synthetic 字段是编译器实现细节（如内部类的 this$0），不属于 Bean 的业务属性，排除在索引之外。</li>
     * </ul>
     * 排序三级原则（索引分配与下游路由均依赖此顺序）：
     * <ol>
     *   <li>类层级优先：目标类自身字段永远排在其父类字段之前，父类按继承链由上到下依次排列；</li>
     *   <li>类型优先：同一声明类内按字段类型描述符升序；</li>
     *   <li>字段名优先：类型相同时按字段名升序。</li>
     * </ol>
     * 该顺序同时保证「同名字段保留子类声明」与索引跨调用稳定。
     *
     * @param targetClass 目标类
     * @return 字段访问元数据列表；无可用字段时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    public static List<FieldAccessMeta> resolveFields(Class<?> targetClass) {
        validateCommon(targetClass);

        // 拿到 ReflectUtil 缓存的原始字段视图（已按继承链排列：子类在前、父类在后）
        final List<Field> rawFields = ReflectUtil.getFields(targetClass);
        if (rawFields.isEmpty()) {
            return Collections.emptyList();
        }

        // seenNames 记录已收录的字段名，利用原始视图"子类在前"的顺序实现「同名字段当前类优先」：
        // 首次 add 成功 → 收录子类声明；后续同名字段 add 返回 false → 跳过（父类被遮蔽的字段）
        final Set<String> seenNames = new HashSet<>();
        final List<FieldAccessMeta> result = new ArrayList<>();

        for (Field field : rawFields) {
            if (shouldSkipField(field, seenNames)) {
                continue;
            }
            // final 字段可读不可写，其余修饰符（含 transient、所有访问权限）不影响 writable；
            // synthetic 字段已在 shouldSkipField 中排除，不会走到这里
            boolean writable = !Modifier.isFinal(field.getModifiers());
            result.add(new FieldAccessMeta(field, writable));
        }

        // 三级排序：类层级（子类在前）→ 类型描述符 → 字段名。
        // 同一声明类的字段因此连续排列，FieldAccessors 可按 declaringClass 连续路由。
        result.sort(Comparator
                .comparingInt((FieldAccessMeta access) ->
                        declaringClassDepth(targetClass, access.field().getDeclaringClass()))
                .thenComparing(access -> Type.getDescriptor(access.field().getType()))
                .thenComparing(access -> access.field().getName())
        );

        return result;
    }

    /**
     * 计算字段声明类在目标类继承链中的层级深度，用于排序第一原则。
     *
     * <p>目标类自身深度为 0，直接父类为 1，依次递增；深度越小排在越前面，
     * 从而保证「子类的字段永远在父类字段前面」。不在继承链上的声明类排到末尾，
     * 避免比较器因取不到层级而抛异常。
     *
     * @param targetClass    目标类（继承链起点）
     * @param declaringClass 字段的实际声明类
     * @return 声明类相对目标类的层级深度；不在继承链上时为 {@link Integer#MAX_VALUE}
     */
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
     *   <li>过滤：{@link #shouldSkipMethod(Method)} 排除 static 方法 + Object 类声明的方法；</li>
     *   <li>所有权限（含 private）、final、abstract、native、synthetic、桥接方法均收录，标记为可调用；</li>
     *   <li>同签名方法去重由 ReflectUtil 原始视图自动完成（子类优先、替换父类）。</li>
     * </ul>
     * 排序：按方法名 → 方法描述符。
     * <p>
     * <b>排序契约</b>：返回列表的顺序是下游 {@code MethodGroup} 分桶和索引分配的基础，
     * 因此这里的排序规则不能随意调整。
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
            // 所有剩余的实例方法均标记为可调用；权限校验与运行时授权由 Invoker 层负责
            result.add(new MethodAccessMeta(method, true));
        }

        // 排序结果会被 MethodGroup 直接继承，用于确定全局索引顺序，相对顺序不可破坏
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
     * 数据来源：{@link ReflectUtil#getDeclaredConstructors(Class)}（仅当前类自身声明的构造器；构造器不继承，故不涉及父类）。
     * <p>
     * 规则：
     * <ul>
     *   <li>校验 1：{@link #validateCommon(Class)} 拦截 primitive/void/数组；</li>
     *   <li>校验 2：{@link #validateConstructable(Class)} 拦截 abstract 类和 enum 类（JVM 硬约束，必然无法实例化）；</li>
     *   <li>过滤层：无成员级过滤——public/protected/包私有/private/varargs/synthetic 构造器全部收录；</li>
     *   <li>private/protected 构造器能否成功创建取决于运行时模块开放与反射授权，失败由调用方处理。</li>
     * </ul>
     * 排序：先按参数数量，再按构造器描述符；无参构造器排在最前，索引为 0。
     *
     * @param targetClass 目标类
     * @return 构造器访问元数据列表；正常情况下不会返回空列表（类有声明构造器就全收录）
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void、数组、abstract 或 enum 类型时抛出
     */
    public static List<ConstructorAccessMeta> resolveConstructors(Class<?> targetClass) {
        validateCommon(targetClass);
        validateConstructable(targetClass);

        final List<Constructor<?>> rawConstructors = ReflectUtil.getDeclaredConstructors(targetClass);
        final List<ConstructorAccessMeta> result = new ArrayList<>();

        // README 规则：当前类所有声明构造器均可索引、可创建，不按权限过滤。
        // 所有构造器统一标记为 canCreate=true；运行时能否真正创建由 Invoker 层按权限处理。
        for (Constructor<?> ctor : rawConstructors) {
            result.add(new ConstructorAccessMeta(ctor, true));
        }

        // 按照参数数量和构造器描述符排序,无参构造一定在最前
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
     * 用户不可能对它们有合法的 ByteBean 使用意图，因此三个 resolver 入口统一快速失败，
     * 避免下游把「类型不支持」误判为「类恰好没有成员」。
     *
     * @param targetClass 目标类
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    private static void validateCommon(Class<?> targetClass) {
        Objects.requireNonNull(targetClass, "targetClass must not be null");

        // void.class.isPrimitive() 返回 true，因此 isPrimitive() 已覆盖 void；
        // 数组类型没有实例字段、实例方法和构造器，同样不具备合法的使用场景。
        if (targetClass.isPrimitive() || targetClass.isArray()) {
            throw new IllegalArgumentException(
                    "ByteBean does not support target class: " + targetClass.getName()
                            + " (primitive, void or array type has no instance members)");
        }
    }

    /**
     * 构造器领域专属校验：abstract 类与 enum 类不可实例化。
     * <p>
     * abstract 类的构造器必然抛 {@link InstantiationException}，
     * enum 类的构造器由 JVM 禁止通过反射或 MethodHandle 调用，
     * 两者都不可能出现合法的构造器索引访问场景，因此直接抛异常。
     * <p>
     * 三个 helper（字段、方法、构造器）是完全独立的入口，构造器 resolver 抛异常
     * 不会影响 FieldInvokerFactory 和 MethodInvokerFactory 对同一目标类的构建——
     * abstract 类通常仍有可访问的实例字段和实例方法。
     *
     * @param targetClass 目标类（已通过 {@link #validateCommon(Class)}）
     * @throws IllegalArgumentException targetClass 为 abstract 类或 enum 类时抛出
     */
    private static void validateConstructable(Class<?> targetClass) {
        final int modifiers = targetClass.getModifiers();
        // Enum.class.isAssignableFrom 同时覆盖 enum 类型及带常量类体的匿名子类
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
     *   <li>synthetic 字段是编译器合成的实现细节（如非静态内部类的 {@code this$0}、捕获局部变量的
     *       {@code val$xxx}），不属于 Bean 的业务属性，直接跳过；若序列化 / 拷贝把外部实例引用当成属性处理，
     *       会产生语义错误甚至引用泄漏，因此必须在索引构建阶段拦截；</li>
     *   <li>同名字段（父类被遮蔽的）跳过：原始视图按继承链排列（子类在前），{@code seenNames} 记录
     *       已收录的字段名，首次出现的就是子类声明；后续同名字段（父类的）被跳过。</li>
     * </ul>
     * synthetic 判断必须在 {@code seenNames.add} 之前执行，否则被排除的合成字段会先占用名字，
     * 导致后续可能存在的同名业务字段被误判为重复而跳过。
     *
     * @param field     当前遍历到的字段
     * @param seenNames 已收录的字段名集合（外部初始化，方法内部执行 add）
     * @return {@code true} 表示跳过当前字段，{@code false} 表示应收录
     */
    private static boolean shouldSkipField(Field field, Set<String> seenNames) {
        // static 字段属于类而非实例，不参与实例字段索引
        if (Modifier.isStatic(field.getModifiers())) {
            return true;
        }
        // synthetic 字段由编译器生成，并非用户声明的业务属性，不进入索引；
        // 放在 seenNames.add 之前，避免合成字段名占用名字空间影响同名的普通字段
        if (field.isSynthetic()) {
            return true;
        }
        // seenNames.add 返回 true 表示首次出现 → 收录；返回 false 表示已见过 → 跳过（父类同名字段）
        return !seenNames.add(field.getName());
    }

    /**
     * 方法成员过滤：判断单个方法是否应跳过。
     * <p>
     * 两条规则：
     * <ul>
     *   <li>static 方法不属于实例成员，直接跳过；</li>
     *   <li>Object 类声明的方法因 JVM 字节码 / MethodHandle 校验限制无法有效处理，跳过；
     *       子类自行覆写的 toString()/hashCode() 等 declaringClass 是子类，仍按普通实例方法收录。</li>
     * </ul>
     * 同签名方法去重由 ReflectUtil 原始视图自动完成，此处不单独处理。
     *
     * @param method 当前遍历到的方法
     * @return {@code true} 表示跳过当前方法，{@code false} 表示应收录
     */
    private static boolean shouldSkipMethod(Method method) {
        // static 方法属于类而非实例，不参与实例方法索引
        if (Modifier.isStatic(method.getModifiers())) {
            return true;
        }
        // Object 类声明的方法因 JVM 限制无法有效处理
        return method.getDeclaringClass() == Object.class;
    }
}
