# ByteBeanMemberResolver 设计规范（ai 层）

## 1. 依据与范围

- 契约来源：[`README.md`](../../../README.md) 的「ByteBean 成员访问范围说明」与「调用模型」。本文件规定解析器的准入、排序与元数据口径，下游按结果直接建索引。
- 不覆盖：invoker 的执行与异常、策略回退、缓存生命周期、索引查询命名；这些由 [`ai-访问器设计规范.md`](./ai-访问器设计规范.md) 承载。
- README 未声明的类级入参校验、同一声明类内的排序实现等，在本文件标为「实现细化」，集中在 §5。
- 定位：`ByteBeanMemberResolver` 位于 `core.internal.support`，不属 README 契约，标注 `@Internal`；跨模块调用仅限本仓库内的 `bytebean-extensions`（成员视图准入复用同一来源），外部调用方不应依赖其签名。

## 2. 公共入口与调用模型

| 入口 | 输入 | 输出 | 职责 |
| :--- | :--- | :--- | :--- |
| `resolveFields(Class<?>)` | 目标类 | `List<FieldAccessMeta>` | 收集可访问实例字段，标记可写性，排序 |
| `resolveMethods(Class<?>)` | 目标类 | `List<MethodAccessMeta>` | 收集可访问实例方法，标记可调用，排序 |
| `resolveConstructors(Class<?>)` | 目标类 | `List<ConstructorAccessMeta>` | 校验类可构造，收集目标类声明的构造器，排序 |

- 三个入口统一消费 `ReflectUtil` 的反射视图：字段取 `getFields`（父子同名字段全量保留），方法取 `getMethods`（按「返回类型 + 方法名 + 参数类型」去重、子类优先），构造器取 `getConstructors`（目标类自身声明的全部）。core 的额外过滤（`static`、`Object` / `Record` 声明的方法、不可构造类型）在视图之上完成，见 §3。不在解析阶段判断下游 invoker 能否成功取得访问权。
- 空列表是合法结果：表示该类在对应域没有可访问成员，聚合层据此返回空 `Optional`。
- `targetClass == null` 抛 `NullPointerException`；primitive、void、数组类型抛 `IllegalArgumentException`（实现细化，见 §5）。
- 解析器无状态，同一目标类重复调用应产生相同顺序和内容的列表。
- 三个入口的解析结果按目标类直接用弱键弱值 Caffeine 缓存，返回**不可变列表**供多个下游共享（实现细化，见 §5）；调用方只读，不得依赖实例身份（条目回收后重建得到新的列表对象），也不得修改列表内容。
- 类级校验先于缓存命中：`null` / primitive / void / 数组的异常与是否已缓存无关，每次调用都重新判定；`resolveConstructors` 的接口 / abstract / enum 分类结果按 Class 弱键缓存，但**异常实例不缓存**——每次调用都新建异常，类型、消息与抛出时机保持一致。
- 解析规模受上限保护（实现细化，见 §3.6）：继承链深度、单域成员数超过上限即拒绝解析，正常 Bean 不受影响。

## 3. 领域规则

### 3.1 准入总则

- 依据 README：索引按类结构排序——子类声明在前、父类声明在后；同一声明类内可写字段在前、`final` 字段在后，各自按字段类型分组，组内按视图顺序。
- 依据 README：覆盖当前类及继承链上的实例成员，不受 `private` / 包私有可见性限制。
- 字段：父子同名字段不构成覆盖，两份都保留；方法：按签名（返回类型 + 方法名 + 参数类型）去重、子类优先，父类同签名那份不入索引（README）。
- 同一 `Method` / `Field` / `Constructor` 对象只出现一次（对象去重为实现细化）。

### 3.2 字段

| 范围 | 准入 | 可写 | 依据 |
| :--- | :--- | :--- | :--- |
| 当前类 / 父类：`public` / `protected` / 包私有 / `private` 实例字段 | ✅ | ✅ | README |
| `final` 实例字段 | ✅（读） | ❌ | README |
| `static` 字段 | ❌ | ❌ | README |
| synthetic（编译器合成）字段 | ✅ | ✅ | README「放开」 |

