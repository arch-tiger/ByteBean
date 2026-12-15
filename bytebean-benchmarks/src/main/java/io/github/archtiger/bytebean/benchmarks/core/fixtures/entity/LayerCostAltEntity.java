package io.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 分层开销基准用的对照实体：与 {@link LayerCostEntity} 同形，但为独立类型，
 * 使同一调用点看到两个不同的生成访问器实现，用于观测多态（bimorphic）接口分派成本。
 *
 * @author ByteBean Dev
 */
public class LayerCostAltEntity {

    public int first;
    public int value;
    public int last;
    public Object ref;
}
