-- 251 市场薪资基准 + 薪资档案按市场行情自动填充（2026-12-13）
-- 需求：给个人/全员生成薪资档案时，结合当下市场环境，按城市 + 岗位 + 工龄推荐基本/岗位/补贴/绩效/工龄五项。
-- 数据口径：人社部《基于市场招聘薪酬大数据的热门岗位和典型岗位薪酬数据（2026 年第三季度）》
--          （京津冀/长三角/珠三角数字岗位平均招聘薪酬）+ 公开招聘平台薪酬统计。
--          金额单位：元/月，为固定收入中位数 P50 及 P25/P75 区间；仅为定薪参考，HR 可维护本表后重新填充。
-- 城市归并：京津冀→北京，长三角→上海，珠三角→深圳，新一线→成都，其他→全国。
-- 幂等：表不存在才建；唯一键 (city, position_key, effective_from) + INSERT IGNORE，重复执行不覆盖 HR 已改数据。
-- 执行库：ehr（106 MySQL 实例）。

USE ehr;

-- ==================== 一、市场薪资基准表 ====================
CREATE TABLE IF NOT EXISTS `ehr_salary_market` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `city` varchar(64) NOT NULL COMMENT '基准档位：北京/上海/深圳/成都/全国',
  `position_key` varchar(100) NOT NULL COMMENT '标准岗位，通用兜底为 *',
  `position_alias` varchar(255) DEFAULT '' COMMENT '岗位别名，逗号分隔',
  `job_family` varchar(32) DEFAULT '' COMMENT 'TECH/PRODUCT/FUNCTION/OPERATION/MANUAL',
  `p25` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '25分位月薪（元）',
  `p50` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '50分位月薪（元），推荐取此档',
  `p75` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '75分位月薪（元）',
  `effective_from` varchar(7) NOT NULL DEFAULT '2026-10' COMMENT '生效年月 yyyy-MM',
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/INACTIVE',
  `remark` varchar(500) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_city_position_eff` (`city`, `position_key`, `effective_from`),
  KEY `idx_status_city` (`status`, `city`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='市场薪资基准：城市+岗位分位值，供薪资档案定薪参考';

-- 用变量生成雪花段固定 ID，避免手写 80 个 ID（MySQL 5.7 无窗口函数）
SET @i := 2026180000000000000;

INSERT IGNORE INTO `ehr_salary_market`
  (id, city, position_key, position_alias, job_family, p25, p50, p75, effective_from, status, remark)
SELECT @i := @i + 1, t.city, t.position_key, t.position_alias, t.job_family,
       t.p25, t.p50, t.p75, '2026-10', 'ACTIVE', t.remark
FROM (
  -- Java / 后端：京津冀 1.89 万、长三角 2.00 万、珠三角 1.98 万（2026Q3）
  SELECT '全国' city, 'Java开发工程师' position_key, 'Java,后端开发,软件开发工程师,服务端开发' position_alias, 'TECH' job_family, 13000 p25, 17500 p50, 23000 p75, '人社部2026Q3+招聘平台' remark
  UNION ALL SELECT '北京', 'Java开发工程师', 'Java,后端开发,软件开发工程师,服务端开发', 'TECH', 14000, 18900, 25000, '京津冀2026Q3'
  UNION ALL SELECT '上海', 'Java开发工程师', 'Java,后端开发,软件开发工程师,服务端开发', 'TECH', 15000, 20000, 26000, '长三角2026Q3'
  UNION ALL SELECT '深圳', 'Java开发工程师', 'Java,后端开发,软件开发工程师,服务端开发', 'TECH', 15000, 19800, 26000, '珠三角2026Q3'
  UNION ALL SELECT '成都', 'Java开发工程师', 'Java,后端开发,软件开发工程师,服务端开发', 'TECH', 11500, 15500, 20000, '新一线参考'
  -- 前端：京津冀 1.26 万、长三角 1.63 万、珠三角 1.46 万
  UNION ALL SELECT '全国', '前端开发工程师', '前端,Web前端,Vue开发,React开发', 'TECH', 9500, 13000, 17500, '人社部2026Q3'
  UNION ALL SELECT '北京', '前端开发工程师', '前端,Web前端,Vue开发,React开发', 'TECH', 9500, 12600, 17000, '京津冀2026Q3'
  UNION ALL SELECT '上海', '前端开发工程师', '前端,Web前端,Vue开发,React开发', 'TECH', 12000, 16300, 21500, '长三角2026Q3'
  UNION ALL SELECT '深圳', '前端开发工程师', '前端,Web前端,Vue开发,React开发', 'TECH', 11000, 14600, 19500, '珠三角2026Q3'
  UNION ALL SELECT '成都', '前端开发工程师', '前端,Web前端,Vue开发,React开发', 'TECH', 8500, 11500, 15500, '新一线参考'
  -- Python：京津冀 1.86 万
  UNION ALL SELECT '全国', 'Python开发工程师', 'Python,python,数据分析开发', 'TECH', 12000, 16000, 21000, '人社部2026Q3'
  UNION ALL SELECT '北京', 'Python开发工程师', 'Python,python,数据分析开发', 'TECH', 14000, 18600, 24500, '京津冀2026Q3'
  UNION ALL SELECT '上海', 'Python开发工程师', 'Python,python,数据分析开发', 'TECH', 14500, 19000, 25000, '长三角2026Q3'
  UNION ALL SELECT '深圳', 'Python开发工程师', 'Python,python,数据分析开发', 'TECH', 14000, 18500, 24500, '珠三角2026Q3'
  UNION ALL SELECT '成都', 'Python开发工程师', 'Python,python,数据分析开发', 'TECH', 10500, 14000, 18500, '新一线参考'
  -- 运维：京津冀 0.85 万、长三角 0.89 万、珠三角 1.04 万
  UNION ALL SELECT '全国', '运维工程师', '运维,系统运维,DevOps,SRE', 'TECH', 6500, 8500, 11500, '人社部2026Q3'
  UNION ALL SELECT '北京', '运维工程师', '运维,系统运维,DevOps', 'TECH', 6500, 8500, 11500, '京津冀2026Q3'
  UNION ALL SELECT '上海', '运维工程师', '运维,系统运维,DevOps', 'TECH', 6800, 8900, 12000, '长三角2026Q3'
  UNION ALL SELECT '深圳', '运维工程师', '运维,DevOps,SRE', 'TECH', 7800, 10400, 14000, '珠三角2026Q3'
  UNION ALL SELECT '成都', '运维工程师', '运维,DevOps,SRE', 'TECH', 5600, 7500, 10000, '新一线参考'
  -- 嵌入式：京津冀 1.67 万、长三角 1.69 万、珠三角 1.73 万
  UNION ALL SELECT '全国', '嵌入式软件开发工程师', '嵌入式,固件开发,C语言开发', 'TECH', 11000, 15000, 20000, '人社部2026Q3'
  UNION ALL SELECT '北京', '嵌入式软件开发工程师', '嵌入式,固件开发,C语言开发', 'TECH', 12500, 16700, 22000, '京津冀2026Q3'
  UNION ALL SELECT '上海', '嵌入式软件开发工程师', '嵌入式,固件开发,C语言开发', 'TECH', 12500, 16900, 22500, '长三角2026Q3'
  UNION ALL SELECT '深圳', '嵌入式软件开发工程师', '嵌入式,固件开发,C语言开发', 'TECH', 13000, 17300, 23000, '珠三角2026Q3'
  UNION ALL SELECT '成都', '嵌入式软件开发工程师', '嵌入式,固件开发,C语言开发', 'TECH', 9500, 13000, 17500, '新一线参考'
  -- 算法：京津冀 2.15 万、长三角 2.25 万、珠三角 2.20 万
  UNION ALL SELECT '全国', '算法工程师', '算法,AI,机器学习,深度学习', 'TECH', 14500, 19000, 25000, '人社部2026Q3'
  UNION ALL SELECT '北京', '算法工程师', '算法,AI,机器学习,深度学习', 'TECH', 16000, 21500, 28500, '京津冀2026Q3'
  UNION ALL SELECT '上海', '算法工程师', '算法,AI,机器学习,深度学习', 'TECH', 17000, 22500, 30000, '长三角2026Q3'
  UNION ALL SELECT '深圳', '算法工程师', '算法,AI,机器学习,深度学习', 'TECH', 16500, 22000, 29000, '珠三角2026Q3'
  UNION ALL SELECT '成都', '算法工程师', '算法,AI,机器学习,深度学习', 'TECH', 12500, 17000, 22500, '新一线参考'
  -- 数据开发：京津冀 1.36 万
  UNION ALL SELECT '全国', '数据开发工程师', '数据开发,数据仓库,ETL,大数据', 'TECH', 9000, 12000, 16000, '人社部2026Q3'
  UNION ALL SELECT '北京', '数据开发工程师', '数据开发,数据仓库,ETL,大数据', 'TECH', 10000, 13600, 18000, '京津冀2026Q3'
  UNION ALL SELECT '上海', '数据开发工程师', '数据开发,数据仓库,ETL,大数据', 'TECH', 11000, 14500, 19000, '长三角2026Q3'
  UNION ALL SELECT '深圳', '数据开发工程师', '数据开发,数据仓库,ETL,大数据', 'TECH', 10500, 14200, 19000, '珠三角2026Q3'
  UNION ALL SELECT '成都', '数据开发工程师', '数据开发,数据仓库,ETL,大数据', 'TECH', 7800, 10500, 14000, '新一线参考'
  -- 测试工程师
  UNION ALL SELECT '全国', '测试工程师', '测试,QA,软件测试,自动化测试', 'TECH', 8000, 11000, 15000, '公开招聘平台统计'
  UNION ALL SELECT '北京', '测试工程师', '测试,QA,软件测试,自动化测试', 'TECH', 9000, 12500, 17000, '公开招聘平台统计'
  UNION ALL SELECT '上海', '测试工程师', '测试,QA,软件测试,自动化测试', 'TECH', 9500, 13000, 17500, '公开招聘平台统计'
  UNION ALL SELECT '深圳', '测试工程师', '测试,QA,软件测试,自动化测试', 'TECH', 9500, 13000, 17500, '公开招聘平台统计'
  UNION ALL SELECT '成都', '测试工程师', '测试,QA,软件测试,自动化测试', 'TECH', 7000, 9500, 13000, '公开招聘平台统计'
  -- 产品经理：京津冀 1.57 万、长三角 1.67 万、珠三角 1.70 万
  UNION ALL SELECT '全国', '产品经理', '产品,产品总监,产品专员,AI产品经理', 'PRODUCT', 11000, 15000, 20000, '人社部2026Q3+招聘平台'
  UNION ALL SELECT '北京', '产品经理', '产品,产品总监,产品专员,AI产品经理', 'PRODUCT', 12000, 15700, 20500, '京津冀2026Q3'
  UNION ALL SELECT '上海', '产品经理', '产品,产品总监,产品专员,AI产品经理', 'PRODUCT', 15000, 20000, 26000, '长三角2026Q3+谈职'
  UNION ALL SELECT '深圳', '产品经理', '产品,产品总监,产品专员,AI产品经理', 'PRODUCT', 16000, 21000, 27500, '珠三角2026Q3+谈职'
  UNION ALL SELECT '成都', '产品经理', '产品,产品总监,产品专员,AI产品经理', 'PRODUCT', 10000, 13500, 18000, '新一线参考'
  -- 人力资源
  UNION ALL SELECT '全国', '人力资源', 'HR,人事,招聘,薪酬绩效,HRBP', 'FUNCTION', 6800, 9000, 12000, '公开招聘平台统计'
  UNION ALL SELECT '北京', '人力资源', 'HR,人事,招聘,薪酬绩效,HRBP', 'FUNCTION', 8500, 11000, 14500, '公开招聘平台统计'
  UNION ALL SELECT '上海', '人力资源', 'HR,人事,招聘,薪酬绩效,HRBP', 'FUNCTION', 8800, 11500, 15000, '公开招聘平台统计'
  UNION ALL SELECT '深圳', '人力资源', 'HR,人事,招聘,薪酬绩效,HRBP', 'FUNCTION', 8800, 11500, 15000, '公开招聘平台统计'
  UNION ALL SELECT '成都', '人力资源', 'HR,人事,招聘,薪酬绩效,HRBP', 'FUNCTION', 6000, 8000, 10500, '公开招聘平台统计'
  -- 财务会计
  UNION ALL SELECT '全国', '财务会计', '会计,财务,出纳,审计,财务分析', 'FUNCTION', 7200, 9500, 12500, '公开招聘平台统计'
  UNION ALL SELECT '北京', '财务会计', '会计,财务,出纳,审计,财务分析', 'FUNCTION', 8800, 11500, 15000, '公开招聘平台统计'
  UNION ALL SELECT '上海', '财务会计', '会计,财务,出纳,审计,财务分析', 'FUNCTION', 9000, 12000, 16000, '公开招聘平台统计'
  UNION ALL SELECT '深圳', '财务会计', '会计,财务,出纳,审计,财务分析', 'FUNCTION', 9000, 12000, 16000, '公开招聘平台统计'
  UNION ALL SELECT '成都', '财务会计', '会计,财务,出纳,审计,财务分析', 'FUNCTION', 6400, 8500, 11500, '公开招聘平台统计'
  -- 行政
  UNION ALL SELECT '全国', '行政专员', '行政,前台,文员,办公室', 'FUNCTION', 5200, 7000, 9500, '公开招聘平台统计'
  UNION ALL SELECT '北京', '行政专员', '行政,前台,文员,办公室', 'FUNCTION', 6300, 8500, 11500, '公开招聘平台统计'
  UNION ALL SELECT '上海', '行政专员', '行政,前台,文员,办公室', 'FUNCTION', 6500, 8800, 12000, '公开招聘平台统计'
  UNION ALL SELECT '深圳', '行政专员', '行政,前台,文员,办公室', 'FUNCTION', 6500, 8800, 12000, '公开招聘平台统计'
  UNION ALL SELECT '成都', '行政专员', '行政,前台,文员,办公室', 'FUNCTION', 4600, 6200, 8500, '公开招聘平台统计'
  -- 新媒体运营：京津冀 0.91 万、长三角 0.82 万、珠三角 0.86 万
  UNION ALL SELECT '全国', '新媒体运营', '新媒体,内容运营,短视频运营', 'OPERATION', 6000, 8000, 11000, '人社部2026Q3'
  UNION ALL SELECT '北京', '新媒体运营', '新媒体,内容运营,短视频运营', 'OPERATION', 6800, 9100, 12000, '京津冀2026Q3'
  UNION ALL SELECT '上海', '新媒体运营', '新媒体,内容运营,短视频运营', 'OPERATION', 6200, 8200, 11000, '长三角2026Q3'
  UNION ALL SELECT '深圳', '新媒体运营', '新媒体,内容运营,短视频运营', 'OPERATION', 6500, 8600, 11500, '珠三角2026Q3'
  UNION ALL SELECT '成都', '新媒体运营', '新媒体,内容运营,短视频运营', 'OPERATION', 5200, 7000, 9500, '新一线参考'
  -- 电商运营：京津冀 0.89 万、长三角 0.91 万、珠三角 0.90 万
  UNION ALL SELECT '全国', '电商运营', '电商,国内电商运营,网店运营', 'OPERATION', 6000, 8000, 11000, '人社部2026Q3'
  UNION ALL SELECT '北京', '电商运营', '电商,国内电商运营,网店运营', 'OPERATION', 6700, 8900, 12000, '京津冀2026Q3'
  UNION ALL SELECT '上海', '电商运营', '电商,国内电商运营,网店运营', 'OPERATION', 6800, 9100, 12000, '长三角2026Q3'
  UNION ALL SELECT '深圳', '电商运营', '电商,国内电商运营,网店运营', 'OPERATION', 6800, 9000, 12000, '珠三角2026Q3'
  UNION ALL SELECT '成都', '电商运营', '电商,国内电商运营,网店运营', 'OPERATION', 5200, 7000, 9500, '新一线参考'
  -- 操作工 / 普工
  UNION ALL SELECT '全国', '操作工', '普工,生产工人,装配工,操作工', 'MANUAL', 4200, 5500, 7500, '公开招聘平台统计'
  UNION ALL SELECT '北京', '操作工', '普工,生产工人,装配工,操作工', 'MANUAL', 5000, 6500, 8500, '公开招聘平台统计'
  UNION ALL SELECT '上海', '操作工', '普工,生产工人,装配工,操作工', 'MANUAL', 5200, 6800, 9000, '公开招聘平台统计'
  UNION ALL SELECT '深圳', '操作工', '普工,生产工人,装配工,操作工', 'MANUAL', 5200, 6800, 9000, '公开招聘平台统计'
  UNION ALL SELECT '成都', '操作工', '普工,生产工人,装配工,操作工', 'MANUAL', 3600, 4800, 6500, '公开招聘平台统计'
  -- 通用兜底：岗位未命中具体基准时使用
  UNION ALL SELECT '全国', '*', '', 'GENERIC', 6000, 8000, 11000, '未匹配岗位的兜底参考'
  UNION ALL SELECT '北京', '*', '', 'GENERIC', 7000, 9500, 13000, '未匹配岗位的兜底参考'
  UNION ALL SELECT '上海', '*', '', 'GENERIC', 7500, 10000, 13500, '未匹配岗位的兜底参考'
  UNION ALL SELECT '深圳', '*', '', 'GENERIC', 7500, 10000, 13500, '未匹配岗位的兜底参考'
  UNION ALL SELECT '成都', '*', '', 'GENERIC', 5200, 7000, 9500, '未匹配岗位的兜底参考'
) t;

-- ==================== 二、核对 ====================
SELECT '=== 市场基准行数 / 城市分布 ===' AS x;
SELECT COUNT(*) AS total, SUM(city='全国') AS nationwide, SUM(position_key='*') AS generic
FROM ehr_salary_market WHERE deleted=0 AND status='ACTIVE';
SELECT city, COUNT(*) AS positions, MIN(p50) AS min_p50, MAX(p50) AS max_p50
FROM ehr_salary_market WHERE deleted=0 AND status='ACTIVE' GROUP BY city;
SELECT '251 salary market benchmark done' AS result;
