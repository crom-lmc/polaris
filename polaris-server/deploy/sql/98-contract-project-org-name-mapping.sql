-- 98 合同项目：成本中心 / 关联组织项目组 审批详情显示组织名称（落库仍编码）
-- 背景：项目详情与审批详情把 cost_center_code/team_code 的编码（如 XC0001）直接展示，
--       用户希望看到组织名称。审批链路按「配置选中文、落库存编码、详情显中文」的值域方案，
--       给业务点补 valueSource（ENTITY → ehr.ehr_org_node，code→name），
--       服务端 ApprovalContextServiceImpl.decorateDisplayValues 会把编码翻译进 labels，
--       4 个 ApprovalDetailDrawer.display() 优先取 labels，取不到自动回退编码。
-- 幂等：WHERE 用改写前的 form_schema 精确匹配，复跑时旧值已不存在，影响 0 行。
-- 无需重启 settings：form_schema 每次 context 请求实时读取。

UPDATE `settings`.`cfg_biz_scene`
SET `form_schema` = '[{"code":"code","name":"项目编码","dataType":"STRING","remark":""},{"code":"name","name":"项目名称","dataType":"STRING","remark":""},{"code":"type","name":"项目类型","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.project_type"}},{"code":"status","name":"项目状态","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.project_status"}},{"code":"owner","name":"负责人","dataType":"STRING","remark":""},{"code":"start_date","name":"开始日期","dataType":"DATE","remark":""},{"code":"end_date","name":"结束日期","dataType":"DATE","remark":""},{"code":"remark","name":"备注","dataType":"STRING","remark":""},{"code":"cost_center_code","name":"成本中心","dataType":"STRING","remark":"","valueSource":{"kind":"ENTITY","entity":{"appCode":"ehr","table":"ehr_org_node","valueField":"code","labelField":"name","keywordField":"name"}}},{"code":"team_code","name":"项目组","dataType":"STRING","remark":"","valueSource":{"kind":"ENTITY","entity":{"appCode":"ehr","table":"ehr_org_node","valueField":"code","labelField":"name","keywordField":"name"}}},{"code":"org_code","name":"归属组织","dataType":"STRING","remark":""},{"code":"budget_amount","name":"项目预算","dataType":"NUMBER","remark":""}]',
`updated_at` = NOW()
WHERE `id` = 2127045551342551046
  AND `deleted` = 0
  AND `form_schema` = '[{"code":"code","name":"项目编码","dataType":"STRING","remark":""},{"code":"name","name":"项目名称","dataType":"STRING","remark":""},{"code":"type","name":"项目类型","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.project_type"}},{"code":"status","name":"项目状态","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.project_status"}},{"code":"owner","name":"负责人","dataType":"STRING","remark":""},{"code":"start_date","name":"开始日期","dataType":"DATE","remark":""},{"code":"end_date","name":"结束日期","dataType":"DATE","remark":""},{"code":"remark","name":"备注","dataType":"STRING","remark":""},{"code":"cost_center_code","name":"成本中心","dataType":"STRING","remark":""},{"code":"team_code","name":"项目组","dataType":"STRING","remark":""},{"code":"org_code","name":"归属组织","dataType":"STRING","remark":""},{"code":"budget_amount","name":"项目预算","dataType":"NUMBER","remark":""}]';
