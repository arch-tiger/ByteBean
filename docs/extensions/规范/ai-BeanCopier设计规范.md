# BeanCopier 设计规范（ai 层）

## 1. 依据与范围

- 契约来源：[`README.md`](../../../README.md) 的「模块与能力」「快速上手 / bytebean-extensions」「公共 API」「BeanCopier 复制范围说明」。本文件规定复制器的入口分派、成员视图、配对与执行落点。
- 类型转换的接口、注册表与查表规则由同层 [`ai-Converter设计规范.md`](./ai-Converter设计规范.md) 承载；core 索引化访问由 `docs/core/规范/` 下的 ai- 规范承载，本文件只消费公开访问器。
- README 未声明的缓存、null 覆盖细节、失败形态与包内组织标为「实现约定」，集中在 §5。

## 2. 公共入口与调用模型

入口签名与用途以 README「复制入口」表为准：

| 入口 | 目标创建 | 写入方式 | 依据 |
| :--- | :--- | :--- | :--- |
| `BeanCopier.copy(O, Class<T>)` | 创建：Bean 调无参构造器，Record 调规范构造器 | 属性填充 | README |
| `BeanCopier.clone(T)` | 创建：目标类型取 `origin.getClass()` | 属性填充 | README |
| `BeanCopier.copyInto(O, T)` | 不创建，写入已有实例 | 就地写入并返回同一引用 | README |
| `BeanCopier.copy(O, Class<T>, ConverterRegistry)` | 同 `copy` | 按注册表转换后写入 | README |
| `BeanCopier.copyInto(O, T, ConverterRegistry)` | 同 `copyInto` | 按注册表转换后就地写入 | README |

- 复制是浅拷贝：只搬运引用，不克隆可变对象（README）。
- `clone` 等价于 `copy(origin, origin.getClass())`：运行时类型不可实例化或缺少无参构造器时抛 `IllegalArgumentException`（README + 实现约定）。
- `copyInto` 的 Record 目标不入索引、不可就地写（README）；实现抛 `IllegalArgumentException`（实现约定，见 §5）。
- `origin` 为 `null`、`copy` 的 `targetClass` 为 `null`、`copyInto` 的 `target` 为 `null` 时抛 `NullPointerException`（实现约定）。
- Bean 目标不可实例化（abstract / 接口 / enum）或缺少无参构造器时 `copy` 抛 `IllegalArgumentException`（实现约定）。
- core 抛出的访问异常由 core 抛出，extensions 不包装（实现约定）。

## 3. 领域规则

### 3.1 复制范围

README「BeanCopier 复制范围说明」是唯一准入契约；下表只列实现落点。

| 对象 | 准入形态 | 权限 | 可复制 | 实现落点 |
| :--- | :--- | :--- | :--- | :--- |
| Bean 来源 | `getXxx`（无参）、`isXxx`（无参且返回 `boolean` / `Boolean`） | `public` | ✅ | `BeanNamingUtil.getterMap` |
| Bean 来源 | `getXxx` / `isXxx` | `protected` / 包私有 / `private` / `static` | ❌ | 同表按 public + 非 static 过滤 |
| Bean 来源 | `Object` 声明的方法 | — | ❌ | `visibleInstanceMethods` 排除 `declaringClass == Object` |
| Bean 来源 | 无 getter 的字段（含 `public` 字段） | — | ❌ | 来源视图只取 getter，不读字段 |
| Bean 来源 | synthetic 方法、桥接方法 | — | ❌ | `visibleInstanceMethods` 按 `isSynthetic() || isBridge()` 排除，不进入复制视图 |
| Bean 目标 | `setXxx`（恰好一参） | `public` | ✅ | `BeanNamingUtil.setterMap` |
| Bean 目标 | `setXxx` | `protected` / 包私有 / `private` / `static` | ❌ | 同表按 public + 非 static + 单参过滤 |
| Bean 目标 | 无 setter 的属性（`final` 字段、只读属性） | — | ❌ | 来源 / 目标配对失败即跳过 |
| Record 来源 | 分量同名无参访问器 | `public` | ✅ | `BeanNamingUtil.noArgAccessorMap` |
| Record 目标 | 规范构造器（按分量类型序列） | 任意权限 | ✅（仅 `copy`） | `ConstructorAccessors` 索引定位，`copyInto` 入口拦截 |
| Record 目标 | 就地写入 `copyInto` | — | ❌ | 入口层拦截 |

