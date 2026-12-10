# ByteBeanMemberResolver 测试用例

> 本文档是 `ByteBeanMemberResolver` 解析规则的第 3 层用例来源，预期只取自 [`../../../README.md`](../../../README.md)「ByteBean 成员访问范围说明」与 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md)；不得以当前实现或既有测试反向改写契约。
> 测试代码的命名、位置与承载文件按 [`../../工程规范.md`](../../工程规范.md) 执行；用例预期以本文档为准。

---

## 〇、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【成员访问范围·字段】` | README「字段访问范围」表格行 |
| `【成员访问范围·方法】` | README「方法访问范围」表格行 |
| `【成员访问范围·构造器】` | README「构造器访问范围」表格行 |
| `【ai-规范】` | `ai-ByteBeanMemberResolver设计规范.md` 的准入、校验与排序口径 |
| `【实现约定】` | README 未声明、规范标为实现细化的条目（类级入参校验、无参构造器索引 0、同一反射对象去重） |

公开入口：`resolveFields(Class<?>)` → `List<FieldAccessMeta>`；`resolveMethods(Class<?>)` → `List<MethodAccessMeta>`；`resolveConstructors(Class<?>)` → `List<ConstructorAccessMeta>`。解析器无状态，空列表是合法结果。

**核心口径（纠正旧版）**：
- 字段：当前类 / 父类全部权限实例字段可读；`final` 只读、`writable=false`；`static` 排除；synthetic（编译器合成）字段放开且 `writable=true`，若同时 `final` 则 `writable=false`；`transient` 不做特殊处理。
- 方法：当前类 / 父类全部权限实例方法可索引、`invokable=true`；`static`、`Object` / `Record` 声明的方法排除；synthetic 与桥接（bridge）方法放开、可调用；子类自行覆写的 `Object` / `Record` 方法按普通方法处理。
- 构造器：仅目标类自身声明的全部权限构造器进入索引；synthetic 构造器与非 `static` 内部类构造器放开（调用时多传外部类实例）；父类构造器、`abstract` / `enum` 类构造器排除，`abstract` / `enum` 在解析阶段抛 `IllegalArgumentException`。
- 排序：子类声明在前、父类声明在后、同类内按声明顺序（**不再按类型描述符 / 方法名 / 参数数量重排**）；同一反射成员对象只出现一次，父子同名 / 同签名不按名去重；无参构造器声明在首位时索引为 0（实现约定，供 `newInstance()` 使用）。

优先级：`FT` 准入与规则主路径为 P0，排序与重复性为 P1；`EB` 校验与拒绝为 P1。每个用例均写明被测对象、前置条件、输入、预期输出、预期副作用、优先级与依据。

---

## 一、测试夹具

夹具统一放在 `io.github.archtiger.bytebean.core.fixtures.resolver`，`public` 声明，禁止内联在测试类中。

| 夹具 | 用途 |
| :--- | :--- |
| `ResolverParentEntity` | 父类：public/protected/包私有/private 实例字段，`final`/`static`/`transient`，各权限实例方法、覆写方法 |
| `ResolverChildEntity` | 子类：同名字段遮蔽、全部可见性构造器、覆写与重载方法、private 实例方法、`static` 方法 |
| `ResolverDeepChildEntity` | 孙类：三层继承链，补充各层字段、方法与构造器 |
| `ResolverPrivateConstructorOnlyEntity` | 仅声明 private 无参构造器 |
| `ResolverTargetInterfaceFixture` | 接口目标类型：抽象方法 + 默认方法 |
| `ResolverRecordEntity` | 记录类：自身覆写与分量访问器保留，`Record` 声明方法被过滤 |
| `ResolverAbstractEntity` | `abstract` 类，构造器解析硬约束 |
| `ResolverEnumFixture` | enum 类型，构造器解析硬约束 |
| `ResolverSyntheticEntity`（待新增） | 非静态内部类：含 synthetic 字段 `this$0`、合成/桥接方法与合成构造器，验证「放开」口径 |
| `LargeFieldsEntity` | 大规模字段类型，验证规模边界下解析完整性（行为边界，不涉及性能结论） |

