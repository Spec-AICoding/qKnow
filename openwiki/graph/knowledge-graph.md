---
type: 业务模块说明
title: 知识图谱业务
description: kg 模块负责知识文件、分类与第三方存储同步等 MySQL 侧元数据，app 模块的 /app/graph 提供面向应用的图谱查询、发布与节点关系维护；同一套业务语义由 Neo4j 与 Nebula 两套服务实现。
tags: [knowledge-graph, kg-module, app-graph, storage-sync, vis-network]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-636e668b19774553a158c5cd
    resource: repo://qknow-framework/qknow-graph/src/main/java/tech/qiantong/qknow/graph/nebula/NebulaGraphStore.java
  - id: openwiki-source-28ec91d4343b50ede67215d8
    resource: repo://qknow-framework/qknow-neo4j/src/main/java/tech/qiantong/qknow/neo4j/enums/GraphLabelEnum.java
  - id: openwiki-source-a9a9a6377f961f4f848f1eb8
    resource: repo://qknow-framework/qknow-neo4j/src/main/java/tech/qiantong/qknow/neo4j/enums/Neo4jLabelEnum.java
  - id: openwiki-source-a0a9786efd0a15cd76ec97f4
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/config/SecurityConfig.java
  - id: openwiki-source-96566f1a56c82150be63f825
    resource: repo://qknow-module-app/qknow-module-app-biz/src/main/java/tech/qiantong/qknow/module/app/controller/admin/appGraph/AppGraphController.java
  - id: openwiki-source-0be34b6dc44d95372de7b79a
    resource: repo://qknow-module-app/qknow-module-app-biz/src/main/java/tech/qiantong/qknow/module/app/service/appGraph/impl/AppGraphNebulaServiceImpl.java
  - id: openwiki-source-a3bddcd93002ce39fc80a592
    resource: repo://qknow-module-app/qknow-module-app-biz/src/main/java/tech/qiantong/qknow/module/app/service/appGraph/impl/AppGraphServiceImpl.java
  - id: openwiki-source-db1d1f2cb3d50c29e887f024
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/extUnstructTask/impl/ExtUnstructTaskServiceImpl.java
  - id: openwiki-source-0c33430333698a9c4208e506
    resource: repo://qknow-module-kg/qknow-module-kg-api/src/main/java/tech/qiantong/qknow/module/kg/api/knowledge/IKgKnowledgeApiService.java
  - id: openwiki-source-7dd61deb19caa1673c697145
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/controller/admin/knowledge/KgKnowledgeCategoryController.java
  - id: openwiki-source-cdaa793fb75e7870ae9f1101
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/controller/admin/knowledge/KgKnowledgeDocumentController.java
  - id: openwiki-source-7b0ae94a89ba8a8c946a861c
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/controller/admin/sync/KgSyncController.java
  - id: openwiki-source-28d4c199e2551294f13fa1e8
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/dal/dataobject/knowledge/KgKnowledgeDocumentDO.java
  - id: openwiki-source-050fbf39338b0df3297c4582
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/service/knowledge/impl/KgKnowledgeDocumentServiceImpl.java
  - id: openwiki-source-2fe755d8db20cc50440b7718
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/service/sync/KgStorageBrowserService.java
  - id: openwiki-source-31fcd0e0db35eec8c4866ae6
    resource: repo://qknow-ui/src/api/app/graph/index.js
  - id: openwiki-source-a7918cc53e1315b179cbfdbc
    resource: repo://qknow-ui/src/api/kg/knowledge/storageSync.js
  - id: openwiki-source-8bae2dcd4414e80cddc5bc91
    resource: repo://qknow-ui/src/permission.js
  - id: openwiki-source-8b0d40b60d49c0277647e49c
    resource: repo://qknow-ui/src/router/app/public/index.js
  - id: openwiki-source-d43873bf25dfbfd87ba09204
    resource: repo://qknow-ui/src/router/kg/dynamic/index.js
  - id: openwiki-source-978837d781f049f7b8d64d8e
    resource: repo://qknow-ui/src/router/kg/public/index.js
  - id: openwiki-source-e985f7030210ad36bec536e0
    resource: repo://qknow-ui/src/views/app/graphExploration/index.vue
  - id: openwiki-source-c07bab7069fd74f1d4c14255
    resource: repo://qknow-ui/src/views/kg/knowledge/document/index.vue
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 知识图谱业务

