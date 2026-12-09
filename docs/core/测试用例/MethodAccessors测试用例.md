# MethodAccessors 测试用例

> 本文档是 `MethodAccessors` 聚合层测试的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `MethodAccessorsTest` 与 `MethodAccessorsBoundaryTest`。
> 本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 [`../../../README.md`](../../../README.md)「方法访问范围」，以及 `MethodAccessors` / `MethodInvoker` 的**公开 API 签名与 Javadoc**（`of(Class<?>)` 返回 `Holder<MethodAccessors>`、`getMethodIndex` 查询入口、`invoke*` 调用契约等）。`core/规范/*设计规范.md` 中的实现机制叙述不作为预期或规则依据。

### 0.2 聚合层职责

`MethodAccessors` 是方法调用的**聚合层**，对调用方呈现为单个 `MethodInvoker`；核心职责：

| 职责 | 依据 |
| :--- | :--- |
| 解析目标类 + 继承链 + 接口默认方法的全部实例方法，分配**统一索引** | `../../../README.md`「方法访问范围」 |
| 按统一索引执行调用，调用结果与直接调用目标方法一致（对外等价行为） | `【本文档约定】` |
| 提供 `getMethodIndex(String, Class...)` 与 `getMethodIndex(Method)` 两种查询入口 | `MethodAccessors` 公开 API |
| 按目标 Class 缓存访问器实例 | `MethodAccessors` 公开 API（`of` 有缓存语义） |

> 关于底层实现策略：实现按方法规模（评分阈值 0.13）选择字节码或 MethodHandle 等实现路径，属实现背景；本文档不对「底层选用哪个 invoker / 哪条策略分支」作断言，只断言对外等价行为（调用结果正确、缓存语义稳定）。`【本文档约定】`

### 0.3 与 FieldAccessors 的差异

- **继承链**：方法可继承 + 接口 default 方法；字段仅类继承链。
- **局部索引空间**：基础 `MethodInvoker` 只接受声明类内局部索引，聚合层在转发前完成「统一索引 → 声明类 + 局部索引」转换。`【本文档约定】`

### 0.4 公共约定

1. 方法索引查询入参为 `null` 时抛 `NullPointerException`；查询失败（方法名不存在、参数类型不匹配）时返回 `-1`，**不抛异常**；空字符串按未命中处理。`【成员访问范围·方法】`
2. 统一索引非法（负数或越界）时，聚合层所有调用入口统一抛 `IllegalArgumentException`，消息含非法索引值。`【公开 API】`索引越界 + `【本文档约定】`消息格式
3. `of(null)` 抛 `NullPointerException`；`of(int.class)`、`of(String[].class)` 抛 `IllegalArgumentException`。`【公开 API】`（`MethodAccessors.of` 前置校验契约）
4. 两条实现路径（字节码 / MethodHandle）经同一统一索引调用，返回值必须一致。`【本文档约定】`
5. 同签名方法**当前类优先、替换父类定义**：子类覆写父类方法时，统一索引只收录子类版本，调用命中子类实现。`【成员访问范围·方法】`
6. 本文档所有用例默认**单线程**执行；并发归领域功能测试。
7. 本文档每条用例均标注优先级；`FT` 主流程与规则验证为 P0，`EB` 边界、异常与极值输入为 P1。
8. 本文档用例的预期副作用按行为类别固定：查询与只读调用无副作用；缓存用例除断言返回值外，还需断言其明确写出的对外可观察状态（返回值、查询结果）。未单独写明副作用的用例即不适用上述类别。

---

## 一、完整功能测试（FT-xxx）

### FT-001：of() 对含可调用方法的类返回非空 Holder

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `TestMethodEntity` 含实例方法 |
| 操作步骤 | 调用 `MethodAccessors.of(TestMethodEntity.class)` |
| 预期输出 | 返回非空 `Holder<MethodAccessors>`，`isEmpty()` 为 false |
| 优先级 | P0 |

