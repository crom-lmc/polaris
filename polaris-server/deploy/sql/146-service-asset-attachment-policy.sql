-- 服务台 / 资产中心附件存储策略补齐。
-- 文件中心「存储策略」原有 10 条（ehr/cms/forum/.../wiki），两个新应用缺失，
-- 上传附件会因无启用的 biz_type 策略被文件服务拒绝（8102）。本脚本幂等新增两条。
-- 执行库：polaris_file（106 MySQL 10.2.0.7，file 服务 209 连此库）。
-- 幂等：固定 ID + INSERT IGNORE + biz_type 唯一键，重复执行不产生重复行、不覆盖人工修改。

CREATE TABLE IF NOT EXISTS `polaris_file`.`bak_146_file_storage_policy` AS SELECT * FROM `polaris_file`.`file_storage_policy`;

INSERT IGNORE INTO `polaris_file`.`file_storage_policy`
  (`id`,`biz_type`,`biz_name`,`max_size_mb`,`allowed_ext`,`default_visibility`,`force_private`,`quota_gb`,`ttl_days`,`enabled`,`remark`,`created_at`)
VALUES
  (9200000000000000011,'service_attachment','服务台工单附件',20,
   'jpg,jpeg,png,gif,webp,pdf,doc,docx,xls,xlsx,zip,txt','PRIVATE',1,0,0,1,
   '服务台工单截图/日志附件强制私有，按工单参与人权限预览；业务表只存 file_id',NOW()),
  (9200000000000000012,'asset_attachment','资产中心业务附件',20,
   'jpg,jpeg,png,gif,webp,pdf,ofd,doc,docx,xls,xlsx,zip','PRIVATE',1,0,0,1,
   '资产入库验收/领用/维修/报废凭证附件强制私有，按单据权限预览；业务表只存 file_id',NOW());

SELECT biz_type, biz_name, max_size_mb, default_visibility, force_private, enabled
FROM `polaris_file`.`file_storage_policy`
WHERE biz_type IN ('service_attachment','asset_attachment')
ORDER BY biz_type;
