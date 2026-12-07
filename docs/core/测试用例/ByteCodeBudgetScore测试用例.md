# ByteCodeBudgetScore 测试用例

本文档是 `ByteCodeBudgetScore` 评分算法的**唯一用例来源**，依据 [`../规范/ByteCodeBudgetScore设计规范.md`](../规范/ByteCodeBudgetScore设计规范.md)。

测试代码组织遵循 [`../../测试规范.md`](../../测试规范.md)：本类为 `support/algo` 镜像测试，完整功能测试落在 `ByteCodeBudgetScoreTest`，极端边界测试落在 `ByteCodeBudgetScoreBoundaryTest`。

---

## 一、公共约定

被测对象：`com.github.archtiger.bytebean.core.support.algo.ByteCodeBudgetScore`

公开入口仅 2 个：

| 方法 | 输入 | 输出 |
| :--- | :--- | :--- |
| `methodByteCodeBudgetScore(int methodCount, int totalParamCount)` | 方法数、参数总数 | `double` score |
| `constructorByteCodeBudgetScore(int constructorCount, int totalParamCount)` | 构造器数、参数总数 | `double` score |

优先级：P0 为算法契约主路径，P1 为不变量与边界。

预期数值以设计规范第 3、4、5 节的常量与公式为计算依据，在测试方法内直接代入公式得到期望值，不依赖 bench 模块私有常量（算法类只暴露两个 score 方法，估算细节为其内部实现）。

---

## 二、完整功能测试（FT-001 ~ FT-008）

### FT-001 方法 score：典型安全区输入返回 ≤ 1.0 的正小数

- **被测对象**：`methodByteCodeBudgetScore`
- **前置条件**：无
- **输入**：`methodByteCodeBudgetScore(400, 3200)`（400 方法 × 8 参数，bench 矩阵安全区第一行）
- **预期输出**：
  估算体积 = 53 + 11 × 400 + 10 × 3200 = 36453；score = 36453 / 58981 ≈ **0.618**（± 0.001）
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：设计规范第 4、5 节估算与评分公式

### FT-002 方法 score：临界区输入返回略大于 1.0

- **被测对象**：`methodByteCodeBudgetScore`
- **前置条件**：无
- **输入**：`methodByteCodeBudgetScore(400, 5600)`（400 方法 × 14 参数）
- **预期输出**：估算体积 = 53 + 11 × 400 + 10 × 5600 = 60453；score ≈ **1.025**，score > 1.0
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：设计规范第 5 节评分公式

### FT-003 构造器 score：典型安全区输入

- **被测对象**：`constructorByteCodeBudgetScore`
- **前置条件**：无
- **输入**：`constructorByteCodeBudgetScore(19, 4560)`（19 构造器 × 240 参数，bench 矩阵构造器域最宽点）
- **预期输出**：估算体积 = 47 + 26 × 19 + 10 × 4560 = 46141；score ≈ **0.782**
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：设计规范第 4、5 节估算与评分公式

### FT-004 score 与预算值严格对齐：估算体积恰好等于预算

- **被测对象**：两个 score 方法
- **前置条件**：无
- **输入**：构造一组 (N, ΣK) 使估算体积恰好 = 58981。例如方法域：53 + 11N + 10ΣK = 58981，取 N=500 → 11×500=5500 → 10ΣK = 58981−53−5500 = 53428 → ΣK=5342（取整验证时按实际计算）
- **预期输出**：score = 1.0（± 0.0001）
- **预期副作用**：无
- **优先级**：P0
- **规则依据**：设计规范第 5 节评分公式 + 不变量 INV-4

### FT-005 单调性：N 或 ΣK 增大，score 严格递增

- **被测对象**：`methodByteCodeBudgetScore`
- **前置条件**：无
- **输入**：(N=100, ΣK=1000) → (N=200, ΣK=1000) → (N=200, ΣK=2000)
- **预期输出**：score(100,1000) < score(200,1000) < score(200,2000)
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：设计规范不变量 INV-2

### FT-006 同输入下构造器 score 始终高于方法 score

- **被测对象**：两个 score 方法
- **前置条件**：无
- **输入**：相同 (N, ΣK) = (100, 2000)
- **预期输出**：`constructorByteCodeBudgetScore(100, 2000)` > `methodByteCodeBudgetScore(100, 2000)`
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：设计规范不变量 INV-1

### FT-007 静态工具类不可实例化：构造器私有不可访问

- **被测对象**：`ByteCodeBudgetScore`
- **前置条件**：无
- **输入**：反射调用 `new ByteCodeBudgetScore()`
- **预期输出**：`NoSuchMethodException`（或 `IllegalAccessException` 若 private 但存在）
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：设计规范第 1 节「无状态」定位

