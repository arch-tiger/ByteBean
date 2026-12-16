# HandleVsReflect JMH 性能报告（PF-017）

## 一、运行条件

| 项 | 值 |
| :--- | :--- |
| 日期 | 2026-12-16 |
| 机器 | INTEL XEON PLATINUM 8582C，容器内可见 5 vCPU，9.8 GiB 内存，Linux 6.18.5 |
| JDK | Temurin 17.0.21.1（HotSpot，Server VM，默认参数） |
| JMH | 1.37 |
| 模式 | `AverageTime`，ns/op，单线程，1 fork / 基准方法，`-prof gc` |
| 预热 / 测量 | 2 次 × 1s 预热 + 3 次 × 1s 测量 |
| 命令 | `java -cp bytebean-benchmarks.jar org.openjdk.jmh.Main "HandleVsReflectBenchmark" -f 1 -wi 2 -i 3 -w 1s -r 1s -prof gc -rf text` |
| 夹具 | `HandleVsReflectEntity`：`private int/long/Object` 字段、三组 getter / setter、`zeroArg()` / `oneArg(int)`、无参与一参构造器 |

口径说明：

- 全部反射 / `VarHandle` / `MethodHandle` 入口都是 `static final` 常量（框架缓存后的真实形态）。这一点决定结论：句柄只有能被 JIT 当作常量时才会内联成字段 / 方法指令，非 final 的句柄字段会退化，见 §八。
- private 成员统一 `setAccessible(true)`；`VarHandle` / `MethodHandle` 经 `privateLookupIn` 获取。
- 每次测量只有 3 个样本，误差列偏宽（个别项误差大于均值，因单个迭代受同机其它负载扰动）；量级判定以两次独立短跑（500ms 档与 1s 档）一致为准，绝对值不跨环境使用。
- 直接访问路径为理论下界，不参与「句柄 vs 反射」的胜负判定。

## 二、结论

1. **字段读写：`VarHandle` 与直接字段访问同价，比反射快 3.4 ~ 5.8 倍。** 读 0.61 ns 对 0.58 ns（无差异），对反射 2.10 ns（3.4 倍）；写 0.48 ns 对 0.48 ns（无差异），对反射 2.57 ~ 2.79 ns（5.4 ~ 5.8 倍）。前提是句柄为常量且调用点精确签名。
2. **方法调用：`MethodHandle` 的 `invokeExact` / `invoke` 与直接调用同价，比反射快 4.8 ~ 9 倍。** 零参 0.58 ns 对直接 0.57 ns、反射 2.78 ns；一参 0.57 ns 对直接 0.58 ns、反射 5.17 ns。`invoke` 在调用点类型与句柄一致时与 `invokeExact` 无差异。
3. **构造器：`MethodHandle` 与直接 `new` 同价，反射慢 1.5 ~ 1.9 倍。** 3.6 ~ 3.8 ns 基本就是对象分配本身的成本（32 B/op），反射多出 16 ~ 24 B/op 的 `Object[]` 分配。
4. **快慢由「调用形态」决定，不由「句柄」决定。** 泛型 `asType` 形态多 0.7 ns（仅 `checkcast`）到 2.6 ns（含 int 装箱）；`invokeWithArguments` 为 58 ~ 89 ns、184 ~ 256 B/op，**比反射还慢 15 ~ 30 倍**。因此「句柄比反射快」只在精确签名形态成立。
5. **没有「句柄天生更慢」的证据。** 唯一变慢的场景是非 final 句柄字段导致无法内联（§八），那属于写法问题，不是机制问题。

## 三、字段读（ns/op，B/op）

| 写法 | 调用形态 | int | long | Object | B/op | 相对直接 |
| :--- | :--- | ---: | ---: | ---: | ---: | :--- |
| 直接读 | 类内字段直读 | 0.619 ± 0.943 | 0.578 ± 0.281 | 0.595 ± 0.035 | ≈0 | 1.00 |
| 反射 | `Field.getInt` / `getLong` / `get` | 2.098 ± 0.327 | 2.111 ± 1.292 | 2.167 ± 0.112 | ≈0 | 3.4 ~ 3.6× |
| `VarHandle` | `get`（精确签名） | 0.612 ± 0.439 | 0.600 ± 0.646 | 0.605 ± 1.227 | ≈0 | 1.0×（无差异） |
| `MethodHandle` | `findGetter` + `invokeExact` | 0.592 ± 0.260 | — | 0.620 ± 0.936 | ≈0 | 1.0×（无差异） |
| `MethodHandle` | `findGetter` + `invokeWithArguments` | 87.947 ± 91.409 | — | — | 224 | 142× |

