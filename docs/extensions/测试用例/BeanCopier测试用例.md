# BeanCopier 测试用例

> 本文档是 `BeanCopier` 测试的用例来源：用例编号、操作步骤、预期结果以本文档为准。
> 依据 `../../测试规范.md`，本文件承载**完整功能测试**（`FT-xxx`）与**极端边界测试**（`EB-xxx`），
> 分别对应镜像文件 `BeanCopierTest` 与 `BeanCopierBoundaryTest`（包 `com.github.archtiger.bytebean.extensions.copier`）。

---

## 〇、定位、依据与公共约定

### 0.1 编写依据

依据 `../../../README.md`「主要特性 · Bean / Record 复制」、`../规范/BeanCopier设计规范.md` 与 `../规范/Converter设计规范.md`。预期仅由业务场景与对外行为契约推导，不引用实现代码或既有测试。

### 0.2 被测对象职责

`BeanCopier` 提供四个入口：

| 入口 | 写入方式 | 返回值 | null 语义 |
| :--- | :--- | :--- | :--- |
| `copyInto(origin, target)` | 就地写已有 Bean 的 setter | 原 target 实例 | 来源值 null 不覆盖 |
| `copyInto(origin, target, registry)` | 同上，支持 converter 类型转换 | 原 target 实例 | 同上；converter 可处理非 null 值 |
| `copy(origin, Class<T>)` | 创建/重建目标实例 + setter 填充/规范构造器 | 新实例 | Bean 目标：null 不覆盖；Record 目标：缺失组件传 null |
| `copy(origin, Class<T>, registry)` | 同上，支持 converter | 新实例 | 同上；重建路径 converter 可处理 null |

四个入口共享同一个 `CopyKey(originClass, targetClass)` 缓存：Registry 不入缓存键，converter 效果由执行期 registry 参数动态驱动，同一缓存条目服务「有 registry」与「无 registry」两种调用场景。

### 0.3 公共约定

1. `origin`、`target`、`targetClass` 任一为 null → 抛 `NullPointerException`（消息含参数名），不发生任何复制。
2. 就地写以目标 setter 列表驱动配对；重建以目标 Record 组件列表驱动配对。
3. **严格匹配语义**（registry 为 null 或空）：类型匹配为严格 `equals`——不做拆装箱、不做隐式转换；不匹配的属性就地写跳过、重建传 null。
4. **converter 路径语义**（registry 非空）：宽松配对——getter 存在且两侧索引有效就收入执行计划；执行期按 `(getterReturnType, targetType)` 两维键查表。converter 可覆盖严格匹配、可救回类型 mismatch。
5. converter 只有 `(fromType, toType)` 两维匹配键，无 fieldName 维度；同 Registry 内同 key 后者覆盖前者。多场景靠不同 Registry 实例隔离。
6. `ConverterRegistry` 是 Builder 模式容器：`register(Converter)` 原地 put 返回 `this` 支持链式调用；`registerAll(List)` 逐个注册；`empty()` 返回不可变空单例，其上调用 `register` 抛 `UnsupportedOperationException`。
7. 就地写路径 getter 返回 null 时跳过 converter（保持「null 不覆盖」契约）；重建路径 getter 返回 null 时 converter 仍会被调用（支持 null → 默认值填充）。
8. converter 返回 null 时就地写跳过 setter；converter 内部抛出的异常原样传播。
9. getter 识别：`public` 非 `static` 无参，`getXxx`（长度>3）或 `isXxx`（长度>2 且返回 `boolean` 或 `Boolean`；`AtomicBoolean` 不计）。字段配对按「裸字段名 → `isXxx` → `getXxx`」查找，`is` 优先、`get` 兜底；同一属性两种 getter 并存时 `is` 胜出。
10. setter 识别：`public` 非 `static`，`setXxx`（长度>3）且恰好一个参数。
11. 同名方法冲突保留**首个声明**（子类优先），不抛异常；`static` 方法与 `Object` 声明方法不参与配对。
12. 重建入口按 `Class.getRecordComponents()` 顺序调用规范构造器，不受额外大参数构造器干扰。
13. 复制是浅拷贝：只搬运 getter 返回值引用。
14. `copy(origin, Class<T>)` 对 Bean 目标返回**全新实例**；来源 null 不覆盖，新实例未被覆盖的属性保持默认值。
15. Bean 目标必须存在无参构造器，可见性不限；缺少无参构造器时 `copy` 抛 `IllegalArgumentException`。
16. `copyInto` 传入 Record 实例时抛 `IllegalArgumentException`（消息含 "Record" 并引导改用 `copy(origin, Xxx.class)`），Registry 不改变该拦截。

### 0.4 夹具清单（包 `com.github.archtiger.bytebean.extensions.fixtures.entity`）

| 夹具 | 形态 | 用途 |
| :--- | :--- | :--- |
| `SourceBeanEntity` | bean：name(String)/age(Integer)/enabled(Boolean) | 就地写 / 创建入口的 bean 来源 |
| `TargetBeanEntity` | bean：name/age/enabled/note，无参构造器 | 就地写 / 创建入口的 bean 目标 |
| `SourceRecordEntity` | record(name, age, enabled, extra) | record 来源 |
| `RecordTargetEntity` | record(name, age, city) | record 目标 |
| `BooleanBeanSourceEntity` / `BooleanBeanTargetEntity` | bean：boolean 原始类型 isEnabled/setEnabled、isActive/setName | is-getter 配对 |
| `MismatchValueSourceEntity`(String name/String value) / `MismatchValueTargetEntity`(String name/Integer value) | 类型不匹配夹具 | 严格匹配 / converter 救回 |
| `MismatchRecordTargetEntity` | record(String name, Integer value) | bean→record 类型不匹配 |
| `ComplexTypeSourceEntity` / `ComplexTypeTargetEntity` | bean：List<String> tags、Map<String,String> metadata | 浅拷贝 |
| `BaseIdEntity`(id, Object data) / `ExtendedNameEntity extends BaseIdEntity`(name，协变 String getData) | 继承链夹具 | 继承配对 / 协变遮蔽 |
| `CovariantDataTargetEntity` | bean：setData(String) | 协变返回值目标 |
| `IdNameTargetEntity` | bean：id(Integer)/name(String) | 继承链就地写目标 |
| `NoSetterTargetEntity` | bean：仅 getTitle()，恒为 "keep" | 无 setter 目标 |
| `StaticAccessorSourceEntity` | bean：仅 public static getName/setName | static 排除 |
| `WrapperIsGetterSourceEntity` | bean：Boolean isEnabled() + getName() | 包装 is-getter 识别（FT-030） |
| `GetOnlyBooleanSourceEntity` | bean：boolean getActive() | get 前缀兜底（FT-031） |
| `DualBooleanGetterSourceEntity` | bean：boolean isActive() 与 boolean getActive() 并存且返回值不同 | is 优先（EB-038） |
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
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `SourceBeanEntity{name="alice", age=null, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false, note="keep"}` |
| 输入 | origin、target 两个实例 |
| 操作步骤 | `TargetBeanEntity copied = BeanCopier.copyInto(origin, target)` |
| 预期结果 | `copied == target`；name="alice"；age=18（来源 null 不覆盖）；enabled=true；note="keep"（来源无此属性） |
| 副作用 | target 被就地修改 |
| 依据 | 设计规范 §3.2、§3.3 |
| 优先级 | P0 |

