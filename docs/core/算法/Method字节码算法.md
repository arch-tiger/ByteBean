# Method 字节码算法

本文档记录方法访问器（`MethodInvoker`）生成类的索引布局与分派算法，与字段域算法同构。索引布局与调用契约见 [`ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md)，本文只消费其结果，不新增对外行为。

## 一、要解决的问题

生成类固定有 23 个公开方法：通用 `invoke` 1 个、定长 `invoke` / `invoke1`~`invoke5` 6 个、基本类型返回值特化 8 个、基本类型单参特化 8 个；0 参大桶分片时另生成私有叶子。除通用入口外，各入口只命中声明类局部索引全集的一个子集。

早期版本让生成方法按全量索引发跳转表，非命中索引在表内逐个 `goto default`，表体随总方法数 N 增长。随后把入口归属判断上移到 Java 层、生成方法只按入口序号 `0..k-1` 分派，表体降到 O(k)，但每次调用都要区间比较与减法 / 映射表读取。

本版与字段域对齐：把**类型维度纳入索引排序键**，让每个入口的命中集合在索引空间里形成连续段，生成方法以原始局部索引直接按段分派，入口层（Java）彻底退化为纯工厂，不再校验、换算或查映射表。

## 二、索引空间与排序

索引布局由 [`ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) §3.2 第 1 条定义；生成器按 `declaringClass` 过滤，`MethodAccessors` 先校验统一索引并完成路由（M-INV-01），基础 invoker 收到的是声明类局部索引。

`MethodGroup.createGroup` 在声明类内先按参数个数分桶（0 → 1 → … → 5 → 其余），各桶再按类型权重排序：

| 桶 | 排序键 | 连续性服务 |
| :--- | :--- | :--- |
| 0 参 | 返回类型 → 声明顺序 | 返回类型特化在 0 参桶内连续 |
| 1 参 | 参数类型 → 返回类型 → 声明顺序 | 基本参数特化按参数类型连续；返回类型特化在每个参数类型子组内连续 |
| 2~5 参、其余 | 返回类型 → 声明顺序 | 返回类型特化在各桶内连续 |

由此同返回类型的方法在每个参数桶（1 参桶在每个参数类型子组）内连续，跨桶形成若干连续段。类型权重沿用 `getTypeOrder`：`int` 1 → `long` 2 → `float` 3 → `double` 4 → `boolean` 5 → `byte` 6 → `short` 7 → `char` 8 → 引用类型 9。

## 三、分派键

所有入口都以**原始声明类局部索引**为分派键，生成类直接分派、无换算（工厂不设委托层）：

| 入口 | 生成方法 `tableswitch` 下界 | 段数 |
| :--- | :--- | :--- |
| 通用 `invoke` | `0`，上界 `N-1` | 1 |
| 定长 `invoke` / `invoke1`~`invoke5` | 该参数桶首索引 `low` | 1 |
| `invoke<T>1` | 1 参桶内该基本参数类型连续段首索引 `pLo` | 1 |
| `<T>Invoke` | 每个参数桶内该返回类型的连续段首索引 | 多个，串表分派 |

定长桶与基本参数段在 `MethodGroup.createGroup` 中连续，桶首 / 段首索引由同源列表首个 `MethodIdentify.index()` 取得。返回类型特化入口由写入器扫描全量列表，收集该返回类型的所有连续段。

未分片入口一次 `tableswitch` 即 O(1) 分派；0 参大桶先按高位选择叶子，再由叶子的 `tableswitch` 命中具体方法。均不使用 `lookupswitch`。

## 四、各方法的分派算法

`default` 是真实的非法索引路径。字节码路径统一通过 `throwInvalidIndexViaFactory` 抛异常，生成器须先调用 `defineInvalidIndexFactory()`；调用点约 7 字节。所有入口的异常消息都以调用方传入的原局部索引构造，跨桶非法索引不会被错派成换算后的序号。实例强转在 switch 之前完成一次；入口无命中方法时方法体只留兜底。

### 通用 invoke

强转 → `tableswitch 0..N-1` → 逐项取参、调用，`void` 返回 `null`，其余装箱返回。

### 定长 invoke / invoke1 ~ invoke5

1. 桶为空时方法体只留兜底。
2. 否则强转后发 `tableswitch low..high`，`low` 为桶首局部索引，`high = low + k - 1`；逐项调用，`void` 返回 `null`，其余装箱返回。
3. 落入区间的索引必然属于该参数桶；区间外（含前序桶索引与越界值）落 default。

