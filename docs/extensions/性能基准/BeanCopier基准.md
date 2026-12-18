# BeanCopier 基准

> 依据：`README.md` 与 `docs/extensions/规范/ai-extensions设计规范.md`；运行方式见 §1.4。

## 1 对照设计

### 1.1 目录与分层口径

| 类别 | 职责 | 编号 | 目录 |
| :--- | :--- | :--- | :--- |
| 场景级基准 | 真实对象复制的业务场景横向对照，业务结论的唯一来源 | `PF-007` | `benchmarks/extensions/copier/` |
| 受控形态对照（扩展） | 同一实现内的入口形态差与缓存状态差，不与外部库横向比 | `PF-014` 复制计划缓存、`PF-015` 类型化入口 | `benchmarks/extensions/copier/` |

- 场景级与受控对照不得混比：`PF-014`、`PF-015` 的数据只回答「形态差多少」，不得作为「BeanCopier 相对反射快多少」的证据，也不与 `PF-007` 的横向数据混合计算比值。
- 受控对照的「改造前」形态以基准内等价仿真实现，不通过回退代码构造；仿真口径与局限写入对应小节，比值只作量级参考。
- 机制级数据（`PF-001` ~ `PF-003`、`PF-008`、`PF-009`）只用于归因，不用于推断复制场景吞吐。
- 通用 JMH 约束（`@State`、`Blackhole`、单变量、可复现等）见 `docs/工程规范.md` 3.4.5；本文只登记本域特有的对照维度与例外。

### 1.2 规模与夹具

| 维度 | 取值 |
| :--- | :--- |
| 规模维度 | 属性数 / 字段数 N = 10 / 100（`@Param`）；计划解析与逐属性复制成本随属性数增长 |
| 夹具（`PF-007` / `PF-014`） | `Field10Entity` / `Field100Entity`（`Integer` 字段，同型复制），与 core 机制级基准共用夹具形态 |
| 夹具（`PF-015`） | `CopierTyped10Entity` / `CopierTyped100Entity`（`@Data`，来源与目标共用；混合 `int` / `long` / `boolean` / `double` / `String` / `Integer` 属性） |
| 缓存状态 | 预热后的缓存命中路径；冷启动由功能测试覆盖（`FT` / `EB` / `DF`，按各节登记） |
| 层次 | 场景层（`PF-007`，`BeanCopier` 对外入口）；受控对照层（`PF-014`、`PF-015`） |

### 1.3 标签、对照与公平性

`PF-007` / `PF-014` 的路径标签在 JMH 方法名、CSV 与图表中统一使用下表写法；`PF-015` 按入口形态区分，不另设标签。

| 标签 | 路径 | 适用 |
| :--- | :--- | :--- |
| `DIRECT` | 手工逐项调用 getter / setter 复制 | `PF-007`；主基线、理论下界，不参与比值判定 |
| `REFLECT` | 传统反射 `Method.invoke` 逐项复制 | `PF-007`；传统基线 |
| `BEANCOPIER` | `BeanCopier.copyInto` 就地复制 | `PF-007`；被测实现 |
| `CACHED` | `BeanCopier.copyInto(origin, target)`：按类型对取缓存计划后执行 | `PF-014`；被测形态 == 生产入口 |
| `FRESH_PLAN` | 基准内直接 `CopyResolver.resolve(CopyKey)` 取计划后执行 `copy` | `PF-014`；对照基线，等价仿真「每次复制重建计划」 |
| `CACHED_REGISTRY` | `BeanCopier.copyInto(origin, target, registry)`（非空 registry） | `PF-014`；被测形态 |
| `FRESH_PLAN_REGISTRY` | `CopyResolver.resolve(CopyKey)` 后以同一 registry 执行 `copy` | `PF-014`；对照 |

公平性约束：

- 各路径共用同一源实例、同一目标实例、同一批属性与同一组预解析结构，写入工作量完全相同；一次基准只变一个变量（入口形态或缓存状态）。
- 写后统一用预解析 `VarHandle` 回读全部目标字段交给 `Blackhole`，各路径承担相同的状态消费开销；`PF-007` 的 `DIRECT` 与 `REFLECT` 字段顺序与 `BeanCopier` 的属性配对顺序一致，不多测一个字段。
- `registry` 若非空，只含一个与夹具类型对无关的转换器条目：保证 `isEmpty()` 规范化不把路径退化到严格匹配快路径，同时不触发任何转换调用。
- `@Setup` 完成实例、回读句柄、缓存键与 registry 的准备，并预热生产入口，使全部路径在计划已缓存的稳定态下测量；`PF-015` 另在 `@Setup` 中先跑两条路径、校验关键字段一致，避免把错误实现当收益。
- 基准方法内禁止断言、日志、文件 / 网络 IO 与临时对象构造；准备与清理放 `@Setup` / `@TearDown`。
- 各 JMH 类默认**串行**执行；并行只在显式开启快速档时允许且报告必须标注，并行结果不得作为正式对照数据。

