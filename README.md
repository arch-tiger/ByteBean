# ByteBean

[![Version](https://img.shields.io/badge/version-1.0.0-2ea44f.svg)]()
[![JDK](https://img.shields.io/badge/JDK-17%2B-orange.svg)]()
[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](./LICENSE)

ByteBean 是面向 JDK 17+ 的高性能 Java Bean 成员访问库：提供字段、方法、构造器的索引化调用入口，以及基于该入口的 Bean /
Record 复制能力。

仓库：[https://github.com/arch-tiger/ByteBean](https://github.com/arch-tiger/ByteBean)

## 特性

- **索引化调用**：`of(目标类)` 取得按类缓存的访问器，查询索引后按索引访问；索引可由调用方缓存复用。
- **字节码优先、句柄回退**：优先生成字节码实现，不可用时自动回退 VarHandle / MethodHandle，调用方 API 不变。
- **基础类型专用入口**：`getInt` / `setInt` / `invokeInt1` 等减少装箱，重载按参数类型精确匹配。
- **按类弱引用缓存**：条目无强引用后可回收，重建后成员集合、顺序、索引与行为一致。
- **Bean / Record 复制**：`BeanCopier` 支持创建、就地写入与克隆，`ConverterRegistry` 注册类型转换。
- **JPMS 模块化**：两个 jar 提供 `module-info`，只导出公开访问面。

## 性能

单次热点调用的实测成本（ns/op，越低越好；JDK 17+，单次同口径对照，不含批量遍历循环开销）：

```mermaid
xychart-beta
    title "方法调用：单次成本 (ns/op)"
    x-axis ["Direct", "ByteBean", "ReflectASM", "MethodHandle", "Reflection"]
    y-axis "ns/op" 0 --> 4
    bar [0.44, 0.92, 1.73, 2.33, 3.73]
```

| 路径                       |   method |    field | constructor |
|:---------------------------|---------:|---------:|------------:|
| Direct（编译期直调）       |     0.44 |     0.45 |        3.29 |
| **ByteBean（按索引调用）** | **0.92** | **0.90** |    **4.70** |
| ReflectASM                 |     1.73 |     1.72 |           — |
| MethodHandle / VarHandle   |     2.33 |     3.03 |        5.43 |
| Reflection                 |     3.73 |     2.81 |        6.20 |

ByteBean 是唯一进入亚纳秒级（<1 ns）的动态访问路径：method 域比 ReflectASM 快 47%、比反射快 75%；field 域同档领先。构造器域因对象分配本身占
3 ns，分派层优势被摊薄，但仍是动态路径中最快。完整数据与口径见 [
`docs/性能报告/1.0.0-JMH性能报告.md`](docs/性能报告/1.0.0-JMH性能报告.md)。

## 模块

| 模块              | 能力                                                                              |
|:------------------|:----------------------------------------------------------------------------------|
| `bytebean-core`   | 字段读写、方法调用、构造器实例化；索引查询与按索引访问                            |
| `bytebean-copier` | Bean / Record 复制（`BeanCopier`）；类型转换（`Converter` / `ConverterRegistry`） |

适用场景：ORM / 序列化的字段填充、DTO 与 VO 转换、规则引擎与报表按名取成员、框架层属性校验与审计。

## 安装

要求 JDK 17 或更高版本。

仅使用索引化访问：

```xml
<dependency>
    <groupId>io.github.arch-tiger</groupId>
    <artifactId>bytebean-core</artifactId>
    <version>1.0.0</version>
</dependency>
```

使用 Bean / Record 复制（已传递引入 `bytebean-core`）：

```xml
<dependency>
    <groupId>io.github.arch-tiger</groupId>
    <artifactId>bytebean-copier</artifactId>
    <version>1.0.0</version>
</dependency>
```

两个 jar 提供 `module-info`，模块名为 `io.github.archtiger.bytebean.core` 与 `io.github.archtiger.bytebean.copier`
。只导出公开访问面：core 为 `io.github.archtiger.bytebean.core` 与三个 `io.github.archtiger.bytebean.core.invoker.*`
包，copier 为 `io.github.archtiger.bytebean.copier`；其余包是内部实现，模块路径上编译期不可访问，类路径使用不受影响。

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

    public void add(int delta) {
        this.count += delta;
    }

    public int getCount() {
        return count;
    }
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

int count = methods.intInvoke0(countIndex, service);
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

### `bytebean-copier`

#### Bean / Record 复制

源类型、需要类型转换的源类型、Bean 目标与 Record 目标：

```java
record UserSource(String name, Integer age) {
}    // 源

record RawSource(String name, String age) {
}      // 待转换的源

record UserView(String name, Integer age) {
}      // Record 目标

class UserForm {                                  // Bean 目标，age 有默认值
    private String name;
    private Integer age = 18;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }
}
```

```java
import io.github.archtiger.bytebean.copier.BeanCopier;
import io.github.archtiger.bytebean.copier.Converter;
import io.github.archtiger.bytebean.copier.ConverterRegistry;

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

调用模型、缓存语义、字节码回退、基础类型专用入口、命名规则、内置转换器清单、成员访问范围、复制范围与异常契约的完整说明见 [
`docs/使用说明.md`](docs/使用说明.md)。

## 公共 API

核心访问器：

| 能力   | 工厂入口                            | 索引查询                                                                                                                                                                                                            | 执行入口                                                                                         |
|:-------|:------------------------------------|:--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:-------------------------------------------------------------------------------------------------|
| 字段   | `FieldAccessors.of(Class<?>)`       | `getterIndexOfName(String)` / `setterIndexOfName(String)` / `getterIndexOfNameAndType(String, Class<?>)` / `setterIndexOfNameAndType(String, Class<?>)` / `getterIndexOfField(Field)` / `setterIndexOfField(Field)` | `get` / `set` 及 `getInt` / `setInt` 等基础类型专用方法                                          |
| 方法   | `MethodAccessors.of(Class<?>)`      | `indexOfName(String)` / `indexOfNameAndParams(String, Class<?>...)` / `indexOfNameAndReturnType(String, Class<?>, Class<?>...)` / `indexOfMethod(Method)`                                                           | `invoke0` / `invoke1` / `invoke` 及 `intInvoke0` / `intInvoke` / `invokeInt1` 等基础类型专用方法 |
| 构造器 | `ConstructorAccessors.of(Class<?>)` | `indexOfParams(Class<?>...)` / `indexOfConstructor(Constructor<?>)`                                                                                                                                                 | `newInstance(int, Object...)` / `newInstance()`                                                  |

三个 `of()` 均返回 `Optional<...>`；空 Optional 表示目标类无可访问成员或基础 invoker 最终创建失败。

`Converter`、`ConverterRegistry`、`ConverterKey` 是类型转换的公开入口；`ConverterRegistry.defaults()`
返回已注册常用内置类型对的新注册表，可继续注册覆盖。内置类型对清单与命名规则的完整说明见 [
`docs/使用说明.md`](docs/使用说明.md)。

`FieldInvoker` / `MethodInvoker` / `ConstructorInvoker` 不是扩展点（不是 SPI），调用方应经 `FieldAccessors` /
`MethodAccessors` / `ConstructorAccessors` 使用。

复制入口：

| 入口                                              | 用途                                                                                   |
|:--------------------------------------------------|:---------------------------------------------------------------------------------------|
| `BeanCopier.copy(O, Class<T>)`                    | 创建目标实例并复制属性；Bean 目标调 public 无参构造器，Record 目标调 public 规范构造器 |
| `BeanCopier.clone(T)`                             | 按运行时类型克隆新实例；浅拷贝，Bean 走 public 无参构造器，Record 走 public 规范构造器 |
| `BeanCopier.copyInto(O, T)`                       | 就地写入已有 Bean 实例并返回该实例                                                     |
| `BeanCopier.copy(O, Class<T>, ConverterRegistry)` | 创建实例，按注册表执行类型转换                                                         |
| `BeanCopier.copyInto(O, T, ConverterRegistry)`    | 就地写入，按注册表执行类型转换                                                         |

## 文档

| 文档                                                                       | 内容                                                                       |
|:---------------------------------------------------------------------------|:---------------------------------------------------------------------------|
| [`docs/使用说明.md`](docs/使用说明.md)                                     | 调用模型、缓存语义、命名规则、内置转换器清单、访问范围与异常契约的展开说明 |
| [`docs/文档索引.md`](docs/文档索引.md)                                     | 文档地图与代码文件明细                                                     |
| [`docs/core/规范/core设计规范.md`](docs/core/规范/core设计规范.md)         | core 三域执行规范与决策取舍                                                |
| [`docs/copier/规范/copier设计规范.md`](docs/copier/规范/copier设计规范.md) | 复制与转换的执行规范与决策取舍                                             |
| [`docs/core/算法/访问器字节码算法.md`](docs/core/算法/访问器字节码算法.md) | 三域字节码生成、分片路由与体积代价                                         |
| [`docs/性能报告/1.0.0-JMH性能报告.md`](docs/性能报告/1.0.0-JMH性能报告.md) | 1.0.0 版本全部 JMH 实测记录                                                |
| [`docs/CHANGELOG.md`](docs/CHANGELOG.md)                                   | 工程、设计与文档体系变更登记                                               |

## License

本项目使用 [Apache License 2.0](./LICENSE)。
