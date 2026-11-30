-- 118-rebuild-ehr-resign-approval-form-data.sql
-- 背景：EHR 减员/离职造数（HR_SIMULATION_24M）只写了 form_data 的 6~7 个基础键，
--       审批页 72 号脚本配置的「所在组织 / 司龄 / 交接进度 / 减员原因 / 工作交接说明 /
--       工作交接项目」全部取不到值，审批详情里显示「—」。
-- 口径：
--   1. 只修 21 张带 HR_SIMULATION_24M 标记的 ehr.reduce / ehr.resign 审批实例，
--      两张真实单据不碰；bizType、流程、任务、流水、附件 fileIds 全部保留。
--   2. 按 cfg_approval_page(9004/9007) 的字段 key 重建 form_data：
--      FORM 键：employeeId/empNo/employeeName/orgName/resignDate/lastWorkDate/
--               serviceYears/handoverProgress/reason/handover/submitter/source...
--      TABLE 扁平键：ehr_employee.name / ehr_employee.emp_no /
--               ehr_resign_apply.resign_date / org_name / reason / handover
--      表格键：ehr_handover_item = JSON 数组（seq/content/status/confirmer_account_id/
--               confirmed_at/note，确认人取账号 nickname，显示人名不是雪花 ID）
--   3. 这些造数实例的 table_bindings 都是 '[]'，后端不会回业务库覆盖快照，
--      因此 form_data 是唯一真相源；同时把 subject_id 从申请单 ID 修正为员工 ID，
--      便于以后清掉 '[]' 后真绑定能按 employee_id 捞到交接明细。
--   4. 幂等：固定目标集合 + 确定性重算；先备份 appr_instance，复跑不覆盖首次备份。
-- 执行库：106 MySQL 的 settings / ehr / sso_ms，跨库必须用 root 在 blob-mysql 容器内执行。

CREATE TABLE IF NOT EXISTS settings.bak_118_appr_instance LIKE settings.appr_instance;
INSERT INTO settings.bak_118_appr_instance
SELECT ai.*
FROM settings.appr_instance ai
WHERE ai.biz_type IN ('ehr.reduce', 'ehr.resign')
  AND NOT EXISTS (
      SELECT 1 FROM settings.bak_118_appr_instance b WHERE b.id = ai.id
  );

SET SESSION group_concat_max_len = 1000000;

UPDATE settings.appr_instance ai
LEFT JOIN ehr.ehr_resign_apply ra
       ON ra.id = CAST(ai.biz_id AS UNSIGNED) AND ra.deleted = 0
LEFT JOIN ehr.ehr_employee e
       ON e.id = ra.employee_id AND e.deleted = 0
LEFT JOIN (
    SELECT hi.apply_id,
           COUNT(*) AS total_items,
           SUM(CASE WHEN hi.status = 1 THEN 1 ELSE 0 END) AS done_items,
           COALESCE(CONCAT('[', GROUP_CONCAT(
               JSON_OBJECT(
                   'seq', hi.seq,
                   'content', IFNULL(hi.content, ''),
                   'status', CASE hi.status WHEN 1 THEN '已确认' ELSE '待确认' END,
                   'confirmer_account_id', IFNULL(COALESCE(acc.nickname, acc.username), ''),
                   'confirmed_at', IFNULL(CAST(hi.confirmed_at AS CHAR), ''),
                   'note', IFNULL(hi.note, '')
               ) ORDER BY hi.seq SEPARATOR ','), ']'), '[]') AS items_json
    FROM ehr.ehr_handover_item hi
    LEFT JOIN sso_ms.sso_account acc ON acc.id = hi.confirmer_account_id
    WHERE hi.deleted = 0
    GROUP BY hi.apply_id
) hb ON hb.apply_id = ra.id
SET ai.subject_id = CAST(ra.employee_id AS CHAR),
    ai.form_data = JSON_OBJECT(
        'employeeId', CAST(ra.employee_id AS CHAR),
        'empNo', IFNULL(ra.emp_no, ''),
        'applyNo', IFNULL(ra.apply_no, ''),
        'employeeName', IFNULL(ra.employee_name, ''),
        'orgName', IFNULL(NULLIF(ra.org_name, ''), ai.org_path),
        'resignDate', DATE_FORMAT(ra.resign_date, '%Y-%m-%d'),
        'lastWorkDate', DATE_FORMAT(ra.resign_date, '%Y-%m-%d'),
        'serviceYears', CASE
            WHEN e.hire_date IS NULL OR ra.resign_date IS NULL THEN ''
            ELSE CONCAT(ROUND(GREATEST(DATEDIFF(ra.resign_date, e.hire_date), 0) / 365.25, 1), ' 年')
        END,
        'handoverProgress', CASE
            WHEN ra.handover_status = 2 THEN '无需交接'
            WHEN hb.total_items IS NULL THEN ''
            ELSE CONCAT(IFNULL(hb.done_items, 0), '/', hb.total_items, ' 已确认')
        END,
        'reason', IFNULL(ra.reason, ''),
        'handover', IFNULL(ra.handover, ''),
        'handoverName', IFNULL(ra.handover_name, ''),
        'submitter', IFNULL(NULLIF(ra.applicant_name, ''), ai.applicant_name),
        'source', IFNULL(ra.source, ''),
        'sourceName', CASE WHEN ra.source = 'HR' THEN 'HR 减员' ELSE '员工申请' END,
        'fileIds', IFNULL(JSON_UNQUOTE(JSON_EXTRACT(ai.form_data, '$.fileIds')), ''),
        'simulation', IFNULL(JSON_UNQUOTE(JSON_EXTRACT(ai.form_data, '$.simulation')), 'HR_SIMULATION_24M'),
        'ehr_employee.name', IFNULL(e.name, ''),
        'ehr_employee.emp_no', IFNULL(e.emp_no, ''),
        'ehr_resign_apply.resign_date', DATE_FORMAT(ra.resign_date, '%Y-%m-%d'),
        'ehr_resign_apply.org_name', IFNULL(NULLIF(ra.org_name, ''), ai.org_path),
        'ehr_resign_apply.reason', IFNULL(ra.reason, ''),
        'ehr_resign_apply.handover', IFNULL(ra.handover, ''),
        'ehr_resign_apply.apply_no', IFNULL(ra.apply_no, ''),
        'ehr_handover_item', JSON_EXTRACT(CONCAT('{"v":', IFNULL(hb.items_json, '[]'), '}'), '$.v')
    )
