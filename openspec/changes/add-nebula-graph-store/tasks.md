## 1. 前置核验

- [x] 1.1 执行 `mvn dependency:tree -pl qknow-framework/qknow-neo4j` 记录基线，确认 Spring Boot 3.5 现有 netty / gson / fastjson 版本
- [x] 1.2 引入 `com.vesoft:client:3.8.4` 后重跑依赖树，列出需要 `exclusions` 的传递依赖并写入 pom
- [x] 1.3 用一条真实非结构化抽取结果估算 `props_json` 最大体积，确认目标 Nebula 版本的单个属性值上限是否满足
- [x] 1.4 核对 `primary_key_data` 实际最大长度，确定 `STRING(n)` 的 n
- [x] 1.5 在目标 Nebula 实例验证 `MATCH (v:Tag) WHERE v.Tag.col == ...` 显式限定写法可用，记录结论

## 2. 新模块骨架与契约

- [x] 2.1 新建 `qknow-framework/qknow-graph` 模块（pom + 目录结构），在 `qknow-framework/pom.xml` 的 `<modules>` 注册
- [x] 2.2 定义 `GraphStore` 契约：`saveAll` / `findById` / `findAll` / `findByAttributes` / `mergeCreateNode` / `mergeRelationship` / `deleteNodeByIds` / `deleteNodeByAttributes` / `deleteRelationshipById` / `deleteRelationshipsByIds` / `nodeListMap` / `relListMap`
- [x] 2.3 实现 `GraphId` 派生工具：`vid(entityKey)` 与 `edgeId(startVid, endVid, relType)`，均为 SHA-256 高 63 位非负 `Long`，附单元测试覆盖非负性与确定性
- [x] 2.4 定义 `GraphProperties`：`graph.engine` + `graph.nebula.{hosts,user,password,space,pool-max-size,timeout-ms,batch-size}`
- [x] 2.5 实现 `GraphEngineEnvironmentPostProcessor`，`graph.engine=nebula` 时排除 `Neo4jAutoConfiguration` / `Neo4jDataAutoConfiguration` / `Neo4jRepositoriesAutoConfiguration`，并注册到 `META-INF/spring.factories`
- [x] 2.6 实现 `Neo4jGraphStore`（纯委托 `DynamicRepository`），保证行为与今天逐字段一致
- [x] 2.7 实现 `GraphStoreAutoConfig`，按 `graph.engine` 装配 `Neo4jGraphStore` 或 `NebulaGraphStore`，未知取值直接抛异常并列出合法值
- [x] 2.8 新增 `application-graph-dev.yml` 与 `application-graph-prod.yml`，仅含 `graph.*` 与 `${NEBULA_*}` 占位符
- [x] 2.9 编写 `GraphStore` 契约测试骨架：同一组用例可分别以两套引擎实现运行

## 3. 老文件改动（需人工确认后执行）

- [x] 3.1 输出第 3 组全部 diff 清单并取得确认，确认后再逐项落地
- [x] 3.2 `qknow-server/src/main/resources/application.yml` 的 `config.import` 增加 `classpath:application-graph-${spring.profiles.active}.yml`（+1 行）
- [x] 3.3 `Neo4jConfig` 增加 `@ConditionalOnProperty(name="graph.engine", havingValue="neo4j", matchIfMissing=true)`（+1 行）
- [x] 3.4 `Convert` 的 2 处 `(Value)` 强转改为 `instanceof` 判断（~6 行），并确认 Neo4j 模式下输出不变
- [x] 3.5 `ExtNeo4jServiceImpl` 与 `AppGraphServiceImpl` 各增加同一 `@ConditionalOnProperty`（各 +1 行）
- [x] 3.6 `ExtStructTaskServiceImpl` 字段类型改为 `GraphStore`，`mergeRelationship` 去掉 `build` 实参，`loadExistingEntities` 改为 `findByAttributes("task_id", ...)`（~10 行）
- [x] 3.7 `qknow-module-ext-biz`、`qknow-module-app-biz` 的 pom 增加 `qknow-graph` 依赖（各 +6 行）
- [x] 3.8 `.env.example` 补 `QKNOW_GRAPH_ENGINE` 与 `NEBULA_HOSTS` / `NEBULA_USER` / `NEBULA_PASSWORD` / `NEBULA_SPACE`（+8 行）

## 4. Nebula 接入层

- [x] 4.1 实现 `NebulaProperties`，对四个必填变量做非空校验，缺失时启动失败并一次列出全部缺失项
- [x] 4.2 实现 `NebulaSessionFactory`：连接池、`USE <space>`、超时与池大小来自配置，启动时校验连接可用
- [x] 4.3 定义 `NebulaSchema`：4 个 Tag 登记表 + 提升列清单 + 关系属性列，与 DDL 脚本同源
- [x] 4.4 实现启动自检：比对标签枚举取值与 `NebulaSchema` 登记表，缺失时阻止启动并列出缺失 Tag；同时校验 Space / Tag 实际存在
- [x] 4.5 实现 `NebulaMapper`：`DynamicEntity` → 列 + `props_json`，以及反向还原；保留原始键名不做驼峰转换
- [x] 4.6 实现 `NebulaMapper` 的列分区逻辑：公共属性落 `DynamicEntity`，业务属性落业务 Tag，清单外属性进 `props_json`
- [x] 4.7 实现 `NebulaNqlBuilder`：统一输出 `v.<Tag>.col` 显式限定；等值 / IN / 排序 / 分页 / COUNT 的 nGQL 生成
- [x] 4.8 实现索引状态检查工具：依赖索引的查询前轮询 `SHOW TAG INDEX STATUS`，非 FINISHED 时等待至超时并抛明确错误

