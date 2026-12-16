# FieldInvoker JMH 性能基准用例

> 本文档只覆盖字段访问域的 **API 层** JMH 基准（`PF-001`）：ByteBean 侧测完整 `FieldAccessors` 对外入口，含统一索引路由与边界校验等生产级功能开销。机制层（裸生成类）见 `FieldRawInvokerJMH性能基准用例.md`（`PF-008`），两层数据不得比较。
> 本文档与功能测试用例文档 `../测试用例/FieldInvoker测试用例.md` **完全分离**，也不与其他域的性能基准混写。
> 组织与编写约束以 `../规范` 第 4 节为准；基准代码只负责可复现地测量，不承担正确性验证（正确性由 `FT` / `EB` / `DF` 保证）。

---

## 〇、公共约定

编写依据、规模与标签、场景模式、编写与公平性约束、运行命令、判定口径统一见 [`性能对照设计.md`](./性能对照设计.md) §10，本文不复述。

**本基准例外登记**：

- 被测字段可见性：ReflectASM `FieldAccess` 按名取索引依赖字段可见，被测字段 `field5`（Integer）与 `primitiveField5`（int）在夹具中声明为 public，四类外部实现与直接调用读写同一字段。`【性能对照设计 3】`
- 场景到基准类：单字段固定读 / 写 `FieldInvoker{N}`、批量遍历全部字段 `FieldInvokerAll{N}`、Zipf 热点集中 `FieldInvokerZipf{N}`；Zipf 排除 `DIRECT`，参数为形状 `s=1.0`、pattern 长度 `10000`、固定种子。
- 规模只取代表点 `10 / 30 / 50 / 100`（10 小区、30 中区、50 临界区、100 上限）；阈值附近的回归对照由 `PF-019`（[`ShardThresholdJMH性能基准用例.md`](./ShardThresholdJMH性能基准用例.md)）单独覆盖。`【工程规范 3.4.3】`
- `VARHANDLE` 句柄由 `VarHandleHolder` 内部 `static final VarHandle` 承载（`privateLookupIn` + `findVarHandle`）。

---

## 一、基准定义（`PF-001`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-001`：单字段读 / 写，五种访问方式横向对比；含 Integer（引用类型）与 int（基本类型）两套平行基准 |
| 对照基线 | `DIRECT`（直接调用）为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | N 字段实体（N = 10 / 30 / 50 / 100），Integer 字段名 `field5`、int 字段名 `primitiveField5`；各字段单读、单写 |
| 指标 | 平均耗时（ns/op），主指标；吞吐仅作辅助 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记；不写绝对耗时作为跨环境硬指标；**int 特化路径** ByteBean `getInt` 应明显快于 Integer 引用路径（省一次装箱） |

---

## 二、用例清单

### Integer 字段（引用类型，PF-001-01 ~ PF-001-07）

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-001-01 | 单字段直接读 | `DIRECT` 调用实体 getter，返回值由 JMH 消费 | 得到字段当前值，不抛异常 | `【用户约定】` |
| PF-001-02 | 单字段直接写 | `DIRECT` 调用实体 setter，同 getter 回读并返回 | 字段值更新，返回写入值，不抛异常 | `【用户约定】`、同族回读口径 |
| PF-001-03 | 传统反射读 / 写 | `REFLECT` 用预热后的 `Field` 实例读写；写后同一个 `Field.get` 回读 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】` |
| PF-001-04 | ReflectASM 读 / 写 | `REFLECTASM` 用 `FieldAccess` 按预解析索引读写，写后同一实例回读 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】`、同族回读口径 |
| PF-001-05 | VarHandle 读 / 写 | `VARHANDLE` 用 `VarHandleHolder` 内的 `static final` 句柄读写，写后同一句柄回读 | 与 `DIRECT` 读到相同值，不抛异常；**VarHandle 应逼近 DIRECT，不再垫底** | `【用户约定】`、VarHandle static final |
| PF-001-07 | ByteBean Accessor 读 / 写 | `BYTEBEAN` 用 `FieldAccessors` 按索引读写，写后同一访问器回读 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】`、同族回读口径 |

### int 字段（基本类型，PF-001-09 ~ PF-001-12，新增 2026-12-13）

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-001-09 | int 字段直接读 / 写 | `DIRECT` 调用实体的 `getPrimitiveField5()` / `setPrimitiveField5(int)`；写后同 getter 回读 | 与 Integer 路径的 DIRECT 同量级，int 自动装箱为 Object 返回 | `【用户约定】` |
| PF-001-10 | int 字段传统反射读 / 写 | `REFLECT` 用预热后的 `Field` 实例对 int 字段读写；写后同一个 `Field.get` 回读（自动装箱） | 反射 `Field.get` 对 int 自动装箱为 Integer；如实记录装箱成本 | `【用户约定】` |
| PF-001-11 | int 字段 VarHandle 读 / 写 | `VARHANDLE` 用 `VarHandleHolder` 内的 `static final` 句柄读写 int 字段；写后同一句柄回读 | 句柄直接返回 int 基本类型；应逼近 DIRECT int 读 | `【用户约定】`、VarHandle static final |
| PF-001-12 | int 字段 ByteBean 特化读 / 写 | `BYTEBEAN` 用 `FieldAccessors.getInt` / `setInt` 特化 API，索引由 `getterIndexOfNameAndType("primitiveField5", int.class)` 取得；写后同一访问器 `getInt` 回读 | **ByteBean int 特化应明显快于 Integer 引用路径**（省一次装箱）；且接近 DIRECT int 读 | `【用户约定】`、ByteBean 特化路径验证 |

---

## 三、结果报告

实测数据与结论不在本文档记录，见独立的性能测试报告（按命名规则建立 `性能报告/FieldInvokerJMH性能报告.md`）；本文档只维护用例定义与判定标准。
