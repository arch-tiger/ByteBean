package com.github.archtiger.bytebean.extensions.copier.internal.builder;

import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.extensions.copier.Converter;
import com.github.archtiger.bytebean.extensions.copier.ConverterRegistry;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyAction;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyFunction;
import com.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import com.github.archtiger.bytebean.extensions.support.BeanNamingUtil;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 复制计划骨架：收敛「就地写」与「Record 重建」两种写入策略共用的配对与执行逻辑，
 * 供四个模型解析器复用，避免各解析器重复实现配对代码（设计规范第 4 节）。
 * <p>
 * 本类只负责写入骨架与来源 getter 配对，不参与模型判定。
 * 解析产出的执行计划不可变，热路径零反射。
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
public final class CopyPlanBuilder {

    private CopyPlanBuilder() {
        // 静态骨架入口，不允许实例化。
    }

    // ------------------------------------------------------------------------
    // 就地写公共骨架
    // ------------------------------------------------------------------------

    /**
     * 就地写计划构建的公共骨架：以目标 setter 列表为主序，在来源侧配对 getter，
     * 做名称与类型匹配、换取 MethodAccessors 索引，产出 {@link CopyAction} 数组。
     * <p>
     * 写入语义：来源值非 null 才覆盖目标（保持「null 不覆盖」契约）。
     *
     * @param key             复制键
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param <O>             来源类型
     * @param <T>             目标类型
     * @return 就地写复制函数，内部捕获已构建的 {@link CopyAction} 计划，避免热路径重复解析
     */
    public static <O, T> CopyFunction<O, T> buildInPlaceCopier(
            CopyKey key,
            Map<String, Method> originGetterMap) {

        final Class<?> originClass = key.originClass();
        final Class<?> targetClass = key.targetClass();
        final MethodAccessors originMethodAccessors = Objects.requireNonNull(MethodAccessors.of(originClass)).value();
        final MethodAccessors targetMethodAccessors = Objects.requireNonNull(MethodAccessors.of(targetClass)).value();
        final Map<String, Method> targetSetterMap = BeanNamingUtil.setterMap(targetClass);

        final List<CopyAction> actions = new ArrayList<>();
        targetSetterMap.forEach((setterName, setterMethod) -> {
            final Class<?> setterParamType = setterMethod.getParameterTypes()[0];
            final String fieldName = BeanNamingUtil.fieldNameOfSetter(setterName);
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

            actions.add(new CopyAction(originGetterIndex, targetSetterIndex, null));
        });

        final CopyAction[] plan = actions.toArray(new CopyAction[0]);
        return (origin, target) -> {
            // 热路径：只按计划循环，来源值非 null 才覆盖目标。
            for (CopyAction action : plan) {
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
     * @param key             复制键
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param <O>             来源类型
     * @param <T>             目标类型
     * @return 重建执行函数（每次返回新 Record 实例）
     * @throws IllegalStateException 规范构造器索引缺失时抛出，不做静默降级
     */
    public static <O, T> CopyFunction<O, T> buildRecordRebuildCopier(
            CopyKey key,
            Map<String, Method> originGetterMap) {

        final Class<?> originClass = key.originClass();
        final Class<?> targetClass = key.targetClass();
        final MethodAccessors originMethodAccessors = Objects.requireNonNull(MethodAccessors.of(originClass)).value();

        // 以目标 Record 组件列表为主序驱动配对：组件位 → 来源 getter 索引，缺失记 INVALID_INDEX。
        final RecordComponent[] recordComponents = targetClass.getRecordComponents();
        final int componentCount = recordComponents.length;
        final int[] getterIndexArray = new int[componentCount];
        final Class<?>[] componentTypes = new Class<?>[componentCount];
        for (int i = 0; i < componentCount; i++) {
            final RecordComponent component = recordComponents[i];
            componentTypes[i] = component.getType();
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
            @SuppressWarnings("unchecked") final T rebuilt = (T) constructorAccessors.newInstance(canonicalConstructorIndex, args);
            return rebuilt;
        };
    }

    // ------------------------------------------------------------------------
    // 来源侧 getter 配对
    // ------------------------------------------------------------------------

    /**
     * 在来源 getterMap 中查找字段对应的 getter 方法，双查策略：
     * 先按 fieldName 查（覆盖 Record 来源的分量同名访问器），
     * 查不到再按 get/is 前缀名查（覆盖 Bean 来源的 JavaBean getter）。
     * <p>
     * 双查是必要的：解析器已按来源类型选好不同的 key 视图（Bean 走 get/is 前缀、
     * Record 走分量同名），但目标侧名称不携带来源类型信息，因此两种 key 都必须尝试。
     * 本方法仅在解析阶段执行，热路径无成本。
     *
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param fieldName       字段名（来自目标 setter 或 Record 组件名）
     * @param fieldType       字段类型（来自目标 setter 参数或 Record 组件类型）
     * @return 匹配的 getter Method，找不到返回 null
     */
    static Method lookupGetter(Map<String, Method> originGetterMap, String fieldName, Class<?> fieldType) {
        final Method directHit = originGetterMap.get(fieldName);
        if (directHit != null) {
            return directHit;
        }
        final String getterName = BeanNamingUtil.getterNameOf(fieldName, fieldType);
        return originGetterMap.get(getterName);
    }

    // ------------------------------------------------------------------------
    // Converter 查表（converter 路径，设计规范 Converter第 3 节）
    // ------------------------------------------------------------------------

    /**
     * 在 Registry entries 中查找匹配字段的 converter，双查优先级：
     * 先查字段级精确匹配（fieldName + fromType + toType），再查通用匹配（fromType + toType，fieldName = null）。
     * <p>
     * 仅在 ConverterRegistry 非空时调用，每次 converter 重载入口的配对阶段都会遍历 N（setter/组件数）× M（entries 数），
     * 但 converter 场景（翻译、Excel）调用频率通常不高，成本可接受。
     *
     * @param registry  converter Registry，非 null 且 entries 非空（调用方已校验）
     * @param fieldName 目标字段名（来自 setter 或 Record 组件）
     * @param fromType  来源类型（getter 返回类型）
     * @param toType    目标类型（setter 参数类型或 Record 组件类型）
     * @return 匹配的 converter，找不到返回 null
     */
    static Converter<?, ?> lookupConverter(ConverterRegistry registry, String fieldName, Class<?> fromType, Class<?> toType) {
        Converter<?, ?> genericHit = null;
        for (ConverterRegistry.Entry entry : registry.entries()) {
            if (!entry.fromType().equals(fromType) || !entry.toType().equals(toType)) {
                continue;
            }
            if (fieldName.equals(entry.fieldName())) {
                // 字段级精确匹配，立即返回。
                return entry.converter();
            }
            // 记录通用匹配，后续若无字段级命中则返回。
            if (entry.fieldName() == null && genericHit == null) {
                genericHit = entry.converter();
            }
        }
        return genericHit;
    }

    // ------------------------------------------------------------------------
    // 带 Converter 的就地写骨架（converter 路径）
    // ------------------------------------------------------------------------

    /**
     * 带 ConverterRegistry 的就地写计划构建：在严格匹配路径基础上，
     * 类型不匹配时尝试用 converter 救回，严格匹配时可被 converter 覆盖。
     * <p>
     * 与 {@link #buildInPlaceCopier(CopyKey, Map)}（缓存路径）的配对逻辑差异：
     * 严格匹配无 converter 时生成 CopyAction(converter=null)，lambda 中 converter 判断为 false 直接跳过，
     * 与缓存路径行为一致，零额外开销。
     *
     * @param registry        ConverterRegistry，非 null 且 entries 非空
     * @param key             复制键
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param <O>             来源类型
     * @param <T>             目标类型
     * @return 就地写复制函数
     */
    public static <O, T> CopyFunction<O, T> buildInPlaceCopier(
            ConverterRegistry registry,
            CopyKey key,
            Map<String, Method> originGetterMap) {

        final Class<?> originClass = key.originClass();
        final Class<?> targetClass = key.targetClass();
        final MethodAccessors originMethodAccessors = Objects.requireNonNull(MethodAccessors.of(originClass)).value();
        final MethodAccessors targetMethodAccessors = Objects.requireNonNull(MethodAccessors.of(targetClass)).value();
        final Map<String, Method> targetSetterMap = BeanNamingUtil.setterMap(targetClass);

        final List<CopyAction> actions = new ArrayList<>();
        targetSetterMap.forEach((setterName, setterMethod) -> {
            final Class<?> setterParamType = setterMethod.getParameterTypes()[0];
            final String fieldName = BeanNamingUtil.fieldNameOfSetter(setterName);
            final Method getterMethod = lookupGetter(originGetterMap, fieldName, setterParamType);
            if (getterMethod == null) {
                // 来源没有对应 getter：跳过该属性。
                return;
            }

            final Class<?> getterReturnType = getterMethod.getReturnType();
            final boolean strictMatched = getterReturnType.equals(setterParamType);
            final Converter<?, ?> converter = lookupConverter(registry, fieldName, getterReturnType, setterParamType);

            if (converter == null && !strictMatched) {
                // 类型不匹配且无 converter 可救：跳过。
                return;
            }

            final String getterName = getterMethod.getName();
            final int originGetterIndex = originMethodAccessors.getMethodIndex(getterName);
            if (originGetterIndex == ExceptionCode.INVALID_INDEX) {
                return;
            }

            final int targetSetterIndex = targetMethodAccessors.getMethodIndex(setterName, setterParamType);
            if (targetSetterIndex == ExceptionCode.INVALID_INDEX) {
                return;
            }

            actions.add(new CopyAction(originGetterIndex, targetSetterIndex, converter));
        });

        final CopyAction[] plan = actions.toArray(new CopyAction[0]);
        return (origin, target) -> {
            for (CopyAction action : plan) {
                final Object getterValue = originMethodAccessors.invoke(action.originGetterIndex(), origin);
                if (getterValue == null) continue;
                // converter 调用：严格匹配无 converter 的字段，action.converter() == null，跳过判断直接复用 getterValue。
                final Converter<?, ?> converter = action.converter();
                final Object value = converter != null
                        ? convertUnchecked(converter, getterValue)
                        : getterValue;
                targetMethodAccessors.invoke1(action.targetSetterIndex(), target, value);
            }
            return target;
        };
    }

    // ------------------------------------------------------------------------
    // 带 Converter 的重建骨架（converter 路径）
    // ------------------------------------------------------------------------

    /**
     * 带 ConverterRegistry 的重建计划构建：与就地写同理，类型不匹配时 converter 可救回，
     * 严格匹配时 converter 可覆盖。重建路径额外维护 converter 数组（与组件位一一对应）。
     *
     * @param registry        ConverterRegistry，非 null 且 entries 非空
     * @param key             复制键
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param <O>             来源类型
     * @param <T>             目标类型
     * @return 重建执行函数（每次返回新 Record 实例）
     * @throws IllegalStateException 规范构造器索引缺失时抛出
     */
    @SuppressWarnings("unchecked")
    public static <O, T> CopyFunction<O, T> buildRecordRebuildCopier(
            ConverterRegistry registry,
            CopyKey key,
            Map<String, Method> originGetterMap) {

        final Class<?> originClass = key.originClass();
        final Class<?> targetClass = key.targetClass();
        final MethodAccessors originMethodAccessors = Objects.requireNonNull(MethodAccessors.of(originClass)).value();

        final RecordComponent[] recordComponents = targetClass.getRecordComponents();
        final int componentCount = recordComponents.length;
        final int[] getterIndexArray = new int[componentCount];
        final Class<?>[] componentTypes = new Class<?>[componentCount];
        final Converter<?, ?>[] converterArray = new Converter[componentCount];

        for (int i = 0; i < componentCount; i++) {
            final RecordComponent component = recordComponents[i];
            componentTypes[i] = component.getType();
            final Method getterMethod = lookupGetter(originGetterMap, component.getName(), component.getType());

            if (getterMethod == null) {
                // 来源没有 getter：该组件位置 INVALID_INDEX，执行期传 null。
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            final Class<?> getterReturnType = getterMethod.getReturnType();
            final boolean strictMatched = getterReturnType.equals(component.getType());
            final Converter<?, ?> converter = lookupConverter(registry, component.getName(), getterReturnType, component.getType());

            if (converter == null && !strictMatched) {
                // 类型不匹配且无 converter 可救：INVALID_INDEX，执行期传 null。
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            final int getterIndex = originMethodAccessors.getMethodIndex(getterMethod.getName());
            if (getterIndex == ExceptionCode.INVALID_INDEX) {
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            getterIndexArray[i] = getterIndex;
            converterArray[i] = converter;
        }

        final ConstructorAccessors constructorAccessors = Objects.requireNonNull(ConstructorAccessors.of(targetClass)).value();
        final int canonicalConstructorIndex = constructorAccessors.getConstructorIndex(componentTypes);
        if (canonicalConstructorIndex == ExceptionCode.INVALID_INDEX) {
            throw new IllegalStateException("Canonical constructor not found for record: " + targetClass.getName());
        }

        return (origin, target) -> {
            final Object[] args = new Object[componentCount];
            for (int i = 0; i < componentCount; i++) {
                final int getterIndex = getterIndexArray[i];
                if (getterIndex == ExceptionCode.INVALID_INDEX) {
                    args[i] = null;
                    continue;
                }
                final Object rawValue = originMethodAccessors.invoke(getterIndex, origin);
                // Record 重建路径：getter 返回 null 时 converter 仍然可以处理（比如 null → 默认值填充）。
                final Converter<?, ?> converter = converterArray[i];
                args[i] = converter != null
                        ? convertUnchecked(converter, rawValue)
                        : rawValue;
            }
            @SuppressWarnings("unchecked") final T rebuilt = (T) constructorAccessors.newInstance(canonicalConstructorIndex, args);
            return rebuilt;
        };
    }

    /**
     * 无检查的 converter 调用：绕过 Converter 的双通配符 capture 编译限制，
     * 直接调用 convert(Object) → Object。语义安全——Registry 注册时已校验 fromType/toType，
     * converter 实现内部自行处理类型转换逻辑。
     *
     * @param converter 转换函数，非 null
     * @param from      来源值（可能为 null，重建路径 converter 可处理 null 输入）
     * @return 转换后的值
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object convertUnchecked(Converter<?, ?> converter, Object from) {
        return ((Converter) converter).convert(from);
    }
}
