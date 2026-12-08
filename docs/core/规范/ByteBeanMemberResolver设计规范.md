# ByteBeanMemberResolver 设计规范

本文档定义 `ByteBeanMemberResolver` 的职责边界、过滤/排序契约与索引语义，是 `support/resolver` 镜像测试的设计依据。

> 规则来源：[`../../../README.md`](../../../README.md)（字段 / 方法 / 构造器访问范围，唯一真实来源）。本文件只描述“解析器应如何产出成员列表”，不描述 invoker 运行时如何访问成员，也不复述规则正文。

---

## 1. 定位与职责

`ByteBeanMemberResolver` 是 `ReflectUtil` 原始反射视图与下游 invoker 之间的**规则收敛层**：

- `ReflectUtil` 只提供“原始视图”：含全部修饰符、父类链、同签名原始声明，不做 ByteBean 规则判断。
- `ByteBeanMemberResolver` 按 [`../../../README.md`](../../../README.md) 完成校验、过滤、去重、排序，并生成带元数据标记的稳定索引列表。
- 下游 `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors` 与基础 invoker 直接消费解析结果，不再重复判断成员准入规则。

三个公开入口：

| 入口 | 输入 | 输出 | 主要职责 |
| :--- | :--- | :--- | :--- |
| `resolveFields(Class<?>)` | 目标类 | `List<FieldAccessMeta>` | 过滤 static 与 synthetic、同名字段去重、标记 writable、三级排序 |
| `resolveMethods(Class<?>)` | 目标类 | `List<MethodAccessMeta>` | 过滤 static、Object 声明、synthetic 与桥接方法、同签名去重、标记 invokable、按名称+描述符排序 |
| `resolveConstructors(Class<?>)` | 目标类 | `List<ConstructorAccessMeta>` | 校验类可构造、收录按规则准入的声明构造器（排除 synthetic）、标记 invokable、按参数数量+描述符排序 |

---

## 2. 字段规则

字段准入以 [`../../../README.md`](../../../README.md#字段访问范围) 为准，本文件只说明解析器如何落实，不复述规则正文：

- 从原始视图收集目标类与父类链上的候选实例字段，后续过滤与排序都以解析结果为准。
- 过滤阶段跳过 `static` 字段与编译器生成的 `synthetic` 字段（如 `this$0`、`val$xxx`）；`synthetic` 过滤必须在同名字段去重之前执行，避免合成字段名占用名字空间。
- 按准入结果写入元数据：`final` 字段标记 `writable=false`，其余字段标记 `writable=true`；`transient` 不做特殊处理。
- 父子同名字段按**字段名**去重，原始视图中子类在前，保留子类声明。

排序采用三级原则，保证同一声明类字段连续且索引跨调用稳定：

1. 声明类层级：目标类字段在前，父类依次靠后。
2. 字段类型描述符升序。
3. 字段名升序。

---

## 3. 方法规则

方法准入以 [`../../../README.md`](../../../README.md#方法访问范围) 为准，本文件只说明解析器如何落实：

- 从原始视图收集当前类、继承链与接口默认方法的实例方法候选，过滤阶段按规则排除不参与索引的方法。
- `final` / `abstract` / `native` 不做额外过滤；`synthetic` 与桥接方法按规则在过滤阶段跳过，不进入后续去重与排序。
- 同签名方法由 `ReflectUtil` 原始视图去重，保留子类声明。
- 所有进入列表的方法均标记 `invokable=true`；运行时模块授权失败由 invoker 层处理，不在解析阶段预判。

排序按“方法名 → 方法描述符”，该顺序是 `MethodGroup` 分桶与全局索引分配的基础，不得随意调整。

---

## 4. 构造器规则

构造器准入以 [`../../../README.md`](../../../README.md#构造器访问范围) 为准，本文件只说明解析器如何落实：

- 从原始视图收集当前类声明的构造器候选，按规则口径纳入索引；varargs 构造器不做额外过滤，`synthetic` 构造器按规则在过滤阶段跳过。
- 只处理目标类自身声明的构造器，不向父类链扩展。
- 类级别硬约束由校验层处理：`abstract` 类与 enum 类在解析阶段直接抛 `IllegalArgumentException`，不进入索引。成员访问范围说明中「必然抛 `InstantiationException`」指绕过索引直接实例化时的 JVM 行为，不是解析器的异常契约。
- 所有进入列表的构造器均标记 `invokable=true`；private/protected 构造器能否成功创建由运行时授权决定，不在解析阶段过滤。

排序按“参数数量 → 构造器描述符”，无参构造器固定为索引 0。

---

## 5. 校验层与过滤层

| 层级 | 适用入口 | 规则 | 失败方式 |
| :--- | :--- | :--- | :--- |
| 校验层 | 三个入口 | `targetClass` 为 null | `NullPointerException` |
| 校验层 | 三个入口 | primitive / void / 数组 | `IllegalArgumentException` |
| 校验层 | `resolveConstructors` | abstract 类 / enum 类 | `IllegalArgumentException` |
| 过滤层 | `resolveFields` | static 字段、synthetic 字段、同名字段的父类声明 | 跳过当前成员 |
| 过滤层 | `resolveMethods` | static 方法、Object 声明方法、synthetic 方法、桥接方法 | 跳过当前成员 |
| 过滤层 | `resolveConstructors` | synthetic 构造器 | 跳过当前成员 |

---

## 6. 不变量

| 编号 | 约束 |
| :--- | :--- |
| INV-01 | 解析结果是索引空间的唯一事实来源；下游不得重新执行成员准入判断 |
| INV-02 | 同一目标类重复调用同一入口，返回顺序与内容一致 |
| INV-03 | 方法列表顺序是 `MethodGroup` 分桶基础，排序规则变更必须同步更新索引相关用例 |
| INV-04 | private 成员与 private 构造器在解析阶段与其他权限一视同仁 |
| INV-05 | 构造器列表不包含父类构造器 |

---

## 7. 对应用例文档

功能与边界用例见 `../测试用例/ByteBeanMemberResolver测试用例.md`。
