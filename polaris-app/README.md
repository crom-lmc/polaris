# polaris-app（北极星移动版 · uni-app + Vue3 + TS）

Polaris 一体化企业平台的移动端，与 `polaris-web/` / `polaris-server/` 平级。一套代码可发布到 **Android / iOS App、H5、小程序**，当前线上版本 **1.0.6 / 106**（包名 `com.laimengchao.polaris`），由配置中心「App 版本」统一分发与强制更新。

> 技术选型：uni-app（Vue3 + Vite + TypeScript），App 走 WebView 渲染，**云打包无需本地 Android Studio / SDK / Xcode**。后端接口与 Web 完全共用，不建平行 API；进业务模块前经 `POST /api/auth/oauth/scope-exchange` 静默换票，UI 不出现单点登录/应用切换页。
>
> 平台整体架构见 [系统架构图](../docs/architecture.png)：移动 App 与 Web、开放平台三端并列，经 Gateway 统一接入后端 17 个业务域，并由 `settings` 承担版本分发与 uni-push 推送。

## 界面预览（浅色 / 深色双主题）

全端 36 个路由按已确认的全页面 UI 设计稿（仓库根目录 `notification-center-design.html`，41 屏）统一视觉规范，16 张代表屏截图见 [docs/screenshots/app/](../docs/screenshots/app/)。

| 推送通知栏（去审批/稍后处理） | 消息中心（全部页签） | 通知设置 | 工作台 |
|:---:|:---:|:---:|:---:|
| ![推送通知栏](../docs/screenshots/app/01-push-notification.png) | ![消息中心](../docs/screenshots/app/02-message-center.png) | ![通知设置](../docs/screenshots/app/03-notice-settings.png) | ![工作台](../docs/screenshots/app/04-workbench.png) |

| 业务发起申请 | 资格拦截 | 考勤记录 | 员工社区 |
|:---:|:---:|:---:|:---:|
| ![发起申请](../docs/screenshots/app/05-apply-workspace.png) | ![资格拦截](../docs/screenshots/app/06-qualification.png) | ![考勤记录](../docs/screenshots/app/07-attendance.png) | ![员工社区](../docs/screenshots/app/09-forum.png) |

| 转签配置 | 常用审批语 | 设置 | 版本说明 |
|:---:|:---:|:---:|:---:|
| ![转签配置](../docs/screenshots/app/10-delegate-config.png) | ![常用审批语](../docs/screenshots/app/11-opinion-config.png) | ![设置](../docs/screenshots/app/08-settings.png) | ![版本说明](../docs/screenshots/app/12-version-doc.png) |

| 深色·消息中心 | 深色·工作台 | 深色·我的 | 深色·设置 |
|:---:|:---:|:---:|:---:|
| ![深色消息中心](../docs/screenshots/app/13-message-center-dark.png) | ![深色工作台](../docs/screenshots/app/14-workbench-dark.png) | ![深色我的](../docs/screenshots/app/15-mine-dark.png) | ![深色设置](../docs/screenshots/app/16-settings-dark.png) |

## 核心功能

### 1. 消息中心与通知直达

- 底部 tabBar 为「工作台 / 消息 / 我的」三个入口；「待办」升级为**消息中心**，五个页签：**全部 / 待办 / 消息 / 审批 / 通知**，聚合站内消息、审批待办与 EHR 公告。
- 「通知」页签接入 `GET /api/ehr/announcements`（已发布且对当前人可见，支持分类/关键字筛选、置顶与阅读标记），详情 `/{id}` 打开即记读并返回富文本正文；按分类分色分图标（节假日 / 任命 / 招聘 / 晋升 / 部门 / 表彰），按日期分组（今天 / 昨天 / 近几天 / 更早），置顶单独一组，未读浅蓝底 + 左侧竖条 + 红点，底部「消息」tab 展示未读角标、支持全部已读与页面级下拉刷新。
- **通知栏快捷按钮**：审批待办类推送带「去审批 / 稍后处理」按钮，`PendingIntent.getActivity`（flags：`FLAG_UPDATE_CURRENT`、`FLAG_IMMUTABLE`、`FLAG_ACTIVITY_CLEAR_TOP`），进程被杀死后点「去审批」仍可经 `consumeLaunchIntent()` → `EV_PUSH_ACTION` → `routeNotifAction()` 直达审批详情（bizId）；点「稍后处理」或正文进消息中心。
- **uni-push 2.0 在线推送**：登录后上报 `clientId`（`/api/settings/push/bind`），登出解绑；settings 落库通知后异步下发透传消息，App 前台组装通知栏提醒，并做推送去重。
- **通知设置**：分类开关 + 夜间免打扰，控制本机通知栏提醒；入口在「我的 → 设置 → 消息通知设置」。

