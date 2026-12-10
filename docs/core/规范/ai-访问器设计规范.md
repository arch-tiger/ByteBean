# 访问器设计规范（ai 层）

对外行为以 [`README.md`](../../../README.md) 为唯一契约；本文件是执行规范，规定分层、索引、路由、生成步骤、异常映射与不变量。README 未写明的实现细化集中在 §6；与 README 表述不一致的项也在 §6 明示。测试与校验以 README 和本文件为预期来源，不得用测试现状反向改写契约。

## 1. 公共契约

### 1.1 分层模型

| 层级 | 职责 | 范围 |
| :--- | :--- | :--- |
| 基础 invoker | 单个类自身的读写 / 调用 / 实例化 | 仅 `declaringClass == targetClass` 的成员 |
| 聚合 `Accessors` | 统一索引空间、查询、路由与索引转换、策略选择与回退、按目标类缓存 | 目标类 + 继承链成员（构造器域除外，见 §4） |

### 1.2 调用模型与缓存

- 聚合层入口为 `of(Class<?>)`，返回 `Holder<Accessors>`；调用方通过 `holder.value()` 取访问器。目标类没有可访问成员时返回 `Holder.empty()`。
- 聚合实例按目标类缓存，键和值均为弱引用；不承诺同一 Class 重复 `of` 返回同一实例，也不提供手动失效、容量或过期策略。
- 聚合层与基础层不暴露可变状态；索引表、成员名表、参数类型表、invoker 数组在构建期确定，其后只读。
- 缓存命中与重建只影响实例身份，不改变索引空间与调用语义。
- 本文件不声明超出上述约束的同步保证；若未来引入可变状态或需要额外同步语义，必须先修改本节，再同步实现。
- 基础 invoker 的 `of` 在字节码生成失败时返回 `null`，由聚合层回退；聚合层空结果与基础层失败是两种语义，不得混用。

### 1.3 运行时校验范围

| 域 | 运行时校验 | 不做的事 |
| :--- | :--- | :--- |
| 字段 | 索引边界、写入可写性、特化入口类型匹配 | 通用入口不做字段类型校验；不重判成员准入 |
| 方法 | 索引边界、特化返回值类型、参数适配 | 不重判成员准入 |
| 构造器 | 索引边界、参数数量 | 不重判成员准入 |

成员准入（权限、synthetic、类型、是否可写）在解析阶段一次确定，运行时只做上述校验。

### 1.4 异常与消息

- README 的「异常访问」表是对外异常契约；各域只补充实现落点，不改变异常类型。
- 消息前缀集中在 `MessagePrefixes`，禁止直接手写字符串。
- 字节码路径经 `ByteCodeEmitter` 的抛出方法发出，句柄路径经各自的 `checkXxx` 抛出；两者引用同一批常量。
- 索引边界校验必须发生在路由或数组访问之前，避免底层越界以 `ArrayIndexOutOfBoundsException` 泄漏。
- 两条路径对 README 要求统一的场景必须抛同类型、同格式异常；README 允许的路径差异见 §4.6。

### 1.5 字节码管线

- 类骨架由 `ByteCodeSkeleton` 展开（`V17` + `public final` + 父类 `Object` + 实现对应 invoker 接口），并显式发出 public 无参构造器；生成类以 `getDeclaredConstructor().newInstance()` 实例化。
- 方法体指令由各 `MethodBodyWriter` 通过 `ByteCodeEmitter` 发出；ASM 类型只存在于 `core.bytecode` 包内的 `ByteCodeSkeleton`、`ByteCodeEmitter` / `ByteCodeLabel`、`AsmEmitter` 三件套中。
- ASM 经 shade relocation 内嵌在 `io.github.archtiger.bytebean.shaded.asm`，发布 jar 内为 shaded 名。
- 栈映射帧与 maxStack / maxLocals 由 `COMPUTE_FRAMES | COMPUTE_MAXS` 自动计算。
- 每个组件的字节码管线自成子包（`bytecode.field` / `bytecode.method` / `bytecode.constructor`），方法体写入器保持包私有。

### 1.6 权限机制

- 字节码路径通过 `privateLookupIn(targetClass, ...).defineHiddenClass(bytes, true, NESTMATE)` 生成目标类的 nestmate 隐藏类，对 private 成员使用精确调用指令。
- 句柄路径通过 `privateLookupIn` 取得同等访问权。
- 权限不影响成员准入；解析阶段不按权限过滤。