### FT-002：bean→bean 来源全 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `SourceBeanEntity` 三属性全 null；`TargetBeanEntity{name="keep-name", age=20, enabled=true, note="keep-note"}` |
| 输入 | origin、target 两个实例 |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="keep-name"；age=20；enabled=true；note="keep-note" |
| 副作用 | target 各属性保持原值 |
| 依据 | 设计规范 §3.3「来源值 null 不覆盖」 |
| 优先级 | P0 |

### FT-003：bean→bean 原始类型 boolean 的 is-getter 配对

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `BooleanBeanSourceEntity{name="alice", enabled=true, active=false}`；`BooleanBeanTargetEntity{name="old", enabled=false, active=true}` |
| 输入 | origin、target 两个实例 |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="alice"；`isEnabled()==true`；`isActive()==false` |
| 副作用 | target 被就地修改 |
| 依据 | 设计规范 §5.1、§5.2 |
| 优先级 | P0 |

### FT-004：bean→bean 类型不匹配属性跳过

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="100"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | origin、target 两个实例 |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="alice"；value=50（String→Integer 严格不匹配，跳过） |
| 副作用 | value 保持原值，其余匹配属性被覆盖 |
| 依据 | 设计规范 §5.3 |
| 优先级 | P0 |

### FT-005：bean→bean 引用类型浅拷贝

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `ComplexTypeSourceEntity{name="alice", tags=List.of("tag1","tag2"), metadata=Map.of("key1","value1")}`；`ComplexTypeTargetEntity` 全有旧值 |
| 输入 | origin、target 两个实例 |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；`assertSame(tags, copied.getTags())`；`assertSame(metadata, copied.getMetadata())` |
| 副作用 | target 的 tags/metadata 引用被替换为来源引用，不克隆 |
| 依据 | 设计规范 §10「浅拷贝」 |
| 优先级 | P1 |

### FT-006：bean→bean 继承链 getter/setter 参与配对

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `ExtendedNameEntity{id=7, name="child-name"}`（id 由父类 getter 提供）；`IdNameTargetEntity{id=0, name="old"}` |
| 输入 | origin、target 两个实例 |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；id=7；name="child-name" |
| 副作用 | target 被就地修改 |
| 依据 | 设计规范 §5.1「继承链上的 getter/setter 均参与」 |
| 优先级 | P1 |

### FT-007：record→bean 常规复制

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `SourceRecordEntity("bob", null, true, "ignored")`；`TargetBeanEntity{name="old", age=20, enabled=false, note="keep"}` |
| 输入 | record 来源、bean 目标 |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="bob"；age=20（null 不覆盖）；enabled=true；note="keep"（extra 无对应 setter） |
| 副作用 | target 被就地修改 |
| 依据 | 设计规范 §3.2 |
| 优先级 | P0 |

### FT-008：record→bean 无匹配 setter 组件不生效

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `SourceRecordEntity("bob", 30, true, "ignored")`；`NoSetterTargetEntity{title="keep"}` |
| 输入 | record 来源、无 setter 的 bean 目标 |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；`getTitle()=="keep"` |
| 副作用 | target 保持不变 |
| 依据 | 设计规范 §3.2「属性准入由目标决定」 |
| 优先级 | P1 |

### FT-009：bean→record 常规重建

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 前置条件 | `SourceBeanEntity{name="new", age=25, enabled=true}`；已有 `RecordTargetEntity("old", 30, "sh")` 实例仅用于引用比对 |
| 输入 | bean 来源、`RecordTargetEntity.class` |
| 操作步骤 | `RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class)` |
| 预期结果 | `assertNotSame(previous, copied)`；name="new"；age=25；city=null（来源缺失组件） |
| 副作用 | 不修改 origin；不修改已有实例 |
| 依据 | 设计规范 §3.2、§6 |
| 优先级 | P0 |

### FT-010：bean→record 来源值为 null 的组件传 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 前置条件 | `SourceBeanEntity` 三属性全 null |
| 输入 | bean 来源、`RecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, RecordTargetEntity.class)` |
| 预期结果 | 返回新实例；name=null；age=null；city=null（重建场景不做部分字段合并） |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §3.2「缺失属性语义」 |
| 优先级 | P0 |

### FT-011：bean→record 类型不匹配组件传 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="100"}`（`String getValue()`） |
| 输入 | bean 来源、`MismatchRecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, MismatchRecordTargetEntity.class)` |
| 预期结果 | 返回新实例；name="alice"；value=null（String→Integer 严格不匹配） |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §5.3、§6 |
| 优先级 | P1 |

### FT-012：record→record 常规重建

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_RECORD） |
| 前置条件 | `SourceRecordEntity("alice", 25, true, "x")`；已有 `RecordTargetEntity("old", 40, "bj")` 仅用于引用比对 |
| 输入 | record 来源、`RecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, RecordTargetEntity.class)` |
| 预期结果 | 返回新实例；name="alice"；age=25；city=null |
| 副作用 | 不修改 origin；不修改已有实例 |
| 依据 | 设计规范 §3.2、§6 |
| 优先级 | P0 |

