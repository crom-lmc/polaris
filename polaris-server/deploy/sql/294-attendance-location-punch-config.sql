-- ============================================================
-- 294 移动打卡地点配置 + 按城市开启外勤打卡
-- 1) EHR 新增 ehr_attendance_location：按城市维护办公点、经纬度、范围、外勤开关与启用状态。
-- 2) SSO 权限树新增「打卡配置」页签与新增/编辑、删除按钮，授权给现有关 =
--    EHR_ADMIN / EHR_STAFF / EHR_USER / SUPER_ADMIN。
-- 3) 初始化四个办公城市的示例办公点；用户可在 PC「考勤管理 → 打卡配置」中修改坐标和范围。
-- 幂等：表/列不存在才建；权限固定 ID + INSERT IGNORE；备份相关权限表。
-- ============================================================
SET NAMES utf8mb4;

START TRANSACTION;

CREATE TABLE IF NOT EXISTS ehr.ehr_attendance_location (
  id BIGINT NOT NULL COMMENT '雪花ID',
  city VARCHAR(64) NOT NULL COMMENT '城市（ehr.job_city value，继承二级单位）',
  location_name VARCHAR(128) NOT NULL COMMENT '打卡地点名称',
  address VARCHAR(255) DEFAULT NULL COMMENT '详细地址',
  longitude DECIMAL(10,7) NOT NULL COMMENT '经度 GCJ-02',
  latitude DECIMAL(10,7) NOT NULL COMMENT '纬度 GCJ-02',
  radius_meters INT NOT NULL DEFAULT 500 COMMENT '打卡范围（米）',
  allow_fieldwork TINYINT NOT NULL DEFAULT 0 COMMENT '是否允许外勤打卡：1允许/0禁止',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：1启用/0停用',
  remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
  created_at DATETIME DEFAULT NULL,
  updated_at DATETIME DEFAULT NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_ehr_attendance_location_city (city, enabled, deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='移动打卡地点配置';

-- 示例办公点：坐标可在 PC 配置页调整；allow_fieldwork=1 表示范围外允许外勤打卡。
INSERT INTO ehr.ehr_attendance_location
  (id, city, location_name, address, longitude, latitude, radius_meters, allow_fieldwork, enabled, remark, created_at, updated_at, deleted)
SELECT 202612160000000901, '西安', '西安研发中心', '陕西省西安市雁塔区', 108.9398000, 34.2298000, 1000, 1, 1, '移动端打卡示例办公点，请在打卡配置中按实际地址修正', NOW(), NOW(), 0
WHERE NOT EXISTS (SELECT 1 FROM ehr.ehr_attendance_location WHERE city = '西安' AND location_name = '西安研发中心' AND deleted = 0);

INSERT INTO ehr.ehr_attendance_location
  (id, city, location_name, address, longitude, latitude, radius_meters, allow_fieldwork, enabled, remark, created_at, updated_at, deleted)
SELECT 202612160000000902, '北京', '北京研发中心', '北京市海淀区', 116.3100000, 39.9800000, 1000, 1, 1, '移动端打卡示例办公点，请在打卡配置中按实际地址修正', NOW(), NOW(), 0
WHERE NOT EXISTS (SELECT 1 FROM ehr.ehr_attendance_location WHERE city = '北京' AND location_name = '北京研发中心' AND deleted = 0);

INSERT INTO ehr.ehr_attendance_location
  (id, city, location_name, address, longitude, latitude, radius_meters, allow_fieldwork, enabled, remark, created_at, updated_at, deleted)
SELECT 202612160000000903, '上海', '上海研发中心', '上海市浦东新区', 121.5050000, 31.2350000, 1000, 1, 1, '移动端打卡示例办公点，请在打卡配置中按实际地址修正', NOW(), NOW(), 0
WHERE NOT EXISTS (SELECT 1 FROM ehr.ehr_attendance_location WHERE city = '上海' AND location_name = '上海研发中心' AND deleted = 0);

INSERT INTO ehr.ehr_attendance_location
  (id, city, location_name, address, longitude, latitude, radius_meters, allow_fieldwork, enabled, remark, created_at, updated_at, deleted)
SELECT 202612160000000904, '广州', '广州研发中心', '广东省广州市天河区', 113.3400000, 23.1300000, 1000, 1, 1, '移动端打卡示例办公点，请在打卡配置中按实际地址修正', NOW(), NOW(), 0
WHERE NOT EXISTS (SELECT 1 FROM ehr.ehr_attendance_location WHERE city = '广州' AND location_name = '广州研发中心' AND deleted = 0);

-- 权限备份
CREATE TABLE IF NOT EXISTS sso_ms.bak_294_sso_permission AS SELECT * FROM sso_ms.sso_permission WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS sso_ms.bak_294_sso_role_permission AS SELECT * FROM sso_ms.sso_role_permission WHERE 1 = 0;

INSERT INTO sso_ms.bak_294_sso_permission
SELECT p.* FROM sso_ms.sso_permission p
WHERE p.code IN ('attendance:locations', 'attendance:locations:save', 'attendance:locations:delete')
  AND NOT EXISTS (SELECT 1 FROM sso_ms.bak_294_sso_permission b WHERE b.id = p.id);

INSERT INTO sso_ms.bak_294_sso_role_permission
SELECT rp.* FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_permission p ON p.id = rp.permission_id
WHERE p.code IN ('attendance:locations', 'attendance:locations:save', 'attendance:locations:delete')
  AND NOT EXISTS (SELECT 1 FROM sso_ms.bak_294_sso_role_permission b
                  WHERE b.role_id = rp.role_id AND b.permission_id = rp.permission_id);

-- 页签：与考勤其它页签同级（取 attendance:my 的 parent_id），排在年假策略之后
INSERT INTO sso_ms.sso_permission
  (id, code, name, type, parent_id, sort, remark, deleted, created_at, updated_at, app_code)
SELECT 202612160000000301, 'attendance:locations', '打卡配置', 1, p.parent_id, 10,
       'PC 维护各城市打卡地点、范围与外勤开关', 0, NOW(), NOW(), 'ehr'
FROM sso_ms.sso_permission p
WHERE p.code = 'attendance:my'
  AND NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission x WHERE x.code = 'attendance:locations');

UPDATE sso_ms.sso_permission p
  JOIN sso_ms.sso_permission parent ON parent.code = 'attendance:my'
SET p.name = '打卡配置', p.type = 1, p.parent_id = parent.parent_id, p.sort = 10,
    p.app_code = 'ehr', p.deleted = 0, p.updated_at = NOW()
WHERE p.code = 'attendance:locations' AND IFNULL(p.deleted, 0) <> 0;

-- 按钮挂在「打卡配置」页签下
INSERT IGNORE INTO sso_ms.sso_permission
  (id, code, name, type, parent_id, sort, remark, deleted, created_at, updated_at, app_code)
VALUES
  (202612160000000302, 'attendance:locations:save', '保存打卡配置', 2, 202612160000000301, 1,
   '新增/编辑城市打卡地点与外勤开关', 0, NOW(), NOW(), 'ehr'),
  (202612160000000303, 'attendance:locations:delete', '删除打卡配置', 2, 202612160000000301, 2,
   '删除城市打卡地点配置', 0, NOW(), NOW(), 'ehr');

-- 页签/按钮授权：沿用「考勤规则」现有角色集合
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT rp.role_id, c.id
FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_permission p ON p.id = rp.permission_id AND p.code = 'attendance:rules'
JOIN sso_ms.sso_role r ON r.id = rp.role_id AND r.deleted = 0
CROSS JOIN (SELECT 202612160000000301 AS id UNION ALL SELECT 202612160000000302 UNION ALL SELECT 202612160000000303) c;

-- 兜底：确保四个标准 HR 角色拥有配置权限
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, c.id
FROM sso_ms.sso_role r
CROSS JOIN (SELECT 202612160000000301 AS id UNION ALL SELECT 202612160000000302 UNION ALL SELECT 202612160000000303) c
WHERE r.code IN ('EHR_ADMIN', 'EHR_STAFF', 'EHR_USER', 'SUPER_ADMIN') AND r.deleted = 0;

COMMIT;

-- 核对
SELECT id, code, name, type, parent_id, app_code FROM sso_ms.sso_permission
WHERE code LIKE 'attendance:locations%' ORDER BY code;
SELECT p.code, COUNT(*) roles FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_permission p ON p.id = rp.permission_id
WHERE p.code LIKE 'attendance:locations%' GROUP BY p.code;
SELECT id, city, location_name, radius_meters, allow_fieldwork, enabled FROM ehr.ehr_attendance_location WHERE deleted = 0 ORDER BY city;
