# MethodInvoker 测试用例

> 本文档是 `MethodInvoker` / `MethodAccessors` 方法调用的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 测试代码的类名、包路径、拆分方式以 `../../测试规范.md` 为准； **代码中的用例、预期与编号以本文档为准**。
> 本文档承载 **镜像测试**（`FT-xxx` / `EB-xxx`）与 **领域功能测试**（`DF-xxx`）；JMH 性能测试（`PF-xxx`）另立文档。
> 本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

本文档以 [`../../../README.md`](../../../README.md#方法访问范围)「方法访问范围」**表格的每一行**为起点：表格中标记 `✅` 的行由完整功能测试验证其「可索引 / 可调用」成立，标记 `❌` 的行由完整功能测试验证其「不参与」规则成立；带「替换 / 不进入索引」说明的行还需验证同签名替换后的索引归属；非法索引、`null`、参数类型不符、极端取值等**表格之外**的冲击则由极端边界测试验证拦截行为。此外，被测对象的**公开 API 签名与 Javadoc**（`MethodInvoker` 接口、`MethodAccessors.of`、`getMethodIndex` 入口等）作为第二类预期来源。

成员访问范围说明与公开 API 均未规定的行为（异常消息、重载匹配口径、索引分配顺序、分桶策略、空字符串查询口径等）一律在本文档中显式约定，并标注为 `【本文档约定】`，不冒充成员访问范围说明契约。

### 0.2 依据分层与标注

| 标注 | 含义 | 范围 |
| :--- | :--- | :--- |
| `【成员访问范围·方法】` | [`../../../README.md`](../../../README.md#方法访问范围)「方法访问范围」表格中的行 | 共 5 行有效规则；属访问契约，实现不得偏离 |
| `【公开 API】` | 被测对象的公开 API 签名与 Javadoc（`MethodInvoker` 接口、`MethodAccessors` 公开入口等） | 方法调用返回契约、异常契约、索引查询契约 |
| `【本文档约定】` | 本文档定义的测试契约 | 成员访问范围说明与公开 API 均未约束的具体行为，测试以实现符合本文档为准 |

> 方法访问范围正文只保留在 [`../../../README.md`](../../../README.md#方法访问范围)，本文件不复述规则，只按条款映射到用例。`core/规范/*设计规范.md` 的实现机制叙述不作为预期或规则依据。

### 0.3 完整功能测试 vs 极端边界测试

| 维度 | 完整功能测试 `FT-xxx` | 极端边界测试 `EB-xxx` |
| :--- | :--- | :--- |
| 回答的问题 | 访问范围约束是否成立 | 非法 / 极端输入是否被正确拦截 |
| 输入 | 合法方法名、合法参数类型、合法索引、正常取值 | 非法索引、不存在的方法、参数数量/类型不符、`null`、极值、阈值两侧 |
| 预期 | 索引 / 调用结果 / 分桶 / 缓存符合规则 | 抛约定异常或安全处理，且状态不被污染 |
| 主要依据 | `【成员访问范围·方法】` + `【公开 API】`（含表格中 `❌` 行的「不参与」结论） | `【本文档约定】`（规则表格之外的非法输入拦截形式） |
| 承载文件 | `XxxTest` | `XxxBoundaryTest` |

**拆分铁律**：同一行为不在两类中重复断言。`FT` 断言「规则是否成立」（例如 `static` 方法查询返回 `-1` 只在 FT-012 断言），`EB` 断言「边界是否被拦截」（例如非法索引抛异常只在 `EB-001 ~ EB-006` 断言）。

### 0.4 公共约定

1. 方法索引是 ByteBean 定义的成员下标（非 JVM 数组下标）；非法索引与非法调用统一抛 `IllegalArgumentException`。`【公开 API】`（`MethodInvoker` Javadoc：索引超出范围抛 `IllegalArgumentException`；非法调用的具体异常形式见下）
2. 方法查询入参为 `null`（方法名、参数类型数组或反射方法对象）时抛 `NullPointerException`；查询不到（方法名不存在、参数类型不匹配，或方法因 `static` / `Object` 声明、被同签名替换而未进入索引）时，`getMethodIndex(name, paramTypes)` / `getMethodIndex(method)` 返回 `-1`；空字符串按未命中处理；不提供抛异常的「严格查询」入口，由调用方自行处理 `-1`。`【成员访问范围·方法】`
3. **重载匹配口径**：方法查询必须同时匹配**方法名 + 参数类型列表**（精确匹配，不做多态兼容或自动拓宽）。同一方法名下参数类型列表不同的重载方法各自占用独立索引。`【本文档约定】`（成员访问范围说明只说「当前类优先」，未规定重载口径）
4. **两层索引空间**：`MethodAccessors` 对外持有「目标类 + 全部父类 + 接口默认方法」的**统一索引空间**；基础 `MethodInvoker` 只持有「单个声明类自己声明的方法」的**局部索引空间**。`MethodAccessors` 在路由时完成「统一索引 → 声明类 + 局部索引」转换。两层索引都从 0 连续分配，无跳号、无重复。`【本文档约定】`
5. **索引分配顺序**：先按参数数量分桶（0 参 → 1 参 → 2 参 → 3 参 → 4 参 → 5 参 → 其他参数数量）；桶内排序规则：
   - 0 参桶：按**返回值类型权重**排序（基本类型 `int > long > float > double > boolean > byte > short > char`，其余所有类型统一排最后）；同权重内保持上游顺序。
   - 1 参桶：按**参数类型权重**排序（同上）；同权重内保持上游顺序。
   - 2~5 参桶及其他参数桶：沿用上游排序，不再重排。
   `【本文档约定】`（成员访问范围说明与公开 API 均未规定分桶与排序细节；属测试层约定的可判定索引口径）
6. 两条实现路径：字节码路径与 MethodHandle 路径。**镜像测试直接调用基础实现类，不受工厂阈值限制**；`MethodAccessors` 层的统一索引查询与调用由 `FT-038 ~ FT-044` 覆盖（断言对外等价行为，不断言底层选用哪个实现）。`【本文档约定】`
7. 方法没有「可调用权限」概念（与字段不同）。`final` 方法仍可正常调用，只是不能被 override；`abstract` 方法也可索引、可调用（JVM 会在运行时根据实际类型分派到子类实现）。`【本文档约定】`（成员访问范围说明只说 `final` / `abstract` 标记为可调用，未明确行为）
8. 本文档所有用例默认**单线程**执行；并发场景归领域功能测试。
9. 两个实现路径（字节码 / MethodHandle）共享同一份**声明类局部索引空间**：两条路径的调用结果必须一致。`【本文档约定】`
10. 本文档用例优先级按类别固定：`FT` 主流程与规则验证为 P0；`EB` 边界、异常与极值输入为 P1；聚合层策略、缓存、回退与路由用例为 P1。优先级由用例编号所属类别确定，不逐行重复。
11. 本文档用例的预期副作用按行为类别固定：查询与只读调用无副作用；写操作类用例仅更新目标实例的指定成员，不改索引空间、缓存状态或其他实例；缓存与回退用例除断言返回值外，还需断言其明确写出的对外可观察状态（返回值、查询结果）。未单独写明副作用的用例即不适用上述写操作类别。

### 0.5 用例归属与文件映射

| 类型 | 编号 | 承载测试文件 | 被测层 / 执行入口 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| 完整功能测试 | `FT-xxx` | `invoker/method/MethodByteCodeInvokerTest`、`invoker/method/MethodHandleInvokerTest` | 查询用例经 `MethodAccessors`；调用行为经各自基础 invoker，索引取声明类局部索引 | 镜像测试，同一条用例在两文件各写一次、编号相同；两文件共用抽象测试基类承载用例方法 |
| 极端边界测试 | `EB-001` ~ `EB-047`、`EB-052` | `invoker/method/MethodByteCodeInvokerBoundaryTest`、`invoker/method/MethodHandleInvokerBoundaryTest` | 基础 invoker 边界经各自基础 invoker，索引取声明类局部索引 | 同上；两文件共用抽象边界测试基类 |
| 工厂职责用例 | `FT-038` ~ `FT-044`、`EB-048` ~ `EB-051` | `MethodAccessorsTest` | 仅 `MethodAccessors` | 统一索引查询与调用 / 空方法类 / 路由调度 / 聚合层索引边界，不写入两条路径的镜像文件 |
| 领域功能用例 | `DF-001` ~ `DF-005` | `invoker/method/scenario/MethodDiscoveryConsistencyTest`、`invoker/method/scenario/MethodInvokerConcurrencyScenarioTest` | 方法发现入口与统一索引调用入口 | 方法发现一致性与并发过程行为；编号自 `DF-001` 顺延，不复用 |

### 0.6 编号维护约定

- 用例编号一经登记**不再变更、不复用**；新增用例在所属分组末尾顺延（如 `FT-050`、`EB-051`）。
- 编号写入测试方法 Javadoc，与本文档逐条对照。
- 删除或废弃的编号在本文档保留占位并标注「已废弃」，不得直接抹除；变更原因与替代编号登记在附录 C；测试代码不保留废弃用例，对应测试方法与其注释一并删除。

---

## 一、成员访问范围说明「方法访问范围」 → 用例覆盖矩阵

访问范围说明中的每一行都能在本文档中找到对应的 `FT` 用例；规则正文见 [`../../../README.md`](../../../README.md#方法访问范围)，`EB` 用例负责验证规则边界之外的非法输入拦截。

| 成员访问范围条款（详见 README.md） | 期望 | 完整功能测试（规则成立） | 极端边界测试（关联） |
| :--- | :--- | :--- | :--- |
| 当前类实例方法（全部权限） | 正常收录 | FT-004 ~ FT-006 | — |
| 父类实例方法（全部权限） | 随继承获得 | FT-007 ~ FT-009 | — |
| 同签名替换 | 子类定义保留、父类不入索引 | FT-007、FT-016 | —（正向断言覆盖） |
| `static` 排除 | 查询返回 -1 | FT-012 | —（由 FT 的 -1 断言覆盖） |
| `Object` 声明方法排除 | 查询返回 -1 | FT-013、FT-014 | —（由 FT 的 -1 断言覆盖） |
| 子类覆写的 Object 方法 | 按普通方法处理 | FT-015 | — |
| `synthetic` / 桥接方法排除 | 查询返回 -1 | FT-020 | —（由 FT 的 -1 断言覆盖） |
| 修饰符（final / abstract / native） | 正常收录 | FT-017 ~ FT-019 | — |

> `—` 表示该规则行没有独立的极端边界用例：表格只给出「不参与 / 可索引」的规则结论，其边界由 FT 中的 `-1` 或调用成功断言验证；`EB` 只覆盖表格之外的非法输入（非法索引、参数类型不符、`null`、极值、阈值等）。

---

## 二、测试夹具

夹具按 `../../测试规范.md` 放在 `...core.fixtures.method` 包，声明为 `public`，命名 `XxxEntity`（不得以 `Test` 开头或结尾），**禁止内联在测试类中**。

| 夹具 | 描述 | 主要用途 |
| :--- | :--- | :--- |
| **A** `TestMethodEntity`（已存在） | 当前类包含：8 种返回类型的 getter（int / long / float / double / boolean / byte / short / char / String / Integer）、对应的 setter、多参数方法（2~8 参）、全基本类型参数方法、递归方法、数组参数方法，以及返回各基本类型极值的 getter | 基础调用、基本类型特化 API、参数数量 0~8、返回值类型、EB-036 ~ EB-040 极值 |
| **B** `MethodParentEntity` | 父类，包含：`public void parentPublic()`、`protected void parentProtected()`、包私有 `void parentDefault()`、`private void parentPrivate()`、`public final void parentFinal()`、`public static void parentStatic()`、`public void parentToString()` | 父类权限规则、static 排除、final 修饰符 |
| **C** `MethodChildEntity extends B` | 子类，包含：`public void childPublic()`、`private void childPrivate()`、**同签名覆写** `public void parentPublic()`（遮蔽父类） | 当前类 private 方法、同签名替换规则 |
| **D** `SameSignatureChildEntity extends MethodParentEntity` | 子类，**同签名覆写**父类所有非 static、非 final 方法（`parentPublic`、`parentProtected`、`parentDefault`、`parentPrivate`、`parentToString`） | 同签名方法当前类优先的完整验证 |
| **E** `ModifierMethodEntity` / `ConcreteModifierEntity` | 抽象父类包含 `public final void finalMethod()`、`public abstract String abstractMethod()`、`public native void nativeMethod()`；具体子类实现抽象方法 | final / abstract / native 修饰符规则 |
| **F** `OverloadEntity` | 包含多组重载方法：`public void process(int)` / `public void process(String)` / `public void process(int, String)` | 重载精确匹配规则 |
| **G** `NoMethodEntity` | 不声明任何实例方法（可仅有 `static` 方法或无方法） | 空方法类边界 |
| **H** `DefaultMethodHolderFixture` / `DefaultMethodImplEntity` | 接口定义默认方法，实体类实现该接口 | FT-044 接口默认方法路由调用 |
| **I** `RouteParentEntity` | 父类，声明 private / protected 实例方法 | FT-043 父类方法按声明类路由 |
| **J** `RouteChildEntity extends RouteParentEntity` | 子类，声明当前类实例方法 | FT-043 统一索引跨类调用 |
| **K** `BridgeEntity` | 实现 `Function<String, Integer>`，编译器生成 `apply(Object)` 桥接方法 | FT-020 桥接 / synthetic 方法收录 |
| **L** `ManyParameterMethodEntity` | 声明 11 个 `int` 参数的求和方法，返回参数之和 | EB-052 参数数量超过 10 的通用调用边界 |
| **M** `MethodGrandChildEntity extends MethodChildEntity` | 三层继承链末端夹具，声明 `grandChildPublic()`，沿用中层对上层同签名方法的覆写 | DF-001 多层继承链方法发现一致性 |
| **N** `DefaultMethodOverrideEntity` | 自行覆写共享约定默认行为的实体夹具 | DF-002 默认方法发现一致性（覆写分支） |

---

# 第一部分 · 完整功能测试（`FT-xxx`）

覆盖 成员访问范围说明「方法访问范围」的全部 5 行有效规则，以及正常 API 路径、索引分配、分桶、缓存与路由调度。用例编号 `FT-xxx`；`FT-001 ~ FT-037` 写入两条路径的镜像文件，`FT-038 ~ FT-044` 写入 `MethodAccessorsTest`。

## 3.1 统一索引空间与查询契约（FT-001 ~ FT-003）

> **被测层：`MethodAccessors`（聚合层）**。本组只验证按方法名 + 参数类型查索引的契约与统一索引空间的稳定性，不区分两条实现路径。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-001 | 查询存在的无参方法返回有效索引 | 夹具 A，分别取 `getInt`、`voidMethod` 的方法索引 | 返回 ≥ 0 的有效索引，且两者不相等 | `【本文档约定】`索引查询契约 |
| FT-002 | 查询存在的多参方法返回有效索引 | 夹具 A，取 `addTwoInts(int.class, int.class)` 的索引 | 返回 ≥ 0 的有效索引 | `【本文档约定】`索引查询契约 |
| FT-003 | 查询不存在方法返回 -1 | 夹具 A，`getMethodIndex("notExist")` | 返回 `-1`，不抛异常 | `【本文档约定】` |

## 3.2 当前类方法权限规则（FT-004 ~ FT-006）

对应 [`../../../README.md`](../../../README.md#方法访问范围)「当前类」行，规则正文见 README.md。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-004 | 当前类 `public` 方法可调用 | 夹具 C，索引 `childPublic()` 并调用 | 调用成功，无异常 | `【成员访问范围·方法】`当前类 |
| FT-005 | 当前类 `private` 方法可索引可调用 | 夹具 C，索引 `childPrivate()` 并调用 | 返回有效索引（≥ 0）；调用成功 | `【成员访问范围·方法】`当前类（全部权限） |
| FT-006 | 当前类 `protected` / 包私有方法可调用 | 夹具 C（继承自 B），索引 `parentProtected()` / `parentDefault()` 并调用 | 均返回有效索引且调用成功 | `【成员访问范围·方法】`当前类 |

## 3.3 父类方法权限规则与同签名替换（FT-007 ~ FT-009、FT-016）

对应 [`../../../README.md`](../../../README.md#方法访问范围)「父类」与「同签名替换」条款，规则正文见 README.md。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-007 | 父类 `public` / `protected` / 包私有 / `private` 方法可调用 | 夹具 C，索引并调用父类的 `parentPublic()`、`parentProtected()`、`parentDefault()`、`parentPrivate()` | 均返回有效索引且调用成功 | `【成员访问范围·方法】`父类 |
| FT-008 | 父类 `private` 方法随继承可索引 | 夹具 C，`getMethodIndex("parentPrivate")` | 返回 ≥ 0 的有效索引 | `【成员访问范围·方法】`父类（全部权限） |
| FT-009 | 父类链方法整体可访问 | 夹具 C，批量查询全部 4 种权限的父类方法索引 | 均返回 ≥ 0 的有效索引 | `【成员访问范围·方法】`父类 |
| FT-016 | 同签名方法当前类优先、父类不入索引 | 夹具 D（`SameSignatureChildEntity extends B`），批量查询 `parentPublic` / `parentProtected` / `parentDefault` / `parentPrivate` / `parentToString` 的索引；调用这些方法并观察实际执行的是子类还是父类实现 | 每个方法名在索引空间中只出现 1 次（保留子类）；调用时执行的是子类实现（可通过覆写体中的标志位或返回值断言）；父类同签名方法不进入索引 | `【成员访问范围·方法】`父类行「若子类有同签名方法，父类定义被替换、不进入索引」 |

## 3.4 不入索引规则（FT-012 ~ FT-015）

对应 [`../../../README.md`](../../../README.md#方法访问范围)「不入索引」条款，规则正文见 README.md。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-012 | `static` 方法不进索引 | 夹具 B，`getMethodIndex("parentStatic")`（`parentStatic` 是 `public static void`） | 返回 `-1` | `【成员访问范围·方法】`static 不参与 |
| FT-013 | `Object` 声明的方法不进索引 | 夹具 A，`getMethodIndex("toString")` / `getMethodIndex("hashCode")` / `getMethodIndex("equals")` / `getMethodIndex("getClass")` / `getMethodIndex("wait")` / `getMethodIndex("notify")` 等 | 全部返回 `-1` | `【成员访问范围·方法】`Object 方法不参与 |
| FT-014 | `Object.clone()` / `Object.finalize()` 也不进索引 | 夹具 A，查询 `clone` / `finalize` | 均返回 `-1` | `【成员访问范围·方法】`Object 方法不参与 |
| FT-015 | 子类自行覆写的 Object 方法按普通方法处理 | 夹具 D 覆写了 `toString()` / `hashCode()` / `equals()`；在 D 上查询这三个方法 | 三者均返回 ≥ 0 的有效索引（因为声明类是 D，不是 `Object`），调用时执行子类实现 | `【成员访问范围·方法】`Object 方法行「子类自行覆写的按普通方法处理」 |

## 3.5 修饰符规则（FT-017 ~ FT-020）

对应 [`../../../README.md`](../../../README.md#方法访问范围)「修饰符」行，规则正文见 README.md。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-017 | `final` 方法可索引可调用 | 夹具 B，查询 `parentFinal()` 并调用 | 返回有效索引；调用成功（`final` 不影响调用，只影响 override） | `【成员访问范围·方法】`修饰符 final |
| FT-018 | `abstract` 方法可索引、可分派调用 | 构造夹具 E 的非抽象子类实例，查询 `abstractMethod()` 并调用（实际类型的实现体） | 返回有效索引；调用分派到子类实现 | `【成员访问范围·方法】`修饰符 abstract |
| FT-019 | `native` 方法可索引 | 夹具 E，查询 `nativeMethod()` | 返回有效索引（不要求实际可调用成功；native 调用由 JVM 处理，规则只说收录） | `【成员访问范围·方法】`修饰符 native |
| FT-020 | `synthetic` / 桥接方法不进索引，真实方法可查 | 夹具 K，查询 `apply(Object)`（桥接）与 `apply(String)`（真实实现） | 桥接方法返回 `-1`；真实业务方法返回 ≥ 0 的有效索引 | `【成员访问范围·方法】`不入索引之 `synthetic` 方法 / 桥接方法行 |

## 3.6 重载精确匹配（FT-021 ~ FT-023）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-021 | 重载方法按参数类型精确匹配 | 夹具 F，分别查询 `process(int)`、`process(String)`、`process(int, String)` | 三个方法各自返回 ≥ 0 且互不相同的索引 | `【本文档约定】`重载按方法名 + 参数类型精确匹配 |
| FT-022 | 只匹配方法名不匹配参数类型时返回 -1 | 夹具 F，`getMethodIndex("process", long.class)`（long 与 int 不兼容） | 返回 `-1` | `【本文档约定】`重载不做自动拓宽 |
| FT-023 | 参数数组顺序影响匹配结果 | 夹具 F 两参数方法 `process(int, String)`，用 `getMethodIndex("process", String.class, int.class)`（顺序颠倒）查询 | 返回 `-1`（参数顺序必须完全一致） | `【本文档约定】` |

## 3.7 基本类型返回值特化 API（FT-024 ~ FT-031）

对应 `MethodInvoker` 接口的 8 个 `XxxInvoke` 方法。

> **被测层：基础 `MethodInvoker`**。本组验证特化返回值 API 的正常调用；夹具 A 覆盖了 8 种基本类型返回值方法。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-024 | `intInvoke` 正确返回 int | 夹具 A，调用 `getInt()` / `addInt(int)` 的 `intInvoke` 版本 | 返回值为 `int` 类型、值正确 | `【公开 API】`基本类型专用 API |
| FT-025 | `longInvoke` 正确返回 long | 夹具 A，调用 `getLong()` / `addLong(long)` 的 `longInvoke` 版本 | 返回值为 `long` 类型、值正确 | 同上 |
| FT-026 | `floatInvoke` / `doubleInvoke` 正确返回浮点值 | 夹具 A，调用 `getFloat()` / `getDouble()` 的对应特化版本 | 返回值类型正确、精度无损 | 同上 |
| FT-027 | `booleanInvoke` 正确返回 boolean | 夹具 A，调用 `getBoolean()` / `isEven(int)` 的 `booleanInvoke` 版本 | 返回 `boolean` 值正确 | 同上 |
| FT-028 | `byteInvoke` / `shortInvoke` / `charInvoke` 正确返回对应类型 | 夹具 A，调用 `getByte()` / `getShort()` / `getChar()` 的对应特化版本 | 返回值类型正确、值正确 | 同上 |
| FT-029 | 基本类型返回值 API 与通用 `invoke` 往返一致 | 夹具 A，对同一方法分别用 `intInvoke` 和 `(Integer) invoke` 调用 | 两者结果相等 | `【本文档约定】`两路径等价 |
| FT-030 | `Object invoke` 可调用 `void` 方法并返回 `null` | 夹具 A，调用 `voidMethod()` | 返回 `null` | `【公开 API】`void 方法返回 null |
| FT-031 | `Object invoke` 可调用引用类型返回值方法 | 夹具 A，调用 `getString()` / `getInteger()` | 返回值类型正确、值正确 | 同上 |

## 3.8 基本类型参数单参特化 API（FT-032 ~ FT-034）

对应 `MethodInvoker` 接口的 8 个 `invokeXxx1` 方法。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-032 | `invokeInt1` / `invokeLong1` / `invokeFloat1` / `invokeDouble1` 正确传递基本类型参数 | 夹具 A，用各 `invokeXxx1` 版本调用对应单参数方法（`setInt(int)` / `addInt(int)` / `setLong(long)` / `setFloat(float)` / `setDouble(double)`） | 调用成功、参数值被正确传递 | `【公开 API】`基本类型专用 API |
| FT-033 | `invokeBoolean1` / `invokeByte1` / `invokeShort1` / `invokeChar1` 正确传递基本类型参数 | 夹具 A，调用对应单参数方法 | 调用成功、参数值正确 | 同上 |
| FT-034 | 基本类型参数 API 与通用 `invoke1` 往返一致 | 夹具 A，对同一方法分别用 `invokeInt1` 和 `(Integer) invoke1` 传值 | 底层方法接收到的参数值相同 | `【本文档约定】` |

## 3.9 多参数调用与特化 invoke1~5（FT-035 ~ FT-037）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-035 | 0~5 参方法使用对应参数数量的特化 invoke | 夹具 A，对 `voidMethod()`（0 参）、`addInt(int)`（1 参）、`addTwoInts(int, int)`（2 参）、`addThreeDoubles`（3 参）、`addFourInts`（4 参）、`addFiveInts`（5 参）分别调用 `invoke` / `invoke1` / `invoke2` / `invoke3` / `invoke4` / `invoke5` | 调用成功、返回值正确 | `【公开 API】`多参数特化 invoke1~5 |
| FT-036 | 超过 5 参的方法使用通用 `invoke` | 夹具 A，调用 `setAllPrimitives(byte, short, int, long, float, double, boolean, char)`（8 参），只能用通用 `invoke` | 调用成功，所有参数被正确接收 | `【本文档约定】`超过 5 参不进入特化表 |
| FT-037 | 0 参方法在 `invoke` / `Object invoke(instance)` 两种签名下均可调用 | 夹具 A，对 `getInt()` 分别用 `invoke(index, instance)` 和 `invoke(index, instance, new Object[]{})` 调用 | 两者等价、均返回正确值 | `【本文档约定】` |

## 3.10 统一索引查询、空方法类与路由调度（FT-038 ~ FT-044，归属 `MethodAccessorsTest`）

> **被测层：`MethodAccessors`（聚合层）**。本组验证按目标类缓存、两条实现路径的对外等价、空方法类判定，以及「统一索引 → 声明类 + 局部索引」的路由调度对外等价行为。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| FT-038 | 工厂按目标类缓存 | 夹具 A，连续两次 `MethodAccessors.of(TestMethodEntity.class)` | 两次均返回非空 Holder，且索引查询与调用结果一致；不要求 `==` 为 true（不承诺返回同一实例） | `【公开 API】`of 按目标类缓存 |
| FT-039 | 两条实现路径结果一致 | 夹具 A，分别经两条实现路径对同一方法调用 | 返回值完全一致 | `【本文档约定】`两路径等价 |
| FT-040 | 常规目标类下聚合层调用结果正确 | 夹具 A，`MethodAccessors.of(A)` 后按统一索引调用 `getInt()` / `addTwoInts(int, int)` 等 | 调用成功、返回值正确；不校验底层实现路径类型 | `【本文档约定】`对外等价行为 |
| FT-041 | 特殊方法签名目标类下聚合层调用结果正确 | 构造含特殊方法签名（难以直接生成字节码）的目标类，`MethodAccessors.of` 后按统一索引调用 | `MethodAccessors.of` 返回非空 Holder，调用成功、返回值与直接调用一致；不校验底层实现路径类型 | `【本文档约定】`对外等价行为 |
| FT-042 | 无可访问方法时工厂返回空 Holder | 夹具 G（`NoMethodEntity`，无实例方法），`MethodAccessors.of(G)` | 返回空 Holder，`isEmpty()` 为 true | `【公开 API】`of 返回 `Holder` + `【本文档约定】`空 Holder |
| FT-043 | 父类方法经统一索引路由调用 | 夹具 C，取 `parentPrivate()` / `parentProtected()` 的统一索引并调用 | 索引有效；调用命中父类方法本体而非子类同名/相邻方法，无异常 | `【成员访问范围·方法】`父类全部权限 + `【本文档约定】`路由转换 |
| FT-044 | 接口默认方法经统一索引路由调用 | 夹具 H（`DefaultMethodHolder` 的实现类），取 `defaultMethod()` 的统一索引并调用 | 调用命中接口默认方法体，无异常 | `【成员访问范围·方法】`接口默认方法 + `【本文档约定】`接口 owner 路由 |

---

# 第二部分 · 极端边界情况测试（`EB-xxx`）

覆盖 成员访问范围说明「方法访问范围」**之外**的非法输入与极端条件，验证「被正确拦截 / 处理后状态不被污染」。用例编号 `EB-xxx`：`EB-001 ~ EB-047`、`EB-052` 写入两条路径的镜像边界文件；`EB-048 ~ EB-051` 属于聚合层，写入 `MethodAccessorsTest`。

## 4.1 非法索引（EB-001 ~ EB-006，两路径一致）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-001 | 索引为 -1 | 夹具 A，以 -1 作为索引执行通用 `invoke` 与全部特化 invoke | 抛 `IllegalArgumentException` | `【公开 API】`索引越界 |
| EB-002 | 索引等于方法总数（越界） | 夹具 A，以方法总数作为索引执行 `invoke` | 抛 `IllegalArgumentException` | `【公开 API】`索引越界 |
| EB-003 | 索引为最小整型 | 夹具 A，以 `Integer.MIN_VALUE` 作为索引调用 `invoke` | 抛 `IllegalArgumentException` | `【公开 API】`索引越界 |
| EB-004 | 索引为最大整型 | 夹具 A，以 `Integer.MAX_VALUE` 作为索引调用 `invoke` | 抛 `IllegalArgumentException` | `【公开 API】`索引越界 |
| EB-005 | 异常类型不是 `IndexOutOfBoundsException` | 夹具 A，触发越界调用并断言异常类型 | 异常为 `IllegalArgumentException`，**不是** `IndexOutOfBoundsException` | `【公开 API】`统一异常类型 |
| EB-006 | 异常消息可读 | 夹具 A，触发越界调用并捕获异常 | 消息非空且包含索引值 | `【本文档约定】` |

## 4.2 基本类型返回值特化 API 的返回类型不匹配（EB-007 ~ EB-014）

> **契约**：`intInvoke` / `longInvoke` 等特化返回值 API 假定「索引对应方法的返回值类型」与 API 匹配；返回类型不符时按 `MethodInvoker` Javadoc 抛 `IllegalArgumentException`。`【公开 API】`

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-007 | `intInvoke` 调用返回 String 的方法 | 夹具 A，用 `intInvoke` 调用 `getString()`（返回 String） | 抛 `IllegalArgumentException`（返回类型不是 int） | `【公开 API】` |
| EB-008 | `longInvoke` 调用返回 int 的方法 | 夹具 A，用 `longInvoke` 调用 `getInt()`（返回 int） | 抛 `IllegalArgumentException`（返回类型不是 long） | `【公开 API】` |
| EB-009 | `floatInvoke` 调用返回 int 的方法 | 夹具 A，用 `floatInvoke` 调用 `getInt()` | 抛 `IllegalArgumentException`（返回类型不是 float） | 同上 |
| EB-010 | `doubleInvoke` 调用返回 String 的方法 | 夹具 A，用 `doubleInvoke` 调用 `getString()` | 抛 `IllegalArgumentException`（返回类型不是 double） | 同上 |
| EB-011 | `booleanInvoke` 调用返回 int 的方法 | 夹具 A，用 `booleanInvoke` 调用 `getInt()` | 抛 `IllegalArgumentException`（返回类型不是 boolean） | 同上 |
| EB-012 | `byteInvoke` 调用返回 int 的方法 | 夹具 A，用 `byteInvoke` 调用 `getInt()` | 抛 `IllegalArgumentException`（返回类型不是 byte） | 同上 |
| EB-013 | `shortInvoke` 调用返回 int 的方法 | 夹具 A，用 `shortInvoke` 调用 `getInt()` | 抛 `IllegalArgumentException`（返回类型不是 short） | 同上 |
| EB-014 | `charInvoke` 调用返回 int 的方法 | 夹具 A，用 `charInvoke` 调用 `getInt()` | 抛 `IllegalArgumentException`（返回类型不是 char） | 同上 |

## 4.3 参数类型不匹配（EB-015 ~ EB-022）

> **契约**：参数类型不匹配时按 `MethodInvoker` Javadoc 抛 `IllegalArgumentException`；基本类型参数传入 `null` 时按拆箱失败处理抛 `NullPointerException`，引用类型参数允许 `null`。`【公开 API】`（`null` 传递行为 `【本文档约定】`）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-015 | 向 `int` 参数传 `String` | 夹具 A，`invoke(setInt 索引, entity, "abc")` | 抛 `IllegalArgumentException`（参数类型不匹配） | `【公开 API】` |
| EB-016 | 向 `int` 参数传 `long` | 夹具 A，`invoke(setInt 索引, entity, 100L)` | 抛 `IllegalArgumentException`（不会自动拓宽） | `【公开 API】` |
| EB-017 | 向 `int` 参数传 `null` | 夹具 A，`invoke(setInt 索引, entity, new Object[]{null})` | 抛 `NullPointerException`（拆箱失败） | `【本文档约定】` |
| EB-018 | 向 `long` 参数传 `null` | 夹具 A，`invoke(setLong 索引, entity, new Object[]{null})` | 抛 `NullPointerException` | 同上 |
| EB-019 | 向 `boolean` 参数传 `null` | 夹具 A，`invoke(setBoolean 索引, entity, new Object[]{null})` | 抛 `NullPointerException` | 同上 |
| EB-020 | 单参特化 API 向基本类型参数传 `Object null` | 夹具 A，`invoke1(setInt 索引, entity, (Object) null)` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-021 | 向引用类型参数（String）传 `null` | 夹具 A，`invoke1(setString 索引, entity, null)` | 调用成功，目标方法接收到 `null` | `【本文档约定】`引用类型参数允许 null |
| EB-022 | 向引用类型参数传不兼容类型 | 夹具 A，`invoke1(setString 索引, entity, 123)` | 抛 `IllegalArgumentException`（参数类型不匹配） | `【公开 API】` |

## 4.4 `null` 实例（EB-023 ~ EB-026）

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-023 | 通用 `invoke` 以 `null` 实例调用无参方法 | 夹具 A，`invoke(getInt 索引, null)` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-024 | 特化 invoke1/invoke2 等以 `null` 实例调用 | 夹具 A，`invoke1(setInt 索引, null, 42)` | 抛 `NullPointerException` | `【本文档约定】` |
| EB-025 | 基本类型返回值 API 以 `null` 实例调用 | 夹具 A，`intInvoke(getInt 索引, null)` | 抛 `NullPointerException` | 同上 |
| EB-026 | 基本类型参数 API 以 `null` 实例调用 | 夹具 A，`invokeInt1(setInt 索引, null, 42)` | 抛 `NullPointerException` | 同上 |

## 4.5 数值与字符极值（EB-027 ~ EB-040）

验证极端取值下方法调用的参数传递与返回值不丢失精度、不误判特殊值。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-027 | int 参数极值与边界 | 夹具 A，向 `setInt` 传入 `Integer.MIN_VALUE` / `Integer.MAX_VALUE` / `0` / `-1` / `1` | 方法接收到的值与传入值一致 | `【本文档约定】` |
| EB-028 | long 参数极值 | 夹具 A，向 `setLong` 传入 `Long.MIN_VALUE` / `Long.MAX_VALUE` | 方法接收到的值一致 | 同上 |
| EB-029 | float 全量特殊值 | 夹具 A，向 `setFloat` 传入 `MIN_VALUE` / `MAX_VALUE` / `POSITIVE_INFINITY` / `NEGATIVE_INFINITY` / `NaN` / `0.0` / `-0.0` | 方法接收到的值与传入值按 `Float.compare` 语义一致（含 -0.0 与 0.0 可区分、NaN 判等） | `【本文档约定】` |
| EB-030 | double 全量特殊值 | 夹具 A，向 `setDouble` 传入同 float 的全部特殊值 | 同上，按 `Double.compare` 语义 | 同上 |
| EB-031 | boolean 两态 | 夹具 A，向 `setBoolean` 传入 `true` / `false` | 方法接收到正确值 | 同上 |
| EB-032 | byte 边界 | 夹具 A，向 `setByte` 传入 `Byte.MIN_VALUE` / `Byte.MAX_VALUE` / `(byte) 0` / `(byte) -1` | 方法接收到正确值 | 同上 |
| EB-033 | short 边界 | 夹具 A，向 `setShort` 传入 `Short.MIN_VALUE` / `Short.MAX_VALUE` | 方法接收到正确值 | 同上 |
| EB-034 | char 边界与 Unicode | 夹具 A，向 `setChar` 传入 `Character.MIN_VALUE` / `MAX_VALUE` / `'\u0000'` / `'中'` / `'\uFFFF'` | 方法接收到正确值 | 同上 |
| EB-035 | String 特殊值传递 | 夹具 A，向 `setString` 传入空串、空白、换行、制表、反斜杠、双引号、中文字面 `"null"` | 方法接收到的值与传入值完全一致（无转义、与 `null` 值区分） | `【本文档约定】` |
| EB-036 | `intInvoke` 返回极值 | 夹具 A，调用返回 `Integer.MIN_VALUE` / `Integer.MAX_VALUE` / `0` / `-1` 的方法 | 返回值精确一致 | 同上 |
| EB-037 | `longInvoke` 返回极值 | 夹具 A，调用返回 `Long.MIN_VALUE` / `Long.MAX_VALUE` 的方法 | 返回值精确一致 | 同上 |
| EB-038 | `floatInvoke` / `doubleInvoke` 返回浮点特殊值 | 夹具 A，调用返回 `Float.NaN` / `Infinity` / `Double.NaN` 等的方法 | 返回值按 `Float.compare` / `Double.compare` 语义一致 | 同上 |
| EB-039 | `booleanInvoke` 返回极值 | 夹具 A，调用返回 `true` / `false` 的方法 | 返回值正确 | 同上 |
| EB-040 | `charInvoke` / `byteInvoke` / `shortInvoke` 返回极值 | 夹具 A，调用返回各类型极值的方法 | 返回值精确一致 | 同上 |

## 4.6 极端调用序列（EB-041 ~ EB-047、EB-052）

验证高频、多实例、多方法交替调用下索引空间与状态不串扰，并覆盖参数数量跨过 10 个特化分支边界后的通用调用。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-041 | 高强度连续调用同一方法 | 夹具 A，对 `setInt` 连续调用 1000 次（每次传不同值），间隔穿插 `getInt` 读取 | 每次读取值与当次写入值一致 | `【本文档约定】` |
| EB-042 | 超高强度连续调用 | 夹具 A，连续调用 10000 次 | 每次读取与写入一致 | `【本文档约定】` |
| EB-043 | 多方法交替调用互不干扰 | 夹具 A，交替调用 `setInt` / `setLong` / `setFloat` / `setDouble` / `setBoolean` / `setByte` / `setShort` / `setChar` 各 100 次 | 每个字段的最终值与最后一次写入一致，互不串扰 | `【本文档约定】` |
| EB-044 | 多实例相互独立 | 夹具 A，同一基础 invoker 实例（两条路径各自执行）对两个实例分别调用 `setInt(42)` 和 `setInt(99)` | 两实例各自的 `intValue` 正确，互不影响 | `【本文档约定】` |
| EB-045 | 递归方法调用 | 夹具 A，调用 `factorial(10)` | 返回 3628800（递归深度正确） | `【本文档约定】` |
| EB-046 | 数组参数方法正常传递 | 夹具 A，调用 `sumArray(new int[]{1, 2, 3})` / `getIntArray()` | 参数传递正确、返回数组内容正确 | `【本文档约定】` |
| EB-047 | 8 参数方法全部基本类型传递 | 夹具 A，调用 `setAllPrimitives((byte)1, (short)2, 3, 4L, 5.0f, 6.0, true, 'A')` 后分别读取 | 8 个字段值全部正确 | `【本文档约定】` |
| EB-052 | 参数数量跨过 10 个特化分支边界 | 夹具 L，取 11 参求和方法索引，传入 1~11 共 11 个 `int` 参数 | 返回 66；两条实现路径均正常返回、不抛异常 | `【成员访问范围·方法】`实例方法可调用 + `【本文档约定】`参数数量不设上限、两路径结果一致 |

## 4.7 聚合层边界（EB-048 ~ EB-051；EB-049 已废弃，归属 `MethodAccessorsTest`）

> **被测层：`MethodAccessors`（聚合层）**。本组验证方法查询、缓存与统一索引边界行为，不写入两条路径的镜像边界文件。

| 用例编号 | 用例场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| EB-048 | `getMethodIndex` 方法名为 `null` / 空串 | 夹具 A，`getMethodIndex(null)` / `getMethodIndex("")` | `null` 抛 `NullPointerException`；空串返回 `-1`（不抛异常） | `【成员访问范围·方法】` |
| EB-049 | （已废弃）`getMethodIndexOrThrow` 方法名为 `null` / 空串 | — | — | 严格查询入口已移除；`null` / 空方法名查询由 EB-048 断言 `null` 抛 `NullPointerException`、空串返回 `-1` |
| EB-050 | 参数类型数组为 `null` | 夹具 A，`getMethodIndex("getInt", (Class<?>[]) null)` | 抛 `NullPointerException` | `【成员访问范围·方法】` |
| EB-051 | 聚合层非法统一索引在路由前拦截 | 夹具 A，`MethodAccessors.of(A)` 后以 `-1` 与方法总数调用 `invoke` | 均抛 `IllegalArgumentException`，消息含非法索引值；不得抛 `ArrayIndexOutOfBoundsException` | `【公开 API】`索引越界 + `【本文档约定】`公共约定 1 |

---

# 第三部分 · 领域功能测试（`DF-xxx`）

映射业务测试分析文档 `BT-014 ~ BT-018`。一致性用例以「JDK 反射按声明层级逐层收集、依《ByteBean 成员访问范围说明》过滤并按『名称 + 参数类型列表』去重（离目标最近者优先）」为基准，被测入口为 `ByteBeanMemberResolver.resolveMethods` 与 `MethodAccessors`；只比较集合成员，不比较顺序或索引值。并发用例的线程数、同步方式、判定标准与可重复触发条件依 `../../测试规范.md` §5.6 约定写明。

## 5.1 方法发现一致性（DF-001 ~ DF-003）

### DF-001：多层继承链的方法发现一致性

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | 方法发现入口在三层继承链上的收录与同签名去重结果 |
| 前置条件 | 夹具 M（再派生类 → 派生类 → 基准类）；各层含不同可见性实例方法；中层覆写基准类的 `parentPublic()`；基准类含 `parentStatic()` |
| 输入 | 以 M 为目标构造基准集合，分别取 `ByteBeanMemberResolver.resolveMethods(M.class)` 与 `MethodAccessors.of(M.class)` 的索引查询结果 |
| 预期结果 | 两入口按「名称 + 参数类型」得到的集合与基准集合完全相等；三层实例方法均收录；`parentPublic()` 仅保留中层声明且调用返回中层覆写结果；`parentStatic()` 查询返回 `-1` |
| 依据 | `【成员访问范围·方法】`继承链、同签名当前类优先、`static` 排除；`【本文档约定】`查询返回形式 |
| 优先级 | P0 |
| 承载文件 | `invoker/method/scenario/MethodDiscoveryConsistencyTest` |

### DF-002：接口默认方法的方法发现一致性

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | 方法发现入口对未覆写与已覆写接口默认方法的收录结果 |
| 前置条件 | 夹具 H 的 `DefaultMethodImplEntity` 未覆写默认方法；夹具 N 自行覆写同名同参默认方法 |
| 输入 | 分别以两个实体为目标构造含接口默认方法的基准集合，取两入口的发现结果与索引查询结果，并调用 `defaultMethod()` |
| 预期结果 | 两入口集合与各自基准集合相等；未覆写时收录接口默认方法且调用返回 `"default-method"`；已覆写时同名同参仅保留实体声明且调用返回 `"override-method"` |
| 依据 | `【成员访问范围·方法】`接口默认方法、同签名当前类优先；`【本文档约定】`查询返回形式 |
| 优先级 | P1 |
| 承载文件 | `invoker/method/scenario/MethodDiscoveryConsistencyTest` |

### DF-003：桥接与合成方法的排除一致性

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | 方法发现入口对编译器生成适配动作的排除与真实动作的保留 |
| 前置条件 | 夹具 K 同时具备真实方法 `apply(String)` 与桥接方法 `apply(Object)`；反射基准中确认桥接方法存在且带合成标志 |
| 输入 | 以 K 为目标构造基准集合，查询两入口对 `apply(Object)` / `apply(String)` 的发现结果，并通过统一索引调用 `apply(String)` |
| 预期结果 | 两入口集合均不含 `apply(Object)`；`getMethodIndex("apply", Object.class)` 返回 `-1`；`apply(String)` 可定位且调用返回入参字符串长度 |
| 依据 | `【成员访问范围·方法】`不入索引之 `synthetic` 方法 / 桥接方法行；`【本文档约定】`查询返回形式 |
| 优先级 | P1 |
| 承载文件 | `invoker/method/scenario/MethodDiscoveryConsistencyTest` |

## 5.2 并发调用场景（DF-004 ~ DF-005）

> 同步方式统一为：`CyclicBarrier` 等待全部线程就绪后同一时刻放行，`CountDownLatch` 收集完成信号，主线程以 30 秒为超时上限；断言只依赖可观察的返回值、异常与耗时上限，不断言内部实现类型。

### DF-004：并发首次定位同一目标类型的一致性

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | 首次并发触发同一目标类型的方法发现、索引查询与调用 |
| 前置条件 | 16 个执行单元；夹具 A；每个执行单元持有独立实例；全部单元在屏障处等待 |
| 输入 | 同时调用 `MethodAccessors.of(TestMethodEntity.class)`，各单元查询 `getInt()` / `setInt(int)` 的位置编号，向自身实例写入互不相同的整数值并读回 |
| 预期结果 | 无异常、30 秒内全部完成；所有单元得到相同的两个位置编号（均 ≥ 0）；每个实例读回值等于自身写入值；重复运行判定标准不变 |
| 依据 | `【本文档约定】`位置编号稳定、重复构建不改变调用语义；`../../测试规范.md` §5.6 并发用例要求 |
| 优先级 | P1 |
| 承载文件 | `invoker/method/scenario/MethodInvokerConcurrencyScenarioTest` |

### DF-005：并发多实例交替读写的一致性

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | 共享已定位动作清单下多执行单元、多实例的交替读写 |
| 前置条件 | 8 个执行单元共享同一个 `MethodAccessors` 实例；每个单元持有两个独立实例；统一屏障放行与完成信号 |
| 输入 | 每个单元连续 50 轮，按「单元编号 × 1000 + 轮次」向自身第一个实例写入并读回，按「单元编号 × 1000 + 轮次 + 500」向第二个实例写入并读回 |
| 预期结果 | 无异常、30 秒内全部完成；每轮读回值与当轮写入值逐一相等；任一实例的最终状态只由所属单元对它的最后一次写入决定；重复运行判定标准不变 |
| 依据 | `【本文档约定】`调用结果只取决于目标实例与入参、多实例互不串扰；`../../测试规范.md` §5.6 并发用例要求 |
| 优先级 | P1 |
| 承载文件 | `invoker/method/scenario/MethodInvokerConcurrencyScenarioTest` |

---

## 附录 A · 成员访问范围说明「方法访问范围」覆盖对照

| 规则条款（详见 `../../../README.md`） | 对应用例 | 覆盖 |
| :--- | :--- | :--- |
| 方法 · 当前类实例方法（全部权限） | FT-004 ~ FT-006 | ✅ |
| 方法 · 父类实例方法（全部权限） | FT-007 ~ FT-009 | ✅ |
| 方法 · 同签名替换 | FT-007、FT-016 | ✅ |
| 方法 · static 排除 | FT-012 | ✅ |
| 方法 · Object 声明方法排除 | FT-013、FT-014 | ✅ |
| 方法 · 子类覆写的 Object 方法 | FT-015 | ✅ |
| 方法 · final | FT-017 | ✅ |
| 方法 · abstract | FT-018 | ✅ |
| 方法 · native | FT-019 | ✅ |
| 方法 · synthetic / 桥接排除 | FT-020 | ✅ |
| 公开 API：统一索引空间 | FT-001、FT-039 | ✅ |
| 公开 API：按目标类缓存 | FT-038 | ✅ |
| 公开 API：基本类型专用 API | FT-024 ~ FT-034 | ✅ |
| 公开 API：多参数特化 invoke1~5 | FT-035 ~ FT-036 | ✅ |
| 参数数量跨过 10 个特化分支边界 | EB-052 | ✅ |

## 附录 B · 本文档约定的行为清单

以下行为**不在成员访问范围说明「方法访问范围」范围内**，由本文档定义，测试以实现符合本文档为准：

| 行为 | 对应用例 | 约定要点 |
| :--- | :--- | :--- |
| 非法索引的异常类型与消息 | EB-001 ~ EB-006、EB-051 | 统一 `IllegalArgumentException`，不用 `IndexOutOfBoundsException`；消息含索引值；聚合层须在路由前校验统一索引 |
| 方法查询返回值 | FT-003、EB-048、EB-050 | 入参为 `null` 抛 `NullPointerException`；查询不到返回 `-1`；空字符串按未命中处理；不提供抛异常的严格查询入口 |
| 重载精确匹配口径 | FT-021 ~ FT-023 | 必须同时匹配**方法名 + 参数类型列表**（含顺序），不做自动拓宽 |
| 基本类型返回值特化 API 返回类型不匹配 | EB-007 ~ EB-014 | 返回类型不是该特化类型时抛 `IllegalArgumentException` |
| 参数类型不匹配 | EB-015 ~ EB-022 | 参数类型不匹配抛 `IllegalArgumentException`；基本类型参数遇 `null` 抛 NPE；引用类型参数允许 `null` |
| 参数数量不设上限 | EB-052 | 超过 10 个参数时通用入口仍可调用，两条实现路径结果一致 |
| `null` 实例 | EB-023 ~ EB-026 | 抛 `NullPointerException` |
| `null` 参数值 | EB-017 ~ EB-021 | 基本类型参数拆箱失败抛 NPE；引用类型参数允许 `null` |
| 极值传递精度 | EB-027 ~ EB-040 | 浮点按 `Float.compare` / `Double.compare` 语义，整数按精确值 |
| 超过 5 参的方法不进入特化表 | FT-036 | 只能用通用 `invoke`，但仍参与索引分配 |
| 空方法类返回空 Holder | FT-042 | 工厂 `MethodAccessors.of(NoMethodEntity.class)` 返回空 Holder（`isEmpty()` 为 true） |
| 多实例独立 | EB-044 | 同一基础 invoker 实例对不同实例互不串扰（两条路径各自执行） |
| 接口默认方法收录 | FT-044 | 随同步索引收录接口默认方法，并由 `MethodAccessors` 按接口声明类路由调用 |

## 附录 C · 方法规则变更记录

| 日期 | 规则变更 | 用例影响 |
| :--- | :--- | :--- |
| 2026-12-09 | 编号维护约定补充：测试代码不保留废弃用例 | 0.6 同步；`EB-049` 等占位编号只保留在本文档侧 |
| 2026-12-09 | 同步 README 分组改名：方法规则中的「硬约束排除」分组现名「不入索引」 | 3.4 标题与引言、FT-020、DF-003 依据措辞同步；用例编号与预期不变 |
| 2026-12-08 | 对齐索引查询 null 入参契约：方法名/参数类型数组/反射方法对象为 null 抛 NPE，空字符串仍返回 -1 | 0.1、0.4、EB-048 ~ EB-050、附录 B 同步 |
| 2026-12-07 | **去污染重写**：去除对实现代码 / 调用链 / 实现细节 / 现有测试的引用，预期改以成员访问范围说明与公开 API 契约推导；`of` 无可用方法统一按「返回空 Holder（`isEmpty()` 为 true）」表述；`EB-008` 等返回类型不匹配预期改按 `MethodInvoker` Javadoc 的 `IllegalArgumentException`；`EB-050` 明确为返回 `-1` | 0.2 标注表、0.4 约定 1~9、0.5 映射表、FT-040 / FT-041、EB-008 ~ EB-014、EB-050、附录 A / B / C 同步 |
| 2026-12-07 | 文档修订：依据来源统一为成员访问范围说明 + 公开 API，补充优先级与副作用约定，删除“基于现有实现逻辑编写”表述；>10 参场景按参数数量临界点登记为边界用例 EB-052 | 原 FT-045 取消并改号为 EB-052；夹具 L 新增；0.5 / 0.4 / 二 / 4.6 / 附录 A / 附录 B / 附录 C 同步 |
| 2026-12-04 | 初始版本，依据 `../../../README.md`「方法访问范围」5 条有效行与方法域对外契约推导 | — |
| 2026-12-05 | 规则来源迁移：方法规则正文只保留在 `../../../README.md`，本文件删除重复规则表与总纲，改为条款引用 | 用例编号与预期不变；0.1 / 0.2 / 一 / 3.2 ~ 3.5 / 附录 A / 附录 B 的标注与措辞同步调整 |
| 2026-12-04 | 索引契约调整为两层：`MethodAccessors` 统一索引 + 基础 invoker 声明类局部索引；新增按声明类路由调度 | 修订公共约定 4/9；新增 FT-043 / FT-044、EB-051 |
| 2026-12-04 | `invoker/method` 测试按本用例文档重做镜像拆分 | 新增 FT/EB 抽象共用基类与两条路径的具体测试类；新增 B~G/K 夹具及夹具 A 极值方法；聚合层边界 EB-048~EB-051 归 `MethodAccessorsTest` |
| 2026-12-04 | 移除 `MethodAccessors` 的 `getMethodIndexOrThrow`（按名 / 按 `Method` 两个重载），查询失败统一返回 `-1` | `EB-049` 废弃并保留占位（`null` / 空方法名由 `EB-048` 覆盖）；`FT-003` 去除严格查询断言；`0.4` 约定 2、`4.7` 与附录 B 同步调整 |
| 2026-12-05 | 规则变更：编译器合成的成员（`synthetic` / 桥接方法 / `synthetic` 构造器）一律排除在索引之外。`../../../README.md` 方法规则的「修饰符」行拆分为「final/abstract/native 收录」和「synthetic/桥接 排除」 | FT-020 预期从「返回有效索引」改为「不进入索引」；覆盖矩阵、附录 A、本变更记录同步更新 |

## 附录 D · 业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 规则引擎动态调用 getter / setter | FT-004 ~ FT-009、FT-024 ~ FT-037 | 全部实例方法可索引可调用；基本类型特化与多参入口 |
| 框架回调与接口默认方法 | FT-015、FT-044 | 同签名当前类优先；接口 default 方法按接口 owner 路由 |
| 插件化多参数调用 | FT-035 ~ FT-037、EB-052 | 0~多参调用；>10 参路径结果一致 |
| 配置按方法名 / 参数类型定位调用点 | FT-021 ~ FT-023、EB-015 ~ EB-022 | 精确匹配、不拓宽、不装箱兼容 |

### 业务测试点映射（BT → 用例）

依据 `MethodInvoker业务测试分析文档.md`，逐条映射 BT 测试点到本文档用例。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 当前类各可见性实例方法 | FT-004 ~ FT-006 | 公开/私有/受保护/包内实例方法 |
| BT-002 父类实例方法 | FT-007 ~ FT-009、FT-043 | 父类各权限与继承链 |
| BT-003 接口默认方法 | FT-044 | 接口默认方法调用 |
| BT-004 同签名覆写当前类优先 | FT-016 | 子类定义替换父类定义 |
| BT-005 重载精确匹配 | FT-021 ~ FT-023 | 按参数类型精确匹配 |
| BT-006 属于类型本身的方法不参与 | FT-012 | static 方法不进索引 |
| BT-007 通用根类型方法排除与覆写 | FT-013 ~ FT-015 | Object 方法排除、覆写按普通方法处理 |
| BT-008 编译器生成与桥接方法排除 | FT-020 | synthetic 与桥接不进索引 |
| BT-009 不可再覆写/仅声明/本地实现不额外过滤 | FT-017 ~ FT-019 | final/abstract/native 方法收录 |
| BT-010 基础类型专用入口 | FT-024 ~ FT-037、EB-007 ~ EB-014 | 返回值与入参特化、多参入口 |
| BT-011 非法位置编号拦截 | EB-001 ~ EB-006 | 负数/越界/极值统一拦截 |
| BT-012 空实例与参数不符拦截 | EB-015 ~ EB-026 | 实例为空、参数类型不符 |
| BT-013 重复调用状态一致 | EB-041 ~ EB-045 | 连续/交替/多实例/递归调用 |
| BT-014 多层对象关系下的方法发现一致性 | DF-001 | 三层继承链收录与同签名去重 |
| BT-015 共享行为约定提供的默认能力一致性 | DF-002 | 接口默认方法收录与覆写 |
| BT-016 泛型兼容适配动作的排除一致性 | DF-003 | 桥接 / 合成方法排除 |
| BT-017 并发首次定位同一类型的一致性 | DF-004 | 16 线程统一放行、索引与读写结果一致 |
| BT-018 并发多实例交替读写的一致性 | DF-005 | 8 线程 × 50 轮、多实例互不串扰 |

`BT-001 ~ BT-018` 均有对应用例，无覆盖缺口。
