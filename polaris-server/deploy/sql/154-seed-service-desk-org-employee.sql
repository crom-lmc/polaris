-- 154-seed-service-desk-org-employee.sql
-- 服务台部门与人员造数（幂等）：
--   西安/上海/北京/广州 4 个子公司各下设「服务台」部门，每个部门 2 人（共 8 人）；
--   人力资源中心下设「服务台」部门，4 人。合计 5 个部门、12 人。
-- 口径：
--   1) 12 人全部 2022 年前入职（hire_date 在 2021 年），在职 status=40；
--   2) 姓名用真实中文姓名，登录账号按平台规则=姓名全拼小写（如 赵鹏飞→zhaopengfei），
--      sso_account(source=ehr, status=1) 与 ehr_employee 通过 account_id 关联，
--      data_scope_org_code = 所属部门 org_code；
--   3) 员工档案字段齐全：身份证(带校验位,第17位男奇女偶)、出生日期、民族、婚姻、政治面貌、
--      学历、籍贯(省市区详址)、现居住址、手机号、紧急联系人/电话、邮箱；
--   4) 固定 ID 段：组织 2910000000000000xxx / 账号 7100000000000000xxx /
--      员工 7100000000000010xxx；emp_no A9101~A9112；均为未使用段；
--   5) 每部门首位专员为负责人（leader 姓名 + leader_employee_id）；
--   6) 先备份相关表再 INSERT IGNORE，重复执行不产生重复数据。
-- 执行库：ehr（组织/员工）+ sso_ms（账号），106 MySQL 5.7。中文 SQL --default-character-set=utf8mb4。

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS sso_ms.bak_154_account AS SELECT * FROM sso_ms.sso_account WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_154_org_node AS SELECT * FROM ehr.ehr_org_node WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_154_employee AS SELECT * FROM ehr.ehr_employee WHERE 1 = 0;
INSERT IGNORE INTO sso_ms.bak_154_account SELECT * FROM sso_ms.sso_account WHERE id BETWEEN 7100000000000000000 AND 7100000000000000999;
INSERT IGNORE INTO ehr.bak_154_org_node SELECT * FROM ehr.ehr_org_node WHERE id BETWEEN 2910000000000000000 AND 2910000000000000999;
INSERT IGNORE INTO ehr.bak_154_employee SELECT * FROM ehr.ehr_employee WHERE id BETWEEN 7100000000000010000 AND 7100000000000010999;

-- 目标部门清单（5 个）：父公司/中心 + 编码 + 名称 + 负责人
DROP TEMPORARY TABLE IF EXISTS tmp154_dept;
CREATE TEMPORARY TABLE tmp154_dept (
  seq INT NOT NULL PRIMARY KEY,
  id BIGINT NOT NULL,
  parent_id BIGINT NOT NULL,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  parent_name VARCHAR(128) NOT NULL,
  leader_name VARCHAR(64) NOT NULL,
  leader_employee_id BIGINT NOT NULL
) ENGINE=InnoDB;
INSERT INTO tmp154_dept (seq, id, parent_id, code, name, parent_name, leader_name, leader_employee_id) VALUES
  (1, 2910000000000000001, 2116787732028043266, 'XC000100010009', '服务台', '星辰科技（西安）有限公司', '赵鹏飞', 7100000000000010001),
  (2, 2910000000000000002, 2117997570036772865, 'XC000100060009', '服务台', '星辰科技（上海）有限公司', '孙浩然', 7100000000000010003),
  (3, 2910000000000000003, 2116787732984344578, 'XC000100020009', '服务台', '星辰科技（北京）有限公司', '周明远', 7100000000000010005),
  (4, 2910000000000000004, 2117997702895546370, 'XC000100070009', '服务台', '星辰科技（广州）有限公司', '郑思颖', 7100000000000010007),
  (5, 2910000000000000005, 2117594242719113217, 'XC000100040009', '服务台', '人力资源中心', '冯静怡', 7100000000000010009);

