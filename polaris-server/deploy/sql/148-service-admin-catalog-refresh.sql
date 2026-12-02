-- 服务台服务事项收敛：只保留「其它应用没有的功能」。
-- 执行库：settings（106 MySQL 10.2.0.7，settings 服务连此库）。
-- 幂等：固定 ID + INSERT IGNORE + 按 value 停用重复执行不新增；历史事项只停用不删除，避免旧工单事项编码悬空。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

USE `settings`;

CREATE TABLE IF NOT EXISTS `bak_148_cfg_dict_item` AS SELECT * FROM `cfg_dict_item`;

-- 与其它应用能力重叠的事项一律停用（只停用不删除，历史工单编码仍可解析）：
--   办公用品申领 / 资产领用            → 北极星仓·资产中心
--   会议室预约                        → 北极星会·会议应用
--   车辆使用 / 物品采购 / 快递收发    → 不再作为服务台入口
--   账号开通 / 权限变更               → 账号中心（账号/角色/权限管理）
--   设备报修                          → 资产中心维修单
--   入离职手续 / 证明开具 / 薪资社保咨询 → 人事中心（离职、工作证明下载、薪酬社保）
UPDATE `cfg_dict_item`
SET `status` = 0, `updated_at` = NOW()
WHERE `type_code` = 'service.item'
  AND `value` IN (
    'IT-01', 'IT-02', 'IT-03',
    'AD-01', 'AD-02', 'AD-03', 'AD-04', 'AD-06', 'AD-07',
    'HR-01', 'HR-02', 'HR-03'
  )
  AND `deleted` = 0;

-- HR 服务分类下事项已全部收敛到人事中心，分类本身不再出现在提交页。
UPDATE `cfg_dict_item`
SET `status` = 0, `updated_at` = NOW()
WHERE `type_code` = 'service.category' AND `value` = 'HR' AND `deleted` = 0;

-- IT 服务重新排序：网络故障、软件安装排到前列，避免使用已停用编码的显示顺序。
UPDATE `cfg_dict_item`
SET `sort` = 1, `updated_at` = NOW()
WHERE `type_code` = 'service.item' AND `value` = 'IT-04' AND `deleted` = 0;
UPDATE `cfg_dict_item`
SET `sort` = 2, `updated_at` = NOW()
WHERE `type_code` = 'service.item' AND `value` = 'IT-05' AND `deleted` = 0;

-- 办公环境维修属于房屋/水电/照明/门窗设施报修，不在资产中心固定资产台账内，保留为服务台行政入口；
-- remark.kind 由 asset-repair 修正为 service，避免误关联资产卡片。
UPDATE `cfg_dict_item`
SET `remark` = '{"category":"行政服务","kind":"service"}', `sort` = 1, `updated_at` = NOW()
WHERE `type_code` = 'service.item' AND `value` = 'AD-05' AND `deleted` = 0;

-- 新增服务台自有事项（其它应用没有）：IT 支持类 + 行政后勤类。
INSERT IGNORE INTO `cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES
  (1520076,'service.item','IT-06','邮箱与协作工具',3,1,'{"category":"IT 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520077,'service.item','IT-07','打印服务支持',4,1,'{"category":"IT 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520078,'service.item','IT-08','业务系统使用咨询',5,1,'{"category":"IT 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520079,'service.item','IT-09','信息安全事件上报',6,1,'{"category":"IT 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520071,'service.item','AD-08','门禁权限申请',2,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520072,'service.item','AD-09','工位调整申请',3,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520073,'service.item','AD-10','工牌补办',4,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520074,'service.item','AD-11','用印申请',5,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520075,'service.item','AD-12','访客接待申请',6,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520080,'service.item','AD-13','名片印制申请',7,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520081,'service.item','AD-14','办公区绿植与环境改善',8,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW());

SELECT `type_code`, `value`, `label`, `sort`, `status`
FROM `cfg_dict_item`
WHERE `type_code` IN ('service.category', 'service.item') AND `deleted` = 0
ORDER BY `type_code`, `sort`, `value`;