## 5. Nebula 契约实现

- [x] 5.1 实现 `saveAll`：按 Tag 拆分属性 → 分片 `INSERT VERTEX`，端点先于边写入
- [x] 5.2 实现 `findById`：按 vid 读取多 Tag 属性并合并为单个 `DynamicEntity`
- [x] 5.3 实现 `findAll`（仅供 Neo4j 兼容路径，Nebula 侧设硬上限 + WARN）
- [x] 5.4 实现 `findByAttributes`：提升列下推过滤，非提升列应用层过滤 + 超阈值截断
- [x] 5.5 实现 `mergeCreateNode`：解析 `"DynamicEntity:ExtUnStruck"` 形式的标签串，映射为多 Tag 写入
- [x] 5.6 实现 `mergeRelationship`：单一 Edge 类型 + `rel_type` 属性，幂等覆盖
- [x] 5.7 实现 `deleteNodeByIds`：`DELETE VERTEX ... WITH EDGE`
- [x] 5.8 实现 `deleteNodeByAttributes`：先 `LOOKUP` 取 vid 再删，返回实际删除数量
- [x] 5.9 实现 `deleteRelationshipById` / `deleteRelationshipsByIds`：no-op + 含关系标识的 WARN + 返回成功
- [x] 5.10 实现 `nodeListMap` / `relListMap`：key 与 Neo4j 版一致（`id` / `startId` / `endId` / `relationType`），且不含任何驱动对象
- [x] 5.11 实现批量分片与重试：`batch-size` 分片，单片重试 2 次后抛出，保证可分片重跑

## 6. 业务并列实现

- [x] 6.1 新建 `ExtNebulaServiceImpl`，按 `ExtNeo4jServiceImpl` 逐方法镜像，改为调用 `GraphStore`，去除裸 Cypher 与驱动注入
- [x] 6.2 在 `ExtNebulaServiceImpl` 中保持原有逐条 try/catch 与日志粒度（不引入新的失败语义）
- [x] 6.3 新建 `AppGraphNebulaServiceImpl`，镜像 `AppGraphServiceImpl` 的查询与 JSON 组装
- [x] 6.4 在 `AppGraphNebulaServiceImpl` 中将 `getGraphDataStatistics` 的全量 `findAll()` 改为按 Tag 计数
- [x] 6.5 在 `AppGraphNebulaServiceImpl.addTripletRel` 中忽略 `relationshipIds`，只做幂等边写入（同 `(src,dst,rel_type)` 覆盖），不复刻 `deleteNodeByIds(relationshipIds)` 的写法（见 design D11）
- [x] 6.6 在两个 Nebula 实现头部添加「镜像自 <文件>，上游变更需同步」的来源注释

## 7. Schema 脚本与文档

- [x] 7.1 编写 `sql/nebula/01_space.ngql`：`CREATE SPACE`，`vid_type=INT64`，副本数与分片数可配置
- [x] 7.2 编写 `sql/nebula/02_tag_edge.ngql`：4 个 Tag（按 D4 列分区）+ 单一 Edge 类型
- [x] 7.3 编写 `sql/nebula/03_index.ngql`：覆盖 `release_status`、`graph_id`、`task_id`、`(table_name, primary_key_data)`、`(doc_id, paragraph_index)`
- [x] 7.4 编写 `sql/nebula/README.md`：从零搭建步骤、`REBUILD` 与状态查询、每次 Schema 变更的原因与生效版本
- [x] 7.5 逐项核对 `NebulaSchema` 常量与 `02_tag_edge.ngql` / `03_index.ngql` 完全一致

## 8. 回归与收尾

- [ ] 8.1 Neo4j 模式回归：抽取存图、图谱查询、分页、新增三元组、删节点、删任务，响应逐字段与基线一致
- [ ] 8.2 Nebula 模式主流程跑通：非结构化抽取存图 → 图谱写查询 → 分页 → 删任务
- [ ] 8.3 Nebula 模式结构化抽取存图跑通，验证 `loadExistingEntities` 下推查询结果正确
- [ ] 8.4 幂等验证：同一批数据重复写入两次，顶点与边数量不变
- [ ] 8.5 重跑验证：中途 kill 后重跑同一任务，最终图状态与一次成功一致
- [ ] 8.6 单条关系删除验证：Nebula 模式返回成功、存储无变更、产生 WARN；Neo4j 模式行为不变
- [ ] 8.7 配置健壮性验证：`graph.engine` 未配置 / 取未知值 / 缺 `NEBULA_*` / 缺 Tag 四种情况下的启动表现符合 spec
- [x] 8.8 执行 `openspec validate add-nebula-graph-store --strict`
