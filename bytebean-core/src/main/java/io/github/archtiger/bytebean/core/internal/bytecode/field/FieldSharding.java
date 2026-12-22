package io.github.archtiger.bytebean.core.internal.bytecode.field;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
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
 * 分片触发与片宽 shift 由 {@link #decide(Class, List, boolean)} 动态计算：按真实指令字节
 * 量单片体，≤ {@link ShardingSupport#FREQ_INLINE_SIZE}(325) 不分片；超阈值则枚举 shift=2..7
 * 选叶体合规且总展开成本最小的片宽。
 * <p>
 * 只分片通用 get / set，特化 getter / setter 覆盖子集，单片体积天然可内联。
 */
final class FieldSharding {

    /** get 叶子命名前缀。 */
    private static final String GET_LEAF = "bytebean$fieldget$";

    /** set 叶子命名前缀。 */
    private static final String SET_LEAF = "bytebean$fieldset$";

    private FieldSharding() {
    }

    // ======================== 动态分片决策 ========================

    /** 按真实字节长度决定是否分片与片宽 shift。 */
    static ShardingSupport.Decision decide(Class<?> targetClass, List<FieldAccessMeta> fields, boolean isGetter) {
        return ShardingSupport.decide("field", fields.size(),
                () -> ShardingSupport.measure(isGetter
                        ? new FieldGetterByteCode(targetClass, fields)
                        : new FieldSetterByteCode(targetClass, fields)),
                shift -> leafSummary(targetClass, fields, isGetter, shift),
                shift -> ShardingSupport.measure(isGetter
                        ? new GetRouterBody(targetClass, fields, shift)
                        : new SetRouterBody(targetClass, fields, shift)));
    }

    private static ShardingSupport.LeafSummary leafSummary(Class<?> targetClass, List<FieldAccessMeta> fields,
                                                           boolean isGetter, int shift) {
        int max = 0;
        int sum = 0;
        int count = 0;
        for (int from = 0; from < fields.size(); ) {
            int currentShard = from >>> shift;
            int to = from + 1;
            while (to < fields.size() && (to >>> shift) == currentShard) {
                to++;
            }
            List<FieldAccessMeta> slice = fields.subList(from, to);
            int bytes = -1;
            if (isGetter) {
                bytes = ShardingSupport.measure(new FieldGetterByteCode(targetClass, from, slice, true));
            } else if (slice.stream().anyMatch(FieldAccessMeta::writable)) {
                bytes = ShardingSupport.measure(new FieldSetterByteCode(targetClass, from, slice, true));
            }
            if (bytes >= 0) {
                max = Math.max(max, bytes);
                sum += bytes;
                count++;
            }
            from = to;
        }
        return new ShardingSupport.LeafSummary(max, sum, count);
    }

    // ======================== 通用 get ========================

    static void defineGet(ByteCodeSkeleton skeleton, Class<?> targetClass,
                          List<FieldAccessMeta> fields) {
        ShardingSupport.Decision decision = decide(targetClass, fields, true);
        if (!decision.shouldShard) {
            skeleton.defineMethod("get", Object.class, new Class<?>[]{int.class, Object.class},
                    new FieldGetterByteCode(targetClass, fields));
            return;
        }

        int shift = decision.shift;
        skeleton.defineMethod("get", Object.class, new Class<?>[]{int.class, Object.class},
                new GetRouterBody(targetClass, fields, shift));
        createGetLeaves(skeleton, targetClass, fields, shift);
    }

    // ======================== 通用 set ========================

    static void defineSet(ByteCodeSkeleton skeleton, Class<?> targetClass,
                          List<FieldAccessMeta> fields) {
        ShardingSupport.Decision decision = decide(targetClass, fields, false);
        if (!decision.shouldShard) {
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

        int shift = decision.shift;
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
            for (int i = 0; i < count; i++) {
                labels[i] = defaultLabel;
            }
            for (int shardNum : shards) {
                labels[shardNum - first] = e.newLabel();
            }

            e.load(1, int.class);
            e.pushInt(shift);
            e.unsignedShiftRight();
            e.tableSwitch(first, last, defaultLabel, labels);

            for (int shardNum : shards) {
                e.mark(labels[shardNum - first]);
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
