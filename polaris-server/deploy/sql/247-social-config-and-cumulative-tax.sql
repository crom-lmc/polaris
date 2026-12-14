-- 247 社保配置 + 累计预扣个税（2026-12-13）
-- 需求：按城市配置社保基数与比例（城市必填、部门可选），员工按城市+部门优先匹配自动算个人扣款；
--       个税按居民工资薪金累计预扣法逐月计算，不考虑专项附加扣除/申报抵扣。
-- 幂等：建表 IF NOT EXISTS；存量表按 information_schema 判断后加列；权限固定 ID + INSERT IGNORE。

-- ==================== 一、EHR 表结构 ====================
USE ehr;

CREATE TABLE IF NOT EXISTS `ehr_social_config` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `city` varchar(64) NOT NULL COMMENT '参保城市（必填），如 北京市/上海市/深圳市',
  `org_code` varchar(64) DEFAULT NULL COMMENT '部门组织编码（可选，NULL=全市通用）',
  `org_name` varchar(128) DEFAULT '' COMMENT '部门名称快照',
  `base` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '社保/公积金申报基数',
  `pension_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '养老个人比例（0.08=8%）',
  `medical_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '医疗个人比例',
  `unemployment_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '失业个人比例',
  `injury_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '工伤个人比例（多数地区为0）',
  `maternity_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '生育个人比例（多数地区为0）',
  `housing_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '住房公积金个人比例',
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / INACTIVE',
  `remark` varchar(500) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_social_city_dept` (`city`, `org_code`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='社保配置：城市必填、部门可选';

-- 员工档案补「参保城市」（与籍贯城市 native_city 区分）
SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA='ehr' AND TABLE_NAME='ehr_employee' AND COLUMN_NAME='social_city');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_employee` ADD COLUMN `social_city` varchar(64) DEFAULT '''' COMMENT ''参保城市（社保配置按此匹配）'' AFTER `native_detail`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 薪资明细补社保分项说明（自动计算时写入，手工填写时为空）
SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA='ehr' AND TABLE_NAME='ehr_payroll_item' AND COLUMN_NAME='social_detail');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `social_detail` varchar(500) NOT NULL DEFAULT '''' COMMENT ''社保分项说明'' AFTER `social`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 示例（不预置错误费率，请按当地政策在页面录入）：
-- INSERT INTO ehr_social_config (id, city, org_code, base, pension_rate, medical_rate, unemployment_rate, housing_rate, status)
-- VALUES (2470000000000000001,'北京市',NULL,6000.00,0.0800,0.0200,0.0050,0.1200,'ACTIVE');
-- 同一城市可按部门覆盖：org_code 填部门编码即可，匹配时精确部门优先。

-- ==================== 二、权限（sso_ms） ====================
USE sso_ms;

CREATE TABLE IF NOT EXISTS `bak_247_sso_role_permission` LIKE `sso_role_permission`;
INSERT IGNORE INTO `bak_247_sso_role_permission`
SELECT rp.* FROM `sso_role_permission` rp
JOIN `sso_permission` p ON p.id = rp.permission_id AND p.deleted = 0
WHERE p.code = 'payroll:social:manage';

INSERT IGNORE INTO `sso_permission`
(`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES (2026131300000001020,'payroll:social:manage','维护社保配置',2,2026131300000001001,9,
        '按城市（必填）/部门（可选）配置社保基数与个人比例',NOW(),NOW(),0,'ehr');

INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT r.id, p.id FROM `sso_role` r
JOIN `sso_permission` p ON p.app_code='ehr' AND p.code='payroll:social:manage' AND p.deleted=0
WHERE r.code IN ('SUPER_ADMIN','EHR_ADMIN','EHR_STAFF','FINANCE_ADMIN','FINANCE_STAFF') AND r.deleted=0;

-- ==================== 三、核对 ====================
SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA='ehr' AND TABLE_NAME='ehr_social_config';
SELECT COLUMN_NAME FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA='ehr' AND TABLE_NAME IN ('ehr_employee','ehr_payroll_item')
  AND COLUMN_NAME IN ('social_city','social_detail');
SELECT id,code,type FROM sso_ms.sso_permission WHERE code='payroll:social:manage';
SELECT '247 social config and cumulative tax done' AS result;
