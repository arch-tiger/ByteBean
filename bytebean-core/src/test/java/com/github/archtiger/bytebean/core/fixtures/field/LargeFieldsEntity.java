package com.github.archtiger.bytebean.core.fixtures.field;

/**
 * 夹具 I：超大字段实体（1000 个 Integer 字段，超过字节码策略阈值 500）。<p>
 * 用例 FT-040 / EB-048 依赖：FieldByteCodeInvoker.of 对本类返回 null（超阈值放弃生成），
 * 工厂自动回退到 VarHandle 策略。
 * <p>
 * 共 1000 个 public Integer 字段 field1 … field1000，构造器声明为 public，供跨包测试实例化。
 */
public class LargeFieldsEntity {

    /** 普通可读写 Integer 字段（第 1 个） */
    public Integer field1;
    /** 普通可读写 Integer 字段（第 2 个） */
    public Integer field2;
    /** 普通可读写 Integer 字段（第 3 个） */
    public Integer field3;
    /** 普通可读写 Integer 字段（第 4 个） */
    public Integer field4;
    /** 普通可读写 Integer 字段（第 5 个） */
    public Integer field5;
    /** 普通可读写 Integer 字段（第 6 个） */
    public Integer field6;
    /** 普通可读写 Integer 字段（第 7 个） */
    public Integer field7;
    /** 普通可读写 Integer 字段（第 8 个） */
    public Integer field8;
    /** 普通可读写 Integer 字段（第 9 个） */
    public Integer field9;
    /** 普通可读写 Integer 字段（第 10 个） */
    public Integer field10;
    /** 普通可读写 Integer 字段（第 11 个） */
    public Integer field11;
    /** 普通可读写 Integer 字段（第 12 个） */
    public Integer field12;
    /** 普通可读写 Integer 字段（第 13 个） */
    public Integer field13;
    /** 普通可读写 Integer 字段（第 14 个） */
    public Integer field14;
    /** 普通可读写 Integer 字段（第 15 个） */
    public Integer field15;
    /** 普通可读写 Integer 字段（第 16 个） */
    public Integer field16;
    /** 普通可读写 Integer 字段（第 17 个） */
    public Integer field17;
    /** 普通可读写 Integer 字段（第 18 个） */
    public Integer field18;
    /** 普通可读写 Integer 字段（第 19 个） */
    public Integer field19;
    /** 普通可读写 Integer 字段（第 20 个） */
    public Integer field20;
    /** 普通可读写 Integer 字段（第 21 个） */
    public Integer field21;
    /** 普通可读写 Integer 字段（第 22 个） */
    public Integer field22;
    /** 普通可读写 Integer 字段（第 23 个） */
    public Integer field23;
    /** 普通可读写 Integer 字段（第 24 个） */
    public Integer field24;
    /** 普通可读写 Integer 字段（第 25 个） */
    public Integer field25;
    /** 普通可读写 Integer 字段（第 26 个） */
    public Integer field26;
    /** 普通可读写 Integer 字段（第 27 个） */
    public Integer field27;
    /** 普通可读写 Integer 字段（第 28 个） */
    public Integer field28;
    /** 普通可读写 Integer 字段（第 29 个） */
    public Integer field29;
    /** 普通可读写 Integer 字段（第 30 个） */
    public Integer field30;
    /** 普通可读写 Integer 字段（第 31 个） */
    public Integer field31;
    /** 普通可读写 Integer 字段（第 32 个） */
    public Integer field32;
    /** 普通可读写 Integer 字段（第 33 个） */
    public Integer field33;
    /** 普通可读写 Integer 字段（第 34 个） */
    public Integer field34;
    /** 普通可读写 Integer 字段（第 35 个） */
    public Integer field35;
    /** 普通可读写 Integer 字段（第 36 个） */
    public Integer field36;
    /** 普通可读写 Integer 字段（第 37 个） */
    public Integer field37;
    /** 普通可读写 Integer 字段（第 38 个） */
    public Integer field38;
    /** 普通可读写 Integer 字段（第 39 个） */
    public Integer field39;
    /** 普通可读写 Integer 字段（第 40 个） */
    public Integer field40;
    /** 普通可读写 Integer 字段（第 41 个） */
    public Integer field41;
    /** 普通可读写 Integer 字段（第 42 个） */
    public Integer field42;
    /** 普通可读写 Integer 字段（第 43 个） */
    public Integer field43;
    /** 普通可读写 Integer 字段（第 44 个） */
    public Integer field44;
    /** 普通可读写 Integer 字段（第 45 个） */
    public Integer field45;
    /** 普通可读写 Integer 字段（第 46 个） */
    public Integer field46;
    /** 普通可读写 Integer 字段（第 47 个） */
    public Integer field47;
    /** 普通可读写 Integer 字段（第 48 个） */
    public Integer field48;
    /** 普通可读写 Integer 字段（第 49 个） */
    public Integer field49;
    /** 普通可读写 Integer 字段（第 50 个） */
    public Integer field50;

    /** 普通可读写 Integer 字段（第 51 个） */
    public Integer field51;
    /** 普通可读写 Integer 字段（第 52 个） */
    public Integer field52;
    /** 普通可读写 Integer 字段（第 53 个） */
    public Integer field53;
    /** 普通可读写 Integer 字段（第 54 个） */
    public Integer field54;
    /** 普通可读写 Integer 字段（第 55 个） */
    public Integer field55;
    /** 普通可读写 Integer 字段（第 56 个） */
    public Integer field56;
    /** 普通可读写 Integer 字段（第 57 个） */
    public Integer field57;
    /** 普通可读写 Integer 字段（第 58 个） */
    public Integer field58;
    /** 普通可读写 Integer 字段（第 59 个） */
    public Integer field59;
    /** 普通可读写 Integer 字段（第 60 个） */
    public Integer field60;
    /** 普通可读写 Integer 字段（第 61 个） */
    public Integer field61;
    /** 普通可读写 Integer 字段（第 62 个） */
    public Integer field62;
    /** 普通可读写 Integer 字段（第 63 个） */
    public Integer field63;
    /** 普通可读写 Integer 字段（第 64 个） */
    public Integer field64;
    /** 普通可读写 Integer 字段（第 65 个） */
    public Integer field65;
    /** 普通可读写 Integer 字段（第 66 个） */
    public Integer field66;
    /** 普通可读写 Integer 字段（第 67 个） */
    public Integer field67;
    /** 普通可读写 Integer 字段（第 68 个） */
    public Integer field68;
    /** 普通可读写 Integer 字段（第 69 个） */
    public Integer field69;
    /** 普通可读写 Integer 字段（第 70 个） */
    public Integer field70;
    /** 普通可读写 Integer 字段（第 71 个） */
    public Integer field71;
    /** 普通可读写 Integer 字段（第 72 个） */
    public Integer field72;
    /** 普通可读写 Integer 字段（第 73 个） */
    public Integer field73;
    /** 普通可读写 Integer 字段（第 74 个） */
    public Integer field74;
    /** 普通可读写 Integer 字段（第 75 个） */
    public Integer field75;
    /** 普通可读写 Integer 字段（第 76 个） */
    public Integer field76;
    /** 普通可读写 Integer 字段（第 77 个） */
    public Integer field77;
    /** 普通可读写 Integer 字段（第 78 个） */
    public Integer field78;
    /** 普通可读写 Integer 字段（第 79 个） */
    public Integer field79;
    /** 普通可读写 Integer 字段（第 80 个） */
    public Integer field80;
    /** 普通可读写 Integer 字段（第 81 个） */
    public Integer field81;
    /** 普通可读写 Integer 字段（第 82 个） */
    public Integer field82;
    /** 普通可读写 Integer 字段（第 83 个） */
    public Integer field83;
    /** 普通可读写 Integer 字段（第 84 个） */
    public Integer field84;
    /** 普通可读写 Integer 字段（第 85 个） */
    public Integer field85;
    /** 普通可读写 Integer 字段（第 86 个） */
    public Integer field86;
    /** 普通可读写 Integer 字段（第 87 个） */
    public Integer field87;
    /** 普通可读写 Integer 字段（第 88 个） */
    public Integer field88;
    /** 普通可读写 Integer 字段（第 89 个） */
    public Integer field89;
    /** 普通可读写 Integer 字段（第 90 个） */
    public Integer field90;
    /** 普通可读写 Integer 字段（第 91 个） */
    public Integer field91;
    /** 普通可读写 Integer 字段（第 92 个） */
    public Integer field92;
    /** 普通可读写 Integer 字段（第 93 个） */
    public Integer field93;
    /** 普通可读写 Integer 字段（第 94 个） */
    public Integer field94;
    /** 普通可读写 Integer 字段（第 95 个） */
    public Integer field95;
    /** 普通可读写 Integer 字段（第 96 个） */
    public Integer field96;
    /** 普通可读写 Integer 字段（第 97 个） */
    public Integer field97;
    /** 普通可读写 Integer 字段（第 98 个） */
    public Integer field98;
    /** 普通可读写 Integer 字段（第 99 个） */
    public Integer field99;
    /** 普通可读写 Integer 字段（第 100 个） */
    public Integer field100;

