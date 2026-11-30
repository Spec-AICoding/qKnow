---
type: architecture
title: 双图引擎适配层
description: qknow-graph 如何用 GraphStore 契约隔离 Neo4j 与 NebulaGraph：graph.engine 开关与条件装配、VID/rank 的确定性派生、props_json 动态属性、索引就绪守卫，以及两套实现的语义差异。
tags: [graph-store, neo4j, nebula, spi, conditional-assembly, schema]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-1e0f87cdbd9071f072b97872
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/api/GraphId.java
  - id: openwiki-source-af635dd84aa7840f284d2d77
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/api/GraphStore.java
  - id: openwiki-source-d99c0f02425cdd3a7dfe9e9e
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/config/GraphEngineEnvironmentPostProcessor.java
  - id: openwiki-source-17e3679c63b111dc96ab8055
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/config/GraphProperties.java
  - id: openwiki-source-f5192872cfbb7a3dc646a7d9
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/config/GraphStoreAutoConfig.java
  - id: openwiki-source-636e668b19774553a158c5cd
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/nebula/NebulaGraphStore.java
  - id: openwiki-source-524104a717f449f12cf1ed72
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/nebula/NebulaIndexGuard.java
  - id: openwiki-source-e8417e7c344d095178c8b24a
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/nebula/NebulaMapper.java
  - id: openwiki-source-1a894aff9e7ac3a79d6cbe9a
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/nebula/NebulaNqlBuilder.java
  - id: openwiki-source-6b2d64bedcd41e39de5bfdee
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/nebula/NebulaProperties.java
  - id: openwiki-source-f4268272d136611975291411
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/nebula/NebulaSchema.java
  - id: openwiki-source-566b53cc6808fc8141c66c62
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/nebula/NebulaSessionFactory.java
  - id: openwiki-source-3fa943c865ba3b179090a135
    resource: repo://qknow-framework/qknow-graph/src/main/resources/application-graph-dev.yml
  - id: openwiki-source-cb2fbc0989bc91c4cb9e17c6
    resource: repo://qknow-framework/qknow-graph/src/main/resources/META-INF/spring.factories
  - id: openwiki-source-c0e9f27106831f1ab6b5e255
    resource: repo://qknow-framework/qknow-graph/src/test/java/tech/qiantong/qknow/graph/api/GraphStoreContractTest.java
  - id: openwiki-source-afaabd5a66cce87e2fc28690
    resource: repo://qknow-framework/qknow-graph/src/test/java/tech/qiantong/qknow/graph/nebula/NebulaGraphStoreContractTest.java
  - id: openwiki-source-bbf9e77fa8d6e5617e4f87b2
    resource: repo://qknow-framework/qknow-graph/src/test/java/tech/qiantong/qknow/graph/neo4j/Neo4jGraphStoreContractTest.java
  - id: openwiki-source-0be34b6dc44d95372de7b79a
    resource: repo://qknow-module-app/qknow-module-app-biz/src/main/java/tech/qiantong/qknow/module/app/service/appGraph/impl/AppGraphNebulaServiceImpl.java
  - id: openwiki-source-a3bddcd93002ce39fc80a592
    resource: repo://qknow-module-app/qknow-module-app-biz/src/main/java/tech/qiantong/qknow/module/app/service/appGraph/impl/AppGraphServiceImpl.java
  - id: openwiki-source-fc29f8f0c613f30aeeebc11d
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/neo4j/service/impl/ExtNebulaServiceImpl.java
  - id: openwiki-source-0cb7e2abcebb8518be77b725
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/neo4j/service/impl/ExtNeo4jServiceImpl.java
  - id: openwiki-source-ddc5bfd369cef5bd0efc72e6
    resource: repo://qknow-server/src/main/java/tech/qiantong/qknow/server/QKnowApplication.java
  - id: openwiki-source-95430f00165edb2c60c57ad3
    resource: repo://qknow-server/src/main/resources/application.yml
  - id: openwiki-source-bece11584011b0bd5a9285df
    resource: repo://sql/nebula/02_tag_edge.ngql
  - id: openwiki-source-e5b33da62113365ac2db3a95
    resource: repo://sql/nebula/README.md
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 双图引擎适配层

