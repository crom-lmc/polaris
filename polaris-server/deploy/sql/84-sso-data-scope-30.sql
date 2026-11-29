-- 84-sso-data-scope-30.sql
-- 给 74 号脚本新增的 30 人（工号 A9002~A9031，销售中心 20 / 采购中心 10）配置数据权限：默认本部门
-- 口径：sso_account.data_scope_org_code = ehr_employee.org_code（勾选本部门组织节点，自动含其下级）
--       销售/采购中心本级负责人对应中心编码，部门员工对应所在部门编码
-- 幂等：只补 data_scope_org_code 为空的账号；重复执行第二次影响 0 行，不覆盖人工调整过的配置
-- 执行前需备份 sso_ms.sso_account

USE `sso_ms`;

UPDATE `sso_ms`.`sso_account` a
  JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
   SET a.`data_scope_org_code` = e.`org_code`, a.`updated_at` = NOW()
 WHERE a.`deleted` = 0
   AND e.`emp_no` BETWEEN 'A9002' AND 'A9031'
   AND e.`status` <> 60
   AND (a.`data_scope_org_code` IS NULL OR a.`data_scope_org_code` = '');

-- 校验：30 人全部已配置，且 scope 与本人所属部门一致
SELECT 'configured' AS `item`, COUNT(*) AS `cnt`
  FROM `sso_ms`.`sso_account` a
  JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
 WHERE a.`deleted` = 0 AND e.`emp_no` BETWEEN 'A9002' AND 'A9031'
   AND a.`data_scope_org_code` IS NOT NULL AND a.`data_scope_org_code` <> ''
UNION ALL
SELECT 'mismatch', COUNT(*)
  FROM `sso_ms`.`sso_account` a
  JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
 WHERE a.`deleted` = 0 AND e.`emp_no` BETWEEN 'A9002' AND 'A9031'
   AND a.`data_scope_org_code` <> e.`org_code`;

SELECT a.`data_scope_org_code`, COUNT(*) AS `cnt`
  FROM `sso_ms`.`sso_account` a
  JOIN `ehr`.`ehr_employee` e ON e.`account_id` = a.`id` AND e.`deleted` = 0
 WHERE a.`deleted` = 0 AND e.`emp_no` BETWEEN 'A9002' AND 'A9031'
 GROUP BY a.`data_scope_org_code`
 ORDER BY a.`data_scope_org_code`;
