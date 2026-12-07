# BeanCopier 测试用例

> 本文档是 `BeanCopier` 测试的 **唯一权威来源**：用例编号、操作步骤、预期结果一律以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `BeanCopierTest` 与 `BeanCopierBoundaryTest`（包 `com.github.archtiger.bytebean.extensions.copier`）。
> 本文档不含任何实现代码，也不承担接口设计职责。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 `../../../README.md`「主要特性 · Bean / Record 复制」与 `../规范/BeanCopier设计规范.md` 第 3、4、5、6、7 节。

### 0.2 被测对象职责

`BeanCopier` 提供两个入口：`copyInto(origin, target)` 就地写已有 Bean，`copy(origin, Class<T>)` 创建 / 重建目标。两者按「来源是否 Record × 目标是否 Record」分派四场景：

| 场景 | 写入方式 | 返回值 | null 语义 |
| :--- | :--- | :--- | :--- |
| bean → bean / record → bean | 目标 setter 就地写（`copyInto`），或新建 Bean 后 setter 填充（`copy`） | 原 `target` 实例 / 新 Bean 实例 | 来源值 null 不覆盖 |
| bean → record / record → record | 规范构造器重建（仅 `copy(origin, Class<T>)`） | **新** Record 实例 | 缺失 / null 组件传 null |

### 0.3 公共约定

1. `origin`、`target` 任一为 null → 抛 `NullPointerException`（消息含参数名），不发生任何复制。
2. 就地写以目标 setter 列表驱动配对；重建以目标 Record 组件列表驱动配对。
3. 类型匹配为严格 `equals`：不做拆装箱、不做隐式转换；不匹配的属性就地写跳过、重建传 null。
4. getter 识别：`public` 非 `static` 无参，`getXxx`（长度>3）或 `isXxx`（长度>2 且返回**原始类型** boolean）；`Boolean` 包装返回的 `isXxx` 不算 getter。
5. setter 识别：`public` 非 `static`，`setXxx`（长度>3）且恰好一个参数。
6. 同名方法冲突保留**首个声明**（子类优先），不抛异常（设计规范 5.1 修复项）。
7. 重建入口为 `Class.getRecordComponents()` 的规范构造器，不受额外大参数构造器干扰（设计规范 6 修复项）。
8. 复制是浅拷贝：只搬运 getter 返回值引用。
9. 本文档所有用例默认**单线程**执行；并发归领域功能测试（本文档暂无 DF 用例，登记为例外）。

### 0.4 夹具清单（包 `com.github.archtiger.bytebean.extensions.fixtures.entity`）

| 夹具 | 形态 | 用途 |
| :--- | :--- | :--- |
| `SourceBeanEntity` | bean：name(String)/age(Integer)/enabled(Boolean) | 就地写来源 |
| `TargetBeanEntity` | bean：name/age/enabled/note | 就地写目标 |
| `SourceRecordEntity` | record(name, age, enabled, extra) | record 来源 |
| `RecordTargetEntity` | record(name, age, city) | record 目标 |
| `BooleanBeanSourceEntity` / `BooleanBeanTargetEntity` | bean：boolean 原始类型 isEnabled/setEnabled、isActive/setName | is-getter 配对 |
| `MismatchValueSourceEntity`(String value) / `MismatchValueTargetEntity`(Integer value) | 类型不匹配夹具 | 严格匹配 |
| `ComplexTypeSourceEntity` / `ComplexTypeTargetEntity` | bean：List<String> tags、Map<String,String> metadata | 浅拷贝 |
| `BaseIdEntity`(id) / `ExtendedNameEntity extends BaseIdEntity`(name) | 继承链夹具 | 继承配对 / 协变遮蔽 |
| `CovariantDataTargetEntity` | bean：setData(String) | 协变返回值目标 |
| `NoSetterTargetEntity` | bean：仅 getter | 无 setter 目标 |
| `StaticAccessorSourceEntity` | bean：仅 static getName/setName | static 排除 |
| `WrapperIsGetterSourceEntity` | bean：Boolean isEnabled() | 包装 is 排除 |
| `OverloadedGetterSourceEntity` | bean：getAge() 与 getAge(Integer) | 重载消歧 |
| `OverloadedSetterTargetEntity` | bean：setNote(String) 与 setNote(String,String) | 重载消歧 |
| `PrimitiveRecordTargetEntity` | record(int value) | 原始类型组件 |
| `WideCtorRecordTargetEntity` | record(String name) + public 额外双参构造器 | 规范构造器修复验证 |

