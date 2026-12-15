# bytebean-core 真实业务场景驱动的性能与 API 分析

> **文件定位**：一次性分析产物，不进入 `docs/` 生命周期、不登记 `docs/文档索引.md`、不改变任何契约。
> 若后续要正式化，应按 `docs/文档索引.md` 的摆放规则迁入 `docs/core/` 并同步索引。
>
> **分析基线**：`main@9d70c3f`（仓库当前唯一提交）。全部结论来自源码、`docs/core/` 规范与算法文档、基准设计文档的静态阅读。
>
> **约束声明**
> 1. 执行环境无 JDK、无 Maven（`java: command not found`、`mvn: command not found`），因此**未编译、未运行任何测试或基准**，本文不含任何实测数值。
> 2. 按 `AGENTS.md` 禁令，**未打开** `docs/core/性能基准/性能报告/` 下任何报告，只在需要时引用其路径。
> 3. 未修改任何生产代码，未执行任何写操作型 git 命令。
> 4. 文中所有"成本"均以**操作计数**（接口分派次数、数组访问次数、分配次数）表述，不使用纳秒数字。

---

## 0. 结论摘要

### 0.1 性能：热路径已接近下限，问题集中在启动期、查询期与大类回退

`core` 的单次访问已经压到「一次聚合层分派 + 一次 tableswitch + 一次 `GETFIELD`/`INVOKEVIRTUAL`」，静态看没有数量级空间。真正的可优化项都在热路径之外：

| 编号 | 问题 | 性质 | 收益 | 风险 |
| :--- | :--- | :--- | :--- | :--- |
| O-1 | `resolveFields/Methods/Constructors` 与 `MethodGroup` 均**无缓存**，单个访问器创建期重复解析 3～7 次，且 O(继承深度) 重复 | 启动期 CPU + 分配 | 高 | 低 |
| O-2 | 索引查询是**线性扫描 + 每次 `Method.getParameterTypes()` 数组克隆**，200 方法类单次查询克隆 200 个数组 | 查询期 CPU + 分配 | 高 | 低 |
| O-3 | 参数装配仍是 `Object...` / `Object[]`，返回类型特化入口每次调用带一个零长数组 | 调用期分配 | 中 | 低 |
| O-4 | 方法/构造器降级是**整类回退**：通用入口超阈值 → 该类所有入口（含最热的 0/1 参桶）一起退到 MethodHandle | 大方法数类 | 中（仅大方法数类） | 中高（契约可见） |
| O-5 | 字段域 `FIELD_SHARDING_THRESHOLD_VALUE = 450` 是旧布局下的校准值，算法文档已注明"待重新评估" | 大字段数类 | 低～中 | 低 |
| O-6 | `ReflectUtil` 用弱值缓存反射视图，GC 后静默重建；与 O-1 引入的强引用缓存语义冲突 | 长稳运行 | 低 | 低 |

**明确不需要做的**：聚合层的统一索引路由（`fieldInvokers[] + localIndexes[]` + 前缀段判断）已经是最省形态；`MethodP0–P5` 分桶与 tableswitch 布局、分片决策、`ByteCodeBudgetScore` 建模都没有可观的剩余空间。理由见 §4.1。

### 0.2 API：需要优化，但不是重写

结论是**"要优化，且应小步增补而非改语义"**。六个具体缺口：

| 编号 | API 问题 | 建议 | 兼容性 |
| :--- | :--- | :--- | :--- |
| A-1 | 索引查询 O(n)，且没有「名称 → 索引」的哈希视图；框架被迫自己再反射一遍（`BeanNamingUtil` 就是这套平行视图） | 内部哈希化，**不改签名** | 纯实现，零兼容影响 |
| A-2 | 方法域缺 `indexOfName(String)`（README 命名规则的「维度 Name」已定义，方法域未落地）；缺「索引 → 名称」反查，消费方无法不反射地枚举成员 | 新增 `indexOfName` + `nameOfMember(int)` | 纯新增，源码/二进制兼容 |
| A-3 | `ConstructorAccessors.indexOfParams(Class<?>...)` 调用零参构造器要传 `new Class<?>[0]`，每份复制都分配一次 | 新增零参重载 `indexOfParams()` | 纯新增，兼容 |
| A-4 | `MethodInvoker`(25 个方法) / `FieldInvoker`(18 个) / `ConstructorInvoker`(2 个) 是 public 接口但实际只有 core 自己实现，README 未声明为 SPI | README/javadoc 声明为「非 SPI，可演进」；新方法用 `default` | 文档 + 默认方法，零破坏 |
| A-5 | 两条实现路径异常不一致（构造器域引用类型不符：字节码 `ClassCastException` vs 句柄包成 `RuntimeException`） | 句柄路径解包并原样抛出 | 契约修订，`catch (RuntimeException)` 不受影响 |
| A-6 | `support.*` 下 `MethodGroup`/`SimpleClassValue`/`ByteCodeGenerateResult`/`ByteCodeEmitter` 等纯内部类型是 public，构成 README 之外的事实 API | 加 `@Internal` 标记 + `package-info` 声明；1.0 前收紧 | 仅标注，零破坏 |

**不建议做的**：把 `Holder` 换成 `Optional`（性能与语义都更差）、给每个属性提供"绑定访问器"对象（调用点仍跨类型，收益无法证明）、把 `FieldAccessors`/`MethodAccessors` 拆成两层接口（破坏 `implements` 关系与既有入参类型）。

---

## 1. 分析方法与依据

| 项 | 内容 |
| :--- | :--- |
| 代码范围 | `bytebean-core/src/main/java` 全部 53 个文件（7 989 行）、`bytebean-extensions` 中消费 core 的 `BeanCopier` / `CopyPlanBuilder` / `BeanNamingUtil` / `CopyResolver` |
| 规范依据 | `docs/core/规范/ai-访问器设计规范.md`（下称**访问器规范**）、`ai-ByteBeanMemberResolver设计规范.md`（**解析器规范**）、`ai-ByteCodeBudgetScore设计规范.md`、`docs/core/算法/{Field,Method,Constructor}字节码算法.md`、`docs/core/性能基准/性能对照设计.md`（**对照设计**）、`README.md`（对外契约） |
| 既有基准 | `PF-001`～`PF-009`（`compare` / `raw` / `degrade` 三类），场景级 `PF-007`。本文只读取用例设计与源码，不读报告数值 |
| 方法 | 逐入口标注「分派链 + 分配点」→ 定位重复计算与可消除分配 → 按收益/风险排序 → 给可照抄示例与验证方式 |
| 不在范围内 | 修改生产代码、运行基准、`bytebean-shaded` 的 relocation 策略、`bytebean-benchmarks` 的构建纳入规则 |

---

## 2. core 的典型真实业务场景

### 2.1 场景总览

| # | 场景 | 典型调用形态 | 主入口 | 频度特征 |
| :- | :--- | :--- | :--- | :--- |
| S1 | ORM / 序列化结果集填充 | 每行 × 每列 写实体 | `FieldAccessors.setXxx` | 行级高频 |
| S2 | DTO / VO / Entity 属性复制 | 每个类型对一份计划，逐属性读写 | `MethodAccessors.invoke` / `invoke1` | 对象级高频 |
| S3 | 规则引擎 / 报表导出 | 启动时按名解析，运行期用缓存索引 | `indexOfNameAndParams` / `getterIndexOfName` | 启动期集中 |
| S4 | AOP / 代理 / 校验 / 字段审计 | 访问 `private` 成员与 `private` 构造器 | 三大 `Accessors` | 请求级高频 |
| S5 | 框架启动批量建索引 | 对成百上千个业务类调 `of()` | 三大 `of()` | 一次性、突发 |
| S6 | Record 重建 / 不可变 DTO | 按规范构造器新建实例 | `ConstructorAccessors.newInstance(int, Object...)` | 对象级高频 |
| S7 | 大方法数 / 大字段数类 | Lombok `@Data` 200+ 方法、生成的 SOAP DTO | 自动降级 | 长尾但存在 |

### 2.2 S1 ORM / 序列化结果集填充

调用路径（单列写入）：

```
FieldAccessors.of(Entity.class)                 // 启动期一次，Caffeine 弱键弱值缓存
  └─ ByteBeanMemberResolver.resolveFields       // 直接调用 1 次；连同生成器/局部索引映射共 3 次（O-1）
  └─ FieldByteCodeInvoker.of(Entity.class)      // → 生成 nestmate 隐藏类（1 类 / 18 个方法）
holder.value()
fields.setterIndexOfName("orderAmount")         // 每列一次（若按行调用则退化为每行一次）
fields.getterIndexOfNameAndType("orderAmount", BigDecimal.class)
fields.setInt(index, entity, rs.getInt(...))    // 每格一次
```

性能敏感点：

1. **索引查询必须由调用方缓存**。README 只说"索引可由调用方缓存复用"，没有任何批量/预解析入口；一旦某个通用 ORM 把 `setterIndexOfName` 写在行循环里，代价是 `O(字段数)` 次 `Field.getName()` + 迭代器分配（见 §3.4）。这是"契约允许但极易踩坑"的点。
2. **`setInt/setLong` 无装箱**，但 `set(index, entity, Integer)` 走 `Object` 入参，对 `int` 字段要拆箱、对包装类型字段不拆——两条路径的边界在调用方，core 无法替其选择。
3. **`final` 字段写**会在生成方法的 tableswitch `default` 落空并抛 `Invalid field index`，ORM 若把 `final` 列当普通列处理会拿到 `IllegalArgumentException` 而不是 `-1`（`setterIndexOfName` 已返回 `-1`，二者需配合使用）。
4. 字段数 > 450 的实体整类回退 VarHandle（`ByteBeanConstant.FIELD_SHARDING_THRESHOLD_VALUE`），调用方 API 不变但机制变化，见 §4.6。

### 2.3 S2 DTO / Record 属性复制（`BeanCopier`，core 最大的消费方）

`BeanCopier.copyInto(origin, target)` 热路径（计划已缓存命中时）：

