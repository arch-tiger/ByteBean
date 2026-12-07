# ConstructorInvoker 测试用例

> 本文档是 `ConstructorInvoker` / `ConstructorAccessors` 构造器实例化的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 测试代码的类名、包路径、拆分方式以 `../../测试规范.md` 为准； **代码中的用例、预期与编号以本文档为准**。
> 本文档只承载 **镜像测试**两类：完整功能测试（`FT-xxx`）与极端边界测试（`EB-xxx`）；
> 领域功能测试（`DF-xxx`）与 JMH 性能测试（`PF-xxx`）按需另立文档。本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

本文档以 [`../规范/操作规则.md`](../规范/操作规则.md#构造器操作规则)「构造器操作规则」**表格的每一行**为起点：表格中标记 `✅` 的行由完整功能测试验证其「可索引 / 可创建」成立，标记 `❌` 的行由完整功能测试验证其「不参与 / 被拒绝」规则成立；非法索引、`null`、参数数量 / 类型不符、极端取值、类级硬约束等**表格之外**的冲击则由极端边界测试验证拦截行为。

操作规则文档未规定的机制（异常类型、构造器查询返回值、参数匹配口径、索引分配顺序、拆装箱口径、varargs / synthetic 口径、阈值回退形式）一律在本文档中显式约定，并标注为 `【本文档约定】`，不冒充操作规则契约。

### 0.2 依据分层与标注

| 标注 | 含义 | 范围 |
| :--- | :--- | :--- |
| `【操作规则·构造器】` | [`操作规则.md`](../规范/操作规则.md#构造器操作规则)「构造器操作规则」表格中的行 | 共 6 行有效规则；属访问契约，实现不得偏离 |
| `【设计规范】` | `core/规范/` 下领域设计规范中的实现设计约定 | 索引机制、策略选择（构造器阈值 20）、缓存机制、回退策略；不是操作规则正文，README 仅作架构背景、不作为规则依据 |
| `【本文档约定】` | 本文档定义的测试契约 | 操作规则文档与领域设计规范均未约束的具体行为，测试以实现符合本文档为准 |

> 构造器操作规则正文只保留在 [`操作规则.md`](../规范/操作规则.md#构造器操作规则)，本文件不复述规则，只按条款映射到用例。

### 0.3 完整功能测试 vs 极端边界测试

| 维度 | 完整功能测试 `FT-xxx` | 极端边界测试 `EB-xxx` |
| :--- | :--- | :--- |
| 回答的问题 | 操作规则是否成立 | 非法 / 极端输入是否被正确拦截 |
| 输入 | 合法参数类型列表、合法索引、正常取值 | 非法索引、不存在的构造器、参数数量 / 类型不符、`null`、极值、阈值两侧 |
| 预期 | 索引 / 实例化结果 / 缓存符合规则 | 抛约定异常或安全处理，且状态不被污染 |
| 主要依据 | `【操作规则·构造器】` + `【设计规范】`（含表格中 `❌` 行的「不参与 / 被拒绝」结论） | `【本文档约定】`（规则表格之外的非法输入拦截形式） |
| 承载文件 | `XxxTest` | `XxxBoundaryTest` |

**拆分铁律**：同一行为不在两类中重复断言。`FT` 断言「规则是否成立」（例如父类构造器查询返回 `-1` 只在 FT-016 断言），`EB` 断言「边界是否被拦截」（例如非法索引抛异常只在 EB-001 ~ EB-006 断言）。

### 0.4 公共约定

1. 构造器索引是 ByteBean 定义的成员下标（非 JVM 反射 `Constructor[]` 数组下标）；构造器排序规则为**先按参数数量升序，再按构造器描述符**，因此**无参构造器固定为索引 0**。`【设计规范】`索引机制 + `【本文档约定】`排序
2. **构造器不继承**：所有构造器均来自目标类自身声明（`getDeclaredConstructors`），父类构造器一律不参与，不存在跨类路由；索引空间即目标类的声明类局部索引。`【操作规则·构造器】`父类行
3. 构造器查询不到（参数类型列表不匹配，或构造器因 `abstract` / `enum` 类级硬约束而不可用时）时，`getConstructorIndex(...)` 返回 `-1`（对应 `ExceptionCode.INVALID_INDEX`）；不提供抛异常的「严格查询」入口，由调用方自行处理 `-1`。`【本文档约定】`（操作规则文档只规定「不参与」，未规定返回形式）
4. **查询匹配口径**：构造器查询必须**精确匹配参数类型列表**（含参数顺序，`Arrays.equals` 语义），不做多态兼容或自动拓宽；`int` 与 `Integer` 视为不同类型，各占独立索引。`【本文档约定】`（操作规则文档只说「按数组类型整体匹配」，未规定拆装箱对查询的影响）
5. 非法索引与非法调用统一抛 `IllegalArgumentException`（ **不是** `IndexOutOfBoundsException`），消息形如 `Invalid constructor index: <index>`。`【本文档约定】`（操作规则文档未规定异常类型；与 `../../设计规范.md` §1.2「三条运行时校验统一抛 `IllegalArgumentException`」同源语义）
6. **两条实现路径**：字节码路径（`ConstructorByteCodeInvoker`）与 MethodHandle 路径（`ConstructorHandleInvoker`），二者共享同一份声明类索引空间（目标类构造器不涉及父子路由），调用结果必须一致。**镜像测试直接调用基础实现类，不受工厂阈值限制**；`ConstructorAccessors` 层的策略选择、缓存与回退由 `FT-025 ~ FT-028` 覆盖。`【设计规范】`策略选择
7. **自动拆装箱**：构造器基本类型参数可传对应包装类型的值（自动拆箱），引用类型参数可传 `null`；该转换由字节码层 `MessagePrefixes.unboxOrCast` 与 Handle 层 `asSpreader` 承担。`【操作规则·构造器】`全部权限 + `【本文档约定】`自动拆装箱
8. **类级硬约束的拒绝时机**：`abstract` 类与 `enum` 在 **解析阶段即被拒绝**——`ByteBeanMemberResolver.resolveConstructors` 对两者抛 `IllegalArgumentException`，`ConstructorAccessors.of` 原样传播该异常。本结论与 `ByteBeanMemberResolver测试用例.md` 的 `EB-003` / `EB-004` 同源，本条只验证 `of` 对异常的透明传播。`【操作规则·构造器】`硬约束两行
9. **varargs / synthetic 口径**：varargs 构造器（如 `String...`）按**数组类型整体匹配**（即 `String[]`），不展开为多个参数；synthetic 构造器（如非静态内部类编译器生成、首参为外部实例 `this$0` 的构造器）不进入索引，查询返回 `-1`，也不参与实例化。`【操作规则·构造器】`varargs / synthetic 两行
10. **阈值回退**：构造器阈值 20——目标类构造器数量 `> 20` 时字节码生成标记失败，`ConstructorAccessors.of` 自动回退 MethodHandle 路径。`【设计规范】`自动回退
11. 本文档所有用例默认**单线程**执行；并发场景归领域功能测试（`DF`）。
12. 本文档用例优先级按类别固定：`FT` 主流程与规则验证为 P0；`EB` 边界、异常与极值输入为 P1；聚合层策略、缓存与回退用例为 P1。优先级由用例编号所属类别确定，不逐行重复。
13. 本文档用例的预期副作用按行为类别固定：查询与只读调用无副作用；实例化用例仅创建并返回新实例，改变实例自身字段，不改索引空间、缓存键或其他实例；策略、缓存与回退用例除断言返回值外，还需断言其明确写出的缓存/路径状态。未单独写明副作用的用例即不适用上述实例化类别。

### 0.5 用例归属与文件映射

| 类型 | 编号 | 承载测试文件 | 被测层 / 执行入口 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| 完整功能测试 | `FT-001` ~ `FT-016`、`FT-019` ~ `FT-024` | `invoker/constructor/ConstructorByteCodeInvokerTest`、`invoker/constructor/ConstructorHandleInvokerTest` | 查询用例经 `ConstructorAccessors`；调用行为经各自基础 invoker，索引即声明类局部索引 | 镜像测试，同一条用例在两文件各写一次、编号相同；两文件共用抽象测试基类承载用例方法 |
| 完整功能测试 | `FT-017` ~ `FT-018`、`FT-025` ~ `FT-028` | `ConstructorAccessorsTest`（位于 `core` 包） | 仅 `ConstructorAccessors` | 类级硬约束拒绝、策略选择 / 回退 / 缓存 / 聚合层查询，不写入两条路径的镜像文件 |
| 极端边界测试 | `EB-001` ~ `EB-028` | `invoker/constructor/ConstructorByteCodeInvokerBoundaryTest`、`invoker/constructor/ConstructorHandleInvokerBoundaryTest` | 边界经各自基础 invoker，索引取声明类局部索引 | 同上；两文件共用抽象边界测试基类 |
| 极端边界测试 | `EB-029` ~ `EB-034` | `ConstructorAccessorsTest` | 仅 `ConstructorAccessors` | 聚合层查询边界与类级参数边界，不写入镜像文件 |

> 说明：`invoker/constructor/` 下现有的 `ConstructorInvokerTest`（混合层测试）与 `scenario/ConstructorInvokerScenarioTest` 属于历史产物；按 `../../测试规范.md` 的镜像拆分要求，本域测试将由上表文件承载（含共用的抽象基类），`ConstructorInvokerTest` 的重复职责在落地时移除或在附录 C 登记。

### 0.6 编号维护约定

- 用例编号一经登记**不再变更、不复用**；新增用例在所属分组末尾顺延（如 `FT-029`、`EB-035`）。
- 编号写入测试方法 Javadoc，与本文档逐条对照。
- 删除或废弃的编号保留占位并标注「已废弃」，不得直接抹除；变更原因与替代编号登记在附录 C。

---

## 一、操作规则文档「构造器操作规则」 → 用例覆盖矩阵

每一行操作规则都能在本文档中找到对应的 `FT` 用例；规则正文见 [`../规范/操作规则.md`](../规范/操作规则.md#构造器操作规则)，`EB` 用例负责验证规则边界之外的非法输入拦截。

| 操作规则条款（详见规则文档） | 期望 | 完整功能测试（规则成立） | 极端边界测试（关联） |
| :--- | :--- | :--- | :--- |
| 当前类 · 全部权限 | 正常收录 | FT-006 ~ FT-009 | —（运行时无授权见附录 B） |
| 当前类 · varargs | 按数组整体匹配 | FT-010、FT-011 | EB-014（数组参数与 null 数组） |
| 当前类 · synthetic | 排除在索引之外，查询返回 -1 | FT-012 | EB-018（查询 synthetic 构造器不进入索引） |
| 硬约束 · abstract | 解析阶段抛 IAE | FT-017 | EB-033（`of` 传播类级异常） |
| 硬约束 · enum | 解析阶段抛 IAE | FT-018 | EB-033 |
| 父类 · 任意权限 | 查询返回 -1 | FT-016 | —（由 FT 的 -1 断言覆盖） |

> `—` 表示该规则行没有独立的极端边界用例：表格只给出「不参与 / 可索引」的规则结论，其边界由 FT 中的 `-1` 或实例化成功断言验证；`EB` 只覆盖表格之外的非法输入（非法索引、参数数量 / 类型不符、`null`、极值、阈值等）。

---

## 二、测试夹具

夹具按 `../../测试规范.md` 放在 `...core.fixtures.constructor` 包，声明为 `public`，命名 `XxxEntity`（不得以 `Test` 开头或结尾），**禁止内联在测试类中**。

| 夹具 | 状态 | 描述 | 主要用途 |
| :--- | :--- | :--- | :--- |
| **A** `TestConstructorEntity` | 已存在 | 当前类包含：无参构造器、9 个单参构造器（`int` / `long` / `float` / `double` / `boolean` / `byte` / `short` / `char` / `String` / `Integer`）、6 个多参构造器（2 参 ×3、3 参、4 参、8 参），各参数写入同名字段并提供 getter | 基础调用、查询契约、自动拆装箱、参数数量 0~8、EB-001 ~ EB-028 极值 |
| **B** `ConstructorVisibilityEntity` | 待新增 | 当前类声明 4 个参数互异的构造器，权限分别为 `public` / `protected` / 包私有（`default`）/ `private`，各自写入标记字段 | FT-006 ~ FT-009 全部权限规则 |
| **C** `ConstructorParentEntity` / `ConstructorChildEntity` | 待新增 | 父类声明多个全权限构造器；子类另声明自己的构造器（与父类参数列表可重名） | FT-016 构造器不继承、父类构造器不入索引 |
| **D** `ConstructorVarargsEntity` | 待新增 | 含 varargs 构造器 `(String...)` 与 `(int, String...)` | FT-010、FT-011 varargs 口径 |
| **E** `ConstructorOuterEntity` / `ConstructorInnerEntity`（非静态内部类） | 待新增（可参照 `fixtures/field/OuterEntity`） | 非静态内部类的合成构造器首参为外部实例 `this$0`，属 synthetic 构造器 | FT-012、EB-018 synthetic 排除口径 |
| **F** `ConstructorOverThresholdEntity` | 待新增 | 声明 21 个参数类型互异的单参构造器，构造器数量 > 阈值 20 | FT-028 阈值回退 |
| **G** `Constructor100Entity` | 已存在 | 单个接收 100 个 `int` 参数的构造器 | FT-023 大规模参数、PF-003 基准共用 |
| **H** `ResolverPrivateConstructorOnlyEntity` | 已存在 | 仅声明 1 个 `private` 无参构造器 | FT-009 private 构造器可创建 |
| **I** `ResolverAbstractEntity` / `ResolverEnumFixture` | 已存在 | `abstract` 类 / `enum` 类型 | FT-017、FT-018 类级硬约束 |

---

# 第一部分 · 完整功能测试（`FT-xxx`）

覆盖 操作规则文档「构造器操作规则」的全部 6 行有效规则，以及正常 API 路径、查询契约、索引分配、拆装箱、阈值策略与缓存。用例编号 `FT-xxx`；`FT-001 ~ FT-016`、`FT-019 ~ FT-024` 写入两条路径的镜像文件，`FT-017 ~ FT-018`、`FT-025 ~ FT-028` 写入 `ConstructorAccessorsTest`。

## 3.1 查询契约与索引分配（FT-001 ~ FT-005）

> **被测层：`ConstructorAccessors`（聚合层）**。本组只验证按参数类型查索引的契约与索引空间稳定性，不区分两条实现路径。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-001 | 查询无参构造器返回索引 0 | 夹具 A，`getConstructorIndex()`（空参数数组） | 返回 `0`（无参构造器按参数数量升序固定排最前） | `【本文档约定】`公共约定 1 |
| FT-002 | 查询存在的多参构造器返回有效索引 | 夹具 A，取 `getConstructorIndex(int.class, long.class)` | 返回 ≥ 0 的有效索引 | `【设计规范】`索引机制 |
| FT-003 | 参数类型顺序参与精确匹配 | 夹具 A，`getConstructorIndex(long.class, int.class)`（与 `(int, long)` 顺序颠倒） | 返回 `-1`（参数顺序必须完全一致） | `【本文档约定】`公共约定 4 |
| FT-004 | 不同参数列表各自占用独立索引 | 夹具 A，分别取 `()`、`(int)`、`(long)`、`(String)`、`(int, long)`、`(int, String)` 的索引 | 各返回 ≥ 0 且两两互不相同的索引 | `【本文档约定】`公共约定 1、4 |
| FT-005 | 查询不存在的参数类型返回 -1 | 夹具 A，`getConstructorIndex(Runnable.class)` | 返回 `-1`，不抛异常 | `【本文档约定】`公共约定 3 |

## 3.2 当前类全部权限构造器（FT-006 ~ FT-009）

对应 [`../规范/操作规则.md`](../规范/操作规则.md#构造器操作规则)「当前类 · 全部权限」行，规则正文见规则文档。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-006 | `public` 构造器可索引可创建 | 夹具 B，取 `public` 构造器索引并 `newInstance` | 返回有效索引；实例化成功，标记字段为传入值 | `【操作规则·构造器】`当前类全部权限 |
| FT-007 | `protected` 构造器可索引可创建 | 夹具 B，取 `protected` 构造器索引并 `newInstance` | 同上 | `【操作规则·构造器】`当前类全部权限 |
| FT-008 | 包私有（`default`）构造器可索引可创建 | 夹具 B，取包私有构造器索引并 `newInstance` | 同上 | `【操作规则·构造器】`当前类全部权限 |
| FT-009 | `private` 构造器可索引可创建 | 夹具 B / 夹具 H（仅 `private` 无参构造器），取 `private` 构造器索引并 `newInstance` | 返回 ≥ 0 的有效索引；实例化成功（字节码路径以 nestmate 隐藏类访问 `private` 构造器） | `【操作规则·构造器】`当前类全部权限 |

## 3.3 varargs 与 synthetic 构造器（FT-010 ~ FT-012）

对应 [`../规范/操作规则.md`](../规范/操作规则.md#构造器操作规则)「当前类 · varargs」「当前类 · synthetic」两行，规则正文见规则文档。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-010 | varargs 构造器按数组类型整体匹配 | 夹具 D，`getConstructorIndex(String[].class)`（而非 `String.class`） | 返回 ≥ 0 的有效索引；不展开为多个 `String` 参数 | `【操作规则·构造器】`当前类 varargs |
| FT-011 | varargs 构造器传入数组实例创建成功 | 夹具 D，取 varargs 索引并 `newInstance(index, new String[]{"a","b"})` | 实例化成功，构造器接收到长度为 2 的数组 | `【操作规则·构造器】`当前类 varargs |
| FT-012 | 非静态内部类 synthetic 构造器不进入索引 | 夹具 E，查询内部类首参为外层类型的构造器索引 | 返回 `-1`；该构造器不进入索引、不参与实例化 | `【操作规则·构造器】`synthetic 硬约束排除 |

## 3.4 无参构造器与 `newInstance()`（FT-013 ~ FT-015）

对应 `ConstructorInvoker.newInstance()` 的契约：调用索引 0。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-013 | 无参构造器位于索引 0 | 夹具 A，取 `()` 的索引 | 返回 `0` | `【本文档约定】`公共约定 1 |
| FT-014 | `newInstance()` 调用索引 0 构造器 | 夹具 A，直接调用无参 `newInstance()` | 返回目标类实例，字段为默认值，无异常 | `【设计规范】`快速上手 + `ConstructorInvoker.newInstance()` 契约 |
| FT-015 | 无无参构造器时 `newInstance()` 调用首个构造器 | 夹具 D（无无参构造器），调用无参 `newInstance()` | 调用索引 0（参数最少的构造器）；若该构造器需要参数，调用失败抛运行时异常 | `ConstructorInvoker.newInstance()` Javadoc 契约 |

## 3.5 构造器不继承（FT-016）

对应 [`../规范/操作规则.md`](../规范/操作规则.md#构造器操作规则)「父类 · 任意权限」行，规则正文见规则文档。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-016 | 父类构造器不进索引 | 夹具 C，在子类上查询父类独有的构造器参数类型列表 | 返回 `-1`；索引空间只含子类自身声明的构造器 | `【操作规则·构造器】`父类行 |

## 3.6 类级硬约束拒绝（FT-017 ~ FT-018，归属 `ConstructorAccessorsTest`）

对应 [`../规范/操作规则.md`](../规范/操作规则.md#构造器操作规则)「硬约束排除」两行。结论与 `ByteBeanMemberResolver测试用例.md` 的 `EB-003` / `EB-004` 同源，本组只验证 `ConstructorAccessors.of` 对异常的透明传播。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-017 | `abstract` 类构造器不可用 | 夹具 I，`ConstructorAccessors.of(ResolverAbstractEntity.class)` | 抛 `IllegalArgumentException`；不返回访问器、不产生半初始化状态 | `【操作规则·构造器】`硬约束 abstract |
| FT-018 | `enum` 构造器不可用 | 夹具 I，`ConstructorAccessors.of(ResolverEnumFixture.class)` | 抛 `IllegalArgumentException` | `【操作规则·构造器】`硬约束 enum |

## 3.7 自动拆装箱与参数传递（FT-019 ~ FT-022）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-019 | 基本类型参数自动拆箱 | 夹具 A，向 `(int)` / `(long)` / `(double)` / `(boolean)` 等构造器传入对应包装类型（`Integer` / `Long` / `Double` / `Boolean`） | 实例化成功，字段为拆箱后的值 | `【操作规则·构造器】`全部权限 + `【本文档约定】`公共约定 7 |
| FT-020 | 引用类型参数正常传递 | 夹具 A，向 `(String)` / `(Integer)` 构造器传入字符串与整型 | 实例化成功，字段与传入值相等 | `【操作规则·构造器】`全部权限 |
| FT-021 | 单参构造器全基本类型覆盖 | 夹具 A，对 9 个单参构造器逐一 `newInstance` 并读取对应 getter | 每个构造器均实例化成功，字段值与传入值一致 | `【设计规范】`快速上手 |
| FT-022 | 多参构造器组合传递 | 夹具 A，调用 3 参（`int, long, double`）、4 参、8 参（全基本类型）构造器 | 实例化成功，全部字段值与传入值一致 | `【设计规范】`快速上手 |

## 3.8 参数规模（FT-023 ~ FT-024）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-023 | 100 参数构造器实例化 | 夹具 G（`Constructor100Entity`），`newInstance(index, 1..100)` | 实例化成功，`sum` 字段等于 5050（1+…+100） | `【本文档约定】`大参数规模可用 |
| FT-024 | 超过阈值构造器数量下调用仍成功 | 夹具 F（21 个构造器，> 阈值 20），逐一对若干构造器 `newInstance` | 均实例化成功（底层已回退 MethodHandle，但对外行为一致） | `【设计规范】`自动回退 |

## 3.9 策略选择与缓存（FT-025 ~ FT-028，归属 `ConstructorAccessorsTest`）

> **被测层：`ConstructorAccessors`（聚合层）**。本组验证策略选择、回退与缓存，不写入两条路径的镜像文件。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-025 | 工厂按目标类缓存 | 夹具 A，连续两次 `ConstructorAccessors.of(TestConstructorEntity.class)` | 两次均返回非 null 实例，且索引查询与实例化结果一致；不要求 `==` 为 true（弱值缓存可能重建） | `【设计规范】`缓存机制 |
| FT-026 | 两条策略路径结果一致 | 夹具 A，分别用 `ConstructorByteCodeInvoker` 与 `ConstructorHandleInvoker` 实例化同一批构造器 | 构造出的实例字段完全一致 | `【设计规范】`统一索引空间 |
| FT-027 | 构造器数未超阈值时优先字节码 | 夹具 A（构造器数 ≤ 20），`ConstructorAccessors.of(A)` 后底层 invoker 为 `ConstructorByteCodeInvoker` | 字节码路径被选中 | `【设计规范】`策略选择 |
| FT-028 | 构造器数超阈值时回退 MethodHandle | 夹具 F（21 个构造器，> 20），`ConstructorAccessors.of(F)` 后底层 invoker 为 `ConstructorHandleInvoker` | 回退成功、调用正常 | `【设计规范】`自动回退（构造器阈值 20） |

---

# 第二部分 · 极端边界情况测试（`EB-xxx`）

覆盖 操作规则文档「构造器操作规则」**之外**的非法输入与极端条件，验证「被正确拦截 / 处理后状态不被污染」。用例编号 `EB-xxx`：`EB-001 ~ EB-028` 写入两条路径的镜像边界文件；`EB-029 ~ EB-034` 属于聚合层，写入 `ConstructorAccessorsTest`。

## 4.1 非法索引（EB-001 ~ EB-006）

> **契约**：非法索引统一抛 `IllegalArgumentException`，消息含索引值；不得抛 `IndexOutOfBoundsException`。`【本文档约定】`公共约定 5。两条路径现已统一为该形态；历史偏离及修复记录见附录 B。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-001 | 索引为 -1 | 夹具 A，`newInstance(-1)` | 抛 `IllegalArgumentException` | `【本文档约定】`非法索引 |
| EB-002 | 索引等于构造器总数（越界） | 夹具 A，以构造器总数作为索引调用 `newInstance` | 抛 `IllegalArgumentException` | `【本文档约定】`非法索引 |
| EB-003 | 索引为最小整型 | 夹具 A，`newInstance(Integer.MIN_VALUE)` | 抛 `IllegalArgumentException` | `【本文档约定】`极端索引值 |
| EB-004 | 索引为最大整型 | 夹具 A，`newInstance(Integer.MAX_VALUE)` | 抛 `IllegalArgumentException` | `【本文档约定】`极端索引值 |
| EB-005 | 异常类型不是 `IndexOutOfBoundsException` | 夹具 A，触发越界调用并断言异常类型 | 异常为 `IllegalArgumentException`，**不是** `IndexOutOfBoundsException` | `【本文档约定】`统一异常类型 |
| EB-006 | 异常消息可读 | 夹具 A，触发越界调用并捕获异常 | 消息非空且形如 `Invalid constructor index: <index>`，包含索引值 | `【本文档约定】`公共约定 5 |

## 4.2 参数数量与类型不匹配（EB-007 ~ EB-014）

> **契约**：`ConstructorInvoker` 不做参数类型前置校验；参数数量 / 类型不匹配由 JVM 强制转换失败暴露（引用类型不兼容抛 `ClassCastException`，参数数量不符抛 `IllegalArgumentException`，基本类型拆箱遇 `null` 抛 `NullPointerException`）。`【本文档约定】`

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-007 | 向 `int` 参数传 `String` | 夹具 A，`newInstance((int) 索引, "abc")` | 抛异常（类型不匹配，通常为 `ClassCastException`） | `【本文档约定】` |
| EB-008 | 向 `int` 参数传 `long` | 夹具 A，`newInstance((int) 索引, 100L)` | 抛异常（不会自动拓宽） | `【本文档约定】`不做类型拓宽 |
| EB-009 | 参数数量不足 | 夹具 A，`newInstance((int, long) 索引, 10)`（少传一个） | 抛异常（参数数量不符） | `【本文档约定】` |
| EB-010 | 参数数量过多 | 夹具 A，`newInstance((int) 索引, 10, 20)`（多传一个） | 抛异常（参数数量不符） | `【本文档约定】` |
| EB-011 | 向引用类型参数传不兼容类型 | 夹具 A，`newInstance((String) 索引, 123)` | 抛 `ClassCastException` | `【本文档约定】` |
| EB-012 | 向 `Integer` 参数传 `String` | 夹具 A，`newInstance((Integer) 索引, "abc")` | 抛 `ClassCastException` | `【本文档约定】` |
| EB-013 | 包装类型与基本类型构造器各自独立 | 夹具 A，分别用 `int.class`、`Integer.class` 查询单参构造器索引 | 两者均返回有效索引且互不相等；`Integer.class` 不命中 `(int)` 构造器 | `【本文档约定】`公共约定 4 |
| EB-014 | 参数数组为 `null` | 夹具 A，对**无参**构造器执行 `newInstance(0, (Object[]) null)`；对**有参**构造器执行 `newInstance(idx, (Object[]) null)` | 无参构造器调用成功（不读取 `args`）；有参构造器读取 `null` 数组元素时抛 `NullPointerException` | `【本文档约定】` |

## 4.3 `null` 值与 synthetic 边界（EB-015 ~ EB-018）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-015 | 基本类型参数传 `null` | 夹具 A，`newInstance((int) 索引, new Object[]{null})` | 抛 `NullPointerException`（拆箱失败） | `【本文档约定】` |
| EB-016 | 引用类型 `String` 参数传 `null` | 夹具 A，`newInstance((String) 索引, (String) null)` | 实例化成功，目标字段为 `null` | `【本文档约定】`引用类型参数允许 `null` |
| EB-017 | 引用类型 `Integer` 参数传 `null` | 夹具 A，`newInstance((Integer) 索引, (Integer) null)` | 实例化成功，目标字段为 `null` | `【本文档约定】` |
| EB-018 | 查询 synthetic 构造器不进入索引 | 夹具 E，按首参为外部实例类型的参数列表查询索引 | 返回 `-1`，不抛异常；无构造器实例产生 | `【操作规则·构造器】`synthetic 硬约束排除 |

## 4.4 数值与字符极值（EB-019 ~ EB-028）

验证极端取值下构造参数传递不丢失精度、不误判特殊值。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-019 | `int` 参数极值 | 夹具 A，向 `(int)` 构造器传入 `Integer.MIN_VALUE` / `Integer.MAX_VALUE` / `0` / `-1` / `1` | 字段值与传入值精确一致 | `【本文档约定】` |
| EB-020 | `long` 参数极值 | 夹具 A，向 `(long)` 构造器传入 `Long.MIN_VALUE` / `Long.MAX_VALUE` | 字段值与传入值一致 | 同上 |
| EB-021 | `float` 全量特殊值 | 夹具 A，向 `(float)` 构造器传入 `MIN_VALUE` / `MAX_VALUE` / `POSITIVE_INFINITY` / `NEGATIVE_INFINITY` / `NaN` / `0.0f` / `-0.0f` | 字段值与传入值按 `Float.compare` 语义一致（含 `-0.0` 与 `0.0` 可区分、`NaN` 判等） | `【本文档约定】` |
| EB-022 | `double` 全量特殊值 | 夹具 A，向 `(double)` 构造器传入同 float 的全部特殊值 | 字段值按 `Double.compare` 语义一致 | 同上 |
| EB-023 | `boolean` 两态 | 夹具 A，向 `(boolean)` 构造器传入 `true` / `false` | 字段值与传入值一致 | 同上 |
| EB-024 | `byte` 边界 | 夹具 A，向 `(byte)` 构造器传入 `Byte.MIN_VALUE` / `Byte.MAX_VALUE` / `(byte) 0` / `(byte) -1` | 字段值与传入值一致 | 同上 |
| EB-025 | `short` 边界 | 夹具 A，向 `(short)` 构造器传入 `Short.MIN_VALUE` / `Short.MAX_VALUE` | 字段值与传入值一致 | 同上 |
| EB-026 | `char` 边界与 Unicode | 夹具 A，向 `(char)` 构造器传入 `Character.MIN_VALUE` / `Character.MAX_VALUE` / `'\u0000'` / `'中'` / `'\uFFFF'` | 字段值与传入值一致 | 同上 |
| EB-027 | `String` 特殊值传递 | 夹具 A，向 `(String)` 构造器传入空串、空白、换行、制表、反斜杠、双引号、中文字面 `"null"` | 字段值与传入值完全一致（无转义、与 `null` 值区分） | 同上 |
| EB-028 | 多参构造器极值组合 | 夹具 A，向 8 参（全基本类型）构造器一次性传入各类型极值组合 | 8 个字段值与传入值全部精确一致 | 同上 |

## 4.5 聚合层查询与类级边界（EB-029 ~ EB-034，归属 `ConstructorAccessorsTest`）

> **被测层：`ConstructorAccessors`（聚合层）**。本组验证查询入口、类级参数与异常传播边界，不写入两条路径的镜像边界文件。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-029 | `getConstructorIndex` 参数类型数组为 `null` | 夹具 A，`getConstructorIndex((Class<?>[]) null)` | 返回 `-1`（`Arrays.equals` 对 `null` 与真实数组不相等），不抛 `NullPointerException` | `【本文档约定】`公共约定 3、4 |
| EB-030 | 空参数数组匹配无参构造器 | 夹具 A，`getConstructorIndex(new Class<?>[0])` | 返回 `0`（等价于无参构造器查询） | `【本文档约定】`公共约定 1 |
| EB-031 | `getConstructorIndex(Constructor)` 传入 `null` | 夹具 A，`getConstructorIndex((Constructor<?>) null)` | 抛 `NullPointerException`（内部访问 `constructor.getParameterTypes()`） | `【本文档约定】` |
| EB-032 | 查询类型为 `primitive` 与包装类型不等价 | 夹具 G（仅含 100 个 `int` 参数的构造器）与夹具 A，分别执行 `getConstructorIndex(Integer.class)` | 夹具 G 返回 `-1`（无 `(Integer)` 构造器）；夹具 A 返回 `(Integer)` 构造器索引且不等于 `(int)` 索引 | `【本文档约定】`公共约定 4 |
| EB-033 | `of` 传播类级硬约束异常 | 夹具 I，`ConstructorAccessors.of(abstract / enum 目标类)` | 抛 `IllegalArgumentException`，异常类型与消息与 `ByteBeanMemberResolver` 一致 | `【操作规则·构造器】`硬约束 + 公共约定 8 |
| EB-034 | `of` 参数类为 `null` / 不支持类型 | `ConstructorAccessors.of(null)`；`of(int.class)` / `of(String[].class)` | `null` 抛 `NullPointerException`；`primitive` / 数组抛 `IllegalArgumentException` | `【本文档约定】`类级参数快速失败 |

---

## 附录 A · 操作规则文档「构造器操作规则」覆盖对照

| 规则条款（详见 `../规范/操作规则.md` 与 README 架构章节） | 对应用例 | 覆盖 |
| :--- | :--- | :--- |
| 构造器 · 当前类 public | FT-006 | ✅ |
| 构造器 · 当前类 protected | FT-007 | ✅ |
| 构造器 · 当前类包私有 | FT-008 | ✅ |
| 构造器 · 当前类 private | FT-009 | ✅ |
| 构造器 · varargs | FT-010、FT-011 | ✅ |
| 构造器 · synthetic | FT-012 | ✅（查询返回 `-1`） |
| 构造器 · 硬约束 abstract | FT-017 | ✅ |
| 构造器 · 硬约束 enum | FT-018 | ✅ |
| 构造器 · 父类 | FT-016 | ✅ |
| 设计规范：索引机制（无参索引 0） | FT-001、FT-013 | ✅ |
| 设计规范：自动拆装箱 | FT-019 | ✅ |
| 设计规范：按目标类缓存 | FT-025 | ✅ |
| 设计规范：构造器阈值 20 与回退 | FT-028 | ✅ |

## 附录 B · 本文档约定的行为清单

以下行为**不在操作规则文档「构造器操作规则」范围内**，由本文档定义，测试以实现符合本文档为准：

| 行为 | 对应用例 | 约定要点 |
| :--- | :--- | :--- |
| 索引分配顺序 | FT-001、FT-013（实现细节，间接覆盖） | 按参数数量升序、再按构造器描述符；无参构造器固定索引 0 |
| 构造器查询返回值 | FT-005、EB-029、EB-031、EB-032 | 查询不到返回 `-1`（`ExceptionCode.INVALID_INDEX`）；不做类型拓宽，`int` ≠ `Integer`；`null` 数组返回 `-1` |
| 非法索引的异常类型与消息 | EB-001 ~ EB-006、EB-033 | 统一 `IllegalArgumentException`，不用 `IndexOutOfBoundsException`；消息形如 `Invalid constructor index: <index>` |
| **已知差异（已修复）** | EB-005、EB-006 | 历史差异：MethodHandle 路径曾由 `constructorHandles[index]` 越界抛 `ArrayIndexOutOfBoundsException` 并包装为 `RuntimeException`。**已修复**：`ConstructorHandleInvoker.newInstance` 入口新增索引边界校验，统一抛 `IllegalArgumentException("Invalid constructor index: <n>")`；前缀集中到 `MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX`，两条路径异常类型与消息一致，镜像边界测试断言已收紧为约定形态 |
| 参数数量 / 类型不匹配 | EB-007 ~ EB-014 | 引用类型不兼容抛 `ClassCastException`；数量不符抛异常；基本类型拆箱遇 `null` 抛 `NullPointerException`；引用类型参数允许 `null` |
| 自动拆装箱口径 | FT-019 | 基本类型参数可传对应包装类型；查询匹配仍按声明的基本类型 |
| varargs / synthetic 口径 | FT-010 ~ FT-012、EB-018 | varargs 按数组整体匹配、不展开；synthetic 构造器不进索引，查询返回 `-1` |
| 阈值回退 | FT-024、FT-028 | 构造器数量 `> 20` 时不生成字节码，回退 MethodHandle，对外行为一致 |
| 类级硬约束的拒绝时机与异常 | FT-017、FT-018、EB-033、EB-034 | `abstract` / `enum` 在解析阶段抛 `IllegalArgumentException`；`null` 抛 `NullPointerException`；`primitive` / 数组抛 `IllegalArgumentException`（与 `ByteBeanMemberResolver测试用例.md` 同源，此处只验证 `of` 的传播） |
| 无授权 / 模块未开放时的调用失败 | （未单列用例） | [`../规范/操作规则.md`](../规范/操作规则.md#构造器操作规则)备注：运行时模块未开放或无反射授权时调用抛 `InaccessibleObjectException`；该场景依赖运行期模块配置，暂不设镜像用例，如需覆盖归领域功能测试 |
| 空构造器类 `of` 返回 `null` | （未单列用例） | `ConstructorAccessors.of` 对 `resolveConstructors` 返回空列表的目标类返回 `null`；受支持的目标类至少含 1 个构造器，该分支为防御性约定，实际难构造，如需覆盖归边界用例并按契约推导预期 |

### 契约偏离修复登记（2026-12-04 镜像测试落地）

> 以下记录只追溯镜像测试落地时发现并已修复的契约偏离，不作为用例预期来源；用例预期始终以操作规则、公共约定与本文档明确约定为准。
> 历史条目曾按文档契约断言并在对应路径失败，用于暴露实现与契约的差距（依据测试规范「文档与代码冲突时以文档为准，先修代码」）；
> 主代码对齐契约后，对应用例转绿，测试断言不变；已修复的条目以 ~~删除线~~ 与「（已修复）」标记，保留原文以便追溯缺陷与修复方式。

| 历史契约偏离 | 对应用例 | 偏离行为、修复口径与当前状态 |
| :--- | :--- | :--- |
| ~~Handle 路径对非 public 构造器整体构建失败~~（已修复） | FT-006 ~ FT-009 | 历史差异：`ConstructorHandleInvoker.of` 以本类 Lookup 逐个 `unreflectConstructor`，目标类存在 protected / 包私有 / private 构造器时在构建阶段即抛 `RuntimeException(IllegalAccessException)`。**已修复**：改用 `MethodHandles.privateLookupIn(targetClass, LOOKUP)` 取得目标类私有访问权限后再反射；约束：目标类所在包需对调用方模块开放（classpath/unnamed module 下成立）。FT-006 ~ FT-009 已全绿 |
| ~~Handle 路径 varargs 构造器为平铺收集语义~~（已修复） | FT-011 | 历史差异：`unreflectConstructor` 对 varargs 构造器产出 varargs collector 语义 handle，实测把 args 元素序列当作 varargs 元素平铺收集，传数组实例时抛 `ClassCastException`（Cannot cast String[] to String）。**已修复**：`of` 中对 `constructor.isVarArgs()` 的 handle 先 `asFixedArity()` 固化成普通单参数 handle 再 `asSpreader`，collector 语义被消除、`invoke(args)` 按数组整体匹配；该处理只在构建期执行一次，不增加每次调用开销（实测 `invoke` 4.3 ns/call vs `invokeWithArguments` 56.8 ns/call）。FT-011 已绿 |
| ~~字节码路径无参入口硬编码 `()V`~~（已修复） | FT-015 | 历史差异：目标类无无参构造器时，`ConstructorP0ByteCode` 生成的 `newInstance()` 仍调用 `<init>()V`，抛 `NoSuchMethodError`。**已修复**：`ConstructorP0ByteCode` 接收构造器列表，生成期检查索引 0 构造器参数个数；非 0 时生成与 JDK 原生反射一致的 `IllegalArgumentException("wrong number of arguments: 0 expected: N")`。实测消息：`wrong number of arguments: 0 expected: 1`。FT-015 已绿 |
| ~~字节码路径静默忽略多余参数~~（已修复） | EB-010 | 历史差异：向 `(int)` 构造器多传参数时，字节码 case 分支只读取所需元素，静默忽略多余参数并实例化成功。**已修复**：`ConstructorByteCode` 每个有参 case 分支在加载参数前校验 `args.length`，不符时抛与 JDK 原生反射一致的 `IllegalArgumentException("wrong number of arguments: N expected: M")`；无参构造器跳过校验（EB-014 契约：不读取 args）。实测消息：`wrong number of arguments: 2 expected: 1`。EB-010 已绿 |
| ~~Handle 路径无参 handle 不接受 args 数组~~（已修复） | EB-014 | 历史差异：无参构造器 handle 被 `asType(()Object)` 固化为零参签名，`newInstance(0, (Object[]) null)` 抛 `RuntimeException(WrongMethodTypeException)`。**已修复**：`newInstance(int, Object...)` 先经索引取到 `constructorParameterTypes[index]`，参数数组为空时直接调用无参 `newInstance()`（`invokeExact()`），不读取 args；该判断基于目标索引自身的参数元数据，语义正确（无参构造器按排序约定固定在索引 0）。EB-014 已绿 |
| ~~非法索引异常形态~~（已修复，见上文「已知差异」行） | EB-001 ~ EB-006 | 两条路径现均按公共约定 5 断言 `IllegalArgumentException("Invalid constructor index: n")`；Handle 路径镜像测试断言已收紧，不再使用实测形态口径 |
| ~~夹具 A 含 `(Integer)` 构造器与「返回 -1」预期矛盾~~（已修订） | EB-013、EB-032 | 历史问题：`getConstructorIndex(Integer.class)` 按 `Arrays.equals` 精确匹配命中夹具 A 的 `(Integer)` 构造器，原「返回 -1」预期在本夹具上不可达。修订口径：EB-013 在夹具 A 上断言 `(int)` 与 `(Integer)` 索引不同；EB-032 用不含 `(Integer)` 构造器的夹具 G 断言查询返回 `-1`。两条用例现均按公共约定 4 的契约推导，不再保留待修订状态 |
| FT-011 调用写法约束 | FT-011 | `newInstance(int, Object...)` 自身为 varargs 方法，测试传数组实例须显式包装为 `new Object[]{array}`，否则数组被语言规则当作 args 数组吞并（字节码路径抛 CCE）。已在用例注释中说明，非实现差异 |

## 附录 C · 构造器规则变更记录

| 日期 | 规则变更 | 用例影响 |
| :--- | :--- | :--- |
| 2026-12-07 | 文档修订：依据来源从 README 迁移到领域设计规范，补充优先级与副作用约定；修正 synthetic 构造器与操作规则的冲突；修订 EB-013 / EB-032 夹具矛盾并删除“基于实现逻辑/以实测为准”表述 | 用例编号不变；FT-012 / EB-013 / EB-018 / EB-032 预期按契约修正；0.2 / 0.4 / 附录 B / 附录 C 同步 |
| 2026-12-04 | 初始版本，依据 `../规范/操作规则.md`「构造器操作规则」6 条有效行与构造器领域对外契约推导 | 新增 FT-001 ~ FT-028、EB-001 ~ EB-034；登记 MethodHandle 路径非法索引异常类型差异（附录 B） |
| 2026-12-05 | 规则来源迁移：构造器规则正文只保留在 `../规范/操作规则.md`，本文件删除重复规则表与总纲，改为条款引用 | 用例编号与预期不变；0.1 / 0.2 / 一 / 3.2 ~ 3.6 / 附录 A / 附录 B 的标注与措辞同步调整 |
| 2026-12-04 | 镜像测试落地：新增共用抽象基类 `AbstractConstructorInvokerTest` / `AbstractConstructorInvokerBoundaryTest` 与四个镜像文件（`ConstructorByteCodeInvokerTest` / `ConstructorHandleInvokerTest` / `ConstructorByteCodeInvokerBoundaryTest` / `ConstructorHandleInvokerBoundaryTest`），重写 `ConstructorAccessorsTest`；按第 0.5 节说明移除历史混合层测试 `ConstructorInvokerTest`（其职责由上述文件全部承载，无编号废弃）；新增夹具 B / C / D / E / F | 无编号变更；契约偏离修复记录按附录 B「契约偏离修复登记」小节逐条登记（FT-006 ~ FT-009、FT-011、FT-015、EB-010、EB-014 曾按文档契约断言以暴露实现缺陷；EB-013 / EB-032 的夹具矛盾点已修订） |

## 附录 D · 业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| DI 容器按参数类型实例化 Bean | FT-003 ~ FT-005、FT-019 ~ FT-022 | 参数类型精确匹配、拆装箱、无参入口 |
| 私有 / 包私有构造器用于工厂方法 | FT-006 ~ FT-009 | 全部权限构造器可创建 |
| varargs 构造器配置 | FT-010、FT-011 | varargs 按数组整体匹配 |
| 非静态内部类与 synthetic 构造器 | FT-012、EB-018 | synthetic 构造器不进索引、不参与实例化 |
| 2026-12-04 | 主代码修复同步：① `MessagePrefixes` 新增 `INVALID_CONSTRUCTOR_INDEX_PREFIX` 常量并替换内联字面量，`ConstructorAccessors` / `ConstructorHandleInvoker` 非法索引消息统一引用；② `ConstructorHandleInvoker.of` 改用 `privateLookupIn` 支持非 public 构造器；③ `ConstructorHandleInvoker.newInstance` 增加索引校验与无参构造器零参调用分支；④ `ConstructorHandleInvoker.of` 对 varargs 构造器 handle 先 `asFixedArity()` 再 `asSpreader`，`newInstance` 统一使用 `invoke(args)`（删除 `invokeWithArguments` 与数组特殊分支）；⑤ `MessagePrefixes` 新增 `throwIAEForArgumentCount`，`ConstructorP0ByteCode` 生成期检查无参构造器、`ConstructorByteCode` 有参 case 校验 `args.length`，参数不符均抛与 JDK 原生反射同格式的 `IllegalArgumentException` | 无编号变更、无用例预期调整；附录 B 登记的六项历史差异全部标记为已修复；FT-001 ~ FT-028、EB-001 ~ EB-034 **全部 508 个测试通过（0 失败、0 错误）**。EB-013 / EB-032 的夹具矛盾点已修订 |
