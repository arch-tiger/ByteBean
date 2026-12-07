# BeanCopier 测试用例

> 本文档是 `BeanCopier` 测试的用例来源：用例编号、操作步骤、预期结果以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `BeanCopierTest` 与 `BeanCopierBoundaryTest`（包 `com.github.archtiger.bytebean.extensions.copier`）。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 `../../../README.md`「主要特性 · Bean / Record 复制」与 `../规范/BeanCopier设计规范.md` 第 3、4、5、6、7 节；Converter 相关用例依据 `../规范/Converter设计规范.md`，**但以当前真实代码接口为准**（见 0.3 约定 12）。

### 0.2 被测对象职责

`BeanCopier` 提供四个入口：

| 入口 | 写入方式 | 返回值 | null 语义 |
| :--- | :--- | :--- | :--- |
| `copyInto(origin, target)` | 就地写已有 Bean 的 setter | 原 target 实例 | 来源值 null 不覆盖 |
| `copyInto(origin, target, registry)` | 同上，支持 converter 类型转换 | 原 target 实例 | 同上；converter 可处理 null（重建路径） |
| `copy(origin, Class<T>)` | 创建/重建目标实例 + setter 填充/规范构造器 | 新实例 | Bean 目标：null 不覆盖；Record 目标：缺失组件传 null |
| `copy(origin, Class<T>, registry)` | 同上，支持 converter | 新实例 | 同上 |

四个入口共享同一个 `CopyKey(originClass, targetClass)` 缓存——converter 效果由执行期 registry 参数动态驱动，同一缓存条目服务「有 registry」与「无 registry」两种调用场景。

### 0.3 公共约定

1. `origin`、`target` 任一为 null → 抛 `NullPointerException`（消息含参数名），不发生任何复制。
2. 就地写以目标 setter 列表驱动配对；重建以目标 Record 组件列表驱动配对。
3. **严格匹配语义**（registry 为 null 或空）：类型匹配为严格 `equals`——不做拆装箱、不做隐式转换；不匹配的属性就地写跳过、重建传 null。
4. **converter 路径语义**（registry 非空）：宽松配对——getter 存在且两侧索引有效就收入执行计划；执行期对每个字段动态查表 `(getterReturnType, setterParamType)`。converter 可覆盖严格匹配、可救回类型 mismatch。
5. getter 识别：`public` 非 `static` 无参，`getXxx`（长度>3）或 `isXxx`（长度>2 且返回**原始类型** boolean）；`Boolean` 包装返回的 `isXxx` 不算 getter。
6. setter 识别：`public` 非 `static`，`setXxx`（长度>3）且恰好一个参数。
7. 同名方法冲突保留**首个声明**（子类优先），不抛异常。
8. 重建入口按 `Class.getRecordComponents()` 顺序调用规范构造器，不受额外大参数构造器干扰。
9. 复制是浅拷贝：只搬运 getter 返回值引用。
10. `copy(origin, Class<T>)` 对 Bean 目标返回**全新实例**；来源 null 不覆盖，新实例未被覆盖的属性保持默认值。
11. Bean 目标必须存在无参构造器，可见性不限；缺少无参构造器时 `copy` 抛 `IllegalArgumentException`。
12. **Converter 接口真实约定**（以当前代码为准，Converter 设计规范已过时）：
    - Converter 只有 `(fromType, toType)` 两维匹配键，**无 fieldName 维度**——同 Registry 内同 key converter 后者覆盖前者。
    - Converter 不携带 fieldName 是因为 ConverterRegistry 是按场景隔离的（不同业务场景维护不同 Registry 实例），不在一个 Registry 里用 fieldName 分流。
    - 就地写路径 getter 返回 null 时跳过 converter（保持「null 不覆盖」契约）；重建路径 getter 返回 null 时 converter 仍会被调用（支持 null → 默认值填充）。
    - Converter 返回 null 时就地写跳过 setter（与「null 不覆盖」语义一致）。
    - Registry 是 Builder 模式：`register(Converter)` 原地 put 返回 this 支持链式调用，同 key 后者覆盖前者。

### 0.4 夹具清单（包 `com.github.archtiger.bytebean.extensions.fixtures.entity`）

