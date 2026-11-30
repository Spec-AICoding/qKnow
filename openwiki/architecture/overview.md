---
type: concept
title: 系统架构总览
description: qKnow 的运行时拓扑与模块地图——浏览器、Vue3 前端、Spring Boot 单体后端，以及 MySQL、Redis、Neo4j/Nebula、Weaviate 与 DeepKE 的协作边界。
tags: [architecture, spring-boot, vue3, middleware, modules]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-2355f81d7cf522f8dbdaabd4
    resource: repo://pom.xml
  - id: openwiki-source-0d79434d7257beab6cc6a9fe
    resource: repo://qknow-server/pom.xml
  - id: openwiki-source-ddc5bfd369cef5bd0efc72e6
    resource: repo://qknow-server/src/main/java/tech/qiantong/qknow/server/QKnowApplication.java
  - id: openwiki-source-5cddb920169efc160c954891
    resource: repo://qknow-server/src/main/resources/application-dev.yml
  - id: openwiki-source-95430f00165edb2c60c57ad3
    resource: repo://qknow-server/src/main/resources/application.yml
  - id: openwiki-source-a557b2011c6e967c1e8d0d62
    resource: repo://qknow-ui/vite.config.js
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 系统架构总览

qKnow 是一个前后端彻底分离、后端以单个 Spring Boot 进程聚合全部业务能力的知识智能化平台。理解它的捷径是同时看两张图：**部署拓扑**（进程和中间件怎么摆）与**模块地图**（代码怎么分）。

## 运行时拓扑

```
浏览器
  │
  ├─ qknow-ui（Vue3 + Vite；开发态 :80，/dev-api 反向代理）
  │        │
  │        ├─ /dev-api ─────────────▶ qknow-server（Spring Boot，默认 :8099）
  │        ├─ /flyflow-api ─────────▶ 外部工作流引擎（可选）
  │        └─ /kkfileview ──────────▶ kkFileView 预览服务（可选）
  │
  └─ qknow-server
           ├─ MySQL        业务元数据、权限、任务、文档记录（MyBatis-Plus / Druid）
           ├─ Redis        缓存与令牌等运行时状态（database=3）
           ├─ Neo4j        默认图数据库（graph.engine=neo4j）
           ├─ NebulaGraph  可选图数据库（graph.engine=nebula）
           ├─ Weaviate     向量库，承载知识库分段向量
           └─ DeepKE       独立的知识抽取模型服务（bin/DeepKE 启动）
```

后端并不内嵌前端资源：`qknow-ui` 开发时用 Vite 代理访问后端，生产时构建为静态文件由 Nginx 或等价网关托管。`/flyflow-api` 和 `/kkfileview` 都是可选外部依赖，未部署时不影响核心功能。

## 模块地图

根 `pom.xml` 聚合九个 Maven 模块：

| 分类 | 模块 | 角色 |
|---|---|---|
| 框架 | `qknow-framework`（含 13 个子模块） | 公共能力：common/config/security/mybatis/redis/neo4j/graph/quartz/file/websocket/ai/thirdparty/generator |
| 业务 | `qknow-module-system` | 用户、角色、菜单、字典、日志等平台底座 |
| 业务 | `qknow-module-kmc` | 知识中心：文档、分类、知识库、分段、召回日志 |
| 业务 | `qknow-module-kg` | 知识图谱：知识文档/分类、存储浏览与同步 |
| 业务 | `qknow-module-ext` | 知识抽取：模式映射、结构化/非结构化抽取任务 |
| 业务 | `qknow-module-app` | 面向应用的图谱查询与关系维护 |
| 业务 | `qknow-module-ai` | 模型市场与 API Key 管理 |
| 业务 | `qknow-module-kb` | Bot/Agent 构建：运行时、编排流、工具、MCP、Skills |
| 业务 | `qknow-module-dm` | 数据管理：数据源、测点、告警与专家建议 |
| 启动 | `qknow-server` | 唯一启动入口，聚合全部 biz 模块 |

