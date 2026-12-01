## Context

### 现状

图数据读写集中在 `qknow-framework/qknow-neo4j` 模块，由三个业务 Service 调用：

| 调用方 | 行数 | 对图存储的使用 |
|---|---|---|
| `ExtNeo4jServiceImpl` | 493 | 直接注入 `Driver` / `Neo4jTemplate` / `Neo4jClient`，2 处裸 Cypher，`mergeCreateNode` 拼接 `"DynamicEntity:ExtUnStruck"` 标签串 |
| `ExtStructTaskServiceImpl` | 1569 | 通过 `DynamicRepository` 调 `findById` / `saveAll` / `findAll` / `mergeRelationship`，另有 MySQL 事务 |
| `AppGraphServiceImpl` | 310 | 通过 `DynamicRepository` 的 wrapper 查询，产出前端图谱 JSON |

标签词表来自 `Neo4jLabelEnum` 与 `GraphLabelEnum` 两份内容完全相同的枚举，共 4 个取值：`DynamicEntity`、`ExtStruck`、`ExtUnStruck`、`GraphEntity`。`ExtExtraction`、`AppGraphEntity` 两个 `@Node` 是死标签（无写入路径），本次不为它们建 Tag。

### 关键现状事实（已核对）

1. **标签值域封闭**：无任何一处用数据库值或用户输入拼标签名；`entity_type` / `schema_id` / `schema_name` 全部走属性维度。
2. **`getGraphPage` 的默认路径是父类型查询**：`entityType` 为空时执行 `MATCH (n:DynamicEntity)` 带 `SKIP/LIMIT`，这是主流程。
3. **无跨语句原子性**：`ExtNeo4jServiceImpl.insertExtractionList` 逐条 try/catch 吞异常；`AppGraphServiceImpl` 无 `@Transactional`。所谓「批量写图按事务回滚」在现状中并不成立。
4. **变长路径查询是死代码**：`relationChain` / `Neo4jRelationChainCypherWrapper` / `getRelationChainCypherQuery`（含 `[*0..5]`）无任何调用方。
5. **同一逻辑属性有两套存储位置**：`saveAll(DynamicEntity)` 写固定属性 `release_status`，`mergeCreateNode(attrMap)` 写 `dynamic_properties_release_status`，而查询侧只认后者。手工新增的实体因此在 `getGraph` 中本来就查不出来。
6. **前端依赖关系 id**：`graphExploration/index.vue` 用 `row.id.replace(/edge/g,'')` 后调删除接口，`addRelationship.vue` 中该调用被 `await`，返回 error 会中断后续流程。

### 约束

- 开关必须在 `application-*.yml`，未配置时行为完全不变。
- 连接信息只走根目录 `.env` 占位符。
- 不自动建表，Schema 由人工执行脚本。
- 尽量不改老代码，便于合并上游更新。
- 不做：前端改造、数据迁移、双写、两引擎功能完全对齐。

## Goals / Non-Goals

**Goals:**

- 一套配置切换 Neo4j / Nebula，默认 Neo4j 且行为零变更。
- 图存储能力收口到单一 `GraphStore` 契约，业务层不再接触驱动类型。
- Nebula 侧跑通主流程：非结构化抽取存图、结构化抽取存图、图谱写查询、分页、删节点、删任务。
- 老文件改动控制在 10 处、总计约 30 行。

**Non-Goals:**

- 不追求两引擎功能完全对齐；单条关系删除在 Nebula 模式显式不支持。
- 不做数据迁移与双写。
- 不改造前端。
- 不实现 Nebula 模式的变长路径追溯（对应 Neo4j 死代码，先不实现）。
- 不自动建 Space / Tag / Edge / 索引。

## Decisions

### D1：用 `@ConditionalOnProperty` 做引擎装配，不用 Spring Profile

开关为 `graph.engine`，而非复用 profile。理由：profile 承载的是「环境」（dev/prod），引擎是「实现选择」，两者正交；把引擎塞进 profile 会让环境与实现的组合爆炸。

```yaml
graph:
  engine: ${QKNOW_GRAPH_ENGINE:${QKNOW_GRAPH_STORE:neo4j}}
```

