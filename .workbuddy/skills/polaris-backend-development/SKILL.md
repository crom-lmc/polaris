---
name: polaris-backend-development
description: Polaris 一体化企业平台后端开发流程（polaris-server/，Java 17 / Spring Boot 3.2.5 / MyBatis-Plus 3.5.7）。当需要在该仓库新增或修改 Controller、Service、Mapper、SQL 迁移、权限码、Feign 客户端、审计接入、审批回调、定时任务，或做后端编译与部署前检查时应加载本 Skill；本 Skill 应在任何涉及 Polaris 后端代码的任务开始时优先加载。
agent_created: true
---

# Polaris 后端开发 Skill

## 角色

### 你是一名资深的后端开发工程师

先读代码再写代码：全仓 grep 确认能力归属与调用链，按本服务既有风格实现，不做望文生义的推测。

## 规则层级（工作区根 `.workbuddy/rules/`，红线不在此重复）

- **L1 红线**：`../../rules/backend-00-L1-redlines.md`（alwaysApply，MUST/MUST NOT）— 违反即拒绝交付。
- **L2 规范**：`../../rules/backend-01-L2-conventions.md`（分层/SQL/权限/审计）、`../../rules/backend-02-L2-platform.md`（平台能力接入）。
- **L3 准则**：`../../rules/backend-03-L3-guidelines.md`（SHOULD，不阻断）。

优先级：L1 > L2 > 本 Skill 流程 > L3 > 模型默认。规范与代码冲突时以代码为准，并提示同步修正文档。

## 双机部署拓扑（2026-11-29 15:16 起生效，部署前 MUST 先查本节）

**用户说「部署 / 发布 / 重启」时 MUST 先按本表定位目标机器；MUST NOT 因历史习惯把所有应用都部署到 209 或 106。106 已按用户规定「以后不再新增应用」。**

| 机器 | 角色 | 中间件 / 数据 | 后端服务（端口） | 配置与制品 |
| --- | --- | --- | --- | --- |
| **49.232.40.106**（内网 `10.2.0.7`） | 底座 + 基础应用，**不再新增应用** | MySQL 5.7 `3306`、Redis `6379`、Nacos `8848` + gRPC `9848/9849` | gateway `9080`、auth `9001`、account `9002`、settings `9007`、forum `9009`、portal `9005`、blog `9003`、vaultwarden `8083` | `/opt/polaris/docker-compose.apps.yml` + `/opt/polaris/.env`；jar `/opt/polaris/jars/` |
| **81.70.80.209**（内网 `10.2.4.8`） | Nginx + 前端静态 + 业务应用 | 旧 MySQL/Redis/Nacos 已 `docker stop`（容器和卷保留作回滚，**勿启用**） | cms `9004`、ehr `9006`、job `9008`、openapi `9010`、file `9011`、audit `9012`、meeting `9013`、finance `9014`、contract `9015` | `/opt/polaris/docker-compose.apps209.yml` + `/opt/polaris/.env209`；jar `/opt/polaris/jars/`；静态 `/opt/polaris/www/` |

### 部署硬规则（MUST）

- **后端发布只发目标机器**：哪个服务在上表哪一行，就只把 jar 传到**那台机器**的 `/opt/polaris/jars/`，并用**那台机器**的 compose 重建对应服务；MUST NOT 两台都传都重启，MUST NOT 把 106 的服务部署到 209 或反之。
- **前端静态全在 209**：`polaris-web` 各应用产物只发 209 的 `/opt/polaris/www/<app>/`（DNS 全指 209）；blog 的前端/接口由 **106** 的 blog:9003 提供，经 209 Nginx 反代。
- **跨机配置不能漏**：两机 `SERVER_ADDRESS=0.0.0.0`；所有应用 `SSO_NACOS_ADDR=10.2.0.7:8848`；106 入站必须放行 gRPC `9848/9849`；106 的 forum/settings 必须设 `FILE_SERVICE_URL=http://10.2.4.8:9011`（默认回环会让论坛附件 404）；209 的 job 必须设 `GATEWAY_URL=http://10.2.0.7:9080`（默认回环会让吊销名单同步每 5 秒失败刷报警）；106 的 settings 审批数据绑定按 `approval.entity.base-urls` 路由，所有独立业务库都必须登记（ehr/cms/sso-center/settings/finance/contract/audit/file/forum/forum-admin/job/meeting/openapi），跨机模块解析到对应 `*_ROUTE`（209：AUDIT/CMS/CONTRACT/EHR/FILE/FINANCE/JOB/MEETING/OPENAPI 均是 `10.2.4.8:<port>`；106 本机：FORUM/PORTAL/SETTINGS/SSO_ACCOUNT/SSO_AUTH 是 `127.0.0.1:<port>`）。每个有独立库的服务都要挂 `/internal/entity/**`（继承 common 的 `EntityMetaController`，由 `CommonSecurityWebConfig` 的 X-Internal-Token 拦截），少一个前端选到该应用就报「未开通数据绑定」。portal 无独立业务库、blog 未注册到审批应用表，均不登记；网关 `*_ROUTE` 同机走 `127.0.0.1`、跨机走对端内网 IP；209 Nginx `/api/` 反代 `10.2.0.7:9080`。
- **改配置必须重建**：改 Nacos 配置、`.env`、安全组后 MUST 对受影响应用 `force-recreate` 并等 healthy；只改文件不重建不会生效（2026-11-29 audit 因端口放行前启动、未加载 Nacos 配置，回退 jar 默认 `root/root` 连库，拖垮登录）。
- **有状态目录随服务迁移**：blog 迁到 106 时除 `blob` 库还要迁 209 的 `/opt/polaris/uploads/blog/`（服务从 `/app/uploads/blog/…` 读，对外 URL 是 `/uploads/…`；只导库会 logo/图片全 404）；file 附件在 209 的 `/opt/polaris/uploads/file/`，forum 附件是 file_id 不占本地目录；vaultwarden 数据在 106 `/data/vaultwarden`。迁移后必须逐项 curl 图片 URL 验证 200。
- **新增应用归属**：106 禁止新增；新业务应用默认放 209，基础/平台应用需用户明确同意才放 106。
- **新应用必须配附件存储策略（2026-12-02 用户反馈，MUST）**：任何有附件/上传能力的新应用（如服务台 `service_attachment`、资产中心 `asset_attachment`）上线前 MUST 在 `polaris_file.file_storage_policy` 有启用策略，否则上传报 8102、文件中心「存储策略」页也看不到该业务。策略按 `<域>_attachment` 命名，固定 ID 用 92000000000000000NN 段，业务附件默认 `PRIVATE` + `force_private=1` + 20MB + 图片/doc/xlsx/zip（资产类可含 ofd）。生产 `sql.init.mode=never`，改 file 服务 `data.sql` 种子**不会生效线上**，MUST 另写 `deploy/sql/NNN-xxx-attachment-policy.sql` 幂等迁移（`INSERT IGNORE` + 固定 ID + biz_type 唯一键），在 106 MySQL 的 `polaris_file` 库执行（file 服务在 209，但库在 106 `10.2.0.7`），执行后查策略数验证。
- **回滚**：209 旧三件套只 stop 未删，`docker start blob-mysql redis nacos` 可回滚；回滚后需同步还原 Nginx 反代与 `.env`。

## 按需加载参考