依赖方向是单向的：业务模块依赖 framework 组件，framework 不反向依赖业务；`qknow-server` 只做聚合与打包，不承载业务逻辑。这种结构使得 framework 的图存储、AI、安全等能力可以被任意业务模块复用。

## 后端聚合与启动

`QKnowApplication` 是整个仓库唯一的 `main` 入口，它用三个注解完成聚合：

- `@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)`：把数据源装配交给项目自己的动态数据源体系，而不是 Spring Boot 默认单数据源；
- `@ComponentScan(basePackages = "tech.qiantong")`：扫描 framework 与所有业务模块的 Bean；
- `@EnableFileStorage`：启用文件存储抽象，供文档/附件能力复用。

打包时 `maven-shade-plugin` 把所有 `tech.qiantong:*` 依赖打进同一个 jar，再由 `spring-boot-maven-plugin` repackage，因此部署侧只需要一个 `qknow-server.jar`。

## 配置装载链

`application.yml` 用 `spring.config.import` 把配置拆成"根配置 + 模块配置"两层：

1. 项目根 `.env`（以及兼容 IDE 以 `qknow-server` 为工作目录的 `../.env`）——提供 MySQL、Redis、Neo4j、Nebula 的连接值与图引擎开关；
2. `application-${profile}.yml`——主数据源、Redis、Druid、Swagger 等；
3. 各模块的 `application-file/ai/system/ext/neo4j/graph/kmc/thirdparty-${profile}.yml`——模块私有配置。

因此切换环境通常只改 profile 或 `.env`，不需要改模块代码。默认激活 `dev`，默认端口为 **8099**（不是旧文档里常写的 8090）。

## 中间件职责边界

- **MySQL**：所有"平台事实"——用户权限、知识文档元数据、抽取任务、Bot 配置、模型记录。业务代码通过 MyBatis-Plus 访问，逻辑删除字段统一为 `delFlag`。
- **Redis**：缓存、令牌与运行时状态，默认 `database=3`，主机由 `SPRING_DATA_REDIS_HOST` 注入。
- **Neo4j**：默认图存储，承载实体、关系与图谱查询；Spring Data Neo4j 提供映射与动态查询。
- **NebulaGraph**：可选图存储，通过 `graph.engine=nebula` 切换；当开关为 nebula 时，Neo4j 自动配置会被动态排除，避免两套驱动同时装配。
- **Weaviate**：知识库分段的向量存储，按知识库/文档/分段元数据过滤检索。
- **DeepKE**：独立的 Python 抽取服务，由 `bin/DeepKE` 下的脚本启动，后端通过配置的地址调用。

## 一次请求怎么走

以"打开图谱探索页"为例：

1. 浏览器加载 `qknow-ui` 静态资源，路由守卫校验令牌并拉取用户信息、生成动态路由；
2. 页面通过 `/dev-api` 调用 `qknow-server` 的图谱接口；
3. `qknow-module-app` 的 `AppGraphService` 按当前引擎选择 Neo4j 或 Nebula 实现，读取顶点/边投影；
4. 后端把结果转换为前端契约（节点/关系 Map），返回给 vis-network 或 AntV 渲染。

以"知识库问答"为例：`kmc` 负责文档分段与同步，`qknow-framework/qknow-ai` 负责嵌入与 Weaviate 检索，`kb` 的 Bot 运行时把召回片段注入对话模型并流式返回。

## 架构约束

- **单进程单体**：所有业务模块运行在同一 JVM，模块间通过接口与 Spring 容器协作，不做 RPC 拆分。
- **前端独立**：`qknow-ui` 有独立构建与路由体系，后端只提供 JSON API。
- **引擎可切换**：图存储是"实现选择"而非环境差异，同一份业务代码在 Neo4j 与 Nebula 下都应工作。
- **配置外置**：连接串、密码、引擎开关一律通过 `.env` 或环境变量注入，配置文件中只保留占位符。
