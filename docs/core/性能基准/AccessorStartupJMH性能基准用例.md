# Accessor 构造 JMH 性能基准用例

> **⚠️ 本文档的跨版本基线变体（`AccessorBuildBaselineBenchmark`）已删除（2026-12-16），§4.1 与 PF-011-05 ~ PF-011-08 仅作历史记录。**

> 本文档只覆盖访问器**构造期解析与缓存命中**的受控对照（`PF-011`）：`of(Class)` 命中已缓存分组的花费，与「每次重建分组需做一次反射扫描 + 排序」的等价仿真的差值。不与成员访问基准混比。
> 组织与编写约束以 `../../工程规范.md` 3.4 节为准；基准代码只负责可复现地测量，不承担正确性验证。

## 〇、公共约定

编写依据、规模与标签、场景模式、编写与公平性约束、运行命令、判定口径统一见 [`性能对照设计.md`](./性能对照设计.md) §10，本文不复述。

本基准的目标是验证「解析与分组按类缓存」（O-1）的实际收益，按 [`性能对照设计.md`](./性能对照设计.md) §1 受控对照设计。

## 一、对比方式

| 标签 | 路径 | 角色 |
| :--- | :--- | :--- |
| `ACCESSORS_HIT` | `MethodAccessors.of(Class)`（Caffeine 弱缓存命中，含 `Optional` 包装） | 被测形态（用户实际调用点） |
| `GROUP_HIT` | `MethodGroup.of(Class)`（分组缓存命中） | 分层归因：剥离聚合层后的命中成本 |
| `RESOLVE_HIT` | `ByteBeanMemberResolver.resolveMethods(Class)`（解析结果缓存命中） | 分层归因：最内层命中成本 |
| `GROUP_REBUILD` | 基准内的等价仿真：从 `ReflectUtil` 的候选视图复制数组、过滤不可访问方法、按声明序排序 | 对照，代表「无分组缓存时每次构造需重新装配」的代价 |

`GROUP_REBUILD` 与 `MethodGroup#doCreate` 的「复制候选 + 过滤 + 排序」同构但非逐行复制，且不含分桶与索引装配，只用于给出「缓存省掉的是什么量级」，不得反推为改造前的 `of()` 全量耗时。

> **⚠️ `GROUP_REBUILD` 的对照结论已失效**：真实跨版本基线显示三个 `*Accessors.of` 的稳态成本在改造前后不变（改造前已由访问器自身缓存保护），`ACCESSORS_HIT / GROUP_REBUILD` 不得作为 `of()` 的加速结论；`ACCESSORS_HIT` / `GROUP_HIT` / `RESOLVE_HIT` 仅作分层归因。

## 二、输入与规模

| 维度 | 取值 |
| :--- | :--- |
| 夹具 | `Field100Entity`（100 字段 / 200 方法 / 1 无参构造器） |
| 规模维度 | 无（单类固定，路径是唯一自变量） |
| 缓存状态 | `@Setup(Level.Trial)` 先做一次 `of(Class)` 预热，全部路径在缓存命中态下测 |
| 层次 | API 层：`MethodAccessors` 是对外入口 |

## 三、基准定义（`PF-011`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-011`：访问器构造的缓存命中成本与重建解析代价对照 |
| 对照基线 | `GROUP_REBUILD` 的对照结论已失效（见 §一 注）；`ACCESSORS_HIT` 为被测实现 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37；机器 / CPU 记录于性能报告 |
| 判定标准 | 以 `ACCESSORS_HIT` 与 `GROUP_REBUILD` 的量级差、以及三层命中成本的递减关系表述 |

### 3.1 已知局限

- 弱缓存在压力下可能被回收，命中态是稳定态口径；条目回收后的重建成本由 `GROUP_REBUILD` 的量级近似，不单独测。
- `GROUP_REBUILD` 不含分桶、索引装配与 `slotsByName` 构建，故 `ACCESSORS_HIT` 与它的比值只说明「省掉的解析量级」，不等于改造前后的端到端加速比。

## 四、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-011-01 | 聚合层命中 | `ACCESSORS_HIT` 调 `MethodAccessors.of(Field100Entity.class)` 并消费 | 返回非空 `Optional` | `【用户约定】` |
| PF-011-02 | 分组命中 | `GROUP_HIT` 调 `MethodGroup.of(...)` 并消费 | `ok()` 为真 | `【工程规范 3.4.5】` |
| PF-011-03 | 解析结果命中 | `RESOLVE_HIT` 调 `ByteBeanMemberResolver.resolveMethods(...)` | 返回非空列表 | `【工程规范 3.4.5】` |
| PF-011-04 | 装配等价仿真 | `GROUP_REBUILD` 复制候选数组 + 过滤 + 排序 | 计数与 `RESOLVE_HIT` 的方法数同量级 | `【工程规范 3.4.5】` |
| PF-011-05 | 跨版本方法访问器 | 在基线与当前实现上分别运行 `AccessorBuildBaselineBenchmark#methodAccessorsOf` | 两侧均返回非空 `Optional` | `【用户约定】` |
| PF-011-06 | 跨版本字段访问器 | 同上，运行 `#fieldAccessorsOf` | 两侧均返回非空 `Optional` | `【用户约定】` |
| PF-011-07 | 跨版本构造器访问器 | 同上，运行 `#constructorAccessorsOf` | 两侧均返回非空 `Optional` | `【用户约定】` |
| PF-011-08 | 跨版本方法分组 | 同上，运行 `#methodGroupOf` | 两侧 `ok()` 均为真 | `【用户约定】` |

### 4.1 跨版本基线变体

`AccessorBuildBaselineBenchmark` 只使用改造前即存在的 API，同一份源码在基线与当前实现上分别编译运行。改造前每次 `of()` 都重新解析分组，改造后命中按类缓存，差值即缓存收益；基线构造方式同 `PF-010` §4.1（临时目录手工回退解析 / 分组缓存）。

## 五、结果报告

实测数据与结论见 `性能报告/优化验证JMH性能报告.md`；本文档只维护用例定义与判定标准。
