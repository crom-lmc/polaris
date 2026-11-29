-- 75-sso-role-grant.sql
-- 合同/财务模块新建角色 + 财务中心/销售中心/采购中心员工授权 + EMPLOYEE_SELF 报销权限
-- 生成口径：
--   角色：CONTRACT_STAFF(合同专员, 参照 CONTRACT_USER 13 码) / FINANCE_STAFF(财务业务专员, 参照 FINANCE_USER 6 码)
--         （已有 sso.FIN_SPECIALIST 名称也是"财务专员"，属架构角色，故新角色用"财务业务专员"区分）
--   授权：财务中心 -> FINANCE_STAFF；销售中心 + 采购中心 -> CONTRACT_STAFF；三中心全员 -> EMPLOYEE_SELF
--   报销：EMPLOYEE_SELF 增加 finance:expense:list + finance:expense:create（不加 audit）
--   开户：30 名新员工作为本地账号，登录名=姓名拼音，初始密码=手机号后 6 位，首登强制改密
-- 幂等：全部 INSERT IGNORE / UPDATE ... WHERE IS NULL；可重复执行
-- 组织关联：授权一律用 ehr_employee.account_id = sso_account.id（存量老账号 user_id 多为空）
-- 注意：本脚本只写 sso_ms 与 ehr.employee.account_id，执行前备份两张库相关表

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 新建角色
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_role (id, code, app_code, name, remark, created_at, updated_at, deleted) VALUES
(2026112900000000901, 'CONTRACT_STAFF', 'contract', '合同专员', '销售中心/采购中心：采购计划、合同台账、清单、收付款计划查询与维护', NOW(), NOW(), 0),
(2026112900000000902, 'FINANCE_STAFF', 'finance', '财务业务专员', '财务中心：报销、凭证、应收应付、预算查询', NOW(), NOW(), 0);

-- ---------------------------------------------------------------------------
-- 2. 角色权限：从现有 CONTRACT_USER / FINANCE_USER 原样复制（避免漏配/多配）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT 2026112900000000901, rp.permission_id
FROM sso_ms.sso_role r
JOIN sso_ms.sso_role_permission rp ON rp.role_id = r.id
WHERE r.code = 'CONTRACT_USER' AND r.deleted = 0;

INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT 2026112900000000902, rp.permission_id
FROM sso_ms.sso_role r
JOIN sso_ms.sso_role_permission rp ON rp.role_id = r.id
WHERE r.code = 'FINANCE_USER' AND r.deleted = 0;

-- ---------------------------------------------------------------------------
-- 3. EMPLOYEE_SELF 增加报销菜单 + 发起报销（不含报销审批）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_ms.sso_role r
JOIN sso_ms.sso_permission p ON p.app_code = 'finance' AND p.code IN ('finance:expense:list', 'finance:expense:create')
WHERE r.code = 'EMPLOYEE_SELF' AND r.deleted = 0;

