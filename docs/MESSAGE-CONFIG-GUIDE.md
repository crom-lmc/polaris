# Polaris 消息配置使用指南

> 面向**配置管理员**与**业务开发**。消息配置在**配置中心（北极星典 / settings，前端 5180）**的「消息配置」菜单里维护，业务系统只需要按**事件编码**触发，不需要自己写标题、正文或落库逻辑。
>
> 一句话记住：**消息配置 = 事件编码 → 模板 + 渠道 + 开关**；谁收到消息由触发方决定，消息长什么样由这张表决定。

![消息配置](screenshots/53-settings-notices.png)
*图：配置中心「消息配置」页面。左侧是业务模块树，右侧是事件规则列表，行内可直接切换开关。*

---

## 目录

- [一、先弄懂：消息是怎么发出去的](#一先弄懂消息是怎么发出去的)
- [二、进入页面与权限](#二进入页面与权限)
- [三、看懂规则列表](#三看懂规则列表)
- [四、最常用：改一条已有规则](#四最常用改一条已有规则)
- [五、新增一条规则](#五新增一条规则)
- [六、模板变量怎么写](#六模板变量怎么写)
- [七、已接入的事件编码清单](#七已接入的事件编码清单)
- [八、接收人从哪来](#八接收人从哪来)
- [九、用户在哪里看到消息](#九用户在哪里看到消息)
- [十、开发侧如何接入](#十开发侧如何接入)
- [十一、避坑清单](#十一避坑清单)
- [附录：接口清单](#附录接口清单)

---

## 一、先弄懂：消息是怎么发出去的

```text
业务动作（审批通过 / 会议邀请 / 面试安排 / 任务报警 …）
   │  调用 NoticeApi.send(code, accountId, vars)
   ▼
settings 查 cfg_notice_rule  ←—— 就是「消息配置」页面维护的规则
   │  规则不存在 / enabled=0 → 直接跳过，不发送
   ▼
渲染 titleTpl / contentTpl 中的 {变量} → 落 notice_message
   │
   ├─ channel=1 → Web 待办（右上角铃铛「待办提醒」）
   ├─ channel=2 → Web 消息（右上角铃铛「通知中心」）
   └─ email=1  → 同时发邮件（SMTP 未配置则自动跳过）
```

关键点：

- **一个事件编码一条规则**，编码唯一（`uk_notice_rule_code(code, deleted)`）。
- 渠道只有三种：**Web 待办、Web 消息、邮件**。没有短信、没有 WebSocket、没有企微/钉钉推送。
- Web 待办与 Web 消息由 `channel` 字段**二选一**，互斥；邮件是独立叠加开关。
- 消息正文落 `settings.notice_message`；附件落 `settings.notice_attachment`，走统一文件服务（`bizType=notice_attachment`，强制私有）。
- 消息发出后**改模板只影响后续消息**，不会回填已发出去的消息。

---

## 二、进入页面与权限

| 项 | 值 |
|---|---|
| 入口 | 北极星典 → 左侧菜单「消息配置」（铃铛图标） |
| 路由 | `/notices`（开发端口 5180，生产 `polaris-settings.laimengchao.site`） |
| 查看权限 | `notice:view`（无权限跳 `/no-access`） |
| 增删改权限 | `notice:manage`，控制「新增配置 / 编辑 / 删除 / 行内开关」 |
| 页面代码 | `polaris-web/polaris-settings-web/src/views/NoticeConfigView.vue` |

默认员工自助角色 `EMPLOYEE_SELF` 有 `notice:view`（能看到别人的消息是另一回事，用户只能看自己的），但**没有** `notice:manage`；要给配置管理员单独授权。

---

## 三、看懂规则列表

左侧三级树：**业务模块 → 应用 → 模块**，用于过滤右侧列表；顶部可按模块 / 描述 / 事件编码搜索。

| 列 | 字段 | 说明 |
|---|---|---|
| 模块 | `module` | 如「审批中心」「招聘管理」，仅用于分组和展示 |
| 描述 | `name` | 如「审批通过通知发起人」 |
| 推送内容 | `titleTpl` / `contentTpl` | 第一行标题模板，第二行内容模板 |
| Web 待办 | `channel=1` | 行内开关；打开后站内方式切为待办 |
| Web 消息 | `channel=2` | 行内开关；与待办互斥 |
| 邮件 | `email=1` | 行内开关；叠加发送 |
| 应用 | `appCode` | 空显示「通用」，用于左侧树分组 |
| 启用 | `enabled=1` | 行内开关；关掉后该编码**一律不发** |
| 操作 | — | 编辑；内置规则不可删除，只能停用 |

行内「内置」标记表示 `built_in=1` 的种子规则：删除按钮不可用，提示「内置配置不可删除，停用即可」。

---

## 四、最常用：改一条已有规则

例：让「审批通过通知发起人」同时发邮件。

1. 进入「消息配置」，在搜索框输入 `approval.approved` 或直接点左侧树「审批中心」。
2. 找到目标行，打开行内「**邮件**」开关 → 弹窗确认 → 提示「已保存」，立即生效。
3. 若要改文案，点「**编辑**」→ 修改标题模板/内容模板 → 确定。
4. 若要临时停掉某类消息（例如系统演练期间不打扰用户），关闭「**启用**」开关即可；不要删除内置规则。

> 改完不需要重启服务，也不需要改业务代码。下一次该编码被触发时按新规则渲染。

---

## 五、新增一条规则

点「**新增配置**」（需 `notice:manage`），逐项填写：

| 字段 | 必填 | 规则 / 示例 |
|---|:---:|---|
| 事件编码 `code` | ✅ | `^[a-z][a-z0-9._-]{1,63}$`，小写字母开头，2–64 位。例：`oa.leave.apply`。**保存后不可修改** |
| 模块 `module` | — | 如「行政办公」，决定左侧树分组 |
| 归属应用 `appCode` | — | 下拉选自应用注册表；不选 = 通用 |
| 配置描述 `name` | ✅ | 如「请假申请待办通知审批人」 |
| 标题模板 `titleTpl` | — | 如 `请假申请：{title}`，上限 200 字 |
| 内容模板 `contentTpl` | — | 如 `{applicantName} 提交了请假单 {bizNo}，请审批`，上限 500 字 |
| 站内方式 `channel` | ✅ | `Web 待办`（1）或 `Web 消息`（2），二选一，默认 2 |
| 同时发邮件 `email` | — | 默认关 |
| 启用 `enabled` | ✅ | 默认开；关掉等于规则不生效 |

**新增规则只是登记了「怎么发」，还必须有代码按这个编码调用发送接口才会真的发出去。** 如果新增后一直没消息，先确认业务侧是否接入（见[第十节](#十开发侧如何接入)）。

---

## 六、模板变量怎么写

变量写法是 `{key}`，值由调用方在 `vars` 里传入：

- 传了 → 替换成真实值；
- 没传 → 渲染为**空字符串**；
- 模板里写了但调用方根本不认识的变量（如 `{foo}`）→ 被正则抹掉，不会原样展示给用户。

页面提示的常用变量：

| 变量 | 含义 | 典型来源 |
|---|---|---|
| `{bizName}` | 业务名称 | 审批场景名，如「费用报销」 |
| `{title}` | 单据标题 | 审批单标题 |
| `{bizNo}` | 业务单号 | 报销单号 / 合同编号 / 预约单号 |
| `{applicantName}` | 发起人姓名 | 申请人 |
| `{opinion}` | 审批意见 | 通过/驳回时填写 |

各业务还有自己的变量，实际以调用方传入为准：

| 业务 | 可用变量举例 |
|---|---|
| 面试安排 | `{candidateName}` `{position}` `{roundNo}` `{time}` |
| 工作日历维护 | `{year}` |
| 会议室预约 | `{inviterName}` `{roomName}` `{location}` `{startTime}` `{endTime}` `{bookingNo}` `{attendeeCount}` `{link}` |
| 审批节点 | `{stepName}` |
| 调度报警 | `{jobName}` `{employeeName}` |

**要让某个变量有值，必须业务方在调用 `NoticeApi` 时把它放进 `vars`。** 只改模板不会凭空产生变量。

---

## 七、已接入的事件编码清单

以下编码已有真实调用点，改这些规则即可改变对应消息：

| 编码 | 触发时机 | 接收人 | 默认渠道 |
|---|---|---|---|
| `approval.task` | 新审批待办生成 | 当前审批人 | Web 待办 |
| `approval.approved` | 审批通过 | 发起人 | Web 消息 |
| `approval.rejected` | 审批驳回 | 发起人 | Web 消息 |
| `approval.urge` | 审批催办 | 当前审批人 | Web 消息（强制，不造待办） |
| `approval.sla` | 审批节点超时 | 当前审批人 | Web 消息（强制，异步批量） |
| `ehr.interview.todo` | 面试安排提醒面试官 | 面试官 | Web 待办（强制） |
| `ehr.calendar.maintain` | 11 月起提醒维护次年工作日历 | 规则预置接收人 / HR 部门 | Web 待办（强制） |
| `ehr.leave.carryover.expire` | 结转年假即将到期 | 员工本人 | Web 待办（强制） |
| `ehr.probation.due` | 试用期到期前 3 天起每日提醒 | 员工本人 | Web 消息（强制） |
| `ehr.reduce.close` / `ehr.resign.close` | 减员/离职审批通过后关号 | 发起人或 HR 部门 | Web 待办（强制） |
| `meeting.booking.invite` | 会议室预约成功 | 参会人（群发） | Web 消息，可叠加邮件 |
| `job.alarm` | 调度任务失败/恢复报警 | 报警规则配置的账号 | Web 消息，邮件由报警规则自身开关决定 |

> 表中「强制」指业务代码写死了 `channel`，此时在页面上改 Web 待办/Web 消息不会生效；**改模板和邮件开关仍然生效**。

**合同、财务、公告目前没有接入本消息配置**，它们在审批中心的通知走 `approval.*` 编码。

---

## 八、接收人从哪来

- **绝大多数场景**：由触发业务在调用时传 `accountId` / `accountIds`（如审批人、发起人、参会人）。
- **少数场景**：规则上预置接收人 `receiver_account_ids`（账号 ID，逗号分隔）与 `receiver_org_ids`（部门 ID，逗号分隔，含下级）。例如 `ehr.calendar.maintain` 预置了 HR 相关部门。
  - 后端有查询接口 `GET /internal/notice/rule-receivers?code=`，业务方读出后自行展开部门；**当前前端表单没有暴露这两个字段**，配置管理员无法在页面上直接维护，需要改种子 SQL 或由开发处理。
- 内部 Feign 调用没有登录账号，发送时必须显式传 `accountId`，否则直接拒绝。

---

## 九、用户在哪里看到消息

- 统一账号中心（北极星钥）右上角铃铛：
  - **待办提醒**：`kind=1`，点开后按消息里的 `link` 跳到业务处理页；
  - **通知中心**：`kind=2`，普通消息。

![待办提醒](screenshots/25-sso-messages.png)
![通知中心](screenshots/26-sso-notices.png)

- 接口（登录即可，账号 ID 一律取当前登录人，无法代查）：
  - `GET /api/settings/notices/my?kind=&unreadOnly=&limit=`（limit 默认 20，上限 100）
  - `GET /api/settings/notices/my/unread-count?kind=`
  - `POST /api/settings/notices/my/read`、`POST /api/settings/notices/my/read-all`
  - `GET /api/settings/notices/attachments/{id}/download`（服务端校验该消息确属当前账号）
- 业务办结后，业务方调 `POST /internal/notice/biz-handled` 把该业务下所有人的未读待办统一置为已读（会议关闭、面试结束、工作日历更新完成、账号关闭等已接入）。

---

## 十、开发侧如何接入

### 1. 推荐：Feign `NoticeApi`

引入 `polaris-settings-client`，注入 `NoticeApi`，调用：

```java
NoticeSendDTO dto = new NoticeSendDTO();
dto.setRuleCode("oa.leave.apply");     // 与页面「事件编码」一致
dto.setAccountId(approverId);          // 必填；群发用 accountIds
dto.setBizType("OA_LEAVE");
dto.setBizId(String.valueOf(leaveId));
dto.setBizNo(leave.getNo());
dto.setLink("/leave/approve/" + leaveId);
dto.getVars().put("title", leave.getTitle());
dto.getVars().put("applicantName", leave.getApplicantName());
noticeApi.send(dto);                   // 返回 boolean，规则停用返回 false
```

对应内部接口：

| 方法 | 路径 | 用途 |
|---|---|---|
| POST | `/internal/notice/send` | 单发 |
| POST | `/internal/notice/send-batch` | 群发，返回成功条数 |
| POST | `/internal/notice/biz-handled` | 业务办结，统一关闭待办 |
| GET | `/internal/notice/rule-receivers?code=` | 读规则上预置的接收账号/部门 |

内部接口走 `X-Internal-Token`（`SSO_INTERNAL_TOKEN`），不经网关；Feign 配置自动带令牌。

### 2. 发送时的真实规则

1. `accountId` 缺失 → 直接拒绝；`ruleCode` 为空 → 不发。
2. 按 `ruleCode` 查规则，规则不存在或 `enabled=0` → 跳过并返回 `false`。
3. 模板优先：有 `titleTpl/contentTpl` 就用模板渲染；没有才用调用方传的 `title/content`。
4. 邮件开关：调用方 `email` 优先，否则用规则 `email`；SMTP 没配 / 取不到邮箱 / 发送异常 → 只记日志，**不回滚业务**。
5. `send()` 刻意不加 `@Transactional`，避免审批引擎外层事务被标记 rollback-only。
6. 附件写入失败只记日志，不影响消息落库。

### 3. 去重/限频

消息配置层**没有**频率限制、免打扰时段或用户订阅开关。需要去重时由业务侧自己做，例如：

- `approval.sla`：按实例 + 天去重（写 `appr_action` 流水）；
- `ehr.probation.due`：按员工 + 天唯一键去重。

---

## 十一、避坑清单

1. **新增了规则却收不到消息**：先查业务代码有没有按这个 `code` 调 `NoticeApi`。配置表只是模板库，不会自动监听业务事件。
2. **改了模板没变化**：只影响之后触发的消息；已发出的消息不会回填。缓存不参与，保存即生效，不用重启。
3. **`channel` 改了没效果**：`approval.urge`、`approval.sla`、EHR 多个提醒写死了渠道，页面开关被业务侧覆盖。
4. **变量显示为空**：调用方 `vars` 里没有这个 key。先确认业务实际传了哪些变量，别只看页面提示。
5. **内置规则删不掉**：设计如此，停用即可。删除后该编码触发将彻底不发送。
6. **邮件没收到**：检查规则邮件开关、账号邮箱是否维护、SMTP 是否配置。邮件失败不影响站内消息，也不会报错给业务。
7. **想配置接收人但页面找不到字段**：`receiverAccountIds/receiverOrgIds` 后端有、前端未暴露，需要开发在种子 SQL 或接口侧处理。
8. **跨服务调用被拒**：内部接口必须带正确的 `X-Internal-Token`，且传 `accountId`；Feign 客户端已自动带上，手写 HTTP 时别漏。
9. **站内待办不消失**：业务办结后要调 `biz-handled`；用户也可以自己点已读。

---

## 附录：接口清单

**管理端**（经网关 `/api/settings/**`，Bearer + 权限码）：

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/settings/notices/rules?keyword=` | `notice:view` |
| POST | `/api/settings/notices/rules` | `notice:manage` |
| PATCH | `/api/settings/notices/rules/{id}` | `notice:manage` |
| DELETE | `/api/settings/notices/rules/{id}` | `notice:manage`（内置禁删） |
| GET | `/api/settings/notices/receivers/orgs` | `notice:view` |
| GET | `/api/settings/notices/receivers/employees` | `notice:view` |

**用户端**（登录即可）：

| 方法 | 路径 |
|---|---|
| GET | `/api/settings/notices/my?kind=&unreadOnly=&limit=` |
| GET | `/api/settings/notices/my/unread-count?kind=` |
| POST | `/api/settings/notices/my/read` |
| POST | `/api/settings/notices/my/read-all` |
| GET | `/api/settings/notices/attachments/{id}/download` |

**表与源码**：

- 表：`settings.cfg_notice_rule`、`settings.notice_message`、`settings.notice_attachment`
- 建表：`polaris-server/polaris-settings/polaris-settings-service/src/main/resources/schema.sql`
- 种子：`.../src/main/resources/data.sql`（`INSERT IGNORE INTO cfg_notice_rule`）
- 服务：`.../module/notice/service/impl/NoticeServiceImpl.java`
- 前端：`polaris-web/polaris-settings-web/src/views/NoticeConfigView.vue`
