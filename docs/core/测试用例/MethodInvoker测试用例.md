# MethodInvoker 测试用例

> 本文档是 `MethodInvoker` / `MethodAccessors` 方法调用的用例来源，预期只取自 [`../../../README.md`](../../../README.md#方法访问范围)、[`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) 与 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md)；不得以当前实现或既有测试反向改写契约。
> 类名、包路径、镜像拆分按 [`../../工程规范.md`](../../工程规范.md) 执行；代码编号与断言以本文档为准。本文档只承载 `FT` / `EB` / `DF` 用例。

---

## 〇、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【成员访问范围·方法】` | README「方法访问范围」表格行 |
| `【ai-访问器规范】` | 方法域索引、路由、回退与异常映射（§3.2） |
| `【公开 API】` | `MethodInvoker` / `MethodAccessors` / `ByteBeanMemberResolver` 公开签名与 Javadoc |
| `【本文档约定】` | README 与设计规范未约束的测试层可判定口径（消息格式、极值判等、镜像等价） |

**核心口径（纠正旧版）**：
1. 当前类 / 父类全部权限实例方法、接口默认方法可索引、可调用；`static`、`Object` / `Record` 声明的方法排除；synthetic 与桥接（bridge）方法**放开、可索引、可调用**；子类自行覆写的 `Object` / `Record` 方法按普通方法处理；`final` / `abstract` / `native` 不做额外过滤。
2. 统一索引由 `MethodGroup.of(targetClass)` 按解析结果二次排序分配：声明类分组（子类在前、父类在后），同类内按参数个数分桶（0 参 → 1 参 → … → 5 参 → 其余），各桶再按类型权重排序——0 参与 2 参及以上按返回类型权重（`int=1, long=2, float=3, double=4, boolean=5, byte=6, short=7, char=8, 引用=9`）→ 声明顺序，1 参桶先按参数类型权重、再按返回类型权重、最后按声明顺序。统一索引与声明类局部索引各自从 0 连续分配，互不混用。
3. 查询：方法名 / 参数类型数组 / 返回类型 / 反射方法对象为 `null` 抛 `NullPointerException`；未命中、名与参数匹配但返回类型不符（`indexOfNameAndReturnType`）返回 `-1`；按名命中统一顺序中首个匹配，`indexOfMethod` 按 `Method.equals` 精确匹配；空字符串按未命中处理。
4. 调用：索引越界、基本类型返回值特化入口返回类型不符抛 `IllegalArgumentException`；参数类型不符两路径均抛 `ClassCastException`；基本类型参数为 `null`、目标实例为 `null` 抛 `NullPointerException`；**目标方法自身抛出的异常（含受检异常）两条路径均原样透出，ByteBean 不做包装或转换**；基本类型返回值的零参定长入口与同类型变长入口传零长数组语义一致（转发型 `default`）。
5. 回退：字节码 invoker 创建失败，或评分超阈值导致其创建失败时，回退到 MethodHandle 实现，调用方 API 不变；只有访问器最终创建失败或目标类无可访问成员时，`of()` 才返回空 `Holder`。
6. 两条实现路径镜像用例编号相同、预期一致；README 明列的路径差异仅在构造器域（引用类型不兼容、基本类型参数为 `null`），差异用例在预期列分别标注。方法域参数个数不符的异常类型按路径不同（EB-056：字节码 `ArrayIndexOutOfBoundsException`、句柄 `IllegalArgumentException`），同属既有行为，按路径分别标注。
7. 优先级按类别固定：`FT` 主流程与规则 P0，`EB` 边界与极值 P1，`DF` 见各例；预期副作用按行为类别固定：查询与只读调用无副作用，写状态调用只改目标实例，缓存 / 回退只改变对外可观察状态。新增用例在所属分组末尾顺延，废弃编号直接删除、不复用。

---

## 一、测试夹具

夹具按 [`../../工程规范.md`](../../工程规范.md) 放在 `io.github.archtiger.bytebean.core.fixtures.method`，`public` 声明，禁止内联测试类。

| 夹具 | 描述 | 主要用途 |
| :--- | :--- | :--- |
| A `TestMethodEntity` | 8 种返回类型 getter、对应 setter、2~8 参方法、全基本类型参数方法、递归与数组参数方法、返回极值的 getter | 基础调用、特化 API、参数数量、极值 |
| B `MethodParentEntity` | 父类：四种可见性实例方法、`public final`、`public static`、`parentToString` | 父类权限、static 排除、final |
| C `MethodChildEntity extends B` | 子类：`childPublic` / `childPrivate`、同签名覆写 `parentPublic` | 当前类 private、同签名并存 |
| D `SameSignatureChildEntity extends B` | 覆写父类全部非 static、非 final 方法 | 同签名完整验证 |
| E `ModifierMethodEntity` / `ConcreteModifierEntity` | `final` / `abstract` / `native` 声明及具体实现 | 修饰符规则 |
| F `OverloadEntity` | `process(int)` / `process(String)` / `process(int, String)` | 重载精确匹配 |
| G `NoMethodEntity` | 无实例方法 | 空方法类 |
| H `DefaultMethodHolderFixture` / `DefaultMethodImplEntity` / `DefaultMethodOverrideEntity` | 接口默认方法、实现与覆写 | 默认方法路由 |
| I `RouteParentEntity` / `RouteChildEntity` | 父类 private / protected 方法，子类当前类方法 | 跨类路由 |
| J `BridgeEntity` | 实现 `Function<String,Integer>`，含桥接 `apply(Object)` 与真实 `apply(String)` | 合成 / 桥接方法放开 |
| K `ManyParameterMethodEntity` | 11 个 `int` 参数求和方法 | 多参数通用调用 |
| L `MethodGrandChildEntity extends C` | 三层继承链末端 | DF-001 |
| M `ExplodingMethodEntity` | 方法体主动抛出自定义 unchecked 异常 `BusinessBoomException` | FT-045 异常原样透传、EB-055 通用入口单方法校验 |
| N `Method400Entity` / `Method401Entity` | 不同规模的无参方法集合 | 规模边界行为 |
| O `SpecialSignatureEntity`（待新增） | 含难以生成字节码的特殊方法签名 | 回退触发验证 |
| P `SingleArityMethodsEntity` | 0～5 参方法各一个，每个参数桶均为单成员 | FT-047、EB-055 单成员直接分派的正确调用与索引校验 |
| Q `PrimitiveZeroArgParentEntity` / `PrimitiveZeroArgChildEntity` | 父类只声明一个零参 `int` 方法，子类另声明一个当前类方法 | FT-057、EB-061 零参定长入口的跨类路由与局部索引换算 |
| R `ExplodingVariantsEntity` | 三个方法分别抛出 `BusinessBoomException`（`RuntimeException`）、`BusinessBoomError`（`Error`）与 `BusinessCheckedException`（受检异常，复用同一实例） | FT-058 / FT-059 / EB-062 异常透出与实例身份断言 |

---

## 二、完整功能测试（FT-001 ~ FT-059）

### 2.1 统一索引空间与查询契约（FT-001 ~ FT-003）

> 被测层：`MethodAccessors`（聚合层）。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `indexOfNameAndParams` | 夹具 A | 分别取 `getInt` / `voidMethod` 的索引 | 均返回 ≥ 0 且互不相等 | 无 | P0 | `【公开 API】` |
| FT-002 | `indexOfNameAndParams` | 夹具 A | 取 `addTwoInts(int.class, int.class)` 的索引 | 返回 ≥ 0 | 无 | P0 | `【公开 API】` |
| FT-003 | `indexOfNameAndParams` | 夹具 A | 查询不存在的方法名 | 返回 `-1`，不抛异常 | 无 | P0 | `【公开 API】` |

### 2.2 当前类与父类方法规则（FT-004 ~ FT-009、FT-016）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-004 | 基础 invoker 调用 | 夹具 C | 索引并调用 `childPublic()` | 调用成功、无异常 | 无 | P0 | `【成员访问范围·方法】`当前类 public |
| FT-005 | 基础 invoker 调用 | 夹具 C | 索引并调用 `childPrivate()` | 返回有效索引；调用成功 | 无 | P0 | `【成员访问范围·方法】`当前类 private |
| FT-006 | 基础 invoker 调用 | 夹具 C（继承自 B） | 索引并调用 `parentProtected()` / `parentDefault()` | 均返回有效索引且调用成功 | 无 | P0 | `【成员访问范围·方法】`当前类 protected / 包私有 |
| FT-007 | 聚合层按名查询 + 调用 | 夹具 C | 索引并调用 `parentPublic` / `parentProtected` / `parentDefault` / `parentPrivate` | 均返回有效索引，按名命中子类实现（覆写版本），调用成功 | 按方法语义改目标实例 | P0 | `【成员访问范围·方法】`父类 + 同签名并存 |
| FT-008 | `indexOfNameAndParams` | 夹具 C | 查询 `parentPrivate` | 返回 ≥ 0 | 无 | P0 | `【成员访问范围·方法】`父类 private |
| FT-009 | `MethodAccessors` 查询入口 | 夹具 C | 批量查询四种权限的父类方法 | 均返回 ≥ 0 | 无 | P0 | `【成员访问范围·方法】`父类各行 |
| FT-016 | 聚合层 + 按方法对象查询 | 夹具 D | 按名查询五个同签名方法并调用；再按父类方法对象查询并调用 | 按名命中子类实现（返回值体现子类逻辑）；父类方法对象得到另一有效索引，调用子类实例时按 JVM 虚分派命中子类覆写实现 | 按实现改目标实例 | P0 | `【实现约定】`基础 invoker 只处理声明类，accessor 路由后按 Java 虚分派执行 |

### 2.3 不入索引与修饰符规则（FT-012 ~ FT-015、FT-017 ~ FT-020）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-012 | `indexOfNameAndParams` | 夹具 B | 查询 `parentStatic` | 返回 `-1` | 无 | P0 | `【成员访问范围·方法】`static 排除 |
| FT-013 | `indexOfNameAndParams` | 夹具 A（未覆写根类型方法） | 查询 `toString`/`hashCode`/`equals`/`getClass` 等 | 全部返回 `-1` | 无 | P0 | `【成员访问范围·方法】`Object 声明排除 |
| FT-014 | `indexOfNameAndParams` | 夹具 A | 查询 `clone` / `finalize` | 均返回 `-1` | 无 | P0 | `【成员访问范围·方法】`Object 声明排除 |
| FT-015 | `indexOfNameAndParams` + 调用 | 夹具 D（自行覆写根类型方法） | 查询 `toString` / `hashCode` / `equals` 并调用 | 三者均返回 ≥ 0（声明类为子类），调用执行子类实现 | 按实现改目标实例 | P0 | `【成员访问范围·方法】`覆写说明 |
| FT-017 | 基础 invoker 调用 | 夹具 B | 查询 `parentFinal()` 并调用 | 返回有效索引；调用成功 | 无 | P0 | `【成员访问范围·方法】`final 不额外过滤 |
| FT-018 | 聚合层调用 | 夹具 E 的具体子类实例 | 查询 `abstractMethod()` 并调用 | 返回有效索引；调用分派到子类实现并返回其结果 | 按实现改目标实例 | P0 | `【成员访问范围·方法】`abstract 不额外过滤 |
| FT-019 | `indexOfNameAndParams` | 夹具 E | 查询 `nativeMethod()` | 返回有效索引 | 无 | P0 | `【成员访问范围·方法】`native 不额外过滤 |
| FT-020 | 聚合层查询 + 调用 | 夹具 J（桥接 `apply(Object)` 与真实 `apply(String)`） | 分别以 `Object.class` / `String.class` 查询并调用 | 两者均返回 ≥ 0 的有效索引；桥接方法与真实方法各占一项；调用各自命中对应实现，真实方法返回入参字符串长度 | 无 | P0 | `【成员访问范围·方法】`synthetic / 桥接放开 |

### 2.4 重载精确匹配（FT-021 ~ FT-023）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-021 | `indexOfNameAndParams` | 夹具 F | 分别查询 `process(int)` / `process(String)` / `process(int, String)` | 三个索引均 ≥ 0 且互不相同 | 无 | P0 | `【ai-访问器规范】`§3.2 |
| FT-022 | `indexOfNameAndParams` | 夹具 F | 查询 `process` + `long.class` | 返回 `-1`（不做自动拓宽） | 无 | P0 | `【ai-访问器规范】`§3.2 |
| FT-023 | `indexOfNameAndParams` | 夹具 F | 查询 `process(String.class, int.class)`（顺序颠倒） | 返回 `-1` | 无 | P0 | `【ai-访问器规范】`§3.2 |

### 2.5 基本类型返回值特化 API（FT-024 ~ FT-031）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-024 | `intInvoke` | 夹具 A | 调用 `getInt()` / `addInt(int)` | 返回 `int`、值正确 | 无 | P0 | `【公开 API】` |
| FT-025 | `longInvoke` | 夹具 A | 调用 `getLong()` / `addLong(long)` | 返回 `long`、值正确 | 无 | P0 | `【公开 API】` |
| FT-026 | `floatInvoke` / `doubleInvoke` | 夹具 A | 调用 `getFloat()` / `getDouble()` | 类型正确、精度无损 | 无 | P0 | `【公开 API】` |
| FT-027 | `booleanInvoke` | 夹具 A | 调用 `getBoolean()` / `isEven(int)` | 返回 `boolean`、值正确 | 无 | P0 | `【公开 API】` |
| FT-028 | `byteInvoke` / `shortInvoke` / `charInvoke` | 夹具 A | 调用 `getByte()` / `getShort()` / `getChar()` | 类型与值正确 | 无 | P0 | `【公开 API】` |
| FT-029 | 特化与通用入口往返 | 夹具 A | 同一方法分别用 `intInvoke` 与 `(Integer) invoke` | 两者结果相等 | 无 | P0 | `【ai-访问器规范】`INV-03 |
| FT-030 | 通用 `invoke` | 夹具 A | 调用 `voidMethod()` | 返回 `null` | 按方法语义 | P0 | `【公开 API】` |
| FT-031 | 通用 `invoke` | 夹具 A | 调用 `getString()` / `getInteger()` | 返回值类型与值正确 | 无 | P0 | `【公开 API】` |

### 2.6 基本类型参数与多参数调用（FT-032 ~ FT-037）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-032 | `invokeXxx1` 四组 | 夹具 A | 用 `invokeInt1`/`invokeLong1`/`invokeFloat1`/`invokeDouble1` 调用对应单参方法 | 调用成功，参数值被正确传递 | 按方法语义 | P0 | `【公开 API】` |
| FT-033 | `invokeXxx1` 四组 | 夹具 A | 用 `invokeBoolean1`/`invokeByte1`/`invokeShort1`/`invokeChar1` 调用对应单参方法 | 调用成功，参数值正确 | 按方法语义 | P0 | `【公开 API】` |
| FT-034 | 特化与通用入参往返 | 夹具 A | 对同一方法分别用 `invokeInt1` 和 `(Integer) invoke1` | 底层方法接收到的参数值相同 | 按方法语义 | P0 | `【ai-访问器规范】`INV-03 |
| FT-035 | `invoke` ~ `invoke5` | 夹具 A | 对 0~5 参方法分别调用对应特化入口 | 均调用成功、返回值正确 | 按方法语义 | P0 | `【公开 API】` |
| FT-036 | 通用 `invoke` | 夹具 A | 调用 8 参 `setAllPrimitives(...)` | 调用成功，所有参数被正确接收 | 按方法语义 | P0 | `【ai-访问器规范】`§3.2 调用适配 |
| FT-037 | 两种 0 参签名 | 夹具 A | 对 `getInt()` 分别用 `invoke(index, instance)` 与 `invoke(index, instance, new Object[]{})` | 两者等价、均返回正确值 | 无 | P0 | `【ai-访问器规范】`§3.2 |

### 2.7 聚合层查询、缓存、回退与路由（FT-038 ~ FT-044）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-038 | `MethodAccessors.of` | 夹具 A | 连续两次 `of(A)` | 两次均返回非空 Holder，索引与调用结果一致；不承诺同一实例 | 缓存状态可变，语义不变 | P0 | `README`缓存语义 |
| FT-039 | 两条镜像路径 | 夹具 A | 两条路径对同一方法调用 | 返回值完全一致 | 无 | P0 | `【ai-访问器规范】`INV-03 |
| FT-040 | 聚合层调用 | 夹具 A | `of(A)` 后按统一索引调用 `getInt()` / `addTwoInts(int,int)` | 调用成功、返回值正确；不断言底层路径 | 按方法语义 | P0 | `【ai-访问器规范】`§2.2 |
| FT-041 | `MethodAccessors.of` + 调用 | 夹具 O（特殊方法签名） | `of(O)` 后按统一索引调用 | 返回非空 Holder，调用成功、返回值与直接调用一致；字节码创建失败或评分超阈值时回退 MethodHandle，调用方 API 不变 | 按方法语义 | P1 | `README`回退条款 |
| FT-042 | `MethodAccessors.of` | 夹具 G（无实例方法） | `of(G)` | 返回空 Holder，`isEmpty()` 为 `true` | 无 | P0 | `README`空 Holder 条款 |
| FT-043 | 聚合层路由调用 | 夹具 I | 取 `parentPrivate()` / `parentProtected()` 统一索引并调用 | 索引有效，命中父类方法本体而非子类同名方法，无异常 | 按方法语义 | P0 | `【ai-访问器规范】`M-INV-04 |
| FT-044 | 聚合层路由调用 | 夹具 H（接口默认方法实现类） | 取 `defaultMethod()` 统一索引并调用 | 命中接口默认方法体，无异常，返回值与直接调用一致 | 无 | P0 | `【ai-访问器规范】`§3.2 |

### 2.8 目标方法自身异常原样透出（FT-045，新增于分组末尾）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-045 | 两条镜像路径的基础 invoker 与 `MethodAccessors` | 夹具 M（方法体主动抛出 `BusinessBoomException`） | 分别经字节码路径、MethodHandle 路径、聚合层按索引调用该方法 | 三条入口均抛 `BusinessBoomException`，异常类型、消息与直接调用完全一致；不被包装为 `RuntimeException`，不被转换为适配异常 | 方法体内副作用按原实现发生，ByteBean 不额外改状态 | P0 | `README`异常访问表 + `【ai-访问器规范】`M-INV-06 |

### 2.9 返回类型约束查询（FT-046，新增于分组末尾）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-046 | `indexOfNameAndReturnType` | 夹具 A | 以 `getInt` 名、无参、返回 `String.class` 查询；再以 `int.class` 查询 | 前者返回 `-1`；后者返回 ≥ 0 | 无 | P0 | `README`异常访问表 |

### 2.10 单成员参数桶的直接分派（FT-047）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-047 | 两条镜像路径的 `invoke`、`invoke1` ~ `invoke5` | 夹具 P 的 0～5 参桶各只有一个方法 | 按各方法的声明类局部索引调用，并传入 `a`～`e` | 分别返回 `zero`、`a`、`ab`、`abc`、`abcd`、`abcde`，不发生跨桶错派 | 无 | P1 | `【ai-访问器规范】`M-INV-08 |

### 2.11 基本类型返回值零参定长入口（FT-048 ~ FT-057）

> FT-048 ~ FT-056 在字节码路径（`MethodByteCodeInvoker`）与 MethodHandle 路径（`MethodHandleInvoker`）各执行一次，预期一致；FT-057 经聚合层（`MethodAccessors`）执行。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-048 | `intInvoke(int, Object)` | 夹具 A，先用 `setInt` 写入 48 | 调用 `getInt()` | 返回 `48` | 无 | P0 | `【公开 API】` |
| FT-049 | `longInvoke(int, Object)` | 夹具 A，先用 `setLong` 写入 49 | 调用 `getLong()` | 返回 `49L` | 无 | P0 | `【公开 API】` |
| FT-050 | `floatInvoke(int, Object)` | 夹具 A，先用 `setFloat` 写入 50.5 | 调用 `getFloat()` | 返回 `50.5f` | 无 | P0 | `【公开 API】` |
| FT-051 | `doubleInvoke(int, Object)` | 夹具 A，先用 `setDouble` 写入 51.25 | 调用 `getDouble()` | 返回 `51.25` | 无 | P0 | `【公开 API】` |
| FT-052 | `booleanInvoke(int, Object)` | 夹具 A，先用 `setBoolean` 写入 `true` | 调用 `getBoolean()` | 返回 `true` | 无 | P0 | `【公开 API】` |
| FT-053 | `byteInvoke(int, Object)` | 夹具 A，先用 `setByte` 写入 53 | 调用 `getByte()` | 返回 `(byte) 53` | 无 | P0 | `【公开 API】` |
| FT-054 | `shortInvoke(int, Object)` | 夹具 A，先用 `setShort` 写入 54 | 调用 `getShort()` | 返回 `(short) 54` | 无 | P0 | `【公开 API】` |
| FT-055 | `charInvoke(int, Object)` | 夹具 A，先用 `setChar` 写入 `'Z'` | 调用 `getChar()` | 返回 `'Z'` | 无 | P0 | `【公开 API】` |
| FT-056 | 8 个零参定长入口 | 夹具 A | 对 8 种基本返回类型分别调用零参定长入口与同类型变长入口（显式传 `new Object[0]`） | 两者返回值相同（浮点按 `Float.compare` / `Double.compare` 判等） | 无 | P0 | `【ai-访问器规范】`M-INV-09 |
| FT-057 | 聚合层 `intInvoke(int, Object)` | 夹具 Q（父类声明零参 `int` 方法，子类另有当前类方法） | 按统一索引调用父类声明的零参 `int` 方法；再以零长数组调用同一入口 | 统一索引为 1、父类局部索引为 0，两次调用均返回 `57` | 无 | P0 | `【ai-访问器规范】`M-INV-09、§3.2 索引与路由 |

### 2.12 目标方法抛出运行时异常与 Error（FT-058、FT-059）

> FT-058 / FT-059 在字节码路径与 MethodHandle 路径各执行一次，并覆盖聚合层入口，三处预期一致。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-058 | 两条镜像路径的基础 invoker 与 `MethodAccessors` | 夹具 R 的 `boomRuntime()` 主动抛出 `BusinessBoomException` | 分别经字节码路径、MethodHandle 路径、聚合层按索引调用 | 三条入口均直接抛 `BusinessBoomException`，类型与消息与直接调用一致，`getCause()` 为 `null`；不被包装 | 方法体副作用按原实现发生 | P0 | `README`异常访问表 + `【ai-访问器规范】`M-INV-06 |
| FT-059 | 两条镜像路径的基础 invoker 与 `MethodAccessors` | 夹具 R 的 `boomError()` 主动抛出 `BusinessBoomError` | 分别经字节码路径、MethodHandle 路径、聚合层按索引调用 | 三条入口均直接抛 `BusinessBoomError`，类型与消息与直接调用一致；不被转为 `RuntimeException` | 方法体副作用按原实现发生 | P0 | `README`异常访问表 + `【ai-访问器规范】`M-INV-06 |

---

## 三、极端边界测试（EB-001 ~ EB-062）

### 3.1 非法索引（EB-001 ~ EB-006、EB-055）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | 全部调用入口 | 夹具 A | 索引 `-1` 调用 | 抛 `IllegalArgumentException` | 实例不变 | P1 | `【ai-访问器规范】`异常映射 |
| EB-002 | 通用 `invoke` | 夹具 A | 索引等于方法总数 | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-003 | 通用 `invoke` | 夹具 A | `Integer.MIN_VALUE` 索引 | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-004 | 通用 `invoke` | 夹具 A | `Integer.MAX_VALUE` 索引 | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-005 | 越界入口 | 夹具 A | 触发越界 | 异常为 `IllegalArgumentException`，不是 `IndexOutOfBoundsException` | 实例不变 | P1 | 同上 |
| EB-006 | 越界入口 | 夹具 A | 捕获越界异常消息 | 消息非空且含索引值 | 实例不变 | P1 | `【本文档约定】` |
| EB-055 | 两条镜像路径的固定参数入口与通用 `invoke` | 夹具 P 的 0～5 参桶各只有一个方法；夹具 M 只有一个 0 参方法 | 各固定参数入口传入另一参数桶的合法局部索引；对夹具 M 的通用 `invoke` 传入唯一索引加 1 | 固定参数入口均抛 `IllegalArgumentException`，不得忽略索引并执行唯一方法；通用 `invoke` 另要求消息为 `Invalid method index: <index>` | 目标方法不执行，实例状态不变 | P1 | `【ai-访问器规范】`M-INV-02、M-INV-08 |

### 3.2 基本类型返回值特化入口类型不符（EB-007 ~ EB-014）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-007 | `intInvoke` | 夹具 A | 调用返回 `String` 的 `getString()` | 抛 `IllegalArgumentException` | 实例不变 | P1 | `README`异常访问表 |
| EB-008 | `longInvoke` | 夹具 A | 调用返回 `int` 的 `getInt()` | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-009 | `floatInvoke` | 夹具 A | 调用 `getInt()` | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-010 | `doubleInvoke` | 夹具 A | 调用 `getString()` | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-011 | `booleanInvoke` | 夹具 A | 调用 `getInt()` | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-012 | `byteInvoke` | 夹具 A | 调用 `getInt()` | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-013 | `shortInvoke` | 夹具 A | 调用 `getInt()` | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |
| EB-014 | `charInvoke` | 夹具 A | 调用 `getInt()` | 抛 `IllegalArgumentException` | 实例不变 | P1 | 同上 |

### 3.3 参数类型不匹配与空值（EB-015 ~ EB-022）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-015 | 通用 `invoke` | 夹具 A | 向 `int` 参数传 `"abc"` | 抛 `ClassCastException` | 实例不变 | P1 | `README`异常访问表 |
| EB-016 | 通用 `invoke` | 夹具 A | 向 `int` 参数传 `100L` | 抛 `ClassCastException`（不自动拓宽） | 实例不变 | P1 | 同上 |
| EB-017 | 通用 `invoke` | 夹具 A | 向 `int` 参数传 `null` | 抛 `NullPointerException`（拆箱失败） | 实例不变 | P1 | 同上 |
| EB-018 | 通用 `invoke` | 夹具 A | 向 `long` 参数传 `null` | 抛 `NullPointerException` | 实例不变 | P1 | 同上 |
| EB-019 | 通用 `invoke` | 夹具 A | 向 `boolean` 参数传 `null` | 抛 `NullPointerException` | 实例不变 | P1 | 同上 |
| EB-020 | `invoke1` | 夹具 A | 向基本类型参数传 `(Object) null` | 抛 `NullPointerException` | 实例不变 | P1 | 同上 |
| EB-021 | `invoke1` | 夹具 A | 向 `String` 参数传 `null` | 调用成功，方法接收到 `null` | 按方法语义 | P1 | `【ai-访问器规范】`§3.2 |
| EB-022 | `invoke1` | 夹具 A | 向 `String` 参数传 `123` | 抛 `ClassCastException` | 实例不变 | P1 | `README`异常访问表 |

### 3.4 空实例（EB-023 ~ EB-026）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-023 | 通用 `invoke` | 夹具 A | 以 `null` 实例调用无参方法 | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-024 | `invoke1` / `invoke2` | 夹具 A | 以 `null` 实例调用 | 抛 `NullPointerException` | 无 | P1 | 同上 |
| EB-025 | `intInvoke` | 夹具 A | 以 `null` 实例调用 | 抛 `NullPointerException` | 无 | P1 | 同上 |
| EB-026 | `invokeInt1` | 夹具 A | 以 `null` 实例调用 | 抛 `NullPointerException` | 无 | P1 | 同上 |

### 3.5 数值与字符极值（EB-027 ~ EB-040）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-027 | 通用 `invoke` | 夹具 A | 向 `setInt` 传 `Integer.MIN_VALUE`/`MAX_VALUE`/0/-1/1 | 方法接收到的值与传入一致 | 按方法语义 | P1 | `【本文档约定】` |
| EB-028 | 通用 `invoke` | 夹具 A | 向 `setLong` 传 `Long.MIN_VALUE`/`MAX_VALUE` | 方法接收到的值一致 | 按方法语义 | P1 | `【本文档约定】` |
| EB-029 | 通用 `invoke` | 夹具 A | 向 `setFloat` 传最小/最大值、无穷、NaN、正负零 | 按 `Float.compare` 语义一致，可区分 -0.0 | 按方法语义 | P1 | `【本文档约定】` |
| EB-030 | 通用 `invoke` | 夹具 A | 向 `setDouble` 传同 float 的特殊值 | 按 `Double.compare` 语义一致 | 按方法语义 | P1 | `【本文档约定】` |
| EB-031 | 通用 `invoke` | 夹具 A | 向 `setBoolean` 传 true / false | 方法接收到正确值 | 按方法语义 | P1 | `【本文档约定】` |
| EB-032 | 通用 `invoke` | 夹具 A | 向 `setByte` 传边界值 | 方法接收到正确值 | 按方法语义 | P1 | `【本文档约定】` |
| EB-033 | 通用 `invoke` | 夹具 A | 向 `setShort` 传边界值 | 方法接收到正确值 | 按方法语义 | P1 | `【本文档约定】` |
| EB-034 | 通用 `invoke` | 夹具 A | 向 `setChar` 传边界与 Unicode 值 | 方法接收到正确值 | 按方法语义 | P1 | `【本文档约定】` |
| EB-035 | 通用 `invoke` | 夹具 A | 向 `setString` 传空串 / 空白 / 换行 / 制表 / 反斜杠 / 双引号 / 中文 / `"null"` | 方法接收到的值与传入完全一致，无转义 | 按方法语义 | P1 | `【本文档约定】` |
| EB-036 | `intInvoke` | 夹具 A | 调用返回 int 极值的方法 | 返回值精确一致 | 无 | P1 | `【本文档约定】` |
| EB-037 | `longInvoke` | 夹具 A | 调用返回 long 极值的方法 | 返回值精确一致 | 无 | P1 | `【本文档约定】` |
| EB-038 | `floatInvoke` / `doubleInvoke` | 夹具 A | 调用返回 NaN / 无穷的方法 | 按 `Float.compare` / `Double.compare` 语义一致 | 无 | P1 | `【本文档约定】` |
| EB-039 | `booleanInvoke` | 夹具 A | 调用返回 true / false 的方法 | 返回值正确 | 无 | P1 | `【本文档约定】` |
| EB-040 | `charInvoke` / `byteInvoke` / `shortInvoke` | 夹具 A | 调用返回各类型极值的方法 | 返回值精确一致 | 无 | P1 | `【本文档约定】` |

### 3.6 极端调用序列与多参数（EB-041 ~ EB-047、EB-052 ~ EB-054）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-041 | 基础 invoker | 夹具 A | 对 `setInt` 连续调用 1000 次并间隔读取 | 每次读回值与当次写入一致 | 只改目标实例 | P1 | `【本文档约定】` |
| EB-042 | 基础 invoker | 夹具 A | 连续调用 10000 次 | 每次读回与写入一致 | 只改目标实例 | P1 | `【本文档约定】` |
| EB-043 | 基础 invoker | 夹具 A | 交替调用 8 种 `setX` 各 100 次 | 每字段最终值与最后一次写入一致 | 只改目标实例 | P1 | `【本文档约定】` |
| EB-044 | 基础 invoker | 夹具 A | 同一 invoker 对两个实例分别写不同值 | 两实例状态互不影响 | 只改两个实例 | P1 | `【本文档约定】` |
| EB-045 | 基础 invoker | 夹具 A | 调用 `factorial(10)` | 返回 3628800 | 无 | P1 | `【本文档约定】` |
| EB-046 | 基础 invoker | 夹具 A | 调用 `sumArray(new int[]{1,2,3})` / `getIntArray()` | 参数传递正确、返回数组内容正确 | 无 | P1 | `【本文档约定】` |
| EB-047 | 基础 invoker | 夹具 A | 8 参全基本类型方法传值后分别读取 | 8 个字段值全部正确 | 只改目标实例 | P1 | `【本文档约定】` |
| EB-052 | 两条镜像路径 | 夹具 K（11 参求和方法） | 取索引并传 1~11 共 11 个 `int` 参数 | 返回 66；两条路径均正常返回、不抛异常 | 无 | P1 | `【ai-访问器规范】`§3.2 调用适配 |
| EB-053 | 两条镜像路径 | 夹具 A | 取一个 0 参方法索引，分别调用 `invoke1` 与 `invokeInt1` | 均抛 `IllegalArgumentException`，消息含该索引；不把前序桶索引错派到 1 参方法 | 实例不变 | P1 | `【ai-访问器规范】`M-INV-08 |
| EB-054 | 两条镜像路径 | 夹具 A | 取跨 0 参桶、1 参 int 子段、1 参引用子段、2 参桶、3 参桶的 int 返回方法索引，逐个调用 `intInvoke` | 各自返回正确值；多段 tableswitch 按原局部索引逐段命中，不因返回类型散布而错派或漏派 | 实例不变 | P1 | `【ai-访问器规范】`M-INV-08 |

### 3.7 聚合层边界（EB-048、EB-050、EB-051）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-048 | `indexOfNameAndParams` | 夹具 A | 分别传 `null` 名称与空串 | `null` 抛 `NullPointerException`；空串返回 `-1` | 无 | P1 | `README`异常访问表 |
| EB-050 | `indexOfNameAndParams` | 夹具 A | 参数类型数组为 `null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-051 | `MethodAccessors` 调用入口 | 夹具 A | 以 `-1` 与方法总数调用 `invoke` | 均抛 `IllegalArgumentException`，消息含索引；不抛 `ArrayIndexOutOfBoundsException` | 实例不变 | P1 | `【ai-访问器规范】`M-INV-01 |

### 3.8 零参定长入口边界（EB-056 ~ EB-061）

> EB-056 为路径差异用例：字节码路径与句柄路径的异常类型不同，分别在路径特有测试类中断言；镜像用例只断言「与同路径传零长数组的变长入口一致」。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-056 | 8 个零参定长入口 | 夹具 A，取 1 参 `int` 方法 `addInt(int)` | 以零参定长入口调用该 1 参方法，并与同路径传 `new Object[0]` 的变长入口比较 | 两者异常类型与消息相同；字节码路径抛 `ArrayIndexOutOfBoundsException`，句柄路径抛 `IllegalArgumentException` | 目标方法不执行，实例不变 | P1 | `【ai-访问器规范】`M-INV-09、§5 方法域参数个数不符 |
| EB-057 | 零参定长入口 | 夹具 A | `intInvoke` 调 `getLong()`、`longInvoke` 调 `getInt()`、`charInvoke` 调 `getInt()` | 均抛 `IllegalArgumentException` | 实例不变 | P1 | `README`异常访问表 |
| EB-058 | 零参定长入口 | 夹具 M 只有 `void` 方法；夹具 P 的 0 参方法返回 `String` | 对夹具 M 调用 `intInvoke`；对夹具 P 的 `zeroArg()` 调用 `booleanInvoke` | 均抛 `IllegalArgumentException` | 实例不变 | P1 | `README`异常访问表 |
| EB-059 | 零参定长入口 | 夹具 A | 以 `null` 实例调用 `intInvoke` / `charInvoke` | 均抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-060 | 零参定长入口 | 夹具 A | 以 `-1` 与方法总数调用 `intInvoke` | 均抛 `IllegalArgumentException`，消息含原索引 | 实例不变 | P1 | `【ai-访问器规范】`M-INV-01 |
| EB-061 | 零参定长入口 + 聚合层 | 夹具 Q | 父类声明的零参 `int` 方法经父类基础 invoker（局部索引 0）与子类聚合层（统一索引 1）分别调用 | 两者均返回 `57`，统一索引经局部索引换算后正确分派 | 无 | P1 | `【ai-访问器规范】`M-INV-02、M-INV-09 |

### 3.9 目标方法抛出受检异常（EB-062）

> EB-062 为镜像用例：两条路径均原样抛出目标方法抛出的受检异常实例，类型、消息与实例身份一致。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-062 | 两条基础 invoker（镜像同编号） | 夹具 R 的 `boomChecked()` 声明并抛出受检异常 `BusinessCheckedException`，且始终抛出同一实例 | 分别经字节码路径与 MethodHandle 路径按索引调用 | 两条路径均抛出该 `BusinessCheckedException` 实例（与夹具暴露的实例同一）；类型与消息 `checked-boom` 不改写，`getCause()` 为 `null`；不出现 `RuntimeException` 包装层 | 目标方法不返回结果，状态按方法体已完成的副作用 | P1 | `README`异常访问表 + `【ai-访问器规范】`M-INV-06 |

---

## 四、领域功能测试（DF-001 ~ DF-005）

一致性用例以「JDK 反射按声明层级逐层收集、依 README 过滤，父子同签名各占一项、同一方法对象只保留首次出现」为参照，被测入口为 `ByteBeanMemberResolver.resolveMethods` 与 `MethodAccessors`，只比较集合成员，不比较顺序或索引值。并发用例同步方式：`CyclicBarrier` 统一放行、`CountDownLatch` 收集完成信号、主线程 30 秒超时。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DF-001 | 方法发现入口 | 夹具 L：三层继承、各层不同可见性、中层覆写、`parentStatic` | 以 L 为目标取两入口的发现与索引查询结果 | 两入口「名称+参数类型+声明类」集合与参照集合相等；三层实例方法均收录；`parentPublic` 各层各一项、按名命中中层并调用返回中层结果，按父类方法对象取得独立索引但调用子类实例时虚分派到中层覆写实现；`parentStatic` 查不到 | 按实现改目标实例 | P0 | `【成员访问范围·方法】`继承链 / 同签名 / static 排除 + `【实现约定】`Java 虚分派 |
| DF-002 | 方法发现入口 | 夹具 H 的未覆写实现类与覆写类 | 分别取两入口的发现与调用结果 | 两入口集合与各自基准相等；未覆写时收录接口默认方法并返回 `"default-method"`；覆写时按名命中实体声明并返回 `"override-method"`，接口默认方法仍可按方法对象定位 | 无 | P1 | `【成员访问范围·方法】`接口默认 / 同签名并存 |
| DF-003 | 方法发现入口 | 夹具 J 同时具备真实 `apply(String)` 与桥接 `apply(Object)` | 查询两入口对两方法的发现结果，并经统一索引调用 | 两入口集合均**包含**桥接 / 合成方法；`indexOfNameAndParams("apply", Object.class)` 返回 ≥ 0 且可调用，真实方法返回 ≥ 0 且调用返回入参字符串长度；不同发现入口结论一致 | 无 | P1 | `【成员访问范围·方法】`synthetic / 桥接放开 |
| DF-004 | 首次并发发现与调用 | 16 个执行单元、夹具 A、各持独立实例、统一屏障 | 同时 `of(A)`，各查询 `getInt`/`setInt` 索引并写入自身实例后读回 | 无异常、30 秒内完成；所有单元得到相同索引（≥ 0）；读回值等于自身写入值；重复运行判定不变 | 只改各自实例 | P1 | `【ai-访问器规范】`INV-04 + 工程规范 3.5.6 |
| DF-005 | 共享索引的并发交替读写 | 8 个执行单元共享一个 `MethodAccessors`，每单元两个独立实例 | 每单元 50 轮按「单元号×1000+轮次」写入并读回两个实例 | 无异常、30 秒内完成；每轮读回值等于当轮写入值；实例最终状态只由所属单元最后一次写入决定 | 只改各自实例 | P1 | `【ai-访问器规范】`INV-03 + 工程规范 3.5.6 |

> 方法分组的全局 / 局部视图一致性（原 DF-006）已迁入独立文档 [`MethodGroup测试用例.md`](./MethodGroup测试用例.md)，本文档不再登记。

---

## 五、业务测试点映射（BT → 用例）

依据 [`MethodInvoker业务测试分析文档.md`](./MethodInvoker业务测试分析文档.md)；`BT-001 ~ BT-018` 全部覆盖，`BT-019` 映射到 FT-045、FT-058、FT-059，`BT-020` 映射到 EB-054、`BT-021` 映射到 FT-048 ~ FT-057、EB-056 ~ EB-061，`BT-023` 映射到 EB-062。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 当前类各可见性实例方法 | FT-004 ~ FT-007 | 四种可见性调用 |
| BT-002 父类实例方法 | FT-007 ~ FT-009、FT-016、FT-043 | 父类各权限与路由；返回类型约束查询见 FT-046 |
| BT-003 接口默认方法 | FT-044 | 默认方法路由调用 |
| BT-004 同签名覆写按名命中子类 | FT-007、FT-016 | 各占一项、子类在前 |
| BT-005 重载精确匹配 | FT-021 ~ FT-023 | 名 + 参数类型精确匹配 |
| BT-006 属于类型本身的方法不参与 | FT-012 | `static` 不进索引 |
| BT-007 根类型声明方法排除与覆写 | FT-013 ~ FT-015 | Object 方法排除、覆写按普通方法 |
| BT-008 合成与桥接方法可发现、可调用 | FT-020、DF-003 | `synthetic` / 桥接放开 |
| BT-009 不可再覆写/仅声明/本地实现不额外过滤 | FT-017 ~ FT-019 | final / abstract / native 收录 |
| BT-010 基础类型专用入口 | FT-024 ~ FT-037、FT-047、EB-007 ~ EB-014 | 返回值 / 入参特化、多参入口及单成员直接分派 |
| BT-011 非法位置编号拦截 | EB-001 ~ EB-006、EB-051、EB-053、EB-055 | 负数 / 越界 / 极值 / 跨桶及单成员直接路径的错号统一拦截 |
| BT-020 返回类型多段分派 | EB-054、EB-036 ~ EB-040 | 同返回类型跨桶与参数类型子段时逐段命中 |
| BT-012 空实例与参数不符拦截 | EB-015 ~ EB-026 | 实例为空、参数不符 |
| BT-013 重复调用状态一致 | EB-041 ~ EB-045 | 连续 / 交替 / 多实例 / 递归 |
| BT-014 多层对象关系下的方法发现一致性 | DF-001 | 三层继承链与同签名并存 |
| BT-015 共享行为约定的默认能力发现一致性 | DF-002 | 接口默认方法收录与覆写 |
| BT-016 泛型兼容适配动作的发现一致性 | DF-003 | 桥接 / 合成方法放开且两入口一致 |
| BT-017 并发首次定位同一类型的一致性 | DF-004 | 16 单元统一放行、索引与读写一致 |
| BT-018 并发多实例交替读写的一致性 | DF-005 | 8 单元 × 50 轮、多实例互不串扰 |
| BT-019 目标业务动作自身异常原样透出 | FT-045、FT-058、FT-059 | 运行时异常与 `Error` 三入口异常类型与消息与直接调用一致，不被包装 |
| BT-023 受检异常同样原样透出 | EB-062 | 两条路径均抛出同一受检异常实例，类型、消息与 `getCause()` 不变，无包装层 |
| BT-021 基本类型返回值零参定长入口 | FT-048 ~ FT-057、EB-056 ~ EB-061 | 8 类型两路径调用、与零长数组等价、跨类路由及参数个数 / 返回类型 / 空实例 / 越界边界 |