### FT-002：of() 按目标类缓存

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.of(Class<?>)` |
| 操作步骤 | 连续两次 `MethodAccessors.of(TestMethodEntity.class)` |
| 预期输出 | 两次均返回非空 Holder，且索引查询与调用结果一致；不要求 `assertSame`（不承诺返回同一实例） |
| 依据 | `MethodAccessors` 公开 API（`of` 缓存语义） |
| 优先级 | P0 |

### FT-003：getMethodIndex(String, Class...) 精确匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(String, Class...)` |
| 前置条件 | 夹具含 `add(int, int)` 方法 |
| 操作步骤 | 调用 `getMethodIndex("add", int.class, int.class)` |
| 预期输出 | 返回 ≥ 0 的统一索引 |
| 优先级 | P0 |

### FT-004：getMethodIndex(String, Class...) 对不存在方法返回 -1

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(String, Class...)` |
| 操作步骤 | 调用 `getMethodIndex("add", Integer.class, Integer.class)`（包装类型不匹配） |
| 预期输出 | 返回 `-1` |
| 优先级 | P0 |

### FT-005：getMethodIndex(Method) 通过反射 Method 查索引

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(Method)` |
| 前置条件 | `MethodAccessors.of(TestMethodEntity.class)` 有效 |
| 操作步骤 | `Method method = TestMethodEntity.class.getMethod("getValue")` → `accessors.getMethodIndex(method)` |
| 预期输出 | 返回 ≥ 0 的统一索引，与 `getMethodIndex("getValue")` 结果相同 |
| 优先级 | P0 |

### FT-006：统一索引调用子类 public 方法

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object, Object...)` |
| 前置条件 | 夹具 `RouteChildEntity` 含 `childPublic()` 返回 `"child-public"` |
| 操作步骤 | 查索引 → 调用 `invoke(index, childEntity)` |
| 预期输出 | 返回 `"child-public"` |
| 优先级 | P0 |

### FT-007：统一索引调用父类 private/protected 方法

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` |
| 前置条件 | 夹具 `RouteChildEntity extends RouteParentEntity`，父类声明 `parentPrivate()` / `parentProtected()` |
| 操作步骤 | 分别查出两方法的统一索引 → 调用 |
| 预期输出 | 分别返回 `"parent-private"` / `"parent-protected"`，命中父类方法本体 |
| 优先级 | P0 |

### FT-008：统一索引调用接口 default 方法

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` |
| 前置条件 | 夹具 `DefaultMethodImplEntity` 实现含 default 方法的接口 |
| 操作步骤 | 查 `defaultMethod` 索引 → 调用 |
| 预期输出 | 返回 default 方法的返回值，命中接口默认方法体 |
| 优先级 | P0 |

### FT-009：invoke1 特化 API 经统一索引正确

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke1(int, Object, Object)` |
| 前置条件 | 夹具含单参方法 `setValue(int)` + `getValue()` |
| 操作步骤 | `invoke1(setIndex, entity, 11)` → `invoke(getIndex, entity)` |
| 预期输出 | 返回 `11` |
| 优先级 | P0 |

### FT-010：不同方法规模下 of() 均可正常调用

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.of(Class<?>)` |
| 前置条件 | 静态夹具 `Method400Entity` / `Method401Entity` 分别含 400 / 401 个 public 无参实例方法，方法名 `method0` ~ `method(N-1)`，每个方法返回 `"v" + 序号` |
| 操作步骤 | 分别调用 `MethodAccessors.of(clazz)`；按 `method0` / `method(N-1)` 的统一索引调用并读回返回值 |
| 预期输出 | 两种规模下 `MethodAccessors.of` 均返回非空 Holder，首 / 末方法分别返回 `"v0"` / `"v" + (N-1)`；不校验底层实现路径类型 |
| 备注 | 夹具为 `fixtures/method/Method400Entity` / `Method401Entity` 静态手写实体，方法清单固定，不依赖运行时字节码生成 |
| 优先级 | P2 |

### FT-011：同签名方法当前类优先替换父类定义

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` |
| 前置条件 | 夹具 `SameSignatureChildEntity extends 父类`，子类覆写同名同签名方法 |
| 操作步骤 | 查索引 → 调用 |
| 预期输出 | 命中子类覆写版本，而非父类版本 |
| 依据 | `../../../README.md`「同签名替换」条款 |
| 优先级 | P0 |

