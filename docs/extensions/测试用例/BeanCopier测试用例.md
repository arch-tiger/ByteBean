# BeanCopier 测试用例

> 本文档是 `BeanCopier` 完整功能测试（`FT-xxx`）与极端边界测试（`EB-xxx`）的用例来源，逐条映射 `BeanCopier业务测试分析文档.md` 的 BT 点。
> 镜像测试文件：`BeanCopierTest`（包 `com.github.archtiger.bytebean.extensions.copier`）承载 FT，`BeanCopierBoundaryTest` 承载 EB。
> 领域功能测试（并发场景）见 `BeanCopier场景测试用例.md`。

---

## 〇、公共约定

### 0.1 编号映射

| BT 编号 | 本文件用例 |
| :--- | :--- |
| BT-001 | FT-001 / FT-002 / FT-007 / EB-025 |
| BT-002 | FT-014 / FT-015 |
| BT-003 | FT-009 / FT-010 / FT-011 / FT-012 / EB-005 / EB-006 / EB-012 / EB-013 / EB-026 |
| BT-004 | EB-014 / EB-031 |
| BT-005 | EB-001 / EB-002 / EB-015 / EB-016 |
| BT-006 | EB-018 / EB-019 / EB-020 / EB-021 / EB-027 |
| BT-007 | FT-030 / FT-031 / EB-038 |
| BT-008 | FT-004 / EB-022 / EB-023 |
| BT-009 | FT-018 / FT-019 / FT-020 / FT-022 / FT-023 / FT-024 / FT-025 / FT-026 / EB-028 / EB-029 / EB-030 |
| BT-010 | FT-028 |
| BT-011 | FT-021 |
| BT-012 | FT-003 / EB-007 / EB-008 / EB-011 |
| BT-013 | FT-006 / EB-010 / EB-024 |
| BT-014 | FT-013 / FT-016 / FT-027 |
| BT-015 | FT-017 |
| BT-016 | 领域功能测试，见 `BeanCopier场景测试用例.md` DF-001 ~ DF-004 |
| BT-017 | FT-005 |

### 0.2 公共约定

1. `origin`、`target`、`targetClass` 任一为 null → 抛 `NullPointerException`（消息含参数名），不发生任何复制。
2. 就地写以目标 setter 列表驱动配对；重建以目标 Record 组件列表驱动配对。
3. **严格匹配语义**（registry 为 null 或空）：类型匹配为严格 `Class.equals`——不做拆装箱、不做隐式转换。
4. **Converter 路径语义**（registry 非空）：getter 存在且两侧索引有效就收入计划；执行期按 `(getterReturnType, targetType)` 查表。
5. 就地写路径 getter 返回 null 时跳过 converter 与 setter（保持「null 不覆盖」契约）；重建路径 getter 返回 null 时 converter 仍会被调用。
6. converter 返回 null 时就地写跳过 setter；converter 内部抛异常原样传播。
7. getter 识别：`public` 非 `static` 无参，`getXxx`（长度>3）或 `isXxx`（长度>2 且返回 `boolean` 或 `Boolean`；`AtomicBoolean` 不计）。查找顺序「裸字段名 → `isXxx` → `getXxx`」，`is` 优先。
8. setter 识别：`public` 非 `static`，`setXxx`（长度>3）且恰好一参。
9. 重载消歧：按方法名建 Map 前先按参数过滤；同键冲突保留首个声明（子类优先）。
10. 复制是浅拷贝：只搬运 getter 返回值引用。

### 0.3 夹具清单（包 `com.github.archtiger.bytebean.extensions.fixtures.entity`）

