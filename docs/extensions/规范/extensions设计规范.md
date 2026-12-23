# extensions 设计规范

extensions 在 core 的索引化访问之上做属性配对、计划缓存与批量执行，对外能力由复制与类型转换两部分构成。本文件是 extensions 领域唯一规范：对外契约以 [`README.md`](../../../README.md) 为唯一来源，本文件承载执行规则、决策取舍与不变量。

## 1. 依据与范围

- 契约来源：[`README.md`](../../../README.md) 的「模块与能力」「快速上手 / bytebean-extensions」「公共 API」「BeanCopier 复制范围说明」。
- 覆盖范围：复制（入口分派、成员视图、配对、计划缓存与执行）与转换（接口形态、注册表、查找规则、内置集合）两个领域。
- core 的索引化访问由其规范承载（[`../../core/规范/core设计规范.md`](../../core/规范/core设计规范.md)）；本文件只消费 core 的公开访问器，边界见 §3.6。
- README 未声明的缓存结构、null 覆盖细节、失败形态、包内组织与内置转换器细则标为「实现约定」，集中在 §5。

## 2. 公共入口与调用模型

### 2.1 复制入口

**定位**：复制与类型转换合成 extensions 的对外能力。core 把成员访问变成可缓存的索引化调用，extensions 只在其上做属性配对、计划缓存与批量执行，不自带第二套反射或字节码生成。复制是浅拷贝，不负责深度图遍历。

分工也决定了边界：复制解决「结构与名称」的对齐，转换解决「值类型」的差异；两者都不猜业务语义。

入口签名与用途以 README「复制入口」表为准：

| 入口 | 目标创建 | 写入方式 | 依据 |
| :--- | :--- | :--- | :--- |
| `BeanCopier.copy(O, Class<T>)` | 创建：Bean 调 public 无参构造器，Record 调 public 规范构造器 | 属性填充 | README |
| `BeanCopier.clone(T)` | 创建：目标类型取 `origin.getClass()` | 属性填充 | README |
| `BeanCopier.copyInto(O, T)` | 不创建，写入已有实例 | 就地写入并返回同一引用 | README |
| `BeanCopier.copy(O, Class<T>, ConverterRegistry)` | 同 `copy` | 按注册表转换后写入 | README |
| `BeanCopier.copyInto(O, T, ConverterRegistry)` | 同 `copyInto` | 按注册表转换后就地写入 | README |

- 复制是浅拷贝：只搬运引用，不克隆可变对象（README）。
- `clone` 等价于 `copy(origin, origin.getClass())`：运行时类型不可实例化或缺少 public 构造器时抛 `IllegalArgumentException`（README + 实现约定）。
- `copyInto` 的 Record 目标不入索引、不可就地写（README）；实现抛 `IllegalArgumentException`（实现约定，见 §5）。
- `origin` 为 `null`、`copy` 的 `targetClass` 为 `null`、`copyInto` 的 `target` 为 `null` 时抛 `NullPointerException`（实现约定）。
- 目标可创建性只看目标类自身声明的 public 构造器，与运行期模块开放度无关：Bean 目标须为可实例化类型且带 public 无参构造器，Record 目标须带 public 规范构造器；不满足时 `copy` 抛 `IllegalArgumentException`（实现约定）。
- core 抛出的访问异常由 core 抛出，extensions 不包装（实现约定）。
- `BeanCopier.clearCaches()` 清空全部计划缓存：空缓存上重复调用无副作用、不抛异常（README 复制入口表）。

**入口取舍**：复制入口沿两个维度展开——目标从哪来（自动创建 / 写入已有对象 / 以运行时类型克隆），以及是否带转换配置。按这两维切分而不是堆叠选项参数，是因为最常见的新建 DTO 与回填已有对象差别只在写入方式，其余参数保持一致才便于记忆。

目标既可以是普通 Bean 也可以是 Record：Bean 走无参构造器加 setter，Record 由规范构造器整体重建。由此产生一条硬边界——就地写无法改写 Record，遇到该组合直接拒绝，而不是悄悄退化成「重建后复制字段」。代价：拒绝即失败，调用方需要事先区分目标形态；换来的是不会出现「看似成功但对象未变」的静默错误。

