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
    <groupId>com.github.archtiger</groupId>
    <artifactId>bytebean-core</artifactId>
    <version>0.3.0</version>
</dependency>
```

使用 Bean / Record 复制（已传递引入 `bytebean-core`）：

```xml
<dependency>
    <groupId>com.github.archtiger</groupId>
    <artifactId>bytebean-extensions</artifactId>
    <version>0.3.0</version>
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
import com.github.archtiger.bytebean.core.FieldAccessors;
import com.github.archtiger.bytebean.core.support.model.Holder;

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
import com.github.archtiger.bytebean.core.MethodAccessors;
import com.github.archtiger.bytebean.core.support.model.Holder;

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
import com.github.archtiger.bytebean.core.ConstructorAccessors;
import com.github.archtiger.bytebean.core.support.model.Holder;

Holder<ConstructorAccessors> holder = ConstructorAccessors.of(Point.class);
ConstructorAccessors constructors = holder.value();

int ctorIndex = constructors.getConstructorIndex(int.class, int.class);
Point point = (Point) constructors.newInstance(ctorIndex, 1, 2);
```

### Bean / Record 复制

```java
import com.github.archtiger.bytebean.extensions.copier.BeanCopier;
import com.github.archtiger.bytebean.extensions.copier.Converter;
import com.github.archtiger.bytebean.extensions.copier.ConverterRegistry;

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

## 行为契约

字段、方法、构造器的完整操作规则以 [`docs/core/规范/操作规则.md`](./docs/core/规范/操作规则.md) 为准。复制语义见 [`BeanCopier设计规范.md`](./docs/extensions/规范/BeanCopier设计规范.md)，类型转换见 [`Converter设计规范.md`](./docs/extensions/规范/Converter设计规范.md)。文档索引见 [`docs/文档索引.md`](./docs/文档索引.md)。

## License

本项目使用 [Apache License 2.0](./LICENSE)。
