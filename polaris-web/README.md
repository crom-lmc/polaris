# Polaris Web（前端）

Polaris 一体化企业平台前端，包含北极星钥·认证中心、北极星宿·人事中心、北极星典·配置中心、北极星源·内容管理、北极星门·员工门户、北极星轨·调度中心、北极星空·员工社区、北极星核·社区管理、北极星桥·接口中心、北极星云·存储中心、北极星眼·审计平台、北极星会·会议管理、北极星账·财务中心、北极星契·合同平台、北极星卷·知识库、北极星驿·服务台和北极星仓·资产中心共 17 个独立业务应用。各应用独立开发、独立构建、独立部署，通过统一 SSO 登录，并经 Gateway 访问后端。

技术栈：Vue 3 + TypeScript + Vite 5 + Pinia 2 + Ant Design Vue 4 + axios + vue-router。

> 本仓库是前后端一体化仓库：`polaris/` 下包含 `polaris-server/`（后端，见 [后端 README](../polaris-server/README.md)）与 `polaris-web/`（前端，本文）。只需 clone 一次即可拿到全部代码。

## 在线体验

生产环境访问地址（统一 SSO 登录，单点互通）：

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

**演示账号**：`yanshi` / `yanshi`（全部菜单可查看；写操作由网关拦截，提示「演示账户不能进行操作」）。

> 演示账号默认禁止登录，需管理员在「配置中心 → 安全配置」打开「演示模式」开关后方可登录（安全配置的 `demoMode` 字段，经 settings-client 提供给 sso-account 做登录前置校验）。演示账号访问安全配置页时，默认密码字段脱敏显示。

---

## 一、从 clone 到启动：本地部署

### 1.1 准备环境

```bash
node -v   # 推荐 Node.js 20 LTS
npm -v
```

同时需要后端已就绪：至少启动 Gateway(9080)、Auth(9001)、Account(9002)、MySQL、Redis；按使用范围再启动 Settings(9007)、EHR(9006)、CMS(9004)、Portal(9005)、Job(9008)、Forum(9009)、OpenAPI(9010)、File(9011)、Audit(9012)、Meeting(9013)、Asset(9018)。详见 [后端 README](../polaris-server/README.md)。

### 1.2 获取代码

```bash
# 一体化仓库：前后端一次 clone
git clone https://github.com/crom-lmc/polaris.git
cd polaris/polaris-web
```

### 1.3 启动应用

每个应用一个终端：

```bash
cd polaris-sso-web
npm ci            # 首次拉取或 CI 用；更新依赖用 npm install
npm run dev       # http://localhost:5173
```

其他应用同理：

```bash
cd polaris-ehr-web        # http://localhost:5179
cd polaris-settings-web   # http://localhost:5180
cd polaris-cms-web        # http://localhost:5177
cd polaris-portal-web     # http://localhost:5178
cd polaris-job-web        # http://localhost:5181
cd polaris-forum-web      # http://localhost:5182
cd polaris-forum-admin-web # http://localhost:5183，访问需带 /admin/
cd polaris-openapi-web    # http://localhost:5184
cd polaris-file-web       # http://localhost:5185
cd polaris-audit-web      # http://localhost:5186
cd polaris-meeting-web    # http://localhost:5187
```

普通应用的 Vite 开发服务器把 `/api`、`/actuator` 代理到 `VITE_SSO_TARGET`（默认 `http://127.0.0.1:9080`）。未登录时会跳转账号中心，登录后通过一次性 ticket 返回。

> 论坛两个前端和开放平台前端需注入对应应用密钥，否则单点换票会报「未配置应用密钥」：论坛 `FORUM_APP_SECRET` / `FORUM_ADMIN_APP_SECRET`，开放平台 `SSO_OPENAPI_APP_SECRET`。这些值必须与账号中心应用登记一致，且只在服务端/后端环境变量配置，不要写进前端产物。

---

## 二、从 clone 到上线：生产部署

生产环境约定：前端源码在 `/opt/polaris/src/polaris/polaris-web/`，构建产物发布到 `/opt/polaris/www/<站点>/`，Nginx 负责域名与 HTTPS。

### 2.1 首次上线准备

```bash
sudo mkdir -p /opt/polaris/src && sudo chown -R $USER /opt/polaris
git clone https://github.com/crom-lmc/polaris.git /opt/polaris/src/polaris
cd /opt/polaris/src/polaris/polaris-web
```

1. 安装 Node.js 20 LTS。
2. 在账号中心为每个应用登记 `base_url`（正式 HTTPS origin），并配置对应 appSecret（后端环境变量）。
3. 准备 Nginx 站点模板与证书，开启 HTTPS。

### 2.2 构建与发布单个应用

以北极星桥·接口中心为例：

```bash
cd /opt/polaris/src/polaris/polaris-web/polaris-openapi-web
npm ci
npm run build                       # 内含 vue-tsc --noEmit && vite build
sudo mkdir -p /opt/polaris/www/openapi
sudo cp -r dist/. /opt/polaris/www/openapi/
```

其余应用同理，站点目录建议：`sso`、`ehr`、`settings`、`cms`、`portal`、`job`、`forum`、`admin`、`openapi`、`file`、`audit`、`meeting`、`finance`、`contract`、`wiki`、`service`、`asset`。所有前端静态只发布到 **209（10.2.4.8）** 的 `/opt/polaris/www/<站点>/`，blog 前端由 106 的 blog 服务自己提供。构建产物用新 dist 覆盖旧 dist 前，建议先备份：

```bash
sudo cp -a /opt/polaris/www/openapi /tmp/openapi-dist-bak-$(date +%Y%m%d_%H%M%S)
```

### 2.3 批量构建（PowerShell）

```powershell
$apps = @(
  "polaris-sso-web", "polaris-cms-web", "polaris-portal-web", "polaris-ehr-web",
  "polaris-settings-web", "polaris-job-web", "polaris-forum-web",
  "polaris-forum-admin-web", "polaris-openapi-web", "polaris-file-web",
  "polaris-audit-web", "polaris-meeting-web", "polaris-finance-web", "polaris-contract-web"
)
foreach ($app in $apps) { Push-Location $app; npm ci; npm run build; Pop-Location }
```

> 仓库内 `../polaris-server/scripts/server-deploy.sh` 提供一键构建发布，但脚本里的源码路径仍是旧的 `/opt/polaris/src/{polaris-server,polaris-web}` 双目录布局。使用一体化仓库时，请先把脚本中的 `SRC/polaris-server`、`SRC/polaris-web` 改为 `SRC/polaris/polaris-server`、`SRC/polaris/polaris-web`。

### 2.4 Nginx 配置要点

使用 vue-router history 模式时必须有 history fallback，否则刷新子路由 404：

