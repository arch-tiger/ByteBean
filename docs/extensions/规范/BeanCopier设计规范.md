# BeanCopier 设计规范（bytebean-extensions 模块）

本文档定义 extensions 层复制门面的分层边界、包结构与对外行为契约。依据 core 层公开访问器（`FieldAccessors` / `MethodAccessors` / `ConstructorAccessors`）与 `support.model` 数据类构建，不依赖 `core.bytecode`、`core.invoker` 内部实现。

Converter 类型转换器的接口与语义见 `Converter设计规范.md`，本文只引用其入口行为。

---

## 1. 分层边界

- **core 出机制，extensions 出策略**：core 负责成员索引化访问（字节码/回退、缓存），extensions 在此之上提供面向使用者的高级能力。
- **失败透传**：访问器索引缺失按跳过规则处理；运行时异常（如模块未开放）由 core 层抛出，extensions 不包装。

---

## 2. 包结构

```
com.github.archtiger.bytebean.extensions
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

约束：
- `internal`、`support` 视为模块私有，后续启用 JPMS 时从 `module-info` 移除导出。
- `internal` 按职责分 `model` / `resolver` / `builder` 三子包，跨子包被调用的 `CopyResolver` 与 `CopyPlanBuilder` 为 public，其余包级可见。
- 每个新能力自带 `internal` 子包，不得复用其他能力的内部类。

---

## 3. 入口定义与模型分派

### 3.1 四个公开入口

| 入口 | 目标创建 | 写入方式 | Record 目标行为 |
| :--- | :--- | :--- | :--- |
| `copy(origin, Class<T>)` | 自动创建 | Bean 调无参构造器 + setter；Record 调规范构造器重建 | ✅ 正常返回新实例 |
| `copyInto(origin, T target)` | 调用方预创建 | setter 就地写 | ❌ **抛 `IllegalArgumentException`** |
| `copy(origin, Class<T>, ConverterRegistry)` | 同 `copy` | 同 `copy`，执行期 converter 转换 | ✅ 正常返回新实例 |
| `copyInto(origin, T target, ConverterRegistry)` | 同 `copyInto` | 同 `copyInto`，执行期 converter 转换 | ❌ **抛 `IllegalArgumentException`** |

registry 为 null 或空时走缓存中的严格匹配计划；registry 非空时每次调用现解析计划、不命中缓存，避免不同 Registry 配置串场。

### 3.2 四种复制模型

由「来源是否 Record × 目标是否 Record」交叉决定，模型由 `CopyResolver.resolve(CopyKey)` 纯函数推导：

| 模型 | 主序驱动 | 返回值 | null 语义 | 缺失属性语义 |
| :--- | :--- | :--- | :--- | :--- |
| BEAN_TO_BEAN | 目标 setter 列表 | 新 Bean 或原 target | 来源 null 不覆盖 | 目标独有属性保持默认值 |
| RECORD_TO_BEAN | 目标 setter 列表 | 新 Bean 或原 target | 同上 | 同上 |
| BEAN_TO_RECORD | 目标 Record 组件列表 | **新 Record 实例** | 组件传 null | 来源缺失组件传 null |
| RECORD_TO_RECORD | 目标 Record 组件列表 | **新 Record 实例** | 同上 | 同上 |

**就地写入口的模型限制**：BEAN_TO_RECORD / RECORD_TO_RECORD 在入口层即拦截抛异常，不进入解析。

### 3.3 语义约束

- `origin` 非 null；`copy` 入口 `targetClass` 非 null；`copyInto` 入口 `target` 非 null 且不得为 Record 实例。
- Bean 目标无无参构造器时 `copy` 抛 `IllegalArgumentException`，Fail Fast。
- Record 重建场景**不做部分合并**：按组件位组装参数，缺失或类型不匹配均传 null。
- Record 目标报错消息必须引导改用 `copy(origin, Xxx.class)` 入口。
- 复制为**浅拷贝**：只搬运引用，不克隆可变对象。

---

## 4. 核心流程

无 Registry 入口采用「compile once, run many」三段式；registry 非空的入口跳过缓存查询，每次现解析后执行：

1. **缓存查询**（仅无 Registry 路径）：按 `CopyKey(originClass, targetClass)` 查 Caffeine 缓存，命中直接执行。
2. **计划解析**（缓存 miss 或带 Registry 调用）：由 `CopyResolver` 按模型分派到解析器 → 选来源 getter 视图（Bean 走 `getXxx/isXxx`、Record 走分量同名）→ 调 `CopyPlanBuilder` 配对 → 产出不可变 `CopyAction[]`（就地写）或重建计划（`int[]` getterIndexArray + 构造器索引）。
3. **执行**（热路径）：按计划循环调用索引化 API，零反射、零 Map 查找。

去重要求：就地写与重建分别收敛到 `CopyPlanBuilder.buildInPlaceCopier` / `buildRecordRebuildCopier`；四个解析器内部不得复制配对逻辑。

---

## 5. 属性配对规则

### 5.1 getter / setter 识别

- getter：`public`、非 `static`、无参；`getXxx`（长度>3）或 `isXxx`（长度>2 且返回 `boolean` 或 `Boolean`；`AtomicBoolean` 不计）。
- setter：`public`、非 `static`、`set` 前缀（长度>3）、恰好一参。
- **排除项**：`Object` 类声明方法、编译器 `synthetic` / 桥接方法、`static` 方法。
- **重载消歧**：按方法名建 Map 前先按参数过滤（getter 无参、setter 单参）；同键冲突保留首个声明（子类优先），不抛异常。

### 5.2 名称匹配

- 去前缀后首字母小写：`setName ⇄ name`、`getName ⇄ name`、`isActive ⇄ active`。
- 查找顺序：**裸字段名 → `isXxx` → `getXxx`**，`is` 优先、`get` 兜底。
- 同一属性同时存在 `isXxx` 与 `getXxx` 时 `isXxx` 胜出，被遮蔽的 `getXxx` 不参与配对；即使 `getXxx` 类型更匹配也不改变选择。

### 5.3 类型匹配

- **严格匹配**（无 Registry 路径）：getter 返回类型必须与 setter 参数类型（或 Record 组件类型）`Class.equals`；不匹配即跳过。
- **Converter 路径**：宽松配对——getter 存在且两侧索引有效就收入计划；执行期按 `(getterReturnType, targetType)` 查表。converter 可救回类型 mismatch、可覆盖严格匹配。

### 5.4 就地写与重建的 null 处理差异

- **就地写**：getter 返回 null 时跳过 converter 与 setter，目标保持原值。
- **重建**：getter 返回 null 时 converter 仍被调用（支持 null → 默认值填充）；无 converter 时组件为 null。

---

## 6. Record 重建规则

- 入口使用 `Class.getRecordComponents()` 获取组件清单；规范构造器通过 `ConstructorAccessors` 按组件类型序列精确获取索引，不启发式猜测。
- 组件顺序由 `RecordComponent` 决定，不受额外大参数构造器干扰。
- Record 组件收到 null 时的拆箱异常原样传播。

---

## 7. 缓存设计

- **键**：`CopyKey(originClass, targetClass)`，每次调用新建 Record；Caffeine `weakValues()` 回收值时释放键侧 Class 引用，支持 ClassLoader 卸载。
- **值**：`CopyFunction(origin, target, registry)`，缓存条目固定以 null registry 执行；Lambda 捕获 MethodAccessors 持有 Class 强引用。
- **Registry 不入键**：registry 为 null 或空时命中缓存；registry 非空时每次调用现解析计划，不写入也不读取缓存，不同 Registry 不串场。
- **Record 目标缓存行为**：`copyInto` 在入口层拦截 Record 目标抛异常，不产生缓存；`copy` 入口的 BEAN_TO_RECORD / RECORD_TO_RECORD 在无 Registry 路径命中重建计划缓存。

---

## 8. 依赖治理

| 依赖 | 决策 | 理由 |
| :--- | :--- | :--- |
| `bytebean-core` | compile | 唯一机制层来源 |
| `bytebean-shaded` | compile | Caffeine 已重定位，随 core 传递 |
| `cn.hutool:hutool-core` | test 降级 | 主代码零使用，测试按需使用 |
| `junit-jupiter` | test | 测试 |
| **byte-buddy** | 移除 | 源码零使用；extensions 不得自带第二套字节码生成器 |

---

## 9. 演进路线

| 阶段 | 内容 | 状态 |
| :--- | :--- | :--- |
| 一 | 包结构迁移、四场景 resolver 分派、重载消歧、Record 组件化、`copy(origin, Class<T>)` 创建入口 | ✅ 已完成 |
| 二-1 | Converter 类型转换器：四个带 Registry 重载入口、Registry 不入键且非空时现解析、执行期驱动 | ✅ 已完成 |
| 二-2 | `CopierOptions`：null 覆盖策略、字段忽略、名称映射、拆装箱宽松匹配 | 候选 |
| 三 | 嵌套对象复制、Map↔Bean 复制，以新 feature 包落地 | 候选 |
