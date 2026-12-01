## ADDED Requirements

### Requirement: 引擎由配置项 graph.engine 单值选定

系统 SHALL 通过 `application-graph-{profile}.yml` 中的 `graph.engine` 决定使用哪一种图存储实现，取值限定为 `neo4j` 与 `nebula`，缺省（未配置该键）为 `neo4j`。

#### Scenario: 未配置开关时沿用 Neo4j

- **WHEN** 配置文件中不存在 `graph.engine`
- **THEN** 系统装配 Neo4j 实现，且所有图相关接口行为与改造前一致

#### Scenario: 显式切换到 Nebula

- **WHEN** `graph.engine=nebula`
- **THEN** 系统装配 Nebula 实现，且不装配任何 Neo4j 业务实现

#### Scenario: 未知取值导致启动失败

- **WHEN** `graph.engine` 取 `neo4j`、`nebula` 之外的值
- **THEN** 系统在启动阶段失败，错误信息中包含实际取值与合法取值清单，不得静默回退到 Neo4j

### Requirement: 两套实现互斥装配

任一时刻 SHALL 只有一个引擎的 Bean 处于激活状态。切换引擎 MUST NOT 要求修改业务调用代码。

#### Scenario: Neo4j 模式下不加载 Nebula 组件

- **WHEN** `graph.engine=neo4j`
- **THEN** 不存在 Nebula 连接池、Nebula 图存储实现与 Nebula 业务实现 Bean

#### Scenario: Nebula 模式下不创建 Neo4j 连接

- **WHEN** `graph.engine=nebula` 且环境变量 `NEO4J_URI` 为空
- **THEN** 系统正常启动，不创建 Neo4j Driver / Neo4j Repository Bean，也不发起任何 Neo4j 连接尝试

### Requirement: 连接信息只来源于根目录 .env 占位符

配置文件 MUST NOT 包含 Nebula 的明文地址、账号或密码；所有连接参数 SHALL 通过 `${...}` 占位符从项目根目录 `.env` 读取。

#### Scenario: 占位符缺失时快速失败

- **WHEN** `graph.engine=nebula` 且 `NEBULA_HOSTS`、`NEBULA_USER`、`NEBULA_PASSWORD`、`NEBULA_SPACE` 中任一为空
- **THEN** 系统在启动阶段失败，错误信息中列出所有缺失的变量名

#### Scenario: 配置文件中不含明文凭据

- **WHEN** 审查 `application-graph-*.yml` 与 `application-neo4j-*.yml`
- **THEN** 文件中除占位符默认值外不出现任何 Nebula 地址、账号或密码字面量

### Requirement: 启动时校验标签枚举与已建 Tag 的一致性

Nebula 模式下，系统 SHALL 在启动阶段比对代码中的标签枚举取值与 `sql/nebula/` 声明的 Tag 集合，不一致时 MUST 阻止启动。

#### Scenario: 枚举与 Tag 完全一致

- **WHEN** 标签枚举的每个取值都能在 Nebula Schema 登记表中找到同名 Tag
- **THEN** 系统正常启动

#### Scenario: 枚举新增取值但未建 Tag

- **WHEN** 标签枚举存在某个取值在 Schema 登记表中缺失
- **THEN** 系统启动失败，错误信息中列出缺失的 Tag 名称，不得静默丢弃该类型的写入

### Requirement: 引擎切换为全局一刀切

系统 SHALL 以单一引擎贯穿一次进程生命周期，MUST NOT 支持双写、运行时热切换或按请求选择引擎。

#### Scenario: 运行期变更需重启生效

- **WHEN** 进程运行期间修改 `graph.engine`
- **THEN** 当前进程行为不变，重启后按新取值装配