### 1.4 JMH 配置、运行方式与判定口径

| PF | JMH 类 | Warmup | Measurement | Fork | 短跑备注 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `PF-007` | `BeanCopierScenarioBenchmark` | 2 × 1s | 2 × 1s | 1 | — |
| `PF-014` | `BeanCopierPlanCacheBenchmark` | 2 × 1s | 2 × 1s | 1 | — |
| `PF-015` | `BeanCopierTypedEntryBenchmark` | 2 × 1s | 2 × 1s | 1 | `-i 2` |

统一注解：`@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Fork(1)`、`@State(Scope.Benchmark)`；规模由 `@Param` 或独立夹具对给出。环境：JDK 17、JMH 1.37；机器 / CPU 记录于性能报告。

```bash
# 构建基准模块（仅 -Pbenchmark 时纳入构建）
mvn -Pbenchmark -pl bytebean-benchmarks -am -DskipTests package

# 短跑：1 fork，2 次预热 + 3 次测量，每次 1s，附 GC 分配剖析
java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main \
  "<BenchmarkClass>" -f 1 -wi 2 -i 3 -w 1s -r 1s -prof gc -rf text
```

**判定口径**：

- 平均耗时取 `avgt`（ns/op），主指标；分配看 `gc.alloc.rate.norm`（B/op）。
- 以比值与误差区间表述，不写绝对耗时作为跨环境硬指标；只比较同一次运行内的相对关系，不与历史报告跨批次混比。
- 短跑只判「是否存在量级差异」；误差区间重叠或差值 ≤ 0.1 ns 记「无可测差异」。
- 实测数值统一写入 `docs/性能报告/0.6.0-JMH性能报告.md`，本文不记录数字。

## 2 PF 条目索引

| PF 编号 | 条目 | 基准类 | 规模 / 对照 | 原始报告 |
| :--- | :--- | :--- | :--- | :--- |
| `PF-007` | DTO → 同型 DTO 就地复制，三类实现横向对比 | `BeanCopierScenarioBenchmark` | N = 10 / 100（`Integer` 字段）；`DIRECT` / `REFLECT` / `BEANCOPIER` | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-014` | 复制计划缓存命中 vs 每次重建计划 | `BeanCopierPlanCacheBenchmark` | N = 10 / 100；`CACHED` / `FRESH_PLAN` / `CACHED_REGISTRY` / `FRESH_PLAN_REGISTRY` | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-015` | 类型化入口 vs Object 路径 | `BeanCopierTypedEntryBenchmark` | 10 / 100 属性；无 registry（类型化入口） vs 非空受控 registry（Object 路径） | `docs/性能报告/0.6.0-JMH性能报告.md` |

## 3 PF-007 复制场景

> 对象复制场景的横向对照（`PF-007`）：回答「一次真实对象复制有多快」。业务结论以本节为准，机制级数据只作归因分析；阈值策略由 `PF-019` 单独覆盖，不在本节范围。正确性由功能测试保证，基准代码只负责可复现地测量。

### 3.1 对比方式

| 标签 | 访问方式 | 角色 |
| :--- | :--- | :--- |
| `DIRECT` | 手工逐项调用 getter / setter 复制 | 主基线，理论下界，不参与比值判定 |
| `REFLECT` | 传统反射 `Method.invoke` 逐项复制 | 传统基线 |
| `BEANCOPIER` | `BeanCopier.copyInto` 就地复制 | 被测实现 |

三条路径共用同一源实例、同一目标实例、同一批属性与同一组预解析索引 / 方法对象；写后统一用预解析 `VarHandle` 回读全部目标字段交给 `Blackhole`。`DIRECT` 与 `REFLECT` 的字段顺序与 `BeanCopier` 的属性配对顺序一致，不多测一个字段。

### 3.2 输入与规模

| 维度 | 取值 |
| :--- | :--- |
| 字段数 N | 10 / 100 |
| 字段类型 | `Integer`，与 core 机制级基准共用 `Field10Entity` / `Field100Entity` 夹具形态 |
| 缓存状态 | 预热后的缓存命中路径；冷启动由 `FT` / `DF` 覆盖，不在本基准混测 |

