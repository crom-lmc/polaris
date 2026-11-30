# Polaris 埋点配置使用指南

> 面向**配置管理员**与**业务开发**。埋点在**配置中心（北极星典 / settings，前端 5180）**的「埋点配置」菜单里维护，业务服务按 **key** 读取 JSON 值。
>
> 一句话记住：**埋点 = key → JSON 值 → 业务开关 / 阈值 / 分流 / 收件人**。它不记录用户行为，也不是审计日志；它只是业务代码预留的「旋钮」。

![埋点配置](screenshots/54-settings-embedpoints.png)
*图：配置中心「埋点配置」页面。左侧是「业务模块 → 应用 → 模块」树，右侧是埋点列表，行内可查看 / 编辑 / 看历史。*

---

## 目录

- [一、先弄懂：埋点是怎么生效的](#一先弄懂埋点是怎么生效的)
- [二、进入页面与权限](#二进入页面与权限)
- [三、看懂列表](#三看懂列表)
- [四、最常用：改一条已有埋点](#四最常用改一条已有埋点)
- [五、结构化编辑器对照表](#五结构化编辑器对照表)
- [六、已接入埋点清单](#六已接入埋点清单)
- [七、审批分流怎么用](#七审批分流怎么用)
- [八、历史记录与回滚](#八历史记录与回滚)
- [九、开发侧如何接入 / 新增埋点](#九开发侧如何接入--新增埋点)
- [十、避坑清单](#十避坑清单)
- [附录：接口、表与源码](#附录接口表与源码)

---

## 一、先弄懂：埋点是怎么生效的

```text
配置管理员在「埋点配置」改 value（合法 JSON）→ 写 settings.cfg_embed_point
   │
   ├─ EHR / 论坛 / 会议室：SettingsClient.embedPoint(code) → 本地缓存 60 秒 → 最多 60 秒后生效
   └─ 财务 / 合同：EmbedPointApi.get(code) 经 X-Internal-Token 直读 settings → 保存后即时生效
   │
   ▼
业务服务解析 JSON：布尔开关 / 数字阈值 / 枚举 / 组织人员 / 城市政策 …
   │
   ├─ 读不到、JSON 非法、配置中心不可用 → WARN + 业务内置默认值（不会报错给业务）
   └─ 读到 → 按配置执行（审批金额埋点决定 default / senior 模板）
```

三点关键边界：

- **埋点只存值，不存逻辑**。新增一个 key 不会自动产生效果，必须有业务代码按这个 key 读取并判断。
- **值必须是合法 JSON**。布尔写 `true`，数字写 `50000`，字符串写 `"REMIND"`（带引号），数组 `[30,60]`，对象 `{"maxLevel":20}`。页面和后端都会校验，纯文本会被拒绝。
- **页面只改值，不改 key**。key / 应用 / 模块在编辑抽屉里只读；埋点也没有删除接口，内置种子同样只能改值。

与相邻概念的区别：

| 概念 | 在哪配 | 是什么 |
|---|---|---|
| **埋点** `cfg_embed_point` | 埋点配置 | key → JSON 值，业务规则旋钮（本文） |
| **业务点 / 场景** | 审批配置 → 业务点配置 / 业务场景 | 审批单里有哪些字段、哪类单据可审批，见 [审批模块使用指南](APPROVAL-GUIDE.md) |
| **消息规则** `cfg_notice_rule` | 消息配置 | 按事件编码决定「发什么、走哪条渠道」，见 [消息配置使用指南](MESSAGE-CONFIG-GUIDE.md) |
| **审计事件** | 审计中心 | 操作留痕记录，不是配置项，见 [审计中心使用指南](AUDIT-GUIDE.md) |

---

## 二、进入页面与权限

| 项 | 值 |
|---|---|
| 入口 | 北极星典 → 左侧菜单「埋点配置」 |
| 路由 | `/embed-points`（开发端口 5180，生产 `polaris-settings.laimengchao.site`） |
| 查看权限 | `embed:view`（无权限跳 `/no-access`） |
| 编辑权限 | `embed:manage`，控制「编辑」入口；查看、历史记录只需 `embed:view` |
| 页面代码 | `polaris-web/polaris-settings-web/src/views/EmbedPointView.vue` |

菜单对「设置管理员」角色可见；普通员工默认看不到该菜单。演示账号只读，点保存会被网关拦截并提示「演示账户不能进行操作」。

---

## 三、看懂列表

左侧树按**业务模块 → 应用（含「通用」）→ 模块**分组，点节点过滤右侧列表；顶部可按 key / 描述 / 模块模糊搜索。

| 列 | 说明 |
|---|---|
| Key | 业务代码读取用的唯一编码，如 `contract.budget.allow-over`，不可修改 |
| 模块 | 左侧树分组，如「合同管理」「试用期提醒」 |
| 所属应用 | `ehr` / `forum` / `meeting` / `finance` / `contract`；空显示「通用」 |
| 描述 | 埋点用途说明，可修改 |
| 操作 | 编辑（需 `embed:manage`）、查看、历史记录 |

页面**没有「新增配置」和「删除」按钮**。新增埋点是开发工作（改种子 SQL + 业务代码 + 编辑器登记），不是配置操作；原因见[第九节](#九开发侧如何接入--新增埋点)。

---

## 四、最常用：改一条已有埋点

例：把报销高级审批线从 5000 改成 8000。

1. 进入「埋点配置」，搜索 `finance.expense.approval-amount`，或在左侧树点「财务管理」。
2. 点该行「**编辑**」，抽屉按 key 显示对应结构化表单（这里是数字输入框，范围 0~10000000）。
3. 修改数值 → 点「**保存**」。提示「已保存」即写入 `cfg_embed_point`，同时写一条历史快照。
4. 若业务是财务 / 合同：即时生效；若业务是 EHR / 论坛 / 会议室：最多等 60 秒本地缓存过期。
5. 验证：重新打开该行「查看」确认值；需要时按[第八节](#八历史记录与回滚)核对历史。

其他常见修改：

- 停用模拟考勤：搜 `ehr.attendance.mock.enabled` → 编辑 → 关掉开关。
- 调整试用期提醒节点：搜 `ehr.reminder.probation-offsets` → 编辑 → 标签框输入正整数（如 `30`、`7`、`1`），保存时自动去重降序。
- 调整会议室爽约限制：搜 `meeting.booking.no_show_restriction` → 编辑 → 改「统计天数 / 触发次数 / 禁约天数」；次数或禁约天数填 `0` 表示不启用限制。
- 调整城市假期政策：搜 `ehr.leave.city-policy` → 编辑 → 在表格里按城市改婚假天数与计算方式、产假、陪产假；产假 / 陪产假后端强制按自然日。

> 保存后**不需要重启服务**。缓存只有 60 秒且会在业务服务本地自然过期，没有手工刷新入口。

---

## 五、结构化编辑器对照表

每个埋点 key 在页面里绑定一个编辑器（`EmbedPointView.vue` 的 `EDITOR_BY_CODE`），未登记的 key 只能「查看」并提示「暂未提供结构化维护表单」。

| 编辑器 | 适用埋点 | 表单 | 保存后的 value 形态 |
|---|---|---|---|
| `switch` | 开关类（模拟考勤、论坛抽奖 / 兑换） | 开 / 关 | `{"enabled":true}` |
| `number` | 数值类（等级上限、会议室天数、审批金额线等） | 数字输入，按 key 限制范围 | `{"maxLevel":20}` / `{"maxDays":7}` / `50000` |
| `plain` | 财务 / 合同规则（裸值） | 布尔 / 数字 / 枚举 / JSON 文本，按 key 决定 | `false` / `80` / `"REMIND"` / `[30,60,90]` |
| `receiver` | 试用期超期提醒收件人 | 部门多选 + 人员多选 + 直属主管 | `{"orgIds":[],"accountIds":[],"directSupervisor":true}` |
| `roles` | 新开账户默认角色 | 角色编码多选 / 手动输入 | `{"roleCodes":["EMPLOYEE_SELF"]}` |
| `apps` | 新开账户默认应用 | 应用多选 | `{"apps":["sso-center","portal"]}` |
| `offsets` | 到期提醒节点 | 天数标签（回车新增，正整数） | `{"offsets":[30,7,1]}` |
| `orgs` | HR 部门 | 组织节点多选（含下级） | `{"orgIds":["..."]}` |
| `noShowRule` | 会议室爽约限制 | 三个数字输入 | `{"windowDays":90,"threshold":3,"banDays":7}` |
| `cityPolicy` | 城市假期政策 | 按城市表格维护 | `{"北京":{"MARRIAGE":{"days":10,"dayMode":"NATURAL"},"MATERNITY":{"days":158},"PATERNITY":{"days":15}}}` |

注意 **plain 与 number 的差别**：`plain` 保存的是业务服务直接读取的**裸值**（例如 `50000`、`"FIFO"`），`number` / `switch` 等保存的是对象字段（例如 `{"maxDays":7}`）。改之前先看该行的 value 形态，别把裸值改成对象，否则业务读不到会走内置默认值。

---

## 六、已接入埋点清单

以下 key 都有真实业务读取点，改值即可改变行为。默认值来自种子 SQL / 业务内置兜底。

### 6.1 EHR（读取方：`EmbedPointReader` / `SettingsClient`，60 秒缓存）

| Key | 默认 value | 作用 |
|---|---|---|
| `ehr.account.default-roles` | `{"roleCodes":["EMPLOYEE_SELF"]}` | 新开账户自动授予的角色 |
| `ehr.account.default-apps` | `{"apps":["sso-center","portal","ehr","forum","meeting"]}` | 新开账户自动开通的应用 |
| `ehr.probation.reminder.receivers` | 部门 ID 列表 + `directSupervisor:true` | 试用期超期提醒收件人（部门含下级、指定人员、直属主管） |
| `ehr.attendance.mock.enabled` | `{"enabled":true}` | 模拟考勤定时任务开关 |
| `ehr.reminder.probation-offsets` | `{"offsets":[30,7,1]}` | 试用期到期前提醒节点 |
| `ehr.reminder.contract-offsets` | `{"offsets":[30,7,1]}` | 合同到期前提醒节点 |
| `ehr.notice.hr-org-name` | `{"orgIds":[...]}` | HR 部门（含下级），离职 / 减员关号提醒的接收部门 |
| `ehr.leave.city-policy` | 北京 / 西安 / 上海 / 广州四城配置 | 婚假天数与计算方式（自然日 / 工作日）、产假、陪产假天数 |

### 6.2 论坛、会议室（读取方：`SettingsClient`，60 秒缓存）

| Key | 默认 value | 作用 |
|---|---|---|
| `forum.level.max-levels` | `{"maxLevel":20}` | 社区等级数量上限，超过时业务侧报错提示来配置中心调整 |
| `forum.lottery.enabled` | `{"enabled":true}` | 积分抽奖入口开关 |
| `forum.exchange.enabled` | `{"enabled":true}` | 礼品兑换入口开关 |
| `meeting.booking.max_advance_days` | `{"maxDays":7}` | 最多可提前预约天数，`0` = 仅可预约当天 |
| `meeting.booking.no_show_grace_minutes` | `{"graceMinutes":15}` | 未签到自动释放宽限期，`0` = 会议开始即释放 |
| `meeting.booking.max_duration_minutes` | `{"maxMinutes":0}` | 单次预约最长时长，`0` = 不限制（后端上限 1440 分钟） |
| `meeting.booking.no_show_restriction` | `{"windowDays":90,"threshold":3,"banDays":7}` | 爽约限制：统计天数 / 触发次数 / 禁约天数，次数或禁约天数为 `0` 即不启用 |

### 6.3 财务（读取方：`EmbedPointApi` 直读，保存后即时生效）

| Key | 默认 value | 作用 |
|---|---|---|
| `finance.voucher.auto-post` | `false` | 审批通过是否自动生成凭证；默认 false，保留手动过账 |
| `finance.voucher.period-check` | `true` | 是否校验凭证期间（默认拦截） |
| `finance.aging.buckets` | `[30,60,90,180,365]` | 应收账龄分档上界（天）；末档后自动追加开放式「1 年以上」档，按未核销余额统计 |
| `finance.budget.alert-ratio` | `80` | 预算执行率预警线（%），业务侧限制 1~1000 |
| `finance.budget.control-mode` | `"REMIND"` | 预算控制模式：`REMIND` 提醒 / `STRICT` 严格拦截 |
| `finance.expense.approval-amount` | `5000` | 报销金额超过该值走 `finance.expense.senior` 模板 |
| `finance.ar-ap.approval-amount` | `50000` | 应收应付金额超过该值走高级模板 |
| `finance.period.close-day` | `5` | 次月关账日，业务侧限制 1~28 |
| `finance.receivable.writeoff-mode` | `"FIFO"` | 应收核销模式：`FIFO` / `MANUAL` |

### 6.4 合同（读取方：`EmbedPointApi` 直读，保存后即时生效）

| Key | 默认 value | 作用 |
|---|---|---|
| `contract.budget.allow-over` | `false` | 是否允许合同金额超项目预算；**默认 false = 拦截**，true = 放行并留痕 |
| `contract.acceptance.required-before-pay` | `true` | 付款前是否必须完成验收（默认必须） |
| `contract.payment.remind-days` | `7` | 付款到期提前提醒天数，业务侧只认 1~365（页面允许填 0，保存后会被业务回退为 7） |
| `contract.purchase.approval-amount` | `100000` | 采购合同金额超过该值走 `contract.purchase.senior` |
| `contract.payment.approval-amount` | `50000` | 付款计划审批升级线 |
| `contract.receipt.approval-amount` | `50000` | 收款计划审批升级线 |
| `contract.sales.credit-check` | `false` | 销售合同是否做信用额度校验（默认不做，保护存量数据） |
| `contract.change.max-times` | `3` | 合同变更次数上限 |
| `contract.material.code-pattern` | `{"levels":3,"width":2,"serial":6}` | 物料编码的层级 / 分类宽度 / 流水位数；已有编码结构不建议改动 |

---

## 七、审批分流怎么用

埋点在审批里的作用只有**选模板**，不决定「要不要审批」。

```text
单据提交（采购合同 / 付款计划 / 收款计划 / 报销 / 应收应付）
   → 业务金额 > 对应 approval-amount 埋点 ?
        ├─ 是 → 提交到 xxx.senior 模板（多一级审批）
        └─ 否 → 提交到默认模板
   → 无论哪档，都会进审批中心生成审批单
```

操作要点：

1. 改 `contract.purchase.approval-amount` / `contract.payment.approval-amount` / `contract.receipt.approval-amount` / `finance.expense.approval-amount` / `finance.ar-ap.approval-amount` 之一。
2. 阈值比较是**严格大于**：金额等于阈值走普通模板，超过才走 senior。
3. 两档模板的**审批详情字段集必须一致**，差别只在审批线与步骤；页面是 1 列时审批单 `config.sections[].columns` 也必须是 1。
4. **不要把金额埋点当审批开关**。所有相关单据提交后一律进审批中心；金额埋点不能让单据绕过审批。

场景、模板、页面、条件分支的完整配置步骤见 [审批模块使用指南](APPROVAL-GUIDE.md)。

---

## 八、历史记录与回滚

- 每次「保存」都会往 `cfg_embed_point_history` 写一条**保存后的 value 快照**，记录操作人和时间。
- 列表行点「**历史记录**」→ 按时间倒序看快照 → 点「查看」以只读表单展示当时的值。
- 系统**没有一键回滚按钮**：要恢复旧值，从历史里看清原值，回到「编辑」把控件改回同样内容再保存；这次回滚自身也会留下一条新历史。
- 历史只记 value（连同 key / 应用 / 模块 / 描述），不记谁改了哪个字段，排查时按保存时间对照即可。

---

## 九、开发侧如何接入 / 新增埋点

### 1. 业务读取的三种方式

| 方式 | 适用 | 特点 |
|---|---|---|
| `EmbedPointApi.get(code)`（`polaris-settings-client`） | 财务、合同 | 走 `/internal/embed-points/{code}`，`X-Internal-Token` 自动注入；不缓存，改完即时生效；不存在返回 `data=null` |
| `SettingsClient.embedPoint(code)` | EHR、论坛、会议室 | 在 `EmbedPointApi` 之上加 60 秒本地缓存；配置中心故障返回空，调用方走默认值 |
| `EmbedPointReader`（EHR） | EHR | 在 `SettingsClient` 之上封装 `root/text/flag/texts/numbers/longs`，自带 JSON 解析与 fallback |

推荐写法（新业务优先用 `SettingsClient`）：

```java
EmbedPointDTO point = settingsClient.embedPoint("meeting.booking.max_advance_days");
int maxDays = 7; // 内置兜底
if (point != null && point.getValue() != null) {
    JsonNode node = objectMapper.readTree(point.getValue());
    int v = node.path("maxDays").asInt(7);
    if (v >= 0 && v <= 365) maxDays = v;
}
```

规则：

- **一律带内置默认值**，读不到 / 非法 JSON / 字段缺失都回退，不要让配置中心抖动变成业务故障。
- 安全 / 资金相关开关按 **fail-closed** 选默认值：超预算默认拦截（`false`）、付款前验收默认必须（`true`）、凭证期间校验默认开启（`true`）。
- 内部 Feign 必须带 `X-Internal-Token`；`EmbedPointApi` 的 Feign 配置已自动带上，手写 HTTP 时别漏。

### 2. 新增一个埋点的完整清单

1. **种子数据**：在 `polaris-settings-service/src/main/resources/data.sql` 加 `INSERT IGNORE INTO cfg_embed_point`，并在 `polaris-server/deploy/sql/` 新建幂等迁移（生产 `sql.init.mode=never`，只靠 data.sql 不会生效）。雪花 ID、code、app_code、module、name、合法 JSON value、`built_in=1`。
2. **业务代码**：定义 key 常量，读取并解析，补齐内置默认值与合法范围校验；不要复用其他 key 的字段名。
3. **页面登记**：在 `EmbedPointView.vue` 的 `EDITOR_BY_CODE` 里给新 key 指定编辑器；用 `plain` 时同时登记 `PLAIN_KEYS`（控件类型）与 `PLAIN_NUMBER_RANGE` / `PLAIN_ENUM_OPTIONS`（范围 / 枚举）。未登记的 key 页面只能查看。
4. **权限**：沿用 `embed:view` / `embed:manage`，不要为单个埋点新增权限码。
5. **文档**：在本文第六节补 key 说明；若该埋点影响审批分流，同步更新 [审批模块使用指南](APPROVAL-GUIDE.md)。
6. **验证**：本地 / 测试环境改值后走一遍业务动作；EHR / 论坛 / 会议室等 60 秒缓存的链路要等缓存过期再确认。

> 已存在的种子行用 `INSERT IGNORE` 幂等导入：**改 data.sql 里的 value 不会覆盖生产已有值**。生产改值必须走页面编辑，或另写幂等 `UPDATE ... WHERE code=...` 迁移。

---

## 十、避坑清单

1. **改了埋点没反应**：先确认该业务是否真的读这个 key（见第六节），再确认读取路径；EHR / 论坛 / 会议室最多 60 秒缓存，财务 / 合同即时生效。
2. **保存报「埋点值必须是合法的 JSON」**：字符串要加引号写 `"FIFO"`，数字直接写 `5000`，不能写 `REMIND` / `五千` 这类裸文本。
3. **值看起来对但业务用默认值**：结构不匹配。例如 `plain` 埋点要裸值 `50000`，写成 `{"amount":50000}` 业务读不到；`number` 埋点则相反。
4. **想在页面新增埋点**：页面没有新增入口。埋点必须先在种子 SQL 和业务代码中存在，再登记编辑器，流程见[第九节](#九开发侧如何接入--新增埋点)。
5. **想删掉埋点**：没有删除接口，也不建议删。不用的埋点保留即可；业务读不到时会走内置默认值。
6. **把金额埋点当审批开关**：错误。金额埋点只选 default / senior 模板，所有单据仍必须进审批中心。
7. **key 写错 / 想改名**：key 是业务代码约定的契约，页面不可改。改名等于新增埋点，必须同步改代码、种子 SQL 和前端编辑器登记。
8. **生产值没变**：生产 `sql.init.mode=never`，`data.sql` 不会自动重跑；`INSERT IGNORE` 也不覆盖已有行。
9. **改完想立刻全局生效**：没有强制刷新接口。60 秒缓存链路只能等自然过期，或重启对应业务服务。
10. **财务 / 合同埋点被 60 秒缓存误导**：这两个域直接调 `EmbedPointApi.get`，没有 `SettingsClient` 缓存；页面提示中的「缓存约 60 秒」是通用文案，以实际读取路径为准。

---

## 附录：接口、表与源码

**管理端**（经网关 `/api/settings/**`，Bearer + 权限码）：

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/settings/embed-points?keyword=` | `embed:view` |
| PATCH | `/api/settings/embed-points/{id}` | `embed:manage` |
| GET | `/api/settings/embed-points/{id}/histories` | `embed:view` |
| GET | `/api/settings/embed-points/receivers/orgs` | `embed:view` |
| GET | `/api/settings/embed-points/receivers/employees` | `embed:view` |

后端虽保留 `POST /api/settings/embed-points`，但正常流程不通过页面新增埋点，新增按[第九节](#九开发侧如何接入--新增埋点)走开发流程。

**内部读取**（不经网关，`X-Internal-Token`）：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/internal/embed-points/{code}` | 按 key 取单条，不存在时 `data=null` |
| GET | `/internal/embed-points` | 取全部，`SettingsClient` 用它做本地缓存 |

**表**：

| 表 | 说明 |
|---|---|
| `settings.cfg_embed_point` | 埋点主表，`uk_embed_point_code(code, deleted)`，值存 `value` 文本（合法 JSON） |
| `settings.cfg_embed_point_history` | 每次保存后的 value 快照，`idx_embed_history_point(point_id, created_at)` |

**源码**：

- 页面：`polaris-web/polaris-settings-web/src/views/EmbedPointView.vue`、`src/api/embed.ts`
- 服务端：`polaris-server/polaris-settings/.../module/embed/`（`AdminEmbedPointController`、`InternalEmbedPointController`、`EmbedPointServiceImpl`）
- 客户端：`polaris-server/polaris-settings/polaris-settings-client/.../api/EmbedPointApi.java`、`.../support/SettingsClient.java`
- 种子：`polaris-settings-service/src/main/resources/data.sql`；生产迁移见 `polaris-server/deploy/sql/`（`14`、`18`、`30`、`31`、`56`、`65`、`73` 等）
