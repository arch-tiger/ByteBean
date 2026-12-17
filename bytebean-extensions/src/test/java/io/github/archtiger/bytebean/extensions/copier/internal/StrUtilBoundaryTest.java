package io.github.archtiger.bytebean.extensions.copier.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * StrUtil 极端边界测试（EB-001 ~ EB-005）。
 * <p>
 * 用例定义见 docs/extensions/测试用例/StrUtil测试用例.md。
 */
class StrUtilBoundaryTest {

    /** EB-001 */
    @Test
    void upperFirst_withNull_shouldThrowNpe() {
        assertThrows(NullPointerException.class, () -> StrUtil.upperFirst(null));
    }

    /** EB-002 */
    @Test
    void lowerFirst_withNull_shouldThrowNpe() {
        assertThrows(NullPointerException.class, () -> StrUtil.lowerFirst(null));
    }

    /** EB-003 */
    @Test
    void conversion_withSingleChar() {
        assertEquals("A", StrUtil.upperFirst("a"));
        assertEquals("a", StrUtil.lowerFirst("A"));
    }

    /** EB-004 */
    @Test
    void conversion_shouldKeepRestOfWord() {
        assertEquals("HELLO", StrUtil.upperFirst("hELLO"));
        assertEquals("hELLO", StrUtil.lowerFirst("HELLO"));
    }

    /** EB-005：代理对首字符不可转换，原样返回 */
    @Test
    void conversion_withSurrogatePairFirstChar_shouldReturnAsIs() {
        final String emoji = "\uD83D\uDE00x";
        assertEquals(emoji, StrUtil.upperFirst(emoji));
        assertEquals(emoji, StrUtil.lowerFirst(emoji));
    }
}