### 3.3 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-007`：DTO → 同型 DTO 就地复制，三类实现横向对比 |
| 对照基线 | `DIRECT` 为主基线；`REFLECT` 为传统基线 |
| 指标 | 平均耗时（ns/op），主指标；判定量 `R = BEANCOPIER / REFLECT` |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37；机器 / CPU 记录于运行报告 |
| 判定标准 | 以 `R` 与误差区间表述，不写绝对耗时作为跨环境硬指标 |

### 3.4 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-007-01 | 直接复制 | `DIRECT` 逐项调用 getter / setter，写后统一回读 | 目标实例全部字段与源实例一致 | `【用户约定】`、`【对照设计】` |
| PF-007-02 | 反射复制 | `REFLECT` 用预热后的 `Method` 逐项复制 | 与 `DIRECT` 结果一致 | `【用户约定】` |
| PF-007-03 | BeanCopier 复制 | `BEANCOPIER` 调用 `BeanCopier.copyInto` | 与 `DIRECT` 结果一致 | `【用户约定】` |
| PF-007-04 | 规模差异 | 同一基准在 N = 10 / 100 各跑一轮 | 三类路径均正常完成，无异常 | `【对照设计】` |

### 3.5 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本节只维护用例定义与判定标准。

## 4 PF-014 复制计划缓存

> 受控对照：复制**计划解析缓存**（`PF-014`）——`BeanCopier.copyInto` 命中按类型对缓存的计划，与「每次复制重建计划」形态的差值。与 `PF-007`（三类复制实现横向对比）分开，二者数据不得混比。
> ⚠️ 跨版本基线变体 `BeanCopierCopyBaselineBenchmark` 已删除（2026-12-16），§4.6 与 `PF-014-06` / `PF-014-07` 仅作历史记录。

目标：验证「四个入口共用按类型对缓存计划、删除 `resolveCopierFresh`」的实际收益；计划缓存的组件级设计见 `docs/extensions/规范/ai-BeanCopier设计规范.md` §3.4。

### 4.1 对比方式

| 标签 | 路径 | 角色 |
| :--- | :--- | :--- |
| `CACHED` | `BeanCopier.copyInto(origin, target)`：按类型对取缓存计划后执行 | 被测形态 == 生产入口 |
| `FRESH_PLAN` | 基准内直接 `CopyResolver.resolve(CopyKey)` 取计划后执行 `copy` | 对照，等价仿真「每次复制重建计划」 |
| `CACHED_REGISTRY` | `BeanCopier.copyInto(origin, target, registry)`（非空 registry） | 被测形态：带转换器的入口同样命中缓存 |
| `FRESH_PLAN_REGISTRY` | `CopyResolver.resolve(CopyKey)` 后以同一 registry 执行 `copy` | 对照 |

`FRESH_PLAN*` 用生产解析入口 `CopyResolver` 直接解析，与已删除的 `resolveCopierFresh` 同构；差异是仿真不含 `CopyKey` 构造之外的额外包装，故差值只代表「计划解析」这一项的收益，不外推为完整入口耗时。

`registry` 为只含一个与夹具类型对无关的转换器条目（非空即可），保证 `isEmpty()` 规范化不把路径退化到严格匹配快路径，同时不触发任何转换调用——四条路径做完全相同的写入工作。

### 4.2 输入与规模

| 维度 | 取值 |
| :--- | :--- |
| 夹具 | `Field10Entity` / `Field100Entity`（`Integer` 字段，同型复制） |
| 规模维度 | 字段数 N = 10 / 100（`@Param`），计划解析成本随属性数增长 |
| 缓存状态 | 预热态；冷启动由 `FT` / `EB` 覆盖 |
| 层次 | 场景层（`BeanCopier` 对外入口） |

### 4.3 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-014`：复制计划缓存命中 vs 每次重建计划 |
| 对照基线 | `FRESH_PLAN` 为主基线；`CACHED` 为被测实现 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37；机器 / CPU 记录于性能报告 |
| 判定标准 | 以 `CACHED / FRESH_PLAN` 的比值与误差区间表述，不写绝对耗时作为跨环境硬指标 |

### 4.4 已知局限

- 仿真对照不含已删除方法的历史包装，`CACHED` 与 `FRESH_PLAN` 的差值只等于「计划解析」的成本，不含调用点分支差异。
- 计划缓存为强键 + 弱值：同一类型对的相等键命中同一计划；弱值回收后的重建路径由 `FRESH_PLAN` 的量级近似。