-- 1. 组织节点：depth=3，path=父path/自身id，带负责人
INSERT IGNORE INTO ehr.ehr_org_node
  (id, parent_id, type, code, name, short_name, leader, leader_employee_id, sort, status, depth, path, remark, deleted, created_at, updated_at)
SELECT d.id, d.parent_id, 'DEPARTMENT', d.code, d.name, '服务台', d.leader_name, d.leader_employee_id, 9, 1, 3,
       CONCAT(p.path, '/', d.id), CONCAT(d.parent_name, '下设服务台（造数）'), 0, NOW(), NOW()
FROM tmp154_dept d
JOIN ehr.ehr_org_node p ON p.id = d.parent_id;

-- 2. 人员清单（12 人）：每部门 2 人，人力资源中心服务台 4 人。姓名/账号/档案齐全。
DROP TEMPORARY TABLE IF EXISTS tmp154_emp;
CREATE TEMPORARY TABLE tmp154_emp (
  seq INT NOT NULL PRIMARY KEY,
  account_id BIGINT NOT NULL,
  employee_id BIGINT NOT NULL,
  username VARCHAR(64) NOT NULL,
  name VARCHAR(64) NOT NULL,
  gender TINYINT NOT NULL,
  dept_seq INT NOT NULL,
  emp_no VARCHAR(32) NOT NULL,
  hire_date DATE NOT NULL,
  position VARCHAR(64) NOT NULL,
  mobile VARCHAR(32) NOT NULL,
  id_card VARCHAR(32) NOT NULL,
  birthday DATE NOT NULL,
  nation VARCHAR(32) NOT NULL,
  marital_status VARCHAR(32) NOT NULL,
  political_status VARCHAR(32) NOT NULL,
  education VARCHAR(32) NOT NULL,
  native_place VARCHAR(128) NOT NULL,
  province VARCHAR(64) NOT NULL,
  city VARCHAR(64) NOT NULL,
  district VARCHAR(64) NOT NULL,
  address_detail VARCHAR(256) NOT NULL,
  emergency_contact VARCHAR(64) NOT NULL,
  emergency_phone VARCHAR(32) NOT NULL
) ENGINE=InnoDB;
INSERT INTO tmp154_emp VALUES
  (1,  7100000000000000001, 7100000000000010001, 'zhaopengfei',   '赵鹏飞', 1, 1, 'A9101', '2021-03-15', '服务台专员', '13900010001', '610113198805123110', '1988-05-12', 'han', 'married',   'cpc',         'bachelor', '陕西省西安市雁塔区', '陕西省', '西安市', '雁塔区',   '科技路 88 号 3 栋 2 单元 501',       '赵国强', '13909230101'),
  (2,  7100000000000000002, 7100000000000010002, 'qianyajing',    '钱雅静', 2, 1, 'A9102', '2021-07-01', '服务台专员', '13900010002', '610103199208232281', '1992-08-23', 'han', 'unmarried', 'ccyl',        'master',   '陕西省西安市碑林区', '陕西省', '西安市', '碑林区',   '长安路 126 号 5 栋 1 单元 302',      '钱卫东', '13909230102'),
  (3,  7100000000000000003, 7100000000000010003, 'sunhaoran',     '孙浩然', 1, 2, 'A9103', '2021-02-20', '服务台专员', '13900010003', '310115198711055171', '1987-11-05', 'han', 'married',   'masses',      'bachelor', '上海市浦东新区',     '上海市', '上海市', '浦东新区', '张江路 66 号 2 栋 902',             '孙丽娟', '13602150103'),
  (4,  7100000000000000004, 7100000000000010004, 'lixinyi',       '李欣怡', 2, 2, 'A9104', '2021-09-10', '服务台专员', '13900010004', '310104199403182465', '1994-03-18', 'han', 'unmarried', 'nonpartisan', 'master',   '上海市徐汇区',       '上海市', '上海市', '徐汇区',   '漕溪北路 38 号 8 栋 601',            '李建国', '13602150104'),
  (5,  7100000000000000005, 7100000000000010005, 'zhoumingyuan',  '周明远', 1, 3, 'A9105', '2021-04-12', '服务台专员', '13900010005', '110105198906307332', '1989-06-30', 'han', 'married',   'cpc',         'doctor',   '北京市朝阳区',       '北京市', '北京市', '朝阳区',   '望京街 15 号 4 栋 1102',             '周秀英', '13501050105'),
  (6,  7100000000000000006, 7100000000000010006, 'wuyutong',      '吴雨桐', 2, 3, 'A9106', '2021-11-08', '服务台专员', '13900010006', '110108199309143521', '1993-09-14', 'han', 'unmarried', 'ccyl',        'bachelor', '北京市海淀区',       '北京市', '北京市', '海淀区',   '中关村大街 27 号 6 栋 703',          '吴志强', '13501050106'),
  (7,  7100000000000000007, 7100000000000010007, 'zhensiying',    '郑思颖', 2, 4, 'A9107', '2021-05-17', '服务台专员', '13900010007', '440106199104272841', '1991-04-27', 'han', 'married',   'masses',      'college',  '广东省广州市天河区', '广东省', '广州市', '天河区',   '珠江新城华夏路 10 号 18 栋 1201',    '郑文彬', '13702070107'),
  (8,  7100000000000000008, 7100000000000010008, 'wangjunjie',    '王俊杰', 1, 4, 'A9108', '2021-08-23', '服务台专员', '13900010008', '440104198612094175', '1986-12-09', 'han', 'married',   'dpa',         'senior',   '广东省广州市越秀区', '广东省', '广州市', '越秀区',   '东风中路 318 号 2 栋 504',           '王美玲', '13702070108'),
  (9,  7100000000000000009, 7100000000000010009, 'fengjingyi',    '冯静怡', 2, 5, 'A9109', '2021-01-11', '服务台专员', '13900010009', '610104199007212643', '1990-07-21', 'han', 'unmarried', 'ccyl',        'bachelor', '陕西省西安市莲湖区', '陕西省', '西安市', '莲湖区',   '北大街 128 号 7 栋 3 单元 402',      '冯国栋', '13909230109'),
  (10, 7100000000000000010, 7100000000000010010, 'chenzhiqiang',  '陈志强', 1, 5, 'A9110', '2021-06-21', '服务台专员', '13900010010', '610102198510165197', '1985-10-16', 'han', 'married',   'cpc',         'master',   '陕西省西安市新城区', '陕西省', '西安市', '新城区',   '长乐中路 66 号 9 栋 2 单元 801',    '陈淑芬', '13909230110'),
  (11, 7100000000000000011, 7100000000000010011, 'chuxiaofeng',   '褚晓峰', 1, 5, 'A9111', '2021-10-18', '服务台专员', '13900010011', '610402198802084715', '1988-02-08', 'han', 'divorced',  'masses',      'bachelor', '陕西省咸阳市秦都区', '陕西省', '咸阳市', '秦都区',   '人民中路 36 号 3 栋 602',            '褚丽萍', '13909100111'),
  (12, 7100000000000000012, 7100000000000010012, 'weianran',      '卫安然', 2, 5, 'A9112', '2021-12-06', '服务台专员', '13900010012', '610302199505251926', '1995-05-25', 'han', 'unmarried', 'nonpartisan', 'college',  '陕西省宝鸡市渭滨区', '陕西省', '宝鸡市', '渭滨区',   '高新大道 20 号 5 栋 1 单元 301',    '卫东平', '13909170112');

