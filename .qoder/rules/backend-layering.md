---
trigger: always_on
---

# 后端分层规范

- 包名根路径统一为 `tech.qiantong.qknow`。
- 业务模块一律拆为 `-api`（对外接口/DTO/枚举）与 `-biz`（实现/Service/Mapper/Controller）两个子模块，改动前先确认落位层级。
- 新增能力优先复用 `qknow-framework` 下已有组件（common/mybatis/redis/security/neo4j 等），避免重复造轮子。
- 启动入口在 `qknow-server`（QKnowApplication），默认端口 8090，勿在业务模块内新增 main 方法。
