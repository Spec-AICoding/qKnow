---
type: concept
title: 知识抽取流水线
description: qKnow 的 ext 模块如何把非结构化文档与结构化数据库抽取成图上的实体关系：Redis 队列与 Quartz 调度、DeepKE 与大模型两条抽取路径、映射配置驱动的结构化建图，以及发布与双图引擎适配。
tags: [extraction, deepke, llm, structured-data, quartz, graph-store]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-c31a8811c328f44dbb7c1690
    resource: repo://bin/DeepKE/predict.py
  - id: openwiki-source-cbc85499a85a6751ecbb1899
    resource: repo://bin/DeepKE/start.sh
  - id: openwiki-source-a9a9a6377f961f4f848f1eb8
    resource: repo://qknow-framework/qknow-neo4j/src/main/java/tech/qiantong/qknow/neo4j/enums/Neo4jLabelEnum.java
  - id: openwiki-source-32115ab47e57d2da1a63556e
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/dal/dataobject/extTaskLog/ExtTaskLogDO.java
  - id: openwiki-source-817936cbf85902ad5e8609ed
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/extEnum/ExtractType.java
  - id: openwiki-source-ffe94395ed4df16d7b9e6537
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/extEnum/UnstructTypeEnums.java
  - id: openwiki-source-f6e35a6df8a755737d28a479
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/deepke/impl/DeepkeExtractionServiceImpl.java
  - id: openwiki-source-5e3f961df1b75fdcc97b9dc2
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/extStructTask/impl/ExtStructTaskServiceImpl.java
  - id: openwiki-source-db1d1f2cb3d50c29e887f024
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/extUnstructTask/impl/ExtUnstructTaskServiceImpl.java
  - id: openwiki-source-fc29f8f0c613f30aeeebc11d
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/neo4j/service/impl/ExtNebulaServiceImpl.java
  - id: openwiki-source-0cb7e2abcebb8518be77b725
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/neo4j/service/impl/ExtNeo4jServiceImpl.java
  - id: openwiki-source-c61926e0cb1ffef3d7912206
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/resources/application-ext-dev.yml
  - id: openwiki-source-aea6bf7c12c6e077d5d762fb
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/resources/application-ext-prod.yml
  - id: openwiki-source-c1707e59cfad6ccf034a2efc
    resource: repo://qknow-ui/src/api/ext/extUnstructTask/unstructTask.js
  - id: openwiki-source-406e2cfd20facc23e4a78416
    resource: repo://sql/mysql/initialization/qknow-v2.4.3.sql
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 知识抽取流水线

`qknow-module-ext` 负责把"外部数据"变成"图上的实体与关系"。它接两类输入：非结构化的文档（PDF/Word，来自知识中心）与结构化的业务库表（来自数据管理模块）。两条路径的产物最终都写进同一个图存储，靠标签区分来源——`DynamicEntity:ExtUnStruck` 与 `DynamicEntity:ExtStruck`——再由"发布"开关决定它们是否对图谱探索可见。

## 领域模型

| 表 | 职责 |
|---|---|
| `ext_datasource` | 结构化抽取要连的业务库（真实连接信息在 dm 模块，这里保存引用与展示名） |
| `ext_schema` / `ext_schema_attribute` / `ext_schema_relation` | 本体三元组：概念、概念属性、概念间关系（关系的 `relation` 就是图上边类型名） |
| `ext_struct_task` | 结构化抽取任务：绑定数据源、`updateType`（全量/增量）、`updateFrequency`（cron）、`updateStatus` |
| `ext_schema_mapping` | 表 → 概念：`tableName`、`entityNameField`（实体名取自哪列）、`primaryKey`、`entityTimeField` + `lastDateTime`（增量水位） |
| `ext_attribute_mapping` | 字段 → 概念属性 |
| `ext_relation_mapping` / `ext_relation_mapping_middle` | 外键（或中间表）→ 关系：`relation`、`relationTable`、`relationField`、`relationNameField`；中间表映射单独存 `tableField`/`relationField` |
| `ext_unstruct_task` | 非结构化抽取任务：`status`、`publishStatus` |
| `ext_unstruct_task_doc_rel` | 任务与知识中心文档的关联 |
| `ext_unstruct_task_text` | 抽中实体的原文段落（`docId`、`paragraphIndex`、`text`），用于溯源 |
| `ext_unstruct_task_relation` | 任务勾选的本体关系（决定提示词里出现哪些概念与关系） |
| `ext_task_log` / `ext_task_log_detail` | 任务级与步骤级执行日志 |

