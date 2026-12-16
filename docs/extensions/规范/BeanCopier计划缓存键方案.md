# BeanCopier 计划缓存键结构方案

> **状态：已落地（2026-12-16）。** 实现见 `bytebean-extensions` 的 `internal/cache/PlanCache.java` 与 `BeanCopier` 两处缓存声明；用例见 `../测试用例/BeanCopier测试用例.md` FT-041 ~ FT-046 与 `../测试用例/BeanCopier业务测试分析文档.md` BT-024；实测见 `../性能基准/性能报告/BeanCopierPlanCacheJMH性能报告.md`。本文保留为决策记录，规范依据以 `ai-BeanCopier设计规范.md` §3.4 / §5 为准。
>
> 背景：当前缓存键 `CopyKey(originClass, targetClass)` 是每次调用新建的 record，缓存使用 `weakValues()`；`weakKeys()` 因引用相等不会命中，强 key 又会随条目一起引用类型对。本文比较可选键结构，给出推荐与可直接照抄的代码。

## 一、现状与问题

| 事实 | 说明 |
| :--- | :--- |
| 键 | `CopyKey` 为模块内部 record，值相等（`equals` / `hashCode` 按两个 Class） |
| 缓存 | `BeanCopier.BEAN_COPIER_CACHE` 与 `BEAN_CREATOR_CACHE` 均为 `weakValues()`，无容量上限 |
| 现状命中 | 只要上次计划未被 GC 回收就命中；GC 清理弱值后，下一次调用对热类型对也重新解析 |
| 类卸载 | 条目的 key 强引用两个 Class，value 被 GC 回收后条目才移除；回收时机完全由 GC 决定，无法按容量控制 |
| 并发 | `Cache.get(key, fn)` 对相等 key 原子执行，同一类型对只会构建一次 |
| registry | 不入键，也不进计划：`CopyFunction.copy(origin, target, registry)` 在执行期查表，动态注册下一次调用即生效 |

问题本质不是「键比较不命中」（强 key 用 `equals` 命中正常），而是**没有驻留窗口**：热类型对的计划在每次 GC 后都可能被回收，冷类型对的 key 又只能等 value 被回收才释放。目标是让热类型对稳定命中，同时给强引用一个明确上限。

## 二、候选方案对比

| 方案 | 命中 | 类卸载 | 内存上限 | 并发首次构建 | 结论 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **A. 强 key + 有界强值 L1 + 现有弱值 L2** | 热类型对命中 L1，稳定 | L1 淘汰后由 L2 弱值回收，Class 可卸载 | 硬上限（每缓存 512 条计划） | L1 `get` 按相等 key 原子执行，只构建一次 | **推荐** |
| B. 强 key + `softValues()` + `maximumSize` | 内存压力前命中 | key 仍强引用 Class；只有内存压力时 soft 值才被清，卸载时机不可控 | 条数有上限，但 soft 值存活期不受控 | 同 A | 拒绝：类卸载被内存压力绑架，且 soft 值清理时机不可预期 |
| C. `ClassValue` 按 origin 分桶，value 为 target → plan 的 Map | 命中好 | origin 卸载才释放；bucket 内 target 强引用，target 无法单独卸载 | 无硬上限，origin 数 × target 数 | 需自行加锁 | 拒绝：违反「`ClassValue` 只放小元数据」；桶内强 key 钉住 target，内存不可控 |
| D. 弱键 canonical 化（key 驻留后启用 `weakKeys()`） | 可命中 | 弱键可回收，但 canonical 表本身需要弱引用 + 引用队列清理 | 需要额外容量控制 | 驻留表与缓存两级并发，复杂 | 拒绝：为一个缓存引入全局驻留表，收益不值复杂度 |
| E. 无界 `ConcurrentHashMap` 强 key + 强值 | 永远命中 | Class 永久钉住 | 无上限 | `computeIfAbsent` 可保证一次 | 拒绝：明确违背「不永久钉住 Class」 |

