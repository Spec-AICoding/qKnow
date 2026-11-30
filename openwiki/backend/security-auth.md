---
type: concept
title: 认证与权限
description: qKnow 的登录链路、JWT 与 Redis 会话、Spring Security 过滤链、RBAC 菜单权限、数据权限与 XSS/限流等安全防护，以及前端动态路由的协作方式。
tags: [security, authentication, jwt, rbac, spring-security]
verified:
  - by: openwiki/0.9.0
    at: 2026-11-21T15:52:08.469Z
sources:
  - id: openwiki-source-167ec49ba3f5addb36c41704
    resource: repo://qknow-framework/qknow-common/src/main/java/tech/qiantong/qknow/common/filter/XssFilter.java
  - id: openwiki-source-57ea2937a519c7d761df7f6d
    resource: repo://qknow-framework/qknow-config/src/main/java/tech/qiantong/qknow/config/FilterConfig.java
  - id: openwiki-source-f137ba60af58f11c76276044
    resource: repo://qknow-framework/qknow-config/src/main/java/tech/qiantong/qknow/config/ResourcesConfig.java
  - id: openwiki-source-bbdc60f03410c486103d9da4
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/aspectj/DataScopeAspect.java
  - id: openwiki-source-b9d95eb595005ce2522dbbcd
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/aspectj/RateLimiterAspect.java
  - id: openwiki-source-d3de237501e9fe7e0848b609
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/config/properties/PermitAllUrlProperties.java
  - id: openwiki-source-a0a9786efd0a15cd76ec97f4
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/config/SecurityConfig.java
  - id: openwiki-source-f2627a099b0f5439efeed2fe
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/filter/JwtAuthenticationTokenFilter.java
  - id: openwiki-source-e5bba0f8ba37903449b25ede
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/handle/LogoutSuccessHandlerImpl.java
  - id: openwiki-source-695e36b1f5c3871cd069eafa
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/web/exception/GlobalExceptionHandler.java
  - id: openwiki-source-c1b48d62314792c7045fbab3
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/web/service/PermissionService.java
  - id: openwiki-source-c1c607c287bddf2db26292ef
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/web/service/SysLoginService.java
  - id: openwiki-source-db8b6a3becc4a14399e47576
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/web/service/SysPasswordService.java
  - id: openwiki-source-e083201bc3c3c6012b1fe49e
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/web/service/SysPermissionService.java
  - id: openwiki-source-0ee2cd53370601efb1fcff80
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/web/service/TokenService.java
  - id: openwiki-source-3140574a7f705682fd2c9bcc
    resource: repo://qknow-framework/qknow-security/src/main/java/tech/qiantong/qknow/security/web/service/UserDetailsServiceImpl.java
  - id: openwiki-source-4fab14df5335418a28159b92
    resource: repo://qknow-module-system/qknow-module-system-api/src/main/java/tech/qiantong/qknow/module/system/service/impl/SysMenuServiceImpl.java
  - id: openwiki-source-f6d17f8c6c74a2cf157a0631
    resource: repo://qknow-module-system/qknow-module-system-biz/src/main/java/tech/qiantong/qknow/module/system/controller/admin/system/SysLoginController.java
  - id: openwiki-source-95430f00165edb2c60c57ad3
    resource: repo://qknow-server/src/main/resources/application.yml
  - id: openwiki-source-8bae2dcd4414e80cddc5bc91
    resource: repo://qknow-ui/src/permission.js
  - id: openwiki-source-e19fcc517710e38364e1fbaa
    resource: repo://qknow-ui/src/store/system/permission.js
  - id: openwiki-source-af7af13ead142d78b4f38a83
    resource: repo://qknow-ui/src/utils/auth.js
  - id: openwiki-source-7e0593292482aceccc407b44
    resource: repo://qknow-ui/src/utils/request.js
generated: { by: "claude-code", at: "2026-11-21T15:52:08.469Z" }
---

# 认证与权限

qKnow 的安全体系是"JWT 做凭据、Redis 做会话、Spring Security 做拦截、数据库做 RBAC"的组合。前端只持有一个 token，后端每次请求都通过过滤器还原 `LoginUser`，再按菜单权限字符串判定接口可见性。

## 认证模式

- **账号密码登录**（默认）：前端 `POST /login`，提交 `LoginBody`（username/password/code/uuid），返回 `token`。
- **SSO 模式**：当 `VITE_APP_AUTH_TYPE=sso` 时，未登录访问会被前端重定向到 `VITE_APP_SERVER_URL/oauth2/authorize?response_type=code&client_id=...`，回调落在 `/sso`；后端在 SecurityConfig 中放行 `/oauth2/**`、`/sso/**` 等路径。
- 可选 **外部流程引擎联动**：`flow.enable=true` 时，登录成功后 `SysLoginController` 会调用 `flow.url + login/auto` 通知外部流程系统。

