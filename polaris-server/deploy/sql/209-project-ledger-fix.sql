-- 2026-12-06 项目台账口径修正（幂等，按固定项目编码更新）
-- 问题：项目名为"2026年3号建设项目"式流水模板；status=非法值 EFFECTIVE 导致前端"执行中0个"；
--       team_code 全空、cost_center_code=CC- 前缀无效；预算仅几十万但归集合同上亿，执行率失真。
-- 口径：项目名=公司主体+业务中心+建设内容，无年份流水号；status=ACTIVE（合法字典值）；
--       team_code=真实 EHR PROJECT 节点；cost_center_code=公司主体编码；预算=已入账/目标执行率。
-- 备份：bak_209_contract_project（仅首次执行建表，含原始 15 行）

USE polaris_contract;

CREATE TABLE IF NOT EXISTS bak_209_contract_project LIKE contract_project;
INSERT INTO bak_209_contract_project
SELECT cp.* FROM contract_project cp
WHERE cp.code LIKE 'XM-%'
  AND NOT EXISTS (SELECT 1 FROM bak_209_contract_project b WHERE b.id = cp.id);

UPDATE contract_project SET name='北京研发中心移动办公终端升级专项', status='ACTIVE', team_code='XC0001000200010003', cost_center_code='XC00010002', budget_amount=24089307.97, updated_at=NOW() WHERE code='XM-2022-001' AND deleted=0;
UPDATE contract_project SET name='上海交付中心存储资源池扩容专项', status='ACTIVE', team_code='XC0001000600020002', cost_center_code='XC00010006', budget_amount=8251747.95, updated_at=NOW() WHERE code='XM-2022-002' AND deleted=0;
UPDATE contract_project SET name='广州园区网络基础设施升级专项', status='ACTIVE', team_code='XC0001000700010002', cost_center_code='XC00010007', budget_amount=38112953.82, updated_at=NOW() WHERE code='XM-2022-003' AND deleted=0;
UPDATE contract_project SET name='广州创新中心办公终端换新专项', status='ACTIVE', team_code='XC0001000700010001', cost_center_code='XC00010007', budget_amount=35523699.32, updated_at=NOW() WHERE code='XM-2023-001' AND deleted=0;
UPDATE contract_project SET name='广州研发中心研发存储扩容专项', status='ACTIVE', team_code='XC0001000700010003', cost_center_code='XC00010007', budget_amount=16343091.58, updated_at=NOW() WHERE code='XM-2023-002' AND deleted=0;
UPDATE contract_project SET name='西安总部基础平台网络改造专项', status='ACTIVE', team_code='XC0001000100010001', cost_center_code='XC00010001', budget_amount=79149335.75, updated_at=NOW() WHERE code='XM-2023-003' AND deleted=0;
UPDATE contract_project SET name='广州测试中心终端装备升级专项', status='ACTIVE', team_code='XC0001000700010004', cost_center_code='XC00010007', budget_amount=75525577.65, updated_at=NOW() WHERE code='XM-2024-001' AND deleted=0;
UPDATE contract_project SET name='西安业务中台数据底座扩容专项', status='ACTIVE', team_code='XC0001000100010002', cost_center_code='XC00010001', budget_amount=25584504.34, updated_at=NOW() WHERE code='XM-2024-002' AND deleted=0;
UPDATE contract_project SET name='北京研发中心网络体验优化专项', status='ACTIVE', team_code='XC0001000200010001', cost_center_code='XC00010002', budget_amount=124304555.15, updated_at=NOW() WHERE code='XM-2024-003' AND deleted=0;
UPDATE contract_project SET name='西安质量中心测试终端升级专项', status='ACTIVE', team_code='XC0001000100010003', cost_center_code='XC00010001', budget_amount=111017430.32, updated_at=NOW() WHERE code='XM-2025-001' AND deleted=0;
UPDATE contract_project SET name='北京数据智能平台存储扩容专项', status='ACTIVE', team_code='XC0001000200010002', cost_center_code='XC00010002', budget_amount=42774474.78, updated_at=NOW() WHERE code='XM-2025-002' AND deleted=0;
UPDATE contract_project SET name='上海研发中心开发环境网络升级专项', status='ACTIVE', team_code='XC0001000600020001', cost_center_code='XC00010006', budget_amount=230488892.51, updated_at=NOW() WHERE code='XM-2025-003' AND deleted=0;
UPDATE contract_project SET name='北京总部AI办公终端规模化部署专项', status='ACTIVE', team_code='XC0001000200010003', cost_center_code='XC00010002', budget_amount=217317686.94, updated_at=NOW() WHERE code='XM-2026-001' AND deleted=0;
UPDATE contract_project SET name='上海交付中心分布式存储平台建设专项', status='ACTIVE', team_code='XC0001000600020002', cost_center_code='XC00010006', budget_amount=80969905.59, updated_at=NOW() WHERE code='XM-2026-002' AND deleted=0;
UPDATE contract_project SET name='广州数据中心高速交换网络升级专项', status='ACTIVE', team_code='XC0001000700010002', cost_center_code='XC00010007', budget_amount=174283668.03, updated_at=NOW() WHERE code='XM-2026-003' AND deleted=0;

