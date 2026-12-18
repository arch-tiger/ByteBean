# 访问器 API 基准

> 依据：`README.md` 与 `docs/core/规范/ai-core设计规范.md`；运行方式见 §1.4。

## 1 对照设计

### 1.1 目录与分层口径

| 类别 | 职责 | 编号 | 目录 |
| :--- | :--- | :--- | :--- |
| 性能对比基准（API 层） | 完整访问器路径的外部横向对照 | `PF-001` 字段、`PF-002` 方法、`PF-003` 构造器 | `benchmarks/core/invoker/<域>/compare/` |
| 受控对照基准 | 同一实现的不同形态 / 不同缓存状态下互相对照，不与外部库横向比 | `PF-010` 索引查询、`PF-011` 访问器构造 | `benchmarks/core/accessor/` |
| 降级评分校准 | 字节码路径与普通回退路径的交叉点，为 `ByteBeanConstant` 的降级阈值提供决策依据；仅内部决策支撑，不对外发布 | `PF-004` 方法、`PF-005` 构造器、`PF-006` 字段 | 对应基准已删除（2026-12-16），仅保留历史记录 |
| 回退阈值回归校准 | 三个回退阈值两侧的字节码路径与回退路径对照，并用 `bytebean.shard.threshold` 开关对照分片前后的布局 | `PF-019` | `benchmarks/core/threshold/` |

- `compare` 与受控对照不得混放：外部对照只属于 `compare`；受控对照只测同一条实现路径的形态差，不作为「相对反射快多少」的证据。
- 受控对照的「改造前」形态以基准内等价仿真实现，不通过回退代码构造；仿真口径与局限写入本文对应小节，比值只作量级参考。
- API 层测 `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors` 完整对外入口，回答「用户实际调用访问器 API 一次有多快」，含统一索引路由、边界校验、继承链转发等生产级功能开销。
- 机制层（`benchmarks/core/invoker/<域>/raw/`，`PF-008` / `PF-009`）与封装后路径对照（`PF-018`）不在本文档范围；两层数据不得比较，也不得跨层计算比值或加速比。

### 1.2 规模映射

规模维度统一以**字段数 N** 为唯一自变量，三域取同一组 N（**10 / 30 / 50 / 100**），禁止各域单独选点。

| 域 | 规模表达 |
| :--- | :--- |
| 字段域（`PF-001`） | N 个字段 |
| 构造器域（`PF-003`） | N 个构造器参数（单构造器）或 N 个重载构造器 |
| 方法域（`PF-002`） | 2N 个方法（N 个 getter + N 个 setter） |

- 30 为中间点，覆盖构造器域单片体估算约 917 字节、方法域 0 参 getter 约 541 字节等临界规模。
- 基准类名中的规模数字统一使用字段数 N；方法域的实际方法数 2N 只在本文用例小节标注，不进类名。
- 构造器域存在**两个独立规模维度**不得混为一谈：参数数（`ConstructorInvoker`）与重载构造器数（`ConstructorOverloadInvoker` / Zipf 系列）。前者测「一个大参数构造器的调用开销」，后者测「多个重载构造器的 `tableswitch` 调度开销与分片效果」。两组 fixture 共用同一 N。
- 统一区间上界受 JVM 成员参数槽上限约束，超出后该规模点不得进入横向对照；落在上界之外的策略拐点由 `PF-019`（§11）覆盖。

### 1.3 必选对照、标签与公平性

性能对比基准至少包含以下五类对照：

1. 直接调用（编译期静态绑定）；
2. 传统反射（`Field.get/set`、`Method.invoke`、`Constructor.newInstance`）；
3. JDK 17 新反射（`VarHandle` 字段读写、`MethodHandle` 方法 / 构造器调用，按被测点选取适用形式）；
4. ReflectASM（`FieldAccess` / `MethodAccess` / `ConstructorAccess`）；
5. ByteBean `Accessors`（`FieldAccessors` / `MethodAccessors` / `ConstructorAccessors`）。

不适用的维度须登记例外并说明理由（各节「例外登记」）。ReflectASM 的 `ConstructorAccess` 只支持无参构造，构造器域以无参构造补充点接入该维度，N 参数基准不纳入。字段域被测字段须为 public 才能被 `FieldAccess` 按名取索引。

标签在 JMH 方法名、CSV 与图表中统一使用下表写法；旧称（`test_MethodHandle_Setter`、`MethodInvokerHelper`、`reflection` 等）不得再出现。

| 标签 | 访问方式 | 适用域 |
| :--- | :--- | :--- |
| `DIRECT` | 编译期静态绑定调用 | 三域；理论下界，不参与比值判定 |
| `REFLECT` | 传统反射 | 三域 |
| `VARHANDLE` | `VarHandle` 字段读写 | 字段域；降级评分与阈值基准中兼作字段域回退路径 |
| `METHODHANDLE` | `MethodHandle` 方法 / 构造器调用 | 方法域、构造器域；降级评分中兼作回退路径 |
| `REFLECTASM` | ReflectASM `FieldAccess` / `MethodAccess` / `ConstructorAccess` | 三域（构造器仅无参补充点） |
| `BYTEBEAN` | `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors`（完整 API 层路径） | 三域 |
| `BYTECODE` | 生成器产出的字节码访问器路径 | 降级评分与阈值基准的被测形态 |

公平性写法：

- **直接调用路径**：不得使用编译期常量而其他路径使用运行时装箱参数，除非在用例中显式声明为理论下界。
- **`Blackhole`**：必须消费对象的**状态字段**，不得只消费对象引用，防止 JIT 将直接调用路径优化成近乎零成本。
- **`MethodHandle`**：使用 `asSpreader` / `invokeExact` 等正常写法，不得用 `invokeWithArguments` 这类带数组解包开销的形式代表其性能。
- **单变量**：比较两条实现时，输入、规模、JMH 配置完全相同；所有对比路径共用同一份输入数据与规模。
- **同族回读**：写基准写入后必须用**同一族的访问方式**回读并返回结果，禁止跨族回读（会把回读成本注入被测路径）。
- 输入由 `@State` 承载；基准方法直接返回结果交由 JMH 消费，或用 `Blackhole.consume` 消费对象状态字段。
- 基准方法内禁止断言、日志、文件 / 网络 IO 与临时对象构造；准备与清理放 `@Setup` / `@TearDown`。
- 被测字段 / 目标对象在 `@Setup` 中赋非 `null` / 非零初始值，所有路径共用同一份状态。
- ReflectASM 索引、ByteBean 统一索引与句柄均在 `@Setup` 解析一次；句柄用 `static final` 承载，以拿回 JIT 常量折叠快路径。

### 1.4 运行方式与判定口径

`PF-001` ~ `PF-003` 对比基准默认**串行**执行，各 JMH 类在同一进程按 JMH 默认顺序运行；并行只在显式开启快速档时允许，且报告必须标注。禁止把并行结果作为正式对照数据——多 fork 争用同一机的 CPU 与缓存会破坏「同机同参数」。

