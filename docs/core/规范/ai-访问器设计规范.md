# 访问器设计规范（ai 层）

本文件是面向实现与校验的执行规范：判定条件、消息字面量、代码生成步骤与不变量都在这里，自成一体。对外行为以 [`../../../README.md`](../../../README.md) 与各域测试用例文档第 0.4 节 `【本文档约定】` 为准。

---

## 1. 公共契约

### 1.1 分层模型

| 层级 | 职责 | 范围 |
| :--- | :--- | :--- |
| 基础 invoker | 单个类自身的读写 / 调用 / 实例化 | 仅 `declaringClass == targetClass` 的成员 |
| 聚合 `Accessors` | 统一索引空间、查询、路由与索引转换、策略选择与回退、按目标类缓存 | 目标类 + 继承链成员（构造器域除外，见 §5.1） |

### 1.2 运行时校验项

运行时只负责以下校验（编号指向各域细则）：索引边界（§2.3、§3.6、§4.7）、特化入口类型匹配（§2.3）、字段可写性（§2.3）、构造器参数数量（§4.4）。成员准入（权限、synthetic、类型、是否可写）不在运行时重判。

### 1.3 校验与消息约束表

| 约束 | 说明 |
| :--- | :--- |
| 消息字面量集中 | 前缀全部定义在 `MessagePrefixes`（`public static final String`），**禁止直接手写字符串** |
| 抛出入口固定 | 字节码路径统一经 `ByteCodeEmitter` 的抛出方法发出，句柄路径经各自的 `checkXxx` 抛出，两者引用同一批常量 |
| 校验与消息对应 | 每个校验项对应哪个前缀在各域规定（字段域见 §2.3，构造器域见 §4.6） |
| 校验先于路由 | 索引边界校验必须发生在路由 / 数组访问之前，否则底层越界会以 `ArrayIndexOutOfBoundsException` 形态泄漏 |
| 新增场景只改一处 | 新增校验场景或调整消息格式时只改 `MessagePrefixes` |

非法索引的跨域落地编号：M-INV-02（§3.6）、C-INV-04（§4.7）。

### 1.4 字节码管线机制

- 类骨架由 `ByteCodeSkeleton` 展开（`V17` + `public final` + 父类 `Object` + 实现对应 invoker 接口），并显式发出 public 无参构造器——各域访问器均以 `getDeclaredConstructor().newInstance()` 实例化生成类。
- 方法体指令由各 `MethodBodyWriter` 实现通过 `ByteCodeEmitter` 发出；**ASM 类型只存在于 `core.bytecode` 包内的三件套**：`ByteCodeSkeleton`（类骨架 + 方法签名 + `byte[]`，签名只用 `String` / `Class`）、`ByteCodeEmitter` + `ByteCodeLabel`（指令写入抽象，签名不含 ASM 类型）、`AsmEmitter`（唯一的 ASM 实现，包私有，`ByteCodeLabel` 的 `Label` 字段同为包私有）。组件子包跨包只接触前两者。
- ASM 经 maven-shade relocation 内嵌在 `io.github.archtiger.bytebean.shaded.asm`：源码按 `org.objectweb.asm` 编写，发布 jar 内为 shaded 名，避免与使用方 classpath 上的 ASM 版本冲突。
- 栈映射帧与 maxStack/maxLocals 由 `COMPUTE_FRAMES | COMPUTE_MAXS` 自动计算。
- 目录分层：每个组件的字节码管线自成子包（`bytecode.field` / `bytecode.method` / `bytecode.constructor`），方法体写入器保持包私有、只依赖 `ByteCodeEmitter` 发指令。

### 1.5 缓存构建

```java
Caffeine.newBuilder().weakKeys().weakValues().build();
```

- `weakKeys()`：目标 Class 不再被强引用时条目可回收。
- `weakValues()`：聚合实例无外部强引用时可被回收。

### 1.6 权限机制

- 生成类经 `MethodHandles.privateLookupIn(targetClass, ...).defineHiddenClass(bytes, true, NESTMATE)` 定义为目标类的 nestmate 隐藏类，故对 private 成员使用精确调用指令（`INVOKESPECIAL` / `INVOKEVIRTUAL`）。
- 句柄路径靠 `privateLookupIn` 获得同等访问权。

### 1.7 空 Holder 具体形态

聚合层空结果以 `Holder.empty()` 表示；基础层生成失败以 `of` 返回 `null` 表示（对应 `ByteCodeGenerateResult.FAIL`）。

### 1.8 索引查询方法命名

三域聚合层的索引查询方法名统一为 `get<域><方向>IndexBy<维度>`，维度后缀必填，禁止靠重载区分维度。

