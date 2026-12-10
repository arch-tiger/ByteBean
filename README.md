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
| 字段 | `FieldAccessors.of(Class<?>)` | `getterIndexOfName(String)` / `setterIndexOfName(String)` / `getterIndexOfNameAndType(String, Class<?>)` / `setterIndexOfNameAndType(String, Class<?>)` / `getterIndexOfField(Field)` / `setterIndexOfField(Field)` | `get` / `set` 及 `getInt` / `setInt` 等基础类型专用方法 |
| 方法 | `MethodAccessors.of(Class<?>)` | `indexOfNameAndParams(String, Class<?>...)` / `indexOfNameAndReturnType(String, Class<?>, Class<?>...)` / `indexOfMethod(Method)` | `invoke` / `invoke1`…`invoke5` 及 `intInvoke` / `invokeInt1` 等基础类型专用方法 |
| 构造器 | `ConstructorAccessors.of(Class<?>)` | `indexOfParams(Class<?>...)` / `indexOfConstructor(Constructor<?>)` | `newInstance(int, Object...)` / `newInstance()` |

### 索引查询方法命名规则

索引查询方法名统一为 `<方向>indexOf<维度>`，域由所在类承担，不入方法名：

| 组成 | 取值 |
| :--- | :--- |
| 方向 | 仅字段域：`getter` / `setter`；方法域与构造器域无此维度 |
| 维度 | `Name` / `NameAndType` / `NameAndParams` / `NameAndReturnType` / `Params` / `Field` / `Method` / `Constructor` |

- 维度必填，同一方法名不得靠重载区分维度。
- 方法域与构造器域的查询默认含参数类型维度；`NameAndReturnType` 表示在「名 + 参数类型」上追加返回类型约束。
- 反射对象入口的维度词取域名词：`Field` / `Method` / `Constructor`。
- 维度叠加不超过两个；超过时不再入名，改用反射对象入口或结构化查询参数。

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

int ageIndex = fields.getterIndexOfName("age");
int nameIndex = fields.setterIndexOfName("name");
int emailIndex = fields.setterIndexOfName("email");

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

int addIndex = methods.indexOfNameAndParams("add", int.class);
int getIndex = methods.indexOfNameAndParams("getCount");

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

int ctorIndex = constructors.indexOfParams(int.class, int.class);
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

- 访问范围：当前类和父类的全部实例字段；`static`、`synthetic` 不参与，`final` 只读。
- 同名处理：父子同名字段**全部进入索引**，按名查询命中子类声明。
- 按名入口：按统一索引顺序取首个匹配，父子同名字段时命中子类声明。
- 按名加类型入口：子类声明类型不符时继续匹配，可能命中父类同名字段。
- 按反射对象入口：以字段自身（声明类、名字、类型）精确匹配，可命中被子类遮蔽的父类字段。
- 未命中：均返回 `-1`，不抛异常，也不提供抛异常的严格模式入口。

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
| └ | `private` | ✅ | ✅ | 随继承获得，可访问；子类有同名字段时父类定义仍在索引中，按字段对象查询可精确命中 |
| **修饰符** |  |  |  |  |
| └ | `final` | ✅ | ❌ | 只读不可改，读有效、写被拒绝 |
| └ | `static` | ❌ | ❌ | 执行入口统一以实例为接收者，静态字段没有接收者位；属调用模型限制 |
| └ | `transient` | ✅ | ✅ | 不做限制，按普通字段处理 |
| └ | `synthetic` | ❌ | ❌ | 编译器生成的实现细节（如 `this$0`、`val$xxx`），源码无对应声明，不属于业务属性 |

### 方法访问范围

- 访问范围：所有实例方法（当前类 + 继承链 + 接口默认方法）全进索引，不管权限。
- 同名处理：父子同签名方法**全部进入索引**，按名查询命中子类声明。
- 签名：索引以「方法名 + 参数类型」为签名。
- 按名加返回类型入口：子类声明返回类型不符时继续匹配，可能命中父类同签名方法。
- 按反射方法对象入口：以方法自身（声明类、参数类型、返回类型）精确匹配，可命中被子类覆写的父类方法。

以下四类不入索引，原因各不相同：

| 方法归属 | 方法权限 | 可索引 | 可调用 | 说明 |
| :------- | :------- | :----- | :----- | :--- |
| **当前类** |  |  |  |  |
| └ | 实例方法（全部权限） | ✅ | ✅ | 全部收录；与父类同签名时两者都在索引中，按名查询命中当前类定义 |
| **父类** |  |  |  |  |
| └ | 实例方法（全部权限） | ✅ | ✅ | 随继承获得；子类有同签名方法时父类定义仍在索引中，按方法对象查询可精确命中 |
| **不入索引** |  |  |  |  |
| └ | `static` 方法 | ❌ | ❌ | 执行入口统一以实例为接收者（`(index, instance, args…)`），静态成员没有接收者位，两条基础路径都无法表达；属调用模型限制 |
| └ | `Object` 声明的方法 | ❌ | ❌ | 如 `toString()`、`hashCode()`、`equals()`、`getClass()`；基础 invoker 对每个声明类统一用 `MethodHandles.privateLookupIn` 取访问权，`java.base` 未开放 `java.lang.Object`，构建必然失败；子类自行覆写的按普通方法处理 |
| └ | `Record` 声明的方法 | ❌ | ❌ | 如 `toString()`、`hashCode()`、`equals()`；原因同上，`java.base` 未开放 `java.lang.Record`；记录类自身生成的覆写按普通方法处理 |
| └ | `synthetic` 方法 | ❌ | ❌ | 编译器生成的实现细节（如 `lambda$…`、`access$…`），源码无对应声明；排除同时避免合成成员占用索引名字空间 |
| └ | 桥接方法 | ❌ | ❌ | 索引签名为「方法名 + 参数类型」，桥接方法与真实方法同名同参、仅返回类型不同，同时入索引会让按签名查询的命中结果不确定 |
| **不做额外过滤** |  |  |  |  |
| └ | `final` / `abstract` / `native` | ✅ | ✅ | 只要是实例方法一律收录 |