### 1.7 空 Holder 与生成失败

- 聚合层没有可访问成员时返回 `Holder.empty()`。
- 字节码生成失败时基础层返回 `null`，聚合层回退句柄路径。
- README 规定：两条基础路径都无法取得访问权时，`of()` 返回空 `Holder`；当前实现可能在句柄路径的 `privateLookupIn` 处抛出 `RuntimeException`，属于待修正的代码偏差，见 §6。
- 回退到句柄路径的触发条件：字节码体积评分超阈值或字节码生成 / 定义失败；README 只承诺评分超阈值这一条，其余属于实现防御。

### 1.8 索引查询命名

- 命名规则以 README 的「索引查询方法命名规则」为准：`<方向>indexOf<维度>`，域由所在类承担，维度必填，不得靠重载区分维度。
- 本文件只登记各域实现入口；新增入口先按 README 取名，再在对应域的查询表登记。

### 1.9 未提供的入口

- 不提供成员枚举 API：公开入口只有按字段名 / 方法名 / 参数类型 / 反射对象查询索引，以及按索引访问；不提供列举全部可访问成员的接口。
- 不提供日志、指标、回退计数或诊断接口；策略选择、缓存重建、回退结果只体现在返回值与调用行为中。
- 新增上述能力必须先从 README 与领域规范发起，不由实现层自行扩展对外语义。

## 2. 字段域

对应用例文档：`../测试用例/FieldInvoker测试用例.md`。

### 2.1 职责边界

| 层级 | 类 | 字段范围 | 核心能力 |
| :--- | :--- | :--- | :--- |
| 基础 | `FieldByteCodeInvoker` / `FieldVarHandleInvoker` | 仅当前类声明的字段 | 字节码 `tableswitch` / VarHandle 直接访问 |
| 聚合 | `FieldAccessors` | 目标类 + 全部父类的字段 | 多基础 invoker 拼装 + 查询 + 索引转换 + 缓存 |

- 传入 `Foo.class` 的基础 invoker 只能访问 `Foo` 自己声明的字段；父类字段不在其索引里。
- 基础层索引从 0 连续分配，只在本声明类范围内有意义。

基础层筛选用解析器结果按声明类过滤：

```java
ByteBeanMemberResolver.resolveFields(targetClass)
        .stream()
        .filter(e -> e.field().getDeclaringClass() == targetClass)
        .toList();
```

### 2.2 两种实现

**`FieldByteCodeInvoker`**

- 通过 ASM 展开类骨架，每个方法内部用 `tableswitch` 按索引分支。
- 索引 0..N-1 对应当前类的 N 个字段。
- 字段数超过 `FIELD_SHARDING_THRESHOLD_VALUE`（450）、生成异常或 nestmate 定义失败时返回 `null`；阈值按写路径的性能拐点取值，实测依据见 `../性能基准/性能报告/FieldInvokerDegradeScoreJMH性能报告.md`。

**`FieldVarHandleInvoker`**

- 持有一组 `VarHandle[]`，每个对应一个字段，通过 `privateLookupIn` 创建。
- 索引 0..N-1 对应当前类的 N 个字段。
- 额外维护 `writable[]`（final 拦截）与 `fieldTypes[]`（特化入口类型校验）。

### 2.3 校验与异常

| 场景 | 结果 | 依据 |
| :--- | :--- | :--- |
| 索引查询：名称、类型或反射字段对象为 `null` | `NullPointerException` | README |
| 索引查询：未匹配 | 返回 `-1` | README |
| 索引查询：名称匹配但类型不符（`NameAndType`） | 返回 `-1` | README |
| 索引查询：final 字段走 setter 维度 | 返回 `-1`；getter 维度仍返回有效索引 | README |
| 调用：索引越界 | `IllegalArgumentException` | README |
| 调用：写入 final 字段 | `IllegalArgumentException` | README |
| 调用：特化入口字段类型不符 | `IllegalArgumentException` | README |
| 调用：实例为 `null` | `NullPointerException` | README |
| 调用：通用入口写入不兼容值 | `ClassCastException` | README |
| 调用：通用入口向基本类型字段写入 `null` | `NullPointerException` | README |

实现落点：