```
BeanCopier.copyInto
  └─ resolveCopier → BEAN_COPIER_CACHE.get(CopyKey)        // 每类型对一次
  └─ CopyFunction.copy(origin, target, null)               // lambda，逐属性循环
       ├─ originMethodAccessors.invoke(getterIdx, origin)  // 接口分派 ×1
       │    └─ MethodAccessors.invoke → isPrimaryIndex → primaryInvoker.invoke
       │         └─ 生成类：checkcast + tableswitch + invokevirtual + box
       └─ targetMethodAccessors.invoke1(setterIdx, target, value) // 接口分派 ×1
            └─ 同上 + 参数 checkcast/unbox
```

每个属性 = **2 次聚合层调用（虚分派）+ 2 次基础层接口分派 + 2 次 tableswitch + 1 次装箱**。

性能敏感点：

1. **装箱**：`invoke` 返回 `Object`，`int/long/boolean` 属性每份复制装箱一次；`invoke1` 的入参也是 `Object`。`FieldAccessors.getInt` 那条免装箱路径在复制框架里用不上，因为复制是"按索引动态配对"的。
2. **`copy` 创建入口的重复扫描**：`BeanCopier.copy` 对 Bean 目标每次都会执行 `ConstructorAccessors.indexOfParams(new Class<?>[0])`（`BeanCopier.java:262`）——一次 `O(构造器数)` 扫描 + 一次空数组分配，**每份新对象都付**。而 `newInstance()` 本身在缺无参构造器时已经会抛 `IllegalArgumentException("No no-arg constructor: ...")`（`ConstructorP0ByteCode.java:39-42`、`ConstructorHandleInvoker.java:128-131`），这次扫描纯属重复（见 §6.1）。
3. **带 `ConverterRegistry` 的入口每份复制都重建计划**：`BeanCopier` 在 `registry != null` 时走 `resolveCopierFresh`（`BeanCopier.java:123-133`、`203-205`），而 `CopyResolver` 自己的注释写着"converter 效果由执行期传入的 registry 参数动态驱动，不需要额外的缓存键"（`CopyResolver.java:19-20`）。这是**跨模块的性能缺陷**：带类型转换的复制（String→Integer、String→Date，业务里比严格匹配更常见）每份对象都要重跑一遍 `BeanNamingUtil` 反射视图 + 逐属性 `indexOfMethod`（见 §6.2）。
4. **Record 重建每份分配 `Object[组件数]`**（`CopyPlanBuilder.java:230`）。这是 `newInstance(int, Object...)` 契约的必然结果，见 A-3/O-3。

### 2.4 S3 规则引擎 / 报表按名解析

```
MethodAccessors.of(RuleContext.class)
methods.indexOfNameAndParams("apply", RuleSet.class, Map.class)
methods.indexOfNameAndReturnType("score", int.class)
methods.invoke(index, instance) / intInvoke(index, instance, args)
```

性能敏感点：

1. **`indexOfNameAndParams` 是 O(方法数) 且每个候选都克隆一次参数类型数组**（`MethodAccessors.java:198`）。规则引擎的启动期做"规则名 → 索引"的全量解析时，这份成本直接乘上规则条数。
2. **没有 `indexOfName(String)`**，按名定位（不关心重载）必须构造精确参数类型列表，或者退化成全量 `indexOfNameAndParams(name, 已知类型…)`。
3. 运行期 `intInvoke(index, instance, args)` 每次分配 `Object[]`（见 §3.3）。

### 2.5 S4 私有成员访问 / AOP / 代理 / 校验

```
FieldAccessors.of(Service.class)            // private 字段 → FieldByteCodeInvoker 生成 nestmate 隐藏类
generateClass → privateLookupIn(Service, LOOKUP)
              → defineHiddenClass(bytes, true, NESTMATE)   // 可读 private
失败 → FieldVarHandleInvoker（privateLookupIn + unreflectVarHandle）
```

性能敏感点：

1. **`privateLookupIn` 是整条链的成败分界**：`java.base` 未开放 → `IllegalAccessException` → 返回 `null` → 聚合层回退。所以"私有成员访问"在 JDK 类上必然降级，在用户类上走字节码。README 已声明 `Object`/`Record` 方法不入索引，与 `--add-opens` 无关。
2. **每个目标类一个隐藏类 + 18～23 个方法**：这是元空间与类加载开销的来源（S5）。字段域固定生成 18 个方法（通用 `get`/`set` + 8 特化 getter + 8 特化 setter），方法域固定生成 3 + 4 + 8 + 8 = 23 个方法体（通用 `invoke`/`invoke`/`invoke1` + `invoke2..5` + 8 个返回类型特化 + 8 个首参特化）。
3. **降级后行为差异**：VarHandle 路径保留 Java 层边界与类型校验（`FieldVarHandleInvoker.checkIndex/checkWritable/checkType`），字节码路径把这些下沉到 tableswitch。错误消息一致（`MessagePrefixes`），但**校验成本从"跳表不命中"变成"3 个 if"**——回退不是免费的。

### 2.6 S5 框架启动批量建索引

```
for (Class<?> c : scannedClasses) { FieldAccessors.of(c); MethodAccessors.of(c); }
```

性能敏感点（本场景是 O-1 的主要收益来源）：

1. `FieldAccessors.of(C)` 内部对 `C` 调 `resolveFields` **3 次**、对每个父类各 2 次（`FieldAccessors.java:121`、`:172`、`FieldByteCodeInvokerGenerator.java:68`）。
2. `MethodAccessors.of(C)` 内部调 `MethodGroup.of(C)` 一次，并为**每个声明类**再调 `MethodGroup.of(声明类).filterDeclared(声明类)`（`MethodAccessors.java:157`）；`MethodGroup.of` **没有缓存**（`MethodGroup.java:239-241`），所以同一父类被子类重复创建时会被反复解析。
3. `resolveXxx` 的排序比较器每比较一次就调一次反射 getter（`getDeclaringClass/getModifiers/getType`），`fieldOrder` 还要查 class 文件成员顺序表。
4. 每个类还要额外生成一个隐藏类（S4 第 2 点）。

### 2.7 S6 Record 重建 / 不可变 DTO

```
ConstructorAccessors.of(RecordType.class)
constructorAccessors.indexOfParams(componentTypes)      // O(构造器数) + 每候选一次 getParameterTypes 克隆
constructorAccessors.newInstance(idx, args)             // args 由调用方组装
  └─ ConstructorAccessors → ConstructorByteCodeInvoker  // 索引边界 + 参数个数校验（Java 层）
       └─ 生成类 DirectBody：new + dup + N×[aload/pushInt/aaload/unboxOrCast] + invokespecial
```

性能敏感点：单构造器（Record 规范构造器）走 `DirectBody`（`ConstructorSharding.java:181-186`），**不读 index、不查表**，这是全库最短的生成路径；剩余成本只有参数数组与拆箱。Record 复制场景下 `indexOfParams` 只在计划构建期调一次，可接受。

### 2.8 S7 大方法数 / 大字段数类

- 方法域：`ByteCodeBudgetScore.methodByteCodeBudgetScore(方法数, 总参数数) > 0.13` → 整类回退 MethodHandle（`MethodByteCodeInvokerGenerator.java:88-92`）。0.13 × 58 981 ≈ **7 667 字节**，按"每方法 11 字节（开关表项 4 + 分支基础 7）+ 每参数 10 字节"反推，约等于 **700 个无参方法** 或 **365 个 1 参方法**。
- 字段域：`fields.size() > 450` → 整类回退 VarHandle（`FieldByteCodeInvokerGenerator.java:78-80`）。
- 敏感点：回退是**整类**的。一个 800 方法的类，最热的 `getXxx` 也一起变成 `MethodHandle.invokeExact` + 拆装箱（`MethodHandleInvoker.callUnchecked`），而它的 0 参桶本身只有几十字节，完全塞得进 JIT 内联预算。

---

## 3. 现状成本模型

### 3.1 聚合层 + 基础层的分派链

| 入口 | 分派链（每一次调用） | 分支 | 数组/字段访问 |
| :--- | :--- | :-: | :--- |
| `FieldAccessors.get/set/getInt/setInt` | 调用方 → `FieldAccessors`（虚分派）→ `primaryInvoker`（接口分派）→ 生成方法 | 1（`directPrimary \|\| isPrimaryIndex`） | 字段型 2～4；继承型 +2（`fieldInvokers[i]` + `localIndexes[i]`） |
| `FieldAccessors` 继承段 | 同上 + `aaload` + `iaload` | 1 | 同上 +2 |
| `MethodAccessors.invoke/invoke1/intInvoke` | 调用方 → `MethodAccessors` → `primaryInvoker` → 生成方法 | 1 | 字段型 2～4；继承型 +2 |
| `ConstructorAccessors.newInstance()` | 调用方 → `ConstructorAccessors` → `constructorInvoker`（接口）→ 生成方法 | 0（无索引） | 0 |
| `ConstructorAccessors.newInstance(int, Object...)` | 同上 + Java 层边界/个数校验 | 2 | `parameterCounts[index]` |

**结论**：聚合层每次调用固定多付「1 次接口分派 + 1 次上界比较」。这是访问器规范 §2.1 明示的分层代价，对照设计 §8 也已把"API 层 − 机制层"定义为"聚合层功能开销，属设计取舍"。因此本文**不把聚合层路由列为优化项**：它已经省到"一次比较 + 两次数组访问"，再压缩只能改分层契约（见 §5.7 的否决项）。若确需量化剩余空间，直接读现成的 `PF-008` / `PF-009` 机制层与 `PF-001` / `PF-002` API 层差值即可，不必新建基准。

### 3.2 字节码分派本身

