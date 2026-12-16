# MethodInvoker JMH 性能基准用例

> 本文档只覆盖方法调用域的 **API 层** JMH 基准（`PF-002`）：ByteBean 侧测完整 `MethodAccessors` 对外入口，含统一索引路由、入口归属校验与异常包装等生产级功能开销。机制层（裸生成类）见 `MethodRawInvokerJMH性能基准用例.md`（`PF-009`），两层数据不得比较。
> 本文档与功能测试用例文档 **完全分离**，也不与其他域的性能基准混写。
> 组织与编写约束以 `../../工程规范.md` 3.4 节为准；基准代码只负责可复现地测量，不承担正确性验证（正确性由 `FT` / `EB` / `DF` 保证）。

---

## 〇、公共约定

编写依据、规模与标签、场景模式、编写与公平性约束、运行命令、判定口径统一见 [`性能对照设计.md`](./性能对照设计.md) §10，本文不复述。
### 0.1 编写依据

| 标注 | 含义 |
| :--- | :--- |
| `【用户约定】` | 本次明确要求纳入对比的访问方式 |
| `【工程规范】` | `../../工程规范.md` 3.4 节对 jmh 基准的约束 |
| `【设计规范】` | `core/规范/` 下的策略阈值与缓存机制说明；README 仅作架构背景、不作为规则依据 |

### 0.2 对比方式

| 代号 | 访问方式 | 是否参与比值判定 | 初始化时机 |
| :--- | :--- | :--- | :--- |
| `DIRECT` | 直接调用 getter / setter（编译期静态绑定） | ✅ 主基线 | `@Setup` 无需准备，方法体内直接调用 |
| `REFLECT` | 传统反射 `Method.invoke` | ✅ 传统基线 | `@Setup(Level.Trial)` 一次性解析方法 |
| `METHODHANDLE` | JDK 9+ `MethodHandle.invokeExact` | ✅ | `@Setup` 用 `lookup.unreflect` 创建句柄 |
| `REFLECTASM` | ReflectASM `MethodAccess` 按索引调用 | ✅ | `@Setup` 用 `MethodAccess.get` 创建并缓存索引 |
| `BYTEBEAN` | ByteBean `MethodAccessors` | ✅ | `@Setup` 由 `of(Class)` 创建并缓存索引 |

> **覆盖说明**：`REFLECTASM` 在 N = 10 / 50 / 100 的主规模基准中按索引遍历全部 getter / setter；N = 30 按既有登记只覆盖其余四类。多参数代表点 `MethodInvoker100ManyParameterBenchmark` 另行覆盖五参数方法调用形态。`【工程规范 3.4.5】`

### 0.3 规模维度

按 Bean 场景统一字段数 N 取代表点：**`10 / 30 / 50 / 100`**（实际方法数 2N = 20 / 60 / 100 / 200），与字段域、构造器参数数共用同一 N。30 为中间补全点，覆盖方法域单片体估算约 957 字节（50 个 0 参 getter + 50 个 1 参数 setter）。阈值位置的回归校准由 `PF-019`（`ShardThresholdJMH性能基准用例.md`）覆盖。`【工程规范 3.4.3】`

### 0.4 场景模式

方法域基准覆盖三种访问模式（定义见 `性能对照设计.md §9`）：

| 场景 | 基准类 | 回答的问题 |
| :--- | :--- | :--- |
| 单方法固定调用 | `MethodInvokerSingle{N}`（2026-12-14 新增） | 热点路径上限性能（固定调用 `getField5` + `setField5`） |
| 批量遍历全部方法 | `MethodInvoker{N}`（原有） | tableswitch 所有分支的平均开销 |
| Zipf 热点集中 | `MethodInvokerZipf{N}`（2026-12-14 新增） | 真实业务场景下的性能 |

Zipf 场景排除 DIRECT（编译期静态绑定不支持运行时索引切换），其余四类全部参与。Zipf 参数：形状 `s=1.0`、pattern 长度 `10000`、固定种子。

**本基准例外登记**：

- 覆盖范围：`REFLECTASM` 在 N = 10 / 50 / 100 的主规模基准中按索引遍历全部 getter / setter；N = 30 按既有登记只覆盖其余四类。多参数代表点 `MethodInvoker100ManyParameterBenchmark` 另行覆盖五参数方法调用形态。`【工程规范 3.4.5】`
- 规模只取代表点 `10 / 30 / 50 / 100`（方法数 2N = 20 / 60 / 100 / 200）；N = 30 的单片体估算约 957 字节（50 个 0 参 getter + 50 个 1 参数 setter），阈值附近的密集扫描由 `PF-004`（`MethodInvokerDegradeScoreBenchmark`）覆盖。`【工程规范 3.4.3】`
- 场景到基准类：单方法固定调用 `MethodInvokerSingle{N}`、批量遍历全部方法 `MethodInvoker{N}`、Zipf 热点集中 `MethodInvokerZipf{N}`；Zipf 排除 `DIRECT`。
- 统一回读口径：所有 setter 路径写完后统一用预解析 `VarHandle` 列表回读全部字段交给 `Blackhole`，读回开销在各路径一致，不依赖直接 getter。`【性能对照设计 4】`
- 参数数组预分配：`REFLECTASM` 与 `REFLECT` 的 setter 复用 `@Setup` 预分配的 `Object[]`，getter 复用共享空数组，避免 varargs 分配被计入调用机制差异。`【性能对照设计 4】`

---

## 一、基准定义（`PF-002`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-002`：批量 getter / setter 调用，访问方式横向对比 |
| 对照基线 | `DIRECT` 为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | 动态生成的 N 字段实体（N = 10 / 30 / 50 / 100，方法数 2N），遍历该实体的全部 `getFieldX` / `setFieldX` 方法 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记 |

---

## 二、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-002-01 | 批量方法直接调用 | `DIRECT` 逐条展开调用实体全部 getter / setter，setter 后统一 `VarHandle` 回读 | 每个方法返回写入值，不抛异常 | `【用户约定】`、`【性能对照设计 4】` |
| PF-002-02 | 批量传统反射调用 | `REFLECT` 用预热后的 `Method.invoke` 遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-04 | 批量 MethodHandle 调用 | `METHODHANDLE` 用 `invokeExact` 遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-05 | 批量 ByteBean Accessor 调用 | `BYTEBEAN` 用 `MethodAccessors` 按索引遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-07 | ReflectASM 方法调用 | `REFLECTASM` 在主规模基准用 `MethodAccess` 按索引遍历全部 getter / setter，setter 复用预分配参数数组并统一回读 | 与 `DIRECT` 行为一致 | `【用户约定】`、`【性能对照设计 4】` |
| PF-002-08 | 五参数方法调用 | 规模 N = 100 的实体上调用 `setFiveFields`，五类方式共用同一 `Object[]` 入参与同一批目标字段，写后统一 `VarHandle` 回读；一次基准调用只触发一次方法调用 | 各路径写入同一状态，不抛异常 | `【用户约定】`、`【性能对照设计 4、5】` |

---

## 三、结果报告

实测数据与结论不在本文档记录，见独立的性能测试报告（按命名规则建立 `性能报告/MethodInvokerJMH性能报告.md`）；本文档只维护用例定义与判定标准。
