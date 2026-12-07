#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把全量造数单据的假物料编码（100~999 三位流水）换成库内真实编码。

在 106 执行：
    python3 /opt/polaris/seed-rebuild/fix_material_codes.py

覆盖范围：contract_item / contract_purchase_plan_item / contract_acceptance，
以及本次备用设备批次的资产卡片名称/规格。全部按 contract_material 库内条目映射。
幂等：可重复执行（CASE 映射固定，执行后无假码即不再变化）。
"""
import sys

sys.path.insert(0, '/opt/polaris/seed-rebuild')
import rebuild_v2 as R

q = R.q

# 旧物料名 -> 库内 (编码, 名称, 规格, 单位)
MATERIAL_MAP = {
    '服务器':       ('060601000001', '1U双路机架服务器', '2×Xeon Silver/64G/1T SSD', '台'),
    '交换机':       ('060201000001', '千兆交换机', '24口 非网管', '台'),
    '办公电脑':     ('060101000001', '商用台式计算机', 'i5/16G/512G SSD', '台'),
    '存储阵列':     ('060301000001', '磁盘阵列', '4盘位 RAID5', '台'),
    '笔记本电脑':   ('060102000001', '商务笔记本电脑', '14英寸 i5/16G/512G', '台'),
    '打印机':       ('060901000001', '黑白激光打印机', 'A4 40ppm 双面', '台'),
    '视频会议终端': ('060801000005', '视频会议终端', '华为CloudLink Box 300 1080P', '台'),
    '会议室显示器': ('060401000003', '4K显示器', '27英寸 3840×2160', '台'),
    '投影仪':       ('010202000014', '投影仪', '1080P 3600流明', '台'),
    '门禁一体机':   ('060501000020', '人脸识别摄像机', '海康威视DS-2CD7A46 400万 人脸', '台'),
}


# 库内名称 -> (规格, 单位)。MySQL 单条 UPDATE 的 SET 从左到右生效，
# 若先用 material_name CASE 改名，后面的 spec CASE 就会读到新名称，必须按新名称再刷一次。
LIB_SPEC = {
    '1U双路机架服务器': ('2×Xeon Silver/64G/1T SSD', '台'),
    '千兆交换机':       ('24口 非网管', '台'),
    '商用台式计算机':   ('i5/16G/512G SSD', '台'),
    '磁盘阵列':         ('4盘位 RAID5', '台'),
    '商务笔记本电脑':   ('14英寸 i5/16G/512G', '台'),
    '黑白激光打印机':   ('A4 40ppm 双面', '台'),
    '视频会议终端':     ('华为CloudLink Box 300 1080P', '台'),
    '4K显示器':         ('27英寸 3840×2160', '台'),
    '投影仪':           ('1080P 3600流明', '台'),
    '人脸识别摄像机':   ('海康威视DS-2CD7A46 400万 人脸', '台'),
}


def case_sql(col, key='material_name'):
    parts = ' '.join(f"WHEN {q(name)} THEN {q(val[i])}" for name, val in MATERIAL_MAP.items()
                     for i in [0 if col == 'material_code' else (1 if col == 'material_name' else (2 if col == 'spec' else 3))])
    return f"CASE {key} {parts} ELSE {key} END"


def main():
    names = ','.join(q(n) for n in MATERIAL_MAP)
    # 先建映射快照：验收单只有编码没有名称，按同合同同假码回连合同明细取真实物料
    case_code = case_sql('material_code')
    R.exec_sql('polaris_contract', f'''
DROP TABLE IF EXISTS tmp_material_fix;
CREATE TABLE tmp_material_fix AS
SELECT DISTINCT contract_no, material_code AS fake_code, {case_code} AS real_code
FROM contract_item WHERE deleted=0 AND material_name IN ({names});

UPDATE contract_acceptance a
JOIN tmp_material_fix m ON m.contract_no=a.contract_no AND m.fake_code=a.material_code
SET a.material_code=m.real_code
WHERE a.deleted=0 AND a.material_code NOT IN ({','.join(q(v[0]) for v in MATERIAL_MAP.values())});

UPDATE contract_item
SET material_code={case_sql('material_code')},
    material_name={case_sql('material_name')},
    spec={case_sql('spec')}
WHERE deleted=0 AND material_name IN ({names});

UPDATE contract_purchase_plan_item
SET material_code={case_sql('material_code')},
    material_name={case_sql('material_name')},
    spec={case_sql('spec')}
WHERE deleted=0 AND material_name IN ({names});

DROP TABLE tmp_material_fix;

-- 少数历史销售合同没有合同明细，验收单按合同名称里的物料关键词兜底
UPDATE contract_acceptance a
JOIN contract_header h ON h.no=a.contract_no
SET a.material_code=CASE
  WHEN h.name LIKE '%笔记本电脑%' THEN '060102000001'
  WHEN h.name LIKE '%存储阵列%' THEN '060301000001'
  WHEN h.name LIKE '%服务器%' THEN '060601000001'
  WHEN h.name LIKE '%交换机%' THEN '060201000001'
  WHEN h.name LIKE '%办公电脑%' THEN '060101000001'
  WHEN h.name LIKE '%打印机%' THEN '060901000001'
  WHEN h.name LIKE '%视频会议终端%' THEN '060801000005'
  WHEN h.name LIKE '%投影仪%' THEN '010202000014'
  ELSE a.material_code END
WHERE a.deleted=0
  AND NOT EXISTS (SELECT 1 FROM contract_material m WHERE m.code=a.material_code AND m.deleted=0);
''', 'material_codes')

    lib_names = ','.join(q(n) for n in LIB_SPEC)

    def lib_case(idx):
        return 'CASE material_name ' + ' '.join(
            f"WHEN {q(n)} THEN {q(v[idx])}" for n, v in LIB_SPEC.items()) + ' ELSE material_name END'

    R.exec_sql('polaris_contract', '\n'.join([
        f"UPDATE contract_item SET spec={lib_case(0)}, unit={lib_case(1)} "
        f"WHERE deleted=0 AND material_name IN ({lib_names});",
        f"UPDATE contract_purchase_plan_item SET spec={lib_case(0)}, unit={lib_case(1)} "
        f"WHERE deleted=0 AND material_name IN ({lib_names});",
    ]), 'material_specs')

    # 备用设备批次的资产卡片名/规格跟随库内物料，避免出现单据一套口径、卡片另一套
    card = []
    for old, (code, name, spec, unit) in MATERIAL_MAP.items():
        if old in ('视频会议终端', '会议室显示器', '投影仪', '门禁一体机'):
            card.append(f"UPDATE polaris_asset.ast_asset_card SET name={q(name)},spec={q(spec)},unit={q(unit)} "
                        f"WHERE id BETWEEN 7400000000000119 AND 7400000000000130 AND name={q(old)};")
    R.exec_sql('polaris_asset', '\n'.join(card), 'material_cards')

    bad_item = R.query_rows('polaris_contract', f'''
SELECT COUNT(*) FROM contract_item i WHERE i.deleted=0
  AND NOT EXISTS (SELECT 1 FROM contract_material m WHERE m.code=i.material_code AND m.deleted=0);
''')
    bad_plan = R.query_rows('polaris_contract', f'''
SELECT COUNT(*) FROM contract_purchase_plan_item p WHERE p.deleted=0
  AND NOT EXISTS (SELECT 1 FROM contract_material m WHERE m.code=p.material_code AND m.deleted=0);
''')
    bad_accept = R.query_rows('polaris_contract', f'''
SELECT COUNT(*) FROM contract_acceptance a WHERE a.deleted=0
  AND NOT EXISTS (SELECT 1 FROM contract_material m WHERE m.code=a.material_code AND m.deleted=0);
''')
    print(f'[verify] invalid codes: contract_item={bad_item}, plan_item={bad_plan}, acceptance={bad_accept}')


if __name__ == '__main__':
    main()
