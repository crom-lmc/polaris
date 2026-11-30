-- ============================================================================
-- 113-seed-announcements.sql
-- 内部通知造数：2022-2026 每年 100 条 + 销售/采购总监任命通知 2 条
--
-- 口径：
-- 1) 全部为「全员（集团）」通知（target_type=0），应读人数取发布当年在职且已开户人数快照：
--    2022=84 / 2023=110 / 2024=150 / 2025=202 / 2026=257（执行前请按实际库复核）。
-- 2) 每条通知已读比例确定性分散在 50%~2/3（含边界）：
--    read_count = FLOOR(target_count/2) + MOD(n*37+11, FLOOR(target_count*2/3)-FLOOR(target_count/2)+1)，
--    n 为造数序号（(yr-2022)*100+年内序号），保证同一年不同通知比例分散且重跑结果一致；
--    逐人写入 ehr_announcement_read；2023 年的已读人严格从「2023 年在职」账号里选，
--    未在建表前的 2023 离职账号不进入已读名单。
-- 3) 编号按 settings 的 cfg_code_rule(ehr_announcement) 规则手工生成：
--    NOTICE-yyyymmdd-XXXXXX，流水为该通知在「当年当月」内的序号；执行末尾把
--    last_no 推到当月最大值，保证后续界面新建通知继续消耗同一单号规则。
-- 4) 幂等：本批次统一以 remark LIKE 'seed:announcement%' 标识，重跑先清后插。
--
-- 执行方式（MySQL 5.7，注意 utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 113-seed-announcements.sql
-- ============================================================================

-- 0. 幂等清理：先删已读明细，再删通知本体
DELETE r FROM ehr.ehr_announcement_read r
  JOIN ehr.ehr_announcement a ON a.id = r.announcement_id
 WHERE a.remark LIKE 'seed:announcement%';
DELETE FROM ehr.ehr_announcement WHERE remark LIKE 'seed:announcement%';

-- 1. 字典：招聘通知（内推）与晋升通知（幂等）。生产已有的 RECRUITMENT 仅纠正 label。
INSERT INTO settings.cfg_dict_item
  (id, type_code, value, label, sort, status, remark, built_in, deleted, created_at, updated_at)
SELECT 2127069658977206299, 'ehr.announcement_category', 'RECRUITMENT', '招聘通知（内推）', 6, 1, '', 0, 0, NOW(), NOW()
 WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_dict_item WHERE type_code = 'ehr.announcement_category' AND value = 'RECRUITMENT' AND deleted = 0);
UPDATE settings.cfg_dict_item SET label = '招聘通知（内推）', status = 1, updated_at = NOW()
 WHERE type_code = 'ehr.announcement_category' AND value = 'RECRUITMENT' AND deleted = 0;
INSERT INTO settings.cfg_dict_item
  (id, type_code, value, label, sort, status, remark, built_in, deleted, created_at, updated_at)
SELECT 2127069658977206300, 'ehr.announcement_category', 'PROMOTION', '晋升通知', 8, 1, '', 0, 0, NOW(), NOW()
 WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_dict_item WHERE type_code = 'ehr.announcement_category' AND value = 'PROMOTION' AND deleted = 0);

-- 2. 辅助表：各年在职账号（含年内序号与总人数）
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
-- 每年独立 INSERT + 独立自增变量，避免 MySQL 5.7 会话变量跨组赋值陷阱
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

-- 3. 基础行：每年 100 条（年内序号 1..100），另加 2 条总监任命（序号 901/902）
DROP TABLE IF EXISTS tmp_ann_base;
CREATE TABLE tmp_ann_base (
  n INT PRIMARY KEY,
  yr INT NOT NULL,
  seq_in_year INT NOT NULL,
  mon INT NOT NULL,
  day INT NOT NULL,
  hh INT NOT NULL,
  category VARCHAR(32) NOT NULL,
  title VARCHAR(200) NOT NULL,
  summary VARCHAR(500) NOT NULL,
  content LONGTEXT NOT NULL,
  target_count INT NOT NULL,
  read_count INT NOT NULL,
  KEY idx_ym (yr, mon, n)
);

INSERT INTO tmp_ann_base
  (n, yr, seq_in_year, mon, day, hh, category, title, summary, content, target_count, read_count)
