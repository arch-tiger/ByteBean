# LayerCostDecomposition JMH 性能基准用例（PF-016）

## 1. 目标与边界

回答「get / set 还能不能再往下压」，把 `*Accessors` 的调用成本按层拆开，逐层取理论下界：

- 理论下界：直接字段读写 `entity.value` / 直接 getter / setter 调用，不经任何库代码。
- 机制层：裸生成访问器（`FieldByteCodeInvoker.of(...)` 返回的生成类实例、`MethodByteCodeInvokerGenerator` 生成的方法 invoker），只含接口调用、checkcast、索引分派与字段 / 方法指令。
- 聚合层：`FieldAccessors.getInt` / `setInt`、`MethodAccessors.intInvoke` / `invokeInt1`，在机制层之上叠加统一索引转换与路由分支。
- 分派形态：单字段实体（生成体无 tableswitch）与多字段实体（tableswitch）对照；同一调用点交替两个实体（bimorphic 接口分派）。

不含：装箱路径（已由 PF-014 覆盖）、并发、缓存未命中、`--add-opens` 缺失、`MethodHandle` 回退（已由 PF-014 覆盖）。基准只测单线程稳态。

## 2. 夹具与索引

| 夹具 | 形态 | 用途 |
| :--- | :--- | :--- |
| `LayerCostEntity` | `int first/value/last`、`Object ref`，含 `getValue` / `setValue(int)`、`getRef` / `setRef(Object)` | 多字段、方法域对照 |
| `LayerCostSingleEntity` | 单个 `int value` | 生成体只有 1 个合法索引，走直接路径 |
| `LayerCostAltEntity` | 与 `LayerCostEntity` 同形的独立类型 | 让同一调用点看到两个生成实现 |

索引来源：聚合层用 `getterIndexOfName` / `indexOfNameAndParams`；字段域裸生成访问器在「单声明类」目标下与聚合索引同值；方法域裸生成 invoker 直接使用 `MethodIdentify.index()`（生成体 tableswitch 覆盖分组自身的索引区间）。两者都在 `@Setup` 中实际调用一次并校验，索引不符直接失败，避免测到错误入口。

## 3. 用例

| 编号 | 被测对象 | 入口 | 观测口径 |
| :--- | :--- | :--- | :--- |
| PF-016-01 | 直接字段读写 | `entity.value = v` / 读回 | 理论下界 |
| PF-016-02 | 裸生成字段访问器 | `FieldInvoker.getInt` / `setInt` / `get` | 机制层（含接口调用与分派） |
| PF-016-03 | 聚合 `FieldAccessors` | `getInt` / `setInt` | 机制层 + 聚合路由 |
| PF-016-04 | 单字段实体聚合层 | `LayerCostSingleEntity` 的 `getInt` / `setInt` | 与 PF-016-03 之差即 tableswitch 成本 |
| PF-016-05 | 多态调用点 | 两个实体交替 `getInt`（bimorphic） | 与 PF-016-03 之差即多态接口分派成本 |
| PF-016-06 | 引用字段 | 聚合 `get` 与裸生成 `get` | 引用类型是否与基本类型同价 |
| PF-016-07 | 直接方法调用 | `entity.getValue()` / `setValue(v)` | 方法域理论下界 |
| PF-016-08 | 裸生成方法 invoker | `intInvoke(int, Object)` / `invokeInt1` | 方法机制层 |
| PF-016-09 | 聚合 `MethodAccessors` | `intInvoke` / `invokeInt1` | 方法聚合层 |

写路径统一为「写入 7 后回读并 `consume`」，与 PF-014 口径一致，避免写入被消除。

## 4. 运行方式

```bash
# 构建基准模块（仅 -Pbenchmark 时纳入构建）
mvn -Pbenchmark -pl bytebean-benchmarks -am -DskipTests package -Dgpg.skip=true

# 短时运行：1 fork，2 次预热 + 2 次测量，每次 1s，附 GC 分配剖析
java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main \
  "LayerCostDecompositionBenchmark" -f 1 -wi 2 -i 2 -w 1s -r 1s -prof gc -rf text
```

判定口径：

- 只比较同一次运行内的层间差值，不跨批次比较绝对数值。
- 差值小于误差列的视为噪声；单次短跑误差可达 ±0.1 ns，故凡差值 ≤0.1 ns 均记「无可测差异」。
- `gc.alloc.rate.norm` 用于确认各层都不产生分配。

## 5. 关联文档

- 实测记录：[`性能报告/LayerCostDecompositionJMH性能报告.md`](./性能报告/LayerCostDecompositionJMH性能报告.md)
- 字段 / 方法平面对照与装箱：[`FieldMethodParityJMH性能基准用例.md`](./FieldMethodParityJMH性能基准用例.md)（PF-014）
- 复制路径类型化入口：[`../../extensions/性能基准/BeanCopierTypedEntryJMH性能基准用例.md`](../../extensions/性能基准/BeanCopierTypedEntryJMH性能基准用例.md)（PF-015）
