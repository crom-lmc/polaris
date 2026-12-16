-- ============================================================
-- 298 打卡地点：部门维度 + 内置默认点保护
-- 1) ehr_attendance_location 增加 org_id（部门组织节点；NULL=城市默认点）
--    builtin（1=内置默认点，禁止删除）。
-- 2) 294 初始化的 4 条城市默认点标记为 builtin=1，界面隐藏删除、后端拒绝删除。
-- 3) 规则：员工所在部门（含祖先链）有配置则用部门配置；否则按部门所在城市
--    回退到城市默认点（即这 4 条内置点）。
-- 幂等：列不存在才加；标记重复执行不报错。
-- ============================================================
SET NAMES utf8mb4;

-- org_id
SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'ehr' AND TABLE_NAME = 'ehr_attendance_location' AND COLUMN_NAME = 'org_id'
);
SET @sql := IF(@col > 0, 'SELECT 1',
  'ALTER TABLE `ehr`.`ehr_attendance_location` ADD COLUMN `org_id` BIGINT NULL DEFAULT NULL COMMENT ''部门组织节点ID；NULL=城市默认打卡点'' AFTER `city`'
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- builtin
SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'ehr' AND TABLE_NAME = 'ehr_attendance_location' AND COLUMN_NAME = 'builtin'
);
SET @sql := IF(@col > 0, 'SELECT 1',
  'ALTER TABLE `ehr`.`ehr_attendance_location` ADD COLUMN `builtin` TINYINT NOT NULL DEFAULT 0 COMMENT ''是否内置默认点：1禁止删除'' AFTER `radius_meters`'
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 部门维度索引
SET @idx := (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'ehr' AND TABLE_NAME = 'ehr_attendance_location' AND INDEX_NAME = 'idx_ehr_attendance_location_org'
);
SET @sql := IF(@idx > 0, 'SELECT 1',
  'ALTER TABLE `ehr`.`ehr_attendance_location` ADD KEY `idx_ehr_attendance_location_org` (`org_id`, `enabled`, `deleted`)'
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 4 条示例默认点标记内置：按 294 固定 ID 精确命中；不改动坐标/范围，PC 仍可编辑。
UPDATE ehr.ehr_attendance_location
SET builtin = 1, updated_at = NOW()
WHERE id IN (202612160000000901, 202612160000000902, 202612160000000903, 202612160000000904)
  AND deleted = 0;

-- 核对
SELECT id, city, org_id, location_name, builtin, enabled FROM ehr.ehr_attendance_location WHERE deleted = 0 ORDER BY builtin DESC, city;
