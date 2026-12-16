# BeanCopier 计划缓存 JMH 性能基准用例

> **⚠️ 本文档的跨版本基线变体（`BeanCopierCopyBaselineBenchmark`）已删除（2026-12-16），§4.1 与 PF-014-06 仅作历史记录。**

> 本文档只覆盖复制**计划解析缓存**的受控对照（`PF-014`）：`BeanCopier.copyInto` 命中按类型对缓存的计划，与「每次复制重建计划」形态的差值。与 `PF-007`（三类复制实现横向对比）分开，二者数据不得混比。
> 组织与编写约束以 `../../工程规范.md` 3.4 节为准；基准代码只负责可复现地测量，不承担正确性验证。

## 〇、公共约定

编写依据、规模与标签、场景模式、编写与公平性约束、运行命令、判定口径统一见 [`../../core/性能基准/性能对照设计.md`](../../core/性能基准/性能对照设计.md) §10，本文不复述。

本基准的目标是验证「四个入口共用按类型对缓存计划、删除 `resolveCopierFresh`」的实际收益，按 `../../core/性能基准/性能对照设计.md` §7 场景级基准；计划缓存的组件级设计见 [`../规范/ai-BeanCopier设计规范.md`](../规范/ai-BeanCopier设计规范.md) §3.4。

## 一、对比方式

| 标签 | 路径 | 角色 |
| :--- | :--- | :--- |
| `CACHED` | `BeanCopier.copyInto(origin, target)`：按类型对取缓存计划后执行 | 被测形态 == 生产入口 |
| `FRESH_PLAN` | 基准内直接 `CopyResolver.resolve(CopyKey)` 取计划后执行 `copy` | 对照，等价仿真「每次复制重建计划」 |
| `CACHED_REGISTRY` | `BeanCopier.copyInto(origin, target, registry)`（非空 registry） | 被测形态：带转换器的入口同样命中缓存 |
| `FRESH_PLAN_REGISTRY` | `CopyResolver.resolve(CopyKey)` 后以同一 registry 执行 `copy` | 对照 |

`FRESH_PLAN*` 用生产解析入口 `CopyResolver` 直接解析，与已删除的 `resolveCopierFresh` 同构；差异是仿真不含 `CopyKey` 构造之外的额外包装，故差值只代表「计划解析」这一项的收益，不外推为完整入口耗时。

`registry` 为只含一个与夹具类型对无关的转换器条目（非空即可），保证 `isEmpty()` 规范化不把路径退化到严格匹配快路径，同时不触发任何转换调用——四条路径做完全相同的写入工作。

## 二、输入与规模

| 维度 | 取值 |
| :--- | :--- |
| 夹具 | `Field10Entity` / `Field100Entity`（`Integer` 字段，同型复制） |
| 规模维度 | 字段数 N = 10 / 100（`@Param`），计划解析成本随属性数增长 |
| 缓存状态 | 预热态；冷启动由 `FT` / `EB` 覆盖 |
| 层次 | 场景层（`BeanCopier` 对外入口） |

## 三、基准定义（`PF-014`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-014`：复制计划缓存命中 vs 每次重建计划 |
| 对照基线 | `FRESH_PLAN` 为主基线；`CACHED` 为被测实现 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37；机器 / CPU 记录于性能报告 |
| 判定标准 | 以 `CACHED / FRESH_PLAN` 的比值与误差区间表述，不写绝对耗时作为跨环境硬指标 |

### 3.1 已知局限

- 仿真对照不含已删除方法的历史包装，`CACHED` 与 `FRESH_PLAN` 的差值只等于「计划解析」的成本，不含调用点分支差异。
- 计划缓存为强键 + 弱值：同一类型对的相等键命中同一计划；弱值回收后的重建路径由 `FRESH_PLAN` 的量级近似。

## 四、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-014-01 | 缓存命中复制 | `CACHED` 调 `copyInto(origin, target)`，写后统一回读 | 目标字段与源一致 | `【用户约定】` |
| PF-014-02 | 每份重建计划复制 | `FRESH_PLAN` 解析后执行 `copy(origin, target, null)` | 与 PF-014-01 结果一致 | `【用户约定】` |
| PF-014-03 | 带 registry 命中 | `CACHED_REGISTRY` 调 `copyInto(origin, target, registry)` | 与 PF-014-01 结果一致 | `【设计规范】` |
| PF-014-04 | 带 registry 每份重建 | `FRESH_PLAN_REGISTRY` 解析后以同一 registry 执行 | 与 PF-014-01 结果一致 | `【设计规范】` |
| PF-014-05 | 规模差异 | 同一基准在 N = 10 / 100 各跑一轮 | 四条路径均正常完成 | `【对照设计】` |
| PF-014-06 | 跨版本无 registry 入口 | 在基线与当前实现上分别运行 `BeanCopierCopyBaselineBenchmark#copyInto` | 两侧结果一致、耗时同量级（该入口两侧都命中缓存） | `【用户约定】` |
| PF-014-07 | 跨版本带 registry 入口 | 同上，运行 `#copyIntoWithRegistry` | 两侧结果一致；基线侧明显更慢（每份重建计划） | `【用户约定】` |

### 4.1 跨版本基线变体

`BeanCopierCopyBaselineBenchmark` 只用公共入口 `copyInto` 的两个重载，同一份源码在基线与当前实现上分别编译运行，得到真实 before/after（不依赖 `CopyResolver` 等内部类型）。基线 = 提交 `fc72397`（`resolveCopierFresh` 尚未删除的真实历史状态），未做任何代码回退。

## 五、结果报告

实测数据与结论见 `性能报告/BeanCopierPlanCacheJMH性能报告.md`；本文档只维护用例定义与判定标准。