| 生成方法 | 结构 | 备注 |
| :--- | :--- | :--- |
| 字段通用 `get` | `checkcast` → `tableswitch 0..N-1` → `getfield` + `box` | 未分片时 `24 + 9N > 325` 即 N ≥ 34 起分片（`FieldSharding.estimateSingleBody`） |
| 字段通用 `set` | `checkcast` → `tableswitch 0..W-1` → `putfield` | `W = 0` 时方法体只剩抛异常 |
| 字段特化 getter | 两张表（可写段 + 不可写段） | 段为空则退化单表 |
| 方法 `invoke(int,Object)` (P0) | `checkcast` → `tableswitch` → `invokevirtual` + `box` | 桶内索引连续（`MethodGroup` 按参数数分桶重排） |
| 方法 `invoke1` | 同上 + 参数 `unboxOrCast` | P1 桶按参数类型排序 |
| 方法 `invoke2..5` | 同上，参数逐个 `aaload` + `unboxOrCast` | 不分片（子集小） |
| 方法 `<primitive>Invoke` | **多段** `tableswitch` 串联（每段一个返回类型连续段） | `PrimitiveMethodByteCode`，入口层无换算 |
| 方法 `invoke<Primitive>1` | 单表，覆盖该参数类型的 1 参方法 | `MethodPrimitiveP1ByteCode` |
| 构造器 `newInstance(int,Object...)` | N=1 → `DirectBody`；N>1 → 单表/分片 | 参数个数校验在 Java 层（`ConstructorByteCodeInvoker:89-99`） |
| 构造器 `newInstance()` | `new + dup + invokespecial + areturn` | 全库最短路径，无索引、无数组 |

**结论**：分派结构没有可削减的冗余。`MethodP0–P5` 的参数特化、返回类型多段表、分片阈值都是"体积 × 内联预算"的合理解，访问器规范 §2.4/§3.2 与算法文档已锁定这些不变量（`M-INV-08`、`F-INV-07`），**不建议改动布局**。

### 3.3 每次调用的分配点

| 入口 | 分配 | 说明 |
| :--- | :--- | :--- |
| `FieldAccessors.getInt/setInt` 等 16 个特化入口 | **0** | 无装箱、无数组 |
| `FieldAccessors.get/set` | 基本类型字段 1 次装箱（`Integer` 缓存可免） | `box()` 由生成类发出 |
| `MethodAccessors.invoke(int,Object)` | 基本类型返回值 1 次装箱 | |
| `MethodAccessors.intInvoke(int,Object,Object...)` | **1 个零长 `Object[]`** | Java 层可变参数，EA 可能消除，未内联时真实分配 |
| `MethodAccessors.invoke1` | 基本类型参数 1 次装箱 | |
| `MethodAccessors.invoke(int,Object,Object...)` | 调用方构造的 `Object[]` | |
| `ConstructorAccessors.newInstance()` | **0** | |
| `ConstructorAccessors.newInstance(int,Object...)` | 调用方的 `Object[]` | Record 重建场景不可避免 |
| `MethodHandleInvoker.call0..5` | 基本类型参数/返回值装箱 | 回退路径，注意 `invokeInt1` 把 `int` 直接传给 `Object` 形参 → **装箱**，与字节码路径不对称 |
| 三个域的索引查询（方法域/构造器域） | 每个候选 1 个 `Class<?>[]` 克隆 | 见 §3.4 |

### 3.4 索引查询：线性扫描 + 数组克隆

| 查询入口 | 复杂度 | 每候选操作 |
| :--- | :--- | :--- |
| `FieldAccessors.getterIndexOfName` | O(字段数) | 迭代器 + `Field.getName().equals` |
| `FieldAccessors.setterIndexOfName` | O(字段数) | 上述 + `writable[i]` |
| `FieldAccessors.getter/setterIndexOfNameAndType` | O(字段数) | 上述 + `Field.getType()` + 可写判定 |
| `FieldAccessors.getterIndexOfField` | **O(1)** | `HashMap<Field,Integer>` |
| `MethodAccessors.indexOfNameAndParams` | O(方法数) | **`Method.getParameterTypes()` 克隆 + `Arrays.equals` + `String.equals`** |
| `MethodAccessors.indexOfNameAndReturnType` | O(方法数) | 上述 + `getReturnType()` |
| `MethodAccessors.indexOfMethod` | **O(1)** | `HashMap<Method,Integer>` |
| `ConstructorAccessors.indexOfParams` | O(构造器数) | `Constructor.getParameterTypes()` 克隆 + `Arrays.equals` |
| `ConstructorAccessors.indexOfConstructor` | **O(1)** | `HashMap<Constructor,Integer>` |

关键事实：`java.lang.reflect.Executable#getParameterTypes()` 返回内部数组的**防御性克隆**。因此对 200 方法的类做一次 `indexOfNameAndParams`，会产生 **最多 200 个 `Class<?>[]`**。这是本文最确定的分配问题：不依赖 JIT、不依赖运行环境，纯源码语义。

---

## 4. 性能优化方向（按收益/风险排序）

排序原则：先做"零语义变更、纯重复计算消除"，再做"需要新契约"的，最后是"必须先测"的。

### 4.1 逐项体检：四个点名区域

| 区域 | 现状 | 结论 |
| :--- | :--- | :--- |
| **字节码生成与访问路径** | `ByteCodeSkeleton` + `MethodBodyWriter` + `ByteCodeEmitter` 三层，ASM 只出现在 `core.bytecode`；`COMPUTE_FRAMES \| COMPUTE_MAXS` | **无需优化**。三层抽象只在生成期执行一次，运行期零成本；ASM 隔离是不变量 `INV-06` |
| **invoker 双实现** | 字节码 / handle 双路径，消息前缀统一，异常差异已在 README 列表化 | **保留**。唯一可议的是回退粒度（O-4）与文档化的行为差异（A-5） |
| **resolver 缓存** | `ReflectUtil` 有 Caffeine 弱键弱值缓存；`ByteBeanMemberResolver` 与 `MethodGroup` **完全无缓存** | **主要问题**（O-1） |
| **MethodP0–P5 参数特化** | 按参数数分桶 + 桶内类型排序 + 每桶独立 tableswitch；0/1 参桶与通用入口可分片 | **布局不动**。剩余问题只在"特化入口仍带 `Object[]`"（O-3）与"整类回退"（O-4） |

### 4.2 O-1 解析与分组结果缓存（P0，收益高 / 风险低）

**证据**

- `ByteBeanMemberResolver.resolveFields/resolveMethods/resolveConstructors` 三个入口每次都重新收集、排序、构建元数据列表（`ByteBeanMemberResolver.java:82`、`:222`、`:270`），无任何缓存。
- 解析器规范 §2 已声明"解析器无状态，同一目标类重复调用应产生相同顺序和内容的列表"，不变量 `INV-08` 明确要求**重复调用结果一致**——这正是可以缓存的语义前提。
- 单次 `FieldAccessors.of(C)` 对 `C` 调 `resolveFields` 3 次、对每个父类 2 次；`MethodAccessors.of(C)` 对每个声明类额外跑一次 `MethodGroup.of(声明类).filterDeclared(声明类)`，而该方法**没有被任何缓存包住**（`MethodAccessors.java:157`、`MethodGroup.java:239-241`）。
- `MethodGroup.filterDeclared` 自身会 `createGroup`（重新分桶、重排、重分配索引，`MethodGroup.java:86-92`），即"一次解析 + 一次分组"被重复执行。

**方案**

1. 三个 resolver 入口用 `ClassValue` 缓存（与 `SimpleClassValue` 同族，随 Class 卸载回收），返回值改为不可变列表。
2. `MethodGroup` 增加 `localOf(Class)` 缓存，缓存值就是现在的 `of(type).filterDeclared(type)` 表达式——**同源同表达式**，可证明结果一致。
3. 三处调用点改为消费新入口：`MethodAccessors.createLocalIndexMap`、`MethodByteCodeInvokerGenerator.doGenerate`、`MethodHandleInvoker.create`。

**可直接照抄的完整示例代码**

新增/替换 `bytebean-core/src/main/java/io/github/archtiger/bytebean/core/support/resolver/ByteBeanMemberResolver.java` 中的三个入口与缓存字段（其余方法体不变，只把原 `resolveXxx` 方法体整体改名为 `doResolveXxx` 并删掉其中的 `validateCommon` 调用）：