| 夹具 | 形态 | 用途 |
| :--- | :--- | :--- |
| `SourceBeanEntity` | bean：name(String)/age(Integer)/enabled(Boolean) | 就地写 / 创建入口的 bean 来源 |
| `TargetBeanEntity` | bean：name/age/enabled/note，无参构造器 | 就地写 / 创建入口的 bean 目标 |
| `SourceRecordEntity` | record(name, age, enabled, extra) | record 来源 |
| `RecordTargetEntity` | record(name, age, city) | record 目标 |
| `BooleanBeanSourceEntity` / `BooleanBeanTargetEntity` | bean：boolean 原始类型 isEnabled/setEnabled、isActive/setName | is-getter 配对 |
| `MismatchValueSourceEntity`(String value) / `MismatchValueTargetEntity`(Integer value) | 类型不匹配夹具 | 严格匹配 / converter 救回 |
| `MismatchRecordTargetEntity` | record(String name, Integer value) | bean→record 类型不匹配 |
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
| `EmptyEntity` | 无任何成员 | BeanNamingUtil 零成员视图 |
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

### FT-018：bean→bean 就地写，类型 mismatch converter 救回（String→Integer）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`（`String getValue()`）；`MismatchValueTargetEntity{name="old", value=50}`（`Integer setValue(Integer)`） |
| registry | `ConverterRegistry` 注册一个 converter：`String→Integer`，实现 `Integer::parseInt` |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；name="alice"；**value=42**（mismatch 被 converter 救回并转换写入） |
| 副作用 | target 被就地修改 |
| 依据 | Converter设计规范 §3「类型 mismatch 时 converter 是唯一救星」、§4.1 就地写热路径 |
| 优先级 | P0 |

### FT-019：bean→bean 就地写，严格匹配被 converter 覆盖

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `TargetBeanEntity` 具备严格匹配的 setter（如 `setName(String)`）；来源 `SourceBeanEntity{name="alice", age=25}` |
| registry | 注册 converter：`String→String`，实现 `s -> s.toUpperCase()`；注册 converter：`Integer→Integer`，实现 `v -> v > 100 ? 0 : v`（范围截断） |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | name="ALICE"（严格匹配字段被 converter 覆盖）；age=25（Integer→Integer converter 不触发截断条件） |
| 依据 | Converter设计规范 §3.1 严格匹配时 converter 可覆盖 |
| 优先级 | P1 |

### FT-020：bean→record 重建，类型 mismatch converter 救回

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） |
| 前置条件 | `MismatchValueSourceEntity{name="bob", value="99"}`；目标 `MismatchRecordTargetEntity(String name, Integer value)` |
| registry | 注册 converter：`String→Integer`，实现 `Integer::parseInt` |
| 操作步骤 | `BeanCopier.copy(origin, MismatchRecordTargetEntity.class, registry)` |
| 预期结果 | 返回**新实例**；name="bob"；**value=99**（mismatch 被 converter 救回）；不抛 NPE |
| 依据 | Converter设计规范 §4.2 重建路径 |
| 优先级 | P0 |

### FT-021：bean→record 重建，getter 返回 null 被 converter 处理

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD，重建路径 null 处理差异） |
| 前置条件 | `SourceBeanEntity{name=null, age=30}`；目标 `RecordTargetEntity("old", 18, "sh")` |
| registry | 注册 converter：`String→String`，实现 `s -> s == null ? "" : s`（null → 空字符串填充） |
| 操作步骤 | `BeanCopier.copy(origin, RecordTargetEntity.class, registry)` |
| 预期结果 | 返回**新实例**；**name=""**（getter 返回 null 被 converter 填充）；age=30；city=null（来源缺失，无 converter 可救） |
| 依据 | Converter设计规范 §4.2「重建路径的 null 处理差异」——重建场景 getter 返回 null 时 converter 仍被调用 |
| 优先级 | P1 |

> **就地写与重建的 null 语义差异**：就地写路径 getter 返回 null 时跳过 converter（保持「null 不覆盖」契约）；重建路径 getter 返回 null 时 converter 仍被调用（重建场景无 target 实例可保持原值，converter 负责填充默认值）。

### FT-022：bean→bean 创建入口（Class 参数）带 registry

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_BEAN 创建分支） |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`TargetBeanEntity` 具备 `setName(String)`、`setNote(String)`；假设 `setNote` 可接收 Integer（为类型匹配示例，或用另一个夹具） |
| registry | 注册 converter：`String→Integer`（示例类型对）、以及 `String→String` 做 trim |
| 操作步骤 | `BeanCopier.copy(origin, TargetBeanEntity.class, registry)` |
| 预期结果 | 返回**新实例**；name="alice"；其他严格匹配字段被填充；不抛异常 |
| 依据 | 设计规范 3.1 + Converter设计规范 §5.1 带 Registry 的 Class 入口 |
| 优先级 | P0 |