### 2.2 转换入口

```java
public interface Converter<F, T> {
    ConverterKey getKey();      // 来源与目标类型对
    T convert(F from);          // 值转换，不感知字段名
}
```

- `getKey()` 返回 `ConverterKey(fromType, toType)`；查找按 record 的 `equals` 精确匹配，与字段名、属性名、继承关系无关。
- `convert` 只做值转换，不声明受检异常；实现抛出的运行时异常原样向外传播。
- `Converter.of(fromType, toType, fn)` 是便捷工厂：三个入参均 `Objects.requireNonNull`，任一为 null 抛 `NullPointerException`。
- `ConverterKey` 是 `(fromType, toType)` 两个 `Class<?>` 的 record，只承载类型对。
- 复制器的 Registry 重载即为转换的接入点；与复制计划的交互见 §3.4。

## 3. 领域规则

### 3.1 复制范围

README「BeanCopier 复制范围说明」是唯一准入契约；下表只列实现落点。

| 对象 | 准入形态 | 权限 | 可复制 | 实现落点 |
| :--- | :--- | :--- | :--- | :--- |
| Bean 来源 | `getXxx`（无参）、`isXxx`（无参且返回 `boolean` / `Boolean`） | `public` | ✅ | `BeanNamingUtil.getterMap` |
| Bean 来源 | `getXxx` / `isXxx` | `protected` / 包私有 / `private` / `static` | ❌ | 同表按 public + 非 static 过滤 |
| Bean 来源 | `Object` 声明的方法 | — | ❌ | `visibleInstanceMethods` 排除 `declaringClass == Object` |
| Bean 来源 | 无 getter 的字段（含 `public` 字段） | — | ❌ | 来源视图只取 getter，不读字段 |
| Bean 来源 | synthetic 方法、桥接方法 | — | ❌ | `visibleInstanceMethods` 按 `isSynthetic() \|\| isBridge()` 排除，不进入复制视图 |
| Bean 目标 | `setXxx`（恰好一参） | `public` | ✅ | `BeanNamingUtil.setterMap` |
| Bean 目标 | `setXxx` | `protected` / 包私有 / `private` / `static` | ❌ | 同表按 public + 非 static + 单参过滤 |
| Bean 目标 | 无 setter 的属性（`final` 字段、只读属性） | — | ❌ | 来源 / 目标配对失败即跳过 |
| Record 来源 | 分量同名无参访问器 | `public` | ✅ | `BeanNamingUtil.noArgAccessorMap` |
| Record 目标 | 规范构造器（按分量类型序列） | `public` | ✅（仅 `copy`） | `ConstructorAccessors` 索引定位，`copyInto` 入口拦截 |
| Record 目标 | 就地写入 `copyInto` | — | ❌ | 入口层拦截 |

**配对只认 JavaBean 约定的访问器，不读字段**。理由是字段可写会绕过封装与校验，且同名遮蔽、继承重载在字段上给不出稳定语义；访问器是调用方本来就暴露的契约面。

### 3.2 配对与过滤

依据 README「配对过滤」及公共 API 示例：

1. 来源按模型取视图：Bean 取 JavaBean getter（`get/is`），Record 取分量同名无参访问器；目标按模型取 Bean setter 或 Record 分量序列。
2. 名称归一：去前缀后首字母小写；`setName ⇄ name`、`getName ⇄ name`、`isActive ⇄ active`（实现约定）。
3. 查找顺序为「裸字段名 → `isXxx` → `getXxx`」；同名 `isXxx` 与 `getXxx` 并存时 `getXxx` 被遮蔽，即使类型更匹配也不改变选择（README + 实现约定）。
4. 类型匹配：严格路径要求来源返回类型与目标类型 `Class.equals`，不匹配即跳过；带 Converter 注册表时允许类型不完全相等的成员进入计划，执行期按 `(来源类型, 目标类型)` 查表，未命中且类型不匹配仍跳过（README + §3.9~§3.10）。
5. 名称归一后不匹配、类型不匹配且无匹配 Converter 的属性不复制；目标独有属性保持默认值。
6. 多个同名重载按参数形态先过滤（getter 无参、setter 单参），同键冲突保留子类优先的首个声明（实现约定）。

