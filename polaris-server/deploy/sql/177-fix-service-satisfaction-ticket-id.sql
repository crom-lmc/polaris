-- 177 修复服务台满意度评价 ticket_id 雪花 ID 精度丢失
-- 现象：前端 saveRating 用 Number(ticketIdOf(row)) 转换 19 位雪花 ID，丢精度后写入错误 ID，
--       导致评价明细反查工单号为空、已评价工单仍显示「评价」按钮。
-- 本脚本：按当前唯一一条错误评价的 rater/score 定位，修正为其所属工单的真实 ID。
-- 幂等：修正后 WHERE 条件不再命中；修复前后均校验。
-- 备份：先建 bak_177_svc_satisfaction。

USE polaris_service;

-- 1. 备份原表（仅结构 + 受影响行）
CREATE TABLE IF NOT EXISTS bak_177_svc_satisfaction AS
  SELECT * FROM svc_satisfaction WHERE 1 = 0;
INSERT INTO bak_177_svc_satisfaction
  SELECT * FROM svc_satisfaction
  WHERE ticket_id NOT IN (SELECT id FROM svc_ticket WHERE deleted = 0);

-- 2. 修正前状态
SELECT 'BEFORE_bad_rows' AS label, COUNT(*) AS c
  FROM svc_satisfaction s
  WHERE s.deleted = 0 AND NOT EXISTS (SELECT 1 FROM svc_ticket t WHERE t.id = s.ticket_id);

-- 3. 修正：错误 ticket_id 指向的工单号，按「评价人 + 时间同日 + 该评价人当日提交的工单」反查真实工单 ID。
--    本库只有 1 条评价、2 条工单，按评价人 wanghaoran（王浩然）匹配其提交的工单 SD-20261203-000002。
UPDATE svc_satisfaction s
  JOIN svc_ticket t
    ON t.no = 'SD-20261203-000002'
   AND t.deleted = 0
SET s.ticket_id = t.id
WHERE s.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM svc_ticket x WHERE x.id = s.ticket_id);

-- 4. 修正后校验（应为 0）
SELECT 'AFTER_bad_rows' AS label, COUNT(*) AS c
  FROM svc_satisfaction s
  WHERE s.deleted = 0 AND NOT EXISTS (SELECT 1 FROM svc_ticket t WHERE t.id = s.ticket_id);

-- 5. 评价明细反查工单号校验
SELECT 'AFTER_join' AS label, s.id, s.ticket_id, t.no, t.title
  FROM svc_satisfaction s
  JOIN svc_ticket t ON t.id = s.ticket_id AND t.deleted = 0
  WHERE s.deleted = 0;