qKnow 的图数据访问被收敛到 `qknow-graph` 这一个框架模块里的 `GraphStore` 接口。业务代码只依赖接口，不接触 `org.neo4j.driver.*` 或 `com.vesoft.*`；换图数据库时改的是一个配置项 `graph.engine`，而不是调用点。本页讲这个适配层内部怎么成立、切换时要注意什么，以及两套实现不能互相假装一致的地方。

## 契约与接入面

`GraphStore` 把图操作分成六组：写入（`saveAll` / `mergeCreateNode` / `mergeRelationship*`）、读取（`findById` / `findAll` / `find` / `findPage` / `count`）、统计（`countByLabel` / `countTriplets` / `countDistinctRelationTypes`）、前端投影（`nodeListMap` / `relListMap`）、更新（`updateAttributes` / `deleteNodeAttributeById`）、删除（`deleteNodeById(s)` / `deleteNodeByAttributes` / `deleteRelationshipById(s)`）。契约明确三条纪律：返回值只允许 JDK 与项目自有类型；标签入参可能是 Neo4j 风格的 `"DynamicEntity:ExtUnStruck"` 标签串，实现要按登记表解析并拒绝未登记名称；前端 JSON 结构由 `Convert` 统一组装，不在存储层分叉。

实际注入 `GraphStore` 的地方集中在三处：

- `qknow-module-app` 的 `AppGraphService` 双实现（`AppGraphServiceImpl` / `AppGraphNebulaServiceImpl`），对应图谱探索页面的读写；
- `qknow-module-ext` 的抽取结果读写双实现（`ExtNeo4jServiceImpl` / `ExtNebulaServiceImpl`）；
- `ExtStructTaskServiceImpl`，结构化抽取建图时直接调用 `GraphStore`。

一个容易误解的点：`qknow-module-kg` **不是**图数据模块。它只有知识分类与知识文档的 MySQL 管理（Controller/Service/Mapper + 发布状态），既不引用 `GraphStore`，也不引用 `DynamicRepository`。找图谱读写逻辑时不要去 kg 模块翻。

## 开关与装配

引擎是"实现选择"，与环境无关，因此没有复用 Spring Profile，而是独立开关：

```yaml
graph:
  engine: ${QKNOW_GRAPH_ENGINE:neo4j}
```

`GraphProperties` 把合法值固定为 `neo4j` / `nebula`，默认 `neo4j`，并提供忽略大小写与首尾空白的 `isNebula()`。配置文件位于 `qknow-graph` 的 classpath 根，由 `qknow-server` 的 `spring.config.import` 列表按 profile 引入（`application-graph-${spring.profiles.active}.yml`），所以改引擎只需改环境变量或该 yml。

装配分三层，缺一不可：

1. **环境准备阶段**：`GraphEngineEnvironmentPostProcessor` 由 `META-INF/spring.factories` 注册为 `EnvironmentPostProcessor`，取 `Ordered.LOWEST_PRECEDENCE` 以保证在 `application-graph-*.yml` 与 `.env` 都加载完之后执行。当 `graph.engine=nebula` 时，它把 `Neo4jAutoConfiguration`、`Neo4jDataAutoConfiguration`、`Neo4jRepositoriesAutoConfiguration` 追加到 `spring.autoconfigure.exclude`；非法取值（含显式空值）在此阶段直接抛 `IllegalStateException`。选这个时机是因为静态排除会破坏现有 Neo4j 模式，而留到 Bean 装配阶段报错会退化成"缺少 AppGraphService 类型的 Bean"，看不到实际取值。
2. **Bean 装配阶段**：`GraphStoreAutoConfig` 用 `@ConditionalOnProperty` 让两套实现互斥——Neo4j 实现带 `matchIfMissing = true`，未配置开关时沿用既有行为；Nebula 的 `NebulaSessionFactory`（`destroyMethod = "close"`）与 `NebulaGraphStore` 只在 `nebula` 时创建。最后暴露一个 `GraphStore` Bean，按 `graph.engine` 从 `ObjectProvider` 取对应实现；取值非法或对应实现缺失都抛 `IllegalStateException`，错误信息带实际值与合法清单，**不会静默回退**。
3. **扫描生效**：`GraphStoreAutoConfig` 不是 spring.factories 里的自动配置类，而是靠 `QKnowApplication` 的 `@ComponentScan(basePackages = {"tech.qiantong"})` 扫到。若把该模块挪出 `tech.qiantong` 包，装配会失效。

