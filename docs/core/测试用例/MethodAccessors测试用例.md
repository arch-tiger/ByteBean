# MethodAccessors 测试用例

> 本文档是 `MethodAccessors` 聚合层测试的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `MethodAccessorsTest` 与 `MethodAccessorsBoundaryTest`。
> 本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 [`../规范/操作规则.md`](../规范/操作规则.md)「方法操作规则」，以及
`../规范/MethodInvoker设计规范.md`「体系分层 / 索引层 / 路由规则 / 缓存策略与失效条件」章节。README 仅作架构背景，不作为规则或预期来源。

### 0.2 聚合层职责

`MethodAccessors` 是方法调用的**聚合层**，对调用方呈现为单个 `MethodInvoker`；核心职责：

| 职责 | 依据 |
| :--- | :--- |
| 解析目标类 + 继承链 + 接口默认方法的全部实例方法，分配**统一索引** | `../规范/操作规则.md`「方法操作规则」 |
| 按方法 `declaringClass` 路由到对应基础 `MethodInvoker` 执行调用，内部转换统一索引 → 声明类内局部索引 | `../规范/MethodInvoker设计规范.md`「路由规则」 |
| 方法数 ≤ 400 优先字节码策略，> 400 自动回退 MethodHandle | `../规范/ByteCodeBudgetScore设计规范.md` 与 `../规范/MethodInvoker设计规范.md`「基础 invoker 契约」 |
| 提供 `getMethodIndex(String, Class...)` 与 `getMethodIndex(Method)` 两种查询入口 | `../规范/MethodInvoker设计规范.md`「全局统一索引」 |
| 按目标 Class 缓存实例（Caffeine 弱引用） | `../规范/MethodInvoker设计规范.md`「缓存策略与失效条件」 |

### 0.3 与 FieldAccessors 的实现差异

- **局部索引来源**：方法侧以 `Method` 对象为键显式映射局部索引（`Map<Method, Integer>`），
  不要求同一声明类的方法在全局列表中连续，即使父类/子类方法交错排列也不会错配。
  字段侧依赖 resolver 层级排序 + 游标递增，两者机制不同。
- **继承链**：方法可继承 + 接口 default 方法；字段仅类继承链。

### 0.4 公共约定

1. 方法索引查询失败（方法名不存在、参数类型不匹配）时返回 `-1`（`ExceptionCode.INVALID_INDEX`），**不抛异常**。
2. 统一索引非法（负数或越界）时，聚合层所有调用入口统一抛 `IllegalArgumentException`，
   消息前缀 `MessagePrefixes.INVALID_METHOD_INDEX_PREFIX`。
3. `of(null)` 抛 `NullPointerException`；`of(int.class)`、`of(String[].class)` 抛 `IllegalArgumentException`。
4. 两条策略路径（ByteCode / MethodHandle）经同一统一索引调用，返回值必须一致。
5. 同签名方法**当前类优先、替换父类定义**：子类覆写父类方法时，统一索引只收录子类版本，调用命中子类实现。
6. 本文档所有用例默认**单线程**执行；并发归领域功能测试。
7. 本文档每条用例均标注优先级；`FT` 主流程与规则验证为 P0，`EB` 边界、异常与极值输入为 P1。
8. 本文档用例的预期副作用按行为类别固定：查询与只读调用无副作用；缓存与策略用例除断言返回值外，还需断言其明确写出的缓存/路径状态。未单独写明副作用的用例即不适用上述类别。

---

## 一、完整功能测试（FT-xxx）

### FT-001：of() 对含可调用方法的类返回非 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.of(Class<?>)` |
| 前置条件 | 夹具 `TestMethodEntity` 含实例方法 |
| 操作步骤 | 调用 `MethodAccessors.of(TestMethodEntity.class)` |
| 预期输出 | 返回非 null 的 `MethodAccessors` 实例 |
| 优先级 | P0 |

### FT-002：of() 按目标类缓存

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.of(Class<?>)` |
| 操作步骤 | 连续两次 `MethodAccessors.of(TestMethodEntity.class)` |
| 预期输出 | 两次均返回非 null 实例，且索引查询与调用结果一致；不要求 `assertSame`（弱值缓存可能重建） |
| 依据 | `../规范/MethodInvoker设计规范.md`「缓存策略与失效条件」 |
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

### FT-007：统一索引调用父类 private/protected 方法（按声明类路由）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` |
| 前置条件 | 夹具 `RouteChildEntity extends RouteParentEntity`，父类声明 `parentPrivate()` / `parentProtected()` |
| 操作步骤 | 分别查出两方法的统一索引 → 调用 |
| 预期输出 | 分别返回 `"parent-private"` / `"parent-protected"`；内部路由到父类基础 invoker |
| 优先级 | P0 |

