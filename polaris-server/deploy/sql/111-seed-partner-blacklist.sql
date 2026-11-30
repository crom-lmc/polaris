-- ============================================================
-- 111 造数：供应商黑名单 22 条（永久 / 1 年 / 6 个月 / 3 个月）
-- 口径：
--   1. 起始日期分布在 2024-12 ~ 2026-10（近两年），共 22 家不同供应商；
--   2. 永久 6 条；1 年 5 条；6 个月 5 条；3 个月 6 条；
--   3. 按日期拉黑且结束日期已早于今天的，状态置 RELEASED（期限届满自动解除），
--      并补一条已通过的移出审批；其余状态 ACTIVE；
--   4. 每条都有移入审批单（已通过）+ 2 步审批任务 + 附件元数据；
--   5. 固定 ID 段 + INSERT IGNORE，可重复执行；单号 HMD-YYYY-NNNNNN 续号。
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本（106 上执行）
-- ============================================================
SET NAMES utf8mb4;

START TRANSACTION;

-- ============ 0. 备份 ============
DROP TABLE IF EXISTS settings.bak_111_cfg_code_rule;
CREATE TABLE settings.bak_111_cfg_code_rule AS
SELECT * FROM settings.cfg_code_rule WHERE id = 11420;

DROP TABLE IF EXISTS polaris_contract.bak_111_partner_blacklist;
CREATE TABLE polaris_contract.bak_111_partner_blacklist AS
SELECT * FROM polaris_contract.contract_partner_blacklist;

