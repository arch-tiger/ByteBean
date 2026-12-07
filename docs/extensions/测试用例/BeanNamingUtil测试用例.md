# BeanNamingUtil 测试用例

> 本文档是 `BeanNamingUtil` 测试的 **唯一权威来源**。依据 `../../测试规范.md`，承载 `FT-xxx`（镜像 `BeanNamingUtilTest`）与 `EB-xxx`（镜像 `BeanNamingUtilBoundaryTest`），包 `com.github.archtiger.bytebean.extensions.support`。
> 依据 `../规范/BeanCopier设计规范.md` 第 5 节（getter/setter 识别、名称互转、重载消歧、桥接排除）。

## 〇、公共约定

1. 视图收录前提：`public`、非 `static`、声明类非 `Object`、非协变桥接方法（bridge+synthetic）。
2. getter：无参且 `getXxx`（长度>3）或 `isXxx`（长度>2 且返回 `boolean` 原始类型或包装类型 `Boolean`；`AtomicBoolean` 不计）。
3. setter：单参且 `setXxx`（长度>3）。
4. `noArgAccessorMap`：仅要求 public 非 static 无参，不校验命名前缀。
5. 同名冲突保留首个声明（core 视图子类在前）。
6. 类参数为 null → 透传 core `ReflectUtil.getMethods` 的 `NullPointerException`（消息 "beanClass must not be null"）。
7. 夹具：复用 `fixtures/entity` 既有夹具，新增 `NamingBoundaryEntity`（命名边界）、`EmptyEntity`（空类）。
8. 本文档每条用例均标注优先级；`FT` 主流程与规则验证为 P0，`EB` 边界与异常输入为 P1。
9. 本文档用例的预期副作用固定为无：所有入口均为纯查询/纯函数，不修改入参类、实例或全局状态；返回值即全部可观察结果。

## 一、完整功能测试（FT-xxx）

| 编号 | 场景 | 前置/输入 | 预期结果 | 优先级 |
| :--- | :--- | :--- | :--- | :--- |
| FT-001 | getterMap 命名边界收录 | `NamingBoundaryEntity` | key 集合恰为 {getX, isY, isW}；`get()`（长度3）、`is()`（长度2）、`isZ()` 返回 String、`getName(String)` 有参 均不收 | P0 |
| FT-002 | setterMap 仅收单参 setXxx | `NamingBoundaryEntity` | key 集合恰为 {setX, setA}；`set()`、`setB()`（0参）、`setC(String,String)`（2参）不收 | P0 |
| FT-003 | noArgAccessorMap 不校验前缀 | `NamingBoundaryEntity` | 含 getX、get、isY、isZ、isW、is、set、setB 等全部 public 无参方法；有参方法不收 | P0 |
| FT-004 | 继承链 getter/setter 均参与 | `ExtendedNameEntity`（extends `BaseIdEntity`） | getterMap 含父类 getId；setterMap 含父类 setId；setData 键落在子类 String 版本 | P1 |
| FT-005 | 协变覆写桥接方法被排除 | `ExtendedNameEntity.getData` 协变为 String | getterMap.get("getData").getReturnType()==String.class（桥接不遮蔽子类真实声明） | P0 |
| FT-006 | 同名重载保留首个声明 | `OverloadedGetterSourceEntity` / `OverloadedSetterTargetEntity` | getterMap 的 getAge 为无参版本；setterMap 的 setName 为单参版本 | P0 |
| FT-007 | Object 声明方法不收 | 任一夹具 | 三个视图均不含 toString / hashCode / equals / getClass 键（声明类为 Object 的部分） | P1 |
| FT-008 | Record 分量访问器视图 | `SourceRecordEntity` | noArgAccessorMap 含 name/age/enabled/extra 且返回类型正确；getterMap 为空（分量访问器无 get/is 前缀） | P0 |
| FT-009 | 方法名→字段名 | "setName"→"name"；"getName"→"name"；"isActive"→"active"；"setURL"→"uRL"、"getURL"→"uRL"（仅首字母小写，登记为已知语义） | 逐条相等 | P0 |
| FT-010 | 字段名→getter 候选名 | isGetterNameOf("enabled")→"isEnabled"；getterNameOf("enabled")→"getEnabled"；getterNameOf("age")→"getAge"；isGetterNameOf("active")→"isActive" | 逐条相等 | P0 |
| FT-011 | 谓词命名边界 | isGetterWithGet：get→false、getX→true；isGetterWithIs：is→false、isY（boolean 返回）→true、isW（Boolean 返回）→true、isZ（String 返回）→false；isSetter：set→false、setA→true | 逐条相等 | P1 |

## 二、极端边界测试（EB-xxx）

| 编号 | 边界维度 | 输入 | 预期结果 | 优先级 |
| :--- | :--- | :--- | :--- | :--- |
| EB-001 | 类为 null | `getterMap(null)` / `setterMap(null)` / `noArgAccessorMap(null)` | 抛 `NullPointerException`，消息 "beanClass must not be null" | P0 |
| EB-002 | 无任何业务方法 | `EmptyEntity` | 三个视图均为空 Map | P1 |
| EB-003 | 非 public / static 成员不收 | `NamingBoundaryEntity` | getProtected / getPackagePrivate / getPrivate / getStatic 不在 getterMap；setStatic 不在 setterMap | P0 |
| EB-004 | 最短合法名边界 | fieldNameOfGetter("isX")→"x"；fieldNameOfSetter("setX")→"x" | 4 字符方法名可安全去前缀 | P1 |
| EB-005 | 空字段名 | isGetterNameOf("")→"is"；getterNameOf("")→"get" | 仅拼接，不做合法性校验（调用点保证非空） | P2 |
| EB-006 | null 字符串入参 | fieldNameOfSetter(null) / fieldNameOfGetter(null) / isGetterNameOf(null) / getterNameOf(null) | 抛 `NullPointerException` | P1 |

## 三、例外登记

1. 并发与缓存场景不适用（工具类无状态），归领域功能测试范围外，登记为例外。

## 四、变更记录

| 编号 | 变更 | 原因 |
| :--- | :--- | :--- |
| FT-001 / FT-011 | 预期调整 | `isXxx` 识别放宽到包装 `Boolean`，`isW` 由“不算 getter”改为“计入 getter” |
| FT-010 / EB-005 / EB-006 | 预期调整 | 字段名→getter 名由“按返回类型推导单一前缀”改为“分别构造 `isXxx` / `getXxx` 候选名” |