### 构造器访问范围

- 访问范围：当前类**所有构造器**全进索引，不管权限；构造器不继承，父类构造器一律不参与。
- 不入索引的三类：abstract 类与 enum 类由 JVM 禁止实例化；`synthetic` 构造器是编译器生成的实现细节；非静态成员内部类的外部实例首参构造器同样由编译器生成，但 javac 不打 `synthetic` 标记，按声明类与外部类显式识别。
- 按参数类型入口：按声明类型精确匹配。
- 按反射对象入口：以构造器自身（声明类、参数类型）精确匹配。
- 未命中：均返回 `-1`，不抛异常，也不提供抛异常的严格模式入口。

| 构造器归属 | 构造器权限 | 可索引 | 可创建 | 说明 |
| :--------- | :--------- | :----- | :----- | :--- |
| **当前类** |  |  |  |  |
| └ | 全部权限 | ✅ | ✅ | `public` / `protected` / 包私有 / `private` 全收录 |
| └ | varargs 构造器 | ✅ | ✅ | 按数组类型整体匹配，如 `String...` 对应 `String[]`，不展开为多个参数 |
| **不入索引** |  |  |  |  |
| └ | abstract 类构造器 | ❌ | ❌ | 类不可实例化，由 JVM 禁止 |
| └ | enum 构造器 | ❌ | ❌ | JVM 禁止通过构造器创建枚举实例 |
| └ | `synthetic` 构造器 | ❌ | ❌ | 编译器生成的合成构造器，源码无对应声明；非静态成员内部类的外部实例首参构造器由 javac 生成但不打 `synthetic` 标记，按声明类与外部类显式识别 |
| **父类** |  |  |  |  |
| └ | 任意权限 | ❌ | ❌ | 构造器不继承，父类构造器一律不参与 |

### 异常访问

索引查询与成员访问入口的异常行为统一如下。

| 访问入口 | 触发条件 | 结果 |
| :------- | :------- | :--- |
| **字段** |  |  |
| 索引查询 | 字段名、字段类型或反射字段对象为 `null` | 抛 `NullPointerException` |
| 索引查询 | 未匹配 | 返回 `-1` |
| 索引查询 | 字段名匹配但字段类型不符（`NameAndType` 入口） | 返回 `-1` |
| 索引查询 | 字段存在但不可写（`final`），且用 setter 维度入口 | 返回 `-1`；getter 维度入口仍返回有效索引 |
| 调用 | 索引越界 | 抛 `IllegalArgumentException` |
| 调用 | 写入不可写字段（`final`） | 抛 `IllegalArgumentException` |
| 调用（基本类型特化入口） | 字段类型与特化类型不符 | 抛 `IllegalArgumentException` |
| 调用 | 实例为 `null` | 抛 `NullPointerException` |
| 调用 | 通用入口写入与字段类型不兼容的值 | 抛 `ClassCastException` |
| 调用 | 通用入口向基本类型字段写入 `null` | 抛 `NullPointerException` |
| **方法** |  |  |
| 索引查询 | 入参为 `null`（方法名、返回类型或反射方法对象） | 抛 `NullPointerException` |
| 索引查询 | 未命中 | 返回 `-1` |
| 索引查询 | 方法名与参数类型匹配但返回类型不符（`NameAndReturnType` 入口） | 返回 `-1` |
| 调用 | 参数类型不符 | 抛 `IllegalArgumentException` |
| 调用（基本类型返回值特化入口） | 返回类型不符 | 抛 `IllegalArgumentException` |
| 调用 | 基本类型参数为 `null` | 抛 `NullPointerException` |
| 调用 | 目标实例为 `null` | 抛 `NullPointerException` |
| 调用 | 目标方法自身抛出异常 | 由目标方法负责，本库不改写为 `IllegalArgumentException` |
| **构造器** |  |  |
| 索引查询 | 入参为 `null`（参数类型数组或反射构造器） | 抛 `NullPointerException` |
| 索引查询 | 未命中 | 返回 `-1` |
| 调用 | 参数数量不符 | 抛 `IllegalArgumentException` |
| 调用 | 引用类型不兼容 | 异常语义不变 |
| 调用 | 基本类型参数为 `null` | 异常语义不变 |
| 调用 | 运行时模块未开放或无反射授权 | 抛 `InaccessibleObjectException` |

Bean / Record 复制语义见 [`human-BeanCopier设计规范.md`](./docs/extensions/规范/human-BeanCopier设计规范.md)，类型转换见 [`human-Converter设计规范.md`](./docs/extensions/规范/human-Converter设计规范.md)。文档索引见 [`docs/文档索引.md`](./docs/文档索引.md)。

## License

本项目使用 [Apache License 2.0](./LICENSE)。
