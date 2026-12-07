# BeanCopier 设计规范（bytebean-extensions 模块）

本文档定义 `bytebean-extensions` 模块的分层边界、包结构与 `BeanCopier` 的复制语义契约，是 `../测试用例/BeanCopier测试用例.md` 的设计依据。

> 规则来源：`../../../README.md`「主要特性 · Bean / Record 复制」与 `docs/core/规范` 下 core 层各设计规范。本文件只描述 extensions 层的策略与语义，不描述 invoker 运行时如何访问成员。

---

## 1. 模块定位与分层边界

- **core 出机制，extensions 出策略**：`bytebean-core` 只负责成员的高效访问（字节码生成、索引分派、MethodHandle / VarHandle 回退、按类缓存），不感知业务语义；`bytebean-extensions` 在 core 之上提供面向使用者的高级能力，`BeanCopier` 是第一个，后续能力（对象合并、字段比对、动态转换器等）以同级 feature 包扩展。
- **依赖硬约束**：extensions 只能使用 core 的公开入口 `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors` 与 `support.model` 数据类，**不得依赖 `core.bytecode`、`core.invoker` 内部实现**。extensions 的任何演进不得反向修改 core 的内部结构。
- **失败透传原则**：访问器索引缺失（`ExceptionCode.INVALID_INDEX`）在解析阶段按跳过规则处理；运行时异常（如模块未开放导致的 `InaccessibleObjectException`）由 core 层抛出，extensions 不吞异常、不额外包装。

---

## 2. 包结构规范

按 feature 分包，公开 API 与实现细节物理隔离：

```
com.github.archtiger.bytebean.extensions
├── copier/                              # 能力一：Bean/Record 复制
│   ├── BeanCopier.java                  # 门面：公开静态 API（copy / copyInto + 带 ConverterRegistry 的重载）
│   ├── Converter.java                  # 类型转换器函数式接口（阶段二-1）
│   ├── ConverterRegistry.java           # 不可变 converter 容器（阶段二-1）
│   ├── CopierOptions.java               # 复制策略配置（阶段二-2 引入，见第 8 节）
│   └── internal/                        # 实现细节，不对外承诺兼容，按职责分包
│       ├── model/                       # 计划数据类型
│       │   ├── CopyKey.java             # 复制键：来源类 + 目标类，缓存索引
│       │   ├── CopyAction.java          # 复制动作：就地写计划中的单个属性对（含可选 converter）
│       │   └── CopyFunction.java        # 复制函数：内部统一承载复制操作的函数式接口
│       ├── resolver/                    # 模型分派与四个模型解析器
│       │   ├── CopyResolver.java        # 解析入口：模型判定与分派（含带 Registry 的重载）
│       │   ├── CopyBeanToBeanResolver.java      # Bean → Bean：setter 就地写
│       │   ├── CopyRecordToBeanResolver.java    # Record → Bean：setter 就地写
│       │   ├── CopyBeanToRecordResolver.java    # Bean → Record：规范构造器重建
│       │   └── CopyRecordToRecordResolver.java  # Record → Record：规范构造器重建
│       └── builder/                     # 计划构建骨架
│           └── CopyPlanBuilder.java     # 公共骨架：配对、converter 查表与执行逻辑
└── support/                             # 跨 feature 共用工具
    ├── BeanNamingUtil.java              # getter/setter 识别、命名与字段名互转
    └── StrUtil.java                     # 首字母大小写等最小字符串操作（替代 hutool StrUtil）
```

约束：

- `internal` 与 `support` 中的类型视为模块私有，公开 Javadoc 不承诺兼容，后续如启用 JPMS 则从 `module-info` 中移除导出。
- `internal` 按职责分为 `model`（计划数据类型）、`resolver`（模型分派与四个解析器）、`builder`（配对与执行骨架）三个子包。跨子包被调用的 `CopyResolver` 与 `CopyPlanBuilder` 为 public，其余类型保持包级可见。
- `internal` 统一采用 `Copy*` 词表（`CopyKey` / `CopyAction` / `CopyFunction` / `CopyResolver` / `CopyXxxResolver` / `CopyPlanBuilder`），命名与 core 的 `support.utils` 风格对齐。
- 每个新能力必须自带 `internal` 子包，不得把上一个能力的内部类当公共层复用；确需共用的逻辑先证明其能力无关性，再提升到 `support`。