```bash
# 构建基准模块（仅 -Pbenchmark 时纳入构建）
mvn -Pbenchmark -pl bytebean-benchmarks -am -DskipTests package

# 短跑：1 fork，2 次预热 + 3 次测量，每次 1s，附 GC 分配剖析
java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main \
  "<BenchmarkClass>" -f 1 -wi 2 -i 3 -w 1s -r 1s -prof gc -rf text
```

各基准类的 JMH 配置在用例小节登记；`PF-019` 的短跑参数与系统属性覆盖见 §11。

**判定口径**：吞吐取 `avgt`（ns/op），只比较同一次运行内的相对关系，不与历史报告跨批次混比；分配看 `gc.alloc.rate.norm`（B/op）；短跑只判「是否存在量级差异」；实测数值写入 `docs/性能报告/0.6.0-JMH性能报告.md`，本文档不记录数字。

### 1.5 场景模式：单成员 / 顺序遍历 / Zipf 热点集中

微基准的访问模式默认是**顺序遍历全部成员**（`for (int i = 0; i < N; i++)`），回答「`tableswitch` 在所有分支上的平均分派开销」。真实业务场景（AOP 拦截、Spring 容器工厂、动态代理）的访问模式是**热点集中**，两者 JIT 行为不同。

| 场景 | 访问模式 | 回答的问题 |
| :--- | :--- | :--- |
| **单成员固定调用**（Single） | 永远访问 `field5` / `getField5` | 热点路径的**上限性能**——JIT 可以把 `tableswitch` 的单一 case 彻底内联 |
| **顺序遍历全部**（All / 主基准） | `idx = 0 → N-1` 顺序扫 | `tableswitch` 所有分支的**平均开销**——JIT 对每个 case 的编译优先级相同 |
| **Zipf 热点集中**（Zipf） | 按 Zipf(s=1.0) 分布的预生成 pattern 数组遍历 | **真实业务模拟**——前 10% 索引约占 50% 调用量，JIT 可以单独内联热点分支 |

| 域 | 单成员固定 | 顺序遍历全部 | Zipf 热点集中 |
| :--- | :--- | :--- | :--- |
| 字段 | `FieldInvoker{N}`（原有） | `FieldInvokerAll{N}` | `FieldInvokerZipf{N}` |
| 方法 | `MethodInvokerSingle{N}` | `MethodInvoker{N}`（原有） | `MethodInvokerZipf{N}` |
| 构造器 | — | `ConstructorInvoker{N}`（参数维度）、`ConstructorOverloadInvoker{N}`（重载维度） | `ConstructorOverloadInvokerZipf{N}` |

- **Zipf 排除 DIRECT**：DIRECT 是编译期静态绑定，不支持运行时按索引选择不同签名的成员，不参与 Zipf 场景对照；单成员固定调用场景仍保留 DIRECT 作为理论参考标尺。
- **Zipf 参数**：形状参数 `s = 1.0`（经典 Zipf），pattern 长度 `10000`，随机种子固定保证可复现。pattern 在 `@Setup(Level.Trial)` 一次性生成，不在 benchmark 循环内。
- **公平性**：所有路径共用同一个 Zipf pattern 数组、同一份写入值配置；循环以 `pattern[i]` 作为索引选择成员。

## 2 PF 条目索引

| PF 编号 | 条目 | 基准类 | 规模 / 对照 | 原始报告 |
| :--- | :--- | :--- | :--- | :--- |
| `PF-001` | 字段读写（API 层） | `FieldInvoker{N}`、`FieldInvokerAll{N}`、`FieldInvokerZipf{N}` | N = 10 / 30 / 50 / 100；Integer 与 int 两套；五类对照 | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-002` | 方法 getter / setter 调用 | `MethodInvoker{N}`、`MethodInvokerSingle{N}`、`MethodInvokerZipf{N}`、`MethodInvoker100ManyParameterBenchmark` | N = 10 / 30 / 50 / 100（方法数 2N）；五类对照 + 五参数代表点 | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-003` | 构造器实例化（含无参补充点） | `ConstructorInvoker{N}`、`ConstructorOverloadInvoker{N}`、`ConstructorOverloadInvokerZipf{N}`、`ConstructorInvokerNoArgBenchmark` | N = 10 / 30 / 50 / 100；四类对照（无参补充点五类） | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-004` | 方法降级评分（交叉点校准） | `MethodInvokerDegradeScoreBenchmark`（已删除） | 动态类 `1x0` ~ `400x10`；`BYTECODE` vs `METHODHANDLE` | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-005` | 构造器降级评分（交叉点校准） | `ConstructorInvokerDegradeScoreBenchmark`（已删除） | 动态类 `1x1` ~ `20x150`；`BYTECODE` vs `METHODHANDLE` | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-006` | 字段降级评分（字段数量拐点） | `FieldInvokerDegradeScoreBenchmark`（已删除） | 动态类 1 ~ 450 个 `int` 字段（阈值临时放开至 1000 时采样至 465）；`BYTECODE` vs `VARHANDLE` | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-010` | 访问器索引查询（受控对照） | `AccessorIndexLookupBenchmark` | 单类 `Field100Entity`；`HASH` / `SCAN_CLONE` / `MAP` / `FIELD_NAME` | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-011` | 访问器构造 / 启动（受控对照） | `AccessorStartupBenchmark` | 单类 `Field100Entity`；`ACCESSORS_HIT` / `GROUP_HIT` / `RESOLVE_HIT` / `GROUP_REBUILD` | `docs/性能报告/0.6.0-JMH性能报告.md` |
| `PF-019` | 分片阈值回归校准 | `FieldShardThresholdBenchmark`、`MethodShardThresholdBenchmark`、`ConstructorShardThresholdBenchmark`、`ShardBuildCostBenchmark` | 三个阈值两侧规模点（50 ~ 5000） | `docs/性能报告/0.6.0-JMH性能报告.md` |

## 3 PF-010 访问器索引查询

> 受控对照：聚合层「名称 / 签名 → 索引」的哈希命中路径与改造前「逐候选克隆参数数组 + 线性扫描」形态的差值。不做成员访问，不与 `PF-001` ~ `PF-003` 的访问数据混比。
> ⚠️ 跨版本基线变体 `AccessorQueryBaselineBenchmark` 已删除（2026-12-16），§3.6 与 `PF-010-05` ~ `PF-010-06` 仅作历史记录。

目标：验证「索引查询去线性扫描与数组克隆」的实际收益。

### 3.1 对比方式

| 标签 | 查询实现 | 角色 |
| :--- | :--- | :--- |
| `HASH` | 聚合层现实现：`slotsByName` 哈希命中后只在同名重载内比较 | 被测形态 |
| `SCAN_CLONE` | 基准内含的等价仿真：遍历候选方法、每次比较前 `getParameterTypes()` 克隆并逐元素比对 | 对照，代表改造前的扫描形态 |
| `MAP` | `indexOfMethod(Method)`：`HashMap` 命中 | O(1) 参照基线 |
| `FIELD_NAME` | 字段域按名查询：`getterIndexOfName` | 现状量级参照 |

`SCAN_CLONE` 是改造前形态的**等价仿真**，不是回退代码；二者只在查询入口上对齐，不追求实现逐行一致。仿真代码在基准类内，命名带 `emulated` 前缀。

### 3.2 输入与规模

| 维度 | 取值 |
| :--- | :--- |
| 夹具 | `Field100Entity`（100 字段 / 200 方法），与 `PF-001` / `PF-002` 共用 |
| 查询目标 | `field95` / `getField95`：取靠后成员，避免线性扫描在首个候选即命中而低估成本 |
| 规模维度 | 无（单次查询固定同一目标，形态是唯一自变量） |
| 缓存状态 | `@Setup(Level.Trial)` 完成 `Optional` 取值，全部查询在缓存命中态下测 |

### 3.3 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-010`：聚合层索引查询的哈希命中 vs 线性扫描 + 参数数组克隆 |
| 对照基线 | `SCAN_CLONE` 为改造前形态基线；`HASH` 为被测实现；`MAP` 为 O(1) 参照 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37；机器 / CPU 记录于性能报告 |
| 判定标准 | 以 `HASH / SCAN_CLONE` 的比值与误差区间表述，不写绝对耗时作为跨环境硬指标 |

