---
type: concept
title: Bot 构建平台
description: qKnow 的 kb 模块如何用 Bot、Flow 编排、Agent 运行时、工具、MCP、Skills 与 codeNative 构建可执行的智能体，以及运行记录与 API Key 机制。
tags: [bot, agent, workflow, mcp, skills, runtime]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-db1d1f2cb3d50c29e887f024
    resource: repo://qknow-module-ext/qknow-module-ext-biz/src/main/java/tech/qiantong/qknow/module/ext/service/extUnstructTask/impl/ExtUnstructTaskServiceImpl.java
  - id: openwiki-source-59eb84485b93ae00ca278107
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/api/BotApiServiceImpl.java
  - id: openwiki-source-0dc4c5654cabd07f0ee87a84
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/controller/admin/bot/KbBotApikeyController.java
  - id: openwiki-source-a6da7fc8dacf4fb2a569f192
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/controller/admin/flow/KbFlowController.java
  - id: openwiki-source-7bc2c18089f0a4c0842b8baf
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/controller/admin/runtime/KbRuntimeController.java
  - id: openwiki-source-e47f0c125953d178b82030fc
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/dataobject/agent/KbAgentConfigDO.java
  - id: openwiki-source-01a8e79a48a0d0307a5f0693
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/dataobject/codeNative/KbCodeNativeDO.java
  - id: openwiki-source-861078f96e829a9fa1ae1611
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/dataobject/flow/KbFlowEdgeDO.java
  - id: openwiki-source-99976f05b42cc3043d7461ee
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/dataobject/flow/KbFlowNodeDO.java
  - id: openwiki-source-11f6c3ec05c3442fcb66cb7f
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/dataobject/runtime/KbRuntimeDO.java
  - id: openwiki-source-ba40d344984c4c03f8320b79
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/dataobject/runtime/KbRuntimeNodeDO.java
  - id: openwiki-source-da47082a6f677299fcf22bae
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/dataobject/tool/KbToolMethodDO.java
  - id: openwiki-source-3913269142122f2de08a9b31
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/enums/BotTypeEnums.java
  - id: openwiki-source-611d744f073cdb9560c11bdf
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/dal/enums/FlowNodeTypeEnums.java
  - id: openwiki-source-894ce5c7c857e1aa6ad2fd80
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/agent/impl/KbAgentConfigServiceImpl.java
  - id: openwiki-source-db97a0b23e27e4d1aad28244
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/bot/impl/KbBotApikeyServiceImpl.java
  - id: openwiki-source-ef19f765e525a230f54f9094
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/bot/impl/KbBotServiceImpl.java
  - id: openwiki-source-0795522460234efa1ec84c3d
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/codeNative/impl/KbCodeNativeServiceImpl.java
  - id: openwiki-source-44ac14adf9a26b0be8d4d682
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/flow/bo/BaseNodeBO.java
  - id: openwiki-source-02ed5cf3a0bec3bb99003bff
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/flow/bo/LLMNodeBO.java
  - id: openwiki-source-be9b22951a7ba22a22a54101
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/flow/bo/ReplyNodeBO.java
  - id: openwiki-source-de33c0d6e28353dd317c1cb7
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/flow/bo/StartNodeBO.java
  - id: openwiki-source-f317ae78ff20c9709c419fa0
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/flow/factory/NodeFactory.java
  - id: openwiki-source-c6b7192010dd17ba60b151e8
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/flow/impl/KbFlowServiceImpl.java
  - id: openwiki-source-ac0ecf7e68f3e9693f28c578
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/mcp/impl/KbMcpConfigServiceImpl.java
  - id: openwiki-source-55c114507b8ec53715a795a8
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/skills/impl/KbSkillsServiceImpl.java
  - id: openwiki-source-f9a80fc8ed1615224fbd2238
    resource: repo://qknow-module-kb/qknow-module-kb-biz/src/main/java/tech/qiantong/qknow/module/kb/service/tool/impl/KbToolServiceImpl.java
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# Bot 构建平台

`qknow-module-kb` 不是"知识库"，而是 qKnow 的**智能体构建与运行平台**：用户在这里创建 Bot，为它编排工作流或配置 Agent，挂载知识库、工具、MCP 服务与 Skills，然后通过流式接口或内部 API 执行。知识本身由 `kmc`（知识中心）和 `kg`（知识图谱）提供，kb 只负责"怎么用"。

