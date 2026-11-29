-- 77-forum-member-open.sql
-- 为销售中心/采购中心新增 30 人（工号 A9002-A9031）开通论坛账户
-- 口径：
--   forum_member.account_id 直接复用 sso_account.id（雪花 ID，不自建）
--   username 取 sso 登录名（拼音），nickname 取员工中文姓名
--   points/experience 走表默认（100/0），与其他新开户成员一致
-- 幂等：ON DUPLICATE KEY UPDATE 只刷新 username/nickname，不重置积分、经验、发帖数
-- 执行前需备份 forum.forum_member

INSERT INTO forum.forum_member (account_id, username, nickname, created_at, updated_at)
SELECT a.id, a.username, e.name, NOW(), NOW()
FROM ehr.ehr_employee e
JOIN sso_ms.sso_account a ON a.id = e.account_id AND a.deleted = 0
WHERE e.deleted = 0
  AND e.status <> 60
  AND e.emp_no BETWEEN 'A9002' AND 'A9031'
  AND a.id BETWEEN 2700000000000041001 AND 2700000000000041030
ON DUPLICATE KEY UPDATE
  username = VALUES(username),
  nickname = VALUES(nickname);
