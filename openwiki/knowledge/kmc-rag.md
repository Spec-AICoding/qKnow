---
type: 业务模块说明
title: 知识中心与 RAG
description: kmc 模块的知识库、文档、分段与召回日志管理，MySQL、Lucene 全文索引与 Weaviate 向量库三存储协同的索引管线，以及向量检索/全文检索/混合检索与 rerank 组成的召回闭环，并对外供 Bot 以工具形式调用。
tags: [kmc, rag, weaviate, lucene, hybrid-search, segment]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-e81c4bb981fa9dc05010983f
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/config/WeaviateConfig.java
  - id: openwiki-source-f8962f2e9b99f9df7423082e
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/constant/WeaviateConstant.java
  - id: openwiki-source-a5494dcc66dc89c9a7d74ba7
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/service/impl/VectorStoreServiceImpl.java
  - id: openwiki-source-94ab458eae3f87f25b9c3414
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/transformer/ContinuousWhitespaceEnricher.java
  - id: openwiki-source-c5e9624a16f3226c9c775eb6
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/transformer/GeneralSplitter.java
  - id: openwiki-source-a8d72242a0b5d5447f90f421
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/transformer/QuestionAnswerEnricher.java
  - id: openwiki-source-f85f00de8d95f2cbc3193c7e
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/transformer/RemoveUrlAndEmailEnricher.java
  - id: openwiki-source-d65ddd7af0330ae9864a296e
    resource: repo://qknow-framework/qknow-ai/src/main/resources/application-ai-dev.yml
  - id: openwiki-source-699a183d5c3a5cfbd03cb0d6
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/tool/function/SearchKnowledgeTool.java
  - id: openwiki-source-703306e6ff58a72447862ab1
    resource: repo://qknow-module-kmc/qknow-module-kmc-api/src/main/java/tech/qiantong/qknow/module/kmc/api/service/IKmcApiService.java
  - id: openwiki-source-52724ad39d754bef0ce6c1f2
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/api/KmcApiServiceImpl.java
  - id: openwiki-source-27437e4856946c301df3887b
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/controller/admin/knowledgeBase/KmcKnowledgeBaseController.java
  - id: openwiki-source-3277d2c80e78cbd7bf52dff6
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/controller/admin/sync/KmcSyncController.java
  - id: openwiki-source-bb8d0eb60632638d61dc9d5b
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/dal/dataobject/document/enums/DocumentSyncStatus.java
  - id: openwiki-source-4e8114a96bc6fb966541ddf6
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/dal/dataobject/document/KmcDocumentDO.java
  - id: openwiki-source-e3b81ea21f03ac09727f3c4b
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/dal/dataobject/knowledgeBase/KmcKnowledgeBaseDO.java
  - id: openwiki-source-e18a972098bfec3e52aaa9b1
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/dal/dataobject/knowledgeSegment/KmcDocumentSegmentDO.java
  - id: openwiki-source-b151a57e364ffc84e36fbfd4
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/service/kmcDocument/impl/KmcDocumentServiceImpl.java
  - id: openwiki-source-7fd4d34760932fd3d6285576
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/service/knowledgeBase/impl/KmcKnowledgeBaseServiceImpl.java
  - id: openwiki-source-b38a948558b2c4d522f43a9f
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/service/knowledgeSegment/impl/KmcDocumentSegmentServiceImpl.java
  - id: openwiki-source-3a4f656926e2368c20835067
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/service/sync/impl/KmcSyncServiceImpl.java
  - id: openwiki-source-9b8e0e962348f50f74562c5b
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/service/sync/impl/LuceneServiceImpl.java
  - id: openwiki-source-d2fe118fbc621ee1f4640684
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/resources/application-kmc-dev.yml
  - id: openwiki-source-4ccea449a4d3c1bd7e5978c8
    resource: repo://qknow-ui/src/views/kmc/knowledgeBase/components/recall.vue
  - id: openwiki-source-397ab2bdb2218df39a4b4044
    resource: repo://qknow-ui/src/views/kmc/knowledgeBase/index.vue
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 知识中心与 RAG

