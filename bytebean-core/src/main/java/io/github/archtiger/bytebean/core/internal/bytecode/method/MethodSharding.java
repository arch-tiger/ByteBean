package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;

import java.util.List;

/**
 * 方法域公开入口的高位分片生成器。
 * <p>
 * 阈值与片宽可通过系统属性覆盖：{@code bytebean.shard.threshold}（默认 -1 动态计算）、
 * {@code bytebean.shard.shift}（默认 -1 动态计算）。
 *
 * <h3>分片入口范围</h3>
 * 四类入口参与分片：
 * <ul>
 *   <li>0 参 {@code invoke(int, Object)}（P0 桶）</li>
 *   <li>1 参 {@code invoke1(int, Object, Object)}（P1 桶）</li>
 *   <li>通用 {@code invoke(int, Object, Object...)}（全量方法）</li>
 *   <li>字段域通用 get / set 在 {@code FieldSharding} 独立实现，本类不涉及</li>
 * </ul>
 * 其余入口（invoke2~5、基本类型返回 / 参数特化）覆盖方法子集，单片体积天然可内联，不分片。
 *
 * <h3>分片结构</h3>
 * 所有入口结构同构：
 * <ol>
 *   <li>router 先完成实例强转，再以 {@code index >>> shift} 选择叶子；参数保持原样，不做适配。</li>
 *   <li>每个叶子接收 router 已 checkcast 的 TargetClass 实例 + 原始参数，覆盖同一高位分片内的连续局部索引，
 *       参数适配下沉在叶子内部（由对应 ByteCode 类实现）。</li>
 * </ol>
 */
final class MethodSharding {

    /** JIT FreqInlineSize 默认值，可由 {@code bytebean.inline.size} 覆盖。 */
    private static final int FREQ_INLINE_SIZE = Integer.getInteger("bytebean.inline.size", 325);

    /** 系统属性强制覆盖分片触发阈值（动态计算前的早期开关，保留兼容）。 */
    private static final int SHARD_THRESHOLD_OVERRIDE = Integer.getInteger("bytebean.shard.threshold", -1);

    /** 系统属性强制覆盖片宽 shift（动态计算前的早期开关，保留兼容）。 */
    private static final int SHARD_SHIFT_OVERRIDE = Integer.getInteger("bytebean.shard.shift", -1);

    /** 0 参叶子命名前缀。 */
    private static final String P0_LEAF = "bytebean$p0$";

    /** 1 参叶子命名前缀。 */
    private static final String P1_LEAF = "bytebean$p1$";

    /** 通用 invoke 叶子命名前缀。 */
    private static final String GENERAL_LEAF = "bytebean$gen$";

    /** 通用 invoke 每 case 估算字节数（取参 + invokevirtual + 装箱返回值 = 40）。 */
    private static final int GENERAL_CASE_BYTES = 40;

    /** 通用 invoke router 每分支估算字节数（aload_0 + iload_1 + aload_2 + aload_3 + invokespecial + areturn = 6）。 */
    private static final int GENERAL_ROUTER_BRANCH_BYTES = 6;

    private MethodSharding() {
    }

    // ======================== P0 / P1 单片体估算 ========================

    /** 估算单片 invoke 方法体字节数（公开入口）。 */
    static int estimateSingleBody(List<MethodIdentify> methods, boolean isP0) {
        int N = methods.size();
        if (N == 0) return 0;
        int caseBytes = estimateMaxCaseBytes(methods);
        int header = isP0 ? 5 : 6;          // 0 参: checkcast+astore+iload = 5, 1 参: +astore4 双字节 = 6
        return header + 20 + N * (4 + caseBytes);
    }

    /** 估算每 case 最大字节数——保守取最大，保证所有 leaf 体都在阈值内。 */
    private static int estimateMaxCaseBytes(List<MethodIdentify> methods) {
        // 保守值：引用类型返回非 void 的 case 字节数
        return 9;  // 1 参 setter 引用参数: aload2+aload3+checkcast+invokevirtual+aconst_null+areturn = 1+1+2+3+1+1 = 9
    }

    // ======================== 通用 invoke 估算 ========================

    /** 估算通用 invoke 单片体字节数（公开入口）。 */
    static int estimateGeneralBody(List<MethodIdentify> methods) {
        int N = methods.size();
        if (N == 0) return 0;
        // header: checkcast+store_4(astore 4 可能双字节)+iload = 约 7
        return 7 + 20 + N * (4 + GENERAL_CASE_BYTES);
    }

    // ======================== 动态分片决策（P0 / P1） ========================