本页说明“图谱”在业务层如何被组织和维护。底层存储的接入契约、标识派生与引擎限制见 [图存储双引擎](dual-engine.md)，本页只关心业务对象、接口语义与前端入口。

## 模块分工

图谱相关代码分布在两个业务模块，职责边界清晰：

| 模块 | 职责 | 数据落点 |
| --- | --- | --- |
| `qknow-module-kg` | 知识文件、知识分类、文件操作日志的增删改查；第三方存储（HDFS/FTP/OSS）浏览与导入 | MySQL（`kg_knowledge_document` 等表） |
| `qknow-module-app` | `/app/graph` 面向应用的图谱读写：查询、分页、统计、发布、节点与关系维护 | 图数据库（经 `GraphStore`） |
| `qknow-framework/qknow-graph` | 图存储 SPI 与 Neo4j/Nebula 实现 | 图数据库 |

值得注意的是，`qknow-module-kg` **不持有图数据**：它管理的是“知识文件从哪来、属于哪个分类、被谁访问过”，这些文件随后作为知识抽取的输入被消费；真正的图顶点/边由 `qknow-module-ext` 抽取写入，并由 `qknow-module-app` 读取和维护。

## 统一实体类型编码

图谱中的顶点按 `entityType` 编码分类，`GraphLabelEnum` 与 `Neo4jLabelEnum` 定义完全同构的四档：

| code | label | 归属列 | 含义 |
| --- | --- | --- | --- |
| 0 | `DynamicEntity` | 无 | 公共标签 / 图谱探索全域 |
| 1 | `ExtStruck` | `task_id` | 结构化抽取任务产出 |
| 2 | `ExtUnStruck` | `task_id` | 非结构化抽取任务产出 |
| 3 | `GraphEntity` | `graph_id` | 业务图谱（前端标注为“故障”） |

`entityType` 不只是过滤标签：它同时决定归属列的列名，因此“查某个任务的子图”与“查整张图的已发布数据”走的是两条不同的查询分支。

## 知识文件与分类管理

### 端点与权限

`KgKnowledgeDocumentController` 挂在 `/kg/document`，`KgKnowledgeCategoryController` 挂在 `/kg/category`，两者都是标准 CRUD + Excel 导入导出结构，权限点形如 `kg:knowledge:document:{list,query,add,edit,remove,export,import}`：

| 端点 | 说明 |
| --- | --- |
| `GET /kg/document/list` | 分页查询知识文件 |
| `GET /kg/document/{id}` | 文件详情 |
| `POST /kg/document` | 新增（写入 `workspaceId`、`creatorId`、`createBy`） |
| `PUT /kg/document` | 修改 |
| `DELETE /kg/document/{ids}` | 批量删除 |
| `GET /kg/document/getFileTypes` | 分类树 + 文件数量统计 |
| `POST /kg/document/trackCount` | 文件访问/操作埋点 |
| `GET /kg/category/list`、`GET /kg/category/allList` | 分类分页与全量 |
| `POST /kg/category`、`PUT /kg/category`、`DELETE /kg/category/{ids}` | 分类维护 |

`/kg/category/allList` 是唯一没有 `@PreAuthorize` 的分类端点，用于给下拉/树选择器供数。

### 逗号分隔的批量语义

新增与修改接口都有一个非常规约定：`name` 与 `path` 是**逗号拼接的字符串**，而非数组。

- `createKgKnowledgeDocument` 按逗号拆分出 `names[]` 与 `paths[]`，逐个构造 DO 后 `insertBatch`，返回插入条数；
- `updateKgKnowledgeDocument` 拆分后**第一条按 id 更新，其余全部作为新记录插入**（id 置空）；
- `fileType` 由 `resolveFileType` 统一推断：显式传入 `json` 时保留，否则任一文件名以 `.json`/`.jsonl` 结尾即判为 `json`，其余为 `text`。

这条约定的直接来源是第三方存储同步：一次导入多个文件时，同步服务把所有文件名和路径分别 join 成两个逗号串，复用同一个新增接口。副作用是文件名中的逗号会被 `sanitizeDocumentName` 替换为下划线，否则拆分必然错位。

