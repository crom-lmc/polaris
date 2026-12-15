# Polaris 跨平台移动 App 基础设施规划

> 目标：不做原生双端，一套代码兼容 Android / iOS；Web 与 App 共用同一套后端接口，
> 不重复造 API；审计能明确区分请求来自 Web 还是 App；App 内跨应用访问对用户无感，
> 不暴露"单点登录/应用切换"步骤。
>
> **本期范围：只做基础设施**——工程骨架、认证与令牌、跨应用无感、审计来源、深链/证书锁定/
> 生物锁/弱网（阶段 A/B/C 均已落地，见第十/十一/十二章）。
> 具体业务模块（审批 / 工单 / 请假考勤 / 消息等）与灰度扩展暂不纳入，见第八章"后续业务规划"。
>
> 状态：阶段 A/B/C 已实施并验证（2026-12-15）。工程放在**现有单一仓库**的 `polaris-app/` 目录，不新建独立仓库。
> **注意**：App 框架已从 Flutter 切换为 **uni-app（Vue3 + Vite + TS）**，2026-12-15 完成原地重建；
> 下方第二、七、九、十一、十二章保留当时的 Flutter 决策/实施原文作历史记录，以第十三章「框架切换」为准。
> 后端阶段 A 成果（OAuth / 审计来源 / scope-exchange / 隐藏注册）与框架无关，全部保留。

## 一、现状盘点（决策依据）

| 维度 | 现状 | 对方案的影响 |
|------|------|--------------|
| 前端 | 17 个独立 Vue3 + Vite5 + TS 应用，`_shared` 共享组件 | Web 端不动；同一仓库新增 `polaris-app/` 目录 |
| 后端 | 17 个 Spring Boot 服务，统一网关 `/api/{app}/**` 路由 | App 直接复用现有 REST，零重复业务接口 |
| 认证 | SSO 统一账号中心；密码/邮箱/微信登录 + OAuth2 授权码（含 PKCE）+ refresh | App 走标准 OAuth2 授权码 + PKCE，公开客户端不落地 client_secret |
| 令牌 | JWT 声明：`sub/uname/app/apps/perms/sid/jti/typ` 等；`app` 是**单值作用域**、`apps` 是全量授权应用 | 新增 `ct` 承载来源；跨应用需静默换票（见第四章） |
| 鉴权 | 各业务服务 `PermissionAspect` 强制校验令牌 `app` 等于自身编码，否则 403 | Web 靠门户跳转换票，用户能感知"单点"；App 必须在本地静默完成 |
| 审计 | `audit_event` 单表；网关 `AuditReporter` 统一写 ACCESS，已有 `app`、`client_ip`、`user_agent` | 缺"客户端类型"字段，需加列 + 全链路透传 |
| 权限 | JWT `perms` 为按钮码，按 `app` 作用域签发 | App 与 Web 共用同一套权限码，按 app 隔离 |

关键结论：**后端接口天然端无关**（REST + R<T> 壳 + 网关鉴权），但**令牌作用域是按应用隔离的**。
基础设施要解决的正是两件事：让 App 一次登录、静默拿到多个 app 的令牌（用户无感），
以及让审计能区分 web/app。这两件事都不依赖具体业务模块，可先独立落地。

## 二、技术选型与仓库约定

### 2.1 技术选型（历史决策 → 已调整）

> **现状：已选 uni-app（Vue3 + Vite + TS）**。本节下方为最初选 Flutter 的评估原文，保留作决策留痕。
> 2026-12-15 因团队技术栈统一（Web 端为 Vue3+TS）与"不希望本地维护 Android Studio/Gradle/NDK 原生工具链"，
> 改为 uni-app：Vue 语法零学习成本、App 走 WebView 渲染、**云打包无需本地原生环境**，一套代码可出 App/H5/小程序。
> 后端接口端无关，切换框架不影响任何服务端设计；详见第十三章。

| 候选 | 优点 | 缺点 | 结论（历史） |
|------|------|------|------|
| Flutter | 一套 Dart 代码同时产出 Android/iOS，UI 两端高度一致，性能好，腾讯云 IM/推送等官方 SDK 齐全 | 团队需补 Dart 基础；本地需维护 Android Studio/Gradle/NDK 原生工具链 | 初选，后调整 |
| React Native | 复用 JS/TS 技能，热更新灵活 | 双端差异与原生桥接维护成本高，升级易踩坑 | 备选 |
| uni-app | Vue 语法零学习成本，可编译多端，云打包免本地原生环境 | 性能与原生体验弱于 Flutter，复杂交互受限 | **最终采用** |

**选 uni-app 的理由（现行）**：团队 Web 端已是 Vue3+TS，技术栈统一、复用成本低；云打包免去本机
Android Studio/SDK/Xcode 的维护（已卸载相关环境）；本期只做基础设施，uni-app 的能力完全够用，
证书锁定/推送等原生能力后续用插件补充即可，不阻塞。

### 2.2 仓库与目录约定（不新建仓库）

**不独立建仓库**：继续沿用现有单一 Git 仓库 `F:/code/polaris`，`polaris-app/` 作为与
`polaris-web/`、`polaris-server/`、`docs/`、`deploy/` 平级的一级目录。共用仓库的 `.gitignore`、
分支策略、提交与推送流程；CI/CD 按目录增量构建。

```
F:/code/polaris/                  # 唯一 Git 仓库（不变）
  polaris-web/                    # 现有 17 个 Vue 应用（不动）
  polaris-server/                 # 现有 17 个后端服务（认证 / 审计少量改动）
  polaris-app/                    # 新增：uni-app（Vue3+TS）App 工程（本期只做骨架 + 基础设施）
    src/
      config/     运行配置（网关/SSO、client_id、回调、ct、证书/生物锁/重试/缓存）
      core/       network（令牌路由/重试/缓存）、deeplink、security（生物锁/证书锁定）
      auth/       OAuth2 授权码+PKCE 登录、静默换票、刷新、令牌存储
      shared/     事件总线等通用能力
      pages/      login（启动首屏/登录）/ index（应用）/ todo / approval / mine（tabBar 四页）
      manifest.json  pages.json
    package.json  vite.config.ts
  docs/  deploy/                  # 现有文档与部署脚本
```

