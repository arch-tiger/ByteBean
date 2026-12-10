# BeanCopier 设计规范（ai 层）

对外行为以 [`README.md`](../../../README.md) 的公共 API 与模块能力为准；本文件规定复制器的实现分派、配对、缓存与依赖约束，不新增 README 未声明的对外行为。README 未写明、但当前实现需要固定的规则标为“实现约定”，集中在 §9。类型转换的执行细节见同层 [`ai-Converter设计规范.md`](./ai-Converter设计规范.md)。

## 1. 分层边界

- core 出机制，extensions 出策略：core 负责成员索引化访问（字节码 / 回退、缓存），extensions 只消费公开访问器与 `support.model` 数据类。
- 不依赖 `core.bytecode`、`core.invoker` 内部实现。
- 失败透传：访问器索引缺失按跳过规则处理；core 抛出的运行时异常由 core 层抛出，extensions 不包装。

## 2. 包结构

```
io.github.archtiger.bytebean.extensions
├── copier/                              # 公开 API
│   ├── BeanCopier.java                  # 门面：四个静态入口
│   ├── Converter.java / ConverterKey.java
│   └── ConverterRegistry.java
├── copier/internal/                      # 实现细节，不对外承诺兼容
│   ├── model/                           # CopyKey / CopyAction / CopyFunction
│   ├── resolver/                        # CopyResolver + 四模型解析器
│   └── builder/                         # CopyPlanBuilder（配对与执行骨架）
└── support/                             # BeanNamingUtil / StrUtil
```

- `internal`、`support` 视为模块私有，后续启用 JPMS 时从 `module-info` 移除导出。
- `internal` 按职责分 `model` / `resolver` / `builder` 三子包；跨子包被调用的 `CopyResolver` 与 `CopyPlanBuilder` 为 public，其余包级可见。
- 每个新能力自带 `internal` 子包，不得复用其他能力的内部类。

## 3. 公开入口与分派

入口签名与用途以 README 的公共 API 为准。实现分派如下：

| 入口 | 目标创建 | 写入方式 | Record 目标 |
| :--- | :--- | :--- | :--- |
| `copy(origin, Class<T>)` | 自动创建 | Bean 调无参构造器 + setter；Record 调规范构造器重建 | 正常返回新实例 |
| `copyInto(origin, T target)` | 调用方预创建 | setter 就地写 | 抛 `IllegalArgumentException`（实现约定） |
| `copy(origin, Class<T>, ConverterRegistry)` | 同 `copy` | 同 `copy`，执行期 converter 转换 | 同 `copy` |
| `copyInto(origin, T target, ConverterRegistry)` | 同 `copyInto` | 同 `copyInto`，执行期 converter 转换 | 同 `copyInto` |

- `registry == null || registry.isEmpty()` 时走无注册表的严格匹配缓存计划；registry 非空时每次调用现解析，不读取也不写入缓存，避免不同配置串场。
- `origin` 非 null；`copy` 的 `targetClass` 非 null；`copyInto` 的 `target` 非 null 且不得为 Record 实例。这些是前置条件，README 未定义其异常形态。
- Bean 目标不可实例化（`abstract` / 接口 / `enum`）或没有无参构造器时 `copy` 抛 `IllegalArgumentException`（实现约定）。
- 复制是浅拷贝：只搬运引用，不克隆可变对象。

## 4. 四种复制模型

由「来源是否 Record × 目标是否 Record」交叉决定，模型由 `CopyResolver.resolve(CopyKey)` 推导：

| 模型 | 主序驱动 | 返回值 | null 语义 | 缺失属性 |
| :--- | :--- | :--- | :--- | :--- |
| BEAN_TO_BEAN | 目标 setter 列表 | 新 Bean 或原 target | 来源 null 不覆盖 | 目标独有属性保持默认值 |
| RECORD_TO_BEAN | 目标 setter 列表 | 新 Bean 或原 target | 同上 | 同上 |
| BEAN_TO_RECORD | 目标 Record 组件列表 | 新 Record 实例 | 组件传 null | 来源缺失组件传 null |
| RECORD_TO_RECORD | 目标 Record 组件列表 | 新 Record 实例 | 同上 | 同上 |

BEAN_TO_RECORD / RECORD_TO_RECORD 的就地写入口在入口层拦截，不进入解析。

## 5. 计划解析与缓存

无 Registry 入口采用「compile once, run many」三段式；Registry 非空入口跳过缓存查询，每次现解析后执行：

1. **缓存查询**：按 `CopyKey(originClass, targetClass)` 查 Caffeine 缓存，命中直接执行。
2. **计划解析**：由 `CopyResolver` 按模型分派到解析器 → 选来源视图（Bean 走 `getXxx` / `isXxx`，Record 走分量同名）→ 调 `CopyPlanBuilder` 配对 → 产出不可变 `CopyAction[]`（就地写）或重建计划（getter 索引数组 + 构造器索引）。
3. **执行**：按计划循环调用索引化 API，零反射、零 Map 查找。

