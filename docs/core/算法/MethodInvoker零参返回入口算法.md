# MethodInvoker 零参返回入口算法

**状态**：路线 A 已落地（2026-12-15）。契约与不变量已并入 [`ai-访问器设计规范.md`](../规范/ai-访问器设计规范.md) §2.3 与 M-INV-09；本文只保留算法、代价与实测记录，不复述契约。路线 B 不启动。

**分层调整（2026-12-16，2026-12-17 收敛）**：公开接口的 8 个 `default` 保留为接口自洽语义，实际调用路径改由 `MethodAccessors` 显式覆盖并直接委派基础层零参入口；机制接口 `RawMethodInvoker` 的零参入口改为 8 个 `default`（原 `AbstractRawMethodInvoker` 基类已删除，生成类父类统一为 `Object`，见 M-INV-10）。调用点不分配、异常口径与 §5 实测一致。

## 1. 缺口

`MethodInvoker` 的返回值族原有 8 个变长入口 `<t>Invoke(int, Object, Object...)`，只有 `Object` 族有零参定长入口 `invoke(int, Object)`。调用零参基本类型 getter 时，javac 按变长语义在**每个调用点**发一次零长数组：

```
static int zeroArgCurrentApi(MethodInvoker, int, Object);
   3: iconst_0
   4: anewarray     // class java/lang/Object
   7: invokeinterface MethodInvoker.intInvoke:(ILjava/lang/Object;[Ljava/lang/Object;)I
```

同类前例是构造器域的 `newInstance()` 独立零参实现（C-INV-08）；方法域不同的是索引仍必需（没有「唯一的零参方法」），因此只能省数组，不能省索引。

## 2. 路线选择

| 路线 | 做法 | 生成类体积 | 行为变化 |
| :--- | :--- | :--- | :--- |
| **A**（已落地） | 公开接口增 8 个 `default`，转发变长入口并复用共享零长数组 | ±0 | 无 |
| B（不启动） | 生成 8 个真实方法，复用 `PrimitiveMethodByteCode` 传 0 参桶 | +953 B（实测） | 参数个数不符由 `ArrayIndexOutOfBoundsException` 变 `IllegalArgumentException` |
| B′（不可行） | 生成真实方法但传全量方法列表 | — | 读未定义局部槽位 → `VerifyError`，被生成器吞成静默回退 |

B 的收益只剩「省一次可内联的接口跳转」，却带来体积与异常语义两项代价；须先有基准证据（§6）表明 A 的跳转不可忽略才评估。

## 3. 路线 A 实现

### 3.1 常量落点

```java
package io.github.archtiger.bytebean.core.internal.support.constant;

/** 两族实现共用的零长参数数组，零长数组不可写、可安全共享。 */
public final class SharedArgs {
    /** 共享零长参数数组，禁止替换为可变数组。 */
    public static final Object[] EMPTY_PARAMS = new Object[0];

    private SharedArgs() {
    }
}
```

不放 `MethodInvoker` 里，是因为接口字段只能 `public static final`，会把实现细节抬成该接口的 API 面；放未导出的 `core.internal.support.constant`，公开接口 `default`、机制接口与句柄实现共用同一份，且不进公开面。

### 3.2 8 个默认实现

```java
    default int intInvoke(int index, Object instance) { return intInvoke(index, instance, SharedArgs.EMPTY_PARAMS); }
    default long longInvoke(int index, Object instance) { return longInvoke(index, instance, SharedArgs.EMPTY_PARAMS); }
    default float floatInvoke(int index, Object instance) { return floatInvoke(index, instance, SharedArgs.EMPTY_PARAMS); }
    default double doubleInvoke(int index, Object instance) { return doubleInvoke(index, instance, SharedArgs.EMPTY_PARAMS); }
    default boolean booleanInvoke(int index, Object instance) { return booleanInvoke(index, instance, SharedArgs.EMPTY_PARAMS); }
    default byte byteInvoke(int index, Object instance) { return byteInvoke(index, instance, SharedArgs.EMPTY_PARAMS); }
    default short shortInvoke(int index, Object instance) { return shortInvoke(index, instance, SharedArgs.EMPTY_PARAMS); }
    default char charInvoke(int index, Object instance) { return charInvoke(index, instance, SharedArgs.EMPTY_PARAMS); }
```