**关于复用**：改用 uni-app 后 `polaris-app/` 也是 Vue3+TS 工程，`polaris-web/_shared` 中的
纯逻辑/类型定义可抽取复用；App 同时复用后端 API 契约（同一网关路径与字段），不建平行接口。

## 三、不重复后端接口的设计（原则）

1. **同一网关、同一路径**：App 所有请求走 `https://网关/api/{app}/**`，与 Web 完全一致。
   不新建 `/api/app/**` 之类的平行接口——那会造成两套逻辑分叉。
2. **认证统一**：App 内置 OAuth2 授权码 + PKCE，走现有 SSO 协议，公开客户端不落地 client_secret。
3. **差异只在 App 侧消化**：移动端特有能力（推送 device token、深链、生物解锁）才新增极少数
   App 专属接口，且归入对应业务服务，不新建"App 版业务接口"。
4. **兼容与演进**：任何字段/接口变更遵循"增字段不改字段"——Web 与 App 共用，
   一方新增的字段另一方忽略即可，保证两端长期兼容。

## 四、跨应用无感：令牌基础设施

### 4.1 现状：用户为什么会感知到"单点"

- 每个业务服务的 `PermissionAspect` 都强制校验令牌 `app` 必须等于自身编码（如 settings 要求 `app=settings`），
  跨应用令牌直接 403——这是**按应用隔离的安全设计**，不能简单取消。
- Web 端的处理方式是门户跳转换票：用户点进某个应用，该应用后端用一次性 ticket 换本应用令牌。
  用户能看到跳转和"单点登录"过程。
- App 要跨多个应用（settings / service / ehr / notification 等）。若照搬 Web 流程，
  用户会被反复要求跳转换票——这正是要在基础设施层消除的体验割裂。

### 4.2 设计目标

- 用户**只做一次登录授权**（系统浏览器内 OAuth PKCE），之后在 App 内切换任何模块，
  不再出现登录页、授权页、换票提示或"单点登录成功"过渡页。
- 应用边界与令牌作用域由 App 网络层 + 服务端认证层隐藏，用户看到的是一个统一的 App。

### 4.3 方案：一次登录 + 本地静默换票

1. **登录一次**：App 用统一入口 `client_id`（如 `polaris-app`）走 OAuth2 授权码 + PKCE，
   拿到中心会话 `sid` 与访问/刷新令牌；浏览器授权页只出现这一次。
2. **静默换票**：App 启动或进入新模块前，调用一个新增的**认证域**接口
   `POST /api/auth/oauth/scope-exchange`（入参：当前有效 access token + 目标 app code）：
   - 服务端验签当前令牌，取 `sid` / 账号；
   - 查该账号是否授权目标应用（复用 `AccountServiceImpl` 的 `apps` 列表，未授权则拒绝）；
   - 按目标应用重新拉取权限码，签发目标 app 作用域的 access token
     （复用 `JwtServiceImpl.issue`，继承 `ct=app` 与 `sid`）；
   - 全程无浏览器跳转、不落地 client_secret，用户无感。
3. **本地令牌路由**：App 按 app code 分别缓存令牌（安全存储）。请求 `/api/{app}/**` 时，
   网络层自动选对应令牌；缺失或即将过期则静默换票/刷新，再无感重试该请求。
4. **过期与登出**：各 app 令牌独立刷新；共用同一 `sid`，一处登出全部失效（现有机制）。
   换票失败（权限变更/令牌失效）时清缓存并静默重登一次，仍失败才提示用户。
5. **审计**：`client_type=app` 由 JWT 声明透传；令牌 `app` 即实际访问的业务应用，
   审计"应用"列天然准确，无需额外字段或映射。

### 4.4 为什么这不算"重复后端接口"

- 新增的只是**认证域的令牌作用域交换**，不是任何业务接口的 App 复制版；
  业务接口仍全部复用 `/api/{app}/**`，零重复。
- 各业务服务的 `PermissionAspect` **一行不改**，应用隔离规则保持统一。
- 备选（不推荐）：给所有 `PermissionAspect` 加 `polaris-app` 白名单并按目标应用动态查权限——
  要改 17 个服务，风险高且削弱应用隔离，只在换票方案不可行时考虑。

### 4.5 UI 约定

- App 内不出现"选择应用""单点登录成功"等过渡页；OAuth 授权页只在系统浏览器出现一次，完成即回 App。
- 首次进入某模块若有短暂静默换票，用骨架屏/加载态覆盖，不展示认证相关文案。
- "切换账号 / 退出登录"统一放在 App 设置里，退出时清所有 app 令牌并吊销 `sid`。

### 4.6 独立应用编码与"隐藏但可授权"

**结论：注册独立应用编码 `polaris-app`，但在"我的应用"中隐藏。**

理由：JWT 的 `app=polaris-app` 与 `ct=app` 形成双维度审计；OAuth 客户端本就该有独立
`client_id` / 回调地址（`polaris://oauth/callback`）/ 密钥，便于单独吊销与限流，不与业务应用耦合。

**关键约束（代码现状）**：OAuth 授权校验（`OAuthServiceImpl.issue`）要求 `client_id` 在
`accountClient.apps(accountId)` 里；普通用户该清单来自 `appsOf(id)`（即 `sso_account_app` 授权表），
超管来自 `listEnabled()`。而"我的应用"磁贴（`CurrentAccountController.myApps`）读的是同一批数据。
**所以不能简单地把 `polaris-app` 从授权清单里摘掉，否则 App 授权直接 403。**

**方案：授权可见性与展示可见性解耦**

1. `sso_application` 新增字段 `show_in_my_apps tinyint NOT NULL DEFAULT 1`（1 显示 / 0 隐藏），
   `polaris-app` 设为 0；`ApplicationVO` 增 `showInMyApps`。
2. **展示层过滤**：`/me/apps`（我的应用磁贴）与"分配应用"下拉过滤 `show_in_my_apps=0`。
   管理端应用列表可保留可见，便于运维维护密钥/回调。
