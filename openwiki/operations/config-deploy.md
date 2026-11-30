---
type: 运维与配置说明
title: 配置与部署
description: 从项目根 .env 到 Spring Profile 多模块 yml 的配置加载链，以及 Makefile、deployment 启停脚本、Docker 镜像、DevContainer 与前端 Vite 代理四条部署路径的端口、日志、PID 与目录约定。
tags: [configuration, deployment, docker, devcontainer, vite-proxy, makefile]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-f7c89635dfc6efb0ecec007f
    resource: repo://.devcontainer/devcontainer.json
  - id: openwiki-source-6da8a375957bf9b9f92e62dd
    resource: repo://.devcontainer/Dockerfile
  - id: openwiki-source-8037e2358a2c4f9b2c722a11
    resource: repo://AGENTS.md
  - id: openwiki-source-77e40b432f73a67e90261408
    resource: repo://bin/restart.sh
  - id: openwiki-source-08838b935dcb2c9ccd8f3925
    resource: repo://package.sh
  - id: openwiki-source-2355f81d7cf522f8dbdaabd4
    resource: repo://pom.xml
  - id: openwiki-source-d65ddd7af0330ae9864a296e
    resource: repo://qknow-framework/qknow-ai/src/main/resources/application-ai-dev.yml
  - id: openwiki-source-3fa943c865ba3b179090a135
    resource: repo://qknow-framework/qknow-graph/src/main/resources/application-graph-dev.yml
  - id: openwiki-source-afe2bebb66f185b3289ec889
    resource: repo://qknow-framework/qknow-neo4j/src/main/resources/application-neo4j-dev.yml
  - id: openwiki-source-d2fe118fbc621ee1f4640684
    resource: repo://qknow-module-kmc/qknow-module-kmc-biz/src/main/resources/application-kmc-dev.yml
  - id: openwiki-source-0bcca7d05c55fa89846fbcad
    resource: repo://qknow-server/docker/build.sh
  - id: openwiki-source-feeefe3fa0b1bd5d5b0d6824
    resource: repo://qknow-server/docker/Dockerfile
  - id: openwiki-source-0d79434d7257beab6cc6a9fe
    resource: repo://qknow-server/pom.xml
  - id: openwiki-source-5cddb920169efc160c954891
    resource: repo://qknow-server/src/main/resources/application-dev.yml
  - id: openwiki-source-95430f00165edb2c60c57ad3
    resource: repo://qknow-server/src/main/resources/application.yml
  - id: openwiki-source-3bcc2aabbb00cd3b75f487c4
    resource: repo://qknow-ui/.env.development
  - id: openwiki-source-1bd43e4d0f9f42dcb9855ab0
    resource: repo://qknow-ui/.env.production
  - id: openwiki-source-a557b2011c6e967c1e8d0d62
    resource: repo://qknow-ui/vite.config.js
  - id: openwiki-source-668797a390c0d949bb6ac91d
    resource: repo://QUICKSTART.md
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 配置与部署

本页说明 qKnow 的配置从哪里来、如何被解析，以及同一套代码在本机、容器与 DevContainer 三种环境下的启动方式与约定差异。

## 配置分层与加载顺序

`qknow-server/src/main/resources/application.yml` 是唯一的配置入口，它本身只放全局项（`qknow.*` 元信息、`server`、`logging`、`token`、MyBatis-Plus、Swagger/Knife4j、上传大小限制），其余全部通过 `spring.config.import` 引入：

| 顺序 | 条目 | 作用 |
| --- | --- | --- |
| 1 | `optional:file:.env[.properties]` | 项目根 `.env` 作为键值源，供 `${...}` 占位符取值 |
| 2 | `optional:file:../.env[.properties]` | 兼容以 `qknow-server` 为工作目录启动（IDE 直接运行） |
| 3 | `application-${spring.profiles.active}.yml` | 服务自身的环境配置（dev 即 `application-dev.yml`） |
| 4 | `classpath:application-file-*.yml` | 文件模块 |
| 5 | `classpath:application-ai-*.yml` | AI/Weaviate 模块 |
| 6 | `classpath:application-system-*.yml` | 系统模块 |
| 7 | `classpath:application-ext-*.yml` | 知识抽取模块 |
| 8 | `classpath:application-neo4j-*.yml` | Neo4j 连接 |
| 9 | `classpath:application-graph-*.yml` | 图存储引擎开关与 Nebula 参数 |
| 10 | `classpath:application-kmc-*.yml` | 知识中心（Lucene 索引目录等） |
| 11 | `classpath:application-thirdparty-*.yml` | 第三方集成 |

由此得到两条工程约定：

