---
type: concept
title: 模型接入与 AI 能力
description: qKnow 的模型接入层如何以"平台 + 模型类型"建模模型市场，并通过 Spring AI 把不同厂商的对话/向量模型封装成可被 RAG 与 Bot 复用的服务。
tags: [ai, spring-ai, model-market, weaviate, embedding]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-e81c4bb981fa9dc05010983f
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/config/WeaviateConfig.java
  - id: openwiki-source-93e9068fddff6241222fb377
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/enums/model/AiModelTypeEnum.java
  - id: openwiki-source-ad0d1f80f2c108ce96cb5242
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/enums/model/AiPlatformEnum.java
  - id: openwiki-source-e8568c1af69206bf7cd14110
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/service/impl/ChatClientServiceImpl.java
  - id: openwiki-source-7492a0f14871a6a206d39c8e
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/service/impl/ChatModelServiceImpl.java
  - id: openwiki-source-a5494dcc66dc89c9a7d74ba7
    resource: repo://qknow-framework/qknow-ai/src/main/java/tech/qiantong/qknow/ai/service/impl/VectorStoreServiceImpl.java
  - id: openwiki-source-646f8c5cb1e40b5591fff52d
    resource: repo://qknow-module-ai/qknow-module-ai-biz/src/main/java/tech/qiantong/qknow/module/ai/controller/admin/modelMarket/AiModelController.java
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 模型接入与 AI 能力

qKnow 把"用哪个大模型"从业务代码里抽出来，变成一份可管理的模型清单：`qknow-module-ai` 负责模型与 API Key 的登记、启停和按平台查询模型字典；`qknow-framework/qknow-ai` 负责把这些登记项翻译成 Spring AI 的 `ChatModel`、`ChatClient`、`EmbeddingModel` 与 `VectorStore`。知识库 RAG 和 Bot 运行时都只依赖这层封装，不直接接触任何厂商 SDK。

## 两层职责

| 层 | 位置 | 职责 |
|---|---|---|
| 模型市场（业务层） | `qknow-module-ai-biz` | 维护模型与 API Key 记录、模型字典、启用状态；对外暴露 `/ai/model` 等接口 |
| AI 基础设施（框架层） | `qknow-framework/qknow-ai` | 按平台构造 ChatModel / ChatClient、Embedding、Weaviate 向量库连接，提供切分器等 RAG 组件 |

模型市场不是"模型代理"，它只保存元数据与凭据；真正的推理客户端在框架层按需即时构建，因此同一进程内可以同时服务多个平台、多个 API Key。

## 模型市场：平台与类型

模型由两个枚举共同描述：

- `AiPlatformEnum` 列出国内外平台（通义、文心、DeepSeek、智谱、星火、豆包、混元、硅基流动、MiniMax、Moonshot、百川、OpenAI、AzureOpenAI、Anthropic、Gemini、Ollama 等），每个平台带平台标识、展示名、标签、描述与 OpenAI 兼容基础地址，并提供 `validatePlatform` 做严格校验——非法平台名直接抛异常，不会静默回退。
- `AiModelTypeEnum` 把模型分为对话、图片、语音、视频、向量、重排序六类，模型字典查询按类型过滤（例如 `getChatModelDict` 只取对话类模型）。

`AiModelController` 提供新增/删除模型、切换启用状态、分页查询与模型字典接口，写操作受 `ai:modelMarket:key:edit` 权限点保护；`AiApiKeyController` 管理平台凭据。前端 `views/ai/modelMarket` 以卡片形式展示平台、`views/ai/myModel` 展示已接入模型，API 封装在 `api/ai/modelMarket/key.js` 与 `model.js`。

## 从登记项到 ChatClient

调用链很短，但边界清晰：

```
业务代码
  └─ IChatClientService.getChatClient(platform, baseUrl, apiKey, modelName)
        └─ IChatModelService.getChatModel(...)
              └─ ChatModelServiceImpl：按 AiPlatformEnum 分支构造具体 ChatModel
                    └─ ChatClient.builder(chatModel).build()
```

`ChatModelServiceImpl` 目前真正实现的分支只有四个平台：OpenAI（按 OpenAI 规范自建 `OpenAiApi`，并显式把 WebClient 固定到 HTTP/1.1）、通义（DashScope）、Ollama（本地/自建地址）、DeepSeek。其它枚举值会抛出"暂时不支持该平台"的 `ServiceException`。这意味着枚举是"可用平台清单"，而实际能力以 `ChatModelServiceImpl` 的 switch 为准——新增平台的落点就是这个 switch 加一个构造方法。

所有平台分支都会校验必要字段（baseUrl/apiKey/modelName 视平台而定），缺失时统一抛业务异常，避免把半成品客户端交给上层。

## 向量侧：Embedding 与 Weaviate

RAG 的向量能力分两块：

1. `EmbeddingServiceImpl` 负责按所选向量模型拿到 `EmbeddingModel`；
2. `VectorStoreServiceImpl` 用 `WeaviateClient` + `EmbeddingModel` 构建 `WeaviateVectorStore`，并把 `knowledgeBaseId`、`documentId`、`segmentId` 注册为可过滤的元数据字段——知识库检索时按知识库/文档/分段过滤，而不是全库扫描。

`WeaviateConfig` 从 `weaviate.scheme`、`weaviate.host`、`weaviate.apiKey` 构建单例客户端：apiKey 非空时加 `Authorization: Bearer`，为空则匿名连接。集合名由 `weaviate.className` 指定（默认 `SpringAiWeaviate`，要求大驼峰）。注意当前 `application-ai-dev.yml` 中保留了开发环境的明文连接信息，生产部署应改为环境变量注入。

## 与 RAG、Bot 的关系

- 知识库：文档分段后用被选中的向量模型写入 Weaviate，召回时用同一模型编码问题，并按元数据过滤。
- Bot/Agent：对话模型经 `ChatClient` 注入运行时，Bot 只引用"模型记录"，切换模型不需要改代码。
- 抽取/其它 AI 场景：共用 `LlmUtils`、提示词枚举与参数抽取工具，避免各自拼装请求。

因此"模型市场"是配置面，"framework/qknow-ai"是能力面：前者决定有哪些模型可用，后者决定这些模型如何被调用。

## 扩展与排障要点

- 新增平台：扩展 `AiPlatformEnum` + `ChatModelServiceImpl` 分支；如果平台兼容 OpenAI 规范，可直接复用 OpenAI 构造路径并给出 baseUrl。
- 新增模型类型：扩展 `AiModelTypeEnum`，并检查模型字典与前端类型下拉的映射。
- 调用报"暂时不支持该平台"：说明枚举里有、switch 里没有，属于未实现而非配置错误。
- 向量检索结果为空但数据已写入：优先核对 `weaviate.className` 是否与写入时一致，以及 metadata 过滤字段是否匹配。
