# 优化验证 JMH 性能报告

> 记录 `PF-010`、`PF-011`、`PF-013` 三个受控对照基准的实测结果与结论。基准定义见同目录上级的三份用例文档；本文件只记录数据、结论与局限。
> 运行授权：用户在当前会话明确要求短时跑基准；仓库禁止 AI 自行触发基准的约束不适用本次。

## 一、运行信息

| 项目 | 内容 |
| :--- | :--- |
| 运行日期 | 2026-12-15 |
| JDK | Temurin 17.0.21.1+2（`--add-opens` 未使用） |
| JMH | 1.37 |
| CPU | INTEL(R) XEON(R) PLATINUM 8582C，沙箱内可见 5 vCPU（共享机，抖动偏大） |
| 构建 | `mvn -Pbenchmark -pl bytebean-benchmarks -am -DskipTests package` |
| 运行 | `java -cp bytebean-benchmarks/target/bytebean-benchmarks.jar org.openjdk.jmh.Main '<类名>' -f 1 -wi 3 -i 3 -w 1s -r 1s` |
| 口径 | 全部为受控对照：对照路径是基准内的等价仿真，**未回退代码、未做 git 操作**，故不含真实 before/after |

## 二、PF-010 索引查询（`AccessorIndexLookupBenchmark`）

`Field100Entity`（100 字段 / 200 方法），查询目标 `field95` / `getField95`。

| 基准方法 | 形态 | 平均耗时（ns/op） | 比值 |
| :--- | :--- | :--- | :--- |
| `methodIndexOfNameAndParams` | 哈希命中 + 同名重载内比较 | 4.269 ± 0.562 | 1.00 |
| `emulatedScanWithClone` | 线性扫描 + 每候选 `getParameterTypes()` 克隆 | 329.495 ± 211.244 | ≈ 77× |
| `methodIndexOfMethod` | `HashMap` 命中（O(1) 参照） | 6.514 ± 1.529 | ≈ 1.5× |
| `fieldIndexOfName` | 字段按名查询 | 3.744 ± 1.866 | ≈ 0.9× |

**结论**：按名 + 签名查询相对改造前形态降一个数量级以上，量级约为 4 ns 对 0.3 µs；方法域哈希查询已与 `indexOfMethod` 的 `HashMap` 命中同量级，说明查询成本不再随成员总数线性增长。字段按名查询与之同量级。

## 三、PF-011 访问器构造（`AccessorStartupBenchmark`）

| 基准方法 | 路径 | 平均耗时（ns/op） | 比值（对 `accessorsHit`） |
| :--- | :--- | :--- | :--- |
| `accessorsHit` | `MethodAccessors.of` | 18.724 ± 27.516 | 1.00 |
| `groupHit` | `MethodGroup.of` | 16.314 ± 15.705 | 0.87 |
| `resolveHit` | `resolveMethods` | 15.356 ± 5.198 | 0.82 |
| `emulatedGroupRebuild` | 复制候选 + 过滤 + 排序（等价仿真） | 7509.230 ± 7364.465 | ≈ 400× |

**结论**：三层命中成本同量级（约 15 ~ 19 ns），说明 `of()` 命中路径的额外开销主要来自 `Holder` 包装与一层委派，而非重复解析；「每次 `of()` 重新装配分组」的代价在微秒量级（约 7.5 µs），即缓存把每次构造的解析成本压掉了约三个数量级。绝对值的误差极大（共享机抖动），只取量级结论。

**未覆盖**：条目被弱缓存回收后的重建路径未单独测；仿真不含分桶、索引装配与 `slotsByName` 构建，故此处比值不等于改造前后 `of()` 的端到端加速比。

## 四、PF-013 零参定长入口（`MethodTypedZeroArgEntryBenchmark`）

`TypedMethodEntity#getIntValue`，裸 `MethodInvoker`，一次基准一次调用，同轮附 `-prof gc`。

### 4.1 默认 JVM 配置（标量替换生效）

| 基准方法 | 形态 | 平均耗时（ns/op） | `gc.alloc.rate.norm`(B/op) |
| :--- | :--- | :--- | :--- |
| `fixedEntry` | `intInvoke(idx, instance)` | 0.994 ± 0.673 | ≈ 0 |
| `newArrayPerCall` | 变长入口 + `new Object[0]` | 0.928 ± 0.251 | ≈ 0 |
| `sharedEmpty` | 变长入口 + 共享空数组 | 0.936 ± 0.229 | ≈ 0 |

### 4.2 敏感性对照（`-XX:-EliminateAllocations`）

| 基准方法 | 平均耗时（ns/op） | `gc.alloc.rate.norm`(B/op) | GC 次数 |
| :--- | :--- | :--- | :--- |
| `fixedEntry` | 0.934 ± 0.277 | ≈ 0 | ≈ 0 |
| `newArrayPerCall` | 2.602 ± 0.177 | 16.000 ± 0.001 | 72 |
| `sharedEmpty` | 0.925 ± 0.158 | ≈ 0 | ≈ 0 |

**结论**：默认配置下三者无可测差异——调用点的零长数组不逃逸，被 C2 标量替换，`B/op` 为 0。关闭标量替换后，`new Object[0]` 变为每 op 16 B 的稳定分配，耗时约 2.8 倍于另两条；`fixedEntry` 与 `sharedEmpty` 完全等价，说明定长入口没有引入额外转发开销。因此零参定长入口的收益上界等于「调用点省一次零长数组分配」，只在逃逸分析失效的调用点取正值。

**未覆盖**：聚合层 `MethodAccessors` 未暴露零参定长入口，`FIXED` 形态目前不可由公共 API 触达；`MethodHandleInvoker` 回退路径下的分配行为未单独测。真实业务调用点的逃逸分析结论无法由本基准外推。

## 五、总体结论

| 优化项 | 基准 | 结论 |
| :--- | :--- | :--- |
| 索引查询哈希化去克隆 | `PF-010` | 查询降约一个数量级以上，且不再随成员总数线性增长 |
| 解析 / 分组按类缓存 | `PF-011` | 命中成本约 15 ~ 19 ns，重建代价微秒级，缓存收益约三个数量级 |
| 零参定长入口 | `PF-013` | 默认配置下无差异；关闭标量替换时对照形态 +16 B/op、约 2.8 倍耗时，定长入口与共享空数组等价 |

## 六、口径说明与局限

- 三个基准的对照路径均为基准内的等价仿真，非回退代码；比值只作量级参考，不作回归判定阈值。
- 沙箱为共享机（5 vCPU），短迭代下误差偏大，`PF-011` 的误差已接近均值；结论只取量级与方向。
- 未量化项：弱缓存条目回收后的重建成本、聚合层不可达的定长入口真实收益、`MethodHandle` 回退路径的分配行为、真实业务调用点的逃逸分析结果。
