-- 158-seed-service-desk-profile-refresh.sql
-- 重造服务台 12 人姓名/账号/档案 + 5 部门负责人（幂等）。
-- 背景：154 段初版用「赵服务」等占位名、servicexian01 等随意账号、档案字段大量为空；
--       本脚本按平台规则重造——姓名用真实中文姓名，登录账号=姓名全拼小写（如 赵鹏飞→zhaopengfei），
--       档案补齐身份证(带校验位)/出生日期/民族/婚姻/政治面貌/学历/籍贯省市区详址/现住址/手机/紧急联系人。
--       154 源脚本已同步重写，从头执行无需本脚本。
-- 幂等：全部按固定员工/账号/组织 ID 的 UPDATE；先备份；重复执行结果一致。
-- 执行库：ehr + sso_ms，106 MySQL 5.7。中文 SQL --default-character-set=utf8mb4。

SET NAMES utf8mb4;
USE ehr;

CREATE TABLE IF NOT EXISTS bak_158_employee AS SELECT * FROM ehr_employee WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS bak_158_org_node AS SELECT * FROM ehr_org_node WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS sso_ms.bak_158_account AS SELECT * FROM sso_ms.sso_account WHERE 1 = 0;
INSERT IGNORE INTO bak_158_employee SELECT * FROM ehr_employee WHERE id BETWEEN 7100000000000010000 AND 7100000000000010999;
INSERT IGNORE INTO bak_158_org_node SELECT * FROM ehr_org_node WHERE id BETWEEN 2910000000000000000 AND 2910000000000000999;
INSERT IGNORE INTO sso_ms.bak_158_account SELECT * FROM sso_ms.sso_account WHERE id BETWEEN 7100000000000000000 AND 7100000000000000999;

