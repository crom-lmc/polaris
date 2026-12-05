-- 201 调拨单补齐列表字段并落库（2026-12-05）
-- 背景：调拨语义是「把在用资产转给另一名保管人」，但表只有单号/卡片/原部门/新部门/接收人/状态，
--       列表展示的资产名称/原保管人/调拨日期/原新成本中心/组织名称都无法落库，建单即改卡片也没有接收人确认。
-- 口径：建单只生成 WAITING（待接收）单据并从卡片带出快照，接收人本人在列表确认后（CONFIRMED）才改卡片归属；
--       原/新成本中心编码由前端选资产/选人时按组织名称带出并落库，列表用字典名称映射展示。
-- 幂等：全部语句可重复执行；执行前自动留一份 bak 表备份。

CREATE TABLE IF NOT EXISTS polaris_asset.ast_transfer_bak_20261205 AS
SELECT * FROM polaris_asset.ast_transfer;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_transfer' AND COLUMN_NAME='asset_name');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_transfer ADD COLUMN `asset_name` varchar(200) NOT NULL DEFAULT '''' COMMENT ''资产名称快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_transfer' AND COLUMN_NAME='from_custodian');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_transfer ADD COLUMN `from_custodian` varchar(64) NOT NULL DEFAULT '''' COMMENT ''原保管人快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_transfer' AND COLUMN_NAME='transfer_date');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_transfer ADD COLUMN `transfer_date` varchar(20) NOT NULL DEFAULT '''' COMMENT ''调拨日期 yyyy-MM-dd''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_transfer' AND COLUMN_NAME='from_cost_center');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_transfer ADD COLUMN `from_cost_center` varchar(64) NOT NULL DEFAULT '''' COMMENT ''原成本中心编码''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_transfer' AND COLUMN_NAME='to_cost_center');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_transfer ADD COLUMN `to_cost_center` varchar(64) NOT NULL DEFAULT '''' COMMENT ''新成本中心编码''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_transfer' AND COLUMN_NAME='org_name');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_transfer ADD COLUMN `org_name` varchar(200) NOT NULL DEFAULT '''' COMMENT ''组织名称''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量回填：资产名称/原保管人取卡片真实值，调拨日期取建单日期；新增列 NOT NULL DEFAULT，必须用 IF(=0/='') 判定而非 COALESCE。
UPDATE polaris_asset.ast_transfer t
LEFT JOIN polaris_asset.ast_asset_card c ON c.asset_no = t.card_no AND c.deleted = 0
SET t.asset_name = COALESCE(NULLIF(t.asset_name, ''), c.name, ''),
    t.from_custodian = COALESCE(NULLIF(t.from_custodian, ''), c.custodian, ''),
    t.transfer_date = COALESCE(NULLIF(t.transfer_date, ''), DATE_FORMAT(t.created_at, '%Y-%m-%d'))
WHERE t.deleted = 0;