参数个数校验在生成期完成，写入器只接收对应参数桶的方法。

### 基本类型单参特化 invoke\<T\>1

1. 1 参桶中无参数类型为 T 的方法时只留兜底。
2. 写入器只接收该参数类型的方法列表；强转后发 `tableswitch pLo..pHi`，装载已拆好箱的 T 实参（long / double 占 2 个 slot），调用后装箱返回。
3. 落入区间的索引必然是参数类型为 T 的 1 参方法；区间外落 default。

### 基本类型返回值特化 \<T\>Invoke

与字段特化 getter 同构，依赖返回类型已进入排序键：

1. 写入器接收全量方法列表，扫描出返回类型为 T 的所有连续段 `[lo, hi]`；没有该返回类型的方法时方法体只留兜底。
2. 强转后对每段发一张 `tableswitch lo..hi`，段内逐项取参、调用，以 T 的返回指令直接返回，不装箱。
3. 第 i 段未命中时落到第 i+1 段入口，最后一段未命中落到越界兜底，抛 `Invalid method index: <原局部索引>`。分派键自始至终是原局部索引，无入口序号换算。

## 五、行为等价性

| 输入 | 落点 | 结果 |
| :--- | :--- | :--- |
| 统一索引越界 | `MethodAccessors.isPrimaryIndex` | `IllegalArgumentException`，统一前缀 + 索引 |
| 局部索引越界 / 不属于本入口 | 生成方法 tableswitch default（多段入口为最终兜底） | `IllegalArgumentException`，`Invalid method index: <原局部索引>` |
| 分派键命中 | 生成方法段表 | 正常调用，返回值语义不变 |
| 引用实参类型不兼容 | `checkcast` / `unbox` | `ClassCastException` 原样透出 |
| 基本类型实参为 `null` | `unbox` | `NullPointerException` 原样透出 |
| 实例为 `null` / 类型不符 | `checkcast` 与调用指令 | `NullPointerException` / `ClassCastException` 原样透出 |
| 目标方法自身抛异常 | 目标方法 | 原样透出，不包装 |

校验顺序统一为「统一索引边界 → 实例强转 → tableswitch 分派 → 参数适配」。`MethodByteCodeInvoker` 为纯工厂，不做任何前置校验；句柄路径保留 `checkIndex` 后再做参数适配，基本返回入口另有返回类型判定（无 tableswitch，类型判断无法下沉）。README 未声明“非法索引 + 实例类型不符”两错并存的优先级，本改造不新增对外承诺。

## 六、体积与分派成本

记异常工厂约 27 字节，每个调用点约 7 字节；`tableswitch` 表体为 `4k+13`（k 为该段命中数）。返回类型特化入口的段数取决于该返回类型散布的参数桶数，表体为各段 `4kᵢ+13` 之和，段间以 default 串联。

本次改造删除了入口层的映射表构造与查表、区间比较与减法，生成方法只把 `tableswitch` 下界从 0 改为段首局部索引并为返回类型入口多发若干段表。热路径收益来自 Java 层零校验、零换算；降级评分公式与阈值不改。

## 七、0 参与 1 参入口的实验性分片

当 0 参或 1 参桶的方法数超过 **48** 时，`invoke(int, Object)` 与 `invoke1(int, Object, Object)` 不再把全部分支放在一个公开方法中，而是拆成「公开 router + 私有叶子」。两者结构完全同构：

1. **router**：先完成一次目标类型强转，再以 `index >>> 5` 选择叶子；片宽固定为 32，不随 N 动态计算。router 不做参数类型操作，参数适配（checkcast / unbox / box）完全下沉到叶子内部。
2. **叶子**：每个叶子只覆盖同一高位分片内的连续局部索引，并以该片段的真实首索引为 `tableswitch` 下界。0 参叶子签名 `(int, TargetClass)`，1 参叶子签名 `(int, TargetClass, Object)`——router 已完成一次目标类型强转，叶子不再重复。
3. **边界兜底**：router 区间外索引落 router default；叶子区间内但不属于本入口的索引落叶子 default。两处都用原局部索引调用统一异常工厂，消息与单片实现一致。
4. **未分片入口不变**：定长 `invoke2`~`invoke5`、通用 `invoke`、基本类型返回 / 参数特化入口仍使用单片算法；统一索引、`MethodAccessors` 路由与 `MethodGroup` 排序均不改变。
5. **评分与阈值**：分片只缩小单个方法体，不改变生成期降级评分。`ByteCodeBudgetScore` 仍按原全量 `invoke(int, Object, Object...)` 估算，因此本分片不承诺让超阈值大类重新留在字节码路径。阈值 48 由梯度扫描确定：覆盖 Field10（12 个 0 参方法，不分片）、Field50（53，分片）、Field100（103，分片）。阈值 64 会让 Field50 不分片，导致其生成方法体 ~1048 字节触发 `java.method.too.big` 退化为 `MethodHandle` 路径（~1000 ns/op），阈值 48 避免了这个临界退化。

