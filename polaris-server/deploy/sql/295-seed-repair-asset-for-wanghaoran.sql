-- ============================================================
-- 295 补造一条「维修中」资产卡片（王浩然名下）
-- 背景：线上 ast_asset_card 全部 1060 条无任何 REPAIR 状态资产，
--       导致 App「我的资产 → 维修中」筛选结果为空。
-- 口径：固定 ID 7400000000000901 + 固定资产编号，DELETE+INSERT 幂等，可重复执行。
--       保管人、部门、组织编码沿用王浩然现有卡片，状态置 REPAIR。
-- ============================================================
SET NAMES utf8mb4;

USE polaris_asset;

DELETE FROM ast_asset_card WHERE id = 7400000000000901;

INSERT INTO ast_asset_card
  (id, asset_no, name, category, spec, unit, original_value, dept_name, custodian, status, source_no, accept_no, contract_no, voucher_no, org_code, created_at, updated_at, deleted)
VALUES
  (7400000000000901, 'ZC-20260301-000901', '笔记本电脑（送修）', 'IT设备', 'ThinkPad L14 / 16G / 512G', '台', 6800.00, '基础平台项目', '王浩然', 'REPAIR', '', '', '', '', 'XC0001000100010001', '2026-03-01 09:00:00', '2026-03-01 09:00:00', 0);

-- 校验：王浩然名下应有 1 条维修中资产
SELECT id, asset_no, name, status, custodian FROM ast_asset_card WHERE custodian='王浩然' AND status='REPAIR' AND deleted=0;
