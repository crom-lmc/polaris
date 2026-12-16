# polaris-app（uni-app · Vue3 + TS）

Polaris 跨平台移动 App 的**基础设施骨架**，位于现有单一仓库内，与 `polaris-web/` / `polaris-server/` 平级。
一套代码可发布到 App（Android / iOS）/ H5 / 小程序；本期只做基础设施，不含业务页面。

> 技术选型：uni-app（Vue3 + Vite + TypeScript）。
> 相比 Flutter，改用 Vue 技术栈（与 Web 端一致）、App 走 WebView 渲染、
> **云打包无需本地 Android Studio / SDK / Xcode**。后端接口与 Web 完全共用，不建平行 API。

## 目录

```
src/
  config/            运行配置（网关/SSO、client_id、回调、ct、证书/生物锁/重试/缓存策略）
  auth/              OAuth2 PKCE 登录、静默换票、刷新、令牌存储（pkce/auth/token-store）
  core/
    network/         uni.request 封装（R<T> 解包）+ 按 app 令牌路由 + 401 重换 + 弱网重试 + 离线缓存
    deeplink/        polaris://open/** 深链解析与路由分发
    security/        生物锁（uni Soter）、证书锁定能力边界与接入点
  shared/            事件总线、通用分页列表逻辑（usePagedList）
  components/        WorkListPanel（消息/待办/审批列表）+ FeatureWorkspace / FeatureRecordList /
                     InfoBrowser / AttendancePanel / DetailModal / ComingSoonPanel（一期业务功能演示）
  services/          features（功能注册表）+ business-api（6 功能真实接口）+ feature-context（动态字典）
                     + demo-features（4 功能演示数据）+ worklist（三类列表）
  pages/             splash（启动开屏，登录态分流）/ login（登录）/ index（应用，tabBar）/ feature（业务功能演示页）/
                     todo（消息+待办）/ approval / mine
  manifest.json      App 名称、Android 包名、polaris scheme、iOS URL Types
  pages.json         页面路由
tool/                （预留）平台脚本
test/                纯逻辑单测（PKCE S256 / 深链 / 配置解析 / 分页过滤搜索）
```

## 关键行为

- **App 自有登录页（主路径）**：登录页在 App 内原生渲染，不跳系统浏览器、不复用 SSO 的 PC 页面。
  支持账号密码与邮箱验证码两种方式，直接调 `POST /api/auth/login` 或 `/api/auth/email/login`，
  带 `clientType=app` + `appCode=polaris-app`，拿到 `ct=app` 的根令牌（`R<T>` 壳）。
- **OAuth 授权码流程（兼容保留）**：`startLogin`/`handleOAuthCallback` 保留标准 PKCE S256 + state
  授权码流程，供后续开放平台/第三方接入复用；标准 App 登录不依赖它，也无需 polaris scheme 回跳。
- **应用可见性（权限预留）**：`src/core/authz/app-access.ts` 只控制「应用」tab 的菜单显示/隐藏，
  默认全放行，`VITE_APP_ACCESS_ENABLED=false` 时与未接入权限一致；待办/审批/我的三个 tab 不受影响。
  后续开发完统一配置：打开开关从令牌 `apps` 声明生效，或服务端权限接口就绪后登录后调
  `setAppVisibility(fromAllowedCodes(codes))` 覆盖；应用清单与分组在首页 `groups` 维护。