-- 预算二次校准：上面首版预算按连表 SUM 放大的金额计算，此处按后端实际「已入账」口径（PAID/POSTED 整笔，其余取 settled_amount）重算，
-- 使执行率落在 38%~74%。以本段为准，可重复执行。
UPDATE contract_project SET budget_amount=12044653.98 WHERE code='XM-2022-001' AND deleted=0;
UPDATE contract_project SET budget_amount=4125873.98 WHERE code='XM-2022-002' AND deleted=0;
UPDATE contract_project SET budget_amount=19056476.91 WHERE code='XM-2022-003' AND deleted=0;
UPDATE contract_project SET budget_amount=17761849.66 WHERE code='XM-2023-001' AND deleted=0;
UPDATE contract_project SET budget_amount=8171545.79 WHERE code='XM-2023-002' AND deleted=0;
UPDATE contract_project SET budget_amount=39574667.87 WHERE code='XM-2023-003' AND deleted=0;
UPDATE contract_project SET budget_amount=37762788.82 WHERE code='XM-2024-001' AND deleted=0;
UPDATE contract_project SET budget_amount=12792252.17 WHERE code='XM-2024-002' AND deleted=0;
UPDATE contract_project SET budget_amount=62152277.57 WHERE code='XM-2024-003' AND deleted=0;
UPDATE contract_project SET budget_amount=55508715.16 WHERE code='XM-2025-001' AND deleted=0;
UPDATE contract_project SET budget_amount=21387237.39 WHERE code='XM-2025-002' AND deleted=0;
UPDATE contract_project SET budget_amount=115244446.25 WHERE code='XM-2025-003' AND deleted=0;
UPDATE contract_project SET budget_amount=108658843.47 WHERE code='XM-2026-001' AND deleted=0;
UPDATE contract_project SET budget_amount=40484952.80 WHERE code='XM-2026-002' AND deleted=0;
UPDATE contract_project SET budget_amount=174283668.03 WHERE code='XM-2026-003' AND deleted=0;

-- 归属组织修正：org_code 应为项目组所属部门（DEPARTMENT），team_code 保留 PROJECT 节点、cost_center_code 保留公司主体。
-- 三列语义区分：归属组织=研发部、项目组=XX项目、成本中心=XX公司。可重复执行。
UPDATE contract_project p
JOIN ehr.ehr_org_node t ON t.code = p.team_code AND t.deleted = 0
JOIN ehr.ehr_org_node d ON d.id = t.parent_id AND d.deleted = 0
SET p.org_code = d.code, p.updated_at = NOW()
WHERE p.deleted = 0 AND p.code LIKE 'XM-%' AND d.type = 'DEPARTMENT';
