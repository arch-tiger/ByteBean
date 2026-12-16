# BeanCopierTypedEntry JMH 性能基准用例（PF-015）

> 公共约定（编写依据、规模与标签、运行命令、判定口径）见 [`../../core/性能基准/性能对照设计.md`](../../core/性能基准/性能对照设计.md) §10；本文只登记本基准特有的例外与对照维度。

## 1. 目标与边界

量化就地写复制计划「按属性类型选类型化入口」的实际收益：同一来源、同一目标、同一份缓存计划，只切换执行期入口形态。

- 类型化路径：`BeanCopier.copyInto(origin, target)`（无 registry，执行期走 `intInvoke` / `invokeInt1` 等定长入口）。
- Object 路径：`BeanCopier.copyInto(origin, target, noMatchRegistry)`，registry 只含一个与夹具类型对无关的转换器（`Date→Date`），非空但不触发转换。

控制方式说明：空 `ConverterRegistry` 会被入口规范化为 `null` 并走类型化快路径，无法作为 Object 路径对照，故必须使用「非空且不命中」的 registry。

不覆盖：真实业务转换器（类型不匹配 + 命中的场景）、Record 重建、并发、缓存未命中。

## 2. 夹具与用例

夹具 `CopierTyped10Entity` / `CopierTyped100Entity`（`@Data`，来源与目标共用）：

- 10 属性：3 个 `int`、1 个 `long`、1 个 `boolean`、1 个 `double`、2 个 `String`、2 个 `Integer`。
- 100 属性：25 个 `int`、10 个 `long`、10 个 `boolean`、5 个 `double`、25 个 `String`、25 个 `Integer`。

`@Setup` 阶段写入大于 127 的值并先跑两条路径、校验关键字段一致，避免把错误实现当收益。

| 编号 | 被测路径 | 输入 | 预期 |
| :--- | :--- | :--- | :--- |
| PF-015-01 | `copyInto` 无 registry（类型化入口） | 10 属性 | 结果正确；分配接近 0 |
| PF-015-02 | `copyInto` 非空受控 registry（Object 路径） | 10 属性 | 结果与 01 一致；含逐属性查表与装箱 |
| PF-015-03 | 同 01 | 100 属性 | 结果正确；分配接近 0 |
| PF-015-04 | 同 02 | 100 属性 | 结果与 03 一致；含逐属性查表与装箱 |

## 3. 运行方式

构建与运行命令、短跑配置与判定口径见 [`../../core/性能基准/性能对照设计.md`](../../core/性能基准/性能对照设计.md) §10；本基准的 JMH 类为 `BeanCopierTypedEntryBenchmark`，短跑测量次数取 2（`-i 2`）。

## 4. 局限

1. 只有 2 次测量，误差列不可用，结论只作量级与方向判断。
2. Object 路径由「非空 registry」强制触发，其成本包含逐属性 `ConverterKey` 分配与 `HashMap` 查表，因此差值只是类型化入口收益的**上界**，不能全部归因于入口形态。
3. 两路径共用同一份缓存计划，差值不含计划解析成本。

## 5. 关联文档

- 实测记录：[`性能报告/BeanCopierTypedEntryJMH性能报告.md`](./性能报告/BeanCopierTypedEntryJMH性能报告.md)
- 入口形态设计的组件级对照：[`../../core/性能基准/FieldMethodParityJMH性能基准用例.md`](../../core/性能基准/FieldMethodParityJMH性能基准用例.md)
