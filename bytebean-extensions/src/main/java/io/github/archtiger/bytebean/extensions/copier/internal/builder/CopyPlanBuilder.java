package io.github.archtiger.bytebean.extensions.copier.internal.builder;

import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.extensions.copier.Converter;
import io.github.archtiger.bytebean.extensions.copier.ConverterKey;
import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;
import io.github.archtiger.bytebean.extensions.copier.internal.model.CopyAction;
import io.github.archtiger.bytebean.extensions.copier.internal.model.CopyFunction;
import io.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import io.github.archtiger.bytebean.extensions.support.BeanNamingUtil;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 复制计划骨架：收敛「就地写」与「Record 重建」两种写入策略共用的配对与执行逻辑，
 * 供四个模型解析器复用，避免各解析器重复实现配对代码（设计规范第 4 节）。
 * <p>
 * 设计说明（统一入口 vs converter 分离）：
 * 本类只负责写入骨架与来源 getter 配对，不参与模型判定。
 * 配对逻辑采用<b>宽松配对</b>：只要 getter 存在 + 两侧索引有效就收入执行计划，
 * 不预先判断类型是否匹配或有没有 converter 可救——这些决策下沉到执行期，
 * 由 lambda 接收的 {@link ConverterRegistry} 参数即时决定。
 * <p>
 * 这样做的关键收益：同一对 {@code (originClass, targetClass)} 只需要解析一次配对，
 * 产出的 {@link CopyFunction} 可同时服务「有 registry」和「无 registry」两种调用，
 * 彻底消灭 converter 路径绕开缓存重复计算配对的开销。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
public final class CopyPlanBuilder {

    private CopyPlanBuilder() {
        // 静态骨架入口，不允许实例化。
    }

    // ------------------------------------------------------------------------
    // 就地写骨架（统一入口）
    // ------------------------------------------------------------------------

