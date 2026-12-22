# Polaris 一体化企业平台

前后端一体化仓库。一次 clone 即可拿到完整源码：后端 `polaris-server/`、前端 `polaris-web/`、移动 App `polaris-app/`。

## 仓库结构

```text
polaris/
├── README.md            # 本文件：总览与快速入口
├── polaris-server/      # 后端：Java 17 + Spring Boot 3 + Spring Cloud，多模块 Maven
│   └── README.md        # 后端说明：本地部署、生产部署、模块、环境变量、FAQ
├── polaris-web/         # 前端：Vue 3 + TypeScript + Vite，17 个独立应用
│   └── README.md        # 前端说明：本地部署、生产部署、应用与端口、FAQ
├── polaris-app/         # 移动 App：uni-app + Vue 3 + TS，一套代码发布 Android / H5 / 小程序
│   └── README.md        # App 说明：功能清单、UI 规范、明暗双主题、通知中心、打包与发版
└── docs/                # 架构图、独立使用手册与 E2E 报告：审批、消息配置、埋点、接口平台、文件/附件、审计、资产中心
    ├── architecture.png / architecture.svg  # 平台整体架构图（生成脚本 architecture-generate.py）
    ├── APPROVAL-GUIDE.md
    ├── MESSAGE-CONFIG-GUIDE.md
    ├── EMBED-POINT-GUIDE.md
    ├── OPENAPI-GUIDE.md
    ├── FILE-GUIDE.md
    ├── AUDIT-GUIDE.md
    └── e2e-asset-2026-12-05/  # 资产中心 E2E 报告与截图
```

## 系统架构

![Polaris 一体化企业平台架构图](docs/architecture.png)

三端（移动 App / 17 个 Web 应用 / 第三方 OpenAPI）经 Nginx 与 `polaris-sso-gateway` 统一接入，共享 RS256 JWT、单点登录与 RBAC 权限体系；`settings` 与 `file` / `audit` 提供审批、消息、App 版本分发、统一存储与全链路审计底座；17 个业务域后端按域独立库，内部经 OpenFeign + `X-Internal-Token` 协同。矢量源文件与生成脚本见 [architecture.svg](docs/architecture.svg) / [architecture-generate.py](docs/architecture-generate.py)。

## 在线体验

生产环境已部署，可通过统一账号在任意应用登录（单点登录后互相免登）：

| 应用 | 访问地址 |
|:---|:---|
| 北极星钥·认证中心 | https://polaris-sso.laimengchao.site/ |
| 北极星宿·人事中心 | https://polaris-ehr.laimengchao.site/ |
| 北极星源·内容管理 | https://polaris-cms.laimengchao.site/ |
| 北极星典·配置中心 | https://polaris-settings.laimengchao.site/ |
| 北极星轨·调度中心 | https://polaris-job.laimengchao.site/ |
| 北极星桥·接口中心 | https://polaris-openapi.laimengchao.site/ |
| 北极星空·员工社区 | https://polaris-forum.laimengchao.site/ |
| 北极星核·社区管理 | https://polaris-forum.laimengchao.site/admin/ |
| 北极星门·员工门户 | https://polaris-cms.laimengchao.site/portal/ |
| 北极星云·存储中心 | https://polaris-file.laimengchao.site/ |
| 北极星眼·审计平台 | https://polaris-audit.laimengchao.site/ |
| 北极星会·会议管理 | https://poraris-meeting.laimengchao.site/ |
| 北极星账·财务中心 | https://polaris-finance.laimengchao.site/ |
| 北极星契·合同平台 | https://polaris-contract.laimengchao.site/ |
| 北极星卷·知识库 | https://polaris-wiki.laimengchao.site/ |
| 北极星驿·服务台 | https://polaris-service.laimengchao.site/ |
| 北极星仓·资产中心 | https://polaris-asset.laimengchao.site/ |

**演示账号**：`yanshi` / `yanshi`

> 该账号拥有全部菜单的查看权限，可用于浏览各应用功能；为保护线上数据，演示账号**只读**，点击新增 / 编辑 / 删除等写操作会提示「演示账户不能进行操作」。
>
> **首次使用需由管理员在「配置中心 → 安全配置」中打开「演示模式」开关**（默认关闭）。演示模式关闭时，演示账号无法登录（提示「演示模式未开启，演示账号暂不可登录」）；开启后方可登录。该开关同时控制：关闭演示模式可随时收回演示账号的登录权限。演示账号访问安全配置页时，默认密码等敏感字段一律脱敏显示。

**移动端 App（北极星移动版）**：当前线上版本 **1.0.5 / 105**（包名 `com.laimengchao.polaris`），由配置中心「App 版本」统一分发与强制更新；Android 用户打开 App 检测到新版本后直接用浏览器下载安装。详见 [App README](polaris-app/README.md)。

## 界面预览

### 移动端 App（浅色 / 深色双主题）

按已确认的全页面 UI 设计稿（`notification-center-design.html`，41 屏 / 覆盖 `pages.json` 全部 36 个路由）统一视觉规范，支持浅色、深色与跟随系统；16 张代表屏截图见 [docs/screenshots/app/](docs/screenshots/app/)。

| 推送通知栏（去审批/稍后处理） | 消息中心（五页签） | 通知设置 | 工作台 |
|:---:|:---:|:---:|:---:|
| ![推送通知栏](docs/screenshots/app/01-push-notification.png) | ![消息中心](docs/screenshots/app/02-message-center.png) | ![通知设置](docs/screenshots/app/03-notice-settings.png) | ![工作台](docs/screenshots/app/04-workbench.png) |

| 业务发起申请 | 转正资格拦截 | 考勤记录 | 员工社区 |
|:---:|:---:|:---:|:---:|
| ![发起申请](docs/screenshots/app/05-apply-workspace.png) | ![资格拦截](docs/screenshots/app/06-qualification.png) | ![考勤记录](docs/screenshots/app/07-attendance.png) | ![员工社区](docs/screenshots/app/09-forum.png) |

| 深色·消息中心 | 深色·工作台 | 深色·我的 | 深色·设置 |
|:---:|:---:|:---:|:---:|
| ![深色消息中心](docs/screenshots/app/13-message-center-dark.png) | ![深色工作台](docs/screenshots/app/14-workbench-dark.png) | ![深色我的](docs/screenshots/app/15-mine-dark.png) | ![深色设置](docs/screenshots/app/16-settings-dark.png) |

### 17 个 Web 应用

