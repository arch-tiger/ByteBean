# MethodAccessors 测试用例

> 本文档是 `MethodAccessors` 聚合层的用例来源，预期只取自 [`../../../README.md`](../../../README.md#方法访问范围)、[`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) 与 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md)；不得以当前实现或既有测试反向改写契约。
> 类名、包路径、镜像拆分按 [`../../工程规范.md`](../../工程规范.md) 执行；代码编号与断言以本文档为准。本文档只承载 `FT` / `EB` 用例。

---

## 〇、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【成员访问范围·方法】` | README「方法访问范围」表格行 |
| `【ai-访问器规范】` | 方法域索引、路由、回退与异常映射（§3.2） |
| `【公开 API】` | `MethodAccessors` / `MethodInvoker` 公开签名与 Javadoc |
| `【本文档约定】` | README 与设计规范未约束的测试层可判定口径 |

**核心口径（纠正旧版）**：
1. 聚合层解析目标类 + 继承链 + 接口默认方法，由 `MethodGroup.of` 按声明类分组（子类在前、父类在后），同类内按参数个数分桶（0 参 → 1 参 → … → 5 参 → 其余）、各桶再按类型权重排序分配统一索引；基础 `MethodInvoker` 只接受声明类局部索引，路由时完成统一索引 → 声明类 + 局部索引转换。
2. 当前类 / 父类全部权限实例方法、接口默认方法可索引、可调用；`static`、`Object` / `Record` 声明的方法排除；synthetic 与桥接方法**放开、可索引、可调用**；子类自行覆写的根类型方法按普通方法处理；`final` / `abstract` / `native` 不做额外过滤。
3. 查询：方法名 / 参数类型数组 / 返回类型 / 反射方法对象为 `null` 抛 `NullPointerException`；未命中、名与参数匹配但返回类型不符返回 `-1`；空字符串按未命中处理。`indexOfName` 只按名称命中统一索引中首个同名方法，不约束参数与返回类型；`memberNameOf` 为其反查（索引 → 方法名），越界抛 `IllegalArgumentException`，消息取 `Invalid method index: <index>`。
4. 调用：统一索引越界抛 `IllegalArgumentException`；基本类型参数为 `null`、目标实例为 `null` 抛 `NullPointerException`；目标方法自身抛出的异常（含受检异常）原样透出，不包装、不转换。
5. 回退：字节码 invoker 创建失败或评分超阈值导致创建失败时回退 MethodHandle，调用方 API 不变；只有访问器最终创建失败或目标类无可访问方法时 `of()` 返回空 `Holder`。
6. 每个用例写明被测对象、前置条件、输入、预期输出、预期副作用、优先级与依据；新增用例在所属分组末尾顺延，废弃编号直接删除、不复用。

---

## 一、完整功能测试（FT-001 ~ FT-020）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `MethodAccessors.of` | 夹具 `TestMethodEntity` 含实例方法 | `of(TestMethodEntity.class)` | 返回非空 `Holder<MethodAccessors>`，`isEmpty()` 为 false | 无 | P0 | `【公开 API】` |
| FT-002 | `MethodAccessors.of` | 同一目标类 | 连续两次 `of(TestMethodEntity.class)` | 两次均非空，索引与调用结果一致；不承诺同一实例 | 缓存状态可变，语义不变 | P0 | `README`缓存语义 |
| FT-003 | `indexOfNameAndParams` | 夹具含 `add(int,int)` | `indexOfNameAndParams("add", int.class, int.class)` | 返回 ≥ 0 的统一索引 | 无 | P0 | `【公开 API】` |
| FT-004 | `indexOfNameAndParams` | 夹具含 `add` 但无包装类型重载 | 以 `(Integer,Integer)` 查询 | 返回 `-1` | 无 | P0 | `【公开 API】` |
| FT-005 | `indexOfMethod` | 夹具 `TestMethodEntity` 含 `getValue()` | 取反射 `Method` 对象查询 | 返回 ≥ 0 且等于 `indexOfNameAndParams("getValue")` | 无 | P0 | `【ai-访问器规范】`M-INV-05 |
| FT-006 | `invoke` | 夹具 `RouteChildEntity` 含 `childPublic()` | 查索引后调用 | 返回 `"child-public"` | 无 | P0 | `【成员访问范围·方法】`当前类 |
| FT-007 | `invoke` | 夹具 `RouteChildEntity extends RouteParentEntity` | 分别查 `parentPrivate()` / `parentProtected()` 索引并调用 | 命中父类方法本体，分别返回 `"parent-private"` / `"parent-protected"` | 无 | P0 | `【ai-访问器规范】`M-INV-04 |
| FT-008 | `invoke` | 夹具 `DefaultMethodImplEntity` | 查 `defaultMethod` 索引并调用 | 命中接口默认方法体，返回值与直接调用一致 | 无 | P0 | `【成员访问范围·方法】`接口默认方法 |
| FT-009 | `invoke1` + `invoke` | 夹具含 `setValue(int)` / `getValue()` | `invoke1(setIndex, entity, 11)` 后 `invoke(getIndex, entity)` | 返回 `11` | 按方法语义改目标实例 | P0 | `【公开 API】` |
| FT-010 | `MethodAccessors.of` + 调用 | `Method400Entity` / `Method401Entity`（规模边界两侧夹具） | `of(clazz)` 后按首 / 末方法索引调用 | 两侧均返回非空 Holder；首 / 末方法分别返回 `"v0"` / `"v" + (N-1)`；规模不改变调用语义 | 无 | P2 | `【ai-访问器规范】`§3.2 |
| FT-011 | 按名查询 + `invoke` | 夹具 `SameSignatureChildEntity` | 按名查询同签名方法并调用 | 命中子类覆写版本，而非父类版本 | 按实现改目标实例 | P0 | `【成员访问范围·方法】`同签名并存条款 |
| FT-012 | `invoke` | 夹具 `ConcreteModifierEntity` | 分别查 `finalMethod` / `abstractMethod` / `nativeMethod` 索引并调用（native 仅断言索引） | 三类均查到有效索引；final 调用成功；abstract 分派到具体子类实现；对外行为与直接调用一致 | 按实现改目标实例 | P1 | `【成员访问范围·方法】`final / abstract / native 不额外过滤 |
| FT-013 | `indexOfMethod` | 夹具 `SameSignatureChildEntity extends MethodParentEntity` | 分别以子类 / 父类 `parentPublic` 方法对象查询 | 子类对象返回 ≥ 0 且等于按名查询；父类对象返回另一有效索引 | 无 | P0 | `【ai-访问器规范】`M-INV-05 |
| FT-014 | `indexOfNameAndParams` + `invoke` | 夹具 `BridgeEntity`（真实 `apply(String)` 与桥接 `apply(Object)`） | 分别以 `String.class` / `Object.class` 查询并调用 | 两者均返回 ≥ 0 的有效索引、各占一项；调用各自命中对应实现；真实方法返回入参字符串长度；两路径结论一致 | 无 | P1 | `【成员访问范围·方法】`synthetic / 桥接放开 |
| FT-015 | `MethodAccessors.of` + `invoke` | 字节码 invoker 创建失败或评分超阈值的目标类 | `of(targetClass)` 后按索引调用 | 回退到 MethodHandle，返回非空 Holder，调用与直接调用结果一致；调用方 API 不变；若最终创建失败则返回空 Holder | 按方法语义改目标实例 | P1 | `README`回退与空 Holder 条款 |
| FT-016 | `indexOfNameAndReturnType` | 夹具含 `getValue()` 返回 `String` | 以正确名参、错误返回类型 `int.class` 查询；再以 `String.class` 查询 | 前者返回 `-1`；后者返回 ≥ 0 | 无 | P0 | `README`异常访问表 |
| FT-017 | `indexOfNameAndParams` + `invoke` | 夹具 `OverloadEntity`（`process(int)` / `process(String)` / `process(int, String)`） | 分别按三种参数签名查询并调用 | 三个索引均 ≥ 0 且互不相同；按参数类型精确命中各自重载，调用返回对应重载结果；查询另一参数类型组合返回 `-1` | 按方法语义改目标实例 | P0 | `【ai-访问器规范】`§2.3 按名与按签名匹配口径 |
| FT-018 | `indexOfNameAndParams` / `indexOfMethod` | 夹具 `ResolverDeepChildEntity`（三层继承，三层各声明同签名方法 `getValue`） | 按名查询该方法；再分别以三层各自声明的 `Method` 对象查询 | 按名命中最新声明（统一索引最小者）；三个 `Method` 对象各返回互不相同的有效索引，且按名索引等于最新声明对应的索引 | 无 | P0 | `【成员访问范围·方法】`同签名并存条款 + `【ai-访问器规范】`§2.3 |
| FT-019 | `indexOfName` | 夹具 `OverloadEntity`（`process(int)` / `process(String)` / `process(int, String)`） | 以 `"process"` 查询；再以不存在的方法名查询 | 前者返回 ≥ 0，且等于统一索引最小的同名重载的索引（与 `indexOfNameAndParams` 对该签名查询的结果一致）；后者返回 `-1` | 无 | P0 | `【ai-访问器规范】`§2.3 名称维度 |
| FT-020 | `memberNameOf` | 夹具 `ResolverDeepChildEntity`（三层各声明同签名 `getValue`）与 `OverloadEntity` | 遍历统一索引逐个反查方法名，再用名称回查；对同名重载另按 `indexOfMethod` 比对 | 每个索引反查到的名称与该方法声明名一致；`indexOfName(memberNameOf(i))` 等于该名称的首个统一索引（≤ `i`）；反查不改变索引空间与调用结果 | 无 | P0 | `【ai-访问器规范】`M-INV-10 |

---

## 二、极端边界测试（EB-001 ~ EB-019）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | 全部 `invoke*` 入口 | 任意有效聚合层实例 | 索引 `-1` | 抛 `IllegalArgumentException`，消息含 `-1` | 实例不变 | P0 | `【ai-访问器规范】`M-INV-01 |
| EB-002 | `invoke` | 方法数为 N 的聚合层实例 | 索引 `N` | 抛 `IllegalArgumentException`，不抛 `ArrayIndexOutOfBoundsException` | 实例不变 | P0 | 同上 |
| EB-003 | `indexOfNameAndParams` | 任意有效聚合层实例 | 参数类型数组为 `null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-004 | `indexOfNameAndParams` | 任意有效聚合层实例 | 名称为 `null`；另查空串 | `null` 抛 `NullPointerException`；空串返回 `-1` | 无 | P1 | `README`异常访问表 |
| EB-005 | `of` | 无 | 依次传 `null` / `int.class` / `String[].class` | `null` 抛 `NullPointerException`；primitive / 数组抛 `IllegalArgumentException` | 无 | P0 | `【ai-访问器规范】`§3.5 |
| EB-006 | `indexOfMethod` | 任意有效聚合层实例 | 传入 `null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-007 | `invoke` | 夹具 `TestMethodEntity` | 以 `null` 实例调用无参方法；再以有效实例向引用类型参数传 `null` | 空实例抛 `NullPointerException`；`null` 取值按目标方法自身语义处理，不引入额外异常；异常后再次正常调用仍正确 | 按方法语义改目标实例 | P1 | `README`异常访问表 |
| EB-008 | `indexOfName` | 任意有效聚合层实例 | 名称为 `null`；空串；另一端仅大小写不同的名称 | `null` 抛 `NullPointerException`（消息 `methodName must not be null`）；空串与大小写不符均返回 `-1`，不抛异常 | 无 | P1 | `README`异常访问表 + `【ai-访问器规范】`§2.3 |
| EB-009 | `memberNameOf` | 方法数为 N 的聚合层实例 | 索引 `-1` 与 `N` | 均抛 `IllegalArgumentException`，消息为 `Invalid method index: <index>`；不抛 `ArrayIndexOutOfBoundsException` | 实例不变 | P1 | `【ai-访问器规范】`M-INV-10 |
| EB-010 | `invoke` | 夹具 R 的 `boomRuntime()` 抛 `BusinessBoomException`、`boomError()` 抛 `BusinessBoomError` | 分别按统一索引调用 | 均直接抛出原异常实例，类型与消息与直接调用一致，`getCause()` 为 `null`；`Error` 不被转为 `RuntimeException` | 方法体副作用按原实现发生 | P1 | `README`异常访问表 + `【ai-访问器规范】`M-INV-06 |
| EB-011 | `invoke` | 夹具 R 的 `boomChecked()` 声明并抛出受检异常 `BusinessCheckedException`（复用同一实例） | 按统一索引调用 | 直接抛出该 `BusinessCheckedException` 实例（与夹具暴露的实例同一），类型与消息 `checked-boom` 不改写，`getCause()` 为 `null`；不出现 `RuntimeException` 包装层 | 目标方法不返回结果 | P1 | `README`异常访问表 + `【ai-访问器规范】`M-INV-06 |
| EB-012 | `of` / `invoke` / `intInvoke` | 夹具 `ArrayListChildMethodEntity`（继承 `ArrayList`，含自身 public 字段与方法） | 取访问器后按名查询 `size`、`get(int)`、`ownValue`，再查 `grow`、`newCapacity` | 继承的 public 方法均可调用：`size` 返回 1、`get(0)` 返回首元素、`ownValue` 返回 3；非 public 方法 `grow`、`newCapacity` 不入索引，按名查询返回 `-1` | 仅读操作 | P0 | `README`成员访问范围 + `【ai-访问器规范】`§2.2 |
| EB-013 | `of` / `invoke2` / `intInvoke` | 夹具 `HashMapChildMethodEntity`（继承 `HashMap`） | `put(k,v)`、`get(k)`、`size()`、`ownTag()`，并逐索引反查成员名 | 经 `publicLookup` 回退完成读写：`put` 返回 `null`、`get` 返回 `v`、`size` 返回 1；统一索引连续，`[0, N)` 内每个索引均可反查名称 | 目标映射按调用写入 | P0 | `README`成员访问范围 + `【ai-访问器规范】`§2.2 |
| EB-014 | `of` / `invoke` / `invoke1` | 夹具 `ThreadChildMethodEntity`（继承 `Thread`） | 调用 `ownLabel()`、`getName()`、`setName(String)` | 继承的 public 方法与 `final` 方法均可调用，`setName` 后 `getName` 返回新名称 | 目标线程名称被改写 | P0 | `README`成员访问范围 + `【ai-访问器规范】`§2.2 |
| EB-015 | `of` | JDK 公开类 `String`、`ArrayList`、`Runnable` | 取访问器后调用 `length()`，并查 `Runnable` 的 `toString` | 三者均返回非空 Holder（只保留 public 方法）；`length()` 返回 3；`Runnable` 的 `toString` 由 `Object` 声明，不入索引，返回 `-1` | `String` 无副作用 | P1 | `README`成员访问范围 |
| EB-016 | `of` | lambda 隐藏类；普通 Bean `MethodEntity` | 对隐藏类取访问器；对普通 Bean 取字节码基础 invoker 与聚合访问器 | 隐藏类返回空 Holder，不抛访问异常；普通 Bean 的字节码基础 invoker 非 `null`，聚合访问器可查到 `getInt` | 无 | P0 | `README`异常访问表（`of()` 行）+ `【ai-访问器规范】`§5 |
| EB-017 | `of` / `invoke` / `invoke1` / `invoke2` / `intInvoke` / `memberNameOf` | 夹具 `JdkChildArrayListDtoEntity`、`JdkChildHashMapDtoEntity`、`JdkChildThreadDtoEntity`（继承 JDK 公开类并含自有 `label` 字段与 getter / setter） | 分别取三者访问器；调用自有 `setLabel` / `getLabel`；调用继承的 `size` / `put` / `getName` / `setName`；反查全部统一索引 | 三者均不抛 `IllegalStateException`；自有 getter / setter 可调用；继承的 public 方法可调用；非 public 方法（`grow`）不入索引；统一索引连续 | 无 | P0 | `README`成员访问范围 + `【ai-访问器规范】`§2.2、§5 |
| EB-018 | `intInvoke` 零参入口 | 通过反射注入计数型 `RawMethodInvoker`（`Proxy` 记录调用次数，零参与变长分别计数） | 调用 `intInvoke(0, instance)` | 返回基础层返回值；基础层零参入口计数为 1，变长入口计数为 0（不经公开接口默认方法 → 聚合层变长入口的二次路径） | 无 | P1 | `【ai-访问器规范】`M-INV-09 |
| EB-019 | 接口分层 | `MethodAccessors`、`RawMethodInvoker`、`MethodHandleInvoker`、字节码生成类 | 检查接口可赋值关系，并取 `MethodEntity` 的字节码基础 invoker | `MethodAccessors` 可赋给 `MethodInvoker`；基础实现与 `RawMethodInvoker` 均不可赋给 `MethodInvoker`；生成类只实现机制接口 | 无 | P1 | `【ai-访问器规范】`M-INV-10 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `MethodAccessorsTest` | `bytebean-core/src/test/java/.../core/MethodAccessorsTest.java` | FT-001 ~ FT-020 |
| `MethodAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-019 |

夹具归属：`fixtures/method/Method400Entity`、`Method401Entity` 为规模边界静态夹具；桥接方法使用 `BridgeEntity`；重载使用 `OverloadEntity`；三层同签名使用 `fixtures/resolver/ResolverDeepChildEntity`；其余复用 `fixtures/method/` 现有实体。名称维度与反查用例（FT-019、FT-020、EB-008、EB-009）复用上述 `OverloadEntity` 与 `ResolverDeepChildEntity`，不新增夹具。

---

## 四、业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 按方法名或反射 `Method` 定位调用点 | FT-003 ~ FT-005、FT-011、FT-013 | 精确匹配；父子同签名各占一项 |
| 父类 private 与接口 default 方法调用 | FT-007、FT-008 | 按声明类路由到对应 owner |
| 框架重复获取访问器与回退 | FT-002、FT-015 | 缓存不承诺同一实例；回退不改变对外 API |
| 泛型桥接与合成方法发现 | FT-014 | 放开、可索引、可调用 |

### 业务测试点映射（BT → 用例）

依据 [`MethodAccessors业务测试分析文档.md`](./MethodAccessors业务测试分析文档.md)；`BT-001 ~ BT-013` 全部覆盖，新增 `BT-014` ~ `BT-020`。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 按目标类型取得访问器并调用 | FT-001、FT-006 ~ FT-009 | 取得访问器、查询编号、调用闭环 |
| BT-002 名称与参数类型精确查询 | FT-003 ~ FT-005、FT-016 ~ FT-018 | 精确匹配、未命中与返回类型不符返回 `-1`；同名重载与三层同签名各自定位 |
| BT-003 继承链与接口默认统一空间 | FT-007、FT-008 | 父类与接口默认方法调用 |
| BT-004 父子同签名方法的位置归属 | FT-011、FT-013、FT-018 | 父子声明各占一份，按名命中子类声明；三层同签名逐层各占一项 |
| BT-005 不参与方法查询落空（仅 static、根类型与记录类型声明方法） | FT-004、`MethodInvoker测试用例.md` FT-012 ~ FT-015 | 排除口径以 README 为准；覆写版本按普通方法处理 |
| BT-006 只读 / 仅声明 / 本地实现方法调用 | FT-012 | 三类方法经统一索引收录并可调用 |
| BT-007 基础类型专用入口调用 | FT-009 | 特化 API 经统一索引 |
| BT-008 大规模方法集等价调用 | FT-010 | 规模边界两侧调用正确 |
| BT-009 同一目标类型访问器复用 | FT-002 | 缓存语义 |
| BT-010 非法位置编号与参数不符 | EB-001 ~ EB-004、EB-006 | 索引负数 / 越界、`null` 入参、空名称 |
| BT-011 空实例与空取值处理 | EB-007、EB-010、EB-011 | 空实例拒绝、空取值按方法语义处理；目标方法自身的运行时异常、`Error` 与受检异常均原样透出 |
| BT-012 不支持的目标类型 | EB-005 | `null` / 基础类型 / 数组 |
| BT-013 按方法对象本身精确查询位置 | FT-013、EB-006 | 反射对象精确匹配；被子类覆写的父类方法对象同样查到独立索引 |
| BT-014 编译器合成与桥接方法的发现与调用 | FT-014 | 桥接与真实方法各占索引、均可调用 |
| BT-015 访问实现回退与最终失败 | FT-015 | 字节码失败 / 评分超阈值回退 MethodHandle，最终失败空 Holder |
| BT-016 名称视图与索引反查 | FT-019、FT-020、EB-008、EB-009 | 只按名称定位（不关心重载）与索引反查名称互逆，支撑消费方自建「名称 → 索引」表；名称非法与反查越界按统一口径拒绝 |
| BT-017 未开放模块与 JDK 公开类的回退访问 | EB-012 ~ EB-017 | 继承 `ArrayList` / `HashMap` / `Thread` 或直接以 JDK 公开类为目标时，只索引 public 方法并经 `publicLookup` 句柄调用；非 public 方法不入索引 |
| BT-018 整体不可访问的目标类型 | EB-016 | 隐藏类返回空 Holder，不抛访问异常；普通 Bean 仍走字节码路径 |
| BT-019 访问器分层与零参直达 | EB-018、EB-019 | 公开接口与机制接口不互相继承；零参定长入口只进入基础层一次，不回落聚合层变长入口 |
| BT-020 缓存分层与生命周期 | CL-001 ~ CL-005 | 热点类命中 L1 且身份稳定；L1 条目数不超过 `L1_MAXIMUM_SIZE`；L1 淘汰后类可卸载；并发首次构建只生成一个隐藏类（见 [`访问器缓存分层测试用例.md`](./访问器缓存分层测试用例.md)） |
