# core 设计规范

core 提供按索引读写字段、调用方法、创建对象的能力，由三部分构成：访问器负责对外执行，成员解析负责决定"哪些成员归 ByteBean 管、按什么顺序编号"，体积预算评分负责在生成字节码之前判断值不值得生成。本文件是 core 领域唯一规范：对外行为以 [`../../使用说明.md`](../../使用说明.md) 为契约来源，本文件承载执行规则、决策取舍与不变量。

## 1. 依据与范围

- 契约来源：[`../../使用说明.md`](../../使用说明.md) 的「调用模型」「缓存与生命周期」「索引查询方法命名规则」「成员访问范围」「异常契约」。
- 本文件是 core 领域唯一规范，覆盖三部分：

| 部分 | 承载 | 章节 |
| :--- | :--- | :--- |
| 访问器 | 三域索引、路由、执行、回退与异常落点 | §2.1–§2.5、§3.1–§3.4 |
| 成员解析 | 成员准入、排序、元数据与解析规模口径 | §2.6、§3.5 |
| 预算评分 | 体积预算估算公式、常量剖面与降级阈值 | §2.7、§3.6 |

- 不覆盖：字节码算法细节（分片实现、成本估算、叶子签名、兜底策略）见 [`../算法/访问器字节码算法.md`](../算法/访问器字节码算法.md)，本文件只消费其结论。
- 预算评分是 core 内部降级判断工具，使用说明 未声明其对外入口；本文件不为其新增对外行为，只约束内部实现与校验。
- 使用说明 未声明的索引查询细节、生成管线、参数上限处理、类级入参校验、排序实现、缓存结构与解析规模上限标为「实现约定」/「实现细化」，集中在 §6。

## 2. 公共入口与调用模型

### 2.1 访问器：分层与接口

| 层级 | 职责 | 成员范围 |
| :--- | :--- | :--- |
| 基础 invoker | 单类声明成员的读写 / 调用 / 实例化 | 仅 `declaringClass == targetClass`（构造器域即目标类自身） |
| 聚合 `Accessors` | 统一索引、查询、路由与索引转换、策略选择、按类缓存 | 目标类 + 继承链成员（构造器域无跨类扩展） |

**为什么分两层**：基础层只服务目标类自己声明的成员，索引从 0 连续编号，因此能做得最快，但它不认识父类。聚合层补上继承链：把父类成员合进同一张统一索引表（构造器域除外），负责查询、按声明类路由、索引转换、策略选择与回退，并按目标类缓存。调用方只接触聚合层：先取回访问器、再查询索引、按索引访问。

接口分层（实现约定）：公开接口 `MethodInvoker` / `FieldInvoker` / `ConstructorInvoker` 只由聚合 `Accessors` 实现，索引语义为统一索引；机制接口 `MethodInvoker` / `FieldInvoker` / `ConstructorInvoker` 只由基础 invoker 与生成的隐藏类实现，索引语义为声明类局部索引。两组接口不互相继承，`Accessors` 与基础实现互不可赋值；统一索引 → 局部索引只在聚合层映射一次。

代价是这些接口被密封，调用方无法自行实现或替换实现，新增能力只能以默认方法追加——换来的是基础实现不会被误当成公开入口使用。

### 2.2 访问器：入口、缓存与失败形态

- 三个聚合工厂入口：`FieldAccessors.of(Class<?>)`、`MethodAccessors.of(Class<?>)`、`ConstructorAccessors.of(Class<?>)`，均返回 `Optional<访问器>`；调用方以 `get()` / `orElseThrow(...)` / `orElse(...)` 取值，空结果的处理方式由调用方决定。
- 空 `Optional` 仅表示访问器最终创建失败，或按访问器规则目标类无可访问成员（使用说明）；解析列表为空、基础路径失败且无可用回退均归入此语义。
- 使用说明：索引可由调用方缓存复用；访问器按目标类缓存、条目随类卸载回收，内部依赖已封装，不向调用方传递第三方缓存依赖。不承诺跨实现或跨版本重复 `of` 返回同一实例，不提供手动失效、容量调整或过期入口。
- 聚合层缓存（实现约定）：三个聚合工厂按目标类直接持 Caffeine `Cache<Class<?>, Optional<访问器>>`，`weakKeys().weakValues()`，`get(key, loader)` 对同一 Class 的首次构建原子执行；条目无强引用时随 GC 回收，不阻止 Class 卸载。
- 缓存结构（实现约定）：持有 `Field` / `Method` 的重对象缓存由各使用点直接持 shaded Caffeine `Cache<Class<?>, …>`，统一 `weakKeys().weakValues()`。`ClassValue` 只用于两类：`AccessCapability` 等只含 `String` / `int` / `enum` 的小元数据；三个生成器的生成结果——值为生成类（或其失败标记），只被目标 Class 自身引用，随 Class 卸载回收。`ClassValue` 不保证并发首次只计算一次，重复构建的生成类被丢弃，对外「同一 Class 只定义一个生成类」仍由基础 invoker 工厂缓存的首次构建原子性保证。
- 重建一致性（实现约定）：条目被 GC 回收后按同源规则重建，重建结果的成员集合、顺序、索引、查询结果与调用行为与旧值一致，仅对象身份不保证。
- 基础层六个 invoker 工厂均按目标类直接持弱键弱值 Caffeine 缓存（实现约定），条目存活期间复用同一实例，弱值被回收后按需重建；返回类型为机制层接口 `Raw*`：
  - 三个字节码工厂 `FieldByteCodeInvoker.of` / `MethodByteCodeInvoker.of` / `ConstructorByteCodeInvoker.of`：返回访问器实例，生成失败返回 null，不以 `Optional` 包装；缓存中以空 `Optional` 记录失败。字段域与方法域返回生成类实例本身（工厂非访问器、无委托层），构造器域保留委托壳。
  - 三个回退工厂 `FieldVarHandleInvoker` / `MethodHandleInvoker` / `ConstructorHandleInvoker`：`of(Class)` 返回访问器实例、构建失败抛异常；`tryOf(Class, boolean publicOnly)` 构建失败返回 null，供聚合层按失败处理；构造器域另有 `tryOf(Class)` 供私有视图回退使用。均直接缓存实例、无空 Optional。public / private 两种视图各用一份独立缓存，避免同一 Class 的两种视图互相顶替。
- 使用说明：字节码 invoker 创建失败，或降级评分超过阈值导致创建失败时，回退到等价 JDK handle 实现（字段为 VarHandle，方法 / 构造器为 MethodHandle），调用方 API 不变。字段回退由聚合层按基础 invoker 返回值触发；方法 / 构造器同理。
- 访问能力分档（实现约定，`core.internal.support.utils.AccessCapability`）：`PRIVATE` = 取得私有访问权，全部实例成员可访问；`PUBLIC_ONLY` = 无私有访问权但声明类可公开访问，只访问 public 成员；`NONE` = primitive、数组、隐藏类与不可公开访问的非 public 类。探测结果只含 enum，用 `ClassValue` 缓存。探测首次失败时（模块路径下 core 未读取目标模块）先由 core 调用 `Module.addReads` 补一条到目标模块的读边再重试一次；读边只补模块可见性，私有访问权仍由目标模块的 `--add-opens` 决定，可访问范围不因此扩大（[`../../工程规范.md`](../../工程规范.md) §4.3）。
- 成员过滤与路由（实现约定）：三个聚合工厂在分配统一索引前按成员声明类的档位裁剪——`PRIVATE` 声明类全部保留，`PUBLIC_ONLY` 声明类只保留 `isUsable` 成员（字段：public 且类型可公开访问；方法 / 构造器：public、签名类型可公开访问且 `publicLookup` 能取到句柄），`NONE` 声明类全部排除；目标类整体为 `NONE` 时直接返回空 Optional。裁剪后统一索引从 0 重新连续分配，成员相对顺序不变；局部索引映射必须用同一过滤谓词重建。字节码路径按档位分两种模式：`PRIVATE` 声明类用 NESTMATE 模式（可访问全部实例成员），`PUBLIC_ONLY` 声明类用 public 模式（非 NESTMATE，只发射 `isUsable` 成员）；两种模式都先于句柄尝试，失败才回退句柄工厂（PRIVATE：字段 / 方法用 `of`，构造器用 `tryOf(Class)`；PUBLIC_ONLY：用 `tryOf(..., true)`）。public 模式的成员源必须与聚合层、局部索引映射完全同源（同一 `isUsable` 谓词、同一解析顺序），且必须全量发射：发射条目数不等于裁剪后条目数时返回失败，不得返回缺条目的生成类。
- 单声明类失败不中止构建（实现约定）：某声明类的基础 invoker 或其声明类内局部索引缺失时，跳过该声明类的成员并继续处理其余成员，不得抛出 `IllegalStateException`；全部成员被跳过时才返回空 Optional。这样 DTO 继承 / 实现 JDK 类型时，子类自有成员不会因某个 JDK 声明类不可用而一起丢失。
- 聚合层与基础层不暴露可变状态；索引表、成员名表、参数类型表、invoker 数组在构建期确定，其后只读。三个聚合访问器还在构建期把「名称 → 成员槽位」建为只读哈希视图，槽位内固化类型 / 返回类型 / 统一索引（构造器域按参数个数分桶），供 §2.3 的查询入口零反射回调地完成匹配（实现约定）。
- `MethodGroup` 的全局视图与单声明类局部视图均按类直接持弱键弱值 Caffeine 缓存（值内的 `Method` 反向强引用声明类，弱值不阻止卸载）；索引空间在条目存活期内不变，条目回收后按同源规则重建，不承诺实例身份；缓存实现下沉在 `MethodGroup` 自身，聚合层与基础层只消费返回结果（实现约定）。

**缓存、权限与空结果的取舍**：可访问范围取决于运行时模块开放度，因此同一段代码在不同启动参数下看到的索引可能不同。取得私有访问权时全部实例成员可用；拿不到时只剩 public 成员，非 public 成员既不进索引也不会被尝试访问。拿不到私有访问权时仍会优先生成只访问 public 成员的字节码，生成失败才回退句柄，这类目标因此不必承担句柄调用的固定开销。普通 Bean 的热路径与索引顺序不受影响。隐藏类等整体不可访问的目标直接得到空结果，不抛访问异常。

"目标类没有可访问成员"与"生成失败"必须分开：前者是聚合层的正常空结果，后者是基础层的失败信号，会触发回退。对外只暴露空结果，不泄漏访问异常。