### 2. 工作台与业务功能

8 个一级分组、25 个功能在 `src/services/features.ts` 单点维护，首页菜单由它派生；`pages/feature/index?code=xxx` 按 `mode` 渲染 `form / resign / info / attendance / punch / booking / my-booking / faq / asset-use / asset-transfer / wiki / forum / qr-scan`：

| 分组 | 功能 |
|---|---|
| 北极星宿·人事中心 | 请假、加班、转正申请、离职申请、补卡、打卡、考勤记录、工资条、通讯录 |
| 北极星账·财务中心 | 报销 |
| 北极星会·会议管理 | 会议室、我的预约 |
| 北极星仓·资产中心 | 我的资产、领用归还、调拨管理 |
| 北极星驿·服务台 | 服务台、FAQ 知识 |
| 北极星卷·知识库 | 知识浏览、我的收藏 |
| 北极星空·员工社区 | 社区论坛 |
| 常用工具 | 扫一扫（扫码登录 PC 端） |

- **表单与记录**：请假 / 加班 / 报销 / 服务台 / 补卡 / 转正 / 离职均走真实后端，字段名与 PC 端 DTO 一致，字典值从后端动态加载；提交按 PC 端「建单 + submit」两步；支持草稿保存、删除、驳回重提、撤回，审批实例由 `/api/accounts/approvals/latest-batch` 批量反查。**转正申请仅试用期员工可发起**（含转正资格校验与拦截页），复职后档案重置为试用期可再次提交；离职申请交接人下拉已按后端分页结果数组解析。
- **考勤与工资条**：打卡页拉定位与本月日结果、支持真实补卡；考勤记录月份**放开至当前月之前任意月份（回溯 1970-01）且入职日期前不判缺卡**；工资条年份同样放开回溯，明细点击按 id 单独拉取。
- **会议室预定**：`BookingWorkspace.vue` 提供城市/日期/类型筛选与 08:00–22:00 卡片时间条，三个操作都是全屏页面（不用弹窗）：`booking-slot`（30 分钟粒度选时）→ `booking-form`（提交预定）→ `room-intro`（会议室简介），提交后 `EV_BOOKING_CHANGED` 触发刷新；换票目标 `appCode=meeting`。
- **扫一扫**：`mode=qr-scan`，用相机扫码登录 PC 端，非占位页。
- **表单页不误刷新**：`core/pull-refresh.ts` 用 `webview.setStyle({ pullToRefresh: { support } })` 在页签切换时动态开关原生下拉刷新，仅列表页签可下拉。

### 3. 审批协同与员工社区

- **审批**：审批列表（待我审批 / 已处理 / 我发起的）与审批详情、转签配置（按应用 / 业务类型维度）、常用审批语（通过意见 / 驳回意见）、选择人员。
- **员工社区**：社区首页、帖子详情、发布内容、我的社区、个人资料、消息通知、个人主页、社区列表，覆盖浏览、发帖、互动与个人主页全链路。

### 4. 我的、设置与在线升级

- **我的**：真实账号与来源、个人信息、组织通讯录、清除缓存、关于、版本说明、修改密码、退出登录。
- **设置**：浅色 / 深色 / 跟随系统三态切换，原生导航栏与 tabBar 同步联动；消息通知设置（分类开关、夜间免打扰）。
- **应用内更新**：开屏调 `/api/settings/app/version/latest?current=` 检测更新，`/releases` 展示后台维护的倒序更新说明；强制更新弹窗限高，下载改为**纯浏览器打开签名链接安装**（避免导出 `.bin` 与 FileProvider 安装失败），并备超时兜底与退出入口。