```java
    // ══════════════════════════════════════════════════════════════
    // 解析结果缓存：ClassValue 按类强引用，随 Class 卸载自动回收
    // 依据：解析器规范 §2「同一目标类重复调用应产生相同顺序和内容」、不变量 INV-08
    // ══════════════════════════════════════════════════════════════

    /** 字段解析结果缓存；值为不可变列表，供多个访问器共享。 */
    private static final ClassValue<List<FieldAccessMeta>> FIELDS_CACHE = new ClassValue<>() {
        @Override
        protected List<FieldAccessMeta> computeValue(Class<?> type) {
            return List.copyOf(doResolveFields(type));
        }
    };

    /** 方法解析结果缓存。 */
    private static final ClassValue<List<MethodAccessMeta>> METHODS_CACHE = new ClassValue<>() {
        @Override
        protected List<MethodAccessMeta> computeValue(Class<?> type) {
            return List.copyOf(doResolveMethods(type));
        }
    };

    /** 构造器解析结果缓存。 */
    private static final ClassValue<List<ConstructorAccessMeta>> CONSTRUCTORS_CACHE = new ClassValue<>() {
        @Override
        protected List<ConstructorAccessMeta> computeValue(Class<?> type) {
            return List.copyOf(doResolveConstructors(type));
        }
    };

    /**
     * 解析字段访问元数据，按索引顺序排列（结果按目标类缓存）。
     * <p>
     * 校验放在缓存之前：入参为 null / primitive / void / 数组时异常语义与缓存无关，必须每次判定。
     *
     * @param targetClass 目标类
     * @return 不可变字段访问元数据列表；无可用字段时返回空列表
     */
    public static List<FieldAccessMeta> resolveFields(Class<?> targetClass) {
        validateCommon(targetClass);
        return FIELDS_CACHE.get(targetClass);
    }

    /**
     * 解析方法访问元数据，按索引顺序排列（结果按目标类缓存）。
     *
     * @param targetClass 目标类
     * @return 不可变方法访问元数据列表；无可用方法时返回空列表
     */
    public static List<MethodAccessMeta> resolveMethods(Class<?> targetClass) {
        validateCommon(targetClass);
        return METHODS_CACHE.get(targetClass);
    }

    /**
     * 解析构造器访问元数据，按声明顺序排列（结果按目标类缓存）。
     * <p>
     * abstract / enum 的校验在 {@link #doResolveConstructors(Class)} 内抛出；
     * ClassValue 不缓存失败结果，因此每次调用都会重新抛出，异常语义不变。
     *
     * @param targetClass 目标类
     * @return 不可变构造器访问元数据列表；无可访问构造器时返回空列表
     */
    public static List<ConstructorAccessMeta> resolveConstructors(Class<?> targetClass) {
        validateCommon(targetClass);
        return CONSTRUCTORS_CACHE.get(targetClass);
    }

    // 以下三个方法由原 resolveXxx 方法体改名而来，去掉首行 validateCommon 调用
    private static List<FieldAccessMeta> doResolveFields(Class<?> targetClass) {
        final List<Field> rawFields = ReflectUtil.getFields(targetClass);
        if (rawFields.isEmpty()) {
            return Collections.emptyList();
        }
        final List<FieldAccessMeta> result = new ArrayList<>();
        for (Field field : rawFields) {
            if (shouldSkipField(field)) {
                continue;
            }
            result.add(new FieldAccessMeta(field, !Modifier.isFinal(field.getModifiers())));
        }
        result.sort(Comparator
                .comparingInt((FieldAccessMeta access) ->
                        declaringClassDepth(targetClass, access.field().getDeclaringClass()))
                .thenComparingInt(access -> access.writable() ? 0 : 1)
                .thenComparingInt(access -> typeRank(access.field().getType()))
                .thenComparingInt(access -> fieldOrder(access.field().getDeclaringClass(), access.field())));
        return result;
    }

    private static List<MethodAccessMeta> doResolveMethods(Class<?> targetClass) {
        final List<Method> rawMethods = ReflectUtil.getMethods(targetClass);
        if (rawMethods.isEmpty()) {
            return Collections.emptyList();
        }
        final List<MethodAccessMeta> result = new ArrayList<>();
        for (Method method : rawMethods) {
            if (shouldSkipMethod(method)) {
                continue;
            }
            result.add(new MethodAccessMeta(method, true));
        }
        result.sort(Comparator
                .comparingInt((MethodAccessMeta access) ->
                        declaringClassDepth(targetClass, access.method().getDeclaringClass()))
                .thenComparingInt(access -> methodOrder(access.method().getDeclaringClass(), access.method())));
        return result;
    }

    private static List<ConstructorAccessMeta> doResolveConstructors(Class<?> targetClass) {
        validateConstructable(targetClass);
        final List<Constructor<?>> rawConstructors = ReflectUtil.getDeclaredConstructors(targetClass);
        final List<ConstructorAccessMeta> result = new ArrayList<>();
        for (Constructor<?> ctor : rawConstructors) {
            if (shouldSkipConstructor(ctor)) {
                continue;
            }
            result.add(new ConstructorAccessMeta(ctor, true));
        }
        result.sort(Comparator.comparingInt((ConstructorAccessMeta access) ->
                constructorOrder(targetClass, access.constructor())));
        return result;
    }
```

`MethodGroup` 的缓存（替换 `MethodGroup.java` 的 `of`，并新增 `localOf`）：

```java
    /** 全局视图缓存：同一目标类的方法分组只计算一次。 */
    private static final ClassValue<MethodGroup> GROUP_CACHE = new ClassValue<>() {
        @Override
        protected MethodGroup computeValue(Class<?> type) {
            return createGroup(ByteBeanMemberResolver.resolveMethods(type));
        }
    };

    /** 单声明类局部视图缓存：与基础 invoker 的局部索引空间同源，计算式与旧调用点完全一致。 */
    private static final ClassValue<MethodGroup> LOCAL_GROUP_CACHE = new ClassValue<>() {
        @Override
        protected MethodGroup computeValue(Class<?> type) {
            return of(type).filterDeclared(type);
        }
    };

    /**
     * 返回目标类的方法分组结果（结果按目标类缓存）。
     *
     * @param targetClass 目标类，非 {@code null}
     * @return 目标类的方法分组；无可访问方法时返回 {@code ok=false} 的结果
     */
    public static MethodGroup of(Class<?> targetClass) {
        return GROUP_CACHE.get(targetClass);
    }

    /**
     * 返回指定声明类自身声明方法的分组视图（局部索引空间）。
     * <p>
     * 聚合层建局部索引映射、两个基础 invoker 建表都必须用本入口，
     * 保证局部索引与 {@link #of(Class)} 全局视图的桶序一致（不变量 M-INV-03）。
     *
     * @param declaringClass 声明类，非 {@code null}
     * @return 局部方法分组；该类无可访问方法时返回 {@code ok=false} 的结果
     */
    public static MethodGroup localOf(Class<?> declaringClass) {
        return LOCAL_GROUP_CACHE.get(declaringClass);
    }
```

三处调用点替换（**等价改写，不改语义**）：

```java
// MethodAccessors.createLocalIndexMap（原 MethodAccessors.java:155-161）
private static Map<Method, Integer> createLocalIndexMap(Class<?> declaringClass) {
    Map<Method, Integer> localIndexMap = new LinkedHashMap<>();
    for (MethodIdentify identify : MethodGroup.localOf(declaringClass).methodAllList()) {
        localIndexMap.put(identify.access().method(), identify.index());
    }
    return localIndexMap;
}

// MethodByteCodeInvokerGenerator.doGenerate（原 MethodByteCodeInvokerGenerator.java:77）
final MethodGroup methodGroup = MethodGroup.localOf(targetClass);

// MethodHandleInvoker.create（原 MethodHandleInvoker.java:83）
MethodGroup methodGroup = MethodGroup.localOf(targetClass);
```

> `localOf(targetClass)` 与旧代码 `MethodGroup.of(targetClass).filterDeclared(targetClass)` 是同一表达式，只是加了缓存，因此 `localIndexMap` 的键值对与旧实现逐项相同——这一点由不变量 M-INV-03 与现有 `MethodDiscoveryConsistencyTest` 共同锁定。

**收益**：访问器创建期由"3～7 次全量解析"降到"1 次"，且父类解析结果被子类共享。S5 场景（批量建索引）是纯线性改善。
**风险**：低。唯一需要确认的是"消费方不修改返回列表"——已逐处核对（`FieldSharding/ConstructorSharding` 只用 `subList`，其余只 `stream`/下标读取），全部满足。
**验证**：
1. 现有测试全绿（`ByteBeanMemberResolverTest` 已断言"两次调用结果一致"，`:187-188`）。
2. 新增一条断言：在测试夹具类上统计 `doResolveFields` 的调用次数（包内可见计数器或 `System.Logger` DEBUG），断言第二次 `FieldAccessors.of` 后不再增长。
3. 启动基准见 §7 的 `PF-011` 建议。

### 4.3 O-2 索引查询哈希化、去克隆（P0，收益高 / 风险低）

**证据**

- `MethodAccessors.indexOfNameAndParams`（`MethodAccessors.java:191-204`）对每个方法调 `method.getParameterTypes()`；JDK 该方法返回**克隆数组**，因此单次查询最多产生 `O(方法数)` 个 `Class<?>[]`。
- `FieldAccessors.getterIndexOfName`（`FieldAccessors.java:197-207`）遍历 `Map<Field,Integer>` 并调 `Field.getName()`；`setterIndexOfName`（`:216-225`）还要读 `writable[]`。
- 已有 O(1) 入口（`indexOfMethod` / `getterIndexOfField` / `indexOfConstructor`）证明"哈希化"与现有语义（首命中、`-1` 未命中、null 抛 NPE）可以共存。

**方案**：构建期把"名称 → 槽位数组"表建好，槽位数组按统一索引升序排列，首元素即"首命中"，完全复刻现有首命中语义；查询期只做一次 `HashMap` 查找 + 该名下重载的线性扫描（通常 1～2 项），**零克隆、零迭代器**。

**可直接照抄的完整示例代码**

`FieldAccessors`（替换查询方法并补构造期建表）：

```java
    /** 字段名 → 同名字段槽位（按统一索引升序；首元素即「首命中」）。 */
    private final Map<String, FieldSlot[]> slotsByName;

    /** 单字段查询槽位：类型、统一索引、可写标记在构建期固化，查询期不再回调反射。 */
    private record FieldSlot(Class<?> type, int index, boolean writable) {
    }

    // 构造器尾部追加建表；fieldIndexes 的迭代顺序就是统一索引顺序
    private static Map<String, FieldSlot[]> buildSlotsByName(Map<Field, Integer> fieldIndexes, boolean[] writable) {
        final Map<String, List<FieldSlot>> building = new LinkedHashMap<>();
        for (Map.Entry<Field, Integer> entry : fieldIndexes.entrySet()) {
            final Field field = entry.getKey();
            final int index = entry.getValue();
            building.computeIfAbsent(field.getName(), key -> new ArrayList<>(2))
                    .add(new FieldSlot(field.getType(), index, writable[index]));
        }
        final Map<String, FieldSlot[]> frozen = new LinkedHashMap<>(building.size() * 2);
        building.forEach((name, slots) -> frozen.put(name, slots.toArray(new FieldSlot[0])));
        return Collections.unmodifiableMap(frozen);
    }

    /**
     * 按字段名获取字段索引。
     *
     * @param fieldName 字段名，不能为 null
     * @return 字段索引，若不存在则返回 -1
     * @throws NullPointerException fieldName 为 null
     */
    public int getterIndexOfName(String fieldName) {
        Objects.requireNonNull(fieldName, "fieldName must not be null");
        final FieldSlot[] slots = slotsByName.get(fieldName);
        return slots == null ? ExceptionCode.INVALID_INDEX : slots[0].index();
    }

    /**
     * 按字段名获取字段设置器索引（只认可写字段）。
     *
     * @param fieldName 字段名，不能为 null
     * @return 字段设置器索引，若不存在或不可写则返回 -1
     * @throws NullPointerException fieldName 为 null
     */
    public int setterIndexOfName(String fieldName) {
        Objects.requireNonNull(fieldName, "fieldName must not be null");
        final FieldSlot[] slots = slotsByName.get(fieldName);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (FieldSlot slot : slots) {
            if (slot.writable()) {
                return slot.index();
            }
        }
        return ExceptionCode.INVALID_INDEX;
    }

    // 名称与类型同时精确匹配，类型按 Class 引用相等判定
    private int indexOfNameAndType(String fieldName, Class<?> fieldType, boolean requireWritable) {
        Objects.requireNonNull(fieldName, "fieldName must not be null");
        Objects.requireNonNull(fieldType, "fieldType must not be null");

        final FieldSlot[] slots = slotsByName.get(fieldName);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (FieldSlot slot : slots) {
            if (slot.type() == fieldType && (!requireWritable || slot.writable())) {
                return slot.index();
            }
        }
        return ExceptionCode.INVALID_INDEX;
    }
```

