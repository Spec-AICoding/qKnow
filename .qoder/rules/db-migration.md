---
trigger: model_decision
description: Use when changing database schema, MyBatis mappers, SQL scripts, or Neo4j/Weaviate data models.
---

# 数据与存储变更规范

- 涉及 MySQL 结构变更需同步 `sql/mysql/` 下脚本；Neo4j 变更同步 `sql/neo4j/`。
- MyBatis-Plus Mapper 改动需与对应实体、XML 保持一致。
- 知识库向量（Weaviate）与图谱（Neo4j）属有状态服务，变更需评估存量数据兼容并提供迁移步骤。
