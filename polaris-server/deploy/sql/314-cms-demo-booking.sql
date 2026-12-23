-- 314-cms-demo-booking.sql
-- 推广平台「演示预约」落库到 CMS 库：公开提交 + 管理端分页查询/跟进状态。
-- 配套代码：polaris-cms-service module/demo（PublicDemoBookingController / AdminDemoBookingController）。

CREATE TABLE IF NOT EXISTS `cms_demo_booking` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `company` varchar(200) NOT NULL COMMENT '单位名称',
  `contact` varchar(200) NOT NULL COMMENT '联系人与方式',
  `topic` varchar(40) NOT NULL DEFAULT 'all' COMMENT '关注场景：all/hr/finance/mobile/openapi/custom',
  `note` varchar(1000) DEFAULT NULL COMMENT '补充说明',
  `source` varchar(40) NOT NULL DEFAULT 'landing' COMMENT '来源：landing',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0待联系 1已联系 2已关闭',
  `org_code` varchar(64) DEFAULT NULL COMMENT '所属组织编码（数据权限冗余字段）',
  `deleted` tinyint NOT NULL DEFAULT 0,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_created_at` (`created_at`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='推广平台演示预约';