### FT-013：同类型对重复调用行为一致（缓存路径）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对连续调用 3 次，每次 `name="round-<n>"`、`age=null`、`enabled=true` |
| 输入 | 每轮新 origin 与 target，target 初始 name="old"、age=18 |
| 操作步骤 | 每轮调用 `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 三次均返回各自原 target；name 分别为 round-0/round-1/round-2；age=18；enabled=true |
| 副作用 | 各轮 target 被就地修改 |
| 依据 | 设计规范 §7 |
| 优先级 | P1 |

### FT-014：创建入口 bean→bean 新建实例并填充

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_BEAN） |
| 前置条件 | `SourceBeanEntity{name="alice", age=null, enabled=true}`；已有 `TargetBeanEntity` 实例仅用于引用比对 |
| 输入 | bean 来源、`TargetBeanEntity.class` |
| 操作步骤 | `TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class)` |
| 预期结果 | 返回非 null 新实例；`assertNotSame(previous, copied)`；name="alice"；age=null；enabled=true；note=null；origin.name 仍为 "alice" |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §3.1、§3.2 |
| 优先级 | P0 |

### FT-015：创建入口 record→bean 新建实例并填充

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_BEAN） |
| 前置条件 | `SourceRecordEntity("bob", null, true, "ignored")`；已有 `TargetBeanEntity` 实例仅用于引用比对 |
| 输入 | record 来源、`TargetBeanEntity.class` |
| 操作步骤 | `TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class)` |
| 预期结果 | 返回新实例；name="bob"；age=null；enabled=true；note=null（extra 无对应 setter） |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §3.1、§3.2 |
| 优先级 | P0 |

### FT-016：Record 重建重复调用返回不同新实例（缓存命中）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（Record 重建 + 计划缓存） |
| 前置条件 | 同一 `(SourceRecordEntity, RecordTargetEntity)` 类型对连续调用 2 次，来源内容均为 `("alice", 25, true, "x")` |
| 输入 | 两次新建的来源实例、`RecordTargetEntity.class` |
| 操作步骤 | 两次调用 `BeanCopier.copy(origin, RecordTargetEntity.class)` |
| 预期结果 | 两次均返回非 null 新实例；两结果 `assertNotSame`；两者 name="alice"、age=25、city=null |
| 副作用 | 不修改来源实例 |
| 依据 | 设计规范 §4、§7 |
| 优先级 | P1 |

### FT-017：缓存按键隔离，不同来源类型对不串计划

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto`（计划缓存键 `CopyKey(originClass, targetClass)`） |
| 前置条件 | 同一目标类 `TargetBeanEntity`；来源分别为 `SourceBeanEntity{name="bean"}` 与 `SourceRecordEntity("record", 20, true, "extra")`；两个 target 的 note 分别设为 "keep-bean"/"keep-record" |
| 输入 | 两组 (origin, target) |
| 操作步骤 | 先 `copyInto(beanOrigin, beanTarget)`，再 `copyInto(recordOrigin, recordTarget)` |
| 预期结果 | beanTarget：name="bean"、age=null、note="keep-bean"；recordTarget：name="record"、age=20、enabled=true、note="keep-record"；互不影响 |
| 副作用 | 两个 target 各自被就地修改 |
| 依据 | 设计规范 §4、§7 |
| 优先级 | P1 |

### FT-018：bean→bean 就地写，类型 mismatch converter 救回（String→Integer）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | origin、target、`ConverterRegistry` 注册 `String→Integer` 为 `Integer::parseInt` |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；name="alice"；value=42 |
| 副作用 | target 被就地修改 |
| 依据 | Converter设计规范 §3.1、§4.1 |
| 优先级 | P0 |

### FT-019：bean→bean 就地写，严格匹配被 converter 覆盖

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `SourceBeanEntity{name="alice", age=150, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` |
| 输入 | 注册 `String→String` 为 `s -> s.toUpperCase()`、`Integer→Integer` 为 `v -> v > 100 ? 0 : v` |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；name="ALICE"（严格匹配字段被 converter 覆盖）；age=0（超过 100 被截断）；enabled=true（无 converter 的严格匹配字段正常复制） |
| 副作用 | target 被就地修改 |
| 依据 | Converter设计规范 §3.1 |
| 优先级 | P1 |

### FT-020：bean→record 重建，类型 mismatch converter 救回

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） |
| 前置条件 | `MismatchValueSourceEntity{name="bob", value="99"}` |
| 输入 | 注册 `String→Integer` 为 `Integer::parseInt`；`MismatchRecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, MismatchRecordTargetEntity.class, registry)` |
| 预期结果 | 返回新实例；name="bob"；value=99 |
| 副作用 | 不修改 origin |
| 依据 | Converter设计规范 §4.2 |
| 优先级 | P0 |

### FT-021：bean→record 重建，getter 返回 null 被 converter 处理

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） |
| 前置条件 | `SourceBeanEntity{name=null, age=30}` |
| 输入 | 注册 `String→String` 为 `s -> s == null ? "" : s`；`RecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, RecordTargetEntity.class, registry)` |
| 预期结果 | 返回新实例；name=""；age=30；city=null（来源缺失组件，无 converter 可救） |
| 副作用 | 不修改 origin |
| 依据 | Converter设计规范 §4.2「重建路径的 null 处理差异」 |
| 优先级 | P1 |

### FT-022：bean→bean 创建入口（Class 参数）带 registry

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_BEAN） |
| 前置条件 | `SourceBeanEntity{name=" alice ", age=150, enabled=true}`；已有 `TargetBeanEntity` 实例仅用于引用比对 |
| 输入 | 注册 `String→String` 为 `String::trim`、`Integer→Integer` 为 `v -> v > 100 ? 0 : v`；`TargetBeanEntity.class` |
| 操作步骤 | `TargetBeanEntity copied = BeanCopier.copy(origin, TargetBeanEntity.class, registry)` |
| 预期结果 | 返回新实例；`assertNotSame(previous, copied)`；name="alice"（trim 生效）；age=0（截断生效）；enabled=true；note=null |
| 副作用 | 不修改 origin |
| 依据 | Converter设计规范 §5.2、§5.3 |
| 优先级 | P0 |

### FT-023：registry 为空（ConverterRegistry.empty()）退化为严格匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | `ConverterRegistry.empty()` |
| 操作步骤 | `BeanCopier.copyInto(origin, target, ConverterRegistry.empty())` |
| 预期结果 | 返回原 target；name="alice"；value=50（无 converter，mismatch 跳过）；行为等价于无 registry 入口 |
| 副作用 | value 保持原值 |
| 依据 | Converter设计规范 §2.2、§5.2 |
| 优先级 | P0 |

