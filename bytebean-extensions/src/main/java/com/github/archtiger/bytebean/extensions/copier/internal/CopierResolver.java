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
 * 复制计划解析器：按「解析 → 计划 → 执行」两段式（设计规范第 4 节）为类型对产出复制函数。
 * <p>
 * 相比重构前四段近似重复的 createXxxCopier，这里收敛为「一个解析入口 + 两个写入策略」：
 * <ul>
 *   <li>目标非 Record → setter 就地写（{@link #resolveInPlace}）；</li>
 *   <li>目标为 Record → 规范构造器重建（{@link #resolveRecordRebuild}）。</li>
 * </ul>
 * 来源侧差异（bean 走 get/is 前缀、record 走同名分量访问器）作为参数化维度并入配对逻辑。
 * 解析仅在每个类型对首次调用时执行，产出不可变执行计划；热路径零反射、零名称计算。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @author ZIJIDELU
 */
public final class CopierResolver {

    private CopierResolver() {
        // 静态解析入口，不允许实例化。
    }

    /**
     * 为来源/目标类型对解析复制函数。
     *
     * @param identifier 复制器标识（来源类 + 目标类）
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 可复用的复制函数（就地写返回原 target，重建返回新 Record 实例）
     * @throws IllegalStateException 目标 Record 的规范构造器在 core 索引中缺失时抛出
     */
    public static <O, T> BiFunction<O, T, T> resolve(BeanCopierIdentifier identifier) {
        if (identifier.targetClass().isRecord()) {
            return resolveRecordRebuild(identifier);
        }
        return resolveInPlace(identifier);
    }

    /**
     * 就地写策略：以目标 setter 列表为主序驱动配对（设计规范第 3 节）。
     * <p>
     * 产出 {@code BeanCopyAction[]} 计划；执行时来源值非 null 才调用目标 setter，
     * 保持「null 不覆盖」契约（bean→bean 与 record→bean 共用本策略）。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 就地写复制函数
     */
    private static <O, T> BiFunction<O, T, T> resolveInPlace(BeanCopierIdentifier identifier) {
        final Class<?> originClass = identifier.originClass();
        final Class<?> targetClass = identifier.targetClass();
        final MethodAccessors originMethodAccessors = Objects.requireNonNull(MethodAccessors.of(originClass)).value();
        final MethodAccessors targetMethodAccessors = Objects.requireNonNull(MethodAccessors.of(targetClass)).value();

        // 来源是 Record 时分量访问器与分量同名（无 get/is 前缀），否则按 JavaBean getter 视图配对。
        final boolean originIsRecord = originClass.isRecord();
        final Map<String, Method> originGetterMap = originIsRecord
                ? BeanNamingUtil.noArgAccessorMap(originClass)
                : BeanNamingUtil.getterMap(originClass);
        final Map<String, Method> targetSetterMap = BeanNamingUtil.setterMap(targetClass);

        final List<BeanCopyAction> actions = new ArrayList<>();
        targetSetterMap.forEach((setterName, setterMethod) -> {
            final Class<?> setterParamType = setterMethod.getParameterTypes()[0];
            final String fieldName = BeanNamingUtil.fieldNameOfSetter(setterName);
            // Record 来源直接用字段名取分量访问器；Bean 来源按返回类型推导 get/is 方法名。
            final String getterName = originIsRecord
                    ? fieldName
                    : BeanNamingUtil.getterNameOf(fieldName, setterParamType);
            final Method getterMethod = originGetterMap.get(getterName);
            if (getterMethod == null) {
                // 来源没有对应 getter：跳过该属性，目标保持原值。
                return;
            }
            if (!getterMethod.getReturnType().equals(setterParamType)) {
                // 严格类型匹配：不做拆装箱与隐式转换（设计规范 5.3）。
                return;
            }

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

    /**
     * 重建策略：目标为 Record 时以其规范构造器重建新实例（设计规范第 6 节）。
     * <p>
     * 改动说明：重构前用「参数最多的 public 构造器」启发式猜测，会被 Record 的额外大参数
     * 构造器干扰；现改为 {@code getRecordComponents()} 精确推导组件类型序列，
     * 按该序列查询规范构造器索引。target 参数仅作类型参照，不参与取值。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 重建复制函数（每次返回新 Record 实例）
     * @throws IllegalStateException 规范构造器索引缺失时抛出，不做静默降级
     */
    private static <O, T> BiFunction<O, T, T> resolveRecordRebuild(BeanCopierIdentifier identifier) {
        final Class<?> originClass = identifier.originClass();
        final Class<?> targetClass = identifier.targetClass();
        final MethodAccessors originMethodAccessors = Objects.requireNonNull(MethodAccessors.of(originClass)).value();

        // 来源侧视图选择与就地写一致：record 走同名分量访问器，bean 走 get/is。
        final boolean originIsRecord = originClass.isRecord();
        final Map<String, Method> originGetterMap = originIsRecord
                ? BeanNamingUtil.noArgAccessorMap(originClass)
                : BeanNamingUtil.getterMap(originClass);

        // 以目标 Record 组件列表为主序驱动配对：组件位 -> 来源 getter 索引，缺失记 INVALID_INDEX。
        final RecordComponent[] recordComponents = targetClass.getRecordComponents();
        final int componentCount = recordComponents.length;
        final int[] getterIndexArray = new int[componentCount];
        final Class<?>[] componentTypes = new Class<?>[componentCount];
        for (int i = 0; i < componentCount; i++) {
            final RecordComponent component = recordComponents[i];
            componentTypes[i] = component.getType();
            final String getterName = originIsRecord
                    ? component.getName()
                    : BeanNamingUtil.getterNameOf(component.getName(), component.getType());
            final Method getterMethod = originGetterMap.get(getterName);
            if (getterMethod == null || !getterMethod.getReturnType().equals(component.getType())) {
                // 来源缺失或类型不匹配：执行期以 null 填充该组件（不做部分字段合并）。
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }
            getterIndexArray[i] = originMethodAccessors.getMethodIndex(getterName);
        }

        // 规范构造器 = 组件类型序列的构造器；索引缺失属异常状态，直接抛出（设计规范 6）。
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

}
