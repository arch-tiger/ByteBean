# MethodInvoker 设计规范

本文档定义 `MethodInvoker` 与 `MethodAccessors` 的职责边界、索引语义与调用契约，是 `../测试用例/MethodInvoker测试用例.md` 的设计依据。

> 规则来源：[`../../../README.md`](../../../README.md#方法访问范围)（唯一真实来源）。本文件只描述“方法如何被索引、路由与调用”，不描述解析器如何过滤成员（见 `ByteBeanMemberResolver` 设计规范），也不复述规则正文。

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

### 2.4 与 `FieldAccessors` 的局部索引建立方式对比

两套体系都要做「统一索引 → 局部索引」转换，均采用同源重建局部视图 + 显式键映射，但排序职责不同：

| 维度 | `MethodAccessors`（本规范） | `FieldAccessors`（见 `FieldInvoker设计规范.md` §3.3.1） |
| :--- | :--- | :--- |
| 全局列表顺序 | 按「方法名 → 方法描述符」排序，不按声明类层级 | 按「类层级 → 类型描述符 → 字段名」排序，同声明类连续 |
| 局部索引建立 | `MethodGroup.of(declaringClass).filterDeclared(declaringClass)` 重建局部视图，以 `Method` 对象为键显式映射 | `resolveFields(declaringClass).filter(declaringClass == targetClass)` 重建声明类字段表，以字段名为键显式映射 |
| 基础 invoker 建表口径 | 字节码 / MethodHandle 均用同一 `filterDeclared` 表达式重建，两条路径同源 | 字节码 / VarHandle 均用同一 `resolveFields(...).filter(...)` 表达式重建，两条路径同源 |
| 对排序的依赖 | 不依赖同一声明类连续；父类与子类方法交错排列也不会错位 | 三级排序保证统一索引稳定与类内有序；不依赖「统一列表连续段等于声明类自身字段表」 |
| 映射缺失保护 | 局部映射查不到方法时抛 `IllegalStateException` 快速失败 | 局部映射查不到字段时抛 `IllegalStateException` 快速失败 |

> 字段侧曾采用「靠排序保证连续 + 递增游标」推算局部索引，父类字段被子类同名字段遮蔽、统一列表缺项时会错位；现已改为与基础 invoker 同源重建并显式映射，见 `FieldInvoker设计规范.md` §3.3.1。方法侧始终采用显式 `Method` 键映射，`resolveMethods` 不按子类→父类排序仍然安全。对应实现见 `MethodAccessors` 类注释。

---

## 3. 路由规则

路由范围以 [`../../../README.md`](../../../README.md#方法访问范围) 为准，本节只描述已进入索引的方法如何路由，不复述规则正文。

| 场景 | 全局列表归属 | 路由目标 |
| :--- | :--- | :--- |
| 当前类声明方法 | 当前类 | 当前类基础 invoker |
| 父类 public/protected/包私有方法 | 父类 | 父类基础 invoker |
| 父类 private 方法 | 父类 | 父类基础 invoker，生成类与声明类是 nestmate，使用 `INVOKEVIRTUAL` 精确调用 |
| 接口 default 方法 | 接口 | 接口基础 invoker，`INVOKEINTERFACE` |
| 子类覆写父类方法 | 只保留子类声明 | 子类基础 invoker |
| 按规则不进入索引的方法 | 不在全局列表 | 不路由 |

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
- 字节码生成失败时回退 `MethodHandleInvoker`；`privateLookupIn` 失败导致无法取得 lookup 时不在此列，见 §4.3

### 4.2 MethodHandle 路径

`MethodHandleInvoker.of(declaringClass)`：

- 同样对 `MethodGroup.of(declaringClass)` 调用 `filterDeclared(declaringClass)`，只保留当前类声明的方法
- 通过 `privateLookupIn(declaringClass)` 取得 lookup
- `unreflect(method)` 得到 MethodHandle，private / 接口 default / abstract 方法均由 JVM 处理分派与权限

### 4.3 接口约束

两种基础实现都不得假设 owner 一定是普通类；接口 default 方法必须以接口为 owner 并生成 `INVOKEINTERFACE`。两条路径都依赖 `privateLookupIn`；若 JDK 内部接口不允许该 lookup，字节码路径与 MethodHandle 路径均无法构建，聚合层报告明确的生成失败，不做二次回退。

### 4.4 多参数调用的实现约束

方法调用方契约不限制参数个数，两条基础路径必须在同一索引上产出一致结果（INV-06）。MethodHandle 路径按参数数量分流：不超过 10 个参数时使用预置的 `invokeExact` 特化入口降低调用开销；超过 10 个参数时改用 `invokeWithArguments`，该入口本身支持任意参数个数，不构成对外限制。

降级评分基准中参数超过 10 个时曾出现的 `WrongMethodTypeException`（见 `../性能基准/MethodInvokerDegradeScoreJMH性能报告.md`）来自调用点把参数数组作为单个 vararg 元素传入、未按 `invokeWithArguments` 要求展开；这是调用点用法错误，不是 >10 参路径的设计限制。`invokeWithArguments(Object... arguments)` 只展开传入数组的直接元素，不会递归展开嵌套数组；`invokeWithArguments(a, b, c)` 与 `invokeWithArguments(new Object[]{a, b, c})` 等价，两种写法都受支持。本场景必须构造扁平数组，是因为入口把接收者 `instance` 与方法参数 `args` 分开持有，`(instance, args)` 会被视为两个实参，其中第二个是 `Object[]` 本身。调用点现已改为构造 `[instance, args[0], ..., args[n-1]]` 后调用，并将 `null` 参数数组归一为空数组；`EB-052` 已在测试代码中覆盖 >10 参分支，该分支不再进入 JMH 规模矩阵。

---

## 5. 缓存策略与失效条件

`MethodAccessors` 按目标 `Class` 缓存聚合层实例；不同 `Class`（含不同 ClassLoader 加载的同名类）互不命中。缓存由 `bytebean-shaded` 重定位后的 Caffeine 提供，键与值均使用弱引用，不向调用方传递原始 Caffeine 依赖（见 `../../设计规范.md#21-缓存依赖不得传递到调用方`）。基础 invoker 按声明类共享实例，生命周期随聚合层条目一并结束。

缓存条目可在目标 `Class` 仍被强引用时因弱值被 GC 而失效，后续 `of` 会重新构建，因此不承诺同一 `Class` 重复 `of` 返回同一实例；目标 `Class` 不再被强引用时弱键条目随 GC 回收。当前不提供手动失效入口，也不设容量或过期策略；缓存命中与重建都不改变索引与调用语义。

---

## 6. 不变量

| 编号 | 约束 |
| :--- | :--- |
| INV-01 | 基础 invoker 只接收声明类局部索引，越界抛 `IllegalArgumentException` |
| INV-02 | `MethodAccessors` 接收统一索引，越界在路由前抛 `IllegalArgumentException` |
| INV-03 | 同一声明类方法在全局与局部视图中的相对顺序一致 |
| INV-04 | 父类方法不会被重新注册到子类基础 invoker |
| INV-05 | override 去重只发生在全局视图；局部视图不负责去重 |
| INV-06 | 两条实现路径共享相同的局部索引空间，调用结果必须一致 |

---

## 7. 对应用例文档

功能与边界用例见 `../测试用例/MethodInvoker测试用例.md`。

---

## 8. 变更说明

| 日期 | 变更 | 来源 |
| :--- | :--- | :--- |
| 2026-12-07 | 补齐缓存策略与失效条件、MethodHandle 多参数分流与调用点例外说明；同步 >10 参扁平数组修复与 null 参数归一 | 生产级文档审查与调用点修复；不变更成员访问范围说明 |