---

## 一、完整功能测试（FT-xxx）

### FT-001：bean→bean 常规复制

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto`（bean→bean） |
| 前置条件 | `SourceBeanEntity{name="alice", age=null, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false, note="keep"}` |
| 操作步骤 | `TargetBeanEntity copied = BeanCopier.copyInto(origin, target)` |
| 预期结果 | `copied == target`（同引用）；name="alice"；age=18（来源 null 不覆盖）；enabled=true；note="keep"（来源无此属性） |
| 副作用 | target 被就地修改 |
| 依据 | 设计规范 3 场景表、5.3 |
| 优先级 | P0 |

### FT-002：bean→bean 来源全 null

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceBeanEntity` 三属性全 null；`TargetBeanEntity` 全有值 |
| 操作步骤 | copy |
| 预期结果 | 返回原 target；所有属性保持原值不变 |
| 依据 | 设计规范 3「来源值 null 不覆盖」 |
| 优先级 | P0 |

### FT-003：bean→bean 原始类型 boolean 的 is-getter 配对

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `BooleanBeanSourceEntity{name="alice", enabled=true, active=false}`；`BooleanBeanTargetEntity{name="old", enabled=false, active=true}` |
| 操作步骤 | copy |
| 预期结果 | name="alice"；isEnabled()==true；isActive()==false |
| 依据 | 设计规范 5.1 / 5.2 |
| 优先级 | P0 |

### FT-004：bean→bean 类型不匹配属性跳过

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="100"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 操作步骤 | copy |
| 预期结果 | name="alice"；value=50 保持不变（String→Integer 严格不匹配，跳过） |
| 依据 | 设计规范 5.3 |
| 优先级 | P0 |

### FT-005：bean→bean 引用类型浅拷贝

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `ComplexTypeSourceEntity{name="alice", tags=[t1,t2], metadata={k1:v1}}`；`ComplexTypeTargetEntity` 全有旧值 |
| 操作步骤 | copy |
| 预期结果 | tags / metadata 与来源**同引用**（`assertSame`），不发生克隆 |
| 依据 | 设计规范 10「浅拷贝」 |
| 优先级 | P1 |

### FT-006：bean→bean 继承链 getter/setter 参与配对

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `ExtendedNameEntity`（继承 `BaseIdEntity`，id 由父类 getter 提供）；目标 `TargetBeanEntity` 有 setName；另备一个含 setId 的目标夹具复用 `CovariantDataTargetEntity` 不适用时以 `ExtendedNameEntity → ExtendedNameEntity` 新实例验证 |
| 操作步骤 | copy |
| 预期结果 | 父类声明的 getId 与子类 getName 均正常复制 |
| 依据 | 设计规范 5.1「继承链上的 getter/setter 均参与」 |
| 优先级 | P1 |

### FT-007：record→bean 常规复制

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceRecordEntity("bob", null, true, "ignored")`；`TargetBeanEntity{name="old", age=20, enabled=false, note="keep"}` |
| 操作步骤 | copy |
| 预期结果 | 返回原 target；name="bob"；age=20（null 不覆盖）；enabled=true；note="keep"（extra 无对应 setter，忽略） |
| 依据 | 设计规范 3 |
| 优先级 | P0 |

### FT-008：record→bean 无匹配 setter 组件不生效

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceRecordEntity("bob", 30, true, "ignored")`；`NoSetterTargetEntity{title="keep"}` |
| 操作步骤 | copy |
| 预期结果 | 返回原 target，所有属性保持原值 |
| 依据 | 设计规范 3「属性准入由目标决定」 |
| 优先级 | P1 |

