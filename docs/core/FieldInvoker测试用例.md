# FieldInvoker 测试用例

## 〇、定位、依据与公共约定

### 0.1 定位与权威性

- 本文档是 `FieldInvoker` / `FieldInvokerFactory` 测试用例的**唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
- 测试代码的类名、包路径、拆分方式以 `docs/测试规范.md` 为准；**测试代码中的用例、预期与编号以本文档为准**。
  两者冲突时，先修测试代码，不得反向修改本文档的预期来迁就实现（例外见附录 C「已知实现差异」的登记项）。
- 本文档只承载**镜像测试**两类用例：完整功能测试（`FT-xxx`）与极端边界测试（`EB-xxx`）；
  领域功能测试（`DF-xxx`）与 jmh 性能测试（`PF-xxx`）用例按需另立文档。
- 本文档不含任何实现代码，也不承担接口设计职责；实现与本文档的差异按附录 C 登记与跟踪。

### 0.2 依据分层

README 的「操作规则 · 字段操作规则」**只约束访问契约**，共五部分，本文档逐条同步、不得偏离：

1. 统一字段索引空间，以及读写权限在字段收集阶段一次性计算为 `FieldAccess(field, writable)` 并统一消费；
2. 字段类型表：哪些字段可读、可写；
3. 非法索引 / 非法写入的异常约定（统一 `IllegalArgumentException`，不用 `IndexOutOfBoundsException`）；
4. 写入拦截的「索引查询阶段」与「运行时」两层；
5. `final` 字段可读不可写的说明。

除上述五部分外的具体行为（查询语义、索引分配规则、类型不匹配、`null`、阈值与回退、缓存、空字段类等）
**不在 README 字段操作规则的范围内，由本文档约定**。

| 标注 | 含义 | 说明 |
| :--- | :--- | :--- |
| `【README·权限】` | README「字段操作规则」的上述五部分条款 | 访问契约维度，用例属契约测试，实现不得偏离 |
| `【README·其他】` | README 其他章节（索引机制、策略选择、缓存机制等） | 架构与策略维度 |
| `【本文档约定】` | 本文档定义的测试契约 | README 未约束该维度，测试一律以本文档为准 |

### 0.3 公共约定

1. 字段索引是 ByteBean 定义的成员下标（非 JVM 数组下标）；非法索引与非法写入统一抛 `IllegalArgumentException`，
   不使用 `IndexOutOfBoundsException`，与字节码路径（`AsmUtil.throwIAEForField`）保持一致。`【README·权限】`
2. 字段查询不到（字段名不存在）或字段不可写（如 `final`）时，`getFieldGetterIndex` / `getFieldSetterIndex` 返回 `-1`
   （对应 `ExceptionCode.INVALID_INDEX`），这就是**写入拦截的第 1 层（索引查询阶段）**；
   `getFieldGetterIndexOrThrow` / `getFieldSetterIndexOrThrow` 分别抛
   `IllegalArgumentException("Cannot get field: " + name)` / `IllegalArgumentException("Cannot set field: " + name)`。
   `【README·权限】`（返回 `-1` 部分）+ `【本文档约定】`（严格查询的消息文案）
3. getter 与 setter 共用同一份字段索引空间：「可读」由字段是否进入索引空间决定，「可写」单独判定；
   因此 `final` 字段可读不可写。`【README·权限】`
4. 索引分配：先按字段名，再按类型描述符；从 `0` 开始连续分配，无跳号、无重复。`【README·其他】`
5. 两条实现路径：字节码路径（字段数 ≤ 500）与 Handle 路径（字段数 > 500）。
   除「特化入口的字段类型不匹配」（第 2.2 节）与「空字段类直接调用实现类」（FT-043、EB-051）外，
   同一条用例在两条路径上的预期一致。`【README·其他】`
6. 特化入口（`getX` / `setX`）与通用入口（`get` / `set`）的类型处理契约不同：
   - **特化入口**：索引对应的字段类型属于该入口的契约，字段类型与特化类型不一致 = **非法索引类错误** → `IllegalArgumentException`（第 2.2 节）。
   - **通用入口**：不约束字段类型（一律 `Object`），仅当**值**在运行时强转失败时由 JVM 抛出 `ClassCastException`（第 2.3 节）。
   `【本文档约定】`
