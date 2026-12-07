# FieldAccessors 测试用例

> 本文档是 `FieldAccessors` 聚合层测试的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `FieldAccessorsTest` 与 `FieldAccessorsBoundaryTest`。
> 本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 [`../规范/操作规则.md`](../规范/操作规则.md)「字段操作规则」12 条，以及
`../规范/FieldInvoker设计规范.md`「体系分层 / 字段名查询 / 策略选择 / 缓存」章节。README 仅作架构背景，不作为规则或预期来源。

### 0.2 聚合层职责

`FieldAccessors` 是字段访问的**聚合层**，对调用方呈现为单个 `FieldInvoker`；核心职责：

| 职责 | 依据 |
| :--- | :--- |
| 解析目标类 + 全部父类字段，分配**统一索引**（子类在前、父类在后） | 公共约定 3、`../规范/操作规则.md`「字段操作规则」 |
| 按字段 `declaringClass` 路由到对应基础 `FieldInvoker` 执行读写，内部转换统一索引 → 声明类内局部索引 | 公共约定 4、`../规范/FieldInvoker设计规范.md`「体系分层」 |
| 字段数 ≤ 465 优先字节码策略，> 465 自动回退 VarHandle | `../规范/FieldInvoker设计规范.md`「策略选择」 |
| 提供 `getFieldGetterIndex` / `getFieldSetterIndex` 按字段名查询索引 | `../规范/FieldInvoker设计规范.md`「按名查询」 |
| 按目标 Class 缓存实例（Caffeine 弱引用） | `../规范/FieldInvoker设计规范.md`「缓存」 |
| 无可访问字段时 `of()` 返回 `null` | 公共约定 5 |

### 0.3 公共约定

1. **索引空间两层**：`FieldAccessors` 持有「目标类 + 全部父类」的**统一索引** `0..M-1`；
   基础 `FieldInvoker` 持有「当前类声明字段」的**局部索引** `0..N-1`。
   外部调用方只接触统一索引；基础局部索引由 `FieldAccessors` 内部转换后再转发，**禁止混用**。
2. 字段索引查询失败（字段名不存在、被 static/synthetic/同名替换排除）时返回 `-1`（`ExceptionCode.INVALID_INDEX`），**不抛异常**。
   `final` 字段仍可查到 getter 索引，仅 setter 索引为 `-1`。
3. 统一索引非法（负数或越界）时，聚合层所有读写入口统一抛 `IllegalArgumentException`，
   消息前缀 `MessagePrefixes.INVALID_FIELD_INDEX_PREFIX`，**不使用** `IndexOutOfBoundsException` 或 `ArrayIndexOutOfBoundsException`。
4. `of(null)` 抛 `NullPointerException`；`of(int.class)`、`of(String[].class)` 抛 `IllegalArgumentException`（primitive / 数组不支持）。
5. 字段数 ≤ 465 时字节码策略生成成功（`FieldByteCodeInvoker.of(targetClass)` 非 null）；
   > 465 时字节码策略返回 null，聚合层自动回退 VarHandle 策略，对外行为等价。
6. 两条策略路径（ByteCode / VarHandle）在同一统一索引上的读回值必须一致（同一份 resolver 计算出的字段清单）。
7. 本文档所有用例默认**单线程**执行；并发归领域功能测试。
8. 本文档每条用例均标注优先级；`FT` 主流程与规则验证为 P0，`EB` 边界、异常与极值输入为 P1。
9. 本文档用例的预期副作用按行为类别固定：查询与只读调用无副作用；写入用例仅更新目标实例指定字段，不改索引空间、缓存键或其他实例；缓存与策略用例除断言返回值外，还需断言其明确写出的缓存/路径状态。未单独写明副作用的用例即不适用上述写入类别。

---

## 一、完整功能测试（FT-xxx）

### FT-001：of() 对含可访问字段的类返回非 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 声明 10 个实例字段（含 private / protected / 包私有） |
| 操作步骤 | 调用 `FieldAccessors.of(AllTypesFieldTestEntity.class)` |
| 预期输出 | 返回非 null 的 `FieldAccessors` 实例 |
| 优先级 | P0 |

