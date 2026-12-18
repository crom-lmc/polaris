-- 论坛经验流水表（幂等，可重复执行）
-- 背景：历史经验只累加在 forum_member.experience，无明细。本脚本只建表。
-- 历史回填见 deploy/seed/gen_forum_experience_log.py：按现有发帖/评论生成流水，
-- 合计精确等于会员当前 experience（历史规则调整过，按规则重算会偏高，故按行为时间倒序记账到当前值为止），
-- 若行为全部计入仍不足则补一行「历史经验补录」差额。回填行 rule_key 用 MIGRATE/MAKEUP 标记，便于幂等重跑。
-- 新增经验：ExperienceServiceImpl.grant() 在发帖/评论时实时 insert 一行（rule_key=POST/COMMENT）。
-- 明细查询：RewardService 的 experienceLogs / likedByMe / likedMe / checkins。

CREATE TABLE IF NOT EXISTS forum.forum_experience_log (
  id           BIGINT       NOT NULL COMMENT '雪花ID',
  account_id   BIGINT       NOT NULL COMMENT '获得经验账号ID',
  rule_key     VARCHAR(32)  NOT NULL COMMENT '规则标识：POST发帖/COMMENT评论/MIGRATE历史迁移/MAKEUP补差',
  experience   INT          NOT NULL COMMENT '本次经验值',
  biz_id       VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '关联业务ID（帖子/评论ID）',
  remark       VARCHAR(160) NOT NULL DEFAULT '' COMMENT '说明',
  created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '获得时间（行为发生时间）',
  PRIMARY KEY (id),
  KEY idx_exp_account (account_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='论坛经验流水（只增，明细可追溯）';
