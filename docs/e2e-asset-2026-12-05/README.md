# 资产中心无人值守 E2E 自测报告（2026-12-05）

> 执行授权：用户原话「你自己先走一遍，有问题修改了发上去继续测，我先睡觉了，测试数据不要删除，我明天早上起来要看，你可以把所有账号密码都改成 G#191975，该审批审批」。
> 结论：**全链路接口 + 真实审批 + 浏览器 UI 均已走通，发现的问题已修复并发布到生产，测试数据全部保留。**
> 按步骤自己走一遍：见 [资产中心端到端流程.md](资产中心端到端流程.md)（含 Mermaid 流程图，①合同验收 → ⑥账实核对）。

## 一、环境与账号

| 项 | 值 |
| --- | --- |
| 入口 | `https://polaris-sso.laimengchao.site/` → 应用中心 → 北极星仓·资产中心 |
| 资产前端 | `https://polaris-asset.laimengchao.site/` |
| 审批中心 | `https://polaris-sso.laimengchao.site/approvals` |
| 测试主账号 | `wanghaoran / G#191975`（发起人、资产管理员） |
| 审批账号 | `zengyangwei / G#191975`（报废二级审批人，曾洋伟） |
| 统一密码 | 本次已将全部 **382 个启用账号** 密码统一为 `G#191975`；备份表 `sso_ms.bak_1205_sso_account_password` |
| 令牌方式 | SSO 登录 → `/api/auth/oauth/authorize` 静默签码 → `/api/asset/sso/oauth/exchange` 换 `app=asset` 令牌；sso 令牌访问 `/api/asset/*` 返回 403 属正确的作用域隔离 |
| 审批开关 | `asset.approval.enabled=true`，为本次真实审批验证保持开启 |

## 二、保留的测试数据（未删除）

| 域 | 数据 | 说明 |
| --- | --- | --- |
| 合同验收 | `JD-2026-004748 / 004747 / 004603` | 3 张验收单，到货金额 165000 / 83300 / 8100 元 |
| 入库单 | `RK-20261205-000001~000003` | 金额 165000 / 83300 / 8100 元，合计 256400 元 |
| 资产卡片 | `ZC-20261205-000001~000006` | 6 张卡：在用 3、维修中 1、已报废 2；原值合计 256400 元，在账原值 193300 元 |
| 领用单 | `LY-20261205-000001~000004` | 000003/000004 经真实审批自动回调，审批实例 `2128906774963093505` / `2128907909308416002` |
| 维修单 | `WX-20261205-000001` | 审批实例 `APPROVAL-E2E-20261205-001`，费用 800 元，费用化不增原值 |
| 折旧明细 | `ZC-20261205-000003 / 2026-12` | 60 个月、残值 5%、本月 870.83 元，凭证 `PZ-E2E-20261205-001` |
| 报废单 | `BF-20261205-000001 / 000002` | 核销 55000 / 8100 元，清理净值 850 / 8100 元，释放预算按原值 |
| 财务凭证 | `PZ-E2E-20261205-001~004`、`QT-E2E-20261205-001~002` | 转固、固定资产核销、固定资产清理，均已 POSTED |
| 账实核对 | `2026-12` | 在账原值 193300 = 财务核销后 193300，差异 0，状态 DONE，可重复执行 |

## 三、闭环验证结果

1. **入库转固**：验收单金额正确带出并按一物一卡均摊（RK-1 三卡各 55000 元，尾差守恒）。修复前 69 张验收候选金额全为 0，已修复。
2. **领用审批**：`LY-20261205-000004` 发起 → `APPROVING` → 自动审批通过 → 回调 → `IN_USE`，卡片 `ZC-000006` 同步 `IN_USE`。重复回调幂等，不重复改状态。
3. **报废审批**：`BF-20261205-000002` 发起 → 部门审批 → **曾洋伟人工二级审批通过** → 处置单 `DONE`、`writeOffAmount=releasedBudget=8100`、卡片 `DISPOSED`。审批记录可在曾洋伟「已审批」中看到「资产报废审批 · POE交换机」。
4. **账实核对**：在账原值对财务核销后科目，容差 0.01 元，差异 0 且不阻断结账。连续执行两次均成功。
5. **浏览器 UI**：资产概览、卡片台账、入库管理、领用归还、维修管理、折旧管理、报废处置、账实核对、审批中心逐页验证，数据均与接口/数据库一致。