本页描述 qKnow 的检索增强（RAG）主链路：文档如何进入知识库、如何被切分并写入两套索引、检索时如何在三类策略间选择，以及检索能力如何被 Bot 以工具形式消费。

## 职责与对象

`qknow-module-kmc` 管理五类业务对象：

| 对象 | 数据表 | 说明 |
| --- | --- | --- |
| 知识库 | `kmc_knowledge_base` | 检索配置的载体：嵌入模型、检索方式、TopK、阈值、rerank、权重 |
| 知识文件 | `kmc_knowledge_document` | 文件元数据 + 切分参数 + 同步状态 |
| 文件分段 | `kmc_document_segment` | 切分产物，同时是两套索引的写入单位 |
| 文件操作日志 | `kmc_document_log` | 浏览/下载等埋点 |
| 召回日志 | `kmc_knowledge_recall_log` | 每次检索的查询语句落库 |

知识库的检索行为几乎全部由配置字段决定：`searchMethod`（`semantic_search` / `full_text_search` / `hybrid_search`）、`embeddingModel` + `embeddingModelProvider`、`topK`、`scoreThresholdEnabled` + `scoreThreshold`、`rerankingEnable` + `rerankingMode` + `rerankingModelName`/`rerankingProviderName`、`keywordWeight` + `vectorWeight`。

文档侧则携带切分参数：`separator`（分段标识，正则）、`maxTokens`（分块最大长度）、`chunkOverlap`（重叠长度）、`removeExtraSpaces`、`removeUrlsEmails`、`jsonStyle`、`docForm`、`fileType`，以及同步状态 `syncStatus`（0 待同步 / 1 同步中 / 2 成功 / 3 失败）。

## 三存储分工

RAG 数据被同时写入三种存储，职责不同：

| 存储 | 内容 | 写入触发 |
| --- | --- | --- |
| MySQL | 分段的正文、位置、答案、`qmSegmentId` | 总是写入 |
| Lucene | `content` 全文索引 + `knowledgeBaseId`/`documentId`/`segmentId`/`documentName`/`answer` 存储字段 | 总是写入 |
| Weaviate | 分段正文的向量 + 四个 metadata 字段 | 仅知识库 `indexingTechnique = high_quality` 时写入 |

因此 `indexingTechnique` 是"走不走向量"的开关：非 `high_quality` 的知识库只有全文检索能力，向量检索对它返回空。这一判断在保存与删除两侧都做了守卫（删除时非 `high_quality` 直接 return）。

Lucene 索引目录由 `lucene.indexPath` 配置，开发态默认相对目录 `indexDir`（项目根下可见）。所有 Lucene 写操作都是"打开 `FSDirectory` → `IndexWriter` → 写 → 关闭"的短连接模式，没有常驻 writer。

## 索引管线：从文件到分段

### 触发点

新增与修改知识文件都会立即触发同步，入口是 `KmcDocumentServiceImpl`：

- `createKmcDocument`：`name`/`path` 同样是逗号拼接的批量约定；逐个文件用 `FileReader.safeReadFile` 预读，读不出内容直接抛"请上传有效内容的文件"；`insertBatch` 后对每条调用 `syncToCreate`；
- `updateKmcDocument`：先把 `separator` 中的真实换行转义为 `\\n`，再第一条 `syncToUpdate`、其余作为新记录插入并 `syncToCreate`；
- `removeKmcDocument`：删除前逐条 `syncToRemove`。

`syncToRemove` 的顺序是先删 Lucene 索引，再按 `syncStatus` 决定是否删向量——若文档本身是 `ERROR` 状态（解析失败、可能根本没写入过向量），跳过向量删除，避免因模型未配置导致删除报错。

### 分段与清洗

