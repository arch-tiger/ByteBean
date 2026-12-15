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
3. 查询：方法名 / 参数类型数组 / 返回类型 / 反射方法对象为 `null` 抛 `NullPointerException`；未命中、名与参数匹配但返回类型不符返回 `-1`；空字符串按未命中处理。
4. 调用：统一索引越界抛 `IllegalArgumentException`；基本类型参数为 `null`、目标实例为 `null` 抛 `NullPointerException`；目标方法自身抛出的异常原样透出，不包装、不转换。
5. 回退：字节码 invoker 创建失败或评分超阈值导致创建失败时回退 MethodHandle，调用方 API 不变；只有访问器最终创建失败或目标类无可访问方法时 `of()` 返回空 `Holder`。
6. 每个用例写明被测对象、前置条件、输入、预期输出、预期副作用、优先级与依据；新增用例在所属分组末尾顺延，废弃编号直接删除、不复用。

---

## 一、完整功能测试（FT-001 ~ FT-018）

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

---

## 二、极端边界测试（EB-001 ~ EB-007）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | 全部 `invoke*` 入口 | 任意有效聚合层实例 | 索引 `-1` | 抛 `IllegalArgumentException`，消息含 `-1` | 实例不变 | P0 | `【ai-访问器规范】`M-INV-01 |
| EB-002 | `invoke` | 方法数为 N 的聚合层实例 | 索引 `N` | 抛 `IllegalArgumentException`，不抛 `ArrayIndexOutOfBoundsException` | 实例不变 | P0 | 同上 |
| EB-003 | `indexOfNameAndParams` | 任意有效聚合层实例 | 参数类型数组为 `null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-004 | `indexOfNameAndParams` | 任意有效聚合层实例 | 名称为 `null`；另查空串 | `null` 抛 `NullPointerException`；空串返回 `-1` | 无 | P1 | `README`异常访问表 |
| EB-005 | `of` | 无 | 依次传 `null` / `int.class` / `String[].class` | `null` 抛 `NullPointerException`；primitive / 数组抛 `IllegalArgumentException` | 无 | P0 | `【ai-访问器规范】`§3.5 |
| EB-006 | `indexOfMethod` | 任意有效聚合层实例 | 传入 `null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-007 | `invoke` | 夹具 `TestMethodEntity` | 以 `null` 实例调用无参方法；再以有效实例向引用类型参数传 `null` | 空实例抛 `NullPointerException`；`null` 取值按目标方法自身语义处理，不引入额外异常；异常后再次正常调用仍正确 | 按方法语义改目标实例 | P1 | `README`异常访问表 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `MethodAccessorsTest` | `bytebean-core/src/test/java/.../core/MethodAccessorsTest.java` | FT-001 ~ FT-018 |
| `MethodAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-007 |

夹具归属：`fixtures/method/Method400Entity`、`Method401Entity` 为规模边界静态夹具；桥接方法使用 `BridgeEntity`；重载使用 `OverloadEntity`；三层同签名使用 `fixtures/resolver/ResolverDeepChildEntity`；其余复用 `fixtures/method/` 现有实体。

---

## 四、业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 按方法名或反射 `Method` 定位调用点 | FT-003 ~ FT-005、FT-011、FT-013 | 精确匹配；父子同签名各占一项 |
| 父类 private 与接口 default 方法调用 | FT-007、FT-008 | 按声明类路由到对应 owner |
| 框架重复获取访问器与回退 | FT-002、FT-015 | 缓存不承诺同一实例；回退不改变对外 API |
| 泛型桥接与合成方法发现 | FT-014 | 放开、可索引、可调用 |

### 业务测试点映射（BT → 用例）

依据 [`MethodAccessors业务测试分析文档.md`](./MethodAccessors业务测试分析文档.md)；`BT-001 ~ BT-013` 全部覆盖，新增 `BT-014`、`BT-015`。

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
| BT-011 空实例与空取值处理 | EB-007 | 空实例拒绝、空取值按方法语义处理 |
| BT-012 不支持的目标类型 | EB-005 | `null` / 基础类型 / 数组 |
| BT-013 按方法对象本身精确查询位置 | FT-013、EB-006 | 反射对象精确匹配；被子类覆写的父类方法对象同样查到独立索引 |
| BT-014 编译器合成与桥接方法的发现与调用 | FT-014 | 桥接与真实方法各占索引、均可调用 |
| BT-015 访问实现回退与最终失败 | FT-015 | 字节码失败 / 评分超阈值回退 MethodHandle，最终失败空 Holder |
