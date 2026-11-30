---
type: concept
title: 后端模块分层
description: qKnow 后端的 framework 公共组件复用体系、业务模块 api/biz 双层划分，以及 controller/service/dal/convert 包结构与 MyBatis-Plus 数据访问约定。
tags: [backend, maven-modules, layering, mybatis-plus, package-structure]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-2608337e10c85ac2a7568a14
    resource: repo://qknow-framework/pom.xml
  - id: openwiki-source-4211fa6e8b912d1c78aafe07
    resource: repo://qknow-framework/qknow-graph/pom.xml
  - id: openwiki-source-a2d46a737c6b043f50291334
    resource: repo://qknow-framework/qknow-security/pom.xml
  - id: openwiki-source-31064b3133dbec25e2d937ce
    resource: repo://qknow-module-app/qknow-module-app-api/pom.xml
  - id: openwiki-source-181bedb239703916490f2df4
    resource: repo://qknow-module-kg/qknow-module-kg-api/pom.xml
  - id: openwiki-source-26cbe5ef6be922b5694499aa
    resource: repo://qknow-module-kg/qknow-module-kg-biz/pom.xml
  - id: openwiki-source-7dd61deb19caa1673c697145
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/controller/admin/knowledge/KgKnowledgeCategoryController.java
  - id: openwiki-source-9568989ee360be4fa0001011
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/convert/knowledge/KgKnowledgeCategoryConvert.java
  - id: openwiki-source-e210953c25f9dbe816a8b9a3
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/dal/dataobject/knowledge/KgKnowledgeCategoryDO.java
  - id: openwiki-source-9f55529825dc74bd8306391d
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/dal/mapper/knowledge/KgKnowledgeCategoryMapper.java
  - id: openwiki-source-0edc7452a94a7ef3d87161b6
    resource: repo://qknow-module-kg/qknow-module-kg-biz/src/main/java/tech/qiantong/qknow/module/kg/service/knowledge/impl/KgKnowledgeCategoryServiceImpl.java
  - id: openwiki-source-703306e6ff58a72447862ab1
    resource: repo://qknow-module-kmc/qknow-module-kmc-api/src/main/java/tech/qiantong/qknow/module/kmc/api/service/IKmcApiService.java
  - id: openwiki-source-52724ad39d754bef0ce6c1f2
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/java/tech/qiantong/qknow/module/kmc/api/KmcApiServiceImpl.java
  - id: openwiki-source-b1f874a693c4c2bf0ca5e14f
    resource: repo://qknow-module-system/qknow-module-system-api/src/main/java/tech/qiantong/qknow/module/system/mapper/SysRoleMapper.java
  - id: openwiki-source-95430f00165edb2c60c57ad3
    resource: repo://qknow-server/src/main/resources/application.yml
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 后端模块分层

qKnow 后端是一个 Maven 多模块单体。分层的核心问题只有两个：**技术能力放在哪**（`qknow-framework`）与**业务能力怎么切**（`qknow-module-*` 的 api/biz 双子模块）。把这两件事分清，新增功能时就不会出现"业务代码写进框架"或"模块之间直接引用实现"的耦合。

## 两层结构

```
qknow-framework            技术能力层：不含业务语义，可被任意模块复用
  ├─ qknow-common          基础契约与工具
  ├─ qknow-mybatis         MyBatis-Plus 增强与动态数据源
  ├─ qknow-security        认证授权、权限表达式
  └─ ...                   其余 10 个组件
qknow-module-<biz>         业务能力层：每个业务域一个模块
  ├─ qknow-module-kg-api   对外契约：DTO + IXxxApiService
  └─ qknow-module-kg-biz   实现：controller/service/dal/convert
qknow-server               聚合与启动：只依赖各 biz 模块，不写业务
```

`qknow-framework` 自身聚合 13 个子模块，图存储组件 `qknow-graph` 建立在 `qknow-neo4j` 之上，对外暴露统一的 `GraphStore` 抽象。业务模块依赖 framework，framework 原则上不反向依赖业务。

## framework 组件清单