## 四、字段写（ns/op，B/op）

| 写法 | 调用形态 | int | long | Object | B/op | 相对直接 |
| :--- | :--- | ---: | ---: | ---: | ---: | :--- |
| 直接写 | 类内字段直写 + 回读 | 0.483 ± 0.034 | 0.478 ± 0.041 | 1.049 ± 0.492 | ≈0 | 1.00 |
| 反射 | `Field.setInt` / `setLong` / `set` | 2.787 ± 6.542 | 2.573 ± 0.050 | 3.954 ± 0.519 | ≈0 | 3.8 ~ 5.8× |
| `VarHandle` | `set`（精确签名） | 0.483 ± 0.027 | 0.479 ± 0.047 | 1.081 ± 0.081 | ≈0 | 1.0×（无差异） |
| `MethodHandle` | `findSetter` + `invokeExact` | 0.546 ± 2.070 | — | — | ≈0 | 1.0×（无差异） |

Object 字段的直接写与 `VarHandle` 写都是 1.05 ~ 1.08 ns，约为 int / long 写的 2.2 倍，差值来自引用写屏障；反射写引用 3.95 ns，相对直接写的倍率（3.8×）低于基本类型（5.4 ~ 5.8×），因为两者都含屏障，反射的固定开销被摊薄。

## 五、方法调用（ns/op，B/op）

| 写法 | 调用形态 | 零参 | 一参 | B/op（零参 / 一参） | 相对直接 |
| :--- | :--- | ---: | ---: | :--- | :--- |
| 直接调用 | 静态绑定 | 0.570 ± 0.046 | 0.579 ± 0.064 | ≈0 / ≈0 | 1.00 |
| 反射 | `Method.invoke` | 2.775 ± 2.124 | 5.169 ± 16.776 | 16 / 24 | 4.9× / 8.9× |
| `MethodHandle` | `invokeExact`（精确签名） | 0.581 ± 0.183 | 0.574 ± 0.106 | ≈0 / ≈0 | 1.0×（无差异） |
| `MethodHandle` | `invoke`（调用点类型匹配） | 0.571 ± 0.047 | 0.618 ± 0.521 | ≈0 / ≈0 | 1.0×（无差异） |
| `MethodHandle` | `asType((Object)Object)` 泛型 | 1.274 ± 0.812 | 3.185 ± 2.338 | ≈0 / ≈0 | 2.2× / 5.6× |
| `MethodHandle` | `invokeWithArguments` 变长 | 88.948 ± 83.563 | 84.179 ± 38.872 | 224 / 224 | 156× / 145× |

零参反射的 16 B/op 是返回值 `int` 装箱的 `Integer`；一参反射的 24 B/op 是长度 1 的 `Object[]`（装箱的入参对象另有 `Integer` 缓存命中，未新增分配）。泛型 `MethodHandle` 零参只多一次 `checkcast`，一参多出入参拆箱 + 返回值装箱。

## 六、构造器（ns/op，B/op）

| 写法 | 调用形态 | 无参 | 一参 | B/op（无参 / 一参） | 相对直接 |
| :--- | :--- | ---: | ---: | :--- | :--- |
| 直接 `new` | 静态绑定 | 3.672 ± 4.121 | 4.377 ± 1.515 | 32 / 32 | 1.00 |
| 反射 | `Constructor.newInstance` | 5.705 ± 2.899 | 7.220 ± 2.147 | 48 / 56 | 1.6× / 1.6× |
| `MethodHandle` | `invokeExact` | 3.797 ± 0.577 | 3.622 ± 1.014 | 32 / 32 | 1.0×（无差异） |
| `MethodHandle` | `invoke` | 4.389 ± 0.539 | 4.284 ± 1.337 | 32 / 32 | 1.1×（噪声内） |
| `MethodHandle` | `asType((Object)Object)` 泛型 | — | 5.398 ± 0.337 | — / 32 | 1.2× |
| `MethodHandle` | `invokeWithArguments` | 58.523 ± 7.875 | 87.153 ± 74.605 | 184 / 256 | 15.9× / 19.9× |