真正的切分在 `KmcSyncServiceImpl` 中完成，链路为：

1. 用 `FileReader.safeReadFile` 把文件转成一个 Spring AI `Document`；
2. 若 `removeExtraSpaces`，应用 `ContinuousWhitespaceEnricher`（把连续空格/换行/制表符/回车压成单个，空文本段直接丢弃）；
3. 若 `removeUrlsEmails`，应用 `RemoveUrlAndEmailEnricher`（正则删除邮箱与 http/https/www 链接）；
4. 用 `GeneralSplitter(separator, maxTokens, chunkOverlap)` 切分：先按正则分段并 trim 丢空段，单段超过 `maxTokens` 时按定长硬切，最后按 `chunkOverlap` 做前后文拼接。

`GeneralSplitter` 的重叠拼接是按字符数截取的近似实现（`overlapLast` + 当前段 + `overlapFirst`），并不是按 token 计算；`splitByLength` 中 `setOverlap` 会访问 `chunkList.get(1)`，当超长文本被切成单块时会越界，这是一个只在小输入下才可能触发的边界问题。

`QuestionAnswerEnricher`（用大模型为每段生成问题、把答案写入 metadata）实现于同一包，但 kmc 的同步链路并未引用它，当前属于未接入能力。

### JSON/JSONL 的 QA 流式导入

`fileType` 为 `json` 的文档不走切分管线，而是按 `jsonStyle` 选择结构体（`Alpaca` / `ShareGPT` / 其它走 `MultilingualThinking`），逐条解析为分段并流式写入：`.json` 用 `JSONReader` 以数组游标读取，`.jsonl` 按行 `parseObject`。每条记录 `toKmcDocumentSegmentDO(index)` 后立即调用 `createKmcDocumentSegment(vectorStore, ...)`，因此内存占用与文件大小解耦。

### 三写与顺序

`saveSegment` 固定三步步进：

1. `save2sql`：先按 `documentId` 删除旧分段、再 `saveBatch` 新分段，返回 `qmSegmentId → 分段主键` 的映射（Lucene 与 Weaviate 都要用这个主键做 metadata）；
2. `luceneService.saveAiDocumentBatch`：按 `documentId` 先删后加；
3. 仅 `high_quality`：`save2VectorStore`，把映射里的分段 id 写进 metadata。

`save2VectorStore` 的顺序与注释相反于直觉——**先插入、再删除旧向量**。原因写在代码注释里：先插入可让 Weaviate 自动创建 Schema，规避首次写入时的 `no graphql provider`；删除失败只打 WARN 不中断，因此"先插后删"在极端情况下可能残留旧向量。向量写入按 5 条一批 `Lists.partition`，避免单次请求过大。

分段维度的增删改也遵守同一模式：新增先写 MySQL、再按 `high_quality` 写向量、最后写 Lucene；修改是"先删该 segmentId 的向量再重新 add"；删除时非 `high_quality` 知识库直接跳过向量操作。

## Weaviate 接入

`WeaviateConfig` 用 `weaviate.scheme` / `weaviate.host` / `weaviate.apiKey` 构造单例 `WeaviateClient`；`apiKey` 去空白后非空才注入 `Authorization: Bearer` 头，因此自建无鉴权的 Weaviate 可以不配 key。

`VectorStoreServiceImpl.getVectorStore(EmbeddingModel)` 每次调用都新建一个 `WeaviateVectorStore`：

- `objectClass` 取 `weaviate.className`，默认 `SpringAiWeaviate`（注释强调必须大驼峰，Weaviate 类名规则所致）；
- 一致性级别固定 `QUORUM`；
- 通过 `filterMetadataFields` 显式声明三个 **number** 类型可过滤字段：`kmc_knowledgeBase_id`、`kmc_document_id`、`kmc_segment_id`。未声明的字段不能用于 filter，这就是"知识库过滤""按文档删向量"能生效的前提。

