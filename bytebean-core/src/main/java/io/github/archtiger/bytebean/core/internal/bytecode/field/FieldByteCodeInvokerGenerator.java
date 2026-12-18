package io.github.archtiger.bytebean.core.internal.bytecode.field;

import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import io.github.archtiger.bytebean.core.invoker.field.RawFieldInvoker;
import io.github.archtiger.bytebean.core.internal.support.constant.ByteBeanConstant;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.resolver.ByteBeanMemberResolver;
import io.github.archtiger.bytebean.core.internal.support.utils.AccessCapability;
import io.github.archtiger.bytebean.core.internal.support.utils.ClassNameUtil;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

/**
 * 字段访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link FieldInvoker} 实现类：通过索引和 tableswitch 直接读写字段，避免反射开销。
 * 两种模式：具备私有访问权时定义为目标类的 nestmate 隐藏类，可访问全部实例字段；
 * 只有 public 访问权时用 core 自身的 lookup 定义为非 NESTMATE 隐藏类，只发射 public 字段。
 * 同一目标类按模式各复用同一生成结果，缓存随目标类卸载而回收。
 * <p>
 * 字节码管线分层与 method / constructor 路径一致：类骨架与方法签名由 {@link ByteCodeSkeleton} 展开，
 * 方法体指令由各 {@link MethodBodyWriter} 实现通过 {@code ByteCodeEmitter} 发出，
 * 本类与同包写入器都不出现 ASM 类型（ASM 只存在于 {@code core.internal.bytecode} 包内）。
 *
 * @author ZIJIDELU
 */
@Internal
public final class FieldByteCodeInvokerGenerator {
    /** 为目标类创建 private lookup，生成 nestmate 隐藏类 */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /** 降级日志（DEBUG 级别） */
    private static final System.Logger LOG = System.getLogger(FieldByteCodeInvokerGenerator.class.getName());

    /** 按目标类缓存生成结果；同一 Class 复用同一结果，条目随目标 Class 卸载回收 */
    private static final ClassValue<Optional<Class<? extends RawFieldInvoker>>> CACHE = new ClassValue<>() {
        @Override
        protected Optional<Class<? extends RawFieldInvoker>> computeValue(Class<?> type) {
            return doGenerate(type);
        }
    };

    /** public 模式生成结果缓存，与 NESTMATE 模式分开缓存，避免同一 Class 的两种模式互相顶替 */
    private static final ClassValue<Optional<Class<? extends RawFieldInvoker>>> PUBLIC_CACHE = new ClassValue<>() {
        @Override
        protected Optional<Class<? extends RawFieldInvoker>> computeValue(Class<?> type) {
            return doGeneratePublic(type);
        }
    };

    /** 八种基本类型，用于展开特化方法签名 */
    private static final Class<?>[] PRIMITIVE_TYPES = {
            byte.class, short.class, int.class, long.class,
            float.class, double.class, boolean.class, char.class
    };

    private FieldByteCodeInvokerGenerator() {
    }