### 操作日志与统计

`trackCount` 接收一组 `{documentId, type}`，批量查出 DO 后为每个文件写一条 `kg_knowledge_document_log`（含 `workspaceId`、`userId`、`userName`、`documentName`、`type` 枚举码），再 `updateBatch` 回文档表。日志表另有独立的 `/kg/docmentLog`（注意路径拼写）CRUD 控制器与 `kg:knowledge:docmentlog:*` 权限点。

`getFileTypes` 在服务层拼装两级以上的分类树：先取全部未删除分类与按 `category_id` 的文档计数，再以 `parentId` 分组递归下钻，每个节点输出 `count`（本层直接文档数）与 `totalCount`（含全部子孙的累计数）。累计通过 `int[]` 引用在递归中回传，而不是二次遍历求和。

## 第三方存储同步

`KgStorageBrowserService`（869 行）是 kg 模块里最重的服务，`KgSyncController` 把它的能力暴露在 `/kg/sync` 下，全部端点都要求 `kg:knowledge:document:list`（导入用 `document:add`）：

| 端点 | 作用 |
| --- | --- |
| `POST /kg/sync/testConnection` | 用未落库的连接参数测试连通性 |
| `POST /kg/sync/fileTree` | 按路径懒加载目录（只返回目录项） |
| `POST /kg/sync/fileList` | 当前目录文件/文件夹，支持文件名过滤与分页（页大小上限 200） |
| `POST /kg/sync/filePreview` | 把远端文件落成本地预览地址 |
| `POST /kg/sync/fileDownload` | 下载文件；目录递归打包为 ZIP |
| `POST /kg/sync/resolveCandidates` | 展开选中项并按支持格式过滤候选 |
| `POST /kg/sync/importDocuments` | 导入候选文件并在 MySQL 建知识文件记录 |

### 支持的数据源与格式白名单

连接对象是一个扁平结构（`datasourceType` / `ip` / `port` / `username` / `password` / `config` / `keyId` / `keySecret` / `bucket` / `endpoint` / `domain`），`normalizeType` 后只接受三类：`HDFS`、`FTP`、`OSS-ALIYUN`/`OSS`，其余抛 `ServiceException("暂不支持的数据连接类型")`。HDFS 的 Kerberos 认证参数通过 `HDFS_SECURITY_LOCK` 串行化，避免多线程同时改全局 `UserGroupInformation`。

可导入格式由 `TEXT_FILE_EXTENSIONS` 固定为：`txt`、`pdf`、`html`、`xlsx`、`xls`、`docx`、`csv`、`md`、`mdx`、`htm`、`markdown`。不在白名单内的文件进入 `rejected`，`resolveCandidates` 会把接受与拒绝两组同时返回给前端提示。

### 导入的落地与回滚

`importDocuments` 的执行顺序：

1. `collectCandidates` 把选中项展开成候选集；目录会递归下钻（`collectDirectoryCandidates`），以远端路径为 key 去重，同一路径先被接受就不会再进拒绝集；
2. 在 `${profile}/storage-sync/yyyyMMdd/<uuid>/` 建目录，逐个把远端文件写出为 `<uuid>_<原文件名>`；
3. 记录相对路径 `/profile/storage-sync/...`（供 `FileReader` 与预览拼接域名使用）；
4. 把所有 `name`、`path` 逗号拼接后调用 `createKgKnowledgeDocument`；
5. 任一步抛出异常时 `deleteImportDirectory` 清理本次目录再抛出。

因此“导入”在语义上是**先落盘、再落库**，磁盘成功而数据库失败会留下已清理的空目录，数据库成功则文件一定已就位。

### 预览与下载

- `preparePreview` 拒绝目录，把文件写到 `${profile}/storage-preview/<uuid><ext>`，每次调用前 `cleanupExpiredPreviews` 清理过期文件，返回 `/profile/storage-preview/...` 供 `kkfileview` 预览；
- `download` 对文件直接流式回写，对目录边遍历边写 `ZipOutputStream`，为 HDFS/FTP/OSS 各实现一套递归（空目录会写入一个空条目以保留结构）。

## 跨模块契约：知识文件作为抽取输入

`qknow-module-kg-api` 暴露 `IKgKnowledgeApiService`，只有两个方法：`getKgDocumentListByIds` 与 `getKgDocumentById`，返回 `KgKnowledgeDocumentRespDTO`。