嵌套占位符是为了兼容 `.env` 中已存在的遗留变量 `QKNOW_GRAPH_STORE`，避免强制用户改本地环境。

**否决的替代方案**：`@Profile("nebula")` —— 需要同时激活两个 profile，违背「单一开关」。

### D2：并列实现（fork），不抽象改造老实现

`ExtNeo4jServiceImpl` 与 `AppGraphServiceImpl` 保持原样，仅各加一个 `@ConditionalOnProperty(..., havingValue="neo4j", matchIfMissing=true)`；另写 `ExtNebulaServiceImpl`、`AppGraphNebulaServiceImpl` 实现同一接口。

**理由**：两个老 Service 里混着业务编排（任务状态、MySQL 落库、JSON 组装），把这些抽成模板方法会把「只加不改」变成「大改」。并列实现让上游合并冲突面缩到 1 行注解。

**代价**：两个文件出现重复业务逻辑（约 800 行），未来上游改动需人工同步到 Nebula 版。这条代价已与用户确认接受。

**否决的替代方案**：抽出 `AbstractExtGraphService` 模板方法 —— 改动面 400+ 行，与「方便合并开源更新」的目标直接冲突。

### D3：标签 1:1 映射（元素级），不做标签组合物化

```
Neo4j 节点 [DynamicEntity, ExtStruck]  →  Nebula 顶点 { Tag: DynamicEntity, Tag: ExtStruck }
```

4 个标签 → 4 个 Tag，一个顶点最多挂 2 个 Tag。

**理由**：`getGraphPage` 的默认路径是父类型查询 + 分页，`MATCH (v:DynamicEntity) ... SKIP/LIMIT` 在元素级映射下原生可用；若采用「标签组合 → 单 Tag」，父类型查询需拆成多路并手工摊偏移量，把主流程变成长期正确性风险点。而组合级换来的「写入 1 条语句」价值有限——写入是批量的、幂等的、可重跑。

**否决的替代方案**：
- **标签组合物化**（`{DynamicEntity,ExtStruck}` → Tag `ExtStruck`）：省 1 条 INSERT，但父类型分页要「逐 Tag 计数 + 顺序消费偏移量」，且 `DynamicEntity` 变成适配器里的逻辑宏。
- **单 Tag + `labels` 字符串属性**：把类型搬进属性维度，破坏类型维度的一致性，且 `CONTAINS` 无法走索引。

### D4：列分区——公共列只落在 `DynamicEntity`，业务列只落在业务 Tag

| Tag | 列 |
|---|---|
| `DynamicEntity` | `name`、`release_status`、`graph_id`、`props_json` |
| `ExtStruck` | `task_id`、`table_name`、`primary_key_data`、`entity_type`、`schema_id`、`props_json` |
| `ExtUnStruck` | `task_id`、`doc_id`、`paragraph_index`、`entity_type`、`schema_name`、`props_json` |
| `GraphEntity` | `props_json` |

**理由**：同一列若在两个 Tag 上都有定义，`release_status` 这类「既被 `DynamicEntity` 路径写、又被 `ExtStruck` 路径写」的属性会出现两份值、写一个另一个变脏。列分区保证一个逻辑属性只有一个物理位置。

最终列清单以 `sql/nebula/` 脚本与代码中的提升列常量为准，实施时需逐项对照写入方核对（见 tasks）。

### D5：VID 由业务键 SHA-256 高 63 位派生

```
vid = sha256(entity_key) 的高 63 位 → Long（恒 ≥ 0）
```

业务键：
- 非结构化：`name|task_id|doc_id|paragraph_index|entity_type`
- 结构化：`table_name|primary_key_data|task_id`
- 手工新增：`manual:<uuid>`

**理由**：① 确定性派生使写入天然幂等，替代缺失的事务；② 63 位保证落在非负 `Long` 区间，前端 `id` 字段与后端 `@PathVariable Long id` 一行都不用改；③ 不需要发号器或 Redis 计数器。

**约束**：Space 的 `vid_type` 必须为 `FIXED_STRING(64)`（十六进制串）还是 `INT64`，需在 Schema 脚本中二选一并固定；本设计选定 `INT64`（已确认），与前端 `Long` 契约一致，创建后不可修改。