## 能力地图

| 子域 | 数据表 | 职责 |
|---|---|---|
| `bot` | `kb_bot`、`kb_bot_apikey` | Bot 主体与访问密钥 |
| `flow` | `kb_flow_node`、`kb_flow_edge` | 可视化工作流编排（节点 + 边） |
| `runtime` | `kb_runtime`、`kb_runtime_node` | 运行记录与逐节点执行日志 |
| `agent` | `kb_agent_config` | Agent 型 Bot 的模型、提示词与资源绑定 |
| `tool` | `kb_tool`、`kb_tool_method`、`kb_tool_category` | 自定义代码工具及其方法 |
| `mcp` | `kb_mcp_config`、`kb_mcp_tool` | 外部 MCP Server 接入与工具同步 |
| `skills` | `kb_skills` | 文件系统上的技能目录（SKILL.md） |
| `codeNative` | `kb_code_native` | 白盒化代码 Bot |

每个子域都是标准的分层结构：`controller/admin/<域>` → `service/<域>(+impl)` → `dal/{dataobject,mapper}`。

## Bot 类型与生命周期

`BotTypeEnums` 定义了三种类型：

| 值 | 枚举 | 运行方式 |
|---|---|---|
| 0 | `WORK_FLOW` | 工作流：START → LLM → REPLY 的 DAG |
| 1 | `CHAT_FLOW` | 对话流：带消息列表的流式交互 |
| 2 | `AGENT` | Agent：模型 + 工具/知识库/Skills 的自主循环 |

`KbBotDO` 只保存 `name`、`type`、`description`、`builtinFlag` 等元信息，流程与 Agent 配置分别在各自的表中按 `botId` 关联。生命周期上有两个约束：

- `builtinFlag = 1` 的内置 Bot 不允许删除（例如 `AiWorkflowIdEnums` 中 1–N 号的系统工作流）；
- 删除 `WORK_FLOW` / `CHAT_FLOW` 类型的 Bot 时，会级联删除它的流程节点与边；
- 复制 Bot 时，除了复制主体，还会把源 Bot 的节点、边整体复制并绑定到新 `botId`。

## Flow 编排模型

流程是"两张表 + 一次全量提交"：

- `kb_flow_node`：`uuid`（前端画布节点 ID）、`type`、`name`、`config`（节点参数 JSON）、`input`/`output`（变量映射 JSON）、`style`（画布样式）；
- `kb_flow_edge`：`sourceNodeUuid`、`targetNodeUuid`、`sourceHandle`（条件分支出口）、`style`。

接口只有三个动作：`GET /kb/flow?botId=` 读取，`POST /kb/flow` 保存，删除 Bot 时级联清理。保存是一次事务内的 `submitBatch(nodes)` + `submitBatch(edges)`，也就是**全量覆盖**：前端画布提交什么，库里就是什么。

这里没有独立的"发布/版本"表——保存即生效，执行时永远读取当前持久化的节点与边。前端画布已经提供了 Condition、Loop、Tool 等节点配置表单，但后端 `NodeFactory` 目前只实例化 `START`、`LLM`、`REPLY` 三种节点，其余类型（包括枚举里声明的 `CONDITION`）会落入 `default` 分支抛出"不支持的节点类型"。新增节点类型时需要同时改 `FlowNodeTypeEnums`、`NodeFactory` 和对应的 `XxxNodeBO`。

## 工作流执行

执行入口集中在 `KbFlowController`：

| 接口 | 语义 |
|---|---|
| `POST /kb/flow/testExecuteFlow` | 用画布传入的流程直接试跑，SSE 流式 |
| `POST /kb/flow/executeFlow` | 按 `botId` 读取已保存流程，阻塞返回最终结果 |
| `POST /kb/flow/executeFlowStream` | 同上，但 SSE 流式返回 |
| `POST /kb/flow/testExecuteChatFlow` | 对话流试跑，带 `messageList` |
| `POST /kb/agent/testChatMessages` | Agent 调试，SSE 流式（见下节） |

`KbFlowServiceImpl.executeFlow(flowBO, runtimeContext)` 是一个 BFS 队列执行器：

