package com.github.archtiger.bytebean.core.invoker.method;
import com.github.archtiger.bytebean.core.fixtures.method.TestMethodEntity;

import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.core.fixtures.entity.Field300Entity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MethodAccess 接口的严格测试
 * <p>
 * 测试包括：
 * 1. 通用 invoke 方法（Object 类型）
 * 2. 所有基本类型的返回方法（intInvoke, longInvoke 等）
 * 3. 单参数基本类型方法（invokeInt1, invokeLong1 等）
 * 4. 索引越界异常
 * 5. null 值处理
 * 6. 边界值测试
 * 7. 极端场景测试
 */
class MethodInvokerTest {
    private MethodAccessors methodAccessors;
    private TestMethodEntity entity;

    @BeforeEach
    void setUp() throws Exception {
        methodAccessors = MethodAccessors.of(TestMethodEntity.class);
        entity = new TestMethodEntity();
    }

    // ==================== 通用 invoke 方法测试 ====================

    @Test
    void testInvokeNoArgs() {
        // 测试无参数方法
        entity.setInt(42);
        int index_1 = methodAccessors.getMethodIndex("getInt");
        int result = methodAccessors.intInvoke(index_1, entity); // getInt()
        assertEquals(42, result);

        int index_2 = methodAccessors.getMethodIndex("getString");
        entity.setString("test");
        String result_2 = (String) methodAccessors.invoke(index_2, entity); // getString()
        assertEquals("test", result_2);
    }

    @Test
    void testInvokeVoidMethod() {
        int index = methodAccessors.getMethodIndex("voidMethod");
        // 测试 void 方法
        Object result = methodAccessors.invoke(index, entity); // voidMethod()

        assertNull(result);
    }

    @Test
    void testInvokeSingleArg() {
        // 测试单参数方法
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");

        Object result = methodAccessors.invoke1(setIntIndex, entity, 100); // setInt(int)
        assertNull(result); // void 方法返回 null

        result = methodAccessors.invoke(getIntIndex, entity); // getInt()
        assertEquals(100, ((Integer) result).intValue());
    }

    @Test
    void testInvokeMultipleArgs() {
        // 测试多参数方法
        int addTwoIntsIndex = methodAccessors.getMethodIndex("addTwoInts", int.class, int.class);
        int concatenateIndex = methodAccessors.getMethodIndex("concatenate", String.class, String.class);

        Object result = methodAccessors.invoke(addTwoIntsIndex, entity, 10, 20); // addTwoInts(int, int)
        assertNotNull(result);
        assertEquals(30, ((Integer) result).intValue());

        result = methodAccessors.invoke(concatenateIndex, entity, "hello", "world"); // concatenate(String, String)
        assertEquals("helloworld", result);
    }

    @Test
    void testInvokeAllMethods() {
        // 测试调用所有方法
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int getLongIndex = methodAccessors.getMethodIndex("getLong");
        int setFloatIndex = methodAccessors.getMethodIndex("setFloat", float.class);
        int getFloatIndex = methodAccessors.getMethodIndex("getFloat");
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);
        int getDoubleIndex = methodAccessors.getMethodIndex("getDouble");
        int setBooleanIndex = methodAccessors.getMethodIndex("setBoolean", boolean.class);
        int getBooleanIndex = methodAccessors.getMethodIndex("getBoolean");
        int setByteIndex = methodAccessors.getMethodIndex("setByte", byte.class);
        int getByteIndex = methodAccessors.getMethodIndex("getByte");
        int setShortIndex = methodAccessors.getMethodIndex("setShort", short.class);
        int getShortIndex = methodAccessors.getMethodIndex("getShort");
        int setCharIndex = methodAccessors.getMethodIndex("setChar", char.class);
        int getCharIndex = methodAccessors.getMethodIndex("getChar");
        int setStringIndex = methodAccessors.getMethodIndex("setString", String.class);
        int getStringIndex = methodAccessors.getMethodIndex("getString");

        methodAccessors.invoke1(setIntIndex, entity, 100); // setInt
        assertEquals(100, ((Integer) methodAccessors.invoke(getIntIndex, entity)).intValue());

        methodAccessors.invoke1(setLongIndex, entity, 200L); // setLong
        assertEquals(200L, ((Long) methodAccessors.invoke(getLongIndex, entity)).longValue());

        methodAccessors.invoke1(setFloatIndex, entity, 3.14f); // setFloat
        assertEquals(3.14f, ((Float) methodAccessors.invoke(getFloatIndex, entity)).floatValue(), 0.0001f);

        methodAccessors.invoke1(setDoubleIndex, entity, 2.71828); // setDouble
        assertEquals(2.71828, ((Double) methodAccessors.invoke(getDoubleIndex, entity)).doubleValue(), 0.000001);

        methodAccessors.invoke1(setBooleanIndex, entity, true); // setBoolean
        assertEquals(true, methodAccessors.invoke(getBooleanIndex, entity));

        methodAccessors.invoke1(setByteIndex, entity, (byte) 42); // setByte
        assertEquals((byte) 42, ((Byte) methodAccessors.invoke(getByteIndex, entity)).byteValue());

        methodAccessors.invoke1(setShortIndex, entity, (short) 123); // setShort
        assertEquals((short) 123, ((Short) methodAccessors.invoke(getShortIndex, entity)).shortValue());

        methodAccessors.invoke1(setCharIndex, entity, 'A'); // setChar
        assertEquals('A', ((Character) methodAccessors.invoke(getCharIndex, entity)).charValue());