**否决的替代方案**：UUID 字符串 `vid` —— 会把 `Long id` 泄漏成 `String`，波及 `DynamicEntity`、`Convert`、前端契约。

### D6：关系统一 Edge 类型 + `rel_type` 属性；关系 id 仅用于展示

Nebula 的 Edge 类型是 DDL，无法像 Cypher 那样 `MERGE (a)-[r:属于]->(b)` 用运行时字符串。因此建单一 Edge 类型，业务关系名写入 `rel_type` 列。

关系标识 `edgeId = sha256(startVid, endVid, rel_type)` 高 63 位，仅为满足前端 vis.js 的 `id` 需求。Nebula 无全局边 id，因此**单条关系删除不支持**：`deleteRelationshipById` / `deleteRelationshipsByIds` 实现为 no-op + WARN + 返回成功（返回 error 会中断 `addRelationship.vue` 的 `await` 链路）。

补偿：`addTripletRel` 在 Nebula 版不执行任何删除。Nebula 的边由 `(src, dst, rank, edge_type)` 四元组唯一确定，`INSERT EDGE` 对同四元组是覆盖语义，因此「同一对端点之间的同类型关系被替换」天然成立，无需先删。该方法的现存缺陷见 D11。

**否决的替代方案**：MySQL 关系映射表或 Redis 缓存边 id → 端点 —— 为一个降级能力引入新的持久化状态与一致性负担，收益不匹配。

### D7：属性双轨制——提升列 + `props_json`

提升列用于下推过滤，其余属性序列化为 JSON 字符串存入 `props_json`。

**键名规则**：存储层保留写入时的原始键名（多为 snake_case），`snake → camel` 的转换仍由 `Convert` 承担，适配器不得在存储层做转换。这样正向 JSON（如 `dynamicPropertiesName`）形状与 Neo4j 模式一致。

**写入归一化**：逻辑属性名唯一（见 D4）。`saveAll` 路径提供的固定属性 `name` / `release_status` / `graph_id` 与 `mergeCreateNode` 路径提供的 `dynamic_properties_*` 会合并到同一列，后者覆盖前者（同一请求内不会同时出现）。

### D8：无事务 → 幂等 upsert + 任务状态机重跑

现状本就没有跨语句原子性（见 Context 第 3 条），因此 Nebula 侧不需要补偿式事务：

- 顶点写入用 `INSERT VERTEX`（Nebula 语义即 upsert，同 vid 覆盖）。
- 边写入用 `INSERT EDGE`（同 `(src,dst,rank,type)` 覆盖）。
- 批量按 200~500 条分片提交，单片失败重试 2 次后抛出，由任务状态机的 `INPROGRESS → EXECUTED` 流转保证可重跑。
- 先写端点、再写边，避免悬空边。

**已知副作用（需写入运维文档）**：Nebula 模式下 `@Transactional` 只保护 MySQL 部分，图与 MySQL 之间无原子性；中途失败会留下部分图数据（与现状 Neo4j 的逐条 try/catch 行为一致，不构成语义降级）。

### D9：引擎无关返回格式——两处收口

1. **`Convert.toDynamicEntityJSONObject`**：`(Value) entry.getValue()` 强转改为 `instanceof Value` 判断，非 `Value` 直接取原值。这是唯一必须改的核心老文件（2 处强转）。
2. **`BaseRepository.nodeListMap` / `relListMap`**：产出 `Map<String,Object>` 的职责在 Nebula 侧由 `NebulaGraphStore` 用同样的 key（`id` / `startId` / `endId` / `relationType`）自行构造，**不需要改 `BaseRepository`**——因为 Nebula 版不继承 `BaseRepository`。

### D10：nebula 模式下用 `EnvironmentPostProcessor` 排除 Neo4j 自动配置

`Neo4jConfig` 加注解后，Spring Boot 的 `Neo4jAutoConfiguration` / `Neo4jDataAutoConfiguration` 仍会创建 Driver 与 `Neo4jMappingContext`。在 `qknow-graph` 模块内注册一个 `EnvironmentPostProcessor`（`META-INF/spring.factories`），当 `graph.engine=nebula` 时向 `spring.autoconfigure.exclude` 追加这三个自动配置类。