    /**
     * 就地写计划构建的统一入口：以目标 setter 列表为主序，宽松配对来源 getter，
     * 产出包含 getter/setter 索引 + 类型元数据的 {@link CopyAction} 数组。
     * <p>
     * 宽松配对语义：getter 存在且两侧索引有效就收入计划，不判断类型是否匹配。
     * 严格匹配 vs converter 救回 vs 跳过的决策完全由执行期传入的 registry 决定：
     * <ul>
     *   <li>{@code registry == null}：严格匹配的 action 才写入，类型 mismatch 跳过（与旧缓存路径语义一致）；</li>
     *   <li>{@code registry != null}：类型 mismatch 但 converter 能救则转换写入；严格匹配也可被 converter 覆盖；
     *       类型 mismatch 且无 converter 跳过。</li>
     * </ul>
     * 写入语义：来源值非 null 才覆盖目标（保持「null 不覆盖」契约）。
     *
     * @param key             复制键
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param <O>             来源类型
     * @param <T>             目标类型
     * @return 就地写复制函数（三参数：origin, target, registry）
     */
    public static <O, T> CopyFunction<O, T> buildInPlaceCopier(
            CopyKey key,
            Map<String, Method> originGetterMap) {

        final Class<?> originClass = key.originClass();
        final Class<?> targetClass = key.targetClass();
        final Holder<MethodAccessors> originHolder = MethodAccessors.of(originClass);
        final Holder<MethodAccessors> targetHolder = MethodAccessors.of(targetClass);
        if (originHolder.isEmpty() || targetHolder.isEmpty()) {
            // 任一侧无可访问方法时不可能形成 getter/setter 配对，返回空计划。
            return (origin, target, registry) -> target;
        }
        final MethodAccessors originMethodAccessors = originHolder.value();
        final MethodAccessors targetMethodAccessors = targetHolder.value();
        final Map<String, Method> targetSetterMap = BeanNamingUtil.setterMap(targetClass);

        final List<CopyAction> actions = new ArrayList<>();
        targetSetterMap.forEach((setterName, setterMethod) -> {
            final Class<?> setterParamType = setterMethod.getParameterTypes()[0];
            final String fieldName = BeanNamingUtil.fieldNameOfSetter(setterName);
            final Method getterMethod = lookupGetter(originGetterMap, fieldName);
            if (getterMethod == null) {
                // 来源没有对应 getter：跳过该属性，目标保持原值。
                return;
            }

            final int originGetterIndex = originMethodAccessors.indexOfMethod(getterMethod);
            if (originGetterIndex == ExceptionCode.INVALID_INDEX) {
                // 视图方法不在访问器索引中时保守跳过。
                return;
            }

            final int targetSetterIndex = targetMethodAccessors.indexOfMethod(setterMethod);
            if (targetSetterIndex == ExceptionCode.INVALID_INDEX) {
                return;
            }

            // 宽松配对：不管类型是否匹配，都收入计划；类型化入口在构建期一并固化。
            actions.add(new CopyAction(originGetterIndex, targetSetterIndex,
                    getterMethod.getReturnType(), setterParamType,
                    typedCodeOf(getterMethod.getReturnType(), setterParamType)));
        });

        final CopyAction[] plan = actions.toArray(new CopyAction[0]);

        return (origin, target, registry) -> {
            // ── 快路径：registry == null ──────────────────────────────
            // 宽松配对中可能包含类型 mismatch 的 action，此处先筛选掉，
            // 只对严格匹配的字段执行写入——语义与旧缓存路径完全一致。
            if (registry == null) {
                for (CopyAction action : plan) {
                    // ① 基本类型且两侧类型相同：走构建期固化的类型化定长入口，不做装箱。
                    if (action.typedCode() != CopyAction.TYPE_OBJECT) {
                        copyPrimitive(originMethodAccessors, targetMethodAccessors, action, origin, target);
                        continue;
                    }
                    // ② 跳过类型 mismatch：宽松配对阶段全收，快路径只处理严格匹配。
                    if (!action.getterReturnType().equals(action.setterParamType())) continue;
                    // ③ 按索引调用来源 getter 取值。
                    final Object getterValue = originMethodAccessors.invoke(action.originGetterIndex(), origin);
                    // ④ 来源值非 null 才覆盖目标（null 不覆盖契约）。
                    if (getterValue != null) {
                        targetMethodAccessors.invoke1(action.targetSetterIndex(), target, getterValue);
                    }
                }
                // 就地写：返回原 target 引用。
                return target;
            }

            // ── converter 路径：registry != null ──────────────────────
            // 宽松配对中可能包含类型 mismatch 的 action，
            // 执行期先查表看 converter 能否救回；有 converter 则转换写入，
            // 无 converter 但严格匹配也直接写入；都不满足则跳过。
            for (CopyAction action : plan) {
                // ① 按索引调用来源 getter 取值。
                final Object getterValue = originMethodAccessors.invoke(action.originGetterIndex(), origin);
                // ② getter 返回 null → 跳过（就地写路径保持 null 不覆盖契约）。
                if (getterValue == null) continue;

                // ③ 用 action 携带的类型元数据组装 ConverterKey，查 registry。
                //    Registry.lookup 内部就是 HashMap.get，O(1)。
                final Converter<?, ?> converter = registry.lookup(
                        new ConverterKey(action.getterReturnType(), action.setterParamType()));

                if (converter != null) {
                    // ④a 有 converter：转换后写入。converter 可覆盖严格匹配字段、可救回类型 mismatch。
                    //    converter 返回 null → 跳过 setter（converter 明确表示不处理，保持 null 不覆盖契约）。
                    final Object convertedValue = convertUnchecked(converter, getterValue);
                    if (convertedValue != null) {
                        targetMethodAccessors.invoke1(action.targetSetterIndex(), target, convertedValue);
                    }
                } else if (action.getterReturnType().equals(action.setterParamType())) {
                    // ④b 无 converter 但严格匹配：直接写入，零类型转换开销。
                    targetMethodAccessors.invoke1(action.targetSetterIndex(), target, getterValue);
                }
                // ④c 无 converter 且类型 mismatch：跳过，目标保持原值。
            }
            return target;
        };
    }