### 3.2 配对与过滤

依据 README「配对过滤」及公共 API 示例：

1. 来源按模型取视图：Bean 取 JavaBean getter（`get/is`），Record 取分量同名无参访问器；目标按模型取 Bean setter 或 Record 分量序列。
2. 名称归一：去前缀后首字母小写；`setName ⇄ name`、`getName ⇄ name`、`isActive ⇄ active`（实现约定）。
3. 查找顺序为「裸字段名 → `isXxx` → `getXxx`」；同名 `isXxx` 与 `getXxx` 并存时 `getXxx` 被遮蔽，即使类型更匹配也不改变选择（README + 实现约定）。
4. 类型匹配：严格路径要求来源返回类型与目标类型 `Class.equals`，不匹配即跳过；带 Converter 注册表时允许类型不完全相等的成员进入计划，执行期按 `(来源类型, 目标类型)` 查表，未命中且类型不匹配仍跳过（README + [`ai-Converter设计规范.md`](./ai-Converter设计规范.md)）。
5. 名称归一后不匹配、类型不匹配且无匹配 Converter 的属性不复制；目标独有属性保持默认值。
6. 多个同名重载按参数形态先过滤（getter 无参、setter 单参），同键冲突保留子类优先的首个声明（实现约定）。

### 3.3 四种复制模型

由「来源是否 Record × 目标是否 Record」决定，模型由 `CopyResolver` 推导：

| 模型 | 驱动侧 | 返回值 | 缺失属性 |
| :--- | :--- | :--- | :--- |
| BEAN_TO_BEAN | 目标 setter 列表 | 新 Bean 或原 `target` | 保持默认值；来源值为 `null` 时不覆盖（实现约定） |
| RECORD_TO_BEAN | 目标 setter 列表 | 新 Bean 或原 `target` | 同上 |
| BEAN_TO_RECORD | 目标 Record 分量列表 | 新 Record 实例 | 缺失或类型不匹配传 `null`（实现约定） |
| RECORD_TO_RECORD | 目标 Record 分量列表 | 新 Record 实例 | 同上 |

BEAN_TO_RECORD / RECORD_TO_RECORD 的 `copyInto` 在入口层拦截，不进入解析。

### 3.4 计划解析、缓存与执行

1. `registry == null || isEmpty()` 时规范化为严格匹配快路径；registry 非空时同一份计划在执行期逐属性查表。两条分支共用同一次解析与同一份缓存（实现约定）。
2. 按 `CopyKey(originClass, targetClass)` 查缓存，命中直接执行；键只含来源类与目标类，Registry 不入键、也不进入计划内容（实现约定）。
3. `CopyResolver` 按模型分派 → 选来源视图 → `CopyPlanBuilder` 配对 → 产出不可变就地写 `CopyAction[]` 或 Record 重建计划（getter 索引数组 + 构造器索引）。
4. 执行按计划调用 core 索引化 API；就地写与重建分别收敛到 `CopyPlanBuilder.buildInPlaceCopier` / `buildRecordRebuildCopier`，解析器不复制配对逻辑。
5. 单层强键 + 弱值，并设 `maximumSize(2048)` 与 `expireAfterAccess(10 分钟)`：缓存键为 `CopyKey(originClass, targetClass)`，按记录值相等比较；值为 `weakValues()`。`cache.get(key, loader)` 对相等键原子执行，同一类型对的并发首次调用（含每次新建的相等键）只构建一次（实现约定）。
6. 计划值被 GC 回收或条目访问过期后移除，键与计划对 Class 的引用随之释放；同一类型对再次调用按相等键重建。条数上限与访问过期只为封顶与自动清理，不作为语义：淘汰后重建的计划内容与行为不变。构建抛异常时不写入缓存，下次调用重新构建（实现约定）。
7. 创建入口的目标实例创建与计划同生命周期：Bean 目标的 `ConstructorAccessors` 解析与无参构造器存在性校验在类型对首次调用时完成一次，存在性由 `ReflectUtil.getNoArgConstructor`（纯反射、不限可见性）判定，不可访问的情况由 `newInstance()` 在调用点快速失败，后续每份对象只调用 `newInstance()`；Record 目标由重建计划自身创建实例。`copyInto` 不经过该校验——合法就地写目标可以没有无参构造器（实现约定）。
8. 就地写计划在构建期按属性类型预选类型化入口：getter 返回类型与 setter 参数类型完全相同且为基本类型时，`CopyAction` 固化类型码，快路径（`registry` 为空）直接调用 `intInvoke` / `invokeInt1` 等定长入口，跳过装箱；引用类型、类型不匹配或 `registry` 非空的调用一律走 `invoke` / `invoke1` 的 Object 路径。类型码随计划缓存，执行期不额外查找、不新增分配（实现约定）。
9. `BeanCopier.clearCaches()` 清空两份计划缓存（`invalidateAll` 后 `cleanUp`），供共享 ClassLoader 场景在容器卸载前释放强键对来源 / 目标 Class 的引用；清空后下一次调用按需重建，复制结果与异常形态不变；空缓存上重复调用无副作用、不抛异常（README 复制入口表）。

