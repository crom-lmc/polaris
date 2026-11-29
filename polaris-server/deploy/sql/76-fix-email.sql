-- 76-fix-email.sql
-- 修正 30 名新员工邮箱：salesXX/purchaseXX@xckj.com -> 拼音@xckj.com（与账号 username 一致）
-- 影响：ehr.ehr_employee.email、ehr.ehr_candidate.email、sso_ms.sso_account.email
-- 幂等：按 emp_no + 目标邮箱精确 UPDATE，已是目标值则不受影响
-- 执行前备份相关表

SET NAMES utf8mb4;

-- 1. 员工档案邮箱
UPDATE ehr.ehr_employee SET email = 'chensiyuan@xckj.com', updated_at = NOW() WHERE emp_no = 'A9002' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'linxiaofeng@xckj.com', updated_at = NOW() WHERE emp_no = 'A9003' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'zhaoyating@xckj.com', updated_at = NOW() WHERE emp_no = 'A9004' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'wanghao@xckj.com', updated_at = NOW() WHERE emp_no = 'A9005' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'liusiyu@xckj.com', updated_at = NOW() WHERE emp_no = 'A9006' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'sunjiahao@xckj.com', updated_at = NOW() WHERE emp_no = 'A9007' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'zhoumin@xckj.com', updated_at = NOW() WHERE emp_no = 'A9008' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'wuwei@xckj.com', updated_at = NOW() WHERE emp_no = 'A9009' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'zhengxue@xckj.com', updated_at = NOW() WHERE emp_no = 'A9010' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'fenglei@xckj.com', updated_at = NOW() WHERE emp_no = 'A9011' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'jiangyuwei@xckj.com', updated_at = NOW() WHERE emp_no = 'A9012' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'hanxuefeng@xckj.com', updated_at = NOW() WHERE emp_no = 'A9013' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'hejing@xckj.com', updated_at = NOW() WHERE emp_no = 'A9014' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'gaoxiang@xckj.com', updated_at = NOW() WHERE emp_no = 'A9015' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'malina@xckj.com', updated_at = NOW() WHERE emp_no = 'A9016' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'luozhiqiang@xckj.com', updated_at = NOW() WHERE emp_no = 'A9017' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'xieting@xckj.com', updated_at = NOW() WHERE emp_no = 'A9018' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'tangyu@xckj.com', updated_at = NOW() WHERE emp_no = 'A9019' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'caoying@xckj.com', updated_at = NOW() WHERE emp_no = 'A9020' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'pengfei@xckj.com', updated_at = NOW() WHERE emp_no = 'A9021' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'xujianguo@xckj.com', updated_at = NOW() WHERE emp_no = 'A9022' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'zhudan@xckj.com', updated_at = NOW() WHERE emp_no = 'A9023' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'huzhiming@xckj.com', updated_at = NOW() WHERE emp_no = 'A9024' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'guoqian@xckj.com', updated_at = NOW() WHERE emp_no = 'A9025' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'songhaijun@xckj.com', updated_at = NOW() WHERE emp_no = 'A9026' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'dengchao@xckj.com', updated_at = NOW() WHERE emp_no = 'A9027' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'zengli@xckj.com', updated_at = NOW() WHERE emp_no = 'A9028' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'xiaoming@xckj.com', updated_at = NOW() WHERE emp_no = 'A9029' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'tiantian@xckj.com', updated_at = NOW() WHERE emp_no = 'A9030' AND deleted = 0;
UPDATE ehr.ehr_employee SET email = 'donglei@xckj.com', updated_at = NOW() WHERE emp_no = 'A9031' AND deleted = 0;

-- 2. 候选人邮箱（按 candidate_no 无规则，改按 employee_id + 姓名关联）
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'chensiyuan@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9002' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'linxiaofeng@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9003' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'zhaoyating@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9004' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'wanghao@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9005' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'liusiyu@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9006' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'sunjiahao@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9007' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'zhoumin@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9008' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'wuwei@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9009' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'zhengxue@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9010' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'fenglei@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9011' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'jiangyuwei@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9012' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'hanxuefeng@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9013' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'hejing@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9014' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'gaoxiang@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9015' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'malina@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9016' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'luozhiqiang@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9017' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'xieting@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9018' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'tangyu@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9019' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'caoying@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9020' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'pengfei@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9021' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'xujianguo@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9022' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'zhudan@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9023' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'huzhiming@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9024' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'guoqian@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9025' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'songhaijun@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9026' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'dengchao@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9027' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'zengli@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9028' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'xiaoming@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9029' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'tiantian@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9030' AND e.deleted = 0;
UPDATE ehr.ehr_candidate c JOIN ehr.ehr_employee e ON e.id = c.employee_id SET c.email = 'donglei@xckj.com', c.updated_at = NOW() WHERE e.emp_no = 'A9031' AND e.deleted = 0;

-- 3. 账号邮箱（按 ehr_employee.account_id 反查，避免 username 改动影响）
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'chensiyuan@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9002' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'linxiaofeng@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9003' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'zhaoyating@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9004' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'wanghao@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9005' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'liusiyu@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9006' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'sunjiahao@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9007' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'zhoumin@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9008' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'wuwei@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9009' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'zhengxue@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9010' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'fenglei@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9011' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'jiangyuwei@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9012' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'hanxuefeng@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9013' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'hejing@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9014' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'gaoxiang@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9015' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'malina@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9016' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'luozhiqiang@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9017' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'xieting@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9018' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'tangyu@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9019' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'caoying@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9020' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'pengfei@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9021' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'xujianguo@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9022' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'zhudan@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9023' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'huzhiming@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9024' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'guoqian@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9025' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'songhaijun@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9026' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'dengchao@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9027' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'zengli@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9028' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'xiaoming@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9029' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'tiantian@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9030' AND e.deleted = 0 AND a.deleted = 0;
UPDATE sso_ms.sso_account a JOIN ehr.ehr_employee e ON e.account_id = a.id SET a.email = 'donglei@xckj.com', a.updated_at = NOW() WHERE e.emp_no = 'A9031' AND e.deleted = 0 AND a.deleted = 0;