### FT-024：registry 为 null 退化为严格匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` 与 `BeanCopier.copy(origin, Class<T>, registry)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | 两个重载入口均传入 `null` registry |
| 操作步骤 | ① `copyInto(origin, target, null)`；② `copy(origin, TargetBeanEntity.class, null)` |
| 预期结果 | ① 返回原 target，name="alice"、value=50；② 返回新实例，name="alice"、age=null、enabled=null、note=null；均不抛 NPE |
| 副作用 | ① target 的匹配字段被覆盖、mismatch 字段保持；② 不修改 origin |
| 依据 | Converter设计规范 §5.2 |
| 优先级 | P0 |

### FT-025：Registry 链式注册多个 converter 均生效

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` 与 `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `SourceBeanEntity{name=" alice ", age=150, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` |
| 输入 | `registry.register(c1).register(c2)`，c1 为 `String→String` 做 trim，c2 为 `Integer→Integer` 做 `v -> v > 100 ? 0 : v` |
| 操作步骤 | 用该 registry 执行 `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；name="alice"（c1 生效）；age=0（c2 生效）；enabled=true |
| 副作用 | target 被就地修改 |
| 依据 | Converter设计规范 §2.2、§3.2 |
| 优先级 | P1 |

### FT-026：Registry 同 key 后者覆盖前者（幂等）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` 与 `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="100"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | 先注册 c1：`String→Integer` 为 `v -> Integer.parseInt(v) + 1`，再注册同 key 的 c2：`Integer::parseInt` |
| 操作步骤 | 用该 registry 执行 `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；value=100（c2 覆盖 c1，不是 101）；name="alice" |
| 副作用 | target 被就地修改 |
| 依据 | Converter设计规范 §2.2、§3.2 |
| 优先级 | P1 |

### FT-027：同一类型对，先无 registry 再有 registry 调用，共享缓存条目

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier` 缓存与 converter 执行期参数 |
| 前置条件 | 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对；三轮来源 name 分别为 "first"/"second"/"third"，age 分别为 1/2/3 |
| 输入 | 三轮调用中，仅第二轮传入注册了 `String→String`（`toUpperCase`）的 registry |
| 操作步骤 | ① 无 registry 调用；② 有 registry 调用；③ 再无 registry 调用 |
| 预期结果 | ① name="first"；② name="SECOND"；③ name="third"；三轮均返回各自原 target，不抛异常 |
| 副作用 | 三个 target 各自被就地修改 |
| 依据 | Converter设计规范 §1.2、§5.3 |
| 优先级 | P0 |

### FT-028：就地写路径 getter 返回 null + converter 存在，跳过 converter

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `SourceBeanEntity{name=null, age=25, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` |
| 输入 | 注册 `String→String` 为 `s -> s == null ? "" : s` |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；name="old"（null 时跳过 converter，不覆盖）；age=25；enabled=true |
| 副作用 | target 的 name 保持原值，其余匹配字段被覆盖 |
| 依据 | Converter设计规范 §4.1、§8 |
| 优先级 | P1 |

### FT-029：record→record 重建 + converter 路径

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（RECORD_TO_RECORD） |
| 前置条件 | `SourceRecordEntity(" alice ", 42, true, "extra")` |
| 输入 | 注册 `String→String` 为 `String::trim`；`RecordTargetEntity.class` |
| 操作步骤 | `RecordTargetEntity copied = BeanCopier.copy(origin, RecordTargetEntity.class, registry)` |
| 预期结果 | 返回新实例；`assertNotSame(origin, copied)`；name="alice"（trim 生效）；age=42；city=null（来源缺失组件） |
| 副作用 | 不修改 origin |
| 依据 | Converter设计规范 §4.2、§5.3 |
| 优先级 | P2 |

### FT-030：Boolean 包装类型的 isXxx 计入 getter 并参与配对

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `WrapperIsGetterSourceEntity{name="alice", enabled=true}`；`TargetBeanEntity{enabled=false}` |
| 输入 | origin、target |
| 操作步骤 | `TargetBeanEntity copied = BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="alice"；enabled=true（`Boolean isEnabled()` 被识别为 getter） |
| 副作用 | target 被就地修改 |
| 依据 | 设计规范 §5.1、§5.2 |
| 优先级 | P0 |

### FT-031：来源仅 getXxx 前缀的 boolean getter 按 get 兜底配对

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `GetOnlyBooleanSourceEntity{active=true}`；`BooleanBeanTargetEntity{name="keep", active=false}` |
| 输入 | origin、target |
| 操作步骤 | `BooleanBeanTargetEntity copied = BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="keep"（来源无 name）；active=true（`getActive()` 兜底命中） |
| 副作用 | target 被就地修改 |
| 依据 | 设计规范 §5.2 |
| 优先级 | P0 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：copyInto 传入 null origin

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 空与缺失 |
| 触发条件 | origin 为 null |
| 前置条件 | `TargetBeanEntity{name="old"}` |
| 输入 | origin=null、target 实例 |
| 操作步骤 | `BeanCopier.copyInto(null, target)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "origin" |
| 拦截层级 | 入口参数校验抛异常，不进入复制 |
| 副作用 | target.name 仍为 "old" |
| 依据 | 设计规范 §3.3 |
| 优先级 | P0 |

### EB-002：copyInto 传入 null target

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 空与缺失 |
| 触发条件 | target 为 null |
| 前置条件 | `SourceBeanEntity{name="alice"}` |
| 输入 | origin 实例、target=null |
| 操作步骤 | `BeanCopier.copyInto(origin, null)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "target" |
| 拦截层级 | 入口参数校验抛异常 |
| 副作用 | origin 保持不变 |
| 依据 | 设计规范 §3.3 |
| 优先级 | P0 |

### EB-003：来源无 public getter

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 空与缺失 |
| 触发条件 | 来源类仅有私有字段，无 public getter |
| 前置条件 | `GetterlessSourceEntity`；`TargetBeanEntity{name="keep"}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="keep" |
| 拦截层级 | 配对阶段无可用 getter，安全跳过全部属性 |
| 副作用 | target 保持不变 |
| 依据 | 设计规范 §5.1 |
| 优先级 | P1 |

### EB-004：目标无 setter

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 空与缺失 |
| 触发条件 | 目标类无任何符合识别规则的 setter |
| 前置条件 | `SourceBeanEntity{name="alice"}`；`NoSetterTargetEntity{title="keep"}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；`getTitle()=="keep"` |
| 拦截层级 | 配对阶段目标 setter 列表为空，安全跳过 |
| 副作用 | target 保持不变 |
| 依据 | 设计规范 §3.2、§5.1 |
| 优先级 | P1 |

### EB-005：重建时 primitive 组件收到 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 边界维度 | 类型 / 极端值 |
| 触发条件 | 目标 record 存在 primitive 组件，来源无匹配 getter |
| 前置条件 | `GetterlessSourceEntity`；`PrimitiveRecordTargetEntity(int value)` |
| 输入 | origin、`PrimitiveRecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class)` |
| 预期结果 | 抛 `NullPointerException` |
| 拦截层级 | 组件传 null 后拆箱失败 |
| 副作用 | 不产生目标实例 |
| 依据 | 设计规范 §6、§3.2；例外登记 3 |
| 优先级 | P1 |

### EB-006：来源与目标完全无交集

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 边界维度 | 名称冲突 / 缺失 |
| 触发条件 | 来源组件名与目标组件名无任何交集 |
| 前置条件 | `UnmatchedSourceEntity{label="only-label"}` |
| 输入 | origin、`RecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, RecordTargetEntity.class)` |
| 预期结果 | 返回新实例；name=null；age=null；city=null |
| 拦截层级 | 各组件均无匹配 getter，按缺失组件传 null |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §3.2、§6 |
| 优先级 | P1 |

### EB-007：getter 同名重载消歧

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 名称冲突 |
| 触发条件 | 来源同时存在 `getAge()` 与 `getAge(Integer)` |
| 前置条件 | `OverloadedGetterSourceEntity{age=33}`；`TargetBeanEntity{age=1}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；age=33；不抛异常 |
| 拦截层级 | 识别阶段仅收录无参 getter，排除重载方法 |
| 副作用 | target.age 被覆盖 |
| 依据 | 设计规范 §5.1「重载消歧」 |
| 优先级 | P0 |