    /** 按 {@link #FREQ_INLINE_SIZE} 动态决定是否分片与片宽 shift（P0 / P1 桶）。 */
    static ShardDecision decide(List<MethodIdentify> methods, boolean isP0) {
        // 系统属性强制覆盖优先
        if (SHARD_THRESHOLD_OVERRIDE > 0) {
            if (methods.size() > SHARD_THRESHOLD_OVERRIDE) {
                int shift = SHARD_SHIFT_OVERRIDE > 0 ? SHARD_SHIFT_OVERRIDE : 5;
                return new ShardDecision(true, shift);
            }
            return new ShardDecision(false, 0);
        }

        // N ≤ 1 时分片永远比单片贵（K=1，router 白加一层），直接不分片
        if (methods.size() <= 1) {
            return new ShardDecision(false, 0);
        }

        int singleBody = estimateSingleBody(methods, isP0);
        if (singleBody <= FREQ_INLINE_SIZE) {
            return new ShardDecision(false, 0);
        }

        int caseBytes = estimateMaxCaseBytes(methods);
        int is0p = isP0 ? 1 : 0;

        int bestShift = 5;
        int bestTotal = Integer.MAX_VALUE;
        boolean anyValid = false;
        for (int shift = 2; shift <= 7; shift++) {
            int S = 1 << shift;
            int K = (methods.size() + S - 1) / S;
            int maxLeaf = 21 + S * (4 + caseBytes);
            // leaf 过大会跟单片差不多，没意义
            if (maxLeaf > 2 * FREQ_INLINE_SIZE) continue;
            int router = 28 + (is0p == 1 ? 11 : 12) * K;
            int total = router + maxLeaf;
            if (total < bestTotal) {
                bestTotal = total;
                bestShift = shift;
            }
            anyValid = true;
        }
        if (!anyValid) return new ShardDecision(false, 0);
        return new ShardDecision(true, bestShift);
    }

    /** 单片不分片时的硬触发阈值（保留给旧的 P0 桶，与动态计算结果对齐）。 */
    static boolean shouldShard(List<MethodIdentify> methods, boolean isP0) {
        return decide(methods, isP0).shouldShard;
    }

    /** 动态计算后的片宽 shift。 */
    static int shardShiftFor(List<MethodIdentify> methods, boolean isP0) {
        return decide(methods, isP0).shardShift;
    }

    // ======================== 通用 invoke 分片决策 ========================

    /** 按 {@link #FREQ_INLINE_SIZE} 动态决定通用 invoke 是否分片与片宽 shift。 */
    static ShardDecision decideGeneral(List<MethodIdentify> methods) {
        if (SHARD_THRESHOLD_OVERRIDE > 0) {
            if (methods.size() > SHARD_THRESHOLD_OVERRIDE) {
                int shift = SHARD_SHIFT_OVERRIDE > 0 ? SHARD_SHIFT_OVERRIDE : 5;
                return new ShardDecision(true, shift);
            }
            return new ShardDecision(false, 0);
        }

        // N ≤ 1 时分片永远比单片贵（K=1，router 白加一层），直接不分片
        if (methods.size() <= 1) {
            return new ShardDecision(false, 0);
        }

        int singleBody = estimateGeneralBody(methods);
        if (singleBody <= FREQ_INLINE_SIZE) {
            return new ShardDecision(false, 0);
        }

        int bestShift = 5;
        int bestTotal = Integer.MAX_VALUE;
        boolean anyValid = false;
        for (int shift = 2; shift <= 7; shift++) {
            int S = 1 << shift;
            int K = (methods.size() + S - 1) / S;
            int maxLeaf = 21 + S * (4 + GENERAL_CASE_BYTES);
            if (maxLeaf > 2 * FREQ_INLINE_SIZE) continue;
            // general router ≈ 28 + 12K（跟 P1 同结构，多透传一个 Object[] 参数）
            int router = 28 + 12 * K;
            int total = router + maxLeaf;
            if (total < bestTotal) {
                bestTotal = total;
                bestShift = shift;
            }
            anyValid = true;
        }
        if (!anyValid) return new ShardDecision(false, 0);
        return new ShardDecision(true, bestShift);
    }

    /** 动态决定通用 invoke 是否分片。 */
    static boolean shouldShardGeneral(List<MethodIdentify> methods) {
        return decideGeneral(methods).shouldShard;
    }

    /** 动态计算通用 invoke 分片后的片宽 shift。 */
    static int shardShiftForGeneral(List<MethodIdentify> methods) {
        return decideGeneral(methods).shardShift;
    }