**同名重载与严格类型匹配的取舍**：同名重载在真实类型层次里常见，实现选择先按形态过滤、冲突时保留子类声明，不抛异常打断复制——歧义在构建期就已收敛，不值得让调用方为每个类型对处理异常。严格类型匹配同理：宁可跳过也不做隐式转换。隐式转换的失败往往到业务层才暴露，代价高于显式注册一个转换器。

### 3.3 四种复制模型

由「来源是否 Record × 目标是否 Record」决定，模型由 `CopyResolver` 推导：

| 模型 | 驱动侧 | 返回值 | 缺失属性 |
| :--- | :--- | :--- | :--- |
| BEAN_TO_BEAN | 目标 setter 列表 | 新 Bean 或原 `target` | 保持默认值；来源值为 `null` 时不覆盖（实现约定） |
| RECORD_TO_BEAN | 目标 setter 列表 | 新 Bean 或原 `target` | 同上 |
| BEAN_TO_RECORD | 目标 Record 分量列表 | 新 Record 实例 | 缺失或类型不匹配传 `null`（实现约定） |
| RECORD_TO_RECORD | 目标 Record 分量列表 | 新 Record 实例 | 同上 |

BEAN_TO_RECORD / RECORD_TO_RECORD 的 `copyInto` 在入口层拦截，不进入解析。

**模型决定 null 与缺失属性的语义**：就地写遇到 null 不覆盖目标原值，重建时 null 会进入组件或交给转换器。这个差异是有意的——就地写要保护调用方已有的数据，重建则允许用默认值补齐。统一成一种语义会牺牲一边：要么回填被抹掉，要么 Record 无法补默认值。

### 3.4 计划解析、缓存与执行

1. `registry == null || isEmpty()` 时规范化为严格匹配快路径；registry 非空时同一份计划在执行期逐属性查表。两条分支共用同一次解析与同一份缓存（实现约定）。
2. 按 `CopyKey(originClass, targetClass)` 查缓存，命中直接执行；键只含来源类与目标类，Registry 不入键、也不进入计划内容（实现约定）。
3. `CopyResolver` 按模型分派 → 选来源视图 → `CopyPlanBuilder` 配对 → 产出不可变就地写 `CopyAction[]` 或 Record 重建计划（getter 索引数组 + 构造器索引）。
4. 执行按计划调用 core 索引化 API；就地写与重建分别收敛到 `CopyPlanBuilder.buildInPlaceCopier` / `buildRecordRebuildCopier`，解析器不复制配对逻辑。
5. 缓存为单层强键 + 弱值，并设 `maximumSize(2048)` 与 `expireAfterAccess(10 分钟)`：缓存键为 `CopyKey(originClass, targetClass)`，按记录值相等比较；值为 `weakValues()`。`cache.get(key, loader)` 对相等键原子执行，同一类型对的并发首次调用（含每次新建的相等键）只构建一次（实现约定）。
6. 计划值被 GC 回收或条目访问过期后移除，键与计划对 Class 的引用随之释放；同一类型对再次调用按相等键重建。条数上限与访问过期只为封顶与自动清理，不作为语义：淘汰后重建的计划内容与行为不变。构建抛异常时不写入缓存，下次调用重新构建（实现约定）。
7. 创建入口在类型对首次调用时（缓存未命中）完成目标可创建性校验，只判目标类自身声明的 public 构造器，不读运行期模块开放度：Bean 目标须非 primitive / 数组 / 接口 / abstract / enum，且 `ReflectUtil.getNoArgConstructor` 返回的零参构造器为 `public`；Record 目标须按 `getRecordComponents()` 的类型序列定位到 `public` 规范构造器（JLS 下 public record 必有 public 规范构造器）。校验通过后，Bean 目标由 `ConstructorAccessors.newInstance()` 创建、Record 目标由重建计划创建，后续每份对象不再校验或解析构造器。执行期仍取不到构造器访问（模块限制）时按环境兜底抛 `IllegalArgumentException`，消息不出现 core 概念。`copyInto` 不经过该校验——合法就地写目标可以没有无参构造器（实现约定）。
8. 就地写计划在构建期固化每个属性的执行方式，`CopyAction` 保存类型码（`typedCode`）、严格匹配标记（`strictMatch`）与预构建的 `ConverterKey`：两侧类型相同且为基本类型时类型码非 0，空查找（`ConverterLookup.NONE`）直接走 `intInvoke` / `invokeInt1` 等定长入口；非空查找时逐属性调用查找函数，未命中的基本类型属性仍走类型化入口，仅命中 converter 的属性走 `invoke` / `invoke1` 并装箱；引用类型恒走 Object 路径。执行期不再比较类型、不再构造 `ConverterKey`，计划结构与注册表解耦（实现约定）。
9. `BeanCopier.clearCaches()` 清空两份计划缓存（`invalidateAll` 后 `cleanUp`），供共享 ClassLoader 场景在容器卸载前释放强键对来源 / 目标 Class 的引用；清空后下一次调用按需重建，复制结果与异常形态不变；空缓存上重复调用无副作用、不抛异常（README 复制入口表）。