构造器改为（`of()` 的后面三行同步调整）：

```java
    private FieldAccessors(FieldInvoker[] fieldInvokers,
                           int primaryCount,
                           boolean[] writable,
                           int[] localIndexes,
                           Map<Field, Integer> fieldIndexes) {
        this.fieldInvokers = fieldInvokers;
        this.totalCount = fieldInvokers.length;
        this.primaryInvoker = fieldInvokers[0];
        this.primaryLimit = primaryCount;
        this.directPrimary = primaryCount == this.totalCount;
        this.writable = writable;
        this.localIndexes = localIndexes;
        this.fieldIndexes = fieldIndexes;
        this.slotsByName = buildSlotsByName(fieldIndexes, writable);
    }
```

`MethodAccessors`：

```java
    /** 方法名 → 同名方法槽位（按统一索引升序；首元素即「首命中」）。 */
    private final Map<String, MethodSlot[]> slotsByName;

    /** 单方法查询槽位：参数类型、返回类型、统一索引在构建期固化。 */
    private record MethodSlot(Class<?>[] parameterTypes, Class<?> returnType, int index) {
    }

    // methodIndexes 的迭代顺序就是统一索引顺序；getParameterTypes 只在构建期调一次
    private static Map<String, MethodSlot[]> buildSlotsByName(Map<Method, Integer> methodIndexes) {
        final Map<String, List<MethodSlot>> building = new LinkedHashMap<>();
        for (Map.Entry<Method, Integer> entry : methodIndexes.entrySet()) {
            final Method method = entry.getKey();
            building.computeIfAbsent(method.getName(), key -> new ArrayList<>(2))
                    .add(new MethodSlot(method.getParameterTypes(), method.getReturnType(), entry.getValue()));
        }
        final Map<String, MethodSlot[]> frozen = new LinkedHashMap<>(building.size() * 2);
        building.forEach((name, slots) -> frozen.put(name, slots.toArray(new MethodSlot[0])));
        return Collections.unmodifiableMap(frozen);
    }

    /**
     * 按方法名与参数类型精确匹配统一索引。
     *
     * @param methodName 方法名，非 null
     * @param paramTypes 参数类型列表，非 null，按声明顺序精确匹配
     * @return 匹配的统一索引；未匹配到时返回 -1
     * @throws NullPointerException methodName 或 paramTypes 为 null
     */
    public int indexOfNameAndParams(String methodName, Class<?>... paramTypes) {
        Objects.requireNonNull(methodName, "methodName must not be null");
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");

        final MethodSlot[] slots = slotsByName.get(methodName);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (MethodSlot slot : slots) {
            if (Arrays.equals(paramTypes, slot.parameterTypes())) {
                return slot.index();
            }
        }
        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 按方法名、返回类型与参数类型精确匹配统一索引。
     *
     * @param methodName 方法名，非 null
     * @param returnType 返回类型，非 null，按 Class 引用相等判定
     * @param paramTypes 参数类型列表，非 null，按声明顺序精确匹配
     * @return 匹配的统一索引；未匹配到时返回 -1
     * @throws NullPointerException methodName、returnType 或 paramTypes 为 null
     */
    public int indexOfNameAndReturnType(String methodName, Class<?> returnType, Class<?>... paramTypes) {
        Objects.requireNonNull(methodName, "methodName must not be null");
        Objects.requireNonNull(returnType, "returnType must not be null");
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");

        final MethodSlot[] slots = slotsByName.get(methodName);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (MethodSlot slot : slots) {
            if (slot.returnType() == returnType && Arrays.equals(paramTypes, slot.parameterTypes())) {
                return slot.index();
            }
        }
        return ExceptionCode.INVALID_INDEX;
    }
```

对应的构造器尾部赋值（其余赋值语句不变）：

```java
        this.methodIndexes = methodIndexes;
        this.slotsByName = buildSlotsByName(methodIndexes);
```

`ConstructorAccessors`（按参数个数分桶，`indexOfParams` 从 O(构造器数) 降到 O(同参数量)，同时配 A-3 的零参重载）：

```java
    /** 参数个数 → 同参数量构造器槽位（按声明顺序，即索引升序）。 */
    private final Map<Integer, ConstructorSlot[]> slotsByArity;

    private record ConstructorSlot(Class<?>[] parameterTypes, int index) {
    }

    private static Map<Integer, ConstructorSlot[]> buildSlotsByArity(Map<Constructor<?>, Integer> indexes) {
        final Map<Integer, List<ConstructorSlot>> building = new LinkedHashMap<>();
        for (Map.Entry<Constructor<?>, Integer> entry : indexes.entrySet()) {
            final Constructor<?> constructor = entry.getKey();
            building.computeIfAbsent(constructor.getParameterCount(), key -> new ArrayList<>(2))
                    .add(new ConstructorSlot(constructor.getParameterTypes(), entry.getValue()));
        }
        final Map<Integer, ConstructorSlot[]> frozen = new LinkedHashMap<>(building.size() * 2);
        building.forEach((arity, slots) -> frozen.put(arity, slots.toArray(new ConstructorSlot[0])));
        return Collections.unmodifiableMap(frozen);
    }

    /**
     * 获取构造器索引。
     *
     * @param paramTypes 构造器参数类型，非 null
     * @return 构造器索引；未匹配到时返回 -1
     * @throws NullPointerException paramTypes 为 null
     */
    public int indexOfParams(Class<?>... paramTypes) {
        Objects.requireNonNull(paramTypes, "paramTypes must not be null");
        final ConstructorSlot[] slots = slotsByArity.get(paramTypes.length);
        if (slots == null) {
            return ExceptionCode.INVALID_INDEX;
        }
        for (ConstructorSlot slot : slots) {
            if (Arrays.equals(paramTypes, slot.parameterTypes())) {
                return slot.index();
            }
        }
        return ExceptionCode.INVALID_INDEX;
    }

    /**
     * 获取无参构造器索引；等价于 {@code indexOfParams(new Class<?>[0])} 但不分配数组。
     *
     * @return 无参构造器索引；不存在时返回 -1
     */
    public int indexOfParams() {
        final ConstructorSlot[] slots = slotsByArity.get(0);
        return slots == null ? ExceptionCode.INVALID_INDEX : slots[0].index();
    }
```

**收益**：查询从 O(n) + n 次克隆降到 O(1) + O(同名重载数)，消除全部克隆分配。S3（规则引擎全量解析）与 S2（复制计划构建期逐属性 `indexOfMethod` 之外的名查询）直接受益。
**风险**：低。构建期多一个 map 与小对象数组（100 字段约 +100 个小记录，与原 `LinkedHashMap<Field,Integer>` 同量级）；首命中语义由"按索引升序插入、取首个匹配"保证。
**验证**：
1. 既有 `FieldAccessorsTest` / `MethodAccessorsTest` / `ConstructorAccessorsTest` 与两套 boundary 测试即为回归集（首命中、`-1`、NPE 三类断言都在）。
2. 新增 `PF-010` 索引查询基准（完整代码见 §7.2），对比改造前后 `indexOfNameAndParams` 的 `avgt` 与 `gc.alloc.rate`。

### 4.4 O-3 参数装配与返回类型特化的零分配补全（P1，收益中 / 风险低）

**现状**：`invoke`/`invoke1..5` 已消除参数数组，但**返回类型特化入口仍是 `Object...`**（`MethodInvoker.java:101-178`），因此"既要不装箱又要不分配"只能靠调用方 `invoke(index, instance)` + 手工拆箱；`intInvoke(index, instance)` 每次带一个零长 `Object[]`。同理 `ConstructorInvoker` 没有任何装配特化。

**建议**（按性价比排序，只做前两条）：

1. `MethodInvoker` 增加 8 个零参定长重载：`intInvoke(int, Object)`、`longInvoke(int, Object)`…（名称与现有 `<type>Invoke` 一致，仅少一个可变参数）。
2. 生成器为这 8 个入口各生成一个方法体：直接复用 `PrimitiveMethodByteCode`，但传 0 参桶。
3. （可选）构造器域增加 `newInstance(int, Object)` / `(int, Object, Object)` / `(int, Object, Object, Object)`。**注意**：这对 `BeanCopier` 的 Record 重建没有收益（那里的 `Object[]` 是计划本身组装出来的，无法省掉），只对"调用方静态知道参数个数"的直接用户有效，因此优先级低于前两条。

**可直接照抄的完整示例代码**

接口（以 `int` 为例，其余 7 个同构；用 `default` 保证既有实现不破）：

```java
    /**
     * 调用无参方法，返回 int 类型结果（避免装箱，也不创建参数数组）。
     *
     * @param index    方法索引
     * @param instance 目标实例，非null
     * @return 方法返回值（int 类型）
     * @throws IllegalArgumentException 如果索引越界或返回类型不是 int
     */
    default int intInvoke(int index, Object instance) {
        final Object result = invoke(index, instance);
        if (result instanceof Integer value) {
            return value;
        }
        throw new IllegalArgumentException("Method result at index " + index + " is not int");
    }
```

生成器（在 `MethodByteCodeInvokerGenerator.createClass` 的返回类型特化循环后追加）：

