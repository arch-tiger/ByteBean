package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.*;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 方法域公开入口的高位分片生成器。
 * <p>
 * 阈值与片宽可通过系统属性覆盖：{@code bytebean.shard.method.threshold} /
 * {@code bytebean.shard.method.shift}，未设时回退全局 {@code bytebean.shard.threshold} /
 * {@code bytebean.shard.shift}（默认 -1 动态计算）。
 *
 * <h3>分片入口范围</h3>
 * 四类入口参与分片：
 * <ul>
 *   <li>0 参 {@code invoke0(int, Object)}（P0 桶）</li>
 *   <li>1 参 {@code invoke1(int, Object, Object)}（P1 桶）</li>
 *   <li>通用 {@code invoke(int, Object, Object...)}（全量方法）</li>
 *   <li>8 种基本类型零参定长入口 {@code <t>Invoke0(int, Object)}（按返回类型筛选的 0 参段）</li>
 * </ul>
 * 其余入口（变长基本类型返回 / 参数特化）覆盖方法子集，单片体积天然可内联，不分片。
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

    private static final String P0_LEAF = "bytebean$p0$";

    private static final String P1_LEAF = "bytebean$p1$";

    private static final String GENERAL_LEAF = "bytebean$gen$";

    private static final String PRIMITIVE_P0_LEAF = "bytebean$prim$";

    private MethodSharding() {
    }

    /**
     * 按真实字节长度决定 0 参入口是否分片与片宽 shift。
     */
    static ShardingSupport.Decision decideP0(Class<?> targetClass, List<MethodIdentify> methods) {
        return ShardingSupport.decide("method", methods.size(),
                () -> ShardingSupport.measure(new MethodP0ByteCode(targetClass, methods)),
                shift -> leafSummaryP0(targetClass, methods, shift),
                shift -> ShardingSupport.measure(new P0RouterBody(targetClass, methods, shift)));
    }

    /**
     * 按真实字节长度决定 1 参入口是否分片与片宽 shift。
     */
    static ShardingSupport.Decision decideP1(Class<?> targetClass, List<MethodIdentify> methods) {
        int low = methods.isEmpty() ? 0 : methods.get(0).index();
        return ShardingSupport.decide("method", methods.size(),
                () -> ShardingSupport.measure(new MethodP1ByteCode(targetClass, low, methods)),
                shift -> leafSummaryP1(targetClass, methods, shift),
                shift -> ShardingSupport.measure(new LeafRouterBody(targetClass, methods, shift,
                        P1_LEAF, Object.class, true)));
    }

    /**
     * 按真实字节长度决定通用 invoke 是否分片与片宽 shift。
     */
    static ShardingSupport.Decision decideGeneral(Class<?> targetClass, List<MethodIdentify> methods) {
        return ShardingSupport.decide("method", methods.size(),
                () -> ShardingSupport.measure(new MethodByteCode(targetClass, methods)),
                shift -> leafSummaryGeneral(targetClass, methods, shift),
                shift -> ShardingSupport.measure(new LeafRouterBody(targetClass, methods, shift,
                        GENERAL_LEAF, Object[].class, false)));
    }

    /**
     * 按真实字节长度决定某基本类型零参定长入口是否分片与片宽 shift。
     */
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

    /**
     * 统计指定 shift 下所有非空分片叶子的真实字节数；skipSingle 控制是否跳过单方法片。
     */
    private static ShardingSupport.LeafSummary leafSummary(
            List<MethodIdentify> methods, int shift, boolean skipSingle,
            Function<List<MethodIdentify>, MethodBodyWriter> leafFactory) {
        int max = 0;
        int sum = 0;
        int count = 0;
        for (List<MethodIdentify> slice : splitShards(methods, shift)) {
            if (slice.isEmpty() || (skipSingle && slice.size() == 1)) {
                continue;
            }
            int bytes = ShardingSupport.measure(leafFactory.apply(slice));
            max = Math.max(max, bytes);
            sum += bytes;
            count++;
        }
        return new ShardingSupport.LeafSummary(max, sum, count);
    }

    private static ShardingSupport.LeafSummary leafSummaryP0(Class<?> targetClass,
                                                             List<MethodIdentify> methods, int shift) {
        return leafSummary(methods, shift, true,
                slice -> new MethodP0ByteCode(targetClass, slice.get(0).index(), slice, true));
    }

    /**
     * 按 index >>> shift 分成连续分片，高位空洞对应空列表。
     */
    private static List<List<MethodIdentify>> splitShards(List<MethodIdentify> methods, int shift) {
        int firstShard = methods.get(0).index() >>> shift;
        int lastShard = methods.get(methods.size() - 1).index() >>> shift;
        List<List<MethodIdentify>> shards = new ArrayList<>(lastShard - firstShard + 1);
        int from = 0;
        for (int shard = firstShard; shard <= lastShard; shard++) {
            List<MethodIdentify> slice = shardSlice(methods, from, shift, shard);
            shards.add(slice);
            from += slice.size();
        }
        return shards;
    }

    /**
     * 返回从 from 起属于 shard 的连续方法切片；from 不在该 shard 时返回空切片。
     */
    private static List<MethodIdentify> shardSlice(List<MethodIdentify> methods, int from, int shift, int shard) {
        int to = from;
        while (to < methods.size() && (methods.get(to).index() >>> shift) == shard) {
            to++;
        }
        return methods.subList(from, to);
    }

    /**
     * 以 index >>> shift 发出高位选叶子的 tableswitch。
     */
    private static void writeHighShardSwitch(ByteCodeEmitter e, int firstShard, int lastShard,
                                             int shift, ByteCodeLabel defaultLabel, ByteCodeLabel[] labels) {
        e.load(1, int.class);
        e.pushInt(shift);
        e.unsignedShiftRight();
        e.tableSwitch(firstShard, lastShard, defaultLabel, labels);
    }

    private static ShardingSupport.LeafSummary leafSummaryP1(Class<?> targetClass,
                                                             List<MethodIdentify> methods, int shift) {
        return leafSummary(methods, shift, false,
                slice -> new MethodP1ByteCode(targetClass, slice.get(0).index(), slice, true));
    }

    private static ShardingSupport.LeafSummary leafSummaryGeneral(Class<?> targetClass,
                                                                  List<MethodIdentify> methods, int shift) {
        return leafSummary(methods, shift, false,
                slice -> new MethodByteCode(targetClass, slice.get(0).index(), slice, true));
    }

    private static ShardingSupport.LeafSummary leafSummaryPrimitiveP0(Class<?> targetClass,
                                                                      List<MethodIdentify> methods,
                                                                      Class<?> primitiveType, int shift) {
        return leafSummary(methods, shift, false,
                slice -> new PrimitiveP0ByteCode(targetClass, slice.get(0).index(), slice, primitiveType, true));
    }

    static void defineP0(ByteCodeSkeleton skeleton, Class<?> targetClass,
                         List<MethodIdentify> methods) {
        ShardingSupport.Decision decision = decideP0(targetClass, methods);
        if (!decision.shouldShard) {
            int low = methods.isEmpty() ? 0 : methods.get(0).index();
            skeleton.defineMethod("invoke0", Object.class,
                    new Class<?>[]{int.class, Object.class},
                    new MethodP0ByteCode(targetClass, low, methods, false));
            return;
        }

        int shift = decision.shift;
        Class<?>[] routerParams = {int.class, Object.class};
        skeleton.defineMethod("invoke0", Object.class, routerParams,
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

    /**
     * 生成 1 参入口的 router 与私有叶子。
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
                new LeafRouterBody(targetClass, method1List, shift, P1_LEAF, Object.class, true));

        defineLeafShards(skeleton, method1List, shift, P1_LEAF,
                new Class<?>[]{int.class, targetClass, Object.class},
                slice -> allVoid(slice) ? void.class : Object.class,
                slice -> new MethodP1ByteCode(targetClass, slice.get(0).index(), slice, true));
    }

    /**
     * 按高位分片为每个非空片生成私有叶子。
     */
    private static void defineLeafShards(ByteCodeSkeleton skeleton, List<MethodIdentify> methods, int shift,
                                         String leafPrefix, Class<?>[] leafParams,
                                         Function<List<MethodIdentify>, Class<?>> leafReturn,
                                         Function<List<MethodIdentify>, MethodBodyWriter> leafFactory) {
        for (int from = 0; from < methods.size(); ) {
            int currentShard = methods.get(from).index() >>> shift;
            List<MethodIdentify> slice = shardSlice(methods, from, shift, currentShard);
            skeleton.definePrivateMethod(leafPrefix + currentShard, leafReturn.apply(slice),
                    leafParams, leafFactory.apply(slice));
            from += slice.size();
        }
    }

    /**
     * 为一种基本返回类型生成零参定长入口 {@code <t>Invoke0(int, Object)}。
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

        String entryName = primitiveType.getName() + "Invoke0";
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

        defineLeafShards(skeleton, typed, shift, PRIMITIVE_P0_LEAF + primitiveType.getName() + "$",
                new Class<?>[]{int.class, targetClass},
                slice -> primitiveType,
                slice -> new PrimitiveP0ByteCode(targetClass, slice.get(0).index(), slice, primitiveType, true));
    }

    /**
     * 生成通用 invoke 入口的单片 / 分片实现。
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
                new LeafRouterBody(targetClass, allMethods, shift, GENERAL_LEAF, Object[].class, false));

        createGeneralLeaves(skeleton, targetClass, allMethods, shift);
    }

    private static void createGeneralLeaves(ByteCodeSkeleton skeleton, Class<?> targetClass,
                                            List<MethodIdentify> methods, int shift) {
        defineLeafShards(skeleton, methods, shift, GENERAL_LEAF,
                new Class<?>[]{int.class, targetClass, Object[].class},
                slice -> Object.class,
                slice -> new MethodByteCode(targetClass, slice.get(0).index(), slice, true));
    }

    /**
     * 0 参 router：实例 checkcast + 高位选叶子；单方法片直接比较唯一索引并调用目标方法。
     */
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
            e.castInstanceTo(2, 2, targetClass);

            int count = shards.size();
            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = new ByteCodeLabel[count];
            for (int i = 0; i < count; i++) {
                labels[i] = shards.get(i).isEmpty() ? defaultLabel : e.newLabel();
            }
            writeHighShardSwitch(e, firstShard, firstShard + count - 1, shift, defaultLabel, labels);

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

    /**
     * 1 参 / 通用 invoke router：实例强转回 slot 2，参数原样透传 slot 3，再按高位选叶子。
     * voidLeafByShard 为 true 时按分片内方法返回值决定是否使用 void 叶子。
     */
    private record LeafRouterBody(Class<?> targetClass, List<MethodIdentify> methods, int shift,
                                  String leafPrefix, Class<?> extraParamType,
                                  boolean voidLeafByShard) implements MethodBodyWriter {

        @Override
        public void write(ByteCodeEmitter e) {
            if (methods.isEmpty()) {
                e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
                return;
            }

            e.castInstanceTo(2, 2, targetClass);

            int firstShard = methods.get(0).index() >>> shift;
            int count = shardCount(methods, shift);
            ByteCodeLabel defaultLabel = e.newLabel();
            ByteCodeLabel[] labels = ShardingSupport.newLabels(e, count);
            writeHighShardSwitch(e, firstShard, firstShard + count - 1, shift, defaultLabel, labels);

            Class<?>[] leafParams = {int.class, targetClass, extraParamType};
            for (int i = 0; i < count; i++) {
                int shard = firstShard + i;
                boolean voidLeaf = voidLeafByShard && allVoidInShard(methods, shift, shard);
                e.mark(labels[i]);
                e.load(0, Object.class);
                e.load(1, int.class);
                e.load(2, targetClass);
                e.load(3, extraParamType);
                e.invokeSelfPrivate(leafPrefix + shard, voidLeaf ? void.class : Object.class, leafParams);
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
     * 基本类型零参定长入口 router：实例强转 + 零参返回类型段范围守卫 + 高位选叶子。
     */
    private record PrimitiveP0RouterBody(Class<?> targetClass, List<MethodIdentify> methods, Class<?> primitiveType,
                                         int shift) implements MethodBodyWriter {

        @Override
        public void write(ByteCodeEmitter e) {
            e.castInstanceTo(2, 2, targetClass);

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
            ByteCodeLabel[] labels = ShardingSupport.newLabels(e, count);
            writeHighShardSwitch(e, firstShard, lastShard, shift, fallbackLabel, labels);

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
