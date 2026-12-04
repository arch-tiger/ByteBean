# ByteBean

ByteBean 是一个面向 Java 17 的高性能 Bean 访问库，目标是用“预生成调用器 + 索引访问”替代常规反射调用，减少运行时开销。

项目仓库: [https://github.com/arch-tiger/ByteBean](https://github.com/arch-tiger/ByteBean)

## 核心特性

- 高性能字段访问：按索引读写字段，支持基础类型专用 API（如 `getInt`、`setInt`）。
- 高性能方法调用：按索引调用方法，支持多参数和基础类型返回/入参专用 API。
- 高性能构造器调用：按索引创建对象，支持自动拆装箱。
- 自动策略切换：方法数量 <= 400、字段数量 <= 500、构造器数量 <= 20 时，优先使用 ByteBuddy 生成字节码调用器。
- 超过上述阈值时，回退到 `MethodHandle` / `VarHandle` 路径。
- 缓存机制：`FieldInvokerHelper`、`MethodInvokerHelper`、`ConstructorInvokerHelper` 按目标类缓存。
- 扩展能力：`bytebean-extensions` 提供 `BeanCopier`，支持 Bean/Record 互转复制。

## 快速上手

### 字段访问（FieldInvokerHelper）

```java
import com.github.archtiger.bytebean.core.FieldInvokerHelper;

class User {
    public int age;
    public String name;
}

User user = new User();
FieldInvokerHelper helper = FieldInvokerHelper.of(User.class);

int ageIndex = helper.getFieldSetterIndexOrThrow("age");
int nameIndex = helper.getFieldSetterIndexOrThrow("name");

helper.setInt(ageIndex, user, 18);
helper.set(nameIndex, user, "Alice");

int age = helper.getInt(ageIndex, user);
String name = (String) helper.get(nameIndex, user);
```

### 方法调用（MethodInvokerHelper）

```java
import com.github.archtiger.bytebean.core.MethodInvokerHelper;

class UserService {
    private int count;

    public void add(int delta) {
        this.count += delta;
    }

    public int getCount() {
        return count;
    }
}

UserService service = new UserService();
MethodInvokerHelper helper = MethodInvokerHelper.of(UserService.class);

int addIndex = helper.getMethodIndexOrThrow("add", int.class);
int getIndex = helper.getMethodIndexOrThrow("getCount");

helper.invokeInt1(addIndex, service, 5);
int count = helper.intInvoke(getIndex, service);
```

### 构造器调用（ConstructorInvokerHelper）

```java
import com.github.archtiger.bytebean.core.ConstructorInvokerHelper;

class User {
    public final String name;
    public final int age;

    public User(String name, int age) {
        this.name = name;
        this.age = age;
    }
}

ConstructorInvokerHelper helper = ConstructorInvokerHelper.of(User.class);
int ctorIndex = helper.getConstructorIndexOrThrow(String.class, int.class);
User user = (User) helper.newInstance(ctorIndex, "Alice", 20);
```

### Bean/Record 复制（BeanCopier）

```java
import com.github.archtiger.bytebean.extensions.BeanCopier;

class SourceBean {
    private String name;
    private Integer age;
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
}

class TargetBean {
    private String name;
    private Integer age;
    private String note;
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}

SourceBean source = new SourceBean();
source.setName("alice");
source.setAge(null); // null 不覆盖目标值

TargetBean target = new TargetBean();
target.setName("old");
target.setAge(18);
target.setNote("keep");

TargetBean copied = BeanCopier.copy(source, target);
// copied == target
// copied.name = "alice"
// copied.age  = 18
// copied.note = "keep"
```

## 项目架构

项目为 Maven 多模块工程，根 `pom.xml` 聚合两个模块：

```
bytebean/
├── pom.xml                      父 POM，统一 Java 17 与依赖版本
├── bytebean-core/               核心能力：索引访问、调用器生成与策略切换
└── bytebean-extensions/         扩展能力：Bean/Record 复制
```

### bytebean-core

按职责分为四层，对外入口是根包下的三个 Factory：

| 层次 | 包 / 类 | 职责 |
| :--- | :------ | :--- |
| 访问入口 | `FieldInvokerFactory`、`MethodInvokerFactory`、`ConstructorInvokerFactory` | 按目标类缓存访问器，提供「成员名/签名 → 索引」查询，并实现对应 Invoker 接口，委托给底层调用器 |
| 调用器接口 | `invoker/{field,method,constructor}` | 定义 `FieldInvoker` / `MethodInvoker` / `ConstructorInvoker` 接口，及两套实现：`XxxByteCodeInvoker`（字节码路径）与 `XxxHandleInvoker` / `XxxVarHandleInvoker`（Handle 路径） |
| 字节码生成 | `bytecode/{field,method,constructor}` | 基于 ByteBuddy + ASM 生成访问器类；字段按 getter/setter 及基本类型特化，方法按参数个数与返回类型特化，构造器按参数分派 |
| 支撑设施 | `support/{constant,model,utils}` | 策略阈值与错误码、`MethodGroup` / `BytecodeGenerateResult` / `SimpleClassValue` 等模型，以及反射筛选与排序工具 |

**策略选择**：Factory 优先使用字节码调用器；当成员数量超过阈值（方法 400 / 字段 500 / 构造器 20）、或无 `privateLookup` 权限、或字节码生成失败时，自动回退到 `MethodHandle` / `VarHandle` 调用器。生成结果按目标类缓存，失败结果同样缓存，避免重复尝试。

**索引机制**：每个目标类的成员按固定规则排序并建立连续索引（字段按名称+类型描述符，方法按名称+方法描述符，构造器按参数数量+描述符）。调用方只需传入索引，运行时由 `tableswitch`（字节码路径）或数组下标（Handle 路径）直接分派，无反射查找开销。

### bytebean-extensions

依赖 `bytebean-core`，提供 `BeanCopier`：基于 core 的字段/方法索引能力，实现 Bean 与 Record 之间的高效复制。`model` 包描述复制方向与字段配对（`BeanCopierIdentifier`、`BeanCopyAction`），`utils` 包提供反射辅助。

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
    <version>0.1.0</version>
</dependency>
```

### 2) 使用 BeanCopier 扩展

```xml
<dependency>
    <groupId>com.github.archtiger</groupId>
    <artifactId>bytebean-extensions</artifactId>
    <version>0.1.0</version>
</dependency>
```

## 操作规则

### 字段操作规则

字段按「归属 + 权限 + 修饰符」判定：非静态字段默认可读可写，`final` 只可读，`static` / `transient` / `synthetic` 及父类 `private` 字段不参与。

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
| └ | `private` | ❌ | ❌ | 继承链上的私有成员不属于子类，不访问 |
| **修饰符** |  |  |  |  |
| └ | `final` | ✅ | ❌ | 只读不可改，读有效、写被拒绝 |
| └ | `static` | ❌ | ❌ | 属于类而非实例，不参与 |
| └ | `transient` | ❌ | ❌ | 不参与复制 |
| └ | `synthetic` | ❌ | ❌ | 非源码声明的隐式字段 |

### 方法操作规则

仅索引并调用 `public` 实例方法（含继承方法与接口默认方法），`static` 方法及所有非 `public` 方法一律不支持。

| 方法归属 | 方法权限 | 可索引 | 可调用 | 说明 |
| :------- | :------- | :----- | :----- | :--- |
| **当前类** |  |  |  |  |
| └ | `public` 实例方法 | ✅ | ✅ | 可索引、可调用 |
| └ | `protected` | ❌ | ❌ | 仅支持 `public` 方法 |
| └ | 包私有（`default`） | ❌ | ❌ | 仅支持 `public` 方法 |
| └ | `private` | ❌ | ❌ | 仅支持 `public` 方法 |
| **父类** |  |  |  |  |
| └ | `public` 实例方法 | ✅ | ✅ | 随继承获得；同名同参数只保留子类的定义 |
| └ | `protected` | ❌ | ❌ | 仅支持 `public` 方法 |
| └ | 包私有（`default`） | ❌ | ❌ | 仅支持 `public` 方法 |
| └ | `private` | ❌ | ❌ | 仅支持 `public` 方法 |
| **特殊方法** |  |  |  |  |
| └ | `static` 方法 | ❌ | ❌ | 仅支持实例方法 |
| └ | `Object` 声明的方法 | ❌ | ❌ | 如 `toString()`、`hashCode()`；子类自行覆写的按普通方法处理 |
| └ | 接口默认方法 | ✅ | ✅ | 按普通方法处理 |
| └ | 接口中类自身未实现的抽象方法 | ❌ | ❌ | 不参与索引 |
| └ | `final` / `abstract` / `native` / `synthetic` / 桥接方法 | ✅ | ✅ | 不做额外限制，前提是 `public` 实例方法 |

### 构造器操作规则

仅当前类的 `public` 构造器可索引、可创建；构造器不继承，父类构造器一律不参与。

| 构造器归属 | 构造器权限 | 可索引 | 可创建 | 说明 |
| :--------- | :--------- | :----- | :----- | :--- |
| **当前类** |  |  |  |  |
| └ | `public` | ✅ | ✅ | 唯一可用入口 |
| └ | `protected` | ❌ | ❌ | 不参与索引 |
| └ | 包私有（`default`） | ❌ | ❌ | 不参与索引 |
| └ | `private` | ❌ | ❌ | 不参与索引 |
| └ | 抽象类构造器（即使 `public`） | ❌ | ❌ | 不可实例化，排除 |
| └ | enum 构造器 | ❌ | ❌ | 枚举构造器恒为 `private`，自然排除 |
| └ | varargs 构造器 | ✅ | ✅ | 前提是 `public`；按数组类型整体匹配，如 `String...` 对应 `String[]`，不展开为多个参数 |
| └ | synthetic 构造器 | ✅ | ✅ | 前提是 `public` |
| **父类** |  |  |  |  |
| └ | 任意权限 | ❌ | ❌ | 构造器不继承，父类构造器一律不参与 |

## License

本项目使用 [Apache License 2.0](./LICENSE)。