---

## 3. BeanCopier 职责、入口与场景

`BeanCopier` 是属性复制门面，暴露两个公开入口——创建入口 `copy` 与就地写入口 `copyInto`——配合「来源是否 Record × 目标是否 Record」内部分派：

### 3.1 入口定义

基础入口（零 converter，走缓存）：

| 入口 | 目标创建职责 | Record 目标行为 | 适用场景 |
| :--- | :--- | :--- | :--- |
| `copy(origin, Class<T>)` | **自动创建**（Bean 调无参构造器，Record 调规范构造器重建） | ✅ 正常重建返回新实例 | DTO/VO/Entity 转换，一步到位 |
| `copyInto(origin, T target)` | **调方预创建**，仅就地写 | ❌ **抛 `IllegalArgumentException`**（Fail Fast，引导改用 Class 入口） | 已有目标实例的就地合并 / 部分更新 |

Converter 重载入口（阶段二-1，与基础入口统一走缓存，详见 `Converter设计规范.md`）：

| 入口 | 适用场景 |
| :--- | :--- |
| `copy(origin, Class<T>, ConverterRegistry registry)` | 需要类型转换的目标创建，`registry == null` 或空时转发到基础入口 |
| `copyInto(origin, T target, ConverterRegistry registry)` | 需要类型转换的就地写，`registry == null` 或空时转发到基础入口 |

带 Registry 的入口语义与基础入口**完全一致**（null 不覆盖、严格类型匹配优先、Record 目标就地写抛异常），converter 仅作为"严格匹配不通过时的救星"或"严格匹配但需要覆盖原值"的覆盖层；Registry 不入缓存键，效果由执行期参数动态驱动。

### 3.2 四种复制模型

四种模型由「来源是否 Record × 目标是否 Record」交叉决定，每个模型对应一组固定的写入策略与执行语义：

| 模型 | 写入方式 | 返回值 | null 语义 | 缺失属性语义 |
| :--- | :--- | :--- | :--- | :--- |
| **BEAN_TO_BEAN** | 无参构造器 + setter 填充（Class 入口）或 setter 就地写（实例入口） | 新 Bean 实例 / 原 target 实例 | 来源值为 null **不覆盖**目标 | 目标独有属性保持默认值 |
| **RECORD_TO_BEAN** | 无参构造器 + setter 填充（Class 入口）或 setter 就地写（实例入口） | 新 Bean 实例 / 原 target 实例 | 同上 | 同上 |
| **BEAN_TO_RECORD** | 规范构造器重建（仅 Class 入口支持） | **新** Record 实例 | 来源为 null 的组件传 null | 来源缺失组件传 null |
| **RECORD_TO_RECORD** | 规范构造器重建（仅 Class 入口支持） | **新** Record 实例 | 同上 | 同上 |

模型在 `CopyResolver.resolve(CopyKey)` 入口由 `CopyModel.of(originClass, targetClass)` 推导，switch 分派到四个独立解析器：`CopyBeanToBeanResolver` / `CopyRecordToBeanResolver` / `CopyBeanToRecordResolver` / `CopyRecordToRecordResolver`。各解析器选择来源 getter 视图（Bean 走 `BeanNamingUtil.getterMap` 的 get/is 前缀、Record 走 `BeanNamingUtil.noArgAccessorMap` 的分量同名），再调用 `CopyPlanBuilder` 对应的写入骨架。

**`copyInto(origin, target)` 入口的模型限制**：

| 模型 | 实例入口行为 | 备注 |
| :--- | :--- | :--- |
| BEAN_TO_BEAN | ✅ 就地写 | — |
| RECORD_TO_BEAN | ✅ 就地写 | — |
| BEAN_TO_RECORD | ❌ 抛 `IllegalArgumentException` | Record 不可变、无 setter，就地写契约无法兑现 |
| RECORD_TO_RECORD | ❌ 抛 `IllegalArgumentException` | 同上 |

