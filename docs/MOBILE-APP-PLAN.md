# Polaris 跨平台移动 App 基础设施规划

> 目标：不做原生双端，一套代码兼容 Android / iOS；Web 与 App 共用同一套后端接口，
> 不重复造 API；审计能明确区分请求来自 Web 还是 App；App 内跨应用访问对用户无感，
> 不暴露"单点登录/应用切换"步骤。
>
> **本期范围：只规划基础设施**——工程骨架、认证与令牌、跨应用无感、审计来源、推送/深链/安全。
> 具体业务模块（审批 / 工单 / 请假考勤 / 消息等）与灰度扩展暂不纳入，见第八章"后续业务规划"。
>
> 状态：规划稿（2026-12-15）。工程放在**现有单一仓库**的 `polaris-app/` 目录，不新建独立仓库。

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

### 2.1 推荐：Flutter（稳定版）

| 候选 | 优点 | 缺点 | 结论 |
|------|------|------|------|
| **Flutter** | 一套 Dart 代码同时产出 Android/iOS，UI 两端高度一致，性能好，长期维护成本最低，腾讯云 IM/推送等官方 SDK 齐全 | 团队需补 Dart 基础（Vue 团队约 1~2 周） | **推荐** |
| React Native | 复用 JS/TS 技能，热更新灵活 | 双端差异与原生桥接维护成本高，升级易踩坑 | 备选 |
| uni-app | Vue 语法零学习成本，可编译多端 | 性能与原生体验弱于 Flutter，复杂交互受限 | 快速验证可选 |

**选 Flutter 的理由**：这是要长期演进的企业级应用，Flutter 在"一套代码双端一致 + 性能 + 维护成本"
上综合最优；后端已彻底端无关，前端技术栈选型不牵动任何服务端设计。若团队要求零学习成本快速出 MVP，
可用 uni-app 做一期验证，二期再迁 Flutter（业务接口无需改动，迁移成本主要在 UI 层）。

### 2.2 仓库与目录约定（不新建仓库）

**不独立建仓库**：继续沿用现有单一 Git 仓库 `F:/code/polaris`，`polaris-app/` 作为与
`polaris-web/`、`polaris-server/`、`docs/`、`deploy/` 平级的一级目录。共用仓库的 `.gitignore`、
分支策略、提交与推送流程；CI/CD 按目录增量构建。

```
F:/code/polaris/                  # 唯一 Git 仓库（不变）
  polaris-web/                    # 现有 17 个 Vue 应用（不动）
  polaris-server/                 # 现有 17 个后端服务（认证 / 审计少量改动）
  polaris-app/                    # 新增：Flutter App 工程（本期只做骨架 + 基础设施）
    lib/
      core/       网络封装、令牌路由、令牌安全存储、审计头注入、异常统一处理
      auth/       OAuth2 授权码+PKCE 登录、静默换票、令牌刷新、生物锁
      modules/    业务模块占位（本期不实现）
      shared/     主题、组件、i18n（预留）
    android/  ios/
    pubspec.yaml
  docs/  deploy/                  # 现有文档与部署脚本
```

**关于复用**：`polaris-web/_shared` 是 Vue 组件，Flutter（Dart）无法直接引用；App 复用的是
后端的 API 契约（同一网关路径与字段），代码层面各自独立。若选 uni-app，则 `polaris-app/`
改为 Vue 工程，此时可抽取 `_shared` 中纯逻辑/类型定义复用。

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

- **推送**：已选第三方聚合（个推 / 极光等，具体厂商后期再定），由聚合服务覆盖 Android 各厂商通道 + iOS APNs。
  消息中心新增"设备注册"接口，Web 端不使用（本期只定方案与接口契约，实施在后期）。
- **深链 / 通知跳转**：`polaris://` scheme 直达单据详情，落 APP 内路由（本期只定义 scheme 与路由框架，
  具体页面在业务模块阶段接入）。
- **安全**：令牌存系统安全区、App 防抓包证书锁定、生物锁二次校验。
- **离线**：列表缓存 + 弱网重试的通用机制；提交类操作不强求离线。

## 七、本期实施路线（仅基础设施）

1. **阶段 A：后端认证与来源链路**（1~2 周）——改动清单 5.1 的第 1~8 项，并实现 4.3 节
   `scope-exchange` 静默换票接口；先让审计能区分 web/app、App 具备静默换票能力，不依赖 App UI 即可验证。
2. **阶段 B：App 工程骨架与登录**（2~3 周）——在仓库内 `polaris-app/` 建 Flutter 工程、
   OAuth PKCE 登录、静默换票与按 app 令牌路由、令牌安全存储、网络封装、异常统一处理。
3. **阶段 C：移动基础设施**（2 周）——推送通道、深链 scheme 与路由框架、证书锁定、生物锁、
   设备注册接口、审计前端"来源"列与筛选。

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

- **框架：Flutter**（自绘引擎、双端一致、原生安全能力成熟； uni-app 的多端优势本期用不上）。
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
