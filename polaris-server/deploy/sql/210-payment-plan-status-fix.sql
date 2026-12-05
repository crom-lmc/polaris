-- 210 付款/收款计划状态合法化：历史造数写入 SETTLED，后端合法值域是 WAITING/PENDING/APPROVED/POSTED/PAID/REJECTED。
-- 已核实 9112 条 SETTLED 的 settled_amount 全部等于 amount，改成 PAID（已收/已付款）金额口径不变。
-- 幂等可重跑；先备份原状态。
USE polaris_contract;
CREATE TABLE IF NOT EXISTS bak_210_contract_payment_plan_status AS
SELECT id, no, status, settled_amount, amount, NOW() AS bak_at
FROM contract_payment_plan WHERE deleted = 0 AND status = 'SETTLED';

UPDATE contract_payment_plan
SET status = 'PAID', updated_at = NOW()
WHERE deleted = 0 AND status = 'SETTLED';

-- 复核：应无残留 SETTLED
SELECT status, COUNT(*) FROM contract_payment_plan WHERE deleted = 0 GROUP BY status;