7. 本文档所有用例默认以**单线程**执行；并发场景不属字段访问器的用例范围。
8. 字段的读写权限在**字段收集阶段一次性计算**为 `FieldAccess(field, writable)`，所有 invoker 与字节码生成器
   统一消费，不再各自判断；因此同一字段在字节码路径与 Handle 路径上的可读 / 可写判定必须一致。
   `【README·权限】`
9. 写入拦截的**第 2 层在运行时**：字节码生成的 setter 对不可写索引跳 `default` 抛 `IllegalArgumentException`；
   VarHandle 路径对不可写索引同样抛 `IllegalArgumentException`。`【README·权限】`

### 0.4 用例归属与拆分

| 类型 | 编号 | 承载测试文件 | 说明 |
| :--- | :--- | :--- | :--- |
| 完整功能测试 | `FT-xxx` | `invoker/field/FieldByteCodeInvokerTest`、`invoker/field/FieldVarHandleInvokerTest` | 镜像测试，同一条用例在两文件各写一次、编号相同 |
| 极端边界测试 | `EB-xxx` | `invoker/field/FieldByteCodeInvokerBoundaryTest`、`invoker/field/FieldVarHandleInvokerBoundaryTest` | 同上 |
| 工厂职责用例（策略选择、缓存、空字段） | `FT-039` ~ `FT-043` | `FieldInvokerFactoryTest` | 属工厂 / 策略职责，不在两条路径镜像文件中重复承载 |

- 拆分规则遵循 `docs/测试规范.md` 第 4 节：完整功能测试断言「规则是否成立」，极端边界测试断言「边界是否被正确拦截 / 处理」，
  同一行为不在两类中重复断言（例如 `final` 字段 setter 索引为 -1 只在 FT-025 断言）。
- 字段权限规则另由领域功能测试 `invoker/field/scenario/FieldInheritanceRulesTest` 从**规则维度**覆盖，其编号按 `DF-xxx` 另行登记，不在本文档范围。

### 0.5 编号维护约定

- 用例编号一经登记**不再变更、不复用**；新增用例在所属分组内追加编号（如 FT-044、EB-048）。
- 用例编号写入测试方法 Javadoc，与本文档逐条对照（`docs/测试规范.md` 第 3 节）。
- 删除或废弃的编号在附录 C 登记，不得直接抹除。

---

## 一、测试夹具

夹具按 `docs/测试规范.md` 第 5 节要求放在 `...core.fixtures.field` 包，声明为 `public`，
命名 `XxxEntity`（不得以 `Test` 开头或结尾），**禁止内联在测试类中**。

| 夹具 | 描述 |
| :--- | :--- |
| A `AllTypesFieldTestEntity` | 当前类**包私有（default）**字段：8 种基本类型（boolean、byte、short、int、long、float、double、char）+ 两个引用类型（String、Integer），共 10 个 |
| B `ParentEntity` | 当前类字段：`public` 两个（`publicField` 初值 `"parent-public"`、`publicOnly` 初值 `"parent-public-only"`）、`protected int protectedField`（初值 10）、`default String defaultField`（初值 `"parent-default"`）、`private String privateField`、`public final int finalField`（初值 42）、`static String parentStaticField`、`transient String parentTransientField` |
| C `ChildEntity extends ParentEntity` | 当前类 `private String childField`（初值 `"child"`）+ 与父类同名的 `public String publicField`（初值 `"child-public"`，遮蔽父类同名字段） |
| D `PrivateFieldEntity` | 当前类 `private String name` + `private int age` |
| E `FinalFieldEntity` | 当前类 `final int finalField`（初值 100）+ 普通 `int normalField` |
| F `ModifierFieldEntity` | 当前类 `static int staticField` + `transient int transientField` + 普通 `int normalField` |
| G `OuterEntity.InnerEntity` | 非静态内部类：隐含编译器生成的 synthetic final 字段 `this$0`，**另含至少一个普通实例字段**（如 `int x`）。若不另含普通字段，该类无可用字段，`of()` 返回 `null`（见 FT-043），FT-022 将无法执行 |
| H `EmptyFieldEntity` | 不含任何实例字段（仅 `static int onlyStatic`） |
| I `LargeFieldsEntity` | 字段数超过阈值（1000 个 `Integer` 字段 `field1`…`field1000`） |
| J `ThresholdFieldsEntity` | 字段数恰好等于阈值（500 个 `Integer` 字段 `field1`…`field500`） |
| K `SameNameDiffTypeChildEntity extends SameNameDiffTypeParentEntity` | 父类 `public String dup`（初值 `"parent-dup"`）、子类 `public int dup`（初值 7），同名但类型不同 |

