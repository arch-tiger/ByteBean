# ConstructorInvoker JMH 性能基准用例

> 本文档只覆盖构造器实例化域的 JMH 基准（`PF-003`），与功能测试用例文档**完全分离**，也不与其他域的性能基准混写。
> 组织与编写约束以 `docs/测试规范.md` 第 4 节为准；基准代码只负责可复现地测量，不承担正确性验证（正确性由 `FT` / `EB` / `DF` 保证）。

---

## 〇、公共约定

### 0.1 编写依据

| 标注 | 含义 |
| :--- | :--- |
| `【用户约定】` | 本次明确要求纳入对比的访问方式 |
| `【测试规范】` | `docs/测试规范.md` 第 4 节对 jmh 基准的约束 |
| `【README·架构】` | README 中的策略阈值与缓存机制说明 |

### 0.2 对比方式

| 代号 | 访问方式 | 初始化时机 |
| :--- | :--- | :--- |
| `DIRECT` | 直接 `new` 构造器（编译期静态绑定） | `@Setup` 无需准备，方法体内直接调用 |
| `REFLECT` | 传统反射 `Constructor.newInstance` | `@Setup(Level.Trial)` 一次性 `setAccessible(true)` |
| `HUTOOL` | Hutool `ReflectUtil.newInstance` | `@Setup` 准备参数数组 |
| `METHODHANDLE` | JDK 9+ `MethodHandle.findConstructor` | `@Setup` 用 `lookup.findConstructor` 创建句柄 |
| `BYTEBEAN` | ByteBean `ConstructorAccessors` | `@Setup` 由 `of(Class)` 创建并按参数类型定位索引 |

> **不设 `VARHANDLE` 行**：`VarHandle` 只能读写字段，不能创建实例。本基准只测量「创建对象」的速度，不纳入字段访问方式。

### 0.3 输入规模

固定为 100 参数构造器（`fixtures.entity.Constructor100Entity`），重点观察多参数装箱与参数数组传递的开销。参数数组 `1..100` 在 `@Setup` 中准备一次并复用。

### 0.4 基准编写约束

- 输入数据通过 `@State` 承载，结果用 `Blackhole.consume` 消费，避免 JIT 常量折叠与死代码消除。`【测试规范】`
- 一次只变一个变量：同一基准点内，五种方式的输入参数、JMH 配置完全相同。`【测试规范】`
- 基准方法内禁止断言、日志、文件 / 网络 IO 与临时对象构造；准备与清理放入 `@Setup` / `@TearDown`。`【测试规范】`

---

## 一、基准定义（`PF-003`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-003`：100 参数构造器实例化，五类方式横向对比 |
| 对照基线 | `DIRECT`（直接 `new`）为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | `fixtures.entity.Constructor100Entity`，构造器接收 100 个 `int` 参数 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(3 × 2s)`、`@Measurement(5 × 2s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17、Hutool 5.8.42；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记；不写绝对耗时作为跨环境硬指标 |

---

## 二、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-003-01 | 100 参数直接构造 | `DIRECT` 调用 `new Constructor100Entity(1..100)`，`Blackhole` 消费实例 | 实例创建成功，不抛异常 | `【用户约定】` |
| PF-003-02 | 传统反射构造 | `REFLECT` 用预解析的 `Constructor.newInstance(arguments)` | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |
| PF-003-03 | Hutool 构造 | `HUTOOL` 用 `ReflectUtil.newInstance(Class, arguments)` | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |
| PF-003-04 | MethodHandle 构造 | `METHODHANDLE` 用预绑定的 `findConstructor` 句柄调用 | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |
| PF-003-05 | ByteBean Accessor 构造 | `BYTEBEAN` 用 `ConstructorAccessors` 按参数类型索引实例化 | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |

---

## 三、结果记录

| 日期 | 环境 | 基准点 | 相对基线结果摘要 | 结论 |
| :--- | :--- | :--- | :--- | :--- |
| — | — | — | 首次运行后登记 | — |

> 结果以「相对基线」表述，附必要说明；超出容差区间的异常结果先排查环境抖动，再判定回归。实现或环境变化需更新本表并保留历史记录。`【测试规范】`
