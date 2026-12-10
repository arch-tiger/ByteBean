# BeanCopier 场景测试用例（DF-xxx）

> 本文档是领域功能测试中并发场景的用例来源，逐条映射 `BeanCopier业务测试分析文档.md` 的 BT-016（多线程并发复制的隔离性）。
> 镜像测试文件：`scenario/BeanCopierConcurrencyScenarioTest.java`（包 `io.github.archtiger.bytebean.extensions.copier.scenario`）。

---

## 〇、公共约定

### 0.1 业务来源

| BT 编号 | 本文件用例 |
| :--- | :--- |
| BT-016 | DF-001 ~ DF-004 |

### 0.2 被测规则

- 复制计划按类型对缓存，同一类型对的多线程调用共享计划，结果互不干扰。
- `ConverterRegistry` 不入缓存键，有 registry 与无 registry 的调用在同一类型对上并发时，效果只由本次调用参数决定。
- Record 重建每次返回新实例，并发调用的实例互不相同。

### 0.3 公共约定

1. 所有用例固定 8 个工作线程 + 1 主线程，`CountDownLatch(1)` 起始门统一放行。
2. 每线程 200 轮（冷缓存竞争用例 50 轮），线程间不共享可变状态。
3. 结果由各线程返回，主线程汇总后逐条断言；不用 sleep 或超时等待。
4. 线程池在用例结束时关闭；任一线程异常通过 `Future.get()` 暴露。

---

## 一、领域功能测试（DF-xxx）

### DF-001：多线程共享同一类型对缓存，就地写结果互不干扰

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-016 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` 并发调用 |
| 规则来源 | ai-BeanCopier设计规范 §7、§3.3 |
| 前置条件 | 类型对 `(SourceBeanEntity, TargetBeanEntity)`；无共享可变状态 |
| 输入 | 8 线程 × 200 轮；第 t 线程第 r 轮来源 `name="t<t>-<r>"`、`age=t*1000+r`；目标初始 `name="old"`、`age=-1` |
| 操作步骤 | 各线程循环创建来源与目标并调用 `copyInto`，返回每轮 `name + ":" + age` |
| 预期输出 | 8 个 Future 全部正常完成；第 t 线程第 r 轮结果精确匹配 `"t<t>-<r>":"<t*1000+r>"`；无串场、无丢失、无异常 |
| 副作用 | 每个目标实例仅被本线程就地修改，线程间目标实例互不相同 |
| 判定标准 | 结果列表长度、顺序与逐条值全部匹配；任一异常或值不匹配即失败 |
| 优先级 | P0 |

### DF-002：有/无 registry 混并发，converter 效果不串场

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-016 |
| 被测对象 | `BeanCopier.copyInto` 与 `BeanCopier.copyInto(registry)` 并发调用 |
| 规则来源 | ai-Converter设计规范 §1.2、§5.3 |
| 前置条件 | 同一类型对 `(SourceBeanEntity, TargetBeanEntity)`；一个只读 Registry 注册 `String→String` 为 `toUpperCase` |
| 输入 | 8 线程 × 200 轮；偶数线程传 null registry，奇数线程传共享 Registry；来源 `name="t<t>-<r>"`，目标初始 `name="old"` |
| 操作步骤 | 各线程按索引选择入口并循环复制，返回每轮 name |
| 预期输出 | 偶数线程结果为原始小写 `t<t>-<r>`；奇数线程结果为大写 `T<T>-<R>`；两类结果不互相污染 |
| 副作用 | 各线程目标实例独立；共享 Registry 内容不被修改 |
| 判定标准 | 每轮 name 与线程索引奇偶性一致；任一异常或大小写不符即失败 |
| 优先级 | P0 |

### DF-003：冷缓存竞争下同一类型对首次并发调用

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-016 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` 首次并发进入同一类型对 |
| 规则来源 | ai-BeanCopier设计规范 §7 |
| 前置条件 | 选用未在其他用例中调用的类型对 `(SourceRecordEntity, IdNameTargetEntity)`，保证该类型对首次由本用例进入 |
| 输入 | 8 线程 × 50 轮；来源 `new SourceRecordEntity("t<t>-<r>", t*1000+r, true, "extra")`；目标 `new IdNameTargetEntity()` |
| 操作步骤 | 各线程循环调用 `copyInto`，返回每轮 `name + ":" + id` |
| 预期输出 | 8 个 Future 全部正常完成；第 t 线程第 r 轮结果为 `"t<t>-<r>":"null"`；不因缓存首次竞争抛异常或产生错值 |
| 副作用 | 各线程目标实例独立 |
| 判定标准 | 结果列表全部匹配；任一异常即失败 |
| 优先级 | P1 |

### DF-004：并发 Record 重建返回互不相同的新实例

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-016 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（RECORD_TO_RECORD）并发调用 |
| 规则来源 | ai-BeanCopier设计规范 §3.2、§7；ai-Converter设计规范 §4.2 |
| 前置条件 | 一个只读 Registry 注册 `String→String` 为 `String::trim`；类型对 `(SourceRecordEntity, RecordTargetEntity)` |
| 输入 | 8 线程 × 50 轮；来源 `new SourceRecordEntity(" t<t>-<r> ", t*1000+r, true, "extra")` |
| 操作步骤 | 各线程循环调用 copy(origin, RecordTargetEntity.class, registry)，返回重建实例；主线程按对象身份判重 |
| 预期输出 | 8 个 Future 全部正常完成；每个结果 `name="t<t>-<r>"`（trim 生效）、`age=t*1000+r`、`city=null`；全部 400 个结果按对象身份互不相同 |
| 副作用 | 来源 Record 保持不变；每次调用产生独立新实例 |
| 判定标准 | 内容断言通过 + 身份去重集合大小 = 总调用次数；任一异常即失败 |
| 优先级 | P1 |

---

## 二、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `scenario/BeanCopierConcurrencyScenarioTest.java` | DF-001 ~ DF-004 |

例外登记：
1. 本文件只覆盖并发场景；单 API 正常路径与异常边界分别见 `BeanCopier测试用例.md` 的 FT / EB 用例。
2. 不判定吞吐、耗时或规模曲线；性能基准归 PF，不属于本文件范围。
3. 并发判定仅依赖固定输入、固定线程数与结果比对，不依赖调度顺序或时间阈值。