### FT-008 评分公式分母精确等于 65535 × 0.9

- **被测对象**：`ByteCodeBudgetScore` 内部常量（通过反射读取 private 常量或调用 score 方法验证分母语义）
- **前置条件**：无
- **输入**：用反射读取 `CODE_SIZE_BUDGET_BYTES` 常量值
- **预期输出**：58981（即 (int)(65535 × 0.9)）
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：设计规范第 3.1 节常量剖面

---

## 三、极端边界测试（EB-001 ~ EB-007）

### EB-001 零输入：N = 0, ΣK = 0

- **被测对象**：两个 score 方法
- **前置条件**：无
- **输入**：`methodByteCodeBudgetScore(0, 0)` / `constructorByteCodeBudgetScore(0, 0)`
- **预期输出**：仅尾部开销贡献评分，≈ 53/58981 ≈ 0.0009 / 47/58981 ≈ 0.0008，均为极小正数
- **预期副作用**：无异常，不抛 `ArithmeticException`、不溢出
- **优先级**：P1
- **规则依据**：估算公式在 N=0, ΣK=0 下仍成立

### EB-002 负数输入：N < 0 或 ΣK < 0

- **被测对象**：两个 score 方法
- **前置条件**：无
- **输入**：`methodByteCodeBudgetScore(-5, 10)`、`methodByteCodeBudgetScore(5, -10)`
- **预期输出**：返回值可能低于零（估算公式中负系数会抵消），**不抛异常**——这是纯函数，不做输入校验（N/ΣK 语义为「成员数/参数总数」，负输入在语义上非法，但算法不拦截）
- **预期副作用**：无异常
- **优先级**：P1
- **规则依据**：本类无参数校验职责（校验应在调用方），纯函数行为

### EB-003 int 边界输入：N = Integer.MAX_VALUE

- **被测对象**：两个 score 方法
- **前置条件**：无
- **输入**：`methodByteCodeBudgetScore(Integer.MAX_VALUE, 0)`
- **预期输出**：`(long)` 强转后乘法不溢出；score 为极大多精度 `double` 值（远大于 1e18）；**不抛 ArithmeticException、不出现 NaN 或 Infinity**
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：估算公式统一用 `(long)` 强转，防溢出

### EB-004 ΣK 极大：单方法 254 参数 × 1000 方法

- **被测对象**：`methodByteCodeBudgetScore`
- **前置条件**：无
- **输入**：`methodByteCodeBudgetScore(1000, 254000)`
- **预期输出**：估算体积极大，score 远 > 1.0，返回有限 `double`
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：同 EB-003，long 强转防溢出

### EB-005 score 永不返回负数

- **被测对象**：两个 score 方法
- **前置条件**：无
- **输入**：遍历边界组合（N ∈ {0, 1, 1000} × ΣK ∈ {0, 1, 254000}）
- **预期输出**：所有正常语义输入下 score ≥ 0
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：估算公式所有系数非负，输出为非负 double

### EB-006 分数精度：score 为 double 而非 BigDecimal，但在安全区（score ≤ 1.0）下相对误差 < 1e-6

- **被测对象**：两个 score 方法
- **前置条件**：无
- **输入**：安全区任意组合，如 (400, 3200)、(19, 4560)
- **预期输出**：返回值与 `(double) estimated / 58981.0` 的直接计算结果一致（double 精度下无漂移）
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：算法内部仅做 long 计算，转 double 除法无中间精度损失

### EB-007 构造器无参数场景：N 个无参构造器（ΣK = 0）

- **被测对象**：`constructorByteCodeBudgetScore`
- **前置条件**：无
- **输入**：`constructorByteCodeBudgetScore(20, 0)`
- **预期输出**：估算体积 = 47 + 26 × 20 = 567；score ≈ 0.0096；**远低于降级阈值**（阈值由 `ByteBeanConstant` 定义），无参构造器场景不会触发主动降级
- **预期副作用**：无
- **优先级**：P1
- **规则依据**：估算公式 + 设计规范第 7 节

---

## 四、文档与实现的一致性检查项

| # | 检查点 | 验证方式 |
| :--- | :--- | :--- |
| CHK-1 | 所有 9 个 private 常量值与设计规范一致 | 反射读取 private 常量或通过 FT 公式计算间接验证 |
| CHK-2 | 两个公开方法名与签名匹配 | 直接调用编译期签名 |
| CHK-3 | 构造器为 private | FT-007 反射验证 |
| CHK-4 | 无状态：无 public 可变字段 | 静态检查 |

## 五、业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 大 Bean 代码生成前的体积预判 | FT-001 ~ FT-006 | score 单调性、安全区与预算口径 |
| 极端规模配置 | EB-001 ~ EB-007 | 零 / 负 / 极值输入下评分不越界 |