## 登录链路

`POST /login` → `SysLoginController.login` → `SysLoginService.login`，内部顺序为：

1. **验证码校验**：`validateCaptcha` 读取系统配置中的验证码开关；开启时校验 `code + uuid` 对应的图形验证码。
2. **前置校验**：用户名、密码长度等基础合法性。
3. **身份认证**：构造 `UsernamePasswordAuthenticationToken` 交给 `AuthenticationManager`（`DaoAuthenticationProvider` + `BCryptPasswordEncoder`）。它会调用 `UserDetailsServiceImpl.loadUserByUsername`：
   - 用户不存在、已删除（`delFlag`）、已停用（`status`）都会直接抛出业务异常；
   - 通过后进入 `SysPasswordService.validate` 做密码比对与错误计数。
4. **组装 LoginUser**：`createLoginUser` 把用户、部门与 `SysPermissionService.getMenuPermission(user)` 得到的权限集合封装为 `LoginUser`。
5. **签发令牌**：`TokenService.createToken` 生成 UUID 作为会话键，写入 JWT 的 `LOGIN_USER_KEY` claim；`LoginUser` 本体存入 Redis（key 为 `login_tokens:` + UUID），有效期取 `token.expireTime`。
6. **记录登录**：`AsyncManager` 异步写登录日志，并更新用户最后登录信息。

因此 JWT 本身不携带权限，只携带一个可以在 Redis 中查到会话的 UUID——这是"可主动踢下线"的关键：登出或管理员强制失效时删除 Redis 键即可。

## 请求鉴权链路

`JwtAuthenticationTokenFilter`（`OncePerRequestFilter`）注册在 `UsernamePasswordAuthenticationFilter` 之前：

1. 从请求头 `Authorization` 取出令牌；
2. 解析 JWT 得到 UUID，用 `login_tokens:<uuid>` 从 Redis 读取 `LoginUser`；
3. 调用 `verifyToken`：若距过期不足 20 分钟，自动刷新 Redis 过期时间与 `expireTime`（滑动续期）；
4. 构造 `UsernamePasswordAuthenticationToken` 写入 `SecurityContextHolder`，后续 `@PreAuthorize` 才能取到权限。

SecurityConfig 的整体策略：

- `csrf.disable()`：无状态接口不需要 CSRF token；
- `SessionCreationPolicy.STATELESS`：完全不创建 HttpSession；
- 匿名放行：`/login`、`/register`、`/captchaImage`、静态资源、`/swagger-ui.html`、`/v3/api-docs/**`、`/druid/**`、`/websocket/**`、`/oauth2/**`、`/api/app/**`、`/docs/**` 等；`DispatcherType.ASYNC` 放行以支持 SSE；
- 其余请求一律 `authenticated()`；
- 开发时可用 `@Anonymous` 注解标记匿名接口，`PermitAllUrlProperties` 在启动时扫描所有 `@RequestMapping` 方法/类，把命中注解的路径（路径变量替换为 `*`）加入 `permitAll` 列表。

## RBAC 权限模型

权限字符串是贯穿前后端的契约，形如 `kg:knowledge:category:list`：

- **后端判定**：`PermissionService` 以 bean 名 `ss` 注册，提供 `hasPermi`、`lacksPermi`、`hasAnyPermi`、`hasRole`。控制器写 `@PreAuthorize("@ss.hasPermi('...')")`，方法级安全由 `@EnableMethodSecurity(prePostEnabled = true)` 开启。
- **通配规则**：权限集合包含 `*:*:*` 时视为拥有一切权限；`SysPermissionService.getMenuPermission` 对 `user.isAdmin()` 直接授予 `*:*:*`，`getRolePermission` 则授予 `admin` 角色。
- **权限来源**：普通用户按"用户 → 角色 → 菜单"聚合，`SysMenuServiceImpl.selectMenuPermsByRoleId` 汇总每个角色的菜单权限串。
- **登录后信息**：`GET /getInfo` 返回 `user`、`roles`、`permissions`；`GET /getRouters` 返回由菜单树构建的 `RouterVo` 列表（目录/菜单/按钮类型），前端据此渲染侧边栏。

## 前端如何协作

