-- 194 资产领用途途改为字典下拉（2026-12-05）
-- 用途由自由文本改为从 settings 字典 asset.use.purpose 选择；选「其他」时可补充说明，提交时拼成「其他：说明」。
-- 存量领用单的自由文本用途保持原值，不篡改测试数据；只影响新增单据的下拉候选。
-- 全部语句幂等，可重复执行；执行前请备份 settings.cfg_dict_type / cfg_dict_item。

USE `settings`;

-- 字典类型（与 asset.use.kind 同属 asset 应用）
INSERT IGNORE INTO `cfg_dict_type` (`id`,`code`,`name`,`app_code`,`remark`,`built_in`,`status`,`deleted`)
VALUES (2128906000000000002, 'asset.use.purpose', '资产领用途途', 'asset', '领用单用途下拉值域；「其他」允许补充说明', 0, 1, 0);

-- 字典项：常用 10 项，含兜底「其他」。value 保存后不可改，故使用 INSERT IGNORE 且幂等。
INSERT IGNORE INTO `cfg_dict_item` (`id`,`type_code`,`value`,`label`,`sort`,`status`,`remark`,`built_in`,`deleted`)
VALUES
  (2128906000000000021, 'asset.use.purpose', '日常办公',   '日常办公',   1, 1, '常规岗位办公使用，默认常用项', 0, 0),
  (2128906000000000022, 'asset.use.purpose', '新员工入职', '新员工入职', 2, 1, '入职配发电脑/设备等', 0, 0),
  (2128906000000000023, 'asset.use.purpose', '项目专用',   '项目专用',   3, 1, '特定项目专项使用，建议配合备注标明项目', 0, 0),
  (2128906000000000024, 'asset.use.purpose', '岗位调整',   '岗位调整',   4, 1, '内部调岗、部门变动后重新配置', 0, 0),
  (2128906000000000025, 'asset.use.purpose', '设备更换',   '设备更换',   5, 1, '旧设备损坏或升级替换', 0, 0),
  (2128906000000000026, 'asset.use.purpose', '临时借用',   '临时借用',   6, 1, '短期借用，需配合领用类型「借用」并填预计归还日期', 0, 0),
  (2128906000000000027, 'asset.use.purpose', '出差/外勤',  '出差/外勤',  7, 1, '外出办公携带', 0, 0),
  (2128906000000000028, 'asset.use.purpose', '会议/接待',  '会议/接待',  8, 1, '会议、客户接待使用', 0, 0),
  (2128906000000000029, 'asset.use.purpose', '培训/演示',  '培训/演示',  9, 1, '培训、产品演示', 0, 0),
  (2128906000000000030, 'asset.use.purpose', '其他',       '其他',      10, 1, '兜底项，选择后允许补充说明', 0, 0);
