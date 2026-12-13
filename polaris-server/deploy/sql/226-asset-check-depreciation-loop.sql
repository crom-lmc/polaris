-- 226 盘点/折旧业务闭环（2026-12-13）
-- 目标：盘点单、折旧明细从「登记+列表」升级为完整闭环：审批 → 联动 → 终态 → 可查看/可删除/可重试。
-- 口径：
--   1) 审批通过不直接落终态：先进入财务/业务处理中（FINANCE_PROCESSING），由 worker 完成联动后才落终态。
--   2) 折旧：worker 自动生成计提折旧凭证（subject=累计折旧，不进 fixedAssetBalance 口径），sourceType+sourceNo 幂等。
--   3) 盘点：审批通过后按盘盈/盘亏生成待处置待办消息；盘亏不自动建报废单（ast_check_item 未落 Java、盘亏未绑定具体卡片），
--      保留 disposeNo 手工关联入口，避免伪造 BF 单。
--   4) 草稿/编辑中/驳回可删，仅制单人；后端 canDelete 判定，前端只认 canDelete。
-- 幂等：所有 ALTER/INSERT 可重复执行；凭证按 sourceType+sourceNo 幂等。

-- ---------- 1. ast_check 盘点单闭环字段 ----------
SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='applicant_id');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `applicant_id` bigint(20) NOT NULL DEFAULT 0 COMMENT ''制单人账号ID（删除权限判定）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='approval_instance_id');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `approval_instance_id` bigint(20) DEFAULT NULL COMMENT ''关联审批实例ID（详情跳转用）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='dept');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `dept` varchar(128) NOT NULL DEFAULT '''' COMMENT ''盘点部门快照''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='finance_status');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `finance_status` varchar(32) NOT NULL DEFAULT ''NONE'' COMMENT ''NONE/PENDING/SUCCESS/FAILED/HISTORICAL''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='finance_error');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `finance_error` varchar(500) NOT NULL DEFAULT '''' COMMENT ''业务处理失败原因''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='finance_retry_count');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `finance_retry_count` int NOT NULL DEFAULT 0 COMMENT ''业务处理重试次数''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='finance_processed_at');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `finance_processed_at` datetime DEFAULT NULL COMMENT ''业务闭环完成时间''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND COLUMN_NAME='loss_todo');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_check ADD COLUMN `loss_todo` varchar(20) NOT NULL DEFAULT '''' COMMENT ''盘亏待处置标记 NONE/PENDING/DONE''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 2. ast_depreciation 折旧明细闭环字段 ----------
-- 折旧表无独立单号列，凭证 sourceNo 用「cardNo|period」拼接（天然唯一），不新增编码规则。
SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='applicant_id');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `applicant_id` bigint(20) NOT NULL DEFAULT 0 COMMENT ''制单人账号ID（删除权限判定）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='approval_instance_id');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `approval_instance_id` bigint(20) DEFAULT NULL COMMENT ''关联审批实例ID（详情跳转用）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='finance_status');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `finance_status` varchar(32) NOT NULL DEFAULT ''NONE'' COMMENT ''NONE/PENDING/SUCCESS/FAILED/HISTORICAL''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='finance_error');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `finance_error` varchar(500) NOT NULL DEFAULT '''' COMMENT ''凭证生成失败原因''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='finance_retry_count');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `finance_retry_count` int NOT NULL DEFAULT 0 COMMENT ''凭证生成重试次数''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='finance_processed_at');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `finance_processed_at` datetime DEFAULT NULL COMMENT ''凭证过账完成时间''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND COLUMN_NAME='status');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_depreciation ADD COLUMN `status` varchar(32) NOT NULL DEFAULT ''POSTED'' COMMENT ''DRAFT/EDITING/APPROVING/REJECTED/FINANCE_PROCESSING/POSTED/FINANCE_FAILED/历史POSTED''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 财务扫描索引
SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_depreciation' AND INDEX_NAME='idx_ast_dep_finance');
SET @sql = IF(@idx=0, 'CREATE INDEX idx_ast_dep_finance ON polaris_asset.ast_depreciation (status, finance_status)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_check' AND INDEX_NAME='idx_ast_check_finance');
SET @sql = IF(@idx=0, 'CREATE INDEX idx_ast_check_finance ON polaris_asset.ast_check (status, finance_status)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 3. 审批模板 ----------
-- 盘点/折旧审批模板、步骤、节点、biz_scene 由 228-asset-check-depreciation-approval-fix.sql 统一创建
-- （226 初版固定 ID 与合同域冲突，已拆分到 228，采用不冲突雪花 ID 段 + 按 biz_type 幂等）。

-- ---------- 4. 新增按钮权限码 ----------
-- 父节点：盘点管理菜单 id=202612090000000148；折旧管理菜单 id=202612090000000141。
INSERT IGNORE INTO sso_ms.sso_permission
  (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
VALUES
(202612130000000111,'asset:check:list:view','查看盘点单',2,202612090000000148,3,'',NOW(),NOW(),0,'asset'),
(202612130000000112,'asset:check:delete','删除盘点单',2,202612090000000148,4,'',NOW(),NOW(),0,'asset'),
(202612130000000113,'asset:check:finance-retry','重试盘点处理',2,202612090000000148,5,'',NOW(),NOW(),0,'asset'),
(202612130000000121,'asset:depreciation:list:view','查看折旧单',2,202612090000000141,3,'',NOW(),NOW(),0,'asset'),
(202612130000000122,'asset:depreciation:delete','删除折旧单',2,202612090000000141,4,'',NOW(),NOW(),0,'asset'),
(202612130000000123,'asset:depreciation:finance-retry','重试折旧凭证',2,202612090000000141,5,'',NOW(),NOW(),0,'asset');

-- ---------- 5. 角色授权 ----------
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sso_ms.sso_role r JOIN sso_ms.sso_permission p
WHERE r.code IN ('SUPER_ADMIN','ASSET_ADMIN','ASSET_STAFF') AND r.deleted = 0 AND p.deleted = 0
  AND p.code IN ('asset:check:list:view','asset:check:delete','asset:check:finance-retry',
                 'asset:depreciation:list:view','asset:depreciation:delete','asset:depreciation:finance-retry');
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sso_ms.sso_role r JOIN sso_ms.sso_permission p
WHERE r.code = 'EMPLOYEE_SELF' AND r.deleted = 0 AND p.deleted = 0
  AND p.code IN ('asset:check:list:view','asset:check:delete','asset:depreciation:list:view','asset:depreciation:delete');

-- ---------- 6. 消息规则：盘点处理完成/盘亏待处置、折旧凭证成功/失败 ----------
INSERT IGNORE INTO `settings`.`cfg_notice_rule` (`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,`receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`) VALUES
 (11471,'asset.check.loop.success','asset','资产中心','盘点处理完成','盘点处理完成：{title}','盘点单「{title}」（{no}）审批通过，账实核对已完成。详情：{link}',2,0,1,1,11,'','',0,NOW(),NOW()),
 (11472,'asset.check.loss.todo','asset','资产中心','盘亏待处置','盘亏待处置：{title}','盘点单「{title}」（{no}）存在盘亏 {loss} 项，请及时核实并关联处置单。详情：{link}',2,0,1,1,12,'','',0,NOW(),NOW()),
 (11473,'asset.depreciation.voucher.success','asset','资产中心','折旧凭证生成成功','折旧凭证已生成：{title}','折旧明细「{title}」（{no}）计提凭证 {voucher} 已过账。详情：{link}',2,0,1,1,13,'','',0,NOW(),NOW()),
 (11474,'asset.depreciation.voucher.failed','asset','资产中心','折旧凭证生成失败','折旧凭证生成失败：{title}','折旧明细「{title}」（{no}）凭证生成失败：{error}，请及时处理。详情：{link}',2,0,1,1,14,'','',0,NOW(),NOW());

SELECT '226 asset check & depreciation loop done' AS result;