### 2.3 访问器：查询与执行模型

- 使用说明 命名规则：查询入口为 `<方向>indexOf<维度>`，域由所在类承担；方向仅字段域取 `getter` / `setter`；维度取 `Name` / `NameAndType` / `NameAndParams` / `NameAndReturnType` / `Params` / `Field` / `Method` / `Constructor`。
- 维度必填，同一方法名不靠重载区分维度；方法域与构造器域的查询默认含参数类型维度，`NameAndReturnType` 追加返回类型约束；反射对象入口的维度词取域名词；维度叠加不超过两个（使用说明）。仅名称维度的方法域入口 `indexOfName` 见下条实现约定。
- 按名 / 按签名 / 按反射对象查询未命中返回 `-1`（`ExceptionCode.INVALID_INDEX`）；入参为 `null` 抛 `NullPointerException`（使用说明）。
- 按名与按签名的匹配口径（实现约定）：命中统一索引顺序中首个匹配项（字段域同名的父子声明按统一索引升序取首个，方法域父类同签名声明不入索引，字段域 setter 维度只认可写项）；匹配只读构建期哈希视图与槽位内固化的类型信息，不回调 `Field` / `Method` / `Constructor`，也不克隆参数类型数组，因此耗时与成员总数无关，只与同名重载数有关。
- 执行入口只接受统一索引；方法域聚合层以 `index < primaryLimit` 走 0 号段专用 `primaryInvoker` 直接转发原索引（跳过移位、掩码与数组访问，负数索引与段内空洞由基础 invoker 兜底），其余段以 `index >>> shift` 读取 invoker、以 `index & mask` 取局部索引，段号越界由路由数组访问自身的边界检查在异常路径翻译为统一异常；字段域聚合层仅做上界检查保护自身数组访问，负数索引走 primary 分支后由基础 invoker 兜底（字节码路径由生成方法分派校验或 N=1 直接路径索引比较兜底、VarHandle 路径边界检查）。基础 invoker 只接受声明类局部索引。
- 方法域基本类型返回值的零参定长入口（`<t>Invoke0(int, Object)`）：公开接口保留转发型 `default` 作为接口自洽语义；聚合层 `MethodAccessors` 显式覆盖 8 个零参入口，直接委派基础层零参入口，不再走「公开接口默认方法 → 聚合层变长入口」的二次路径。基础层句柄路径由 `MethodInvoker` 的 8 个 `default` 把共享零长数组 `ReflectUtil.EMPTY_PARAMS`（`core` 导出包，零长不可写，公开接口 `default` 与两族实现共用）交给同类型变长入口；字节码路径只对存在对应返回类型零参方法的类型生成真实 `<t>Invoke0(int, Object)`，命中本类型零参连续段直接调用并返回基本类型、不装箱，索引落在段外时回退同类型变长入口并共享零长数组；该类型无对应零参方法时不生成，保持接口 `default`。不承载校验、不改变异常口径（实现约定，见 M-INV-09）。
- 名称维度（实现约定）：方法域提供 `indexOfName(String)`，命中统一索引顺序中首个同名方法（不约束参数与返回类型），重载精确匹配仍用 `indexOfNameAndParams`；字段域按名查询沿用 `getterIndexOfName` / `setterIndexOfName`。索引只支持「名称 / 签名 / 反射对象 → 索引」单向解析，不提供由索引反查名称或成员信息的入口；需要成员视图的调用方按反射对象查询。
- `*Invoker` 三接口不是 SPI（实现约定）：公开接口只由聚合 `*Accessors` 实现，机制接口 `Raw*` 只由 core 的基础 invoker 与生成的隐藏类实现，两组接口不互相继承；均不保证外部实现兼容，调用方应始终经 `*Accessors` 聚合层使用。
- 不提供日志、指标、回退计数或诊断接口（实现约定）；新增能力先从 使用说明 发起。

**查询只提供两种入口的取舍**：按名与按反射字段对象两种入口，查不到统一返回哨兵值、不抛异常，也不提供严格模式。代价是调用方无法区分"不存在"与"因权限不可访问"，换来的是查询路径没有分支成本。

### 2.4 访问器：实现管线（实现约定）

- 类骨架由 `ByteCodeSkeleton` 展开：public final 类、显式父类统一为 `Object`、实现对应机制接口 `Raw*`，并显式发出 public 无参构造器；生成类以 `getDeclaredConstructor().newInstance()` 实例化。方法域生成类对存在对应返回类型零参方法的类型声明真实 `<t>Invoke0(int, Object)` 定长入口，其余类型保持继承接口的零参定长 `default` 入口；分片时另生成私有叶子。
- 方法体由 `MethodBodyWriter` 经 `ByteCodeEmitter` 发出；ASM 类型只存在于 `core.internal.bytecode` 包内的 `ByteCodeSkeleton` / `ByteCodeEmitter` / `ByteCodeLabel` / `AsmEmitter`。ASM 经 shade relocation 内嵌，栈映射帧与 maxStack / maxLocals 由 `COMPUTE_FRAMES | COMPUTE_MAXS` 计算。
- 字节码路径通过 `privateLookupIn(targetClass, ...).defineHiddenClass(bytes, true, NESTMATE)` 取得目标类私有访问权；handle 路径通过 `privateLookupIn` 取得同等访问权。public 模式的字节码不在目标包内定义：用 core 自身的 `lookup()` 以非 NESTMATE 方式定义隐藏类（落在 core 包），只引用目标的 public 成员；因此其成员清单必须已按 `isUsable` 裁剪，目标类与其成员签名类型均可公开访问，且 core 已读取目标模块、core 加载器能把目标类名解析为同一个 Class（不满足时符号引用无法解析或错指另一份类，直接返回失败交句柄回退）。
- 消息前缀集中在 `MessagePrefixes`，禁止直接手写字符串；聚合层（FieldAccessors / MethodAccessors）仅保护自身路由数组访问，方法域越界的异常形态翻译只在异常路径完成。字段域与方法域的字节码入口由生成方法分派校验承担合法性：N>1 由 tableswitch default 拒绝非法索引，N=1 直接路径在实例强转后比较唯一合法局部索引、不等则经异常工厂抛出；基础 invoker 为纯工厂不校验、不换算；句柄路径与构造器域保留基础 invoker 前置校验，构造器域 N>1 的 tableswitch default 同样经私有静态异常工厂抛出（N=1 DirectBody 无分派兜底）。
- 参数适配中引用类型目标为 `Object` 时跳过 `checkcast`（`Object[]` 元素静态类型已是 `Object`），其余引用类型与基本类型拆箱逻辑不变。

### 2.5 访问器：公开面边界

对外承诺的类型只有：

- 三域聚合访问器 `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors`
- 调用接口 `FieldInvoker` / `MethodInvoker` / `ConstructorInvoker`
- 基础 invoker `FieldInvoker` / `MethodInvoker` / `ConstructorInvoker`
- 反射工具 `ReflectUtil`、错误码 `ExceptionCode`

上述类型全部位于模块 `io.github.archtiger.bytebean.core` 的导出包（`core` 与 `core.invoker.*`），模块边界见 [`../../工程规范.md`](../../工程规范.md) §4.3。生成类是隐藏类、实现这三个 `Raw*` 接口，故其所在包必须导出。

不属于公开面：`core.internal.bytecode.*`（类生成器、分片骨架、生成产物）、`core.invoker.*` 下的两套基础实现（与 `Raw*` 接口同包、随包导出）与 `core.internal.support.*` 下的实现类型（`ByteBeanMemberResolver`、`MethodGroup`、`MethodAccessMeta`、`ByteCodeBudgetScore` 等）。`core.internal.*` 所在包不导出；其余类型即使为 public，也由类 Javadoc 声明为非契约、不承诺兼容。`bytebean-benchmarks` 是不发布的内部工程，是唯一允许直接依赖它们的模块。

新成员能力优先通过访问器索引查询表达（`indexOf*` 返回 `-1` 即不可用），不把内部类型升格为公开面。

### 2.6 成员解析：入口与缓存

| 入口 | 输入 | 输出 | 职责 |
| :--- | :--- | :--- | :--- |
| `resolveFields(Class<?>)` | 目标类 | `List<FieldAccessMeta>` | 收集可访问实例字段，标记可写性，排序 |
| `resolveMethods(Class<?>)` | 目标类 | `List<MethodAccessMeta>` | 收集可访问实例方法，标记可调用，排序 |
| `resolveConstructors(Class<?>)` | 目标类 | `List<ConstructorAccessMeta>` | 校验类可构造，收集目标类声明的构造器，排序 |

- 三个入口统一消费 `ReflectUtil` 的反射视图：字段取 `getFields`（父子同名字段全量保留），方法取 `getMethods`（按「返回类型 + 方法名 + 参数类型」去重、子类优先），构造器取 `getConstructors`（目标类自身声明的全部）。core 的额外过滤（`static`、`Object` / `Record` 声明的方法、不可构造类型）在视图之上完成，见 §3.5。不在解析阶段判断下游 invoker 能否成功取得访问权。
- 空列表是合法结果：表示该类在对应域没有可访问成员，聚合层据此返回空 `Optional`。
- `targetClass == null` 抛 `NullPointerException`；primitive、void、数组类型抛 `IllegalArgumentException`（实现细化，见 §6）。
- 解析器无状态，同一目标类重复调用应产生相同顺序和内容的列表。
- 三个入口的解析结果按目标类直接用弱键弱值 Caffeine 缓存，返回**不可变列表**供多个下游共享（实现细化，见 §6）；调用方只读，不得依赖实例身份（条目回收后重建得到新的列表对象），也不得修改列表内容。
- 类级校验先于缓存命中：`null` / primitive / void / 数组的异常与是否已缓存无关，每次调用都重新判定；`resolveConstructors` 的接口 / abstract / enum 分类结果按 Class 弱键缓存，但**异常实例不缓存**——每次调用都新建异常，类型、消息与抛出时机保持一致。
- 解析规模受上限保护（实现细化，见 §3.5.7）：继承链深度、单域成员数超过上限即拒绝解析，正常 Bean 不受影响。
- 定位：`ByteBeanMemberResolver` 位于 `core.internal.support` 的未导出包，不属 使用说明 契约；非契约性由模块边界承担，模块外调用方不可见。

**成员准入只有一个收敛点**：解析器回答一个问题——一个目标类里，哪些字段、方法、构造器归 ByteBean 管，按什么顺序编号。校验、过滤、排序、编号都在这里一次做完，下游访问器直接消费结果，不再重判。代价是它是唯一的变更点：准入或排序一改，全部访问器同时受影响，必须连同索引相关用例一起改。

