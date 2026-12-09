# FieldInvoker 测试用例

> 本文档是 `FieldInvoker` / `FieldAccessors` 字段访问的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 测试代码的类名、包路径、拆分方式以 `../../测试规范.md` 为准； **代码中的用例、预期与编号以本文档为准**。
> 本文档承载 **镜像测试**两类：完整功能测试（`FT-xxx`）与极端边界测试（`EB-xxx`），并登记字段域 **领域功能测试**（`DF-xxx`）；
> JMH 性能测试（`PF-xxx`）另立文档。本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

本文档以 [`../../../README.md`](../../../README.md#字段访问范围)「字段访问范围」**表格的每一行**为起点：表格中标记 `✅` 的行由完整功能测试验证其「可读 / 可写」成立，标记 `❌` 的行由完整功能测试验证其「不参与 / 不访问 / 写被拒绝」的规则成立；带「替换 / 不进入索引」说明的行（如父类 `private` 同名字段）还需验证同名替换后的索引归属；非法索引、`null`、类型不符、极端取值等**表格之外**的冲击则由极端边界测试验证拦截行为。

预期只来自三类来源：`../../../README.md`「字段访问范围」、被测对象的公开 API 签名与 Javadoc、本文档显式约定。成员访问范围说明与公开 API 未覆盖的测试层约定一律标注 `【本文档约定】`，不冒充契约。

### 0.2 依据分层与标注

| 标注 | 含义 | 范围 |
| :--- | :--- | :--- |
| `【成员访问范围·字段】` | [`../../../README.md`](../../../README.md#字段访问范围)「字段访问范围」表格中的行 | 共 12 行，分「当前类 / 父类 / 修饰符」三组；属对外访问契约 |
| `【公开 API】` | `FieldInvoker` / `FieldAccessors` / `ByteBeanMemberResolver` 的公开签名与 Javadoc | 方法签名、参数约束、返回值与 `@throws` 声明；仅用于组织调用与判定可预期行为 |
| `【本文档约定】` | 本文档定义的测试契约 | 成员访问范围说明与公开 API 均未约束的具体行为，测试以实现符合本文档为准 |

> 字段访问范围正文只保留在 [`../../../README.md`](../../../README.md#字段访问范围)，本文件不复述规则，只按条款映射到用例。

### 0.3 完整功能测试 vs 极端边界测试

| 维度 | 完整功能测试 `FT-xxx` | 极端边界测试 `EB-xxx` |
| :--- | :--- | :--- |
| 回答的问题 | 访问范围约束是否成立 | 非法 / 极端输入是否被正确拦截 |
| 输入 | 合法字段名、合法索引、正常取值 | 非法索引、不存在的字段、类型不符、`null`、极值、阈值两侧 |
| 预期 | 索引 / 值 / 读写结果符合对外契约 | 抛约定异常或安全处理，且状态不被污染 |
| 主要依据 | `【成员访问范围·字段】` + `【公开 API】`（含表格中 `❌` 行的「不参与 / 不访问 / 写被拒绝」结论） | `【本文档约定】`（规则表格之外的非法输入；表格本身未规定拦截形式） |
| 承载文件 | `XxxTest` | `XxxBoundaryTest` |

**拆分铁律**：同一行为不在两类中重复断言。`FT` 断言「规则是否成立」（例如 `final` 字段 setter 索引为 `-1` 只在 FT-025 断言），`EB` 断言「边界是否被拦截」（例如非法索引抛异常只在 `EB-001 ~ EB-006` 断言）。

### 0.4 公共约定

1. 字段索引是 ByteBean 定义的成员下标（非 JVM 数组下标）；非法索引与非法写入统一抛 `IllegalArgumentException`，**不使用** `IndexOutOfBoundsException`。`【公开 API】`（`FieldInvoker` Javadoc 对越界与 `final` 字段声明 `IllegalArgumentException`）+ `【本文档约定】`（异常消息格式见附录 B）
2. 字段查询不到（字段名不存在，或字段因 `static`、`synthetic`、被子类同名字段替换而未进入索引）时，`getFieldGetterIndex` / `getFieldSetterIndex` 返回 `-1`；字段名为 `null` 时抛 `NullPointerException`；`final` 字段仍可查到 getter 索引，仅 setter 索引为 `-1`。查询失败只返回 `-1`，不提供抛异常的「严格查询」入口，调用方自行决定如何处理。`【成员访问范围·字段】`（字段名为 `null` 抛 NPE）+ `【公开 API】`（两个查询方法 Javadoc 声明「若不存在则返回 -1」）+ `【本文档约定】`（成员访问范围说明只规定「不访问 / 不参与」，未规定返回形式）
3. **索引空间分两层**（详见 0.4.1）：`FieldAccessors` 对外持有「目标类 + 全部父类」的**统一索引**，基础 `FieldInvoker` 只接受「当前类声明字段」的**局部索引**。getter / setter 共用同一份索引空间指同一层内部：「可读」由字段是否进入该层索引空间决定，「可写」单独判定；字段是否进入统一索引按 成员访问范围说明 12 条规则计算，不再按 `private` 可见性排除父类字段。`final` 字段可读不可写。`【公开 API】`（`FieldAccessors` Javadoc 声明调用方传继承链统一索引、基础 invoker 只接受声明类内局部索引）+ `【成员访问范围·字段】`（`final` 行）
4. 索引分配三级原则：**第一**按声明类层级（子类字段永远在父类字段之前，父类按继承链由上到下）；**第二**按字段类型描述符；**第三**按字段名。从 `0` 开始连续分配，无跳号、无重复。该规则对统一索引与基础局部索引均成立，但两者的 `0..N-1` 只在各自层内有效；同一声明类的字段因此连续排列。`【本文档约定】`
5. 镜像测试按两条实现路径分别落一份，二者编号相同、断言等价；被测对象对外表现为同一个 `FieldInvoker` / `FieldAccessors` 契约。**镜像测试直接调用基础实现类，不受工厂阈值限制**；工厂的阈值与回退由 `FieldAccessors` 用例文档等价语义覆盖，`FieldAccessorsTest` 使用自身编号，不复用本组编号。字段分片阈值取 450，仅作为数据规模的前置背景，不作为「哪条实现路径被选中」的断言目标。`【本文档约定】`
6. 特化入口（`getX` / `setX`）与通用入口（`get` / `set`）的类型处理契约不同：特化入口以「索引对应字段的类型」为前提，类型不符属非法索引类错误 → `IllegalArgumentException`；通用入口不约束字段类型，仅当**值**在运行时强转失败时由 JVM 抛 `ClassCastException`。`【公开 API】`（`getX` / `setX` Javadoc 声明「字段类型不是 X」抛 `IllegalArgumentException`）+ `【本文档约定】`（通用入口的值类型行为）
7. 本文档所有用例默认**单线程**执行；并发场景归领域功能测试。
8. 字段的读写权限按 成员访问范围说明「字段访问范围」计算：`final` 字段可读不可写，`static` / `synthetic` 不进入索引，其余权限一律可读可写；同一字段在所有访问入口上的可读 / 可写判定必须一致。`【成员访问范围·字段】` + `【本文档约定】`（一致性要求）
9. 写入被拒绝分两层对外表现：第 1 层在索引查询阶段返回 `-1`；第 2 层在运行时对不可写字段抛 `IllegalArgumentException`。`【成员访问范围·字段】`（`final` 行「写被拒绝」）+ `【公开 API】`（`set` / `setX` Javadoc 声明字段为 `final` 抛 `IllegalArgumentException`）+ `【本文档约定】`（两层划分）
10. 本文档用例优先级按类别固定：`FT` 主流程与规则验证为 P0；`EB` 边界、异常与极值输入为 P1；聚合层策略、缓存与回退用例为 P1。优先级由用例编号所属类别确定，不逐行重复。
11. 本文档用例的预期副作用按行为类别固定：读取与查询无副作用；写入用例仅更新目标实例指定字段，不改索引空间、缓存状态或其他实例；策略、缓存与回退用例除断言返回值外，还需断言其明确写出的缓存/路径状态。未单独写明副作用的用例即不适用上述写入类别。

### 0.4.1 基础 FieldInvoker 与 FieldAccessors 的分层契约

> 体系按「基础访问器 ← 聚合层」两层拆分。每条用例必须明确验证哪一层，不得把两层的索引与职责混写。

| 维度 | 基础 `FieldInvoker` | 聚合 `FieldAccessors` |
| :--- | :--- | :--- |
| 职责 | 单个目标类**自身声明**实例的字段读写；提供 `get` / `set` 与 8 组特化 API | 解析目标类 + 全部父类字段，对外呈现为单个 `FieldInvoker`；提供按名查询、空结果判定与缓存 |
| 索引空间 | 类内**局部索引** `0..N-1`，仅含当前类声明字段，与其他类无关 | 继承链**统一索引** `0..M-1`，含全部父类字段（按 成员访问范围说明 12 条过滤） |
| 按名查询 | **不提供** | `getFieldGetterIndex` / `getFieldSetterIndex`，查询不到返回 `-1` |
| 父类字段 | **不在职责内**；传入统一索引会越界或被误判 | 唯一能通过统一索引访问父类字段的入口 |
| 边界校验 | 越界 / 特化类型不匹配 / 不可写，运行时统一抛 `IllegalArgumentException` | 字段名查不到返回 `-1`；字段名为 `null` 抛 `NullPointerException` |
| 承载用例 | FT-008 ~ FT-014、FT-018 / FT-019、FT-021、FT-024、FT-026 ~ FT-035、FT-044 / FT-045 / FT-046 / FT-048 的**读写段**；EB-001 ~ EB-047、EB-051 ~ EB-053、EB-056 | FT-001 ~ FT-004、FT-020、FT-022、FT-023、FT-025、FT-036 ~ FT-043、FT-049 的**查询 / 策略段**；EB-048 ~ EB-050、EB-054、EB-055 |

**索引不可混用**：外部调用方不能把统一索引直接传给基础 invoker（会把父类字段索引当成子类局部索引而越界）；基础局部索引也不能用于 `FieldAccessors` 的查询。以统一索引访问父类字段只经 `FieldAccessors`，该路径由 FT-049 覆盖；混用被拦截的机理验证由 DF-008 覆盖。

**镜像文件的落地约定**：`FT` / `EB` 镜像文件仍按两条实现路径各写一次、编号相同，但——

- 验证**查询 / 索引契约**（按名查索引、`final` setter 索引为 `-1`、同名替换后的索引归属）时，执行入口为 `FieldAccessors`；
- 验证**读写行为**（当前类 / 父类字段的可读可写、特化 API、两路径一致性）时，执行入口为基础 invoker，且索引须为「字段声明类 + 局部索引」：先定位字段的 `declaringClass`，再按该声明类创建对应基础 invoker 并取其局部索引；
- 同一条 FT 用例若同时含查询与读写两段（如 FT-044、FT-045、FT-046、FT-048），查询段经 `FieldAccessors`、读写段经基础 invoker，两段分别断言各自层的契约；
- 验证**聚合层用统一索引直接读写父类字段**时，执行入口为 `FieldAccessors`（FT-049），不得拆成基础 invoker 的局部索引调用。

### 0.5 用例归属与文件映射

| 类型 | 编号 | 承载测试文件 | 被测层 / 执行入口 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| 完整功能测试 | `FT-xxx` | `invoker/field/FieldByteCodeInvokerTest`、`invoker/field/FieldVarHandleInvokerTest` | 按 0.4.1 分层：查询 / 策略用例经 `FieldAccessors`；读写 / 特化 API 用例经基础 invoker（声明类 + 局部索引） | 镜像测试，同一条用例在两文件各写一次、编号相同 |
| 极端边界测试 | `EB-xxx` | `invoker/field/FieldByteCodeInvokerBoundaryTest`、`invoker/field/FieldVarHandleInvokerBoundaryTest` | 基础层边界 EB-001 ~ EB-047 / EB-051 ~ EB-053 / EB-056；聚合层边界 EB-048 ~ EB-050、EB-054、EB-055 | 同上 |
| 工厂职责用例 | `FT-039` ~ `FT-043`、`FT-049` | 由 `FieldAccessors` 用例文档等价语义覆盖 | 仅 `FieldAccessors` | 阈值规模下的读写、缓存、空结果与统一索引读写父类字段；`FieldAccessorsTest` 使用自身编号，不复用本组编号，也不写入两条路径的镜像文件 |
| 领域功能测试 | `DF-xxx` | `invoker/field/scenario/FieldInheritanceRulesTest`、`FieldPrivateAccessRulesTest`、`PrivateFieldAccessScenarioTest` | 规则组合、私有访问与跨实现 / 层级机理 | 编号见第四部分；单次读写由 `FT` 覆盖，此处只验证 `DF` 独有断言 |

字段权限规则由本表所列领域功能测试从规则维度覆盖，编号见第四部分。

### 0.6 编号维护约定

- 用例编号一经登记**不再变更、不复用**；新增用例在所属分组末尾顺延（如 `FT-049`、`EB-054`）。
- 编号写入测试方法 Javadoc，与本文档逐条对照。
- 删除或废弃的编号在本文档保留占位并标注「已废弃」，不得直接抹除；变更原因与替代编号登记在附录 C；测试代码不保留废弃用例，对应测试方法与其注释一并删除。

---

## 一、成员访问范围说明「字段访问范围」 → 用例覆盖矩阵

访问范围说明中的每一行都能在本文档中找到对应的 `FT` 用例；规则正文见 [`../../../README.md`](../../../README.md#字段访问范围)，`EB` 用例负责验证规则边界之外的非法输入拦截。

| 成员访问范围说明 | 期望 | 完整功能测试（规则成立） | 极端边界测试（关联） |
| :--- | :--- | :--- | :--- |
| 当前类 `public` | 可读可写 | FT-008 | EB-052 / EB-053（可写字段的非法值拦截） |
| 当前类 `protected` | 可读可写 | FT-009 | EB-052 / EB-053 |
| 当前类包私有 | 可读可写 | FT-010 | EB-052 / EB-053 |
| 当前类 `private` | 可读可写 | FT-011 | EB-052 / EB-053 |
| 父类 `public` | 可读可写 | FT-012 | EB-052 / EB-053 |
| 父类 `protected` | 可读可写 | FT-013、FT-023 | EB-052 / EB-053 |
| 父类包私有 | 可读可写 | FT-014、FT-023 | EB-052 / EB-053 |
| 父类 `private` | 可读可写；同名时父类被替换、不进入索引 | FT-045、FT-046、FT-048（FT-015 ~ FT-017、FT-047 已废弃） | —（同名替换规则由 FT-048 的正向断言覆盖） |
| `final` | 可读不可写 | FT-024 ~ FT-028（读有效；索引 -1；运行时写被拒） | —（写拦截由 FT-025 ~ FT-027 覆盖） |
| `static` | 不参与 | FT-020、FT-044 | —（不参与规则由 FT 的 `-1` 断言覆盖） |
| `transient` | 可读可写 | FT-021、FT-044 | —（规则成立由 FT 的正向读写断言覆盖） |
| `synthetic` | 不参与 | FT-022、EB-055 | EB-055（排除后索引空间连续、无空洞） |

> `—` 表示该规则行没有独立的极端边界用例：表格只给出「不参与 / 不访问 / 写被拒绝」的规则结论，其边界由 FT 中的 `-1` 或异常断言验证；`EB` 只覆盖表格之外的非法输入（非法索引、类型不符、`null`、极值、阈值等）。

---

## 二、测试夹具

夹具按 `../../测试规范.md` 放在 `...core.fixtures.field` 包，声明为 `public`，命名 `XxxEntity`（不得以 `Test` 开头或结尾），**禁止内联在测试类中**。

| 夹具 | 描述 |
| :--- | :--- |
| A `AllTypesFieldTestEntity` | 当前类**包私有**字段：8 种基本类型（boolean、byte、short、int、long、float、double、char）+ 两个引用类型（String、Integer），共 10 个 |
| B `ParentEntity` | `publicField`（`"parent-public"`）、`publicOnly`（`"parent-public-only"`）、`protected int protectedField`（10）、包私有 `String defaultField`（`"parent-default"`）、`private String privateField`（`"parent-private"`）、`public final int finalField`（42）、`static String parentStaticField`、`transient String parentTransientField` |
| C `ChildEntity extends B` | 当前类 `private String childField`（`"child"`）+ 与父类同名的 `public String publicField`（`"child-public"`，遮蔽父类） |
| D `PrivateFieldEntity` | 当前类 `private String name` + `private int age` |
| E `FinalFieldEntity` | 当前类 `final int finalField`（100）+ 普通 `int normalField` |
| F `ModifierFieldEntity` | 当前类 `static int staticField` + `transient int transientField` + 普通 `int normalField` |
| G `OuterEntity.InnerEntity` | 非静态内部类：编译器生成 synthetic final 字段 `this$0`（按 成员访问范围说明不进入索引）与唯一普通实例字段 `int x`；FT-022 验证 `this$0` 按名查询返回 `-1`，EB-055 验证排除后索引空间恰为 `{0}`（对应 `x`）、无空洞 |
| H `EmptyFieldEntity` | 不含任何实例字段（仅 `static int onlyStatic`） |
| I `LargeFieldsEntity` | 1000 个 `Integer` 字段 `field1`…`field1000`，超过阈值 |
| J `ThresholdFieldsEntity` | 450 个 `Integer` 字段 `field1`…`field450`，恰好等于阈值 |
| K `SameNameDiffTypeChildEntity extends SameNameDiffTypeParentEntity` | 父类 `public String dup`（`"parent-dup"`）、子类 `public int dup`（7），同名异类型 |
| L `ShadowPrivateChildEntity extends ShadowPrivateParentEntity` | 父类 `private String dupPrivate`（`"parent-private-dup"`）、子类 `public int dupPrivate`（7），用于验证父类 private 同名字段被替换、不进入索引 |

**夹具 A 索引分配**（单类字段，按类型描述符 → 字段名排序）：

| 索引 | 0 | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 字段 | byteField | charField | doubleField | floatField | intField | longField | integerField | stringField | shortField | booleanField |
| 类型描述符 | B | C | D | F | I | J | Ljava/lang/Integer; | Ljava/lang/String; | S | Z |

**夹具 C 索引空间**（三级排序：类层级 → 类型描述符 → 字段名）：

| 索引 | 字段名 | 声明类 | 是否入索引 | 可写 |
| :--- | :--- | :--- | :--- | :--- |
| 0 | childField | C（private，String） | ✅ | ✅ |
| 1 | publicField | C（遮蔽 B 同名，String） | ✅（保留 C） | ✅ |
| 2 | finalField | B（final，int） | ✅ | ❌ |
| 3 | protectedField | B（protected，int） | ✅ | ✅ |
| 4 | defaultField | B（包私有，String） | ✅ | ✅ |
| 5 | parentTransientField | B（transient，String） | ✅ | ✅ |
| 6 | privateField | B（private，String） | ✅ | ✅ |
| 7 | publicOnly | B（public，String） | ✅ | ✅ |
| — | parentStaticField | B（static，String） | ❌ | ❌ |

---

# 第一部分 · 完整功能测试（`FT-xxx`）

覆盖 成员访问范围说明「字段访问范围」的全部 12 行，以及正常 API 路径、索引分配、缓存与统一索引读写父类字段。用例编号 `FT-xxx`；`FT-001 ~ FT-038`、`FT-045 ~ FT-048` 写入两条路径的镜像文件；`FT-039 ~ FT-043`、`FT-049` 由 `FieldAccessors` 用例文档等价语义覆盖，不在 `FieldAccessorsTest` 中复用本组编号；`FT-005 ~ FT-007`、`FT-015 ~ FT-017`、`FT-047` 已废弃，编号仅在本文档保留占位，测试代码不保留。

## 3.1 统一索引空间与查询契约（FT-001 ~ FT-007；FT-005 ~ FT-007 已废弃）

> **被测层：`FieldAccessors`（聚合层）**。本组只验证按字段名查索引的契约与统一索引空间的稳定性，不调用基础 invoker 读写；基础 invoker 不提供按名查询能力（见 0.4.1）。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-001 | 可写字段 getter / setter 索引一致 | 夹具 D，分别取 `age` 的 getter 索引与 setter 索引 | 两者相等且 ≥ 0 | `【公开 API】`按名查询契约 + `【本文档约定】`统一索引空间 |
| FT-002 | getter 查询存在字段返回有效索引 | 夹具 A，取 `intField` 的 getter 索引 | 返回 ≥ 0 的索引 | `【公开 API】``getFieldGetterIndex` Javadoc |
| FT-003 | setter 查询可写字段返回有效索引 | 夹具 A，取 `intField` 的 setter 索引 | 返回 ≥ 0 的索引 | `【公开 API】``getFieldSetterIndex` Javadoc |
| FT-004 | 查询不存在字段返回 -1 | 夹具 A，对不存在的字段名查询 getter / setter 索引 | 均返回 `-1` | `【公开 API】`Javadoc「若不存在则返回 -1」 |
| FT-005 | （已废弃）getter 严格查询不存在字段抛异常 | — | — | 严格查询入口已移除；不存在字段的查询统一由 FT-004 断言返回 `-1` |
| FT-006 | （已废弃）setter 严格查询不存在字段抛异常 | — | — | 严格查询入口已移除；不存在字段的查询统一由 FT-004 断言返回 `-1` |
| FT-007 | （已废弃）严格查询命中与普通查询一致 | — | — | 严格查询入口已移除；命中场景由 FT-002 / FT-003 覆盖 |

## 3.2 当前类字段权限规则（FT-008 ~ FT-011）

对应 [`../../../README.md`](../../../README.md#字段访问范围)「当前类」4 行，规则正文见 README.md。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-008 | 当前类 `public` 可读可写 | 夹具 C，读 `publicField` 后写入新值 | 读得 `"child-public"`；写入后 `C.publicField` 变为新值 | `【成员访问范围·字段】`当前类 public |
| FT-009 | 当前类 `protected` 可读可写 | 夹具 B，读写 `protectedField` | 读得 10，写入 20 后读得 20 | `【成员访问范围·字段】`当前类 protected |
| FT-010 | 当前类包私有可读可写 | 夹具 A，读写 `intField` | 读写成功，底层字段值同步变化 | `【成员访问范围·字段】`当前类包私有（前提：夹具 A 字段必须为包私有；若改为 `public`，本用例不再覆盖该行） |
| FT-011 | 当前类 `private` 可读可写 | 夹具 D，`set` / `get` `name`，`setInt` / `getInt` `age` | 读写成功 | `【成员访问范围·字段】`当前类 private |

## 3.3 父类字段权限规则（FT-012 ~ FT-014、FT-023、FT-045、FT-046、FT-048；FT-015 ~ FT-017、FT-047 已废弃）

对应 [`../../../README.md`](../../../README.md#字段访问范围)「父类」4 行，规则正文见 README.md。

> **分层执行约定**：`FT-023` 的查询段经 `FieldAccessors`；`FT-012` ~ `FT-014` / `FT-045` / `FT-046` 的读写段，以及 `FT-048` 的同名字段读写，基础 invoker 只负责其声明类字段——镜像文件须先定位字段 `declaringClass`，再创建对应声明类的基础 invoker 并使用该类内局部索引，**不得**把 `FieldAccessors` 返回的统一索引直接传给基础 invoker（见 0.4.1）。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-012 | 父类 `public` 可读可写 | 夹具 C，读写 `publicOnly` | 读得 `"parent-public-only"`，写入后 `child.publicOnly` 变化 | `【成员访问范围·字段】`父类 public |
| FT-013 | 父类 `protected` 可读可写 | 夹具 C，读写 `protectedField` | 读得 10，写入 11 后读得 11 | `【成员访问范围·字段】`父类 protected |
| FT-014 | 父类包私有可读可写 | 夹具 C，读写 `defaultField` | 读得 `"parent-default"`，写入后 `child.defaultField` 变化 | `【成员访问范围·字段】`父类包私有 |
| FT-015 | （已废弃）父类 `private` 不可读 | — | — | 成员访问范围变更：父类 `private` 现为可读可写，由 FT-045 取代 |
| FT-016 | （已废弃）父类 `private` 不可写 | — | — | 成员访问范围变更：父类 `private` 现为可读可写，由 FT-046 取代 |
| FT-017 | （已废弃）父类 `private` 严格查询抛异常 | — | — | 成员访问范围变更：父类 `private` 现可查询，由 FT-045 / FT-046 取代；严格查询入口亦已移除 |
| FT-023 | 父类链字段整体可访问 | 夹具 C，查询 `childField` / `protectedField` / `defaultField` / `publicOnly` | 均返回 ≥ 0 的有效索引 | `【成员访问范围·字段】`父类 public / protected / 包私有 |
| FT-045 | 父类 `private` 可读 | 夹具 C，取 `privateField` 的 getter 索引并读取 | getter 索引 ≥ 0，读得 `"parent-private"` | `【成员访问范围·字段】`父类 private 可读可写 |
| FT-046 | 父类 `private` 可写 | 夹具 C，取 `privateField` 的 setter 索引并写入新值后读回 | setter 索引 ≥ 0，写入后读回新值，底层 `B.privateField` 同步变化 | `【成员访问范围·字段】`父类 private 可读可写 |
| FT-047 | （已废弃）父类 `private` 严格查询命中 | — | — | 严格查询入口已移除；父类 `private` 的 getter / setter 索引由 FT-045 / FT-046 覆盖 |
| FT-048 | 父类 `private` 同名字段被替换 | 夹具 L，查询 `dupPrivate` 的 getter / setter 索引，读取后写入新值并再次读取 | getter / setter 索引均有效且一致；索引空间中 `dupPrivate` 只出现 1 次，读到子类值 7，写入后仅子类值变化；父类 `private String dupPrivate` 不进入索引 | `【成员访问范围·字段】`父类 private 行「若子类有同名字段，父类定义被替换、不进入索引」 |

## 3.4 修饰符规则（FT-020 ~ FT-022、FT-044、FT-024 ~ FT-028）

对应 [`../../../README.md`](../../../README.md#字段访问范围)「修饰符」4 行，规则正文见 README.md。synthetic 字段不再叠加 final 规则讨论读写——它按成员访问范围说明不进入索引，无论是否同时为 `final` 都查不到索引。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-020 | `static` 字段不进索引 | 夹具 F，查询 `staticField` | getter / setter 索引均 `-1` | `【成员访问范围·字段】`static 不参与 |
| FT-021 | `transient` 字段可读可写 | 夹具 F，取 `transientField` 的 getter / setter 索引并写入新值后读回 | getter / setter 索引均 ≥ 0；写入后读回新值，底层字段同步变化 | `【成员访问范围·字段】`transient 按普通字段处理 |
| FT-022 | `synthetic` 字段不进索引 | 夹具 G，经 `FieldAccessors.of(InnerEntity.class)` 查询 `this$0` 的 getter / setter 索引 | getter / setter 索引均为 `-1` | `【成员访问范围·字段】`synthetic 不进入索引，不参与读写 |
| FT-044 | 父类 `static` 不参与、`transient` 可读可写 | 夹具 C，查询 `parentStaticField` / `parentTransientField` 的 getter 与 setter 索引，并读写 `parentTransientField` | `parentStaticField` 的 getter / setter 索引均 `-1`；`parentTransientField` 的 getter / setter 索引均 ≥ 0，写入后读回新值 | `【成员访问范围·字段】`（static / transient 行不区分声明类） |
| FT-024 | `final` 字段可读 | 夹具 E，用 `finalField` 的 getter 索引调用 `getInt` | 返回初值 100 | `【成员访问范围·字段】`final 可读 |
| FT-025 | `final` 字段 setter 索引为 -1 | 夹具 E，`getFieldSetterIndex("finalField")` | 返回 `-1`（写入被拒绝的查询侧表现） | `【成员访问范围·字段】`final 不可写 + `【公开 API】`Javadoc |
| FT-026 | `final` 字段运行时写被拦截 | 夹具 E，用 **getter 索引**调用 `setInt` | 抛 `IllegalArgumentException`（消息 `Cannot write field at index: <index>`），字段值保持 100 | `【成员访问范围·字段】`final 写被拒绝 + `【公开 API】``setX` Javadoc（字段为 `final` 时抛 `IllegalArgumentException`）+ `【本文档约定】`消息格式 |
| FT-027 | `final` 字段运行时写被拦截（两条实现路径一致） | 夹具 E，同一写操作在两条实现路径的镜像测试中各执行一次 | 两条路径均抛 `IllegalArgumentException`，消息均为 `Cannot write field at index: <index>`，字段值保持 100 | `【成员访问范围·字段】`final 写被拒绝 + `【本文档约定】`两路径等价与消息格式 |
| FT-028 | 父类 `final` 字段可读不可写 | 夹具 C，读 `finalField` 后尝试写 | 读得 42；setter 索引 `-1`；用 getter 索引写入抛 `IllegalArgumentException`（消息 `Cannot write field at index: <index>`） | `【成员访问范围·字段】`final 行（含父类声明字段） |

## 3.5 同名字段与索引分配（FT-018、FT-019、FT-036 ~ FT-038）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-018 | 同名字段读优先子类 | 夹具 C，读取 `publicField` | 返回子类字段值 `"child-public"` | `【成员访问范围·字段】`同名字段当前类优先 + `【本文档约定】`索引按字段名唯一映射 |
| FT-019 | 同名字段写只影响子类 | 夹具 C，向 `publicField` 索引写入新值 | `C.publicField` 变化；`((B) child).publicField` 仍为 `"parent-public"` | `【本文档约定】`同上 |
| FT-036 | 按三级原则分配索引 | 夹具 A，逐字段查询 getter 索引（单类字段，第一原则不产生差异） | 索引 0..9 依次为 byteField、charField、doubleField、floatField、intField、longField、integerField、stringField、shortField、booleanField（类型描述符 B、C、D、F、I、J、L、L、S、Z） | `【本文档约定】`类层级 → 类型描述符 → 字段名 |
| FT-037 | 连续索引无空洞 | 夹具 A，取全部字段索引 | 索引集合恰为 {0..9}，无重复、无跳号 | `【本文档约定】`连续索引分配 |
| FT-038 | 索引稳定可重复查询 | 夹具 A，对同一字段多次查询索引 | 每次返回相同索引 | `【本文档约定】`同一目标类索引空间跨调用一致 |

## 3.6 基本类型与引用类型 API（FT-029 ~ FT-035）

对应 `FieldInvoker` 公开接口的 `getX` / `setX` 与 `get` / `set` 方法及其 Javadoc。

> **被测层：基础 `FieldInvoker`**。本组验证两条实现路径各自的 `getX` / `setX` 与通用 `get` / `set` 行为；夹具 A 无父类，统一索引与类内局部索引恰好一致，可直接作为基础 invoker 的索引使用（见 0.4.1）。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-029 | 8 种基本类型专用 API 往返一致 | 夹具 A，对 boolean / byte / short / int / long / float / double / char 字段分别用 `setX` 写入、`getX` 读取 | 读取值与写入值一致 | `【公开 API】``getX` / `setX` 签名与返回值约定 |
| FT-030 | Object 路径读写基本类型字段 | 夹具 A，用 `set` / `get` 操作 `intField` | 读写成功（写入自动装箱、读取自动拆箱） | `【公开 API】``get` / `set` 签名 |
| FT-031 | 专用 API 与 Object API 混用同一字段 | 夹具 A，交替使用 `set` / `setInt` 与 `get` / `getInt` 操作 `intField` | 两次读取结果一致 | `【公开 API】`两个入口访问同一索引语义 |
| FT-032 | 全字段批量读写一致性 | 夹具 A，按索引升序写入全部 10 个字段后按同一顺序读取 | 每个字段读回值与写入值一致 | `【本文档约定】` |
| FT-033 | 引用类型字段读写 | 夹具 A，用 `set` / `get` 读写 `stringField` | 读回值与写入值一致，且直接访问底层字段可见 | `【公开 API】``get` / `set` 签名 |
| FT-034 | 引用类型字段设 `null` 后可再写 | 夹具 A，对 `stringField` 先写 `null` 再写新值 | 先读回 `null`，再读回新值 | `【公开 API】``set` 的 Javadoc 声明 value 可为 `null` |
| FT-035 | Integer 引用字段装箱值往返 | 夹具 A，对 `integerField` 写入若干 Integer 值 | 读回值一致且运行时类型为 `Integer` | `【公开 API】``get` 返回 `Object` |

## 3.7 阈值规模、缓存与空结果（FT-039 ~ FT-043，由 `FieldAccessors` 用例文档等价语义覆盖）

对应 `FieldAccessors.of` 公开签名与 Javadoc，以及本文档的阈值规模约定。

> **被测层：`FieldAccessors`（聚合层）**。本组只断言对外行为：`of` 在给定规模下可正常读写、两条实现路径读写结果一致、空结果显示为空 Holder。实现路径如何选择不作为断言目标（见 0.4.1）。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-039 | 字段数不超过阈值的类可正常读写 | 夹具 A（10 字段，≤ 450），`FieldAccessors.of(A)` 取 `intField` 的 getter / setter 索引并读写 | `of` 返回非空 Holder；读写正常，读回写入值 | `【公开 API】``of` 签名 + `【本文档约定】`阈值规模背景 |
| FT-040 | 字段数超过阈值的类可正常读写 | 夹具 I（1000 字段，> 450），`FieldAccessors.of(I)` 取 `field1` 索引并读写 | `of` 返回非空 Holder；读写正常，读回写入值 | `【公开 API】``of` 签名 + `【本文档约定】`阈值规模背景 |
| FT-041 | 两条实现路径读写结果一致 | 夹具 A，两条镜像路径对同一批字段分别写入并读回 | 两条路径读回值完全一致（夹具 A 无父类，各自索引空间与统一索引一致） | `【本文档约定】`两路径等价 |
| FT-042 | 按目标类缓存 | 夹具 A，连续两次 `FieldAccessors.of(A)` | 两次均返回非空 Holder，且索引查询与读写结果一致；不承诺两次返回同一实例 | `【公开 API】``of` 签名 + `【本文档约定】`缓存语义 |
| FT-043 | 无可访问字段时返回空 Holder | 夹具 H，`FieldAccessors.of(H)` | 返回的 Holder `isEmpty()` 为 `true` | `【公开 API】``of` 返回 `Holder<FieldAccessors>` + `【本文档约定】`空结果以 `Holder#isEmpty()` 判定 |

## 3.8 统一索引读写父类字段（FT-049，由 `FieldAccessors` 用例文档等价语义覆盖）

> **被测层：`FieldAccessors`（聚合层）**。本用例以统一索引经聚合层读写父类字段，验证对外索引命中正确字段；不得拆成基础 invoker 的局部索引调用。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-049 | 统一索引读写父类字段命中正确字段 | 夹具 C；取 `protectedField` / `privateField` 的 getter / setter 索引（期望 3 / 6）；用 `getInt(3, child)` / `get(6, child)` 读取；用 `setInt(3, child, 11)` / `set(6, child, "modified")` 写入后再次读取 | 索引分别为 3 / 6；读得 `10` / `"parent-private"`；写入后读得 `11` / `"modified"`，不抛异常，不命中 `parentTransientField` 等相邻父类字段 | `【成员访问范围·字段】`父类 protected / private 可读可写 + `【公开 API】`统一索引契约 |

**用例要素**：被测对象为 `FieldAccessors` 的 `getInt` / `get` / `setInt` / `set` 与按名查索引入口；前置条件为夹具 C 的 8 字段统一索引空间（子类 2 个、父类 6 个）；输入为字段名与统一索引 3 / 6；预期输出如上表；预期副作用为仅目标实例的这两个父类字段发生变化，子类字段及其他父类字段不变；优先级 P0。

---

# 第二部分 · 极端边界情况测试（`EB-xxx`）

覆盖 成员访问范围说明「字段访问范围」**之外**的非法输入与极端条件，验证「被正确拦截 / 处理后状态不被污染」。用例编号 `EB-xxx`，写入两条路径的镜像边界文件。

**分层**：EB-001 ~ EB-047、EB-051 ~ EB-053 与 EB-056 验证基础 `FieldInvoker` 的运行时拦截（越界、类型不符、不可写优先、`null`、极值、访问序列、空访问器、通用入口值类型不兼容）；EB-048 ~ EB-050、EB-054、EB-055 验证 `FieldAccessors` 的聚合层边界（阈值、同名去重、字段名查询、非法统一索引、synthetic 排除后的索引空间）。两层的索引与执行入口不得混用（见 0.4.1）。

## 4.1 非法索引（EB-001 ~ EB-006，两路径一致）

对应 [`../../../README.md`](../../../README.md#字段访问范围)中 `❌` 行的越权访问拦截；父类 `private` 已按成员访问范围说明调整为可访问，不再属于此处的越权场景；异常类型由公开 API Javadoc 与本文档约定共同确定。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-001 | 索引为 -1 | 夹具 A，以 -1 作为索引执行读 / 写（含全部基本类型方法） | 抛 `IllegalArgumentException` | `【公开 API】`Javadoc 索引越界 + `【本文档约定】` |
| EB-002 | 索引等于字段总数（越界） | 夹具 A，以字段总数 10 作为索引执行读 / 写 | 抛 `IllegalArgumentException` | `【公开 API】`Javadoc 索引越界 |
| EB-003 | 索引为最小整型 | 夹具 A，以 `Integer.MIN_VALUE` 作为索引读取 | 抛 `IllegalArgumentException` | `【公开 API】`Javadoc 索引越界 |
| EB-004 | 索引为最大整型 | 夹具 A，以 `Integer.MAX_VALUE` 作为索引读取 | 抛 `IllegalArgumentException` | `【公开 API】`Javadoc 索引越界 |
| EB-005 | 异常类型不是 `IndexOutOfBoundsException` | 夹具 A，触发越界访问并断言异常类型 | 异常为 `IllegalArgumentException`，**不是** `IndexOutOfBoundsException` | `【本文档约定】`统一异常类型 |
| EB-006 | 异常消息可读 | 夹具 A，触发越界访问并捕获异常 | 消息非空且包含索引值（格式 `Invalid field index: <index>`） | `【本文档约定】`异常消息格式 |

## 4.2 特化入口的字段类型不匹配（EB-007 ~ EB-018、EB-056）

> **契约**：特化入口（`getInt` / `setInt` / `getBoolean`…）以「索引对应字段的类型」为前提；字段类型与特化类型不一致时属**非法索引类错误**，统一抛 `IllegalArgumentException`（消息为 `Invalid field index: <index>`）。`【公开 API】`（`getX` / `setX` Javadoc 声明「字段类型不是 X」抛 `IllegalArgumentException`）+ `【本文档约定】`（消息格式）
>
> 写入入口同时命中「字段不可写」与「特化类型不符」时，**不可写优先**：消息为 `Cannot write field at index: <index>`，两条路径一致（`EB-056`）。`【本文档约定】`

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-007 | `getInt` 访问 byte 字段 | 夹具 A，对 `byteField` 索引调用 `getInt` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-008 | `getByte` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getByte` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-009 | `getShort` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getShort` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-010 | `getLong` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getLong` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-011 | `getFloat` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getFloat` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-012 | `getDouble` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getDouble` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-013 | `getBoolean` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getBoolean` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-014 | `getChar` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getChar` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-015 | 专用 API 访问引用类型字段 | 夹具 A，对 `stringField` 索引调用任一 `getX` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-016 | `setInt` 访问非 int 字段 | 夹具 A，对 `byteField` / `stringField` 索引调用 `setInt` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-017 | `setByte` 访问非 byte 字段 | 夹具 A，对 `intField` / `stringField` 索引调用 `setByte` | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-018 | 各基本类型 `setX` 类型不匹配 | 夹具 A，对 `intField` 逐一用 `setShort` / `setLong` / `setFloat` / `setDouble` / `setBoolean` / `setChar` 访问 | 抛 `IllegalArgumentException` | `【公开 API】` |
| EB-056 | 特化入口写入不可写字段且类型不符 | 夹具 E，用 `finalField`（`final int`）的 getter 索引调用 `setLong` | 抛 `IllegalArgumentException`，消息 `Cannot write field at index: <index>`（不可写优先于类型不符），字段值保持 100；两条路径一致 | `【本文档约定】`写入校验顺序（boundary → 不可写 → 特化类型） |

## 4.3 通用入口的值类型不兼容（EB-052 ~ EB-053，两路径一致）

> 通用入口 `set(int, Object, Object)` 不约束字段类型，类型不兼容由 JVM 强制转换失败暴露，预期 `ClassCastException`。`【本文档约定】`

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-052 | 向基本类型字段写入类型不兼容的值 | 夹具 A，对 `intField` 索引调用 `set(index, entity, "not-an-Integer")` | 抛 `ClassCastException` | `【本文档约定】` |
| EB-053 | 向引用类型字段写入类型不兼容的值 | 夹具 A，对 `stringField` 索引调用 `set(index, entity, 123)` | 抛 `ClassCastException` | `【本文档约定】` |

## 4.4 数值与字符极值（EB-019 ~ EB-034）

验证极端取值下读写不丢失精度、不误判特殊值。浮点 NaN / 无穷按判定方法断言，其余按 `Float.compare` / `Double.compare` 语义判等。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-019 | byte 边界 | 夹具 A，对 `byteField` 写入最小值、最大值、0、-1 | 读回值一致 | `【本文档约定】` |
| EB-020 | short 边界 | 夹具 A，对 `shortField` 写入最小值、最大值、0、-1 | 读回值一致 | `【本文档约定】` |
| EB-021 | int 边界 | 夹具 A，对 `intField` 写入最小值、最大值、0、-1 | 读回值一致 | `【本文档约定】` |
| EB-022 | long 边界 | 夹具 A，对 `longField` 写入最小值、最大值、0、-1 | 读回值一致 | `【本文档约定】` |
| EB-023 | float 极值 | 夹具 A，对 `floatField` 写入最小正数与最大有限值 | 读回值一致 | `【本文档约定】` |
| EB-024 | float 正负无穷 | 夹具 A，对 `floatField` 写入正无穷、负无穷 | 读回值判为无穷且符号正确 | `【本文档约定】` |
| EB-025 | float NaN | 夹具 A，对 `floatField` 写入 NaN | 读回值判为 NaN | `【本文档约定】` |
| EB-026 | float 零与负零、最小规格化数 | 夹具 A，对 `floatField` 写入 0.0、-0.0、最小规格化数 | 读回值按 `Float.compare` 语义一致（可区分 -0.0 与 0.0） | `【本文档约定】` |
| EB-027 | double 全量特殊值 | 夹具 A，对 `doubleField` 写入最小/最大值、正负无穷、NaN、正负零、最小规格化数 | NaN / 无穷按判定方法断言，其余按 `Double.compare` 语义一致 | `【本文档约定】` |
| EB-028 | char 边界 | 夹具 A，对 `charField` 写入最小值、最大值、`\u0000` | 读回值一致 | `【本文档约定】` |
| EB-029 | char Unicode | 夹具 A，对 `charField` 写入 `'中'`、`\uFFFF`、`\u1234` | 读回值一致 | `【本文档约定】` |
| EB-030 | boolean 两态 | 夹具 A，对 `booleanField` 写入 true、false | 读回值一致 | `【本文档约定】` |
| EB-031 | String 空串与空白 | 夹具 A，对 `stringField` 写入空串、单空格 | 读回值一致 | `【本文档约定】` |
| EB-032 | String 特殊字符 | 夹具 A，对 `stringField` 写入换行、制表、反斜杠、双引号 | 读回值一致（无转义） | `【本文档约定】` |
| EB-033 | String 中文与字面 null 文本 | 夹具 A，对 `stringField` 写入中文、字符串 `"null"` | 读回值一致（与 `null` 值区分） | `【本文档约定】` |
| EB-034 | Integer 装箱边界 | 夹具 A，对 `integerField` 写入最小值、最大值、0、-1 | 读回值一致且类型为 `Integer` | `【本文档约定】` |

## 4.5 `null` 实例与 `null` 值（EB-035 ~ EB-040，两路径一致）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-035 | 读引用字段时实例为 `null` | 夹具 A，对 `stringField` 以 `null` 实例调用 `get` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-036 | 读基本类型字段时实例为 `null` | 夹具 A，对 `intField` 以 `null` 实例调用 `getInt` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-037 | 写引用字段时实例为 `null` | 夹具 A，对 `stringField` 以 `null` 实例调用 `set` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-038 | 写基本类型字段时实例为 `null` | 夹具 A，对 `intField` 以 `null` 实例调用 `setInt` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-039 | 向基本类型字段写入 `null` 值 | 夹具 A，对 `intField` 索引以通用入口 `set(index, entity, null)` | 抛 `NullPointerException`（拆箱失败） | `【本文档约定】` |
| EB-040 | 向引用字段写入 `null` 值 | 夹具 A，对 `stringField` 写入 `null` | 读回 `null`，不抛异常 | `【公开 API】``set` 的 Javadoc 声明 value 可为 `null`（与 FT-034 的边界侧断言，不重复 FT 的「再写新值」步骤） |

## 4.6 极端访问序列（EB-041 ~ EB-047）

验证高频、顺序、多实例条件下索引空间与状态不串扰。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-041 | 高强度连续读写 | 夹具 A，对 `intField` 连续读写 1000 次 | 每次读回值与当次写入值一致 | `【本文档约定】` |
| EB-042 | 超高强度连续读写 | 夹具 A，对 `intField` 连续读写 10000 次 | 每次读回值与当次写入值一致 | `【本文档约定】` |
| EB-043 | 重复写入相同值 | 夹具 A，对 `intField` 连续写入同一个值 100 次 | 每次读回值一致 | `【本文档约定】` |
| EB-044 | 索引两端反复切换访问 | 夹具 A，交替访问 booleanField（索引 9，描述符 Z）与 stringField（索引 7，描述符 L）各 100 次 | 两字段读回值与各自写入值一致，互不干扰（与 FT-032 的「全字段批量读写」为不同访问模式） | `【本文档约定】` |
| EB-045 | 全字段逆序访问 | 夹具 A，按索引降序写入后按同一顺序读取 | 每字段读回值正确 | `【本文档约定】` |
| EB-046 | 多字段交替访问 | 夹具 A，交替访问 `intField` 与 `stringField` | 两字段互不干扰，读回值正确 | `【本文档约定】` |
| EB-047 | 多实例相互独立 | 夹具 A，同一访问器对两个实例分别写入不同值 | 两实例读回各自的值，互不影响 | `【本文档约定】` |

## 4.7 阈值与索引空间边界（EB-048 ~ EB-051、EB-054、EB-055）

> **被测层：`FieldAccessors`（聚合层）**。`EB-048` / `EB-049` / `EB-050` / `EB-054` / `EB-055` 验证统一索引空间与聚合边界；`EB-051` 验证零字段规模下聚合层与基础层的对外行为（见 0.4.1）。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-048 | 字段数恰好等于阈值 450 | 夹具 J，经 `FieldAccessors.of(J)` 按名取 `field1` / `field225` / `field450` 的索引并读写 | `of` 返回非空 Holder；首、中、末字段读写正确；索引集合恰为 {0..449} | `【本文档约定】`阈值规模背景 + 连续索引 |
| EB-049 | 同名但类型不同的字段 | 夹具 K，`getFieldGetterIndex("dup")` 并读取 | 索引空间中 `dup` 只出现 1 次（保留子类 int 字段），读取得 7；父类 String `dup` 不入索引 | `【成员访问范围·字段】`同名字段当前类优先 + `【本文档约定】`去重口径 |
| EB-050 | 字段名为 `null` / 空串 | 夹具 A，`getFieldGetterIndex(null)`、`getFieldGetterIndex("")` | `null` 抛 `NullPointerException`；空串返回 `-1`，不匹配任何真实字段名 | `【成员访问范围·字段】`（字段名为 `null` 抛 NPE）+ `【本文档约定】`（空串返回 `-1`） |
| EB-051 | 无字段类的聚合层与基础层行为 | 夹具 H，`FieldAccessors.of(H)` 断言 `isEmpty()`；再以索引 0 调用基础访问器读取 | `of` 返回的 Holder `isEmpty()` 为 `true`；基础访问器字段数为 0，任意索引（含 0）抛 `IllegalArgumentException` | `【公开 API】``of` 返回 `Holder` + Javadoc 索引越界 + `【本文档约定】` |
| EB-054 | 聚合层非法统一索引先于读写被拦截 | 夹具 C，`FieldAccessors.of(C)`；分别以 `-1`、`8`（字段总数）执行 `get` / `setInt` | 均抛 `IllegalArgumentException`，消息含 `Invalid field index: -1` / `Invalid field index: 8`；不得抛 `ArrayIndexOutOfBoundsException`；实例字段无变化 | `【公开 API】`Javadoc 索引越界 + `【本文档约定】`公共约定 1 |
| EB-055 | synthetic 排除后索引空间连续无空洞 | 夹具 G，`ByteBeanMemberResolver.resolveFields(InnerEntity.class)` 取字段列表；再经 `FieldAccessors.of(InnerEntity.class)` 以索引 `1` 执行读取 | 字段列表大小为 `1`、唯一字段名为 `x`；索引 `1` 抛 `IllegalArgumentException`（越界），不抛 `ArrayIndexOutOfBoundsException`；编译器生成的 synthetic 字段 `this$0` 不占索引位 | `【成员访问范围·字段】`synthetic 不进入索引 + `【公开 API】``resolveFields` 签名 + `【本文档约定】`索引连续分配 |

**EB-054 用例要素**：被测对象为 `FieldAccessors` 的读写入口；前置条件为夹具 C 的 8 字段索引空间；输入为统一索引 `-1` 与 `8`；预期输出为 `IllegalArgumentException` 且消息含 `Invalid field index: <index>`；预期副作用为无任何字段被写入；优先级 P1。

**EB-055 用例要素**：被测对象为 `ByteBeanMemberResolver.resolveFields` 与 `FieldAccessors` 的读写入口；前置条件为夹具 G 的 `InnerEntity` 含编译器生成的 synthetic 字段 `this$0` 与普通字段 `x`；输入为解析结果列表与越界索引 `1`；预期输出为字段数 `1`、字段 `x`、越界读抛 `IllegalArgumentException`；预期副作用为实例字段无变化；优先级 P1。

---

# 第四部分 · 领域功能测试（`DF-xxx`）

覆盖继承链规则、私有字段访问与两层索引不可混用的机理验证。编号从 `DF-001` 顺延；只验证规则组合、跨实现一致性与机理，不重复 `FT` 的单次读写断言。落地文件：`DF-001` ~ `DF-003` 为 `FieldInheritanceRulesTest`，`DF-004` 为 `FieldPrivateAccessRulesTest`，`DF-005` ~ `DF-008` 为 `PrivateFieldAccessScenarioTest`。

| 用例编号 | 场景 | 被测对象 | 前置条件 | 输入 | 预期 | 依据 | 优先级 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DF-001 | 继承链实例字段进入统一索引空间 | `ByteBeanMemberResolver.resolveFields` 与 `FieldAccessors.getFieldGetterIndex` | 夹具 C：子类 private / public 遮蔽字段，父类 public / protected / 包私有 / private / final / transient / static 字段 | `ChildEntity.class` 及 `childField`、`protectedField`、`defaultField`、`finalField`、`privateField`、`parentTransientField`、`parentStaticField` 名称 | 前六个名称进入解析结果且 getter 索引 ≥ 0；`parentStaticField` 不进入解析结果，getter 索引为 `-1` | `【成员访问范围·字段】`父类各行与 static 不参与 + `【本文档约定】`0.4.1 分层契约 | P0 |
| DF-002 | 子类同名字段替换父类 private 定义 | `ByteBeanMemberResolver.resolveFields` 与 `FieldAccessors` 按名查询 | 夹具 L：父类 private String 与子类 public int 同名 | `ShadowPrivateChildEntity.class` 与 `dupPrivate` 名称 | 同名条目恰为 1 个，声明类为子类、类型为 int；getter / setter 索引均有效且相等，父类 private 定义不进入索引 | `【成员访问范围·字段】`父类 private 行「同名时父类定义被替换」 | P0 |
| DF-003 | 两条基础路径在继承链声明字段上一致 | `FieldByteCodeInvoker` 与 `FieldVarHandleInvoker`，均使用字段声明类 + 局部索引 | 夹具 B / C；子类与父类基础访问器各自独立创建 | 子类 `childField`、父类 `protectedField`、父类 `finalField`；两条路径对同一实例执行相同操作 | 两条路径读写结果一致；父类 final 字段两路径均读得 42 且运行时写入均抛 `IllegalArgumentException` | `【本文档约定】`两路径等价 + `【成员访问范围·字段】`final 行 | P0 |
| DF-004 | 重复创建私有字段访问器后状态一致 | 两个独立创建的 `FieldByteCodeInvoker` 与 `FieldAccessors` 按名查询 | 夹具 D 无父类，统一索引与基础局部索引一致 | `name` / `age` 索引；两个访问器交替写入并读取同一实例 | 任一方写入后另一方读到相同值，不出现各自独立的字段副本 | `【成员访问范围·字段】`当前类 private 可读可写 + `【测试规范】`5.4 过程性场景 | P1 |
| DF-005 | 普通注入类直接读取私有字段被拒绝 | ASM 生成的普通注入类字段读取器 | 夹具 B 的 `privateField` 初值为 `"parent-private"`；读取器与目标类不在同一 nest | 读取器实例与新建 `ParentEntity` 实例 | 读取时抛 `IllegalAccessError`，不返回值 | `【本文档约定】`跨 nest 直接读取私有字段由 JVM 拒绝 | P1 |
| DF-006 | 同 nest 隐藏类可读取私有字段 | 以 `MethodHandles.privateLookupIn` 定义的 NESTMATE 隐藏类读取器 | 夹具 B 的 `privateField` 初值为 `"parent-private"`；已由 ASM 生成读取器字节码 | 隐藏类读取器实例与新建 `ParentEntity` 实例 | 返回 `"parent-private"`，不抛访问异常 | `【本文档约定】`同一 nest 内私有访问由 JVM 允许 | P1 |
| DF-007 | 授权反射作为私有字段读取对照 | `java.lang.reflect.Field#setAccessible` | 夹具 B 的 `privateField` 初值为 `"parent-private"` | `ParentEntity.class.getDeclaredField("privateField")` 与新建实例 | 返回 `"parent-private"`，与 DF-006 对齐，差异仅在授权方式 | `【本文档约定】`授权后可反射读取私有字段 | P2 |
| DF-008 | 统一索引与基础局部索引不得混用 | `FieldAccessors` 统一索引与两个基础 invoker 的局部索引 | 夹具 C：`protectedField` 的统一索引不小于子类基础访问器字段数；该字段在子类声明层局部索引为 `-1` | `protectedField` 的统一索引分别传给 `FieldByteCodeInvoker.of(ChildEntity.class)` 与 `FieldVarHandleInvoker.of(ChildEntity.class)`；再用 `FieldAccessors` 读取同一字段 | 两个基础访问器均抛 `IllegalArgumentException`；统一索引仍可经 `FieldAccessors` 读到初值 10，目标字段未被误写 | `【本文档约定】`0.4.1 分层契约 + `【测试规范】`5.4 机理验证 + `【成员访问范围·字段】`父类 protected | P0 |

---

## 附录 A · 成员访问范围说明「字段访问范围」覆盖对照

| 规则条款（详见 `../../../README.md`） | 对应用例 | 覆盖 |
| :--- | :--- | :--- |
| 字段 · 当前类（public / protected / 包私有 / private） | FT-008 ~ FT-011、DF-001、DF-004 | ✅ |
| 字段 · 父类（public / protected / 包私有） | FT-012 ~ FT-014、FT-023、DF-001、DF-003、DF-008 | ✅ |
| 字段 · 父类 private 与同名替换 | FT-045、FT-046、FT-048（FT-015 ~ FT-017、FT-047 已废弃）、DF-001、DF-002 | ✅ |
| 字段 · final | FT-024 ~ FT-028、DF-001、DF-003、EB-056 | ✅ |
| 字段 · static | FT-020、FT-044、DF-001 | ✅ |
| 字段 · transient | FT-021、FT-044、DF-001 | ✅ |
| 字段 · synthetic | FT-022、EB-055 | ✅ |
| 字段 · 字段名为 `null` | EB-050 | ✅ |
| 【本文档约定】统一索引空间 | FT-001、FT-036 ~ FT-038、FT-041、DF-001、DF-008 | ✅ |
| 【本文档约定】字段按类层级 → 类型描述符 → 字段名排序、连续索引 | FT-036、FT-037、EB-048 | ✅ |
| 【本文档约定】字段分片阈值 450（仅作数据规模背景） | FT-039、FT-040、EB-048 | ✅ |
| 【本文档约定】按目标类缓存 | FT-042 | ✅ |
| 【公开 API】基本类型专用 API / `get` / `set` | FT-029 ~ FT-031、FT-033 | ✅ |

## 附录 B · 本文档约定的行为清单

以下行为**不在成员访问范围说明「字段访问范围」范围内**，由本文档定义，测试以实现符合本文档为准：

| 行为 | 对应用例 | 约定要点 |
| :--- | :--- | :--- |
| 非法索引 / 非法写入的异常类型 | EB-001 ~ EB-006、EB-051、EB-054、FT-026、FT-027 | 统一 `IllegalArgumentException`，不用 `IndexOutOfBoundsException`；越界与特化类型不符消息 `Invalid field index: <index>`，字段不可写消息 `Cannot write field at index: <index>`；聚合层在读写的统一索引边界上直接拦截 |
| 写入校验顺序 | EB-056 | 写入入口依次校验 boundary → 不可写 → 特化类型；不可写与类型不符同时命中时报不可写 |
| 索引查询返回值 | FT-004、EB-050 | 查询不到返回 `-1`；不提供抛异常的严格查询入口，由调用方处理 `-1` |
| 字段名为 `null` 的查询 | EB-050 | 按成员访问范围说明抛 `NullPointerException`；空串仍按查询不到返回 `-1` |
| 写入被拒绝的两层表现 | FT-003、FT-025、FT-026、FT-027 | 第 1 层索引查询返回 `-1`，第 2 层运行时抛 IAE |
| 可读写判定一致性 | FT-041 | 同一字段在所有访问入口上的可读 / 可写判定一致 |
| 父子同名字段（含同名异类型、父类 `private`）保留子类 | FT-018、FT-019、FT-048、EB-049 | 索引空间按**字段名**唯一，子类声明优先，父类同名字段（含 `private`）不入索引 |
| 特化入口字段类型不匹配 | EB-007 ~ EB-018 | 统一抛 `IllegalArgumentException`（非法索引类错误） |
| 通用入口值类型不兼容 | EB-052、EB-053 | `ClassCastException` |
| `null` 实例与 `null` 值 | EB-035 ~ EB-040 | 实例为 `null` 抛 NPE；引用字段值允许 `null`；向基本类型字段写 `null` 抛 NPE |
| 无可访问字段时的返回值 | FT-043、EB-051 | `FieldAccessors.of` 返回空 Holder（`isEmpty()` 为 `true`）；基础访问器字段数为 0，任意索引抛 IAE |
| 极端取值语义 | EB-019 ~ EB-034 | 按 `Float.compare` / `Double.compare` 语义判等 |
| 访问序列与索引稳定性 | FT-032、FT-038、EB-041 ~ EB-047 | 索引稳定；高频 / 逆序 / 多实例访问互不串扰 |
| 两层索引空间不可混用 | FT-008 ~ FT-048 的读写段、FT-049、EB-001 ~ EB-047 / EB-051 ~ EB-053、DF-008 | 外部调用基础 invoker 只接受「字段声明类 + 类内局部索引」；`FieldAccessors` 对外接受统一索引（FT-049）；跨层编号由基础 invoker 抛 `IllegalArgumentException` 拦截 |

## 附录 C · 字段规则变更记录

| 日期 | 规则变更 | 用例影响 |
| :--- | :--- | :--- |
| 2026-12-09 | 编号维护约定补充：测试代码不保留废弃用例 | 0.6 与第一部分引言同步；`FT-005` ~ `FT-007`、`FT-015` ~ `FT-017`、`FT-047` 的占位只在本文档保留，两条镜像测试文件删除对应占位方法与注释 |
| 2026-12-09 | 两条实现路径的不可写写入消息统一为 `Cannot write field at index: <index>`，写入校验顺序固定为 boundary → 不可写 → 特化类型 | `FT-026` / `FT-027` / `FT-028` 预期补消息断言；新增 `EB-056` 覆盖不可写优先于类型不符；4.2 契约段、0.4.1、0.5、附录 B 同步 |
| 2026-12-08 | 用户裁决字段名为 `null` 的索引查询抛 `NullPointerException` | `EB-050` 预期由「`null` 返回 `-1`」改为「`null` 抛 NPE，空串仍返回 `-1`」；0.4 约定 2、0.4.1 边界校验、4.7、附录 A / B / C 同步；两条边界镜像测试改用 `assertThrows(NullPointerException.class)` |
| 2026-12-08 | 补齐字段域领域功能测试并修正夹具 L 初值 | 新增 `DF-001` ~ `DF-008` 与第四部分；业务分析文档新增 `BT-013` ~ `BT-015`；夹具 L 父类同名私有字段初值改为 `"parent-private-dup"`，`FT-048` 改为该初值的字面断言；`0.4` 约定 5 / `0.5` / 第一部分引言 / 3.7 / 3.8 中 `FieldAccessorsTest` 承载说明改为「由 `FieldAccessors` 用例文档等价语义覆盖」，不复用其编号 |
| 2026-12-08 | DF-005 / DF-006 的读取器字节码生成工具由 ByteBuddy 改为 ASM | 用例编号、前置条件中的 nest 关系与预期均不变 |
| 2026-12-07 | 去除对实现代码 / 调用链 / 实现细节 / 现有测试的引用，预期改以成员访问范围说明与公开 API 契约推导 | 用例编号、场景集合与覆盖矩阵不变；0.2 依据分层改为「成员访问范围说明 / 公开 API / 本文档约定」；0.4 / 0.4.1 / 附录 A / 附录 B 同步；FT-026 / FT-027 / FT-039 ~ FT-043 / EB-048 / EB-051 / EB-055 的预期改为对外等价行为断言 |
| 2026-12-07 | 文档修订：依据来源统一为成员访问范围说明与公开 API 契约，补充优先级与副作用约定 | 用例编号与预期不变；0.2 / 0.4 / 附录 C 同步 |
| 2026-12-05 | `../../../README.md`「字段访问范围」取消 synthetic 字段访问（规则正文见 README.md） | `FT-022` 编号保留、预期由「可读且 final 不可写」反转为「getter / setter 索引均 `-1`」；新增 `EB-055` 验证排除后索引空间连续、越界索引被拦截；夹具 G 用途从「验证 synthetic 可读」改为「验证 synthetic 排除」；0.2 / 0.4 / 0.4.1 / 0.5 / 3.4 / 4.7 / 附录 A 同步 |
| 2026-12-04 | `../../../README.md`「字段访问范围」明确父类 `private` 与同名替换口径（规则正文见 README.md） | `FT-015` ~ `FT-017` 废弃并保留占位；新增 `FT-045` ~ `FT-048`，分别覆盖父类 `private` 读、写、严格查询与同名替换；`FT-048` 同时覆盖 getter / setter 与写入归属 |
| 2026-12-05 | 规则来源迁移：字段规则正文只保留在 `../../../README.md`，本文件删除重复规则表与总纲，改为条款引用 | 用例编号与预期不变；0.1 / 0.2 / 一 / 3.2 ~ 3.4 / 附录 A / 附录 B 的标注与措辞同步调整 |
| 2026-12-04 | 父类 `private` 不再属于越权 / 不可访问场景 | `4.1` 非法索引说明同步调整，不再把父类 `private` 列为越权访问 |
| 2026-12-04 | 明确区分基础 `FieldInvoker` 与 `FieldAccessors`：基础层只访问当前类声明字段并使用类内局部索引，聚合层对外提供统一索引 | 新增 `0.4.1` 分层契约；`0.5` 映射表增加「被测层 / 执行入口」列；`3.1` / `3.3` / `3.6` / `3.7` / `4` / `4.7` 增加执行入口说明；`FT-039` ~ `FT-043` 的工厂入口统一为 `FieldAccessors`；索引不可混用约定登记进附录 B |
| 2026-12-04 | 索引分配改为三级原则：类层级（子类字段永远在前）→ 类型描述符 → 字段名 | `0.4` 索引分配约定重写；夹具 A / C 索引分配表按新规则重算；`FT-036` 预期索引顺序更新 |
| 2026-12-04 | 统一索引可经 `FieldAccessors` 直接读写父类字段 | 新增 `FT-049` 覆盖父类字段经统一索引读写；新增 `EB-054` 覆盖聚合层非法索引在读写前抛 `IllegalArgumentException` |
| 2026-12-04 | 移除 `FieldAccessors` 的严格查询入口，查询失败统一返回 `-1` | `FT-005` ~ `FT-007`、`FT-047` 废弃并保留占位（父类 `private` 索引覆盖由 `FT-045` / `FT-046` 承担）；`EB-050` 去除严格查询断言；`0.4` 约定 2、`0.4.1` 分层契约、`3.1` 查询契约、附录 B 同步调整 |

## 附录 D · 业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| ORM 实体属性回填（private / protected / 包私有 / public 字段） | FT-008 ~ FT-014、FT-023 | 全部实例字段可读写；基础 invoker 只持有声明类局部索引 |
| 配置绑定与 DTO 转换忽略 static / synthetic、拒绝写 final | FT-020 ~ FT-022、EB-055 | static / synthetic 不进索引；final 只读拦截 |
| 实体继承与同名字段遮蔽 | FT-018、FT-019、FT-045 ~ FT-049 | 子类同名字段替换父类；父类字段经聚合层统一索引访问 |
| 大实体降级与缓存重建 | FT-039 ~ FT-043、EB-048、EB-054 | 阈值两侧对外读写等价；缓存不承诺同一实例但语义不变 |

### 业务测试点映射（BT → 用例）

依据 `FieldInvoker业务测试分析文档.md`，逐条映射 BT 测试点到本文档用例。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 当前类各可见性字段读写 | FT-008 ~ FT-011 | 公开/受保护/包内/私有字段读写 |
| BT-002 父类各可见性字段读写 | FT-012 ~ FT-014、FT-023、FT-045、FT-046、FT-049 | 父类各权限字段及统一索引读写 |
| BT-003 同名字段当前类优先 | FT-018、FT-019、FT-048 | 子类替换父类同名字段 |
| BT-004 只读字段 | FT-024 ~ FT-028 | final 读取有效、写被拒 |
| BT-005 属于类型本身的字段不参与 | FT-020、FT-044 | static 字段不进索引 |
| BT-006 编译器生成字段不参与 | FT-022、EB-055 | synthetic 排除、索引连续 |
| BT-007 临时字段 | FT-021、FT-044 | transient 按普通字段处理 |
| BT-008 基础类型专用入口类型匹配 | FT-029 ~ FT-035、EB-007 ~ EB-018、EB-052、EB-053 | 特化 API 类型一致与不符 |
| BT-009 通用入口读写与类型兜底 | FT-030、FT-031、FT-033 ~ FT-035、EB-052、EB-053 | 通用读写与类型不符兜底 |
| BT-010 非法位置编号拦截 | EB-001 ~ EB-006、EB-054 | 负数/越界/极值统一拦截 |
| BT-011 空实例与空取值 | EB-035 ~ EB-040 | 实例为空、取值为空 |
| BT-012 密集重复读写状态一致 | EB-041 ~ EB-047 | 连续/交替/多实例读写 |
| BT-013 继承链字段收录与同名替换 | DF-001、DF-002、DF-003、DF-008 | 继承链层级、同名唯一性、两路径一致与分层编号 |
| BT-014 私有字段可用性与重复访问一致性 | DF-003、DF-004、DF-005、DF-006、DF-007 | 私有字段跨实现、重复入口与访问授权对照 |
| BT-015 两层位置编号不得混用 | DF-008、EB-050 | 跨层编号被拦截；名称为空抛 NPE、空串返回 -1 |

`BT-001 ~ BT-015` 均有对应用例，无覆盖缺口。
