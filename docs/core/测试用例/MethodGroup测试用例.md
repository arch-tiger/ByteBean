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

**编号口径**：本文档独立起编，领域功能测试（`DF`）自 `DF-001` 顺延；方法域的完整功能 / 极端边界用例（`FT` / `EB`）仍由 [`MethodInvoker测试用例.md`](./MethodInvoker测试用例.md) 与 [`MethodAccessors测试用例.md`](./MethodAccessors测试用例.md) 承载，本文档不重复登记。归入 `DF` 的理由：被测对象是「同一份分组结果在全局 / 局部两个视图与两套索引空间中的一致性」，属跨实现一致性规则，不是单一主类的正常路径或边界。

**核心口径**：
1. `of(targetClass)` 返回面向目标类及其继承链的全局视图（统一索引空间）；`localOf(declaringClass)` 返回该声明类自身方法的局部视图（局部索引空间），等价于 `of(declaringClass).filterDeclared(declaringClass)`。
2. 两个入口按类弱引用缓存：不承诺同一 `Class` 复用同一对象，条目被回收后按同源规则重建；**用例不断言对象实例身份**，只断言内容、顺序与索引，弱引用条目的 GC 回收探针不纳入用例。
3. 同一声明类的方法在全局与局部视图中的相对顺序必须一致；全局视图按 `declaringClass` 过滤后的序列必须与局部视图逐项相同。
4. 统一索引与局部索引各自从 0 连续分配、互不混用；聚合层按统一索引路由时转换为声明类局部索引，两套索引的换算结果必须与局部视图下标一致。
5. 新增用例在所属分组末尾顺延，废弃编号直接删除、不复用。

---

## 一、领域功能测试（DF-001 ~ DF-003）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DF-001 | `MethodGroup.of` / `filterDeclared` / `MethodGroup.localOf` | 父子同签名夹具（两层）与三层继承夹具（各层同签名覆写） | 对每个目标类逐层调用 `of(目标类).filterDeclared(声明类)` 与 `localOf(声明类)` | 两个序列的「声明类 + 名称 + 参数类型」逐项相等、顺序相同；视图缓存命中或重建不改变该结论 | 无 | P1 | `【ai-访问器规范】`§3.2-4 |
| DF-002 | `MethodGroup.of` / `MethodGroup.localOf` | 三层继承夹具 | 分别取目标类、其父类、其祖父类的局部视图，并与全局视图按声明类过滤后的序列比较 | 每个声明类的局部视图与全局视图过滤结果完全相同；局部视图下标（0 起连续）与统一索引列表中的相对位置一一对应 | 无 | P1 | `【ai-访问器规范】`§3.2-4、INV-04 |
| DF-003 | `MethodAccessors` 统一索引调用 + 声明类基础 `MethodInvoker` 局部索引调用 | 父子同签名夹具，父类声明方法被子类实例调用 | 分别按统一索引经聚合层调用、按局部视图下标经父类基础 invoker 调用同一方法 | 两条路径返回相同的业务结果（子类实例按虚分派命中覆写实现），证明确实完成了「统一索引 → 局部索引」换算 | 无 | P1 | `【ai-访问器规范】`§3.2 索引与路由、INV-03 |

---

## 二、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `MethodGroupConsistencyTest` | `bytebean-core/src/test/java/.../core/support/model/scenario/MethodGroupConsistencyTest.java` | DF-001 ~ DF-003 |

夹具归属：复用 `fixtures/method/SameSignatureChildEntity`（父子同签名）与 `fixtures/resolver/ResolverDeepChildEntity`（三层继承、各层同签名 `getValue`），不新增夹具。`MethodGroup` 位于 `core/support/model`，领域功能测试按工程规范放在同域 `scenario/` 下。

---

## 三、业务测试点映射（BT → 用例）

依据 [`MethodGroup业务测试分析文档.md`](./MethodGroup业务测试分析文档.md)，逐条映射。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 全量清单与声明类型清单的一致 | DF-001 | 全量视图按声明类型拆分后与声明类型清单逐项一致 |
| BT-002 两套位置体系的换算与调用一致 | DF-002、DF-003 | 局部下标与统一位置一一对应；两条调用路径结果相同 |