### EB-008：setter 同名重载消歧

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 名称冲突 |
| 触发条件 | 目标同时存在 `setName(String)` 与 `setName(String,String)` |
| 前置条件 | `SourceBeanEntity{name="alice"}`；`OverloadedSetterTargetEntity{name="old"}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="alice"；不抛异常 |
| 拦截层级 | 识别阶段仅收录单参 setter，排除多参重载 |
| 副作用 | target.name 被覆盖 |
| 依据 | 设计规范 §5.1「重载消歧」 |
| 优先级 | P0 |

### EB-009（已废弃）：Boolean 包装类型的 isXxx 不算 getter

> 已废弃：`isXxx` 返回 `Boolean` 现计入 getter，本用例预期不再成立；成功路径由 FT-030 承接，原记录保留供追溯。

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 类型 |
| 触发条件 | 来源仅有 `Boolean isEnabled()` |
| 前置条件 | `WrapperIsGetterSourceEntity{name="alice", enabled=true}`；`TargetBeanEntity{enabled=false}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="alice"；enabled=false（包装 is 未被识别） |
| 拦截层级 | getter 识别阶段排除包装类型 is 方法 |
| 副作用 | target.enabled 保持原值 |
| 依据 | 设计规范 §5.2 |
| 优先级 | P1 |

### EB-010：父子协变返回值同名 getter

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 名称冲突 / 继承 |
| 触发条件 | 父类声明 `Object getData()`，子类覆写为 `String getData()` |
| 前置条件 | `ExtendedNameEntity{data="child-data"}`；`CovariantDataTargetEntity{data="old"}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；data="child-data"（子类声明优先） |
| 拦截层级 | 同名方法保留首个声明，排除父类/桥接声明 |
| 副作用 | target.data 被覆盖 |
| 依据 | 设计规范 §5.1 |
| 优先级 | P0 |

### EB-011：static getter/setter 不参与配对

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 权限 |
| 触发条件 | 来源仅有 public static getName/setName |
| 前置条件 | `StaticAccessorSourceEntity`；`TargetBeanEntity{name="old"}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；name="old" |
| 拦截层级 | getter 识别阶段排除 static 方法 |
| 副作用 | target 保持不变 |
| 依据 | 设计规范 §5.1 |
| 优先级 | P1 |

### EB-012：Record 存在额外大参数构造器

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 边界维度 | 状态 / 构造路径 |
| 触发条件 | 目标 record 除规范构造器外还有 public 双参构造器 |
| 前置条件 | `SourceBeanEntity{name="canonical"}`；`WideCtorRecordTargetEntity` |
| 输入 | origin、`WideCtorRecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, WideCtorRecordTargetEntity.class)` |
| 预期结果 | 返回新实例；name="canonical"；不因额外构造器报错或走错构造路径 |
| 拦截层级 | 按组件类型序列选取规范构造器 |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §6 |
| 优先级 | P0 |

### EB-013：primitive 组件精确匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 边界维度 | 类型 |
| 触发条件 | 来源 getter 返回类型与目标 primitive 组件类型完全一致 |
| 前置条件 | `IntValueSourceEntity{value=42}`；`PrimitiveRecordTargetEntity(int value)` |
| 输入 | origin、`PrimitiveRecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class)` |
| 预期结果 | 返回新实例；value=42 |
| 拦截层级 | 严格匹配通过，正常重建 |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §5.3、§6 |
| 优先级 | P1 |

### EB-014：copyInto 传入 Record 实例

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 类型 |
| 触发条件 | target 是 Record 实例 |
| 前置条件 | `SourceBeanEntity{name="alice"}`；`RecordTargetEntity("old", 30, "sh")` |
| 输入 | origin、record 实例作为 target |
| 操作步骤 | `BeanCopier.copyInto(origin, recordInstance)` |
| 预期结果 | 抛 `IllegalArgumentException`，消息含 "Record" 且含 `copy(origin, RecordTargetEntity.class)` |
| 拦截层级 | 入口校验抛异常，不进入复制 |
| 副作用 | record 实例不可变，保持不变 |
| 依据 | 设计规范 §3.1、§3.3 |
| 优先级 | P0 |

