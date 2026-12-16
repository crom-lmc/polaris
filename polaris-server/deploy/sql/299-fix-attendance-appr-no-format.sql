-- 299 修复历史考勤审批单的超长 appr_no（MySQL 5.7 兼容 / 幂等）
--
-- 问题：128-seed-ehr-attendance-2022-2026.sql 曾用
--         CONCAT('SP-', DATE_FORMAT(created_at,'%Y%m'), '-', LPAD(CAST(id AS CHAR), 19, '0'))
--       直接把雪花实例 ID 拼成单号流水，产生 SP-202610-921000000000000000039621 这类
--       20+ 位流水的脏单号。后端单号规则（CodeRuleServiceImpl）正常格式是
--       SP-YYYYMMDD-6位流水（如 SP-20261011-000001）。详情页/App/审批列表/消息中心
--       均实时读取 appr_instance.appr_no，故只需改主表即可全局生效。
--
-- 口径：
--   1) 仅命中形如 SP-<6位年月>-<10位以上数字> 的脏单号，正常单号（8位日期+6位流水）
--      的第二段只有 6 位、且第一段是 8 位，不会被正则误伤；改完后重复执行命中 0 行，天然幂等；
--   2) 新单号 = SP + 该单 created_at 的 yyyyMMdd + '-' + 6 位流水；
--   3) 流水用「010001 起、按 created_at+id 排序」的连续序号，占 01xxxx~05xxxx 段。
--      生产实测：00 段已用 000001~008444、90 段已用 900001~900879；
--      从 010001 起可连续覆盖 43375 条脏单号至 053375，与已用段均不冲突；
--      主表 appr_no 无唯一索引不会撞号报错，但仍严格避开已用段以防逻辑重复；
--   4) 日期取业务实际发起日（created_at），与单据展示的发起时间一致；
--   5) 先备份受影响行到 bak_299_appr_no，再更新；用事务保证可回滚。
--
-- 影响：仅审批单展示单号变化，不涉及 bizNo / 业务关联 / 审批流转 / 权限。
-- MySQL 5.7：不使用 ROW_NUMBER / CTE，序号用会话变量 @rn 递增。

USE settings;
SET NAMES utf8mb4;

-- 1) 备份受影响行（IF NOT EXISTS 保证重跑不覆盖首次备份）
CREATE TABLE IF NOT EXISTS bak_299_appr_no AS
SELECT id, appr_no AS old_appr_no, created_at, biz_type, title, applicant_name
FROM appr_instance
WHERE appr_no REGEXP '^SP-[0-9]{6}-[0-9]{10,}$';

START TRANSACTION;

-- 2) 先在派生表里算好「id -> 新单号」映射，再 JOIN 更新。
--    @rn 在派生表内按 created_at,id 顺序递增，MySQL 5.7 下求值稳定。
SET @rn = 10000;
UPDATE appr_instance i
JOIN (
  SELECT x.id,
         CONCAT('SP-', DATE_FORMAT(x.created_at, '%Y%m%d'), '-',
                LPAD(@rn := @rn + 1, 6, '0')) AS new_no
  FROM (
    SELECT id, created_at
    FROM appr_instance
    WHERE appr_no REGEXP '^SP-[0-9]{6}-[0-9]{10,}$'
    ORDER BY created_at, id
  ) x
) m ON i.id = m.id
SET i.appr_no = m.new_no,
    i.updated_at = NOW();

COMMIT;

-- 3) 校验（执行后应均为预期结果）
-- 注：库内申请人字段存的是账号拼音 wanghaoran（非中文姓名），按它查询。
-- SELECT COUNT(*) AS left_dirty FROM appr_instance WHERE appr_no REGEXP '^SP-[0-9]{6}-[0-9]{10,}$';  -- 期望 0
-- SELECT id, appr_no, created_at FROM appr_instance
--  WHERE biz_type='ehr.overtime' AND applicant_name='wanghaoran' ORDER BY created_at DESC LIMIT 5;  -- 期望 SP-YYYYMMDD-XXXXXX 短号
-- SELECT COUNT(*) AS dup FROM (
--   SELECT appr_no FROM appr_instance GROUP BY appr_no HAVING COUNT(*)>1
-- ) d;  -- 期望 0（无重复单号）
