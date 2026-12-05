#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把专用设备（会议室/公共区域）挂到真实在职员工名下。在 106 执行，生成幂等 SQL。

口径：
1. 会议室类设备（会议室显示器/投影仪/视频会议终端/白板）挂运营中心及其下属部门在职人员；
2. 其余公共区域设备按 org_code 挂对应组织在职人员；
3. 只改 custodian + status=IN_USE，org_code/dept_name 保持 EHR 真相源不变。
"""
import subprocess
import sys

MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']

MEETING_NAMES = {"会议室显示器", "投影仪", "视频会议终端", "白板"}


def q(v):
    if v is None:
        return "''"
    return "'" + str(v).replace("\\", "\\\\").replace("'", "\\'") + "'"


def query(db, sql):
    p = subprocess.run(MYSQL, input=("USE " + db + ";\n" + sql),
                       capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError(p.stderr[:600])
    lines = p.stdout.strip().split("\n")
    return [ln.split("\t") for ln in lines[1:]] if len(lines) > 1 else []


def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: fix_special_equipment_custodian.py <out.sql>")
    out = sys.argv[1]

    emps = [dict(name=r[0], org=r[1]) for r in query(
        "ehr", "SELECT name,org_code FROM ehr_employee "
               "WHERE status<>60 AND deleted=0 AND name<>'演示用户' ORDER BY name,emp_no;")]
    if len(emps) < 20:
        raise RuntimeError(f"在职员工仅 {len(emps)} 人，不足以分配")

    ops = [e["name"] for e in emps if (e["org"] or "").startswith("XC00010008")]
    by_org = {}
    for e in emps:
        by_org.setdefault(e["org"], []).append(e["name"])
    if len(ops) < 4:
        raise RuntimeError(f"运营中心在职人员仅 {len(ops)} 人")

    cards = [dict(id=int(r[0]), no=r[1], name=r[2], custodian=r[3], org=r[4]) for r in query(
        "polaris_asset",
        "SELECT id,asset_no,name,custodian,org_code FROM ast_asset_card "
        "WHERE category='SPECIAL' AND deleted=0 ORDER BY asset_no;")]
    if len(cards) != 72:
        raise RuntimeError(f"专用设备 {len(cards)} 张，预期 72 张")

    lines = [
        "-- 219: 专用设备挂真实保管人（会议室类挂运营中心，其余按 org_code 挂本组织在职人员）",
        "-- 由 deploy/seed/fix_special_equipment_custodian.py 生成，幂等可重跑",
        "CREATE TABLE IF NOT EXISTS bak_219_ast_asset_card AS "
        "SELECT * FROM ast_asset_card WHERE category='SPECIAL' AND 1=0;",
        "INSERT INTO bak_219_ast_asset_card SELECT c.* FROM ast_asset_card c "
        "WHERE c.category='SPECIAL' AND c.deleted=0 "
        "AND NOT EXISTS (SELECT 1 FROM bak_219_ast_asset_card b WHERE b.id=c.id);",
    ]

    meeting = [c for c in cards if c["name"] in MEETING_NAMES]
    other = [c for c in cards if c["name"] not in MEETING_NAMES]
    for i, c in enumerate(meeting):
        owner = ops[i % len(ops)]
        lines.append(f"UPDATE ast_asset_card SET custodian={q(owner)},status='IN_USE',"
                     f"updated_at=NOW() WHERE id={c['id']} AND deleted=0;")
    for i, c in enumerate(other):
        pool = by_org.get(c["org"]) or []
        if not pool:
            continue
        owner = pool[i % len(pool)]
        lines.append(f"UPDATE ast_asset_card SET custodian={q(owner)},status='IN_USE',"
                     f"updated_at=NOW() WHERE id={c['id']} AND deleted=0;")

    lines += [
        "SELECT category,status,COUNT(*) c,SUM(custodian='') empty_custodian "
        "FROM ast_asset_card WHERE category='SPECIAL' AND deleted=0 GROUP BY category,status;",
        "SELECT name,custodian,COUNT(*) c FROM ast_asset_card "
        "WHERE category='SPECIAL' AND deleted=0 GROUP BY name,custodian ORDER BY name;",
    ]
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"generated {out}: meeting={len(meeting)} other={len(other)} ops={len(ops)}")


if __name__ == "__main__":
    main()
