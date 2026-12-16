# Converter 设计规范（ai 层）

对外入口以 [`README.md`](../../../README.md) 的公共 API 为准；本文件规定转换器的接口形态、注册表行为、查找规则与执行边界，不新增 README 未声明的对外行为。README 未写明但当前实现需要固定的规则标为“实现约定”，集中在 §8。复制器如何使用转换器见同层 [`ai-BeanCopier设计规范.md`](./ai-BeanCopier设计规范.md)。

## 1. 接口与职责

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

## 2. 注册表

`ConverterRegistry` 是唯一注册与查找容器，内部为 `ConcurrentHashMap<ConverterKey, Converter<?, ?>>`：

| 能力 | 签名 | 行为 |
| :--- | :--- | :--- |
| 空表 | `static empty()` | 全局共享的空单例；在其上 `register` 抛 `UnsupportedOperationException` |
| 注册 | `register(Converter)` | 覆盖式 `put`，同 key 后注册者胜出；返回 `this` 支持链式调用 |
| 批量注册 | `registerAll(List<Converter>)` | 逐个委托 `register`；参数为 null 抛 `NullPointerException` |
| 判空 | `isEmpty()` | 无任何条目时为 true |
| 查找 | `lookup(ConverterKey)` | 精确取表，未命中返回 null |

- 注册表本身可变：`new ConverterRegistry()` 创建后仍可继续 `register`，用于配置累积；只有 `empty()` 返回的单例只读。
- `register(null)` 抛 `NullPointerException`；`getKey()` 为 null 或类型字段为 null 时抛 `IllegalArgumentException`。
- 空表与“单次查找未命中”不同：前者 `isEmpty()` 为 true，后者只是 `lookup` 返回 null。

## 3. 查找规则

- **精确类型对**：仅 `(fromType, toType)` 完全相等才命中；不做 `Class.isAssignableFrom`、不追父类/接口、不做拆装箱兼容。
- **不按名称**：转换器无法绑定到某个字段或属性；同一类型对在整次复制内通用。
- **无全局兜底**：未注册即 `lookup` 返回 null，不回退到 `Object` 或通用转换器。
- **无链式转换**：不尝试 A→B→C 的组合推导。
- **不变量**：同一注册表实例在无并发注册时，`lookup(a, b)` 结果恒定；`ConcurrentHashMap` 支持并发注册与查找。

## 4. 执行位置与边界

- 转换只在复制执行期发生；配对阶段不调用 `convert`。
- 不带 Registry 的复制不执行转换；带 Registry 的复制在写入前逐属性组装 `ConverterKey` 并 `lookup`。
- 就地写路径：来源值为 null 时跳过转换；转换结果为 null 时跳过 setter。
- 重建路径：来源值为 null 时仍可进入转换，以支持 null → 默认值。
- 未命中转换器且类型不匹配时该属性不写入；未命中但类型严格匹配时直接写入。
- 转换器返回值的类型仍不兼容时，失败方式由复制执行路径决定。

## 5. 与缓存的关系

- 缓存键只含来源类与目标类；`Registry` 不入键。
- 复制计划按类型对缓存，与 `Registry` 无关：入口层把 `registry == null || isEmpty()` 归一为 null 走严格匹配，非空时同一份计划在执行期逐属性 `lookup`。
- 计划的配对内容与缓存生命周期见 [`ai-BeanCopier设计规范.md`](./ai-BeanCopier设计规范.md) §3.4。

## 6. 明确不做的事

- 不读取、不修改 Bean 字段；
- 不做链式转换；
- 不做按字段名的转换器规则；
- 不做隐式拆装箱或父子类兼容；
- 不替换 `null` 为其他值（除非转换器自身处理 `null`）；
- 不扩大作用域到 `isAssignableFrom`。

## 7. 演进

| 阶段 | 内容 | 状态 |
| :--- | :--- | :--- |
| 一 | `Converter` / `ConverterKey` / `ConverterRegistry` 与四个带 Registry 的复制入口 | 已完成 |
| 二 | 注册覆盖、空表单例、缓存隔离 | 已完成 |
| 三 | 链式转换、条件转换、按字段名规则 | 候选，需重新评估是否越出“显式类型对”边界 |
| 四 | 内置转换器集合 `ConverterRegistry.defaults()`，见 §10 | 已完成 |

## 8. 实现约定与 README 差异

| 项 | README | 当前实现 | 性质 |
| :--- | :--- | :--- | :--- |
| 同类型对重复注册 | 未声明 | 后注册者覆盖，不抛异常 | 实现约定 |
| `registerAll(null)` | 未声明 | 抛 `NullPointerException` | 实现约定 |
| `convert` 的 null 输入 | 未声明 | 框架不拦截，就地写路径直接跳过 | 实现约定 |
| 转换器异常 | 未声明 | 运行时异常原样传播 | 实现约定 |
| 未命中转换器 | 未声明 | 类型不匹配则跳过；严格匹配则直接写 | 实现约定 |
| 类型兼容范围 | 未声明 | 仅精确类型对，不做 `isAssignableFrom` | 实现约定 |

