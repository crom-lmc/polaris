-- 324: AI 助手接入业务系统单据检索（纯配置：表名/字段/数据权限/详情链接均可配置，不写单据兼容代码）
CREATE TABLE IF NOT EXISTS polaris_ai.ai_business_record_source (
  id BIGINT NOT NULL PRIMARY KEY COMMENT '雪花ID',
  tpl_key VARCHAR(32) NOT NULL COMMENT '关联 ai_doc_template.tpl_key',
  name VARCHAR(64) NOT NULL COMMENT '单据名称',
  keywords VARCHAR(512) NOT NULL DEFAULT '' COMMENT '检索触发词，逗号分隔',
  table_name VARCHAR(128) NOT NULL COMMENT '业务库.表名（只读）',
  no_field VARCHAR(64) NOT NULL DEFAULT '' COMMENT '单号列',
  search_fields VARCHAR(256) NOT NULL DEFAULT '' COMMENT '参与关键词模糊检索的列，逗号分隔',
  display_fields VARCHAR(512) NOT NULL DEFAULT '' COMMENT '展示列，格式 field:标签,field2:标签2',
  owner_field VARCHAR(64) NOT NULL DEFAULT '' COMMENT '归属人列',
  owner_mode VARCHAR(16) NOT NULL DEFAULT 'ACCOUNT' COMMENT 'ACCOUNT / NAME / BOTH',
  org_field VARCHAR(64) NOT NULL DEFAULT '' COMMENT '组织编码列',
  acl_mode VARCHAR(16) NOT NULL DEFAULT 'SELF' COMMENT 'SELF 仅本人 / ORG 本人或组织可见范围 / PUBLIC 公开',
  detail_url VARCHAR(512) NOT NULL DEFAULT '' COMMENT '原系统详情地址模板，支持 {字段名} 占位',
  value_labels TEXT COMMENT '枚举值翻译配置，JSON：{"列名":{"值":"展示名"}}',
  limit_size INT NOT NULL DEFAULT 8 COMMENT '单次最多返回条数',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_ai_biz_rec_tpl (tpl_key, deleted),
  KEY idx_ai_biz_rec_enabled (enabled, deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 业务单据检索源配置';

-- 备份现有配置后幂等写入 6 类启用单据
CREATE TABLE IF NOT EXISTS polaris_ai.bak_324_ai_business_record_source LIKE polaris_ai.ai_business_record_source;
INSERT IGNORE INTO polaris_ai.bak_324_ai_business_record_source SELECT * FROM polaris_ai.ai_business_record_source;

DELETE FROM polaris_ai.ai_business_record_source WHERE tpl_key IN ('leave','overtime','patch','regularize','expense','meeting');
INSERT INTO polaris_ai.ai_business_record_source
(id, tpl_key, name, keywords, table_name, no_field, search_fields, display_fields,
 owner_field, owner_mode, org_field, acl_mode, detail_url, value_labels, limit_size, enabled)
VALUES
(3240000000000000001,'leave','请假单','请假单,请假记录,休假单,年假单,病假单,我的请假,请假申请单',
 'ehr.ehr_leave','leave_no','leave_no,applicant_name,reason,leave_type',
 'leave_no:请假单号,applicant_name:申请人,leave_type:请假类型,start_date:开始日期,end_date:结束日期,days:天数,status:状态',
 'account_id','ACCOUNT','org_code','ORG',
 'https://polaris-ehr.laimengchao.site/leaves?id={id}',
 '{"status":{"0":"待审批","1":"已通过","2":"已驳回","3":"已撤销"},"leave_type":{"ANNUAL":"年假","SICK":"病假","PERSONAL":"事假","MARRIAGE":"婚假","MATERNITY":"产假","OTHER":"其他"}}',8,1),

(3240000000000000002,'overtime','加班单','加班单,加班记录,我的加班,加班申请单',
 'ehr.ehr_overtime','overtime_no','overtime_no,reason,type',
 'overtime_no:加班单号,work_date:加班日期,hours:小时,type:类型,reason:事由,status:状态',
 'account_id','ACCOUNT','','SELF',
 'https://polaris-ehr.laimengchao.site/attendance?tab=overtime&id={id}',
 '{"status":{"0":"待审批","1":"已通过","2":"已驳回","3":"已撤销"},"type":{"NORMAL":"工作日","HOLIDAY":"节假日","RESTDAY":"休息日"}}',8,1),

(3240000000000000003,'patch','补卡单','补卡单,补卡记录,我的补卡,补卡申请单',
 'ehr.ehr_attendance_correction','correction_no','correction_no,reason,type',
 'correction_no:补卡单号,work_date:考勤日期,punch_type:上下班,punch_time:补卡时间,reason:事由,status:状态',
 'applicant_account_id','ACCOUNT','','SELF',
 'https://polaris-ehr.laimengchao.site/attendance?tab=corrections&id={id}',
 '{"status":{"0":"待审批","1":"已通过","2":"已驳回","3":"已撤销"},"type":{"MISSING_PUNCH":"补卡","OVERTIME_PUNCH":"加班补卡"},"punch_type":{"IN":"上班","OUT":"下班"}}',8,1),

(3240000000000000004,'regularize','转正申请单','转正单,转正申请单,转正记录,我的转正',
 'ehr.ehr_regularize_apply','apply_no','apply_no,employee_name,reason',
 'apply_no:申请单号,employee_name:姓名,regularize_date:转正日期,position:职位,status:状态',
 'applicant_account_id','ACCOUNT','org_code','ORG',
 'https://polaris-ehr.laimengchao.site/my-regularize?id={id}',
 '{"status":{"9":"草稿","0":"审批中","1":"已通过","2":"已驳回","3":"已撤销"}}',8,1),

(3240000000000000005,'expense','费用报销单','报销单,报销记录,费用单,我的报销,报销申请单',
 'polaris_finance.fin_expense','no','no,reason,expense_reason,expense_type,applicant',
 'no:报销单号,applicant:申请人,expense_type:报销类型,amount:金额,reason:事由,status:状态,date:日期',
 'applicant','NAME','org_code','ORG',
 'https://polaris-finance.laimengchao.site/expense?no={no}',
 '{"status":{"DRAFT":"草稿","PENDING":"待审批","APPROVED":"已通过","REJECTED":"已驳回","POSTED":"已入账","PAID":"已支付"}}',8,1),

(3240000000000000006,'meeting','会议室预定单','会议室预定单,会议预定单,会议记录,我的会议,预定记录',
 'polaris_meetingroom.meeting_booking','booking_no','booking_no,title,remark',
 'booking_no:预定单号,title:会议主题,start_time:开始时间,end_time:结束时间,attendee_count:参会人数,status:状态',
 'creator_id','ACCOUNT','org_code','ORG',
 'https://poraris-meeting.laimengchao.site/my-bookings?detail={id}',
 '{"status":{"PENDING":"待使用","CHECKED_IN":"已签到","COMPLETED":"已完成","CANCELLED":"已取消","RELEASED":"已释放"}}',8,1);
