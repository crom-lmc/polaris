-- ============================================================================
-- 115-redistribute-announcement-reads.sql
-- 通知造数已读比例修正：由固定 50% 改为确定性分散在 50%~2/3（与 113 同口径）
--
-- 背景：113 已执行生产，read_count 固定 FLOOR(target_count/2)，列表页出现整列
--       42/84，过于整齐。本脚本只改 seed 通知的 read_count 与已读明细，不动
--       通知本体、编号、单号规则，幂等可重跑。
--
-- 公式：read_count = FLOOR(n/2) + MOD(id_n*37+11, FLOOR(n*2/3)-FLOOR(n/2)+1)
--       id_n = ehr_announcement.id - 890000000000000000（即 113 的造数序号），
--       每年不同通知分散在 50%~2/3，重跑结果一致。
--
-- 执行方式（MySQL 5.7，utf8mb4，默认库 ehr）：
--   mysql --default-character-set=utf8mb4 -uroot -p ehr < 115-redistribute-announcement-reads.sql
-- ============================================================================

USE ehr;

-- 0. 幂等清理：备份表与辅助表
DROP TABLE IF EXISTS ehr.bak_115_announcement_read_count;
DROP TABLE IF EXISTS ehr.bak_115_announcement_read_detail;
DROP TABLE IF EXISTS tmp_ann_cnt;
DROP TABLE IF EXISTS tmp_ann_emp;
DROP TABLE IF EXISTS tmp_ann_read_target;

-- 1. 备份原 read_count，便于回滚核对
CREATE TABLE ehr.bak_115_announcement_read_count AS
SELECT id, announcement_no, title, read_count, target_count, publish_at, updated_at
  FROM ehr.ehr_announcement
 WHERE remark LIKE 'seed:announcement%' AND deleted = 0;

-- 1b. 备份原已读明细，重建失败时可回滚
CREATE TABLE ehr.bak_115_announcement_read_detail AS
SELECT r.*
  FROM ehr.ehr_announcement_read r
  JOIN ehr.ehr_announcement a ON a.id = r.announcement_id
 WHERE a.remark LIKE 'seed:announcement%';

-- 2. 辅助表：各年在职账号（口径与 113 完全一致，2023 仅当年在职）
DROP TABLE IF EXISTS tmp_ann_cnt;
CREATE TABLE tmp_ann_cnt (yr INT PRIMARY KEY, cnt INT NOT NULL);
INSERT INTO tmp_ann_cnt (yr, cnt)
SELECT 2022, COUNT(*) FROM ehr.ehr_employee e WHERE e.deleted=0 AND e.account_id IS NOT NULL
   AND e.hire_date<='2022-12-31' AND (e.resign_date IS NULL OR e.resign_date>='2022-01-01')
UNION ALL
SELECT 2023, COUNT(*) FROM ehr.ehr_employee e WHERE e.deleted=0 AND e.account_id IS NOT NULL
   AND e.hire_date<='2023-12-31' AND (e.resign_date IS NULL OR e.resign_date>='2023-01-01')
UNION ALL
SELECT 2024, COUNT(*) FROM ehr.ehr_employee e WHERE e.deleted=0 AND e.account_id IS NOT NULL
   AND e.hire_date<='2024-12-31' AND (e.resign_date IS NULL OR e.resign_date>='2024-01-01')
UNION ALL
SELECT 2025, COUNT(*) FROM ehr.ehr_employee e WHERE e.deleted=0 AND e.account_id IS NOT NULL
   AND e.hire_date<='2025-12-31' AND (e.resign_date IS NULL OR e.resign_date>='2025-01-01')
UNION ALL
SELECT 2026, COUNT(*) FROM ehr.ehr_employee e WHERE e.deleted=0 AND e.account_id IS NOT NULL
   AND e.hire_date<='2026-12-31' AND (e.resign_date IS NULL OR e.resign_date>='2026-01-01');

DROP TABLE IF EXISTS tmp_ann_emp;
CREATE TABLE tmp_ann_emp (
  yr INT NOT NULL,
  account_id BIGINT NOT NULL,
  rn INT NOT NULL,
  cnt INT NOT NULL DEFAULT 0,
  PRIMARY KEY (yr, rn),
  KEY idx_account (account_id)
);
-- 每年独立 INSERT + 独立自增变量，规避 MySQL 5.7 会话变量跨组赋值陷阱
INSERT INTO tmp_ann_emp (yr, account_id, rn)
SELECT 2022, e.account_id, @r1 := @r1 + 1
  FROM ehr.ehr_employee e CROSS JOIN (SELECT @r1 := 0) v
 WHERE e.deleted = 0 AND e.account_id IS NOT NULL
   AND e.hire_date <= '2022-12-31' AND (e.resign_date IS NULL OR e.resign_date >= '2022-01-01')
 ORDER BY e.account_id;
INSERT INTO tmp_ann_emp (yr, account_id, rn)
SELECT 2023, e.account_id, @r2 := @r2 + 1
  FROM ehr.ehr_employee e CROSS JOIN (SELECT @r2 := 0) v
 WHERE e.deleted = 0 AND e.account_id IS NOT NULL
   AND e.hire_date <= '2023-12-31' AND (e.resign_date IS NULL OR e.resign_date >= '2023-01-01')
 ORDER BY e.account_id;