**夹具 A 的字段索引分配**（字段名均不重复，故类型描述符不参与区分）

| 索引 | 字段名 | 类型 |
| :--- | :--- | :--- |
| 0 | booleanField | boolean |
| 1 | byteField | byte |
| 2 | charField | char |
| 3 | doubleField | double |
| 4 | floatField | float |
| 5 | intField | int |
| 6 | integerField | Integer |
| 7 | longField | long |
| 8 | shortField | short |
| 9 | stringField | String |

**夹具 C 的字段索引空间**（目标类 C，按字段名升序）

| 字段名 | 声明类 | 是否入索引 | 可写 |
| :--- | :--- | :--- | :--- |
| childField | C（private） | ✅ | ✅ |
| defaultField | B（default） | ✅ | ✅ |
| finalField | B（final） | ✅ | ❌ |
| parentStaticField | B（static） | ❌ | ❌ |
| parentTransientField | B（transient） | ❌ | ❌ |
| privateField | B（private） | ❌ | ❌ |
| protectedField | B（protected） | ✅ | ✅ |
| publicField | C（遮蔽 B 同名） | ✅（保留 C） | ✅ |
| publicOnly | B（public） | ✅ | ✅ |

---

# 第一部分 · 完整功能测试

覆盖字段访问的正常路径与全部规则，用例编号 `FT-xxx`。

## 1.1 字段索引与查询

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-001 | 可写字段 getter / setter 索引一致 | 夹具 D，分别取 `age` 的 getter 索引与 setter 索引 | 两者相等且 ≥ 0 | `【README·权限】`统一字段索引空间 |
| FT-002 | getter 查询存在字段返回有效索引 | 夹具 A，取 `intField` 的 getter 索引 | 返回 ≥ 0 的索引 | `【README·其他】`索引机制 |
| FT-003 | setter 查询可写字段返回有效索引 | 夹具 A，取 `intField` 的 setter 索引 | 返回 ≥ 0 的索引 | `【README·权限】`写入拦截第 1 层 |
| FT-004 | 查询不存在字段返回 -1 | 夹具 A，对不存在的字段名查询 getter / setter 索引 | 均返回 `-1` | `【README·权限】` |
| FT-005 | getter 严格查询不存在字段抛异常 | 夹具 A，`getFieldGetterIndexOrThrow("notExist")` | 抛 `IllegalArgumentException`，消息含 `Cannot get field` | `【README·权限】`+ `【本文档约定】`消息文案 |
| FT-006 | setter 严格查询不存在字段抛异常 | 夹具 A，`getFieldSetterIndexOrThrow("notExist")` | 抛 `IllegalArgumentException`，消息含 `Cannot set field` | `【README·权限】`+ `【本文档约定】`消息文案 |
| FT-007 | 严格查询命中与普通查询一致 | 夹具 A，`intField` 的严格 getter 索引 vs 普通 getter 索引 | 两者相等 | `【README·其他】`索引机制 |

