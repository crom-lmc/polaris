-- 186 - 服务目录调整：去掉 IT-05/06/08，补充电脑维修类事项。
-- 口径：用户截图点名删除「软件安装(IT-05) / 邮箱与协作工具(IT-06) / 业务系统使用咨询(IT-08)」；
--       在 IT 服务分类下补充常见电脑维修/运维场景，一级分类仍为 IT，不新增菜单页签。
-- 执行库：settings（字典）+ polaris_service（FAQ 指引）。
-- 幂等：删除前备份、固定 ID + NOT EXISTS 插入、FAQ 按固定 ID 覆盖更新；重复执行结果一致。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

SET NAMES utf8mb4;
USE `settings`;

-- 1. 备份被删除的三个事项（保留原始行供回溯，历史工单的 item_name 已落库不受影响）。
CREATE TABLE IF NOT EXISTS `bak_186_service_catalog_pc_repair` AS
SELECT `id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `updated_at`
FROM `cfg_dict_item`
WHERE `type_code` = 'service.item'
  AND `value` IN ('IT-05', 'IT-06', 'IT-08');

DELETE FROM `cfg_dict_item`
WHERE `type_code` = 'service.item'
  AND `value` IN ('IT-05', 'IT-06', 'IT-08')
  AND `deleted` = 0;

-- 2. 保留事项重新紧凑排序。
UPDATE `cfg_dict_item`
SET `sort` = 2, `updated_at` = NOW()
WHERE `type_code` = 'service.item' AND `value` = 'IT-07' AND `deleted` = 0;

UPDATE `cfg_dict_item`
SET `sort` = 3, `updated_at` = NOW()
WHERE `type_code` = 'service.item' AND `value` = 'IT-09' AND `deleted` = 0;

-- 3. 新增电脑维修类事项：覆盖开机/系统/性能/硬件/电源/外设/数据迁移/新机初始化。
--    重点场景不穷举，后续可继续在配置中心按同范式追加。
INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520090, 'service.item', 'IT-10', '电脑无法开机与蓝屏诊断', 4, 1,
  JSON_OBJECT('category', 'IT 服务', 'kind', 'service',
              'desc', '不开机、反复重启、蓝屏死机等故障诊断与处理',
              'sla', '30 分钟响应 / 4 小时解决', 'owner', 'IT 服务组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code` = 'service.item' AND `value` = 'IT-10');

INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520091, 'service.item', 'IT-11', '操作系统安装与重装', 5, 1,
  JSON_OBJECT('category', 'IT 服务', 'kind', 'service',
              'desc', 'Windows 系统安装、重装、升级与系统引导修复',
              'sla', '2 小时响应 / 1 工作日解决', 'owner', 'IT 服务组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code` = 'service.item' AND `value` = 'IT-11');

INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520092, 'service.item', 'IT-12', '电脑卡顿与散热清灰', 6, 1,
  JSON_OBJECT('category', 'IT 服务', 'kind', 'service',
              'desc', '运行缓慢、风扇异响、温度过高的检测、优化与清灰保养',
              'sla', '2 小时响应 / 1 工作日解决', 'owner', 'IT 服务组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code` = 'service.item' AND `value` = 'IT-12');

INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520093, 'service.item', 'IT-13', '硬盘内存主板故障检测', 7, 1,
  JSON_OBJECT('category', 'IT 服务', 'kind', 'service',
              'desc', '硬盘坏道、内存报错、主板接口异常的故障诊断与更换建议',
              'sla', '2 小时响应 / 1 工作日解决', 'owner', 'IT 服务组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code` = 'service.item' AND `value` = 'IT-13');

INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520094, 'service.item', 'IT-14', '笔记本电池与电源故障', 8, 1,
  JSON_OBJECT('category', 'IT 服务', 'kind', 'service',
              'desc', '电池不充电、续航骤降、电源适配器与充电接口异常排查',
              'sla', '2 小时响应 / 1 工作日解决', 'owner', 'IT 服务组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code` = 'service.item' AND `value` = 'IT-14');

INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520095, 'service.item', 'IT-15', '显示器与外设故障排查', 9, 1,
  JSON_OBJECT('category', 'IT 服务', 'kind', 'service',
              'desc', '显示器无信号、键鼠/摄像头/扩展坞等外设无法识别的排障',
              'sla', '2 小时响应 / 1 工作日解决', 'owner', 'IT 服务组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code` = 'service.item' AND `value` = 'IT-15');

INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520096, 'service.item', 'IT-16', '数据迁移与文件备份', 10, 1,
  JSON_OBJECT('category', 'IT 服务', 'kind', 'service',
              'desc', '换机/重装前的重要文件备份、迁移与完整性校验',
              'sla', '2 小时响应 / 1 工作日解决', 'owner', 'IT 服务组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code` = 'service.item' AND `value` = 'IT-16');

INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520097, 'service.item', 'IT-17', '新电脑初始化与办公环境配置', 11, 1,
  JSON_OBJECT('category', 'IT 服务', 'kind', 'service',
              'desc', '新机系统账号、邮箱客户端、常用办公软件与打印机的标准配置',
              'sla', '4 小时响应 / 1 工作日解决', 'owner', 'IT 服务组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code` = 'service.item' AND `value` = 'IT-17');

-- 4. FAQ 同步：182 中有 6 条仍引导提交 IT-05/06/08，删事项后改指向新增维修类事项，避免死链。
USE `polaris_service`;

CREATE TABLE IF NOT EXISTS `bak_186_svc_faq` AS
SELECT * FROM `svc_faq`
WHERE `id` IN (
  2200000000000000003, 2200000000000000004, 2200000000000000005,
  2200000000000000006, 2200000000000000009, 2200000000000000010
);

INSERT INTO `svc_faq`
  (`id`, `question`, `answer`, `item_code`, `help_count`, `enabled`, `org_code`, `created_at`, `updated_at`, `deleted`)
VALUES
  (2200000000000000003, '电脑无法开机或反复重启怎么办？',
   '先检查电源适配器、插座与显示器信号源，移除新接入的外设后再次开机；若能进入安全模式，记录蓝屏代码与发生时间。仍无法恢复请提交 IT-10 工单，并附设备编号、故障现象与截图；登记在册资产的硬件维修仍走资产中心。',
   'IT-10', 96, 1, 'XC0001', '2026-11-05 11:05:00', NOW(), 0),
  (2200000000000000004, '新电脑或重装系统后如何配置办公环境？',
   '请提交 IT-17 工单，注明设备编号、所需办公软件与账号；坐席按公司标准完成系统账号、邮箱客户端、常用办公软件与打印机配置。业务系统权限请通过账号中心单独申请。',
   'IT-17', 88, 1, 'XC0001', '2026-11-06 14:40:00', NOW(), 0),
  (2200000000000000005, '电脑频繁蓝屏、死机如何排查？',
   '记录蓝屏代码和发生频率，先清理磁盘空间并更新系统补丁与显卡驱动；如仍复现，请提交 IT-10 工单并附代码截图、设备编号及最近安装软件清单。',
   'IT-10', 76, 1, 'XC0001', '2026-11-08 09:35:00', NOW(), 0),
  (2200000000000000006, '电脑运行卡顿、风扇噪音大怎么办？',
   '打开任务管理器查看 CPU/内存/磁盘占用，关闭不必要的开机启动项；笔记本请确认散热口无遮挡。持续卡顿或温度异常请提交 IT-12 工单，坐席安排检测与清灰保养。',
   'IT-12', 64, 1, 'XC0001', '2026-11-10 16:25:00', NOW(), 0),
  (2200000000000000009, '换电脑或重装系统后如何迁移重要文件？',
   '请勿直接格式化旧盘。先提交 IT-16 工单，说明新旧设备编号、需迁移的目录与是否有加密文件；坐席会协助备份与恢复，并校验关键文件完整性。',
   'IT-16', 103, 1, 'XC0001', '2026-11-13 10:30:00', NOW(), 0),
  (2200000000000000010, '外接显示器或键鼠无法识别怎么办？',
   '先更换接口/线材并在另一台电脑上交叉验证；在 Windows 设置 → 系统 → 屏幕/蓝牙和其他设备中重新检测。仍异常请提交 IT-15 工单，附设备型号、接口类型与报错截图。',
   'IT-15', 67, 1, 'XC0001', '2026-11-15 13:55:00', NOW(), 0)
ON DUPLICATE KEY UPDATE
  `question` = VALUES(`question`),
  `answer` = VALUES(`answer`),
  `item_code` = VALUES(`item_code`),
  `updated_at` = VALUES(`updated_at`),
  `deleted` = 0;

-- 5. 校验
USE `settings`;
SELECT `value`, `label`, `sort`, `status`
FROM `cfg_dict_item`
WHERE `type_code` = 'service.item' AND `deleted` = 0
ORDER BY `sort`, `value`;

SELECT COUNT(*) AS stale_catalog
FROM `cfg_dict_item`
WHERE `type_code` = 'service.item'
  AND `value` IN ('IT-05', 'IT-06', 'IT-08')
  AND `deleted` = 0;

USE `polaris_service`;
SELECT COUNT(*) AS stale_faq
FROM `svc_faq`
WHERE `item_code` IN ('IT-05', 'IT-06', 'IT-08')
  AND `deleted` = 0;