### EB-015：copy 传入 null targetClass

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 边界维度 | 空与缺失 |
| 触发条件 | targetClass 为 null |
| 前置条件 | `SourceBeanEntity{name="alice"}` |
| 输入 | origin 实例、targetClass=null |
| 操作步骤 | `BeanCopier.copy(origin, (Class<TargetBeanEntity>) null)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "targetClass" |
| 拦截层级 | 入口参数校验抛异常 |
| 副作用 | origin 保持不变 |
| 依据 | 设计规范 §3.3 |
| 优先级 | P0 |

### EB-016：copy 传入 null origin

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 边界维度 | 空与缺失 |
| 触发条件 | origin 为 null |
| 前置条件 | `TargetBeanEntity.class` |
| 输入 | origin=null、targetClass 实例 |
| 操作步骤 | `BeanCopier.copy(null, TargetBeanEntity.class)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "origin" |
| 拦截层级 | 入口参数校验抛异常 |
| 副作用 | 不产生目标实例 |
| 依据 | 设计规范 §3.3 |
| 优先级 | P0 |

### EB-018：Bean 目标仅有 public 有参构造器

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 边界维度 | 类型 / 构造条件 |
| 触发条件 | Bean 目标没有无参构造器，仅有 public 单参构造器 |
| 前置条件 | `SourceBeanEntity`；`PublicArgsOnlyBeanEntity` |
| 输入 | origin、`PublicArgsOnlyBeanEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, PublicArgsOnlyBeanEntity.class)` |
| 预期结果 | 抛 `IllegalArgumentException`，消息含 "no-arg constructor" |
| 拦截层级 | 目标实例创建前校验失败 |
| 副作用 | 不产生目标实例；不修改 origin |
| 依据 | 设计规范 §3.3；例外登记 4 |
| 优先级 | P0 |

### EB-019：abstract 类目标

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 边界维度 | 类型 |
| 触发条件 | 目标是 abstract 类 |
| 前置条件 | `SourceBeanEntity`；`AbstractBeanTargetEntity` |
| 输入 | origin、`AbstractBeanTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, AbstractBeanTargetEntity.class)` |
| 预期结果 | 抛 `IllegalArgumentException` |
| 拦截层级 | 目标实例化失败时抛异常，不静默降级 |
| 副作用 | 不产生目标实例 |
| 依据 | 设计规范 §3.3、§10 Fail Fast |
| 优先级 | P1 |

### EB-020：interface 目标

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 边界维度 | 类型 |
| 触发条件 | 目标是 interface，仅有 setter 声明 |
| 前置条件 | `SourceBeanEntity`；`SetterInterfaceTarget` |
| 输入 | origin、`SetterInterfaceTarget.class` |
| 操作步骤 | `BeanCopier.copy(origin, SetterInterfaceTarget.class)` |
| 预期结果 | 抛 `IllegalArgumentException` |
| 拦截层级 | 目标实例化失败时抛异常 |
| 副作用 | 不产生目标实例 |
| 依据 | 设计规范 §3.3、§10 Fail Fast |
| 优先级 | P1 |

### EB-021：enum 目标

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 边界维度 | 类型 |
| 触发条件 | 目标是 enum |
| 前置条件 | `SourceBeanEntity`；`EnumBeanTargetEntity` |
| 输入 | origin、`EnumBeanTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, EnumBeanTargetEntity.class)` |
| 预期结果 | 抛 `IllegalArgumentException` |
| 拦截层级 | 目标实例化失败时抛异常 |
| 副作用 | 不产生目标实例 |
| 依据 | 设计规范 §3.3、§10 Fail Fast |
| 优先级 | P1 |

### EB-022：包装 getter 与 primitive setter 严格不匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 类型 |
| 触发条件 | 来源 `Integer getValue()`，目标 `setValue(int)` |
| 前置条件 | `BoxedValueSourceEntity{value=7}`；`PrimitiveSetterTargetEntity{value=0}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；value=0（不做拆箱） |
| 拦截层级 | 配对阶段类型 `equals` 失败，跳过该属性 |
| 副作用 | target 保持不变 |
| 依据 | 设计规范 §5.3；Converter设计规范 §3.3 |
| 优先级 | P0 |

### EB-023：包装 getter 与 primitive Record 组件不匹配

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 边界维度 | 类型 |
| 触发条件 | 来源 `Integer getValue()`，目标组件类型为 `int` |
| 前置条件 | `BoxedValueSourceEntity{value=7}`；`PrimitiveRecordTargetEntity(int value)` |
| 输入 | origin、`PrimitiveRecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, PrimitiveRecordTargetEntity.class)` |
| 预期结果 | 抛 `NullPointerException` |
| 拦截层级 | 严格匹配失败后组件传 null，拆箱失败 |
| 副作用 | 不产生目标实例 |
| 依据 | 设计规范 §5.3、§6；例外登记 3 |
| 优先级 | P0 |

### EB-024：父子同名字段与同签名 getter

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 名称冲突 / 继承 |
| 触发条件 | 父子声明同名字段 data 与同签名 getData/setData |
| 前置条件 | `HiddenFieldChildEntity{data="child"}`；`CovariantDataTargetEntity{data="old"}` |
| 输入 | origin、target |
| 操作步骤 | `BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；data="child"（子类声明优先） |
| 拦截层级 | 同名方法保留首个声明 |
| 副作用 | target.data 被覆盖 |
| 依据 | 设计规范 §5.1 |
| 优先级 | P1 |

### EB-025：origin 与 target 为同一实例

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 状态 |
| 触发条件 | origin 与 target 引用相同 |
| 前置条件 | `SourceBeanEntity{name="alice", enabled=true}` |
| 输入 | origin=target=同一实例 |
| 操作步骤 | `BeanCopier.copyInto(origin, origin)` |
| 预期结果 | 返回同一实例；name="alice"；age=null；enabled=true |
| 拦截层级 | 就地写逐属性自赋值，不产生异常 |
| 副作用 | 实例各属性保持原值 |
| 依据 | 设计规范 §3.2、§10 浅拷贝 |
| 优先级 | P1 |

### EB-026：零组件 Record 目标重建

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 边界维度 | 空与缺失 |
| 触发条件 | 目标 record 无组件 |
| 前置条件 | `SourceBeanEntity{name="alice"}`；`EmptyRecordTargetEntity` |
| 输入 | origin、`EmptyRecordTargetEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, EmptyRecordTargetEntity.class)` |
| 预期结果 | 返回非 null 的新实例 |
| 拦截层级 | 零组件计划直接调用无参规范构造器 |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §6 |
| 优先级 | P2 |

