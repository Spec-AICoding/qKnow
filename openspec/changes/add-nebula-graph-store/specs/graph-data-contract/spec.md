## ADDED Requirements

### Requirement: 实体标识统一为 63 位非负整数

两套引擎对外暴露的实体标识 SHALL 均为 `Long` 且取值落在 `[0, 2^63)` 区间。Nebula 模式下标识 MUST 由实体业务键确定性派生，不得依赖数据库自增或发号器。

业务键定义：非结构化实体为 `name|task_id|doc_id|paragraph_index|entity_type`；结构化实体为 `table_name|primary_key_data|task_id`；手工新增实体为 `manual:<uuid>`。

#### Scenario: 同一业务键重复写入标识不变

- **WHEN** 同一业务键的实体被写入两次
- **THEN** 两次得到相同的实体标识，且图中只存在一个对应顶点

#### Scenario: 标识恒为非负数

- **WHEN** 任一实体经 Nebula 模式读出
- **THEN** 其标识为 `Long` 类型且大于等于 0，可直接作为前端 `id` 字段返回

#### Scenario: Neo4j 模式标识行为不变

- **WHEN** `graph.engine=neo4j`
- **THEN** 实体标识沿用驱动返回的节点内部 id，与改造前一致

### Requirement: 关系标识由端点与类型派生

Nebula 模式的关系标识 SHALL 由 `(起点标识, 终点标识, 关系类型)` 确定性派生为 63 位非负整数，仅用于前端渲染与展示，不承担删除定位职责。

#### Scenario: 同一对端点的同类型关系标识稳定

- **WHEN** 同一对起点与终点之间同类型的关系被重复写入
- **THEN** 读出时关系标识保持一致，且不产生重复边

#### Scenario: 关系标识不用于反向定位

- **WHEN** 调用方仅持有 Nebula 模式返回的关系标识
- **THEN** 系统不承诺能据此定位并删除该条边

### Requirement: 动态属性的读写与返回结构对业务层一致

引擎适配层 SHALL 保证业务层看到的属性名与 JSON 结构与引擎无关。存储层 MUST 保留写入时的原始属性键名，MUST NOT 在存储层做驼峰与下划线转换。

#### Scenario: 提升列属性走独立列

- **WHEN** 写入的属性键属于提升列清单
- **THEN** 该属性落在对应列中，并可被按属性过滤的查询下推到存储层

#### Scenario: 非提升列属性往返无损

- **WHEN** 写入的属性键不在提升列清单内
- **THEN** 该属性写入 JSON 列，读出后键名与值类型与写入前一致

#### Scenario: 返回值不泄漏驱动原生对象

- **WHEN** 任一模式下的查询结果返回给业务层
- **THEN** 结果中只包含 JDK 与项目自有类型，不包含任何图数据库驱动类型

### Requirement: 逻辑属性名在两套引擎下唯一

Nebula 模式下同一逻辑属性 MUST 只占用一个存储位置。当 Neo4j 侧存在「固定属性」与「动态属性前缀属性」两套并存写法时，Nebula 侧 SHALL 合并为单一列。

#### Scenario: 固定属性与动态属性写入同一逻辑属性

- **WHEN** 同一实体先后通过固定属性路径与动态属性路径写入 `release_status`
- **THEN** Nebula 侧两次写入落在同一列，后写覆盖先写

#### Scenario: 手工建图实体的过滤结果差异被显式接受

- **WHEN** 手工新增的实体在 Nebula 模式下按 `release_status` 过滤
- **THEN** 该实体可被命中；该行为与 Neo4j 模式存在差异，且该差异在本次变更中被显式接受并记录

### Requirement: 批量写入具备幂等性

批量写图 MUST 采用幂等 upsert 语义，不依赖跨语句事务。重复执行同一批数据 SHALL 收敛到相同结果。

#### Scenario: 重复写入不产生重复数据

- **WHEN** 同一批实体与关系被连续写入两次
- **THEN** 顶点与边的数量与写入一次时相同

#### Scenario: 中途失败后可安全重跑

- **WHEN** 批量写入在中途失败
- **THEN** 修正原因后重跑该批数据，最终图状态与一次性成功写入一致，且不出现重复顶点

#### Scenario: 关系写入前端点已存在

- **WHEN** 同一批次同时包含新端点与其关联关系
- **THEN** 系统先写入端点再写入关系，不产生悬空边

### Requirement: 删除语义在 Nebula 模式下降级为显式声明

顶点删除 SHALL 保持「删除顶点的同时删除其所有关联边」的语义。单条关系删除在 Nebula 模式下 MUST 实现为空操作并返回成功，同时记录 WARN 日志。

#### Scenario: 按标识删除顶点

- **WHEN** 以顶点标识调用删除
- **THEN** 该顶点及其全部关联边被删除，返回成功

#### Scenario: 按任务标识批量删除顶点

- **WHEN** 以任务标识批量调用删除
- **THEN** 所有满足条件的顶点及其关联边被删除，返回实际删除数量

#### Scenario: Nebula 模式下删除单条关系

- **WHEN** `graph.engine=nebula` 且调用方请求删除单条关系
- **THEN** 系统不做任何存储变更，返回成功，并记录一条包含关系标识的 WARN 日志

#### Scenario: Neo4j 模式下删除单条关系行为不变

- **WHEN** `graph.engine=neo4j`
- **THEN** 单条关系被真实删除，返回结果与改造前一致

### Requirement: Neo4j 模式行为零变更

`graph.engine=neo4j` 时，所有图相关接口的请求参数、响应字段名、字段类型与业务语义 SHALL 与改造前完全一致。

#### Scenario: 响应结构与改造前逐字段一致

- **WHEN** 在 Neo4j 模式下调用图谱查询、分页、新增三元组、删除等接口
- **THEN** 返回的 JSON 字段名与类型与改造前一致，不新增也不缺失字段
