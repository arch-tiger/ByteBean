# MethodInvoker JMH 性能基准用例

> 本文档只覆盖方法调用域的 JMH 基准（`PF-002`），与功能测试用例文档 **完全分离**，也不与其他域的性能基准混写。
> 组织与编写约束以 `../../测试规范.md` 第 4 节为准；基准代码只负责可复现地测量，不承担正确性验证（正确性由 `FT` / `EB` / `DF` 保证）。

---

## 〇、公共约定

### 0.1 编写依据

| 标注 | 含义 |
| :--- | :--- |
| `【用户约定】` | 本次明确要求纳入对比的访问方式 |
| `【测试规范】` | `../../测试规范.md` 第 4 节对 jmh 基准的约束 |
| `【README·架构】` | README 中的策略阈值与缓存机制说明 |

### 0.2 对比方式

| 代号 | 访问方式 | 是否参与比值判定 | 初始化时机 |
| :--- | :--- | :--- | :--- |
| `DIRECT` | 直接调用 getter / setter（编译期静态绑定） | ✅ 主基线 | `@Setup` 无需准备，方法体内直接调用 |
| `REFLECT` | 传统反射 `Method.invoke` | ✅ 传统基线 | `@Setup(Level.Trial)` 一次性解析方法 |
| `HUTOOL` | Hutool `ReflectUtil.invoke` | ✅ | `@Setup` 准备方法对象 |
| `METHODHANDLE` | JDK 9+ `MethodHandle.invokeExact` | ✅ | `@Setup` 用 `lookup.unreflect` 创建句柄 |
| `REFLECTASM` | ReflectASM `MethodAccess` 按索引调用 | ✅ | `@Setup` 用 `MethodAccess.get` 创建并缓存索引 |
| `BYTEBEAN` | ByteBean `MethodAccessors` | ✅ | `@Setup` 由 `of(Class)` 创建并缓存索引 |
| `VARHANDLE` | JDK 9+ `VarHandle.get`（字段直读参考） | ❌ 仅作参考值 | `@Setup` 用 `privateLookupIn` + `findVarHandle` 创建句柄 |

> **例外登记**：`VARHANDLE` 只能读写字段，不能调用方法；本域的 `VARHANDLE` 行是「字段直读」基线，用于说明方法调用与字段访问的开销差异，不参与方法调用方式的比值判定。`【测试规范】`允许的间接覆盖方式。
>
> **覆盖说明**：`REFLECTASM` 对照由多参数代表点 `MethodInvoker100ManyParameterBenchmark` / `MethodInvoker1000ManyParameterBenchmark` 及单方法基准 `MethodInvoker1000SingleMethodBenchmark` 提供，主规模分区基准不重复实现。`【测试规范》4.4】`

### 0.3 规模维度

按 Bean 场景统一字段数 N 取代表点：`10 / 100 / 200 / 250`（实际方法数 2N = 20 / 200 / 400 / 500），与字段域、构造器参数数共用同一 N。方法域 score = (53 + 32N) / 58981（N 为字段数，每字段一对 getter/setter、setter 带 1 参数），N ≈ 238 越过 0.13 降级：200 为字节码上沿（score ≈ 0.109），250 为回退区代表点（score ≈ 0.137）。原 1000 超出 JVM 254 构造器参数槽上限，不再进入横向对照；阈值附近的密集扫描由 `PF-004`（`MethodInvokerDegradeScoreBenchmark`）覆盖，本基准不重复。`【测试规范》4.2.1】`

### 0.4 基准编写约束

- 输入数据通过 `@State` 承载，结果用 `Blackhole.consume` 消费，避免 JIT 常量折叠与死代码消除。`【测试规范】`
- 一次只变一个变量：同一基准点内，各方式的输入规模、JMH 配置完全相同。`【测试规范】`
- 基准方法内禁止断言、日志、文件 / 网络 IO 与临时对象构造；准备与清理放入 `@Setup` / `@TearDown`。`【测试规范】`

---

## 一、基准定义（`PF-002`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-002`：批量 getter / setter 调用，访问方式横向对比 |
| 对照基线 | `DIRECT` 为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | 动态生成的 N 字段实体（N = 10 / 100 / 200 / 250，方法数 2N），遍历该实体的全部 `getFieldX` / `setFieldX` 方法 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(3 × 3s)`、`@Measurement(3 × 3s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17、Hutool 5.8.42；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记；`VARHANDLE` 作为字段直读参考值单独记录，不参与方法调用方式的比值判定 |

---

## 二、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-002-01 | 批量方法直接调用 | `DIRECT` 遍历实体全部 getter / setter | 每个方法返回写入值，不抛异常 | `【用户约定】` |
| PF-002-02 | 批量传统反射调用 | `REFLECT` 用预热后的 `Method.invoke` 遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-03 | 批量 Hutool 调用 | `HUTOOL` 用 `ReflectUtil.invoke` 遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-04 | 批量 MethodHandle 调用 | `METHODHANDLE` 用 `invokeExact` 遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-05 | 批量 ByteBean Accessor 调用 | `BYTEBEAN` 用 `MethodAccessors` 按索引遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-06 | VarHandle 字段直读参考 | `VARHANDLE` 按字段名直读全部字段 | 与 `DIRECT` 读到相同值，单独记录不参与方法调用比值 | `【用户约定】` |
| PF-002-07 | ReflectASM 方法调用 | `REFLECTASM` 由独立基准用 `MethodAccess` 按索引调用 | 与 `DIRECT` 行为一致 | `【测试规范》4.4】` |

---

## 三、结果报告

实测数据与结论不在本文档记录。首次运行后建立独立的性能测试报告文档 ``，本文档只维护用例定义与判定标准。
