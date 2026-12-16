-- 300 修复审批单号为空 + 补齐单号规则（MySQL 5.7 兼容 / 幂等）
--
-- 问题：截图「王浩然发起的费用报销审批」头部把报销业务单号 BX-20261128-000096
--       当成了审批单号显示。根因不是展示，而是该审批实例 appr_instance.appr_no 为空：
--         a) cfg_code_rule 缺少 appr_instance 单号规则时，ApprovalEngine.generateApprNo()
--            经 nextCode() 返回空串（未配置规则直接返回 ""），新发起的审批就没有审批单号；
--         b) 历史造数批次也有 appr_no 为空的行。
--       App 端 instanceNoOf = apprNo || bizNo，审批单号为空才降级拿业务单号冒充。
--
-- 口径：
--   1) 端点已改：审批单号为空时不再显示业务单号（宁可不显示，也不冒充）；
--   2) 本脚本补 cfg_code_rule 的 appr_instance 规则（prefix=SP / yyyyMMdd / 6位），
--      保证以后新发起的审批能生成 SP-YYYYMMDD-XXXXXX 单号；
--   3) 给 appr_no 为空/NULL 的历史审批单回填规范单号，日期取 created_at 的 yyyyMMdd，
--      流水用 700001 起。生产实测段位占用：00 段 000001~008444、90 段 900001~900879；
--      299 修复脏单号用 010001~053375（01~05 段），本脚本用 700001~705979（70 段），互不冲突；
--      另外 AP-OFFER / AP-Z 是招聘、转正业务自身前缀，属正常单号，不在本脚本范围；
--   4) 幂等：只命中 appr_no IS NULL OR appr_no='' 的行；规则用 INSERT...SELECT WHERE NOT EXISTS 仅补缺失；
--   5) 先备份受影响行到 bak_300_appr_no；主表 appr_no 无唯一索引，不会撞号报错；
--   6) 只改 appr_instance.appr_no 与单号规则，不动 bizNo / 业务关联 / 审批流转 / 权限。

USE settings;
SET NAMES utf8mb4;

-- 1) 单号规则：仅当 appr_instance 规则缺失时插入（已存在则不覆盖其当前 last_no，避免与现有单号倒退）
INSERT INTO cfg_code_rule
  (`id`, `app_code`, `table_name`, `remark`, `prefix`, `separator_char`, `seq_length`, `pad_zero`,
   `reset_monthly`, `start_no`, `date_format`, `expr_format`, `last_no`, `last_period`, `deleted`, `created_at`, `updated_at`)
SELECT 11799, 'settings', 'appr_instance', '审批实例', 'SP', '-', 6, 1, 0, 700001, 'yyyyMMdd',
       '{prefix}-{date}-{seq}', 700000, '', 0, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM (SELECT table_name, deleted FROM cfg_code_rule) c
                  WHERE c.table_name = 'appr_instance' AND c.deleted = 0);

-- 2) 备份受影响行（IF NOT EXISTS 保证重跑不覆盖首次备份）
CREATE TABLE IF NOT EXISTS bak_300_appr_no AS
SELECT id, appr_no AS old_appr_no, biz_no, created_at, biz_type, title, applicant_name
FROM appr_instance
WHERE appr_no IS NULL OR appr_no = '';

START TRANSACTION;

-- 3) 派生表先算好「id -> 新单号」再 JOIN 更新；@rn 按 created_at,id 稳定递增。
SET @rn = 700000;
UPDATE appr_instance i
JOIN (
  SELECT x.id,
         CONCAT('SP-', DATE_FORMAT(x.created_at, '%Y%m%d'), '-',
                LPAD(@rn := @rn + 1, 6, '0')) AS new_no
  FROM (
    SELECT id, created_at
    FROM appr_instance
    WHERE appr_no IS NULL OR appr_no = ''
    ORDER BY created_at, id
  ) x
) m ON i.id = m.id
SET i.appr_no = m.new_no,
    i.updated_at = NOW();

COMMIT;

-- 4) 单号规则 last_no 推进到本次回填最大值，避免新增审批与回填号重复
UPDATE cfg_code_rule
SET last_no = GREATEST(IFNULL(last_no, 0), @rn),
    updated_at = NOW()
WHERE table_name = 'appr_instance' AND deleted = 0;

-- 5) 校验（执行后应均为预期结果）
-- SELECT COUNT(*) AS left_empty FROM appr_instance WHERE appr_no IS NULL OR appr_no='';  -- 期望 0
-- SELECT id, biz_no, appr_no, created_at FROM appr_instance WHERE biz_no='BX-20261128-000096';
--   -> appr_no 应为 SP-20261128-70xxxx
-- SELECT table_name, prefix, expr_format, last_no FROM cfg_code_rule WHERE table_name='appr_instance';
