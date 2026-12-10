# StrUtil 测试用例

> 本文档是 `StrUtil` 测试的 **唯一权威来源**。依据 `../../工程规范.md`，承载 `FT-xxx`（镜像 `StrUtilTest`）与 `EB-xxx`（镜像 `StrUtilBoundaryTest`），包 `io.github.archtiger.bytebean.extensions.support`。
> 依据 `../规范/ai-BeanCopier设计规范.md` 第 8 节：StrUtil 为替代 hutool `StrUtil.upperFirst/lowerFirst` 的自研最小实现。

## 〇、公共约定

1. 语义与 hutool 对齐：仅处理首字符，其余字符原样保留。
2. 空串原样返回，不抛异常。
3. 入参为 null 抛 `NullPointerException`，不设 null 容错（调用点保证非空）。
4. 大小写转换使用 `Character.toUpperCase/toLowerCase`（Unicode 感知，非 ASCII-only）。
5. 本文档每条用例均标注优先级；`FT` 主流程与规则验证为 P0，`EB` 边界与异常输入为 P1。
6. 本文档用例的预期副作用固定为无：入口均为纯字符串变换，不修改入参、全局状态或缓存；返回值即全部可观察结果。

## 一、完整功能测试（FT-xxx）

| 编号 | 场景 | 输入 → 预期 | 优先级 |
| :--- | :--- | :--- | :--- |
| FT-001 | upperFirst 常规 | "name"→"Name"；已大写 "Name"→"Name" | P0 |
| FT-002 | upperFirst 空串 | ""→""（原样，不抛异常） | P0 |
| FT-003 | upperFirst 首字符不可大写 | "1abc"→"1abc"；"_ab"→"_ab" | P1 |
| FT-004 | upperFirst 非 ASCII | "über"→"Über" | P1 |
| FT-005 | lowerFirst 常规 | "Name"→"name"；"NAME"→"nAME"（仅首字符变化） | P0 |
| FT-006 | lowerFirst 空串 / 首字符不可小写 | ""→""；"1abc"→"1abc" | P1 |

## 二、极端边界测试（EB-xxx）

| 编号 | 边界维度 | 输入 → 预期 | 优先级 |
| :--- | :--- | :--- | :--- |
| EB-001 | null 入参 | `upperFirst(null)` 抛 `NullPointerException` | P0 |
| EB-002 | null 入参 | `lowerFirst(null)` 抛 `NullPointerException` | P0 |
| EB-003 | 单字符 | "a"→"A"；"A"→"a" | P1 |
| EB-004 | 混合大小写主体不变 | upperFirst("hELLO")="HELLO"；lowerFirst("HELLO")="hELLO" | P1 |
| EB-005 | 代理对首字符 | upperFirst/lowerFirst 对 emoji（如 "😀x"）原样返回 | P2 |
