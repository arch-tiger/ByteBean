# ByteCodeBudgetScore 设计规范（ai 层）

派生自 [`human-ByteCodeBudgetScore设计规范.md`](./human-ByteCodeBudgetScore设计规范.md)，只展开其已声明规则，不新增对外行为、不复述 human 结论。

## 1. 公开入口与无状态要求 ← human H-1.1

| 入口 | 输入 | 输出 | 职责 |
| :--- | :--- | :--- | :--- |
| `methodByteCodeBudgetScore(int methodCount, int totalParamCount)` | 方法数、参数总数 | `double` score | 计算方法域的体积预算评分 |
| `constructorByteCodeBudgetScore(int constructorCount, int totalParamCount)` | 构造器数、参数总数 | `double` score | 计算构造器域的体积预算评分 |

- 两个入口行为对称，内部各自调用对应的私有估算方法。
- 类上无状态：不持有任何可变字段、所有常量 private、所有方法 static。

## 2. 常量剖面 ← human H-3.2

所有常量按指令序列保守上界取值，保证算法永远不会低估真实体积。

### 2.1 通用常量

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `JVM_METHOD_CODE_LIMIT` | 65535 | ClassFile 规范 `code_length` 为 u2，单方法体硬上限 |
| `SAFETY_FACTOR` | 0.9 | 安全系数，吸收装箱、invokeinterface、尾部对齐等有界偏差 |
| `CODE_SIZE_BUDGET_BYTES` | 58981 | 预算 = 65535 × 0.9，score 的分母 |
| `SWITCH_PER_MEMBER_BYTES` | 4 | tableswitch 每个分支的 offset 表项宽度 |
| `PARAM_COST_BYTES` | 10 | 每参数取参指令成本（primitive 上界：aload + pushInt + aaload + checkcast + 拆箱调用） |

### 2.2 方法域常量

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `METHOD_TAIL_BYTES` | 53 | 方法侧尾部开销（前置强转 7 + tableswitch 指令头 16 + default 异常兜底 ≈30） |
| `METHOD_MEMBER_BASE_BYTES` | 7 | 方法侧每分支基础指令（aload 实例 2 + invokevirtual 3 + void 返回压 null 1 + areturn 1） |

### 2.3 构造器域常量

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `CONSTRUCTOR_TAIL_BYTES` | 47 | 构造器侧尾部开销（iload 索引 1 + tableswitch 指令头 16 + default 异常兜底 ≈30） |
| `CONSTRUCTOR_MEMBER_BASE_BYTES` | 22 | 构造器侧每分支基础指令（new 3 + dup 1 + 参数数量校验块 14 + invokespecial 3 + areturn 1） |

### 2.4 建模策略与保守方向

| 常量 | 真实情况 | 保守方向 | 余量 |
| :--- | :--- | :--- | :--- |
| `PARAM_COST_BYTES` = 10 | 引用参数仅 7 字节（无拆箱） | 上界建模 primitive 拆箱 | 每引用参数多估 3 字节 |
| `METHOD_MEMBER_BASE_BYTES` = 7 | primitive 返回值需装箱 +3 字节 | 上界建模 void 返回（装箱由安全系数吸收） | 约 3N 字节 |
| `CONSTRUCTOR_MEMBER_BASE_BYTES` = 22 | 无参构造器真实仅 8 字节（无校验块） | 上界建模有参 + 校验块 | 每无参构造器多估 14 字节 |

### 2.5 唯一低估来源与边界 ← human H-3.3

参数下标 > 127 时，`pushInt` 从 BIPUSH（2 字节）切换为 SIPUSH（3 字节），每参数低估 1 字节。受 JVM 单方法 254 参数上限约束，低估总量 ≤ 约 2850 字节。安全系数余量 = 65535 − 58981 = 6554 字节，完全覆盖该低估。

## 3. 降级阈值常量 ← human H-2.3

| 常量 | 域 | 当前值 | 说明 |
| :--- | :--- | :--- | :--- |
| `ByteBeanConstant.METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD` | 方法 | 0.13 | 性能交叉点下沿 |
| `ByteBeanConstant.CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD` | 构造器 | 0.12 | 性能交叉点下沿 |
| `ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE` | 字段 | 450 | 数量阈值，字段域不评分（← human H-1.3） |

## 4. 估算与评分公式 ← human H-3.1

物理模型构成（N = 成员数，K = 参数数）：

| 部分 | 构成 | 与 N / K 的关系 |
| :--- | :--- | :--- |
| 尾部开销 | 前置校验 + tableswitch 指令头 + default 分支异常兜底 | 与 N / K 无关，固定常数 |
| 开关表项 | tableswitch 每个分支的 4 字节 offset | 4 字节 × N |
| 分支基础指令 | 装载实例 + 发起调用 + 处理返回值（构造器另含 new/dup + 参数数量校验块） | 成员类型特有常数 × N |
| 参数取参序列 | aload 数组 + pushInt 下标 + aaload + checkcast + 拆箱调用 | 10 字节 × 总参数数 ΣK |