-- 2.1 sso_account：bcrypt 复用现有 ehr 账号的密码 hash（统一初始密码）
INSERT IGNORE INTO sso_ms.sso_account
  (id, username, nickname, password_hash, status, source, pwd_reset_required, login_fail_count,
   data_scope_org_code, created_at, updated_at, deleted)
SELECT e.account_id, e.username, e.name,
       (SELECT password_hash FROM sso_ms.sso_account WHERE username = 'liguixia' AND deleted = 0 LIMIT 1),
       1, 'ehr', 0, 0, d.code, NOW(), NOW(), 0
FROM tmp154_emp e
JOIN tmp154_dept d ON d.seq = e.dept_seq;

-- 2.2 ehr_employee：关联账号、部门、档案齐全、2022 年前入职、在职
INSERT IGNORE INTO ehr.ehr_employee
  (id, emp_no, name, gender, mobile, email, native_place, native_province, native_city, native_district,
   native_detail, id_card, birthday, nation, marital_status, political_status, education,
   emergency_contact, emergency_phone, current_address,
   org_id, org_code, position, hire_date, status, account_id, account_username, remark,
   deleted, created_at, updated_at, onboard_step, regularize_status, probation_months, source,
   seniority_start_date, seniority_years, first_work_date)
SELECT e.employee_id, e.emp_no, e.name, e.gender, e.mobile,
       CONCAT(e.username, '@polaris.cn'), e.native_place, e.province, e.city, e.district, e.address_detail,
       e.id_card, e.birthday, e.nation, e.marital_status, e.political_status, e.education,
       e.emergency_contact, e.emergency_phone,
       CONCAT(e.province, e.city, e.district, e.address_detail),
       d.id, d.code, e.position, e.hire_date, 40, e.account_id, e.username,
       CONCAT(d.parent_name, '服务台人员（造数）'), 0, NOW(), NOW(),
       4, 3, 3, 'MANUAL', e.hire_date,
       ROUND(DATEDIFF('2026-12-01', e.hire_date) / 365, 1), e.hire_date
