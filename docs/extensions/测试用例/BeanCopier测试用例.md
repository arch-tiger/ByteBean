# BeanCopier 测试用例

> 本文档是 `BeanCopier` 完整功能测试（`FT-xxx`）与极端边界测试（`EB-xxx`）的用例来源，逐条映射 `BeanCopier业务测试分析文档.md` 的 BT 点。
> 镜像测试文件：`BeanCopierTest`（包 `io.github.archtiger.bytebean.extensions.copier`）承载 FT，`BeanCopierBoundaryTest` 承载 EB。领域功能测试见 `BeanCopier场景测试用例.md`。
> 预期以 `README.md`「BeanCopier 复制范围说明」与 `../规范/ai-BeanCopier设计规范.md`、`../规范/ai-Converter设计规范.md` 为准；桥接 / synthetic 方法按 README 复制范围排除。

---

## 〇、公共约定

### 0.1 编号映射

| BT 编号 | 本文件用例 |
| :--- | :--- |
| BT-001 | FT-001 / FT-002 / FT-007 / FT-008 / EB-025 |
| BT-002 | FT-014 / FT-015 / FT-037 |
| BT-003 | FT-009 / FT-010 / FT-011 / FT-012 / FT-029 / FT-033 / EB-005 / EB-006 / EB-012 / EB-013 / EB-026 / EB-042 |
| BT-004 | EB-014 / EB-031 |
| BT-005 | EB-001 / EB-002 / EB-015 / EB-016 |
| BT-006 | EB-018 / EB-019 / EB-020 / EB-021 / EB-027 / FT-037 |
| BT-007 | FT-030 / FT-031 / EB-038 |
| BT-008 | FT-004 / EB-022 / EB-023 |
| BT-009 | FT-018 / FT-019 / FT-020 / FT-022 / FT-023 / FT-024 / FT-025 / FT-026 / EB-028 / EB-029 / EB-030 / EB-041 |
| BT-010 | FT-028 |
| BT-011 | FT-021 |
| BT-012 | FT-003 / FT-034 / EB-007 / EB-008 / EB-011 / EB-039 / EB-044 |
| BT-013 | FT-006 / EB-010 / EB-024 |
| BT-014 | FT-013 / FT-016 / FT-027 / FT-035 / FT-036 / EB-045 / EB-046 |
| BT-015 | FT-017 |
| BT-016 | 领域功能测试，见 `BeanCopier场景测试用例.md` DF-001 ~ DF-004 |
| BT-017 | FT-005 |
| BT-018 | FT-032 / EB-003 / EB-043 |
| BT-019 | EB-004 / EB-040 |
| BT-020 | EB-032 / EB-033 / EB-034 / EB-035 / EB-036 / EB-037 / EB-041 / EB-042 |
| BT-021 | FT-033 / EB-012 |
| BT-022 | FT-038 / FT-041 / EB-047 |
| BT-023 | FT-039 / FT-040 / EB-048 |
| BT-024 | FT-042 / FT-043 / FT-044 / FT-045 / FT-046 / FT-051 / EB-049 |

### 0.2 规则口径