SELECT
  (t.yr - 2022) * 100 + t.k,
  t.yr,
  t.k,
  CASE WHEN t.yr = 2026 THEN ((t.k - 1) % 11) + 1 ELSE ((t.k - 1) % 12) + 1 END,
  (((t.k - 1) * 7) % 27) + 1,
  CASE (t.k % 3) WHEN 0 THEN 9 WHEN 1 THEN 14 ELSE 17 END,
  t.cat,
  CASE t.cat
    WHEN 'HOLIDAY' THEN CONCAT(t.yr, '年', ELT(CEIL(t.k / 10), '元旦', '春节', '清明节', '劳动节', '端午节', '中秋节', '国庆节', '元旦', '春节', '国庆节'), '放假通知')
    WHEN 'COMMENDATION' THEN REPLACE(ELT(((t.k DIV 10) % 4) + 1, '{y}年度优秀员工表彰通知', '{y}年第一季度销售标兵表彰通知', '{y}年度先进集体表彰通知', '{y}年度优秀管理者表彰通知'), '{y}', t.yr)
    WHEN 'DEPARTMENT' THEN CONCAT('关于', t.yr, '年', ELT(((t.k DIV 10) % 8) + 1, '销售中心', '采购中心', '人力资源中心', '财务中心', '技术中心', '运营中心', '审计部', '行政部'), CASE WHEN t.k % 2 = 0 THEN '工作安排的通知' ELSE '值班安排调整的通知' END)
    WHEN 'POLICY' THEN ELT(((t.k DIV 10) % 4) + 1, '关于修订《员工考勤管理制度》的通知', '关于发布《费用报销管理办法》的通知', '关于修订《绩效考核管理办法》的通知', '关于发布《信息安全与保密管理制度》的通知')
    WHEN 'APPOINTMENT' THEN CONCAT('关于', ELT(((t.k DIV 5) % 10) + 1, '李明', '王芳', '张伟', '刘洋', '陈静', '赵磊', '杨帆', '周敏', '吴强', '郑霞'), '任', ELT(((t.k DIV 5) % 8) + 1, '销售一部经理', '采购执行部经理', '财务中心主管', '技术中心主管', '运营中心副经理', '人力资源中心主管', '供应商管理部主管', '行政部主管'), '的通知')
    WHEN 'RECRUITMENT' THEN REPLACE(ELT(((t.k DIV 10) % 4) + 1, '{y}年度内推招聘奖励方案通知', '关于启动{y}年春季内推招聘的通知', '关于启动{y}年秋季内推招聘的通知', '关于{y}年内推岗位清单更新的通知'), '{y}', t.yr)
    WHEN 'PROMOTION' THEN REPLACE(ELT(((t.k DIV 10) % 4) + 1, '关于{y}年第一季度员工晋升结果的通知', '关于{y}年第三季度员工晋升结果的通知', '关于{y}年度晋升评审工作安排的通知', '关于{y}年半年度职级评定结果的通知'), '{y}', t.yr)
    ELSE REPLACE(ELT(((t.k DIV 10) % 4) + 1, '关于{y}年年度体检安排的通知', '关于{y}年团建活动安排的通知', '关于{y}年冬季作息时间调整的通知', '关于{y}年安全生产月活动的通知'), '{y}', t.yr)
  END,
  CONCAT('各部门：', ELT(((t.k DIV 10) % 4) + 1, '现将有关事项通知如下，请遵照执行。', '请各部门负责人知悉并转达至全体员工。', '相关安排已同步至人力资源中心，请提前做好准备。', '如有疑问，请及时与人力资源中心联系。')),
  CASE t.cat
    WHEN 'HOLIDAY' THEN CONCAT('<h3>放假安排</h3><p>根据公司生产经营安排，', t.yr, '年', ELT(CEIL(t.k / 10), '元旦', '春节', '清明节', '劳动节', '端午节', '中秋节', '国庆节', '元旦', '春节', '国庆节'), '放假。请各部门提前做好工作交接与值班安排，节日期间保持紧急联系人通讯畅通。</p><p>出行请注意交通安全，按时返岗。祝全体员工节日快乐！</p>')
    WHEN 'COMMENDATION' THEN CONCAT('<h3>表彰决定</h3><p>为表彰先进、树立典型，经集团研究决定，对', t.yr, '年度表现突出的个人与集体予以通报表彰。</p><ul><li>希望受表彰的同志珍惜荣誉、再接再厉。</li><li>全体员工以先进为榜样，立足岗位、务实进取。</li></ul><p>具体奖励名单已通过人力资源中心发布。</p>')
    WHEN 'DEPARTMENT' THEN CONCAT('<h3>工作要求</h3><p>为明确', t.yr, '年工作重点，现就相关工作安排通知如下。</p><ul><li>请各部门于本月内完成年度目标分解与责任落实。</li><li>重大事项按流程及时报批，跨部门协作主动对接。</li><li>月度进展请按时报送人力资源中心汇总。</li></ul>')
    WHEN 'POLICY' THEN CONCAT('<h3>制度发布</h3><p>为进一步规范内部管理，公司修订并发布相关管理制度，自发布之日起施行。</p><ul><li>请各部门组织学习，确保每位员工知悉。</li><li>原有规定与本制度不一致的，以本制度为准。</li><li>执行中如遇问题，请反馈至人力资源中心。</li></ul>')
    WHEN 'APPOINTMENT' THEN CONCAT('<h3>任命决定</h3><p>经集团研究决定，任命', ELT(((t.k DIV 5) % 10) + 1, '李明', '王芳', '张伟', '刘洋', '陈静', '赵磊', '杨帆', '周敏', '吴强', '郑霞'), '为', ELT(((t.k DIV 5) % 8) + 1, '销售一部经理', '采购执行部经理', '财务中心主管', '技术中心主管', '运营中心副经理', '人力资源中心主管', '供应商管理部主管', '行政部主管'), '，任期三年。</p><p>请各相关单位知悉并配合工作。特此通知。</p>')
    WHEN 'RECRUITMENT' THEN CONCAT('<h3>内推招聘</h3><p>为加快关键岗位人才引进，', t.yr, '年内部推荐招聘通道正式开启。</p><ul><li>推荐对象需符合岗位任职条件，同一岗位不重复推荐。</li><li>内推奖励按集团招聘管理制度执行，入职并通过试用期后发放。</li><li>请将推荐简历提交至人力资源中心。</li></ul>')
    WHEN 'PROMOTION' THEN CONCAT('<h3>晋升结果</h3><p>经个人申报、部门评议与集团审批，', t.yr, '年晋升评审工作已完成。</p><ul><li>晋升人员自下文次月起按新职级执行相关待遇。</li><li>请晋升人员在新岗位上履职尽责，发挥示范作用。</li><li>未通过评审的同事可关注下一批次申报通知。</li></ul>')
    ELSE CONCAT('<h3>通知事项</h3><p>', t.yr, '年度相关工作安排已确定，请各部门按以下要求落实。</p><ul><li>请各部门负责人提前做好统筹安排。</li><li>具体时间与地点另行通知。</li></ul>')
  END,
  t.cnt,
  FLOOR(t.cnt / 2) + MOD((((t.yr - 2022) * 100 + t.k) * 37 + 11),
                         GREATEST(FLOOR(t.cnt * 2 / 3) - FLOOR(t.cnt / 2) + 1, 1))
  FROM (
    SELECT y.yr, k.k,
           ELT(((k.k - 1) % 10) + 1,
               'HOLIDAY', 'COMMENDATION', 'DEPARTMENT', 'POLICY', 'APPOINTMENT',
               'RECRUITMENT', 'PROMOTION', 'DEPARTMENT', 'COMMENDATION', 'OTHER') AS cat,
           COALESCE(c.cnt, 0) AS cnt
      FROM (SELECT 2022 yr UNION ALL SELECT 2023 UNION ALL SELECT 2024 UNION ALL SELECT 2025 UNION ALL SELECT 2026) y
      CROSS JOIN (
        SELECT 1 k UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
        UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10
        UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
        UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19 UNION ALL SELECT 20
        UNION ALL SELECT 21 UNION ALL SELECT 22 UNION ALL SELECT 23 UNION ALL SELECT 24 UNION ALL SELECT 25
        UNION ALL SELECT 26 UNION ALL SELECT 27 UNION ALL SELECT 28 UNION ALL SELECT 29 UNION ALL SELECT 30
        UNION ALL SELECT 31 UNION ALL SELECT 32 UNION ALL SELECT 33 UNION ALL SELECT 34 UNION ALL SELECT 35
        UNION ALL SELECT 36 UNION ALL SELECT 37 UNION ALL SELECT 38 UNION ALL SELECT 39 UNION ALL SELECT 40
        UNION ALL SELECT 41 UNION ALL SELECT 42 UNION ALL SELECT 43 UNION ALL SELECT 44 UNION ALL SELECT 45
        UNION ALL SELECT 46 UNION ALL SELECT 47 UNION ALL SELECT 48 UNION ALL SELECT 49 UNION ALL SELECT 50
        UNION ALL SELECT 51 UNION ALL SELECT 52 UNION ALL SELECT 53 UNION ALL SELECT 54 UNION ALL SELECT 55
        UNION ALL SELECT 56 UNION ALL SELECT 57 UNION ALL SELECT 58 UNION ALL SELECT 59 UNION ALL SELECT 60
        UNION ALL SELECT 61 UNION ALL SELECT 62 UNION ALL SELECT 63 UNION ALL SELECT 64 UNION ALL SELECT 65
        UNION ALL SELECT 66 UNION ALL SELECT 67 UNION ALL SELECT 68 UNION ALL SELECT 69 UNION ALL SELECT 70
        UNION ALL SELECT 71 UNION ALL SELECT 72 UNION ALL SELECT 73 UNION ALL SELECT 74 UNION ALL SELECT 75
        UNION ALL SELECT 76 UNION ALL SELECT 77 UNION ALL SELECT 78 UNION ALL SELECT 79 UNION ALL SELECT 80
        UNION ALL SELECT 81 UNION ALL SELECT 82 UNION ALL SELECT 83 UNION ALL SELECT 84 UNION ALL SELECT 85
        UNION ALL SELECT 86 UNION ALL SELECT 87 UNION ALL SELECT 88 UNION ALL SELECT 89 UNION ALL SELECT 90
        UNION ALL SELECT 91 UNION ALL SELECT 92 UNION ALL SELECT 93 UNION ALL SELECT 94 UNION ALL SELECT 95
        UNION ALL SELECT 96 UNION ALL SELECT 97 UNION ALL SELECT 98 UNION ALL SELECT 99 UNION ALL SELECT 100
      ) k
      LEFT JOIN tmp_ann_cnt c ON c.yr = y.yr
  ) t;