| 组成 | 取值 |
| :--- | :--- |
| 域 | `Field` / `Method` / `Constructor` |
| 方向 | 仅字段域：`Getter` / `Setter` |
| 维度 | `Name` / `NameAndType` / `NameAndReturnType` / `NameAndParamTypes` / `ParamTypes` / `Field` / `Method` / `Constructor` |

方法域与构造器域的查询默认含参数类型维度，`NameAndReturnType` 表示在其上追加返回类型约束；反射对象入口的维度词取域名词。新增查询入口先按此表取名，再在对应域的查询表登记。

---

## 2. 字段域

对应用例文档：`../测试用例/FieldInvoker测试用例.md`。

### 2.1 职责边界与基础层口径

| 层级 | 类 | 字段范围 | 核心能力 |
| :--- | :--- | :--- | :--- |
| 基础 | `FieldByteCodeInvoker` / `FieldVarHandleInvoker` | **仅当前类声明**的字段 | 字节码 `tableswitch` / VarHandle 直接访问 |
| 聚合 | `FieldAccessors` | **目标类 + 全部父类**的字段 | 多基础 invoker 拼装 + 字段名查询 + 缓存 |

- 传入 `Foo.class` 的基础 invoker 只能访问 `Foo` 自己声明的字段；`extends` 链上任何父类字段都不在它的索引里。
- 基础层索引是当前类内部的编号，从 0 连续分配，只在本类范围内有意义，与其他类的 invoker 互不相关。

基础 FieldInvoker 的筛选口径（`FieldByteCodeInvokerGenerator.doGenerate` 与 `FieldVarHandleInvoker.of` 同口径）：

```java
final List<FieldAccess> fields = ByteBeanMemberResolver.resolveFields(targetClass)
        .stream()
        .filter(e -> e.field().getDeclaringClass() == targetClass)  // 只留当前类
        .toList();
```

### 2.2 两种实现

**`FieldByteCodeInvoker`**

- 通过 ASM `ClassWriter` 直接展开类骨架、`MethodBodyWriter` 实现类写入方法体，每个方法内部用 `tableswitch` 按索引分支（管线见 §1.4）。
- 索引 0..N-1 对应当前类的 N 个字段。
- 生成失败（字段数 > 阈值 450、或 nestmate 定义失败）返回 `null`；阈值按木桶理论取读写中最先触性能拐点的 **写路径**，实测依据见 `../性能基准/性能报告/FieldInvokerDegradeScoreJMH性能报告.md`。

**`FieldVarHandleInvoker`**

- 持有一组 `VarHandle[]`，每个对应一个字段；通过 `MethodHandles.privateLookupIn(targetClass, lookup)` 创建，可访问 private 字段。
- 索引 0..N-1 对应当前类的 N 个字段。
- 相比字节码路径多出两份并行数组：`writable[]`（final 拦截）和 `fieldTypes[]`（特化 API 类型校验）。

### 2.3 校验顺序与特化类型校验

两条路径必须满足：

| 契约 | 说明 |
| :--- | :--- |
| 运行时三类校验 | 索引边界、特化类型匹配、可写性 |
| 校验顺序 | 先 boundary，再 writable（写入时），最后 type（特化入口） |
| 校验与消息对应 | 越界 / 特化类型不符 → `INVALID_FIELD_INDEX_PREFIX`；不可写 → `CANNOT_WRITE_FIELD_PREFIX` |

```java
// MessagePrefixes.java
public static final String INVALID_FIELD_INDEX_PREFIX = "Invalid field index: ";
public static final String CANNOT_WRITE_FIELD_PREFIX   = "Cannot write field at index: ";
```

字节码路径统一经 `ByteCodeEmitter.throwInvalidIndex(prefix)` 发出，VarHandle 路径经 `checkIndex` / `checkType` / `checkWritable` 抛出。

特化类型校验落点：

- 每个特化入口（`getByte` / `setByte` / `getInt` / `setInt` 等）在索引边界校验后，必须额外校验 `fieldTypes[index]` 等于其对应的基本类型。
- 类型不匹配时走 `checkType(index, Xxx.class)`，统一抛 `IllegalArgumentException(MessagePrefixes.INVALID_FIELD_INDEX_PREFIX + index)`。
- 通用入口 `get(index, instance)` / `set(index, instance, value)` 不做类型校验。

### 2.4 聚合层实现

`FieldAccessors` 做四件事：

