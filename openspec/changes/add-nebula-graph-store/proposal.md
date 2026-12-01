## Why

qKnow 目前只有 Neo4j 一种图存储，且耦合已经渗到业务层：业务 Service 直接拼接 Cypher 片段、直接消费 Neo4j 内部节点/关系 id、直接强转 `org.neo4j.driver.Value`。这使得更换或并存一种图数据库成为高风险改造。

引入 NebulaGraph V3.8.0 作为可选存储的价值在于：为对图规模、分布式部署、国产化适配有要求的场景提供第二条路径，同时把「图存储」这一层显式抽象出来，让后续再接入第三种引擎时有可复用的落点。

本次只做「可选引擎 + 配置切换」，不做数据迁移与双写，默认行为保持 Neo4j 完全不变。

## What Changes

- 新增 `qknow-framework/qknow-graph` 框架模块：引擎无关的 `GraphStore` 契约、Neo4j 委托适配器、Nebula 实现（连接、VID 派生、属性映射、nGQL 生成）。
- 新增配置开关 `graph.engine`（取值 `neo4j` / `nebula`，缺省即 `neo4j`），落位 `application-graph-{profile}.yml`；连接信息全部走根目录 `.env` 的 `${NEBULA_*}` 占位符。
- 新增两套并列业务实现：`ExtNebulaServiceImpl`、`AppGraphNebulaServiceImpl`，与原 Neo4j 实现通过 `@ConditionalOnProperty` 互斥装配，业务调用方按接口注入、无需感知引擎。
- 新增 `sql/nebula/` 人工执行的 Schema 脚本（Space / Tag / Edge / 索引）与维护说明；程序**不执行任何 DDL**。
- 老文件仅做 10 处小改（详见 design.md 的「老文件改动清单」），其中 8 处为 1~6 行，最大一处为 2 行的字段类型替换。
- **BREAKING（仅 Nebula 模式）**：单条关系删除（`deleteRelationshipById` / `deleteRelationshipsByIds`）不支持，实现为 no-op + WARN 日志，返回成功以保持前端流程可用。
- **BREAKING（仅 Nebula 模式）**：`name` 模糊查询由索引化 `CONTAINS` 降级为受限全扫描，超过阈值时截断。

## Capabilities

### New Capabilities

- `graph-store-switching`: 通过 `graph.engine` 在 Neo4j 与 Nebula 之间单引擎切换的装配契约——默认值、互斥装配、连接配置来源、未知引擎取值与「枚举标签 vs 已建 Tag」不一致时的启动自检行为。
- `graph-data-contract`: 引擎无关的数据契约——实体/关系标识（63 位整数 ID）、动态属性读写与返回结构、批量写入幂等语义、删除语义，以及两引擎间被显式允许的能力差异。
- `nebula-graph-schema`: Nebula 侧物理 Schema 契约——Space/Tag/Edge 命名与列分区、提升列清单与 `props_json` 的边界、索引清单与人工重建流程、程序不得执行 DDL 的约束。

### Modified Capabilities

无。`openspec/specs/` 当前为空，本次为首次建立规格。

## Impact

- **受影响模块**：`qknow-framework/qknow-graph`（新增）、`qknow-framework/qknow-neo4j`（2 处小改）、`qknow-module-ext`、`qknow-module-app`、`qknow-server`。
- **受影响配置**：`qknow-server/src/main/resources/application.yml`（新增一行 `config.import`）、新增 `application-graph-{dev,prod}.yml`、`.env` / `.env.example`（`QKNOW_GRAPH_ENGINE`、`NEBULA_*`）。
- **受影响依赖**：新增 `com.vesoft:client:3.8.4`（需排除 fastjson 等传递依赖以免与 Spring Boot 3.5 冲突）。
- **数据库变更**：Neo4j 无变更；Nebula 需人工执行 `sql/nebula/` 脚本建 Space/Tag/Edge/索引。
- **不影响**：前端代码、接口路径与请求/响应字段名、Neo4j 模式下的任何现有行为、存量 Neo4j 数据。
- **非目标**：数据迁移、双写、两引擎功能完全对齐、变长路径（`[*0..5]`）查询、自动建表建索引。