解析器直接消费通用反射工具的视图（口径对齐 Hutool：字段全量保留、方法按签名去重且子类优先），不再自行沿继承链收集。代价是视图口径的变化会直接传导为索引变化。

同一类内的排序沿用反射原始视图的成员相对顺序。JDK 反射成员数组是类加载期快照，同进程内每次重建顺序一致；索引只在同一进程内产生与消费、不跨进程传输，因此无需读 class 文件，也没有回退分支。代价是不承诺跨进程或跨版本稳定。

失败分两层：目标类型本身不成立时直接抛异常；单个成员不符合规则时逐个跳过，不影响其余成员。这样 DTO 继承或实现 JDK 类型时，子类自有成员不会因为某个 JDK 声明类不可用而一起丢失。过滤后列表为空是合法结果，表示该类在该域没有可访问成员，与"创建失败"是两种语义。

### 2.7 预算评分：入口与无状态要求

| 入口 | 输入 | 输出 | 职责 |
| :--- | :--- | :--- | :--- |
| `methodByteCodeBudgetScore(int methodCount, int totalParamCount)` | 方法数、参数总数 | `double score` | 计算方法域的体积预算评分 |
| `constructorByteCodeBudgetScore(int constructorCount, int totalParamCount)` | 构造器数、参数总数 | `double score` | 计算构造器域的体积预算评分 |

- 两个入口行为对称，内部各自调用对应的私有估算方法。
- 类上无状态：不持有可变字段，所有常量 private，所有方法 static。
- 入口不做入参校验：负数、溢出组合由调用方保证不出现；实现只用 `long` 承接乘法，避免 `int × int` 溢出。该选择是内部约定，不构成对外异常契约。
- 本类只算分，不读取阈值、不做降级决定：把策略留给调用方，代价是调用方必须自己接上判定。也不做入参校验，负数或异常计数组合由调用方保证不出现——这是内部约定，测试不应要求它主动拒绝非法输入。

**为什么先算体积分**：生成字节码之前，先估一下最宽的分派方法体大概多大，判断值不值得生成。旧方案只看成员数量，覆盖不了"成员少但参数多"：数量检查能过，方法体却必然超限；而且旧方案要等生成快结束时才因体积超限失败，之前的生成成本全白费。新算法把判断提前到生成之前，按"成员数 × 参数数"估算体积——这两者通过"分支 × 宽度"自然耦合，少量多参与多量少参都会把分数推高。

分数是估算体积相对体积预算的倍数，预算取单方法体硬上限再乘安全系数，不是相对硬上限的百分比。估算取上界、安全系数又吸收了已知的低估，所以略超安全边界时真实体积可能仍在硬上限之下；它只回答"能不能生成"。

真正的降级线不是安全边界，而是方法与构造器两域各自实测的阈值：分派方法体大到 JIT 不肯编译时，调用退化成解释执行，回退路径反而快一个数量级。所以安全边界兜底"能不能生成"，降级线决定"值不值得生成"，两者互相独立。字段域不参与体积评分，仍按数量阈值判定，且阈值取自读写两条路径中更早出现拐点的那一条。

## 3. 领域规则

### 3.1 跨域：语义一致性的边界（数据安全 + 核心校验）

**两条实现路径为什么不追求全场景一致**：字节码与句柄是两种机制，各自的最优行为在同一接口下必然冲突——多传实参时字节码天然忽略、句柄在链接期天然拒绝，而两者都是各自机制里成本最低的做法。强行统一只会给正常调用加判断。

因此只守两条线。数据安全：索引必须落到目标成员、越界必须被拒绝、不允许出现成功返回但结果错误的静默失败。核心校验：索引越界、空实例、参数类型不符、同一索引指向同一成员，这几类对外结果必须一致，且只允许用零成本或仅错误路径承担的方式达成。其余场景允许各自实现自处，要求只有三条：快速失败、不产生副作用、不泄漏实现细节。

判定原则只有一句：凡是为统一而需要在正常路径加比较的场景，一律放弃统一。一致性的收益落在调用方的错误处理代码上，不值得让每次调用付费。对外语义的校验与翻译也只允许出现在拥有该机制的那一层实现内，聚合层只做保护自身路由数组访问的检查；方法域路由数组越界时的异常形态翻译在异常路径完成，见 §3.3 第 3 条。

**数据安全红线**（任何路径都必须满足，与异常形态无关）：

1. 索引必须路由到目标成员：不得写错字段、调错方法、用错构造器；
2. 越界索引必须被拒绝，不得落到相邻成员；
3. 不得出现「成功返回但结果错误」的静默失败。

**核心校验**（两条路径必须一致，只允许用零成本或仅异常路径成本达成）：

| 场景 | 统一结果 |
| :--- | :--- |
| 索引越界 | `IllegalArgumentException`，消息取统一前缀 |
| 实例为 `null` | `NullPointerException` |
| 参数类型不符 | `ClassCastException`；基本类型特化入口返回类型不符为 `IllegalArgumentException` |
| 同一统一索引指向的成员 | 两条路径指向同一成员，由索引空间同源在构建期保证 |

**非核心场景**（允许不一致，各自实现自处）：实参个数不符的异常类型与形态、参数数组为 `null` 的形态、机制自身失败（`LinkageError`、access mode 不支持、句柄链接失败）。要求仅三条：快速失败、不产生副作用、不泄漏实现细节。

**判定顺序**：场景属于红线或核心校验 → 必须一致，优先用异常路径翻译达成；否则不进入契约承诺，也不得为它给正常路径增加判断。若某个非核心场景的一致必须在正常路径加比较，直接放弃一致。

**位置**：对外语义校验与翻译只允许出现在拥有该机制的实现内——生成类的 `default` 分支与异常工厂、句柄实现的 `catch` 与前置分支。聚合层只做保护自身路由数组访问的检查（§2.4），不承担对外语义校验与翻译；方法域路由数组越界的异常形态翻译只在异常路径完成（§3.3 第 3 条）。

**登记**：新增入口或新增实现必须标注其场景归属（红线 / 核心 / 非核心），未登记的差异视为缺陷。方法域实参个数属非核心场景，聚合层已移除校验，两条路径各自快速失败。

### 3.2 字段域

**准入**（使用说明，落点在解析器，见 §3.5.2）：当前类 / 父类全部权限实例字段可读；`final` 只读；`static` 排除；synthetic 字段放开；父子同名字段按类结构全部保留，子类在前。

**索引与路由**：

1. 聚合层用 `resolveFields(targetClass)` 剔除 `isUsable` 为假的字段后，按剩余列表顺序分配统一索引 `0..M-1`（`M` 为裁剪后字段数）。
2. 按 `declaringClass` 路由到对应声明类基础 invoker，并把统一索引转换为声明类内局部索引后转发。
3. 当前类字段占统一索引前缀段 `[0, C)`（`C` 为当前类字段数），该段局部索引与统一索引相同：聚合层直接用 `fieldInvokers[0]` 转发当前类 invoker，不按索引查逐字段路由数组；其余索引按路由数组转发（实现约定）。
4. 局部索引必须由 `resolveFields(declaringClass)` 按声明类过滤、并用与聚合层相同的 `isUsable` 谓词裁剪后同源重建，以 `Field` 对象为键显式映射；同一声明类内可能存在同名但类型描述符不同的字段，不得只以字段名为键。不得用统一列表游标推算（实现约定，防止解析口径或访问能力变化时静默读错字段）。
5. 按名查询命中排序靠前的子类声明；按 `Field.equals` 可精确命中父类声明。

**两种基础实现**（实现约定）：`FieldByteCodeInvoker` 是工厂而非访问器——生成类实现 `FieldInvoker` 并以 `tableswitch` 分支访问，工厂按目标类缓存生成类实例；`FieldVarHandleInvoker` 实现 `FieldInvoker`，持 `VarHandle[]`，并按可写字段数 W 与 `fieldTypes[]` 校验。阈值触发与生成失败时工厂返回 `null`，由聚合层回退 VarHandle；`PUBLIC_ONLY` 声明类走 public 模式工厂（非 NESTMATE、只发射 public 成员），其失败同样返回 `null` 并回退 `publicLookup` 变体。

**通用 get / set 的分片决策**：N ≤ 1 不分片（ByteCode 类 N=1 时跳过 tableswitch，实例强转后直接比较唯一合法局部索引、不等即抛）；单片体按真实指令字节统计，≤ `FreqInlineSize`(325) 不分片；超阈值时 getter 与 setter 独立动态选片宽，叶子体严格卡 `FreqInlineSize`(325)，跳过叶体超限的候选；候选按 `router + 全部叶子之和 + 叶子数 × 固定调用开销` 计总展开成本，优先选 router 与叶体均 ≤325 的候选，其次总展开成本最小，成本相同偏好叶子更少者；无 router 合规候选时退选叶体合规总成本最小者，仍无合法候选则不分片。显式正片宽属性在满足分片条件时直接采用，不再评估候选（分域属性优先于全局）。setter 只统计含可写字段的分片；全 final 分片不生成 set 叶子，set router 对无叶子的分片落入 default 抛 `Invalid field index`。仅通用 get / set 分片，特化入口覆盖字段子集、单片天然可内联。决策细节（真实字节统计、shift 枚举、分域属性覆盖、叶子签名、兜底不分片）见 [`../算法/访问器字节码算法.md`](../算法/访问器字节码算法.md)，本文件不重复。

**字段校验与分派**（实现约定）：聚合层（FieldAccessors）仅做上界检查保护自身路由数组（fieldInvokers[] / localIndexes[]），负数索引因必然落在 primary 分支，直接转发后由底层兜底。`FieldByteCodeInvoker` 是返回生成类实例的工厂，无委托层、不设委托前校验；合法性由生成方法的分派校验决定：N>1 由 tableswitch 分派区间承担（通用 `get` 表 `0..N-1`、通用 `set` 表 `0..W-1`、特化 getter 为可写段接不可写段两张表、特化 setter 为该类型的可写段），越界、写 final、特化类型不符均落 default，由 `throwInvalidIndexViaFactory` 抛 `Invalid field index`；N=1 直接路径跳过 tableswitch，在实例强转后比较唯一合法局部索引（getter 为切片首索引 `low`，setter 为 `low + firstWritablePos`），不等同样经该工厂抛出，分片叶子 size=1 走同一路径。VarHandle 回退路径无分派兜底，仅保留索引边界校验（`[0, N)`）；写 final 字段由 VarHandle 自然抛 `UnsupportedOperationException`，特化入口类型不匹配由 JDK 自然抛 `ClassCastException`，不再做实例强转与类型判定。算法见 [`../算法/访问器字节码算法.md`](../算法/访问器字节码算法.md)。