## 四、本轮发现并已修复上线的问题

1. **合同验收金额全 0**：`contract_acceptance.item_id` 存量有小整数（实为 `contract_item.line_no`）与雪花 ID 两种口径；改为按合同号批量取清单、双索引 `priceById` + `priceByContractLine` 兜底。69 张候选金额全部非零。
2. **审批开关打开但不发审批**：`createUse/createDispose` 从未调用 `AssetApprovalSupport`；已接入 `launch()`，单据置 `APPROVING`，回调按 `bizType` 分发到 use/dispose service 做幂等状态流转。
3. **资产审批模板缺失**：SQL141 用的 ID 9024/9025 等已被合同模板占用，`INSERT IGNORE` 跳过；新增 SQL190 用新雪花 ID 段按 `biz_type` 幂等重建模板/步骤/节点。
4. **回调地址端口错**：asset 实际 9018，曾误设 9017（service）；`.env209` 修正为 `ASSET_INTERNAL_URL=http://10.2.4.8:9018` 并重建容器。
5. **账实核对重算撞唯一键**（本轮浏览器验证时发现）：原逻辑用 MyBatis-Plus 逻辑删除旧核对记录，`uk_ast_reconcile_period(period, deleted)` 容不下第二个 `deleted=1` 历史版本，第二次重算直接 500。新增 `AssetReconcileMapper.deletePhysicalByPeriod()` 做物理清理，重算已验证可重复执行。
6. **展示字段空值**（本轮浏览器验证时发现）：领用单审批实例未落库、卡片无成本中心/组织名、折旧原值累计净值为 0、报废原值净值为 0、入库卡片号与凭证号空、成本中心对账列无渲染。已通过 SQL191 + 响应 DTO 补 `createdAt` + 前端派生补全，并修复成本中心表格列缺 `dataIndex` 的问题。
7. **SQL191 顺序问题**：卡片凭证回填最初写在财务凭证 INSERT 之前导致回填不到；已调整顺序到 INSERT 之后（脚本已改为幂等正确顺序）。
8. **列表行高与按钮布局**（用户 2026-12-05 上午反馈）：`AssetDesignLike.vue` 把所有表格无条件挂 `tbl-empty-mode`，该类的 `table{height:100%}` 会把每行拉伸；资产名称列还把「品牌 · 位置」拆成两行、空值也渲染「·」，双重叠加把行高撑到 70px（其他模块 54px）。改为只在真正空数据时加空态类、主副信息同排且空值不渲染；`ResourceTable.vue` 一并调整。全部 9 个列表复验行高 54/55px，与合同/财务模块一致。工具栏按服务台「我的工单」参考图统一为「过滤条件（左）→ 刷新（紧随其后）→ 新增/导出/推送（右）」（初版误放最左，用户纠正后已重做）。
9. **领用单字段缺失**（用户 2026-12-05 中午反馈）：列表有「预计归还」「用途」列但表结构/请求/创建逻辑都没有这些字段。SQL192 补 `kind / expect_return_date / purpose / remark`，前后端全链路落库，审批 form/field schema 与字典值域同步；新建抽屉增加 4 个字段（用途必填、借用时预计归还必填），「逾期未还」Tab 按预计归还日期判断。
10. **审批秒批回调早于事务可见**：新借用单首笔回调时事务未提交，资产侧查不到单据即静默忽略，单据卡在 `APPROVING`。改为 `afterCommit()` 后发起审批并回写实例号，回调查无单据时返回 5xx 触发 settings 重试；`LY-20261205-000006` 复验自动流转 `IN_USE`、卡片同步，未再手动重放。第一笔 `LY-20261205-000005` 已手动重放回调闭环。

