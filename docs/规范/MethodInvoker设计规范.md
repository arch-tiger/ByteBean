# MethodInvoker 设计规范

本文档定义 `MethodInvoker` 与 `MethodAccessors` 的职责边界、索引语义与调用契约，是 `docs/测试用例/MethodInvoker测试用例.md` 的设计依据。

> 规则来源：`README.md`「操作规则 · 方法操作规则」。本文件只描述“方法如何被索引、路由与调用”，不描述解析器如何过滤成员（见 `ByteBeanMemberResolver` 设计规范）。

---

## 1. 定位与职责

`MethodAccessors` 是聚合层，`MethodInvoker` 是基础执行层：

- `MethodAccessors` 对外暴露“目标类 + 继承链 + 接口默认方法”的**全局统一索引**，负责按方法声明类路由，并把统一索引转换为声明类内局部索引。
- `MethodInvoker` 只处理**单个声明类自己声明的方法**，不再感知继承链，也不接收跨类索引。
- `MethodGroup.of(targetClass)` 提供目标类继承链的全局视图（供 `MethodAccessors` 查询）；基础 invoker 在该视图上按声明类过滤，只保留自己声明的方法。

这使方法体系与 `FieldAccessors` / `FieldInvoker` 的“聚合路由 + 基础单层执行”架构对称。

---

## 2. 索引层

### 2.1 全局统一索引

由 `MethodGroup.of(targetClass)` 生成，范围是 `ByteBeanMemberResolver.resolveMethods(targetClass)` 的结果。上游已按“方法名 → 描述符”排序并完成同签名去重（子类优先），`MethodGroup` 再做 0/1 参重排与分桶。

全局索引用于：

- `MethodAccessors.getMethodIndex(...)` 查询
- `MethodAccessors.invoke(...)` 的公开入参
- 上层缓存与测试断言

> `getMethodIndex(name, paramTypes)` / `getMethodIndex(method)` 查询不到时返回 `-1`（`ExceptionCode.INVALID_INDEX`），由调用方自行决定如何处理；不提供抛异常的「严格查询」入口，避免同一语义两套 API。

### 2.2 声明类局部索引

由基础 invoker 对 `MethodGroup.of(declaringClass)` 调用 `filterDeclared(declaringClass)` 得到，只保留 `method().getDeclaringClass() == declaringClass` 的方法并重新连续编号。它只用于基础 invoker 的 `tableswitch` / MethodHandle 数组下标，从 0 连续编号。

局部视图按声明类独立过滤，不受目标类是否覆写某个父类方法影响；被子类覆写而从全局列表移除的父类方法仍可留在父类局部视图中，但不会获得全局索引，因而不可能被外部调用。

### 2.3 索引转换

`MethodAccessors` 为每个全局索引保存：

- `MethodInvoker invoker`：对应声明类的基础 invoker
- `int localIndex`：该方法在该声明类局部视图中的下标

转发表时先校验全局索引，再调用 `invoker.invokeXxx(localIndex, instance, args...)`。全局索引不得直接传给基础 invoker。

---

## 3. 路由规则

| 场景 | 全局列表归属 | 路由目标 |
| :--- | :--- | :--- |
| 当前类声明方法 | 当前类 | 当前类基础 invoker |
| 父类 public/protected/包私有方法 | 父类 | 父类基础 invoker |
| 父类 private 方法 | 父类 | 父类基础 invoker，生成类与声明类是 nestmate，使用 `INVOKEVIRTUAL` 精确调用 |
| 接口 default 方法 | 接口 | 接口基础 invoker，`INVOKEINTERFACE` |
| 子类覆写父类方法 | 只保留子类声明 | 子类基础 invoker |
| `Object` 声明方法 | 不进入索引 | 不路由 |

同一声明类的方法共享同一个基础 invoker 实例，按声明类缓存。

---

## 4. 基础 invoker 契约

### 4.1 字节码路径

`MethodByteCodeInvoker.of(declaringClass)`：

- 先取 `MethodGroup.of(declaringClass)`，再调用 `filterDeclared(declaringClass)` 丢弃非当前类方法，结果作为局部索引空间
- 生成类以 `declaringClass` 为 owner 做 `CHECKCAST`
- 调用指令由 owner 类型决定：
  - 接口声明 → `INVOKEINTERFACE`
  - 类声明（含 private，生成类与声明类是 nestmate）→ `INVOKEVIRTUAL`
- 生成失败时回退 `MethodHandleInvoker`

### 4.2 MethodHandle 路径

`MethodHandleInvoker.of(declaringClass)`：

- 同样对 `MethodGroup.of(declaringClass)` 调用 `filterDeclared(declaringClass)`，只保留当前类声明的方法
- 通过 `privateLookupIn(declaringClass)` 取得 lookup
- `unreflect(method)` 得到 MethodHandle，private / 接口 default / abstract 方法均由 JVM 处理分派与权限

### 4.3 接口约束

两种基础实现都不得假设 owner 一定是普通类；接口 default 方法必须以接口为 owner 并生成 `INVOKEINTERFACE`。若 JDK 内部接口不允许 `privateLookupIn`，由聚合层回退到 MethodHandle 或报告明确的生成失败。

---

## 5. 不变量

| 编号 | 约束 |
| :--- | :--- |
| INV-01 | 基础 invoker 只接收声明类局部索引，越界抛 `IllegalArgumentException` |
| INV-02 | `MethodAccessors` 接收统一索引，越界在路由前抛 `IllegalArgumentException` |
| INV-03 | 同一声明类方法在全局与局部视图中的相对顺序一致 |
| INV-04 | 父类方法不会被重新注册到子类基础 invoker |
| INV-05 | override 去重只发生在全局视图；局部视图不负责去重 |
| INV-06 | 两条实现路径共享相同的局部索引空间，调用结果必须一致 |

---

## 6. 对应用例文档

功能与边界用例见 `docs/测试用例/MethodInvoker测试用例.md`。