**字段域的取舍**：核心是父子同名与按类型特化的读写入口。两份都保留——按名查询靠排序命中子类，按反射字段对象查询可以精确落到被遮蔽的父类那一项。特化入口只校验索引边界，不校验字段类型——索引由调用方按名 / 按类型显式取得，拿错索引去调不匹配的特化入口属调用方误用，类型不匹配交由 JDK 自然抛错（拓宽方向静默成功、窄化方向抛 `ClassCastException`）。

分片只施加于通用的读与写：特化入口覆盖字段子集、单片天然可内联。分片是生成类内部的实现选择，不改变索引空间、查询方式与异常契约。

**异常映射**（使用说明）：

| 场景 | 结果 |
| :--- | :--- |
| 查询：名称 / 类型 / 反射字段对象为 `null` | `NullPointerException` |
| 查询：未匹配、名称匹配但类型不符、final 字段走 setter 维度 | `-1`（getter 维度仍返回有效索引） |
| 调用：索引越界、写入 final 字段、特化入口类型不符 | `IllegalArgumentException`，统一消息 `Invalid field index: <index>` |
| 调用：实例为 `null` | `NullPointerException` |
| 调用：通用入口写入不兼容值 | `ClassCastException` |
| 调用：通用入口向基本类型字段写 `null` | `NullPointerException` |

不变量见 §4.2。

### 3.3 方法域

**准入**（使用说明，落点在解析器，见 §3.5.3）：当前类 / 父类全部权限实例方法可索引、可调用；`static`、`Object` / `Record` 声明的方法不入索引；synthetic 与桥接方法放开；子类自行覆写按普通方法处理；父类同签名方法按签名去重、子类优先，父类那份不入索引。

**索引与路由**：

1. 统一索引按声明类分组（子类在前），组内按参数个数排序（0 参 → 1 参 → 2 参及以上按参数个数升序），同参数个数再按类型权重与视图顺序排序：0 参与 2 参及以上按返回类型、视图顺序，1 参按参数类型 → 返回类型 → 视图顺序（实现约定）。同返回类型方法因此在每个参数个数桶（1 参桶在每个参数类型子组）内连续，供返回类型特化入口以多段 tableswitch 直接分派；分组模型只暴露 `method0List` / `method1List` 两个特化视图，其余参数个数经 `methodAllList` 读取。
2. `indexOfName` 命中统一顺序中首个同名方法（不约束参数与返回类型）；`indexOfNameAndParams` 命中统一顺序中首个匹配；`indexOfNameAndReturnType` 在名 + 参数类型上追加返回类型约束；`indexOfMethod` 按 `Method.equals` 精确匹配（返回类型按 `Class` 引用相等判定，实现约定）。
3. 聚合层按声明类位打包统一索引：`k = ceil(log2(各声明类局部成员数最大值))`，每个声明类占一个宽度 `2^k` 的定宽段，`index = (seg << k) | localIndex`，段号按子类在前顺序从 0 分配；当前类有方法时占 0 号段，以专用 `primaryInvoker` 直接转发原索引，跳过移位、掩码与数组访问，段内空洞及负数索引由基础 invoker 分派校验兜底；其余段转发热路径按入口为 `invokers[index >>> k].invoke0(index & mask, instance)` / `.invoke1(index & mask, instance, arg1)` / `.invoke(index & mask, instance, args)`，段号越界由数组访问自身的边界检查在异常路径翻译为统一异常，不查逐索引路由数组（实现约定，使用说明 §6.2）。
4. 基础 invoker 在 `MethodGroup.localOf(declaringClass)`（即 `of(declaringClass).filterDeclared(declaringClass)`，按声明类缓存）上建立局部索引空间，public 模式改用同源的 `usableLocalOf(declaringClass)`；聚合层构建期以 `Method` 为键保存统一索引，调用期只做位运算解析。统一索引 → 局部索引只在聚合层映射一次，基础层不再换算（实现约定，见 M-INV-10）。
5. 未覆写的父类各权限方法路由到父类基础 invoker；接口默认方法路由到接口基础 invoker；子类覆写时只保留子类声明（签名去重），父类那份不占索引，需要父类签名视图时使用父类自身访问器。
6. 所有入口直接把声明类局部索引交给生成方法，生成方法以桶首 / 段首 / 返回类型段首局部索引为 tableswitch 下界；返回类型特化入口由写入器扫描全量列表按段发多张表，`MethodByteCodeInvoker` 不做校验、换算或映射表查找。**分片决策**：N ≤ 1 不分片，ByteCode 类 N=1 时跳过 tableswitch，在实例强转后比较唯一合法局部索引（该入口唯一方法的局部索引 `sole.index()`）、不等则抛 `Invalid method index`，相等再写单 case 逻辑；单片体按真实指令字节统计，≤ `FreqInlineSize`(325) 不分片；超阈值时按与字段域统一的总展开成本规则动态选片宽（优先 router 与叶体均 ≤325，其次 `router + Σ叶子 + 叶子数 × 固定调用开销` 最小，成本相同偏好叶子更少；显式正片宽直接采用；无合法候选则不分片），叶子体严格卡 `FreqInlineSize`(325)。分片应用于 0 参桶、1 参桶、通用 invoke 与 8 种基本类型零参定长入口（按返回类型筛选的 0 参段），其余入口（基本类型返回变长 / 参数特化）覆盖方法子集、单片天然可内联，不分片；整片全为 void 方法的 P1 叶子以 `void` 返回、router 补 `null`；1 参适配外提按参数类型连续段分块与整片统一两种形态择字节更低者，适配前均先守卫索引合法性（索引校验先于参数适配），范围外抛 `Invalid method index`。P0 单方法分片由 router 直接比较唯一合法索引并调用目标方法、不生成私有叶子；router 与叶子均使用原局部索引生成 default 消息。决策细节见 [`../算法/访问器字节码算法.md`](../算法/访问器字节码算法.md)，本文件不重复。

**调用适配**（实现约定）：句柄路径不超过 10 个参数用 `invokeExact` 特化分支，超过用 `invokeWithArguments`；调用点必须把接收者与实参放进同一个扁平数组，`args == null` 归一为空数组。参数个数不构成对外限制。实参个数属非核心场景（§3.1），不做统一校验；数量不符由各实现自身快速失败，MethodHandle 路径由 JDK 自然抛 `WrongMethodTypeException`，不再包装为 `IllegalArgumentException`。

**方法域的取舍**：与字段域对称，额外处理覆写与接口默认方法。统一索引用于查询、公开入口、缓存与断言；局部索引只在基础层内部使用，统一索引不得直接传给基础层。覆写按签名去重：父子同签名只保留子类声明，虚分派下两者调用结果相同，重复槽位没有收益；需要父类签名视图时改用父类自己的访问器。接口默认方法以接口为声明类调用。

超大的零参方法桶会在生成类内部拆成小分派，避免单个方法体过大：方法体一旦大到 JIT 不肯编译，调用就退化成解释执行，比回退路径还慢。代价是多一层路由跳转，因此分片只对覆盖成员多的入口启用，覆盖子集的入口保持单表。

目标方法自己抛出的异常——运行时异常、`Error` 与受检异常——在两条路径上都原样透出，框架不加工。代价是框架不提供统一的异常包装层，调用方要按真实类型与消息处理。

调用契约不限参数个数：句柄路径按参数数量选择调用分支，超过预置分支时走通用调用。代价是通用调用有装箱与数组展开开销，只在参数极多时触发。

**异常映射**（使用说明）：

| 场景 | 结果 |
| :--- | :--- |
| 查询：方法名 / 参数类型数组 / 返回类型 / 反射方法对象为 `null` | `NullPointerException` |
| 查询：未命中、名与参数匹配但返回类型不符 | `-1` |
| 调用：索引越界 | `IllegalArgumentException` |
| 调用：基本类型返回值特化入口返回类型不符 | 字节码路径 `IllegalArgumentException`；MethodHandle 路径由 JDK 自然抛 `ClassCastException`／`NullPointerException` |
| 调用：实参个数与目标方法参数个数不符 | 非核心场景（§3.1）：字节码路径少传抛 `ArrayIndexOutOfBoundsException`、多传忽略；句柄路径由 JDK 自然抛 `WrongMethodTypeException` |
| 调用：参数类型不符 | `ClassCastException` |
| 调用：基本类型参数为 `null`、目标实例为 `null` | `NullPointerException` |
| 调用：目标方法自身抛出异常 | 两条路径均原样透出（含受检异常）；ByteBean 不做包装或转换 |

不变量见 §4.3。

### 3.4 构造器域

**准入**（使用说明，落点在解析器，见 §3.5.4）：仅目标类自身声明的构造器；全部权限、synthetic、非 `static` 内部类构造器（调用时多传外部类实例）可索引、可创建；abstract 类、enum 类与父类构造器不入索引，abstract / enum 在 `of()` 阶段抛 `IllegalArgumentException`。

**索引与查询**：索引来自 `resolveConstructors(targetClass)` 列表下标；`indexOfParams` 按参数类型序列精确匹配，传零长参数类型数组即无参构造器，未命中返回 `-1`；`indexOfConstructor` 按 `Constructor.equals` 精确匹配；未命中返回 `-1`，入参为 `null` 抛 `NullPointerException`。无参创建入口按参数个数为 0 定位构造器，与索引、视图顺序无关（实现约定）。

**执行**（实现约定）：