| 组件 | 职责 |
|---|---|
| `qknow-common` | `BaseEntity`、`AjaxResult`/`CommonResult`、`PageResult`/`PageParam`、`ServiceException`、`@Log`/`@Excel`/`@RepeatSubmit` 等注解、`BeanUtils`、`ExcelUtil`、`BaseController` |
| `qknow-config` | Web 与全局配置：`ResourcesConfig`、`CaptchaConfig`、`I18nConfig`、`ServerConfig` 及服务器监控模型 |
| `qknow-security` | Spring Security 过滤链、JWT 令牌、`@PreAuthorize("@ss.hasPermi(...)")` 的权限校验服务 |
| `qknow-mybatis` | `BaseMapperX`、`LambdaQueryWrapperX`/`QueryWrapperX`、动态数据源与 `@DataSource` 切面、字段自动填充、加密/列表类型处理器 |
| `qknow-redis` | `RedisConfig` 与 `IRedisService` 封装（Fastjson2 序列化） |
| `qknow-quartz` | Quartz 定时任务：`ScheduleUtils`、`CronUtils`、并发/非并发执行策略 |
| `qknow-neo4j` | Neo4j 低层访问：`Neo4jConfig`、`BaseRepository`/`DynamicRepository`、Cypher 查询包装器 |
| `qknow-graph` | 图存储 SPI：`GraphStore` 接口、`Neo4jGraphStore`/`NebulaGraphStore` 双实现、`graph.engine` 条件装配 |
| `qknow-file` | 文件上传工具与 `FileUploadController`，配合 `@EnableFileStorage`（x-file-storage） |
| `qknow-websocket` | WebSocket 会话管理（`WebSocketUsers`）与消息模型 |
| `qknow-ai` | Spring AI 封装：ChatModel/ChatClient 构建、Embedding、Weaviate `VectorStore` |
| `qknow-thirdparty` | 第三方集成，如 Dify 的 API/domain/service |
| `qknow-generator` | 代码生成器：表元数据读取、模板渲染与生成接口 |

复用原则很直接：需要分页查询就继承 `BaseMapperX`，需要权限就加 `@PreAuthorize`，需要对象转换就用 `BeanUtils` 或 MapStruct，不要在业务模块里重造这些轮子。

## api 与 biz 的职责边界

以 KG 模块为例，两个子模块的依赖面差异就是边界定义：

- **api 子模块只依赖 `qknow-common`**。它承载跨模块可见的契约：请求/响应 DTO 与 `IXxxApiService` 接口，不引入 Web、MyBatis、Security 等运行时依赖。因此任何模块都可以安全地依赖别人的 api 而不被拖入实现细节。
- **biz 子模块依赖 framework 组件（config/security/mybatis/redis/file 等）、本模块 api，以及其它模块的 api**。KG 的 biz 同时依赖 `app-api`、`ext-api`、`dm-api`，说明"需要别的业务域的数据"时应面向对方的 api 模块编程，而不是引用对方的 biz。

跨模块调用的落地范式在 KMC 模块可以完整看到：

1. 接口 `IKmcApiService` 定义在 `qknow-module-kmc-api` 的 `api.service` 包，返回的是 api 包内的 DTO；
2. 实现 `KmcApiServiceImpl` 放在 `qknow-module-kmc-biz` 的 `api` 包（注意不是 `service` 包），标注 `@Service` 注册进容器；
3. 调用方只依赖 `qknow-module-kmc-api`，运行时由 Spring 注入实现。

这样模块之间是"接口 + DTO"的编译期契约，避免 biz 到 biz 的直接依赖。

## biz 内部分层

业务实现统一落在 `qknow-module-<x>-biz`，包根为 `tech.qiantong.qknow.module.<x>`，按职责分包：

| 包 | 内容 | 示例（KG 知识分类） |
|---|---|---|
| `controller/admin/<域>` | REST 控制器与 `vo` 请求/响应对象 | `KgKnowledgeCategoryController`、`vo/KgKnowledgeCategoryPageReqVO` |
| `service/<域>` | 服务接口 `IXxxService` 与 `impl/` 实现 | `IKgKnowledgeCategoryService`、`impl/KgKnowledgeCategoryServiceImpl` |
| `dal/dataobject/<域>` | 数据库实体 `XxxDO` | `KgKnowledgeCategoryDO` |
| `dal/mapper/<域>` | Mapper 接口 | `KgKnowledgeCategoryMapper` |
| `convert/<域>` | MapStruct 转换器 | `KgKnowledgeCategoryConvert` |
| `enums` | 模块内枚举 | `ReleaseStatus` |
| `api` | 本模块对外契约的实现类 | `KmcApiServiceImpl` |

命名约定贯穿全链路：`XxxDO`（持久化对象）、`XxxReqVO`/`XxxRespVO`/`XxxPageReqVO`（Web 层出入参）、`XxxReqDTO`/`XxxRespDTO`（跨模块契约）、`XxxConvert`（MapStruct，`INSTANCE` 单例）。Controller 只做参数校验、权限与响应包装；业务规则在 Service；SQL 条件构造在 Mapper 的 default 方法里；DO 不出 controller 层，返回前用 `BeanUtils.toBean` 或 Convert 转成 VO。

## 数据访问约定

`application.yml` 的 `mybatis-plus` 段定义了全局规则：

- `typeAliasesPackage` 同时扫描 `**.dataobject` 与 `**.domain`，新实体放在这两个包下才能被别名解析；
- `mapperLocations: classpath*:mapper/**/*Mapper.xml`，XML 放在 biz 的 `src/main/resources/mapper/<模块>/<域>/` 下；
- `idType: AUTO` 主键自增，DO 用 `@TableId(type = IdType.AUTO)`；
- 逻辑删除字段统一为 `delFlag`（1 已删 / 0 未删），由全局配置生效，业务代码不需要手写 `del_flag = 0`。

