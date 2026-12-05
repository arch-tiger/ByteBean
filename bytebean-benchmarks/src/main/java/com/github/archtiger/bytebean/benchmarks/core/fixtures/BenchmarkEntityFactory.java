package com.github.archtiger.bytebean.benchmarks.core.fixtures;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.modifier.FieldManifestation;
import net.bytebuddy.description.modifier.MethodManifestation;
import net.bytebuddy.description.modifier.Ownership;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.dynamic.scaffold.subclass.ConstructorStrategy;
import net.bytebuddy.implementation.FieldAccessor;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.implementation.bytecode.ByteCodeAppender;
import net.bytebuddy.implementation.bytecode.StackManipulation;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;

import java.lang.invoke.CallSite;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * JMH 基准测试实体的运行时生成工厂。
 * <p>
 * 原先按规模手写的 Field10Entity ~ Field1000Entity 与 Constructor100Entity 会带来大量样板源码，
 * 现统一由 ByteBuddy 在 Setup 阶段生成：字段实体保持 public 字段、同名 getter/setter 与 5 参数 setter，
 * 构造器实体保持 100 个 int 参数、public final 的 sum / parameterCount 字段。
 * 动态类名携带全局序号，确保同一 JVM 内多个基准生成同规模类时不会触发 INJECTION 重名冲突。
 *
 * @author ByteBean Dev
 */
public final class BenchmarkEntityFactory {

    /** 动态类包名，与已有 DegradeScore 基准保持一致。 */
    private static final String GENERATED_PACKAGE = "com.github.archtiger.bytebean.benchmarks.gen.";

    /** 全局自增序号，拼入动态类名避免重复注入。 */
    private static final AtomicInteger CLASS_SEQ = new AtomicInteger();

    /**
     * N=1000 时每 100 个字段切换一次类型，顺序与原 Field1000Entity 一致：
     * Integer / Long / String / Double / Boolean / Float / Character / Short / Byte / Integer。
     */
    private static final Class<?>[] SEGMENTED_FIELD_TYPES = {
            Integer.class, Long.class, String.class, Double.class, Boolean.class,
            Float.class, Character.class, Short.class, Byte.class, Integer.class
    };

    /** 私有构造：本类只提供静态工厂方法。 */
    private BenchmarkEntityFactory() {
    }

    /**
     * 生成指定字段数的实体类。N &lt; 1000 时字段全部为 Integer，与原手写夹具一致；
     * N = 1000 时按 100 个字段一段切换类型，保持原 Field1000Entity 的类型分布。
     * 类内同时生成 getter/setter 与 setFiveFields / setFiveFields_1_5，供不同基准复用。
     *
     * @param fieldCount 字段数量，必须大于 0
     * @return 已加载的动态实体 Class
     */
    public static Class<?> fieldEntityClass(int fieldCount) {
        if (fieldCount < 1) {
            throw new IllegalArgumentException("字段数量必须大于 0: " + fieldCount);
        }
        final String className = GENERATED_PACKAGE + "FieldEntity" + fieldCount + "$"
                + CLASS_SEQ.incrementAndGet();
        final String internalName = className.replace('.', '/');

        DynamicType.Builder<?> builder = new ByteBuddy().subclass(Object.class).name(className);
        for (int i = 1; i <= fieldCount; i++) {
            final String fieldName = "field" + i;
            final Class<?> fieldType = fieldTypeAt(i, fieldCount);
            final String suffix = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
            builder = builder.defineField(fieldName, fieldType, FieldManifestation.PLAIN, Visibility.PUBLIC);
            builder = builder.defineMethod("get" + suffix, fieldType, MethodManifestation.PLAIN, Visibility.PUBLIC)
                    .withParameters(new java.lang.reflect.Type[0]).intercept(FieldAccessor.ofField(fieldName));
            builder = builder.defineMethod("set" + suffix, void.class, MethodManifestation.PLAIN, Visibility.PUBLIC)
                    .withParameters(fieldType).intercept(FieldAccessor.ofField(fieldName));
        }
        // 两个名字都生成，避免按 N 区分方法名；方法体统一写 field1~field5
        builder = builder.defineMethod("setFiveFields", void.class, MethodManifestation.PLAIN, Visibility.PUBLIC)
                .withParameters(Integer.class, Integer.class, Integer.class, Integer.class, Integer.class)
                .intercept(fiveFieldSetter(internalName));
        builder = builder.defineMethod("setFiveFields_1_5", void.class, MethodManifestation.PLAIN, Visibility.PUBLIC)
                .withParameters(Integer.class, Integer.class, Integer.class, Integer.class, Integer.class)
                .intercept(fiveFieldSetter(internalName));

        return load(builder, className);
    }

