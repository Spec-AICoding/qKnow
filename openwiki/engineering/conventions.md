---
type: concept
title: 工程规范与质量保障
description: qKnow 的规则文件体系、Makefile 统一命令入口、前后端风格约定、提交与 PR 规范、SQL 与图 Schema 脚本管理、GraphStore 契约测试策略，以及 OpenSpec 提案与 OpenWiki 事实文档的分工。
tags: [conventions, testing, openspec, documentation, tooling]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-6d4b4e707b8d60b6ccfa3425
    resource: repo://.github/workflows/openwiki-update.yml
  - id: openwiki-source-bf3313ff826407cf354875e9
    resource: repo://.qoder/rules/backend-layering.md
  - id: openwiki-source-e6058b26d0fc8b0ae2efe32c
    resource: repo://.qoder/rules/commit-pr.md
  - id: openwiki-source-0b245053dba00b120ecb1053
    resource: repo://.qoder/rules/db-migration.md
  - id: openwiki-source-fdad2d0f5924c489cf1890b1
    resource: repo://.qoder/rules/frontend-style.md
  - id: openwiki-source-08755265f6ab1b13d62d66b5
    resource: repo://.qoder/settings.json
  - id: openwiki-source-f317ee207e1653d2033c81a4
    resource: repo://CONTRIBUTING.md
  - id: openwiki-source-012f2c78e3b1446dfc35803f
    resource: repo://Makefile
  - id: openwiki-source-26b7342a90eb1d9f4207d6e3
    resource: repo://openspec/changes/add-nebula-graph-store/proposal.md
  - id: openwiki-source-ab175fcaffd3a72ee432e4a2
    resource: repo://openspec/changes/add-nebula-graph-store/specs/graph-store-switching/spec.md
  - id: openwiki-source-38af7bdd34d817fbd3c29077
    resource: repo://openspec/config.yaml
  - id: openwiki-source-31e36ba56f7aea9044395215
    resource: repo://qknow-framework/qknow-graph/src/test/java/tech/qiantong/qknow/graph/api/GraphIdTest.java
  - id: openwiki-source-c0e9f27106831f1ab6b5e255
    resource: repo://qknow-framework/qknow-graph/src/test/java/tech/qiantong/qknow/graph/api/GraphStoreContractTest.java
  - id: openwiki-source-afaabd5a66cce87e2fc28690
    resource: repo://qknow-framework/qknow-graph/src/test/java/tech/qiantong/qknow/graph/nebula/NebulaGraphStoreContractTest.java
  - id: openwiki-source-bbf9e77fa8d6e5617e4f87b2
    resource: repo://qknow-framework/qknow-graph/src/test/java/tech/qiantong/qknow/graph/neo4j/Neo4jGraphStoreContractTest.java
  - id: openwiki-source-d584b4e0e9a88510aa1986e3
    resource: repo://qknow-module-dm/qknow-module-dm-biz/src/test/java/tech/qiantong/module/dm/DmTest.java
  - id: openwiki-source-4f5dbdbb9ea0d86f7efa165d
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/test/java/tech/qiantong/module/kmc/KmcTest.java
  - id: openwiki-source-95430f00165edb2c60c57ad3
    resource: repo://qknow-server/src/main/resources/application.yml
  - id: openwiki-source-e880bdb475d97f26af73b428
    resource: repo://qknow-server/src/test/java/tech/qiantong/qknow/server/ProjectRenamer.java
  - id: openwiki-source-d11fc1b70c7e3ac9787fccbf
    resource: repo://qknow-ui/eslint.config.js
  - id: openwiki-source-5b17eed48326451d04003492
    resource: repo://qknow-ui/package.json
  - id: openwiki-source-e5b33da62113365ac2db3a95
    resource: repo://sql/nebula/README.md
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 工程规范与质量保障

qKnow 的工程约束不集中在一个文件里，而是分层落在四处：`AGENTS.md`（项目概览与命令）、`.qoder/rules/*.md`（机器可读的强制规则）、`CONTRIBUTING.md`（人类协作流程）、`Makefile`（唯一命令入口）。质量保障的重心也很明确——**业务层的自动化测试几乎是空白，投入集中在图存储契约层**；其余质量靠编译检查、ESLint 与人工评审兜底。

## 规则文件的三种触发方式

`.qoder/rules/` 下四个文件通过 frontmatter 的 `trigger` 区分生效时机：

| 文件 | 触发方式 | 约束对象 |
|---|---|---|
| `backend-layering.md` | `always_on` | 包名根路径、api/biz 拆分、framework 复用、启动入口唯一 |
| `commit-pr.md` | `model_decision` | 分支命名、Commit 格式、PR 描述语言 |
| `db-migration.md` | `model_decision` | MySQL/Neo4j/Weaviate 等有状态存储的变更同步 |
| `frontend-style.md` | `glob: qknow-ui/src/**` | 前端技术栈、Lint 命令、目录归属、可视化库选型 |