### FT-002：of() 对无可访问字段类返回 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `EmptyFieldEntity` 仅声明 static 字段，无实例字段进入索引 |
| 操作步骤 | 调用 `FieldAccessors.of(EmptyFieldEntity.class)` |
| 预期输出 | 返回 `null` |
| 优先级 | P0 |

### FT-003：of() 按目标类缓存

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 同一目标类 `AllTypesFieldTestEntity.class` |
| 操作步骤 | 连续两次 `FieldAccessors.of(AllTypesFieldTestEntity.class)` |
| 预期输出 | 两次均返回非 null 实例，且索引查询与读写结果一致；不要求 `assertSame`（弱值缓存可能重建） |
| 依据 | `../规范/FieldInvoker设计规范.md`「缓存」 |
| 优先级 | P0 |

### FT-004：字段数 ≤ 465 优先字节码策略

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 字段数 10 ≤ 465 |
| 操作步骤 | 先验证 `FieldByteCodeInvoker.of(AllTypesFieldTestEntity.class)` 非 null，再经聚合层 `setInt/getInt` 读写 intField |
| 预期输出 | 字节码 invoker 可用；聚合层读写正常 |
| 依据 | `../规范/FieldInvoker设计规范.md`「策略选择」 |
| 优先级 | P0 |

### FT-005：字段数 > 465 自动回退 VarHandle

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `LargeFieldsEntity` 字段数 1000 > 465 |
| 操作步骤 | 先验证 `FieldByteCodeInvoker.of(LargeFieldsEntity.class)` 返回 null，再经聚合层 `set/get` 读写 field1 |
| 预期输出 | 字节码 invoker null；聚合层自动回退 VarHandle 且读写正常 |
| 依据 | `../规范/FieldInvoker设计规范.md`「策略选择」 |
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
| 依据 | `../规范/操作规则.md`「final 条款」 |
| 优先级 | P0 |

### FT-009：getFieldSetterIndex 对可写字段返回 ≥ 0

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.getFieldSetterIndex(String)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含可写字段 `intField` |
| 操作步骤 | 调用 `getFieldSetterIndex("intField")`，再调用 `setInt(index, entity, value)` |
| 预期输出 | setter 索引 ≥ 0；写入后 `getInt(index, entity)` 读回该值 |
| 优先级 | P0 |

### FT-010：统一索引读取子类 private 字段（基础路由）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.get(int, Object)` |
| 前置条件 | 夹具 `ChildEntity extends ParentEntity`，子类声明 `childPrivate`（private） |
| 操作步骤 | 经聚合层查出 `childPrivate` 的统一索引，读取 |
| 预期输出 | 成功读回初始值；无需反射突破可见性 |
| 优先级 | P0 |

### FT-011：统一索引读取父类字段（索引转换 + 按声明类路由）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.get(int, Object)` / `getInt` / `getBoolean` 等 |
| 前置条件 | 夹具 `ChildEntity extends ParentEntity`，父类声明 `parentPublic` / `parentProtected` / `parentPrivate` |
| 操作步骤 | 经聚合层查出父类三个字段的统一索引，分别读取 |
| 预期输出 | 三个字段都能正确读回；内部路由到父类的基础 invoker（统一索引 → 声明类 + 局部索引转换正确） |
| 依据 | `../规范/操作规则.md`「父类 private 条款」 |
| 优先级 | P0 |

