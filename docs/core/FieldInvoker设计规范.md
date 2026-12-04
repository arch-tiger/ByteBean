# FieldInvoker 设计规范

本文档定义 FieldInvoker 体系的分层职责边界，解决**父子类字段访问**这一核心问题。

---

## 一、分层职责总览

FieldInvoker 体系按「**基础访问器** ← **聚合工厂**」两层拆分：

| 层级 | 类 | 职责 | 字段范围 | 核心能力 |
| :--- | :--- | :--- | :--- | :--- |
| 基础 | `FieldByteCodeInvoker` / `FieldVarHandleInvoker` | 单类字段的直接读写 | **仅当前类声明**的字段（`declaringClass == targetClass`） | 字节码 tableswitch / VarHandle 直接访问 |
| 聚合 | `FieldInvokerFactory` | 父子类字段的统一索引空间与路由 | **目标类 + 全部父类**的字段 | 多基础 invoker 拼装 + 字段名查询 + 缓存 |

> 接口 `FieldInvoker` 是两层共用的契约：两层都实现这个接口，上层只依赖接口不关心底层是哪个实现。

### 设计意图

为什么要两层？

1. **基础层只做一件事**：给我一个 Class，我能最快地读写它自己声明的字段。它不知道也不关心父类，这样字节码生成器和 VarHandle 创建都简单干净。
2. **父类字段怎么办**：FieldInvokerFactory 负责把父类字段一起拉进来，根据每个字段的 `declaringClass` 决定路由到哪个基础 invoker。
3. **上层看起来是一个整体**：调用方只跟 Factory 打交道，传入统一索引，Factory 内部切换 invoker 并透传调用。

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

- 通过 ByteBuddy 生成字节码实现类，每个方法内部用 `tableswitch` 按索引分支
- 生成类是目标类的 **nestmate 隐藏类**，天然可访问 private 字段
- 索引 0..N-1 对应当前类的 N 个字段
- 生成失败（字段数 > 阈值 500、或 nestmate 定义失败）返回 `null`

#### FieldVarHandleInvoker

- 持有一组 `VarHandle[]`，每个对应一个字段
- 通过 `MethodHandles.privateLookupIn(targetClass, lookup)` 创建，可访问 private 字段
- 索引 0..N-1 对应当前类的 N 个字段
- 相比字节码路径多出两份并行数组：`writable[]`（final 拦截）和 `fieldTypes[]`（特化 API 类型校验）

### 2.3 两条路径的公共契约

两条路径必须满足：

| 契约 | 说明 |
| :--- | :--- |
| 异常消息一致 | 消息前缀统一在 `AsmUtil` 常量中，禁止手写字符串 |
| 运行时三类校验 | 索引边界、特化类型匹配、可写性 |
| 校验顺序 | 先 boundary，再 type（特化入口），最后 writable（写入时） |
| 统一抛 `IllegalArgumentException` | 不引入自定义异常子类 |
| 通用入口不做类型校验 | `get` / `set` 由 JVM ClassCastException 兜底 |

### 2.4 索引在基础层的含义

基础层的索引是**当前类内部的编号**，从 0 开始连续分配。这个编号只在**本类范围内**有意义，与其他类的 invoker 互不相关。

---

## 三、FieldInvokerFactory 层

### 3.1 聚合逻辑

Factory 是基础 invoker 的**路由器**。它做三件事：

1. **拉取全量字段**：`ByteBeanMemberResolver.resolveFields(targetClass)` 返回目标类 + 全部父类的字段列表（已按字段名排序、子类同名字段替换父类）
2. **建立索引空间**：遍历字段列表，按字段名分配 0..M-1 的统一索引
3. **路由到正确的基础 invoker**：每个字段根据 `declaringClass` 决定走哪个基础 invoker

核心数据结构是三份并行数组：

```java
private final FieldInvoker[] fieldInvokers;  // 每个索引对应的基础访问器实例
private final String[] fieldNames;            // 每个索引对应的字段名
private final boolean[] writable;             // 每个索引是否可写
```

### 3.2 路由算法

```java
Class<?> currentClass = targetClass;
FieldInvoker currentInvoker = invokerFor(targetClass);

for (int i = 0; i < fieldAccessMetaList.size(); i++) {
    FieldAccess fieldAccessMeta = fieldAccessMetaList.get(i);
    Class<?> declaringClass = fieldAccessMeta.field().getDeclaringClass();

    // 字段归属切换到父类时，同步切换基础 invoker
    if (declaringClass != currentClass) {
        currentClass = declaringClass;
        currentInvoker = invokerFor(currentClass);
    }

    fieldInvokers[i] = currentInvoker;
    fieldNames[i] = fieldAccessMeta.field().getName();
    writable[i] = fieldAccessMeta.writable();
}
```

### 3.3 统一索引 vs 基础索引

这里有一个关键设计：**Factory 给上层的索引，和基础 invoker 内部的索引，是同一个值**。

举例说明：

```
ChildEntity extends ParentEntity
  ├── private String childField    → index 0
  ├── public Field publicField     → index 1 (子类遮蔽父类)
  └── ParentEntity 的字段:
      ├── public Field publicOnly  → index 2
      ├── protected int protectedField → index 3
      └── ...
```

当上层调用 `factory.getInt(3, childInstance)` 时：
- Factory 查 `fieldInvokers[3]` → 得到 `ParentEntity` 的基础 invoker
- 直接调用 `parentInvoker.getInt(3, childInstance)`

