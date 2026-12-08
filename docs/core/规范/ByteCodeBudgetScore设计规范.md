# ByteCodeBudgetScore 设计规范

本文档定义 `ByteCodeBudgetScore` 的职责边界、常量剖面与估算公式。
本类为纯工具类，无领域规则依赖（不属于 [`../../../README.md`](../../../README.md) 字段 / 方法 / 构造器访问范围的约束范畴），设计决策均在本文件登记。

---

## 1. 定位与职责

`ByteCodeBudgetScore` 是 ByteBean 生成字节码前的**主动体积判定器**：
在 core 层决定是否为目标类走 ByteCode 路径之前，以「成员数量 × 参数数量」两个维度估算最宽分派方法体的字节码体积，输出一个无量纲评分 `score` 供降级逻辑消费。

算法存在的原因：方法 / 构造器域原先采用「只看数量」的阈值（方法 400、构造器 20）无法覆盖「少量多参」场景（如 100 方法 × 90 参数必然超限但数量检查通过）；而被动降级是在 ASM 收尾阶段 `Method code too large!` 异常逃逸后才触发，已浪费完整的生成成本。本类把方法 / 构造器域的降级判定前移到生成前，改为「成员数量 × 参数数量」两个维度上的体积评分，阈值分别取 `METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD`（0.13）与 `CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD`（0.12）；字段域仍按数量阈值 `FIELD_SHARDING_THRESHOLD_VALUE`（450）判定。

### 公开入口（仅 2 个）

| 入口 | 输入 | 输出 | 职责 |
| :--- | :--- | :--- | :--- |
| `methodByteCodeBudgetScore(int methodCount, int totalParamCount)` | 方法数、参数总数 | `double` score | 计算方法域的体积预算评分 |
| `constructorByteCodeBudgetScore(int constructorCount, int totalParamCount)` | 构造器数、参数总数 | `double` score | 计算构造器域的体积预算评分 |

两个入口行为对称，内部各自调用对应的私有估算方法。**类上无状态**——不持有任何可变字段、所有常量 private、所有方法 static。

### 判定契约

- `score ≤ 1.0`：估算体积 ≤ 预算（预算 = JVM 上限 × 安全系数），生成可行性安全区
- `score > 1.0`：估算体积 > 预算，生成存在超限风险

> 注意：`score` 是**估算值**，不是体积百分比。它是相对「58981 字节预算」的倍数，而非相对 65535 硬上限的倍数。`score` 略超 1.0 时真实体积可能仍在 65535 之下（估算取上界，且安全系数吸收了已知低估）；`score` 远超 1.1 时生成失败风险极高，但不以 score 单独断言必然失败。
>
> 实际降级阈值不取 1.0，而由 `ByteBeanConstant` 的两个域阈值常量唯一设定——方法域 `METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD`（当前 0.13）、构造器域 `CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD`（当前 0.12）：JMH 实测表明 score 超过各自阈值后巨型分派方法体无法被 JIT 编译，回退到 Handle 反而快一个数量级。1.0 只保留为生成可行性兜底，见第 7 节实测报告。

---

## 2. 物理模型

方法 / 构造器访问器的分派方法体（`invoke(int, Object, Object...)` / `newInstance(int, Object...)` 全量 tableswitch 分派）由三部分构成：

| 部分 | 构成 | 与 N（成员数）/ K（参数数）的关系 |
| :--- | :--- | :--- |
| 尾部开销 | 前置校验 + tableswitch 指令头 + default 分支异常兜底 | 与 N / K 无关，固定常数 |
| 开关表项 | tableswitch 每个分支的 4 字节 offset | 4 字节 × N |
| 分支基础指令 | 装载实例 + 发起调用 + 处理返回值（构造器另含 new/dup + 参数数量校验块） | 成员类型特有常数 × N |
| 参数取参序列 | aload 数组 + pushInt 下标 + aaload + checkcast + 拆箱调用 | 10 字节 × 总参数数 ΣK |

因此：

```
估算体积 = 尾部开销 + (开关表项 + 分支基础) × N + 每参数成本 × ΣK
```

「数量 × 参数」通过「分支 × 宽度」的乘积结构自然耦合——少量多参与多量少参都会推高评分。

---

## 3. 常量剖面

所有常量按指令序列**保守上界**取值，保证算法永远不会低估真实体积：