### FT-012：final / abstract / native 方法经统一索引调用

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object, Object...)` |
| 前置条件 | 夹具 `ConcreteModifierEntity`（继承含 `final` / `abstract` / `native` 方法的抽象父类） |
| 操作步骤 | 分别查 `finalMethod` / `abstractMethod` / `nativeMethod` 的索引 → 经统一索引调用；`nativeMethod` 仅断言索引有效并纳入索引空间 |
| 预期输出 | 三类方法均查到有效索引；`finalMethod` 调用成功；`abstractMethod` 分派到具体子类实现并返回其结果；三类方法对外行为与直接调用一致 |
| 依据 | `../../../README.md`「final / abstract / native 不做额外过滤」条款 |
| 优先级 | P1 |

### FT-013：getMethodIndex(Method) 按方法对象精确匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(Method)` |
| 前置条件 | 夹具 `SameSignatureChildEntity extends MethodParentEntity`，两者均声明 `parentPublic()` |
| 操作步骤 | 分别以子类与父类的 `parentPublic` 方法对象查询 `SameSignatureChildEntity` 的访问器 |
| 预期输出 | 子类方法对象返回 ≥ 0 且等于 `getMethodIndex("parentPublic")`；父类方法对象返回 `-1` |
| 依据 | `../../../README.md`「按反射方法对象精确匹配」「同签名当前类优先、替换父类定义」；BT-013 |
| 优先级 | P0 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：统一索引负数 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` 及所有 invoke* 入口 |
| 操作步骤 | 调用 `invoke(-1, entity)` |
| 预期输出 | 抛 `IllegalArgumentException`，消息含非法索引值 `-1` |
| 依据 | 公共约定 2 |
| 优先级 | P0 |

### EB-002：统一索引越界 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` |
| 操作步骤 | 调用 `invoke(9999, entity)` |
| 预期输出 | 抛 `IllegalArgumentException`，不抛 `ArrayIndexOutOfBoundsException` |
| 优先级 | P0 |

### EB-003：getMethodIndex(String, Class...) 参数类型数组为 null 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(String, Class...)` |
| 操作步骤 | 调用 `getMethodIndex("getValue", (Class<?>[]) null)` |
| 预期输出 | 抛 `NullPointerException` |
| 优先级 | P1 |

### EB-004：getMethodIndex(String) 入参 null 抛 NPE、空字符串返回 -1

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(String, Class...)` |
| 操作步骤 | 分别调用 `getMethodIndex((String) null)`、`getMethodIndex("")` |
| 预期输出 | `null` 抛 `NullPointerException`；空字符串返回 `-1` |
| 优先级 | P1 |

### EB-005：of(null) / of(int.class) / of(String[].class) 抛异常

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.of(Class<?>)` |
| 操作步骤 | 依次传入 null / int.class / String[].class |
| 预期输出 | null 抛 NPE；primitive / 数组抛 IllegalArgumentException |
| 依据 | 公共约定 3 |
| 优先级 | P0 |