    // ------------------------------------------------------------------------
    // Record 重建骨架（统一入口）
    // ------------------------------------------------------------------------

    /**
     * Record 重建计划构建的统一入口：以目标 Record 组件列表为主序，宽松配对来源 getter，
     * 产出 getter 索引 + 目标组件类型元数据。
     * <p>
     * 与就地写同理，宽松配对：getter 存在且索引有效就记录，不判断类型是否匹配。
     * 类型 mismatch 但有 converter 可救的场景由执行期 registry 参数动态决定。
     * 写入语义：按组件位组装参数，来源缺失位传 null。
     *
     * @param key             复制键
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param <O>             来源类型
     * @param <T>             目标类型
     * @return 重建执行函数（三参数：origin, target, registry）
     * @throws IllegalStateException 规范构造器索引缺失时抛出，不做静默降级
     */
    public static <O, T> CopyFunction<O, T> buildRecordRebuildCopier(
            CopyKey key,
            Map<String, Method> originGetterMap) {

        final Class<?> originClass = key.originClass();
        final Class<?> targetClass = key.targetClass();
        final Holder<MethodAccessors> originHolder = MethodAccessors.of(originClass);
        // 来源无方法时所有分量按缺失处理，保持重建时 null / 拆箱语义。
        final MethodAccessors originMethodAccessors = originHolder.isEmpty() ? null : originHolder.value();

        final RecordComponent[] recordComponents = targetClass.getRecordComponents();
        final int componentCount = recordComponents.length;
        final int[] getterIndexArray = new int[componentCount];
        final Class<?>[] componentTypes = new Class<?>[componentCount];
        final Class<?>[] getterReturnTypeArray = new Class<?>[componentCount];
        for (int i = 0; i < componentCount; i++) {
            final RecordComponent component = recordComponents[i];
            componentTypes[i] = component.getType();
            final Method getterMethod = lookupGetter(originGetterMap, component.getName());
            if (originMethodAccessors == null || getterMethod == null) {
                // 来源缺失：INVALID_INDEX，执行期传 null。
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            // 宽松配对：不判断类型匹配，按 Method 精确查索引。
            final int getterIndex = originMethodAccessors.indexOfMethod(getterMethod);
            if (getterIndex == ExceptionCode.INVALID_INDEX) {
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            getterIndexArray[i] = getterIndex;
            getterReturnTypeArray[i] = getterMethod.getReturnType();
        }

        final Holder<ConstructorAccessors> constructorHolder = ConstructorAccessors.of(targetClass);
        if (constructorHolder.isEmpty()) {
            throw new IllegalStateException("No accessible constructor for record: " + targetClass.getName());
        }
        final ConstructorAccessors constructorAccessors = constructorHolder.value();
        final int canonicalConstructorIndex = constructorAccessors.indexOfParams(componentTypes);
        if (canonicalConstructorIndex == ExceptionCode.INVALID_INDEX) {
            throw new IllegalStateException("Canonical constructor not found for record: " + targetClass.getName());
        }

        return (origin, target, registry) -> {
            // 预分配参数数组：长度 = Record 组件数，执行期逐位填充。
            final Object[] args = new Object[componentCount];

            // ── 快路径：registry == null ──────────────────────────────
            // 逐组件按 getterIndexArray 取值。
            // 来源缺失位（INVALID_INDEX）和类型 mismatch 位均传 null。
            if (registry == null) {
                for (int i = 0; i < componentCount; i++) {
                    // ① 来源缺失（构建阶段找不到 getter）→ 传 null。
                    final int getterIndex = getterIndexArray[i];
                    if (getterIndex == ExceptionCode.INVALID_INDEX) {
                        args[i] = null;
                        // ② 严格匹配才 invoke 取值。宽松配对阶段全收，快路径只处理严格匹配。
                    } else if (getterReturnTypeArray[i].equals(componentTypes[i])) {
                        args[i] = originMethodAccessors.invoke(getterIndex, origin);
                        // ③ 类型 mismatch → 传 null（与就地写跳过目标保持原值等价）。
                    } else {
                        args[i] = null;
                    }
                }
                // ④ 用规范构造器重建新 Record 实例并返回。
                @SuppressWarnings("unchecked") final T rebuilt = (T) constructorAccessors.newInstance(canonicalConstructorIndex, args);
                return rebuilt;
            }

            // ── converter 路径：registry != null ──────────────────────
            // 与就地写 converter 路径同逻辑，但重建场景有两个差异：
            //   1. getter 返回 null 时 converter 仍被调用（重建无 target 实例可保持原值，
            //      converter 可做 null → 默认值填充）；
            //   2. 最终用规范构造器重建，非 setter 就地写。
            for (int i = 0; i < componentCount; i++) {
                // ① 来源缺失（构建阶段找不到 getter）→ 传 null，跳过后续查表。
                final int getterIndex = getterIndexArray[i];
                if (getterIndex == ExceptionCode.INVALID_INDEX) {
                    args[i] = null;
                    continue;
                }

                // ② 按索引调用来源 getter 取值（注意：重建路径即使 getter 返回 null 也不跳过，
                //    converter 有机会把 null 转成默认值）。
                final Object rawValue = originMethodAccessors.invoke(getterIndex, origin);

                // ③ 组装 ConverterKey 查 registry。
                final Converter<?, ?> converter = registry.lookup(
                        new ConverterKey(getterReturnTypeArray[i], componentTypes[i]));

                if (converter != null) {
                    // ④a 有 converter：转换后赋值。converter 可覆盖严格匹配、可救回类型 mismatch、可处理 null 输入。
                    args[i] = convertUnchecked(converter, rawValue);
                } else if (getterReturnTypeArray[i].equals(componentTypes[i])) {
                    // ④b 无 converter 但严格匹配：直接赋值，零类型转换开销。
                    args[i] = rawValue;
                } else {
                    // ④c 无 converter 且类型 mismatch：传 null。
                    args[i] = null;
                }
            }

            // ⑤ 用规范构造器重建新 Record 实例并返回。
            @SuppressWarnings("unchecked") final T rebuilt = (T) constructorAccessors.newInstance(canonicalConstructorIndex, args);
            return rebuilt;
        };
    }

    // ------------------------------------------------------------------------
    // 类型化入口（构建期固化，执行期无查找）
    // ------------------------------------------------------------------------

    /**
     * 按两侧类型计算入口类型码：仅当 getter 返回类型与 setter 参数类型完全相同且为基本类型时返回对应类型码。
     *
     * @param getterReturnType getter 返回类型
     * @param setterParamType  setter 参数类型
     * @return {@link CopyAction#TYPE_OBJECT} 或对应基本类型码
     */
    private static int typedCodeOf(Class<?> getterReturnType, Class<?> setterParamType) {
        if (getterReturnType != setterParamType || !getterReturnType.isPrimitive()) {
            return CopyAction.TYPE_OBJECT;
        }
        if (getterReturnType == int.class) {
            return CopyAction.TYPE_INT;
        }
        if (getterReturnType == long.class) {
            return CopyAction.TYPE_LONG;
        }
        if (getterReturnType == float.class) {
            return CopyAction.TYPE_FLOAT;
        }
        if (getterReturnType == double.class) {
            return CopyAction.TYPE_DOUBLE;
        }
        if (getterReturnType == boolean.class) {
            return CopyAction.TYPE_BOOLEAN;
        }
        if (getterReturnType == byte.class) {
            return CopyAction.TYPE_BYTE;
        }
        if (getterReturnType == short.class) {
            return CopyAction.TYPE_SHORT;
        }
        if (getterReturnType == char.class) {
            return CopyAction.TYPE_CHAR;
        }
        // void 不可作为属性类型，落到此处按 Object 路径保守处理。
        return CopyAction.TYPE_OBJECT;
    }

    /**
     * 基本类型属性的类型化取值与写入：跳过装箱，语义与 Object 路径一致。
     *
     * @param originAccessors 来源方法访问器
     * @param targetAccessors 目标方法访问器
     * @param action          复制动作，typedCode 非 {@link CopyAction#TYPE_OBJECT}
     * @param origin          来源对象
     * @param target          目标对象
     */
    private static void copyPrimitive(MethodAccessors originAccessors, MethodAccessors targetAccessors,
                                      CopyAction action, Object origin, Object target) {
        final int getterIndex = action.originGetterIndex();
        final int setterIndex = action.targetSetterIndex();
        switch (action.typedCode()) {
            case CopyAction.TYPE_INT ->
                    targetAccessors.invokeInt1(setterIndex, target, originAccessors.intInvoke(getterIndex, origin));
            case CopyAction.TYPE_LONG ->
                    targetAccessors.invokeLong1(setterIndex, target, originAccessors.longInvoke(getterIndex, origin));
            case CopyAction.TYPE_FLOAT ->
                    targetAccessors.invokeFloat1(setterIndex, target, originAccessors.floatInvoke(getterIndex, origin));
            case CopyAction.TYPE_DOUBLE ->
                    targetAccessors.invokeDouble1(setterIndex, target, originAccessors.doubleInvoke(getterIndex, origin));
            case CopyAction.TYPE_BOOLEAN ->
                    targetAccessors.invokeBoolean1(setterIndex, target, originAccessors.booleanInvoke(getterIndex, origin));
            case CopyAction.TYPE_BYTE ->
                    targetAccessors.invokeByte1(setterIndex, target, originAccessors.byteInvoke(getterIndex, origin));
            case CopyAction.TYPE_SHORT ->
                    targetAccessors.invokeShort1(setterIndex, target, originAccessors.shortInvoke(getterIndex, origin));
            case CopyAction.TYPE_CHAR ->
                    targetAccessors.invokeChar1(setterIndex, target, originAccessors.charInvoke(getterIndex, origin));
            default -> throw new IllegalStateException("Unexpected typed code: " + action.typedCode());
        }
    }

    // ------------------------------------------------------------------------
    // 来源侧 getter 配对
    // ------------------------------------------------------------------------

    /**
     * 在来源 getterMap 中查找字段对应的 getter 方法，按「裸字段名 → isXxx → getXxx」顺序查找。
     * <p>
     * 裸字段名用于命中 Record 来源的分量同名访问器；is/get 两个候选用于兼容 Bean 来源的
     * 两种布尔 getter 写法。`is` 优先、`get` 兜底：同一属性两种 getter 并存时固定选 `is`，
     * 与目标类型无关（设计规范 5.2）。本方法仅在解析阶段执行，热路径无成本。
     *
     * @param originGetterMap 来源侧 getter/分量访问器的 name→Method 映射
     * @param fieldName       字段名（来自目标 setter 或 Record 组件名）
     * @return 匹配的 getter Method，找不到返回 null
     */
    static Method lookupGetter(Map<String, Method> originGetterMap, String fieldName) {
        final Method directHit = originGetterMap.get(fieldName);
        if (directHit != null) {
            return directHit;
        }
        final Method isGetter = originGetterMap.get(BeanNamingUtil.isGetterNameOf(fieldName));
        if (isGetter != null) {
            return isGetter;
        }
        return originGetterMap.get(BeanNamingUtil.getterNameOf(fieldName));
    }

    // ------------------------------------------------------------------------
    // Converter 调用辅助（执行期用）
    // ------------------------------------------------------------------------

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