- `newInstance(int, Object...)` 聚合层直接透传给底层 invoker；索引边界校验在底层 invoker 完成；参数数量不做显式校验，交由 JDK 自然抛错；无参构造器多传参数仅字节码路径静默忽略，MethodHandle 路径由 JDK 抛错（使用说明）。
- `newInstance()` 是独立的零参入口：直接调用目标类的无参构造器，不校验索引、不组装参数数组；目标类不存在无参构造器时抛 `IllegalArgumentException`，消息为 `No no-arg constructor: <目标类全限定名>`（使用说明）。
- **N=1 直接路径**：构造器数 = 1 时，`newInstance(int, Object...)` 不读 index、不走 tableswitch，直接发出 `new` + `dup` + 参数加载 + `invokespecial <init>` + `areturn`（`DirectBody`）。单构造器场景最常见（record canonical / 单构造器 Bean）；参数极多时方法体仍可能超过 325，但 N=1 分片只有 K=1 的 router 白加一层，故仍走此路径，由 JIT 内联策略决定。
- **分片决策**：N ≤ 1 不分片（DirectBody 或单片）；单片体按真实指令字节统计，≤ `FreqInlineSize`(325) 不分片；超阈值时动态选片宽，**leaf 严格卡 325**（三域一致，超阈值的候选片宽跳过），优先选 router 与 leaf 均 ≤325 的候选，其次总展开成本最小、成本相同偏好叶子更少者；无合法 router 候选时退选叶体合规总成本最小者；显式正片宽直接采用；所有候选 shift 的 leaf 都超阈值时兜底不分片。决策细节见 [`../算法/访问器字节码算法.md`](../算法/访问器字节码算法.md)。
- 字节码路径为 `newInstance()` 单独生成零参方法体（`new` + `dup` + `invokespecial` + `areturn`），不经过 `tableswitch`；`newInstance(int, Object...)` 按上述决策走 DirectBody / 单片 / 分片；`ConstructorByteCodeInvoker` 退化为纯工厂，参数数量不做显式校验，交由 JDK 自然抛错；生成期异常返回空结果（`Optional.empty()`），由聚合层回退 MethodHandle。
- 句柄路径通过 `privateLookupIn` / `unreflectConstructor` 建表；统一用 `asSpreader(Object[].class, paramCount)`（无参用 `asSpreader(0)`），使 `invoke(args)` 路径兼容空数组与多传参数校验；`noArgConstructorHandle` 单独用原始 handle asType 成 `()Object`，供 `newInstance()` 直接 `invokeExact`；参数数量不做显式校验，交由 JDK 自然抛错；目标类无无参构造器时不缓存零参句柄，`newInstance()` 抛统一异常。

**构造器域的取舍**：构造器不参与继承，所以只有一层索引，没有路由也没有索引转换。索引就是解析器返回列表的下标，两条实现路径与聚合层消费同一份列表，任何一方都不得重排。无参创建入口在构建期直接绑定目标类的无参构造器，与索引、视图顺序无关：避免"无参构造器恰好排在首位"这类脆弱假设。目标类不存在无参构造器时按统一异常失败。

构造器域的异常口径已分化：参数数量不符不再统一——字节码路径少传抛 `ArrayIndexOutOfBoundsException`、多传静默忽略；MethodHandle 路径由 JDK 自然抛错。索引越界、引用类型不兼容、基本类型参数为空、构造器自身抛出的运行时异常与 `Error` 仍保持两条路径一致。

与 JDK 反射对齐：目标构造器没有参数时，字节码路径不读取实参数组（多传静默忽略）；MethodHandle 路径 `asSpreader(0)` 校验数组长度为 0（多传抛 `IllegalArgumentException: array is not of length 0`）。有参构造器传空数组引用则失败。两条路径对无参构造器多传参数的行为已分化。

**异常映射**（使用说明）：

| 场景 | 字节码路径 | MethodHandle 路径 |
| :--- | :--- | :--- |
| 索引越界 | `IllegalArgumentException` | `IllegalArgumentException` |
| 参数数量不符（少传） | `ArrayIndexOutOfBoundsException` | JDK 自然抛错（不承诺统一） |
| 无参构造器多传参数 | 忽略 | `IllegalArgumentException: array is not of length 0` |
| 引用类型不兼容 | `ClassCastException` | `ClassCastException` |
| 基本类型参数为 `null` | `NullPointerException` | `NullPointerException` |
| 构造器自身抛出 `RuntimeException` / `Error` / 受检异常 | 原样透出 | 原样透出（经 sneaky-throw 助手抛出） |
| `args == null` 且构造器有参 | `NullPointerException`（AALOAD 越界） | JDK 自然抛错 |

> 索引越界、引用类型不兼容、构造器自身抛出异常保持两条路径一致；参数数量不符不再统一，交由 JDK 自然抛错。

不变量见 §4.4。

### 3.5 成员解析

#### 3.5.1 准入总则

- 依据 使用说明：索引按类结构排序——子类声明在前、父类声明在后；同一声明类内可写字段在前、`final` 字段在后，各自按字段类型分组，组内按视图顺序。
- 依据 使用说明：覆盖当前类及继承链上的实例成员，不受 `private` / 包私有可见性限制。
- 字段：父子同名字段不构成覆盖，两份都保留；方法：按签名（返回类型 + 方法名 + 参数类型）去重、子类优先，父类同签名那份不入索引（使用说明）。
- 视图内不会重复：方法由 `ReflectUtil` 的签名键去重，字段与构造器在视图中本身不重复；解析器不再做对象去重。

#### 3.5.2 字段

| 范围 | 准入 | 可写 | 依据 |
| :--- | :--- | :--- | :--- |
| 当前类 / 父类：`public` / `protected` / 包私有 / `private` 实例字段 | ✅ | ✅ | 使用说明 |
| `final` 实例字段 | ✅（读） | ❌ | 使用说明 |
| `static` 字段 | ❌ | ❌ | 使用说明 |
| synthetic（编译器合成）字段 | ✅ | ✅ | 使用说明「放开」 |

- 元数据：`final` 字段标记 `writable=false`，其余标记 `writable=true`；`transient` 不做特殊处理。
- 排序：声明类层级升序（目标类为 0）→ 可写性（可写在前）→ 字段类型段位（`byte` 0、`short` 1、`int` 2、`long` 3、`float` 4、`double` 5、`boolean` 6、`char` 7、引用类型 8）→ 视图顺序（使用说明）。该顺序使同一声明类内 `final` 字段连续排在尾部、同类型字段各自连续，供字段字节码写入器按索引区间分派（见 [`../算法/访问器字节码算法.md`](../算法/访问器字节码算法.md)）。
- 视图顺序即原始反射视图中同声明类成员的相对顺序，最后一键不设显式比较器（`List#sort` 稳定排序）：JDK 反射成员数组是类加载期快照，同进程内重建顺序一致；字段快照实际等于 class 成员表顺序，方法与构造器快照由 JVM 重排、不承诺等于源码声明顺序。索引只在当前 JVM 进程内产生与消费，不承诺跨进程一致，因此不读取 class 文件、无回退逻辑（实现细化）。

#### 3.5.3 方法

| 范围 | 可索引 / 可调用 | 依据 |
| :--- | :--- | :--- |
| 当前类 / 父类：`public` / `protected` / 包私有 / `private` 实例方法 | ✅ | 使用说明 |
| 与子类返回类型、方法名、参数类型完全相同的父类方法 | ❌ | 使用说明 |
| `static` 方法 | ❌ | 使用说明 |
| `Object` / `Record` 声明的方法 | ❌ | 使用说明 |
| synthetic 方法、桥接（bridge）方法 | ✅ | 使用说明「放开」 |

- `Object` / `Record` 声明的方法一律不入索引（规则性排除：JDK 基础契约方法随继承重复出现且无业务语义），不随模块开放度或 `--add-opens` 等运行参数改变（使用说明）；子类自行覆写的按普通方法处理（使用说明）。
- `final` / `abstract` / `native` 不做额外过滤；收录的方法标记 `invokable=true`。
- 按签名去重、子类优先：父类方法的返回类型、方法名、参数类型与子类方法完全相同时只保留子类声明；按父类签名调用改用父类自身访问器，对子类实例调用同样分派到子类实现（使用说明）。
- 排序：声明类层级升序（子类在前）→ 同类内视图顺序（使用说明）。

#### 3.5.4 构造器

| 范围 | 可索引 / 可创建 | 依据 |
| :--- | :--- | :--- |
| 当前类：`public` / `protected` / 包私有 / `private` 构造器 | ✅ | 使用说明 |
| 父类任意权限构造器 | ❌（构造器不继承） | 使用说明 |
| 接口、abstract 类、enum 类构造器 | ❌；`of()` 抛 `IllegalArgumentException`，消息给出准确类型说明 | 使用说明 |
| synthetic 构造器 | ✅ | 使用说明「放开」 |
| 非 `static` 内部类构造器 | ✅；调用时需多传一个外部类实例 | 使用说明「放开」 |

- 只从目标类自身声明的构造器建立索引，不向父类链扩展。
- 排序按类结构口径：同类内按视图顺序（使用说明），无参构造器不享有特殊排序。

#### 3.5.5 不可构造类型消息

拒绝消息模板为 `ByteBean constructor resolver does not support target class: <全限定名> (<类型说明>)`，类型说明按实际形态取三者之一：`interface has no usable constructor`、`abstract class has no usable constructor`、`enum instantiation is forbidden by JVM`。

判定顺序固定为 enum → 接口 → abstract 类：`enum` 常量类若含抽象方法同时带 `abstract` 修饰符，接口也带 `abstract` 修饰符，故先按 enum、再按接口分类，其余 `abstract` 类才归入第三类。三类的消息不得互相复用措辞。

**取舍**：构造器域拒绝不可构造的目标类型时，按实际形态给出准确措辞：接口、抽象类、枚举各按其类型说明，不共用一句话。宁可多一条分类分支，也不让调用方去猜失败原因。

#### 3.5.6 校验与过滤落点

| 层级 | 入口 | 条件 | 结果 | 依据 |
| :--- | :--- | :--- | :--- | :--- |
| 校验 | 三个入口 | `targetClass == null` | `NullPointerException` | 实现细化 |
| 校验 | 三个入口 | primitive、void、数组 | `IllegalArgumentException` | 实现细化 |
| 校验 | `resolveConstructors` | 接口、abstract 类、enum 类 | `IllegalArgumentException`，消息按目标类形态给出准确类型说明 | 使用说明（`of()` 阶段失败的实现落点） |
| 校验 | 三个入口 | 继承链深度超过 128 层 | `IllegalArgumentException`，消息 `ByteBean resolver limit exceeded: <类名> (hierarchy depth exceeds 128)` | 实现细化 |
| 校验 | 三个入口 | 单域成员数超过 10000 | `IllegalArgumentException`，消息 `ByteBean resolver limit exceeded: <类名> (member count <n> exceeds 10000)` | 实现细化 |
| 过滤 | `resolveFields` | `static` 字段 | 跳过 | 使用说明 |
| 过滤 | `resolveMethods` | `static` 方法 | 跳过 | 使用说明 |
| 过滤 | `resolveMethods` | `Object` / `Record` 声明的方法 | 跳过 | 使用说明 |
| 过滤 | `resolveMethods` | 与子类签名（返回类型 + 方法名 + 参数类型）完全相同的父类方法 | 跳过 | 使用说明 |
| 过滤 | `resolveConstructors` | 父类构造器 | 不收集 | 使用说明 |

