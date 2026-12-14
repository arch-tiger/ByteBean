package io.github.archtiger.bytebean.core.bytecode.method;

import io.github.archtiger.bytebean.core.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * 0 参 / 1 参方法桶的高位分片生成器。
 * <p>
 * 阈值与片宽可通过系统属性覆盖：{@code bytebean.shard.threshold}（默认 48）、
 * {@code bytebean.shard.shift}（默认 5，片宽 = 2^shift）。
 *
 * <h3>0 参入口</h3>
 * 超过阈值时按高位分片，与 setter 无关。
 *
 * <h3>1 参入口</h3>
 * 超过阈值时按参数类型段分片（MethodGroup 已按参数类型连续排序）：
 * <ol>
 *   <li>router 先完成实例强转，再按参数类型段路由；每段只做一次 {@code checkcast} +
 *       {@code unboxOrCast}，把 Object 参数转成原生值存在 router 的局部 slot 上。</li>
 *   <li>每个段对应一个私有叶子，接收已适配好的 TargetClass 实例与原生参数类型，
 *       内部直接 {@code invokeMethod}，不再做任何类型适配。</li>
 *   <li>段内方法数超过片宽时再按高位分片成多片。</li>
 * </ol>
 * 这样 Field100Entity 全 Integer 场景下，103 个 setter 只需 router 做 1 次适配，
 * 而不是每个分支重复做。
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

    /** 1 参类型段叶子命名前缀。 */
    private static final String P1_LEAF = "bytebean$p1$";

    private MethodSharding() {
    }

    /** 估算单片 invoke 方法体字节数（公开入口）。 */
    static int estimateSingleBody(List<MethodIdentify> methods, boolean isP0) {
        int N = methods.size();
        if (N == 0) return 0;
        int caseBytes = estimateMaxCaseBytes(methods);
        int header = isP0 ? 5 : 6;          // 0 参: checkcast+astore+iload = 5, 1 参: +astore4 双字节 = 6
        return header + 20 + N * (4 + caseBytes);
    }

    /** 按 {@link #FREQ_INLINE_SIZE} 动态决定是否分片与片宽 shift。 */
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
            int router = 28 + (isP0 ? 11 : 12) * K;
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

    /** 估算每 case 最大字节数——保守取最大，保证所有 leaf 体都在阈值内。 */
    private static int estimateMaxCaseBytes(List<MethodIdentify> methods) {
        // 保守值：引用类型返回非 void 的 case 字节数
        return 9;  // 1 参 setter 引用参数: aload2+aload3+checkcast+invokevirtual+aconst_null+areturn = 1+1+2+3+1+1 = 9
    }

    /** 单片不分片时的硬触发阈值（保留给旧的 P0 桶，与动态计算结果对齐）。 */
    static boolean shouldShard(List<MethodIdentify> methods, boolean isP0) {
        return decide(methods, isP0).shouldShard;
    }

    /** 动态计算后的片宽 shift。 */
    static int shardShiftFor(List<MethodIdentify> methods, boolean isP0) {
        return decide(methods, isP0).shardShift;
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
                    slice, true, Object.class);
            skeleton.definePrivateMethod(P1_LEAF + currentShard, Object.class, leafParams, body);
            from = to;
        }
    }

    /**
     * 把 1 参方法按参数类型分组，每组为一个连续段（MethodGroup 保证了连续性）。
     */
    private static List<ParamSegment> groupByParamType(List<MethodIdentify> method1List) {
        List<ParamSegment> segments = new ArrayList<>();
        if (method1List.isEmpty()) return segments;

        Class<?> currentType = method1List.get(0).access().method().getParameterTypes()[0];
        List<MethodIdentify> currentMethods = new ArrayList<>();
        currentMethods.add(method1List.get(0));

        for (int i = 1; i < method1List.size(); i++) {
            Method m = method1List.get(i).access().method();
            Class<?> pt = m.getParameterTypes()[0];
            if (pt == currentType) {
                currentMethods.add(method1List.get(i));
            } else {
                segments.add(new ParamSegment(currentType, currentMethods));
                currentType = pt;
                currentMethods = new ArrayList<>();
                currentMethods.add(method1List.get(i));
            }
        }
        segments.add(new ParamSegment(currentType, currentMethods));
        return segments;
    }

    /**
     * 叶子接收的原生类型。基本类型用其原生形态，引用类型保持 Object（叶子内部的 invokeMethod
     * 会自动 checkcast，但我们已经通过方法签名固定了目标参数类型，JVM 字节码验证器会保证安全）。
     */
    private static Class<?> adaptType(Class<?> paramType) {
        if (paramType == Integer.class || paramType == int.class) return int.class;
        if (paramType == Long.class || paramType == long.class) return long.class;
        if (paramType == Double.class || paramType == double.class) return double.class;
        if (paramType == Float.class || paramType == float.class) return float.class;
        if (paramType == Boolean.class || paramType == boolean.class) return boolean.class;
        if (paramType == Short.class || paramType == short.class) return int.class;
        if (paramType == Byte.class || paramType == byte.class) return int.class;
        if (paramType == Character.class || paramType == char.class) return int.class;
        return Object.class;
    }

    /** primitive → wrapper 映射。 */
    private static Class<?> boxedType(Class<?> primitive) {
        if (primitive == int.class) return Integer.class;
        if (primitive == long.class) return Long.class;
        if (primitive == double.class) return Double.class;
        if (primitive == float.class) return Float.class;
        if (primitive == boolean.class) return Boolean.class;
        if (primitive == short.class) return Short.class;
        if (primitive == byte.class) return Byte.class;
        if (primitive == char.class) return Character.class;
        return null;
    }

    /**
     * 一个参数类型连续段。
     */
    private static final class ParamSegment {
        final Class<?> paramType;
        final List<MethodIdentify> methods;
        ParamSegment(Class<?> t, List<MethodIdentify> m) { paramType = t; methods = m; }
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

    /**
     * 1 参 router：实例 checkcast + 高位分片。结构跟 0 参完全一致。
     */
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

    private static int shardCount(List<MethodIdentify> methods, int shift) {
        int first = methods.get(0).index() >>> shift;
        int last = methods.get(methods.size() - 1).index() >>> shift;
        return last - first + 1;
    }
}
