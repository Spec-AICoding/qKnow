---
trigger: model_decision
description: Use when executing any OpenSpec workflow, including proposal, design, specs, tasks, apply, verify, and archive.
---

# OpenSpec 与 CodeGraph 协同

- 执行 OpenSpec 变更前，先运行 `codegraph status -j` 确认索引可用与新鲜度。未初始化时不得擅自执行 init；索引过期时需先说明并等待确认后再同步。
- 生成或修改 proposal / design / specs / tasks 前，使用 `codegraph context`、`codegraph explore`、`codegraph implementations`、`codegraph impact` 收集代码证据，将入口符号、调用链、影响模块和关联测试写入对应 artifact。
- 执行 apply 时，每个任务按「定位符号 -> 评估影响 -> 人工确认 -> 修改 -> 查找测试 -> 运行测试 -> 勾选任务」进行：
  - 定位：`codegraph explore "<任务关键词或符号>"`，必要时使用 `codegraph node`、`codegraph implementations`；
  - 影响：`codegraph impact <核心符号> -d 2`，并结合实际 diff 检查调用方；
  - 测试：`codegraph affected <改动文件...> -q`，无法覆盖时补充项目测试。
- 测试未通过或未完成验证时，不得将 `tasks.md` 中对应任务标记为 `[x]`。
- verify 阶段必须对比 specs、tasks、实际 diff、CodeGraph 影响面和关联测试结果，再运行 `openspec validate <change-id> --strict`。
- CodeGraph 只提供静态代码证据，不能替代运行测试和 `openspec validate --strict`；两者没有自动集成，需要在各阶段显式执行。
