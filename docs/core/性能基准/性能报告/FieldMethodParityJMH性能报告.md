# FieldMethodParity JMH 性能报告

## 1. 环境与配置

| 项 | 值 |
| :--- | :--- |
| JDK | Temurin 17.0.21.1 |
| 用例 | [`FieldMethodParityJMH性能基准用例.md`](../FieldMethodParityJMH性能基准用例.md)（PF-014） |
| 模式 | `AverageTime`，ns/op；`-f 1 -wi 2 -i 3 -w 1s -r 1s`，附 `-prof gc` |
| 夹具 | `FieldMethodParityEntity`（同一对象上的 public 字段 + getter / setter） |

短时配置，误差列较大；以下结论只用于判断量级与相对关系，不作为绝对性能承诺。

## 2. 实测结果

| 场景 | ns/op | B/op |
| :--- | ---: | ---: |
| 直接读 int 字段 | 0.58 | ≈0 |
| `FieldAccessors.getInt` | 1.17 | ≈0 |
| `MethodAccessors.intInvoke`（零参定长，int 返回） | 1.22 | ≈0 |
| `MethodAccessors.invoke`（零参定长，int getter 经 Object 返回） | 1.68 | ≈0 |
| 直接写 int 字段 | 0.50 | ≈0 |
| `FieldAccessors.setInt` | 1.06 | ≈0 |
| `MethodAccessors.invokeInt1`（定长 1 参，基本类型入参） | 1.07 | ≈0 |
| `MethodAccessors.invoke1`（定长 1 参，Object 入参写 int） | 1.26 | ≈0 |
| `MethodAccessors.invoke`（1 参变长写 int） | 1.19 | ≈0 |
| 直接读引用字段 | 0.60 | ≈0 |
| `FieldAccessors.get` | 1.25 | ≈0 |
| `MethodAccessors.invoke`（零参定长，Object 返回） | 1.22 | ≈0 |
| 裸生成类 `invoke`（机制层，无聚合层） | 0.92 | ≈0 |
| 直接写引用字段 | 1.34 | ≈0 |
| `FieldAccessors.set` | 1.81 | ≈0 |
| `MethodAccessors.invoke1`（Object setter） | 1.83 | ≈0 |
| `MethodAccessors.invoke`（1 参变长写 Object setter） | 8.45 | ≈10⁻⁴ |
| `MethodHandleInvoker.invoke`（回退 getter） | 3.96 | ≈0 |
| `MethodHandleInvoker.invoke1`（回退 setter） | 4.14 | ≈0 |

## 3. 开销拆解

| 层次 | 证据 | 结论 |
| :--- | :--- | :--- |
| 方法 vs 字段 | int get 1.22 vs 1.17；int set 1.07 vs 1.06；Object get 1.22 vs 1.25；Object set 1.83 vs 1.81 | 差值在误差内，**方法路径不比字段路径慢**，无需按域优化 |
| 聚合层路由 | 裸生成类 0.92 → `MethodAccessors` 1.22 | 约 0.3 ns（≈25%）花在统一索引校验与路由分支，绝对成本很小 |
| 接口分派 + tableswitch + checkcast | 裸生成类 0.92，已达字段路径 1.25 的 74% | 机制本身不是瓶颈，仍是纳秒级 |
| setter 的 `Object[]` 分配 | `invoke1` / `invokeInt1` 的 `gc.alloc.rate.norm` ≈0 | **定长入口不分配数组**；每个 setter 调用都分配数组的假设不成立 |
| 1 参变长入口 | Object setter 8.45 ns，但分配 ≈10⁻⁴ B/op | 代价来自数组构造与内联受限，不是 GC 压力；调用方走定长入口即可规避 |
| getter 的 Object 返回 | int getter 走 `invoke` 1.68 vs `intInvoke` 1.22 | 每属性约 +0.46 ns 装箱成本 |
| 强转 | 各路径均 ≈0 额外分配，强转成本已含在 1.0–1.3 ns 内 | 无独立优化空间 |
| `MethodHandle` 回退 | 3.96 / 4.14 | 约为字节码路径 3.2–3.4 倍，只在降级时出现 |

入口覆盖现状（阅读实现确认）：

- 零参 Object 返回已有定长入口 `invoke(int, Object)`，不会退化为变长入口。
- 1 参 Object 入参已有定长入口 `invoke1`；8 个基本类型入参各有 `invokeInt1` / `invokeLong1` 等定长入口。
- 8 个基本类型返回的零参入口为 `intInvoke(int, Object)` 等 `default` 转发，传共享零长数组，无分配。

## 4. 对 BeanCopier 的影响

复制计划在取值与写值处分别调用 `MethodAccessors.invoke(index, target)`（零参定长）与 `invoke1(index, target, value)`（1 参定长）：**两侧都不分配参数数组**，不受变长入口 8.45 ns 的影响。

实际影响主要是基本类型属性的装箱 / 拆箱：getter 一律经 Object 返回（+0.46 ns/属性），setter 经 Object 入参。按每属性 getter + setter ≈ 2.9 ns 估算，10 个属性的复制约 29 ns，方法访问本身不是复制瓶颈。

可选项（未实施）：复制计划按属性类型选择类型化入口（`intInvoke` / `invokeInt1`），预计每属性省 0.3–0.5 ns，需要计划记录 getter 返回类型与 setter 参数类型，并在 `CopyFunction` 内分支；相对整条复制路径收益不足 15%，暂不做。

## 5. 结论与建议

1. **不建议改方法字节码生成器**：get / set 场景方法路径与字段路径持平，生成器改动的收益无法被测量证实，风险（评分、生成类体积、shaded 兼容）不成比例。
2. **不建议新增专用 setter 入口**：定长 1 参入口已覆盖，基本类型入参也已有类型化入口。
3. 若后续要把 8.45 ns 的变长入口成本消掉，正确做法是调用方改用定长入口（文档约束），而不是改生成器。
4. 唯一可考虑的增量优化在 extensions：复制计划按属性类型选类型化入口，收益 0.3–0.5 ns/属性；需单独评估，不在本次范围。
5. 需要复核时重跑第 4 节命令即可，勿跨批次直接比较绝对数值。