### FT-023：registry 为空（ConverterRegistry.empty()）退化为严格匹配快路径

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `MismatchValueSourceEntity{value="42"}`；`MismatchValueTargetEntity{value=50}` |
| registry | `ConverterRegistry.empty()`（Map 为空） |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；value=50 保持不变（空 registry 退化为严格匹配快路径，mismatch 跳过）；行为**完全等价于** `BeanCopier.copyInto(origin, target)` |
| 依据 | BeanCopier 入口层 `registry == null || registry.isEmpty()` 判断 |
| 优先级 | P0 |

### FT-024：registry 为 null 退化为严格匹配快路径

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)`、`BeanCopier.copy(origin, Class<T>, registry)` |
| 前置条件 | 同 FT-023 |
| registry | 直接传 `null` |
| 操作步骤 | `BeanCopier.copyInto(origin, target, null)` |
| 预期结果 | 行为完全等价于无 registry 入口；类型 mismatch 跳过；严格匹配正常复制；不抛 NPE |
| 依据 | BeanCopier 入口层 `registry == null || registry.isEmpty()` 判断 |
| 优先级 | P0 |

### FT-025：Registry 链式注册多个 converter 均生效

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| registry | `registry.register(c1).register(c2)`，c1 是 `String→Integer`，c2 是 `Integer→Integer` 做范围截断 |
| 操作步骤 | 用该 registry 执行 `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | 来源/目标存在匹配 c1 和 c2 的字段 |
| 预期结果 | c1 和 c2 均生效——c1 救回 String→Integer mismatch，c2 对严格匹配的 Integer 字段做截断 |
| 依据 | ConverterRegistry.register 原地 put + 返回 this（Builder 模式） |
| 优先级 | P1 |

### FT-026：Registry 同 key 后者覆盖前者（幂等）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| registry | 先注册 `c1: String→Integer` 实现 `v → v + 1`，再注册 `c2: String→Integer` 实现 `Integer::parseInt`（同 key） |
| 操作步骤 | 用该 registry 执行 `BeanCopier.copyInto(mismatchOrigin, target, registry)`，origin 的 value="100" |
| 预期结果 | value=100（后者 c2 覆盖前者 c1，用的是 parseInt 而非 parseInt 后再加 1） |
| 依据 | ConverterRegistry 单 Map 语义——同 key put 后者覆盖 |
| 优先级 | P1 |

### FT-027：同一类型对，先无 registry 再有 registry 调用，共享缓存条目

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier` 缓存 + converter 路径统一走缓存 |
| 前置条件 | 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对 |
| registry | 注册 converter：`String→Integer`（假设存在匹配的 mismatch 字段） |
| 操作步骤 | ① 先 `BeanCopier.copyInto(origin1, target1)`（无 registry） ② 再 `BeanCopier.copyInto(origin2, target2, registry)`（有 registry） ③ 最后 `BeanCopier.copyInto(origin3, target3)`（再回无 registry） |
| 预期结果 | 三次调用行为各自正确：① 严格匹配；② converter 生效；③ 再次严格匹配；三者共享同一条缓存的 CopyFunction；不抛异常 |
| 依据 | 统一缓存架构——registry 不入缓存键，同一 (origin,target) 所有调用共享同一 lambda，registry 是调用时值 |
| 优先级 | P0 |

### FT-028：就地写路径 getter 返回 null + converter 存在，跳过 converter

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)`（就地写 null 语义） |
| 前置条件 | `SourceBeanEntity{name=null, age=25, enabled=true}`（name getter 返回 null）；`TargetBeanEntity{name="old", age=18}` |
| registry | 注册 converter：`String→String`，实现 `s -> s == null ? "" : s`（与 FT-021 重建路径同一 converter，但就地写应该跳过） |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；**name="old" 保持不变**（就地写路径 getter 返回 null 时直接跳过 converter，null 不覆盖契约优先于 converter 介入）；age=25、enabled=true（非 null 值 + converter 覆盖） |
| 依据 | 约定 12「就地写路径 getter 返回 null 时跳过 converter（保持 null 不覆盖契约）」 |
| 优先级 | P1 |

### FT-029：record→record 重建 + converter 路径

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（RECORD_TO_RECORD） |
| 前置条件 | `SourceRecordEntity("bob", 42, null, "extra")`；目标 `RecordTargetEntity("old", 30, "bj")`，假设新增一个组件类型 mismatch（如 `String description` 由来源 `Integer value=7` converter 救回） |
| registry | 注册 converter：`Integer→String`，实现 `String::valueOf` |
| 操作步骤 | `BeanCopier.copy(origin, RecordTargetEntity.class, registry)` |
| 预期结果 | 返回新 Record 实例；严格匹配组件正常复制；converter 救回的 mismatch 组件也正确填充；来源缺失组件传 null |
| 依据 | Converter 路径四种模型覆盖——record→record 是四种组合之一，与 bean→record 走同一个重建 lambda，来源 getter 视图不同（分量同名 vs get/is 前缀） |
| 优先级 | P2 |

