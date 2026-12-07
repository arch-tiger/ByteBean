package com.github.archtiger.bytebean.extensions.copier.internal;

import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.extensions.support.BeanNamingUtil;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;

/**
 * 复制计划解析器：按「模型判定 → 计划解析 → 执行」三段式为类型对产出复制函数。
 * <p>
 * 四种复制模型由来源 × 目标是否为 Record 决定（设计规范第 3 节）：
 * <table>
 *   <tr><th>模型</th><th>写入方式</th><th>返回值</th></tr>
 *   <tr><td>BEAN_TO_BEAN</td><td>目标 setter 就地写</td><td>原 target 实例</td></tr>
 *   <tr><td>RECORD_TO_BEAN</td><td>目标 setter 就地写</td><td>原 target 实例</td></tr>
 *   <tr><td>BEAN_TO_RECORD</td><td>规范构造器重建</td><td>新 Record 实例</td></tr>
 *   <tr><td>RECORD_TO_RECORD</td><td>规范构造器重建</td><td>新 Record 实例</td></tr>
 * </table>
 * 同一写入策略下的差异仅在于来源侧 getter 名计算（Bean 走 get/is 前缀、Record 走分量同名），
 * 通过公共 helper {@link #resolveGetterMap} 收敛，四种模型各自独立的策略函数不再内部布尔分支。
 * <p>
 * 解析仅在每个类型对首次调用时执行，产出不可变执行计划；热路径零反射、零名称计算。
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
public final class CopierResolver {

    /**
     * 四种复制模型，由来源/目标是否为 Record 纯函数推导。
     * 写入策略分两类：BEAN_TO_BEAN 与 RECORD_TO_BEAN 走 setter 就地写，
     * BEAN_TO_RECORD 与 RECORD_TO_RECORD 走规范构造器重建。
     */
    enum CopyModel {
        BEAN_TO_BEAN,
        RECORD_TO_BEAN,
        BEAN_TO_RECORD,
        RECORD_TO_RECORD;

        /**
         * 根据来源/目标类型是否为 Record 推导模型。
         * 推导逻辑仅依赖两个 Class.isRecord() 布尔值，与 BeanCopierIdentifier 纯函数等价。
         *
         * @param originClass 来源类型
         * @param targetClass 目标类型
         * @return 对应的复制模型
         */
        static CopyModel of(Class<?> originClass, Class<?> targetClass) {
            final boolean originIsRecord = originClass.isRecord();
            final boolean targetIsRecord = targetClass.isRecord();
            if (targetIsRecord) {
                return originIsRecord ? RECORD_TO_RECORD : BEAN_TO_RECORD;
            }
            return originIsRecord ? RECORD_TO_BEAN : BEAN_TO_BEAN;
        }
    }

    private CopierResolver() {
        // 静态解析入口，不允许实例化。
    }

    /**
     * 为来源/目标类型对解析复制函数。
     * 入口仅负责模型推导与分派，具体策略下沉到四个私有 resolveXxx 函数。
     *
     * @param identifier 复制器标识（来源类 + 目标类）
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 可复用的复制函数（就地写返回原 target，重建返回新 Record 实例）
     * @throws IllegalStateException 目标 Record 的规范构造器在 core 索引中缺失时抛出
     */
    public static <O, T> BiFunction<O, T, T> resolve(BeanCopierIdentifier identifier) {
        final CopyModel model = CopyModel.of(identifier.originClass(), identifier.targetClass());
        switch (model) {
            case BEAN_TO_BEAN:
                return resolveBeanToBean(identifier);
            case RECORD_TO_BEAN:
                return resolveRecordToBean(identifier);
            case BEAN_TO_RECORD:
                return resolveBeanToRecord(identifier);
            case RECORD_TO_RECORD:
                return resolveRecordToRecord(identifier);
            default:
                // 理论不可达，CopyModel.of 已穷尽四个布尔组合。
                throw new IllegalStateException("Unknown copy model: " + model);
        }
    }

    // ------------------------------------------------------------------------
    // 就地写公共骨架
    // ------------------------------------------------------------------------

    /**
     * 就地写计划构建的公共骨架：以目标 setter 列表为主序，在来源侧配对 getter，
     * 做名称与类型匹配、换取 MethodAccessors 索引，产出 {@link BeanCopyAction} 数组。
     * <p>
     * 写入语义：来源值非 null 才覆盖目标（保持「null 不覆盖」契约）。
     *
     * @param identifier   复制器标识
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param <O>          来源类型
     * @param <T>          目标类型
     * @return 就地写计划 + 执行函数，一并返回避免多次构建
     */
    private static <O, T> BiFunction<O, T, T> buildInPlaceCopier(
            BeanCopierIdentifier identifier,
            Map<String, Method> originGetterMap) {

        final Class<?> originClass = identifier.originClass();
        final Class<?> targetClass = identifier.targetClass();
        final MethodAccessors originMethodAccessors = Objects.requireNonNull(MethodAccessors.of(originClass)).value();
        final MethodAccessors targetMethodAccessors = Objects.requireNonNull(MethodAccessors.of(targetClass)).value();
        final Map<String, Method> targetSetterMap = BeanNamingUtil.setterMap(targetClass);

        final List<BeanCopyAction> actions = new ArrayList<>();
        targetSetterMap.forEach((setterName, setterMethod) -> {
            final Class<?> setterParamType = setterMethod.getParameterTypes()[0];
            final String fieldName = BeanNamingUtil.fieldNameOfSetter(setterName);
            // 双查：先按 fieldName 查（覆盖 Record 来源的分量同名访问器），
            // 查不到再按 get/is 前缀名查（覆盖 Bean 来源的 JavaBean getter）。
            // 两种来源的 getterMap key 不同，必须都试一遍。
            final Method getterMethod = lookupGetter(originGetterMap, fieldName, setterParamType);
            if (getterMethod == null) {
                // 来源没有对应 getter：跳过该属性，目标保持原值。
                return;
            }
            if (!getterMethod.getReturnType().equals(setterParamType)) {
                // 严格类型匹配：不做拆装箱与隐式转换（设计规范 5.3）。
                return;
            }

            final String getterName = getterMethod.getName();
            final int originGetterIndex = originMethodAccessors.getMethodIndex(getterName);
            if (originGetterIndex == ExceptionCode.INVALID_INDEX) {
                // 视图与索引不一致（如同名遮蔽后索引查询失败）时保守跳过。
                return;
            }

            final int targetSetterIndex = targetMethodAccessors.getMethodIndex(setterName, setterParamType);
            if (targetSetterIndex == ExceptionCode.INVALID_INDEX) {
                return;
            }

            actions.add(new BeanCopyAction(originGetterIndex, targetSetterIndex));
        });

        final BeanCopyAction[] plan = actions.toArray(new BeanCopyAction[0]);
        return (origin, target) -> {
            // 热路径：只按计划循环，来源值非 null 才覆盖目标。
            for (BeanCopyAction action : plan) {
                final Object getterValue = originMethodAccessors.invoke(action.originGetterIndex(), origin);
                if (getterValue != null) {
                    targetMethodAccessors.invoke1(action.targetSetterIndex(), target, getterValue);
                }
            }
            return target;
        };
    }

    // ------------------------------------------------------------------------
    // 重建公共骨架
    // ------------------------------------------------------------------------

    /**
     * 重建计划构建的公共骨架：以目标 Record 组件列表为主序，在来源侧配对 getter，
     * 换取 MethodAccessors 索引，查出规范构造器索引，产出重建执行函数。
     * <p>
     * 写入语义：按组件位组装参数，来源缺失或类型不匹配的组件传 null（设计规范第 6 节）。
     *
     * @param identifier      复制器标识
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param <O>             来源类型
     * @param <T>             目标类型
     * @return 重建执行函数（每次返回新 Record 实例）
     * @throws IllegalStateException 规范构造器索引缺失时抛出，不做静默降级
     */
    private static <O, T> BiFunction<O, T, T> buildRecordRebuildCopier(
            BeanCopierIdentifier identifier,
            Map<String, Method> originGetterMap) {

        final Class<?> originClass = identifier.originClass();
        final Class<?> targetClass = identifier.targetClass();
        final MethodAccessors originMethodAccessors = Objects.requireNonNull(MethodAccessors.of(originClass)).value();

        // 以目标 Record 组件列表为主序驱动配对：组件位 → 来源 getter 索引，缺失记 INVALID_INDEX。
        final RecordComponent[] recordComponents = targetClass.getRecordComponents();
        final int componentCount = recordComponents.length;
        final int[] getterIndexArray = new int[componentCount];
        final Class<?>[] componentTypes = new Class<?>[componentCount];
        for (int i = 0; i < componentCount; i++) {
            final RecordComponent component = recordComponents[i];
            componentTypes[i] = component.getType();
            // 双查同就地写：component.getName() 对 Record 来源直接命中，
            // 对 Bean 来源需 get/is 前缀——lookupGetter 内部已处理。
            final Method getterMethod = lookupGetter(originGetterMap, component.getName(), component.getType());
            if (getterMethod == null || !getterMethod.getReturnType().equals(component.getType())) {
                // 来源缺失或类型不匹配：执行期以 null 填充该组件（不做部分字段合并）。
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }
            getterIndexArray[i] = originMethodAccessors.getMethodIndex(getterMethod.getName());
        }

        // 规范构造器 = 组件类型序列的构造器；索引缺失属异常状态，直接抛出（设计规范第 6 节）。
        final ConstructorAccessors constructorAccessors = Objects.requireNonNull(ConstructorAccessors.of(targetClass)).value();
        final int canonicalConstructorIndex = constructorAccessors.getConstructorIndex(componentTypes);
        if (canonicalConstructorIndex == ExceptionCode.INVALID_INDEX) {
            throw new IllegalStateException("Canonical constructor not found for record: " + targetClass.getName());
        }

        return (origin, target) -> {
            // 热路径：按组件顺序组装参数，缺失位传 null，重建新 Record 返回。
            final Object[] args = new Object[componentCount];
            for (int i = 0; i < componentCount; i++) {
                final int getterIndex = getterIndexArray[i];
                args[i] = getterIndex == ExceptionCode.INVALID_INDEX
                        ? null
                        : originMethodAccessors.invoke(getterIndex, origin);
            }
            @SuppressWarnings("unchecked")
            final T rebuilt = (T) constructorAccessors.newInstance(canonicalConstructorIndex, args);
            return rebuilt;
        };
    }

    // ------------------------------------------------------------------------
    // 来源侧 getterMap 解析
    // ------------------------------------------------------------------------

    /**
     * 根据来源类型是否为 Record 选择 getter 视图：
     * Record 走同名分量访问器（无 get/is 前缀），Bean 走标准 JavaBean getter。
     *
     * @param originClass 来源类型
     * @return getter/分量访问器的 name→Method 映射
     */
    private static Map<String, Method> resolveGetterMap(Class<?> originClass) {
        if (originClass.isRecord()) {
            return BeanNamingUtil.noArgAccessorMap(originClass);
        }
        return BeanNamingUtil.getterMap(originClass);
    }

    /**
     * 在来源 getterMap 中查找字段对应的 getter 方法，双查策略：
     * 先按 fieldName 查（覆盖 Record 来源的分量同名访问器），
     * 查不到再按 get/is 前缀名查（覆盖 Bean 来源的 JavaBean getter）。
     * <p>
     * 双查是必要的：resolveGetterMap 已按来源类型选好不同的 key 策略，
     * 调用方不需要再区分来源类型。本方法仅在解析阶段执行，热路径无成本。
     *
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param fieldName       字段名（来自目标 setter 或 Record 组件名）
     * @param fieldType       字段类型（来自目标 setter 参数或 Record 组件类型）
     * @return 匹配的 getter Method，找不到返回 null
     */
    private static Method lookupGetter(Map<String, Method> originGetterMap, String fieldName, Class<?> fieldType) {
        // 第一查：fieldName 本身（Record 分量访问器与 fieldName 同名）。
        final Method directHit = originGetterMap.get(fieldName);
        if (directHit != null) {
            return directHit;
        }
        // 第二查：get/is 前缀名（Bean 来源的 JavaBean getter）。
        final String getterName = BeanNamingUtil.getterNameOf(fieldName, fieldType);
        return originGetterMap.get(getterName);
    }

    // ------------------------------------------------------------------------
    // 四种模型的独立策略函数
    // ------------------------------------------------------------------------

    /**
     * Bean → Bean：目标 setter 就地写，来源 getter 走 get/is 前缀。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型（Bean）
     * @param <T>        目标类型（Bean）
     * @return 就地写复制函数
     */
    private static <O, T> BiFunction<O, T, T> resolveBeanToBean(BeanCopierIdentifier identifier) {
        final Map<String, Method> getterMap = resolveGetterMap(identifier.originClass());
        return buildInPlaceCopier(identifier, getterMap);
    }

    /**
     * Record → Bean：目标 setter 就地写，来源 getter 走分量同名访问器。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型（Record）
     * @param <T>        目标类型（Bean）
     * @return 就地写复制函数
     */
    private static <O, T> BiFunction<O, T, T> resolveRecordToBean(BeanCopierIdentifier identifier) {
        final Map<String, Method> getterMap = resolveGetterMap(identifier.originClass());
        return buildInPlaceCopier(identifier, getterMap);
    }

    /**
     * Bean → Record：规范构造器重建，来源 getter 走 get/is 前缀。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型（Bean）
     * @param <T>        目标类型（Record）
     * @return 重建复制函数（每次返回新 Record 实例）
     * @throws IllegalStateException 规范构造器索引缺失时抛出
     */
    private static <O, T> BiFunction<O, T, T> resolveBeanToRecord(BeanCopierIdentifier identifier) {
        final Map<String, Method> getterMap = resolveGetterMap(identifier.originClass());
        return buildRecordRebuildCopier(identifier, getterMap);
    }

    /**
     * Record → Record：规范构造器重建，来源 getter 走分量同名访问器。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型（Record）
     * @param <T>        目标类型（Record）
     * @return 重建复制函数（每次返回新 Record 实例）
     * @throws IllegalStateException 规范构造器索引缺失时抛出
     */
    private static <O, T> BiFunction<O, T, T> resolveRecordToRecord(BeanCopierIdentifier identifier) {
        final Map<String, Method> getterMap = resolveGetterMap(identifier.originClass());
        return buildRecordRebuildCopier(identifier, getterMap);
    }

}
