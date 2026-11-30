---
type: frontend-architecture
title: 前端架构（Vue 3 单页应用）
description: qknow-ui 的启动装配、Vite 构建与开发代理、后端菜单驱动的路由与权限守卫、axios 与 SSE 双请求通道，以及视图分区与可视化库的分工。
tags: [frontend, vue, vite, routing, permission, sse, visualization]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-3bcc2aabbb00cd3b75f487c4
    resource: repo://qknow-ui/.env.development
  - id: openwiki-source-1bd43e4d0f9f42dcb9855ab0
    resource: repo://qknow-ui/.env.production
  - id: openwiki-source-5d2ec9667ff8dcebe2c3da5e
    resource: repo://qknow-ui/login/index.html
  - id: openwiki-source-579defa38dfc051d692456d0
    resource: repo://qknow-ui/src/api/app/chat/message/index.js
  - id: openwiki-source-713674211d36c9a0f1faead4
    resource: repo://qknow-ui/src/api/app/chat/workflow/log.js
  - id: openwiki-source-494ad48b0c17b1b892cc70a3
    resource: repo://qknow-ui/src/api/kb/agent/debug.js
  - id: openwiki-source-f565e7e9f7eb820f68ec052e
    resource: repo://qknow-ui/src/api/kb/bot/flow.js
  - id: openwiki-source-2d7bf0ba8ab975a3910d3b4b
    resource: repo://qknow-ui/src/App.vue
  - id: openwiki-source-75c6f91aebf7d605aae3164f
    resource: repo://qknow-ui/src/components/MarkdownView/index.vue
  - id: openwiki-source-c0d6dfea026fabff40ae4020
    resource: repo://qknow-ui/src/main.js
  - id: openwiki-source-8bae2dcd4414e80cddc5bc91
    resource: repo://qknow-ui/src/permission.js
  - id: openwiki-source-7dd3564fb36e6bb92f629a3e
    resource: repo://qknow-ui/src/router/ext/public/index.js
  - id: openwiki-source-137ce31ba78f5ae4503314ae
    resource: repo://qknow-ui/src/router/index.js
  - id: openwiki-source-d43873bf25dfbfd87ba09204
    resource: repo://qknow-ui/src/router/kg/dynamic/index.js
  - id: openwiki-source-978837d781f049f7b8d64d8e
    resource: repo://qknow-ui/src/router/kg/public/index.js
  - id: openwiki-source-e19fcc517710e38364e1fbaa
    resource: repo://qknow-ui/src/store/system/permission.js
  - id: openwiki-source-8e57a1f9dc0a8c71f3904996
    resource: repo://qknow-ui/src/utils/graph.js
  - id: openwiki-source-ccf498225c9b2e4dd1e187bb
    resource: repo://qknow-ui/src/utils/kkFileView.js
  - id: openwiki-source-44eda8ae98ad495bc84a00e1
    resource: repo://qknow-ui/src/utils/opBase.js
  - id: openwiki-source-7e0593292482aceccc407b44
    resource: repo://qknow-ui/src/utils/request.js
  - id: openwiki-source-e985f7030210ad36bec536e0
    resource: repo://qknow-ui/src/views/app/graphExploration/index.vue
  - id: openwiki-source-6b11b4f7afb289015ed69d29
    resource: repo://qknow-ui/src/views/ext/extractResults/index.vue
  - id: openwiki-source-45312a7e26e8bcc7f07682c2
    resource: repo://qknow-ui/src/views/kb/bot/build/index.vue
  - id: openwiki-source-909f06d3265d1863e10a376c
    resource: repo://qknow-ui/src/views/kd/botOperation/index.vue
  - id: openwiki-source-2067b409571d9c71182182ee
    resource: repo://qknow-ui/src/views/system/index.vue
  - id: openwiki-source-1f82e474ddd8f1f42a782315
    resource: repo://qknow-ui/src/views/system/monitor/cache/index.vue
  - id: openwiki-source-31d13aae6d1f0a9b6885d687
    resource: repo://qknow-ui/ssoLogin/index.html
  - id: openwiki-source-a557b2011c6e967c1e8d0d62
    resource: repo://qknow-ui/vite.config.js
  - id: openwiki-source-499ddd7c3c10295b2c9ff557
    resource: repo://qknow-ui/vite/plugins/index.js
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 前端架构（Vue 3 单页应用）