**为什么是强键加弱值**：复制采用「一次解析、多次执行」——首次按来源类与目标类生成不可变计划，后续调用直接执行。键必须按值相等比较，值则只被弱引用。键用值相等而非引用相等，是因为每次调用都会新建键对象，按引用比较会退化为每次重建计划。值用弱引用，是为了不把 DTO 类钉在内存里：计划一旦不再被需要即可回收，类才能随加载器卸载。

否决过的方案：弱键让实现按引用比较，新建的键永远命不中，等于没有缓存；两层缓存的第一层强引用窗口会长期钉住常用类型，还多一层结构与容量参数要维护；软引用值把回收时机交给堆压力，缓存行为随 GC 抖动、不可预期；按类分桶缓存越过了「只放小元数据」的定位，桶内强引用同样钉住目标类；无界强引用最简单，但永久持有类引用，与可卸载目标直接冲突。

代价与兜底：强键在共享加载器场景下可能短暂拖住已卸载应用的类，因此提供主动清空缓存的入口。条数上限与访问过期只用于封顶和清理不活跃条目，不承担语义；计划被淘汰后重建，结果一致。解析失败不写入缓存，坏条目不会留下。

### 3.5 null 与 Record 重建

- 就地写：来源值为 `null` 时不覆盖，目标保持原值（README 快速上手示例）。
- Record 重建：按 `getRecordComponents()` 的分量顺序与类型序列定位规范构造器；缺失或类型不匹配的组件传 `null`，拆箱异常原样传播（实现约定）。
- 带 Converter 时，就地写跳过 `null`，重建允许转换器处理 `null`（实现约定）。

### 3.6 依赖与包结构（实现约定）

- core 出机制、extensions 出策略：只依赖 `bytebean-core` 的公开访问器与 `core` 包的 `ReflectUtil` / `ExceptionCode`，不依赖 `core.internal.bytecode` / `core.internal.support` 下的内部实现，也不直接使用基础 invoker 实现类。
- 公开 API 与实现细节分处两个包：`copier/` 只放对外承诺的 `BeanCopier`、`Converter`、`ConverterKey`、`ConverterRegistry`；计划模型、解析器、构建器与命名工具集中在未导出的 `copier/internal/`，其中 `CopyKey` / `CopyFunction` / `CopyResolver` / `ConverterLookup` 供缓存与基准使用，`ConverterRegistry` 的 `lookup` / `isEmpty` 收为包内、由 `BeanCopier` 构造 `ConverterLookup` 后跨包传递，非契约性由包不导出承担，不承诺外部兼容。模块只导出 `copier/`，内部包在模块路径上不可访问（边界见 [`../../工程规范.md`](../../工程规范.md) §4.3）。
- 缓存依赖由 `bytebean-shaded-caffeine` 提供，不向调用方传递。

