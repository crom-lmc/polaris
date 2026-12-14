-- 254 社保配置：按系统城市字典预置四个城市（2026-12-13）
-- 需求：参保城市取 settings 字典 ehr.job_city（西安/北京/广州/上海），生成当前系统里已有城市的社保配置数据。
-- 口径：城市通用配置（org_code 为空），同一城市可按部门另建精确覆盖配置；比例按小数存储（0.08=8%）。
-- 幂等：固定 ID + INSERT IGNORE + NOT EXISTS，重复执行不覆盖已维护的数据。
-- 执行库：ehr。

USE ehr;

SET NAMES utf8mb4;

-- 西安
INSERT IGNORE INTO `ehr_social_config`
(`id`,`city`,`org_code`,`org_name`,`base`,`pension_rate`,`medical_rate`,`unemployment_rate`,`injury_rate`,`maternity_rate`,`housing_rate`,`status`,`remark`)
SELECT 2540000000000000001, '西安', NULL, '', 6000.00, 0.0800, 0.0200, 0.0050, 0.0000, 0.0000, 0.0700, 'ACTIVE', ''
WHERE NOT EXISTS (
  SELECT 1 FROM `ehr_social_config` c
  WHERE c.deleted = 0 AND c.city = '西安' AND (c.org_code IS NULL OR c.org_code = '')
);

-- 北京
INSERT IGNORE INTO `ehr_social_config`
(`id`,`city`,`org_code`,`org_name`,`base`,`pension_rate`,`medical_rate`,`unemployment_rate`,`injury_rate`,`maternity_rate`,`housing_rate`,`status`,`remark`)
SELECT 2540000000000000002, '北京', NULL, '', 12000.00, 0.0800, 0.0200, 0.0050, 0.0000, 0.0000, 0.1200, 'ACTIVE', ''
WHERE NOT EXISTS (
  SELECT 1 FROM `ehr_social_config` c
  WHERE c.deleted = 0 AND c.city = '北京' AND (c.org_code IS NULL OR c.org_code = '')
);

-- 广州
INSERT IGNORE INTO `ehr_social_config`
(`id`,`city`,`org_code`,`org_name`,`base`,`pension_rate`,`medical_rate`,`unemployment_rate`,`injury_rate`,`maternity_rate`,`housing_rate`,`status`,`remark`)
SELECT 2540000000000000003, '广州', NULL, '', 9000.00, 0.0800, 0.0200, 0.0020, 0.0000, 0.0000, 0.0800, 'ACTIVE', ''
WHERE NOT EXISTS (
  SELECT 1 FROM `ehr_social_config` c
  WHERE c.deleted = 0 AND c.city = '广州' AND (c.org_code IS NULL OR c.org_code = '')
);

-- 上海
INSERT IGNORE INTO `ehr_social_config`
(`id`,`city`,`org_code`,`org_name`,`base`,`pension_rate`,`medical_rate`,`unemployment_rate`,`injury_rate`,`maternity_rate`,`housing_rate`,`status`,`remark`)
SELECT 2540000000000000004, '上海', NULL, '', 11000.00, 0.0800, 0.0200, 0.0050, 0.0000, 0.0000, 0.0700, 'ACTIVE', ''
WHERE NOT EXISTS (
  SELECT 1 FROM `ehr_social_config` c
  WHERE c.deleted = 0 AND c.city = '上海' AND (c.org_code IS NULL OR c.org_code = '')
);

-- 清空种子备注文字（幂等；只清这条种子文案，不覆盖用户后续自填的备注）
UPDATE `ehr_social_config`
SET `remark` = ''
WHERE `remark` = '按 ehr.job_city 字典预置，请按当地政策调整';

-- 核对
SELECT city, base, pension_rate, medical_rate, unemployment_rate, housing_rate, status, remark
FROM `ehr_social_config`
WHERE deleted = 0 AND org_code IS NULL
ORDER BY FIELD(city, '西安', '北京', '广州', '上海');
SELECT '254 social config city seed done' AS result;
