# BeanCopier 计划缓存键结构方案（决策记录）

**状态：已落地（2026-12-16，同日修订）。** 决策：`CopyKey(originClass, targetClass)` 保持值相等语义，计划缓存采用**单层强键 + 弱值**——键强引用、按 `CopyKey` 的 equals 比较，新建的相等键可跨调用命中；值用 `weakValues()`，非热计划可被 GC 回收，条目随缓存维护移除后键与 Class 引用一并释放。否决弱键方案（`weakKeys()`：Caffeine 按引用相等比较，每次调用新建的 `CopyKey` 不命中，同一类型对退化为每次重建计划）、两层方案（L1 512 + 弱值 L2：强引用窗口会钉住常用类型的 Class，且多一层结构与容量参数）、`softValues()`（卸载时机被内存压力绑架）、`ClassValue` 分桶（违反「只放小元数据」且桶内强引用钉住 target）、无界强引用（永久钉住 Class）。

同日追加：两份缓存统一设 `maximumSize(2048)` 与 `expireAfterAccess(10 分钟)`，只用于封顶与自动清理不活跃条目，不改变值相等键语义、复制结果与异常形态。

**现行依据**：实现见 `bytebean-extensions` 的 `BeanCopier` 两处 `Cache<CopyKey, …>` 声明；规则见 [`ai-BeanCopier设计规范.md`](./ai-BeanCopier设计规范.md) §3.4 / §5，用例见 [`../测试用例/BeanCopier测试用例.md`](../测试用例/BeanCopier测试用例.md) FT-042 ~ FT-046、FT-051、FT-056，实测见 [`../性能基准/性能报告/BeanCopierPlanCacheJMH性能报告.md`](../性能基准/性能报告/BeanCopierPlanCacheJMH性能报告.md)。