    /** 分片决策结果。 */
    static final class ShardDecision {
        final boolean shouldShard;
        final int shardShift;
        ShardDecision(boolean shouldShard, int shardShift) {
            this.shouldShard = shouldShard;
            this.shardShift = shardShift;
        }
    }

    // ======================== 0 参入口 ========================

    static void defineP0(ByteCodeSkeleton skeleton, Class<?> targetClass,
                         List<MethodIdentify> methods) {
        // 不分片：单片 invoke 公开入口
        if (!shouldShard(methods, true)) {
            int low = methods.isEmpty() ? 0 : methods.get(0).index();
            skeleton.defineMethod("invoke", Object.class,
                    new Class<?>[]{int.class, Object.class},
                    new MethodP0ByteCode(targetClass, low, methods, false));
            return;
        }

        int shift = shardShiftFor(methods, true);
        Class<?>[] routerParams = {int.class, Object.class};
        skeleton.defineMethod("invoke", Object.class, routerParams,
                new P0RouterBody(targetClass, methods, shift));

        int from = 0;
        while (from < methods.size()) {
            int shard = methods.get(from).index() >>> shift;
            int to = from + 1;
            while (to < methods.size() && (methods.get(to).index() >>> shift) == shard) {
                to++;
            }
            List<MethodIdentify> slice = methods.subList(from, to);
            Class<?>[] leafParams = {int.class, targetClass};
            MethodBodyWriter body = new MethodP0ByteCode(targetClass, slice.get(0).index(), slice, true);
            skeleton.definePrivateMethod(P0_LEAF + shard, Object.class, leafParams, body);
            from = to;
        }
    }

    // ======================== 1 参入口 ========================

    /**
     * 生成 1 参入口的 router 与私有叶子。结构跟 0 参完全一致：
     * <p>
     * router 签名：{@code invoke1(int, Object, Object)} —— 只做 checkcast + 高位分片
     * 叶子签名：{@code leafXXX(int, TargetClass, Object)} —— 参数适配下沉到叶子内部
     */
    static void defineP1(ByteCodeSkeleton skeleton, Class<?> targetClass,
                         List<MethodIdentify> method1List) {
        if (!shouldShard(method1List, false)) {
            int low = method1List.isEmpty() ? 0 : method1List.get(0).index();
            skeleton.defineMethod("invoke1", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class},
                    new MethodP1ByteCode(targetClass, low, method1List));
            return;
        }

        int shift = shardShiftFor(method1List, false);

        // router：只做 checkcast + 高位分片，参数适配完全下沉到叶子
        Class<?>[] routerParams = {int.class, Object.class, Object.class};
        skeleton.defineMethod("invoke1", Object.class, routerParams,
                new P1RouterBody(targetClass, method1List, shift));