    /**
     * 生成仅含一个 N 参数 int 构造器的实体类，并附带静态 create(Object[]) 工厂方法。
     * 工厂方法内部直接 new 对象并逐项拆箱，供基准的「直接调用」路径使用。
     *
     * @param parameterCount 构造器参数个数，必须大于 0
     * @return 已加载的动态实体 Class
     */
    public static Class<?> constructorEntityClass(int parameterCount) {
        if (parameterCount < 1) {
            throw new IllegalArgumentException("构造器参数数量必须大于 0: " + parameterCount);
        }
        final String className = GENERATED_PACKAGE + "ConstructorEntity" + parameterCount + "$"
                + CLASS_SEQ.incrementAndGet();
        final String internalName = className.replace('.', '/');
        final Class<?>[] parameterTypes = new Class<?>[parameterCount];
        Arrays.fill(parameterTypes, int.class);
        final StringBuilder constructorDescriptor = new StringBuilder("(");
        for (int i = 0; i < parameterCount; i++) {
            constructorDescriptor.append('I');
        }
        constructorDescriptor.append(")V");

        // NO_CONSTRUCTORS 保证类里只有目标构造器，构造器索引查找不受隐式无参构造器干扰
        DynamicType.Builder<?> builder = new ByteBuddy()
                .subclass(Object.class, ConstructorStrategy.Default.NO_CONSTRUCTORS)
                .name(className)
                .defineField("parameterCount", int.class, FieldManifestation.FINAL, Visibility.PUBLIC)
                .defineField("sum", int.class, FieldManifestation.FINAL, Visibility.PUBLIC);
        builder = builder.defineConstructor(Visibility.PUBLIC).withParameters(parameterTypes)
                .intercept(constructorBody(internalName, constructorDescriptor.toString(), parameterCount));
        builder = builder.defineMethod("create", Object.class, MethodManifestation.PLAIN,
                        Visibility.PUBLIC, Ownership.STATIC)
                .withParameters(Object[].class)
                .intercept(staticFactoryBody(internalName, constructorDescriptor.toString(), parameterCount));

        return load(builder, className);
    }

    /**
     * 为生成类的 getter 建立 invokedynamic 直调句柄，代表不经过反射的访问基线。
     *
     * @param entityClass 动态实体 Class
     * @param methodName  getter 方法名
     * @param returnType  getter 的精确返回类型
     * @return 绑定到该生成类的直调 getter
     * @throws ReflectiveOperationException getter 不存在时抛出
     */
    public static DirectGetter directGetter(Class<?> entityClass, String methodName, Class<?> returnType)
            throws ReflectiveOperationException {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandle implementation = lookup.findVirtual(entityClass, methodName,
                MethodType.methodType(returnType));
        try {
            final CallSite callSite = LambdaMetafactory.metafactory(lookup, "get",
                    MethodType.methodType(DirectGetter.class),
                    MethodType.methodType(Object.class, Object.class),
                    implementation,
                    MethodType.methodType(returnType, entityClass));
            return (DirectGetter) callSite.getTarget().invoke();
        } catch (Throwable throwable) {
            throw new IllegalStateException("Cannot link direct getter: " + methodName, throwable);
        }
    }