1. **分层与工程写法**：`references/backend-guide.md`（模块依赖、包结构、响应/错误码、权限、审计、SQL/Nacos、部署）。
2. **代码实证的公共模式**：`references/common-code-patterns.md`（common 底座、鉴权差异、client 契约、分页两套壳、Wrapper/逻辑删除/唯一索引坑、SchemaInitializer、错误码碰撞、JobHandler）。
3. **新业务功能**：`references/new-feature-guide.md`（平台能力决策表 + 后端接入契约 + 自查）。
4. **对外提供接口**：`references/inter-service-api.md`（何时建 `*-client`、新建步骤、internal 鉴权 fail-closed、雪花 ID/Raw VO 坑）。当任务涉及跨服务调用、新增 Feign 接口或 `/internal/**` 时必读。
5. **已落地能力**：`references/platform-capabilities.md`（文件服务/水印、审计、SLA、数据权限、应用登记、不存在的后端能力）。

## 标准流程

1. **定范围**：确认改动落在哪些模块/服务；列出可能受影响的接口、表、权限码与共享类。
2. **查归属**：从页面 → API → Controller → Service → Mapper → 表走一遍调用链；全仓 grep 关键词确认能力是否已存在。
3. **做决策**：新功能按 `../../rules/backend-02-L2-platform.md` 决策表逐项判断是否接入单号/审批/消息/埋点/字典/主数据；权限码按四联动补齐；新增配置必须有真实引用点；**新建表涉及组织归属 MUST 预留 `org_code`（orgCode 口径，不是 `org_id`），见 `references/platform-capabilities.md` 第 4 节**；涉及菜单变更 MUST 改 SSO 权限树的 `name/sort/parentCode`，保证 `/api/auth/me?app=xxx` 下发的 `menus` 与前端侧栏一致。
4. **实现**：按本服务既有分层与风格写代码；写前确认响应壳、app 域口径、Wrapper 条件、SQL 幂等策略、审计留痕方式。**Service 强制接口 + 实现**：`XxxService` 建为 interface（只放方法签名与 Javadoc，方法不写 `public`，不放常量，不保留未引用 import），实现放同级 `impl/XxxServiceImpl.java` 标 `@Service` implements 接口，所有常量 / 变量放 impl；Controller / 其它 Service / Job 一律注入接口类型，不注入 Impl，引用常量用 `XxxServiceImpl.CONST`；静态无状态方法可留在接口或独立工具类，`*Support` / `*Utils` / `*Preset` / `*Calculator` 与未命名为 `*Service` 的助手组件不强制拆分。存量单 class Service 一并按此拆分。**同一业务对象的列表 / 新增 / 详情 / 处理视图 MUST 在权限树只留一个一级菜单（2026-12-02 用户定稿）**：新增/详情/处理视图权限保持 `type=2` 按钮、挂到列表菜单下，权限码不变、角色授权不变；MUST NOT 把「提交工单 / 我的工单 / 工单详情」或「工单池 / 接单处理」这类同一功能拆成多个 `type=1` 菜单凑数。菜单合并必须写幂等迁移并先备份 `sso_permission`。
5. **自检**：全仓 grep 改动符号无漏改；逐条检查 L1（红线）与 L2（后端/平台）。
6. **验证**：`mvn -o -q -pl <模块> -am -DskipTests compile` 通过；失败先修复再进入下一步。
7. **收尾**：在仓库外 `F:\code\迭代文档\polaris-server\update.md` 顶部追加记录；最终回复列明需重启应用与未提交/未部署状态；未经明确指令不提交不部署。提交时备注用中文（格式 `类型(范围): 中文概述`），三端必须分开提交——后端代码及平台侧配套（SQL/Nacos/网关/部署）走 `feat(server)`/`fix(server)` 一个 commit，`polaris-web/` 走 `feat(web)`/`fix(web)` 一个 commit，`polaris-app/` 走 `feat(app)`/`fix(app)` 一个 commit；MUST NOT 把 web 与 app 合进同一个 commit（如 `feat(web/app)` 违规），不混提。生产后端发布 MUST 在「双机部署拓扑」定位到的目标机器上操作：用该机器的 `deploy/rolling-restart.sh`（或对应 compose 单服务重建）一次一个服务、等 healthy/running、间隔 30 秒，失败即停；MUST NOT 用 `docker compose up -d` 一次拉起全部，MUST NOT 两台机器重复发布同一服务。

## 列表与选项接口 MUST 后端真实分页（2026-12-05 用户定稿，MUST）

- 面向列表页/选择弹窗的查询接口 MUST 提供 `page/size`（或本服务既有分页壳）与 keyword / 筛选参数，返回本页 `records` + 总数 `total`；MUST NOT 用固定 `LIMIT N`（如 200/5000）截断冒充分页，也 MUST NOT 让前端拉一整批后本地切片。
- **keyword 搜索 MUST 下推到 SQL**：按编号/名称/合同号等字段 `like` 匹配后再分页，保证目标记录即使不在默认排序首页也能被搜到。仅靠 `ORDER BY date DESC LIMIT N` 会让历史记录在数据增长后被永久截断（实证：`/internal/contract/acceptances` 的 `LIMIT 200` 令 2026-12-05 验收单被 339 条更晚日期挤出，资产入库按单号搜不到）。
- 选项/候选类接口同样遵守：数据范围（`applyOrgScope` / 显式 `accountId`）与业务过滤（合同类型、`inboundEligible`）在 SQL 或批量映射阶段完成，数量大时走分页而不是全量。
- 短期兜底把 LIMIT 放大（如 200→5000）只是临时措施：MUST 在代码注释写明「临时 + 待真分页改造」，并在迭代文档登记待办；新代码 MUST 直接实现真分页，MUST NOT 照抄带固定 LIMIT 的旧写法。

## 合同台账菜单拆分口径（2026-11-27 落地）

- 合同台账在 SSO 权限树拆为父菜单 `contract:ledger:list` + 二级菜单 `contract:ledger:purchase:list` / `contract:ledger:sales:list`（`PermissionCodes` 与 `PermissionConstants.CONTRACT_BUILTIN` 四处齐，迁移 `deploy/sql/53-contract-ledger-menu-split.sql` 立即补权限并授权 `CONTRACT_ADMIN`/`CONTRACT_USER`/`SUPER_ADMIN`）。合同列表/详情/状态接口 `@Permit` 仍用父码，MUST NOT 把子菜单码直接拿去替换接口权限；授权 MUST 同时含父子码，否则子菜单可见但接口 403。
- 类型筛选/标签只影响前端展示与查询参数，服务端列表已支持 `type=PURCHASE|SALES`，MUST NOT 为两个菜单复制接口或表。

## 收付款计划菜单拆分口径（2026-11-29 落地，MUST）

- 收/付款计划共用一张 `contract_payment_plan` 表，以 `direction` 区分 PURCHASE(FK)/SALES(SK)，MUST NOT 新建第二张表。权限树拆父菜单 `contract:payment:list`（「收付款计划」）+ 子菜单 `contract:payment:purchase:list` / `contract:payment:sales:list`（迁移 66），按钮码仍挂父；`PaymentPlanController` 等接口 `@Permit` 继续用 `CONTRACT_PAYMENT_LIST`/`CONTRACT_PAYMENT_EDIT`，MUST NOT 把子菜单码当接口权限码。
- `GET /api/contract/payment-plans/contract/{no}` 的 `direction` 参数为可选：`PURCHASE`/`SALES` 时 `LambdaQueryWrapper` 追加 `.eq(direction 非空, direction)`；不传时不过滤，保证合同详情内嵌只读编辑器原行为。数据范围 `applyOrgScope` 保留，MUST NOT 因拆菜单重复过滤子表。
- 前端菜单可见性靠子码、接口权限靠父码，授权脚本 MUST 把父码、两个子码、`contract:payment:edit`、`contract:payment:attachment:upload` 一起授予 `CONTRACT_ADMIN`/`CONTRACT_USER`/`SUPER_ADMIN`，否则出现「子菜单可见但接口 403」。