#### 3.5.7 解析规模防护

不受信的 `Class`（自定义 `ClassLoader`、极深继承链、海量成员）不得放大内存与解析成本，上限如下（实现细化，正常 Bean 不会触达）：

| 防护项 | 上限 | 超限行为 |
| :--- | :--- | :--- |
| 继承链深度 | 128 层（含目标类自身） | 三个入口均抛 `IllegalArgumentException`，在读取反射视图之前拒绝 |
| 单域成员数 | 10000（对应域 `ReflectUtil` 视图的条目数；方法域为签名去重后的视图） | 对应入口抛 `IllegalArgumentException`，在建立元数据之前拒绝 |

消息前缀统一为 `ByteBean resolver limit exceeded: `，后接目标类全限定名与超限项说明。

### 3.6 预算评分

#### 3.6.1 常量剖面

所有常量按指令序列保守上界取值，保证算法不低估真实体积。

通用常量：

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `JVM_METHOD_CODE_LIMIT` | 65535 | ClassFile 规范 `code_length` 为 u2，单方法体硬上限 |
| `SAFETY_FACTOR` | 0.9 | 安全系数，吸收装箱、invokeinterface、尾部对齐等有界偏差 |
| `CODE_SIZE_BUDGET_BYTES` | 58981 | 预算 = 65535 × 0.9，score 的分母 |
| `SWITCH_PER_MEMBER_BYTES` | 4 | tableswitch 每个分支的 offset 表项宽度 |
| `PARAM_COST_BYTES` | 10 | 每参数取参指令成本（primitive 上界） |

方法域常量：

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `METHOD_TAIL_BYTES` | 53 | 方法侧尾部开销（前置强转 + tableswitch 指令头 + default 异常兜底） |
| `METHOD_MEMBER_BASE_BYTES` | 7 | 方法侧每分支基础指令（装载实例 + 调用 + 返回值处理） |

构造器域常量：

| 常量 | 值 | 含义 |
| :--- | :--- | :--- |
| `CONSTRUCTOR_TAIL_BYTES` | 47 | 构造器侧尾部开销（装载索引 + tableswitch 指令头 + default 异常兜底） |
| `CONSTRUCTOR_MEMBER_BASE_BYTES` | 22 | 构造器侧每分支基础指令（new + dup + 参数数量校验块 + invokespecial + areturn） |

建模方向：

| 常量 | 真实情况 | 保守方向 |
| :--- | :--- | :--- |
| `PARAM_COST_BYTES` = 10 | 引用参数约 7 字节 | 按 primitive 拆箱上界，每引用参数多估约 3 字节 |
| `METHOD_MEMBER_BASE_BYTES` = 7 | primitive 返回值需装箱 | 按 void 返回建模，装箱由安全系数吸收 |
| `CONSTRUCTOR_MEMBER_BASE_BYTES` = 22 | 无参构造器约 8 字节 | 按有参 + 校验块建模，每个无参构造器多估约 14 字节 |

唯一低估来源：参数下标大于 127 时，取参数下标从 BIPUSH 切换为 SIPUSH，每参数低估 1 字节。受 JVM 单方法 254 参数上限约束，低估总量不超过约 2850 字节；安全系数余量（65535 − 58981 = 6554 字节）足以覆盖。

#### 3.6.2 降级阈值

| 常量 | 域 | 当前值 | 说明 |
| :--- | :--- | :--- | :--- |
| `ByteBeanConstant.METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD` | 方法 | 0.13 | 性能交叉点下沿 |
| `ByteBeanConstant.CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD` | 构造器 | 0.12 | 性能交叉点下沿 |
| `ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE` | 字段 | 450 | 数量阈值，字段域不评分 |

阈值由各域降级评分基准校准；本类只算分，不读取阈值、不做降级决定。

阈值校准的结论是：分数越过各自域的阈值后，分派方法体无法被 JIT 编译，耗时比回退路径高一个数量级以上。原始数据见 `docs/性能报告/0.6.0-JMH性能报告.md`，结论不改变上文的口径。

#### 3.6.3 估算与评分公式

物理模型构成（N = 成员数，K = 参数数）：

| 部分 | 构成 | 与 N / K 的关系 |
| :--- | :--- | :--- |
| 尾部开销 | 前置校验 + tableswitch 指令头 + default 分支异常兜底 | 与 N / K 无关，固定常数 |
| 开关表项 | tableswitch 每个分支的 4 字节 offset | 4 字节 × N |
| 分支基础指令 | 装载实例 + 发起调用 + 处理返回值（构造器另含 new/dup 与参数数量校验块） | 成员类型特有常数 × N |
| 参数取参序列 | aload 数组 + pushInt 下标 + aaload + checkcast + 拆箱调用 | 10 字节 × 总参数数 ΣK |

```
估算体积 = 尾部开销 + (开关表项 + 分支基础) × N + 每参数成本 × ΣK
```

方法域：

```
estimateMethod = METHOD_TAIL + (SWITCH_PER_MEMBER + METHOD_MEMBER_BASE) × N + PARAM_COST × ΣK
```

构造器域：

```
estimateConstructor = CONSTRUCTOR_TAIL + (SWITCH_PER_MEMBER + CONSTRUCTOR_MEMBER_BASE) × N + PARAM_COST × ΣK
```

评分：

```
score = estimate / CODE_SIZE_BUDGET_BYTES
```

- `score ≤ 1.0`：生成可行性安全区；`score > 1.0`：估算体积超预算。真实体积是否超 65535 按 §3.6.1 的保守估算边界判断，不承诺必然失败。
- 实际降级线按 §3.6.2 的域阈值比较，与预算边界 1.0 是两个独立口径。

#### 3.6.4 反推参考表

方法域降级线 0.13 对应估算体积约 7667 字节；构造器域 0.12 对应约 7077 字节。反推公式：`11N + 10ΣK = 7614`（方法域）/ `26N + 10ΣK = 7030`（构造器域）。不定方程有无数解，下表取典型场景。

方法域（阈值 0.13）：

| 场景 | 方法数 N | 总参数 ΣK | 平均参数 | 估算体积 | score |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 全无参方法 | 692 | 0 | 0 | 7665 | 0.1300 |
| 全单参方法 | 362 | 362 | 1.0 | 7655 | 0.1298 |
| 固定 N=400 | 400 | 321 | 0.8 | 7663 | 0.1299 |
| 固定 N=200 | 200 | 541 | 2.7 | 7663 | 0.1299 |
| 固定 N=100 | 100 | 651 | 6.5 | 7663 | 0.1299 |

数量阈值 400 在新算法下 score 约 0.076（400 个无参方法），远低于 0.13；真正需要降级的是约 692 个无参方法或约 362 个单参方法这一量级。

构造器域（阈值 0.12）：

| 场景 | 构造器数 N | 总参数 ΣK | 平均参数 | 估算体积 | score |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 全无参构造器 | 270 | 0 | 0 | 7067 | 0.1198 |
| 全单参构造器 | 195 | 195 | 1.0 | 7067 | 0.1198 |
| 固定 N=20 | 20 | 651 | 32.6 | 7077 | 0.1200 |

固定 N=20 时需要平均约 32.6 个参数才能把 score 推到 0.12。构造器基准矩阵（N ≤ 19，K ≤ 240）的 score 仅约 0.05，体积上限在构造器域接近不可达。

## 4. 不变量

编号前缀按部分区分（`A-` 跨域、`F-` / `M-` / `C-` 三域、`R-` 成员解析、`S-` 预算评分），数字部分沿用原规范，不重排。

### 4.1 访问器跨域（A-）

| 编号 | 约束 |
| :--- | :--- |
| A-INV-01 | 使用说明 是异常、准入、回退与空 `Optional` 语义的唯一契约；实现细化不得改写 |
| A-INV-02 | 解析结果是索引空间唯一事实来源，下游不重判成员准入 |
| A-INV-03 | 同一目标类、同一索引、同一输入下，字节码路径与回退路径的可观察行为一致；使用说明 明列差异除外 |
| A-INV-04 | 缓存重建只影响实例身份，不改变索引空间、查询结果与调用语义 |
| A-INV-05 | 索引查询方法名遵循 使用说明 命名规则；新增入口先改 使用说明，再同步本文件 |
| A-INV-06 | 聚合层与基础层通过接口解耦，ASM 类型不进入对外 API |
| A-INV-07 | 排序规则变更必须同步成员解析规则（§3.5）、索引相关用例与缓存一致性校验 |

### 4.2 字段域（F-）

| 编号 | 约束 |
| :--- | :--- |
| F-INV-01 | 基础 invoker 只接受 `declaringClass == targetClass` 的字段局部索引 |
| F-INV-02 | 局部索引必须与基础 invoker 同源重建，不得用统一列表游标推算 |
| F-INV-03 | 每个统一索引路由到其声明类对应的基础 invoker |
| F-INV-04 | 字节码失败或评分超阈值时回退 VarHandle，调用方 API 不变；`PRIVATE` 档为「NESTMATE 字节码 → 私有 VarHandle」、`PUBLIC_ONLY` 档为「public 模式字节码 → public VarHandle」两段回退 |
| F-INV-05 | 两条路径对同一错误使用统一消息前缀；使用说明 未声明实例类型错误与非法索引并存的优先级。字节码按「入口强转一次、后续免检」设计：分派前 `checkCast` 先于索引分派，叶子与纯兜底方法体不再检查实例类型；VarHandle 非法出口先强转实例再判索引 |
| F-INV-06 | getter / setter 索引按可写性分离，final 字段不产生 setter 索引 |
| F-INV-07 | 生成方法的 tableswitch 分派区间只依赖同一声明类字段列表的排序（可写组在前、不可写组在后、组内按类型分段），VarHandle 回退路径的边界判定同源；排序口径变化必须同步写入器、回退路径与算法文档 |

### 4.3 方法域（M-）