```java
            // 零参 + 基本返回类型特化：<primitive> <primitive>Invoke(int, Object)
            // 只传 0 参桶，写入器按返回类型扫描连续段；调用方无需构造 Object[]
            for (Class<?> primitiveType : PRIMITIVE_TYPES) {
                skeleton.defineMethod(primitiveType.getName() + "Invoke", primitiveType,
                        new Class<?>[]{int.class, Object.class},
                        new PrimitiveMethodByteCode(targetClass, methodGroup.method0List(), primitiveType));
            }
```

> `PrimitiveMethodByteCode` 无需任何改动即可用于 0 参桶：它按"列表下标即局部索引"分派，而 0 参桶的局部索引正是 `0..n0-1`；参数装配循环 `for (j < paramTypes.length)` 在 0 参场景下是零次迭代，因此不会读 `Object[]` 所在的 slot 3。这是本项改动量最小的原因。

聚合层转发（`MethodAccessors` 每个新增入口一行，与现有 25 个入口同构）：

```java
    @Override
    public int intInvoke(int index, Object instance) {
        if (directPrimary || isPrimaryIndex(index)) {
            return primaryInvoker.intInvoke(index, instance);
        }
        return methodInvokers[index].intInvoke(localIndexes[index], instance);
    }
```

**收益**：每次调用少 1 个零长数组、且对 0 参 getter 保持免装箱。对循环里按索引求和的场景（报表聚合）可见。
**风险**：低。用 `default` 方法 → 现有实现类与旧生成类零改动；`intInvoke(int,Object)` 与 `intInvoke(int,Object,Object...)` 在 Java 重载解析下不冲突（定长优先）。
**验证**：`PF-002` 增加"0 参 getter + 返回类型特化"点位，读 `gc.alloc.rate.norm`；`MethodHandleInvoker` 不实现新入口时会走 default（多一次装箱），因此对比时应显式标注回退路径。

### 4.5 O-4 整类回退 → 逐入口回退（P2，先测后改）

**问题**：`ByteBeanConstant.METHOD_BYTE_CODE_BUDGET_SCORE_THRESHOLD = 0.13` 判定的是**通用 `invoke` 全量分派方法体**（`ByteCodeBudgetScore.estimateMethodCodeBytes`），但一旦超阈值，整个类（含 0 参桶、1 参桶、返回类型特化）都退回 `MethodHandle`。而 0 参桶的方法体只有 `4 × 桶内方法数 + 13` 字节，与通用入口的体积无关。

**候选方案**：生成类照常生成全部特化入口，只把通用 `invoke(int, Object, Object[])` 交给句柄实现，由 Java 层组合：

```java
/**
 * 混合入口的方法访问器：特化入口走生成类，通用 invoke 走句柄。
 * <p>
 * 仅在「通用入口体积超预算、但特化入口在预算内」的大方法数类上使用；
 * 与整类回退相比，热点 getter/setter 保留字节码路径。
 */
final class SplitMethodInvoker implements MethodInvoker {
    private final MethodInvoker specialized;
    private final MethodInvoker general;

    SplitMethodInvoker(MethodInvoker specialized, MethodInvoker general) {
        this.specialized = specialized;
        this.general = general;
    }

    @Override
    public Object invoke(int index, Object instance, Object... arguments) {
        return general.invoke(index, instance, arguments);
    }

    @Override
    public Object invoke(int index, Object instance) {
        return specialized.invoke(index, instance);
    }

    @Override
    public Object invoke1(int index, Object instance, Object arg0) {
        return specialized.invoke1(index, instance, arg0);
    }
    // invoke2..invoke5、8 个 <type>Invoke、8 个 invoke<Type>1 同构委派到 specialized
}
```

**为什么定为 P2（先测）**：

1. 要在**不改生成器骨架**的前提下实现，需要生成器支持"跳过通用入口"并为此留一个满足接口的存根；`ByteCodeSkeleton` 目前只发默认构造器，无法注入 `general` 引用。要么扩骨架（构造器带参），要么让 `SplitMethodInvoker` 全量委派——后者代码量 25 个方法，但零生成器改动。
2. 一旦成立，同一个类里"部分入口走字节码、部分走句柄"，两条路径的异常消息差异（README「异常访问」已按域列出）会第一次出现在**同一个访问器实例**上，需要 README 与访问器规范 `M-INV-07` 同步修订。
3. 0.13 阈值是实测校准值（`ByteBeanConstant` 注释），说明"超阈值后整类退句柄平均意义上是更优的"。要证明"只退通用入口更好"，必须补一个 700+ 方法类、按入口类型分组的基准。

**验证方式（先做这步，不改代码）**：新增 `PF-012`「大方法数类入口分化基准」，对同一个 800 方法夹具分别测 `invoke(int,Object)`（0 参桶）、`invoke1`、`invoke(int,Object,Object[])` 在（a）整类回退、（b）临时放开阈值强制字节码 两种情况下的 `avgt`。若（b）在 P0/P1 桶上明显优于（a），再启动 O-4。

### 4.6 O-5 字段域阈值 450 重估（P2，收益低～中 / 风险低）

`docs/core/算法/Field字节码算法.md` §6 已经写明："`FIELD_SHARDING_THRESHOLD_VALUE` 原本卡的是特化方法的 `4N` 表，新布局下约束来自通用 get 的 `4N+13`，是否上调需实测"。也就是说这是**仓库自己登记的技术债**，本文只确认它仍然存在：`FieldByteCodeInvokerGenerator.java:78-80` 在 `fields.size() > 450` 时直接返回 `FAIL`，整类退 VarHandle。

**建议**：先重估阈值，再把"整类回退"细化为"仅通用入口回退"。理由：`FieldSharding.decide` 已经能对任意 N 算出片宽（`shift=2..7`，`K` 片 router + 叶子），字段数大时通用入口本来就会被分片；而 16 个特化入口只覆盖各自类型的连续小段，**体积与 N 基本无关**（`4k+13`）。450 是旧布局（未分片、特化入口发全量 `4N` 表）下的**性能拐点**，分片落地后是否仍然成立，仓库自己在算法文档 §6 列为待测项。若实测拐点上移，则"因字段数超限就把 16 个特化入口一起砍掉"是可避免的损失。

**验证**：`PF-006` 把规模点扩到 450 / 600 / 900，分别测 VarHandle 回退与"仅通用入口分片"的字节码路径。

### 4.7 O-6 `ReflectUtil` 弱值缓存与强引用缓存对齐（P2，收益低 / 风险低）

`ReflectUtil.newCache` 使用 `weakKeys().weakValues()`（`ReflectUtil.java:249-254`），注释说明是"不长时间占用反射元数据"。副作用：GC 回收值之后，下次访问会用 `collectFields/collectMethods` **重新反射**（`getDeclaredFields` + 沿父类链遍历 + `trySetAccessible`），而这条路径的调用方（`resolveFields` 等）完全无感知。

O-1 落地后，解析结果会以 `ClassValue` 强引用持有 `Field`/`Method` 对象，弱值缓存对已解析类**不再起回收作用**，但语义上两套缓存策略并存，容易误判"反射视图会被回收"。建议统一为 `weakKeys()` + 强值（值随 Class 卸载回收），并同步修改 `ReflectUtil` 类注释。

**风险**：低；唯一影响是每个类的反射视图列表常驻，量级等于 JDK 自身已持有的 `Method`/`Field` 元数据。
**验证**：长时间运行的 GC 日志中 `ReflectUtil` 相关重算次数（可通过临时计数器观察）；元空间与堆占用对比。

### 4.8 O-7 隐藏类生成成本（观察项，不提案）

每个目标类固定生成 1 个隐藏类，字段域 18 个方法、方法域 23 个方法体、构造器域 3 个。S5 场景下（数千类）这会体现为类加载与元空间开销。**不建议做"按需生成入口"**：需要调用方声明用法，破坏"`of()` 后即可用任意入口"的模型，收益无法证明。只在 `PF-011` 中记录"每类创建耗时 / 每类元空间"作为基线。

---

## 5. 对外 API 是否需要优化

**结论：需要，但属于"补齐与收敛"，不属于"重新设计"。** 现有 API 的形状（`of` → `Holder` → 索引 → 按索引访问）与 README 契约一致，且 `invoke1..5` / `getInt` / `newInstance()` 这些"按场景剪裁"的入口已经把最热的形态覆盖住了。缺口集中在"查询侧"与"演进规则"。

### 5.1 A-1 索引查询：不改签名，只改实现（P0）

见 §4.3。对外签名、返回值、异常完全不变，只是从 O(n) 变 O(1)、从"每候选一次克隆"变"零克隆"。**唯一可见变化**是极端场景下的耗时与分配，不需要改 README。

### 5.2 A-2 补 `indexOfName` 与成员名反查（P1）

**问题**：README「索引查询方法命名规则」把 `Name` 列为合法维度，字段域已落地（`getterIndexOfName` / `setterIndexOfName`），但**方法域只有 `NameAndParams` / `NameAndReturnType` / `Method`**。真实业务里"按名定位 setter / getter"（不关心重载）是常态：MyBatis 的 resultMap、Spring 的 `BeanWrapper`、各类对象映射器都是先拿名字再找成员。当前只能用 `indexOfNameAndParams(name)`（对无参方法恰好有效）或自行反射。

更关键的是**反查缺失**：core 不提供"索引 → 名称/签名"，所以任何想做"名称 → 索引"表的消费方都必须自己反射遍历一遍成员。`BeanNamingUtil` 就是这么长出来的（`getterMap/setterMap/noArgAccessorMap`，`BeanNamingUtil.java:41-88`），它用 `ReflectUtil.getMethods` + 自己的 `public/非 static/非 synthetic/非 bridge` 过滤，而 core 的索引包含 synthetic 与 bridge（README「放开」）——**两套成员视图的准入规则并不相同**，一旦 core 调整准入，消费方的视图会静默漂移。

**建议**（纯新增，源码与二进制兼容）：