### 5. 登录与安全基础设施

- **App 自有登录页**：原生渲染，不跳系统浏览器、不复用 SSO 的 PC 页面；支持账号密码与邮箱验证码，带 `clientType=app` + `appCode=polaris-app` 调 `/api/auth/login` 或 `/api/auth/email/login`，拿到 `ct=app` 根令牌（`R<T>` 壳）。
- **OAuth 授权码流程（兼容保留）**：`startLogin` / `handleOAuthCallback` 保留 PKCE S256 + state，供后续开放平台/第三方接入复用；标准 App 登录不依赖它，也无需 scheme 回跳。
- **按应用令牌路由**：`apiRequest({ appCode, url })` 自动选对应令牌，401 静默清缓存、重换并重试一次；GET 幂等请求弱网指数退避重试 + 离线陈旧兜底，按 app 隔离。
- **深链 / 生物锁**：`polaris://open/<app>/<path>?k=v` 由 App.vue 捕获 scheme 后分发；`uni.startSoterAuthentication`（指纹/面容/设备密码）后台恢复二次校验，`VITE_BIOMETRIC_ENABLED=true` 开启。
- **审计来源**：JWT `ct=app` → 网关可信头 → `audit_event.client_type`，与 Web 区分。
- **证书锁定能力边界**：`uni.request` 不暴露证书校验回调，本期仅做 `VITE_CERT_PINS` 配置解析与 `verifyPin()` 接入点，待引入原生插件时接入 SPKI 指纹回调。

## UI 设计规范 v1.0

以 `notification-center-design.html` 为基准，全局令牌与公共类集中在 `src/App.vue`，`services/theme.ts` 负责主题切换与原生导航栏/tabBar 联动；新页面直接复用 `.ds-card / .ds-icon / .ds-tag / .ds-btn / .ds-seg / .ds-search / .ds-set-row / .ds-empty`。

| 项 | 规范 |
|---|---|
| 字体阶梯 | `44 / 34 / 28 / 26 / 24 / 22 / 20rpx`（对应设计稿 22/17/14/13/12/11/10px），禁止使用阶梯外字号 |
| 页面边距 | 左右 `28rpx`（14px）；卡片间距 `24rpx`（12px）；卡片内边距 `28rpx`（14px） |
| 圆角 | 卡片 `28rpx`；按钮 / 输入框 `20rpx`；胶囊页签 `16rpx` |
| 按钮 | 高 `88 / 72 / 60rpx`（大/中/小），左右内边距 `32 / 28 / 24rpx`，`white-space: nowrap` 防文字换行穿模 |
| 页签 | 四周 `16rpx / 28rpx` 留白，胶囊高 `60rpx`、选中态浅蓝底 `--tint-brand` + 品牌蓝字 `--primary` |
| 吸顶 | 页签高 `--tabs-h: 94rpx`、层级 20；搜索栏 `top: var(--sticky-search-top)`、层级 19；导航栏层级 50；工具栏用不透明 `--bg-page` 防叠层穿模 |
| 明暗双主题 | 浅色底 `#f5f6f8` / 卡片 `#fff` / 品牌蓝 `#2f54eb`；深色底 `#0e1015` / 卡片 `#191c23` / 浅蓝强调 `#1b2444` / 品牌蓝 `#5b7cfa`；统一走 `--bg-page` / `--bg-card` / `--text-*` / `--fg-*` / `--primary` / `--on-accent` 语义变量，页面样式不写硬编码色值 |
| 根容器高度 | `.page { min-height: 100vh !important; box-sizing: border-box; }`，避免与 `AppNavbar` 文档流占位重复扣减导航栏高度导致深色底部漏白 |

## 目录

