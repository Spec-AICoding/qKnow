---
trigger: model_decision
description: 
---

# OpenSpec 与 pstack 协同开发

OpenSpec 管「做什么」（规格、tasks、验收），pstack 管「怎么严谨地做」（剧本、技能、原则）。命中 OpenSpec 工作流且 pstack 已安装时，本规则与 openspec-skill-map.md、openspec-codegraph.md 一同生效；三者冲突时以人工闸门与 CodeGraph 证据链为准。

## 阶段叠加

- **explore / propose**：
  - 跨会话或上下文缺失时，先用 `/recall` 恢复相关工作状态。
  - 探索与写 design 前，用 `/how`、`/why` 收集代码证据（与 codegraph 证据并列，结论落到文件/类/配置项）。
  - design 落笔前用 `/architect` 方法先定类型、接口、数据形状。
  - propose 完成后的人工审阅闸门，用 `/interrogate` 对 design/specs 做对抗复核，产出质疑清单交用户裁定。
- **apply**：
  - 唯一任务清单是 `openspec/changes/<id>/tasks.md`；禁止用 figure-it-out 或 poteto-mode 自建第二份任务表。
  - 按任务类型点名剧本：新功能走 feature、结构改造走 refactoring、缺陷走 bug-fix、跨 PR 分阶段用 multi-phase-plan（分组对齐 tasks 结构）。
  - 每任务遵循 openspec-codegraph.md 的「定位→影响→人工确认→修改→测试→勾选」循环；写实现前先 `/tdd`（存在廉价本地测试路径时），测试失败先 systematic-debugging 定位根因。
  - 长任务用 show-me-your-work 记录决策 TSV（作为 verify 证据）；中断用 pause-safely 收尾；跨会话接手用 session-pickup。
- **verify**：
  - 用 `/interrogate` 对照 specs 评审实际 diff，并用 `/blast-radius` 校验影响面；遵循 principle-prove-it-works，以运行证据声称完成；运行 `openspec validate <change-id> --strict`。
- **archive**：
  - 归档后按 openspec-openwiki.md 增量刷新 OpenWiki；可选 `/reflect` 沉淀经验为技能改动，不替代刷新本身。

## 人工闸门优先（不可被 pstack 原则覆盖）

- pstack 的 `principle-never-block-on-the-human` 在 OpenSpec apply 阶段不适用：tasks 勾选前必须人工确认。
- 未确认或测试未通过的任务不得标记 `[x]`。
- autonomous-run 等自主推进只能在任务边界仍等待确认时使用；用户明确豁免本次闸门除外。
