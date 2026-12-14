# Field 字节码算法

本文档记录字段访问器（`FieldInvoker`）生成类的索引布局与分派算法，已实现。

## 一、要解决的问题

`tableswitch` 要求索引连续，特化方法（`getXxx` / `setXxx`）只匹配 k 个字段，却必须发出覆盖全部 N 个字段的跳转表：

| 指令 | 体积 |
| :--- | :--- |
| `tableswitch` | 1 + 对齐填充（0~3）+ 12 + 4N |
| 一次比较（`iload_1` + `pushInt` + `if_icmp`） | 5~7 |

实测 64 字段、每种基本类型 5 个的夹具：18 个方法（2 个通用 + 16 个特化）的表体合计 4,851 字节，占生成类代码量 6,880 字节的 70%。

解决思路是**让索引本身连续**：把字段排好序，每个方法就拥有自己的连续索引区间，区间之外一律走兜底，表体从 `4N+13` 降到 `4k+13`，分派仍是一次跳表。

## 二、两级排序布局

排序分两级，由 `ByteBeanMemberResolver.resolveFields` 一次产出。

**大范围：类层级。** 子类声明的字段整体在前，父类声明的字段整体在后，目标类自身为第 0 层，每向父类一层加 1。这一级保持现状不变。

**小范围：声明类自身的字段。** 在同一个声明类的字段内部，排序键按优先级依次为：

| 序 | 排序键 | 取值 | 服务于 |
| :--- | :--- | :--- | :--- |
| 1 | 可写性 | 可写在前，不可写（`final`）在后 | 通用 `set` |
| 2 | 类型段位 | `byte` 0 → `short` 1 → `int` 2 → `long` 3 → `float` 4 → `double` 5 → `boolean` 6 → `char` 7 → 引用类型 8 | 特化 `getXxx` / `setXxx` |
| 3 | 声明顺序 | class 文件成员顺序（现有 `fieldOrder`） | 可复现性 |

**为什么可写性排在类型前面。** 两条约束在同一个维度上互斥：通用 `set` 要的是「final 连续」，特化方法要的是「同类型连续」。可写性在前，setter 只需一次区间比较就能判掉全部不可写索引（不论类型），代价是特化 getter 的类型段被切成「可写段 + 不可写段」两张表；反过来类型在前，setter 必须为散落在各类型段内的 final 索引再发一张表或一条比较链，省下的字节又被还回去。因此优先保证通用入口。

**通用 `get` 不受排序约束。** 它覆盖全部索引，无论怎么排都是一张 `4N+13` 的表，是布局优化无法削减的固定成本。

第 3 键保证同段内顺序确定且可复现，排序结果与反射返回顺序无关。

### 区间定义

区间按声明类内的局部索引定义：写入器只接收同一声明类的字段列表（生成器与 `FieldAccessors` 的局部索引映射都按 `declaringClass` 过滤），因此下列区间在每个声明类内部成立。

设某个声明类的字段数为 N，其中可写字段数为 W：

- 可写区 `[0, W)`，不可写区 `[W, N)`——`final` 字段必然连续。
- 每种类型 T 在两个区内各占一段：可写段 `[wLo, wHi]`、不可写段 `[fLo, fHi]`，段为空则不存在。记 `k1 = wHi - wLo + 1`、`k2 = fHi - fLo + 1`。

## 三、各方法的分派算法

`FieldByteCodeInvoker` 是按目标类缓存生成类实例的工厂，无委托层、不设 Java 层索引校验；合法性由生成方法的 tableswitch 分派区间决定。方法体内先做实例强转（`aload_2; checkcast; astore`），实例类型不符抛 `ClassCastException`，故强转先于索引分派。VarHandle 回退路径无 tableswitch，非法时先按目标类强转实例再判索引；因此两路径在实例类型错误与非法索引并存时都报 `ClassCastException`。

### 通用 get

强转 → `tableswitch 0..N-1` → 逐项读取并装箱返回 → 区间外索引落 default 抛 `Invalid field index`。

### 通用 set

1. `W == 0`：方法体只留 `Invalid field index` 兜底。
2. 否则强转后发 `tableswitch 0..W-1`，逐项写入并返回。
3. 区间外索引落 default 抛 `Invalid field index`。

### 特化 getter

1. `k1 + k2 == 0`：该声明类没有此类型字段，方法体只留 `Invalid field index` 兜底。
2. 否则强转后串两张表：先 `tableswitch wLo..wHi`（k1 项，可写段），其 default 位置接 `tableswitch fLo..fHi`（k2 项，不可写段），两张表都未命中的索引落最终 default 抛 `Invalid field index`。
3. 某一段为空时该段整体省略，只有一段存在时退化为单表。

`final` 字段只读，特化 getter 必须能读到，所以不可写段不能省。

