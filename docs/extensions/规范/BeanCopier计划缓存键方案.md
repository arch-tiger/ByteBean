# BeanCopier 计划缓存键结构方案（决策记录）

**状态：已落地（2026-12-16）。** 决策：采用方案 A——`CopyKey(originClass, targetClass)` 保持值相等语义，L1 为 `maximumSize(512)` 的强 key + 强 value，L2 保留 `weakValues()` 作 L1 淘汰后的回退；读取 L1 → L2 → 构建，构建后先写 L2 再写 L1；两个缓存各自可容纳 512 份计划。否决 B（`softValues()`：卸载时机被内存压力绑架）、C（`ClassValue` 分桶：违反「只放小元数据」且桶内强引用钉住 target）、D（弱键驻留：为缓存引入全局驻留表不划算）、E（无界强引用：永久钉住 Class）。

**现行依据**：实现见 `bytebean-extensions` 的 `internal/cache/PlanCache.java` 与 `BeanCopier` 的两处缓存声明；规则见 [`ai-BeanCopier设计规范.md`](./ai-BeanCopier设计规范.md) §3.4 / §5，用例见 [`../测试用例/BeanCopier测试用例.md`](../测试用例/BeanCopier测试用例.md) FT-041 ~ FT-046，实测见 [`../性能基准/性能报告/BeanCopierPlanCacheJMH性能报告.md`](../性能基准/性能报告/BeanCopierPlanCacheJMH性能报告.md)。