```
估算体积 = 尾部开销 + (开关表项 + 分支基础) × N + 每参数成本 × ΣK
```

方法域：

```
estimateMethod = METHOD_TAIL + (SWITCH_PER_MEMBER + METHOD_MEMBER_BASE) × N + PARAM_COST × ΣK
```

构造器域：

```
estimateConstructor = CONSTRUCTOR_TAIL + (SWITCH_PER_MEMBER + CONSTRUCTOR_MEMBER_BASE) × N + PARAM_COST × ΣK
```

乘法统一用 `(long)` 强转避免 `int × int` 溢出。

评分：

```
score = estimate / CODE_SIZE_BUDGET_BYTES
```

- `score ≤ 1.0` → 生成可行性安全区；`score > 1.0` → 估算体积超预算（真实体积是否超 65535 按 §2.5 保守估算边界判断，不承诺必然失败）。
- 实际降级线按 §3 的域阈值常量比较，与预算边界 1.0 是两个独立口径。

## 5. 反推参考表：score 阈值对应多大规模？ ← human H-2.3

方法域降级线 score = 0.13 对应估算体积 ≈ 7667 字节（58981 × 0.13）；构造器域 score = 0.12 对应 ≈ 7077 字节（58981 × 0.12）。
反推公式：**11N + 10ΣK = 7614（方法域）/ 26N + 10ΣK = 7030（构造器域）**，不定方程有无数解，下表取典型场景：

### 5.1 方法域（11N + 10ΣK = 7614，阈值 0.13）

| 场景 | 方法数 N | 总参数 ΣK | 平均参数 | 估算体积 | score |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **全无参方法** | **692** | 0 | 0 | 7665 | 0.1300 |
| **全单参方法** | **362** | 362 | 1.0 | 7655 | 0.1298 |
| 固定 N=400 | 400 | 321 | 0.8 | 7663 | 0.1299 |
| 固定 N=200 | 200 | 541 | 2.7 | 7663 | 0.1299 |
| 固定 N=100 | 100 | 651 | 6.5 | 7663 | 0.1299 |

**对照历史数量阈值 400**：该数值在新算法下 score ≈ 0.076（400 无参），远低于 0.13 性能交叉点，说明单纯按数量的旧阈值过于保守；真正需要降级的是「~692 个无参」或「~362 个单参」这种规模。

### 5.2 构造器域（26N + 10ΣK = 7030，阈值 0.12）

| 场景 | 构造器数 N | 总参数 ΣK | 平均参数 | 估算体积 | score |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **全无参构造器** | **270** | 0 | 0 | 7067 | 0.1198 |
| **全单参构造器** | **195** | 195 | 1.0 | 7067 | 0.1198 |
| 固定 N=20 | 20 | 651 | **32.6** | 7077 | 0.1200 |

固定 N=20 时需要平均 32.6 参数才能把 score 推高到 0.12；这也解释了 bench 实测构造器矩阵（N ≤ 19, K ≤ 240）score 仅约 0.05、体积上限在构造器域接近不可达的原因。无参场景数量上限差异（构造器 270 vs 方法 692）的成因见 human H-3.4。

## 6. 不变量

| # | 不变量 | 含义 | 验证方式 | 来源 |
| :--- | :--- | :--- | :--- | :--- |
| INV-1 | 两个 score 方法在相同 (N, ΣK) 输入下，构造器 score 始终略高于方法 score | CONSTRUCTOR_MEMBER_BASE (22) > METHOD_MEMBER_BASE (7) | 同输入对比较 | ← human H-3.4 |
| INV-2 | score 对 N 和 ΣK 均单调递增 | 估算公式中 N 和 ΣK 的系数均为正 | 极值点比较 | ← human H-3.1 |
| INV-3 | 方法域与构造器域共享同一 `CODE_SIZE_BUDGET_BYTES` 分母和 `PARAM_COST_BYTES`，仅尾部开销与每成员基础不同 | 常量剖面与评分公式定义 | 常量剖面核对 | ← human H-3.4 |
| INV-4 | score = 1.0 对应的估算体积恰好为 CODE_SIZE_BUDGET_BYTES | 评分公式定义 | 直接代入验证 | ← human H-2.2 |
| INV-5 | 安全区判定（score ≤ 1.0）下，真实体积一定 ≤ 65535 | 估算取上界 + 安全系数覆盖唯一低估源 | benchmarks 实测矩阵验证 | ← human H-3.3 |