### 3.3 语义约束

- `origin` 对两个入口均要求非 null；`copy(origin, Class)` 要求 `targetClass` 非 null。
- Bean 目标不存在无参构造器时，`copy(origin, Class)` 抛 `IllegalArgumentException`，Fail Fast 比生产炸好；构造器可见性不限，统一由 core 的受控构造器访问执行。
- 就地写场景以「目标 setter 列表」为主序驱动配对；Record 重建场景以「目标 Record 组件列表」为主序驱动配对。
- Record 重建场景**不做部分字段合并**：按组件位组装参数，缺失或类型不匹配的组件传 null。
- 错误消息必须包含足够引导：Record 目标报错时指明 `copy(origin, Xxx.class)` 作为替代入口。

---

## 4. 核心流程：模型判定 → 计划解析 → 执行

模块内所有能力统一采用「compile once, run many」三段式：

1. **模型判定**（每次调用入口，零成本）：
   - `BeanCopier` 创建 `CopyKey(originClass, targetClass)`，查询缓存；
   - 缓存 miss 时 `CopyResolver.resolve` 入口通过 `CopyModel.of(originClass, targetClass)` 纯函数推导模型，switch 分派到对应的独立解析器，由解析器完成计划解析。

2. **计划解析**（每个类型对首次调用时执行，慢路径）：
   - **就地写模型**（BEAN_TO_BEAN / RECORD_TO_BEAN）：以目标 setter 列表为主序驱动配对，枚举 setter → 用 `lookupGetter` 按「裸字段名 → `isXxx` → `getXxx`」查找来源侧 getter → 做类型匹配 → 换取索引 → 产出**不可变执行计划** `CopyAction[]`（getter 索引 + setter 索引对）。
   - **重建模型**（BEAN_TO_RECORD / RECORD_TO_RECORD）：以目标 Record 组件列表为主序驱动配对，枚举组件 → 用 `lookupGetter` 按「裸字段名 → `isXxx` → `getXxx`」查找来源侧 getter → 做类型匹配 → 换取 getter 索引数组 → 查出规范构造器索引 → 产出重建计划（`int[]` getterIndexArray + 构造器索引）。
   - 来源侧 getter 视图由各解析器选择：Bean 类型走 `BeanNamingUtil.getterMap`（`getXxx/isXxx`），Record 类型走 `BeanNamingUtil.noArgAccessorMap`（分量同名）。`CopyPlanBuilder.lookupGetter` 统一按「裸字段名 → `isXxx` → `getXxx`」顺序查找，兼容 Record 分量同名访问器与 Bean 的两种布尔 getter 写法。

3. **执行**（热路径）：只按计划循环调用索引化 API，**零反射、零 Map 查找、零名称计算**。

去重要求：四个解析器内部不得复制配对逻辑，就地写与重建分别收敛到 `CopyPlanBuilder.buildInPlaceCopier` / `CopyPlanBuilder.buildRecordRebuildCopier`；来源侧 getter 名差异由各解析器选视图体现，骨架内通过 `CopyPlanBuilder.lookupGetter` 按「裸字段名 → `isXxx` → `getXxx`」统一查找。

---

## 5. 属性配对规则

### 5.1 getter / setter 识别

- getter：`public`、非 `static`、无参；`getXxx`（名称长度 > 3）或 `isXxx`（名称长度 > 2 且返回 `boolean` 原始类型或包装类型 `Boolean`；`AtomicBoolean` 不计）。
- setter：`public`、非 `static`、`set` 前缀（名称长度 > 3）、恰好一个参数。
- 声明类为 `Object` 的方法一律排除；继承链上的 getter/setter 均参与；协变覆写产生的**桥接方法（bridge+synthetic）一律排除**——桥接返回父类声明类型，混入同名视图会导致子类真实声明被遮蔽、类型匹配错误跳过（EB-010 实测暴露）。
- **重载消歧**：按方法名建 `Map<String, Method>` 前，先按识别规则过滤（getter 无参、setter 单参）；剩余同键冲突时**保留遍历到的第一个声明**（子类优先），不得抛异常。