-- ---------------------------------------------------------------------------
-- 4. 30 名新员工开户（登录名=拼音，初始密码=手机号后 6 位，BCrypt $2a$10$）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_account (id, username, nickname, email, phone, password_hash, status, source, pwd_reset_required, login_fail_count, user_id, created_at, updated_at, deleted) VALUES
(2700000000000041001, 'chensiyuan', '陈思远', 'chensiyuan@xckj.com', '13900002001', '$2a$10$6RK/sUEyuZQ7xEG3MS/EL.vySJPflEi1Xb24k44UOpZyjfxlws8CC', 1, 'ehr', 1, 0, 2910000000000000001, NOW(), NOW(), 0),
(2700000000000041002, 'linxiaofeng', '林晓峰', 'linxiaofeng@xckj.com', '13900002002', '$2a$10$zX6Xu8MiwdD0SvLBhQP93ubsBvsaB/ZFSQp6IAV1eg09k.BB/lgr.', 1, 'ehr', 1, 0, 2910000000000000002, NOW(), NOW(), 0),
(2700000000000041003, 'zhaoyating', '赵雅婷', 'zhaoyating@xckj.com', '13900002003', '$2a$10$qGz0x6lblM8FyeqJDo/KFO/3h8H.hmO6E9lL32ch0P6vIXQkILDdG', 1, 'ehr', 1, 0, 2910000000000000003, NOW(), NOW(), 0),
(2700000000000041004, 'wanghao', '王浩', 'wanghao@xckj.com', '13900002004', '$2a$10$c3VdduhwechjVBTSXGM2iOIY4DQGd1RzbwP3qdtjbc61c1M29qdDe', 1, 'ehr', 1, 0, 2910000000000000004, NOW(), NOW(), 0),
(2700000000000041005, 'liusiyu', '刘思雨', 'liusiyu@xckj.com', '13900002005', '$2a$10$fMIbXk4WGOLDqXKE2rZR6eA5JsRqMc9/7.v0bdLtsmMBNfvR4yfGy', 1, 'ehr', 1, 0, 2910000000000000005, NOW(), NOW(), 0),
(2700000000000041006, 'sunjiahao', '孙嘉豪', 'sunjiahao@xckj.com', '13900002006', '$2a$10$MvFvnPnCyVm84J3qzWq46uSUbhneNXb9VkpzAdJEIwhyVeFIVWjqG', 1, 'ehr', 1, 0, 2910000000000000006, NOW(), NOW(), 0),
(2700000000000041007, 'zhoumin', '周敏', 'zhoumin@xckj.com', '13900002007', '$2a$10$wwB41KhK1Ird.Vhpg3Qpte09lS1GRo3Lcx137vyqgYWIJm5IJ/eLG', 1, 'ehr', 1, 0, 2910000000000000007, NOW(), NOW(), 0),
(2700000000000041008, 'wuwei', '吴伟', 'wuwei@xckj.com', '13900002008', '$2a$10$ctSCIqlFGWVMSKphDmp1y.T/Hyn51GWeUdgZ0GKXZWCU3jqtJnj8.', 1, 'ehr', 1, 0, 2910000000000000008, NOW(), NOW(), 0),
(2700000000000041009, 'zhengxue', '郑雪', 'zhengxue@xckj.com', '13900002009', '$2a$10$qfHHMFQU8rWd0OtXAaFOb.ZG/Sm7NqiP4J.kVotGW8APsG63ygWBe', 1, 'ehr', 1, 0, 2910000000000000009, NOW(), NOW(), 0),
(2700000000000041010, 'fenglei', '冯磊', 'fenglei@xckj.com', '13900002010', '$2a$10$zXwHRTp4FdPuf/VnAPhZAejIhkUa/w6XrwLPUSKD0cGbi2uL2FbQS', 1, 'ehr', 1, 0, 2910000000000000010, NOW(), NOW(), 0),
(2700000000000041011, 'jiangyuwei', '蒋雨薇', 'jiangyuwei@xckj.com', '13900002011', '$2a$10$iQNUmJ6xD6U3bdkaO8WOuem1KJAw6qtn4No4M.kOrVzVxWzcWF4Lm', 1, 'ehr', 1, 0, 2910000000000000011, NOW(), NOW(), 0),
(2700000000000041012, 'hanxuefeng', '韩雪峰', 'hanxuefeng@xckj.com', '13900002012', '$2a$10$f7oOiVKXguQqr3ECdqruI.bEXjmOEtNjgwwDzRL8MiC7fwB/sr.ty', 1, 'ehr', 1, 0, 2910000000000000012, NOW(), NOW(), 0),
(2700000000000041013, 'hejing', '何静', 'hejing@xckj.com', '13900002013', '$2a$10$WoS0oTWOGDXy9ZLTzstKheZYsGbX1sqzEHD4dpmGCA1wKhtxfre7S', 1, 'ehr', 1, 0, 2910000000000000013, NOW(), NOW(), 0),
(2700000000000041014, 'gaoxiang', '高翔', 'gaoxiang@xckj.com', '13900002014', '$2a$10$OzrSlMEvhJplp.KTttFaqe1Icqo1WOSLkSMb8FlyahP2qVzAOp8zG', 1, 'ehr', 1, 0, 2910000000000000014, NOW(), NOW(), 0),
(2700000000000041015, 'malina', '马丽娜', 'malina@xckj.com', '13900002015', '$2a$10$5B9LcCGj2SEM.dz.TgZ.L.pSyxf31qdIY1UQ9YgcHypNcz/PAgjwa', 1, 'ehr', 1, 0, 2910000000000000015, NOW(), NOW(), 0),
(2700000000000041016, 'luozhiqiang', '罗志强', 'luozhiqiang@xckj.com', '13900002016', '$2a$10$l/rDRKfnkPlG.Z7I5CdKY.3/zMEVutvaNQlzoAicMsSRSf86GUzXS', 1, 'ehr', 1, 0, 2910000000000000016, NOW(), NOW(), 0),
(2700000000000041017, 'xieting', '谢婷', 'xieting@xckj.com', '13900002017', '$2a$10$gUu.2ZqwOsB0Y9PDBj6MgOeK6adGOjQBfIW1Vt14Eaa4zRdx9kYr2', 1, 'ehr', 1, 0, 2910000000000000017, NOW(), NOW(), 0),
(2700000000000041018, 'tangyu', '唐宇', 'tangyu@xckj.com', '13900002018', '$2a$10$FxlAhbkECneJ97pH.bw8KOzEeKTWOlVgZeMOOiOuWzib6IQC70UsC', 1, 'ehr', 1, 0, 2910000000000000018, NOW(), NOW(), 0),
(2700000000000041019, 'caoying', '曹颖', 'caoying@xckj.com', '13900002019', '$2a$10$10oaN0iUpt0KW0fPgowML.M9qyC1giAL514KuLGXAGQmKH1S0Y5P2', 1, 'ehr', 1, 0, 2910000000000000019, NOW(), NOW(), 0),
(2700000000000041020, 'pengfei', '彭飞', 'pengfei@xckj.com', '13900002020', '$2a$10$6aFGRFl5mujclBKwHDQxTe0a2uuQKnRPXHuqt5LmK9JI3SmO9FdAO', 1, 'ehr', 1, 0, 2910000000000000020, NOW(), NOW(), 0),
(2700000000000041021, 'xujianguo', '徐建国', 'xujianguo@xckj.com', '13900002021', '$2a$10$igTTkgHEfXV4CEkqanxliOtIo6gMjooXToMZUMsNJMZvrZKTM2Qoi', 1, 'ehr', 1, 0, 2910000000000000021, NOW(), NOW(), 0),
(2700000000000041022, 'zhudan', '朱丹', 'zhudan@xckj.com', '13900002022', '$2a$10$wlYS..j1t8mUWfb.y/2xP..k/JaCSjkWO/V4/HQYMC.c1yNhHf0sO', 1, 'ehr', 1, 0, 2910000000000000022, NOW(), NOW(), 0),
(2700000000000041023, 'huzhiming', '胡志明', 'huzhiming@xckj.com', '13900002023', '$2a$10$KAvlylXtGYMmulqcx/U64ePHSy8ZEt7SHKUOf.qTpagAXtaK6i0Yi', 1, 'ehr', 1, 0, 2910000000000000023, NOW(), NOW(), 0),
(2700000000000041024, 'guoqian', '郭倩', 'guoqian@xckj.com', '13900002024', '$2a$10$STBhyswqbFZpPnv3K3RH2.cBJfBk7iciYEHKMYbhx.LFGeOIB/XBG', 1, 'ehr', 1, 0, 2910000000000000024, NOW(), NOW(), 0),
(2700000000000041025, 'songhaijun', '宋海军', 'songhaijun@xckj.com', '13900002025', '$2a$10$cQMxX.w1hCmMjHQd64ts3.NA3c/IyEeopbvaqwKGHD4oeixw19sY6', 1, 'ehr', 1, 0, 2910000000000000025, NOW(), NOW(), 0),
(2700000000000041026, 'dengchao', '邓超', 'dengchao@xckj.com', '13900002026', '$2a$10$xItXE1LOfrYE5zi.llCbgekpKiNB1l.QOInOX/QfoiiBjIqciEAwa', 1, 'ehr', 1, 0, 2910000000000000026, NOW(), NOW(), 0),
(2700000000000041027, 'zengli', '曾丽', 'zengli@xckj.com', '13900002027', '$2a$10$D/Dzk46A1KV47OkqHj4Y3eP12/wMXfZ5.w7dcS311jzKxdDxKpZA2', 1, 'ehr', 1, 0, 2910000000000000027, NOW(), NOW(), 0),
(2700000000000041028, 'xiaoming', '肖明', 'xiaoming@xckj.com', '13900002028', '$2a$10$UrkMdP9raDK3cMv/ELn8k..4xjsrQXPHeNt6sfm4T0ewIPKM2Y6jG', 1, 'ehr', 1, 0, 2910000000000000028, NOW(), NOW(), 0),
(2700000000000041029, 'tiantian', '田甜', 'tiantian@xckj.com', '13900002029', '$2a$10$RPM/bXFr/FF2bhMYeUiACOmBxiXSKTWN6eZvTq3b1a8QCYHT33jje', 1, 'ehr', 1, 0, 2910000000000000029, NOW(), NOW(), 0),
(2700000000000041030, 'donglei', '董磊', 'donglei@xckj.com', '13900002030', '$2a$10$WHn7k/kU9.hgvh30Q108J.d4jOt0Fd/yaETrPGbLCf2p1DruXggPa', 1, 'ehr', 1, 0, 2910000000000000030, NOW(), NOW(), 0);

