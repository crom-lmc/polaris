-- 资产中心申请人展示归一（幂等）
-- 背景：早期 E2E/接口创建领用单时未传 applicantName，后端兜底写入登录名（如 wanghaoran），
-- 列表里显示成账号而不是姓名。按账号中心 + EHR 员工档案把纯 ASCII 登录名换回真实姓名。
-- 覆盖：领用人/申请人、资产卡片保管人、调拨保管人、盘点人、耗材出库申请人。
-- 部门/组织字段存量已是中文名称，无需处理。
-- 只改看起来是登录名、且能在 EHR 命中在册员工的记录；中文姓名与手工填写值不动。

USE `polaris_asset`;

UPDATE `ast_asset_card` c
JOIN `sso_ms`.`sso_account` a ON a.`username` = c.`custodian` AND a.`deleted` = 0
JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
SET c.`custodian` = e.`name`
WHERE c.`deleted` = 0
  AND c.`custodian` REGEXP '^[A-Za-z][A-Za-z0-9._-]*$'
  AND e.`name` IS NOT NULL AND e.`name` <> '';

UPDATE `ast_transfer` t
JOIN `sso_ms`.`sso_account` a ON a.`username` = t.`custodian` AND a.`deleted` = 0
JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
SET t.`custodian` = e.`name`
WHERE t.`deleted` = 0
  AND t.`custodian` REGEXP '^[A-Za-z][A-Za-z0-9._-]*$'
  AND e.`name` IS NOT NULL AND e.`name` <> '';

UPDATE `ast_check` k
JOIN `sso_ms`.`sso_account` a ON a.`username` = k.`check_name` AND a.`deleted` = 0
JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
SET k.`check_name` = e.`name`
WHERE k.`deleted` = 0
  AND k.`check_name` REGEXP '^[A-Za-z][A-Za-z0-9._-]*$'
  AND e.`name` IS NOT NULL AND e.`name` <> '';

UPDATE `ast_use` u
JOIN `sso_ms`.`sso_account` a ON a.`username` = u.`applicant_name` AND a.`deleted` = 0
JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
SET u.`applicant_name` = e.`name`
WHERE u.`deleted` = 0
  AND u.`applicant_name` REGEXP '^[A-Za-z][A-Za-z0-9._-]*$'
  AND e.`name` IS NOT NULL AND e.`name` <> '';

UPDATE `ast_consumable_out` o
JOIN `sso_ms`.`sso_account` a ON a.`username` = o.`applicant_name` AND a.`deleted` = 0
JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
SET o.`applicant_name` = e.`name`
WHERE o.`deleted` = 0
  AND o.`applicant_name` REGEXP '^[A-Za-z][A-Za-z0-9._-]*$'
  AND e.`name` IS NOT NULL AND e.`name` <> '';