### EB-027：Bean 目标仅有 private 无参构造器

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 边界维度 | 权限 |
| 触发条件 | Bean 目标唯一的无参构造器为 private |
| 前置条件 | `SourceBeanEntity{name="alice"}`；`PrivateNoArgCtorBeanEntity` |
| 输入 | origin、`PrivateNoArgCtorBeanEntity.class` |
| 操作步骤 | `BeanCopier.copy(origin, PrivateNoArgCtorBeanEntity.class)` |
| 预期结果 | 返回非 null 新实例；name="alice" |
| 拦截层级 | 无参构造器可见性不限，正常创建 |
| 副作用 | 不修改 origin |
| 依据 | 设计规范 §3.3；例外登记 4 |
| 优先级 | P0 |

### EB-028：registry 存在但无匹配 converter

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 边界维度 | 类型 / 缺失 |
| 触发条件 | registry 非空但未注册 `String→Integer` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | 注册 `String→String` 与 `Integer→Integer`，不注册 `String→Integer` |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；name="alice"；value=50 |
| 拦截层级 | 类型不匹配且查表未命中，跳过该属性 |
| 副作用 | value 保持原值 |
| 依据 | Converter设计规范 §3.1 |
| 优先级 | P1 |

### EB-029：converter 内部抛 RuntimeException

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 边界维度 | 异常路径 |
| 触发条件 | 注册的 `String→Integer` converter 内部抛 `IllegalStateException("boom")` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | 上述 converter 组成的 registry |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 抛 `IllegalStateException`，消息为 "boom" |
| 拦截层级 | converter 执行时异常原样传播，不包装、不吞掉 |
| 副作用 | 异常前已写入的属性不回滚；本用例仅断言异常 |
| 依据 | Converter设计规范 §4.1 |
| 优先级 | P1 |

### EB-030：converter 返回 null（就地写）

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 边界维度 | 空与缺失 |
| 触发条件 | 注册的 `String→Integer` converter 恒返回 null |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | 上述 converter 组成的 registry |
| 操作步骤 | `BeanCopier.copyInto(origin, target, registry)` |
| 预期结果 | 返回原 target；name="alice"；value=50 |
| 拦截层级 | converter 返回 null 时跳过 setter，目标保持原值 |
| 副作用 | value 保持原值 |
| 依据 | Converter设计规范 §4.1 |
| 优先级 | P1 |

### EB-031：copyInto + registry + Record 目标

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 边界维度 | 类型 |
| 触发条件 | target 为 Record 实例，且 registry 非空 |
| 前置条件 | `SourceRecordEntity("alice", 25, true, "extra")`；`RecordTargetEntity("old", 30, "bj")` |
| 输入 | 注册 `String→String` 的 registry、record 实例作为 target |
| 操作步骤 | `BeanCopier.copyInto(origin, recordTarget, registry)` |
| 预期结果 | 抛 `IllegalArgumentException`，消息含 "Record" 且含 `copy(origin` |
| 拦截层级 | 入口校验抛异常，Registry 不改变拦截 |
| 副作用 | record 实例不可变，保持不变 |
| 依据 | 设计规范 §3.1；Converter设计规范 §5.3 |
| 优先级 | P0 |