### 3.4 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-010-01 | 方法按名 + 参数类型查询 | `HASH` 调 `indexOfNameAndParams("getField95")` | 返回非负索引，不抛异常 | `【用户约定】` |
| PF-010-02 | 等价扫描仿真 | `SCAN_CLONE` 在基准内遍历候选并逐项比较 | 返回与 PF-010-01 相同的索引 | `【用户约定】` |
| PF-010-03 | 反射对象查询 | `MAP` 调 `indexOfMethod` 命中预解析 `Method` | 返回非负索引 | `【工程规范 3.4.5】` |
| PF-010-04 | 字段按名查询 | `FIELD_NAME` 调 `getterIndexOfName("field95")` | 返回非负索引 | `【工程规范 3.4.5】` |
| PF-010-05 | 跨版本方法查询（历史） | 在改造前基线与当前实现上分别运行 `AccessorQueryBaselineBenchmark#methodIndexOfNameAndParams` | 两侧返回同一索引 | `【用户约定】` |
| PF-010-06 | 跨版本字段查询（历史） | 同上，运行 `#fieldGetterIndexOfName` | 两侧返回同一索引 | `【用户约定】` |

### 3.5 已知局限

- `SCAN_CLONE` 的候选集与比较顺序由基准自行固定，与改造前实现的遍历顺序不完全相同，比值只作量级参考。
- 查询结果必须被消费，否则 JMH 的 DCE 会删掉整个调用。

### 3.6 跨版本基线变体（历史记录）

`AccessorQueryBaselineBenchmark` 只使用改造前即存在的 API，同一份源码在基线与当前实现上分别编译运行，得到真实 before/after；与基准内仿真的区别是基线侧跑的是真实旧实现。

基线构造：仓库最早提交 `fc72397` 已包含 P0 的哈希查询与解析缓存，故基线 = `fc72397` + 在临时目录手工回退 P0 的两项（`indexOfNameAndParams` 改回线性扫描 + 每候选 `getParameterTypes()` 克隆、`getterIndexOfName` 改回线性扫描、`resolveFields/Methods/Constructors` 与 `MethodGroup.of/localOf` 去掉缓存）。回退只发生在临时目录，不进工作区，不产生提交。

### 3.7 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本小节只维护用例定义与判定标准。

## 4 PF-011 访问器构造 / 启动

> 受控对照：访问器**构造期解析与缓存命中**——`of(Class)` 命中已缓存分组的花费，与「每次重建分组需做一次反射扫描 + 排序」的等价仿真的差值。不与成员访问基准混比。
> ⚠️ 跨版本基线变体 `AccessorBuildBaselineBenchmark` 已删除（2026-12-16），§4.6 与 `PF-011-05` ~ `PF-011-08` 仅作历史记录。

目标：验证「解析与分组按类缓存」的实际收益。

### 4.1 对比方式

| 标签 | 路径 | 角色 |
| :--- | :--- | :--- |
| `ACCESSORS_HIT` | `MethodAccessors.of(Class)`（Caffeine 弱缓存命中，含 `Optional` 包装） | 被测形态（用户实际调用点） |
| `GROUP_HIT` | `MethodGroup.of(Class)`（分组缓存命中） | 分层归因：剥离聚合层后的命中成本 |
| `RESOLVE_HIT` | `ByteBeanMemberResolver.resolveMethods(Class)`（解析结果缓存命中） | 分层归因：最内层命中成本 |
| `GROUP_REBUILD` | 基准内的等价仿真：从 `ReflectUtil` 的候选视图复制数组、过滤不可访问方法、按声明序排序 | 对照，代表「无分组缓存时每次构造需重新装配」的代价 |

`GROUP_REBUILD` 与 `MethodGroup#doCreate` 的「复制候选 + 过滤 + 排序」同构但非逐行复制，且不含分桶与索引装配，只用于给出「缓存省掉的是什么量级」，不得反推为改造前的 `of()` 全量耗时。

> ⚠️ **`GROUP_REBUILD` 的对照结论已失效**：真实跨版本基线显示三个 `*Accessors.of` 的稳态成本在改造前后不变（改造前已由访问器自身缓存保护），`ACCESSORS_HIT / GROUP_REBUILD` 不得作为 `of()` 的加速结论；`ACCESSORS_HIT` / `GROUP_HIT` / `RESOLVE_HIT` 仅作分层归因。

### 4.2 输入与规模

| 维度 | 取值 |
| :--- | :--- |
| 夹具 | `Field100Entity`（100 字段 / 200 方法 / 1 无参构造器） |
| 规模维度 | 无（单类固定，路径是唯一自变量） |
| 缓存状态 | `@Setup(Level.Trial)` 先做一次 `of(Class)` 预热，全部路径在缓存命中态下测 |
| 层次 | API 层：`MethodAccessors` 是对外入口 |

### 4.3 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-011`：访问器构造的缓存命中成本与重建解析代价对照 |
| 对照基线 | `GROUP_REBUILD` 的对照结论已失效（见 §4.1 注）；`ACCESSORS_HIT` 为被测实现 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37；机器 / CPU 记录于性能报告 |
| 判定标准 | 以 `ACCESSORS_HIT` 与 `GROUP_REBUILD` 的量级差、以及三层命中成本的递减关系表述 |

