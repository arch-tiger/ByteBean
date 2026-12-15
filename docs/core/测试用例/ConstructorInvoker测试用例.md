# ConstructorInvoker 测试用例

> 本文档是 `ConstructorInvoker` / `ConstructorAccessors` 构造器实例化的用例来源，预期只取自 [`../../../README.md`](../../../README.md#构造器访问范围)、[`../规范/ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) 与 [`../规范/ai-ByteBeanMemberResolver设计规范.md`](../规范/ai-ByteBeanMemberResolver设计规范.md)；不得以当前实现或既有测试反向改写契约。
> 类名、包路径、镜像拆分按 [`../../工程规范.md`](../../工程规范.md) 执行；代码编号与断言以本文档为准。本文档只承载 `FT` / `EB` / `DF` 用例。

---

## 〇、公共约定

| 标注 | 含义 |
| :--- | :--- |
| `【成员访问范围·构造器】` | README「构造器访问范围」表格行 |
| `【ai-访问器规范】` | 构造器域索引、查询、执行、回退与异常映射（§3.3） |
| `【公开 API】` | `ConstructorInvoker` / `ConstructorAccessors` 公开签名与 Javadoc |
| `【本文档约定】` | README 与设计规范未约束的测试层可判定口径（消息格式、极值判等、镜像等价） |

**核心口径（纠正旧版）**：
1. 仅目标类自身声明的全部权限构造器进入索引；synthetic 构造器与非 `static` 内部类构造器**放开、可索引、可创建**，内部类调用时需多传一个外部类实例作为首参；父类构造器、`abstract` / `enum` 类构造器排除，后两者在 `of()` / 解析阶段抛 `IllegalArgumentException`。
2. 索引来自 `resolveConstructors(targetClass)` 列表下标，同类内按声明顺序；无参创建入口按参数个数 0 定位构造器，与索引无关。构造器不继承，无跨类路由。
3. 查询：参数类型数组 / 反射构造器为 `null` 抛 `NullPointerException`；未命中返回 `-1`；按参数类型序列与 `Constructor.equals` 精确匹配，`int` 与 `Integer` 互不匹配。
4. 调用：索引越界、参数数量不符抛 `IllegalArgumentException`；**无参构造器不校验数量，多传参数被忽略**；引用类型不兼容两路径均抛 `ClassCastException`；基本类型参数为 `null` 两路径均抛 `NullPointerException`；带参构造器传 `null` 实参数组两路径均抛 `NullPointerException`；**构造器自身抛出的 `RuntimeException` 与 `Error` 原样透出，ByteBean 不包装、不转换**。构造器域两条路径不再存在异常差异。
5. 回退：字节码 invoker 创建失败，或评分超阈值导致其创建失败时，回退到 MethodHandle 实现，调用方 API 不变；只有访问器最终创建失败或目标类无可访问构造器时，`of()` 才返回空 `Holder`。
6. 两条镜像路径编号相同、预期一致（0.6.0 起构造器域不再有 README 允许的异常差异）。优先级按类别固定：`FT` 主流程 P0，`EB` 边界与极值 P1，`DF` 见各例；预期副作用：查询无副作用，实例化只创建新实例，缓存 / 回退只改对外可观察状态。新增用例在所属分组末尾顺延，废弃编号直接删除、不复用。

---

## 一、测试夹具

夹具按 [`../../工程规范.md`](../../工程规范.md) 放在 `io.github.archtiger.bytebean.core.fixtures.constructor`，`public` 声明，禁止内联测试类。

| 夹具 | 描述 | 主要用途 |
| :--- | :--- | :--- |
| A `TestConstructorEntity` | 无参、9 个单参（8 基本类型 + `String` + `Integer`）、多参（2/3/4/8 参）构造器，参数写入同名字段 | 基础调用、查询、拆装箱、极值 |
| B `ConstructorVisibilityEntity` | 四种可见性、参数互异的构造器 | FT-006 ~ FT-009 |
| C `ConstructorParentEntity` / `ConstructorChildEntity` | 父类多构造器、子类自有构造器 | FT-016 不继承 |
| D `ConstructorVarargsEntity` | 可变参数构造器（按数组类型精确查询） | 查询与调用行为 |
| E `ConstructorOuterEntity.ConstructorInnerEntity` | 非静态内部类：反射参数含外部实例首参，构造器可索引、可创建 | FT-012、EB-018 |
| F `ConstructorOverThresholdEntity` | 构造器数量较多，用于规模边界行为验证 | FT-024、FT-028 |
| G `Constructor100Entity` | 单构造器接收 100 个 `int` 参数 | FT-023 多参数边界 |
| H `ResolverPrivateConstructorOnlyEntity` | 仅 private 无参构造器 | FT-009 |
| I `ResolverAbstractEntity` / `ResolverEnumFixture` | `abstract` / enum 类 | FT-017、FT-018、EB-033 |
| J `ConstructorNoArgNotFirstEntity` | 无参构造器声明在单参构造器之后 | FT-031 无参构造器位置无关 |
| K `ConstructorThrowingEntity` / `ConstructorErrorEntity` | 构造器体主动抛 `IllegalStateException` / `AssertionError` | EB-036、EB-037 异常原样透出 |

---

## 二、完整功能测试（FT-001 ~ FT-031）

### 2.1 查询契约与索引分配（FT-001 ~ FT-005）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-001 | `indexOfParams` | 夹具 A | 空参数类型数组查询 | 返回 `0`（夹具 A 的无参构造器声明在首位） | 无 | P0 | `【ai-访问器规范】`§3.3 |
| FT-002 | `indexOfParams` | 夹具 A | 查询 `(int.class, long.class)` | 返回 ≥ 0 | 无 | P0 | `【公开 API】` |
| FT-003 | `indexOfParams` | 夹具 A | 查询 `(long.class, int.class)`（顺序颠倒） | 返回 `-1` | 无 | P0 | `【ai-访问器规范】`§3.3 |
| FT-004 | `indexOfParams` | 夹具 A | 查询 `()`/`(int)`/`(long)`/`(String)`/`(int,long)`/`(int,String)` | 各返回 ≥ 0 且互不相同 | 无 | P0 | `【ai-访问器规范】`C-INV-01 |
| FT-005 | `indexOfParams` | 夹具 A | 查询不存在的 `Runnable.class` | 返回 `-1`，不抛异常 | 无 | P0 | `【公开 API】` |

### 2.2 当前类全部权限构造器（FT-006 ~ FT-009）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-006 | 两条镜像路径 `newInstance` | 夹具 B | 取 `public` 构造器索引并实例化 | 索引 ≥ 0；实例非空，标记字段为传入值 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类 public |
| FT-007 | 两条镜像路径 `newInstance` | 夹具 B | 取 `protected` 构造器索引并实例化 | 同上 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类 protected |
| FT-008 | 两条镜像路径 `newInstance` | 夹具 B | 取包私有构造器索引并实例化 | 同上 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类包私有 |
| FT-009 | 两条镜像路径 `newInstance` | 夹具 B / H | 取 `private` 构造器索引并实例化 | 索引 ≥ 0；实例非空 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类 private |

### 2.3 可变参数、合成与内部类构造器（FT-010 ~ FT-012）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-010 | `indexOfParams` | 夹具 D | 以 `String[].class` 查询 | 返回 ≥ 0 的有效索引；按声明参数类型精确匹配，不展开为多个参数 | 无 | P0 | `【ai-访问器规范】`§3.3 |
| FT-011 | 两条镜像路径 `newInstance` | 夹具 D | 用数组参数实例化 | 实例化成功，构造器接收到数组内容 | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 |
| FT-012 | 两条镜像路径 `newInstance` | 夹具 E（非静态内部类 `ConstructorInnerEntity`） | 以外部实例作为多出的首参，再传内部类声明参数：`newInstance(index, outer, 7)` | `indexOfParams(ConstructorOuterEntity.class, int.class)` 返回 ≥ 0；实例化成功，`getInnerValue()` 为 7；两路径结果一致 | 只创建新实例 | P0 | `【成员访问范围·构造器】`synthetic / 非静态内部类构造器放开 |

### 2.4 无参构造器与 `newInstance()`（FT-013 ~ FT-015）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-013 | `indexOfParams` | 夹具 A | 查询 `()` | 返回 `0` | 无 | P0 | `【ai-访问器规范】`§3.3 |
| FT-014 | `newInstance(int, Object...)` 与 `newInstance()` | 夹具 A | `newInstance()`；再以索引 0 调用 `newInstance(0, "ignored", 123)` | 两者均成功创建实例、字段为默认值；**无参构造器不校验数量，多传参数被忽略** | 只创建新实例 | P0 | `README`异常访问表 + `【ai-访问器规范】`C-INV-05 |
| FT-015 | `newInstance()` | 夹具 D（无无参构造器） | 直接调用 `newInstance()` | 目标类不存在无参构造器：抛 `IllegalArgumentException`，消息形如 `No no-arg constructor: <目标类全限定名>`，不产生实例 | 无实例产生 | P0 | `README`异常访问表 + `【ai-访问器规范】`C-INV-02 |

### 2.5 构造器不继承（FT-016）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-016 | `ConstructorAccessors.indexOfParams` | 夹具 C | 在子类上查询父类独有构造器的参数类型 | 返回 `-1`；索引只含子类自身声明的构造器 | 无 | P0 | `【成员访问范围·构造器】`父类行 |

### 2.6 类级硬约束拒绝（FT-017 ~ FT-018）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-017 | `ConstructorAccessors.of` | 夹具 I（`abstract` 类） | `of(ResolverAbstractEntity.class)` | 抛 `IllegalArgumentException`，不返回访问器 | 无 | P0 | `【成员访问范围·构造器】`abstract 行 |
| FT-018 | `ConstructorAccessors.of` | 夹具 I（enum 类） | `of(ResolverEnumFixture.class)` | 抛 `IllegalArgumentException` | 无 | P0 | `【成员访问范围·构造器】`enum 行 |

### 2.7 自动拆装箱与参数传递（FT-019 ~ FT-022）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-019 | 两条镜像路径 `newInstance` | 夹具 A | 向基本类型构造器传对应包装类型值 | 实例化成功，字段为拆箱后的值 | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 |
| FT-020 | 两条镜像路径 `newInstance` | 夹具 A | 向 `(String)` / `(Integer)` 构造器传引用值 | 实例化成功，字段与传入值相等 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类全部权限 |
| FT-021 | 两条镜像路径 `newInstance` | 夹具 A | 对 9 个单参构造器逐一实例化并读 getter | 每个均成功，字段值与传入值一致 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类全部权限 |
| FT-022 | 两条镜像路径 `newInstance` | 夹具 A | 调用 3 参 / 4 参 / 8 参构造器 | 实例化成功，全部字段值与传入值一致 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类全部权限 |

### 2.8 参数规模与回退语义（FT-023 ~ FT-024）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-023 | 两条镜像路径 `newInstance` | 夹具 G（100 参数） | 传入 1..100 共 100 个参数 | 实例化成功，`sum` 为 5050 | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 |
| FT-024 | `ConstructorAccessors.of` | 夹具 F（构造器数量较多） | 经聚合层实例化若干构造器 | 返回非空 Holder；各构造器均成功，对外行为一致；评分超阈值时回退 MethodHandle，调用方 API 不变 | 只创建新实例 | P1 | `README`回退条款 |

### 2.9 策略选择与缓存（FT-025 ~ FT-028）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-025 | `ConstructorAccessors.of` | 夹具 A | 连续两次 `of(A)` | 均返回非空 Holder，索引与实例化结果一致；不承诺同一实例 | 缓存状态可变，语义不变 | P0 | `README`缓存语义 |
| FT-026 | 两条镜像路径 | 夹具 A | 对同一批构造器分别实例化 | 实例字段完全一致 | 只创建新实例 | P0 | `【ai-访问器规范】`INV-03 |
| FT-027 | `ConstructorAccessors.of` | 夹具 A | `of(A)` 后经其 `newInstance` 实例化 | 返回非空 Holder；实例化成功；字节码创建失败或评分超阈值时回退 MethodHandle，对外行为一致 | 只创建新实例 | P1 | `README`回退条款 |
| FT-028 | `ConstructorAccessors.of` | 夹具 F | `of(F)` 后经其 `newInstance` 实例化 | 返回非空 Holder；规模变化不改变索引空间、查询与调用语义 | 只创建新实例 | P1 | `README`回退条款 |

### 2.10 重复创建的实例独立性（FT-029）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-029 | 两条镜像路径 `newInstance` | 夹具 A | 同一索引连续多次、不同索引交替创建，中间插入一次参数不符失败调用 | 每次成功调用返回全新实例、身份两两不等；字段只由构造器与本次入参决定；失败调用后再次创建仍成功 | 只创建新实例 | P1 | `【ai-访问器规范】`C-INV-01 |

### 2.11 同类内声明顺序（FT-030）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-030 | 两条镜像路径 `indexOfParams` | 夹具 A | 按源码声明顺序依次查询 18 个构造器的参数类型序列 | 返回值依次为 `0..17`，与声明顺序一致 | 无 | P0 | `【ai-访问器规范】`§3.3 |

### 2.12 无参构造器位置无关（FT-031）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| FT-031 | 两条镜像路径 `newInstance` | 夹具 J（`(int)` 在索引 0，无参构造器在索引 1） | 先 `indexOfParams()`，再调用 `newInstance()` | 查询返回 `1`；`newInstance()` 返回非空实例，且由无参构造器创建（标记字段为 `true`） | 只创建新实例 | P0 | `README`设计要点 + `【ai-访问器规范】`C-INV-02 |

---

## 三、极端边界测试（EB-001 ~ EB-037）

### 3.1 非法索引（EB-001 ~ EB-006）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-001 | `newInstance(int, Object...)` | 夹具 A | 索引 `-1` | 抛 `IllegalArgumentException` | 无实例 | P1 | `【ai-访问器规范】`C-INV-04 |
| EB-002 | 同上 | 夹具 A | 索引等于构造器总数 | 抛 `IllegalArgumentException` | 无实例 | P1 | 同上 |
| EB-003 | 同上 | 夹具 A | `Integer.MIN_VALUE` | 抛 `IllegalArgumentException` | 无实例 | P1 | 同上 |
| EB-004 | 同上 | 夹具 A | `Integer.MAX_VALUE` | 抛 `IllegalArgumentException` | 无实例 | P1 | 同上 |
| EB-005 | 同上 | 夹具 A | 触发越界 | 异常为 `IllegalArgumentException`，不是 `IndexOutOfBoundsException` | 无实例 | P1 | 同上 |
| EB-006 | 同上 | 夹具 A | 捕获异常消息 | 消息非空且形如 `Invalid constructor index: <index>` | 无实例 | P1 | `【本文档约定】` |

### 3.2 参数数量与类型不匹配（EB-007 ~ EB-014）

> 两条路径异常已收敛（0.6.0）：引用类型不兼容 / 基本类型参数为 `null` / 带参构造器传 `null` 实参数组 / 构造器自身异常均两路径一致，无残余差异。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-007 | 两条镜像路径 | 夹具 A | 向 `(int)` 构造器传 `"abc"` | 两路径均抛 `ClassCastException` | 无实例 | P1 | `README`异常访问表 |
| EB-008 | 两条镜像路径 | 夹具 A | 向 `(int)` 构造器传 `100L` | 两路径均抛 `ClassCastException`，不做自动拓宽 | 无实例 | P1 | 同上 |
| EB-009 | 两条镜像路径 | 夹具 A | `(int,long)` 索引少传一个参数 | 两路径均抛 `IllegalArgumentException` | 无实例 | P1 | `README`异常访问表 |
| EB-010 | 两条镜像路径 | 夹具 A | `(int)` 索引多传一个参数 | 两路径均抛 `IllegalArgumentException`（区别于无参构造器多传被忽略） | 无实例 | P1 | `README`异常访问表 + C-INV-05 |
| EB-011 | 两条镜像路径 | 夹具 A | 向 `(String)` 构造器传 `123` | 两路径均抛 `ClassCastException` | 无实例 | P1 | `README`异常访问表 |
| EB-012 | 两条镜像路径 | 夹具 A | 向 `(Integer)` 构造器传 `"abc"` | 两路径均抛 `ClassCastException` | 无实例 | P1 | 同上 |
| EB-013 | `indexOfParams` | 夹具 A | 分别以 `int.class` / `Integer.class` 查询 | 两者均返回有效索引且互不相同 | 无 | P1 | `【ai-访问器规范】`§3.3 |
| EB-014 | `newInstance` | 夹具 A | 对无参构造器传 `null` 数组 `newInstance(0, (Object[]) null)` | 成功创建实例（无参不读取 `args`） | 只创建新实例 | P1 | `【ai-访问器规范】`C-INV-05 |

### 3.3 `null` 值与合成 / 内部类构造器边界（EB-015 ~ EB-018、EB-038）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-015 | 两条镜像路径 | 夹具 A | 向 `(int)` 构造器传 `null` | 两路径均抛 `NullPointerException` | 无实例 | P1 | `README`异常访问表 |
| EB-016 | 两条镜像路径 | 夹具 A | 向 `(String)` 构造器传 `null` | 实例化成功，目标字段为 `null` | 只创建新实例 | P1 | `README`引用类型参数允许 null |
| EB-017 | 两条镜像路径 | 夹具 A | 向 `(Integer)` 构造器传 `null` | 实例化成功，目标字段为 `null` | 只创建新实例 | P1 | `README`引用类型参数允许 null |
| EB-018 | `indexOfParams` + `newInstance` | 夹具 E（非静态内部类） | 以外部实例类型 + 内部类参数类型查询并创建 | 返回有效索引（非 `-1`）；`newInstance(index, outer, value)` 成功，字段正确；漏传外部实例时两路径均抛 `IllegalArgumentException`（数量不符） | 只创建新实例 | P1 | `【成员访问范围·构造器】`非静态内部类放开 + README 多传一个参数 |
| EB-038 | 两条镜像路径 | 夹具 A | 对 `(int)` 构造器传 `null` 实参数组 `newInstance(index, (Object[]) null)` | 两路径均抛 `NullPointerException`（数量校验读取 `args.length`，无自造消息） | 无实例 | P1 | `README`异常访问表 |

### 3.4 数值与字符极值（EB-019 ~ EB-028）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-019 | 两条镜像路径 | 夹具 A | 向 `(int)` 传最小值 / 最大值 / 0 / -1 / 1 | 字段值与传入值精确一致 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-020 | 两条镜像路径 | 夹具 A | 向 `(long)` 传极值 | 字段值一致 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-021 | 两条镜像路径 | 夹具 A | 向 `(float)` 传最小/最大值、无穷、NaN、正负零 | 按 `Float.compare` 语义一致，可区分 -0.0 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-022 | 两条镜像路径 | 夹具 A | 向 `(double)` 传同 float 的特殊值 | 按 `Double.compare` 语义一致 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-023 | 两条镜像路径 | 夹具 A | 向 `(boolean)` 传 true / false | 字段值一致 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-024 | 两条镜像路径 | 夹具 A | 向 `(byte)` 传边界值 | 字段值一致 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-025 | 两条镜像路径 | 夹具 A | 向 `(short)` 传边界值 | 字段值一致 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-026 | 两条镜像路径 | 夹具 A | 向 `(char)` 传边界与 Unicode 值 | 字段值一致 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-027 | 两条镜像路径 | 夹具 A | 向 `(String)` 传空串 / 空白 / 换行 / 制表 / 反斜杠 / 双引号 / 中文 / `"null"` | 字段值与传入完全一致，无转义 | 只创建新实例 | P1 | `【本文档约定】` |
| EB-028 | 两条镜像路径 | 夹具 A | 向 8 参构造器传各类型极值组合 | 8 个字段值全部精确一致 | 只创建新实例 | P1 | `【本文档约定】` |

### 3.5 聚合层查询、类级参数、构造器自身异常与回退边界（EB-029 ~ EB-037）

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| EB-029 | `indexOfParams` | 夹具 A | 参数类型数组为 `null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-030 | `indexOfParams` | 夹具 A | 传入 `new Class<?>[0]` | 返回 `0`（等价于无参查询） | 无 | P1 | `【ai-访问器规范】`§3.3 |
| EB-031 | `indexOfConstructor` | 夹具 A | 传入 `null` | 抛 `NullPointerException` | 无 | P1 | `README`异常访问表 |
| EB-032 | `indexOfParams` | 夹具 G 与夹具 A | 分别以 `Integer.class` 查询 | 夹具 G 返回 `-1`；夹具 A 返回 `(Integer)` 索引且不等于 `(int)` 索引 | 无 | P1 | `【ai-访问器规范】`§3.3 |
| EB-033 | `ConstructorAccessors.of` | 夹具 I | 对 `abstract` / enum 类取得访问器 | 抛 `IllegalArgumentException` | 无 | P1 | `【成员访问范围·构造器】`abstract / enum 行 |
| EB-034 | `ConstructorAccessors.of` | 无 | `of(null)`；`of(int.class)` / `of(String[].class)` | `null` 抛 `NullPointerException`；primitive / 数组抛 `IllegalArgumentException` | 无 | P1 | `【ai-访问器规范】`§3.5 |
| EB-035 | `ConstructorAccessors.of` + `newInstance` | 目标类所在模块未开放或无反射授权 | 取得访问器并按索引实例化 | 字节码 invoker 创建失败或评分超阈值时回退 MethodHandle，调用方 API 不变并返回非空 Holder；若 handle 路径也无法取得访问权而最终创建失败，则 `of()` 返回空 `Holder`，不得抛 `InaccessibleObjectException` 泄漏给调用方 | 无实例产生 | P1 | `README`回退与空 Holder 条款 |
| EB-036 | 两条镜像路径 | 夹具 `ConstructorThrowingEntity`（无参与 `(int)` 构造器均抛 `IllegalStateException`） | 分别经 `newInstance(index, 1)` 与 `newInstance()` 创建 | 两路径均抛出构造器自身的 `IllegalStateException`，类型与消息不改写、不再包一层；`getCause()` 为 `null` | 无实例 | P1 | `README`异常访问表 + C-INV-06 |
| EB-037 | 两条镜像路径 | 夹具 `ConstructorErrorEntity`（`(int)` 构造器抛 `AssertionError`） | 经 `newInstance(index, 1)` 创建 | 两路径均抛出原 `AssertionError`，不被转成 `RuntimeException` | 无实例 | P1 | `README`异常访问表 + C-INV-06 |

---

## 四、领域功能测试（DF-001 ~ DF-009）

> 承载文件：`invoker/constructor/scenario/ConstructorInvokerScenarioTest`。单入口断言由 `FT` / `EB` 覆盖，本组只做三入口交叉与过程性验证。

| 编号 | 被测对象 | 前置条件 | 输入 | 预期输出 | 预期副作用 | 优先级 | 依据 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DF-001 | 聚合入口 + 两条基础入口 | 夹具 A；无参索引 0 | 三入口分别调 `newInstance()` 与 `newInstance(0)` | 6 次均返回非空实例、身份两两不等；字段为类型默认值；三入口结果一致 | 只创建新实例 | P0 | `【ai-访问器规范】`C-INV-02 |
| DF-002 | 三入口单参基本类型创建 | 夹具 A；`(int)` 索引有效 | 以索引和实参 `42` 分别创建 | 3 个实例 `getIntValue()` 均为 42，其余字段默认；身份两两不等 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类全部权限 |
| DF-003 | 三入口拆箱 | 夹具 A | `(int)` 传 `Integer.valueOf(100)`；`(boolean)` 传 `Boolean.TRUE` | 三入口均拆箱成功，字段为 100 / `true`；与传基本类型一致 | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 |
| DF-004 | 三入口单参引用类型创建 | 夹具 A | `(String)` 索引传 `"test"` | 3 个实例字段均为 `"test"`；身份两两不等 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类全部权限 |
| DF-005 | 三入口多参基本类型创建 | 夹具 A | `(int,long)` 索引传 `10`、`20L` | 3 个实例字段为 10 / 20L；身份两两不等 | 只创建新实例 | P0 | `【成员访问范围·构造器】`当前类全部权限 |
| DF-006 | 三入口多参拆箱 | 夹具 A | `(int,long)` 传包装值 | 三入口均拆箱成功，字段为 100 / 200L | 只创建新实例 | P0 | `【ai-访问器规范】`§3.3 |
| DF-007 | 三入口非法索引拦截 | 夹具 A | 分别以 `-1`、`1000` 经三入口调用 | 每次均抛 `IllegalArgumentException` 且消息含索引；无实例产生；随后合法索引仍可创建 | 无实例产生 | P0 | `【ai-访问器规范】`C-INV-04 |
| DF-008 | 三入口引用参数空值创建 | 夹具 A | `(String)` 索引传 `null` | 3 个实例字段均为 `null`；身份两两不等 | 只创建新实例 | P0 | `README`引用类型参数允许 null |
| DF-009 | 三入口反复使用同一索引 | 夹具 A | 按「聚合 → 字节码 → Handle → 聚合 → 字节码 → Handle」顺序以 7 创建，插入一次少参失败调用，之后以 9 各创建一次 | 成功调用均返回新实例、身份两两不等；字段只由本次入参决定；失败被拦截且不影响后续 | 只创建新实例 | P1 | `【ai-访问器规范】`C-INV-01 |

---

## 五、业务测试点映射（BT → 用例）

依据 [`ConstructorInvoker业务测试分析文档.md`](./ConstructorInvoker业务测试分析文档.md)；逐条映射现行业务测试点，不复用已删除编号。

| 业务测试点 | 对应用例 | 覆盖说明 |
| :--- | :--- | :--- |
| BT-001 当前类各权限构造器 | FT-006 ~ FT-009 | 四种可见性均可索引、可创建 |
| BT-003 参数自动拆装箱 | FT-019 ~ FT-022、EB-007、EB-008、EB-012、EB-013 | 基本 / 包装取值转换 |
| BT-004 不可实例化类排除 | FT-017、EB-033 | `abstract` 类拒绝 |
| BT-005 枚举类型排除 | FT-018、EB-033 | enum 类拒绝 |
| BT-006 合成与非静态内部类型构造器可创建 | FT-012、EB-018 | 索引放开、外部实例作为多出的参数 |
| BT-007 父类构造器不参与 | FT-016 | 构造器不继承 |
| BT-008 无参构造器多传参数被忽略 | FT-014、EB-014、EB-010 | 无参不校验数量；有参多传仍为数量不符 |
| BT-009 非法位置编号拦截 | EB-001 ~ EB-006 | 负数 / 越界 / 极值统一拦截 |
| BT-010 参数数量与类型不符拦截 | EB-007 ~ EB-013、EB-015 ~ EB-017、EB-038 | 数量、类型、空值（含 `null` 实参数组）拦截；两路径异常一致 |
| BT-011 回退语义与最终失败 | FT-024、FT-027、FT-028、EB-035 | 创建失败 / 评分超阈值回退，最终失败空 Holder |
| BT-012 重复创建的实例独立性 | FT-029、DF-009 | 同一编号多次创建返回不同实例 |
| BT-013 跨创建入口的无参、单参与多参创建流程 | DF-001、DF-002、DF-004、DF-005 | 三入口交叉验证 |
| BT-014 基本取值与包装取值跨入口等效传递 | DF-003、DF-006 | 单参与多参拆箱一致 |
| BT-015 引用入参为空的跨入口创建 | DF-008 | 空值合法、实例独立 |
| BT-016 非法位置编号跨入口一致拦截 | DF-007 | 负数与超长编号三入口一致拦截 |
| BT-017 同一位置反复创建的过程独立性 | DF-009 | 跨入口交替重复创建与失败恢复 |
