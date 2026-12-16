package io.github.archtiger.bytebean.extensions.copier;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.support.utils.ReflectUtil;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Bean 命名约定工具：getter/setter 识别、方法名与字段名互转、按名称索引的方法视图构建。
 * <p>
 * 为 {@code copier} 等 feature 包提供能力无关的 Bean 语义基础，替代重构前的
 * {@code utils.ByteBeanCopierUtil}（依据 docs/extensions/规范/ai-BeanCopier设计规范.md 第 2 节）。
 * 改动说明：
 * <ul>
 *   <li>候选方法由 {@link ReflectUtil#getMethods(Class)} 枚举，可用性与顺序由
 *       {@link MethodAccessors#indexOfMethod(java.lang.reflect.Method)} 判定，本类不复刻准入规则（设计规范 9）；</li>
 *   <li>同名方法冲突时保留首个声明（core 视图子类在前），修复旧实现
 *       {@code Collectors.toMap} 遇同名重载抛 {@code IllegalStateException} 的缺陷（设计规范 5.1）。</li>
 * </ul>
 * 约束：所有返回的 Map 为不可变语义的构建结果，调用方不得修改；识别规则见设计规范 5.1 / 5.2。
 *
 * @author ZIJIDELU
 */
final class BeanNamingUtil {

    private BeanNamingUtil() {
        // 工具类不允许实例化。
    }

    /**
     * 构建 JavaBean getter 视图：方法名 -> getter 方法。
     * <p>
     * 收录条件：public、非 static、声明类非 Object、无参，且满足 getXxx（长度 &gt; 3）
     * 或 isXxx（长度 &gt; 2 且返回 boolean 或 Boolean）。同名冲突保留首个声明（子类优先）。
     *
     * @param clazz 目标类，非 null
     * @return 方法名索引的 getter Map；无匹配时为空 Map
     */
    public static Map<String, Method> getterMap(Class<?> clazz) {
        Map<String, Method> result = new LinkedHashMap<>();
        for (Method method : visibleInstanceMethods(clazz)) {
            if (method.getParameterCount() == 0 && isGetter(method)) {
                // putIfAbsent 实现"首个声明优先"：core 原始视图子类声明在前，遮蔽父类同名方法。
                result.putIfAbsent(method.getName(), method);
            }
        }
        return result;
    }

    /**
     * 构建 JavaBean setter 视图：方法名 -> setter 方法。
     * <p>
     * 收录条件：public、非 static、声明类非 Object、恰好一个参数，且方法名为 setXxx（长度 &gt; 3）。
     * 同名冲突保留首个声明（子类优先）。
     *
     * @param clazz 目标类，非 null
     * @return 方法名索引的 setter Map；无匹配时为空 Map
     */
    public static Map<String, Method> setterMap(Class<?> clazz) {
        Map<String, Method> result = new LinkedHashMap<>();
        for (Method method : visibleInstanceMethods(clazz)) {
            if (method.getParameterCount() == 1 && isSetter(method)) {
                result.putIfAbsent(method.getName(), method);
            }
        }
        return result;
    }

    /**
     * 构建无参访问器视图：方法名 -> 方法。
     * <p>
     * 供 Record 来源使用：Record 的分量访问器与分量同名且无参，不走 get/is 前缀规则
     * （设计规范 4「来源侧 getter 名计算差异」）。同名冲突保留首个声明。
     *
     * @param clazz 目标类，非 null
     * @return 方法名索引的无参方法 Map；无匹配时为空 Map
     */
    public static Map<String, Method> noArgAccessorMap(Class<?> clazz) {
        Map<String, Method> result = new LinkedHashMap<>();
        for (Method method : visibleInstanceMethods(clazz)) {
            if (method.getParameterCount() == 0) {
                result.putIfAbsent(method.getName(), method);
            }
        }
        return result;
    }

    /**
     * 判断是否为 getXxx 形式的 getter（无参校验由调用视图负责）。
     *
     * @param method 目标方法
     * @return 方法名以 "get" 开头且长度大于 3 时返回 true
     */
    public static boolean isGetterWithGet(Method method) {
        return method.getName().startsWith("get") && method.getName().length() > 3;
    }

    /**
     * 判断是否为 isXxx 形式的 getter。
     * <p>
     * 接受返回原始类型 boolean 或包装类型 {@code Boolean} 的方法：布尔字段的来源实现
     * 可能写成 {@code isXxx()} 也可能写成 {@code getXxx()}，两种返回类型都要能参与配对。
     * {@code AtomicBoolean} 等其它类型不计入（设计规范 5.1）。
     *
     * @param method 目标方法
     * @return 方法名以 "is" 开头、长度大于 2 且返回 boolean 或 Boolean 时返回 true
     */
    public static boolean isGetterWithIs(Method method) {
        final Class<?> returnType = method.getReturnType();
        return method.getName().startsWith("is")
                && method.getName().length() > 2
                && (returnType == boolean.class || returnType == Boolean.class);
    }

    /**
     * 判断是否为 JavaBean getter（get / is 两种前缀）。
     *
     * @param method 目标方法
     * @return 满足任一 getter 命名规则时返回 true
     */
    public static boolean isGetter(Method method) {
        return isGetterWithGet(method) || isGetterWithIs(method);
    }

    /**
     * 判断是否为 setXxx 形式的 setter（单参校验由调用视图负责）。
     *
     * @param method 目标方法
     * @return 方法名以 "set" 开头且长度大于 3 时返回 true
     */
    public static boolean isSetter(Method method) {
        return method.getName().startsWith("set") && method.getName().length() > 3;
    }

    /**
     * setter 方法名 -> 字段名。例如 setName -> name。
     *
     * @param setterName setter 方法名，须为 set 前缀
     * @return 去前缀后首字母小写的字段名
     */
    public static String fieldNameOfSetter(String setterName) {
        return StrUtil.lowerFirst(setterName.substring(3));
    }

    /**
     * getter 方法名 -> 字段名。例如 getName -> name，isActive -> active。
     *
     * @param getterName getter 方法名，须为 get / is 前缀
     * @return 去前缀后首字母小写的字段名
     */
    public static String fieldNameOfGetter(String getterName) {
        final String stripped = getterName.startsWith("is")
                ? getterName.substring(2)
                : getterName.substring(3);
        return StrUtil.lowerFirst(stripped);
    }

    /**
     * 字段名 -> isXxx 形式的 getter 候选名。例如 active -> isActive。
     * <p>
     * 仅负责构造候选名，不校验来源是否存在该方法；查找顺序由调用方按
     * 「裸字段名 → isXxx → getXxx」执行（设计规范 5.2）。
     *
     * @param fieldName 字段名，非 null
     * @return isXxx 形式的候选方法名
     */
    public static String isGetterNameOf(String fieldName) {
        return "is" + StrUtil.upperFirst(fieldName);
    }

    /**
     * 字段名 -> getXxx 形式的 getter 候选名。例如 name -> getName。
     * <p>
     * 仅负责构造候选名，不校验来源是否存在该方法；查找顺序由调用方按
     * 「裸字段名 → isXxx → getXxx」执行（设计规范 5.2）。
     *
     * @param fieldName 字段名，非 null
     * @return getXxx 形式的候选方法名
     */
    public static String getterNameOf(String fieldName) {
        return "get" + StrUtil.upperFirst(fieldName);
    }

    /**
     * 收集目标类及继承链上可用且 public 的实例方法。
     * <p>
     * 可用性由 core 统一索引判定：{@link MethodAccessors#indexOfMethod(java.lang.reflect.Method)}
     * 返回 {@code -1} 即不可用（含 static、Object / Record 声明的方法），本类不再复刻准入规则；
     * 顺序同样取自索引，子类声明在前，是「首个声明优先」去重的前提。
     * 本类只收窄两处：只要 public（BeanCopier 只复制公开访问器），排除 synthetic / bridge。
     *
     * @param clazz 目标类，非 null
     * @return 按 core 索引排序的方法列表（每次新建，未缓存）
     */
    private static List<Method> visibleInstanceMethods(Class<?> clazz) {
        // 空入参按本类既有口径先拒绝，避免透出 core 解析器的参数名
        Objects.requireNonNull(clazz, "beanClass must not be null");
        final MethodAccessors accessors = MethodAccessors.of(clazz).value();
        if (accessors == null) {
            return List.of();
        }
        return ReflectUtil.getMethods(clazz).stream()
                .filter(method -> Modifier.isPublic(method.getModifiers()))
                .filter(method -> !method.isSynthetic() && !method.isBridge())
                .map(method -> Map.entry(accessors.indexOfMethod(method), method))
                .filter(entry -> entry.getKey() >= 0)
                .sorted(Map.Entry.comparingByKey())
                .map(Map.Entry::getValue)
                .toList();
    }

}