## 合同状态写入收口口径（2026-11-27 落地，MUST）

- 合同状态 MUST 只能由状态机推进：`DRAFT→PENDING→(EFFECTIVE|DRAFT)→EXECUTING→COMPLETED`，中途可 `EFFECTIVE|EXECUTING→TERMINATED`；终态不可再流转。采购合同 `PENDING→EFFECTIVE|DRAFT` 只能由审批中心回调 `handleApprovalResult` 写入，MUST NOT 允许手工接口改；销售合同接入审批中心后（2026-11-27）`PENDING→EFFECTIVE|DRAFT` 同样只由回调写入，手工审批入口已撤掉。
- **EXECUTING / COMPLETED 由业务动作自动推进，MUST NOT 提供手工按钮（2026-11-27 定稿）**：`MANUAL_TRANSITIONS` 中 EFFECTIVE/EXECUTING 只允许 →TERMINATED，移除 `EFFECTIVE→EXECUTING`、`EXECUTING→COMPLETED`。首次到货验收由 `ContractItemServiceImpl.accept()` 调 `contractService.advanceIfStatus(no,"EFFECTIVE","EXECUTING")` 推进；合同全部付款计划 PAID/POSTED 且清单全部验收完成时 `PaymentPlanServiceImpl.tryCompleteOnSettled()` 调 `advanceIfStatus(no,"EXECUTING","COMPLETED")` 推进。`advanceIfStatus` 用 `eq(no)+eq(status,expected)` 乐观锁保证幂等与并发安全，不走手工白名单。
- **验收完成用派生字段、不新增合同状态（2026-11-27 定稿）**：验收完成度 = 全部清单行 `deliveredQty >= qty`（`qty<=0` 视为完成），与付款门槛 `fullyAccepted` 同口径。`ContractVO.acceptanceDone` 由 `ContractServiceImpl.decorate()` 遍历清单时顺带计算（清单非空且全部行完成），列表操作列「验收」按钮据此隐藏；`ContractItemServiceImpl.accept()` 同步硬校验「整单已验收完成不再接受新验收」。MUST NOT 为「已验收」新增合同状态——状态机 `EXECUTING` 本就覆盖验收中→验收完→在途付款，付款结清才自动 `COMPLETED`；加中间态会引入新写入点并与自动完成冲突。
- **清单/验收/付款按状态设硬门槛（2026-11-27 定稿）**：清单增删改用 `ensureEditable`（仅 DRAFT，审批后金额锁定，变更走变更流程，MUST NOT 直接改清单）；验收 `accept()` 用 `ensureAcceptable`（仅 EFFECTIVE/EXECUTING，草稿/审批中/完成/终止禁止验收，旧 `ensureContractOpen` 只拦完成/终止且 accept 根本没调，属漏洞）；付款申请 `PaymentPlanServiceImpl.apply()` 校验合同状态 EFFECTIVE/EXECUTING；引用付款节点时按节点阶段差异化（见下节），未引用节点的存量计划仍要求全部清单行 `deliveredQty>=qty`，与埋点 `contract.acceptance.required-before-pay` 的「合格验收单」校验并存。埋点 MUST NOT 校验验收单 `status=POSTED`——`markPosted` 只在应付单过账后由财务域回写（且当前销售推应收路径只读不写），付款申请发生在过账之前，要求先过账是流程倒置且必然死锁（验收单永远 DRAFT）；验收完成由 `allAccepted` 保证。埋点查验收结果 MUST 兼容历史 `PASS/OK`、采购「合格」与销售「通过」。前端按钮显隐只是可见入口，服务端校验才是防线。
- 到货验收 `accept()` 的验收日期 MUST 必填：`AcceptRequest.date` 为空抛 `ACCEPTANCE_DATE_REQUIRED`（8430），MUST NOT 像旧逻辑那样 `date==null ? LocalDate.now() : date` 自动补当天（2026-11-27 用户定稿）。验收结果统一「合格/不合格」（PASS/FAIL 归一化入库），否则付款埋点查 `result='合格'` 永远命中 0。
- **签收是验收的前置环节（2026-11-28 用户定稿「签收之前就不可以验收」）**：`ContractItemServiceImpl.accept()` MUST 校验该行 `signedQty > 0` 才允许验收，否则抛 `SIGN_REQUIRED`（8440「该清单行尚未签收，请先签收再验收」）；验收累计数量 MUST ≤ `min(qty, max(signedQty, deliveredQty))`（上限取已签收量，存量已验收行以 deliveredQty 兜底避免历史数据卡死），超出抛 `ACCEPTANCE_QTY_INVALID`。签收只累加 `signedQty` 不判质量，验收才累加 `deliveredQty` 判合格/通过——两者独立、顺序固定：签收 → 验收 → 付款（到货款凭签收、验收款凭验收）。**已发起申请的清单行 MUST 从到货款下拉过滤并服务端拦截（2026-11-28 用户定稿）**：合同下 `GET /api/contract/payment-plans/contract/{no}/applied-items?excludeId=` 返回非 REJECTED 计划引用过的清单行 ID（String 防精度丢失），`excludeId` 供编辑待申请计划时排除自身；`validateGoodsItems` MUST 对已被其它计划引用的行抛 `PAYMENT_TERM_LIMIT`「清单行 X 已发起付款申请，请重新选择清单行」，三个调用点（save/update/apply）都要传 excludePlanId，防绕过前端。前端 `goodsRows` 两处（PaymentPlanView/PaymentPlanEditor）据此过滤。
**付款额度为 0 必须说明原因（2026-11-28 用户定稿）**：`save/update/apply` 算出的 `availableLimit<=0` 时，MUST 先于「本期付款金额必须大于 0」抛 `PAYMENT_TERM_LIMIT`，文案由 `noAvailableMessage` 统一输出「该付款节点已发起付款申请（已占用 X 元），当前可申请金额为 0…」（WAITING/PENDING/APPROVED/POSTED/PAID 均占用额度，REJECTED 释放），MUST NOT 只提示「金额必须大于 0」或「请填写必填项」掩盖已发起申请的真实原因。

**编辑付款计划必须排除自身占用（2026-11-28 用户定稿）**：`PaymentTermService.list(contractNo, excludePlanId)` MUST 支持 `excludePlanId`，`decorate` 统计节点已申请额时跳过该计划；否则编辑 WAITING 计划时节点余额被自己占满显示「可申请 ¥0」，金额无法保存。`save/update/apply` 的 `availableLimit`、`appliedItemIds` 同口径排除自身。

