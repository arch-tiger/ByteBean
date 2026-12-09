# FieldInvoker 设计规范

本文档定义 FieldInvoker 体系的分层职责边界，解决**父子类字段访问**这一核心问题。

---

## 一、分层职责总览

FieldInvoker 体系按「**基础访问器** ← **聚合工厂**」两层拆分：

| 层级 | 类 | 职责 | 字段范围 | 核心能力 |
| :--- | :--- | :--- | :--- | :--- |
| 基础 | `FieldByteCodeInvoker` / `FieldVarHandleInvoker` | 单类字段的直接读写 | **仅当前类声明**的字段（`declaringClass == targetClass`） | 字节码 tableswitch / VarHandle 直接访问 |
| 聚合 | `FieldAccessors` | 父子类字段的统一索引空间与路由 | **目标类 + 全部父类**的字段 | 多基础 invoker 拼装 + 字段名查询 + 缓存 |

> 接口 `FieldInvoker` 是两层共用的契约：两层都实现这个接口，上层只依赖接口不关心底层是哪个实现。

### 设计意图

为什么要两层？

1. **基础层只做一件事**：给我一个 Class，我能最快地读写它自己声明的字段。它不知道也不关心父类，这样字节码生成器和 VarHandle 创建都简单干净。
2. **父类字段怎么办**：`FieldAccessors` 负责把父类字段一起拉进来，根据每个字段的 `declaringClass` 决定路由到哪个基础 invoker。
3. **上层看起来是一个整体**：调用方只跟聚合层打交道，传入统一索引；聚合层内部切换 invoker，并把统一索引转换为该声明类内的局部索引后再转发。

---

## 二、基础 FieldInvoker 层

### 2.1 职责边界

基础 FieldInvoker 只关心**自己声明的那个类**的字段：

```java
// FieldByteCodeInvokerGenerator.doGenerate
final List<FieldAccess> fields = ByteBeanMemberResolver.resolveFields(targetClass)
        .stream()
        .filter(e -> e.field().getDeclaringClass() == targetClass)  // 只留当前类
        .toList();

// FieldVarHandleInvoker.of
final List<FieldAccess> fields = ByteBeanMemberResolver.resolveFields(targetClass)
        .stream()
        .filter(e -> e.field().getDeclaringClass() == targetClass)  // 只留当前类
        .toList();
```

**契约**：
- 传入 `Foo.class`，只能访问 `Foo` 自己声明的字段
- `extends` 链上的任何父类字段**都不在**它的索引里
- 父类字段的访问责任完全不在基础层

### 2.2 两种实现的索引含义

#### FieldByteCodeInvoker

- 通过 ASM ClassWriter 直接展开类骨架、`MethodBodyWriter` 实现类写入方法体，每个方法内部用 `tableswitch` 按索引分支
- ASM 以 maven-shade relocation 内嵌在私有命名空间：源码按 `org.objectweb.asm` 编写，发布 jar 内为 shaded 名，避免与使用方 classpath 上的 ASM 版本冲突
- ASM 类型在源码层收在 `core.bytecode` 包的三件套里：`ByteCodeSkeleton`（类骨架 + 方法签名 + `byte[]`，签名只用 `String` / `Class`）、`ByteCodeEmitter` + `ByteCodeLabel`（指令写入抽象，签名不含 ASM 类型）、`AsmEmitter`（唯一的 ASM 实现，包私有，`ByteCodeLabel` 的 `Label` 字段同为包私有）。组件子包跨包只接触前两者，因此 shaded 类型不出现在任何对外 API 签名中，构成「relocation + 源码抽象」双重隔离
- 目录分层与生成器保持一致：每个组件的字节码管线自成子包（`bytecode.field` / `bytecode.method` / `bytecode.constructor`），方法体写入器保持包私有、只依赖 `ByteCodeEmitter` 发指令，不因封装而合并子包；ASM 管线由三个组件共用，不再各写一份
- 栈映射帧与 maxStack/maxLocals 由 `ByteCodeSkeleton` 内的 `COMPUTE_FRAMES | COMPUTE_MAXS` 自动计算
- 生成类经 JDK `MethodHandles.Lookup#defineHiddenClass(NESTMATE)` 定义为目标类的 **nestmate 隐藏类**，天然可访问 private 字段
- 索引 0..N-1 对应当前类的 N 个字段
- 生成失败（字段数 > 阈值 450、或 nestmate 定义失败）返回 `null`；阈值按木桶理论取读写中最先触性能拐点的写路径，实测依据见 `../性能基准/FieldInvokerDegradeScoreJMH性能报告.md`