四个 metadata 常量集中在 `WeaviateConstant`：`kmc_knowledgeBase_id`、`kmc_document_id`、`kmc_document_name`、`kmc_segment_id`。其中 `document_name` 只做存储不做过滤，因此没有出现在 filter 字段列表里。若文档是 QA 形态（`docForm = qa_model`），metadata 会额外带 `answer`。

嵌入模型不是全局单例，而是按知识库配置动态获取：`aiModelService.getEmbeddingModel(providerId, modelName)`。因此同一进程内不同知识库可以用不同向量模型，但这也意味着**向量维度由知识库首次写入时决定**，切换模型不会自动重建已有向量。

## 召回闭环

### 入口与日志

`POST /kmc/knowledgeBase/recallTest` 是召回测试入口（该端点未声明 `@PreAuthorize`）。`recallTest` 做的第一件事是写一条 `kmc_knowledge_recall_log`（workspace、knowledgeId、query），随后按 `searchMethod` 分流。

### 三种检索

- **向量检索** `semanticSearch`：用 `FilterExpressionBuilder.eq(knowledgeBaseId)` 限定知识库，`topK` 直接取配置；若开启 rerank 则先放大到 **200** 再交给 rerank 收敛；`scoreThresholdEnabled` 时把阈值传给 `SearchRequest.similarityThreshold`。
- **全文检索** `fullTextSearch`：打开 `indexPath` 下的 Lucene 目录，`StandardAnalyzer` + `MultiFieldQueryParser` 只解析 `content` 字段，并与 `knowledgeBaseId` 的 `TermQuery` 以 `MUST` 组合；阈值过滤是在拿到 Lucene 原始 score 后逐条比较，而不是查询期过滤。
- **混合检索** `hybridSearch`：用固定 3 线程的线程池并行跑上面两路（核心=最大=3，队列 1000，拒绝策略 `CallerRunsPolicy`），再按 `rerankingMode` 合并：
  - `weighted_score`：各结果分数乘以 `vectorWeight` / `keywordWeight` 后按分段 id 去重累加，再阈值过滤 + 排序 + 截断 topK；
  - `reranking_model`：两路结果直接合并后交给 rerank 模型。

注意 `hybridSearch` 里任一分支抛异常都会被 `printStackTrace` 吞掉并把结果置空，检索会退化为单路或空结果而不报错。

### rerank

`reRank` 使用 `DashScopeRerankModel`（`aiModelService.getRerankModel(providerId, modelName)`），把原始文档列表送入 `RerankRequest`，取回带分数的结果后按分数降序并截断 `topK`。阈值过滤同样在排序前逐条判断。

单路检索（非混合）在 `rerankingEnable` 时也会走同一个 `reRank`，即 rerank 与检索方式正交。

### 结果归一

两条检索链路的返回都归一到 Spring AI `Document`：Lucene 文档通过 `luceneDocument2ai` 把存储字段搬回 metadata 并带上 `score`；向量结果本身已是 `Document`。最终 `aiDocument2vo` 统一转成 `RetrieveResultRespVO`。

## 对外契约与 Bot 集成

`qknow-module-kmc-api` 的 `IKmcApiService` 提供文档查询、知识库查询、分类树与 `recallTest(knowledgeId, query)`。实现类 `KmcApiServiceImpl` 把 `recallTest` 委托给 `IKmcKnowledgeBaseService.search`，再把 `RetrieveResultRespVO` 逐字段复制成第三方（Dify 风格）的 `RetrieveResult`。

消费方在 `qknow-module-kb`：

- `SearchKnowledgeTool` 实现 Spring AI 的 `Tool`，`apply` 内调用 `kmcApiService.recallTest(knowledgeId, query)`，把结果序列化为 JSON 返回；命中为空时返回"知识库中没有找到 … 的相关信息!"。这使"知识库检索"对 Agent 而言只是一个普通工具调用，模型可自行决定何时检索。
- `KbAgentConfigController` / `KbAgentConfigServiceImpl` 通过 `getKnowledgeBaseByIds` 把 Agent 关联的知识库展开成详情返回前端。

