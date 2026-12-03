-- 167-seed-fix-missing-accounts.sql
-- 修复 164 补员中 2 个账号因 username 唯一键冲突被 INSERT IGNORE 跳过的问题。
-- 根因：zhoumin / hejing 已被线上既有 EHR 账号占用（2700000000000041007 / 2700000000000041013）。
-- 处理：为 B0099 周敏、B0107 何静分配唯一用户名 zhoumin_b99 / hejing_b107，补建账号并同步员工用户名、邮箱。
-- 幂等：固定 ID、备份涉及行、INSERT IGNORE / UPDATE 固定 ID。
-- 执行库：ehr / sso_ms，106 MySQL 5.7，中文 SQL 使用 --default-character-set=utf8mb4。

SET NAMES utf8mb4;
USE ehr;

CREATE TABLE IF NOT EXISTS sso_ms.bak_167_account LIKE sso_ms.sso_account;
INSERT IGNORE INTO sso_ms.bak_167_account
  SELECT * FROM sso_ms.sso_account WHERE id IN (7200000000000000099,7200000000000000107);

CREATE TABLE IF NOT EXISTS ehr.bak_167_employee LIKE ehr.ehr_employee;
INSERT IGNORE INTO ehr.bak_167_employee
  SELECT * FROM ehr.ehr_employee WHERE id IN (7200000000000010099,7200000000000010107);

INSERT IGNORE INTO sso_ms.sso_account
  (id, username, nickname, password_hash, status, source, pwd_reset_required, login_fail_count,
   data_scope_org_code, created_at, updated_at, deleted)
SELECT 7200000000000000099, 'zhoumin_b99', '周敏',
       (SELECT password_hash FROM sso_ms.sso_account WHERE username='liguixia' AND deleted=0 LIMIT 1),
       1, 'ehr', 0, 0, e.org_code, e.hire_date, e.hire_date, 0
FROM ehr.ehr_employee e WHERE e.id = 7200000000000010099 AND e.deleted = 0;

INSERT IGNORE INTO sso_ms.sso_account
  (id, username, nickname, password_hash, status, source, pwd_reset_required, login_fail_count,
   data_scope_org_code, created_at, updated_at, deleted)
SELECT 7200000000000000107, 'hejing_b107', '何静',
       (SELECT password_hash FROM sso_ms.sso_account WHERE username='liguixia' AND deleted=0 LIMIT 1),
       1, 'ehr', 0, 0, e.org_code, e.hire_date, e.hire_date, 0
FROM ehr.ehr_employee e WHERE e.id = 7200000000000010107 AND e.deleted = 0;

UPDATE ehr.ehr_employee
SET account_username = CASE id
      WHEN 7200000000000010099 THEN 'zhoumin_b99'
      WHEN 7200000000000010107 THEN 'hejing_b107'
    END,
    email = CASE id
      WHEN 7200000000000010099 THEN 'zhoumin_b99@polaris.cn'
      WHEN 7200000000000010107 THEN 'hejing_b107@polaris.cn'
    END,
    updated_at = NOW()
WHERE id IN (7200000000000010099,7200000000000010107) AND deleted = 0;

SELECT 'account_cnt' item, COUNT(*) cnt
FROM sso_ms.sso_account WHERE id BETWEEN 7200000000000000001 AND 7200000000000000134 AND deleted = 0;
SELECT 'missing_account' item, COUNT(*) cnt
FROM ehr.ehr_employee e
LEFT JOIN sso_ms.sso_account a ON a.id = e.account_id
WHERE e.id BETWEEN 7200000000000010001 AND 7200000000000010134 AND e.deleted = 0 AND a.id IS NULL;
SELECT 'dup_username' item, username, COUNT(*) cnt
FROM sso_ms.sso_account WHERE id BETWEEN 7200000000000000001 AND 7200000000000000134 AND deleted = 0
GROUP BY username HAVING cnt > 1;
SELECT 'target_username' item, id, account_id, account_username, email
FROM ehr.ehr_employee WHERE id IN (7200000000000010099,7200000000000010107);
SELECT 'result' item, 'PROD-OK' status;
