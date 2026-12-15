# MethodInvoker 零参返回入口算法

**状态**：路线 A 已落地（2026-12-15）。契约与不变量已并入 [`ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) §2.3 与 M-INV-09；本文保留设计、代价与实测记录，与 [`分片路由算法.md`](./分片路由算法.md) 同构——只登记在「core/算法」文件清单，不进入代码明细。路线 B 未启动。

**2026-12-16 分层调整**：公开接口的 8 个 `default` 保留为接口自洽语义，但实际调用路径改由 `MethodAccessors` 显式覆盖并直接委派基础层零参入口；机制接口 `RawMethodInvoker` 的零参入口保持抽象，由 `AbstractRawMethodInvoker` 统一实现（生成类改为继承该类）。下文 §3.3、§4.1 中标注「不改」的行已被该调整取代，调用点不分配、异常口径与 §5 实测数值不变。

**索引关系**：按 [`文档索引.md`](../../文档索引.md) 的「摆放与命名规则」置于 `算法/`，与 [`分片路由算法.md`](./分片路由算法.md) 同构。契约与既有算法以 `ai-访问器设计规范.md`、`Method字节码算法.md` 为准，本文只写增量，不复述。

## 1. 现状与缺口

`MethodInvoker` 的返回值族有 8 个变长入口，落地前没有零参定长重载：

| 返回值 | 变长入口 | 零参定长入口 |
| :--- | :--- | :--- |
| `Object` | `invoke(int, Object, Object...)` | `invoke(int, Object)`（**原有**） |
| 8 种基本类型 | `<t>Invoke(int, Object, Object...)` | 落地前缺失，路线 A 已补（§3） |

缺口后果：调用零参基本类型 getter 时必须写 `intInvoke(idx, bean)`，javac 按变长语义在**每个调用点**发一次零长数组。实测（`javac` + `javap`，JDK 17）：

```
static int zeroArgCurrentApi(MethodInvoker, int, Object);
   3: iconst_0
   4: anewarray     // class java/lang/Object
   7: invokeinterface MethodInvoker.intInvoke:(ILjava/lang/Object;[Ljava/lang/Object;)I

static Object objectReturn(MethodInvoker, int, Object);
   3: invokeinterface MethodInvoker.invoke:(ILjava/lang/Object;)Ljava/lang/Object;
```

`Object` 返回族因为已有 `invoke(int, Object)` 而不分配；基本类型返回族每次调用分配一个零长 `Object[]`。README 第 98 行示例 `int count = methods.intInvoke(getIndex, service);` 正是这条路径。

**同类前例**：构造器域已用同一思路解决过——`newInstance()` 独立零参实现（C-INV-08，见 `ai-访问器设计规范.md` §3.3）。方法域不同的是索引仍必需（没有「唯一的零参方法」），因此只能省数组，不能省索引。

## 2. 三条路线

| 路线 | 做法 | 生成类体积 | 行为变化 | 改动面 |
| :--- | :--- | :--- | :--- | :--- |
| **A**（推荐先落地） | `MethodInvoker` 增 8 个 `default`，转发变长入口并复用共享零长数组 | ±0 | 无 | 1 个接口 + 1 个常量 |
| **B**（可选增强） | 生成 8 个真实方法，复用未修改的 `PrimitiveMethodByteCode`，传 0 参桶 | **+953 B**（实测，§5.4） | 参数个数不符由 `ArrayIndexOutOfBoundsException` 变 `IllegalArgumentException` | 生成器 8 行 + 契约同步 |
| B′（不可行） | 生成 8 个真实方法但传全量方法列表 | — | — | 生成的方法会读未定义的局部槽位 → `VerifyError`，见 §5.6 |

结论：**先做 A**。A 消除调用点分配且不触碰生成器、不改变任何异常；B 的收益只剩「省一次可内联的接口跳转」，却带来生成类体积与异常语义两项代价，须先有基准证据（§7）再启动。

## 3. 路线 A：接口 default + 共享零长数组

### 3.1 常量落点

```java
package io.github.archtiger.bytebean.core.invoker.method;

/**
 * 方法调用入口共享的零长参数数组。
 * <p>
 * 零长数组不可写入元素，可安全共享给任意调用方，避免每个零参调用点分配一次。
 * 仅供 {@link MethodInvoker} 的零参定长默认实现使用，属包内实现细节。
 */
final class MethodInvokerArgs {

    /** 共享零长参数数组，禁止替换为可变数组。 */
    static final Object[] EMPTY = new Object[0];

    private MethodInvokerArgs() {
    }
}
```

不放在 `MethodInvoker` 里，是因为接口字段只能是 `public static final`，会把实现细节抬成对外 API。

### 3.2 8 个默认实现

追加到 `MethodInvoker`（`import` 无需新增，同包可见）：

```java
    /**
     * 调用无参方法，返回 int 类型结果（避免装箱拆箱与参数数组分配）。
     * <p>
     * 与 {@code intInvoke(index, instance, new Object[0])} 语义完全一致：
     * 索引与返回类型校验、实例为 null、目标方法自身异常的表现均与原入口相同。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（int 类型）
     * @throws IllegalArgumentException 如果索引越界或方法返回类型不是 int
     */
    default int intInvoke(int index, Object instance) {
        return intInvoke(index, instance, MethodInvokerArgs.EMPTY);
    }

    /** 调用无参方法，返回 long 类型结果。语义同 {@link #longInvoke(int, Object, Object...)}。 */
    default long longInvoke(int index, Object instance) {
        return longInvoke(index, instance, MethodInvokerArgs.EMPTY);
    }

    /** 调用无参方法，返回 float 类型结果。语义同 {@link #floatInvoke(int, Object, Object...)}。 */
    default float floatInvoke(int index, Object instance) {
        return floatInvoke(index, instance, MethodInvokerArgs.EMPTY);
    }

    /** 调用无参方法，返回 double 类型结果。语义同 {@link #doubleInvoke(int, Object, Object...)}。 */
    default double doubleInvoke(int index, Object instance) {
        return doubleInvoke(index, instance, MethodInvokerArgs.EMPTY);
    }

    /** 调用无参方法，返回 boolean 类型结果。语义同 {@link #booleanInvoke(int, Object, Object...)}。 */
    default boolean booleanInvoke(int index, Object instance) {
        return booleanInvoke(index, instance, MethodInvokerArgs.EMPTY);
    }

    /** 调用无参方法，返回 byte 类型结果。语义同 {@link #byteInvoke(int, Object, Object...)}。 */
    default byte byteInvoke(int index, Object instance) {
        return byteInvoke(index, instance, MethodInvokerArgs.EMPTY);
    }

    /** 调用无参方法，返回 short 类型结果。语义同 {@link #shortInvoke(int, Object, Object...)}。 */
    default short shortInvoke(int index, Object instance) {
        return shortInvoke(index, instance, MethodInvokerArgs.EMPTY);
    }

    /** 调用无参方法，返回 char 类型结果。语义同 {@link #charInvoke(int, Object, Object...)}。 */
    default char charInvoke(int index, Object instance) {
        return charInvoke(index, instance, MethodInvokerArgs.EMPTY);
    }
```

八个方法必须与现有变长入口的 Javadoc 口径一致（`IllegalArgumentException` 仅覆盖索引越界与返回类型不符；参数个数不符的异常沿用变长入口的现状，见 §4.3）。

### 3.3 接入面

| 位置 | 是否需要改动 | 说明 |
| :--- | :--- | :--- |
| `MethodInvoker` | 改动 | 8 个 `default` |
| `MethodInvokerArgs` | 新增 | 常量载体 |
| `MethodAccessors` | 改动 | 显式覆盖 8 个零参入口，直接委派基础层零参入口（统一索引 → 局部索引只映射一次） |
| `AbstractRawMethodInvoker` | 新增 | 机制层基类，实现 8 个零参入口并转发到同类型变长入口，共享零长数组 |
| `MethodHandleInvoker` | 改动 | 改为继承 `AbstractRawMethodInvoker`；`checkReturnType` 与 `callUnchecked` 仍由变长入口承担 |
| `MethodByteCodeInvokerGenerator` | 改动 | 生成类父类改为 `AbstractRawMethodInvoker`，实现机制接口 `RawMethodInvoker`；不生成新方法 |
| `PrimitiveMethodByteCode` | **不改** | 方法体不变 |
| `MethodGroup` / 索引与分桶 | **不改** | 无新索引空间 |
| `ByteCodeBudgetScore` | **不改** | 生成体积不变 |
| `README.md` | **不改** | §3.2 已按方法族列出 `intInvoke`，第 98 行示例语义不变；新增重载不构成新能力 |
| `bytebean-extensions` / `bytebean-benchmarks` | **不改** | 仅可选新增基准（§7） |

调用方零迁移：源码里 `intInvoke(idx, bean)` 原样保留，javac 重新编译后自动绑定到定长重载；已编译的旧字节码继续走变长入口，行为不变。

## 4. 兼容性与语义

### 4.1 源码 / 二进制兼容

| 维度 | 结论 |
| :--- | :--- |
| 二进制兼容 | 兼容。接口新增 `default` 方法不产生新的抽象成员（JLS §13.5.2），既有实现类无需重编译 |
| 源码兼容 | 兼容。无歧义：`intInvoke(i, o)` 与 `intInvoke(i, o, args)` 参数个数不同，不会与变长入口冲突；显式传 `(Object[]) null` 的调用仍绑定变长入口 |
| 是否必须用 `default` | 公开接口保留 `default` 作为接口自洽与实现者兼容；机制接口 `RawMethodInvoker` 的零参入口为抽象，由 `AbstractRawMethodInvoker` 统一实现。实际调用路径不再经过公开接口 `default` |
| 现状佐证 | 落地前 core 接口中 0 个 `default`，本次 8 个成为首例；2026-12-16 分层的真实路径为「聚合层零参入口 → 基础层零参入口 → 变长入口」，口径已写入 `ai-访问器设计规范.md` M-INV-09 / M-INV-10 |

### 4.2 语义等价

`<t>Invoke(index, instance)` ≡ `<t>Invoke(index, instance, new Object[0])`：default 方法只做参数转发，校验、异常、返回值全部由原入口决定，因此：

- 索引越界 / 返回类型不符 → 原入口的 `IllegalArgumentException`（`Invalid method index: <index>`）；
- `instance == null` → 原入口行为（字节码路径 `checkcast` 前抛 NPE，句柄路径由 `invokeExact` 抛 NPE）；
- 目标方法自身异常 → 原样透出（句柄路径的包装规则不变）。

### 4.3 参数个数不符的现状（两条路线在此分叉）

零参定长入口调用**带参**方法时：

| 路线 | 实际异常 | 原因 |
| :--- | :--- | :--- |
| 现状 / A | `ArrayIndexOutOfBoundsException` | 生成方法对 1 参方法发 `aload 3; iconst_0; aaload`，空数组越界（实测见下） |
| B | `IllegalArgumentException: Invalid method index: <i>` | 0 参桶表里没有该索引，落 default 兜底 |

实测（`int one(int a)`，零参调用）：`java.lang.ArrayIndexOutOfBoundsException`。

README 未把该场景纳入异常契约表，但它是**可观测行为**。A 保持原样；B 会改变它，属契约变更，必须同步 README 与用例（§6.3）。

## 5. 路线 B：生成 8 个真实方法（写入器零改动）

> 仅在有基准证据（§7）表明 A 的接口跳转不可忽略时启动。§5.4、§5.5 是它的两项代价。

### 5.1 生成器改动（全部改动只有这 8 行）

在 `MethodByteCodeInvokerGenerator.createClass` 的「八种基本类型返回值特化」循环之后追加：

```java
            // 八种基本类型返回值零参定长：<primitive> <primitive>Invoke(int, Object)
            // 只传 0 参桶：写入器据此发 0 参分派表，且不会发出读取 arguments 槽位的指令。
            // 传入全量列表会让 1 参及以上分支读取该描述符下未定义的局部槽位，生成类加载时 VerifyError。
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod(primitiveType.getName() + "Invoke", primitiveType,
                        new Class<?>[]{int.class, Object.class},
                        new PrimitiveMethodByteCode(targetClass, methodGroup.method0List(), primitiveType));
            }
```

### 5.2 为什么写入器零改动

`PrimitiveMethodByteCode.write()` 的局部变量约定（源码首行注释）：

```
slot 0:this  slot 1:int index  slot 2:Object instance  slot 3:Object[] arguments  slot 4:TargetClass castedInstance
```

1. **`slot 3` 只在参数循环体内被读**：`for (int j = 0; j < paramTypes.length; j++) { e.load(3, Object[].class); ... }`。传 0 参桶时列表里每个方法都零参数，循环**零次迭代**，因此 `Object[].class` 的 `aload 3` 一条也不会发出。
2. **`slot 4` 在 3 参描述符下仍是合法槽位**：`(int, Object)` 的方法局部槽位 0/1/2 被 `this`/`index`/`instance` 占用，`astore 4` 与后续 `aload 4` 不依赖 `slot 3`；未被写入的 `slot 3` 也从不被读取，各分支的帧一致。
3. **`maxLocals` 由 ASM 计算**：`ByteCodeSkeleton` 使用 `COMPUTE_FRAMES | COMPUTE_MAXS`，无需手写槽位数。
4. 于是同一份 `write()` 对两个描述符产生**完全相同**的指令序列，差异只来自 `defineMethod` 传入的返回类型与参数类型。

**实测验证**（不改任何生产代码，在包外以包内可见性复用写入器生成并加载）：

```
0 参桶大小 = 7，全量方法数 = 9
生成类体积：不含零参入口 = 599 B，含 8 个零参入口 = 1552 B，增量 = 953 B
intInvoke(a) = 1
longInvoke(d) = 4
booleanInvoke(e) = true
intInvoke(1 参方法) -> java.lang.IllegalArgumentException: Invalid method index: 7
intInvoke(long 方法) -> java.lang.IllegalArgumentException: Invalid method index: 3
intInvoke(越界索引) -> java.lang.IllegalArgumentException: Invalid method index: 999
```

生成类无 `VerifyError`、分派正确 ——「写入器零改动」成立。

### 5.3 语义

- 0 参该返回类型方法 → 正常分派；
- 该类无 0 参该返回类型方法 → 只留兜底，抛 `IllegalArgumentException`（`throwInvalidIndexViaFactory`，消息前缀不变）；
- 带参方法、返回类型不符、越界 → 一律 `IllegalArgumentException: Invalid method index: <index>`（与 §4.3 的现状不同）。

### 5.4 体积代价（实测）

| 项 | 数值 |
| :--- | :--- |
| 9 个方法 / 7 个 0 参方法的夹具，不含零参入口 | 599 B |
| 同上，含 8 个零参入口 | 1 552 B |
| 增量 | **+953 B（+159%）** |

每张零参分派表 = 表头 + 每个 0 参方法一条「强转已在段前、`invoke` + 返回」序列，故成本与 0 参方法数线性相关。这与本模块「生成类体积压到最小」的既有取向（`Field字节码算法.md` 的体积对比、`ByteCodeBudgetScore` 预算）相反，是该路线的首要代价。

### 5.5 需同步的文档与用例

若采纳 B，落地前必须：

1. `ai-访问器设计规范.md` §3.2 / §5：零参定长入口的生成规则、0 参桶约束、异常口径；
2. `README.md` 异常表：方法域「调用（基本类型返回值特化入口）」增加参数个数不符一行（AIOOBE → IAE 属对外可见变化）；
3. `MethodInvoker测试用例.md`：EB 用例的期望异常按新口径改写（见 §7）；
4. `ByteCodeBudgetScore` 复核：新入口的方法体是否改变「最宽分派方法体」的估算，若改变需同步 `ai-ByteCodeBudgetScore设计规范.md`。

### 5.6 为什么不能传全量方法列表

`PrimitiveMethodByteCode` 的分派表覆盖传入列表的**全部**方法。若传 `methodAllList()`，1 参及以上方法的分支会发 `e.load(3, Object[].class)`，而 `(int, Object)` 描述符下 `slot 3` 从未被写入 → 帧校验失败，生成类加载时 `VerifyError`，且该异常发生在 `defineHiddenClass` 期间，会被生成器的 `catch (RuntimeException)` 吞成「回退 MethodHandle」，表现为性能静默退化而非报错。因此 0 参桶过滤是路线的**正确性前提**，必须在生成器注释里写死。

## 6. 路线 A 的完整落地步骤

按仓库「先文档后代码」顺序：

1. `docs/core/规范/ai-访问器设计规范.md`：§2.3 增「零参定长重载为转发型 `default`，语义等同零长数组参数」；§4 增一条不变量（建议编号 **M-INV-09**：零参定长重载不得承载校验逻辑，不得改变参数个数不符的既有异常口径）；§5 差异表登记「接口 `default` 首次引入及理由」。
2. `docs/core/测试用例/MethodInvoker业务测试分析文档.md`：新增业务测试点 BT（编号自 **BT-021** 起）。
3. `docs/core/测试用例/MethodInvoker测试用例.md`：新增 FT / EB（编号见 §7）。
4. 代码：新增 `MethodInvokerArgs`、`MethodInvoker` 8 个 `default`。
5. `docs/文档索引.md`：`MethodInvokerArgs.java` 登记（说明列 `常量类：` 开头）、`MethodInvoker.java` 行的功能描述补「零参定长重载」。
6. `docs/CHANGELOG.md`：core 组登记本次 API 增补与兼容性结论。

## 7. 验证方式与用例设计

### 7.1 功能用例（FT，自 FT-048 起）

| 编号 | 入口 | 要点 |
| :--- | :--- | :--- |
| FT-048 ~ FT-055 | 8 个零参定长入口各一条 | 夹具提供 8 种基本返回类型的零参方法，断言返回值正确；每条同时跑字节码路径（`MethodAccessors.of`）与句柄路径（`MethodHandleInvoker.of`） |
| FT-056 | 等价性 | 对 8 种类型断言 `<t>Invoke(i, o)` 与 `<t>Invoke(i, o, new Object[0])` 返回值相同、异常类型与消息相同 |
| FT-057 | 继承 | 父类声明的零参 `int` 方法经子类聚合对象调用成功（覆盖路由数组 + 局部索引换算） |

### 7.2 边界用例（EB，自 EB-056 起）

| 编号 | 场景 | 期望（路线 A） | 期望（路线 B） |
| :--- | :--- | :--- | :--- |
| EB-056 | 零参入口调 1 参方法（同返回类型） | `ArrayIndexOutOfBoundsException`（与现状一致） | `IllegalArgumentException`，消息含索引 |
| EB-057 | 返回类型不符（`intInvoke` 调 `long` 方法） | `IllegalArgumentException`，消息 `Invalid method index: <i>` | 同左 |
| EB-058 | 该类无该返回类型的方法 | `IllegalArgumentException` | 同左 |
| EB-059 | `instance == null` | `NullPointerException` | 同左 |
| EB-060 | 负索引 / 越界索引 | `IllegalArgumentException`，消息含原索引 | 同左 |
| EB-061 | `index` 命中父类声明方法、`localIndex` 与统一索引不同 | 返回值正确（局部索引换算生效） | 同左 |

EB-056 是两条路线的**唯一**期望差异，必须按最终采纳的路线二选一写入用例文档，不能两条并存。

### 7.3 不能用单测断言的部分

「调用点是否分配零长数组」无法在单元测试中断言，只能观测：

- 结构证据：`javap -c` 确认调用点由 `iconst_0; anewarray` 变为 `invokeinterface (ILjava/lang/Object;)I`（§1 已给出现状反例）；
- 运行时证据：JMH + `-prof gc`，比较 `<t>Invoke(idx, bean)` 的新旧绑定方式的 `gc.alloc.rate.norm` 与吞吐。

### 7.4 基准项（`MethodInvokerJMH性能基准用例.md` 增补，人工触发）

| 对照组 | 说明 |
| :--- | :--- |
| 定长 vs 变长（显式传 `new Object[0]`） | 隔离「数组分配」单项收益 |
| 定长 vs 变长（显式传共享 `EMPTY`） | 隔离「接口跳转」单项成本，用于判定是否需要路线 B |
| 字节码路径 vs 句柄路径 | 句柄路径内部始终组装扁平数组，收益仅来自调用点 |

判读口径：若「定长 vs 共享 EMPTY」的吞吐差异落在噪声内，说明 A 已足够、无需路线 B；若稳定 slower，再评估 B。

## 8. 按批次的实施顺序与回填

| 批次 | 内容 | 完成标志 | 状态 |
| :--- | :--- | :--- | :--- |
| 1 | 本文档 + 索引登记 | 文档评审通过 | 已完成 |
| 2 | `MethodInvokerArgs` + 8 个 `default` | core / extensions 回归全绿 | 已完成 |
| 3 | 用例文档 + 用例代码（FT-048~057、EB-056~061） | 新增用例全绿 | 已完成 |
| 4 | 基准对照（人工触发） | 结论回填本文 §7.4 | 未启动 |
| 5 | 若需 B：契约变更 + 生成器 8 行 + 体积复核 | 回填 §5 实测值 | 未启动 |

落地实测（2026-12-15，JDK 17.0.21.1）：

- `javap -c` 确认 default 方法体为 `iconst/getstatic MethodInvokerArgs.EMPTY; invokeinterface (ILjava/lang/Object;[Ljava/lang/Object;)`，无 `anewarray`；
- 调用点由 `iconst_0; anewarray java/lang/Object` 变为 `invokeinterface MethodInvoker.intInvoke:(ILjava/lang/Object;)I`；
- 方法域用例 228 条（含新增 FT-048~057、EB-056~061）全绿。

本文落地后若要转为正式依据，应把「零参定长入口的语义与不变量」并入 `ai-访问器设计规范.md`，本文只保留算法与实测记录（与 `分片路由算法.md` 的定位一致）。
