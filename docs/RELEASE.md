# 版本发布计划

本文件登记各版本的范围与功能，是发布节奏的规划文档，不是行为契约。成员访问范围等对外行为以 [`README.md`](../README.md) 为唯一来源。

## v0.6.0（行为收敛、可访问范围与稳定性）

本版本收敛构造器域与方法域两条实现路径的异常口径，补齐名称维度查询与索引反查入口，并让访问范围随模块开放度变化；三域的索引空间、排序与既有异常语义不变。

### 功能

**构造器域异常收敛**：句柄路径不再把 `RuntimeException` 与 `Error` 一律包装，改为原样透出，仅受检异常包装为 `RuntimeException`；引用类型不兼容、基本类型参数为 `null`、带参构造器传 `null` 实参数组、构造器自身异常四类场景两路径给出同一异常类型。设计方案见 [`core/算法/构造器异常收敛方案.md`](./core/算法/构造器异常收敛方案.md)。

**方法域异常口径对齐**：方法调用句柄路径的 `RuntimeException`、`Error` 与受检异常均原样透出，不再包装；与字节码路径完全一致。实参个数不属于核心校验，两条路径均快速失败但异常类型不保证统一：字节码路径少传抛 `ArrayIndexOutOfBoundsException`、多传被忽略，句柄路径抛 `IllegalArgumentException`。

**查询与反查入口**：方法域新增 `indexOfName(String)` 与 `memberNameOf(int)`，字段域新增 `fieldNameOf(int)`，构造器域新增零参重载 `indexOfParams()`，调用方可自建「名称 → 索引」表。

**空结果取值**：`Holder.value()` 在空 Holder 上返回 `null`；新增 `valueOrThrow()`，空 Holder 上抛 `IllegalStateException`，供需要显式失败的位置使用。

**未开放模块的成员访问**：JDK 未开放模块中的公开类不再整类不可用——能取得私有访问权时行为不变（字节码优先，失败回退句柄）；拿不到时只索引 public 成员，改用 `publicLookup` 句柄访问，非 public 成员排除；隐藏类等整体不可访问的目标返回空 `Holder`。可访问范围因此随 `--add-opens` 等运行参数变化。

**单声明类失败不中止构建**：某声明类不可用时跳过其成员并继续其余成员，DTO 继承 JDK 类型时子类自有成员不再一起丢失。

**缓存与生命周期**：三域聚合访问器与基础 invoker 按目标类直接持 Caffeine 弱键弱值 `Cache<Class<?>, …>`，无强引用时条目随 GC 回收，回收后按需重建，条目仍随 Class 卸载清理；解析与分组结果同样按类缓存；三个字节码生成器的生成结果改用按目标 Class 的 `ClassValue`，生成类随 Class 卸载回收。

**回退阈值与分片**：三域按实测拐点确定回退阈值（字段域按字段数 450，方法 / 构造器按评分阈值），超出即回退 handle；阈值以内的超大成员数类走单层动态分片，继续留在字节码快路径。

**接口定位声明**：`FieldInvoker` / `MethodInvoker` / `ConstructorInvoker` 明确由 ByteBean 自身实现，不是扩展点；新增入口可能以 `default` 方法提供。

**模块化边界**：`bytebean-core` 与 `bytebean-extensions` 提供 `module-info`，模块名为 `io.github.archtiger.bytebean.core` 与 `io.github.archtiger.bytebean.extensions`，只导出公开访问面（core 为 `core` 与三个 `core.invoker.*` 包，extensions 为 `extensions.copier`）；`bytebean-shaded` 仍以清单的 `Automatic-Module-Name` 固定为 `io.github.archtiger.bytebean.shaded`。类路径使用不受影响，详见 [`工程规范.md`](./工程规范.md) §4.3。

### extensions

**复制计划缓存与类型化入口**：`BeanCopier` 的复制计划改为按类对缓存（registry 不入键，只在执行期查表），基本类型属性走定长入口、跳过装箱；`copy` 的目标构造器解析与计划同生命周期。新增 `BeanCopier.clearCaches()`，供容器卸载或热部署前释放强键对 DTO Class 的引用。详见 [`extensions/规范/ai-BeanCopier设计规范.md`](./extensions/规范/ai-BeanCopier设计规范.md)。

### 不在范围

- JMH 基准实测：只保证编译通过，实测由用户手动触发。

## v0.5.0（重大功能增加）

本版本改造 core 域字段与方法的成员索引模型：取消「子类替换父类」的去重，父类被遮蔽 / 覆写的成员一并进入统一索引，两条查询路径据此分工——按名 / 签名查询按统一索引顺序（子类优先）返回首个匹配，按反射对象查询以 `Field.equals` / `Method.equals` 精确匹配到具体声明类；方法排序显式以声明类层级为第一关键字，不依赖稳定排序的隐式顺序。构造器不继承、不替换，索引规则不变；调用仍由 JVM 虚分派到子类实现。

### 不在范围

- 方法调用分派：按父类方法索引调用仍由 JVM 虚分派到子类实现，本版本不改变调用语义。
- JMH 基准实测：只保证编译通过，实测由用户手动触发。