| 编号 | 约束 |
| :--- | :--- |
| M-INV-01 | 聚合层接收统一索引，非 0 号段段号越界在读取路由数组时抛 `IllegalArgumentException`（异常路径翻译数组边界检查）；0 号段的负数索引与未分配空洞走 `primaryInvoker`，由基础 invoker 拒绝，不落到其他声明类 |
| M-INV-02 | 基础 invoker 只接收声明类局部索引 |
| M-INV-03 | 同一声明类方法在全局与局部视图中的相对顺序一致 |
| M-INV-04 | 父类方法不重新注册到子类基础 invoker；覆写按签名去重，父类同签名方法不入索引，按父类签名调用改用父类自身访问器 |
| M-INV-05 | `indexOfMethod` 按 `Method.equals` 精确匹配，不退化模糊比较 |
| M-INV-06 | 目标方法抛出的异常（含受检异常）不被包装、不被转换；MethodHandle 路径的受检异常经 sneaky-throw 助手原样抛出，不产生包装层；适配失败与业务异常按 使用说明 分列 |
| M-INV-07 | 字节码失败或评分超阈值时回退 MethodHandle，调用方 API 不变 |
| M-INV-08 | 所有入口以声明类局部索引为分派键，tableswitch 下界取自同源方法列表的桶首 / 段首 / 返回类型段首索引；返回类型特化按连续段串表分派，入口层无换算；分片 router 只做高位选择，叶子使用片段真实首索引；default 消息必须含原局部索引 |
| M-INV-09 | 零参定长入口必须一次直达基础层：公开接口的 `default` 只保留接口自洽转发；聚合层显式覆盖 8 个零参入口并委派基础层零参入口，不得回落聚合层变长入口。基础层句柄路径由 `MethodInvoker` 的 8 个 `default` 把共享零长数组交给同类型变长入口；字节码路径只对存在对应返回类型零参方法的类型生成真实 `<t>Invoke0(int, Object)`：命中本类型零参连续段直接调用并返回基本类型、不装箱，索引落在段外时回退同类型变长入口并共享零长数组，该类型无对应零参方法时不生成、保持接口 `default`。实现不承载校验逻辑。实参个数属非核心场景（§3.1）：不做聚合层校验，两条路径各自快速失败——字节码路径多传忽略 / 少传 `ArrayIndexOutOfBoundsException`，句柄路径 `IllegalArgumentException` |
| M-INV-10 | 公开接口与机制接口不互相继承：公开 `*Invoker` 以 `sealed` 声明且仅 permits 对应聚合 `*Accessors`，`Raw*Invoker` 只由基础 invoker 与生成类实现；统一索引 → 局部索引只在聚合层映射一次，基础层只接受局部索引，不做二次换算、不复制 `Object[]`、不装箱、不引入 adapter 包装。新增条目只走 `default` 方法，不改 `permits` 列表 |
| M-INV-11 | 持有 `Field` / `Method` 的重对象缓存由各使用点直接持 Caffeine `Cache<Class<?>, …>`，统一弱键弱值：`get(key, loader)` 对同一 Class 的首次构建原子执行；条目无强引用时随 GC 回收，回收后按同源规则重建，不承诺实例身份。生成结果缓存不用该结构，改用以目标 Class 为键的 `ClassValue`：同一 Class 复用同一生成结果，条目随 Class 卸载回收；小元数据（`String` / `int` / `enum`）同样只允许 `ClassValue`；带视图或组合键的缓存拆成按 Class 的独立实例，不得以每次新建的 record 作弱键 |

### 4.4 构造器域（C-）

| 编号 | 约束 |
| :--- | :--- |
| C-INV-01 | 两条基础实现与聚合层共用 `resolveConstructors` 的同一索引空间 |
| C-INV-02 | `newInstance()` 绑定目标类参数个数为 0 的构造器，与索引、视图顺序无关；不存在时抛 `IllegalArgumentException` |
| C-INV-03 | 父类构造器不进入索引；abstract / enum 构造器不入索引 |
| C-INV-04 | 非法索引在路由前抛 `IllegalArgumentException`，消息取统一前缀 |
| C-INV-05 | 目标构造器无参时不读取 `args`；`newInstance(<无参构造器索引>, null)` 成功 |
| C-INV-06 | 字节码失败或评分超阈值时回退 MethodHandle，调用方 API 不变；回退路径的异常类型与消息须与字节码路径一致（含 `args == null` 且构造器有参时的 `NullPointerException`） |
| C-INV-07 | 生成类以 `NESTMATE` 隐藏类定义，owner 取目标类自身 |
| C-INV-08 | `newInstance()` 必须保持独立零参实现，不得转发到 `newInstance(int, Object...)`；该路径不校验索引、不组装参数数组 |

### 4.5 成员解析（R-）

| 编号 | 约束 |
| :--- | :--- |
| R-INV-01 | 使用说明 是成员准入的唯一契约；实现细化不得新增 使用说明 未声明的准入行为 |
| R-INV-02 | 解析结果是索引空间的唯一事实来源；下游不得重新执行成员准入判断 |
| R-INV-03 | 按 使用说明 应入索引的成员全部出现，应排除的成员全部不出现 |
| R-INV-04 | 顺序遵循「子类声明在前、父类声明在后、同类内可写性 → 字段类型 → 视图顺序」；顺序变更必须同步索引相关用例与字段字节码写入器 |
| R-INV-05 | `private` 成员与 `private` 构造器在解析阶段与其他权限一视同仁 |
| R-INV-06 | 构造器列表不包含父类构造器 |
| R-INV-07 | 列表内同一反射成员对象只出现一次；字段父子同名属于不同对象、两份都保留，方法父子同签名按签名去重只留子类一份 |
| R-INV-08 | 同一目标类重复调用同一入口，返回顺序与内容一致 |
| R-INV-09 | 同一目标类的解析结果按类缓存并返回不可变列表；缓存命中不得改变 R-INV-03 / R-INV-04 / R-INV-07 / R-INV-08 的任何一项。不可构造分类结果可缓存，但异常实例不得缓存，重抛必须新建异常且类型、消息、时机一致 |
| R-INV-11 | 解析规模防护超限必须显式拒绝，不得静默截断成员清单（成员数、继承链深度） |

### 4.6 预算评分（S-）

| 编号 | 约束 | 验证方式 |
| :--- | :--- | :--- |
| S-INV-1 | `N ≥ 1` 时，相同 (N, ΣK) 输入下，构造器 score 略高于方法 score | 同输入对比较 |
| S-INV-2 | score 对 N 和 ΣK 均单调递增 | 极值点比较 |
| S-INV-3 | 方法域与构造器域共享同一预算分母与每参数成本，仅尾部开销与每成员基础不同 | 常量剖面核对 |
| S-INV-4 | score = 1.0 对应的估算体积恰好为 `CODE_SIZE_BUDGET_BYTES` | 直接代入 |
| S-INV-5 | 安全区判定（score ≤ 1.0）下，真实体积不超过 65535 | 估算取上界 + 安全系数覆盖唯一低估源 |

## 5. 决策与取舍汇总

本文件执行规则之外的关键决策、边界与代价汇总如下，供快速定位；具体决策落点已在对应章节标注。

| 决策 | 取舍 | 代价 |
| :--- | :--- | :--- |
| 基础层 / 聚合层分两层 | 基础层只服务本类、索引连续最快；聚合层补继承链与统一索引 | 接口被密封，调用方无法自行实现或替换 |
| 局部索引与统一索引分开 | 基础层按声明类连续编号，聚合层按声明类定宽位打包统一索引并一次位运算路由 | 统一索引出现未分配空洞，需由查询入口返回有效索引 |
| 字段父子同名两份都保留 | 按名命中子类，按 `Field` 对象精确命中父类 | — |
| 方法覆写按签名去重 | 父子同签名只留子类声明 | 需要父类签名视图时用父类自己的访问器 |
| 两路径不强求全场景一致 | 只守数据安全红线与核心校验 | 非核心场景（实参个数不符等）各自快速失败 |
| 聚合层不做对外语义校验 | 校验落在拥有机制的实现内 | 聚合层只保护自身数组上界 |
| 字段特化入口自校类型 | 句柄自动适配会静默放过不匹配 | 特化入口多一次类型判断，只落错误路径 |
| 查询只提供两种入口 | 未命中返回哨兵值、不抛异常 | 无法区分"不存在"与"权限不可访问" |
| 构造器只有一层索引 | 不参与继承，无路由无转换 | — |
| 无参构造器按参数个数 0 定位 | 与索引、视图顺序无关 | 目标类无无参构造器时统一异常失败 |
| 解析器是唯一收敛点 | 准入 / 排序 / 编号一次做完 | 准入或排序一改，全部访问器同时受影响 |
| 失败分两层 | 目标类型不成立抛异常；单成员不合规逐个跳过 | 不影响其余成员 |
| 缓存弱键弱值 | 条目随 GC 回收，按同源规则重建 | 不承诺实例身份 |
| 拿不到私有访问权时优先生成 public 字节码 | 只访问 public 成员，失败回退句柄 | 这类目标不承担句柄固定开销 |
| 先算体积分再决定生成 | 判断提前到生成之前 | 调用方需自己接上降级判定 |
| 安全边界 vs 降级线独立 | 边界兜底"能不能生成"，降级线决定"值不值得" | 两条线互相独立 |

## 6. 实现细化与契约差异

### 6.1 访问器