**GOODS 额度禁止二次扣减（2026-11-28 用户定稿）**：`availableLimit` 的 GOODS 上限 MUST 为 `min(节点余额 termAvailable, 所选行金额 × 节点比例)`。节点余额本身已扣除该节点全部已申请额，**MUST NOT** 再减一次「节点已申请额」，否则最后一行额度被扣成 0 无法发起（实例：节点 ¥73,200 已占用 ¥54,000 剩 ¥19,200，最后一行 ¥64,000×30%=¥19,200 被减成 0）。前端 `appliableAmount` 同口径，MUST NOT 用 `term.amount - available` 再减。
**按行放行（2026-11-28 用户定稿）**：某一行签收完即可单独验收该行，不要求整单全部签收；`ContractVO.acceptReady` 派生字段 = 存在任一行 `signedQty > 0`（或存量 `deliveredQty > 0`），供列表显示「验收」入口，`signDone`（整单签完）只用于隐藏「签收」入口，MUST NOT 用 `signDone` 卡验收。
- 合同主信息编辑 `update()` 与删除 `delete()` MUST 仅允许 `DRAFT`（2026-11-27 用户定稿）：非草稿抛 `CONTRACT_STATUS_INVALID`「仅草稿状态的合同可编辑/删除」。生效后清单金额锁定、合同是业务凭证，变更须走变更流程；前端按钮显隐只是可见入口，服务端校验才是防线。
- 新建/编辑保存接口 MUST NOT 接受请求体 `status` 覆盖：新建固定 `DRAFT`，编辑保持原状态；状态只能走 `POST /api/contract/contracts/{id}/status`。
- `changeStatus` MUST 校验当前状态 + 合同类型对应的目标白名单，非法迁移抛 `CONTRACT_STATUS_INVALID`；前端按钮集合只是可见入口，不是唯一防线。
- 提交审批（`target=PENDING`）MUST 校验合同清单非空（查 `ContractItem` 按 `contract_no` count），空清单抛 `CONTRACT_STATUS_INVALID`「请先维护合同清单，再提交审批」——合同金额由清单派生，空清单金额恒为 0，审批模板档次与授信校验均失去意义。付款计划可后建（合同编辑页可先建 WAITING、付款计划页有独立发起申请入口），MUST NOT 作为提交审批的前置条件。
- **付款计划编辑/删除仅待申请（2026-11-27 定稿）**：`PaymentPlanService.update()`/`delete()` MUST 仅允许 `status=WAITING`（未发起审批），发起后（PENDING/APPROVED/POSTED/PAID/REJECTED）禁止编辑删除；`update()` MUST NOT 接受请求体 `status` 覆盖（状态是流程结果，编辑保持 WAITING）。Controller 暴露 `PUT /api/contract/payment-plans/{id}`（原只暴露 DELETE，Service 有 update 但无入口）。前端列表操作列「编辑 / 删除」仅 WAITING 显示，删除走 a-popconfirm，编辑复用申请抽屉（合同锁定、只保存不发起）。
- **付款计划待审批 MUST 是真审批（2026-11-27 定稿）**：`PaymentPlanServiceImpl.apply()` 置 PENDING 后 MUST 调 `ContractApprovalLauncher` 发起审批中心实例（bizType `contract.payment` / `contract.payment.senior`，升级线埋点 `contract.payment.approval-amount` 默认 50000），MUST NOT 只改状态却不建审批实例（否则无人可审、流程死锁）。apply 不加 `@Transactional`，先落库再发起；发起失败必须把状态退回申请前的值，避免卡在 PENDING 不可重试。终审回调按 bizType 分流，通过 PENDING→APPROVED、驳回/撤回/终止 PENDING→REJECTED，仅 PENDING 更新且不留 dataScope。APPROVED=已审批待付，对接应付/付款单 MUST 在审批通过之后进行。
- **审批人上溯与组织编码解析（2026-11-28 项目审批线上故障）**：`ApproverResolver.resolve()` 在 `allowSelf=0` 排掉发起人本人后为空时，MUST 从**规则真实组织来源**逐级上溯（`FIELD:xxx:ORG` 取表单里的业务组织，否则申请人组织），走 EHR `/internal/orgs/org-leader?subject=X&subjectType=ORG&levelOffset=N`，offset 从 1 递增到 MAX_UPWARD_LEVELS=6，过滤仍是本人的结果；**到顶仍无其他负责人 MUST 回退本人审批**（用户口径「没有上一级组织就自己审批」），MUST NOT 让 `onEmpty=BLOCK` 直接卡死。MUST NOT 用 `/internal/orgs/{id}/leader`（只认数字 ID，业务组织常是 `XC...` 编码）。EHR `InternalOrgController.resolveSubjectOrg()` 对 ORG 非数字值 MUST 先按 `name`、再按 `code` 匹配（业务表如 `contract_project.org_code` 存编码，只按 name 会定位不到导致审批人解析为空）；数字仍按 ID。名称优先保持存量按名称传值模板兼容。
- **审批发起 MUST 传申请人（2026-11-27 线上故障）**：任何 `ApprovalStartDTO` 发起前 MUST 设 `applicantId = AccountContext.getAccountId()`（非空时一并设 `applicantName = getUsername()`）；settings `ApprovalEngine.start()` 直接把 applicantId 写入 `appr_instance.applicant_id`（非空无默认值），漏传 → NULL → INSERT 失败 500 → launcher 转「审批中心不可用」。EHR/CMS 各域均如此；新增 bizType 一律照此。取不到登录人时抛明确业务错误，MUST NOT 让 NULL 落到审批中心。
- **已发起审批的单据 MUST 提供审批信息查询（2026-11-27 定稿，全站通用）**：业务列表要展示「审批信息」时，业务域后端加薄查询接口（如 `GET /api/contract/payment-plans/{id}/approval`、`/purchase-plans/{id}/approval`、`/contracts/{id}/approval`，`@Permit` 用 LIST 权限码，`require(id)` 带 dataScope），内部复用 `polaris-settings-client` 的 `ApprovalApi.latest(bizType, bizId)` 按 `bizType+bizId` 反查审批中心；同一单据走了多套模板（如 `contract.payment` / `contract.payment.senior`）必须都查并取雪花 ID 最大的一张。反查+DTO→VO 转换收口到 `ContractApprovalInfoSupport`（Support 不拆接口，提供 `latest/toVO/hasRunning`），三个 Service 只传各自 bizType。settings 侧零改动，MUST NOT 让前端直连 `/api/accounts/approvals/**`（详情有参与者校验会 403）。返回 VO 的雪花 ID（instance/task id）MUST 用 String 下发防前端精度丢失。未发起（查无实例）返回 `data=null`，不报错。
- **采购计划 / 销售合同 MUST 走审批中心（2026-11-27 定稿）**：两类单据提交后 MUST 建审批实例（bizType `contract.plan` / `contract.sales`，模板部门负责人→财务中心负责人，迁移 58），终审回调按 bizType 分流（plan→APPROVED/REJECTED，sales→EFFECTIVE/DRAFT），MUST NOT 只改状态无实例。`submit()`/`changeStatus(PENDING)` 不加 `@Transactional`，先落库再 launch，失败回退原状态。PENDING 状态 MUST 由回调推进：`approve/reject/changeStatus` 在 `approvalInfoSupport.hasRunning()` 为真时拒绝手工通过（防绕过审批中心），前端同步撤掉手工审批按钮。存量 PENDING 无实例用迁移按 `NOT EXISTS appr_instance(status=0)` 重置为 DRAFT。销售合同 `buildApprovalStart` 按 `type=SALES` 选 `contract.sales` 模板，title 带「销售合同」。
- **自有业务单号 MUST 先在 settings 配单号规则，且 MUST 写备注（2026-11-27 落地，2026-12-02 追加备注要求）**：业务侧 `BizNoService.next(tableName)` 按 `table_name` 查 `settings.cfg_code_rule`，查不到返回空 → `BizNoServiceImpl` fail-closed 抛 `BIZ_NO_EMPTY`。新增带单号的单据（如付款申请 `contract_payment_plan` 的 `FK-yyyy-XXXXXX`）必须在迁移里 `INSERT IGNORE` 对应规则（id 取未用段、prefix/date_format/expr_format 与现有同格式），否则保存直接失败；规则写入后 settings 单号规则页自动可见，无代码白名单。每条新规则 MUST 在 `INSERT IGNORE` 的 `remark` 列写清楚业务单据含义（如「服务台工单」「资产入库单」「合同到货验收单」），MUST NOT 只配前缀和格式不留说明；settings 管理端新增/编辑同样把备注设为必填，后端 `CodeRuleServiceImpl` 对空备注拒绝保存。存量规则补备注走幂等迁移（只填空值，不覆盖人工维护值），禁止靠前端表注释兜底代替持久化备注。
- **所有合同提交审批 MUST 一律进审批中心（2026-11-28 用户定稿）**：采购/销售合同 `changeStatus(PENDING)` MUST 无条件 `needApproval=true`、状态保持 `PENDING` 等回调，MUST NOT 因金额未达 `contract.purchase.approval-amount` 就直接置 `EFFECTIVE`（用户口径「合同都需要审批」）。该埋点仅用于采购合同普通/高级模板分流（`buildApprovalStart` 中 `>amount` 选 `contract.purchase.senior`），不再是「是否需要审批」的开关。低金额合同同样会停在 PENDING，由审批中心回调推进生效。
- 采购计划转入的清单行以备注前缀「由采购计划 」标记来源（不新增表字段）：`ContractItemServiceImpl.delete()` MUST 对来源行拒绝删除（抛 `CONTRACT_STATUS_INVALID`「采购计划转入的清单行不允许删除」），`save()` 编辑已有来源行时 MUST 强制保留原备注前缀，避免用户抹掉备注绕过禁删；已验收行仍按原规则禁删。前端隐藏删除按钮只是可见入口，服务端校验才是防线。
- **资产入库验收单范围（2026-12-02 用户定稿，MUST）**：资产入库只能选 `contract_header.type=PURCHASE` 的验收单；合同侧 `GET /internal/contract/acceptances` MUST 按合同类型过滤销售验收单，并基于物料一级分类编码标记 `inboundEligible` / `categoryName` / `inboundLabel`——仅 `06` 硬件设备类为固定资产可入库，`01/02` 办公耗材/礼品与 `03/04/05` 软件服务类均不可入库。资产侧 `createInbound()` MUST 再次按验收单号校验 `inboundEligible`，非法单拒绝生成资产卡片；下游弹窗禁用只是体验，服务端校验才是防线。

