# BeanCopier 设计规范（bytebean-extensions 模块）

本文档定义 `bytebean-extensions` 模块的分层边界、包结构与 `BeanCopier` 的复制语义契约，是 extensions 模块重构与 `../测试用例/BeanCopier测试用例.md` 的设计依据。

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
├── copier/                      # 能力一：Bean/Record 复制
│   ├── BeanCopier.java          # 门面：公开静态 API（copy）
│   ├── CopierOptions.java       # 复制策略配置（阶段二引入，见第 8 节）
│   └── internal/                # 实现细节，不对外承诺兼容
│       ├── BeanCopierIdentifier.java
│       ├── BeanCopyAction.java
│       └── CopierResolver.java  # 解析器：配对属性、产出执行计划
└── support/                     # 跨 feature 共用工具
    ├── BeanNamingUtil.java      # getter/setter 识别、命名与字段名互转
    └── StrUtil.java             # 首字母大小写等最小字符串操作（替代 hutool StrUtil）
```

约束：

- `internal` 与 `support` 中的类型视为模块私有，公开 Javadoc 不承诺兼容，后续如启用 JPMS 则从 `module-info` 中移除导出。
- 现有 `model` / `utils` 包中暴露的 `BeanCopyAction`、`BeanCopierIdentifier`、`ByteBeanCopierUtil` 均属实现细节，重构时迁入 `internal` / `support`，命名与 core 的 `support.utils` 风格对齐（去 `ByteBean` 前缀冗余）。
- 每个新能力必须自带 `internal` 子包，不得把上一个能力的内部类当公共层复用；确需共用的逻辑先证明其能力无关性，再提升到 `support`。

---

## 3. BeanCopier 职责、入口与场景

`BeanCopier` 是属性复制门面，暴露两个公开入口，配合「来源是否 Record × 目标是否 Record」内部分派：

### 3.1 入口定义

| 入口 | 目标创建职责 | Record 目标行为 | 适用场景 |
| :--- | :--- | :--- | :--- |
| `copy(origin, Class<T>)` | **自动创建**（Bean 调无参构造器，Record 调规范构造器重建） | ✅ 正常重建返回新实例 | DTO/VO/Entity 转换，一步到位 |
| `copy(origin, T target)` | **调方预创建**，仅就地写 | ❌ **抛 `IllegalArgumentException`**（Fail Fast，引导改用 Class 入口） | 已有目标实例的就地合并 / 部分更新 |

### 3.2 四种复制场景（按入口 × 目标类型交叉）

**`copy(origin, Class)` 入口**：

| 场景 | 写入方式 | 返回值 | null 语义 | 缺失属性语义 |
| :--- | :--- | :--- | :--- | :--- |
| bean → bean | 无参构造器 + setter 填充 | **新** Bean 实例 | 来源值为 null **不覆盖**目标 | 目标独有属性保持默认值 |
| record → bean | 无参构造器 + setter 填充 | **新** Bean 实例 | 同上 | 同上 |
| bean → record | 规范构造器重建 | **新** Record 实例 | 来源为 null 的组件传 null | 来源缺失组件传 null |
| record → record | 规范构造器重建 | **新** Record 实例 | 同上 | 同上 |

**`copy(origin, instance)` 入口**：

| 场景 | 写入方式 | 返回值 | null 语义 | 备注 |
| :--- | :--- | :--- | :--- | :--- |
| bean → bean | 目标 setter 就地写 | 原 `target` 实例 | 来源值为 null **不覆盖**目标 | — |
| record → bean | 目标 setter 就地写 | 原 `target` 实例 | 同上 | — |
| bean → record | ❌ 抛 `IllegalArgumentException` | — | — | Record 不可变、无 setter，就地写契约无法兑现 |
| record → record | ❌ 抛 `IllegalArgumentException` | — | — | 同上 |

### 3.3 语义约束

- `origin` 对两个入口均要求非 null；`copy(origin, Class)` 要求 `targetClass` 非 null。
- Bean 目标无 public 无参构造器时，`copy(origin, Class)` 抛 `IllegalArgumentException`，Fail Fast 比生产炸好。
- 就地写场景以「目标 setter 列表」为主序驱动配对；Record 重建场景以「目标 Record 组件列表」为主序驱动配对。
- Record 重建场景**不做部分字段合并**：按组件位组装参数，缺失或类型不匹配的组件传 null。
- 错误消息必须包含足够引导：Record 目标报错时指明 `copy(origin, Xxx.class)` 作为替代入口。

---

## 4. 核心流程：解析 → 计划 → 执行

模块内所有能力统一采用「compile once, run many」两段式，`BeanCopier` 的实现拆分为：

1. **Resolver 阶段**（首次调用某类型对时执行，慢路径）：
   - 枚举目标 setter（就地写）或目标 Record 组件（重建）；
   - 在来源侧配对 getter，做名称与类型匹配；
   - 通过 `MethodAccessors.getMethodIndex(...)` / `ConstructorAccessors.getConstructorIndex(...)` 换取索引；
   - 产出**不可变执行计划**：`BeanCopyAction[]`（就地写：getter 索引 + setter 索引对）或 `int[]`（重建：组件位 → getter 索引，缺失记 `INVALID_INDEX`）+ 构造器索引。
2. **Executor 阶段**（热路径）：只按计划循环调用索引化 API，**零反射、零 Map 查找、零名称计算**。

去重要求：四个 `createXxxCopier` 的公共逻辑必须收敛为「一个 resolver + 两个写入策略（setter 就地写 / 构造器重建）」，来源侧 getter 名计算差异（bean 走 `get/is` 前缀，record 走组件同名方法）作为 resolver 的参数化维度，不再复制代码分支。

---

## 5. 属性配对规则

### 5.1 getter / setter 识别

- getter：`public`、非 `static`、无参；`getXxx`（名称长度 > 3）或 `isXxx`（名称长度 > 2 且返回 `boolean` 原始类型）。
- setter：`public`、非 `static`、`set` 前缀（名称长度 > 3）、恰好一个参数。
- 声明类为 `Object` 的方法一律排除；继承链上的 getter/setter 均参与；协变覆写产生的**桥接方法（bridge+synthetic）一律排除**——桥接返回父类声明类型，混入同名视图会导致子类真实声明被遮蔽、类型匹配错误跳过（EB-010 实测暴露）。
- **重载消歧（修复项）**：当前实现按方法名建 `Map<String, Method>`，同名重载会使 `Collectors.toMap` 抛 `IllegalStateException`。规范改为：先按识别规则过滤（getter 已保证无参；setter 已保证单参），剩余同键冲突时**保留遍历到的第一个声明**（子类优先），不得抛异常。

### 5.2 名称 → 字段名 / 字段名 → 方法名

- `setName ⇄ name`、`getName ⇄ name`、`isActive ⇄ active`：去前缀后首字母小写。
- 字段名 → getter 名：返回类型为 `boolean`（原始类型）用 `isXxx`，否则 `getXxx`。
- 布尔包装类型 `Boolean` 的 `isXxx` 不算 getter（与 JavaBean 规范一致）。

### 5.3 类型匹配

- 严格匹配：getter 返回类型必须与 setter 参数类型（或 Record 组件类型）`equals`；不匹配即跳过该属性，不做拆装箱、不做隐式转换。宽松匹配与类型转换器属阶段二 `CopierOptions` 能力，基础 API 不引入。

---

## 6. Record 重建规则（修复项）

- 重建入口改为 `Class.getRecordComponents()`：组件名与类型以 `RecordComponent` 为准；规范构造器通过 `ConstructorAccessors` 按组件类型序列精确获取索引，**不再用「参数最多的 public 构造器」启发式猜测**（该启发式对非 Record 的 fallback 场景一并移除，extensions 不支持向普通类做构造器重建）。
- 目标 Record 在 core 索引中找不到规范构造器时（理论不可达，构造器数量超 core 阈值时除外），`copy` 直接抛出，不做静默降级。
- 依赖说明：`RecordComponent#getName` 在非编译期反射下始终可用（Record 元数据由 class 文件属性提供），无需 `-parameters` 编译选项；来源 bean 的 getter 名由目标组件名推导，同样不依赖 `-parameters`。