- **业务功能**：「应用」tab 按 PC 端应用名分组（北极星宿·人事中心、北极星账·财务中心、
  北极星会·会议管理、北极星仓·资产中心、北极星驿·服务台、常用工具）展示 10 个功能（请假、加班、
  考勤打卡、工资条、通讯录、报销、会议室、我的资产、服务台、扫一扫），点击进入
  `pages/feature/index?code=xxx`。
  - **已接真实接口（9 个，`features.ts` 标 `api:true`）**：请假、加班、考勤打卡、工资条、
    报销、服务台、会议室、通讯录、我的资产。字段名与 PC 端后端 DTO 完全一致（LeaveApplyRequest /
    OvertimeRequest / ExpenseSave / TicketSaveRequest / BookingSaveRequest），字典 value 用后端编码
    （ANNUAL/TRAVEL/IT-01…）并在进入功能时从后端字典动态加载；提交走「建单 + submit」两步
    （与 PC 端一致），薪资明细点击时按 id 单独拉取。全部经 `apiRequest` 按 appCode 静默换票。
    实现见 `src/services/business-api.ts`（自助/通讯录/资产）与 `src/services/meeting-api.ts`（会议室）。
  - **会议室专用交互**：mode=booking，组件 `BookingWorkspace.vue` 照 PC 端移动端同款——顶部城市/日期/
    类型筛选、会议室卡片 08:00–22:00 时间条。三个操作均为**全屏页面**（不用弹窗）：
    点空闲格进 `pages/booking-slot`（垂直 30 分钟选时，起点→更晚空闲格）→ `pages/booking-form`
    （会议室/日期/时段只读，主题/人数/参会人/备注可填，提交调 `POST /api/meetingroom/bookings`），
    点「简介」进 `pages/room-intro`。选时/表单页按 URL 参数自带 roomId/date/city 调后端，
    提交后 emit `EV_BOOKING_CHANGED` 通知列表刷新。换票目标 `appCode=meeting`，接口 `/api/meetingroom/**`。
  - **仍为预留（1 个）**：「扫一扫」为预留口子（mode=coming），只展示扫码登录 PC 端的占位说明，
    不调用相机、不发登录请求。
  功能清单与字段在 `src/services/features.ts` 单点维护，首页菜单由它派生；
  移动化分级与接接口替换点见 `docs/MOBILE-APP-PLAN.md` 第十四章。
- **跨应用无感**：进模块前调 `POST /api/auth/oauth/scope-exchange`，服务端按真实授权签发
  目标 app 令牌，继承 `ct=app` 与 `sid`；UI 不出现单点登录/应用切换页。
  注意：`/token` 与 `/scope-exchange` 都是**裸 OAuth2 JSON**（snake_case），`/login` 与 `/authorize` 是 `R<T>` 壳。
- **按应用令牌路由**：`apiRequest({ appCode: 'ehr', url: '/api/ehr/...' })` 自动选对应令牌；
  401 时清缓存、静默重换并重试一次；GET 幂等请求弱网指数退避重试、离线陈旧兜底。
- **审计来源**：JWT `ct=app` → 网关可信头 → `audit_event.client_type`，与 Web 区分（后端阶段 A 已就绪）。

## 阶段 C · 移动基础设施

- **深链**：`polaris://open/<app>/<path>?k=v` 由 App.vue 捕获 scheme 事件后分发（业务深链需要
  自定义基座把 scheme 编进原生配置）；`polaris://oauth/**` 仅兼容保留的 OAuth 流程使用，
  App 自有登录页不依赖 scheme。路由表用 `register(prefix, handler)` 注册，本期为空。
- **生物锁**：`uni.startSoterAuthentication`（指纹/面容/设备密码），后台恢复时二次校验，
  `VITE_BIOMETRIC_ENABLED=true` 开启（默认关，无硬件按配置放行）。
- **弱网/离线**：GET 幂等重试（5xx/408/429/网络错误，指数退避 + 抖动），离线返回陈旧缓存，按 app 隔离。
- **证书锁定（能力边界）**：uni-app 的 `uni.request` 不暴露证书校验回调，标准 SSL Pinning 需
  原生插件（DCloud 插件市场或自定义 UTS）。本期只做配置解析（`VITE_CERT_PINS`）与 `verifyPin()`
  接入点，待引入插件时把实际 SPKI 指纹回调接入即可，不阻塞开发。H5 由浏览器信任链负责。
- **推送/设备注册**：待聚合厂商确定后再立契约接入，本期不含。

## 快速开始

Node 18+/20+（本机 v22.23.4）。依赖已安装，日常：

```bash
npm run dev:h5        # H5 调试
npm run type-check    # vue-tsc 类型检查
npm test              # vitest 纯逻辑单测（53 项，串行执行）
npm run build:h5      # H5 构建
```

