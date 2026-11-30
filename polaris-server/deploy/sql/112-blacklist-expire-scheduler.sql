-- 供应商黑名单：按日期拉黑到期自动解除
-- 由 polaris-job 调度中心派发到 contract 执行器，contract 服务需发布 BlacklistExpireJob 后才会生效。
-- 调度只负责把 status=ACTIVE 且 end_date < 今天 的记录归档为 RELEASED（写 release_reason / released_at）；
-- 业务拦截本身仍按日期动态判断，即使调度未跑也不会误拦。
SET NAMES utf8mb4;

INSERT IGNORE INTO `polaris_job`.`job_info`
  (`id`,`app_code`,`name`,`handler`,`description`,`trigger_type`,`cron_expr`,`interval_sec`,
   `timeout_sec`,`retry_times`,`retry_interval_sec`,`route_strategy`,`block_strategy`,`params`,
   `status`,`next_fire_time`,`owner_account_id`,`lock_version`,`deleted`,`created_at`,`updated_at`)
VALUES (910000000000000021,'contract','供应商黑名单到期自动解除','contractBlacklistExpire',
        '按日期拉黑的供应商 end_date 到期后自动归档为已移出，无需人工审批',
        'CRON','0 5 1 * * ?',NULL,300,0,30,'ROUND','DISCARD','{}',1,
        TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 1 DAY), '01:05:00'),NULL,0,0,NOW(),NOW());

-- 幂等修正：重复执行只纠正配置，不覆盖 next_fire_time（由调度器按 cron 推进）
UPDATE `polaris_job`.`job_info`
SET `name`='供应商黑名单到期自动解除',
    `description`='按日期拉黑的供应商 end_date 到期后自动归档为已移出，无需人工审批',
    `trigger_type`='CRON', `cron_expr`='0 5 1 * * ?', `status`=1, `updated_at`=NOW()
WHERE `app_code`='contract' AND `handler`='contractBlacklistExpire' AND `deleted`=0;

-- 兜底：调度器只认领 next_fire_time 非空的任务，历史上被清空的补回
UPDATE `polaris_job`.`job_info`
SET `next_fire_time`=TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 1 DAY), '01:05:00')
WHERE `app_code`='contract' AND `handler`='contractBlacklistExpire' AND `deleted`=0
  AND `next_fire_time` IS NULL;

SELECT `id`,`app_code`,`handler`,`trigger_type`,`cron_expr`,`next_fire_time`,`status`
FROM `polaris_job`.`job_info`
WHERE `app_code`='contract' AND `handler`='contractBlacklistExpire' AND `deleted`=0;