    /**
     * 返回目标类唯一的字段访问器生成结果，结果按目标类缓存。
     *
     * @param targetClass 目标类
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    public static Optional<Class<? extends RawFieldInvoker>> generateClass(Class<?> targetClass) {
        return CACHE.get(targetClass);
    }

    /**
     * 返回目标类 public 模式的字段访问器生成结果，结果按目标类缓存。
     * <p>
     * 生成类以 core 自身的 lookup 定义为非 NESTMATE 隐藏类，落在生成器所在包，
     * 只引用目标类的 public 成员，故必须已按 {@code isUsable} 裁剪。
     *
     * @param targetClass 目标类
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    public static Optional<Class<? extends RawFieldInvoker>> generatePublicClass(Class<?> targetClass) {
        return PUBLIC_CACHE.get(targetClass);
    }

    /**
     * 生成目标类对应的字段访问器类。
     *
     * @param targetClass 目标类
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawFieldInvoker>> doGenerate(final Class<?> targetClass) {
        // FieldInvoker 只允许访问目标类定义的字段
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(targetClass)
                .stream()
                .filter(e -> e.field().getDeclaringClass() == targetClass)
                .toList();

        // 无可访问字段时生成访问器没有意义
        if (fields.isEmpty()) {
            return Optional.empty();
        }
        // tableswitch 分支和生成类体积受 JVM 方法字节码上限约束，超出 ByteCode 能力范围时交给 Handle 策略
        if (fields.size() > ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE) {
            return Optional.empty();
        }

        final String invokerName = ClassNameUtil.calcInvokerName(targetClass, FieldInvoker.class);
        return createClass(targetClass, invokerName, fields, true);
    }

    /**
     * 生成 public 模式的字段访问器类，只发射目标类的 public 可访问字段。
     * <p>
     * 成员源与聚合层裁剪同源：同一 {@link AccessCapability#isUsable(Field)} 谓词、同一解析顺序，
     * 发射条目数即裁剪后条目数，保证局部索引与统一索引不错位。
     *
     * @param targetClass 目标类
     * @return 生成结果；无可访问字段、超出阈值或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawFieldInvoker>> doGeneratePublic(final Class<?> targetClass) {
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(targetClass)
                .stream()
                .filter(e -> e.field().getDeclaringClass() == targetClass)
                .filter(e -> AccessCapability.isUsable(e.field()))
                .toList();
        if (fields.isEmpty() || fields.size() > ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE) {
            return Optional.empty();
        }
        // 生成类落在 core 模块，core 未读取目标模块时符号引用无法解析，交给句柄回退
        if (!AccessCapability.canReference(targetClass)) {
            return Optional.empty();
        }

        final String invokerName = ClassNameUtil.calcPublicInvokerName(
                FieldByteCodeInvokerGenerator.class, targetClass, FieldInvoker.class);
        return createClass(targetClass, invokerName, fields, false);
    }

    /**
     * 生成 FieldInvoker 实现类的字节码并定义隐藏类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名，必须与定义所用 lookup 的宿主类同包
     * @param fields      参与生成的字段访问元数据列表
     * @param nestmate    true 定义为目标类的 nestmate（可访问 private 成员），false 用 core 自身 lookup 定义
     * @return 生成结果；字节码策略不适用或生成失败时为空 Optional
     */
    private static Optional<Class<? extends RawFieldInvoker>> createClass(Class<?> targetClass,
                                                                       String invokerName,
                                                                       List<FieldAccessMeta> fields,
                                                                       boolean nestmate) {
        byte[] bytecode;
        try {
            ByteCodeSkeleton skeleton = new ByteCodeSkeleton(invokerName, Object.class, RawFieldInvoker.class);

            skeleton.defineDefaultConstructor();

            // 各方法的兜底分支共用这一个私有静态异常工厂，调用点只留 7 字节
            skeleton.defineInvalidIndexFactory();

            // Object get(int, Object) / void set(int, Object, Object) —— 由 FieldSharding 决定是否分片
            FieldSharding.defineGet(skeleton, targetClass, fields);
            FieldSharding.defineSet(skeleton, targetClass, fields);

            // <primitive> getXxx(int, Object)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod("get" + capitalizedName(primitiveType), primitiveType,
                        new Class<?>[]{int.class, Object.class},
                        new PrimitiveFieldGetterByteCode(targetClass, fields, primitiveType));
            }

            // void setXxx(int, Object, <primitive>)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod("set" + capitalizedName(primitiveType), void.class,
                        new Class<?>[]{int.class, Object.class, primitiveType},
                        new PrimitiveFieldSetterByteCode(targetClass, fields, primitiveType));
            }

            bytecode = skeleton.toBytes();
        } catch (RuntimeException | LinkageError e) {
            // 生成期异常（如 ASM 指令校验失败、链接错误）视为字节码路径失败，交由上层回退 VarHandle
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot generate FieldInvoker bytecode for " + targetClass.getName()
                            + ", falling back to VarHandle strategy", e);
            return Optional.empty();
        }
        try {
            // NESTMATE 模式：定义为目标类的 nestmate 隐藏类，生成类可访问目标类的 private 成员
            final MethodHandles.Lookup defineLookup = nestmate
                    ? MethodHandles.privateLookupIn(targetClass, LOOKUP)
                    : LOOKUP;
            final MethodHandles.Lookup defined = nestmate
                    ? defineLookup.defineHiddenClass(bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE)
                    : defineLookup.defineHiddenClass(bytecode, true);
            return Optional.of(defined.lookupClass().asSubclass(RawFieldInvoker.class));
        } catch (IllegalAccessException | LinkageError e) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot define " + (nestmate ? "nestmate" : "public") + " FieldInvoker for "
                            + targetClass.getName() + ", falling back to VarHandle strategy", e);
            return Optional.empty();
        }
    }

    /**
     * 基本类型名转方法名后缀，如 {@code int -> Int}。
     *
     * @param primitiveType 基本类型
     * @return 首字母大写的类型名
     */
    private static String capitalizedName(Class<?> primitiveType) {
        String name = primitiveType.getName();
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
