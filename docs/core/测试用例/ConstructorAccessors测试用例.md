# ConstructorAccessors 测试用例

> 本文档是 `ConstructorAccessors` 聚合层测试的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `ConstructorAccessorsTest` 与 `ConstructorAccessorsBoundaryTest`。
> 本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 [`../规范/操作规则.md`](../规范/操作规则.md)「构造器操作规则」，以及
`../规范/ConstructorInvoker设计规范.md`「职责边界 / 聚合层 / 策略选择与回退 / 缓存」章节。README 仅作架构背景，不作为规则或预期来源。

### 0.2 聚合层职责

`ConstructorAccessors` 是构造器调用的**聚合层**，对调用方呈现为单个 `ConstructorInvoker`；核心职责：

| 职责 | 依据 |
| :--- | :--- |
| 解析目标类的全部可访问构造器，分配索引（构造器不继承，无父子路由） | `../规范/操作规则.md`「构造器操作规则」 |
| 构造器数 ≤ 20 优先字节码策略，> 20 自动回退 MethodHandle | `../规范/ConstructorInvoker设计规范.md`「策略选择与回退」 |
| 提供 `getConstructorIndex(Class...)` 与 `getConstructorIndex(Constructor)` 两种查询入口 | `../规范/ConstructorInvoker设计规范.md`「索引查询」 |
| 按目标 Class 缓存实例（Caffeine 弱引用） | `../规范/ConstructorInvoker设计规范.md`「缓存」 |
| 类级硬约束：abstract / enum 类在解析阶段抛 `IllegalArgumentException`，不返回访问器 | `../规范/操作规则.md`「硬约束排除」 |

### 0.3 与 FieldAccessors / MethodAccessors 的结构差异

- **无继承链路由**：构造器不继承，聚合层索引 = 目标类声明类局部索引，**无需声明类路由层**，
  整个目标类共享一个基础 `ConstructorInvoker`。
- **硬约束前置**：abstract / enum 类构造器在 resolver 专属校验阶段直接抛异常，
  聚合层 `of()` 不捕获、透明传播（不返回半初始化状态）。
- **阈值最小**：构造器阈值 20，字段 465，方法按 `ByteCodeBudgetScore` 分值阈值判定（见 `../规范/ByteCodeBudgetScore设计规范.md`）。

### 0.4 公共约定

1. 构造器索引查询失败（参数类型不匹配）时返回 `-1`（`ExceptionCode.INVALID_INDEX`），**不抛异常**。
2. 统一索引非法（负数或越界）时，`newInstance(int, Object...)` 抛 `IllegalArgumentException`，
   消息前缀 `MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX`。
3. `newInstance()`（无参入口）固定调用无参构造器，**不做索引校验**（底层 invoker 实现保证）。
4. `of(null)` 抛 `NullPointerException`；`of(int.class)`、`of(String[].class)` 抛 `IllegalArgumentException`。
5. `getConstructorIndex(Class...)` 的 `paramTypes` 数组为 `null` 时返回 `-1`（`Arrays.equals(null, ...)` 永远 false）。
6. `getConstructorIndex(Constructor)` 传 `null` 时抛 `NullPointerException`（内部访问 `constructor.getParameterTypes()`）。
7. primitive 与包装类型不互相匹配（`int.class` 与 `Integer.class` 查不到对方）。
8. 空参数类型数组（`new Class<?>[0]`）等价于无参构造器查询。
9. 本文档所有用例默认**单线程**执行；并发归领域功能测试。
10. 本文档每条用例均标注优先级；`FT` 主流程与规则验证为 P0，`EB` 边界、异常与极值输入为 P1。
11. 本文档用例的预期副作用按行为类别固定：查询与只读调用无副作用；实例化用例仅创建并返回新实例，改变实例自身字段，不改索引空间、缓存键或其他实例；缓存与策略用例除断言返回值外，还需断言其明确写出的缓存/路径状态。未单独写明副作用的用例即不适用上述类别。

