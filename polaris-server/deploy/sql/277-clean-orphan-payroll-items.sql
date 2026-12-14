-- 清理薪资核算单重建后残留的明细行
-- 背景：275 脚本的幂等 DELETE 范围按本次明细条数（8913）生成，
--       上次造数明细为 9229 条，ID 段多出 ...008914~...009228 共 316 行未被删除，
--       导致核算单人数/金额勾稽不一致、已离职员工仍出现在明细里。
-- 处理：先备份残留行，再按 ID 段精确删除。幂等可重跑。

USE ehr;

CREATE TABLE IF NOT EXISTS bak_20261214_orphan_payroll_item AS
  SELECT * FROM ehr.ehr_payroll_item WHERE 1=0;

INSERT INTO bak_20261214_orphan_payroll_item
  SELECT * FROM ehr.ehr_payroll_item
  WHERE id BETWEEN 8110000000000008914 AND 8119999999999999999
    AND id NOT IN (SELECT id FROM bak_20261214_orphan_payroll_item);

DELETE FROM ehr.ehr_payroll_item
  WHERE id BETWEEN 8110000000000008914 AND 8119999999999999999;

-- 验证：明细应剩 8913 条，且 ID 段连续到 ...008912
SELECT 'item' t, COUNT(*) c, MIN(id) mn, MAX(id) mx
  FROM ehr.ehr_payroll_item
  WHERE id BETWEEN 8110000000000000000 AND 8119999999999999999;
