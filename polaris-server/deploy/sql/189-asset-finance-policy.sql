-- 189 资产中心财务口径落地（2026-12-05）
-- 口径来源：polaris-web/polaris-design-web/docs/asset-finance-policy-confirm.md
-- 1) 账实核对：台账在账原值（排除 DISPOSED）对财务核销后固定资产科目余额，容差 0.01 元，不阻断结账
-- 2) 转固金额：卡片原值取本批验收到货金额（由合同域透出），尾差挂最后一张卡
-- 3) 预算占用/释放统一按原值；清理凭证按净值，固定资产科目按原值核销
-- 4) 卡片状态统一字典四态 IDLE / IN_USE / REPAIR / DISPOSED，禁止 WAITING / DONE

-- ast_dispose.write_off_amount：固定资产原值核销金额
SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_dispose` ADD COLUMN `write_off_amount` decimal(18,2) NOT NULL DEFAULT 0.00 COMMENT ''固定资产原值核销金额'' AFTER `amount`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_dispose' AND COLUMN_NAME = 'write_off_amount');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ast_reconcile 补充口径展示字段
SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_reconcile` ADD COLUMN `ledger_total` decimal(18,2) NOT NULL DEFAULT 0.00 COMMENT ''台账全量原值（含已处置）'' AFTER `period`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_reconcile' AND COLUMN_NAME = 'ledger_total');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_reconcile` ADD COLUMN `finance_write_off` decimal(18,2) NOT NULL DEFAULT 0.00 COMMENT ''已核销固定资产原值'' AFTER `finance_gross`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_reconcile' AND COLUMN_NAME = 'finance_write_off');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_reconcile` ADD COLUMN `clearing_net` decimal(18,2) NOT NULL DEFAULT 0.00 COMMENT ''清理凭证净值（单列不进对账）'' AFTER `finance_write_off`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_reconcile' AND COLUMN_NAME = 'clearing_net');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_reconcile` ADD COLUMN `remark` varchar(255) NOT NULL DEFAULT '''' COMMENT ''对账口径说明'' AFTER `status`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_reconcile' AND COLUMN_NAME = 'remark');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量处置单回填：核销原值按卡片原值，释放预算同步按原值（原按净值释放的部分纠正）
UPDATE `ast_dispose` d
JOIN `ast_asset_card` c ON c.`asset_no` = d.`card_no`
SET d.`write_off_amount` = IFNULL(c.`original_value`, 0),
    d.`released_budget` = IFNULL(c.`original_value`, 0)
WHERE d.`deleted` = 0
  AND d.`status` IN ('DONE', 'DISPOSED')
  AND (d.`write_off_amount` IS NULL OR d.`write_off_amount` = 0);

-- 存量卡片状态归一：WAITING 是审批中状态，不应写到卡片；无其它线索时回在库，DONE 归一为 DISPOSED
UPDATE `ast_asset_card` SET `status` = 'IDLE' WHERE `deleted` = 0 AND `status` = 'WAITING';
UPDATE `ast_asset_card` SET `status` = 'DISPOSED' WHERE `deleted` = 0 AND `status` = 'DONE';

-- 存量核对记录标注新口径，重新执行一次核对即可补齐金额字段
UPDATE `ast_reconcile`
SET `remark` = '在账原值对核销后固定资产科目；原值对原值，累计折旧单列；容差 0.01 元，差异非 0 仅告警不阻断结账'
WHERE `deleted` = 0 AND (`remark` IS NULL OR `remark` = '');

-- 维修单历史列 ticket_no 语义归一为审批实例号，仅改列注释不改列名，兼容存量数据
SET @sql = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE `ast_repair` MODIFY COLUMN `ticket_no` varchar(32) NOT NULL DEFAULT '''' COMMENT ''审批实例号（历史列名 ticket_no，兼容存量）''',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_repair' AND COLUMN_NAME = 'ticket_no'
    AND COLUMN_COMMENT <> '审批实例号（历史列名 ticket_no，兼容存量）');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