## 付款节点化与销售客户验收闭环口径（2026-11-27 落地，MUST）

- **付款节点是合同条款的结构化落地（迁移 59）**：`contract_payment_term` 存 `stage/ratio/amount/due_date`，一个合同一次性整体替换保存；比例合计 MUST = 100%、MUST 含 `ACCEPT` 验收款、阶段仅 `PREPAY/GOODS/ACCEPT/WARRANTY` 且不可重复、每项比例 > 0。金额由服务端按合同清单合计 × 比例锁定（HALF_UP 两位），MUST NOT 信前端传金额；合同加 `warranty_due_date` 供质保金到期判定。字典 `contract.payment_stage` 删除 `OTHER`（按 value 定位，不依赖方案文档里的错误 ID）。存量合同无节点时付款申请沿用旧全验收逻辑，MUST NOT 强制补节点。**新合同提交审批 MUST 先配置付款节点（2026-11-28 用户定稿）**：`ContractServiceImpl.changeStatus(PENDING)` 在清单校验后查 `contract_payment_term`（@TableLogic 自动过滤已删），无节点抛 `CONTRACT_STATUS_INVALID`「请先配置付款节点，再提交审批」；前端列表同样提示。仅拦提交动作，不回溯已生效存量合同。
- **付款申请按节点阶段差异化门槛（MUST）**：`contract_payment_plan` 加 `term_id` 与 `item_ids`；申请 MUST 带 `termId`，阶段由节点决定、金额 ≤ 该节点可用余额（节点金额 − 该节点已有非取消申请）。`PREPAY` 免验收；`GOODS` MUST 选清单行且每行 `signedQty > 0`（到货签收，与验收独立；签收后不要求合格验收单，埋点 `contract.acceptance.required-before-pay` 对 GOODS 跳过）；`ACCEPT` MUST 全部清单验收完成；`WARRANTY` MUST `warrantyDueDate` 非空且 ≤ 今天。`termId=null` 的存量单据只走旧全验收分支。单节点可多次申请，但累计金额不得超节点锁定金额（错误码 8432）；质保未到期 8433，到货款未选清单行 8434。**新建/编辑付款计划 MUST 引用节点（2026-11-28 用户定稿「新建付款计划也要引用节点」）**：`PaymentPlanServiceImpl.resolveTerm()` 先查合同是否有节点，有节点而 `termId=null` 抛 `PAYMENT_TERM_REQUIRED`（8436「请选择合同付款节点」），MUST NOT 静默回退自由录入；仅存量无节点合同允许 `termId=null`。前端两个新建入口（合同内 `PaymentPlanEditor`、付款申请页 `PaymentPlanView`）有节点时 MUST 显示节点下拉并校验必填，无节点才回退自由阶段下拉。
- **销售合同客户验收（MUST，2026-11-28 停用自动推应收）**：销售验收语义为「通过 / 不通过」（采购仍为「合格 / 不合格」），仅「通过」累加 `deliveredQty`；「不通过」只留验收记录、不回滚。验收**只累加交付数量，不再自动推应收**——销售收款统一走「收款计划（SK）→ 审批 → 财务按计划建应收」（见下条）。`pushReceivable` 方法仅保留给存量 `ar_error` 的手动重试端点 `POST /api/contract/contracts/{no}/items/acceptances/{id}/push-ar`，MUST NOT 在 `accept()` 的 afterCommit 里自动调用，否则同一批货既被验收推应收又被收款计划重复收。
- **销售收款计划（SK，2026-11-28 落地，MUST）**：复用 `contract_payment_plan` 表加 `direction` 列（PURCHASE=付款计划 FK / SALES=收款计划 SK），所有查询按合同号/单号过滤，一个合同只有一种类型天然隔离，MUST NOT 新建表。销售合同建计划时按合同类型选单号（`BizNoServiceImpl.TABLE_RECEIPT_PLAN`=SK-yyyy-XXXXXX）与审批 bizType（`contract.receipt`/`.senior`，埋点 `contract.receipt.approval-amount`），审批回调沿用 `PaymentPlanService.handleApprovalResult`。合同域提供 `receivableOptions`（internal，已审批待收 APPROVED 的 SK 候选）；财务侧 `ArApServiceImpl.validateStrict` 对 AR 强制选收款计划并校验同合同/已审批/剩余额度（同 `paymentPlanCreatedAmount` 口径防重），`writeBackPaymentPlan` 放开 AR 按 SK 单号回写。财务建应收走现有 `create(req, true)` 宽松内部链不受严格校验误伤。销售完成态：`tryCompleteOnSettled`/`tryCompleteOnArSettled` 均按该合同 SALES 收款计划全结清 + 清单全验收判定，MUST NOT 再以「验收单 arNo 非空」为条件；「全部应收已结清」仍由财务 `notifyArSettled()` 判定后投递 `ar-settled` 兜底。
- **销售完成态由应收核销驱动**：销售推应收成功 ≠ 合同完成；财务核销完回调合同域后 `tryCompleteOnArSettled()` 在 `EXECUTING` 且全部清单验收完成、该合同 SALES 收款计划全部结清（PAID/POSTED 或 settled 覆盖）时 `advanceIfStatus(...,"COMPLETED")`。合同侧该判定**不校验应收核销状态**，故「该合同下全部应收单已结清（PAID / REJECTED）」MUST 由财务侧 `ArApServiceImpl.notifyArSettled()` 判定后再投递，避免仅核销一张应收就把合同误推完成；回调失败只记日志、下次核销重试，MUST NOT 在合同侧绕过应收状态手工置完成。
- **internal 完成回调 MUST NOT 套 dataScope（2026-11-29 线上故障）**：财务过账/核销经 internal token 调 `/internal/contract/contracts/{no}/ar-settled`、回写调 `writeBackByNo` 时无 `X-Account-Id`，`requireByNo`/`getByNo` 内的 `applyOrgScope` 会写 `__NO_ACCESS__` 导致合同查不到、完成推进被 catch 静默吞掉（现象：SK/应收/凭证全 PAID 但合同卡 EXECUTING、步骤条停在应收单）。此类**服务端业务动作驱动的完成判定**读合同类型 MUST 用 `ContractService.requireByNoForInternal(no)`（按 no 直查、不套 dataScope，Javadoc 限定仅 internal 回调）；`tryCompleteOnArSettled` / `tryCompleteOnSettled` 均走该方法。`advanceIfStatus` 按 `no+status` 乐观锁更新本就不带 dataScope。面向用户的查询 MUST 继续用带 dataScope 的 `requireByNo`，MUST NOT 为图省事全局替换。