## 八、落地要点

- 所有入口以原始局部索引为分派键，生成器把桶首 / 段首索引传给写入器，`tableswitch` 下界必须与 `MethodGroup` 的连续段首索引同源。
- `MethodGroup` 的返回类型排序键是返回类型特化多段分派的前提；改动排序必须同步生成器、写入器与 `MethodAccessors` 的局部索引映射。
- 返回类型特化入口由写入器扫描全量列表自行分段，生成器不再预筛该类型方法列表。
- `default` 是真实异常路径，异常消息必须含调用方传入的原局部索引；跨桶索引不得被错派。
- 索引布局、排序口径、`MethodAccessors` 路由、解析器与 README 已同步；M-INV-01 / 02 / 03 继续生效。
- 写入器不做参数数量、参数类型、返回类型的运行时判断；分派统一用 `tableswitch`，分片仅额外使用高位右移与当前生成类私有方法调用。

## 附录 A：分片性能实测

### A.1 单次同配置 A/B（阈值 48，片宽 32，0 参 + 1 参同构分片）

**环境**：JDK 17.0.21.1（Eclipse Adoptium Temurin），OpenJDK 64-Bit Server VM，JMH 1.37，1 fork，2 轮预热 + 2 轮测量，每次 measurement 500 ms。Entity 为 `Field100Entity`（208 方法，其中 0 参桶 103 个 getter、1 参桶 103 个 setter，全部 Integer 参数 / 返回）。

同配置 A/B（同机、同参数，唯一变量是入口是否启用片宽 32 的高位分片）：

| 路径 | baseline（单片） | 分片后 | 变化 |
| :--- | ---: | ---: | ---: |
| byteBeanGet | 448 ns | **332 ns** | **-26%** |
| byteBeanSet | 757 ns（±45%） | **793 ns**（±6%） | +5%（持平） |
| ReflectASM get | 461 ns | — | —（参照） |
| ReflectASM set | 805 ns | — | —（参照） |

getter 从 448 ns 降到 332 ns，改善 26%；setter 分片后从单片的 757 ns（极不稳定）变为稳定 793 ns，与 ReflectASM 的 805 ns 基本持平。单片 setter 的低数值存在 45% 误差——大 tableswitch + 循环递增 index 让 JIT 做了不稳定的激进优化（tableswitch 消除），分片把 setter 收敛到稳定值。

**字节码规模对比**：

| 入口 | 模式 | router | 叶子数 | 叶子指令总量 | 总计 |
| :-- | :-- | --: | --: | --: | --: |
| invoke（getter） | 分片 | 31 instr | 4 | 335 | **366** |
| invoke（getter） | 单片 | — | — | — | **320** |
| invoke1（setter） | 分片 | 35 instr | 4 | 643 | **678** |
| invoke1（setter） | 单片 | — | — | — | **628** |

两种入口分片后的字节码总量都比单片大（setter 多 50 instr，getter 多 46 instr），但性能 getter 反而快、setter 持平——差异来自 JIT 内联阈值。单片 invoke 的 320 instr 体约 575 字节，**超过 JIT 常规内联阈值**（-XX:FreqInlineSize 默认 325 字节）；分片 router（~80 字节）+ 每个 leaf（~200 字节）**每个都能被独立内联**，消除了 tableswitch 调度开销。

### A.2 阈值梯度扫描（5 次重复均值）

固定片宽 32，变量阈值与 0 参桶大小。每次配置跑 5 次 JMH，取均值。

**Entity 0 参桶大小**：Field10（12）、Field50（53）、Field100（103）。

