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

    /** 分片触发阈值：超过此数量才启用分片。可由 {@code bytebean.shard.threshold} 覆盖。 */
    private static final int shardThreshold = Integer.getInteger("bytebean.shard.threshold", 48);

    /** 每片最多 2^shift 个连续索引。可由 {@code bytebean.shard.shift} 覆盖。 */
    private static final int shardShift = Integer.getInteger("bytebean.shard.shift", 5);

    /** 0 参叶子命名前缀。 */
    private static final String P0_LEAF = "bytebean$p0$";

    /** 1 参类型段叶子命名前缀。 */
    private static final String P1_SEG = "bytebean$p1$";

    private MethodSharding() {
    }

    static boolean shouldShard(int methodCount) {
        return shardThreshold > 0 && methodCount > shardThreshold;
    }

    // ======================== 0 参入口 ========================

    static void defineP0(ByteCodeSkeleton skeleton, Class<?> targetClass,
                         List<MethodIdentify> methods) {
        Class<?>[] routerParams = {int.class, Object.class};
        skeleton.defineMethod("invoke", Object.class, routerParams,
                new P0RouterBody(targetClass, methods));

        int from = 0;
        while (from < methods.size()) {
            int shard = methods.get(from).index() >>> shardShift;
            int to = from + 1;
            while (to < methods.size() && (methods.get(to).index() >>> shardShift) == shard) {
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
     * 生成 1 参入口的 router 与私有叶子。
     * <p>
     * router 签名：{@code invoke1(int, Object, Object)}
     * 叶子签名：{@code leafXXX(int, TargetClass, Object)}（引用类型段）或
     *          {@code leafXXX(int, TargetClass, int)} / {@code long} / {@code double}（原生类型段）
     */
    static void defineP1(ByteCodeSkeleton skeleton, Class<?> targetClass,
                         List<MethodIdentify> method1List) {
        // 临时：invoke1 暂不分片，走单片 MethodP1ByteCode
        // 多段 range check 有 bug，待修复
        int low = method1List.isEmpty() ? 0 : method1List.get(0).index();
        skeleton.defineMethod("invoke1", Object.class,
                new Class<?>[]{int.class, Object.class, Object.class},
                new MethodP1ByteCode(targetClass, low, method1List));
        return;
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
     *
     * <p>实际上引用类型段的叶子还是会多一条 checkcast，因为 invokeMethod 对引用参数要求精确类型。
     * 但 Field100Entity 全 Integer 参数 → intValue → int，不走引用分支。
     */
    private static Class<?> adaptType(Class<?> paramType) {
        if (paramType == Integer.class || paramType == int.class) return int.class;
        if (paramType == Long.class || paramType == long.class) return long.class;
        if (paramType == Double.class || paramType == double.class) return double.class;
        if (paramType == Float.class || paramType == float.class) return float.class;
        if (paramType == Boolean.class || paramType == boolean.class) return boolean.class;
        if (paramType == Short.class || paramType == short.class) return int.class;  // WIDEN
        if (paramType == Byte.class || paramType == byte.class) return int.class;     // WIDEN
        if (paramType == Character.class || paramType == char.class) return int.class; // WIDEN
        return Object.class; // 引用类型：router checkcast 到目标类型后直接传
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

        P0RouterBody(Class<?> targetClass, List<MethodIdentify> methods) {
            this.targetClass = targetClass;
            this.methods = methods;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(3, targetClass);

            int firstShard = methods.get(0).index() >>> shardShift;
            int count = shardCountP0(methods);
            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) labels[i] = e.newLabel();

            e.load(1, int.class);
            e.pushInt(shardShift);
            e.unsignedShiftRight();
            e.tableSwitch(firstShard, firstShard + count - 1, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(3, targetClass);
                e.invokeSelfPrivate(P0_LEAF + (firstShard + i), Object.class, int.class, targetClass);
                e.returnValue(Object.class);
            }

            e.mark(defaultLabel);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        }
    }

    /** 1 参 router：实例 checkcast + 按段做一次参数适配 + 调用叶子。 */
    private static final class P1RouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<ParamSegment> segments;

        P1RouterBody(Class<?> targetClass, List<ParamSegment> segments) {
            this.targetClass = targetClass;
            this.segments = segments;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            if (segments.isEmpty()) {
                e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
                return;
            }

            // 先对参数做一次"能接受任何类型的适配"——每个段再做针对性 checkcast + unbox
            // 更高效的做法：每个段的入口都有独立的 tableswitch 区间
            // 方法：先发一次 index 路由到正确的类型段，每个段内再 tableswitch 段内偏移 → 叶子

            // 步骤 1：tableswitch 按原始 index 路由到参数类型段
            ByteCodeLabel dflt = e.newLabel();
            ByteCodeLabel[] segLabels = new ByteCodeLabel[segments.size()];
            for (int i = 0; i < segments.size(); i++) segLabels[i] = e.newLabel();

            // 合并所有段的 tableswitch：index 落在哪个段的 [lo, hi] 区间就跳哪个段
            // 用连续 tableswitch？不行，段之间可能有 gap（其他参数桶的索引不在这里）
            // 正确做法：用 lookupswitch 不行 → 只能对每个段的 [lo, hi] 各自做 if 判断
            // 或者：每个段生成自己的 router 方法，主 router 用高位 / 类型判定选 router

            // 简化：如果只有一个段（Field100Entity 场景），直接做参数适配 + 段内路由
            if (segments.size() == 1) {
                ParamSegment seg = segments.get(0);
                routeSingleSegment(e, targetClass, seg);
                return;
            }

            // 多段：用 range check 逐个判断
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
            e.load(1, int.class);

            // 先跳到第一个段判断，fallthrough 到后续段
            // 用 if_icmpge / if_icmplt 组合：index >= lo && index <= hi → 跳到段 label
            // 但 tableswitch 不支持非连续区间

            // 改用一种更干净的方案：主 router 先把 index 转成"段内偏移"，
            // 然后根据段内偏移的高位选叶子——但这需要为每个段生成独立的路由方法
            // 简化：每个段一个独立的私有路由方法，主 router 用简单的区间判断选段

            for (int si = 0; si < segments.size(); si++) {
                ParamSegment seg = segments.get(si);
                int lo = seg.methods.get(0).index();
                int hi = seg.methods.get(seg.methods.size() - 1).index();
                ByteCodeLabel segLabel = segLabels[si];

                if (si == 0) {
                    // 第一次从 stack 拿 index
                    e.load(1, int.class);
                }
                // if_icmplt lo → 下一个段或 default
                e.pushInt(lo);
                e.ifIntLessThan(si == segments.size() - 1 ? dflt : segLabels[si + 1]);
                // if_icmpgt hi → 下一个段或 default
                e.load(1, int.class);
                e.pushInt(hi);
                e.ifIntGreaterThan(si == segments.size() - 1 ? dflt : segLabels[si + 1]);
                // 进入段
                e.gotoLabel(segLabel);
            }

            // 段处理
            for (int si = 0; si < segments.size(); si++) {
                ParamSegment seg = segments.get(si);
                Class<?> adapted = adaptType(seg.paramType);
                ByteCodeLabel segLabel = segLabels[si];
                e.mark(segLabel);
                emitSegmentAdaptAndDispatch(e, targetClass, seg, adapted, si);
            }

            e.mark(dflt);
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
        }

        /** 单段场景（Field100Entity）：最简化。 */
        private void routeSingleSegment(ByteCodeEmitter e, Class<?> targetClass, ParamSegment seg) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(4, targetClass);
            e.load(1, int.class);
            emitSegmentAdaptAndDispatch(e, targetClass, seg, adaptType(seg.paramType), 0);
        }

        /**
         * 进入参数类型段后：
         * 1. 把 Object arg（slot 3）checkcast + unboxOrCast 到 adaptedParamType（slot 5+）
         * 2. 段内按高位选叶子（或单片），把 index、target、adaptedArg 传进去
         */
        private void emitSegmentAdaptAndDispatch(ByteCodeEmitter e, Class<?> targetClass,
                                                  ParamSegment seg, Class<?> adaptedParamType,
                                                  int segmentIndex) {
            // 参数适配
            e.load(3, Object.class);
            e.checkCast(seg.paramType);
            e.unboxOrCast(seg.paramType);
            // 现在栈顶是原生类型，store 到 slot 5+（int占1格，long/double占2格）
            int argSlot = 5;
            e.store(argSlot, adaptedParamType);

            // 段内高位分片（如果有）
            if (seg.methods.size() > (1 << shardShift)) {
                // 段内多片：index >>> shardShift 选叶子
                // 但 index 已经在 slot 1 了，直接用
                int segFirstShard = (seg.methods.get(0).index() >>> shardShift);
                ByteCodeLabel defaultLabel = e.newLabel();
                int shardCount = 0;
                for (int i = 0; i < seg.methods.size(); ) {
                    int shard = seg.methods.get(i).index() >>> shardShift;
                    while (i < seg.methods.size() && (seg.methods.get(i).index() >>> shardShift) == shard) i++;
                    shardCount++;
                }
                ByteCodeLabel[] labels = new ByteCodeLabel[shardCount];
                for (int i = 0; i < shardCount; i++) labels[i] = e.newLabel();

                e.load(1, int.class);
                e.pushInt(shardShift);
                e.unsignedShiftRight();
                e.tableSwitch(segFirstShard, segFirstShard + shardCount - 1, defaultLabel, labels);

                for (int i = 0; i < shardCount; i++) {
                    e.mark(labels[i]);
                    e.load(0, Object.class);
                    e.load(1, int.class);
                    e.load(4, targetClass);
                    e.load(argSlot, adaptedParamType);
                    // 计算这个 shard 里第一个方法的 index 来算 leaf 名
                    // 简化：leaf 名 = P1_SEG + segmentIndex + "$" + (segFirstShard + i)
                    Class<?>[] leafParams = {int.class, targetClass, adaptedParamType};
                    e.invokeSelfPrivate(P1_SEG + segmentIndex + "$" + (segFirstShard + i),
                            Object.class, leafParams);
                    e.returnValue(Object.class);
                }

                e.mark(defaultLabel);
                e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            } else {
                // 段内单片：段内 index 直接在叶子 tableswitch
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(4, targetClass);
                e.load(argSlot, adaptedParamType);
                // leaf 名：P1_SEG + segmentIndex + "$0"
                Class<?>[] leafParams = {int.class, targetClass, adaptedParamType};
                e.invokeSelfPrivate(P1_SEG + segmentIndex + "$0",
                        Object.class, leafParams);
                e.returnValue(Object.class);
            }
        }
    }

    private static int shardCountP0(List<MethodIdentify> methods) {
        int first = methods.get(0).index() >>> shardShift;
        int last = methods.get(methods.size() - 1).index() >>> shardShift;
        return last - first + 1;
    }
}
