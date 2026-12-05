# ByteBean

项目仓库: [https://github.com/arch-tiger/ByteBean](https://github.com/arch-tiger/ByteBean)

## 项目介绍

ByteBean 是一个基于 JDK 17 的高性能 Java Bean 访问库。它为字段、方法、构造器预生成字节码调用器并分配索引，用索引直接分派替代反射调用。

### 主要特性

- **字段访问**：按索引读写字段，提供基础类型专用 API（`getInt` / `setInt` 等）；可直接访问 `private` 与包私有字段，无需修改可见性。
- **方法调用**：按索引调用实例方法，支持重载精确匹配，并提供基础类型返回 / 入参专用 API（如 `intInvoke`、`invokeInt1`）。
- **构造器调用**：按索引创建实例，支持全部权限构造器与自动拆装箱。
- **自动回退**：当成员数量超过阈值（方法 400 / 字段 500 / 构造器 20），或缺少 `privateLookup` 权限、字节码生成失败时，自动切换到 `MethodHandle` / `VarHandle` 路径，保证可用性。
- **内置缓存**：访问器按目标类缓存，使用 Caffeine 弱引用，目标 Class 卸载时自动清理。
- **Bean / Record 复制**：`bytebean-extensions` 提供 `BeanCopier`，一行 `BeanCopier.copy(source, target)` 即可完成 Bean 与 Record 之间的属性复制，null 值不覆盖目标值。

### 场景举例

- **ORM / 序列化映射**：在结果集与 Bean 之间来回填充字段，用索引读写替代 `Field.set`，热路径更快。
- **对象复制 / 转换**：DTO、VO、Entity 之间的属性拷贝交给 `BeanCopier`，无需手写 `copyProperties`。
- **动态属性取值**：规则引擎、表达式求值、报表导出等按属性名动态取值，先用「名称 → 索引」查询一次，再反复读写。
- **框架底座**：需要统一访问任意对象成员的通用工具，如属性校验、字段审计、缓存 Key 生成等。

## 快速上手

三步即可：`XxxAccessors.of(目标类)` 拿到访问器 → 用名称 / 签名查出索引 → 用索引读写或调用。索引只需查一次，可缓存后反复复用。

示例共用以下类：

```java
class User {
    public int age;
    public String name;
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

FieldAccessors helper = FieldAccessors.of(User.class);

// 字段名 → 索引（查询不到返回 -1）
int ageIndex = helper.getFieldGetterIndex("age");
int nameIndex = helper.getFieldSetterIndex("name");

User user = new User();
// 同一可写字段的 getter / setter 索引一致，下面统一用这两个索引读写
helper.setInt(ageIndex, user, 18);        // 基础类型专用 API
helper.set(nameIndex, user, "Alice");    // 通用 API

int age = helper.getInt(ageIndex, user);
String name = (String) helper.get(nameIndex, user);
```

### 方法调用

```java
import com.github.archtiger.bytebean.core.MethodAccessors;

MethodAccessors helper = MethodAccessors.of(UserService.class);

// 重载方法用参数类型精确匹配（查询不到返回 -1）
int addIndex = helper.getMethodIndex("add", int.class);
int getIndex = helper.getMethodIndex("getCount");

UserService service = new UserService();
helper.invokeInt1(addIndex, service, 5);           // 基础类型入参专用 API
int count = helper.intInvoke(getIndex, service);   // 基础类型返回值专用 API
```

### 构造器调用

```java
import com.github.archtiger.bytebean.core.ConstructorAccessors;

ConstructorAccessors helper = ConstructorAccessors.of(Point.class);

int ctorIndex = helper.getConstructorIndex(int.class, int.class);
Point point = (Point) helper.newInstance(ctorIndex, 1, 2);
```

### Bean / Record 复制

```java
import com.github.archtiger.bytebean.extensions.BeanCopier;

class SourceBean {
    private String name;
    private Integer age;
    // getter / setter 省略
}

class TargetBean {
    private String name;
    private Integer age;
    private String note;
    // getter / setter 省略
}

SourceBean source = new SourceBean();
source.setName("alice");
source.setAge(null);

TargetBean target = new TargetBean();
target.setName("old");
target.setAge(18);
target.setNote("keep");

TargetBean copied = BeanCopier.copy(source, target);
// copied == target（目标是 Record 时返回新实例）
// name = "alice"   来源非 null，覆盖目标值
// age  = 18        来源为 null，不覆盖，保留目标值
// note = "keep"    来源无此属性，保持不变
```

## 环境要求

- JDK 17+
- Maven 3.8+

## 构建与测试

在项目根目录执行：

```bash
mvn clean test
```

如果你要把模块安装到本地仓库供其他项目依赖：

```bash
mvn clean install
```

## 依赖方式

### 1) 仅使用核心能力

```xml
<dependency>
    <groupId>com.github.archtiger</groupId>
    <artifactId>bytebean-core</artifactId>
    <version>0.1.3</version>
</dependency>
```

### 2) 使用 BeanCopier 扩展

```xml
<dependency>
    <groupId>com.github.archtiger</groupId>
    <artifactId>bytebean-extensions</artifactId>
    <version>0.1.3</version>
</dependency>
```

## 操作规则

### 字段操作规则

可访问当前类和父类的全部实例字段；`static`、`synthetic` 不参与，`final` 只读；父子同名字段**当前类优先、替换父类定义**。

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

### 方法操作规则

所有实例方法（当前类 + 继承链 + 接口默认方法）全进索引，不管权限；仅排除 `static` 方法和 `Object` 类声明的方法（JVM 硬约束）；同签名方法**当前类优先、替换父类定义**。

| 方法归属 | 方法权限 | 可索引 | 可调用 | 说明 |
| :------- | :------- | :----- | :----- | :--- |
| **当前类** |  |  |  |  |
| └ | 实例方法（全部权限） | ✅ | ✅ | 全部收录；若与父类同签名，当前类定义优先、替换父类方法 |
| **父类** |  |  |  |  |
| └ | 实例方法（全部权限） | ✅ | ✅ | 随继承获得；若子类有同签名方法，父类定义被替换、不进入索引 |
| **硬约束排除** |  |  |  |  |
| └ | `static` 方法 | ❌ | ❌ | 属于类而非实例，不参与 |
| └ | `Object` 声明的方法 | ❌ | ❌ | JVM 限制无法有效处理，如 `toString()`、`hashCode()`、`equals()`、`getClass()`；子类自行覆写的按普通方法处理 |
| └ | `final` / `abstract` / `native` / `synthetic` / 桥接方法 | ✅ | ✅ | 不做额外过滤，只要是实例方法一律收录 |

### 构造器操作规则

当前类**所有构造器**全进索引，不管权限；仅排除 abstract 类构造器和 enum 构造器（JVM 硬约束）；构造器不继承，父类构造器一律不参与。

| 构造器归属 | 构造器权限 | 可索引 | 可创建 | 说明 |
| :--------- | :--------- | :----- | :----- | :--- |
| **当前类** |  |  |  |  |
| └ | 全部权限 | ✅ | ✅ | `public` / `protected` / 包私有 / `private` 全收录；运行时模块未开放或无反射授权时调用会抛 `InaccessibleObjectException` |
| └ | varargs 构造器 | ✅ | ✅ | 按数组类型整体匹配，如 `String...` 对应 `String[]`，不展开为多个参数 |
| └ | synthetic 构造器 | ✅ | ✅ | 非静态内部类的首参为外部实例，需显式传入 |
| **硬约束排除** |  |  |  |  |
| └ | abstract 类构造器 | ❌ | ❌ | 不可实例化，必然抛 `InstantiationException` |
| └ | enum 构造器 | ❌ | ❌ | JVM 禁止通过构造器创建枚举实例 |
| **父类** |  |  |  |  |
| └ | 任意权限 | ❌ | ❌ | 构造器不继承，父类构造器一律不参与 |

## License

本项目使用 [Apache License 2.0](./LICENSE)。
