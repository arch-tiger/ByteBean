package com.github.archtiger.bytebean.extensions;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.archtiger.bytebean.core.ConstructorInvokerFactory;
import com.github.archtiger.bytebean.core.MethodInvokerFactory;
import com.github.archtiger.bytebean.core.support.constant.ExceptionCode;
import com.github.archtiger.bytebean.extensions.utils.ByteBeanCopierUtil;
import com.github.archtiger.bytebean.extensions.model.BeanCopierIdentifier;
import com.github.archtiger.bytebean.extensions.model.BeanCopyAction;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Bean/Record复制器，提供高性能的对象属性复制功能。
 * <p>
 * 该类支持多种复制场景：
 * <ul>
 *   <li>Bean -> Bean：通过getter/setter复制属性，null值不覆盖目标值</li>
 *   <li>Record -> Bean：通过getter/setter复制，null值不覆盖</li>
 *   <li>Bean -> Record：创建新的Record实例，以来源对象为准重建参数</li>
 *   <li>Record -> Record：创建新的Record实例，以来源对象为准重建参数</li>
 * </ul>
 * <p>
 * <b>特点：</b>
 * <ul>
 *   <li>使用 Caffeine 缓存复制函数</li>
 *   <li>基于MethodInvoker实现高性能方法调用</li>
 *   <li>自动识别getter/setter方法</li>
 *   <li>支持null值处理策略</li>
 * </ul>
 *
 * @author ZIJIDELU
 */
public final class BeanCopier {

    /**
     * 复制函数缓存，按来源/目标类型组合索引。
     * <p>
     * 键是每次调用新建的 Record，而 Caffeine 的 weakKeys() 使用引用相等，
     * 会导致缓存永远无法命中，因此这里只使用 weakValues()。
     * 复制函数被回收时对应条目会被移除，从而释放键中的 Class 引用。
     */
    private static final Cache<BeanCopierIdentifier, BiFunction<?, ?, ?>> BEAN_COPIER_CACHE =
            Caffeine.newBuilder()
                    .weakValues()
                    .build();

    private BeanCopier() {
        // 工具类不允许实例化。
    }

    /**
     * 执行对象属性复制。
     * <p>
     * 该方法会自动识别来源对象和目标对象的类型，并使用对应的复制策略：
     * <ul>
     *   <li>如果目标不是Record，直接在目标对象上修改并返回</li>
     *   <li>如果目标是Record（不可变），创建新实例并返回</li>
     * </ul>
     * <p>
     * <b>注意：</b> 在bean->bean或record->bean场景下，来源值为null时不会覆盖目标值。
     *
     * @param origin 来源对象，非null
     * @param target 目标对象，非null
     * @param <O>    来源类型
     * @param <T>    目标类型
     * @return 复制后的目标对象（对于Record场景是新实例，否则是原target对象）
     */
    @SuppressWarnings("unchecked")
    public static <O, T> T copy(O origin, T target) {
        // 缓存按来源/目标类型组合构建的复制函数。
        final BeanCopierIdentifier identifier = new BeanCopierIdentifier(origin.getClass(), target.getClass());
        final BiFunction<O, T, T> copier = (BiFunction<O, T, T>) BEAN_COPIER_CACHE.get(identifier, BeanCopier::createCopier);
        return copier.apply(origin, target);
    }

    /**
     * 为指定的来源/目标类对创建复制函数。
     *
     * @param identifier 复制器标识符
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 复制函数
     */
    private static <O, T> BiFunction<O, T, T> createCopier(BeanCopierIdentifier identifier) {
        // record -> record
        if (identifier.originClass().isRecord() && identifier.targetClass().isRecord()) {
            return createRecordToRecordCopier(identifier);
        }

        // record -> bean
        if (identifier.originClass().isRecord() && !identifier.targetClass().isRecord()) {
            return createRecordToBeanCopier(identifier);
        }

        // bean -> record
        if (!identifier.originClass().isRecord() && identifier.targetClass().isRecord()) {
            return createBeanToRecordCopier(identifier);
        }

        // bean -> bean
        return createBeanToBeanCopier(identifier);
    }