实现类就是 `KgKnowledgeDocumentServiceImpl`（同时实现内部 Service 与对外 API 接口）。消费方是 `qknow-module-ext` 的非结构化抽取任务：

- 任务执行时按 `docId` 列表取回文件元数据，用配置前缀拼出本地绝对路径，`FileReader.safeReadFile` 读正文后切片送抽取；
- 任务详情与抽取文本分页接口也会调用同一接口，把文件信息与文本一起返回前端。

这条链路说明知识文件的 `path` 字段是**服务端本地路径**，第三方存储导入的文件之所以要先落盘到 `profile` 下，正是为了让这条读取路径成立。

## 面向应用的图谱接口

`AppGraphController` 挂在 `/app/graph`，共 11 个端点，注入的是 `AppGraphService` 接口，运行时由 `graph.engine` 决定注入 Neo4j 版还是 Nebula 版实现：

| 端点 | 方法 | 作用 |
| --- | --- | --- |
| `/app/graph/getGraph` | GET | 取整张子图（entities + relationships） |
| `/app/graph/getGraphPage` | GET | 顶点分页（可按 name 模糊） |
| `/app/graph/getGraphDataStatistics` | GET | 实体数、关系类型数、三元组数 |
| `/app/graph/addNode` | POST | 批量新增/更新顶点（JSON 数组） |
| `/app/graph/addTripletRel` | POST | 批量新增/编辑三元组 |
| `/app/graph/deleteNodeAttributeById` | DELETE | 删除顶点某个属性 |
| `/app/graph/updateReleaseStatus` | POST | 发布/取消发布 |
| `/app/graph/deleteNode/{id}`、`/deleteNodeByIds/{ids}` | DELETE | 删除顶点 |
| `/app/graph/deleteRelationshipById/{id}`、`/deleteRelationshipsByIds/{ids}` | DELETE | 删除关系 |

**鉴权现状**：该控制器没有任何 `@PreAuthorize`，而 `SecurityConfig` 的放行清单里只有 `/api/app/**` 而非 `/app/**`，因此这些端点要求登录（JWT）但不校验具体权限点——任何登录用户都可以调用图谱写入与删除接口。

### 查询与发布语义

`getGraph` 与 `buildQuery` 的分支是图谱读取的核心规则：

- `entityType` 为空或等于 `DynamicEntity`：只按 `release_status = PUBLISHED` 过滤，即“探索视角只看已发布”；
- 业务类型（1/2/3）：按 label 过滤，并在传入 `entityId` 时追加归属列条件（`task_id` 或 `graph_id`）。

`getGraphPage` 复用同一条件再叠加 `name` 模糊匹配与分页；返回时只取 `entities` 数组，`total` 用查询返回的总数。

发布状态由 `updateReleaseStatus` 写入：以 `entityIdName`（`task_id` / `graph_id`，`DynamicEntity` 时为空串）作为匹配条件，把 `release_status` 更新到对应 label 的全部顶点。前端在结构化/非结构化任务页发布时，会同时调用抽取任务的发布接口，两处状态需要一起翻转。

### 节点与关系的双实现差异

`AppGraphServiceImpl`（Neo4j，`matchIfMissing = true`）与 `AppGraphNebulaServiceImpl`（Nebula）保持查询条件、JSON 组装与分页语义一致，但有三处刻意差异，其中两处同时是上游缺陷的修正：

| 场景 | Neo4j 版 | Nebula 版 |
| --- | --- | --- |
| `getGraphDataStatistics` | `findAll()` 后内存统计实体数、关系类型去重数、三元组数 | `count` / `countDistinctRelationTypes` / `countTriplets` 全部下推，不拉全图 |
| `addNode` 复用已有顶点 | `entityMap.get(String id)` 查 `Map<Long, ...>`，恒为 `null`，等于永不复用 | 按 `Long` 取已有实体，`null` 时兜底为新增 |
| `addTripletRel` 的 `relationshipIds` | 把关系 id 当顶点 id 传给 `deleteNodeByIds`（错误删除顶点） | 直接忽略，仅做幂等边写入，并校验两端顶点存在 |