    /** 普通可读写 Integer 字段（第 101 个） */
    public Integer field101;
    /** 普通可读写 Integer 字段（第 102 个） */
    public Integer field102;
    /** 普通可读写 Integer 字段（第 103 个） */
    public Integer field103;
    /** 普通可读写 Integer 字段（第 104 个） */
    public Integer field104;
    /** 普通可读写 Integer 字段（第 105 个） */
    public Integer field105;
    /** 普通可读写 Integer 字段（第 106 个） */
    public Integer field106;
    /** 普通可读写 Integer 字段（第 107 个） */
    public Integer field107;
    /** 普通可读写 Integer 字段（第 108 个） */
    public Integer field108;
    /** 普通可读写 Integer 字段（第 109 个） */
    public Integer field109;
    /** 普通可读写 Integer 字段（第 110 个） */
    public Integer field110;
    /** 普通可读写 Integer 字段（第 111 个） */
    public Integer field111;
    /** 普通可读写 Integer 字段（第 112 个） */
    public Integer field112;
    /** 普通可读写 Integer 字段（第 113 个） */
    public Integer field113;
    /** 普通可读写 Integer 字段（第 114 个） */
    public Integer field114;
    /** 普通可读写 Integer 字段（第 115 个） */
    public Integer field115;
    /** 普通可读写 Integer 字段（第 116 个） */
    public Integer field116;
    /** 普通可读写 Integer 字段（第 117 个） */
    public Integer field117;
    /** 普通可读写 Integer 字段（第 118 个） */
    public Integer field118;
    /** 普通可读写 Integer 字段（第 119 个） */
    public Integer field119;
    /** 普通可读写 Integer 字段（第 120 个） */
    public Integer field120;
    /** 普通可读写 Integer 字段（第 121 个） */
    public Integer field121;
    /** 普通可读写 Integer 字段（第 122 个） */
    public Integer field122;
    /** 普通可读写 Integer 字段（第 123 个） */
    public Integer field123;
    /** 普通可读写 Integer 字段（第 124 个） */
    public Integer field124;
    /** 普通可读写 Integer 字段（第 125 个） */
    public Integer field125;
    /** 普通可读写 Integer 字段（第 126 个） */
    public Integer field126;
    /** 普通可读写 Integer 字段（第 127 个） */
    public Integer field127;
    /** 普通可读写 Integer 字段（第 128 个） */
    public Integer field128;
    /** 普通可读写 Integer 字段（第 129 个） */
    public Integer field129;
    /** 普通可读写 Integer 字段（第 130 个） */
    public Integer field130;
    /** 普通可读写 Integer 字段（第 131 个） */
    public Integer field131;
    /** 普通可读写 Integer 字段（第 132 个） */
    public Integer field132;
    /** 普通可读写 Integer 字段（第 133 个） */
    public Integer field133;
    /** 普通可读写 Integer 字段（第 134 个） */
    public Integer field134;
    /** 普通可读写 Integer 字段（第 135 个） */
    public Integer field135;
    /** 普通可读写 Integer 字段（第 136 个） */
    public Integer field136;
    /** 普通可读写 Integer 字段（第 137 个） */
    public Integer field137;
    /** 普通可读写 Integer 字段（第 138 个） */
    public Integer field138;
    /** 普通可读写 Integer 字段（第 139 个） */
    public Integer field139;
    /** 普通可读写 Integer 字段（第 140 个） */
    public Integer field140;
    /** 普通可读写 Integer 字段（第 141 个） */
    public Integer field141;
    /** 普通可读写 Integer 字段（第 142 个） */
    public Integer field142;
    /** 普通可读写 Integer 字段（第 143 个） */
    public Integer field143;
    /** 普通可读写 Integer 字段（第 144 个） */
    public Integer field144;
    /** 普通可读写 Integer 字段（第 145 个） */
    public Integer field145;
    /** 普通可读写 Integer 字段（第 146 个） */
    public Integer field146;
    /** 普通可读写 Integer 字段（第 147 个） */
    public Integer field147;
    /** 普通可读写 Integer 字段（第 148 个） */
    public Integer field148;
    /** 普通可读写 Integer 字段（第 149 个） */
    public Integer field149;
    /** 普通可读写 Integer 字段（第 150 个） */
    public Integer field150;

    /** 普通可读写 Integer 字段（第 151 个） */
    public Integer field151;
    /** 普通可读写 Integer 字段（第 152 个） */
    public Integer field152;
    /** 普通可读写 Integer 字段（第 153 个） */
    public Integer field153;
    /** 普通可读写 Integer 字段（第 154 个） */
    public Integer field154;
    /** 普通可读写 Integer 字段（第 155 个） */
    public Integer field155;
    /** 普通可读写 Integer 字段（第 156 个） */
    public Integer field156;
    /** 普通可读写 Integer 字段（第 157 个） */
    public Integer field157;
    /** 普通可读写 Integer 字段（第 158 个） */
    public Integer field158;
    /** 普通可读写 Integer 字段（第 159 个） */
    public Integer field159;
    /** 普通可读写 Integer 字段（第 160 个） */
    public Integer field160;
    /** 普通可读写 Integer 字段（第 161 个） */
    public Integer field161;
    /** 普通可读写 Integer 字段（第 162 个） */
    public Integer field162;
    /** 普通可读写 Integer 字段（第 163 个） */
    public Integer field163;
    /** 普通可读写 Integer 字段（第 164 个） */
    public Integer field164;
    /** 普通可读写 Integer 字段（第 165 个） */
    public Integer field165;
    /** 普通可读写 Integer 字段（第 166 个） */
    public Integer field166;
    /** 普通可读写 Integer 字段（第 167 个） */
    public Integer field167;
    /** 普通可读写 Integer 字段（第 168 个） */
    public Integer field168;
    /** 普通可读写 Integer 字段（第 169 个） */
    public Integer field169;
    /** 普通可读写 Integer 字段（第 170 个） */
    public Integer field170;
    /** 普通可读写 Integer 字段（第 171 个） */
    public Integer field171;
    /** 普通可读写 Integer 字段（第 172 个） */
    public Integer field172;
    /** 普通可读写 Integer 字段（第 173 个） */
    public Integer field173;
    /** 普通可读写 Integer 字段（第 174 个） */
    public Integer field174;
    /** 普通可读写 Integer 字段（第 175 个） */
    public Integer field175;
    /** 普通可读写 Integer 字段（第 176 个） */
    public Integer field176;
    /** 普通可读写 Integer 字段（第 177 个） */
    public Integer field177;
    /** 普通可读写 Integer 字段（第 178 个） */
    public Integer field178;
    /** 普通可读写 Integer 字段（第 179 个） */
    public Integer field179;
    /** 普通可读写 Integer 字段（第 180 个） */
    public Integer field180;
    /** 普通可读写 Integer 字段（第 181 个） */
    public Integer field181;
    /** 普通可读写 Integer 字段（第 182 个） */
    public Integer field182;
    /** 普通可读写 Integer 字段（第 183 个） */
    public Integer field183;
    /** 普通可读写 Integer 字段（第 184 个） */
    public Integer field184;
    /** 普通可读写 Integer 字段（第 185 个） */
    public Integer field185;
    /** 普通可读写 Integer 字段（第 186 个） */
    public Integer field186;
    /** 普通可读写 Integer 字段（第 187 个） */
    public Integer field187;
    /** 普通可读写 Integer 字段（第 188 个） */
    public Integer field188;
    /** 普通可读写 Integer 字段（第 189 个） */
    public Integer field189;
    /** 普通可读写 Integer 字段（第 190 个） */
    public Integer field190;
    /** 普通可读写 Integer 字段（第 191 个） */
    public Integer field191;
    /** 普通可读写 Integer 字段（第 192 个） */
    public Integer field192;
    /** 普通可读写 Integer 字段（第 193 个） */
    public Integer field193;
    /** 普通可读写 Integer 字段（第 194 个） */
    public Integer field194;
    /** 普通可读写 Integer 字段（第 195 个） */
    public Integer field195;
    /** 普通可读写 Integer 字段（第 196 个） */
    public Integer field196;
    /** 普通可读写 Integer 字段（第 197 个） */
    public Integer field197;
    /** 普通可读写 Integer 字段（第 198 个） */
    public Integer field198;
    /** 普通可读写 Integer 字段（第 199 个） */
    public Integer field199;
    /** 普通可读写 Integer 字段（第 200 个） */
    public Integer field200;

    /** 普通可读写 Integer 字段（第 201 个） */
    public Integer field201;
    /** 普通可读写 Integer 字段（第 202 个） */
    public Integer field202;
    /** 普通可读写 Integer 字段（第 203 个） */
    public Integer field203;
    /** 普通可读写 Integer 字段（第 204 个） */
    public Integer field204;
    /** 普通可读写 Integer 字段（第 205 个） */
    public Integer field205;
    /** 普通可读写 Integer 字段（第 206 个） */
    public Integer field206;
    /** 普通可读写 Integer 字段（第 207 个） */
    public Integer field207;
    /** 普通可读写 Integer 字段（第 208 个） */
    public Integer field208;
    /** 普通可读写 Integer 字段（第 209 个） */
    public Integer field209;
    /** 普通可读写 Integer 字段（第 210 个） */
    public Integer field210;
    /** 普通可读写 Integer 字段（第 211 个） */
    public Integer field211;
    /** 普通可读写 Integer 字段（第 212 个） */
    public Integer field212;
    /** 普通可读写 Integer 字段（第 213 个） */
    public Integer field213;
    /** 普通可读写 Integer 字段（第 214 个） */
    public Integer field214;
    /** 普通可读写 Integer 字段（第 215 个） */
    public Integer field215;
    /** 普通可读写 Integer 字段（第 216 个） */
    public Integer field216;
    /** 普通可读写 Integer 字段（第 217 个） */
    public Integer field217;
    /** 普通可读写 Integer 字段（第 218 个） */
    public Integer field218;
    /** 普通可读写 Integer 字段（第 219 个） */
    public Integer field219;
    /** 普通可读写 Integer 字段（第 220 个） */
    public Integer field220;
    /** 普通可读写 Integer 字段（第 221 个） */
    public Integer field221;
    /** 普通可读写 Integer 字段（第 222 个） */
    public Integer field222;
    /** 普通可读写 Integer 字段（第 223 个） */
    public Integer field223;
    /** 普通可读写 Integer 字段（第 224 个） */
    public Integer field224;
    /** 普通可读写 Integer 字段（第 225 个） */
    public Integer field225;
    /** 普通可读写 Integer 字段（第 226 个） */
    public Integer field226;
    /** 普通可读写 Integer 字段（第 227 个） */
    public Integer field227;
    /** 普通可读写 Integer 字段（第 228 个） */
    public Integer field228;
    /** 普通可读写 Integer 字段（第 229 个） */
    public Integer field229;
    /** 普通可读写 Integer 字段（第 230 个） */
    public Integer field230;
    /** 普通可读写 Integer 字段（第 231 个） */
    public Integer field231;
    /** 普通可读写 Integer 字段（第 232 个） */
    public Integer field232;
    /** 普通可读写 Integer 字段（第 233 个） */
    public Integer field233;
    /** 普通可读写 Integer 字段（第 234 个） */
    public Integer field234;
    /** 普通可读写 Integer 字段（第 235 个） */
    public Integer field235;
    /** 普通可读写 Integer 字段（第 236 个） */
    public Integer field236;
    /** 普通可读写 Integer 字段（第 237 个） */
    public Integer field237;
    /** 普通可读写 Integer 字段（第 238 个） */
    public Integer field238;
    /** 普通可读写 Integer 字段（第 239 个） */
    public Integer field239;
    /** 普通可读写 Integer 字段（第 240 个） */
    public Integer field240;
    /** 普通可读写 Integer 字段（第 241 个） */
    public Integer field241;
    /** 普通可读写 Integer 字段（第 242 个） */
    public Integer field242;
    /** 普通可读写 Integer 字段（第 243 个） */
    public Integer field243;
    /** 普通可读写 Integer 字段（第 244 个） */
    public Integer field244;
    /** 普通可读写 Integer 字段（第 245 个） */
    public Integer field245;
    /** 普通可读写 Integer 字段（第 246 个） */
    public Integer field246;
    /** 普通可读写 Integer 字段（第 247 个） */
    public Integer field247;
    /** 普通可读写 Integer 字段（第 248 个） */
    public Integer field248;
    /** 普通可读写 Integer 字段（第 249 个） */
    public Integer field249;
    /** 普通可读写 Integer 字段（第 250 个） */
    public Integer field250;

