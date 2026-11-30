-- ============================================================================
-- 116-app-name-logo-refresh.sql
-- 应用中心 / 应用注册：按新版「北极星生态」统一名称、备注与图标路径
--
-- 名称口径：北极星XX·后缀；备注取新版一句话描述；图标统一指向 /icons/*.svg。
-- sso-center 保留「平台内置，不可编辑或删除」约束说明；forum-admin 修正为独立图标。
-- 幂等：先备份再 UPDATE，可重复执行。
--
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 116-app-name-logo-refresh.sql
-- ============================================================================

USE sso_ms;

-- 0. 备份原值，便于回滚核对
DROP TABLE IF EXISTS sso_ms.bak_116_sso_application;
CREATE TABLE sso_ms.bak_116_sso_application AS
SELECT id, code, name, icon, remark, updated_at
  FROM sso_application WHERE deleted = 0;

-- 1. 太空基建
UPDATE sso_application SET name='北极星钥·认证中心', icon='/icons/sso-center.svg', remark='SSO 单点登录 / 统一账号（平台内置，不可编辑或删除）', updated_at=NOW() WHERE code='sso-center' AND deleted=0;
UPDATE sso_application SET name='北极星典·配置中心', icon='/icons/settings.svg',   remark='全局参数 / 字典管理', updated_at=NOW() WHERE code='settings' AND deleted=0;
UPDATE sso_application SET name='北极星轨·调度中心', icon='/icons/job.svg',        remark='定时任务 / 自动化调度', updated_at=NOW() WHERE code='job' AND deleted=0;
UPDATE sso_application SET name='北极星桥·接口中心', icon='/icons/openapi.svg',    remark='OpenAPI / 数据交换', updated_at=NOW() WHERE code='openapi' AND deleted=0;
UPDATE sso_application SET name='北极星云·存储中心', icon='/icons/file.svg',       remark='统一文件 / 文档管理', updated_at=NOW() WHERE code='file' AND deleted=0;
UPDATE sso_application SET name='北极星眼·审计平台', icon='/icons/audit.svg',      remark='登录审计 / 事件追踪', updated_at=NOW() WHERE code='audit' AND deleted=0;

-- 2. 指挥舰桥
UPDATE sso_application SET name='北极星宿·人事中心', icon='/icons/ehr.svg',        remark='EHR / 组织与员工管理', updated_at=NOW() WHERE code='ehr' AND deleted=0;
UPDATE sso_application SET name='北极星源·内容管理', icon='/icons/cms.svg',        remark='CMS / 素材与文章发布', updated_at=NOW() WHERE code='cms' AND deleted=0;
UPDATE sso_application SET name='北极星核·社区管理', icon='/icons/forum-admin.svg',remark='论坛后台 / 帖子审核管理', updated_at=NOW() WHERE code='forum-admin' AND deleted=0;
UPDATE sso_application SET name='北极星会·会议管理', icon='/icons/meeting.svg',    remark='会议室预定 / 独立应用', updated_at=NOW() WHERE code='meeting' AND deleted=0;
UPDATE sso_application SET name='北极星账·财务中心', icon='/icons/finance.svg',    remark='报销 / 预算 / 应收应付', updated_at=NOW() WHERE code='finance' AND deleted=0;
UPDATE sso_application SET name='北极星契·合同平台', icon='/icons/contract.svg',   remark='立项 / 审批 / 电子归档', updated_at=NOW() WHERE code='contract' AND deleted=0;

-- 3. 星员生活区
UPDATE sso_application SET name='北极星门·员工门户', icon='/icons/portal.svg',     remark='信息展示 / 统一访问入口', updated_at=NOW() WHERE code='portal' AND deleted=0;
UPDATE sso_application SET name='北极星空·员工社区', icon='/icons/forum.svg',      remark='员工交流 / 开放讨论区', updated_at=NOW() WHERE code='forum' AND deleted=0;

-- 4. 核对
SELECT code, name, icon, remark FROM sso_application WHERE deleted=0 ORDER BY sort, code;
SELECT COUNT(*) AS missing_icon FROM sso_application
 WHERE deleted=0 AND (icon IS NULL OR icon NOT LIKE '/icons/%.svg');