---

## 二、完整功能测试（FT-001 ~ FT-010）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `resolveFields` | `ResolverChildEntity`（父子各权限实例字段、`final`/`static`/`transient`、同名字段；`ResolverSyntheticEntity` 含合成字段） | 分别解析两个目标类的字段清单 | 子类清单按声明顺序含 `childField`(0)、`publicField`(1)，父类声明的 `publicField`(2)、`protectedField`(3)、`defaultField`(4)、`privateField`(5)、`finalField`(6)、`transientField`(7) 依次在后；`finalField.writable()==false`，其余实例字段 `writable()==true`；`staticField` 不出现；合成字段 `this$0` 出现，未叠加 `final` 时 `writable()==true`，同时 `final` 时 `writable()==false` | 无 | P0 | `【成员访问范围·字段】` + `【ai-规范】`§3.2 |
| FT-002 | `resolveMethods` | `ResolverChildEntity`、接口目标与 `ResolverSyntheticEntity` | 分别解析三个目标类的方法清单 | 子类声明方法先于父类声明方法，同类内按声明顺序；全部实例方法（含 private、`final`、重载、接口默认方法）`invokable()==true`；`childStatic` / `parentStatic` 不出现；`Object` 声明的 `toString`/`hashCode`/`equals` 未覆写时不出现；synthetic 与桥接方法出现且 `invokable()==true`；父子同签名 `getValue` 各占一项、子类在前 | 无 | P0 | `【成员访问范围·方法】` + `【ai-规范】`§3.3 |
| FT-003 | `resolveMethods` | `ResolverTargetInterfaceFixture`（抽象方法 + 默认方法） | `resolveMethods(ResolverTargetInterfaceFixture.class)` | 返回 `abstractMethod` 与 `defaultMethod` 两项，`invokable()==true`；`Object` 声明方法不出现 | 无 | P0 | `【成员访问范围·方法】`接口默认方法条款 |
| FT-004 | `resolveConstructors` | `ResolverChildEntity`（声明 5 个构造器：无参、`(int)`、`(long)`、`(String)`、`(double)`） | `resolveConstructors(ResolverChildEntity.class)` | 返回 5 个构造器，顺序为 `()`、`(int)`、`(long)`、`(String)`、`(double)`（同类内按声明顺序），全部 `invokable()==true`；无参构造器索引 0 | 无 | P0 | `【成员访问范围·构造器】`当前类全部权限 + `【实现约定】`无参索引 0 |
| FT-005 | `resolveConstructors` | `ResolverPrivateConstructorOnlyEntity` | `resolveConstructors(ResolverPrivateConstructorOnlyEntity.class)` | 返回 1 个 private 无参构造器，`invokable()==true`，索引 0 | 无 | P0 | `【成员访问范围·构造器】`当前类 private 行 |
| FT-006 | `resolveFields` / `resolveMethods` | `ResolverChildEntity`（父子同名字段与同签名覆写方法） | 分别解析字段与方法清单 | 父子同名 / 同签名成员全部保留、各占一项，子类声明在父类声明之前；同一反射成员对象只出现一次；各项 `writable` / `invokable` 对应自身声明 | 无 | P0 | `【ai-规范】`INV-05、INV-07 |
| FT-007 | `resolveFields` | `ResolverChildEntity`、大规模字段夹具 | 对同一目标类连续解析两次，再交错解析其他类后回读 | 同一目标类两次清单的字段对象、顺序、可写标识完全一致；大规模夹具全部实例字段均被收录、无重复无跳号；空清单稳定为空 | 无 | P1 | `【ai-规范】`INV-04、INV-08 |
| FT-008 | `resolveMethods` / `resolveConstructors` | `ResolverChildEntity` | 对同一目标类连续解析两次 | 方法顺序为子类声明在前、父类在后、同类内按声明顺序；构造器顺序按声明顺序且无参索引 0；两次结果一致 | 无 | P1 | `【ai-规范】`§3.3、§3.4 |
| FT-009 | 三个 `resolveXxx` 入口 | `ResolverDeepChildEntity` 与第二个不同目标类 | 交错解析两类目标各三轮 | 每轮同一目标类的成员集合、顺序与标识一致；不同目标类之间清单不串场 | 无 | P1 | `【ai-规范】`INV-08 |
| FT-010 | 三个 `resolveXxx` 入口 | `ResolverDeepChildEntity`（三层继承，每层含多类成员） | 分别解析字段 / 方法 / 构造器清单 | 每层可访问成员全部收录；同名字段与同签名方法逐层各占一项、子类在前；构造器仅含目标类自身声明；清单规模与准入结论一致 | 无 | P1 | `【ai-规范】`INV-03、INV-06 |