    /** 普通可读写 Integer 字段（第 251 个） */
    public Integer field251;
    /** 普通可读写 Integer 字段（第 252 个） */
    public Integer field252;
    /** 普通可读写 Integer 字段（第 253 个） */
    public Integer field253;
    /** 普通可读写 Integer 字段（第 254 个） */
    public Integer field254;
    /** 普通可读写 Integer 字段（第 255 个） */
    public Integer field255;
    /** 普通可读写 Integer 字段（第 256 个） */
    public Integer field256;
    /** 普通可读写 Integer 字段（第 257 个） */
    public Integer field257;
    /** 普通可读写 Integer 字段（第 258 个） */
    public Integer field258;
    /** 普通可读写 Integer 字段（第 259 个） */
    public Integer field259;
    /** 普通可读写 Integer 字段（第 260 个） */
    public Integer field260;
    /** 普通可读写 Integer 字段（第 261 个） */
    public Integer field261;
    /** 普通可读写 Integer 字段（第 262 个） */
    public Integer field262;
    /** 普通可读写 Integer 字段（第 263 个） */
    public Integer field263;
    /** 普通可读写 Integer 字段（第 264 个） */
    public Integer field264;
    /** 普通可读写 Integer 字段（第 265 个） */
    public Integer field265;
    /** 普通可读写 Integer 字段（第 266 个） */
    public Integer field266;
    /** 普通可读写 Integer 字段（第 267 个） */
    public Integer field267;
    /** 普通可读写 Integer 字段（第 268 个） */
    public Integer field268;
    /** 普通可读写 Integer 字段（第 269 个） */
    public Integer field269;
    /** 普通可读写 Integer 字段（第 270 个） */
    public Integer field270;
    /** 普通可读写 Integer 字段（第 271 个） */
    public Integer field271;
    /** 普通可读写 Integer 字段（第 272 个） */
    public Integer field272;
    /** 普通可读写 Integer 字段（第 273 个） */
    public Integer field273;
    /** 普通可读写 Integer 字段（第 274 个） */
    public Integer field274;
    /** 普通可读写 Integer 字段（第 275 个） */
    public Integer field275;
    /** 普通可读写 Integer 字段（第 276 个） */
    public Integer field276;
    /** 普通可读写 Integer 字段（第 277 个） */
    public Integer field277;
    /** 普通可读写 Integer 字段（第 278 个） */
    public Integer field278;
    /** 普通可读写 Integer 字段（第 279 个） */
    public Integer field279;
    /** 普通可读写 Integer 字段（第 280 个） */
    public Integer field280;
    /** 普通可读写 Integer 字段（第 281 个） */
    public Integer field281;
    /** 普通可读写 Integer 字段（第 282 个） */
    public Integer field282;
    /** 普通可读写 Integer 字段（第 283 个） */
    public Integer field283;
    /** 普通可读写 Integer 字段（第 284 个） */
    public Integer field284;
    /** 普通可读写 Integer 字段（第 285 个） */
    public Integer field285;
    /** 普通可读写 Integer 字段（第 286 个） */
    public Integer field286;
    /** 普通可读写 Integer 字段（第 287 个） */
    public Integer field287;
    /** 普通可读写 Integer 字段（第 288 个） */
    public Integer field288;
    /** 普通可读写 Integer 字段（第 289 个） */
    public Integer field289;
    /** 普通可读写 Integer 字段（第 290 个） */
    public Integer field290;
    /** 普通可读写 Integer 字段（第 291 个） */
    public Integer field291;
    /** 普通可读写 Integer 字段（第 292 个） */
    public Integer field292;
    /** 普通可读写 Integer 字段（第 293 个） */
    public Integer field293;
    /** 普通可读写 Integer 字段（第 294 个） */
    public Integer field294;
    /** 普通可读写 Integer 字段（第 295 个） */
    public Integer field295;
    /** 普通可读写 Integer 字段（第 296 个） */
    public Integer field296;
    /** 普通可读写 Integer 字段（第 297 个） */
    public Integer field297;
    /** 普通可读写 Integer 字段（第 298 个） */
    public Integer field298;
    /** 普通可读写 Integer 字段（第 299 个） */
    public Integer field299;
    /** 普通可读写 Integer 字段（第 300 个） */
    public Integer field300;

    /** 普通可读写 Integer 字段（第 301 个） */
    public Integer field301;
    /** 普通可读写 Integer 字段（第 302 个） */
    public Integer field302;
    /** 普通可读写 Integer 字段（第 303 个） */
    public Integer field303;
    /** 普通可读写 Integer 字段（第 304 个） */
    public Integer field304;
    /** 普通可读写 Integer 字段（第 305 个） */
    public Integer field305;
    /** 普通可读写 Integer 字段（第 306 个） */
    public Integer field306;
    /** 普通可读写 Integer 字段（第 307 个） */
    public Integer field307;
    /** 普通可读写 Integer 字段（第 308 个） */
    public Integer field308;
    /** 普通可读写 Integer 字段（第 309 个） */
    public Integer field309;
    /** 普通可读写 Integer 字段（第 310 个） */
    public Integer field310;
    /** 普通可读写 Integer 字段（第 311 个） */
    public Integer field311;
    /** 普通可读写 Integer 字段（第 312 个） */
    public Integer field312;
    /** 普通可读写 Integer 字段（第 313 个） */
    public Integer field313;
    /** 普通可读写 Integer 字段（第 314 个） */
    public Integer field314;
    /** 普通可读写 Integer 字段（第 315 个） */
    public Integer field315;
    /** 普通可读写 Integer 字段（第 316 个） */
    public Integer field316;
    /** 普通可读写 Integer 字段（第 317 个） */
    public Integer field317;
    /** 普通可读写 Integer 字段（第 318 个） */
    public Integer field318;
    /** 普通可读写 Integer 字段（第 319 个） */
    public Integer field319;
    /** 普通可读写 Integer 字段（第 320 个） */
    public Integer field320;
    /** 普通可读写 Integer 字段（第 321 个） */
    public Integer field321;
    /** 普通可读写 Integer 字段（第 322 个） */
    public Integer field322;
    /** 普通可读写 Integer 字段（第 323 个） */
    public Integer field323;
    /** 普通可读写 Integer 字段（第 324 个） */
    public Integer field324;
    /** 普通可读写 Integer 字段（第 325 个） */
    public Integer field325;
    /** 普通可读写 Integer 字段（第 326 个） */
    public Integer field326;
    /** 普通可读写 Integer 字段（第 327 个） */
    public Integer field327;
    /** 普通可读写 Integer 字段（第 328 个） */
    public Integer field328;
    /** 普通可读写 Integer 字段（第 329 个） */
    public Integer field329;
    /** 普通可读写 Integer 字段（第 330 个） */
    public Integer field330;
    /** 普通可读写 Integer 字段（第 331 个） */
    public Integer field331;
    /** 普通可读写 Integer 字段（第 332 个） */
    public Integer field332;
    /** 普通可读写 Integer 字段（第 333 个） */
    public Integer field333;
    /** 普通可读写 Integer 字段（第 334 个） */
    public Integer field334;
    /** 普通可读写 Integer 字段（第 335 个） */
    public Integer field335;
    /** 普通可读写 Integer 字段（第 336 个） */
    public Integer field336;
    /** 普通可读写 Integer 字段（第 337 个） */
    public Integer field337;
    /** 普通可读写 Integer 字段（第 338 个） */
    public Integer field338;
    /** 普通可读写 Integer 字段（第 339 个） */
    public Integer field339;
    /** 普通可读写 Integer 字段（第 340 个） */
    public Integer field340;
    /** 普通可读写 Integer 字段（第 341 个） */
    public Integer field341;
    /** 普通可读写 Integer 字段（第 342 个） */
    public Integer field342;
    /** 普通可读写 Integer 字段（第 343 个） */
    public Integer field343;
    /** 普通可读写 Integer 字段（第 344 个） */
    public Integer field344;
    /** 普通可读写 Integer 字段（第 345 个） */
    public Integer field345;
    /** 普通可读写 Integer 字段（第 346 个） */
    public Integer field346;
    /** 普通可读写 Integer 字段（第 347 个） */
    public Integer field347;
    /** 普通可读写 Integer 字段（第 348 个） */
    public Integer field348;
    /** 普通可读写 Integer 字段（第 349 个） */
    public Integer field349;
    /** 普通可读写 Integer 字段（第 350 个） */
    public Integer field350;

