-- 325-ai-p0-fix.sql
-- AI 助手 P0 稳定性修复：清理逻辑删除 tombstone、停用空置高单价模型与空切片知识源、校正同步状态
-- 幂等：仅 UPDATE / DELETE，重复执行不产生重复数据；执行前备份配置表。
-- 生产执行：106 MySQL polaris_ai 库；中文 SQL 必须 --default-character-set=utf8mb4。

USE `polaris_ai`;

CREATE TABLE IF NOT EXISTS `bak_325_ai_source_config` LIKE `ai_source_config`;
INSERT IGNORE INTO `bak_325_ai_source_config` SELECT * FROM `ai_source_config`;
CREATE TABLE IF NOT EXISTS `bak_325_ai_model_config` LIKE `ai_model_config`;
INSERT IGNORE INTO `bak_325_ai_model_config` SELECT * FROM `ai_model_config`;

-- 1. 清理历史逻辑删除 tombstone：uk_ai_chunk_src 含 deleted，旧逻辑删除留下的行会让替换切片撞键。
--    代码已改为按 source_key + source_id 物理删除旧切片，本语句用于一次性清理存量 deleted=1 行。
DELETE FROM `ai_knowledge_chunk` WHERE `deleted` = 1;

-- 2. 停用 0 调用、单价为 hy4-flash 12 倍的 hy4-standard（保留配置行，可随时重新启用）
UPDATE `ai_model_config`
   SET `enabled` = 0, `health` = '已停用', `updated_at` = NOW()
 WHERE `model_key` = 'hy4-standard' AND `deleted` = 0;

-- 3. 停用没有解析入库入口、切片恒为 0 的 policy 制度文件源
UPDATE `ai_source_config`
   SET `enabled` = 0, `state` = '已停用', `updated_at` = NOW()
 WHERE `source_key` = 'policy' AND `deleted` = 0;

-- 4. 校正其余知识源展示状态，与同步结果回写口径一致
UPDATE `ai_source_config` SET `state` = '只读', `updated_at` = NOW()
 WHERE `source_key` = 'summary' AND `deleted` = 0 AND `enabled` = 1;
UPDATE `ai_source_config` SET `state` = '已启用', `updated_at` = NOW()
 WHERE `source_key` IN ('wiki', 'cms') AND `deleted` = 0 AND `enabled` = 1;

SELECT '325 ai p0 fix done' AS result;