    /**
     * 为生成类的 setter 建立 invokedynamic 直调句柄，代表不经过反射的写入基线。
     *
     * @param entityClass   动态实体 Class
     * @param methodName    setter 方法名
     * @param parameterType setter 的精确参数类型
     * @return 绑定到该生成类的直调 setter
     * @throws ReflectiveOperationException setter 不存在时抛出
     */
    public static DirectSetter directSetter(Class<?> entityClass, String methodName, Class<?> parameterType)
            throws ReflectiveOperationException {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandle implementation = lookup.findVirtual(entityClass, methodName,
                MethodType.methodType(void.class, parameterType));
        try {
            final CallSite callSite = LambdaMetafactory.metafactory(lookup, "set",
                    MethodType.methodType(DirectSetter.class),
                    MethodType.methodType(void.class, Object.class, Object.class),
                    implementation,
                    MethodType.methodType(void.class, entityClass, parameterType));
            return (DirectSetter) callSite.getTarget().invoke();
        } catch (Throwable throwable) {
            throw new IllegalStateException("Cannot link direct setter: " + methodName, throwable);
        }
    }

    /**
     * 为生成类的静态工厂建立 invokedynamic 直调句柄，供构造器基准的直接调用路径使用。
     *
     * @param entityClass 动态实体 Class
     * @return 绑定到该生成类构造器的直调工厂
     * @throws ReflectiveOperationException 静态工厂不存在时抛出
     */
    public static DirectConstructor directConstructor(Class<?> entityClass) throws ReflectiveOperationException {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final MethodHandle implementation = lookup.findStatic(entityClass, "create",
                MethodType.methodType(Object.class, Object[].class));
        try {
            final CallSite callSite = LambdaMetafactory.metafactory(lookup, "create",
                    MethodType.methodType(DirectConstructor.class),
                    MethodType.methodType(Object.class, Object[].class),
                    implementation,
                    MethodType.methodType(Object.class, Object[].class));
            return (DirectConstructor) callSite.getTarget().invoke();
        } catch (Throwable throwable) {
            throw new IllegalStateException("Cannot link direct constructor for " + entityClass, throwable);
        }
    }

    /** 不经过反射的 getter 调用点。 */
    @FunctionalInterface
    public interface DirectGetter {
        /**
         * 读取生成类实例的字段值。
         *
         * @param entity 生成类实例
         * @return 字段当前值
         */
        Object get(Object entity);
    }

    /** 不经过反射的 setter 调用点。 */
    @FunctionalInterface
    public interface DirectSetter {
        /**
         * 写入生成类实例的字段值。
         *
         * @param entity 生成类实例
         * @param value  待写入值
         */
        void set(Object entity, Object value);
    }

    /** 不经过反射的构造器调用点，入参与其他路径共用同一个 Object[]。 */
    @FunctionalInterface
    public interface DirectConstructor {
        /**
         * 直接调用生成类构造器。
         *
         * @param arguments 与反射路径共用的参数数组
         * @return 新创建的实例
         */
        Object create(Object[] arguments);
    }

    /** 生成类的类型装载入口，统一使用 INJECTION 注入当前 ClassLoader。 */
    private static Class<?> load(DynamicType.Builder<?> builder, String className) {
        return builder.make()
                .load(BenchmarkEntityFactory.class.getClassLoader(), ClassLoadingStrategy.Default.INJECTION)
                .getLoaded();
    }

    /** 按字段序号取得声明类型；仅 N=1000 使用分段类型，其余规模保持全 Integer。 */
    private static Class<?> fieldTypeAt(int index, int fieldCount) {
        if (fieldCount < 1000) {
            return Integer.class;
        }
        return SEGMENTED_FIELD_TYPES[Math.min((index - 1) / 100, SEGMENTED_FIELD_TYPES.length - 1)];
    }

    /** setFiveFields / setFiveFields_1_5 的方法体：把 5 个入参依次写入 field1~field5。 */
    private static Implementation fiveFieldSetter(String internalName) {
        return rawImplementation(methodVisitor -> {
            for (int i = 0; i < 5; i++) {
                methodVisitor.visitVarInsn(Opcodes.ALOAD, 0);
                methodVisitor.visitVarInsn(Opcodes.ALOAD, i + 1);
                methodVisitor.visitFieldInsn(Opcodes.PUTFIELD, internalName,
                        "field" + (i + 1), "Ljava/lang/Integer;");
            }
            methodVisitor.visitInsn(Opcodes.RETURN);
        }, 2);
    }