- 模块自己的 `application-*-${profile}.yml` 随 jar 一起打包在各自模块的 `src/main/resources` 下，**不在 server 模块里**；新增模块若带配置，必须回到这份 import 列表登记，否则 profile 生效了也读不到。
- 前两条是 `optional:`，缺 `.env` 不会让启动失败，而是让占位符解析为空字符串 —— 故障会在数据源初始化阶段才暴露（见"已知边界"）。

`spring.profiles.active` 默认 `dev`，启动脚本与 Docker 分别用 `-Dspring.profiles.active=` 覆盖为 `dev` / `prod`。

## .env 占位符链

中间件连接值不在 yml 里写死，而是全部走占位符：

| 变量 | 消费位置 | 缺省 |
| --- | --- | --- |
| `MYSQL_URL` / `MYSQL_USERNAME` / `MYSQL_PASSWORD` | `application-dev.yml` 的 `mysql.url/username/password` | 空串 |
| `SPRING_DATA_REDIS_HOST` | `application-dev.yml` 的 `spring.data.redis.host` | 空串 |
| `NEO4J_URI` / `NEO4J_USER` / `NEO4J_PASSWORD` | `application-neo4j-dev.yml` 的 `spring.neo4j.*` | 空串 |
| `QKNOW_GRAPH_ENGINE` | `application-graph-dev.yml` 的 `graph.engine` | `neo4j` |
| `NEBULA_HOSTS` / `NEBULA_USER` / `NEBULA_PASSWORD` / `NEBULA_SPACE` | `application-graph-dev.yml` 的 `graph.nebula.*` | 空串 |
| `NEBULA_POOL_MAX_SIZE` / `NEBULA_TIMEOUT_MS` / `NEBULA_BATCH_SIZE` / `NEBULA_QUERY_LIMIT` / `NEBULA_INDEX_WAIT_MS` | 同一文件的连接池与批处理阈值 | 10 / 5000 / 200 / 10000 / 30000 |

读取 `.env` 有两条并行通道：Spring 侧靠上面那两条 `optional:file`（`.properties` 语法解析），脚本侧靠 `deployment/start.sh` 逐行 `export`，使 `${...}` 在任意工作目录下都能取到值。`.env` 与 `.devcontainer/devcontainer.env` 均被 `.gitignore` 排除，仓库只提供模板 `.env.example`。

`application-graph-dev.yml` 的注释明确了一条边界：**引擎是"实现选择"而不是环境差异**，取值只允许 `neo4j` / `nebula`，且配置文件内不得出现明文地址与账号。

## 数据源与中间件（dev）

`application-dev.yml` 用 `datasource.type: mysql` 做**主数据源选择开关**，`dynamic.datasource.master` 的连接参数写成 `${${datasource.type}.driver-class-name}` / `${${datasource.type}.url}` 这样的二级占位符，因此切库只需改 `datasource.type`，同文件已预留 `dm8` / `kingbase8` / `oracle` 三套 `driver-class-name` + `url` 块（账号密码留空）。

其余默认值：

- Redis：端口 6379、`database: 3`、lettuce 池 min-idle 0 / max-idle 8 / max-active 8、超时 10s；
- Druid：`initial-size` 5、`maxActive` 20、`maxWait` 60000、`validationQuery: SELECT 1 FROM DUAL`、`filters: stat,slf4j`、慢 SQL 阈值 5000ms；监控页 `/druid` 默认账号 `qknow / qknow123456`；
- 工作流：`flow.enable: false`，地址 `http://127.0.0.1:26859/`，未启用时只影响工作流相关功能。

## 端口与运行目录

`server.port` 当前为 **8099**，但同一行上方的注释仍写着"默认为8090"——这是历史残留，不是有效值。`AGENTS.md` 与 `QUICKSTART.md` 里的 8090 同样属于陈旧描述。

端口在各处的实际取值：

| 位置 | 端口 | 说明 |
| --- | --- | --- |
| `application.yml` `server.port` | 8099 | 进程实际默认值 |
| `deployment/start.sh` | 8099 | 显式 `--server.port` 覆盖，可用 `SERVER_PORT` 改 |
| `qknow-ui/vite.config.js` 代理 | 8099 | `/dev-api`、`/v3/api-docs` 的 target |
| `.devcontainer/devcontainer.json` | 8099 | `forwardPorts` |
| `qknow-server/docker/Dockerfile` | 8090 | `EXPOSE` + `CMD --server.port=8090`，容器内固定 8090 |
| `qknow-server/docker/build.sh` | 8090 | `docker run -p 8090:8090` |

工作目录同样是契约：`qknow.profile: ${user.dir}/upload/` 与 logback 的 `logs/` 都是相对工作目录解析，所以启动脚本必须先 `cd` 到项目根再拉起进程，否则上传目录与日志会落到意外位置。

## 统一命令入口：Makefile

根目录 `Makefile` 自称"构建/测试/运行/前端的唯一真相源"，所有目标都带 `##` 说明并通过 `make`（等于 `make help`）列出：