### 特化 setter

1. 可写区内该类型无字段（`k1 == 0`）：方法体只留 `Invalid field index` 兜底。
2. 否则强转后发 `tableswitch wLo..wHi`（k1 项），逐项写入并返回。
3. 区间外索引落 default 抛 `Invalid field index`。

## 四、行为等价性

字节码路径不在 `FieldByteCodeInvoker` 委托前校验；合法性由生成方法的 tableswitch 分派区间决定，非法输入统一落 default 抛 `Invalid field index`：

| 输入 | 校验落点 | 结果 |
| :--- | :--- | :--- |
| 索引为负或 ≥ N | 生成方法 default | `Invalid field index` |
| `final` 字段（任意类型）经 setter 入口 | 索引不在该类型可写段，落 default | `Invalid field index` |
| 可写但类型不符 | 索引不在该类型可写段，落 default | `Invalid field index` |
| 可写且类型相符 | 生成方法段表 | 正常读写 |
| 实例类型不符 | 生成方法强转（先于分派） | `ClassCastException` |

不可写区与类型段都体现为「索引是否命中该入口的分派段」，非法输入不再区分具体原因，统一为 `Invalid field index`。VarHandle 回退路径无 tableswitch，保留 `[0, W)` 写入边界与类型判定，并在判索引前按目标类强转实例；单错时消息口径与字节码路径一致，实例类型错误与非法索引并存时两路径均报 `ClassCastException`。

## 五、体积与分派成本

| 方法 | 原表体 | 当前表体 |
| :--- | :--- | :--- |
| 通用 get | `4N+13` | `4N+13`（不变） |
| 通用 set | `4N+13` | `4W+13` |
| 特化 getter | `4N+13` | `4(k1+k2)+13`，两段都非空时再 `+13` |
| 特化 setter | `4N+13` | `4k1+13` |

分派成本：生成方法内特化 getter 命中可写段为一次跳表、命中不可写段为两次；通用 set 与特化 setter 各只有一次跳表。索引校验的比较指令在 Java 层，由 JIT 随调用点内联，生成方法不再含区间比较、不可写分支与上界复核。

按生成类实测（解析 class 文件统计方法体 `code_length`，新旧写入器同一批夹具）：

| 夹具 | 字段数 | 代码量（原 → 当前） | 生成类（原 → 当前） |
| :--- | :--- | :--- | :--- |
| MixedEntity | 64 | 6,880 → 3,073 | 10,923 → 7,083 |
| FinalHeavyEntity | 46 | 3,003 → 1,105 | 5,942 → 3,911 |
| NoPrimitiveEntity | 7 | 796 → 345 | 2,970 → 2,371 |

区间布局单独落地时代码量为 3,271 / 1,322 / 556；校验外移后再减去 setter 的区间比较与不可写分支。

## 六、落地要点

- **索引顺序是对外行为契约。** `README.md` 已按新布局改写；解析器规范、访问器规范与索引相关用例同步。
- **合法性由分派区间保证，不另设 Java 层校验。** 生成方法按同源字段列表发连续段跳转表，区外索引落 default 抛 `Invalid field index`；`FieldByteCodeInvoker` 只负责按类缓存并返回生成类实例。
- **排序必须落在 `ByteBeanMemberResolver.resolveFields`。** 字节码写入器的跳转表、VarHandle 回退路径的 `[0, W)` 边界与 `FieldAccessors` 的局部索引映射都从它派生，只有同源才能保证两条实现路径的索引语义一致。
- **区间假设依赖「同一声明类的字段列表」。** 生成器与 `FieldAccessors.localIndexMapFor` 都按 `declaringClass` 过滤；若将来改为跨类列表，可写区与类型段的连续性都不再成立，写入器与 VarHandle 回退路径的边界判定必须同步改造。
- **大范围一级不动。** 子类块仍整体在父类块之前，按名查询命中子类、父子同名字段各自保留的行为不变。
- **方法域与构造器域不动。** `BeanCopier` 经方法域入口（`indexOfMethod` / `indexOfParams`）配对，不消费字段索引，不受影响。
- **规模阈值待重新评估。** `FIELD_SHARDING_THRESHOLD_VALUE` 原本卡的是特化方法的 `4N` 表，新布局下约束来自通用 get 的 `4N+13`，是否上调需实测。

## 七、通用 get / set 的高位分片（2026-12-14 落地）

当通用 get / set 入口覆盖的字段数超过 **48** 时，不再把全部分支放在一个公开方法中，而是拆成「公开 router + 私有叶子」。结构与方法域 0 参 / 1 参入口完全同构：

