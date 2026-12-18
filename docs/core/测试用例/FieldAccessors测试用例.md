# FieldAccessors 测试用例

> 本文档是 `FieldAccessors` 聚合层的用例来源，预期只取自 [`../../../README.md`](../../../README.md#字段访问范围)、[`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) 与 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md)；不得以当前实现或既有测试反向改写契约。
> 类名、包路径、镜像拆分按 [`../../工程规范.md`](../../工程规范.md) 执行；代码编号与断言以本文档为准。本文档只承载 `FT` / `EB` 用例。

---

## 〇、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【成员访问范围·字段】` | README「字段访问范围」表格行 |
| `【ai-访问器规范】` | 字段域索引、查询、路由、回退与异常映射（§3.1） |
| `【公开 API】` | `FieldAccessors` / `FieldInvoker` 公开签名与 Javadoc |
| `【本文档约定】` | README 与设计规范未约束的测试层可判定口径 |

**口径来源**：成员准入、统一索引布局与路由、异常映射、回退与空 `Optional` 语义见 [`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) §3.1 与 [`../../../README.md`](../../../README.md#字段访问范围)；本文档不复述契约，只登记测试层可判定口径。

1. 每个用例写明被测对象、前置条件、输入、预期输出、预期副作用、优先级与依据；新增用例在所属分组末尾顺延，废弃编号直接删除、不复用。

---

## 一、完整功能测试（FT-001 ~ FT-024）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `FieldAccessors.of` | 夹具 `AllTypesFieldTestEntity` 含实例字段 | `of(AllTypesFieldTestEntity.class)` | 返回非空 Optional（`isEmpty()` 为 false），可读写实例字段 | 无 | P0 | `【公开 API】` |
| FT-002 | `FieldAccessors.of` | 夹具 `EmptyFieldEntity` 仅含 static 字段 | `of(EmptyFieldEntity.class)` | 返回空 Optional（`isEmpty()` 为 true） | 无 | P0 | `README`空 Optional 条款 |
| FT-003 | `FieldAccessors.of` | 同一目标类 | 连续两次 `of(AllTypesFieldTestEntity.class)` | 两次均非空，索引与读写结果一致；不承诺同一实例 | 缓存状态可变，语义不变 | P0 | `README`缓存语义 |
| FT-004 | `FieldAccessors.of` + 读写 | 夹具 `AllTypesFieldTestEntity`（常规规模） | 取 `intField` 的 getter / setter 索引并写入后读回 | 返回非空 Optional；读回值与写入值一致 | 只改目标实例字段 | P0 | `【ai-访问器规范】`§3.1 |
| FT-005 | `FieldAccessors.of` + 读写 | 夹具 `LargeFieldsEntity`（大规模） | 取 `field1` 索引并写入后读回 | 返回非空 Optional；读回值一致；规模不改变准入、索引与异常语义 | 只改目标实例字段 | P0 | `【ai-访问器规范】`§3.1 |
| FT-006 | `getterIndexOfName` | 夹具 `AllTypesFieldTestEntity` 含 `intField` | `getterIndexOfName("intField")` | 返回 ≥ 0 的统一索引，`getInt(index, entity)` 读回初始值 | 无 | P0 | `【公开 API】` |
| FT-007 | `getterIndexOfName` | 夹具不含 `nonExistent` | `getterIndexOfName("nonExistent")` | 返回 `-1` | 无 | P0 | `【公开 API】` |
| FT-008 | `setterIndexOfName` / `getterIndexOfName` | 夹具 `FinalFieldEntity` 含 `finalValue` | 分别查询两维度 | getter 索引 ≥ 0；setter 索引 `-1` | 无 | P0 | `README`final 只读 |
| FT-009 | `setterIndexOfName` + `setInt` | 夹具含可写 `intField` | 查询后写入并读回 | setter 索引 ≥ 0；读回写入值 | 只改该字段 | P0 | `【公开 API】` |
| FT-010 | `get` | 夹具 `ChildEntity extends ParentEntity`，子类 `childPrivate` | 查索引并读取 | 成功读回初始值 | 无 | P0 | `【成员访问范围·字段】`当前类 private |
| FT-011 | `get` / `getInt` / `getBoolean` | 夹具 C，父类 public / protected / private 字段 | 分别查统一索引并读取 | 三字段均正确读回，统一索引命中正确声明 | 无 | P0 | `【成员访问范围·字段】`父类各行 |
| FT-012 | `set` / `get` | 夹具含 `stringField` | 查索引写入 `"hello"` 后读回 | 读回 `"hello"` | 只改该字段 | P0 | `【公开 API】` |
| FT-013 | 全部特化读写入口 | 夹具 `AllTypesFieldTestEntity` | 每种特化 API 各写一个值再读回 | 8 种基本类型均正确读写 | 只改目标实例 | P0 | `【公开 API】` |
| FT-014 | 两条实现路径 | 夹具 `AllTypesFieldTestEntity` | 两路径各自经聚合层写入同名字段并读回对比 | 两路径读回值完全一致（索引空间相同） | 只改目标实例 | P0 | `【ai-访问器规范】`INV-03 |
| FT-015 | 按名查询 + 统一索引读写 | 夹具 C 父子同名 `publicField` | 按名查索引、写入、读回，观察两侧字段 | 命中子类声明；写入只改子类；父类同名字段保持原值 | 只改子类字段 | P0 | `【成员访问范围·字段】`同名并存条款 |
| FT-016 | 统一索引读写 | 夹具 `ModifierFieldEntity` 含 `transient int transientField` | 查索引、写入、读回 | transient 字段进入索引，读回写入值 | 只改该字段 | P1 | `【成员访问范围·字段】`transient 按普通字段 |
| FT-017 | `getterIndexOfField` | 夹具 A 含 `intField` | 取反射字段对象并查询 | 返回值等于 `getterIndexOfName("intField")` 且 ≥ 0；用该索引读回初始值 | 无 | P0 | `【ai-访问器规范】`§3.1 |
| FT-018 | `setterIndexOfField` | 夹具 A 含可写 `stringField` | 取反射字段对象并查询后写入读回 | 返回值等于 `setterIndexOfName("stringField")` 且 ≥ 0；读回写入值 | 只改该字段 | P0 | `【ai-访问器规范】`§3.1 |
| FT-019 | `getterIndexOfField` | 夹具 C 父子同名 `publicField` | 分别以子类 / 父类字段对象查询子类的访问器 | 子类对象返回 ≥ 0 且等于按名查询；父类对象返回另一有效索引，与子类索引不同 | 无 | P0 | `【ai-访问器规范】`§3.1 |
| FT-020 | `FieldAccessors.of` + 读写 | 字节码 invoker 创建失败或评分超阈值的目标类 | `of(targetClass)` 后按索引读写 | 回退到 VarHandle 实现，返回非空 Optional，读写结果与直接访问一致；调用方 API 不变；若最终创建失败则返回空 Optional | 只改目标实例字段 | P1 | `README`回退与空 Optional 条款 |
| FT-021 | `getterIndexOfName` / `getterIndexOfNameAndType` / `setterIndexOfNameAndType` | 夹具 `SameNameDiffTypeChildEntity extends SameNameDiffTypeParentEntity`（父子同名、类型分别为 `int` / `String`） | 按名查询；再分别以 `int.class` 与 `String.class` 查询 getter / setter 维度 | 按名命中子类声明（统一索引较小者）；`int.class` 命中子类、`String.class` 命中父类，两者索引不同；`int` 与 `String` 两维度的 getter / setter 索引各自相等 | 无 | P0 | `【ai-访问器规范】`§2.3 按名与按签名匹配口径 |
| FT-022 | `getterIndexOfName` / `getterIndexOfField` | 夹具 `ResolverDeepChildEntity`（三层继承，三层各声明同名字段 `publicField`） | 按名查询该字段；再分别以三层各自声明的 `Field` 对象查询 | 按名命中最新声明（统一索引最小者）；三个 `Field` 对象各返回互不相同的有效索引，且按名索引等于最新声明对应的索引 | 无 | P0 | `【成员访问范围·字段】`同名并存条款 + `【ai-访问器规范】`§2.3 |
| FT-024 | `getterIndexOfField` / `set` / `get` / 特化读写 | 动态类加载器生成 `SameNameDescriptorBaseEntity`：同一声明类含 `public int dup` 与 `public long dup`；`SameNameDescriptorChildEntity` 继承它，使目标字段位于非当前类路由段 | 分别按两个 `Field` 对象和名称 + 类型查询索引；对 `int` 索引写入 `111`，对 `long` 索引写入 `222L`，再用通用与特化入口读回；写入另一组值复核 | 两个字段各得不同有效索引；查询命中自身；读写分别作用于对应字段，`int` 读回 `111`、`long` 读回 `222L`，另一字段不被改写；按名查询返回排序靠前的 `int` 字段索引 | 只修改对应描述符字段 | P0 | `【成员访问范围·字段】`全部实例字段 + `【ai-访问器规范】`§3.1 同源精确映射 |

---

## 二、极端边界测试（EB-001 ~ EB-022）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | 全部读写入口 | 任意有效聚合层实例 | 索引 `-1` | 抛 `IllegalArgumentException`，消息含 `Invalid field index: -1` | 实例不变 | P0 | `【ai-访问器规范】`异常映射 |
| EB-002 | `set` | 字段数为 N 的聚合层实例 | 索引 `N + 999` | 抛 `IllegalArgumentException`，不抛 `ArrayIndexOutOfBoundsException` | 实例不变 | P0 | 同上 |
| EB-003 | `getInt` / `setLong` 等特化入口 | 任意有效聚合层实例 | 越界索引读写 | 均抛 `IllegalArgumentException`，消息与通用入口一致 | 实例不变 | P1 | 同上 |
| EB-004 | `getterIndexOfName` | 任意有效聚合层实例 | 名称参数为 `null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-005 | `of` | 无 | `of(null)` | 抛 `NullPointerException` | 无 | P0 | `【ai-访问器规范】`§3.5 |
| EB-006 | `of` | 无 | `of(int.class)` / `of(String[].class)` | 均抛 `IllegalArgumentException` | 无 | P0 | `【ai-访问器规范】`§3.5 |
| EB-007 | `get` | 夹具 C | 父类字段统一索引正常读取；另取超范围索引读取 | 正确索引读回正确值；超范围值按 EB-001 / EB-002 拦截 | 实例不变 | P1 | `【ai-访问器规范】`§3.1 |
| EB-008 | `FieldAccessors.of` + 读写 | `Field450Entity` / `Field451Entity`（规模边界两侧夹具） | `of(clazz)` 后按名取首 / 末字段索引并读写 | 两侧均返回非空 Optional；首 / 末字段读回写入值；索引连续、准入与异常语义不变 | 只改对应字段 | P2 | `【ai-访问器规范】`§3.1 |
| EB-009 | `getterIndexOfField` / `setterIndexOfField` | 任意有效聚合层实例 | 传入 `null` | 均抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-010 | `setterIndexOfField` | 夹具 `FinalFieldEntity` | 取 `finalField` 反射对象分别查 setter / getter 索引 | setter 返回 `-1`；getter 返回 ≥ 0 | 无 | P1 | `README`final 只读 |
| EB-011 | `getterIndexOfNameAndType` / `setterIndexOfNameAndType` | 任意有效聚合层实例 | 名称或类型参数为 `null`；再以不匹配的字段类型查询 | `null` 抛 `NullPointerException`；类型不匹配返回 `-1` | 无 | P1 | `README`异常访问表 + `【ai-访问器规范】`§2.3 |
| EB-013 | `of` / `getInt` / `setInt` / `get` | 夹具 `ArrayListChildFieldEntity`（继承 `ArrayList`，含 public `own` 与 private `hidden` 字段） | 按名读写 `own`，读 `hidden`，再按名查 `elementData`、`modCount` | 索引只含子类自身字段（`own` 可读写、`hidden` 可读）；继承的 JDK 非 public 字段不入索引，按名查询返回 `-1` | `own` 被写入 | P0 | `README`成员访问范围 + `【ai-访问器规范】`§2.2 |
| EB-014 | `of` | JDK 公开类 `String`（字段全为 private） | 取访问器 | 返回空 Optional，不抛访问异常 | 无 | P1 | `README`异常访问表（`of()` 行） |
| EB-015 | `of` / `getInt` / `setInt` | JDK 公开类 `java.awt.Point` | 按名读取 `x`、`y`，再写入 `x` | 只索引 public 字段，经 public 模式字节码读写（失败才回退 `publicLookup`）：读得 1、2，写入后目标实例 `x` 为 9 | 目标实例被写入 | P0 | `README`成员访问范围 |
| EB-016 | `of` / `get` / `set` | 夹具 `JdkChildArrayListDtoEntity`、`JdkChildHashMapDtoEntity`、`JdkChildThreadDtoEntity`（继承 JDK 公开类并含自有 `label` 字段与 getter / setter） | 取三者的访问器；按名读写 `label`；按名查继承的 JDK 字段 | 三者均为非空 Optional，不抛 `IllegalStateException`；`label` 可读写；继承的 JDK 字段不入索引，按名查询返回 `-1` | 无 | P0 | `README` 成员访问范围 + `【ai-访问器规范】`§2.2 |
| EB-017 | 三域 `of` 与类卸载 | 由隔离 `ClassLoader` 定义的夹具副本，建立字段 / 方法 / 构造器访问器并写入一次字段 | 丢弃全部强引用后反复触发 GC | 目标 Class 与其 `ClassLoader` 的弱引用均被清除：弱键弱值缓存、解析缓存与生成的隐藏类都不阻止卸载 | 无 | P1 | `【ai-访问器规范】`§2.2 缓存与类卸载、M-INV-11 |
| EB-018 | 三域 `of` | 目标 Class 存活、访问器值无强引用 | 取三域访问器后触发 GC，再重复取三次 | 重建前后成员名序列、关键索引、查询与一次读写结果一致；不承诺实例身份（`README` 不承诺实例身份，此处为弱值回收后重建数据一致的回归证据） | 无 | P2 | `【ai-访问器规范】`§2.2、M-INV-11 |
| EB-019 | 接口分层 | `FieldAccessors`、`RawFieldInvoker`、`FieldVarHandleInvoker`、字节码生成类 | 检查接口可赋值关系，并取 `AllTypesFieldTestEntity` 的字节码基础 invoker | `FieldAccessors` 可赋给 `FieldInvoker`；`FieldInvoker` 为 `sealed` 且 permits 仅 `FieldAccessors`；基础实现与 `RawFieldInvoker` 均不可赋给 `FieldInvoker`；生成类只实现机制接口 | 无 | P1 | `【ai-访问器规范】`M-INV-10 |
| EB-020 | `get` / `set` + 字节码基础 invoker | 夹具 `ShardedFieldEntity`（40 个 `int` 字段：8 个可写 + 32 个 final；通用 get / set 单片体估算均超 `FreqInlineSize`，字节码路径必然分片） | 对可写段索引 `set` 后 `get`；对 final 段全部索引 `get`，再以同一索引 `set` | 40 个索引 `get` 均成功，final 段读得初值；可写段写入后读回一致；final 段 `set` 抛 `IllegalArgumentException`，消息含 `Invalid field index: <index>` | 只改可写字段 | P1 | `【ai-访问器规范】`§3.1 分片、`README`final 只读 |
| EB-021 | `get` / `set` + 字节码基础 invoker | 夹具 `AllFinalShardedFieldEntity`（30 个 final 字段、无可写字段；通用 set 单片体估算超 `FreqInlineSize` 但可写字段数为 0） | 对全部索引 `get`；再以同一索引 `set` | 全部索引 `get` 成功并读得初值；`setterIndexOfName` 均为 `-1`；任意索引 `set` 抛 `IllegalArgumentException`，消息含 `Invalid field index: <index>` | 实例不变 | P1 | `【ai-访问器规范】`§3.1 分片与无写入位置 |
| EB-022 | `ofPublic` + `of` / `get` | JDK 公开类 `java.awt.Point`；`publicLookup` 句柄视图作对照 | 取 public 模式字节码基础 invoker 与聚合访问器；核对聚合层路由到的实例；在同一局部索引上分别经两种实现读取 | public 模式字节码实例非 `null` 且为隐藏类；聚合访问器路由到同一实例；同一局部索引在 public 字节码与 public 句柄视图上读到同一字段值（`x` 得 1、`y` 得 2） | 无 | P0 | `【ai-访问器规范】`§2.2、§3.1 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `FieldAccessorsTest` | `bytebean-core/src/test/java/.../core/FieldAccessorsTest.java` | FT-001 ~ FT-024 |
| `FieldAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-022 |

夹具归属：`fixtures/field/Field450Entity`、`Field451Entity` 为规模边界静态夹具，`fixtures/field/ShardedFieldEntity` 为分片夹具（EB-020），`fixtures/field/AllFinalShardedFieldEntity` 为全 final 分片夹具（EB-021）；FT-021 使用 `fixtures/field/SameNameDiffTypeParentEntity` / `SameNameDiffTypeChildEntity`；FT-022 复用 `fixtures/resolver/ResolverDeepChildEntity`（三层同名字段）；FT-024 因 Java 源码不能声明同名字段，由 `fixtures/field/SameNameDescriptorFieldGenerator` 用 ASM 动态生成 `SameNameDescriptorBaseEntity` / `SameNameDescriptorChildEntity` 字节码并在独立类加载器中定义；其余复用 `fixtures/field/` 现有实体，读写方法由 Lombok `@Data` / `@Getter` / `@Setter` 生成。

---

## 四、业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| ORM 跨继承层实体字段读写 | FT-010 ~ FT-014 | 统一索引可访问父类字段；两路径结果一致 |
| 按字段名绑定配置或 JSON 属性 | FT-006 ~ FT-009、EB-004 | 名称查询返回索引或 `-1`；final setter 索引 `-1` |
| 框架已持有字段对象时绑定读写 | FT-017 ~ FT-019、EB-009、EB-010 | 反射对象精确查询；遮蔽字段各占独立索引 |
| 框架重复获取访问器与回退 | FT-002、FT-003、FT-020 | 缓存不承诺同一实例；回退不改变对外 API |

### 业务测试点映射（BT → 用例）

依据 [`FieldAccessors业务测试分析文档.md`](./FieldAccessors业务测试分析文档.md)；`BT-001 ~ BT-017` 全部覆盖，映射见下表。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 按目标类型取得访问器并读写 | FT-001、FT-010 ~ FT-014 | 取得访问器、查询编号、读写闭环 |
| BT-002 读取与写入位置查询差异 | FT-006 ~ FT-009 | final 只读位置差异 |
| BT-003 继承链统一位置空间 | FT-010 ~ FT-012、FT-014 | 父类字段经统一索引读写 |
| BT-004 同名字段遮蔽后位置归属 | FT-015、FT-019、FT-021、FT-022 | 按名命中子类，父类字段对象可精确命中；三层同名时按名命中最新声明 |
| BT-005 只读字段查询与写入拒绝 | FT-008、FT-009、EB-010、EB-020、EB-021 | final setter 索引 `-1`；分片后 final 段写入被拒；全 final 类无写入分支 |
| BT-006 不参与字段查询落空（仅 static） | FT-002、FT-007 | static 不入索引、名称未命中返回 `-1` |
| BT-007 临时字段按普通字段处理 | FT-016 | transient 进入索引且可读写 |
| BT-008 大规模字段等价读写 | FT-004、FT-005、EB-008、EB-020 | 规模边界两侧行为等价；分片后全部索引仍可读 |
| BT-009 同一目标类型访问器复用 | FT-003 | 缓存语义 |
| BT-010 无可访问字段目标类型 | FT-002 | 返回空 Optional |
| BT-011 非法位置编号与类型不符 | EB-001 ~ EB-004、EB-011 | 索引负数 / 越界、名称为空、类型不匹配 |
| BT-012 不支持的目标类型 | EB-005、EB-006 | `null` / 基础类型 / 数组 |
| BT-013 按字段对象本身定位位置 | FT-017 ~ FT-019、EB-009、EB-010 | 反射对象精确匹配 |
| BT-014 访问实现回退与最终失败 | FT-020 | 字节码失败 / 评分超阈值回退 VarHandle，最终失败空 Optional |
| BT-016 未开放模块与 JDK 公开类的字段访问 | EB-013 ~ EB-016 | 继承 `ArrayList` 只索引子类自身字段；字段全 private 的 JDK 类返回空 Optional；JDK 公开类的 public 字段优先经 public 模式字节码读写，失败才回退 `publicLookup` 句柄 |
| BT-017 同一声明类型内同名不同形态字段 | FT-024 | 两个字段各占独立索引，按 `Field` 精确路由，读写不串字段 |
