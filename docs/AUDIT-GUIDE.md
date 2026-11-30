# Polaris 审计中心使用指南

> 面向**审计管理员 / 安全管理员**与**业务开发**。北极星眼（audit，后端 :9012 / 前端 :5186，独立库 `polaris_audit`）统一归集全平台的访问、登录、业务与敏感操作事件，以及各服务的运行日志。
>
> 一句话记住：**网关对所有登录后请求全量兜底，业务写操作补语义，登录成功/失败单独记，内部调用记 SYSTEM；上报异步，失败只告警，绝不回滚业务。**

![审计事件](screenshots/88-audit-events.png)
![审计概览](screenshots/87-audit-overview.png)

---

## 目录

- [一、页面与权限](#一页面与权限)
- [二、事件是怎么产生的](#二事件是怎么产生的)
- [三、查审计事件](#三查审计事件)
- [四、登录审计与系统日志](#四登录审计与系统日志)
- [五、导出 CSV（合规流程）](#五导出-csv合规流程)
- [六、全局设置五个分区](#六全局设置五个分区)
- [七、开发侧怎么加埋点](#七开发侧怎么加埋点)
- [八、常见问题与边界](#八常见问题与边界)
- [附录：接口与表](#附录接口与表)

---

## 一、页面与权限

访问 `polaris-audit.laimengchao.site`，走 SSO（`client_id=audit`）；无 SSO 环境可用 `?local=1` 走本地密码/邮箱兜底。

| 路由 | 菜单 | 能力 | 权限码 |
|---|---|---|---|
| `/overview` | 概览 | 今日事件、近 7 天、累计记录、登录失败；近 7 天趋势、按应用/类别分布 | `audit:overview:view` |
| `/events` | 审计事件 | 多条件查询、入参/响应详情、CSV 导出 | `audit:events:list`、`audit:events:export` |
| `/login-audit` | 登录审计 | 登录成功/失败、方式、失败原因、IP、客户端 | `audit:login:list` |
| `/system-logs` | 系统日志 | WARN/ERROR 日志查询、堆栈展开 | `audit:system-log:list` |
| `/log-files` | 日志文件 | 按应用+日期浏览日志流、按级别/关键字过滤、下载 | `audit:system-log:list` |
| `/settings` | 全局设置 | 采集、忽略、留存、脱敏、导出五个分区 | `audit:setting:view/edit` 及 `audit:setting:*` 分区码 |

**角色差异**：

- 超管：全部；
- `AUDIT_ADMIN`：全部审计权限（含系统日志、设置、导出）；
- `AUDIT_VIEWER`：概览 / 审计事件 / 登录审计，**不含**系统日志与全局设置，导出码默认也已取消。

> 注意：角色差异只是**菜单/按钮可见性**，审计模块**没有数据行级隔离**。有 `audit:events:list` 的人可以查到全平台事件。

---

## 二、事件是怎么产生的

| 链路 | 机制 | 记录内容 |
|---|---|---|
| 网关全量兜底 | `JwtAuthFilter` → `AuditReporter`（WebClient 异步） | 所有验签通过的请求（含 GET）记一条 `ACCESS`；鉴权失败补记一条，`operatorName=UNKNOWN:IP`。**只采 query 串并脱敏，不读 body** |
| 业务 AOP 补语义 | `polaris-audit-client` 的 `AuditLogAspect`（`@Around`） | POST/PUT/PATCH/DELETE 写方法记 `BUSINESS`（失败记 `SENSITIVE`），GET 不重复记 |
| 业务手动埋点 | 注入 `AuditApi`，调 `report()` | `LOGIN`、`SENSITIVE` 等精确语义（改密、角色/权限变更、员工数据导出等） |
| 系统日志采集 | common Logback Appender 异步批量 | 各服务 WARN/ERROR → `system_log` |

### 事件类别

| 类别 | 含义 |
|---|---|
| `ACCESS` | 访问日志（网关兜底，含 GET） |
| `LOGIN` | 登录成功/失败 |
| `BUSINESS` | 业务写操作 |
| `SENSITIVE` | 敏感操作（改密、授权变更、导出等，强制留库） |

### 操作人规则

- 有登录主体：`operatorType=USER`，填真实 `operatorId / operatorName`；
- 无登录主体的内部 Feign：`operatorType=SYSTEM`，`operatorName=SYSTEM`，不会因为 id 为空被丢弃；
- 登录成功/失败：`operatorName` 填**尝试登录的用户名**，失败也记，便于排查撞库。

### 脱敏

三层打码：网关采 query 时 → 业务 AOP 打码入参 JSON 与 Bearer → 审计接收端二次打码。敏感词默认 `password,token,secret,authorization,idcard,mobile`，可在「脱敏与隐私」里增删；字段值默认截断 1800 字符。

---

## 三、查审计事件

![审计事件](screenshots/88-audit-events.png)

1. 菜单「审计事件」，默认近 7 天。
2. 筛选：关键字（动作/操作人）、应用、类别（访问/登录/业务/敏感操作）、结果（成功/失败）、日期区间。
3. 表格列：时间、类别、来源、操作人（SYSTEM 显示「内部」标签）、动作、方法、状态、业务码、结果、耗时、入参摘要、IP。
4. 点行展开看请求入参、响应结果、HTTP 状态、业务码、完整路径、User-Agent；点「入参/响应」打开美化 JSON 抽屉，可复制。
5. 常见排查路径：
   - 谁改了权限 → 类别选「敏感操作」，关键字 `ROLE_` / `PERMISSION_`；
   - 接口是不是被调用了 → 关键字填请求路径片段，类别选「访问」；
   - 内部任务的影响 → 操作人选「内部」。

---

## 四、登录审计与系统日志

**登录审计**：按用户名关键字、登录方式（密码/邮箱验证码，其它编码原样展示）筛选；失败原因会写明（如密码连续错误触发锁定）。操作人是**尝试登录的用户名**，失败也留痕。

**系统日志**：按关键字（内容/logger/线程）、应用、级别（默认 ERROR）、日期筛选，展开看堆栈。

**日志文件**：按「应用 + 日期」分组，点查看打开终端风格抽屉浏览日志流，支持级别/关键字/行数（300/1000/3000/5000）过滤，可下载 `.log`。

> 注意：概览页只展示**审计事件**口径的统计，不含系统日志趋势；系统日志要去对应菜单看。

---

## 五、导出 CSV（合规流程）

需同时满足四个条件：

1. 有 `audit:events:export` 权限码；
2. 全局设置 `export.enabled=true`（默认 **false**）；
3. 单次不超过 `export.maxRows`（默认 10000）；
4. `export.confirmRequired=true`（默认）时必须填写**导出用途**。

导出文件 `audit-events-YYYY-MM-DD.csv`（UTF-8 BOM，Excel 不乱码），首行注释带水印文案（默认「仅供内部使用 {username} {date}」）。

**每次导出强制写一条 `SENSITIVE` 事件**（`action=EXPORT_AUDIT_EVENTS`，detail 含应用/类别/时间范围/用途/条数），**没有关闭开关**。这是合规底线：导出行为本身也可被审计。

---

## 六、全局设置五个分区

进入「全局设置」，按 `audit:setting:*` 分区权限看到对应 Tab；编辑按钮统一受 `audit:setting:edit` 控制。支持「保存 / 放弃修改 / 恢复默认」。

| Tab | 配置项 | 说明 |
|---|---|---|
| **采集策略** | 网关访问审计、业务操作审计、系统日志采集、日志级别、是否采集 query 参数、单字段截断长度 | 默认全开 |
| **忽略规则** | 忽略路径前缀、忽略应用、忽略类别 | 默认忽略 `/actuator/**`、`/internal/**`、`/api/file/public/**`、`/favicon.ico`；**登录与敏感操作不可忽略** |
| **留存与清理** | 事件保留天数（默认 180）、系统日志保留天数（默认 90）、每日清理时间（默认 03:00）、清理前归档 | `archiveBeforeClean` 是**预留空开关**，打开也不会真归档，仍会删除，谨慎 |
| **脱敏与隐私** | 敏感字段关键词、是否记录 IP / UA / 操作人 ID、日志正文截断长度 | 登录事件**强制保留 IP/UA**，不受关闭影响 |
| **导出与合规** | 开放导出、单次上限、二次确认、水印文案 | 「记录导出行为」强制开启不可关闭 |

清理任务每分钟检查是否到点，命中后按每批 1000 行、最多 20 万行删除，避免长事务。表**没有 MySQL 分区**，靠按天批量 DELETE。

> ⚠️ 页面开关只作用在**审计服务接收端**（决定要不要落库）。要真正关闭网关/业务侧的采集源头，需要通过 Nacos 下发对应配置；前端设置页有明确提示。

---

## 七、开发侧怎么加埋点

### 1. 默认零配置

业务服务引入 `polaris-audit-client` 后，`AuditLogAspect` 自动拦截所有 Controller 的 POST/PUT/PATCH/DELETE，生成 `BUSINESS` 事件，失败为 `SENSITIVE`。**新接口不用标注就有审计**；GET 不重复记（网关已经记了 ACCESS）。

### 2. 补语义：`@AuditLog`

> 正确的注解名是 **`@AuditLog`**，不是 `@OperateLog`（全仓库没有 `@OperateLog`）。

```java
@AuditLog(action = "FILE_SHARE_CREATE", targetType = "FILE")
@PostMapping("/shares")
public R<?> createShare(...) { ... }

@AuditLog(ignore = true)   // 调试接口跳过审计
@GetMapping("/debug")
public R<?> debug(...) { ... }
```

属性：`action`（默认类名.方法名）、`targetType`（如 `ACCOUNT/EMPLOYEE/FILE`）、`ignore`。

### 3. 精确控制：直接调 `AuditApi`

```java
AuditEventRequest req = new AuditEventRequest();
req.setApp("ehr");
req.setEventCategory("SENSITIVE");
req.setAction("EXPORT_EMPLOYEE");
req.setOperatorType("USER");
req.setOperatorId(String.valueOf(accountId));
req.setOperatorName(username);
req.setResult("success");
// ... requestPath / detail / clientIp 等
try {
    auditApi.report(req);
} catch (Exception e) {
    log.warn("audit report failed", e);   // 绝不能影响业务
}
```

前置条件：依赖 `polaris-audit-client`（自动装配 Feign 与 AOP），配置 `AUDIT_SERVICE_URL` / `audit.client.base-url`、`SSO_INTERNAL_TOKEN` / `audit.client.internal-token`。可用 `audit.log.enabled=false` 单独关闭 AOP。

---

## 八、常见问题与边界

1. **没有 SQL 审计**：事件只记 HTTP 层路径与 query，不记 SQL 语句；需要追溯时按路径/入参间接查。
2. **没有安全事件专页、没有报表页**：安全类事件以 `result=fail` + `ACCESS/SENSITIVE/LOGIN` 类别体现；「报表」就是概览页的统计卡与分布图。
3. **没有登出审计事件**：`/api/auth/logout` 带令牌访问会被网关记为 `ACCESS`，但没有单独的 `LOGOUT` 事件。
4. **没有消息队列**：网关用 WebClient `subscribe()`、AOP 用 `CompletableFuture` 异步上报，失败只 warn；进程重启会丢失尚未送达的事件，没有持久化重试队列。
5. **数据范围不隔离**：见第一节，审计查看员的限制是功能可见性，不是数据行级过滤。
6. **导出默认关闭**：`export.enabled` 默认 false，需在「导出与合规」里打开；四类条件缺一不可。
7. **新环境要手工建表**：生产 `AUDIT_SQL_INIT_MODE=never`，须先执行 `schema.sql`；权限码/角色执行 `deploy/sql/{10,11,13}-audit-*.sql`，或让 sso-account 启动时按 `AUDIT_BUILTIN` 补齐。
8. **审计服务自身关闭采集**：`polaris.system-log.enabled=false` + `audit.log.enabled=false`，避免「记录日志的日志」递归。
9. **老注释过时**：`InternalEntityController` 注释仍写旧表名 `audit_log / audit_login`，实际是 `audit_event / system_log`。

---

## 附录：接口与表

**管理端**（`/api/audit/admin/**`，网关注入身份 + `@Permit`，app 域 `audit` 或 `sso`）：

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/overview` | `audit:overview:view` |
| GET | `/events`、`/events/export` | `audit:events:list`、`audit:events:export` |
| GET | `/login-events` | `audit:login:list` |
| GET | `/system-logs`、`/system-logs/apps`、`/system-logs/overview`、`/system-logs/groups`、`/system-logs/stream` | `audit:system-log:list` |
| GET / PUT | `/settings` | `audit:setting:view` / `audit:setting:edit` |
| POST | `/settings/reset` | `audit:setting:edit` |

**内部**（X-Internal-Token，不经网关）：

- `POST /internal/audit/event`、`POST /internal/audit/events`、`POST /internal/audit/login-stats`
- `POST /internal/logs`（各服务 Logback Appender 批量上报）
- `/internal/entity/**`（表元数据，供审批配置数据绑定）

**表**：`audit_event`（事件流）、`system_log`（运行日志）、`audit_setting`（K-V 设置）。

- 建表：`polaris-server/polaris-audit/polaris-audit-server/src/main/resources/schema.sql`（生产需手工执行）
- 默认设置值：`.../module/setting/service/impl/AuditSettingServiceImpl.java` 的 `DEFAULTS`
- Feign / AOP：`polaris-server/polaris-audit/polaris-audit-client/src/main/java/.../{api/AuditApi.java,aspect/AuditLogAspect.java,annotation/AuditLog.java}`
- 网关上报：`polaris-server/polaris-sso/polaris-sso-gateway/src/main/java/.../support/AuditReporter.java`
- 前端：`polaris-web/polaris-audit-web/src/{router,api,views,layout}`
