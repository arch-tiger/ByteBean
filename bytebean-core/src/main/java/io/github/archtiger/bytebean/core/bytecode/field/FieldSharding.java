package io.github.archtiger.bytebean.core.bytecode.field;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 字段通用 get / set 的高位分片生成器。
 * <p>
 * 与 {@link io.github.archtiger.bytebean.core.bytecode.method.MethodSharding} 同构：
 * 超过阈值时拆成「公开 router + 私有叶子」，router 只做一次 checkcast + 高位选叶子，
 * 叶子内部直接 tableswitch 分派。阈值 48、片宽 32（shardShift=5），与方法域一致。
 * <p>
 * 只分片通用 get / set，特化 getter / setter 覆盖子集，单片体积天然可内联。
 */
final class FieldSharding {

    /** 分片触发阈值：超过此数量才启用分片。可由 {@code bytebean.shard.threshold} 覆盖。 */
    private static final int shardThreshold = Integer.getInteger("bytebean.shard.threshold", 48);

    /** 每片最多 2^shift 个连续索引。 */
    private static final int shardShift = Integer.getInteger("bytebean.shard.shift", 5);

    /** get 叶子命名前缀。 */
    private static final String GET_LEAF = "bytebean$fieldget$";

    /** set 叶子命名前缀。 */
    private static final String SET_LEAF = "bytebean$fieldset$";

    private FieldSharding() {
    }

    static boolean shouldShard(int fieldCount) {
        return shardThreshold > 0 && fieldCount > shardThreshold;
    }

    // ======================== 通用 get ========================

    /**
     * 生成通用 get 的 router 与私有叶子。
     * router 签名: Object get(int, Object)
     * 叶子签名: Object xxx(int, TargetClass) —— 已强转的实例
     */
    static void defineGet(ByteCodeSkeleton skeleton, Class<?> targetClass,
                          List<FieldAccessMeta> fields) {
        if (!shouldShard(fields.size())) {
            skeleton.defineMethod("get", Object.class, new Class<?>[]{int.class, Object.class},
                    new FieldGetterByteCode(targetClass, fields));
            return;
        }

        // router
        skeleton.defineMethod("get", Object.class, new Class<?>[]{int.class, Object.class},
                new GetRouterBody(targetClass, fields));

        // 按 index >>> shardShift 切片生成叶子
        createGetLeaves(skeleton, targetClass, fields);
    }

    /**
     * 生成通用 set 的 router 与私有叶子。
     * router 签名: void set(int, Object, Object)
     * 叶子签名: void xxx(int, TargetClass, Object) —— 已强转的实例 + 原始 value
     */
    static void defineSet(ByteCodeSkeleton skeleton, Class<?> targetClass,
                          List<FieldAccessMeta> fields) {
        if (!shouldShard(fields.size())) {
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

        // router
        skeleton.defineMethod("set", void.class, new Class<?>[]{int.class, Object.class, Object.class},
                new SetRouterBody(targetClass, fields));

        // 按 index >>> shardShift 切片生成叶子（含不可写字段，叶子内部自行过滤）
        createSetLeaves(skeleton, targetClass, fields);
    }

    // ======================== 叶子生成 ========================

    private static void createGetLeaves(ByteCodeSkeleton skeleton, Class<?> targetClass,
                                        List<FieldAccessMeta> fields) {
        int from = 0;
        while (from < fields.size()) {
            int currentShard = from >>> shardShift;
            int to = from + 1;
            while (to < fields.size() && (to >>> shardShift) == currentShard) {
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
                                        List<FieldAccessMeta> fields) {
        int from = 0;
        while (from < fields.size()) {
            int currentShard = from >>> shardShift;
            int to = from + 1;
            while (to < fields.size() && (to >>> shardShift) == currentShard) {
                to++;
            }
            List<FieldAccessMeta> slice = fields.subList(from, to);
            // 切片内必须有可写字段，否则不生成叶子（router 不会路由到一个全 final 的高位桶）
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

    // ======================== 辅助：分片边界 ========================

    private static int firstShard(List<FieldAccessMeta> fields) {
        return 0 >>> shardShift;
    }

    private static int lastShard(List<FieldAccessMeta> fields) {
        return (fields.size() - 1) >>> shardShift;
    }

    private static List<Integer> shardNumbers(List<FieldAccessMeta> fields) {
        // 收集所有需要的 shard 编号：全 get，或 set 中含可写字段的
        List<Integer> shards = new ArrayList<>();
        for (int i = 0; i < fields.size(); ) {
            int currentShard = i >>> shardShift;
            boolean hasWritable = false;
            while (i < fields.size() && (i >>> shardShift) == currentShard) {
                if (fields.get(i).writable()) hasWritable = true;
                i++;
            }
            if (hasWritable) shards.add(currentShard);
        }
        return shards;
    }

    // ======================== Router 体 ========================

    /** get router：实例 checkcast + 高位选叶子。 */
    private static final class GetRouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<FieldAccessMeta> fields;

        GetRouterBody(Class<?> targetClass, List<FieldAccessMeta> fields) {
            this.targetClass = targetClass;
            this.fields = fields;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            // slot 2 = instance → checkcast → slot 3
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(3, targetClass);

            int first = firstShard(fields);
            int last = lastShard(fields);
            int count = last - first + 1;

            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) labels[i] = e.newLabel();

            e.load(1, int.class);
            e.pushInt(shardShift);
            e.unsignedShiftRight();
            e.tableSwitch(first, first + count - 1, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(3, targetClass);
                e.invokeSelfPrivate(GET_LEAF + (first + i), Object.class, int.class, targetClass);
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

        SetRouterBody(Class<?> targetClass, List<FieldAccessMeta> fields) {
            this.targetClass = targetClass;
            this.fields = fields;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            // slot 2 = instance → checkcast → slot 4；slot 3 = value
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);

            List<Integer> shards = shardNumbers(fields);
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
            e.pushInt(shardShift);
            e.unsignedShiftRight();
            e.tableSwitch(first, last, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                int shardNum = first + i;
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(4, targetClass);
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
