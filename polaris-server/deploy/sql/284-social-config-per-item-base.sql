-- =====================================================================
-- 284 社保配置支持按险种单独配置申报基数
-- 背景：当前 ehr_social_config 只有一个公共 base，养老/医疗/失业/工伤/生育/公积金
--       六项共用同一个基数。部分城市不同险种申报基数不同，需要逐项配置。
-- 方案：新增 6 个可空基数字段，NULL 表示继承公共 base（历史配置不用改，口径不变）。
--       后端 socialAmount()/socialDetail() 逐项使用「本项基数 × 本项费率」计算。
-- 幂等：通过 information_schema 判断列是否存在，可重复执行。
-- =====================================================================

USE ehr;

SET @db := 'ehr';
SET @tbl := 'ehr_social_config';

-- 养老保险基数
SET @col := 'pension_base';
SET @cnt := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = @db AND TABLE_NAME = @tbl AND COLUMN_NAME = @col);
SET @ddl := IF(@cnt = 0,
    'ALTER TABLE ehr.ehr_social_config ADD COLUMN pension_base DECIMAL(12,2) NULL DEFAULT NULL COMMENT ''养老保险申报基数，NULL=继承公共base'' AFTER base',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 医疗保险基数
SET @col := 'medical_base';
SET @cnt := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = @db AND TABLE_NAME = @tbl AND COLUMN_NAME = @col);
SET @ddl := IF(@cnt = 0,
    'ALTER TABLE ehr.ehr_social_config ADD COLUMN medical_base DECIMAL(12,2) NULL DEFAULT NULL COMMENT ''医疗保险申报基数，NULL=继承公共base'' AFTER pension_base',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 失业保险基数
SET @col := 'unemployment_base';
SET @cnt := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = @db AND TABLE_NAME = @tbl AND COLUMN_NAME = @col);
SET @ddl := IF(@cnt = 0,
    'ALTER TABLE ehr.ehr_social_config ADD COLUMN unemployment_base DECIMAL(12,2) NULL DEFAULT NULL COMMENT ''失业保险申报基数，NULL=继承公共base'' AFTER medical_base',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 工伤保险基数
SET @col := 'injury_base';
SET @cnt := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = @db AND TABLE_NAME = @tbl AND COLUMN_NAME = @col);
SET @ddl := IF(@cnt = 0,
    'ALTER TABLE ehr.ehr_social_config ADD COLUMN injury_base DECIMAL(12,2) NULL DEFAULT NULL COMMENT ''工伤保险申报基数，NULL=继承公共base'' AFTER unemployment_base',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 生育保险基数
SET @col := 'maternity_base';
SET @cnt := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = @db AND TABLE_NAME = @tbl AND COLUMN_NAME = @col);
SET @ddl := IF(@cnt = 0,
    'ALTER TABLE ehr.ehr_social_config ADD COLUMN maternity_base DECIMAL(12,2) NULL DEFAULT NULL COMMENT ''生育保险申报基数，NULL=继承公共base'' AFTER injury_base',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 住房公积金基数
SET @col := 'housing_base';
SET @cnt := (SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = @db AND TABLE_NAME = @tbl AND COLUMN_NAME = @col);
SET @ddl := IF(@cnt = 0,
    'ALTER TABLE ehr.ehr_social_config ADD COLUMN housing_base DECIMAL(12,2) NULL DEFAULT NULL COMMENT ''住房公积金申报基数，NULL=继承公共base'' AFTER maternity_base',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 验证：6 列均应存在，且历史配置保持 NULL（继承公共 base，金额口径不变）
SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = @db AND TABLE_NAME = @tbl AND COLUMN_NAME LIKE '%\_base'
ORDER BY ORDINAL_POSITION;

SELECT city, base, pension_base, medical_base, unemployment_base,
       injury_base, maternity_base, housing_base
FROM ehr.ehr_social_config ORDER BY id;
