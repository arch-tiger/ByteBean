# FieldInvoker 测试用例

> **依据**：`README.md` 的「核心特性 / 快速上手 / 项目架构 / 操作规则 · 字段操作规则」章节，以及 `FieldInvoker`、`FieldInvokerFactory` 的接口约定。
>
> **统一约定**：
> - 字段索引是 ByteBean 定义的成员下标（非 JVM 数组下标）；非法索引与非法写入统一抛 `IllegalArgumentException`，不使用 `IndexOutOfBoundsException`。
> - 查询不到字段或字段不可写时，`getFieldGetterIndex` / `getFieldSetterIndex` 返回 `-1`。
> - getter 与 setter 共用同一份字段索引；「可读」由字段是否进入索引空间决定，「可写」单独判定。
> - 本文仅为测试用例文档，不含任何实现代码。
>
> **两部分**：
> - 第一部分「完整功能测试」覆盖字段访问的正常路径与全部规则。
> - 第二部分「极端边界情况测试」覆盖异常、越界、类型不符、极端取值等边界。

---

## 一、测试夹具

| 夹具 | 描述 |
| :--- | :--- |
| A `AllTypesFieldTestEntity` | 当前类 default 可见性字段：8 种基本类型（boolean、byte、short、int、long、float、double、char）+ 两个引用类型（String、Integer） |
| B `Parent` | 含当前类 `public` 字段两个、`protected` 字段一个、`default` 字段一个、`private` 字段一个、`public final` 字段一个（初值 42） |
| C `Child extends B` | 继承 B，含当前类 `private` 字段一个、以及一个与父类同名的 `public` 字段（遮蔽父类同名字段） |
| D `PrivateEntity` | 含当前类 `private` 引用字段一个、`private` 基本类型字段一个 |
| E `FinalEntity` | 含 `final` 基本类型字段一个（初值 100）、普通基本类型字段一个 |
| F `ModifierEntity` | 含 `static` 字段一个、`transient` 字段一个、普通字段一个 |
| G `Outer.Inner` | 非静态内部类，隐含编译器生成的 synthetic final 字段 `this$0` |
| H `EmptyEntity` | 不含任何实例字段（或仅含 `static` 字段） |
| I `LargeFieldsEntity` | 字段数量超过 500 |

**夹具 A 的字段索引分配（按字段名升序）**

| 索引 | 字段名 | 类型 |
| :--- | :--- | :--- |
| 0 | booleanField | boolean |
| 1 | byteField | byte |
| 2 | charField | char |
| 3 | doubleField | double |
| 4 | floatField | float |
| 5 | intField | int |
| 6 | integerField | Integer |
| 7 | longField | long |
| 8 | shortField | short |
| 9 | stringField | String |

---

# 第一部分 · 完整功能测试

覆盖字段访问的全部正常功能与规则，用例编号 `FT-xxx`。

## 1.1 字段索引与查询

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-001 | 可写字段 getter / setter 索引一致 | 夹具 D，分别取 `age` 的 getter 索引与 setter 索引 | 两者相等且 ≥ 0 | 统一字段索引空间 |
| FT-002 | getter 查询存在字段返回有效索引 | 夹具 A，取 `intField` 的 getter 索引 | 返回 ≥ 0 的索引 | 索引机制 |
| FT-003 | setter 查询可写字段返回有效索引 | 夹具 A，取 `intField` 的 setter 索引 | 返回 ≥ 0 的索引 | 写入拦截第 1 层 |
| FT-004 | 查询不存在字段返回 -1 | 夹具 A，对不存在的字段名查询 getter / setter 索引 | 均返回 `-1` | 字段操作规则 |
| FT-005 | getter 严格查询不存在字段抛异常 | 夹具 A，`getFieldGetterIndexOrThrow("notExist")` | 抛 `IllegalArgumentException`，消息含 `Cannot get field` | 异常约定 |
| FT-006 | setter 严格查询不存在字段抛异常 | 夹具 A，`getFieldSetterIndexOrThrow("notExist")` | 抛 `IllegalArgumentException`，消息含 `Cannot set field` | 异常约定 |
| FT-007 | 严格查询命中与普通查询一致 | 夹具 A，`intField` 的严格 getter 索引 vs 普通 getter 索引 | 两者相等 | 索引机制 |