## 审批业务字段变更同步口径（2026-11-29 落地，MUST）

- 接入审批中心的业务（bizType 如 `contract.plan`、`contract.purchase` / `.senior`、`contract.sales`、`contract.payment` / `.senior`、`contract.receipt` / `.senior`、`contract.project`、`finance.expense` / `.senior` 等），业务表 / VO / 页面**增加或移除字段时 MUST 在同一变更里同步 settings 审批单详情配置**，MUST NOT 只改业务侧而让审批详情显示旧字段集或空列。
- 同步落点：`cfg_approval_page`（按 `template_code` 找模板，`view='APPROVAL'` 的 `config` JSON `sections[].fields[]`，字段含 key / label / format / valueSource）、`cfg_biz_scene`（`form_schema` / `field_schema`、`subject_field` / `biz_id_kind`、`table_bindings` 的 `MAIN_ROW` / `BIZ_ROW`，主体与单据不同表时用 `BIZ_ROW` 按单据 ID 取行）、`cfg_dict_type` / `cfg_dict_item`（枚举字段值域）。新增字段 MUST 在审批上下文里取到真实值并返回中文 label / rowLabels；移除字段 MUST 从所有关联模板与场景配置一并删除。
- 多档模板 MUST 同口径同步：`default` / `senior` 仅用于审批线分流，详情字段集保持一致（范式见 `deploy/sql/70-contract-payment-page.sql`、`71-contract-receipt-sales-project-page.sql` 的同配置写法）。
- **列数随业务页面口径同步**：业务页面 1 列展示的，审批页面配置 `config.sections[].columns` MUST = 1 且字段 `span` 显式收敛为 1；MUST NOT 在迁移脚本里照抄其它单据的 2 / 3 列模板——重跑脚本会把已在设计器里调好的单列版式覆盖回多列。字段数变化后同样要复核列数仍与业务页面一致。
- 迁移脚本 MUST 幂等并在执行前备份 settings 库相关表；执行后 MUST 调 `GET /internal/approval/instances/{id}/context?viewerId=<申请人>` 核对字段值、labels 与 tableModes 再收尾。**审批配置未同步的字段变更视为未完成，MUST NOT 交付。**

## 合同主信息必填与往来单位角色口径（2026-11-27 落地）

- 新建合同（`POST /api/contract/contracts`）除备注外全部必填：合同名称、往来单位、所属项目、归属部门、负责人、签订/生效/到期日期；服务端 MUST 校验，前端校验不是唯一防线。
- 往来单位按合同类型校验角色：PURCHASE 只允许 SUPPLIER/BOTH，SALES 只允许 CUSTOMER/BOTH，不匹配拒绝保存（与前端弹窗过滤同口径）。
- 合同备注用独立字段 `note`（`contract_header.note varchar(200)`，迁移 50），MUST NOT 复用 `ContractSave.remark`——后者是「变更原因」只写入 `contract_change_log` 不落主表。局部更新未传 note 时保留原值，新建落空串；长度 >200 拒绝。

## 新建单据 org_code 服务端兜底口径（2026-11-27 落地，MUST）

- 所有带 `org_code` 的业务单据，服务端新建 MUST 落非空归属组织，MUST NOT 只信前端传值：查询统一 `applyOrgScope`（`org_code LIKE 'scopeCode%'`），空值必被过滤成空集（2026-11-27 采购计划新建后列表查不到即此根因——前端不传 orgCode、后端 `nvl(req.getOrgCode(),"")` 落空串）。
- 无父表可依赖的单据（采购计划等）MUST 在服务端按 `AccountContext` 从 EHR 员工→组织树反查当前登录人部门编码落 `org_code`，口径与 `myProfile` 一致；反查不到依次退回前端传值、账号数据范围根 `currentScopeCode()`，仍为空则拒绝保存或记录 warn，不允许静默落空串。
- 有父表/项目依赖的单据（合同→项目、清单/付款计划→合同头、物料→分类）沿用从父表带出 `org_code`，不必逐单反查；编辑时若原 `org_code` 非空 MUST 保持不变（编辑人不等于创建人时不漂移），只补历史空值。
- **主子表一体，子表查询不重复过滤（2026-11-27 落地，MUST）**：明细/清单/付款计划等子表归属 MUST 跟随主表，详情/列表查子表 MUST NOT 再单独 `applyOrgScope`——调用方已通过 `require(id)→assertCanAccessOrg` 或主表列表过滤完成校验，重复过滤会误伤历史空 `org_code` 子表（2026-11-27 采购计划 CGJH-2026-000006 的 3 条明细被过滤成 0，详情明细空、明细数 0、金额 0）。子表落库仍以主表 `org_code` 为准；历史空值用幂等 SQL 按主表回填。
- **采购计划转合同完整主信息（2026-11-27 落地，MUST）**：`PlanConvertRequest` 除 partnerCode/projectNo/dept/owner 外 MUST 接收 name/signedDate/effectiveDate/endDate/note/fileIds；`convert()` 以请求值优先、计划值兜底（合同名←计划名称、签订/生效日期←计划日期、到期日期←计划需求日期、附件←计划附件），`createForPlan` MUST 落完整字段，MUST NOT 固定 signedDate=now 而其余日期留空（转合同后编辑页日期为空即此根因）。转合同成功返回合同 VO 供前端切换编辑态，明细由后端复制计划清单，前端不重复写入。

## 当前登录人/部门默认带出口径（2026-11-27 落地）