### 3.7 与 core 的依赖边界

extensions 只允许依赖 core 的公开面（定义见 [`../../core/规范/core设计规范.md`](../../core/规范/core设计规范.md) §2.5）：三域访问器、三个调用接口、三个基础 invoker、`ReflectUtil`、`ExceptionCode`。

禁止直接引用 core 的 `bytecode` 包（类生成器、分片骨架、生成产物）与 `support` 下的实现类型，包括 `ByteBeanMemberResolver`、`MethodGroup`、`MethodAccessMeta`、`*ByteCodeInvokerGenerator`。需要新的成员能力时先在 core 提供公开入口，不得为省事直接引用内部实现。

成员可用性统一以 `indexOf*` / `indexOfMethod` 返回 `-1` 判定，extensions 不复刻 core 的准入规则；枚举顺序按统一索引排序，保证子类声明在前。

`bytebean-benchmarks` 是不发布的内部工程，不受本条限制。

### 3.8 复制能力缺口评估

与同类库对照后确认的未支持能力。均为候选，未实现，不影响当前契约。

| 能力 | 对照 | 业务价值 | 实现代价 | 结论 |
| :--- | :--- | :--- | :--- | :--- |
| 属性忽略 `ignoreProperties` | Spring `BeanUtils.copyProperties(source, target, String... ignoreProperties)` | 中：排除敏感字段、审计字段、只读派生字段 | 高，见下 | 候选，不在 0.6.x 实现 |
| 可编辑类型限制 `editable` | Spring `copyProperties(source, target, Class<?> editable)` | 低：仅多态复制场景 | 中 | 不采纳 |
| 源 `null` 覆盖目标 | Spring 默认覆盖 | — | 无，属语义选择 | 不采纳，保持 §3.3 的「源为 `null` 不覆盖」 |

属性忽略的实现代价：

1. **计划形状随忽略集变化**：配对在计划构建期完成（§3.2），忽略必须在这一步过滤，忽略集不同的计划不能共用。`ConverterRegistry` 不参与计划键，是因为它只影响执行期取值（§3.4），忽略集不具备这一性质。
2. **计划键需扩展**：`CopyKey` 增加忽略集维度，按不可变集合的值相等比较；同一类型对的计划条数按忽略组合放大，需调用方复用同一集合实例或常量集合。
3. **入口数量翻倍**：每个复制入口各需增加忽略重载，入口数量翻倍。若实现，优先以参数对象（`CopyOptions`）收敛，不再按重载扩张。
4. **与 `copyInto` 的交互**：忽略属性在就地写入时不写入，目标保留原值，与「源为 `null` 不覆盖」（§3.3）正交，需分别覆盖测试。

替代方案：目标侧不提供 setter，或复制后手工置空；不如显式忽略清晰，但零 API 成本。

### 3.9 转换注册表

**转换器绑定的是「来源类型 → 目标类型」这一对，不绑定字段名、不按属性名配置、没有继承链搜索、没有全局兜底**。理由是可预测：一个转换器在整次复制里对同类型对普遍生效，不必为每个字段重复声明，也不会出现「某个字段悄悄用了另一条规则」。

`ConverterRegistry` 是唯一注册与查找容器，内部为 `ConcurrentHashMap<ConverterKey, Converter<?, ?>>`：

| 能力 | 签名 | 行为 |
| :--- | :--- | :--- |
| 空表 | `static empty()` | 全局共享的空单例；在其上 `register` 抛 `UnsupportedOperationException` |
| 注册 | `register(Converter)` | 覆盖式 `put`，同 key 后注册者胜出；返回 `this` 支持链式调用 |
| 批量注册 | `registerAll(List<Converter>)` | 逐个委托 `register`；参数为 null 抛 `NullPointerException` |
| 判空 | `isEmpty()`（包内） | 无任何条目时为 true；供 `BeanCopier` 归一为空查找 |
| 查找 | `lookup(ConverterKey)`（包内） | 精确取表，未命中返回 null；跨包只经 `BeanCopier` 构造的 `ConverterLookup` 使用 |

