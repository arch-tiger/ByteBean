# HandleVsReflect JMH 性能基准用例（PF-017）

## 1. 目标与边界

回答「`VarHandle` / `MethodHandle` 是否真的比传统反射快」，以及快的部分到底来自机制本身还是来自「调用形态不装箱、不装配 `Object[]`」。

- 直接访问：类内字段直读 / 直写、直接方法调用、直接 `new`，作为理论下界。
- 传统反射：`Field.getInt` / `setInt` / `get` / `set`、`Method.invoke`、`Constructor.newInstance`；private 成员统一 `setAccessible(true)`。
- `VarHandle`：`MethodHandles.privateLookupIn` 取得的 `findVarHandle`，以 `get` / `set` 精确签名调用。
- `MethodHandle`：`findGetter` / `findSetter` / `findVirtual` / `findConstructor`，按四种调用形态分列——精确签名 `invokeExact`、签名多态 `invoke`（调用点类型已与句柄一致）、泛型 `asType` 到 `(Object...)Object`、变长 `invokeWithArguments`。

不含：并发、缓存未命中、`--add-opens` 缺失场景、ByteBean 自身实现（`BYTEBEAN` / `REFLECTASM` 已由 `PF-001` ~ `PF-003`、`PF-008` ~ `PF-009`、`PF-016` 覆盖）。本基准只测单线程稳态。

## 2. 夹具

| 夹具 | 形态 | 用途 |
| :--- | :--- | :--- |
| `HandleVsReflectEntity` | `private int intValue`、`private long longValue`、`private Object refValue`；三组 getter / setter；零参 `zeroArg()` 与一参 `oneArg(int)`；无参构造器与一参构造器 `(int)` | 四类被测点共用同一份实例与同一批成员 |

私有字段无法从基准类直读，故理论下界经夹具类内 `public` 桥接方法 `directReadXxx` / `directWriteXxx` 读写同一字段。这些方法是静态绑定且可被 JIT 内联，等价于字段直读；该写法属理论下界口径，不参与「机制快慢」的比值判定。

## 3. 调用形态口径

同一句柄对象在不同调用点上的开销不同，报告中必须按形态分列，不得以泛型形态代表 `MethodHandle`：

| 标签 | 调用点写法 | 每次调用的额外动作 |
| :--- | :--- | :--- |
| `METHODHANDLE_EXACT` | `(int) mh.invokeExact(entity, v)` | 无；调用点描述符与句柄类型逐位一致 |
| `METHODHANDLE_INVOKE` | `(int) mh.invoke(entity, v)` | 调用点类型与句柄一致时无需转换；仍是一次签名多态分派 |
| `METHODHANDLE_GENERIC` | `mh.asType((Object...)Object)` 后 `invoke` | 入参 / 返回值的装箱与拆箱，必要时 `checkcast` |
| `METHODHANDLE_VARARGS` | `mh.invokeWithArguments(entity, v)` | 装配 `Object[]`、基本类型入参装箱、返回值拆箱 |

`VarHandle.get` / `set` 本身即签名多态精确调用，无泛型形态，故只列一档。

**句柄必须是常量**：`VarHandle` / `MethodHandle` 全部声明为 `static final`。句柄实例若放在非 final 实例字段，JIT 无法把它当编译期常量，`get` / `set` / `invokeExact` 会退化为通用 invoke 路径（实测见报告 §八），此时比较的是「退化写法」而不是句柄机制。反射对象同样固化为常量，符合框架缓存后的真实形态。

## 4. 用例

