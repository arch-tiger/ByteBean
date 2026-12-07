# BeanCopier 测试用例

> 本文档是 `BeanCopier` 测试的用例来源：用例编号、操作步骤、预期结果以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `BeanCopierTest` 与 `BeanCopierBoundaryTest`（包 `com.github.archtiger.bytebean.extensions.copier`）。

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
6. 同名方法冲突保留**首个声明**（子类优先），不抛异常（设计规范 5.1）。
7. 重建入口为 `Class.getRecordComponents()` 的规范构造器，不受额外大参数构造器干扰（设计规范 6）。
8. 复制是浅拷贝：只搬运 getter 返回值引用。
9. 本文档用例默认**单线程**执行；并发场景归领域功能测试，本文档登记为例外。
10. `copy(origin, Class<T>)` 对 Bean 目标返回**全新实例**：由无参构造器创建后再填充；来源 null 不覆盖，新实例未被来源覆盖的属性保持默认值。
11. Bean 目标必须存在无参构造器，可见性不限（public/protected/包私有/private 均由 core 的受控构造器访问执行）；缺少无参构造器时 `copy` 抛 `IllegalArgumentException`。

### 0.4 夹具清单（包 `com.github.archtiger.bytebean.extensions.fixtures.entity`）

| 夹具 | 形态 | 用途 |
| :--- | :--- | :--- |
| `SourceBeanEntity` | bean：name(String)/age(Integer)/enabled(Boolean) | 就地写 / 创建入口的 bean 来源 |
| `TargetBeanEntity` | bean：name/age/enabled/note，无参构造器 | 就地写 / 创建入口的 bean 目标 |
| `SourceRecordEntity` | record(name, age, enabled, extra) | record 来源 |
| `RecordTargetEntity` | record(name, age, city) | record 目标 |
| `BooleanBeanSourceEntity` / `BooleanBeanTargetEntity` | bean：boolean 原始类型 isEnabled/setEnabled、isActive/setName | is-getter 配对 |
| `MismatchValueSourceEntity`(String value) / `MismatchValueTargetEntity`(Integer value) | 类型不匹配夹具 | 严格匹配 |
| `MismatchRecordTargetEntity` | record(String name, Integer value) | bean→record 类型不匹配传 null |
| `ComplexTypeSourceEntity` / `ComplexTypeTargetEntity` | bean：List<String> tags、Map<String,String> metadata | 浅拷贝 |
| `BaseIdEntity`(id, Object data) / `ExtendedNameEntity extends BaseIdEntity`(name，协变 String getData) | 继承链夹具 | 继承配对 / 协变遮蔽 |
| `CovariantDataTargetEntity` | bean：setData(String) | 协变返回值目标 |
| `IdNameTargetEntity` | bean：id(Integer)/name(String) | 继承链就地写目标 |
| `NoSetterTargetEntity` | bean：仅 getTitle()，恒为 "keep" | 无 setter 目标 |
| `StaticAccessorSourceEntity` | bean：仅 public static getName/setName | static 排除 |
| `WrapperIsGetterSourceEntity` | bean：Boolean isEnabled() + getName() | 包装 is 排除 |
| `OverloadedGetterSourceEntity` | bean：getAge() 与 getAge(Integer) | 重载消歧 |
| `OverloadedSetterTargetEntity` | bean：setName(String) 与 setName(String,String) | 重载消歧 |
| `PrimitiveRecordTargetEntity` | record(int value) | 原始类型组件 |
| `WideCtorRecordTargetEntity` | record(String name) + public 额外双参构造器 | 规范构造器验证 |
| `GetterlessSourceEntity` | 无 public getter（仅私有 name） | 空来源视图 |
| `UnmatchedSourceEntity` | 仅 getLabel() | 来源与目标完全无交集 |
| `IntValueSourceEntity` | bean：int value | primitive 精确匹配 |
| `EmptyEntity` | 无任何成员 | BeanNamingUtil 零成员视图（BeanCopier 不直接使用） |
| `NamingBoundaryEntity` | 前缀边界命名 | 仅 BeanNamingUtil 用例使用 |
| `PrivateNoArgCtorBeanEntity` | public class，仅声明 private 无参构造器 | EB-027 |
| `PublicArgsOnlyBeanEntity` | public class，仅声明 public 单参构造器 | EB-018 |
| `AbstractBeanTargetEntity` | abstract class，public 无参构造器 | EB-019 |
| `SetterInterfaceTarget` | interface：void setName(String) | EB-020 |
| `EnumBeanTargetEntity` | enum：setName(String) | EB-021 |
| `BoxedValueSourceEntity` | bean：Integer getValue() | EB-022 / EB-023 |
| `PrimitiveSetterTargetEntity` | bean：int value，setValue(int) | EB-022 |
| `HiddenFieldBaseEntity` / `HiddenFieldChildEntity` | 父子同名字段 data + 同签名 getData/setData | EB-024 |
| `EmptyRecordTargetEntity` | record() | EB-026 |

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
| 前置条件 | `ExtendedNameEntity{id=7, name="child-name"}`（继承 `BaseIdEntity`，id 由父类 getter 提供）；目标 `IdNameTargetEntity{id=0, name="old"}` |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target（`assertSame`）；父类声明的 id 与子类声明的 name 均正常复制 |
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
| 前置条件 | `MismatchValueSourceEntity{value="100"}`（`String getValue()`）；目标 `MismatchRecordTargetEntity(String name, Integer value)` |
| 操作步骤 | copy |
| 预期结果 | 该组件为 null，其余匹配组件正常 |
| 依据 | 设计规范 5.3、6 |
| 优先级 | P1 |