### EB-006：getMethodIndex(Method) 传 null 抛 NPE

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(Method)` |
| 操作步骤 | 调用 `getMethodIndex((Method) null)` |
| 预期输出 | 抛 NPE |
| 优先级 | P1 |

### EB-007：空实例与空取值入参的调用

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object, Object...)` |
| 前置条件 | 夹具 `TestMethodEntity` 含无参实例方法与单参引用类型方法 |
| 操作步骤 | 以 `null` 实例调用无参方法；再以有效实例、单参引用类型方法传入 `null` 取值调用 |
| 预期输出 | 空实例调用被拒绝并抛约定异常（`NullPointerException`）；`null` 取值按目标方法自身语义处理，不引入额外异常；异常后再次正常调用仍正确 |
| 依据 | `【公开 API】`调用契约 + `【本文档约定】`空值处理 |
| 优先级 | P1 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `MethodAccessorsTest` | `bytebean-core/src/test/java/.../core/MethodAccessorsTest.java` | FT-001 ~ FT-013 |
| `MethodAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-007 |

夹具归属：FT-010 使用 `fixtures/method/Method400Entity` / `Method401Entity` 静态手写规模夹具，其余复用 `bytebean-core/src/test/java/.../fixtures/method/` 现有实体。

---

## 附录：与 MethodInvoker测试用例.md 的关系

本文档承载**聚合层自身职责**（工厂、缓存、索引查询、统一索引调用、边界）。
基础 `MethodInvoker` 的完整功能测试与极端边界测试
（方法权限规则、重载参数匹配、返回类型分支等）由 `MethodInvoker测试用例.md` 承载，
两者互不重叠。

## 附录：变更记录

| 日期 | 说明 |
| :--- | :--- |
| 2026-12-08 | 对齐索引查询 null 入参契约：方法名/参数类型数组为 null 抛 NPE，空字符串仍按未命中返回 -1 | EB-003、EB-004、BT 映射同步 |
| 2026-12-07 | 按业务测试分析文档补齐覆盖缺口：final/abstract/native 方法经统一索引调用、空实例与空取值入参 | 新增 FT-012、EB-007；归属表与附录映射同步 |
| 2026-12-07 | 去除对实现代码 / 调用链 / 实现细节 / 现有测试的引用，预期改以成员访问范围说明与公开 API 契约推导；`of` 无可用方法统一按「返回空 Holder（`isEmpty()` 为 true）」表述；FT-010、EB-003、EB-004、EB-006 删除实现细节说明，改为对外可判定预期 |
| 2026-12-08 | FT-010 规模夹具由运行时生成改为静态手写实体；用例编号与预期不变 |
| 2026-12-09 | 新增 FT-013，覆盖按反射方法对象精确查询索引 |

## 附录：业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 按方法名或反射 Method 定位调用点 | FT-003 ~ FT-005、FT-011、FT-013 | 精确匹配；同签名当前类优先替换父类定义 |
| 父类 private 与接口 default 方法调用 | FT-007、FT-008 | 按声明类路由到对应 owner |
| 框架重复获取访问器与不同规模调用 | FT-002、FT-010 | 重复获取访问器不改变语义；不同方法规模下调用结果正确 |

### 业务测试点映射（BT → 用例）

依据 `MethodAccessors业务测试分析文档.md`，逐条映射 BT 测试点到本文档用例。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 按目标类型取得访问器并调用 | FT-001、FT-006 ~ FT-009 | 取得访问器、查询编号、调用闭环 |
| BT-002 名称与参数类型精确查询 | FT-003 ~ FT-005 | 精确匹配、不存在返回 -1 |
| BT-003 继承链与接口默认统一空间 | FT-007、FT-008 | 父类与接口默认方法调用 |
| BT-004 同签名覆写后位置归属 | FT-011 | 当前类优先替换父类定义 |
| BT-005 不参与方法查询落空 | FT-004 | 不存在方法返回 -1；static/Object/synthetic 排除由 `MethodInvoker测试用例.md` FT-012 ~ FT-014、FT-020 覆盖 |
| BT-006 只读/仅声明/本地实现方法调用 | FT-012 | 三类方法经统一索引收录并可调用 |
| BT-007 基础类型专用入口调用 | FT-009 | 特化 API 经统一索引 |
| BT-008 大规模方法集等价调用 | FT-010 | 不同规模下调用正确 |
| BT-009 同一目标类型访问器复用 | FT-002 | 缓存语义 |
| BT-010 非法位置编号与参数不符 | EB-001 ~ EB-003、EB-006 | 索引负数/越界、null 入参、空名称 |
| BT-011 空实例与空取值处理 | EB-007 | 空实例拒绝、空取值按方法语义处理 |
| BT-012 不支持的目标类型 | EB-005 | null / 基础类型 / 数组 |
| BT-013 按方法对象本身精确查询位置 | FT-013、EB-006 | 反射对象查询与按名查询一致；被覆写方法对象落空 |

`BT-001 ~ BT-013` 均有对应用例，无覆盖缺口。
