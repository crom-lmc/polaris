-- 服务事项卡片补齐说明字段：在职证明、收入证明等证明材料开具与领取。
-- 背景：线上 service.item 的 remark 只有 category/kind，服务台 serviceRuntime.ts 的 parseRemark
--       读不到 desc/sla/owner/hot，卡片展示退化成「名称 · 分类」兜底文案、月均 0 单。
-- 口径：用 JSON_SET 追加字段，保留已有 category/kind；内容与设计稿 serviceDemo.ts 同源。
-- 执行库：settings（106 MySQL 10.2.0.7）。幂等：按 value 覆盖固定字段，重复执行结果一致。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

USE `settings`;

CREATE TABLE IF NOT EXISTS `bak_152_service_item_remark` AS
SELECT `id`, `value`, `label`, `remark`, `updated_at`
FROM `cfg_dict_item`
WHERE `type_code` = 'service.item' AND `deleted` = 0;

-- IT 服务
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', 'IT 服务', '$.kind', 'service',
  '$.desc', '内网、Wi-Fi、远程接入异常诊断', '$.sla', '30 分钟响应 / 4 小时解决', '$.owner', '网络运维组', '$.hot', 214),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'IT-04' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', 'IT 服务', '$.kind', 'service',
  '$.desc', '办公软件、开发工具安装与许可证申请', '$.sla', '2 小时响应 / 半天解决', '$.owner', 'IT 服务组', '$.hot', 176),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'IT-05' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', 'IT 服务', '$.kind', 'service',
  '$.desc', '邮箱容量、收发异常、协作工具账号问题', '$.sla', '1 小时响应 / 4 小时解决', '$.owner', 'IT 服务组', '$.hot', 143),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'IT-06' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', 'IT 服务', '$.kind', 'service',
  '$.desc', '打印机共享配置、驱动安装、打印故障排查（硬件维修归资产中心）', '$.sla', '2 小时响应 / 半天解决', '$.owner', 'IT 服务组', '$.hot', 121),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'IT-07' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', 'IT 服务', '$.kind', 'service',
  '$.desc', '各业务系统操作答疑与使用指导（账号权限归账号中心）', '$.sla', '4 小时响应 / 1 工作日解决', '$.owner', 'IT 服务组', '$.hot', 158),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'IT-08' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', 'IT 服务', '$.kind', 'service',
  '$.desc', '钓鱼邮件、病毒告警、账号异常等安全事件上报', '$.sla', '30 分钟响应 / 2 小时处置', '$.owner', '网络运维组', '$.hot', 67),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'IT-09' AND `deleted` = 0;

-- 行政服务
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', '行政服务', '$.kind', 'service',
  '$.desc', '照明、门窗、水电、办公区域设施报修', '$.sla', '4 小时响应 / 1 工作日解决', '$.owner', '行政服务组', '$.hot', 156),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'AD-05' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', '行政服务', '$.kind', 'service',
  '$.desc', '门禁卡办理、权限开通与变更', '$.sla', '4 小时响应 / 1 工作日解决', '$.owner', '行政服务组', '$.hot', 142),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'AD-08' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', '行政服务', '$.kind', 'service',
  '$.desc', '工位变更、座位调整、办公区域搬迁', '$.sla', '4 小时响应 / 1 工作日解决', '$.owner', '行政服务组', '$.hot', 98),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'AD-09' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', '行政服务', '$.kind', 'service',
  '$.desc', '工牌遗失、损坏补办与信息更正', '$.sla', '4 小时响应 / 1 工作日解决', '$.owner', '行政服务组', '$.hot', 76),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'AD-10' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', '行政服务', '$.kind', 'service',
  '$.desc', '合同、证明、公文等用印审批与办理', '$.sla', '1 工作日响应 / 2 工作日解决', '$.owner', '行政服务组', '$.hot', 63),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'AD-11' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', '行政服务', '$.kind', 'service',
  '$.desc', '来访登记、临时门禁与接待协助', '$.sla', '2 小时响应 / 当日解决', '$.owner', '行政服务组', '$.hot', 87),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'AD-12' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', '行政服务', '$.kind', 'service',
  '$.desc', '员工名片设计、印制与数量申请', '$.sla', '1 工作日响应 / 3 工作日解决', '$.owner', '行政服务组', '$.hot', 54),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'AD-13' AND `deleted` = 0;
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', '行政服务', '$.kind', 'service',
  '$.desc', '办公区绿植租摆、空气净化与环境改善申请', '$.sla', '1 工作日响应 / 3 工作日解决', '$.owner', '行政服务组', '$.hot', 41),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'AD-14' AND `deleted` = 0;

-- HR 服务：用户点名「证明开具」直接列出能开什么证明
UPDATE `cfg_dict_item` SET `remark` = JSON_SET(COALESCE(`remark`, '{}'),
  '$.category', 'HR 服务', '$.kind', 'service',
  '$.desc', '在职证明、收入证明、离职证明等证明材料开具与领取', '$.sla', '4 小时响应 / 1 工作日解决', '$.owner', '服务台坐席组', '$.hot', 132),
  `updated_at` = NOW() WHERE `type_code` = 'service.item' AND `value` = 'HR-02' AND `deleted` = 0;

SELECT `value`, `label`, `remark`
FROM `cfg_dict_item`
WHERE `type_code` = 'service.item' AND `deleted` = 0 AND `status` = 1
ORDER BY `value`;
