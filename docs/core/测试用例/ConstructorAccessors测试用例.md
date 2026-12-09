# ConstructorAccessors 测试用例

> 本文档是 `ConstructorAccessors` 聚合层测试的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `ConstructorAccessorsTest` 与 `ConstructorAccessorsBoundaryTest`。
> 本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 [`../../../README.md`](../../../README.md)「构造器访问范围」，以及 `ConstructorAccessors` 的**公开 API 签名与 Javadoc**。预期只从上述两类对外契约推导，不参考任何实现代码、调用链或实现细节。

### 0.2 聚合层职责

`ConstructorAccessors` 是构造器调用的**聚合层**，对调用方呈现为单个 `ConstructorInvoker`；核心职责：

| 职责 | 依据 |
| :--- | :--- |
| 解析目标类的全部可访问构造器，分配索引（构造器不继承，无父子路由） | `../../../README.md`「构造器访问范围」 |
| 提供 `getConstructorIndex(Class...)` 与 `getConstructorIndex(Constructor)` 两种查询入口 | 公开 API 签名 |
| 提供按目标类获取访问器的入口，并对同一目标类复用其聚合结果 | `【本文档约定】`缓存语义 |
| 类级硬约束：abstract / enum 类抛出 `IllegalArgumentException`，不返回访问器 | `../../../README.md`「不入索引」 |

> 聚合层内部的策略选择属实现细节，不作为用例预期或断言目标；相关用例只断言对外可见的实例化行为。

### 0.3 与 FieldAccessors / MethodAccessors 的结构差异

- **无继承链路由**：构造器不继承，聚合层索引 = 目标类声明类局部索引，**无需声明类路由层**，
  整个目标类共享一个基础调用入口。
- **硬约束前置**：abstract / enum 类构造器不可用，聚合层 `of()` 对其抛 `IllegalArgumentException`，
  不返回半初始化状态。

### 0.4 公共约定

1. 构造器索引查询入参为 `null` 时抛 `NullPointerException`；查询失败（参数类型不匹配）时返回 `-1`，**不抛异常**。`【成员访问范围·构造器】`
2. 统一索引非法（负数或越界）时，`newInstance(int, Object...)` 抛 `IllegalArgumentException`，
   消息形如 `Invalid constructor index: <index>`。`【本文档约定】`
3. `newInstance()`（无参入口）固定调用索引 0 的构造器（通常为无参构造器，否则调用首个构造器、缺参则失败），**不做索引校验**。`【公开API】`
4. `of(null)` 抛 `NullPointerException`；`of(int.class)`、`of(String[].class)` 抛 `IllegalArgumentException`。
5. `getConstructorIndex(Class...)` 的 `paramTypes` 数组为 `null` 时抛 `NullPointerException`。`【成员访问范围·构造器】`
6. `getConstructorIndex(Constructor)` 传 `null` 时抛 `NullPointerException`。`【本文档约定】`
7. primitive 与包装类型不互相匹配（`int.class` 与 `Integer.class` 查不到对方）。
8. 空参数类型数组（`new Class<?>[0]`）等价于无参构造器查询。
9. 本文档所有用例默认**单线程**执行；并发归领域功能测试。
10. 本文档每条用例均标注优先级；`FT` 主流程与规则验证为 P0，`EB` 边界、异常与极值输入为 P1。
11. 本文档用例的预期副作用按行为类别固定：查询与只读调用无副作用；实例化用例仅创建并返回新实例，改变实例自身字段，不改索引空间、缓存状态或其他实例；缓存用例除断言返回值外，还需断言其明确写出的缓存状态。未单独写明副作用的用例即不适用上述类别。

---

## 一、完整功能测试（FT-xxx）

### FT-001：of() 对含可访问构造器的类返回非空

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `TestConstructorEntity` 声明多个构造器 |
| 操作步骤 | 调用 `ConstructorAccessors.of(TestConstructorEntity.class)` |
| 预期输出 | 返回非空 `Holder`（`isEmpty()` 为 false），其中含 `ConstructorAccessors` 实例 |
| 优先级 | P0 |

### FT-002：of() 按目标类缓存

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 操作步骤 | 连续两次 `ConstructorAccessors.of(TestConstructorEntity.class)` |
| 预期输出 | 两次均返回非空 `Holder`，且索引查询与实例化结果一致；不要求 `assertSame`（不承诺返回同一实例） |
| 依据 | `【本文档约定】`缓存语义 |
| 优先级 | P0 |

