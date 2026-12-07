# Converter 类型转换器设计规范（bytebean-extensions 模块）

本文档定义 BeanCopier 阶段二核心能力——类型转换器的设计契约、接口形态与与现有缓存/配对机制的协作边界。依据 `BeanCopier设计规范.md` 第 8 节演进路线"阶段二引入 CopierOptions / 类型转换器"。

> 本文档只描述 extensions 层的 converter 策略与语义，不描述 core 层的类型处理。converter 路径**不修改任何 core API**，完全在 extensions 层闭环。

---

## 1. 动机与约束

### 1.1 为什么需要 converter

严格类型匹配（设计规范 5.3）不做拆装箱、不做隐式转换，对 `String → Integer`、`Long → Date`、JSON 字符串 → POJO 等场景无能为力。converter 为这些场景提供**用户自定义的类型转换钩子**。

### 1.2 硬约束（架构选择）

- **缓存层与 converter 隔离**：缓存键只有 `CopyKey(originClass, targetClass)`，**不含 Registry**。原因：同一类型对在不同业务场景（翻译、Excel 导入、数值截断）可能需要完全不同的 converter 配置，缓存后会串场。
- **带 Registry 的调用绕开缓存**：每次传入非空 Registry 时，`CopyPlanBuilder` 重新解析配对计划（遍历 setter + registry entries），不缓存、不复用。解析成本 O(N) setter × O(M) registry entries，可接受。
- **extensions 层零 ASM**：converter 以虚调用形式嵌入热路径 lambda，不引入额外字节码生成。
- **严格匹配路径零影响**：不传 Registry 或 Registry 为空时，走当前严格匹配缓存路径，行为与今天完全一致，零热路径额外开销。

---

## 2. 核心接口

### 2.1 Converter 函数式接口

```java
@FunctionalInterface
public interface Converter<F, T> {
    T convert(F from);
}
```

- 单抽象方法 `convert`，参数 `from` 为来源值，返回值为转换后的目标值。
- **Converter 不处理 null 输入**：getter 返回 null 时直接跳过 converter，进入现有"null 不覆盖"语义（就地写跳过 setter / 重建传 null）。理由：与现有契约天然对齐，converter 内部不用反复判空；想做"null → 默认值"的场景应改用字段默认值或单独的 `nullFallback` 机制（不在本阶段实现）。
- lambda / method reference 可直接传入，如 `Integer::parseInt`、`s -> s.trim()`。

### 2.2 ConverterRegistry

Registry 是**不可变容器**，内部维护有序的 `Entry` 列表，不做类型匹配逻辑（匹配由 `CopyPlanBuilder` 负责）。

```java
public final class ConverterRegistry {
    // 内部数据结构（包级可见给 CopyPlanBuilder 用）
    record Entry(
        String fieldName,           // null 表示通用（不限字段），非 null 表示字段级
        Class<?> fromType,          // 来源类型（getter 返回类型）
        Class<?> toType,            // 目标类型（setter 参数类型 / Record 组件类型）
        Converter<?, ?> converter   // 转换函数
    ) {}

    private final List<Entry> entries;

    // 注册：通用 converter（fieldName = null）
    public ConverterRegistry register(Class<?> fromType, Class<?> toType, Converter<?, ?> converter);

    // 注册：字段级 converter（fieldName 精确匹配）
    public ConverterRegistry register(String fieldName, Class<?> fromType, Class<?> toType, Converter<?, ?> converter);

    // 链式注册：register 返回新实例（不可变语义）
    // 空注册：ConverterRegistry.empty() 返回空 Registry，用于转发判断

    // 暴露给 CopyPlanBuilder 用，不对外承诺
    List<Entry> entries();
}
```

**不可变语义**：`register` 返回新 `ConverterRegistry` 实例，不修改原实例。调用方可以安全地持有一个 Registry 实例多次使用，也可以链式构建。

**空 Registry**：`ConverterRegistry.empty()` 返回 entries 为空的实例。`BeanCopier` 入口层用 `registry == null || registry.entries().isEmpty()` 判断是否转发到现有缓存路径。

---

## 3. 配对阶段：converter 查表规则

### 3.1 整体流程

`CopyPlanBuilder` 配对阶段（就地写和重建两个骨架统一适用）对每个字段按以下优先级判定：

```
对每个字段（目标 setter 或 Record 组件）：

1. lookupGetter 双查来源侧 getter（现有逻辑不变）
   ├─ 未找到 getter → 跳过该字段（现有行为）
   └─ 找到 getter ↓

2. 严格类型匹配（现有逻辑不变）
   ├─ getter 返回类型 .equals 目标类型
   │   ├─ 有 Registry？
   │   │   ├─ 是 → 查该字段是否有 converter 覆盖（见 3.2）
   │   │   │   ├─ 有 converter → 记录 CopyAction(converter=xxx)
   │   │   │   └─ 无 converter → 记录 CopyAction(converter=null) ← 快路径，零额外开销
   │   │   └─ 否 → 记录 CopyAction(converter=null) ← 当前缓存路径
   └─ getter 返回类型 ≠ 目标类型
       ├─ 有 Registry？
       │   ├─ 是 → 查 converter（见 3.2）
       │   │   ├─ 有 converter → 记录 CopyAction(converter=xxx)
       │   │   └─ 无 converter → 跳过该字段（与当前行为一致）
       │   └─ 否 → 跳过该字段（当前行为）
```

