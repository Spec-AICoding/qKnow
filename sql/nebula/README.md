# NebulaGraph Schema

qKnow 的可选图存储后端。默认引擎仍是 Neo4j（`graph.engine=neo4j`），本目录只有在切换到
NebulaGraph 时才需要执行。

## 1. 从零搭建

前置：NebulaGraph v3.8.x，已启动 graphd / storaged / metad。以下命令在 `nebula-console` 中执行。

```bash
# 0. 选择与 NEBULA_SPACE 一致的 Space 名，下文以 qknow 为例
export NEBULA_SPACE=qknow

# 1. 建 Space（vid_type 必须是 INT64）
nebula-console -addr <graphd> -port 9669 -u root -p nebula -f sql/nebula/01_space.ngql

# 2. 等 Space 生效：连续两次心跳（默认 20s×2）后再建 Tag，否则报 Space not found
sleep 45

# 3. 建 Tag 与 Edge 类型
nebula-console -addr <graphd> -port 9669 -u root -p nebula -f sql/nebula/02_tag_edge.ngql

# 4. 建索引并触发重建
nebula-console -addr <graphd> -port 9669 -u root -p nebula -f sql/nebula/03_index.ngql
```

如果 Space 名不是 `qknow`，先把脚本里的 `qknow` 全部替换成实际值：

```bash
sed -i "s/qknow/${NEBULA_SPACE}/g" sql/nebula/0*.ngql
```

## 2. 索引重建与状态查询

`CREATE INDEX` 只是登记，索引真正可用要经过 `REBUILD`，而重建是**异步**的：

```ngql
-- 触发重建（已包含在 03_index.ngql 中）
REBUILD TAG INDEX idx_ext_unstruck_task_id;
REBUILD EDGE INDEX idx_related_rel_type;

-- 查状态：QUEUE / RUNNING / FINISHED / FAILED
SHOW TAG INDEX STATUS;
SHOW EDGE INDEX STATUS;
```

**只有全部为 `FINISHED` 才能把 `graph.engine` 切到 `nebula`。**
适配器启动时会校验 Tag 是否存在、索引状态是否就绪：索引未就绪只记 WARN，依赖索引的查询会抛
明确错误而不是返回空结果。`FAILED` 需先查 storaged 日志定位原因，再重跑 `03_index.ngql`。

## 3. 结构说明

### Tag（4 个）

| Tag | 用途 | 提升列 |
|---|---|---|
| `DynamicEntity` | 父类型，所有顶点必挂 | `name`、`release_status`、`graph_id` |
| `ExtStruck` | 结构化抽取实体 | `task_id`、`table_name`、`primary_key_data`、`entity_type`、`schema_id` |
| `ExtUnStruck` | 非结构化抽取实体 | `task_id`、`doc_id`、`paragraph_index`、`entity_type`、`schema_name` |
| `GraphEntity` | 手工建图实体 | 无（属性全部进 `props_json`） |

每个 Tag 都额外固定有一列 `props_json`：既承载未提升属性，也是「顶点挂载该 Tag」的判定依据
（`v.<Tag>.props_json IS NOT NULL`）。

### Edge（1 个）

| Edge | 属性 | 说明 |
|---|---|---|
| `RELATED` | `rel_type`、`props_json` | 业务关系名写进 `rel_type`，一条边由 `(src, dst, rank, RELATED)` 唯一确定 |

`rank` 由业务关系名做 SHA-256 派生（`NebulaSchema.edgeRankOf`）：不同类型落到不同 rank，
互不覆盖；同类型稳定复现，重复写入天然幂等。

### 顶点标识

`VID = SHA-256(业务键) 取高 63 位`（`GraphId.vid`），恒为非负 Long，与前端 `Long` 契约一致。
业务键：

- 非结构化：`name|task_id|doc_id|paragraph_index|entity_type`
- 结构化：`table_name|primary_key_data|task_id`
- 手工新增：`manual:<uuid>`

因此同一批数据重复写入不会产生重复顶点，这是 Nebula 侧缺失跨语句事务后的幂等基础。

### 索引

| 索引 | Tag / Edge | 列 |
|---|---|---|
| `idx_dynamic_entity_release_status` | `DynamicEntity` | `release_status` |
| `idx_dynamic_entity_name` | `DynamicEntity` | `name` |
| `idx_dynamic_entity_graph_id` | `DynamicEntity` | `graph_id` |
| `idx_ext_struck_task_id` | `ExtStruck` | `task_id` |
| `idx_ext_struck_table_primary_key` | `ExtStruck` | `table_name`, `primary_key_data` |
| `idx_ext_unstruck_task_id` | `ExtUnStruck` | `task_id` |
| `idx_ext_unstruck_doc_paragraph` | `ExtUnStruck` | `doc_id`, `paragraph_index` |
| `idx_related_rel_type` | `RELATED` | `rel_type` |

索引长度一律等于列长度：Nebula 的字符串索引按指定长度截取存储，索引短于列会让等值过滤
在值超长时漏命中，而 qKnow 的过滤条件几乎都是等值。

## 4. 变更记录

| 生效版本 | 原因 | 影响脚本 |
|---|---|---|
| 2.4.3 | 首次引入 NebulaGraph 作为可选图存储：4 个 Tag 的列分区按 design D4 固化，未提升属性统一进 `props_json` | `01` / `02` / `03` |
| 2.4.3 | 单一 Edge 类型 `RELATED` + `rel_type` 属性，规避 Nebula Edge 类型属于 DDL 无法运行时决定的限制 | `02` |
| 2.4.3 | 补齐 `graph_id` 索引（`getGraphDataStatistics` 由全量拉取改为按 Tag 计数后依赖此索引） | `03` |

**每次 Schema 变更都必须同步修改 Java 侧 `NebulaSchema` 常量并在本表登记原因与生效版本**，
否则启动自检会因「标签枚举与登记表不一致」直接阻止启动。

## 5. 常见问题

| 现象 | 原因 | 处置 |
|---|---|---|
| `Space not found` | `CREATE SPACE` 后未等心跳 | 等 2 个心跳周期后重试 |
| `-1005: IndexNotFound` | 该 Tag 上没有索引却写了 Tag 约束 | 确认已执行 `03_index.ngql` 且索引 `FINISHED` |
| 依赖索引的查询返回空结果 | 索引仍在 `QUEUE/RUNNING` | 等 `SHOW TAG INDEX STATUS` 全部 `FINISHED` |
| 启动报「Schema 不一致」 | Java 常量与 DDL 脚本不同步 | 按启动日志列出的 Tag 名补齐脚本或常量 |
| 索引长度不足导致漏命中 | 索引长度小于列长度 | 按本文约定把索引长度改为与列长度一致后重建 |
