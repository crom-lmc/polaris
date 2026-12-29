-- 326-ai-p1-enable.sql
-- AI 助手 P1：启用 ticket/purchase 填单模板，扩展业务单据检索源至合同/资产/采购/服务工单
-- 幂等：模板仅 UPDATE enabled；检索源按 tpl_key 判重（WHERE NOT EXISTS），重复执行不产生重复数据。
-- 生产执行：106 MySQL polaris_ai 库；中文 SQL 必须 --default-character-set=utf8mb4。

USE `polaris_ai`;

CREATE TABLE IF NOT EXISTS `bak_326_ai_business_record_source` LIKE `ai_business_record_source`;
INSERT IGNORE INTO `bak_326_ai_business_record_source` SELECT * FROM `ai_business_record_source`;

-- 1. 启用已配置完整字段 Schema 的「服务工单」「采购申请」模板
UPDATE `ai_doc_template`
   SET `enabled` = 1, `updated_at` = NOW()
 WHERE `tpl_key` IN ('ticket', 'purchase') AND `deleted` = 0;

-- 2. 新增业务检索源；ID 基于当前表最大 ID 动态偏移，避免手写固定雪花 ID 撞车
SET @ai_p1_base_id = (SELECT COALESCE(MAX(`id`), 0) FROM `ai_business_record_source`);

INSERT INTO `ai_business_record_source`
(id, tpl_key, name, keywords, table_name, no_field, search_fields, display_fields,
 owner_field, owner_mode, org_field, acl_mode, detail_url, value_labels, limit_size, enabled)
SELECT @ai_p1_base_id + 1, 'contract', '合同台账',
       '合同,合同台账,采购合同,销售合同,合同编号,我的合同',
       'polaris_contract.contract_header', 'no', 'no,name,partner_code,owner,subject',
       'no:合同编号,name:合同名称,owner:负责人,partner_code:往来单位,status:状态,signed_date:签订日期',
       'owner', 'NAME', 'org_code', 'ORG',
       'https://polaris-contract.laimengchao.site/contract/{type|lower}?no={no}',
       '{"status":{"DRAFT":"草稿","PENDING":"待审批","ACTIVE":"已生效","EXECUTING":"执行中","COMPLETED":"已完成","PAYABLE":"可付款","TERMINATED":"已终止","CANCELLED":"已取消"}}',
       8, 1
WHERE NOT EXISTS (SELECT 1 FROM (SELECT `tpl_key` FROM `ai_business_record_source` WHERE `deleted` = 0) `t` WHERE `t`.`tpl_key` = 'contract');

INSERT INTO `ai_business_record_source`
(id, tpl_key, name, keywords, table_name, no_field, search_fields, display_fields,
 owner_field, owner_mode, org_field, acl_mode, detail_url, value_labels, limit_size, enabled)
SELECT @ai_p1_base_id + 2, 'asset', '资产报废单',
       '报废单,资产报废,报废处置,处置单,报废记录',
       'polaris_asset.ast_dispose', 'no', 'no,asset_name,card_no,reason',
       'no:报废单号,asset_name:资产名称,card_no:资产卡片号,amount:金额,status:状态,reason:原因',
       'applicant_id', 'ACCOUNT', 'org_code', 'ORG',
       'https://polaris-asset.laimengchao.site/disposes?no={no}',
       '{"status":{"DRAFT":"草稿","PENDING":"待审批","APPROVED":"已通过","REJECTED":"已驳回","COMPLETED":"已完成","CANCELLED":"已取消"}}',
       8, 1
WHERE NOT EXISTS (SELECT 1 FROM (SELECT `tpl_key` FROM `ai_business_record_source` WHERE `deleted` = 0) `t` WHERE `t`.`tpl_key` = 'asset');

INSERT INTO `ai_business_record_source`
(id, tpl_key, name, keywords, table_name, no_field, search_fields, display_fields,
 owner_field, owner_mode, org_field, acl_mode, detail_url, value_labels, limit_size, enabled)
SELECT @ai_p1_base_id + 3, 'purchase', '采购计划单',
       '采购计划,采购申请,申购单,采购单,采购计划单',
       'polaris_contract.contract_purchase_plan', 'no', 'no,title,applicant,dept,budget_subject',
       'no:计划编号,title:计划标题,applicant:申请人,dept:部门,need_date:需求日期,status:状态',
       'applicant', 'NAME', 'org_code', 'ORG',
       'https://polaris-contract.laimengchao.site/purchase-plan?no={no}',
       '{"status":{"DRAFT":"草稿","PENDING":"待审批","APPROVED":"已通过","REJECTED":"已驳回","COMPLETED":"已完成","CANCELLED":"已取消"}}',
       8, 1
WHERE NOT EXISTS (SELECT 1 FROM (SELECT `tpl_key` FROM `ai_business_record_source` WHERE `deleted` = 0) `t` WHERE `t`.`tpl_key` = 'purchase');

INSERT INTO `ai_business_record_source`
(id, tpl_key, name, keywords, table_name, no_field, search_fields, display_fields,
 owner_field, owner_mode, org_field, acl_mode, detail_url, value_labels, limit_size, enabled)
SELECT @ai_p1_base_id + 4, 'ticket', '服务工单',
       '服务工单,报修单,工单记录,我的工单,IT工单,工单,报修',
       'polaris_service.svc_ticket', 'no', 'no,title,item_name,description,applicant_name',
       'no:工单编号,title:标题,item_name:事项,applicant_name:申请人,handler_name:处理人,status:状态',
       'applicant_id', 'ACCOUNT', 'org_code', 'ORG',
       'https://polaris-service.laimengchao.site/tickets?ticket={no}',
       '{"status":{"DRAFT":"草稿","WAITING":"待分配","PROCESSING":"处理中","RESOLVED":"已解决","CLOSED":"已关闭","CANCELLED":"已取消"},"urgency":{"LOW":"低","NORMAL":"普通","HIGH":"高","URGENT":"紧急"}}',
       8, 1
WHERE NOT EXISTS (SELECT 1 FROM (SELECT `tpl_key` FROM `ai_business_record_source` WHERE `deleted` = 0) `t` WHERE `t`.`tpl_key` = 'ticket');

SELECT '326 ai p1 enable done' AS result;