```java
    // MethodAccessors 新增
    /**
     * 按方法名匹配统一索引（不约束参数类型与返回类型）。
     * <p>
     * 命中统一索引顺序中首个同名方法；重载场景需要精确匹配时改用
     * {@link #indexOfNameAndParams(String, Class[])}。
     *
     * @param methodName 方法名，非 null
     * @return 匹配的统一索引；未匹配到时返回 -1
     * @throws NullPointerException methodName 为 null
     */
    public int indexOfName(String methodName) {
        Objects.requireNonNull(methodName, "methodName must not be null");
        final MethodSlot[] slots = slotsByName.get(methodName);
        return slots == null ? ExceptionCode.INVALID_INDEX : slots[0].index();
    }

    /**
     * 返回统一索引对应的方法名。
     * <p>
     * 与 {@link #indexOfNameAndParams(String, Class[])} 互逆：调用方可用它把索引空间
     * 转成「名称 → 索引」表，无需再反射一遍成员。
     *
     * @param index 统一索引，须在 [0, 方法总数) 内
     * @return 方法名
     * @throws IllegalArgumentException 索引越界
     */
    public String memberNameOf(int index) {
        if (index < 0 || index >= memberNames.length) {
            throw new IllegalArgumentException(MessagePrefixes.INVALID_METHOD_INDEX_PREFIX + index);
        }
        return memberNames[index];
    }
```

（`memberNames` 在 `of()` 中与 `localIndexes` 同循环建立：`new String[methodCount]`，`memberNames[i] = method.getName()`，只存名称，不持有 `Method` 引用。）

字段域对应 `fieldNameOf(int index)`（字段域已有 `getterIndexOfName`，但同样缺反查）。

**兼容性影响**：纯新增方法，无重载冲突（`indexOfName(String)` 与现有 `indexOfNameAndParams(String, Class<?>...)` 名字不同）。README 需在「公共 API」表的方法行补 `indexOfName(String)`，并在命名规则小节补一句"方法域与字段域提供 `memberNameOf` / `fieldNameOf` 反查，用于构建名称视图"。

**收益**：消费方可以删掉一套平行反射视图，消除准入规则漂移；同时把"名称 → 索引"的构建成本从两次反射降到一次。

### 5.3 A-3 `ConstructorAccessors.indexOfParams()` 零参重载（P3）

`BeanCopier.resolveNoArgConstructor`（`BeanCopier.java:262`）每份新对象都调 `indexOfParams(new Class<?>[0])`。加零参重载（§4.3 代码已含）后，调用方可省掉数组分配；同时建议 `BeanCopier` 直接依赖 `newInstance()` 的既有异常，彻底删掉这次查询（见 §6.1）。

**兼容性**：新增重载；现有 `indexOfParams()` 的调用（可变参数空参）绑定到新方法后语义相同，源码与二进制均兼容。

### 5.4 A-4 接口演进规则：`*Invoker` 不是 SPI（P2）

`MethodInvoker` 有 25 个抽象方法、`FieldInvoker` 18 个、`ConstructorInvoker` 2 个。它们都是 `public` 接口，但：
- README 的「公共 API」只列 `FieldAccessors` / `MethodAccessors` / `ConstructorAccessors`；
- 实际实现只有 core 内部的 3 个类 + core 自己生成的隐藏类；
- 访问器规范 §2.2 把"基础层工厂 / 回退工厂"列为**实现约定**。

结论：**它们事实上不是给外部实现的 SPI，但没有任何声明**。后果是"加一个入口"被视为破坏性变更，导致 API 只能冻结。建议二选一：

1. **在 javadoc 与 README 中声明**：`*Invoker` 是 core 内部实现契约，不保证外部实现兼容；新增入口可能以 `default` 方法提供。零代码改动，立刻解开演进约束。
2. 同时把**新增入口一律用 `default`**（§4.4 的示例已如此），使旧的外部实现仍能编译、运行（退化到通用入口）。

**不推荐**：把接口拆成"核心 + 特化"两个（破坏 `implements` 关系，`FieldAccessors` 就不能再直接是 `FieldInvoker`，README 的调用模型描述要重写）。

### 5.5 A-5 两条路径的异常收敛（P2，契约修订）

README「异常访问」明确登记了构造器域的差异：引用类型不兼容时字节码抛 `ClassCastException`、句柄路径"包成 `RuntimeException`"（`ConstructorHandleInvoker.java:122-124` 的 `throw new RuntimeException(e)`）。对框架作者意味着同一个 `catch` 抓不到统一类型。

**建议**：句柄路径改为"运行时异常与 `Error` 原样抛出，只有受检异常才包装"，与 `MethodHandleInvoker.callUnchecked` 的既有做法对齐（`MethodHandleInvoker.java:146-152`）：

```java
        try {
            return constructorHandles[index].invoke(args);
        } catch (RuntimeException | Error e) {
            throw e;                     // ClassCastException / NPE 原样透出，与字节码路径一致
        } catch (Throwable e) {
            throw new RuntimeException(e); // 受检异常仍包装
        }
```

**兼容性影响**：`catch (RuntimeException)` / `catch (Throwable)` 的调用方不受影响；只有精确 `catch (RuntimeException e)` 后判断 `e.getCause() instanceof ClassCastException` 的代码会受影响——README 正是唯一契约，改成"两路径一致"是**收敛**而非破坏。需要同步修改：README 构造器异常表两行、访问器规范 §3.3 异常映射表与 §5 差异表、`ConstructorInvoker测试用例.md` 中按路径分裂的断言。

### 5.6 A-6 公开面收缩：`support.*` 是内部（P1，仅标注）

README 之外，以下类型都是 `public` 且可被外部引用：`ByteBeanMemberResolver`、`ReflectUtil`、`ClassNameUtil`、`MessagePrefixes`、`ExceptionCode`、`ByteBeanConstant`、`ByteCodeBudgetScore`、`SimpleClassValue`、`MethodGroup`、`MethodIdentify`、`FieldAccessMeta`、`MethodAccessMeta`、`ConstructorAccessMeta`、`ByteCodeGenerateResult`、`Holder`、`ByteCodeSkeleton`、`ByteCodeEmitter`、`ByteCodeLabel`、`MethodBodyWriter`。其中只有 `Holder` 是契约的一部分（`of()` 的返回类型）。

建议：
1. 在 `io.github.archtiger.bytebean.core.support` 及各子包加 `package-info.java`，声明"不属于对外契约，随版本演进"；
2. 需要外部可见但非契约的类型（`ByteBeanMemberResolver`、`ReflectUtil`）加 `@Internal` 注解（自定义 `@interface`，`@Documented @Retention(SOURCE)`）；
3. 1.0 前把纯内部类型（`MethodGroup`、`SimpleClassValue`、`ByteCodeGenerateResult`、`ByteCodeEmitter`/`MethodBodyWriter`/`ByteCodeLabel`）降为包私有，代价是生成器与写入器需要在同包——属于结构性重构，应在主版本做。

**兼容性**：第 1、2 步零破坏；第 3 步是二进制不兼容（`NoSuchMethodError` 风险），只在主版本做。

### 5.7 明确"不建议"的 API 改动

| 想法 | 否决理由 |
| :--- | :--- |
| `Holder` → `Optional` | `Optional` 每次 `of()` 分配一个包装；`Holder` 是 record + 共享 `EMPTY`，语义等价且更省。补 `@Nullable` 标注即可 |
| 给每个属性返回"绑定访问器"（`Function<Object,Object>`） | 复制/映射框架把访问器存进数组后调用点仍然跨类型，JIT 看到的是 megamorphic 调用；收益无法证明，API 面却翻倍 |
| 把 `FieldAccessors` 从 `FieldInvoker` 上摘下来 | 破坏 README 的"统一调用模型"叙述与既有入参类型，零收益 |
| 提供 `ofUnchecked(Class)` 直接返回访问器、失败抛异常 | 与 README "空 Holder" 语义冲突；`holder.value()` 已经足够便宜 |

---

## 6. 跨模块发现：core 的消费方用法问题

这两条不属于 core 缺陷，但**直接决定了 core 的真实业务表现**，且修复成本都低于任何 core 优化。

### 6.1 `BeanCopier.copy` 每份对象做一次无参构造器扫描

`BeanCopier.resolveNoArgConstructor`（`BeanCopier.java:254-270`）先 `indexOfParams(new Class<?>[0])` 判存在性，再 `newInstance()`。而 `newInstance()` 在缺无参构造器时已经抛 `IllegalArgumentException("No no-arg constructor: <FQN>")`（字节码路径 `ConstructorP0ByteCode.java:39-42`、句柄路径 `ConstructorHandleInvoker.java:128-131`），消息与 README 一致。

**建议**：删掉 `indexOfParams` 查询，直接 `accessors.newInstance()`；需要区分"无可访问构造器"与"缺无参构造器"时再保留 `holder.isEmpty()` 判定即可。收益：每份对象少 1 次 `O(构造器数)` 扫描 + 1 次空数组分配。风险：`newInstance()` 抛出的消息与现有自造消息不同（现有是自造文案），需确认 `BeanCopierBoundaryTest` 的断言。

**状态（0.6.0 已落地，方案与建议不同）**：保留两条自造消息（因此不采用"直接 `newInstance()`"），改为把 `ConstructorAccessors` 解析与无参构造器存在性校验收进创建入口计划、按类型对缓存，每份对象只调用一次零参 `newInstance()`；`indexOfParams()` 不再出现在复制热路径。`copyInto` 不经过该校验，缺无参构造器的合法就地写目标照常成功。用例 FT-037，规范同步见 `docs/extensions/规范/ai-BeanCopier设计规范.md` §3.4 / INV-09。

### 6.2 `ConverterRegistry` 入口每份复制重建计划

`BeanCopier` 的 `resolveCopierFresh`（`BeanCopier.java:237-239`）在 `registry != null` 时被调用，`CopyResolver.resolve` 每次重新走 `BeanNamingUtil.setterMap/getterMap`（每次新建、未缓存，`BeanNamingUtil.java:198-204`）+ 逐属性 `indexOfMethod` + `ConstructorAccessors.of`。而计划本身**与 registry 无关**（`CopyPlanBuilder` 的 lambda 把 registry 作为运行期参数，`CopyPlanBuilder.java:112-160`），`CopyResolver` 的类注释也写明"不需要额外的缓存键"（`CopyResolver.java:19-20`）。

