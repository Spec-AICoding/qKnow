---
trigger: model_decision
description: Use when executing any OpenSpec workflow (explore, propose, apply, verify, archive) to overlay agent-skill constraints on each stage.
---

# OpenSpec 与 Agent-Skills 协同

opsx 命令只提供编排骨架（生成什么、什么顺序），不自动加载 agent-skills。命中 OpenSpec 工作流时，本规则与 openspec-codegraph.md 一同生效，按阶段叠加以下约束：

- **explore**（/opsx:explore）：需求或设计意图未收敛时，先调用 brainstorming 技能再进入探索；探索结论必须落到具体文件/类/配置项。
- **propose**（/opsx:propose、/opsx:ff-change、/opsx:new + continue）：生成 artifacts 时强制内容质量约束——design 必须含决策与备选否决、风险缓解与回滚；specs 每个 Requirement 至少一个可测 Scenario（WHEN/THEN）；tasks 按依赖排序且每项可验证。
- **人工审阅闸门**（propose 完成后、apply 之前）：主动对整套设计做对抗式复核（逐条质疑决策、找漏洞与矛盾、核对规格可测性），产出质疑清单交用户裁定后才可进 apply。
- **apply**（/opsx:apply）：写实现代码前调用 test-driven-development 技能（先测试后实现）；遇到 bug 或测试失败先调用 systematic-debugging 定位根因，禁止未定位就改码；每任务遵循「定位→影响→人工确认→修改→测试→勾选」循环（见 openspec-codegraph.md）。
- **verify**（/opsx:verify）：调用 open-code-review（或 open-code-review-delegate）对照 spec 评审实际 diff；向用户声称完成前必须调用 verification-before-completion 拿到验证证据。
- **archive**（/opsx:archive）：归档后按 openspec-openwiki.md 增量刷新 OpenWiki（不手写 README），并确认 openspec/specs 主规格已同步。
- 技能未安装或调用失败时，按对应能力描述降级为 agent 自查执行，不得静默跳过。
