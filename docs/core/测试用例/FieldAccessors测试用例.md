# FieldAccessors 测试用例

> 本文档是 `FieldAccessors` 聚合层测试的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `FieldAccessorsTest` 与 `FieldAccessorsBoundaryTest`。
> 本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 [`../../../README.md`](../../../README.md)「字段访问范围」12 条，以及 `FieldAccessors` / `FieldInvoker` 的公开 API 签名与 Javadoc。预期只来自这两类来源与本文档显式约定；成员访问范围说明与公开 API 未覆盖的测试层约定一律标注 `【本文档约定】`。

### 0.2 聚合层职责

`FieldAccessors` 是字段访问的**聚合层**，对调用方呈现为单个 `FieldInvoker`；对外职责：

| 职责 | 依据 |
| :--- | :--- |
| 解析目标类 + 全部父类字段，分配**统一索引**（子类在前、父类在后） | `../../../README.md`「字段访问范围」+ `【本文档约定】` |
| 对外只接受继承链统一索引，调用方无需感知类内局部索引差异 | `【公开 API】``FieldAccessors` Javadoc |
| 在字段数 ≤ 450 与 > 450 两种规模下均提供等价的读写行为 | `【本文档约定】` |
| 提供 `getFieldGetterIndex` / `getFieldSetterIndex` 按字段名查询索引 | `【公开 API】`Javadoc |
| 按目标 Class 缓存，重复获取语义一致 | `【本文档约定】` |
| 无可访问字段时 `of()` 返回空 Holder（`isEmpty()` 为 `true`） | `【公开 API】``of(Class<?>)` 返回 `Holder<FieldAccessors>` |

### 0.3 公共约定

1. **索引空间两层**：`FieldAccessors` 对外持有「目标类 + 全部父类」的**统一索引** `0..M-1`；
   基础 `FieldInvoker` 持有「当前类声明字段」的**局部索引** `0..N-1`。
   外部调用方只接触统一索引，**禁止混用**。`【公开 API】``FieldAccessors` Javadoc
2. 字段索引查询失败（字段名不存在、被 static/synthetic/同名替换排除）时返回 `-1`，**不抛异常**。
   `final` 字段仍可查到 getter 索引，仅 setter 索引为 `-1`。`【公开 API】`Javadoc「若不存在则返回 -1」
3. 统一索引非法（负数或越界）时，聚合层所有读写入口统一抛 `IllegalArgumentException`，
   消息格式为 `Invalid field index: <index>`，**不使用** `IndexOutOfBoundsException` 或 `ArrayIndexOutOfBoundsException`。
   `【公开 API】`（`FieldInvoker` Javadoc 声明索引越界抛 `IllegalArgumentException`）+ `【本文档约定】`（消息格式）
4. `of(null)` 抛 `NullPointerException`；`of(int.class)`、`of(String[].class)` 抛 `IllegalArgumentException`（primitive / 数组不支持）。`【公开 API】`（`ByteBeanMemberResolver.resolveFields` Javadoc 的 `@throws` 声明）
5. 字段数 ≤ 450 与 > 450 两种规模下，聚合层对外读写行为等价；阈值仅作为数据规模的前置背景，不作为策略分支的断言目标。`【本文档约定】`
6. 同一统一索引上的读回值不随规模/实现路径变化而不同，两条实现路径经聚合层访问同一字段的结果一致。`【本文档约定】`
7. 本文档所有用例默认**单线程**执行；并发归领域功能测试。
8. 本文档每条用例均标注优先级；`FT` 主流程与规则验证为 P0，`EB` 边界、异常与极值输入为 P1。
9. 本文档用例的预期副作用按行为类别固定：查询与只读调用无副作用；写入用例仅更新目标实例指定字段，不改索引空间、缓存状态或其他实例；缓存用例除断言返回值外，还需断言其明确写出的状态。未单独写明副作用的用例即不适用上述写入类别。

---

## 一、完整功能测试（FT-xxx）

### FT-001：of() 对含可访问字段的类返回非空 Holder

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 声明 10 个实例字段（含 private / protected / 包私有） |
| 操作步骤 | 调用 `FieldAccessors.of(AllTypesFieldTestEntity.class)` |
| 预期输出 | 返回的 `Holder` 非空（`isEmpty()` 为 `false`），可读写实例字段 |
| 优先级 | P0 |