**理由**：`spring.autoconfigure.exclude` 是静态配置，无法按属性取值条件化；静态排除又会破坏当前 Neo4j 模式（现有代码依赖自动配置提供的 `Neo4jMappingContext`）。

**否决的替代方案**：在 `application-graph-*.yml` 中静态排除 —— 风险同上；用 `@Profile` 分组 —— 违背单一开关。

### D11：`addTripletRel` 的现存缺陷——Neo4j 版不修，Nebula 版不复刻

现状（`AppGraphServiceImpl:200-207`）：把请求里非空的 `id`（关系标识）交给 `deleteNodeByIds`，而该方法执行的是 `MATCH (n) WHERE id(n) IN $nodeIds DETACH DELETE n`——用关系 id 去删节点。节点 id 与关系 id 在 Neo4j 中属于不同编号空间，该调用要么不命中，要么误删同编号的节点。

决策：

- **Neo4j 版保持现状，本次不修**。理由：修正会把行为从「可能误删节点」变为「不删」，属于独立的缺陷修复；混进引擎适配变更会污染回滚粒度，也无法单独评估影响面。
- **Nebula 版不复刻**：`addTripletRel` 忽略 `relationshipIds`，只做幂等边写入。

后续建议：单独开一个缺陷修复变更处理 Neo4j 侧，并补一条「关系标识不得传给删节点接口」的回归用例。

## 老文件改动清单

| # | 文件 | 改动 | 预估行数 |
|---|---|---|---|
| 1 | `qknow-framework/pom.xml` | `<modules>` 增加 `qknow-graph` | +1 |
| 2 | `qknow-module-ext/qknow-module-ext-biz/pom.xml` | 增加 `qknow-graph` 依赖 | +6 |
| 3 | `qknow-module-app/qknow-module-app-biz/pom.xml` | 增加 `qknow-graph` 依赖 | +6 |
| 4 | `qknow-server/src/main/resources/application.yml` | `config.import` 增加 `classpath:application-graph-${spring.profiles.active}.yml` | +1 |
| 5 | `qknow-framework/qknow-neo4j/.../config/Neo4jConfig.java` | 类上增加 `@ConditionalOnProperty(name="graph.engine", havingValue="neo4j", matchIfMissing=true)` | +1 |
| 6 | `qknow-framework/qknow-neo4j/.../utils/Convert.java` | 2 处 `(Value)` 强转改为 `instanceof` 判断 | ~6 |
| 7 | `qknow-module-ext/.../ExtNeo4jServiceImpl.java` | 类上增加同一 `@ConditionalOnProperty` | +1 |
| 8 | `qknow-module-app/.../AppGraphServiceImpl.java` | 类上增加同一 `@ConditionalOnProperty` | +1 |
| 9 | `qknow-module-ext/.../ExtStructTaskServiceImpl.java` | 字段类型 `DynamicRepository` → `GraphStore`（1 行）；`mergeRelationship` 去掉 `build` 实参（1 行）；`loadExistingEntities` 的 `findAll()` + 内存过滤改为 `findByAttributes("task_id", ...)`（~6 行） | ~10 |
| 10 | `.env.example` | 补 `QKNOW_GRAPH_ENGINE` 与 `NEBULA_*` | +8 |

合计约 41 行。除此之外不改动任何现存文件。

## 新增文件清单