- **令牌存储**：`qknow-ui/src/utils/auth.js` 把 token 存在 Cookie `Admin-Token`；`request.js` 为每个请求加 `Authorization: Bearer <token>`。
- **401 处理**：响应码为 401 时弹窗提示"登录状态已过期"，确认后调用 `logOut()` 清理并跳转登录页。
- **路由守卫**（`permission.js`）：
  - 白名单：`/login`、`/register`、`/sso/login`、`/sso`、`/app/graphExploration/2`；
  - 有 token 且 `userStore.roles` 为空 → `getInfo()` → `permissionStore.generateRoutes()` → 逐条 `router.addRoute()`，然后 `next({...to, replace: true})` 确保动态路由已挂载；
  - 无 token 且非 SSO → 跳 `/login?redirect=...`；SSO 模式 → 跳 `oauth2/authorize`。
- **动态路由映射**：`permission` store 调 `/getRouters`，`filterAsyncRouter` 把后端返回的 `component` 字符串通过 `loadView` 映射到 `views/` 下的 Vue 文件。

## 数据权限

除接口权限外，行级数据范围由 `@DataScope` + `DataScopeAspect` 实现：

- 范围常量：`1` 全部、`2` 自定义、`3` 本部门、`4` 本部门及以下、`5` 仅本人；
- 切面在 `@Before` 中根据当前用户角色拼装 SQL 片段，写入方法参数的 `params.dataScope` 字段，由 Mapper XML 以 `${params.dataScope}` 拼进 where 条件；
- 因此带数据权限的查询必须在 XML 中显式引用该占位符，注解本身不修改 SQL。

## 安全防护

| 防护 | 实现 | 要点 |
|---|---|---|
| 密码存储 | `BCryptPasswordEncoder` | 登录与注册都走同一编码器 |
| 登录爆破 | `SysPasswordService` + Redis 计数 | `user.password.maxRetryCount=5`，超限锁定 `lockTime=10` 分钟，抛 `UserPasswordRetryLimitExceedException` |
| XSS | `XssFilter` + `@Xss` 校验注解 | `FilterConfig` 在 `xss.enabled=true` 时注册，优先级最高，按 `xss.urlPatterns` 生效、`xss.excludes` 排除；另有 `RepeatableFilter` 保证请求体可重复读 |
| 重复提交 | `@RepeatSubmit` + `RepeatSubmitInterceptor` | 拦截器注册在 `/**`，按 URL + 参数摘要做短时去重 |
| 接口限流 | `@RateLimiter` + `RateLimiterAspect` | 通过 Redis 执行 Lua 脚本计数，超过 `count/time` 抛异常 |
| 全局异常 | `GlobalExceptionHandler` | `AccessDeniedException` → 403「没有权限，请联系管理员授权」；`ServiceException` 保留自定义 code；其余异常兜底返回 message |
| 操作审计 | `@Log` + `LogAspect` | 记录标题、业务类型、请求参数与结果 |
| 登出 | `/logout` + `LogoutSuccessHandlerImpl` | 删除 Redis 中的 `LoginUser` 并异步记录登出日志 |

## 风险与部署注意

- **万能密码开关**：`SysLoginService` 读取 `${user.password.universalPassword}`，当配置非空且输入口令与之相等时，会跳过 `AuthenticationManager` 直接按用户名签发令牌（仅校验用户存在/未删/未停用）。`application.yml` 中该项默认为空，**生产环境务必保持为空**，否则等同后门。
- **JWT 密钥**：`token.secret` 在 `application.yml` 中给出的默认值只适合本地开发，生产必须通过环境变量或配置中心覆盖；`token.expireTime` 单位为分钟（默认 600）。
- **放行面**：`/druid/**`、`/api/app/**`、`/syncData/**`、`/sys/**` 等在白名单内，生产部署时应结合网关/防火墙限制来源，或按需收紧 SecurityConfig。
- **会话即 Redis**：Redis 不可用时所有已登录请求都会退化为匿名，需保证 Redis 高可用。

## 关键类索引

| 关注点 | 位置 |
|---|---|
| 过滤器链与白名单 | `qknow-framework/qknow-security/.../config/SecurityConfig.java` |
| 登录业务 | `qknow-framework/qknow-security/.../web/service/SysLoginService.java` |
| 令牌与 Redis 会话 | `.../web/service/TokenService.java` |
| 权限表达式 `@ss` | `.../web/service/PermissionService.java` |
| 用户加载与密码校验 | `.../web/service/UserDetailsServiceImpl.java`、`SysPasswordService.java` |
| 登录接口 | `qknow-module-system/qknow-module-system-biz/.../controller/admin/system/SysLoginController.java` |
| 菜单与路由 | `qknow-module-system/qknow-module-system-api/.../service/impl/SysMenuServiceImpl.java` |
| 前端守卫与令牌 | `qknow-ui/src/permission.js`、`src/utils/auth.js`、`src/utils/request.js` |

## 相关页面

- [后端模块分层](./module-layering.md)：认证代码落在 framework 与 system 模块的边界
- [前端单页应用](../frontend/spa.md)：路由守卫与动态路由的完整前端视角