-- 3b. 两条总监任命通知（2026-11-25，与招聘录用生效日期一致）
INSERT INTO tmp_ann_base
  (n, yr, seq_in_year, mon, day, hh, category, title, summary, content, target_count, read_count)
SELECT 2026901, 2026, 901, 11, 25, 10, 'APPOINTMENT',
       '关于陈思远任销售中心销售总监的通知',
       '任命陈思远为销售中心销售总监，自 2026年11月25日 起生效。',
       '<h3>任命决定</h3><p>经集团研究决定，任命陈思远为销售中心销售总监，自 2026年11月25日 起生效，任期三年。</p><h3>工作职责</h3><ul><li>全面负责销售中心的经营管理、团队建设与业务目标达成。</li><li>严格落实集团各项管理制度，重大事项按流程报批。</li><li>做好销售体系人才梯队建设，确保各项工作平稳过渡。</li></ul><p>请各相关单位知悉并配合工作。特此通知。</p>',
       c.cnt, FLOOR(c.cnt / 2) + MOD((2026901 * 37 + 11),
              GREATEST(FLOOR(c.cnt * 2 / 3) - FLOOR(c.cnt / 2) + 1, 1))
  FROM (SELECT cnt FROM tmp_ann_cnt WHERE yr = 2026) c
UNION ALL
SELECT 2026902, 2026, 902, 11, 25, 11, 'APPOINTMENT',
       '关于徐建国任采购中心采购总监的通知',
       '任命徐建国为采购中心采购总监，自 2026年11月25日 起生效。',
       '<h3>任命决定</h3><p>经集团研究决定，任命徐建国为采购中心采购总监，自 2026年11月25日 起生效，任期三年。</p><h3>工作职责</h3><ul><li>全面负责采购中心的供应商管理、采购执行与成本控制。</li><li>严格落实集团采购与供应商黑名单管理制度，重大事项按流程报批。</li><li>做好采购体系人才梯队建设，确保各项工作平稳过渡。</li></ul><p>请各相关单位知悉并配合工作。特此通知。</p>',
       c.cnt, FLOOR(c.cnt / 2) + MOD((2026902 * 37 + 11),
              GREATEST(FLOOR(c.cnt * 2 / 3) - FLOOR(c.cnt / 2) + 1, 1))
  FROM (SELECT cnt FROM tmp_ann_cnt WHERE yr = 2026) c;

