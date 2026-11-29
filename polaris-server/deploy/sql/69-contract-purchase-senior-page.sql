-- 采购合同「超金额档位」审批场景的页面配置与默认场景保持一致
-- 幂等：仅当 senior 模板尚无有效 APPROVAL 页面配置时插入
INSERT INTO settings.cfg_approval_page
  (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT
  (SELECT MAX(id) + 1 FROM settings.cfg_approval_page),
  st.id, p.view, p.render_mode, p.config, p.route_path, p.version, 0, NOW(), NOW()
FROM settings.cfg_approval_page p
JOIN settings.cfg_approval_template st
  ON st.code = 'contract_purchase_senior' AND st.deleted = 0
WHERE p.template_id = (
    SELECT id FROM settings.cfg_approval_template
    WHERE code = 'contract_purchase_default' AND deleted = 0
  )
  AND p.view = 'APPROVAL' AND p.deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM settings.cfg_approval_page x
    WHERE x.template_id = st.id AND x.view = 'APPROVAL' AND x.deleted = 0
  );