- 元数据：`final` 字段标记 `writable=false`，其余标记 `writable=true`；`transient` 不做特殊处理。
- 排序：声明类层级升序（目标类为 0）→ 可写性（可写在前）→ 字段类型段位（`byte` 0、`short` 1、`int` 2、`long` 3、`float` 4、`double` 5、`boolean` 6、`char` 7、引用类型 8）→ 视图顺序（README）。该顺序使同一声明类内 `final` 字段连续排在尾部、同类型字段各自连续，供字段字节码写入器按索引区间分派（见 [`../算法/Field字节码算法.md`](../算法/Field字节码算法.md)）。
- 视图顺序即原始反射视图中同声明类成员的相对顺序，最后一键不设显式比较器（`List#sort` 稳定排序）：JDK 反射成员数组是类加载期快照，同进程内重建顺序一致；字段快照实际等于 class 成员表顺序，方法与构造器快照由 JVM 重排、不承诺等于源码声明顺序。索引只在当前 JVM 进程内产生与消费，不承诺跨进程一致，因此不读取 class 文件、无回退逻辑（实现细化）。

### 3.3 方法

| 范围 | 可索引 / 可调用 | 依据 |
| :--- | :--- | :--- |
| 当前类 / 父类：`public` / `protected` / 包私有 / `private` 实例方法 | ✅ | README |
| 与子类返回类型、方法名、参数类型完全相同的父类方法 | ❌ | README |
| `static` 方法 | ❌ | README |
| `Object` / `Record` 声明的方法 | ❌ | README |
| synthetic 方法、桥接（bridge）方法 | ✅ | README「放开」 |

- `Object` / `Record` 声明的方法一律不入索引（规则性排除：JDK 基础契约方法随继承重复出现且无业务语义），不随模块开放度或 `--add-opens` 等运行参数改变（README）；子类自行覆写的按普通方法处理（README）。
- `final` / `abstract` / `native` 不做额外过滤；收录的方法标记 `invokable=true`。
- 按签名去重、子类优先：父类方法的返回类型、方法名、参数类型与子类方法完全相同时只保留子类声明；按父类签名调用改用父类自身访问器，对子类实例调用同样分派到子类实现（README）。
- 排序：声明类层级升序（子类在前）→ 同类内视图顺序（README）。

### 3.4 构造器

| 范围 | 可索引 / 可创建 | 依据 |
| :--- | :--- | :--- |
| 当前类：`public` / `protected` / 包私有 / `private` 构造器 | ✅ | README |
| 父类任意权限构造器 | ❌（构造器不继承） | README |
| 接口、abstract 类、enum 类构造器 | ❌；`of()` 抛 `IllegalArgumentException`，消息给出准确类型说明 | README |
| synthetic 构造器 | ✅ | README「放开」 |
| 非 `static` 内部类构造器 | ✅；调用时需多传一个外部类实例 | README「放开」 |

- 只从目标类自身声明的构造器建立索引，不向父类链扩展。
- 排序按类结构口径：同类内按视图顺序（README），无参构造器不享有特殊排序。

### 3.4.1 不可构造类型消息

拒绝消息模板为 `ByteBean constructor resolver does not support target class: <全限定名> (<类型说明>)`，类型说明按实际形态取三者之一：`interface has no usable constructor`、`abstract class has no usable constructor`、`enum instantiation is forbidden by JVM`。

判定顺序固定为 enum → 接口 → abstract 类：`enum` 常量类若含抽象方法同时带 `abstract` 修饰符，接口也带 `abstract` 修饰符，故先按 enum、再按接口分类，其余 `abstract` 类才归入第三类。三类的消息不得互相复用措辞。

### 3.5 校验与过滤落点

| 层级 | 入口 | 条件 | 结果 | 依据 |
| :--- | :--- | :--- | :--- | :--- |
| 校验 | 三个入口 | `targetClass == null` | `NullPointerException` | 实现细化 |
| 校验 | 三个入口 | primitive、void、数组 | `IllegalArgumentException` | 实现细化 |
| 校验 | `resolveConstructors` | 接口、abstract 类、enum 类 | `IllegalArgumentException`，消息按目标类形态给出准确类型说明 | README（`of()` 阶段失败的实现落点） |
| 校验 | 三个入口 | 继承链深度超过 128 层 | `IllegalArgumentException`，消息 `ByteBean resolver limit exceeded: <类名> (hierarchy depth exceeds 128)` | 实现细化 |
| 校验 | 三个入口 | 单域成员数超过 10000 | `IllegalArgumentException`，消息 `ByteBean resolver limit exceeded: <类名> (member count <n> exceeds 10000)` | 实现细化 |
| 过滤 | `resolveFields` | `static` 字段 | 跳过 | README |
| 过滤 | `resolveMethods` | `static` 方法 | 跳过 | README |
| 过滤 | `resolveMethods` | `Object` / `Record` 声明的方法 | 跳过 | README |
| 过滤 | `resolveMethods` | 与子类签名（返回类型 + 方法名 + 参数类型）完全相同的父类方法 | 跳过 | README |
| 过滤 | `resolveConstructors` | 父类构造器 | 不收集 | README |

