-- 217: 撤销误归还 ZC-20220114-000003 / LY-20230331-000001，重新挂给王浩然
-- 幂等：备份表按主键去重；UPDATE 只命中仍为误归还状态的记录

CREATE TABLE IF NOT EXISTS bak_217_ast_use AS SELECT * FROM ast_use WHERE 1=0;
INSERT INTO bak_217_ast_use SELECT * FROM ast_use u
WHERE u.no='LY-20230331-000001'
  AND NOT EXISTS (SELECT 1 FROM bak_217_ast_use b WHERE b.id=u.id);

CREATE TABLE IF NOT EXISTS bak_217_ast_asset_card AS SELECT * FROM ast_asset_card WHERE 1=0;
INSERT INTO bak_217_ast_asset_card SELECT * FROM ast_asset_card c
WHERE c.asset_no='ZC-20220114-000003'
  AND NOT EXISTS (SELECT 1 FROM bak_217_ast_asset_card b WHERE b.id=c.id);

UPDATE ast_use SET status='IN_USE', return_date='', updated_at=NOW()
WHERE no='LY-20230331-000001' AND status='RETURNED' AND deleted=0;

UPDATE ast_asset_card SET status='IN_USE', custodian='王浩然', updated_at=NOW()
WHERE asset_no='ZC-20220114-000003' AND status='IDLE' AND deleted=0;

SELECT no,card_no,asset_name,applicant_name,dept_name,status,return_date
FROM ast_use WHERE no='LY-20230331-000001';
SELECT asset_no,name,status,custodian,dept_name,org_code
FROM ast_asset_card WHERE asset_no='ZC-20220114-000003';
