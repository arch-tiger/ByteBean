package io.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 隔离加载副本夹具：字段声明顺序（zeta、alpha）与名称字典序相反，便于弱缓存用例区分索引来源。
 */
public class ResolverDeclarationOrderEntity {

    public int zeta = 1;

    public int alpha = 2;
}