## 1.2 字段权限采集

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-008 | 当前类 public 字段可读可写 | 以夹具 C 为目标类，读 `publicField` 后写入新值 | 读得 `"child-public"`；写入后 `C.publicField` 变为新值 | `【README·权限】` |
| FT-009 | 当前类 protected 字段可读可写 | 以夹具 B 为目标类，读写 `protectedField` | 读得 10，写入 20 后读得 20 | `【README·权限】` |
| FT-010 | 当前类 default（包私有）字段可读可写 | 夹具 A，读写 `intField` | 读写成功 | `【README·权限】`（前提：夹具 A 字段必须为包私有；若夹具改为 `public`，本用例不再覆盖 default） |
| FT-011 | 当前类 private 字段可读可写 | 夹具 D，`set` / `get` `name`，`setInt` / `getInt` `age` | 读写成功 | `【README·权限】`（NESTMATE 隐藏类或 `privateLookup`） |
| FT-012 | 父类 public 字段可读可写 | 以夹具 C 为目标类，读写 `publicOnly` | 读得 `"parent-public-only"`，写入后 `child.publicOnly` 变化 | `【README·权限】` |
| FT-013 | 父类 protected 字段可读可写 | 以夹具 C 为目标类，读写 `protectedField` | 读得 10，写入 11 后读得 11 | `【README·权限】` |
| FT-014 | 父类 default 字段可读可写 | 以夹具 C 为目标类，读写 `defaultField` | 读得 `"parent-default"`，写入后 `child.defaultField` 变化 | `【README·权限】` |
| FT-015 | 父类 private 字段不可读 | 以夹具 C 为目标类，`getFieldGetterIndex("privateField")` | 返回 `-1` | `【README·权限】`（JVM nest 不跨继承链） |
| FT-016 | 父类 private 字段不可写 | 以夹具 C 为目标类，`getFieldSetterIndex("privateField")` | 返回 `-1` | `【README·权限】` |
| FT-017 | 父类 private 字段严格查询抛异常 | 以夹具 C 为目标类，`getFieldGetterIndexOrThrow("privateField")` | 抛 `IllegalArgumentException`，消息含 `Cannot get field` | `【README·权限】`+ `【本文档约定】`消息文案 |
| FT-018 | 同名字段读优先子类 | 以夹具 C 为目标类，读取 `publicField` | 返回子类字段值 `"child-public"` | `【本文档约定】`索引按字段名唯一映射，保留子类声明 |
| FT-019 | 同名字段写只影响子类 | 以夹具 C 为目标类，向 `publicField` 索引写入新值 | `C.publicField` 变化；`((B) child).publicField` 仍为 `"parent-public"` | 同上 `【本文档约定】` |
| FT-020 | static 字段不进索引 | 夹具 F，查询 `staticField` | getter / setter 索引均 `-1` | `【README·权限】` |
| FT-021 | transient 字段不进索引 | 夹具 F，查询 `transientField` | getter / setter 索引均 `-1` | `【README·权限】` |
| FT-022 | synthetic 字段不进索引 | 夹具 G，查询 `this$0` | getter / setter 索引均 `-1` | `【README·权限】`（夹具 G 须另含普通实例字段，否则工厂返回 `null`，见 FT-043） |
| FT-023 | 父类链字段整体可访问 | 以夹具 C 为目标类，查询 `childField` / `protectedField` / `defaultField` / `publicOnly` | 均返回 ≥ 0 的有效索引 | `【README·权限】`（权限表对「父类 public / protected / default」均判可读可写） |
| FT-044 | 父类 static / transient 字段不进索引 | 以夹具 C 为目标类，查询 `parentStaticField` / `parentTransientField` 的 getter 与 setter 索引 | 4 次查询均返回 `-1` | `【README·权限】`（static / transient 行不区分声明类） |

## 1.3 final 字段只读

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-024 | final 字段可读 | 夹具 E，用 `finalField` 的 getter 索引调用 `getInt` | 返回初值 100 | `【README·权限】` |
| FT-025 | final 字段 setter 索引为 -1 | 夹具 E，`getFieldSetterIndex("finalField")` | 返回 `-1` | `【README·权限】`写入拦截第 1 层 |
| FT-026 | final 字段运行时写被拦截（字节码路径） | 夹具 E，用 getter 索引调用 `setInt` | 抛 `IllegalArgumentException` | `【README·权限】`写入拦截第 2 层 |
| FT-027 | final 字段运行时写被拦截（Handle 路径） | 夹具 E，用 `FieldVarHandleInvoker` 对该索引调用 `setInt` | 抛 `IllegalArgumentException` | `【README·权限】`写入拦截第 2 层 |
| FT-028 | 父类 final 字段可读不可写 | 以夹具 C 为目标类，读 `finalField` 后尝试写 | 读得 42；`getFieldSetterIndex` 返回 `-1`；用 getter 索引写入抛 `IllegalArgumentException` | `【README·权限】` |

## 1.4 基本类型专用 API 读写

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-029 | 8 种基本类型专用 API 往返一致 | 夹具 A，对 boolean / byte / short / int / long / float / double / char 字段分别用 `setX` 写入、`getX` 读取 | 读取值与写入值一致 | `【README·其他】`基本类型专用 API |
| FT-030 | Object 路径读写基本类型字段 | 夹具 A，用 `set` / `get` 操作 `intField` | 读写成功（写入自动装箱、读取自动拆箱） | `【README·其他】`快速上手示例 |
| FT-031 | 专用 API 与 Object API 混用同一字段 | 夹具 A，交替使用 `set` / `setInt` 与 `get` / `getInt` 操作 `intField` | 两次读取结果一致 | `【README·其他】`基本类型专用 API |
| FT-032 | 全字段顺序写入后顺序读取 | 夹具 A，按字段依次写入后再依次读取 | 每个字段读回值与写入值一致 | `【本文档约定】` |

