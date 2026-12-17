package io.github.archtiger.bytebean.core.internal.bytecode.method;

import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeEmitter;
import io.github.archtiger.bytebean.core.internal.bytecode.ByteCodeLabel;
import io.github.archtiger.bytebean.core.internal.bytecode.MethodBodyWriter;
import io.github.archtiger.bytebean.core.internal.support.model.MethodIdentify;
import io.github.archtiger.bytebean.core.internal.support.constant.MessagePrefixes;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code MethodInvoker.<primitive>Invoke(int, Object, Object...)} 的字节码实现，处理返回基本类型的方法。
 * <p>
 * 与字段特化 getter 同构：依赖 {@code MethodGroup} 的排序，同返回类型的方法在每个参数桶内各占一个连续段。
 * 本类扫描出所有连续段，每段发一张 tableswitch，前一段的 default 接下一段入口，最终 default 抛非法索引异常；
 * 分派键是声明类原始局部索引，无需入口层换算。指令一律通过 {@link ByteCodeEmitter} 发出。
 *
 * @author ZIJIDELU
 */
final class PrimitiveMethodByteCode implements MethodBodyWriter {

    /** 目标类 */
    private final Class<?> targetClass;

    /** 同一声明类的全部方法，按局部索引顺序排列 */
    private final List<MethodIdentify> methods;

    /** 基本返回类型，决定返回指令与命中段 */
    private final Class<?> primitiveType;

    public PrimitiveMethodByteCode(Class<?> targetClass, List<MethodIdentify> methods, Class<?> primitiveType) {
        this.targetClass = targetClass;
        this.methods = methods;
        this.primitiveType = primitiveType;
    }

    @Override
    public void write(ByteCodeEmitter e) {
        // 局部变量表: slot 0:this slot 1:int index slot 2:Object instance slot 3:Object[] arguments slot 4:TargetClass castedInstance

        // 依赖 MethodGroup 排序：同返回类型的方法在每个参数桶内连续。
        // 扫描出这些连续段，每段发一张表，避免为散落索引建立映射表。
        final List<int[]> segments = new ArrayList<>();
        int segmentLo = -1;
        for (int i = 0; i < methods.size(); i++) {
            Method method = methods.get(i).access().method();
            if (method.getReturnType() == primitiveType) {
                if (segmentLo < 0) {
                    segmentLo = i;
                }
            } else if (segmentLo >= 0) {
                segments.add(new int[]{segmentLo, i - 1});
                segmentLo = -1;
            }
        }
        if (segmentLo >= 0) {
            segments.add(new int[]{segmentLo, methods.size() - 1});
        }

        // 目标类没有该返回类型的方法：方法体只留兜底，省掉强转与全部分支
        if (segments.isEmpty()) {
            e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
            return;
        }

        // instance 强转放在所有段之前一次完成
        e.load(2, Object.class);
        e.checkCast(targetClass);
        e.store(4, targetClass);

        // 每段一个入口 label；第一段顺序进入，无需 label。
        // 第 i 段未命中时落到第 i+1 段入口，最后一段未命中落到越界兜底。
        final ByteCodeLabel defaultLabel = e.newLabel();
        final ByteCodeLabel[] segmentLabels = new ByteCodeLabel[segments.size()];
        for (int s = 1; s < segments.size(); s++) {
            segmentLabels[s] = e.newLabel();
        }

        for (int s = 0; s < segments.size(); s++) {
            if (s > 0) {
                e.mark(segmentLabels[s]);
            }
            final int[] segment = segments.get(s);
            final int low = segment[0];
            final int high = segment[1];

            e.load(1, int.class);
            final ByteCodeLabel nextSegment = s + 1 < segments.size() ? segmentLabels[s + 1] : defaultLabel;
            final ByteCodeLabel[] labels = new ByteCodeLabel[high - low + 1];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = e.newLabel();
            }
            e.tableSwitch(low, high, nextSegment, labels);

            for (int i = low; i <= high; i++) {
                Method method = methods.get(i).access().method();
                e.mark(labels[i - low]);
                e.load(4, targetClass);

                Class<?>[] paramTypes = method.getParameterTypes();
                for (int j = 0; j < paramTypes.length; j++) {
                    e.load(3, Object[].class);
                    e.pushInt(j);
                    e.arrayLoad(Object.class);
                    e.unboxOrCast(paramTypes[j]);
                }

                e.invokeMethod(targetClass, method.getName(), method.getReturnType(), paramTypes);
                e.returnValue(primitiveType);
            }
        }

        // 索引越界 / 返回类型不符兜底
        e.mark(defaultLabel);
        e.throwInvalidIndexViaFactory(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX);
    }
}
