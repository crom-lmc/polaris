-- 64: 财务应付单过账/核销回写合同付款申请，支持同一 FK 单分批建单的部分入账
-- 幂等：重复执行不报错；存量已入账/已付款计划按整笔金额回填，已过账财务单按累计金额回填
SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_payment_plan' AND COLUMN_NAME = 'settled_amount'
);
SET @sql := IF(@col > 0,
  'SELECT 1',
  'ALTER TABLE `polaris_contract`.`contract_payment_plan` ADD COLUMN `settled_amount` DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT ''财务已入账金额（同一付款申请分批建单按累计回写）'' AFTER `amount`'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 存量状态已入账/已付款的计划按整笔金额回填
UPDATE `polaris_contract`.`contract_payment_plan`
SET `settled_amount` = `amount`
WHERE `deleted` = 0 AND `status` IN ('POSTED', 'PAID');

-- 财务已有过账/已付款应付单但合同未收到回调：按 FK 单累计入账金额回填，覆盖整笔申请才推进状态
UPDATE `polaris_contract`.`contract_payment_plan` p
JOIN (
  SELECT `payment_plan_no`,
         SUM(`amount`) AS `settled`,
         SUM(CASE WHEN `status` = 'PAID' THEN `amount` ELSE 0 END) AS `paid`,
         MAX(`voucher_no`) AS `voucher_no`,
         MAX(`no`) AS `source_doc_no`
  FROM `polaris_finance`.`fin_ar_ap`
  WHERE `deleted` = 0 AND `type` = 'AP' AND `status` IN ('POSTED', 'PAID')
    AND `payment_plan_no` IS NOT NULL AND `payment_plan_no` <> ''
  GROUP BY `payment_plan_no`
) f ON f.`payment_plan_no` = p.`no`
SET p.`settled_amount` = LEAST(p.`amount`, f.`settled`),
    p.`status` = CASE
      WHEN f.`settled` >= p.`amount` AND f.`paid` >= p.`amount` THEN 'PAID'
      WHEN f.`settled` >= p.`amount` THEN 'POSTED'
      ELSE p.`status`
    END,
    p.`voucher_no` = COALESCE(NULLIF(p.`voucher_no`, ''), f.`voucher_no`),
    p.`source_doc_no` = COALESCE(p.`source_doc_no`, f.`source_doc_no`),
    p.`updated_at` = NOW()
WHERE p.`deleted` = 0 AND p.`status` NOT IN ('POSTED', 'PAID');

-- 付款全部结清且清单全部验收完成的执行中合同自动置完成
UPDATE `polaris_contract`.`contract_header` h
JOIN (
  SELECT `contract_no`
  FROM `polaris_contract`.`contract_payment_plan`
  WHERE `deleted` = 0
  GROUP BY `contract_no`
  HAVING SUM(CASE WHEN `status` IN ('POSTED', 'PAID') OR `settled_amount` >= `amount` THEN 1 ELSE 0 END) = COUNT(*)
) s ON s.`contract_no` = h.`no`
JOIN (
  SELECT `contract_no`
  FROM `polaris_contract`.`contract_item`
  WHERE `deleted` = 0
  GROUP BY `contract_no`
  HAVING SUM(CASE WHEN `qty` <= 0 OR `delivered_qty` >= `qty` THEN 1 ELSE 0 END) = COUNT(*)
) a ON a.`contract_no` = h.`no`
SET h.`status` = 'COMPLETED', h.`updated_at` = NOW()
WHERE h.`deleted` = 0 AND h.`status` = 'EXECUTING';