WHERE ai.biz_type IN ('ehr.reduce', 'ehr.resign')
  AND ai.form_data LIKE '%HR_SIMULATION_24M%'
  AND ra.id IS NOT NULL;

-- 校验：目标 21 张；每个字段非空、JSON 合法、交接明细有行；备份保留首次快照。
SELECT '总目标数' AS check_item, COUNT(*) AS value FROM settings.appr_instance
WHERE biz_type IN ('ehr.reduce', 'ehr.resign') AND form_data LIKE '%HR_SIMULATION_24M%'
UNION ALL
SELECT '备份行数', COUNT(*) FROM settings.bak_118_appr_instance
UNION ALL
SELECT 'JSON非法', SUM(JSON_VALID(form_data) = 0) FROM settings.appr_instance
WHERE biz_type IN ('ehr.reduce', 'ehr.resign') AND form_data LIKE '%HR_SIMULATION_24M%'
UNION ALL
SELECT '组织为空', SUM(IFNULL(JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.orgName')), '') = '')
FROM settings.appr_instance
WHERE biz_type IN ('ehr.reduce', 'ehr.resign') AND form_data LIKE '%HR_SIMULATION_24M%'
UNION ALL
SELECT '司龄为空', SUM(IFNULL(JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.serviceYears')), '') = '')
FROM settings.appr_instance
WHERE biz_type IN ('ehr.reduce', 'ehr.resign') AND form_data LIKE '%HR_SIMULATION_24M%'
UNION ALL
SELECT '交接进度为空', SUM(IFNULL(JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.handoverProgress')), '') = '')
FROM settings.appr_instance
WHERE biz_type IN ('ehr.reduce', 'ehr.resign') AND form_data LIKE '%HR_SIMULATION_24M%'
UNION ALL
SELECT '减员原因为空', SUM(IFNULL(JSON_UNQUOTE(JSON_EXTRACT(form_data, '$."ehr_resign_apply.reason"')), '') = '')
FROM settings.appr_instance
WHERE biz_type IN ('ehr.reduce', 'ehr.resign') AND form_data LIKE '%HR_SIMULATION_24M%'
UNION ALL
SELECT '交接说明为空', SUM(IFNULL(JSON_UNQUOTE(JSON_EXTRACT(form_data, '$."ehr_resign_apply.handover"')), '') = '')
FROM settings.appr_instance
WHERE biz_type IN ('ehr.reduce', 'ehr.resign') AND form_data LIKE '%HR_SIMULATION_24M%'
UNION ALL
SELECT '交接明细无行', SUM(JSON_LENGTH(JSON_EXTRACT(form_data, '$.ehr_handover_item')) = 0)
FROM settings.appr_instance
WHERE biz_type IN ('ehr.reduce', 'ehr.resign') AND form_data LIKE '%HR_SIMULATION_24M%';

-- 截图那张单：SP-20261106-000048（附件名显示为 SP-2026-1106-00048，骆永强，instance 2700000000000020143）
SELECT appr_no,
       JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.employeeName')) AS employee_name,
       JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.empNo')) AS emp_no,
       JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.orgName')) AS org_name,
       JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.serviceYears')) AS service_years,
       JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.handoverProgress')) AS handover_progress,
       JSON_UNQUOTE(JSON_EXTRACT(form_data, '$."ehr_resign_apply.reason"')) AS reason,
       JSON_UNQUOTE(JSON_EXTRACT(form_data, '$."ehr_resign_apply.handover"')) AS handover,
       JSON_EXTRACT(form_data, '$.ehr_handover_item') AS handover_items,
       JSON_UNQUOTE(JSON_EXTRACT(form_data, '$.fileIds')) AS file_ids
FROM settings.appr_instance
WHERE id = 2700000000000020143;