### 4.5 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-014-01 | 缓存命中复制 | `CACHED` 调 `copyInto(origin, target)`，写后统一回读 | 目标字段与源一致 | `【用户约定】` |
| PF-014-02 | 每份重建计划复制 | `FRESH_PLAN` 解析后执行 `copy(origin, target, null)` | 与 PF-014-01 结果一致 | `【用户约定】` |
| PF-014-03 | 带 registry 命中 | `CACHED_REGISTRY` 调 `copyInto(origin, target, registry)` | 与 PF-014-01 结果一致 | `【设计规范】` |
| PF-014-04 | 带 registry 每份重建 | `FRESH_PLAN_REGISTRY` 解析后以同一 registry 执行 | 与 PF-014-01 结果一致 | `【设计规范】` |
| PF-014-05 | 规模差异 | 同一基准在 N = 10 / 100 各跑一轮 | 四条路径均正常完成 | `【对照设计】` |
| PF-014-06 | 跨版本无 registry 入口 | 在基线与当前实现上分别运行 `BeanCopierCopyBaselineBenchmark#copyInto` | 两侧结果一致、耗时同量级（该入口两侧都命中缓存） | `【用户约定】` |
| PF-014-07 | 跨版本带 registry 入口 | 同上，运行 `#copyIntoWithRegistry` | 两侧结果一致；基线侧明显更慢（每份重建计划） | `【用户约定】` |

### 4.6 跨版本基线变体（历史记录）

`BeanCopierCopyBaselineBenchmark` 只用公共入口 `copyInto` 的两个重载，同一份源码在基线与当前实现上分别编译运行，得到真实 before/after（不依赖 `CopyResolver` 等内部类型）。基线 = 提交 `fc72397`（`resolveCopierFresh` 尚未删除的真实历史状态），未做任何代码回退。

### 4.7 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本节只维护用例定义与判定标准。

## 5 PF-015 类型化入口

量化就地写复制计划「按属性类型选类型化入口」的实际收益：同一来源、同一目标、同一份缓存计划，只切换执行期入口形态。

- 类型化路径：`BeanCopier.copyInto(origin, target)`（无 registry，执行期走 `intInvoke` / `invokeInt1` 等定长入口）。
- Object 路径：`BeanCopier.copyInto(origin, target, noMatchRegistry)`，registry 只含一个与夹具类型对无关的转换器（`Date→Date`），非空但不触发转换。
- 控制方式：空 `ConverterRegistry` 会被入口规范化为 `null` 并走类型化快路径，无法作为 Object 路径对照，故必须使用「非空且不命中」的 registry。
- 不覆盖：真实业务转换器（类型不匹配 + 命中的场景）、Record 重建、并发、缓存未命中。

### 5.1 夹具

夹具 `CopierTyped10Entity` / `CopierTyped100Entity`（`@Data`，来源与目标共用）：

- 10 属性：3 个 `int`、1 个 `long`、1 个 `boolean`、1 个 `double`、2 个 `String`、2 个 `Integer`。
- 100 属性：25 个 `int`、10 个 `long`、10 个 `boolean`、5 个 `double`、25 个 `String`、25 个 `Integer`。

`@Setup` 阶段写入大于 127 的值并先跑两条路径、校验关键字段一致，避免把错误实现当收益。

### 5.2 用例清单

| 编号 | 被测路径 | 输入 | 预期 |
| :--- | :--- | :--- | :--- |
| PF-015-01 | `copyInto` 无 registry（类型化入口） | 10 属性 | 结果正确；分配接近 0 |
| PF-015-02 | `copyInto` 非空受控 registry（Object 路径） | 10 属性 | 结果与 01 一致；含逐属性查表与装箱 |
| PF-015-03 | 同 01 | 100 属性 | 结果正确；分配接近 0 |
| PF-015-04 | 同 02 | 100 属性 | 结果与 03 一致；含逐属性查表与装箱 |

### 5.3 基准定义与运行方式

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-015`：同一份缓存计划下，类型化定长入口 vs Object 路径 |
| 对照基线 | 非空受控 registry 的 Object 路径 |
| 指标 | 平均耗时（ns/op）为主指标；分配看 `gc.alloc.rate.norm`（B/op） |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 判定标准 | 以两条路径的比值与误差区间表述，不写绝对耗时作为跨环境硬指标 |

JMH 类为 `BeanCopierTypedEntryBenchmark`；构建、短跑与判定口径见 §1.4，短跑测量次数取 2（`-i 2`）。

### 5.4 局限

1. 只有 2 次测量，误差列不可用，结论只作量级与方向判断。
2. Object 路径由「非空 registry」强制触发，其成本包含逐属性 `ConverterKey` 分配与 `HashMap` 查表，因此差值只是类型化入口收益的**上界**，不能全部归因于入口形态。
3. 两路径共用同一份缓存计划，差值不含计划解析成本。

### 5.5 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；入口形态设计的组件级对照见 `docs/core/性能基准/机制层与回退基准.md` §9（`PF-020`）。
