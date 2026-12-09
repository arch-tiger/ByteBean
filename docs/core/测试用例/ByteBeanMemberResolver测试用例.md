# ByteBeanMemberResolver 测试用例

本文档是 `ByteBeanMemberResolver` 字段/方法/构造器解析规则的**唯一用例来源**，依据 [`../../../README.md`](../../../README.md) 与 `ByteBeanMemberResolver` 公开 API 契约（入口签名与 Javadoc）推导，不参考实现代码、调用链或现有测试。

测试代码组织遵循 [`../../测试规范.md`](../../测试规范.md)：本模块为 `support/resolver` 镜像测试，完整功能测试由 `ByteBeanMemberResolverTest` 承载，极端边界测试由 `ByteBeanMemberResolverBoundaryTest` 承载（EB-001 ~ EB-005）。

---

## 一、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【成员访问范围·字段】` | [`../../../README.md`](../../../README.md#字段访问范围)「字段访问范围」表格行 |
| `【成员访问范围·方法】` | [`../../../README.md`](../../../README.md#方法访问范围)「方法访问范围」表格行 |
| `【成员访问范围·构造器】` | [`../../../README.md`](../../../README.md#构造器访问范围)「构造器访问范围」表格行 |
| `【本文档约定】` | 成员访问范围说明与公开 API 未约束的排序、异常类型与元数据标记 |

公开入口与返回类型：

| 方法 | 返回 |
| :--- | :--- |
| `resolveFields(Class<?>)` | `List<FieldAccessMeta>`（`FieldAccessMeta(field, writable)`） |
| `resolveMethods(Class<?>)` | `List<MethodAccessMeta>`（`MethodAccessMeta(method, invokable)`） |
| `resolveConstructors(Class<?>)` | `List<ConstructorAccessMeta>`（`ConstructorAccessMeta(constructor, invokable)`） |

公开 Javadoc 契约：`null` → `NullPointerException`；primitive/void/数组 → `IllegalArgumentException`；abstract/enum（仅构造器）→ `IllegalArgumentException`；排序约定（字段：类层级 → 类型描述符 → 字段名；方法：方法名 → 方法描述符；构造器：参数数量 → 构造器描述符，无参构造器索引 0）。

优先级：P0 表示成员访问范围约束主路径，P1 表示硬约束与异常边界。
每条用例均包含被测对象、前置条件、输入、预期输出、预期副作用、优先级与规则依据。

---

## 二、测试夹具

夹具统一放在 `io.github.archtiger.bytebean.core.fixtures.resolver`，禁止在测试类内内联。

| 夹具 | 用途 |
| :--- | :--- |
| `ResolverParentEntity` | 父类：覆盖 public/protected/包私有/private 字段、final/static/transient、覆写方法、各权限方法 |
| `ResolverChildEntity` | 子类：覆盖同名字段遮蔽、全部可见性构造器、覆写与重载方法、private 实例方法 |
| `ResolverDeepChildEntity` | 孙类：继承 `ResolverChildEntity` 形成三层继承链，补充字段、方法与各可见性构造器 |
| `ResolverPrivateConstructorOnlyEntity` | 仅声明 private 无参构造器 |
| `ResolverDefaultMethodHolderFixture` | 接口默认方法来源 |
| `ResolverTargetInterfaceFixture` | 接口目标类型：抽象方法 + 默认方法 |
| `ResolverAbstractEntity` | abstract 类，验证构造器解析的类级别硬约束 |
| `ResolverEnumFixture` | enum 类型，验证构造器解析的类级别硬约束 |

---

## 三、完整功能测试（FT-001 ~ FT-010）

### FT-001 字段规则解析

- **被测对象**：`ByteBeanMemberResolver.resolveFields`
- **前置条件**：夹具 `ResolverChildEntity`
- **输入**：`resolveFields(ResolverChildEntity.class)`
- **预期输出**：字段名顺序为 `childField, publicField, finalField, protectedField, transientField, defaultField, privateField`；`staticField` 不出现；`privateField` / `transientField` 出现；`publicField` 的声明类为 `ResolverChildEntity`；`finalField.writable() == false`
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：`【成员访问范围·字段】` + `【本文档约定】`三级排序

### FT-002 方法规则解析

- **被测对象**：`ByteBeanMemberResolver.resolveMethods`
- **前置条件**：夹具 `ResolverChildEntity`
- **输入**：`resolveMethods(ResolverChildEntity.class)`
- **预期输出**：方法名顺序为 `childPrivate, childPublic, defaultMethod, getValue, overloaded, overloaded, parentDefault, parentFinal, parentPrivate, parentProtected, parentPublic`；全部 `invokable() == true`；`parentStatic` / `childStatic` 不出现；`getValue` 只出现一次且声明类为 `ResolverChildEntity`
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：`【成员访问范围·方法】`实例方法条款 + `【本文档约定】`名称+描述符排序

### FT-003 接口目标类型的方法解析

- **被测对象**：`ByteBeanMemberResolver.resolveMethods`
- **前置条件**：夹具 `ResolverTargetInterfaceFixture`
- **输入**：`resolveMethods(ResolverTargetInterfaceFixture.class)`
- **预期输出**：方法名顺序为 `abstractMethod, defaultMethod`
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：`【成员访问范围·方法】`接口默认方法与实例方法条款

### FT-004 构造器规则解析

- **被测对象**：`ByteBeanMemberResolver.resolveConstructors`
- **前置条件**：夹具 `ResolverChildEntity`
- **输入**：`resolveConstructors(ResolverChildEntity.class)`
- **预期输出**：共 5 个构造器；参数类型顺序为 `()`, `(double)`, `(int)`, `(long)`, `(String)`；全部 `invokable() == true`
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：`【成员访问范围·构造器】`当前类全部权限条款 + `【本文档约定】`参数数量+描述符排序

### FT-005 仅 private 构造器类解析

- **被测对象**：`ByteBeanMemberResolver.resolveConstructors`
- **前置条件**：夹具 `ResolverPrivateConstructorOnlyEntity`
- **输入**：`resolveConstructors(ResolverPrivateConstructorOnlyEntity.class)`
- **预期输出**：返回 1 个无参构造器，且 `invokable() == true`
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：`【成员访问范围·构造器】`当前类 private 条款

### FT-006 同名字段与同签名方法的替换结论

- **被测对象**：`resolveFields` / `resolveMethods`
- **前置条件**：夹具 `ResolverChildEntity`（父子含同名字段与同签名覆写方法）
- **输入**：`resolveFields(ResolverChildEntity.class)` / `resolveMethods(ResolverChildEntity.class)`
- **预期输出**：同名字段只保留子类定义、父类定义不出现；同签名方法只保留子类覆写版本；清单中每项仅一份
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：`【成员访问范围·字段】`「父子同名字段当前类优先、替换父类定义」+ `【成员访问范围·方法】`「同签名当前类优先」

### FT-007 字段清单排序约定

- **被测对象**：`resolveFields`
- **前置条件**：夹具 `ResolverChildEntity`（字段分散在父子两层、类型各异）
- **输入**：`resolveFields(ResolverChildEntity.class)`，连续调用两次
- **预期输出**：两次清单顺序完全一致；顺序按类层级 → 字段类型描述符 → 字段名依次决定，清单内无重复、无跳号
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：`【本文档约定】`字段排序约定

### FT-008 方法与构造器清单排序约定

- **被测对象**：`resolveMethods` / `resolveConstructors`
- **前置条件**：夹具 `ResolverChildEntity`（含重载方法与多个参数数量不同的构造器）
- **输入**：`resolveMethods(ResolverChildEntity.class)` / `resolveConstructors(ResolverChildEntity.class)`，连续调用两次
- **预期输出**：两次清单顺序一致；方法按方法名 → 描述符排序，构造器按参数数量 → 描述符排序，无参构造器位于构造器清单首位
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：`【本文档约定】`方法 / 构造器排序约定

### FT-009 同一目标类型重复解析一致性

- **被测对象**：三个 `resolveXxx` 入口
- **前置条件**：夹具 `ResolverChildEntity`
- **输入**：对同一目标类先后多次调用三个解析入口，中间穿插对其他目标类的解析
- **预期输出**：每次解析的成员集合、顺序与元数据标识完全一致；不同目标类之间的清单不串场
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：`【本文档约定】`清单在解析期一次性确定

### FT-010 深层继承与大量成员的解析完整性

- **被测对象**：三个 `resolveXxx` 入口
- **前置条件**：夹具 `ResolverDeepChildEntity`（DeepChild → Child → Parent 三层继承，每层含多类成员）与 `LargeFieldsEntity`（1000 字段）
- **输入**：分别解析上述两个目标类的字段 / 方法 / 构造器清单
- **预期输出**：每层可访问成员均被收录、无遗漏无重复；被替换的父类定义不出现；大规模类型清单规模与准入结论一致
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：`【成员访问范围·字段】`/`【成员访问范围·方法】`/`【成员访问范围·构造器】`收录范围

---

## 四、极端边界测试（EB-001 ~ EB-005）

> EB-001 ~ EB-005 与 `ByteBeanMemberResolverTest` 同包镜像，由 `ByteBeanMemberResolverBoundaryTest` 承载。

### EB-001 null 目标类

- **被测对象**：三个 `resolveXxx` 入口
- **前置条件**：`targetClass = null`
- **输入**：分别调用 `resolveFields(null)` / `resolveMethods(null)` / `resolveConstructors(null)`
- **预期输出**：均抛 `NullPointerException`
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：公开 API Javadoc `@throws NullPointerException` + `【本文档约定】`空参数快速失败

### EB-002 primitive / void / 数组类型

- **被测对象**：三个 `resolveXxx` 入口
- **前置条件**：`targetClass` 为 `int.class` / `void.class` / `String[].class`
- **输入**：分别调用三个入口
- **预期输出**：均抛 `IllegalArgumentException`
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：公开 API Javadoc `@throws IllegalArgumentException`（无实例成员类型不支持）

### EB-003 abstract 类构造器

- **被测对象**：`resolveConstructors`
- **前置条件**：夹具 `ResolverAbstractEntity`
- **输入**：`resolveConstructors(ResolverAbstractEntity.class)`
- **预期输出**：抛 `IllegalArgumentException`
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：`【成员访问范围·构造器】`不入索引 · abstract 类构造器行

### EB-004 enum 类构造器

- **被测对象**：`resolveConstructors`
- **前置条件**：夹具 `ResolverEnumFixture`
- **输入**：`resolveConstructors(ResolverEnumFixture.class)`
- **预期输出**：抛 `IllegalArgumentException`
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：`【成员访问范围·构造器】`不入索引 · enum 构造器行

### EB-005 无实例成员类型返回空列表

- **被测对象**：`resolveFields` / `resolveMethods`
- **前置条件**：`Object.class`（Object 自身方法被过滤，且无字段）
- **输入**：`resolveFields(Object.class)` / `resolveMethods(Object.class)`
- **预期输出**：均返回空列表
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：`【成员访问范围·字段】`static 条款 + `【成员访问范围·方法】`Object 声明方法排除条款

---

## 五、变更记录

| 日期 | 变更 | 用例影响 |
| :--- | :--- | :--- |
| 2026-12-09 | 同步 README 分组改名：构造器规则中的「硬约束排除」分组现名「不入索引」 | EB-003、EB-004 的规则依据措辞同步；用例编号与预期不变 |
| 2026-12-04 | 初版：依据 `../../../README.md` 收敛字段/方法/构造器解析规则，明确 private 方法与 private 构造器均纳入索引 | 新增 FT-001 ~ FT-005、EB-001 ~ EB-005 |
| 2026-12-05 | 规则来源迁移：成员访问范围说明正文只保留在 `../../../README.md`，本文件的标注与依据改为引用 README.md | 用例编号与预期不变 |
| 2026-12-04 | 新增 `ResolverAbstractEntity` / `ResolverEnumFixture` 夹具以覆盖 abstract / enum 构造器硬约束 | 用例预期不变 |
| 2026-12-08 | FT-010 改用 `ResolverDeepChildEntity` 验证三层继承，补充每层成员收录与去重断言 | 用例编号与业务预期不变 |
| 2026-12-07 | 按业务测试分析文档补齐覆盖缺口：同名替换、清单排序、重复解析一致性、深层继承完整性 | 新增 FT-006 ~ FT-010；附录映射同步 |
| 2026-12-07 | 去除对实现代码/调用链/实现细节/现有测试的引用，预期改以成员访问范围说明与公开 API 契约推导 | 用例编号与预期不变；测试归属改为承载表述 |

## 六、业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 框架扫描实体成员 | FT-001 ~ FT-005 | 字段 / 方法 / 构造器准入、过滤、排序与索引元数据 |
| 接口目标与 abstract / enum 配置校验 | FT-003、EB-001 ~ EB-004 | 校验层拒绝 null / primitive / 数组 / abstract / enum |
| 空成员类型 | EB-005 | 返回空列表，不抛异常 |

### 业务测试点映射（BT → 用例）

依据 `ByteBeanMemberResolver业务测试分析文档.md`，逐条映射 BT 测试点到本文档用例。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 字段清单准入完整性 | FT-001 | 各归属与可见性字段解析 |
| BT-002 方法清单准入完整性 | FT-002、FT-003 | 当前类、继承链、接口默认方法解析 |
| BT-003 构造器清单准入完整性 | FT-004、FT-005 | 全部权限与私有构造器解析 |
| BT-004 同名字段与同签名方法替换 | FT-006 | 当前类定义替换父类定义 |
| BT-005 清单元数据语义 | FT-001 ~ FT-005 | 可写/可调用标识随解析结果返回 |
| BT-006 字段清单排序约定 | FT-007 | 类层级 → 类型描述符 → 字段名 |
| BT-007 方法与构造器清单排序约定 | FT-008 | 名称/描述符与参数数量排序 |
| BT-008 无可用成员目标类型 | EB-005 | 返回空列表 |
| BT-009 空引用与不支持的目标类型 | EB-001、EB-002 | null / primitive / 数组拒绝 |
| BT-010 不可实例化与枚举类型构造器解析 | EB-003、EB-004 | abstract / enum 构造器解析拒绝 |
| BT-011 同一目标类型重复解析一致性 | FT-009 | 重复解析结果一致 |
| BT-012 深层继承与大量成员解析完整性 | FT-010 | 多层与大规模类型清单完整 |

`BT-001 ~ BT-012` 均有对应用例，无覆盖缺口。