---

## 7. 缓存设计

- 复制函数按 `BeanCopierIdentifier(originClass, targetClass)` 缓存于 Caffeine `weakValues()`（键每次新建、引用相等，`weakKeys` 无效——现状结论保留）。
- 阶段二引入 `CopierOptions` 后，键扩展为 `(originClass, targetClass, optionsKey)`；默认 options 使用单例并复用现有键布局，保证默认路径热成本不变。
- Lambda 捕获 `MethodAccessors` 等持有 Class 强引用，值被回收即释放键侧类引用，支持 ClassLoader 卸载；缓存不设容量上限与过期，依赖 GC 驱动。

---

## 8. 演进路线

| 阶段 | 内容 | 兼容性 |
| :--- | :--- | :--- |
| 一（本次重构 + API 对齐） | 包结构迁移、四场景收敛为 resolver + 写入策略、重载消歧修复、Record 组件化修复、依赖清理；**新增 `copy(origin, Class<T>)` 入口**（自动创建目标实例）；**实例入口对 Record 目标 Fail Fast 抛 `IllegalArgumentException`** | 新增 Class 入口（向后兼容）；实例入口的 Record 目标行为从"静默重建返回新实例"改为"抛异常引导改用 Class 入口"（**破坏性变更**，仅影响 →record 目标场景） |
| 二 | 引入 `CopierOptions`：null 覆盖策略、字段忽略名单、名称显式映射、拆装箱宽松匹配；缓存键升级 | 新增 API，默认行为维持现状 |
| 三（候选） | 嵌套对象复制（`List<Source>` → `List<Target>`）、Map ↔ Bean 复制等，以新 feature 包落地 | 不受 BeanCopier 约束 |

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

- `BeanCopier` 保持 `final` + 私有构造，仅暴露两个静态入口（Class 参数 / 实例参数）；阶段二的配置化入口通过 `CopierOptions` 实例承载。
- 执行计划必须整体不可变（数组元素与 record 字段均 final），保证多线程共享同一复制函数安全；core 访问器本身线程安全。
- 复制是**浅拷贝**：只搬运 getter 返回值引用，不克隆可变对象，Javadoc 必须明示。
- **目标创建职责由入口决定**：`copy(origin, Class<T>)` 负责创建 Bean 实例（调无参构造器）或重建 Record；`copy(origin, instance)` 假设目标已存在、仅做就地写（Bean 目标），Record 目标直接报错。调用方按需选择入口。
- **Fail Fast 原则**：凡是"技术上无法兑现入口契约"的情况（如 Record 不可变却传入实例入口、Bean 无无参构造器却走 Class 入口）一律抛异常，不做静默降级。错误消息必须指明问题根因与修复方向。
- 文档配套：本模块测试用例文档为 `docs/extensions/测试用例/BeanCopier测试用例.md`，须覆盖第 3、5、6 节全部规则的正常分支与极端边界（含 EB-014~EB-016：Record 目标 Fail Fast、Class 入口 null 参数等）。
