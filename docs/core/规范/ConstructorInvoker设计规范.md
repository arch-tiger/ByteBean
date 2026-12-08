# ConstructorInvoker 设计规范

本文档定义 `ConstructorInvoker` 与 `ConstructorAccessors` 的职责边界、索引语义与实例化契约，是 `../测试用例/ConstructorInvoker测试用例.md` 与 `../测试用例/ConstructorAccessors测试用例.md` 的设计依据。

> 规则来源：[`../../../README.md`](../../../README.md#构造器访问范围)（6 条有效行，唯一真实来源）。
> 本文件只解释**这些规则如何被 invoker 层与聚合层实现**，不重新定义或复述规则本身；成员如何被筛选、排序、拒绝（abstract / enum / primitive / 数组）见 `ByteBeanMemberResolver设计规范.md`。
> 成员访问范围说明未规定的机制（异常类型与消息、索引排序、拆装箱口径、参数数量校验形式）沿用测试用例文档第 0.4 节的 `【本文档约定】`，本文档说明其实现落点，两者不得相互改写。

---

## 1. 定位与职责

| 层级 | 类 | 职责 | 构造器范围 |
| :--- | :--- | :--- | :--- |
| 基础 | `ConstructorByteCodeInvoker` / `ConstructorHandleInvoker` | 按索引实例化目标类的构造器 | 仅目标类**自身声明**的构造器 |
| 聚合 | `ConstructorAccessors` | 参数类型 → 索引查询、策略选择与回退、按目标类缓存 | 同上（无跨类扩展） |

**与字段 / 方法体系的关键差异：构造器不参与继承，因此没有「统一索引 → 声明类局部索引」的转换，也没有按声明类路由。**

| 维度 | `ConstructorAccessors`（本规范） | `FieldAccessors` / `MethodAccessors` |
| :--- | :--- | :--- |
| 索引空间 | 一层：目标类声明构造器的 0..N-1 | 两层：继承链统一索引 + 声明类局部索引 |
| 底层 invoker | **单个**实例，整个目标类共用 | 按 `declaringClass` 持有多个基础 invoker |
| 路由 | 无 | 按声明类路由 + 索引转换 |
| 父类成员 | 一律不参与（见 [`../../../README.md`](../../../README.md#构造器访问范围)） | 参与索引与路由 |

`ConstructorAccessors` 因此只持两份状态：`constructorInvoker`（选定的基础实现）与 `constructorParameterTypes[]`（与索引空间平行的参数类型表，供查询用）。

---

## 2. 索引层

### 2.1 索引分配

索引即 `ByteBeanMemberResolver.resolveConstructors(targetClass)` 返回列表的下标，排序为**参数数量升序 → 构造器描述符升序**，故**存在无参构造器时它必定是索引 0**（测试用例文档公共约定 1）。两条基础实现路径都直接消费该列表，索引空间同源，不允许各自重排。

> 排序只保证「无参构造器排最前」，不保证「每个类都有无参构造器」：非静态内部类的声明 `()` 会被编译器改写成首参为外部实例的 `(Outer)`，此时索引 0 是参数最少者而非 0 参构造器，`newInstance()` 走 §4.1 的 P0 参数数量异常分支。
>
> 该约定被 `newInstance()`（无参入口）直接依赖：聚合层与基础层的「索引 0 语义」必须一致，任何排序调整都要同步修改 §4.1 的 P0 生成逻辑与 §4.2 的 Handle 默认句柄。

### 2.2 索引查询

`ConstructorAccessors.getConstructorIndex(Class...)` / `getConstructorIndex(Constructor)` 以 `Arrays.equals` **精确匹配**参数类型列表（含顺序），不做类型拓宽、不做装箱兼容（`int` 与 `Integer` 是两个独立索引）；查不到返回 `ExceptionCode.INVALID_INDEX`（`-1`），不提供抛异常的严格查询入口（公共约定 3、4）。

匹配口径基于**声明类型**而非实参类型：varargs 构造器 `String...` 的声明类型是 `String[]`，查询也按 `String[]` 命中（口径见 [`../../../README.md`](../../../README.md#构造器访问范围)）。

### 2.3 权限与可调用性

resolver 对当前类按规则准入的构造器（`public` / `protected` / 包私有 / `private`，`synthetic` 构造器已按规则排除）统一标记 `invokable = true`，不按权限筛选。基础层因此**不再做权限判断**：

- 字节码路径靠 nestmate 隐藏类天然获得 private 访问权；
- MethodHandle 路径靠 `privateLookupIn(targetClass, ...)` 获得同等访问权；
- 调用期因模块未开放或无反射授权失败时，JVM 抛 `InaccessibleObjectException`，本层不提前拦截、不包装（备注见 [`../../../README.md`](../../../README.md#构造器访问范围)）；构建期 `privateLookupIn` 失败的场景见 §4.2，两者阶段不同。

匿名类的隐式构造器能否进入索引，以 resolver 对「同形态类」的统一策略为准（测试用例文档 EB-012），本层不单独判断匿名 / 局部类的字节码形态。

---

## 3. 聚合层契约

| 入口 | 行为 |
| :--- | :--- |
| `of(Class)` | 解析 → 构造参数类型表 → 优先 `ConstructorByteCodeInvoker.of(targetClass)`，返回 `null` 时回退 `ConstructorHandleInvoker.of(targetClass)`；结果按目标类进 Caffeine 弱引用缓存（键、值均 weak；值无外部强引用时可被回收，目标 Class 不再被强引用后键条目亦可回收，不承诺同一 Class 重复 `of` 返回同一实例；Caffeine 由 `bytebean-shaded` 私有命名空间提供） |
| `of(Class)` 空列表 | `resolveConstructors` 返回空列表时返回 `null`（防御分支：受支持的目标类至少含 1 个构造器） |
| `newInstance(int, Object...)` | 先校验索引边界，越界抛 `IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index)`；再取 `constructorParameterTypes[index]`，**参数列表为空时短路调用 `newInstance()`**，不向基础层透传 `args`（公共约定与 EB-014：无参构造器不读取 args，`args` 为 `null` 亦须成功） |
| `newInstance()` | 直接转发基础层的无参入口（调索引 0 构造器） |

> 索引校验必须发生在路由之前，否则基础层数组越界会以 `ArrayIndexOutOfBoundsException` 形态泄漏（公共约定 5）。

---

## 4. 基础实现契约

### 4.1 字节码路径

`ConstructorByteCodeInvoker.of(declaringClass)` → `ConstructorByteCodeInvokerGenerator.generateClass(...)`，生成两个方法：

**类骨架与 ASM 隔离**（与 field 路径同源，见 `FieldInvoker设计规范.md` §2.2）

- 类骨架由 `ByteCodeSkeleton` 展开：`V17` + `public final` + 父类 `Object` + 实现 `ConstructorInvoker`，并显式发出 public 无参构造器（`ConstructorByteCodeInvoker` 以 `getDeclaredConstructor().newInstance()` 实例化访问器）
- 方法体指令由各 `MethodBodyWriter` 实现通过 `ByteCodeEmitter` 发出；ASM 类型只存在于 `core.bytecode` 包内的 `ByteCodeSkeleton` / `AsmEmitter` / `ByteCodeLabel`，`bytecode.constructor` 子包源码零 ASM
- ASM 经 maven-shade relocation 内嵌在 `io.github.archtiger.bytebean.shaded.asm`；栈映射帧与 maxStack/maxLocals 由 `COMPUTE_FRAMES | COMPUTE_MAXS` 计算
- 生成类经 `MethodHandles.privateLookupIn(targetClass, ...).defineHiddenClass(bytes, true, NESTMATE)` 定义为目标类的 **nestmate 隐藏类**，因此可 `INVOKESPECIAL` 调用 private 构造器
- 生成期任何 `RuntimeException`（ASM 指令 / 栈校验失败）与 nestmate 定义失败均返回 `ByteCodeGenerateResult.FAIL` → `of` 返回 `null` → 聚合层回退

**`Object newInstance(int index, Object... args)`**（`ConstructorByteCode`）

1. `iload_1` + `tableswitch 0..N-1`，`default` 分支抛 `IllegalArgumentException(Invalid constructor index: <index>)`
2. 每个 case：`new targetClass` + `dup`（一份交给 `<init>` 消费，一份留作 `areturn`）
3. **参数数量校验**（`paramTypes.length > 0` 时）：`aload_2 + arraylength` 与期望个数 `if_icmpeq` 跳过；不符则重新压入实际个数并发出与 JDK 原生反射同格式的 `IllegalArgumentException("wrong number of arguments: <实际> expected: <期望>")`（消息字面量集中在 `MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX` / `ARG_COUNT_EXPECTED_INFIX`）
4. 逐个加载 `args[j]`（`aload_2` + 常量索引 + `aaload`）后按形参类型 `unboxOrCast`：基本类型走 `CHECKCAST 包装类 + xxxValue()`，引用类型（含 varargs 的数组类型）走 `CHECKCAST`，`null` 由后续拆箱暴露为 `NullPointerException`
5. `invokespecial <init>` 描述符由形参类型拼出（`String...` 即 `([Ljava/lang/String;)V`，天然按数组整体匹配），`areturn` 返回实例

**`Object newInstance()`**（`ConstructorP0ByteCode`）

生成期检查索引 0 构造器的参数个数：为 0 时发出 `new + dup + invokespecial <init>()V + areturn`；非 0 时不硬编码 `()V`（会抛 `NoSuchMethodError`），改为压入实际个数 0 并发出 `IllegalArgumentException("wrong number of arguments: 0 expected: N")`，与 JDK 反射行为对齐。

### 4.2 MethodHandle 路径

`ConstructorHandleInvoker.of(targetClass)` 与字节码路径共用同一份 `resolveConstructors` 列表，按下标建立 `constructorHandles[]` 与平行的 `constructorParameterTypes[]`：

- 通过 `MethodHandles.privateLookupIn(targetClass, LOOKUP)` 取得私有访问权限，再 `unreflectConstructor`
- 无参构造器：`asType(MethodType.methodType(Object.class))`，供 `newInstance()` 以 `invokeExact()` 零反射调用
- 有参构造器：varargs 先 `asFixedArity()` 消除 collector 语义（否则数组实例会被平铺展开成 `ClassCastException`），再 `asSpreader(Object[].class, paramCount)` 固化为 `(Object[])Object` 签名，调用端统一 `invoke(args)`
- `constructorHandles[0]` 作为无参入口句柄，同样依赖 §2.1 的排序约定
- `newInstance(int, Object...)` 入口先做索引边界校验（与字节码路径同前缀、同异常类型），参数列表为空时短路到 `newInstance()`；调用期任何 `Throwable` 包装为 `RuntimeException`（接口 Javadoc 契约）
- `privateLookupIn` 失败（模块未开放）在构建阶段抛 `RuntimeException`；该异常与 §2.3 的调用期 `InaccessibleObjectException` 分属不同阶段，聚合层已选定该路径，不做二次回退

### 4.3 两条路径的一致项与已知差异

**必须一致**：索引空间、非法索引的异常类型与消息、无参入口语义（调索引 0）、varargs 按数组类型整体匹配、权限不参与可访问性筛选（测试用例文档 FT-026 镜像断言）。机制差异只允许藏在实现内部：字节码路径靠生成期 `arraylength + if_icmpeq` 校验参数个数，Handle 路径靠 `asSpreader` 的签名约束。

**已知差异（不作违规处理，但必须知道）**：

| 场景 | 字节码路径 | MethodHandle 路径 |
| :--- | :--- | :--- |
| 参数数量不符 | `IllegalArgumentException("wrong number of arguments: <实际> expected: <期望>")` | `asSpreader` 抛 `WrongMethodTypeException`，按 §4.2 被包装为 `RuntimeException` |
| `args` 为 `null` 且索引非 0 | `arraylength` 抛 `NullPointerException` | spreader 参数强转抛 `ClassCastException` |
| 构建期访问权限不足 | 生成 / 定义失败 → FAIL → 回退 | `privateLookupIn` 失败直接上抛，**不再二次回退** |

测试用例文档 `EB-007` ~ `EB-014` 只约束「参数数量不符必须拦截、不得静默忽略多余参数」，未规定统一消息形态；公共约定 5 只固定非法索引的异常类型与消息。全局 `docs/设计规范.md` §1.3「两条实现路径的异常消息必须完全一致」目前只在**字段域**确立（其决策上下文点名的是 `FieldByteCodeInvoker` / `FieldVarHandleInvoker`），构造器域尚未纳入该约束，因此上表差异不构成违规。

**本版处理**：上述差异在 `../测试用例/ConstructorInvoker测试用例.md` 登记为已知差异，并按各自形态断言；本版不对参数数量不符、`args` 为 `null`、构建期权限不足三类场景做跨路径统一承诺，调用方不得假设两种实现抛相同异常类型或消息，如需归一须在外层处理。若后续要推广字段域的「同类型、同格式」原则，须先修改用例文档并同步实现，不允许反向以代码现状改写用例。

---

## 5. 不变量

| 编号 | 约束 | 违反后果 |
| :--- | :--- | :--- |
| INV-01 | 两条基础实现与聚合层共用 `resolveConstructors` 的同一索引空间，任何一方不得重排 | 同一索引在不同路径实例化出不同构造器 |
| INV-02 | 存在无参构造器时它必定是索引 0，`newInstance()` 一律调用索引 0 构造器；无 0 参构造器时（如非静态内部类）索引 0 是参数最少者，P0 入口按 JDK 语义抛参数数量异常 | 无参入口与聚合层短路行为不一致；或 P0 生成期写死 `()V` 导致 `NoSuchMethodError` |
| INV-03 | 父类构造器不进入索引（构造器不继承，见 [`../../../README.md`](../../../README.md#构造器访问范围)） | 出现跨类路由需求，破坏单层索引模型 |
| INV-04 | 非法索引统一抛 `IllegalArgumentException`，消息取 `MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX`，且在路由 / 数组访问前校验 | 相同错误在两路径形态不同，上层难以统一处理 |
| INV-05 | 参数数量不符必须拦截，不得静默忽略多余参数；字节码路径的消息与 JDK 原生反射同格式，字面量集中在 `MessagePrefixes`（Handle 路径的消息形态见 §4.3 已知差异） | 多传参数被静默忽略；或消息字面量散落各处 |
| INV-06 | 索引对应的构造器参数为空时，任何入口都不得读取 `args` | `newInstance(0, null)` 抛 `NullPointerException` / `WrongMethodTypeException` |
| INV-07 | 生成类必须以 NESTMATE 隐藏类定义，owner 取目标类自身 | private 构造器调用失败 |
| INV-08 | 构造器体积预算评分 `> 0.12`（`ByteBeanConstant.CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD`）或生成 / 定义失败时返回失败结果，由聚合层回退 MethodHandle；变更须先同步实现与用例 | 超阈值生成超大 switch；或可用性下降 |
| INV-09 | ASM 类型只出现在 `core.bytecode` 包内；`bytecode.constructor` 子包不得 import ASM，也不得因封装而与其它组件子包合并 | shaded 类型进入对外 API，或组件分层被破坏 |

---

## 6. 对应用例文档

- 基础层镜像用例（FT / EB）：`../测试用例/ConstructorInvoker测试用例.md`
- 聚合层查询、策略选择与回退用例：`../测试用例/ConstructorAccessors测试用例.md`
- 性能基准：`../性能基准/ConstructorInvokerJMH性能基准用例.md`、`../性能基准/ConstructorInvokerJMH性能报告.md`

---

## 7. 变更说明

| 日期 | 变更 | 来源 |
| :--- | :--- | :--- |
| 2026-12-07 | 修正 §4.3 对用例公共约定编号的过期引用，将“待决项”改为本版兼容边界 | 生产级文档审查；不变更成员访问范围说明 |
| 2026-12-05 | 初版：补齐构造器领域的设计规范，覆盖成员访问范围说明的构造器条款 6 行与测试用例文档 11 条公共约定的实现落点 | 缺失文档补齐（文档摆放规则见 `docs/文档索引.md`） |
| 2026-12-05 | 规则来源迁移：成员访问范围说明正文只保留在 `../../../README.md`，本文件改为链接引用 | 用户要求消除重复规则描述，确立唯一真实来源 |
| 2026-12-05 | 字节码路径脱离 ByteBuddy DSL：类骨架改由 `ByteCodeSkeleton` 展开，方法体经 `ByteCodeEmitter` 发出，`ConstructorByteCode` / `ConstructorP0ByteCode` 降为包私有；行为与指令序列不变（javap 逐条比对 + 构造器领域用例全绿，全量 reactor 构建通过） | 实现层重构，见 §4.1 ASM 隔离段 |
| 2026-12-05 | `MessagePrefixes` 新增 `WRONG_ARGUMENT_COUNT_PREFIX` / `ARG_COUNT_EXPECTED_INFIX` 常量，`throwIAEForArgumentCount` 与本路径的 `AsmEmitter` 共用 | 沿用全局 `docs/设计规范.md` §1.3 确立的「异常消息字面量集中在 MessagePrefixes、禁止手写字符串」原则（该条原文面向字段域，构造器域按同一原则落地，见 §4.3 本版处理） |