3. **授权层放行**：`polaris-app` 作为"公开客户端"特例——在 `OAuthService.issue` 中，
   `client_id` 命中配置（如 `sso.oauth.public-client=polaris-app`）时，只要用户已登录即放行，
   不依赖 `sso_account_app` 授权。这样既不用给每个账号手动授权，也不会出现在"我的应用"。
4. **审计**：JWT `app=polaris-app` + `ct=app`，两条维度都可筛；`scope-exchange` 的目标应用
   仍按用户真实授权（`AccountServiceImpl.apps`）校验，不受公开客户端特例影响。
5. 不动任何业务服务的 `PermissionAspect`：业务接口仍用各 app 作用域令牌，`polaris-app` 令牌
   只用于认证域（授权码 / 换票 / 刷新），不直接打业务接口。

## 五、审计区分 Web / App（核心改动）

设计原则：**来源由服务端在签发令牌时确定并写进 JWT，网关验签后透传，审计落库**。
不允许客户端自己报来源（可伪造），也不用 User-Agent 猜（不可靠）。

### 5.1 全链路改动清单

| # | 位置 | 改动 |
|---|------|------|
| 1 | `JwtClaims`（sso-common） | 新增常量 `CLIENT_TYPE = "ct"`，取值 `web` / `app` |
| 2 | `LoginRequest` / OAuth 授权请求 | 增加 `clientType` 入参；`AuthController.login`、`OAuthController` 签发时透传 |
| 3 | `TokenService.issue*` / `JwtServiceImpl` | 签发时把 `ct` 写入 JWT 声明；refresh 与静默换票时继承原 `ct` |
| 4 | `JwtClaims.Headers`（sso-common） | 新增可信头 `X-Client-Type` |
| 5 | `JwtAuthFilter` | strip 客户端自带的 `X-Client-Type`（与现有身份头同样先剥离）；验签后从 claims 读 `ct` 注入可信头 |
| 6 | `AuditReporter.build()/reportDenied()` | 从 claims 读 `ct` 写入审计事件的 `clientType`；存量无 `ct` 的令牌默认 `web`（向后兼容） |
| 7 | 审计库 `audit_event` | 新增列 `client_type varchar(16) DEFAULT 'web'`，加索引（`app, event_category, client_type, created_at`） |
| 8 | `AuditEvent` 实体 / `InternalAuditController` | 增加 `clientType` 字段并落库 |
| 9 | 审计查询前端（`polaris-audit-web`） | 列表增"来源"列（`web`/`app`）+ 筛选项 |

### 5.2 登录/审计时序

```
App/浏览器 --(登录带 clientType)--> SSO 签发 JWT(含 ct=app|web)
   --> 业务请求带 JWT --> 网关验签、剥离伪头、注入 X-Client-Type
   --> 下游业务服务（同一套接口）--> 网关事后上报 audit_event(client_type=ct)
```

### 5.3 兼容性

- 存量令牌没有 `ct`：网关按 `web` 处理，不停机、不影响现有 Web。
- `client_type` 有默认值，老审计数据不受影响；新数据自动带来源。

## 六、移动基础设施（推送 / 深链 / 安全）

- **推送**：拟选第三方聚合（个推 / 极光等，具体厂商后期再定），由聚合服务覆盖 Android 各厂商通道 + iOS APNs。
  设备注册接口待厂商确定后一并设计实施，本期不做（Web 端不使用）。
- **深链 / 通知跳转**：`polaris://` scheme 直达单据详情，落 APP 内路由（本期只定义 scheme 与路由框架，
  具体页面在业务模块阶段接入）。
- **安全**：令牌存系统安全区、App 防抓包证书锁定、生物锁二次校验。
- **离线**：列表缓存 + 弱网重试的通用机制；提交类操作不强求离线。

## 七、本期实施路线（仅基础设施）

1. **阶段 A：后端认证与来源链路**（1~2 周）——改动清单 5.1 的第 1~8 项，并实现 4.3 节
   `scope-exchange` 静默换票接口；先让审计能区分 web/app、App 具备静默换票能力，不依赖 App UI 即可验证。
2. **阶段 B：App 工程骨架与登录**（2~3 周）——在仓库内 `polaris-app/` 建 uni-app（Vue3+TS）工程、
   OAuth PKCE 登录、静默换票与按 app 令牌路由、令牌存储、网络封装、异常统一处理。
3. **阶段 C：移动基础设施**（2 周）——深链 scheme 与路由框架、证书锁定、生物锁、
   弱网重试/离线缓存、审计前端"来源"列与筛选；推送通道与设备注册待厂商确定后另行实施。

> 本期交付判定：App 能一次登录、静默拿到任意已授权 app 的令牌并成功调用其接口；
> 审计日志每条都能看到 web/app 来源；推送与深链通道打通。不要求任何具体业务页面。

## 八、后续业务规划（暂不纳入本期）

应用移动化分级保留为后续参考，待基础设施稳定后再立项：

- **优先移动化**：服务台工单、审批待办中心、EHR 请假/考勤、消息通知中心、会议室预定、费用报销。
- **可选移动化**：知识库查阅、合同付款审批、资产盘点/领用、财务单据查询、论坛社区、内容门户。
- **保留在 Web**：统一登录管理台、配置中心、审计中心、调度中心、开放平台、文件/内容管理端
  （重配置、大数据量、桌面作业，手机体验差且无必要）。

> 业务模块阶段再按"优先档 4 个（审批、工单、请假考勤、消息）→ 灰度扩展"推进，
> 全部复用现有 `/api/{app}/**`，模块切换由本期令牌路由自动完成，用户不感知应用边界。

## 九、决策记录与待确认事项

### 已定（2026-12-15）

- **框架：uni-app（Vue3 + Vite + TS）**（2026-12-15 由 Flutter 切换：团队 Web 端为 Vue3+TS，
  技术栈统一、云打包免本地原生工具链；Flutter 为最初选型，见第十三章切换记录）。
- **推送：第三方聚合**（个推 / 极光等具体厂商后期再定；本期只定方案与接口契约）。
- **独立应用编码：注册 `polaris-app` 并在"我的应用"隐藏**，采用 4.6 节的"授权可见性与展示可见性解耦"方案。

