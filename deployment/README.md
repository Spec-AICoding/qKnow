# 前端编译与启动

本文档只提供 `qknow-ui`（Vue 3 + Vite 5）的编译/启动速查。后端启停见 `deployment/start.sh`、`deployment/stop.sh`。

## 前提

- Node.js >= 16
- 后端服务已在 **8099** 端口运行（端口取自 `qknow-server/src/main/resources/application.yml` 的 `server.port`）：

```bash
sh deployment/start.sh
```

命令一律走根目录 `Makefile` 的统一目标（`make help` 查看全部），避免散落长命令。

## 一、本地开发启动

```bash
make ui-install   # 首次或依赖变更时执行：npm install（npmmirror 镜像）
make ui-dev       # 启动 Vite 开发服务器，热更新
```

等价原始命令（在 `qknow-ui/` 目录下）：

```bash
npm install --registry=https://registry.npmmirror.com
npm run dev
```

- 访问地址：`http://localhost`（`qknow-ui/vite.config.js` 中 `server.port: 80`，`open: true` 会自动开浏览器）
- 环境变量文件：`qknow-ui/.env.development`（页面标题、API 前缀、认证模式 `client`/`sso`、运行模式等）
- 演示账号：`qKnow / qKnow123`

### 代理配置

| 前缀 | 目标 | 说明 |
| --- | --- | --- |
| `/dev-api` | `http://localhost:8099` | 后端主接口，`VITE_APP_BASE_API` 指定前缀 |
| `/v3/api-docs` | `http://localhost:8099` | 接口文档 |
| `/flyflow-api` | `VITE_APP_FLOW_API` | 工作流服务，未启动仅影响该功能 |
| `/kkfileview` | `http://localhost:28012` | 文档预览容器，未启动仅影响预览 |

### 80 端口被占用或无权限

macOS/Linux 上绑定 80 属特权端口，若报 `EACCES` / `permission denied`，临时换端口即可，代理目标不用改：

```bash
cd qknow-ui && npx vite --port 5173
```

## 二、生产编译

```bash
make ui-build             # = npm run build:prod，产物 qknow-ui/dist/
```

预发布环境：

```bash
cd qknow-ui && npm run build:stage   # vite build --mode staging
```

- 产物目录 `qknow-ui/dist/` 为静态文件，交给 Nginx 或任意静态服务器托管，并需把 `VITE_APP_BASE_API`（生产为 `/prod-api/`）反向代理到后端 8099
- `base` 为 `/`，即默认部署在域名根路径；子路径部署需同步调整 `qknow-ui/vite.config.js` 的 `base`
- 压缩：`.env.production` 中 `VITE_BUILD_COMPRESS = gzip`，构建时一并产出 `.gz`
- 本地预览构建结果：`cd qknow-ui && npm run preview`

## 三、代码检查

```bash
make ui-lint      # eslint src
make ui-lint-fix  # eslint src --fix
```