1. `validateWorkflow` 校验图结构，`findStartNode` 找到唯一起点；
2. 节点列表转成 `uuid → KbFlowNodeDO` 的 `nodeMap`；
3. `Queue` 存放待执行节点，`executedNodes` 集合去重（防止环形边导致死循环）；
4. 每轮 `nodeFactory.createNode(...)` 创建节点实例并 `node.execute(context)`；
5. 节点结果写入 `kb_runtime_node`（第几步、输入、输出、状态）；
6. 节点失败立即调用 `saveRunError` 终止整个流程；
7. 成功的节点把 `nextNodeIds` 入队，继续直到队列为空。

节点基类 `BaseNodeBO` 用模板方法固定了单个节点的生命周期：

```
prepareInput   按节点 input 定义，从 context.variables 取同名变量
   ↓
executeLogic   子类实现真正的业务（调用模型 / 读写输出）
   ↓
processOutput  成功时把 output 合并回 context.variables
   ↓
findNextNodes  优先用结果里的 nextNodeIds，否则查边表 source == 当前 uuid
```

- **变量寻址**：上下文变量按 `<节点uuid>.<变量名>` 存放；Start 节点额外写一份 `node_1.<key>`，兼容按序号引用的旧流程。
- **占位符替换**：`BaseNodeBO.format` 用正则 `\{\{\s*(.+?)\s*}}` 把模板中的 `{{变量}}` 替换为上下文值。
- **LLM 节点**：从 `config` 读取 `provider` 与 `model`，通过 `IAiModelApiService.getChatModel` 取到 `ChatModel`；流式模式下 `chatModel.stream(...)` 的 `Flux` 放入 `context.fluxMap`，阻塞模式直接 `chatModel.call(...)`；输出键固定为 `<uuid>.text`。
- **Reply 节点**：阻塞模式把上游变量组装成最终 `output` 写入 `kb_runtime`；流式模式把各 LLM 节点的 `Flux` 用 `Flux.concat` 拼成 `resultFlux`，并在片段之间插入分隔，`executeFlowStream` 直接把它返回给前端。

## Agent 运行时

Agent 型 Bot 的配置在 `kb_agent_config`：`modelConfig`（模型 ID + 名称）、`prePrompt`、`parameters`、`knowledgeIds`、`graphIds`、`toolMethodIds`、`skillIds`。

`KbAgentConfigServiceImpl.chatMessage` 用 Spring AI Alibaba Graph 的 `ReactAgent` 组装运行时：

1. 解析 `modelConfig` 的 `modelId`/`modelName`，经 `IAiModelApiService` 构建 `ChatModel`；
2. **知识库即工具**：每个 `knowledgeIds` 生成一个名为 `knowledgeBase<id>` 的 `FunctionToolCallback`，内部是 `SearchKnowledgeTool` + `kmcApiService`，工具描述写明"当需要查询某知识库相关信息时调用"；
3. **Skills**：把选中 Skill 的目录拼成 `storagePath/skills/<name>`，用 `TargetedSkillRegistry` + `SkillsAgentHook(autoReload=true)` 挂载，并额外注册 `ReadSkillReferenceTool` 允许模型读取技能参考文件；
4. **MCP**：`mcpConfigService.getMcpAsyncCallbackProvider(mcpIds)` 返回异步 MCP 工具提供者；
5. **工具**：`kbToolService.getToolCallbackProvider(toolMethodIds)` 返回自定义代码工具；
6. `hooks` 里固定加入 `ModelCallLimitHook(runLimit=10)`，限制模型调用次数；
7. `ReactAgent.builder()` 设置 name、model、systemPrompt、hooks 与三组 `toolCallbackProviders`，最后 `agent.stream(messages)` 返回 `Flux<NodeOutput>`，映射为 `KbChatMessageSendRespVO` 流式下发。

注意当前实现里 `systemPrompt` 只做了占位符替换并创建了 `UserMessage`，历史对话（TODO）尚未接入；工具方法 ID（`toolMethodIds` 按方法级）与工具 ID（`kbToolService` 按工具级）是两条并存的路径，前者在 Agent 组装代码中被注释，实际生效的是后者。

## 工具、MCP 与 Skills

