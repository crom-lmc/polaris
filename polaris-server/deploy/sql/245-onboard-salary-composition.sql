-- 245 入职时录入薪资组成（2026-12-13）
-- 需求：员工工资组成在入职环节一次录完（基本工资/岗位工资/补贴/绩效工资/工龄工资），
--       保存人员时同步写入 ehr_salary_archive，提交入职审批前校验五项均已录入。
-- 配套：EmployeeRequest / EmployeeServiceImpl 同步档案；PayrollController 按员工回填；
--       EmployeeView 新增「薪资组成」页签；审批快照 onboardFormData 冻结薪资字段。
-- 本脚本只改 settings 的入职审批配置，ehr 表结构沿用 239（ehr_salary_archive 已存在）。
-- 幂等：先备份再按字段是否存在追加；重复执行不会重复插入字段/区块。
-- 执行库：settings。

USE settings;

CREATE TABLE IF NOT EXISTS `bak_245_cfg_biz_scene_before` AS
SELECT * FROM `cfg_biz_scene` WHERE `biz_type` = 'ehr.onboard' AND `deleted` = 0;

CREATE TABLE IF NOT EXISTS `bak_245_cfg_approval_page_before` AS
SELECT p.* FROM `cfg_approval_page` p
JOIN `cfg_approval_template` t ON t.`id` = p.`template_id`
WHERE t.`code` = 'ehr_onboard_default' AND p.`view` = 'APPROVAL' AND p.`deleted` = 0;

-- 1) 业务场景：form_schema 增加五个收入字段 + 只读合计，审批上下文可条件引用
UPDATE `cfg_biz_scene`
SET `form_schema` = JSON_ARRAY_APPEND(
      JSON_ARRAY_APPEND(
        JSON_ARRAY_APPEND(
          JSON_ARRAY_APPEND(
            JSON_ARRAY_APPEND(
              JSON_ARRAY_APPEND(`form_schema`, '$', JSON_OBJECT('code','baseSalary','name','基本工资','dataType','NUMBER')),
              '$', JSON_OBJECT('code','positionSalary','name','岗位工资','dataType','NUMBER')),
            '$', JSON_OBJECT('code','allowance','name','补贴','dataType','NUMBER')),
          '$', JSON_OBJECT('code','performanceSalary','name','绩效工资','dataType','NUMBER')),
        '$', JSON_OBJECT('code','senioritySalary','name','工龄工资','dataType','NUMBER')),
      '$', JSON_OBJECT('code','salaryTotal','name','月度应发合计','dataType','NUMBER')),
    `updated_at` = NOW()
WHERE `biz_type` = 'ehr.onboard' AND `deleted` = 0 AND `form_schema` NOT LIKE '%baseSalary%';

-- field_schema：审批单上展示的字段与格式；值来自 EHR 冻结的 formData
UPDATE `cfg_biz_scene`
SET `field_schema` = JSON_ARRAY_APPEND(
      JSON_ARRAY_APPEND(
        JSON_ARRAY_APPEND(
          JSON_ARRAY_APPEND(
            JSON_ARRAY_APPEND(
              JSON_ARRAY_APPEND(`field_schema`, '$', JSON_OBJECT('code','baseSalary','name','基本工资','source','FORM','format','money')),
              '$', JSON_OBJECT('code','positionSalary','name','岗位工资','source','FORM','format','money')),
            '$', JSON_OBJECT('code','allowance','name','补贴','source','FORM','format','money')),
          '$', JSON_OBJECT('code','performanceSalary','name','绩效工资','source','FORM','format','money')),
        '$', JSON_OBJECT('code','senioritySalary','name','工龄工资','source','FORM','format','money')),
      '$', JSON_OBJECT('code','salaryTotal','name','月度应发合计','source','FORM','format','money')),
    `updated_at` = NOW()
WHERE `biz_type` = 'ehr.onboard' AND `deleted` = 0 AND `field_schema` NOT LIKE '%salaryTotal%';

-- 2) 审批页面：入职审批单新增「薪资组成」区块（3 列，与人员表单页签一致）
SET @salary_section = JSON_OBJECT(
  'key', 'salary',
  'title', '薪资组成',
  'columns', 3,
  'emphasis', FALSE,
  'fields', JSON_ARRAY(
    JSON_OBJECT('key','baseSalary','label','基本工资','source','FORM','format','money'),
    JSON_OBJECT('key','positionSalary','label','岗位工资','source','FORM','format','money'),
    JSON_OBJECT('key','allowance','label','补贴','source','FORM','format','money'),
    JSON_OBJECT('key','performanceSalary','label','绩效工资','source','FORM','format','money'),
    JSON_OBJECT('key','senioritySalary','label','工龄工资','source','FORM','format','money'),
    JSON_OBJECT('key','salaryTotal','label','月度应发合计','source','FORM','format','money')
  )
);

UPDATE `cfg_approval_page` p
JOIN `cfg_approval_template` t ON t.`id` = p.`template_id`
SET p.`config` = JSON_ARRAY_APPEND(p.`config`, '$.sections', @salary_section),
    p.`version` = p.`version` + 1,
    p.`updated_at` = NOW()
WHERE t.`code` = 'ehr_onboard_default'
  AND p.`view` = 'APPROVAL'
  AND p.`deleted` = 0
  AND p.`config` NOT LIKE '%salaryTotal%';

-- 校验
SELECT 'biz_scene_form' AS label,
       JSON_SEARCH(`form_schema`, 'one', 'baseSalary') IS NOT NULL AS ok
FROM `cfg_biz_scene` WHERE `biz_type` = 'ehr.onboard' AND `deleted` = 0
UNION ALL
SELECT 'biz_scene_field', JSON_SEARCH(`field_schema`, 'one', 'salaryTotal') IS NOT NULL
FROM `cfg_biz_scene` WHERE `biz_type` = 'ehr.onboard' AND `deleted` = 0
UNION ALL
SELECT 'approval_page', `config` LIKE '%salaryTotal%'
FROM `cfg_approval_page` p
JOIN `cfg_approval_template` t ON t.`id` = p.`template_id`
WHERE t.`code` = 'ehr_onboard_default' AND p.`view` = 'APPROVAL' AND p.`deleted` = 0;