| 夹具 | 形态 | 用途 |
| :--- | :--- | :--- |
| `SourceBeanEntity` | bean：name(String)/age(Integer)/enabled(Boolean) | 就地写 / 创建入口的 bean 来源 |
| `TargetBeanEntity` | bean：name/age/enabled/note，无参构造器 | 就地写 / 创建入口的 bean 目标 |
| `SourceRecordEntity` | record(name, age, enabled, extra) | record 来源 |
| `RecordTargetEntity` | record(name, age, city) | record 目标 |
| `BooleanBeanSourceEntity` / `BooleanBeanTargetEntity` | bean：boolean 原始类型 isEnabled/setEnabled、isActive/setName | is-getter 配对 |
| `MismatchValueSourceEntity`(String name/String value) / `MismatchValueTargetEntity`(String name/Integer value) | 类型不匹配 | 严格匹配 / converter 救回 |
| `MismatchRecordTargetEntity` | record(String name, Integer value) | bean→record 类型不匹配 |
| `ComplexTypeSourceEntity` / `ComplexTypeTargetEntity` | bean：List<String> tags、Map<String,String> metadata | 浅拷贝 |
| `ExtendedNameEntity extends BaseIdEntity(id, Object data)`(name) | 继承链，协变 String getData | 继承配对 / 协变遮蔽 |
| `CovariantDataTargetEntity` | bean：setData(String) | 协变返回值目标 |
| `IdNameTargetEntity` | bean：id(Integer)/name(String) | 继承链就地写目标 |
| `NoSetterTargetEntity` | bean：仅 getTitle()，恒为 "keep" | 无 setter 目标 |
| `StaticAccessorSourceEntity` | bean：仅 public static getName/setName | static 排除 |
| `WrapperIsGetterSourceEntity` | bean：Boolean isEnabled() + getName() | 包装 is-getter 识别 |
| `GetOnlyBooleanSourceEntity` | bean：boolean getActive() | get 前缀兜底 |
| `DualBooleanGetterSourceEntity` | bean：boolean isActive() 与 boolean getActive() 并存且返回值不同 | is 优先 |
| `OverloadedGetterSourceEntity` | bean：getAge() 与 getAge(Integer) | 重载消歧 |
| `OverloadedSetterTargetEntity` | bean：setName(String) 与 setName(String,String) | 重载消歧 |
| `PrimitiveRecordTargetEntity` | record(int value) | 原始类型组件 |
| `WideCtorRecordTargetEntity` | record(String name) + public 额外双参构造器 | 规范构造器验证 |
| `GetterlessSourceEntity` | 无 public getter（仅私有 name） | 空来源视图 |
| `UnmatchedSourceEntity` | 仅 getLabel() | 来源与目标完全无交集 |
| `IntValueSourceEntity` | bean：int value | primitive 精确匹配 |
| `PrivateNoArgCtorBeanEntity` | public class，仅声明 private 无参构造器 | 可见性不限 |
| `PublicArgsOnlyBeanEntity` | public class，仅声明 public 单参构造器 | 缺无参构造器 |
| `AbstractBeanTargetEntity` | abstract class，public 无参构造器 | abstract 目标 |
| `SetterInterfaceTarget` | interface：void setName(String) | interface 目标 |
| `EnumBeanTargetEntity` | enum：setName(String) | enum 目标 |
| `BoxedValueSourceEntity` | bean：Integer getValue() | 包装 getter |
| `PrimitiveSetterTargetEntity` | bean：int value，setValue(int) | primitive setter |
| `HiddenFieldChildEntity extends HiddenFieldBaseEntity(data)` | 父子同名字段 data + 同签名 getData/setData | 父子同名遮蔽 |
| `EmptyRecordTargetEntity` | record() | 零组件 Record |

---

## 一、完整功能测试（FT-xxx）

### FT-001：bean→bean 常规就地写

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-001 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `SourceBeanEntity{name="alice", age=null, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false, note="keep"}` |
| 输入 | origin、target 两个实例 |
| 预期输出 | 返回原 target；name="alice"；age=18（来源 null 不覆盖）；enabled=true；note="keep"（来源无此属性） |
| 副作用 | target 被就地修改 |
| 优先级 | P0 |

### FT-002：bean→bean 来源全 null

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-001 极端边界 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `SourceBeanEntity` 三属性全 null；`TargetBeanEntity{name="keep-name", age=20, enabled=true, note="keep-note"}` |
| 输入 | origin、target 两个实例 |
| 预期输出 | 返回原 target；各属性保持原值 |
| 副作用 | target 保持不变 |
| 优先级 | P0 |

### FT-003：bean→bean 原始类型 boolean 的 is-getter 配对

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-012 + BT-007 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `BooleanBeanSourceEntity{name="alice", enabled=true, active=false}`；`BooleanBeanTargetEntity{name="old", enabled=false, active=true}` |
| 输入 | origin、target |
| 预期输出 | 返回原 target；name="alice"；`isEnabled()==true`；`isActive()==false` |
| 副作用 | target 被就地修改 |
| 优先级 | P0 |

### FT-004：bean→bean 类型不匹配属性跳过

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-008 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="100"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | origin、target |
| 预期输出 | 返回原 target；name="alice"；value=50（String→Integer 严格不匹配，跳过） |
| 副作用 | value 保持原值 |
| 优先级 | P0 |

### FT-005：bean→bean 引用类型浅拷贝

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-017 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `ComplexTypeSourceEntity{tags=List.of("tag1","tag2"), metadata=Map.of("k","v")}`；`ComplexTypeTargetEntity` 有旧值 |
| 输入 | origin、target |
| 预期输出 | `assertSame(origin.getTags(), copied.getTags())`；`assertSame(origin.getMetadata(), copied.getMetadata())` |
| 副作用 | target 的 tags/metadata 引用被替换为来源引用 |
| 优先级 | P1 |

### FT-006：bean→bean 继承链 getter/setter 参与配对

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-013 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `ExtendedNameEntity{id=7, name="child-name"}`（id 由父类提供）；`IdNameTargetEntity{id=0, name="old"}` |
| 输入 | origin、target |
| 预期输出 | 返回原 target；id=7；name="child-name" |
| 副作用 | target 被就地修改 |
| 优先级 | P1 |

