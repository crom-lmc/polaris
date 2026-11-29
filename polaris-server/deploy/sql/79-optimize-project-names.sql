-- 79-optimize-project-names.sql
-- 优化项目名称为更贴近真实业务的命名：
--   采购类：2026年 + 具体场景 + 采购项目（如 2026年中秋节员工礼品采购项目）
--   销售类：客户公司名 + 系统/服务 + 项目（如 陕西德科ERP软件销售项目）
-- 幂等：按 id + 原 name 精确匹配，重复执行不会二次修改
-- 执行前需备份 polaris_contract.contract_project

UPDATE polaris_contract.contract_project
   SET name = '2026年度办公用品集中采购项目', updated_at = NOW()
 WHERE id = 2026112600000030001 AND name = '办公用品集中采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年度文具耗材框架采购项目', updated_at = NOW()
 WHERE id = 2026112600000030002 AND name = '文具耗材年度采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年办公设备更新换代采购项目', updated_at = NOW()
 WHERE id = 2026112600000030003 AND name = '办公设备更新采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年度打印耗材框架协议采购项目', updated_at = NOW()
 WHERE id = 2026112600000030004 AND name = '打印耗材框架采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年中秋节员工礼品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030005 AND name = '节日礼品员工福利采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年中秋员工福利礼品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030006 AND name = '中秋礼品采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年春节年货员工福利采购项目', updated_at = NOW()
 WHERE id = 2026112600000030007 AND name = '春节年货福利采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年度员工生日福利礼品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030008 AND name = '员工生日福利采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年度商务接待礼品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030009 AND name = '商务接待礼品采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年公司十周年庆典纪念品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030010 AND name = '周年庆典纪念品采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年办公家具焕新采购项目', updated_at = NOW()
 WHERE id = 2026112600000030011 AND name = '办公家具焕新采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年度IT设备集中采购项目', updated_at = NOW()
 WHERE id = 2026112600000030012 AND name = 'IT 设备集中采购' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年第二季度办公用品补采项目', updated_at = NOW()
 WHERE id = 2026112600000030013 AND name = '办公用品集中采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年下半年文具耗材采购补充项目', updated_at = NOW()
 WHERE id = 2026112600000030014 AND name = '文具耗材年度采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年第二批办公设备更新采购项目', updated_at = NOW()
 WHERE id = 2026112600000030015 AND name = '办公设备更新采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年度打印耗材二次框架采购项目', updated_at = NOW()
 WHERE id = 2026112600000030016 AND name = '打印耗材框架采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年国庆节员工福利礼品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030017 AND name = '节日礼品员工福利采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年中秋节客户答谢礼品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030018 AND name = '中秋礼品采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2027年春节年货员工福利采购项目', updated_at = NOW()
 WHERE id = 2026112600000030019 AND name = '春节年货福利采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年下半年员工生日福利采购项目', updated_at = NOW()
 WHERE id = 2026112600000030020 AND name = '员工生日福利采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年下半年商务接待礼品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030021 AND name = '商务接待礼品采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年度客户答谢纪念品采购项目', updated_at = NOW()
 WHERE id = 2026112600000030022 AND name = '周年庆典纪念品采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年第二批办公家具焕新采购项目', updated_at = NOW()
 WHERE id = 2026112600000030023 AND name = '办公家具焕新采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年第二批IT设备集中采购项目', updated_at = NOW()
 WHERE id = 2026112600000030024 AND name = 'IT 设备集中采购（第2批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年第四季度办公用品集中采购项目', updated_at = NOW()
 WHERE id = 2026112600000030025 AND name = '办公用品集中采购（第3批）' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西华信科技办公软件服务项目', updated_at = NOW()
 WHERE id = 2026112600000030026 AND name = '企业办公软件服务项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安云图信息云服务订阅项目', updated_at = NOW()
 WHERE id = 2026112600000030027 AND name = '云服务订阅销售项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西数联科技数据接口服务项目', updated_at = NOW()
 WHERE id = 2026112600000030028 AND name = '数据接口服务项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安智数信息行业数据分析服务项目', updated_at = NOW()
 WHERE id = 2026112600000030029 AND name = '行业数据分析服务项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西德科ERP软件销售项目', updated_at = NOW()
 WHERE id = 2026112600000030030 AND name = 'ERP 软件销售项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安瑞成OA系统建设项目', updated_at = NOW()
 WHERE id = 2026112600000030031 AND name = 'OA 系统销售项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西恒信CRM系统销售项目', updated_at = NOW()
 WHERE id = 2026112600000030032 AND name = 'CRM 软件销售项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安协同云科技协同办公平台项目', updated_at = NOW()
 WHERE id = 2026112600000030033 AND name = '协同办公云销售项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西新辰企业邮箱服务项目', updated_at = NOW()
 WHERE id = 2026112600000030034 AND name = '企业邮箱服务销售项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安数智BI分析平台项目', updated_at = NOW()
 WHERE id = 2026112600000030035 AND name = 'BI 分析服务销售项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西盛唐商贸电商平台开发项目', updated_at = NOW()
 WHERE id = 2026112600000030036 AND name = '电商平台开发外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安云数数据中台建设项目', updated_at = NOW()
 WHERE id = 2026112600000030037 AND name = '数据中台开发外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西优品小程序定制开发项目', updated_at = NOW()
 WHERE id = 2026112600000030038 AND name = '小程序定制开发外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安博远Web系统开发项目', updated_at = NOW()
 WHERE id = 2026112600000030039 AND name = 'Web 系统开发外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西互动移动端应用开发项目', updated_at = NOW()
 WHERE id = 2026112600000030040 AND name = '移动端开发外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安软通Java开发驻场服务项目', updated_at = NOW()
 WHERE id = 2026112600000030041 AND name = 'Java 开发驻场外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西创想前端开发驻场项目', updated_at = NOW()
 WHERE id = 2026112600000030042 AND name = '前端开发驻场外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安恒运维系统运维外包项目', updated_at = NOW()
 WHERE id = 2026112600000030043 AND name = '系统运维外包服务项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西质控功能测试外包项目', updated_at = NOW()
 WHERE id = 2026112600000030044 AND name = '功能测试外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安中控7×24运维值守项目', updated_at = NOW()
 WHERE id = 2026112600000030045 AND name = '7×24 运维值守外包项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西德科ERP系统二次开发项目', updated_at = NOW()
 WHERE id = 2026112600000030046 AND name = 'ERP 系统二次开发项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安瑞成OA系统二次开发项目', updated_at = NOW()
 WHERE id = 2026112600000030047 AND name = 'OA 系统二次开发项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西财务通财务系统对接开发项目', updated_at = NOW()
 WHERE id = 2026112600000030048 AND name = '财务系统对接二开项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '西安人力云EHR系统对接项目', updated_at = NOW()
 WHERE id = 2026112600000030049 AND name = 'EHR 系统对接二开项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '陕西恒信业务流程改造项目', updated_at = NOW()
 WHERE id = 2026112600000030050 AND name = '业务流程改造二开项目' AND deleted = 0;

UPDATE polaris_contract.contract_project
   SET name = '2026年北极星平台服务器扩容项目', updated_at = NOW()
 WHERE id = 2126581696968982529 AND name = '北极星服务器扩容项目' AND deleted = 0;