App 端在 HBuilderX 打开本目录，运行到手机/模拟器；本机 HBuilderX 位于
`F:\HBuilderX\HBuilderX.exe`。首次导入若提示分配 AppID，按 HBuilderX 指引生成即可
（`src/manifest.json` 中的 `appid` 会由工具写入）。打包走「发行 → App 云打包」，
本地无需 Android Studio / SDK（包名与 scheme 已配置在 `src/manifest.json`）。

### 真机验证清单

1. 启动 App 先进入品牌开屏页 → 已登录跳「应用」页，未登录跳登录页 → 输账号密码（或邮箱验证码）→ 登录成功进入「应用」页；
   全程不跳浏览器。已登录时启动会直接进入「应用」页。
2. 「应用」页一级分组用 PC 端应用名（人事中心/财务中心/会议管理/资产中心/服务台/常用工具），
   二级为功能宫格，共 10 个功能：
   - 请假/加班/报销/服务台：真实提交（字段与 PC 端一致，请假/加班天数由后端算），可查看我的记录、
     搜索筛选、触底加载；工单/报销走建单+提交两步。
   - 工资条：真实查询，列表按年份筛选，点击拉明细；考勤打卡：拉本月日结果并真实补卡（下班打卡）。
   - 会议室：卡片时间条 + 全屏页面选时段并填表预定（选时/表单/简介各一页）；通讯录/我的资产：真分页查询 + 详情；扫一扫只展示预留说明，不调用相机。
3. 「待办」页顶部切「消息 / 待办」两个 tab：按类型过滤、关键字搜索、下滑触底加载更多；
   「审批」页同款列表（待我审批/已处理/我发起的）。当前为演示数据，接业务接口后替换数据源即可。
4. 「我的」页展示令牌里的真实账号（`sub`）与来源（`ct`），功能列表含扫一扫、个人信息、组织通讯录、
   清除缓存、关于、退出登录；扫一扫与通讯录可直接跳转对应页面。
5. 在审计端确认刚才的请求来源为 `app`，且业务请求的「应用」列为对应目标 app。
6. 开启 `VITE_BIOMETRIC_ENABLED=true` 后，后台恢复应弹出验证；失败会阻断并反复提示重试。
7. 弱网/离线验证可在网关不可达时重复触发 GET 请求，确认指数退避与陈旧缓存兜底。

「我的记录」操作区：请假/加班/报销/服务台四类的审批实例由 `/api/accounts/approvals/latest-batch`
按业务 ID 批量反查（详情/撤回也走账号中心代理，换票目标 `sso-center`）——有审批显示「查看审批」
（基本信息 + 审批进度 + 表单快照），审批实例进行中显示「撤回」，草稿显示「删除」（请假/加班
`DELETE /api/ehr/leaves|attendance/overtimes/{id}`，报销/工单走已有 DRAFT 删除），操作均二次确认。

> 应用清单与分组在 `src/services/features.ts` 的 `features` / `FEATURE_GROUPS` 中维护，新增功能只改这一处。
> 新功能接真实接口：在 `features.ts` 给功能加 `api:true` 并在 `business-api.ts` 补 fetcher/submit；
> 未加 `api` 的功能继续用 `demo-features.ts` 演示数据。待办/审批接入则替换 `worklist.ts` 的 `fetchWorkList`。

> 基础设施（静默换票、深链解析、令牌声明）的逐项自检在验证期由自检页承担，验证通过后已移除；
> 相关能力由 `npm test` 的逻辑单测覆盖，验签仍由网关负责。

H5 调试可用环境变量覆盖后端地址：

```bash
VITE_API_BASE=https://polaris-sso.laimengchao.site VITE_SSO_WEB=... npm run dev:h5
```

## 边界

- 根令牌 `app=polaris-app` 只用于认证域，无业务权限；业务接口必须先 scope-exchange。
- Web SSO 侧已配套透传 `client_type`，否则签出的令牌按 `web` 兜底，审计来源不准。
- 证书锁定、推送仍待后续阶段；业务页面已做**演示版**（本地数据，不接接口），接真实接口的替换点见
  `docs/MOBILE-APP-PLAN.md` 第十四章 14.4；深链路由表为空待业务模块注册。
- iOS 签名主体与 Android 备案待确认后再打包发布。
- 完整阶段记录见 `docs/MOBILE-APP-PLAN.md` 第十、十一、十二章。
