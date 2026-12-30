-- 328-ai-remove-policy-source.sql
-- 彻底移除空置的制度文件（policy）知识源：
--   ai_policy_document 恒为 0 行、无 PDF/DOCX 解析入库入口，制度问答已由 wiki / CMS 覆盖；
--   清理配置行、空跑同步日志与空表，避免知识源列表出现「0 切片」僵尸项及每日 08:00 无效调度。
-- 幂等：DELETE / DROP TABLE IF EXISTS，可重复执行；清理前自动备份配置与同步日志。
-- 生产执行：106 MySQL polaris_ai 库；中文 SQL 必须 --default-character-set=utf8mb4。

USE `polaris_ai`;

CREATE TABLE IF NOT EXISTS `bak_328_ai_source_config` LIKE `ai_source_config`;
INSERT IGNORE INTO `bak_328_ai_source_config` SELECT * FROM `ai_source_config`;

CREATE TABLE IF NOT EXISTS `bak_328_ai_sync_log` LIKE `ai_sync_log`;
INSERT IGNORE INTO `bak_328_ai_sync_log` SELECT * FROM `ai_sync_log` WHERE `source_key` = 'policy';

DELETE FROM `ai_knowledge_chunk` WHERE `source_key` = 'policy';
DELETE FROM `ai_sync_log` WHERE `source_key` = 'policy';
DELETE FROM `ai_source_config` WHERE `source_key` = 'policy';
DROP TABLE IF EXISTS `ai_policy_document`;