### 3.5 null 与 Record 重建

- 就地写：来源值为 `null` 时不覆盖，目标保持原值（README 快速上手示例）。
- Record 重建：按 `getRecordComponents()` 的分量顺序与类型序列定位规范构造器；缺失或类型不匹配的组件传 `null`，拆箱异常原样传播（实现约定）。
- 带 Converter 时，就地写跳过 `null`，重建允许转换器处理 `null`（实现约定）。

### 3.6 依赖与包结构（实现约定）

- core 出机制、extensions 出策略：只依赖 `bytebean-core` 的公开访问器与 `core` 包的 `Holder` / `ReflectUtil` / `ExceptionCode` / `@Internal`，不依赖 `core.internal.bytecode` / `core.internal.support` / `core.internal.invoker` 内部实现。
- 公开 API 与实现细节分处两个包：`copier/` 只放对外承诺的 `BeanCopier`、`Converter`、`ConverterKey`、`ConverterRegistry`；计划模型、解析器、构建器与命名工具集中在未导出的 `copier/internal/`，其中 `CopyKey` / `CopyFunction` / `CopyResolver` 标 `@Internal` 供缓存与基准使用，不承诺外部兼容。模块只导出 `copier/`，内部包在模块路径上不可访问（边界见 `docs/工程规范.md` §4.3）。
- 缓存依赖由 `bytebean-shaded-caffeine` 提供，不向调用方传递。

### 3.7 能力缺口评估

与同类库对照后确认的未支持能力。均为候选，未实现，不影响当前契约。

| 能力 | 对照 | 业务价值 | 实现代价 | 结论 |
| :--- | :--- | :--- | :--- | :--- |
| 属性忽略 `ignoreProperties` | Spring `BeanUtils.copyProperties(source, target, String... ignoreProperties)` | 中：排除敏感字段、审计字段、只读派生字段 | 高，见下 | 候选，不在 0.6.x 实现 |
| 可编辑类型限制 `editable` | Spring `copyProperties(source, target, Class<?> editable)` | 低：仅多态复制场景 | 中 | 不采纳 |
| 源 `null` 覆盖目标 | Spring 默认覆盖 | — | 无，属语义选择 | 不采纳，保持 §3.3 的「源为 `null` 不覆盖」 |

属性忽略的实现代价：

