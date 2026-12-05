-- 资产中心 E2E 自测展示修复（幂等）
-- 背景：前端表单/详情需要展示审批实例、卡片归属、折旧原值与报废核销；
-- 原表结构未保存领用审批实例号，且 E2E 数据未回填组织/凭证/核销字段。
-- 本脚本只补展示所需字段与测试闭环财务凭证，不改变业务口径。

USE `polaris_asset`;

-- 1. 领用单增加审批实例号（审批发起时由 settings 实例号回写）
SET @sql = (SELECT IF(COUNT(*) > 0, 'SELECT 1',
  'ALTER TABLE `ast_use` ADD COLUMN `approval_instance_id` varchar(64) NOT NULL DEFAULT "" COMMENT "审批实例号" AFTER `return_date`')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_asset' AND TABLE_NAME = 'ast_use' AND COLUMN_NAME = 'approval_instance_id');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 存量领用单按审批实例回填
UPDATE `ast_use` u
JOIN `settings`.`appr_instance` i
  ON i.`biz_type` = 'asset.use.approve' AND i.`biz_id` = CAST(u.`id` AS CHAR) AND i.`deleted` = 0
SET u.`approval_instance_id` = CAST(i.`id` AS CHAR)
WHERE u.`deleted` = 0 AND (u.`approval_instance_id` IS NULL OR u.`approval_instance_id` = '');

-- 3. 卡片归属组织名称回填（仅空值/待分配，不覆盖真实部门名）
UPDATE `ast_asset_card` c
JOIN `ehr`.`ehr_org_node` n ON n.`code` = c.`org_code` AND n.`deleted` = 0
SET c.`dept_name` = n.`name`
WHERE c.`deleted` = 0 AND c.`dept_name` IN ('', '待分配');

-- 4. E2E 报废单补齐清理凭证（净值）与固定资产核销凭证对应关系
UPDATE `ast_dispose` SET `amount` = 8100.00, `voucher_no` = 'QT-E2E-20261205-002'
WHERE `no` = 'BF-20261205-000002' AND `deleted` = 0 AND `voucher_no` = '';

-- 5. 补齐 E2E 财务凭证，使核销后固定资产余额等于在账原值 193300.00
INSERT IGNORE INTO `polaris_finance`.`fin_voucher`
  (`id`,`no`,`voucher_type`,`source_type`,`source_no`,`summary`,`subject`,`amount`,`status`,`date`,`creator`,`poster`,`dept`,`file_ids`,`org_code`,`created_at`,`updated_at`,`deleted`)
VALUES
  (3100000000010005101,'PZ-E2E-20261205-002','JZ','ASSET_FIXED','RK-20261205-000002','E2E 资产转固（商用台式计算机 2 台）','固定资产',83300.00,'POSTED','2026-12-05','E2E','E2E','采购执行部','','XC0001',NOW(),NOW(),0),
  (3100000000010005102,'PZ-E2E-20261205-003','JZ','ASSET_FIXED','RK-20261205-000003','E2E 资产转固（POE交换机 1 台）','固定资产',8100.00,'POSTED','2026-12-05','E2E','E2E','采购执行部','','XC0001',NOW(),NOW(),0),
  (3100000000010005103,'PZ-E2E-20261205-004','JZ','ASSET_FIXED_WRITE_OFF','BF-20261205-000002','E2E 固定资产核销（原值）','固定资产核销',8100.00,'POSTED','2026-12-05','E2E','E2E','采购执行部','','XC0001',NOW(),NOW(),0),
  (3100000000010005104,'QT-E2E-20261205-002','JZ','ASSET_CLEAR','BF-20261205-000002','E2E 固定资产清理（净值）','固定资产清理',8100.00,'POSTED','2026-12-05','E2E','E2E','采购执行部','','XC0001',NOW(),NOW(),0);

-- 6. 卡片回填固定资产凭证号（必须在凭证插入之后执行）
UPDATE `ast_asset_card` c
JOIN `polaris_finance`.`fin_voucher` v ON v.`source_no` = c.`source_no` AND v.`subject` = '固定资产' AND v.`deleted` = 0
SET c.`voucher_no` = v.`no`
WHERE c.`deleted` = 0 AND (c.`voucher_no` IS NULL OR c.`voucher_no` = '');
