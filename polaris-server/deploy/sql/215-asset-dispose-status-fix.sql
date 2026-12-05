-- 215 资产报废单状态修复（2026-12-06）
-- 背景：rebuild_v2.py / asset_seed.py 造数把 ast_dispose.status 写成 EFFECTIVE；
--       后端 AssetDisposeServiceImpl 只把 DONE/DISPOSED 当终态，前端 DOC_STATUS 无 EFFECTIVE，
--       兜底显示「待处理」，导致全部报废单状态失真。
-- 口径：终态统一用 DISPOSED（资产卡片四态同值），前端显示「已处置」。
-- 幂等：只更新 EFFECTIVE，备份原行；重跑不会重复备份。

CREATE TABLE IF NOT EXISTS polaris_asset.bak_215_ast_dispose AS
SELECT * FROM polaris_asset.ast_dispose WHERE 1 = 0;

INSERT INTO polaris_asset.bak_215_ast_dispose
SELECT * FROM polaris_asset.ast_dispose
WHERE deleted = 0 AND status = 'EFFECTIVE';

UPDATE polaris_asset.ast_dispose
SET status = 'DISPOSED', updated_at = NOW()
WHERE deleted = 0 AND status = 'EFFECTIVE';

SELECT status, COUNT(*) AS cnt
FROM polaris_asset.ast_dispose
WHERE deleted = 0
GROUP BY status;
