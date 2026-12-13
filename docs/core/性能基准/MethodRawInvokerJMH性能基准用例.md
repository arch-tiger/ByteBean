# MethodRawInvoker JMH 性能基准用例

> 本文档只覆盖方法域的机制层基准（`PF-009`），与 API 层基准 `MethodInvokerJMH性能基准用例.md`（`PF-002`）**分层独立**，数据不得跨层比较或计算比值。
> 分层口径与公平性写法以 `性能对照设计.md` §8 为准；组织约束以 `../../工程规范.md` 3.4 节为准。

---

## 〇、公共约定

### 0.1 对比方式

| 代号 | 访问方式 | 初始化时机 |
| :--- | :--- | :--- |
| `DIRECT` | 直接调用 getter / setter（编译期静态绑定，理论下界） | 方法体内直接调用 |
| `REFLECT` | 传统反射 `Method.invoke` | `@Setup` 一次性解析方法并预分配参数数组 |
| `METHODHANDLE` | `MethodHandle.invokeExact` | `@Setup` 用 `unreflect` + `asType` 创建句柄 |
| `REFLECTASM` | ReflectASM `MethodAccess` 按索引调用 | `@Setup` 创建并取桶内索引 |
| `BYTEBEAN_RAW` | ByteBean 裸生成类 `MethodInvoker` | `@Setup` 用生成器取得裸类实例并按声明类局部口径解析索引 |

### 0.2 公平性口径

- **同构单次调用**：一次基准只调用一次 getter / setter，与 `PF-002` 的批量遍历形态不同；机制层只回答「一次分派调用的裸开销」，不叠加循环规模。
- **裸类构造**：`BYTEBEAN_RAW` 经 `MethodByteCodeInvokerGenerator.generateClass` 取得裸 `MethodInvoker`，其方法体只含实例 `checkcast` + `tableswitch` 分派，不经过 `MethodAccessors` 的统一索引路由、入口归属校验与 `ClassCastException` 包装。索引在 `@Setup` 按声明类局部口径解析，不在热路径换算。`【性能对照设计 8】`
- **参数数组预分配**：`REFLECT` 与 `REFLECTASM` 复用 `@Setup` 预分配的 `Object[]`，避免 varargs 分配计入机制差异。`【性能对照设计 4】`
- **统一回读口径**：所有 setter 路径写后用同一批预解析 `VarHandle` 回读字段交给 `Blackhole`，各路径读回开销一致。`【性能对照设计 4】`
- **被测字段可见性**：夹具字段为 public，ReflectASM 可访问；机制层不测私有字段能力（该能力属于 API 层功能，非机制开销）。`【性能对照设计 3】`

## 一、基准定义（`PF-009`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-009`：单次 getter / setter 调用，裸调用机制横向对比 |
| 对照基线 | `REFLECT` 为传统基线；`DIRECT` 为理论下界，不参与比值判定 |
| 输入与规模 | N = 100 字段实体（2N 方法），被测方法 `getField5` / `setField5` |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 判定标准 | `BYTEBEAN_RAW` 相对 `REFLECT`、`METHODHANDLE`、`REFLECTASM` 的比值区间在运行报告登记 |

## 二、用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-009-01 | 裸字节码头调用读 | `BYTEBEAN_RAW` 用裸 `MethodInvoker.invoke(int, Object)` 调用 getter | 与 `DIRECT` 读到相同值，不抛异常 | `【性能对照设计 8】` |
| PF-009-02 | 裸字节码头调用写 | `BYTEBEAN_RAW` 用裸 `MethodInvoker.invoke1` 调用 setter，统一 `VarHandle` 回读 | 字段值更新，不抛异常 | `【性能对照设计 4、8】` |
| PF-009-03 | 反射基线读 / 写 | `REFLECT` 用预热后的 `Method.invoke` 与预分配参数数组 | 与 `DIRECT` 行为一致 | `【性能对照设计 8】` |
| PF-009-04 | MethodHandle 读 / 写 | `METHODHANDLE` 用 `invokeExact` 调用 | 与 `DIRECT` 行为一致 | `【性能对照设计 8】` |
| PF-009-05 | ReflectASM 读 / 写 | `REFLECTASM` 按预解析索引调用 | 与 `DIRECT` 行为一致 | `【性能对照设计 8】` |
| PF-009-06 | 直接调用理论下界 | `DIRECT` 调用 getter / setter，仅作参考标尺 | 字段值正确 | `【性能对照设计 4、8】` |

## 三、结果报告

实测数据与结论不在本文档记录，见独立的性能测试报告；本文档只维护用例定义与判定标准。**机制层结果不得与 `PF-002` API 层结果直接比较**——差值即 `MethodAccessors` 的统一索引路由、入口归属校验与异常包装等生产级功能开销，须分层陈述。