### FT-002：of() 对无可访问字段类返回空 Holder

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `EmptyFieldEntity` 仅声明 static 字段，无实例字段进入索引 |
| 操作步骤 | 调用 `FieldAccessors.of(EmptyFieldEntity.class)` |
| 预期输出 | 返回的 `Holder.isEmpty()` 为 `true` |
| 优先级 | P0 |

### FT-003：of() 按目标类缓存

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 同一目标类 `AllTypesFieldTestEntity.class` |
| 操作步骤 | 连续两次 `FieldAccessors.of(AllTypesFieldTestEntity.class)` |
| 预期输出 | 两次均返回非空 Holder，且索引查询与读写结果一致；不承诺两次返回同一实例 |
| 依据 | `【本文档约定】`缓存语义 |
| 优先级 | P0 |

### FT-004：字段数不超过阈值的类可正常读写

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 字段数 10 ≤ 450 |
| 操作步骤 | 经聚合层取 `intField` 的 getter / setter 索引，`setInt` 写入后 `getInt` 读回 |
| 预期输出 | `of` 返回非空 Holder；读写正常，读回写入值 |
| 依据 | `【本文档约定】`阈值规模背景 |
| 优先级 | P0 |

### FT-005：字段数超过阈值的类可正常读写

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `LargeFieldsEntity` 字段数 1000 > 450 |
| 操作步骤 | 经聚合层取 `field1` 的索引，`set` 写入后 `get` 读回 |
| 预期输出 | `of` 返回非空 Holder；读写正常，读回写入值 |
| 依据 | `【本文档约定】`阈值规模背景 |
| 优先级 | P0 |

### FT-006：getFieldGetterIndex 按字段名精确匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldGetterIndex(String)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含 `intField` 字段 |
| 操作步骤 | 调用 `getFieldGetterIndex("intField")` |
| 预期输出 | 返回 ≥ 0 的统一索引，后续 `getInt(index, instance)` 能正确读回初始值 |
| 优先级 | P0 |

### FT-007：getFieldGetterIndex 对不存在字段返回 -1

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldGetterIndex(String)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 不含 `"nonExistent"` 字段 |
| 操作步骤 | 调用 `getFieldGetterIndex("nonExistent")` |
| 预期输出 | 返回 `-1` |
| 优先级 | P0 |

### FT-008：getFieldSetterIndex 对 final 字段返回 -1（不可写）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldSetterIndex(String)` |
| 前置条件 | 夹具 `FinalFieldEntity` 含 `finalValue` 字段（final 修饰） |
| 操作步骤 | 分别调用 `getFieldGetterIndex("finalValue")` 与 `getFieldSetterIndex("finalValue")` |
| 预期输出 | getter 索引 ≥ 0；setter 索引 = -1 |
| 依据 | `../../../README.md`「final 条款」 |
| 优先级 | P0 |

### FT-009：getFieldSetterIndex 对可写字段返回 ≥ 0

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldSetterIndex(String)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含可写字段 `intField` |
| 操作步骤 | 调用 `getFieldSetterIndex("intField")`，再调用 `setInt(index, entity, value)` |
| 预期输出 | setter 索引 ≥ 0；写入后 `getInt(index, entity)` 读回该值 |
| 优先级 | P0 |

### FT-010：统一索引读取子类 private 字段

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.get(int, Object)` |
| 前置条件 | 夹具 `ChildEntity extends ParentEntity`，子类声明 `childPrivate`（private） |
| 操作步骤 | 经聚合层查出 `childPrivate` 的统一索引，读取 |
| 预期输出 | 成功读回初始值 |
| 优先级 | P0 |

### FT-011：统一索引读取父类字段

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.get(int, Object)` / `getInt` / `getBoolean` 等 |
| 前置条件 | 夹具 `ChildEntity extends ParentEntity`，父类声明 `parentPublic` / `parentProtected` / `parentPrivate` |
| 操作步骤 | 经聚合层查出父类三个字段的统一索引，分别读取 |
| 预期输出 | 三个字段都能正确读回（统一索引在聚合层内正确映射到各字段） |
| 依据 | `../../../README.md`「父类 private 条款」 |
| 优先级 | P0 |

