package io.github.archtiger.bytebean.core.internal.bytecode;

import org.objectweb.asm.Label;

import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

/**
 * 三域共用分片策略：按真实指令字节长度决策，统一属性覆盖与调试输出。
 * <p>
 * 规则：N ≤ 1 或单片体 ≤ {@link #FREQ_INLINE_SIZE}(325) 不分片；否则枚举 shift=2..7，
 * 跳过叶体超过 325 的候选；优先选 router 与叶体均 ≤ 325 且总展开成本最小的片宽，
 * 总展开成本按 router + 全部叶子之和 + 叶子数 × 固定调用开销计，平局偏好叶子数更少者。
 * 显式设置正 shift 属性时直接采用该片宽。
 * <p>
 * 属性覆盖：{@code bytebean.shard.<domain>.threshold} / {@code bytebean.shard.<domain>.shift}
 * 优先于全局 {@code bytebean.shard.threshold} / {@code bytebean.shard.shift}；
 * 调试输出开关 {@code bytebean.shard.debug}。
 */
public final class ShardingSupport {

    /**
     * JIT FreqInlineSize 默认值，可由 {@code bytebean.inline.size} 覆盖。
     */
    public static final int FREQ_INLINE_SIZE = Integer.getInteger("bytebean.inline.size", 325);

    private static final int MIN_SHIFT = 2;
    private static final int MAX_SHIFT = 7;
    private static final int DEFAULT_OVERRIDE_SHIFT = 5;
    private static final int LEAF_CALL_PENALTY = 16;

    private static final System.Logger LOG = System.getLogger(ShardingSupport.class.getName());

    private ShardingSupport() {
    }

    public static final class Decision {
        public final boolean shouldShard;
        public final int shift;

        Decision(boolean shouldShard, int shift) {
            this.shouldShard = shouldShard;
            this.shift = shift;
        }
    }

    /**
     * 指定片宽下全部叶子的字节统计。
     *
     * @param max   最大叶子体字节数
     * @param sum   全部叶子体字节数之和
     * @param count 叶子数量
     */
    public record LeafSummary(int max, int sum, int count) {
    }

    /**
     * tableswitch 的默认分支与叶子标签。
     *
     * @param defaultLabel 默认分支标签
     * @param labels       按索引顺序排列的分支标签
     */
    public record SwitchLabels(ByteCodeLabel defaultLabel, ByteCodeLabel[] labels) {
    }

    /**
     * 返回指定下标所在分片的结束下标（不含）。
     *
     * @param items 有序成员列表
     * @param from  当前分片起始下标
     * @param shift 片宽
     * @return 当前分片的结束下标
     */
    public static int shardEnd(List<?> items, int from, int shift) {
        int currentShard = from >>> shift;
        int to = from + 1;
        while (to < items.size() && (to >>> shift) == currentShard) {
            to++;
        }
        return to;
    }

    /**
     * 发射高位选叶子的 router tableswitch 前导，索引先右移 shift 位。
     *
     * @param e     字节码写入器
     * @param count 叶子数量
     * @param shift 片宽
     * @return 默认分支与叶子标签
     */
    public static SwitchLabels emitHighShardSwitch(ByteCodeEmitter e, int count, int shift) {
        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = newLabels(e, count);
        e.load(1, int.class);
        e.pushInt(shift);
        e.unsignedShiftRight();
        e.tableSwitch(0, count - 1, defaultLabel, labels);
        return new SwitchLabels(defaultLabel, labels);
    }

    /**
     * 发射单片体内按全局索引直接分派的 tableswitch 前导。
     *
     * @param e     字节码写入器
     * @param low   最小索引
     * @param count 分支数量
     * @return 默认分支与叶子标签
     */
    public static SwitchLabels emitIndexSwitch(ByteCodeEmitter e, int low, int count) {
        e.load(1, int.class);
        ByteCodeLabel defaultLabel = e.newLabel();
        ByteCodeLabel[] labels = newLabels(e, count);
        e.tableSwitch(low, low + count - 1, defaultLabel, labels);
        return new SwitchLabels(defaultLabel, labels);
    }

    /**
     * 公开入口强转实例并返回可用 slot；叶子入口 slot 2 已是目标类型时直接复用。
     *
     * @param e                     字节码写入器
     * @param targetClass           目标类
     * @param targetInstanceAtSlot2 slot 2 是否已是目标类型
     * @return 实例所在 slot
     */
    public static int instanceSlotOf(ByteCodeEmitter e, Class<?> targetClass, boolean targetInstanceAtSlot2) {
        if (targetInstanceAtSlot2) {
            return 2;
        }
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(3, targetClass);
        return 3;
    }

