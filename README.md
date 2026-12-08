# ByteBean

ByteBean 是面向 JDK 17+ 的 Java Bean 成员访问库，提供字段、方法、构造器的索引化调用入口，以及基于该入口的 Bean / Record 复制能力。

仓库：[https://github.com/arch-tiger/ByteBean](https://github.com/arch-tiger/ByteBean)

## 模块与能力

| 模块 | 公开能力 |
| :--- | :--- |
| `bytebean-core` | `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors`：索引查询、字段读写、方法调用、实例化 |
| `bytebean-extensions` | `BeanCopier`、`Converter`、`ConverterRegistry`：Bean / Record 属性复制与类型转换；依赖 `bytebean-core` |

核心访问器遵循统一调用模型：`of(目标类)` 取得按类缓存的 `Holder<访问器>` → `holder.value()` 取访问器 → 查询索引 → 按索引访问。索引可由调用方缓存复用；`Holder` 为空表示目标类无可访问成员。

设计要点：

- 覆盖当前类及继承链上的实例成员，不受 `private` / 包私有可见性限制；重载按参数类型精确匹配。
- 为字段读写与方法调用提供基础类型专用方法，减少装箱。
- 字节码路径不可用时自动切换到等价实现，调用方 API 不变。
- 访问器按目标类弱引用缓存；内部依赖已封装，不向调用方传递第三方缓存依赖。

适用场景：

- ORM / 序列化框架：结果集与对象之间的字段填充。
- 对象转换：DTO / VO / Entity 之间的属性复制。
- 规则引擎 / 报表导出：按名称解析成员后缓存索引，避免重复查找。
- 通用框架层：属性校验、字段审计、缓存键生成等需要统一访问对象成员的场景。

## 依赖

要求 JDK 17 或更高版本。

仅使用索引化访问：

```xml
<dependency>
    <groupId>io.github.arch-tiger</groupId>
    <artifactId>bytebean-core</artifactId>
    <version>0.4.0</version>
</dependency>
```

使用 Bean / Record 复制（已传递引入 `bytebean-core`）：

```xml
<dependency>
    <groupId>io.github.arch-tiger</groupId>
    <artifactId>bytebean-extensions</artifactId>
    <version>0.4.0</version>
</dependency>
```

## 公共 API

核心访问器：

| 能力 | 工厂入口 | 索引查询 | 执行入口 |
| :--- | :--- | :--- | :--- |
| 字段 | `FieldAccessors.of(Class<?>)` | `getFieldGetterIndex(String)` / `getFieldSetterIndex(String)` | `get` / `set` 及 `getInt` / `setInt` 等基础类型专用方法 |
| 方法 | `MethodAccessors.of(Class<?>)` | `getMethodIndex(String, Class<?>...)` / `getMethodIndex(Method)` | `invoke` / `invoke1`…`invoke5` 及 `intInvoke` / `invokeInt1` 等基础类型专用方法 |
| 构造器 | `ConstructorAccessors.of(Class<?>)` | `getConstructorIndex(Class<?>...)` / `getConstructorIndex(Constructor<?>)` | `newInstance(int, Object...)` / `newInstance()` |

复制入口：

| 入口 | 用途 |
| :--- | :--- |
| `BeanCopier.copy(O, Class<T>)` | 创建目标实例并复制属性；Bean 目标调无参构造器，Record 目标调规范构造器 |
| `BeanCopier.copyInto(O, T)` | 就地写入已有 Bean 实例并返回该实例 |
| `BeanCopier.copy(O, Class<T>, ConverterRegistry)` | 创建实例，按注册表执行类型转换 |
| `BeanCopier.copyInto(O, T, ConverterRegistry)` | 就地写入，按注册表执行类型转换 |

## 快速上手

以下示例共用这些类型：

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

### 字段访问

```java
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.support.model.Holder;

Holder<FieldAccessors> holder = FieldAccessors.of(User.class);
FieldAccessors fields = holder.value();

int ageIndex = fields.getFieldGetterIndex("age");
int nameIndex = fields.getFieldSetterIndex("name");
int emailIndex = fields.getFieldSetterIndex("email");

User user = new User();
fields.setInt(ageIndex, user, 18);
fields.set(nameIndex, user, "Alice");
fields.set(emailIndex, user, "a@b.com");

int age = fields.getInt(ageIndex, user);
String name = (String) fields.get(nameIndex, user);
```

### 方法调用

```java
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.support.model.Holder;

Holder<MethodAccessors> holder = MethodAccessors.of(UserService.class);
MethodAccessors methods = holder.value();

int addIndex = methods.getMethodIndex("add", int.class);
int getIndex = methods.getMethodIndex("getCount");

UserService service = new UserService();
methods.invokeInt1(addIndex, service, 5);
int count = methods.intInvoke(getIndex, service);
```

### 构造器调用

```java
import io.github.archtiger.bytebean.core.ConstructorAccessors;
import io.github.archtiger.bytebean.core.support.model.Holder;

Holder<ConstructorAccessors> holder = ConstructorAccessors.of(Point.class);
ConstructorAccessors constructors = holder.value();

int ctorIndex = constructors.getConstructorIndex(int.class, int.class);
Point point = (Point) constructors.newInstance(ctorIndex, 1, 2);
```

### Bean / Record 复制

```java
import io.github.archtiger.bytebean.extensions.copier.BeanCopier;
import io.github.archtiger.bytebean.extensions.copier.Converter;
import io.github.archtiger.bytebean.extensions.copier.ConverterRegistry;

record UserSource(String name, Integer age) {}
record RawSource(String name, String age) {}
record UserView(String name, Integer age) {}

class UserForm {
    private String name;
    private Integer age = 18;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
}

// 创建实例并复制属性
UserForm created = BeanCopier.copy(new UserSource("alice", 20), UserForm.class);

// 就地写入已有实例，返回同一引用
UserForm target = new UserForm();
target.setName("old");
UserForm same = BeanCopier.copyInto(new UserSource("alice", null), target);
// same == target；name = "alice"，age 保持 18

// Record 目标按规范构造器重建
UserView view = BeanCopier.copy(new UserSource("alice", 20), UserView.class);

// 按注册表执行类型转换
ConverterRegistry registry = new ConverterRegistry()
        .register(Converter.of(String.class, Integer.class, Integer::parseInt));
UserForm converted = BeanCopier.copy(new RawSource("alice", "20"), UserForm.class, registry);
UserForm sameConverted = BeanCopier.copyInto(new RawSource("alice", "20"), target, registry);
```

## ByteBean 成员访问范围说明

本节是字段、方法、构造器准入、索引查询与访问行为的唯一说明；其他文档只引用本文件，不复述或改写。

### 字段访问范围

可访问当前类和父类的全部实例字段；`static`、`synthetic` 不参与，`final` 只读；父子同名字段**当前类优先、替换父类定义**。按字段名查询索引时，字段名为 `null` 抛 `NullPointerException`，未匹配返回 `-1`。

| 字段归属 | 字段权限 | 可读 | 可写 | 说明 |
| :------- | :------- | :--- | :--- | :--- |
| **当前类** |  |  |  |  |
| └ | `public` | ✅ | ✅ | 直接可访问 |
| └ | `protected` | ✅ | ✅ | 直接可访问 |
| └ | 包私有（`default`） | ✅ | ✅ | 直接可访问 |
| └ | `private` | ✅ | ✅ | 无需公开即可访问 |
| **父类** |  |  |  |  |
| └ | `public` | ✅ | ✅ | 随继承获得，可访问 |
| └ | `protected` | ✅ | ✅ | 随继承获得，可访问 |
| └ | 包私有（`default`） | ✅ | ✅ | 随继承获得，可访问 |
| └ | `private` | ✅ | ✅ | 随继承获得，可访问；若子类有同名字段，父类定义被替换、不进入索引 |
| **修饰符** |  |  |  |  |
| └ | `final` | ✅ | ❌ | 只读不可改，读有效、写被拒绝 |
| └ | `static` | ❌ | ❌ | 属于类而非实例，不参与 |
| └ | `transient` | ✅ | ✅ | 不做限制，按普通字段处理 |
| └ | `synthetic` | ❌ | ❌ | 编译器生成的合成字段，不进入索引，不参与读写 |

### 方法访问范围

所有实例方法（当前类 + 继承链 + 接口默认方法）全进索引，不管权限；仅排除 `static` 方法、`Object` 类声明的方法和编译器合成（`synthetic` / 桥接）方法（JVM / 编译器硬约束）；同签名方法**当前类优先、替换父类定义**。方法参数类型不符、基本类型返回值特化入口返回类型不符时抛 `IllegalArgumentException`；基本类型参数为 `null` 与目标实例为 `null` 仍抛 `NullPointerException`。按方法名或反射方法对象查询索引时，入参为 `null` 抛 `NullPointerException`，未命中返回 `-1`；目标方法自身抛出的异常由目标方法负责，本库不改写为 `IllegalArgumentException`。

| 方法归属 | 方法权限 | 可索引 | 可调用 | 说明 |
| :------- | :------- | :----- | :----- | :--- |
| **当前类** |  |  |  |  |
| └ | 实例方法（全部权限） | ✅ | ✅ | 全部收录；若与父类同签名，当前类定义优先、替换父类方法 |
| **父类** |  |  |  |  |
| └ | 实例方法（全部权限） | ✅ | ✅ | 随继承获得；若子类有同签名方法，父类定义被替换、不进入索引 |
| **硬约束排除** |  |  |  |  |
| └ | `static` 方法 | ❌ | ❌ | 属于类而非实例，不参与 |
| └ | `Object` 声明的方法 | ❌ | ❌ | JVM 限制无法有效处理，如 `toString()`、`hashCode()`、`equals()`、`getClass()`；子类自行覆写的按普通方法处理 |
| └ | `synthetic` 方法 | ❌ | ❌ | 编译器生成的合成方法，不进索引 |
| └ | 桥接方法 | ❌ | ❌ | 泛型擦除生成的桥接方法，不进索引 |
| └ | `final` / `abstract` / `native` | ✅ | ✅ | 不做额外过滤，只要是实例方法一律收录 |

### 构造器访问范围

当前类**所有构造器**全进索引，不管权限；仅排除 abstract 类构造器、enum 构造器和 `synthetic` 构造器（JVM / 编译器硬约束）；构造器不继承，父类构造器一律不参与。非静态成员内部类编译器生成的外部实例首参构造器不进索引；调用构造器时参数数量不符抛 `IllegalArgumentException`，引用类型不兼容与基本类型参数为 `null` 的异常语义不变。按参数类型数组或反射构造器查询索引时，入参为 `null` 抛 `NullPointerException`，未命中返回 `-1`。

| 构造器归属 | 构造器权限 | 可索引 | 可创建 | 说明 |
| :--------- | :--------- | :----- | :----- | :--- |
| **当前类** |  |  |  |  |
| └ | 全部权限 | ✅ | ✅ | `public` / `protected` / 包私有 / `private` 全收录；运行时模块未开放或无反射授权时调用会抛 `InaccessibleObjectException` |
| └ | varargs 构造器 | ✅ | ✅ | 按数组类型整体匹配，如 `String...` 对应 `String[]`，不展开为多个参数 |
| **硬约束排除** |  |  |  |  |
| └ | abstract 类构造器 | ❌ | ❌ | 不可实例化，必然抛 `InstantiationException` |
| └ | enum 构造器 | ❌ | ❌ | JVM 禁止通过构造器创建枚举实例 |
| └ | `synthetic` 构造器 | ❌ | ❌ | 编译器生成的合成构造器（如非静态内部类的外部实例首参），不进索引 |
| **父类** |  |  |  |  |
| └ | 任意权限 | ❌ | ❌ | 构造器不继承，父类构造器一律不参与 |

Bean / Record 复制语义见 [`BeanCopier设计规范.md`](./docs/extensions/规范/BeanCopier设计规范.md)，类型转换见 [`Converter设计规范.md`](./docs/extensions/规范/Converter设计规范.md)。文档索引见 [`docs/文档索引.md`](./docs/文档索引.md)。

## License

本项目使用 [Apache License 2.0](./LICENSE)。