Nebula 侧的连接参数全部来自 `NEBULA_*` 环境变量（`hosts` / `user` / `password` / `space` 必填，`pool-max-size`、`timeout-ms`、`batch-size`、`query-limit`、`index-wait-ms` 有默认值）。校验由 `NebulaProperties.validate()` 显式触发而非常规 Bean Validation，目的很直接：`graph.engine=neo4j` 时不应因为缺少 Nebula 变量而起不来。`NebulaSessionFactory` 构造时先校验参数，再初始化 `SessionPool`，随后执行 `RETURN 1 AS ok` 探活——任何一步失败都抛 `GraphStoreException`，宁可启动失败也不带着不可用的图存储上线。

## 标识契约：VID 与 rank

Neo4j 的节点 id 是数据库分配的 `Long`，前端与 `@PathVariable Long id` 都依赖它。Nebula 的顶点标识（VID）由用户提供，如果用随机值，重复写入就会产生重复顶点。适配层的解法是**确定性派生**：`GraphId.vid()` 对业务键做 SHA-256，取前 8 字节再掩掉符号位，得到 `[0, 2^63)` 的非负 `Long`。好处一次拿三个：与 Neo4j 的 `Long` 契约一致（前端不用改）、重复写入自然收敛（替代 Nebula 缺失的跨语句事务）、跨进程可复现。

业务键按实体来源分三型：

| 来源 | 业务键 |
|---|---|
| 非结构化抽取 | `name|task_id|doc_id|paragraph_index|entity_type` |
| 结构化抽取 | `table_name|primary_key_data|task_id` |
| 手工新增 | `manual:<uuid>`（无业务键时的兜底） |

`NebulaMapper.businessKey()` 从属性集推断用哪一型：同时有 `task_id` 与 `table_name` 走结构化；有 `task_id`、`doc_id`、`entity_type`、`name` 走非结构化；都没有则 `requireBusinessKey` 回退到 `manual:<uuid>`。

关系没有这么幸运。Nebula 的边由 `(src, dst, rank, edge_type)` 唯一确定，而 Edge 类型是 DDL、不能由运行时字符串决定。所以全库只有一种 Edge 类型 `RELATED`，业务关系名写进 `rel_type` 属性；`rank` 用关系名做 SHA-256 取高 31 位（`NebulaSchema.edgeRankOf`）。这样同一对端点上不同类型的关系落到不同 rank、互不覆盖，同类型关系稳定复现、重复写入幂等。`GraphId.edgeId()` 只是给 vis.js 渲染用的展示 id，**不承担删除定位职责**——这是它与 VID 的关键区别。

## 写入模型

Nebula 的 `INSERT VERTEX` 对同一 Tag 是整行覆盖，因此适配层把"写什么"和"写到哪里"分开：

- `NebulaMapper.partition()` 按 `NebulaSchema.ownerTagOf()` 决定每个属性的归属：公共属性（`name`、`release_status`、`graph_id`）落 `DynamicEntity`；业务属性落业务 Tag（如 `ExtUnStruck` 的 `task_id`、`doc_id`、`paragraph_index`）；登记表之外的属性全部序列化进 `props_json`。每个 Tag 都写 `props_json`（哪怕是 `{}`），因为它同时是"顶点挂载了该 Tag"的判定依据（`v.<Tag>.props_json IS NOT NULL`）。
- `writeVertices()` 把待写顶点按「Tag + 列集合」分组，同组内按 `batchSize` 分批，一批一条 `INSERT VERTEX`。分组而不是逐点写入，是为了让同构行共享一条语句，降低 RPC 次数。
- 写边只有一条路径：`INSERT EDGE RELATED(src, dst, rank)` 带 `rel_type` 与 `props_json`；`mergeRelationship` 与 `mergeRelationshipByIds` 的区别只在于端点标识是"从属性派生"还是"直接给定"。

`saveAll` 在 Nebula 侧还有一处副作用：如果实体没有 id，`planFromEntity` 会派生 VID 并**写回实体**（`entity.setId(vid)`），保证同一批数据后续建关系时能引用到正确标识。

## 读取模型与 Nebula 的语法约束

Nebula 实现里几乎所有非常规写法都来自实测的引擎限制，类注释已逐条记录：

