-- 337 将 2026-12-30 新上传的「模拟声浪.apk」(196.8KB) 单文件可见性改为 PUBLIC（幂等）
-- 仅调整该条文件元数据，不改 app_apk 存储策略（force_private 仍保持 1，影响后续上传）
UPDATE polaris_file.file_object
SET visibility = 'PUBLIC'
WHERE id = 396568313540513792
  AND original_name = '模拟声浪.apk'
  AND size = 201473
  AND visibility = 'PRIVATE';
