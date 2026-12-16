# Constructor 字节码算法

本文档记录构造器访问器（`ConstructorInvoker`）生成类的分派与校验算法。索引布局与调用契约见 [`ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md)，本文只消费其结果，不新增对外行为。

本文档记录校验从生成方法上移到 `ConstructorByteCodeInvoker` 的增量算法，**已落地**。它取代此前「异常构造下沉为生成类私有工厂」的版本（该版本已被实测证明对小类净增大，见 §5）。

设计中曾计划把取参的 `ALOAD 2` 改为单字节 `ALOAD_2`；实测确认 ASM 的 `visitVarInsn(ALOAD, 2)` 已自动编码为单字节，两种写法 `code_length` 相同，该优化无收益，不纳入实现。

## 一、要解决的问题

生成类只有 2 个方法：带索引的 `newInstance(int, Object...)` 与独立的 `newInstance()`。前者对全部构造器发一张 `tableswitch 0..C-1`，不存在方法域那种「特化入口只命中索引子集、却覆盖全量表」的结构，因此方法域的表体收窄优化不适用。

上一版把每个带参构造器内联的异常构造下沉为私有静态工厂，调用点降到 8 字节，但全类要多付 37 字节工厂体和约 42~114 字节常量池 / 方法元数据开销。实测结论（§5）：方法体每带参构造器省 28 字节，class 总字节在带参构造器少于约 6 个时反而增大 39~123 字节。

本增量彻底移走这段校验：生成类只保留分派与构造调用，校验在唯一的调用方 `ConstructorByteCodeInvoker` 完成。这样既消去每个带参分支的 15 字节（比较块 7 + 失败调用点 8），也消去工厂体与其常量池开销，小类不再变大。

## 二、生成方法结构

索引来自 `ByteBeanMemberResolver.resolveConstructors(targetClass)`，仅目标类自身声明的构造器；局部索引即生成方法的 `tableswitch` 下标，无跨类扩展、无分组、无入口序号换算。

- `newInstance(int, Object...)`：一张 `0..C-1` 全量表，覆盖全部索引。C 恒 ≥ 1——无构造器时生成器直接返回空结果（`Holder.empty()`），不走生成流程。
- `newInstance()`：独立的零参入口，不走索引分派。无参构造器由生成期按参数个数 0 定位，与索引和声明顺序无关（C-INV-02、C-INV-08）。
- `ConstructorAccessors` 不再记录无参索引，`newInstance(int, Object...)` 直接透传给基础 invoker；无参忽略参数由 Java 层 `expected == 0` 跳过校验且不读 `args`、生成分支不取参保证。
- 索引边界校验在 `ConstructorAccessors` 与两个基础 invoker 中都存在；基础 invoker 的校验保留，因为镜像测试直接调用基础 invoker，不经过聚合层。

构造器域**不需要**特化入口序号换算：只有一个带索引入口认领全部索引，没有「索引子集归属」判断可搬。

## 三、各方法的分派算法

### Java 层 newInstance(int, Object...)

`ConstructorByteCodeInvoker` 构造时按与生成器同源的 `resolveConstructors(targetClass)` 结果建立 `int[] parameterCounts`：下标为局部索引，值为该构造器的参数个数。

1. 索引越界（`index < 0 || index >= parameterCounts.length`）抛 `IllegalArgumentException`，消息 `Invalid constructor index: <index>`，与生成类 default 分支逐字一致。
2. 取 `expected = parameterCounts[index]`；`expected == 0`（无参构造器）直接委托，不读取 `args`，多传参数与 `args == null` 均被忽略（C-INV-05、EB-014）。
3. `expected > 0` 时读 `args.length`：`args == null` 自然抛 `NullPointerException`，与句柄路径同序、同型；长度不等抛 `IllegalArgumentException`，消息按 `WRONG_ARGUMENT_COUNT_PREFIX + actual + ARG_COUNT_EXPECTED_INFIX + expected` 拼接，与 `ConstructorHandleInvoker.wrongArgumentCount` 同源、逐字一致。
4. 校验通过后委托生成类的 `newInstance(int, Object...)`，不做索引换算。

### 生成类 newInstance(int, Object...)

1. `iload 1` → `tableswitch 0..C-1` → default 经私有静态异常工厂抛出（`Invalid constructor index: <index>`）。生成器在 N>1 时定义该工厂；N=1 走 §6 DirectBody，无该兜底分支。
2. 每个分支：`new` + `dup` → 逐项取参 → `invokespecial <init>` → `areturn`。**不含任何参数数量校验**。
3. 取参序列由 `ALOAD 2` + `pushInt(j)` + `arrayLoad` + `unboxOrCast` 构成；ASM 已把 slot 2 的 `ALOAD` 编码为单字节。目标参数类型恰为 `Object` 时 `unboxOrCast` 跳过 `checkcast`（`Object[]` 元素静态类型已是 `Object`）；基本类型仍拆箱、其余引用类型仍 `checkcast`。
4. 目标构造器自身的异常原样透出，不在本层捕获。

### 零参入口 newInstance()

生成期判定无参构造器是否存在：存在则发出 `new` + `dup` + `invokespecial <init>` + `areturn`（已最简）；不存在则发出固定消息的 `IllegalArgumentException`。保持独立实现，不转发到带索引入口（C-INV-08）。本文不改动该方法。

## 四、行为等价性

| 输入 | 落点 | 结果 |
| :--- | :--- | :--- |
| 统一索引越界（负数、等于 C、极值） | Java 层边界校验 | `IllegalArgumentException`，`Invalid constructor index: <index>` |
| 无参索引 + 任意参数（含多余参数、`null`） | Java 层跳过校验 + 生成分支跳过取参 | 正常实例化，参数被忽略（C-INV-05） |
| 带参索引 + 参数数量不符 | Java 层校验 | `IllegalArgumentException`，消息与改造前逐字一致 |
| 带参索引 + `args == null` | Java 层读 `args.length` | `NullPointerException`，两路径一致 |
| 实参类型不符 / 目标构造器自身抛异常 | `unboxOrCast` / 目标构造器 | 保持现状，本文不触及 |

校验顺序仍为「索引边界 → 实例创建前的数量校验 → 类型适配 → 调用」，抛异常时机略早于改造前（在 `new` 之前），但 `new` 与数量校验均无可见副作用，对外可观察行为不变。MethodHandle 路径的数量校验与本文同序，`args == null` 两路径均抛 `NullPointerException`。

常量池变化：改造前每个不同期望个数对应一个字符串常量，改造后两个消息前缀与句柄路径共用，不再为每个期望个数生成字符串。

## 五、体积成本

记比较块 7 字节、失败调用点 8 字节、工厂体 37 字节，C 为带参构造器数：

| 项 | 改造前（下沉工厂版） | 改造后（校验上移） |
| :--- | :--- | :--- |
| 每个带参构造器的数量校验 | 比较块 7 + 调用点 8 | 无（移出生成类） |
| 参数数量异常工厂 | 37 + 常量池开销 42~114 | 无 |
| 索引越界兜底 | 内联约 30 | 内联约 30（不变） |
| `tableswitch 0..C-1` | 4C+13 | 4C+13（不变） |

带索引方法体净省 `15×C` 字节，class 总字节再省去 37 字节工厂体与其常量池开销。收益对所有 C 为正，包括 C=1 的小类——消除了上一版「小类变大」的缺陷。降级评分只估算单个最宽方法体，`CONSTRUCTOR_MEMBER_BASE_BYTES` 已按校验块保守计入，下沉后实际更短，评分高估方向不变，公式与阈值均不改。

### 实测校准

用 git 工作树分别编译落地前（原始内联版 HEAD）与落地后两版，另取上一轮实测的下沉工厂版数据，以相同的现有夹具生成 invoker；导出 class 字节解析 `Code` 属性取真实 `code_length`，非 JMH、非公式推算。夹具评分均远低于 0.12 阈值，走字节码路径。

| 夹具（带参构造器数 C） | class 原始 → 工厂 → 上移 | 原始→上移 | 带索引方法体 原始 → 工厂 → 上移 |
| :--- | :--- | ---: | :--- |
| NoArgNotFirstEntity（1） | 1056 → 1179 → 919 | **省 137** | 118 → 90 → 77 |
| VarargsEntity（2） | 1325 → 1402 → 1109 | 省 216 | 171 → 115 → 89 |
| VisibilityEntity（4） | 1557 → 1596 → 1237 | 省 320 | 289 → 177 → 125 |
| AllTypesEntity（17） | 3315 → 2919 → 2129 | 省 1186（35.8%） | 1263 → 788 → 565 |
| OverThresholdEntity（21） | 3744 → 3307 → 2387 | 省 1357（36.2%） | 1307 → 719 → 446 |

三版对比揭示两点：下沉工厂版在小类上净增大（C=1 时 1056→1179），校验上移版则对所有规模都净省，C=1 相对原始版省 137 字节、相对工厂版省 260 字节，彻底消除了小类缺陷；规模越大收益越显著，C=21 相对原始版省 1357 字节。带索引方法体的下降与 `15×C` 估算同向（C=17 实测省 698，估算 255——差值来自消除的字符串常量与栈帧元数据，估算只计指令字节）。数字只对这五个夹具成立；本轮未跑 JMH。

## 六、N=1 直接路径与动态分片（2026-12-14 落地）

### 6.1 N=1 DirectBody

构造器数 = 1 时，`newInstance(int, Object...)` 走 `ConstructorSharding.DirectBody`，**不读 index、不走 tableswitch**，直接发出 `new` + `dup` + 参数加载 + `invokespecial <init>` + `areturn`。

单片体天然远小于 325（record canonical 30 个 int 参数约 302 字节）；参数更多时可能超过 325，但 N=1 分片只有 K=1 的 router 白加一层，故仍保持 DirectBody，由 JIT 内联策略决定。这是 record canonical constructor / 单构造器 Bean 场景，最常见。

### 6.2 动态分片决策

N > 1 且单片体估算 > `FreqInlineSize`(325) 时，`ConstructorSharding.decide(constructors)` 动态枚举最优 shift。

```
1. SHARD_THRESHOLD_OVERRIDE / SHARD_SHIFT_OVERRIDE 系统属性传正值 → 直接使用
2. N ≤ 1 → 不分片
3. estimateSingleBody(constructors) ≤ 325 → 不分片
4. 单片体 > 325 → 枚举 shift = 2..7
   对每个 shift：
     K = ceil(N / 片宽)
     maxLeaf = estimateMaxLeaf(constructors, shift)  // 按真实参数类型/下标/对齐精确估算
     router  = routerBodyBytes(shift, K)              // 见 6.3
     maxLeaf > 325 跳过（构造器 case 大，严格卡）
   选 total = router + maxLeaf 最小的 shift
5. anyValid=false → 兜底不分片
```

### 6.3 单片体估算

构造器 case 字节数比方法/字段大得多。固定部分 `new(3)+dup(1)+invokespecial(3)+areturn(1) = 8`；每个参数依次发出 `aload_2(1) + pushInt(j) + aaload(1) + unboxOrCast`，其中 `pushInt(j)` 在 j≤5 时 1 字节、6..127 时 2 字节、更大时 3 字节，`unboxOrCast` 为基本类型 6 字节（checkcast 包装类 + 拆箱调用）、`Object` 0 字节、其他引用 3 字节（checkcast）。因此 int 参数从下标 0 起为 9 字节、6 起为 10 字节，Object 参数为 3 / 4 字节。

- 单片 / leaf：`iload_1(1)` + `tableswitch(opcode 1 + 对齐 2 + default/low/high 12 + 4×m)` + Σcase + default 8（异常工厂调用按 LDC_W 上限估 8）= `24 + 4m + Σcase`。
- N=1 DirectBody：无入口与 switch 头，方法体即 `caseBytesFor(sole)`（例如 30 个 int 参数 = 8 + 6×9 + 24×10 = 302 字节）。
- router：`iload_1 + pushInt(shift) + iushr` 为 3 字节（shift 2..5）或 4 字节（shift 6..7），tableswitch 对齐补 0 或 3 字节；每个叶子转发分支为 `aload_0+iload_1+aload_2+invokespecial+areturn = 7` 字节，default 8 字节；总长 `24 + 11×K`（shift 2..5）或 `28 + 11×K`（shift 6..7）。
- 例：2 个构造器各 100 个 int 参数，单 case = 8 + 6×9 + 94×10 = 1002，单片体 = 24 + 4×2 + 2×1002 = 2036 > 325 → 尝试分片；每个候选 shift 只有 K=1，leaf = 24 + 4 + 1002 = 1030 > 325 → anyValid=false → 兜底不分片。

### 6.4 与方法/字段域的差异

| | 方法域 | 字段域 | 构造器域 |
|---|---|---|---|
| N=1 处理 | ByteCode 类 writeSingle() | ByteCode 类 writeSingle() | DirectBody（独立内部类） |
| 单片体估算 | header + 20 + N×(4+9 保守) | getter=5 / setter=7 精确 | **真实参数类型 + 下标宽度 + 对齐/分支精确估算** |
| leaf 阈值 | 2×325 放宽 | 2×325 放宽 | **严格 325**（case 大） |
| 系统属性覆盖 | `bytebean.shard.threshold` / `bytebean.shard.shift` | 同 | 同 |

构造器域 case 字节数从 8（0 参数）到 1002（100 个 int 参数）跨度极大，必须按真实参数类型与下标估算才能正确决策。方法/字段 case 小且稳定，保守值不会漏分片。

### 6.5 兜底场景

N=1 但参数极多（如 record 100 个 int 参数）：DirectBody 1002 > 325；N≤1 直接不分片，且分片也只会得到 K=1（leaf 同样 1030 > 325）。JIT 可能拒绝内联，但保持 DirectBody 仍比分片好（router 只白加一层）。

## 七、落地要点

- 本文已落地；改动实现须用户在当前会话授权。
- `ConstructorByteCodeInvoker` 新增 `int[] parameterCounts` 与校验方法；`of()` 中在生成成功后按同源 resolver 结果建表。
- `ConstructorByteCode` 删除数量校验块，取参保持 `load(2, Object[].class)` 不变；索引越界兜底与零参入口不动。
- `ByteCodeEmitter` / `AsmEmitter` 删除 `throwArgumentCountMismatchViaFactory` 与工厂体写入；`ByteCodeSkeleton` 删除 `ARG_COUNT_MISMATCH_FACTORY_*` 与 `defineArgumentCountMismatchFactory()`；生成器删除参数数量异常工厂定义代码。
- 构造器域 N>1 的索引越界兜底改经 `ByteCodeSkeleton.defineInvalidIndexFactory()` / `throwInvalidIndexViaFactory` 抛出（生成器仅在 N>1 时定义工厂；N=1 DirectBody 无兜底分支）；删除不再使用的内联 `throwInvalidIndex`。
- `ConstructorSharding` 估算按真实参数类型、下标指令宽度、tableswitch 对齐、router 分支与 default 异常工厂调用上限计算；分片决策枚举与 `router+maxLeaf` 目标不变。
- `AsmEmitter.unboxOrCast` 目标类型为 `Object.class` 时跳过 `checkcast`；基本类型与其余引用类型不变。
- `ConstructorByteCodeInvoker.newInstance` 的索引越界 / 数量不符异常构造下沉为私有静态冷路径方法；校验顺序、异常类型与消息逐字不变。
- 不新增压参接口：ASM 已把 `visitVarInsn(ALOAD, 2)` 编码为单字节，实测两种写法 `code_length` 相同。
- 索引布局、`resolveConstructors`、`ConstructorAccessors` 的聚合透传（无参索引不单独路由）、README 契约、C-INV-01~08 与降级评分均不改；FT/EB/DF 现有用例已覆盖数量不符与非法索引，无需改测试。
- 不跑 JMH，不读性能报告。