- 注册表本身可变：`new ConverterRegistry()` 创建后仍可继续 `register`，用于配置累积；只有 `empty()` 返回的单例只读。
- `register(null)` 抛 `NullPointerException`；`getKey()` 为 null 或类型字段为 null 时抛 `IllegalArgumentException`。
- 空表与"单次查找未命中"不同：前者 `isEmpty()` 为 true，后者只是包内查表返回 null。

### 3.10 转换查找规则

- **精确类型对**：仅 `(fromType, toType)` 完全相等才命中；不做 `Class.isAssignableFrom`、不追父类/接口、不做拆装箱兼容。
- **不按名称**：转换器无法绑定到某个字段或属性；同一类型对在整次复制内通用。
- **无全局兜底**：未注册即查表返回 null，不回退到 `Object` 或通用转换器。
- **无链式转换**：不尝试 A→B→C 的组合推导。
- **不变量**：同一注册表实例在无并发注册时，同一类型对的查表结果恒定；`ConcurrentHashMap` 支持并发注册与查找。

### 3.11 转换的执行位置与边界

- 转换只在复制执行期发生；配对阶段不调用 `convert`。
- 不带 Registry 的复制不执行转换；带 Registry 的复制在写入前逐属性用预构建 `ConverterKey` 调查找函数。
- 就地写路径：来源值为 null 时跳过转换；转换结果为 null 时跳过 setter。
- 重建路径：来源值为 null 时仍可进入转换，以支持 null → 默认值。
- 未命中转换器且类型不匹配时该属性不写入；未命中但类型严格匹配时直接写入。
- 转换器返回值的类型仍不兼容时，失败方式由复制执行路径决定。
- 与缓存的关系：缓存键只含来源类与目标类，`Registry` 不入键；入口层把 `registry == null || isEmpty()` 归一为 `ConverterLookup.NONE`（空查找）走严格匹配，非空时同一份计划在执行期逐属性调用查找函数；计划的配对内容与缓存生命周期见 §3.4。

**执行期生效的取舍**：它只在执行期生效——配对阶段允许类型不一致的成员进入计划，真正写值时再查表。由此得到一个重要取舍：转换配置不进入复制计划，同一类型对的计划与是否带配置无关，后注册的转换器对下一次调用立即生效，而不必为每种配置组合重复解析。代价是每次写入多一次查表，换掉了计划数量的组合爆炸。

**转换器的明确边界**：只做值到值，不读写字段、不做链式推导、不擅自把 null 换成别的值。它补的是类型缺口，不是复制语义。

明确不做的事：

- 不读取、不修改 Bean 字段；
- 不做链式转换；
- 不做按字段名的转换器规则；
- 不做隐式拆装箱或父子类兼容；
- 不替换 `null` 为其他值（除非转换器自身处理 `null`）；
- 不扩大作用域到 `isAssignableFrom`。

### 3.12 内置转换器集合

**默认集合的取舍**：只收无歧义、无格式参数的标准转换——字符串与数值、布尔、字符、ISO 日期时间、`UUID`，以及数值转字符串与无损拓宽。带格式参数的一律留给调用方——否则就要为一组格式参数设计一套配置模型，复杂度远超收益。枚举也不进默认集合，因为默认集合在启动期无法预知调用方的枚举类型。窄化转换与父子类兼容同样排除，它们会静默丢精度或掩盖类型设计问题。

入口返回新注册表而不是共享单例：注册表可变，共享会让一个场景的覆盖污染其他场景。代价是每次调用都构造一份，在构建一次、长期持有的用法下可忽略。

`ConverterRegistry.defaults()` 返回已注册内置转换器的新注册表，可继续链式 `register` 覆盖；未注册的类型对仍按 §3.10 严格匹配处理。

