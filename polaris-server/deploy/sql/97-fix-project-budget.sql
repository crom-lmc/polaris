-- 97-fix-project-budget.sql
-- 2026-11-30 调整项目预算，消除「已用金额 / 项目预算」严重超支（最高 418.9%）
-- 口径：保留合同/付款计划/付款/凭证/应收应付整条上游链路金额不动，只修正不合理的项目预算基线。
--       新预算 = max(原预算, 已用金额/0.85, 合同总额/0.90)，向上取到分；
--       即执行率 ≤85%、合同总额占预算 ≤90%，且预算不低于原值。
-- 同步 contract.project 审批单 form_data 的 contract_project.budget_amount（扁平键用引号路径）。
-- 幂等：按项目编码定幂等 UPDATE。

-- 1. 修正项目预算
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1228628.34 WHERE `code`='PRJ-202582-000021' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1119729.42 WHERE `code`='PRJ-202426-000018' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=924375.89 WHERE `code`='PRJ-202316-000011' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1557242.36 WHERE `code`='PRJ-202219-000003' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1057426.67 WHERE `code`='PRJ-202687-000026' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1136773.34 WHERE `code`='PRJ-202512-000020' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=810457.65 WHERE `code`='PRJ-202267-000006' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1992391.12 WHERE `code`='PRJ-202616-000030' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1398670.59 WHERE `code`='PRJ-202369-000010' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=810152.95 WHERE `code`='PRJ-202421-000016' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=932585.89 WHERE `code`='PRJ-202375-000008' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=946316.48 WHERE `code`='PRJ-202496-000014' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1327574.45 WHERE `code`='PRJ-202587-000022' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1266443.53 WHERE `code`='PRJ-202487-000017' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1102130.00 WHERE `code`='PRJ-202237-000004' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=1013339.42 WHERE `code`='PRJ-202249-000005' AND `deleted`=0;
UPDATE `polaris_contract`.`contract_project` SET `budget_amount`=591194.45 WHERE `code`='PRJ-202638-000029' AND `deleted`=0;

-- 2. 同步项目审批快照
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1228628.34) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202582-000021' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1228628.34;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1119729.42) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202426-000018' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1119729.42;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',924375.89) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202316-000011' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>924375.89;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1557242.36) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202219-000003' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1557242.36;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1057426.67) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202687-000026' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1057426.67;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1136773.34) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202512-000020' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1136773.34;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',810457.65) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202267-000006' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>810457.65;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1992391.12) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202616-000030' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1992391.12;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1398670.59) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202369-000010' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1398670.59;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',810152.95) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202421-000016' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>810152.95;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',932585.89) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202375-000008' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>932585.89;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',946316.48) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202496-000014' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>946316.48;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1327574.45) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202587-000022' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1327574.45;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1266443.53) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202487-000017' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1266443.53;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1102130.00) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202237-000004' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1102130.00;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',1013339.42) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202249-000005' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>1013339.42;
UPDATE `settings`.`appr_instance` SET `form_data`=JSON_SET(`form_data`,'$."contract_project.budget_amount"',591194.45) WHERE `biz_type`='contract.project' AND `biz_no`='PRJ-202638-000029' AND `deleted`=0 AND CAST(JSON_EXTRACT(`form_data`,'$."contract_project.budget_amount"') AS DECIMAL(18,2))<>591194.45;