---

## 二、极端边界测试（EB-xxx）

### EB-001 ~ EB-027

见本文档 556-614 行，原有边界用例不变。

---

### EB-028：registry 存在但无匹配 converter，类型 mismatch 字段跳过

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `MismatchValueSourceEntity{value="42"}`；`MismatchValueTargetEntity{value=50}` |
| registry | 非空，但**未注册** `String→Integer` 这个类型对（注册的是 `String→String`、`Integer→Integer` 等） |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；**value=50 保持不变**（registry 存在但无匹配 converter，mismatch 跳过，与严格匹配路径语义一致） |
| 拦截层级 | 执行期 registry.lookup 返回 null |
| 依据 | Converter设计规范 §3「类型 mismatch 且无 converter 可救 → 跳过」 |
| 优先级 | P1 |

### EB-029：converter 内部抛 RuntimeException，热路径原样传播

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | mismatch 字段会走 converter 路径 |
| registry | 注册 converter：内部抛 `IllegalStateException("boom")` |
| 操作步骤 | 执行 copy |
| 预期结果 | 抛 `IllegalStateException`，消息含 "boom"；异常原样传播不被吞掉 |
| 拦截层级 | Converter.convert() 调用点 |
| 依据 | 热路径不做额外异常包装，异常直接传播 |
| 优先级 | P1 |

### EB-030：converter 返回 null，就地写跳过 setter

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | 来源 getter 返回非 null 值；目标 setter 存在 |
| registry | 注册 converter：**无论输入什么都返回 null** |
| 操作步骤 | 执行 copy |
| 预期结果 | converter 被调用但返回 null，**setter 不被调用**（与「null 不覆盖」语义一致）；目标原值保持不变 |
| 拦截层级 | 执行期 converter.convert() 返回 null → 跳过 invoke1 |
| 依据 | Converter 接口注释「返回 null 时就地写路径跳过 setter」 |
| 优先级 | P1 |

### EB-031：copyInto + registry + Record 目标仍然抛 IllegalArgumentException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `RecordTargetEntity("old", 30, "sh")` 实例作为 target；registry 非空 |
| 操作步骤 | `BeanCopier.copyInto(origin, recordInstance, registry)` |
| 预期结果 | 抛 `IllegalArgumentException`；消息含 "Record" 且含改用 `copy(origin, RecordTargetEntity.class)` 的引导；**registry 不影响该拦截** |
| 拦截层级 | 入口 Record 判定（registry 参数处理之前） |
| 依据 | Converter设计规范 §5.3 表「converter 不能让 Record 变成可就地写的类型，物理不可能」 |
| 优先级 | P0 |

### EB-032：Registry.register(null) 抛 NullPointerException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 操作步骤 | `new ConverterRegistry().register(null)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "converter must not be null" |
| 拦截层级 | ConverterRegistry.register 入口校验 |
| 依据 | ConverterRegistry.register 源码 |
| 优先级 | P1 |