## 1.5 引用类型与装箱

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-033 | 引用类型字段读写 | 夹具 A，用 `set` / `get` 读写 `stringField` | 读回值与写入值一致，且直接访问底层字段可见 | `【README·其他】`快速上手示例 |
| FT-034 | 引用类型字段设 null 后可再写 | 夹具 A，对 `stringField` 先写 `null` 再写新值 | 先读回 `null`，再读回新值 | `【本文档约定】``set` 的 value 允许为 `null` |
| FT-035 | Integer 引用字段装箱值往返 | 夹具 A，对 `integerField` 写入若干 Integer 值 | 读回值一致且运行时类型为 `Integer` | `【本文档约定】``get` 返回 `Object` |

## 1.6 字段排序与索引分配

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-036 | 字段按名称升序分配索引 | 夹具 A，逐字段查询 getter 索引 | 索引 0..9 依次为 `booleanField`、`byteField`、`charField`、`doubleField`、`floatField`、`intField`、`integerField`、`longField`、`shortField`、`stringField` | `【README·其他】`索引机制（先名称、再类型描述符） |
| FT-037 | 连续索引无空洞 | 夹具 A，取全部字段索引 | 索引集合恰为 {0..9}，无重复、无跳号 | `【README·其他】`连续索引分配 |
| FT-038 | 索引稳定可重复查询 | 夹具 A，对同一字段多次查询索引 | 每次返回相同索引 | `【本文档约定】`同一目标类的索引空间跨调用一致 |

## 1.7 策略选择、缓存与空字段（归属 `FieldInvokerFactoryTest`）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-039 | 字段数 ≤ 500 走字节码策略 | 夹具 A，`FieldByteCodeInvoker.of(A)` 非 null，并经 `FieldInvokerFactory.of(A)` 读写 `intField` | 字节码调用器可用，读写正常 | `【README·其他】`策略选择 |
| FT-040 | 字段数 > 500 回退 Handle 策略 | 夹具 I（1000 字段），`FieldByteCodeInvoker.of(I)`；再经 `FieldInvokerFactory.of(I)` 读写 `field1` | 字节码调用器返回 `null`；工厂自动回退到 Handle 路径且读写正常 | `【README·其他】`超过阈值回退 |
| FT-041 | 两条策略路径结果一致 | 夹具 A，分别用 `FieldByteCodeInvoker` 与 `FieldVarHandleInvoker` 读写同一批字段 | 读回值完全一致（两条路径共用同一份索引空间） | `【README·其他】`统一索引空间 |
| FT-042 | 工厂按目标类缓存 | 夹具 A，连续两次 `FieldInvokerFactory.of(A)` | 返回同一实例 | `【README·其他】`缓存机制 |
| FT-043 | 无可访问字段时工厂返回 null | 夹具 H，`FieldInvokerFactory.of(H)` 与 `FieldByteCodeInvoker.of(H)` | 均返回 `null` | `【本文档约定】`（备注：`FieldVarHandleInvoker.of(H)` 直接调用会返回字段数为 0 的访问器，属实现差异，见 EB-051） |

---

# 第二部分 · 极端边界情况测试

覆盖异常、越界、类型不符与极端取值，用例编号 `EB-xxx`。

## 2.1 非法索引（两路径一致）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-001 | 索引为 -1 | 夹具 A，以 -1 作为索引执行读 / 写（含全部基本类型方法） | 抛 `IllegalArgumentException` |
| EB-002 | 索引等于字段总数（越界） | 夹具 A，以字段总数 10 作为索引执行读 / 写 | 抛 `IllegalArgumentException` |
| EB-003 | 索引为最小整型 | 夹具 A，以 `Integer.MIN_VALUE` 作为索引读取 | 抛 `IllegalArgumentException` |
| EB-004 | 索引为最大整型 | 夹具 A，以 `Integer.MAX_VALUE` 作为索引读取 | 抛 `IllegalArgumentException` |
| EB-005 | 异常类型不是 IndexOutOfBoundsException | 夹具 A，触发越界访问并断言异常类型 | 异常为 `IllegalArgumentException`，不是 `IndexOutOfBoundsException` |
| EB-006 | 异常消息可读 | 夹具 A，触发越界访问并捕获异常 | 消息非空且包含索引值（两路径均为 `Invalid field index: <index>`） |