```
qknow-framework/qknow-graph/
├── pom.xml                                          com.vesoft:client:3.8.4（排除传递依赖）
└── src/main/
    ├── java/tech/qiantong/qknow/graph/
    │   ├── api/GraphStore.java                      契约：saveAll / findById / findAll / findByAttributes /
    │   │                                            mergeCreateNode / mergeRelationship / deleteNodeByIds /
    │   │                                            deleteRelationshipById(s) / nodeListMap / relListMap
    │   ├── api/GraphIdConfig.java                   GraphId 常量与派生工具
    │   ├── config/GraphProperties.java              graph.engine + graph.nebula.*
    │   ├── config/GraphEngineEnvironmentPostProcessor.java   D10
    │   ├── config/GraphStoreAutoConfig.java         按引擎装配
    │   ├── neo4j/Neo4jGraphStore.java               纯委托 DynamicRepository
    │   └── nebula/
    │       ├── NebulaProperties.java                连接参数（全部来自 ${NEBULA_*}）
    │       ├── NebulaSessionFactory.java            连接池 / session / Space 切换
    │       ├── NebulaSchema.java                    Tag 登记表 + 提升列清单 + 启动自检
    │       ├── NebulaMapper.java                    DynamicEntity ↔ 列 + props_json
    │       ├── NebulaNqlBuilder.java                nGQL 生成（一律 v.<Tag>.col 显式限定）
    │       └── NebulaGraphStore.java                契约实现
    └── resources/
        ├── META-INF/spring.factories                EnvironmentPostProcessor 注册
        └── application-graph-dev.yml / -prod.yml    graph.engine + graph.nebula.*

qknow-module-ext/.../service/neo4j/service/impl/ExtNebulaServiceImpl.java
qknow-module-app/.../service/appGraph/impl/AppGraphNebulaServiceImpl.java
sql/nebula/01_space.ngql
sql/nebula/02_tag_edge.ngql
sql/nebula/03_index.ngql
sql/nebula/README.md
```

## Risks / Trade-offs

| 风险 | 缓解 |
|---|---|
| **业务逻辑重复**：fork 出两个 Service，共约 800 行重复 | 在 Nebula 版头部注释标注「镜像自 <文件>:<版本>，上游变更需同步」；契约测试双向覆盖 |
| **`release_status` 语义合并导致两引擎行为差异**：手工新增实体在 Nebula 模式可被 `getGraph` 命中，Neo4j 模式不能 | 已在 spec `graph-data-contract` 中显式声明接受；运维文档记录 |
| **`loadExistingEntities` 全量拉取**：Nebula 版改为下推查询，但若 `task_id` 索引缺失会退化为全扫描 | 索引脚本必含 `task_id`；索引未就绪时启动自检报错 |
| **索引重建是异步的**：`REBUILD TAG INDEX` 后需等待 | 适配器在依赖索引的查询前轮询 `SHOW TAG INDEX STATUS`，超时抛错（不返回空结果） |
| **`com.vesoft:client:3.8.4` 传递依赖与 Spring Boot 3.5 冲突**（fastjson / netty / gson） | pom 中显式 `exclusions`；实施首步跑 `mvn dependency:tree` 核验 |
| **`INSERT VERTEX` 单语句行数上限** | 分片阈值设为 200，可通过配置调整 |
| **`v.<Tag>.col` 显式限定是否能用于所有场景** | 生成器一律限定；若某场景语法不支持，退化为按 Tag 分语句查询后在应用层合并 |
| **父类型查询（`MATCH (v:DynamicEntity)`）在两 Tag 顶点上的属性可见性** | 公共列只在 `DynamicEntity` 上，`v.release_status` 解析唯一；生成器仍输出 `v.DynamicEntity.release_status` 以消除歧义 |
| **`AppGraphServiceImpl:200-207` 现存 bug**（用关系 id 调 `deleteNodeByIds`） | Nebula 版 `addTripletRel` 忽略该参数（见 D11）；Neo4j 版不动，避免行为变化 |

## Migration Plan

1. **零风险上线**：新增模块与配置，`graph.engine` 缺省为 `neo4j`，部署后行为与今天完全一致。可通过现有回归用例验证。
2. **Nebula 试运行**：在一套独立环境执行 `sql/nebula/` 脚本，置 `graph.engine=nebula`，跑通主流程清单。
3. **回滚**：把 `graph.engine` 改回 `neo4j` 并重启即可；两套数据互不影响，Nebula 中的残留数据不影响 Neo4j 模式。

## Open Questions

已定案、不再讨论：`vid_type` 取 `INT64`（见 D5）；`addTripletRel` 的缺陷处理见 D11。

剩余待实施期核验：

1. **`primary_key_data` 的长度上限**：结构化实体主键可能很长，需确认 `STRING(256)` 是否够用（tasks 1.4）。
2. **`props_json` 是否可能超过单个属性值上限**：需用真实抽取结果测最大体积（tasks 1.3）。
