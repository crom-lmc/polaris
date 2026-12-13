-- 232 历史报废单回填审批实例关联（2026-12-13）
-- 背景：225 已为 118 张历史报废单补过审批实例（appr_no SP-20261205-000818 起，status=1 已通过），
--       但 ast_dispose.approval_instance_id 没回填，导致报废列表「查看审批」拿不到实例号，显示「暂无关联审批单」/打不开。
-- 口径：
--   1) 只回填 finance_status=HISTORICAL 且 approval_instance_id 为空的历史报废单；
--   2) 按 biz_type=asset.dispose.approve + biz_id=报废单ID 精确匹配已存在的审批实例（一对一，118:118）；
--   3) 审批实例本身不新建、不改动；只写业务表关联字段。
-- 幂等：仅 UPDATE 空值行，重复执行无副作用。

-- ---------- 1. 备份 ----------
CREATE TABLE IF NOT EXISTS polaris_asset.bak_232_ast_dispose_link AS
SELECT * FROM polaris_asset.ast_dispose WHERE 1 = 0;
INSERT INTO polaris_asset.bak_232_ast_dispose_link
SELECT * FROM polaris_asset.ast_dispose
WHERE deleted = 0 AND finance_status = 'HISTORICAL' AND approval_instance_id IS NULL;

-- ---------- 2. 回填关联 ----------
UPDATE polaris_asset.ast_dispose d
JOIN settings.appr_instance i
  ON i.deleted = 0
 AND i.biz_type = 'asset.dispose.approve'
 AND i.biz_id = CAST(d.id AS CHAR)
SET d.approval_instance_id = i.id
WHERE d.deleted = 0
  AND d.finance_status = 'HISTORICAL'
  AND d.approval_instance_id IS NULL;

-- ---------- 3. 校验 ----------
SELECT COUNT(*) hist_total,
       SUM(approval_instance_id IS NOT NULL) with_appr,
       SUM(approval_instance_id IS NULL) without_appr
FROM polaris_asset.ast_dispose
WHERE deleted = 0 AND finance_status = 'HISTORICAL';

SELECT d.no, d.approval_instance_id, i.appr_no, i.status
FROM polaris_asset.ast_dispose d
JOIN settings.appr_instance i ON i.id = d.approval_instance_id AND i.deleted = 0
WHERE d.deleted = 0 AND d.finance_status = 'HISTORICAL'
LIMIT 5;

SELECT '232 asset dispose history approval link done' AS result;
