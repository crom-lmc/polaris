-- 196 折旧单补齐列表字段并落库快照（2026-12-05）
-- 背景：折旧新建表单只有资产编号/会计期间/折旧额，列表却展示资产名称/原值/残值率/折旧年限/成本中心/科目/凭证号，
--       原值/年限等只能靠前端按卡片实时推导，卡片变化后历史折旧明细口径会漂移。
-- 口径：建单时把卡片关键字段快照到折旧明细；原值/残值率/年限按卡片带出，凭证号/科目允许录入；
--       残值率百分数（5=5%），折旧年限单位月，默认 60 个月/残值率 5%，科目默认固定资产。
-- 幂等：全部语句可重复执行；执行前自动留一份 bak 表备份。

CREATE TABLE IF NOT EXISTS polaris_asset.ast_depreciation_bak_20261205 AS
SELECT * FROM polaris_asset.ast_depreciation;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='asset_name');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `asset_name` varchar(200) NOT NULL DEFAULT '''' COMMENT ''资产名称快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='spec');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `spec` varchar(200) NOT NULL DEFAULT '''' COMMENT ''规格型号快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='original_value');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `original_value` decimal(18,2) NOT NULL DEFAULT 0.00 COMMENT ''原值快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='residual_rate');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `residual_rate` decimal(5,2) NOT NULL DEFAULT 5.00 COMMENT ''残值率百分数快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='dep_months');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `dep_months` int(11) NOT NULL DEFAULT 60 COMMENT ''折旧年限（月）快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='cost_center');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `cost_center` varchar(64) NOT NULL DEFAULT '''' COMMENT ''成本中心快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='subject');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `subject` varchar(64) NOT NULL DEFAULT ''固定资产'' COMMENT ''折旧科目''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量单据回填：名称/规格/原值取卡片真实值，其余按一期口径补默认值，不覆盖已有值。
-- 注意：新增列 NOT NULL DEFAULT 0.00，存量行 original_value 已经是 0 而非 NULL，
--       必须用 IF(=0) 判定才能取到卡片真实原值，否则列表原值会从 5.5 万显示成 0。
UPDATE polaris_asset.ast_depreciation d
LEFT JOIN polaris_asset.ast_asset_card c ON c.asset_no = d.card_no AND c.deleted = 0
SET d.asset_name = COALESCE(NULLIF(d.asset_name, ''), c.name, ''),
    d.spec = COALESCE(NULLIF(d.spec, ''), c.spec, ''),
    d.original_value = IF(d.original_value IS NULL OR d.original_value = 0, c.original_value, d.original_value),
    d.residual_rate = COALESCE(d.residual_rate, 5),
    d.dep_months = COALESCE(d.dep_months, 60),
    d.subject = COALESCE(NULLIF(d.subject, ''), '固定资产')
WHERE d.deleted = 0;

-- 校验：SELECT id,card_no,asset_name,original_value,residual_rate,dep_months,subject FROM polaris_asset.ast_depreciation WHERE deleted=0 LIMIT 10;
