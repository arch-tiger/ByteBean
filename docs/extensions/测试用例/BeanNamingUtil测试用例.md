# BeanNamingUtil 测试用例

> 本文档是 `BeanNamingUtil` 测试的唯一权威来源，承载 `FT-xxx`（镜像 `BeanNamingUtilTest`）与 `EB-xxx`（镜像 `BeanNamingUtilBoundaryTest`），包 `io.github.archtiger.bytebean.extensions.copier`。
> 依据 `../规范/ai-BeanCopier设计规范.md` §3.1、§3.2、§3.6 与 `README.md`「方法访问范围」「BeanCopier 复制范围说明」；桥接与 synthetic 方法按 README 复制范围不进入 BeanCopier 视图。

## 〇、公共约定

**口径来源**：视图成员准入、名称归一与同名冲突取舍见 [`../规范/ai-BeanCopier设计规范.md`](../规范/ai-BeanCopier设计规范.md) §3.1、§3.2 与 [`../../../README.md`](../../../README.md#beancopier-复制范围说明)；本文档不复述契约，只登记测试层可判定口径。

1. getter：无参且 `getXxx`（长度>3）或 `isXxx`（长度>2 且返回 `boolean` 原始类型或包装类型 `Boolean`；`AtomicBoolean` 不计）。
2. setter：单参且 `setXxx`（长度>3）。
3. `noArgAccessorMap`：仅要求 `public` 非 `static` 无参，不校验命名前缀；Record 分量同名访问器归入此视图。
4. 同名冲突保留 core 视图中的首个声明（子类在前；桥接与 synthetic 入口已先排除，不参与冲突）。
5. 类参数为 null → 透传 core 的 `NullPointerException`（消息 "beanClass must not be null"）。
6. 夹具：复用 `fixtures/entity` 既有夹具，沿用 `NamingBoundaryEntity`、`EmptyEntity`，新增 `SyntheticBridgeNamingEntity`（synthetic / 桥接入口）、`NonPublicNamingEntity`（非公开入口）。
7. 每条用例写明被测对象、前置条件、输入、预期输出、预期副作用与优先级；所有入口均为纯查询 / 纯函数，不修改入参类、实例或全局状态，副作用固定为无。
8. `FT` 主流程与规则验证为 P0/P1，`EB` 边界与异常输入为 P0/P1/P2。

## 一、完整功能测试（FT-xxx）

| 编号 | 场景 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | getterMap 命名边界收录 | `BeanNamingUtil.getterMap(Class)` | `NamingBoundaryEntity` 含多种候选入口 | `NamingBoundaryEntity.class` | key 集合恰为 {getX, isY, isW}；`get()`（长度3）、`is()`（长度2）、`isZ()` 返回 String、`getName(String)` 有参均不收 | 无 | P0 |
| FT-002 | setterMap 仅收单参 setXxx | `BeanNamingUtil.setterMap(Class)` | `NamingBoundaryEntity` 含多种候选入口 | `NamingBoundaryEntity.class` | key 集合恰为 {setX, setA}；`set()`、`setB()`（0参）、`setC(String,String)`（2参）不收 | 无 | P0 |
| FT-003 | noArgAccessorMap 不校验前缀 | `BeanNamingUtil.noArgAccessorMap(Class)` | `NamingBoundaryEntity` 含有参 / 无参入口 | `NamingBoundaryEntity.class` | 含 getX、get、isY、isZ、isW、is、set、setB 等全部 `public` 无参方法；有参方法不收 | 无 | P0 |
| FT-004 | 继承链 getter/setter 均参与 | `getterMap` / `setterMap` | `ExtendedNameEntity extends BaseIdEntity` | `ExtendedNameEntity.class` | getterMap 含父类 getId；setterMap 含父类 setId；setData 键落在子类 String 版本 | 无 | P1 |
| FT-005 | 协变覆写时保留子类真实声明 | `getterMap` | `ExtendedNameEntity.getData` 协变为 String；桥接入口按复制范围排除 | `ExtendedNameEntity.class` | getterMap.get("getData").getReturnType()==String.class；桥接方法不进入视图，不存在同名冲突；同时锁定成员枚举按统一索引排序，子类声明在前 | 无 | P0 |
| FT-006 | 同名重载保留首个声明 | `getterMap` / `setterMap` | 来源与目标含同名不同参入口 | `OverloadedGetterSourceEntity.class` / `OverloadedSetterTargetEntity.class` | getterMap 的 getAge 为无参版本；setterMap 的 setName 为单参版本 | 无 | P0 |
| FT-007 | Object 声明方法不收 | 三个视图 | 任一夹具 | 任一夹具类型 | 三个视图均不含 `toString` / `hashCode` / `equals` / `getClass` 中声明类为 `Object` 的键 | 无 | P1 |
| FT-008 | Record 分量访问器视图 | 三个视图 | `SourceRecordEntity` 为 record | `SourceRecordEntity.class` | noArgAccessorMap 含 name/age/enabled/extra 且返回类型正确；getterMap 为空（分量访问器无 get/is 前缀） | 无 | P0 |
| FT-009 | 方法名→字段名 | `BeanNamingUtil.fieldNameOfGetter` / `fieldNameOfSetter` | 纯函数 | "setName"、"getName"、"isActive"、"setURL"、"getURL" | 逐条得到 "name"、"name"、"active"、"uRL"、"uRL"（仅首字母小写） | 无 | P0 |
| FT-010 | 字段名→getter 候选名 | `BeanNamingUtil.getterNameOf` / `isGetterNameOf` | 纯函数 | "enabled"、"age"、"active" | `isGetterNameOf("enabled")→"isEnabled"`；`getterNameOf("enabled")→"getEnabled"`；`getterNameOf("age")→"getAge"`；`isGetterNameOf("active")→"isActive"` | 无 | P0 |
| FT-011 | 谓词命名边界 | `isGetterWithGet` / `isGetterWithIs` / `isSetter` | 纯函数 | "get"、"getX"、"is"、"isY"、"isW"、"isZ"、"set"、"setA" | get→false、getX→true；is→false、isY（boolean 返回）→true、isW（Boolean 返回）→true、isZ（String 返回）→false；set→false、setA→true | 无 | P1 |
| FT-012 | bridge 与 synthetic 入口被过滤 | `getterMap` | `SyntheticBridgeNamingEntity` 提供 public synthetic 无参 `getSynthetic()` 与协变覆写产生的桥接入口 `getBridge()` | `SyntheticBridgeNamingEntity.class` | getterMap 不含 "synthetic" 与 "bridge" 两个键；两者均不进入复制视图 | 无 | P0 |
| FT-013 | 视图准入与 core 索引同源 | 三个视图 + `MethodAccessors` | 视图方法清单取自 core `ByteBeanMemberResolver.resolveMethods`，本类只再收窄权限与 synthetic / 桥接 | `SourceBeanEntity`、`NonPublicNamingEntity` 分别构建视图，再对视图内每个方法查 core 索引 | 视图中每个 public 访问器都能在 core 统一索引中命中（非 `-1`）；core 索引收录的 `private` / `protected` 方法仍被视图排除；`static` 与 `Object` / `Record` 声明方法两侧排除结论一致 | 无 | P0 |

## 二、极端边界测试（EB-xxx）

| 编号 | 场景 | 被测对象 | 边界维度 | 前置条件 / 输入 | 预期输出 | 拦截层级 | 预期副作用 | 优先级 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | 类为 null | 三个视图入口 | 空与缺失 | `getterMap(null)` / `setterMap(null)` / `noArgAccessorMap(null)` | 抛 `NullPointerException`，消息 "beanClass must not be null" | 入口参数校验 | 无 | P0 |
| EB-002 | 无任何业务方法 | 三个视图入口 | 空与缺失 | `EmptyEntity.class` | 三个视图均为空 Map | 安全返回空视图 | 无 | P1 |
| EB-003 | 非 public / static 成员不收 | `getterMap` / `setterMap` / `noArgAccessorMap` | 权限 | `NonPublicNamingEntity.class` | getProtected / getPackagePrivate / getPrivate / getStatic 不在 getterMap；setStatic / setProtected / setPackagePrivate / setPrivate 不在 setterMap；static 无参入口不在 noArgAccessorMap | 视图过滤阶段排除 | 无 | P0 |
| EB-004 | 最短合法名边界 | `fieldNameOfGetter` / `fieldNameOfSetter` | 极端值 | "isX"、"setX" | 分别得到 "x"、"x" | 纯函数直接归一 | 无 | P1 |
| EB-005 | 空字段名 | `getterNameOf` / `isGetterNameOf` | 极端值 | "" | 分别得到 "get"、"is"；仅拼接，不做合法性校验 | 纯函数直接拼接 | 无 | P2 |
| EB-006 | null 字符串入参 | 四个命名函数 | 空与缺失 | `fieldNameOfSetter(null)` / `fieldNameOfGetter(null)` / `isGetterNameOf(null)` / `getterNameOf(null)` | 抛 `NullPointerException` | 参数校验 | 无 | P1 |
| EB-007 | 声明类为 java.lang.Record 的通用方法不收 | 三个视图入口 | 类型 | 以反射方式取 `java.lang.Record` 声明的方法集合 | 三个视图中均不存在 value 的 declaringClass 为 `java.lang.Record` 的条目 | 视图过滤阶段排除 | 无 | P1 |

## 三、例外登记

1. 工具类无状态，并发与缓存场景不适用；本文件不设 DF 场景用例。
2. 桥接与 synthetic 入口按 README 复制范围排除；原编号保持原义、不变更不复用。
