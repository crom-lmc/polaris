-- 233 历史报废审批单 form_data 字段补全（2026-12-13）
-- 现象：审批详情「报废单信息」里资产编号/规格型号/报废方式/单据编号/申请日期/归属部门显示「—」。
-- 根因：历史报废单 appr_instance.form_data 只有 no/assetName/originalValue/accumDep/reason 五个 key，
--       缺 assetNo/spec/netValue/method/applyDate/dept/bizNo；审批页配置（200-asset-approval-page.sql）
--       要求这些字段，取不到即「—」。并非审批单没数据。
-- 口径：只补缺失 key，不覆盖已有值（JSON_CONTAINS_PATH 判定），可重复执行；值取自报废单自身快照
--       ast_dispose（card_no/spec/method/apply_date/dept/金额），method 由 SCRAP/SELL 归一成中文，
--       netValue = originalValue - accumDep。
-- 依赖：先执行 224/225/232（财务闭环字段、部门回填、审批实例回填）。执行库：settings + polaris_asset。

-- 0. 备份将被更新的 form_data（仅报废审批实例）
CREATE TABLE IF NOT EXISTS settings.bak_233_appr_dispose_formdata AS
SELECT id, biz_id, form_data FROM settings.appr_instance WHERE 1 = 0;
INSERT INTO settings.bak_233_appr_dispose_formdata (id, biz_id, form_data)
SELECT i.id, i.biz_id, i.form_data
FROM settings.appr_instance i
WHERE i.biz_type = 'asset.dispose.approve' AND i.deleted = 0;

-- 1. 幂等补齐 form_data（逐字段 JSON_SET，仅当 key 不存在时写入）
UPDATE settings.appr_instance i
JOIN polaris_asset.ast_dispose d
  ON d.id = CAST(i.biz_id AS UNSIGNED) AND d.deleted = 0
SET i.form_data = JSON_SET(i.form_data,
    '$.assetNo',    IF(JSON_CONTAINS_PATH(i.form_data, 'one', '$.assetNo'),    JSON_EXTRACT(i.form_data, '$.assetNo'),    d.card_no),
    '$.spec',       IF(JSON_CONTAINS_PATH(i.form_data, 'one', '$.spec'),       JSON_EXTRACT(i.form_data, '$.spec'),       d.spec),
    '$.method',     IF(JSON_CONTAINS_PATH(i.form_data, 'one', '$.method'),     JSON_EXTRACT(i.form_data, '$.method'),
                       CASE d.method WHEN 'SCRAP' THEN '报废' WHEN 'SELL' THEN '变卖' WHEN 'SALE' THEN '变卖' ELSE d.method END),
    '$.applyDate',  IF(JSON_CONTAINS_PATH(i.form_data, 'one', '$.applyDate'),  JSON_EXTRACT(i.form_data, '$.applyDate'),  d.apply_date),
    '$.dept',       IF(JSON_CONTAINS_PATH(i.form_data, 'one', '$.dept'),       JSON_EXTRACT(i.form_data, '$.dept'),       d.dept),
    '$.bizNo',      IF(JSON_CONTAINS_PATH(i.form_data, 'one', '$.bizNo'),      JSON_EXTRACT(i.form_data, '$.bizNo'),      d.no),
    '$.netValue',   IF(JSON_CONTAINS_PATH(i.form_data, 'one', '$.netValue'),   JSON_EXTRACT(i.form_data, '$.netValue'),
                       CAST((d.original_value - d.accum_dep) AS DECIMAL(18,2)))
  ),
  i.updated_at = NOW()
WHERE i.biz_type = 'asset.dispose.approve' AND i.deleted = 0
  AND (NOT JSON_CONTAINS_PATH(i.form_data, 'one', '$.assetNo')
    OR NOT JSON_CONTAINS_PATH(i.form_data, 'one', '$.spec')
    OR NOT JSON_CONTAINS_PATH(i.form_data, 'one', '$.method')
    OR NOT JSON_CONTAINS_PATH(i.form_data, 'one', '$.applyDate')
    OR NOT JSON_CONTAINS_PATH(i.form_data, 'one', '$.dept')
    OR NOT JSON_CONTAINS_PATH(i.form_data, 'one', '$.bizNo')
    OR NOT JSON_CONTAINS_PATH(i.form_data, 'one', '$.netValue'));

-- 2. 校验：补完后各字段缺失数应为 0
SELECT COUNT(*) AS total,
  SUM(form_data NOT LIKE '%"assetNo"%') AS miss_assetNo,
  SUM(form_data NOT LIKE '%"spec"%')    AS miss_spec,
  SUM(form_data NOT LIKE '%"method"%')  AS miss_method,
  SUM(form_data NOT LIKE '%"applyDate"%') AS miss_applyDate,
  SUM(form_data NOT LIKE '%"dept"%')    AS miss_dept,
  SUM(form_data NOT LIKE '%"netValue"%') AS miss_netValue
FROM settings.appr_instance
WHERE biz_type = 'asset.dispose.approve' AND deleted = 0;

-- 3. 抽样核对截图单据 BF-20261011-000001
SELECT i.biz_no, i.form_data
FROM settings.appr_instance i
WHERE i.biz_type = 'asset.dispose.approve' AND i.biz_no = 'BF-20261011-000001';
