package io.github.archtiger.bytebean.benchmarks.core;

import java.util.Random;

/**
 * Zipf 分布采样器：生成 rank 分布符合 Zipf 定律的访问索引序列。
 * <p>
 * 概率密度 P(r) ∝ 1/r^s，其中 r = 1..N 为 rank，s ≥ 0 为形状参数。
 * s = 0 退化为均匀分布；s = 1 为经典 Zipf（前 10% 索引约占 50% 访问量）；
 * s 越大热点越集中。真实业务域（AOP 拦截、工厂实例化）的 s 通常在 0.7 ~ 1.5。
 * <p>
 * 本类只提供 {@link #generate(int, int, double, long)} 静态方法，返回可直接用作
 * 索引数组的 int[]，调用方在 Setup 阶段一次性生成后反复消费，避免每次 JMH 迭代都重新分配。
 */
public final class ZipfSampler {

    private ZipfSampler() {
    }

    /**
     * 生成符合 Zipf 分布的 int 数组。
     *
     * @param size     候选索引总数（0..size-1）
     * @param sampleLen 生成的样本长度（即循环遍历次数）
     * @param s        Zipf 形状参数（s = 0 均匀，s = 1 经典 Zipf，s > 0）
     * @param seed     Random 种子，保证每次 Setup 结果稳定可复现
     * @return int[] 长度为 sampleLen 的数组，每个元素 ∈ [0, size)
     */
    public static int[] generate(int size, int sampleLen, double s, long seed) {
        if (size <= 0) {
            throw new IllegalArgumentException("size must be positive: " + size);
        }
        if (sampleLen <= 0) {
            throw new IllegalArgumentException("sampleLen must be positive: " + sampleLen);
        }
        if (s < 0) {
            throw new IllegalArgumentException("s must be >= 0: " + s);
        }

        final double[] weights = new double[size];
        double sum = 0.0;
        for (int r = 0; r < size; r++) {
            // rank 从 1 开始，但索引从 0 开始，所以 rank = r + 1
            weights[r] = 1.0 / Math.pow(r + 1, s);
            sum += weights[r];
        }

        // 累积概率
        final double[] cdf = new double[size];
        double acc = 0.0;
        for (int i = 0; i < size; i++) {
            acc += weights[i] / sum;
            cdf[i] = acc;
        }

        final Random rand = new Random(seed);
        final int[] result = new int[sampleLen];
        for (int i = 0; i < sampleLen; i++) {
            final double u = rand.nextDouble();
            // 二分查找最小的 cdf[j] >= u
            result[i] = lowerBound(cdf, u);
        }
        return result;
    }

    /**
     * 二分查找：返回 a[0..n-1] 中第一个 ≥ target 的下标。
     */
    private static int lowerBound(double[] a, double target) {
        int lo = 0;
        int hi = a.length - 1;
        while (lo < hi) {
            final int mid = (lo + hi) >>> 1;
            if (a[mid] < target) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }
}