1. **计划形状随忽略集变化**：配对在计划构建期完成（§3.2），忽略必须在这一步过滤，忽略集不同的计划不能共用。`ConverterRegistry` 不参与计划键，是因为它只影响执行期取值（§3.4），忽略集不具备这一性质。
2. **计划键需扩展**：`CopyKey` 增加忽略集维度，按不可变集合的值相等比较；同一类型对的计划条数按忽略组合放大，需调用方复用同一集合实例或常量集合。
3. **入口数量翻倍**：现有四个入口各需增加忽略重载，共 8 个。若实现，优先以参数对象（`CopyOptions`）收敛，不再按重载扩张。
4. **与 `copyInto` 的交互**：忽略属性在就地写入时不写入，目标保留原值，与「源为 `null` 不覆盖」（§3.3）正交，需分别覆盖测试。

替代方案：目标侧不提供 setter，或复制后手工置空；不如显式忽略清晰，但零 API 成本。

### 3.8 与 core 的依赖边界

extensions 只允许依赖 core 的公开面（定义见 `docs/core/规范/ai-访问器设计规范.md` §2.6）：三域访问器、三个调用接口、三个基础 invoker、`Holder`、`ReflectUtil`、`ExceptionCode`，以及用于标注非契约类型的 `@Internal`。

禁止直接引用 core 的 `bytecode` 包（类生成器、分片骨架、生成产物）与 `support` 下的实现类型，包括 `ByteBeanMemberResolver`、`MethodGroup`、`MethodAccessMeta`、`*ByteCodeInvokerGenerator`。需要新的成员能力时先在 core 提供公开入口，不得为省事直接引用内部实现。

成员可用性统一以 `indexOf*` / `indexOfMethod` 返回 `-1` 判定，extensions 不复刻 core 的准入规则；枚举顺序按统一索引排序，保证子类声明在前。

`bytebean-benchmarks` 是不发布的内部工程，不受本条限制。

成员可用性统一以 `indexOf*` / `indexOfMethod` 返回 `-1` 判定，extensions 不复刻 core 的准入规则；枚举顺序按统一索引排序，保证子类声明在前。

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
| INV-10 | 就地写计划为类型匹配的基本类型属性预选类型化 getter / setter 入口；执行期不改变复制结果、null 语义与异常形态 |
| INV-11 | 计划缓存为单层强键 + 弱值：`CopyKey` 按值相等比较，同一类型对（含新建的相等键）在计划存活期间只构建一次；值弱引用，非热计划可被回收后重建；构建失败不写入缓存 |

## 5. 实现细化与契约差异

| 项 | README | 当前实现 | 性质 | 处理 |
| :--- | :--- | :--- | :--- | :--- |
| Bean 来源 synthetic / 桥接方法 | ❌，不进入复制视图 | `BeanNamingUtil` 按 `isSynthetic() || isBridge()` 排除 | README 契约 | 保留；core 访问器仍按自身契约放开 |
| 名称归一算法 | 名称归一后匹配 | 去前缀后仅首字母小写，无缩写特殊规则 | 实现约定 | 保留 |
| `copyInto` 目标为 Record | ❌，未声明异常 | 抛 `IllegalArgumentException` | 实现约定 | 保留 |
| null 覆盖策略 | 就地写示例显示不覆盖；重建未声明 | 就地写跳过 null；重建传 null 或交 Converter | 实现约定 | 保留 |
| Bean 目标缺少无参构造器 | 未声明 | 抛 `IllegalArgumentException`；存在性与访问器在类型对首次调用时解析一次，消息为 `no accessible constructor found` / `no no-arg constructor` | 实现约定 | 保留 |
| 入参为 null | 未声明 | 抛 `NullPointerException` | 实现约定 | 保留 |
| 缓存与 Registry | 未声明 | 计划按类型对缓存（强键 + 弱值），与 Registry 无关；非空 Registry 只影响执行期逐属性查表 | 实现约定 | 保留 |
| 重载冲突 | 未声明 | 同键保留子类优先的首个声明 | 实现约定 | 保留 |

## 6. 测试文档

功能与边界用例见 `../测试用例/BeanCopier测试用例.md`（FT-042 ~ FT-046、FT-051 为计划缓存用例）；并发场景见 `../测试用例/BeanCopier场景测试用例.md`。转换行为由同文档间接覆盖，详见 `ai-Converter设计规范.md`。用例以 README 与本文件为预期来源，不得用测试现状反向改写契约。