### FT-008：统一索引调用接口 default 方法（按接口声明类路由）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` |
| 前置条件 | 夹具 `DefaultMethodImplEntity` 实现含 default 方法的接口 |
| 操作步骤 | 查 `defaultMethod` 索引 → 调用 |
| 预期输出 | 返回 default 方法的返回值（路由到接口声明类） |
| 优先级 | P0 |

### FT-009：invoke1 特化 API 经统一索引路由正确

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke1(int, Object, Object)` |
| 前置条件 | 夹具含单参方法 `setValue(int)` + `getValue()` |
| 操作步骤 | `invoke1(setIndex, entity, 11)` → `invoke(getIndex, entity)` |
| 预期输出 | 返回 `11` |
| 优先级 | P0 |

### FT-010：方法数阈值两侧策略选择

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.of(Class<?>)` |
| 前置条件 | 动态夹具 `DynamicMethodFixtureFactory.methodEntity(400)` / `methodEntity(401)` 分别生成含 400 / 401 个 public 无参实例方法的实体类，方法名 `method0` ~ `method(N-1)`，每个方法返回 `"v" + 序号` |
| 操作步骤 | 分别调用 `MethodByteCodeInvoker.of(clazz)` 与 `MethodAccessors.of(clazz)`；按 `method0` / `method(N-1)` 的统一索引调用并读回返回值 |
| 预期输出 | 400 方法类 `MethodByteCodeInvoker.of` 非 null；401 方法类返回 null。两侧 `MethodAccessors.of` 均非 null，首 / 末方法分别返回 `"v0"` / `"v" + (N-1)` |
| 备注 | 夹具由 `fixtures/method/DynamicMethodFixtureFactory` 运行时按数量生成，方法清单由数量参数唯一确定，不新增静态夹具文件 |
| 优先级 | P2 |

### FT-011：同签名方法当前类优先替换父类定义

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` |
| 前置条件 | 夹具 `SameSignatureChildEntity extends 父类`，子类覆写同名同签名方法 |
| 操作步骤 | 查索引 → 调用 |
| 预期输出 | 命中子类覆写版本，而非父类版本 |
| 依据 | `../规范/操作规则.md`「同签名替换」条款 |
| 优先级 | P0 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：统一索引负数 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` 及所有 invoke* 入口 |
| 操作步骤 | 调用 `invoke(-1, entity)` |
| 预期输出 | 抛 `IllegalArgumentException`，消息含 `INVALID_METHOD_INDEX_PREFIX + -1` |
| 依据 | 公共约定 2 |
| 优先级 | P0 |

### EB-002：统一索引越界 → IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.invoke(int, Object)` |
| 操作步骤 | 调用 `invoke(9999, entity)` |
| 预期输出 | 抛 `IllegalArgumentException`，不抛 `ArrayIndexOutOfBoundsException` |
| 优先级 | P0 |

### EB-003：getMethodIndex(String, Class...) 参数类型数组 null 返回 -1

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(String, Class...)` |
| 操作步骤 | 调用 `getMethodIndex("getValue", (Class<?>[]) null)` |
| 预期输出 | 返回 `-1`，不抛 NPE（`Arrays.equals(null, ...)` 返回 false） |
| 优先级 | P1 |

### EB-004：getMethodIndex(String) null / 空字符串返回 -1

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `MethodAccessors.getMethodIndex(String, Class...)` |
| 操作步骤 | 分别调用 `getMethodIndex((String) null)`、`getMethodIndex("")` |
| 预期输出 | 均返回 `-1`（`null.equals(...)` 或空串不匹配任何字段） |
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
| 预期输出 | 抛 NPE（内部访问 `method.getName()`） |
| 优先级 | P1 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `MethodAccessorsTest` | `bytebean-core/src/test/java/.../core/MethodAccessorsTest.java` | FT-001 ~ FT-011 |
| `MethodAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-006 |

夹具归属：除 FT-010 使用 `fixtures/method/DynamicMethodFixtureFactory` 运行时生成的阈值夹具外，其余复用 `bytebean-core/src/test/java/.../fixtures/method/` 现有实体，**不新建静态夹具文件**。

---

## 附录：与 MethodInvoker测试用例.md 的关系

本文档承载**聚合层自身职责**（工厂、缓存、策略选择、索引查询、统一索引路由、边界）。
基础 `MethodByteCodeInvoker` / `MethodHandleInvoker` 的完整功能测试与极端边界测试
（方法权限规则、重载参数匹配、返回类型分支等）由 `MethodInvoker测试用例.md` 承载，
两者互不重叠。

## 附录：业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 按方法名或反射 Method 定位调用点 | FT-003 ~ FT-005、FT-011 | 精确匹配；同签名当前类优先替换父类定义 |
| 父类 private 与接口 default 方法调用 | FT-007、FT-008 | 按声明类路由到对应 owner |
| 框架重复获取访问器与阈值策略 | FT-002、FT-010 | 弱值缓存重建不改变语义；阈值两侧策略选择 |