补充：`weakKeys()` 在本场景**不能**直接使用——Caffeine 的弱键按引用相等，而 `CopyKey` 每次新建；除非方案 D 先驻留键实例，否则永不命中。`softValues()` 与强 key 组合还会让 key 在软值存活期内持续钉住 Class，因此 B 也不满足类卸载要求。

## 三、推荐方案：A（独立 `PlanCache`）

- **L1**：`Caffeine.maximumSize(512)`，强 key + 强 value，保证热类型对命中且实例稳定。
- **L2**：保持现有 `weakValues()`（强 key + 弱 value），作为 L1 淘汰后的回退；value 被 GC 回收后条目移除，Class 随之下一次可卸载。
- 读取顺序：L1 → L2 → 构建；构建成功后先写 L2 再写 L1。
- 两个缓存（就地写计划、创建计划）各自独立，容量常量共享，合计上限 1024 份计划。
- 512 的理由：与 core `ClassCache.L1_MAXIMUM_SIZE` 同一量级；常规业务 DTO 类型对远小于该值；每份计划只含 getter/setter 索引、类型码与 action lambda，512 × 2 份的内存可预估、可接受。常量集中在一个位置，后续按实测调整。

## 四、可直接照抄的代码

### 4.1 新增 `internal/cache/PlanCache.java`

```java
package io.github.archtiger.bytebean.extensions.copier.internal.cache;

import io.github.archtiger.bytebean.extensions.copier.internal.model.CopyKey;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Cache;
import io.github.archtiger.bytebean.shaded.caffeine.cache.Caffeine;

import java.util.Objects;
import java.util.function.Function;

/**
 * 复制计划的两层缓存：L1 有界强引用保证热类型对稳定命中，L2 弱值允许计划被回收后重建。
 * <p>
 * 键为 {@link CopyKey}（值相等），因此 L1 的强键可正常命中；L2 保持 weakValues，value 被 GC
 * 回收后条目移除，键对 Class 的强引用随之释放。
 * <p>
 * 模块内部实现细节，不对外承诺兼容。
 *
 * @param <V> 计划类型
 * @author ZIJIDELU
 */
public final class PlanCache<V> {

    /** L1 容量上限：每个计划缓存最多 512 条，两个缓存合计最多 1024 份计划。 */
    public static final int L1_MAXIMUM_SIZE = 512;

    private final Cache<CopyKey, V> l1;
    private final Cache<CopyKey, V> l2;
    private final Function<CopyKey, V> loader;

    /**
     * @param loader 未命中时的构建函数；必须非 null
     * @throws NullPointerException loader 为 null 时抛出
     */
    public PlanCache(Function<CopyKey, V> loader) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.l1 = Caffeine.newBuilder()
                .maximumSize(L1_MAXIMUM_SIZE)
                .build();
        this.l2 = Caffeine.newBuilder()
                .weakValues()
                .build();
    }

    /**
     * 取缓存计划；L1 未命中时先查 L2，仍未命中才构建。
     * <p>
     * {@code l1.get} 对相等键原子执行，同一类型对的并发首次调用只会构建一次。
     *
     * @param key 复制键，不能为 null
     * @return 复制计划
     */
    public V get(CopyKey key) {
        return l1.get(key, k -> {
            final V cached = l2.getIfPresent(k);
            if (cached != null) {
                return cached;
            }
            final V value = loader.apply(k);
            if (value != null) {
                l2.put(k, value);
            }
            return value;
        });
    }

    /**
     * 执行两层维护：清理 L1 的淘汰队列与 L2 中弱值已被回收的条目，使键对 Class 的引用及时释放。
     * <p>
     * 日常读写也会触发维护；本方法供卸载与重建用例显式驱动，不参与热路径。
     */
    public void cleanUp() {
        l1.cleanUp();
        l2.cleanUp();
    }

    /**
     * L1 当前条目数（先执行维护再取估算值），供容量与淘汰用例使用。
     *
     * @return L1 条目数估算
     */
    public long l1Size() {
        cleanUp();
        return l1.estimatedSize();
    }

    /**
     * L1 是否仍持有该键，供容量与淘汰用例诊断使用。
     *
     * @param key 复制键
     * @return L1 命中返回 true
     */
    public boolean l1Contains(CopyKey key) {
        return l1.getIfPresent(key) != null;
    }
}
```