- **不用带 Tag 约束的 MATCH**。`MATCH (v:<Tag>) WHERE v.<Tag>.<col> == x` 在该 Tag 没有索引时直接报 `IndexNotFound`，而无限定的 `MATCH (v) WHERE v.<Tag>.<col> == x` 恒定可用。因此查询一律用后者（`NebulaNqlBuilder.qualified`）。
- **分页两段式**。`ORDER BY` 只接受投影列名，`MATCH` 又不支持 `SKIP`：先 `RETURN id(v) AS vid ORDER BY vid ASC LIMIT offset+size` 取窗口，再按 vid 批量取实体，最后在应用层截取（`slice`）。条件能全部下推时用这条精确路径；存在无法下推的属性时退化为"全量拉取 + 应用层 residual 过滤"，此时 `total` 也是过滤后的数量。
- **`UPDATE VERTEX` 一条语句只能更新一个 Tag**，多 Tag 更新按 Tag 拆语句；未提升属性另走 `mergeResidualJson` 合并进 `props_json`。
- **`findAll` 有硬上限**。`selectVertices(queryLimit)` 最多返回 `query-limit` 行，达到上限就 `WARN` 提示"已截断，建议缩小查询范围"。契约注释也写明 `findAll` 只供 Neo4j 兼容路径与统计使用——在 Nebula 上把它当成"遍历全图"会静默丢数据。
- **失败重试**。单条语句失败重试 2 次、退避 200ms 递增；仍失败则抛 `GraphStoreException` 并携带语句摘要。

前端投影是两套实现必须完全一致的地方。`nodeListMap` 输出的 key 是 `id` 加 `dynamic_properties_` 前缀的属性名（`NebulaMapper.DYNAMIC_PROPERTY_PREFIX`），刻意对齐 Neo4j `node.asMap()` 的形状；`relListMap` 固定输出 `startId` / `endId` / `startName` / `endName` / `id` / `relationType`。Nebula 侧把 `props_json` 展开成同样的前缀键，前端因此感知不到底层是哪个引擎。

## 删除与降级

Nebula 没有全局边 id，所以 `deleteRelationshipById` / `deleteRelationshipsByIds` 在 Nebula 实现里是 **no-op + WARN**，并返回成功语义。契约层对此有明确注释，不是遗漏。要删关系只能删端点（`deleteNodeById` 连带边）或按属性条件删顶点（`deleteNodeByAttributes`）。这也是为什么 `AppGraphNebulaServiceImpl` 的删除三元组方法直接忽略 `relationshipIds`，只做幂等边写入——在 Nebula 上"删了再写"与"直接写"等价。

顶点删除在两边都按"先查 id 再批量删"实现：Neo4j 侧 `deleteNodeByAttributes` 先 `find` 出 id 列表再 `deleteNodeByIds`；Nebula 侧按属性解析 VID 后 `DELETE VERTEX`。

## Schema 与索引：人工 DDL + 启动自检

Nebula 的 Tag/Edge/索引是 DDL，程序**不执行建表**。`NebulaSchema` 与 `sql/nebula/02_tag_edge.ngql`、`03_index.ngql` 同源，是"代码常量 ↔ DDL 脚本"的共享契约，四类信息写死在这里：Tag 与提升列清单、属性别名（`paragraphIndex` → `paragraph_index`）、列到索引名的映射、数值列集合（int64，过滤时字符串标量会转 `Long`，避免"写入 int64、过滤传字符串"恒不命中）。

启动时 `NebulaGraphStore` 构造函数调用 `verifySchema()`，做三件事：

1. `Neo4jLabelEnum` 的取值与 `NebulaSchema.tags()` 必须一一对应，否则抛错并提示同步 `02_tag_edge.ngql`；
2. 对 Space 执行 `SHOW TAGS`，四个 Tag 缺任何一个都抛错——"系统不会自动建表"；
3. 遍历登记了索引的列，`SHOW TAG INDEX STATUS` 不是 `FINISHED` 只记 `WARN`，不阻断启动。理由写在代码注释里：查询并不依赖索引（无限定谓词恒定可用），索引只影响性能。

真正需要索引的路径由 `NebulaIndexGuard.ensureReady()` 把关：在 `index-wait-ms` 内以 1 秒间隔轮询，超时抛 `GraphStoreException`。这条设计针对的是 Nebula 索引重建的异步性——`REBUILD` 后状态会经历 `QUEUE / RUNNING / FINISHED`，索引未就绪时查询可能返回空结果，**不允许把"索引没建好"伪装成"没有数据"**。

