# BeanCopier 场景测试用例

> 本文档是 `BeanCopier` 领域功能测试（`DF-xxx`）的用例来源，覆盖多线程共享复制计划与 Registry 执行期参数的行为。
> 依据 `../../测试规范.md` 第 5 节，对应镜像文件 `BeanCopierConcurrencyScenarioTest`（包 `com.github.archtiger.bytebean.extensions.copier.scenario`）。

---

## 〇、定位与依据

### 0.1 编写依据

依据 `../../../README.md`「主要特性 · Bean / Record 复制」、`../规范/BeanCopier设计规范.md` 第 7、10 节与 `../规范/Converter设计规范.md` 第 1.2、5.2、5.3 节。预期由对外行为契约推导，不引用实现代码或既有测试。

### 0.2 被测规则

- 复制计划按 `CopyKey(originClass, targetClass)` 缓存，同一类型对的多线程调用共享计划，结果互不干扰。
- `ConverterRegistry` 不入缓存键，有 registry 与无 registry 的调用在同一类型对上并发时，converter 效果仅由本次调用参数决定。
- Record 重建每次返回新实例，并发调用的实例互不相同且内容按来源正确填充。
- 上述规则均以「不抛异常、各线程结果可独立判定」为底线，不依赖执行顺序或时间片。

### 0.3 公共约定

1. 所有用例固定 8 个工作线程，由 `CountDownLatch` 起始门统一放行；主线程负责收集并判定结果。
2. 每个线程的数据由 `线程索引 t` 与 `轮次 r` 唯一确定，线程间不共享可变状态；不使用 `sleep` 或超时等待作为触发条件。
3. 轮次与线程数固定，重复运行结果集完全一致；用例只判定正确性与隔离性，不判定吞吐或耗时。
4. 任务内不写共享集合；结果由各线程返回，主线程汇总后逐条断言。
5. 线程池在用例结束时关闭；任一线程异常通过 `Future.get()` 暴露为用例失败。

---

## 一、领域功能测试（DF-xxx）

### DF-001：多线程共享同一类型对缓存，就地写结果互不干扰

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` 并发调用 |
| 规则来源 | BeanCopier设计规范 §7、§10 |
| 场景类型 | 场景 / 行为验证 |
| 前置条件 | 类型对 `(SourceBeanEntity, TargetBeanEntity)` 已定义；无共享可变状态 |
| 输入 | 8 个线程，每线程 200 轮；第 t 线程第 r 轮来源 `name="t<t>-<r>"`、`age=t*1000+r`、`enabled=true`；目标初始 `name="old"`、`age=-1` |
| 线程数 | 8 个工作线程 + 1 个主线程 |
| 同步方式 | `CountDownLatch(1)` 起始门统一放行；`ExecutorService` 收集 8 个 `Future`；主线程逐个子线程 `get()` 后汇总 |
| 操作步骤 | 各线程循环创建来源与目标并调用 `copyInto`，返回每轮 `name + ":" + age` 列表；主线程按线程索引与轮次逐条比对 |
| 预期结果 | 8 个 `Future` 全部正常完成；第 t 线程第 r 轮结果为 `"t<t>-<r>":"<t*1000+r>"` 对应字符串，无串场、无丢失、无异常 |
| 副作用 | 每个目标实例仅被本线程就地修改，线程间目标实例互不相同 |
| 判定标准 | 结果列表长度、顺序与逐条值全部匹配；任一异常或值不匹配即失败 |
| 可重复触发条件 | 固定线程数 8、轮次 200、起始门放行、`Future.get()` 汇总结论；不依赖调度顺序 |
| 优先级 | P0 |

### DF-002：有/无 registry 混并发，converter 效果不串场

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` 与 `BeanCopier.copyInto(origin, target)` 并发调用 |
| 规则来源 | Converter设计规范 §1.2、§5.2、§5.3 |
| 场景类型 | 场景 / 行为验证 |
| 前置条件 | 同一类型对 `(SourceBeanEntity, TargetBeanEntity)`；一个只读 Registry 注册 `String→String` 为 `toUpperCase` |
| 输入 | 8 个线程，每线程 200 轮；偶数索引线程传 null registry，奇数索引线程传共享 Registry；来源 `name="t<t>-<r>"`，目标初始 `name="old"` |
| 线程数 | 8 个工作线程 + 1 个主线程 |
| 同步方式 | 同 DF-001：`CountDownLatch(1)` 起始门 + `Future` 汇总 |
| 操作步骤 | 各线程按索引选择入口并循环复制，返回每轮 `name`；主线程逐条比对 |
| 预期结果 | 8 个 `Future` 全部正常完成；偶数索引线程结果为原始小写 `t<t>-<r>`；奇数索引线程结果为大写 `T<T>-<R>`；两类结果不互相污染 |
| 副作用 | 各线程目标实例独立；共享 Registry 内容不被修改 |
| 判定标准 | 每轮 `name` 与线程索引奇偶性一致；任一异常或大小写不符即失败 |
| 可重复触发条件 | 固定线程数 8、轮次 200、按索引固定入口选择；不使用共享写入 |
| 优先级 | P0 |

