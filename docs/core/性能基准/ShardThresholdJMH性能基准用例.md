# ShardThreshold JMH 性能基准用例（PF-019）

## 1. 目标与边界

回答「分片布局（`FieldSharding` / `MethodSharding` / `ConstructorSharding`）引入之后，三个回退阈值的判定位置是否仍然成立」——即在阈值附近，字节码路径是否已经打不过 handle 回退路径。

- 只测量、只记录，不修改生产代码，不改任何一个阈值常量的值。
- 不含：并发、多态调用点、打包 / shade、冷启动后的类卸载。
- 单次调用成本（PF-018 的约 6 ns）是**回退路径的调用成本**，不是阈值依据；本用例的结论只讨论「规模拐点」。

## 2. 三个阈值的定位（以代码为准）

| 域 | 常量 | 值 | 判定点 | 判定输入 | 降级作用域 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 字段 | `ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE` | `450` | `FieldByteCodeInvokerGenerator.doGenerate` | 声明类自身字段数 > 450 | 整类回退 `FieldVarHandleInvoker` |
| 方法 | `ByteBeanConstant.METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD` | `0.13` | `MethodByteCodeInvokerGenerator.doGenerate` | `ByteCodeBudgetScore.methodByteCodeBudgetScore(方法数, 参数总数)` > 0.13 | 整类回退 `MethodHandleInvoker` |
| 构造器 | `ByteBeanConstant.CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD` | `0.12` | `ConstructorByteCodeInvokerGenerator.doGenerate` | `ByteCodeBudgetScore.constructorByteCodeBudgetScore(构造器数, 参数总数)` > 0.12 | 整类回退 `ConstructorHandleInvoker` |

三处判定都发生在 `createClass`（真正生成字节码）之前，输入只含未分片的成员数与参数数。**分片决策在 `createClass` 内部才发生，因此分片不会改变阈值判定位置**：分片只改变阈值以内那部分规模的调用成本，不移动阈值本身。本用例的实测用于验证这一点是否仍与性能事实一致。

## 3. 阈值换算到规模

| 域 | 形态 | 可达边界 | 依据 |
| :--- | :--- | :--- | :--- |
| 字段 | N 个字段 | N = 450 | 数量阈值，无参数维度 |
| 方法 | 全零参方法 | M = 692 | `(53 + 11M) / 58981.5 ≤ 0.13` |
| 方法 | N 字段 → 2N 方法（N 参） | N = 237 | `(53 + 32N) / 58981.5 ≤ 0.13` |
| 构造器 | 全零参构造器 | C = 270 | `(47 + 26C) / 58981.5 ≤ 0.12` |
| 构造器 | 单参构造器 | C = 195 | 同上，`ΣK = C` |
| 构造器 | 三参构造器 | C = 125 | 同上，`ΣK = 3C` |

阈值常量是接口内的编译期常量，没有系统属性覆盖入口；规模点超过可达边界后 generator 返回 `null`，字节码路径**在阈值以上不可观测**。

## 4. 路径可达性（与预期的差距）

- 阈值以内：同一目标类上同时建立字节码访问器与 handle 访问器，两条路径并列测量。
- 阈值以上：只存在 handle 访问器，这是生产的真实状态；字节码基准返回哨兵值 `-1`，该行的耗时无意义，曲线与比值必须剔除。本用例不通过改常量强行让字节码路径越过阈值。
- 分片开关用生产已有的系统属性 `bytebean.shard.threshold`：默认走动态决策（N ≥ 34 起自动分片），传 `100000` 即强制不分片（等价于分片布局引入前的单片 `tableswitch` 形态）。该属性在类初始化时读取，两种配置必须分两次 JVM 运行。
- 「阈值以上是否仍然字节码更快」只能给出结构性论证，不给出实测数值，报告会写明这一限制。

## 5. 规模点与用例编号

`@Setup` 会打印每个规模点的 `bytecode` 可达性、访问器方法总数、分片叶子数与估算类字节数，用于确认配置生效。

