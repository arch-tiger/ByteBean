package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * 方法域公开入口的高位分片生成器。
 * <p>
 * 阈值与片宽可通过系统属性覆盖：{@code bytebean.shard.method.threshold} /
 * {@code bytebean.shard.method.shift}，未设时回退全局 {@code bytebean.shard.threshold} /
 * {@code bytebean.shard.shift}（默认 -1 动态计算）。
 *
 * <h3>分片入口范围</h3>
 * 五类入口参与分片：
 * <ul>
 *   <li>0 参 {@code invoke(int, Object)}（P0 桶）</li>
 *   <li>1 参 {@code invoke1(int, Object, Object)}（P1 桶）</li>
 *   <li>通用 {@code invoke(int, Object, Object...)}（全量方法）</li>
 *   <li>8 种基本类型零参定长入口 {@code <t>Invoke(int, Object)}（按返回类型筛选的 0 参段）</li>
 *   <li>字段域通用 get / set 在 {@code FieldSharding} 独立实现，本类不涉及</li>
 * </ul>
 * 其余入口（invoke2~5、变长基本类型返回 / 参数特化）覆盖方法子集，单片体积天然可内联，不分片。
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

    /** 0 参叶子命名前缀。 */
    private static final String P0_LEAF = "bytebean$p0$";

    /** 1 参叶子命名前缀。 */
    private static final String P1_LEAF = "bytebean$p1$";

    /** 通用 invoke 叶子命名前缀。 */
    private static final String GENERAL_LEAF = "bytebean$gen$";

    /** 基本类型零参定长入口叶子命名前缀。 */
    private static final String PRIMITIVE_P0_LEAF = "bytebean$prim$";

    private MethodSharding() {
    }

    // ======================== 动态分片决策 ========================

    /** 按真实字节长度决定 0 参入口是否分片与片宽 shift。 */
    static ShardingSupport.Decision decideP0(Class<?> targetClass, List<MethodIdentify> methods) {
        return ShardingSupport.decide("method", methods.size(),
                () -> ShardingSupport.measure(new MethodP0ByteCode(targetClass, methods)),
                shift -> leafSummaryP0(targetClass, methods, shift),
                shift -> ShardingSupport.measure(new P0RouterBody(targetClass, methods, shift)));
    }

    /** 按真实字节长度决定 1 参入口是否分片与片宽 shift。 */
    static ShardingSupport.Decision decideP1(Class<?> targetClass, List<MethodIdentify> methods) {
        int low = methods.isEmpty() ? 0 : methods.get(0).index();
        return ShardingSupport.decide("method", methods.size(),
                () -> ShardingSupport.measure(new MethodP1ByteCode(targetClass, low, methods)),
                shift -> leafSummaryP1(targetClass, methods, shift),
                shift -> ShardingSupport.measure(new P1RouterBody(targetClass, methods, shift)));
    }

    /** 按真实字节长度决定通用 invoke 是否分片与片宽 shift。 */
    static ShardingSupport.Decision decideGeneral(Class<?> targetClass, List<MethodIdentify> methods) {
        return ShardingSupport.decide("method", methods.size(),
                () -> ShardingSupport.measure(new MethodByteCode(targetClass, methods)),
                shift -> leafSummaryGeneral(targetClass, methods, shift),
                shift -> ShardingSupport.measure(new GeneralRouterBody(targetClass, methods, shift)));
    }

    /** 按真实字节长度决定某基本类型零参定长入口是否分片与片宽 shift。 */
    private static ShardingSupport.Decision decidePrimitiveP0(Class<?> targetClass,
                                                              List<MethodIdentify> methods,
                                                              Class<?> primitiveType) {
        int low = methods.get(0).index();
        return ShardingSupport.decide("method", methods.size(),
                () -> ShardingSupport.measure(
                        new PrimitiveP0ByteCode(targetClass, low, methods, primitiveType, false)),
                shift -> leafSummaryPrimitiveP0(targetClass, methods, primitiveType, shift),
                shift -> ShardingSupport.measure(
                        new PrimitiveP0RouterBody(targetClass, methods, primitiveType, shift)));
    }

    private static ShardingSupport.LeafSummary leafSummaryP0(Class<?> targetClass,
                                                             List<MethodIdentify> methods, int shift) {
        int max = 0;
        int sum = 0;
        int count = 0;
        for (List<MethodIdentify> slice : splitShards(methods, shift)) {
            if (slice.size() <= 1) {
                continue;
            }
            int bytes = ShardingSupport.measure(
                    new MethodP0ByteCode(targetClass, slice.get(0).index(), slice, true));
            max = Math.max(max, bytes);
            sum += bytes;
            count++;
        }
        return new ShardingSupport.LeafSummary(max, sum, count);
    }

    /** 按 index >>> shift 分成连续分片，高位空洞对应空列表。 */
    private static List<List<MethodIdentify>> splitShards(List<MethodIdentify> methods, int shift) {
        int firstShard = methods.get(0).index() >>> shift;
        int lastShard = methods.get(methods.size() - 1).index() >>> shift;
        List<List<MethodIdentify>> shards = new ArrayList<>(lastShard - firstShard + 1);
        int from = 0;
        for (int shard = firstShard; shard <= lastShard; shard++) {
            int to = from;
            while (to < methods.size() && (methods.get(to).index() >>> shift) == shard) {
                to++;
            }
            shards.add(methods.subList(from, to));
            from = to;
        }
        return shards;
    }

    private static ShardingSupport.LeafSummary leafSummaryP1(Class<?> targetClass,
                                                             List<MethodIdentify> methods, int shift) {
        int max = 0;
        int sum = 0;
        int count = 0;
        for (int from = 0; from < methods.size(); ) {
            int currentShard = methods.get(from).index() >>> shift;
            int to = from + 1;
            while (to < methods.size() && (methods.get(to).index() >>> shift) == currentShard) {
                to++;
            }
            List<MethodIdentify> slice = methods.subList(from, to);
            int bytes = ShardingSupport.measure(
                    new MethodP1ByteCode(targetClass, slice.get(0).index(), slice, true));
            max = Math.max(max, bytes);
            sum += bytes;
            count++;
            from = to;
        }
        return new ShardingSupport.LeafSummary(max, sum, count);
    }

    private static ShardingSupport.LeafSummary leafSummaryGeneral(Class<?> targetClass,
                                                                  List<MethodIdentify> methods, int shift) {
        int max = 0;
        int sum = 0;
        int count = 0;
        for (int from = 0; from < methods.size(); ) {
            int currentShard = methods.get(from).index() >>> shift;
            int to = from + 1;
            while (to < methods.size() && (methods.get(to).index() >>> shift) == currentShard) {
                to++;
            }
            List<MethodIdentify> slice = methods.subList(from, to);
            int bytes = ShardingSupport.measure(
                    new MethodByteCode(targetClass, slice.get(0).index(), slice, true));
            max = Math.max(max, bytes);
            sum += bytes;
            count++;
            from = to;
        }
        return new ShardingSupport.LeafSummary(max, sum, count);
    }

    private static ShardingSupport.LeafSummary leafSummaryPrimitiveP0(Class<?> targetClass,
                                                                      List<MethodIdentify> methods,
                                                                      Class<?> primitiveType, int shift) {
        int max = 0;
        int sum = 0;
        int count = 0;
        for (int from = 0; from < methods.size(); ) {
            int currentShard = methods.get(from).index() >>> shift;
            int to = from + 1;
            while (to < methods.size() && (methods.get(to).index() >>> shift) == currentShard) {
                to++;
            }
            List<MethodIdentify> slice = methods.subList(from, to);
            int bytes = ShardingSupport.measure(new PrimitiveP0ByteCode(targetClass,
                    slice.get(0).index(), slice, primitiveType, true));
            max = Math.max(max, bytes);
            sum += bytes;
            count++;
            from = to;
        }
        return new ShardingSupport.LeafSummary(max, sum, count);
    }

    // ======================== 0 参入口 ========================

    static void defineP0(ByteCodeSkeleton skeleton, Class<?> targetClass,
                         List<MethodIdentify> methods) {
        ShardingSupport.Decision decision = decideP0(targetClass, methods);
        if (!decision.shouldShard) {
            int low = methods.isEmpty() ? 0 : methods.get(0).index();
            skeleton.defineMethod("invoke", Object.class,
                    new Class<?>[]{int.class, Object.class},
                    new MethodP0ByteCode(targetClass, low, methods, false));
            return;
        }

        int shift = decision.shift;
        Class<?>[] routerParams = {int.class, Object.class};
        skeleton.defineMethod("invoke", Object.class, routerParams,
                new P0RouterBody(targetClass, methods, shift));

        int firstShard = methods.get(0).index() >>> shift;
        Class<?>[] leafParams = {int.class, targetClass};
        List<List<MethodIdentify>> shards = splitShards(methods, shift);
        for (int i = 0; i < shards.size(); i++) {
            List<MethodIdentify> slice = shards.get(i);
            if (slice.size() <= 1) {
                continue;
            }
            MethodBodyWriter body = new MethodP0ByteCode(targetClass, slice.get(0).index(), slice, true);
            skeleton.definePrivateMethod(P0_LEAF + (firstShard + i), Object.class, leafParams, body);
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
        ShardingSupport.Decision decision = decideP1(targetClass, method1List);
        if (!decision.shouldShard) {
            int low = method1List.isEmpty() ? 0 : method1List.get(0).index();
            skeleton.defineMethod("invoke1", Object.class,
                    new Class<?>[]{int.class, Object.class, Object.class},
                    new MethodP1ByteCode(targetClass, low, method1List));
            return;
        }

        int shift = decision.shift;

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
            Class<?> leafReturn = allVoid(slice) ? void.class : Object.class;
            skeleton.definePrivateMethod(P1_LEAF + currentShard, leafReturn, leafParams, body);
            from = to;
        }
    }

    // ======================== 基本类型零参定长入口 ========================

    /**
     * 为一种基本返回类型生成零参定长入口 {@code <t>Invoke(int, Object)}。
     * <p>
     * 仅消费 0 参桶中返回类型匹配的连续段；该类型没有零参方法时不生成，
     * 保持接口 default 转发行为。未命中本类型零参段的索引回退到同类型变长入口，
     * 使用共享零长参数数组以保持原有异常语义。
     */
    static void definePrimitiveP0(ByteCodeSkeleton skeleton, Class<?> targetClass,
                                  List<MethodIdentify> zeroArgMethods, Class<?> primitiveType) {
        List<MethodIdentify> typed = new ArrayList<>();
        for (MethodIdentify id : zeroArgMethods) {
            if (id.access().method().getReturnType() == primitiveType) {
                typed.add(id);
            }
        }
        if (typed.isEmpty()) {
            return;
        }

        String entryName = primitiveType.getName() + "Invoke";
        ShardingSupport.Decision decision = decidePrimitiveP0(targetClass, typed, primitiveType);
        if (!decision.shouldShard) {
            skeleton.defineMethod(entryName, primitiveType,
                    new Class<?>[]{int.class, Object.class},
                    new PrimitiveP0ByteCode(targetClass, typed.get(0).index(), typed,
                            primitiveType, false));
            return;
        }

        int shift = decision.shift;
        skeleton.defineMethod(entryName, primitiveType,
                new Class<?>[]{int.class, Object.class},
                new PrimitiveP0RouterBody(targetClass, typed, primitiveType, shift));

        String leafPrefix = PRIMITIVE_P0_LEAF + primitiveType.getName() + "$";
        int from = 0;
        while (from < typed.size()) {
            int currentShard = typed.get(from).index() >>> shift;
            int to = from + 1;
            while (to < typed.size() && (typed.get(to).index() >>> shift) == currentShard) {
                to++;
            }
            List<MethodIdentify> slice = typed.subList(from, to);
            Class<?>[] leafParams = {int.class, targetClass};
            MethodBodyWriter body = new PrimitiveP0ByteCode(targetClass, slice.get(0).index(),
                    slice, primitiveType, true);
            skeleton.definePrivateMethod(leafPrefix + currentShard, primitiveType,
                    leafParams, body);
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
        ShardingSupport.Decision decision = decideGeneral(targetClass, allMethods);
        // 不分片：单片通用 invoke 公开入口（由 MethodByteCode 直接实现）
        if (!decision.shouldShard) {
            skeleton.defineMethod("invoke", Object.class,
                    new Class<?>[]{int.class, Object.class, Object[].class},
                    new MethodByteCode(targetClass, allMethods));
            return;
        }

        int shift = decision.shift;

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

    /** 0 参 router：实例 checkcast + 高位选叶子；单方法片直接比较唯一索引并调用目标方法。 */
    private static final class P0RouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<List<MethodIdentify>> shards;
        private final int firstShard;
        private final int shift;

        P0RouterBody(Class<?> targetClass, List<MethodIdentify> methods, int shift) {
            this.targetClass = targetClass;
            this.shards = splitShards(methods, shift);
            this.firstShard = methods.get(0).index() >>> shift;
            this.shift = shift;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(2, targetClass);

            int count = shards.size();
            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) {
                labels[i] = shards.get(i).isEmpty() ? defaultLabel : e.newLabel();
            }

            e.load(1, int.class);
            e.pushInt(shift);
            e.unsignedShiftRight();
            e.tableSwitch(firstShard, firstShard + count - 1, defaultLabel, labels);

            for (int i = 0; i < count; i++) {
                List<MethodIdentify> slice = shards.get(i);
                if (slice.isEmpty()) {
                    continue;
                }
                e.mark(labels[i]);
                if (slice.size() == 1) {
                    MethodIdentify sole = slice.get(0);
                    Method method = sole.access().method();
                    e.load(1, int.class);
                    e.pushInt(sole.index());
                    e.ifIntNotEqual(defaultLabel);
                    e.load(2, targetClass);
                    e.invokeMethod(targetClass, method.getName(), method.getReturnType(), method.getParameterTypes());
                    if (method.getReturnType() == void.class) {
                        e.pushNull();
                    } else {
                        e.box(method.getReturnType());
                    }
                    e.returnValue(Object.class);
                } else {
                    e.load(0, Object.class);
                    e.load(1, int.class);
                    e.load(2, targetClass);
                    e.invokeSelfPrivate(P0_LEAF + (firstShard + i), Object.class, int.class, targetClass);
                    e.returnValue(Object.class);
                }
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
                int shard = firstShard + i;
                boolean voidLeaf = allVoidInShard(methods, shift, shard);
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(2, targetClass);
                e.load(3, Object.class);
                Class<?>[] leafParams = {int.class, targetClass, Object.class};
                e.invokeSelfPrivate(P1_LEAF + shard, voidLeaf ? void.class : Object.class, leafParams);
                if (voidLeaf) {
                    e.pushNull();
                }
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

    /** 基本类型零参定长入口 router：实例强转 + 零参返回类型段范围守卫 + 高位选叶子。 */
    private static final class PrimitiveP0RouterBody implements MethodBodyWriter {
        private final Class<?> targetClass;
        private final List<MethodIdentify> methods;
        private final Class<?> primitiveType;
        private final int shift;

        PrimitiveP0RouterBody(Class<?> targetClass, List<MethodIdentify> methods,
                              Class<?> primitiveType, int shift) {
            this.targetClass = targetClass;
            this.methods = methods;
            this.primitiveType = primitiveType;
            this.shift = shift;
        }

        @Override
        public void write(ByteCodeEmitter e) {
            e.load(2, Object.class);
            e.checkCast(targetClass);
            e.store(2, targetClass);

            int low = methods.get(0).index();
            int high = methods.get(methods.size() - 1).index();
            ByteCodeLabel fallbackLabel = e.newLabel();
            e.load(1, int.class);
            e.pushInt(low);
            e.ifIntLessThan(fallbackLabel);
            e.load(1, int.class);
            e.pushInt(high);
            e.ifIntGreaterThan(fallbackLabel);

            int firstShard = low >>> shift;
            int lastShard = high >>> shift;
            int count = lastShard - firstShard + 1;
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) {
                labels[i] = e.newLabel();
            }

            e.load(1, int.class);
            e.pushInt(shift);
            e.unsignedShiftRight();
            e.tableSwitch(firstShard, lastShard, fallbackLabel, labels);

            String leafPrefix = PRIMITIVE_P0_LEAF + primitiveType.getName() + "$";
            for (int i = 0; i < count; i++) {
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(2, targetClass);
                e.invokeSelfPrivate(leafPrefix + (firstShard + i), primitiveType,
                        int.class, targetClass);
                e.returnValue(primitiveType);
            }

            e.mark(fallbackLabel);
            PrimitiveP0ByteCode.writeVarargsFallback(e, primitiveType, targetClass);
        }
    }

    // ======================== 辅助 ========================

    private static boolean allVoid(List<MethodIdentify> methods) {
        for (MethodIdentify id : methods) {
            if (id.access().method().getReturnType() != void.class) {
                return false;
            }
        }
        return true;
    }

    private static boolean allVoidInShard(List<MethodIdentify> methods, int shift, int shard) {
        boolean found = false;
        for (MethodIdentify id : methods) {
            if ((id.index() >>> shift) == shard) {
                found = true;
                if (id.access().method().getReturnType() != void.class) {
                    return false;
                }
            }
        }
        return found;
    }

    private static int shardCount(List<MethodIdentify> methods, int shift) {
        int first = methods.get(0).index() >>> shift;
        int last = methods.get(methods.size() - 1).index() >>> shift;
        return last - first + 1;
    }
}
