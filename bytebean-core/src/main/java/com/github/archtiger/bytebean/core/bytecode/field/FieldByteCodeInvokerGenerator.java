package com.github.archtiger.bytebean.core.bytecode.field;

import com.github.archtiger.bytebean.core.bytecode.ByteCodeSkeleton;
import com.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import com.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;

import java.lang.invoke.MethodHandles;
import java.util.List;

/**
 * 字段访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link FieldInvoker} 实现类：通过索引和 tableswitch 直接读写字段，避免反射开销。
 * 生成类被定义为目标类的 nestmate 隐藏类，因此可访问 private 字段。
 * 每个目标类只生成一次，缓存随目标类卸载而回收。
 * <p>
 * 字节码管线分层：类骨架与方法签名由 {@link ByteCodeSkeleton} 展开，方法体指令由各
 * {@link MethodBodyWriter} 实现通过 {@code ByteCodeEmitter} 发出。本类与同包写入器都不出现
 * ASM 类型（ASM 只存在于 {@code core.bytecode} 包内），因此 shaded（relocation 后）的
 * ASM 类型既不进运行时对外 API，也不进源码 API。类加载仍走 JDK 的
 * defineHiddenClass(NESTMATE)。
 *
 * @author archtiger
 */
public final class FieldByteCodeInvokerGenerator {
    /**
     * 用于为目标类创建 private lookup，生成目标类的 nestmate 隐藏类。
     */
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /**
     * 用于记录降级原因，默认 DEBUG 级别不输出。
     */
    private static final System.Logger LOG = System.getLogger(FieldByteCodeInvokerGenerator.class.getName());

    /**
     * 按目标类缓存生成结果，保证同一 Class 只计算一次。
     */
    private static final SimpleClassValue<ByteCodeGenerateResult<?>> CACHE =
            new SimpleClassValue<>(FieldByteCodeInvokerGenerator::doGenerate);

    /**
     * 八种基本类型，用于展开 getXxx/setXxx 特化方法的签名。
     */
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
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    @SuppressWarnings("unchecked")
    public static ByteCodeGenerateResult<Class<? extends FieldInvoker>> generateClass(Class<?> targetClass) {
        return (ByteCodeGenerateResult<Class<? extends FieldInvoker>>) CACHE.get(targetClass);
    }

    /**
     * 生成目标类对应的字段访问器类。
     *
     * @param targetClass 目标类
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    private static ByteCodeGenerateResult<?> doGenerate(final Class<?> targetClass) {
        // FieldInvoker 只允许访问目标类定义的字段
        final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(targetClass)
                .stream()
                .filter(e -> e.field().getDeclaringClass() == targetClass)
                .toList();

        // 无可访问字段时生成访问器没有意义
        if (fields.isEmpty()) {
            return ByteCodeGenerateResult.FAIL;
        }
        // tableswitch 分支和生成类体积受 JVM 方法字节码上限约束，超出 ByteCode 能力范围时交给 Handle 策略
        if (fields.size() > ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE) {
            return ByteCodeGenerateResult.FAIL;
        }

        final String invokerName = ClassNameUtil.calcInvokerName(targetClass, FieldInvoker.class);
        return createClass(targetClass, invokerName, fields);
    }

    /**
     * 生成 FieldInvoker 实现类的字节码，并定义为目标类的 nestmate 隐藏类。
     *
     * @param targetClass 目标类
     * @param invokerName 生成类的全限定名，与目标类同包
     * @param fields      目标类的字段访问元数据列表
     * @return 生成结果；失败为 {@link ByteCodeGenerateResult#FAIL}
     */
    private static ByteCodeGenerateResult<?> createClass(Class<?> targetClass,
                                                         String invokerName,
                                                         List<FieldAccessMeta> fields) {
        byte[] bytecode;
        try {
            ByteCodeSkeleton skeleton = new ByteCodeSkeleton(invokerName, FieldInvoker.class);

            // 默认构造器：生成类需可实例化
            skeleton.defineDefaultConstructor();

            // 通用读写入口：Object get(int, Object) / void set(int, Object, Object)
            skeleton.defineMethod("get", Object.class, new Class<?>[]{int.class, Object.class},
                    new FieldGetterByteCode(targetClass, fields));
            skeleton.defineMethod("set", void.class, new Class<?>[]{int.class, Object.class, Object.class},
                    new FieldSetterByteCode(targetClass, fields));

            // 八种基本类型的无装箱 getter：xxx getXxx(int, Object)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod("get" + capitalizedName(primitiveType), primitiveType,
                        new Class<?>[]{int.class, Object.class},
                        new PrimitiveFieldGetterByteCode(targetClass, fields, primitiveType));
            }

            // 八种基本类型的无装箱 setter：void setXxx(int, Object, xxx)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod("set" + capitalizedName(primitiveType), void.class,
                        new Class<?>[]{int.class, Object.class, primitiveType},
                        new PrimitiveFieldSetterByteCode(targetClass, fields, primitiveType));
            }

            bytecode = skeleton.toBytes();
        } catch (RuntimeException e) {
            // 生成期异常（如 ASM 指令校验失败）视为字节码路径失败，交由上层回退 VarHandle
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot generate FieldInvoker bytecode for " + targetClass.getName()
                            + ", falling back to VarHandle strategy", e);
            return ByteCodeGenerateResult.FAIL;
        }
        try {
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(targetClass, LOOKUP);
            // 通过 NESTMATE 定义为目标类的隐藏类，使生成类可访问目标类的 private 成员
            return ByteCodeGenerateResult.success(
                    privateLookup
                            .defineHiddenClass(bytecode, true, MethodHandles.Lookup.ClassOption.NESTMATE)
                            .lookupClass()
                            .asSubclass(FieldInvoker.class));
        } catch (IllegalAccessException e) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Cannot define nestmate FieldInvoker for " + targetClass.getName()
                            + ", falling back to VarHandle strategy", e);
            return ByteCodeGenerateResult.FAIL;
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