    /** 普通可读写 Integer 字段（第 351 个） */
    public Integer field351;
    /** 普通可读写 Integer 字段（第 352 个） */
    public Integer field352;
    /** 普通可读写 Integer 字段（第 353 个） */
    public Integer field353;
    /** 普通可读写 Integer 字段（第 354 个） */
    public Integer field354;
    /** 普通可读写 Integer 字段（第 355 个） */
    public Integer field355;
    /** 普通可读写 Integer 字段（第 356 个） */
    public Integer field356;
    /** 普通可读写 Integer 字段（第 357 个） */
    public Integer field357;
    /** 普通可读写 Integer 字段（第 358 个） */
    public Integer field358;
    /** 普通可读写 Integer 字段（第 359 个） */
    public Integer field359;
    /** 普通可读写 Integer 字段（第 360 个） */
    public Integer field360;
    /** 普通可读写 Integer 字段（第 361 个） */
    public Integer field361;
    /** 普通可读写 Integer 字段（第 362 个） */
    public Integer field362;
    /** 普通可读写 Integer 字段（第 363 个） */
    public Integer field363;
    /** 普通可读写 Integer 字段（第 364 个） */
    public Integer field364;
    /** 普通可读写 Integer 字段（第 365 个） */
    public Integer field365;
    /** 普通可读写 Integer 字段（第 366 个） */
    public Integer field366;
    /** 普通可读写 Integer 字段（第 367 个） */
    public Integer field367;
    /** 普通可读写 Integer 字段（第 368 个） */
    public Integer field368;
    /** 普通可读写 Integer 字段（第 369 个） */
    public Integer field369;
    /** 普通可读写 Integer 字段（第 370 个） */
    public Integer field370;
    /** 普通可读写 Integer 字段（第 371 个） */
    public Integer field371;
    /** 普通可读写 Integer 字段（第 372 个） */
    public Integer field372;
    /** 普通可读写 Integer 字段（第 373 个） */
    public Integer field373;
    /** 普通可读写 Integer 字段（第 374 个） */
    public Integer field374;
    /** 普通可读写 Integer 字段（第 375 个） */
    public Integer field375;
    /** 普通可读写 Integer 字段（第 376 个） */
    public Integer field376;
    /** 普通可读写 Integer 字段（第 377 个） */
    public Integer field377;
    /** 普通可读写 Integer 字段（第 378 个） */
    public Integer field378;
    /** 普通可读写 Integer 字段（第 379 个） */
    public Integer field379;
    /** 普通可读写 Integer 字段（第 380 个） */
    public Integer field380;
    /** 普通可读写 Integer 字段（第 381 个） */
    public Integer field381;
    /** 普通可读写 Integer 字段（第 382 个） */
    public Integer field382;
    /** 普通可读写 Integer 字段（第 383 个） */
    public Integer field383;
    /** 普通可读写 Integer 字段（第 384 个） */
    public Integer field384;
    /** 普通可读写 Integer 字段（第 385 个） */
    public Integer field385;
    /** 普通可读写 Integer 字段（第 386 个） */
    public Integer field386;
    /** 普通可读写 Integer 字段（第 387 个） */
    public Integer field387;
    /** 普通可读写 Integer 字段（第 388 个） */
    public Integer field388;
    /** 普通可读写 Integer 字段（第 389 个） */
    public Integer field389;
    /** 普通可读写 Integer 字段（第 390 个） */
    public Integer field390;
    /** 普通可读写 Integer 字段（第 391 个） */
    public Integer field391;
    /** 普通可读写 Integer 字段（第 392 个） */
    public Integer field392;
    /** 普通可读写 Integer 字段（第 393 个） */
    public Integer field393;
    /** 普通可读写 Integer 字段（第 394 个） */
    public Integer field394;
    /** 普通可读写 Integer 字段（第 395 个） */
    public Integer field395;
    /** 普通可读写 Integer 字段（第 396 个） */
    public Integer field396;
    /** 普通可读写 Integer 字段（第 397 个） */
    public Integer field397;
    /** 普通可读写 Integer 字段（第 398 个） */
    public Integer field398;
    /** 普通可读写 Integer 字段（第 399 个） */
    public Integer field399;
    /** 普通可读写 Integer 字段（第 400 个） */
    public Integer field400;

    /** 普通可读写 Integer 字段（第 401 个） */
    public Integer field401;
    /** 普通可读写 Integer 字段（第 402 个） */
    public Integer field402;
    /** 普通可读写 Integer 字段（第 403 个） */
    public Integer field403;
    /** 普通可读写 Integer 字段（第 404 个） */
    public Integer field404;
    /** 普通可读写 Integer 字段（第 405 个） */
    public Integer field405;
    /** 普通可读写 Integer 字段（第 406 个） */
    public Integer field406;
    /** 普通可读写 Integer 字段（第 407 个） */
    public Integer field407;
    /** 普通可读写 Integer 字段（第 408 个） */
    public Integer field408;
    /** 普通可读写 Integer 字段（第 409 个） */
    public Integer field409;
    /** 普通可读写 Integer 字段（第 410 个） */
    public Integer field410;
    /** 普通可读写 Integer 字段（第 411 个） */
    public Integer field411;
    /** 普通可读写 Integer 字段（第 412 个） */
    public Integer field412;
    /** 普通可读写 Integer 字段（第 413 个） */
    public Integer field413;
    /** 普通可读写 Integer 字段（第 414 个） */
    public Integer field414;
    /** 普通可读写 Integer 字段（第 415 个） */
    public Integer field415;
    /** 普通可读写 Integer 字段（第 416 个） */
    public Integer field416;
    /** 普通可读写 Integer 字段（第 417 个） */
    public Integer field417;
    /** 普通可读写 Integer 字段（第 418 个） */
    public Integer field418;
    /** 普通可读写 Integer 字段（第 419 个） */
    public Integer field419;
    /** 普通可读写 Integer 字段（第 420 个） */
    public Integer field420;
    /** 普通可读写 Integer 字段（第 421 个） */
    public Integer field421;
    /** 普通可读写 Integer 字段（第 422 个） */
    public Integer field422;
    /** 普通可读写 Integer 字段（第 423 个） */
    public Integer field423;
    /** 普通可读写 Integer 字段（第 424 个） */
    public Integer field424;
    /** 普通可读写 Integer 字段（第 425 个） */
    public Integer field425;
    /** 普通可读写 Integer 字段（第 426 个） */
    public Integer field426;
    /** 普通可读写 Integer 字段（第 427 个） */
    public Integer field427;
    /** 普通可读写 Integer 字段（第 428 个） */
    public Integer field428;
    /** 普通可读写 Integer 字段（第 429 个） */
    public Integer field429;
    /** 普通可读写 Integer 字段（第 430 个） */
    public Integer field430;
    /** 普通可读写 Integer 字段（第 431 个） */
    public Integer field431;
    /** 普通可读写 Integer 字段（第 432 个） */
    public Integer field432;
    /** 普通可读写 Integer 字段（第 433 个） */
    public Integer field433;
    /** 普通可读写 Integer 字段（第 434 个） */
    public Integer field434;
    /** 普通可读写 Integer 字段（第 435 个） */
    public Integer field435;
    /** 普通可读写 Integer 字段（第 436 个） */
    public Integer field436;
    /** 普通可读写 Integer 字段（第 437 个） */
    public Integer field437;
    /** 普通可读写 Integer 字段（第 438 个） */
    public Integer field438;
    /** 普通可读写 Integer 字段（第 439 个） */
    public Integer field439;
    /** 普通可读写 Integer 字段（第 440 个） */
    public Integer field440;
    /** 普通可读写 Integer 字段（第 441 个） */
    public Integer field441;
    /** 普通可读写 Integer 字段（第 442 个） */
    public Integer field442;
    /** 普通可读写 Integer 字段（第 443 个） */
    public Integer field443;
    /** 普通可读写 Integer 字段（第 444 个） */
    public Integer field444;
    /** 普通可读写 Integer 字段（第 445 个） */
    public Integer field445;
    /** 普通可读写 Integer 字段（第 446 个） */
    public Integer field446;
    /** 普通可读写 Integer 字段（第 447 个） */
    public Integer field447;
    /** 普通可读写 Integer 字段（第 448 个） */
    public Integer field448;
    /** 普通可读写 Integer 字段（第 449 个） */
    public Integer field449;
    /** 普通可读写 Integer 字段（第 450 个） */
    public Integer field450;

    /** 普通可读写 Integer 字段（第 451 个） */
    public Integer field451;
    /** 普通可读写 Integer 字段（第 452 个） */
    public Integer field452;
    /** 普通可读写 Integer 字段（第 453 个） */
    public Integer field453;
    /** 普通可读写 Integer 字段（第 454 个） */
    public Integer field454;
    /** 普通可读写 Integer 字段（第 455 个） */
    public Integer field455;
    /** 普通可读写 Integer 字段（第 456 个） */
    public Integer field456;
    /** 普通可读写 Integer 字段（第 457 个） */
    public Integer field457;
    /** 普通可读写 Integer 字段（第 458 个） */
    public Integer field458;
    /** 普通可读写 Integer 字段（第 459 个） */
    public Integer field459;
    /** 普通可读写 Integer 字段（第 460 个） */
    public Integer field460;
    /** 普通可读写 Integer 字段（第 461 个） */
    public Integer field461;
    /** 普通可读写 Integer 字段（第 462 个） */
    public Integer field462;
    /** 普通可读写 Integer 字段（第 463 个） */
    public Integer field463;
    /** 普通可读写 Integer 字段（第 464 个） */
    public Integer field464;
    /** 普通可读写 Integer 字段（第 465 个） */
    public Integer field465;
    /** 普通可读写 Integer 字段（第 466 个） */
    public Integer field466;
    /** 普通可读写 Integer 字段（第 467 个） */
    public Integer field467;
    /** 普通可读写 Integer 字段（第 468 个） */
    public Integer field468;
    /** 普通可读写 Integer 字段（第 469 个） */
    public Integer field469;
    /** 普通可读写 Integer 字段（第 470 个） */
    public Integer field470;
    /** 普通可读写 Integer 字段（第 471 个） */
    public Integer field471;
    /** 普通可读写 Integer 字段（第 472 个） */
    public Integer field472;
    /** 普通可读写 Integer 字段（第 473 个） */
    public Integer field473;
    /** 普通可读写 Integer 字段（第 474 个） */
    public Integer field474;
    /** 普通可读写 Integer 字段（第 475 个） */
    public Integer field475;
    /** 普通可读写 Integer 字段（第 476 个） */
    public Integer field476;
    /** 普通可读写 Integer 字段（第 477 个） */
    public Integer field477;
    /** 普通可读写 Integer 字段（第 478 个） */
    public Integer field478;
    /** 普通可读写 Integer 字段（第 479 个） */
    public Integer field479;
    /** 普通可读写 Integer 字段（第 480 个） */
    public Integer field480;
    /** 普通可读写 Integer 字段（第 481 个） */
    public Integer field481;
    /** 普通可读写 Integer 字段（第 482 个） */
    public Integer field482;
    /** 普通可读写 Integer 字段（第 483 个） */
    public Integer field483;
    /** 普通可读写 Integer 字段（第 484 个） */
    public Integer field484;
    /** 普通可读写 Integer 字段（第 485 个） */
    public Integer field485;
    /** 普通可读写 Integer 字段（第 486 个） */
    public Integer field486;
    /** 普通可读写 Integer 字段（第 487 个） */
    public Integer field487;
    /** 普通可读写 Integer 字段（第 488 个） */
    public Integer field488;
    /** 普通可读写 Integer 字段（第 489 个） */
    public Integer field489;
    /** 普通可读写 Integer 字段（第 490 个） */
    public Integer field490;
    /** 普通可读写 Integer 字段（第 491 个） */
    public Integer field491;
    /** 普通可读写 Integer 字段（第 492 个） */
    public Integer field492;
    /** 普通可读写 Integer 字段（第 493 个） */
    public Integer field493;
    /** 普通可读写 Integer 字段（第 494 个） */
    public Integer field494;
    /** 普通可读写 Integer 字段（第 495 个） */
    public Integer field495;
    /** 普通可读写 Integer 字段（第 496 个） */
    public Integer field496;
    /** 普通可读写 Integer 字段（第 497 个） */
    public Integer field497;
    /** 普通可读写 Integer 字段（第 498 个） */
    public Integer field498;
    /** 普通可读写 Integer 字段（第 499 个） */
    public Integer field499;
    /** 普通可读写 Integer 字段（第 500 个） */
    public Integer field500;

