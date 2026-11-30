---
type: 入口导航
title: 快速开始
description: qKnow 平台定位、核心能力与关键术语速查，并按环境搭建、架构理解、图谱改造、抽取排障、Bot 开发等目标给出通往 wiki 各专题页面的任务路由。
tags: [quickstart, navigation, glossary, overview, getting-started]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-8037e2358a2c4f9b2c722a11
    resource: repo://AGENTS.md
  - id: openwiki-source-5a7ea30c1300924196b1b418
    resource: repo://bin/DeepKE/predict.yaml
  - id: openwiki-source-cbc85499a85a6751ecbb1899
    resource: repo://bin/DeepKE/start.sh
  - id: openwiki-source-2355f81d7cf522f8dbdaabd4
    resource: repo://pom.xml
  - id: openwiki-source-7819d7ce988d50af8f5bf031
    resource: repo://qknow-module-kmc/pom.xml
  - id: openwiki-source-d67cbed236d16e1de9a91fa7
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/pom.xml
  - id: openwiki-source-3a4f656926e2368c20835067
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/service/sync/impl/KmcSyncServiceImpl.java
  - id: openwiki-source-d2fe118fbc621ee1f4640684
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/resources/application-kmc-dev.yml
  - id: openwiki-source-95430f00165edb2c60c57ad3
    resource: repo://qknow-server/src/main/resources/application.yml
  - id: openwiki-source-a557b2011c6e967c1e8d0d62
    resource: repo://qknow-ui/vite.config.js
  - id: openwiki-source-23775c3de52f3ab95a13cb8b
    resource: repo://README.md
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 快速开始

qKnow 是面向企业**知识智能化**与**行业 AI 应用**的开源 AI 智能体构建平台，把知识图谱、知识库 RAG、Bot 构建与开箱即用的 AI 应用封装为标准化模块，企业部署后即可直接使用，也适合开发者二次开发与场景扩展。本页是整套 wiki 的入口：先给定位与术语，再按"你想做什么"分流到具体页面。

## 平台定位与形态

- **定位**：企业知识中枢 + 智能问答平台 + 智能体开发平台三者合一的开源底座；典型产出是企业知识库问答助手、行业专家智能体、制度/标准/手册问答系统、可解释的图谱增强检索应用。
- **两条知识主线并行**：结构化一侧走"知识抽取 → 知识建模 → 图谱存储与查询"，非结构化一侧走"文档解析 → 切分 → 向量/全文索引 → RAG 召回"。平台的价值在于让 Bot 同时消费这两条链路。
- **形态**：开源版（本仓库）与专业版并存；许可证为 Apache-2.0 并附带 qKnow 附加条款——可以商用，但不得移除 logo、版权与归属信息，白标/OEM 需单独商业授权。
- **部署形态**：前后端完全分离，后端 `qknow-server`（Spring Boot 3 / JDK 17）与前端 `qknow-ui`（Vue 3 + Vite）需分别启动；官网推荐 Docker Compose（含 DeepKE、Neo4j、MySQL、Redis、Nginx）用于体验，手工部署用于生产。

## 术语表

| 术语 | 在本仓库中的落点 | 含义 |
| --- | --- | --- |
| 知识图谱 | `qknow-module-kg` + `qknow-framework/qknow-graph` | 实体-关系-事件构成的业务知识网络；支持动态实体与抽取实体两大类 |
| 双图引擎 | `graph.engine`（`neo4j` / `nebula`） | 同一套图谱业务接口有两个存储实现，按配置装配；Neo4j 为缺省 |
| 知识抽取（ext） | `qknow-module-ext` + `bin/DeepKE` | 从非结构化文档或结构化数据中抽取实体、关系、三元组，产出待发布的图谱数据 |
| 知识中心（kmc） | `qknow-module-kmc` | 知识库、知识文件、文件分段、分类与召回日志的管理域，RAG 的数据底座 |
| 知识库 / RAG | `kmc_knowledge_base` + Lucene + Weaviate | 检索增强生成：文档切分后写入全文索引与向量库，检索时做语义/全文/混合召回并可选 rerank |
| Bot / Agent | `qknow-module-kb` + 前端 `views/kb` | 可创建、调试、发布的智能体；通过工具（Tool）与知识库、图谱交互 |
| 编排中心 | 前端 `@vue-flow/core` 画布 | 拖拽编排 Workflow、Chatflow 与 Agent 的流程画布 |
| 资产中心 | 前端 `views/kac`、`views/kd` | 工具、插件、提示词、知识组件等可复用资产，以及应用/运营视图 |
| 应用中心 | `qknow-module-app` + 前端 `views/app` | 内置与自建应用（如图谱探索）的宿主，按插件方式接入新的智能应用 |

## 按目标导航

