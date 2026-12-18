# MethodGroup 测试用例

> 本文档是 `MethodGroup` 的用例来源，预期只取自 [`../../../README.md`](../../../README.md#方法访问范围)、[`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md)（§2.2 缓存、§3.2 索引与路由）与 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md)；不得以当前实现或既有测试反向改写契约。
> 类名、包路径、镜像拆分按 [`../../工程规范.md`](../../工程规范.md) 执行；代码编号与断言以本文档为准。

---

## 〇、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【ai-访问器规范】` | 统一索引与声明类局部索引的口径、`MethodGroup` 视图缓存与路由（§2.2、§3.2） |
| `【ai-解析器规范】` | 方法准入与排序（`MethodGroup` 分组的输入） |
| `【公开 API】` | `MethodGroup.of` / `MethodGroup.localOf` / `filterDeclared` / `methodAllList` 的签名与 Javadoc |
| `【本文档约定】` | README 与设计规范未约束的测试层可判定口径 |

**编号口径**：本文档独立起编——完整功能测试（`FT`）自 `FT-001`、领域功能测试（`DF`）自 `DF-001` 顺延，跨文档不共用编号空间（与 `FieldAccessors` / `MethodAccessors` 等文档一致）。方法域「调用与查询」的 `FT` / `EB` 用例仍由 [`MethodInvoker测试用例.md`](./MethodInvoker测试用例.md) 与 [`MethodAccessors测试用例.md`](./MethodAccessors测试用例.md) 承载，本文档只登记分组结果自身的规则与一致性。归入 `DF` 的理由：被测对象是「同一份分组结果在全局 / 局部两个视图与两套索引空间中的一致性」，属跨实现一致性规则，不是单一主类的正常路径或边界。

**口径来源**：全局 / 局部两视图的语义、两套索引空间的换算与视图缓存见 [`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) §2.2、§3.2 与 [`../../../README.md`](../../../README.md#方法访问范围)；本文档不复述契约，只登记测试层可判定口径。

1. **用例不断言对象实例身份**，只断言内容、顺序与索引；弱引用条目的 GC 回收探针不纳入用例。
2. 新增用例在所属分组末尾顺延，废弃编号直接删除、不复用。

---

## 一、完整功能测试（FT-001 ~ FT-009）

> 全部用例以夹具 `MethodGroupEntity`（0～5 参、8 种基本返回类型、`overloaded` 重载各一）为目标类型，经单一路径 `MethodGroup.of` 断言；不存在字节码 / 句柄双路径。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `methodAllList` 与 `method0List` ~ `method5List` | 夹具目标类分组成功（`ok()` 为 true） | 先按 `methodAllList` 建立「索引 → 方法」映射，再逐一比对六个按参数个数分桶的列表 | 分桶列表中每个方法的索引都能在 `methodAllList` 中找到，且指向同一方法；不存在映射缺失或方法不一致 | 无 | P0 | `【ai-访问器规范】`§3.2-1、§3.2-6 |
| FT-002 | `methodAllList` | 夹具目标类分组成功 | 按列表顺序遍历 | 第 `i` 个方法的索引等于 `i`，索引自 0 起连续无跳号 | 无 | P0 | `【ai-访问器规范】`§3.2-1 |
| FT-003 | `MethodGroup.of` | 目标类型为 `Object.class`（声明方法全部被过滤） | `of(Object.class)` | 返回非 `null` 的分组对象；调用方以 `ok()` 判断是否可用，不抛异常 | 无 | P0 | `【ai-访问器规范】`§2.2 空结果语义 |
| FT-004 | `method0List` ~ `method5List` | 夹具目标类分组成功 | 分别读取六个分桶列表的规模 | 0 参桶至少 1 项；1 参桶至少 9 项（8 种基本类型各一 + `overloaded(int)`）；2 参、3 参、4 参、5 参桶各至少 1 项 | 无 | P0 | `【ai-访问器规范】`§3.2-1 参数个数分桶 |
| FT-005 | `method1List` / `method2List` 与 `methodAllList` | 夹具含同名重载 `overloaded(int)` 与 `overloaded(int, int)` | 分别从 1 参桶与 2 参桶取同名重载，再按方法对象在 `methodAllList` 中定位 | 两处索引与 `methodAllList` 中同一方法的索引完全一致；同名重载分属不同桶、各占独立索引 | 无 | P0 | `【ai-访问器规范】`§3.2-1、§3.2-6 |
| FT-006 | `method0List` ~ `method5List` | 夹具目标类分组成功 | 逐个分桶检查其内部索引序列 | 分桶内索引自桶首起逐项递增 1，无跳跃；空桶与单元素桶直接判定通过；桶首不必为 0 | 无 | P0 | `【ai-访问器规范】`§3.2-6（tableswitch 连续段前提） |
| FT-007 | `methodAllList` | 夹具目标类分组成功 | 收集全部索引构成集合 | 索引互不重复；索引数量等于方法数；最大索引等于方法数减 1 | 无 | P0 | `【ai-访问器规范】`§3.2-1 |
| FT-008 | `method0List` ~ `method2List` | 夹具 `MethodGroupOrderEntity`（同归类内返回类型 / 参数类型权重与声明顺序相反） | 分别读取 0 参、1 参、2 参归类，比对成员相对顺序 | 0 参归类中 `int` 返回值成员先于引用返回值成员；1 参归类按入参 `int` → `long` → 引用排序，入参同类型时 `long` 返回值先于引用返回值；2 参归类中 `int` 返回值成员先于引用返回值成员；同权重成员保持视图顺序 | 无 | P1 | `【ai-访问器规范】`§3.2-1 类型权重排序、§3.2-6 |
| FT-009 | `method3List` ~ `method5List` 与全量清单中的其余桶 | 夹具 `MethodGroupDeepBucketEntity`（3~5 参与 6 参方法的返回类型权重与声明顺序相反） | 分别读取 3/4/5 参归类与全量清单，比对成员相对顺序 | 3/4/5 参归类中 `int` 返回值成员先于引用返回值成员；6 参方法不进入 0~5 参归类，且在其余桶内 `int` 返回值成员先于引用返回值成员 | 无 | P1 | `【ai-访问器规范】`§3.2-1 类型权重排序 |

---

## 二、领域功能测试（DF-001 ~ DF-003）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DF-001 | `MethodGroup.of` / `filterDeclared` / `MethodGroup.localOf` | 父子同签名夹具（两层）与三层继承夹具（各层同签名覆写） | 对每个目标类逐层调用 `of(目标类).filterDeclared(声明类)` 与 `localOf(声明类)` | 全局视图按声明类过滤后的序列是对应局部视图的子序列，内容与相对顺序一致（被后代覆写的同签名方法只留在子类分组）；视图缓存命中或重建不改变该结论 | 无 | P1 | `【ai-访问器规范】`§3.2-4 |
| DF-002 | `MethodGroup.of` / `MethodGroup.localOf` | 三层继承夹具 | 分别取目标类、其父类、其祖父类的局部视图，并与全局视图按声明类过滤后的序列比较 | 每个全局过滤结果都是对应局部视图的子序列；局部视图下标（0 起连续）与其在全局过滤序列中的相对位置一一对应 | 无 | P1 | `【ai-访问器规范】`§3.2-4、INV-04 |
| DF-003 | `MethodAccessors` 统一索引调用 + 声明类基础 `MethodInvoker` 局部索引调用 | 父子夹具中父类声明、子类未覆写的方法，被子类实例调用 | 分别按统一索引经聚合层调用、按局部视图下标经父类基础 invoker 调用同一方法 | 两条路径返回相同的业务结果，证明确实完成了「统一索引 → 局部索引」换算；被父类同签名覆写的方法不在子类统一索引中，只能经父类访问器调用 | 无 | P1 | `【ai-访问器规范】`§3.2 索引与路由、INV-03 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `MethodGroupTest` | `bytebean-core/src/test/java/.../core/internal/support/model/MethodGroupTest.java` | FT-001 ~ FT-009 |
| `MethodGroupConsistencyTest` | `bytebean-core/src/test/java/.../core/internal/support/model/scenario/MethodGroupConsistencyTest.java` | DF-001 ~ DF-003 |

夹具归属：`MethodGroupTest` 使用 `fixtures/model/MethodGroupEntity`（0~5 参、八种基本类型返回值与重载方法）、`fixtures/model/MethodGroupOrderEntity`（归类内类型权重与声明顺序相反，供 FT-008 锁定 0~2 参归类内排序）与 `fixtures/model/MethodGroupDeepBucketEntity`（3~5 参与 6 参方法的返回类型权重与声明顺序相反，供 FT-009 覆盖深桶与其余桶）；`MethodGroupConsistencyTest` 复用 `fixtures/method/SameSignatureChildEntity`（父子同签名，DF-003 取其中未被覆写的方法）与 `fixtures/resolver/ResolverDeepChildEntity`（三层继承、各层同签名 `getValue`）。

---

## 四、业务测试点映射（BT → 用例）

依据 [`MethodGroup业务测试分析文档.md`](./MethodGroup业务测试分析文档.md)，逐条映射。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 全量清单与声明类型清单的一致 | DF-001 | 全量视图按声明类型拆分后与声明类型清单逐项一致 |
| BT-002 两套位置体系的换算与调用一致 | DF-002、DF-003 | 局部下标与统一位置一一对应；两条调用路径结果相同 |
| BT-003 分桶清单与位置编号的自洽 | FT-001 ~ FT-007 | 分桶索引回指全量清单、全量索引自 0 连续且唯一、桶内连续、空目标类型可判定 |
| BT-004 同一参数个数归类内的类型分组顺序 | FT-008、FT-009 | 归类内按「参数类型 → 返回类型 → 视图顺序」排序，同权重保持原有相对顺序；3~5 参与其余桶按返回类型排序 |