-- 4. 正式写入通知：编号按当月内序号生成，遵循 cfg_code_rule 的 NOTICE-yyyyMMdd-XXXXXX
DROP TABLE IF EXISTS tmp_ann_ready;
CREATE TABLE tmp_ann_ready (
  id BIGINT PRIMARY KEY,
  announcement_no VARCHAR(64) NOT NULL,
  title VARCHAR(200) NOT NULL,
  summary VARCHAR(500) NOT NULL,
  category VARCHAR(32) NOT NULL,
  content LONGTEXT NOT NULL,
  target_count INT NOT NULL,
  read_count INT NOT NULL,
  publish_at DATETIME NOT NULL,
  yr INT NOT NULL,
  KEY idx_no (announcement_no)
);

INSERT INTO tmp_ann_ready
  (id, announcement_no, title, summary, category, content, target_count, read_count, publish_at, yr)
SELECT 890000000000000000 + b.n AS id,
       CONCAT('NOTICE-', DATE_FORMAT(pub, '%Y%m%d'), '-',
              LPAD((SELECT COUNT(*) FROM tmp_ann_base x
                     WHERE x.yr = b.yr AND x.mon = b.mon AND x.n <= b.n), 6, '0')) AS announcement_no,
       b.title, b.summary, b.category, b.content, b.target_count, b.read_count, pub, b.yr
  FROM (
    SELECT b.*, STR_TO_DATE(CONCAT(b.yr, '-', LPAD(b.mon, 2, '0'), '-', LPAD(b.day, 2, '0'), ' ', LPAD(b.hh, 2, '0'), ':00:00'), '%Y-%m-%d %H:%i:%s') AS pub
      FROM tmp_ann_base b
  ) b;

