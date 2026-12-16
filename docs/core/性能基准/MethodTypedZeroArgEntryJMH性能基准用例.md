# MethodInvoker 零参定长入口 JMH 性能基准用例

> **⚠️ 本文档的跨版本基线变体（`MethodZeroArgEntryBaselineBenchmark`）已删除（2026-12-16），§4.1 仅作历史记录。**

> 本文档只覆盖**同一实现的调用形态对照**（`PF-013`）：零参定长入口 `<t>Invoke(int, Object)` 与「变长入口 + 显式新数组」「变长入口 + 共享空数组」三种调用形态的差值与分配。不与其它访问方式横向比，也不与 `PF-002` / `PF-009` 的数据混比。
> 组织与编写约束以 `../../工程规范.md` 3.4 节为准；基准代码只负责可复现地测量，不承担正确性验证。

## 〇、定位与依据

| 标注 | 含义 |
| :--- | :--- |
| `【用户约定】` | 需要验证零参定长入口（`MethodInvoker零参返回入口算法.md` 路线 A）的实际收益，含分配侧 |
| `【工程规范】` | `../../工程规范.md` 3.4 节 |
| `【对照设计】` | [`性能对照设计.md`](./性能对照设计.md) §1 受控对照基准 |
| `【算法】` | [`../算法/MethodInvoker零参返回入口算法.md`](../算法/MethodInvoker零参返回入口算法.md) |

本基准回答「调用点少写一个零长数组，值多少 ns、多少 B/op」，不回答「ByteBean 相对反射多快」（那是 `PF-002` / `PF-009`）。

## 一、对比方式

| 标签 | 调用形态 | 角色 |
| :--- | :--- | :--- |
| `FIXED` | `intInvoke(int, Object)`（接口 `default`，内部转发包内常量 `MethodInvokerArgs.EMPTY`） | 被测形态 |
| `NEW_ARRAY` | `intInvoke(int, Object, new Object[0])`（调用点每次新建零长数组） | 对照，代表未使用定长入口时的写法 |
| `SHARED_EMPTY` | `intInvoke(int, Object, EMPTY)`（调用点复用私有静态空数组） | 对照，隔离「数组来源」这一变量 |

三条路径共用同一个裸 `MethodInvoker` 实例、同一个方法索引与同一个目标实例，一次基准只做一次调用；唯一变量是调用点的实参形态。索引在 `@Setup` 解析并校验指向被测 getter，校验失败即快速失败。

## 二、输入与规模

| 维度 | 取值 |
| :--- | :--- |
| 被测方法 | 零参、返回 `int` 的 getter（夹具 `TypedMethodEntity#getIntValue`） |
| 规模维度 | 无（单方法固定调用，入口形态是唯一自变量） |
| 层次 | 机制层：`MethodByteCodeInvokerGenerator` 产出的裸 `MethodInvoker`，不经 `MethodAccessors` |
| 缓存状态 | 预热后稳定态；基准不覆盖冷启动 |

## 三、基准定义（`PF-013`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-013`：零参定长入口 vs 显式新数组 vs 共享空数组 |
| 对照基线 | `NEW_ARRAY` 为「未使用定长入口」基线；`FIXED` 为被测实现 |
| 指标 | 平均耗时（ns/op）为主指标；`-prof gc` 的 `gc.alloc.rate.norm`（B/op）为分配指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)`；运行附加 `-prof gc` |
| 环境 | JDK 17、JMH 1.37；机器 / CPU 记录于性能报告 |
| 判定标准 | 以 `FIXED / NEW_ARRAY` 的比值与 `B/op` 差值表述，不写绝对耗时作为跨环境硬指标 |

### 3.1 已知局限

- 零长数组不逃逸时可被 C2 标量替换，`B/op` 可能为 0：此时定长入口的收益只在「逃逸分析失效」的场景成立，须以 `-XX:-EliminateAllocations` 的敏感性对照给出上界。
- 聚合层 `MethodAccessors` 未提供零参定长入口，本基准只能落在机制层；`FIXED` 形态当前不可由公共 API 直接触达。

## 四、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-013-01 | 定长入口调用 | `FIXED` 调 `intInvoke(idx, entity)` | 返回字段值，不抛异常 | `【用户约定】`、`【算法】` |
| PF-013-02 | 显式新数组调用 | `NEW_ARRAY` 调 `intInvoke(idx, entity, new Object[0])` | 与 PF-013-01 返回值一致 | `【用户约定】` |
| PF-013-03 | 共享空数组调用 | `SHARED_EMPTY` 调 `intInvoke(idx, entity, EMPTY)` | 与 PF-013-01 返回值一致 | `【用户约定】` |
| PF-013-04 | 分配对比 | 三条路径同轮附 `-prof gc` 运行 | `FIXED` 的 `B/op` 不大于两条对照 | `【工程规范 3.4.4】` |
| PF-013-05 | 标量替换敏感性 | 同 PF-013-01 ~ 03 再以 `-XX:-EliminateAllocations` 跑一轮 | 关闭标量替换后 `NEW_ARRAY` 出现稳定 `B/op` 与耗时上升，`FIXED` 与 `SHARED_EMPTY` 不变 | `【工程规范 3.4.5】` |
| PF-013-06 | 跨版本变长 + 新数组 | 在基线与当前实现上分别运行 `MethodZeroArgEntryBaselineBenchmark#newArrayPerCall` | 两侧返回值与 `B/op` 同量级 | `【用户约定】` |
| PF-013-07 | 跨版本变长 + 共享空数组 | 同上，运行 `#sharedEmpty` | 两侧返回值与 `B/op` 同量级 | `【用户约定】` |

### 4.1 跨版本基线变体

`MethodZeroArgEntryBaselineBenchmark` 只用改造前存在的变长入口（定长 `default` 入口在基线上不存在，无法编译），同一份源码在基线与当前实现上分别编译运行。改造前零参调用只能「每次新建零长数组」或「复用共享空数组」；改造后多出的定长入口由 `MethodTypedZeroArgEntryBenchmark#fixedEntry` 以同一 JMH 配置测量，两者构成真实 before/after。基线 = 提交 `fc72397`（P1 之前的真实历史状态，未做任何代码回退）。

## 五、结果报告

实测数据与结论见 `性能报告/优化验证JMH性能报告.md`；本文档只维护用例定义与判定标准。
