# BeanCopier 计划缓存 JMH 性能报告

> 记录 `PF-014` 受控对照基准的实测结果与结论。基准定义见 [`../BeanCopierPlanCacheJMH性能基准用例.md`](../BeanCopierPlanCacheJMH性能基准用例.md)；本文件只记录数据、结论与局限。
> 运行授权：用户在当前会话明确要求短时跑基准。

## 一、运行信息

| 项目 | 内容 |
| :--- | :--- |
| 运行日期 | 2026-12-15 |
| JDK | Temurin 17.0.21.1+2 |
| JMH | 1.37 |
| CPU | INTEL(R) XEON(R) PLATINUM 8582C，沙箱内可见 5 vCPU（共享机，抖动偏大） |
| 运行 | `java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main 'BeanCopierPlanCacheBenchmark' -f 1 -wi 3 -i 3 -w 1s -r 1s` |
| 口径 | 受控对照：`FRESH_PLAN*` 为基准内经 `CopyResolver.resolve` 直接解析的等价仿真，未回退代码、未做 git 操作 |

## 二、结果

夹具 `Field10Entity` / `Field100Entity`，同型 `Integer` 字段就地复制，写后统一 `VarHandle` 回读。

| 字段数 | 形态 | 平均耗时（ns/op） | 比值（`FRESH_PLAN` / `CACHED`） |
| :--- | :--- | :--- | :--- |
| 10 | `cached` | 260.182 ± 150.867 | — |
| 10 | `freshPlan` | 3911.807 ± 2090.248 | ≈ 15× |
| 10 | `cachedWithRegistry` | 325.154 ± 125.775 | — |
| 10 | `freshPlanWithRegistry` | 4196.053 ± 1329.403 | ≈ 13× |
| 100 | `cached` | 1925.921 ± 755.878 | — |
| 100 | `freshPlan` | 33031.316 ± 16089.187 | ≈ 17× |
| 100 | `cachedWithRegistry` | 2219.941 ± 132.853 | — |
| 100 | `freshPlanWithRegistry` | 34668.604 ± 13243.859 | ≈ 16× |

首轮短迭代（`-i 2`）得到同一排序与量级：N=10 为 237 / 3971 / 305 / 4054 ns，N=100 为 1900 / 33973 / 2303 / 34349 ns。

## 三、结论

- 计划解析成本随属性数增长：N=10 约 3.7 µs、N=100 约 33 µs，每份对象重建计划时这笔开销会主导一次复制。
- 命中缓存后一次复制回到「复制本体」量级：N=10 约 0.26 µs、N=100 约 1.9 µs；相对每份重建的仿真对照低 13 ~ 17 倍。
- 带非空 registry 的入口与无 registry 入口共用同一份缓存计划，命中态只多出一次 `isEmpty()` 规范化与参数传递（N=10 约 +65 ns、N=100 约 +294 ns），未出现「带转换器就回退到重建计划」的迹象。

## 四、口径说明与局限

- `FRESH_PLAN*` 是等价仿真，不含已删除的 `resolveCopierFresh` 的历史包装，差值只等于计划解析这一项。
- 计划缓存为弱值缓存，条目被回收后的重建成本由 `FRESH_PLAN*` 量级近似，未单独测。
- 共享机短迭代，误差区间偏宽，结论只取量级与方向，不作回归判定阈值。
- 未覆盖：真实 DTO 中需要显式转换器的类型对（本基准的 registry 条目不被触发，故不含转换调用成本）。

## 五、真实跨版本 before/after（独立基线构建）

基线为提交 `fc72397`（`resolveCopierFresh` 尚未删除的真实历史状态，未做任何代码回退），在 `/tmp` 临时目录检出并同样以 `-Pbenchmark` 构建；对照基准 `BeanCopierCopyBaselineBenchmark` 只用公共 `copyInto` 两个重载，同一份源码在两侧分别编译运行。短配置 `-f 1 -wi 2 -i 2 -w 1s -r 1s`。

| 字段数 | 入口 | 基线（含 `resolveCopierFresh`） | 当前（共用缓存计划） | 加速比 |
| :--- | :--- | :--- | :--- | :--- |
| 10 | `copyInto`（无 registry） | 263.646 ns | 242.765 ns | ≈ 1.09× |
| 100 | `copyInto`（无 registry） | 1912.815 ns | 1856.382 ns | ≈ 1.03× |
| 10 | `copyInto(..., registry)` | 4530.507 ns | 297.262 ns | ≈ 15.2× |
| 100 | `copyInto(..., registry)` | 33671.339 ns | 2239.358 ns | ≈ 15.0× |

结论：真实对照与 §二 的仿真同量级（仿真 15× / 17×，真实 15.2× / 15.0×），且无 registry 入口两侧同为缓存命中、差异在噪声内，说明差值来自计划解析而非复制本体或 registry 查表。

局限：基线比当前少 6 个后续提交（不在被测路径上）；短迭代 2 轮、共享机，误差偏大；基线构建产物与临时目录已清理，复现需重新检出 `fc72397` 并构建。