| 我想… | 去这里 |
| --- | --- |
| 把项目跑起来、配中间件、搞清楚端口与脚本 | [配置与部署](operations/config-deploy.md) |
| 先建立整体心智模型：有哪些模块、运行时如何拼装 | [架构总览](architecture/overview.md) |
| 新增一个业务模块或判断代码该落在哪一层 | [后端模块分层](backend/module-layering.md) |
| 搞清楚登录、令牌、权限点与接口放行规则 | [认证与鉴权](backend/security-auth.md) |
| 接入新的大模型 / embedding / rerank 提供方 | [模型网关与 Spring AI 接入](ai/model-gateway.md) |
| 改造知识库、切分、召回与 rerank 行为 | [知识中心与 RAG](knowledge/kmc-rag.md) |
| 排查文档抽取任务、DeepKE 调用与三元组落地 | [知识抽取流水线](extraction/pipeline.md) |
| 新增图存储实现或调整图 schema | [图存储双引擎](graph/dual-engine.md) |
| 理解知识文件、分类、发布状态与面向应用的图谱接口 | [知识图谱业务](graph/knowledge-graph.md) |
| 开发或调试 Bot、给 Agent 挂工具 | [Bot 与 Agent 编排](bot/bot-platform.md) |
| 改前端页面、路由、请求层或权限白名单 | [前端单页应用](frontend/spa.md) |
| 提交代码、写 commit/PR、跑测试 | [工程规范与协作流程](engineering/conventions.md) |

## 十分钟上手路径

1. **校验构建环境**：`make env-check` 会打印 JDK/Maven 版本，并把 `lib/` 下两个 aspose jar 装进本地 `~/.m2`——这两个 jar 不在公共仓库，缺失会直接让构建失败。
2. **准备连接配置**：`cp .env.example .env` 后填入 MySQL、Redis、Neo4j（以及可选的 Nebula）连接值。这些变量被 `application-dev.yml`、`application-neo4j-dev.yml`、`application-graph-dev.yml` 以 `${...}` 占位符消费，缺省会以空串连接失败。
3. **起后端**：`make dev` 先构建 `qknow-server` 依赖再 `spring-boot:run`，profile 默认 `dev`，端口 **8099**（`AGENTS.md`、`QUICKSTART.md` 里写的 8090 是过时值）。
4. **起前端**：`make ui-install` 后 `make ui-dev`，默认 http://localhost（80）；`/dev-api` 已被 Vite 代理到 `localhost:8099`。
5. **登录**：内置演示账号 `qKnow / qKnow123`。
6. **走一遍主链路**：知识中心建知识库 → 传文档（自动切分并写 Lucene/Weaviate）→ 召回测试看命中 → Bot 里挂 `SearchKnowledgeTool` → 编排画布串成应用。

也可以绕开 Makefile 直接用脚本：`deployment/start.sh` 会在加载 `.env`、校验 jar、检查重复实例与端口占用之后 `nohup` 启动，并把 PID 与 stdout 日志写到 `deployment/logs/`，就绪后按需连带启动前端。

## 仓库地图

| 目录 | 角色 |
| --- | --- |
| `qknow-framework/` | 公共能力：common/config/file/generator/mybatis/neo4j/graph/quartz/redis/security/websocket/ai/thirdparty |
| `qknow-module-ai` | AI 模型接入（模型 provider、embedding、rerank、向量库封装） |
| `qknow-module-app` | 知识应用宿主（含面向应用图谱探索的后端接口） |
| `qknow-module-dm` | 数据管理 |
| `qknow-module-ext` | 知识抽取任务、schema/关系配置、抽取结果 |
| `qknow-module-kb` | Bot / Agent / 工具 / MCP / 技能 |
| `qknow-module-kg` | 知识图谱业务：知识文件、分类、发布与图查询 |
| `qknow-module-kmc` | 知识中心：知识库、文档、分段、召回 |
| `qknow-module-system` | 系统管理：用户、角色、菜单、字典 |
| `qknow-server` | 启动入口 `QKnowApplication` 与全部 `application*.yml` |
| `qknow-ui/` | Vue 3 前端 |
| `sql/` | MySQL / Neo4j / Nebula / pdman 脚本 |
| `bin/DeepKE/` | 独立知识抽取服务（DeepKE-cnSchema）的启动包装 |

所有业务模块统一拆为 `-api`（对外接口与 DTO）与 `-biz`（实现）两个子模块，包名根路径 `tech.qiantong.qknow`。

## 关键约定速查

- **端口**：源码与脚本默认 8099；Docker 镜像内固定 8090。
- **单实例**：Lucene 索引目录（`lucene.indexPath`，默认 `indexDir`）带 `write.lock`，同一工作目录只能跑一个后端进程。
- **工作目录**：上传目录 `qknow.profile=${user.dir}/upload/` 与日志目录 `logs/` 都相对工作目录，必须在项目根启动。
- **向量只在高质量索引下存在**：知识库 `indexingTechnique` 不是 `high_quality` 时不会写 Weaviate，语义检索对它必然为空。
- **图谱实体类型四档**：`0` 动态实体、`1` 结构化抽取（task_id）、`2` 非结构化抽取（task_id）、`3` 图谱实体（graph_id），Neo4j 与 Nebula 两侧标签枚举同构。
- **有状态变更要同步脚本**：涉及 MySQL / Neo4j / Nebula / Weaviate 的结构或模型变更，需要同时更新 `sql/` 下的脚本。

## 相关页面

- [架构总览](architecture/overview.md) —— 模块划分、请求链路与运行时拓扑
- [配置与部署](operations/config-deploy.md) —— 配置加载顺序、启动脚本、Docker 与 DevContainer