**口径来源**：复制范围、配对过滤、四种复制模型、计划缓存、null 处理与转换器查找见 [`../规范/ai-BeanCopier设计规范.md`](../规范/ai-BeanCopier设计规范.md) §3.1 ~ §3.5、[`../规范/ai-Converter设计规范.md`](../规范/ai-Converter设计规范.md) §2 ~ §4 与 [`../../../README.md`](../../../README.md#beancopier-复制范围说明)；本文档不复述契约，只登记测试层可判定口径。

### 0.3 夹具清单（包 `io.github.archtiger.bytebean.extensions.fixtures.entity`）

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
| `DualBooleanGetterSourceEntity` | bean：boolean isActive() 与 boolean getActive() 并存且返回值不同 | is 胜出、get 被遮蔽 |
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
| `AllPrimitiveTypesEntity` | bean：int/long/float/double/boolean/byte/short/char 属性及对应 getter/setter | FT-041 全基本类型类型化复制 |
| `HiddenFieldChildEntity extends HiddenFieldBaseEntity(data)` | 父子同名字段 data + 同签名 getData/setData | 父子同名遮蔽 |
| `EmptyRecordTargetEntity` | record() | 零组件 Record |
| `NonPublicGetterSourceEntity` | bean：public getName()；protected/package/private 的 getAge/getEnabled/getNote | 非公开 getter 排除 |
| `NonPublicSetterTargetEntity` | bean：public setName(String)；protected/package/private 的 setAge/setEnabled/setNote | 非公开 setter 排除 |
| `PublicFieldSourceEntity` | bean：public String name 字段，无取值入口 | 无 getter 的 public 字段排除 |
| `ObjectOnlySourceEntity` | bean：无业务取值入口，仅基础根类型通用方法 | Object 声明方法排除 |
| `ObjectMethodTargetEntity` | bean：setToString(String)、setName(String) | 与通用方法同名的写入入口 |
| `SyntheticGetterSourceEntity` | bean：public synthetic 无参 getToken() 返回 String | synthetic 取值入口排除 |
| `SyntheticTargetEntity` | bean：token(String) 写入入口 | 验证 synthetic 取值入口不参与复制 |
| `NonPublicCanonicalRecordTargetEntity` | 包私有 record(String name)，规范构造器非 public；测试通过类型字面量 / 反射取得类型 | Record 规范构造器任意权限 |
| `SubTypeValueTargetEntity` | bean：setValue(Number) | 精确类型对 vs 父子类不兼容 |

### 0.4 测试支撑类（包 `io.github.archtiger.bytebean.extensions.fixtures.loader`）

| 支撑类 | 形态 | 用途 |
| :--- | :--- | :--- |
| `IsolatedClassLoader` | 父加载器为 null 的 `ClassLoader`，提供 `define(String, byte[])` | FT-043 定义隔离类，验证类卸载 |

---

## 一、完整功能测试（FT-xxx）

| 编号 | 场景 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 业务来源 | 规则依据 | 优先级 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | bean→bean 常规就地写 | `BeanCopier.copyInto(origin, target)` | `SourceBeanEntity{name="alice", age=null, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false, note="keep"}` | origin、target | 返回原 target；name="alice"；age=18（来源 null 不覆盖）；enabled=true；note="keep" | target 被就地修改 | BT-001 | README 快速上手示例；ai-BeanCopier §3.3 | P0 |
| FT-002 | bean→bean 来源全 null | `BeanCopier.copyInto(origin, target)` | `SourceBeanEntity` 三属性全 null；`TargetBeanEntity{name="keep-name", age=20, enabled=true, note="keep-note"}` | origin、target | 返回原 target；各属性保持原值 | target 保持不变 | BT-001 | ai-BeanCopier §3.3、§3.5 | P0 |
| FT-003 | bean→bean 原始类型 boolean 的 is-getter 配对 | `BeanCopier.copyInto(origin, target)` | `BooleanBeanSourceEntity{name="alice", enabled=true, active=false}`；`BooleanBeanTargetEntity{name="old", enabled=false, active=true}` | origin、target | 返回原 target；name="alice"；`isEnabled()==true`；`isActive()==false` | target 被就地修改 | BT-012 + BT-007 | README 复制范围表；ai-BeanCopier §3.1、§3.2 | P0 |
| FT-004 | bean→bean 类型不匹配属性跳过 | `BeanCopier.copyInto(origin, target)` | `MismatchValueSourceEntity{name="alice", value="100"}`；`MismatchValueTargetEntity{name="old", value=50}` | origin、target | 返回原 target；name="alice"；value=50（String→Integer 严格不匹配，跳过） | value 保持原值 | BT-008 | README 配对过滤表；ai-BeanCopier §3.2 | P0 |
| FT-005 | bean→bean 引用类型浅拷贝 | `BeanCopier.copyInto(origin, target)` | `ComplexTypeSourceEntity{tags=List.of("tag1","tag2"), metadata=Map.of("k","v")}`；`ComplexTypeTargetEntity` 有旧值 | origin、target | `assertSame(origin.getTags(), copied.getTags())`；`assertSame(origin.getMetadata(), copied.getMetadata())` | target 的 tags/metadata 引用被替换为来源引用 | BT-017 | ai-BeanCopier INV-02 | P1 |
| FT-006 | bean→bean 继承链 getter/setter 参与配对 | `BeanCopier.copyInto(origin, target)` | `ExtendedNameEntity{id=7, name="child-name"}`；`IdNameTargetEntity{id=0, name="old"}` | origin、target | 返回原 target；id=7；name="child-name" | target 被就地修改 | BT-013 | README 复制范围表按当前类 / 父类分列；ai-BeanCopier §3.2 | P1 |
| FT-007 | record→bean 常规就地写 | `BeanCopier.copyInto(origin, target)` | `SourceRecordEntity("bob", null, true, "ignored")`；`TargetBeanEntity{name="old", age=20, enabled=false, note="keep"}` | record 来源、bean 目标 | 返回原 target；name="bob"；age=20（null 不覆盖）；enabled=true；note="keep"（extra 无对应 setter） | target 被就地修改 | BT-001 | README 快速上手示例；ai-BeanCopier §3.3、§3.5 | P0 |
| FT-008 | record→bean 目标无匹配 setter | `BeanCopier.copyInto(origin, target)` | `SourceRecordEntity("bob", 30, true, "ignored")`；`NoSetterTargetEntity{title="keep"}` | record 来源、无 setter bean 目标 | 返回原 target；`getTitle()=="keep"` | target 保持不变 | BT-001 | README 复制范围表目标侧 | P1 |
| FT-009 | bean→record 常规重建 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `SourceBeanEntity{name="new", age=25, enabled=true}` | bean 来源、`RecordTargetEntity.class` | 返回新实例；name="new"；age=25；city=null（来源缺失组件） | 不修改 origin | BT-003 | ai-BeanCopier §3.3、§3.5 | P0 |
| FT-010 | bean→record 来源全 null | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `SourceBeanEntity` 三属性全 null | bean 来源、`RecordTargetEntity.class` | 返回新实例；name=null；age=null；city=null | 不修改 origin | BT-003 | ai-BeanCopier §3.5 | P0 |
| FT-011 | bean→record 类型不匹配组件传 null | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `MismatchValueSourceEntity{name="alice", value="100"}` | bean 来源、`MismatchRecordTargetEntity.class` | 返回新实例；name="alice"；value=null（String→Integer 严格不匹配） | 不修改 origin | BT-003 | ai-BeanCopier §3.2、§3.5 | P1 |
| FT-012 | record→record 常规重建 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_RECORD） | `SourceRecordEntity("alice", 25, true, "x")` | record 来源、`RecordTargetEntity.class` | 返回新实例；name="alice"；age=25；city=null | 不修改 origin | BT-003 | ai-BeanCopier §3.3、§3.5 | P0 |
| FT-013 | 同一类型对重复调用行为一致 | `BeanCopier.copyInto(origin, target)` | 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对，三轮来源 name 分别为 "round-0"/"round-1"/"round-2" | 每轮新建 origin 与 target | 三轮 target 的 name 分别为 round-0/round-1/round-2；age 保持各轮初始值 | 各轮 target 被就地修改 | BT-014 | ai-BeanCopier §3.4、INV-07 | P1 |
| FT-014 | 创建入口 bean→bean 新建实例并填充 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_BEAN） | `SourceBeanEntity{name="alice", age=null, enabled=true}` | bean 来源、`TargetBeanEntity.class` | 返回全新实例；name="alice"；age=null；enabled=true；note=null | 不修改 origin | BT-002 | README 公共 API 表；ai-BeanCopier §2、§3.3 | P0 |
| FT-015 | 创建入口 record→bean 新建实例并填充 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_BEAN） | `SourceRecordEntity("bob", null, true, "ignored")` | record 来源、`TargetBeanEntity.class` | 返回新实例；name="bob"；age=null；enabled=true；note=null | 不修改 origin | BT-002 | README 公共 API 表；ai-BeanCopier §3.3 | P0 |
| FT-016 | Record 重建重复调用返回不同新实例 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_RECORD + 缓存） | 同一 `(SourceRecordEntity, RecordTargetEntity)` 类型对连续调用 2 次 | 两次新建的来源实例 | 两结果 `assertNotSame`；内容一致 name="alice"、age=25、city=null | 不修改来源 | BT-014 | ai-BeanCopier §3.4、INV-07 | P1 |
| FT-017 | 不同来源类型对不共享配对计划 | `BeanCopier.copyInto` | 同一目标 `TargetBeanEntity`；来源分别为 `SourceBeanEntity(name="bean")` 与 `SourceRecordEntity("record", 20, true, "extra")` | 两组 (origin, target) | bean 目标 name="bean"、age=null；record 目标 name="record"、age=20、enabled=true；互不影响 | 两个 target 各自被就地修改 | BT-015 | ai-BeanCopier §3.4 | P1 |
| FT-018 | bean→bean 就地写，类型 mismatch converter 救回 | `BeanCopier.copyInto(origin, target, registry)` | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` | 注册 `String→Integer` 为 `Integer::parseInt` | 返回原 target；name="alice"；value=42 | target 被就地修改 | BT-009 | README 快速上手示例；ai-Converter §3、§4 | P0 |
| FT-019 | bean→bean 就地写，严格匹配被 converter 覆盖 | `BeanCopier.copyInto(origin, target, registry)` | `SourceBeanEntity{name="alice", age=150, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` | 注册 `String→String` 为 `s.toUpperCase()`、`Integer→Integer` 为 `v > 100 ? 0 : v` | 返回原 target；name="ALICE"；age=0；enabled=true（无 converter 的严格匹配正常复制） | target 被就地修改 | BT-009 | ai-Converter §3、§4 | P1 |
| FT-020 | bean→record 重建，类型 mismatch converter 救回 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） | `MismatchValueSourceEntity{name="bob", value="99"}` | 注册 `String→Integer` 为 `Integer::parseInt`；`MismatchRecordTargetEntity.class` | 返回新实例；name="bob"；value=99 | 不修改 origin | BT-009 | ai-Converter §3、§4 | P0 |
| FT-021 | bean→record 重建，getter 返回 null 被 converter 处理 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） | `SourceBeanEntity{name=null, age=30}` | 注册 `String→String` 为 `s == null ? "" : s`；`RecordTargetEntity.class` | 返回新实例；name=""；age=30；city=null（来源缺失，无 converter 可救） | 不修改 origin | BT-011 | ai-BeanCopier §3.5；ai-Converter §4 | P1 |
| FT-022 | 创建入口带 registry，BEAN_TO_BEAN | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_BEAN） | `SourceBeanEntity{name=" alice ", age=150, enabled=true}` | 注册 `String→String` 为 `String::trim`、`Integer→Integer` 为 `v > 100 ? 0 : v`；`TargetBeanEntity.class` | 返回新实例；name="alice"；age=0；enabled=true | 不修改 origin | BT-009 | ai-Converter §3、§4 | P0 |
| FT-023 | registry 为空（ConverterRegistry.empty()）退化为严格匹配 | `BeanCopier.copyInto(origin, target, registry)` | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` | `ConverterRegistry.empty()` | 返回原 target；name="alice"；value=50（无 converter，mismatch 跳过） | value 保持原值 | BT-009 | ai-BeanCopier §3.4；ai-Converter §5 | P0 |
| FT-024 | registry 为 null 退化为严格匹配 | `BeanCopier.copyInto(origin, target, null)` 与 `BeanCopier.copy(origin, Class<T>, null)` | `MismatchValueSourceEntity{name="alice", value="42"}`；`MismatchValueTargetEntity{name="old", value=50}` | 两个重载入口均传入 null registry | ① 返回原 target，name="alice"、value=50；② 返回新实例，name="alice"；均不抛 NPE | ① target 的匹配属性被覆盖；② 不修改 origin | BT-009 | ai-BeanCopier §3.4；ai-Converter §5 | P0 |
| FT-025 | Registry 链式注册多个 converter | `ConverterRegistry.register(Converter)` + `BeanCopier.copyInto` | `SourceBeanEntity{name=" alice ", age=150, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` | `registry.register(c1).register(c2)`，c1 为 trim，c2 为截断 | 返回原 target；name="alice"；age=0；enabled=true | target 被就地修改 | BT-009 | ai-Converter §2、§3 | P1 |
| FT-026 | Registry 同 key 后者覆盖前者（幂等） | `ConverterRegistry.register(Converter)` + `BeanCopier.copyInto` | `MismatchValueSourceEntity{name="alice", value="100"}`；`MismatchValueTargetEntity{name="old", value=50}` | 先注册 c1：`Integer.parseInt(v) + 1`，再注册同 key 的 c2：`Integer::parseInt` | 返回原 target；value=100（c2 覆盖 c1，不是 101） | target.value 被覆盖 | BT-009 | ai-Converter §2 | P1 |
| FT-027 | 同一类型对，先无 registry 再有 registry 再无 registry | `BeanCopier` 缓存 + Registry 执行期驱动 | 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对；三轮来源 name 分别为 "first"/"second"/"third" | 仅第二轮传入注册了 `toUpperCase` 的 registry | ① name="first"；② name="SECOND"；③ name="third" | 三个 target 各自被就地修改 | BT-014 | ai-BeanCopier §3.4、INV-07 | P0 |
| FT-028 | 就地写路径 getter 返回 null + converter 存在，跳过 converter | `BeanCopier.copyInto(origin, target, registry)` | `SourceBeanEntity{name=null, age=25, enabled=true}`；`TargetBeanEntity{name="old", age=18, enabled=false}` | 注册 `String→String` 为 `s == null ? "" : s` | 返回原 target；name="old"（null 时跳过 converter）；age=25；enabled=true | target.name 保持原值 | BT-010 | ai-BeanCopier §3.5；ai-Converter §4 | P1 |
| FT-029 | record→record 重建 + converter 路径 | `BeanCopier.copy(origin, Class<T>, registry)`（RECORD_TO_RECORD） | `SourceRecordEntity(" alice ", 42, true, "extra")` | 注册 `String→String` 为 `String::trim`；`RecordTargetEntity.class` | 返回新实例；name="alice"（trim 生效）；age=42；city=null | 不修改 origin | BT-003 + BT-011 | ai-Converter §3、§4 | P2 |
| FT-030 | Boolean 包装类型的 isXxx 计入 getter 并配对 | `BeanCopier.copyInto(origin, target)` | `WrapperIsGetterSourceEntity{name="alice", enabled=true}`；`TargetBeanEntity{enabled=false}` | origin、target | 返回原 target；enabled=true（`Boolean isEnabled()` 被识别为 getter） | target.enabled 被覆盖 | BT-007 | README 复制范围表；ai-BeanCopier §3.1 | P0 |
| FT-031 | 来源仅 getXxx 前缀的 boolean getter 按 get 兜底配对 | `BeanCopier.copyInto(origin, target)` | `GetOnlyBooleanSourceEntity{active=true}`；`BooleanBeanTargetEntity{name="keep", active=false}` | origin、target | 返回原 target；name="keep"（来源无 name）；active=true（`getActive()` 兜底命中） | target.active 被覆盖 | BT-007 | README 复制范围表；ai-BeanCopier §3.1 | P0 |
| FT-032 | Record 来源仅分量同名公开无参访问器参与复制 | `BeanCopier.copy(origin, Class<T>)`（RECORD_TO_BEAN） | `SourceRecordEntity("bob", 30, true, "extra")`；`TargetBeanEntity` 含 name/age/enabled/note | record 来源、`TargetBeanEntity.class` | 返回新实例；name="bob"；age=30；enabled=true；note=null；extra 无对应写入入口被忽略 | 不修改来源；新实例与来源不同 | BT-018 | README 复制范围表 Record 来源侧；ai-BeanCopier §3.1、§3.2 | P0 |
| FT-033 | Record 目标规范构造器非 public 仍可重建 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `SourceBeanEntity{name="alice"}`；`NonPublicCanonicalRecordTargetEntity` 为包私有 record 且规范构造器非 public | bean 来源、通过类型字面量或反射取得的目标类型 | 返回新实例；name="alice"；不因构造器非 public 失败 | 不修改 origin | BT-021 + BT-003 | README 复制范围表 Record 目标侧；ai-BeanCopier §3.1、§3.5 | P0 |
| FT-034 | synthetic 取值入口被排除 | `BeanCopier.copyInto(origin, target)` | `SyntheticGetterSourceEntity{token="syn"}`；`TargetBeanEntity` 无 token 写入入口；改用 `SyntheticTargetEntity{token}` 作为目标 | origin、target | 返回原 target；token 保持 "old"；不因取值入口为 synthetic 而复制 | target 保持不变 | BT-012 | README 复制范围表对 synthetic 的排除；ai-BeanCopier §3.1、§5 | P1 |
| FT-035 | 就地写：同一 registry 后注册的 converter 对下一次调用立即生效 | `BeanCopier.copyInto(origin, target, registry)` | 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对；同一个 `ConverterRegistry` 实例，首轮只注册 `Integer→Integer`，次轮追加 `String→String`（大写） | 两轮来源 name 分别为 "first" / "second" | ① name="first"（无 `String→String` 转换器，严格匹配原样写入）；② name="SECOND"（次轮注册的转换器生效） | 两个 target 各自被就地修改 | BT-014 | ai-BeanCopier §3.4、INV-07；ai-Converter §4、§5 | P1 |
| FT-036 | Record 重建：同一 registry 追加注册后立即救回类型不匹配组件 | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） | 同一 `(MismatchValueSourceEntity, MismatchRecordTargetEntity)` 类型对；同一个 `ConverterRegistry` 实例，首轮无 `String→Integer`，次轮注册 `String→Integer` 为 `Integer::parseInt` | 两轮来源 value 分别为 "42" / "99" | ① name 原样、value=null（无转换器，类型不匹配传 null）；② name 原样、value=99 | 不修改 origin；两次返回不同新实例 | BT-014 | ai-BeanCopier §3.4、§3.5、INV-07；ai-Converter §4、§5 | P1 |
| FT-037 | 创建入口复用类型对的实例工厂，且就地写不受无参构造器校验影响 | `BeanCopier.copy(origin, Class<T>)` / `BeanCopier.copyInto(origin, target)` | ① 同一 `(SourceBeanEntity, TargetBeanEntity)` 类型对连续 `copy` 三次；② `PublicArgsOnlyBeanEntity`（仅有 public 有参构造器）实例作为 `copyInto` 目标 | ① 每轮来源 name 分别为 "r0"/"r1"/"r2"；② `SourceBeanEntity{name="alice"}`、目标 `PublicArgsOnlyBeanEntity("keep")` | ① 每次返回新实例，三次互不相同，name 为当轮来源值、age 为 null；② 返回原 target 且 name="alice" | ① 每份对象只调用一次 `newInstance()`，不再查询构造器索引；② `copyInto` 不触发实例化校验 | BT-002 + BT-006 | ai-BeanCopier §3.4、INV-09 | P0 |
| FT-038 | 就地写：基本类型属性经类型化入口复制，引用类型与转换器混合时结果不变 | `BeanCopier.copyInto(origin, target)` / `BeanCopier.copyInto(origin, target, registry)` | ① `IntValueSourceEntity{value=7}`、`PrimitiveSetterTargetEntity{value=0}`；② `SourceBeanEntity{name="alice", age=20, enabled=true}`、`TargetBeanEntity`；③ 同一 `(IntValueSourceEntity, PrimitiveSetterTargetEntity)` 配 registry 注册 `int.class → int.class` 加一 | 三组类型对分别调用 | ① value=7；② name="alice"、age=20、enabled=true；③ value=8 | ① 不修改来源；② 各组 target 只反映本轮规则 | BT-022 | ai-BeanCopier §3.4、INV-10；README 复制范围表 | P0 |
| FT-039 | 源与目标均继承 JDK 公开类（`ArrayList`） | `BeanCopier.copy(origin, Class<T>)` | 源 `JdkChildArrayListSourceEntity{name="alice", age=20}`，自身集合含 1 个元素；目标同为 `ArrayList` 子类且无参构造可用 | origin、`JdkChildArrayListTargetEntity.class` | 返回新实例；name="alice"；age=20；目标继承的集合内容为空 | 不修改 origin | BT-023 | core 成员访问范围（public 模式字节码优先，失败回退 `publicLookup` 句柄）；ai-BeanCopier §3.3 | P0 |
| FT-040 | 源与目标均继承 JDK 公开类（`HashMap`），就地写 | `BeanCopier.copyInto(origin, target)` | 源 `JdkChildHashMapSourceEntity{name="bob", age=30}` 含 1 个条目；目标同为 `HashMap` 子类 | origin、target | 返回原 target；name="bob"；age=30；目标继承的映射内容为空 | target 被就地修改 | BT-023 | core 成员访问范围（public 模式字节码优先，失败回退 `publicLookup` 句柄）；ai-BeanCopier §3.3 | P0 |
| FT-051 | 同一类型对新键命中同一计划，只构建一次 | 使用点直接持有的 `Cache<CopyKey, Object>` | 空缓存；构建函数计数从 0 开始 | 同一 `(String, Integer)` 类型对的两个新建相等键 | 两次取计划返回同一实例；构建计数=1 | 仅缓存内部写入 | BT-024 | ai-BeanCopier §3.4、INV-11 | P0 |
| FT-042 | 弱值回收后按相等键重建 | 使用点直接持有的 `Cache<CopyKey, Object>` / `cleanUp` | 空缓存；构建函数计数从 0 开始 | 保留键强引用、只保留值的弱引用；GC 并 `cleanUp` 后以新建相等键再取 | 值弱引用被清除；再次取键时构建计数=2 | 仅缓存内部写入 | BT-024 | ai-BeanCopier §3.4、INV-11 | P1 |
| FT-043 | 经生产入口解析后，无强引用时键引用的类与类加载器可卸载 | `BeanCopier.copyInto` / 生产计划缓存 | 隔离类加载器定义 `unload.Source` / `unload.Target`（含 getter / setter），先调用一次 `copyInto` | 丢弃来源、目标、Class 与 Loader 的强引用后反复 GC，并对生产缓存 `cleanUp` | 目标 Class 与 ClassLoader 的弱引用均被清除 | 无外部状态变化 | BT-024 | ai-BeanCopier §3.4、INV-11 | P1 |
| FT-044 | 并发首次取同一计划只构建一次 | 使用点直接持有的 `Cache<CopyKey, Object>` | 空缓存；构建函数计数从 0 开始 | 16 个执行单元经屏障同时以各自新建的相等键取计划 | 构建计数=1；16 个结果同一实例 | 仅缓存内部写入 | BT-024 | ai-BeanCopier §3.4、INV-11 | P1 |
| FT-045 | 同一类型对交替使用有 / 无 registry 复用同一计划 | `BeanCopier.copyInto` 两个重载 | 同一 `(MismatchValueSourceEntity, MismatchValueTargetEntity)` 类型对；来源 value="42" | ① 无 registry，target value=50；② 注册 `String→Integer` 解析；③ 切回无 registry，target value=50；④ 同 registry 追加 +1 转换器 | ① value=50（不匹配跳过）；② value=42；③ value=50；④ value=43 | 各轮只修改各自 target | BT-024 | ai-BeanCopier §3.4、INV-07、INV-11 | P0 |
| FT-046 | 计划构建失败不缓存，重复调用重新构建 | 使用点直接持有的 `Cache<CopyKey, Object>` / `BeanCopier.copy` | 构建函数每次抛 `IllegalStateException("plan failure")`；目标为 abstract 类 | 同一类型对的两个新建相等键连续取两次；`copy` 到 abstract 目标两次 | 两次取均抛同消息异常且构建计数=2；两次 `copy` 抛同消息 `IllegalArgumentException` | 缓存不保留失败条目 | BT-024 | ai-BeanCopier §3.4、INV-11 | P0 |
| FT-041 | 8 种基本类型属性经类型化入口复制 | `BeanCopier.copyInto(origin, target)` | 同一 `AllPrimitiveTypesEntity` 类型对；来源 int/long/float/double/boolean/byte/short/char 分别为 -1234567、9876543210L、1.25F、-64.125D、true、-8、-1024、'Z'，目标均为默认值 | origin、target | 返回原 target；8 个属性逐一等于来源值；long 不被窄化，float/double 精确值保持，char 不与其他数值串位 | 只修改 target；origin 不变 | BT-022 | ai-BeanCopier §3.4、INV-10 | P1 |
| FT-047 | `defaults()` 覆盖字符串到基础类型、时间类型与 UUID | `ConverterRegistry.defaults()` + `BeanCopier.copyInto` | `MismatchValueSourceEntity{name="alice", value=" 42 "}`；`MismatchValueTargetEntity{name="old", value=50}`；默认注册表 | origin、target；另取 `defaults()` 查 `String→Boolean/Character/BigDecimal/LocalDate/UUID` | 返回原 target；value=42；`" TRUE "`→true；`" A "`→'A'；`"12.50"`→12.50；`"2024-01-02"`→LocalDate；UUID 解析成功 | target 被就地修改 | BT-009 | ai-Converter §10.2 | P0 |
| FT-048 | 非法输入抛 `IllegalArgumentException` 并保留 cause | `ConverterRegistry.defaults()` | 默认注册表 | `String→Integer` 传 `"abc"`；`String→Boolean` 传 `"yes"`；`String→Character` 传 `"ab"` | 三条均抛 `IllegalArgumentException`，消息分别为 `Cannot convert 'abc' to Integer`、`Cannot convert 'yes' to Boolean`、`Cannot convert 'ab' to Character`；数值用例 cause 为 `NumberFormatException` | 无 | BT-009 | ai-Converter §10.2、§10.3 | P0 |
| FT-049 | `null` 返回 `null`，数值输出与无损拓宽 | `ConverterRegistry.defaults()` | 默认注册表 | `String→Integer` 传 `null`；`Integer→String` 传 `null` 与 42；`Integer→Long` 传 42；`Integer→BigDecimal` 传 42 | `null` 输入返回 `null`；`"42"`；42L；`BigDecimal("42")` | 无 | BT-009 | ai-Converter §10.2、§10.3 | P1 |
| FT-050 | 两个 `defaults()` 实例隔离，覆盖互不影响 | `ConverterRegistry.defaults()` | 两个独立实例 | 实例 A 覆盖 `String→Integer` 为常量 0；实例 B 保持默认 | A 返回 0，B 返回 42；两实例非同一引用 | 无 | BT-009 | ai-Converter §10.1 | P1 |
| FT-052 | 克隆 Bean 返回同类新实例且互不影响 | `BeanCopier.clone(T)` | `TargetBeanEntity{name="alice", age=20, enabled=true}` | origin | 返回非同一引用；name/age/enabled 与来源一致；修改克隆的 name 后来源仍为 "alice" | 不修改 origin | BT-002 | README 复制入口表；ai-BeanCopier §2 | P0 |
| FT-053 | 克隆 Record 按规范构造器重建 | `BeanCopier.clone(T)` | `RecordTargetEntity("alice", 20, "city")` | origin | 返回新实例且与来源 `equals`；name/age/city 一致 | 不修改 origin | BT-003 | README 复制入口表；ai-BeanCopier §2、§3.5 | P0 |
| FT-054 | 克隆是浅拷贝，引用属性共享 | `BeanCopier.clone(T)` | `ComplexTypeSourceEntity{tags=List.of("a","b"), metadata=Map.of("k","v")}` | origin | 返回新实例；`getTags()` 与 `getMetadata()` 均与来源同一引用 | 不修改 origin | BT-017 | ai-BeanCopier INV-02 | P1 |
| FT-055 | 克隆 null 与不可实例化类型按既有语义失败 | `BeanCopier.clone(T)` | 无 | `null`；`Thread.State.NEW`（枚举实例） | `null` 抛 `NullPointerException`；枚举抛 `IllegalArgumentException` | 无 | BT-002 | README 复制入口表；ai-BeanCopier §2 | P1 |
| FT-056 | 计划缓存设有条数上限与访问过期 | `BeanCopier` 计划缓存（反射读取） | 生产缓存配置 | `BEAN_COPIER_CACHE` 的 `policy()` | `eviction().getMaximum() == 2048`；`expireAfterAccess()` 为 10 分钟 | 无 | BT-024 | ai-BeanCopier §3.4 | P1 |

---

## 二、极端边界测试（EB-xxx）

| 编号 | 场景 | 业务来源 | 边界维度 | 触发条件 | 被测对象 | 输入 | 预期输出 | 拦截层级 | 预期副作用 | 规则依据 | 优先级 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | copyInto 传入 null origin | BT-005 | 空与缺失 | origin 为 null | `BeanCopier.copyInto(origin, target)` | origin=null、target 实例 | 抛 `NullPointerException`，消息含 "origin" | 入口参数校验，不进入复制 | target 保持不变 | ai-BeanCopier §2 | P0 |
| EB-002 | copyInto 传入 null target | BT-005 | 空与缺失 | target 为 null | `BeanCopier.copyInto(origin, target)` | origin 实例、target=null | 抛 `NullPointerException`，消息含 "target" | 入口参数校验 | origin 保持不变 | ai-BeanCopier §2 | P0 |
| EB-003 | 来源无 public getter | BT-018 | 空与缺失 | 来源类仅有私有字段，无 public getter | `BeanCopier.copyInto(origin, target)` | `GetterlessSourceEntity`、`TargetBeanEntity{name="keep"}` | 返回原 target；name="keep" | 配对阶段无可用 getter，安全跳过 | target 保持不变 | README 复制范围表来源侧 | P1 |
| EB-004 | 目标无 setter | BT-019 | 空与缺失 | 目标类无符合识别规则的 setter | `BeanCopier.copyInto(origin, target)` | `SourceBeanEntity{name="alice"}`、`NoSetterTargetEntity{title="keep"}` | 返回原 target；title="keep" | 目标 setter 列表为空，安全跳过 | target 保持不变 | README 复制范围表目标侧 | P1 |
| EB-005 | 重建时 primitive 组件收到 null | BT-003 + BT-011 | 类型 / 极端值 | 目标 record 存在 primitive 组件，来源无匹配 getter 且无 converter | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `GetterlessSourceEntity`、`PrimitiveRecordTargetEntity.class` | 抛 `NullPointerException`（拆箱失败） | 组件传 null 后拆箱失败 | 不产生目标实例 | ai-BeanCopier §3.5 | P1 |
| EB-006 | 来源与目标完全无交集 | BT-003 | 名称冲突 / 缺失 | 来源组件名与目标组件名无任何交集 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `UnmatchedSourceEntity{label="only"}`、`RecordTargetEntity.class` | 返回新实例；name=null；age=null；city=null | 各组件均无匹配 getter，传 null | 不修改 origin | ai-BeanCopier §3.2、§3.5 | P1 |
| EB-007 | getter 同名重载消歧 | BT-012 | 名称冲突 | 来源同时存在 `getAge()` 与 `getAge(Integer)` | `BeanCopier.copyInto(origin, target)` | `OverloadedGetterSourceEntity{age=33}`、`TargetBeanEntity{age=1}` | 返回原 target；age=33；不抛异常 | 识别阶段仅收录无参 getter | target.age 被覆盖 | ai-BeanCopier §3.2 | P0 |
| EB-008 | setter 同名重载消歧 | BT-012 | 名称冲突 | 目标同时存在 `setName(String)` 与 `setName(String,String)` | `BeanCopier.copyInto(origin, target)` | `SourceBeanEntity{name="alice"}`、`OverloadedSetterTargetEntity{name="old"}` | 返回原 target；name="alice"；不抛异常 | 识别阶段仅收录单参 setter | target.name 被覆盖 | ai-BeanCopier §3.2 | P0 |
| EB-010 | 父子协变返回值同名 getter | BT-013 | 名称冲突 / 继承 | 父类声明 `Object getData()`，子类覆写为 `String getData()`；桥接入口按复制范围排除 | `BeanCopier.copyInto(origin, target)` | `ExtendedNameEntity{data="child-data"}`、`CovariantDataTargetEntity{data="old"}` | 返回原 target；data="child-data"（子类真实声明胜出） | 同名方法保留首个声明；桥接入口不进入视图 | target.data 被覆盖 | README 复制范围表排除桥接；ai-BeanCopier §3.1、§3.2、§5 | P0 |
| EB-011 | static getter/setter 不参与配对 | BT-012 | 权限 | 来源仅有 public static getName/setName | `BeanCopier.copyInto(origin, target)` | `StaticAccessorSourceEntity`、`TargetBeanEntity{name="old"}` | 返回原 target；name="old" | getter 识别阶段排除 static 方法 | target 保持不变 | README 复制范围表来源侧 | P1 |
| EB-012 | Record 存在额外大参数构造器 | BT-021 | 状态 / 构造路径 | 目标 record 除规范构造器外还有 public 双参构造器 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `SourceBeanEntity{name="canonical"}`、`WideCtorRecordTargetEntity.class` | 返回新实例；name="canonical"；不因额外构造器报错或走错路径 | 按组件类型序列选取规范构造器 | 不修改 origin | ai-BeanCopier §3.5 | P0 |
| EB-013 | primitive 组件精确匹配 | BT-003 | 类型 | 来源 getter 返回类型与目标 primitive 组件类型完全一致 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `IntValueSourceEntity{value=42}`、`PrimitiveRecordTargetEntity.class` | 返回新实例；value=42 | 严格匹配通过，正常重建 | 不修改 origin | ai-BeanCopier §3.2 | P1 |
| EB-014 | copyInto 传入 Record 实例 | BT-004 | 类型 | target 是 Record 实例 | `BeanCopier.copyInto(origin, target)` | `SourceBeanEntity{name="alice"}`、`RecordTargetEntity("old", 30, "sh")` 作为 target | 抛 `IllegalArgumentException`，消息含 "Record" 且含 `copy(origin, ...class)` | 入口校验抛异常 | record 实例保持不变 | README 复制范围表目标侧；ai-BeanCopier §2、§5 | P0 |
| EB-015 | copy 传入 null targetClass | BT-005 | 空与缺失 | targetClass 为 null | `BeanCopier.copy(origin, Class<T>)` | `SourceBeanEntity{name="alice"}`、targetClass=null | 抛 `NullPointerException`，消息含 "targetClass" | 入口参数校验 | origin 保持不变 | ai-BeanCopier §2 | P0 |
| EB-016 | copy 传入 null origin | BT-005 | 空与缺失 | origin 为 null | `BeanCopier.copy(origin, Class<T>)` | origin=null、`TargetBeanEntity.class` | 抛 `NullPointerException`，消息含 "origin" | 入口参数校验 | 不产生目标实例 | ai-BeanCopier §2 | P0 |
| EB-018 | Bean 目标仅有 public 有参构造器 | BT-006 | 类型 / 构造条件 | Bean 目标无无参构造器 | `BeanCopier.copy(origin, Class<T>)` | `SourceBeanEntity`、`PublicArgsOnlyBeanEntity.class` | 抛 `IllegalArgumentException`，消息含 "no-arg constructor" | 目标实例创建前校验失败 | 不产生目标实例 | ai-BeanCopier §2 | P0 |
| EB-019 | abstract 类目标 | BT-006 | 类型 | 目标是 abstract 类 | `BeanCopier.copy(origin, Class<T>)` | `SourceBeanEntity`、`AbstractBeanTargetEntity.class` | 抛 `IllegalArgumentException` | 目标实例化失败 | 不产生目标实例 | ai-BeanCopier §2 | P1 |
| EB-020 | interface 目标 | BT-006 | 类型 | 目标是 interface | `BeanCopier.copy(origin, Class<T>)` | `SourceBeanEntity`、`SetterInterfaceTarget.class` | 抛 `IllegalArgumentException` | 目标实例化失败 | 不产生目标实例 | ai-BeanCopier §2 | P1 |
| EB-021 | enum 目标 | BT-006 | 类型 | 目标是 enum | `BeanCopier.copy(origin, Class<T>)` | `SourceBeanEntity`、`EnumBeanTargetEntity.class` | 抛 `IllegalArgumentException` | 目标实例化失败 | 不产生目标实例 | ai-BeanCopier §2 | P1 |
| EB-022 | 包装 getter 与 primitive setter 严格不匹配 | BT-008 | 类型 | 来源 `Integer getValue()`，目标 `setValue(int)` | `BeanCopier.copyInto(origin, target)` | `BoxedValueSourceEntity{value=7}`、`PrimitiveSetterTargetEntity{value=0}` | 返回原 target；value=0（不做拆箱） | 配对阶段类型 `Class.equals` 失败，跳过 | target 保持不变 | README 配对过滤表；ai-BeanCopier §3.2 | P0 |
| EB-023 | 包装 getter 与 primitive Record 组件不匹配 | BT-008 | 类型 | 来源 `Integer getValue()`，目标组件类型为 `int` | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `BoxedValueSourceEntity{value=7}`、`PrimitiveRecordTargetEntity.class` | 抛 `NullPointerException` | 严格匹配失败后组件传 null，拆箱失败 | 不产生目标实例 | ai-BeanCopier §3.5 | P0 |
| EB-024 | 父子同名字段与同签名 getter | BT-013 | 名称冲突 / 继承 | 父子声明同名字段 data 与同签名 getData/setData | `BeanCopier.copyInto(origin, target)` | `HiddenFieldChildEntity{data="child"}`、`CovariantDataTargetEntity{data="old"}` | 返回原 target；data="child"（子类声明优先） | 同名方法保留首个声明 | target.data 被覆盖 | ai-BeanCopier §3.2、§5 | P1 |
| EB-025 | origin 与 target 为同一实例 | BT-001 | 状态 | origin 与 target 引用相同 | `BeanCopier.copyInto(origin, target)` | `SourceBeanEntity{name="alice", enabled=true}`，origin=target=同一实例 | 返回同一实例；name="alice"；age=null；enabled=true | 就地写逐属性自赋值，不产生异常 | 各属性保持原值 | ai-BeanCopier §3.3、INV-03 | P1 |
| EB-026 | 零组件 Record 目标重建 | BT-003 | 空与缺失 | 目标 record 无组件 | `BeanCopier.copy(origin, Class<T>)`（BEAN_TO_RECORD） | `SourceBeanEntity{name="alice"}`、`EmptyRecordTargetEntity.class` | 返回非 null 新实例 | 零组件计划直接调用无参规范构造器 | 不修改 origin | ai-BeanCopier §3.5 | P2 |
| EB-027 | Bean 目标仅有 private 无参构造器（可见性不限） | BT-006 | 权限 | Bean 目标唯一的无参构造器为 private | `BeanCopier.copy(origin, Class<T>)` | `SourceBeanEntity{name="alice"}`、`PrivateNoArgCtorBeanEntity.class` | 返回非 null 新实例；name="alice" | 无参构造器可见性不限，正常创建 | 不修改 origin | ai-BeanCopier §2 | P0 |
| EB-028 | registry 存在但无匹配 converter | BT-009 | 类型 / 缺失 | registry 非空但未注册所需类型对 | `BeanCopier.copyInto(origin, target, registry)` | `MismatchValueSourceEntity{name="alice", value="42"}`、`MismatchValueTargetEntity{name="old", value=50}`；注册 `String→String` 和 `Integer→Integer`，不注册 `String→Integer` | 返回原 target；name="alice"；value=50 | 类型不匹配且查表未命中，跳过 | value 保持原值 | ai-Converter §3、§4 | P1 |
| EB-029 | converter 内部抛 RuntimeException | BT-009 + BT-010 | 异常路径 | 注册的 converter 内部抛 `IllegalStateException("boom")` | `BeanCopier.copyInto(origin, target, registry)` | `MismatchValueSourceEntity{name="alice", value="42"}`、`MismatchValueTargetEntity{name="old", value=50}`；converter 恒抛异常 | 抛 `IllegalStateException`，消息为 "boom" | converter 执行时异常原样传播 | 异常前已写入的属性不回滚 | ai-Converter §8；ai-BeanCopier §2 | P1 |
| EB-030 | converter 返回 null（就地写） | BT-009 + BT-010 | 空与缺失 | converter 恒返回 null | `BeanCopier.copyInto(origin, target, registry)` | `MismatchValueSourceEntity{name="alice", value="42"}`、`MismatchValueTargetEntity{name="old", value=50}` | 返回原 target；name="alice"；value=50 | converter 返回 null 时跳过 setter | value 保持原值 | ai-Converter §4 | P1 |
| EB-031 | copyInto + registry + Record 目标 | BT-004 | 类型 | target 为 Record 实例，且 registry 非空 | `BeanCopier.copyInto(origin, target, registry)` | `SourceRecordEntity("alice", 25, true, "extra")`、`RecordTargetEntity("old", 30, "bj")` 作为 target；注册 `String→String` | 抛 `IllegalArgumentException`，消息含 "Record" 且含 `copy(origin` | 入口校验抛异常，Registry 不改变拦截 | record 实例保持不变 | ai-BeanCopier §2、§5 | P0 |
| EB-032 | Registry.register(null) | ai-Converter 设计规范 | 空与缺失 | 注册 null converter | `ConverterRegistry.register(Converter)` | converter=null | 抛 `NullPointerException`，消息含 "converter must not be null" | 注册入口参数校验 | Registry 无变化 | ai-Converter §2 | P1 |
| EB-033 | Registry.registerAll(null) | ai-Converter 设计规范 | 空与缺失 | converters 列表为 null | `ConverterRegistry.registerAll(List<Converter>)` | converters=null | 抛 `NullPointerException`，消息含 "converters must not be null" | 批量注册入口参数校验 | Registry 无变化 | ai-Converter §2 | P1 |
| EB-034 | empty() 单例上调用 register | ai-Converter 设计规范 | 状态 | 在不可变空 Registry 上注册 | `ConverterRegistry.register(Converter)` | `ConverterRegistry.empty()` + `Converter.of(String.class, Integer.class, Integer::parseInt)` | 抛 `UnsupportedOperationException` | 写入不可变容器 | 空单例仍为空 | ai-Converter §2 | P2 |
| EB-035 | Converter.of 参数 null 校验 | ai-Converter 设计规范 | 空与缺失 | 三个参数分别传 null | `Converter.of(Class, Class, Function)` | ① `Converter.of(null, Integer.class, Integer::parseInt)`；② `Converter.of(String.class, null, Integer::parseInt)`；③ `Converter.of(String.class, Integer.class, null)` | 三次调用均抛 `NullPointerException`，消息分别指明哪个参数 null | 工厂入口参数校验 | 无 | ai-Converter §1 | P1 |
| EB-036 | Registry.register 时 converter.getKey() 返回 null 或内部字段为 null | ai-Converter 设计规范 §2 | 空与缺失 | 手动构造 Converter 使 `getKey()` 返回 null，或 `getKey()` 返回的 ConverterKey 内部 fromType/toType 为 null | `ConverterRegistry.register(Converter)` | ① `getKey() == null`；② `ConverterKey(null, Integer.class)`；③ `ConverterKey(String.class, null)` | 三种情况均抛 `IllegalArgumentException`，消息指明 key 为空或 fromType/toType 为空 | 注册入口对 converter.getKey() 与 ConverterKey 字段做非空校验 | Registry 无变化 | ai-Converter §2 | P1 |
| EB-037 | Registry.registerAll 列表含 null 元素 | ai-Converter 设计规范 §2 | 空与缺失 | `registerAll(List)` 列表中存在 null 元素 | `ConverterRegistry.registerAll(List<Converter>)` | `Arrays.asList(Converter.of(String.class, Integer.class, Integer::parseInt), null)` | 抛 `NullPointerException`，消息含 "converter must not be null" | 逐个注册时复用 register() 的 null 校验 | Registry 保留之前注册的元素，新列表前半部分已注册，后半部分因异常未注册 | ai-Converter §2 | P1 |
| EB-038 | is-getter 与 get-getter 并存时 get 被遮蔽 | BT-007 | 名称冲突 | 来源同时存在 `boolean isActive()` 返回 true 与 `boolean getActive()` 返回 false | `BeanCopier.copyInto(origin, target)` | `DualBooleanGetterSourceEntity`（isActive=true, getActive=false）、`BooleanBeanTargetEntity{active=false}` | 返回原 target；active=true（is 前缀胜出，get 前缀被遮蔽） | 配对查找顺序 is 优先于 get | target.active 被覆盖为 isActive 返回值 | README 配对过滤表；ai-BeanCopier §3.2、INV-06 | P0 |
| EB-039 | 非 public getter 不参与配对 | BT-012 | 权限 | 来源仅有 protected / 包私有 / private 的取值入口与一个 public getter | `BeanCopier.copyInto(origin, target)` | `NonPublicGetterSourceEntity{name="alice", age=20, enabled=true, note="x"}`、`TargetBeanEntity{name="old", age=0, enabled=false, note=""}` | 返回原 target；name="alice"；age=0；enabled=false；note="" | 取值入口视图按 public 过滤，非公开入口不进入视图 | target 仅 name 被覆盖 | README 复制范围表来源侧 | P0 |
| EB-040 | 非 public setter 不参与配对 | BT-019 | 权限 | 目标仅有 protected / 包私有 / private 的写入入口与一个 public setter | `BeanCopier.copyInto(origin, target)` | `SourceBeanEntity{name="alice", age=20, enabled=true}`、`NonPublicSetterTargetEntity{name="old", age=0, enabled=false, note=""}` | 返回原 target；name="alice"；age=0；enabled=false；note="" | 写入入口视图按 public 且单参过滤 | target 仅 name 被覆盖 | README 复制范围表目标侧 | P0 |
| EB-041 | 带 registry 时父子类类型对不命中 | BT-020 | 类型 / 缺失 | registry 非空但只登记了 `Object→Object`，当前属性为 `String→Number` 且类型不等 | `BeanCopier.copyInto(origin, target, registry)` | `MismatchValueSourceEntity{name="alice", value="42"}`、`SubTypeValueTargetEntity{value=0}`；注册 `Object→Object` 返回 99 | 返回原 target；value=0（未命中精确类型对且类型不匹配，跳过） | 执行期按 `(String, Number)` 查表未命中 | target.value 保持原值 | ai-Converter §3、§4、§8 | P1 |
| EB-042 | 重建路径 converter 异常原样传播 | BT-020 | 异常路径 | 重建时命中的 converter 内部抛 `IllegalStateException("rebuild-boom")` | `BeanCopier.copy(origin, Class<T>, registry)`（BEAN_TO_RECORD） | `SourceBeanEntity{name="alice"}`；注册 `String→String` 恒抛异常；`RecordTargetEntity.class` | 抛 `IllegalStateException`，消息为 "rebuild-boom" | converter 执行时异常原样传播，不包装 | 不产生目标实例；不修改 origin | ai-Converter §1、§8 | P1 |
| EB-043 | 无 getter 的 public 字段不复制 | BT-018 | 名称冲突 / 缺失 | 来源仅有 public 字段与被遮蔽字段，无对应取值入口 | `BeanCopier.copyInto(origin, target)` | `PublicFieldSourceEntity{name="alice"}`、`TargetBeanEntity{name="old"}` | 返回原 target；name="old" | 来源视图不读字段，配对阶段无可用入口 | target 保持不变 | README 复制范围表来源侧 | P0 |
| EB-044 | Object 声明方法不参与复制 | BT-012 | 名称冲突 / 缺失 | 来源无业务取值入口，仅基础根类型通用方法；目标存在同名写入入口 | `BeanCopier.copyInto(origin, target)` | `ObjectOnlySourceEntity`、`ObjectMethodTargetEntity{toString="old", name="keep"}` | 返回原 target；toString="old"；name="keep" | 来源视图排除声明类为基础根类型的方法 | target 保持不变 | README 方法访问范围 / 复制范围表来源侧 | P1 |
| EB-045 | 继承来源在计划命中后，来源值为 null 仍跳过转换 | BT-014 | 空与缺失 / 继承 | 同一类型对的计划已缓存，次轮来源同名属性为 null，且 registry 注册了该属性的转换器 | `BeanCopier.copyInto(origin, target, registry)` | 同一个 registry（注册 `String→String` 为大写）；首轮 `ExtendedNameEntity{id=7, name="child"}`、次轮 `ExtendedNameEntity{id=7, name=null}`；`IdNameTargetEntity{id=0, name="old"}` | ① 返回原 target；name="CHILD"；id=7（父类 getter 参与配对）；② name="old"（null 跳过转换与写入）；id=7 | 执行期 null 检查跳过 converter | 次轮 target.name 保持原值 | ai-BeanCopier §3.2、§3.5、INV-07；ai-Converter §4 | P1 |
| EB-046 | 两个非空 registry 交替使用不串场 | BT-014 | 状态 / 缓存热切换 | 同一类型对连续多轮交替使用两个不同的非空 registry | `BeanCopier.copyInto(origin, target, registry)` | `SourceBeanEntity{name=" alice "}`；三个 `TargetBeanEntity`；A 注册 `String→String` 为 `String::toUpperCase`，B 注册同键为 `String::trim` | 三轮依次 A / B / A：① name=" ALICE "；② name="alice"；③ name=" ALICE " | 执行期按当次 registry 查表，计划不含转换结果 | 三个 target 各自只反映本轮配置 | ai-BeanCopier §3.4、INV-07；ai-Converter §5 | P1 |
| EB-047 | 同一类型对在无 registry / 有 registry 之间切换，类型化入口与 Object 路径结果一致 | BT-022 | 状态 / 缓存热切换 | 类型化入口与 registry 转换共用同一份缓存计划 | `BeanCopier.copyInto` / `BeanCopier.copyInto(..., registry)` | `IntValueSourceEntity{value=7}`；三个 `PrimitiveSetterTargetEntity`；第二轮 registry 注册 `int.class → int.class` 加一 | 同一类型对三轮：无 registry / 有 registry / 无 registry | ① value=7；② value=8；③ value=7 | 计划缓存不因 registry 变化改变结果口径；类型化快路径只在无 registry 时生效 | 三个 target 各自只反映本轮规则 | ai-BeanCopier §3.4、INV-07、INV-10 | P1 |

| EB-048 | 目标为 JDK 公开类本身（`ArrayList`） | BT-023 | 空与缺失 | 目标类无任何可配对属性，仅继承 JDK 成员 | `BeanCopier.copy(origin, Class<T>)` | `JdkChildArrayListSourceEntity{name="alice"}`、`ArrayList.class` | 返回非空实例，内容为空 | 目标侧无 setter，配对为空；继承成员不参与配对 | 不修改 origin | core 成员访问范围（public 模式字节码优先，失败回退 `publicLookup` 句柄） | P1 |
| EB-049 | 主动清空计划缓存后复制能力不变 | BT-024 | 状态 / 缓存生命周期 | 同一类型对已建立计划，调用 `clearCaches()` 清空并重复清理 | `BeanCopier.clearCaches()` → `BeanCopier.copy` / `copyInto` | `SourceBeanEntity{name="alice"}`、`TargetBeanEntity.class`、`TargetBeanEntity` 实例 | ① 清空前复制 name="alice"；② 连续两次清空不报错；③ 清空后复制 name="alice"；④ 清空后 `copyInto` 同样生效 | 清空只丢弃计划，下次调用按需重建 | 缓存条目被移除，复制结果不变 | ai-BeanCopier §3.4、README 复制入口表 | P1 |

---

## 三、镜像文件与例外登记

| 文件 | 承载用例 |
| :--- | :--- |
| `BeanCopierTest.java` | FT-001 ~ FT-046 |
| `BeanCopierTest.java` | FT-001 ~ FT-051 |
| `BeanCopierBoundaryTest.java` | EB-001 ~ EB-008、EB-010 ~ EB-016、EB-018 ~ EB-049 |
| `scenario/BeanCopierConcurrencyScenarioTest.java` | DF-001 ~ DF-004（见场景测试用例文档） |

例外登记：

1. 本文件只覆盖 `BeanCopier` 镜像测试；并发场景见 `BeanCopier场景测试用例.md`。
2. 转换器 API 的注册与工厂边界由本文件 EB-032 ~ EB-037 承载，不另设独立用例文档。
3. FT-044 是计划缓存首次构建的并发验证，按计划缓存用例编号登记为 FT，不并入场景测试。
