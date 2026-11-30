# Polaris 接口开放平台使用指南

> 面向**第三方系统对接人**与**平台管理员**。北极星桥（openapi，后端 :9010 / 前端 :5184，独立库 `polaris_openapi`）统一对外暴露平台能力，并托管平台调用外部渠道的凭证。
>
> 一句话记住：**管理员建应用 → 授接口 → 对方换令牌 → 带令牌调 `/api/open/v1/**` → 在「调用日志」排障**。

![开放平台概览](screenshots/08-openapi-dashboard.png)
*图：开放平台概览。*

---

## 目录

- [一、名词先对齐：入站/出站极易搞反](#一名词先对齐入站出站极易搞反)
- [二、管理端页面与权限](#二管理端页面与权限)
- [三、标准接入流程（推荐 token 模式）](#三标准接入流程推荐-token-模式)
- [四、签名模式（可选）](#四签名模式可选)
- [五、现成接口清单](#五现成接口清单)
- [六、出站渠道怎么用](#六出站渠道怎么用)
- [七、日志、统计与排障](#七日志统计与排障)
- [八、错误码](#八错误码)
- [九、避坑清单](#九避坑清单)
- [附录：数据表与源码](#附录数据表与源码)

---

## 一、名词先对齐：入站/出站极易搞反

平台按**数据流向**定义方向，与通常的「谁调用谁」直觉相反：

| 页面显示 | 后端枚举 | 含义 | 例子 |
|---|---|---|---|
| **出站 / 对外提供** | `INBOUND` | 第三方调我们，平台返回数据给对方 | 用友查主数据、查组织人员 |
| **入站 / 调用第三方** | `OUTBOUND` | 我们调第三方，数据回到平台 | 平台发邮件 |

文档和接口编码里的 `inbound.*` 指的是第一种，不要按字面理解成「我方发出请求」。

---

## 二、管理端页面与权限

访问 `polaris-openapi.laimengchao.site`，走统一 SSO（`client_id=openapi`）登录，令牌作用域必须是 `openapi`。

![API 管理](screenshots/09-openapi-endpoints.png)
![对接应用](screenshots/10-openapi-apps.png)

| 路由 | 菜单 | 主要能力 | 关键权限码 |
|---|---|---|---|
| `/dashboard` | 概览 | 调用量/成功率/P95、趋势、失败 TOP、最近异常 | `openapi:dashboard` |
| `/endpoints` | API 管理 | 注册和维护接口目录：编码、方向、方法、路径、目标地址、鉴权方式、权限码、限流、超时、重试、幂等、脱敏规则、启停 | `openapi:endpoint:list/create/edit/toggle/delete` |
| `/apps` | 对接应用 | 建第三方应用、查看/重置密钥、启停、删除 | `openapi:app:create/edit/delete/toggle/secret:reset` |
| `/authz` | 应用授权 | 按接口粒度给应用授权、启停、撤销 | `openapi:app:auth` |
| `/channels` | 出站渠道 | 配置平台调用外部的渠道与凭证（目前邮件 SMTP） | `openapi:channel:list/create/edit/credential/delete` |
| `/logs` | 调用日志 | 按方向/应用/接口/时间/仅失败查询，Trace ID 详情，导出 CSV | `openapi:log:list/detail/export` |
| `/stats` | 统计报表 | 调用量、成功率、耗时分布、失败 TOP、应用/接口排行 | `openapi:stat:view` |
| `/settings` | 平台设置 | 按应用配来源 IP 白名单；全局限流、nonce 窗口、日志脱敏规则 | `openapi:setting:edit` |

> 没有独立的「接口调试台」或「API 文档」页面。调试方式见[第七节](#七日志统计与排障)。

---

## 三、标准接入流程（推荐 token 模式）

### 第 1 步：确认要调用的接口

「API 管理」里找到目标接口，例如 `inbound.master.categories`，确认状态为**启用**、鉴权方式、限流值和所需权限码。种子自带 12 条接口（见[第五节](#五现成接口清单)）。

### 第 2 步：建对接应用

「对接应用」→「新增对接应用」：

- `app_code`：2–64 位小写字母/数字/下划线/中划线，**创建后不可修改**，如 `yonyou`；
- 名称、baseUrl、redirectUri、备注按需填；
- 提交后**立即复制返回的明文密钥**（`app_secret_plain`）；之后可在密钥抽屉里再次查看，怀疑泄露就点「重置密钥」（旧密钥立即失效）。

> 这里只放**外部对接应用**（用友、金蝶等）。Polaris 内部系统不在此列。

### 第 3 步：给应用授接口

「应用授权」→「新增授权」→ 选刚建的应用 → 勾选允许调用的接口 →「确认授权」。

- 授权粒度是**一行一个接口**（唯一键 `(app_code, api_code)`）；
- 只有被授权的接口编码才会写进令牌的 `perms`，没授权的接口调用返回 9005；
- 授权可单条启停，第三方**下次换票生效**；删除授权前必须先停用。

### 第 4 步（可选）：限制来源 IP

「平台设置」→ 选该应用配 IP 白名单；不配则回退全局 `ip.whitelist`，全局也为空表示不限制。白名单对换票和所有 v1 接口都生效，对管理端/出站/SSO/actuator 不生效。

### 第 5 步：第三方换令牌

```bash
curl -X POST 'https://polaris-openapi.laimengchao.site/api/open/token?app_code=yonyou&app_secret=<明文密钥>'
```

返回：

```json
{ "access_token": "eyJ...", "token_type": "Bearer", "expires_in": 3600 }
```

- 令牌由 sso-auth 用 RS256 私钥签发（openapi **不自建签发体系**），`purpose=client_app`，`perms` 是授权接口编码列表；
- 有效期由 `OPENAPI_TOKEN_TTL_SECONDS` 控制，默认 3600 秒；
- **没有 refresh token**，过期用同样凭据重新换票。

### 第 6 步：调用业务接口

```bash
curl -H 'Authorization: Bearer <access_token>' \
  'https://polaris-openapi.laimengchao.site/api/open/v1/master/categories'
```

服务端依次检查：接口存在且启用 → `perms` 命中 → IP 白名单 → 限流 → 签名/nonce（若用签名模式）→ 经内部接口取数 → 写 `api_call_log`（请求/响应脱敏）→ 返回结果。

### 第 7 步：排障

见[第七节](#七日志统计与排障)。

---

## 四、签名模式（可选）

不换令牌，每次请求带四个头：

| 头 | 含义 |
|---|---|
| `X-App-Code` | 应用编码 |
| `X-Timestamp` | 秒级 Unix 时间戳 |
| `X-Nonce` | 随机唯一串 |
| `X-Signature` | 十六进制 HMAC-SHA256 签名 |

签名串拼接规则（源码事实）：

```text
content    = HTTP方法 + "\n" + requestURI + "\n" + 原始body
canonical  = timestamp + "\n" + nonce + "\n" + content
signature  = Hex( HMAC_SHA256(appSecret, canonical) )
```

GET 无 body 时最后一段为空串。时间戳偏差超过 `openapi.signature-tolerance-seconds`（默认 300 秒）报 9003；nonce 在 `nonce.ttl.seconds` 窗口内重复报 9004。

> ⚠️ **签名模式和 token 模式是两套独立凭证，不要混用**：
>
> | | token 模式 | 签名模式 |
> |---|---|---|
> | 密钥来源 | 开放平台 `api_client_app.app_secret_plain`（管理端「对接应用」里拿到） | 账号中心 `sso_application.app_secret` |
> | 权限来源 | 开放平台「应用授权」表 | 账号中心域下 `inbound:` / `outbound:` 权限码 |
>
> 只在开放平台建了应用、没在账号中心同步登记，签名模式会校验失败。第三方对接**优先用 token 模式**。

---

## 五、现成接口清单

种子自带 12 条（编码 → 路径）：

| 接口编码 | 方法与路径 |
|---|---|
| `inbound.master.categories` | GET `/api/open/v1/master/categories` |
| `inbound.master.items` | GET `/api/open/v1/master/{type}/items` |
| `inbound.dict.items` | GET `/api/open/v1/dict/{typeCode}/items` |
| `inbound.dict.batch` | POST `/api/open/v1/dict/batch` |
| `inbound.employee.active` | GET `/api/open/v1/employees/active`（手机号/邮箱按脱敏规则打码） |
| `inbound.org.tree` | GET `/api/open/v1/orgs/tree` |
| `inbound.org.employees` | GET `/api/open/v1/orgs/{id}/employees` |
| `inbound.file.upload` | POST `/api/open/v1/file/upload`（body 内联 base64 content） |
| `inbound.file.meta` | GET `/api/open/v1/file/{id}/meta` |
| `inbound.file.download` | GET `/api/open/v1/file/{id}/download?purpose=&expiresSeconds=` |
| `inbound.file.delete` | POST `/api/open/v1/file/{id}/delete` |
| `outbound.email.send` | POST `/api/open/v1/outbound/email/send`（内部令牌调用，非幂等，重试降为 0） |

需要新接口时：先在「API 管理」注册，再给应用授权，**业务代码不需改动即可走通用转发**（目标地址指向内部 `/internal/**`）；若需要新取数逻辑，则要开发对应 Controller。

---

## 六、出站渠道怎么用

「出站渠道」维护平台调外部系统的目标地址与凭证：

1. 新增渠道：渠道编码（唯一，保存后不可改）、名称、基础地址、鉴权方式、超时、重试次数、允许的应用（逗号分隔，空=不限）、非敏感 `auth_config` JSON、状态。
2. 「维护凭证」：提交用户名/口令等敏感项，后端用 AES-GCM 加密（`OPENAPI_CHANNEL_KEY`），**明文不入库、不回显**；已有字段以 `******` 展示。
3. 调用方（平台内部服务）用 `X-Internal-Token` 调 `POST /api/open/outbound/{channel}/send`，可选 `X-Internal-App` 标识来源。
4. 目前实际落地的出站渠道只有邮件 SMTP；`channel_code != email` 时按约定使用 `outbound.{channel}.send` 接口编码，需要目录里有对应接口且启用。

非幂等接口（如邮件）自动把重试次数降为 0，避免重复投递。

---

## 七、日志、统计与排障

![调用日志](screenshots/13-openapi-logs.png)
![统计报表](screenshots/14-openapi-stats.png)

- 「调用日志」按方向、应用、API、渠道、时间范围、仅失败筛选；点开一行看 **Trace ID**、HTTP 状态、业务码、耗时、客户端 IP、脱敏后的请求参数与响应结果、错误信息。
- 导出：按当前筛选条件导出 `openapi-call-log.csv`（UTF-8 BOM，Excel 不乱码）。
- 「统计报表」看总量、成功率、平均/P95 耗时、失败 TOP、应用与接口排行、耗时分布。
- 没有专门的调试台：直接用 curl / Postman 调接口，拿返回的 `bizCode` 对照[错误码](#八错误码)，再到调用日志按 Trace ID 查详细报文。第三方请求头里的 `X-Trace-Id` 会被沿用，便于跨系统定位。

---

## 八、错误码

| 码 | HTTP | 含义 |
|---:|---:|---|
| 9001 | 401 | 令牌无效 |
| 9002 | 401 | 签名失败 |
| 9003 | 401 | 签名过期（时间戳超窗口） |
| 9004 | 403 | 检测到重放（nonce 重复） |
| 9005 | 403 | 无权限（接口未授权或权限码不匹配） |
| 9006 | 404 | 接口不存在或已停用 |
| 9007 | 429 | 限流 |
| 9008 | 502 | 下游失败 |
| 9009 | — | 配置错误 |
| 9010 | 404 | 渠道不存在 |
| 9011 | 403 | 应用无权使用该渠道 |
| 9012 | — | 凭证缺失 |
| 9013 | 502 | 出站失败 |
| 9014 | 503 | 熔断中 |
| 9015 | — | 内部令牌无效 |
| 9016 | 403 | IP 不在白名单 |
| 9017 | 504 | 超时 |

---

## 九、避坑清单

1. **出站/入站方向反了**：按数据流向理解，页面「出站」= 第三方调我们（`INBOUND`）。
2. **用错密钥**：token 模式的密钥来自「对接应用」，签名模式的密钥来自账号中心应用登记，二者不通。
3. **启用状态的接口不能删除**：先停用再删；仍有接口授权的应用不能删除，要先去「应用授权」撤销全部授权；有授权时应用编码不可改。
4. **授权停用后仍能用**：令牌里 `perms` 是换票时快照的，停授权后第三方**下次换票**才生效；要立即断供就停用接口或应用。
5. **明文密钥存库**：`app_secret_plain` 为运维交接而存，管理端可直接查看；泄露后立即重置，限制有查看权限的人。
6. **限流维度**：`应用 + 接口 + 分钟`，全局 `global.rate.limit` 与接口级取更严格者；Redis 不可用时降级为进程内窗口（多实例不完整）。
7. **IP 白名单**：取 `X-Forwarded-For` 首段 / `X-Real-IP` / 远端地址；经 Nginx 时确保正确透传，否则会误判来源。
8. **不要直连 9010**：管理端身份由网关注入的头构造，服务自身不验签。必须经网关 9080 / 域名访问，且 9010 只允许内网可达。
9. **令牌过期**：无 refresh token，第三方系统要实现自动重新换票。
10. **生产密钥**：`openapi.token-secret` 少于 32 字节服务拒绝启动；`SSO_OPENAPI_APP_SECRET`、`OPENAPI_CHANNEL_KEY`、`SSO_INTERNAL_TOKEN` 等必须通过环境变量或 Nacos 注入。

---

## 附录：数据表与源码

| 表 | 用途 |
|---|---|
| `api_open_endpoint` | 接口目录（编码、方向、方法、路径、目标地址、限流、权限码、状态） |
| `api_client_app` | 对接应用（密钥摘要 + 明文列、状态、回调地址） |
| `api_client_app_permission` | 应用-接口授权，唯一键 `(app_code, api_code)` |
| `api_outbound_channel` | 出站渠道与加密凭证 |
| `api_call_log` | 脱敏调用日志与 Trace ID |
| `api_open_setting` | 平台 K-V 设置（IP 白名单、全局限流、nonce TTL、脱敏规则） |

- 建表/种子：`polaris-server/polaris-openapi/polaris-openapi-service/src/main/resources/{schema.sql,data.sql}`
- 第三方接口：`.../module/inbound/controller/OpenapiController.java`
- 鉴权过滤器：`.../security/OpenapiAuthFilter.java`
- 授权与限流：`.../module/authz/`、`.../security/ApiPermissionChecker.java`、`RateLimiter.java`
- 管理端：`.../module/{app,authz,endpoint,channel,log,setting}/controller/*AdminController.java`
- 网关路由：`polaris-server/polaris-sso/polaris-sso-gateway/src/main/resources/application.yml`（`Path=/api/open/**`）
- 前端：`polaris-web/polaris-openapi-web/src/{router,api,views,layout}`