---

## 三、极端边界测试（EB-001 ~ EB-006）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | 三个 `resolveXxx` 入口 | `targetClass = null` | 分别调用三个入口 | 均抛 `NullPointerException` | 无 | P1 | `【ai-规范】`§3.5 |
| EB-002 | 三个 `resolveXxx` 入口 | primitive / void / 数组类型 | 以 `int.class` / `void.class` / `String[].class` 分别调用三个入口 | 均抛 `IllegalArgumentException`，不返回半解析列表 | 无 | P1 | `【ai-规范】`§3.5 |
| EB-003 | `resolveConstructors` | `ResolverAbstractEntity` | `resolveConstructors(ResolverAbstractEntity.class)` | 抛 `IllegalArgumentException` | 无 | P1 | `【成员访问范围·构造器】`abstract 行 |
| EB-004 | `resolveConstructors` | `ResolverEnumFixture` | `resolveConstructors(ResolverEnumFixture.class)` | 抛 `IllegalArgumentException` | 无 | P1 | `【成员访问范围·构造器】`enum 行 |
| EB-005 | `resolveFields` / `resolveMethods` | `Object.class`（无字段，且声明方法均被过滤） | 分别解析两个入口 | 均返回空列表，不抛异常 | 无 | P1 | `【成员访问范围·字段】`static 行 + `【成员访问范围·方法】`Object 声明排除行 |
| EB-006 | `resolveMethods` | `ResolverRecordEntity` | `resolveMethods(ResolverRecordEntity.class)` | 不含声明类为 `java.lang.Record` 的方法；记录类自身声明的 `toString` / `hashCode` / `equals` / 分量访问器均保留且 `invokable()==true` | 无 | P1 | `【成员访问范围·方法】`Record 声明排除行及覆写说明 |

---

## 四、业务测试点映射（BT → 用例）

依据 [`ByteBeanMemberResolver业务测试分析文档.md`](./ByteBeanMemberResolver业务测试分析文档.md)，逐条映射，编号 `BT-001 ~ BT-012` 无增删。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 字段清单准入完整性 | FT-001、FT-007 | 各归属、可见性、修饰符与合成字段准入，只读标识 |
| BT-002 方法清单准入完整性 | FT-002、FT-003、EB-006 | 继承链、接口默认、合成/桥接放开与根类型排除 |
| BT-003 构造器清单准入完整性 | FT-004、FT-005 | 全部权限、无参索引 0、private 构造器 |
| BT-004 同名 / 同签名并存结论 | FT-006、FT-010 | 各占一项、子类在前、反射对象不重复 |
| BT-005 清单元数据语义 | FT-001、FT-002、FT-004、FT-005 | `writable` / `invokable` 随解析结果返回 |
| BT-006 字段清单排序约定 | FT-007 | 类层级 → 同类内声明顺序 |
| BT-007 方法与构造器清单排序约定 | FT-008 | 同类内声明顺序，无参索引 0 |
| BT-008 无可用成员的目标类型 | EB-005 | 空列表稳定返回 |
| BT-009 空引用与不支持的目标类型 | EB-001、EB-002 | `null` / primitive / void / 数组拒绝 |
| BT-010 不可实例化与枚举类型构造器解析 | EB-003、EB-004 | `abstract` / enum 构造器解析拒绝 |
| BT-011 同一目标类型重复解析一致性 | FT-009 | 交错解析后结果一致 |
| BT-012 深层继承与大量成员解析完整性 | FT-010、FT-007 | 多层与大规模类型清单完整 |