**核心语义变化**：严格匹配时如果有 converter 注册，**converter 可以覆盖原类型**（比如 `Integer→Integer` 的 converter 做范围截断、`String→String` 的 converter 做加密）；类型不匹配时 converter 是**唯一救星**，没有就跳过。

### 3.2 Converter 查表优先级

对给定字段（fieldName + fromType + toType），Registry 内 entries 的匹配顺序：

```
1. 字段级精确匹配：fieldName 精确相等 AND fromType 相等 AND toType 相等
2. 通用匹配（fieldName = null）：fromType 相等 AND toType 相等
3. 都没有 → 该字段不使用 converter
```

字段级 > 通用，与用户直觉一致（显式注册优先于默认规则）。

### 3.3 类型匹配规则

Registry lookup 中的类型判断使用 `Class.equals`，与严格匹配路径对齐：
- 不做拆装箱兼容（`Integer.class` ≠ `int.class`）
- 不做父类/子类兼容（`Number.class` 不匹配 `Integer.class`）
- converter 必须精确注册到具体的 fromType → toType

如果未来需要"一个 converter 处理多个类型"，converter 内部可以自己做 instanceof 判断——Registry 只管类型对路由，converter 内部逻辑完全由用户控制。

---

## 4. 执行阶段：热路径 lambda

### 4.1 就地写路径（扩展后）

```java
// CopyAction 扩展：多一个 converter 字段
public record CopyAction(
    int originGetterIndex,
    int targetSetterIndex,
    Converter<?, ?> converter    // null = 严格匹配快路径；非 null = converter 路径
) {}

// buildInPlaceCopier lambda（Registry 非空时生成）：
return (origin, target) -> {
    for (CopyAction action : plan) {
        final Object getterValue = originMethodAccessors.invoke(action.originGetterIndex(), origin);
        if (getterValue == null) continue;
        // converter 调用：快路径 converter=null，直接复用 getterValue
        final Object value = action.converter != null
                ? action.converter.convert(getterValue)
                : getterValue;
        targetMethodAccessors.invoke1(action.targetSetterIndex(), target, value);
    }
    return target;
};
```

**零 converter 成本**：严格匹配且无 converter 覆盖的字段，lambda 中 `action.converter != null` 判断为 false，直接跳过，和当前代码等价。

### 4.2 重建路径（扩展后）

```java
// lambda（Registry 非空时生成）：
return (origin, target) -> {
    final Object[] args = new Object[componentCount];
    for (int i = 0; i < componentCount; i++) {
        final int getterIndex = getterIndexArray[i];
        if (getterIndex == ExceptionCode.INVALID_INDEX) {
            args[i] = null;
            continue;
        }
        Object rawValue = originMethodAccessors.invoke(getterIndex, origin);
        // Record 重建路径：getter 返回 null 时也可以走 converter（比如 null → 默认值）
        final Converter<?, ?> converter = converterArray[i];  // null 表示无 converter
        args[i] = converter != null
                ? converter.convert(rawValue)
                : rawValue;
    }
    @SuppressWarnings("unchecked") final T rebuilt = (T) constructorAccessors.newInstance(...);
    return rebuilt;
};
```

**重建路径的 null 处理差异**：Record 重建场景 `rawValue` 可能为 null（getter 返回 null），Converter 仍然会被调用。理由：Record 重建按组件位组装参数，有些场景希望用 converter 做"null → 默认值"填充（比如 String 组件 getter 返回 null，converter 填充空字符串）。这与就地写路径"null 不覆盖"语义不同，但合理——就地写有 target 实例可以保持原值，重建场景没有 target 实例，只能用 converter 处理 null。

---

## 5. BeanCopier 入口扩展

### 5.1 新增重载入口

```java
// 现有入口（完全不变，零影响）
public static <O, T> T copy(O origin, Class<T> targetClass);
public static <O, T> T copyInto(O origin, T target);

// 新增重载（带 ConverterRegistry）
public static <O, T> T copy(O origin, Class<T> targetClass, ConverterRegistry registry);
public static <O, T> T copyInto(O origin, T target, ConverterRegistry registry);
```

### 5.2 入口层分流逻辑

```java
public static <O, T> T copy(O origin, Class<T> targetClass, ConverterRegistry registry) {
    // 前置校验（复用现有逻辑）
    Objects.requireNonNull(origin, "origin must not be null");
    Objects.requireNonNull(targetClass, "targetClass must not be null");

    // Registry 为空 → 转发到现有缓存路径
    if (registry == null || registry.entries().isEmpty()) {
        return copy(origin, targetClass);
    }

    // Registry 非空 → 绕开缓存，CopyPlanBuilder 现解析
    // Record 目标 → 现解析重建计划
    // Bean 目标 → 先创建实例，现解析就地写计划
    // ...
}
```

