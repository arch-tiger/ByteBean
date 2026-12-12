# FieldRawInvoker JMH 性能基准用例

> 本文档只覆盖字段域的机制层基准（`PF-008`），与 API 层基准 `FieldInvokerJMH性能基准用例.md`（`PF-001`）**分层独立**，数据不得跨层比较或计算比值。
> 分层口径与公平性写法以 `../性能基准/性能对照设计.md` §8 为准；组织约束以 `../../工程规范.md` 3.4 节为准。

---

## 〇、公共约定

### 0.1 编写依据

| 标注 | 含义 |
| :--- | :--- |
| `【用户约定】` | 本次明确要求纳入对比的访问方式 |
| `【工程规范】` | `../../工程规范.md` 3.4 节对 jmh 基准的约束 |
| `【性能对照设计】` | `性能对照设计.md` 的规模映射、对照维度与 §8 分层口径 |

### 0.2 对比方式

| 代号 | 访问方式 | 被测对象 | 初始化时机 |
| :--- | :--- | :--- | :--- |
| `DIRECT` | 直接调用 getter / setter | 实体字段 `field5` | 方法体内直接调用，理论下界 |
| `REFLECT` | 传统反射 `Field.get` / `Field.set` | 预热后的 `Field` 实例 | `@Setup(Level.Trial)` |
| `VARHANDLE` | JDK `VarHandle.get` / `set` | 预创建句柄 | `@Setup(Level.Trial)` |
| `REFLECTASM` | ReflectASM `FieldAccess` 按索引读写 | 按名取到的局部索引 | `@Setup(Level.Trial)` |
| `BYTEBEAN_RAW` | ByteBean 裸生成类 `FieldInvoker` | 生成器产出的裸类实例 + 声明类局部索引 | `@Setup(Level.Trial)` |

> 机制层**不含** `BYTEBEAN` 完整 API 路径：完整路径属于 `PF-001`（API 层），跨层比较无意义。

### 0.3 规模与被测点

- 被测点为单个字段 `field5` 的一次读 / 一次写；规模维度沿用 Bean 场景统一字段数 N = 10 / 100，与 API 层共用同型夹具。
- 被测字段为 public `Integer`，满足 ReflectASM 按名取索引的可见性约束。`【性能对照设计 3】`
- 不设 `@Param` 规模矩阵：机制层回答「裸机制开销」，规模由夹具类区分（PF-008 用 N = 100），不重复 `PF-001` 的规模曲线职责。

## 一、基准定义（`PF-008`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-008`：单字段读 / 写，裸调用机制横向对比 |
| 对照基线 | `REFLECT` 为传统基线；`DIRECT` 为理论下界，不参与比值判定 |
| 输入与规模 | N = 100 字段实体，被测字段 `field5`；单字段读、单字段写 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(3 × 3s)`、`@Measurement(3 × 3s)`、`@Fork(2)`、`@State(Scope.Benchmark)` |
| 判定标准 | `BYTEBEAN_RAW` 相对 `REFLECT`、`VARHANDLE`、`REFLECTASM` 的比值区间在运行报告登记 |

## 二、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-008-01 | 裸字节码头调用读 | `BYTEBEAN_RAW` 用裸 `FieldInvoker.get` 按声明类局部索引读字段 | 与 `DIRECT` 读到相同值，不抛异常 | `【性能对照设计 8】` |
| PF-008-02 | 裸字节码头调用写 | `BYTEBEAN_RAW` 用裸 `FieldInvoker.set` 写字段，统一 `VarHandle` 回读交给 `Blackhole` | 字段值更新，不抛异常 | `【性能对照设计 4、8】` |
| PF-008-03 | 反射基线读 / 写 | `REFLECT` 用预热后的 `Field` 读写同一字段 | 与 `DIRECT` 读到相同值 | `【性能对照设计 8】` |
| PF-008-04 | VarHandle 读 / 写 | `VARHANDLE` 用预解析句柄读写同一字段 | 与 `DIRECT` 读到相同值 | `【性能对照设计 8】` |
| PF-008-05 | ReflectASM 读 / 写 | `REFLECTASM` 按预解析索引读写同一字段 | 与 `DIRECT` 读到相同值 | `【性能对照设计 8】` |
| PF-008-06 | 直接调用理论下界 | `DIRECT` 调用 getter / setter，仅作参考标尺 | 字段值正确 | `【性能对照设计 4、8】` |

## 三、结果报告

实测数据与结论不在本文档记录，见独立的性能测试报告；本文档只维护用例定义与判定标准。**机制层结果不得与 `PF-001` API 层结果直接比较**——两者被测路径不同（裸机制 vs 完整 API），差值即聚合层的功能开销，须分层陈述。