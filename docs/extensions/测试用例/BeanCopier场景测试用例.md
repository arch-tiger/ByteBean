# BeanCopier 场景测试用例（DF-xxx）

> 本文档是领域功能测试中并发场景的用例来源，逐条映射 `BeanCopier业务测试分析文档.md` 的 BT-016。
> 镜像测试文件：`scenario/BeanCopierConcurrencyScenarioTest.java`（包 `io.github.archtiger.bytebean.extensions.copier.scenario`）。
> 预期以 `README.md` 与 `../规范/ai-BeanCopier设计规范.md`、`../规范/ai-Converter设计规范.md` 为准。

---

## 〇、公共约定

### 0.1 业务来源

| BT 编号 | 本文件用例 |
| :--- | :--- |
| BT-016 | DF-001 ~ DF-004 |

### 0.2 被测规则

**口径来源**：计划缓存键、registry 执行期查表、null 不覆盖、Record 重建与转换器异常传播见 [`../规范/ai-BeanCopier设计规范.md`](../规范/ai-BeanCopier设计规范.md) §3.3 ~ §3.5 与 [`../规范/ai-Converter设计规范.md`](../规范/ai-Converter设计规范.md) §3 ~ §5；本文档不复述契约，只登记测试层可判定口径。

**缓存前提**：同一类型对的计划缓存为强键 + 弱值，新建的相等 `CopyKey` 跨调用命中；DF-001 的共享缓存与 DF-003 的冷缓存首次并发进入均以该前提成立。

### 0.3 公共约定

1. 所有用例固定 8 个工作线程 + 1 主线程，`CountDownLatch(1)` 起始门统一放行。
2. 每线程 200 轮（冷缓存竞争与重建用例 50 轮），线程间不共享可变状态。
3. 结果由各线程返回，主线程汇总后逐条断言；不使用 sleep 或超时等待。
4. 线程池在用例结束时关闭；任一线程异常通过 `Future.get()` 暴露。

---

## 一、领域功能测试（DF-xxx）

| 编号 | 场景 | 被测对象 | 业务来源 | 规则来源 | 前置条件 | 输入 | 操作步骤 | 预期输出 | 预期副作用 | 判定标准 | 优先级 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DF-001 | 多线程共享同一类型对缓存，就地写结果互不干扰 | `BeanCopier.copyInto(origin, target)` 并发调用 | BT-016 | ai-BeanCopier §3.4、§4 INV-07 | 类型对 `(SourceBeanEntity, TargetBeanEntity)`；无共享可变状态；无 registry | 8 线程 × 200 轮；第 t 线程第 r 轮来源 `name="t<t>-<r>"`、`age=t*1000+r`；目标初始 `name="old"`、`age=-1` | 各线程循环创建来源与目标并调用 `copyInto`，返回每轮 `name + ":" + age` | 8 个 Future 全部正常完成；第 t 线程第 r 轮结果为 `"t<t>-<r>:<t*1000+r>"`；无串场、无丢失、无异常 | 每个目标实例仅被本线程就地修改，线程间目标实例互不相同 | 结果列表长度、顺序与逐条值全部匹配；任一异常或值不匹配即失败 | P0 |
| DF-002 | 有 / 无 registry 混并发，converter 效果不串场 | `BeanCopier.copyInto` 与 `BeanCopier.copyInto(registry)` 并发调用 | BT-016 | ai-Converter §3、§5；ai-BeanCopier §3.4 | 同一类型对 `(SourceBeanEntity, TargetBeanEntity)`；一个只读 Registry 注册 `String→String` 为 `toUpperCase` | 8 线程 × 200 轮；偶数线程传 null registry，奇数线程传共享 Registry；来源 `name="t<t>-<r>"`，目标初始 `name="old"` | 各线程按索引选择入口并循环复制，返回每轮 name | 偶数线程结果为原始小写 `t<t>-<r>`；奇数线程结果为大写 `T<T>-<R>`；两类结果不互相污染 | 各线程目标实例独立；共享 Registry 内容不被修改 | 每轮 name 与线程索引奇偶性一致；任一异常或大小写不符即失败 | P0 |
| DF-003 | 冷缓存竞争下同一类型对首次并发调用 | `BeanCopier.copyInto(origin, target)` 首次并发进入同一类型对 | BT-016 | ai-BeanCopier §3.4、§4 INV-07 | 选用未在其他用例中调用的类型对 `(SourceRecordEntity, IdNameTargetEntity)`，保证该类型对首次由本用例进入 | 8 线程 × 50 轮；来源 `new SourceRecordEntity("t<t>-<r>", t*1000+r, true, "extra")`；目标 `new IdNameTargetEntity()` | 各线程循环调用 `copyInto`，返回每轮 `name + ":" + id` | 8 个 Future 全部正常完成；第 t 线程第 r 轮结果为 `"t<t>-<r>:<t*1000+r>"`；不因缓存首次竞争抛异常或产生错值 | 各线程目标实例独立；来源 record 不被修改 | 结果列表全部匹配；任一异常即失败 | P1 |
| DF-004 | 并发 Record 重建返回互不相同的新实例 | `BeanCopier.copy(origin, Class<T>, registry)`（RECORD_TO_RECORD）并发调用 | BT-016 | ai-BeanCopier §3.3、§3.5、§3.4；ai-Converter §4 | 一个只读 Registry 注册 `String→String` 为 `String::trim`；类型对 `(SourceRecordEntity, RecordTargetEntity)` | 8 线程 × 50 轮；来源 `new SourceRecordEntity(" t<t>-<r> ", t*1000+r, true, "extra")` | 各线程循环调用 `copy(origin, RecordTargetEntity.class, registry)`，返回重建实例；主线程按对象身份判重 | 8 个 Future 全部正常完成；每个结果 `name="t<t>-<r>"`（trim 生效）、`age=t*1000+r`、`city=null`；全部 400 个结果按对象身份互不相同 | 来源 record 保持不变；每次调用产生独立新实例 | 内容断言通过 + 身份去重集合大小 = 总调用次数；任一异常或内容不符即失败 | P1 |

---

## 二、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `scenario/BeanCopierConcurrencyScenarioTest.java` | DF-001 ~ DF-004 |

例外登记：

1. 本文件只覆盖并发场景；单 API 正常路径与异常边界分别见 `BeanCopier测试用例.md` 的 FT / EB 用例。
2. 并发判定仅依赖固定输入、固定线程数与结果比对，不依赖调度顺序或时间阈值。
