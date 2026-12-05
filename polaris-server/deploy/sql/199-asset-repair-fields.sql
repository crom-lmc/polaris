-- 199 维修单补齐列表字段并落库（2026-12-05）
-- 背景：新建维修单弹窗只有资产编号/审批实例号/故障描述/维修商/金额，列表却展示资产名称/送修日期/预计返还/费用/状态，
--       送修日期靠 createdAt 兜底显示成时间戳，预计返还根本无法录入，资产名称靠卡片实时推导会漂移。
-- 口径：建单时把资产名称快照到维修单，送修日期默认当天、预计返还/凭证号可录；状态默认 WAITING（待送修）；
--       待送修不占卡，维修中/已返还才驱动卡片状态。
-- 幂等：全部语句可重复执行；执行前自动留一份 bak 表备份。

CREATE TABLE IF NOT EXISTS polaris_asset.ast_repair_bak_20261205 AS
SELECT * FROM polaris_asset.ast_repair;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_repair' AND COLUMN_NAME='asset_name');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_repair ADD COLUMN `asset_name` varchar(200) NOT NULL DEFAULT '''' COMMENT ''资产名称快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_repair' AND COLUMN_NAME='send_date');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_repair ADD COLUMN `send_date` varchar(20) NOT NULL DEFAULT '''' COMMENT ''送修日期 yyyy-MM-dd''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_repair' AND COLUMN_NAME='expect_back');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_repair ADD COLUMN `expect_back` varchar(20) NOT NULL DEFAULT '''' COMMENT ''预计返还日期 yyyy-MM-dd''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_repair' AND COLUMN_NAME='voucher_no');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_repair ADD COLUMN `voucher_no` varchar(64) NOT NULL DEFAULT '''' COMMENT ''维修凭证号''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量回填：资产名称取卡片真实值，送修日期取建单日期；新增列 NOT NULL DEFAULT，必须用 IF(=0/='') 判定而非 COALESCE。
UPDATE polaris_asset.ast_repair r
LEFT JOIN polaris_asset.ast_asset_card c ON c.asset_no = r.card_no AND c.deleted = 0
SET r.asset_name = COALESCE(NULLIF(r.asset_name, ''), c.name, ''),
    r.send_date = COALESCE(NULLIF(r.send_date, ''), DATE_FORMAT(r.created_at, '%Y-%m-%d'))
WHERE r.deleted = 0;