### FT-012：统一索引写入子类字段后读回正确

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.set(int, Object, Object)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含 `stringField` |
| 操作步骤 | 经 `getFieldSetterIndex("stringField")` 查索引 → `set(index, entity, "hello")` → `get(index, entity)` |
| 预期输出 | 读回 `"hello"` |
| 优先级 | P0 |

### FT-013：特化 API 经统一索引读写正确

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.setInt/getInt/setLong/getLong/setBoolean/getBoolean/setChar/getChar/setByte/getByte/setShort/getShort/setFloat/getFloat/setDouble/getDouble` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含全部 8 种 primitive 字段 + Object 字段 |
| 操作步骤 | 每种特化 API 各写一个值，再读回 |
| 预期输出 | 每种都能正确读写 |
| 优先级 | P0 |

### FT-014：两条实现路径经聚合层等价

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` |
| 操作步骤 | 两条实现路径的镜像测试各自经聚合层写入同名字段，读回值两两对比 |
| 预期输出 | 两条路径读回值完全一致（索引空间相同，对外等价） |
| 依据 | `【本文档约定】`两条实现路径结果一致 |
| 优先级 | P0 |

### FT-015：同名字段遮蔽后按名称查询命中当前类字段

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldGetterIndex` / `getFieldSetterIndex` + 统一索引读写 |
| 前置条件 | 夹具 `ChildEntity extends ParentEntity`，父子均声明 `publicField`（子类 `"child-public"`、父类 `"parent-public"`） |
| 操作步骤 | 按 `publicField` 查 getter / setter 索引 → 写入新值 → 读回 → 检查子类与父类字段各自状态 |
| 预期输出 | 查询命中当前类字段；读写只影响当前类字段，父类同名字段保持 `"parent-public"` 不被改写 |
| 依据 | `../../../README.md`「父子同名字段当前类优先、替换父类定义」 |
| 优先级 | P0 |

### FT-016：临时字段按普通字段读写

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors` 统一索引读写 |
| 前置条件 | 夹具 `ModifierFieldEntity` 含 `transient int transientField` |
| 操作步骤 | 按 `transientField` 查 getter / setter 索引 → 写入新值 → 读回 |
| 预期输出 | 临时字段进入索引，查询返回有效索引，写入后读回值与写入值一致 |
| 依据 | `../../../README.md`「transient 不做限制，按普通字段处理」 |
| 优先级 | P1 |

### FT-017：getFieldGetterIndexByField 与按名查询一致

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldGetterIndexByField(Field)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含 `intField` |
| 操作步骤 | 取 `intField` 的反射字段对象 → 调用 `getFieldGetterIndexByField(field)` |
| 预期输出 | 返回值等于 `getFieldGetterIndex("intField")` 且 ≥ 0；用该索引读回初始值 |
| 依据 | `../../../README.md`「按反射字段对象精确匹配」；BT-013 |
| 优先级 | P0 |

### FT-018：getFieldSetterIndexByField 对可写字段返回有效索引

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldSetterIndexByField(Field)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含可写字段 `stringField` |
| 操作步骤 | 取 `stringField` 的反射字段对象 → 调用 `getFieldSetterIndexByField(field)` |
| 预期输出 | 返回值等于 `getFieldSetterIndex("stringField")` 且 ≥ 0；写入后读回一致 |
| 依据 | `../../../README.md`「按反射字段对象精确匹配」；BT-013 |
| 优先级 | P0 |

### FT-019：反射字段对象精确匹配区分遮蔽字段

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldGetterIndexByField(Field)` |
| 前置条件 | 夹具 `ChildEntity extends ParentEntity`，两者均声明 `publicField` |
| 操作步骤 | 以 `ChildEntity` 与 `ParentEntity` 的同名字段对象分别查询 `ChildEntity` 的访问器 |
| 预期输出 | 子类字段对象返回 ≥ 0 且等于按名查询；父类字段对象返回 `-1` |
| 依据 | `../../../README.md`「父子同名字段当前类优先、替换父类定义」；BT-013 |
| 优先级 | P0 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：统一索引负数 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.get(int, Object)` 及其它所有读写入口 |
| 前置条件 | 任意有效聚合层实例 |
| 操作步骤 | 调用 `get(-1, entity)` |
| 预期输出 | 抛 `IllegalArgumentException`，消息含 `Invalid field index: -1` |
| 依据 | 公共约定 3 |
| 优先级 | P0 |

