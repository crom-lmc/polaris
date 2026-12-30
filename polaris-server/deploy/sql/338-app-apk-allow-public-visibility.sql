-- 338 修复 app_apk 上传时显式选择「公开」仍被强制置为 PRIVATE 的问题
-- 根因：FileServiceImpl.upload() 对 force_private=1 无条件覆盖 visibility；
-- 改为 force_private=0 且 default_visibility 保持 PRIVATE：默认仍私有，显式选 PUBLIC 时生效。
-- 其余业务策略不动，纯配置变更无需重启应用（policy 每次查库）。
UPDATE polaris_file.file_storage_policy
SET force_private = 0,
    default_visibility = 'PRIVATE',
    remark = 'App 版本更新 APK；默认私有，上传时可显式选公开；覆盖版本时清理旧文件'
WHERE biz_type = 'app_apk'
  AND force_private = 1;
