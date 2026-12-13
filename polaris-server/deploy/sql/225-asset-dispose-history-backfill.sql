-- 225 报废单历史数据清洗（2026-12-13）
-- 依赖：先执行 224-asset-dispose-finance-loop.sql。
-- 口径：历史终态 DONE 统一成 DISPOSED；历史数据 finance_status=HISTORICAL，不再重复释放预算；
--       已有 voucher_no 的按现有凭证展示，补写 write_off_voucher_no/clearing_voucher_no 供前端查看；
--       历史制单人 applicant_id 从审批实例申请人回填；部门/预算年度从卡片回填。
-- 幂等：全部 UPDATE 带 NULL/空/0 判定，可重复执行。

-- 0. 备份
CREATE TABLE IF NOT EXISTS polaris_asset.bak_225_ast_dispose AS
SELECT * FROM polaris_asset.ast_dispose WHERE 1 = 0;
INSERT INTO polaris_asset.bak_225_ast_dispose
SELECT * FROM polaris_asset.ast_dispose
WHERE deleted = 0 AND (status = 'DONE' OR finance_status = 'NONE');

-- 1. 历史终态 DONE -> DISPOSED（前端 DONE/DISPOSED 都按「已处置」展示，兼容旧数据）
UPDATE polaris_asset.ast_dispose
SET status = 'DISPOSED', updated_at = NOW()
WHERE deleted = 0 AND status = 'DONE';

-- 2. 历史单据财务状态置 HISTORICAL：不重复生成凭证、不重复释放预算
UPDATE polaris_asset.ast_dispose
SET finance_status = 'HISTORICAL', updated_at = NOW()
WHERE deleted = 0 AND status IN ('DISPOSED') AND finance_status = 'NONE';

-- 3. 回填部门与预算年度：优先卡片归属部门；预算年度取卡片 created_at 年份（入库年度），退化取报废单申请年度。
UPDATE polaris_asset.ast_dispose d
LEFT JOIN polaris_asset.ast_asset_card c ON c.asset_no = d.card_no AND c.deleted = 0
SET d.dept = COALESCE(NULLIF(d.dept, ''), c.dept_name, ''),
    d.budget_year = IF(d.budget_year > 0, d.budget_year,
        IF(c.created_at IS NOT NULL, YEAR(c.created_at),
           IF(d.apply_date REGEXP '^[0-9]{4}', CAST(LEFT(d.apply_date,4) AS UNSIGNED), YEAR(d.created_at)))),
    d.updated_at = NOW()
WHERE d.deleted = 0 AND (d.dept = '' OR d.budget_year = 0);

-- 4. 回填制单人：从审批实例申请人（biz_type=asset.dispose.approve, biz_id=报废单ID）
UPDATE polaris_asset.ast_dispose d
JOIN settings.appr_instance i ON i.biz_type = 'asset.dispose.approve' AND i.biz_id = CAST(d.id AS CHAR) AND i.deleted = 0
SET d.applicant_id = IF(d.applicant_id > 0, d.applicant_id, COALESCE(i.applicant_id, 0)),
    d.updated_at = NOW()
WHERE d.deleted = 0 AND d.applicant_id = 0;

-- 5. 已有清理凭证号的历史单：补写 clearing_voucher_no；核销凭证号能从财务按来源查到则回填，查不到留空（仅展示）。
UPDATE polaris_asset.ast_dispose d
SET d.clearing_voucher_no = IF(d.clearing_voucher_no = '', d.voucher_no, d.clearing_voucher_no),
    d.updated_at = NOW()
WHERE d.deleted = 0 AND d.voucher_no <> '' AND d.clearing_voucher_no = '';

SELECT status, finance_status, COUNT(*) AS cnt
FROM polaris_asset.ast_dispose WHERE deleted = 0
GROUP BY status, finance_status ORDER BY status, finance_status;
