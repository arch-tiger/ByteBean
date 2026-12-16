# Accessor 索引查询 JMH 性能基准用例

> **⚠️ 本文档的跨版本基线变体（`AccessorQueryBaselineBenchmark`）已删除（2026-12-16），§4.1 与 PF-010-05 ~ PF-010-06 仅作历史记录。**

> 本文档只覆盖聚合层「名称 / 签名 → 索引」的**受控对照**（`PF-010`）：哈希命中路径与改造前「逐候选克隆参数数组 + 线性扫描」形态的差值。不做成员访问，不与 `PF-001` ~ `PF-003` 的访问数据混比。
> 组织与编写约束以 `../../工程规范.md` 3.4 节为准；基准代码只负责可复现地测量，不承担正确性验证。

## 〇、公共约定

编写依据、规模与标签、场景模式、编写与公平性约束、运行命令、判定口径统一见 [`性能对照设计.md`](./性能对照设计.md) §10，本文不复述。

本基准的目标是验证「索引查询去线性扫描与数组克隆」（`analysis/bytebean-core-真实业务场景性能与API分析.md` O-2）的实际收益，按 [`性能对照设计.md`](./性能对照设计.md) §1 受控对照设计。

## 一、对比方式

| 标签 | 查询实现 | 角色 |
| :--- | :--- | :--- |
| `HASH` | 聚合层现实现：`slotsByName` 哈希命中后只在同名重载内比较 | 被测形态 |
| `SCAN_CLONE` | 基准内含的等价仿真：遍历候选方法、每次比较前 `getParameterTypes()` 克隆并逐元素比对 | 对照，代表改造前的扫描形态 |
| `MAP` | `indexOfMethod(Method)`：`HashMap` 命中 | O(1) 参照基线 |
| `FIELD_NAME` | 字段域按名查询：`getterIndexOfName` | 现状量级参照 |

`SCAN_CLONE` 是对改造前形态的**等价仿真**，不是回退代码；二者只在查询入口上对齐，不追求实现逐行一致。仿真代码在基准类内，命名带 `emulated` 前缀，避免被误读为生产路径。

## 二、输入与规模

| 维度 | 取值 |
| :--- | :--- |
| 夹具 | `Field100Entity`（100 字段 / 200 方法），与 `PF-001` / `PF-002` 共用 |
| 查询目标 | `field95` / `getField95`：取靠后成员，避免线性扫描在首个候选即命中而低估成本 |
| 规模维度 | 无（单次查询固定同一目标，形态是唯一自变量） |
| 缓存状态 | `@Setup(Level.Trial)` 完成 `Holder` 取值，全部查询在缓存命中态下测 |

## 三、基准定义（`PF-010`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-010`：聚合层索引查询的哈希命中 vs 线性扫描 + 参数数组克隆 |
| 对照基线 | `SCAN_CLONE` 为改造前形态基线；`HASH` 为被测实现；`MAP` 为 O(1) 参照 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37；机器 / CPU 记录于性能报告 |
| 判定标准 | 以 `HASH / SCAN_CLONE` 的比值与误差区间表述，不写绝对耗时作为跨环境硬指标 |

### 3.1 已知局限

- `SCAN_CLONE` 的候选集与比较顺序由基准自行固定，与改造前实现的遍历顺序不完全相同，比值只作量级参考。
- 查询结果必须被消费，否则 JMH 的 DCE 会删掉整个调用。

## 四、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-010-01 | 方法按名 + 参数类型查询 | `HASH` 调 `indexOfNameAndParams("getField95")` | 返回非负索引，不抛异常 | `【用户约定】` |
| PF-010-02 | 等价扫描仿真 | `SCAN_CLONE` 在基准内遍历候选并逐项比较 | 返回与 PF-010-01 相同的索引 | `【用户约定】` |
| PF-010-03 | 反射对象查询 | `MAP` 调 `indexOfMethod` 命中预解析 `Method` | 返回非负索引 | `【工程规范 3.4.5】` |
| PF-010-04 | 字段按名查询 | `FIELD_NAME` 调 `getterIndexOfName("field95")` | 返回非负索引 | `【工程规范 3.4.5】` |
| PF-010-05 | 跨版本方法查询 | 在改造前基线与当前实现上分别运行 `AccessorQueryBaselineBenchmark#methodIndexOfNameAndParams` | 两侧返回同一索引 | `【用户约定】` |
| PF-010-06 | 跨版本字段查询 | 同上，运行 `#fieldGetterIndexOfName` | 两侧返回同一索引 | `【用户约定】` |

### 4.1 跨版本基线变体

`AccessorQueryBaselineBenchmark` 只使用改造前即存在的 API，同一份源码在基线与当前实现上分别编译运行，得到真实 before/after；与基准内仿真的区别是基线侧跑的是真实旧实现，而非仿真代码。

基线构造：仓库当前 git 历史的最早提交 `fc72397` 已包含 P0 的哈希查询与解析缓存，不存在「P0 之前的提交」，故基线 = `fc72397` + 在临时目录手工回退 P0 的两项（`indexOfNameAndParams` 改回线性扫描 + 每候选 `getParameterTypes()` 克隆、`getterIndexOfName` 改回线性扫描、`resolveFields/Methods/Constructors` 与 `MethodGroup.of/localOf` 去掉缓存）。回退只发生在临时目录，不进工作区，不产生提交。

## 五、结果报告

实测数据与结论见 `性能报告/优化验证JMH性能报告.md`；本文档只维护用例定义与判定标准。
