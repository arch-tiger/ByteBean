# 变更记录

按领域分组、组内按日期倒序。测试类文档不保留变更记录；废弃编号直接删除（见 [`工程规范.md`](./工程规范.md) 3.1.5）。

## core

| 日期 | 变更 | 影响 |
| :--- | :--- | :--- |
| 2026-12-15 | 新增 PF-016 分层开销拆解基准 `LayerCostDecompositionBenchmark`（直接访问 / 裸生成访问器 / 聚合层 / 单字段实体 / bimorphic 调用点，字段与方法域对称）与三份夹具；同步用例文档、[`性能报告/LayerCostDecompositionJMH性能报告.md`](./core/性能基准/性能报告/LayerCostDecompositionJMH性能报告.md) 与索引 | 仅基准与文档：get 1.17 ns、set 1.18 ns，距裸 Java 约 2 倍；聚合层约 0.25 ns、tableswitch 无可测成本、多态调用点 +0.19 ns，结论为已接近该访问模型下限，生产代码与对外契约不变 |
| 2026-12-15 | 方法域异常口径与字节码路径对齐（选项 E）：`MethodHandleInvoker` 的调用分支对 `RuntimeException` / `Error` 直接重抛，受检 `Throwable` 经 sneaky-throw 助手原样抛出，不再包装；生成器与字节码路径零改动。README「异常访问」方法行改为「两条实现路径均原样透出（含受检异常）」单行；同步 ai- 规范 §3.2 / M-INV-06 / §5、human- 规范 §5、[`构造器异常收敛方案.md`](./core/算法/构造器异常收敛方案.md) 的选项 E 状态、两份用例文档与业务分析 BT-023、`docs/RELEASE.md` 与索引 | 句柄路径的 `Error` 与受检异常均不再被包装，两路径异常类型、消息、实例身份与 `getCause()` 一致；其余调用与查询行为不变 |
| 2026-12-15 | 构造器域 `args == null` 口径统一（D6）：`ConstructorHandleInvoker` 删去 `args == null` 短路，数量校验与字节码路径同序读取 `args.length`，两路径均抛 `NullPointerException`；README「异常访问」构造器表新增「参数数组为 `null` 且有参」行。新增 EB-038（基础层）与 EB-013（聚合层），同步 ai- 规范 §3.3 / §5 / C-INV-06、[`构造器异常收敛方案.md`](./core/算法/构造器异常收敛方案.md) 的 D6 状态、[`Constructor字节码算法.md`](./core/算法/Constructor字节码算法.md)、两份用例文档、`docs/RELEASE.md` 与索引 | 句柄路径异常类型由 `IllegalArgumentException` 变为 `NullPointerException`，类型与消息均由 JVM 生成、与字节码路径一致；索引越界、参数数量不符、无无参构造器与其余异常不变 |
| 2026-12-15 | 补真实跨版本对照：在 `/tmp` 临时目录检出 `fc72397` 并手工回退 P0 两项构造基线，两侧均以 `-Pbenchmark` 构建后同配置短跑；新增四个只依赖改造前 API 的基线变体基准（`AccessorQueryBaselineBenchmark`、`AccessorBuildBaselineBenchmark`、`MethodZeroArgEntryBaselineBenchmark`、`BeanCopierCopyBaselineBenchmark`）。同步用例文档 §4.1 / §7、性能报告与索引 | 索引查询 558→4.7 ns（≈118×）、字段 471→3.8 ns（≈124×）；`MethodGroup.of` 98 µs→16 ns（≈6100×），但三个 `*Accessors.of` 稳态成本不变（改造前已由访问器自身缓存保护，修正既有仿真结论）；零参调用默认配置无差异、标量替换失效时 2.676→0.943 ns 且 16→0 B/op。工作区未回退代码、未提交 |
| 2026-12-15 | 新增三个受控对照基准并完成短时实测：`PF-010` 索引查询（`AccessorIndexLookupBenchmark`）、`PF-011` 访问器构造（`AccessorStartupBenchmark`）、`PF-013` 零参定长入口（`MethodTypedZeroArgEntryBenchmark`，含 `-prof gc` 与关闭标量替换的敏感性对照）；新增 `AccessorBenchmarkRunner` 并挂入 `CoreBenchmarkRunner`，夹具 `TypedMethodEntity`。同步三份用例文档、[`性能报告/优化验证JMH性能报告.md`](./core/性能基准/性能报告/优化验证JMH性能报告.md)、性能对照设计 §1 / §7、索引 | 仅基准与文档：查询哈希化约 77 倍、聚合层缓存命中相对重建约 400 倍（量级结论）；零参定长入口在默认配置下无可测差异，关闭标量替换后对照形态 +16 B/op、约 2.8 倍耗时，定长入口与共享空数组等价；生产代码与对外契约不变 |
| 2026-12-15 | 构造器域两路径异常收敛（`0.6.0`）：`ConstructorHandleInvoker` 两个入口改为 `RuntimeException` 与 `Error` 原样重抛、仅包装受检异常，与字节码路径一致。README「异常访问」表 9 处同步（两路径同型、新增构造器自身异常两行、反查越界与 API / 命名规则补充）。新增用例 EB-036 / EB-037 / EB-012 与 BT-018，同步 ai-/human- 规范 §3.3 / §5 / C-INV-06、两份用例文档、[`构造器异常收敛方案.md`](./core/算法/构造器异常收敛方案.md) 状态、`docs/RELEASE.md` 与各 `pom.xml` 版本号 | 句柄路径异常类型变精确、`getCause()` 由被包对象变为 `null`，`Error` 不再被包成 `RuntimeException`；`args == null` 且有参（D6）仍保持差异；索引越界、参数数量不符与无无参构造器的异常不变 |
| 2026-12-15 | `MethodAccessors` 新增 `indexOfName(String)`（按名命中统一索引中首个同名方法）与 `memberNameOf(int)`（索引反查方法名）；`FieldAccessors` 新增 `fieldNameOf(int)`；`ConstructorAccessors` 新增零参重载 `indexOfParams()`。新增用例：方法域 FT-019 / FT-020 / EB-008 / EB-009、字段域 FT-023 / EB-012、构造器域 FT-019 / EB-011 与 BT-016 / BT-015 / BT-015，同步访问器规范 §2.3 / §3.1 / §3.2 / §3.3 / M-INV-10 / F-INV-08 / C-INV-09 / §5、索引 | 纯新增：按名查询与反查互逆，调用方可自建「名称 → 索引」表；既有入口的匹配口径、`-1` 与异常语义不变 |
| 2026-12-15 | `*Invoker` 三接口 Javadoc 声明非 SPI；`core.support` 新增 `package-info.java` 与 `@Internal`（标注 `ByteBeanMemberResolver`、`ReflectUtil`）。同步工程规范 §4.2、解析器规范 §1、访问器规范 §2.3 / §5 | `support.*` 定位明确，签名随版本可演进；接口新增入口可用 `default` 提供，实现类无需重编译 |
| 2026-12-15 | 新增 [`构造器异常收敛方案.md`](./core/算法/构造器异常收敛方案.md)：构造器域两路径异常收敛的目标语义、差异清单（含两处未登记差异）、完整实现代码、兼容性影响、版本策略选项与推荐、README 待改段落、用例调整清单。索引同步 | 仅方案，未改 README、未改生产代码、未统一异常行为；现状契约与两路径差异保持不变 |
| 2026-12-15 | `MethodGroupTest` 的 7 条既有用例登记为 `MethodGroup测试用例.md` 的 FT-001 ~ FT-007（分桶索引回指全量清单、全量索引连续唯一、桶内连续、空目标类型可判定），新增 BT-003 并同步 BT 映射、索引与测试类登记 | 仅补登记，测试代码与行为不变；`MethodGroup.java` 与 `MethodGroupTest.java` 的文档列指向新用例文档 |
| 2026-12-15 | 新增 `MethodGroup` 独立测试文档（`MethodGroup业务测试分析文档.md` BT-001 ~ BT-002、`MethodGroup测试用例.md` DF-001 ~ DF-003，独立起编并在文档内说明编号口径）；`MethodGroup.of` / `localOf` 全局与局部视图一致性从 `MethodInvoker测试用例.md` 的 DF-006 与 `MethodInvoker业务测试分析文档.md` 的 BT-022 迁出，测试类改为 `support/model/scenario/MethodGroupConsistencyTest`。索引同步 | 仅测试文档与用例归属调整，测试行为不变；方法域 FT / EB 仍由原文档承载 |
| 2026-12-15 | `MethodInvoker` 新增 8 个基本类型返回值零参定长 `default` 入口（`<t>Invoke(int, Object)`），转发同类型变长入口并复用包内常量 `MethodInvokerArgs.EMPTY`；生成器、写入器、聚合层、调用方均零改动。新增 FT-048 ~ FT-057、EB-056 ~ EB-061、BT-021，同步访问器规范 §2.3 / M-INV-09 / §5、算法文档状态与索引 | 调用点省去每次零长数组分配；源码与二进制兼容（`default` 不产生新抽象成员）；异常语义、生成类体积与评分不变 |
| 2026-12-15 | 新增 [`MethodInvoker零参返回入口算法.md`](./core/算法/MethodInvoker零参返回入口算法.md)：基本类型返回值特化入口补零参定长重载的两条路线（接口 `default` 转发 / 生成真实方法）、写入器零改动的槽位论证、实测体积与异常差异、验证与用例设计。索引同步 | 仅设计与实测记录，不改变现有契约、生成器与用例；路线 A 已落地 |
| 2026-12-15 | 解析与分组结果按类缓存：`resolveFields` / `resolveMethods` / `resolveConstructors` 返回 Caffeine 弱键弱值的不可变列表（与 `ReflectUtil` 一致）；`MethodGroup` 新增 `of` 全局视图与 `localOf` 局部视图的同类弱引用缓存，聚合层与两个基础 invoker 改用 `localOf`。同步解析器规范 INV-09 / §2 / §5、访问器规范 §2.2 / §3.2 | 访问器创建期全量解析由 3~7 次降为 1 次且跨子类共享；条目可随值被 GC 提前回收，不随 Class 常驻；索引空间、顺序、异常与对外的空 `Holder` 语义不变 |
| 2026-12-15 | 索引查询去线性扫描与数组克隆：三个聚合访问器在构建期建立「名称 → 成员槽位」只读视图（方法域槽位固化参数类型 / 返回类型、构造器域按参数个数分桶），按名 / 按签名查询改为哈希命中 + 同名重载内比较。同步访问器规范 §2.2 / §2.3 | 查询由 O(成员总数) 降为 O(同名重载数)，不再产生 `getParameterTypes()` 克隆；命中值、`-1` 与 `NullPointerException` 语义不变 |
| 2026-12-14 | 构造器域低风险微优化：`ConstructorSharding` 按真实参数类型 / 下标宽度 / tableswitch 对齐 / router 分支 / 异常工厂兜底精确估算；`unboxOrCast` 目标为 `Object` 时跳过 `checkcast`；生成类 N>1 索引越界改走共享异常工厂，`ConstructorByteCodeInvoker` 异常构造走冷路径。同步 ai- 规范、Constructor 算法 | 分片体估算更准确；热方法体更短；异常类型、消息、校验顺序与对外契约不变 |
| 2026-12-14 | `ConstructorAccessors.newInstance(int, Object...)` 删除无参索引快路径，恢复直接透传；同步 ai- 规范 §3.3 / §5、Constructor 算法 | 热方法体积与分支减少；异常与「无参忽略多传」语义不变 |
| 2026-12-13 | `MethodByteCodeInvoker` 降为纯工厂（对齐 `FieldByteCodeInvoker`）：`create` 返回 `Holder<MethodInvoker>`、`of` 返回 `MethodInvoker`，删委托层。同步 `MethodAccessors`、基准字段、ai- 规范、索引、算法 | 少一层委托；对外行为不变 |
| 2026-12-13 | 方法域参数类型不符统一抛 `ClassCastException`：删字节码 23 处与句柄 7 处 CCE→IAE 包装，句柄保留 `WrongMethodTypeException`→IAE。同步 README、`MethodInvoker` Javadoc、ai-/human- 规范、算法、用例 | 少一层异常构造；README 路径差异仍仅构造器域两类；其余异常不变 |
| 2026-12-13 | 返回类型纳入 `MethodGroup` 排序键，`PrimitiveMethodByteCode` 按同返回类型连续段串多张 tableswitch，`MethodByteCodeInvoker` 删映射表 / `checkReturnType`。同步 ai- 规范、算法、用例 / 业务分析、索引 | 跨桶同返回类型仍 O(1)；入口零校验；新增 EB-054 / BT-020；契约与评分不变 |
| 2026-12-13 | method 多数入口按声明类局部索引直接分派：删区间校验与换算，生成器传桶首 / 段首为 tableswitch 下界；`MethodHandleInvoker` 基本返回入口去重复 `checkIndex`。同步 ai- 规范、算法、用例、索引 | 热路径少一次比较 / 减法；新增 EB-053；契约与评分不变 |
| 2026-12-12 | 新增 [`Constructor字节码算法.md`](./core/算法/Constructor字节码算法.md)：参数数量校验从生成方法上移到 `ConstructorByteCodeInvoker`，生成类只留分派与构造调用，删数量异常工厂。同步 ai- 规范 §3.3 / §5 | 生成类省 137~1357 字节（C=1~21）；索引 / 契约 / C-INV / 评分不变 |
| 2026-12-12 | 新增 [`Method字节码算法.md`](./core/算法/Method字节码算法.md)：入口归属校验与序号换算上移到 `MethodByteCodeInvoker`，生成方法只对 `0..k-1` 分派，10 个写入器统一连续表。同步 ai- 规范 §3.2 / §5 | 表体与总方法数脱钩，生成类体积下降；索引 / 契约 / 评分不变 |
| 2026-12-12 | `ConstructorAccessors` 构建期记录无参构造器索引，`newInstance(int, Object...)` 命中时转调 `newInstance()`；同步 ai- 规范 §5 | 路径更短；异常与「无参忽略多传」语义不变 |
| 2026-12-12 | 方法统一索引按声明类分组（子类在前），组内保留参数个数分桶；`MethodAccessors` 当前类前缀段直连 `methodInvokers[0]`，索引校验拆两段。同步 ai- 规范 §3.2 | 任意继承深度 O(1)；统一索引值随分组调整（README 未规定排序）；局部索引 / 消息 / API 不变 |
| 2026-12-12 | 字段聚合层当前类前缀段直连 `fieldInvokers[0]`，跳过 `localIndexes` 加载，索引校验拆两段。同步 ai- 规范 §3.1 | 少一次依赖数组加载；仍 O(1)；索引 / 消息 / API 不变 |
| 2026-12-12 | 字段索引区间校验从生成字节码上移到 `FieldByteCodeInvoker`，生成方法只留实例强转与连续段表；同步 [`Field字节码算法.md`](./core/算法/Field字节码算法.md) 与 ai- 规范 | MixedEntity 3,271→3,073、FinalHeavyEntity 1,322→1,105 字节；校验先于强转；契约不变 |
| 2026-12-12 | 字段索引改为「子类在前 → 可写性 → 字段类型 → 声明顺序」，写入器按索引区间分派；新增 [`Field字节码算法.md`](./core/算法/Field字节码算法.md) | 特化表体 `4N+13`→`4k+13`，生成类降 30%~56%；解析器 / 访问器规范与用例同步 |
| 2026-12-10 | 无参创建按参数个数 0 绑定构造器，缺失统一抛 IAE（`No no-arg constructor: <类名>`）；`ConstructorP0ByteCode` 改收无参构造器 | 不再依赖索引 0；README 与 ai/human 规范同步 |
| 2026-12-10 | `newInstance()` 定为独立零参实现（C-INV-08），同步接口 Javadoc 的构造器排序口径 | 防止退化为带索引转发，保留性能 |
| 2026-12-10 | human- 解析器 / 访问器简报对齐 README：synthetic / 桥接 / 内部类构造器准入、同类声明顺序、空 `Holder` 与权限失败口径 | 移除失效偏差描述 |
| 2026-12-10 | 构造器句柄路径参数数量不符显式转 IAE，访问失败由聚合层返回空 `Holder` | 异常映射与回退对齐 README；ai- 规范差异表同步 |
| 2026-12-10 | `ByteBeanMemberResolver` 放开 synthetic / 桥接 / 内部类构造器，按 class 文件成员顺序建索引 | 准入与顺序对齐 README；解析器规范差异表同步 |
| 2026-12-10 | 按 README 重写 Resolver / 访问器 / ByteCodeBudgetScore 的 ai- 规范：修正准入、异常透传、回退与空 `Holder` 口径，登记代码偏差，实现细化集中标注 | README 为唯一契约；`human-` 调整为简报；实现与用例按差异表待修正 |
| 2026-12-10 | 顶层 `设计规范.md` / `测试规范.md` / `工程规范.md` 合并为单一 [`工程规范.md`](./工程规范.md)，原两份删除；依赖隔离与编码约定迁入，访问器边界并入 `ai-访问器设计规范.md` | 顶层规范单一入口；领域规范与测试方法不变 |
| 2026-12-10 | core 性能对照维度、Bean 规模映射与基准编号独立为 `core/性能基准/性能对照设计.md` | 工程规范只保留通用测试方法 |

