package io.github.archtiger.bytebean.extensions.copier.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * StrUtil 完整功能测试（FT-001 ~ FT-006）。
 * <p>
 * 用例定义见 docs/extensions/测试用例/StrUtil测试用例.md。
 */
class StrUtilTest {

    /** FT-001 */
    @Test
    void upperFirst_shouldCapitalizeFirstChar() {
        assertEquals("Name", StrUtil.upperFirst("name"));
        assertEquals("Name", StrUtil.upperFirst("Name"));
    }

    /** FT-002 */
    @Test
    void upperFirst_withEmptyString_shouldReturnAsIs() {
        assertEquals("", StrUtil.upperFirst(""));
    }

    /** FT-003 */
    @Test
    void upperFirst_withUncapitalizableFirstChar_shouldReturnAsIs() {
        assertEquals("1abc", StrUtil.upperFirst("1abc"));
        assertEquals("_ab", StrUtil.upperFirst("_ab"));
    }

    /** FT-004 */
    @Test
    void upperFirst_shouldSupportNonAscii() {
        assertEquals("Über", StrUtil.upperFirst("über"));
    }

    /** FT-005 */
    @Test
    void lowerFirst_shouldOnlyTouchFirstChar() {
        assertEquals("name", StrUtil.lowerFirst("Name"));
        assertEquals("nAME", StrUtil.lowerFirst("NAME"));
        assertEquals("name", StrUtil.lowerFirst("name"));
    }

    /** FT-006 */
    @Test
    void lowerFirst_withEmptyOrUnlowercasableFirstChar_shouldReturnAsIs() {
        assertEquals("", StrUtil.lowerFirst(""));
        assertEquals("1abc", StrUtil.lowerFirst("1abc"));
    }
}