`qknow-ui` 是与后端完全分离的 Vue 3.4 + Vite 5 单页应用。开发态由 Vite dev server 提供页面并把 `/dev-api` 反向代理到 `http://localhost:8099` 的后端；生产构建后的静态资源以 `/prod-api/` 作为接口前缀，交给网关或 Nginx 转发。除 `qknow-ui/` 之外的任何模块都不含前端代码，前后端只通过 HTTP 与 SSE 交互。

## 启动装配

`src/main.js` 是唯一的应用入口，装配顺序决定了很多"隐式可用"的能力：

1. 引入 `anivia-components` 组件库与 Element Plus 中文语言包，并加载三份全局样式（`index.scss`、`qknow.scss`、`table-style-optimized.scss`）与两套 iconfont。
2. 创建应用后注册全局方法：`useDict`、`download`、`parseTime`、`resetForm`、`handleTree`、`addDateRange`、`selectDictLabel(s)`，以及事件总线 `$bus`。
3. 注册全局组件：`DictTag`、`Tag`、`Pagination`、`TreeSelect`、`FileUpload`、`ImageUpload`、`ImagePreview`、`RightToolbar(2)`、`Editor`、`GuideTip`、`QtFormItem`、`svg-icon`。因此业务页面里大量模板标签不需要局部 import。
4. 依次 `app.use(router)`、`app.use(store)`（Pinia）、`app.use(plugins)`、`app.use(elementIcons)`，再执行 `directive(app)` 注册 `v-hasPermi` 等指令。
5. Element Plus 使用 `zh-cn` locale，组件尺寸从 Cookie `size` 读取（缺省 `default`）。
6. 最后 `import './permission'`：这行 import 才是路由守卫的挂载点，顺序在 `app.mount` 之前。

根组件 `src/App.vue` 是 `<router-view>` 的直接包装：登录后（`localStorage.username` 存在）整体套一层 `el-watermark` 水印，`/login` 与 `/sso/login` 不显示水印；`onMounted` 里初始化主题样式与 favicon。

## 构建与开发服务器

`vite.config.js` 的关键决策：

- `base` 在开发与生产都固定为 `/`（三元表达式的两个分支相同），不支持子路径部署。
- `rollupOptions.output.manualChunks` 按 `node_modules/<包名>` 的第一层目录名拆包，第三方依赖天然分 chunk，不再手工维护 vendor 列表。
- 别名 `~` 指向项目根、`@` 指向 `src`；扩展名解析包含 `.vue`。
- 插件链由 `vite/plugins/index.js` 组装：`@vitejs/plugin-vue` + `unplugin-auto-import` + `unplugin-vue-setup-extend-plus`（让 `<script setup name="X">` 生效）+ `vite-plugin-svg-icons`，只有 build 时才追加 `vite-plugin-compression`。
- postcss 里挂了一个内联插件，移除 CSS 中的 `@charset` 规则，规避打包时的 charset 顺序告警。

开发服务器 `port: 80`、`host: true`、`open: true`，并以四组 `proxy` 拼接多服务：

| 代理前缀 | 目标 | 路径处理 | 用途 |
|---|---|---|---|
| `/dev-api` | `http://localhost:8099` | `rewrite` 去掉前缀 | 主后端 REST 接口（`VITE_APP_BASE_API`） |
| `/v3/api-docs` | `http://localhost:8099` | 原样透传 | 在线接口文档 |
| `/flyflow-api` | `VITE_APP_FLOW_API`（开发默认 `http://localhost:26859`） | 去掉前缀 | 独立工作流引擎 flyflow |
| `/kkfileview` | `http://localhost:28012` | **保留**前缀 | kkFileView 在线预览，其自身配置了 `/kkfileview` context-path |

