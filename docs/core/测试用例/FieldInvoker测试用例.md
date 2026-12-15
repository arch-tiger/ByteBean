# FieldInvoker 测试用例

> 本文档是 `FieldInvoker` / `FieldAccessors` 字段访问的用例来源，预期只取自 [`../../../README.md`](../../../README.md#字段访问范围)、[`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) 与 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md)；不得以当前实现或既有测试反向改写契约。
> 类名、包路径、镜像拆分按 [`../../工程规范.md`](../../工程规范.md) 执行；代码编号与断言以本文档为准。本文档只承载 `FT` / `EB` / `DF` 用例。

---

## 〇、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【成员访问范围·字段】` | README「字段访问范围」表格行 |
| `【ai-访问器规范】` | 字段域索引、路由、回退与异常映射（§3.1） |
| `【公开 API】` | `FieldInvoker` / `FieldAccessors` / `ByteBeanMemberResolver` 公开签名与 Javadoc |
| `【本文档约定】` | README 与设计规范未约束的测试层可判定口径（消息格式、极值判等、镜像等价） |

**核心口径（纠正旧版）**：
1. 当前类 / 父类全部权限实例字段可读可写；`final` 只读、`static` 排除；synthetic 字段放开且可写，**若同时 `final` 则按 `final` 只读**；`transient` 按普通字段处理。
2. 索引按「子类声明在前、父类声明在后；同一声明类内可写字段在前、`final` 字段在后，各自按字段类型分组（`byte`、`short`、`int`、`long`、`float`、`double`、`boolean`、`char`、引用类型），组内按声明顺序」分配，**不再按类型描述符 / 字段名重排**；统一索引与局部索引各自从 0 连续分配、互不混用。
3. 查询：名称 / 类型 / 反射字段对象为 `null` 抛 `NullPointerException`；未命中、名称匹配但类型不符、`final` 字段走 setter 维度均返回 `-1`；getter 维度对 `final` 仍返回有效索引。
4. 调用：索引越界、写入 `final`、特化入口类型不符抛 `IllegalArgumentException`（边界 → 可写性 → 特化类型）；实例为 `null` 抛 `NullPointerException`；通用入口写入不兼容值抛 `ClassCastException`；向基本类型字段写 `null` 抛 `NullPointerException`。
5. 回退：字节码 invoker 创建失败，或评分超阈值导致其创建失败时，回退到 VarHandle 实现，调用方 API 不变；只有访问器最终创建失败或目标类无可访问成员时，`of()` 才返回空 `Holder`。
6. 两条实现路径（字节码 / VarHandle）镜像用例编号相同、预期一致；README 明列的路径差异仅存在于构造器域（引用类型不兼容、基本类型参数为 `null`），字段域无差异。
7. 优先级按类别固定：`FT` 主流程与规则 P0，`EB` 边界与极值 P1，`DF` 见各例；预期副作用按行为类别固定：查询与读取无副作用，写入只更新目标实例指定字段，缓存 / 回退只改变对外可观察状态。新增用例在所属分组末尾顺延，废弃编号直接删除、不复用。

---

## 一、测试夹具

夹具按 [`../../工程规范.md`](../../工程规范.md) 放在 `io.github.archtiger.bytebean.core.fixtures.field`，`public` 声明，禁止内联测试类。

| 夹具 | 描述 |
| :--- | :--- |
| A `AllTypesFieldTestEntity` | 包私有实例字段，声明顺序：`byteField`、`shortField`、`intField`、`longField`、`floatField`、`doubleField`、`booleanField`、`charField`、`String stringField`、`Integer integerField` |
| B `ParentEntity` | `publicField`("parent-public")、`publicOnly`、`protected int protectedField`(10)、包私有 `defaultField`、`private privateField`("parent-private")、`public final int finalField`(42)、`static parentStaticField`、`transient parentTransientField` |
| C `ChildEntity extends B` | 子类 `private childField`、`public publicField`("child-public")；父类同名字段仍独立保留 |
| D `PrivateFieldEntity` | `private String name` + `private int age` |
| E `FinalFieldEntity` | `final int finalField`(100) + `int normalField` |
| F `ModifierFieldEntity` | `static int staticField` + `transient int transientField` + `int normalField` |
| G `OuterEntity.InnerEntity` | 非静态内部类：synthetic `final this$0` + 普通 `int x`；`this$0` 入索引且因 `final` 只读 |
| H `EmptyFieldEntity` | 仅 `static int onlyStatic`，无实例字段 |
| I `LargeFieldsEntity` | 大规模 `Integer` 字段集合，用于规模边界行为验证 |
| J `ThresholdFieldsEntity` | 规模边界夹具，字段名 `field1`…`fieldN`，用于索引连续性验证 |
| K `SameNameDiffTypeChildEntity extends SameNameDiffTypeParentEntity` | 父类 `String dup`("parent-dup")、子类 `int dup`(7) |
| L `ShadowPrivateChildEntity extends ShadowPrivateParentEntity` | 父类 `private String dupPrivate`、子类 `public int dupPrivate`(7) |
| M `ConcurrentFirstUseEntity` | 单字段夹具，仅由并发首次使用用例触达，保证首次生成发生在多线程竞争下 |

**夹具 A 统一索引**：0 `byteField`、1 `shortField`、2 `intField`、3 `longField`、4 `floatField`、5 `doubleField`、6 `booleanField`、7 `charField`、8 `stringField`、9 `integerField`。

**夹具 C 统一索引**：0 `childField`(子类)、1 `publicField`(子类)、2 `protectedField`(父类)、3 `publicField`(父类)、4 `publicOnly`(父类)、5 `defaultField`(父类)、6 `privateField`(父类)、7 `parentTransientField`(父类)、8 `finalField`(父类，只读)；`parentStaticField` 不入索引。

---

## 二、完整功能测试（FT-001 ~ FT-049）

### 2.1 统一索引空间与查询契约（FT-001 ~ FT-004）

> 被测层：`FieldAccessors`（聚合层）；本组不调用基础 invoker 读写。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `getterIndexOfName` / `setterIndexOfName` | 夹具 D | 分别取 `age` 的 getter 与 setter 索引 | 两者相等且 ≥ 0 | 无 | P0 | `【公开 API】` |
| FT-002 | `getterIndexOfName` | 夹具 A | `getterIndexOfName("intField")` | 返回 2 | 无 | P0 | `【公开 API】` |
| FT-003 | `setterIndexOfName` | 夹具 A | `setterIndexOfName("intField")` | 返回 2 | 无 | P0 | `【公开 API】` |
| FT-004 | `getterIndexOfName` / `setterIndexOfName` | 夹具 A | 查询不存在的字段名 | 均返回 `-1` | 无 | P0 | `【公开 API】` |

### 2.2 当前类字段权限规则（FT-008 ~ FT-011）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-008 | 基础 invoker 读写 | 夹具 C | 读 `publicField` 后写入新值 | 读得 `"child-public"`；写入后子类 `publicField` 变为新值 | 只改子类该字段 | P0 | `【成员访问范围·字段】`当前类 public |
| FT-009 | 基础 invoker 读写 | 夹具 B | 读写 `protectedField` | 读得 10，写入 20 后读得 20 | 只改该字段 | P0 | `【成员访问范围·字段】`当前类 protected |
| FT-010 | 基础 invoker 读写 | 夹具 A（包私有字段） | 读写 `intField` | 读写成功，字段值同步变化 | 只改该字段 | P0 | `【成员访问范围·字段】`当前类包私有 |
| FT-011 | 基础 invoker 读写 | 夹具 D | `set`/`get` `name`，`setInt`/`getInt` `age` | 读回值与写入值一致 | 只改目标实例字段 | P0 | `【成员访问范围·字段】`当前类 private |

### 2.3 父类字段权限规则（FT-012 ~ FT-014、FT-023、FT-045、FT-046、FT-048）

> 读写段经基础 invoker：先定位字段 `declaringClass`，再取该类局部索引；不得把统一索引直接交给基础 invoker。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-012 | 父类声明类基础 invoker | 夹具 C | 读写 `publicOnly` | 读得 `"parent-public-only"`；写入后该字段变化 | 只改父类该字段 | P0 | `【成员访问范围·字段】`父类 public |
| FT-013 | 父类声明类基础 invoker | 夹具 C | 读写 `protectedField` | 读得 10，写入 11 后读得 11 | 只改该字段 | P0 | `【成员访问范围·字段】`父类 protected |
| FT-014 | 父类声明类基础 invoker | 夹具 C | 读写 `defaultField` | 读得 `"parent-default"`，写入后变化 | 只改该字段 | P0 | `【成员访问范围·字段】`父类包私有 |
| FT-023 | `FieldAccessors` 查询入口 | 夹具 C | 查询 `childField`/`protectedField`/`defaultField`/`publicOnly` | 均返回 ≥ 0 的统一索引 | 无 | P0 | `【成员访问范围·字段】`父类各行 |
| FT-045 | 父类声明类基础 invoker | 夹具 C | 取 `privateField` getter 索引并读取 | 索引 ≥ 0，读得 `"parent-private"` | 无 | P0 | `【成员访问范围·字段】`父类 private 可读 |
| FT-046 | 父类声明类基础 invoker | 夹具 C | 取 `privateField` setter 索引并写入后读回 | 索引 ≥ 0，读回写入值，底层父类字段同步变化 | 只改父类该字段 | P0 | `【成员访问范围·字段】`父类 private 可写 |
| FT-048 | 聚合层查询 + 两侧基础 invoker | 夹具 L | 按名查询 `dupPrivate` 读写；再按父类字段对象查询并读写 | 按名命中子类：索引有效、读得 7、写入只改子类；父类字段对象得到另一有效索引，读写只改父类 `private String dupPrivate` | 两侧字段互不干扰 | P0 | `【成员访问范围·字段】`同名并存条款 |

### 2.4 修饰符规则（FT-020 ~ FT-022、FT-024 ~ FT-028、FT-044）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-020 | `FieldAccessors` 查询入口 | 夹具 F | 查询 `staticField` | getter / setter 索引均 `-1` | 无 | P0 | `【成员访问范围·字段】`static 排除 |
| FT-021 | 聚合 / 基础读写 | 夹具 F | 取 `transientField` 索引并写入后读回 | getter / setter 索引均 ≥ 0，读回写入值 | 只改该字段 | P0 | `【成员访问范围·字段】`transient 按普通字段 |
| FT-022 | `FieldAccessors` 查询 + 读取 | 夹具 G | 查询 `this$0` 的 getter / setter 索引，并用 getter 索引读取 | getter 索引 ≥ 0 且读回外部实例引用；setter 索引为 `-1`（合成字段同时 `final`，按 final 只读）；`IntField` 无空洞 | 无 | P0 | `【成员访问范围·字段】`synthetic 放开 + final 只读 |
| FT-024 | 基础 invoker | 夹具 E | 用 `finalField` getter 索引调用 `getInt` | 返回 100 | 无 | P0 | `【成员访问范围·字段】`final 可读 |
| FT-025 | `FieldAccessors.setterIndexOfName` | 夹具 E | `setterIndexOfName("finalField")` | 返回 `-1` | 无 | P0 | `【成员访问范围·字段】`final 不可写 |
| FT-026 | 基础 invoker | 夹具 E | 用 getter 索引调用 `setInt` | 抛 `IllegalArgumentException`，消息 `Invalid field index: <index>`；字段仍为 100 | 字段值不变 | P0 | `【ai-访问器规范】`异常映射 |
| FT-027 | 两条镜像路径 | 夹具 E | 同一 `final` 写在两条路径各执行一次 | 两路径均抛 `IllegalArgumentException` 且消息一致，字段仍为 100 | 字段值不变 | P0 | `【ai-访问器规范】`两路径等价 |
| FT-028 | 父类声明类基础 invoker | 夹具 C | 读 `finalField` 后尝试写 | 读得 42；setter 索引 `-1`；写入抛 `IllegalArgumentException` | 字段值不变 | P0 | `【成员访问范围·字段】`final 行 |
| FT-044 | `FieldAccessors` 查询 + 读写 | 夹具 C | 查询 `parentStaticField` / `parentTransientField` 两类索引，并读写后者 | 前者 getter / setter 索引均 `-1`；后者均 ≥ 0，写入后读回写入值 | 只改 transient 字段 | P0 | `【成员访问范围·字段】`static / transient 行 |

### 2.5 同名字段与索引分配（FT-018、FT-019、FT-036 ~ FT-038）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-018 | `FieldAccessors` 查询 + 读取 | 夹具 C | 按名查询 `publicField` 并读取 | 命中子类声明，读得 `"child-public"` | 无 | P0 | `【成员访问范围·字段】`同名并存条款 |
| FT-019 | 聚合层 + 两侧基础 invoker | 夹具 C | 按名写入 `publicField`；再按父类字段对象写入 | 按名写入只改子类；按父类字段对象写入只改父类，父类仍为 `"parent-public"` 直到被显式改写 | 两侧互不干扰 | P0 | `【ai-访问器规范】`§3.1 路由 |
| FT-036 | `FieldAccessors` 查询入口 | 夹具 A | 逐字段查询 getter 索引 | 索引 0..9 依次为 `byteField`、`shortField`、`intField`、`longField`、`floatField`、`doubleField`、`booleanField`、`charField`、`stringField`、`integerField`（可写字段按类型分组、组内按声明顺序） | 无 | P0 | `【ai-规范】`排序条款 |
| FT-037 | `FieldAccessors` 查询入口 | 夹具 A | 取全部字段索引 | 索引集合恰为 {0..9}，无重复、无跳号 | 无 | P0 | `【ai-访问器规范】`§3.1 |
| FT-038 | `FieldAccessors` 查询入口 | 夹具 A | 对同一字段多次查询索引 | 每次返回相同索引 | 无 | P0 | `【ai-访问器规范】`INV-04 |

### 2.6 基本类型与引用类型 API（FT-029 ~ FT-035）

> 被测层：基础 `MethodInvoker` 对应的字段侧实现；夹具 A 无父类，统一索引与局部索引一致。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-029 | `setX` / `getX` 8 组特化入口 | 夹具 A | 对 8 种基本类型字段分别写入、读回 | 读回值与写入值一致 | 只改对应字段 | P0 | `【公开 API】` |
| FT-030 | 通用 `set` / `get` | 夹具 A | 操作 `intField` | 写入自动装箱、读取自动拆箱，值一致 | 只改该字段 | P0 | `【公开 API】` |
| FT-031 | 特化与通用入口混用 | 夹具 A | 交替使用 `set`/`setInt` 与 `get`/`getInt` | 两次读回结果一致 | 只改该字段 | P0 | `【ai-访问器规范】`两路径等价 |
| FT-032 | 全字段读写 | 夹具 A | 按索引升序写入 10 个字段后按同序读取 | 每字段读回值与写入值一致 | 只改目标实例 | P0 | `【本文档约定】` |
| FT-033 | 通用入口读写引用字段 | 夹具 A | 读写 `stringField` | 读回值与写入值一致，直接访问底层字段可见 | 只改该字段 | P0 | `【公开 API】` |
| FT-034 | 引用字段写 `null` 后再写 | 夹具 A | 先写 `null` 再写新值 | 先读回 `null`，再读回新值 | 只改该字段 | P0 | `【公开 API】` |
| FT-035 | 包装类型字段往返 | 夹具 A | 对 `integerField` 写入若干 `Integer` 值 | 读回值一致且运行时类型为 `Integer` | 只改该字段 | P0 | `【公开 API】` |

### 2.7 规模边界、缓存与空结果（FT-039 ~ FT-043）

> 被测层：`FieldAccessors`；只断言对外行为，不断言底层选用哪条实现路径。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-039 | `FieldAccessors.of` | 夹具 A（常规规模） | `of(A)` 后取 `intField` 索引并读写 | 返回非空 `Holder`；读写正确；若字节码创建失败或评分超阈值则回退 VarHandle，调用方 API 不变 | 只改目标实例字段 | P0 | `README`回退条款 + `【ai-访问器规范】`§2.2 |
| FT-040 | `FieldAccessors.of` | 夹具 I（大规模） | `of(I)` 后取 `field1` 索引并读写 | 返回非空 `Holder`；读写正确；规模不改变准入、索引与异常语义 | 只改目标实例字段 | P0 | `README`回退条款 |
| FT-041 | 两条镜像路径 | 夹具 A | 两条路径对同一批字段分别写入并读回 | 两路径读回值完全一致 | 只改目标实例字段 | P0 | `【ai-访问器规范】`INV-03 |
| FT-042 | `FieldAccessors.of` | 夹具 A | 连续两次 `of(A)` | 两次均非空 Holder，索引与读写结果一致；不承诺同一实例 | 缓存状态可变，对外语义不变 | P0 | `README`缓存语义 |
| FT-043 | `FieldAccessors.of` | 夹具 H（无可访问实例字段） | `of(H)` | 返回空 `Holder`（`isEmpty()` 为 `true`） | 无 | P0 | `README`空 Holder 条款 |

### 2.8 统一索引读写父类字段（FT-049）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-049 | `FieldAccessors` 统一索引读写入口 | 夹具 C 的 9 字段索引空间 | 取 `protectedField`/`privateField` 索引（期望 2 / 6），分别 `getInt`/`get` 读取并 `setInt`/`set` 写入后读回 | 索引分别为 2 / 6；读得 `10` / `"parent-private"`；写入后读得 `11` / `"modified"`，不命中相邻父类字段 | 只改这两个父类字段 | P0 | `【成员访问范围·字段】`父类 protected / private + `【ai-访问器规范】`§3.1 |

---

## 三、极端边界测试（EB-001 ~ EB-058）

### 3.1 非法索引（EB-001 ~ EB-006、EB-057）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | 全部读写入口 | 夹具 A | 索引 `-1` 读写 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【ai-访问器规范】`异常映射 |
| EB-002 | 全部读写入口 | 夹具 A | 索引等于字段总数 10 | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-003 | 读取入口 | 夹具 A | `Integer.MIN_VALUE` 索引 | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-004 | 读取入口 | 夹具 A | `Integer.MAX_VALUE` 索引 | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-005 | 越界入口 | 夹具 A | 触发越界 | 异常为 `IllegalArgumentException`，不是 `IndexOutOfBoundsException` | 实例不变 | P1 | `【ai-访问器规范】`异常映射 |
| EB-006 | 越界入口 | 夹具 A | 捕获越界异常消息 | 消息非空且含索引值，格式 `Invalid field index: <index>` | 实例不变 | P1 | `【本文档约定】` |
| EB-057 | 两条镜像路径的通用 `get` / `set` | 夹具 K 的子类仅声明一个 `int dup`，父类字段不计入该声明类局部索引空间 | 先以合法索引读取；再以唯一合法局部索引加 1 调用 `get` 与 `set`；最后用合法索引写入并读回 | 合法读取返回 7；两次非法调用均抛 `IllegalArgumentException`，消息为 `Invalid field index: <index>`；合法写入与读回分别成功 | 非法写入后 `dup` 仍为 7；随后合法写入为 11 | P1 | `【ai-访问器规范】`F-INV-01、F-INV-05 |

### 3.2 特化入口类型不匹配（EB-007 ~ EB-018、EB-056）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-007 | `getInt` | 夹具 A | 对 `byteField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-008 | `getByte` | 夹具 A | 对 `intField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-009 | `getShort` | 夹具 A | 对 `intField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-010 | `getLong` | 夹具 A | 对 `intField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-011 | `getFloat` | 夹具 A | 对 `intField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-012 | `getDouble` | 夹具 A | 对 `intField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-013 | `getBoolean` | 夹具 A | 对 `intField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-014 | `getChar` | 夹具 A | 对 `intField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-015 | 任一 `getX` | 夹具 A | 对 `stringField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-016 | `setInt` | 夹具 A | 对 `byteField` / `stringField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-017 | `setByte` | 夹具 A | 对 `intField` / `stringField` 索引调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-018 | 其余 `setX` | 夹具 A | 对 `intField` 逐一用 `setShort`/`setLong`/`setFloat`/`setDouble`/`setBoolean`/`setChar` | 均抛 `IllegalArgumentException` | 实例不变 | P1 | `【公开 API】` |
| EB-056 | 写入不可写字段且类型不符 | 夹具 E | 用 `finalField` getter 索引调用 `setLong` | 抛 `IllegalArgumentException`，消息 `Invalid field index: <index>`，字段仍为 100；两路径一致 | 字段值不变 | P1 | `【ai-访问器规范】`异常映射 |

### 3.3 通用入口值类型不兼容（EB-052 ~ EB-053）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-052 | 通用 `set` | 夹具 A | 对 `intField` 写入 `"not-an-Integer"` | 抛 `ClassCastException` | 字段不变 | P1 | `README`异常访问表 |
| EB-053 | 通用 `set` | 夹具 A | 对 `stringField` 写入 `123` | 抛 `ClassCastException` | 字段不变 | P1 | `README`异常访问表 |

### 3.4 数值与字符极值（EB-019 ~ EB-034）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-019 | 基础读写 | 夹具 A | `byteField` 写最小值 / 最大值 / 0 / -1 | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-020 | 基础读写 | 夹具 A | `shortField` 同上四种值 | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-021 | 基础读写 | 夹具 A | `intField` 同上四种值 | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-022 | 基础读写 | 夹具 A | `longField` 同上四种值 | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-023 | 基础读写 | 夹具 A | `floatField` 写最小正数 / 最大有限值 | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-024 | 基础读写 | 夹具 A | `floatField` 写正负无穷 | 读回判为无穷且符号正确 | 只改该字段 | P1 | `【本文档约定】` |
| EB-025 | 基础读写 | 夹具 A | `floatField` 写 NaN | 读回判为 NaN | 只改该字段 | P1 | `【本文档约定】` |
| EB-026 | 基础读写 | 夹具 A | `floatField` 写 0.0 / -0.0 / 最小规格化数 | 按 `Float.compare` 语义一致，可区分 -0.0 | 只改该字段 | P1 | `【本文档约定】` |
| EB-027 | 基础读写 | 夹具 A | `doubleField` 写最小/最大值、正负无穷、NaN、正负零、最小规格化数 | NaN/无穷按判定方法，其余按 `Double.compare` 语义一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-028 | 基础读写 | 夹具 A | `charField` 写最小值 / 最大值 / `\u0000` | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-029 | 基础读写 | 夹具 A | `charField` 写 `'中'` / `\uFFFF` / `\u1234` | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-030 | 基础读写 | 夹具 A | `booleanField` 写 true / false | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-031 | 基础读写 | 夹具 A | `stringField` 写空串 / 单空格 | 读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-032 | 基础读写 | 夹具 A | `stringField` 写换行 / 制表 / 反斜杠 / 双引号 | 读回值一致、无转义 | 只改该字段 | P1 | `【本文档约定】` |
| EB-033 | 基础读写 | 夹具 A | `stringField` 写中文与字符串 `"null"` | 读回值一致、与 `null` 区分 | 只改该字段 | P1 | `【本文档约定】` |
| EB-034 | 基础读写 | 夹具 A | `integerField` 写最小值 / 最大值 / 0 / -1 | 读回值一致且类型为 `Integer` | 只改该字段 | P1 | `【本文档约定】` |

### 3.5 空实例与空值（EB-035 ~ EB-040）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-035 | 通用 `get` | 夹具 A | 以 `null` 实例读 `stringField` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-036 | `getInt` | 夹具 A | 以 `null` 实例读 `intField` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-037 | 通用 `set` | 夹具 A | 以 `null` 实例写 `stringField` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-038 | `setInt` | 夹具 A | 以 `null` 实例写 `intField` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-039 | 通用 `set` | 夹具 A | 向 `intField` 写 `null` | 抛 `NullPointerException`（拆箱失败） | 字段不变 | P1 | `README`异常访问表 |
| EB-040 | 通用 `set` | 夹具 A | 向 `stringField` 写 `null` | 读回 `null`，不抛异常 | 只改该字段 | P1 | `【公开 API】` |

### 3.6 极端访问序列（EB-041 ~ EB-047）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-041 | 基础读写 | 夹具 A | 对 `intField` 连续读写 1000 次 | 每次读回值与当次写入一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-042 | 基础读写 | 夹具 A | 对 `intField` 连续读写 10000 次 | 每次读回值与当次写入一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-043 | 基础读写 | 夹具 A | 对 `intField` 连续写同值 100 次 | 每次读回值一致 | 只改该字段 | P1 | `【本文档约定】` |
| EB-044 | 基础读写 | 夹具 A | 交替访问 `booleanField`(6) 与 `stringField`(8) 各 100 次 | 两字段读回值与各自写入一致，互不干扰 | 只改两个字段 | P1 | `【本文档约定】` |
| EB-045 | 基础读写 | 夹具 A | 按索引降序写入后按同序读取 | 每字段读回值正确 | 只改目标实例 | P1 | `【本文档约定】` |
| EB-046 | 基础读写 | 夹具 A | 交替访问 `intField` 与 `stringField` | 两字段互不干扰，读回值正确 | 只改两个字段 | P1 | `【本文档约定】` |
| EB-047 | 基础读写 | 夹具 A | 同一访问器对两个实例分别写不同值 | 两实例读回各自的值，互不影响 | 只改两个实例 | P1 | `【本文档约定】` |

### 3.7 聚合层边界与索引空间（EB-048 ~ EB-051、EB-054、EB-055）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-048 | `FieldAccessors.of` | 夹具 J（规模边界夹具） | `of(J)` 后按名取首 / 中 / 末字段索引并读写 | 返回非空 Holder；三字段读写正确；索引集合连续、无跳号 | 只改三个字段 | P1 | `【ai-访问器规范】`§3.1 |
| EB-049 | 聚合层查询 + 读取 | 夹具 K | 按名查询 `dup`；再按父类字段对象查询 | 按名命中子类 `int` 字段、读得 7；父类 `String dup` 另占有效索引、读得 `"parent-dup"` | 无 | P1 | `【成员访问范围·字段】`同名并存条款 |
| EB-050 | 查询入口 | 夹具 A | `getterIndexOfName(null)` / `getterIndexOfName("")` | `null` 抛 `NullPointerException`；空串返回 `-1` | 无 | P1 | `README`异常访问表 |
| EB-051 | 空类基础层行为 | 夹具 H | `of(H)` 断言 `isEmpty()`；再以索引 0 调用基础读取 | Holder 为空；基础访问器字段数为 0，索引 0 抛 `IllegalArgumentException` | 无 | P1 | `README`空 Holder 条款 |
| EB-054 | `FieldAccessors` 读写入口 | 夹具 C | 以 `-1` 与 `9`（字段总数）执行 `get`/`setInt` | 均抛 `IllegalArgumentException`，消息 `Invalid field index: <index>`；不抛 `ArrayIndexOutOfBoundsException` | 实例不变 | P1 | `【ai-访问器规范】`异常映射 |
| EB-055 | `resolveFields` + `FieldAccessors` | 夹具 G | 解析 `InnerEntity.class` 字段列表；以越界索引 2 执行读取 | 列表大小为 2，含合成字段 `this$0` 与普通字段 `x`；`this$0` 因 `final` 无 setter 索引；索引 2 抛 `IllegalArgumentException`，不抛 `ArrayIndexOutOfBoundsException` | 实例不变 | P1 | `【成员访问范围·字段】`synthetic 放开 + final 只读 |

### 3.8 并发首次使用（EB-058）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-058 | `FieldByteCodeInvoker.of` | 夹具 `ConcurrentFirstUseEntity`，本用例是该类首次触达点 | 16 个执行单元经屏障同时首次调用 `of` | 均取得非空访问器；全部访问器实例的生成类相同（去重后为 1） | 只定义一个隐藏类，不并发重复定义 | P1 | `【ai-访问器规范】`§2.2 |

---

## 四、领域功能测试（DF-001 ~ DF-009）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DF-001 | `resolveFields` + `FieldAccessors` 查询 | 夹具 C | 查询父子各层字段名 | `publicField` 在解析结果中两次（子类在前、父类在后），按名命中子类；其余非 static 名称 getter 索引 ≥ 0；`parentStaticField` 不入解析结果、索引 `-1` | 无 | P0 | `【成员访问范围·字段】`父类各行与 static 排除 |
| DF-002 | `resolveFields` + 按名 / 按字段对象查询 | 夹具 L | 查询 `dupPrivate` 并按两种索引读写 | 两声明各占一项、子类在前；按名命中子类；按父类字段对象命中父类，读写互不干扰 | 两侧字段独立 | P0 | `【成员访问范围·字段】`同名并存条款 |
| DF-003 | 两条基础路径 | 夹具 B / C，两侧基础 invoker 各自创建 | 对子类 `childField`、父类 `protectedField`、父类 `finalField` 执行相同操作 | 两路径读写结果一致；父类 final 字段两路径均读得 42、写入均抛 `IllegalArgumentException` | 按操作改对应字段 | P0 | `【ai-访问器规范】`INV-03 |
| DF-004 | 重复创建的基础 invoker + `FieldAccessors` | 夹具 D | 两个访问器交替写入并读取同一实例 | 任一方写入后另一方读到相同值，不出现字段副本 | 只改目标实例 | P1 | `README`缓存语义 |
| DF-005 | 普通注入类字段读取器 | 夹具 B `privateField`；读取器与目标类不同 nest | 用读取器读取新建实例 | 抛 `IllegalAccessError`，不返回值 | 无 | P1 | `【本文档约定】`跨 nest 私有访问由 JVM 拒绝 |
| DF-006 | NESTMATE 隐藏类读取器 | 夹具 B `privateField`；同 nest 隐藏类已生成 | 用隐藏类读取器读取新建实例 | 返回 `"parent-private"`，不抛访问异常 | 无 | P1 | `【本文档约定】`同 nest 私有访问允许 |
| DF-007 | 授权反射读取 | `java.lang.reflect.Field#setAccessible` | 读取夹具 B 的 `privateField` | 返回 `"parent-private"`，与 DF-006 对齐 | 无 | P2 | `【本文档约定】` |
| DF-008 | 统一索引与基础局部索引 | 夹具 C | 把 `protectedField` 统一索引分别传给两个子类基础 invoker，再经聚合层读取 | 两个基础 invoker 均抛 `IllegalArgumentException`；统一索引经 `FieldAccessors` 读到 10，字段未被误写 | 字段不变 | P0 | `【ai-访问器规范】`§3.1 分层契约 |
| DF-009 | 两条基础路径 | 夹具 A，另备非目标类型实例 | 对两条基础 invoker 都用「非法索引 + 非目标类型实例」调用 `getInt` | 两路径均抛 `ClassCastException`（类型错误优先于非法索引）；字段不变 | 无 | P1 | `【ai-访问器规范】`F-INV-05 双错优先级 |

---

## 五、业务测试点映射（BT → 用例）

依据 [`FieldInvoker业务测试分析文档.md`](./FieldInvoker业务测试分析文档.md)；逐条映射现行业务测试点，不设占位、不复用已删除编号。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 当前类各可见性字段读写 | FT-008 ~ FT-011 | 四种可见性的读写闭环 |
| BT-002 父类各可见性字段读写 | FT-012 ~ FT-014、FT-023、FT-045、FT-046、FT-049 | 父类各权限与统一索引读写 |
| BT-003 同名字段按名查询命中子类 | FT-018、FT-019、FT-048 | 同名各占一项、子类在前 |
| BT-004 只读字段 | FT-024 ~ FT-028 | 读取有效、写入被拒 |
| BT-005 属于类型本身的字段不参与 | FT-020、FT-044 | `static` 不进索引 |
| BT-006 编译器合成字段按普通字段参与，同时只读则只读 | FT-022、EB-055 | `this$0` 入索引、因 `final` 只读 |
| BT-007 临时字段 | FT-021、FT-044 | `transient` 按普通字段处理 |
| BT-008 基础类型专用入口类型匹配 | FT-029 ~ FT-035、EB-007 ~ EB-018、EB-052、EB-053 | 特化 API 一致与不符 |
| BT-009 通用入口读写与类型兜底 | FT-030、FT-031、FT-033 ~ FT-035、EB-052、EB-053 | 兼容值读写与不兼容兜底 |
| BT-010 非法位置编号拦截 | EB-001 ~ EB-006、EB-054、EB-057 | 负数 / 越界 / 极值及单字段直接路径的错号统一拦截 |
| BT-011 空实例与空取值 | EB-035 ~ EB-040 | 实例为空、取值为空 |
| BT-012 密集重复读写状态一致 | EB-041 ~ EB-047 | 连续 / 交替 / 多实例读写 |
| BT-013 继承链字段收录与同名并存 | DF-001 ~ DF-003、DF-008 | 层级收录、同名并存与分层编号 |
| BT-014 私有信息可用性与重复访问一致性 | DF-003 ~ DF-007 | 私有字段跨实现、重复入口与授权对照 |
| BT-015 对象类型错误与非法位置编号并存时的优先级 | DF-009 | 两条基础路径双错并存时类型错误优先且结果一致 |
