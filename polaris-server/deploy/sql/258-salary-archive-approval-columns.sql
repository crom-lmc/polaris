-- 258 薪资档案审批：表结构扩展（2026-12-13）
-- 需求：薪资档案不可删除；新建/变更须审批（档案人部门主管 → 人力资源中心负责人），
--   审批通过后档案锁定不可直接编辑，只能走变更；变更同样两级审批，通过后覆盖正式列。
-- 口径：approval_status 与 status（在职/离职生命周期）相互独立。
--   DRAFT 草稿 / APPROVING 审批中 / EFFECTIVE 已生效（锁定编辑）/ REJECTED 已驳回
--   pending_json 存待生效变更快照（JSON：五项薪资 + 工资卡 + 生效日期），审批通过后覆盖正式列并清空。
-- 幂等：列用 information_schema 判断后 ALTER；存量档案回填 EFFECTIVE（视为已核定基线）；执行库 ehr。

USE ehr;

-- 1) 备份（建表即带数据，IF NOT EXISTS 保证重跑无副作用；必须在加列前执行，快照保留旧结构）
CREATE TABLE IF NOT EXISTS `ehr_salary_archive_bak_20261213` AS SELECT * FROM `ehr_salary_archive`;

-- 2) 加列（幂等）
SET @db := DATABASE();

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'ehr_salary_archive' AND COLUMN_NAME = 'approval_status');
SET @s = IF(@c = 0,
  'ALTER TABLE `ehr_salary_archive` ADD COLUMN `approval_status` varchar(16) NOT NULL DEFAULT ''DRAFT'' COMMENT ''审批状态 DRAFT/APPROVING/EFFECTIVE/REJECTED'' AFTER `status`',
  'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'ehr_salary_archive' AND COLUMN_NAME = 'applicant_id');
SET @s = IF(@c = 0,
  'ALTER TABLE `ehr_salary_archive` ADD COLUMN `applicant_id` bigint(20) DEFAULT NULL COMMENT ''制单人账号ID'' AFTER `approval_status`',
  'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'ehr_salary_archive' AND COLUMN_NAME = 'applicant_name');
SET @s = IF(@c = 0,
  'ALTER TABLE `ehr_salary_archive` ADD COLUMN `applicant_name` varchar(64) DEFAULT '''' COMMENT ''制单人姓名'' AFTER `applicant_id`',
  'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'ehr_salary_archive' AND COLUMN_NAME = 'change_remark');
SET @s = IF(@c = 0,
  'ALTER TABLE `ehr_salary_archive` ADD COLUMN `change_remark` varchar(255) DEFAULT '''' COMMENT ''变更事由'' AFTER `applicant_name`',
  'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'ehr_salary_archive' AND COLUMN_NAME = 'pending_json');
SET @s = IF(@c = 0,
  'ALTER TABLE `ehr_salary_archive` ADD COLUMN `pending_json` text COMMENT ''待生效变更快照JSON'' AFTER `change_remark`',
  'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 3) 存量档案回填为已生效（视为已核定基线，纳入发薪核算）。
-- 注意：新列 DEFAULT 'DRAFT'，存量行加列后直接就是 'DRAFT' 而非 NULL/空串，
--   故必须把 'DRAFT' 也纳入回填条件，否则 403 条存量档案全部停留在 DRAFT，无法进入薪资核算（listArchives/generateFromAttendance 只取 EFFECTIVE）。
-- 仅回填在备份表（加列前快照）中存在的存量档案，避免误伤部署后新建且仍在 DRAFT 的档案。
UPDATE `ehr_salary_archive` a
JOIN `ehr_salary_archive_bak_20261213` b ON b.id = a.id
SET a.`approval_status` = 'EFFECTIVE'
WHERE (a.approval_status IS NULL OR a.approval_status = '' OR a.approval_status = 'DRAFT') AND a.deleted = 0;

-- 4) 核对
SELECT approval_status, COUNT(*) cnt FROM ehr_salary_archive WHERE deleted = 0 GROUP BY approval_status;