### 待确认

- 三方推送的具体厂商（个推 vs 极光）——后期阶段 C 再定，不阻塞本期。
- 是否需要 iOS 上架（企业签名 vs App Store）与 Android 备案主体——影响打包与发布，不影响开发。

## 十、阶段 A 实施记录（2026-12-15）

阶段 A「后端认证与来源链路」已落地代码，全量后端编译通过、审计前端类型检查通过。

### 代码改动

| 域 | 文件 | 改动 |
|----|------|------|
| common | `JwtClaims` | 加 `ct` 声明、`web/app` 常量、可信头 `X-Client-Type` |
| common | `OAuthAuthorizeRequest` | 授权请求加 `clientType` |
| auth | `AuthUser` / `LoginRequest` | 加 `clientType` 字段 |
| auth | `JwtServiceImpl` | 签发写 `ct`（仅 app 视为 app，其余 web 兜底） |
| auth | `TokenServiceImpl` | 刷新/静默换票继承 `ct`；新增 `scopeExchange` |
| auth | `AuthController` | 密码登录透传 `clientType` |
| auth | `OAuthServiceImpl` / `OAuthCodeStore` / 两个 Store / `OAuthService` | 授权码载荷带 `clientType`；公开客户端放行 + 回跳锁定 |
| auth | `OAuthController` | 加 `/oauth/scope-exchange`；公开客户端跳过 secret 与授权表校验 |
| auth | `AuthProperties` | 加 `oauthPublicClient` / `oauthPublicClientRedirect` |
| gateway | `JwtAuthFilter` | 剥离伪 `X-Client-Type`、验签后从 `ct` 注入可信头 |
| gateway | `AuditReporter` | ACCESS 与拒绝事件写 `clientType` |
| audit | `AuditEvent` / `AuditEventRequest` / `AuditEventServiceImpl` | 加 `clientType` 落库（默认 web）与查询筛选 |
| audit | `AuditAdminController` / `InternalAuditController` | 列表/导出加来源筛选，CSV 加"来源"列 |
| account | `SsoApplication` / VO / Request | 加 `showInMyApps` 字段 |
| account | `ApplicationServiceImpl` / `AccountAppServiceImpl` | 加 `listEnabledVisible`，展示层过滤隐藏应用 |
| account | `ApplicationController` / `CurrentAccountController` / `InternalAppController` | 展示下拉/我的应用改用可见清单 |
| audit-web | `api/audit.ts` / `EventsView.vue` | 审计事件加"客户端"列 + 来源筛选 |

### 迁移 SQL（待生产执行）

- `deploy/sql/292-audit-client-type.sql`：`audit_event` 加 `client_type` 列+索引，存量回填 web。
- `deploy/sql/293-register-polaris-app.sql`：`sso_application` 加 `show_in_my_apps` 列，注册隐藏应用 `polaris-app`。

### 新接口

- `POST /api/auth/oauth/scope-exchange`（带 access token）：`{targetApp}` → 裸 OAuth2 JSON 令牌对。
  服务端校验账号对目标应用的真实授权，按目标应用重拉权限，继承 `ct=app` 与 `sid`。
- OAuth 公开客户端：`client_id=polaris-app` 免 secret、免授权表，凭 PKCE + 登录态授权，
  回跳严格锁定 `polaris://oauth/callback`。

### 待办（阶段 A 收尾）

- 生产执行 SQL 292/293（需先备份 audit_ms / sso_ms 相关表）。
- 部署网关、auth、account、audit 四个 jar 与 audit-web 静态资源。
- 端到端验证：Web 请求审计显示 web；模拟 App OAuth 授权换票后请求显示 app；scope-exchange 跨模块无感。

## 十一、阶段 B 实施记录（2026-12-15，Flutter 版·历史）

> 本节为 Flutter 方案的历史实施记录。`polaris-app/` 已于 2026-12-15 原地重建为 uni-app，
> 下列 Flutter 代码已删除、Android 环境已卸载；现行实现见第十三章。

阶段 B「App 工程骨架与登录」曾落地到 `polaris-app/`：Dart 侧代码 + Android/iOS 原生目录齐备，
Flutter SDK 已安装到 `F:\flutter`，`polaris://` 回跳 scheme 由 `tool/bootstrap_platforms.py` 注册完成。

### 已建文件

| 目录 | 文件 | 职责 |
|------|------|------|
| 工程 | `pubspec.yaml` / `analysis_options.yaml` / `README.md` | Flutter 工程声明、静态检查规则、快速开始 |
| 配置 | `lib/config/app_config.dart` | 网关 / SSO / `polaris-app` / `polaris://oauth/callback` / `ct=app`，支持 `--dart-define` 覆盖 |
| 认证 | `lib/auth/oauth_pkce.dart` / `token_pair.dart` | PKCE S256、state、OAuth 裸令牌响应解析 |
| 认证 | `lib/auth/token_store.dart` | 根令牌与各 app 令牌分开存系统安全区 |
| 认证 | `lib/auth/auth_service.dart` | 一次浏览器授权、code 换令牌、refresh、scope-exchange、登出 |
| 网络 | `lib/core/network/api_client.dart` / `api_exception.dart` | 按 app 选令牌、401 静默重换重试、R&lt;T&gt; 解包、统一异常 |
| UI | `lib/app.dart` / `lib/main.dart` | 登录入口与基础设施自检页（换票状态），无业务页面 |
| 通用 | `lib/shared/theme/app_theme.dart` / `lib/modules/README.md` | 明暗主题、业务模块接入约定 |
| 测试 | `test/oauth_pkce_test.dart` / `test/widget_test.dart` | PKCE 与默认配置自检，并避免 flutter create 生成过期模板测试 |
| 工具 | `tool/bootstrap_platforms.py` / `docs/PLATFORM-SETUP.md` | 原生目录生成 + Android/iOS `polaris` scheme 注册 + SDK 安装说明 |

### 配套改动

- `polaris-web/polaris-sso-web/src/api/oauth.ts`、`views/AuthorizeView.vue`：
  `/authorize` 页面透传 `client_type` 查询参数，App 授权时签出 `ct=app`；Web 不传仍按 web 兜底。
