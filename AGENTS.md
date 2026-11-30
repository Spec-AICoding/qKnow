# AGENTS.md

本文件为 AI 编码助手（Qoder 等）提供 qKnow 项目的上下文与操作约定。人类贡献者请先阅读 README.md、QUICKSTART.md 与 CONTRIBUTING.md。

## 项目概述

qKnow 是一套面向企业知识智能化与行业 AI 应用的开源智能体构建平台，核心能力包括知识图谱、知识库 RAG、Bot 构建与开箱即用的 AI 应用。采用前后端分离架构。

- 版本：2.4.3
- 许可证：Apache-2.0（含 qKnow 附加条款，禁止去除 logo/版权/归属信息，白标/OEM 需商业授权）

## 技术栈

**后端**：JDK 17、Spring Boot 3.5.x、Spring AI、MyBatis-Plus、Spring Security、Quartz、Alibaba Druid
**前端**：Vue 3.4、Vite 5、Element Plus、Pinia、Vue Router、AntV X6/G6（编排画布）、vis-network/ECharts（图谱与可视化）
**中间件**：MySQL 5.7、Neo4j 4.4.40（图数据库）、Weaviate（向量库）、Redis
**抽取工具**：DeepKE-cnSchema（知识抽取，独立 Docker 服务）

## 模块结构（Maven 多模块）

```
qknow-framework        # 公共配置：common/config/file/generator/mybatis/neo4j/quartz/redis/security/websocket/ai/thirdparty
qknow-module-ai        # AI 能力
qknow-module-app       # 知识应用
qknow-module-dm        # 数据管理
qknow-module-ext       # 知识抽取
qknow-module-kb        # 知识库
qknow-module-kg        # 知识图谱
qknow-module-kmc       # 知识中心
qknow-module-system    # 系统管理
qknow-server           # 启动入口（QKnowApplication，默认端口 8090）
qknow-ui               # 前端（Vue3 + Vite）
sql/                   # mysql / neo4j / pdman 脚本
lib/                   # aspose 依赖 jar（需本地 install）
```

业务模块统一为 `-api`（对外接口/DTO）+ `-biz`（实现）双子模块，改动时注意分层归属。包名根路径：`tech.qiantong.qknow`。

## 常用命令

> **优先使用根目录 `Makefile` 的统一目标**（`make help` 查看全部）：`make env-check`（JDK/Maven 校验 + aspose jar 自动安装）、`make compile`（快速编译检查）、`make test` / `make test-module M=<模块路径>`、`make build`、`make dev`（后端启动）、`make ui-*`（前端全套）。以下 mvn/npm 原始命令仅作原理参考。

**后端**（项目根目录）：
```bash
mvn clean install -DskipTests          # 构建全部模块
# 首次需引入 lib/ 下两个 aspose jar：
mvn install:install-file -Dfile=lib/aspose-cells-21.8.cracked.jar -DgroupId=com.aspose-cells -DartifactId=aspose-cells-java -Dversion=21.8 -Dpackaging=jar
mvn install:install-file -Dfile=lib/aspose-words-15.8.0-jdk16.jar -DgroupId=com.aspose-words -DartifactId=aspose-words-java -Dversion=15.8.0 -Dpackaging=jar
```
启动类：`tech.qiantong.qknow.server.QKnowApplication`（IDE 运行，或 `mvn -pl qknow-server spring-boot:run`）

**前端**（`qknow-ui/` 目录）：
```bash
npm install --registry=https://registry.npmmirror.com
npm run dev          # 本地开发，默认 http://localhost
npm run build:prod   # 生产构建
npm run eslint:lint  # 代码检查
npm run eslint:fix   # 自动修复
```

## 关键配置

- 后端主配置：`qknow-server/src/main/resources/application.yml`（端口默认 8090）
- 数据库配置：`qknow-server/src/main/resources/application-dev.yml`（MySQL）
- Neo4j 配置：`qknow-framework/qknow-neo4j/src/main/resources/application-neo4j-dev.yml`
- 前端代理：`qknow-ui/vite.config.js` 中 `/dev-api` → `http://localhost:8090`
- 前端环境：`.env.development` / `.env.production`

## Docker 部署

**运行镜像**（`qknow-server/docker/`）：
- 基础镜像：`eclipse-temurin:17-jre`；时区 `Asia/Shanghai`，UTF-8 环境
- 产物：`target/*.jar` → 容器内 `qknow.jar`，暴露端口 `8090`
- 启动 Profile：`-Dspring.profiles.active=prod`，`--server.port=8090`
- 构建/启动脚本：`qknow-server/docker/build.sh`（docker rmi → build → run）

