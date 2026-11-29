-- 80-contract-material-hardware.sql
-- 补充硬件/电脑类三级分类与物料，挂在现有 06 硬件设备类下
-- 新增 5 个二级、11 个三级分类、33 个物料
-- 编码规则：分类码沿用 06xx/06xxxx；物料码 = 三级分类码 + 6 位流水
-- 幂等：INSERT IGNORE，固定 ID 段，重复执行不产生重复数据
-- 执行前需备份 contract_material_category / contract_material

-- 二级分类
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022001,2026112700000021001,'0606','服务器与计算设备','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022002,2026112700000021001,'0607','移动终端设备','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022003,2026112700000021001,'0608','音视频会议设备','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022004,2026112700000021001,'0609','打印扫描设备','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022005,2026112700000021001,'0610','计算机核心配件','ENABLED','XC0001',NOW(),NOW(),0);

-- 三级分类
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022006,2026113000000022001,'060601','机架式服务器','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022007,2026113000000022001,'060602','塔式服务器','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022008,2026113000000022002,'060701','平板电脑','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022009,2026113000000022002,'060702','商用智能手机','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022010,2026113000000022003,'060801','视频会议终端','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022011,2026113000000022003,'060802','投影设备','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022012,2026113000000022004,'060901','打印机','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022013,2026113000000022004,'060902','扫描仪','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022014,2026113000000022005,'061001','CPU处理器','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022015,2026113000000022005,'061002','内存条','ENABLED','XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material_category (id,parent_id,code,name,status,org_code,created_at,updated_at,deleted) VALUES
(2026113000000022016,2026113000000022005,'061003','显卡','ENABLED','XC0001',NOW(),NOW(),0);

-- 物料
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023001,2026113000000022006,'060601000001','1U双路机架服务器','2×Xeon Silver/64G/1T SSD','台',28000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023002,2026113000000022006,'060601000002','2U四路机架服务器','4×Xeon Gold/128G/2T SSD','台',68000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023003,2026113000000022006,'060601000003','刀片服务器机箱','14槽位 冗余电源','台',45000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023004,2026113000000022007,'060602000001','入门塔式服务器','Xeon E-2300/16G/1T','台',9800,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023005,2026113000000022007,'060602000002','工作组塔式服务器','2×Xeon Silver/64G/2T','台',26000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023006,2026113000000022007,'060602000003','GPU塔式服务器','双GPU 256G/4T','台',85000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023007,2026113000000022008,'060701000001','商务平板电脑','11英寸 8+256G','台',3200,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023008,2026113000000022008,'060701000002','二合一笔记本平板','13英寸 i5/16G/512G','台',6800,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023009,2026113000000022008,'060701000003','工业三防平板','10英寸 IP67','台',5500,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023010,2026113000000022009,'060702000001','商用智能手机','6.7英寸 12+256G','部',3500,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023011,2026113000000022009,'060702000002','旗舰智能手机','6.8英寸 16+512G','部',5999,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023012,2026113000000022009,'060702000003','防爆智能手机','5.5英寸 IP68','部',4200,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023013,2026113000000022010,'060801000001','视频会议终端','1080P 一体化','台',6800,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023014,2026113000000022010,'060801000002','4K视频会议终端','4K30fps 多方会议','台',18000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023015,2026113000000022010,'060801000003','视频会议摄像机','4K 12倍变焦','台',5600,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023016,2026113000000022011,'060802000001','商务投影仪','4200流明 1080P','台',5800,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023017,2026113000000022011,'060802000002','激光投影仪','5000流明 4K','台',12000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023018,2026113000000022011,'060802000003','便携投影仪','2000流明 微型','台',2200,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023019,2026113000000022012,'060901000001','黑白激光打印机','A4 40ppm 双面','台',2200,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023020,2026113000000022012,'060901000002','彩色激光打印机','A4 30ppm','台',4800,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023021,2026113000000022012,'060901000003','大幅面打印机','A3 绘图','台',15000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023022,2026113000000022013,'060902000001','平板扫描仪','A4 2400dpi','台',1200,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023023,2026113000000022013,'060902000002','高速文档扫描仪','A4 60ppm 双面','台',6800,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023024,2026113000000022013,'060902000003','大幅面扫描仪','A0 600dpi','台',28000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023025,2026113000000022014,'061001000001','服务器CPU','Xeon Silver 16核','颗',4500,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023026,2026113000000022014,'061001000002','桌面CPU','i7-14700 20核','颗',2800,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023027,2026113000000022014,'061001000003','工作站CPU','Ryzen 9 16核','颗',3200,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023028,2026113000000022015,'061002000001','服务器内存','DDR5 32G ECC','条',1200,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023029,2026113000000022015,'061002000002','台式机内存','DDR5 16G 6000','条',450,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023030,2026113000000022015,'061002000003','笔记本内存','DDR5 16G 5600','条',480,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023031,2026113000000022016,'061003000001','工作站显卡','RTX 4060 8G','块',2800,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023032,2026113000000022016,'061003000002','专业计算显卡','RTX 4090 24G','块',16000,'XC0001',NOW(),NOW(),0);
INSERT IGNORE INTO polaris_contract.contract_material (id,category_id,code,name,spec,unit,reference_price,org_code,created_at,updated_at,deleted) VALUES
(2026113000000023033,2026113000000022016,'061003000003','服务器GPU卡','A16 48G','块',28000,'XC0001',NOW(),NOW(),0);