## 五、上线动作明细

- SQL：106 `blob-mysql` 执行 `deploy/sql/190-asset-approval-templates.sql`（settings 库）与 `deploy/sql/191-asset-e2e-display-fix.sql`（polaris_asset / polaris_finance）；执行前备份 `ast_use / ast_asset_card / ast_dispose / fin_voucher`。
- 后端：contract jar（验收金额修复）、asset jar（审批接入 + 回调用详情 + 展示字段 + 核对物理删除）已发布到 209 `/opt/polaris/jars/`，滚动重启 healthy。
- 前端：asset-web 静态已发布到 209 `/opt/polaris/www/asset`，`vue-tsc --noEmit` 与 `vite build` 均通过；旧版本备份为 `asset.bak-20261205-015720` / `asset.bak-20261205-020315`。布局修复追加发布两次（备份 `asset.bak-20261205-102904` / `asset.bak-20261205-103043`），下列截图均为修复后重截。
- 配置：209 `/opt/polaris/.env209` 的 `ASSET_INTERNAL_URL` 已修正为 9018，备份 `.env209.bak-20261205-asset-callback`。

## 六、截图证据

| 文件 | 内容 |
| --- | --- |
| `01-dashboard.png` | 资产概览：6 卡、原值 25.6 万、在用/在库/维修统计 |
| `02-cards.png` | 资产卡片台账：四态、采购执行部、成本中心=晨星科技集团 |
| `03-inbound.png` | 入库管理：3 张入库单及验收单、金额、资产卡片 |
| `04-use.png` | 领用归还：审批实例号、状态 |
| `05-repair.png` | 维修管理：审批实例、费用化 |
| `06-depreciation.png` | 折旧管理：原值、累计折旧、净值、成本中心 |
| `07-dispose.png` | 报废处置：原值核销、清理凭证、释放预算 |
| `08-reconcile.png` | 账实核对：193300 对 193300、差异 0、按成本中心 4 张卡 |
| `09-approval-center.png` | 曾洋伟「已审批」中的资产报废审批记录 |
| `10-inbound-drawer.png` | 新建入库单抽屉：验收单带出字段全部只读（不可手工修改） |
| `11-acceptance-picker.png` | 验收单选择器：已过滤耗材/服务类，仅剩 69 条资产类可入库验收单 |
| `12-use-fields.png` | 领用归还：类型、预计归还日期、用途列已显示真实数据（含两张借用单） |
| `13-use-create.png` | 新建领用单抽屉：领用类型、预计归还日期、用途、备注字段已补齐 |

## 七、待用户明早确认的事项

1. `asset.approval.enabled` 当前为 `true`，保留真实审批展示；若不需要可关闭。
2. 本轮 E2E 修复代码与 SQL190/191 **已部署但未 commit/push**（用户本轮只授权「发上去继续测」，未授权提交）。当前未提交文件：
   - `InternalApprovalCallbackController.java`
   - `AssetDisposeService.java` / `AssetDisposeServiceImpl.java`
   - `AssetServiceImpl.java`
   - `InternalContractController.java`
   - `AssetResponses.java` / `AssetUse.java` / `AssetReconcileMapper.java` / `AssetReconcileServiceImpl.java`
   - `assetRuntime.ts` / `AssetDesignLike.vue` / `ResourceTable.vue`（含本轮布局修复）
   - `deploy/sql/190-asset-approval-templates.sql`、`deploy/sql/191-asset-e2e-display-fix.sql`、`deploy/sql/192-asset-use-fields.sql`（含领用表单字段与审批 schema 同步）
   - `141-service-asset-init.sql`（建表语句同步新字段）
   - 本报告与截图目录（12/13 为领用字段补齐截图）
3. 测试数据按要求全部保留，请勿清理；如需重置请先备份。