### FT-012：record→record 常规重建

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceRecordEntity("alice", 25, true, "x")`；`RecordTargetEntity("old", 40, "bj")` |
| 操作步骤 | copy |
| 预期结果 | 返回**新实例**（`assertNotSame`）；name="alice"、age=25、city=null |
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

### FT-014：创建入口 bean→bean 新建实例并填充

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_BEAN 创建分支） |
| 前置条件 | `SourceBeanEntity{name="alice", age=null, enabled=true}`；`TargetBeanEntity` 具备无参构造器 |
| 操作步骤 | `TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class)` |
| 预期结果 | 返回非 null 且为**新实例**（`assertNotSame`）；name="alice"；age=null；enabled=true；note=null（新实例默认值） |
| 副作用 | 不修改 `origin` |
| 依据 | 设计规范 3.1、3.2、3.3 |
| 优先级 | P0 |

### FT-015：创建入口 record→bean 新建实例并填充

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_BEAN 创建分支） |
| 前置条件 | `SourceRecordEntity("bob", null, true, "ignored")`；`TargetBeanEntity` 具备无参构造器 |
| 操作步骤 | `TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class)` |
| 预期结果 | 返回**新实例**（`assertNotSame`）；name="bob"；age=null；enabled=true；note=null（extra 无对应 setter，忽略） |
| 副作用 | 不修改 `origin` |
| 依据 | 设计规范 3.1、3.2 |
| 优先级 | P0 |

### FT-016：创建入口 Record 重建重复调用返回不同新实例（缓存命中）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（Record 重建 + 计划缓存） |
| 前置条件 | 同一 `(SourceRecordEntity, RecordTargetEntity)` 类型对连续调用 2 次 |
| 操作步骤 | 每次用内容相同的新来源实例调用 `copy` |
| 预期结果 | 两次均返回新实例，两次结果 `assertNotSame`；内容均按 FT-012 规则成立；不抛异常 |
| 依据 | 设计规范 4、7 |
| 优先级 | P1 |

### FT-017：缓存按键隔离，不同来源类型对不串计划

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto`（计划缓存键 `CopyKey(originClass, targetClass)`） |
| 前置条件 | 同一目标类 `TargetBeanEntity`；来源分别为 `SourceBeanEntity{name="bean"}` 与 `SourceRecordEntity("record", 20, true, "extra")` |
| 操作步骤 | 先 `copyInto(beanOrigin, target1)`，再 `copyInto(recordOrigin, target2)` |
| 预期结果 | target1 按 FT-001 语义成立（note 保持原值）；target2 按 FT-007 语义成立（note 保持原值、extra 不生效）；两次结果互不影响 |
| 依据 | 设计规范 4、7 |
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
| 前置条件 | `GetterlessSourceEntity`（仅私有 name，无任何 public getter） |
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
| 前置条件 | `GetterlessSourceEntity`（无匹配 getter）；目标 `PrimitiveRecordTargetEntity(int value)` |
| 操作步骤 | copy |
| 预期结果 | 抛 `NullPointerException`（core 构造器路径对 primitive 组件拆箱 null 失败） |
| 依据 | 设计规范 6 |
| 优先级 | P1 |

### EB-006：来源与目标完全不匹配

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `UnmatchedSourceEntity{label="only-label"}`（仅 getLabel）→ `RecordTargetEntity` |
| 操作步骤 | copy |
| 预期结果 | 返回新 Record，所有组件为 null；不抛异常 |
| 依据 | 设计规范 3「缺失属性语义」 |
| 优先级 | P1 |

### EB-007：来源同名 getter 重载不抛异常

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

### EB-012：目标 Record 存在比规范构造器参数更多的 public 构造器

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `WideCtorRecordTargetEntity(String name)` 另声明 `public WideCtorRecordTargetEntity(String name, Integer extra)`；来源提供 name |
| 操作步骤 | copy |
| 预期结果 | 仍以**规范构造器**（单参）重建：name 复制成功，不因选中双参构造器而错位或失败 |
| 依据 | 设计规范 6 |
| 优先级 | P0 |