        // 叶子：按 index >>> shift 分组
        int from = 0;
        while (from < method1List.size()) {
            int currentShard = method1List.get(from).index() >>> shift;
            int to = from + 1;
            while (to < method1List.size() && (method1List.get(to).index() >>> shift) == currentShard) {
                to++;
            }
            List<MethodIdentify> slice = method1List.subList(from, to);
            Class<?>[] leafParams = {int.class, targetClass, Object.class};
            MethodBodyWriter body = new MethodP1ByteCode(targetClass, slice.get(0).index(),
                    slice, true);
            skeleton.definePrivateMethod(P1_LEAF + currentShard, Object.class, leafParams, body);
            from = to;
        }
    }

    // ======================== 通用 invoke 入口 ========================

    /**
     * 生成通用 invoke 入口的单片 / 分片实现。结构跟 P0/P1 同构：
     * <p>
     * router 签名：{@code invoke(int, Object, Object[])} —— 只做 checkcast + 高位分片
     * 叶子签名：{@code leafXXX(int, TargetClass, Object[])} —— 参数适配下沉到叶子内部
     */
    static void defineGeneral(ByteCodeSkeleton skeleton, Class<?> targetClass,
                              List<MethodIdentify> allMethods) {
        // 不分片：单片通用 invoke 公开入口（由 MethodByteCode 直接实现）
        if (!shouldShardGeneral(allMethods)) {
            skeleton.defineMethod("invoke", Object.class,
                    new Class<?>[]{int.class, Object.class, Object[].class},
                    new MethodByteCode(targetClass, allMethods));
            return;
        }

        int shift = shardShiftForGeneral(allMethods);

        Class<?>[] routerParams = {int.class, Object.class, Object[].class};
        skeleton.defineMethod("invoke", Object.class, routerParams,
                new GeneralRouterBody(targetClass, allMethods, shift));

        createGeneralLeaves(skeleton, targetClass, allMethods, shift);
    }

    private static void createGeneralLeaves(ByteCodeSkeleton skeleton, Class<?> targetClass,
                                             List<MethodIdentify> methods, int shift) {
        int from = 0;
        while (from < methods.size()) {
            int currentShard = methods.get(from).index() >>> shift;
            int to = from + 1;
            while (to < methods.size() && (methods.get(to).index() >>> shift) == currentShard) {
                to++;
            }
            List<MethodIdentify> slice = methods.subList(from, to);
            Class<?>[] leafParams = {int.class, targetClass, Object[].class};
            MethodBodyWriter body = new MethodByteCode(targetClass, slice.get(0).index(), slice, true);
            skeleton.definePrivateMethod(GENERAL_LEAF + currentShard, Object.class, leafParams, body);
            from = to;
        }
    }

    // ======================== Router 体 ========================

    /** 0 参 router：实例 checkcast + 高位选叶子。 */
    private static final class P0RouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<MethodIdentify> methods;
        private final int shift;

        P0RouterBody(Class<?> targetClass, List<MethodIdentify> methods, int shift) {
            this.targetClass = targetClass;
            this.methods = methods;
            this.shift = shift;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(2, targetClass);

            int firstShard = methods.get(0).index() >>> shift;
            int count = shardCount(methods, shift);
            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) labels[i] = e.newLabel();

            e.load(1, int.class);
            e.pushInt(shift);
            e.unsignedShiftRight();
            e.tableSwitch(firstShard, firstShard + count - 1, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(2, targetClass);
                e.invokeSelfPrivate(P0_LEAF + (firstShard + i), Object.class, int.class, targetClass);
                e.returnValue(Object.class);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        }
    }

    /** 1 参 router：实例 checkcast + 高位分片。结构跟 0 参完全一致。 */
    private static final class P1RouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<MethodIdentify> methods;
        private final int shift;

        P1RouterBody(Class<?> targetClass, List<MethodIdentify> methods, int shift) {
            this.targetClass = targetClass;
            this.methods = methods;
            this.shift = shift;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            if (methods.isEmpty()) {
                e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
                return;
            }

            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(2, targetClass);

            int firstShard = methods.get(0).index() >>> shift;
            int count = shardCount(methods, shift);
            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) labels[i] = e.newLabel();

            e.load(1, int.class);
            e.pushInt(shift);
            e.unsignedShiftRight();
            e.tableSwitch(firstShard, firstShard + count - 1, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(2, targetClass);
                e.load(3, Object.class);
                Class<?>[] leafParams = {int.class, targetClass, Object.class};
                e.invokeSelfPrivate(P1_LEAF + (firstShard + i), Object.class, leafParams);
                e.returnValue(Object.class);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        }
    }

    /**
     * 通用 invoke router：实例 checkcast + 高位分片。
     * 叶子签名 {@code (int, TargetClass, Object[])}，instance checkcast 后存 slot 2，args 原样透传 slot 3。
     */
    private static final class GeneralRouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<MethodIdentify> methods;
        private final int shift;

        GeneralRouterBody(Class<?> targetClass, List<MethodIdentify> methods, int shift) {
            this.targetClass = targetClass;
            this.methods = methods;
            this.shift = shift;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            if (methods.isEmpty()) {
                e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
                return;
            }

            // slot 2: Object instance → checkcast → 存回 slot 2 (TargetClass)
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(2, targetClass);

            int firstShard = methods.get(0).index() >>> shift;
            int count = shardCount(methods, shift);
            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) labels[i] = e.newLabel();

            e.load(1, int.class);
            e.pushInt(shift);
            e.unsignedShiftRight();
            e.tableSwitch(firstShard, firstShard + count - 1, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                e.mark(labels[i]);
                // 调用: leafXXX(this, index, targetInstance, args[])
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(2, targetClass);
                e.load(3, Object[].class);
                Class<?>[] leafParams = {int.class, targetClass, Object[].class};
                e.invokeSelfPrivate(GENERAL_LEAF + (firstShard + i), Object.class, leafParams);
                e.returnValue(Object.class);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        }
    }

    // ======================== 辅助 ========================

    private static int shardCount(List<MethodIdentify> methods, int shift) {
        int first = methods.get(0).index() >>> shift;
        int last = methods.get(methods.size() - 1).index() >>> shift;
        return last - first + 1;
    }
}