README 若补充对应条款，以 README 为准并同步本表。

## 9. 用例

Converter 没有独立用例文档，转换行为由 `../测试用例/BeanCopier测试用例.md` 间接覆盖；用例以 README 与本文件为预期来源。

## 10. 内置转换器集合

`ConverterRegistry.defaults()` 返回已注册内置转换器的新注册表，可继续链式 `register` 覆盖；未注册的类型对仍按 §3 严格匹配处理。

### 10.1 入口

只增加一个公开入口，不新增公开类型：

```java
public static ConverterRegistry defaults()
```

返回新实例，已注册 §10.2 全部转换器，可继续链式 `register` 覆盖（沿用同 key 后者覆盖的既有语义）。不返回共享单例：Registry 可变，共享会让一个场景的覆盖污染其他场景。

### 10.2 覆盖清单

只收无歧义、无格式参数的标准转换。

| 来源 → 目标 | 规则 |
| :--- | :--- |
| `String` → `Integer` / `Long` / `Short` / `Byte` / `Double` / `Float` / `BigDecimal` / `BigInteger` | `trim` 后按 JDK 解析规则；失败抛 `IllegalArgumentException` |
| `String` → `Boolean` | 忽略大小写与首尾空白匹配 `true` / `false`；其他值抛异常 |
| `String` → `Character` | 长度必须为 1，否则抛异常 |
| `String` → `LocalDate` / `LocalDateTime` / `LocalTime` / `Instant` / `Duration` | ISO-8601 解析；失败抛异常 |
| `String` → `UUID` | `UUID.fromString`；失败抛异常 |
| `Integer` / `Long` / `Short` / `Byte` / `BigDecimal` → `String` | `toString` |
| `Integer` / `Short` / `Byte` → `Long` / `Double` / `BigDecimal` | 无损拓宽 |

异常统一为 `IllegalArgumentException`，消息 `Cannot convert '<值>' to <目标类型>`，原始异常作为 cause。

不纳入：自定义日期格式（用 `Converter.of` 自带 `DateTimeFormatter`）、空串转 `null`、`Number` ↔ `Boolean`、窄化转换、`isAssignableFrom` 兼容。

不纳入枚举：`ConverterKey` 是精确类型对，默认集合在启动期无法预知调用方的枚举类；由调用方注册 `Converter.of(String.class, MyEnum.class, MyEnum::valueOf)`。

### 10.3 null 语义

`null` 输入直接返回 `null`：就地写路径本来就会跳过 converter，重建路径调用时也保持“不替换 `null`”的既有边界（§6）。空串不视为 `null`，按解析失败处理。

### 10.4 实现骨架

```java
private static final List<Converter<?, ?>> DEFAULT_CONVERTERS = List.of(
        Converter.of(String.class, Integer.class, ConverterRegistry::toInteger),
        Converter.of(String.class, Long.class, ConverterRegistry::toLong),
        Converter.of(String.class, Boolean.class, ConverterRegistry::toBoolean)
        // ……
);

/**
 * 创建已注册全部内置转换器的新注册表，可继续链式注册覆盖。
 *
 * @return 新的注册表实例
 */
public static ConverterRegistry defaults() {
    return new ConverterRegistry().registerAll(DEFAULT_CONVERTERS);
}

private static Integer toInteger(String from) {
    if (from == null) {
        return null;
    }
    try {
        return Integer.parseInt(from.trim());
    } catch (NumberFormatException e) {
        throw new IllegalArgumentException("Cannot convert '" + from + "' to Integer", e);
    }
}
```

### 10.5 使用示例

```java
ConverterRegistry registry = ConverterRegistry.defaults();
UserForm form = BeanCopier.copy(new RawSource("alice", "20"), UserForm.class, registry);

// 只替换需要定制的那一对，其余沿用默认
ConverterRegistry custom = ConverterRegistry.defaults()
        .register(Converter.of(String.class, Integer.class, s -> Integer.parseInt(s.replace(",", ""))));
```

### 10.6 用例规划

在 `../测试用例/BeanCopier测试用例.md` 的 Converter 段末尾顺延编号，至少覆盖：

- 数值类型解析成功与失败各一条，失败断言异常类型、消息前缀与 cause
- `Boolean` 的 `"TRUE"` / `" true "` 成功，`"yes"` 失败
- 枚举不在默认集合：默认跳过，注册 `Converter.of(String.class, MyEnum.class, MyEnum::valueOf)` 后生效
- 日期 / 时间 / `UUID` 成功与失败
- 重建路径 `null` 输入返回 `null`
- 覆盖某一类型对后其余默认规则不受影响
- 两个 `defaults()` 实例互不影响