以下截图共 **149 张**，覆盖 17 个前端应用的主要模块与菜单，以及最近新增的 App 版本管理、审批转签配置、常用审批语页面，均来自生产环境（[polaris-sso.laimengchao.site](https://polaris-sso.laimengchao.site/)），原图见 [docs/screenshots/](docs/screenshots/)。截图为阶段性基线，合同概览、供应商黑名单等部分页面以功能清单为准，截图后续补齐；资产中心完整端到端流程与截图说明见 [资产中心 E2E 报告](docs/e2e-asset-2026-12-05/README.md)。

**新增功能预览（配置中心）**

| App 版本管理（三态与上线） | 审批转签配置 | 常用审批语 |
|:---:|:---:|:---:|
| ![App 版本管理](docs/screenshots/147-settings-app-version.png) | ![审批转签配置](docs/screenshots/148-settings-approval-delegates.png) | ![常用审批语](docs/screenshots/149-settings-approval-opinions.png) |

**快速预览**

| 统一登录 | 北极星钥-工作台 | 北极星宿-组织树 |
|:---:|:---:|:---:|
| ![统一登录](docs/screenshots/01-login.png) | ![工作台](docs/screenshots/02-sso-dashboard.png) | ![组织树](docs/screenshots/17-ehr-orgs.png) |

| 北极星桥-概览 | 应用授权 | 调用日志 |
|:---:|:---:|:---:|
| ![开放平台概览](docs/screenshots/08-openapi-dashboard.png) | ![应用授权](docs/screenshots/11-openapi-authz.png) | ![调用日志](docs/screenshots/13-openapi-logs.png) |

| 北极星源-文章 | 北极星空·员工社区 | 北极星门·员工门户 |
|:---:|:---:|:---:|
| ![文章列表](docs/screenshots/18-cms-articles.png) | ![论坛首页](docs/screenshots/20-forum-home.png) | ![门户首页](docs/screenshots/22-portal-home.png) |

| 北极星典-业务点配置 | 北极星核-抽奖配置 | 北极星宿-考勤管理 |
|:---:|:---:|:---:|
| ![业务点配置](docs/screenshots/51-settings-bizpoints.png) | ![抽奖配置](docs/screenshots/70-forumadmin-lottery.png) | ![考勤管理](docs/screenshots/41-ehr-attendance.png) |

| 北极星云-概览 | 北极星眼-审计事件 | 北极星会-会议室概览 |
|:---:|:---:|:---:|
| ![文件服务](docs/screenshots/81-file-overview.png) | ![审计事件](docs/screenshots/88-audit-events.png) | ![北极星会概览](docs/screenshots/93-meeting-overview.png) |

| 北极星会-位置维护 | 北极星会-会议室预定 | 北极星会-我的预定 |
|:---:|:---:|:---:|
| ![位置维护](docs/screenshots/94-meeting-locations.png) | ![会议室预定](docs/screenshots/96-meeting-booking.png) | ![我的预定](docs/screenshots/97-meeting-mybookings.png) |

| 北极星账-财务概览 | 北极星账-应收应付 | 北极星契-采购合同 |
|:---:|:---:|:---:|
| ![财务概览](docs/screenshots/98-finance-overview.png) | ![应收应付](docs/screenshots/102-finance-ar-ap.png) | ![采购合同](docs/screenshots/107-contract-purchase.png) |

| 北极星契-销售合同 | 北极星契-付款计划 | 北极星契-收款计划 |
|:---:|:---:|:---:|
| ![销售合同](docs/screenshots/108-contract-sales.png) | ![付款计划](docs/screenshots/109-contract-payment-plan.png) | ![收款计划](docs/screenshots/110-contract-receipt-plan.png) |

| 北极星驿-工作台 | 北极星驿-服务目录 | 北极星驿-工单池 |
|:---:|:---:|:---:|
| ![工作台](docs/screenshots/121-service-dashboard.png) | ![服务目录](docs/screenshots/122-service-catalog.png) | ![工单池](docs/screenshots/124-service-pool.png) |

| 北极星仓-资产概览 | 北极星仓-资产卡片 | 北极星仓-账实核对 |
|:---:|:---:|:---:|
| ![资产概览](docs/screenshots/130-asset-dashboard.png) | ![资产卡片](docs/screenshots/131-asset-cards.png) | ![账实核对](docs/screenshots/137-asset-reconcile.png) |

**完整截图索引（点击展开各应用）**

<details>
<summary>① 北极星钥·认证中心 sso-web（13 张）</summary>

| 登录 | 工作台概览 | 我的应用 | 审批中心 |
|:---:|:---:|:---:|:---:|
| ![登录](docs/screenshots/01-login.png) | ![概览](docs/screenshots/02-sso-dashboard.png) | ![我的应用](docs/screenshots/23-sso-myapps.png) | ![审批中心](docs/screenshots/24-sso-approvals.png) |

| 待办提醒 | 通知中心 | 账户管理 | 角色管理 |
|:---:|:---:|:---:|:---:|
| ![待办提醒](docs/screenshots/25-sso-messages.png) | ![通知中心](docs/screenshots/26-sso-notices.png) | ![账户管理](docs/screenshots/03-sso-account.png) | ![角色管理](docs/screenshots/27-sso-roles.png) |

| 权限管理 | 应用管理 | 登录日志 | 个人信息 |
|:---:|:---:|:---:|:---:|
| ![权限管理](docs/screenshots/28-sso-permissions.png) | ![应用管理](docs/screenshots/29-sso-apps.png) | ![登录日志](docs/screenshots/30-sso-logs.png) | ![个人信息](docs/screenshots/31-sso-profile.png) |

| 修改密码 |
|:---:|
| ![修改密码](docs/screenshots/32-sso-password.png) |

</details>

<details>
<summary>② 北极星宿·人事中心 ehr-web（12 张）</summary>

| 概览 | 组织架构 | 人员管理 | 请假管理 |
|:---:|:---:|:---:|:---:|
| ![概览](docs/screenshots/04-ehr-dashboard.png) | ![组织架构](docs/screenshots/17-ehr-orgs.png) | ![人员管理](docs/screenshots/16-ehr-employees.png) | ![请假管理](docs/screenshots/33-ehr-leaves.png) |

| 离职申请 | 转正申请 | 审批中心 | 招聘管理 |
|:---:|:---:|:---:|:---:|
| ![离职申请](docs/screenshots/34-ehr-resign.png) | ![转正申请](docs/screenshots/35-ehr-regularize.png) | ![审批中心](docs/screenshots/36-ehr-approvals.png) | ![招聘管理](docs/screenshots/37-ehr-recruit.png) |

| 通知管理 | 审计日志 | 人力台账 | 考勤管理 |
|:---:|:---:|:---:|:---:|
| ![通知管理](docs/screenshots/38-ehr-announcements.png) | ![审计日志](docs/screenshots/39-ehr-auditlogs.png) | ![人力台账](docs/screenshots/40-ehr-ledgers.png) | ![考勤管理](docs/screenshots/41-ehr-attendance.png) |

</details>

<details>
<summary>③ 北极星源·内容管理 cms-web（8 张）</summary>

| 概览 | 内容管理 | 分类管理 | 标签管理 |
|:---:|:---:|:---:|:---:|
| ![概览](docs/screenshots/05-cms-dashboard.png) | ![内容管理](docs/screenshots/18-cms-articles.png) | ![分类管理](docs/screenshots/42-cms-categories.png) | ![标签管理](docs/screenshots/43-cms-tags.png) |

| 媒体库 | Banner 管理 | 友情链接 | 门户设置 |
|:---:|:---:|:---:|:---:|
| ![媒体库](docs/screenshots/44-cms-media.png) | ![Banner 管理](docs/screenshots/45-cms-banners.png) | ![友情链接](docs/screenshots/46-cms-links.png) | ![门户设置](docs/screenshots/47-cms-portal.png) |

</details>

<details>
<summary>④ 北极星典·配置中心 settings-web（13 张）</summary>

| 概览 | 字典配置 | 主数据 | 审批模板 |
|:---:|:---:|:---:|:---:|
| ![概览](docs/screenshots/06-settings-dashboard.png) | ![字典配置](docs/screenshots/19-settings-dicts.png) | ![主数据](docs/screenshots/48-settings-bizdata.png) | ![审批模板](docs/screenshots/49-settings-approvaltemplates.png) |

| 业务场景 | 业务点配置 | 安全配置 | 消息配置 |
|:---:|:---:|:---:|:---:|
| ![业务场景](docs/screenshots/50-settings-scenes.png) | ![业务点配置](docs/screenshots/51-settings-bizpoints.png) | ![安全配置](docs/screenshots/52-settings-security.png) | ![消息配置](docs/screenshots/53-settings-notices.png) |

| 埋点配置 | 单号配置 | App 版本管理 | 审批转签配置 |
|:---:|:---:|:---:|:---:|
| ![埋点配置](docs/screenshots/54-settings-embedpoints.png) | ![单号配置](docs/screenshots/55-settings-coderules.png) | ![App 版本管理](docs/screenshots/147-settings-app-version.png) | ![审批转签配置](docs/screenshots/148-settings-approval-delegates.png) |

| 常用审批语 |
|:---:|
| ![常用审批语](docs/screenshots/149-settings-approval-opinions.png) |

</details>

<details>
<summary>⑤ 北极星轨·调度中心 job-web（4 张）</summary>

| 任务管理 | 调度日志 | 执行器 | 报警配置 |
|:---:|:---:|:---:|:---:|
| ![任务管理](docs/screenshots/07-job-dashboard.png) | ![调度日志](docs/screenshots/56-job-logs.png) | ![执行器](docs/screenshots/57-job-executors.png) | ![报警配置](docs/screenshots/58-job-alarms.png) |

</details>

<details>
<summary>⑥ 北极星桥·接口中心 openapi-web（8 张）</summary>

| 概览 | API 管理 | 对接应用 | 应用授权 |
|:---:|:---:|:---:|:---:|
| ![概览](docs/screenshots/08-openapi-dashboard.png) | ![API 管理](docs/screenshots/09-openapi-endpoints.png) | ![对接应用](docs/screenshots/10-openapi-apps.png) | ![应用授权](docs/screenshots/11-openapi-authz.png) |

| 出站渠道 | 调用日志 | 统计报表 | 平台设置 |
|:---:|:---:|:---:|:---:|
| ![出站渠道](docs/screenshots/12-openapi-channels.png) | ![调用日志](docs/screenshots/13-openapi-logs.png) | ![统计报表](docs/screenshots/14-openapi-stats.png) | ![平台设置](docs/screenshots/15-openapi-settings.png) |

</details>

<details>
<summary>⑦ 北极星核·社区管理 forum-admin-web（12 张）</summary>

| 概览 | 内容管理 | 评论管理 | 举报管理 |
|:---:|:---:|:---:|:---:|
| ![概览](docs/screenshots/59-forumadmin-overview.png) | ![内容管理](docs/screenshots/60-forumadmin-threads.png) | ![评论管理](docs/screenshots/61-forumadmin-comments.png) | ![举报管理](docs/screenshots/62-forumadmin-reports.png) |

| 板块与标签 | 站点管理 | 敏感词管理 | 礼品发放 |
|:---:|:---:|:---:|:---:|
| ![板块与标签](docs/screenshots/63-forumadmin-taxonomy.png) | ![站点管理](docs/screenshots/64-forumadmin-site.png) | ![敏感词管理](docs/screenshots/65-forumadmin-sensitive.png) | ![礼品发放](docs/screenshots/66-forumadmin-exchanges.png) |

| 礼品管理 | 勋章管理 | 等级晋升 | 抽奖配置 |
|:---:|:---:|:---:|:---:|
| ![礼品管理](docs/screenshots/67-forumadmin-gifts.png) | ![勋章管理](docs/screenshots/68-forumadmin-badges.png) | ![等级晋升](docs/screenshots/69-forumadmin-levels.png) | ![抽奖配置](docs/screenshots/70-forumadmin-lottery.png) |

</details>

<details>
<summary>⑧ 北极星空·员工社区 forum-web（10 张）</summary>

| 首页 | 抽奖 | 积分中心 | 等级 |
|:---:|:---:|:---:|:---:|
| ![首页](docs/screenshots/20-forum-home.png) | ![抽奖](docs/screenshots/21-forum-lottery.png) | ![积分中心](docs/screenshots/71-forum-points.png) | ![等级](docs/screenshots/72-forum-levels.png) |

| 兑换礼品 | 勋章 | 关于 | 消息通知 |
|:---:|:---:|:---:|:---:|
| ![兑换礼品](docs/screenshots/73-forum-gifts.png) | ![勋章](docs/screenshots/74-forum-badges.png) | ![关于](docs/screenshots/75-forum-about.png) | ![消息通知](docs/screenshots/76-forum-notifications.png) |

| 我的收藏 | 个人中心 |
|:---:|:---:|
| ![我的收藏](docs/screenshots/77-forum-favorites.png) | ![个人中心](docs/screenshots/78-forum-profile.png) |

</details>

<details>
<summary>⑨ 北极星门·员工门户 portal-web（3 张）</summary>

| 首页 | 内容列表 | 加入我们 |
|:---:|:---:|:---:|
| ![首页](docs/screenshots/22-portal-home.png) | ![内容列表](docs/screenshots/79-portal-list.png) | ![加入我们](docs/screenshots/80-portal-careers.png) |

</details>

<details>
<summary>⑩ 北极星云·存储中心 file-web（6 张，按菜单）</summary>

| 概览 | 文件管理 | 回收站 |
|:---:|:---:|:---:|
| ![概览](docs/screenshots/81-file-overview.png) | ![文件管理](docs/screenshots/82-file-files.png) | ![回收站](docs/screenshots/83-file-recycle.png) |

| 分享管理 | 存储策略 | 附件设置 |
|:---:|:---:|:---:|
| ![分享管理](docs/screenshots/84-file-shares.png) | ![存储策略](docs/screenshots/85-file-policies.png) | ![附件设置](docs/screenshots/86-file-attachment-settings.png) |

</details>

<details>
<summary>⑪ 北极星眼·审计平台 audit-web（6 张，按菜单）</summary>

| 概览 | 审计事件 | 登录审计 |
|:---:|:---:|:---:|
| ![概览](docs/screenshots/87-audit-overview.png) | ![审计事件](docs/screenshots/88-audit-events.png) | ![登录审计](docs/screenshots/89-audit-login.png) |

| 系统日志 | 日志文件 | 全局设置 |
|:---:|:---:|:---:|
| ![系统日志](docs/screenshots/90-audit-system-logs.png) | ![日志文件](docs/screenshots/91-audit-log-files.png) | ![全局设置](docs/screenshots/92-audit-settings.png) |

</details>

<details>
<summary>⑫ 北极星会 meeting-web（5 张，按菜单）</summary>

| 概览 | 位置维护 | 会议室维护 |
|:---:|:---:|:---:|
| ![会议室概览](docs/screenshots/93-meeting-overview.png) | ![位置维护](docs/screenshots/94-meeting-locations.png) | ![会议室维护](docs/screenshots/95-meeting-rooms.png) |

| 会议室预定 | 我的预定 |
|:---:|:---:|
| ![会议室预定](docs/screenshots/96-meeting-booking.png) | ![我的预定](docs/screenshots/97-meeting-mybookings.png) |

</details>

<details>
<summary>⑬ 北极星账·财务中心 finance-web（8 张，按菜单）</summary>

| 财务概览 | 凭证管理 | 费用报销 | 预算管理 |
|:---:|:---:|:---:|:---:|
| ![财务概览](docs/screenshots/98-finance-overview.png) | ![凭证管理](docs/screenshots/99-finance-voucher.png) | ![费用报销](docs/screenshots/100-finance-expense.png) | ![预算管理](docs/screenshots/101-finance-budget.png) |

| 应收应付 | 财务报表 | 会计科目 | 预算科目 |
|:---:|:---:|:---:|:---:|
| ![应收应付](docs/screenshots/102-finance-ar-ap.png) | ![财务报表](docs/screenshots/103-finance-report.png) | ![会计科目](docs/screenshots/104-finance-account-subject.png) | ![预算科目](docs/screenshots/105-finance-budget-subject.png) |

</details>

<details>
<summary>⑭ 北极星契·合同平台 contract-web（8 张，按菜单）</summary>

| 采购计划 | 采购合同 | 销售合同 | 付款计划 |
|:---:|:---:|:---:|:---:|
| ![采购计划](docs/screenshots/106-contract-purchase-plan.png) | ![采购合同](docs/screenshots/107-contract-purchase.png) | ![销售合同](docs/screenshots/108-contract-sales.png) | ![付款计划](docs/screenshots/109-contract-payment-plan.png) |

| 收款计划 | 往来单位 | 物料维护 | 项目维护 |
|:---:|:---:|:---:|:---:|
| ![收款计划](docs/screenshots/110-contract-receipt-plan.png) | ![往来单位](docs/screenshots/111-contract-partner.png) | ![物料维护](docs/screenshots/112-contract-material.png) | ![项目维护](docs/screenshots/113-contract-project.png) |

</details>

<details>
<summary>⑮ 北极星卷·知识库 wiki-web（7 张，按菜单）</summary>

| 知识工作台 | 知识浏览 | 知识管理 | 知识模板 |
|:---:|:---:|:---:|:---:|
| ![知识工作台](docs/screenshots/114-wiki-overview.png) | ![知识浏览](docs/screenshots/115-wiki-browse.png) | ![知识管理](docs/screenshots/116-wiki-articles.png) | ![知识模板](docs/screenshots/117-wiki-templates.png) |

| 专题专辑 | 我的收藏 | 统计报表 |
|:---:|:---:|:---:|
| ![专题专辑](docs/screenshots/118-wiki-topics.png) | ![我的收藏](docs/screenshots/119-wiki-favorites.png) | ![统计报表](docs/screenshots/120-wiki-stats.png) |

</details>

<details>
<summary>⑯ 北极星驿·服务台 service-web（9 张，按菜单）</summary>

| 工作台 | 服务目录 | 我的工单 | 工单池 |
|:---:|:---:|:---:|:---:|
| ![工作台](docs/screenshots/121-service-dashboard.png) | ![服务目录](docs/screenshots/122-service-catalog.png) | ![我的工单](docs/screenshots/123-service-tickets.png) | ![工单池](docs/screenshots/124-service-pool.png) |

| 基础统计 | 分派规则 | 满意度评价 | FAQ 知识 |
|:---:|:---:|:---:|:---:|
| ![基础统计](docs/screenshots/125-service-stats.png) | ![分派规则](docs/screenshots/126-service-rules.png) | ![满意度评价](docs/screenshots/127-service-satisfaction.png) | ![FAQ 知识](docs/screenshots/128-service-faqs.png) |

| 统一待办 |
|:---:|
| ![统一待办](docs/screenshots/129-service-todos.png) |

</details>

<details>
<summary>⑰ 北极星仓·资产中心 asset-web（17 张，按菜单）</summary>

| 资产概览 | 资产卡片 | 入库管理 | 领用归还 |
|:---:|:---:|:---:|:---:|
| ![资产概览](docs/screenshots/130-asset-dashboard.png) | ![资产卡片](docs/screenshots/131-asset-cards.png) | ![入库管理](docs/screenshots/132-asset-inbound.png) | ![领用归还](docs/screenshots/133-asset-use.png) |

| 维修管理 | 折旧管理 | 报废处置 | 账实核对 |
|:---:|:---:|:---:|:---:|
| ![维修管理](docs/screenshots/134-asset-repair.png) | ![折旧管理](docs/screenshots/135-asset-depreciation.png) | ![报废处置](docs/screenshots/136-asset-dispose.png) | ![账实核对](docs/screenshots/137-asset-reconcile.png) |

| 审批记录 | 新建入库单 | 验收单选择 | 领用单字段 |
|:---:|:---:|:---:|:---:|
| ![审批记录](docs/screenshots/138-asset-approval-center.png) | ![新建入库单](docs/screenshots/139-asset-inbound-drawer.png) | ![验收单选择](docs/screenshots/140-asset-acceptance-picker.png) | ![领用单字段](docs/screenshots/141-asset-use-fields.png) |

| 新建领用单 | 保管人姓名 | 申请人姓名 | 用途下拉 |
|:---:|:---:|:---:|:---:|
| ![新建领用单](docs/screenshots/142-asset-use-create.png) | ![保管人姓名](docs/screenshots/143-asset-custodian-name.png) | ![申请人姓名](docs/screenshots/144-asset-use-applicant-name.png) | ![用途下拉](docs/screenshots/145-asset-purpose-dropdown.png) |

| 其他用途补充说明 |
|:---:|
| ![其他用途补充说明](docs/screenshots/146-asset-purpose-other.png) |

</details>

## 快速开始

```bash
git clone https://github.com/crom-lmc/polaris.git
cd polaris
```

- [后端：从 clone 到启动 / 上线](polaris-server/README.md#一从-clone-到启动本地部署) — JDK 17、Maven 3.9+、MySQL、Redis；建库导 SQL、配密钥与环境变量、按序启动服务；生产 jar 发布与 Docker/Nginx。
- [前端：从 clone 到启动 / 上线](polaris-web/README.md#一从-clone-到启动本地部署) — Node.js 20、各应用 `npm ci && npm run dev`；生产 `npm run build` 后发布 dist 到 Nginx。
- [移动 App：功能、UI 规范与云打包](polaris-app/README.md) — uni-app + Vue3 + TS；H5 调试 `npm run dev:h5`，Android 在 HBuilderX 云打包，1.0.5 已上线。

## 平台能力

平台由 17 个业务域 / 平台组成，每个域都有独立的后端服务与前端应用，经 Gateway 统一接入、共享 SSO 登录与 RBAC 权限体系。

| 业务域 | 后端服务（端口） | 前端应用（开发端口） | 核心能力 |
|---|---|---|---|
| 北极星钥·认证中心 | gateway 9080 / auth 9001 / account 9002 | `polaris-sso-web` (5173) | 登录/验证码/单点登录、RS256 令牌签发与吊销、账号/角色/权限码、应用登记与授权、组织数据范围、审批中心、登录日志 |
| 北极星宿·人事中心 | ehr 9006 | `polaris-ehr-web` (5179) | 组织树、员工档案、合同/司龄/年假、考勤与假勤、招聘、转正离职、审批协同、公告、人力台账 |
| 北极星典·配置中心 | settings 9007 | `polaris-settings-web` (5180) | 数据字典、单号规则、主数据、审批流程与场景、统一待办已办、**消息配置（事件编码 + 模板 + 渠道）**、**埋点配置（key → JSON 值的业务开关 / 阈值 / 审批分流）**与安全配置；见 [消息配置指南](docs/MESSAGE-CONFIG-GUIDE.md)、[埋点配置指南](docs/EMBED-POINT-GUIDE.md) |
| 北极星源·内容管理 | cms 9004 | `polaris-cms-web` (5177) | 文章草稿/审批/发布、Markdown 编辑、树形栏目、Banner/推荐位、媒体与友链 |
| 北极星门·员工门户 | portal 9005 | `polaris-portal-web` (5178) | 聚合 CMS 公开内容、统一待办、招聘展示、门户首页与文章详情 |
| 北极星轨·调度中心 | job 9008 | `polaris-job-web` (5181) | 任务定义与 Cron、执行器与 Handler、启停/触发、执行日志与失败报警 |
| 北极星空·员工社区 | forum 9009 | `polaris-forum-web` (5182) | 板块/标签/帖子浏览与发布、积分等级徽章、抽奖（九宫格/转盘）与礼品兑换 |
| 北极星核·社区管理 | forum 9009 | `polaris-forum-admin-web` (5183) | 内容审核（帖子/评论/举报）、板块标签与站点设置、敏感词、礼品发放、活动运营 |
| **北极星桥·接口中心** | openapi 9010（独立库 `polaris_openapi`） | `polaris-openapi-web` (5184) | 第三方 `appCode+appSecret` 换票、接口级授权、入/出站调用、限流防重放、调用日志与统计、出站渠道凭证托管；见 [接口平台指南](docs/OPENAPI-GUIDE.md) |
| **北极星云·存储中心** | file 9011（独立库 `polaris_file`） | `polaris-file-web` (5185) | 附件/合同/档案统一存储，PUBLIC/PRIVATE 均走签名 URL，分享提取码、回收站、配额、在线预览，图片/PDF/SVG/OFFICE 水印与下载留痕；概览近 5 天上传统计、日期含年份，上传趋势可跨年度统计；见 [文件与附件指南](docs/FILE-GUIDE.md) |
| **北极星眼·审计平台** | audit 9012（独立库 `polaris_audit`） | `polaris-audit-web` (5186) | 全量审计事件与系统日志、登录/敏感操作留痕、全局配置与保留期、CSV 导出，网关异步兜底上报；见 [审计中心指南](docs/AUDIT-GUIDE.md) |
| **北极星会·会议管理** | meeting 9013（独立库 `polaris_meetingroom`） | `polaris-meeting-web` (5187) | 大楼/楼层/会议室台账、24 小时时间轴选时与冲突检测、参会邀请与站内信、签到/延时/释放、未签到自动释放与爽约禁约规则，移动端兼容 |
| **北极星账·财务中心** | finance 9014（独立库 `polaris_finance`） | `polaris-finance-web` (5188) | 会计科目/预算科目、预算额度与执行率、费用报销、凭证与过账、应收应付与收款计划、核销与账龄、财务报表；审批回调生成凭证、核销后回填余额；月度收支按已过账凭证服务端聚合全年 12 个月，统计卡走 SQL 聚合 |
| **北极星契·合同平台** | contract 9015（独立库 `polaris_contract`） | `polaris-contract-web` (5189) | 合同概览、采购计划、采购/销售合同台账、清单验收、付款/收款计划、往来单位/物料分类/物料/项目主数据、供应商黑名单（移入/移出均走审批）；按节点阶段控制验收与收付款，跨服联动财务应收应付与预算 |
| **北极星卷·知识库** | wiki 9016（独立库 `polaris_wiki`） | `polaris-wiki-web` (5191) | 公开知识 / 授权知识 / 知识沉淀：知识工作台、分类浏览、知识管理与审批、富文本/Markdown 正文、模板与专题专辑、收藏点赞、评论与版本历史、统计报表；按组织数据范围授权，附件走统一文件服务，聚合统计走 SQL 提效 |
| **北极星驿·服务台** | service 9017 | `polaris-service-web` (5192) | 服务目录与自助提单、工单池/接单处理、分派规则与自动派单（按事项 + 申请人部门命中并按在手工单数分摊）、SLA 与满意度评价、FAQ 知识库（常见/长尾分页）、统一待办；工单全链路留痕、审批回调驱动状态、附件走统一文件服务、统计走 SQL 聚合 |
| **北极星仓·资产中心** | asset 9018（独立库 `polaris_asset`） | `polaris-asset-web` (5193) | 合同验收转固与一物一卡、入库/领用归还/维修/调拨/盘点/折旧/报废处置、账实核对；审批回调驱动领用与报废状态，凭证、成本中心与预算释放联动财务；见 [资产中心 E2E 报告](docs/e2e-asset-2026-12-05/README.md) |
| **北极星移动版 · App** | 复用上述全部后端服务，settings 9007 承担版本分发与推送 | `polaris-app`（uni-app，Android / H5 / 小程序） | 36 个路由 / 41 屏全页面按设计规范统一并支持浅色/深色双主题；消息中心五页签与 EHR 公告通知、通知栏「去审批 / 稍后处理」直达；转正离职草稿/删除/驳回重提、考勤与工资条历史回溯、会议室全屏选时预定、员工社区全链路；uni-push 2.0 在线推送、应用内版本检测与浏览器下载更新；见 [App README](polaris-app/README.md) |

多条横向能力贯穿所有业务域：

- **认证与鉴权**：用户登录由 auth 签发 RS256 令牌，Gateway 验签并查吊销名单；前端经一次性 ticket 换登录态；服务端按权限码 + 组织数据范围双层控制。
- **审批与消息**：settings 提供统一审批流程与站内消息，EHR/CMS 等业务通过回调接入，失败可重试且回调幂等。
- **开放能力**：对外由开放平台统一暴露接口并审计，对内经 `X-Internal-Token` 调用 `/internal/**`，私钥与内部令牌只通过环境变量或 `ENC(...)` 注入。
- **文件与审计**：CMS / 论坛 / EHR 的附件走统一文件服务并支持下载水印；网关与业务服务的审计事件异步上报审计中心，全量留痕且不受业务库分库影响。
- **合同财务闭环**：合同中心维护采购计划、合同、清单验收与收付款计划；经内部令牌调用财务中心的预算科目/预算占用、应收应付创建与结算回调，形成「计划 → 合同 → 验收 → 收付款 → 凭证 → 账表」全链路。
- **资产生命周期闭环**：合同验收生成入库单并按一物一卡建卡，资产中心管理领用、归还、维修、调拨、盘点、折旧与报废处置；领用/报废经审批中心回调流转，转固、折旧与核销凭证回写财务，账实核对按成本中心比对台账与财务固定资产科目。

各模块的完整功能清单见：[后端 README · 五、功能模块](polaris-server/README.md#五功能模块) 与 [前端 README · 四、功能模块](polaris-web/README.md#四功能模块)。

### 最近新增的能力（移动 App、版本分发、审批协同与人事自助）

- **北极星移动版 App（1.0.5 / 105 已上线）**：`polaris-app/` 基于 uni-app（Vue3 + TS），一套代码覆盖 Android / H5 / 小程序，`pages.json` 共 36 个路由，按全页面 UI 设计稿（`notification-center-design.html`，41 屏）完成全端风格统一，并支持 **浅色 / 深色 / 跟随系统** 双主题。形成设计规范 v1.0：7 级字体阶梯、页面左右 28rpx、卡片间距 24rpx、卡片内边距 28rpx、按钮高 88/72/60rpx、卡片圆角 28rpx，统一胶囊页签、搜索栏吸顶防穿模、深浅色语义令牌；新页面直接复用 `App.vue` 的 `.ds-*` 基础类。详见 [App README · UI 设计规范](polaris-app/README.md#ui-设计规范-v10)。

  | 消息中心（浅色） | 工作台（浅色） | 消息中心（深色） | 设置（深色） |
  |:---:|:---:|:---:|:---:|
  | ![消息中心](docs/screenshots/app/02-message-center.png) | ![工作台](docs/screenshots/app/04-workbench.png) | ![深色消息中心](docs/screenshots/app/13-message-center-dark.png) | ![深色设置](docs/screenshots/app/16-settings-dark.png) |

- **通知中心与推送直达**：「待办」升级为消息中心，五个页签「全部 / 待办 / 消息 / 审批 / 通知」，其中「通知」接入 EHR 公告（`GET /api/ehr/announcements`，后端无需改动），支持按分类分色图标、置顶、未读红点、按日期分组（今天/昨天/近几天/更早）、未读角标、全部已读与页面级下拉刷新；审批待办类推送在通知栏带「去审批 / 稍后处理」按钮，通过 `PendingIntent.getActivity` 在进程被杀死后仍可直达审批详情。通知设置支持分类开关与夜间免打扰；设置入口位于「我的 → 设置 → 消息通知设置」。

  | 系统通知栏快捷按钮 | 通知设置（免打扰与分类） | 通知详情 |
  |:---:|:---:|:---:|
  | ![通知栏](docs/screenshots/app/01-push-notification.png) | ![通知设置](docs/screenshots/app/03-notice-settings.png) | ![版本说明与文档](docs/screenshots/app/12-version-doc.png) |

- **转正 / 离职与考勤工资条移动化**：转正、离职申请在 App 端支持草稿保存、删除、驳回重提、撤回与转正资格校验（不满足条件显示拦截页），交接人下拉修复为按分页结果数组解析；考勤打卡放开至当前月之前任意月份（回溯 1970-01）且入职日期前不判缺卡，工资条年份同样放开回溯；表单页签自动关闭下拉刷新，避免误触发。

  | 业务发起申请 | 转正资格拦截 | 考勤记录 |
  |:---:|:---:|:---:|
  | ![发起申请](docs/screenshots/app/05-apply-workspace.png) | ![资格拦截](docs/screenshots/app/06-qualification.png) | ![考勤记录](docs/screenshots/app/07-attendance.png) |

- **App 版本分发与在线升级**：settings 新增「App 版本」管理页，支持 APK 二进制流式上传、SHA-256 校验、版本三态（草稿 / 已上线 / 已下线）、单一生效版本与一键上线 / 紧急回滚；App 开屏调 `/api/settings/app/version/latest?current=` 检测更新并展示 `/releases` 更新说明，强制更新时弹窗限高，下载改为纯浏览器打开签名链接安装（避免导出 `.bin` 与 FileProvider 安装失败）。详见 [后端 README · 5.4 Settings](polaris-server/README.md#54-settings配置审批与消息中心)。

  ![App 版本管理](docs/screenshots/147-settings-app-version.png)

- **审批转签与常用审批语**：settings 按「应用 + 业务类型」维度配置审批转签规则与常用审批意见（通过意见 / 驳回意见，按归属应用与排序生效），Web 配置中心提供联动页面，App 端同步提供转签配置、常用审批语与选择人员入口。

  | 审批转签配置 | 常用审批语 | App·转签配置 | App·常用审批语 |
  |:---:|:---:|:---:|:---:|
  | ![转签配置](docs/screenshots/148-settings-approval-delegates.png) | ![常用审批语](docs/screenshots/149-settings-approval-opinions.png) | ![App 转签配置](docs/screenshots/app/10-delegate-config.png) | ![App 常用审批语](docs/screenshots/app/11-opinion-config.png) |

- **uni-push 2.0 在线推送**：settings 落库通知后异步推送设备，采用透传消息并在 App 前台组装通知栏提醒，配合设备绑定/解绑（`/api/settings/push/bind` 与 `/api/settings/push/unbind`）与推送去重，解决 App 在线时通知栏不弹的问题；系统通知、审批待办与结果通知均已接入。

以下为前一批新增的能力（合同、财务、文件、服务台、资产、知识库）：

- **北极星驿·服务台**（service :9017 / 前端 `polaris-service-web` :5192 / 生产域名 `polaris-service.laimengchao.site`，见 [前端 README · 4.14 北极星驿·服务台](polaris-web/README.md#414-北极星驿服务台)）：面向全员的一站式 IT / 行政 / HR 服务受理平台。员工从服务目录自助提单，坐席在工单池接单处理，管理员维护事项字典与分派规则。分派规则按「事项编码 / 分类前缀 + 申请人部门名称」命中候选人，提交与审批通过后各触发一次自动派单，按「在手工单数升序 → 规则优先级降序 → 姓名升序」择一人并写入待办通知；工单全链路留痕（创建 / 提交 / 派单 / 处理 / 评价），支持发起待确认与回退、富文本图片、SLA 阈值、完结后满意度评价。服务事项由配置中心字典 `service.item` 驱动，改事项只改字典不动代码；FAQ 知识库区分常见 / 长尾问题并做分页，统一待办按真实分页与后端计数统计。所有统计卡片走服务端 SQL 聚合，数据范围按 EHR 组织 `org_code` 隔离。

- **合同概览与供应商黑名单**：合同概览用指标卡 + 近 6 个月趋势 + 最近合同 + 生效黑名单数呈现真实业务数据；黑名单支持永久或按日期拉黑、移入/移出审批、审批详情与撤回、执行中合同数提示。黑名单只拦截新合同/计划引用，执行中合同及其下游收款、付款、应收、应付均不受影响；按日期拉黑的到期后由任务中心每天自动归档为已移出，无需人工申请（详见 [合同中心](polaris-web/README.md#412-北极星契合同中心)）。
- **财务全年月度收支**：凭证管理新增 `GET /api/finance/vouchers/monthly?year=`，按年份一次 SQL 聚合 `POSTED` 凭证（AR 为收入、其它为支出），缺月补 0；概览年度切换独立于列表的近一月筛选（详见 [财务中心](polaris-web/README.md#411-北极星账财务中心)）。
- **查询性能与默认范围**：合同、财务列表默认近一个月创建范围并提供刷新；应收应付统计卡改 SQL 聚合、物料与伙伴筛选下推服务端、关键字 300ms 防抖、分页均为真实分页；索引迁移见 `polaris-server/deploy/sql/107-query-performance-indexes.sql`。
- **文件统计与 PDF 预览**：上传趋势取消 366 天限制、日期含完整年份、按日期倒序且截止今天；概览近 5 天统计；PDF 内嵌预览由 Nginx 片段统一放行并保留安全头（片段见 `polaris-server/deploy/nginx/polaris-file-view-frame.inc`）。
- **北极星仓·资产中心**：新增独立资产域（asset 服务 :9018 / 独立库 `polaris_asset` / 前端 `polaris-asset-web` :5193，生产域名 `polaris-asset.laimengchao.site`）。合同验收金额自动带出并按一物一卡转固；入库、领用归还、维修、调拨、盘点、折旧、报废处置与账实核对全链路闭环；领用/报废走审批中心回调，转固/折旧/核销凭证联动财务，账实核对按成本中心核对在账原值与财务固定资产科目。完整 E2E 报告与浏览器截图见 [资产中心 E2E 报告](docs/e2e-asset-2026-12-05/README.md)。
- **北极星卷·知识库**：新增独立知识域（wiki 服务 :9016 / 独立库 `polaris_wiki` / 前端 `polaris-wiki-web` :5191，生产域名 `polaris-wiki.laimengchao.site`）。知识分「公开知识」与「授权知识」两类，授权知识按账号组织数据范围（`org_code`）过滤，无范围返回空集；正文支持富文本（wangEditor 5）与 Markdown，模板正文带章节结构，支持专题专辑、收藏点赞、评论、版本历史与统计报表，附件走统一文件服务、审批复用审批中心同款详情。分类含月报 / 年报 / 绩效目标 / 会议纪要等，概览、分类分布与互动统计均走服务端 SQL 聚合。

## 使用指南

平台把跨应用的公共能力集中到少数几个应用里配置，下面按「先会用，再看实现」组织。六份手册都放在 `docs/`，可直接打开：

| 指南 | 什么时候看 |
|---|---|
| [审批模块使用指南](docs/APPROVAL-GUIDE.md) | 把单据接入审批：业务场景、业务点、审批人、审批页面、埋点分流、回调接入 |
| [消息配置使用指南](docs/MESSAGE-CONFIG-GUIDE.md) | 改模板/渠道/开关，或新增一类通知事件 |
| [埋点配置使用指南](docs/EMBED-POINT-GUIDE.md) | 改业务开关 / 阈值 / 审批金额线 / 提醒收件人，或新增一个埋点 |
| [接口平台使用指南](docs/OPENAPI-GUIDE.md) | 第三方对接换票、接口授权、签名、限流、排障 |
| [文件与附件使用指南](docs/FILE-GUIDE.md) | 配存储策略、上传下载、业务接入 `file_id`、水印、签名 |
| [审计中心使用指南](docs/AUDIT-GUIDE.md) | 查事件、导出合规、全局设置、开发侧埋点 |

### 重点：settings 的消息配置怎么用

**入口**：北极星典 → 左侧菜单「消息配置」（`/notices`）。查看需 `notice:view`，增删改需 `notice:manage`。它不是「给谁发消息」的配置，而是**按事件编码管理「发什么、走哪条渠道、是否启用」的规则表**：接收人由触发业务传入。

```text
业务动作（审批通过 / 会议邀请 / 面试安排 / 调度报警 …）
  → 按事件编码调 NoticeApi.send(code, accountId, vars)
  → settings 查 cfg_notice_rule（就是本页维护的规则）
  → 停用或不存在则跳过；否则渲染 {变量} 并落 notice_message
  → Web 待办(channel=1) / Web 消息(channel=2) / 邮件(email=1，可叠加)
  → 用户在北极星钥右上角铃铛查看
```

**最常用操作（三分钟上手）**：

1. 搜索事件编码（如 `approval.approved`）或点左侧「业务模块 → 应用 → 模块」树定位。
2. 改文案：点「编辑」，改标题模板 / 内容模板；变量写 `{key}`，例如 `审批已通过：{bizName}`、`你发起的「{title}」已审批通过。`
3. 改渠道：直接点行内「Web 待办 / Web 消息 / 邮件」开关；**待办与消息二选一互斥**，邮件可叠加。
4. 临时停发：关「启用」开关，不要删内置规则（内置规则禁删，只能停用）；保存后立即生效，无需重启。
5. 新增一类通知：点「新增配置」→ 填事件编码（小写字母开头，如 `oa.leave.apply`，保存后不可改）+ 描述 + 模板 + 渠道。**新增规则后还必须有业务代码按这个编码调用发送接口，否则不会有任何消息。**

**三个必须知道的边界**：

- 模板变量由调用方传入，未传的渲染为空；页面提示的常用变量是 `{bizName} {title} {bizNo} {applicantName} {opinion}`，各业务还有自己的变量（如 `{candidateName}`、`{roomName}`、`{jobName}`）。
- 已接入的编码包括 `approval.task/approved/rejected/urge/sla`、`ehr.*` 各类提醒、`meeting.booking.invite`、`job.alarm`；其中部分写死了渠道，页面改 `channel` 不生效，但改模板和邮件开关仍然生效。合同、财务、公告的审批通知走 `approval.*`。
- 消息配置层**没有**频率限制、免打扰时段或用户订阅开关；去重由各业务自己做（如 `approval.sla` 按天去重）。

完整字段说明、事件编码清单、接收人来源、用户端接口、开发侧 Feign 接入与避坑清单见 [**消息配置使用指南**](docs/MESSAGE-CONFIG-GUIDE.md)。

### 重点：埋点怎么用

**入口**：北极星典 → 左侧菜单「埋点配置」（`/embed-points`）。查看需 `embed:view`，编辑需 `embed:manage`。它不是用户行为日志，而是**业务代码预留的 key → JSON 值旋钮**：开关、阈值、审批金额线、提醒收件人、城市假期政策等都在这里改。

```text
管理员在埋点配置改 value（合法 JSON）
  → 写 settings.cfg_embed_point + 一条历史快照
  → 财务 / 合同经 EmbedPointApi 直读：即时生效
  → EHR / 论坛 / 会议室经 SettingsClient：本地缓存 60 秒后生效
  → 读不到 / JSON 非法 / 配置中心故障：业务走内置默认值，不报错
```

**最常用操作（三分钟上手）**：

1. 搜索 key（如 `finance.expense.approval-amount`）或点左侧「业务模块 → 应用 → 模块」树定位。
2. 点「编辑」→ 用该 key 专属的结构化表单改值（数字 / 开关 / 部门人员 / 提醒天数 / 城市表格等）→ 保存。
3. 点「历史记录」可查看每次保存后的旧值；要回滚就把控件改回旧值再保存，不会一键回滚。
4. 页面**没有新增和删除**：新增埋点属于开发工作（种子 SQL + 业务代码 + 前端编辑器登记），见指南第九节。
5. 值必须是合法 JSON：布尔 `true`、数字 `5000`、字符串 `"REMIND"`、对象 `{"maxLevel":20}`；裸值埋点与对象埋点不要混写。

**三个必须知道的边界**：

- 金额埋点（`contract.purchase/payment/receipt.approval-amount`、`finance.expense/ar-ap.approval-amount`）**只决定 default / senior 模板，金额严格大于阈值才走高级档；所有单据仍必须进审批中心**。
- 改完不需要重启；60 秒缓存链路没有强制刷新入口，财务 / 合同则即时生效。生产 `sql.init.mode=never`，改 `data.sql` 不会覆盖生产已有值。
- 安全 / 资金相关默认值按 fail-closed 设计：合同超预算默认拦截、付款前验收默认必须、凭证期间校验默认开启。

完整 key 清单、编辑器对照、审批分流、历史回滚、开发侧接入与新增埋点步骤见 [**埋点配置使用指南**](docs/EMBED-POINT-GUIDE.md)。

## 约定

- 后端各服务按业务分库；Gateway(9080) 是统一入口。
- 生产 `sql.init.mode=never`，密钥只用环境变量或 `ENC(...)` 注入，绝不入库。
- **项目规约**：前后端规范与红线由 IDE 从工作区根 `.workbuddy/` 自动加载（`rules/` 与 `skills/` 按 backend / frontend 分开），无需手动查阅；新增功能另按前后端 README 的「开发规范」执行。
- 迭代文档放仓库外，不纳入 Git。