### EB-033：Registry.registerAll(null) 抛 NullPointerException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.registerAll(List<Converter>)` |
| 操作步骤 | `new ConverterRegistry().registerAll(null)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "converters must not be null" |
| 拦截层级 | ConverterRegistry.registerAll 入口校验 |
| 依据 | ConverterRegistry.registerAll 源码 |
| 优先级 | P1 |

### EB-034：在 ConverterRegistry.empty() 单例上调用 register 抛 UnsupportedOperationException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 前置条件 | `ConverterRegistry.empty()` 返回不可变 Map（`Collections.emptyMap()`），底层 put 不支持 |
| 操作步骤 | `ConverterRegistry.empty().register(Converter.of(String.class, Integer.class, Integer::parseInt))` |
| 预期结果 | 抛 `UnsupportedOperationException`（`Collections.emptyMap()` 不支持 put） |
| 拦截层级 | Registry 内部 Map put |
| 依据 | ConverterRegistry.empty() 源码使用 `Collections.emptyMap()` + `Collections.unmodifiableMap` 语义 |
| 优先级 | P2 |

### EB-035：Converter.of 参数 null 校验

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `Converter.of(Class, Class, Function)` |
| 操作步骤 | 以下任一调用：① `Converter.of(null, Integer.class, Integer::parseInt)` ② `Converter.of(String.class, null, Integer::parseInt)` ③ `Converter.of(String.class, Integer.class, null)` |
| 预期结果 | 每次都抛 `NullPointerException`，消息分别含 "fromType must not be null"、"toType must not be null"、"fn must not be null" |
| 拦截层级 | Converter.of 入口 `Objects.requireNonNull` |
| 依据 | Converter.of 源码三个参数均做非空校验 |
| 优先级 | P1 |

### EB-036：ConverterRegistry.register 时 converter.getKey() 返回 null 或内部字段为 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 操作步骤 | 构造一个 Converter 实例（不通过 `Converter.of` 工厂），使 `getKey()` 返回：① null；② `new ConverterKey(null, Integer.class)`；③ `new ConverterKey(String.class, null)`；④ `new ConverterKey(null, null)`，分别传入 `register` |
| 预期结果 | 每次都抛 `IllegalArgumentException`，消息含 "converter.getKey() must return a non-null ConverterKey with non-null fromType/toType" |
| 拦截层级 | ConverterRegistry.register 内部 key 校验分支 |
| 依据 | ConverterRegistry.register 源码第 73 行校验 |
| 优先级 | P1 |

### EB-037：ConverterRegistry.registerAll 列表含 null 元素

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.registerAll(List<Converter>)` |
| 操作步骤 | `new ConverterRegistry().registerAll(List.of(Converter.of(String.class, Integer.class, Integer::parseInt), null))` |
| 预期结果 | 抛 `NullPointerException`，消息含 "converter must not be null"（registerAll 逐个调 register，register 内部有 null 校验） |
| 拦截层级 | registerAll → register 内部 `converter == null` 校验 |
| 依据 | ConverterRegistry.register 源码第 69 行 + registerAll 逐个调用 |
| 优先级 | P1 |

---

## 三、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `bytebean-extensions/src/test/java/.../extensions/copier/BeanCopierTest.java` | FT-001 ~ FT-029 |
| `bytebean-extensions/src/test/java/.../extensions/copier/BeanCopierBoundaryTest.java` | EB-001 ~ EB-037（EB-017 已废弃） |

例外登记（依据 `docs/测试规范.md` 第 10 节）：

1. `internal/model`（`CopyKey` / `CopyAction` / `CopyFunction`）、`internal/resolver`（`CopyResolver` 与四个模型解析器）、`internal/builder`（`CopyPlanBuilder`）、`Converter`、`ConverterRegistry`、`ConverterKey` 为纯辅助 / 实现细节类型，不设直接镜像测试，由 `BeanCopierTest` / `BeanCopierBoundaryTest` 间接覆盖；计划缓存由 FT-013、FT-016、FT-017、FT-027 覆盖。`support/BeanNamingUtil` 与 `support/StrUtil` 拥有独立用例文档。
2. 并发场景（多线程共享同一缓存复制函数）归领域功能测试，本文档暂未编写 DF 用例。
3. EB-005、EB-023 的预期异常类型为 `NullPointerException`。
4. EB-018 断言无参构造器缺失时的拦截；EB-027 断言 private 无参构造器可创建。可见性不限，仅以对外契约判断结果。
5. EB-034 是 Registry 内部数据结构约束——调用方通常不会在 `empty()` 返回的不可变实例上 register，此用例登记供知晓行为，不建议作为正常使用方式。
6. Converter 设计规范 §3.2 描述的「字段级 > 通用优先级」在当前真实代码中**不存在**——Converter 只有 `(fromType, toType)` 两维匹配键，无 fieldName 维度。Registry 同 key converter 后者覆盖前者。本文档用例以真实代码接口为准。

---

## 四、变更记录

| 编号 | 变更 | 原因 |
| :--- | :--- | :--- |
| EB-017 | 废弃 | 创建契约由"必须 public 无参构造器"放宽为"存在无参构造器，可见性不限"；原预期（抛 `IllegalArgumentException`）不再成立，成功路径由 EB-027 承接 |
| FT-018 ~ FT-027 | 新增 | Converter 功能测试覆盖 |
| EB-028 ~ EB-034 | 新增 | Converter 边界测试覆盖 |
| FT-028 | 新增 | 就地写路径 getter 返回 null + converter 存在 → 跳过 converter 的语义差异补测（与 FT-021 重建路径形成对照） |
| FT-029 | 新增 | record→record + converter 路径，四种模型 converter 覆盖补全 |
| EB-035 ~ EB-037 | 新增 | Converter.of / ConverterRegistry.register / registerAll 的参数 null 校验分支补测 |