- 根目录 `.gitignore`：忽略 `.dart_tool/`、`build/`、插件缓存、Android `local.properties`、
  iOS `Pods/`、`xcuserdata` 与 keystore。

### 验证状态（2026-12-15 更新）

- Flutter SDK **3.50.3 / Dart 3.14.3** 已安装到 `F:\flutter` 并加入用户 PATH；
  安装包 SHA256 与官方 release 清单一致。
- `python tool/bootstrap_platforms.py` 已执行：`android/`、`ios/` 原生目录生成完毕，
  `polaris://` 回调 scheme 已在两端注册。
- `flutter pub get`、`flutter analyze`（No issues found）、`flutter test`（4 项通过）全部通过。
  Flutter 3.50 起 Material 组件拆出为 `material_ui: ^1.14.0`，已按官方迁移说明改导入。
- Android Studio Rabbit 3（2026.2.3）免安装 zip 解压到 `F:\AndroidStudio`；
  Android SDK 在 `F:\Android\Sdk`（platform-tools + Android 35/36 + build-tools 36.0.0 +
  NDK 28.2.13676358 + CMake 3.22.1），`ANDROID_HOME` / `ANDROID_SDK_ROOT` 已配置，
  **`flutter doctor` 的 Android toolchain 已通过**。
- **`flutter build apk --debug` 已通过**：产物 `app-debug.apk`（约 160MB，debug 签名有效）。
  为本机 HTTPS MITM 代理环境，Gradle 9.5.0 分发包预置到 `F:\gradle-home\wrapper\dists`，
  Maven 仓库在 settings.gradle.kts / build.gradle.kts 前置阿里云/腾讯云镜像，
  构建时清空 `HTTP(S)_PROXY`，并在 gradle.properties 关闭 `kotlin.incremental`。
- `polaris-sso-web` 的 `vue-tsc --noEmit` 通过（client_type 透传改动）。

### 待执行

1. 真机或模拟器验证：一次授权登录 → `ct=app` 审计事件 → 静默换取 `ehr/settings/service`
   令牌 → 401 自动重换 → 退出清全部令牌。模拟器镜像需用 `android sdk install system-images/...` 另装。
2. `flutter doctor` 剩余提示：Windows 版本与已连接设备两项检查因沙箱禁止 `reg.exe` 而崩溃
   （非 SDK 问题）；Visual Studio 仅在需要构建 Windows 桌面端时安装。Gradle 依赖已改走国内镜像，
   不再受 `maven.google.com` 502 影响。
3. iOS 需在 macOS + Xcode 上构建；签名主体与 Android 备案待确认后再做打包发布。

### 阶段 B 之后

推送聚合、深链路由框架、证书锁定、生物锁属于阶段 C（见第十二章，已落地）；
业务模块按第八章优先级另行立项。

## 十二、阶段 C 实施记录（2026-12-15，Flutter 版·历史）

> 同第十一章：本节为 Flutter 方案的历史记录，已由第十三章 uni-app 重建替代。

阶段 C「移动基础设施」曾落地到 `polaris-app/`：
深链路由、证书锁定、生物锁、弱网重试/离线缓存均已实现并通过验证。
本期不含推送厂商/设备注册（待厂商确定后另行实施）与业务页面。

### App 侧代码改动

| 域 | 文件 | 改动 |
|----|------|------|
| 配置 | `lib/config/app_config.dart` | 新增 `deepLinkScheme` / `certPins` / `biometricEnabled` / `maxRetries` / `offlineCacheTtl`，均支持 `--dart-define` 覆盖；`POLARIS_CERT_PINS` 按 `host=fp,fp;host=fp` 解析 |
| 深链 | `lib/core/deeplink/{app_route,deep_link_parser,deep_link_router}.dart` | 纯 Dart 解析（`polaris://open/**` 与 HTTPS 受信 host）+ `app_links` 事件桥接 + 前缀路由注册表；`polaris://oauth/**` 显式忽略 |
| 安全 | `lib/core/security/certificate_pinner.dart` | `HttpClient.badCertificateCallback` 做 SPKI SHA-256 指纹比对；轻量 ASN.1 DER TLV 解析提取 SPKI；未配置 host 走系统信任链 |
| 安全 | `lib/core/security/biometric_gate.dart` | `local_auth` 3.x 二次校验；后台恢复触发，失败显示遮挡页；无硬件按配置放行 |
| 网络 | `lib/core/network/retry_policy.dart` | 幂等 GET 指数退避 + 抖动；5xx/408/429/网络错误重试，401/403 不重试（交静默换票） |
| 网络 | `lib/core/network/offline_cache.dart` | TTL 内存缓存 + 离线陈旧兜底（allowStale）+ 按 app 失效；可注入时钟便于测试 |
| 网络 | `lib/core/network/api_client.dart` | 集成重试与缓存：缓存解包后 JSON 经原 decoder 还原；401 静默换票与弱网重试线性叠加不重复 |
| UI | `lib/app.dart` / `lib/main.dart` | 接线深链监听、生物锁生命周期；自检页新增阶段 C 能力区与 LockScreen |
| 原生 | `MainActivity.kt` / `AndroidManifest.xml` | FlutterFragmentActivity（local_auth 3.x）；`polaris://open` 由 MainActivity 接、`polaris://oauth` 由 CallbackActivity 接，按 host 区分 |
| 脚本 | `tool/bootstrap_platforms.py` | 幂等打上 FragmentActivity + 双 host intent-filter，重新生成可复现 |

### 验证状态（2026-12-15）

- `flutter analyze` → No issues found；`flutter test` → **17 项全部通过**
  （深链解析 5、证书锁定 3、弱网重试 3、离线缓存 2、PKCE 3、默认配置 1）。
- `flutter build apk --debug` → 成功，产物 `app-debug.apk`（约 191MB）；
  `aapt` 校验：`USE_BIOMETRIC` 权限已注入，`polaris://open`（MainActivity）与
  `polaris://oauth`（CallbackActivity）按 host 正确分流。
