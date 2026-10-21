---
trigger: glob
glob:
  - "qknow-ui/src/**"
---

# 前端（qknow-ui）规范

- 技术栈：Vue 3.4 + Vite 5 + Element Plus + Pinia + Vue Router。
- 职责分工：Prettier 负责格式，ESLint 负责风格与错误检查；提交前用 `npm run eslint:lint`（可 `eslint:fix` 自动修复）。
- 页面视图按模块归入 `src/views/{app,dm,ext,kmc,system}`，通用内容放 `components`，接口放 `api`。
- 编排画布用 AntV X6/G6，图谱/图表用 vis-network / ECharts，勿随意新增同类可视化库。
