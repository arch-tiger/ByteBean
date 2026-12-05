# FieldInvoker JMH 性能基准用例

> 本文档只覆盖字段访问域的 JMH 基准（`PF-001`），与功能测试用例文档 `../测试用例/FieldInvoker测试用例.md` **完全分离**，也不与其他域的性能基准混写。
> 组织与编写约束以 `../规范` 第 4 节为准；基准代码只负责可复现地测量，不承担正确性验证（正确性由 `FT` / `EB` / `DF` 保证）。

---

## 〇、公共约定

### 0.1 编写依据

| 标注 | 含义 |
| :--- | :--- |
| `【用户约定】` | 本次明确要求纳入对比的六种访问方式 |
| `【测试规范】` | `../../测试规范.md` 第 4 节对 jmh 基准的约束 |
| `【README·架构】` | README 中的策略阈值与缓存机制说明 |

### 0.2 对比方式（含例外登记）

| 代号 | 访问方式 | 初始化时机 |
| :--- | :--- | :--- |
| `DIRECT` | 直接调用实体 getter / setter（编译期静态绑定） | `@Setup` 无需准备，方法体内直接调用 |
| `REFLECT` | 传统反射 `Field.get` / `Field.set` | `@Setup(Level.Trial)` 一次性 `setAccessible(true)` |
| `HUTOOL` | Hutool `ReflectUtil.getFieldValue` / `setFieldValue` | `@Setup` 准备字段名或字段对象 |
| `VARHANDLE` | JDK 9+ `VarHandle.get` / `set` | `@Setup` 用 `privateLookupIn` + `findVarHandle` 创建句柄 |
| `METHODHANDLE` | JDK 9+ `MethodHandle` 调用 getter / setter | `@Setup` 用 `lookup.unreflect` 或 `findVirtual` 创建句柄 |
| `BYTEBEAN` | ByteBean `FieldAccessors` | `@Setup` 由 `of(Class)` 创建并缓存索引 |
| `REFLECTASM` | ReflectASM `FieldAccess` 字段读写 | 本域暂未接入，见下方例外登记 |

> **例外登记**：规范要求 ByteBean 性能对比基准覆盖六类对照，其中 ReflectASM 字段访问（`FieldAccess`）本域暂未接入；PF-001 规模分区基准仍按前六类对比，ReflectASM 对照由方法域多参数代表点 `MethodInvoker100ManyParameterBenchmark` / `MethodInvoker1000ManyParameterBenchmark` 覆盖。待字段域接入 `FieldAccess` 后补测并移除本例外。`【测试规范》4.4】`

### 0.3 规模维度

按 Bean 场景统一字段数 N 取代表点：`10 / 100 / 200 / 250`，与构造器参数数（N）、方法数（2N）共用同一 N，便于三域横向对照；10 为小区、100 为中区、200 为方法域字节码上沿、250 为方法域回退区代表点。原 465 / 1000 超出 JVM 254 构造器参数槽上限，不再进入横向对照，其策略拐点由 `PF-006`（`FieldInvokerDegradeScoreBenchmark`）单独覆盖。`【测试规范》4.2.1】`

### 0.4 基准编写约束

- 输入数据通过 `@State` 承载，结果用 `Blackhole.consume` 消费，避免 JIT 常量折叠与死代码消除。`【测试规范】`
- 一次只变一个变量：同一基准点内，六种方式的输入字段、规模、JMH 配置完全相同。`【测试规范】`
- 基准方法内禁止断言、日志、文件 / 网络 IO 与临时对象构造；准备与清理放入 `@Setup` / `@TearDown`。`【测试规范】`
- 有返回值的基准直接返回由 JMH 消费；无返回值的基准接收 `Blackhole` 参数消费写入结果。

---

## 一、基准定义（`PF-001`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-001`：单字段读 / 写，六种访问方式横向对比 |
| 对照基线 | `DIRECT`（直接调用）为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | 动态生成的 N 字段实体（N = 10 / 100 / 200 / 250），字段名 `field5`；单字段读、单字段写 |
| 指标 | 平均耗时（ns/op），主指标；吞吐仅作辅助 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(3 × 3s)`、`@Measurement(3 × 3s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17、Hutool 5.8.42；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记；不写绝对耗时作为跨环境硬指标 |

---

## 二、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-001-01 | 单字段直接读 | `DIRECT` 调用实体 getter，`Blackhole` 消费返回值 | 得到字段当前值，不抛异常 | `【用户约定】` |
| PF-001-02 | 单字段直接写 | `DIRECT` 调用实体 setter，`Blackhole` 消费实体引用 | 字段值更新，不抛异常 | `【用户约定】` |
| PF-001-03 | 传统反射读 / 写 | `REFLECT` 用预热后的 `Field` 实例读写 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】` |
| PF-001-04 | Hutool 反射读 / 写 | `HUTOOL` 用 `ReflectUtil` 按字段名读写 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】` |
| PF-001-05 | VarHandle 读 / 写 | `VARHANDLE` 用 `@Setup` 创建的句柄读写 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】` |
| PF-001-06 | MethodHandle 读 / 写 | `METHODHANDLE` 用 `invokeExact` 调用 getter / setter | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】` |
| PF-001-07 | ByteBean Accessor 读 / 写 | `BYTEBEAN` 用 `FieldAccessors` 按索引读写 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】` |
| PF-001-08 | 规模区间边界一致 | 同一基准方法在 N = 200（方法域字节码上沿）与 N = 250（方法域回退区，构造器逼近 JVM 参数槽上限）下各跑一轮 | 六种方式均正常完成，无异常，索引不越界 | `【测试规范》4.2.1】` |

---

## 三、结果报告

实测数据与结论不在本文档记录。首次运行后建立独立的性能测试报告文档 ``，本文档只维护用例定义与判定标准。
