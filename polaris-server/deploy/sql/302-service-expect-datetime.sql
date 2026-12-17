-- ============================================================
-- 302 服务工单期望完成时间：date -> datetime（精确到分钟）
-- 背景：PC 与 App 的 SLA 算法均按工作小时算到分钟，原 date 类型
--       导致提交时被迫 slice(0,10) 截断，无法保留分钟。
-- 影响表：svc_ticket.expect_date
-- 兼容：MySQL ALTER 会把已有 '2026-12-17' 补成 '2026-12-17 00:00:00'，
--       历史数据不丢失；实体/DTO 同步由 LocalDate 改为 LocalDateTime。
-- ============================================================

ALTER TABLE `svc_ticket`
  MODIFY COLUMN `expect_date` datetime DEFAULT NULL COMMENT '期望完成时间（精确到分钟）';