### 3.1 通用常量

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `JVM_METHOD_CODE_LIMIT` | 65535 | ClassFile 规范 `code_length` 为 u2，单方法体硬上限 |
| `SAFETY_FACTOR` | 0.9 | 安全系数，吸收装箱、invokeinterface、尾部对齐等有界偏差 |
| `CODE_SIZE_BUDGET_BYTES` | 58981 | 预算 = 65535 × 0.9，score 的分母 |
| `SWITCH_PER_MEMBER_BYTES` | 4 | tableswitch 每个分支的 offset 表项宽度 |
| `PARAM_COST_BYTES` | 10 | 每参数取参指令成本（primitive 上界：aload + pushInt + aaload + checkcast + 拆箱调用） |

### 3.2 方法域常量

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `METHOD_TAIL_BYTES` | 53 | 方法侧尾部开销（前置强转 7 + tableswitch 指令头 16 + default 异常兜底 ≈30） |
| `METHOD_MEMBER_BASE_BYTES` | 7 | 方法侧每分支基础指令（aload 实例 2 + invokevirtual 3 + void 返回压 null 1 + areturn 1） |

### 3.3 构造器域常量

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `CONSTRUCTOR_TAIL_BYTES` | 47 | 构造器侧尾部开销（iload 索引 1 + tableswitch 指令头 16 + default 异常兜底 ≈30） |
| `CONSTRUCTOR_MEMBER_BASE_BYTES` | 22 | 构造器侧每分支基础指令（new 3 + dup 1 + 参数数量校验块 14 + invokespecial 3 + areturn 1） |

### 3.4 建模策略与保守方向

| 常量 | 真实情况 | 保守方向 | 余量 |
| :--- | :--- | :--- | :--- |
| `PARAM_COST_BYTES` = 10 | 引用参数仅 7 字节（无拆箱） | 上界建模 primitive 拆箱 | 每引用参数多估 3 字节 |
| `METHOD_MEMBER_BASE_BYTES` = 7 | primitive 返回值需装箱 +3 字节 | 上界建模 void 返回（装箱由安全系数吸收） | 约 3N 字节 |
| `CONSTRUCTOR_MEMBER_BASE_BYTES` = 22 | 无参构造器真实仅 8 字节（无校验块） | 上界建模有参 + 校验块 | 每无参构造器多估 14 字节 |

### 3.5 唯一低估来源与边界

参数下标 > 127 时，`pushInt` 从 BIPUSH（2 字节）切换为 SIPUSH（3 字节），每参数低估 1 字节。受 JVM 单方法 254 参数上限约束，低估总量 ≤ 约 2850 字节。安全系数余量 = 65535 − 58981 = 6554 字节，**完全覆盖**该低估，因此 score ≤ 1.0 的安全区判定仍然健全。

---

## 4. 估算公式

方法域：

```
estimateMethod = METHOD_TAIL + (SWITCH_PER_MEMBER + METHOD_MEMBER_BASE) × N + PARAM_COST × ΣK
```

构造器域：

```
estimateConstructor = CONSTRUCTOR_TAIL + (SWITCH_PER_MEMBER + CONSTRUCTOR_MEMBER_BASE) × N + PARAM_COST × ΣK
```

乘法统一用 `(long)` 强转避免 `int × int` 溢出。

---

## 5. 评分公式

```
score = estimate / CODE_SIZE_BUDGET_BYTES
```

- `score ≤ 1.0` → 生成可行性安全区（估算体积未超预算）
- `score > 1.0` → 估算体积超预算，脱离生成可行性安全区；真实体积是否超过 65535 仍按注意段的保守估算边界判断，不承诺必然失败
- 实际降级线由 `ByteBeanConstant` 的两个域阈值常量给出（性能交叉点，方法域 0.13 / 构造器域 0.12），与本公式的预算边界是两个独立口径

### 5.1 反推参考表：score 阈值对应多大规模？

方法域降级线为 score = 0.13，构造器域为 score = 0.12，均是性能交叉点下沿。
方法域：score = 0.13 对应估算体积 ≈ 7667 字节（预算 58981 × 0.13）；
构造器域：score = 0.12 对应估算体积 ≈ 7077 字节（预算 58981 × 0.12）。
反推公式：**11N + 10ΣK = 7614（方法域）/ 26N + 10ΣK = 7030（构造器域）**，
不定方程有无数解。下表取典型场景：

#### 方法域（11N + 10ΣK = 7614，阈值 0.13）