    /**
     * 发射单索引等值校验，返回索引不匹配时跳转的标签。
     *
     * @param e             字节码写入器
     * @param expectedIndex 唯一合法索引
     * @return 索引不匹配分支标签
     */
    public static ByteCodeLabel emitSingleIndexCheck(ByteCodeEmitter e, int expectedIndex) {
        ByteCodeLabel invalidLabel = e.newLabel();
        e.load(1, int.class);
        e.pushInt(expectedIndex);
        e.ifIntNotEqual(invalidLabel);
        return invalidLabel;
    }

    /**
     * 创建 count 个未打点的分支标记。
     *
     * @param e     字节码写入器
     * @param count 标记数量
     * @return 新建的标记数组
     */
    public static ByteCodeLabel[] newLabels(ByteCodeEmitter e, int count) {
        ByteCodeLabel[] labels = new ByteCodeLabel[count];
        for (int i = 0; i < count; i++) {
            labels[i] = e.newLabel();
        }
        return labels;
    }

    /**
     * @param domain 字段 / 方法 / 构造器域标识，用于属性覆盖与调试输出
     * @param count  本入口覆盖的成员数
     * @param single 单片体真实字节数（仅动态决策时求值）
     * @param leaves 指定 shift 下全部叶子的字节统计
     * @param router 指定 shift 下 router 体字节数
     */
    public static Decision decide(String domain, int count,
                                  IntSupplier single,
                                  IntFunction<LeafSummary> leaves,
                                  IntUnaryOperator router) {
        int threshold = readOverride("bytebean.shard." + domain + ".threshold", "bytebean.shard.threshold");
        int shiftOverride = readOverride("bytebean.shard." + domain + ".shift", "bytebean.shard.shift");
        if (threshold > 0) {
            if (count > threshold) {
                int shift = shiftOverride > 0 ? shiftOverride : DEFAULT_OVERRIDE_SHIFT;
                log(domain, count, -1, true, shift);
                return new Decision(true, shift);
            }
            log(domain, count, -1, false, 0);
            return new Decision(false, 0);
        }
        if (count <= 1) {
            log(domain, count, -1, false, 0);
            return new Decision(false, 0);
        }
        int singleBody = single.getAsInt();
        if (singleBody <= FREQ_INLINE_SIZE) {
            log(domain, count, singleBody, false, 0);
            return new Decision(false, 0);
        }
        if (shiftOverride > 0) {
            log(domain, count, singleBody, true, shiftOverride);
            return new Decision(true, shiftOverride);
        }

        int bestShift = -1;
        long bestCost = Long.MAX_VALUE;
        int bestLeaves = Integer.MAX_VALUE;
        boolean bestRouterOk = false;
        for (int shift = MIN_SHIFT; shift <= MAX_SHIFT; shift++) {
            LeafSummary summary = leaves.apply(shift);
            if (summary.max() > FREQ_INLINE_SIZE) {
                continue;
            }
            int routerBody = router.applyAsInt(shift);
            long cost = (long) routerBody + summary.sum()
                    + (long) summary.count() * LEAF_CALL_PENALTY;
            boolean routerOk = routerBody <= FREQ_INLINE_SIZE;
            boolean better = bestShift < 0
                    || (routerOk && !bestRouterOk)
                    || (routerOk == bestRouterOk
                    && (cost < bestCost || (cost == bestCost && summary.count() < bestLeaves)));
            if (better) {
                bestShift = shift;
                bestCost = cost;
                bestLeaves = summary.count();
                bestRouterOk = routerOk;
            }
        }
        if (bestShift < 0) {
            log(domain, count, singleBody, false, 0);
            return new Decision(false, 0);
        }
        log(domain, count, singleBody, true, bestShift);
        return new Decision(true, bestShift);
    }

    /**
     * 统计方法体写入器发出的真实指令字节数（常量池下标按 LDC_W 上限计）。
     */
    public static int measure(MethodBodyWriter body) {
        CodeLengthEmitter emitter = new CodeLengthEmitter();
        body.write(emitter);
        return emitter.length;
    }

    private static int readOverride(String domainKey, String globalKey) {
        String v = System.getProperty(domainKey);
        if (v != null) {
            return Integer.parseInt(v);
        }
        return Integer.getInteger(globalKey, -1);
    }