### 4.4 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-011-01 | 聚合层命中 | `ACCESSORS_HIT` 调 `MethodAccessors.of(Field100Entity.class)` 并消费 | 返回非空 `Optional` | `【用户约定】` |
| PF-011-02 | 分组命中 | `GROUP_HIT` 调 `MethodGroup.of(...)` 并消费 | `ok()` 为真 | `【工程规范 3.4.5】` |
| PF-011-03 | 解析结果命中 | `RESOLVE_HIT` 调 `ByteBeanMemberResolver.resolveMethods(...)` | 返回非空列表 | `【工程规范 3.4.5】` |
| PF-011-04 | 装配等价仿真 | `GROUP_REBUILD` 复制候选数组 + 过滤 + 排序 | 计数与 `RESOLVE_HIT` 的方法数同量级 | `【工程规范 3.4.5】` |
| PF-011-05 | 跨版本方法访问器（历史） | 在基线与当前实现上分别运行 `AccessorBuildBaselineBenchmark#methodAccessorsOf` | 两侧均返回非空 `Optional` | `【用户约定】` |
| PF-011-06 | 跨版本字段访问器（历史） | 同上，运行 `#fieldAccessorsOf` | 两侧均返回非空 `Optional` | `【用户约定】` |
| PF-011-07 | 跨版本构造器访问器（历史） | 同上，运行 `#constructorAccessorsOf` | 两侧均返回非空 `Optional` | `【用户约定】` |
| PF-011-08 | 跨版本方法分组（历史） | 同上，运行 `#methodGroupOf` | 两侧 `ok()` 均为真 | `【用户约定】` |

### 4.5 已知局限

- 弱缓存在压力下可能被回收，命中态是稳定态口径；条目回收后的重建成本由 `GROUP_REBUILD` 的量级近似，不单独测。
- `GROUP_REBUILD` 不含分桶、索引装配与 `slotsByName` 构建，故 `ACCESSORS_HIT` 与它的比值只说明「省掉的解析量级」，不等于改造前后的端到端加速比。

### 4.6 跨版本基线变体（历史记录）

`AccessorBuildBaselineBenchmark` 只使用改造前即存在的 API，同一份源码在基线与当前实现上分别编译运行。改造前每次 `of()` 都重新解析分组，改造后命中按类缓存；基线构造方式同 §3.6（临时目录手工回退解析 / 分组缓存）。

### 4.7 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本小节只维护用例定义与判定标准。

## 5 PF-003 构造器调用

> 构造器实例化域的 API 层对比基准（`PF-003`，含无参构造补充点）。正确性由 `FT` / `EB` / `DF` 保证，基准代码只负责可复现地测量。

**例外登记**：

- 不设 `VARHANDLE` 行：`VarHandle` 只能读写字段，不能创建实例。
- `REFLECTASM` 适用范围：`ConstructorAccess` 只支持无参构造，故仅在无参构造补充点接入；N 参数基准（10 / 30 / 50 / 100）延续四类对照。
- 两个规模维度不混用：`ConstructorInvoker{N}` 为 N 参数单构造器（record 场景），`ConstructorOverloadInvoker{N}` / `ConstructorOverloadInvokerZipf{N}` 为 N 个重载构造器（`tableswitch` 调度与分片）；两组共用规模点 `10 / 30 / 50 / 100`。
- Overload / Zipf 基准经 `ConstructorAccessors` 走当前生产生成策略，不固定某一分片实现。
- 四条路径共用同一个 `Object[] arguments`（N 个装箱 `Integer`），`DIRECT` 也逐项强转拆箱；所有路径消费实例的 `sum` 字段，避免直接调用被标量替换成近乎零成本。
- `METHODHANDLE` 用预生成的 `asSpreader(Object[].class, N)` + `invokeExact`，不用 `invokeWithArguments`。
- 场景到基准类见 §1.5；Zipf 排除 `DIRECT`。

### 5.1 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-003`：N 参数构造器实例化（N = 10 / 30 / 50 / 100），四类方式横向对比 |
| 对照基线 | `DIRECT`（直接 `new`）为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | benchmarks 自维护的手写构造器实体，构造器接收 N 个 `int` 参数 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记；不写绝对耗时作为跨环境硬指标 |

### 5.2 无参构造补充点

在 N 参数基准之外单列无参构造基准（`ConstructorInvokerNoArgBenchmark`），承接 `REFLECTASM` 这一仅在无参形态可用的对照方式，使构造器域覆盖五类对照。

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-003` 无参补充点：无参构造实例化，五类方式横向对比（DIRECT / REFLECT / METHODHANDLE / REFLECTASM / BYTEBEAN） |
| 输入 | 无参构造夹具 `ConstructorNoArgEntity`，构造器写入可回读的 `sum` 字段 |
| 对照基线 | `DIRECT`（直接 `new`）为主基线；`REFLECT` 为传统基线 |
| 指标 / JMH 配置 | 与 N 参数基准一致：平均耗时（ns/op）、`AverageTime`、`NANOSECONDS`、`@State(Scope.Benchmark)` |
| 判定标准 | 同上；`REFLECTASM` 与 `BYTEBEAN` 相对 `DIRECT` 的比值在区间内登记，不作绝对耗时硬指标 |

### 5.3 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-003-01 | N 参数直接构造 | `DIRECT` 从共用 `Object[]` 逐项取参并强转，调用手写实体构造器，`Blackhole` 消费 `sum` | 实例创建成功，不抛异常 | `【用户约定】` |
| PF-003-02 | 传统反射构造 | `REFLECT` 用预解析的 `Constructor.newInstance(arguments)` | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |
| PF-003-03 | ReflectASM 无参构造 | `REFLECTASM` 用 `ConstructorAccess.newInstance()` 创建无参实例，`Blackhole` 消费 `sum` | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】`、`【§1.3】` |
| PF-003-04 | MethodHandle 构造 | `METHODHANDLE` 用预生成的 `asSpreader` + `invokeExact` 调用 | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |
| PF-003-05 | ByteBean Accessor 构造 | `BYTEBEAN` 用 `ConstructorAccessors` 按参数类型索引实例化 | 与 `DIRECT` 得到等价实例，不抛异常 | `【用户约定】` |

### 5.4 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本小节只维护用例定义与判定标准。

## 6 PF-001 字段调用

> 字段访问域的 **API 层**基准：ByteBean 侧测完整 `FieldAccessors` 对外入口，含统一索引路由与边界校验等生产级功能开销。机制层（裸生成类，`PF-008`）不在本文档范围，两层数据不得比较。
> 正确性由 `FT` / `EB` / `DF` 保证，基准代码只负责可复现地测量。

**例外登记**：

- 被测字段可见性：ReflectASM `FieldAccess` 按名取索引依赖字段可见，被测字段 `field5`（Integer）与 `primitiveField5`（int）在夹具中声明为 public，四类外部实现与直接调用读写同一字段。
- 场景到基准类：单字段固定读 / 写 `FieldInvoker{N}`、批量遍历全部字段 `FieldInvokerAll{N}`、Zipf 热点集中 `FieldInvokerZipf{N}`；Zipf 排除 `DIRECT`，参数为形状 `s=1.0`、pattern 长度 `10000`、固定种子（见 §1.5）。
- 规模只取代表点 `10 / 30 / 50 / 100`（10 小区、30 中区、50 临界区、100 上限）；阈值附近的回归对照由 `PF-019`（§11）单独覆盖。
- `VARHANDLE` 句柄由 `VarHandleHolder` 内部 `static final VarHandle` 承载（`privateLookupIn` + `findVarHandle`）。

