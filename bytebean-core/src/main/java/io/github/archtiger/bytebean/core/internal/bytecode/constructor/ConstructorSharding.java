package io.github.archtiger.bytebean.core.internal.bytecode.constructor;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 构造器 newInstance 的高位分片生成器。
 * <p>
 * 与 {@link io.github.archtiger.bytebean.core.internal.bytecode.field.FieldSharding} 同构：
 * 构造器单片体超 {@link #FREQ_INLINE_SIZE}(325) 时拆成「公开 router + 私有叶子」，
 * router 只做一次 tableswitch 高位选叶子，叶子内部直接 tableswitch 调用具体构造器。
 * 每个 case 字节数因构造器参数个数与类型而异，按真实分布估算。
 * <p>
 * 系统属性覆盖：{@code bytebean.shard.threshold} / {@code bytebean.shard.shift}。
 */
final class ConstructorSharding {

    private static final int FREQ_INLINE_SIZE = Integer.getInteger("bytebean.inline.size", 325);

    private static final int SHARD_THRESHOLD_OVERRIDE = Integer.getInteger("bytebean.shard.threshold", -1);
    private static final int SHARD_SHIFT_OVERRIDE = Integer.getInteger("bytebean.shard.shift", -1);

    private static final String CONSTRUCTOR_LEAF = "bytebean$ctor$";

    /** 每构造器 case 固定字节数：new(3)+dup(1)+invokespecial(3)+areturn(1) = 8。 */
    private static final int BASE_CASE = 8;
    /** 每参数固定字节数：aload_2(1)+aaload(1) = 2。 */
    private static final int BASE_PER_PARAM = 2;
    /** 基本类型拆箱：checkcast 包装类(3)+invokevirtual xxxValue(3) = 6。 */
    private static final int PRIMITIVE_CAST_BYTES = 6;
    /** 非 Object 引用类型强转：checkcast(3)。 */
    private static final int REFERENCE_CAST_BYTES = 3;
    /** 兜底分支经私有异常工厂抛出：LDC(2~3)+iload_1(1)+invokestatic(3)+athrow(1)，按上限 8 估算。 */
    private static final int DEFAULT_THROW_BYTES = 8;

    private ConstructorSharding() {
    }

    /** 单个构造器 case 字节数：按真实参数个数、类型与下标指令宽度精确计算。 */
    static int caseBytesFor(ConstructorAccessMeta cm) {
        int bytes = BASE_CASE;
        Class<?>[] parameterTypes = cm.constructor().getParameterTypes();
        for (int j = 0; j < parameterTypes.length; j++) {
            bytes += BASE_PER_PARAM + pushIntBytes(j) + unboxOrCastBytes(parameterTypes[j]);
        }
        return bytes;
    }

    private static int pushIntBytes(int value) {
        if (value >= -1 && value <= 5) {
            return 1;
        }
        if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE) {
            return 2;
        }
        return 3;
    }

    private static int unboxOrCastBytes(Class<?> type) {
        if (type.isPrimitive()) {
            return PRIMITIVE_CAST_BYTES;
        }
        return type == Object.class ? 0 : REFERENCE_CAST_BYTES;
    }

    /** 单片 tableswitch 方法体：iload_1 + tableswitch + cases + default；tableswitch 后补 2 字节对齐。 */
    private static int tableswitchBodyBytes(int count, int caseTotal) {
        int switchBytes = 1 + 2 + 12 + 4 * count;
        return 1 + switchBytes + caseTotal + DEFAULT_THROW_BYTES;
    }

    /** 估算未分片 newInstance(int, Object...) 方法体字节数（基于真实参数分布）。 */
    static int estimateSingleBody(List<ConstructorAccessMeta> constructors) {
        int count = constructors.size();
        if (count == 0) return 0;
        if (count == 1) return caseBytesFor(constructors.get(0));
        int caseTotal = 0;
        for (ConstructorAccessMeta cm : constructors) {
            caseTotal += caseBytesFor(cm);
        }
        return tableswitchBodyBytes(count, caseTotal);
    }

    /** 按真实高位切片计算某 shift 下的最大 leaf 体字节数。 */
    private static int estimateMaxLeaf(List<ConstructorAccessMeta> constructors, int shift) {
        int shardSize = 1 << shift;
        int maxLeaf = 0;
        for (int from = 0; from < constructors.size(); from += shardSize) {
            int to = Math.min(from + shardSize, constructors.size());
            int caseTotal = 0;
            for (int i = from; i < to; i++) {
                caseTotal += caseBytesFor(constructors.get(i));
            }
            int body = tableswitchBodyBytes(to - from, caseTotal);
            if (body > maxLeaf) maxLeaf = body;
        }
        return maxLeaf;
    }

    /** router 方法体：入口移位 + tableswitch + K 个转发分支 + default。 */
    private static int routerBodyBytes(int shift, int leafCount) {
        int prefix = 1 + pushIntBytes(shift) + 1;
        int padding = (4 - ((prefix + 1) % 4)) % 4;
        int switchBytes = 1 + padding + 12 + 4 * leafCount;
        // 每个叶子分支：aload_0(1)+iload_1(1)+aload_2(1)+invokespecial(3)+areturn(1) = 7
        int branches = 7 * leafCount;
        return prefix + switchBytes + branches + DEFAULT_THROW_BYTES;
    }

    /** 动态决定是否分片与片宽 shift（基于真实参数分布）。 */
    static ShardDecision decide(List<ConstructorAccessMeta> constructors) {
        if (SHARD_THRESHOLD_OVERRIDE > 0) {
            if (constructors.size() > SHARD_THRESHOLD_OVERRIDE) {
                int shift = SHARD_SHIFT_OVERRIDE > 0 ? SHARD_SHIFT_OVERRIDE : 5;
                return new ShardDecision(true, shift);
            }
            return new ShardDecision(false, 0);
        }

        // N ≤ 1 时分片永远比单片贵（K=1，router 白加一层），直接不分片
        if (constructors.size() <= 1) {
            return new ShardDecision(false, 0);
        }

        int singleBody = estimateSingleBody(constructors);
        if (singleBody <= FREQ_INLINE_SIZE) {
            return new ShardDecision(false, 0);
        }

        int bestShift = 5;
        int bestTotal = Integer.MAX_VALUE;
        boolean anyValid = false;
        for (int shift = 2; shift <= 7; shift++) {
            int S = 1 << shift;
            int K = (constructors.size() + S - 1) / S;
            int maxLeaf = estimateMaxLeaf(constructors, shift);
            // 构造器 leaf case 字节数大，严格卡 FREQ_INLINE_SIZE 保证 JIT 可内联
            if (maxLeaf > FREQ_INLINE_SIZE) continue;
            int router = routerBodyBytes(shift, K);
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

    static boolean shouldShard(List<ConstructorAccessMeta> constructors) {
        return decide(constructors).shouldShard;
    }

    static int shardShiftFor(List<ConstructorAccessMeta> constructors) {
        return decide(constructors).shardShift;
    }

    static final class ShardDecision {
        final boolean shouldShard;
        final int shardShift;
        ShardDecision(boolean shouldShard, int shardShift) {
            this.shouldShard = shouldShard;
            this.shardShift = shardShift;
        }
    }

    // ======================== 生成 ========================

    static void defineNewInstance(ByteCodeSkeleton skeleton, Class<?> targetClass,
                                  List<ConstructorAccessMeta> constructors) {
        // N=1 快速路径：跳过 tableswitch，直接 new + 参数 + invokespecial
        // 这是 record canonical constructor / 单构造器 Bean 场景，最常见
        if (constructors.size() == 1) {
            skeleton.defineMethod("newInstance", Object.class,
                    new Class<?>[]{int.class, Object[].class},
                    new DirectBody(targetClass, constructors.get(0)));
            return;
        }

        if (!shouldShard(constructors)) {
            skeleton.defineMethod("newInstance", Object.class,
                    new Class<?>[]{int.class, Object[].class},
                    new ConstructorByteCode(targetClass, constructors));
            return;
        }

        int shift = shardShiftFor(constructors);
        skeleton.defineMethod("newInstance", Object.class,
                new Class<?>[]{int.class, Object[].class},
                new RouterBody(targetClass, constructors, shift));
        createLeaves(skeleton, targetClass, constructors, shift);
    }

    private static void createLeaves(ByteCodeSkeleton skeleton, Class<?> targetClass,
                                     List<ConstructorAccessMeta> constructors, int shift) {
        int from = 0;
        while (from < constructors.size()) {
            int currentShard = from >>> shift;
            int to = from + 1;
            while (to < constructors.size() && (to >>> shift) == currentShard) {
                to++;
            }
            List<ConstructorAccessMeta> slice = constructors.subList(from, to);
            skeleton.definePrivateMethod(CONSTRUCTOR_LEAF + currentShard, Object.class,
                    new Class<?>[]{int.class, Object[].class},
                    new LeafBody(targetClass, from, slice));
            from = to;
        }
    }

    private static int countOf(List<ConstructorAccessMeta> constructors, int shift) {
        int first = 0 >>> shift;
        int last = (constructors.size() - 1) >>> shift;
        return last - first + 1;
    }

    // ======================== Router ========================

    private static final class RouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<ConstructorAccessMeta> constructors;
        private final int shift;

        RouterBody(Class<?> targetClass, List<ConstructorAccessMeta> constructors, int shift) {
            this.targetClass = targetClass;
            this.constructors = constructors;
            this.shift = shift;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            int count = countOf(constructors, shift);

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
                e.load(2, Object[].class);
                e.invokeSelfPrivate(CONSTRUCTOR_LEAF + i, Object.class,
                        int.class, Object[].class);
                e.returnValue(Object.class);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX);
        }
    }

    // ======================== Leaf ========================

    private static final class LeafBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final int low;
        private final List<ConstructorAccessMeta> constructors;

        LeafBody(Class<?> targetClass, int low, List<ConstructorAccessMeta> constructors) {
            this.targetClass = targetClass;
            this.low = low;
            this.constructors = constructors;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            e.load(1, int.class);

            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[constructors.size()];
            for (int i = 0; i < labels.length; i++) labels[i] = e.newLabel();

            e.tableSwitch(low, low + constructors.size() - 1, defaultLabel, labels);

            for (int i = 0; i < constructors.size(); i++) {
                Constructor<?> constructor = constructors.get(i).constructor();
                e.mark(labels[i]);

                e.newObject(targetClass);
                e.dup();

                Class<?>[] paramTypes = constructor.getParameterTypes();
                for (int j = 0; j < paramTypes.length; j++) {
                    e.load(2, Object[].class);
                    e.pushInt(j);
                    e.arrayLoad(Object.class);
                    e.unboxOrCast(paramTypes[j]);
                }

                e.invokeConstructor(targetClass, paramTypes);
                e.returnValue(Object.class);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX);
        }
    }

    // ======================== N=1 直接路径 ========================

    /**
     * 单构造器（record canonical / 单构造器 Bean）直接路径。
     * 跳过 tableswitch，不读 index，直接 new + 加载 args + invokespecial + areturn。
     * 比单片 tableswitch 版省掉 iload + switch 头 + default；即使参数多到方法体超过 325，
     * 分片也只有 K=1 的 router 白加一层，故仍走此路径。
     */
    private static final class DirectBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final ConstructorAccessMeta sole;

        DirectBody(Class<?> targetClass, ConstructorAccessMeta sole) {
            this.targetClass = targetClass;
            this.sole = sole;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            e.newObject(targetClass);
            e.dup();

            Class<?>[] paramTypes = sole.constructor().getParameterTypes();
            for (int j = 0; j < paramTypes.length; j++) {
                e.load(2, Object[].class);
                e.pushInt(j);
                e.arrayLoad(Object.class);
                e.unboxOrCast(paramTypes[j]);
            }

            e.invokeConstructor(targetClass, paramTypes);
            e.returnValue(Object.class);
        }
    }
}
