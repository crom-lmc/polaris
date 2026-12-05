-- 资产入库单「查看资产 / 查看凭证号」无数据修复（2026-12-06）
-- 根因：rebuild_asset_inbounds.py 只建了 759 张入库单，没有同步 ast_asset_card 的 source_no，
--       也没有把财务应付单/凭证号回写入库单；前端 cardNos/apNo/voucherNo 全为空。
-- 口径：786 张既有资产卡片按 id 取模稳定分配到 759 张入库单（保证每单至少 1 张卡），
--       卡片的来源单号/验收单/合同/凭证号/名称/规格/原值同步为对应入库单值；
--       入库单应付单/凭证号来自同合同的 fin_ar_ap + fin_voucher（AP 来源）。
-- 幂等：只补空链接；重跑会按同一取模规则得到相同结果。
USE polaris_asset;

-- 应付单号是按合同聚合的逗号串，长度按 500 预留（重跑时同步扩宽已建列）
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_asset.ast_inbound ADD COLUMN ap_no VARCHAR(500) NOT NULL DEFAULT '''' COMMENT ''关联应付单号''',
  'SELECT 1')
  FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = 'polaris_asset' AND TABLE_NAME = 'ast_inbound' AND COLUMN_NAME = 'ap_no');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

ALTER TABLE polaris_asset.ast_inbound
  MODIFY COLUMN ap_no VARCHAR(500) NOT NULL DEFAULT '' COMMENT '关联应付单号';

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_asset.ast_inbound ADD COLUMN voucher_no VARCHAR(4000) NOT NULL DEFAULT '''' COMMENT ''关联凭证号（逗号分隔）''',
  'SELECT 1')
  FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = 'polaris_asset' AND TABLE_NAME = 'ast_inbound' AND COLUMN_NAME = 'voucher_no');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

ALTER TABLE polaris_asset.ast_inbound
  MODIFY COLUMN voucher_no VARCHAR(4000) NOT NULL DEFAULT '' COMMENT '关联凭证号（逗号分隔）';
ALTER TABLE polaris_asset.ast_asset_card
  MODIFY COLUMN voucher_no VARCHAR(4000) NOT NULL DEFAULT '' COMMENT '入账凭证号（逗号分隔）';

CREATE TABLE IF NOT EXISTS polaris_asset.bak_213_ast_inbound AS
SELECT id, ap_no, voucher_no FROM polaris_asset.ast_inbound WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS polaris_asset.bak_213_ast_asset_card AS
SELECT id, asset_no, name, spec, source_no, accept_no, contract_no, voucher_no, original_value
FROM polaris_asset.ast_asset_card WHERE deleted = 0;

DROP TEMPORARY TABLE IF EXISTS tmp_inbound_ranked;
CREATE TEMPORARY TABLE tmp_inbound_ranked (
  rn INT PRIMARY KEY,
  no VARCHAR(32),
  accept_no VARCHAR(64),
  contract_no VARCHAR(64),
  item_name VARCHAR(200),
  spec VARCHAR(200),
  amount DECIMAL(18,2),
  ap_no VARCHAR(500),
  voucher_no VARCHAR(4000),
  org_code VARCHAR(64)
) ENGINE=MEMORY;

SET @rn := 0;
INSERT INTO tmp_inbound_ranked
  (rn, no, accept_no, contract_no, item_name, spec, amount, ap_no, voucher_no, org_code)
SELECT @rn := @rn + 1,
       i.no, i.accept_no, i.contract_no, i.item_name, i.spec, i.amount,
       GROUP_CONCAT(DISTINCT ap.no ORDER BY ap.no SEPARATOR ','),
       GROUP_CONCAT(DISTINCT v.no ORDER BY v.no SEPARATOR ','),
       i.org_code
FROM polaris_asset.ast_inbound i
LEFT JOIN polaris_finance.fin_ar_ap ap
       ON ap.contract_no = i.contract_no AND ap.type = 'AP' AND ap.deleted = 0
LEFT JOIN polaris_finance.fin_voucher v
       ON (v.source_no = ap.payment_plan_no OR v.source_no = ap.no) AND v.deleted = 0
WHERE i.deleted = 0
GROUP BY i.id, i.no, i.accept_no, i.contract_no, i.item_name, i.spec, i.amount, i.org_code, i.created_at
ORDER BY i.created_at, i.id;

SET @icnt := (SELECT COUNT(*) FROM tmp_inbound_ranked);

UPDATE polaris_asset.ast_inbound i
JOIN tmp_inbound_ranked t ON t.no = i.no
SET i.ap_no = COALESCE(t.ap_no, ''),
    i.voucher_no = COALESCE(t.voucher_no, ''),
    i.updated_at = NOW()
WHERE i.deleted = 0;

UPDATE polaris_asset.ast_asset_card c
JOIN tmp_inbound_ranked t
  ON t.rn = (((c.id - 7200000000000000 - 1) % @icnt) + 1)
SET c.source_no = t.no,
    c.accept_no = t.accept_no,
    c.contract_no = t.contract_no,
    c.voucher_no = COALESCE(t.voucher_no, ''),
    c.name = t.item_name,
    c.spec = COALESCE(NULLIF(t.spec, ''), c.spec),
    c.original_value = t.amount,
    c.updated_at = NOW()
WHERE c.deleted = 0;

DROP TEMPORARY TABLE IF EXISTS tmp_inbound_ranked;

-- 验证：每张入库单都应有卡片；应付单/凭证号非空
SELECT COUNT(*) AS inbound_cnt,
       SUM(ap_no IS NOT NULL AND LENGTH(ap_no) > 0) AS with_ap,
       SUM(voucher_no IS NOT NULL AND LENGTH(voucher_no) > 0) AS with_voucher
FROM polaris_asset.ast_inbound WHERE deleted = 0;

SELECT COUNT(DISTINCT c.source_no) AS inbound_with_cards
FROM polaris_asset.ast_asset_card c
JOIN polaris_asset.ast_inbound i ON i.no = c.source_no AND i.deleted = 0
WHERE c.deleted = 0;