### 3.6 解析规模防护

不受信的 `Class`（自定义 `ClassLoader`、极深继承链、海量成员）不得放大内存与解析成本，上限如下（实现细化，正常 Bean 不会触达）：

| 防护项 | 上限 | 超限行为 |
| :--- | :--- | :--- |
| 继承链深度 | 128 层（含目标类自身） | 三个入口均抛 `IllegalArgumentException`，在读取反射视图之前拒绝 |
| 单域成员数 | 10000（目标类及继承链原始反射视图合计） | 对应入口抛 `IllegalArgumentException`，在建立元数据之前拒绝 |

消息前缀统一为 `ByteBean resolver limit exceeded: `，后接目标类全限定名与超限项说明。

## 4. 不变量

| 编号 | 约束 |
| :--- | :--- |
| INV-01 | README 是成员准入的唯一契约；实现细化不得新增 README 未声明的准入行为 |
| INV-02 | 解析结果是索引空间的唯一事实来源；下游不得重新执行成员准入判断 |
| INV-03 | 按 README 应入索引的成员全部出现，应排除的成员全部不出现 |
| INV-04 | 顺序遵循「子类声明在前、父类声明在后、同类内可写性 → 字段类型 → 视图顺序」；顺序变更必须同步索引相关用例与字段字节码写入器 |
| INV-05 | `private` 成员与 `private` 构造器在解析阶段与其他权限一视同仁 |
| INV-06 | 构造器列表不包含父类构造器 |
| INV-07 | 列表内同一反射成员对象只出现一次；字段父子同名属于不同对象、两份都保留，方法父子同签名按签名去重只留子类一份 |
| INV-08 | 同一目标类重复调用同一入口，返回顺序与内容一致 |
| INV-09 | 同一目标类的解析结果按类缓存并返回不可变列表；缓存命中不得改变 INV-03 / INV-04 / INV-07 / INV-08 的任何一项。不可构造分类结果可缓存，但异常实例不得缓存，重抛必须新建异常且类型、消息、时机一致 |
| INV-11 | 解析规模防护超限必须显式拒绝，不得静默截断成员清单（成员数、继承链深度） |

## 5. 实现细化与契约差异

| 项 | README | 当前实现 | 性质 | 处理 |
| :--- | :--- | :--- | :--- | :--- |
| 同一声明类内排序 | 可写性 → 字段类型 → 视图顺序 | 类型段位固定为八种基本类型加引用类型；最后一级沿用原始反射视图同类成员相对顺序（类加载快照，同进程稳定） | README 契约 | 保留 |
| 字段 synthetic | 可读、可写 | 按普通实例字段收录；若同时 `final` 则只读 | README 契约 | 保留 |
| 方法 synthetic / 桥接 | 可索引、可调用 | 按普通实例方法收录 | README 契约 | 保留 |
| 方法域原始视图 | 按签名（返回类型 + 方法名 + 参数类型）去重、子类优先 | 仍自行沿继承链收集并保留父子同签名方法 | README 契约（代码未对齐） | 改为消费 `ReflectUtil.getMethods`，删除自建的收集方法 |
| 构造器 synthetic | 可索引、可创建 | 按普通构造器收录 | README 契约 | 保留 |
| 非 `static` 内部类构造器 | 可索引、可创建，调用时多传外部类实例 | 按普通构造器收录，不再过滤外部实例首参 | README 契约 | 保留 |
| 类级入参校验 | 未声明 | `null` 抛 `NullPointerException`；primitive / void / 数组抛 `IllegalArgumentException` | 实现细化 | 保留 |
| 同一反射对象重复 | 未声明 | 只保留首次出现 | 实现细化 | 保留 |
| 解析结果缓存与列表可变性 | 未声明 | 按目标类用弱键弱值 Caffeine 缓存解析结果；装配链末端以 `Stream#toList()` 冻结，返回不可变列表；条目可被 GC 提前回收，重建结果与原值顺序与内容一致；调用方只读，不依赖实例身份 | 实现细化 | 保留 |
| 不可构造分类结果 | 未声明 | 接口 / abstract / enum 的原因字符串按 Class 弱键缓存（值为字符串，不引用 Class），异常实例每次新建 | 实现细化 | 保留 |
| 解析规模防护 | 未声明 | 继承链深度 128、单域成员数 10000，见 §3.6 | 实现细化 | 保留 |

## 6. 测试文档

功能与边界用例见 `../测试用例/ByteBeanMemberResolver测试用例.md`。用例预期以 README 与本文件为准，不得用测试现状反向改写契约。