## 1.2 字段可见性采集

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-008 | 当前类 public 字段可读可写 | 夹具 C，读写 `publicField` | 读写成功 | 字段类型表 |
| FT-009 | 当前类 protected 字段可读可写 | 以夹具 B 为目标类，读写 `protectedField` | 读写成功 | 字段类型表 |
| FT-010 | 当前类 default 字段可读可写 | 夹具 A，读写 `intField` | 读写成功 | 字段类型表 |
| FT-011 | 当前类 private 字段可读可写 | 夹具 D，读写 `name` / `age` | 读写成功 | 字段类型表 |
| FT-012 | 父类 public 字段可读可写 | 以夹具 C 为目标类，读写 `publicOnly` | 读写成功 | 字段类型表 |
| FT-013 | 父类 protected 字段可读可写 | 以夹具 C 为目标类，读写 `protectedField` | 读写成功 | 字段类型表 |
| FT-014 | 父类 default 字段可读可写 | 以夹具 C 为目标类，读写 `defaultField` | 读写成功 | 字段类型表 |
| FT-015 | 父类 private 字段不可读 | 以夹具 C 为目标类，`getFieldGetterIndex("privateField")` | 返回 `-1` | 字段类型表 |
| FT-016 | 父类 private 字段不可写 | 以夹具 C 为目标类，`getFieldSetterIndex("privateField")` | 返回 `-1` | 字段类型表 |
| FT-017 | 父类 private 字段严格查询抛异常 | 以夹具 C 为目标类，`getFieldGetterIndexOrThrow("privateField")` | 抛 `IllegalArgumentException` | 异常约定 |
| FT-018 | 同名字段读优先子类 | 夹具 C，读取同名 `publicField` | 返回子类字段的值 | 同名保留子类 |
| FT-019 | 同名字段写只影响子类 | 夹具 C，向同名 `publicField` 索引写入新值 | 子类字段变化，父类同名字段不变 | 同名保留子类 |
| FT-020 | static 字段不进索引 | 夹具 F，查询 `staticField` | getter / setter 索引均 `-1` | 字段类型表 |
| FT-021 | transient 字段不进索引 | 夹具 F，查询 `transientField` | getter / setter 索引均 `-1` | 字段类型表 |
| FT-022 | synthetic 字段不进索引 | 夹具 G，查询 `this$0` | getter / setter 索引均 `-1` | 字段类型表 |
| FT-023 | 父类链字段整体可访问 | 以夹具 C 为目标类，查询 `childField` / `protectedField` / `defaultField` / `publicOnly` | 均返回有效索引 | 字段收集：目标类在前、父类在后 |

## 1.3 final 字段只读

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-024 | final 字段可读 | 夹具 E，读取 `finalField` | 返回初值 100 | 字段类型表 |
| FT-025 | final 字段 setter 索引为 -1 | 夹具 E，`getFieldSetterIndex("finalField")` | 返回 `-1` | 写入拦截第 1 层 |
| FT-026 | final 字段运行时写被拦截（字节码路径） | 夹具 E，用 getter 索引直接调用写入 | 抛 `IllegalArgumentException` | 写入拦截第 2 层 |
| FT-027 | final 字段运行时写被拦截（VarHandle 路径） | 夹具 E，用 VarHandle 访问器对该索引写入 | 抛 `IllegalArgumentException` | 写入拦截第 2 层 |
| FT-028 | 父类 final 字段可读不可写 | 以夹具 C 为目标类，读 `finalField` 后尝试写 | 读得 42；setter 索引 `-1`；写入抛 `IllegalArgumentException` | 继承 + final 规则 |

## 1.4 基本类型专用 API 读写

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-029 | 8 种基本类型专用 API 往返一致 | 夹具 A，对 boolean / byte / short / int / long / float / double / char 字段分别用 `setX` 写入、`getX` 读取 | 读取值与写入值一致 | 基础类型专用 API |
| FT-030 | Object 路径读写基本类型字段 | 夹具 A，用 Object 形式 `set` / `get` 操作 `intField` | 读写成功（装箱 / 拆箱） | 快速上手示例 |
| FT-031 | 专用 API 与 Object API 混用同一字段 | 夹具 A，交替使用 `set` / `setInt`、`get` / `getInt` 操作 `intField` | 两次读取结果一致 | 基础类型专用 API |
| FT-032 | 全字段顺序写入后顺序读取 | 夹具 A，按字段依次写入后再依次读取 | 每个字段读回值与写入值一致 | 字段读写正确性 |