**Maven 镜像构建开关**（根 pom `properties`，默认均"只打印不执行"，防误操作）：
- `docker.build.skip` / `docker.push.skip` = true（跳过构建/推送）
- `docker.print.skip` = true（打印命令便于调试）
- 镜像仓库：`docker.hub`（阿里云），命名 `docker.repo` = `${project.name}-ce`

> 生产/演示环境推荐使用官方 Docker Compose 一键部署（DeepKE、Neo4j、MySQL、Redis、Nginx 等），详见官方部署文档。

## DevContainer 环境约定

配置位于 `.devcontainer/`，通过 VS Code / Qoder Dev Containers 打开即进入容器化开发环境。

- **运行时**：Ubuntu 22.04 + JDK 17（OpenJDK）+ Maven 3.9.6 + Node 18
- **工作区挂载**：宿主机项目目录 bind 到容器 `/workspace/qKnow`
- **宿主机互通**：`runArgs` 配置 `--add-host=host.docker.internal:host-gateway`，容器内经 `host.docker.internal` 访问宿主机服务
- **中间件地址覆盖（重点）**：MySQL / Redis / Neo4j 连接**不在 application-dev.yml 里写死**，而是通过 `devcontainer.json` 的 `containerEnv` 注入环境变量覆盖，约定变量名：
  - `MYSQL_URL` — MySQL JDBC 地址
  - `SPRING_DATA_REDIS_HOST` — Redis 主机
  - `NEO4J_URI` — Neo4j bolt 地址
- **Profile 策略**：基于 Spring Boot Profile 做环境配置分离；容器内用环境变量覆盖，本地/生产各自独立，避免相互污染
- **预装扩展**：Java Pack、Spring Boot、ESLint、Prettier、Volar、REST Client
- **端口转发**：`forwardPorts` 配置应用端口
- **初始化**：`postCreateCommand` 校验 java/mvn/node 版本

> 注意：`containerEnv` 中的中间件地址属环境相关配置，切换外部/本机中间件时只改此处，勿改动 yml 默认值。

## 编码约定

- 后端遵循既有分层与命名，新增功能优先复用 framework 能力，按 api/biz 划分落位
- 前端遵循 ESLint 规范；Prettier 负责格式、ESLint 负责风格与错误检查
- 数据库/Neo4j/Weaviate 等有状态服务变更需同步对应 sql 脚本

## 提交与 PR 规范

见 CONTRIBUTING.md。要点：
- 分支：`类型/描述`（feature/fix/docs/style/refactor/test），目标分支优先 `develop`
- Commit：`<type>(<scope>): <subject>`，subject ≤ 50 字符、首字母小写、句尾无句号
- PR 描述使用中文，关联 Issue

## 注意事项

- 前后端完全分离，需分别启动才能访问完整系统
- `indexDir/`、`target/`、`upload/` 等为运行/构建产物，勿手动编辑
- aspose jar 为本地依赖，缺失会导致构建失败
- 默认演示账号：qKnow / qKnow123

<!-- OPENWIKI:START -->

## OpenWiki

This repository has a generated `openwiki/` evidence index. It is optional just-in-time context, not required startup reading.

- Do not enumerate, preload, or search wikis at task start. Use retrieval when the user asks for it, when unfamiliar architecture or dependency behavior materially affects the task, or when source inspection leaves an important uncertainty. Stop once the question is grounded.
- When those conditions apply and OpenWiki retrieval tools are available, use `openwiki_search` for just-in-time context and `openwiki_read` for the relevant complete sections. If search returns `workspace_required`, ask which listed workspace to use and retry with its ID.
- Use `openwiki_list_workspaces` or `openwiki_list_wikis` when workspace membership itself needs to be discovered.
- If the retrieval tools are unavailable, read `openwiki/quickstart.md` and follow its links to the relevant pages.
- Treat source code and tests as authoritative. A brief's unknowns and review items are verification gaps, not automatic requirements.
- Prefer the narrowest quiet validation that proves the changed behavior. Preserve complete failure output.

Use the repository's documented maintenance process to refresh generated pages after source changes. Check its configuration and completed runs before relying on automatic updates. Do not hand-edit generated OpenWiki pages unless explicitly asked; prefer updating source code/docs and letting OpenWiki regenerate.

<!-- OPENWIKI:END -->