        methodAccessors.invoke1(setStringIndex, entity, "test"); // setString
        assertEquals("test", methodAccessors.invoke(getStringIndex, entity));
    }

    // ==================== 基本类型返回方法测试 ====================

    @Test
    void testIntInvoke() {
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        int addIntIndex = methodAccessors.getMethodIndex("addInt", int.class);

        entity.setInt(100);
        int result = methodAccessors.intInvoke(getIntIndex, entity); // getInt()
        assertEquals(100, result);

        result = methodAccessors.intInvoke(addIntIndex, entity, 50); // addInt(int)
        assertEquals(150, result);
    }

    @Test
    void testLongInvoke() {
        int getLongIndex = methodAccessors.getMethodIndex("getLong");
        int addLongIndex = methodAccessors.getMethodIndex("addLong", long.class);

        entity.setLong(1000L);
        long result = methodAccessors.longInvoke(getLongIndex, entity); // getLong()
        assertEquals(1000L, result);

        result = methodAccessors.longInvoke(addLongIndex, entity, 500L); // addLong(long)
        assertEquals(1500L, result);
    }

    @Test
    void testFloatInvoke() {
        int getFloatIndex = methodAccessors.getMethodIndex("getFloat");
        int addFloatIndex = methodAccessors.getMethodIndex("addFloat", float.class);

        entity.setFloat(3.14f);
        float result = methodAccessors.floatInvoke(getFloatIndex, entity); // getFloat()
        assertEquals(3.14f, result, 0.0001f);

        result = methodAccessors.floatInvoke(addFloatIndex, entity, 2.5f); // addFloat(float)
        assertEquals(5.64f, result, 0.0001f);
    }

    @Test
    void testDoubleInvoke() {
        int getDoubleIndex = methodAccessors.getMethodIndex("getDouble");
        int addDoubleIndex = methodAccessors.getMethodIndex("addDouble", double.class);

        entity.setDouble(2.71828);
        double result = methodAccessors.doubleInvoke(getDoubleIndex, entity); // getDouble()
        assertEquals(2.71828, result, 0.000001);

        result = methodAccessors.doubleInvoke(addDoubleIndex, entity, 1.5); // addDouble(double)
        assertEquals(4.21828, result, 0.000001);
    }

    @Test
    void testBooleanInvoke() {
        int getBooleanIndex = methodAccessors.getMethodIndex("getBoolean");
        int isEvenIndex = methodAccessors.getMethodIndex("isEven", int.class);

        entity.setBoolean(true);
        boolean result = methodAccessors.booleanInvoke(getBooleanIndex, entity); // getBoolean()
        assertTrue(result);

        result = methodAccessors.booleanInvoke(isEvenIndex, entity, 4); // isEven(int) - 4 是偶数
        assertTrue(result);

        result = methodAccessors.booleanInvoke(isEvenIndex, entity, 5); // isEven(int) - 5 是奇数
        assertFalse(result);
    }

    @Test
    void testByteInvoke() {
        int getByteIndex = methodAccessors.getMethodIndex("getByte");
        int incrementByteIndex = methodAccessors.getMethodIndex("incrementByte", byte.class);

        entity.setByte((byte) 42);
        byte result = methodAccessors.byteInvoke(getByteIndex, entity); // getByte()
        assertEquals((byte) 42, result);

        result = methodAccessors.byteInvoke(incrementByteIndex, entity, (byte) 10); // incrementByte(byte)
        assertEquals((byte) 11, result);
    }

    @Test
    void testShortInvoke() {
        int getShortIndex = methodAccessors.getMethodIndex("getShort");
        int incrementShortIndex = methodAccessors.getMethodIndex("incrementShort", short.class);

        entity.setShort((short) 123);
        short result = methodAccessors.shortInvoke(getShortIndex, entity); // getShort()
        assertEquals((short) 123, result);

        result = methodAccessors.shortInvoke(incrementShortIndex, entity, (short) 50); // incrementShort(short)
        assertEquals((short) 51, result);
    }

    @Test
    void testCharInvoke() {
        int getCharIndex = methodAccessors.getMethodIndex("getChar");
        int nextCharIndex = methodAccessors.getMethodIndex("nextChar", char.class);

        entity.setChar('A');
        char result = methodAccessors.charInvoke(getCharIndex, entity); // getChar()
        assertEquals('A', result);

        result = methodAccessors.charInvoke(nextCharIndex, entity, 'A'); // nextChar(char)
        assertEquals('B', result);
    }

    // ==================== 单参数基本类型方法测试 ====================

    @Test
    void testInvokeInt1() {
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int addIntIndex = methodAccessors.getMethodIndex("addInt", int.class);

        Object result = methodAccessors.invokeInt1(setIntIndex, entity, 100); // setInt(int)
        assertNull(result); // void 方法返回 null

        result = methodAccessors.invokeInt1(addIntIndex, entity, 50); // addInt(int)
        assertNotNull(result);
        assertEquals(150, ((Integer) result).intValue()); // entity.intValue 初始为 0
    }

    @Test
    void testInvokeLong1() {
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int addLongIndex = methodAccessors.getMethodIndex("addLong", long.class);

        Object result = methodAccessors.invokeLong1(setLongIndex, entity, 1000L); // setLong(long)
        assertNull(result);

        result = methodAccessors.invokeLong1(addLongIndex, entity, 500L); // addLong(long)
        assertEquals(1500L, ((Long) result).longValue());
    }

    @Test
    void testInvokeFloat1() {
        int setFloatIndex = methodAccessors.getMethodIndex("setFloat", float.class);
        int addFloatIndex = methodAccessors.getMethodIndex("addFloat", float.class);

        Object result = methodAccessors.invokeFloat1(setFloatIndex, entity, 3.14f); // setFloat(float)
        assertNull(result);

        result = methodAccessors.invokeFloat1(addFloatIndex, entity, 2.5f); // addFloat(float)
        assertEquals(5.64f, ((Float) result).floatValue(), 0.0001f);
    }

    @Test
    void testInvokeDouble1() {
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);
        int addDoubleIndex = methodAccessors.getMethodIndex("addDouble", double.class);

        Object result = methodAccessors.invokeDouble1(setDoubleIndex, entity, 2.71828); // setDouble(double)
        assertNull(result);

        result = methodAccessors.invokeDouble1(addDoubleIndex, entity, 1.5); // addDouble(double)
        assertEquals(4.21828, ((Double) result).doubleValue(), 0.000001);
    }

    @Test
    void testInvokeBoolean1() {
        int setBooleanIndex = methodAccessors.getMethodIndex("setBoolean", boolean.class);
        int getBooleanIndex = methodAccessors.getMethodIndex("getBoolean");

        Object result = methodAccessors.invokeBoolean1(setBooleanIndex, entity, true); // setBoolean(boolean)
        assertNull(result);

        // 注意：isEven 的参数是 int，不是 boolean，所以 invokeBoolean1 不会匹配到它
        // 这里只测试 setBoolean 方法
        result = methodAccessors.invoke(getBooleanIndex, entity); // getBoolean
        assertEquals(true, result);
    }

    @Test
    void testInvokeByte1() {
        int setByteIndex = methodAccessors.getMethodIndex("setByte", byte.class);
        int incrementByteIndex = methodAccessors.getMethodIndex("incrementByte", byte.class);

        Object result = methodAccessors.invokeByte1(setByteIndex, entity, (byte) 42); // setByte(byte)
        assertNull(result);

        result = methodAccessors.invokeByte1(incrementByteIndex, entity, (byte) 10); // incrementByte(byte)
        assertEquals((byte) 11, ((Byte) result).byteValue());
    }

    @Test
    void testInvokeShort1() {
        int setShortIndex = methodAccessors.getMethodIndex("setShort", short.class);
        int incrementShortIndex = methodAccessors.getMethodIndex("incrementShort", short.class);

        Object result = methodAccessors.invokeShort1(setShortIndex, entity, (short) 123); // setShort(short)
        assertNull(result);

        result = methodAccessors.invokeShort1(incrementShortIndex, entity, (short) 50); // incrementShort(short)
        assertEquals((short) 51, ((Short) result).shortValue());
    }

    @Test
    void testInvokeChar1() {
        int setCharIndex = methodAccessors.getMethodIndex("setChar", char.class);
        int nextCharIndex = methodAccessors.getMethodIndex("nextChar", char.class);

        Object result = methodAccessors.invokeChar1(setCharIndex, entity, 'A'); // setChar(char)
        assertNull(result);

        result = methodAccessors.invokeChar1(nextCharIndex, entity, 'A'); // nextChar(char)
        assertEquals('B', ((Character) result).charValue());
    }

    // ==================== 边界值测试 ====================

    @Test
    void testIntBoundaryValues() {
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");

        methodAccessors.invokeInt1(setIntIndex, entity, Integer.MIN_VALUE); // setInt
        assertEquals(Integer.MIN_VALUE, methodAccessors.intInvoke(getIntIndex, entity));

        methodAccessors.invokeInt1(setIntIndex, entity, Integer.MAX_VALUE); // setInt
        assertEquals(Integer.MAX_VALUE, methodAccessors.intInvoke(getIntIndex, entity));

        methodAccessors.invokeInt1(setIntIndex, entity, 0); // setInt
        assertEquals(0, methodAccessors.intInvoke(getIntIndex, entity));

        methodAccessors.invokeInt1(setIntIndex, entity, -1); // setInt
        assertEquals(-1, methodAccessors.intInvoke(getIntIndex, entity));
    }

    @Test
    void testLongBoundaryValues() {
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int getLongIndex = methodAccessors.getMethodIndex("getLong");

        methodAccessors.invokeLong1(setLongIndex, entity, Long.MIN_VALUE); // setLong
        assertEquals(Long.MIN_VALUE, methodAccessors.longInvoke(getLongIndex, entity));

        methodAccessors.invokeLong1(setLongIndex, entity, Long.MAX_VALUE); // setLong
        assertEquals(Long.MAX_VALUE, methodAccessors.longInvoke(getLongIndex, entity));

        methodAccessors.invokeLong1(setLongIndex, entity, 0L); // setLong
        assertEquals(0L, methodAccessors.longInvoke(getLongIndex, entity));

        methodAccessors.invokeLong1(setLongIndex, entity, -1L); // setLong
        assertEquals(-1L, methodAccessors.longInvoke(getLongIndex, entity));
    }

    @Test
    void testFloatBoundaryValues() {
        int setFloatIndex = methodAccessors.getMethodIndex("setFloat", float.class);
        int getFloatIndex = methodAccessors.getMethodIndex("getFloat");

        methodAccessors.invokeFloat1(setFloatIndex, entity, Float.MIN_VALUE); // setFloat
        assertEquals(Float.MIN_VALUE, methodAccessors.floatInvoke(getFloatIndex, entity));

        methodAccessors.invokeFloat1(setFloatIndex, entity, Float.MAX_VALUE); // setFloat
        assertEquals(Float.MAX_VALUE, methodAccessors.floatInvoke(getFloatIndex, entity));

        methodAccessors.invokeFloat1(setFloatIndex, entity, Float.POSITIVE_INFINITY); // setFloat
        assertTrue(Float.isInfinite(methodAccessors.floatInvoke(getFloatIndex, entity)));
        assertTrue(methodAccessors.floatInvoke(getFloatIndex, entity) > 0);

        methodAccessors.invokeFloat1(setFloatIndex, entity, Float.NEGATIVE_INFINITY); // setFloat
        assertTrue(Float.isInfinite(methodAccessors.floatInvoke(getFloatIndex, entity)));
        assertTrue(methodAccessors.floatInvoke(getFloatIndex, entity) < 0);

        methodAccessors.invokeFloat1(setFloatIndex, entity, Float.NaN); // setFloat
        assertTrue(Float.isNaN(methodAccessors.floatInvoke(getFloatIndex, entity)));

        methodAccessors.invokeFloat1(setFloatIndex, entity, 0.0f); // setFloat
        assertEquals(0.0f, methodAccessors.floatInvoke(getFloatIndex, entity), 0.0f);

        methodAccessors.invoke1(setFloatIndex, entity, -0.0f); // setFloat
        assertEquals(-0.0f, methodAccessors.floatInvoke(getFloatIndex, entity), 0.0f);
    }

    @Test
    void testDoubleBoundaryValues() {
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);
        int getDoubleIndex = methodAccessors.getMethodIndex("getDouble");

        methodAccessors.invokeDouble1(setDoubleIndex, entity, Double.MIN_VALUE); // setDouble
        assertEquals(Double.MIN_VALUE, methodAccessors.doubleInvoke(getDoubleIndex, entity), 0.0);

        methodAccessors.invokeDouble1(setDoubleIndex, entity, Double.MAX_VALUE); // setDouble
        assertEquals(Double.MAX_VALUE, methodAccessors.doubleInvoke(getDoubleIndex, entity), 0.0);

        methodAccessors.invokeDouble1(setDoubleIndex, entity, Double.POSITIVE_INFINITY); // setDouble
        assertTrue(Double.isInfinite(methodAccessors.doubleInvoke(getDoubleIndex, entity)));
        assertTrue(methodAccessors.doubleInvoke(getDoubleIndex, entity) > 0);

        methodAccessors.invokeDouble1(setDoubleIndex, entity, Double.NEGATIVE_INFINITY); // setDouble
        assertTrue(Double.isInfinite(methodAccessors.doubleInvoke(getDoubleIndex, entity)));
        assertTrue(methodAccessors.doubleInvoke(getDoubleIndex, entity) < 0);

        methodAccessors.invokeDouble1(setDoubleIndex, entity, Double.NaN); // setDouble
        assertTrue(Double.isNaN(methodAccessors.doubleInvoke(getDoubleIndex, entity)));

        methodAccessors.invokeDouble1(setDoubleIndex, entity, 0.0); // setDouble
        assertEquals(0.0, methodAccessors.doubleInvoke(getDoubleIndex, entity), 0.0);

        methodAccessors.invokeDouble1(setDoubleIndex, entity, -0.0); // setDouble
        assertEquals(-0.0, methodAccessors.doubleInvoke(getDoubleIndex, entity), 0.0);
    }

    @Test
    void testByteBoundaryValues() {
        int setByteIndex = methodAccessors.getMethodIndex("setByte", byte.class);
        int getByteIndex = methodAccessors.getMethodIndex("getByte");

        methodAccessors.invokeByte1(setByteIndex, entity, Byte.MIN_VALUE); // setByte
        assertEquals(Byte.MIN_VALUE, methodAccessors.byteInvoke(getByteIndex, entity));

        methodAccessors.invokeByte1(setByteIndex, entity, Byte.MAX_VALUE); // setByte
        assertEquals(Byte.MAX_VALUE, methodAccessors.byteInvoke(getByteIndex, entity));

        methodAccessors.invokeByte1(setByteIndex, entity, (byte) 0); // setByte
        assertEquals((byte) 0, methodAccessors.byteInvoke(getByteIndex, entity));

        methodAccessors.invokeByte1(setByteIndex, entity, (byte) -1); // setByte
        assertEquals((byte) -1, methodAccessors.byteInvoke(getByteIndex, entity));
    }

    @Test
    void testShortBoundaryValues() {
        int setShortIndex = methodAccessors.getMethodIndex("setShort", short.class);
        int getShortIndex = methodAccessors.getMethodIndex("getShort");

        methodAccessors.invokeShort1(setShortIndex, entity, Short.MIN_VALUE); // setShort
        assertEquals(Short.MIN_VALUE, methodAccessors.shortInvoke(getShortIndex, entity));

        methodAccessors.invokeShort1(setShortIndex, entity, Short.MAX_VALUE); // setShort
        assertEquals(Short.MAX_VALUE, methodAccessors.shortInvoke(getShortIndex, entity));

        methodAccessors.invokeShort1(setShortIndex, entity, (short) 0); // setShort
        assertEquals((short) 0, methodAccessors.shortInvoke(getShortIndex, entity));

        methodAccessors.invokeShort1(setShortIndex, entity, (short) -1); // setShort
        assertEquals((short) -1, methodAccessors.shortInvoke(getShortIndex, entity));
    }

    @Test
    void testCharBoundaryValues() {
        int setCharIndex = methodAccessors.getMethodIndex("setChar", char.class);
        int getCharIndex = methodAccessors.getMethodIndex("getChar");

        methodAccessors.invokeChar1(setCharIndex, entity, Character.MIN_VALUE); // setChar
        assertEquals(Character.MIN_VALUE, methodAccessors.charInvoke(getCharIndex, entity));

        methodAccessors.invokeChar1(setCharIndex, entity, Character.MAX_VALUE); // setChar
        assertEquals(Character.MAX_VALUE, methodAccessors.charInvoke(getCharIndex, entity));

        methodAccessors.invokeChar1(setCharIndex, entity, '\u0000'); // setChar
        assertEquals('\u0000', methodAccessors.charInvoke(getCharIndex, entity));

        methodAccessors.invokeChar1(setCharIndex, entity, 'A'); // setChar
        assertEquals('A', methodAccessors.charInvoke(getCharIndex, entity));

        methodAccessors.invokeChar1(setCharIndex, entity, '中'); // setChar
        assertEquals('中', methodAccessors.charInvoke(getCharIndex, entity));
    }

    // ==================== 索引越界异常测试 ====================

    @Test
    void testIndexOutOfBoundsInvoke() {
        assertThrows(IllegalArgumentException.class, () -> {
            methodAccessors.invoke(-1, entity);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            methodAccessors.invoke(1000, entity);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            methodAccessors.invoke(Integer.MIN_VALUE, entity);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            methodAccessors.invoke(Integer.MAX_VALUE, entity);
        });
    }

    @Test
    void testIndexOutOfBoundsIntInvoke() {
        assertThrows(IllegalArgumentException.class, () -> {
            methodAccessors.intInvoke(-1, entity);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            methodAccessors.intInvoke(1000, entity);
        });
    }

    @Test
    void testIndexOutOfBoundsAllPrimitiveInvokes() {
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.longInvoke(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.floatInvoke(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.doubleInvoke(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.booleanInvoke(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.byteInvoke(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.shortInvoke(-1, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.charInvoke(-1, entity));

        assertThrows(IllegalArgumentException.class, () -> methodAccessors.longInvoke(1000, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.floatInvoke(1000, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.doubleInvoke(1000, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.booleanInvoke(1000, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.byteInvoke(1000, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.shortInvoke(1000, entity));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.charInvoke(1000, entity));
    }

    @Test
    void testIndexOutOfBoundsPrimitive1Invokes() {
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeInt1(-1, entity, 1));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeLong1(-1, entity, 1L));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeFloat1(-1, entity, 1.0f));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeDouble1(-1, entity, 1.0));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeBoolean1(-1, entity, true));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeByte1(-1, entity, (byte) 1));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeShort1(-1, entity, (short) 1));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeChar1(-1, entity, 'A'));

        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeInt1(1000, entity, 1));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeLong1(1000, entity, 1L));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeFloat1(1000, entity, 1.0f));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeDouble1(1000, entity, 1.0));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeBoolean1(1000, entity, true));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeByte1(1000, entity, (byte) 1));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeShort1(1000, entity, (short) 1));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invokeChar1(1000, entity, 'A'));
    }

    // ==================== null 值测试 ====================

    @Test
    void testNullInstance() {
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(getIntIndex, null);
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke1(setIntIndex, null, 100);
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.intInvoke(getIntIndex, null);
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invokeInt1(setIntIndex, null, 100);
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invokeInt1(setIntIndex, null, 100);
        });
    }

    @Test
    void testNullInstanceAllPrimitiveInvokes() {
        int getLongIndex = methodAccessors.getMethodIndex("getLong");
        int getFloatIndex = methodAccessors.getMethodIndex("getFloat");
        int getDoubleIndex = methodAccessors.getMethodIndex("getDouble");
        int getBooleanIndex = methodAccessors.getMethodIndex("getBoolean");
        int getByteIndex = methodAccessors.getMethodIndex("getByte");
        int getShortIndex = methodAccessors.getMethodIndex("getShort");
        int getCharIndex = methodAccessors.getMethodIndex("getChar");

        assertThrows(NullPointerException.class, () -> methodAccessors.longInvoke(getLongIndex, null));
        assertThrows(NullPointerException.class, () -> methodAccessors.floatInvoke(getFloatIndex, null));
        assertThrows(NullPointerException.class, () -> methodAccessors.doubleInvoke(getDoubleIndex, null));
        assertThrows(NullPointerException.class, () -> methodAccessors.booleanInvoke(getBooleanIndex, null));
        assertThrows(NullPointerException.class, () -> methodAccessors.byteInvoke(getByteIndex, null));
        assertThrows(NullPointerException.class, () -> methodAccessors.shortInvoke(getShortIndex, null));
        assertThrows(NullPointerException.class, () -> methodAccessors.charInvoke(getCharIndex, null));
    }

    @Test
    void testNullArguments() {
        // 测试 null 参数（对于引用类型参数）
        int setStringIndex = methodAccessors.getMethodIndex("setString", String.class);
        int getStringIndex = methodAccessors.getMethodIndex("getString");
        int setIntegerIndex = methodAccessors.getMethodIndex("setInteger", Integer.class);
        int getIntegerIndex = methodAccessors.getMethodIndex("getInteger");

        methodAccessors.invoke1(setStringIndex, entity, (String) null); // setString(null)
        assertNull(methodAccessors.invoke(getStringIndex, entity)); // getString() 应该返回 null

        methodAccessors.invoke1(setIntegerIndex, entity, (Integer) null); // setInteger(null)
        assertNull(methodAccessors.invoke(getIntegerIndex, entity)); // getInteger() 应该返回 null
    }

    @Test
    void testNullReturnValue() {
        // void 方法返回 null
        int voidMethodIndex = methodAccessors.getMethodIndex("voidMethod");
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);

        Object result = methodAccessors.invoke(voidMethodIndex, entity); // voidMethod()
        assertNull(result);

        result = methodAccessors.invoke1(setIntIndex, entity, 100); // setInt(int) - void
        assertNull(result);
    }

    // ==================== 组合测试 ====================

    @Test
    void testMultipleOperations() {
        // 多次调用同一方法
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");

        for (int i = 0; i < 10; i++) {
            methodAccessors.invoke1(setIntIndex, entity, i); // setInt
            Object result = methodAccessors.invoke(getIntIndex, entity); // getInt
            assertEquals(i, ((Integer) result).intValue());
        }
    }

    @Test
    void testMultipleMethods() {
        // 调用多个不同的方法
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int getLongIndex = methodAccessors.getMethodIndex("getLong");
        int setFloatIndex = methodAccessors.getMethodIndex("setFloat", float.class);
        int getFloatIndex = methodAccessors.getMethodIndex("getFloat");
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);
        int getDoubleIndex = methodAccessors.getMethodIndex("getDouble");

        methodAccessors.invoke1(setIntIndex, entity, 100); // setInt
        methodAccessors.invoke1(setLongIndex, entity, 200L); // setLong
        methodAccessors.invoke1(setFloatIndex, entity, 3.14f); // setFloat
        methodAccessors.invoke1(setDoubleIndex, entity, 2.71828); // setDouble

        assertEquals(100, ((Integer) methodAccessors.invoke(getIntIndex, entity)).intValue());
        assertEquals(200L, ((Long) methodAccessors.invoke(getLongIndex, entity)).longValue());
        assertEquals(3.14f, ((Float) methodAccessors.invoke(getFloatIndex, entity)).floatValue(), 0.0001f);
        assertEquals(2.71828, ((Double) methodAccessors.invoke(getDoubleIndex, entity)).doubleValue(), 0.000001);
    }

    @Test
    void testMixedInvokeTypes() {
        // 混合使用不同的 invoke 方法
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");

        methodAccessors.invokeInt1(setIntIndex, entity, 100); // setInt
        assertEquals(100, methodAccessors.intInvoke(getIntIndex, entity)); // getInt

        Object result = methodAccessors.invoke1(setIntIndex, entity, 200); // setInt using invoke
        assertNull(result);
        assertEquals(200, ((Integer) methodAccessors.invoke(getIntIndex, entity)).intValue());

        result = methodAccessors.invokeInt1(setIntIndex, entity, 300); // setInt using invokeInt1
        assertNull(result);
        assertEquals(300, ((Integer) methodAccessors.invoke(getIntIndex, entity)).intValue());
    }

    // ==================== 极端场景测试 ====================

    @Test
    void testRapidInvoke() {
        // 快速连续调用
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");

        for (int i = 0; i < 1000; i++) {
            methodAccessors.invoke1(setIntIndex, entity, i); // setInt
            Object result = methodAccessors.invoke(getIntIndex, entity); // getInt
            assertEquals(i, ((Integer) result).intValue());
        }
    }

    @Test
    void testLargeArguments() {
        // 测试大参数
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int getLongIndex = methodAccessors.getMethodIndex("getLong");
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);
        int getDoubleIndex = methodAccessors.getMethodIndex("getDouble");

        methodAccessors.invokeInt1(setIntIndex, entity, Integer.MAX_VALUE); // setInt
        assertEquals(Integer.MAX_VALUE, methodAccessors.intInvoke(getIntIndex, entity));

        methodAccessors.invokeLong1(setLongIndex, entity, Long.MAX_VALUE); // setLong
        assertEquals(Long.MAX_VALUE, methodAccessors.longInvoke(getLongIndex, entity));

        methodAccessors.invokeDouble1(setDoubleIndex, entity, Double.MAX_VALUE); // setDouble
        assertEquals(Double.MAX_VALUE, methodAccessors.doubleInvoke(getDoubleIndex, entity), 0.0);
    }

    @Test
    void testManyArguments() {
        // 测试多参数方法
        int addThreeDoublesIndex = methodAccessors.getMethodIndex("addThreeDoubles", double.class, double.class, double.class);
        int concatenateThreeIndex = methodAccessors.getMethodIndex("concatenateThree", String.class, String.class, String.class);

        Object result = methodAccessors.invoke(addThreeDoublesIndex, entity, 1.0, 2.0, 3.0); // addThreeDoubles(double, double, double)
        assertEquals(6.0, ((Double) result).doubleValue(), 0.000001);

        result = methodAccessors.invoke(concatenateThreeIndex, entity, "a", "b", "c"); // concatenateThree(String, String, String)
        assertEquals("abc", result);
    }

    @Test
    void testAllPrimitiveTypesInOneMethod() {
        // 测试包含所有基本类型参数的方法
        int setAllPrimitivesIndex = methodAccessors.getMethodIndex("setAllPrimitives",
                byte.class, short.class, int.class, long.class, float.class, double.class, boolean.class, char.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        int getLongIndex = methodAccessors.getMethodIndex("getLong");
        int getFloatIndex = methodAccessors.getMethodIndex("getFloat");
        int getDoubleIndex = methodAccessors.getMethodIndex("getDouble");
        int getBooleanIndex = methodAccessors.getMethodIndex("getBoolean");
        int getByteIndex = methodAccessors.getMethodIndex("getByte");
        int getShortIndex = methodAccessors.getMethodIndex("getShort");
        int getCharIndex = methodAccessors.getMethodIndex("getChar");

        methodAccessors.invoke(setAllPrimitivesIndex, entity,
                (byte) 1, (short) 2, 3, 4L, 5.0f, 6.0, true, 'A'); // setAllPrimitives
        assertEquals((byte) 1, ((Byte) methodAccessors.invoke(getByteIndex, entity)).byteValue());
        assertEquals((short) 2, ((Short) methodAccessors.invoke(getShortIndex, entity)).shortValue());
        assertEquals(3, ((Integer) methodAccessors.invoke(getIntIndex, entity)).intValue());
        assertEquals(4L, ((Long) methodAccessors.invoke(getLongIndex, entity)).longValue());
        assertEquals(5.0f, ((Float) methodAccessors.invoke(getFloatIndex, entity)).floatValue(), 0.0001f);
        assertEquals(6.0, ((Double) methodAccessors.invoke(getDoubleIndex, entity)).doubleValue(), 0.000001);
        assertEquals(true, methodAccessors.invoke(getBooleanIndex, entity));
        assertEquals('A', ((Character) methodAccessors.invoke(getCharIndex, entity)).charValue());
    }

    @Test
    void testStringSpecialValues() {
        // 测试 String 特殊值
        int setStringIndex = methodAccessors.getMethodIndex("setString", String.class);
        int getStringIndex = methodAccessors.getMethodIndex("getString");
        String[] testStrings = {"", " ", "test", "中文", "null", "\n", "\t", "\\", "\""};
        for (String str : testStrings) {
            methodAccessors.invoke1(setStringIndex, entity, str); // setString
            assertEquals(str, methodAccessors.invoke(getStringIndex, entity)); // getString
        }
    }

    @Test
    void testPrecisionFloat() {
        // 测试 float 精度
        int setFloatIndex = methodAccessors.getMethodIndex("setFloat", float.class);
        int getFloatIndex = methodAccessors.getMethodIndex("getFloat");
        float[] testValues = {0.0f, 0.1f, 0.01f, 0.001f, 0.0001f, 0.00001f, 1.0f, 10.0f, 100.0f, 1000.0f};
        for (float value : testValues) {
            methodAccessors.invokeFloat1(setFloatIndex, entity, value); // setFloat
            assertEquals(value, methodAccessors.floatInvoke(getFloatIndex, entity), 0.0001f); // getFloat
        }
    }

    @Test
    void testPrecisionDouble() {
        // 测试 double 精度
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);
        int getDoubleIndex = methodAccessors.getMethodIndex("getDouble");
        double[] testValues = {0.0, 0.1, 0.01, 0.001, 0.0001, 0.00001, 0.000001, 1.0, 10.0, 100.0, 1000.0};
        for (double value : testValues) {
            methodAccessors.invokeDouble1(setDoubleIndex, entity, value); // setDouble
            assertEquals(value, methodAccessors.doubleInvoke(getDoubleIndex, entity), 0.000001); // getDouble
        }
    }

    @Test
    void testCharUnicode() {
        // 测试 Unicode 字符
        int setCharIndex = methodAccessors.getMethodIndex("setChar", char.class);
        int getCharIndex = methodAccessors.getMethodIndex("getChar");
        char[] testChars = {'A', 'Z', '0', '9', '中', '文', '\u0000', '\uFFFF', '\u1234'};
        for (char c : testChars) {
            methodAccessors.invokeChar1(setCharIndex, entity, c); // setChar
            assertEquals(c, methodAccessors.charInvoke(getCharIndex, entity)); // getChar
        }
    }

    @Test
    void testSameValueMultipleTimes() {
        // 多次设置相同值
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");

        for (int i = 0; i < 100; i++) {
            methodAccessors.invoke1(setIntIndex, entity, 42); // setInt
            Object result = methodAccessors.invoke(getIntIndex, entity); // getInt
            assertEquals(42, ((Integer) result).intValue());
        }
    }

    @Test
    void testMethodChaining() {
        // 测试方法链式调用
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int addIntIndex = methodAccessors.getMethodIndex("addInt", int.class);
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int addLongIndex = methodAccessors.getMethodIndex("addLong", long.class);

        methodAccessors.invoke1(setIntIndex, entity, 10); // setInt(10)
        int result = methodAccessors.intInvoke(addIntIndex, entity, 20); // addInt(20) -> 返回 30
        assertEquals(30, result);

        methodAccessors.invoke1(setLongIndex, entity, 100L); // setLong(100L)
        long longResult = methodAccessors.longInvoke(addLongIndex, entity, 200L); // addLong(200L) -> 返回 300L
        assertEquals(300L, longResult);
    }

    @Test
    void testValidIndexBoundaries() {
        // 测试有效索引边界
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        int voidMethodIndex = methodAccessors.getMethodIndex("voidMethod");

        // 第一个方法
        entity.setInt(1);
        assertEquals(1, ((Integer) methodAccessors.invoke(getIntIndex, entity)).intValue());

        // voidMethod
        Object result = methodAccessors.invoke(voidMethodIndex, entity); // voidMethod()
        assertNull(result);
    }

    @Test
    void testExceptionMessages() {
        // 测试异常消息
        try {
            methodAccessors.invoke(-1, entity);
            fail("Should throw IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertNotNull(e.getMessage());
            assertTrue(e.getMessage().contains("Invalid") || e.getMessage().contains("index"));
        }

        try {
            methodAccessors.intInvoke(1000, entity);
            fail("Should throw IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertNotNull(e.getMessage());
            assertTrue(e.getMessage().contains("Invalid") || e.getMessage().contains("index"));
        }
    }

    // ==================== 参数为null的测试 ====================

    @Test
    void testNullArgumentsInVarargsInvoke() {
        // 测试可变参数invoke中的null参数
        int setStringIndex = methodAccessors.getMethodIndex("setString", String.class);
        int getStringIndex = methodAccessors.getMethodIndex("getString");
        int setIntegerIndex = methodAccessors.getMethodIndex("setInteger", Integer.class);
        int getIntegerIndex = methodAccessors.getMethodIndex("getInteger");

        // 使用varargs设置null
        methodAccessors.invoke(setStringIndex, entity, new Object[]{null});
        assertNull(methodAccessors.invoke(getStringIndex, entity));

        methodAccessors.invoke(setIntegerIndex, entity, new Object[]{null});
        assertNull(methodAccessors.invoke(getIntegerIndex, entity));
    }

    @Test
    void testNullArgumentInSingleArgInvoke() {
        // 测试单参数invoke中的null参数
        int setStringIndex = methodAccessors.getMethodIndex("setString", String.class);
        int getStringIndex = methodAccessors.getMethodIndex("getString");

        Object result = methodAccessors.invoke1(setStringIndex, entity, null);
        assertNull(result);
        assertNull(methodAccessors.invoke(getStringIndex, entity));
    }

    @Test
    void testNullArrayInVarargsInvoke() {
        // 测试varargs invoke中传入null数组
        // 注意：传入null数组会抛出NullPointerException
        int setStringIndex = methodAccessors.getMethodIndex("setString", String.class);

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setStringIndex, entity, (Object[]) null);
        });
    }

    @Test
    void testNullArgumentsForPrimitiveParams() {
        // 测试基本类型参数传入null
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，传入null会抛出NullPointerException
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int setFloatIndex = methodAccessors.getMethodIndex("setFloat", float.class);
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);
        int setBooleanIndex = methodAccessors.getMethodIndex("setBoolean", boolean.class);
        int setByteIndex = methodAccessors.getMethodIndex("setByte", byte.class);
        int setShortIndex = methodAccessors.getMethodIndex("setShort", short.class);
        int setCharIndex = methodAccessors.getMethodIndex("setChar", char.class);

        // 基本类型参数不能为null，自动拆箱时会抛出NullPointerException
        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setIntIndex, entity, new Object[]{null});
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setLongIndex, entity, new Object[]{null});
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setFloatIndex, entity, new Object[]{null});
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setDoubleIndex, entity, new Object[]{null});
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setBooleanIndex, entity, new Object[]{null});
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setByteIndex, entity, new Object[]{null});
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setShortIndex, entity, new Object[]{null});
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke(setCharIndex, entity, new Object[]{null});
        });
    }

    @Test
    void testNullArgumentForPrimitiveParamsSingleArgInvoke() {
        // 测试单参数invoke中基本类型参数传入null
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，传入null会抛出NullPointerException
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int setFloatIndex = methodAccessors.getMethodIndex("setFloat", float.class);
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke1(setIntIndex, entity, (Object) null);
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke1(setLongIndex, entity, (Object) null);
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke1(setFloatIndex, entity, (Object) null);
        });

        assertThrows(NullPointerException.class, () -> {
            methodAccessors.invoke1(setDoubleIndex, entity, (Object) null);
        });
    }

    // ==================== 参数数量不匹配的测试 ====================
    // 注意：参数数量不匹配时，MethodInvokerFactory的getMethodIndex方法会抛出IllegalArgumentException
    // 这些测试被移除，因为测试的是MethodInvokerFactory的行为而不是MethodInvoker本身

    @Test
    void testCorrectArgumentCountEdgeCases() {
        // 测试正确参数数量的边界情况
        int addTwoIntsIndex = methodAccessors.getMethodIndex("addTwoInts", int.class, int.class);
        int addThreeDoublesIndex = methodAccessors.getMethodIndex("addThreeDoubles", double.class, double.class, double.class);
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        int voidMethodIndex = methodAccessors.getMethodIndex("voidMethod");

        // 正确的参数数量应该正常工作
        Object result = methodAccessors.invoke(addTwoIntsIndex, entity, new Object[]{10, 20});
        assertEquals(30, ((Integer) result).intValue());

        result = methodAccessors.invoke(addThreeDoublesIndex, entity, new Object[]{1.0, 2.0, 3.0});
        assertEquals(6.0, ((Double) result).doubleValue(), 0.000001);

        methodAccessors.invoke(setIntIndex, entity, new Object[]{100});
        assertEquals(100, ((Integer) methodAccessors.invoke(getIntIndex, entity)).intValue());

        // void方法无参数
        result = methodAccessors.invoke(voidMethodIndex, entity);
        assertNull(result);
    }

    // ==================== 参数类型不匹配的测试 ====================

    @Test
    void testWrongArgumentTypeForInt() {
        // 测试int参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int addIntIndex = methodAccessors.getMethodIndex("addInt", int.class);

        // int参数不能接收String - 会抛出ClassCastException
        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setIntIndex, entity, new Object[]{"not a number"});
        });

        // int参数不能接收long - 会抛出ClassCastException
        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setIntIndex, entity, new Object[]{100L});
        });

        // int参数不能接收double - 会抛出ClassCastException
        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setIntIndex, entity, new Object[]{1.5});
        });

        // int参数不能接收boolean - 会抛出ClassCastException
        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setIntIndex, entity, new Object[]{true});
        });

        // 正确的int类型应该工作
        methodAccessors.invoke(setIntIndex, entity, new Object[]{42});
        assertEquals(42, ((Integer) methodAccessors.invoke(addIntIndex, entity, new Object[]{0})).intValue());
    }

    @Test
    void testWrongArgumentTypeForLong() {
        // 测试long参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setLongIndex = methodAccessors.getMethodIndex("setLong", long.class);
        int addLongIndex = methodAccessors.getMethodIndex("addLong", long.class);

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setLongIndex, entity, new Object[]{"not a number"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setLongIndex, entity, new Object[]{1.5});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setLongIndex, entity, new Object[]{true});
        });

        // 正确的long类型应该工作
        methodAccessors.invoke(setLongIndex, entity, new Object[]{1000L});
        assertEquals(1000L, ((Long) methodAccessors.invoke(addLongIndex, entity, new Object[]{0L})).longValue());
    }

    @Test
    void testWrongArgumentTypeForFloat() {
        // 测试float参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setFloatIndex = methodAccessors.getMethodIndex("setFloat", float.class);

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setFloatIndex, entity, new Object[]{"not a number"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setFloatIndex, entity, new Object[]{true});
        });

        // 正确的float类型应该工作
        methodAccessors.invoke(setFloatIndex, entity, new Object[]{3.14f});
        assertEquals(3.14f, ((Float) methodAccessors.invoke(methodAccessors.getMethodIndex("getFloat"), entity)).floatValue(), 0.0001f);
    }

    @Test
    void testWrongArgumentTypeForDouble() {
        // 测试double参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setDoubleIndex = methodAccessors.getMethodIndex("setDouble", double.class);

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setDoubleIndex, entity, new Object[]{"not a number"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setDoubleIndex, entity, new Object[]{true});
        });

        // 正确的double类型应该工作
        methodAccessors.invoke(setDoubleIndex, entity, new Object[]{2.71828});
        assertEquals(2.71828, ((Double) methodAccessors.invoke(methodAccessors.getMethodIndex("getDouble"), entity)).doubleValue(), 0.000001);
    }

    @Test
    void testWrongArgumentTypeForBoolean() {
        // 测试boolean参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setBooleanIndex = methodAccessors.getMethodIndex("setBoolean", boolean.class);

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setBooleanIndex, entity, new Object[]{"not a boolean"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setBooleanIndex, entity, new Object[]{1});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setBooleanIndex, entity, new Object[]{1.0});
        });

        // 正确的boolean类型应该工作
        methodAccessors.invoke(setBooleanIndex, entity, new Object[]{true});
        assertEquals(true, methodAccessors.invoke(methodAccessors.getMethodIndex("getBoolean"), entity));
    }

    @Test
    void testWrongArgumentTypeForByte() {
        // 测试byte参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setByteIndex = methodAccessors.getMethodIndex("setByte", byte.class);

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setByteIndex, entity, new Object[]{"not a number"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setByteIndex, entity, new Object[]{true});
        });

        // 正确的byte类型应该工作
        methodAccessors.invoke(setByteIndex, entity, new Object[]{(byte) 42});
        assertEquals((byte) 42, ((Byte) methodAccessors.invoke(methodAccessors.getMethodIndex("getByte"), entity)).byteValue());
    }

    @Test
    void testWrongArgumentTypeForShort() {
        // 测试short参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setShortIndex = methodAccessors.getMethodIndex("setShort", short.class);

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setShortIndex, entity, new Object[]{"not a number"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setShortIndex, entity, new Object[]{true});
        });

        // 正确的short类型应该工作
        methodAccessors.invoke(setShortIndex, entity, new Object[]{(short) 123});
        assertEquals((short) 123, ((Short) methodAccessors.invoke(methodAccessors.getMethodIndex("getShort"), entity)).shortValue());
    }

    @Test
    void testWrongArgumentTypeForChar() {
        // 测试char参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setCharIndex = methodAccessors.getMethodIndex("setChar", char.class);

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setCharIndex, entity, new Object[]{"not a char"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setCharIndex, entity, new Object[]{65});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setCharIndex, entity, new Object[]{true});
        });

        // 正确的char类型应该工作
        methodAccessors.invoke(setCharIndex, entity, new Object[]{'A'});
        assertEquals('A', ((Character) methodAccessors.invoke(methodAccessors.getMethodIndex("getChar"), entity)).charValue());
    }

    @Test
    void testWrongArgumentTypeForString() {
        // 测试String参数传入错误类型
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int setStringIndex = methodAccessors.getMethodIndex("setString", String.class);

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setStringIndex, entity, new Object[]{123});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(setStringIndex, entity, new Object[]{true});
        });

        // 正确的String类型应该工作
        methodAccessors.invoke(setStringIndex, entity, new Object[]{"test"});
        assertEquals("test", methodAccessors.invoke(methodAccessors.getMethodIndex("getString"), entity));
    }

    @Test
    void testMixedWrongArgumentTypes() {
        // 测试多参数方法中的类型不匹配
        // 注意：MethodInvoker不做类型检查，直接进行类型转换，会抛出ClassCastException
        int addTwoIntsIndex = methodAccessors.getMethodIndex("addTwoInts", int.class, int.class);
        int addThreeDoublesIndex = methodAccessors.getMethodIndex("addThreeDoubles", double.class, double.class, double.class);
        int concatenateIndex = methodAccessors.getMethodIndex("concatenate", String.class, String.class);

        // 多参数方法中部分参数类型错误
        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(addTwoIntsIndex, entity, new Object[]{10, "20"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(addTwoIntsIndex, entity, new Object[]{"10", 20});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(addThreeDoublesIndex, entity, new Object[]{1.0, 2.0, "3.0"});
        });

        assertThrows(ClassCastException.class, () -> {
            methodAccessors.invoke(concatenateIndex, entity, new Object[]{"a", 123});
        });

        // 正确的参数类型应该工作
        Object result = methodAccessors.invoke(addTwoIntsIndex, entity, new Object[]{10, 20});
        assertEquals(30, ((Integer) result).intValue());

        result = methodAccessors.invoke(concatenateIndex, entity, new Object[]{"hello", "world"});
        assertEquals("helloworld", result);
    }

    @Test
    void testArrayParameter() {
        int concatenateIndex = methodAccessors.getMethodIndex("concatenate", String.class, String.class);
        Object result = methodAccessors.invoke(concatenateIndex, entity, new Object[]{"hello", "world"});
        assertEquals("helloworld", result);
    }

    // ==================== 数值溢出测试 ====================

    @Test
    void testIntOverflow() {
        int addIndex = methodAccessors.getMethodIndex("add", int.class, int.class);

        // Integer.MAX_VALUE + 1 应该溢出变成负数
        int result = methodAccessors.intInvoke(addIndex, entity, Integer.MAX_VALUE, 1);
        assertEquals(Integer.MIN_VALUE, result);

        // Integer.MIN_VALUE - 1 应该溢出变成正数
        result = methodAccessors.intInvoke(addIndex, entity, Integer.MIN_VALUE, -1);
        assertEquals(Integer.MAX_VALUE, result);
    }

    @Test
    void testIntMultiplyOverflow() {
        int multiplyIndex = methodAccessors.getMethodIndex("multiply", int.class, int.class);

        // 46341 * 46341 会溢出 (超过 Integer.MAX_VALUE)
        int result = methodAccessors.intInvoke(multiplyIndex, entity, 46341, 46341);
        assertTrue(result < 0); // 溢出后变成负数
    }

    @Test
    void testLongOverflow() {
        int addIndex = methodAccessors.getMethodIndex("addTwoLongs", long.class, long.class);

        // Long.MAX_VALUE + 1 应该溢出变成负数
        Object result = methodAccessors.invoke(addIndex, entity, Long.MAX_VALUE, 1L);
        assertEquals(Long.MIN_VALUE, ((Long) result).longValue());

        // Long.MIN_VALUE - 1 应该溢出变成正数
        result = methodAccessors.invoke(addIndex, entity, Long.MIN_VALUE, -1L);
        assertEquals(Long.MAX_VALUE, ((Long) result).longValue());
    }

    @Test
    void testSubtractUnderflow() {
        int subtractIndex = methodAccessors.getMethodIndex("subtract", int.class, int.class);

        // Integer.MIN_VALUE - 1 应该溢出变成 MAX_VALUE
        int result = methodAccessors.intInvoke(subtractIndex, entity, Integer.MIN_VALUE, 1);
        assertEquals(Integer.MAX_VALUE, result);
    }

    // ==================== 数组/对象参数测试 ====================

    @Test
    void testArrayReturnType() {
        int getArrayIndex = methodAccessors.getMethodIndex("getIntArray");

        entity.setInt(10);
        Object result = methodAccessors.invoke(getArrayIndex, entity);

        assertNotNull(result);
        assertTrue(result instanceof int[]);
        int[] array = (int[]) result;
        assertEquals(3, array.length);
        assertEquals(10, array[0]);
        assertEquals(11, array[1]);
        assertEquals(12, array[2]);
    }

    @Test
    void testArrayArgument() {
        int sumArrayIndex = methodAccessors.getMethodIndex("sumArray", int[].class);

        int[] testArray = new int[]{1, 2, 3, 4, 5};
        Object result = methodAccessors.invoke(sumArrayIndex, entity, new Object[]{testArray});

        assertNotNull(result);
        assertEquals(15, ((Integer) result).intValue());
    }

    @Test
    void testNullArrayArgument() {
        int sumArrayIndex = methodAccessors.getMethodIndex("sumArray", int[].class);

        Object result = methodAccessors.invoke(sumArrayIndex, entity, new Object[]{null});

        assertNotNull(result);
        assertEquals(0, ((Integer) result).intValue());
    }

    @Test
    void testEmptyArrayArgument() {
        int sumArrayIndex = methodAccessors.getMethodIndex("sumArray", int[].class);

        int[] emptyArray = new int[0];
        Object result = methodAccessors.invoke(sumArrayIndex, entity, new Object[]{emptyArray});

        assertNotNull(result);
        assertEquals(0, ((Integer) result).intValue());
    }

    @Test
    void testObjectArgument() {
        int processObjectIndex = methodAccessors.getMethodIndex("processObject", Object.class);

        Object result = methodAccessors.invoke(processObjectIndex, entity, new Object[]{"test string"});
        assertEquals("test string", result);

        result = methodAccessors.invoke(processObjectIndex, entity, new Object[]{123});
        assertEquals("123", result);

        result = methodAccessors.invoke(processObjectIndex, entity, new Object[]{null});
        assertEquals("null", result);
    }

    @Test
    void testMixedArrayReturnType() {
        int getMixedArrayIndex = methodAccessors.getMethodIndex("getMixedArray");

        entity.setInt(42);
        entity.setString("hello");
        entity.setBoolean(true);

        Object result = methodAccessors.invoke(getMixedArrayIndex, entity);

        assertNotNull(result);
        assertTrue(result instanceof Object[]);
        Object[] array = (Object[]) result;
        assertEquals(3, array.length);
        assertEquals(42, array[0]);
        assertEquals("hello", array[1]);
        assertEquals(true, array[2]);
    }

    @Test
    void testStringArrayReturnType() {
        int getStringArrayIndex = methodAccessors.getMethodIndex("getStringArray");

        entity.setString("test");
        Object result = methodAccessors.invoke(getStringArrayIndex, entity);

        assertNotNull(result);
        assertTrue(result instanceof String[]);
        String[] array = (String[]) result;
        assertEquals(2, array.length);
        assertEquals("test", array[0]);
        assertEquals("test2", array[1]);
    }

    // ==================== 边界索引测试 ====================

    @Test
    void testFirstValidIndex() {
        // 测试第一个有效索引 (获取实际的方法索引)
        int getIntIndex = methodAccessors.getMethodIndex("getInt");
        entity.setInt(123);

        Object result = methodAccessors.invoke(getIntIndex, entity);
        assertEquals(123, ((Integer) result).intValue());
    }

    @Test
    void testLastValidIndex() {
        // 测试最后一个有效索引
        // 获取所有方法索引来找到最后一个
        int voidMethodIndex = methodAccessors.getMethodIndex("voidMethod");

        Object result = methodAccessors.invoke(voidMethodIndex, entity);
        assertNull(result);
    }

    // ==================== 递归方法测试 ====================

    @Test
    void testRecursiveMethod() {
        int factorialIndex = methodAccessors.getMethodIndex("factorial", int.class);

        // factorial(5) = 120
        int result = methodAccessors.intInvoke(factorialIndex, entity, 5);
        assertEquals(120, result);

        // factorial(10) = 3628800
        result = methodAccessors.intInvoke(factorialIndex, entity, 10);
        assertEquals(3628800, result);

        // factorial(0) = 1
        result = methodAccessors.intInvoke(factorialIndex, entity, 0);
        assertEquals(1, result);

        // factorial(1) = 1
        result = methodAccessors.intInvoke(factorialIndex, entity, 1);
        assertEquals(1, result);
    }

    @Test
    void testRecursiveMethodEdgeCase() {
        int factorialIndex = methodAccessors.getMethodIndex("factorial", int.class);

        // factorial(12) = 479001600
        int result = methodAccessors.intInvoke(factorialIndex, entity, 12);
        assertEquals(479001600, result);
    }

    // ==================== 多实例测试 ====================

    @Test
    void testMultipleInstances() {
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");

        TestMethodEntity entity1 = new TestMethodEntity();
        TestMethodEntity entity2 = new TestMethodEntity();

        methodAccessors.invoke1(setIntIndex, entity1, 100);
        methodAccessors.invoke1(setIntIndex, entity2, 200);

        assertEquals(100, ((Integer) methodAccessors.invoke(getIntIndex, entity1)).intValue());
        assertEquals(200, ((Integer) methodAccessors.invoke(getIntIndex, entity2)).intValue());
    }

    // ==================== 混合使用场景测试 ====================

    @Test
    void testMixedInvokeWithArrayAndPrimitives() {
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getArrayIndex = methodAccessors.getMethodIndex("getIntArray");
        int sumArrayIndex = methodAccessors.getMethodIndex("sumArray", int[].class);

        // 设置值
        methodAccessors.invoke1(setIntIndex, entity, 5);

        // 获取数组
        int[] array = (int[]) methodAccessors.invoke(getArrayIndex, entity);
        assertArrayEquals(new int[]{5, 6, 7}, array);

        // 对数组求和
        int sum = ((Integer) methodAccessors.invoke(sumArrayIndex, entity, new Object[]{array})).intValue();
        assertEquals(18, sum);
    }

    // ==================== 空参数测试补充 ====================

    @Test
    void testEmptyObjectArrayInInvoke1() {
        int setIntIndex = methodAccessors.getMethodIndex("setInt", int.class);
        int getIntIndex = methodAccessors.getMethodIndex("getInt");

        // 使用 invoke1 设置值
        methodAccessors.invoke1(setIntIndex, entity, 42);
        assertEquals(42, ((Integer) methodAccessors.invoke(getIntIndex, entity)).intValue());
    }

    // ==================== 2-5 参数方法测试 ====================

    @Test
    void testInvoke2() {
        // 测试 invoke2 方法
        int addTwoIntsIndex = methodAccessors.getMethodIndex("addTwoInts", int.class, int.class);
        int concatenateIndex = methodAccessors.getMethodIndex("concatenate", String.class, String.class);

        Object result = methodAccessors.invoke2(addTwoIntsIndex, entity, 10, 20); // addTwoInts(int, int)
        assertNotNull(result);
        assertEquals(30, ((Integer) result).intValue());

        result = methodAccessors.invoke2(concatenateIndex, entity, "hello", "world"); // concatenate(String, String)
        assertEquals("helloworld", result);
    }

    @Test
    void testInvoke3() {
        // 测试 invoke3 方法
        int addThreeIntsIndex = methodAccessors.getMethodIndex("addThreeInts", int.class, int.class, int.class);
        int concatenateThreeIndex = methodAccessors.getMethodIndex("concatenateThree", String.class, String.class, String.class);

        Object result = methodAccessors.invoke3(addThreeIntsIndex, entity, 1, 2, 3); // addThreeInts(int, int, int)
        assertNotNull(result);
        assertEquals(6, ((Integer) result).intValue());

        result = methodAccessors.invoke3(concatenateThreeIndex, entity, "a", "b", "c"); // concatenateThree(String, String, String)
        assertEquals("abc", result);
    }

    @Test
    void testInvoke4() {
        // 测试 invoke4 方法
        int addFourIntsIndex = methodAccessors.getMethodIndex("addFourInts", int.class, int.class, int.class, int.class);
        int concatenateFourIndex = methodAccessors.getMethodIndex("concatenateFour", String.class, String.class, String.class, String.class);

        Object result = methodAccessors.invoke4(addFourIntsIndex, entity, 1, 2, 3, 4); // addFourInts(int, int, int, int)
        assertNotNull(result);
        assertEquals(10, ((Integer) result).intValue());

        result = methodAccessors.invoke4(concatenateFourIndex, entity, "a", "b", "c", "d"); // concatenateFour(String, String, String, String)
        assertEquals("abcd", result);
    }

    @Test
    void testInvoke5() {
        // 测试 invoke5 方法
        int addFiveIntsIndex = methodAccessors.getMethodIndex("addFiveInts", int.class, int.class, int.class, int.class, int.class);
        int concatenateFiveIndex = methodAccessors.getMethodIndex("concatenateFive", String.class, String.class, String.class, String.class, String.class);

        Object result = methodAccessors.invoke5(addFiveIntsIndex, entity, 1, 2, 3, 4, 5); // addFiveInts(int, int, int, int, int)
        assertNotNull(result);
        assertEquals(15, ((Integer) result).intValue());

        result = methodAccessors.invoke5(concatenateFiveIndex, entity, "a", "b", "c", "d", "e"); // concatenateFive(String, String, String, String, String)
        assertEquals("abcde", result);
    }

    @Test
    void testInvoke2WithVoidReturn() {
        // 测试 invoke2 的 void 返回方法
        int setTwoIntsIndex = methodAccessors.getMethodIndex("setTwoInts", int.class, int.class);

        Object result = methodAccessors.invoke2(setTwoIntsIndex, entity, 100, 200);
        assertNull(result);

        // 验证值被正确设置
        assertEquals(100, entity.getInt());
        assertEquals(200L, entity.getLong());
    }

    @Test
    void testInvoke3WithVoidReturn() {
        // 测试 invoke3 的 void 返回方法
        int setThreeIntsIndex = methodAccessors.getMethodIndex("setThreeInts", int.class, int.class, int.class);

        Object result = methodAccessors.invoke3(setThreeIntsIndex, entity, 1, 2, 3);
        assertNull(result);

        // 验证值被正确设置
        assertEquals(1, entity.getInt());
        assertEquals(2L, entity.getLong());
        assertEquals(3.0f, entity.getFloat(), 0.0001f);
    }

    @Test
    void testInvoke4WithVoidReturn() {
        // 测试 invoke4 的 void 返回方法
        int setFourIntsIndex = methodAccessors.getMethodIndex("setFourInts", int.class, int.class, int.class, int.class);

        Object result = methodAccessors.invoke4(setFourIntsIndex, entity, 1, 2, 3, 4);
        assertNull(result);

        // 验证值被正确设置
        assertEquals(1, entity.getInt());
        assertEquals(2L, entity.getLong());
        assertEquals(3.0f, entity.getFloat(), 0.0001f);
        assertEquals(4.0, entity.getDouble(), 0.000001);
    }

    @Test
    void testInvoke5WithVoidReturn() {
        // 测试 invoke5 的 void 返回方法
        int setFiveIntsIndex = methodAccessors.getMethodIndex("setFiveInts", int.class, int.class, int.class, int.class, int.class);

        Object result = methodAccessors.invoke5(setFiveIntsIndex, entity, 1, 2, 3, 4, 5);
        assertNull(result);

        // 验证值被正确设置
        assertEquals(1, entity.getInt());
        assertEquals(2L, entity.getLong());
        assertEquals(3.0f, entity.getFloat(), 0.0001f);
        assertEquals(4.0, entity.getDouble(), 0.000001);
        assertEquals(true, entity.getBoolean()); // 5 > 0, 所以 booleanValue = true
    }

    @Test
    void testInvoke2MixedTypes() {
        // 测试 invoke2 的混合类型
        int concatenateIndex = methodAccessors.getMethodIndex("concatenate", String.class, String.class);

        Object result = methodAccessors.invoke2(concatenateIndex, entity, "test", "123");
        assertEquals("test123", result);
    }

    @Test
    void testInvoke3MixedTypes() {
        // 测试 invoke3 的混合类型
        int addMixedIndex = methodAccessors.getMethodIndex("addMixed", int.class, long.class, double.class);

        Object result = methodAccessors.invoke3(addMixedIndex, entity, 1, 2L, 3.0);
        assertEquals(6, ((Integer) result).intValue());
    }

    @Test
    void testIndexOutOfBoundsInvoke2To5() {
        // 测试 invoke2-invoke5 的索引越界
        int addTwoIntsIndex = methodAccessors.getMethodIndex("addTwoInts", int.class, int.class);

        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invoke2(-1, entity, 1, 2));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invoke2(1000, entity, 1, 2));

        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invoke3(-1, entity, 1, 2, 3));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invoke3(1000, entity, 1, 2, 3));

        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invoke4(-1, entity, 1, 2, 3, 4));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invoke4(1000, entity, 1, 2, 3, 4));

        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invoke5(-1, entity, 1, 2, 3, 4, 5));
        assertThrows(IllegalArgumentException.class, () -> methodAccessors.invoke5(1000, entity, 1, 2, 3, 4, 5));
    }

    // ==================== 大量方法对象测试 ====================

    @Test
    void testEntityWithMoreThan100Methods() {
        // 测试拥有超过100个方法的实体类 (Field300Entity有600个方法：300个getter + 300个setter)
        MethodAccessors field300Helper = MethodAccessors.of(Field300Entity.class);
        Field300Entity entity300 = new Field300Entity();

        // 测试前10个字段的读写
        for (int i = 1; i <= 10; i++) {
            int setFieldIndex = field300Helper.getMethodIndex("setField" + i, Integer.class);
            int getFieldIndex = field300Helper.getMethodIndex("getField" + i);

            // 设置值
            field300Helper.invoke1(setFieldIndex, entity300, i * 100);

            // 获取值并验证
            Integer value = (Integer) field300Helper.invoke(getFieldIndex, entity300);
            assertEquals(i * 100, value.intValue());
        }

        // 测试中间字段的读写 (field150)
        int setField150Index = field300Helper.getMethodIndex("setField150", Integer.class);
        int getField150Index = field300Helper.getMethodIndex("getField150");
        field300Helper.invoke1(setField150Index, entity300, 15000);
        assertEquals(15000, ((Integer) field300Helper.invoke(getField150Index, entity300)).intValue());

        // 测试最后几个字段的读写
        for (int i = 295; i <= 300; i++) {
            int setFieldIndex = field300Helper.getMethodIndex("setField" + i, Integer.class);
            int getFieldIndex = field300Helper.getMethodIndex("getField" + i);

            // 设置值
            field300Helper.invoke1(setFieldIndex, entity300, i * 100);

            // 获取值并验证
            Integer value = (Integer) field300Helper.invoke(getFieldIndex, entity300);
            assertEquals(i * 100, value.intValue());
        }
    }
}