## 同步状态与后台补偿

文档同步是"写库即触发"的同步调用，没有独立 MQ。为了避免触发失败后数据长期悬挂，`KmcSyncServiceImpl.updateResult` 提供了一个可被定时任务调用的补偿入口：扫描 `syncStatus = IN` 的文档，跳过已删除/禁用的知识库，重新读文件、清洗、切分并写索引，成功后回写 `segmentNum` 与 `SUCCESS`，失败置 `ERROR`。

该方法带 `@SuppressWarnings("unused")` 且没有 `@Override`，说明它靠外部调度（Quartz 任务或手工调用）驱动，而非接口暴露。

## 第三方存储同步

kmc 侧有一套与 `qknow-module-kg` 同构的第三方存储同步：`KmcSyncController` 在 `/kmc/sync` 下提供 `testConnection`、`fileTree`、`fileList`、`filePreview`、`fileDownload`、`resolveCandidates`、`importDocuments`，权限点为 `kmcDocument:kmcDocument:document:list`（导入用 `document:add`），服务实现 `KmcStorageBrowserService`（925 行）。区别在于导入的目标是知识库文档并直接触发向量化，而非仅登记元数据。

## 前端入口

`qknow-ui/src/views/kmc` 按四个子域组织：

| 页面 | 关键交互 |
| --- | --- |
| `knowledgeBase/index.vue` | 知识库卡片列表；`indexingTechnique` 为 `high_quality` 时在编辑态被禁用（不允许降级） |
| `knowledgeBase/components/recall.vue` | 召回测试面板，可在 `semantic_search` / `full_text_search` / `hybrid_search` 三种模式间切换，默认 `hybrid_search`；混合模式下可配权重或 rerank |
| `knowledgeBase/components/` | `settings.vue` 切分与索引参数、`roleTable.vue` 角色授权、`recallLog.vue` 召回历史 |
| `kmcDocument/index.vue` + `storageSync/` | 文档列表、分片上传与第三方存储同步 |
| `knowledgeSegment/index.vue` + `detail/` | 分段查看与编辑 |
| `kmcCategory/index.vue` | 知识库内的分类维护 |

API 层对应 `api/kmc/{kmcDocument,knowledgeBase,knowledgeSegment,storageSync,kmcDocumentLog}`，其中知识库 12 个、文档 13 个、分段 10 个请求函数。

## 已知边界

- 非 `high_quality` 知识库没有向量数据，`semantic_search` 对其必然返回空；混合检索会因此退化为纯全文。
- 切换知识库的嵌入模型不会重建历史向量，维度不一致时向量检索可能报错或被 Weaviate 拒绝。
- `hybridSearch` 吞掉了两路检索的异常，故障表现为"结果变少"而非报错。
- `save2VectorStore` 先插后删，删除失败只 WARN，可能残留旧向量。
- `GeneralSplitter` 的重叠按字符截取，和 `maxTokens` 的 token 语义并不严格一致。
- `recallTest` 端点缺少 `@PreAuthorize`，登录用户即可对任意知识库发起检索并写入召回日志。
- `QuestionAnswerEnricher` 未被 kmc 链路引用，QA 生成能力目前只有 JSON 导入路径（依赖文件自带 question/answer）生效。

## 相关页面

- [模型网关与 Spring AI 接入](../ai/model-gateway.md) —— `aiModelService` 如何按 provider 解析 Embedding/Rerank 模型
- [Bot 与 Agent 编排](../bot/bot-platform.md) —— `SearchKnowledgeTool` 如何被挂载到 Agent
- [前端单页应用](../frontend/spa.md) —— kmc 路由与请求层
- [知识图谱业务](../graph/knowledge-graph.md) —— 另一条"知识文件 → 图谱"的消费链路