---

## 一、完整功能测试（FT-xxx）

### FT-001：of() 对含可访问构造器的类返回非 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `TestConstructorEntity` 声明多个构造器 |
| 操作步骤 | 调用 `ConstructorAccessors.of(TestConstructorEntity.class)` |
| 预期输出 | 返回非 null 的 `ConstructorAccessors` 实例 |
| 优先级 | P0 |

### FT-002：of() 按目标类缓存

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 操作步骤 | 连续两次 `ConstructorAccessors.of(TestConstructorEntity.class)` |
| 预期输出 | 两次均返回非 null 实例，且索引查询与实例化结果一致；不要求 `assertSame`（弱值缓存可能重建） |
| 依据 | `../规范/ConstructorInvoker设计规范.md`「缓存」 |
| 优先级 | P0 |

### FT-003：getConstructorIndex(Class...) 精确匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 前置条件 | 夹具 `TestConstructorEntity` 含 `(int)` 构造器 |
| 操作步骤 | 调用 `getConstructorIndex(int.class)` |
| 预期输出 | 返回 ≥ 0 的索引；后续 `newInstance(index, 42)` 实例字段正确 |
| 优先级 | P0 |

### FT-004：getConstructorIndex(Constructor) 通过反射 Constructor 查索引

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Constructor)` |
| 操作步骤 | `Constructor<?> ctor = TestConstructorEntity.class.getDeclaredConstructor(int.class)` → `accessors.getConstructorIndex(ctor)` |
| 预期输出 | 返回 ≥ 0 的索引，与 `getConstructorIndex(int.class)` 结果相同 |
| 优先级 | P0 |

### FT-005：统一索引调用单参 / 多参 / 无参构造器实例化

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.newInstance(int, Object...)` + `newInstance()` |
| 前置条件 | 夹具 `TestConstructorEntity` 含 `(int)`、`(int, long)`、`(String)`、无参构造器 |
| 操作步骤 | 分别经索引调用 → 断言实例字段 |
| 预期输出 | 各构造器实例字段正确（值匹配传入参数） |
| 优先级 | P0 |

### FT-006：构造器数 ≤ 20 优先选中字节码策略

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `TestConstructorEntity` 构造器数 ≤ 20 |
| 操作步骤 | 通过反射读取底层 private 字段 `constructorInvoker` 的运行时类型 |
| 预期输出 | 底层 invoker 为 `ConstructorByteCodeInvoker` |
| 依据 | `../规范/ConstructorInvoker设计规范.md`「策略选择与回退」 |
| 优先级 | P1 |

### FT-007：构造器数 > 20 自动回退 MethodHandle

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `ConstructorOverThresholdEntity` 构造器数 > 20 |
| 操作步骤 | 通过反射读取底层 invoker 类型 + 经聚合层调用验证对外行为一致 |
| 预期输出 | 底层 invoker 为 `ConstructorHandleInvoker`；调用正常 |
| 依据 | `../规范/ConstructorInvoker设计规范.md`「策略选择与回退」 |
| 优先级 | P0 |

### FT-008：两条策略路径实例化同一批构造器，实例字段一致

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors` + `ConstructorByteCodeInvoker` + `ConstructorHandleInvoker` |
| 前置条件 | 夹具 `TestConstructorEntity` |
| 操作步骤 | 字节码 invoker 与 Handle invoker 分别调用同一构造器索引，对比实例字段 |
| 预期输出 | 字段值完全一致 |
| 优先级 | P0 |

### FT-009：abstract 类在解析阶段抛 IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 操作步骤 | 调用 `ConstructorAccessors.of(ResolverAbstractEntity.class)` |
| 预期输出 | 抛 `IllegalArgumentException`，消息与 ByteBeanMemberResolver 一致（`"ByteBean constructor resolver does not support target class..."`） |
| 依据 | `../规范/操作规则.md`「硬约束 · abstract」 |
| 优先级 | P0 |

### FT-010：enum 类在解析阶段抛 IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 操作步骤 | 调用 `ConstructorAccessors.of(ResolverEnumFixture.class)` |
| 预期输出 | 抛 `IllegalArgumentException` |
| 依据 | `../规范/操作规则.md`「硬约束 · enum」 |
| 优先级 | P0 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：统一索引负数 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.newInstance(int, Object...)` |
| 操作步骤 | 调用 `newInstance(-1)` |
| 预期输出 | 抛 `IllegalArgumentException`，消息含 `INVALID_CONSTRUCTOR_INDEX_PREFIX + -1` |
| 依据 | 公共约定 2 |
| 优先级 | P0 |

