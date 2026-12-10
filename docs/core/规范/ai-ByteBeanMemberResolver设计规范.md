# ByteBeanMemberResolver 设计规范（ai 层）

对外行为以 [`README.md`](../../../README.md) 为唯一契约；本文件只规定解析器的实现与校验口径，不新增或改写 README 未声明的行为。README 未写明、但当前实现需要固定的规则标为“实现细化”，与 README 表述不一致的项集中在 §8 明示。

## 1. 公开入口

| 入口 | 输入 | 输出 | 职责 |
| :--- | :--- | :--- | :--- |
| `resolveFields(Class<?>)` | 目标类 | `List<FieldAccessMeta>` | 收集目标类与父类链的实例字段，标记可写性，排序 |
| `resolveMethods(Class<?>)` | 目标类 | `List<MethodAccessMeta>` | 收集目标类、父类链与接口默认方法，标记可调用，排序 |
| `resolveConstructors(Class<?>)` | 目标类 | `List<ConstructorAccessMeta>` | 校验类可构造，收集目标类声明的构造器，排序 |

- 三个入口只消费 `ReflectUtil` 的原始视图，不重新执行下游访问器的准入判断。
- 空列表是合法结果：表示该类在对应域没有可访问成员，由聚合层据此返回空 `Holder`。
- `targetClass` 为 `null` 抛 `NullPointerException`；primitive、void、数组类型抛 `IllegalArgumentException`（实现细化，见 §8）。

## 2. 字段规则

1. 从 `ReflectUtil.getFields(targetClass)` 收集目标类与全部父类的实例字段。
2. 过滤：跳过 `static` 字段（README）；跳过编译器生成的 `synthetic` 字段，如非静态内部类的 `this$0`（实现细化）。
3. 元数据：`final` 字段标记 `writable=false`，其余标记 `writable=true`；`transient` 不做特殊处理；所有权限（含父类 `private`）一律收录。
4. 父子同名字段全部保留，不做按名去重；子类声明排在父类声明之前。
5. 排序：声明类层级升序（目标类为 0，父类依次加一）；同一声明类内按类型描述符升序、字段名升序（实现细化，见 §8）。

## 3. 方法规则

1. 从 `ReflectUtil.getMethods(targetClass)` 收集目标类、父类链与接口默认方法的实例方法。
2. 过滤：跳过 `static` 方法、`Object` / `Record` 声明的方法（README）；跳过 `synthetic` 方法与桥接方法（实现细化）。
3. `final` / `abstract` / `native` 不做额外过滤；所有权限（含 `private`）一律收录，并标记 `invokable=true`。
4. 父子同签名方法全部保留，不做覆写去重；同一 `Method` 对象重复出现时只保留首次出现。
5. 排序：声明类层级升序（子类在前）；同为一声明类内按方法名升序、方法描述符升序（实现细化，见 §8）。

## 4. 构造器规则

1. 只从 `ReflectUtil.getDeclaredConstructors(targetClass)` 收集目标类自身声明的构造器，不向父类链扩展。
2. 校验：`abstract` 类与 enum 类抛 `IllegalArgumentException`（README）；primitive、void、数组类型同样抛 `IllegalArgumentException`（实现细化）。
3. 过滤：跳过 `synthetic` 构造器（实现细化）；跳过非静态成员内部类中首参为外部类实例的构造器——javac 不为其设置 `synthetic`，需按声明类与外部类显式识别（实现细化）。
4. 所有权限（public / protected / 包私有 / private）与 varargs 构造器一律收录，并标记 `invokable=true`；运行时授权失败不在解析阶段预判。
5. 排序：参数数量升序，再按构造器描述符升序；存在无参构造器时其索引为 0（实现细化，见 §8）。
6. 过滤后列表可以为空（例如非静态成员内部类的构造器全部被排除），聚合层据此返回空 `Holder`。

## 5. 校验层与过滤层

| 层级 | 入口 | 条件 | 结果 | 依据 |
| :--- | :--- | :--- | :--- | :--- |
| 校验 | 三个入口 | `targetClass == null` | `NullPointerException` | 实现 |
| 校验 | 三个入口 | primitive、void、数组类型 | `IllegalArgumentException` | 实现 |
| 校验 | `resolveConstructors` | abstract 类、enum 类 | `IllegalArgumentException` | README |
| 过滤 | `resolveFields` | static 字段 | 跳过 | README |
| 过滤 | `resolveFields` | synthetic 字段 | 跳过 | 实现 |
| 过滤 | `resolveMethods` | static 方法 | 跳过 | README |
| 过滤 | `resolveMethods` | `Object` / `Record` 声明的方法 | 跳过 | README |
| 过滤 | `resolveMethods` | synthetic 方法、桥接方法 | 跳过 | 实现 |
| 过滤 | `resolveConstructors` | synthetic 构造器 | 跳过 | 实现 |
| 过滤 | `resolveConstructors` | 非静态成员内部类、首参为外部类实例的构造器 | 跳过 | 实现 |

## 6. 不变量

| 编号 | 约束 |
| :--- | :--- |
| INV-01 | README 是成员准入的唯一契约；本文件的实现细化不得新增 README 未声明的对外行为 |
| INV-02 | 解析结果是索引空间的唯一事实来源；下游不得重新执行成员准入判断 |
| INV-03 | 同一目标类重复调用同一入口，返回顺序与内容一致 |
| INV-04 | 排序规则变更必须同步更新与索引相关的用例 |
| INV-05 | `private` 成员与 `private` 构造器在解析阶段与其他权限一视同仁 |
| INV-06 | 构造器列表不包含父类构造器 |
| INV-07 | 列表内同一成员对象只出现一次；父子同名 / 同签名属于不同对象，不受此约束 |

## 7. 与下游的衔接

- 基础 invoker 用 `resolveFields / resolveMethods` 的结果按 `declaringClass == targetClass` 过滤，得到声明类局部索引空间。
- 聚合层用完整解析结果建立继承链统一索引，并按声明类路由与转换局部索引。
- 构造器域只有一层索引，基础 invoker 与聚合层共用 `resolveConstructors` 的同一顺序。

## 8. 实现细化与 README 差异

| 项 | README | 当前实现 | 性质 | 处理 |
| :--- | :--- | :--- | :--- | :--- |
| 同一声明类内排序 | 按声明顺序 | 字段按类型描述符、字段名；方法按方法名、描述符 | 实现细化，索引顺序可能与声明顺序不同 | 当前版本保留；若以 README 为准则，需同时调整实现与用例 |
| 字段 synthetic 过滤 | 未声明 | 跳过编译器合成字段 | 实现细化 | 保留 |
| 方法 synthetic / 桥接过滤 | 未声明 | 跳过编译器生成方法 | 实现细化 | 保留 |
| 构造器过滤 | 未声明 | 跳过 `synthetic` 构造器；非静态成员内部类首参为外部实例的构造器另行排除（javac 不将其标为 `synthetic`） | 实现细化 | 保留 |
| 构造器索引 0 | 未声明 | 参数数量升序；有参时无参构造器优先 | 实现细化，供无参入口使用 | 保留 |
| 类级入参校验 | 未声明 | null、primitive、void、数组的失败形态 | 实现细化 | 保留 |

## 9. 对应用例文档

功能与边界用例见 `../测试用例/ByteBeanMemberResolver测试用例.md`。用例以 README 与本文件为预期来源，不得以现状反向改写契约。
