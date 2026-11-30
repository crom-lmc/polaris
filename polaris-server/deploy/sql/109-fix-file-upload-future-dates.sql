-- 109-fix-file-upload-future-dates.sql
-- 修复造数附件的「未来上传日期」：file_object.created_at 被当成业务单据创建时间，
-- 而 2026-12 ~ 2027-06 的付款/应收应付/验收等业务单据日期仍在未来，
-- 导致文件服务概览「附件上传统计」出现 2027 年。
-- 口径：附件上传日期不能晚于当前时间，统一截到 NOW()；只改文件元数据，不改业务单据日期。
-- 幂等：修复后再次执行 UPDATE 影响 0 行；备份表用 CREATE TABLE IF NOT EXISTS，可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 < 109-fix-file-upload-future-dates.sql

-- 备份（DDL 隐式提交，放在事务外）
CREATE TABLE IF NOT EXISTS polaris_file.bak_109_file_object_future AS
SELECT * FROM polaris_file.file_object WHERE created_at > NOW();

START TRANSACTION;

SELECT COUNT(*) AS future_rows_before, MIN(created_at) AS min_at, MAX(created_at) AS max_at
FROM polaris_file.file_object WHERE created_at > NOW();

UPDATE polaris_file.file_object
SET created_at = NOW()
WHERE created_at > NOW();

SELECT COUNT(*) AS future_rows_after FROM polaris_file.file_object WHERE created_at > NOW();
SELECT DATE(created_at) AS day, COUNT(*) AS cnt
FROM polaris_file.file_object
WHERE created_at >= CURDATE()
GROUP BY DATE(created_at) ORDER BY day DESC;

COMMIT;