运维侧的顺序因此是硬性的：`01_space.ngql` 建 Space（等约两个心跳周期）→ `02_tag_edge.ngql` 建 Tag/Edge → `03_index.ngql` 建索引 → `REBUILD` → 等 `SHOW TAG INDEX STATUS` 全部 `FINISHED` → 才把 `graph.engine` 切到 `nebula`。

## 两套实现的行为差异

| 维度 | Neo4j 实现 | Nebula 实现 |
|---|---|---|
| 定位 | 纯委托 `DynamicRepository`，逐字段映射，保证行为与改造前一致 | 另起 `NebulaNqlBuilder` + `NebulaMapper`，自行构造 nGQL |
| 顶点标识 | 数据库分配 | `SHA-256(业务键)` 高 63 位 |
| 关系类型 | 每种业务关系一个 type | 单一 `RELATED` + `rel_type` 属性 + 派生 rank |
| 单条关系删除 | 支持 | no-op + WARN |
| `findAll` | 无上限 | `query-limit` 硬上限 + WARN |
| 分页 | 包装器 `page(pageNum,pageSize)` | 两段式 vid 窗口 + 应用层截取 |
| 标签校验 | `Neo4jLabelEnum` 白名单 | `NebulaSchema` 登记表 + 启动自检 |
| 索引 | 由 Neo4j 自动维护 | 人工 DDL + `REBUILD` + `NebulaIndexGuard` 轮询 |

业务侧的双实现也有差异，`AppGraphNebulaServiceImpl` 的类注释记录了三处刻意为之：`getGraphDataStatistics` 从"`findAll` 后内存统计"改为"按 Tag 计数 + 关系计数"，避免把全图拉进堆内存；`addTripletRel` 忽略 `relationshipIds` 只做幂等边写入；`addNode` 修正了 Neo4j 版用 `String` 键查 `Map<Long, ...>` 恒为 null 的问题，改为按 `Long` 复用已有顶点——否则每次保存都会派生新 VID 产生重复顶点。这类"镜像实现"改动上游时容易漏同步，类注释第一句就写了"上游变更需同步"。

## 测试策略

`GraphStoreContractTest` 是一份只依赖 `GraphStore` 的抽象契约测试：每个用例用随机 `task_id` 作为命名空间，`@AfterEach` 就地删掉自己写入的 `ExtUnStruck` 与 `GraphEntity` 数据，不依赖清库。它同时被两套实现继承，用来防止两条路径在改造后悄悄分叉。

两个子类的门控方式不同：`Neo4jGraphStoreContractTest` 标了 `@Disabled`，因为 `qknow-graph` 是框架层模块，引入 `spring-boot-starter-test` 会把整个应用上下文拖进框架层测试类路径，与分层约定冲突，启用时需自行注入上下文中的 `GraphStore`；`NebulaGraphStoreContractTest` 用四个 `@EnabledIfEnvironmentVariable` 要求 `NEBULA_HOSTS/USER/PASSWORD/SPACE` 全部存在，未配置时整类跳过。因此 CI 不会因为缺少图数据库而失败。

## 已知边界

- `graph.engine` 是进程级开关，同一实例不能一半模块用 Neo4j、一半用 Nebula；切换需要重启。
- Nebula 模式下 kg 模块的知识分类/文档管理照常工作（走 MySQL），但图相关能力全部由 app/ext 的 Nebula 实现承担。
- `deleteRelationshipById` 在 Nebula 上永远"成功"，调用方不能靠返回值判断是否真的删除了边。
- `findAll` 在 Nebula 上会静默截断到 `query-limit`，只有日志里有 WARN。
- 索引未就绪不会阻断启动，只会在依赖索引的查询路径上抛错；生产切换前必须人工确认 `FINISHED`。

## 相关页面

- [知识图谱](knowledge-graph.md)：业务侧如何使用 GraphStore 组装图谱
- [知识抽取流水线](../extraction/pipeline.md)：ExtNeo4j / ExtNebula 双实现的调用上下文
- [工程规范与协作](../engineering/conventions.md)：`sql/nebula` 脚本与测试约定
- [配置与部署](../operations/config-deploy.md)：`graph.engine` 与 `NEBULA_*` 的部署位置