- 后端：本期阶段 C 无改动（推送/设备注册待厂商确定后再立项）。

### 待执行

1. 真机端到端验证：深链冷/热启动跳转 → 后台恢复生物锁 → 弱网重试/离线兜底 →
   证书锁定（需先按 `PLATFORM-SETUP.md` 生成指纹并注入）。
2. 确定聚合推送厂商后设计并实现设备注册接口（App 客户端 + 后端契约），接真机 token。
3. 生产启用证书锁定前，刷入生产证书 SPKI 指纹并灰度；iOS 在 macOS + Xcode 补齐构建与签名。
4. 业务模块按第八章优先级立项，用 `DeepLinkRouter.register` 注册深链目标、复用令牌路由。

## 十三、框架切换：Flutter → uni-app（2026-12-15）

### 切换原因

Flutter 阶段 B/C 虽已跑通（APK 构建成功），但工具链偏"原生"：本地需维护 Android Studio、
Android SDK、Gradle、NDK、CMake，构建产物 191MB，团队需补 Dart。考虑到 Web 端已是 Vue3+TS，
决定改用 **uni-app（Vue3 + Vite + TS）**：技术栈统一、零学习成本、App 走 WebView 渲染、
**云打包免本地原生环境**，一套代码可出 App/H5/小程序。

### 保留与删除

- **保留（与框架无关）**：阶段 A 全部后端成果——JWT `ct` 来源声明、网关可信头、审计 `client_type`
  落库/查询/导出、`scope-exchange` 静默换票、`polaris-app` 隐藏注册、SSO Web `client_type` 透传。
- **删除**：整个 Flutter 版 `polaris-app/`（含 Dart 源码、android/ios 原生目录、构建产物）、
  `F:\AndroidStudio`、`F:\Android\Sdk`、`F:\gradle-home` 及 F 盘 5 个安装/分发包（约 5GB），
  清理 `ANDROID_HOME` / `ANDROID_SDK_ROOT` / PATH 中相关项。`F:\flutter` 暂保留。
- **设备注册契约**（原阶段 C 末尾）此前已按用户要求删除，本期不含，待聚合推送厂商确定后再立。

### uni-app 实施结果（现行）

`polaris-app/` 用官方模板 `dcloudio/uni-preset-vue#vite-ts` 原地重建，依赖 `@dcloudio/*` 统一
`3.0.0-5030920261208003`（Vue3 tag），Vue 3.4 / Vite 5.2.8。

| 能力 | 文件 | 实现 |
|------|------|------|
| 配置 | `src/config/index.ts` | 网关/SSO/client_id/回调/ct + 证书/生物锁/重试/缓存策略，`VITE_` 环境变量覆盖 |
| 认证 | `src/auth/{pkce,auth,token-store}.ts` | **App 自有登录页直连登录**（账号密码/邮箱验证码，带 `clientType=app`，拿到 `ct=app` 根令牌，不跳浏览器）为主路径；PKCE S256（纯 TS SHA-256）、OAuth 授权码登录 + refresh + scope-exchange 作为兼容路径保留；令牌分根/各 app 存储。后端 `EmailLoginRequest`/`AuthController.emailLogin` 增加 `clientType` 以支持邮箱登录审计 |
| 网络 | `src/core/network/{http,api-client}.ts` | uni.request + `R<T>` 解包；按 app 选令牌、401 静默重换重试、GET 指数退避重试、TTL 离线缓存（按 app 隔离） |
| 深链 | `src/core/deeplink/router.ts` | 纯 TS 解析 `polaris://open/**` 与 HTTPS 受信 host；`polaris://oauth/**` 归认证；App.vue 桥接 scheme 事件 |
| 生物锁 | `src/core/security/biometrics.ts` | `uni.startSoterAuthentication`（指纹/面容/设备密码），后台恢复触发，可开关 |
| 证书锁定 | `src/core/security/certificate-pinner.ts` | 配置解析 + `verifyPin()` 接入点；uni.request 不暴露证书回调，正式 Pinning 需原生插件，本期记录边界不阻塞 |
| 页面 | `src/pages/{login,index,todo,approval,mine}` | login 为启动首屏（App 内直连登录）；底部 tabBar 四页：应用（index，去头部直接展示一级分组/二级功能）/ 待办（消息+待办双 tab）/ 审批 / 我的（JWT 用户信息+功能列表+退出登录）；自检页验证通过后已移除 |
| 列表 | `src/shared/use-paged-list.ts` + `components/WorkListPanel.vue` | 所有列表统一分页层：分页/类型过滤/关键字搜索（防抖）/触底加载更多/并发请求丢弃旧结果；数据服务 `services/worklist.ts` 为演示数据，换 fetcher 即接真实 API |

| 应用可见性 | `src/core/authz/app-access.ts` | 权限预留层，仅过滤「应用」tab 菜单显示/隐藏，默认全放行；`VITE_APP_ACCESS_ENABLED` 默认关；后续从令牌 apps 声明或服务端下发列表注入，其他 tab 不受控 |
| 清单 | `src/manifest.json` | App 名"北极星"、包名 `com.laimengchao.polaris`、scheme `polaris`（Android scheme + iOS urltypes） |

**契约核对要点**：`/authorize` 是 `R<T>` 壳；`/token` 与 `/scope-exchange` 是**裸 OAuth2 JSON**
（snake_case：`access_token`/`token_type`/`expires_in`/`refresh_token`），SSO 授权页路由为 `/authorize`。

### 验证状态（2026-12-15）

- `npm run type-check` → 通过（vue-tsc --noEmit，EXIT=0）
- `npm test` → **34 项全通过**（PKCE S256 + SHA-256 已知向量、无 TextEncoder 环境 S256、
  App 直连登录请求体 `clientType`/`appCode` 透传、JWT 声明/令牌有效期、
  深链解析与路由命中、无 URL/URLSearchParams 环境深链解析、弱网重试判定、
  请求编码、证书配置与指纹校验、应用可见性默认放行/注入过滤/空组移除/开关边界）