## 2.2 特化入口的字段类型不匹配（两路径一致断言）

> **契约（本组用例统一断言 `IllegalArgumentException`）**：特化入口（`getInt` / `setInt` / `getBoolean`…）以
> 「索引对应字段的类型」为前提；字段类型与特化类型不一致时属**非法索引类错误**，统一抛 `IllegalArgumentException`，
> 字节码路径的 `default` 分支即此语义（消息为 `Invalid field index: <index>`）。`【本文档约定】`
>
> **已知实现差异（用例保持严格断言，不得放宽）**：Handle 路径（`FieldVarHandleInvoker`）当前只校验索引边界与可写性，
> 未做字段类型校验 —— `getX` 在拆箱处抛 `ClassCastException`，`setX` 在方法类型适配处抛 `WrongMethodTypeException`。
> 因此本组用例在 `FieldVarHandleInvokerBoundaryTest` 中**预期失败**，用于暴露该实现缺陷；实现补齐校验后无需修改本文档即应全绿。
> 详见附录 C。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-007 | `getInt` 访问 byte 字段 | 夹具 A，对 `byteField` 索引调用 `getInt` | 抛 `IllegalArgumentException` |
| EB-008 | `getByte` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getByte` | 抛 `IllegalArgumentException` |
| EB-009 | `getShort` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getShort` | 抛 `IllegalArgumentException` |
| EB-010 | `getLong` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getLong` | 抛 `IllegalArgumentException` |
| EB-011 | `getFloat` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getFloat` | 抛 `IllegalArgumentException` |
| EB-012 | `getDouble` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getDouble` | 抛 `IllegalArgumentException` |
| EB-013 | `getBoolean` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getBoolean` | 抛 `IllegalArgumentException` |
| EB-014 | `getChar` 访问 int 字段 | 夹具 A，对 `intField` 索引调用 `getChar` | 抛 `IllegalArgumentException` |
| EB-015 | 专用 API 访问引用类型字段 | 夹具 A，对 `stringField` 索引调用任一 `getX` | 抛 `IllegalArgumentException` |
| EB-016 | `setInt` 访问非 int 字段 | 夹具 A，对 `byteField` / `stringField` 索引调用 `setInt` | 抛 `IllegalArgumentException` |
| EB-017 | `setByte` 访问非 byte 字段 | 夹具 A，对 `intField` / `stringField` 索引调用 `setByte` | 抛 `IllegalArgumentException` |
| EB-018 | 各基本类型 `setX` 类型不匹配 | 夹具 A，对 `intField` 逐一用 `setShort` / `setLong` / `setFloat` / `setDouble` / `setBoolean` / `setChar` 访问 | 抛 `IllegalArgumentException` |

## 2.3 通用入口的值类型不兼容（两路径一致）

> 通用入口 `set(int, Object, Object)` 不约束字段类型，类型不兼容由 JVM 强制转换失败暴露，预期 `ClassCastException`。`【本文档约定】`

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-052 | 向基本类型字段写入类型不兼容的值 | 夹具 A，对 `intField` 索引调用 `set(index, entity, "not-an-Integer")` | 抛 `ClassCastException` |
| EB-053 | 向引用类型字段写入类型不兼容的值 | 夹具 A，对 `stringField` 索引调用 `set(index, entity, 123)` | 抛 `ClassCastException` |