状态取值集中在 `ExtTaskStatus`：未执行 0、执行中 1、已执行 2、错误 3、队列中 4；抽取类型在 `ExtractType` 中固定为结构化 1、非结构化 2，这两个数字同时是写入图属性 `entity_type` 的值。

## 队列与调度

两条流水线都不是同步执行，而是"接口入队 + 定时任务消费"：

1. `executeExtraction` 只做校验并把任务 id `leftPush` 进 Redis 列表（非结构化 `ext_unstruck`，结构化 `ext_struck`），然后立刻返回"已放入队列"。
2. Quartz 通过 `system_job` 的 `invoke_target` 反射调用 bean 方法：`extStructTaskServiceImpl.consumeQueue()` 每分钟一次，`extUnstructTaskServiceImpl.consumeQueue()` 每 5 分钟一次。因此 `consumeQueue` 在代码里没有任何显式调用方，只能从初始化 SQL 的 `system_job` 数据中找到它的触发者。
3. 非结构化的 `consumeQueue` 还带并发控制：从系统参数 `ext.thread.concurrency` 读取目标线程数（默认 3，代码里夹紧到 1–50），当前运行数存在 Redis 键 `ext_run_model_count`，不足时继续 `leftPop`，每个任务交给 `ThreadPoolExecutor`（固定线程数、有界队列 1000、`CallerRunsPolicy`）。结构化侧每次只 `leftPop` 一个任务，串行处理。

## 非结构化抽取

### 提交与校验

`ExtUnstructTaskController.executeExtraction` → `ExtUnstructTaskServiceImpl.executeExtraction` 会拒绝三种情况：任务已发布、已在执行中、已在队列中；没有关联文档也直接返回错误。通过后把状态改成"队列中"再入队。

### DeepKE 路径

`unstruct.type != model` 时走本地 DeepKE 服务，链路是一串进程调用：

```
ExtUnstructTaskServiceImpl.execTaskByDeepKe
  → DeepkeExtractionServiceImpl.deepkeExtraction(text)
      ProcessBuilder("bash", "<项目根>/bin/DeepKE/start.sh", text)     # Windows 走 start.cmd
        → docker exec <容器ID> python -u predict.py "text='...'"
          → 输出 "抽取到的实体====>…<====抽取到的实体" 与 "抽取到的三元组====>…<====抽取到的三元组"
```

后端把 stderr 合并到 stdout，逐行过滤只保留含"抽取到的三元组"或"抽取到的实体"的行，再用字符串下标截取两段 JSON。`start.sh` 里的容器 ID 是硬编码的，换环境必须改脚本；文件读取走本地存储前缀 `dromara.x-file-storage.local-plus[0].storage-path`，按 5000 字、双换行切段后逐段调用。

### 大模型路径

`unstruct.type == model` 时走大模型，默认配置就是 `model`（`application-ext-dev.yml` / `-prod.yml` 均为 `unstruct: type: model`，尽管注释写着"type 参数请选择 deepke"）：

1. `callWord` 从任务的 `ext_unstruct_task_relation` 反查本体，拼出实体名单、关系名单；`attributeCallWord` 再把每个概念的属性名、是否必填、数据类型拼成 JSON。
2. 每个分段构造 `entityCallWord` / `relationCallWord` / `entityAttribute` / `context` 四个变量，通过 `IBotApiService.executeFlow(AiWorkflowIdEnums.TRIPLE_EXTRACTION, workspaceId, params)` 调用内置的"三元组抽取"Bot 工作流——抽取能力在这里复用 Bot 平台，而不是直连模型。
3. 分段用 `CompletableFuture` 并行跑在同一个线程池上，结果经 `resultUnstruct2` 解析、`mergeEntitiesByName` 合并同名实体，全部完成后由 `processingAndSave` 统一落库。

### 结果落库