### FT-003：getConstructorIndex(Class...) 精确匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 前置条件 | 夹具 `TestConstructorEntity` 含 `(int)` 构造器 |
| 操作步骤 | 调用 `getConstructorIndex(int.class)` |
| 预期输出 | 返回 ≥ 0 的索引；后续 `newInstance(index, 42)` 实例字段正确 |
| 优先级 | P0 |

### FT-004：getConstructorIndex(Constructor) 通过反射 Constructor 查索引

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Constructor)` |
| 操作步骤 | `Constructor<?> ctor = TestConstructorEntity.class.getDeclaredConstructor(int.class)` → `accessors.getConstructorIndex(ctor)` |
| 预期输出 | 返回 ≥ 0 的索引，与 `getConstructorIndex(int.class)` 结果相同 |
| 优先级 | P0 |

### FT-005：统一索引调用单参 / 多参 / 无参构造器实例化

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.newInstance(int, Object...)` + `newInstance()` |
| 前置条件 | 夹具 `TestConstructorEntity` 含 `(int)`、`(int, long)`、`(String)`、无参构造器 |
| 操作步骤 | 分别经索引调用 → 断言实例字段 |
| 预期输出 | 各构造器实例字段正确（值匹配传入参数） |
| 优先级 | P0 |

### FT-006：构造器数未超评分阈值背景规模时 of() 可正常实例化

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `TestConstructorEntity` 构造器数 ≤ 评分阈值背景规模 |
| 操作步骤 | 调用 `ConstructorAccessors.of(TestConstructorEntity.class)` 并经其 `newInstance` 实例化若干构造器 |
| 预期输出 | `of` 返回非空 `Holder`；实例化成功；不论底层选用哪条实现路径，对外行为一致 |
| 依据 | `【本文档约定】`评分阈值背景（0.12） |
| 优先级 | P1 |

### FT-007：构造器数超评分阈值背景规模时 of() 可正常实例化

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `ConstructorOverThresholdEntity` 构造器数 > 评分阈值背景规模 |
| 操作步骤 | 调用 `ConstructorAccessors.of(ConstructorOverThresholdEntity.class)` 并经其 `newInstance` 实例化若干构造器 |
| 预期输出 | `of` 返回非空 `Holder`；调用正常，对外行为一致 |
| 依据 | `【本文档约定】`评分阈值背景（0.12） |
| 优先级 | P0 |

### FT-008：两条实现路径实例化同一批构造器，实例字段一致

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors` 所承载的两条实现路径 |
| 前置条件 | 夹具 `TestConstructorEntity` |
| 操作步骤 | 对同一批构造器分别经两条实现路径调用，对比实例字段 |
| 预期输出 | 字段值完全一致 |
| 依据 | `【本文档约定】`统一索引空间 |
| 优先级 | P0 |

### FT-009：abstract 类 of() 抛 IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 操作步骤 | 调用 `ConstructorAccessors.of(ResolverAbstractEntity.class)` |
| 预期输出 | 抛 `IllegalArgumentException` |
| 依据 | `../../../README.md`「不入索引 · abstract 类构造器」 |
| 优先级 | P0 |

### FT-010：enum 类 of() 抛 IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 操作步骤 | 调用 `ConstructorAccessors.of(ResolverEnumFixture.class)` |
| 预期输出 | 抛 `IllegalArgumentException` |
| 依据 | `../../../README.md`「不入索引 · enum 构造器」 |
| 优先级 | P0 |

### FT-011：当前类各权限构造器均可查询并实例化

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` + 统一索引 `newInstance` |
| 前置条件 | 夹具 `ConstructorVisibilityEntity`，声明 public / protected / 包私有 / private 四种可见性构造器 |
| 操作步骤 | 按各构造器参数类型分别查索引 → 经统一索引实例化 |
| 预期输出 | 四种可见性构造器均返回有效索引并成功创建实例；实例字段由所选构造器逻辑决定 |
| 依据 | `../../../README.md`「当前类全部权限收录、可创建」 |
| 优先级 | P0 |

### FT-012：可变参数构造器按数组整体匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` + 统一索引 `newInstance` |
| 前置条件 | 夹具 `ConstructorVarargsEntity`，含 `String...` 构造器 |
| 操作步骤 | 按 `String[].class` 查询索引 → 传入字符串数组实例化 → 另按展开后的多个 `String.class` 查询 |
| 预期输出 | 数组类型查询命中有效索引并成功创建实例，可变参数内容正确；按展开的多个类型查询返回 `-1` |
| 依据 | `../../../README.md`「varargs 按数组类型整体匹配」 |
| 优先级 | P0 |