INSERT INTO tmp_ann_emp (yr, account_id, rn)
SELECT 2024, e.account_id, @r3 := @r3 + 1
  FROM ehr.ehr_employee e CROSS JOIN (SELECT @r3 := 0) v
 WHERE e.deleted = 0 AND e.account_id IS NOT NULL
   AND e.hire_date <= '2024-12-31' AND (e.resign_date IS NULL OR e.resign_date >= '2024-01-01')
 ORDER BY e.account_id;
INSERT INTO tmp_ann_emp (yr, account_id, rn)
SELECT 2025, e.account_id, @r4 := @r4 + 1
  FROM ehr.ehr_employee e CROSS JOIN (SELECT @r4 := 0) v
 WHERE e.deleted = 0 AND e.account_id IS NOT NULL
   AND e.hire_date <= '2025-12-31' AND (e.resign_date IS NULL OR e.resign_date >= '2025-01-01')
 ORDER BY e.account_id;
INSERT INTO tmp_ann_emp (yr, account_id, rn)
SELECT 2026, e.account_id, @r5 := @r5 + 1
  FROM ehr.ehr_employee e CROSS JOIN (SELECT @r5 := 0) v
 WHERE e.deleted = 0 AND e.account_id IS NOT NULL
   AND e.hire_date <= '2026-12-31' AND (e.resign_date IS NULL OR e.resign_date >= '2026-01-01')
 ORDER BY e.account_id;
UPDATE tmp_ann_emp e JOIN tmp_ann_cnt c ON c.yr = e.yr SET e.cnt = c.cnt;

-- 3. 计算新 read_count（按通知 ID 反推造数序号，与 113 公式一致）
CREATE TABLE tmp_ann_read_target (
  id BIGINT PRIMARY KEY,
  old_read_count INT NOT NULL,
  new_read_count INT NOT NULL,
  target_count INT NOT NULL,
  yr INT NOT NULL
);
INSERT INTO tmp_ann_read_target (id, old_read_count, new_read_count, target_count, yr)
SELECT a.id, a.read_count,
       FLOOR(a.target_count / 2) + MOD(((a.id - 890000000000000000) * 37 + 11),
             GREATEST(FLOOR(a.target_count * 2 / 3) - FLOOR(a.target_count / 2) + 1, 1)),
       a.target_count, YEAR(a.publish_at)
  FROM ehr.ehr_announcement a
 WHERE a.remark LIKE 'seed:announcement%' AND a.deleted = 0;

-- 4. 更新通知本体 read_count
UPDATE ehr.ehr_announcement a
  JOIN tmp_ann_read_target t ON t.id = a.id
   SET a.read_count = t.new_read_count, a.updated_at = NOW()
 WHERE t.new_read_count <> t.old_read_count;

-- 5. 重建已读明细：先删 seed 通知的旧明细，再按新 read_count 环形偏移写入
DELETE r FROM ehr.ehr_announcement_read r
  JOIN ehr.ehr_announcement a ON a.id = r.announcement_id
 WHERE a.remark LIKE 'seed:announcement%';

INSERT INTO ehr.ehr_announcement_read
  (id, announcement_id, account_id, read_at, deleted, created_at, updated_at)
SELECT 2130000000000000000 + (a.id - 890000000000000000) * 1000 + e.rn,
       a.id, e.account_id, a.publish_at, 0, a.publish_at, a.publish_at
  FROM ehr.ehr_announcement a
  JOIN tmp_ann_emp e ON e.yr = YEAR(a.publish_at)
 WHERE a.remark LIKE 'seed:announcement%' AND a.deleted = 0
   AND MOD(e.rn + (a.id % 997), e.cnt) < a.read_count;

-- 6. 结果核对：每年已读比例分布 + 明细行数
SELECT YEAR(publish_at) AS yr,
       COUNT(*) AS announcements,
       COUNT(DISTINCT read_count) AS distinct_read_count,
       MIN(ROUND(read_count * 100 / target_count, 1)) AS min_pct,
       MAX(ROUND(read_count * 100 / target_count, 1)) AS max_pct
  FROM ehr.ehr_announcement
 WHERE remark LIKE 'seed:announcement%' AND deleted = 0
 GROUP BY YEAR(publish_at)
 ORDER BY yr;

SELECT 'read_rows' AS item, CAST(COUNT(*) AS CHAR) AS detail
  FROM ehr.ehr_announcement_read r
  JOIN ehr.ehr_announcement a ON a.id = r.announcement_id
 WHERE a.remark LIKE 'seed:announcement%';

SELECT 'changed' AS item, CAST(COUNT(*) AS CHAR) AS detail
  FROM tmp_ann_read_target WHERE new_read_count <> old_read_count;

-- 7. 清理辅助表（bak_115_* 备份表保留供回滚核对）
DROP TABLE IF EXISTS tmp_ann_cnt;
DROP TABLE IF EXISTS tmp_ann_emp;
DROP TABLE IF EXISTS tmp_ann_read_target;
