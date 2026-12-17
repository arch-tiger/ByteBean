package io.github.archtiger.bytebean.core.internal.support.resolver;

import io.github.archtiger.bytebean.core.Internal;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.internal.support.model.MethodAccessMeta;

import java.util.List;

/**
 * ByteBean 成员解析器门面。
 * <p>
 * 将原始反射数据按 ByteBean 规则解析为带稳定索引的成员列表：字段附带读写权限
 * （{@link FieldAccessMeta}），方法附带调用权限（{@link MethodAccessMeta}）。
 * 本类只提供三域统一入口，解析实现按域委托：
 * 字段 {@link FieldAccessMetaResolver}、方法 {@link MethodAccessMetaResolver}、
 * 构造器 {@link ConstructorAccessMetaResolver}。同一目标类的索引空间跨调用一致。
 *
 * <h3>规则分层</h3>
 * <ul>
 *   <li><b>校验层</b>（{@code validateXxx}）：类本身不合格 → 入口前置，直接抛异常，
 * 公共部分在 {@link ResolverValidation}，构造器专属在 {@link ConstructorAccessMetaResolver}；</li>
 *   <li><b>过滤层</b>（{@code shouldSkipXxx}）：单个成员不合格 → 遍历中跳过当前成员，继续处理下一个，
 * 落在各域解析器内。</li>
 * </ul>
 *
 * <h3>规则总览</h3>
 * <pre>
 *  facade               委托实现                    校验层                    过滤层（成员级）
 *  ──────────────       ─────────────────────       ─────────────────────    ───────────────────────────────
 *  resolveFields        FieldAccessMetaResolver     validateCommon            shouldSkipField:
 *                                                   (primitive/void/数组)     └─ static 字段
 *
 *  resolveMethods       MethodAccessMetaResolver    validateCommon            shouldSkipMethod:
 *                                                   (primitive/void/数组)     ├─ static 方法
 *                                                                           └─ Object / Record 类声明的方法
 *
 *  resolveConstructors  ConstructorAccessMetaResolver validateCommon          （无成员级过滤）
 *                                                   + validateConstructable
 *                                                     (abstract/enum)
 * </pre>
 *
 * @author ZIJIDELU
 */
@Internal
public final class ByteBeanMemberResolver {

    private ByteBeanMemberResolver() {
    }

    /**
     * 解析字段访问元数据，按索引顺序排列。
     * <p>
     * 准入、排序与缓存规则见 {@link FieldAccessMetaResolver}。
     *
     * @param targetClass 目标类
     * @return 不可变字段访问元数据列表；无可用字段时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    public static List<FieldAccessMeta> resolveFields(Class<?> targetClass) {
        return FieldAccessMetaResolver.resolve(targetClass);
    }

    /**
     * 解析方法访问元数据，按索引顺序排列。
     * <p>
     * 准入、排序与缓存规则见 {@link MethodAccessMetaResolver}。
     *
     * @param targetClass 目标类
     * @return 不可变方法访问元数据列表；无可用方法时返回空列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void 或数组类型时抛出
     */
    public static List<MethodAccessMeta> resolveMethods(Class<?> targetClass) {
        return MethodAccessMetaResolver.resolve(targetClass);
    }

    /**
     * 解析构造器访问元数据，按索引顺序排列。
     * <p>
     * 准入、校验与缓存规则见 {@link ConstructorAccessMetaResolver}。
     *
     * @param targetClass 目标类
     * @return 不可变构造器访问元数据列表
     * @throws NullPointerException     targetClass 为 null 时抛出
     * @throws IllegalArgumentException targetClass 为 primitive、void、数组、abstract 或 enum 类型时抛出
     */
    public static List<ConstructorAccessMeta> resolveConstructors(Class<?> targetClass) {
        return ConstructorAccessMetaResolver.resolve(targetClass);
    }
}