- 所有「申请人/需求部门/归属部门」默认当前登录人及其部门时，MUST 由服务端按 `AccountContext.getAccountId()` 从 EHR 员工（`activeEmployees`）→ 组织树（`tree`）反查，提供 `GET /<域>/<资源>/my-profile` 端点（如 finance `/api/finance/expenses/my-profile`、contract `/api/contract/purchase-plans/my-profile`）。
- **MUST NOT 依赖前端用 `/api/auth/me` 的 `accountId` 本地匹配 EHR 员工**——雪花 ID 19 位在浏览器以 number 解析会丢精度，`String(accountId)` 匹配失败导致部门静默为空（2026-11-27 采购计划「需求部门」带不出来即此根因）。前端本地目录推导只作 EHR 不可用时的兜底。
- 服务端反查失败（账号上下文空 / EHR 无员工 / 员工无 orgId / 组织不存在）时返回空串字段并 `log.warn`，不抛异常拖垮表单；新建单据落库时以服务端反查值为准，前端传值仅兜底（审批按部门名称解析负责人，部门必须准确）。

## 财务报销特有口径（2026-11-27 落地）

- 报销类型 MUST 取 settings 字典 `finance.expense_type`；「类型 → 会计科目」映射只维护在字典项 `remark`（JSON `subjectCode`/`subjectName`），后端解析并校验 `fin_subject`，不得在财务服务本地建配置表或写死枚举。
- 报销单 `dept` 不再信任前端推导：`create`/`update` 先按 `AccountContext` 从 EHR 员工→组织反查补齐申请人/归属部门，空部门拒绝保存（审批模板按 `dept` 解析部门负责人）。
- 报销凭证附件 MUST 走业务代理 `/api/finance/expense/files/upload` → `FileApi.upload`，`bizType=finance_expense_attachment`、`ownerType=FIN_EXPENSE`；`fin_expense.file_ids` 只存 file_id，读时 `FileApi.sign` 生成临时 URL，缺存储策略会 8102。
- **报销审批撤回（2026-11-29 落地）**：超阈值报销走审批中心，发起 `buildApprovalStart` MUST 设 `applicantId=AccountContext.getAccountId()`（NULL 会 INSERT 失败且撤回校验「发起人==当前登录人」失败）。终审回调 `handleApprovalResult` 撤回 `result=3`（InstanceStatus.WITHDRAWN）回退 `PENDING→DRAFT` 可重新编辑提交，驳回/终止仍 `REJECTED`。审批信息反查 `GET /api/finance/expenses/{id}/approval`（`@Permit` LIST、`require(id)` 带 dataScope）用 `ApprovalApi.latest` 查 `finance.expense`/`finance.expense.senior` 双 bizType 取雪花 ID 最大，未发起返回 null，ID String 下发。settings 侧零改动。

## 合同附件特有口径（2026-11-27 落地）

- 合同模块用独立策略 `contract_attachment`（file_storage_policy），采购计划/合同/验收三类单据共用，以 `ownerType`（`CONTRACT_PURCHASE_PLAN`/`CONTRACT_HEADER`/`CONTRACT_ACCEPTANCE`）区分；业务表只存 `file_ids`，读时 `FileApi.sign` 签发临时预览 URL，缺策略上传报 8102。
- 上传代理放合同服务 `ContractFileController`，三个端点各自挂独立按钮权限 `contract:plan:attachment:upload`、`contract:ledger:attachment:upload`、`contract:item:attachment:upload`（分别挂在采购计划/合同台账菜单下），MUST NOT 复用新增/编辑权限码。
- 公共解析/签名收口到 `ContractAttachments`（Support 类，不拆接口）；局部更新未传 `fileIds` 时必须保留原值，采购计划转合同时把计划附件带入合同。

## 预算科目业务归属口径（2026-11-27 落地）

- 预算科目是**财务域主数据**（`fin_budget_subject`），只在 finance 模块维护、用于预算额度归集；MUST NOT 出现在采购计划、合同台账的新增/转单表单、列表或详情，前置业务员不掌握该概念。
- 合同域 MUST NOT 暴露预算科目选择接口（含代理 Controller / finance-client Feign 方法 / finance internal 端点）；合同/计划 DTO、VO、Service 参数 MUST NOT 携带 budgetSubject。数据库历史列可保留兼容存量数据，实体字段注明为历史列且不再写入。
- 「设计稿字段全补」以业务归属正确为前提：设计稿里若出现归属错误的字段（如合同/计划里的预算科目），须同步修正设计稿后再补字段，不照抄错误字段。

## 合同/财务闭环字段完整性口径（2026-11-27 落地）