### 6.1 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-001`：单字段读 / 写，五种访问方式横向对比；含 Integer（引用类型）与 int（基本类型）两套平行基准 |
| 对照基线 | `DIRECT`（直接调用）为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | N 字段实体（N = 10 / 30 / 50 / 100），Integer 字段名 `field5`、int 字段名 `primitiveField5`；各字段单读、单写 |
| 指标 | 平均耗时（ns/op），主指标；吞吐仅作辅助 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记；不写绝对耗时作为跨环境硬指标；**int 特化路径** ByteBean `getInt` 应明显快于 Integer 引用路径（省一次装箱） |

### 6.2 用例清单

Integer 字段（引用类型，PF-001-01 ~ PF-001-07）：

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-001-01 | 单字段直接读 | `DIRECT` 调用实体 getter，返回值由 JMH 消费 | 得到字段当前值，不抛异常 | `【用户约定】` |
| PF-001-02 | 单字段直接写 | `DIRECT` 调用实体 setter，同 getter 回读并返回 | 字段值更新，返回写入值，不抛异常 | `【用户约定】`、同族回读口径 |
| PF-001-03 | 传统反射读 / 写 | `REFLECT` 用预热后的 `Field` 实例读写；写后同一个 `Field.get` 回读 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】` |
| PF-001-04 | ReflectASM 读 / 写 | `REFLECTASM` 用 `FieldAccess` 按预解析索引读写，写后同一实例回读 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】`、同族回读口径 |
| PF-001-05 | VarHandle 读 / 写 | `VARHANDLE` 用 `VarHandleHolder` 内的 `static final` 句柄读写，写后同一句柄回读 | 与 `DIRECT` 读到相同值，不抛异常；**VarHandle 应逼近 DIRECT，不再垫底** | `【用户约定】`、VarHandle static final |
| PF-001-07 | ByteBean Accessor 读 / 写 | `BYTEBEAN` 用 `FieldAccessors` 按索引读写，写后同一访问器回读 | 与 `DIRECT` 读到相同值，不抛异常 | `【用户约定】`、同族回读口径 |

int 字段（基本类型，PF-001-09 ~ PF-001-12，新增 2026-12-13）：

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-001-09 | int 字段直接读 / 写 | `DIRECT` 调用实体的 `getPrimitiveField5()` / `setPrimitiveField5(int)`；写后同 getter 回读 | 与 Integer 路径的 DIRECT 同量级，int 自动装箱为 Object 返回 | `【用户约定】` |
| PF-001-10 | int 字段传统反射读 / 写 | `REFLECT` 用预热后的 `Field` 实例对 int 字段读写；写后同一个 `Field.get` 回读（自动装箱） | 反射 `Field.get` 对 int 自动装箱为 Integer；如实记录装箱成本 | `【用户约定】` |
| PF-001-11 | int 字段 VarHandle 读 / 写 | `VARHANDLE` 用 `VarHandleHolder` 内的 `static final` 句柄读写 int 字段；写后同一句柄回读 | 句柄直接返回 int 基本类型；应逼近 DIRECT int 读 | `【用户约定】`、VarHandle static final |
| PF-001-12 | int 字段 ByteBean 特化读 / 写 | `BYTEBEAN` 用 `FieldAccessors.getInt` / `setInt` 特化 API，索引由 `getterIndexOfNameAndType("primitiveField5", int.class)` 取得；写后同一访问器 `getInt` 回读 | **ByteBean int 特化应明显快于 Integer 引用路径**（省一次装箱）；且接近 DIRECT int 读 | `【用户约定】`、ByteBean 特化路径验证 |

### 6.3 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本小节只维护用例定义与判定标准。

## 7 PF-002 方法调用

> 方法调用域的 **API 层**基准：ByteBean 侧测完整 `MethodAccessors` 对外入口，含统一索引路由与边界检查等生产级功能开销。机制层（裸生成类，`PF-009`）不在本文档范围，两层数据不得比较。
> 正确性由 `FT` / `EB` / `DF` 保证，基准代码只负责可复现地测量。

**例外登记**：

- 覆盖范围：`REFLECTASM` 在 N = 10 / 50 / 100 的主规模基准中按索引遍历全部 getter / setter；N = 30 按既有登记只覆盖其余四类。多参数代表点 `MethodInvoker100ManyParameterBenchmark` 另行覆盖五参数方法调用形态。
- 规模只取代表点 `10 / 30 / 50 / 100`（方法数 2N = 20 / 60 / 100 / 200）；N = 30 的单片体估算约 957 字节（50 个 0 参 getter + 50 个 1 参数 setter），阈值附近的回归对照由 `PF-019`（§11）覆盖。
- 场景到基准类：单方法固定调用 `MethodInvokerSingle{N}`、批量遍历全部方法 `MethodInvoker{N}`、Zipf 热点集中 `MethodInvokerZipf{N}`；Zipf 排除 `DIRECT`（见 §1.5）。
- 统一回读口径：所有 setter 路径写完后统一用预解析 `VarHandle` 列表回读全部字段交给 `Blackhole`，读回开销在各路径一致，不依赖直接 getter。
- 参数数组预分配：`REFLECTASM` 与 `REFLECT` 的 setter 复用 `@Setup` 预分配的 `Object[]`，getter 复用共享空数组，避免 varargs 分配被计入调用机制差异。

### 7.1 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-002`：批量 getter / setter 调用，访问方式横向对比 |
| 对照基线 | `DIRECT` 为主基线；`REFLECT` 为传统基线 |
| 输入与规模 | 动态生成的 N 字段实体（N = 10 / 30 / 50 / 100，方法数 2N），遍历该实体的全部 `getFieldX` / `setFieldX` 方法 |
| 指标 | 平均耗时（ns/op），主指标 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Benchmark)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | `BYTEBEAN` 相对 `DIRECT` 的比值区间与容差在运行报告中登记 |

### 7.2 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-002-01 | 批量方法直接调用 | `DIRECT` 逐条展开调用实体全部 getter / setter，setter 后统一 `VarHandle` 回读 | 每个方法返回写入值，不抛异常 | `【用户约定】`、`【§1.3】` |
| PF-002-02 | 批量传统反射调用 | `REFLECT` 用预热后的 `Method.invoke` 遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-04 | 批量 MethodHandle 调用 | `METHODHANDLE` 用 `invokeExact` 遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-05 | 批量 ByteBean Accessor 调用 | `BYTEBEAN` 用 `MethodAccessors` 按索引遍历 | 与 `DIRECT` 行为一致 | `【用户约定】` |
| PF-002-07 | ReflectASM 方法调用 | `REFLECTASM` 在主规模基准用 `MethodAccess` 按索引遍历全部 getter / setter，setter 复用预分配参数数组并统一回读 | 与 `DIRECT` 行为一致 | `【用户约定】`、`【§1.3】` |
| PF-002-08 | 五参数方法调用 | 规模 N = 100 的实体上调用 `setFiveFields`，五类方式共用同一 `Object[]` 入参与同一批目标字段，写后统一 `VarHandle` 回读；一次基准调用只触发一次方法调用 | 各路径写入同一状态，不抛异常 | `【用户约定】`、`【§1.3】`、`【§1.4】` |

### 7.3 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本小节只维护用例定义与判定标准。

