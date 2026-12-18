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
| `【实现约定】` | README 未声明、规范标为实现细化的条目（类级入参校验、解析规模上限、按类缓存与不可变列表） |

**口径来源**：成员准入、排序、缓存与规模防护见 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md) §3.1 与 [`../../../README.md`](../../../README.md#bytebean-成员访问范围说明)；本文档不复述契约，只登记测试层可判定口径。

公开入口：`resolveFields(Class<?>)` → `List<FieldAccessMeta>`；`resolveMethods(Class<?>)` → `List<MethodAccessMeta>`；`resolveConstructors(Class<?>)` → `List<ConstructorAccessMeta>`。解析器无状态，空列表是合法结果。

**断言口径**：不断言列表实例身份（不得以实例身份断言缓存命中）；弱引用条目的 GC 回收探针不纳入用例。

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
| `ResolverSyntheticEntity` | 非静态内部类：含 synthetic 字段 `this$0`、合成/桥接方法与合成构造器，验证「放开」口径 |
| `LargeFieldsEntity` | 大规模字段类型，验证规模边界下解析完整性（行为边界，不涉及性能结论） |
| `ResolverDeclarationOrderEntity` | 字段声明顺序与名称字典序相反，供隔离类加载器的弱缓存回收用例复用 |
| `FieldRankParentEntity` | 字段排序父类：声明顺序与类型段位相反的可写字段 |
| `FieldRankChildEntity` | 字段排序子类：子类 final 字段与父类可写字段并存，供排序键优先级用例使用 |
| `FieldTypeRankEntity` | 九个字段类型段位各一个实例字段，声明顺序与段位顺序相反，供字段排序用例锁定段位序列 |
| `DetachedClassLoader`、`GeneratingClassLoader`（`fixtures/loader`） | 阻断 class 资源、定义测试期生成的类 |

---

## 二、完整功能测试（FT-001 ~ FT-015）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `resolveFields` | `ResolverChildEntity`（父子各权限实例字段、`final`/`static`/`transient`、同名字段；`ResolverSyntheticEntity` 含合成字段） | 分别解析两个目标类的字段清单 | 子类声明的 `childField`(0)、`publicField`(1) 在前，父类声明的 `protectedField`(2)、`transientField`(3)、`publicField`(4)、`defaultField`(5)、`privateField`(6)、`finalField`(7) 依次在后；`finalField.writable()==false`，其余实例字段 `writable()==true`；`staticField` 不出现；合成字段 `this$0` 出现，未叠加 `final` 时 `writable()==true`，同时 `final` 时 `writable()==false` | 无 | P0 | `【成员访问范围·字段】` + `【ai-规范】`§3.2 |
| FT-002 | `resolveMethods` | `ResolverChildEntity`、接口目标与 `ResolverSyntheticEntity` | 分别解析三个目标类的方法清单 | 子类声明方法先于父类声明方法，同类内按视图顺序；全部实例方法（含 private、`final`、重载、接口默认方法）`invokable()==true`；`childStatic` / `parentStatic` 不出现；`Object` 声明的 `toString`/`hashCode`/`equals` 未覆写时不出现；synthetic 与桥接方法出现且 `invokable()==true`；父子同签名 `getValue` 只保留子类声明一项 | 无 | P0 | `【成员访问范围·方法】` + `【ai-规范】`§3.3 |
| FT-003 | `resolveMethods` | `ResolverTargetInterfaceFixture`（抽象方法 + 默认方法） | `resolveMethods(ResolverTargetInterfaceFixture.class)` | 返回 `abstractMethod` 与 `defaultMethod` 两项，`invokable()==true`；`Object` 声明方法不出现 | 无 | P0 | `【成员访问范围·方法】`接口默认方法条款 |
| FT-004 | `resolveConstructors` | `ResolverChildEntity`（声明 5 个构造器：无参、`(int)`、`(long)`、`(String)`、`(double)`） | `resolveConstructors(ResolverChildEntity.class)` | 返回 5 个构造器，顺序与原始反射视图中同类构造器的相对顺序一致（视图顺序，不锁定具体排列），全部 `invokable()==true` | 无 | P0 | `【成员访问范围·构造器】`当前类全部权限 |
| FT-005 | `resolveConstructors` | `ResolverPrivateConstructorOnlyEntity` | `resolveConstructors(ResolverPrivateConstructorOnlyEntity.class)` | 返回 1 个 private 无参构造器，`invokable()==true` | 无 | P0 | `【成员访问范围·构造器】`当前类 private 行 |
| FT-006 | `resolveFields` / `resolveMethods` | `ResolverChildEntity`（父子同名字段与同签名覆写方法） | 分别解析字段与方法清单 | 父子同名字段各占一项、子类声明在父类声明之前；同签名覆写方法只保留子类声明；同一反射成员对象只出现一次；各项 `writable` / `invokable` 对应自身声明 | 无 | P0 | `【ai-规范】`INV-05、INV-07 |
| FT-007 | `resolveFields` | `ResolverChildEntity`、大规模字段夹具 | 对同一目标类连续解析两次，再交错解析其他类后回读 | 同一目标类两次清单的字段对象、顺序、可写标识完全一致；大规模夹具全部实例字段均被收录、无重复无跳号；空清单稳定为空 | 无 | P1 | `【ai-规范】`INV-04、INV-08 |
| FT-008 | `resolveMethods` / `resolveConstructors` | `ResolverChildEntity` | 对同一目标类连续解析两次 | 方法顺序为子类声明在前、父类在后、同类内按视图顺序；构造器顺序按视图顺序；两次结果一致 | 无 | P1 | `【ai-规范】`§3.3、§3.4 |
| FT-009 | 三个 `resolveXxx` 入口 | `ResolverDeepChildEntity` 与第二个不同目标类 | 交错解析两类目标各三轮 | 每轮同一目标类的成员集合、顺序与标识一致；不同目标类之间清单不串场 | 无 | P1 | `【ai-规范】`INV-08 |
| FT-010 | 三个 `resolveXxx` 入口 | `ResolverDeepChildEntity`（三层继承，每层含多类成员） | 分别解析字段 / 方法 / 构造器清单 | 每层可访问成员全部收录；同名字段逐层各占一项；同签名方法逐层去重、只保留最靠近目标类的一份；构造器仅含目标类自身声明；清单规模与准入结论一致 | 无 | P1 | `【ai-规范】`INV-03、INV-06 |
| FT-011 | 三个 `resolveXxx` 入口的缓存 | `ResolverChildEntity`、`ResolverDeepChildEntity` | 对每个目标类连续调用同一入口两次 | 两次返回的成员序列（声明类 + 成员 + 可写 / 可调用标识）逐项相同且顺序相同；不比较列表实例身份 | 无 | P1 | `【ai-规范】`INV-09 |
| FT-012 | 三个 `resolveXxx` 入口的条目重建 | `ResolverChildEntity` 与第二个目标类交错解析三轮 | 每轮交替调用三个入口并回读前一轮结果 | 三轮中同一目标类同一入口的成员序列完全相同；先解析的顺序不因后续解析其他目标类而改变 | 无 | P1 | `【ai-规范】`INV-08、INV-09 |
| FT-013 | 三个 `resolveXxx` 入口的缓存隔离 | `ResolverDeepChildEntity` | 先解析方法清单，再解析字段与构造器清单，最后回读方法清单 | 回读方法清单与首次完全一致；三类清单各归各域，不因其他入口解析而改变 | 无 | P1 | `【ai-规范】`INV-09 |
| FT-014 | `resolveFields` 的同声明类内排序 | `FieldTypeRankEntity`（九个字段类型段位各一个实例字段，源码声明顺序与段位顺序完全相反） | `resolveFields(FieldTypeRankEntity.class)` | 顺序为 `byte` → `short` → `int` → `long` → `float` → `double` → `boolean` → `char` → 引用类型；声明顺序不影响结果 | 无 | P1 | `【ai-规范】`§3.2 排序、INV-04 |
| FT-015 | `resolveFields` 的排序键优先级 | `FieldRankChildEntity`（子类含 final 字段，父类含可写字段，声明顺序与目标顺序不同） | `resolveFields(FieldRankChildEntity.class)` | 顺序为子类可写 → 子类 final（段内 `int` 先于引用，声明顺序为引用在前）→ 父类可写（段内 `int` 先于引用）；即声明类层级优先于可写性，且 final 段内部仍按类型段位排序 | 无 | P1 | `【ai-规范】`§3.2 排序、INV-04 |

---

## 三、极端边界测试（EB-001 ~ EB-016）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | 三个 `resolveXxx` 入口 | `targetClass = null` | 分别调用三个入口 | 均抛 `NullPointerException` | 无 | P1 | `【ai-规范】`§3.5 |
| EB-002 | 三个 `resolveXxx` 入口 | primitive / void / 数组类型 | 以 `int.class` / `void.class` / `String[].class` 分别调用三个入口 | 均抛 `IllegalArgumentException`，不返回半解析列表 | 无 | P1 | `【ai-规范】`§3.5 |
| EB-003 | `resolveConstructors` | `ResolverAbstractEntity` | `resolveConstructors(ResolverAbstractEntity.class)` | 抛 `IllegalArgumentException`，消息含 `abstract class has no usable constructor` | 无 | P1 | `【成员访问范围·构造器】`abstract 行 |
| EB-004 | `resolveConstructors` | `ResolverEnumFixture` | `resolveConstructors(ResolverEnumFixture.class)` | 抛 `IllegalArgumentException`，消息含 `enum instantiation is forbidden by JVM` | 无 | P1 | `【成员访问范围·构造器】`enum 行 |
| EB-005 | `resolveFields` / `resolveMethods` | `Object.class`（无字段，且声明方法均被过滤） | 分别解析两个入口 | 均返回空列表，不抛异常 | 无 | P1 | `【成员访问范围·字段】`static 行 + `【成员访问范围·方法】`Object 声明排除行 |
| EB-006 | `resolveMethods` | `ResolverRecordEntity` | `resolveMethods(ResolverRecordEntity.class)` | 不含声明类为 `java.lang.Record` 的方法；记录类自身声明的 `toString` / `hashCode` / `equals` / 分量访问器均保留且 `invokable()==true` | 无 | P1 | `【成员访问范围·方法】`Record 声明排除行及覆写说明 |
| EB-007 | 三个 `resolveXxx` 入口 | `ResolverChildEntity` 已成功解析过 | 先正常解析三个入口，再对每个入口传 `null`，最后再次正常解析 | 传 `null` 时均抛 `NullPointerException`；前后两次正常解析结果一致，已缓存的条目不影响 `null` 的判定 | 无 | P1 | `【ai-规范】`§2 缓存与类级校验顺序 |
| EB-008 | `resolveConstructors`（abstract 类） | `ResolverAbstractEntity` | 连续两次调用 `resolveConstructors`，再调用该类与另一目标类的 `resolveFields` / `resolveMethods` | 两次均抛 `IllegalArgumentException`，消息一致但异常实例不同（不复用旧栈）；同类的字段 / 方法解析不抛异常（该夹具无成员时返回空清单）；另一目标类构造器清单正常，分类结果缓存不污染其他条目 | 无 | P1 | `【成员访问范围·构造器】`abstract 行 + `【ai-规范】`INV-09 |
| EB-009 | `resolveConstructors`（enum 类） | `ResolverEnumFixture` | 连续两次调用 `resolveConstructors`，再解析另一目标类的构造器 | 两次均抛 `IllegalArgumentException` 且实例不同；另一目标类构造器清单正常返回，与首次解析结果一致 | 无 | P1 | `【成员访问范围·构造器】`enum 行 + `【ai-规范】`INV-09 |
| EB-010 | 三个 `resolveXxx` 入口的返回列表 | `ResolverChildEntity` | 对返回列表调用 `add` / `clear` 等修改操作 | 抛 `UnsupportedOperationException`，原清单内容不变 | 无 | P1 | `【ai-规范】`INV-09 |
| EB-011 | `resolveConstructors`（接口） | `ResolverTargetInterfaceFixture` | `resolveConstructors(ResolverTargetInterfaceFixture.class)` | 抛 `IllegalArgumentException`，消息含 `interface has no usable constructor`，不含 `abstract class` 措辞 | 无 | P1 | `【成员访问范围·构造器】`接口行 + `【ai-规范】`§3.4.1 |
| EB-012 | `resolveConstructors`（三类不可构造目标） | `ResolverTargetInterfaceFixture`、`ResolverAbstractEntity`、`ResolverEnumFixture` | 依次解析三者构造器，比较消息 | 三次均抛 `IllegalArgumentException`；三条消息互不相同，且分别含 `interface` / `abstract class` / `enum` 对应措辞 | 无 | P1 | `【ai-规范】`§3.4.1 |
| EB-015 | 三个 `resolveXxx` 入口的继承链上限 | 测试期生成 129 层继承链（超过 128 层上限） | `resolveFields(最深层)` | 抛 `IllegalArgumentException`，消息含 `hierarchy depth exceeds` | 无 | P1 | `【ai-规范】`§3.6、INV-11 |
| EB-016 | `resolveFields` 的成员数上限 | 测试期生成含 10001 个字段的类（超过 10000 上限） | `resolveFields(生成类)` | 抛 `IllegalArgumentException`，消息含 `member count` | 无 | P1 | `【ai-规范】`§3.6、INV-11 |

---

## 四、业务测试点映射（BT → 用例）

依据 [`ByteBeanMemberResolver业务测试分析文档.md`](./ByteBeanMemberResolver业务测试分析文档.md)，逐条映射，新增 `BT-014`。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 字段清单准入完整性 | FT-001、FT-007 | 各归属、可见性、修饰符与合成字段准入，只读标识 |
| BT-002 方法清单准入完整性 | FT-002、FT-003、EB-006 | 继承链、接口默认、合成/桥接放开与根类型排除 |
| BT-003 构造器清单准入完整性 | FT-004、FT-005 | 全部权限、private 构造器 |
| BT-004 同名字段并存与方法签名去重 | FT-006、FT-010 | 同名字段两份都留、同签名方法只留子类、反射对象不重复 |
| BT-005 清单元数据语义 | FT-001、FT-002、FT-004、FT-005 | `writable` / `invokable` 随解析结果返回 |
| BT-006 字段清单排序约定 | FT-007、FT-014、FT-015 | 类层级 → 同类内可写性 → 字段类型段位 → 视图顺序；层级优先于可写性，可写段与 final 段内部均按段位排序 |
| BT-007 方法与构造器清单排序约定 | FT-008 | 同类内视图顺序 |
| BT-008 无可用成员的目标类型 | EB-005 | 空列表稳定返回 |
| BT-009 空引用与不支持的目标类型 | EB-001、EB-002 | `null` / primitive / void / 数组拒绝 |
| BT-010 不可实例化与枚举类型构造器解析 | EB-003、EB-004、EB-011、EB-012 | 接口 / `abstract` / enum 构造器解析拒绝，消息按类型给出准确措辞 |
| BT-011 同一目标类型重复解析一致性 | FT-009 | 交错解析后结果一致 |
| BT-012 深层继承与大量成员解析完整性 | FT-010、FT-007 | 多层与大规模类型清单完整 |
| BT-013 解析结果的复用与失败不留痕 | FT-011 ~ FT-013、EB-007 ~ EB-010 | 缓存命中内容 / 顺序不变、条目重建一致、分类结果缓存但异常实例不复用、`null` 每次重判、列表只读 |
| BT-014 解析规模防护 | EB-015、EB-016 | 继承链与成员数超限显式拒绝 |