```text
src/
  config/            运行配置（网关/SSO、client_id、回调、ct、证书/生物锁/重试/缓存策略）
  auth/              OAuth2 PKCE 登录、静默换票、刷新、令牌存储（pkce/auth/token-store）
  core/
    network/         uni.request 封装（R<T> 解包）+ 按 app 令牌路由 + 401 重换 + 弱网重试 + 离线缓存
    deeplink/        polaris://open/** 深链解析与路由分发
    security/        生物锁（uni Soter）、证书锁定能力边界与接入点
    pull-refresh.ts  表单页签动态开关原生下拉刷新
    authz/           应用可见性权限预留
  shared/            事件总线、通用分页列表逻辑（usePagedList）
  components/        AppNavbar / WorkListPanel / FeatureWorkspace / FeatureRecordList /
                     ResignPanel / AssetUsePanel / AssetTransferPanel / AttendancePanel /
                     BookingWorkspace / InfoBrowser / FaqPanel / WikiPanel / ForumMessagesPanel 等
  services/          features（功能注册表）+ business-api / meeting-api / worklist / theme / push /
                     notification-actions / app-update / about-docs / icons 等
  pages/             36 个路由页（启动、登录、消息中心、工作台、我的、审批、业务功能、
                     会议室预定、记录、设置、文档、员工社区全链路）
  App.vue            全局样式令牌、.ds-* 基础类、路由拦截与主题/更新联动
  manifest.json      App 名称、Android 包名 com.laimengchao.polaris、1.0.6/106、polaris scheme、推送模块
  pages.json         36 个页面路由与窗口配置
test/                纯逻辑单测（PKCE S256 / 深链 / 配置解析 / 分页过滤搜索 / 主题）
```

## 快速开始

Node 18+/20+（本机 v22.23.4）。依赖已安装，日常：

```bash
npm run dev:h5        # H5 调试
npm run type-check    # vue-tsc 类型检查
npm test              # vitest 纯逻辑单测
npm run build:h5      # H5 构建
```

H5 调试可用环境变量覆盖后端地址：

```bash
VITE_API_BASE=https://polaris-sso.laimengchao.site VITE_SSO_WEB=... npm run dev:h5
```

App 端在 HBuilderX 打开本目录，运行到手机/模拟器；本机 HBuilderX 位于 `F:\HBuilderX\HBuilderX.exe`。打包走「发行 → 原生 App 云打包」，勾选 Geolocation / Camera / Gallery / Maps / Push 模块，**证书必须与线上版本保持同一份**（换签名会导致用户无法覆盖安装），本地无需 Android Studio / SDK（包名与 scheme 已配置在 `src/manifest.json`）。打包完成后在配置中心「App 版本」上传 APK 并上线；同时把新 APK 覆盖到线上静态目录 `/opt/polaris/www/sso/download/polaris.apk`，推广页二维码指向 `https://polaris-sso.laimengchao.site/download/polaris.apk`（免登录直下，无需更换二维码）；推广页版本指标自动读取公开只读接口 `/api/settings/app/version/public`（仅返回版本号），配置中心点「上线」后即自动同步，无需改动推广页。

### 真机验证要点

1. 启动页 → 已登录进工作台，未登录进自有登录页，全程不跳浏览器；后台恢复按配置触发生物锁。
2. 消息中心五页签切换、公告分类与日期分组、未读角标与全部已读、下拉刷新；通知栏「去审批 / 稍后处理」在进程杀死后仍可直达。
3. 工作台按 8 个分组进入各功能：表单提交与草稿/删除/撤回、转正资格拦截、考勤历史月份与入职前不判缺卡、工资条年份回溯、会议室全屏选时预定、扫一扫登录 PC 端。
4. 设置页切换浅色 / 深色 / 跟随系统，检查原生导航栏、tabBar、底部安全区与短页面无白条，文档页与关于页头部固定。
5. 开屏版本检测拉到 `/releases` 更新说明；强制更新时浏览器打开签名 APK 链接可正常安装。
6. 审计端确认请求来源为 `app`，业务请求的「应用」列为对应目标 app。

## 边界

- 根令牌 `app=polaris-app` 只用于认证域，无业务权限；业务接口必须先 `scope-exchange`。
- Web SSO 侧透传 `client_type`，否则签出的令牌按 `web` 兜底，审计来源不准。
- 证书锁定、iOS 签名主体与 Android 备案待确认后再补齐。
- 完整阶段记录见 [docs/MOBILE-APP-PLAN.md](../docs/MOBILE-APP-PLAN.md)；每次迭代的改动与发版记录见仓库外 `../迭代文档/polaris-server/update.md`。
