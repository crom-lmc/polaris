-- 288 发薪结果消息去掉「详情：链接」
-- 截图反馈：消息只是提示，不要在正文里带「详情：https://...」链接。
-- 内容由 settings.cfg_notice_rule.content_tpl 渲染（优先于调用方 content），故改模板即可，无需发版。
-- 存量已发出的消息正文里的链接一并清除，保证列表/详情里不再出现。
-- 幂等；执行库 settings。MySQL 5.7 兼容（不使用 REGEXP_REPLACE）。
SET NAMES utf8mb4;
USE settings;

-- 改前快照（留痕）
CREATE TABLE IF NOT EXISTS bak_288_notice_rule AS
SELECT * FROM cfg_notice_rule WHERE 1=0;
INSERT INTO bak_288_notice_rule
SELECT * FROM cfg_notice_rule WHERE code IN ('ehr.payroll.paid','ehr.payroll.paid.all');

-- 1) 规则模板去掉「详情：{link}」
UPDATE cfg_notice_rule
SET content_tpl = REPLACE(content_tpl, '详情：{link}', ''),
    updated_at = NOW()
WHERE code IN ('ehr.payroll.paid','ehr.payroll.paid.all')
  AND content_tpl LIKE '%详情：{link}%';

-- 2) 存量消息正文：截掉结尾「详情：https://...」（中文冒号，链接到行尾）
-- LOCATE 命中时取「详情：」之前的正文；MySQL 5.7 兼容。
UPDATE notice_message
SET content = LEFT(content, LOCATE('详情：https://', content) - 1),
    updated_at = NOW()
WHERE rule_code IN ('ehr.payroll.paid','ehr.payroll.paid.all')
  AND LOCATE('详情：https://', content) > 0;

-- 校验
SELECT code, content_tpl FROM cfg_notice_rule
WHERE code IN ('ehr.payroll.paid','ehr.payroll.paid.all') ORDER BY code;
SELECT COUNT(*) AS remain_with_link FROM notice_message
WHERE rule_code IN ('ehr.payroll.paid','ehr.payroll.paid.all')
  AND LOCATE('详情：http', content) > 0;
SELECT '288 payroll notice no-link done' AS result;