    /** 普通可读写 Integer 字段（第 501 个） */
    public Integer field501;
    /** 普通可读写 Integer 字段（第 502 个） */
    public Integer field502;
    /** 普通可读写 Integer 字段（第 503 个） */
    public Integer field503;
    /** 普通可读写 Integer 字段（第 504 个） */
    public Integer field504;
    /** 普通可读写 Integer 字段（第 505 个） */
    public Integer field505;
    /** 普通可读写 Integer 字段（第 506 个） */
    public Integer field506;
    /** 普通可读写 Integer 字段（第 507 个） */
    public Integer field507;
    /** 普通可读写 Integer 字段（第 508 个） */
    public Integer field508;
    /** 普通可读写 Integer 字段（第 509 个） */
    public Integer field509;
    /** 普通可读写 Integer 字段（第 510 个） */
    public Integer field510;
    /** 普通可读写 Integer 字段（第 511 个） */
    public Integer field511;
    /** 普通可读写 Integer 字段（第 512 个） */
    public Integer field512;
    /** 普通可读写 Integer 字段（第 513 个） */
    public Integer field513;
    /** 普通可读写 Integer 字段（第 514 个） */
    public Integer field514;
    /** 普通可读写 Integer 字段（第 515 个） */
    public Integer field515;
    /** 普通可读写 Integer 字段（第 516 个） */
    public Integer field516;
    /** 普通可读写 Integer 字段（第 517 个） */
    public Integer field517;
    /** 普通可读写 Integer 字段（第 518 个） */
    public Integer field518;
    /** 普通可读写 Integer 字段（第 519 个） */
    public Integer field519;
    /** 普通可读写 Integer 字段（第 520 个） */
    public Integer field520;
    /** 普通可读写 Integer 字段（第 521 个） */
    public Integer field521;
    /** 普通可读写 Integer 字段（第 522 个） */
    public Integer field522;
    /** 普通可读写 Integer 字段（第 523 个） */
    public Integer field523;
    /** 普通可读写 Integer 字段（第 524 个） */
    public Integer field524;
    /** 普通可读写 Integer 字段（第 525 个） */
    public Integer field525;
    /** 普通可读写 Integer 字段（第 526 个） */
    public Integer field526;
    /** 普通可读写 Integer 字段（第 527 个） */
    public Integer field527;
    /** 普通可读写 Integer 字段（第 528 个） */
    public Integer field528;
    /** 普通可读写 Integer 字段（第 529 个） */
    public Integer field529;
    /** 普通可读写 Integer 字段（第 530 个） */
    public Integer field530;
    /** 普通可读写 Integer 字段（第 531 个） */
    public Integer field531;
    /** 普通可读写 Integer 字段（第 532 个） */
    public Integer field532;
    /** 普通可读写 Integer 字段（第 533 个） */
    public Integer field533;
    /** 普通可读写 Integer 字段（第 534 个） */
    public Integer field534;
    /** 普通可读写 Integer 字段（第 535 个） */
    public Integer field535;
    /** 普通可读写 Integer 字段（第 536 个） */
    public Integer field536;
    /** 普通可读写 Integer 字段（第 537 个） */
    public Integer field537;
    /** 普通可读写 Integer 字段（第 538 个） */
    public Integer field538;
    /** 普通可读写 Integer 字段（第 539 个） */
    public Integer field539;
    /** 普通可读写 Integer 字段（第 540 个） */
    public Integer field540;
    /** 普通可读写 Integer 字段（第 541 个） */
    public Integer field541;
    /** 普通可读写 Integer 字段（第 542 个） */
    public Integer field542;
    /** 普通可读写 Integer 字段（第 543 个） */
    public Integer field543;
    /** 普通可读写 Integer 字段（第 544 个） */
    public Integer field544;
    /** 普通可读写 Integer 字段（第 545 个） */
    public Integer field545;
    /** 普通可读写 Integer 字段（第 546 个） */
    public Integer field546;
    /** 普通可读写 Integer 字段（第 547 个） */
    public Integer field547;
    /** 普通可读写 Integer 字段（第 548 个） */
    public Integer field548;
    /** 普通可读写 Integer 字段（第 549 个） */
    public Integer field549;
    /** 普通可读写 Integer 字段（第 550 个） */
    public Integer field550;

    /** 普通可读写 Integer 字段（第 551 个） */
    public Integer field551;
    /** 普通可读写 Integer 字段（第 552 个） */
    public Integer field552;
    /** 普通可读写 Integer 字段（第 553 个） */
    public Integer field553;
    /** 普通可读写 Integer 字段（第 554 个） */
    public Integer field554;
    /** 普通可读写 Integer 字段（第 555 个） */
    public Integer field555;
    /** 普通可读写 Integer 字段（第 556 个） */
    public Integer field556;
    /** 普通可读写 Integer 字段（第 557 个） */
    public Integer field557;
    /** 普通可读写 Integer 字段（第 558 个） */
    public Integer field558;
    /** 普通可读写 Integer 字段（第 559 个） */
    public Integer field559;
    /** 普通可读写 Integer 字段（第 560 个） */
    public Integer field560;
    /** 普通可读写 Integer 字段（第 561 个） */
    public Integer field561;
    /** 普通可读写 Integer 字段（第 562 个） */
    public Integer field562;
    /** 普通可读写 Integer 字段（第 563 个） */
    public Integer field563;
    /** 普通可读写 Integer 字段（第 564 个） */
    public Integer field564;
    /** 普通可读写 Integer 字段（第 565 个） */
    public Integer field565;
    /** 普通可读写 Integer 字段（第 566 个） */
    public Integer field566;
    /** 普通可读写 Integer 字段（第 567 个） */
    public Integer field567;
    /** 普通可读写 Integer 字段（第 568 个） */
    public Integer field568;
    /** 普通可读写 Integer 字段（第 569 个） */
    public Integer field569;
    /** 普通可读写 Integer 字段（第 570 个） */
    public Integer field570;
    /** 普通可读写 Integer 字段（第 571 个） */
    public Integer field571;
    /** 普通可读写 Integer 字段（第 572 个） */
    public Integer field572;
    /** 普通可读写 Integer 字段（第 573 个） */
    public Integer field573;
    /** 普通可读写 Integer 字段（第 574 个） */
    public Integer field574;
    /** 普通可读写 Integer 字段（第 575 个） */
    public Integer field575;
    /** 普通可读写 Integer 字段（第 576 个） */
    public Integer field576;
    /** 普通可读写 Integer 字段（第 577 个） */
    public Integer field577;
    /** 普通可读写 Integer 字段（第 578 个） */
    public Integer field578;
    /** 普通可读写 Integer 字段（第 579 个） */
    public Integer field579;
    /** 普通可读写 Integer 字段（第 580 个） */
    public Integer field580;
    /** 普通可读写 Integer 字段（第 581 个） */
    public Integer field581;
    /** 普通可读写 Integer 字段（第 582 个） */
    public Integer field582;
    /** 普通可读写 Integer 字段（第 583 个） */
    public Integer field583;
    /** 普通可读写 Integer 字段（第 584 个） */
    public Integer field584;
    /** 普通可读写 Integer 字段（第 585 个） */
    public Integer field585;
    /** 普通可读写 Integer 字段（第 586 个） */
    public Integer field586;
    /** 普通可读写 Integer 字段（第 587 个） */
    public Integer field587;
    /** 普通可读写 Integer 字段（第 588 个） */
    public Integer field588;
    /** 普通可读写 Integer 字段（第 589 个） */
    public Integer field589;
    /** 普通可读写 Integer 字段（第 590 个） */
    public Integer field590;
    /** 普通可读写 Integer 字段（第 591 个） */
    public Integer field591;
    /** 普通可读写 Integer 字段（第 592 个） */
    public Integer field592;
    /** 普通可读写 Integer 字段（第 593 个） */
    public Integer field593;
    /** 普通可读写 Integer 字段（第 594 个） */
    public Integer field594;
    /** 普通可读写 Integer 字段（第 595 个） */
    public Integer field595;
    /** 普通可读写 Integer 字段（第 596 个） */
    public Integer field596;
    /** 普通可读写 Integer 字段（第 597 个） */
    public Integer field597;
    /** 普通可读写 Integer 字段（第 598 个） */
    public Integer field598;
    /** 普通可读写 Integer 字段（第 599 个） */
    public Integer field599;
    /** 普通可读写 Integer 字段（第 600 个） */
    public Integer field600;