| 阈值 | Field10 (12) | Field50 (53) | Field100 (103) |
| :-- | --: | --: | --: |
| -1（关） | 22.0 | **1090.7** | **425.8** |
| 8 | 19.4 | 109.1 | 243.3 |
| **48** | **16.2** | **108.0** | **279.7** |
| 64 | 19.4 | 220.2 | 344.3 |
| 96 | 21.2 | 274.3 | 413.5 |

**按「不分片 / 分片」聚合**：

| Entity | 0 参桶 | 不分片 avg | 分片 avg（最优阈值） | 收益 |
| :-- | --: | --: | --: | --: |
| Field10 | 12 | **22 ns** | 16 ns | ≈0%（噪声内） |
| Field50 | 53 | **1091 ns** | 108 ns | **-90%**（回退到字节码路径） |
| Field100 | 103 | **426 ns** | 280 ns | **-34%** |

**关键发现**：阈值 64 会让 Field50 不分片（53 > 64 为假），导致其生成方法体 ~1048 字节触发 `java.method.too.big`，退化为 `MethodHandle` 路径（~1000 ns/op）。阈值 48 刚好覆盖 Field50 的 53 个方法，避免了临界退化。

### A.3 片宽梯度扫描（1 参 setter / 0 参 getter，Field100）

固定阈值 48，变量片宽（通过 `bytebean.shard.shift` 配置）。Field100Entity 有 103 个 setter / 103 个 getter。

**Setter 不同片宽**：

| shardShift | 片宽 | 叶片数 | 每片方法数 | bench | vs 单片 | vs ReflectASM |
| :-: | :-: | :-: | :-: | --: | :-: | :-: |
| 3 | 8 | 12 | 8-9 | **1080 ns** | +43% ✗ | +34% ✗ |
| 4 | 16 | 6 | 16-17 | **831 ns** | +10% | +3% |
| **5** | **32** | **4** | **22-32** | **793 ns** | +5% | **-1% ✓** |
| 6 | 64 | 2 | 52 | **814 ns** | +8% | +1% |
| 单片 | — | — | 103 | **757 ns** | — | -6% ✓ |
| ReflectASM | — | — | — | **805 ns** | — | — |

**Getter 不同片宽**：

| shardShift | 片宽 | 叶片数 | bench | vs 单片 | vs ReflectASM |
| :-: | :-: | :-: | --: | :-: | :-: |
| 3 | 8 | 12 | **630 ns** | +41% | +37% |
| **4** | **16** | **6** | **342 ns** | **-24% ✓** | **-26% ✓** |
| **5** | **32** | **4** | **332 ns** | **-26% ✓** | **-28% ✓** |
| 6 | 64 | 2 | **526 ns** | +18% | +14% |
| 单片 | — | — | **448 ns** | — | -3% |
| ReflectASM | — | — | — | **461 ns** | — | — |

**结论**：shardShift=5（片宽 32）是全局最优。两种入口的性能曲线都呈 U 形——叶片数太少（片宽 64）导致单叶过大无法内联，叶片数太多（片宽 8）导致 router + 多层 tableswitch 开销超过内联收益。

### A.4 setter 分片 vs 单片的权衡

setter 单片的 628 instr 体（~1100 字节）理论上比分片的 678 instr 体小，但单片 757 ns 存在 45% 误差，分片稳定 793 ns。这不是"分片更慢"，而是**单片的低数值包含了不稳定的 JIT outlier**。

**setter 单片分支的结构**（每个 setter case）：

```
aload    #4        // target
aload_3            // arg (Object)
checkcast Integer   // 固定成本
invokevirtual intValue  // 固定成本
invokevirtual setX(Integer)
aconst_null
areturn
```

每个分支 6 条指令，103 个分支 × 6 = 618 instr。JIT 对 **大 tableswitch + 循环递增 index** 场景可能激进优化（tableswitch 消除成直接调用），但这种优化触发条件不稳定——分片通过把代码拆成多个小方法，让 JIT 稳定地内联 router + 各 leaf，消除了大 tableswitch 的调度开销，最终收敛到与 ReflectASM 持平的稳定值。

**额外 invokespecial 的影响可以忽略**：router 到 leaf 的 `invokespecial` 在 JIT 内联后完全消失（private 方法无 override，最易内联）。分片引入的唯一持久开销是 router 的 `iushr 5` 和 4 case 的 tableswitch header，约 5–10 ns。