1. **拉取全量字段**：`ByteBeanMemberResolver.resolveFields(targetClass)` 返回目标类 + 全部父类的字段列表（按类层级 → 类型描述符 → 字段名排序，子类同名字段替换父类）。
2. **建立索引空间**：遍历字段列表，分配 0..M-1 的统一索引。
3. **路由到正确的基础 invoker**：每个字段根据 `declaringClass` 决定走哪个基础 invoker。
4. **转换索引层**：记录每个统一索引在声明类内的局部索引，转发时使用局部索引，不能直接透传统一索引。

核心数据结构是三份并行数组与一份字段对象映射：

```java
private final FieldInvoker[] fieldInvokers;  // 每个索引对应的基础访问器实例
private final boolean[] writable;             // 每个索引是否可写
private final int[] localIndexes;             // 每个索引在声明类内的局部索引
private final Map<Field, Integer> fieldIndexes; // 字段对象到统一索引的精确映射
```

路由与局部索引建立：

```java
// 每个声明类先按与基础 invoker 同源的口径建立局部索引表
Map<Class<?>, Map<String, Integer>> localIndexMaps = new HashMap<>();

Class<?> currentClass = targetClass;
FieldInvoker currentInvoker = invokerFor(targetClass);

for (int i = 0; i < fieldAccessMetaList.size(); i++) {
    FieldAccess fieldAccessMeta = fieldAccessMetaList.get(i);
    Field field = fieldAccessMeta.field();
    Class<?> declaringClass = field.getDeclaringClass();

    // 字段归属切换到父类时，同步切换基础 invoker
    if (declaringClass != currentClass) {
        currentClass = declaringClass;
        currentInvoker = invokerFor(currentClass);
    }

    // 局部索引从声明类自身的字段表查得，不用统一列表游标推算
    Integer localIndex = localIndexMaps
            .computeIfAbsent(declaringClass, FieldAccessors::localIndexMapFor)
            .get(field.getName());
    if (localIndex == null) {
        throw new IllegalStateException("无法定位字段 " + declaringClass.getName()
                + "#" + field.getName() + " 的声明类内局部索引");
    }

    fieldInvokers[i] = currentInvoker;
    writable[i] = fieldAccessMeta.writable();
    localIndexes[i] = localIndex;
    fieldIndexes.put(field, i);
}
```

其中 `localIndexMapFor(declaringClass)` 与基础 invoker 完全同源：`resolveFields(declaringClass).filter(f -> f.field().getDeclaringClass() == declaringClass)`，再按解析器已排好的类内顺序编号。

**游标推算反例**：

```
统一索引 / 字段 / 声明类 / 父类局部索引
0  childField            Child    0
1  publicField           Child    1
2  finalField            Parent   0
3  protectedField        Parent   1
4  defaultField          Parent   2
5  parentTransientField  Parent   3
6  privateField          Parent   4
7  publicOnly            Parent   6
```

`ParentEntity` 自身的字段表里还有被子类遮蔽的 `publicField`（父类局部索引 5），统一列表中没有它，但父类基础 invoker 仍持有该下标。因此 `publicOnly` 必须查表得到 `6`；若沿用游标法会错成 `5`，实际读到 `publicField`。

> **前提条件**：`resolveFields` 的三级排序（类层级 → 类型描述符 → 字段名）保证统一索引稳定、同声明类字段有序；聚合层与基础 invoker 各自按同一解析表达式重建声明类字段表并显式映射局部索引。由于不再依赖「统一列表的连续段等于声明类自身字段表」，父类字段被遮蔽导致统一列表缺项时也不会错位。

### 2.5 字段访问范围落实点

