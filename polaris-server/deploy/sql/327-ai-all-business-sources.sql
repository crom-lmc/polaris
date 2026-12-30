-- 327-ai-all-business-sources.sql
-- AI 助手全业务接入：扩展检索源配置（员工 ID 归属 + 时间范围过滤），按业务域批量登记核心业务表。
-- 权限口径：SELF 仅本人（SQL 层按登录账号/员工 ID 硬过滤），ORG 本人或组织可见范围，PUBLIC 公开主数据；
--           orgRoots 为空时 fail-closed，不返回任何数据；命中具体单号但越权统一返回「您没有权限访问该单据！」。
-- 幂等：ALTER 列先查 information_schema；配置按 tpl_key 唯一键 INSERT IGNORE，重跑不覆盖手工调整。
-- 生产执行：106 MySQL polaris_ai 库；中文 SQL 必须 --default-character-set=utf8mb4。

USE `polaris_ai`;

CREATE TABLE IF NOT EXISTS `bak_327_ai_business_record_source` LIKE `ai_business_record_source`;
INSERT IGNORE INTO `bak_327_ai_business_record_source` SELECT * FROM `ai_business_record_source`;

SET @has_date_field = (SELECT COUNT(*) FROM information_schema.COLUMNS
                       WHERE TABLE_SCHEMA = 'polaris_ai' AND TABLE_NAME = 'ai_business_record_source'
                         AND COLUMN_NAME = 'date_field');
