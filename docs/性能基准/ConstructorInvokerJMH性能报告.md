# ConstructorInvoker JMH 性能报告

> 本报告记录构造器实例化基准（`PF-003`）的**实测结果与结论**，与用例文档 `docs/性能基准/ConstructorInvokerJMH性能基准用例.md` **分离**。
> 用例编号、对比维度、输入规模与判定标准以用例文档为准；本报告只记录观测数据。

---

## 一、运行环境与配置

| 项目 | 内容 |
| :--- | :--- |
| 运行日期 | 2026-12-04 |
| JDK | 17 |
| JMH | 1.37 |
| 基准配置 | `@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、`@Warmup(5 × 2s)`、`@Measurement(10 × 2s)`、`@Fork(3)`、`Cnt=30` |
| 被测点 | `PF-003`：100 参数构造器实例化，五类方式横向对比 |
| 夹具 | `fixtures.entity.Constructor100Entity`（100 个 `int` 参数） |

> 所有对比路径共用同一份 `Object[] arguments`，均以 `Blackhole` 消费实例 `sum` 字段；
> `MethodHandle` 使用预生成的 `asSpreader` + `invokeExact`，保证对比公平性。

---

## 二、结果数据

| 方式 | Score (ns/op) | Error | 相对 `DIRECT` | 备注 |
| :--- | :--- | :--- | :--- | :--- |
| `DIRECT` | 49.128 | ± 2.198 | 1.00× | 主基线；从共用 `Object[]` 逐项取参并拆箱 |
| `BYTEBEAN` | 56.947 | ± 1.222 | **1.16×** | `ConstructorAccessors`，与直接调用同一量级 |
| `METHODHANDLE` | 97.405 | ± 18.003 | 1.98× | `asSpreader` 摊开 100 个参数的固有开销 |
| `REFLECT` | 3374.459 | ± 311.954 | 68.7× | 传统反射 `Constructor.newInstance` |
| `HUTOOL` | 3552.659 | ± 327.014 | 72.3× | Hutool `ReflectUtil.newInstance`，与反射几乎相同 |

---

## 三、结论

1. **ByteBean 与直接调用处于同一量级**：56.947 对 49.128 ns/op，仅慢约 16%（7.8ns）。两组误差区间不重叠，差异统计上显著，但绝对差距在 ns 级工程上基本无感。
2. **修正前的巨大差距来自基准写法**：修正前 `byteBean/direct` 为 10.3×（direct 被 JIT 优化成近乎零成本）；统一输入、消费对象状态后收敛到 1.16×。
3. **Handle 约 2 倍**：`asSpreader` 摊开 100 个参数带来固有成本，但仍远优于反射路径。
4. **反射与 Hutool 相差两个数量级**：两者比值 1.05，Hutool 高层封装在此场景没有额外显著开销。
5. **印证构造器阈值策略**：100 参数的 record 类走字节码路径为 57ns，按参数数量误判回退到 Handle 则为 97ns（慢约 70%）。构造器阈值按数量而非参数数量判断是合理的。

---

## 四、历史记录

| 日期 | 环境 | 相对基线摘要 | 结论变化 |
| :--- | :--- | :--- | :--- |
| 2026-12-04 | JDK 17 / JMH 1.37 / Cnt=30 | ByteBean 1.16×、MethodHandle 1.98×、反射 68.7×、Hutool 72.3× | 首次正式运行；公平性修正后的基线数据 |

> 结果以「相对基线」表述，附必要说明；超出容差区间的异常结果先排查环境抖动，再判定回归。实现或环境变化需更新本报告并保留历史记录。