    /**
     * record -> bean：仅复制来源存在且值非 null 的字段。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 复制函数
     */
    private static <O, T> BiFunction<O, T, T> createRecordToBeanCopier(BeanCopierIdentifier identifier) {
        final MethodInvokerFactory originMethodInvokerFactory = MethodInvokerFactory.of(identifier.originClass());
        final MethodInvokerFactory targetMethodInvokerFactory = MethodInvokerFactory.of(identifier.targetClass());

        // 来源对象是Record不需要构建getter前缀
        final Map<String, Method> originGetterMethodMap = ByteBeanCopierUtil.calcBeanMethodMap(identifier.originClass());
        // 目标对象
        final Map<String, Method> targetSetterMethodMap = ByteBeanCopierUtil.calcBeanSetterMethodMap(identifier.targetClass());
        final List<BeanCopyAction> beanCopyActions = new ArrayList<>();

        targetSetterMethodMap.forEach((setterName, setterMethod) -> {
            final String fieldName = ByteBeanCopierUtil.calcFieldNameWithSetter(setterName);
            // 来源对象Record找不到对应的Getter
            final Method getterMethod = originGetterMethodMap.get(fieldName);
            if (getterMethod == null) {
                return;
            }

            // getter 返回类型与 setter 参数类型不匹配时，跳过
            if (!ByteBeanCopierUtil.isMatchGetterAndSetterType(getterMethod, setterMethod)) {
                return;
            }

            // 目标类型 setter 找不到对应的 getter 方法时，跳过。
            final int originGetterIndex = originMethodInvokerFactory.getMethodIndex(fieldName);
            if (originGetterIndex == ExceptionCode.INVALID_INDEX) {
                return;
            }

            // 目标 setter 在 MethodInvokerFactory 中找不到索引时，跳过
            final int targetSetterIndex = targetMethodInvokerFactory.getMethodIndex(setterName, setterMethod.getParameterTypes()[0]);
            if (targetSetterIndex == ExceptionCode.INVALID_INDEX) {
                return;
            }

            beanCopyActions.add(new BeanCopyAction(originGetterIndex, targetSetterIndex));
        });

        final BeanCopyAction[] actionArray = beanCopyActions.toArray(new BeanCopyAction[0]);

        return (origin, target) -> {
            // 仅来源值非 null 时覆盖目标字段。
            for (BeanCopyAction beanCopyAction : actionArray) {
                final Object getterValue = originMethodInvokerFactory.invoke(beanCopyAction.originGetterIndex(), origin);
                if (getterValue != null) {
                    targetMethodInvokerFactory.invoke1(beanCopyAction.targetSetterIndex(), target, getterValue);
                }
            }
            return target;
        };
    }

