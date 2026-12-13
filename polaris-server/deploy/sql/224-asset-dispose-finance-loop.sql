-- 224 报废处置财务闭环（2026-12-13）
-- 目标：报废单申请→审批→核销凭证+清理凭证+预算释放→卡片报废→账实核对全链路闭环，且每步幂等可重试。
-- 口径（已确认）：
--   1) 卡片在财务闭环成功后才置 DISPOSED；审批通过只进 FINANCE_PROCESSING。
--   2) 预算年度建单时从资产卡片入库年度固化到 budget_year，不用审批当年。
--   3) 草稿/DRAFT/编辑中/REJECTED 可删，仅制单人（后端 canDelete 判定）。
-- 幂等：全部 ALTER/INSERT 可重复执行；预算释放用流水表唯一键兜底；凭证沿用 sourceType+sourceNo 幂等。

-- ---------- 1. ast_dispose 新增闭环字段 ----------
CREATE TABLE IF NOT EXISTS polaris_asset.bak_224_ast_dispose AS
SELECT * FROM polaris_asset.ast_dispose WHERE 1 = 0;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='applicant_id');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `applicant_id` bigint(20) NOT NULL DEFAULT 0 COMMENT ''制单人账号ID（删除权限判定）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='dept');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `dept` varchar(128) NOT NULL DEFAULT '''' COMMENT ''报废部门快照（预算释放用）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='budget_year');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `budget_year` int NOT NULL DEFAULT 0 COMMENT ''预算年度快照（卡片入库年度）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='finance_status');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `finance_status` varchar(32) NOT NULL DEFAULT ''NONE'' COMMENT ''NONE/PENDING/SUCCESS/FAILED/HISTORICAL''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='finance_error');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `finance_error` varchar(500) NOT NULL DEFAULT '''' COMMENT ''财务处理失败原因''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='finance_retry_count');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `finance_retry_count` int NOT NULL DEFAULT 0 COMMENT ''财务处理重试次数''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='finance_processed_at');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `finance_processed_at` datetime DEFAULT NULL COMMENT ''财务闭环成功时间''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='write_off_voucher_no');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `write_off_voucher_no` varchar(64) NOT NULL DEFAULT '''' COMMENT ''固定资产核销凭证号''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='clearing_voucher_no');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `clearing_voucher_no` varchar(64) NOT NULL DEFAULT '''' COMMENT ''固定资产清理凭证号（兼容 voucher_no）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND COLUMN_NAME='approval_instance_id');
SET @sql = IF(@col=0, 'ALTER TABLE polaris_asset.ast_dispose ADD COLUMN `approval_instance_id` bigint(20) DEFAULT NULL COMMENT ''关联审批实例ID（详情抽屉跳转用）''', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 财务扫描索引：status + finance_status 组合
SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA='polaris_asset' AND TABLE_NAME='ast_dispose' AND INDEX_NAME='idx_ast_dispose_finance');
SET @sql = IF(@idx=0, 'CREATE INDEX idx_ast_dispose_finance ON polaris_asset.ast_dispose (status, finance_status)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 2. 预算释放幂等流水表（财务域） ----------
CREATE TABLE IF NOT EXISTS polaris_finance.fin_budget_operation (
  id bigint(20) NOT NULL,
  biz_type varchar(64) NOT NULL COMMENT '业务类型，如 ASSET_DISPOSE',
  biz_no varchar(64) NOT NULL COMMENT '业务单号，如 BF-xxx',
  op_type varchar(32) NOT NULL COMMENT 'OCCUPY/RELEASE',
  dept varchar(128) NOT NULL,
  year int NOT NULL,
  amount decimal(18,2) NOT NULL DEFAULT 0.00,
  created_at datetime NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_fin_budget_operation (biz_type, biz_no, op_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预算占用/释放幂等流水';

-- ---------- 3. 凭证幂等 ----------
-- 凭证幂等由财务侧 VoucherServiceImpl.createAndPost 按 sourceType+sourceNo 查重保证（报废两张凭证
-- sourceType 分别为 ASSET_FIXED_WRITE_OFF / ASSET_CLEAR，天然区分），此处不加全局唯一索引，
-- 避免历史数据存在同来源重复导致部署中断。

-- ---------- 4. 新增按钮权限码 ----------
-- 执行库 sso_ms；父节点为「报废处置」菜单 id=202612090000000009。
INSERT IGNORE INTO sso_ms.sso_permission
  (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
VALUES
(202612130000000101,'asset:dispose:list:view','查看报废单',2,202612090000000009,2,'',NOW(),NOW(),0,'asset'),
(202612130000000102,'asset:dispose:delete','删除报废单',2,202612090000000009,3,'',NOW(),NOW(),0,'asset'),
(202612130000000103,'asset:dispose:finance-retry','重试财务处理',2,202612090000000009,4,'',NOW(),NOW(),0,'asset'),
(202612130000000104,'asset:dispose:list:writeoff-voucher','查看核销凭证',2,202612090000000009,5,'',NOW(),NOW(),0,'asset');

-- ---------- 5. 角色授权 ----------
-- SUPER_ADMIN/ASSET_ADMIN/ASSET_STAFF 全量；EMPLOYEE_SELF 给查看/删除/核销凭证（删除仍需 canDelete 制单人二次校验）。
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sso_ms.sso_role r JOIN sso_ms.sso_permission p
WHERE r.code IN ('SUPER_ADMIN','ASSET_ADMIN','ASSET_STAFF') AND r.deleted = 0
  AND p.deleted = 0
  AND p.code IN ('asset:dispose:list:view','asset:dispose:delete','asset:dispose:finance-retry','asset:dispose:list:writeoff-voucher');
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sso_ms.sso_role r JOIN sso_ms.sso_permission p
WHERE r.code = 'EMPLOYEE_SELF' AND r.deleted = 0
  AND p.deleted = 0
  AND p.code IN ('asset:dispose:list:view','asset:dispose:delete','asset:dispose:list:writeoff-voucher');

-- ---------- 6. 消息规则：财务闭环成功/失败 ----------
INSERT IGNORE INTO `settings`.`cfg_notice_rule` (`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,`receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`) VALUES
 (11435,'asset.dispose.finance.success','asset','资产中心','报废财务闭环成功','报废财务处理完成：{title}','报废单「{title}」（{no}）核销/清理凭证已生成，预算已释放，卡片已报废。详情：{link}',2,0,1,1,5,'','',0,NOW(),NOW()),
 (11436,'asset.dispose.finance.failed','asset','资产中心','报废财务处理失败','报废财务处理失败：{title}','报废单「{title}」（{no}）财务处理失败：{error}，请及时处理。详情：{link}',2,0,1,1,6,'','',0,NOW(),NOW());

SELECT '224 asset dispose finance loop done' AS result;
