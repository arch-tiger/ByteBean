package io.github.archtiger.bytebean.core.invoker.field;

import io.github.archtiger.bytebean.core.bytecode.field.FieldByteCodeInvokerGenerator;
import io.github.archtiger.bytebean.core.support.constant.MessagePrefixes;
import io.github.archtiger.bytebean.core.support.model.ByteCodeGenerateResult;
import io.github.archtiger.bytebean.core.support.model.FieldAccessMeta;
import io.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Objects;

/**
 * 基于字节码生成实现的字段访问器。
 * <p>
 * 索引区间校验在本类完成：构造时按解析器同源的字段列表算出各入口接受的局部索引区间，
 * 委托前校验并按「索引边界 → 可写性 → 特化类型」抛 {@link IllegalArgumentException}；
 * 生成方法只保留实例强转与连续段分派，其 default 分支仅作不可达兜底。
 * 生成失败时 {@link #of(Class)} 返回 null，上层回退 VarHandle 路径。
 */
public final class FieldByteCodeInvoker implements FieldInvoker {

    private final FieldInvoker fieldInvoker;

    /** 字段总数 N，通用 get 的合法区间为 [0, N) */
    private final int fieldCount;

    /** 可写字段数 W，通用 set 的合法区间为 [0, W) */
    private final int writableCount;

    private final Segments byteSegments;

    private final Segments shortSegments;

    private final Segments intSegments;

    private final Segments longSegments;

    private final Segments floatSegments;

    private final Segments doubleSegments;

    private final Segments booleanSegments;

    private final Segments charSegments;

    private FieldByteCodeInvoker(FieldInvoker fieldInvoker, List<FieldAccessMeta> fields) {
        this.fieldInvoker = fieldInvoker;
        this.fieldCount = fields.size();

        int writable = 0;
        for (FieldAccessMeta access : fields) {
            if (access.writable()) {
                writable++;
            }
        }
        this.writableCount = writable;

        this.byteSegments = segmentsOf(fields, byte.class);
        this.shortSegments = segmentsOf(fields, short.class);
        this.intSegments = segmentsOf(fields, int.class);
        this.longSegments = segmentsOf(fields, long.class);
        this.floatSegments = segmentsOf(fields, float.class);
        this.doubleSegments = segmentsOf(fields, double.class);
        this.booleanSegments = segmentsOf(fields, boolean.class);
        this.charSegments = segmentsOf(fields, char.class);
    }

    /**
     * @param targetClass 目标类
     * @return 字段访问器；无法生成时为 null
     */
    @Nullable
    public static FieldByteCodeInvoker of(Class<?> targetClass) {
        final ByteCodeGenerateResult<Class<? extends FieldInvoker>> generateResult =
                FieldByteCodeInvokerGenerator.generateClass(targetClass);
        if (!generateResult.ok()) {
            return null;
        }
        try {

            final Class<? extends FieldInvoker> invokerClass = generateResult.invokerClass();
            final FieldInvoker fieldInvoker = Objects.requireNonNull(invokerClass).getDeclaredConstructor().newInstance();
            // 与生成器同源：只取目标类自身声明的字段，局部索引即该列表下标
            final List<FieldAccessMeta> fields = ByteBeanMemberResolver.resolveFields(targetClass)
                    .stream()
                    .filter(e -> e.field().getDeclaringClass() == targetClass)
                    .toList();
            return new FieldByteCodeInvoker(fieldInvoker, fields);

        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    // 一种基本类型的局部索引区间：可写段与不可写段各一段，空段以 low > high 表示、不命中任何索引
    private record Segments(int writableLow, int writableHigh, int finalLow, int finalHigh) {
    }

    // 从同源字段列表扫描出该类型的可写段与不可写段；排序保证同段连续
    private static Segments segmentsOf(List<FieldAccessMeta> fields, Class<?> primitiveType) {
        int writableLow = -1;
        int writableHigh = -1;
        int finalLow = -1;
        int finalHigh = -1;
        for (int i = 0; i < fields.size(); i++) {
            final FieldAccessMeta access = fields.get(i);
            if (access.field().getType() != primitiveType) {
                continue;
            }
            if (access.writable()) {
                if (writableLow < 0) {
                    writableLow = i;
                }
                writableHigh = i;
            } else {
                if (finalLow < 0) {
                    finalLow = i;
                }
                finalHigh = i;
            }
        }
        return new Segments(
                writableLow < 0 ? 1 : writableLow, writableHigh,
                finalLow < 0 ? 1 : finalLow, finalHigh);
    }

    // 通用 get：索引必须落在 [0, N)
    private void checkIndex(int index) {
        if (index < 0 || index >= fieldCount) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
        }
    }

    // 通用 set：合法区间为可写区 [0, W)，越界仍报索引非法
    private void checkWritable(int index) {
        if (index >= 0 && index < writableCount) {
            return;
        }
        checkIndex(index);
        throw new IllegalArgumentException(MessagePrefixes.CANNOT_WRITE_FIELD_PREFIX + index);
    }

    // 特化 getter：索引必须落在该类型的可写段或不可写段内，越界与类型不符同报索引非法
    private void checkReadable(int index, Segments segments) {
        if (inSegment(index, segments.writableLow(), segments.writableHigh())
                || inSegment(index, segments.finalLow(), segments.finalHigh())) {
            return;
        }
        throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
    }

    // 特化 setter：可写段之外按「索引边界 → 可写性 → 特化类型」区分消息
    private void checkAssignable(int index, Segments segments) {
        if (inSegment(index, segments.writableLow(), segments.writableHigh())) {
            return;
        }
        checkIndex(index);
        if (index >= writableCount) {
            throw new IllegalArgumentException(MessagePrefixes.CANNOT_WRITE_FIELD_PREFIX + index);
        }
        throw new IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index);
    }