后端分层规则的四条要求是：包根统一 `tech.qiantong.qknow`；业务模块一律拆 `-api` / `-biz`；新能力优先复用 `qknow-framework`；启动入口只在 `qknow-server`，业务模块内不得出现 `main` 方法。具体的包结构与落位清单见[后端模块分层](../backend/module-layering.md)。

数据变更规则要求 MySQL 结构变更同步 `sql/mysql/`、Neo4j 同步 `sql/neo4j/`，Mapper 改动与实体、XML 三处一致，并对 Weaviate/Neo4j 这类有状态服务评估存量兼容与迁移步骤。

## Makefile 是唯一命令入口

`Makefile` 首行就把自己定义为"构建/测试/运行/前端的唯一真相源"，并要求 AI 助手与人类贡献者一律通过它操作，避免长命令散落。`make help` 的输出来自各目标后的 `##` 注释，新增目标只要补注释就会自动出现在帮助里。

| 目标 | 实际动作 |
|---|---|
| `env-check` | 打印 JDK/Maven 版本；检查 `~/.m2` 中是否已有 aspose-cells 21.8 与 aspose-words 15.8.0，缺失则用 `install:install-file` 从 `lib/` 自动安装 |
| `compile` | `mvn -q -T 1C compile -DskipTests`，并行快速编译检查 |
| `test` / `test-module M=<路径>` | `mvn test`；单模块用 `mvn test -pl <M> -am`，连同其依赖模块一起跑 |
| `build` / `pkg` | 全量 `clean install -DskipTests`；`pkg` 用 `maven.test.skip=true` 只打包 |
| `dev` | 先 `install -pl qknow-server -am`，再 `spring-boot:run`，`SPRING_PROFILE` 可覆盖 profile |
| `ui-install` / `ui-dev` / `ui-build` / `ui-lint` / `ui-lint-fix` | 前端依赖安装（指定 npmmirror 源）、开发、生产构建、ESLint 检查与自动修复 |

一个已知不一致：Makefile 的 `dev` 注释、`AGENTS.md` 与 `.qoder/rules/backend-layering.md` 都写"默认端口 8090"，但 `qknow-server/src/main/resources/application.yml` 中 `server.port` 实际为 **8099**。以配置文件为准。

## 前端规范

前端规范的可执行部分全部在 ESLint：

- `qknow-ui/eslint.config.js` 使用 flat config，组合 `@eslint/js` 的 `recommended` 与 `eslint-plugin-vue` 的 `flat/essential`，再叠加项目自定义规则（如 `no-var: error`、`no-multiple-empty-lines`、`vue/no-mutating-props: error`、`vue/custom-event-name-casing: error`）。
- `package.json` 只暴露两个检查脚本：`eslint:lint`（`eslint src`）与 `eslint:fix`（`eslint src --fix`），没有单独的 format 脚本。
- `.eslintignore` 排除 `dist`、`public`、`docs`、`node_modules`、`src/mock` 与自动生成声明文件。

规则文件里写着"Prettier 负责格式，ESLint 负责风格与错误检查"，但 `qknow-ui` 既没有安装 prettier 依赖，也没有 `.prettierrc` 配置文件——实际生效的格式约束来自编辑器默认行为与 ESLint 规则，不要假设存在 Prettier 管道。

目录归属约定：页面视图按业务域放 `src/views/{app,dm,ext,kmc,system}`，通用组件放 `components`，接口封装放 `api`；画布统一用 AntV X6/G6，图谱与图表用 vis-network / ECharts，不新增同类可视化库。

## 提交与 PR 规范

- **分支**：`类型/简短描述`，类型限定 `feature` / `fix` / `docs` / `style` / `refactor` / `test`，目标分支优先 `develop`。
- **Commit**：`<type>(<scope>): <subject>`，subject 不超过 50 字符、首字母小写、句尾不加句号；`body` 可选，用空行与 subject 分隔。
- **PR**：描述必须用中文，按 `CONTRIBUTING.md` 的模板填写五个部分——PR 目的（含关联 Issue）、实现内容、测试情况、其他说明（是否不兼容变更 / 是否需文档同步）、截图或录屏。
- **前提**：本地已完成单元与功能测试、已同步上游代码解决冲突、改动范围与 Issue 一致；重大功能需先在 Issue 或讨论区达成共识。
- 不符合规范（分支错误、描述不完整、代码质量不达标）的 PR 会被拒绝并说明原因。

## SQL 与图 Schema 脚本管理

`sql/` 按存储引擎分目录，更新方式截然不同：