- `ext_unstruct_task_text`：每个分段一条记录，`paragraphIndex` 在保存前从 1 顺序重排。
- 图数据：把实体/关系组装成 `ExtExtractionDO` 列表，交给 `ExtNeo4jService.insertExtractionList`。写节点用 `MERGE`，合并键是 `name + task_id + doc_id + paragraph_index + entity_type`；节点属性包含 `task_id`、`entity_type=2`、`release_status=未发布`、`doc_id`、`paragraph_index`、`confidence`、`workspace_id`，以及命中本体时的 `schema_id` 与 `text_ids`（段落溯源）。
- 关系：`relation` 为空则只建节点，`tail` 为空则不建尾节点；关系属性只写 `task_id` 与 `entity_type`。
- 重跑前会先 `deleteExtUnStruck(taskId)` 删除该任务旧结果并清空 `ext_unstruct_task_text`，所以同一任务不保留历史版本。

## 结构化抽取

### 映射配置

结构化抽取不靠提示词，而靠"映射四件套"把库表翻译成图：`ext_schema_mapping` 决定一张表对应哪个概念、实体名取哪列、主键是哪列、增量用哪个时间列；`ext_attribute_mapping` 决定列 → 属性；`ext_relation_mapping` 决定外键列指向的目标表/目标名列，以及生成的关系名；中间表关系用 `ext_relation_mapping_middle` 记录两侧字段。`getInfo` 会把任务、表映射、概念映射、属性映射、关系映射与中间表数据一次性组装给前端配置页。

### 执行流程

`execStructTaskInternal(taskId, isIncrement)`：

1. 全量模式先 `deleteExtStruck(taskId)`；增量模式先 `findByAttributes("task_id", taskId)` 把已有实体按 `tableName_name` 装进内存做去重基线。
2. 通过 `IDmDatasourceApiService` 拿到数据源，用 `DataSourceFactory` 创建 `DbQuery`（按数据库类型适配）并 `valid()` 校验连通。
3. 逐张表处理：有 `relationMapping` 的表走多表关联查询，没有的走 `processSingleTable`——拼 `SELECT * FROM <table>`，增量时追加 `<entityTimeField> > lastDateTime`，以 `PAGE_SIZE = 50` 循环分页直到末页。
4. 每行数据用 `entityNameField` 与 `primaryKey` 做空值过滤，再按 `tableName_name` 去重（增量还要跳过 `existingMap` 中已存在的），然后 `createDynamicEntity` 生成 `DynamicEntity`，写入 `table_name`、`primary_key_data`、`task_id`、`entity_type=1` 等属性。
5. 关系用 `buildRelation` 组装：合并键固定为 `table_name + primary_key_data + task_id`（`createEntityUpsertWrapper`），保证重复执行不产生重复顶点。
6. 保存阶段先 `graphStore.saveAll(entities)`，再对每条关系 `graphStore.mergeRelationship(...)`；结束后把任务状态置为"已执行"。

### 增量调度

任务保存时如果 `updateType` 是增量或全量且 `updateFrequency` 是合法 cron，`scheduleTask` 会向 Quartz 注册一条 `invoke_target` 为 `extStructTaskServiceImpl.getExtStructTaskIncrementUpdate(<id>)` 或 `getExtStructTaskFullUpdate(<id>)` 的作业，并发策略为禁止并发（`FORBID`）、misfire 忽略。应用启动时 `@PostConstruct init()` 会扫描所有"已执行 + 更新开启 + cron 合法"的结构化任务补注册。

## 发布与图谱可见性

抽取结果默认是"未发布"的，图上节点带有 `release_status` 属性。两条发布入口（`releaseByTaskId` / `cancelReleaseByTaskId`）做的事一样：

1. 更新 MySQL 中任务的 `publishStatus`；
2. 调 `updateByTaskIdAndExtractType(taskId, extractType, releaseStatus)`，按标签 + `task_id` 批量改图上所有节点与关系的 `release_status`。

`getExtractionAllData()` 只返回 `release_status = 已发布` 的节点与关系，前端"图谱探索"用的就是它（`qknow-ui/src/api/ext/extUnstructTask/unstructTask.js` 里注释写着"图谱探索暂用"）。也就是说：**抽取不会自动进知识图谱，发布才是那道闸门。**