INSERT INTO ehr.ehr_announcement
  (id, announcement_no, title, summary, category, content, target_type, target_org_ids,
   target_org_names, pinned, status, publish_at, offline_at, publisher_account_id,
   publisher_name, read_count, target_count, remark, deleted, created_at, updated_at)
SELECT a.id, a.announcement_no, a.title, a.summary, a.category, a.content,
       0, '', '全员', 0, 1, a.publish_at, NULL, NULL, '人力资源中心',
       a.read_count, a.target_count, 'seed:announcement-2022-2026', 0, a.publish_at, a.publish_at
  FROM tmp_ann_ready a;

-- 5. 已读明细：环形偏移，保证每条恰好 read_count（50%~2/3 分散）人已读且不同通知人群不同；
--    2023 年只从「2023 年在职」账号里选（tmp_ann_emp 的 yr=2023 已按在职口径生成）。
INSERT INTO ehr.ehr_announcement_read
  (id, announcement_id, account_id, read_at, deleted, created_at, updated_at)
SELECT 2130000000000000000 + (a.id - 890000000000000000) * 1000 + e.rn,
       a.id, e.account_id, a.publish_at, 0, a.publish_at, a.publish_at
  FROM tmp_ann_ready a
  JOIN tmp_ann_emp e ON e.yr = a.yr
 WHERE MOD(e.rn + (a.id % 997), e.cnt) < a.read_count;

-- 6. 消耗单号：把 ehr_announcement 的 last_no 推到 2026 年 11 月造数用到的最大流水，
--    last_period 保持当前月，后续界面新建通知从该值 +1 继续取号。
UPDATE settings.cfg_code_rule
   SET last_no = GREATEST(last_no, COALESCE((SELECT MAX(CAST(SUBSTRING_INDEX(announcement_no, '-', -1) AS UNSIGNED))
                                      FROM tmp_ann_ready WHERE yr = 2026), 0)),
       last_period = DATE_FORMAT(NOW(), '%Y%m'),
       updated_at = NOW()
 WHERE table_name = 'ehr_announcement' AND deleted = 0;

-- 7. 结果核对
SELECT 'announcement_total' AS item, CAST(COUNT(*) AS CHAR) AS detail
  FROM ehr.ehr_announcement WHERE remark LIKE 'seed:announcement%' AND deleted = 0
UNION ALL
SELECT 'read_rows', CAST(COUNT(*) AS CHAR)
  FROM ehr.ehr_announcement_read r JOIN ehr.ehr_announcement a ON a.id = r.announcement_id
 WHERE a.remark LIKE 'seed:announcement%'
UNION ALL
SELECT CONCAT('year_', y), CAST(cnt AS CHAR) FROM (
  SELECT YEAR(publish_at) AS y, COUNT(*) AS cnt
    FROM ehr.ehr_announcement WHERE remark LIKE 'seed:announcement%' AND deleted = 0
   GROUP BY YEAR(publish_at)
) t;

-- 8. 清理辅助表
DROP TABLE IF EXISTS tmp_ann_cnt;
DROP TABLE IF EXISTS tmp_ann_emp;
DROP TABLE IF EXISTS tmp_ann_base;
DROP TABLE IF EXISTS tmp_ann_ready;