## 1.5 引用类型与装箱

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-033 | 引用类型字段读写 | 夹具 A，用 Object 形式读写 `stringField` | 读回值与写入值一致 | 快速上手示例 |
| FT-034 | 引用类型字段设 null 后可再写 | 夹具 A，对 `stringField` 先写 null 再写新值 | 先读回 null，再读回新值 | 接口契约 |
| FT-035 | Integer 引用字段装箱值往返 | 夹具 A，对 `integerField` 写入若干 Integer 值 | 读回值一致且类型为 Integer | 接口契约 |

## 1.6 字段排序与索引分配

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-036 | 字段按名称升序分配索引 | 夹具 A，逐字段查询 getter 索引 | 索引 0..9 依次为 booleanField、byteField、charField、doubleField、floatField、intField、integerField、longField、shortField、stringField | 索引机制：按名称 + 类型描述符 |
| FT-037 | 连续索引无空洞 | 夹具 A，取全部字段索引 | 索引集合恰为 {0..9}，无重复、无跳号 | 连续索引分配 |
| FT-038 | 索引稳定可重复查询 | 夹具 A，对同一字段多次查询索引 | 每次返回相同索引 | 索引机制 |

## 1.7 策略选择、缓存与空字段

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-039 | 字段数 ≤ 500 走字节码策略 | 夹具 A，获取访问器并读写 | 读写正常 | 策略选择 |
| FT-040 | 字段数 > 500 回退 Handle 策略 | 夹具 I，获取访问器并读写 | 读写正常（自动回退） | 超过阈值回退 |
| FT-041 | 两条策略路径结果一致 | 夹具 A，分别用工厂入口与 VarHandle 访问器读写同一批字段 | 读回值完全一致 | 策略无关一致性 |
| FT-042 | 工厂按目标类缓存 | 夹具 A，连续两次获取工厂实例 | 返回同一实例 | 缓存机制 |
| FT-043 | 无可访问字段时返回 null | 夹具 H，获取工厂实例 | 返回 `null` | 字段收集为空 |

---

# 第二部分 · 极端边界情况测试

覆盖异常、越界、类型不符与极端取值，用例编号 `EB-xxx`。

## 2.1 非法索引

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-001 | 索引为 -1 | 夹具 A，以 -1 作为索引执行读 / 写（含全部基本类型方法） | 抛 `IllegalArgumentException` |
| EB-002 | 索引等于字段总数（越界） | 夹具 A，以字段总数作为索引执行读 / 写 | 抛 `IllegalArgumentException` |
| EB-003 | 索引为最小整型 | 夹具 A，以 `Integer.MIN_VALUE` 作为索引读取 | 抛 `IllegalArgumentException` |
| EB-004 | 索引为最大整型 | 夹具 A，以 `Integer.MAX_VALUE` 作为索引读取 | 抛 `IllegalArgumentException` |
| EB-005 | 异常类型不是 IndexOutOfBoundsException | 夹具 A，触发越界访问并断言异常类型 | 异常为 `IllegalArgumentException`，不是 `IndexOutOfBoundsException` |
| EB-006 | 异常消息可读 | 夹具 A，触发越界访问并捕获异常 | 消息非空且包含索引信息 |

