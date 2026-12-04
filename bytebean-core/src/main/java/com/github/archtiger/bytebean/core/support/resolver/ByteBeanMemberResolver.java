package com.github.archtiger.bytebean.core.support.resolver;

import com.github.archtiger.bytebean.core.support.model.ConstructorAccess;
import com.github.archtiger.bytebean.core.support.model.FieldAccess;
import com.github.archtiger.bytebean.core.support.model.MethodAccess;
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
 * 字段附带读写权限（{@link FieldAccess}），方法附带调用权限（{@link MethodAccess}），构造器按固定规则排序。
 * 同一目标类的索引空间跨调用一致。
 *
 * @author ZIJIDELU
 */
public final class ByteBeanMemberResolver {

    private ByteBeanMemberResolver() {
    }

    /**
     * 解析字段访问元数据，按索引顺序排列。
     * <p>
     * 数据来源为 {@link ReflectUtil#getFields(Class)} 的缓存结果（含目标类及父类的全部字段），
     * 在此一次性应用 README「字段操作规则」：
     * <ul>
     *   <li>仅排除 static 字段：它属于类而非实例，不参与实例字段索引；</li>
     *   <li>public、protected、包私有、private 字段全部收录，包括父类的 private 字段；</li>
     *   <li>transient、synthetic 字段不做限制，按普通实例字段处理，可读可写；</li>
     *   <li>子类与父类同名字段时保留子类声明（同名字段当前类优先、替换父类定义）；</li>
     *   <li>final 字段可读，但 {@link FieldAccess#writable()} 为 false。</li>
     * </ul>
     * 排序规则：按字段名，再按类型描述符，保证索引稳定。
     *
     * @param targetClass 目标类，非 null
     * @return 字段访问元数据列表；无可用字段时返回空列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<FieldAccess> resolveFields(Class<?> targetClass) {
        final List<Field> declaredFields = ReflectUtil.getFields(targetClass);
        if (declaredFields.isEmpty()) {
            return Collections.emptyList();
        }

        // 缓存列表按继承链顺序排列（子类在前），首次出现的同名字段即为子类声明
        final Set<String> seenNames = new HashSet<>();
        final List<FieldAccess> fieldList = new ArrayList<>();
        for (Field field : declaredFields) {
            final int modifiers = field.getModifiers();
            // README 规定仅排除 static 字段：它属于类而非实例；所有权限的实例字段均可访问。
            // transient / synthetic 按普通实例字段处理，可读可写，不做额外过滤。
            if (Modifier.isStatic(modifiers)) {
                continue;
            }
            // README「同名字段当前类优先、替换父类定义」：原始视图按子类在前排列，
            // 因此按字段名去重时首次出现的就是子类声明，父类同名字段（含 private）不进入索引。
            if (!seenNames.add(field.getName())) {
                continue;
            }
            // final 字段可读但不可写，writable 标记供下游 setter 索引与写入校验使用；
            // 其余修饰符不影响 writable，非 final 字段均可写。
            fieldList.add(new FieldAccess(field, !Modifier.isFinal(modifiers)));
        }

        // 排序规则: 先按字段名排序，再按字段类型描述符排序
        // 例如: int a, long b, int c 会被排序为: a, c, b
        fieldList.sort(Comparator
                .comparing((FieldAccess access) -> access.field().getName())
                .thenComparing(access -> Type.getDescriptor(access.field().getType()))
        );

        return fieldList;
    }

    /**
     * 解析方法访问元数据，按索引顺序排列。
     * <p>
     * 数据来源为 {@link ReflectUtil#getMethods(Class)} 的原始视图，
     * 在此一次性应用 README「方法操作规则」：
     * <ul>
     *   <li>当前类、父类链的全部实例方法以及接口默认方法均收录，不区分 public/protected/包私有/private；</li>
     *   <li>final、abstract、native、synthetic、桥接方法不做额外过滤；</li>
     *   <li>仅排除 static 方法和 Object 类声明的方法；子类自行覆写的 Object 方法按其声明类正常收录；</li>
     *   <li>同签名方法由原始视图按子类优先去重，保留当前类定义、替换父类定义。</li>
     * </ul>
     * 排序规则：按方法名，再按方法描述符。
     * <p>
     * 排序契约：返回列表的顺序是下游 {@code MethodGroup} 分桶和索引分配的基础。
     * {@code MethodGroup} 会按该顺序把方法追加到各参数数量桶，并依赖稳定排序保持
     * “方法名 + 描述符”的相对顺序，因此这里不能随意调整排序规则。
     *
     * @param targetClass 目标类，非 null
     * @return 按“方法名 + 方法描述符”排序的方法访问元数据列表；无可用方法时返回空列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<MethodAccess> resolveMethods(Class<?> targetClass) {
        final List<Method> methods = ReflectUtil.getMethods(targetClass);
        if (methods.isEmpty()) {
            return Collections.emptyList();
        }

        final List<MethodAccess> methodList = new ArrayList<>();
        for (Method method : methods) {
            final int modifiers = method.getModifiers();
            final Class<?> declaringClass = method.getDeclaringClass();
            // README 硬约束：只排除 static 方法和由 Object 声明的方法。
            // 子类自行覆写的 toString()/hashCode() 等 declaringClass 是子类，仍按普通实例方法收录。
            // 所有权限的实例方法（含 private）以及接口默认方法均进入索引，且标记为可调用。
            if (!Modifier.isStatic(modifiers) && declaringClass != Object.class) {
                methodList.add(new MethodAccess(method, true));
            }
        }

        // 按“方法名 + 描述符”排序：该顺序会被 MethodGroup 直接继承，用于确定全局索引顺序。
        // 下游的 0/1 参桶会在此基础上按类型权重做稳定排序，因此这里的相对顺序不能被破坏。
        methodList.sort(Comparator
                .comparing((MethodAccess access) -> access.method().getName())
                .thenComparing(access -> Type.getMethodDescriptor(access.method()))
        );

        return methodList;
    }

    /**
     * 解析构造器访问元数据，按索引顺序排列。
     * <p>
     * 按 README「构造器操作规则」收录目标类自身声明的全部构造器（构造器不继承，故不涉及父类），
     * public、protected、包私有、private、varargs、synthetic 构造器均收录且标记为可创建；
     * 仅排除 abstract 类构造器和 enum 构造器（JVM 硬约束）。
     * 排序规则：先按参数数量，再按构造器描述符；无参构造器排在最前，索引为 0。
     *
     * @param targetClass 目标类，非 null
     * @return 构造器访问元数据列表；无可用构造器时返回空列表
     * @throws NullPointerException targetClass 为 null 时抛出
     */
    public static List<ConstructorAccess> resolveConstructors(Class<?> targetClass) {
        final List<Constructor<?>> constructors = ReflectUtil.getDeclaredConstructors(targetClass);
        // README 硬约束：抽象类不能被实例化，枚举也不能通过构造器创建，因此两者整体排除。
        // Enum.class.isAssignableFrom 同时覆盖 enum 类型及带常量类体的匿名子类。
        if (constructors.isEmpty()
                || Modifier.isAbstract(targetClass.getModifiers())
                || Enum.class.isAssignableFrom(targetClass)) {
            return Collections.emptyList();
        }

        final List<ConstructorAccess> constructorList = new ArrayList<>();
        for (Constructor<?> constructor : constructors) {
            // README 规定目标类所有声明构造器均可索引、可创建，不再按权限过滤。
            // private/protected/包私有构造器能否成功创建取决于运行时模块开放与反射授权，
            // 失败时由调用方处理 InaccessibleObjectException；resolver 仅负责给出稳定的索引空间。
            constructorList.add(new ConstructorAccess(constructor, true));
        }

        // 排序规则: 先按参数数量排序，再按参数类型描述符排序
        constructorList.sort(Comparator
                .comparing((ConstructorAccess access) -> access.constructor().getParameterTypes().length)
                .thenComparing(access -> Type.getConstructorDescriptor(access.constructor()))
        );

        return constructorList;
    }
}
