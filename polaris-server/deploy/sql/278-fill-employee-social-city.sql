-- 278: 为员工补充参保城市 social_city
-- 背景：薪资核算「从薪资档案带入」时按员工参保城市+部门匹配社保配置计算社保与分项；
--       现网 403 人 social_city 全为空，导致社保合计/分项全为 0。
-- 规则：按现住址 current_address 关键词命中 4 城（西安/北京/广州/上海）优先；
--       未命中按籍贯 native_city 兜底；仍未命中默认「西安」（总部参保地）。
-- 仅处理在职员工（status 30/40），幂等、先备份。
USE ehr;

-- 1) 备份原值（表已存在则保留历史快照，不覆盖）
CREATE TABLE IF NOT EXISTS bak_20261214_employee_social_city AS
SELECT id, emp_no, name, social_city, current_address, native_city, 'before_20261214' AS snap_tag
FROM ehr_employee WHERE deleted = 0 AND social_city IS NULL OR social_city = '';

-- 2) 填充：现住址关键词优先 → 籍贯兜底 → 默认西安
UPDATE ehr_employee
SET social_city = CASE
  WHEN current_address LIKE '%西安%' THEN '西安'
  WHEN current_address LIKE '%北京%' THEN '北京'
  WHEN current_address LIKE '%广州%' THEN '广州'
  WHEN current_address LIKE '%上海%' THEN '上海'
  WHEN native_city LIKE '%西安%' THEN '西安'
  WHEN native_city LIKE '%北京%' THEN '北京'
  WHEN native_city LIKE '%广州%' THEN '广州'
  WHEN native_city LIKE '%上海%' THEN '上海'
  ELSE '西安'
END,
updated_at = NOW()
WHERE deleted = 0 AND status IN (30, 40)
  AND (social_city IS NULL OR social_city = '');

-- 3) 验证
SELECT '=== 填充后社保城市分布 ===' t;
SELECT social_city, COUNT(*) c FROM ehr_employee
WHERE deleted = 0 AND status IN (30, 40) GROUP BY social_city ORDER BY c DESC;

SELECT '=== 仍为空的在职员工 ===' t, COUNT(*) c FROM ehr_employee
WHERE deleted = 0 AND status IN (30, 40) AND (social_city IS NULL OR social_city = '');

SELECT '=== 样例 ===' t;
SELECT emp_no, name, social_city FROM ehr_employee
WHERE deleted = 0 AND status IN (30, 40) AND emp_no IN ('A0001','A0002','A0004','A0006','A0007');