### FT-009：bean→record 常规重建

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceBeanEntity{name="new", age=25, ...}`；`RecordTargetEntity("old", 30, "sh")` |
| 操作步骤 | copy |
| 预期结果 | 返回**新实例**（`assertNotSame`）；name="new"；age=25；city=null（来源缺失组件） |
| 依据 | 设计规范 3 重建行 |
| 优先级 | P0 |

### FT-010：bean→record 来源值为 null 的组件传 null

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceBeanEntity{name=null, age=null}`；`RecordTargetEntity` 全有值 |
| 操作步骤 | copy |
| 预期结果 | 新实例 name=null、age=null、city=null（重建场景不做部分字段合并） |
| 依据 | 设计规范 3「缺失属性语义」 |
| 优先级 | P0 |

### FT-011：bean→record 类型不匹配组件传 null

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `MismatchValueSourceEntity{value="100"}` 形态夹具（getValue 返回 String）；目标 record 组件 value 为 Integer |
| 操作步骤 | copy |
| 预期结果 | 该组件为 null，其余匹配组件正常 |
| 依据 | 设计规范 5.3、6 |
| 优先级 | P1 |

### FT-012：record→record 常规重建

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceRecordEntity("alice", 25, true, "x")`；`RecordTargetEntity("old", 40, "bj")` |
| 操作步骤 | copy |
| 预期结果 | 新实例 name="alice"、age=25、city=null |
| 依据 | 设计规范 3 |
| 优先级 | P0 |

### FT-013：同类型对重复调用行为一致（缓存路径）

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | 同一 origin/target 类对连续调用 3 次 |
| 操作步骤 | 每次用不同数据的新实例调用 copy |
| 预期结果 | 三次结果均按 FT-001 规则成立，缓存命中不产生行为差异 |
| 依据 | 设计规范 7 |
| 优先级 | P1 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：origin 为 null

| 项 | 内容 |
| :--- | :--- |
| 操作步骤 | `BeanCopier.copyInto(null, target)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "origin"；target 未被修改 |
| 拦截层级 | 入口判空 |
| 依据 | 设计规范 3 |
| 优先级 | P0 |

### EB-002：target 为 null

| 项 | 内容 |
| :--- | :--- |
| 操作步骤 | `BeanCopier.copyInto(origin, null)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "target" |
| 拦截层级 | 入口判空 |
| 依据 | 设计规范 3 |
| 优先级 | P0 |

### EB-003：来源类无任何 public getter

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | 来源实例字段全私有且无 getter（如 `new Object()` 派生的空 bean） |
| 操作步骤 | copy 到 `TargetBeanEntity` |
| 预期结果 | 返回原 target，所有属性不变，不抛异常 |
| 依据 | 设计规范 5.1 |
| 优先级 | P1 |

### EB-004：目标 bean 无 setter

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | 来源 `SourceBeanEntity` 全有值；目标 `NoSetterTargetEntity` |
| 操作步骤 | copy |
| 预期结果 | 返回原 target，属性不变 |
| 依据 | 设计规范 3 |
| 优先级 | P1 |

### EB-005：重建时原始类型组件缺失值

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | 来源无匹配 getter；目标 `PrimitiveRecordTargetEntity(int value)` |
| 操作步骤 | copy |
| 预期结果 | 抛 `NullPointerException`（core 构造器路径对 primitive 组件拆箱 null 失败，已实测回填） |
| 依据 | 设计规范 6 |
| 优先级 | P1 |

### EB-006：来源与目标完全不匹配

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceBeanEntity` → `RecordTargetEntity`（名称、类型全不匹配的新夹具） |
| 操作步骤 | copy |
| 预期结果 | 返回新 Record，所有组件为 null；不抛异常 |
| 依据 | 设计规范 3「缺失属性语义」 |
| 优先级 | P1 |

### EB-007：来源同名 getter 重载不抛异常（修复项）

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `OverloadedGetterSourceEntity` 同时声明 `getAge()` 与 `getAge(Integer)`；目标 `TargetBeanEntity` |
| 操作步骤 | copy |
| 预期结果 | 不抛 `IllegalStateException`；无参 `getAge()` 正常参与配对 |
| 依据 | 设计规范 5.1 重载消歧 |
| 优先级 | P0 |