- **`sql/mysql/initialization/`**：全量初始化脚本，每个版本一个快照（`qknow-v2.0.0.sql` 一直到 `qknow-v2.4.3.sql`，另有 `latest初始化.sql` 与 `quartz.sql`）。新环境直接跑最新快照。
- **`sql/mysql/upgrade/`**：增量升级，目录名即版本区间（如 `v2.4.2 upgrade v2.4.3`），内部固定三件套——`<版本>-update.sql`（结构）、`<版本>-update-data.sql`（数据）、`<版本>readme.md`（升级说明，区分"全新环境"与"存量环境"两条路径，并要求存量环境先备份、严格按顺序执行）。
- **`sql/neo4j/`**：目前只有 `neo4j.dump` 数据快照。
- **`sql/nebula/`**：由人工在 `nebula-console` 中按序执行 `01_space.ngql` → `02_tag_edge.ngql` → `03_index.ngql`，程序本身**不执行任何 DDL**。

Nebula 侧有两条约束必须一起遵守：

1. `CREATE INDEX` 只登记，需 `REBUILD` 且重建是异步的，`SHOW TAG INDEX STATUS` 全部 `FINISHED` 之前不能把 `graph.engine` 切成 `nebula`；索引未就绪时适配器启动只记 WARN，依赖索引的查询会抛明确错误而不是返回空结果。
2. 每次 Schema 变更都要同步修改 Java 侧 `NebulaSchema` 常量，并在 `sql/nebula/README.md` 的变更记录表登记原因与生效版本；否则启动自检会因"标签枚举与登记表不一致"直接阻止启动。README 还固化了几个易错点：Space 名必须与 `NEBULA_SPACE` 一致、`vid_type` 必须是 `INT64`、索引长度必须等于列长度。

## 测试策略

后端测试规模很小：全仓库 `src/test` 下只有 9 个 Java 文件，其中 4 个在 `qknow-framework/qknow-graph`。`DmTest`、`KmcTest`、`ExampleTest` 这类业务模块测试是空桩（只有一个空的 `test()` 方法，`@SpringBootTest` 被注释掉），`qknow-server/src/test/.../ProjectRenamer` 则是改包名的命令行工具而非测试。

真正的测试资产是图存储契约测试，设计上有三个刻意选择：

**1. 抽象骨架只依赖 `GraphStore`。** `GraphStoreContractTest` 是抽象类，用 `protected abstract GraphStore store()` 让子类注入实现，用例内部不接触任何驱动类型。每个用例用 `ThreadLocalRandom` 生成随机 `task_id` 作为命名空间，`@AfterEach` 就地删除自己写入的 `ExtUnStruck` 与 `GraphEntity` 顶点，不依赖清库，保证并发与重复执行互不干扰。

**2. 用例固定的是跨引擎语义，而不是实现细节。** 覆盖的契约包括：`saveAll` 后必须把顶点标识写回实体、业务标签保留、未提升属性落库可读；同批数据写两次顶点数不变（写入幂等）；`findByAttributes` 能命中未提升属性；`mergeCreateNode` 同合并键只产生一个顶点；`mergeRelationship` 后 `relListMap` 必须包含 `id`/`startId`/`endId`/`startName`/`endName`/`relationType` 六个固定 key；`nodeListMap` 属性 key 必须带 `dynamic_properties_` 前缀且不泄漏 `com.vesoft` 驱动对象；`deleteRelationshipById` 在 Nebula 模式是"成功语义的 no-op"，不得影响已有关系。

**3. 两套实现用不同方式门控，保证 CI 不依赖外部数据库。**

- Neo4j 子类整类 `@Disabled`，原因是 `Neo4jGraphStore` 的两个依赖（`DynamicRepository`、`Neo4jClient`）都是 Spring Data 代理对象，纯 JUnit 无法手工构造；而给 `qknow-graph` 引入 `spring-boot-starter-test` 会把整个应用上下文拖进框架层的测试路径，与"框架层不反向依赖业务模块"的分层约定冲突。类注释写明了启用步骤：加 `@SpringBootTest` + `@ActiveProfiles("dev")`、注入 `GraphStore`、删除 `@Disabled`。
- Nebula 子类用四个 `@EnabledIfEnvironmentVariable` 门控 `NEBULA_HOSTS` / `NEBULA_USER` / `NEBULA_PASSWORD` / `NEBULA_SPACE`，四个变量齐备才执行；运行前需先执行 `sql/nebula` 三个脚本并等索引 `FINISHED`。

另有一个纯单元测试 `GraphIdTest` 专门守卫 VID 派生契约：同一业务键派生同一 vid、vid 恒为非负 63 位、2000 次抽样无碰撞、空键直接抛 `IllegalArgumentException`、`edgeId` 依赖两端 vid 与关系类型（方向或类型变化都产生不同 id）。这几点是 Nebula 侧"重复写入天然幂等"的前提，破坏任一条都会导致重复写入后顶点翻倍。