FROM tmp154_emp e
JOIN tmp154_dept d ON d.seq = e.dept_seq;

-- 3. 编制人数 headcount（编制数口径，非在职数）：新部门=实际人数，父级/集团在原有编制上 +12。
--    与 159-seed-service-desk-headcount.sql 同口径；从头执行本脚本时无需再跑 159。
UPDATE ehr.ehr_org_node
SET headcount = CASE id
    WHEN 2910000000000000001 THEN 2
    WHEN 2910000000000000002 THEN 2
    WHEN 2910000000000000003 THEN 2
    WHEN 2910000000000000004 THEN 2
    WHEN 2910000000000000005 THEN 4
    WHEN 2116787732028043266 THEN 52
    WHEN 2117997570036772865 THEN 52
    WHEN 2116787732984344578 THEN 52
    WHEN 2117997702895546370 THEN 52
    WHEN 2117594242719113217 THEN 24
    WHEN 2116787731965128706 THEN 312
  END,
  updated_at = NOW()
WHERE id IN (
  2910000000000000001, 2910000000000000002, 2910000000000000003, 2910000000000000004, 2910000000000000005,
  2116787732028043266, 2117997570036772865, 2116787732984344578, 2117997702895546370, 2117594242719113217,
  2116787731965128706
) AND deleted = 0;

SELECT 'dept' label, COUNT(*) cnt FROM ehr.ehr_org_node WHERE id BETWEEN 2910000000000000000 AND 2910000000000000999 AND deleted = 0;
SELECT 'employee' label, COUNT(*) cnt FROM ehr.ehr_employee WHERE id BETWEEN 7100000000000010000 AND 7100000000000010999 AND deleted = 0;
SELECT 'account' label, COUNT(*) cnt FROM sso_ms.sso_account WHERE id BETWEEN 7100000000000000000 AND 7100000000000000999 AND deleted = 0;
SELECT 'result' label, 'PROD-OK' cnt;