    /**
     * bean -> record：以来源字段值重建新 Record，来源缺失的字段为 null。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 复制函数
     */
    private static <O, T> BiFunction<O, T, T> createBeanToRecordCopier(BeanCopierIdentifier identifier) {
        final MethodInvokerFactory originMethodInvokerFactory = MethodInvokerFactory.of(identifier.originClass());
        final Map<String, Method> originGetterMethodMap = ByteBeanCopierUtil.calcBeanGetterMethodMap(identifier.originClass());
        final Constructor<?> maxParameterConstructor = ByteBeanCopierUtil.calcMaxParameterConstructor(identifier.targetClass());
        final Parameter[] parameters = maxParameterConstructor.getParameters();
        final int[] getterIndexArray = new int[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            final Parameter parameter = parameters[i];
            // 获取来源对象Getter方法名
            final String getterName = ByteBeanCopierUtil.calcGetterName(parameter.getName(), parameter.getType());
            final Method getterMethod = originGetterMethodMap.get(getterName);
            if (getterMethod == null) {
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            // 来源对象Getter方法返回类型与目标参数类型不同时，跳过。
            if (!getterMethod.getReturnType().equals(parameter.getType())) {
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            getterIndexArray[i] = originMethodInvokerFactory.getMethodIndex(getterName);
        }

        final ConstructorInvokerFactory constructorInvokerFactory = ConstructorInvokerFactory.of(identifier.targetClass());
        final int maxConstructorIndex = constructorInvokerFactory.getConstructorIndex(maxParameterConstructor.getParameterTypes());
        return (origin, target) -> {
            final Object[] args = new Object[getterIndexArray.length];
            for (int i = 0; i < getterIndexArray.length; i++) {
                final int getterIndex = getterIndexArray[i];
                if (getterIndex == ExceptionCode.INVALID_INDEX) {
                    args[i] = null;
                    continue;
                }

                args[i] = originMethodInvokerFactory.invoke(getterIndex, origin);
            }
            return (T) constructorInvokerFactory.newInstance(maxConstructorIndex, args);
        };
    }

    /**
     * bean -> bean：仅复制来源存在且值非 null 的字段。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 复制函数
     */
    private static <O, T> BiFunction<O, T, T> createBeanToBeanCopier(BeanCopierIdentifier identifier) {
        final MethodInvokerFactory originMethodInvokerFactory = MethodInvokerFactory.of(identifier.originClass());
        final MethodInvokerFactory targetMethodInvokerFactory = MethodInvokerFactory.of(identifier.targetClass());

        // 来源是普通 Bean，需按 calcGetterName 构建 getter 名再查找
        final Map<String, Method> originGetterMethodMap = ByteBeanCopierUtil.calcBeanMethodMap(identifier.originClass());
        // 目标对象
        final Map<String, Method> targetSetterMethodMap = ByteBeanCopierUtil.calcBeanSetterMethodMap(identifier.targetClass());
        final List<BeanCopyAction> beanCopyActions = new ArrayList<>();

        targetSetterMethodMap.forEach((setterName, setterMethod) -> {
            final String fieldName = ByteBeanCopierUtil.calcFieldNameWithSetter(setterName);
            final String getterName = ByteBeanCopierUtil.calcGetterName(fieldName, setterMethod.getParameterTypes()[0]);
            // 来源 Bean 中找不到对应 getter 时，跳过
            final Method getterMethod = originGetterMethodMap.get(getterName);
            if (getterMethod == null) {
                return;
            }

            // getter 返回类型与 setter 参数类型不匹配时，跳过
            if (!ByteBeanCopierUtil.isMatchGetterAndSetterType(getterMethod, setterMethod)) {
                return;
            }

            // 目标类型 setter 找不到对应的 getter 方法时，跳过。
            final int originGetterIndex = originMethodInvokerFactory.getMethodIndex(getterName);
            if (originGetterIndex == ExceptionCode.INVALID_INDEX) {
                return;
            }

            // 目标 setter 在 MethodInvokerFactory 中找不到索引时，跳过
            final int targetSetterIndex = targetMethodInvokerFactory.getMethodIndex(setterName, setterMethod.getParameterTypes()[0]);
            if (targetSetterIndex == ExceptionCode.INVALID_INDEX) {
                return;
            }

            beanCopyActions.add(new BeanCopyAction(originGetterIndex, targetSetterIndex));
        });

        final BeanCopyAction[] actionArray = beanCopyActions.toArray(new BeanCopyAction[0]);

        return (origin, target) -> {
            // 仅来源值非 null 时覆盖目标字段。
            for (BeanCopyAction beanCopyAction : actionArray) {
                final Object getterValue = originMethodInvokerFactory.invoke(beanCopyAction.originGetterIndex(), origin);
                if (getterValue != null) {
                    targetMethodInvokerFactory.invoke1(beanCopyAction.targetSetterIndex(), target, getterValue);
                }
            }
            return target;
        };
    }

    /**
     * record -> record：以来源字段值重建新 Record，来源缺失的字段为 null。
     *
     * @param identifier 复制器标识
     * @param <O>        来源类型
     * @param <T>        目标类型
     * @return 复制函数
     */
    private static <O, T> BiFunction<O, T, T> createRecordToRecordCopier(BeanCopierIdentifier identifier) {
        final MethodInvokerFactory originMethodInvokerFactory = MethodInvokerFactory.of(identifier.originClass());
        final Map<String, Method> originGetterMethodMap = ByteBeanCopierUtil.calcBeanMethodMap(identifier.originClass());
        final Constructor<?> maxParameterConstructor = ByteBeanCopierUtil.calcMaxParameterConstructor(identifier.targetClass());
        final Parameter[] parameters = maxParameterConstructor.getParameters();
        final int[] getterIndexArray = new int[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            final Parameter parameter = parameters[i];
            // 获取来源对象Getter方法名
            final Method getterMethod = originGetterMethodMap.get(parameter.getName());
            if (getterMethod == null) {
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            // 来源对象Getter方法返回类型与目标参数类型不同时，跳过。
            if (!getterMethod.getReturnType().equals(parameter.getType())) {
                getterIndexArray[i] = ExceptionCode.INVALID_INDEX;
                continue;
            }

            getterIndexArray[i] = originMethodInvokerFactory.getMethodIndex(parameter.getName());
        }

        final ConstructorInvokerFactory constructorInvokerFactory = ConstructorInvokerFactory.of(identifier.targetClass());
        final int maxConstructorIndex = constructorInvokerFactory.getConstructorIndex(maxParameterConstructor.getParameterTypes());
        return (origin, target) -> {
            final Object[] args = new Object[getterIndexArray.length];
            for (int i = 0; i < getterIndexArray.length; i++) {
                final int getterIndex = getterIndexArray[i];
                if (getterIndex == ExceptionCode.INVALID_INDEX) {
                    args[i] = null;
                    continue;
                }

                args[i] = originMethodInvokerFactory.invoke(getterIndex, origin);
            }
            return (T) constructorInvokerFactory.newInstance(maxConstructorIndex, args);
        };
    }

}
