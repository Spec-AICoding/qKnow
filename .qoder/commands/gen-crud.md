---
description: 为指定实体生成 MyBatis-Plus CRUD 全套（Controller/Service/Mapper/DTO）
---
针对实体 `$1` 生成标准 CRUD：
- Mapper 继承 MyBatis-Plus BaseMapper；Service 分接口(api)与实现(biz)
- DTO：ReqDTO / RespDTO 分开，放 -api 层
- Controller 返回统一响应体，加权限注解，遵循既有分层
- 附对应 unit test 骨架
落位前先展示各文件的完整路径。
