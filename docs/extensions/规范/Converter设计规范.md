# Converter 类型转换器设计规范（bytebean-extensions 模块）

本文档定义 `BeanCopier` 阶段二核心能力——类型转换器的设计契约、接口形态与与现有缓存/配对机制的协作边界。依据 `BeanCopier设计规范.md` 第 8 节演进路线"阶段二引入 CopierOptions / 类型转换器"。

> 本文档只描述 extensions 层的 converter 策略与语义，不描述 core 层的类型处理。converter 路径**不修改任何 core API**，完全在 extensions 层闭环。

---

## 1. 动机与约束

### 1.1 为什么需要 converter

严格类型匹配（设计规范 5.3）不做拆装箱、不做隐式转换，对 `String → Integer`、`Long → Date`、JSON 字符串 → POJO 等场景无能为力。converter 为这些场景提供**用户自定义的类型转换钩子**。

### 1.2 硬约束（架构选择）

- **Registry 不入缓存键**：缓存键只有 `CopyKey(originClass, targetClass)`，仅服务无 Registry 的严格匹配调用；带 Registry 的调用不进入缓存，避免不同场景配置串场。
- **带 Registry 调用现解析**：registry 为 null 或空时按严格匹配走缓存；registry 非空时每次调用由 `CopyResolver` 重新解析计划，Registry 作为执行期参数即时消费。
- **extensions 层零 ASM**：converter 以虚调用形式嵌入复制函数，不引入额外字节码生成。
- **严格匹配路径零影响**：不传 Registry 或 Registry 为空时，走与基础入口完全一致的严格匹配语义。

---

## 2. 核心接口

### 2.1 Converter 与 ConverterKey

```java
public record ConverterKey(Class<?> fromType, Class<?> toType) {}

public interface Converter<F, T> {
    ConverterKey getKey();
    T convert(F from);
}
```

- `getKey()` 返回 `(fromType, toType)` 匹配键，Registry 据此 O(1) 查表；Converter 不感知字段名。
- `convert` 执行转换：就地写路径只在来源值非 null 时调用；重建路径允许用 converter 处理 null（填充默认值）。
- `Converter.of(Class<F>, Class<T>, Function<F,T>)` 是首选工厂，三个参数均做非空校验，并返回自声明 key 的 converter。
- 转换函数由调用方提供，如 `Converter.of(String.class, Integer.class, Integer::parseInt)`。

### 2.2 ConverterRegistry

```java
public final class ConverterRegistry {
    public ConverterRegistry();
    public static ConverterRegistry empty();
    public ConverterRegistry register(Converter<?, ?> converter);
    public ConverterRegistry registerAll(List<Converter<?, ?>> converters);
    public Converter<?, ?> lookup(ConverterKey key);
    public boolean isEmpty();
}
```

- **单 Map 存储**：内部使用 `ConcurrentHashMap`，支持并发注册与查找；key 为 `ConverterKey(fromType, toType)`，value 为 Converter。
- **Builder 模式**：`register` 原地 put 并返回 `this`，支持 `registry.register(c1).register(c2)` 链式调用；同 key 再次注册**后者覆盖前者**，保持幂等。
- **无 fieldName 维度**：Converter 只解决「这个类型的值怎么转成那个类型」；不同业务场景各自维护独立 Registry 实例，不在一个 Registry 内用 fieldName 分流。
- **空 Registry**：`empty()` 返回不可变空单例；在其上调用 `register` 抛 `UnsupportedOperationException`。`BeanCopier` 入口层用 `registry == null || registry.isEmpty()` 判断是否退化为严格匹配。
- **批量注册**：`registerAll(List)` 逐个调用 `register`；列表为 null 或含 null 元素时抛 `NullPointerException`。

---

## 3. 配对与查表规则

### 3.1 整体流程

对每个目标 setter 或 Record 组件：

1. 来源侧无同名 getter → 跳过该字段。
2. getter 返回类型与目标类型 `.equals`：
   - 相等 → 有 converter 则用它覆盖转换，无 converter 则直接传值（严格匹配快路径）。
   - 不等 → 有 converter 则转换后写入，无 converter 则跳过该字段。
3. 就地写路径 getter 返回 null 时跳过 converter 与 setter；重建路径允许 converter 处理 null。

### 3.2 查表与优先级

- 查表使用 `lookup(new ConverterKey(getterReturnType, targetType))`，O(1)。
- 只有 `(fromType, toType)` 两维匹配键，**不存在字段级 > 通用的优先级**；同 key 重复注册后者覆盖前者。

### 3.3 类型匹配规则

Registry lookup 中的类型判断使用 `Class.equals`，与严格匹配路径对齐：

- 不做拆装箱兼容（`Integer.class` ≠ `int.class`）
- 不做父类/子类兼容（`Number.class` 不匹配 `Integer.class`）
- converter 必须精确注册到具体的 fromType → toType

如需一对多转换，由 converter 内部自行判断；Registry 只管类型对路由。

---

## 4. 执行语义

### 4.1 就地写路径

