-- 313-ehr-regularize-resign-draft.sql
-- 转正/离职申请支持「草稿态」：status=9 表示草稿（未发起审批、未改员工档案状态，可编辑后续提交/删除）。
-- 与请假/加班的草稿口径一致（ehr_leave.status=9）。
-- 说明：status 为 tinyint，草稿值 9 无需改表结构，仅更新字段注释，纯文档性迁移、可重复执行。
-- 配套代码：RegularizeApplyServiceImpl / ResignApplyServiceImpl 的 STATUS_DRAFT=9、
--   submit(draft/draftId/resubmitId)、deleteDraft；App 转正/离职自助页。

ALTER TABLE `ehr_regularize_apply`
  MODIFY COLUMN `status` tinyint(4) NOT NULL DEFAULT '0'
  COMMENT '9草稿 0审批中 1已通过 2已驳回 3已撤销';

ALTER TABLE `ehr_resign_apply`
  MODIFY COLUMN `status` tinyint(4) NOT NULL DEFAULT '0'
  COMMENT '9草稿 0待交接 1已通过 2已驳回 3已撤销 4待人事中心审批';

-- 验证
SELECT column_name, column_comment FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name IN ('ehr_regularize_apply','ehr_resign_apply')
  AND column_name = 'status';
