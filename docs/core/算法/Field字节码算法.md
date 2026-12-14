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

`FieldByteCodeInvoker` 是按目标类缓存生成类实例的工厂，无委托层、不设 Java 层索引校验；合法性由生成方法的分派校验决定：N>1 为 tableswitch 分派区间，N=1 直接路径为唯一合法索引比较。方法体内先做实例强转（`aload_2; checkcast; astore`），实例类型不符抛 `ClassCastException`，故强转先于索引分派。VarHandle 回退路径无 tableswitch，非法时先按目标类强转实例再判索引；因此两路径在实例类型错误与非法索引并存时都报 `ClassCastException`。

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

字节码路径不在 `FieldByteCodeInvoker` 委托前校验；合法性由生成方法的分派校验决定（N>1 为 tableswitch default，N=1 直接路径为唯一合法索引比较），非法输入统一经异常工厂抛 `Invalid field index`：

| 输入 | 校验落点 | 结果 |
| :--- | :--- | :--- |
| 索引为负或 ≥ N | 生成方法分派校验（tableswitch default / N=1 索引比较） | `Invalid field index` |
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

## 七、通用 get / set 的动态分片

当通用 get / set 入口的单片体估算 > `FreqInlineSize`(325) 时，拆成「公开 router + 私有叶子」。分片决策由 `FieldSharding.decide(fields, isGetter)` 动态计算，getter 与 setter 独立决策、各自枚举最优片宽。

### 7.1 分片决策流程

```
1. SHARD_THRESHOLD_OVERRIDE / SHARD_SHIFT_OVERRIDE 系统属性传正值 → 直接使用
2. N ≤ 1 → 不分片（K=1 时 router 白加一层）
3. estimateSingleBody ≤ 325 → 不分片
4. 单片体 > 325 → 枚举 shift = 2..7
   对每个 shift：
     K = ceil(N / 片宽)
     maxLeaf = 21 + 片宽 × (4 + caseBytes)
     getter router = 27 + 11×K,  setter router = 33 + 12×K
     maxLeaf > 2×325 跳过
   选 total = router + maxLeaf 最小的 shift
5. anyValid=false → 兜底不分片
```

### 7.2 单片体估算

- getter：header(4) + 20 + N × (4 + caseBytes=5) = 24 + 9N
- setter：header(5) + 20 + N × (4 + caseBytes=7) = 25 + 11N

getter case=5（aload + getfield + box + areturn），setter case=7（aload + aload + unbox + putfield + areturn），比方法域保守的 9 精确。

### 7.3 结构

1. **N=1 直接路径**：`FieldGetterByteCode`（切片大小 = 1）/ `FieldSetterByteCode`（可写字段数 = 1）在实例强转后比较唯一合法局部索引，不等则跳方法末尾由 `throwInvalidIndexViaFactory` 抛 `Invalid field index`，相等再写单 case 逻辑；getter 期望索引为 `low`，setter 期望索引为 `low + firstWritablePos`，分片叶子 size = 1 走同一路径。
2. **router**：先完成一次目标类型强转，再以 `index >>> shift` 选择叶子。router 不做字段访问相关操作，只负责路由。
3. **叶子**：每个叶子只覆盖同一高位分片内的连续局部索引。get 叶子签名 `(int, TargetClass)`，set 叶子签名 `(int, TargetClass, Object)`——router 已完成 checkcast，叶子不再重复。
4. **set 叶子内部过滤不可写字段**：通用 set 的可写字段只在前 W 个位置（排序保证），分片后每个 set 叶子内部扫描找到本分片内可写字段的局部索引范围 `[switchLow, switchHigh]`，从这个下界发 tableswitch；final 字段索引自然落叶子 default，统一抛 `Invalid field index`。
5. **set router 跳过全 final 的 shard**：某些高位桶可能全是 final 字段，router 的 tableswitch 只包含含可写字段的 shard 编号。
6. **只分片通用入口**：8 个特化 getter + 8 个特化 setter 覆盖字段子集，单片体积天然可内联，不分片。
7. **阈值可覆盖**：系统属性 `bytebean.shard.threshold` / `bytebean.shard.shift` 传正值覆盖。
