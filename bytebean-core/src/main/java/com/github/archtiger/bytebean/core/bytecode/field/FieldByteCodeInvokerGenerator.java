package com.github.archtiger.bytebean.core.bytecode.field;

import com.github.archtiger.bytebean.core.invoker.field.FieldInvoker;
import com.github.archtiger.bytebean.core.support.constant.ByteBeanConstant;
import com.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import com.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import com.github.archtiger.bytebean.core.support.model.SimpleClassValue;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import com.github.archtiger.bytebean.core.support.utils.ClassNameUtil;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;


import java.lang.invoke.MethodHandles;
import java.util.List;


/**
 * 字段访问器类的生成与缓存。
 * <p>
 * 只负责生成 {@link FieldInvoker} 实现类：通过索引和 tableswitch 直接读写字段，避免反射开销。
 * 生成类被定义为目标类的 nestmate 隐藏类，因此可访问 private 字段。
 * 每个目标类只生成一次，缓存随目标类卸载而回收。
 * <p>
 * 类骨架由 ASM ClassWriter 直接展开（试点：field 路径已脱离 ByteBuddy 的 DSL），
 * 方法体指令由各 {@link MethodBodyWriter} 实现写入；栈映射帧与 max 值由
 * COMPUTE_FRAMES | COMPUTE_MAXS 自动计算。类加载仍走 JDK 的 defineHiddenClass(NESTMATE)。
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
     * 使用 ASM ClassWriter 生成 FieldInvoker 实现类，并定义为目标类的 nestmate 隐藏类。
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
            // COMPUTE_FRAMES：自动生成 StackMapTable；COMPUTE_MAXS：自动计算 maxStack/maxLocals，
            // 方法体写入方（MethodBodyWriter）无需关心帧与 max 值
            ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);

            // 类声明：public final，父类 Object，实现 FieldInvoker 接口；
            // 类名用点分全限定名转 ASM 内部名（隐藏类定义时该名仅作占位，运行时名由 JVM 追加 /0x 后缀）
            cw.visit(Opcodes.V17,
                    Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER,
                    invokerName.replace('.', '/'),
                    null,
                    "java/lang/Object",
                    new String[]{Type.getInternalName(FieldInvoker.class)});

            // 默认构造器：生成类需可实例化，显式发出 super() 调用
            MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            init.visitCode();
            init.visitVarInsn(Opcodes.ALOAD, 0);
            init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            init.visitInsn(Opcodes.RETURN);
            init.visitMaxs(0, 0); // 参数被 COMPUTE_MAXS 忽略，值无意义
            init.visitEnd();

            // 通用读写入口：Object get(int, Object) / void set(int, Object, Object)
            emitMethod(cw, "get", descriptor(Object.class, int.class, Object.class),
                    new FieldGetterByteCode(targetClass, fields));
            emitMethod(cw, "set", descriptor(void.class, int.class, Object.class, Object.class),
                    new FieldSetterByteCode(targetClass, fields));

            // 八种基本类型的无装箱 getter：xxx getXxx(int, Object)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                String name = primitiveType.getName();
                String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
                emitMethod(cw, "get" + suffix,
                        descriptor(primitiveType, int.class, Object.class),
                        new PrimitiveFieldGetterByteCode(targetClass, fields, primitiveType));
            }

            // 八种基本类型的无装箱 setter：void setXxx(int, Object, xxx)
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                String name = primitiveType.getName();
                String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
                emitMethod(cw, "set" + suffix,
                        descriptor(void.class, int.class, Object.class, primitiveType),
                        new PrimitiveFieldSetterByteCode(targetClass, fields, primitiveType));
            }

            cw.visitEnd();
            bytecode = cw.toByteArray();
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
     * 由返回值与参数类型拼接 ASM 方法描述符。
     * <p>
     * 官方 ASM 的 {@code Type.getMethodDescriptor} 只接受 {@code Type} 参数，
     * 这里直接基于 {@code Class} 拼接，避免逐个 {@code Type.getType} 转换。
     *
     * @param returnType     返回值类型
     * @param parameterTypes 参数类型列表
     * @return ASM 方法描述符，如 {@code (ILjava/lang/Object;)Ljava/lang/Object;}
     */
    private static String descriptor(Class<?> returnType, Class<?>... parameterTypes) {
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> parameterType : parameterTypes) {
            sb.append(Type.getDescriptor(parameterType));
        }
        return sb.append(')').append(Type.getDescriptor(returnType)).toString();
    }

    /**
     * 展开单个 public 方法：发出方法签名，委托 {@link MethodBodyWriter} 写入方法体，并完成收尾。
     *
     * @param cw          类写入器
     * @param name        方法名
     * @param descriptor  方法描述符（ASM 格式）
     * @param body        方法体写入器
     */
    private static void emitMethod(ClassWriter cw, String name, String descriptor, MethodBodyWriter body) {
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        mv.visitCode();
        body.write(mv);
        mv.visitMaxs(0, 0); // 参数被 COMPUTE_MAXS 忽略，值无意义
        mv.visitEnd();
    }
}