- `npm run build:h5` → 成功（产物 `dist/build/h5`）
- 后端 `polaris-sso-auth` 用 Maven 3.9 编译通过（EXIT=0）
- 模拟器环境就绪：雷电9 V9.5.49.1 装在 `F:\leidian\LDPlayer9`，Android 9/API 28、VT 已开，
  HBuilderX 可识别设备；App 自有登录页直连认证接口，**无需自定义基座即可验证登录**
  （业务深链仍需自定义基座注册 `polaris` scheme）

**2026-12-15 追加的可验证性补强**（仍在本期基础设施范围内）：自检页曾直接展示 JWT 的
`app/ct/sub/sid`、逐 app 换票结果与「一键自检」，事件总线支持冷启动回跳重放、深链注册
`debug/ping` 自检路由；真机自检全部通过后，自检页 `pages/debug/index` 已移除，登录页改为
启动首屏、`pages/index` 改为「应用」页并按一级菜单分组展示应用清单（EHR：请假/加班，
财务：报销），新增底部 tabBar 四页（应用/待办/审批/我的），上述能力的逻辑由
`test/infrastructure.test.ts` 覆盖。生物锁失败阻断重试、令牌
过期/并发刷新、网络错误重试与缓存失效键修正等修复保留。HBuilderX 正式版 5.39 在
`F:\HBuilderX`，雷电9 模拟器在 `F:\leidian\LDPlayer9`。

### 待执行

1. 真机验证：一次授权登录 → 审计显示 app → 静默换票 → 401 重换 → scheme 回跳 → 深链/生物锁。
2. 证书锁定：引入原生插件后把实际 SPKI 指纹回调接入 `verifyPin()`。
3. 推送/设备注册：确定聚合厂商后再立契约。
4. iOS 签名主体与 Android 备案待确认；业务模块按第八章立项，用 `register()` 注册深链目标。

## 十四、业务功能与接口接入（2026-12-15 起）

目标：先明确"哪些功能适合上 App"，再把清单内功能做成**可点击演示的页面**。
本轮全部使用本地确定性数据，**不调用业务接口**；接口接入点见 14.4。

### 14.1 移动化分级（本轮结论）

| 档位 | 功能 | 判断依据 |
|------|------|----------|
| 优先（已做） | 审批中心（待我审批/已处理/我发起）、消息通知、待办中心 | 高频、即时、单条处理，消息触达后随手处理 |
| 优先（已做） | EHR 请假、加班、考勤打卡 | 外勤/移动场景，单次提交动作短；后端已有 Leave / Attendance 控制器 |
| 优先（已做） | 财务费用报销 | 出差、客户现场产生费用，手机可填金额与说明；后端已有 ExpenseController |
| 扩展（已做） | 工资条、组织通讯录、会议室预定、服务台工单、我的资产 | 以"查看 + 轻量提交"为主，后端已有 Payroll / OrgDirectory / Booking / ServiceTicket / 资产模块 |
| 暂留 Web | 合同录入与结算、财务凭证/结账/预算编制、薪资社保核算与规则配置、字典/权限/编码规则、审计中心、调度中心、报表设计器、批量导入导出 | 重表单、重表格、配置类作业，手机体验差且无必要 |
| 后续可选 | 知识库查阅、合同付款审批、财务单据查询、论坛社区、内容门户 | 与第八章"可选档"一致，等优先档接入真实接口并灰度后再排期 |
| 预留口子（本轮） | 扫一扫登录 PC 端 | 先留 App 入口与说明页，不启相机、不调接口，功能后面做 |

### 14.2 已落地演示功能

| 一级菜单 | 二级功能 | 页面模式 | 演示内容 | 未来对接模块 |
|----------|----------|----------|----------|--------------|
| 北极星宿·人事中心 | 请假 | 表单+记录 | 类型/起止日期/天数/事由，提交后记录置顶 | polaris-ehr LeaveController |
| 北极星宿·人事中心 | 加班 | 表单+记录 | 日期/时段/时长/事由 | polaris-ehr AttendanceController |
| 北极星宿·人事中心 | 考勤打卡 | 打卡面板 | 上下班打卡、异常提醒、本周记录 | polaris-ehr AttendanceDailyController |
| 北极星宿·人事中心 | 工资条 | 信息查询 | 月份筛选、薪资构成明细 | polaris-ehr PayrollController |
| 北极星宿·人事中心 | 通讯录 | 信息查询 | 部门筛选、姓名搜索、人员详情 | polaris-ehr OrgDirectoryController |
| 北极星账·财务中心 | 报销 | 表单+记录 | 类型/金额/日期/说明 | polaris-finance ExpenseController |
| 北极星会·会议管理 | 会议室 | 表单+记录 | 主题/会议室/日期/时段/人数 | polaris-meeting BookingController |
| 北极星仓·资产中心 | 我的资产 | 信息查询 | 资产状态筛选、资产详情 | polaris-asset |
| 北极星驿·服务台 | 服务台 | 表单+记录 | IT/HR/行政三类工单 | polaris-service ServiceTicketController |
| 常用工具 | 扫一扫 | 占位（coming） | 仅入口与流程说明，不调用相机、不发登录请求 | 后续 PC 端登录二维码会话接口 |

一级分组名对齐 PC 端应用名（`sso_application.name`，见 `_shared/AppCenterNav.vue` 的 `ALL_APPS`），
不再使用移动端自造的 EHR / 行政等口径。扫一扫为 App 独有，归「常用工具」。

底部四个 tab 不变：应用（上表功能入口）/ 待办（消息+待办）/ 审批 / 我的。
「我的」页直达入口为扫一扫、个人信息、组织通讯录、清除缓存、关于、退出登录，其中扫一扫与通讯录跳转功能页。

### 14.3 实现结构

- `src/services/features.ts`：**唯一功能注册表**（分组、图标、字段定义、过滤项）。首页一级/二级菜单由它派生；
  新增功能只改这一处，权限预留层仍按 `code` 过滤，只作用于「应用」tab。
- `src/services/demo-features.ts`：本地 fetcher，签名统一为 `(PageParams) => Promise<PageData<T>>`，
  覆盖记录分页/过滤/搜索/演示提交、三类信息查询、考勤打卡状态；提交与打卡只写内存。