#### FieldVarHandleInvoker

- 持有一组 `VarHandle[]`，每个对应一个字段
- 通过 `MethodHandles.privateLookupIn(targetClass, lookup)` 创建，可访问 private 字段
- 索引 0..N-1 对应当前类的 N 个字段
- 相比字节码路径多出两份并行数组：`writable[]`（final 拦截）和 `fieldTypes[]`（特化 API 类型校验）

### 2.3 两条路径的公共契约

两条路径必须满足：

| 契约 | 说明 |
| :--- | :--- |
| 异常消息一致 | 消息前缀统一在 `MessagePrefixes` 常量中，禁止手写字符串 |
| 运行时三类校验 | 索引边界、特化类型匹配、可写性 |
| 校验顺序 | 先 boundary，再 writable（写入时），最后 type（特化入口） |
| 校验与消息对应 | 越界 / 特化类型不符 → `INVALID_FIELD_INDEX_PREFIX`；不可写 → `CANNOT_WRITE_FIELD_PREFIX` |
| 统一抛 `IllegalArgumentException` | 不引入自定义异常子类 |
| 通用入口不做类型校验 | `get` / `set` 由 JVM ClassCastException 兜底 |

### 2.4 索引在基础层的含义

基础层的索引是**当前类内部的编号**，从 0 开始连续分配。这个编号只在**本类范围内**有意义，与其他类的 invoker 互不相关。

---

## 三、FieldAccessors 层

### 3.1 聚合逻辑

`FieldAccessors` 是基础 invoker 的**路由器与索引转换器**。它做四件事：

1. **拉取全量字段**：`ByteBeanMemberResolver.resolveFields(targetClass)` 返回目标类 + 全部父类的字段列表（按类层级 → 类型描述符 → 字段名排序，子类同名字段替换父类）
2. **建立索引空间**：遍历字段列表，分配 0..M-1 的统一索引
3. **路由到正确的基础 invoker**：每个字段根据 `declaringClass` 决定走哪个基础 invoker
4. **转换索引层**：记录每个统一索引在声明类内的局部索引，转发时使用局部索引，不能直接透传统一索引

核心数据结构是四份并行数组：

```java
private final FieldInvoker[] fieldInvokers;  // 每个索引对应的基础访问器实例
private final String[] fieldNames;            // 每个索引对应的字段名
private final boolean[] writable;             // 每个索引是否可写
private final int[] localIndexes;             // 每个索引在声明类内的局部索引
```