Javadoc 口径与变长入口一致：`IllegalArgumentException` 只覆盖索引越界与返回类型不符；参数个数不符沿用变长入口现状（§4.3）。

### 3.3 接入面

| 位置 | 改动 |
| :--- | :--- |
| `MethodInvoker` | 8 个 `default`；`SharedArgs.EMPTY_PARAMS` 为常量载体 |
| `MethodAccessors` | 显式覆盖 8 个零参入口，直接委派基础层零参入口（统一索引 → 局部索引只映射一次） |
| `RawMethodInvoker` | 8 个零参入口改为 `default`，转发同类型变长入口（`SharedArgs.EMPTY_PARAMS`） |
| `MethodHandleInvoker` / 生成器 | 不再需要基类：`MethodHandleInvoker` 与生成类都只实现接口，生成类不生成新方法 |
| `PrimitiveMethodByteCode`、索引分桶、`ByteCodeBudgetScore`、`README.md` | 不改 |

调用方零迁移：源码 `intInvoke(idx, bean)` 原样保留，重编译后绑定定长重载；旧字节码继续走变长入口。

## 4. 兼容性与语义

新增 `default` 不产生抽象成员（JLS §13.5.2），既有实现类无需重编译；`intInvoke(i, o)` 与 `intInvoke(i, o, args)` 参数个数不同，无歧义，显式传 `(Object[]) null` 仍绑定变长入口。

`<t>Invoke(index, instance)` ≡ `<t>Invoke(index, instance, new Object[0])`：转发不做校验，异常全部由原入口决定——索引越界或返回类型不符抛 `IllegalArgumentException`（`Invalid method index: <index>`）；`instance == null` 抛 `NullPointerException`；目标方法自身异常原样透出。

零参入口调**带参**方法（同返回类型）时，基础层实际抛 `ArrayIndexOutOfBoundsException`：生成方法对 1 参方法发 `aload 3; iconst_0; aaload`，空数组越界。聚合层不做实参个数校验，两条路径各自快速失败（AUD-04）；该差异属基础层内部行为，不外泄到 README 契约。

## 5. 验证与用例

- 结构证据：`javap -c` 确认调用点由 `iconst_0; anewarray` 变为 `invokeinterface (ILjava/lang/Object;)I`，default 方法体为 `getstatic SharedArgs.EMPTY_PARAMS; invokeinterface`。
- 功能用例 FT-048 ~ FT-055：8 个零参定长入口各一条，字节码与句柄两条路径同时跑；FT-056 断言与零长数组入口返回值与异常完全等价；FT-057 覆盖父类声明的零参方法经子类聚合对象调用。
- 边界用例 EB-056 ~ EB-061：零参入口调 1 参方法（A 为 `ArrayIndexOutOfBoundsException`）、返回类型不符、无该返回类型方法、`instance == null`、负索引与越界、命中父类方法时局部索引换算。
- 「调用点是否分配」无法单测断言，只能看 `javap` 结构证据与 JMH `-prof gc` 的 `gc.alloc.rate.norm`。

## 6. 基准判读（人工触发）

对照组：定长 vs 变长（显式 `new Object[0]`）隔离数组分配收益；定长 vs 变长（显式共享 `EMPTY`）隔离接口跳转成本，用于判定是否需要路线 B；字节码路径 vs 句柄路径（句柄内部始终组装扁平数组，收益只来自调用点）。判读口径：前一组差异显著、后一组落在噪声内即说明 A 已足够。

落地实测（JDK 17.0.21.1）：方法域用例 228 条（含新增 FT-048~057、EB-056~061）全绿。