### EB-008：目标同名 setter 重载按单参配对

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | 来源 `SourceBeanEntity{name="alice"}`；目标 `OverloadedSetterTargetEntity` 声明 `setName(String)` 与 `setName(String, String)` |
| 操作步骤 | copy |
| 预期结果 | 单参 setter 正常调用，name="alice"，不抛异常 |
| 依据 | 设计规范 5.1 |
| 优先级 | P0 |

### EB-009：Boolean 包装类型的 isXxx 不算 getter

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `WrapperIsGetterSourceEntity` 仅有 `Boolean isEnabled()` 与 `getName()`；目标 `TargetBeanEntity` |
| 操作步骤 | copy |
| 预期结果 | name 正常复制；enabled 保持目标原值（is-getter 返回包装类型不识别） |
| 依据 | 设计规范 5.2 |
| 优先级 | P1 |

### EB-010：父子协变返回值同名 getter，子类声明优先

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `BaseIdEntity` 声明 `Object getData()`；`ExtendedNameEntity` 覆写为 `String getData()`；目标 `CovariantDataTargetEntity.setData(String)` |
| 操作步骤 | copy(子类实例, target) |
| 预期结果 | 以子类 String 版本配对成功，data 被复制；不抛异常 |
| 依据 | 设计规范 5.1「保留首个声明（子类优先）」 |
| 优先级 | P1 |

### EB-011：static getter/setter 不参与配对

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `StaticAccessorSourceEntity` 仅有 `public static getName()`；目标 `TargetBeanEntity{name="old"}` |
| 操作步骤 | copy |
| 预期结果 | name 保持 "old"，static 方法不被当作 getter |
| 依据 | 设计规范 5.1 |
| 优先级 | P1 |

### EB-012：目标 Record 存在比规范构造器参数更多的 public 构造器（修复项）

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `WideCtorRecordTargetEntity(String name)` 另声明 `public WideCtorRecordTargetEntity(String name, Integer extra)`；来源提供 name |
| 操作步骤 | copy |
| 预期结果 | 仍以**规范构造器**（单参）重建：name 复制成功，不因选中双参构造器而错位或失败 |
| 依据 | 设计规范 6 |
| 优先级 | P0 |

### EB-013：目标 Record 有 primitive 组件且来源值存在

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | 来源提供 `int`/`Integer` 精确匹配的 getter；目标 `PrimitiveRecordTargetEntity(int value)` |
| 操作步骤 | copy |
| 预期结果 | 重建成功，value 正确；primitive 与包装类型不互相匹配（缺 Integer getter 时该组件走 null → 触发 EB-005 行为） |
| 依据 | 设计规范 5.3 |
| 优先级 | P1 |

---

## 三、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `bytebean-extensions/src/test/java/.../extensions/copier/BeanCopierTest.java` | FT-001 ~ FT-013 |
| `bytebean-extensions/src/test/java/.../extensions/copier/BeanCopierBoundaryTest.java` | EB-001 ~ EB-013 |

例外登记（依据 `docs/测试规范.md` 第 10 节）：

1. `internal/CopyKey`、`internal/CopyAction`、`internal/CopyFunction`、`internal/CopyResolver` 为纯辅助 / 实现细节类型，不设直接镜像测试，由 `BeanCopierTest` / `BeanCopierBoundaryTest` 间接覆盖（间接覆盖点：CopyResolver 计划缓存经 FT-013 覆盖）。`support/BeanNamingUtil` 与 `support/StrUtil` 已于 2026-12-05 起拥有独立用例文档（`BeanNamingUtil测试用例.md` / `StrUtil测试用例.md`），不再依赖本文档间接覆盖。
2. 并发场景（多线程共享同一缓存复制函数）归领域功能测试，本文档暂未编写 DF 用例。
3. EB-005 的异常类型已实测回填为 `NullPointerException`，用例与实现一致。