| 场景 | 方法数 N | 总参数 ΣK | 平均参数 | 估算体积 | score |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **全无参方法** | **692** | 0 | 0 | 7665 | 0.1300 |
| **全单参方法** | **362** | 362 | 1.0 | 7655 | 0.1298 |
| 固定 N=400 | 400 | 321 | 0.8 | 7663 | 0.1299 |
| 固定 N=200 | 200 | 541 | 2.7 | 7663 | 0.1299 |
| 固定 N=100 | 100 | 651 | 6.5 | 7663 | 0.1299 |

**对照历史数量阈值 400**：该数值在新算法下 score ≈ 0.076（400 无参），
远低于 0.13 性能交叉点，说明单纯按数量的旧阈值过于保守；真正需要降级的是
「~692 个无参」或「~362 个单参」这种规模。

#### 构造器域（26N + 10ΣK = 7030，阈值 0.12）

| 场景 | 构造器数 N | 总参数 ΣK | 平均参数 | 估算体积 | score |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **全无参构造器** | **270** | 0 | 0 | 7067 | 0.1198 |
| **全单参构造器** | **195** | 195 | 1.0 | 7067 | 0.1198 |
| 固定 N=20 | 20 | 651 | **32.6** | 7077 | 0.1200 |

构造器域分支基础（22）比方法域（7）大 15 字节，且阈值更低（0.12），因此**无参场景下构造器的数量上限（270）远低于方法的（692）**。
固定 N=20 时，需要平均 32.6 参数才能把 score 推高到 0.12；
这也解释了为什么 bench 实测构造器矩阵（N ≤ 19, K ≤ 240）score 仅约 0.05，
体积上限在构造器域接近不可达。

---

## 6. 不变量声明

| # | 不变量 | 含义 | 验证方式 |
| :--- | :--- | :--- | :--- |
| INV-1 | 两个 score 方法在相同 (N, ΣK) 输入下，构造器 score 始终略高于方法 score | CONSTRUCTOR_MEMBER_BASE (22) > METHOD_MEMBER_BASE (7) | 同输入对比较 |
| INV-2 | score 对 N 和 ΣK 均单调递增 | 估算公式中 N 和 ΣK 的系数均为正 | 极值点比较 |
| INV-3 | 方法域与构造器域共享同一 `CODE_SIZE_BUDGET_BYTES` 分母和 `PARAM_COST_BYTES`，仅尾部开销与每成员基础不同 | 常量剖面与评分公式定义 | 常量剖面核对 |
| INV-4 | score = 1.0 对应的估算体积恰好为 CODE_SIZE_BUDGET_BYTES | 评分公式定义 | 直接代入验证 |
| INV-5 | 安全区判定（score ≤ 1.0）下，真实体积一定 ≤ 65535 | 估算取上界 + 安全系数覆盖唯一低估源 | benchmarks 实测矩阵验证 |

---

## 7. 实测验证（benchmarks 模块）

原先的单次快速验证脚本 `DegradeThresholdReport` 已替换为 `bytebean-benchmarks` 模块下的三个 JMH 基准：
`MethodInvokerDegradeScoreBenchmark`（PF-004）、`ConstructorInvokerDegradeScoreBenchmark`（PF-005）
与 `FieldInvokerDegradeScoreBenchmark`（PF-006，字段数量拐点），由 `DegradeScoreBenchmarkRunner` 统一启动。
本类只提供 score 计算，实测数据与阈值校准结论分别记录在
`../性能基准/MethodInvokerDegradeScoreJMH性能报告.md`、
`../性能基准/ConstructorInvokerDegradeScoreJMH性能报告.md` 与
`../性能基准/FieldInvokerDegradeScoreJMH性能报告.md`，本文件不复述实测数值或新增判定规则。

三个报告的共同结论：score 超过各自域阈值（方法 0.13 / 构造器 0.12）后字节码分派方法体过大而无法被 JIT 编译，
调用退化到解释执行，耗时比回退路径高一个数量级以上；`1.0` 仍是 JVM 65535 字节硬上限的可行性兜底。
字段域写路径实测拐点约 470 字段，对应 score ≈ 0.136，与另两个域的降级线（方法 0.13 / 构造器 0.12）一致；
按木桶理论取写路径，`FIELD_SHARDING_THRESHOLD_VALUE` 已下调到 450；字段读路径在 N ≤ 500 内无拐点。
`1.0` 兜底与性能阈值是两个独立口径。
该结论来自性能基准，属于阈值校准结论，不改动本文件第 5 节定义的 score 判定契约。