| 目标 | 行为 |
| --- | --- |
| `env-check` | 打印 java/mvn 版本；缺失时自动把 `lib/` 下两个 aspose jar `install:install-file` 到 `~/.m2` |
| `build` | `mvn clean install -DskipTests` |
| `compile` | `mvn -q -T 1C compile -DskipTests`（并行快速编译） |
| `test` / `test-module M=<模块路径>` | 全量测试 / `mvn test -pl <模块> -am` |
| `dev` | 先 `install -pl qknow-server -am`，再 `spring-boot:run -Dspring-boot.run.profiles=$(SPRING_PROFILE)`，`SPRING_PROFILE` 默认 `dev` |
| `pkg` | `mvn -Dmaven.test.skip=true clean package`（等价 `package.sh`） |
| `ui-install` / `ui-dev` / `ui-build` / `ui-lint` / `ui-lint-fix` | 前端依赖、开发服务器、生产构建、ESLint 检查与修复，统一使用 npmmirror 镜像 |

`env-check` 之所以必须存在，是因为两个 aspose jar 不在公共仓库，缺失会直接让构建失败。

## 本机启停：deployment 脚本

`deployment/start.sh` 与 `stop.sh` 是一对可被环境变量覆盖的 POSIX sh 脚本，默认值：

| 变量 | 默认 | 说明 |
| --- | --- | --- |
| `PROFILE` | `dev` | 作为 `-Dspring.profiles.active` |
| `SERVER_PORT` | `8099` | 传给 `--server.port` |
| `JAR_PATH` | `qknow-server/target/qknow-server.jar` | 与 `qknow-server` 的 `finalName` 对齐 |
| `JVM_XMS` / `JVM_XMX` | `512m` / `2g` | 另加 `-server -Djava.security.egd=file:/dev/./urandom` |
| `START_TIMEOUT` | `180` | 等待端口就绪的最长秒数 |
| `PORT_GRACE` | `5` | 端口被占用时的复查等待秒数 |
| `LOG_DIR` | `deployment/logs` | PID 与 stdout 日志目录 |
| `START_UI` / `UI_PORT` / `UI_START_TIMEOUT` | `1` / `80` / `60` | 是否顺带拉起前端 vite |

启动流程是一串前置检查：加载 `.env` → 校验 `java` 与 jar 存在 → **拒绝重复启动**（注释说明双实例会因 `indexDir/` 下的 `write.lock` 冲突而失败）→ 用 `lsof` 检查端口占用并给出 `SERVER_PORT=9000` 的替代建议 → `nohup` 启动并写 PID → 每秒 `nc -z` 探测端口，进程退出则打印最后 40 行日志 → 就绪后按需启动前端。

日志与 PID 约定：

- `deployment/logs/qknow-server.pid`、`stdout.log`（超过 50MB 自动归档为带时间戳的同名文件）、`qknow-ui.pid`、`ui-stdout.log`；
- 业务日志仍由 logback 写到项目根 `logs/`（`info.log` / `warn.log` / `error.log`）。

进程定位采用"PID 文件优先、命令行回退"：回退匹配要求可执行名为 `java*` **且**命令行含 `qknow-server.jar`，前端则要求 `node*` 且同时含 `qknow-ui` 与 `vite`，以避免误抓 shell 子进程。

前端启动是尽力而为：`node`/`npm` 缺失或 `node_modules` 未安装时只打印提示并跳过，不影响后端启动结果。

`stop.sh` 与 `start.sh` 共用 `APP_NAME` / `LOG_DIR` 约定：先 `SIGTERM`，在 `STOP_TIMEOUT`（默认 30s）内未退出才强杀；前端同理，`UI_STOP_TIMEOUT` 默认 10s，`STOP_UI=0` 可只停后端。

## Docker 镜像

`qknow-server/docker/Dockerfile` 基于 `eclipse-temurin:17-jre`（从阿里云私有镜像仓库拉取），设置 `LANG/LC_ALL=C.UTF-8`、`TZ=Asia/Shanghai`，把 `./target/*.jar` 拷成 `qknow.jar`，`EXPOSE 8090`，入口为 `java -Xms512m -Xmx2g -Dspring.profiles.active=prod -jar qknow.jar`，`CMD` 再补 `--server.port=8090`。

即容器内的端口与 profile 是被**固定**的：源码默认 8099 在容器里不生效，且容器内必须能提供 `prod` profile 的配置与 `.env`（或其等价环境变量）。

`qknow-server/docker/build.sh` 是本地一键循环：`docker rmi qiantong/qknow:2.4.1` → `docker build --no-cache` 并注入 HTTP 代理 build-arg → `docker run -d --name qknow -p 8090:8090`。注意脚本里的镜像 tag 是 `2.4.1`，与当前版本 `2.4.3` 不一致，属于需要随版本手动维护的值。

