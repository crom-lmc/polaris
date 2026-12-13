-- 243 发薪凭证科目补齐（2026-12-13）
-- 用户确认：凭证按「工资费用 / 社保费用」拆分两张。
-- 财务侧 VoucherApi.post 的 subject 是自由文本（不强制在 fin_subject 存在），
-- 但为便于财务主数据一致，这里补两条会计科目；已存在则不改。
-- 幂等：INSERT IGNORE + 固定 ID；执行库 finance。

USE polaris_finance;

INSERT IGNORE INTO `fin_subject`
  (`id`, `code`, `name`, `level`, `balance_direction`, `category`, `status`, `org_code`, `created_at`, `updated_at`, `deleted`)
VALUES
 (2026141000000000001, '66020101', '工资费用', 3, 'DEBIT', 'EXPENSE', 'ENABLED', 'XC0001', NOW(), NOW(), 0),
 (2026141000000000002, '66020102', '社保费用', 3, 'DEBIT', 'EXPENSE', 'ENABLED', 'XC0001', NOW(), NOW(), 0);

SELECT id, code, name, category FROM fin_subject WHERE name IN ('工资费用','社保费用') AND deleted = 0;
SELECT '243 payroll subjects done' AS result;