### 3.2 路由与索引转换算法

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
    fieldNames[i] = field.getName();
    writable[i] = fieldAccessMeta.writable();
    localIndexes[i] = localIndex;
}
```

其中 `localIndexMapFor(declaringClass)` 与基础 invoker 完全同源：
`resolveFields(declaringClass).filter(f -> f.field().getDeclaringClass() == declaringClass)`，
再按解析器已排好的类内顺序编号。

### 3.3 统一索引 vs 基础索引

这里有一个关键设计：**统一索引与基础局部索引是两层下标，不能混用；聚合层负责转换**。

基础 invoker 按声明类自身的完整字段表编号；统一列表则会因子类遮蔽而删掉父类同名字段。两者的类内排序规则一致，但字段集合可能不同，因此局部索引必须查表得到，不能用统一列表的游标推算。

举例说明（`ChildEntity extends ParentEntity`，子类声明 2 个字段遮蔽父类 `publicField`）：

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

当上层调用 `accessors.getInt(3, childInstance)` 时：
- `FieldAccessors` 查 `fieldInvokers[3]` → 得到 `ParentEntity` 的基础 invoker
- 查 `localIndexes[3]` → 得到局部索引 `1`
- 调用 `parentInvoker.getInt(1, childInstance)` → 读到 `protectedField` 的初值 `10`

如果直接透传统一索引 `3`，父类 invoker 会把 `3` 当作局部索引，命中 `parentTransientField`，造成越界或静默读错字段。

> **前提条件**：`ByteBeanMemberResolver.resolveFields` 的三级排序（类层级 → 类型描述符 → 字段名）保证统一索引稳定、同声明类字段有序；聚合层与基础 invoker 各自按同一解析表达式重建声明类字段表并显式映射局部索引。由于不再依赖「统一列表的连续段等于声明类自身字段表」，父类字段被遮蔽导致统一列表缺项时也不会错位。

### 3.3.1 与 `MethodAccessors` 的局部索引建立方式对比

两套体系都要做「统一索引 → 局部索引」转换，但建立局部索引的方式不同，这是二者最关键的差异：

| 维度 | `FieldAccessors`（本规范） | `MethodAccessors`（见 `MethodInvoker设计规范.md`） |
| :--- | :--- | :--- |
| 全局列表顺序 | 按「类层级 → 类型描述符 → 字段名」排序，同声明类连续 | 按「方法名 → 方法描述符」排序，不按声明类层级 |
| 局部索引建立 | 按声明类 `resolveFields(declaringClass).filter(declaringClass == targetClass)` 重建自身字段表，以字段名为键显式映射 | `MethodGroup.of(declaringClass).filterDeclared(declaringClass)` 重建局部视图，以 `Method` 对象为键显式映射 |
| 基础 invoker 建表口径 | 基础层用同一 `resolveFields(...).filter(declaringClass == targetClass)` 表达式取当前类字段，两条路径同源 | 字节码 / MethodHandle 均用同一 `filterDeclared` 表达式重建，两条路径同源 |
| 对排序的依赖 | 三级排序保证统一索引稳定与类内有序；不依赖「统一列表连续段等于声明类自身字段表」 | **不依赖**同一声明类连续；父类与子类方法交错排列也不会错位 |
| 映射缺失保护 | 局部映射查不到字段时抛 `IllegalStateException` 快速失败 | 局部映射查不到方法时抛 `IllegalStateException` 快速失败 |

> 字段侧保留三级排序以稳定统一索引，但局部索引改为与基础 invoker 同源重建显式映射；这样父类字段被子类的同名字段遮蔽、统一列表缺项时也不会错位。对应实现见 `FieldAccessors` 类注释。

### 3.4 字段访问范围

`FieldAccessors` 严格对齐 [`../../../README.md`](../../../README.md#字段访问范围) 的全部条款，规则正文不在本文件复述；下表只列 `FieldAccessors` 的落实点：

| 规则条目（详见成员访问范围说明） | `FieldAccessors` 如何保证 |
| :--- | :--- |
| 实例字段可访问性 | `ByteBeanMemberResolver.resolveFields` 已做过滤，`FieldAccessors` 只消费结果 |
| static 排除 | resolver 层排除，`FieldAccessors` 的 `fieldAccessMetaList` 不含 static |
| final 只读 | `writable[i]` 标记 + getter/setter 索引分离查询 |
| 父子同名字段替换 | resolver 层已替换，`FieldAccessors` 的 `fieldAccessMetaList` 不含被遮蔽的父类字段 |
| 父类 private 可访问 | 通过「路由到父类的基础 invoker」间接访问，父类的基础 invoker 因是 nestmate 而能访问 private |

### 3.5 字段名查询

`FieldAccessors` 额外提供按字段名查索引的能力：

| 方法 | 返回 | 写入拦截层级 |
| :--- | :--- | :--- |
| `getFieldGetterIndex(name)` | ≥ 0 或 -1 | 第一层：不存在返回 -1 |
| `getFieldSetterIndex(name)` | ≥ 0 或 -1 | 第一层：不存在或 final 返回 -1 |

> 查询失败统一以 `-1`（`ExceptionCode.INVALID_INDEX`）作为哨兵值返回，不提供抛异常的「严格查询」入口：调用方拿到 `-1` 后自行决定处理方式，避免为同一语义维护两套入口。

### 3.6 缓存

`FieldAccessors` 按目标 Class 缓存，使用 Caffeine 弱引用（由 `bytebean-shaded` 提供私有命名空间，不向调用方传递原始依赖）：

```java
private static final Cache<Class<?>, Holder<FieldAccessors>> FIELD_ACCESSORS_CACHE =
        Caffeine.newBuilder()
                .weakKeys()      // 目标 Class 不再被强引用时条目可回收
                .weakValues()    // 聚合实例无外部强引用时可被回收，Class 仍存活也可能重建
                .build();
