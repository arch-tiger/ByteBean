package com.github.archtiger.bytebean.benchmarks.core.fixtures.entity;

/**
 * 250 参数构造器基准夹具（JMH 用例 PF-003）。
 * <p>
 * 构造器接收 250 个 {@code int} 参数，用于比较直接调用、传统反射、Hutool ReflectUtil、
 * MethodHandle 与 ByteBean {@code ConstructorAccessors} 的实例化开销。
 * 字段仅保留参数个数与累加和，用于确认参数确实传入；字段为 public，便于基准消费实例状态。
 * 本类不含其他构造器，保证「参数类型数组 → 索引」映射唯一。
 */
public class Constructor250Entity {

    /** 传入参数个数，用于确认 250 个参数全部进入构造器。 */
    public final int parameterCount;

    /** 全部参数的累加和，用于确认参数值按序传入。 */
    public final int sum;

    /**
     * 接收 250 个 int 参数的构造器。
     *
     * @param p1 第 1 个参数
     */
    public Constructor250Entity(int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, int p9, int p10, int p11, int p12, int p13, int p14, int p15, int p16, int p17, int p18, int p19, int p20, int p21, int p22, int p23, int p24, int p25, int p26, int p27, int p28, int p29, int p30, int p31, int p32, int p33, int p34, int p35, int p36, int p37, int p38, int p39, int p40, int p41, int p42, int p43, int p44, int p45, int p46, int p47, int p48, int p49, int p50, int p51, int p52, int p53, int p54, int p55, int p56, int p57, int p58, int p59, int p60, int p61, int p62, int p63, int p64, int p65, int p66, int p67, int p68, int p69, int p70, int p71, int p72, int p73, int p74, int p75, int p76, int p77, int p78, int p79, int p80, int p81, int p82, int p83, int p84, int p85, int p86, int p87, int p88, int p89, int p90, int p91, int p92, int p93, int p94, int p95, int p96, int p97, int p98, int p99, int p100, int p101, int p102, int p103, int p104, int p105, int p106, int p107, int p108, int p109, int p110, int p111, int p112, int p113, int p114, int p115, int p116, int p117, int p118, int p119, int p120, int p121, int p122, int p123, int p124, int p125, int p126, int p127, int p128, int p129, int p130, int p131, int p132, int p133, int p134, int p135, int p136, int p137, int p138, int p139, int p140, int p141, int p142, int p143, int p144, int p145, int p146, int p147, int p148, int p149, int p150, int p151, int p152, int p153, int p154, int p155, int p156, int p157, int p158, int p159, int p160, int p161, int p162, int p163, int p164, int p165, int p166, int p167, int p168, int p169, int p170, int p171, int p172, int p173, int p174, int p175, int p176, int p177, int p178, int p179, int p180, int p181, int p182, int p183, int p184, int p185, int p186, int p187, int p188, int p189, int p190, int p191, int p192, int p193, int p194, int p195, int p196, int p197, int p198, int p199, int p200, int p201, int p202, int p203, int p204, int p205, int p206, int p207, int p208, int p209, int p210, int p211, int p212, int p213, int p214, int p215, int p216, int p217, int p218, int p219, int p220, int p221, int p222, int p223, int p224, int p225, int p226, int p227, int p228, int p229, int p230, int p231, int p232, int p233, int p234, int p235, int p236, int p237, int p238, int p239, int p240, int p241, int p242, int p243, int p244, int p245, int p246, int p247, int p248, int p249, int p250) {
        this.parameterCount = 250;
        this.sum = p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9 + p10
                + p11 + p12 + p13 + p14 + p15 + p16 + p17 + p18 + p19 + p20
                + p21 + p22 + p23 + p24 + p25 + p26 + p27 + p28 + p29 + p30
                + p31 + p32 + p33 + p34 + p35 + p36 + p37 + p38 + p39 + p40
                + p41 + p42 + p43 + p44 + p45 + p46 + p47 + p48 + p49 + p50
                + p51 + p52 + p53 + p54 + p55 + p56 + p57 + p58 + p59 + p60
                + p61 + p62 + p63 + p64 + p65 + p66 + p67 + p68 + p69 + p70
                + p71 + p72 + p73 + p74 + p75 + p76 + p77 + p78 + p79 + p80
                + p81 + p82 + p83 + p84 + p85 + p86 + p87 + p88 + p89 + p90
                + p91 + p92 + p93 + p94 + p95 + p96 + p97 + p98 + p99 + p100
                + p101 + p102 + p103 + p104 + p105 + p106 + p107 + p108 + p109 + p110
                + p111 + p112 + p113 + p114 + p115 + p116 + p117 + p118 + p119 + p120
                + p121 + p122 + p123 + p124 + p125 + p126 + p127 + p128 + p129 + p130
                + p131 + p132 + p133 + p134 + p135 + p136 + p137 + p138 + p139 + p140
                + p141 + p142 + p143 + p144 + p145 + p146 + p147 + p148 + p149 + p150
                + p151 + p152 + p153 + p154 + p155 + p156 + p157 + p158 + p159 + p160
                + p161 + p162 + p163 + p164 + p165 + p166 + p167 + p168 + p169 + p170
                + p171 + p172 + p173 + p174 + p175 + p176 + p177 + p178 + p179 + p180
                + p181 + p182 + p183 + p184 + p185 + p186 + p187 + p188 + p189 + p190
                + p191 + p192 + p193 + p194 + p195 + p196 + p197 + p198 + p199 + p200
                + p201 + p202 + p203 + p204 + p205 + p206 + p207 + p208 + p209 + p210
                + p211 + p212 + p213 + p214 + p215 + p216 + p217 + p218 + p219 + p220
                + p221 + p222 + p223 + p224 + p225 + p226 + p227 + p228 + p229 + p230
                + p231 + p232 + p233 + p234 + p235 + p236 + p237 + p238 + p239 + p240
                + p241 + p242 + p243 + p244 + p245 + p246 + p247 + p248 + p249 + p250;
    }
}