## 任务日志

`ExtTaskLogService.startInvoke(workspaceId, taskId, name, ExtTaskTypeEnum)` 开一条任务日志，过程中的关键节点用 `recordStep(logId, "...")` 追加明细，结束用 `endInvoke(logId, ExtLogStatusEnum.SUCCESS|FAIL, errorMsg)` 收尾。日志在 `ext_task_log`（任务级：状态、开始/结束时间、错误信息）与 `ext_task_log_detail`（步骤级）两张表，前端 `views/ext/extTaskLog` 直接查这两张表排障。

## 双图引擎适配

抽取消除了对 Neo4j 驱动的直接依赖，改为面向 `ExtNeo4jService`（名字是历史遗留，接口其实与引擎无关）：

- `ExtNeo4jServiceImpl`：`@ConditionalOnProperty(name = "graph.engine", havingValue = "neo4j", matchIfMissing = true)`，内部走 `DynamicRepository` 与 `Neo4jClient`。
- `ExtNebulaServiceImpl`：`@ConditionalOnProperty(name = "graph.engine", havingValue = "nebula")`，内部走 `GraphStore`，并按 `entity_type` 显式映射到登记过的 Tag（结构化 → `ExtStruck`，非结构化 → `ExtUnStruck`）。

结构化写入侧已经统一改为 `GraphStore`（`saveAll` / `mergeRelationship` / `findByAttributes`），所以切换引擎时业务代码不变；差异集中在删除语义上——Nebula 模式不支持按 id 删除单条关系，相关方法退化为成功语义的空操作。

## 已知边界

- **属性抽取未接线**：`cover2GraphProperties` 解析了模型返回的"属性"字段后直接返回空 Map，因此非结构化抽取目前只产实体与关系，本体属性不会写进节点。
- **遗留标签不一致**：`deleteNodeAttribute` 与 `updateRelationship` 仍用 `MATCH (n:ExtExtraction)`，而实际写入的标签是 `DynamicEntity:ExtStruck` / `DynamicEntity:ExtUnStruck`，这两条老 Cypher 命中不到任何节点；相对地 `updateNodeAttribute` 已改用 `STRUCTURED` 标签。
- **DeepKE 依赖宿主机 Docker**：抽取服务不是 HTTP 调用，而是执行 `docker exec`，容器 ID 硬编码在 `bin/DeepKE/start.sh`、`start.cmd`，推理结果靠 stdout 文本标记解析，任何打印格式变化都会导致解析失败。
- **队列无重试**：任务失败只置 `status=ERROR` 并写日志，不会自动重新入队；`consumeQueue` 每次也只处理有限个任务，堆积只能靠下一轮调度消化。

## 关键类索引

| 关注点 | 位置 |
|---|---|
| 非结构化任务与两条抽取路径 | `service/extUnstructTask/impl/ExtUnstructTaskServiceImpl` |
| 结构化任务与增量调度 | `service/extStructTask/impl/ExtStructTaskServiceImpl` |
| DeepKE 进程调用 | `service/deepke/impl/DeepkeExtractionServiceImpl` |
| 图写入/发布/删除 | `service/neo4j/service/impl/{ExtNeo4jServiceImpl,ExtNebulaServiceImpl}` |
| 任务日志 | `service/extTaskLog/impl/{ExtTaskLogServiceImpl,ExtTaskLogDetailServiceImpl}` |
| 数据源查询适配 | `qknow-framework/qknow-common` 的 `common.database`（`DbQuery`/`DataSourceFactory`） |
| 前端任务与结果页 | `qknow-ui/src/views/ext/{extUnstructTask,extStructTask,extractResults}` |

## 相关页面

- [双图引擎](../graph/dual-engine.md)：`GraphStore` 契约与两套实现的装配规则
- [知识图谱](../graph/knowledge-graph.md)：发布后的实体关系如何被图谱侧消费
- [Bot 构建平台](../bot/bot-platform.md)：`TRIPLE_EXTRACTION` 内置工作流与 `IBotApiService`
- [知识中心与 RAG](../knowledge/kmc-rag.md)：非结构化任务的文档来源