    private static boolean inSegment(int index, int low, int high) {
        return index >= low && index <= high;
    }

    @Override
    public Object get(int index, Object instance) {
        checkIndex(index);
        return fieldInvoker.get(index, instance);
    }

    @Override
    public void set(int index, Object instance, Object value) {
        checkWritable(index);
        fieldInvoker.set(index, instance, value);
    }

    @Override
    public byte getByte(int index, Object instance) {
        checkReadable(index, byteSegments);
        return fieldInvoker.getByte(index, instance);
    }

    @Override
    public short getShort(int index, Object instance) {
        checkReadable(index, shortSegments);
        return fieldInvoker.getShort(index, instance);
    }

    @Override
    public int getInt(int index, Object instance) {
        checkReadable(index, intSegments);
        return fieldInvoker.getInt(index, instance);
    }

    @Override
    public long getLong(int index, Object instance) {
        checkReadable(index, longSegments);
        return fieldInvoker.getLong(index, instance);
    }

    @Override
    public float getFloat(int index, Object instance) {
        checkReadable(index, floatSegments);
        return fieldInvoker.getFloat(index, instance);
    }

    @Override
    public double getDouble(int index, Object instance) {
        checkReadable(index, doubleSegments);
        return fieldInvoker.getDouble(index, instance);
    }

    @Override
    public boolean getBoolean(int index, Object instance) {
        checkReadable(index, booleanSegments);
        return fieldInvoker.getBoolean(index, instance);
    }

    @Override
    public char getChar(int index, Object instance) {
        checkReadable(index, charSegments);
        return fieldInvoker.getChar(index, instance);
    }

    @Override
    public void setByte(int index, Object instance, byte value) {
        checkAssignable(index, byteSegments);
        fieldInvoker.setByte(index, instance, value);
    }

    @Override
    public void setShort(int index, Object instance, short value) {
        checkAssignable(index, shortSegments);
        fieldInvoker.setShort(index, instance, value);
    }

    @Override
    public void setInt(int index, Object instance, int value) {
        checkAssignable(index, intSegments);
        fieldInvoker.setInt(index, instance, value);
    }

    @Override
    public void setLong(int index, Object instance, long value) {
        checkAssignable(index, longSegments);
        fieldInvoker.setLong(index, instance, value);
    }

    @Override
    public void setFloat(int index, Object instance, float value) {
        checkAssignable(index, floatSegments);
        fieldInvoker.setFloat(index, instance, value);
    }

    @Override
    public void setDouble(int index, Object instance, double value) {
        checkAssignable(index, doubleSegments);
        fieldInvoker.setDouble(index, instance, value);
    }

    @Override
    public void setBoolean(int index, Object instance, boolean value) {
        checkAssignable(index, booleanSegments);
        fieldInvoker.setBoolean(index, instance, value);
    }

    @Override
    public void setChar(int index, Object instance, char value) {
        checkAssignable(index, charSegments);
        fieldInvoker.setChar(index, instance, value);
    }
}