### FT-012：统一索引写入子类字段后读回正确

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.set(int, Object, Object)` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含 `stringField` |
| 操作步骤 | 经 `getFieldSetterIndex("stringField")` 查索引 → `set(index, entity, "hello")` → `get(index, entity)` |
| 预期输出 | 读回 `"hello"` |
| 优先级 | P0 |

### FT-013：特化 API 经统一索引路由读写正确

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.setInt/getInt/setLong/getLong/setBoolean/getBoolean/setChar/getChar/setByte/getByte/setShort/getShort/setFloat/getFloat/setDouble/getDouble` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` 含全部 8 种 primitive 字段 + Object 字段 |
| 操作步骤 | 每种特化 API 各写一个值，再读回 |
| 预期输出 | 每种都能正确读写；内部索引转换对特化入口也正确 |
| 优先级 | P0 |

### FT-014：两条策略路径经统一索引等价

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors` + `FieldByteCodeInvoker` + `FieldVarHandleInvoker` |
| 前置条件 | 夹具 `AllTypesFieldTestEntity` |
| 操作步骤 | 分别用字节码 invoker / VarHandle invoker / 聚合层写入同名字段，读回值两两对比 |
| 预期输出 | 三条路径读回值完全一致（同一份 resolver 计算字段清单，索引空间相同） |
| 依据 | `../规范/FieldInvoker设计规范.md`「不变量」 |
| 优先级 | P0 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：统一索引负数 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.get(int, Object)` 及其它所有读写入口 |
| 前置条件 | 任意有效聚合层实例 |
| 操作步骤 | 调用 `get(-1, entity)` |
| 预期输出 | 抛 `IllegalArgumentException`，消息含 `INVALID_FIELD_INDEX_PREFIX + -1` |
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
| 预期输出 | 抛 `NullPointerException`（无显式参数校验，NPE 由内部 `fieldNames[i].equals(null)` 触发） |
| 优先级 | P1 |

### EB-005：of(null) 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 操作步骤 | 调用 `FieldAccessors.of(null)` |
| 预期输出 | 抛 `NullPointerException`（Caffeine 缓存键非空校验或解析阶段） |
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
| 操作步骤 | 取父类字段的统一索引正常调用（验证路由正确），再故意用子类的局部索引（< 统一索引值）但传一个超范围值 |
| 预期输出 | 路由正确时正常；超范围值统一按 EB-001/002 拦截 |
| 优先级 | P1 |

### EB-008：两条策略路径阈值边界字段数 465 / 466

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `FieldAccessors.of(Class<?>)` |
| 前置条件 | 动态夹具 `DynamicFieldFixtureFactory.fieldEntity(465)` / `fieldEntity(466)` 分别生成含 465 / 466 个 public int 实例字段的实体类，字段名依次为 `field0` ~ `field(N-1)` |
| 操作步骤 | 分别调用 `FieldByteCodeInvoker.of(clazz)` 与 `FieldAccessors.of(clazz)`；对聚合层实例按 `field0` / `field(N-1)` 的统一索引写入并读回 |
| 预期输出 | 465 字段类 `FieldByteCodeInvoker.of` 非 null；466 字段类返回 null。两侧 `FieldAccessors.of` 均非 null，且首 / 末字段写入后读回值一致 |
| 备注 | 夹具由 `fixtures/field/DynamicFieldFixtureFactory` 运行时按数量生成，字段清单由数量参数唯一确定，不新增静态夹具文件 |
| 优先级 | P2 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `FieldAccessorsTest` | `bytebean-core/src/test/java/.../core/FieldAccessorsTest.java` | FT-001 ~ FT-014 |
| `FieldAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-008 |

夹具归属：除 EB-008 使用 `fixtures/field/DynamicFieldFixtureFactory` 运行时生成的阈值夹具外，其余复用 `bytebean-core/src/test/java/.../fixtures/field/` 现有实体，**不新建静态夹具文件**。

---

## 附录：与 FieldInvoker测试用例.md 的关系

本文档承载**聚合层自身职责**（工厂、缓存、策略选择、索引查询、统一索引路由、边界）。
基础 `FieldByteCodeInvoker` / `FieldVarHandleInvoker` 的完整功能测试与极端边界测试
（字段权限规则、特化 API 类型匹配、阈值两侧的局部行为等）由 `FieldInvoker测试用例.md` 承载，
两者互不重叠。

## 附录：业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| ORM 跨继承层实体字段读写 | FT-010 ~ FT-014 | 统一索引按声明类路由并转换为局部索引；两路径等价 |
| 按字段名绑定配置或 JSON 属性 | FT-006 ~ FT-009、EB-004 | 名称查询返回索引或 -1；final 字段 setter 索引为 -1 |
| 框架重复获取访问器 | FT-003 | 弱值缓存可能重建，但索引与读写语义不变 |