| 项 | 使用说明 | 当前实现 | 性质 | 处理 |
| :--- | :--- | :--- | :--- | :--- |
| 目标方法自身异常 | 两路径均原样透出（含受检异常），不包装或转换 | 方法域两路径对 `ClassCastException` 与目标方法抛出的全部异常均原样透出；MethodHandle 路径的受检异常经 sneaky-throw 助手抛出，不产生包装层；MethodHandle 路径参数个数不符由 JDK 自然抛 `WrongMethodTypeException`，不再包装为 `IllegalArgumentException` | 使用说明 契约 + 实现约定 | 已完成：`RuntimeException` / `Error` / 受检异常三类原样透出；参数个数不符交由 JDK 自然抛错 |
| 构造器域两条路径异常 | 索引越界、引用类型不兼容、构造器自身异常两路径一致；参数数量不符不承诺统一 | 已收敛：`ConstructorHandleInvoker` 参数数量不做显式校验，交由 JDK 自然抛错；无参构造器 `asSpreader(0)` 校验数组长度；构造器自身异常经 sneaky-throw 原样透出 | 使用说明 契约 | 已完成：索引越界与构造器自身异常两路径一致；参数数量不符交由 JDK |
| 模块未开放 / 无反射授权 | 可访问范围随模块开放度变化；整体不可访问时空 `Optional` | 已按三档实现：`PUBLIC_ONLY` 只保留 public 成员，优先用 public 模式字节码（定义在 core 包、非 NESTMATE），失败回退 `publicLookup` 句柄；`NONE` 返回空 `Optional`；不泄漏访问异常 | 使用说明 契约 | 已完成 |
| 回退触发 | 字节码创建失败或评分超阈值 | 另含生成异常、`LinkageError`、nestmate 定义失败 | 实现防御 | 保留，不改变对外语义 |
| 隐藏类目标 | 整体不可访问，空 `Optional` | `AccessCapability` 探针对 `isHidden()` 直接返回 `NONE`，聚合层早退，不进入解析与生成 | 使用说明 契约 | 已完成 |
| 无参创建绑定 | `newInstance()` 调用无参构造器，缺失抛 `IllegalArgumentException` | 构建期按参数个数 0 定位，与索引、视图顺序无关 | 使用说明 契约 | 已修正；不再绑定索引 0 |
| 无参索引命中 `newInstance(int, Object...)` | 未声明内部路由 | `ConstructorAccessors` 直接透传；字节码路径无参分支 `NEW+DUP+INVOKESPECIAL` 不读 args（多传静默忽略）；MethodHandle 路径 `asSpreader(0)` 校验数组长度（多传抛 `IllegalArgumentException`） | 实现约定 | 已分化：多传参数仅字节码路径静默忽略 |
| 返回类型匹配口径 | 未声明 | `Class` 引用相等 | 实现约定 | 保留 |
| 句柄路径超过 10 参数 | 未声明 | `invokeWithArguments` 扁平数组展开 | 实现约定 | 保留 |
| `args == null` 且该索引为有参构造器 | `NullPointerException`（使用说明） | 字节码路径 AALOAD 越界抛 `NullPointerException`；MethodHandle 路径由 JDK 自然抛错；无参构造器多传参数仅字节码路径静默忽略，MethodHandle 路径 `asSpreader(0)` 抛 `IllegalArgumentException` | 使用说明 契约 | 已分化：参数数量交由 JDK 自然抛错 |
| 消息前缀与校验落点 | 未声明 | `MessagePrefixes` 统一；聚合层仅保护自身路由数组访问，方法域越界异常形态在异常路径翻译；字段域与方法域全部入口的非法索引由生成方法分派校验抛出（tableswitch default 或 N=1 直接路径索引比较），字节码基础 invoker 为纯工厂；构造器域 `ConstructorByteCodeInvoker` 已退化为纯工厂，索引边界校验在 `ConstructorHandleInvoker` 的 `checkIndex` 完成 | 实现约定 | 已完成 |
| 字段校验落点 | 未声明 | 聚合层（FieldAccessors）仅做上界检查保护自身路由数组访问；`FieldByteCodeInvoker` 是返回生成类实例的工厂，无委托层、不校验，合法性由生成方法分派校验决定：N>1 由 tableswitch 分派区间、N=1 直接路径在实例强转后比较唯一合法局部索引，非法均经统一工厂抛 `Invalid field index`；VarHandle 回退路径仅保留索引边界校验（`[0, N)`），写 final 字段由 VarHandle 自然抛 `UnsupportedOperationException`，特化入口类型不匹配由 JDK 自然抛 `ClassCastException` | 实现约定 | 已完成 |
| 方法校验落点 | 未声明 | 聚合层（MethodAccessors）以 `index < primaryLimit` 走 0 号段专用 `primaryInvoker` 直接转发原索引，其余段以 `index >>> shift` 读取 invoker、以 `index & mask` 解析局部索引；`MethodByteCodeInvoker` 是纯工厂、返回生成类实例本身、无委托层；`MethodHandleInvoker` 保留 `checkIndex`，删除 `checkReturnType` 与 `declaredReturnTypes` 数组，特化入口类型不匹配由 JDK 自然抛 `ClassCastException`；参数个数不符由 JDK 自然抛 `WrongMethodTypeException` | 实现约定 | 已完成 |
| 构造器数量校验落点 | 未声明 | 聚合层（ConstructorAccessors）直接透传；索引边界校验在 `ConstructorHandleInvoker.checkIndex` 完成；`ConstructorByteCodeInvoker` 退化为纯工厂，参数数量不做显式校验；`ConstructorHandleInvoker` 统一用 `asSpreader(Object[].class, paramCount)`，无参用 `asSpreader(0)`，参数数量交由 JDK 自然抛错 | 实现约定 | 已完成 |
| 通用 `set` 同时实例为 `null` 且值不兼容 | 未声明两错的优先级 | 字节码路径先报值类型不符（`ClassCastException`），handle 路径先报空实例（`NullPointerException`）；字段均不被修改 | 实现约定 | 保留；两路径异常类型不同，无状态副作用 |
| 方法域零参定长入口 | 未声明零参重载 | 公开接口保留接口 `default` 转发同类型变长入口（共享 `ReflectUtil.EMPTY_PARAMS`）；聚合层显式覆盖 8 个零参入口并直接委派基础层零参入口；句柄路径由 `MethodInvoker` 的 8 个 `default` 统一实现；字节码路径只对存在对应返回类型零参方法的类型生成真实 `<t>Invoke0(int, Object)`（命中类型段直接返回、段外回退变长入口、无匹配类型保持 `default`），单片体超阈值时分片并生成 `bytebean$prim$<t>$<shard>` 私有叶子；`ByteCodeBudgetScore` 估算模型不变；约定见 M-INV-09 | 实现约定 | 保留；`default` 仅为接口自洽或无匹配类型时的兜底，实际调用路径按上述分层直达 |
| 公开接口与机制接口分层 | 未声明 | `MethodInvoker` / `FieldInvoker` / `ConstructorInvoker` 以 `sealed` 声明且仅 permits 对应聚合 `*Accessors`，与 `Raw*Invoker` 不互相继承；基础工厂返回 `Raw*`，聚合层字段与数组元素为 `Raw*` 且保持 `final`；约定见 M-INV-10 | 实现约定 | 保留；基础工厂返回类型因此由公开接口改为机制接口，属机制层源码兼容性变化；密封后外部无法再实现公开接口，属对外 API 收紧；机制接口与基础实现不承诺兼容：`core.invoker.*` 虽随包导出，但以类 Javadoc 声明非契约；公开接口已 `sealed`，外部无法再实现 |
| 方法域参数个数不符 | 非核心场景（§3.1）：不承诺统一异常类型 | 聚合层不校验；字节码路径少传抛 `ArrayIndexOutOfBoundsException`、多传忽略；句柄路径由 JDK 自然抛 `WrongMethodTypeException`，不再包装为 `IllegalArgumentException` | 契约收缩 | 已落地：交由 JDK 自然抛错 |
| 方法域按名维度 `indexOfName` | 已列入口：不约束参数与返回类型 | 按名命中统一索引中首个同名方法 | 使用说明 契约 | 保留 |
| `*Invoker` 接口定位 | 已声明三接口由 core 自身实现、不是扩展点，新增入口可用 `default` 提供 | 三接口以 `sealed` 声明、仅 permits 对应聚合入口，非 SPI；新增入口可用 `default` 提供 | 使用说明 契约 | 保留（见 M-INV-10） |
| `core.internal.support` 可见性 | 未声明 | 整包不导出，非契约性由模块边界承担；包内类型不对模块外可见 | 实现约定 | 保留；降为包私有属二进制不兼容，只在主版本执行 |

### 6.2 成员解析

| 项 | 使用说明 | 当前实现 | 性质 | 处理 |
| :--- | :--- | :--- | :--- | :--- |
| 同一声明类内排序 | 可写性 → 字段类型 → 视图顺序 | 类型段位固定为八种基本类型加引用类型；最后一级沿用原始反射视图同类成员相对顺序（类加载快照，同进程稳定） | 使用说明 契约 | 保留 |
| 字段 synthetic | 可读、可写 | 按普通实例字段收录；若同时 `final` 则只读 | 使用说明 契约 | 保留 |
| 方法 synthetic / 桥接 | 可索引、可调用 | 按普通实例方法收录 | 使用说明 契约 | 保留 |
| 方法域原始视图 | 按签名（返回类型 + 方法名 + 参数类型）去重、子类优先 | 消费 `ReflectUtil.getMethods`，不再自行沿继承链收集 | 使用说明 契约 | 保留 |
| 构造器 synthetic | 可索引、可创建 | 按普通构造器收录 | 使用说明 契约 | 保留 |
| 非 `static` 内部类构造器 | 可索引、可创建，调用时多传外部类实例 | 按普通构造器收录，不再过滤外部实例首参 | 使用说明 契约 | 保留 |
| 类级入参校验 | 未声明 | `null` 抛 `NullPointerException`；primitive / void / 数组抛 `IllegalArgumentException` | 实现细化 | 保留 |
| 解析结果缓存与列表可变性 | 未声明 | 按目标类用弱键弱值 Caffeine 缓存解析结果；装配链末端以 `Stream#toList()` 冻结，返回不可变列表；条目可被 GC 提前回收，重建结果与原值顺序与内容一致；调用方只读，不依赖实例身份 | 实现细化 | 保留 |
| 不可构造分类结果 | 未声明 | 接口 / abstract / enum 的原因字符串按 Class 弱键缓存（值为字符串，不引用 Class），异常实例每次新建 | 实现细化 | 保留 |
| 解析规模防护 | 未声明 | 继承链深度 128、单域成员数 10000，见 §3.5.7 | 实现细化 | 保留 |

## 7. 测试文档

| 测试域 | 文档 | 覆盖 |
| :--- | :--- | :--- |
| 字段访问 | [`../测试用例/字段访问测试设计与用例.md`](../测试用例/字段访问测试设计与用例.md) | 字段域准入、索引、路由、分派与异常 |
| 方法访问 | [`../测试用例/方法访问测试设计与用例.md`](../测试用例/方法访问测试设计与用例.md) | 方法域准入、覆写、分桶、分片与异常 |
| 构造器访问 | [`../测试用例/构造器访问测试设计与用例.md`](../测试用例/构造器访问测试设计与用例.md) | 构造器域索引、无参入口、数量校验与异常 |
| 内部机制 | [`../测试用例/内部机制测试设计与用例.md`](../测试用例/内部机制测试设计与用例.md) | 成员解析、预算评分、分片、访问能力、缓存 |

用例以 使用说明 与本文件为预期来源，不得用测试现状反向改写契约。阈值校准的实测记录见 `docs/性能报告/0.6.0-JMH性能报告.md`，本文件不写实测数值。
