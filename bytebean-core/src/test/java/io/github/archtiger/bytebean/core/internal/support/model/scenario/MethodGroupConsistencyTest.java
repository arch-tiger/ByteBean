package io.github.archtiger.bytebean.core.internal.support.model.scenario;

import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.fixtures.method.MethodParentEntity;
import io.github.archtiger.bytebean.core.fixtures.method.SameSignatureChildEntity;
import io.github.archtiger.bytebean.core.fixtures.resolver.ResolverDeepChildEntity;
import io.github.archtiger.bytebean.core.invoker.method.MethodByteCodeInvoker;
import io.github.archtiger.bytebean.core.internal.support.model.MethodGroup;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 方法全局视图与声明类局部视图的一致性（DF-001 ~ DF-003）。
 * <p>
 * {@code MethodGroup.of(target).filterDeclared(X)} 必须是 {@code MethodGroup.localOf(X)} 的子序列
 * （被后代覆写的同签名方法只留在子类分组），聚合层的统一索引与基础 invoker 的局部索引据此一一对应。
 * 分组结果按类弱引用缓存，不比较对象身份。
 */
class MethodGroupConsistencyTest {

    /** DF-001：全局视图按声明类过滤后是局部视图的子序列，内容与相对顺序一致。 */
    @Test
    void df001GlobalViewFilteredEqualsLocalView() {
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
                List<String> filtered = signatures(globalView.filterDeclared(declaringClass));
                List<String> local = signatures(localView);
                // 被后代覆写的同签名方法只留在子类分组，因此全局过滤结果是局部视图的子序列
                assertEquals(local.stream().filter(filtered::contains).toList(), filtered,
                        targetClass.getName() + " 过滤 " + declaringClass.getName() + " 后与局部视图不一致");
            }
        }
    }

    /** DF-002：全局视图过滤后的方法在局部视图中的相对位置与局部下标一致。 */
    @Test
    void df002UnifiedIndexMapsToLocalIndex() {
        MethodGroup globalView = MethodGroup.of(ResolverDeepChildEntity.class);
        for (MethodGroup localView : new MethodGroup[]{
                MethodGroup.localOf(ResolverDeepChildEntity.class),
                MethodGroup.localOf(ResolverDeepChildEntity.class.getSuperclass()),
                MethodGroup.localOf(ResolverDeepChildEntity.class.getSuperclass().getSuperclass())}) {
            Class<?> declaringClass = localView.methodAllList().get(0).access().method().getDeclaringClass();
            List<String> filtered = signatures(globalView.filterDeclared(declaringClass));
            List<String> local = signatures(localView);
            assertEquals(local.stream().filter(filtered::contains).toList(), filtered, declaringClass.getName());
        }
    }

    /** DF-003：统一索引调用与局部索引调用得到相同业务结果。 */
    @Test
    void df003UnifiedAndLocalRoutesAgree() {
        SameSignatureChildEntity entity = new SameSignatureChildEntity();
        Optional<MethodAccessors> holder = MethodAccessors.of(SameSignatureChildEntity.class);
        assertTrue(holder.isPresent());
        MethodAccessors accessors = holder.orElseThrow();

        MethodGroup localView = MethodGroup.localOf(MethodParentEntity.class);
        int parentLocalIndex = localView.methodAllList().stream()
                .filter(identify -> identify.access().method().getName().equals("parentFinal"))
                .findFirst()
                .orElseThrow()
                .index();

        Object unifiedResult = accessors.invoke0(accessors.indexOfNameAndParams("parentFinal"), entity);
        Object localResult = Objects.requireNonNull(MethodByteCodeInvoker.of(MethodParentEntity.class).orElse(null))
                .invoke0(parentLocalIndex, entity);
        assertEquals(unifiedResult, localResult);
        assertEquals("parent-final", unifiedResult);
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
