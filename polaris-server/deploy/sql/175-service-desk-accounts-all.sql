-- 175 补齐全部 12 位服务台专员（西安/上海/北京/广州各 2 人 + 人力资源中心 4 人）
-- 174 只覆盖了账号中心按「人力资源中心-服务台」筛出的 4 人，本次补齐遗漏的 8 人，
-- 并统一全员邮箱、SERVICE_AGENT + EMPLOYEE_SELF 角色、应用授权。
-- 幂等：邮箱仅补空；角色/应用授权 INSERT IGNORE。

UPDATE sso_ms.sso_account a
SET a.email = CONCAT(a.username, '@xckj.com'), a.updated_at = NOW()
WHERE a.username IN (
  'zhaopengfei','qianyajing','sunhaoran','lixinyi',
  'zhoumingyuan','wuyutong','zhensiying','wangjunjie',
  'fengjingyi','chenzhiqiang','chuxiaofeng','weianran'
)
AND (a.email IS NULL OR a.email = '')
AND CONCAT(a.username, '@xckj.com') NOT IN (
  SELECT email FROM (SELECT email FROM sso_ms.sso_account WHERE email IS NOT NULL) x
);

INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, r.id
FROM sso_ms.sso_account a
CROSS JOIN sso_ms.sso_role r
WHERE a.username IN (
  'zhaopengfei','qianyajing','sunhaoran','lixinyi',
  'zhoumingyuan','wuyutong','zhensiying','wangjunjie',
  'fengjingyi','chenzhiqiang','chuxiaofeng','weianran'
)
AND r.code IN ('SERVICE_AGENT', 'EMPLOYEE_SELF');

INSERT IGNORE INTO sso_ms.sso_account_app (account_id, app_id)
SELECT a.id, app.id
FROM sso_ms.sso_account a
CROSS JOIN sso_ms.sso_application app
WHERE a.username IN (
  'zhaopengfei','qianyajing','sunhaoran','lixinyi',
  'zhoumingyuan','wuyutong','zhensiying','wangjunjie',
  'fengjingyi','chenzhiqiang','chuxiaofeng','weianran'
)
AND app.code IN ('sso-center', 'ehr', 'forum', 'meeting', 'portal', 'service', 'wiki', 'finance');
