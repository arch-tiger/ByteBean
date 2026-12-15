# ConstructorAccessors 测试用例

> 本文档是 `ConstructorAccessors` 聚合层的用例来源，预期只取自 [`../../../README.md`](../../../README.md#构造器访问范围)、[`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) 与 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md)；不得以当前实现或既有测试反向改写契约。
> 类名、包路径、镜像拆分按 [`../../工程规范.md`](../../工程规范.md) 执行；代码编号与断言以本文档为准。本文档只承载 `FT` / `EB` 用例。

---

## 〇、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【成员访问范围·构造器】` | README「构造器访问范围」表格行 |
| `【ai-访问器规范】` | 构造器域索引、查询、执行、回退与异常映射（§3.3） |
| `【公开 API】` | `ConstructorAccessors` 公开签名与 Javadoc |
| `【本文档约定】` | README 与设计规范未约束的测试层可判定口径 |

**核心口径（纠正旧版）**：
1. 聚合层对目标类自身声明的全部权限构造器建立索引，构造器不继承、无跨类路由；synthetic 与非 `static` 内部类构造器放开，内部类调用时多传外部类实例；父类、`abstract`、`enum` 构造器排除，后两者在 `of()` 阶段抛 `IllegalArgumentException`。
2. 索引来自 `resolveConstructors` 列表下标，同类内按声明顺序；无参创建入口按参数个数 0 定位构造器，与索引无关；无参构造器多传参数被忽略。
3. 查询入参为 `null` 抛 `NullPointerException`；未命中返回 `-1`；primitive 与包装类型不互相匹配。
4. 调用两路径异常已收敛（0.6.0）：引用类型不兼容均抛 `ClassCastException`、基本类型参数为 `null` 均抛 `NullPointerException`、带参构造器传 `null` 实参数组均抛 `NullPointerException`、构造器自身抛出的 `RuntimeException` 与 `Error` 原样透出。
5. 字节码 invoker 创建失败或评分超阈值导致创建失败时回退 MethodHandle，调用方 API 不变；只有访问器最终创建失败或目标类无可访问构造器时 `of()` 返回空 `Holder`。
6. 每个用例写明被测对象、前置条件、输入、预期输出、预期副作用、优先级与依据；新增用例在所属分组末尾顺延，废弃编号直接删除、不复用（`BT-004` 对应用例已删除）。

---

## 一、完整功能测试（FT-001 ~ FT-019）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `ConstructorAccessors.of` | 夹具 `TestConstructorEntity` 声明多个构造器 | `of(TestConstructorEntity.class)` | 返回非空 `Holder`（`isEmpty()` 为 false） | 无 | P0 | `【公开 API】` |
| FT-002 | `ConstructorAccessors.of` | 同一目标类 | 连续两次 `of(TestConstructorEntity.class)` | 两次均非空，索引与实例化结果一致；不承诺同一实例 | 缓存状态可变，语义不变 | P0 | `README`缓存语义 |
| FT-003 | `indexOfParams` | 夹具 `TestConstructorEntity` 含 `(int)` | `indexOfParams(int.class)` 后 `newInstance(index, 42)` | 返回 ≥ 0；实例 `int` 字段为 42 | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 |
| FT-004 | `indexOfConstructor` | 同上 | 取 `(int)` 的 `Constructor` 对象查询 | 返回值与 `indexOfParams(int.class)` 相同且 ≥ 0 | 无 | P0 | `【ai-访问器规范】`C-INV-01 |
| FT-005 | `newInstance(int, Object...)` 与 `newInstance()` | 夹具含无参、`(int)`、`(int,long)`、`(String)` 构造器 | 分别按索引实例化，并调用 `newInstance()` 与 `newInstance(0, "ignored", 123)` | 各构造器实例字段正确；后两者均成功且无参多传参数被忽略 | 只创建新实例 | P0 | `README`异常访问表 + C-INV-05 |
| FT-006 | `ConstructorAccessors.of` + `newInstance` | 夹具构造器数量在常规范围 | `of(...)` 后实例化若干构造器 | 返回非空 Holder；实例化成功；字节码创建失败或评分超阈值时回退 MethodHandle，调用方 API 不变 | 只创建新实例 | P1 | `README`回退条款 |
| FT-007 | `ConstructorAccessors.of` + `newInstance` | 夹具 `ConstructorOverThresholdEntity`（构造器数量较多） | `of(...)` 后实例化若干构造器 | 返回非空 Holder；调用正常；规模不改变索引空间与调用语义 | 只创建新实例 | P1 | `README`回退条款 |
| FT-008 | 两条实现路径 | 夹具 `TestConstructorEntity` | 对同一批构造器分别经两路径实例化并对比字段 | 字段值完全一致（README 明列的路径差异只出现在异常入口，不在正常实例化结果） | 只创建新实例 | P0 | `【ai-访问器规范】`INV-03 |
| FT-009 | `ConstructorAccessors.of` | `ResolverAbstractEntity` | `of(ResolverAbstractEntity.class)` | 抛 `IllegalArgumentException`，消息含 `abstract class has no usable constructor` | 无 | P0 | `【成员访问范围·构造器】`abstract 行 |
| FT-010 | `ConstructorAccessors.of` | `ResolverEnumFixture` | `of(ResolverEnumFixture.class)` | 抛 `IllegalArgumentException`，消息含 `enum instantiation is forbidden by JVM` | 无 | P0 | `【成员访问范围·构造器】`enum 行 |
| FT-020 | `ConstructorAccessors.of` | `ResolverTargetInterfaceFixture`（接口） | `of(ResolverTargetInterfaceFixture.class)` | 抛 `IllegalArgumentException`，消息含 `interface has no usable constructor`，不含 `abstract class` 措辞 | 无 | P0 | `【成员访问范围·构造器】`接口行 + `【ai-规范】`§3.4.1 |
| FT-011 | `indexOfParams` + 统一索引 `newInstance` | 夹具 `ConstructorVisibilityEntity` | 按四种可见性构造器参数类型分别查询并实例化 | 四种均返回有效索引并成功创建；实例字段由所选构造器决定 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类全部权限 |
| FT-012 | `indexOfParams` + `newInstance` | 夹具 `ConstructorVarargsEntity` | 以 `String[].class` 查询，再按展开的多个 `String.class` 查询，并按数组实例化 | 数组类型查询返回有效索引；展开查询返回 `-1`；实例化后数组内容正确 | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 |
| FT-013 | `newInstance` | 夹具含基本类型与包装类型参数构造器 | 双向传值：基本参数传包装值、包装参数传基本值 | 两种方向均成功，字段值与传入值一致 | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 |
| FT-014 | `indexOfParams` + `newInstance` | 夹具 `ConstructorOuterEntity.ConstructorInnerEntity`（非静态内部类） | 按「外部实例类型 + 内部类参数类型」查询，再 `newInstance(index, outer, 7)` | 返回 ≥ 0 的有效索引（非 `-1`）；实例化成功，`getInnerValue()` 为 7；两路径一致 | 只创建新实例 | P0 | `【成员访问范围·构造器】`synthetic / 非静态内部类放开 |
| FT-015 | `ConstructorAccessors.of` + `indexOfParams` | 夹具 `ConstructorParentEntity` / `ConstructorChildEntity` | 在子类访问器上按父类构造器参数类型查询 | 返回 `-1`；清单只含子类自身声明的构造器 | 无 | P0 | `【成员访问范围·构造器】`父类行 |
| FT-016 | `indexOfConstructor` | 两个类均声明 `(int)` 构造器 | 分别以两个类的 `(int)` 构造器对象查询目标类访问器 | 目标类自身对象返回 ≥ 0 且等于 `indexOfParams(int.class)`；外部类对象返回 `-1` | 无 | P0 | `【ai-访问器规范】`C-INV-01 |
| FT-017 | `ConstructorAccessors.of` | 模块未开放 / 无反射授权的目标类 | `of(targetClass)` 并尝试按索引实例化 | 字节码创建失败或评分超阈值时回退 MethodHandle，返回非空 Holder 且 API 不变；handle 路径也失败而最终创建失败时返回空 `Holder`（`isEmpty()` 为 true），不抛访问受限异常 | 无实例产生 | P1 | `README`回退与空 Holder 条款 |
| FT-018 | `indexOfParams` + `newInstance` | 夹具 `ConstructorAllTypesEntity`（同时含 0～5 参、且同参数个数下多种参数类型的构造器） | 按参数个数 0 / 1 / 2 / 3 各取一个构造器查询并实例化，其中 2 参另取参数顺序颠倒的两个构造器 | 各参数个数的构造器分别命中不同索引且与 `indexOfConstructor` 一致；`(int, String)` 与 `(String, int)` 命中不同索引、各自实例化后字段与参数一一对应；不因参数个数相同而串场 | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 按参数个数分桶查询 |
| FT-019 | `indexOfParams()`（零参重载） | 夹具 `ConstructorNoArgNotFirstEntity`（单参构造器在首位、无参构造器索引为 1） | 分别调用 `indexOfParams()` 与 `indexOfParams(new Class<?>[0])`，并据索引实例化 | 两者返回同一索引且等于无参构造器索引（非 0）；实例化后 `noArgUsed` 为 true | 只创建新实例 | P1 | `【ai-访问器规范】`C-INV-09 |

---

## 二、极端边界测试（EB-001 ~ EB-018）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | `newInstance(int, Object...)` | 夹具 `TestConstructorEntity` | 索引 `-1` | 抛 `IllegalArgumentException`，消息含 `-1` | 无实例 | P0 | `【ai-访问器规范】`C-INV-04 |
| EB-002 | 同上 | 夹具 `TestConstructorEntity` | 索引 `9999`（远超构造器数量） | 抛 `IllegalArgumentException` | 无实例 | P0 | 同上 |
| EB-003 | `indexOfParams` | 任意有效访问器 | `(Class<?>[]) null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-004 | `indexOfConstructor` | 任意有效访问器 | `(Constructor<?>) null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-005 | `of` | 无 | 依次传 `null` / `int.class` / `String[].class` | `null` 抛 `NullPointerException`；primitive / 数组抛 `IllegalArgumentException` | 无 | P0 | `【ai-访问器规范】`§3.5 |
| EB-006 | `indexOfParams` | 夹具不含 `(Integer)` 构造器 | 分别以 `int.class` / `Integer.class` 查询 | `int.class` 返回 ≥ 0；`Integer.class` 返回 `-1` | 无 | P1 | `【ai-访问器规范】`§3.3 |
| EB-007 | `indexOfParams` | 夹具 `TestConstructorEntity` | `new Class<?>[0]` | 返回无参构造器索引 `0` | 无 | P1 | `【ai-访问器规范】`§3.3 |
| EB-008 | 两条实现路径 `newInstance` | 夹具含 `(String)` 构造器 | 向引用类型参数传不兼容值 `123` | 两路径均抛 `ClassCastException`，无实例产生 | 无实例 | P1 | `README`异常访问表 |
| EB-009 | 两条实现路径 `newInstance` | 夹具含 `(int)` 构造器 | 向基本类型参数传 `null` | 两路径均抛 `NullPointerException`，无实例产生 | 无实例 | P1 | `README`异常访问表 |
| EB-010 | `indexOfParams` | 夹具 `ConstructorAllTypesEntity` | 查询该类不存在的参数个数与参数类型组合（如 `(long, long)`、`(int, int)`） | 均返回 `-1`，不抛异常；同参数个数的其它已有构造器索引不受影响 | 无 | P1 | `【ai-访问器规范】`§3.3 |
| EB-011 | `indexOfParams()`（零参重载） | 夹具 `ConstructorVarargsEntity`（仅 `(String...)` 与 `(int, String...)`） | 调用 `indexOfParams()` | 返回 `-1`，不抛异常；与 `indexOfParams(new Class<?>[0])` 结论一致 | 无 | P1 | `【ai-访问器规范】`C-INV-09 |
| EB-012 | 两条实现路径 `newInstance` / `newInstance()` | 夹具 `ConstructorThrowingEntity`（无参与 `(int)` 构造器均抛 `IllegalStateException`）、`ConstructorErrorEntity`（`(int)` 抛 `AssertionError`） | 分别经带参入口与零参入口创建 | 两路径均抛出构造器自身的 `IllegalStateException` / `AssertionError`，类型与消息不改写、不再包一层；`getCause()` 为 `null` | 无实例 | P1 | `README`异常访问表 + C-INV-06 |
| EB-013 | 两条实现路径 `newInstance` | 夹具 `ConstructorAllTypesEntity`（含 `(int)` 构造器） | 对 `(int)` 构造器传 `null` 实参数组 `newInstance(index, (Object[]) null)` | 两路径均抛 `NullPointerException`，无实例产生 | 无实例 | P1 | `README`异常访问表 |
| EB-014 | `of` / `indexOfParams` / `newInstance` | JDK 公开类 `String` | 取访问器后按无参与 `(String)` 参数类型查询并创建；再逐个核对非 public 构造器 | 返回非空 Holder，经 `publicLookup` 回退创建：无参得 `""`、`(String)` 得 `"abc"`；非 public 构造器均不入索引，按反射对象查询返回 `-1` | 无 | P0 | `README`成员访问范围 + `【ai-访问器规范】`§2.2 |
| EB-015 | `of` | JDK 公开类 `java.util.Collections`（唯一构造器为 private） | 取访问器 | 返回空 Holder，不抛访问异常 | 无 | P1 | `README`异常访问表（`of()` 行） |
| EB-016 | `of` | lambda 隐藏类 | 取访问器 | 返回空 Holder，不抛访问异常 | 无 | P1 | `README`异常访问表（`of()` 行） |
| EB-017 | `of` | `ResolverAbstractEntity`（abstract 类） | 连续两次取访问器 | 两次均抛 `IllegalArgumentException`，消息一致且含 `abstract class has no usable constructor`，但异常实例不同（分类结果可缓存，异常实例不复用） | 无 | P1 | `README`异常访问表（`of()` 行）+ `【ai-规范】`INV-09 |
| EB-018 | 接口分层 | `ConstructorAccessors`、`RawConstructorInvoker`、`ConstructorHandleInvoker`、`ConstructorByteCodeInvoker` | 检查接口可赋值关系 | `ConstructorAccessors` 可赋给 `ConstructorInvoker`；两类基础实现与 `RawConstructorInvoker` 均不可赋给 `ConstructorInvoker` | 无 | P1 | `【ai-访问器规范】`M-INV-10 |

---

## 三、用例归属与测试文件

| 测试文件 | 路径 | 承载用例 |
| :--- | :--- | :--- |
| `ConstructorAccessorsTest` | `bytebean-core/src/test/java/.../core/ConstructorAccessorsTest.java` | FT-001 ~ FT-019 |
| `ConstructorAccessorsBoundaryTest` | 同上目录（镜像） | EB-001 ~ EB-018 |

夹具归属：复用 `bytebean-core/src/test/java/.../fixtures/constructor/` 与 `fixtures/resolver/` 实体；非静态内部类构造器使用 `ConstructorOuterEntity.ConstructorInnerEntity`；FT-019 使用 `ConstructorNoArgNotFirstEntity`，EB-011 使用 `ConstructorVarargsEntity`。

---

## 四、业务场景映射

| 业务场景 | 对应用例 | 覆盖的对外契约 |
| :--- | :--- | :--- |
| 按参数类型或反射 `Constructor` 查找构造器 | FT-003、FT-004、FT-015、EB-006、EB-007 | 精确匹配；primitive 与包装类型不互通 |
| 容器重复获取访问器与规模差异 | FT-002、FT-006 ~ FT-008 | 缓存不承诺同一实例但语义不变；回退不改变对外 API |
| 配置校验 `abstract` / enum 类 | FT-009、FT-010 | 类级硬约束拒绝 |
| 非静态内部类与合成构造器 | FT-012 | 可索引、可创建，多传外部实例 |
| 引用类型不兼容 / 基本类型 `null` / `null` 实参数组 / 构造器自身异常 | EB-008、EB-009、EB-012、EB-013 | 收敛后两路径异常一致，构造器自身异常原样透出 |

### 业务测试点映射（BT → 用例）

依据 [`ConstructorAccessors业务测试分析文档.md`](./ConstructorAccessors业务测试分析文档.md)；逐条映射现行业务测试点，新增 `BT-014` 映射到 FT-017、`BT-015` 映射到 FT-019 / EB-011。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 按目标类型取得访问器并创建 | FT-001、FT-005 | 取得访问器、查询编号、创建闭环 |
| BT-002 当前类各权限构造器进入清单 | FT-011 | 四种可见性均可查询并创建 |
| BT-003 按参数类型列表精确查询 | FT-003、FT-004、FT-018、EB-006、EB-007、EB-010 | 精确匹配、按参数个数分桶不串场、空参数数组与不存在组合返回 `-1` |
| BT-005 参数自动拆装箱 | FT-013 | 基础 / 包装类型双向传值 |
| BT-006 合成与非静态内部类型构造器参与 | FT-014 | 索引放开、外部实例作为多出的参数 |
| BT-007 父类构造器查询落空 | FT-015 | 构造器不继承 |
| BT-008 无参构造器多传参数被忽略 | FT-005、EB-007 | 无参入口不校验数量 |
| BT-009 无参构造器的查询与创建 | FT-005、EB-007 | 无参构造器的查询与创建 |
| BT-010 同一目标类型访问器复用 | FT-002 | 缓存语义 |
| BT-011 非法位置编号与参数不符的拦截 | EB-001、EB-002、EB-008、EB-009、EB-012、EB-013 | 索引拦截与两路径一致的异常口径；构造器自身异常原样透出 |
| BT-012 不支持的目标类型 | EB-005 | `null` / 基础类型 / 数组 |
| BT-013 按构造器对象本身精确查询位置 | FT-016、EB-004 | 反射对象查询与按参数类型查询一致；声明类不同则落空 |
| BT-014 访问实现回退与最终失败 | FT-017 | 创建失败 / 评分超阈值回退，最终失败空 Holder |
| BT-015 无参构造器的零参查询重载 | FT-019、EB-011 | 零参重载与传零长数组结论一致；缺无参构造器返回 `-1`，不新增维度 |
| BT-016 未开放模块与整体不可访问 | EB-014 ~ EB-016 | JDK 公开类只索引 public 构造器并经 `publicLookup` 回退创建；构造器全非 public 的 JDK 类与隐藏类返回空 Holder |
| BT-017 不可构造类型的拒绝消息 | FT-009、FT-010、FT-020、EB-016 | 接口 / 抽象类 / 枚举三类目标在 `of()` 阶段被拒绝，消息按目标类实际形态给出准确类型措辞 |