### FT-007：record→bean 常规就地写

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-001（RECORD_TO_BEAN） |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `SourceRecordEntity("bob", null, true, "ignored")`；`TargetBeanEntity{name="old", age=20, enabled=false, note="keep"}` |
| 输入 | record 来源、bean 目标 |
| 预期输出 | 返回原 target；name="bob"；age=20（null 不覆盖）；enabled=true；note="keep"（extra 无对应 setter） |
| 副作用 | target 被就地修改 |
| 优先级 | P0 |

### FT-008：record→bean 目标无匹配 setter

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-001 常规分支 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `SourceRecordEntity("bob", 30, true, "ignored")`；`NoSetterTargetEntity{title="keep"}` |
| 输入 | record 来源、无 setter bean 目标 |
| 预期输出 | 返回原 target；`getTitle()=="keep"` |
| 副作用 | target 保持不变 |
| 优先级 | P1 |

### FT-009：bean→record 常规重建

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 前置条件 | `SourceBeanEntity{name="new", age=25, enabled=true}` |
| 输入 | bean 来源、`RecordTargetEntity.class` |
| 预期输出 | 返回新实例（与任何已有实例不同）；name="new"；age=25；city=null（来源缺失组件） |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### FT-010：bean→record 来源全 null

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 极端边界 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 前置条件 | `SourceBeanEntity` 三属性全 null |
| 输入 | bean 来源、`RecordTargetEntity.class` |
| 预期输出 | 返回新实例；name=null；age=null；city=null |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### FT-011：bean→record 类型不匹配组件传 null

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 常规分支 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="100"}` |
| 输入 | bean 来源、`MismatchRecordTargetEntity.class` |
| 预期输出 | 返回新实例；name="alice"；value=null（String→Integer 严格不匹配） |
| 副作用 | 不修改 origin |
| 优先级 | P1 |

### FT-012：record→record 常规重建

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003（RECORD_TO_RECORD） |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_RECORD） |
| 前置条件 | `SourceRecordEntity("alice", 25, true, "x")` |
| 输入 | record 来源、`RecordTargetEntity.class` |
| 预期输出 | 返回新实例；name="alice"；age=25；city=null |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### FT-013：同一类型对重复调用行为一致

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-014 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对，三轮来源 name 分别为 "round-0"/"round-1"/"round-2" |
| 输入 | 每轮新建 origin 与 target |
| 预期输出 | 三轮 target 的 name 分别为 round-0/round-1/round-2；age 保持各轮初始值 |
| 副作用 | 各轮 target 被就地修改 |
| 优先级 | P1 |

### FT-014：创建入口 bean→bean 新建实例并填充

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-002 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_BEAN） |
| 前置条件 | `SourceBeanEntity{name="alice", age=null, enabled=true}` |
| 输入 | bean 来源、`TargetBeanEntity.class` |
| 预期输出 | 返回全新实例（与任何已有实例不同）；name="alice"；age=null；enabled=true；note=null |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### FT-015：创建入口 record→bean 新建实例并填充

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-002（RECORD_TO_BEAN） |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_BEAN） |
| 前置条件 | `SourceRecordEntity("bob", null, true, "ignored")` |
| 输入 | record 来源、`TargetBeanEntity.class` |
| 预期输出 | 返回新实例；name="bob"；age=null；enabled=true；note=null |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### FT-016：Record 重建重复调用返回不同新实例

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-014 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_RECORD + 缓存） |
| 前置条件 | 同一 `(SourceRecordEntity, RecordTargetEntity)` 类型对连续调用 2 次 |
| 输入 | 两次新建的来源实例 |
| 预期输出 | 两结果 `assertNotSame`；内容一致 name="alice"、age=25、city=null |
| 副作用 | 不修改来源 |
| 优先级 | P1 |

### FT-017：不同来源类型对不共享配对计划

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-015 |
| 被测对象 | `BeanCopier.copyInto` |
| 前置条件 | 同一目标 `TargetBeanEntity`；来源分别为 `SourceBeanEntity(name="bean")` 与 `SourceRecordEntity("record", 20, true, "extra")` |
| 输入 | 两组 (origin, target) |
| 预期输出 | bean 目标 name="bean"、age=null；record 目标 name="record"、age=20、enabled=true；互不影响 |
| 副作用 | 两个 target 各自被就地修改 |
| 优先级 | P1 |

### FT-018：bean→bean 就地写，类型 mismatch converter 救回

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | 注册 `String→Integer` 为 `Integer::parseInt` |
| 预期输出 | 返回原 target；name="alice"；value=42 |
| 副作用 | target 被就地修改 |
| 优先级 | P0 |

### FT-019：bean→bean 就地写，严格匹配被 converter 覆盖

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `SourceBeanEntity{name="alice", age=150, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` |
| 输入 | 注册 `String→String` 为 `s.toUpperCase()`、`Integer→Integer` 为 `v > 100 ? 0 : v` |
| 预期输出 | 返回原 target；name="ALICE"；age=0；enabled=true（无 converter 的严格匹配正常复制） |
| 副作用 | target 被就地修改 |
| 优先级 | P1 |

### FT-020：bean→record 重建，类型 mismatch converter 救回

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） |
| 前置条件 | `MismatchValueSourceEntity{name="bob", value="99"}` |
| 输入 | 注册 `String→Integer` 为 `Integer::parseInt`；`MismatchRecordTargetEntity.class` |
| 预期输出 | 返回新实例；name="bob"；value=99 |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### FT-021：bean→record 重建，getter 返回 null 被 converter 处理

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-011 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） |
| 前置条件 | `SourceBeanEntity{name=null, age=30}` |
| 输入 | 注册 `String→String` 为 `s == null ? "" : s`；`RecordTargetEntity.class` |
| 预期输出 | 返回新实例；name=""；age=30；city=null（来源缺失，无 converter 可救） |
| 副作用 | 不修改 origin |
| 优先级 | P1 |

### FT-022：创建入口带 registry，BEAN_TO_BEAN

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_BEAN） |
| 前置条件 | `SourceBeanEntity{name=" alice ", age=150, enabled=true}` |
| 输入 | 注册 `String→String` 为 `String::trim`、`Integer→Integer` 为 `v > 100 ? 0 : v`；`TargetBeanEntity.class` |
| 预期输出 | 返回新实例；name="alice"；age=0；enabled=true |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### FT-023：registry 为空（ConverterRegistry.empty()）退化为严格匹配

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 常规分支 |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | `ConverterRegistry.empty()` |
| 预期输出 | 返回原 target；name="alice"；value=50（无 converter，mismatch 跳过） |
| 副作用 | value 保持原值 |
| 优先级 | P0 |

### FT-024：registry 为 null 退化为严格匹配

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 常规分支 |
| 被测对象 | `BeanCopier.copyInto(origin, target, null)` 与 `BeanCopier.copy(origin, Class<T>, null)` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | 两个重载入口均传入 null registry |
| 预期输出 | ① 返回原 target，name="alice"、value=50；② 返回新实例，name="alice"；均不抛 NPE |
| 副作用 | ① target 的匹配字段被覆盖；② 不修改 origin |
| 优先级 | P0 |

### FT-025：Registry 链式注册多个 converter

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 |
| 被测对象 | `ConverterRegistry.register(Converter)` + `BeanCopier.copyInto` |
| 前置条件 | `SourceBeanEntity{name=" alice ", age=150, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` |
| 输入 | `registry.register(c1).register(c2)`，c1 为 trim，c2 为截断 |
| 预期输出 | 返回原 target；name="alice"；age=0；enabled=true |
| 副作用 | target 被就地修改 |
| 优先级 | P1 |

### FT-026：Registry 同 key 后者覆盖前者（幂等）

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 极端边界 |
| 被测对象 | `ConverterRegistry.register(Converter)` + `BeanCopier.copyInto` |
| 前置条件 | `MismatchValueSourceEntity{name="alice", value="100"}`；`MismatchValueTargetEntity{name="old", value=50}` |
| 输入 | 先注册 c1：`Integer.parseInt(v) + 1`，再注册同 key 的 c2：`Integer::parseInt` |
| 预期输出 | 返回原 target；value=100（c2 覆盖 c1，不是 101） |
| 副作用 | target.value 被覆盖 |
| 优先级 | P1 |

### FT-027：同一类型对，先无 registry 再有 registry 再无 registry

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-014 |
| 被测对象 | `BeanCopier` 缓存 + Registry 执行期驱动 |
| 前置条件 | 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对；三轮来源 name 分别为 "first"/"second"/"third" |
| 输入 | 仅第二轮传入注册了 `toUpperCase` 的 registry |
| 预期输出 | ① name="first"；② name="SECOND"；③ name="third" |
| 副作用 | 三个 target 各自被就地修改 |
| 优先级 | P0 |

### FT-028：就地写路径 getter 返回 null + converter 存在，跳过 converter

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-010 |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 前置条件 | `SourceBeanEntity{name=null, age=25, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` |
| 输入 | 注册 `String→String` 为 `s == null ? "" : s` |
| 预期输出 | 返回原 target；name="old"（null 时跳过 converter）；age=25；enabled=true |
| 副作用 | target.name 保持原值 |
| 优先级 | P1 |

### FT-029：record→record 重建 + converter 路径

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 + BT-011 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>, registry)`（RECORD_TO_RECORD） |
| 前置条件 | `SourceRecordEntity(" alice ", 42, true, "extra")` |
| 输入 | 注册 `String→String` 为 `String::trim`；`RecordTargetEntity.class` |
| 预期输出 | 返回新实例；name="alice"（trim 生效）；age=42；city=null |
| 副作用 | 不修改 origin |
| 优先级 | P2 |

### FT-030：Boolean 包装类型的 isXxx 计入 getter 并配对

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-007 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `WrapperIsGetterSourceEntity{name="alice", enabled=true}`；`TargetBeanEntity{enabled=false}` |
| 输入 | origin、target |
| 预期输出 | 返回原 target；enabled=true（`Boolean isEnabled()` 被识别为 getter） |
| 副作用 | target.enabled 被覆盖 |
| 优先级 | P0 |

### FT-031：来源仅 getXxx 前缀的 boolean getter 按 get 兜底配对

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-007 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 前置条件 | `GetOnlyBooleanSourceEntity{active=true}`；`BooleanBeanTargetEntity{name="keep", active=false}` |
| 输入 | origin、target |
| 预期输出 | 返回原 target；name="keep"（来源无 name）；active=true（`getActive()` 兜底命中） |
| 副作用 | target.active 被覆盖 |
| 优先级 | P0 |

---

## 二、极端边界测试（EB-xxx）

### EB-001：copyInto 传入 null origin

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-005 |
| 边界维度 | 空与缺失 |
| 触发条件 | origin 为 null |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | origin=null、target 实例 |
| 预期输出 | 抛 `NullPointerException`，消息含 "origin" |
| 拦截层级 | 入口参数校验，不进入复制 |
| 副作用 | target 保持不变 |
| 优先级 | P0 |

### EB-002：copyInto 传入 null target

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-005 |
| 边界维度 | 空与缺失 |
| 触发条件 | target 为 null |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | origin 实例、target=null |
| 预期输出 | 抛 `NullPointerException`，消息含 "target" |
| 拦截层级 | 入口参数校验 |
| 副作用 | origin 保持不变 |
| 优先级 | P0 |

### EB-003：来源无 public getter

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-012 |
| 边界维度 | 空与缺失 |
| 触发条件 | 来源类仅有私有字段，无 public getter |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `GetterlessSourceEntity`、`TargetBeanEntity{name="keep"}` |
| 预期输出 | 返回原 target；name="keep" |
| 拦截层级 | 配对阶段无可用 getter，安全跳过 |
| 副作用 | target 保持不变 |
| 优先级 | P1 |

### EB-004：目标无 setter

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-001 常规分支 |
| 边界维度 | 空与缺失 |
| 触发条件 | 目标类无符合识别规则的 setter |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `SourceBeanEntity{name="alice"}`、`NoSetterTargetEntity{title="keep"}` |
| 预期输出 | 返回原 target；title="keep" |
| 拦截层级 | 目标 setter 列表为空，安全跳过 |
| 副作用 | target 保持不变 |
| 优先级 | P1 |

### EB-005：重建时 primitive 组件收到 null

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 极端边界 + BT-011 极端边界 |
| 边界维度 | 类型 / 极端值 |
| 触发条件 | 目标 record 存在 primitive 组件，来源无匹配 getter 且无 converter |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 输入 | `GetterlessSourceEntity`、`PrimitiveRecordTargetEntity.class` |
| 预期输出 | 抛 `NullPointerException`（拆箱失败） |
| 拦截层级 | 组件传 null 后拆箱失败 |
| 副作用 | 不产生目标实例 |
| 优先级 | P1 |

### EB-006：来源与目标完全无交集

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 极端边界 |
| 边界维度 | 名称冲突 / 缺失 |
| 触发条件 | 来源组件名与目标组件名无任何交集 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 输入 | `UnmatchedSourceEntity{label="only"}`、`RecordTargetEntity.class` |
| 预期输出 | 返回新实例；name=null；age=null；city=null |
| 拦截层级 | 各组件均无匹配 getter，传 null |
| 副作用 | 不修改 origin |
| 优先级 | P1 |

### EB-007：getter 同名重载消歧

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-012 |
| 边界维度 | 名称冲突 |
| 触发条件 | 来源同时存在 `getAge()` 与 `getAge(Integer)` |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `OverloadedGetterSourceEntity{age=33}`、`TargetBeanEntity{age=1}` |
| 预期输出 | 返回原 target；age=33；不抛异常 |
| 拦截层级 | 识别阶段仅收录无参 getter |
| 副作用 | target.age 被覆盖 |
| 优先级 | P0 |

### EB-008：setter 同名重载消歧

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-012 |
| 边界维度 | 名称冲突 |
| 触发条件 | 目标同时存在 `setName(String)` 与 `setName(String,String)` |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `SourceBeanEntity{name="alice"}`、`OverloadedSetterTargetEntity{name="old"}` |
| 预期输出 | 返回原 target；name="alice"；不抛异常 |
| 拦截层级 | 识别阶段仅收录单参 setter |
| 副作用 | target.name 被覆盖 |
| 优先级 | P0 |

### EB-010：父子协变返回值同名 getter

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-013 |
| 边界维度 | 名称冲突 / 继承 |
| 触发条件 | 父类声明 `Object getData()`，子类覆写为 `String getData()`，桥接方法被排除 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `ExtendedNameEntity{data="child-data"}`、`CovariantDataTargetEntity{data="old"}` |
| 预期输出 | 返回原 target；data="child-data"（子类声明优先） |
| 拦截层级 | 同名方法保留首个声明，排除父类/桥接声明 |
| 副作用 | target.data 被覆盖 |
| 优先级 | P0 |

### EB-011：static getter/setter 不参与配对

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-012 |
| 边界维度 | 权限 |
| 触发条件 | 来源仅有 public static getName/setName |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `StaticAccessorSourceEntity`、`TargetBeanEntity{name="old"}` |
| 预期输出 | 返回原 target；name="old" |
| 拦截层级 | getter 识别阶段排除 static 方法 |
| 副作用 | target 保持不变 |
| 优先级 | P1 |

### EB-012：Record 存在额外大参数构造器

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 常规分支 |
| 边界维度 | 状态 / 构造路径 |
| 触发条件 | 目标 record 除规范构造器外还有 public 双参构造器 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 输入 | `SourceBeanEntity{name="canonical"}`、`WideCtorRecordTargetEntity.class` |
| 预期输出 | 返回新实例；name="canonical"；不因额外构造器报错或走错路径 |
| 拦截层级 | 按组件类型序列选取规范构造器 |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### EB-013：primitive 组件精确匹配

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 常规分支 |
| 边界维度 | 类型 |
| 触发条件 | 来源 getter 返回类型与目标 primitive 组件类型完全一致 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 输入 | `IntValueSourceEntity{value=42}`、`PrimitiveRecordTargetEntity.class` |
| 预期输出 | 返回新实例；value=42 |
| 拦截层级 | 严格匹配通过，正常重建 |
| 副作用 | 不修改 origin |
| 优先级 | P1 |

### EB-014：copyInto 传入 Record 实例

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-004 |
| 边界维度 | 类型 |
| 触发条件 | target 是 Record 实例 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `SourceBeanEntity{name="alice"}`、`RecordTargetEntity("old", 30, "sh")` 作为 target |
| 预期输出 | 抛 `IllegalArgumentException`，消息含 "Record" 且含 `copy(origin, ...class)` |
| 拦截层级 | 入口校验抛异常 |
| 副作用 | record 实例保持不变 |
| 优先级 | P0 |

### EB-015：copy 传入 null targetClass

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-005 |
| 边界维度 | 空与缺失 |
| 触发条件 | targetClass 为 null |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 输入 | `SourceBeanEntity{name="alice"}`、targetClass=null |
| 预期输出 | 抛 `NullPointerException`，消息含 "targetClass" |
| 拦截层级 | 入口参数校验 |
| 副作用 | origin 保持不变 |
| 优先级 | P0 |

### EB-016：copy 传入 null origin

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-005 |
| 边界维度 | 空与缺失 |
| 触发条件 | origin 为 null |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 输入 | origin=null、`TargetBeanEntity.class` |
| 预期输出 | 抛 `NullPointerException`，消息含 "origin" |
| 拦截层级 | 入口参数校验 |
| 副作用 | 不产生目标实例 |
| 优先级 | P0 |

### EB-018：Bean 目标仅有 public 有参构造器

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-006 |
| 边界维度 | 类型 / 构造条件 |
| 触发条件 | Bean 目标无无参构造器 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 输入 | `SourceBeanEntity`、`PublicArgsOnlyBeanEntity.class` |
| 预期输出 | 抛 `IllegalArgumentException`，消息含 "no-arg constructor" |
| 拦截层级 | 目标实例创建前校验失败 |
| 副作用 | 不产生目标实例 |
| 优先级 | P0 |

### EB-019：abstract 类目标

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-006 |
| 边界维度 | 类型 |
| 触发条件 | 目标是 abstract 类 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 输入 | `SourceBeanEntity`、`AbstractBeanTargetEntity.class` |
| 预期输出 | 抛 `IllegalArgumentException` |
| 拦截层级 | 目标实例化失败 |
| 副作用 | 不产生目标实例 |
| 优先级 | P1 |

### EB-020：interface 目标

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-006 |
| 边界维度 | 类型 |
| 触发条件 | 目标是 interface |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 输入 | `SourceBeanEntity`、`SetterInterfaceTarget.class` |
| 预期输出 | 抛 `IllegalArgumentException` |
| 拦截层级 | 目标实例化失败 |
| 副作用 | 不产生目标实例 |
| 优先级 | P1 |

### EB-021：enum 目标

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-006 |
| 边界维度 | 类型 |
| 触发条件 | 目标是 enum |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 输入 | `SourceBeanEntity`、`EnumBeanTargetEntity.class` |
| 预期输出 | 抛 `IllegalArgumentException` |
| 拦截层级 | 目标实例化失败 |
| 副作用 | 不产生目标实例 |
| 优先级 | P1 |

### EB-022：包装 getter 与 primitive setter 严格不匹配

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-008 |
| 边界维度 | 类型 |
| 触发条件 | 来源 `Integer getValue()`，目标 `setValue(int)` |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `BoxedValueSourceEntity{value=7}`、`PrimitiveSetterTargetEntity{value=0}` |
| 预期输出 | 返回原 target；value=0（不做拆箱） |
| 拦截层级 | 配对阶段类型 `Class.equals` 失败，跳过 |
| 副作用 | target 保持不变 |
| 优先级 | P0 |

### EB-023：包装 getter 与 primitive Record 组件不匹配

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-008 |
| 边界维度 | 类型 |
| 触发条件 | 来源 `Integer getValue()`，目标组件类型为 `int` |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 输入 | `BoxedValueSourceEntity{value=7}`、`PrimitiveRecordTargetEntity.class` |
| 预期输出 | 抛 `NullPointerException` |
| 拦截层级 | 严格匹配失败后组件传 null，拆箱失败 |
| 副作用 | 不产生目标实例 |
| 优先级 | P0 |

### EB-024：父子同名字段与同签名 getter

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-013 |
| 边界维度 | 名称冲突 / 继承 |
| 触发条件 | 父子声明同名字段 data 与同签名 getData/setData |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `HiddenFieldChildEntity{data="child"}`、`CovariantDataTargetEntity{data="old"}` |
| 预期输出 | 返回原 target；data="child"（子类声明优先） |
| 拦截层级 | 同名方法保留首个声明 |
| 副作用 | target.data 被覆盖 |
| 优先级 | P1 |

### EB-025：origin 与 target 为同一实例

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-001 极端边界 |
| 边界维度 | 状态 |
| 触发条件 | origin 与 target 引用相同 |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `SourceBeanEntity{name="alice", enabled=true}`，origin=target=同一实例 |
| 预期输出 | 返回同一实例；name="alice"；age=null；enabled=true |
| 拦截层级 | 就地写逐属性自赋值，不产生异常 |
| 副作用 | 各属性保持原值 |
| 优先级 | P1 |

### EB-026：零组件 Record 目标重建

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-003 极端边界 |
| 边界维度 | 空与缺失 |
| 触发条件 | 目标 record 无组件 |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） |
| 输入 | `SourceBeanEntity{name="alice"}`、`EmptyRecordTargetEntity.class` |
| 预期输出 | 返回非 null 新实例 |
| 拦截层级 | 零组件计划直接调用无参规范构造器 |
| 副作用 | 不修改 origin |
| 优先级 | P2 |

### EB-027：Bean 目标仅有 private 无参构造器（可见性不限）

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-006 极端边界 |
| 边界维度 | 权限 |
| 触发条件 | Bean 目标唯一的无参构造器为 private |
| 被测对象 | `BeanCopier.copy(origin, Class<T>)` |
| 输入 | `SourceBeanEntity{name="alice"}`、`PrivateNoArgCtorBeanEntity.class` |
| 预期输出 | 返回非 null 新实例；name="alice" |
| 拦截层级 | 无参构造器可见性不限，正常创建 |
| 副作用 | 不修改 origin |
| 优先级 | P0 |

### EB-028：registry 存在但无匹配 converter

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 极端边界 |
| 边界维度 | 类型 / 缺失 |
| 触发条件 | registry 非空但未注册所需类型对 |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 输入 | `MismatchValueSourceEntity{name="alice", value="42"}`、`MismatchValueTargetEntity{name="old", value=50}`；注册 `String→String` 和 `Integer→Integer`，不注册 `String→Integer` |
| 预期输出 | 返回原 target；name="alice"；value=50 |
| 拦截层级 | 类型不匹配且查表未命中，跳过 |
| 副作用 | value 保持原值 |
| 优先级 | P1 |

### EB-029：converter 内部抛 RuntimeException

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 + BT-010 |
| 边界维度 | 异常路径 |
| 触发条件 | 注册的 converter 内部抛 `IllegalStateException("boom")` |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 输入 | `MismatchValueSourceEntity{name="alice", value="42"}`、`MismatchValueTargetEntity{name="old", value=50}`；converter 恒抛异常 |
| 预期输出 | 抛 `IllegalStateException`，消息为 "boom" |
| 拦截层级 | converter 执行时异常原样传播 |
| 副作用 | 异常前已写入的属性不回滚 |
| 优先级 | P1 |

### EB-030：converter 返回 null（就地写）

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-009 + BT-010 |
| 边界维度 | 空与缺失 |
| 触发条件 | converter 恒返回 null |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 输入 | `MismatchValueSourceEntity{name="alice", value="42"}`、`MismatchValueTargetEntity{name="old", value=50}` |
| 预期输出 | 返回原 target；name="alice"；value=50 |
| 拦截层级 | converter 返回 null 时跳过 setter |
| 副作用 | value 保持原值 |
| 优先级 | P1 |

### EB-031：copyInto + registry + Record 目标

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-004 |
| 边界维度 | 类型 |
| 触发条件 | target 为 Record 实例，且 registry 非空 |
| 被测对象 | `BeanCopier.copyInto(origin, target, registry)` |
| 输入 | `SourceRecordEntity("alice", 25, true, "extra")`、`RecordTargetEntity("old", 30, "bj")` 作为 target；注册 `String→String` |
| 预期输出 | 抛 `IllegalArgumentException`，消息含 "Record" 且含 `copy(origin` |
| 拦截层级 | 入口校验抛异常，Registry 不改变拦截 |
| 副作用 | record 实例保持不变 |
| 优先级 | P0 |

### EB-032：Registry.register(null)

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | Converter 设计规范 |
| 边界维度 | 空与缺失 |
| 触发条件 | 注册 null converter |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 输入 | converter=null |
| 预期输出 | 抛 `NullPointerException`，消息含 "converter must not be null" |
| 拦截层级 | 注册入口参数校验 |
| 副作用 | Registry 无变化 |
| 优先级 | P1 |

### EB-033：Registry.registerAll(null)

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | Converter 设计规范 |
| 边界维度 | 空与缺失 |
| 触发条件 | converters 列表为 null |
| 被测对象 | `ConverterRegistry.registerAll(List<Converter>)` |
| 输入 | converters=null |
| 预期输出 | 抛 `NullPointerException`，消息含 "converters must not be null" |
| 拦截层级 | 批量注册入口参数校验 |
| 副作用 | Registry 无变化 |
| 优先级 | P1 |

### EB-034：empty() 单例上调用 register

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | Converter 设计规范 |
| 边界维度 | 状态 |
| 触发条件 | 在不可变空 Registry 上注册 |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 输入 | `ConverterRegistry.empty()` + `Converter.of(String.class, Integer.class, Integer::parseInt)` |
| 预期输出 | 抛 `UnsupportedOperationException` |
| 拦截层级 | 写入不可变容器 |
| 副作用 | 空单例仍为空 |
| 优先级 | P2 |

### EB-035：Converter.of 参数 null 校验

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | Converter 设计规范 |
| 边界维度 | 空与缺失 |
| 触发条件 | 三个参数分别传 null |
| 被测对象 | `Converter.of(Class, Class, Function)` |
| 输入 | ① `Converter.of(null, Integer.class, Integer::parseInt)`；② `Converter.of(String.class, null, Integer::parseInt)`；③ `Converter.of(String.class, Integer.class, null)` |
| 预期输出 | 三次调用均抛 `NullPointerException`，消息分别指明哪个参数 null |
| 拦截层级 | 工厂入口参数校验 |
| 副作用 | 无 |
| 优先级 | P1 |

### EB-036：Registry.register 时 converter.getKey() 返回 null 或内部字段为 null

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | Converter 设计规范 §2.3 |
| 边界维度 | 空与缺失 |
| 触发条件 | 手动构造 Converter 使 `getKey()` 返回 null，或 `getKey()` 返回的 ConverterKey 内部 fromType/toType 为 null |
| 被测对象 | `ConverterRegistry.register(Converter)` |
| 输入 | ① `getKey() == null`；② `ConverterKey(null, Integer.class)`；③ `ConverterKey(String.class, null)` |
| 预期输出 | 三种情况均抛 `IllegalArgumentException`，消息指明 key 为空或 fromType/toType 为空 |
| 拦截层级 | 注册入口对 converter.getKey() 与 ConverterKey 字段做非空校验 |
| 副作用 | Registry 无变化 |
| 优先级 | P1 |

### EB-037：Registry.registerAll 列表含 null 元素

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | Converter 设计规范 §2.4 |
| 边界维度 | 空与缺失 |
| 触发条件 | `registerAll(List)` 列表中存在 null 元素 |
| 被测对象 | `ConverterRegistry.registerAll(List<Converter>)` |
| 输入 | `Arrays.asList(Converter.of(String.class, Integer.class, Integer::parseInt), null)` |
| 预期输出 | 抛 `NullPointerException`，消息含 "converter must not be null" |
| 拦截层级 | 逐个注册时复用 register() 的 null 校验 |
| 副作用 | Registry 保留之前注册的元素，新列表前半部分已注册，后半部分因异常未注册 |
| 优先级 | P1 |

### EB-038：is-getter 与 get-getter 并存时 is 优先

| 项 | 内容 |
| :--- | :--- |
| 业务来源 | BT-007 |
| 边界维度 | 名称冲突 |
| 触发条件 | 来源同时存在 `boolean isActive()` 返回 true 与 `boolean getActive()` 返回 false |
| 被测对象 | `BeanCopier.copyInto(origin, target)` |
| 输入 | `DualBooleanGetterSourceEntity`（isActive=true, getActive=false）、`BooleanBeanTargetEntity{active=false}` |
| 预期输出 | 返回原 target；active=true（is 前缀胜出，get 前缀被遮蔽） |
| 拦截层级 | 配对查找顺序 is 优先于 get |
| 副作用 | target.active 被覆盖为 isActive 返回值 |
| 优先级 | P0 |

---

## 三、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `BeanCopierTest.java` | FT-001 ~ FT-031 |
| `BeanCopierBoundaryTest.java` | EB-001 ~ EB-008、EB-010 ~ EB-016、EB-018 ~ EB-038（EB-009 / EB-017 已废弃，见例外登记） |
| `scenario/BeanCopierConcurrencyScenarioTest.java` | DF-001 ~ DF-004（见场景测试用例文档） |

例外登记：
1. EB-009 原为 Boolean 包装类型不算 getter，规则变更后已废弃，对应成功路径由 FT-030 承接。
2. JMH 性能测试（PF 类）不在本文件范围，属 bytebean-benchmarks 模块。