### EB-002：统一索引越界 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.newInstance(int, Object...)` |
| 操作步骤 | 调用 `newInstance(9999)` |
| 预期输出 | 抛 `IllegalArgumentException` |
| 优先级 | P0 |

### EB-003：getConstructorIndex(Class...) null 参数类型数组返回 -1

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 操作步骤 | 调用 `getConstructorIndex((Class<?>[]) null)` |
| 预期输出 | 返回 `-1`，不抛 NPE |
| 依据 | 公共约定 5 |
| 优先级 | P1 |

### EB-004：getConstructorIndex(Constructor) 传 null 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Constructor)` |
| 操作步骤 | 调用 `getConstructorIndex((Constructor<?>) null)` |
| 预期输出 | 抛 NPE |
| 依据 | 公共约定 6 |
| 优先级 | P1 |

### EB-005：of(null) / of(int.class) / of(String[].class) 抛异常

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.of(Class<?>)` |
| 操作步骤 | 依次传入 null / int.class / String[].class |
| 预期输出 | null 抛 NPE；primitive / 数组抛 IllegalArgumentException |
| 依据 | 公共约定 4 |
| 优先级 | P0 |

### EB-006：primitive 与包装类型查询不互相匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 前置条件 | 夹具不含 `(Integer)` 构造器时验证 |
| 操作步骤 | 分别调用 `getConstructorIndex(int.class)` 与 `getConstructorIndex(Integer.class)` |
| 预期输出 | `int.class` 命中索引 ≥ 0；`Integer.class` 返回 `-1` |
| 依据 | 公共约定 7 |
| 优先级 | P1 |

### EB-007：空参数类型数组等价于无参构造器查询

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConstructorAccessors.getConstructorIndex(Class...)` |
| 操作步骤 | 调用 `getConstructorIndex(new Class<?>[0])` |
| 预期输出 | 返回无参构造器的索引（通常为 0） |
| 依据 | 公共约定 8 |
| 优先级 | P1 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `ConstructorAccessorsTest` | `bytebean-core/src/test/java/.../core/ConstructorAccessorsTest.java` | FT-001 ~ FT-010 |
| `ConstructorAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-007 |

夹具归属：全部复用 `bytebean-core/src/test/java/.../fixtures/constructor/` 与 `fixtures/resolver/` 现有实体，**不新建夹具**。

---

## 附录：与 ConstructorInvoker测试用例.md 的关系

本文档承载**聚合层自身职责**（工厂、缓存、策略选择、索引查询、边界、类级硬约束）。
基础 `ConstructorByteCodeInvoker` / `ConstructorHandleInvoker` 的完整功能测试与极端边界测试
（参数类型兼容、返回类型分支等）由 `ConstructorInvoker测试用例.md` 承载，
两者互不重叠。

## 附录：业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 按参数类型或反射 Constructor 查找构造器 | FT-003、FT-004、EB-006、EB-007 | 精确匹配；primitive 与包装类型不互通 |
| 容器重复获取访问器与策略选择 | FT-002、FT-006 ~ FT-008 | 弱值缓存重建不改变语义；阈值回退 |
| 配置校验 abstract / enum 类 | FT-009、FT-010 | 解析阶段拒绝，不进入索引 |
