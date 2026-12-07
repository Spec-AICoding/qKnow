---
trigger: model_decision
description: Use when an OpenSpec change needs OpenWiki context, or when a change touches wiki sources / claims and requires a refresh.
---

# OpenSpec 与 OpenWiki 协同

OpenWiki 是源码生成的分域现状索引（`openwiki/` 页面 + `.claims/` 可验证断言），既不是规格也不是需求来源。命中 OpenSpec 工作流时，本规则与 openspec-codegraph.md、openspec-skill-map.md、openspec-pstack.md 一同生效；具体做法调用 openwiki 技能，本规则只管时机与红线。

- **读（explore / propose）**：仅当 design 需要组织层证据（模块职责、链路拓扑、既有约定）时读，单次不超过 2 页，优先 `architecture/overview`、`backend/module-layering`、`graph/dual-engine`；结论必须落到 `repo://` 路径，与 codegraph 证据并列，不得替代符号级定位。
- **新鲜度**：引用页面前比对 `.page-manifest.json` 中该页 `gitHead` 与当前 HEAD，落后即在 design 内标注 baseline 与落后提交数；陈旧只降权，不阻断 propose。
- **apply**：wiki 只作"现状描述"证据；影响面仍以 `codegraph impact` 与实际 diff 为准，不得因 wiki 已声明某约束而跳过测试或人工确认。
- **claims 同步**：若变更改变了 `.claims/<domain>.json` 中某条断言的约束（其 evidence 为 repo 路径 + 行哈希），`openspec/specs` 与该 claim 必须同批更新，禁止只改其一。
- **写（archive）**：按本次 change 触及的 `sources[]` 反查页面做增量刷新，禁止 `init`、全量 rebuild、删除既有页面（三者需单独人工确认）。
- **权威顺序**：源码与测试 > wiki 页面 > AGENTS / QUICKSTART / README 的陈述；发现文档过时按源码修正并在变更中记录冲突点。
- 生成页不得手改；未经源码复核的 wiki 结论不得直接写进 design 或 specs。
- 技能与 CLI 均不可用时按对应能力描述降级自查，不得静默跳过。