## 2.4 数值边界与特殊值

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-019 | byte 边界 | 夹具 A，对 `byteField` 写入最小值、最大值、0、-1 | 读回值一致 |
| EB-020 | short 边界 | 夹具 A，对 `shortField` 写入最小值、最大值、0、-1 | 读回值一致 |
| EB-021 | int 边界 | 夹具 A，对 `intField` 写入最小值、最大值、0、-1 | 读回值一致 |
| EB-022 | long 边界 | 夹具 A，对 `longField` 写入最小值、最大值、0、-1 | 读回值一致 |
| EB-023 | float 极值 | 夹具 A，对 `floatField` 写入最小正数与最大有限值 | 读回值一致 |
| EB-024 | float 正负无穷 | 夹具 A，对 `floatField` 写入正无穷、负无穷 | 读回值判为无穷且符号正确 |
| EB-025 | float NaN | 夹具 A，对 `floatField` 写入 NaN | 读回值判为 NaN |
| EB-026 | float 零与负零、最小规格化数 | 夹具 A，对 `floatField` 写入 0.0、-0.0、最小规格化数 | 读回值按 `Float.compare` 语义一致（可区分 -0.0 与 0.0） |
| EB-027 | double 全量特殊值 | 夹具 A，对 `doubleField` 写入最小/最大值、正负无穷、NaN、正负零、最小规格化数 | NaN / 无穷按判定方法断言，其余按 `Double.compare` 语义一致 |
| EB-028 | char 边界 | 夹具 A，对 `charField` 写入最小值、最大值、`\u0000` | 读回值一致 |
| EB-029 | char Unicode | 夹具 A，对 `charField` 写入 `'中'`、`\uFFFF`、`\u1234` | 读回值一致 |
| EB-030 | boolean 两态 | 夹具 A，对 `booleanField` 写入 true、false | 读回值一致 |
| EB-031 | String 空串与空白 | 夹具 A，对 `stringField` 写入空串、单空格 | 读回值一致 |
| EB-032 | String 特殊字符 | 夹具 A，对 `stringField` 写入换行、制表、反斜杠、双引号 | 读回值一致（无转义） |
| EB-033 | String 中文与字面 null 文本 | 夹具 A，对 `stringField` 写入中文、字符串 `"null"` | 读回值一致（与 `null` 值区分） |
| EB-034 | Integer 装箱边界 | 夹具 A，对 `integerField` 写入最小值、最大值、0、-1 | 读回值一致且类型为 `Integer` |

## 2.5 null 实例与 null 值（两路径一致）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-035 | 读引用字段时实例为 null | 夹具 A，对 `stringField` 以 null 实例调用 `get` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-036 | 读基本类型字段时实例为 null | 夹具 A，对 `intField` 以 null 实例调用 `getInt` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-037 | 写引用字段时实例为 null | 夹具 A，对 `stringField` 以 null 实例调用 `set` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-038 | 写基本类型字段时实例为 null | 夹具 A，对 `intField` 以 null 实例调用 `setInt` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-039 | 向基本类型字段写入 null 值 | 夹具 A，对 `intField` 索引以通用入口 `set(index, entity, null)` | 抛 `NullPointerException`（拆箱失败） | `【本文档约定】` |
| EB-040 | 向引用字段写入 null 值 | 夹具 A，对 `stringField` 写入 null | 读回 `null`，不抛异常 | `【本文档约定】``set` 的 value 允许为 `null` |

## 2.6 极端访问序列

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 |
| :--- | :--- | :--- | :--- |
| EB-041 | 高强度连续读写 | 夹具 A，对 `intField` 连续读写 1000 次 | 每次读回值与当次写入值一致 |
| EB-042 | 超高强度连续读写 | 夹具 A，对 `intField` 连续读写 10000 次 | 每次读回值与当次写入值一致 |
| EB-043 | 重复写入相同值 | 夹具 A，对 `intField` 连续写入同一个值 100 次 | 每次读回值一致 |
| EB-044 | 全字段顺序访问 | 夹具 A，按索引升序写入后按同一顺序读取 | 每字段读回值正确 |
| EB-045 | 全字段逆序访问 | 夹具 A，按索引降序写入后按同一顺序读取 | 每字段读回值正确 |
| EB-046 | 多字段交替访问 | 夹具 A，交替访问 `intField` 与 `stringField` | 两字段互不干扰，读回值正确 |
| EB-047 | 多实例相互独立 | 夹具 A，同一访问器对两个实例分别写入不同值 | 两实例读回各自的值，互不影响 |

## 2.7 阈值与索引空间边界

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-048 | 字段数恰好等于阈值 500 | 夹具 J（恰好 500 字段），`FieldByteCodeInvoker.of(J)`；再经工厂读写 `field1` / `field250` / `field500` | 字节码调用器生成成功（不触发回退）；首、中、末字段读写正确；可查询到的索引集合恰为 {0..499} | `【README·其他】`阈值上界 + 连续索引 |
| EB-049 | 同名但类型不同的字段 | 夹具 K（子类 `public int dup` 遮蔽父类 `public String dup`），查询 `dup` 的 getter 索引并读取 | 索引空间中 `dup` 只出现 1 次（保留子类 int 字段），读取得 7；父类 String `dup` 不进入索引空间 | `【本文档约定】`同名去重按字段名（而非「名称 + 类型描述符」） |
| EB-050 | 字段名为 null / 空串 | 夹具 A，`getFieldGetterIndex(null)`、`getFieldGetterIndex("")`、`getFieldGetterIndexOrThrow(null)` | 前两次返回 `-1`（不抛 `NullPointerException`）；第三次抛 `IllegalArgumentException`，消息含 `Cannot get field: null` | `【本文档约定】` |
| EB-051 | 无字段类的 Handle 访问器 | 夹具 H，`FieldVarHandleInvoker.of(H)` 后以索引 0 读取 | 访问器可创建但字段数为 0，任意索引（含 0）抛 `IllegalArgumentException` | `【README·权限】`非法索引 → IAE + `【本文档约定】`返回空访问器 |