SET @ddl = IF(@has_date_field = 0,
    'ALTER TABLE `ai_business_record_source` ADD COLUMN `date_field` VARCHAR(64) NOT NULL DEFAULT "" COMMENT "日期/月份列" AFTER `value_labels`',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_date_scope = (SELECT COUNT(*) FROM information_schema.COLUMNS
                       WHERE TABLE_SCHEMA = 'polaris_ai' AND TABLE_NAME = 'ai_business_record_source'
                         AND COLUMN_NAME = 'date_scope');
SET @ddl = IF(@has_date_scope = 0,
    'ALTER TABLE `ai_business_record_source` ADD COLUMN `date_scope` VARCHAR(32) NOT NULL DEFAULT "" COMMENT "MONTH / RANGE" AFTER `date_field`',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @base_id = (SELECT COALESCE(MAX(`id`), 0) FROM `ai_business_record_source`);

INSERT IGNORE INTO `ai_business_record_source`
(id, tpl_key, name, keywords, table_name, no_field, search_fields, display_fields,
 owner_field, owner_mode, org_field, acl_mode, detail_url, value_labels,
 date_field, date_scope, limit_size, enabled)
VALUES
-- ========== EHR 人力资源（个人数据严格 SELF） ==========
(@base_id + 1, 'attendance_month', '月度考勤汇总',
 '考勤,考勤记录,我的考勤,本月考勤,月度考勤,出勤记录,考勤汇总,出勤天数,考勤统计,迟到统计,缺勤统计',
 'ehr.ehr_attendance_month', 'month', 'month',
 'month:月份,should_days:应出勤天数,actual_days:实出勤天数,leave_days:请假天数,overtime_hours:加班小时,late_minutes:迟到分钟,absent_days:缺勤天数,work_hours:工作小时,confirmed:已确认',
 'employee_id', 'EMPLOYEE_ID', 'org_code', 'SELF',
 'https://polaris-ehr.laimengchao.site/attendance?month={month}',
 '{"confirmed":{"0":"否","1":"是"}}', 'month', 'MONTH', 8, 1),

(@base_id + 2, 'attendance_daily', '考勤日结果',
 '考勤日结果,每日考勤,出勤明细,日考勤,迟到记录,早退记录,缺勤明细',
 'ehr.ehr_attendance_daily', 'work_date', 'work_date,status,leave_type',
 'work_date:日期,shift_start:班次开始,shift_end:班次结束,first_in:首次打卡,last_out:末次打卡,late_minutes:迟到分钟,early_minutes:早退分钟,work_minutes:工作分钟,day_type:日类型,status:状态',
 'employee_id', 'EMPLOYEE_ID', 'org_code', 'SELF',
 'https://polaris-ehr.laimengchao.site/attendance?date={work_date}',
 '{"status":{"NORMAL":"正常","LATE":"迟到","EARLY":"早退","ABSENT":"缺勤","LEAVE":"请假","REST":"休息"}}',
 'work_date', 'RANGE', 8, 1),

(@base_id + 3, 'attendance_punch', '打卡流水',
 '打卡流水,打卡明细,上下班打卡,门禁打卡,打卡时间',
 'ehr.ehr_attendance_punch', 'punch_time', 'punch_type,source,location',
 'punch_time:打卡时间,punch_type:上下班,source:来源,device_no:设备号,location:地点',
 'employee_id', 'EMPLOYEE_ID', '', 'SELF',
 'https://polaris-ehr.laimengchao.site/attendance',
 '{"punch_type":{"IN":"上班","OUT":"下班"}}', 'punch_time', 'RANGE', 8, 1),

(@base_id + 4, 'leave_quota', '假期额度',
 '假期额度,年假额度,剩余年假,我的额度,调休额度,假额度',
 'ehr.ehr_leave_quota', 'leave_type', 'leave_type',
 'year:年度,leave_type:假期类型,total_days:总额度,used_days:已用,frozen_days:冻结,carryover_in:结转计入,carryover_used:结转已用',
 'employee_id', 'EMPLOYEE_ID', 'org_code', 'SELF',
 'https://polaris-ehr.laimengchao.site/leaves',
 '{"leave_type":{"ANNUAL":"年假","SICK":"病假","PERSONAL":"事假","COMPENSATORY":"调休"}}', '', '', 8, 1),

(@base_id + 5, 'emp_contract', '员工劳动合同',
 '劳动合同,我的合同,员工合同,合同到期',
 'ehr.ehr_emp_contract', 'contract_no', 'contract_no,contract_type',
 'contract_no:合同编号,contract_type:合同类型,start_date:开始日期,end_date:结束日期,sign_date:签订日期,status:状态',
 'employee_id', 'EMPLOYEE_ID', 'org_code', 'SELF',
 'https://polaris-ehr.laimengchao.site/my-contract',
 '', '', '', 8, 1),

(@base_id + 6, 'emp_change', '人员信息变更单',
 '人员信息变更单,信息变更单,我的信息变更',
 'ehr.ehr_emp_change', 'emp_no', 'emp_no,employee_name,applicant_name',
 'emp_no:工号,employee_name:姓名,applicant_name:申请人,status:状态,add_count:新增项,mod_count:修改项,del_count:删除项,created_at:提交时间',
 'applicant_account_id', 'ACCOUNT', '', 'SELF',
 'https://polaris-ehr.laimengchao.site/emp-change?id={id}',
 '', '', '', 8, 1),

(@base_id + 7, 'resign_apply', '离职申请单',
 '离职申请单,离职单,离职记录,我的离职',
 'ehr.ehr_resign_apply', 'apply_no', 'apply_no,employee_name,reason',
 'apply_no:申请单号,employee_name:姓名,resign_date:离职日期,reason:原因,status:状态',
 'applicant_account_id', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-ehr.laimengchao.site/resign?id={id}',
 '', '', '', 8, 1),

(@base_id + 8, 'employee', '员工档案',
 '员工档案,员工信息,通讯录,同事信息,入职日期,新员工',
 'ehr.ehr_employee', 'emp_no', 'emp_no,name,position',
 'emp_no:工号,name:姓名,org_code:组织编码,position:职位,hire_date:入职日期,status:状态',
 'account_id', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-ehr.laimengchao.site/employees?id={id}',
 '', '', '', 8, 1),

-- ========== 合同中心 ==========
(@base_id + 9, 'payment_plan', '合同付款计划',
 '付款计划,付款节点,合同付款,应付款计划',
 'polaris_contract.contract_payment_plan', 'no', 'no,contract_no,summary',
 'no:计划编号,contract_no:合同编号,direction:收付方向,stage:节点,due_date:到期日,amount:金额,settled_amount:已结算,status:状态',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-contract.laimengchao.site/contracts?no={contract_no}',
 '{"status":{"PENDING":"待付款","PAID":"已付款","PARTIAL":"部分付款","CANCELLED":"已取消"}}', '', '', 8, 1),

(@base_id + 10, 'acceptance', '到货验收单',
 '到货验收单,验收单,验收记录,到货验收',
 'polaris_contract.contract_acceptance', 'no', 'no,contract_no,material_code',
 'no:验收单号,contract_no:合同编号,material_code:物料编码,qty:数量,date:验收日期,result:验收结果,status:状态',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-contract.laimengchao.site/acceptances?no={no}',
 '', '', '', 8, 1),

(@base_id + 11, 'contract_sign', '到货签收单',
 '到货签收单,签收单,签收记录',
 'polaris_contract.contract_sign', 'no', 'no,contract_no,material_code',
 'no:签收单号,contract_no:合同编号,material_code:物料编码,qty:数量,date:签收日期,signer:签收人,status:状态',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-contract.laimengchao.site/signs?no={no}',
 '', '', '', 8, 1),

(@base_id + 12, 'project', '业务项目档案',
 '项目档案,业务项目,项目台账,项目列表',
 'polaris_contract.contract_project', 'code', 'code,name,owner',
 'code:项目编码,name:项目名称,type:项目类型,owner:负责人,budget_amount:预算金额,start_date:开始日期,end_date:结束日期,status:状态',
 'owner', 'NAME', 'org_code', 'ORG',
 'https://polaris-contract.laimengchao.site/projects?code={code}',
 '', '', '', 8, 1),

(@base_id + 13, 'partner', '往来单位',
 '往来单位,供应商,客户档案,供应商档案,合作单位',
 'polaris_contract.contract_partner', 'code', 'code,name,contact',
 'code:单位编码,name:单位名称,type:单位类型,role:角色,rating:评级,status:状态',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-contract.laimengchao.site/partners?code={code}',
 '{"status":{"COOPERATING":"合作中","BLACKLISTED":"已拉黑","DISABLED":"停用"}}', '', '', 8, 1),

(@base_id + 14, 'material', '物料主数据',
 '物料,物料编码,物料清单,物料档案',
 'polaris_contract.contract_material', 'code', 'code,name,spec',
 'code:物料编码,name:物料名称,spec:规格,unit:单位,reference_price:参考价',
 '', 'ACCOUNT', '', 'PUBLIC',
 'https://polaris-contract.laimengchao.site/materials?code={code}',
 '', '', '', 8, 1),

-- ========== 财务中心 ==========
(@base_id + 15, 'ar_ap', '应收应付单',
 '应收应付,应收单,应付单,往来账款',
 'polaris_finance.fin_ar_ap', 'no', 'no,party,summary,contract_no',
 'no:单据编号,party:往来单位,type:类型,amount:金额,written_off_amount:已核销,status:状态,date:日期,due_date:到期日',
 'creator', 'NAME', 'org_code', 'ORG',
 'https://polaris-finance.laimengchao.site/ar-ap?no={no}',
 '{"type":{"AR":"应收","AP":"应付"}}', '', '', 8, 1),

(@base_id + 16, 'fin_payment', '付款单',
 '付款单,付款记录,支付单',
 'polaris_finance.fin_payment', 'no', 'no,party,summary,contract_no',
 'no:付款单号,party:收款方,stage:付款节点,amount:金额,status:状态,date:付款日期',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-finance.laimengchao.site/payments?no={no}',
 '', '', '', 8, 1),

(@base_id + 17, 'fin_voucher', '会计凭证',
 '会计凭证,凭证号,记账凭证',
 'polaris_finance.fin_voucher', 'no', 'no,summary,source_no',
 'no:凭证号,voucher_type:凭证类型,summary:摘要,subject:科目,amount:金额,status:状态,date:日期',
 'creator', 'NAME', 'org_code', 'ORG',
 'https://polaris-finance.laimengchao.site/vouchers?no={no}',
 '', '', '', 8, 1),

(@base_id + 18, 'fin_budget', '预算额度',
 '预算额度,年度预算,部门预算',
 'polaris_finance.fin_budget', 'dept', 'dept',
 'dept:部门,year:年度,amount:预算额度,contract_committed:合同占用,contract_paid:已支付,contract_in_flight:在途占用',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-finance.laimengchao.site/budgets',
 '', '', '', 8, 1),

-- ========== 资产中心 ==========
(@base_id + 19, 'asset_card', '固定资产卡片',
 '资产卡片,固定资产,资产台账,资产编号',
 'polaris_asset.ast_asset_card', 'asset_no', 'asset_no,name,custodian,contract_no',
 'asset_no:资产编号,name:资产名称,category:类别,spec:规格,original_value:原值,dept_name:使用部门,custodian:保管人,status:状态',
 'custodian', 'NAME', 'org_code', 'ORG',
 'https://polaris-asset.laimengchao.site/cards?no={asset_no}',
 '{"status":{"IDLE":"闲置","IN_USE":"在用","REPAIR":"维修中","DISPOSED":"已处置"}}', '', '', 8, 1),

(@base_id + 20, 'ast_inbound', '资产入库单',
 '资产入库单,资产入库',
 'polaris_asset.ast_inbound', 'no', 'no,item_name,supplier_name,contract_no',
 'no:入库单号,item_name:物品名称,spec:规格,qty:数量,amount:金额,supplier_name:供应商,status:状态',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-asset.laimengchao.site/inbounds?no={no}',
 '', '', '', 8, 1),

(@base_id + 21, 'ast_use', '资产领用归还单',
 '资产领用,领用单,归还单,资产归还',
 'polaris_asset.ast_use', 'no', 'no,asset_name,applicant_name,purpose',
 'no:单据编号,asset_name:资产名称,applicant_name:申请人,dept_name:部门,use_date:领用日期,expect_return_date:预计归还,status:状态',
 'applicant_name', 'NAME', 'org_code', 'ORG',
 'https://polaris-asset.laimengchao.site/uses?no={no}',
 '', '', '', 8, 1),

(@base_id + 22, 'ast_transfer', '资产调拨单',
 '资产调拨,调拨单',
 'polaris_asset.ast_transfer', 'no', 'no,asset_name,card_no,custodian',
 'no:调拨单号,asset_name:资产名称,card_no:卡片号,from_dept:调出部门,to_dept:调入部门,transfer_date:调拨日期,status:状态',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-asset.laimengchao.site/transfers?no={no}',
 '', '', '', 8, 1),

(@base_id + 23, 'ast_consumable', '低值易耗品库存',
 '低值易耗品,耗材库存,易耗品库存',
 'polaris_asset.ast_consumable', 'name', 'name,category,spec',
 'name:物品名称,category:类别,spec:规格,unit:单位,stock:库存,threshold:预警阈值',
 '', 'ACCOUNT', 'org_code', 'ORG',
 'https://polaris-asset.laimengchao.site/consumables',
 '', '', '', 8, 1),

-- ========== 服务台 / 会议室 ==========
(@base_id + 24, 'svc_faq', '服务台常见问题',
 '常见问题,FAQ,服务台常见问题',
 'polaris_service.svc_faq', 'question', 'question,answer,item_code',
 'question:问题,answer:解答,item_code:事项编码,help_count:有帮助次数',
 '', 'ACCOUNT', '', 'PUBLIC',
 'https://polaris-service.laimengchao.site/faq',
 '', '', '', 8, 1),

(@base_id + 25, 'svc_satisfaction', '服务满意度评价',
 '满意度评价,工单评价,服务评价',
 'polaris_service.svc_satisfaction', 'ticket_id', 'comment,tags,rater_name',
 'ticket_id:工单ID,score:评分,comment:评价,tags:标签,rater_name:评价人,created_at:评价时间',
 'rater_name', 'NAME', 'org_code', 'ORG',
 'https://polaris-service.laimengchao.site/tickets',
 '', '', '', 8, 1),

(@base_id + 26, 'meeting_room', '会议室台账',
 '会议室台账,会议室列表,可用会议室,会议室容量',
 'polaris_meetingroom.meeting_room', 'name', 'name,room_no',
 'name:会议室名称,room_no:房间号,room_type:类型,max_capacity:最大容量,comfort_capacity:舒适容量,layout:布局,status:状态',
 '', 'ACCOUNT', '', 'PUBLIC',
 'https://poraris-meeting.laimengchao.site/rooms',
 '', '', '', 8, 1),

(@base_id + 27, 'meeting_building', '办公大楼主数据',
 '办公楼,大楼信息,楼栋信息',
 'polaris_meetingroom.meeting_building', 'name', 'name,address',
 'name:大楼名称,city:城市,address:地址,status:状态',
 '', 'ACCOUNT', '', 'PUBLIC',
 'https://poraris-meeting.laimengchao.site/rooms',
 '', '', '', 8, 1),

-- ========== 审批中心 / 站内消息（仅本人） ==========
(@base_id + 28, 'appr_instance', '审批实例',
 '审批单,我的审批,审批实例,审批流程,在途审批,审批编号',
 'settings.appr_instance', 'appr_no', 'appr_no,biz_no,title',
 'appr_no:审批编号,title:标题,biz_no:业务单号,biz_name:业务类型,status:状态,current_step:当前步骤,total_step:总步骤,created_at:发起时间',
 'applicant_id', 'ACCOUNT', '', 'SELF',
 'https://polaris-sso.laimengchao.site/approvals?detail={id}',
 '', '', '', 8, 1),

(@base_id + 29, 'notice_message', '站内消息',
 '站内消息,我的消息,待办消息,通知消息',
 'settings.notice_message', 'biz_no', 'title,content,biz_no',
 'title:标题,content:内容,biz_no:业务单号,applicant_name:发起人,kind:类型,read_at:阅读时间,created_at:时间',
 'account_id', 'ACCOUNT', '', 'SELF',
 'https://polaris-sso.laimengchao.site/messages?detail={id}',
 '', '', '', 8, 1);

SELECT '327 ai all business sources done' AS result;
