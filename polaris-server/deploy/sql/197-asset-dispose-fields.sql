-- 197 报废单补齐列表字段并落库快照（2026-12-05）
-- 背景：报废申请表单只有资产编号/处置方式/金额，列表却展示资产/原值/固定资产核销/净值/原因/申请日期/成本中心，
--       名称/原值只能靠前端按卡片实时推导，卡片变化后历史报废单口径会漂移；原因/申请日期根本无法录入。
-- 口径：建单时把卡片关键字段快照到报废单；原值取卡片，累计折旧取折旧明细合计，净值=原值-累计折旧（清理凭证金额）；
--       报废原因必填，申请日期默认当天，方式沿用中文（报废/变卖/调拨），成本中心显示名称、内部存编码。
-- 幂等：全部语句可重复执行；执行前自动留一份 bak 表备份；同时同步审批场景字段定义。

CREATE TABLE IF NOT EXISTS polaris_asset.ast_dispose_bak_20261205 AS
SELECT * FROM polaris_asset.ast_dispose;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='asset_name');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `asset_name` varchar(200) NOT NULL DEFAULT '''' COMMENT ''资产名称快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='spec');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `spec` varchar(200) NOT NULL DEFAULT '''' COMMENT ''规格型号快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='original_value');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `original_value` decimal(18,2) NOT NULL DEFAULT 0.00 COMMENT ''原值快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='accum_dep');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `accum_dep` decimal(18,2) NOT NULL DEFAULT 0.00 COMMENT ''累计折旧快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='reason');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `reason` varchar(500) NOT NULL DEFAULT '''' COMMENT ''报废原因''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='apply_date');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `apply_date` varchar(20) NOT NULL DEFAULT '''' COMMENT ''申请日期 yyyy-MM-dd''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='cost_center');
SET @sql = IF(@col = 0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `cost_center` varchar(64) NOT NULL DEFAULT '''' COMMENT ''成本中心快照（编码）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量单据回填：名称/规格/原值取卡片真实值；累计折旧取折旧明细合计；净值(amount)为 0 时按原值-累计折旧补；
-- 申请日期取建单日期。新增列 NOT NULL DEFAULT，必须用 IF(=0/='') 判定而非 COALESCE。
UPDATE polaris_asset.ast_dispose d
LEFT JOIN polaris_asset.ast_asset_card c ON c.asset_no = d.card_no AND c.deleted = 0
LEFT JOIN (SELECT card_no, SUM(amount) dep FROM polaris_asset.ast_depreciation WHERE deleted = 0 GROUP BY card_no) dp
       ON dp.card_no = d.card_no
SET d.asset_name = COALESCE(NULLIF(d.asset_name, ''), c.name, ''),
    d.spec = COALESCE(NULLIF(d.spec, ''), c.spec, ''),
    d.original_value = IF(d.original_value IS NULL OR d.original_value = 0, COALESCE(c.original_value, 0), d.original_value),
    d.accum_dep = IF(d.accum_dep IS NULL OR d.accum_dep = 0, COALESCE(dp.dep, 0), d.accum_dep),
    d.amount = IF(d.amount IS NULL OR d.amount = 0, GREATEST(COALESCE(c.original_value, 0) - COALESCE(dp.dep, 0), 0), d.amount),
    d.apply_date = COALESCE(NULLIF(d.apply_date, ''), DATE_FORMAT(d.created_at, '%Y-%m-%d'))
WHERE d.deleted = 0;

-- 审批场景字段同步：报废审批详情补齐原值/净值/规格/申请日期/处置方式，保持与业务页面同口径。
CREATE TABLE IF NOT EXISTS settings.cfg_biz_scene_bak_20261205 AS
SELECT * FROM settings.cfg_biz_scene WHERE biz_type = 'asset.dispose.approve';

UPDATE settings.cfg_biz_scene
SET form_schema = JSON_ARRAY(
      JSON_OBJECT('code','disposeId','name','报废单','dataType','STRING'),
      JSON_OBJECT('code','no','name','报废单号','dataType','STRING'),
      JSON_OBJECT('code','assetNo','name','资产编号','dataType','STRING'),
      JSON_OBJECT('code','assetName','name','资产名称','dataType','STRING'),
      JSON_OBJECT('code','spec','name','规格型号','dataType','STRING'),
      JSON_OBJECT('code','originalValue','name','原值','dataType','NUMBER'),
      JSON_OBJECT('code','netValue','name','净值','dataType','NUMBER'),
      JSON_OBJECT('code','method','name','处置方式','dataType','STRING'),
      JSON_OBJECT('code','reason','name','报废原因','dataType','STRING'),
      JSON_OBJECT('code','applyDate','name','申请日期','dataType','STRING'),
      JSON_OBJECT('code','dept','name','归属部门','dataType','ORG'),
      JSON_OBJECT('code','applicant','name','申请人','dataType','STRING')),
    field_schema = JSON_ARRAY(
      JSON_OBJECT('code','no','name','报废单号','source','FORM','format','text'),
      JSON_OBJECT('code','assetName','name','资产名称','source','FORM','format','text'),
      JSON_OBJECT('code','spec','name','规格型号','source','FORM','format','text'),
      JSON_OBJECT('code','originalValue','name','原值','source','FORM','format','currency'),
      JSON_OBJECT('code','netValue','name','净值','source','FORM','format','currency'),
      JSON_OBJECT('code','method','name','处置方式','source','FORM','format','text'),
      JSON_OBJECT('code','reason','name','报废原因','source','FORM','format','text'),
      JSON_OBJECT('code','applyDate','name','申请日期','source','FORM','format','text'),
      JSON_OBJECT('code','dept','name','归属部门','source','FORM','format','text'),
      JSON_OBJECT('code','applicant','name','申请人','source','FORM','format','text'),
      JSON_OBJECT('code','submitter','name','提交人','source','SYSTEM','format','text'))
WHERE biz_type = 'asset.dispose.approve' AND deleted = 0;

-- 校验：SELECT no,card_no,asset_name,original_value,accum_dep,amount,reason,apply_date FROM polaris_asset.ast_dispose WHERE deleted=0;
