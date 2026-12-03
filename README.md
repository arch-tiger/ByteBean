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
    <version>0.0.1</version>
</dependency>
```

### 2) 使用 BeanCopier 扩展

```xml
<dependency>
    <groupId>com.github.archtiger</groupId>
    <artifactId>bytebean-extensions</artifactId>
    <version>0.0.1</version>
</dependency>
```

## 操作规则

### 字段操作规则

ByteBean 使用**统一的字段索引空间**：所有可访问字段共享同一套索引，`getFieldGetterIndex` 与 `getFieldSetterIndex` 基于同一份 `fieldNames[]` 查询。读写权限在字段收集阶段一次性计算为 `FieldAccess(field, writable)`，所有 invoker 与字节码生成器统一消费，不再各自判断。

| 字段类型 | 可读 | 可写 | 说明 |
| :------- | :--- | :--- | :--- |
| 当前类 `public` / `protected` / `default` | ✅ | ✅ | |
| 当前类 `private` | ✅ | ✅ | 通过 NESTMATE 隐藏类或 `privateLookup` 访问 |
| 父类 `public` / `protected` / `default` | ✅ | ✅ | |
| 父类 `private` | ❌ | ❌ | JVM nest 不跨继承链，不应访问 |
| `final` | ✅ | ❌ | 索引查询返回 `-1`，运行时二次拦截 |
| `static` | ❌ | ❌ | 类字段，不是实例字段 |
| `transient` | ❌ | ❌ | 不参与 Bean 复制 |
| `synthetic` | ❌ | ❌ | 编译器生成字段，如 `this$0` |

**异常约定**：非法索引与非法写入统一抛出 `IllegalArgumentException`，与字节码路径（`AsmUtil.throwIAEForField`）保持一致。索引是 ByteBean 定义的成员下标，不是数组下标，因此不使用 `IndexOutOfBoundsException`。

**写入拦截分两层**：

1. **索引查询阶段**：`getFieldSetterIndex` 对不可写字段返回 `-1`（`ExceptionCode.INVALID_INDEX`）。
2. **运行时**：字节码生成的 setter 对不可写索引跳 default 抛 `IllegalArgumentException`；VarHandle 路径同样抛 `IllegalArgumentException`。

> 由于 getter 与 setter 共用同一份索引，读取 `final` 字段（如实体 `id`）不受限制，仅写入被禁止。

### 方法操作规则

ByteBean 使用独立于字段索引的**方法索引空间**：按目标类缓存方法调用器，并通过 `getMethodIndex` / `getMethodIndexOrThrow` 将「方法名 + 参数类型」映射为索引。方法索引与字段索引不能混用。

| 方法类型 | 是否索引 | 说明 |
| :------- | :------- | :--- |
| 当前类 / 父类 `public` 实例方法 | ✅ | 沿父类链收集；覆写或隐藏按签名去重，保留子类声明 |
| `private` / `protected` / 包私有方法 | ❌ | 仅收集 `public` 方法 |
| `static` 方法 | ❌ | 只支持实例方法 |
| `Object` 声明的方法 | ❌ | 如 `toString()`、`hashCode()`；子类自身覆写的方法按普通方法处理 |
| 接口默认方法 | ✅ | `public` 实例方法，按普通方法处理 |
| 接口中声明、类自身未实现的抽象方法 | ❌ | Hutool 原始视图不收集，接口默认方法除外 |
| `final` / `abstract` / `native` / `synthetic` / 桥接方法 | ✅ | 不额外过滤，前提是 `public` 实例方法 |

**索引规则**：方法先按参数个数分为 `0`、`1`、`2`、`3`、`4`、`5`、`6+` 组；组内按方法名与描述符排序（`0` 参方法优先按返回类型排序，`1` 参方法优先按参数类型排序），再按上述分组顺序分配从 `0` 开始的连续索引。

**查询规则**：`getMethodIndex(name, paramTypes...)` 要求方法名完全一致且参数类型逐个 `Class<?>` 完全相等；不比较返回类型，也不做装箱/拆箱、类型拓宽、可变参数展开或父子类参数适配。无匹配返回 `-1`，`getMethodIndexOrThrow` 抛 `IllegalArgumentException`。getter / setter 同样是普通方法：`getX()` 用 `getMethodIndex("getX")`，`setX(T)` 用 `getMethodIndex("setX", T.class)`。

**调用规则**：`invoke` / `invoke1` ~ `invoke5` 返回 `Object`；`intInvoke` 等按返回类型特化；`invokeInt1` 等按单个基本类型入参特化。`Object` 入参对基本类型按精确包装类型拆箱，基本类型返回值装箱，`void` 返回 `null`。字节码路径遇到非法索引或特化类型不匹配抛 `IllegalArgumentException`；回退到 MethodHandle 路径时，底层异常统一包装为 `RuntimeException`。

### 构造器操作规则

ByteBean 使用独立于字段/方法的**构造器索引空间**：构造器没有名称，索引键只有「参数类型数组」。构造器索引与字段索引、方法索引不能混用。

| 构造器类型 | 是否进入索引 | 说明 |
| :--------- | :----------- | :--- |
| 当前类 `public` / `protected` / 包私有 | ✅ | 通过 `getDeclaredConstructors()` 收集 |
| 当前类 `private` | ❌ | 收集阶段排除 |
| 父类构造器 | ❌ | 构造器不继承，不遍历父类 |
| varargs 构造器 | ✅ | 按声明的数组类型入索引，如 `String...` 对应 `String[].class`，不展开 |
| synthetic 构造器 | ✅ | 非 private 的 synthetic 构造器同样进入索引 |

**索引规则**：先按参数个数升序，再按 ASM 构造器描述符字典序排序；按该顺序分配从 `0` 开始的连续索引，无参构造器存在时排在最前。构造器数量超过 `20` 时字节码生成失败并回退到 MethodHandle。

**查询规则**：`getConstructorIndex(Class<?>...)` / `getConstructorIndex(Constructor<?>)` 要求参数类型逐项 `Class<?>` 精确相等；不做装箱/拆箱、类型拓宽、可变参数展开或父子类参数适配。无匹配返回 `-1`，`getConstructorIndexOrThrow` 抛 `IllegalArgumentException`。

**调用规则**：API 只有 `Object newInstance(int index, Object... args)` 和 `Object newInstance()`，没有按参数个数特化的 `newInstanceN`。字节码路径按参数位置从 `Object[]` 取实参：基本类型按精确包装类型拆箱，引用类型做 `CHECKCAST`；`null` 传给基本类型参数会触发 `NullPointerException`，引用参数可传 `null`。`newInstance()` 是无参便捷入口，不经过索引查询，不同策略实现细节不完全一致，不建议把它与索引 `0` 当作完全等价。

**异常约定**：字节码路径非法索引抛 `IllegalArgumentException`；MethodHandle 路径底层 `Throwable` 统一包装为 `RuntimeException`。参数类型/数量不匹配没有统一预校验，可能表现为 `ClassCastException`、`NullPointerException`、`ArrayIndexOutOfBoundsException` 或被包装的异常。构造器本体抛出的异常在字节码路径原样传播，在 MethodHandle 路径被包装。构造器没有字段 `final` setter 那样的运行时二次拦截；生成结果为 FAIL 时自动回退，生成类实例化失败则抛 `RuntimeException`，不再回退。

## License

本项目使用 [Apache License 2.0](./LICENSE)。