### 5.2 名称 → 字段名 / 字段名 → 方法名

- `setName ⇄ name`、`getName ⇄ name`、`isActive ⇄ active`：去前缀后首字母小写。
- 字段名 → getter 候选：同时构造 `isXxx` 与 `getXxx` 两个候选，不按目标类型推导前缀。
- 查找顺序：裸字段名（Record 分量同名访问器）→ `isXxx` → `getXxx`；`is` 优先、`get` 兜底。
- 同一属性同时存在 `isXxx` 与 `getXxx` 时 `isXxx` 胜出，被遮蔽的 `getXxx` 不参与配对；即使 `getXxx` 的返回类型与目标更匹配也不改变选择。该取舍保证来源无论采用哪种布尔 getter 写法都能配对，代价是病态双 getter 类按 `is` 语义取值。
- 布尔包装类型 `Boolean` 的 `isXxx` 计入 getter；`AtomicBoolean` 不计。

### 5.3 类型匹配

- 严格匹配：getter 返回类型必须与 setter 参数类型（或 Record 组件类型）`equals`；不匹配即跳过该属性，不做拆装箱、不做隐式转换。宽松匹配与类型转换器属阶段二能力——类型转换器为阶段二-1（见 `Converter设计规范.md`），拆装箱宽松匹配为阶段二-2；基础 API 不引入。

---

## 6. Record 重建规则

- 重建入口使用 `Class.getRecordComponents()`：组件名与类型以 `RecordComponent` 为准；规范构造器通过 `ConstructorAccessors` 按组件类型序列精确获取索引，不使用其他构造器启发式猜测；extensions 不支持向普通类做构造器重建。
- 目标 Record 在 core 索引中找不到规范构造器时（理论不可达，构造器数量超 core 阈值时除外），`copy` 直接抛出，不做静默降级。
- 依赖说明：`RecordComponent#getName` 在非编译期反射下始终可用（Record 元数据由 class 文件属性提供），无需 `-parameters` 编译选项；来源 bean 的 getter 按目标组件名依次尝试裸名、`isXxx`、`getXxx`，同样不依赖 `-parameters`。

---

## 7. 缓存设计

- 复制函数按 `CopyKey(originClass, targetClass)` 缓存于 Caffeine `weakValues()`：键每次新建且使用引用相等，`weakKeys` 无法命中。**CopyModel 不进入缓存键**：模型由 `originClass` 与 `targetClass` 唯一确定。
- 阶段二引入 `CopierOptions` 后，键扩展为 `(originClass, targetClass, optionsKey)`；默认 options 使用单例并复用现有键布局，保证默认路径热成本不变。
- Lambda 捕获 `MethodAccessors` 等持有 Class 强引用，值被回收即释放键侧类引用，支持 ClassLoader 卸载；缓存不设容量上限与过期，依赖 GC 驱动。
- **同一 `CopyKey` 被两个入口复用**：`copy(origin, Class<T>)` 与 `copyInto(origin, target)` 对同一类型对命中同一个缓存条目，因模型唯一由类型对确定。`BEAN_TO_BEAN` / `RECORD_TO_BEAN` 的就地写 lambda 同时适用于两个入口（`copy` 入口先创建 Bean 实例再传入，`copyInto` 由调用方传入 target）；`BEAN_TO_RECORD` / `RECORD_TO_RECORD` 仅由 `copy` 入口命中（`copyInto` 在入口层拦截 Record 目标），缓存行为无歧义。
- **Converter 与缓存统一**：`ConverterRegistry` 不进入缓存键；缓存中的复制函数是三参数形式，Registry 作为执行期参数传入，converter 效果逐次调用即时生效，因此同一类型对在不同场景使用不同 Registry 不会串场。带 Registry 的调用与基础入口命中同一条缓存条目；registry 为 null 或空时退化为严格匹配语义，见 3.1 入口定义与 `Converter设计规范.md` 第 1.2 节。

