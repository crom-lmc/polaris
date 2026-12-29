-- 323: 会议室预定模板补齐口语化关键词，覆盖「预约会议 / 会议时长 / 安排会议」等表达
-- 仅改配置，不新增业务适配代码；幂等可重复执行

UPDATE `polaris_ai`.`ai_doc_template`
   SET `keywords` = '会议室,预定,订会议室,会务,会议室预定,预约,预约会议室,会议室预约,预定会议,订会议,安排会议,开会,会议时长,会议安排',
       `updated_at` = NOW()
 WHERE `tpl_key` = 'meeting' AND `deleted` = 0;