### EB-002：统一索引越界 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.set(int, Object, Object)` |
| 前置条件 | 聚合层实例字段数 = N，传入 `N + 999` |
| 操作步骤 | 调用 `set(N + 999, entity, value)` |
| 预期输出 | 抛 `IllegalArgumentException`，不抛 `ArrayIndexOutOfBoundsException` |
| 依据 | 公共约定 3 |
| 优先级 | P0 |

### EB-003：特化 API 非法索引同样抛 IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getInt(int, Object)` / `setLong(int, Object, long)` 等特化入口 |
| 前置条件 | 任意有效聚合层实例 |
| 操作步骤 | 调用 `getInt(-1, entity)`、`setLong(9999, entity, 0L)` |
| 预期输出 | 均抛 `IllegalArgumentException`，消息与通用入口一致 |
| 优先级 | P1 |

### EB-004：getFieldGetterIndex / getFieldSetterIndex 传 null 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldGetterIndex(String)` |
| 前置条件 | 任意有效聚合层实例 |
| 操作步骤 | 调用 `getFieldGetterIndex((String) null)` |
| 预期输出 | 抛 `NullPointerException` |
| 依据 | `【本文档约定】`字段名查询不显式受理 `null` |
| 优先级 | P1 |

### EB-005：of(null) 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 操作步骤 | 调用 `FieldAccessors.of(null)` |
| 预期输出 | 抛 `NullPointerException` |
| 依据 | 公共约定 4 |
| 优先级 | P0 |

### EB-006：of(int.class) / of(String[].class) 抛 IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 操作步骤 | 分别调用 `FieldAccessors.of(int.class)`、`FieldAccessors.of(String[].class)` |
| 预期输出 | 均抛 `IllegalArgumentException`（primitive / 数组不支持） |
| 依据 | 公共约定 4 |
| 优先级 | P0 |

### EB-007：统一索引读父类 private 字段但传错索引 → 越界异常

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.get(int, Object)` |
| 前置条件 | 夹具 `ChildEntity extends ParentEntity`，父类字段统一索引在子类之后 |
| 操作步骤 | 取父类字段的统一索引正常调用（验证索引命中正确字段），再故意传入一个超范围值 |
| 预期输出 | 正确索引时读回正确值；超范围值统一按 EB-001/002 拦截 |
| 优先级 | P1 |

### EB-008：两条实现路径阈值边界字段数 450 / 451

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 静态夹具 `Field450Entity` / `Field451Entity` 分别含 450 / 451 个 public int 实例字段，字段名依次为 `field0` ~ `field(N-1)`，由 Lombok `@Data` 生成读写方法 |
| 操作步骤 | 分别调用 `FieldAccessors.of(clazz)`；对聚合层实例按 `field0` / `field(N-1)` 的统一索引写入并读回 |
| 预期输出 | 两侧 `of` 均返回非空 Holder，且首 / 末字段写入后读回值一致（阈值两侧读写行为等价） |
| 备注 | 夹具为 `fixtures/field/Field450Entity` / `Field451Entity` 静态手写实体，字段清单固定，不依赖运行时字节码生成 |
| 优先级 | P2 |

### EB-009：按反射字段对象查询传 null 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldGetterIndexByField(Field)` / `getFieldSetterIndexByField(Field)` |
| 前置条件 | 任意有效聚合层实例 |
| 操作步骤 | 分别以 `null` 调用两个反射对象查询入口 |
| 预期输出 | 均抛 `NullPointerException` |
| 依据 | `../../../README.md`「字段名为 null 抛 NPE」扩展至反射字段对象；BT-013 |
| 优先级 | P1 |

### EB-010：final 字段的反射对象查询无写入位置

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldSetterIndexByField(Field)` |
| 前置条件 | 夹具 `FinalFieldEntity` 含 `finalField` |
| 操作步骤 | 取 `finalField` 的反射字段对象 → 调用 `getFieldSetterIndexByField(field)` |
| 预期输出 | 返回 `-1`；同一对象的 getter 查询返回 ≥ 0 |
| 依据 | `../../../README.md`「final 只读」；BT-013 |
| 优先级 | P1 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `FieldAccessorsTest` | `bytebean-core/src/test/java/.../core/FieldAccessorsTest.java` | FT-001 ~ FT-019 |
| `FieldAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-010 |

