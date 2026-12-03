-- 176 服务台专员数据范围修正
-- 问题：12 个服务台账号 data_scope_org_code 被设成各自服务台部门（如 XC000100010009），
--       而工单 org_code 存的是申请人部门，派单规则 org_code 全为 XC0001（集团根）、
--       dept_names 覆盖全集团各部门。服务台跨部门受理，用部门前缀过滤导致工单池全空，
--       甚至已派给本人的工单（org_code=XC0001）也看不到。
-- 修复：将服务台专员 data_scope 对齐派单规则，设为集团根 XC0001。
-- 幂等：仅更新范围不等于 XC0001 的记录。
UPDATE sso_ms.sso_account
SET data_scope_org_code = 'XC0001', updated_at = NOW()
WHERE id BETWEEN 7100000000000000001 AND 7100000000000000012
  AND (data_scope_org_code IS NULL OR data_scope_org_code <> 'XC0001');

SELECT id, username, nickname, data_scope_org_code AS scope_after
FROM sso_ms.sso_account
WHERE id BETWEEN 7100000000000000001 AND 7100000000000000012
ORDER BY id;
