-- ============================================================
-- 305 打卡地点：支持按具体员工配置
-- 1) ehr_attendance_location 增加 employee_ids（逗号分隔的员工 ID 列表）。
-- 2) 解析优先级：个人 > 部门（含祖先）> 城市默认点。
-- 3) 人员维度与部门维度互斥；同一条配置可指定多名员工共用同一办公点。
-- 幂等：列不存在才添加，重复执行不报错。
-- ============================================================
SET NAMES utf8mb4;

SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'ehr' AND TABLE_NAME = 'ehr_attendance_location' AND COLUMN_NAME = 'employee_ids'
);
SET @sql := IF(@col > 0, 'SELECT 1',
  'ALTER TABLE `ehr`.`ehr_attendance_location` ADD COLUMN `employee_ids` VARCHAR(2000) NULL DEFAULT NULL COMMENT ''指定员工ID列表（逗号分隔）；空=非人员维度'' AFTER `org_id`'
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 核对
SELECT id, city, org_id, employee_ids, location_name, enabled
FROM ehr.ehr_attendance_location
WHERE deleted = 0
ORDER BY CASE WHEN employee_ids IS NULL OR employee_ids = '' THEN 1 ELSE 0 END, city;
