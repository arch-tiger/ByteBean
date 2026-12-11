# ConstructorInvoker JMH 性能基准用例

> 本文档只覆盖构造器实例化域的 JMH 基准（`PF-003`，含无参构造补充点），与功能测试用例文档 **完全分离**，也不与其他域的性能基准混写。
> 组织与编写约束以 `../../工程规范.md` 3.4 节为准；基准代码只负责可复现地测量，不承担正确性验证（正确性由 `FT` / `EB` / `DF` 保证）。

---

## 〇、公共约定

### 0.1 编写依据

| 标注 | 含义 |
| :--- | :--- |
| `【用户约定】` | 本次明确要求纳入对比的访问方式 |
| `【工程规范】` | `../../工程规范.md` 3.4 节对 jmh 基准的约束 |
| `【设计规范】` | `core/规范/` 下的策略阈值与缓存机制说明；README 仅作架构背景、不作为规则依据 |

### 0.2 对比方式

| 代号 | 访问方式 | 初始化时机 |
| :--- | :--- | :--- |
| `DIRECT` | 直接 `new` 构造器（编译期静态绑定） | `@Setup` 无需准备，方法体内直接调用 |
| `REFLECT` | 传统反射 `Constructor.newInstance` | `@Setup(Level.Trial)` 一次性 `setAccessible(true)` |
| `METHODHANDLE` | JDK 9+ `MethodHandle.findConstructor` | `@Setup` 用 `lookup.findConstructor` 创建句柄 |
| `REFLECTASM` | ReflectASM `ConstructorAccess` | `@Setup` 用 `ConstructorAccess.get(Class)` 创建，仅无参构造点适用 |
| `BYTEBEAN` | ByteBean `ConstructorAccessors` | `@Setup` 由 `of(Class)` 创建并按参数类型定位索引 |

> **不设 `VARHANDLE` 行**：`VarHandle` 只能读写字段，不能创建实例。本基准只测量「创建对象」的速度，不纳入字段访问方式。

> **REFLECTASM 适用范围**：ReflectASM 的 `ConstructorAccess` 只支持无参构造，故 `REFLECTASM` 仅在无参构造补充点接入；N 参数基准（10 / 100 / 200 / 250）延续四类对照，不纳入该方式。`【性能对照设计 3】`

### 0.3 输入规模

按 Bean 场景统一字段数 N 取代表点：`10 / 100 / 200 / 250`（构造器参数数 = N，对应 record 组件数），与字段域、方法域（2N）共用同一 N。250 逼近 JVM 实例方法 254 参数上限，是可行上沿；各规模点的参数数组 `1..N` 在 `@Setup` 中准备一次并复用。`【工程规范 3.4.3】`

**不单独建立 record 基准**：N 参数构造基准即代表 record 的规范构造路径（record 的构造器入参就是组件列表，组件数 = 字段数），record 的字段 / 方法访问由字段域、方法域基准覆盖，构造器域不再重复测一遍。

### 0.4 公平性约定与基准编写约束

- **统一输入源**：四种方式共用同一个 `Object[] arguments`（N 个装箱 Integer，N = 10 / 100 / 200 / 250）；直接调用路径也逐项强转拆箱，保证「一次只变一个变量」——变的只有调用机制本身。`【工程规范】`
- **消费对象状态**：所有路径都消费实例的 `sum` 字段，而不是只消费对象引用，强制 JIT 完成构造与字段计算，避免直接调用被标量替换优化成近乎零成本。`【工程规范】`
- **MethodHandle 正常用法**：用预生成的 `asSpreader(Object[].class, N)` + `invokeExact`，不用 `invokeWithArguments` 这种最慢的调用形式。`【工程规范】`
- 输入数据通过 `@State` 承载；准备与清理放入 `@Setup` / `@TearDown`，基准方法内禁止断言、日志、文件 / 网络 IO 与临时对象构造。`【工程规范】`

### 0.5 公平性口径

- **DIRECT 为理论下界**：`new` 构造器是编译期静态绑定的理想值，参数从共享 `Object[]` 逐项拆箱与其他路径同口径，但调用点静态已知、可内联；只作参考标尺，不作对等实现。`【性能对照设计 4】`
- **统一状态消费**：所有路径构造完成后用同一个 `sum` 字段句柄回读交给 `Blackhole`，强制 JIT 完成构造与字段计算，避免 DIRECT 路径被标量替换成近乎零成本。`【性能对照设计 4】`

---

## 一、基准定义（`PF-003`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-003`：N 参数构造器实例化（N = 10 / 100 / 200 / 250），四类方式横向对比 |
| 对照基线 | `DIRECT`（直接 `new`）为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | benchmarks 自维护的手写构造器实体，构造器接收 N 个 `int` 参数 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(3 × 3s)`、`@Measurement(3 × 3s)`、`@Fork(3)`、`@State(Scope.Benchmark)` |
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