## 8 PF-006 字段降级评分

> 按字段数量定位字节码性能拐点的基准（`PF-006`），与功能测试用例文档完全分离。
> ⚠️ 对应基准 `FieldInvokerDegradeScoreBenchmark` 已删除（2026-12-16），本节仅作历史记录。

**使用约束（仅内部决策支撑，非对外发布基准）**：

- 本基准属于「降级阈值校准」系列（含 `PF-004`、`PF-005`），**唯一用途**是跑出完整性能曲线，观察 JIT 退化拐点位置，为 `ByteBeanConstant` 里的降级阈值提供决策依据。
- 运行前必须**临时放开**阈值常量，否则 generator 会在数量超阈值时主动返回 null，曲线被提前截断：`FIELD_SHARDING_THRESHOLD_VALUE`：`450` → `1000`。
- 跑完采集数据后**必须立即改回原值**，禁止将放开后的常量提交到版本库。
- `PF-001`（§6）是对外发布的通用字段基准，本基准不对外发布。

**例外登记**：

- 本基准按字段数量测试字节码性能拐点（两条实现路径与回退职责见 `docs/core/规范/ai-访问器设计规范.md` §2.2）。
- 本基准只回答「字节码路径 vs VarHandle 回退路径谁更快」，不纳入直接调用 / 传统反射两类对照；它们已由 `PF-001`（§6）覆盖。`MethodHandle` 测的是方法调用路径，由 `PF-002`（§7）覆盖，不影响本基准的策略选择结论。
- 动态生成类作为本基准专用夹具，类名带序号避免重复注入；规模点 300 同时以静态文件 `Field300Entity` 落在 `fixtures/entity`。
- 未临时放开阈值时，超阈值的 `BYTECODE` 点返回哨兵值 `-1` 表示不可测，不是性能数据；绘图与加速比计算必须剔除该值。

### 8.1 输入与规模

用 Byte Buddy 在 `@Setup` 动态生成「N 个 public `int` 字段」的类，取末端索引 `N-1` 覆盖 `tableswitch` 最宽分支。规模点密集覆盖当前数量阈值 450 及下沿：

| 维度 | 取值 |
| :--- | :--- |
| 字段数 N | 1 / 10 / 50 / 100 / 200 / 300 / 350 / 400 / 425 / 450 / 455 / 460 / 465 |
| 字段类型 | primitive `int`，覆盖 setter 拆箱路径的较宽指令剖面 |
| 规模上限 | 现行 `FIELD_SHARDING_THRESHOLD_VALUE = 450`：正常运行时 N > 450 的字节码路径直接返回 `null`；上表 455 / 460 / 465 与报告中的 470 / 475 / 500 采样点，均在阈值临时放开至 1000 时取得 |

规模点 N = 300 另在 `fixtures/entity` 下落静态夹具 `Field300Entity`（public `Integer` 字段与 getter / setter）；本基准仍用 `@Setup` 动态生成的 `int` 字段类执行，静态夹具不参与比值计算。

两条路径共用同一实体实例、同一字段索引与同一写入值，写入路径读回字段值后再由 `Blackhole` 消费。

### 8.2 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-006`：字段数量维度上字节码路径与 VarHandle 回退路径的性能交叉点 |
| 对照基线 | `VARHANDLE`（普通回退 invoker） |
| 输入与规模 | 动态类：1 ~ 450 个 `int` 字段，格式 `N` |
| 指标 | 平均耗时（ns/op），主指标；判定量 `R = BYTECODE / VARHANDLE`，`R > 1` 表示字节码更慢；读 / 写分别计算 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Thread)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | 在误差区间不重叠且 `R > 1` 的最小字段数处判定为性能拐点；写入路径优先（分派方法体最宽）；若区间内不出现，记录 `R` 趋势与拐点下界 |

### 8.3 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-006-01 | 字节码路径单字段读 | `BYTECODE` 用末端索引读取实体字段 | 不抛异常，返回值被 `Blackhole` 消费 | `【用户约定】` |
| PF-006-02 | 字节码路径单字段写 | `BYTECODE` 写入后读回字段值 | 不抛异常，读回值被 `Blackhole` 消费 | `【用户约定】` |
| PF-006-03 | VarHandle 回退路径读 / 写 | `VARHANDLE` 用同一索引 / 写入值执行 | 与 `BYTECODE` 同量级输出，不抛异常 | `【用户约定】` |
| PF-006-04 | 字段数量拐点 | 对全部规模点计算 `R = BYTECODE / VARHANDLE` | 找到 `R > 1` 的最小字段数并记录两侧数据，或登记拐点下界 | `【用户约定】` |

### 8.4 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本小节只维护用例定义与判定标准。

## 9 PF-004 方法降级评分

> 方法调用域的降级评分校准基准（`PF-004`），与功能测试用例文档完全分离。
> ⚠️ 对应基准 `MethodInvokerDegradeScoreBenchmark` 已删除（2026-12-16），本节仅作历史记录。

**使用约束（仅内部决策支撑，非对外发布基准）**：

- 本基准属于「降级阈值校准」系列（含 `PF-005`、`PF-006`），**唯一用途**是跑出完整性能曲线，观察 JIT 退化拐点位置，为 `ByteBeanConstant` 里的降级阈值提供决策依据。
- 运行前必须**临时放开**阈值常量，否则 generator 会在 score 超阈值时主动返回 null，曲线被提前截断：`METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD`：`0.13` → `2.0`；`FIELD_SHARDING_THRESHOLD_VALUE`：`450` → `1000`。
- 跑完采集数据后**必须立即改回原值**，禁止将放开后的常量提交到版本库。
- `PF-002`（§7）是对外发布的通用方法基准，本基准不对外发布。

**例外登记**：

- 本基准以「方法数量 + 参数数量」计算评分，用实测交叉点校准降级阈值（策略选择与回退见 `docs/core/规范/ai-访问器设计规范.md` §2.2）。
- 本基准只回答「字节码路径 vs 普通回退路径谁更快」，不纳入直接调用 / 传统反射两类对照；它们已由 `PF-002`（§7）覆盖，且不影响策略选择结论。
- **历史调用点例外**：`K > 10` 的组合在历史基准中未参与测量。`MethodHandleInvoker.call()` 对不超过 10 个参数使用 `invokeExact` 特化入口，超过 10 个参数使用 `invokeWithArguments`；历史调用点未展开参数数组，把参数数组作为单个实参传入，抛 `WrongMethodTypeException`，回退基线不可用。该异常是调用点用法错误，不是 >10 参路径的设计限制；>10 参分支不在 JMH 中测量，由测试代码 `EB-052` 覆盖。剔除组合已登记在 `docs/性能报告/0.6.0-JMH性能报告.md`。
- 动态生成类作为本基准专用夹具，类名带序号避免重复注入；静态夹具统一放 `fixtures/entity`。
- 未临时放开阈值时，超阈值的 `BYTECODE` 点返回哨兵值 `-1`，绘图与加速比计算必须剔除该值。

### 9.1 输入与规模

