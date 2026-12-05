-- 报废处置方式统一为中文展示名（与 AssetDispose.method「报废/变卖」口径一致）
-- 幂等：先备份将被变更的行，再只更新历史编码值；可重复执行。
CREATE TABLE IF NOT EXISTS bak_216_ast_dispose AS SELECT * FROM ast_dispose WHERE 1 = 0;

INSERT INTO bak_216_ast_dispose
SELECT d.* FROM ast_dispose d
WHERE d.method IN ('SCRAP', 'SELL', 'SALE')
  AND NOT EXISTS (SELECT 1 FROM bak_216_ast_dispose b WHERE b.id = d.id);

UPDATE ast_dispose
SET method = CASE method
    WHEN 'SCRAP' THEN '报废'
    WHEN 'SELL' THEN '变卖'
    WHEN 'SALE' THEN '变卖'
    ELSE method
  END
WHERE method IN ('SCRAP', 'SELL', 'SALE');

SELECT method, COUNT(*) AS cnt FROM ast_dispose GROUP BY method;