```nginx
server {
    listen 443 ssl;
    server_name openapi.example.com;
    root /opt/polaris/www/openapi;
    index index.html;

    ssl_certificate     /path/to/cert.pem;
    ssl_certificate_key /path/to/key.pem;

    location / { try_files $uri $uri/ /index.html; }

    location /api/ {
        proxy_pass http://127.0.0.1:9080;   # 只转发到 Gateway
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

### 2.5 发版验证清单

- `nginx -t && nginx -s reload` 通过；首页与静态资源 HTTP 200。
- 直接打开子路由、刷新页面不 404。
- SSO 跳转、ticket 换取、退出登录正常。
- 按钮权限与数据范围与账号授权一致。
- 文件上传下载、深浅色主题跨应用一致。
- 开放平台：概览/日志方向文案（出站=数据流向平台外，入站=数据流向平台内）、调用方向箭头、第三方换票与接口调用正常。

生产必须全站 HTTPS，避免 Mixed Content；前端产物与环境变量不得包含任何服务端密钥。

---

## 三、应用与端口总览

| 应用目录 | 入口 | 开发端口 | 主要使用者 |
|---|---|---:|---|
| `polaris-sso-web` | 北极星钥·认证中心 | 5173 | 全员、管理员 |
| `polaris-cms-web` | 北极星源·内容管理 | 5177 | 内容运营 |
| `polaris-portal-web` | 北极星门·员工门户 | 5178 | 员工、访客 |
| `polaris-ehr-web` | 北极星宿·人事中心 | 5179 | 全员、HR、负责人 |
| `polaris-settings-web` | 北极星典·配置中心 | 5180 | 管理员、审批人 |
| `polaris-job-web` | 北极星轨·调度中心 | 5181 | 运维 |
| `polaris-forum-web` | 北极星空·员工社区 | 5182 | 全员 |
| `polaris-forum-admin-web` | 北极星核·社区管理 | 5183 | 论坛运营（base `/admin/`） |
| `polaris-openapi-web` | 北极星桥·接口中心 | 5184 | 开放平台管理员 |
| `polaris-meeting-web` | 北极星会·会议管理 | 5187 | 全员、行政/管理员 |
| `polaris-finance-web` | 北极星账·财务中心 | 5188 | 财务、管理员、审批人 |
| `polaris-contract-web` | 北极星契·合同平台 | 5189 | 采购、销售、合同管理员 |
| `polaris-wiki-web` | 北极星卷·知识库 | 5191 | 全员（公开知识）、授权范围内的员工 |
| `polaris-service-web` | 北极星驿·服务台 | 5192 | 全员（提单/查单）、服务台坐席、管理员 |
| `polaris-asset-web` | 北极星仓·资产中心 | 5193 | 资产管理员、财务、审批人 |

---

## 四、功能模块

各应用界面预览（生产实测，白天模式，每个菜单一张）。共 **149 张**截图，覆盖 17 个前端应用的主要模块与菜单，以及最近新增的 App 版本管理、审批转签配置、常用审批语页面，完整原图见 [docs/screenshots/](../docs/screenshots/)。截图为阶段性基线，合同概览、供应商黑名单等部分页面以功能清单为准，截图后续补齐；资产中心完整流程与截图说明见 [资产中心 E2E 报告](../docs/e2e-asset-2026-12-05/README.md)。移动端 App（浅色/深色双主题）16 张代表屏见 [docs/screenshots/app/](../docs/screenshots/app/) 与 [App README](../polaris-app/README.md)。

**最近新增页面预览（配置中心）**

| App 版本管理（三态与上线） | 审批转签配置 | 常用审批语 |
|:---:|:---:|:---:|
| ![App 版本管理](../docs/screenshots/147-settings-app-version.png) | ![审批转签配置](../docs/screenshots/148-settings-approval-delegates.png) | ![常用审批语](../docs/screenshots/149-settings-approval-opinions.png) |

| 统一登录 | 北极星钥-工作台 | 北极星宿-组织树 |
|:---:|:---:|:---:|
| ![统一登录](../docs/screenshots/01-login.png) | ![账号中心](../docs/screenshots/02-sso-dashboard.png) | ![组织树](../docs/screenshots/17-ehr-orgs.png) |

| 北极星源-文章 | 北极星空·员工社区 | 北极星门·员工门户 |
|:---:|:---:|:---:|
| ![文章列表](../docs/screenshots/18-cms-articles.png) | ![论坛首页](../docs/screenshots/20-forum-home.png) | ![门户首页](../docs/screenshots/22-portal-home.png) |

| 北极星典-业务点配置 | 北极星核-抽奖配置 | 北极星宿-考勤管理 |
|:---:|:---:|:---:|
| ![业务点配置](../docs/screenshots/51-settings-bizpoints.png) | ![抽奖配置](../docs/screenshots/70-forumadmin-lottery.png) | ![考勤管理](../docs/screenshots/41-ehr-attendance.png) |

| 北极星云-概览 | 北极星眼-审计事件 | 北极星会-会议室概览 |
|:---:|:---:|:---:|
| ![文件服务](../docs/screenshots/81-file-overview.png) | ![审计事件](../docs/screenshots/88-audit-events.png) | ![北极星会概览](../docs/screenshots/93-meeting-overview.png) |

| 北极星会-位置维护 | 北极星会-会议室预定 | 北极星会-我的预定 |
|:---:|:---:|:---:|
| ![位置维护](../docs/screenshots/94-meeting-locations.png) | ![会议室预定](../docs/screenshots/96-meeting-booking.png) | ![我的预定](../docs/screenshots/97-meeting-mybookings.png) |

| 北极星账-财务概览 | 北极星账-应收应付 | 北极星契-采购合同 |
|:---:|:---:|:---:|
| ![财务概览](../docs/screenshots/98-finance-overview.png) | ![应收应付](../docs/screenshots/102-finance-ar-ap.png) | ![采购合同](../docs/screenshots/107-contract-purchase.png) |

| 北极星契-销售合同 | 北极星契-付款计划 | 北极星契-收款计划 |
|:---:|:---:|:---:|
| ![销售合同](../docs/screenshots/108-contract-sales.png) | ![付款计划](../docs/screenshots/109-contract-payment-plan.png) | ![收款计划](../docs/screenshots/110-contract-receipt-plan.png) |

| 北极星驿-工作台 | 北极星驿-服务目录 | 北极星驿-工单池 |
|:---:|:---:|:---:|
| ![工作台](../docs/screenshots/121-service-dashboard.png) | ![服务目录](../docs/screenshots/122-service-catalog.png) | ![工单池](../docs/screenshots/124-service-pool.png) |

| 北极星仓-资产概览 | 北极星仓-资产卡片 | 北极星仓-账实核对 |
|:---:|:---:|:---:|
| ![资产概览](../docs/screenshots/130-asset-dashboard.png) | ![资产卡片](../docs/screenshots/131-asset-cards.png) | ![账实核对](../docs/screenshots/137-asset-reconcile.png) |

**完整截图索引（点击展开各应用）**

<details>
<summary>① 北极星钥·认证中心 sso-web（13 张）</summary>

| 登录 | 工作台 | 我的应用 | 审批中心 |
|:---:|:---:|:---:|:---:|
| ![登录](../docs/screenshots/01-login.png) | ![工作台](../docs/screenshots/02-sso-dashboard.png) | ![我的应用](../docs/screenshots/23-sso-myapps.png) | ![审批中心](../docs/screenshots/24-sso-approvals.png) |

| 待办提醒 | 通知中心 | 账户管理 | 角色管理 |
|:---:|:---:|:---:|:---:|
| ![待办提醒](../docs/screenshots/25-sso-messages.png) | ![通知中心](../docs/screenshots/26-sso-notices.png) | ![账户管理](../docs/screenshots/03-sso-account.png) | ![角色管理](../docs/screenshots/27-sso-roles.png) |

| 权限管理 | 应用管理 | 登录日志 | 个人信息 |
|:---:|:---:|:---:|:---:|
| ![权限管理](../docs/screenshots/28-sso-permissions.png) | ![应用管理](../docs/screenshots/29-sso-apps.png) | ![登录日志](../docs/screenshots/30-sso-logs.png) | ![个人信息](../docs/screenshots/31-sso-profile.png) |

| 修改密码 |
|:---:|
| ![修改密码](../docs/screenshots/32-sso-password.png) |

</details>

<details>
<summary>② 北极星宿·人事中心 ehr-web（12 张）</summary>

| 概览 | 组织架构 | 人员管理 | 请假管理 |
|:---:|:---:|:---:|:---:|
| ![概览](../docs/screenshots/04-ehr-dashboard.png) | ![组织架构](../docs/screenshots/17-ehr-orgs.png) | ![人员管理](../docs/screenshots/16-ehr-employees.png) | ![请假管理](../docs/screenshots/33-ehr-leaves.png) |

| 离职申请 | 转正申请 | 审批中心 | 招聘管理 |
|:---:|:---:|:---:|:---:|
| ![离职申请](../docs/screenshots/34-ehr-resign.png) | ![转正申请](../docs/screenshots/35-ehr-regularize.png) | ![审批中心](../docs/screenshots/36-ehr-approvals.png) | ![招聘管理](../docs/screenshots/37-ehr-recruit.png) |

| 通知管理 | 审计日志 | 人力台账 | 考勤管理 |
|:---:|:---:|:---:|:---:|
| ![通知管理](../docs/screenshots/38-ehr-announcements.png) | ![审计日志](../docs/screenshots/39-ehr-auditlogs.png) | ![人力台账](../docs/screenshots/40-ehr-ledgers.png) | ![考勤管理](../docs/screenshots/41-ehr-attendance.png) |

</details>

<details>
<summary>③ 北极星源·内容管理 cms-web（8 张）</summary>

| 概览 | 内容管理 | 分类管理 | 标签管理 |
|:---:|:---:|:---:|:---:|
| ![概览](../docs/screenshots/05-cms-dashboard.png) | ![内容管理](../docs/screenshots/18-cms-articles.png) | ![分类管理](../docs/screenshots/42-cms-categories.png) | ![标签管理](../docs/screenshots/43-cms-tags.png) |

| 媒体库 | Banner 管理 | 友情链接 | 门户设置 |
|:---:|:---:|:---:|:---:|
| ![媒体库](../docs/screenshots/44-cms-media.png) | ![Banner 管理](../docs/screenshots/45-cms-banners.png) | ![友情链接](../docs/screenshots/46-cms-links.png) | ![门户设置](../docs/screenshots/47-cms-portal.png) |

</details>

<details>
<summary>④ 北极星典·配置中心 settings-web（13 张）</summary>

| 概览 | 字典配置 | 主数据 | 审批模板 |
|:---:|:---:|:---:|:---:|
| ![概览](../docs/screenshots/06-settings-dashboard.png) | ![字典配置](../docs/screenshots/19-settings-dicts.png) | ![主数据](../docs/screenshots/48-settings-bizdata.png) | ![审批模板](../docs/screenshots/49-settings-approvaltemplates.png) |

| 业务场景 | 业务点配置 | 安全配置 | 消息配置 |
|:---:|:---:|:---:|:---:|
| ![业务场景](../docs/screenshots/50-settings-scenes.png) | ![业务点配置](../docs/screenshots/51-settings-bizpoints.png) | ![安全配置](../docs/screenshots/52-settings-security.png) | ![消息配置](../docs/screenshots/53-settings-notices.png) |

| 埋点配置 | 单号配置 | App 版本管理 | 审批转签配置 |
|:---:|:---:|:---:|:---:|
| ![埋点配置](../docs/screenshots/54-settings-embedpoints.png) | ![单号配置](../docs/screenshots/55-settings-coderules.png) | ![App 版本管理](../docs/screenshots/147-settings-app-version.png) | ![审批转签配置](../docs/screenshots/148-settings-approval-delegates.png) |

| 常用审批语 |
|:---:|
| ![常用审批语](../docs/screenshots/149-settings-approval-opinions.png) |

</details>

<details>
<summary>⑤ 北极星轨·调度中心 job-web（4 张）</summary>

| 任务管理 | 调度日志 | 执行器 | 报警配置 |
|:---:|:---:|:---:|:---:|
| ![任务管理](../docs/screenshots/07-job-dashboard.png) | ![调度日志](../docs/screenshots/56-job-logs.png) | ![执行器](../docs/screenshots/57-job-executors.png) | ![报警配置](../docs/screenshots/58-job-alarms.png) |

</details>

<details>
<summary>⑥ 北极星桥·接口中心 openapi-web（8 张）</summary>

| 概览 | API 管理 | 对接应用 | 应用授权 |
|:---:|:---:|:---:|:---:|
| ![概览](../docs/screenshots/08-openapi-dashboard.png) | ![API 管理](../docs/screenshots/09-openapi-endpoints.png) | ![对接应用](../docs/screenshots/10-openapi-apps.png) | ![应用授权](../docs/screenshots/11-openapi-authz.png) |

| 出站渠道 | 调用日志 | 统计报表 | 平台设置 |
|:---:|:---:|:---:|:---:|
| ![出站渠道](../docs/screenshots/12-openapi-channels.png) | ![调用日志](../docs/screenshots/13-openapi-logs.png) | ![统计报表](../docs/screenshots/14-openapi-stats.png) | ![平台设置](../docs/screenshots/15-openapi-settings.png) |

</details>

<details>
<summary>⑦ 北极星核·社区管理 forum-admin-web（12 张）</summary>

| 概览 | 内容管理 | 评论管理 | 举报管理 |
|:---:|:---:|:---:|:---:|
| ![概览](../docs/screenshots/59-forumadmin-overview.png) | ![内容管理](../docs/screenshots/60-forumadmin-threads.png) | ![评论管理](../docs/screenshots/61-forumadmin-comments.png) | ![举报管理](../docs/screenshots/62-forumadmin-reports.png) |

| 板块与标签 | 站点管理 | 敏感词管理 | 礼品发放 |
|:---:|:---:|:---:|:---:|
| ![板块与标签](../docs/screenshots/63-forumadmin-taxonomy.png) | ![站点管理](../docs/screenshots/64-forumadmin-site.png) | ![敏感词管理](../docs/screenshots/65-forumadmin-sensitive.png) | ![礼品发放](../docs/screenshots/66-forumadmin-exchanges.png) |

| 礼品管理 | 勋章管理 | 等级晋升 | 抽奖配置 |
|:---:|:---:|:---:|:---:|
| ![礼品管理](../docs/screenshots/67-forumadmin-gifts.png) | ![勋章管理](../docs/screenshots/68-forumadmin-badges.png) | ![等级晋升](../docs/screenshots/69-forumadmin-levels.png) | ![抽奖配置](../docs/screenshots/70-forumadmin-lottery.png) |

</details>

<details>
<summary>⑧ 北极星空·员工社区 forum-web（10 张）</summary>

| 首页 | 抽奖 | 积分中心 | 等级 |
|:---:|:---:|:---:|:---:|
| ![首页](../docs/screenshots/20-forum-home.png) | ![抽奖](../docs/screenshots/21-forum-lottery.png) | ![积分中心](../docs/screenshots/71-forum-points.png) | ![等级](../docs/screenshots/72-forum-levels.png) |

| 兑换礼品 | 勋章 | 关于 | 消息通知 |
|:---:|:---:|:---:|:---:|
| ![兑换礼品](../docs/screenshots/73-forum-gifts.png) | ![勋章](../docs/screenshots/74-forum-badges.png) | ![关于](../docs/screenshots/75-forum-about.png) | ![消息通知](../docs/screenshots/76-forum-notifications.png) |

| 我的收藏 | 个人中心 |
|:---:|:---:|
| ![我的收藏](../docs/screenshots/77-forum-favorites.png) | ![个人中心](../docs/screenshots/78-forum-profile.png) |

</details>

<details>
<summary>⑨ 北极星门·员工门户 portal-web（3 张）</summary>

| 首页 | 内容列表 | 加入我们 |
|:---:|:---:|:---:|
| ![首页](../docs/screenshots/22-portal-home.png) | ![内容列表](../docs/screenshots/79-portal-list.png) | ![加入我们](../docs/screenshots/80-portal-careers.png) |

</details>

<details>
<summary>⑩ 北极星云·存储中心 file-web（6 张，按菜单）</summary>

| 概览 | 文件管理 | 回收站 |
|:---:|:---:|:---:|
| ![概览](../docs/screenshots/81-file-overview.png) | ![文件管理](../docs/screenshots/82-file-files.png) | ![回收站](../docs/screenshots/83-file-recycle.png) |

| 分享管理 | 存储策略 | 附件设置 |
|:---:|:---:|:---:|
| ![分享管理](../docs/screenshots/84-file-shares.png) | ![存储策略](../docs/screenshots/85-file-policies.png) | ![附件设置](../docs/screenshots/86-file-attachment-settings.png) |

</details>

<details>
<summary>⑪ 北极星眼·审计平台 audit-web（6 张，按菜单）</summary>

| 概览 | 审计事件 | 登录审计 |
|:---:|:---:|:---:|
| ![概览](../docs/screenshots/87-audit-overview.png) | ![审计事件](../docs/screenshots/88-audit-events.png) | ![登录审计](../docs/screenshots/89-audit-login.png) |

| 系统日志 | 日志文件 | 全局设置 |
|:---:|:---:|:---:|
| ![系统日志](../docs/screenshots/90-audit-system-logs.png) | ![日志文件](../docs/screenshots/91-audit-log-files.png) | ![全局设置](../docs/screenshots/92-audit-settings.png) |

</details>

<details>
<summary>⑫ 北极星会 meeting-web（5 张，按菜单）</summary>

| 概览 | 位置维护 | 会议室维护 |
|:---:|:---:|:---:|
| ![会议室概览](../docs/screenshots/93-meeting-overview.png) | ![位置维护](../docs/screenshots/94-meeting-locations.png) | ![会议室维护](../docs/screenshots/95-meeting-rooms.png) |

| 会议室预定 | 我的预定 |
|:---:|:---:|
| ![会议室预定](../docs/screenshots/96-meeting-booking.png) | ![我的预定](../docs/screenshots/97-meeting-mybookings.png) |

</details>

<details>
<summary>⑬ 北极星账·财务中心 finance-web（8 张，按菜单）</summary>

| 财务概览 | 凭证管理 | 费用报销 | 预算管理 |
|:---:|:---:|:---:|:---:|
| ![财务概览](../docs/screenshots/98-finance-overview.png) | ![凭证管理](../docs/screenshots/99-finance-voucher.png) | ![费用报销](../docs/screenshots/100-finance-expense.png) | ![预算管理](../docs/screenshots/101-finance-budget.png) |

| 应收应付 | 财务报表 | 会计科目 | 预算科目 |
|:---:|:---:|:---:|:---:|
| ![应收应付](../docs/screenshots/102-finance-ar-ap.png) | ![财务报表](../docs/screenshots/103-finance-report.png) | ![会计科目](../docs/screenshots/104-finance-account-subject.png) | ![预算科目](../docs/screenshots/105-finance-budget-subject.png) |

</details>

<details>
<summary>⑭ 北极星契·合同平台 contract-web（8 张基线截图，按菜单；新增概览与黑名单暂无截图）</summary>

| 采购计划 | 采购合同 | 销售合同 | 付款计划 |
|:---:|:---:|:---:|:---:|
| ![采购计划](../docs/screenshots/106-contract-purchase-plan.png) | ![采购合同](../docs/screenshots/107-contract-purchase.png) | ![销售合同](../docs/screenshots/108-contract-sales.png) | ![付款计划](../docs/screenshots/109-contract-payment-plan.png) |

| 收款计划 | 往来单位 | 物料维护 | 项目维护 |
|:---:|:---:|:---:|:---:|
| ![收款计划](../docs/screenshots/110-contract-receipt-plan.png) | ![往来单位](../docs/screenshots/111-contract-partner.png) | ![物料维护](../docs/screenshots/112-contract-material.png) | ![项目维护](../docs/screenshots/113-contract-project.png) |

</details>

<details>
<summary>⑮ 北极星卷·知识库 wiki-web（7 张，按菜单）</summary>

| 知识工作台 | 知识浏览 | 知识管理 | 知识模板 |
|:---:|:---:|:---:|:---:|
| ![知识工作台](../docs/screenshots/114-wiki-overview.png) | ![知识浏览](../docs/screenshots/115-wiki-browse.png) | ![知识管理](../docs/screenshots/116-wiki-articles.png) | ![知识模板](../docs/screenshots/117-wiki-templates.png) |

| 专题专辑 | 我的收藏 | 统计报表 |
|:---:|:---:|:---:|
| ![专题专辑](../docs/screenshots/118-wiki-topics.png) | ![我的收藏](../docs/screenshots/119-wiki-favorites.png) | ![统计报表](../docs/screenshots/120-wiki-stats.png) |

</details>

<details>
<summary>⑯ 北极星驿·服务台 service-web（9 张，按菜单）</summary>

| 工作台 | 服务目录 | 我的工单 | 工单池 |
|:---:|:---:|:---:|:---:|
| ![工作台](../docs/screenshots/121-service-dashboard.png) | ![服务目录](../docs/screenshots/122-service-catalog.png) | ![我的工单](../docs/screenshots/123-service-tickets.png) | ![工单池](../docs/screenshots/124-service-pool.png) |

| 基础统计 | 分派规则 | 满意度评价 | FAQ 知识 |
|:---:|:---:|:---:|:---:|
| ![基础统计](../docs/screenshots/125-service-stats.png) | ![分派规则](../docs/screenshots/126-service-rules.png) | ![满意度评价](../docs/screenshots/127-service-satisfaction.png) | ![FAQ 知识](../docs/screenshots/128-service-faqs.png) |

| 统一待办 |
|:---:|
| ![统一待办](../docs/screenshots/129-service-todos.png) |

</details>

<details>
<summary>⑰ 北极星仓·资产中心 asset-web（17 张，按菜单）</summary>

| 资产概览 | 资产卡片 | 入库管理 | 领用归还 |
|:---:|:---:|:---:|:---:|
| ![资产概览](../docs/screenshots/130-asset-dashboard.png) | ![资产卡片](../docs/screenshots/131-asset-cards.png) | ![入库管理](../docs/screenshots/132-asset-inbound.png) | ![领用归还](../docs/screenshots/133-asset-use.png) |

| 维修管理 | 折旧管理 | 报废处置 | 账实核对 |
|:---:|:---:|:---:|:---:|
| ![维修管理](../docs/screenshots/134-asset-repair.png) | ![折旧管理](../docs/screenshots/135-asset-depreciation.png) | ![报废处置](../docs/screenshots/136-asset-dispose.png) | ![账实核对](../docs/screenshots/137-asset-reconcile.png) |

| 审批记录 | 新建入库单 | 验收单选择 | 领用单字段 |
|:---:|:---:|:---:|:---:|
| ![审批记录](../docs/screenshots/138-asset-approval-center.png) | ![新建入库单](../docs/screenshots/139-asset-inbound-drawer.png) | ![验收单选择](../docs/screenshots/140-asset-acceptance-picker.png) | ![领用单字段](../docs/screenshots/141-asset-use-fields.png) |

| 新建领用单 | 保管人姓名 | 申请人姓名 | 用途下拉 |
|:---:|:---:|:---:|:---:|
| ![新建领用单](../docs/screenshots/142-asset-use-create.png) | ![保管人姓名](../docs/screenshots/143-asset-custodian-name.png) | ![申请人姓名](../docs/screenshots/144-asset-use-applicant-name.png) | ![用途下拉](../docs/screenshots/145-asset-purpose-dropdown.png) |

| 其他用途补充说明 |
|:---:|
| ![其他用途补充说明](../docs/screenshots/146-asset-purpose-other.png) |

</details>

### 4.1 北极星钥·认证中心

面向全员与管理员。登录页 `LoginView`、授权页 `AuthorizeView`；登录后的管理后台 `/admin/`（由 `AdminLayout` 承载）包含：

- **工作台与个人信息**：`DashboardView` 概览、`ProfileView` 个人资料、`PasswordView` 修改密码。
- **主数据与权限**：`AccountListView` 账号、`RoleListView` 角色、`PermissionListView` 权限码、`ApplicationListView` 应用登记与授权、`MyApplicationsView` 我的应用。
- **审批与通知**：`ApprovalListView` 审批、`NoticeCenterView` 公告、`NotificationCenterView` 通知。
- **审计**：`LoginLogView` 登录日志。

前端只按权限码控制入口与按钮，数据范围由服务端执行。

### 4.2 北极星宿·人事中心

15 个页面，覆盖员工全生命周期：

- **首页与组织**：`DashboardView` 指标看板、`OrgView` 组织树、`EmployeeView` 人员管理与档案抽屉。
- **假勤**：`AttendanceView` 考勤、`LeaveView` 请假、`AnnouncementView` 公告。
- **员工自助**：`MyRegularizeView` 我的转正、`MyResignView` 我的离职、`CallbackView` 审批回调落地页。转正 / 离职申请支持**草稿保存、删除、驳回重提、撤回与转正资格校验**（仅试用期员工可发起，复职后档案重置为试用期可再次提交）；离职交接人下拉修复为按服务端分页结果数组解析，不再误当数组外层结构处理。
- **HR 管理**：`RecruitView` 招聘、`ApprovalView` 审批、`EmpChangeApprovalView` 异动审批、`HrLedgerView` 人力台账、`AuditLogView` 审计日志。考勤列表放开至当前月之前任意月份（回溯 1970-01）且入职日期前不判缺卡；工资条年份同样放开回溯。
- `NoAccessView` 无权限提示。台账支持服务端筛选/分页/图表；数据权限在服务端执行，前端隐藏按钮不替代鉴权。

### 4.3 北极星典·配置中心

- **基础数据**：`DictView` 字典类型与字典项、`CodeRuleView` 单号规则、`BizDataView` 主数据、`BizPointView`/`EmbedPointView` 业务点位与嵌入点。
- **审批**：`ApprovalSceneView` 审批场景/模板/流程配置、`ApprovalView` 统一待办已办我发起、`ApprovalDelegateView` 转签配置、`ApprovalOpinionView` 常用审批语、`CallbackView` 回调落地页。**转签配置**按「应用 + 业务类型」维度维护委托人与被委托人、生效时间与备注，优先级「具体类型 > 应用 > 全局」；**常用审批语**分「通过意见 / 驳回意见」，按归属应用与排序生效，Web 与 App 端共用同一套后端配置。
- **消息与安全**：`NoticeConfigView` 消息配置、`SecurityView` 安全配置（初始密码、复杂度、失败锁定、会话）。
- **App 版本 `AppVersionView`**（`/app-version`，`settings:appversion:view` 查看 / `settings:appversion:manage` 上传与管理 / `settings:appversion:launch` 上线）：上传 APK 仅落「草稿」并存入统一文件服务，记录版本号、构建号、包名、大小、SHA-256 与更新说明；点「上线」才生效，且全表始终最多一条「已上线」版本，原上线版本自动转「已下线」；支持紧急下线回滚。App 开屏按 `/latest` 检测更新并展示 `/releases` 更新说明；列表列宽对长更新说明做了防撑爆处理，分派规则与空态铺满统一。

| App 版本管理 | 审批转签配置 | 常用审批语 |
|:---:|:---:|:---:|
| ![App 版本管理](../docs/screenshots/147-settings-app-version.png) | ![审批转签配置](../docs/screenshots/148-settings-approval-delegates.png) | ![常用审批语](../docs/screenshots/149-settings-approval-opinions.png) |

- `DashboardView` 概览、`NoAccessView` 无权限提示。

**消息配置怎么用**：`/notices`（`notice:view` 查看、`notice:manage` 增删改）按**事件编码**维护规则，左侧「业务模块 → 应用 → 模块」树定位，右侧每行可改标题/内容模板、切 Web 待办（1）/ Web 消息（2）互斥渠道、叠加邮件开关、启停。模板变量写 `{key}`（如 `{bizName}` `{title}` `{bizNo}` `{applicantName}` `{opinion}`），由调用方传入，未传渲染为空；内置规则禁删只能停用；保存立即生效无需重启，但**新增规则必须业务代码按该编码调用 `NoticeApi` 才会发消息**。用户到北极星钥右上角铃铛查看，待办办结由业务侧调 `biz-handled`。详见 [消息配置使用指南](../docs/MESSAGE-CONFIG-GUIDE.md)。

**埋点配置怎么用**：`/embed-points`（`embed:view` 查看、`embed:manage` 编辑）按「业务模块 → 应用 → 模块」树定位，每行可按 key 打开专属结构化表单编辑 **合法 JSON** 值，并查看每次保存后的历史快照；页面不提供新增 / 删除，key、应用、模块只读。每个 key 的编辑器在 `EmbedPointView.vue` 的 `EDITOR_BY_CODE` 登记（`plain` 埋点另登记 `PLAIN_KEYS` 与范围 / 枚举），未登记则只能查看。金额埋点只做 default / senior 审批分流，不能当审批开关；EHR / 论坛 / 会议室读值有 60 秒缓存，财务 / 合同即时生效。完整 key 清单、编辑器对照、开发侧接入与避坑见 [埋点配置使用指南](../docs/EMBED-POINT-GUIDE.md)。

### 4.4 北极星源·内容管理/ 北极星门·员工门户

**CMS（`polaris-cms-web`）**：`ArticleListView` + `ArticleEditView`（Markdown 编辑、草稿/提交审批/发布/下架）、`CategoryView` 树形栏目、`TagView` 标签、`BannerView` Banner 与推荐位、`PortalLayoutView` 门户布局、`MediaView` 媒体库、`FriendLinkView` 友链、`DashboardView` 概览。

**Portal（`polaris-portal-web`）**：`HomeView` 门户首页、`ArticleListView`/`ArticleView` 文章列表与详情、`CareersView` 招聘展示、`JobDetailView`/`JobProgressView` 职位详情与进度、`CallbackView` 回调落地页。聚合 CMS 公开内容、settings 待办与 EHR 招聘，支持深浅色主题。

### 4.5 北极星轨·调度中心

按目录组织：`jobs` 任务定义与 Cron、启停/手工触发；`executors` 执行器注册与心跳；`logs` 执行日志与失败原因；`alarms` 失败报警规则；`dashboard` 概览；`callback` 回调落地页。

### 4.6 北极星空·员工社区

`polaris-forum-web`（端口 5182，18 个页面）：`HomeView` 首页、`BoardView` 板块、`ContentFeedView` 内容流、`ThreadView`/`NewThreadView` 帖子浏览与发布、`DraftsView` 草稿、`FavoritesView` 收藏、`NotificationsView` 通知；`PointsView` 积分、`LevelsView` 等级、`BadgesView` 徽章、`GiftsView` 礼品兑换；`LotteryView` 抽奖（方形九宫格/转盘双形态）；`MemberView`/`ProfileView`/`ProfileEditView` 会员主页与资料；`AboutView` 关于。全员可访问。积分中心新增**经验流水与积分明细**（点赞 / 签到等来源，历史经验回填脚本见 `polaris-server/deploy/seed/gen_forum_experience_log.py`，迁移 `310-forum-experience-log.sql`），并修正 `likedByMe` 判定与重复发帖 409 / 积分不足拦截体验。

### 4.6.1 北极星核·社区管理

`polaris-forum-admin-web`（端口 5183，base `/admin/`）：`OverviewView` 概览、`TaxonomyView` 一级板块/二级栏目/标签、`ThreadsView`/`CommentsView` 内容审核、`GiftsView`/`ExchangesView` 礼品与发放记录（含来源列）、`LotteryView` 抽奖配置与奖项权重、`BadgesView`/`LevelsView` 徽章等级、`SensitiveWordsView` 敏感词、`ReportsView` 举报、`SiteView` 站点设置。使用独立权限码（如 `forum:lottery`），归「论坛活动运营」角色。

### 4.7 北极星桥·接口中心

`polaris-openapi-web`（端口 5184，生产域名 `polaris-openapi.laimengchao.site`）是开放平台的管理控制台，8 个功能页 + 回调落地页，全部通过 SSO 用户登录 + 权限码访问 `/api/open/admin/**`：

| 概览 | API 管理 | 对接应用 | 应用授权 |
|:---:|:---:|:---:|:---:|
| ![概览](../docs/screenshots/08-openapi-dashboard.png) | ![API 管理](../docs/screenshots/09-openapi-endpoints.png) | ![对接应用](../docs/screenshots/10-openapi-apps.png) | ![应用授权](../docs/screenshots/11-openapi-authz.png) |

| 出站渠道 | 调用日志 | 统计报表 | 平台设置 |
|:---:|:---:|:---:|:---:|
| ![出站渠道](../docs/screenshots/12-openapi-channels.png) | ![调用日志](../docs/screenshots/13-openapi-logs.png) | ![统计报表](../docs/screenshots/14-openapi-stats.png) | ![平台设置](../docs/screenshots/15-openapi-settings.png) |

- **概览 `DashboardView`**：状态指标卡片、调用趋势、失败 TOP、最近异常；表格/详情统一用抽屉展示；方向按数据流向标注（出站=对外提供、入站=调用第三方）。
- **API 管理 `EndpointView`**：注册/维护开放接口，配置方向、操作类型、权限码、限流、幂等、状态；启用状态的接口不能删除，只能停用。
- **对接应用 `AppView`**：维护第三方应用（appCode/名称/状态/IP 白名单）；新增/查看密钥/重置密钥（密钥抽屉区分查看/重置/新建三种模式）；有接口授权的应用「删除」按钮置灰并提示，后端同时兜底拦截。
- **应用授权 `AuthzView`**：按接口粒度勾选授权（唯一键 `(app_code, api_code)`），支持停用/启用；停用/删除单个接口不联动其他接口；顶部可按应用筛选。
- **出站渠道 `ChannelView`**：配置平台调用外部的渠道（目前邮件 SMTP）的鉴权方式、超时、重试、允许应用与凭证托管；凭证只回显「是否已配置」，不明文展示。
- **调用日志 `LogView`**：Trace ID、方向、**调用方向**（箭头直观展示「应用→平台」或「平台→渠道」）、应用/API/渠道、HTTP 状态、耗时、时间；详情抽屉含三张卡片；支持按条件筛选与导出。
- **统计报表 `StatView`**：按方向/应用/时间统计调用量、成功率、耗时分布、TOP 应用与接口。
- **平台设置 `SettingView`**：令牌有效期、签名容差、限流等全局参数。

页面统一遵循：弹窗改抽屉、分页固定右下角、空状态铺满、操作列左对齐不换行、确认框居中；详情见 `src/styles/global.css` 的 `.drawer-body-flex`。

**带审批功能的创建/编辑抽屉统一提供「保存草稿 + 保存并提交审批」两个入口**：采购计划、项目档案、供应商黑名单、报销、应收应付、收付款计划均适用（合同编辑抽屉因要先维护清单与付款节点，仅在编辑态提供「提交审批」）。保存并提交复用同一套校验与载荷构造，提交失败时草稿已落库不回滚，提示到列表用「提交审批」重试；按钮按对应 submit 权限码显隐（黑名单保存码 `contract:blacklist:edit` 与提交码 `contract:blacklist:submit` 不同，必须按提交码控制）。

对接方按「建应用 → 授接口 → 换令牌 → 带 Bearer 调 `/api/open/v1/**` → 调用日志排障」操作；注意「出站」按数据流向指第三方调我们（`INBOUND`），签名模式的密钥/权限来自账号中心，与 token 模式是两套数据。详见 [接口平台使用指南](../docs/OPENAPI-GUIDE.md)。

### 4.8 北极星云·存储中心

端口 5185，生产域名 `polaris-file.laimengchao.site`，对接后端 file-service（:9011）。6 个功能页：

- **概览 `DashboardView`**：文件总数、公开/私有占比、占用空间、近 5 天上传统计与按存储策略分布；日期 label 带完整年份，卡片等高对齐。
- **上传趋势抽屉**：自定义起止日期按天聚合上传量与字节数，服务端不再限制 366 天，缺失日期补 0。
- **文件管理 `FilesView`**：文件列表、上传（含秒传与分片）、预览、下载、分享；文件名列长文本省略 + 悬浮展示完整值，回收站操作在行内；PDF 详情内嵌预览走统一文件视图片段，允许本站点 iframe 但保留安全头。
- **回收站 `RecycleView`**：标记删除文件列表，支持恢复与彻底删除。
- **分享管理 `SharesView`**：分享链接、提取码、有效期与访问次数管理。
- **存储策略 `PoliciesView`**：按业务类型配置可见性（PUBLIC/PRIVATE）、大小上限、允许扩展名与启停。
- **附件设置 `AttachmentSettingsView`**：按业务类型配置水印内容、字号/颜色/透明度、作用文件类型与生效环节（在线预览/分享访问/下载），改动保存后即时生效。

使用顺序：先在「存储策略」按 `bizType` 配大小/扩展名/可见性/配额，再上传（>5MB 自动分片）；预览/下载由服务端现签 URL（默认 300 秒，PUBLIC 与 PRIVATE 都需签名）；业务页面用共享组件 `AttachmentUpload.vue` 注入自己的上传函数，详情用 `AttachmentLinks.vue` 展示后端返回的 `attachmentUrls`。详见 [文件与附件使用指南](../docs/FILE-GUIDE.md)。

### 4.9 北极星眼·审计平台

端口 5186，生产域名 `polaris-audit.laimengchao.site`，对接后端 audit-server（:9012）。6 个功能页：

- **概览 `DashboardView`**：审计事件与系统日志趋势、来源应用分布、登录与敏感操作统计。
- **审计事件 `EventsView`**：全量事件查询（操作人/应用/类别/结果/日期）、入参与响应详情抽屉、CSV 导出（按钮挂 `audit:events:export`，导出行为后端强制留痕）。长文本列统一 `cell-ellipsis` + `a-tooltip` 悬浮看全文。
- **登录审计 `LoginAuditView`**：登录成功/失败记录，失败原因与客户端列宽内省略 + 悬浮完整值。
- **系统日志 `SystemLogsView`**：common Logback Appender 采集的 WARN/ERROR 日志查询。
- **日志文件 `LogFilesView`**：服务日志文件浏览与下载。
- **全局设置 `SettingView`**：采集/忽略/留存/脱敏隐私/导出合规五个分区，按 `audit:setting:*` 分区权限显示，保存/放弃/恢复默认。

注意：概览只展示审计事件口径统计，不含系统日志趋势；导出默认关闭，需 `audit:events:export` + `export.enabled` + 填用途，且每次导出强制留痕。详见 [审计中心使用指南](../docs/AUDIT-GUIDE.md)。

### 4.10 北极星会·会议管理

端口 5187，生产域名 `https://poraris-meeting.laimengchao.site/`，对接后端 meeting-service（:9013）。面向全员提供会议室预定，面向行政/管理员提供位置与房间台账维护，共 5 个功能页：

| 概览 | 位置维护 | 会议室维护 |
|:---:|:---:|:---:|
| ![会议室概览](../docs/screenshots/93-meeting-overview.png) | ![位置维护](../docs/screenshots/94-meeting-locations.png) | ![会议室维护](../docs/screenshots/95-meeting-rooms.png) |

| 会议室预定 | 我的预定 |
|:---:|:---:|
| ![会议室预定](../docs/screenshots/96-meeting-booking.png) | ![我的预定](../docs/screenshots/97-meeting-mybookings.png) |

- **概览 `OverviewView`**：按日期展示全平台当日会议、待签到、进行中、可用会议室数；月历与日程按「本人创建 + 被邀请」口径联动，支持按可选日期范围翻月查看。
- **位置维护 `LocationView`**：城市取平台字典只读；按城市维护大楼与楼层，实时统计会议室数；已有关联会议室的大楼/楼层禁止删除或停用。
- **会议室维护 `RoomsView`**：维护房间类型、容量、设备、图片与状态；支持城市/大楼/楼层/类型/设备/状态组合筛选；维护、停用房间不可预约。
- **会议室预定 `BookingView`**：按当前人员城市过滤房间，24 小时 30 分钟粒度时间轴展示占用与过去时段；弹窗点选起止格、选参会人并提交，前端提前拦截冲突、跨天、超限时长与禁约。
- **我的预定 `MyBookingsView`**：已预约 / 已开始 / 已结束 / 已取消四页签，页签角标与筛选条件同步；支持详情、修改、签到、延时、取消与释放。
- **规则配置**：可预约天数、单次最长时长、未签到释放宽限期、爽约限制均由 settings 埋点配置，前端从会议服务读取并展示，服务端做最终校验。

### 4.11 北极星账·财务中心

端口 5188，生产域名 `https://polaris-finance.laimengchao.site/`，对接后端 finance-service（:9014）。定位：**凭证、预算与往来账表的账务视图**，业务单据由财务审批回调生成凭证，前端不自行计算金额与状态。

| 财务概览 | 凭证管理 | 应收应付 | 财务报表 |
|:---:|:---:|:---:|:---:|
| ![财务概览](../docs/screenshots/98-finance-overview.png) | ![凭证管理](../docs/screenshots/99-finance-voucher.png) | ![应收应付](../docs/screenshots/102-finance-ar-ap.png) | ![财务报表](../docs/screenshots/103-finance-report.png) |

| 费用报销 | 预算管理 | 会计科目 | 预算科目 |
|:---:|:---:|:---:|:---:|
| ![费用报销](../docs/screenshots/100-finance-expense.png) | ![预算管理](../docs/screenshots/101-finance-budget.png) | ![会计科目](../docs/screenshots/104-finance-account-subject.png) | ![预算科目](../docs/screenshots/105-finance-budget-subject.png) |

- **概览 `OverviewView`**：本期收入/支出、待审批单据、逾期应收、应收应付余额、预算执行率与凭证明细，均来自派生接口；长文本列统一省略 + 悬浮展示。月度收支趋势改全年 12 个月，由 `GET /api/finance/vouchers/monthly?year=` 服务端聚合已过账凭证，年度下拉独立于顶部近一月筛选；列表自带创建日期范围与刷新按钮。
- **凭证 `VoucherView`**：凭证查询、状态筛选与来源单据追溯，新增/编辑按钮挂 `finance:voucher:edit`，操作列在表格右侧固定；列表默认近一月，关键字 300ms 防抖。
- **费用报销 `ExpenseView`**：发起报销、附件上传、审批状态跟踪，审批通过后由服务端生成凭证；默认近一月，重置恢复近一月，清空日期仍可查全部。
- **预算 `BudgetView`**：部门年度额度、历史归档、合同承诺、已用/可用与执行率，预警阈值由后端埋点返回；历史年度只读。
- **应收应付 `ArApView`**：按合同/往来单位查询应收应付与未核销余额，核销、账龄与付款动作按 `finance:ar-ap:*` 权限显示；应收支持按合同收款计划节点创建。统计卡改调 `GET /api/finance/ar-ap/stats` 由 SQL 聚合，不再拉全量明细；列表默认近一月并支持刷新。
- **财务报表 `ReportView`**：列出可由现有接口取数的报表及数据来源；无专用接口的三大报表明确标注「暂不可生成」，不提供伪造导出。
- **主数据**：`MasterDataView` 承载会计科目与预算科目两个独立菜单，维护按钮分别挂 `finance:account-subject:edit` / `finance:budget-subject:edit`，不复用权限码；列表字段展示科目名称而非编码，筛选项服务端过滤。

### 4.12 北极星契·合同平台

端口 5189，生产域名 `https://polaris-contract.laimengchao.site/`，对接后端 contract-service（:9015）。定位：**采购计划、合同、验收与收付款节点的业务起点**，通过内部接口联动财务应收应付与预算。

| 采购计划 | 采购合同 | 销售合同 | 付款计划 |
|:---:|:---:|:---:|:---:|
| ![采购计划](../docs/screenshots/106-contract-purchase-plan.png) | ![采购合同](../docs/screenshots/107-contract-purchase.png) | ![销售合同](../docs/screenshots/108-contract-sales.png) | ![付款计划](../docs/screenshots/109-contract-payment-plan.png) |

| 收款计划 | 往来单位 | 物料维护 | 项目维护 |
|:---:|:---:|:---:|:---:|
| ![收款计划](../docs/screenshots/110-contract-receipt-plan.png) | ![往来单位](../docs/screenshots/111-contract-partner.png) | ![物料维护](../docs/screenshots/112-contract-material.png) | ![项目维护](../docs/screenshots/113-contract-project.png) |

- **合同概览 `OverviewView`**：应用首页（`/overview`），创建日期范围 + 刷新；指标卡展示本期合同数/金额、已付与待付、计划与收付款计划数、生效黑名单数，近 6 个月趋势按合同生效日期归集采购/销售金额，最近合同可直达同款详情抽屉。
- **采购计划 `PurchasePlanView`**：计划及明细维护、状态筛选、需求部门/申请人过滤，可直接转采购合同；明细按当前页批量加载，默认近一月。
- **合同台账 `ContractLedgerView`**：采购/销售两个独立菜单，状态为流程结果（草稿 → 审批中 → 已生效 → 执行中 → 可付款 → 完成，可终止），按钮按状态收敛；审批详情复用审批中心同款抽屉，未开始审批可撤回；列表默认近一月，排序 `createdAt DESC, id DESC`。
- **清单与验收**：在合同详情内维护清单，仅草稿可增删改；验收按采购「合格/不合格」、销售「通过/不通过」提交，到货/客户验收日期必填，销售按收款计划建应收。
- **收付款计划 `PaymentPlanView`**：付款/收款计划两个独立菜单，节点阶段 PREPAY/GOODS/ACCEPT/WARRANTY，比例合计 100%；申请按节点阶段差异化门槛与可用余额控制，列表默认近一月。
- **供应商黑名单 `BlacklistView`**：独立菜单与权限码，支持永久或按起止日期拉黑、草稿编辑、提交移入审批、申请移出审批、审批详情与发起人撤回；单号 HMD，展示执行中合同数。黑名单只拦新合同/计划引用，执行中合同及其下游收款、付款、应收、应付不受影响；按日期拉黑的到期后由任务中心每天自动归档为已移出，状态列悬停可见「期限届满自动解除」说明；已到期的记录允许对同一供应商重新发起拉黑。
- **主数据**：物料库只维护三级分类，物料维护页选中三级分类后维护物料（列表服务端分页、关键字 300ms 防抖）；往来单位、项目独立菜单，往来单位类型与黑名单排除由服务端筛选，组织/人员由 EHR 代理提供，下拉值存名称。

### 4.13 北极星卷·知识库

端口 5191，生产域名 `https://polaris-wiki.laimengchao.site/`，对接后端 wiki-service（:9016，独立库 `polaris_wiki`）。定位：**公开知识与授权知识的统一沉淀与浏览入口**，授权知识按账号组织数据范围过滤，正文支持富文本与 Markdown，7 个功能页：

- **知识工作台 `OverviewView`**：概览指标、最近公开/授权知识与我的收藏点赞，卡片数据由服务端聚合接口一次返回（失败回退旧接口），最多 8 条；小屏卡片内可滚动，点卡片带标题跳知识浏览并自动打开查看抽屉。
- **知识浏览 `BrowseView`**：公开知识 / 授权知识双页签，分类与树形目录筛选、关键字搜索、分页与详情抽屉；表头固定、表体按视口高度纵向滚动，长文本列省略 + 悬浮展示。
- **知识管理 `ArticleManageView`**：知识条目增删改、按模板套用正文、保存草稿与提交审批；操作列固定右侧并给足宽度，列表真实分页；「查看审批」复用审批中心同款详情页。
- **知识模板 `TemplateView`**：维护模板正文（不再保留旧「字段骨架」），富文本模板按 `h1/h2/p` 分节，光标处插入 `{{字段}}` 占位符。
- **专题专辑 `TopicView`**：按专题聚合知识条目编排展示。
- **我的收藏 `FavoriteView`**：个人收藏与点赞明细。
- **统计报表 `StatsView`**：分类分布、互动与浏览统计，分类分布卡片内可滚动且滚动条避让计数数字。

分类月报 / 年报 / 绩效目标 / 会议纪要 / 培训资料 / 常见问题 / 案例复盘等由配置中心字典维护；附件走统一文件服务、审批详情走审批中心同款抽屉、组织与人员来自 EHR 代理。

### 4.14 北极星驿·服务台

端口 5192，生产域名 `https://polaris-service.laimengchao.site/`，对接后端 service-service（:9017）。定位：**面向全员的一站式 IT / 行政 / HR 服务受理平台**，员工自助提单、坐席接单处理、管理员维护事项与分派规则，共 12 个功能页（均掩码 `service:*` 权限码，页面经 `DesignServiceView.vue` 按路由 `page` 分发渲染）：

- **工作台**：欢迎语 + 待办数（仅未读待处理）+ 统计卡片（今日新增 / 待我处理等，点击跳对应列表）；热门服务事项与坐席工作量展示 Top5，右上角「查看全部」开中号弹窗看全量；点统计卡片按口径跳工单池或我的工单。
- **服务目录**：按 IT / 行政 / HR 分类浏览可受理事项，事项来自配置中心字典 `service.item`（线上由 `bootstrapServiceData` 拉字典驱动，改事项只改 SQL 不动代码）；只保留其它应用没有的功能，跨应用重叠项（账号权限、设备报修、办公用品、会议室等）已停用。
- **提交工单**：选事项填写描述，支持富文本与插图（图片走 `/api/service/files/inline-upload`），金额类或配置开关开启时提交审批；提交后与审批通过后各触发一次自动派单。
- **我的工单**：以当前账号为申请人的工单，页签「全部 / 处理中 / 待确认 / 已完成」角标走列表同口径的轻量计数（不依赖 dashboard 权限）；发起待确认的工单可直接「确认 / 打回」，完结后可在对话区评价。
- **工单详情**：表单快照 + 流程进度 + 处理记录对话区；未填问题描述不生成空气泡；详情接口同时兼容数字主键与工单号 `SD-...` 深链；附件走统一文件服务 `service_attachment` 策略。
- **工单池 / 接单处理**：坐席在工单池按事项、部门筛选并认领，接单处理视图只显示派给自己的工单；派单按「事项编码 / 分类前缀 + 申请人部门名称」命中候选人，按「在手工单数升序 → 规则优先级降序 → 姓名升序」自动择人。
- **分派规则**：维护事项 / 申请人部门到坐席的命中规则与优先级，规则按组织 `org_code` 前缀匹配工单归属，跨部门受理由坐席集团根范围承载。
- **基础统计**：全量 / 处理中 / 待确认 / 已完结等台账统计，事项与坐席聚合走后端 SQL，不遍历当前页冒充全量。
- **满意度评价 / 工单列表**：完结工单按发起人 + 未评价资格评价；评价列表批量回填工单信息（避免逐条查询）。
- **FAQ 知识**：默认展示「常见问题」并分页，关键词搜索覆盖长尾问题；422 条知识（常见 218 + 长尾 204）由 SQL188 初始化，前端缓存后客户端分页。
- **统一待办**：读取工单待处理提醒 `service.ticket.assigned`，按事件编码在应用筛选中定位到服务台；服务端真分页 + 后端计数（未读待处理 / 已读），操作列仅「处理 / 查看」，评价入口只在真实资格处显示。

组织与人员来自 EHR 代理，数据范围按 `org_code` 隔离；审批接入审批中心（详情复用同款），SLA / 审批金额线 / 派单开关等阈值由配置中心埋点提供。

### 4.15 北极星仓·资产中心

端口 5193，生产域名 `https://polaris-asset.laimengchao.site/`，对接后端 asset-service（:9018，独立库 `polaris_asset`）。定位：**从合同验收到财务核销的资产全生命周期真相源**，页面经 `AssetDesignLike.vue` + `ResourceTable.vue` 统一渲染，覆盖概览、资产卡片、入库、领用归还、低值易耗品/领用出库、调拨、盘点、维修、折旧、报废处置与账实核对：

- **资产概览**：卡片数、原值、净值、在用/在库/维修统计，资产分类分布与「合同验收 → 资产入库 → 折旧凭证 → 报废清理 → 账实核对」快速入口。
- **资产卡片**：一物一卡，记录原值、使用部门、保管人、来源验收单与状态；支持详情、调拨、报修、报废，列表行高与合同/财务模块统一。
- **入库管理**：从合同验收单选物品，物品名称 / 规格 / 数量 / 金额 / 合同号只读带出，不允许手工改写；验收单选择器已过滤耗材/服务类，仅保留可入库资产类。
- **领用归还**：领用单区分领用/借用，借用必须填预计归还日期；用途字典下拉 10 项，选「其他」需补充说明；保管人、申请人显示姓名并联动组织，审批实例号可在列表查看。
- **低值易耗品与出库**：库存、预警阈值与出库单维护，出库关联费用单与财务凭证。
- **调拨 / 盘点 / 维修**：调拨按在用资产与接收人联动新部门；盘点单驱动报废来源；维修费用费用化、不增加原值。
- **折旧管理**：按月计提，展示原值、累计折旧、净值与成本中心，生成转固/折旧凭证；折旧月数由埋点 `asset.depreciation.months` 控制。
- **报废处置**：报废/变卖走审批中心二级审批，回调后核销原值、写入清理凭证、释放预算并更新卡片状态；报废金额线由埋点 `asset.disposal.approval-amount` 控制。
- **账实核对**：按成本中心比对台账在账原值与财务核销后固定资产科目，容差由 `asset.reconcile.tolerance` 控制；差异不为 0 时提示排查，不阻断结账。

审批开关由 `asset.approval.enabled` 控制，领用/报废审批回调幂等；人员与组织来自 EHR 代理，凭证与预算联动财务中心。完整 E2E 数据、问题修复与浏览器截图见 [资产中心 E2E 报告](../docs/e2e-asset-2026-12-05/README.md)。

---

## 五、技术栈与通用结构

| 分类 | 技术 |
|---|---|
| 框架 | Vue 3、`<script setup lang="ts">`、TypeScript 5.6 |
| 构建 | Vite 5、`vue-tsc --noEmit` |
| UI | Ant Design Vue 4.2.6 |
| 状态与路由 | Pinia 2、vue-router |
| 时间/编辑器 | dayjs、md-editor-v3（CMS 等按需） |
| 包管理 | npm |

典型应用目录：

```text
polaris-xxx-web/
├── src/
│   ├── api/          # 业务接口与 request 封装
│   ├── components/   # 组件、抽屉、审批组件
│   ├── router/       # 路由、守卫、权限过滤
│   ├── stores/       # 用户、权限码、主题
│   ├── styles/       # CSS 变量与深浅色主题
│   ├── views/        # 页面
│   └── main.ts
├── index.html        # 首屏主题初始化
├── vite.config.ts    # 开发端口与后端代理
└── package.json
```

请求链路：页面 → `src/api/*.ts` → request 注入登录态 → Vite `/api` 代理 → Gateway:9080 → 业务服务。登录后从 store 取用户与应用权限，路由守卫判断登录态，菜单/按钮用 `store.can('资源:动作')` 控制。

主题分 `light`/`dark`，通过 Ant Design Vue 算法与 CSS 变量实现；共享 cookie `polaris_theme` 同步同域应用，读取优先级 cookie > 本地 localStorage > 系统偏好；`index.html` 在渲染前设置 `data-theme` 减少闪烁。

---

## 六、环境变量与 SSO 联调

| 变量 | 默认值/示例 | 用途 |
|---|---|---|
| `VITE_SSO_TARGET` | `http://127.0.0.1:9080` | Vite 开发代理目标（Gateway） |
| `VITE_SSO_ORIGIN` | 开发 `http://localhost:5173`；生产建议显式注入 `https://polaris-sso.laimengchao.site` | 账号中心地址，用于跳转登录；未注入时生产构建回退到正式域名，不再回退 localhost |

```powershell
$env:VITE_SSO_TARGET = "http://127.0.0.1:9080"
$env:VITE_SSO_ORIGIN = "http://localhost:5173"
npm run dev
```

变量在 Vite 配置阶段读取，修改后需重启；前端变量会进入浏览器产物，**不要放数据库密码、appSecret、JWT 私钥或内部 token**。

本地推荐地址（不要混用 `localhost` 与 `127.0.0.1`，它们是不同 origin）：

```text
账号中心 5173 / CMS 5177 / Portal 5178 / EHR 5179 / Settings 5180
Job 5181 / 论坛前台 5182 / 论坛管理 5183 / 开放平台 5184
北极星云 5185 / 北极星眼 5186 / 北极星会 5187 / Gateway 9080
北极星卷·知识库 5191 / 北极星仓·资产中心 5193
```

应用登记检查项：应用已启用且当前账号有权限；`base_url` 与浏览器 origin 完全一致；后端 `*_APP_SECRET` 与登记值一致；账号具备角色、功能权限与数据范围。

推荐联调顺序：先 Account/Auth/Gateway + sso-web 确认登录；再 Settings/EHR + ehr-web 确认回跳与获取当前用户；给测试账号较小权限验证菜单/按钮/数据；最后按需启动其他应用。

---

## 七、类型检查、构建与预览

```bash
npm run build     # = vue-tsc --noEmit && vite build，产物在 dist/
npm run preview   # 本地检查构建结果，非生产服务器
npx vue-tsc --noEmit   # 只做类型检查
```

---

## 八、开发规范

- 组件用 `<script setup lang="ts">`；接口集中在 `src/api/*.ts`，组件不散落写请求；类型与后端 DTO 对齐。
- 权限通过 store 获取，按钮/入口用 `store.can('资源:动作')`；新增菜单同时评估路由、页签、按钮、后端 `@Permit` 与数据范围。
- 颜色用 CSS 变量并同时适配浅深；表格布局沿用 `ft-page / ft-head / ft-scroll / ft-bottom`，空态用 `.tbl-empty`，树/面板空态用 `.org-empty`；主题读写走 `src/stores/theme.ts`。
- `.env.local`、`dist/`、`node_modules/` 不提交；提交前执行 `npm run build`。

---

## 九、常见问题

1. **`npm run dev` 后接口连接失败**：确认 Gateway 在 9080、`VITE_SSO_TARGET` 指向它、所需后端服务已启动；Vite 只代理请求，不启动后端。
2. **登录后跳回登录页 / ticket 失败**：检查 `base_url`、浏览器 origin、应用授权与后端 `*_APP_SECRET`；改端口后同步应用登记。
3. **请求 401**：检查登录过期、RSA 密钥配对、Redis、是否经过 Gateway。
4. **有菜单无按钮**：按钮有独立权限码，重新登录后刷新权限缓存；非 HR 对组织/人员只读是预期行为。
5. **有页面无数据**：组织数据范围在服务端生效，不要通过请求全部接口绕过。
6. **跨域错误**：本地用 Vite `/api` 代理，生产用 Nginx 转发 `/api` 到 Gateway。
7. **环境变量不生效**：`VITE_*` 在 Vite 启动时读取，重启开发服务器；确认变量设在执行 `npm run dev` 的终端。
8. **生产首页正常、刷新子路由 404**：Nginx 缺 `try_files $uri $uri/ /index.html;` 或 `root` 指错目录。
9. **构建报 TypeScript 错误**：先修复类型错误，不要删除类型检查脚本。