用 Byte Buddy 在 `@Setup` 动态生成「N 个无返回值实例方法、每个方法 K 个 `int` 参数」的类；规模点覆盖数量与参数两个维度：

| 维度 | 取值 |
| :--- | :--- |
| 方法数 N | 1 / 10 / 50 / 100 / 200 / 400 |
| 每方法参数数 K | 0 / 1 / 5 / 10 |
| 组合 | 仅取估算体积未超过 JVM 64KB 上限的组合，避免生成失败污染测量结果 |

两条路径共用同一实例、同一 `Object[]` 参数数组与同一方法索引（取最大索引以覆盖 `tableswitch` 末端），结果由 `Blackhole.consume` 消费。

### 9.2 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-004`：方法调用字节码路径与 MethodHandle 回退路径的性能交叉点 |
| 对照基线 | `METHODHANDLE`（普通回退 invoker） |
| 输入与规模 | 动态类：`1x0` ~ `400x10` 等组合，格式为 `NxK` |
| 指标 | 平均耗时（ns/op），主指标；判定量 `R = BYTECODE / METHODHANDLE`，`R > 1` 表示字节码更慢 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Thread)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | 在误差区间不重叠且 `R > 1` 的最小组合处判定为性能交叉点；其评分值作为方法侧降级阈值 |

### 9.3 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-004-01 | 字节码路径调用 | `BYTECODE` 用同一索引 / 实例 / 参数数组调用 | 不抛异常，返回值被 `Blackhole` 消费 | `【用户约定】` |
| PF-004-02 | MethodHandle 路径调用 | `METHODHANDLE` 用同一索引 / 实例 / 参数数组调用 | 不抛异常，返回值被 `Blackhole` 消费 | `【用户约定】` |
| PF-004-03 | 规模矩阵交叉点 | 对全部组合计算 `R = BYTECODE / METHODHANDLE` | 找到 `R > 1` 的最小评分点，并记录两侧数据 | `【用户约定】` |
| PF-004-04 | 估算体积上限保护 | 跳过估算体积 > JVM 单方法 64KB 的组合 | 跳过点不参与交叉点判定，报告中登记 | `【用户约定】` |

### 9.4 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本小节只维护用例定义与判定标准。

## 10 PF-005 构造器降级评分

> 构造器实例化域的降级评分校准基准（`PF-005`），与功能测试用例文档完全分离。
> ⚠️ 对应基准 `ConstructorInvokerDegradeScoreBenchmark` 已删除（2026-12-16），本节仅作历史记录。

**使用约束（仅内部决策支撑，非对外发布基准）**：

- 本基准属于「降级阈值校准」系列（含 `PF-004`、`PF-006`），**唯一用途**是跑出完整性能曲线，观察 JIT 退化拐点位置，为 `ByteBeanConstant` 里的降级阈值提供决策依据。
- 运行前必须**临时放开**阈值常量，否则 generator 会在 score 超阈值时主动返回 null，曲线被提前截断：`CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD`：`0.12` → `2.0`；`FIELD_SHARDING_THRESHOLD_VALUE`：`450` → `1000`。
- 跑完采集数据后**必须立即改回原值**，禁止将放开后的常量提交到版本库。
- `PF-003`（§5）是对外发布的通用构造器基准，本基准不对外发布。

**例外登记**：

- 本基准以「构造器数量 + 参数数量」计算评分，用实测交叉点校准降级阈值（策略选择与回退见 `docs/core/规范/ai-访问器设计规范.md` §2.2）。
- 本基准只回答「字节码路径 vs 普通回退路径谁更快」，不纳入直接构造 / 传统反射两类对照；它们已由 `PF-003`（§5）覆盖，且不影响策略选择结论。
- 动态生成类作为本基准专用夹具，类名带序号避免重复注入；静态夹具统一放 `fixtures/entity`。
- 未临时放开阈值时，超阈值的 `BYTECODE` 点返回哨兵值 `-1` 表示不可测，不是性能数据；绘图与加速比计算必须剔除该值。

### 10.1 输入与规模

用 Byte Buddy 在 `@Setup` 动态生成「N 个构造器、每个构造器 K 个参数」的类；规模点覆盖数量与参数两个维度：

| 维度 | 取值 |
| :--- | :--- |
| 构造器数 N | 1 / 5 / 10 / 20（受 JVM 参数槽上限与矩阵规模约束，避免越界） |
| 每构造器参数数 K | 1 / 10 / 50 / 100 / 150 |
| 组合 | 构造器签名首参类型轮换保证唯一，其余参数用 `int`，覆盖拆箱成本上界 |

两条路径共用同一参数数组与同一构造器索引（取最大索引以覆盖 `tableswitch` 末端），结果由 `Blackhole.consume` 消费。

### 10.2 基准定义

