# ByteBean

项目仓库: [https://github.com/arch-tiger/ByteBean](https://github.com/arch-tiger/ByteBean)

## 项目介绍

ByteBean 是一个基于 JDK 17 的高性能 Java Bean 访问库。它为字段、方法、构造器预生成字节码调用器并分配索引，用索引直接分派替代反射调用。

### 主要特性

- **字段访问**：按索引读写字段，提供基础类型专用 API（`getInt` / `setInt` 等）；可直接访问 `private` 与包私有字段，无需修改可见性。
- **方法调用**：按索引调用实例方法，支持重载精确匹配，并提供基础类型返回 / 入参专用 API（如 `intInvoke`、`invokeInt1`）。
- **构造器调用**：按索引创建实例，支持全部权限构造器与自动拆装箱。
- **自动回退**：字段数超过阈值（450）时回退 `VarHandle` 路径；方法 / 构造器的体积预算评分超过各自阈值（方法 0.13 / 构造器 0.12）时回退 `MethodHandle` 路径；缺少 `privateLookup` 权限、字节码生成失败时同样自动切换，保证可用性。
- **内置缓存**：访问器按目标类缓存，使用私有命名空间的 Caffeine 弱引用，目标 Class 卸载时自动清理；不向调用方传递 Caffeine 依赖。
- **Bean / Record 复制**：`bytebean-extensions` 提供 `BeanCopier`，`copy(source, Target.class)` 创建新实例、`copyInto(source, target)` 就地写入已有 Bean，完成 Bean 与 Record 之间的属性复制，null 值不覆盖目标值。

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

TargetBean copied = BeanCopier.copyInto(source, target);
// copied == target（就地写，返回同一引用）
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

字段、方法、构造器的完整操作规则统一收录在 [`docs/core/规范/操作规则.md`](./docs/core/规范/操作规则.md)，该文件是唯一真实来源；本文件只做引用，不再复述规则正文。

## License

本项目使用 [Apache License 2.0](./LICENSE)。