### EB-013：目标 Record 的 primitive 组件由同类型 getter 精确匹配

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `IntValueSourceEntity{value=42}`（`int getValue()`）；目标 `PrimitiveRecordTargetEntity(int value)` |
| 操作步骤 | `BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class)` |
| 预期结果 | 重建成功，value=42；不抛异常 |
| 依据 | 设计规范 5.3 |
| 优先级 | P1 |

> 包装类型 → primitive 的反例单列为 EB-023，不在本用例内重复断言。

### EB-014：copyInto 传入 Record 实例目标

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceBeanEntity{name="alice"}`；`RecordTargetEntity("old", 30, "sh")` 实例 |
| 操作步骤 | `BeanCopier.copyInto(origin, recordInstance)` |
| 预期结果 | 抛 `IllegalArgumentException`；消息含 "Record" 且含 `copy(origin, RecordTargetEntity.class)` 引导；不产生任何写入 |
| 拦截层级 | 入口 Record 判定（模型分派前） |
| 依据 | 设计规范 3.1、3.3 |
| 优先级 | P0 |

### EB-015：copy 的 targetClass 为 null

| 项 | 内容 |
| :--- | :--- |
| 操作步骤 | `BeanCopier.copy(origin, (Class<TargetBeanEntity>) null)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "targetClass"；不发生任何复制 |
| 拦截层级 | 入口判空 |
| 依据 | 设计规范 3.3 |
| 优先级 | P0 |

### EB-016：copy 的 origin 为 null

| 项 | 内容 |
| :--- | :--- |
| 操作步骤 | `BeanCopier.copy(null, TargetBeanEntity.class)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "origin"；不创建目标实例 |
| 拦截层级 | 入口判空（先于目标创建） |
| 依据 | 设计规范 3.3 |
| 优先级 | P0 |

### EB-017（已废弃）：Bean 目标仅有 private 无参构造器

| 项 | 内容 |
| :--- | :--- |
| 状态 | 已废弃，替代用例 EB-027（见第四节） |
| 前置条件 | `PrivateNoArgCtorBeanEntity`：public class，仅声明 `private PrivateNoArgCtorBeanEntity()` |
| 操作步骤 | `BeanCopier.copy(origin, PrivateNoArgCtorBeanEntity.class)` |
| 预期结果 | 原预期为抛 `IllegalArgumentException`；现契约已放宽，实际创建成功，见 EB-027 |
| 拦截层级 | 入口构造器解析（`resolveNoArgConstructor`） |
| 依据 | 设计规范 3.3、10 |
| 优先级 | P0 |

> 该用例记录旧契约（必须 public 无参构造器）；现契约已放宽为“存在无参构造器，可见性不限”。

### EB-018：Bean 目标仅有 public 有参构造器

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `PublicArgsOnlyBeanEntity`：public class，仅声明 `public PublicArgsOnlyBeanEntity(String name)` |
| 操作步骤 | `BeanCopier.copy(origin, PublicArgsOnlyBeanEntity.class)` |
| 预期结果 | 抛 `IllegalArgumentException`，消息指明缺少无参构造器；不创建实例 |
| 拦截层级 | 入口构造器解析（`resolveNoArgConstructor`） |
| 依据 | 设计规范 3.3、10 |
| 优先级 | P0 |

### EB-019：Bean 目标为 abstract 类

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `AbstractBeanTargetEntity`：abstract class，含 public 无参构造器 |
| 操作步骤 | `BeanCopier.copy(origin, AbstractBeanTargetEntity.class)` |
| 预期结果 | 抛 `IllegalArgumentException`；不创建实例 |
| 拦截层级 | core 构造器解析对 abstract 类的校验 |
| 依据 | 设计规范 3.3 |
| 优先级 | P1 |

### EB-020：Bean 目标为 interface

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SetterInterfaceTarget`：interface，声明 `void setName(String name)` |
| 操作步骤 | `BeanCopier.copy(origin, SetterInterfaceTarget.class)` |
| 预期结果 | 抛 `IllegalArgumentException`；不创建实例 |
| 拦截层级 | core 构造器解析对不可实例化类型的校验 |
| 依据 | 设计规范 3.3 |
| 优先级 | P1 |

### EB-021：Bean 目标为 enum

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `EnumBeanTargetEntity`：enum，声明 `setName(String name)` |
| 操作步骤 | `BeanCopier.copy(origin, EnumBeanTargetEntity.class)` |
| 预期结果 | 抛 `IllegalArgumentException`；不创建实例 |
| 拦截层级 | core 构造器解析对 enum 的校验 |
| 依据 | 设计规范 3.3 |
| 优先级 | P1 |