入口只增加一个公开方法，不新增公开类型：

```java
public static ConverterRegistry defaults()
```

返回新实例，已注册下表全部转换器，可继续链式 `register` 覆盖（沿用同 key 后者覆盖的既有语义）。不返回共享单例：Registry 可变，共享会让一个场景的覆盖污染其他场景。

覆盖清单（共 31 个类型对，只收无歧义、无格式参数的标准转换）：

| 来源 → 目标 | 规则 |
| :--- | :--- |
| `String` → `Integer` / `Long` / `Short` / `Byte` / `Double` / `Float` / `BigDecimal` / `BigInteger` | `trim` 后按 JDK 解析规则；失败抛 `IllegalArgumentException` |
| `String` → `Boolean` | 忽略大小写与首尾空白匹配 `true` / `false`；其他值抛异常 |
| `String` → `Character` | 长度必须为 1，否则抛异常 |
| `String` → `LocalDate` / `LocalDateTime` / `LocalTime` / `Instant` / `Duration` | ISO-8601 解析；失败抛异常 |
| `String` → `UUID` | `UUID.fromString`；失败抛异常 |
| `Integer` / `Long` / `Short` / `Byte` / `BigDecimal` → `String` | `toString` |
| `Integer` / `Short` / `Byte` → `Long` / `Double` / `BigDecimal` | 无损拓宽 |
| `Long` → `BigDecimal` | 无损拓宽 |

异常统一为 `IllegalArgumentException`，消息 `Cannot convert '<值>' to <目标类型>`，原始异常作为 cause。

不纳入：自定义日期格式（用 `Converter.of` 自带 `DateTimeFormatter`）、空串转 `null`、`Number` ↔ `Boolean`、窄化转换、`isAssignableFrom` 兼容。

不纳入枚举：`ConverterKey` 是精确类型对，默认集合在启动期无法预知调用方的枚举类；由调用方注册 `Converter.of(String.class, MyEnum.class, MyEnum::valueOf)`。

null 语义：`null` 输入直接返回 `null`——就地写路径本来就会跳过 converter，重建路径调用时也保持「不替换 `null`」的既有边界（§3.11）。空串不视为 `null`，按解析失败处理。

## 4. 不变量

| 编号 | 约束 |
| :--- | :--- |
| INV-01 | README「BeanCopier 复制范围说明」是成员准入与配对过滤的唯一契约 |
| INV-02 | 复制是浅拷贝，不克隆引用对象 |
| INV-03 | `copyInto` 对合法 Bean 目标返回传入的同一引用，不创建新实例 |
| INV-04 | Record 目标仅由 `copy` 的规范构造器重建，不进入就地写 |
| INV-05 | 类型不完全相等且无匹配 Converter 的属性不入复制计划 |
| INV-06 | `isXxx` 与 `getXxx` 并存时 `getXxx` 被遮蔽 |
| INV-07 | 同一类型对在全部入口（含 registry 非空）命中同一份计划；Registry 配置只在执行期生效，不进入计划 |
| INV-08 | 路径差异与失败形态按 §5 区分 README 契约与实现约定 |
| INV-09 | 创建入口的目标实例工厂按类型对缓存，每份对象只执行一次 `newInstance()`；`copyInto` 不做无参构造器校验 |
| INV-10 | 就地写计划为类型匹配的基本类型属性预选类型化 getter / setter 入口；`registry` 非空但该属性未命中 converter 时仍走类型化入口；执行期不改变复制结果、null 语义与异常形态 |
| INV-11 | 计划缓存为单层强键 + 弱值：`CopyKey` 按值相等比较，同一类型对（含新建的相等键）在计划存活期间只构建一次；值弱引用，非热计划可被回收后重建；构建失败不写入缓存 |

## 5. 实现细化与契约差异

**与对外契约的关系**：README 定义入口、可复制目标类型与调用方式；复制细节（null 覆盖、成员识别、严格类型匹配、Record 拒绝就地写、缓存策略）与转换细则当前属于实现约定，已由规范与测试固定。若 README 后续补充相关条款，以同步后的结果为准。