`/kkfileview` 保留前缀这一点容易踩坑：其他三条代理都做了 rewrite，唯独 kkFileView 依赖自身 context-path 匹配。前端 `src/utils/kkFileView.js` 也配套设计为同源访问——优先读 `VITE_APP_FILE_VIEW`，留空时拼接 `window.location.origin + '/kkfileview'`，避免 HTTPS 页面直接请求独立的 HTTP 端口被浏览器拦截。

多页入口已存在但未启用：`login/` 与 `ssoLogin/` 各自有 `index.html` + `index.js`，而 `rollupOptions.input` 当前只注册了 `main`（nested 入口被注释），所以构建产物只有一个 SPA 入口。

## 路由与权限

路由来源分三类：

1. **公共路由** `constantRoutes`：由 `system`、`app`、`kmc`、`kb`、`kg`、`kac` 六个 `router/<模块>/public/index.js` 展开合并，应用启动即注册。
2. **前端动态路由** `dynamicRoutes`：`system`、`kmc`、`kg` 三个 `<模块>/dynamic/index.js`，声明时带 `permissions` 或 `roles`，登录后再按权限过滤注册。
3. **后端菜单路由**：登录后调用 `getRouters()` 获取，是侧边栏与大部分业务页面的真正来源。

`store/system/permission.js` 的 `generateRoutes()` 把三者缝合：

- 先 `setActiveMenu` 递归为每个节点补 `meta.activeMenu`（解决带参数菜单无法高亮）；
- `filterAsyncRouter` 把后端返回的 `component` 字符串映射成组件：`Layout`、`ParentView`、`InnerLink` 三个特殊值走固定组件，其余交给 `loadView`；
- `loadView` 用 `import.meta.glob('./../../views/**/*.vue')` 建立「路径字符串 → 动态 import」索引，后端只需存 `ext/extUnstructTask/index` 这样的相对路径；
- `filterDynamicRoutes` 用 `permissions`/`roles` 过滤前端 `dynamicRoutes` 并先 `addRoute`；
- 结果分别落到 `addRoutes`、`sidebarRouters`、`defaultRoutes`、`topbarRouters`。

守卫链路在 `src/permission.js`：

- 白名单固定为 `/login`、`/register`、`/sso/login`、`/sso`、`/app/graphExploration/2`。最后一项是刻意的免登录图谱探索入口。
- 有 token 但 `userStore.roles` 为空时，先 `getInfo()` 再 `generateRoutes()`，随后 `next({ ...to, replace: true })` 确保动态路由已就位；失败则 `logOut()` 并回首页。
- 无 token 时分两种认证模式：`client` 模式重定向 `/login?redirect=<fullPath>`；`sso` 模式拼装 `serverUrl + /oauth2/authorize?response_type=code&client_id=...&redirect_uri=<appUrl>/sso&state=<fullPath>` 整页跳转。
- 401 的重新登录入口在 `utils/request.js`：`ElMessageBox` 单例确认框，确认后 `logOut()` 并跳 `/index`。

`router/index.js` 里还挂了第二个 `beforeEach`：每次切换前 `clearCancelTokens()` 取消所有在途请求，并处理动态标题。`resetRouter()` 不做 `removeRoute` 逆向清理，而是直接整页跳到 `/login/`，用页面重载丢弃动态路由表。

**kg 与 ext 的导航合并**：`ext` 没有独立的顶级菜单。`router/kg/public/index.js` 导入 `extPublicRouter` 并把它展开在 `/kg` 的 children 里，所以 `ext/extSchemaDetail`、`ext/extractResults`、`ext/structuredResult`、`ext/addStructTask` 等隐藏详情页全部挂在 `/kg` 前缀下，与它们的 `meta.activeMenu: '/kg/ext/...'` 对应。判断某个 ext 页面的 URL，要先去 `router/ext/public/index.js` 找它被挂到了哪个父级。

权限有两条腿：页面级靠后端菜单 + `dynamicRoutes` 的 `permissions`（例如 `/kg/graph` 要求 `kg:graph:graph:list`）；按钮级靠 `v-hasPermi` 指令与 `plugins/auth.js` 的 `hasPermi*`/`hasRole*`，其中 `*:*:*` 与角色 `admin` 视为超级权限。

