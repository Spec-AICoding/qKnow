---
description: 按 db-migration 规则生成 MySQL/Neo4j/Weaviate 数据模型变更脚本
---
需求：$1
请遵循项目 db-migration 规则：
- 明确影响的存储（MySQL 表 / Neo4j 图模型 / Weaviate 向量集合）
- 在 sql/mysql、sql/neo4j 下同步新增版本化迁移脚本，命名与既有脚本一致
- 提供 up 与回滚(down)两段
- 说明对 MyBatis Mapper / 实体类的连带改动
先列出改动清单再产出脚本。
