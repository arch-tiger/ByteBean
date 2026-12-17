# FieldMethodParity JMH 性能基准用例（PF-020）

> 公共约定（编写依据、规模与标签、运行命令、判定口径）见 [`性能对照设计.md`](./性能对照设计.md) §10；本文只登记本基准特有的例外与对照维度。

## 1. 目标与边界

回答「同一实体上，方法访问器（getter / setter 经字节码方法入口）是否比字段访问器慢」，并把差距拆到可归因的层次：

- API 层对照：`FieldAccessors.get*` / `set*` 与 `MethodAccessors.invoke` / `invoke1` / `intInvoke` / `invokeInt1`。
- 机制层对照：裸生成类 `MethodInvoker`（只含实例 checkcast + tableswitch），用于隔离聚合层路由。
- 回退对照：`MethodHandleInvoker`，代表降级路径。
- 入口形态对照：定长 1 参入口与 1 参变长入口，确认变长入口是否每次分配参数数组。

不含：并发、缓存未命中、`--add-opens` 缺失场景、Spring 等上层框架。基准只测单线程稳态吞吐与分配。

## 2. 夹具与索引

夹具 `FieldMethodParityEntity`：同一对象上提供 `public int intValue`、`public Object refValue`，以及 `getIntValue` / `setIntValue(int)`、`getRefValue` / `setRefValue(Object)`，保证字段与方法指向同一份状态。

索引来源：`FieldAccessors` / `MethodAccessors` 按名称与参数类型查询；裸生成类与句柄路径的局部索引取自 `MethodGroup` 本地视图条目下标，与生成器、`MethodHandleInvoker` 同源。

## 3. 用例

| 编号 | 被测对象 | 输入 | 预期输出 | 优先级 |
| :--- | :--- | :--- | :--- | :--- |
| PF-020-01 | 直接字段读写 | `entity.intValue` / `entity.refValue` | 理论下界 | P0 |
| PF-020-02 | `FieldAccessors` | `getInt` / `setInt` / `get` / `set` | 字段路径成本 | P0 |
| PF-020-03 | `MethodAccessors` 零参定长入口 | `intInvoke(int,Object)`、`invoke(int,Object)` | 方法 getter 成本，无参数数组分配 | P0 |
| PF-020-04 | `MethodAccessors` 定长 1 参入口 | `invokeInt1`（基本类型入参）、`invoke1`（Object 入参） | 方法 setter 成本，无参数数组分配 | P0 |
| PF-020-05 | 同上，Object 入参写 int setter | `invoke1` + 装箱值 | 量化 setter 侧装箱 | P1 |
| PF-020-06 | `MethodAccessors` 1 参变长入口 | `invoke(int, Object, Object...)` 传 1 个实参 | 量化变长入口的数组与内联代价 | P0 |
| PF-020-07 | `MethodHandleInvoker` | 句柄路径 `invoke` / `invoke1` | 回退路径成本 | P1 |
| PF-020-08 | `MethodAccessors` Object 返回读 int getter | `invoke` 读 int 属性 | 量化 getter 侧装箱 | P0 |
| PF-020-09 | 裸生成类 `MethodInvoker` | `invoke(int,Object)` | 剥离聚合层路由后的方法机制成本 | P0 |

## 4. 运行方式

构建与运行命令、短跑配置与判定口径见 [`性能对照设计.md`](./性能对照设计.md) §10；本基准的 JMH 类为 `FieldMethodParityBenchmark`。

## 5. 关联文档

- 实测记录：[`性能报告/FieldMethodParityJMH性能报告.md`](./性能报告/FieldMethodParityJMH性能报告.md)
- API 契约与异常口径：[`../../../README.md`](../../../README.md)
