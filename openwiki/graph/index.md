# 文件

- [双图引擎适配层](dual-engine.md) - qknow-graph 如何用 GraphStore 契约隔离 Neo4j 与 NebulaGraph：graph.engine 开关与条件装配、VID/rank 的确定性派生、props_json 动态属性、索引就绪守卫，以及两套实现的语义差异。
- [知识图谱业务](knowledge-graph.md) - kg 模块负责知识文件、分类与第三方存储同步等 MySQL 侧元数据，app 模块的 /app/graph 提供面向应用的图谱查询、发布与节点关系维护；同一套业务语义由 Neo4j 与 Nebula 两套服务实现。