## 请求层

`src/utils/request.js` 是全站唯一的 axios 实例：

- `baseURL = VITE_APP_BASE_API`，超时 30 秒。
- 请求拦截统一注入 `Authorization: Bearer <token>`；请求头 `isToken: false` 可跳过。
- `VITE_APP_OPEN_PROXY_PUT_DELETE_REQUEST=true` 时把 PUT/DELETE 改写为 POST，并加 `X-HTTP-Method-Override` 保留原语义——为政务内网禁用 PUT/DELETE 的场景准备。
- GET 的 `params` 用 `tansParams` 拼进 URL；POST/PUT 做 1 秒窗口的重复提交判定（同 URL + 同 body），请求体超过 5M 时跳过判重。
- 每个请求创建 `CancelToken` 并存入 `cancelTokens`，供路由切换时统一取消。
- 响应拦截以 `res.data.code` 为准（缺省 200）：401 触发重登确认框；500 与 601 分别用 error/warning 提示；其它非 200 走 `ElNotification`；`blob`/`arraybuffer` 直接返回。网络错误文案在此统一汉化，`Route change: Request canceled` 静默返回 `null`。
- `download()` 以 `application/x-www-form-urlencoded` + blob 下载，用 `file-saver` 保存；若返回的其实是 JSON 错误体，则解析出错误码提示。

**SSE 通道独立于 axios**：axios 不支持 SSE，流式接口统一改用 `@microsoft/fetch-event-source`，手工带 Bearer token 并设置 `openWhenHidden: true`。共有四处：

| 通道 | 文件 | 代表端点 |
|---|---|---|
| 对话/写作/报告流式 | `api/app/chat/message/index.js` | `/app/message/send-stream`、`/app/writing/outline-stream`、`/app/writing/writing-stream`、`/app/report/report-stream` |
| Bot 流程试跑 | `api/kb/bot/flow.js` | `/kb/flow/testExecuteFlow` |
| 智能体调试 | `api/kb/agent/debug.js` | `/kb/agent/testChatMessages` |
| 工作流运行日志 | `api/app/chat/workflow/log.js` | `/app/log/runWorkflow` |

因此排查"页面卡住/无输出"类问题时，要先区分是 axios 普通请求还是 SSE 流——两者的超时、错误提示、取消机制完全不同。

## 视图、接口与状态分区

`src` 下的业务分区按功能而非按后端模块号划分：

| 视图目录 | 内容 | 对应接口目录 |
|---|---|---|
| `views/ai` | 模型市场、我的模型 | `api/ai` |
| `views/kb` | Bot、智能体、工具、MCP、技能、代码原生 | `api/kb` |
| `views/kmc` | 知识库、文档、分段、分类 | `api/kmc` |
| `views/kg` | 知识分类与知识文档 | `api/kg` |
| `views/ext` | 数据源、Schema、各类映射、结构化/非结构化任务、任务日志、抽取结果 | `api/ext` |
| `views/app` | 图谱探索（`graphExploration`）与对话 | `api/app` |
| `views/kac` | 应用中心：横向/纵向应用、我的应用、我的方案、插件 | `api/kac` |
| `views/dm` | 数据管理：数据源、测点、告警配置、专家建议 | `api/dm` |
| `views/system` | 系统管理、监控、工具 | `api/system` |
| `views/kd` | 运营看板：应用运营、Bot 运营、知识资产 | 无 |
| `views/flyflow` | 仅 `stores/`（流程画布状态模型），无页面 | 无 |

几处不对称值得注意：`api/da`（数据源）与 `api/retriever`（检索引用，被 `components/MarkdownView` 使用）没有同名视图，属于跨模块复用；`views/kd` 三个看板页面不引用任何 `@/api`、也没有任何请求调用，图表数据在组件内本地构造，是纯展示页；`views/flyflow` 只有 state 文件且未被其他源码引用，属于流程画布的遗留模型；`views/kg` 里只有知识分类/文档管理，**图谱可视化不在 `views/kg`**，而在 `views/app/graphExploration`。