---

## 8. 演进路线

| 阶段 | 内容 | 兼容性 |
| :--- | :--- | :--- |
| 一 | 包结构迁移、四场景收敛为 resolver + 写入策略、重载消歧、Record 组件化、依赖清理；新增 `copy(origin, Class<T>)` 创建入口；实例入口为 `copyInto(origin, T target)`，Record 目标抛 `IllegalArgumentException` | 新增 Class 入口；实例入口更名为 `copyInto` |
| 二-1 | **Converter 类型转换器**：新增 `Converter` / `ConverterKey` + Builder 模式 `ConverterRegistry`；BeanCopier 新增 2 个带 Registry 的重载入口；所有入口统一走缓存，Registry 不入键、执行期驱动；严格匹配路径零影响 | 新增 API，默认行为完全不变 |
| 二-2 | `CopierOptions` 其余能力：null 覆盖策略、字段忽略名单、名称显式映射、拆装箱宽松匹配；缓存键升级（如需） | 新增 API，默认行为维持现状 |
| 三（候选） | 嵌套对象复制（`List<Source>` → `List<Target>`）、Map ↔ Bean 复制等，以新 feature 包落地 | 不受 BeanCopier 约束 |

Converter 设计规范见 `Converter设计规范.md`。Converter 作为阶段二第一个子任务优先落地——它是后续拆装箱、宽松匹配的基础钩子。

---

## 9. 依赖治理

| 依赖 | 决策 | 理由 |
| :--- | :--- | :--- |
| `bytebean-core` | 保留（compile） | 唯一的机制层来源 |
| `net.bytebuddy:byte-buddy` | **移除** | 源码零使用；core 已有 ASM 字节码路径，extensions 不得自带第二套生成器 |
| `cn.hutool:hutool-core` | **降级为 test scope** | 主代码仅用到 `ReflectUtil.getMethods`、`StrUtil.upperFirst/genGetter`；方法枚举改用 core `support.utils.ReflectUtil`，首字母大小写拆出 `support/StrUtil`。库模块 compile 依赖不得携带 hutool，测试代码可按需使用 |
| `bytebean-shaded` | 保留（随 core 传递） | Caffeine 已重定位到私有命名空间，原始依赖不进入调用方 classpath |
| `junit-jupiter` | 保留（test） | 测试 |

---

## 10. 约束与注意事项

- `BeanCopier` 保持 `final` + 私有构造；基础入口（零 converter）暴露两个静态方法 `copy(origin, Class<T>)` 与 `copyInto(origin, T target)`；阶段二-1 新增两个带 `ConverterRegistry` 的重载入口（Registry 为空时转发到基础入口）；阶段二-2 的配置化入口通过 `CopierOptions` 实例承载。
- 执行计划必须整体不可变（数组元素与 record 字段均 final），保证多线程共享同一复制函数安全；core 访问器本身线程安全。
- 复制是**浅拷贝**：只搬运 getter 返回值引用，不克隆可变对象，Javadoc 必须明示。
- **目标创建职责由入口决定**：`copy(origin, Class<T>)` 负责创建 Bean 实例（调无参构造器）或重建 Record；`copyInto(origin, target)` 假设目标已存在、仅做就地写（Bean 目标），Record 目标直接报错。调用方按需选择入口。
- **Fail Fast 原则**：入口契约无法兑现时抛异常，不静默降级；错误消息指明根因与替代入口。
- **跨 ClassLoader 兼容**：`origin` 与 `target` 可由不同 ClassLoader 加载；缓存键基于 `Class` 对象引用（同一类型名、不同 ClassLoader → 不同 `Class` 实例 → 不同缓存条目），`MethodAccessors` / `ConstructorAccessors` 按各自 `Class` 独立索引互不干扰。
- 文档配套：本模块测试用例文档为 `docs/extensions/测试用例/BeanCopier测试用例.md`，覆盖第 3、5、6 节的正常分支与极端边界。