复制：

| 项 | README | 当前实现 | 性质 | 处理 |
| :--- | :--- | :--- | :--- | :--- |
| Bean 来源 synthetic / 桥接方法 | ❌，不进入复制视图 | `BeanNamingUtil` 按 `isSynthetic() \|\| isBridge()` 排除 | README 契约 | 保留；core 访问器仍按自身契约放开 |
| 名称归一算法 | 名称归一后匹配 | 去前缀后仅首字母小写，无缩写特殊规则 | 实现约定 | 保留 |
| `copyInto` 目标为 Record | ❌，未声明异常 | 抛 `IllegalArgumentException` | 实现约定 | 保留 |
| null 覆盖策略 | 就地写示例显示不覆盖；重建未声明 | 就地写跳过 null；重建传 null 或交 Converter | 实现约定 | 保留 |
| Bean 目标缺少无参构造器 | 未声明 | 抛 `IllegalArgumentException`；判据为目标的 public 构造器（Bean 为 public 无参、Record 为 public 规范构造器），在类型对首次调用时校验一次，消息为 `no public no-arg constructor` / `no public canonical constructor` | 实现约定 | 保留 |
| 入参为 null | 未声明 | 抛 `NullPointerException` | 实现约定 | 保留 |
| 缓存与 Registry | 未声明 | 计划按类型对缓存（强键 + 弱值），与 Registry 无关；非空 Registry 只影响执行期逐属性查表 | 实现约定 | 保留 |
| 重载冲突 | 未声明 | 同键保留子类优先的首个声明 | 实现约定 | 保留 |
| 计划缓存结构 | 未声明 | 按 `(originClass, targetClass)` 强键、计划值弱引用的单层 Caffeine `Cache`；不用 `weakKeys()`、不做两层缓存、不用 `softValues()`、不用 `ClassValue`、不用无界强引用；条数上限与访问过期只作封顶与清理 | 实现约定 | 保留 |

转换：

| 项 | README | 当前实现 | 性质 |
| :--- | :--- | :--- | :--- |
| 同类型对重复注册 | 未声明 | 后注册者覆盖，不抛异常 | 实现约定 |
| `registerAll(null)` | 未声明 | 抛 `NullPointerException` | 实现约定 |
| `convert` 的 null 输入 | 未声明 | 框架不拦截，就地写路径直接跳过 | 实现约定 |
| 转换器异常 | 未声明 | 运行时异常原样传播 | 实现约定 |
| 未命中转换器 | 未声明 | 类型不匹配则跳过；严格匹配则直接写 | 实现约定 |
| 类型兼容范围 | 未声明 | 仅精确类型对，不做 `isAssignableFrom` | 实现约定 |
| 内置转换器集合 | 只声明覆盖范围（字符串与数值、布尔、字符、ISO 日期时间、`UUID`、数值转字符串与无损拓宽） | 31 个类型对，清单见 §3.12 | 实现约定 |

README 若补充对应条款，以 README 为准并同步本表。

**明确不做的事**：

- 不深拷贝、不处理循环引用；
- 不做隐式类型转换，转换必须显式注册；
- 不按字段名或继承链扩大转换器作用范围；
- 不把转换配置纳入缓存键；
- 不做链式转换与条件转换；
- 不在 extensions 里再引入第二套字节码生成器。

## 6. 测试文档

- 复制与转换：[`../测试用例/复制与转换测试设计与用例.md`](../测试用例/复制与转换测试设计与用例.md)。复制覆盖功能与边界、计划缓存（含 `clearCaches()`）、并发场景；转换行为在该文档内独立成段，内置转换器按成功 / 失败、枚举默认跳过、日期与 `UUID`、`null` 输入、覆盖隔离分别覆盖。
- 命名与字符串工具：[`../测试用例/工具测试设计与用例.md`](../测试用例/工具测试设计与用例.md)。
- 用例以 README 与本文件为预期来源，不得用测试现状反向改写契约。