- 设计稿明确画出的字段 MUST 全部落到正式实现，不允许只做流程闭环而缺字段；开新单据/主表前先与设计稿 `polaris-design-web/src/views/FinanceDesign.vue`、`data/financeDemo.ts` 逐字段对照。
- 合同侧关键字段：`contract_header.plan_no`（采购计划转合同正向链路，转单时由 `createForPlan(..., planNo)` 带入）、`contract_purchase_plan.plan_date`（设计稿 `date`）、付款计划 `summary`/`voucher_no`/`file_ids`、验收单 `voucher_no`。
- 财务侧关键字段：`fin_expense` 的 `expense_type`/`reason`/`invoice_type`/`tax_rate`/`tax_amount`；`expense_reason` 与报销类型重复，新单不再写入，数据库列仅兼容存量数据。`fin_voucher` 的 `voucher_type`/`reviewer`/`poster`/`file_ids`；`fin_ar_ap` 的 `invoice_no`/`invoice_type`/`credit_days`/`due_date`；`fin_payment` 的 `stage`/`summary`/`due_date`/`source_doc_no`/`voucher_no`/`settle_method`/`file_ids`。
- 报销税额口径（2026-11-27 追加）：`tax_amount = amount × tax_rate / 100`，`tax_rate` 字典 value 为百分数（3 表示 3%），保留 2 位小数 HALF_UP；create/update 均由服务端计算，**MUST NOT 信任客户端传入的 taxAmount**，前端只做只读展示。
- 应收应付表单下拉口径（2026-11-27 追加）：账号/角色下拉必须来自主数据——合同域经 `PartnerApi.options(role, status, accountId)` 代理给财务 `/api/finance/partners/options`，调用方传当前 `AccountContext`，被调方用 `scopeCodeOf(accountId)` + `applyOrgScope(..., scopeCode)` 过滤（internal Feign 无 X-Account-Id，直接走当前上下文会 fail-closed 空集），role 匹配时同时包含 BOTH；合同号走 `ContractApi.options(accountId)`，会计科目走财务 `fin_subject`；账期档位新建 settings 字典 `finance.credit_period`（value 为天数 30/60/90/180/365），需加入 `PublicReferenceController.DICT_ALLOWED` 并随迁移重启 settings。
- 应收应付手工建单口径（2026-11-28 用户定稿）：表单除摘要外全必填（类型/合同/往来单位/金额/会计科目/发票号/发票类型/账期天数/到期日/发生日期/归属部门），服务端 `ArApServiceImpl.create(req, true)` 走 `validateStrict` 同口径校验；内部自动建单（`createFromAcceptance`、`/internal/finance/receivables/create`）仍走宽松 `create(req)`，MUST NOT 被严格校验误伤。
- **内部自动建单 type MUST 用 `AR`/`AP` 枚举（2026-11-28 线上故障）**：`InternalFinanceController` 等内部端点构造 `ArApSave` 时 `setType` 必须传 `"AR"`/`"AP"`，MUST NOT 传中文「应收/应付」——`ArApServiceImpl.validate()` 只认英文枚举，传中文直接 400，会让销售验收推应收全部失败并写 `ar_error`（用户被迫手工建单）。销售合同「当前应收」口径：`ContractOptionsController.options()` 对 SALES 合同用 `ArApService.createdArAmount(contractNo)`（该合同下非删除 AR 单金额合计）重算 `pendingAmount = 清单合计 − 已建应收`，合同侧 `pendingAmount` 只扣付款计划、销售无付款计划恒等于清单合计，不扣已建应收会重复建单。
- 应收应付金额带出口径（2026-11-28）：`ContractServiceImpl.optionsForAccount` 除 `partnerName` 外批量补 `amount/paidAmount/inFlightAmount/pendingAmount`，口径与台账 decorate 相同（清单合计 − 已付款 − 在途付款），只查金额子表、MUST NOT 调 decorate（internal 无上下文且附件签名无意义）；财务 `/api/finance/contracts/options` 透出，供单据表单自动带出「当前应付」；剩余金额纯前端派生不落库。
- 应付单按单笔付款申请建单（2026-11-28 用户定稿，同日改为按剩余额度分批建单）：手工 AP MUST 选单笔付款申请，合同域 `/internal/contract/payment-plans/payable-options`（`PaymentPlanService.payableOptions`）只出 `APPROVED`（已审批待付）、按显式 accountId 解析数据范围；财务 `/api/finance/ar-ap/payment-plan-options` **不再剔除已建单**，改为按 `paymentPlanCreatedAmount(planNo)`（该 FK 单已建应付金额合计，逻辑删除不计）算 `remainAmount = amount - created`，只出 remain>0 的候选，DTO 透出 `createdAmount/remainAmount`。`validateStrict` → `validatePaymentPlan` 防重口径为「累计已建 + 本次 > 申请金额即拒绝」（非「存在即拒绝」），同一 FK 单可分批建多张应付单（如申请 73,200 已建 3,200，剩余 70,000 可再建）；`fin_ar_ap.payment_plan_no`（SQL63）仍记录来源。AR 无付款申请，仍用合同 `pendingAmount`。内部自动建单（`create(req)`）不受此约束。
- 应收应付选合同带出往来单位（2026-11-28）：`ContractApi.options` 的 `ContractDTO` 带 `type` + `partnerName`，`optionsForAccount` 批量查 `ContractPartner` 补 `partnerName`（不调 decorate，internal 无上下文）；财务 `/api/finance/contracts/options` 透出这两字段；应付只选 PURCHASE、应收只选 SALES，往来单位由合同带出且服务端以此为准。
- `fin_ar_ap` 附件（2026-11-28）：SQL 迁移 62 加 `file_ids`（逗号分隔 file_id），`ArApSave.fileIds` 落库 `normalizeFileIds`、`ArApVO.fileIds` + `attachmentUrls` 由 `fileApi.sign` 签发；上传走 `/api/finance/files/ar-ap/upload`（沿用 `FINANCE_AR_AP_WRITE`，不新增权限码）。
- 跨服回写链：财务域过账/建单后经 internal token 端点回写合同域 `POST /internal/contract/payment-plans/{id}/writeback`（源单号/凭证号/状态）与 `POST /internal/contract/acceptances/{no}/posted?voucherNo=`，合同域不自造 YS/FK/凭证号。财务 AP 过账/核销 MUST 在事务提交后按 FK 单号调 `POST /internal/contract/payment-plans/by-no/{no}/writeback` 回写累计入账额；同一 FK 单分批建 AP 时，`contract_payment_plan.settled_amount` 累计 POSTED/PAID 金额，未覆盖整笔申请 MUST 保留 APPROVED 且把差额留在在途，覆盖后才推进 POSTED/PAID，台账已入账/在途与自动完成判定 MUST 按该字段派生（2026-11-28 线上「财务已付但合同已入账 0、执行中不完成」即因端点存在但财务从未调用）。
- 核销口径（2026-11-28 用户定稿，MUST）：`ArApServiceImpl.writeOff()` **只结清当前单据本身**（按 `req.amount` 累加 `written_off_amount`，全额则 `status=PAID`），MUST NOT 按 FIFO/MANUAL 挑同单位同类型其它单据当目标并双重记账——旧实现点 YF-000010 会把同单位最早的 YF-000007 也核销、点 YF-000009 会冲抵 YF-000008，属误伤；`targetNo` 仅保留 DTO/前端兼容字段，服务端忽略。跨服 `writeOffByNo` 复用同一口径。
- 字典字段（凭证类型/报销类型/发票类型/税率/结算方式/付款阶段）存字典 value，CSV `remark` 仅承载映射；需前端跨应用读取的字典 MUST 加入 `PublicReferenceController.DICT_ALLOWED` 白名单。
- 设计稿自身只有对象描述、无真实表单/接口的部分（报销明细行、凭证借贷分录、薪资计提单、演示报表）不属"补字段"范围，需作为新功能单独立项。
- 合同付款计划（2026-11-27 追加）：付款阶段存 `contract.payment_stage` 字典 value，`stage`/`dueDate`/`amount` 均必填；`amount` 语义是「本期付款金额」，MUST <= 合同剩余金额（合同金额 - 已付 - 在途，与合同台账 `pendingAmount` 同口径），保存/更新均在服务端校验，更新时把当前未付未计划在途的计划金额加回避免自占。

## 层级编码查询口径（2026-11-27 落地）

- 合同物料分类/物料采用层级前缀编码：分类码 `01`/`0101`/`010101`（一级/二级/三级，逐层拼 2 位），物料码 = 三级分类码 + 6 位流水（如 `010101000001`）。这套编码的设计目的就是让"选中任意级分类查该分类及全部子孙分类下的数据"用一次前缀 like 完成。
- **按分类查物料 MUST 用编码前缀 `likeRight(code)`**（`ContractMaterial.code like '<分类码>%'`），MUST NOT 递归 `parent_id` 拼子孙 ID 再 `in` 查询——前缀 like 更直接、与编码设计一致，且天然支持任意层级。查前先 `selectById` 校验分类存在并 `assertCanAccessOrg(category.orgCode)`，查时照常 `applyOrgScope` 过滤物料 `org_code`。
- 前端 MUST 对任意层级分类（一/二/三级）都发查询请求，MUST NOT 写死"只有选中三级分类才查物料"——否则选中一/二级时列表永远空（2026-11-27 物料维护页曾因此显示"该分类及其下级分类下暂无物料"被要求整改）。
- 选料弹窗（`MaterialService.search`）因有"停用分类下物料不可选"约束，仍走 `withDescendantCategoryIds` + `enabledCategoryIds().retainAll` 口径，不改为纯前缀 like；该场景的父子子孙查询与"按分类查物料"是两套口径，勿混用。

## 服务台派单口径（2026-12-02 用户定稿）

- 分派规则保持简单：**指定某个人 + 负责哪些服务事项 + 负责哪些申请人部门**，按事项编码/分类前缀与部门名称命中，优先级倒序取第一条；值班表、坐席负载、服务组不参与主派单链。
- `svc_assignment_rule` 用 `item_codes`/`dept_names` 逗号分隔存储（DTO/VO 用 `List<String>`），兼容存量 `item_code`；`resolveHandler(itemCode, category, deptName)` MUST 用工单申请人部门匹配，不用受理组织。
- 新增列写幂等迁移（`information_schema` 判断后 ALTER + 存量回填），生产 `sql.init.mode=never` 不靠启动建表。

## 资源索引

- `references/backend-guide.md`：后端完整规范与项目特有坑清单。
- `references/common-code-patterns.md`：从源码实证的公共模式与服务差异（含路径证据）。
- `references/new-feature-guide.md`：平台能力决策表、调用契约、后端交付自查。
- `references/inter-service-api.md`：跨服务接口提供规范（build client、internal 鉴权、精度坑）。
- `references/platform-capabilities.md`：后端视角的横向能力复用清单。