```

缓存值被回收后再次 `of` 会重新构建，不承诺同一 Class 返回同一实例；重建不改变索引与调用语义。

### 3.7 无可访问字段

当目标类（含父类）没有任何可访问实例字段时，`fieldAccessMetaList.isEmpty()`，`FieldAccessors.of` 返回 `Holder.empty()`。

该空 Holder 与基础层 `FieldByteCodeInvoker.of` 返回 `null` 语义不同：前者表示目标类没有可访问字段，后者表示字节码生成失败、由聚合层回退到 VarHandle 路径。

---

## 四、调用链示例

```java
ChildEntity child = new ChildEntity();

FieldAccessors accessors = FieldAccessors.of(ChildEntity.class).value();

// 1. 访问子类自己的字段
int childIndex = accessors.getFieldGetterIndex("childField");
String childValue = (String) accessors.get(childIndex, child);
// → fieldInvokers[childIndex] 是 ChildEntity 的基础 invoker
// → 调用 childInvoker.get(childIndex, child)

// 2. 访问父类的 publicOnly
int parentIndex = accessors.getFieldGetterIndex("publicOnly");
String parentValue = (String) accessors.get(parentIndex, child);
// → fieldInvokers[parentIndex] 是 ParentEntity 的基础 invoker
// → 调用 parentInvoker.get(parentIndex, child)

// 3. 访问父类的 privateField
int privateIndex = accessors.getFieldGetterIndex("privateField");
String privateValue = (String) accessors.get(privateIndex, child);
// → fieldInvokers[privateIndex] 是 ParentEntity 的基础 invoker
// → ParentEntity 的基础 invoker 因是 nestmate，能访问 ParentEntity.privateField
```

---

## 五、与测试用例文档的对应

| 分层 | 测试用例 | 承载文件 |
| :--- | :--- | :--- |
| 基础层（镜像测试） | FT-001 ~ FT-038、FT-045 ~ FT-048、EB-001 ~ EB-053 | `FieldByteCodeInvokerTest` / `FieldVarHandleInvokerTest` 及 Boundary |
| 聚合层（工厂职责） | FT-039 ~ FT-043、FT-049、EB-054 | `FieldAccessorsTest` |
| 规则覆盖矩阵 | 测试用例文档「成员访问范围说明 · 字段 → 用例覆盖矩阵」 | 统一由基础层镜像测试 + 工厂职责测试共同覆盖 |

---

## 六、约束与不变量

| 编号 | 约束 | 违反后果 |
| :--- | :--- | :--- |
| INV-01 | 基础 FieldInvoker 必须过滤掉 `declaringClass != targetClass` 的字段 | 父类字段在基础层产生索引，与统一索引冲突 |
| INV-02 | 聚合层必须与基础 invoker 同源重建声明类局部字段表，并显式映射局部索引；不得用统一列表游标推算 | 父类字段被子类遮蔽时统一列表缺项导致局部索引错位，读到错误字段 |
| INV-03 | 每个字段必须被路由到其 `declaringClass` 对应的基础 invoker | 对父类 private 字段调用子类 invoker，会因不是 nestmate 而访问失败 |
| INV-04 | 基础 invoker 失败时聚合层必须有回退路径（字节码失败回退 VarHandle） | 目标类无法被访问 |
| INV-05 | 两条路径的异常消息必须由 MessagePrefixes 常量统一 | 相同错误产生不同消息，上层难以统一处理 |
| INV-06 | `FieldAccessors` 与 `FieldInvoker` 接口解耦 | 上层依赖具体类而非接口，替换实现困难 |