- getter 返回 null → 跳过 converter 与 setter，目标保持原值。
- converter 返回 null → 跳过 setter，目标保持原值。
- converter 内部抛出的异常原样传播，不包装、不吞掉。

### 4.2 重建路径

- 按 Record 组件位组装参数；来源缺失组件传 null。
- getter 返回 null 时 converter 仍被调用，支持 null → 默认值填充；无 converter 时组件为 null。
- primitive 组件收到 null 时拆箱失败，异常原样传播。
- converter 内部抛出的异常原样传播。

---

## 5. BeanCopier 入口

### 5.1 重载入口

```java
public static <O, T> T copy(O origin, Class<T> targetClass);
public static <O, T> T copyInto(O origin, T target);
public static <O, T> T copy(O origin, Class<T> targetClass, ConverterRegistry registry);
public static <O, T> T copyInto(O origin, T target, ConverterRegistry registry);
```

### 5.2 入口层分流逻辑

- 两个入口均要求 `origin` 非 null；`copy` 还要求 `targetClass` 非 null。
- `copyInto` 传入 Record 实例时抛 `IllegalArgumentException`，不受 Registry 影响。
- `registry == null || registry.isEmpty()` 时退化为无 Registry 的严格匹配语义。
- Registry 非空时每次调用现解析计划，不命中缓存；Registry 作为执行期参数传入，converter 效果逐次调用即时生效。

### 5.3 四种模型的 converter 入口行为

| 模型 | 无 Registry | 有 Registry |
|---|---|---|
| `copy(origin, Class<T>)` + BEAN_TO_BEAN | 缓存，严格匹配 | 每次现解析，converter 执行期生效 |
| `copyInto(origin, target)` + BEAN_TO_BEAN | 缓存，严格匹配 | 每次现解析，converter 执行期生效 |
| `copy(origin, Class<T>)` + RECORD_TO_BEAN | 缓存，严格匹配 | 每次现解析，converter 执行期生效 |
| `copyInto(origin, target)` + RECORD_TO_BEAN | 缓存，严格匹配 | 每次现解析，converter 执行期生效 |
| `copy(origin, Class<T>)` + BEAN_TO_RECORD | 缓存，严格匹配 | 每次现解析，converter 执行期生效 |
| `copyInto(origin, target)` + BEAN_TO_RECORD | 入口拦截抛异常 | 入口拦截抛异常，Registry 不改变拦截 |
| `copy(origin, Class<T>)` + RECORD_TO_RECORD | 缓存，严格匹配 | 每次现解析，converter 执行期生效 |
| `copyInto(origin, target)` + RECORD_TO_RECORD | 入口拦截抛异常 | 入口拦截抛异常，Registry 不改变拦截 |

---

## 6. 改动范围

| 文件 | 职责 |
|---|---|
| `copier/Converter.java` | Converter 类型对转换接口与 `of` 工厂（不使用 lambda） |
| `copier/ConverterKey.java` | `(fromType, toType)` 匹配键 |
| `copier/ConverterRegistry.java` | 单 Map Builder 容器与查表 |
| `copier/BeanCopier.java` | 四个公开入口、registry 规范化与缓存命中 |
| `copier/internal/resolver/CopyResolver.java` | 模型判定与分派 |
| `copier/internal/builder/CopyPlanBuilder.java` | 配对、converter 查表与执行函数生成 |

缓存层仅服务无 Registry 路径；带 Registry 路径绕开缓存，`CopyKey` 布局不变。

---

## 7. 演进路线更新

BeanCopier 设计规范第 8 节演进路线中阶段二-1 更新为：

| 阶段 | 内容 | 兼容性 |
|---|---|---|
| 二-1 | `Converter` + `ConverterKey` + Builder 模式 `ConverterRegistry`；BeanCopier 新增 2 个带 Registry 的重载；无 Registry 入口走缓存，Registry 非空时现解析、执行期驱动；严格匹配路径行为不变 | 新增 API，默认行为完全不变 |

---

## 8. 不做清单（Out of Scope）

| 能力 | 理由 |
|---|---|
| 按 Registry 内容建缓存键或缓存转换结果 | 带 Registry 的调用直接绕开缓存、逐次现解析；同一类型对不同场景的配置靠独立实例隔离 |
| 全局静态 ConverterRegistry | 调用方通过参数传入，无全局状态污染 |
| 就地写路径用 converter 覆盖 null 值 | 就地写保持「null 不覆盖」契约；重建路径允许 converter 处理 null |
| Converter 做父类/子类兼容 | Registry 类型匹配用 `equals`，特殊逻辑由 converter 内部实现 |
| 通过 converter 让 Record 支持就地写 | Record 不可变、无 setter，物理不可能 |
| 自动发现/注册 Converter | 用户显式注册，无 SPI/自动扫描机制 |
| BeanCopier 入口的 Builder 模式 | 保持入口签名简洁，ConverterRegistry 承担配置职责 |
| Converter 链路（多个 converter 串联） | 单 converter 足够，复杂转换在 converter 内部组合 |
| fieldName 维度的 converter 匹配 | 多场景靠不同 Registry 实例隔离，不在单实例内用 fieldName 分流 |
