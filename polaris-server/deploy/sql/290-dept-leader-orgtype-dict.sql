-- 290: 部门负责人审批单「组织类型」显示编码(PROJECT)修复
-- 问题：ehr.dept_leader 场景 orgType 是 DICT 字段但未配 valueSource，
--       审批页面配置用 format:text 展示了 orgType 原始编码(如 PROJECT)，审批单显示英文编码。
-- 修复：新增 ehr.org_type 字典 + 给 formSchema 的 orgType 补 valueSource，
--       ApprovalContextServiceImpl.decorateDisplayValues 会自动把编码翻译成中文。
-- 幂等：先清后插；formSchema 用 REPLACE 精确替换，重复执行不叠加。
-- 执行：106 settings 库，必须带 --default-character-set=utf8mb4

SET NAMES utf8mb4;
USE settings;

-- 备份原 formSchema（留痕）
DROP TABLE IF EXISTS bak_290_biz_scene;
CREATE TABLE bak_290_biz_scene AS SELECT * FROM cfg_biz_scene WHERE biz_type='ehr.dept_leader';

-- 1) 新增「组织类型」字典
INSERT IGNORE INTO cfg_dict_type (code, name, app_code, remark, built_in, status, deleted, created_at, updated_at)
VALUES ('ehr.org_type', '组织类型', 'ehr', '组织架构节点类型：集团/公司/部门/项目', 0, 1, 0, NOW(), NOW());

DELETE FROM cfg_dict_item WHERE type_code='ehr.org_type';
INSERT INTO cfg_dict_item (id, type_code, value, label, sort, status, built_in, deleted, created_at, updated_at) VALUES
  (9223000000000000001,'ehr.org_type','GROUP','集团',1,1,0,0,NOW(),NOW()),
  (9223000000000000002,'ehr.org_type','COMPANY','公司',2,1,0,0,NOW(),NOW()),
  (9223000000000000003,'ehr.org_type','DEPARTMENT','部门',3,1,0,0,NOW(),NOW()),
  (9223000000000000004,'ehr.org_type','PROJECT','项目',4,1,0,0,NOW(),NOW());

-- 2) 给 ehr.dept_leader 的 orgType 补 valueSource（幂等：先还原再替换）
UPDATE cfg_biz_scene
SET form_schema = REPLACE(form_schema,
  '{"code": "orgType", "name": "组织类型", "dataType": "DICT"}',
  '{"code": "orgType", "name": "组织类型", "dataType": "DICT", "valueSource": {"kind": "DICT", "dictType": "ehr.org_type"}}')
WHERE biz_type='ehr.dept_leader';

-- 3) 校验
SELECT '组织类型字典项' AS item, value, label FROM cfg_dict_item WHERE type_code='ehr.org_type' ORDER BY sort;
SELECT 'orgType valueSource' AS item,
       form_schema LIKE '%"code": "orgType"%valueSource%' AS ok,
       JSON_VALID(form_schema) AS json_valid
FROM cfg_biz_scene WHERE biz_type='ehr.dept_leader';