**建议**：`copy(..., registry)` / `copyInto(..., registry)` 一律走 `resolveCopier`（缓存），删除 `resolveCopierFresh`。收益量级：把"每份对象一次完整反射配对"降到"每类型对一次"，这是本文估算的**最大单点收益**，且不涉及 core。

**状态（0.6.0 已落地）**：`resolveCopierFresh` 已删除，四个入口共用按类型对缓存的计划；配对与 registry 无关，转换仍在执行期按当次注册表查表。用例 FT-035 / FT-036 / EB-045 / EB-046，规范同步见 `docs/extensions/规范/ai-BeanCopier设计规范.md` §3.4。§6.1 的 `resolveNoArgConstructor` 存在性判定未动。

> 两条都属于 `bytebean-extensions`，本文只记录、不修改；若要做，应各自走 `docs/extensions/规范/ai-BeanCopier设计规范.md` 的变更流程。

---

## 7. 落地顺序与验证矩阵

### 7.1 顺序

| 批次 | 内容 | 前置 | 交付物 |
| :- | :--- | :--- | :--- |
| 1 | O-1 + O-2（纯实现，零契约变更） | 无 | 代码 + 现有测试全绿 + `PF-010`/`PF-011` 数据 |
| 2 | A-6 第 1/2 步 + A-4 文档声明 + A-3 重载 | 批次 1 | 文档与 `package-info`，README 补 API 表两行 |
| 3 | A-2（`indexOfName` + `memberNameOf`） | 批次 1（复用 `slotsByName`） | README「公共 API」与命名规则同步 |
| 4 | O-3（零参返回类型特化，写入器零改动） | 批次 1 | `MethodInvoker` default + 生成器 8 行 + 聚合层 8 个转发 |
| 5 | O-5（字段阈值）与 A-5（异常收敛） | 有 `PF-006` / `PF-012` 数据 | 契约修订 + 测试用例同步 |
| 6 | O-4（逐入口回退）、A-6 第 3 步 | 批次 5 数据 + 主版本窗口 | 结构性变更 |

### 7.2 验证方式

| 优化 | 验证 |
| :--- | :--- |
| O-1 | 现有 `ByteBeanMemberResolverTest`（已断言两次调用一致）+ 新增"解析只发生一次"的计数断言；`PF-011` 启动基准 |
| O-2 | 现有三大 `Accessors` 测试 + 两套 boundary 测试；`PF-010` 索引查询基准（下附完整代码） |
| O-3 | `PF-002` 增加 0 参 + 返回类型特化点位，读 `gc.alloc.rate.norm` |
| O-5 | `PF-006` 扩规模点至 450/600/900 |
| O-4 | `PF-012` 大方法数类入口分化（先测后改） |
| A-2/A-3 | 新增功能测试（命中/未命中/越界/NPE），并核对 README 表格 |
| A-5 | 构造器域按路径分裂的断言合并为一套 |

`PF-010` 与 `PF-011`、`PF-012` 是**新增编号**，落地时须同步 `docs/core/性能基准/性能对照设计.md` 的分类表与 `docs/文档索引.md`。

`PF-010` 完整示例（可直接放入 `bytebean-benchmarks/src/main/java/io/github/archtiger/bytebean/benchmarks/core/accessor/AccessorIndexLookupBenchmark.java`，仅在 `-Pbenchmark` 下构建）：

```java
package io.github.archtiger.bytebean.benchmarks.core.accessor;

import io.github.archtiger.bytebean.benchmarks.core.fixtures.entity.Field100Entity;
import io.github.archtiger.bytebean.core.FieldAccessors;
import io.github.archtiger.bytebean.core.MethodAccessors;
import io.github.archtiger.bytebean.core.support.model.Holder;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 索引查询基准（JMH 用例 PF-010，API 层）。
 * <p>
 * 只度量「名称 / 签名 / 反射对象 → 索引」的查询成本，不做任何成员访问，
 * 用于校准索引查询哈希化前后的差异，以及区分「按名查询」与「按反射对象查询」的量级。
 * 查询结果必须被消费，否则 JMH 的 DCE 会删掉整个调用。
 *
 * @author ByteBean Dev
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 3, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class AccessorIndexLookupBenchmark {

    /** 取靠后的字段 / 方法名，避免线性扫描在首个元素即命中而低估成本。 */
    private static final String FIELD_NAME = "field95";
    private static final String GETTER_NAME = "getField95";

    private FieldAccessors fields;

    private MethodAccessors methods;

    private Method getterMethod;

    /**
     * 预热阶段完成访问器创建，保证两个查询入口都在缓存命中态下被测。
     *
     * @throws NoSuchMethodException 夹具中不存在目标 getter 时抛出
     */
    @Setup(Level.Trial)
    public void setup() throws NoSuchMethodException {
        final Holder<FieldAccessors> fieldHolder = FieldAccessors.of(Field100Entity.class);
        if (fieldHolder.isEmpty()) {
            throw new IllegalStateException("FieldAccessors creation failed for Field100Entity");
        }
        this.fields = fieldHolder.value();

        final Holder<MethodAccessors> methodHolder = MethodAccessors.of(Field100Entity.class);
        if (methodHolder.isEmpty()) {
            throw new IllegalStateException("MethodAccessors creation failed for Field100Entity");
        }
        this.methods = methodHolder.value();
        this.getterMethod = Field100Entity.class.getMethod(GETTER_NAME);
    }

    /**
     * 字段按名查询：线性扫描 + Field.getName 的现状基线。
     *
     * @return 字段统一索引
     */
    @Benchmark
    public int fieldIndexOfName() {
        return fields.getterIndexOfName(FIELD_NAME);
    }

    /**
     * 字段按名 + 类型查询：现状要比对名称与类型两项。
     *
     * @return 字段统一索引
     */
    @Benchmark
    public int fieldIndexOfNameAndType() {
        return fields.getterIndexOfNameAndType(FIELD_NAME, Integer.class);
    }

    /**
     * 方法按名 + 参数类型查询：现状每候选克隆一次 Class[]，是本基准的主要观测点。
     *
     * @return 方法统一索引
     */
    @Benchmark
    public int methodIndexOfNameAndParams() {
        return methods.indexOfNameAndParams(GETTER_NAME);
    }

    /**
     * 方法按反射对象查询：HashMap 命中，作为 O(1) 对照基线。
     *
     * @return 方法统一索引
     */
    @Benchmark
    public int methodIndexOfMethod() {
        return methods.indexOfMethod(getterMethod);
    }
}
```

运行方式（仓库约束：基准须人工触发）：该类不在现有 runner 的类名列表中，需在 `CoreBenchmarkRunner.benchmarkClasses()`（`CoreBenchmarkRunner.java:36-43`）里登记，或在同类中加一个 `main` 直接调用 `org.openjdk.jmh.Main`；随后由用户执行 `mvn -Pbenchmark -pl bytebean-benchmarks -am verify` 后手动启动。本文不执行任何基准。

---

## 8. 需要决策的事项

以下三点存在取舍，按团队规则上报，不自行选择：

1. **A-5（异常收敛）是否进本次版本**：它修订 README 的两行契约。收敛方向明确，但属于"对外行为变更"，需要确认版本号策略（patch 还是 minor）。
2. **O-4（逐入口回退）是否立项**：取决于 `PF-012` 数据，也取决于团队对大方法数类（Lombok 200+ 字段实体、生成的 SOAP DTO）是否算目标场景。
3. **A-6 第 3 步（内部类型降为包私有）**：需要主版本窗口，且会让 `bytebean-benchmarks` 的 `raw` 基准失去直接入口（现在它直接调 `FieldByteCodeInvokerGenerator.generateClass`）。若保留基准能力，需要为基准提供 `@Internal` 的受控入口。

---

## 附录 A：本文引用的关键代码位置

| 主题 | 位置 |
| :--- | :--- |
| 聚合层缓存与路由 | `FieldAccessors.java:36-108`、`MethodAccessors.java:37-100`、`ConstructorAccessors.java:31-57` |
| 索引查询（线性扫描） | `FieldAccessors.java:197-267`、`MethodAccessors.java:191-243`、`ConstructorAccessors.java:100-110` |
| 解析器（无缓存） | `ByteBeanMemberResolver.java:82-108`、`:222-244`、`:270-288` |
| 分组（无缓存） | `MethodGroup.java:86-92`、`:239-241` |
| 重复解析的调用点 | `FieldAccessors.java:121`、`:171-182`、`MethodAccessors.java:155-161` |
| 反射视图弱值缓存 | `ReflectUtil.java:249-254` |
| 降级阈值 | `ByteBeanConstant.java:13`、`:16`、`:19`；`ByteCodeBudgetScore.java:108-121` |
| 整类回退 | `MethodByteCodeInvokerGenerator.java:88-92`、`FieldByteCodeInvokerGenerator.java:78-80` |
| 参数/返回特化入口 | `MethodInvoker.java:20-258`；`MethodSharding.java:214-329`；`PrimitiveMethodByteCode.java` |
| 构造器校验与直接路径 | `ConstructorByteCodeInvoker.java:88-99`、`ConstructorSharding.java:177-200`、`:321-346` |
| handle 路径包装 | `ConstructorHandleInvoker.java:106-137`、`MethodHandleInvoker.java:107-153` |
| 消费方热路径 | `BeanCopier.java:79-135`、`:237-270`；`CopyPlanBuilder.java:112-160`、`:228-290`；`BeanNamingUtil.java:41-88`、`:198-204` |

## 附录 B：本次未做的事

- 未编译：无 JDK。所有"体积/指令数"结论引自源码常量与算法文档，不是字节码实测。
- 未运行测试与基准：`PF-001`～`PF-009` 的既有数据未被引用（报告禁读），本文结论不依赖任何实测数字。
- 未改生产代码、未改 `docs/` 任何文件、未执行任何写型 git 操作。