    private static void log(String domain, int count, int singleBody, boolean shard, int shift) {
        if (!Boolean.getBoolean("bytebean.shard.debug")) {
            return;
        }
        if (shard) {
            LOG.log(System.Logger.Level.INFO, "shard[" + domain + "] n=" + count
                    + " single=" + singleBody + " shard=true shift=" + shift);
        } else {
            LOG.log(System.Logger.Level.INFO, "shard[" + domain + "] n=" + count
                    + " single=" + singleBody + " shard=false");
        }
    }

    /**
     * 只累计指令长度、不产生真实字节码的发射器。
     */
    private static final class CodeLengthEmitter implements ByteCodeEmitter {

        private int length;

        @Override
        public ByteCodeLabel newLabel() {
            return new ByteCodeLabel(new Label());
        }

        @Override
        public void mark(ByteCodeLabel label) {
            // 跳转指令为定长 16 位偏移，标记位置不影响长度统计
        }

        @Override
        public void load(int slot, Class<?> type) {
            length += varInsnBytes(slot);
        }

        @Override
        public void store(int slot, Class<?> type) {
            length += varInsnBytes(slot);
        }

        @Override
        public void getField(Class<?> owner, String name, Class<?> type) {
            length += 3;
        }

        @Override
        public void putField(Class<?> owner, String name, Class<?> type) {
            length += 3;
        }

        @Override
        public void checkCast(Class<?> type) {
            length += 3;
        }

        @Override
        public void box(Class<?> type) {
            if (type.isPrimitive()) {
                length += 3;
            }
        }

        @Override
        public void unbox(Class<?> type) {
            if (type.isPrimitive()) {
                length += 6;
            }
        }

        @Override
        public void unboxOrCast(Class<?> type) {
            if (type.isPrimitive()) {
                length += 6;
            } else if (type != Object.class) {
                length += 3;
            }
        }

        @Override
        public void tableSwitch(int low, int high, ByteCodeLabel dflt, ByteCodeLabel[] labels) {
            int padding = (4 - ((length + 1) % 4)) % 4;
            length += 1 + padding + 12 + 4 * labels.length;
        }

        @Override
        public void unsignedShiftRight() {
            length += 1;
        }

        @Override
        public void invokeSelfPrivate(String methodName, Class<?> returnType, Class<?>... parameterTypes) {
            length += 3;
        }

        @Override
        public void returnValue(Class<?> type) {
            length += 1;
        }

        @Override
        public void throwInvalidIndexViaFactory(String messagePrefix) {
            // ldc(string) 按常量池下标超 255 的 LDC_W 上限计
            length += 3 + 1 + 3 + 1;
        }

        @Override
        public void throwIllegalArgument(String message) {
            length += 3 + 1 + 3 + 3 + 1;
        }

        @Override
        public void newObject(Class<?> type) {
            length += 3;
        }

        @Override
        public void dup() {
            length += 1;
        }

        @Override
        public void pushInt(int value) {
            if (value >= -1 && value <= 5) {
                length += 1;
            } else if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE) {
                length += 2;
            } else if (value >= Short.MIN_VALUE && value <= Short.MAX_VALUE) {
                length += 3;
            } else {
                length += 3;
            }
        }

        @Override
        public void arrayLoad(Class<?> elementType) {
            length += 1;
        }

        @Override
        public void ifIntNotEqual(ByteCodeLabel target) {
            length += 3;
        }

        @Override
        public void ifIntLessThan(ByteCodeLabel target) {
            length += 3;
        }

        @Override
        public void ifIntGreaterThan(ByteCodeLabel target) {
            length += 3;
        }

        @Override
        public void getStaticField(Class<?> owner, String name, Class<?> type) {
            length += 3;
        }

        @Override
        public void invokeSelfPublic(String methodName, Class<?> returnType, Class<?>... parameterTypes) {
            length += 3;
        }

        @Override
        public void invokeConstructor(Class<?> owner, Class<?>... parameterTypes) {
            length += 3;
        }

        @Override
        public void pushNull() {
            length += 1;
        }

        @Override
        public void invokeMethod(Class<?> owner, String name, Class<?> returnType, Class<?>... parameterTypes) {
            length += owner.isInterface() ? 5 : 3;
        }

        private static int varInsnBytes(int slot) {
            if (slot > 255) {
                return 4;
            }
            return slot <= 3 ? 1 : 2;
        }
    }
}