    /** 普通可读写 Integer 字段（第 601 个） */
    public Integer field601;
    /** 普通可读写 Integer 字段（第 602 个） */
    public Integer field602;
    /** 普通可读写 Integer 字段（第 603 个） */
    public Integer field603;
    /** 普通可读写 Integer 字段（第 604 个） */
    public Integer field604;
    /** 普通可读写 Integer 字段（第 605 个） */
    public Integer field605;
    /** 普通可读写 Integer 字段（第 606 个） */
    public Integer field606;
    /** 普通可读写 Integer 字段（第 607 个） */
    public Integer field607;
    /** 普通可读写 Integer 字段（第 608 个） */
    public Integer field608;
    /** 普通可读写 Integer 字段（第 609 个） */
    public Integer field609;
    /** 普通可读写 Integer 字段（第 610 个） */
    public Integer field610;
    /** 普通可读写 Integer 字段（第 611 个） */
    public Integer field611;
    /** 普通可读写 Integer 字段（第 612 个） */
    public Integer field612;
    /** 普通可读写 Integer 字段（第 613 个） */
    public Integer field613;
    /** 普通可读写 Integer 字段（第 614 个） */
    public Integer field614;
    /** 普通可读写 Integer 字段（第 615 个） */
    public Integer field615;
    /** 普通可读写 Integer 字段（第 616 个） */
    public Integer field616;
    /** 普通可读写 Integer 字段（第 617 个） */
    public Integer field617;
    /** 普通可读写 Integer 字段（第 618 个） */
    public Integer field618;
    /** 普通可读写 Integer 字段（第 619 个） */
    public Integer field619;
    /** 普通可读写 Integer 字段（第 620 个） */
    public Integer field620;
    /** 普通可读写 Integer 字段（第 621 个） */
    public Integer field621;
    /** 普通可读写 Integer 字段（第 622 个） */
    public Integer field622;
    /** 普通可读写 Integer 字段（第 623 个） */
    public Integer field623;
    /** 普通可读写 Integer 字段（第 624 个） */
    public Integer field624;
    /** 普通可读写 Integer 字段（第 625 个） */
    public Integer field625;
    /** 普通可读写 Integer 字段（第 626 个） */
    public Integer field626;
    /** 普通可读写 Integer 字段（第 627 个） */
    public Integer field627;
    /** 普通可读写 Integer 字段（第 628 个） */
    public Integer field628;
    /** 普通可读写 Integer 字段（第 629 个） */
    public Integer field629;
    /** 普通可读写 Integer 字段（第 630 个） */
    public Integer field630;
    /** 普通可读写 Integer 字段（第 631 个） */
    public Integer field631;
    /** 普通可读写 Integer 字段（第 632 个） */
    public Integer field632;
    /** 普通可读写 Integer 字段（第 633 个） */
    public Integer field633;
    /** 普通可读写 Integer 字段（第 634 个） */
    public Integer field634;
    /** 普通可读写 Integer 字段（第 635 个） */
    public Integer field635;
    /** 普通可读写 Integer 字段（第 636 个） */
    public Integer field636;
    /** 普通可读写 Integer 字段（第 637 个） */
    public Integer field637;
    /** 普通可读写 Integer 字段（第 638 个） */
    public Integer field638;
    /** 普通可读写 Integer 字段（第 639 个） */
    public Integer field639;
    /** 普通可读写 Integer 字段（第 640 个） */
    public Integer field640;
    /** 普通可读写 Integer 字段（第 641 个） */
    public Integer field641;
    /** 普通可读写 Integer 字段（第 642 个） */
    public Integer field642;
    /** 普通可读写 Integer 字段（第 643 个） */
    public Integer field643;
    /** 普通可读写 Integer 字段（第 644 个） */
    public Integer field644;
    /** 普通可读写 Integer 字段（第 645 个） */
    public Integer field645;
    /** 普通可读写 Integer 字段（第 646 个） */
    public Integer field646;
    /** 普通可读写 Integer 字段（第 647 个） */
    public Integer field647;
    /** 普通可读写 Integer 字段（第 648 个） */
    public Integer field648;
    /** 普通可读写 Integer 字段（第 649 个） */
    public Integer field649;
    /** 普通可读写 Integer 字段（第 650 个） */
    public Integer field650;

    /** 普通可读写 Integer 字段（第 651 个） */
    public Integer field651;
    /** 普通可读写 Integer 字段（第 652 个） */
    public Integer field652;
    /** 普通可读写 Integer 字段（第 653 个） */
    public Integer field653;
    /** 普通可读写 Integer 字段（第 654 个） */
    public Integer field654;
    /** 普通可读写 Integer 字段（第 655 个） */
    public Integer field655;
    /** 普通可读写 Integer 字段（第 656 个） */
    public Integer field656;
    /** 普通可读写 Integer 字段（第 657 个） */
    public Integer field657;
    /** 普通可读写 Integer 字段（第 658 个） */
    public Integer field658;
    /** 普通可读写 Integer 字段（第 659 个） */
    public Integer field659;
    /** 普通可读写 Integer 字段（第 660 个） */
    public Integer field660;
    /** 普通可读写 Integer 字段（第 661 个） */
    public Integer field661;
    /** 普通可读写 Integer 字段（第 662 个） */
    public Integer field662;
    /** 普通可读写 Integer 字段（第 663 个） */
    public Integer field663;
    /** 普通可读写 Integer 字段（第 664 个） */
    public Integer field664;
    /** 普通可读写 Integer 字段（第 665 个） */
    public Integer field665;
    /** 普通可读写 Integer 字段（第 666 个） */
    public Integer field666;
    /** 普通可读写 Integer 字段（第 667 个） */
    public Integer field667;
    /** 普通可读写 Integer 字段（第 668 个） */
    public Integer field668;
    /** 普通可读写 Integer 字段（第 669 个） */
    public Integer field669;
    /** 普通可读写 Integer 字段（第 670 个） */
    public Integer field670;
    /** 普通可读写 Integer 字段（第 671 个） */
    public Integer field671;
    /** 普通可读写 Integer 字段（第 672 个） */
    public Integer field672;
    /** 普通可读写 Integer 字段（第 673 个） */
    public Integer field673;
    /** 普通可读写 Integer 字段（第 674 个） */
    public Integer field674;
    /** 普通可读写 Integer 字段（第 675 个） */
    public Integer field675;
    /** 普通可读写 Integer 字段（第 676 个） */
    public Integer field676;
    /** 普通可读写 Integer 字段（第 677 个） */
    public Integer field677;
    /** 普通可读写 Integer 字段（第 678 个） */
    public Integer field678;
    /** 普通可读写 Integer 字段（第 679 个） */
    public Integer field679;
    /** 普通可读写 Integer 字段（第 680 个） */
    public Integer field680;
    /** 普通可读写 Integer 字段（第 681 个） */
    public Integer field681;
    /** 普通可读写 Integer 字段（第 682 个） */
    public Integer field682;
    /** 普通可读写 Integer 字段（第 683 个） */
    public Integer field683;
    /** 普通可读写 Integer 字段（第 684 个） */
    public Integer field684;
    /** 普通可读写 Integer 字段（第 685 个） */
    public Integer field685;
    /** 普通可读写 Integer 字段（第 686 个） */
    public Integer field686;
    /** 普通可读写 Integer 字段（第 687 个） */
    public Integer field687;
    /** 普通可读写 Integer 字段（第 688 个） */
    public Integer field688;
    /** 普通可读写 Integer 字段（第 689 个） */
    public Integer field689;
    /** 普通可读写 Integer 字段（第 690 个） */
    public Integer field690;
    /** 普通可读写 Integer 字段（第 691 个） */
    public Integer field691;
    /** 普通可读写 Integer 字段（第 692 个） */
    public Integer field692;
    /** 普通可读写 Integer 字段（第 693 个） */
    public Integer field693;
    /** 普通可读写 Integer 字段（第 694 个） */
    public Integer field694;
    /** 普通可读写 Integer 字段（第 695 个） */
    public Integer field695;
    /** 普通可读写 Integer 字段（第 696 个） */
    public Integer field696;
    /** 普通可读写 Integer 字段（第 697 个） */
    public Integer field697;
    /** 普通可读写 Integer 字段（第 698 个） */
    public Integer field698;
    /** 普通可读写 Integer 字段（第 699 个） */
    public Integer field699;
    /** 普通可读写 Integer 字段（第 700 个） */
    public Integer field700;

    /** 普通可读写 Integer 字段（第 701 个） */
    public Integer field701;
    /** 普通可读写 Integer 字段（第 702 个） */
    public Integer field702;
    /** 普通可读写 Integer 字段（第 703 个） */
    public Integer field703;
    /** 普通可读写 Integer 字段（第 704 个） */
    public Integer field704;
    /** 普通可读写 Integer 字段（第 705 个） */
    public Integer field705;
    /** 普通可读写 Integer 字段（第 706 个） */
    public Integer field706;
    /** 普通可读写 Integer 字段（第 707 个） */
    public Integer field707;
    /** 普通可读写 Integer 字段（第 708 个） */
    public Integer field708;
    /** 普通可读写 Integer 字段（第 709 个） */
    public Integer field709;
    /** 普通可读写 Integer 字段（第 710 个） */
    public Integer field710;
    /** 普通可读写 Integer 字段（第 711 个） */
    public Integer field711;
    /** 普通可读写 Integer 字段（第 712 个） */
    public Integer field712;
    /** 普通可读写 Integer 字段（第 713 个） */
    public Integer field713;
    /** 普通可读写 Integer 字段（第 714 个） */
    public Integer field714;
    /** 普通可读写 Integer 字段（第 715 个） */
    public Integer field715;
    /** 普通可读写 Integer 字段（第 716 个） */
    public Integer field716;
    /** 普通可读写 Integer 字段（第 717 个） */
    public Integer field717;
    /** 普通可读写 Integer 字段（第 718 个） */
    public Integer field718;
    /** 普通可读写 Integer 字段（第 719 个） */
    public Integer field719;
    /** 普通可读写 Integer 字段（第 720 个） */
    public Integer field720;
    /** 普通可读写 Integer 字段（第 721 个） */
    public Integer field721;
    /** 普通可读写 Integer 字段（第 722 个） */
    public Integer field722;
    /** 普通可读写 Integer 字段（第 723 个） */
    public Integer field723;
    /** 普通可读写 Integer 字段（第 724 个） */
    public Integer field724;
    /** 普通可读写 Integer 字段（第 725 个） */
    public Integer field725;
    /** 普通可读写 Integer 字段（第 726 个） */
    public Integer field726;
    /** 普通可读写 Integer 字段（第 727 个） */
    public Integer field727;
    /** 普通可读写 Integer 字段（第 728 个） */
    public Integer field728;
    /** 普通可读写 Integer 字段（第 729 个） */
    public Integer field729;
    /** 普通可读写 Integer 字段（第 730 个） */
    public Integer field730;
    /** 普通可读写 Integer 字段（第 731 个） */
    public Integer field731;
    /** 普通可读写 Integer 字段（第 732 个） */
    public Integer field732;
    /** 普通可读写 Integer 字段（第 733 个） */
    public Integer field733;
    /** 普通可读写 Integer 字段（第 734 个） */
    public Integer field734;
    /** 普通可读写 Integer 字段（第 735 个） */
    public Integer field735;
    /** 普通可读写 Integer 字段（第 736 个） */
    public Integer field736;
    /** 普通可读写 Integer 字段（第 737 个） */
    public Integer field737;
    /** 普通可读写 Integer 字段（第 738 个） */
    public Integer field738;
    /** 普通可读写 Integer 字段（第 739 个） */
    public Integer field739;
    /** 普通可读写 Integer 字段（第 740 个） */
    public Integer field740;
    /** 普通可读写 Integer 字段（第 741 个） */
    public Integer field741;
    /** 普通可读写 Integer 字段（第 742 个） */
    public Integer field742;
    /** 普通可读写 Integer 字段（第 743 个） */
    public Integer field743;
    /** 普通可读写 Integer 字段（第 744 个） */
    public Integer field744;
    /** 普通可读写 Integer 字段（第 745 个） */
    public Integer field745;
    /** 普通可读写 Integer 字段（第 746 个） */
    public Integer field746;
    /** 普通可读写 Integer 字段（第 747 个） */
    public Integer field747;
    /** 普通可读写 Integer 字段（第 748 个） */
    public Integer field748;
    /** 普通可读写 Integer 字段（第 749 个） */
    public Integer field749;
    /** 普通可读写 Integer 字段（第 750 个） */
    public Integer field750;