- 校验顺序：先索引边界，再可写性（写入时），最后特化类型。
- 越界与特化类型不符使用 `INVALID_FIELD_INDEX_PREFIX`；不可写使用 `CANNOT_WRITE_FIELD_PREFIX`。
- 通用 `get` / `set` 不做类型校验，由 JVM 的 `CHECKCAST` / 拆箱或 VarHandle 适配产生 README 规定的异常。
- 聚合层 `setterIndexOf...` 在 final 字段上返回 `-1`；直接调用 `set` 时由基础层拦截。

### 2.4 聚合层索引与路由

`FieldAccessors` 做四件事：

1. 用 `resolveFields(targetClass)` 取得目标类与全部父类的字段列表。
2. 按列表顺序分配统一索引 0..M-1。
3. 按 `declaringClass` 路由到对应声明类的基础 invoker。
4. 把统一索引转换为声明类内局部索引，转发时使用局部索引。

核心状态：

```java
private final FieldInvoker[] fieldInvokers;      // 统一索引 → 基础 invoker
private final boolean[] writable;                 // 统一索引 → 是否可写
private final int[] localIndexes;                 // 统一索引 → 声明类局部索引
private final Map<Field, Integer> fieldIndexes;   // Field.equals → 统一索引
```

局部索引必须与基础 invoker 同源重建：`resolveFields(declaringClass).filter(declaringClass == targetClass)`，以字段名为键显式映射。不得用统一列表游标推算；解析口径变化时，游标推算会静默读到错误字段。

父子同名字段各占一个统一索引，子类声明排在父类声明之前；按名查询命中子类，按字段对象查询可精确命中父类。

### 2.5 字段访问范围落实点

规则正文见 README 的「字段访问范围」；本表只列实现落点：

| README 条目 | 实现保证 |
| :--- | :--- |
| 当前类 / 父类实例字段可访问 | `resolveFields` 已按声明类收集 |
| 所有可见性 | 路由到声明类基础 invoker，nestmate 隐藏类可访问 private |
| `static` 排除 | 解析器过滤，聚合列表不含 static |
| `final` 只读 | `writable[]` + getter / setter 索引分离 |
| 父子同名字段全部入索引 | 解析器不按名去重，按名查询靠排序命中子类 |

### 2.6 索引查询

| 方法 | 匹配口径 | 未命中 |
| :--- | :--- | :--- |
| `getterIndexOfName(name)` | 字段名精确匹配 | `-1` |
| `setterIndexOfName(name)` | 字段名精确匹配且可写 | `-1` |
| `getterIndexOfNameAndType(name, type)` | 字段名相等且 `Field.getType() == type` | `-1` |
| `setterIndexOfNameAndType(name, type)` | 同上且可写 | `-1` |
| `getterIndexOfField(field)` | `Field.equals`（声明类、名字、类型） | `-1` |
| `setterIndexOfField(field)` | `Field.equals` 且可写 | `-1` |

- 名称、类型或反射对象为 `null` 时抛 `NullPointerException`。
- `-1` 即 `ExceptionCode.INVALID_INDEX`。

### 2.7 不变量（字段域）

| 编号 | 约束 | 违反后果 |
| :--- | :--- | :--- |
| F-INV-01 | 基础 invoker 必须过滤掉 `declaringClass != targetClass` 的字段 | 父类字段在基础层产生索引，与统一索引冲突 |
| F-INV-02 | 聚合层必须与基础 invoker 同源重建声明类局部索引，不得用统一列表游标推算 | 解析口径变化时静默读到错误字段 |
| F-INV-03 | 每个字段必须路由到其声明类对应的基础 invoker | 父类 private 字段访问失败 |
| F-INV-04 | 字节码失败时聚合层必须回退 VarHandle | 目标类无法被访问 |
| F-INV-05 | 两条路径的异常消息必须由 `MessagePrefixes` 统一 | 相同错误产生不同消息 |
| F-INV-06 | 聚合层与基础层通过 `FieldInvoker` 接口解耦 | 替换实现困难 |
| F-INV-07 | 查询入口按名、按名+类型、按 `Field.equals` 精确匹配；未命中返回 `-1` | 取错索引 |

## 3. 方法域

对应用例文档：`../测试用例/MethodInvoker测试用例.md`。

### 3.1 视图建立

