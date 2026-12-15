# FieldInvoker JMH 性能基准用例

> 本文档只覆盖字段访问域的 **API 层** JMH 基准（`PF-001`）：ByteBean 侧测完整 `FieldAccessors` 对外入口，含统一索引路由与边界校验等生产级功能开销。机制层（裸生成类）见 `FieldRawInvokerJMH性能基准用例.md`（`PF-008`），两层数据不得比较。
> 本文档与功能测试用例文档 `../测试用例/FieldInvoker测试用例.md` **完全分离**，也不与其他域的性能基准混写。
> 组织与编写约束以 `../规范` 第 4 节为准；基准代码只负责可复现地测量，不承担正确性验证（正确性由 `FT` / `EB` / `DF` 保证）。

---

## 〇、公共约定

### 0.1 编写依据

| 标注 | 含义 |
| :--- | :--- |
| `【用户约定】` | 本次明确要求纳入对比的五种访问方式 |
| `【工程规范】` | `../../工程规范.md` 3.4 节对 jmh 基准的约束 |
| `【设计规范】` | `core/规范/` 下的策略阈值与缓存机制说明；README 仅作架构背景、不作为规则依据 |

### 0.2 对比方式（含例外登记）

| 代号 | 访问方式 | 初始化时机 |
| :--- | :--- | :--- |
| `DIRECT` | 直接调用实体 getter / setter（编译期静态绑定） | `@Setup` 无需准备，方法体内直接调用 |
| `REFLECT` | 传统反射 `Field.get` / `Field.set` | `@Setup(Level.Trial)` 一次性 `setAccessible(true)` |
| `VARHANDLE` | JDK 9+ `VarHandle.get` / `set` | **静态持有类**：`VarHandleHolder` 内部 `static final VarHandle` + `privateLookupIn` + `findVarHandle`，类首次加载时初始化，拿回 JIT 编译期常量快路径 |
| `REFLECTASM` | ReflectASM `FieldAccess` 按索引读写 | `@Setup` 用 `FieldAccess.get(Class)` 创建并按字段名取索引 |
| `BYTEBEAN` | ByteBean `FieldAccessors` | `@Setup` 由 `of(Class)` 创建并缓存索引 |

> **被测字段可见性**：ReflectASM `FieldAccess` 按名取索引依赖字段可见，被测字段 `field5`（Integer，引用类型）与 `primitiveField5`（int，基本类型）在夹具中声明为 public，四类外部实现与直接调用读写同一字段。`【性能对照设计 3】`

### 0.3 规模维度

按 Bean 场景统一字段数 N 取代表点：**`10 / 30 / 50 / 100`**（30 为中间补全点），与构造器参数数（N）、方法数（2N）共用同一 N，便于三域横向对照；10 为小区、30 为中区、50 为临界区、100 为上限。阈值附近的密集扫描由 `PF-006`（`FieldInvokerDegradeScoreBenchmark`）单独覆盖。`【工程规范 3.4.3】`

### 0.4 场景模式

字段域基准覆盖三种访问模式（定义见 `性能对照设计.md §9`）：

| 场景 | 基准类 | 回答的问题 |
| :--- | :--- | :--- |
| 单字段固定读/写 | `FieldInvoker{N}`（原有） | 热点路径上限性能，JIT 可彻底内联 |
| 批量遍历全部字段 | `FieldInvokerAll{N}`（2026-12-14 新增） | tableswitch 所有分支的平均开销 |
| Zipf 热点集中 | `FieldInvokerZipf{N}`（2026-12-14 新增） | 真实业务场景（AOP/工厂）下的性能 |

Zipf 场景排除 DIRECT，其余对照维度（REFLECT / VARHANDLE / REFLECTASM / BYTEBEAN）全部参与。Zipf 参数：形状 `s=1.0`、pattern 长度 `10000`、固定种子。

### 0.5 基准编写约束

- 输入数据通过 `@State` 承载；基准方法直接返回结果值由 JMH 消费，避免 JIT 常量折叠与死代码消除，无需 `Blackhole`。`【工程规范】`
- 一次只变一个变量：同一基准点内，五种方式的输入字段、规模、JMH 配置完全相同。`【工程规范】`
- 基准方法内禁止断言、日志、文件 / 网络 IO 与临时对象构造；准备与清理放入 `@Setup` / `@TearDown`。`【工程规范】`
- 读基准返回字段值本身；写基准写入后用**与写入完全相同的访问方式**回读字段值并作为返回值，禁止跨族（如 DIRECT 写用 VarHandle 回读）、禁止引入与被测访问路径无关的开销。

### 0.5 公平性口径

- **DIRECT 为理论下界**：直接 getter / setter 是编译期静态绑定的理想值，业务运行期拿不到；只作参考标尺，不作对等实现。其方法体可展开、可被内联与常量传播，属此类比对的固有特征。`【性能对照设计 4】`
- **目标字段初始化**：被测字段在 `@Setup` 中赋非 `null` / 非零初始值；读基准消费真实字段状态，避免全 `null` / 全零被常量折叠。所有路径读同一份状态。`【性能对照设计 4】`
- **同族回读口径**（2026-12-13 修正）：写基准写入后，**每条路径只用自己这一族的访问方式回读**并返回结果（DIRECT 写 → DIRECT getter 回读，REFLECT 写 → REFLECT Field.get 回读，VARHANDLE 写 → VARHANDLE 回读，REFLECTASM 写 → 同一 FieldAccess.get 回读，BYTEBEAN 写 → 同一 FieldAccessors.get 回读）。旧版用同一 `readBackHandle`（非 final 实例 VarHandle）跨族统一回读，把约 3ns 的 VarHandle 读成本注入到全部 set，导致 directSet 虚高、set 组挤在同一区间，已删除。
- **索引预解析**：ReflectASM 的字段索引、ByteBean 的统一索引均在 `@Setup` 中解析一次，索引无效时初始化阶段快速失败；基准方法内只按索引读写。`【性能对照设计 4】`
- **VarHandle 走 static final**（2026-12-13 修正）：VARHANDLE 路径的句柄不再是 `@State` 非 final 实例字段（JIT 无法视为编译期常量，只能走签名多态慢路径），改由 `VarHandleHolder` 内部 `static final VarHandle` 承载，类首次加载时初始化，拿回快路径。

---

## 一、基准定义（`PF-001`）

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-001`：单字段读 / 写，五种访问方式横向对比；含 Integer（引用类型）与 int（基本类型）两套平行基准 |
| 对照基线 | `DIRECT`（直接调用）为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | N 字段实体（N = 10 / 30 / 50 / 100），Integer 字段名 `field5`、int 字段名 `primitiveField5`；各字段单读、单写 |
| 指标 | 平均耗时（ns/op），主指标；吞吐仅作辅助 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | Temurin 17.0.21.1、JMH 1.37、Byte Buddy 1.18.17、Apple M3（8 核）、macOS 27.2.1 |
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