    /** 普通可读写 Integer 字段（第 751 个） */
    public Integer field751;
    /** 普通可读写 Integer 字段（第 752 个） */
    public Integer field752;
    /** 普通可读写 Integer 字段（第 753 个） */
    public Integer field753;
    /** 普通可读写 Integer 字段（第 754 个） */
    public Integer field754;
    /** 普通可读写 Integer 字段（第 755 个） */
    public Integer field755;
    /** 普通可读写 Integer 字段（第 756 个） */
    public Integer field756;
    /** 普通可读写 Integer 字段（第 757 个） */
    public Integer field757;
    /** 普通可读写 Integer 字段（第 758 个） */
    public Integer field758;
    /** 普通可读写 Integer 字段（第 759 个） */
    public Integer field759;
    /** 普通可读写 Integer 字段（第 760 个） */
    public Integer field760;
    /** 普通可读写 Integer 字段（第 761 个） */
    public Integer field761;
    /** 普通可读写 Integer 字段（第 762 个） */
    public Integer field762;
    /** 普通可读写 Integer 字段（第 763 个） */
    public Integer field763;
    /** 普通可读写 Integer 字段（第 764 个） */
    public Integer field764;
    /** 普通可读写 Integer 字段（第 765 个） */
    public Integer field765;
    /** 普通可读写 Integer 字段（第 766 个） */
    public Integer field766;
    /** 普通可读写 Integer 字段（第 767 个） */
    public Integer field767;
    /** 普通可读写 Integer 字段（第 768 个） */
    public Integer field768;
    /** 普通可读写 Integer 字段（第 769 个） */
    public Integer field769;
    /** 普通可读写 Integer 字段（第 770 个） */
    public Integer field770;
    /** 普通可读写 Integer 字段（第 771 个） */
    public Integer field771;
    /** 普通可读写 Integer 字段（第 772 个） */
    public Integer field772;
    /** 普通可读写 Integer 字段（第 773 个） */
    public Integer field773;
    /** 普通可读写 Integer 字段（第 774 个） */
    public Integer field774;
    /** 普通可读写 Integer 字段（第 775 个） */
    public Integer field775;
    /** 普通可读写 Integer 字段（第 776 个） */
    public Integer field776;
    /** 普通可读写 Integer 字段（第 777 个） */
    public Integer field777;
    /** 普通可读写 Integer 字段（第 778 个） */
    public Integer field778;
    /** 普通可读写 Integer 字段（第 779 个） */
    public Integer field779;
    /** 普通可读写 Integer 字段（第 780 个） */
    public Integer field780;
    /** 普通可读写 Integer 字段（第 781 个） */
    public Integer field781;
    /** 普通可读写 Integer 字段（第 782 个） */
    public Integer field782;
    /** 普通可读写 Integer 字段（第 783 个） */
    public Integer field783;
    /** 普通可读写 Integer 字段（第 784 个） */
    public Integer field784;
    /** 普通可读写 Integer 字段（第 785 个） */
    public Integer field785;
    /** 普通可读写 Integer 字段（第 786 个） */
    public Integer field786;
    /** 普通可读写 Integer 字段（第 787 个） */
    public Integer field787;
    /** 普通可读写 Integer 字段（第 788 个） */
    public Integer field788;
    /** 普通可读写 Integer 字段（第 789 个） */
    public Integer field789;
    /** 普通可读写 Integer 字段（第 790 个） */
    public Integer field790;
    /** 普通可读写 Integer 字段（第 791 个） */
    public Integer field791;
    /** 普通可读写 Integer 字段（第 792 个） */
    public Integer field792;
    /** 普通可读写 Integer 字段（第 793 个） */
    public Integer field793;
    /** 普通可读写 Integer 字段（第 794 个） */
    public Integer field794;
    /** 普通可读写 Integer 字段（第 795 个） */
    public Integer field795;
    /** 普通可读写 Integer 字段（第 796 个） */
    public Integer field796;
    /** 普通可读写 Integer 字段（第 797 个） */
    public Integer field797;
    /** 普通可读写 Integer 字段（第 798 个） */
    public Integer field798;
    /** 普通可读写 Integer 字段（第 799 个） */
    public Integer field799;
    /** 普通可读写 Integer 字段（第 800 个） */
    public Integer field800;

    /** 普通可读写 Integer 字段（第 801 个） */
    public Integer field801;
    /** 普通可读写 Integer 字段（第 802 个） */
    public Integer field802;
    /** 普通可读写 Integer 字段（第 803 个） */
    public Integer field803;
    /** 普通可读写 Integer 字段（第 804 个） */
    public Integer field804;
    /** 普通可读写 Integer 字段（第 805 个） */
    public Integer field805;
    /** 普通可读写 Integer 字段（第 806 个） */
    public Integer field806;
    /** 普通可读写 Integer 字段（第 807 个） */
    public Integer field807;
    /** 普通可读写 Integer 字段（第 808 个） */
    public Integer field808;
    /** 普通可读写 Integer 字段（第 809 个） */
    public Integer field809;
    /** 普通可读写 Integer 字段（第 810 个） */
    public Integer field810;
    /** 普通可读写 Integer 字段（第 811 个） */
    public Integer field811;
    /** 普通可读写 Integer 字段（第 812 个） */
    public Integer field812;
    /** 普通可读写 Integer 字段（第 813 个） */
    public Integer field813;
    /** 普通可读写 Integer 字段（第 814 个） */
    public Integer field814;
    /** 普通可读写 Integer 字段（第 815 个） */
    public Integer field815;
    /** 普通可读写 Integer 字段（第 816 个） */
    public Integer field816;
    /** 普通可读写 Integer 字段（第 817 个） */
    public Integer field817;
    /** 普通可读写 Integer 字段（第 818 个） */
    public Integer field818;
    /** 普通可读写 Integer 字段（第 819 个） */
    public Integer field819;
    /** 普通可读写 Integer 字段（第 820 个） */
    public Integer field820;
    /** 普通可读写 Integer 字段（第 821 个） */
    public Integer field821;
    /** 普通可读写 Integer 字段（第 822 个） */
    public Integer field822;
    /** 普通可读写 Integer 字段（第 823 个） */
    public Integer field823;
    /** 普通可读写 Integer 字段（第 824 个） */
    public Integer field824;
    /** 普通可读写 Integer 字段（第 825 个） */
    public Integer field825;
    /** 普通可读写 Integer 字段（第 826 个） */
    public Integer field826;
    /** 普通可读写 Integer 字段（第 827 个） */
    public Integer field827;
    /** 普通可读写 Integer 字段（第 828 个） */
    public Integer field828;
    /** 普通可读写 Integer 字段（第 829 个） */
    public Integer field829;
    /** 普通可读写 Integer 字段（第 830 个） */
    public Integer field830;
    /** 普通可读写 Integer 字段（第 831 个） */
    public Integer field831;
    /** 普通可读写 Integer 字段（第 832 个） */
    public Integer field832;
    /** 普通可读写 Integer 字段（第 833 个） */
    public Integer field833;
    /** 普通可读写 Integer 字段（第 834 个） */
    public Integer field834;
    /** 普通可读写 Integer 字段（第 835 个） */
    public Integer field835;
    /** 普通可读写 Integer 字段（第 836 个） */
    public Integer field836;
    /** 普通可读写 Integer 字段（第 837 个） */
    public Integer field837;
    /** 普通可读写 Integer 字段（第 838 个） */
    public Integer field838;
    /** 普通可读写 Integer 字段（第 839 个） */
    public Integer field839;
    /** 普通可读写 Integer 字段（第 840 个） */
    public Integer field840;
    /** 普通可读写 Integer 字段（第 841 个） */
    public Integer field841;
    /** 普通可读写 Integer 字段（第 842 个） */
    public Integer field842;
    /** 普通可读写 Integer 字段（第 843 个） */
    public Integer field843;
    /** 普通可读写 Integer 字段（第 844 个） */
    public Integer field844;
    /** 普通可读写 Integer 字段（第 845 个） */
    public Integer field845;
    /** 普通可读写 Integer 字段（第 846 个） */
    public Integer field846;
    /** 普通可读写 Integer 字段（第 847 个） */
    public Integer field847;
    /** 普通可读写 Integer 字段（第 848 个） */
    public Integer field848;
    /** 普通可读写 Integer 字段（第 849 个） */
    public Integer field849;
    /** 普通可读写 Integer 字段（第 850 个） */
    public Integer field850;

    /** 普通可读写 Integer 字段（第 851 个） */
    public Integer field851;
    /** 普通可读写 Integer 字段（第 852 个） */
    public Integer field852;
    /** 普通可读写 Integer 字段（第 853 个） */
    public Integer field853;
    /** 普通可读写 Integer 字段（第 854 个） */
    public Integer field854;
    /** 普通可读写 Integer 字段（第 855 个） */
    public Integer field855;
    /** 普通可读写 Integer 字段（第 856 个） */
    public Integer field856;
    /** 普通可读写 Integer 字段（第 857 个） */
    public Integer field857;
    /** 普通可读写 Integer 字段（第 858 个） */
    public Integer field858;
    /** 普通可读写 Integer 字段（第 859 个） */
    public Integer field859;
    /** 普通可读写 Integer 字段（第 860 个） */
    public Integer field860;
    /** 普通可读写 Integer 字段（第 861 个） */
    public Integer field861;
    /** 普通可读写 Integer 字段（第 862 个） */
    public Integer field862;
    /** 普通可读写 Integer 字段（第 863 个） */
    public Integer field863;
    /** 普通可读写 Integer 字段（第 864 个） */
    public Integer field864;
    /** 普通可读写 Integer 字段（第 865 个） */
    public Integer field865;
    /** 普通可读写 Integer 字段（第 866 个） */
    public Integer field866;
    /** 普通可读写 Integer 字段（第 867 个） */
    public Integer field867;
    /** 普通可读写 Integer 字段（第 868 个） */
    public Integer field868;
    /** 普通可读写 Integer 字段（第 869 个） */
    public Integer field869;
    /** 普通可读写 Integer 字段（第 870 个） */
    public Integer field870;
    /** 普通可读写 Integer 字段（第 871 个） */
    public Integer field871;
    /** 普通可读写 Integer 字段（第 872 个） */
    public Integer field872;
    /** 普通可读写 Integer 字段（第 873 个） */
    public Integer field873;
    /** 普通可读写 Integer 字段（第 874 个） */
    public Integer field874;
    /** 普通可读写 Integer 字段（第 875 个） */
    public Integer field875;
    /** 普通可读写 Integer 字段（第 876 个） */
    public Integer field876;
    /** 普通可读写 Integer 字段（第 877 个） */
    public Integer field877;
    /** 普通可读写 Integer 字段（第 878 个） */
    public Integer field878;
    /** 普通可读写 Integer 字段（第 879 个） */
    public Integer field879;
    /** 普通可读写 Integer 字段（第 880 个） */
    public Integer field880;
    /** 普通可读写 Integer 字段（第 881 个） */
    public Integer field881;
    /** 普通可读写 Integer 字段（第 882 个） */
    public Integer field882;
    /** 普通可读写 Integer 字段（第 883 个） */
    public Integer field883;
    /** 普通可读写 Integer 字段（第 884 个） */
    public Integer field884;
    /** 普通可读写 Integer 字段（第 885 个） */
    public Integer field885;
    /** 普通可读写 Integer 字段（第 886 个） */
    public Integer field886;
    /** 普通可读写 Integer 字段（第 887 个） */
    public Integer field887;
    /** 普通可读写 Integer 字段（第 888 个） */
    public Integer field888;
    /** 普通可读写 Integer 字段（第 889 个） */
    public Integer field889;
    /** 普通可读写 Integer 字段（第 890 个） */
    public Integer field890;
    /** 普通可读写 Integer 字段（第 891 个） */
    public Integer field891;
    /** 普通可读写 Integer 字段（第 892 个） */
    public Integer field892;
    /** 普通可读写 Integer 字段（第 893 个） */
    public Integer field893;
    /** 普通可读写 Integer 字段（第 894 个） */
    public Integer field894;
    /** 普通可读写 Integer 字段（第 895 个） */
    public Integer field895;
    /** 普通可读写 Integer 字段（第 896 个） */
    public Integer field896;
    /** 普通可读写 Integer 字段（第 897 个） */
    public Integer field897;
    /** 普通可读写 Integer 字段（第 898 个） */
    public Integer field898;
    /** 普通可读写 Integer 字段（第 899 个） */
    public Integer field899;
    /** 普通可读写 Integer 字段（第 900 个） */
    public Integer field900;