`MethodGroup.of(targetClass)` 提供目标类继承链的全局视图，供 `MethodAccessors` 查询；基础 invoker 在该视图上按声明类过滤，只保留自己声明的方法。

### 3.2 索引层

- 全局统一索引来自 `resolveMethods(targetClass)`，按声明类层级升序；同一声明类内按方法名、描述符升序（实现细化，见 §6）。
- 父子同签名方法全部保留，各有全局索引；`indexOfNameAndParams` 命中统一索引顺序的第一个，即声明类层级最靠前的子类声明。
- `indexOfNameAndReturnType` 在「名 + 参数类型」上追加返回类型约束；子类声明不满足返回类型时，可命中父类同签名方法。
- `indexOfMethod` 按 `Method.equals`（声明类、名字、参数类型、返回类型）精确匹配。
- 查询不到返回 `-1`（`ExceptionCode.INVALID_INDEX`）。
- 声明类局部索引由基础 invoker 对 `MethodGroup.of(declaringClass).filterDeclared(declaringClass)` 重建，只用于 `tableswitch` / MethodHandle 数组下标。
- 聚合层为每个全局索引保存 `MethodInvoker invoker` 与 `int localIndex`；转发前校验全局索引，再调用 `invoker.invokeXxx(localIndex, ...)`。

### 3.3 路由

| 场景 | 全局列表归属 | 路由目标 |
| :--- | :--- | :--- |
| 当前类声明方法 | 当前类 | 当前类基础 invoker |
| 父类 public / protected / 包私有方法 | 父类 | 父类基础 invoker |
| 父类 private 方法 | 父类 | 父类基础 invoker；生成类与声明类是 nestmate |
| 接口 default 方法 | 接口 | 接口基础 invoker，`INVOKEINTERFACE` |
| 子类覆写父类方法 | 子类与父类声明都在全局列表 | 各自路由到声明类基础 invoker |
| 按规则不进入索引的方法 | 不在全局列表 | 不路由 |

### 3.4 基础 invoker

**`MethodByteCodeInvoker.of(declaringClass)`**

- 先取 `MethodGroup.of(declaringClass)`，再 `filterDeclared(declaringClass)` 丢弃非当前类方法。
- 生成类以 `declaringClass` 为 owner 做 `CHECKCAST`；接口声明用 `INVOKEINTERFACE`，类声明（含 private）用 `INVOKEVIRTUAL`。
- 字节码生成失败时回退 `MethodHandleInvoker`；`privateLookupIn` 失败不在此列，不做二次回退。

**`MethodHandleInvoker.of(declaringClass)`**

- 同样对 `MethodGroup.of(declaringClass).filterDeclared(declaringClass)` 建立局部视图。
- 通过 `privateLookupIn` 取得 lookup，`unreflect(method)` 后适配为通用签名；private / 接口 default / abstract 方法由 JVM 处理分派与权限。

### 3.5 多参数调用

- 句柄路径不超过 10 个参数时使用预置的 `invokeExact` 特化分支；超过 10 个参数时使用 `invokeWithArguments`。
- `invokeWithArguments` 只展开传入数组的直接元素。调用点必须构造 `[instance, args[0], ..., args[n-1]]` 的扁平数组；`args == null` 归一为空数组。
- 参数个数不构成对外限制；历史调用点缺陷已修复，`EB-052` 覆盖超过 10 个参数的分支。

### 3.6 校验与异常

| 场景 | 结果 | 依据 |
| :--- | :--- | :--- |
| 索引查询：方法名、参数类型数组、返回类型或反射方法对象为 `null` | `NullPointerException` | README |
| 索引查询：未命中 | 返回 `-1` | README |
| 索引查询：名称与参数类型匹配但返回类型不符（`NameAndReturnType`） | 返回 `-1` | README |
| 调用：索引越界 | `IllegalArgumentException` | README |
| 调用：参数类型不符 | `IllegalArgumentException` | README |
| 调用：基本类型返回值特化入口返回类型不符 | `IllegalArgumentException` | README |
| 调用：基本类型参数为 `null` | `NullPointerException` | README |
| 调用：目标实例为 `null` | `NullPointerException` | README |
| 调用：目标方法自身抛出异常 | `ClassCastException` 转为 `IllegalArgumentException`；句柄路径还包括 `WrongMethodTypeException` | README |
| 调用：句柄路径的受检异常 | 包成 `RuntimeException`；字节码路径原样透出 | README |