### 5.3 四种模型的 converter 入口行为

| 模型 | 无 Registry（缓存路径） | 有 Registry（现解析路径） |
|---|---|---|
| `copy(origin, Class<T>)` + BEAN_TO_BEAN | ✅ 缓存，严格匹配 | ✅ 现解析，支持 converter 覆盖 |
| `copyInto(origin, target)` + BEAN_TO_BEAN | ✅ 缓存，严格匹配 | ✅ 现解析，支持 converter 覆盖 |
| `copy(origin, Class<T>)` + RECORD_TO_BEAN | ✅ 缓存，严格匹配 | ✅ 现解析，支持 converter 覆盖 |
| `copyInto(origin, target)` + RECORD_TO_BEAN | ✅ 缓存，严格匹配 | ✅ 现解析，支持 converter 覆盖 |
| `copy(origin, Class<T>)` + BEAN_TO_RECORD | ✅ 缓存，严格匹配 | ✅ 现解析，支持 converter 覆盖 |
| `copyInto(origin, target)` + BEAN_TO_RECORD | ❌ 入口拦截抛异常 | ❌ 入口拦截抛异常 |
| `copy(origin, Class<T>)` + RECORD_TO_RECORD | ✅ 缓存，严格匹配 | ✅ 现解析，支持 converter 覆盖 |
| `copyInto(origin, target)` + RECORD_TO_RECORD | ❌ 入口拦截抛异常 | ❌ 入口拦截抛异常 |

converter 路径不改变 Record 目标的 `copyInto` 拦截行为——converter 不能让 Record 变成可就地写的类型。

---

## 6. 改动范围

| 文件 | 改动 | 说明 |
|---|---|---|
| `copier/internal/model/Converter.java` | **新增** | Converter 函数式接口 |
| `copier/internal/model/ConverterRegistry.java` | **新增** | 不可变 Registry + Entry record |
| `copier/internal/model/CopyAction.java` | **修改** | record 加 `converter` 字段，现有无 converter 缓存路径生成 CopyAction(converter=null) |
| `copier/internal/resolver/CopyResolver.java` | **修改** | 新增带 Registry 的 resolve 重载，绕开缓存 |
| `copier/internal/resolver/CopyXxxResolver.java` | **修改** | 四个 resolver 新增带 Registry 的 resolve 重载 |
| `copier/internal/builder/CopyPlanBuilder.java` | **修改** | 配对阶段加 converter 查表；lambda 加一行 converter 调用 |
| `copier/BeanCopier.java` | **修改** | 新增 2 个带 Registry 的重载入口；Registry 为空时转发到现有方法 |

**不改动**：现有两个入口方法体、`CopyKey` record、缓存层逻辑。

---

## 7. 演进路线更新

BeanCopier 设计规范第 8 节演进路线更新为：

| 阶段 | 内容 | 兼容性 |
|---|---|---|
| 一 | 包结构迁移、四场景收敛为 resolver + 写入策略、重载消歧、Record 组件化、依赖清理；新增 `copy(origin, Class<T>)` 创建入口；实例入口为 `copyInto(origin, T target)`，Record 目标抛异常 | 新增 Class 入口；实例入口更名为 `copyInto` |
| 二-1 | **Converter 类型转换器**：新增 `Converter` 函数式接口 + `ConverterRegistry` 不可变容器；BeanCopier 新增 2 个带 Registry 的重载入口；converter 路径绕开缓存每次现解析；严格匹配路径零影响 | 新增 API，默认行为完全不变 |
| 二-2 | `CopierOptions` 其余能力：null 覆盖策略、字段忽略名单、名称显式映射、拆装箱宽松匹配 | 新增 API，默认行为维持现状 |
| 三（候选） | 嵌套对象复制、Map ↔ Bean 复制等，以新 feature 包落地 | 不受 BeanCopier 约束 |

Converter 作为阶段二第一个子任务优先落地——它是后续拆装箱、宽松匹配的基础钩子。

---

## 8. 不做清单（Out of Scope）

以下能力**不在本阶段实现**，明确排除避免范围漂移：

| 能力 | 理由 | 可作为未来阶段 |
|---|---|---|
| Converter 缓存 | Registry 不入缓存键，同一类型对不同 converter 配置会串场 | — |
| 全局静态 ConverterRegistry | 调用方通过参数传入，无全局状态污染 | — |
| Converter 处理 null 输入 | 与现有"null 不覆盖"契约对齐，converter 内部判空自行处理 | — |
| Converter 处理父类/子类兼容 | Registry 类型匹配用 `equals`，converter 内部自行 instanceof 判断 | — |
| 通过 Converter 让 Record 支持就地写 | 物理不可能，Record 是 final + 无 setter | — |
| 自动发现/注册 Converter | 用户显式注册，无 SPI/自动扫描机制 | — |
| BeanCopier 入口的 Builder 模式 | 保持入口签名简洁，ConverterRegistry 承担配置职责 | — |
| Converter 链路（多个 converter 串联） | 单 converter 足够，复杂转换在 converter 内部组合 | — |
