-- 服务台富文本正文插图存储策略。
-- 问题描述/处理记录富文本里的图片需要长期匿名可读，不能用 15 分钟签名 URL，
-- 也不能复用强制私有的 service_attachment（SQL146 force_private=1）。
-- 本脚本仿 forum_post 的 PUBLIC 策略，上传后由 service 后端注册 forum legacy 稳定别名，
-- 浏览器经网关 forum-file-legacy 路由匿名读取（该链路已生产验证）。
-- 执行库：polaris_file（106 MySQL 10.2.0.7，file 服务 209 连此库）。
-- 幂等：固定 ID + INSERT IGNORE + biz_type 唯一键，重复执行不产生重复行、不覆盖人工修改。

CREATE TABLE IF NOT EXISTS `polaris_file`.`bak_181_file_storage_policy` AS SELECT * FROM `polaris_file`.`file_storage_policy`;

INSERT IGNORE INTO `polaris_file`.`file_storage_policy`
  (`id`,`biz_type`,`biz_name`,`max_size_mb`,`allowed_ext`,`default_visibility`,`force_private`,`quota_gb`,`ttl_days`,`enabled`,`remark`,`created_at`)
VALUES
  (9200000000000000013,'service_inline_image','服务台正文插图',10,
   'jpg,jpeg,png,gif,webp','PUBLIC',0,0,0,1,
   '服务台问题描述/处理记录富文本插图，公开可读；上传后注册 forum legacy 稳定别名长期访问',NOW());

SELECT biz_type, biz_name, max_size_mb, allowed_ext, default_visibility, force_private, enabled
FROM `polaris_file`.`file_storage_policy`
WHERE biz_type = 'service_inline_image';