实现落点：

- 句柄路径捕获 `ClassCastException` / `WrongMethodTypeException` 并转为 `IllegalArgumentException`；`NullPointerException` 保留。
- 字节码路径捕获 `ClassCastException` 并转为 `IllegalArgumentException`；其他异常原样透出。
- 特化返回值入口先按声明返回类型校验，避免返回值 `null` 时无法反推类型。

### 3.7 不变量（方法域）

| 编号 | 约束 |
| :--- | :--- |
| M-INV-01 | 基础 invoker 只接收声明类局部索引，越界抛 `IllegalArgumentException` |
| M-INV-02 | `MethodAccessors` 接收统一索引，越界在路由前抛 `IllegalArgumentException` |
| M-INV-03 | 同一声明类方法在全局与局部视图中的相对顺序一致 |
| M-INV-04 | 父类方法不会被重新注册到子类基础 invoker |
| M-INV-05 | 全局视图不做 override 去重；局部视图按声明类独立建立 |
| M-INV-06 | 两条实现路径共享相同的局部索引空间，调用结果一致 |
| M-INV-07 | `indexOfMethod` 按 `Method.equals` 精确匹配，不得退化为 name + params 模糊比较 |
| M-INV-08 | `indexOfNameAndReturnType` 的返回类型按 `Class` 引用相等判定，不得退化为可赋值比较 |

## 4. 构造器域

对应用例文档：`../测试用例/ConstructorInvoker测试用例.md`（基础层）、`../测试用例/ConstructorAccessors测试用例.md`（聚合层）。

### 4.1 职责边界

| 层级 | 类 | 职责 | 构造器范围 |
| :--- | :--- | :--- | :--- |
| 基础 | `ConstructorByteCodeInvoker` / `ConstructorHandleInvoker` | 按索引实例化目标类的构造器 | 仅目标类自身声明的构造器 |
| 聚合 | `ConstructorAccessors` | 参数类型查询、策略选择与回退、按目标类缓存 | 同上，无跨类扩展 |

`ConstructorAccessors` 持有两份状态：选定的基础 `ConstructorInvoker` 与 `Map<Constructor<?>, Integer>`（反射构造器到索引）。

### 4.2 索引分配与查询

- 索引是 `resolveConstructors(targetClass)` 返回列表的下标；排序为参数数量升序，再按构造器描述符升序。
- 存在无参构造器时它必为索引 0（实现细化，见 §6）；`newInstance()` 依赖该约定。
- 非静态成员内部类中首参为外部类实例的构造器被解析器排除，因此该类可能没有可索引构造器；聚合层对空列表返回 `Holder.empty()`。
- `indexOfParams(Class<?>...)` 用 `Arrays.equals` 精确匹配参数类型序列（含顺序），命中返回索引，否则 `-1`。
- `indexOfConstructor(Constructor<?>)` 按 `Constructor.equals`（声明类、参数类型）匹配，否则 `-1`。
- 参数类型数组或反射构造器为 `null` 时抛 `NullPointerException`（README）。

### 4.3 聚合层契约

| 入口 | 行为 |
| :--- | :--- |
| `of(Class)` | 解析 → 构造索引映射 → 优先 `ConstructorByteCodeInvoker.of`，返回 `null` 时回退 `ConstructorHandleInvoker.of`；按目标类弱缓存 |
| `of(Class)` 空列表 | 返回 `Holder.empty()` |
| `newInstance(int, Object...)` | 先校验索引边界，越界抛 `IllegalArgumentException(INVALID_CONSTRUCTOR_INDEX_PREFIX + index)`；通过后把索引与参数透传基础层 |
| `newInstance()` | 直接转发基础层的无参入口（索引 0） |

索引校验必须发生在路由之前。

### 4.4 字节码路径

`ConstructorByteCodeInvokerGenerator` 生成两个方法，生成类以目标类为 nestmate 隐藏类定义。生成期任何 `RuntimeException` 或 nestmate 定义失败均返回 `FAIL`，`of` 返回 `null`，由聚合层回退。

**`newInstance(int index, Object... args)`**