### EB-022：包装类型 getter 与 primitive setter 严格不匹配

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `BoxedValueSourceEntity{value=7}`（`Integer getValue()`）；`PrimitiveSetterTargetEntity{value=0}`（`setValue(int)`） |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；value 保持 0（Integer→int 不做拆箱，跳过）；不抛异常 |
| 拦截层级 | 计划构建阶段类型匹配 |
| 依据 | 设计规范 5.3 |
| 优先级 | P1 |

### EB-023：包装类型 getter 与 primitive Record 组件不匹配

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `BoxedValueSourceEntity{value=7}`（`Integer getValue()`）；目标 `PrimitiveRecordTargetEntity(int value)` |
| 操作步骤 | `BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class)` |
| 预期结果 | 抛 `NullPointerException`（组件类型不匹配回落 null，primitive 组件拆箱失败） |
| 拦截层级 | 执行期规范构造器调用 |
| 依据 | 设计规范 5.3、6 |
| 优先级 | P1 |

### EB-024：父子同名字段 + 同签名 getter，子类声明优先

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `HiddenFieldBaseEntity`(String data) 与 `HiddenFieldChildEntity extends HiddenFieldBaseEntity`(同名字段 data，覆盖同签名 getData/setData)；子类实例 data="child"；目标 `CovariantDataTargetEntity{data="old"}` |
| 操作步骤 | `BeanCopier.copyInto(childInstance, target)` |
| 预期结果 | 返回原 target；data="child"（子类字段值生效）；不抛异常 |
| 拦截层级 | 计划构建阶段 getter 视图（首个声明优先） |
| 依据 | 设计规范 5.1 |
| 优先级 | P1 |

### EB-025：origin 与 target 为同一实例的自复制

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `SourceBeanEntity{name="alice", age=null, enabled=true}` |
| 操作步骤 | `BeanCopier.copyInto(origin, origin)` |
| 预期结果 | 返回同一引用（`assertSame`）；name="alice"、age=null、enabled=true 均不变；不抛异常 |
| 拦截层级 | 热路径执行 |
| 依据 | 设计规范 3.3、10 |
| 优先级 | P2 |

### EB-026：零组件 Record 目标重建

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `EmptyRecordTargetEntity`：`record EmptyRecordTargetEntity()`；来源 `SourceBeanEntity` |
| 操作步骤 | `BeanCopier.copy(origin, EmptyRecordTargetEntity.class)` |
| 预期结果 | 返回非 null 新实例；不抛异常（按空参数调用规范构造器） |
| 拦截层级 | 计划构建 / 执行 |
| 依据 | 设计规范 6 |
| 优先级 | P2 |

### EB-027：Bean 目标仅有 private 无参构造器可成功创建

| 项 | 内容 |
| :--- | :--- |
| 前置条件 | `PrivateNoArgCtorBeanEntity`：public class，仅声明 `private PrivateNoArgCtorBeanEntity()`；来源 `SourceBeanEntity{name="alice"}` |
| 操作步骤 | `BeanCopier.copy(origin, PrivateNoArgCtorBeanEntity.class)` |
| 预期结果 | 创建成功，返回实例 name="alice"；不抛异常 |
| 拦截层级 | 入口构造器解析与 core 受控访问 |
| 依据 | 设计规范 3.3、10 |
| 优先级 | P1 |

---

## 三、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `bytebean-extensions/src/test/java/.../extensions/copier/BeanCopierTest.java` | FT-001 ~ FT-017 |
| `bytebean-extensions/src/test/java/.../extensions/copier/BeanCopierBoundaryTest.java` | EB-001 ~ EB-027（EB-017 已废弃） |

例外登记（依据 `docs/测试规范.md` 第 10 节）：

1. `internal/model`（`CopyKey` / `CopyAction` / `CopyFunction`）、`internal/resolver`（`CopyResolver` 与四个模型解析器）、`internal/builder`（`CopyPlanBuilder`）为纯辅助 / 实现细节类型，不设直接镜像测试，由 `BeanCopierTest` / `BeanCopierBoundaryTest` 间接覆盖；计划缓存由 FT-013、FT-016、FT-017 覆盖。`support/BeanNamingUtil` 与 `support/StrUtil` 拥有独立用例文档。
2. 并发场景（多线程共享同一缓存复制函数）归领域功能测试，本文档暂未编写 DF 用例。
3. EB-005、EB-023 的预期异常类型为 `NullPointerException`。
4. EB-018 断言无参构造器缺失时的拦截；EB-027 断言 private 无参构造器可创建。可见性不限，仅以对外契约判断结果。

---

## 四、变更记录

| 编号 | 变更 | 原因 |
| :--- | :--- | :--- |
| EB-017 | 废弃 | 创建契约由“必须 public 无参构造器”放宽为“存在无参构造器，可见性不限”；原预期（抛 `IllegalArgumentException`）不再成立，成功路径由 EB-027 承接 |