构造器路径被对象分配主导（32 B/op 即一个实例），机制差异被摊薄：`MethodHandle` 与直接 `new` 落在噪声内，反射只多 1.5 ~ 1.9 倍且额外分配一个 `Object[]`（无参 16 B、一参 24 B）。

## 七、原因

- **内联与内建**：`static final` 的 `VarHandle` / `MethodHandle` 在调用点被 JIT 视为编译期常量，`get` / `set` / `invokeExact` 被内建展开为字段访问或 `invokevirtual`，因此与直接访问同价。`Method.invoke` / `Field.getInt` 的目标与参数形态在运行期才确定，无法内联，只能走完整调用与访问检查路径。
- **装箱与 `Object[]`**：反射一参调用每次装配 `Object[]` 并装箱入参、装箱返回值，这是它在一参方法（8.9 倍）比零参（4.9 倍）差距更大的直接原因。`invokeWithArguments` 更重：`Object...` 装配、`Arrays.asList` 包装、内部再转数组并 `asType`，一次调用产生 184 ~ 256 B/op。
- **泛型转换**：`asType` 到 `(Object...)Object` 后，`checkcast` 几乎免费（+0.7 ns），但一旦涉及基本类型就在调用点装箱 / 拆箱（+2.6 ns），成本主要来自装箱而非句柄机制。
- **写屏障**：Object 字段写（直接 1.05 ns、`VarHandle` 1.08 ns）约为 int / long 的 2.2 倍，这是 GC 写屏障成本，三种机制同样承担。
- **访问检查**：`setAccessible(true)` 已消除逐次权限判定，反射仍稳定在 2.1 ns（读）/ 2.6 ~ 2.8 ns（写），说明残余成本来自非内联的通用调用路径本身，而非权限检查。
- **多态与分派**：本基准的调用点都是单态的（同一句柄对象、同一接收者类型），`MethodHandle` 与 `VarHandle` 都享受单态内联；真实业务中若同一调用点交替使用多个句柄，内联会退化为分派，本报告不含该场景。

## 八、补充观察：句柄不是常量时会反转

本基准的早期版本把句柄放在**非 final 实例字段**中（其余条件相同，500ms × 2 预热 / 3 测量）：`VarHandle` 读 4.72 ns、`MethodHandle` 读 2.84 ns、反射读 2.50 ns，即句柄**比反射还慢**。原因是句柄实例无法被当作编译期常量，`get` / `invokeExact` 退化为通用 invoke 路径。该版本数据未计入正式结论，只用来说明结论的适用条件：句柄必须以 `static final` 或 `final` 字段（或等价的可常量折叠形式）缓存。

## 九、未覆盖的局限

- 只有 3 个测量样本 × 1s，误差列宽，只能判断量级；个别项（`reflectCallOneArg`、`reflectWriteInt`、`mhVarargs*`）单迭代受同机负载扰动，均值经两次独立短跑核对一致后才采用。
- 单线程、单实例、单态调用点；不含并发、多态 / megamorphic 调用点、继承链。
- 只覆盖 private 成员 + `setAccessible(true)`；public 成员、模块未开放（`--add-opens` 缺失）下的降级形态未测。
- 不含 `LambdaMetafactory`、`ReflectASM`、ByteBean 自身实现（已有 `PF-001` ~ `PF-003`、`PF-008` ~ `PF-009`、`PF-016` 覆盖）。
- 不含解释执行 / 冷启动 / `-Xint` / 关闭分层编译等非稳态对比。
- 夹具字段为 `int` / `long` / `Object` 三种；`double`、`boolean`、数组与 `volatile` 字段未测。
- 绝对数值与机器、JDK 版本强相关，不可跨环境引用；只可复现相对关系。