| 编号 | 域 | 规模点 | 被测入口 |
| :--- | :--- | :--- | :--- |
| PF-019-F1 / F2 | 字段读 / 写（字节码） | 50 / 150 / 300 / 450 / 451 / 1000 / 2000 / 5000 | `getInt` / `setInt`（末端索引） |
| PF-019-F3 / F4 | 字段读 / 写（handle） | 同上 | 同上 |
| PF-019-F5 ~ F8 | 字段 `Object` 口径读 / 写 | 同上 | `get` / `set` + 回读，与历史字段降级校准同型（见 `FieldInvokerDegradeScoreJMH性能基准用例.md`） |
| PF-019-M1 / M2 | 方法零参调用 | 100 / 300 / 500 / 692 / 693 / 1000 / 2000 / 5000 | `intInvoke(index, instance)`（P0 桶） |
| PF-019-C1 / C2 | 构造器实例化 | 25 / 125 / 126 / 200 / 500 / 1000 / 2000 | `newInstance(index, args)`（三参构造器） |
| PF-019-B1 | 字段域构建成本 | 50 / 450 / 1000 / 5000 | `SingleShotTime`：仅目标类 / +字节码访问器 / +handle 访问器 / +首次调用 |

- 450、692、125 是阈值对应的可达边界；451、693、126 是略超点，用于确认降级确实发生在边界上而不是别处。
- 方法域取全零参形态：`MethodSharding` 的 P0 桶就是零参定长入口，参数维度对分片决策的影响由方法域用例文档单独覆盖，本用例不重复。
- 构造器域取三参形态：构造器签名必须唯一，三参 + 16 类型池可枚举 4096 个不同签名；单构造器宽参数形态见构造器域用例文档。

## 6. 公平性

- 同一动态生成类、同一实例、同一末端索引、同一次运行内的两条路径；JMH 配置完全相同。
- handle 侧直接调用聚合层在无私有访问权时委托的同一个基础 invoker 类（`FieldVarHandleInvoker` / `MethodHandleInvoker` / `ConstructorHandleInvoker`），调用形态与聚合层转发一致，口径沿用 PF-018。
- 字段与方法口径取定长入口（`getInt` / `intInvoke`），不引入 `Object[]` 与装箱差异；构造器域两条路径都要分配实例，`gc.alloc.rate.norm` 用于核对。
- 每次调用都使用同一末端索引，覆盖最宽分派分支，不随迭代变化。

## 7. 判定标准

- **拐点**：字节码 `ns/op` 首次超过 handle `ns/op`，且超出两者的误差区间。
- 误差区间重叠，或差值 ≤ 0.1 ns，记「无可测差异」。
- 绝对值不跨环境使用，结论只用同一次运行内的相对关系。
- 阈值以上没有字节码数据，不得以 handle 自身的耗时变化推断拐点。

## 8. 运行方式

```bash
mvn -Pbenchmark -pl bytebean-benchmarks -am -DskipTests -Dgpg.skip=true package

# 分片后（动态决策）
java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main \
  ".*ShardThresholdBenchmark.*" -wi 3 -i 5 -w 500ms -r 500ms -prof gc -rf text

# 分片前（强制不分片）
java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main \
  ".*ShardThresholdBenchmark.*" -wi 3 -i 5 -w 500ms -r 500ms -prof gc -rf text \
  -jvmArgsAppend "-Dbytebean.shard.threshold=100000"
```

环境：Temurin JDK 17.0.21.1、JMH 1.37、单机单线程、`AverageTime`（ns/op）。构建成本用同一 jar 的 `ShardBuildCostBenchmark`（`SingleShotTime`，3 预热 + 5 测量）。实测记录见 [`性能报告/ShardThresholdJMH性能报告.md`](./性能报告/ShardThresholdJMH性能报告.md)。

## 9. 关联文档

- 阈值算法与常量：[`../规范/ai-ByteCodeBudgetScore设计规范.md`](../规范/ai-ByteCodeBudgetScore设计规范.md)
- 阈值原始校准：`FieldInvokerDegradeScoreJMH性能基准用例.md`、`MethodInvokerDegradeScoreJMH性能基准用例.md`、`ConstructorInvokerDegradeScoreJMH性能基准用例.md`
- 封装后路径与单次调用成本：[`AccessorFallbackJMH性能基准用例.md`](./AccessorFallbackJMH性能基准用例.md)（PF-018）
- 对照维度与标签：[`性能对照设计.md`](./性能对照设计.md)