- `src/components/`：
  `FeatureWorkspace`（表单+记录）、`FeatureRecordList`、`InfoBrowser`（信息查询+详情）、
  `AttendancePanel`（打卡面板）、`DetailModal`（共用详情弹层）、`ComingSoonPanel`（预留功能占位）；
  除 coming 占位外全部复用 `usePagedList`。
- `src/pages/feature/index?code=xxx`：**一个路由承载全部功能页**，按 mode（form/info/attendance/coming）分发组件；
  列表统一支持搜索、类型过滤、分页与触底加载更多，表单统一做必填校验。

### 14.4 接入真实接口时的替换点

1. `fetchFeatureRecords` → `apiRequest({ appCode, url })`，`page/size/keyword/type` 下推后端真分页。
2. `submitFeatureRecord` → POST 对应业务域；审批发起仍走既有 `afterCommit` 后再调 `ApprovalApi.start()` 的时序。
3. `fetchInfoRows` → 工资条/通讯录/资产对应业务接口，保持 `InfoRow` 结构或用适配器转换。
4. 权限：打开 `VITE_APP_ACCESS_ENABLED` 从令牌 `apps` 声明生效，或登录后 `setAppVisibility(fromAllowedCodes(codes))`。
5. 扫一扫：后续用 `uni.scanCode` 读取 PC 端二维码，调后端「扫码登录会话」接口确认并让 PC 完成登录；
   当前 mode=coming 只留入口与流程说明，不申请相机权限、不调接口，实现时无需改首页与我的页入口。
6. 审计来源由 JWT `ct=app` 自动带入，无需再改；业务令牌仍走 scope-exchange 静默换票。

### 14.5 验证状态（2026-12-15）

- `npm run type-check` 通过；`npm test` **42 项全通过**（原基础设施 34 项 + 新增功能层 8 项：
  注册表完整性、表单字段/选项、分页不重叠、过滤叠加搜索、演示提交置顶、三类信息查询、考勤打卡切换）。
- `npm run build:h5` 成功；所有演示页均标注"演示数据·未接入业务接口"，提交只写本地。
- 测试配置改为 `fileParallelism: false`，规避多 worker 写临时 ssr 缓存目录被拦截的问题。

### 14.6 真实接口接入（2026-12-16，先接 6 个自助功能）

用户决策：先接自助类 6 个（请假/加班/考勤/工资条/报销/服务台），通讯录/资产/会议室暂缓；
员工自助权限已确认无需后端补端点；验证方式用真实 token。

**字段与 PC 端 DTO 严格一致**（本次核心要求，已用 mock 单测锁定请求体）：

| 功能 | appCode | 提交接口 | 字段口径（与 PC 相同） |
|------|---------|----------|------------------------|
| 请假 | ehr | POST `/api/ehr/leaves` | leaveType(编码)/startDate/endDate/reason，起止时段可选；**天数由服务端算，不传 days** |
| 加班 | ehr | POST `/api/ehr/attendance/overtimes` | workDate/startTime/endTime/reason；**type/hours 由服务端判定，不传** |
| 报销 | finance | POST `/api/finance/expenses` + `/{id}/submit` | applicant/dept（`/expenses/my-profile` 反查）/expenseType/amount/date/reason/fileIds，建单后提交 |
| 服务台 | service | POST `/api/service/tickets` + `/{id}/submit` | title/category/itemCode/itemName/kind/urgency/description；category/kind 从事项 remark 派生 |
| 考勤 | ehr | POST `/api/ehr/attendance/punches/mine` | punchTime/punchType=OUT；列表 `/attendance/my` 月日结果 |
| 工资条 | ehr | GET `/api/ehr/payroll/self` + `/self/{id}` | 列表按年本地过滤，明细按 id 点击拉取 |

**结构**：新增 `services/business-api.ts`（接口层）+ `services/feature-context.ts`（动态字典）。
字典 value 用后端编码（ANNUAL/TRAVEL/IT-01…），进入功能时从 `/leaves/type-options`、
`/settings/public/dicts/finance.expense_type`、`/api/service/catalog` 动态加载覆盖静态兜底；
`features.ts` 给 6 功能标 `api:true` 并改字段为 PC 口径（新增 `time` 字段类型），
组件按 `feature.api` 分发真实/demo fetcher。分页参数与响应壳（list/records）由 business-api 归一。

**验证**：`npm run type-check` 通过；`npm test` **53 项全通过**（新增 business-api 10 项：
appCode 归属、6 功能提交请求体字段与 PC DTO 一致、列表分页归一、工资条明细映射）；
`npm run build:h5` 成功。线上网关 `https://polaris-sso.laimengchao.site` 可达（200），
但演示账号 `yanshi/yanshi` 等登录返回 401，**端到端实测待用户提供有效账号密码后补做**。

### 14.7 我的记录：审批入口 / 撤回 / 草稿删除（2026-12-16）

- 审批反查统一走 `POST /api/accounts/approvals/latest-batch`，按当前页业务 ID × 各业务的
  普通/高级 bizType 批量查询，返回 `{id,bizId,status}` 挂载到 `FeatureRecord`；同一单据命中两条
  模板时优先「审批中」。反查失败只隐藏按钮，不阻塞业务列表。
- 「查看审批」弹窗 `ApprovalDetailModal` 拉 `/api/accounts/approvals/{id}` + `/context?view=APPROVAL`，
  展示基本信息、每步审批人/意见与服务端已翻译的表单快照；审批状态 0 时弹窗与列表都可撤回
  （`POST /{id}/withdraw`，各业务域终审回调同步本地单据状态）。
- 草稿删除走业务域 DELETE；请假/加班原本没有删除端点，本次在 EHR 补 `deleteDraft`（本人 + status=9），
  沿用申请权限码不新增权限点。报销/工单复用后端已有 DRAFT 删除。所有写操作后清 GET 缓存再刷新列表。
- 验证：App `type-check` 通过、测试 66 项全绿、H5 构建成功；EHR `mvn compile` 通过。
  Web 端草稿删除入口本轮未加（需求按 App 截图）。需要 EHR 重启后 App 删除请假/加班草稿才生效。