-- ============ 1. 造数清单 ============
DROP TABLE IF EXISTS settings.seed_111_blacklist;
CREATE TABLE settings.seed_111_blacklist (
  n INT NOT NULL PRIMARY KEY,
  blacklist_id BIGINT NOT NULL,
  no VARCHAR(32) NOT NULL,
  partner_code VARCHAR(64) NOT NULL,
  partner_name VARCHAR(200) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  permanent TINYINT NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NULL,
  status VARCHAR(24) NOT NULL,
  file_id BIGINT NOT NULL,
  appr_id BIGINT NOT NULL,
  appr_no VARCHAR(40) NOT NULL,
  release_appr_id BIGINT NULL,
  release_appr_no VARCHAR(40) NULL,
  created_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO settings.seed_111_blacklist
 (n, blacklist_id, no, partner_code, partner_name, reason, permanent, start_date, end_date, status,
  file_id, appr_id, appr_no, release_appr_id, release_appr_no, created_at)
SELECT n,
       3300000000000000000 + n,
       CONCAT('HMD-', YEAR(start_date), '-', LPAD(n, 6, '0')),
       partner_code, partner_name, reason, permanent, start_date, end_date,
       CASE WHEN permanent = 1 OR end_date >= CURDATE() THEN 'ACTIVE' ELSE 'RELEASED' END,
       4900000000000000000 + n,
       3100000000000001000 + n,
       CONCAT('SP-', DATE_FORMAT(start_date, '%Y%m%d'), '-', LPAD(1000 + n, 6, '0')),
       CASE WHEN permanent = 0 AND end_date < CURDATE() THEN 3100000000000002000 + n ELSE NULL END,
       CASE WHEN permanent = 0 AND end_date < CURDATE()
            THEN CONCAT('SP-', DATE_FORMAT(end_date, '%Y%m%d'), '-SC-', LPAD(2000 + n, 6, '0')) ELSE NULL END,
       TIMESTAMP(start_date, '10:00:00')
FROM (
  SELECT 1 AS n, 'GYS-2026-000332' partner_code, '青岛海拓机房工程有限公司' partner_name,
         '多次交付机房设备出现批次性质量问题，整改后仍不达标' reason, 1 permanent, '2024-12-06' start_date, NULL end_date
  UNION ALL SELECT 2, 'GYS-2026-000331', '杭州钱塘核心部件有限公司', '核心部件供货资质材料造假', 1, '2025-01-17', NULL
  UNION ALL SELECT 3, 'GYS-2026-000330', '天津滨海智安科技有限公司', '安规检测报告过期且拒绝补交', 1, '2025-03-21', NULL
  UNION ALL SELECT 4, 'GYS-2026-000329', '南京苏科打印设备有限公司', '售后响应严重超时，影响多地项目交付', 1, '2025-06-11', NULL
  UNION ALL SELECT 5, 'GYS-2026-000328', '武汉云图信息技术有限公司', '商业贿赂线索核查属实', 1, '2025-10-02', NULL
  UNION ALL SELECT 6, 'GYS-2026-000327', '成都蓉芯存储技术有限公司', '存储批次一致性事故后拒不赔付', 1, '2026-02-19', NULL

  UNION ALL SELECT 7, 'GYS-2026-000326', '广州视界光影科技有限公司', '批采价格显著高于市场公允价', 0, '2024-12-15', '2025-12-15'
  UNION ALL SELECT 8, 'GYS-2026-000325', '苏州华辰网络系统有限公司', '网络设备频繁返修', 0, '2025-02-10', '2026-02-10'
  UNION ALL SELECT 9, 'GYS-2026-000324', '深圳智联终端设备有限公司', '终端交付延期累计超过 60 天', 0, '2025-04-20', '2026-04-20'
  UNION ALL SELECT 10, 'GYS-2026-000323', '上海澜图显示技术有限公司', '显示屏色差投诉集中', 0, '2025-12-05', '2026-12-05'
  UNION ALL SELECT 11, 'GYS-2026-000322', '北京中电华创计算技术有限公司', '关键部件以次充好', 0, '2026-06-12', '2027-06-12'

  UNION ALL SELECT 12, 'GYS-2026-000321', '西安秦芯服务器科技有限公司', '服务器交付批次存在稳定性缺陷', 0, '2025-01-18', '2025-07-18'
  UNION ALL SELECT 13, 'GYS-2026-000310', '天津海拓机房设备有限公司', '机房配套施工延期', 0, '2025-08-22', '2026-02-22'
  UNION ALL SELECT 14, 'GYS-2026-000309', '南京智算服务器有限公司', '算力设备参数与投标承诺不符', 0, '2026-02-14', '2026-08-14'
  UNION ALL SELECT 15, 'GYS-2026-000308', '武汉光谷硬件集成有限公司', '集成实施多次返工', 0, '2026-06-03', '2026-12-03'
  UNION ALL SELECT 16, 'GYS-2026-000307', '苏州云联信息技术有限公司', '维保服务未按合同履约', 0, '2026-09-08', '2027-03-08'

  UNION ALL SELECT 17, 'GYS-2026-000306', '成都恒电电源科技有限公司', '电源模块批次抽检不合格', 0, '2025-05-11', '2025-08-11'
  UNION ALL SELECT 18, 'GYS-2026-000305', '广州安视安防设备有限公司', '安防设备资质被暂停', 0, '2025-10-20', '2026-01-20'
  UNION ALL SELECT 19, 'GYS-2026-000304', '上海锐驰外设科技有限公司', '外设批量故障率高', 0, '2026-03-02', '2026-06-02'
  UNION ALL SELECT 20, 'GYS-2026-000303', '北京北辰存储技术有限公司', '存储设备数据安全事件', 0, '2026-07-15', '2026-10-15'
  UNION ALL SELECT 21, 'GYS-2026-000302', '深圳联创网络科技有限公司', '网络设备频繁断线', 0, '2026-09-21', '2026-12-21'
  UNION ALL SELECT 22, 'GYS-2026-000301', '西安华芯计算机设备有限公司', '整机烧机测试未通过', 0, '2026-10-25', '2027-01-25'
) v
WHERE NOT EXISTS (SELECT 1 FROM settings.seed_111_blacklist s WHERE s.n = v.n);

-- ============ 2. 黑名单主表 ============
INSERT IGNORE INTO polaris_contract.contract_partner_blacklist
 (`id`,`no`,`partner_code`,`partner_name`,`reason`,`permanent`,`start_date`,`end_date`,`status`,
  `dept`,`org_code`,`applicant_id`,`applicant_name`,`file_ids`,`release_reason`,
  `release_applicant_id`,`release_applicant_name`,`released_at`,`created_at`,`updated_at`,`deleted`)
SELECT s.blacklist_id, s.no, s.partner_code, s.partner_name, s.reason, s.permanent, s.start_date, s.end_date,
       s.status, p.org_code, p.org_code,
       2500000000000000000 + s.n, a.nickname, CAST(s.file_id AS CHAR),
       CASE WHEN s.status = 'RELEASED' THEN '拉黑期限届满，按原审批约定自动解除' ELSE '' END,
       CASE WHEN s.status = 'RELEASED' THEN 2500000000000000000 + s.n ELSE NULL END,
       CASE WHEN s.status = 'RELEASED' THEN a.nickname ELSE '' END,
       CASE WHEN s.status = 'RELEASED' THEN TIMESTAMP(s.end_date, '10:00:00') ELSE NULL END,
       s.created_at, s.created_at, 0
FROM settings.seed_111_blacklist s
JOIN polaris_contract.contract_partner p ON p.code = s.partner_code AND p.deleted = 0
JOIN sso_ms.sso_account a ON a.id = 2500000000000000000 + s.n AND a.deleted = 0;

-- ============ 3. 附件元数据 ============
INSERT IGNORE INTO polaris_file.file_object
 (`id`,`biz_type`,`visibility`,`original_name`,`content_type`,`size`,`sha256`,`storage_path`,
  `owner_type`,`owner_id`,`uploader_id`,`status`,`created_at`)
SELECT s.file_id, 'contract_attachment', 'PRIVATE', CONCAT('供应商黑名单-', s.no, '.pdf'),
       'application/pdf', 803,
       'bdd686ee1c18cf823784d4c1d11c5e82a3a1e00884f006f4e6fd248dec418d3f',
       'seed-templates/contract_header_purchase.pdf', 'CONTRACT_PARTNER_BLACKLIST',
       CAST(s.blacklist_id AS CHAR), 0, 'NORMAL', s.created_at
FROM settings.seed_111_blacklist s;

-- ============ 4. 审批快照（复用合同审批快照口径） ============
SET @seed_111_snapshot = (SELECT snapshot FROM settings.appr_instance WHERE id = 2800000000000000101);

-- ============ 5. 移入审批单（全部已通过） ============
INSERT IGNORE INTO settings.appr_instance
 (`id`,`template_id`,`template_code`,`template_version`,`biz_type`,`biz_name`,
  `biz_id`,`biz_no`,`appr_no`,`title`,`applicant_id`,`applicant_name`,`org_path`,
  `form_data`,`snapshot`,`table_bindings`,`page_version`,
  `status`,`current_step`,`total_step`,`callback_status`,
  `finished_at`,`deleted`,`created_at`,`updated_at`,`urge_count`,`last_urge_at`)
SELECT s.appr_id, 9031, 'contract_partner_blacklist_default', 1,
       'contract.partner.blacklist', '供应商黑名单移入',
       CAST(s.blacklist_id AS CHAR), s.no, s.appr_no,
       CONCAT('供应商黑名单移入 ', s.no, ' ', s.partner_name),
       2500000000000000000 + s.n, a.nickname, p.org_code,
       JSON_OBJECT(
         'blacklistId', CAST(s.blacklist_id AS CHAR), 'no', s.no,
         'partnerCode', s.partner_code, 'partnerName', s.partner_name,
         'reason', s.reason, 'permanent', IF(s.permanent = 1, '永久', '按日期'),
         'startDate', s.start_date, 'endDate', IFNULL(s.end_date, '永久'),
         'dept', p.org_code, 'applicant', a.nickname, 'fileIds', CAST(s.file_id AS CHAR),
         'activeContractCount',
           (SELECT COUNT(*) FROM polaris_contract.contract_header h
             WHERE h.partner_code = s.partner_code AND h.deleted = 0
               AND h.status IN ('EFFECTIVE','EXECUTING')),
         'submitter', a.nickname
       ),
       @seed_111_snapshot, NULL, NULL,
       1, 2, 2, 2,
       TIMESTAMP(DATE_ADD(s.start_date, INTERVAL 1 DAY), '10:00:00'),
       0, s.created_at, s.created_at, 0, NULL
FROM settings.seed_111_blacklist s
JOIN polaris_contract.contract_partner p ON p.code = s.partner_code AND p.deleted = 0
JOIN sso_ms.sso_account a ON a.id = 2500000000000000000 + s.n AND a.deleted = 0;

-- ============ 6. 移入审批任务（部门负责人 → 财务中心负责人） ============
INSERT IGNORE INTO settings.appr_task
 (`id`,`instance_id`,`step_seq`,`step_name`,`node_id`,`node_seq`,`node_name`,
  `approver_id`,`approver_name`,`approver_source`,`delegate_owner_id`,`delegate_owner_name`,
  `task_kind`,`status`,`approve_mode`,`seq_in_node`,`opinion`,`acted_at`,`due_at`,
  `deleted`,`created_at`,`updated_at`,`parent_node_id`,`branch_path`,`depth`)
SELECT 3200000000000005000 + s.n * 10 + t.step_seq,
       s.appr_id, t.step_seq, t.step_name, t.node_id, t.node_seq, t.node_name,
       t.approver_id, t.approver_name, 'USER', NULL, NULL,
       'APPROVE', 1, 'ANY', 1, '同意',
       TIMESTAMP(DATE_ADD(s.start_date, INTERVAL 1 DAY), '10:00:00'), NULL,
       0, s.created_at, s.created_at, NULL, '', 0
FROM settings.seed_111_blacklist s
JOIN (
  SELECT 1 step_seq, '部门审批' step_name, 9311 node_id, 1 node_seq, '部门负责人' node_name,
         2500000000000000001 approver_id, '吴刚娜' approver_name
  UNION ALL
  SELECT 2, '财务中心审批', 9312, 2, '财务中心负责人',
         2500000000000000002, '曹涛明'
) t ON 1 = 1;

-- ============ 7. 已到期记录的移出审批单（已通过） ============
INSERT IGNORE INTO settings.appr_instance
 (`id`,`template_id`,`template_code`,`template_version`,`biz_type`,`biz_name`,
  `biz_id`,`biz_no`,`appr_no`,`title`,`applicant_id`,`applicant_name`,`org_path`,
  `form_data`,`snapshot`,`table_bindings`,`page_version`,
  `status`,`current_step`,`total_step`,`callback_status`,
  `finished_at`,`deleted`,`created_at`,`updated_at`,`urge_count`,`last_urge_at`)
SELECT s.release_appr_id, 9032, 'contract_partner_blacklist_release_default', 1,
       'contract.partner.blacklist.release', '供应商黑名单移出',
       CAST(s.blacklist_id AS CHAR), CONCAT(s.no, '-SC'), s.release_appr_no,
       CONCAT('供应商黑名单移出 ', s.no, ' ', s.partner_name),
       2500000000000000000 + s.n, a.nickname, p.org_code,
       JSON_OBJECT(
         'blacklistId', CAST(s.blacklist_id AS CHAR), 'no', s.no,
         'partnerCode', s.partner_code, 'partnerName', s.partner_name,
         'reason', s.reason, 'permanent', '按日期',
         'startDate', s.start_date, 'endDate', s.end_date,
         'dept', p.org_code, 'applicant', a.nickname, 'fileIds', CAST(s.file_id AS CHAR),
         'activeContractCount',
           (SELECT COUNT(*) FROM polaris_contract.contract_header h
             WHERE h.partner_code = s.partner_code AND h.deleted = 0
               AND h.status IN ('EFFECTIVE','EXECUTING')),
         'releaseReason', '拉黑期限届满，按原审批约定自动解除'
       ),
       @seed_111_snapshot, NULL, NULL,
       1, 2, 2, 2,
       TIMESTAMP(DATE_ADD(s.end_date, INTERVAL 1 DAY), '10:00:00'),
       0, s.created_at, s.created_at, 0, NULL
FROM settings.seed_111_blacklist s
JOIN polaris_contract.contract_partner p ON p.code = s.partner_code AND p.deleted = 0
JOIN sso_ms.sso_account a ON a.id = 2500000000000000000 + s.n AND a.deleted = 0
WHERE s.release_appr_id IS NOT NULL;

-- ============ 8. 移出审批任务 ============
INSERT IGNORE INTO settings.appr_task
 (`id`,`instance_id`,`step_seq`,`step_name`,`node_id`,`node_seq`,`node_name`,
  `approver_id`,`approver_name`,`approver_source`,`delegate_owner_id`,`delegate_owner_name`,
  `task_kind`,`status`,`approve_mode`,`seq_in_node`,`opinion`,`acted_at`,`due_at`,
  `deleted`,`created_at`,`updated_at`,`parent_node_id`,`branch_path`,`depth`)
SELECT 3200000000000007000 + s.n * 10 + t.step_seq,
       s.release_appr_id, t.step_seq, t.step_name, t.node_id, t.node_seq, t.node_name,
       t.approver_id, t.approver_name, 'USER', NULL, NULL,
       'APPROVE', 1, 'ANY', 1, '同意',
       TIMESTAMP(DATE_ADD(s.end_date, INTERVAL 1 DAY), '10:00:00'), NULL,
       0, s.created_at, s.created_at, NULL, '', 0
FROM settings.seed_111_blacklist s
JOIN (
  SELECT 1 step_seq, '部门审批' step_name, 9313 node_id, 1 node_seq, '部门负责人' node_name,
         2500000000000000001 approver_id, '吴刚娜' approver_name
  UNION ALL
  SELECT 2, '财务中心审批', 9314, 2, '财务中心负责人',
         2500000000000000002, '曹涛明'
) t ON 1 = 1
WHERE s.release_appr_id IS NOT NULL;

-- ============ 9. 单号续号 ============
UPDATE settings.cfg_code_rule SET last_no = GREATEST(last_no, 22), updated_at = NOW()
WHERE id = 11420 AND deleted = 0;

COMMIT;

-- ============ 复核 ============
SELECT 'blacklist_total' item, COUNT(*) n FROM polaris_contract.contract_partner_blacklist WHERE deleted = 0;
SELECT status, permanent, COUNT(*) c, MIN(start_date), MAX(start_date)
FROM polaris_contract.contract_partner_blacklist WHERE deleted = 0
GROUP BY status, permanent ORDER BY status, permanent;
SELECT 'no_file' item, COUNT(*) n
FROM polaris_contract.contract_partner_blacklist b
WHERE b.deleted = 0 AND (b.file_ids IS NULL OR b.file_ids = '');
SELECT 'no_move_appr' item, COUNT(*) n
FROM polaris_contract.contract_partner_blacklist b
WHERE b.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM settings.appr_instance a
                   WHERE a.biz_id = CAST(b.id AS CHAR)
                     AND a.biz_type = 'contract.partner.blacklist' AND a.deleted = 0);
SELECT 'released_no_release_appr' item, COUNT(*) n
FROM polaris_contract.contract_partner_blacklist b
WHERE b.deleted = 0 AND b.status = 'RELEASED'
  AND NOT EXISTS (SELECT 1 FROM settings.appr_instance a
                   WHERE a.biz_id = CAST(b.id AS CHAR)
                     AND a.biz_type = 'contract.partner.blacklist.release' AND a.deleted = 0);
SELECT 'unclosed_appr' item, COUNT(*) n
FROM settings.appr_instance a
WHERE a.deleted = 0 AND a.biz_type LIKE 'contract.partner.blacklist%'
  AND (a.status <> 1 OR a.callback_status <> 2);
