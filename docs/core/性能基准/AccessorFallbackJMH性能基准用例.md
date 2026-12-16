# AccessorFallback JMH 性能基准用例（PF-018）

## 1. 目标与边界

回答「ByteBean 当前的 handle 回退是否真的比传统反射快」，并区分差距来自「封装开销」还是「句柄未被常量折叠」。

同一 accessor 调用形态下四条路径并列：

| 标签 | 路径 | 说明 |
| :--- | :--- | :--- |
| `BYTEBEAN` | 聚合 `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors` 公开入口 | 实际委托字节码 invoker，作为基线 |
| `BYTEBEAN_HANDLE` | `FieldVarHandleInvoker` / `MethodHandleInvoker` / `ConstructorHandleInvoker` | 聚合层在无私有访问权时委托的同一个类，调用形态与聚合层转发一致 |
| `REFLECT` | 基准内轻量适配器 | 反射成员 `setAccessible` 后缓存，索引 / 可写 / 类型校验与 handle 路径同构，只差取用机制 |
| `HANDLE_CONST` | 基准内 `static final` 句柄变体 | 句柄可被常量折叠时的上限，用于归因 |

不含：继承链、并发、多态调用点、`--add-opens` 缺失的降级、打包 / 冷启动。只测单线程稳态。

## 2. 路径可达性说明（与预期不符处）

聚合入口对**具备私有访问权的类固定优先字节码**（`Accessors.invokerFor`），仅当声明类为 `PUBLIC_ONLY`（JDK 未开放模块）或字节码生成失败时才回退句柄。因此**同一夹具无法经聚合入口走到 handle 路径**。

处理方式：`BYTEBEAN_HANDLE` 组直接调用聚合层委托的同一个基础 invoker 类，入参、索引、返回形态与聚合层转发完全一致；聚合层自身的「统一索引 → 声明类 + 局部索引」路由增量已由 `PF-016` 测得约 0.25 ns，本用例不重复测量，也不把它并入差值。

本用例不修改生产代码。

## 3. 夹具与索引

夹具沿用 `HandleVsReflectEntity`：`private int intValue`、`private long longValue`、`private Object refValue`，三组 getter / setter，零参 `zeroArg()` 与一参 `oneArg(int)`，无参构造器与一参构造器 `(int)`。

索引：字段用 `FieldAccessors.getterIndexOfName`，方法用 `MethodAccessors.indexOfNameAndParams`，构造器用 `ConstructorAccessors.indexOfParams(int.class)`；单声明类下聚合索引与基础 invoker 的局部索引同值，`@Setup` 中四条路径交叉调用校验，索引不符直接失败。

## 4. 用例

| 编号 | 场景 | 四条路径入口 |
| :--- | :--- | :--- |
| PF-018-01 | int 字段读 | `getInt` |
| PF-018-02 | int 字段写 | `setInt` + 回读 `consume` |
| PF-018-03 | Object 字段读 | `get` |
| PF-018-04 | Object 字段写 | `set` + 回读 `consume` |
| PF-018-05 | 零参方法 | `intInvoke(int, Object)` |
| PF-018-06 | 一参方法 | `invokeInt1(int, Object, int)` |
| PF-018-07 | 无参构造 | `newInstance()` |
| PF-018-08 | 一参构造 | `newInstance(int, Object...)` |

留下的差异只有取用机制：

- `BYTEBEAN` / `BYTEBEAN_HANDLE` 的索引与类型校验在实现内部；`REFLECT` 适配器执行等价的索引区间判断（字段另做可写判断），不自造额外工作。
- `HANDLE_CONST` 只做「索引是否等于被测成员」的一次比较，代表「句柄常量折叠 + 零路由」的上限，不参与胜负判定，只用于归因。

## 5. 判定标准

- 同一次运行内比较，两次独立短跑一致才采信；误差区间重叠或差值 ≤ 0.1 ns 记「无可测差异」。
- `gc.alloc.rate.norm` 用于核对 `Object[]` 与装箱；构造器路径的 32 B/op 是实例本身。
- 绝对数值不跨环境使用，结论只用同一运行内的相对关系。

## 6. 运行方式

```bash
mvn -Pbenchmark -pl bytebean-benchmarks -am -DskipTests -Dgpg.skip=true package

java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main \
  "AccessorFallbackBenchmark" -f 1 -wi 2 -i 3 -w 500ms -r 500ms -prof gc -rf text
```

环境：Temurin JDK 17.0.21.1、JMH 1.37、单机单线程、`AverageTime`（ns/op）。实测记录见 [`性能报告/AccessorFallbackJMH性能报告.md`](./性能报告/AccessorFallbackJMH性能报告.md)。

## 7. 关联文档

- 原始机制对照（直接访问 / 反射 / 裸句柄）：[`HandleVsReflectJMH性能基准用例.md`](./HandleVsReflectJMH性能基准用例.md)（PF-017）
- 聚合层路由增量：[`LayerCostDecompositionJMH性能基准用例.md`](./LayerCostDecompositionJMH性能基准用例.md)（PF-016）
- 对照维度与标签：[`性能对照设计.md`](./性能对照设计.md)
