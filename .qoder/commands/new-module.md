---
description: 生成符合 qKnow 分层规范的新业务模块骨架（-api / -biz 双子模块）
---
为 qKnow 创建业务模块 `$1`：
- 在根 pom 下新增 `qknow-module-$1`，拆 `-api`（接口/DTO/枚举）与 `-biz`（Service/Mapper/Controller）
- 包名根：`tech.qiantong.qknow.module.$1`
- 参照既有模块（如 qknow-module-dm）的结构与命名，勿在 -biz 内新增 main 方法
- 复用 qknow-framework 已有组件，不要重复造轮子
先输出目录结构与待创建文件清单，等我确认后再逐个生成。