| 项目 | 内容 |
| :--- | :--- |
| 编号 / 被测点 | `PF-005`：构造器实例化字节码路径与 MethodHandle 回退路径的性能交叉点 |
| 对照基线 | `METHODHANDLE`（普通回退 invoker） |
| 输入与规模 | 动态类：`1x1` ~ `20x150`，格式为 `NxK` |
| 指标 | 平均耗时（ns/op），主指标；判定量 `R = BYTECODE / METHODHANDLE`，`R > 1` 表示字节码更慢 |
| JMH 配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(2 × 1s)`、`@Measurement(2 × 1s)`、`@Fork(1)`、`@State(Scope.Thread)` |
| 环境 | JDK 17、JMH 1.37、Byte Buddy 1.18.17；机器 / CPU 记录于运行报告 |
| 判定标准 | 在误差区间不重叠且 `R > 1` 的最小组合处判定为性能交叉点；其评分值作为构造器侧降级阈值 |

### 10.3 用例清单

| 编号 | 场景 | 操作步骤 | 预期结果 | 规则依据 |
| :--- | :--- | :--- | :--- | :--- |
| PF-005-01 | 字节码路径实例化 | `BYTECODE` 用同一索引 / 参数数组调用 | 不抛异常，实例被 `Blackhole` 消费 | `【用户约定】` |
| PF-005-02 | MethodHandle 路径实例化 | `METHODHANDLE` 用同一索引 / 参数数组调用 | 不抛异常，实例被 `Blackhole` 消费 | `【用户约定】` |
| PF-005-03 | 规模矩阵交叉点 | 对全部组合计算 `R = BYTECODE / METHODHANDLE` | 找到 `R > 1` 的最小评分点，并记录两侧数据 | `【用户约定】` |

### 10.4 结论指向

实测数据与结论见 `docs/性能报告/0.6.0-JMH性能报告.md`；本小节只维护用例定义与判定标准。

## 11 PF-019 分片阈值

### 11.1 目标与边界

回答「分片布局（`FieldSharding` / `MethodSharding` / `ConstructorSharding`）引入之后，三个回退阈值的判定位置是否仍然成立」——即在阈值附近，字节码路径是否已经打不过 handle 回退路径。

- 只测量、只记录，不修改生产代码，不改任何一个阈值常量的值。
- 不含：并发、多态调用点、打包 / shade、冷启动后的类卸载。
- 单次调用成本（`PF-018` 的约 6 ns）是**回退路径的调用成本**，不是阈值依据；本用例的结论只讨论「规模拐点」。

### 11.2 三个阈值的定位（以代码为准）

| 域 | 常量 | 值 | 判定点 | 判定输入 | 降级作用域 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 字段 | `ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE` | `450` | `FieldByteCodeInvokerGenerator.doGenerate` | 声明类自身字段数 > 450 | 整类回退 `FieldVarHandleInvoker` |
| 方法 | `ByteBeanConstant.METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD` | `0.13` | `MethodByteCodeInvokerGenerator.doGenerate` | `ByteCodeBudgetScore.methodByteCodeBudgetScore(方法数, 参数总数)` > 0.13 | 整类回退 `MethodHandleInvoker` |
| 构造器 | `ByteBeanConstant.CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD` | `0.12` | `ConstructorByteCodeInvokerGenerator.doGenerate` | `ByteCodeBudgetScore.constructorByteCodeBudgetScore(构造器数, 参数总数)` > 0.12 | 整类回退 `ConstructorHandleInvoker` |

三处判定都发生在 `createClass`（真正生成字节码）之前，输入只含未分片的成员数与参数数。**分片决策在 `createClass` 内部才发生，因此分片不会改变阈值判定位置**：分片只改变阈值以内那部分规模的调用成本，不移动阈值本身。本用例的实测用于验证这一点是否仍与性能事实一致。

### 11.3 阈值换算到规模

| 域 | 形态 | 可达边界 | 依据 |
| :--- | :--- | :--- | :--- |
| 字段 | N 个字段 | N = 450 | 数量阈值，无参数维度 |
| 方法 | 全零参方法 | M = 692 | `(53 + 11M) / 58981.5 ≤ 0.13` |
| 方法 | N 字段 → 2N 方法（N 参） | N = 237 | `(53 + 32N) / 58981.5 ≤ 0.13` |
| 构造器 | 全零参构造器 | C = 270 | `(47 + 26C) / 58981.5 ≤ 0.12` |
| 构造器 | 单参构造器 | C = 195 | 同上，`ΣK = C` |
| 构造器 | 三参构造器 | C = 125 | 同上，`ΣK = 3C` |

阈值常量是接口内的编译期常量，没有系统属性覆盖入口；规模点超过可达边界后 generator 返回 `null`，字节码路径**在阈值以上不可观测**。

### 11.4 路径可达性（与预期的差距）

- 阈值以内：同一目标类上同时建立字节码访问器与 handle 访问器，两条路径并列测量。
- 阈值以上：只存在 handle 访问器，这是生产的真实状态；字节码基准返回哨兵值 `-1`，该行的耗时无意义，曲线与比值必须剔除。本用例不通过改常量强行让字节码路径越过阈值。
- 分片开关用生产已有的系统属性 `bytebean.shard.threshold`：默认走动态决策（N ≥ 34 起自动分片），传 `100000` 即强制不分片（等价于分片布局引入前的单片 `tableswitch` 形态）。该属性在类初始化时读取，两种配置必须分两次 JVM 运行。
- 「阈值以上是否仍然字节码更快」只能给出结构性论证，不给出实测数值，报告会写明这一限制。

### 11.5 规模点与用例编号

`@Setup` 会打印每个规模点的 `bytecode` 可达性、访问器方法总数、分片叶子数与估算类字节数，用于确认配置生效。

| 编号 | 域 | 规模点 | 被测入口 |
| :--- | :--- | :--- | :--- |
| PF-019-F1 / F2 | 字段读 / 写（字节码） | 50 / 150 / 300 / 450 / 451 / 1000 / 2000 / 5000 | `getInt` / `setInt`（末端索引） |
| PF-019-F3 / F4 | 字段读 / 写（handle） | 同上 | 同上 |
| PF-019-F5 ~ F8 | 字段 `Object` 口径读 / 写 | 同上 | `get` / `set` + 回读，与历史字段降级校准（§8）同型 |
| PF-019-M1 / M2 | 方法零参调用 | 100 / 300 / 500 / 692 / 693 / 1000 / 2000 / 5000 | `intInvoke(index, instance)`（P0 桶） |
| PF-019-C1 / C2 | 构造器实例化 | 25 / 125 / 126 / 200 / 500 / 1000 / 2000 | `newInstance(index, args)`（三参构造器） |
| PF-019-B1 | 字段域构建成本 | 50 / 450 / 1000 / 5000 | `SingleShotTime`：仅目标类 / +字节码访问器 / +handle 访问器 / +首次调用 |

- 450、692、125 是阈值对应的可达边界；451、693、126 是略超点，用于确认降级确实发生在边界上而不是别处。
- 方法域取全零参形态：`MethodSharding` 的 P0 桶就是零参定长入口，参数维度对分片决策的影响由 `PF-002`（§7）单独覆盖，本用例不重复。
- 构造器域取三参形态：构造器签名必须唯一，三参 + 16 类型池可枚举 4096 个不同签名；单构造器宽参数形态见 `PF-003`（§5）。

### 11.6 公平性

- 同一动态生成类、同一实例、同一末端索引、同一次运行内的两条路径；JMH 配置完全相同。
- handle 侧直接调用聚合层在字节码路径不可用时委托的同一个基础 invoker 类（`FieldVarHandleInvoker` / `MethodHandleInvoker` / `ConstructorHandleInvoker`），调用形态与聚合层转发一致。
- 字段与方法口径取定长入口（`getInt` / `intInvoke`），不引入 `Object[]` 与装箱差异；构造器域两条路径都要分配实例，`gc.alloc.rate.norm` 用于核对。
- 每次调用都使用同一末端索引，覆盖最宽分派分支，不随迭代变化。

### 11.7 判定标准

- **拐点**：字节码 `ns/op` 首次超过 handle `ns/op`，且超出两者的误差区间。
- 误差区间重叠，或差值 ≤ 0.1 ns，记「无可测差异」。
- 阈值以上没有字节码数据，不得以 handle 自身的耗时变化推断拐点。

### 11.8 运行方式

构建与通用短跑命令见 §1.4；本基准的 JMH 类匹配为 `.*ShardThresholdBenchmark.*`，短跑参数为 `-wi 3 -i 5 -w 500ms -r 500ms -prof gc`。

分片前（强制不分片）对照需另起一次 JVM，并追加 `-jvmArgsAppend "-Dbytebean.shard.threshold=100000"`；构建成本用同一 jar 的 `ShardBuildCostBenchmark`（`SingleShotTime`，3 预热 + 5 测量）。

环境：Temurin JDK 17.0.21.1、JMH 1.37、单机单线程、`AverageTime`（ns/op）。实测记录见 `docs/性能报告/0.6.0-JMH性能报告.md`。

### 11.9 关联

- 阈值算法与常量：`docs/core/规范/ai-ByteCodeBudgetScore设计规范.md`
- 阈值原始校准：`PF-004`（§9）、`PF-005`（§10）、`PF-006`（§8）
- 封装后路径与单次调用成本：`PF-018`，不在本文档范围
- 对照维度与标签：§1.3、§1.5
