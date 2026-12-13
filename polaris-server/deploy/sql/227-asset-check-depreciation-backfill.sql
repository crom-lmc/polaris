-- 227 盘点/折旧历史数据迁移（2026-12-13）
-- 依赖：先执行 226-asset-check-depreciation-loop.sql。
-- 口径：历史数据一律标为终态 + HISTORICAL，避免财务 worker 扫描时重复生成凭证/待办。
--   盘点：PROCESSING/DONE/RECHECK → DONE，finance_status=HISTORICAL；盘盈盘亏历史不再补发待办。
--   折旧：已有 voucher_no 的历史明细 → status=POSTED，finance_status=HISTORICAL；无凭证号的保持原状不误标成功。

-- 备份
CREATE TABLE IF NOT EXISTS polaris_asset.ast_check_bak_20261213 AS SELECT * FROM polaris_asset.ast_check;
CREATE TABLE IF NOT EXISTS polaris_asset.ast_depreciation_bak_20261213 AS SELECT * FROM polaris_asset.ast_depreciation;

-- 盘点历史：全部迁移为已完成终态，历史态不再触发联动
UPDATE polaris_asset.ast_check
SET status = 'DONE', finance_status = 'HISTORICAL', finance_error = '', finance_retry_count = 0
WHERE deleted = 0 AND (finance_status IS NULL OR finance_status = 'NONE' OR finance_status = '');

-- 折旧历史：已有凭证号的行按已过账终态；无凭证号的保持 NONE（后续可走新审批闭环补生成）
UPDATE polaris_asset.ast_depreciation
SET status = 'POSTED', finance_status = 'HISTORICAL', finance_error = '', finance_retry_count = 0
WHERE deleted = 0 AND finance_status IN ('NONE','') AND voucher_no IS NOT NULL AND voucher_no <> '';

SELECT '227 asset check & depreciation backfill done' AS result;
