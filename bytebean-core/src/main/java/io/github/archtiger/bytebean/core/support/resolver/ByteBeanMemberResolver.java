package io.github.archtiger.bytebean.core.support.resolver;

import io.github.archtiger.bytebean.core.support.Internal;
import io.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import io.github.archtiger.bytebean.core.support.utils.ReflectUtil;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;
import io.github.archtiger.bytebean.shaded.caffeine.cache.LoadingCache;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Function;

/**
 * ByteBean 成员解析器。
 * <p>
 * 将 {@link ReflectUtil} 收集的原始反射数据按 ByteBean 规则解析为带稳定索引的成员列表：
 * 字段附带读写权限（{@link FieldAccessMeta}），方法附带调用权限（{@link MethodAccessMeta}）。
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
 *                      (primitive/void/数组)      └─ static 字段
 *
 *  resolveMethods       validateCommon            shouldSkipMethod:
 *                      (primitive/void/数组)      ├─ static 方法
 *                                                 └─ Object / Record 类声明的方法
 *
 *  resolveConstructors  validateCommon            shouldSkipConstructor: 无
 *                      + validateConstructable
 *                      (abstract/enum)
 * </pre>
 *
 * @author ZIJIDELU
 */
@Internal
public final class ByteBeanMemberResolver {

    private ByteBeanMemberResolver() {
    }

    // ══════════════════════════════════════════════════════════════
    // 解析结果缓存（实现约定，见 ai-ByteBeanMemberResolver设计规范 §2 / §5）
    // 与 ReflectUtil 一致：弱键弱值，条目随目标 Class 生命周期回收，值被 GC 后下次访问按同源规则重建
    // ══════════════════════════════════════════════════════════════

    private static final LoadingCache<Class<?>, List<FieldAccessMeta>> FIELDS_CACHE =
            newCache(ByteBeanMemberResolver::doResolveFields);

    private static final LoadingCache<Class<?>, List<MethodAccessMeta>> METHODS_CACHE =
            newCache(ByteBeanMemberResolver::doResolveMethods);

    private static final LoadingCache<Class<?>, List<ConstructorAccessMeta>> CONSTRUCTORS_CACHE =
            newCache(ByteBeanMemberResolver::doResolveConstructors);

    // 不可构造的分类结果按 Class 弱键缓存：只缓存原因字符串，不缓存异常实例，
    // 因此重复调用不再重新分类；每次仍抛出新建的异常，类型、消息与抛出时机不变
    private static final Cache<Class<?>, String> UNCONSTRUCTABLE_REASONS =
            Caffeine.newBuilder()
                    .weakKeys()
                    .build();

