package io.github.archtiger.bytebean.core.fixtures.field;

import lombok.Getter;

/**
 * EB-021 夹具：30 个 final int 字段，无可写字段。
 * <p>
 * 通用 set 单片体估算超过内联阈值、会进入分片决策，但可写字段数为 0，
 * 因此 set 入口只保留兜底分支；通用 get 仍覆盖全部索引。
 */
@Getter
public class AllFinalShardedFieldEntity {

    private final int finalField0 = 500;
    private final int finalField1 = 501;
    private final int finalField2 = 502;
    private final int finalField3 = 503;
    private final int finalField4 = 504;
    private final int finalField5 = 505;
    private final int finalField6 = 506;
    private final int finalField7 = 507;
    private final int finalField8 = 508;
    private final int finalField9 = 509;
    private final int finalField10 = 510;
    private final int finalField11 = 511;
    private final int finalField12 = 512;
    private final int finalField13 = 513;
    private final int finalField14 = 514;
    private final int finalField15 = 515;
    private final int finalField16 = 516;
    private final int finalField17 = 517;
    private final int finalField18 = 518;
    private final int finalField19 = 519;
    private final int finalField20 = 520;
    private final int finalField21 = 521;
    private final int finalField22 = 522;
    private final int finalField23 = 523;
    private final int finalField24 = 524;
    private final int finalField25 = 525;
    private final int finalField26 = 526;
    private final int finalField27 = 527;
    private final int finalField28 = 528;
    private final int finalField29 = 529;
}