Nebula 版必须按 `Long` 复用标识的原因在 [图存储双引擎](dual-engine.md) 中解释：VID 由业务键派生，不复用就会在每次保存时产生重复顶点。幂等边同理——Nebula 侧边由 `(src, dst, rank, RELATED)` 唯一确定，重复写入自然收敛。

`deleteRelationshipById` / `deleteRelationshipsByIds` 在两个版本里都返回“删除成功”，但 Nebula 实现实际是 no-op + WARN（Nebula 无全局边 id），接口成功不代表数据被删除。

## 前端对接

### 图谱探索页的三个入口

同一个组件 `qknow-ui/src/views/app/graphExploration/index.vue` 被三类路由复用：

| 路由 | 来源 | 说明 |
| --- | --- | --- |
| `/kg/graph` | `router/kg/dynamic`，权限 `kg:graph:graph:list` | 图谱探索主入口，侧边栏隐藏 |
| `/app/graphExploration/2` | `router/app/public`，且在免登录白名单 | 外部/嵌入式访问 |
| 抽取结果路由 | `router/ext/public` 两个路由 | 结构化/非结构化任务的结果查看 |

`taskInfo.pageType` 取自 query，语义为 `0` 探索、`1` 结构化、`2` 非结构化、`3` 故障；返回按钮按 `pageType` 跳回 `/kg/ext/extStructTask`、`/kg/ext/unstructTask` 或 `/flt/graph`。发布/取消发布直接把 `pageType` 当 `entityType` 传给 `/app/graph/updateReleaseStatus`，并在 1/2 两种情况额外调用 `updateStructTaskPublishStatus` / `updateUnStructTaskPublishStatus`。

### 渲染与交互

画布使用 `vis-network`：`getGraph` 返回的 `entities` 被映射为节点（超长名称截断为 6 字符 + 省略号），`relationships` 用 `startId`/`endId` 映射为 `from`/`to`，两端顶点不存在的边会被丢弃。节点颜色取自 `listSchema` 返回的 schema 颜色，命中 schema 的节点 `borderWidth` 加粗以区分。

界面上的“编辑实体”“编辑三元组”分别打开 `addEntity.vue`、`addRelationship.vue`，对应 `addNode`、`addTripletRel`；文档/表格/PDF 预览用 `@vue-office/docx`、`@vue-office/excel`、`@vue-office/pdf`。

### 知识文件页与数据同步页

`views/kg/knowledge/document/index.vue` 调用 `api/kg/knowledge/document.js`（`listDocument`、`getFileTypes`、`addDocument`、`updateDocument`、`delDocument`、`kgTrackCount`），顶部“数据同步”按钮跳转到隐藏路由 `/kg/knowledge/document/storageSync`（`router/kg/public` 注册，`activeMenu` 指回文件列表）。该页调用 `api/kg/knowledge/storageSync.js`，与 `/kg/sync` 七个端点一一对应；`downloadStorageFile` 声明 `responseType: 'blob'` 以接收文件或 ZIP。

## 已知边界

- `/app/graph` 无权限点，登录即可写；对外应用如需细粒度控制，需要在网关或新增注解处补齐。
- Neo4j 版 `addNode` 的 `String`/`Long` 键不匹配使“编辑已有顶点”实际退化为新增，Nebula 版才有复用语义。
- Neo4j 版 `addTripletRel` 会误把关系 id 当顶点 id 删除，编辑三元组存在删错顶点的风险。
- `updateKgKnowledgeDocument` 的“第一条更新、其余新增”意味着前端批量编辑时无法逐条指定各自 id。
- Nebula 侧的删除关系接口为成功型 no-op，前端不能依赖返回值判断是否真的删除。
- `updateReleaseStatus` 对 `DynamicEntity`（`entityIdName` 为空串）会构造空键条件，语义未定义，实际只对 1/2/3 有意义。

## 相关页面

- [图存储双引擎](dual-engine.md) —— `GraphStore` 契约、VID 派生、引擎限制
- [知识抽取流水线](../extraction/pipeline.md) —— 抽取任务如何产出 `ExtStruck`/`ExtUnStruck` 顶点
- [前端单页应用](../frontend/spa.md) —— 路由、请求层与可视化选型
- [配置与部署](../operations/config-deploy.md) —— `profile` 目录与存储同步落地位置