### EB-032：Registry.register(null)

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 边界维度 | 空与缺失 |
| 触发条件 | 注册 null converter |
| 前置条件 | 新建 `ConverterRegistry` |
| 输入 | converter=null |
| 操作步骤 | `new ConverterRegistry().register(null)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "converter must not be null" |
| 拦截层级 | 注册入口参数校验抛异常 |
| 副作用 | Registry 无变化 |
| 依据 | Converter设计规范 §2.2 |
| 优先级 | P1 |

### EB-033：Registry.registerAll(null)

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.registerAll(List<Converter>)` |
| 边界维度 | 空与缺失 |
| 触发条件 | converters 列表为 null |
| 前置条件 | 新建 `ConverterRegistry` |
| 输入 | converters=null |
| 操作步骤 | `new ConverterRegistry().registerAll(null)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "converters must not be null" |
| 拦截层级 | 批量注册入口参数校验抛异常 |
| 副作用 | Registry 无变化 |
| 依据 | Converter设计规范 §2.2 |
| 优先级 | P1 |

### EB-034：empty() 单例上调用 register

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 边界维度 | 状态 |
| 触发条件 | 在未开放的不可变空 Registry 上注册 |
| 前置条件 | `ConverterRegistry.empty()` 返回不可变空单例 |
| 输入 | `Converter.of(String.class, Integer.class, Integer::parseInt)` |
| 操作步骤 | `ConverterRegistry.empty().register(converter)` |
| 预期结果 | 抛 `UnsupportedOperationException` |
| 拦截层级 | 写入不可变容器时被拒绝；例外登记 5 |
| 副作用 | 空单例仍为空 |
| 依据 | Converter设计规范 §2.2；例外登记 5 |
| 优先级 | P2 |

### EB-035：Converter.of 参数 null 校验

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `Converter.of(Class, Class, Function)` |
| 边界维度 | 空与缺失 |
| 触发条件 | 三个参数分别传 null |
| 前置条件 | 无 |
| 输入 | ① `Converter.of(null, Integer.class, Integer::parseInt)`；② `Converter.of(String.class, null, Integer::parseInt)`；③ `Converter.of(String.class, Integer.class, null)` |
| 操作步骤 | 分别执行 ①②③ 三次调用 |
| 预期结果 | ① 抛 NPE，消息含 "fromType must not be null"；② 抛 NPE，消息含 "toType must not be null"；③ 抛 NPE，消息含 "fn must not be null" |
| 拦截层级 | 工厂方法参数校验抛异常 |
| 副作用 | 不产生 Converter 实例 |
| 依据 | Converter设计规范 §2.1 |
| 优先级 | P1 |

### EB-036：converter.getKey() 返回 null 或内部字段为 null

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 边界维度 | 空与缺失 |
| 触发条件 | 自定义 Converter 的 `getKey()` 返回 null、`ConverterKey(null, Integer.class)` 或 `ConverterKey(String.class, null)` |
| 前置条件 | 不通过 `Converter.of` 工厂构造三个 Converter 实例 |
| 输入 | ① getKey() 返回 null；② getKey() 返回 `new ConverterKey(null, Integer.class)`；③ getKey() 返回 `new ConverterKey(String.class, null)` |
| 操作步骤 | 分别用三个实例调用 `new ConverterRegistry().register(converter)` |
| 预期结果 | ① 抛 `IllegalArgumentException`，消息含 "converter.getKey() must return a non-null ConverterKey"；②③ 抛 `IllegalArgumentException`，消息含 "non-null fromType/toType" |
| 拦截层级 | 注册时 key 校验抛异常 |
| 副作用 | Registry 无变化 |
| 依据 | Converter设计规范 §2.1、§2.2 |
| 优先级 | P1 |

### EB-037：registerAll 列表含 null 元素

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `ConverterRegistry.registerAll(List<Converter>)` |
| 边界维度 | 空与缺失 |
| 触发条件 | 列表包含 null 元素 |
| 前置条件 | 新建 `ConverterRegistry` |
| 输入 | `Arrays.asList(Converter.of(String.class, Integer.class, Integer::parseInt), null)` |
| 操作步骤 | `new ConverterRegistry().registerAll(converters)` |
| 预期结果 | 抛 `NullPointerException`，消息含 "converter must not be null" |
| 拦截层级 | 批量注册逐个调用注册入口的 null 校验 |
| 副作用 | 列表中 null 之前的 converter 已注册，不回滚 |
| 依据 | Converter设计规范 §2.2 |
| 优先级 | P1 |

### EB-038：同一属性 isXxx 与 getXxx 并存时 is 优先

| 项 | 内容 |
| :--- | :--- |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 边界维度 | 名称冲突 |
| 触发条件 | 来源同时声明 `boolean isActive()` 与 `boolean getActive()`，返回值不同 |
| 前置条件 | `DualBooleanGetterSourceEntity{isActive()=true, getActive()=false}`；`BooleanBeanTargetEntity{active=false}` |
| 输入 | origin、target |
| 操作步骤 | `BooleanBeanTargetEntity copied = BeanCopier.copyInto(origin, target)` |
| 预期结果 | 返回原 target；active=true（`isActive()` 胜出，`getActive()` 被遮蔽） |
| 拦截层级 | 配对阶段按「裸字段名 → isXxx → getXxx」顺序取首个命中 |
| 副作用 | target.active 被覆盖为 is 返回值 |
| 依据 | 设计规范 §5.2 |
| 优先级 | P1 |

---

## 三、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `bytebean-extensions/src/test/java/.../extensions/copier/BeanCopierTest.java` | FT-001 ~ FT-029 |
| `bytebean-extensions/src/test/java/.../extensions/copier/BeanCopierBoundaryTest.java` | EB-001 ~ EB-037（EB-017 已废弃） |
| `bytebean-extensions/src/test/java/.../extensions/copier/scenario/BeanCopierConcurrencyScenarioTest.java` | DF-001 ~ DF-004（见 `BeanCopier场景测试用例.md`） |

例外登记（依据 `docs/测试规范.md` 第 10 节）：

1. `internal/model`（`CopyKey` / `CopyAction` / `CopyFunction`）、`internal/resolver`（`CopyResolver` 与四个模型解析器）、`internal/builder`（`CopyPlanBuilder`）、`Converter`、`ConverterRegistry`、`ConverterKey` 为纯辅助 / 实现细节类型，不设直接镜像测试，由 `BeanCopierTest` / `BeanCopierBoundaryTest` 间接覆盖；计划缓存由 FT-013、FT-016、FT-017、FT-027 覆盖。ConverterRegistry 的构造与校验由 FT-025、FT-026、EB-032 ~ EB-037 间接覆盖。`support/BeanNamingUtil` 与 `support/StrUtil` 拥有独立用例文档。
2. 并发场景（多线程共享同一缓存复制函数、Registry 执行期隔离、冷缓存竞争与 Record 并发重建）归领域功能测试（`DF`），用例见 `BeanCopier场景测试用例.md`，对应 `BeanCopierConcurrencyScenarioTest`；本文不重复 DF 用例正文。
3. EB-005、EB-023 的预期异常类型为 `NullPointerException`。
4. EB-018 断言无参构造器缺失时的拦截；EB-027 断言 private 无参构造器可创建；可见性不限，仅以对外契约判断结果。
5. EB-034 是 Registry 内部数据结构约束——调用方通常不会在 `empty()` 返回的不可变实例上 register，此用例登记供知晓行为，不建议作为正常使用方式。
6. Converter 规范已同步为「单 Map Builder / 两维 key / 统一缓存」，不再保留 fieldName 维度与「字段级 > 通用」优先级。

---

## 四、变更记录

| 编号 | 变更 | 原因 |
| :--- | :--- | :--- |
| EB-017 | 废弃 | 创建契约由"必须 public 无参构造器"放宽为"存在无参构造器，可见性不限"；原预期（抛 `IllegalArgumentException`）不再成立，成功路径由 EB-027 承接 |
| FT-018 ~ FT-027 | 新增 | Converter 功能测试覆盖 |
| EB-028 ~ EB-034 | 新增 | Converter 边界测试覆盖 |
| FT-028 | 新增 | 就地写路径 getter 返回 null + converter 存在 → 跳过 converter 的语义差异补测（与 FT-021 重建路径形成对照） |
| FT-029 | 新增 | record→record + converter 路径覆盖 |
| EB-035 ~ EB-037 | 新增 | Converter.of / ConverterRegistry.register / registerAll 的参数 null 校验分支补测 |
| EB-001 ~ EB-027 | 正文补全 | 原仅保留编号跳转且跳转行号越界；按对外行为契约补齐前置条件、输入、操作、预期、副作用、依据与优先级 |
| FT-019 / FT-022 / FT-025 / FT-029 | 预期具体化 | 原用例含"假设"夹具或不可判定预期，改为现有夹具上的具体输入输出 |
| 全文 | 字段与依据修正 | 逐条补齐被测对象 / 副作用 / 边界维度；依据改为设计文档章节，移除源码行号与内部调用顺序描述 |
| DF 例外登记 | 更新 | 并发用例已独立成文并由 `BeanCopierConcurrencyScenarioTest` 承载，原“暂未编写”登记失效 |
| EB-009 | 废弃 | `isXxx` 识别放宽到包装 `Boolean`，原“包装 is 不算 getter”预期不再成立；成功路径由 FT-030 承接 |
| FT-030 | 新增 | 包装 `Boolean` 的 is-getter 参与配对 |
| FT-031 | 新增 | 仅 `getXxx` 前缀的 boolean getter 按 `get` 兜底配对 |
| EB-038 | 新增 | 同一属性 `isXxx` 与 `getXxx` 并存时 `is` 优先 |
