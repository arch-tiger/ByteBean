package io.github.archtiger.bytebean.core.internal.bytecode.constructor;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeSkeleton;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.bytecode.ShardingSupport;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.internal.support.model.ConstructorAccessMeta;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * 构造器 newInstance 的高位分片生成器。
 * <p>
 * 与 {@link io.github.archtiger.bytebean.core.internal.bytecode.field.FieldSharding} 同构：
 * 构造器单片体按真实指令字节超过 {@link ShardingSupport#FREQ_INLINE_SIZE}(325) 时拆成
 * 「公开 router + 私有叶子」，router 只做一次 tableswitch 高位选叶子，叶子内部直接 tableswitch 调用具体构造器。
 * <p>
 * 属性覆盖：{@code bytebean.shard.ctor.threshold} / {@code bytebean.shard.ctor.shift}。
 */
final class ConstructorSharding {

    private static final String CONSTRUCTOR_LEAF = "bytebean$ctor$";

    private ConstructorSharding() {
    }

    /** 按真实字节长度决定是否分片与片宽 shift。 */
    static ShardingSupport.Decision decide(Class<?> targetClass, List<ConstructorAccessMeta> constructors) {
        return ShardingSupport.decide("ctor", constructors.size(),
                () -> ShardingSupport.measure(new ConstructorByteCode(targetClass, constructors)),
                shift -> leafSummary(targetClass, constructors, shift),
                shift -> ShardingSupport.measure(new RouterBody(targetClass, constructors, shift)));
    }

    private static ShardingSupport.LeafSummary leafSummary(Class<?> targetClass,
                                                           List<ConstructorAccessMeta> constructors, int shift) {
        int max = 0;
        int sum = 0;
        int count = 0;
        for (int from = 0; from < constructors.size(); ) {
            int currentShard = from >>> shift;
            int to = from + 1;
            while (to < constructors.size() && (to >>> shift) == currentShard) {
                to++;
            }
            List<ConstructorAccessMeta> slice = constructors.subList(from, to);
            int bytes = ShardingSupport.measure(new LeafBody(targetClass, from, slice));
            max = Math.max(max, bytes);
            sum += bytes;
            count++;
            from = to;
        }
        return new ShardingSupport.LeafSummary(max, sum, count);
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

        ShardingSupport.Decision decision = decide(targetClass, constructors);
        if (!decision.shouldShard) {
            skeleton.defineMethod("newInstance", Object.class,
                    new Class<?>[]{int.class, Object[].class},
                    new ConstructorByteCode(targetClass, constructors));
            return;
        }

        int shift = decision.shift;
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