### 4.2 `BeanCopier` 改动点

```java
// 原：Cache<CopyKey, CopyFunction<?, ?>> + weakValues()
private static final PlanCache<CopyFunction<?, ?>> BEAN_COPIER_CACHE =
        new PlanCache<>(CopyResolver::resolve);

private static final PlanCache<CopyFunction<?, ?>> BEAN_CREATOR_CACHE =
        new PlanCache<>(BeanCopier::createPlan);
```

```java
private static <O, T> CopyFunction<O, T> resolveCopier(Class<?> originClass, Class<?> targetClass) {
    return (CopyFunction<O, T>) BEAN_COPIER_CACHE.get(new CopyKey(originClass, targetClass));
}

private static <O, T> CopyFunction<O, T> resolveCreator(Class<?> originClass, Class<T> targetClass) {
    return (CopyFunction<O, T>) BEAN_CREATOR_CACHE.get(new CopyKey(originClass, targetClass));
}
```

`createPlan` 内复用就地写计划的一行改为：

```java
final CopyFunction<O, T> copier = (CopyFunction<O, T>) BEAN_COPIER_CACHE.get(key);
```

`CopyKey` 保留（内部 record，值相等，供 `CopyResolver` 与缓存共用），不改成 `Map.Entry` 或字符串键。

### 4.3 registry 仍不入 key

计划只含 getter/setter 的索引、类型码与 action lambda；转换动作由执行期 `registry` 参数驱动查表。把 registry 放进 key 会让「同一类型对 + 不同 registry」重复构建计划，并且动态注册后旧计划失效，需要额外失效逻辑。因此 registry 不入 key、不进计划，四个入口继续共用同一份计划。

## 五、并发行为

- 同一类型对的并发首次调用：`l1.get(key, fn)` 对相等键只执行一次 `fn`，其余线程等待结果，**只构建一次**。
- 创建入口的构建函数会再次访问 `BEAN_COPIER_CACHE`（不同缓存、相等键）：两个 L1 的锁互不嵌套成环；即使另一线程同时在构建就地写计划，也由 `BEAN_COPIER_CACHE` 的原子区间收敛为一次。
- L1 淘汰与重建：淘汰后下一次调用按同源规则重建，`CopyFunction` 无状态、结果一致。
- 失败路径：`CopyResolver.resolve` 抛出的异常不写入 L1/L2，与现状一致（每次重试并抛新异常）。

## 六、类卸载与内存语义

| 场景 | 行为 |
| :--- | :--- |
| 热类型对 | 命中 L1，实例稳定，GC 不影响 |
| 冷类型对 | 被 L1 按容量淘汰；L2 弱值在下一次 GC 回收后条目移除 |
| ClassLoader 卸载 | L1 淘汰 + L2 value 被回收后，键对 Class 的强引用释放，ClassLoader 可卸载；上限决定最大驻留窗口 |
| 上限 | 就地写计划 512 条、创建计划 512 条；每条 key 至多引用 2 个 Class，通常类型对共享类，实际类数更少 |
| `CopyPlan` / `CopyFunction` | 不持有 `ConverterRegistry`；不含调用方实例；只含索引、类型码与纯函数 |

## 七、与 core `ClassCache` 的关系

**独立实现，不复用、不泛化。** core `ClassCache` 的键是单个 `Class`，其 L1/L2 语义已写入 core 规范；`PlanCache` 的键是两个 Class 的组合、L2 用弱值而非弱键，语义不同。把 core `ClassCache` 泛化成通用 `BoundedCache<K,V>` 会扩大 core 内部 API 面、引入跨模块耦合，收益仅是省掉约 50 行代码，属于过度抽象。扩展侧自建一个 `PlanCache` 即可。

## 八、兼容性