## 2.2 类型不匹配

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-007 | getInt 访问 byte 字段 | 夹具 A，对 `byteField` 索引调用 `getInt` | 抛 `IllegalArgumentException` |
| EB-008 | getByte 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getByte` | 抛 `IllegalArgumentException` |
| EB-009 | getShort 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getShort` | 抛 `IllegalArgumentException` |
| EB-010 | getLong 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getLong` | 抛 `IllegalArgumentException` |
| EB-011 | getFloat 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getFloat` | 抛 `IllegalArgumentException` |
| EB-012 | getDouble 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getDouble` | 抛 `IllegalArgumentException` |
| EB-013 | getBoolean 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getBoolean` | 抛 `IllegalArgumentException` |
| EB-014 | getChar 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getChar` | 抛 `IllegalArgumentException` |
| EB-015 | 专用 API 访问引用类型字段 | 夹具 A，对 `stringField` 索引调用任一 `getX` | 抛 `IllegalArgumentException` |
| EB-016 | setInt 访问非 int 字段 | 夹具 A，对 `byteField` / `stringField` 索引调用 `setInt` | 抛 `IllegalArgumentException` |
| EB-017 | setByte 访问非 byte 字段 | 夹具 A，对 `intField` / `stringField` 索引调用 `setByte` | 抛 `IllegalArgumentException` |
| EB-018 | 各基本类型 setX 类型不匹配 | 夹具 A，逐一用错误类型的 `setX` 访问各字段 | 均抛 `IllegalArgumentException` |

## 2.3 数值边界与特殊值

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-019 | byte 边界 | 夹具 A，对 `byteField` 写入最小值、最大值、0、-1 | 读回值一致 |
| EB-020 | short 边界 | 夹具 A，对 `shortField` 写入最小值、最大值、0、-1 | 读回值一致 |
| EB-021 | int 边界 | 夹具 A，对 `intField` 写入最小值、最大值、0、-1 | 读回值一致 |
| EB-022 | long 边界 | 夹具 A，对 `longField` 写入最小值、最大值、0、-1 | 读回值一致 |
| EB-023 | float 极值 | 夹具 A，对 `floatField` 写入最小正数与最大有限值 | 读回值一致 |
| EB-024 | float 正负无穷 | 夹具 A，对 `floatField` 写入正无穷、负无穷 | 读回值判为无穷且符号正确 |
| EB-025 | float NaN | 夹具 A，对 `floatField` 写入 NaN | 读回值判为 NaN |
| EB-026 | float 零与负零、最小规格化数 | 夹具 A，对 `floatField` 写入 0.0、-0.0、最小规格化数 | 读回值按位一致（含 -0.0 符号） |
| EB-027 | double 全量特殊值 | 夹具 A，对 `doubleField` 写入最小/最大值、正负无穷、NaN、正负零、最小规格化数 | 按类型语义一致（NaN/无穷按判定、其余按位一致） |
| EB-028 | char 边界 | 夹具 A，对 `charField` 写入最小值、最大值、`\u0000` | 读回值一致 |
| EB-029 | char Unicode | 夹具 A，对 `charField` 写入 `'中'`、`\uFFFF`、`\u1234` | 读回值一致 |
| EB-030 | boolean 两态 | 夹具 A，对 `booleanField` 写入 true、false | 读回值一致 |
| EB-031 | String 空串与空白 | 夹具 A，对 `stringField` 写入空串、单空格 | 读回值一致 |
| EB-032 | String 特殊字符 | 夹具 A，对 `stringField` 写入换行、制表、反斜杠、双引号 | 读回值一致（无转义） |
| EB-033 | String 中文与字面 null 文本 | 夹具 A，对 `stringField` 写入中文、字符串 "null" | 读回值一致 |
| EB-034 | Integer 装箱边界 | 夹具 A，对 `integerField` 写入最小值、最大值、0、-1 | 读回值一致且类型为 Integer |

## 2.4 null 实例与 null 值

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-035 | 读引用字段时实例为 null | 夹具 A，对 `stringField` 以 null 实例读取 | 抛 `NullPointerException` |
| EB-036 | 读基本类型字段时实例为 null | 夹具 A，对 `intField` 以 null 实例读取 | 抛 `NullPointerException` |
| EB-037 | 写引用字段时实例为 null | 夹具 A，对 `stringField` 以 null 实例写入 | 抛 `NullPointerException` |
| EB-038 | 写基本类型字段时实例为 null | 夹具 A，对 `intField` 以 null 实例写入 | 抛 `NullPointerException` |
| EB-039 | 向基本类型字段写入 null 值 | 夹具 A，对 `intField` 索引以 Object 形式写入 null | 抛 `NullPointerException`（拆箱失败） |
| EB-040 | 向引用字段写入 null 值 | 夹具 A，对 `stringField` 写入 null | 读回 null（正常，不抛异常） |

## 2.5 极端访问序列

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-041 | 高强度连续读写 | 夹具 A，对 `intField` 连续读写 1000 次 | 每次读回值与当次写入值一致 |
| EB-042 | 超高强度连续读写 | 夹具 A，对 `intField` 连续读写 10000 次 | 每次读回值与当次写入值一致 |
| EB-043 | 重复写入相同值 | 夹具 A，对 `intField` 连续写入同一个值 100 次 | 每次读回值一致 |
| EB-044 | 全字段顺序访问 | 夹具 A，按字段顺序写入后按顺序读取 | 每字段读回值正确 |
| EB-045 | 全字段逆序访问 | 夹具 A，按字段逆序写入后按逆序读取 | 每字段读回值正确 |
| EB-046 | 多字段交替访问 | 夹具 A，交替访问 `intField` 与 `stringField` | 两字段互不干扰，读回值正确 |
| EB-047 | 多实例相互独立 | 夹具 A，同一访问器对两个实例分别写入不同值 | 两实例读回各自的值，互不影响 |