状态层是单个 Pinia 实例：`store/system/` 下 `app`、`dict`、`permission`、`settings`、`tagsView`、`user` 六个模块，加上 `store/project/project.js`（当前项目上下文）。布局层 `src/layout` 提供 Sidebar、Navbar、TagsView、Settings、AppMain、InnerLink、IframeToggle，对应 `settings.js` 里的 `sideTheme`、`topNav`、`tagsView`、`fixedHeader`、`sidebarLogo`、`dynamicTitle` 开关。

## 可视化与富媒体选型

四个可视化库各管一段，不要混用：

| 库 | 使用位置 | 角色 |
|---|---|---|
| `@vue-flow/core` + `background` + `controls` | `views/kb/bot/build/index.vue`、`LoopWorkflowCanvas.vue` | Bot/工作流的**编排画布**：节点用 `Handle` 定义连接桩，连线用 `BezierEdge`，配套调试面板 |
| `@antv/g6` v5 | `views/ext/extractResults/index.vue`、`structuredResult.vue` | **抽取结果图谱**：`circle` 节点、`halo` 高亮、标签换行，`autoFit: 'view'` 自适应 |
| `vis-network` | `views/app/graphExploration/index.vue` | **知识图谱探索/编辑**：`barnesHut` 物理布局、hover 高亮邻接节点，支持补实体/补关系与发布 |
| `echarts` | `views/system/index.vue`、`monitor/cache/index.vue`、`views/kd` 三页 | 首页概览、缓存监控、运营看板的统计图 |

`@antv/x6` 及 8 个官方插件虽在依赖中，`src/utils/opBase.js` 与 `src/utils/graph.js` 也封装了 `Shape`/`DataUri`、`History`/`Export`/`Selection`，但当前 `src` 内没有任何视图引用这两个工具模块——X6 图编辑能力处于"已就绪未接线"状态。

`views/app/graphExploration/index.vue` 是复用最重的一页，有三个入口指向同一组件：

- 公共路由 `/app/graphExploration/2`，并且在免登录白名单里；
- 前端动态路由 `/kg/graph`，要求 `kg:graph:graph:list`；
- `ext` 的两个隐藏结果页 `ext/extractResults`、`ext/structuredResult` 也直接渲染该组件。

与之并存的 `views/ext/extractResults/*`（G6 版）是另一套抽取结果实现。看到"同一个功能有两个可视化版本"时，先确认入口路由指向的是哪一份。

文档预览走两条路：`@vue-office/{docx,excel,pdf}` 在页面内渲染 Office 文档；其它格式交给 kkFileView，通过 `/kkfileview/onlinePreview?url=<base64>` 打开同源弹窗。代码/JSON 编辑则混用 `monaco-editor`、`codemirror`（5 与 6 并存）、`ace-builds` 与 `SqlEditor` 组件。

## 已知不一致与边界

- **端口**：开发代理、`AGENTS.md`、Makefile 都写后端 `8090`，但 `vite.config.js` 的代理目标与后端 `application.yml` 实际都是 **8099**，以配置文件为准。
- **生产前缀**：`VITE_APP_BASE_API = '/prod-api/'` 需要网关或 Nginx 转发到后端；若要打成单体包，需改成 `//`（`.env.production` 中被注释的那行）。
- **开发端口 80**：Vite dev server 监听 80，非 root 用户需要改端口。
- **登录页构建**：`login/`、`ssoLogin/` 两个独立入口未纳入 `rollupOptions.input`，当前不参与构建。
- **流程画布**：编排用 `@vue-flow/core`，X6 工具模块未接线，二者不要混为一谈。
- **运营看板**：`views/kd` 三页无后端接口接入。

## 相关页面

- [系统架构总览](../architecture/overview.md)：前后端分离的整体拓扑与模块地图
- [后端安全与认证](../backend/security-auth.md)：token、SSO 与后端过滤器链的对应关系
- [Bot 构建平台](../bot/bot-platform.md)：编排画布背后的 Bot/工作流模型
- [知识图谱](../graph/knowledge-graph.md)：vis-network 画布读写的图谱数据
- [知识抽取流水线](../extraction/pipeline.md)：抽取结果页面对应的任务与发布状态