### FT-013：参数自动拆装箱

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors` 统一索引 `newInstance` |
| 前置条件 | 夹具 `TestConstructorEntity`，含基础类型参数与包装类型参数构造器 |
| 操作步骤 | 向基础类型参数构造器传对应包装类型取值 → 向包装类型参数构造器传基础类型取值 |
| 预期输出 | 两种方向均成功创建实例，字段值与传入值一致 |
| 依据 | `../../../README.md`「全部权限可创建」+ 对外行为契约「自动拆装箱」 |
| 优先级 | P0 |

### FT-014：编译器生成构造器不参与

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` + `getConstructorIndex(Class...)` |
| 前置条件 | 夹具 `ConstructorOuterEntity` / `ConstructorInnerEntity`（非静态内部类，其构造器首参为外部实例，按不入索引规则全部排除，目标类索引空间为空） |
| 操作步骤 | 取得目标类访问器；按编译器生成构造器的参数类型列表查询索引（空索引空间按查询落空计） |
| 预期输出 | `of` 返回空 `Holder`（`isEmpty()` 为 true）；查询返回 `-1`，不抛异常；该构造器不进入聚合清单 |
| 依据 | `../../../README.md`「synthetic 构造器排除」；`【本文档约定】`空 Holder 与查询落空口径 |
| 优先级 | P1 |

### FT-015：父类构造器不参与

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 前置条件 | 夹具 `ConstructorParentEntity` / `ConstructorChildEntity`，父类声明多个构造器 |
| 操作步骤 | 对子类访问器按父类构造器的参数类型列表查询索引 |
| 预期输出 | 返回 `-1`；子类清单只含当前类声明的构造器 |
| 依据 | `../../../README.md`「构造器不继承，父类构造器不参与」 |
| 优先级 | P0 |

### FT-016：getConstructorIndex(Constructor) 按构造器对象精确匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Constructor)` |
| 前置条件 | 夹具 `TestConstructorEntity` 与 `ConstructorVisibilityEntity` 均声明单参 `int` 构造器 |
| 操作步骤 | 分别以两个类的 `int` 构造器对象查询 `TestConstructorEntity` 的访问器 |
| 预期输出 | 目标类自身构造器返回 ≥ 0 且等于 `getConstructorIndex(int.class)`；外部类构造器返回 `-1` |
| 依据 | `../../../README.md`「按反射构造器精确匹配」；BT-013 |
| 优先级 | P0 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：统一索引负数 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.newInstance(int, Object...)` |
| 操作步骤 | 调用 `newInstance(-1)` |
| 预期输出 | 抛 `IllegalArgumentException`，消息含索引值 `-1` |
| 依据 | 公共约定 2 |
| 优先级 | P0 |

### EB-002：统一索引越界 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.newInstance(int, Object...)` |
| 操作步骤 | 调用 `newInstance(9999)` |
| 预期输出 | 抛 `IllegalArgumentException` |
| 依据 | 公共约定 2 |
| 优先级 | P0 |

### EB-003：getConstructorIndex(Class...) 参数类型数组为 null 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 操作步骤 | 调用 `getConstructorIndex((Class<?>[]) null)` |
| 预期输出 | 抛 `NullPointerException` |
| 依据 | 公共约定 5 |
| 优先级 | P1 |

### EB-004：getConstructorIndex(Constructor) 传 null 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Constructor)` |
| 操作步骤 | 调用 `getConstructorIndex((Constructor<?>) null)` |
| 预期输出 | 抛 NPE |
| 依据 | 公共约定 6 |
| 优先级 | P1 |

### EB-005：of(null) / of(int.class) / of(String[].class) 抛异常

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 操作步骤 | 依次传入 null / int.class / String[].class |
| 预期输出 | null 抛 NPE；primitive / 数组抛 IllegalArgumentException |
| 依据 | 公共约定 4 |
| 优先级 | P0 |

### EB-006：primitive 与包装类型查询不互相匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 前置条件 | 夹具不含 `(Integer)` 构造器时验证 |
| 操作步骤 | 分别调用 `getConstructorIndex(int.class)` 与 `getConstructorIndex(Integer.class)` |
| 预期输出 | `int.class` 命中索引 ≥ 0；`Integer.class` 返回 `-1` |
| 依据 | 公共约定 7 |
| 优先级 | P1 |