## 规格驱动变更：OpenSpec

`openspec/config.yaml` 声明 `schema: spec-driven`。一次变更的组织形态是固定的：

```
openspec/changes/<change-id>/
├── proposal.md      # Why / What Changes / Capabilities / Impact（含非目标）
├── design.md        # 现状核对、方案、老文件改动清单、决策
├── tasks.md         # 带 [x] 勾选的分组任务清单
└── specs/<capability>/spec.md
```

`specs/<capability>/spec.md` 用 `## ADDED Requirements` + `### Requirement:` + `#### Scenario:`（`WHEN`/`THEN` 形式）描述可验收行为。`openspec/specs/` 是变更归档后的主规格区，当前为空——说明本仓库的规格实践还停留在"单个在途变更"阶段。

已完成的 `add-nebula-graph-store` 是一个完整样例：proposal 明确了动机（Neo4j 耦合渗到业务层）、范围（只做可选引擎 + 配置切换，不做数据迁移与双写，默认行为不变）、两个仅 Nebula 模式的 BREAKING（单条关系删除降级为 no-op、`name` 模糊查询降级为受限全扫描），以及非目标（数据迁移、双写、引擎功能对齐、变长路径查询、自动建表建索引）。design.md 则以"关键现状事实（已核对）"开头，逐条列出标签值域封闭、默认查询路径、无跨语句原子性、变长路径查询是死代码等结论，再据此推导方案。

配套的 AI 命令与技能在 `.qoder/commands/opsx/`（`new`、`continue`、`apply`、`archive`、`verify` 等）与 `.qoder/skills/openspec-*`。工作流上的分工是：**OpenSpec 记录"为什么改、打算怎么改、还有哪些没做"，OpenWiki 记录"当前代码已经实现了什么"**。前者是意图与计划，后者是带证据的事实层；两者都会随仓库演进，但只有 OpenWiki 由 CI 定时重建。

## 文档自动化：OpenWiki

`openwiki/` 存放仓库 wiki，`quickstart.md` 是入口。`.github/workflows/openwiki-update.yml` 每天 08:00 UTC（`cron: "0 8 * * *"`）触发，也支持手动 `workflow_dispatch`：检出完整历史（`fetch-depth: 0`，否则 update 无法 diff 到上次记录的提交）、安装 `openwiki@0.9.0`、执行 `openwiki code --update --print`，然后删除瞬态 `openwiki/.run.json`，用 `peter-evans/create-pull-request` 在 `openwiki/update` 分支上创建提交信息为 `docs: update OpenWiki` 的 PR。即使 OpenWiki 执行失败，PR 也会保留失败前已完成的页面，使下次运行以这份进度为基线，最后再以非零退出码冒泡失败。

这是仓库当前**唯一**的 GitHub Actions 工作流——没有构建或测试流水线，编译与测试由贡献者在本地通过 `make compile` / `make test` 执行。`.gitee/` 下则是 Issue 与 PR 模板等协作资产。

## AI 协作护栏

`.qoder/settings.json` 把权限分成三段：

- **allow**：`make help/env-check/compile/test/test-module`、`make ui-lint/ui-lint-fix`、`mvn -v`、`mvn -pl *`、`npm run eslint:lint`、`npm run build:prod`，以及 `Read/Grep/Glob`。
- **deny**：`rm`、`sudo`、`curl`、`wget`、`git push --force`，以及 `Read(.env)`、`Read(.env.*)`、`Read(**/application-prod.yml)`。
- **ask**（即使命中 allow 也强制确认）：`mvn clean install`、`git commit`、`docker`、`make dev`、`make build`、`make pkg`。

同时通过 hooks 做运行时拦截：`PreToolUse(Bash)` 的 `block-dangerous.sh` 用正则拦截 `rm -rf`、fork bomb、`mkfs`、`dd if=`、`shutdown/reboot`、`chmod -R 777 /`、`git push -f`；`PreToolUse(Edit|Write)` 的 `protect-secrets.sh` 阻止编辑 `id_rsa`、`id_ed25519`、`*.pem`、`*.key`、`secrets/`、`application-prod.yml`；`PostToolUse(Edit|Write)` 的 `audit-log.sh` 把改动的文件路径追加到 `.qoder/hooks/audit.log`。团队共享的 `settings.json` 里不放密钥，敏感项一律留在 `settings.local.json`。

## 相关页面

- [后端模块分层](../backend/module-layering.md)：分层规则对应的实际包结构
- [双图引擎](../graph/dual-engine.md)：契约测试所守卫的 `GraphStore` 与两套实现
- [配置与部署](../operations/config-deploy.md)：Makefile 之外的运行期配置与环境变量
- [快速开始](../quickstart.md)：首次构建需要先跑的 `make env-check`