**工具（`kb_tool`）**：保存 `name`、`description`、`type`、`source`、`content`（代码正文）、`paramSchema`（JSON Schema）、`status`。`getToolCallbackProvider` 把每个工具的 `content` 包装成动态函数（`runCode`），用 `FunctionToolCallback.builder(name, fn).inputSchema(paramSchema)` 生成回调供 Agent 调用。`kb_tool_method` 则是工具下的方法级条目（`toolId` + `code` + `name`），供更细粒度的引用。因为 `content` 会被直接执行，工具管理权限应只授予可信用户。

**MCP（`kb_mcp_config`）**：字段 `type`、`url`、`urlHeader`、`command`、`status`、`toolNum`。同步工具时用 `McpClient.sync(transport)` 拉取并写入 `kb_mcp_tool`；Agent 运行时用 `McpClient.async(transport)` 构建异步客户端。传输层按类型选择：

- HTTP：`HttpClientStreamableHttpTransport`（可带自定义 header）；
- stdio：`StdioClientTransport`（在服务端启动子进程，需要额外的主机安全评估）。

**Skills（`kb_skills`）**：Skill 不是纯数据库概念，而是磁盘上的目录。创建时在 `storagePath/skills/<name>/` 下生成 `SKILL.md`（由 `SkillFileUtil.writeSkillMdFile` 写入名称、描述、提示词）；重命名会移动目录并重写文件；删除会清理目录；导出时打包为 zip。Agent 通过目录名绑定 Skill，因此 `name` 同时是展示名和磁盘目录名，改名会影响引用。

**codeNative（`kb_code_native`）**：按 `botId` 保存 `className` 与 `code`，用于白盒化开发——把 Bot 的核心逻辑写成 Java 代码而不是画布配置。它提供的是存取接口，代码如何编译/加载不在本模块内。

## API Key 与开放调用

`kb_bot_apikey` 保存 `botId`、`apiKey`、`validFlag`。生成逻辑是 `bot-` 前缀 + 去掉横线的 UUID（`bot-{uuid32}`），接口为 `GET /kb/apikey/list`、`POST /kb/apikey`、`DELETE /kb/apikey/{ids}`。

需要知道的是：本仓库内没有找到基于该 Key 的鉴权过滤器或开放 API 消费点——Key 只被生成和存储。若要通过 Key 对外暴露 Bot，需要在网关或新增的开放接口层自行校验 `kb_bot_apikey`。

内部模块调用走的是 `IBotApiService`（定义在 `kb-api`，实现在 `kb-biz/api/BotApiServiceImpl`）：`executeFlow`、`executeFlowStream`、`executeChatFlow` 三个方法按 `botId + workspaceId` 执行。抽取模块就是用它跑内置的"三元组抽取"工作流（`AiWorkflowIdEnums.TRIPLE_EXTRACTION`），这是 Bot 作为"可复用 AI 能力"被其它业务域消费的典型例子。

## 运行记录

每次正式执行都会写两张表：

- `kb_runtime`：`botId`、`input`、`output`、`status`（0 运行中 / 1 成功 / 2 失败）、`runtime`（耗时）；
- `kb_runtime_node`：`runtimeId`、`nodeUuid`、`step`、`input`、`output`、`status`。

`KbRuntimeController` 只提供查询列表、详情与删除，是排障与审计的入口；试跑（`testExecute*`）不落库，正式执行才产生记录。

## 关键类索引

| 关注点 | 位置 |
|---|---|
| Bot 增删改查/复制 | `controller/admin/bot/KbBotController`、`service/bot/impl/KbBotServiceImpl` |
| 流程保存与执行 | `controller/admin/flow/KbFlowController`、`service/flow/impl/KbFlowServiceImpl` |
| 节点实现 | `service/flow/bo/{StartNodeBO,LlmNodeBO,ReplyNodeBO,BaseNodeBO}`、`service/flow/factory/NodeFactory` |
| Agent 组装 | `service/agent/impl/KbAgentConfigServiceImpl#chatMessage` |
| 工具/MCP/Skills | `service/tool`、`service/mcp`、`service/skills` |
| 跨模块执行 API | `qknow-module-kb-api/.../api/flow/service/IBotApiService` |

## 相关页面

- [模型接入与 AI 能力](../ai/model-gateway.md)：`getChatModel` 的平台与凭据来源
- [知识中心与 RAG](../knowledge/kmc-rag.md)：`SearchKnowledgeTool` 背后的检索能力
- [系统架构总览](../architecture/overview.md)：kb 在整体模块地图中的位置