| 编号 | 被测点 | 入口 | 观测口径 |
| :--- | :--- | :--- | :--- |
| PF-017-01 | 字段读 · 直接 | `directReadInt` / `Long` / `Ref` | 理论下界 |
| PF-017-02 | 字段读 · 反射 | `Field.getInt` / `getLong` / `get` | 反射读路径 |
| PF-017-03 | 字段读 · `VarHandle` | `VarHandle.get`（int / long / Object） | 精确签名 |
| PF-017-04 | 字段写 · 直接 | `directWriteInt` / `Long` / `Ref` | 理论下界，写后回读并 `consume` |
| PF-017-05 | 字段写 · 反射 | `Field.setInt` / `setLong` / `set` | 反射写路径 |
| PF-017-06 | 字段写 · `VarHandle` | `VarHandle.set`（int / long / Object） | 精确签名 |
| PF-017-07 | 字段读写 · `MethodHandle` | `findGetter` / `findSetter` 的 `invokeExact`；`invokeWithArguments` 读作对照 | 精确签名 vs 变长 |
| PF-017-08 | 方法调用 · 直接 | `zeroArg()` / `oneArg(v)` | 理论下界 |
| PF-017-09 | 方法调用 · 反射 | `Method.invoke` | 零参数用共享空 `Object[]`，一参数每次装配 `Object[]` 并装箱 |
| PF-017-10 | 方法调用 · `invokeExact` | 零参 / 一参 | 精确签名 |
| PF-017-11 | 方法调用 · `invoke` | 零参 / 一参 | 调用点类型与句柄一致 |
| PF-017-12 | 方法调用 · 泛型 | `asType((Object)Object)` / `asType((Object,Object)Object)` | 泛型转换 + 装箱 |
| PF-017-13 | 方法调用 · 变长 | `invokeWithArguments` | `Object[]` + 装箱 |
| PF-017-14 | 构造器 · 直接 | `new Entity()` / `new Entity(int)` | 理论下界 |
| PF-017-15 | 构造器 · 反射 | `Constructor.newInstance` | 零参 / 一参（装箱） |
| PF-017-16 | 构造器 · `invokeExact` | 零参 / 一参 | 精确签名 |
| PF-017-17 | 构造器 · `invoke` | 零参 / 一参 | 调用点类型与句柄一致 |
| PF-017-18 | 构造器 · 泛型 | `asType((Object)Object)` | 泛型转换 + 装箱 |
| PF-017-19 | 构造器 · 变长 | `invokeWithArguments` | `Object[]` + 装箱 |

写路径统一为「写入固定值后回读同一字段并 `consume`」；读路径与方法 / 构造器结果一律交给 JMH 返回值或 `Blackhole`，避免死代码消除。

## 5. 判定标准

- 量级判定：同一次运行内按四类分别比较，比值 < 1.2 且落在误差区间内记「无可测差异」；短跑误差可达 ±0.1 ns，绝对差值 ≤ 0.1 ns 一律记噪声。
- 分配判定：`gc.alloc.rate.norm` ≈ 0 B/op 视为无分配；出现稳定正值时按 B/op 反向核对装箱与 `Object[]` 装配。
- 不跨批次、不跨机器比较绝对数值；结论只使用同一次运行内的相对关系。
- 直接访问路径只作标尺，不参与「句柄 vs 反射」的胜负判定。

## 6. 运行方式

```bash
# 构建基准模块（仅 -Pbenchmark 时纳入构建）
mvn -Pbenchmark -pl bytebean-benchmarks -am -DskipTests -Dgpg.skip=true package

# 短跑：1 fork、2 次预热 + 3 次测量、每次 1s、附 GC 分配剖析
java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main \
  "HandleVsReflectBenchmark" -f 1 -wi 2 -i 3 -w 1s -r 1s -prof gc -rf text
```

环境：Temurin JDK 17.0.21.1、JMH 1.37、单机单线程、`AverageTime`（ns/op）。实测记录见 [`性能报告/HandleVsReflectJMH性能报告.md`](./性能报告/HandleVsReflectJMH性能报告.md)。

## 7. 关联文档

- 对照维度与分层口径：[`性能对照设计.md`](./性能对照设计.md)
- 说明：`性能对照设计.md` §4 规定不得用 `invokeWithArguments` 代表 `MethodHandle` 性能。本用例把泛型 / 变长形态**单列编号**（`PF-017-12` ~ `PF-017-13`、`PF-017-18` ~ `PF-017-19`），仅用于给出「形态差异」的量化值，结论中的 `MethodHandle` 性能一律以 `invokeExact` 口径为准。
