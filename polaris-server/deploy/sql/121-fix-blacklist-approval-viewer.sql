-- ============================================================
-- 121 修复：供应商黑名单演示审批单发起人改为当前演示超管（王浩然）
-- 背景：审批详情走统一账号中心代理，settings 侧 requireParticipant 只允许
--       发起人 / 审批人 / 委托人查看；111 造数把发起人写成随机演示账号，
--       王浩然打开「审批信息」会得到 403，前端显示「审批单不存在或无权限查看」。
-- 口径：只改 111 造数生成的固定 ID 段，不动后续真实业务审批；
--       业务表、审批实例、form_data 快照三处发起人同步为同一账号，避免详情与列表不一致。
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本（106 上执行）
-- ============================================================
SET NAMES utf8mb4;

-- ============ 0. 取当前演示超管账号 ============
SET @admin_id := (SELECT id FROM sso_ms.sso_account
                  WHERE username = 'wanghaoran' AND deleted = 0 LIMIT 1);
SET @admin_name := (SELECT nickname FROM sso_ms.sso_account
                    WHERE username = 'wanghaoran' AND deleted = 0 LIMIT 1);

-- ============ 1. 备份（DDL 隐式提交，必须放在事务外；IF NOT EXISTS 保护首次备份不被重跑覆盖） ============
CREATE TABLE IF NOT EXISTS settings.bak_121_appr_instance AS
SELECT * FROM settings.appr_instance
WHERE (biz_type = 'contract.partner.blacklist' AND id BETWEEN 3100000000000001001 AND 3100000000000001022)
   OR (biz_type = 'contract.partner.blacklist.release' AND id BETWEEN 3100000000000002007 AND 3100000000000002020);

CREATE TABLE IF NOT EXISTS polaris_contract.bak_121_partner_blacklist AS
SELECT * FROM polaris_contract.contract_partner_blacklist
WHERE id BETWEEN 3300000000000000001 AND 3300000000000000022;

START TRANSACTION;

-- ============ 2. 审批实例发起人同步 ============
UPDATE settings.appr_instance a
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
SET a.applicant_id = u.id,
    a.applicant_name = u.nickname,
    a.form_data = JSON_SET(IFNULL(a.form_data, JSON_OBJECT()),
                           '$.applicant', u.nickname,
                           '$.submitter', u.nickname),
    a.updated_at = NOW()
WHERE ((a.biz_type = 'contract.partner.blacklist' AND a.id BETWEEN 3100000000000001001 AND 3100000000000001022)
    OR (a.biz_type = 'contract.partner.blacklist.release' AND a.id BETWEEN 3100000000000002007 AND 3100000000000002020))
  AND (a.applicant_id <> u.id
       OR a.applicant_name IS NULL
       OR a.applicant_name <> u.nickname
       OR JSON_EXTRACT(a.form_data, '$.applicant') IS NULL
       OR JSON_EXTRACT(a.form_data, '$.applicant') <> u.nickname
       OR JSON_EXTRACT(a.form_data, '$.submitter') IS NULL
       OR JSON_EXTRACT(a.form_data, '$.submitter') <> u.nickname);

-- ============ 3. 黑名单业务表发起人同步（含移出申请人） ============
UPDATE polaris_contract.contract_partner_blacklist b
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
SET b.applicant_id = u.id,
    b.applicant_name = u.nickname,
    b.release_applicant_id = CASE WHEN b.release_applicant_id IS NOT NULL THEN u.id ELSE NULL END,
    b.release_applicant_name = CASE WHEN b.release_applicant_id IS NOT NULL THEN u.nickname ELSE '' END,
    b.updated_at = NOW()
WHERE b.id BETWEEN 3300000000000000001 AND 3300000000000000022
  AND (b.applicant_id <> u.id
       OR b.applicant_name IS NULL
       OR b.applicant_name <> u.nickname
       OR (b.release_applicant_id IS NOT NULL AND b.release_applicant_id <> u.id)
       OR (b.release_applicant_name IS NULL AND b.release_applicant_id IS NOT NULL)
       OR (b.release_applicant_id IS NOT NULL AND b.release_applicant_name <> u.nickname));

COMMIT;

-- ============ 4. 复核 ============
SELECT 'appr_total' item, COUNT(*) n
FROM settings.appr_instance a
WHERE (a.biz_type = 'contract.partner.blacklist' AND a.id BETWEEN 3100000000000001001 AND 3100000000000001022)
   OR (a.biz_type = 'contract.partner.blacklist.release' AND a.id BETWEEN 3100000000000002007 AND 3100000000000002020);

SELECT 'appr_admin' item, COUNT(*) n
FROM settings.appr_instance a
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
WHERE ((a.biz_type = 'contract.partner.blacklist' AND a.id BETWEEN 3100000000000001001 AND 3100000000000001022)
    OR (a.biz_type = 'contract.partner.blacklist.release' AND a.id BETWEEN 3100000000000002007 AND 3100000000000002020))
  AND a.applicant_id = u.id
  AND a.applicant_name = u.nickname
  AND JSON_EXTRACT(a.form_data, '$.applicant') = u.nickname
  AND JSON_EXTRACT(a.form_data, '$.submitter') = u.nickname;

SELECT 'biz_total' item, COUNT(*) n
FROM polaris_contract.contract_partner_blacklist b
WHERE b.id BETWEEN 3300000000000000001 AND 3300000000000000022;

SELECT 'biz_admin' item, COUNT(*) n
FROM polaris_contract.contract_partner_blacklist b
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
WHERE b.id BETWEEN 3300000000000000001 AND 3300000000000000022
  AND b.applicant_id = u.id
  AND b.applicant_name = u.nickname;

SELECT CASE WHEN
       (SELECT COUNT(*) FROM settings.appr_instance a
         WHERE (a.biz_type = 'contract.partner.blacklist' AND a.id BETWEEN 3100000000000001001 AND 3100000000000001022)
            OR (a.biz_type = 'contract.partner.blacklist.release' AND a.id BETWEEN 3100000000000002007 AND 3100000000000002020)) = 32
       AND (SELECT COUNT(*) FROM settings.appr_instance a
            JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
            WHERE ((a.biz_type = 'contract.partner.blacklist' AND a.id BETWEEN 3100000000000001001 AND 3100000000000001022)
                OR (a.biz_type = 'contract.partner.blacklist.release' AND a.id BETWEEN 3100000000000002007 AND 3100000000000002020))
              AND a.applicant_id = u.id
              AND a.applicant_name = u.nickname
              AND JSON_EXTRACT(a.form_data, '$.applicant') = u.nickname
              AND JSON_EXTRACT(a.form_data, '$.submitter') = u.nickname) = 32
       AND (SELECT COUNT(*) FROM polaris_contract.contract_partner_blacklist b
            JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
            WHERE b.id BETWEEN 3300000000000000001 AND 3300000000000000022
              AND b.applicant_id = u.id
              AND b.applicant_name = u.nickname) = 22
       THEN 'PROD-OK' ELSE 'CHECK-FAIL' END AS result;