    /** 普通可读写 Integer 字段（第 901 个） */
    public Integer field901;
    /** 普通可读写 Integer 字段（第 902 个） */
    public Integer field902;
    /** 普通可读写 Integer 字段（第 903 个） */
    public Integer field903;
    /** 普通可读写 Integer 字段（第 904 个） */
    public Integer field904;
    /** 普通可读写 Integer 字段（第 905 个） */
    public Integer field905;
    /** 普通可读写 Integer 字段（第 906 个） */
    public Integer field906;
    /** 普通可读写 Integer 字段（第 907 个） */
    public Integer field907;
    /** 普通可读写 Integer 字段（第 908 个） */
    public Integer field908;
    /** 普通可读写 Integer 字段（第 909 个） */
    public Integer field909;
    /** 普通可读写 Integer 字段（第 910 个） */
    public Integer field910;
    /** 普通可读写 Integer 字段（第 911 个） */
    public Integer field911;
    /** 普通可读写 Integer 字段（第 912 个） */
    public Integer field912;
    /** 普通可读写 Integer 字段（第 913 个） */
    public Integer field913;
    /** 普通可读写 Integer 字段（第 914 个） */
    public Integer field914;
    /** 普通可读写 Integer 字段（第 915 个） */
    public Integer field915;
    /** 普通可读写 Integer 字段（第 916 个） */
    public Integer field916;
    /** 普通可读写 Integer 字段（第 917 个） */
    public Integer field917;
    /** 普通可读写 Integer 字段（第 918 个） */
    public Integer field918;
    /** 普通可读写 Integer 字段（第 919 个） */
    public Integer field919;
    /** 普通可读写 Integer 字段（第 920 个） */
    public Integer field920;
    /** 普通可读写 Integer 字段（第 921 个） */
    public Integer field921;
    /** 普通可读写 Integer 字段（第 922 个） */
    public Integer field922;
    /** 普通可读写 Integer 字段（第 923 个） */
    public Integer field923;
    /** 普通可读写 Integer 字段（第 924 个） */
    public Integer field924;
    /** 普通可读写 Integer 字段（第 925 个） */
    public Integer field925;
    /** 普通可读写 Integer 字段（第 926 个） */
    public Integer field926;
    /** 普通可读写 Integer 字段（第 927 个） */
    public Integer field927;
    /** 普通可读写 Integer 字段（第 928 个） */
    public Integer field928;
    /** 普通可读写 Integer 字段（第 929 个） */
    public Integer field929;
    /** 普通可读写 Integer 字段（第 930 个） */
    public Integer field930;
    /** 普通可读写 Integer 字段（第 931 个） */
    public Integer field931;
    /** 普通可读写 Integer 字段（第 932 个） */
    public Integer field932;
    /** 普通可读写 Integer 字段（第 933 个） */
    public Integer field933;
    /** 普通可读写 Integer 字段（第 934 个） */
    public Integer field934;
    /** 普通可读写 Integer 字段（第 935 个） */
    public Integer field935;
    /** 普通可读写 Integer 字段（第 936 个） */
    public Integer field936;
    /** 普通可读写 Integer 字段（第 937 个） */
    public Integer field937;
    /** 普通可读写 Integer 字段（第 938 个） */
    public Integer field938;
    /** 普通可读写 Integer 字段（第 939 个） */
    public Integer field939;
    /** 普通可读写 Integer 字段（第 940 个） */
    public Integer field940;
    /** 普通可读写 Integer 字段（第 941 个） */
    public Integer field941;
    /** 普通可读写 Integer 字段（第 942 个） */
    public Integer field942;
    /** 普通可读写 Integer 字段（第 943 个） */
    public Integer field943;
    /** 普通可读写 Integer 字段（第 944 个） */
    public Integer field944;
    /** 普通可读写 Integer 字段（第 945 个） */
    public Integer field945;
    /** 普通可读写 Integer 字段（第 946 个） */
    public Integer field946;
    /** 普通可读写 Integer 字段（第 947 个） */
    public Integer field947;
    /** 普通可读写 Integer 字段（第 948 个） */
    public Integer field948;
    /** 普通可读写 Integer 字段（第 949 个） */
    public Integer field949;
    /** 普通可读写 Integer 字段（第 950 个） */
    public Integer field950;

    /** 普通可读写 Integer 字段（第 951 个） */
    public Integer field951;
    /** 普通可读写 Integer 字段（第 952 个） */
    public Integer field952;
    /** 普通可读写 Integer 字段（第 953 个） */
    public Integer field953;
    /** 普通可读写 Integer 字段（第 954 个） */
    public Integer field954;
    /** 普通可读写 Integer 字段（第 955 个） */
    public Integer field955;
    /** 普通可读写 Integer 字段（第 956 个） */
    public Integer field956;
    /** 普通可读写 Integer 字段（第 957 个） */
    public Integer field957;
    /** 普通可读写 Integer 字段（第 958 个） */
    public Integer field958;
    /** 普通可读写 Integer 字段（第 959 个） */
    public Integer field959;
    /** 普通可读写 Integer 字段（第 960 个） */
    public Integer field960;
    /** 普通可读写 Integer 字段（第 961 个） */
    public Integer field961;
    /** 普通可读写 Integer 字段（第 962 个） */
    public Integer field962;
    /** 普通可读写 Integer 字段（第 963 个） */
    public Integer field963;
    /** 普通可读写 Integer 字段（第 964 个） */
    public Integer field964;
    /** 普通可读写 Integer 字段（第 965 个） */
    public Integer field965;
    /** 普通可读写 Integer 字段（第 966 个） */
    public Integer field966;
    /** 普通可读写 Integer 字段（第 967 个） */
    public Integer field967;
    /** 普通可读写 Integer 字段（第 968 个） */
    public Integer field968;
    /** 普通可读写 Integer 字段（第 969 个） */
    public Integer field969;
    /** 普通可读写 Integer 字段（第 970 个） */
    public Integer field970;
    /** 普通可读写 Integer 字段（第 971 个） */
    public Integer field971;
    /** 普通可读写 Integer 字段（第 972 个） */
    public Integer field972;
    /** 普通可读写 Integer 字段（第 973 个） */
    public Integer field973;
    /** 普通可读写 Integer 字段（第 974 个） */
    public Integer field974;
    /** 普通可读写 Integer 字段（第 975 个） */
    public Integer field975;
    /** 普通可读写 Integer 字段（第 976 个） */
    public Integer field976;
    /** 普通可读写 Integer 字段（第 977 个） */
    public Integer field977;
    /** 普通可读写 Integer 字段（第 978 个） */
    public Integer field978;
    /** 普通可读写 Integer 字段（第 979 个） */
    public Integer field979;
    /** 普通可读写 Integer 字段（第 980 个） */
    public Integer field980;
    /** 普通可读写 Integer 字段（第 981 个） */
    public Integer field981;
    /** 普通可读写 Integer 字段（第 982 个） */
    public Integer field982;
    /** 普通可读写 Integer 字段（第 983 个） */
    public Integer field983;
    /** 普通可读写 Integer 字段（第 984 个） */
    public Integer field984;
    /** 普通可读写 Integer 字段（第 985 个） */
    public Integer field985;
    /** 普通可读写 Integer 字段（第 986 个） */
    public Integer field986;
    /** 普通可读写 Integer 字段（第 987 个） */
    public Integer field987;
    /** 普通可读写 Integer 字段（第 988 个） */
    public Integer field988;
    /** 普通可读写 Integer 字段（第 989 个） */
    public Integer field989;
    /** 普通可读写 Integer 字段（第 990 个） */
    public Integer field990;
    /** 普通可读写 Integer 字段（第 991 个） */
    public Integer field991;
    /** 普通可读写 Integer 字段（第 992 个） */
    public Integer field992;
    /** 普通可读写 Integer 字段（第 993 个） */
    public Integer field993;
    /** 普通可读写 Integer 字段（第 994 个） */
    public Integer field994;
    /** 普通可读写 Integer 字段（第 995 个） */
    public Integer field995;
    /** 普通可读写 Integer 字段（第 996 个） */
    public Integer field996;
    /** 普通可读写 Integer 字段（第 997 个） */
    public Integer field997;
    /** 普通可读写 Integer 字段（第 998 个） */
    public Integer field998;
    /** 普通可读写 Integer 字段（第 999 个） */
    public Integer field999;
    /** 普通可读写 Integer 字段（第 1000 个） */
    public Integer field1000;

    /**
     * 构造器：夹具位于独立 fixtures 包，需为 public 供跨包测试实例化。
     */
    public LargeFieldsEntity() {
    }
}
