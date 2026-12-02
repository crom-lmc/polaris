-- ============================================================================
-- 143 - 新应用融入应用中心体系：服务台归星员生活区，资产中心归指挥舰桥
--
-- 口径：
--   service 北极星驿·服务台 → app_type=PORTAL（星员生活区），图标 /icons/service.svg
--   asset   北极星仓·资产中心 → app_type=MANAGEMENT（指挥舰桥），图标 /icons/asset.svg
-- 分组标题与「我的应用」同源，取 settings 字典 sso.application_type 的 label。
-- 幂等：先备份再 UPDATE，可重复执行。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 143-app-center-service-asset.sql
-- ============================================================================

USE sso_ms;

DROP TABLE IF EXISTS sso_ms.bak_143_sso_application;
CREATE TABLE sso_ms.bak_143_sso_application AS
SELECT id, code, name, app_type, icon, base_url, redirect_uri, updated_at
  FROM sso_application WHERE deleted = 0 AND code IN ('service', 'asset');

UPDATE sso_application
   SET name = '北极星驿·服务台',
       app_type = 'PORTAL',
       icon = '/icons/service.svg',
       base_url = 'https://polaris-service.laimengchao.site',
       redirect_uri = 'https://polaris-service.laimengchao.site/callback',
       updated_at = NOW()
 WHERE code = 'service' AND deleted = 0;

UPDATE sso_application
   SET name = '北极星仓·资产中心',
       app_type = 'MANAGEMENT',
       icon = '/icons/asset.svg',
       base_url = 'https://polaris-asset.laimengchao.site',
       redirect_uri = 'https://polaris-asset.laimengchao.site/callback',
       updated_at = NOW()
 WHERE code = 'asset' AND deleted = 0;

USE settings;

DROP TABLE IF EXISTS settings.bak_143_application_type_dict;
CREATE TABLE settings.bak_143_application_type_dict AS
SELECT id, value, label, remark, updated_at
  FROM cfg_dict_item
 WHERE deleted = 0 AND type_code = 'sso.application_type' AND value IN ('MANAGEMENT', 'PORTAL');

UPDATE cfg_dict_item
   SET label = '指挥舰桥', updated_at = NOW()
 WHERE deleted = 0 AND type_code = 'sso.application_type' AND value = 'MANAGEMENT';

UPDATE cfg_dict_item
   SET label = '星员生活区', updated_at = NOW()
 WHERE deleted = 0 AND type_code = 'sso.application_type' AND value = 'PORTAL';

SELECT code, name, app_type, icon, base_url, redirect_uri
  FROM sso_ms.sso_application
 WHERE deleted = 0 AND code IN ('service', 'asset')
 ORDER BY code;

SELECT value, label FROM settings.cfg_dict_item
 WHERE deleted = 0 AND type_code = 'sso.application_type' AND value IN ('MANAGEMENT', 'PORTAL')
 ORDER BY sort;