    /** 构造器方法体：super() 后写入 parameterCount，再逐个累加参数写入 sum。 */
    private static Implementation constructorBody(String internalName, String descriptor, int parameterCount) {
        return rawImplementation(methodVisitor -> {
            methodVisitor.visitVarInsn(Opcodes.ALOAD, 0);
            methodVisitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            methodVisitor.visitVarInsn(Opcodes.ALOAD, 0);
            pushInt(methodVisitor, parameterCount);
            methodVisitor.visitFieldInsn(Opcodes.PUTFIELD, internalName, "parameterCount", "I");
            methodVisitor.visitVarInsn(Opcodes.ALOAD, 0);
            for (int i = 0; i < parameterCount; i++) {
                methodVisitor.visitVarInsn(Opcodes.ILOAD, i + 1);
                if (i > 0) {
                    methodVisitor.visitInsn(Opcodes.IADD);
                }
            }
            methodVisitor.visitFieldInsn(Opcodes.PUTFIELD, internalName, "sum", "I");
            methodVisitor.visitInsn(Opcodes.RETURN);
        }, 3);
    }

    /** 静态工厂方法体：从 Object[] 逐项拆箱后直接调用 N 参数构造器。 */
    private static Implementation staticFactoryBody(String internalName, String descriptor, int parameterCount) {
        return rawImplementation(methodVisitor -> {
            methodVisitor.visitTypeInsn(Opcodes.NEW, internalName);
            methodVisitor.visitInsn(Opcodes.DUP);
            for (int i = 0; i < parameterCount; i++) {
                methodVisitor.visitVarInsn(Opcodes.ALOAD, 0);
                pushInt(methodVisitor, i);
                methodVisitor.visitInsn(Opcodes.AALOAD);
                methodVisitor.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
                methodVisitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer",
                        "intValue", "()I", false);
            }
            methodVisitor.visitMethodInsn(Opcodes.INVOKESPECIAL, internalName, "<init>", descriptor, false);
            methodVisitor.visitInsn(Opcodes.ARETURN);
        }, parameterCount + 3);
    }

    /** 把 ByteBuddy 的 StackManipulation 适配为直接发射 ASM 指令的实现。 */
    private static Implementation rawImplementation(BytecodeEmitter emitter, int maxStack) {
        return new Implementation.Simple(new ByteCodeAppender.Simple(new RawBytecode(emitter, maxStack)));
    }

    /** 把 int 常量压栈；使用 LDC 避免 0~127 之外的边界分支。 */
    private static void pushInt(MethodVisitor methodVisitor, int value) {
        methodVisitor.visitLdcInsn(value);
    }

    /** ASM 指令发射器，仅用于生成固定结构的基准夹具方法体。 */
    private interface BytecodeEmitter {
        /**
         * 写入方法字节码。
         *
         * @param methodVisitor 当前方法的 ASM 访问器
         */
        void emit(MethodVisitor methodVisitor);
    }

    /** 一次性发射整段方法体的 StackManipulation。 */
    private static final class RawBytecode implements StackManipulation {

        /** 实际字节码发射逻辑。 */
        private final BytecodeEmitter emitter;

        /** 方法最大操作数栈深度。 */
        private final int maxStack;

        /**
         * 创建原始字节码实现。
         *
         * @param emitter  字节码发射逻辑
         * @param maxStack 最大操作数栈深度
         */
        private RawBytecode(BytecodeEmitter emitter, int maxStack) {
            this.emitter = emitter;
            this.maxStack = maxStack;
        }

        @Override
        public boolean isValid() {
            return true;
        }

        @Override
        public Size apply(MethodVisitor methodVisitor, Implementation.Context context) {
            emitter.emit(methodVisitor);
            // Size 的第二个参数是最大栈深度，局部变量槽位数由 ByteBuddy 按方法签名自动计算
            return new Size(1, maxStack);
        }
    }
}