为什么可以直接复用索引？因为：
- 每个基础 invoker 的字段列表是**连续的**、从 0 开始的
- Factory 遍历的字段列表也是**从子类到父类、每个类内部按名称排序**的连续序列
- 只要两者排序一致，同一个类的字段在两边的编号就天然对齐

> **前提条件**：`ByteBeanMemberResolver.resolveFields` 的输出顺序，必须保证每个类内部的字段排序与基础 invoker 生成时的排序一致。目前两边都按字段名升序，满足这个前提。

### 3.4 字段操作规则

Factory 严格对齐「字段操作规范」的全部规则：

| 规则 | Factory 如何保证 |
| :--- | :--- |
| 所有实例字段可读可写（除 final） | `ByteBeanMemberResolver.resolveFields` 已做过滤，Factory 只消费结果 |
| static 不参与 | resolver 层排除，Factory 的 fieldAccessMetaList 不含 static |
| final 只读 | `writable[i]` 标记 + getter/setter 索引分离查询 |
| 父子同名字段子类优先 | resolver 层已替换，Factory 的 fieldAccessMetaList 不含被遮蔽的父类字段 |
| 父类 private 可访问 | 通过「路由到父类的基础 invoker」间接访问，父类的基础 invoker 因是 nestmate 而能访问 private |

### 3.5 字段名查询

Factory 额外提供按字段名查索引的能力：

| 方法 | 返回 | 写入拦截层级 |
| :--- | :--- | :--- |
| `getFieldGetterIndex(name)` | ≥ 0 或 -1 | 第一层：不存在返回 -1 |
| `getFieldSetterIndex(name)` | ≥ 0 或 -1 | 第一层：不存在或 final 返回 -1 |
| `getFieldGetterIndexOrThrow(name)` | ≥ 0 或抛 IAE | 严格查询，抛 `Cannot get field: xxx` |
| `getFieldSetterIndexOrThrow(name)` | ≥ 0 或抛 IAE | 严格查询，抛 `Cannot set field: xxx` |

### 3.6 缓存

Factory 按目标 Class 缓存，使用 Caffeine 弱引用：

```java
private static final Cache<Class<?>, FieldInvokerFactory> FIELD_INVOKER_FACTORY_CACHE =
        Caffeine.newBuilder()
                .weakKeys()      // 目标 Class 被卸载时自动清除
                .weakValues()
                .build();
```

### 3.7 无可访问字段

当目标类（含父类）没有任何可访问实例字段时，`fieldAccessMetaList.isEmpty()`，Factory 返回 `null`。

---

## 四、调用链示例

```java
ChildEntity child = new ChildEntity();

FieldInvokerFactory factory = FieldInvokerFactory.of(ChildEntity.class);

// 1. 访问子类自己的字段
int childIndex = factory.getFieldGetterIndex("childField");
String childValue = (String) factory.get(childIndex, child);
// → fieldInvokers[childIndex] 是 ChildEntity 的基础 invoker
// → 调用 childInvoker.get(childIndex, child)

// 2. 访问父类的 publicOnly
int parentIndex = factory.getFieldGetterIndex("publicOnly");
String parentValue = (String) factory.get(parentIndex, child);
// → fieldInvokers[parentIndex] 是 ParentEntity 的基础 invoker
// → 调用 parentInvoker.get(parentIndex, child)

// 3. 访问父类的 privateField
int privateIndex = factory.getFieldGetterIndex("privateField");
String privateValue = (String) factory.get(privateIndex, child);
// → fieldInvokers[privateIndex] 是 ParentEntity 的基础 invoker
// → ParentEntity 的基础 invoker 因是 nestmate，能访问 ParentEntity.privateField
```

---

## 五、与测试用例文档的对应

| 分层 | 测试用例 | 承载文件 |
| :--- | :--- | :--- |
| 基础层（镜像测试） | FT-001 ~ FT-038、FT-045 ~ FT-048、EB-001 ~ EB-053 | `FieldByteCodeInvokerTest` / `FieldVarHandleInvokerTest` 及 Boundary |
| 聚合层（工厂职责） | FT-039 ~ FT-043 | `FieldInvokerFactoryTest` |
| 规则覆盖矩阵 | 测试用例文档「README 字段操作规则 → 用例覆盖矩阵」 | 统一由基础层镜像测试 + 工厂职责测试共同覆盖 |

---

## 六、约束与不变量

| 编号 | 约束 | 违反后果 |
| :--- | :--- | :--- |
| INV-01 | 基础 FieldInvoker 必须过滤掉 `declaringClass != targetClass` 的字段 | 父类字段在基础层产生索引，与 Factory 索引冲突 |
| INV-02 | Factory 遍历的字段顺序必须与基础 invoker 生成时的排序一致 | 同一个类的字段在两边编号不同，Factory 透传调用会读错字段 |
| INV-03 | 每个字段必须被路由到其 `declaringClass` 对应的基础 invoker | 对父类 private 字段调用子类 invoker，会因不是 nestmate 而访问失败 |
| INV-04 | 基础 invoker 失败时 Factory 必须有回退路径（字节码失败回退 VarHandle） | 目标类无法被访问 |
| INV-05 | 两条路径的异常消息必须由 AsmUtil 常量统一 | 相同错误产生不同消息，上层难以统一处理 |
| INV-06 | FieldInvokerFactory 与 FieldInvoker 接口解耦 | 上层依赖具体类而非接口，替换实现困难 |
