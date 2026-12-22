package io.github.archtiger.bytebean.core.fixtures.field;

import lombok.Getter;
import lombok.Setter;

/**
 * EB-020 分片夹具：20 个可写 int 字段 + 32 个 final int 字段，共 52 个。
 * <p>
 * 解析排序把可写字段排在 final 字段之前，通用 get 覆盖全部 52 个索引，
 * 通用 set 只保留 20 个可写字段；按真实字节长度读写均超过单片体内联阈值。
 */
@Getter
@Setter
public class ShardedFieldEntity {

    private int writable0;
    private int writable1;
    private int writable2;
    private int writable3;
    private int writable4;
    private int writable5;
    private int writable6;
    private int writable7;
    private int writable8;
    private int writable9;
    private int writable10;
    private int writable11;
    private int writable12;
    private int writable13;
    private int writable14;
    private int writable15;
    private int writable16;
    private int writable17;
    private int writable18;
    private int writable19;

    private final int finalField0 = 800;
    private final int finalField1 = 801;
    private final int finalField2 = 802;
    private final int finalField3 = 803;
    private final int finalField4 = 804;
    private final int finalField5 = 805;
    private final int finalField6 = 806;
    private final int finalField7 = 807;
    private final int finalField8 = 808;
    private final int finalField9 = 809;
    private final int finalField10 = 810;
    private final int finalField11 = 811;
    private final int finalField12 = 812;
    private final int finalField13 = 813;
    private final int finalField14 = 814;
    private final int finalField15 = 815;
    private final int finalField16 = 816;
    private final int finalField17 = 817;
    private final int finalField18 = 818;
    private final int finalField19 = 819;
    private final int finalField20 = 820;
    private final int finalField21 = 821;
    private final int finalField22 = 822;
    private final int finalField23 = 823;
    private final int finalField24 = 824;
    private final int finalField25 = 825;
    private final int finalField26 = 826;
    private final int finalField27 = 827;
    private final int finalField28 = 828;
    private final int finalField29 = 829;
    private final int finalField30 = 830;
    private final int finalField31 = 831;
}