1. **router**：先完成一次目标类型强转，再以 `index >>> 5` 选择叶子；片宽固定为 32。router 不做任何字段访问相关的操作，只负责路由。
2. **叶子**：每个叶子只覆盖同一高位分片内的连续局部索引。get 叶子签名 `(int, TargetClass)`，set 叶子签名 `(int, TargetClass, Object)`——router 已完成 checkcast，叶子不再重复。
3. **set 叶子内部过滤不可写字段**：通用 set 的可写字段只在前 W 个位置（排序保证），分片后每个 set 叶子内部扫描找到本分片内可写字段的全局索引范围 `[switchLow, switchHigh]`，从这个下界发 tableswitch；final 字段索引自然落叶子 default，统一抛 `Invalid field index`。
4. **set router 跳过全 final 的 shard**：某些高位桶可能全是 final 字段，router 的 tableswitch 只包含含可写字段的 shard 编号。
5. **只分片通用入口**：8 个特化 getter + 8 个特化 setter 覆盖字段子集，单片体积天然可内联，不分片。
6. **阈值与片宽**：阈值 48、片宽 32（shardShift=5），与方法域一致。可通过系统属性 `bytebean.shard.threshold` / `bytebean.shard.shift` 覆盖。

分片后 router ~50 字节 + 每个 leaf ~250 字节，全部 < 325（FreqInlineSize），可被 JIT 独立内联。单片 get 方法体约 1000 字节、set 约 1250 字节，显著超内联阈值。

## 附录 A：分片性能实测

### A.1 同配置 A/B（阈值 48，片宽 32，通用 get + set 同构分片）

**环境**：JDK 17.0.21.1（Eclipse Adoptium Temurin），OpenJDK 64-Bit Server VM，JMH 1.37，1 fork，2 轮预热 + 2 轮测量，每次 500 ms。Entity 为 Field100Entity（101 字段，全 Integer 引用类型）。

同一 JVM 环境、同一 benchmark 配置，唯一变量是入口是否启用分片。baseline 通过 `-Dbytebean.shard.threshold=10000` 强制关闭分片。

**Field100（101 字段，分片 4 片）**

| 路径 | baseline（单片） | 分片后 | 变化 | vs ReflectASM |
| :-- | --: | --: | --: | --: |
| byteBeanGet | 2.199 | **1.000** | **-55%** | **-53% ✓** |
| byteBeanSet | 3.215 | **2.611** | **-19%** | **-6% ✓** |
| reflectasmGet | 2.140 | 2.144 | — | — |
| reflectasmSet | 2.716 | 2.767 | — | — |

**Field50（51 字段，分片 2 片）**

| 路径 | baseline（单片） | 分片后 | 变化 | vs ReflectASM |
| :-- | --: | --: | --: | --: |
| byteBeanGet | 2.543 | **0.947** | **-63%** | **-54% ✓** |
| byteBeanSet | 3.865 | **2.564** | **-34%** | **-3% ✓** |
| reflectasmGet | 2.111 | 2.058 | — | — |
| reflectasmSet | 5.158 | 2.646 | — | — |

**Field10（12 字段，自然不分片，单片）**

| 路径 | Score (ns/op) |
| :-- | --: |
| byteBeanGet | 1.255 |
| byteBeanSet | 5.027 |
| reflectasmGet | 0.757 |
| reflectasmSet | 3.909 |

**关键发现**：Field50（51 > 48 临界场景）分片收益最大——get 从 2.5ns 降到 0.95ns（-63%），set 从 3.9ns 降到 2.6ns（-34%）。Field100 分片后 byteBeanGet（1.0ns）快过 ReflectASM（2.1ns）53%，byteBeanSet（2.6ns）接近 ReflectASM（2.8ns）持平。

**与 Method 分片对比**：Field getter 分片收益（-55% ~ -63%）略高于 Method 0 参 getter（-26%），Field setter 分片收益（-19% ~ -34%）也高于 Method 1 参 setter（持平）。原因是 Field 单片方法体（get ~1000 字节、set ~1250 字节）普遍比 Method 单片（0参 ~575 字节、1参 ~1100 字节）更大，JIT 内联问题更严重，分片消除的 tableswitch 调度开销比例更高。

### A.2 字节码规模对比（Field100）

| 入口 | 模式 | router | 叶子数 | 单片方法体 |
| :-- | :-- | --: | --: | --: |
| get | 分片 | ~50 instr | 4 | — |
| get | 单片 | — | — | ~404 instr（~1000 字节） |
| set | 分片 | ~55 instr | 4 | — |
| set | 单片 | — | — | ~505 instr（~1250 字节） |

分片后每个 leaf 约 25 字段 × 4-5 指令 = 100-125 instr（~250 字节），全部 < 325（FreqInlineSize）。router 约 50-55 instr（~130 字节），同样可独立内联。额外 invokespecial（router → leaf）在 JIT 内联后完全消失（private 方法无 override，最易内联）。