| 项 | 结论 |
| :--- | :--- |
| `BeanCopier` 四个公开入口签名 | 不变 |
| 复制结果、null 覆盖、浅拷贝语义 | 不变 |
| 异常类型与消息 | 不变；首次构建失败仍即时抛出，淘汰后重建失败消息一致 |
| 动态注册转换器 | 不变；registry 不入 key，注册后下一次调用生效 |
| `CopyKey` | 仍是 `internal.model` 中的 record，不对外暴露；保留值相等语义 |
| 缓存驻留 | 由「GC 决定」变为「L1 容量 + GC 共同决定」；这是唯一语义变化，属内部内存策略，不影响可观察结果 |

## 九、验证设计

| 编号 | 场景 | 断言 |
| :--- | :--- | :--- |
| FT-041 | 同一类型对连续 `copyInto` | 计划只构建一次；重复调用结果一致 |
| FT-042 | 写入超过 `L1_MAXIMUM_SIZE` 的不同类型对 | `l1Size() <= 512`；早期类型对淘汰后重建，结果一致 |
| FT-043 | 大量一次性 ClassLoader 的类型对 | L1 淘汰 + GC 后目标 Class 与 ClassLoader 弱引用被清除 |
| FT-044 | 16 线程并发首次 `copyInto` 同一类型对 | 只构建一次，所有线程结果一致，无异常 |
| FT-045 | 同一类型对交替使用有 / 无 registry | 计划只构建一次；动态注册对后续有 registry 调用立即生效 |
| FT-046 | 构建失败不缓存 | 计划构建失败时连续调用都重新构建并抛出同类型同消息异常；入口 `copy` 到不可创建的目标同理 |
| BT-024 | 计划缓存分层与生命周期 | 汇总 FT-041 ~ FT-046，覆盖命中、上限、卸载、并发、registry 复用 |

基准：沿用 `PF-014`（计划缓存命中 vs 每份重建），短跑参数建议 `-f 1 -wi 2 -i 3 -w 200ms -r 200ms -t 1`，夹具 `Field10Entity` / `Field100Entity`；对比改造前后 `CACHED` 路径，确认命中路径无回归；可选 `-prof gc` 观察计划重建的分配次数。数据写入 `性能报告/BeanCopierPlanCacheJMH性能报告.md`，本方案不预设数值。

文档落地：FT-041 ~ FT-046 追加到 `docs/extensions/测试用例/BeanCopier测试用例.md`（镜像 `BeanCopierTest`），BT-024 追加到 `BeanCopier业务测试分析文档.md`；`ai-BeanCopier设计规范.md` §3.4 与 §5 / INV-11 记录两层语义；`human-BeanCopier设计规范.md` 同步两句；同步 `docs/文档索引.md` 与 `CHANGELOG.md`。

## 十、落地顺序与风险

顺序：

1. 批准本方案（含 L1 容量 512 与 FT 编号）。
2. 新增 `PlanCache` 与其单元测试（容量、身份、并发）。
3. 改写 `BeanCopier` 两处缓存声明与 `resolve*` / `createPlan` 调用。
4. 补 FT-041 ~ FT-046，跑 core + extensions 全量回归。
5. 跑 PF-014 短基准，更新性能报告。
6. 同步 ai- / human- 规范、测试用例文档、索引与 CHANGELOG。

风险与待拍板项：

- **驻留窗口**：L1 会强引用最多 512 个类型对（两个缓存共 1024 条计划），动态生成类型对多的场景会延长 Class 驻留。若要求更激进的卸载，可下调常量或只给就地写缓存加 L1。
- **淘汰不确定性**：Caffeine 的容量淘汰是近似策略，测试断言使用 `l1Size() <= 上限` 与「重建后结果一致」，不断言具体被淘汰的键。
- **两套缓存重复**：创建计划缓存与就地写计划缓存分开是既有设计（无参构造器校验不能误伤 `copyInto`），本方案不合并。
- **唯一语义变化**是缓存驻留策略（可观察结果不变）；若要求保持「完全由 GC 决定回收」，则维持现状即可，本方案不落地。
