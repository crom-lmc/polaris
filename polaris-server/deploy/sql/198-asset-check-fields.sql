-- 198 盘点单补齐列表字段并落库（2026-12-05）
-- 背景：新建盘点单弹窗只有盘点名称/盘点日期，列表却展示盘点范围/组织/应盘数/实盘数/盘盈/盘亏/盘点人/关联处置单/状态，
--       大部分字段无录入位，scope/org 等靠前端按 checkName 推导，盘点人/关联处置单根本无法录入。
-- 口径：盘点范围/盘点人/应盘数/实盘数/关联处置单/组织名称建单落库；
--       盘盈 = max(实盘 - 应盘, 0)，盘亏 = max(应盘 - 实盘, 0)，服务端重算为准；状态默认 PROCESSING（进行中）。
-- 幂等：全部语句可重复执行；执行前自动留一份 bak 表备份。

CREATE TABLE IF NOT EXISTS polaris_asset.ast_check_bak_20261205 AS
SELECT * FROM polaris_asset.ast_check;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='scope');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `scope` varchar(200) NOT NULL DEFAULT '''' COMMENT ''盘点范围''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='checker');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `checker` varchar(100) NOT NULL DEFAULT '''' COMMENT ''盘点人姓名''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='plan_count');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `plan_count` int(11) NOT NULL DEFAULT 0 COMMENT ''应盘数''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='actual_count');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `actual_count` int(11) NOT NULL DEFAULT 0 COMMENT ''实盘数''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='profit_count');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `profit_count` int(11) NOT NULL DEFAULT 0 COMMENT ''盘盈''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='loss_count');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `loss_count` int(11) NOT NULL DEFAULT 0 COMMENT ''盘亏''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='dispose_no');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `dispose_no` varchar(32) NOT NULL DEFAULT '''' COMMENT ''关联处置单号''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='org_name');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `org_name` varchar(200) NOT NULL DEFAULT '''' COMMENT ''组织名称快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量记录回填：范围取名称，盘盈/盘亏按应盘/实盘重算。
UPDATE polaris_asset.ast_check
SET scope = COALESCE(NULLIF(scope, ''), check_name, ''),
    profit_count = GREATEST(COALESCE(actual_count, 0) - COALESCE(plan_count, 0), 0),
    loss_count = GREATEST(COALESCE(plan_count, 0) - COALESCE(actual_count, 0), 0)
WHERE deleted = 0;