---

## 附录 A · README「字段操作规则」覆盖对照

| README 字段操作规则条款 | 对应用例 | 覆盖 |
| :--- | :--- | :--- |
| 统一字段索引空间（getter / setter 共用一份 `fieldNames[]`） | FT-001、FT-041 | ✅ |
| 权限在字段收集阶段一次性计算为 `FieldAccess(field, writable)` 并统一消费 | FT-026、FT-027、FT-041 | ✅ |
| 当前类 public / protected / default / private 可读可写 | FT-008 ~ FT-011 | ✅ |
| 父类 public / protected / default 可读可写 | FT-012 ~ FT-014、FT-023 | ✅ |
| 父类 private 不可读不可写 | FT-015 ~ FT-017 | ✅ |
| final 可读不可写（索引 -1 + 运行时拦截） | FT-024 ~ FT-028 | ✅ |
| static / transient / synthetic 不进索引 | FT-020 ~ FT-022、FT-044 | ✅ |
| 非法索引 / 非法写入 → `IllegalArgumentException`，不用 IOOBE | EB-001 ~ EB-006、EB-051、FT-026、FT-027 | ✅ |
| 写入拦截第 1 层（索引查询返回 -1） | FT-003、FT-016、FT-025 | ✅ |
| 写入拦截第 2 层（运行时拦截） | FT-026、FT-027 | ✅ |

## 附录 B · 由本文档约定的行为清单

以下行为不在 README「字段操作规则」的范围内，由本文档定义，测试以实现符合本文档为准：

| 行为 | 对应用例 | 约定要点 |
| :--- | :--- | :--- |
| 严格查询的消息文案 | FT-005、FT-006、FT-017、EB-050 | `Cannot get field: <name>` / `Cannot set field: <name>` |
| 父子同名字段（含同名异类型）保留子类 | FT-018、FT-019、EB-049 | 索引空间按**字段名**唯一，子类声明优先，父类同名字段不入索引 |
| 特化入口字段类型不匹配 | EB-007 ~ EB-018 | 统一抛 `IllegalArgumentException`（非法索引类错误） |
| 通用入口值类型不兼容 | EB-052、EB-053 | `ClassCastException` |
| `null` 实例与 `null` 值 | EB-035 ~ EB-040 | 实例为 `null` 抛 NPE；引用字段值允许 `null`；向基本类型字段写 `null` 抛 NPE |
| 无字段类的返回值 | FT-043、EB-051 | 工厂与字节码调用器返回 `null`；Handle 访问器返回 0 字段实例 |
| 极端取值语义 | EB-019 ~ EB-034 | 按 `Float.compare` / `Double.compare` 语义判等 |
| 索引稳定性与顺序 | FT-032、FT-038、EB-041 ~ EB-047 | 索引稳定、多实例互不影响 |

## 附录 C · 已知实现差异（用例保持严格断言）

| # | 差异 | 现状（证据） | 影响用例 | 处理方式 |
| :--- | :--- | :--- | :--- | :--- |
| 1 | Handle 路径未做字段类型校验 | `FieldVarHandleInvoker` 仅校验索引边界与可写性，`getX` 拆箱抛 `ClassCastException`、`setX` 抛 `WrongMethodTypeException` | EB-007 ~ EB-018（`FieldVarHandleInvokerBoundaryTest`） | 用例保持 `IllegalArgumentException` 断言，失败即暴露缺陷；实现补齐校验后用例应全绿，无需修改本文档 |
| 2 | 无字段类的两条路径返回不一致 | 工厂 / 字节码调用器返回 `null`，`FieldVarHandleInvoker.of` 返回 0 字段访问器 | FT-043、EB-051 | 按本文档断言分别书写，作为已登记差异跟踪 |

> 本文档不因上述差异而放宽预期；差异修正后应删除对应登记行。
