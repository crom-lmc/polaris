-- 应收应付统计卡/账龄分布为 0 的数据修复（2026-12-06）
-- 根因：rebuild_v2.py 把全部 9112 张应收应付单写成非法状态 SETTLED 且 written_off_amount=0。
--       统计与账龄只认 APPROVED/POSTED 且有未核销余额的单据，因此卡片和分档全为 0。
-- 口径：稳定哈希把单据分成「已结清」与「在途未结清」两类，避免每次重跑结果漂移。
--   已结清：status=PAID，written_off_amount=amount（余额 0，不再计入账龄）。
--   在途未结清：status=POSTED，按 0/35%/70% 三种核销进度留余额，计入统计与账龄。
-- 幂等：只处理 status='SETTLED' 的行；首次执行前备份，重跑不会二次改变已修复数据。
CREATE TABLE IF NOT EXISTS polaris_finance.bak_212_fin_ar_ap AS
SELECT id, no, status, written_off_amount, updated_at
FROM polaris_finance.fin_ar_ap
WHERE deleted = 0;

UPDATE polaris_finance.fin_ar_ap
SET status = CASE WHEN CRC32(no) % 100 < 62 THEN 'PAID' ELSE 'POSTED' END,
    written_off_amount = CASE
        WHEN CRC32(no) % 100 < 62 THEN amount
        WHEN CRC32(no) % 10 < 4 THEN ROUND(amount * 0.35, 2)
        WHEN CRC32(no) % 10 < 7 THEN ROUND(amount * 0.70, 2)
        ELSE 0
    END,
    updated_at = NOW()
WHERE deleted = 0
  AND status = 'SETTLED';

-- 验证：状态只剩 APPROVED/POSTED/PAID；POSTED 行必须有正余额
SELECT status, type, COUNT(*) AS cnt, ROUND(SUM(amount - written_off_amount), 2) AS balance
FROM polaris_finance.fin_ar_ap
WHERE deleted = 0
GROUP BY status, type
ORDER BY status, type;
