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

所有入口都以**原始声明类局部索引**为分派键，生成类直接分派、无换算（工厂不设委托层；N=1 直接路径见 §7.3）：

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
| 局部索引越界 / 不属于本入口 | 生成方法分派校验（N>1 tableswitch default / 多段入口最终兜底；N=1 直接路径索引比较） | `IllegalArgumentException`，`Invalid method index: <原局部索引>` |
| 分派键命中 | 生成方法段表 | 正常调用，返回值语义不变 |
| 引用实参类型不兼容 | `checkcast` / `unbox` | `ClassCastException` 原样透出 |
| 基本类型实参为 `null` | `unbox` | `NullPointerException` 原样透出 |
| 实例为 `null` / 类型不符 | `checkcast` 与调用指令 | `NullPointerException` / `ClassCastException` 原样透出 |
| 目标方法自身抛异常 | 目标方法 | 原样透出，不包装 |

校验顺序统一为「统一索引边界 → 实例强转 → 分派校验（tableswitch 或 N=1 直接路径索引比较）→ 参数适配」。`MethodByteCodeInvoker` 为纯工厂，不做任何前置校验；句柄路径保留 `checkIndex` 后再做参数适配，基本返回入口另有返回类型判定（无 tableswitch，类型判断无法下沉）。README 未声明“非法索引 + 实例类型不符”两错并存的优先级，本改造不新增对外承诺。

## 六、体积与分派成本

记异常工厂约 27 字节，每个调用点约 7 字节；`tableswitch` 表体为 `4k+13`（k 为该段命中数）。返回类型特化入口的段数取决于该返回类型散布的参数桶数，表体为各段 `4kᵢ+13` 之和，段间以 default 串联。

本次改造删除了入口层的映射表构造与查表、区间比较与减法，生成方法只把 `tableswitch` 下界从 0 改为段首局部索引并为返回类型入口多发若干段表。热路径收益来自 Java 层零校验、零换算；降级评分公式与阈值不改。

## 七、0 参 / 1 参入口与通用 invoke 的动态分片

当 0 参桶、1 参桶或全量方法的通用 invoke 单片体估算 > `FreqInlineSize`(325) 时，拆成「公开 router + 私有叶子」。分片决策由 `MethodSharding` 动态计算，不走硬编码阈值。三类入口分片结构同构（router 先 checkcast + 高位选叶子，参数适配下沉叶子），仅单片体估算、router 分支数与叶子签名不同。

### 7.1 分片决策流程

```
1. SHARD_THRESHOLD_OVERRIDE / SHARD_SHIFT_OVERRIDE 系统属性传正值 → 直接使用
2. N ≤ 1 → 不分片（K=1 时 router 白加一层，成本反而更高）
3. estimateSingleBody 或 estimateGeneralBody ≤ 325 → 不分片
4. 单片体 > 325 → 枚举 shift = 2..7（片宽 4..128）
   对每个 shift：
     K = ceil(N / 片宽)
     maxLeaf = 21 + 片宽 × (4 + caseBytes)   // 叶体估算
     router  = 28 + (P0:11 / P1:12 / general:12) × K
     total   = router + maxLeaf
     maxLeaf > 2×325 跳过（方法 case 小，放宽）
   选 total 最小的 shift
5. 所有候选 shift 都被过滤（anyValid=false）→ 兜底不分片
```

### 7.2 单片体估算

- P0（0 参 getter）：header(5) + 20 + N × (4 + caseBytes=9 保守) = 25 + 13N
- P1（1 参 setter）：header(6) + 20 + N × (4 + caseBytes=9 保守) = 26 + 13N
- **通用 invoke**：header(7) + 20 + N × (4 + caseBytes=40 保守) = 27 + 44N
  caseBytes=40 按最坏情况估算：取参（平均 2 参数）+ invokevirtual(3) + 装箱返回值(4)。通用 invoke 每 case 比 P0/P1 复杂得多，单片体膨胀快得多——50 方法即达 2227 字节远超 325，远早于 P0/P1 触发分片。

### 7.3 结构

1. **N=1 直接路径**：ByteCode 类（`MethodP0ByteCode` / `MethodP1ByteCode` / `MethodByteCode`）在 `write()` 开头检查列表大小 = 1 时，跳过 tableswitch，改为在实例强转后比较唯一合法局部索引 `sole.index()`，不等则跳方法末尾由 `throwInvalidIndexViaFactory` 抛 `Invalid method index`，相等再写单 case 逻辑；分片叶子 size = 1 走同一路径。
2. **router**：先完成一次目标类型强转，再以 `index >>> shift` 选择叶子。router 不做参数类型操作，参数适配（checkcast / unbox / box）完全下沉到叶子内部。
3. **叶子**：每个叶子只覆盖同一高位分片内的连续局部索引，并以该片段的真实首索引为 `tableswitch` 下界。三类叶子签名：
   - 0 参叶子：`(int, TargetClass)`
   - 1 参叶子：`(int, TargetClass, Object)`
   - 通用 invoke 叶子：`(int, TargetClass, Object[])`
   
   router 已完成一次目标类型强转并存回 slot 2，叶子 slot 2 已是 TargetClass（通过 `targetInstanceAtSlot2=true` 告知 ByteCode 类不再 checkcast）。通用 invoke 叶子复用 `MethodByteCode` 类，重载构造器接受 `low` 与 `targetInstanceAtSlot2` 参数。
4. **边界兜底**：router 区间外索引落 router default；叶子区间内但不属于本入口的索引落叶子 default。两处都用原局部索引调用统一异常工厂，消息与单片实现一致。
5. **未分片入口**：定长 `invoke2`~`invoke5`、基本类型返回 / 参数特化入口仍使用单片算法（覆盖方法子集，单片体积天然可内联）。统一索引、`MethodAccessors` 路由与 `MethodGroup` 排序均不改变。
6. **阈值可覆盖**：系统属性 `bytebean.shard.threshold` / `bytebean.shard.shift` 传正值覆盖决策，-1（默认）走动态。

## 八、落地要点

- 所有入口以原始局部索引为分派键，生成器把桶首 / 段首索引传给写入器，`tableswitch` 下界必须与 `MethodGroup` 的连续段首索引同源；N=1 直接路径须比较该入口唯一成员的局部索引 `sole.index()`，不等经统一异常工厂抛出。
- `MethodGroup` 的返回类型排序键是返回类型特化多段分派的前提；改动排序必须同步生成器、写入器与 `MethodAccessors` 的局部索引映射。
- 返回类型特化入口由写入器扫描全量列表自行分段，生成器不再预筛该类型方法列表。
- `default` 是真实异常路径，异常消息必须含调用方传入的原局部索引；跨桶索引不得被错派。
- 索引布局、排序口径、`MethodAccessors` 路由、解析器与 README 已同步；M-INV-01 / 02 / 03 继续生效。
- 写入器不做参数数量、参数类型、返回类型的运行时判断；分派统一用 `tableswitch`，分片仅额外使用高位右移与当前生成类私有方法调用。