夹具归属：EB-008 使用 `fixtures/field/Field450Entity` / `Field451Entity` 静态手写阈值夹具，其余复用 `bytebean-core/src/test/java/.../fixtures/field/` 现有实体，字段读写方法统一由 Lombok `@Data` 生成。

---

## 附录：与 FieldInvoker测试用例.md 的关系

本文档承载**聚合层自身职责**（工厂、缓存、阈值规模、索引查询、统一索引访问、边界）。
基础 `FieldInvoker` 的完整功能测试与极端边界测试
（字段权限规则、特化 API 类型匹配、阈值两侧的局部行为等）由 `FieldInvoker测试用例.md` 承载，
两者互不重叠。两个文件的分工是测试组织上的划分，不是对实现路径的断言。

## 附录：业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| ORM 跨继承层实体字段读写 | FT-010 ~ FT-014 | 统一索引可访问父类字段；两条实现路径结果一致 |
| 按字段名绑定配置或 JSON 属性 | FT-006 ~ FT-009、EB-004 | 名称查询返回索引或 -1；final 字段 setter 索引为 -1 |
| 框架已持有字段对象时绑定读写 | FT-017 ~ FT-019、EB-009、EB-010 | 反射对象精确查询；遮蔽与只读字段落空 |
| 框架重复获取访问器 | FT-003 | 缓存不承诺同一实例，但索引与读写语义不变 |

### 业务测试点映射（BT → 用例）

依据 `FieldAccessors业务测试分析文档.md`，逐条映射 BT 测试点到本文档用例。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 按目标类型取得访问器并读写 | FT-001、FT-010 ~ FT-014 | 取得访问器、查询编号、读写闭环 |
| BT-002 读取与写入位置查询差异 | FT-006 ~ FT-009 | final 只读位置差异 |
| BT-003 继承链统一位置空间 | FT-010 ~ FT-012、FT-014 | 父类字段经统一索引读写 |
| BT-004 同名字段遮蔽后位置归属 | FT-015 | 当前类定义替换父类，读写只影响当前类字段 |
| BT-005 只读字段查询与写入拒绝 | FT-008、FT-009 | final setter 索引 -1 |
| BT-006 不参与字段查询落空 | FT-007 | 不存在字段返回 -1 |
| BT-007 临时字段按普通字段处理 | FT-016 | transient 字段进入索引且可读写 |
| BT-008 大规模字段等价读写 | FT-004、FT-005、EB-008 | 阈值两侧行为等价 |
| BT-009 同一目标类型访问器复用 | FT-003 | 缓存语义 |
| BT-010 无可访问字段目标类型 | FT-002 | 返回空 Holder |
| BT-011 非法位置编号与类型不符 | EB-001 ~ EB-004 | 索引负数/越界、名称为空 |
| BT-012 不支持的目标类型 | EB-005、EB-006 | null / 基础类型 / 数组 |
| BT-013 按字段对象本身定位位置 | FT-017 ~ FT-019、EB-009、EB-010 | 反射对象查询与按名查询一致；遮蔽与只读字段精确落空 |

`BT-001 ~ BT-013` 均有对应用例，无覆盖缺口。

## 附录：变更记录

| 日期 | 说明 |
| :--- | :--- |
| 2026-12-07 | 按业务测试分析文档补齐覆盖缺口：同名字段遮蔽与临时字段聚合层行为 | 新增 FT-015、FT-016；附录映射同步 |
| 2026-12-07 | 去除对实现代码 / 调用链 / 实现细节 / 现有测试的引用，预期改以成员访问范围说明与公开 API 契约推导；`of` 的「无可访问字段」语义由「返回 null」对齐为「返回空 Holder / `isEmpty()` 为 true」；阈值由 465 对齐为 450 |
| 2026-12-08 | EB-008 阈值夹具由运行时生成改为静态手写实体，读写方法由 Lombok `@Data` 生成；用例编号与预期不变 |
| 2026-12-09 | 新增 FT-017 ~ FT-019、EB-009、EB-010，覆盖按反射字段对象精确查询索引 |
