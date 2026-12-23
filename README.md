# ByteBean

[![Version](https://img.shields.io/badge/version-0.7.0-2ea44f.svg)]()
[![JDK](https://img.shields.io/badge/JDK-17%2B-orange.svg)]()
[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](./LICENSE)

ByteBean 是面向 JDK 17+ 的高性能 Java Bean 成员访问库：提供字段、方法、构造器的索引化调用入口，以及基于该入口的 Bean / Record 复制能力。

仓库：[https://github.com/arch-tiger/ByteBean](https://github.com/arch-tiger/ByteBean)

## 特性

- **索引化调用**：`of(目标类)` 取得按类缓存的访问器，查询索引后按索引访问；索引可由调用方缓存复用。
- **字节码优先、句柄回退**：优先生成字节码实现，不可用时自动回退 VarHandle / MethodHandle，调用方 API 不变。
- **基础类型专用入口**：`getInt` / `setInt` / `invokeInt1` 等减少装箱，重载按参数类型精确匹配。
- **按类弱引用缓存**：条目无强引用后可回收，重建后成员集合、顺序、索引与行为一致。
- **Bean / Record 复制**：`BeanCopier` 支持创建、就地写入与克隆，`ConverterRegistry` 注册类型转换。
- **JPMS 模块化**：两个 jar 提供 `module-info`，只导出公开访问面。

## 模块

| 模块 | 能力 |
| :--- | :--- |
| `bytebean-core` | 字段读写、方法调用、构造器实例化；索引查询与按索引访问 |
| `bytebean-extensions` | Bean / Record 复制（`BeanCopier`）；类型转换（`Converter` / `ConverterRegistry`） |

适用场景：ORM / 序列化的字段填充、DTO 与 VO 转换、规则引擎与报表按名取成员、框架层属性校验与审计。

## 安装

要求 JDK 17 或更高版本。

仅使用索引化访问：

```xml
<dependency>
    <groupId>io.github.arch-tiger</groupId>
    <artifactId>bytebean-core</artifactId>
    <version>0.7.0</version>
</dependency>
```

使用 Bean / Record 复制（已传递引入 `bytebean-core`）：

```xml
<dependency>
    <groupId>io.github.arch-tiger</groupId>
    <artifactId>bytebean-extensions</artifactId>
    <version>0.7.0</version>
</dependency>
```

两个 jar 提供 `module-info`，模块名为 `io.github.archtiger.bytebean.core` 与 `io.github.archtiger.bytebean.extensions`（内部依赖 `io.github.archtiger.bytebean.shaded.caffeine`）。只导出公开访问面：core 为 `io.github.archtiger.bytebean.core` 与三个 `io.github.archtiger.bytebean.core.invoker.*` 包，extensions 为 `io.github.archtiger.bytebean.extensions.copier`；其余包是内部实现，模块路径上编译期不可访问，类路径使用不受影响。

## 快速上手

### `bytebean-core`

示例共用三个类型：

```java
class User {
    public int age;
    public String name;
    private String email;
}

class UserService {
    private int count;

    public void add(int delta) { this.count += delta; }
    public int getCount() { return count; }
}

class Point {
    public final int x;
    public final int y;

    public Point(int x, int y) {
        this.x = x;
        this.y = y;
    }
}
```

三个域的用法是同一个套路：`of()` 取访问器，查询索引，再按索引访问。访问器按类缓存，索引可以由调用方缓存复用。

#### 字段读写

```java
import io.github.archtiger.bytebean.core.FieldAccessors;

FieldAccessors fields = FieldAccessors.of(User.class).orElseThrow();

int ageIndex = fields.getterIndexOfName("age");
int nameIndex = fields.setterIndexOfName("name");
int emailIndex = fields.setterIndexOfName("email");

User user = new User();
fields.setInt(ageIndex, user, 18);
fields.set(nameIndex, user, "Alice");
fields.set(emailIndex, user, "a@b.com");

int age = fields.getInt(ageIndex, user);
String name = (String) fields.get(nameIndex, user);
// age = 18，name = "Alice"
```

#### 方法调用

```java
import io.github.archtiger.bytebean.core.MethodAccessors;

MethodAccessors methods = MethodAccessors.of(UserService.class).orElseThrow();

int addIndex = methods.indexOfNameAndParams("add", int.class);
int countIndex = methods.indexOfNameAndParams("getCount");

UserService service = new UserService();
methods.invokeInt1(addIndex, service, 5);
int count = methods.intInvoke(countIndex, service);
// count = 5
```

#### 构造器调用

```java
import io.github.archtiger.bytebean.core.ConstructorAccessors;

ConstructorAccessors constructors = ConstructorAccessors.of(Point.class).orElseThrow();

int ctorIndex = constructors.indexOfParams(int.class, int.class);
Point point = (Point) constructors.newInstance(ctorIndex, 1, 2);
// point.x = 1，point.y = 2
```

### `bytebean-extensions`

#### Bean / Record 复制

源类型、需要类型转换的源类型、Bean 目标与 Record 目标：

```java
record UserSource(String name, Integer age) {}    // 源
record RawSource(String name, String age) {}      // 待转换的源
record UserView(String name, Integer age) {}      // Record 目标

class UserForm {                                  // Bean 目标，age 有默认值
    private String name;
    private Integer age = 18;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
}
```

```java
import io.github.archtiger.bytebean.extensions.copier.BeanCopier;
import io.github.archtiger.bytebean.extensions.copier.Converter;
import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;

// 新建目标实例并复制属性
UserForm created = BeanCopier.copy(new UserSource("alice", 20), UserForm.class);

// 就地写入已有实例，返回同一引用；源属性为 null 时保留目标原值
UserForm target = new UserForm();
UserForm same = BeanCopier.copyInto(new UserSource("alice", null), target);
// same == target，target.name = "alice"，target.age 保持默认值 18

// Record 目标按规范构造器重建
UserView view = BeanCopier.copy(new UserSource("alice", 20), UserView.class);

// 内置转换器覆盖常用类型，先拿默认集合，再按需覆盖
UserForm autoConverted = BeanCopier.copy(new RawSource("alice", "20"), UserForm.class, ConverterRegistry.defaults());

// 注册类型转换后复制：String → Integer
ConverterRegistry registry = new ConverterRegistry()
        .register(Converter.of(String.class, Integer.class, Integer::parseInt));
UserForm converted = BeanCopier.copy(new RawSource("alice", "20"), UserForm.class, registry);
// converted.age = 20

// 同一注册表也可用于就地写入
BeanCopier.copyInto(new RawSource("alice", "20"), target, registry);
```

## 调用模型与缓存

**调用模型**：`of(目标类)` 取得按类缓存的 `Optional<访问器>`，查询索引后按索引访问。索引可由调用方缓存复用；`Optional` 为空表示创建失败或目标类无可访问成员。继承链成员的路由由聚合访问器负责，基础 invoker 只处理声明类自身成员。

**性能与回退**：
- 字段读写与方法调用提供基础类型专用入口，减少装箱；重载按参数类型精确匹配。
- 无参创建 `newInstance()` 不经索引分派与参数数组组装，直接调用无参构造器；不存在无参构造器时抛 `IllegalArgumentException`。
- 字节码路径不可用时自动回退到等价 handle 实现（字段为 VarHandle，方法 / 构造器为 MethodHandle），调用方 API 不变。

**缓存**：访问器按目标类弱引用缓存，条目无强引用后可回收，重建后成员集合、顺序、索引与行为一致，仅对象身份不保证。热点 DTO 建议由上层按应用生命周期做有界强引用缓存；底层不保证跨调用长期命中，也不向调用方传递第三方缓存依赖。

## 公共 API

核心访问器：

| 能力 | 工厂入口 | 索引查询 | 执行入口 |
| :--- | :--- | :--- | :--- |
| 字段 | `FieldAccessors.of(Class<?>)` | `getterIndexOfName(String)` / `setterIndexOfName(String)` / `getterIndexOfNameAndType(String, Class<?>)` / `setterIndexOfNameAndType(String, Class<?>)` / `getterIndexOfField(Field)` / `setterIndexOfField(Field)` | `get` / `set` 及 `getInt` / `setInt` 等基础类型专用方法 |
| 方法 | `MethodAccessors.of(Class<?>)` | `indexOfName(String)` / `indexOfNameAndParams(String, Class<?>...)` / `indexOfNameAndReturnType(String, Class<?>, Class<?>...)` / `indexOfMethod(Method)` | `invoke` / `invoke1`…`invoke5` 及 `intInvoke` / `invokeInt1` 等基础类型专用方法 |
| 构造器 | `ConstructorAccessors.of(Class<?>)` | `indexOfParams(Class<?>...)` / `indexOfConstructor(Constructor<?>)` | `newInstance(int, Object...)` / `newInstance()` |

三个 `of()` 均返回 `Optional<...>`：空 Optional 表示目标类无可访问成员或基础 invoker 最终创建失败；取值与取空时的失败形态由调用方决定（`orElseThrow(...)` 自定义异常，`orElse(...)` 给默认值）。

`Converter`、`ConverterRegistry`、`ConverterKey` 是类型转换的公开入口；`ConverterRegistry.defaults()` 返回已注册 31 个内置类型对的新注册表，可继续注册覆盖：

- `String` → `Integer` / `Long` / `Short` / `Byte` / `Double` / `Float` / `BigDecimal` / `BigInteger` / `Boolean` / `Character` / `LocalDate` / `LocalDateTime` / `LocalTime` / `Instant` / `Duration` / `UUID`；
- `Integer` / `Long` / `Short` / `Byte` / `BigDecimal` → `String`（`Float` / `Double` / `BigInteger` → `String` 不在默认集合，未注册时按类型不匹配跳过）；
- 无损拓宽：`Integer` / `Short` / `Byte` → `Long` / `Double` / `BigDecimal`，以及 `Long` → `BigDecimal`。

以上之外的类型对不在默认集合，需自行注册；复制计划的查表入口为包内实现，不对外暴露。

### 索引查询方法命名规则

索引查询方法名统一为 `<方向>indexOf<维度>`，域由所在类承担，不入方法名：

| 组成 | 取值 |
| :--- | :--- |
| 方向 | 仅字段域：`getter` / `setter`；方法域与构造器域无此维度 |
| 维度 | `Name` / `NameAndType` / `NameAndParams` / `NameAndReturnType` / `Params` / `Field` / `Method` / `Constructor` |

- 维度必填，同一方法名不得靠重载区分维度。
- 方法域与构造器域的查询默认含参数类型维度；`NameAndReturnType` 表示在「名 + 参数类型」上追加返回类型约束。
- 方法域另有仅名称维度的 `indexOfName`（不约束参数与返回类型），重载精确匹配仍用 `indexOfNameAndParams`。
- 反射对象入口的维度词取域名词：`Field` / `Method` / `Constructor`。
- 维度叠加不超过两个；超过时不再入名，改用反射对象入口或结构化查询参数。
- `FieldInvoker` / `MethodInvoker` / `ConstructorInvoker` 是面向调用方的公开接口，以 `sealed` 声明且仅 permits 对应聚合层，不是扩展点（不是 SPI）；机制层实现使用独立接口，两组接口不互相继承。接口新增入口可能以 `default` 方法提供，调用方应经 `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors` 使用。

复制入口：

| 入口 | 用途 |
| :--- | :--- |
| `BeanCopier.copy(O, Class<T>)` | 创建目标实例并复制属性；Bean 目标调 public 无参构造器，Record 目标调 public 规范构造器 |
| `BeanCopier.clone(T)` | 按运行时类型克隆新实例；浅拷贝，Bean 走 public 无参构造器，Record 走 public 规范构造器 |
| `BeanCopier.copyInto(O, T)` | 就地写入已有 Bean 实例并返回该实例 |
| `BeanCopier.copy(O, Class<T>, ConverterRegistry)` | 创建实例，按注册表执行类型转换 |
| `BeanCopier.copyInto(O, T, ConverterRegistry)` | 就地写入，按注册表执行类型转换 |
| `BeanCopier.clearCaches()` | 清空计划缓存；供容器卸载或热部署时释放对 DTO Class 的强引用 |

## 成员访问范围

- core 只负责访问实例成员，具体过滤由上层库自行决定。
- 统一规则：除 `static` 成员外，凡是可以通过反射对象取得的实例成员均可访问。
- 成员视图口径与 Hutool `ReflectUtil` 一致：字段全量保留（父子同名不去重）、方法按「返回类型 + 方法名 + 参数类型」去重且子类优先、构造器取目标类自身声明的全部；core 在此之上再排除 `static` 成员、`Object` / `Record` 声明的方法与不可构造类型。
- `Object` / `Record` 声明的方法不进入 core 索引。
- 可访问范围由运行时模块开放度决定：能取得私有访问权时全部实例成员可访问；否则只访问 public 成员（类型及其外层类为 public，且所在包已导出），其余成员不进入索引；目标类整体不可访问（隐藏类、包私有类所在包未导出等）时 `of()` 返回空 `Optional`。可访问范围因此随 `--add-opens` 等运行参数变化。
- 单个声明类无法建立访问入口时只跳过该声明类的成员，其余成员照常可用且索引保持连续；全部成员都不可用时才返回空 `Optional`。
- 该规则覆盖 synthetic 字段、synthetic 方法、bridge 方法、synthetic 构造器与非 `static` 内部类构造器。
- 非 `static` 内部类构造器调用时要多传一个外部类实例。
- 子类自行覆写的 `Object` / `Record` 同名方法按普通实例方法处理。
- 构造器不继承，父类构造器不进入索引。
- 索引按类结构排序：子类声明在前，父类声明在后；同一声明类内可写字段在前、`final` 字段在后，各自按字段类型分组（`byte`、`short`、`int`、`long`、`float`、`double`、`boolean`、`char`、引用类型），组内按反射原始视图顺序排列（同一 JVM 进程内重建一致，字段实际与源码声明顺序一致）。
- 解析规模有上限：继承链深度超过 128 层或单域成员数超过 10000 时拒绝解析（`IllegalArgumentException`），避免不受信类型放大内存与解析开销；正常 Bean 不会触达。
- 调用模型见「调用模型与缓存」。

### 字段访问范围

| 字段归属 | 字段权限 | 可读 | 可写 |
| :------- | :------- | :--- | :--- |
| **当前类** |  |  |  |
| └ | `public` | ✅ | ✅ |
| └ | `protected` | ✅ | ✅ |
| └ | 包私有（`default`） | ✅ | ✅ |
| └ | `private` | ✅ | ✅ |
| **父类** |  |  |  |
| └ | `public` | ✅ | ✅ |
| └ | `protected` | ✅ | ✅ |
| └ | 包私有（`default`） | ✅ | ✅ |
| └ | `private` | ✅ | ✅ |
| └ | 与子类同名的父类字段（不构成覆盖，两份都保留） | ✅ | ✅ |
| **修饰符** |  |  |  |
| └ | `final` | ✅ | ❌ |
| └ | `transient` | ✅ | ✅ |
| └ | `static` | ❌ | ❌ |
| └ | synthetic（编译器合成） | ✅ | ✅ |

### 方法访问范围

| 方法归属 | 方法权限 | 可索引 | 可调用 |
| :------- | :------- | :----- | :----- |
| **当前类** |  |  |  |
| └ | `public` 实例方法 | ✅ | ✅ |
| └ | `protected` 实例方法 | ✅ | ✅ |
| └ | 包私有（`default`）实例方法 | ✅ | ✅ |
| └ | `private` 实例方法 | ✅ | ✅ |
| **父类** |  |  |  |
| └ | `public` 实例方法 | ✅ | ✅ |
| └ | `protected` 实例方法 | ✅ | ✅ |
| └ | 包私有（`default`）实例方法 | ✅ | ✅ |
| └ | `private` 实例方法 | ✅ | ✅ |
| **不入索引** |  |  |  |
| └ | 与子类返回类型、方法名、参数类型完全相同的父类方法 | ❌ | ❌ |
| └ | `static` 方法 | ❌ | ❌ |
| └ | `Object` 声明的方法 | ❌ | ❌ |
| └ | `Record` 声明的方法 | ❌ | ❌ |
| **放开** |  |  |  |
| └ | synthetic（编译器合成）方法 | ✅ | ✅ |
| └ | 桥接（bridge）方法 | ✅ | ✅ |

方法索引按签名去重、子类优先：父类方法的返回类型、方法名、参数类型与子类方法完全相同时，只保留子类声明。虚分派下两者的调用结果相同，父类那份只会得到行为重复的槽位。需要按父类签名调用时，使用父类自己的访问器，对子类实例调用同样分派到子类实现。

`Object` / `Record` 声明的方法按规则不进入索引：它们随类型继承重复出现在每个 Bean 上、无业务语义，排除属于契约选择，与模块开放度或 `--add-opens` 等运行参数无关。

### 构造器访问范围

| 构造器归属 | 构造器权限 | 可索引 | 可创建 |
| :--------- | :--------- | :----- | :----- |
| **当前类** |  |  |  |
| └ | `public` | ✅ | ✅ |
| └ | `protected` | ✅ | ✅ |
| └ | 包私有（`default`） | ✅ | ✅ |
| └ | `private` | ✅ | ✅ |
| **不入索引** |  |  |  |
| └ | 接口构造器 | ❌ | ❌ |
| └ | abstract 类构造器 | ❌ | ❌ |
| └ | enum 类构造器 | ❌ | ❌ |
| **父类** |  |  |  |
| └ | 任意权限 | ❌ | ❌ |
| **放开** |  |  |  |
| └ | synthetic（编译器合成）构造器 | ✅ | ✅ |
| └ | 内部类（非 `static`）的构造器：调用时要多传一个外部类实例 | ✅ | ✅ |

接口 / abstract 类 / enum 类在 `of()` 阶段抛 `IllegalArgumentException`，消息按目标类的实际形态给出对应类型说明；父类构造器不继承。

## BeanCopier 复制范围

本节说明哪些成员会进入复制：Bean 按 JavaBean 的 getter / setter 视图配对，Record 按分量视图配对；配对成功且类型匹配的成员才复制，复制是浅拷贝。

| 成员归属 | 成员形态 | 权限 | 可复制 |
| :------- | :------- | :--- | :----- |
| **Bean 来源（取值）** |  |  |  |
| └ 当前类 / 父类 | `getXxx`（无参）、`isXxx`（无参且返回 `boolean` / `Boolean`） | `public` | ✅ |
| └ 当前类 / 父类 | `getXxx` / `isXxx` | `protected` | ❌ |
| └ 当前类 / 父类 | `getXxx` / `isXxx` | 包私有（`default`） | ❌ |
| └ 当前类 / 父类 | `getXxx` / `isXxx` | `private` | ❌ |
| └ 当前类 / 父类 | `getXxx` / `isXxx` | `static` | ❌ |
| └ | `Object` 声明的方法 | — | ❌ |
| └ | 无 getter 的字段（含 `public` 字段） | — | ❌ |
| └ | synthetic（编译器合成）方法、桥接（bridge）方法 | — | ❌ |
| **Bean 目标（写入）** |  |  |  |
| └ 当前类 / 父类 | `setXxx`（恰好一参） | `public` | ✅ |
| └ 当前类 / 父类 | `setXxx` | `protected` | ❌ |
| └ 当前类 / 父类 | `setXxx` | 包私有（`default`） | ❌ |
| └ 当前类 / 父类 | `setXxx` | `private` | ❌ |
| └ 当前类 / 父类 | `setXxx` | `static` | ❌ |
| └ | 无 setter 的属性（`final` 字段、只读属性） | — | ❌ |
| **Record 来源（取值）** |  |  |  |
| └ | 分量同名无参访问器 | `public` | ✅ |
| **Record 目标（写入）** |  |  |  |
| └ | 规范构造器（按分量类型序列） | `public` | ✅（仅 `copy`） |
| └ | 就地写入 `copyInto` | — | ❌ |
| **配对过滤** |  |  |  |
| └ | 名称归一后不匹配；同名 `isXxx` 与 `getXxx` 并存时 `getXxx` 被遮蔽 | — | ❌ |
| └ | 类型不完全相等且无匹配 `Converter` | — | ❌ |

## 异常契约

索引查询与成员访问入口的异常行为统一如下。消息中的 `<...>` 为运行时拼接值；消息列为 `—` 表示该异常由 JVM 抛出，不保证消息内容。

| 访问入口 | 触发条件 | 结果 | 消息 |
| :------- | :------- | :--- | :--- |
| **字段** |  |  |  |
| 索引查询 | 字段名、字段类型或反射字段对象为 `null` | 抛 `NullPointerException` | `fieldName must not be null`／`fieldType must not be null`／`field must not be null` |
| 索引查询 | 未匹配，或 `NameAndType` 入口字段类型不符 | 返回 `-1` | — |
| 索引查询 | `final` 字段用 setter 维度入口 | 返回 `-1`；getter 维度入口仍返回有效索引 | — |
| 调用 | 索引越界、写入不可写字段（`final`）、基本类型特化入口类型不符 | 抛 `IllegalArgumentException` | `Invalid field index: <index>` |
| 调用 | 通用入口写入与字段类型不兼容的值 | 抛 `ClassCastException` | — |
| 调用 | 通用入口向基本类型字段写入 `null` | 抛 `NullPointerException` | — |
| **方法** |  |  |  |
| 索引查询 | 入参为 `null`（方法名、参数类型数组、返回类型或反射方法对象） | 抛 `NullPointerException` | `methodName must not be null`／`paramTypes must not be null`／`returnType must not be null`／`method must not be null` |
| 索引查询 | 未命中，或 `NameAndReturnType` 入口返回类型不符 | 返回 `-1` | — |
| 调用 | 索引越界 | 抛 `IllegalArgumentException` | `Invalid method index: <index>` |
| 调用（基本类型返回值特化入口） | 返回类型不符 | 抛 `IllegalArgumentException` | 字节码 `Invalid method index: <index>`；MethodHandle `Method return type at index <index> is <声明类型>, expected <期望类型>`；值不符时为 `Method result at index <index> is not <期望类型>` |
| 调用 | 参数类型不符 | 抛 `ClassCastException` | —；基本类型首参特化入口字节码为 `Invalid method index: <index>` |
| 调用 | 实参个数与目标方法参数个数不符 | 不保证统一：两条路径均快速失败（字节码路径少传抛 `ArrayIndexOutOfBoundsException`，句柄路径抛 `IllegalArgumentException`），多传可能被忽略 | — |
| **构造器** |  |  |  |
| 索引查询 | 入参为 `null`（参数类型数组或反射构造器） | 抛 `NullPointerException` | `paramTypes must not be null`／`constructor must not be null` |
| 索引查询 | 未命中 | 返回 `-1` | — |
| 调用 | 索引越界 | 抛 `IllegalArgumentException` | `Invalid constructor index: <index>` |
| 调用（`newInstance()`） | 目标类不存在无参构造器 | 抛 `IllegalArgumentException` | `No no-arg constructor: <目标类全限定名>` |
| 调用 | 参数数量不符 | 抛 `IllegalArgumentException`；无参构造器不校验数量，多传参数被忽略 | `wrong number of arguments: <实际个数> expected: <期望个数>` |
| 调用 | 参数数组为 `null` 且构造器有参 | 抛 `NullPointerException`；无参构造器不读取参数数组，传 `null` 仍成功 | — |
| 调用 | 引用类型不兼容 | 抛 `ClassCastException` | — |
| **通用** |  |  |  |
| 调用 | 实例为 `null` | 抛 `NullPointerException` | — |
| 调用 | 基本类型参数为 `null` | 抛 `NullPointerException` | — |
| 调用 | 目标方法 / 构造器自身抛出异常（运行时异常、`Error`、受检异常） | 两条实现路径均原样透出；ByteBean 不做包装或转换 | 原异常消息 |
| 构建 `of()`（构造器域） | 目标类为接口、abstract 类或 enum 类 | 抛 `IllegalArgumentException` | `ByteBean constructor resolver does not support target class: <全限定名>` 后接类型说明：接口为 `interface has no usable constructor`、abstract 类为 `abstract class has no usable constructor`、enum 类为 `enum instantiation is forbidden by JVM` |
| 构建 `of()` | 继承链深度或单域成员数超过解析上限 | 抛 `IllegalArgumentException` | `ByteBean resolver limit exceeded: <全限定名> (hierarchy depth exceeds 128)` 或 `(member count <实际个数> exceeds 10000)` |
| 构建 `of()` | 目标类无可访问成员，或基础 invoker 最终创建失败 | 无私有访问权但目标类可公开访问时，先生成只访问 public 成员的字节码，生成或定义失败再回退到 `publicLookup` 建句柄（字段为 VarHandle，方法 / 构造器为 MethodHandle）；有私有访问权时优先可访问全部实例成员的字节码，失败回退 handle。最终创建失败时 `of()` 返回空 `Optional`（`Optional.empty()`） | — |
| 构建 `of()`（三域通用） | 目标类为 `null`、基本类型、`void` 或数组 | `null` 抛 `NullPointerException`；基本类型、`void` 与数组抛 `IllegalArgumentException` | `targetClass must not be null`；`ByteBean does not support target class: <目标类型名> (primitive, void or array type has no instance members)` |

**一致性的边界**：两条实现路径的机制不同，错误形态无法完全一致，因此只承诺两类：

- **数据安全**：索引只路由到目标成员，越界必被拒绝，不出现“成功返回但结果错误”的静默失败；
- **核心校验**：索引越界、实例为 `null`、参数类型不符、同一索引指向同一成员，两条路径结果一致。

其余场景（实参个数不符、参数数组为 `null`、机制自身链接失败）由各实现自处，只保证快速失败、无副作用、不泄漏实现细节，不为此给正常调用路径增加判断。

## 文档

| 文档 | 内容 |
| :--- | :--- |
| [`docs/文档索引.md`](docs/文档索引.md) | 文档地图与代码文件明细 |
| [`docs/core/规范/core设计规范.md`](docs/core/规范/core设计规范.md) | core 三域执行规范与决策取舍 |
| [`docs/extensions/规范/extensions设计规范.md`](docs/extensions/规范/extensions设计规范.md) | 复制与转换的执行规范与决策取舍 |
| [`docs/core/算法/访问器字节码算法.md`](docs/core/算法/访问器字节码算法.md) | 三域字节码生成、分片路由与体积代价 |
| [`docs/性能报告/0.7.0-JMH性能报告.md`](docs/性能报告/0.7.0-JMH性能报告.md) | 0.7.0 版本全部 JMH 实测记录 |
| [`docs/CHANGELOG.md`](docs/CHANGELOG.md) | 工程、设计与文档体系变更登记 |

## License

本项目使用 [Apache License 2.0](./LICENSE)。