`FieldAccessors` 严格对齐 [`../../../README.md`](../../../README.md#字段访问范围) 的全部条款，规则正文不在本文件复述；下表只列落实点：

| 规则条目（详见成员访问范围说明） | `FieldAccessors` 如何保证 |
| :--- | :--- |
| 实例字段可访问性 | `resolveFields` 已做过滤，`FieldAccessors` 只消费结果 |
| static 排除 | resolver 层排除，`fieldAccessMetaList` 不含 static |
| final 只读 | `writable[i]` 标记 + getter / setter 索引分离查询 |
| 父子同名字段替换 | resolver 层已替换，`fieldAccessMetaList` 不含被遮蔽的父类字段 |
| 父类 private 可访问 | 路由到父类的基础 invoker 间接访问，父类 invoker 因是 nestmate 而能访问 private |

### 2.6 索引查询表

| 方法 | 匹配口径 | 返回 | 写入拦截层级 |
| :--- | :--- | :--- | :--- |
| `getFieldGetterIndexByName(name)` | 遍历 `fieldIndexes`，按 `Field.getName()` 精确匹配 | ≥ 0 或 -1 | 第一层：不存在返回 -1 |
| `getFieldSetterIndexByName(name)` | 遍历 `fieldIndexes`，按 `Field.getName()` 精确匹配且对应索引可写 | ≥ 0 或 -1 | 第一层：不存在或 final 返回 -1 |
| `getFieldGetterIndexByNameAndType(name, type)` | 按 `Field.getName()` 相等且 `Field.getType() == type` 精确匹配 | ≥ 0 或 -1 | 第一层：不存在或类型不符返回 -1 |
| `getFieldSetterIndexByNameAndType(name, type)` | 同上，且对应索引可写 | ≥ 0 或 -1 | 第一层：不存在、类型不符或 final 返回 -1 |
| `getFieldGetterIndexByField(field)` | 按 `Field.equals`（声明类、名字、类型）精确匹配 | ≥ 0 或 -1 | 第一层：不存在返回 -1 |
| `getFieldSetterIndexByField(field)` | 按 `Field.equals` 精确匹配 | ≥ 0 或 -1 | 第一层：不存在或 final 返回 -1 |

`-1` 即 `ExceptionCode.INVALID_INDEX`。

### 2.7 调用链示例

```java
ChildEntity child = new ChildEntity();
FieldAccessors accessors = FieldAccessors.of(ChildEntity.class).value();

// 1. 访问子类自己的字段
int childIndex = accessors.getFieldGetterIndexByName("childField");
String childValue = (String) accessors.get(childIndex, child);
// → fieldInvokers[childIndex] 是 ChildEntity 的基础 invoker

// 2. 访问父类的 publicOnly
int parentIndex = accessors.getFieldGetterIndexByName("publicOnly");
String parentValue = (String) accessors.get(parentIndex, child);
// → fieldInvokers[parentIndex] 是 ParentEntity 的基础 invoker

// 3. 访问父类的 privateField
int privateIndex = accessors.getFieldGetterIndexByName("privateField");
String privateValue = (String) accessors.get(privateIndex, child);
// → ParentEntity 的基础 invoker 因是 nestmate，能访问 ParentEntity.privateField
```

访问 `accessors.getInt(3, childInstance)` 时：查 `fieldInvokers[3]` → `ParentEntity` 的基础 invoker；查 `localIndexes[3]` → 局部索引 `1`；调用 `parentInvoker.getInt(1, child)` → 读到 `protectedField` 初值 `10`。若直接透传统一索引 `3`，父类 invoker 会把 `3` 当局部索引，命中 `parentTransientField`，造成越界或静默读错字段。

### 2.8 不变量（字段域）

| 编号 | 约束 | 违反后果 |
| :--- | :--- | :--- |
| F-INV-01 | 基础 FieldInvoker 必须过滤掉 `declaringClass != targetClass` 的字段 | 父类字段在基础层产生索引，与统一索引冲突 |
| F-INV-02 | 聚合层必须与基础 invoker 同源重建声明类局部字段表并显式映射局部索引，不得用统一列表游标推算 | 父类字段被子类遮蔽时统一列表缺项导致局部索引错位，读到错误字段 |
| F-INV-03 | 每个字段必须被路由到其 `declaringClass` 对应的基础 invoker | 对父类 private 字段调用子类 invoker，因不是 nestmate 而访问失败 |
| F-INV-04 | 基础 invoker 失败时聚合层必须有回退路径（字节码失败回退 VarHandle） | 目标类无法被访问 |
| F-INV-05 | 两条路径的异常消息必须由 `MessagePrefixes` 常量统一 | 相同错误产生不同消息，上层难以统一处理 |
| F-INV-06 | `FieldAccessors` 与 `FieldInvoker` 接口解耦 | 上层依赖具体类而非接口，替换实现困难 |
| F-INV-07 | 字段索引查询提供按名、按名+类型、按 `Field.equals` 精确匹配三类入口；未命中一律返回 -1 | 按名入口歧义或反射对象入口模糊匹配导致取错索引 |

---

## 3. 方法域

对应用例文档：`../测试用例/MethodInvoker测试用例.md`。

### 3.1 视图建立

`MethodGroup.of(targetClass)` 提供目标类继承链的全局视图（供 `MethodAccessors` 查询）；基础 invoker 在该视图上按声明类过滤，只保留自己声明的方法。

### 3.2 索引层实现

**全局统一索引**由 `MethodGroup.of(targetClass)` 生成，范围是 `ByteBeanMemberResolver.resolveMethods(targetClass)` 的结果。上游已按「方法名 → 描述符」排序并完成同签名去重（子类优先），`MethodGroup` 再做 0/1 参重排与分桶。

`getMethodIndexByNameAndParamTypes(name, paramTypes)` 按「方法名 + 参数类型」匹配；`getMethodIndexByNameAndReturnType(name, returnType, paramTypes)` 按「方法名 + 返回类型 + 参数类型」匹配，返回类型按 `Class` 引用相等判定；`getMethodIndexByMethod(method)` 按 `Method.equals`（声明类、名字、参数类型、返回类型）精确匹配。三者查询不到时返回 `-1`（`ExceptionCode.INVALID_INDEX`）。

`methodUniqueKey` 含返回类型，同名同参数但返回类型不同的方法（子类协变 override 与父类原方法）可同时入索引，此时 `getMethodIndexByNameAndParamTypes(name, paramTypes)` 命中按「方法名 → 方法描述符」排序的第一个，需用返回类型消歧时走 `getMethodIndexByNameAndReturnType`。

**声明类局部索引**由基础 invoker 对 `MethodGroup.of(declaringClass)` 调用 `filterDeclared(declaringClass)` 得到，只保留 `method().getDeclaringClass() == declaringClass` 的方法并重新连续编号；它只用于基础 invoker 的 `tableswitch` / MethodHandle 数组下标。

**索引转换**：`MethodAccessors` 为每个全局索引保存 `MethodInvoker invoker`（对应声明类的基础 invoker）与 `int localIndex`（该方法在该声明类局部视图中的下标）。转发表时先校验全局索引，再调用 `invoker.invokeXxx(localIndex, instance, args...)`。建立方式与字段域的差异见 §5.2。

### 3.3 路由明细表

| 场景 | 全局列表归属 | 路由目标 |
| :--- | :--- | :--- |
| 当前类声明方法 | 当前类 | 当前类基础 invoker |
| 父类 public / protected / 包私有方法 | 父类 | 父类基础 invoker |
| 父类 private 方法 | 父类 | 父类基础 invoker，生成类与声明类是 nestmate，使用 `INVOKEVIRTUAL` 精确调用 |
| 接口 default 方法 | 接口 | 接口基础 invoker，`INVOKEINTERFACE` |
| 子类覆写父类方法 | 只保留子类声明 | 子类基础 invoker |
| 按规则不进入索引的方法 | 不在全局列表 | 不路由 |

### 3.4 基础 invoker 契约

**`MethodByteCodeInvoker.of(declaringClass)`**

- 先取 `MethodGroup.of(declaringClass)`，再调用 `filterDeclared(declaringClass)` 丢弃非当前类方法，结果作为局部索引空间。
- 生成类以 `declaringClass` 为 owner 做 `CHECKCAST`。
- 调用指令由 owner 类型决定：接口声明 → `INVOKEINTERFACE`；类声明（含 private，生成类与声明类是 nestmate）→ `INVOKEVIRTUAL`。
- 字节码生成失败时回退 `MethodHandleInvoker`；`privateLookupIn` 失败导致无法取得 lookup 时不在此列，不做二次回退。

**`MethodHandleInvoker.of(declaringClass)`**

- 同样对 `MethodGroup.of(declaringClass)` 调用 `filterDeclared(declaringClass)`，只保留当前类声明的方法。
- 通过 `privateLookupIn(declaringClass)` 取得 lookup，`unreflect(method)` 得到 MethodHandle；private / 接口 default / abstract 方法均由 JVM 处理分派与权限。

### 3.5 多参数实现细节

MethodHandle 路径不超过 10 个参数时使用预置的 `invokeExact` 特化入口；超过 10 个参数时改用 `invokeWithArguments`。

`invokeWithArguments(Object... arguments)` 只展开传入数组的直接元素，不会递归展开嵌套数组；`invokeWithArguments(a, b, c)` 与 `invokeWithArguments(new Object[]{a, b, c})` 等价，两种写法都受支持。本场景必须构造扁平数组，是因为入口把接收者 `instance` 与方法参数 `args` 分开持有，`(instance, args)` 会被视为两个实参，其中第二个是 `Object[]` 本身。调用点现已改为构造 `[instance, args[0], ..., args[n-1]]` 后调用，并将 `null` 参数数组归一为空数组；`EB-052` 已在测试代码中覆盖 >10 参分支。

### 3.6 不变量（方法域）

| 编号 | 约束 |
| :--- | :--- |
| M-INV-01 | 基础 invoker 只接收声明类局部索引，越界抛 `IllegalArgumentException` |
| M-INV-02 | `MethodAccessors` 接收统一索引，越界在路由前抛 `IllegalArgumentException` |
| M-INV-03 | 同一声明类方法在全局与局部视图中的相对顺序一致 |
| M-INV-04 | 父类方法不会被重新注册到子类基础 invoker |
| M-INV-05 | override 去重只发生在全局视图；局部视图不负责去重 |
| M-INV-06 | 两条实现路径共享相同的局部索引空间，调用结果必须一致 |
| M-INV-07 | `getMethodIndexByMethod(Method)` 按 `Method.equals` 精确匹配，不得退化为 name + paramTypes 模糊比较；否则同签名不同声明类或仅返回类型不同的方法会命中错误索引 |
| M-INV-08 | `getMethodIndexByNameAndReturnType` 的返回类型按 `Class` 引用相等判定，不得退化为可赋值比较；否则协变 override 场景会命中父类方法 |

---

## 4. 构造器域

对应用例文档：`../测试用例/ConstructorInvoker测试用例.md`（基础层镜像）、`../测试用例/ConstructorAccessors测试用例.md`（聚合层）。

### 4.1 职责边界表

| 层级 | 类 | 职责 | 构造器范围 |
| :--- | :--- | :--- | :--- |
| 基础 | `ConstructorByteCodeInvoker` / `ConstructorHandleInvoker` | 按索引实例化目标类的构造器 | 仅目标类**自身声明**的构造器 |
| 聚合 | `ConstructorAccessors` | 参数类型 → 索引查询、策略选择与回退、按目标类缓存 | 同上（无跨类扩展） |

`ConstructorAccessors` 只持两份状态：`constructorInvoker`（选定的基础实现）与 `constructorIndexes`（反射 `Constructor` 对象到索引的映射，供两种查询入口与 `newInstance` 边界校验用）。

### 4.2 索引分配与查询实现

**分配**：索引即 `resolveConstructors(targetClass)` 返回列表的下标，排序为**参数数量升序 → 构造器描述符升序**，故存在无参构造器时它必定是索引 0（测试用例文档公共约定 1）。两条基础实现路径都直接消费该列表，索引空间同源，不允许各自重排。

> 该约定被 `newInstance()`（无参入口）直接依赖：聚合层与基础层的「索引 0 语义」必须一致，任何排序调整都要同步修改 §4.4 的 P0 生成逻辑与 §4.5 的 Handle 默认句柄。

**查询**：`getConstructorIndexByParamTypes(Class...)` 遍历 `constructorIndexes` 的键，以 `Arrays.equals` 精确匹配 `Constructor.getParameterTypes()`（含顺序），命中返回该键的 value；`getConstructorIndexByConstructor(Constructor)` 按 `Constructor.equals`（声明类、参数类型）从 `constructorIndexes` 取值。两者查不到返回 `ExceptionCode.INVALID_INDEX`（`-1`）。非静态内部类的例外（索引 0 是参数最少者而非 0 参）见 §4.7 C-INV-02，`newInstance()` 走 §4.4 的 P0 参数数量异常分支。

### 4.3 聚合层契约表

| 入口 | 行为 |
| :--- | :--- |
| `of(Class)` | 解析 → 构造构造器索引映射 → 优先 `ConstructorByteCodeInvoker.of(targetClass)`，返回 `null` 时回退 `ConstructorHandleInvoker.of(targetClass)`；结果按目标类进 Caffeine 弱引用缓存（§1.5） |
| `of(Class)` 空列表 | `resolveConstructors` 返回空列表时返回 `Holder.empty()`（防御分支：受支持的目标类至少含 1 个构造器） |
| `newInstance(int, Object...)` | 先校验索引边界（`index >= constructorIndexes.size()`），越界抛 `IllegalArgumentException(MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX + index)`；通过后直接把 `index` 与 `args` 透传给基础层，零参短路由基础层处理 |
| `newInstance()` | 直接转发基础层的无参入口（调索引 0 构造器） |

索引校验必须发生在路由之前。

### 4.4 字节码路径生成步骤

`ConstructorByteCodeInvoker.of(declaringClass)` → `ConstructorByteCodeInvokerGenerator.generateClass(...)`，生成两个方法。类骨架与 ASM 隔离见 §1.4；生成类以目标类为 nestmate 隐藏类定义。生成期任何 `RuntimeException`（ASM 指令 / 栈校验失败）与 nestmate 定义失败均返回 `ByteCodeGenerateResult.FAIL` → `of` 返回 `null` → 聚合层回退。

**`Object newInstance(int index, Object... args)`**（`ConstructorByteCode`）

1. `iload_1` + `tableswitch 0..N-1`，`default` 分支抛 `IllegalArgumentException(Invalid constructor index: <index>)`
2. 每个 case：`new targetClass` + `dup`（一份交给 `<init>` 消费，一份留作 `areturn`）
3. **参数数量校验**（`paramTypes.length > 0` 时）：`aload_2 + arraylength` 与期望个数 `if_icmpeq` 跳过；不符则重新压入实际个数并发出与 JDK 原生反射同格式的 `IllegalArgumentException("wrong number of arguments: <实际> expected: <期望>")`（消息字面量集中在 `MessagePrefixes.WRONG_ARGUMENT_COUNT_PREFIX` / `ARG_COUNT_EXPECTED_INFIX`）
4. 逐个加载 `args[j]`（`aload_2` + 常量索引 + `aaload`）后按形参类型 `unboxOrCast`：基本类型走 `CHECKCAST 包装类 + xxxValue()`，引用类型（含 varargs 的数组类型）走 `CHECKCAST`，`null` 由后续拆箱暴露为 `NullPointerException`
5. `invokespecial <init>` 描述符由形参类型拼出（`String...` 即 `([Ljava/lang/String;)V`，天然按数组整体匹配），`areturn` 返回实例

**`Object newInstance()`**（`ConstructorP0ByteCode`）

生成期检查索引 0 构造器的参数个数：为 0 时发出 `new + dup + invokespecial <init>()V + areturn`；非 0 时不硬编码 `()V`（会抛 `NoSuchMethodError`），改为压入实际个数 0 并发出 `IllegalArgumentException("wrong number of arguments: 0 expected: N")`，与 JDK 反射行为对齐。

### 4.5 MethodHandle 路径实现

`ConstructorHandleInvoker.of(targetClass)` 与字节码路径共用同一份 `resolveConstructors` 列表，按下标建立 `constructorHandles[]` 与平行的 `constructorParameterTypes[]`：

- 通过 `MethodHandles.privateLookupIn(targetClass, LOOKUP)` 取得私有访问权限，再 `unreflectConstructor`
- 无参构造器：`asType(MethodType.methodType(Object.class))`，供 `newInstance()` 以 `invokeExact()` 零反射调用
- 有参构造器：varargs 先 `asFixedArity()` 消除 collector 语义（否则数组实例会被平铺展开成 `ClassCastException`），再 `asSpreader(Object[].class, paramCount)` 固化为 `(Object[])Object` 签名，调用端统一 `invoke(args)`
- `constructorHandles[0]` 作为无参入口句柄，同样依赖 §4.2 的排序约定
- `newInstance(int, Object...)` 入口先做索引边界校验（与字节码路径同前缀、同异常类型），参数列表为空时短路到 `newInstance()`；调用期任何 `Throwable` 包装为 `RuntimeException`（接口 Javadoc 契约）
- `privateLookupIn` 失败（模块未开放）在构建阶段抛 `RuntimeException`；该异常与调用期 `InaccessibleObjectException` 分属不同阶段，聚合层已选定该路径，不做二次回退

### 4.6 已知差异表

机制差异只允许藏在实现内部：字节码路径靠生成期 `arraylength + if_icmpeq` 校验参数个数，Handle 路径靠 `asSpreader` 的签名约束。

| 场景 | 字节码路径 | MethodHandle 路径 |
| :--- | :--- | :--- |
| 参数数量不符 | `IllegalArgumentException("wrong number of arguments: <实际> expected: <期望>")` | `asSpreader` 抛 `WrongMethodTypeException`，按 §4.5 被包装为 `RuntimeException` |
| `args` 为 `null` 且索引非 0 | `arraylength` 抛 `NullPointerException` | spreader 参数强转抛 `ClassCastException` |
| 构建期访问权限不足 | 生成 / 定义失败 → FAIL → 回退 | `privateLookupIn` 失败直接上抛，**不再二次回退** |

### 4.7 不变量（构造器域）

| 编号 | 约束 | 违反后果 |
| :--- | :--- | :--- |
| C-INV-01 | 两条基础实现与聚合层共用 `resolveConstructors` 的同一索引空间，任何一方不得重排 | 同一索引在不同路径实例化出不同构造器 |
| C-INV-02 | 存在无参构造器时它必定是索引 0，`newInstance()` 一律调用索引 0 构造器；无 0 参构造器时（如非静态内部类）索引 0 是参数最少者，P0 入口按 JDK 语义抛参数数量异常 | 无参入口与聚合层短路行为不一致；或 P0 生成期写死 `()V` 导致 `NoSuchMethodError` |
| C-INV-03 | 父类构造器不进入索引（构造器不继承，见 [`../../../README.md`](../../../README.md#构造器访问范围)） | 出现跨类路由需求，破坏单层索引模型 |
| C-INV-04 | 非法索引统一抛 `IllegalArgumentException`，消息取 `MessagePrefixes.INVALID_CONSTRUCTOR_INDEX_PREFIX`，且在路由 / 数组访问前校验 | 相同错误在两路径形态不同，上层难以统一处理 |
| C-INV-05 | 参数数量不符必须拦截，不得静默忽略多余参数；字节码路径的消息与 JDK 原生反射同格式，字面量集中在 `MessagePrefixes`（Handle 路径形态见 §4.6 已知差异） | 多传参数被静默忽略；或消息字面量散落各处 |
| C-INV-06 | 索引对应的构造器参数为空时，任何入口都不得读取 `args` | `newInstance(0, null)` 抛 `NullPointerException` / `WrongMethodTypeException` |
| C-INV-07 | 生成类必须以 NESTMATE 隐藏类定义，owner 取目标类自身 | private 构造器调用失败 |
| C-INV-08 | 构造器体积预算评分 `> 0.12`（`ByteBeanConstant.CONSTRUCTOR_BYTE_CODE_BUDGET_SCORE_THRESHOLD`）或生成 / 定义失败时返回失败结果，由聚合层回退 MethodHandle；变更须先同步实现与用例 | 超阈值生成超大 switch；或可用性下降 |
| C-INV-09 | ASM 类型只出现在 `core.bytecode` 包内；`bytecode.constructor` 子包不得 import ASM，也不得因封装而与其它组件子包合并 | shaded 类型进入对外 API，或组件分层被破坏 |
| C-INV-10 | `getConstructorIndexByConstructor(Constructor)` 按 `Constructor.equals` 精确匹配，不得退化为仅按参数类型匹配 | 同参数类型但声明类不同的构造器命中错误索引 |

---

## 5. 跨域对照明细

### 5.1 索引空间与路由差异

| 维度 | 字段域 / 方法域 | 构造器域 |
| :--- | :--- | :--- |
| 索引空间 | 两层：继承链统一索引 + 声明类局部索引 | 一层：目标类声明成员的 0..N-1 |
| 底层 invoker | 按 `declaringClass` 持有多个基础 invoker | **单个**实例，整个目标类共用 |
| 路由 | 按声明类路由 + 索引转换 | 无 |
| 父类成员 | 参与索引与路由 | 一律不参与（见 [`../../../README.md`](../../../README.md#构造器访问范围)） |

### 5.2 字段 vs 方法转换对比表

| 维度 | 字段域 | 方法域 |
| :--- | :--- | :--- |
| 全局列表顺序 | 按「类层级 → 类型描述符 → 字段名」排序，同声明类连续 | 按「方法名 → 方法描述符」排序，**不按声明类层级** |
| 局部索引建立 | `resolveFields(declaringClass).filter(declaringClass == targetClass)` 重建声明类字段表，以**字段名**为键显式映射 | `MethodGroup.of(declaringClass).filterDeclared(declaringClass)` 重建局部视图，以 **`Method` 对象**为键显式映射 |
| 基础 invoker 建表口径 | 字节码 / VarHandle 均用同一 `resolveFields(...).filter(...)` 表达式重建，两条路径同源 | 字节码 / MethodHandle 均用同一 `filterDeclared` 表达式重建，两条路径同源 |
| 对排序的依赖 | 三级排序保证统一索引稳定与类内有序；不依赖「统一列表连续段等于声明类自身字段表」 | **不依赖**同一声明类连续；父类与子类方法交错排列也不会错位 |
| 映射缺失保护 | 局部映射查不到字段时抛 `IllegalStateException` 快速失败 | 局部映射查不到方法时抛 `IllegalStateException` 快速失败 |

---

## 6. 对应用例文档

| 域 | 基础层镜像用例（FT / EB） | 聚合层用例 | 性能基准 |
| :--- | :--- | :--- | :--- |
| 字段 | `../测试用例/FieldInvoker测试用例.md`（FT-001 ~ FT-038、FT-045 ~ FT-048、EB-001 ~ EB-053 → `FieldByteCodeInvokerTest` / `FieldVarHandleInvokerTest` 及 Boundary） | FT-039 ~ FT-043、FT-049、EB-054 → `FieldAccessorsTest` | `../性能基准/FieldInvokerJMH性能基准用例.md`、`FieldInvokerDegradeScoreJMH性能基准用例.md` |
| 方法 | `../测试用例/MethodInvoker测试用例.md` | 同上文档 | `../性能基准/MethodInvokerJMH性能基准用例.md`、`MethodInvokerDegradeScoreJMH性能基准用例.md` |
| 构造器 | `../测试用例/ConstructorInvoker测试用例.md` | `../测试用例/ConstructorAccessors测试用例.md` | `../性能基准/ConstructorInvokerJMH性能基准用例.md`、`ConstructorInvokerDegradeScoreJMH性能基准用例.md` |

规则覆盖矩阵统一由各域测试用例文档的「成员访问范围说明 → 用例覆盖矩阵」承载，由基础层镜像测试与工厂职责测试共同覆盖。