- 缓存键只有来源类与目标类；Registry 不入键。
- 缓存值为弱引用，值回收后允许 ClassLoader 卸载。
- 就地写与重建分别收敛到 `CopyPlanBuilder.buildInPlaceCopier` / `buildRecordRebuildCopier`；四个解析器内部不得复制配对逻辑。

## 6. 属性配对

### 6.1 getter / setter 识别（实现约定）

- getter：`public`、非 `static`、无参；`getXxx`（长度 > 3）或 `isXxx`（长度 > 2 且返回 `boolean` 或 `Boolean`；`AtomicBoolean` 不计）。
- setter：`public`、非 `static`、`set` 前缀（长度 > 3）、恰好一参。
- 排除：`Object` 声明方法、编译器 `synthetic` / 桥接方法、`static` 方法。
- 重载消歧：按方法名建 Map 前先按参数过滤（getter 无参、setter 单参）；同键冲突保留首个声明（子类优先），不抛异常。

### 6.2 名称匹配（实现约定）

- 去前缀后首字母小写：`setName ⇄ name`、`getName ⇄ name`、`isActive ⇄ active`。
- 查找顺序：裸字段名 → `isXxx` → `getXxx`；`is` 优先、`get` 兜底。
- 同一属性同时存在 `isXxx` 与 `getXxx` 时 `isXxx` 胜出，被遮蔽的 `getXxx` 不参与配对；即使 `getXxx` 类型更匹配也不改变选择。

### 6.3 类型匹配（实现约定）

- 严格匹配（无 Registry 路径）：getter 返回类型必须与 setter 参数类型（或 Record 组件类型）`Class.equals`；不匹配即跳过。
- Converter 路径：宽松配对——getter 存在且两侧索引有效就收入计划；执行期按 `(getterReturnType, targetType)` 查表。converter 可救回类型 mismatch、可覆盖严格匹配。

### 6.4 null 处理差异（实现约定）

- 就地写：getter 返回 null 时跳过 converter 与 setter，目标保持原值。
- 重建：getter 返回 null 时 converter 仍被调用（支持 null → 默认值填充）；无 converter 时组件为 null。

## 7. Record 重建

- 入口使用 `Class.getRecordComponents()` 获取组件清单；规范构造器通过 `ConstructorAccessors` 按组件类型序列精确获取索引，不启发式猜测。
- 组件顺序由 `RecordComponent` 决定，不受额外大参数构造器干扰。
- 组件收到 null 时的拆箱异常原样传播。
- 不做部分合并：按组件位组装参数，缺失或类型不匹配均传 null。

## 8. 依赖

| 依赖 | 决策 | 理由 |
| :--- | :--- | :--- |
| `bytebean-core` | compile | 唯一机制层来源 |
| `bytebean-shaded` | compile | Caffeine 已重定位，随 core 传递 |
| `cn.hutool:hutool-core` | test | 主代码零使用，测试按需使用；`StrUtil` 自研替代 |
| `junit-jupiter` | test | 测试 |
| byte-buddy | 移除 | 源码零使用；extensions 不得自带第二套字节码生成器 |

## 9. 实现约定与 README 差异

| 项 | README | 当前实现 | 性质 |
| :--- | :--- | :--- | :--- |
| `copyInto` 目标为 Record | 未声明 | 抛 `IllegalArgumentException` | 实现约定 |
| null 覆盖策略 | 未声明 | 就地写不覆盖；重建允许 converter 处理 null | 实现约定 |
| getter / setter 识别 | 未声明 | JavaBean 约定 + 可见性 / static / 合成过滤 | 实现约定 |
| 严格类型匹配 | 未声明 | `Class.equals`，不拆装箱、不做父子类兼容 | 实现约定 |
| Bean 目标无无参构造器 | 未声明 | 抛 `IllegalArgumentException` | 实现约定 |
| 缓存与 Registry | 未声明 | 无 Registry 缓存；Registry 非空每次现解析 | 实现约定 |

这些规则是当前版本的复制语义，由本文件与测试固定；README 若补充相应条款，以 README 为准并同步本表。

## 10. 演进

| 阶段 | 内容 | 状态 |
| :--- | :--- | :--- |
| 一 | 包结构迁移、四场景 resolver 分派、重载消歧、Record 组件化、`copy(origin, Class<T>)` 创建入口 | 已完成 |
| 二-1 | Converter 类型转换器：四个带 Registry 重载入口、Registry 不入键且非空时现解析、执行期驱动 | 已完成 |
| 二-2 | `CopierOptions`：null 覆盖策略、字段忽略、名称映射、拆装箱宽松匹配 | 候选 |
| 三 | 嵌套对象复制、Map↔Bean 复制，以新 feature 包落地 | 候选 |

## 11. 对应用例文档

功能与边界用例见 `../测试用例/BeanCopier测试用例.md`；并发场景见 `../测试用例/BeanCopier场景测试用例.md`。用例以 README 与本文件为预期来源。
