-- ============================================================
-- 91-fix-contract-project-no.sql  回填合同「所属项目」（幂等）
-- 问题：88 造数把 contract_header.project_no 全部写死空串，列表「所属项目」列显示「未关联」
-- 修复：按合同类型(PURCHASE/SALES)+年份，把 74 条合同轮询分配到同类型同年份的真实项目编码
-- 幂等：UPDATE ... WHERE project_no 为空；重复执行不改变已填值
-- 执行：mysql --default-character-set=utf8mb4 polaris_contract < 本文件
-- 备份：执行前备份 polaris_contract.contract_header
-- ============================================================
SET NAMES utf8mb4;

UPDATE `contract_header` SET `project_no`='PRJ-202219-000003', `updated_at`=NOW() WHERE `id`=2026113000000800001 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202249-000005', `updated_at`=NOW() WHERE `id`=2026113000000800002 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202294-000001', `updated_at`=NOW() WHERE `id`=2026113000000800003 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202219-000003', `updated_at`=NOW() WHERE `id`=2026113000000800004 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202249-000005', `updated_at`=NOW() WHERE `id`=2026113000000800005 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202294-000001', `updated_at`=NOW() WHERE `id`=2026113000000800006 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202316-000011', `updated_at`=NOW() WHERE `id`=2026113000000800015 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202318-000009', `updated_at`=NOW() WHERE `id`=2026113000000800016 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202356-000007', `updated_at`=NOW() WHERE `id`=2026113000000800017 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202316-000011', `updated_at`=NOW() WHERE `id`=2026113000000800018 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202318-000009', `updated_at`=NOW() WHERE `id`=2026113000000800019 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202356-000007', `updated_at`=NOW() WHERE `id`=2026113000000800020 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202316-000011', `updated_at`=NOW() WHERE `id`=2026113000000800021 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202466-000015', `updated_at`=NOW() WHERE `id`=2026113000000800028 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202468-000013', `updated_at`=NOW() WHERE `id`=2026113000000800029 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202487-000017', `updated_at`=NOW() WHERE `id`=2026113000000800030 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202466-000015', `updated_at`=NOW() WHERE `id`=2026113000000800031 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202468-000013', `updated_at`=NOW() WHERE `id`=2026113000000800032 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202487-000017', `updated_at`=NOW() WHERE `id`=2026113000000800033 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202466-000015', `updated_at`=NOW() WHERE `id`=2026113000000800034 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202536-000019', `updated_at`=NOW() WHERE `id`=2026113000000800042 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202581-000023', `updated_at`=NOW() WHERE `id`=2026113000000800043 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202582-000021', `updated_at`=NOW() WHERE `id`=2026113000000800044 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202536-000019', `updated_at`=NOW() WHERE `id`=2026113000000800045 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202581-000023', `updated_at`=NOW() WHERE `id`=2026113000000800046 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202582-000021', `updated_at`=NOW() WHERE `id`=2026113000000800047 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202536-000019', `updated_at`=NOW() WHERE `id`=2026113000000800048 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202581-000023', `updated_at`=NOW() WHERE `id`=2026113000000800049 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202582-000021', `updated_at`=NOW() WHERE `id`=2026113000000800050 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202629-000031', `updated_at`=NOW() WHERE `id`=2026113000000800060 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202638-000029', `updated_at`=NOW() WHERE `id`=2026113000000800061 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202656-000025', `updated_at`=NOW() WHERE `id`=2026113000000800062 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202694-000027', `updated_at`=NOW() WHERE `id`=2026113000000800063 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202629-000031', `updated_at`=NOW() WHERE `id`=2026113000000800064 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202638-000029', `updated_at`=NOW() WHERE `id`=2026113000000800065 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202237-000004', `updated_at`=NOW() WHERE `id`=2026113000000800007 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202240-000002', `updated_at`=NOW() WHERE `id`=2026113000000800008 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202267-000006', `updated_at`=NOW() WHERE `id`=2026113000000800009 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202237-000004', `updated_at`=NOW() WHERE `id`=2026113000000800010 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202240-000002', `updated_at`=NOW() WHERE `id`=2026113000000800011 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202267-000006', `updated_at`=NOW() WHERE `id`=2026113000000800012 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202237-000004', `updated_at`=NOW() WHERE `id`=2026113000000800013 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202240-000002', `updated_at`=NOW() WHERE `id`=2026113000000800014 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202313-000012', `updated_at`=NOW() WHERE `id`=2026113000000800022 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202369-000010', `updated_at`=NOW() WHERE `id`=2026113000000800023 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202375-000008', `updated_at`=NOW() WHERE `id`=2026113000000800024 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202313-000012', `updated_at`=NOW() WHERE `id`=2026113000000800025 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202369-000010', `updated_at`=NOW() WHERE `id`=2026113000000800026 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202375-000008', `updated_at`=NOW() WHERE `id`=2026113000000800027 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202421-000016', `updated_at`=NOW() WHERE `id`=2026113000000800035 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202426-000018', `updated_at`=NOW() WHERE `id`=2026113000000800036 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202496-000014', `updated_at`=NOW() WHERE `id`=2026113000000800037 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202421-000016', `updated_at`=NOW() WHERE `id`=2026113000000800038 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202426-000018', `updated_at`=NOW() WHERE `id`=2026113000000800039 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202496-000014', `updated_at`=NOW() WHERE `id`=2026113000000800040 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202421-000016', `updated_at`=NOW() WHERE `id`=2026113000000800041 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202512-000020', `updated_at`=NOW() WHERE `id`=2026113000000800051 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202546-000024', `updated_at`=NOW() WHERE `id`=2026113000000800052 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202587-000022', `updated_at`=NOW() WHERE `id`=2026113000000800053 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202512-000020', `updated_at`=NOW() WHERE `id`=2026113000000800054 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202546-000024', `updated_at`=NOW() WHERE `id`=2026113000000800055 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202587-000022', `updated_at`=NOW() WHERE `id`=2026113000000800056 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202512-000020', `updated_at`=NOW() WHERE `id`=2026113000000800057 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202546-000024', `updated_at`=NOW() WHERE `id`=2026113000000800058 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202587-000022', `updated_at`=NOW() WHERE `id`=2026113000000800059 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202616-000030', `updated_at`=NOW() WHERE `id`=2026113000000800066 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202638-000032', `updated_at`=NOW() WHERE `id`=2026113000000800067 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202675-000028', `updated_at`=NOW() WHERE `id`=2026113000000800068 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202687-000026', `updated_at`=NOW() WHERE `id`=2026113000000800069 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202616-000030', `updated_at`=NOW() WHERE `id`=2026113000000800070 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202638-000032', `updated_at`=NOW() WHERE `id`=2026113000000800071 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202675-000028', `updated_at`=NOW() WHERE `id`=2026113000000800072 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202687-000026', `updated_at`=NOW() WHERE `id`=2026113000000800073 AND (`project_no` IS NULL OR `project_no`='');
UPDATE `contract_header` SET `project_no`='PRJ-202616-000030', `updated_at`=NOW() WHERE `id`=2026113000000800074 AND (`project_no` IS NULL OR `project_no`='');