-- 目标 12 人档案（employee_id / account_id / 姓名 / 账号全拼 / 性别 / 手机 / 身份证 / 生日 / 民族 / 婚姻 / 政治 / 学历 / 籍贯 / 省 / 市 / 区 / 详址 / 紧急联系人 / 紧急电话）
DROP TEMPORARY TABLE IF EXISTS tmp158_emp;
CREATE TEMPORARY TABLE tmp158_emp (
  employee_id BIGINT NOT NULL PRIMARY KEY,
  account_id BIGINT NOT NULL,
  name VARCHAR(64) NOT NULL,
  username VARCHAR(64) NOT NULL,
  gender TINYINT NOT NULL,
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
INSERT INTO tmp158_emp VALUES
  (7100000000000010001, 7100000000000000001, '赵鹏飞', 'zhaopengfei',  1, '13900010001', '610113198805123110', '1988-05-12', 'han', 'married',   'cpc',         'bachelor', '陕西省西安市雁塔区', '陕西省', '西安市', '雁塔区',   '科技路 88 号 3 栋 2 单元 501',    '赵国强', '13909230101'),
  (7100000000000010002, 7100000000000000002, '钱雅静', 'qianyajing',   2, '13900010002', '610103199208232281', '1992-08-23', 'han', 'unmarried', 'ccyl',        'master',   '陕西省西安市碑林区', '陕西省', '西安市', '碑林区',   '长安路 126 号 5 栋 1 单元 302',   '钱卫东', '13909230102'),
  (7100000000000010003, 7100000000000000003, '孙浩然', 'sunhaoran',    1, '13900010003', '310115198711055171', '1987-11-05', 'han', 'married',   'masses',      'bachelor', '上海市浦东新区',     '上海市', '上海市', '浦东新区', '张江路 66 号 2 栋 902',          '孙丽娟', '13602150103'),
  (7100000000000010004, 7100000000000000004, '李欣怡', 'lixinyi',      2, '13900010004', '310104199403182465', '1994-03-18', 'han', 'unmarried', 'nonpartisan', 'master',   '上海市徐汇区',       '上海市', '上海市', '徐汇区',   '漕溪北路 38 号 8 栋 601',         '李建国', '13602150104'),
  (7100000000000010005, 7100000000000000005, '周明远', 'zhoumingyuan', 1, '13900010005', '110105198906307332', '1989-06-30', 'han', 'married',   'cpc',         'doctor',   '北京市朝阳区',       '北京市', '北京市', '朝阳区',   '望京街 15 号 4 栋 1102',          '周秀英', '13501050105'),
  (7100000000000010006, 7100000000000000006, '吴雨桐', 'wuyutong',     2, '13900010006', '110108199309143521', '1993-09-14', 'han', 'unmarried', 'ccyl',        'bachelor', '北京市海淀区',       '北京市', '北京市', '海淀区',   '中关村大街 27 号 6 栋 703',       '吴志强', '13501050106'),
  (7100000000000010007, 7100000000000000007, '郑思颖', 'zhensiying',   2, '13900010007', '440106199104272841', '1991-04-27', 'han', 'married',   'masses',      'college',  '广东省广州市天河区', '广东省', '广州市', '天河区',   '珠江新城华夏路 10 号 18 栋 1201', '郑文彬', '13702070107'),
  (7100000000000010008, 7100000000000000008, '王俊杰', 'wangjunjie',   1, '13900010008', '440104198612094175', '1986-12-09', 'han', 'married',   'dpa',         'senior',   '广东省广州市越秀区', '广东省', '广州市', '越秀区',   '东风中路 318 号 2 栋 504',        '王美玲', '13702070108'),
  (7100000000000010009, 7100000000000000009, '冯静怡', 'fengjingyi',   2, '13900010009', '610104199007212643', '1990-07-21', 'han', 'unmarried', 'ccyl',        'bachelor', '陕西省西安市莲湖区', '陕西省', '西安市', '莲湖区',   '北大街 128 号 7 栋 3 单元 402',   '冯国栋', '13909230109'),
  (7100000000000010010, 7100000000000000010, '陈志强', 'chenzhiqiang', 1, '13900010010', '610102198510165197', '1985-10-16', 'han', 'married',   'cpc',         'master',   '陕西省西安市新城区', '陕西省', '西安市', '新城区',   '长乐中路 66 号 9 栋 2 单元 801',  '陈淑芬', '13909230110'),
  (7100000000000010011, 7100000000000000011, '褚晓峰', 'chuxiaofeng',  1, '13900010011', '610402198802084715', '1988-02-08', 'han', 'divorced',  'masses',      'bachelor', '陕西省咸阳市秦都区', '陕西省', '咸阳市', '秦都区',   '人民中路 36 号 3 栋 602',         '褚丽萍', '13909100111'),
  (7100000000000010012, 7100000000000000012, '卫安然', 'weianran',     2, '13900010012', '610302199505251926', '1995-05-25', 'han', 'unmarried', 'nonpartisan', 'college',  '陕西省宝鸡市渭滨区', '陕西省', '宝鸡市', '渭滨区',   '高新大道 20 号 5 栋 1 单元 301',  '卫东平', '13909170112');

-- 1. 更新 ehr_employee：姓名/账号/档案齐全
UPDATE ehr_employee e
JOIN tmp158_emp t ON t.employee_id = e.id
SET e.name = t.name,
    e.account_username = t.username,
    e.gender = t.gender,
    e.mobile = t.mobile,
    e.email = CONCAT(t.username, '@polaris.cn'),
    e.native_place = t.native_place,
    e.native_province = t.province,
    e.native_city = t.city,
    e.native_district = t.district,
    e.native_detail = t.address_detail,
    e.id_card = t.id_card,
    e.birthday = t.birthday,
    e.nation = t.nation,
    e.marital_status = t.marital_status,
    e.political_status = t.political_status,
    e.education = t.education,
    e.emergency_contact = t.emergency_contact,
    e.emergency_phone = t.emergency_phone,
    e.current_address = CONCAT(t.province, t.city, t.district, t.address_detail),
    e.updated_at = NOW()
WHERE e.deleted = 0;

-- 2. 更新 sso_account：登录账号=姓名全拼，昵称=姓名
UPDATE sso_ms.sso_account a
JOIN tmp158_emp t ON t.account_id = a.id
SET a.username = t.username,
    a.nickname = t.name,
    a.updated_at = NOW()
WHERE a.deleted = 0;

-- 3. 更新 5 个部门负责人姓名（employee_id 不变）
UPDATE ehr_org_node n
JOIN tmp158_emp t ON t.employee_id = n.leader_employee_id
SET n.leader = t.name,
    n.updated_at = NOW()
WHERE n.id BETWEEN 2910000000000000000 AND 2910000000000000999
  AND n.deleted = 0
  AND IFNULL(n.leader, '') <> t.name;

SELECT 'emp_updated' label, COUNT(*) cnt FROM ehr_employee e JOIN tmp158_emp t ON t.employee_id=e.id WHERE e.name=t.name AND e.account_username=t.username AND e.id_card=t.id_card;
SELECT 'acct_updated' label, COUNT(*) cnt FROM sso_ms.sso_account a JOIN tmp158_emp t ON t.account_id=a.id WHERE a.username=t.username AND a.nickname=t.name;
SELECT 'leader_updated' label, COUNT(*) cnt FROM ehr_org_node n JOIN tmp158_emp t ON t.employee_id=n.leader_employee_id WHERE n.id BETWEEN 2910000000000000000 AND 2910000000000000999 AND n.leader=t.name AND n.deleted=0;
SELECT 'result' label, 'PROD-OK' cnt;
