---
description: 生成 http-demo 用的 REST Client .http 请求
---
为 `$1` 生成可放入 http-demo/ 的 .http 请求：
- base url 走 /dev-api 代理，服务端口 8090
- 变量引用 rest-client.env.json，含鉴权头占位
- CRUD 全覆盖，请求/期望响应注释
