-- 170-seed-remove-pending-onboard-employee.sql
-- 清理赖梦超 A0164（员工ID 2120186243180294146）：status=25「入职审批通过」为入职流程中间态，
-- 不算编制内在职（编制口径 status IN 30/40）。该行是人员名录里卡在待办理入职的残留数据。
-- 最小影响面：仅软删除 ehr_employee 该条记录（deleted=1、status=60）；
-- 保留 sso_account 账号 laimengchao 及其 4 个角色、13 条报销审批、53 篇知识库文章、1 条考勤记录不做删除，
-- 避免破坏以该账号为主体的其他演示业务数据。
-- 幂等 + 备份：固定员工 ID，仅当 deleted=0 时更新；重复执行不产生副作用。
-- 执行库：ehr，106 MySQL 5.7。

SET NAMES utf8mb4;
USE ehr;

CREATE TABLE IF NOT EXISTS ehr.bak_170_employee LIKE ehr.ehr_employee;
INSERT IGNORE INTO ehr.bak_170_employee
  SELECT * FROM ehr_employee WHERE id = 2120186243180294146;

UPDATE ehr_employee
SET deleted = 1, status = 60, resign_date = CURDATE(),
    resign_reason = CONCAT(COALESCE(resign_reason,''), ' [170清理:status=25入职审批通过未办理入职,非编制内]'),
    updated_at = NOW()
WHERE id = 2120186243180294146 AND deleted = 0 AND status = 25;

SELECT 'target' item, id, emp_no, name, status, deleted FROM ehr_employee WHERE id = 2120186243180294146;
SELECT 'status25_left' item, COUNT(*) cnt FROM ehr_employee WHERE status = 25 AND deleted = 0;
SELECT 'backup' item, COUNT(*) cnt FROM ehr.bak_170_employee WHERE id = 2120186243180294146;
SELECT 'account_kept' item, COUNT(*) cnt FROM sso_ms.sso_account WHERE id = 2120188758001094658 AND deleted = 0;
SELECT 'result' item, 'PROD-OK' status;