### DF-003：冷缓存竞争下同一类型对首次并发调用

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` 首次并发进入同一类型对 |
| 规则来源 | BeanCopier设计规范 §7、§10 |
| 场景类型 | 场景 / 行为验证 |
| 前置条件 | 选用未在 FT / EB / 本文件其他用例中调用的类型对 `(SourceRecordEntity, IdNameTargetEntity)`，保证该类型对首次由本用例进入 |
| 输入 | 8 个线程，每线程 50 轮；来源 `new SourceRecordEntity("t<t>-<r>", t*1000+r, true, "extra")`；目标 `new IdNameTargetEntity()` |
| 线程数 | 8 个工作线程 + 1 个主线程 |
| 同步方式 | `CountDownLatch(1)` 起始门统一放行；`Future` 汇总；任一线程异常由 `get()` 暴露 |
| 操作步骤 | 各线程循环调用 `copyInto`，返回每轮 `name + ":" + id`；主线程逐条比对 |
| 预期结果 | 8 个 `Future` 全部正常完成；第 t 线程第 r 轮结果为 `"t<t>-<r>":"null"`（来源无 `id` 组件配对）；不因缓存首次竞争抛异常或产生错值 |
| 副作用 | 各线程目标实例独立；来源 Record 不可变且保持不变 |
| 判定标准 | 结果列表长度、顺序与逐条值全部匹配；任一异常即失败 |
| 可重复触发条件 | 固定线程数 8、轮次 50、专用类型对仅在首次调用前不预热；重复执行本用例时缓存已热，仍应得到同一结果 |
| 优先级 | P1 |

### DF-004：并发 Record 重建返回互不相同的新实例

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（RECORD_TO_RECORD）并发调用 |
| 规则来源 | BeanCopier设计规范 §3.2、§7、§10；Converter设计规范 §4.2、§5.3 |
| 场景类型 | 场景 / 行为验证 |
| 前置条件 | 一个只读 Registry 注册 `String→String` 为 `String::trim`；类型对 `(SourceRecordEntity, RecordTargetEntity)` |
| 输入 | 8 个线程，每线程 50 轮；来源 `new SourceRecordEntity(" t<t>-<r> ", t*1000+r, true, "extra")` |
| 线程数 | 8 个工作线程 + 1 个主线程 |
| 同步方式 | `CountDownLatch(1)` 起始门统一放行；`Future` 汇总新实例列表；主线程按身份判重 |
| 操作步骤 | 各线程循环调用 `copy(origin, RecordTargetEntity.class, registry)`，返回重建实例；主线程逐条校验内容并按对象身份去重 |
| 预期结果 | 8 个 `Future` 全部正常完成；每个结果 `name="t<t>-<r>"`（trim 生效）、`age=t*1000+r`、`city=null`；全部 400 个结果按对象身份互不相同 |
| 副作用 | 来源 Record 保持不变；每次调用产生独立新实例 |
| 判定标准 | 所有内容断言通过；身份去重集合大小等于总调用次数；任一异常即失败 |
| 可重复触发条件 | 固定线程数 8、轮次 50、起始门放行、按索引与轮次生成唯一来源；不使用时间相关断言 |
| 优先级 | P1 |

---

## 二、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `bytebean-extensions/src/test/java/.../extensions/copier/scenario/BeanCopierConcurrencyScenarioTest.java` | DF-001 ~ DF-004 |

例外登记：

1. 本文件只覆盖并发场景；单 API 正常路径与异常边界分别见 `BeanCopier测试用例.md` 的 FT / EB 用例。
2. 不判定吞吐、耗时或规模曲线；性能基准归 `PF`，不属于本文件范围。
3. 并发判定仅依赖固定输入、固定线程数与结果比对，不依赖调度顺序或时间阈值。

---

## 三、变更记录

| 编号 | 变更 | 原因 |
| :--- | :--- | :--- |
| DF-001 ~ DF-004 | 新增 | 补齐并发场景用例，覆盖共享缓存、Registry 执行期隔离、冷缓存竞争与 Record 并发重建 |
