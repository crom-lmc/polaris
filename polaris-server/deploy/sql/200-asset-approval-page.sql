-- 200 资产审批详情版式：领用 / 报废审批详情与业务「详情」抽屉同口径（2026-12-05）
-- 背景：asset.use.approve / asset.dispose.approve 两个模板没有 cfg_approval_page，
--       审批详情走默认版式，把 TABLE 真绑定铺平的 ast_use_* / ast_dispose_* 原始列全铺出来，
--       与领用单详情 / 报废单详情展示字段不一致，且展示内容不可配置。
-- 口径：按合同域做法为模板写 APPROVAL / SECTIONS 页面配置，字段 key 取表单快照 code，
--       值与详情抽屉同源（快照 + 系统字段），未来改展示字段只改配置（审批配置器）不动代码。
-- 幂等：执行前备份 cfg_approval_page；NOT EXISTS 防止重复插入；已配置的行不覆盖。

CREATE TABLE IF NOT EXISTS settings.cfg_approval_page_bak_20261205 AS
SELECT * FROM settings.cfg_approval_page;

SET @use_tpl = (SELECT id FROM settings.cfg_approval_template WHERE code = 'asset_use_default' AND deleted = 0);
SET @dispose_tpl = (SELECT id FROM settings.cfg_approval_template WHERE code = 'asset_dispose_default' AND deleted = 0);
SET @page_base = (SELECT MAX(id) FROM settings.cfg_approval_page);

-- 领用审批详情：字段与「领用单详情」抽屉一致（领用单号/类型/资产卡片/资产名称/申请人/组织部门/领用日期/预计归还/用途）
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + 1, @use_tpl, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"use","title":"领用单信息","columns":2,"emphasis":true,"fields":[{"key":"no","label":"领用单号","source":"FORM","format":"text"},{"key":"kind","label":"类型","source":"FORM","format":"text"},{"key":"assetNo","label":"资产卡片","source":"FORM","format":"text"},{"key":"assetName","label":"资产名称","source":"FORM","format":"text"},{"key":"applicant","label":"申请人","source":"FORM","format":"text"},{"key":"dept","label":"组织/部门","source":"FORM","format":"text"},{"key":"useDate","label":"领用日期","source":"FORM","format":"date"},{"key":"expectReturnDate","label":"预计归还","source":"FORM","format":"date"},{"key":"purpose","label":"用途","source":"FORM","format":"text"},{"key":"remark","label":"备注","source":"FORM","format":"text"},{"key":"bizNo","label":"业务单号","source":"SYSTEM","format":"text"},{"key":"submitTime","label":"提交时间","source":"SYSTEM","format":"text"}]}],"actions":[]}',
       '', 1, 0, NOW(), NOW()
WHERE @use_tpl IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = @use_tpl AND p.view = 'APPROVAL' AND p.deleted = 0
  );

-- 报废审批详情：字段与「报废单详情」一致（报废单号/资产/规格/原值/累计折旧/净值/处置方式/原因/申请日期/成本中心）
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + 2, @dispose_tpl, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"dispose","title":"报废单信息","columns":2,"emphasis":true,"fields":[{"key":"no","label":"报废单号","source":"FORM","format":"text"},{"key":"assetNo","label":"资产编号","source":"FORM","format":"text"},{"key":"assetName","label":"资产名称","source":"FORM","format":"text"},{"key":"spec","label":"规格型号","source":"FORM","format":"text"},{"key":"originalValue","label":"原值","source":"FORM","format":"money"},{"key":"netValue","label":"净值","source":"FORM","format":"money"},{"key":"method","label":"处置方式","source":"FORM","format":"text"},{"key":"reason","label":"报废原因","source":"FORM","format":"text"},{"key":"applyDate","label":"申请日期","source":"FORM","format":"date"},{"key":"dept","label":"归属部门","source":"FORM","format":"text"},{"key":"bizNo","label":"业务单号","source":"SYSTEM","format":"text"}]}],"actions":[]}',
       '', 1, 0, NOW(), NOW()
WHERE @dispose_tpl IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = @dispose_tpl AND p.view = 'APPROVAL' AND p.deleted = 0
  );

-- 校验：
-- SELECT t.code, p.view, p.render_mode, CHAR_LENGTH(p.config) FROM settings.cfg_approval_page p
-- JOIN settings.cfg_approval_template t ON t.id = p.template_id WHERE t.biz_type LIKE 'asset.%' AND p.deleted = 0;