实体 `KgKnowledgeCategoryDO` 是标准样板：`@TableName("kg_knowledge_category")` 绑定表、继承 `BaseEntity` 获得创建者/创建时间/更新者/更新时间等审计字段（由 `MyMetaObjectHandler` 自动填充）、`@TableId(type = IdType.AUTO)` 声明主键。

Mapper 继承 `BaseMapperX<T>`（MyBatis-Plus Join 的 `MPJBaseMapper` 增强），分页查询写成 default 方法：

```java
default PageResult<KgKnowledgeCategoryDO> selectPage(KgKnowledgeCategoryPageReqVO reqVO) {
    Set<String> allowedColumns = new HashSet<>(Arrays.asList("id", "create_time", "update_time"));
    return selectPage(reqVO, new LambdaQueryWrapperX<KgKnowledgeCategoryDO>()
            .eqIfPresent(KgKnowledgeCategoryDO::getWorkspaceId, reqVO.getWorkspaceId())
            .likeIfPresent(KgKnowledgeCategoryDO::getName, reqVO.getName())
            .orderBy(reqVO.getOrderByColumn(), reqVO.getIsAsc(), allowedColumns));
}
```

两点约定值得记住：条件用 `eqIfPresent`/`likeIfPresent` 按需拼接；排序字段必须传入 `allowedColumns` 白名单，防止 `orderBy` 注入。需要联表时用 `MPJLambdaWrapperX`。

Service 实现统一 `extends ServiceImpl<XxxMapper, XxxDO>`，标注 `@Service` 与 `@Transactional(rollbackFor = Exception.class)`（类级默认事务，查询也走同一代理）。

## Web 层约定

Controller 的标准形态：

- 继承 `BaseController`，通过 `getUserId()`、`getUsername()`、`getWorkSpaceId()` 获取当前登录上下文，无需自己解析令牌；
- 类上 `@RestController` + `@RequestMapping("/<模块>/<资源>")` + `@Validated`，方法上 `@Operation` 描述接口；
- 权限点格式为 `@PreAuthorize("@ss.hasPermi('kg:knowledge:category:list')")`，与前端菜单权限字符串一一对应；
- 写操作加 `@Log(title = "知识分类", businessType = BusinessType.INSERT/UPDATE/DELETE/EXPORT/IMPORT)` 记录操作日志；
- 返回 `CommonResult<T>`（新代码）或 `AjaxResult`（继承自旧版的导入/导出接口），分页数据用 `PageResult<T>` 包装；导出场景把 `pageSize` 设为 `PageParam.PAGE_SIZE_NONE` 走全量查询。

## 依赖规则与例外

规则是"业务 → api / framework"，但代码里有三处值得知道的例外：

1. **`qknow-security` 依赖 `qknow-module-system-api`**：安全组件需要 `ISysRoleService` 等用户权限模型，因此 framework 的 security 与 system 模块形成反向依赖。这也是其它业务模块能间接使用 `ISysRoleService` 的原因。
2. **`qknow-module-app-api` 依赖 `qknow-module-app-biz`**：app 模块的 api 把 biz 作为 compile 依赖引入，属于 api→biz 的反向依赖，新增跨模块契约时不要模仿。
3. **`qknow-module-system-api` 的契约面更宽**：除 DTO/Service 接口外，还包含 `domain`、`enums`、`mapper` 等包（如 `SysRoleMapper` 直接定义在 api 模块），因为安全与权限被 framework 复用。

除此之外应遵守：不在 biz 中 import 其它模块的 biz 包；不在 api 中引入 Spring MVC/MyBatis；不把业务逻辑写进 framework。

## 新增一个业务功能的落位清单

以新增"知识分类"为例，标准动作是：

1. `qknow-module-<x>-api` 下补 `api/<域>/dto` 与（如需跨模块）`api/<域>/IXxxApiService`；
2. `qknow-module-<x>-biz` 下建 `dal/dataobject/<域>/XxxDO`（继承 `BaseEntity`）与 `dal/mapper/<域>/XxxMapper`（继承 `BaseMapperX`）；
3. `service/<域>/IXxxService` + `impl/XxxServiceImpl`（`extends ServiceImpl`，类级事务）；
4. `controller/admin/<域>/XxxController` + `vo/` 出入参，补权限点与 `@Log`；
5. `convert/<域>/XxxConvert`（MapStruct）或直接用 `BeanUtils.toBean`；
6. 表结构变更同步 `sql/mysql/` 脚本；涉及图数据时同步 `sql/neo4j/` 或 `sql/nebula/`；
7. 需要新菜单/权限时补 `qknow-module-system` 的菜单与权限数据。

## 相关页面

- [系统架构总览](../architecture/overview.md)：模块地图与运行时拓扑
- [工程规范与协作](../engineering/conventions.md)：提交、分支与构建约定
