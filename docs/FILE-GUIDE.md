# Polaris 文件服务与附件使用指南

> 面向**运维管理员**与**业务开发**。北极星云（file，后端 :9011 / 前端 :5185，独立库 `polaris_file`）是全平台附件、图片、合同、档案的统一存储与访问入口。
>
> 一句话记住：**业务表只存 `file_id`，预览/下载链接每次由服务端现签**；上传走业务自己的代理接口，浏览器不直连文件服务内部接口。

![文件概览](screenshots/81-file-overview.png)
![文件管理](screenshots/82-file-files.png)

---

## 目录

- [一、管理端能做什么](#一管理端能做什么)
- [二、先配存储策略，再上传](#二先配存储策略再上传)
- [三、上传、预览、下载、分享全流程](#三上传预览下载分享全流程)
- [四、业务系统怎么接入附件](#四业务系统怎么接入附件)
- [五、可见性、签名 URL 与水印](#五可见性签名-url-与水印)
- [六、配额、生命周期与回收站](#六配额生命周期与回收站)
- [七、常见问题与限制](#七常见问题与限制)
- [附录：接口与表](#附录接口与表)

---

## 一、管理端能做什么

访问 `polaris-file.laimengchao.site`，走 SSO（`client_id=file`）登录。

| 路由 | 菜单 | 能力 | 前端权限码 |
|---|---|---|---|
| `/overview` | 概览 | 文件总数/今日新增、公开私有占比、占用空间、近 5 天上传统计（可打开抽屉自选日期）、按策略分布、最近上传；趋势按**日期倒序**展示，结束日期截止今天，不允许选未来日期 | `file:overview` |
| `/files` | 文件管理 | 分页筛选、上传、预览、下载、分享、删除；>5MB 自动分片 | `file:files` |
| `/recycle` | 回收站 | 软删文件列表，恢复 / 彻底删除 | `file:files` |
| `/shares` | 分享管理 | 分享链接、提取码、有效期、访问次数，撤销 | `file:download` |
| `/policy` | 存储策略 | 按 `bizType` 配大小上限、扩展名白名单、默认可见性、强制私有、配额、生命周期、启停 | `file:policy` |
| `/attachment-setting` | 附件设置 | 水印（内容模板、字号/颜色/透明度、旋转、平铺/居中、作用类型、生效环节）与 7 项全局设置 | `file:attachment-setting` |

后端按钮级权限码：`file:overview:view`、`file:list`、`file:upload`、`file:download`、`file:delete`、`file:policy:list/edit`、`file:watermark:view/edit`。默认角色 `FILE_ADMIN` 全量、`FILE_VIEWER` 只读。

---

## 二、先配存储策略，再上传

**任何业务类型上传前，必须先在「存储策略」里有对应策略且为启用状态**，否则上传报 `8102（策略不存在）`。

策略字段：

| 字段 | 含义 |
|---|---|
| `bizType` | 业务类型唯一编码，正则 `^[a-z][a-z0-9_]{1,63}$`，保存后用于上传时选择 |
| `maxSizeMb` | 单文件上限，超限报 8103 |
| `allowedExt` | 逗号分隔扩展名白名单（空=不限），大小写不敏感，超限报 8104 |
| `defaultVisibility` | `PUBLIC` / `PRIVATE` |
| `forcePrivate` | 勾选后无论上传时选什么，一律强制 PRIVATE |
| `quotaGb` | 该业务类型总配额（0=不限），超限报 8122 |
| `ttlDays` | 生命周期（0=永久），到期自动软删进回收站 |
| `enabled` | 停用后该类型不能上传 |

种子策略（9 条）：

| bizType | 上限 | 默认可见性 |
|---|---:|---|
| `ehr_attachment` | 20MB | PRIVATE（强制） |
| `cms_media` | 50MB | PUBLIC |
| `forum_post` | 10MB | PUBLIC |
| `openapi_export` | 30MB | PRIVATE（强制） |
| `notice_attachment` | 20MB | PRIVATE（强制） |
| `announcement_attachment` | 20MB | PRIVATE（强制） |
| `meeting_room_image` | 20MB | PRIVATE（强制） |
| `finance_expense_attachment` | 20MB | PRIVATE（强制） |
| `contract_attachment` | 20MB | PRIVATE（强制） |

新增策略后即可在上传时选择，**不需要改代码或重启服务**。

---

## 三、上传、预览、下载、分享全流程

### 1. 上传

在「文件管理」点「上传」：选业务类型（来自策略）→ 选可见性 → 可填 ownerType / ownerId → 选文件。

- 小文件（≤5MB）直接 base64 上传：`POST /api/file/admin/files/upload`；
- 大文件（>5MB）前端自动分片：`init → 逐片 part → complete`，单片默认 5MB；
- 服务端按 `sha256 + size + NORMAL` 查重，命中则**秒传**（复用物理文件，只插一条元数据，列表显示秒传标记）；
- 落盘路径：`{storage-root}/yyyy/MM/dd/{32位UUID}{后缀}`，默认 `./data/files`，有路径穿越防护。

> base64 内联会让请求体约增大 1/3；生产 Nginx file 站点 `client_max_body_size 100m`，其它站点 20m。

### 2. 预览

列表点「预览」→ 服务端返回 mode：

| mode | 前端表现 |
|---|---|
| IMAGE | `<img>` + 服务端/前端水印 |
| PDF | `<iframe>` 内嵌，前端叠水印层 |
| TEXT | `<pre>` 读文本 |
| UNSUPPORTED | 提示下载 |

关闭 `preview.enabled` 或文件超过 `preview.maxSizeMb`（种子 50）会强制 UNSUPPORTED。图片缩略图 `thumbUrl = url + "&w=<edge>"`，默认最大边 320。

PDF 能在业务详情里内嵌，依赖生产 Nginx 片段 `deploy/nginx/polaris-file-view-frame.inc`：去掉上游 `X-Frame-Options: DENY`，改为 `SAMEORIGIN` + `frame-ancestors 'self'`。**片段必须在 file 站点 server 块 include 且 `proxy_pass` 指向正确的网关**，否则 iframe 空白。

### 3. 下载

`POST /api/file/admin/files/{id}/sign` 传 `{purpose:"DOWNLOAD", expiresSeconds:...}` → 浏览器打开签名 URL → `/api/file/secure/download` 校验签名 → 按水印配置烧录 → `Content-Disposition: attachment` 下载。

### 4. 分享

文件行点「分享」→ 设置提取码（默认随机 6 位）、有效期小时、查看次数上限 → 得到 `{站点}/share/access?code=...`。对方打开匿名页输入提取码即可预览/下载；提取码只在创建时显示一次，可在「分享管理」撤销。

---

## 四、业务系统怎么接入附件

### 1. 前端：共享组件 `AttachmentUpload.vue`

路径：`polaris-web/_shared/components/AttachmentUpload.vue`。**组件不绑定任何应用 API**，上传函数由调用方注入：

```vue
<AttachmentUpload
  v-model="form.fileIds"
  label="凭证附件"
  :upload="uploadVoucherAttachment"
  :max-count="9"
  :max-size-mb="20"
/>
```

| prop | 默认 | 说明 |
|---|---|---|
| `modelValue` | `[]` | file_id 字符串数组，`v-model` |
| `upload` | 必填 | `(file: File) => Promise<{fileId, url?}>`，调用方注入业务代理上传函数 |
| `label` / `buttonText` / `hint` | — | 展示文案与 title 提示 |
| `accept` | jpg/jpeg/png/pdf/ofd/doc/docx/xls/xlsx/zip | 文件选择过滤 |
| `maxCount` / `maxSizeMb` | 9 / 20 | 前端自检 |
| `required` / `readonly` | false | 必填、只读态 |
| `initialUrls` | `[]` | 详情态签名 URL，按索引与 `modelValue` 一一对应 |

事件：`update:modelValue`（file_id 数组）、`error`（上传失败消息，UI 提示交给调用方）。

只读展示用 `AttachmentLinks.vue`，接收 `links: {fileId, name, url}[]`，由调用方从后端返回的 `attachmentUrls` 传入。

### 2. 后端：业务代理上传 + 只存 file_id

业务侧提供自己的上传接口（带业务权限码），内部转调 FileApi。实例：

| 业务 | 前端上传函数 | 后端代理 | `bizType` |
|---|---|---|---|
| 财务凭证 | `uploadVoucherAttachment` | `POST /api/finance/files/voucher/upload` | `finance_expense_attachment` |
| 合同（计划/合同/验收/付款计划） | `uploadContractAttachment(file, owner)` | `POST /api/contract/files/*/upload` | `contract_attachment` |
| EHR 员工附件 | 各业务上传入口 | `AttachmentServiceImpl` | `ehr_attachment` |
| 公告附件 | 公告编辑页 | `AnnouncementAttachmentServiceImpl` | `announcement_attachment` |
| 站内消息附件 | 消息发送时 | `NoticeAttachmentServiceImpl` | `notice_attachment` |
| CMS 媒体 / 论坛附件 | 媒体库 / 发帖 | `MediaServiceImpl` / `AttachmentServiceImpl` | `cms_media` / `forum_post` |

后端约定：

- 引入 `polaris-file-client`，注入 `FileApi`（自动带 `X-Internal-Token`）；
- 业务表只存 `file_ids`（逗号分隔字符串）或单列 `file_id`，**不存 URL**；
- 详情查询时逐条 `fileApi.sign(id, VIEW, 900)` 生成 `attachmentUrls`，返回给前端；15 分钟过期后重新打开详情即重签；
- 签名失败只记日志，不影响单据主流程。

`FileApi` 主要方法：

```java
R<FileMeta>          upload(FileUploadRequest req);
R<FileMeta>          meta(String id);
R<List<FileMeta>>    metas(String ids);              // 逗号分隔
R<SignUrlResult>     sign(String id, SignUrlRequest req);
R<String>            content(String id);             // base64
R<String>            watermarkedContent(WatermarkContentRequest req);
R<Void>              delete(String id);
R<Void>              registerAlias(FileAliasRequest req);
```

### 3. 审批详情里的附件

审批单表单快照里存 `file_ids`，`ApprovalAttachmentSigner` 会把它们转成 `AttachmentLink[]`（取元数据 + 现签 VIEW URL），各应用的 `ApprovalDetailDrawer.vue` 用 `AttachmentLinks` 渲染。签名失败降级为不可点，**不会拖垮详情接口**。

---

## 五、可见性、签名 URL 与水印

### 签名 URL

```text
{站点}/api/file/{public/view | secure/download}
  ?id={fileId}&expires={epoch秒}&purpose={VIEW|DOWNLOAD}&sign={Base64URL(HMAC-SHA256("id:purpose:expiresAt"))}
```

- 签名串 `id:purpose:expiresAt`，密钥 `FILE_SIGN_SECRET`（生产必须覆盖默认值）；
- `expiresSeconds` 为空/≤0 时取 `sign.ttlSeconds`（种子 300 秒），最大 86400 秒；
- `purpose` 与端点强绑定：VIEW 签名只能用于 `/public/view`，DOWNLOAD 签名只能用于 `/secure/download`；
- **PUBLIC 与 PRIVATE 的读取都需要签名**，区别在于用途和响应头（内联 vs 附件下载），不要理解成 PUBLIC 可以无签名直链。

### 水印

「附件设置」按 `bizType` 配水印：

- 内容模板支持 `{username}` `{date}` `{userId}` `{ip}` `{filename}` `{app}`；
- 字号 12–72、颜色、透明度、旋转 -90~0、TILE/CENTER 布局、平铺间距；
- 作用类型 IMAGE / SVG / PDF / DOCX / XLSX / PPTX；生效环节 VIEW / SHARE / DOWNLOAD；
- 图片/SVG 在 `/public/view` 服务端叠加；PDF 前端叠层；DOCX/XLSX/PPTX 和下载走 `/secure/download` 或 `fileApi.watermarkedContent` 烧录；
- 老版 `.doc/.xls/.ppt` 不支持烧录。

其它全局设置：`preview.enabled`、`preview.maxSizeMb`、`thumbnail.maxEdge`、`dedup.enabled`、`sign.ttlSeconds`、`audit.download`、`recycle.keepDays`。

---

## 六、配额、生命周期与回收站

- `quota_gb` 按 `bizType` 汇总 NORMAL 状态字节数；秒传复用不占配额；超限报 8122。
- `ttl_days` 由每天 4 点的 `FileLifecycleTask` 把超期文件软删进回收站。
- 回收站「恢复」校验物理文件仍存在；「彻底删除」先查 `storage_path` 引用计数，被秒传复用时只删元数据、保留字节。
- `recycle.keepDays`（种子 30 天，0=永不清理）到期物理删除，不可恢复。
- 分片上传会话 TTL 24 小时，服务重启即丢失；`MultipartCleanupTask` 每天 3 点清理残留分片。

---

## 七、常见问题与限制

| 现象 | 原因 / 处理 |
|---|---|
| 上传报 8102 | 该 `bizType` 没有启用的存储策略，去「存储策略」新增或启用 |
| 上传报 8103 / 8104 | 超过策略大小上限 / 扩展名不在白名单 |
| 上传报 8122 | 业务类型配额用完，调大 `quotaGb` 或清理文件 |
| 上传趋势出现未来日期 | 历史造数把业务单据日期当成附件上传时间；`109-fix-file-upload-future-dates.sql` 已把未来时间截到执行当天，104 等造数脚本也改为 `LEAST(业务时间, NOW())`。趋势查询本身也截止今天 |
| PDF 在 iframe 里空白 | Nginx 未 include `polaris-file-view-frame.inc`，或 `proxy_pass` 指错网关 |
| 下载链接打不开 | 签名过期（默认 300 秒）或 purpose 串用；重新点「下载」现签 |
| 看不到缩略图 | `thumbnail.maxEdge` 设置或图片格式不在 `isRasterImage` 范围（SVG 无缩略图） |
| 前端附件上传按钮不显示 | 业务侧 `store.can('contract:*:attachment:upload')` 等独立按钮权限未授权，不能用新增/编辑权限代替 |
| 大文件重传很慢 | 前端未调 `/multipart/{uploadId}/status`，断点续传尚未实现，会重新上传全部分片 |
| 匿名访问 | 只有签名 URL 与分享码路径可匿名；管理端 `/api/file/admin/**` 必须是 file 应用令牌 |
| blog 图片 | blog 已独立部署，图片在 106 `/opt/polaris/uploads/blog/`，**不参与统一文件服务** |

---

## 附录：接口与表

**管理端**（经网关，Bearer + 权限码）：

| 方法 | 路径 |
|---|---|
| GET | `/api/file/admin/overview`、`/api/file/admin/overview/trend` |
| GET | `/api/file/admin/files`、`/api/file/admin/recycle` |
| POST | `/api/file/admin/files/upload`、`/api/file/admin/multipart/init`、`/api/file/admin/multipart/{uploadId}/part/{index}`、`/api/file/admin/multipart/{uploadId}/complete` |
| POST | `/api/file/admin/files/{id}/sign` |
| GET | `/api/file/admin/files/{id}/preview` |
| DELETE / POST | `/api/file/admin/files/{id}`（软删）、`/restore`、`/purge` |
| GET / PUT | `/api/file/admin/policies` |
| GET / POST / DELETE | `/api/file/admin/watermarks` |
| GET / PUT | `/api/file/admin/settings` |
| GET / POST / DELETE | `/api/file/admin/shares` |

**公开/内部**：

- 匿名：`GET /api/file/public/view`、`GET /api/file/secure/download`、`GET /api/file/share/info`、`GET /api/file/share/access`
- 服务间（X-Internal-Token）：`/internal/files/**`（upload/meta/metas/sign/content/watermarked-content/delete/alias/register）

**表**：`file_object`、`file_share`、`file_storage_policy`、`file_watermark_config`、`file_attachment_setting`、`file_alias`。

- 建表/种子：`polaris-server/polaris-file/polaris-file-service/src/main/resources/{schema.sql,data.sql}`
- Feign 契约：`polaris-server/polaris-file/polaris-file-client/src/main/java/.../api/FileApi.java`
- 共享组件：`polaris-web/_shared/components/{AttachmentUpload.vue,AttachmentLinks.vue}`
- 前端：`polaris-web/polaris-file-web/src/{router,api,views,layout}`
