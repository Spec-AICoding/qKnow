## ADDED Requirements

### Requirement: 程序不得执行任何 DDL

Nebula 模式下，系统 MUST NOT 创建或修改 Space、Tag、Edge、索引，也 MUST NOT 触发 `REBUILD`。所有 Schema 变更 SHALL 由人工执行 `sql/nebula/` 下的脚本完成。

#### Scenario: 启动与运行期不发出 DDL

- **WHEN** 以 `graph.engine=nebula` 启动并执行业务读写
- **THEN** 系统中不存在 `CREATE SPACE`、`CREATE TAG`、`CREATE EDGE`、`CREATE INDEX`、`ALTER`、`REBUILD` 语句

#### Scenario: 对象缺失时失败而非自建

- **WHEN** 目标 Space 或某个 Tag 不存在
- **THEN** 系统报出明确的缺失对象名称，不尝试自动创建

### Requirement: 命名契约

Space 名 SHALL 来自环境变量 `NEBULA_SPACE`。Tag 名 SHALL 与 Neo4j 标签名逐字一致。关系类型 MUST NOT 由运行时字符串决定，统一使用单一 Edge 类型并以属性承载业务关系名。

#### Scenario: Tag 名与标签枚举一一对应

- **WHEN** 检查 Nebula 中已建 Tag
- **THEN** 存在且仅存在 `DynamicEntity`、`ExtStruck`、`ExtUnStruck`、`GraphEntity` 四个 Tag，名称与标签枚举取值完全一致

#### Scenario: 关系类型动态化

- **WHEN** 写入一条业务上名为「属于」的关系
- **THEN** 存储层使用统一 Edge 类型，业务关系名保存在关系属性中，读回后还原为「属于」

### Requirement: 列分区

公共列 MUST 只定义在 `DynamicEntity` Tag 上，业务专有列 MUST 只定义在对应业务 Tag 上，同一列 MUST NOT 在多个 Tag 上重复定义。

#### Scenario: 公共列唯一

- **WHEN** 检查四个 Tag 的列定义
- **THEN** 公共列只出现在 `DynamicEntity` 上，业务 Tag 不重复定义公共列

#### Scenario: 业务列不跨 Tag 复制

- **WHEN** 检查业务 Tag 的列定义
- **THEN** 任一业务列只属于一个业务 Tag

### Requirement: 提升列与 JSON 列的边界

系统 SHALL 维护一份提升列清单，清单内的属性写入独立列并可用于下推过滤；清单外的属性 MUST 写入 JSON 列。清单是代码常量与 DDL 脚本的共享契约，新增提升列必须同时修改两者。

#### Scenario: 清单内属性可下推过滤

- **WHEN** 按提升列清单内的属性进行等值或集合过滤
- **THEN** 过滤条件被下推到存储层执行，返回结果与在应用层过滤一致

#### Scenario: 清单外属性不可下推

- **WHEN** 按提升列清单外的属性进行过滤
- **THEN** 过滤在应用层完成，且当结果集超过配置阈值时截断并记录 WARN 日志

#### Scenario: 新增提升列需同步

- **WHEN** 开发者向提升列清单新增一个属性
- **THEN** `sql/nebula/` 中必须同时提供对应的 `ALTER TAG` 脚本，否则发布检查不通过

### Requirement: 索引清单与人工重建

`sql/nebula/` SHALL 提供索引创建脚本，覆盖所有用于下推过滤的提升列。索引重建 SHALL 由人工触发，系统 MUST NOT 在运行期假设索引一定可用。

#### Scenario: 索引覆盖下推列

- **WHEN** 审查索引脚本
- **THEN** 每个用于下推等值或前缀过滤的提升列都有对应索引

#### Scenario: 索引未就绪时的查询行为

- **WHEN** 索引处于重建中或不存在而查询依赖该索引
- **THEN** 系统报出包含 Tag 名与列名的明确错误，不得返回空结果伪装成功

### Requirement: Schema 契约可追溯

`sql/nebula/` SHALL 包含 Space、Tag、Edge、索引的完整脚本与一份说明文档，文档 MUST 记录每次 Schema 变更的原因与生效版本。程序中的 Tag 登记表 SHALL 与该脚本保持一致，并由启动自检保证。

#### Scenario: 全新环境可按脚本从零搭建

- **WHEN** 在一个空 Nebula 实例上依次执行 `sql/nebula/` 下的脚本
- **THEN** 得到与文档描述一致、可支撑全部主流程的 Schema，无需程序参与建表

#### Scenario: 脚本与代码登记表不一致导致启动失败

- **WHEN** 脚本中声明的 Tag 集合与代码中的 Tag 登记表不一致
- **THEN** 系统启动失败并指出差异项