1. `tableswitch 0..N-1`，`default` 抛 `IllegalArgumentException(Invalid constructor index: <index>)`。
2. 每个分支 `new targetClass` + `dup`（一份交给 `<init>`，一份留作返回值）。
3. 参数数量校验：仅当目标构造器 `paramTypes.length > 0` 时比较 `args.length`；不符抛 `IllegalArgumentException("wrong number of arguments: <实际> expected: <期望>")`。
4. 逐个加载 `args[j]` 后按形参类型 `unboxOrCast`：基本类型走 `CHECKCAST` + `xxxValue()`，引用类型走 `CHECKCAST`；`null` 由拆箱暴露为 `NullPointerException`，引用类型不兼容抛 `ClassCastException`。
5. `invokespecial <init>`，`areturn` 返回实例。
6. 索引 0 的构造器没有参数时不校验数量；多传参数被忽略（README）。

**`newInstance()`**

- 索引 0 构造器无参时生成 `new + dup + invokespecial <init>()V + areturn`。
- 索引 0 构造器有参时不硬编码 `()V`，抛 `IllegalArgumentException("wrong number of arguments: 0 expected: N")`。

### 4.5 句柄路径

`ConstructorHandleInvoker.of(targetClass)` 与字节码路径共用同一份 `resolveConstructors` 列表，按下标建立句柄数组与参数类型数组：

- 通过 `privateLookupIn` 取得权限，`unreflectConstructor`。
- 无参构造器：`asType(MethodType.methodType(Object.class))`，供 `newInstance()` 零反射调用。
- 有参构造器：varargs 先 `asFixedArity()`，再 `asSpreader(Object[].class, paramCount)`；调用端统一 `invoke(args)`。
- 索引 0 的句柄作为无参入口，依赖 §4.2 的排序约定。
- `newInstance(int, Object...)` 先做索引边界校验；目标构造器无参时短路到 `newInstance()`。
- 参数数量不符时 `WrongMethodTypeException` 转为 `IllegalArgumentException`；其他 `Throwable` 包成 `RuntimeException`，对应 README 的引用类型不兼容 / 基本类型 `null` 路径差异。
- 构建期 `privateLookupIn` 失败抛 `RuntimeException`；聚合层已选定该路径，不做二次回退。

### 4.6 异常对照

| 场景 | 字节码路径 | 句柄路径 | README |
| :--- | :--- | :--- | :--- |
| 索引越界 | `IllegalArgumentException` | `IllegalArgumentException` | `IllegalArgumentException` |
| 参数数量不符 | `IllegalArgumentException` | `WrongMethodTypeException` 转 `IllegalArgumentException` | `IllegalArgumentException` |
| 无参构造器多传参数 | 忽略 | 忽略 | 忽略 |
| 引用类型不兼容 | `ClassCastException` | `RuntimeException` | 同左，允许路径差异 |
| 基本类型参数为 `null` | `NullPointerException` | `RuntimeException` | 同左，允许路径差异 |
| `args` 为 `null` 且索引非 0 | `NullPointerException`（`arraylength`） | 句柄适配失败 | README 未声明，属于实现细节 |
| 模块未开放或无反射授权 | 生成失败 | 构建 `RuntimeException` | README 规定 `of()` 返回空 `Holder`，当前实现存在偏差（§6） |

### 4.7 不变量（构造器域）

| 编号 | 约束 | 违反后果 |
| :--- | :--- | :--- |
| C-INV-01 | 两条基础实现与聚合层共用 `resolveConstructors` 的同一索引空间，任何一方不得重排 | 同一索引实例化出不同构造器 |
| C-INV-02 | 存在无参构造器时它必为索引 0；`newInstance()` 调索引 0 构造器；索引 0 有参时按参数数量不符抛 `IllegalArgumentException` | 无参入口行为不一致 |
| C-INV-03 | 父类构造器不进入索引（构造器不继承） | 出现跨类路由，破坏单层索引 |
| C-INV-04 | 非法索引统一抛 `IllegalArgumentException`，消息取 `INVALID_CONSTRUCTOR_INDEX_PREFIX`，且在路由前校验 | 两路径异常形态不同 |
| C-INV-05 | 参数数量不符必须拦截，不得静默忽略多余参数；无参构造器的多余参数按 README 忽略 | 多传参数被错误接受或错误拒绝 |
| C-INV-06 | 目标构造器无参时，任何入口都不得读取 `args`；`newInstance(0, null)` 必须成功 | 无参构造器被 `null` 参数阻断 |
| C-INV-07 | 生成类必须以 `NESTMATE` 隐藏类定义，owner 取目标类自身 | private 构造器调用失败 |
| C-INV-08 | 构造器体积预算评分 `> 0.12` 或生成 / 定义失败时返回失败结果，由聚合层回退句柄路径 | 生成超大 switch |
| C-INV-09 | ASM 类型只出现在 `core.bytecode` 包内；`bytecode.constructor` 子包不得 import ASM | shaded 类型进入对外 API |
| C-INV-10 | `indexOfConstructor` 按 `Constructor.equals` 精确匹配，不得退化为仅按参数类型匹配 | 同参数类型但声明类不同的构造器命中错误索引 |

