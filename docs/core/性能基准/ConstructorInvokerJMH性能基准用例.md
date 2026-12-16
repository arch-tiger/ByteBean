# ConstructorInvoker JMH 性能基准用例

> 本文档只覆盖构造器实例化域的 JMH 基准（`PF-003`，含无参构造补充点），与功能测试用例文档 **完全分离**，也不与其他域的性能基准混写。
> 组织与编写约束以 `../../工程规范.md` 3.4 节为准；基准代码只负责可复现地测量，不承担正确性验证（正确性由 `FT` / `EB` / `DF` 保证）。

---

## 〇、公共约定

编写依据、规模与标签、场景模式、编写与公平性约束、运行命令、判定口径统一见 [`性能对照设计.md`](./性能对照设计.md) §10，本文不复述。

**本基准例外登记**：

- 不设 `VARHANDLE` 行：`VarHandle` 只能读写字段，不能创建实例。
- `REFLECTASM` 适用范围：`ConstructorAccess` 只支持无参构造，故仅在无参构造补充点接入；N 参数基准（10 / 30 / 50 / 100）延续四类对照。`【性能对照设计 3】`
- 两个规模维度不混用：`ConstructorInvoker{N}` 为 N 参数单构造器（record 场景），`ConstructorOverloadInvoker{N}` / `ConstructorOverloadInvokerZipf{N}` 为 N 个重载构造器（tableswitch 调度与分片）；两组共用规模点 `10 / 30 / 50 / 100`。
- Overload / Zipf 基准经 `ConstructorAccessors` 走当前生产生成策略，不固定某一分片实现。
- 四条路径共用同一个 `Object[] arguments`（N 个装箱 `Integer`），`DIRECT` 也逐项强转拆箱；所有路径消费实例的 `sum` 字段，避免直接调用被标量替换成近乎零成本。
- `METHODHANDLE` 用预生成的 `asSpreader(Object[].class, N)` + `invokeExact`，不用 `invokeWithArguments`。

---

## 一、基准定义（`PF-003`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-003`：N 参数构造器实例化（N = 10 / 30 / 50 / 100），四类方式横向对比 |
| 对照基线 | `DIRECT`（直接 `new`）为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | benchmarks 自维护的手写构造器实体，构造器接收 N 个 `int` 参数 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记；不写绝对耗时作为跨环境硬指标 |

### 无参构造补充点

在 N 参数基准之外单列无参构造基准，承接 `REFLECTASM` 这一仅在无参形态可用的对照方式，使构造器域覆盖五类对照。

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-003` 无参补充点：无参构造实例化，五类方式横向对比（DIRECT / REFLECT / METHODHANDLE / REFLECTASM / BYTEBEAN） |
| 输入 | 无参构造夹具 `ConstructorNoArgEntity`，构造器写入可回读的 `sum` 字段 |
| 对照基线 | `DIRECT`（直接 `new`）为主基线；`REFLECT` 为传统基线 |
| 指标 / JMH 配置 | 与 N 参数基准一致：平均耗时（ns/op）、`AverageTime`、`NANOSECONDS`、`@State(Scope.Benchmark)` |
| 判定标准 | 同上；`REFLECTASM` 与 `BYTEBEAN` 相对 `DIRECT` 的比值在区间内登记，不作绝对耗时硬指标 |

---

## 二、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-003-01 | N 参数直接构造 | `DIRECT` 从共用 `Object[]` 逐项取参并强转，调用手写实体构造器，`Blackhole` 消费 `sum` | 实例创建成功，不抛异常 | `【用户约定】` |
| PF-003-02 | 传统反射构造 | `REFLECT` 用预解析的 `Constructor.newInstance(arguments)` | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |
| PF-003-03 | ReflectASM 无参构造 | `REFLECTASM` 用 `ConstructorAccess.newInstance()` 创建无参实例，`Blackhole` 消费 `sum` | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】`、`【性能对照设计 3】` |
| PF-003-04 | MethodHandle 构造 | `METHODHANDLE` 用预生成的 `asSpreader` + `invokeExact` 调用 | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |
| PF-003-05 | ByteBean Accessor 构造 | `BYTEBEAN` 用 `ConstructorAccessors` 按参数类型索引实例化 | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |

---

## 三、结果报告

实测数据与结论不在本文档记录，见独立的性能测试报告 `性能报告/ConstructorInvokerJMH性能报告.md`。本文档只维护用例定义与判定标准。