根 `pom.xml` 另有一组 Maven 侧镜像开关，默认全部"只打印不执行"以防误操作：`docker.hub` 指向阿里云私有仓库、`docker.repo` 为 `${project.name}-ce`、`docker.tag` 为 `${project.version}`，而 `docker.print.skip` / `docker.build.skip` / `docker.push.skip` 三个属性默认都是 `true`。

## DevContainer

`.devcontainer/` 提供容器化开发环境，基于 `mcr.microsoft.com/devcontainers/base:ubuntu-22.04` 自行安装 JDK 17、Maven 3.9.6（软链到 `/opt/maven`）与 Node 18。

`devcontainer.json` 的关键约定：

- `workspaceMount` 把宿主机项目 bind 到 `/workspace/qKnow`；
- `runArgs` 注入 `--add-host=host.docker.internal:host-gateway`（容器内经此名访问宿主机中间件）与 `--env-file .devcontainer/devcontainer.env`；
- 中间件连接值**不在** `devcontainer.json` 里写死，而是放在被 gitignore 的 `devcontainer.env` 中，由 env-file 注入，与 `.env` 同名变量约定一致；
- `forwardPorts: [8099]`；`postCreateCommand` 依次校验 java / mvn / node 并打印就绪。

## 前端配置与代理

前端有独立的 `.env.development` / `.env.production`，与后端 `.env` 无关：

| 键 | 开发 | 生产 |
| --- | --- | --- |
| `VITE_APP_BASE_API` | `/dev-api` | `/prod-api/` |
| `VITE_APP_AUTH_TYPE` | `client` | `client`（可选 `sso`） |
| `VITE_APP_MODE` | `demo` | `demo` |
| `VITE_BUILD_COMPRESS` | — | `gzip` |
| `VITE_APP_FLOW_API` | `http://localhost:26859` | `http://127.0.0.1:26859` |

`vite.config.js` 中开发服务器 `port: 80`、`host: true`、`open: true`，四条代理规则：

| 前缀 | 目标 | 处理 |
| --- | --- | --- |
| `/dev-api` | `http://localhost:8099` | `rewrite` 去掉前缀 |
| `/v3/api-docs` | `http://localhost:8099` | 原样转发 |
| `/flyflow-api` | `VITE_APP_FLOW_API` | 去掉前缀 |
| `/kkfileview` | `http://localhost:28012` | 保留前缀（kkFileView 自带 context-path） |

生产构建 `base` 为 `/`（域名根路径），产物 `qknow-ui/dist/` 交给 Nginx 等静态服务器托管，并把 `VITE_APP_BASE_API`（`/prod-api/`）反向代理到后端 8099；`.env.production` 打开 gzip 后构建会一并产出 `.gz`。绑定 80 端口在 macOS/Linux 上可能需要特权，报 `EACCES` 时改用 `npx vite --port 5173`，代理目标无需改动。

## 已知边界

- **端口有三种口径**：源码/脚本/前端代理为 8099，Docker 镜像固定 8090，而 `AGENTS.md`、`QUICKSTART.md` 与 `application.yml` 注释仍写 8090。跨环境排障时以实际进程参数为准。
- **缺 `.env` 不会立即报错**：`optional:` 前缀让 Spring 静默跳过，故障延后到数据源初始化，表现为连接串为空的驱动异常。
- **`bin/restart.sh` 的命令行有问题**：`-jar` 被放在 `-Djava.security.egd` 与 `-Dspring.profiles.active` 之前，JVM 会把后一个 `-D` 参数当作 jar 路径解析；同时它直接 `kill -9` 且把输出丢进 `/dev/null`，只适合作为极简重启占位。生产请用 `deployment/start.sh` / `stop.sh`。
- **Weaviate 参数是明文**：`application-ai-dev.yml` 里直接写了 `host` 与 `apiKey`，与"连接值只从 `.env` 取"的约定不一致。
- **版本与文档漂移**：`build.sh` 的镜像 tag 停在 `2.4.1`；`QUICKSTART.md` 仍要求 JDK >= 1.8，而根 pom 的 `java.version`、DevContainer 与 Docker 基镜像都是 17。
- **多实例不可行**：Lucene 索引目录共享一个 `write.lock`，因此同一工作目录只能跑一个后端实例，`start.sh` 的重复启动检查正是为此存在。

## 相关页面

- [架构总览](../architecture/overview.md) —— 模块划分与运行时拓扑
- [工程规范与协作流程](../engineering/conventions.md) —— Makefile 目标背后的构建与提交约定
- [图存储双引擎](../graph/dual-engine.md) —— `graph.engine` 开关与 Nebula 参数的实际消费方
- [知识中心与 RAG](../knowledge/kmc-rag.md) —— `lucene.indexPath` 与 Weaviate 配置的使用场景