    // 解析结果不常驻：弱键弱值让值被 GC 后下次访问重算，条目随 Class 卸载清理。
    // 值内的 Field / Method / Constructor 反向强引用目标 Class，只弱键不强弱值会让条目把 Class 长期钉住
    private static <T> LoadingCache<Class<?>, List<T>> newCache(Function<Class<?>, List<T>> loader) {
        return Caffeine.newBuilder()
                .weakKeys()
                .weakValues()
                .build(type -> List.copyOf(loader.apply(type)));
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
     *   <li>过滤：{@link #shouldSkipField(Field)} 仅排除 static；</li>
     *   <li>属性：final 字段 {@link FieldAccessMeta#writable()} 为 false，其余均为 true；</li>
     *   <li>所有权限（含父类 private）、transient、synthetic 字段全部收录；父子同名字段全部保留。</li>
     * </ul>
     * 排序按类层级稳定排序（子类在前）；同一声明类内按「可写性 → 字段类型段位 → 声明顺序」排列，
     * 使 final 字段连续排在尾部、同类型字段各自连续，供字节码写入器按索引区间分派。
     *
     * @param targetClass 目标类
     * @return 不可变字段访问元数据列表；无可用字段时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    public static List<FieldAccessMeta> resolveFields(Class<?> targetClass) {
        validateCommon(targetClass);
        return FIELDS_CACHE.get(targetClass);
    }

    private static List<FieldAccessMeta> doResolveFields(Class<?> targetClass) {
        final List<Field> rawFields = ReflectUtil.getFields(targetClass);
        checkMemberLimit(targetClass, rawFields.size());
        if (rawFields.isEmpty()) {
            return Collections.emptyList();
        }

        final List<FieldAccessMeta> result = new ArrayList<>();

        for (Field field : rawFields) {
            if (shouldSkipField(field)) {
                continue;
            }
            boolean writable = !Modifier.isFinal(field.getModifiers());
            result.add(new FieldAccessMeta(field, writable));
        }

        result.sort(Comparator
                .comparingInt((FieldAccessMeta access) ->
                        declaringClassDepth(targetClass, access.field().getDeclaringClass()))
                .thenComparingInt(access -> access.writable() ? 0 : 1)
                .thenComparingInt(access -> typeRank(access.field().getType()))
                .thenComparingInt(access -> fieldOrder(access.field().getDeclaringClass(), access.field())));

        return result;
    }

    // 字段类型段位：八种基本类型各占一段，引用类型归为一段；段位决定同类型字段在索引空间中连续
    private static int typeRank(Class<?> type) {
        if (type == byte.class) {
            return 0;
        } else if (type == short.class) {
            return 1;
        } else if (type == int.class) {
            return 2;
        } else if (type == long.class) {
            return 3;
        } else if (type == float.class) {
            return 4;
        } else if (type == double.class) {
            return 5;
        } else if (type == boolean.class) {
            return 6;
        } else if (type == char.class) {
            return 7;
        }
        return 8;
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

    private static final ClassValue<DeclarationOrder> DECLARATION_ORDER = new ClassValue<>() {
        @Override
        protected DeclarationOrder computeValue(Class<?> type) {
            return readDeclarationOrder(type);
        }
    };

    // 反射不保证成员返回顺序；class 文件的成员顺序才是源码声明顺序的稳定依据。
    // 读不到（隐藏类 / 自定义 ClassLoader）或超出体积上限时，回退到按名称 + 描述符排序的确定性顺序
    private static DeclarationOrder readDeclarationOrder(Class<?> type) {
        final byte[] bytecode = readClassBytes(type);
        if (bytecode == null) {
            return reflectiveDeclarationOrder(type);
        }
        final DeclarationOrder order = new DeclarationOrder();
        try {
            new ClassReader(bytecode).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int access, String name, String descriptor,
                                               String signature, Object value) {
                    order.fields.put(name + ":" + descriptor, order.fields.size());
                    return null;
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                 String signature, String[] exceptions) {
                    order.methods.put(name + descriptor, order.methods.size());
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (RuntimeException ignored) {
            // class 字节不可解析时同样回退确定性顺序，不把解析失败暴露给调用方
            return reflectiveDeclarationOrder(type);
        }
        return order;
    }

    // 读取 class 资源并施加体积上限：超限视为不可用，避免不受信 ClassLoader 借资源流放大内存
    private static byte[] readClassBytes(Class<?> type) {
        final String path = "/" + type.getName().replace('.', '/') + ".class";
        try (InputStream in = type.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            final byte[] bytes = in.readNBytes(ByteBeanConstant.MAX_CLASS_RESOURCE_BYTES + 1);
            return bytes.length > ByteBeanConstant.MAX_CLASS_RESOURCE_BYTES ? null : bytes;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    // 资源不可用时的确定性回退：同一声明类内按名称 + 描述符排序，跨 JVM / ClassLoader 结果一致
    private static DeclarationOrder reflectiveDeclarationOrder(Class<?> type) {
        final DeclarationOrder order = new DeclarationOrder();
        try {
            final List<String> fields = new ArrayList<>();
            for (Field field : type.getDeclaredFields()) {
                fields.add(field.getName() + ":" + Type.getDescriptor(field.getType()));
            }
            Collections.sort(fields);
            for (String key : fields) {
                order.fields.put(key, order.fields.size());
            }

            final List<String> methods = new ArrayList<>();
            for (Method method : type.getDeclaredMethods()) {
                methods.add(method.getName() + Type.getMethodDescriptor(method));
            }
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                methods.add("<init>" + Type.getConstructorDescriptor(constructor));
            }
            Collections.sort(methods);
            for (String key : methods) {
                order.methods.put(key, order.methods.size());
            }
        } catch (RuntimeException | LinkageError ignored) {
            // 反射视图也不可用时退回空顺序，由下游按稳定排序保留同级成员的相对次序
        }
        return order;
    }

    private static int fieldOrder(Class<?> declaringClass, Field field) {
        return DECLARATION_ORDER.get(declaringClass).fields.getOrDefault(
                field.getName() + ":" + Type.getDescriptor(field.getType()), Integer.MAX_VALUE);
    }

    private static int methodOrder(Class<?> declaringClass, Method method) {
        return DECLARATION_ORDER.get(declaringClass).methods.getOrDefault(
                method.getName() + Type.getMethodDescriptor(method), Integer.MAX_VALUE);
    }

    private static int constructorOrder(Class<?> declaringClass, Constructor<?> ctor) {
        return DECLARATION_ORDER.get(declaringClass).methods.getOrDefault(
                "<init>" + Type.getConstructorDescriptor(ctor), Integer.MAX_VALUE);
    }

    private static final class DeclarationOrder {
        private final Map<String, Integer> fields = new HashMap<>();
        private final Map<String, Integer> methods = new HashMap<>();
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
     *   <li>过滤：{@link #shouldSkipMethod(Method)} 仅排除 static 方法与 Object / Record 声明的方法；</li>
     *   <li>所有权限（含 private）、final、abstract、native、synthetic、桥接方法均收录，标记为可调用；</li>
     *   <li>父子同签名方法全部保留，不做按签名去重。</li>
     * </ul>
     * 排序按类层级稳定排序（子类在前），同一声明类内保留反射视图的声明顺序。返回列表顺序是下游 MethodGroup 分桶和索引分配的基础。
     *
     * @param targetClass 目标类
     * @return 不可变方法访问元数据列表；无可用方法时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    public static List<MethodAccessMeta> resolveMethods(Class<?> targetClass) {
        validateCommon(targetClass);
        return METHODS_CACHE.get(targetClass);
    }

    private static List<MethodAccessMeta> doResolveMethods(Class<?> targetClass) {
        final List<Method> rawMethods = ReflectUtil.getMethods(targetClass);
        checkMemberLimit(targetClass, rawMethods.size());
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
                .comparingInt((MethodAccessMeta access) ->
                        declaringClassDepth(targetClass, access.method().getDeclaringClass()))
                .thenComparingInt(access -> methodOrder(access.method().getDeclaringClass(), access.method())));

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
     *   <li>过滤：{@link #shouldSkipConstructor(Constructor)} 当前不排除任何构造器；</li>
     *   <li>所有权限（public/protected/包私有/private）、synthetic、非静态成员内部类与外部实例首参构造器、varargs 构造器全部收录；</li>
     *   <li>private/protected 构造器能否成功创建取决于运行时模块开放与反射授权，失败由调用方处理。</li>
     * </ul>
     * 排序保留反射视图的声明顺序；无参构造器声明在首位时索引为 0，供无参入口使用。
     *
     * @param targetClass 目标类
     * @return 不可变构造器访问元数据列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void、数组、abstract 或 enum 类型时抛出
     */
    public static List<ConstructorAccessMeta> resolveConstructors(Class<?> targetClass) {
        validateCommon(targetClass);
        return CONSTRUCTORS_CACHE.get(targetClass);
    }

    private static List<ConstructorAccessMeta> doResolveConstructors(Class<?> targetClass) {
        validateConstructable(targetClass);

        final List<Constructor<?>> rawConstructors = ReflectUtil.getDeclaredConstructors(targetClass);
        checkMemberLimit(targetClass, rawConstructors.size());
        final List<ConstructorAccessMeta> result = new ArrayList<>();

        for (Constructor<?> ctor : rawConstructors) {
            if (shouldSkipConstructor(ctor)) {
                continue;
            }
            result.add(new ConstructorAccessMeta(ctor, true));
        }

        result.sort(Comparator.comparingInt((ConstructorAccessMeta access) ->
                constructorOrder(targetClass, access.constructor())));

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
        validateHierarchyDepth(targetClass);
    }

    // 继承链深度先于反射视图收集校验，避免不受信 Class 以极深继承链放大解析开销
    private static void validateHierarchyDepth(Class<?> targetClass) {
        int depth = 0;
        for (Class<?> current = targetClass; current != null; current = current.getSuperclass()) {
            if (++depth > ByteBeanConstant.MAX_HIERARCHY_DEPTH) {
                throw new IllegalArgumentException(MessagePrefixes.RESOLVER_LIMIT_PREFIX
                        + targetClass.getName() + " (hierarchy depth exceeds "
                        + ByteBeanConstant.MAX_HIERARCHY_DEPTH + ")");
            }
        }
    }

    // 成员数在建立元数据、读取 class 声明顺序之前校验，超限直接拒绝而不是继续放大解析成本
    private static void checkMemberLimit(Class<?> targetClass, int memberCount) {
        if (memberCount > ByteBeanConstant.MAX_RESOLVED_MEMBERS) {
            throw new IllegalArgumentException(MessagePrefixes.RESOLVER_LIMIT_PREFIX
                    + targetClass.getName() + " (member count " + memberCount + " exceeds "
                    + ByteBeanConstant.MAX_RESOLVED_MEMBERS + ")");
        }
    }

    /**
     * 构造器专属校验：接口、abstract 类与 enum 类不可实例化。
     * <p>
     * 接口没有可调用构造器，abstract 类构造器必然抛 {@link InstantiationException}，
     * enum 类构造器由 JVM 禁止通过反射或 MethodHandle 调用，因此直接抛异常；
     * 消息按目标类的实际形态给出准确类型说明。
     * 三个 resolver 独立入口，构造器 resolver 抛异常不影响字段/方法解析。
     *
     * @param targetClass 目标类（已通过 {@link #validateCommon(Class)}）
     * @throws IllegalArgumentException targetClass 为接口、abstract 类或 enum 类时抛出
     */
    private static void validateConstructable(Class<?> targetClass) {
        final String cachedReason = UNCONSTRUCTABLE_REASONS.getIfPresent(targetClass);
        if (cachedReason != null) {
            throw unconstructable(targetClass, cachedReason);
        }
        final String reason = unconstructableReason(targetClass);
        if (reason != null) {
            UNCONSTRUCTABLE_REASONS.put(targetClass, reason);
            throw unconstructable(targetClass, reason);
        }
    }

    // 异常实例每次新建：复用旧实例会保留首次调用栈，调用方读到的栈与当次调用不符
    private static IllegalArgumentException unconstructable(Class<?> targetClass, String reason) {
        return new IllegalArgumentException(
                "ByteBean constructor resolver does not support target class: "
                        + targetClass.getName() + " (" + reason + ")");
    }

    // 按 enum → 接口 → abstract 类的顺序分类：枚举与接口都可能带 abstract 修饰符，不能据此判为抽象类
    private static String unconstructableReason(Class<?> targetClass) {
        if (Enum.class.isAssignableFrom(targetClass)) {
            return "enum instantiation is forbidden by JVM";
        }
        if (targetClass.isInterface()) {
            return "interface has no usable constructor";
        }
        if (Modifier.isAbstract(targetClass.getModifiers())) {
            return "abstract class has no usable constructor";
        }
        return null;
    }

    // ══════════════════════════════════════════════════════════════
    // 过滤规则（成员级别，返回 boolean）
    // ══════════════════════════════════════════════════════════════

    /**
     * 字段成员过滤：static 字段不属于实例成员，直接跳过。
     * synthetic 字段按普通实例字段收录，父子同名字段不做按名去重。
     *
     * @param field 当前遍历到的字段
     * @return {@code true} 表示跳过当前字段，{@code false} 表示应收录
     */
    private static boolean shouldSkipField(Field field) {
        return Modifier.isStatic(field.getModifiers());
    }

    /**
     * 方法成员过滤：跳过 static 方法与 Object / Record 声明的方法。
     * synthetic 与桥接方法按普通实例方法收录；子类自行覆写的通用根类型方法 declaringClass 是子类，仍按普通方法收录。
     *
     * @param method 当前遍历到的方法
     * @return {@code true} 表示跳过当前方法，{@code false} 表示应收录
     */
    private static boolean shouldSkipMethod(Method method) {
        if (Modifier.isStatic(method.getModifiers())) {
            return true;
        }
        final Class<?> declaringClass = method.getDeclaringClass();
        return declaringClass == Object.class || declaringClass == Record.class;
    }

    /**
     * 构造器成员过滤：当前不排除任何构造器。
     * synthetic、非静态成员内部类与外部实例首参构造器均按普通构造器收录。
     *
     * @param ctor 当前遍历到的构造器
     * @return 始终为 {@code false}
     */
    private static boolean shouldSkipConstructor(Constructor<?> ctor) {
        return false;
    }
}