## extensions

| 日期 | 变更 | 影响 |
| :--- | :--- | :--- |
| 2026-12-15 | 新增 `PF-015` 类型化入口复制对照基准（`BeanCopierTypedEntryBenchmark`，10 / 100 属性，含 `-prof gc`）：无 registry 走类型化定长入口，非空受控 registry 强制 Object 路径。同步用例文档、[`性能报告/BeanCopierTypedEntryJMH性能报告.md`](./extensions/性能基准/性能报告/BeanCopierTypedEntryJMH性能报告.md) 与索引 | 仅基准与文档：类型化路径 100 属性分配 1.1 B/op，确认快路径无装箱；Object 路径每属性约 21–34 B 与 3.7–7.4 ns 的差值主要来自逐属性 `ConverterKey` 与查表，属类型化入口收益上界，不据此宣称大幅提升 |
| 2026-12-15 | 就地写复制计划按属性类型预选类型化 getter / setter 入口：getter 返回类型与 setter 参数类型相同且为基本类型时，快路径直接调用 `intInvoke` / `invokeInt1` 等定长入口，跳过装箱；引用类型、类型不匹配与 `registry` 非空的调用仍走 Object 路径。新增 FT-038、EB-047 与 BT-022，同步 ai-BeanCopier 规范 §3.4 / INV-10 与用例文档 | 复制结果、null 语义、异常类型与消息、计划缓存与每次复制的查找开销均不变；基本类型属性每属性少一次装箱 / 拆箱 |
| 2026-12-15 | 创建入口的目标实例工厂与复制计划同生命周期缓存：`BeanCopier.copy` 每份对象不再查 `ConstructorAccessors` 与 `indexOfParams()`，无参构造器存在性校验与访问器解析在类型对首次调用时完成一次；`copyInto` 不经过该校验——合法就地写目标可以没有无参构造器。新增 FT-037，同步 ai-BeanCopier 规范 §3.4 / INV-09 / §5、用例文档与索引 | 每份对象的两次缓存查询降为一次计划查询；复制结果、null 语义、异常类型与消息（`no accessible constructor found` / `no no-arg constructor`）均不变 |
| 2026-12-15 | 补真实跨版本对照：基线为提交 `fc72397`（`resolveCopierFresh` 尚未删除），新增只依赖公共 `copyInto` 重载的 `BeanCopierCopyBaselineBenchmark`，两侧同配置短跑。同步用例文档 §4.1、[`性能报告/BeanCopierPlanCacheJMH性能报告.md`](./extensions/性能基准/性能报告/BeanCopierPlanCacheJMH性能报告.md) §五、索引 | 带 registry 入口 4530→297 ns（N=10，≈15.2×）、33671→2239 ns（N=100，≈15.0×）；无 registry 入口两侧同为缓存命中、差异在噪声内，确认差值来自计划解析；工作区未回退代码、未提交 |
| 2026-12-15 | 新增受控对照基准 `PF-014`（`BeanCopierPlanCacheBenchmark`）：`copyInto` 缓存命中 vs 基准内经 `CopyResolver.resolve` 每份重建计划的等价仿真，覆盖 N = 10 / 100 与带 / 不带非空 registry 四种形态。新增用例文档与 [`性能报告/BeanCopierPlanCacheJMH性能报告.md`](./extensions/性能基准/性能报告/BeanCopierPlanCacheJMH性能报告.md)，同步索引 | 仅基准与文档：缓存命中相对每份重建低 13 ~ 17 倍（N=10 约 0.26 µs 对 3.9 µs，N=100 约 1.9 µs 对 33 µs）；带 registry 入口命中只多一次 `isEmpty()` 规范化；复制行为与契约不变 |
| 2026-12-15 | `BeanCopier` 的带 `ConverterRegistry` 入口改用与无 Registry 入口相同的按类型对缓存计划，删除每次现解析的 `resolveCopierFresh`；计划与 registry 无关，转换仍在执行期按当次注册表逐属性查表。新增 FT-035 / FT-036 / EB-045 / EB-046，同步 ai-/human-BeanCopier 规范 §3.4 / INV-07 / §5、ai-Converter §5、用例与业务分析 BT-014、场景用例公共约定、索引 | 每份对象的完整反射配对降为每类型对一次；复制结果、null 语义、异常与转换语义不变，后注册的转换器对下一次调用立即生效 |
| 2026-12-15 | `BeanNamingUtil` 的成员视图改为取自 core `ByteBeanMemberResolver.resolveMethods`，只保留权限与 synthetic / 桥接两项收窄；`BeanCopier` 无参构造器判定改用 core 新增的零参 `indexOfParams()`。新增 `BeanNamingUtil` FT-013，同步用例文档公共约定 | 消除与 core 两套成员准入规则漂移；视图内容、空入参消息与复制结果不变；每次 `copy` 少一次零长数组分配 |
| 2026-12-10 | BeanCopier ai- 规范移除「extensions 自带第二套字节码生成器」的错误表述 | 与「ASM 仅 core 使用」一致 |
| 2026-12-10 | BeanCopier 契约修正：bridge / synthetic 方法不进入复制视图，README、规范、用例、代码与 `BeanNamingUtil` 同步 | 复制范围收紧；core 访问器不受影响 |
| 2026-12-10 | 按 README 重写 BeanCopier ai- 规范，落实复制范围表并登记桥接方法偏差 | README 为唯一契约；实现与用例按差异表待修正 |
| 2026-12-10 | BeanCopier / Converter 规范按 README 重写，实现约定集中标注；按读者切分为 `human-` / `ai-` 两份 | `ai-` 为执行依据、`human-` 为简报；规则内容不变，README、索引与引用同步 |
