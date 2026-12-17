package io.github.archtiger.bytebean.core.internal.bytecode.field;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.FieldAccessMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 字段通用 get / set 的高位分片生成器。
 * <p>
 * 与 {@link io.github.archtiger.bytebean.core.internal.bytecode.method.MethodSharding} 同构：
 * 超过阈值时拆成「公开 router + 私有叶子」，router 只做一次 checkcast + 高位选叶子，
 * 叶子内部直接 tableswitch 分派。
 * <p>
 * 分片触发与片宽 shift 由 {@link #decide(List, boolean)} 动态计算：
 * 先估算单片 invoke 方法体字节数，单片体 ≤ {@link #FREQ_INLINE_SIZE}(325) 不分片，
 * 单片体超 325 则枚举 shift=2..7（片宽 4..128）选 router+maxLeaf 总成本最小的。
 * <p>
 * 只分片通用 get / set，特化 getter / setter 覆盖子集，单片体积天然可内联。
 */
final class FieldSharding {

    /** JIT FreqInlineSize 默认值，可由 {@code bytebean.inline.size} 覆盖。 */
    private static final int FREQ_INLINE_SIZE = Integer.getInteger("bytebean.inline.size", 325);

    /** 系统属性强制覆盖分片触发阈值（动态计算前的早期开关，保留兼容）。 */
    private static final int SHARD_THRESHOLD_OVERRIDE = Integer.getInteger("bytebean.shard.threshold", -1);

    /** 系统属性强制覆盖片宽 shift（动态计算前的早期开关，保留兼容）。 */
    private static final int SHARD_SHIFT_OVERRIDE = Integer.getInteger("bytebean.shard.shift", -1);

    /** get 叶子命名前缀。 */
    private static final String GET_LEAF = "bytebean$fieldget$";

    /** set 叶子命名前缀。 */
    private static final String SET_LEAF = "bytebean$fieldset$";

    /** 字段 getter 每 case 估算字节数（aload + getField + box + return ≈ 5 字节）。 */
    private static final int GET_CASE_BYTES = 5;

    /** 字段 setter 每 case 估算字节数（aload + aload + checkcast + unboxOrCast + putField + return ≈ 7 字节）。 */
    private static final int SET_CASE_BYTES = 7;

    /** getter 单片公开入口 header 字节数（checkcast+astore_2+iload = 3 条 ≈ 4 字节）。 */
    private static final int GET_HEADER_BYTES = 4;

    /** setter 单片公开入口 header 字节数（checkcast+astore_2+iload = 3 条 ≈ 5 字节，含 slot 3 保留）。 */
    private static final int SET_HEADER_BYTES = 5;

    private FieldSharding() {
    }

    // ======================== 动态分片决策 ========================

    /** 估算单片 invoke 方法体字节数（公开入口）。 */
    static int estimateSingleBody(List<FieldAccessMeta> fields, boolean isGetter) {
        int N = fields.size();
        if (N == 0) return 0;
        int caseBytes = isGetter ? GET_CASE_BYTES : SET_CASE_BYTES;
        int header = isGetter ? GET_HEADER_BYTES : SET_HEADER_BYTES;
        return header + 20 + N * (4 + caseBytes);
    }

    /** 按 {@link #FREQ_INLINE_SIZE} 动态决定是否分片与片宽 shift。 */
    static ShardDecision decide(List<FieldAccessMeta> fields, boolean isGetter) {
        // 系统属性强制覆盖优先
        if (SHARD_THRESHOLD_OVERRIDE > 0) {
            if (fields.size() > SHARD_THRESHOLD_OVERRIDE) {
                int shift = SHARD_SHIFT_OVERRIDE > 0 ? SHARD_SHIFT_OVERRIDE : 5;
                return new ShardDecision(true, shift);
            }
            return new ShardDecision(false, 0);
        }

        // N ≤ 1 时分片永远比单片贵（K=1，router 白加一层），直接不分片
        if (fields.size() <= 1) {
            return new ShardDecision(false, 0);
        }

        int singleBody = estimateSingleBody(fields, isGetter);
        if (singleBody <= FREQ_INLINE_SIZE) {
            return new ShardDecision(false, 0);
        }

        int caseBytes = isGetter ? GET_CASE_BYTES : SET_CASE_BYTES;

        int bestShift = 5;
        int bestTotal = Integer.MAX_VALUE;
        boolean anyValid = false;
        for (int shift = 2; shift <= 7; shift++) {
            int S = 1 << shift;
            int K = (fields.size() + S - 1) / S;
            int maxLeaf = 21 + S * (4 + caseBytes);
            if (maxLeaf > 2 * FREQ_INLINE_SIZE) continue;
            // getter router ≈ 27 + 11K, setter router ≈ 33 + 12K（多一个 value aload）
            int router = isGetter ? (27 + 11 * K) : (33 + 12 * K);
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

    /** 单片不分片时的硬触发阈值（保留给旧调用点，与动态计算结果对齐）。 */
    static boolean shouldShard(List<FieldAccessMeta> fields, boolean isGetter) {
        return decide(fields, isGetter).shouldShard;
    }

    /** 动态计算后的片宽 shift。 */
    static int shardShiftFor(List<FieldAccessMeta> fields, boolean isGetter) {
        return decide(fields, isGetter).shardShift;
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

    // ======================== 通用 get ========================

    static void defineGet(ByteCodeSkeleton skeleton, Class<?> targetClass,
                          List<FieldAccessMeta> fields) {
        if (!shouldShard(fields, true)) {
            skeleton.defineMethod("get", Object.class, new Class<?>[]{int.class, Object.class},
                    new FieldGetterByteCode(targetClass, fields));
            return;
        }

        int shift = shardShiftFor(fields, true);
        skeleton.defineMethod("get", Object.class, new Class<?>[]{int.class, Object.class},
                new GetRouterBody(targetClass, fields, shift));
        createGetLeaves(skeleton, targetClass, fields, shift);
    }

    // ======================== 通用 set ========================

    static void defineSet(ByteCodeSkeleton skeleton, Class<?> targetClass,
                          List<FieldAccessMeta> fields) {
        if (!shouldShard(fields, false)) {
            skeleton.defineMethod("set", void.class, new Class<?>[]{int.class, Object.class, Object.class},
                    new FieldSetterByteCode(targetClass, fields));
            return;
        }

        // 全部字段不可写：只留兜底
        long writableCount = fields.stream().filter(FieldAccessMeta::writable).count();
        if (writableCount == 0) {
            skeleton.defineMethod("set", void.class, new Class<?>[]{int.class, Object.class, Object.class},
                    new NoWritableBody());
            return;
        }

        int shift = shardShiftFor(fields, false);
        skeleton.defineMethod("set", void.class, new Class<?>[]{int.class, Object.class, Object.class},
                new SetRouterBody(targetClass, fields, shift));
        createSetLeaves(skeleton, targetClass, fields, shift);
    }

    // ======================== 叶子生成 ========================

    private static void createGetLeaves(ByteCodeSkeleton skeleton, Class<?> targetClass,
                                        List<FieldAccessMeta> fields, int shift) {
        int from = 0;
        while (from < fields.size()) {
            int currentShard = from >>> shift;
            int to = from + 1;
            while (to < fields.size() && (to >>> shift) == currentShard) {
                to++;
            }
            List<FieldAccessMeta> slice = fields.subList(from, to);
            MethodBodyWriter body = new FieldGetterByteCode(targetClass, from, slice, true);
            skeleton.definePrivateMethod(GET_LEAF + currentShard, Object.class,
                    new Class<?>[]{int.class, targetClass}, body);
            from = to;
        }
    }

    private static void createSetLeaves(ByteCodeSkeleton skeleton, Class<?> targetClass,
                                        List<FieldAccessMeta> fields, int shift) {
        int from = 0;
        while (from < fields.size()) {
            int currentShard = from >>> shift;
            int to = from + 1;
            while (to < fields.size() && (to >>> shift) == currentShard) {
                to++;
            }
            List<FieldAccessMeta> slice = fields.subList(from, to);
            boolean hasWritable = slice.stream().anyMatch(FieldAccessMeta::writable);
            if (!hasWritable) {
                from = to;
                continue;
            }
            MethodBodyWriter body = new FieldSetterByteCode(targetClass, from, slice, true);
            skeleton.definePrivateMethod(SET_LEAF + currentShard, void.class,
                    new Class<?>[]{int.class, targetClass, Object.class}, body);
            from = to;
        }
    }

    // ======================== Router 辅助 ========================

    private static List<Integer> shardNumbers(List<FieldAccessMeta> fields, int shift) {
        List<Integer> shards = new ArrayList<>();
        for (int i = 0; i < fields.size(); ) {
            int currentShard = i >>> shift;
            boolean hasWritable = false;
            while (i < fields.size() && (i >>> shift) == currentShard) {
                if (fields.get(i).writable()) hasWritable = true;
                i++;
            }
            if (hasWritable) shards.add(currentShard);
        }
        return shards;
    }

    private static int countOf(List<FieldAccessMeta> fields, int shift) {
        int first = 0 >>> shift;
        int last = (fields.size() - 1) >>> shift;
        return last - first + 1;
    }

    // ======================== Router 体 ========================

    /** get router：实例 checkcast + 高位选叶子。把 checkcast 后的实例直接存 slot 2（叶子签名 slot 2 正是 TargetClass）。 */
    private static final class GetRouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<FieldAccessMeta> fields;
        private final int shift;

        GetRouterBody(Class<?> targetClass, List<FieldAccessMeta> fields, int shift) {
            this.targetClass = targetClass;
            this.fields = fields;
            this.shift = shift;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(2, targetClass);

            int count = countOf(fields, shift);

            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) labels[i] = e.newLabel();

            e.load(1, int.class);
            e.pushInt(shift);
            e.unsignedShiftRight();
            e.tableSwitch(0, count - 1, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(2, targetClass);
                e.invokeSelfPrivate(GET_LEAF + i, Object.class, int.class, targetClass);
                e.returnValue(Object.class);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
        }
    }

    /**
     * set router：实例 checkcast + 高位选叶子。
     * 注意：某些高位桶可能全是 final 字段，router 的 tableswitch 只包含含可写字段的 shard。
     */
    private static final class SetRouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<FieldAccessMeta> fields;
        private final int shift;

        SetRouterBody(Class<?> targetClass, List<FieldAccessMeta> fields, int shift) {
            this.targetClass = targetClass;
            this.fields = fields;
            this.shift = shift;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            // set 叶子签名 slot 2 = TargetClass, slot 3 = Object value
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(2, targetClass);

            List<Integer> shards = shardNumbers(fields, shift);
            if (shards.isEmpty()) {
                e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
                return;
            }

            int first = shards.get(0);
            int last = shards.get(shards.size() - 1);
            int count = last - first + 1;

            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) labels[i] = e.newLabel();

            e.load(1, int.class);
            e.pushInt(shift);
            e.unsignedShiftRight();
            e.tableSwitch(first, last, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                int shardNum = first + i;
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(2, targetClass);
                e.load(3, Object.class);
                e.invokeSelfPrivate(SET_LEAF + shardNum, void.class,
                        new Class<?>[]{int.class, targetClass, Object.class});
                e.returnValue(void.class);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
        }
    }

    /** 全部字段不可写时 set 入口的兜底方法体。 */
    private static final class NoWritableBody implements MethodBodyWriter {
        @Override
        public void write(ByteCodeEmitter e) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX);
        }
    }
}