### EB-007：空参数类型数组等价于无参构造器查询

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 操作步骤 | 调用 `getConstructorIndex(new Class<?>[0])` |
| 预期输出 | 返回无参构造器的索引（通常为 0） |
| 依据 | 公共约定 8 |
| 优先级 | P1 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `ConstructorAccessorsTest` | `bytebean-core/src/test/java/.../core/ConstructorAccessorsTest.java` | FT-001 ~ FT-016 |
| `ConstructorAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-007 |

夹具归属：全部复用 `bytebean-core/src/test/java/.../fixtures/constructor/` 与 `fixtures/resolver/` 现有实体，**不新建夹具**。

---

## 附录：与 ConstructorInvoker测试用例.md 的关系

本文档承载**聚合层自身职责**（工厂、缓存、索引查询、边界、类级硬约束）。
基础构造器调用入口的完整功能测试与极端边界测试
（参数类型兼容、返回类型分支等）由 `ConstructorInvoker测试用例.md` 承载，
两者互不重叠。

## 附录：业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 按参数类型或反射 Constructor 查找构造器 | FT-003、FT-004、FT-016、EB-006、EB-007 | 精确匹配；primitive 与包装类型不互通 |
| 容器重复获取访问器与规模差异 | FT-002、FT-006 ~ FT-008 | 缓存重建不改变语义；评分阈值规模下对外行为一致 |
| 配置校验 abstract / enum 类 | FT-009、FT-010 | 类级硬约束拒绝，不进入索引 |

### 业务测试点映射（BT → 用例）

依据 `ConstructorAccessors业务测试分析文档.md`，逐条映射 BT 测试点到本文档用例。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 按目标类型取得访问器并创建 | FT-001、FT-005 | 取得访问器、查询编号、创建闭环 |
| BT-002 当前类各权限构造器进入清单 | FT-011 | 四种可见性均可查询并创建 |
| BT-003 按参数类型列表精确查询 | FT-003、FT-004、EB-006、EB-007 | 精确匹配与空参数数组 |
| BT-004 可变参数构造器整体匹配 | FT-012 | 数组类型整体匹配、不展开 |
| BT-005 参数自动拆装箱 | FT-013 | 基础与包装类型双向传值 |
| BT-006 不可实例化与枚举类型拒绝 | FT-009、FT-010 | 类级硬约束拒绝 |
| BT-007 编译器生成构造器不参与 | FT-014 | synthetic 构造器查询返回 -1 |
| BT-008 父类构造器查询落空 | FT-015 | 构造器不继承 |
| BT-009 无参构造器查询与创建 | FT-005、EB-007 | 无参入口 |
| BT-010 同一目标类型访问器复用 | FT-002 | 缓存语义 |
| BT-011 非法位置编号与参数不符 | EB-001 ~ EB-004、EB-006、EB-007 | 索引负数/越界、null 参数数组、空参数数组 |
| BT-012 不支持的目标类型 | EB-005 | null / 基础类型 / 数组 |
| BT-013 按构造器对象本身精确查询位置 | FT-016、EB-004 | 反射对象查询与按参数类型查询一致；声明类不同则落空 |

`BT-001 ~ BT-013` 均有对应用例，无覆盖缺口。

## 附录：变更记录

| 日期 | 变更 | 用例影响 |
| :--- | :--- | :--- |
| 2026-12-09 | 新增 FT-016，覆盖按反射构造器对象精确查询索引 | 新增 FT-016；归属表与 BT 映射同步 |
| 2026-12-09 | 同步 README 分组改名：构造器规则中的「硬约束排除」分组现名「不入索引」 | 0.2 职责表、FT-009、FT-010、FT-014 的条款引用措辞同步；用例编号与预期不变 |
| 2026-12-08 | 对齐索引查询 null 入参契约：参数类型数组为 null 抛 NPE | EB-003、BT 映射同步 |
| 2026-12-08 | 对齐非静态内部类构造器全部排除后的对外结果 | FT-014 前置条件与预期同步为空 Holder / 查询落空 `-1` |
| 2026-12-07 | 按业务测试分析文档补齐覆盖缺口：全权限、varargs、拆装箱、synthetic 排除、父类构造器不参与 | 新增 FT-011 ~ FT-015；归属表与附录映射同步 |
| 2026-12-07 | 去除对实现代码 / 调用链 / 实现细节 / 现有测试的引用，预期改以成员访问范围说明与公开 API 契约推导；依据来源收敛为成员访问范围说明、公开 API 与本文档约定 | 用例编号不变；0.1 ~ 0.4、FT-006 ~ FT-009、附录同步；`of` 空结果对齐为返回空 `Holder`（`isEmpty()` 为 true） |
