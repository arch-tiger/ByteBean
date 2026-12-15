package io.github.archtiger.bytebean.core.invoker.method.scenario;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.fixtures.method.MethodParentEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SameSignatureChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeepChildEntity;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.support.model.Holder;
import io.github.archtiger.bytebean.core.support.model.MethodGroup;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 方法全局视图与声明类局部视图同源一致性（DF-006）。
 * <p>
 * 用例依据 {@code docs/core/测试用例/MethodInvoker测试用例.md}：
 * {@code MethodGroup.of(target).filterDeclared(X)} 必须与 {@code MethodGroup.localOf(X)} 逐项一致，
 * 聚合层的统一索引与基础 invoker 的局部索引据此一一对应。分组结果按类弱引用缓存，不比较对象身份。
 */
class MethodGroupViewConsistencyTest {

    /** DF-006：全局视图按声明类过滤后与局部视图内容、顺序完全相同。 */
    @Test
    void df006GlobalViewFilteredEqualsLocalView() {
        for (Class<?> targetClass : new Class<?>[]{SameSignatureChildEntity.class, ResolverDeepChildEntity.class}) {
            MethodGroup globalView = MethodGroup.of(targetClass);
            assertTrue(globalView.ok());

            for (Class<?> declaringClass : new Class<?>[]{
                    SameSignatureChildEntity.class, MethodParentEntity.class,
                    ResolverDeepChildEntity.class}) {
                if (!isInHierarchy(targetClass, declaringClass)) {
                    continue;
                }
                MethodGroup localView = MethodGroup.localOf(declaringClass);
                assertTrue(localView.ok(), declaringClass.getName());
                assertEquals(signatures(globalView.filterDeclared(declaringClass)), signatures(localView),
                        targetClass.getName() + " 过滤 " + declaringClass.getName() + " 后与局部视图不一致");
            }
        }
    }

    /** DF-006：统一索引列表每个方法的局部位置与局部视图下标一致。 */
    @Test
    void df006UnifiedIndexMapsToLocalIndex() {
        MethodGroup globalView = MethodGroup.of(ResolverDeepChildEntity.class);
        for (MethodGroup localView : new MethodGroup[]{
                MethodGroup.localOf(ResolverDeepChildEntity.class),
                MethodGroup.localOf(ResolverDeepChildEntity.class.getSuperclass()),
                MethodGroup.localOf(ResolverDeepChildEntity.class.getSuperclass().getSuperclass())}) {
            Class<?> declaringClass = localView.methodAllList().get(0).access().method().getDeclaringClass();
            List<String> filtered = signatures(globalView.filterDeclared(declaringClass));
            assertEquals(signatures(localView), filtered, declaringClass.getName());
            // 局部视图下标与基础 invoker 的分派键同源：按该下标调用归档到声明类自身实现
            assertEquals(localView.methodAllList().size(), filtered.size());
        }
    }

    /** DF-006：统一索引调用与局部索引调用得到相同业务结果。 */
    @Test
    void df006UnifiedAndLocalRoutesAgree() {
        SameSignatureChildEntity entity = new SameSignatureChildEntity();
        Holder<MethodAccessors> holder = MethodAccessors.of(SameSignatureChildEntity.class);
        assertTrue(holder.nonEmpty());
        MethodAccessors accessors = Objects.requireNonNull(holder.value());

        MethodGroup localView = MethodGroup.localOf(MethodParentEntity.class);
        int parentLocalIndex = localView.methodAllList().stream()
                .filter(identify -> identify.access().method().getName().equals("parentPublic"))
                .findFirst()
                .orElseThrow()
                .index();

        Object unifiedResult = accessors.invoke(accessors.indexOfNameAndParams("parentPublic"), entity);
        Object localResult = Objects.requireNonNull(MethodByteCodeInvoker.of(MethodParentEntity.class))
                .invoke(parentLocalIndex, entity);
        assertEquals(unifiedResult, localResult);
        assertEquals("child-parentPublic", unifiedResult);
    }

    /** 方法序列的稳定比较键：声明类 + 名称 + 参数类型。 */
    private static List<String> signatures(MethodGroup group) {
        return group.methodAllList().stream()
                .map(identify -> identify.access().method().getDeclaringClass().getName()
                        + "#" + identify.access().method().getName()
                        + Arrays.toString(identify.access().method().getParameterTypes()))
                .toList();
    }

    /** 判断声明类是否位于目标类的继承链上。 */
    private static boolean isInHierarchy(Class<?> targetClass, Class<?> declaringClass) {
        for (Class<?> current = targetClass; current != null; current = current.getSuperclass()) {
            if (current == declaringClass) {
                return true;
            }
        }
        return false;
    }
}