-- ---------------------------------------------------------------------------
-- 5. 回写员工档案的 account_id（仅空值，避免覆盖存量）
-- ---------------------------------------------------------------------------
UPDATE ehr.ehr_employee e
JOIN sso_ms.sso_account a ON a.user_id = e.id AND a.deleted = 0
SET e.account_id = a.id, e.updated_at = NOW()
WHERE e.deleted = 0 AND e.account_id IS NULL
  AND e.emp_no BETWEEN 'A9002' AND 'A9031';

-- ---------------------------------------------------------------------------
-- 6. 应用授权：30 名新账号开通 ehr / finance / contract（与授权角色对应）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_account_app (account_id, app_id)
SELECT a.id, ap.id
FROM sso_ms.sso_account a
JOIN sso_ms.sso_application ap ON ap.deleted = 0 AND ap.code IN ('ehr', 'finance', 'contract')
WHERE a.deleted = 0 AND a.id BETWEEN 2700000000000041001 AND 2700000000000041030;

-- ---------------------------------------------------------------------------
-- 7. 角色授权：财务中心 -> 财务专员；销售中心 + 采购中心 -> 合同专员（30 名新账号）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, 2026112900000000902
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
WHERE a.deleted = 0 AND a.id BETWEEN 2700000000000041001 AND 2700000000000041030
  AND e.org_code LIKE 'XC00010003%';

INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, 2026112900000000901
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
WHERE a.deleted = 0 AND a.id BETWEEN 2700000000000041001 AND 2700000000000041030
  AND (e.org_code LIKE 'XC00010009%' OR e.org_code LIKE 'XC00010010%');

-- ---------------------------------------------------------------------------
-- 8. 三中心全员授予 EMPLOYEE_SELF（已有账号的财务中心 20 人 + 新开户 30 人）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, r.id
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_ms.sso_role r ON r.code = 'EMPLOYEE_SELF' AND r.deleted = 0
WHERE a.deleted = 0
  AND (e.org_code LIKE 'XC00010003%' OR e.org_code LIKE 'XC00010009%' OR e.org_code LIKE 'XC00010010%');

-- ---------------------------------------------------------------------------
-- 9. 财务中心已有账号授予财务专员（销售/采购中心存量账号一并授予合同专员）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, 2026112900000000902
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010003%';

INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, 2026112900000000901
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
WHERE a.deleted = 0 AND (e.org_code LIKE 'XC00010009%' OR e.org_code LIKE 'XC00010010%');

-- ---------------------------------------------------------------------------
-- 10. 财务中心存量账号补开 finance 应用（合同应用按需，不改存量已授权）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_account_app (account_id, app_id)
SELECT a.id, ap.id
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_ms.sso_application ap ON ap.deleted = 0 AND ap.code = 'finance'
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010003%';
