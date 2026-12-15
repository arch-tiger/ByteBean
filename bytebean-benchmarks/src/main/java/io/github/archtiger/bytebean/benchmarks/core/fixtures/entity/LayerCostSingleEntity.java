package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 分层开销基准用的单字段实体：生成的字段访问器只有 1 个合法索引，走直接路径而非 tableswitch。
 *
 * @author ByteBean Dev
 */
public class LayerCostSingleEntity {

    public int value;
}