## 5. 跨域对照

### 5.1 索引空间与路由

| 维度 | 字段域 / 方法域 | 构造器域 |
| :--- | :--- | :--- |
| 索引空间 | 两层：继承链统一索引 + 声明类局部索引 | 一层：目标类声明成员的 0..N-1 |
| 底层 invoker | 按 `declaringClass` 持有多个基础 invoker | 单个实例，整个目标类共用 |
| 路由 | 按声明类路由 + 索引转换 | 无 |
| 父类成员 | 参与索引与路由 | 不参与 |

### 5.2 字段 vs 方法

| 维度 | 字段域 | 方法域 |
| :--- | :--- | :--- |
| 全局列表顺序 | 类层级 → 类型描述符 → 字段名 | 类层级 → 方法名 → 描述符 |
| 局部索引键 | 字段名 | `Method` 对象 |
| 局部表重建 | `resolveFields(declaringClass).filter(declaringClass == targetClass)` | `MethodGroup.of(declaringClass).filterDeclared(declaringClass)` |
| 映射缺失保护 | 抛 `IllegalStateException` | 抛 `IllegalStateException` |

## 6. 实现细化与 README 差异

| 项 | README | 当前实现 | 性质 | 处理 |
| :--- | :--- | :--- | :--- | :--- |
| 同一声明类内排序 | 按声明顺序 | 字段按类型描述符、字段名；方法按方法名、描述符 | 实现细化，索引顺序可能不同 | 当前版本保留；若以 README 为准则，需同时调整实现与用例 |
| 方法 synthetic / 桥接过滤 | 未声明 | 跳过编译器生成方法 | 实现细化 | 保留 |
| 构造器过滤 | 未声明 | 跳过 `synthetic` 构造器；非静态成员内部类首参为外部实例的构造器另行排除 | 实现细化 | 保留 |
| 构造器索引 0 | 未声明 | 参数数量升序，无参构造器优先 | 实现细化，供无参入口使用 | 保留 |
| 回退触发 | 仅字节码评分超阈值 | 评分超阈值、生成异常、nestmate 定义失败均回退 | 实现防御 | 保留 |
| 模块未开放 / 无反射授权 | `of()` 返回空 `Holder` | 句柄路径 `privateLookupIn` 失败抛 `RuntimeException` | 契约冲突 | 以 README 为准，代码待修正 |
| `args` 为 `null` 且索引非 0 | 未声明 | 字节码 `NullPointerException`；句柄路径适配失败 | 实现细化 | 保留 |

## 7. 对应用例文档

| 域 | 基础层用例 | 聚合层用例 | 性能基准 |
| :--- | :--- | :--- | :--- |
| 字段 | `../测试用例/FieldInvoker测试用例.md` | 同左文档聚合层章节 | `../性能基准/FieldInvokerJMH性能基准用例.md`、`FieldInvokerDegradeScoreJMH性能基准用例.md` |
| 方法 | `../测试用例/MethodInvoker测试用例.md` | 同左文档聚合层章节 | `../性能基准/MethodInvokerJMH性能基准用例.md`、`MethodInvokerDegradeScoreJMH性能基准用例.md` |
| 构造器 | `../测试用例/ConstructorInvoker测试用例.md` | `../测试用例/ConstructorAccessors测试用例.md` | `../性能基准/ConstructorInvokerJMH性能基准用例.md`、`ConstructorInvokerDegradeScoreJMH性能基准用例.md` |

用例以 README 与本文件为预期来源；规则覆盖矩阵由各域测试用例文档承载。
