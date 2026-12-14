-- 262 补齐薪资档案/员工银行卡缺失的中文支行（幂等）
-- 背景：50 条档案 + 50 条员工卡 branch 为空，列表只显示银行编码+卡号。
-- 口径：branch = 中文银行名 + 城市 + 分行，与既有 seeding 格式一致（如「建设银行西安分行」）。
-- 只填空值，不覆盖已有支行；城市按 id 取模轮换，保证分布自然。
USE `ehr`;
SET NAMES utf8mb4;

-- 备份补数前快照（幂等：NOT EXISTS 按 id 去重）
CREATE TABLE IF NOT EXISTS `ehr_salary_archive_bak_20261214_branch` LIKE `ehr_salary_archive`;
INSERT INTO `ehr_salary_archive_bak_20261214_branch`
SELECT a.* FROM `ehr_salary_archive` a
WHERE NOT EXISTS (SELECT 1 FROM `ehr_salary_archive_bak_20261214_branch` b WHERE b.id = a.id);

-- 档案表：中文银行名映射 + 城市轮换
UPDATE `ehr_salary_archive` a
SET a.bank_branch = CONCAT(
    CASE a.bank_name
      WHEN 'icbc' THEN '工商银行' WHEN 'abc' THEN '农业银行' WHEN 'boc' THEN '中国银行'
      WHEN 'ccb' THEN '建设银行' WHEN 'bocom' THEN '交通银行' WHEN 'psbc' THEN '邮储银行'
      WHEN 'cmb' THEN '招商银行' WHEN 'citic' THEN '中信银行' WHEN 'spdb' THEN '浦发银行'
      WHEN 'cmbc' THEN '民生银行' WHEN 'cib' THEN '兴业银行' WHEN 'cgb' THEN '广发银行'
      WHEN 'pab' THEN '平安银行' WHEN 'hxb' THEN '华夏银行' WHEN 'ceb' THEN '光大银行'
      WHEN 'czb' THEN '浙商银行' WHEN 'bsb' THEN '渤海银行'
      ELSE CONCAT(a.bank_name, '银行')
    END,
    ELT((a.id % 7) + 1, '西安', '北京', '上海', '深圳', '成都', '武汉', '广州'),
    '分行'
  ), a.updated_at = NOW()
WHERE a.deleted = 0 AND a.bank_account <> ''
  AND (a.bank_branch IS NULL OR a.bank_branch = '');

-- 员工银行卡表：同样口径（只填空值）
UPDATE `ehr_emp_bank` b
SET b.branch = CONCAT(
    CASE b.bank
      WHEN 'icbc' THEN '工商银行' WHEN 'abc' THEN '农业银行' WHEN 'boc' THEN '中国银行'
      WHEN 'ccb' THEN '建设银行' WHEN 'bocom' THEN '交通银行' WHEN 'psbc' THEN '邮储银行'
      WHEN 'cmb' THEN '招商银行' WHEN 'citic' THEN '中信银行' WHEN 'spdb' THEN '浦发银行'
      WHEN 'cmbc' THEN '民生银行' WHEN 'cib' THEN '兴业银行' WHEN 'cgb' THEN '广发银行'
      WHEN 'pab' THEN '平安银行' WHEN 'hxb' THEN '华夏银行' WHEN 'ceb' THEN '光大银行'
      WHEN 'czb' THEN '浙商银行' WHEN 'bsb' THEN '渤海银行'
      ELSE CONCAT(b.bank, '银行')
    END,
    ELT((b.id % 7) + 1, '西安', '北京', '上海', '深圳', '成都', '武汉', '广州'),
    '分行'
  ), b.updated_at = NOW()
WHERE COALESCE(b.deleted, 0) = 0 AND b.account_no <> ''
  AND (b.branch IS NULL OR b.branch = '');

SELECT '262 bank branch fill done' AS result;
