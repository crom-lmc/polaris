#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""修复报废单关联错卡、卡片仍在用、人员电脑/显示器不足。在 106 执行，生成幂等 SQL。

口径：
1. 762 张 IT 在用卡片重排为每位在职员工「一台电脑 + 一台显示器」，同步下游 asset_name。
2. 118 张报废单各自挂一张独立的新卡片（状态 DISPOSED、名称与报废单一致），不再共用/错挂在用卡片。
3. 每张报废卡片挂真实在职员工（同组织优先），该员工已有在用的电脑和显示器，不会因报废丢失办公终端。
"""
import re
import subprocess
import sys
from collections import Counter

MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']
GEN_ID_LO = 7400000000000001
GEN_ID_HI = 7400000000000999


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
        raise SystemExit("usage: fix_asset_dispose_equipment.py <out.sql>")
    out = sys.argv[1]

    emps = [dict(name=r[0], emp_no=r[1], org_code=r[2]) for r in query(
        "ehr", "SELECT name,emp_no,org_code FROM ehr_employee "
               "WHERE status<>60 AND deleted=0 ORDER BY name,emp_no;")]
    org_names = {r[0]: r[1] for r in query(
        "ehr", "SELECT code,name FROM ehr_org_node WHERE deleted=0;")}
    if len(emps) < 2:
        raise RuntimeError("在职员工不足，无法重排终端")

    cards = [dict(id=int(r[0]), no=r[1], name=r[2], spec=r[3], unit=r[4],
                  val=r[5], dept=r[6], custodian=r[7], org=r[8],
                  src=r[9], accept=r[10], contract=r[11], voucher=r[12], created=r[13]) for r in query(
        "polaris_asset",
        "SELECT id,asset_no,name,spec,unit,original_value,dept_name,custodian,org_code,"
        "source_no,accept_no,contract_no,voucher_no,created_at FROM ast_asset_card "
        f"WHERE category='IT设备' AND status='IN_USE' AND deleted=0 AND id NOT BETWEEN {GEN_ID_LO} AND {GEN_ID_HI} "
        "ORDER BY id;")]
    if len(cards) != len(emps) * 2:
        raise RuntimeError(f"在用 IT 卡片 {len(cards)} 张，与在职员工 {len(emps)} 人 × 2 不匹配")

    # 每个组织取真实卡片作为入库/验收/合同链路模板；优先取不晚于报废日期的卡片，避免链路倒挂
    templates = {}
    for c in cards:
        templates.setdefault(c["org"], []).append(c)
    for org, group in templates.items():
        group.sort(key=lambda x: x["created"] or "")

    def src_day(c):
        m = re.search(r"(\d{8})", c["src"] or "")
        return m.group(1) if m else "99991231"

    def choose_template(org, date):
        day = date.replace("-", "")
        group = templates.get(org) or []
        earlier = [c for c in group if src_day(c) <= day]
        if not earlier:
            earlier = [c for c in cards if src_day(c) <= day]
        if earlier:
            return earlier[-1]
        return sorted(group or cards, key=src_day)[0]

    dispose = [dict(id=int(r[0]), no=r[1], name=r[2], spec=r[3], val=r[4],
                    accum=r[5], reason=r[6], date=r[7], org=r[8],
                    cc=r[9], voucher=r[10], check_no=r[11]) for r in query(
        "polaris_asset",
        "SELECT id,no,asset_name,spec,original_value,accum_dep,reason,apply_date,"
        "org_code,cost_center,voucher_no,source_check_no FROM ast_dispose "
        "WHERE deleted=0 ORDER BY no;")]
    existing_nos = {r[0] for r in query("polaris_asset", "SELECT asset_no FROM ast_asset_card;")}

    specs = {
        "高性能台式计算机": ("i7-7700/16G/512G", "台", "IT设备"),
        "显示器": ("24寸 1080P", "台", "IT设备"),
        "打印机": ("A4 黑白激光", "台", "办公设备"),
    }
    lines = [
        "-- 2026-12-06 修复报废单错挂/共用卡片、报废卡片仍在用、人员终端不足（批次 218）。",
        "-- 由 deploy/seed/fix_asset_dispose_equipment.py 生成；备份表先建后补，脚本可重复执行。",
        "USE polaris_asset;",
        "",
        "CREATE TABLE IF NOT EXISTS bak_218_ast_dispose LIKE ast_dispose;",
        "INSERT INTO bak_218_ast_dispose SELECT * FROM ast_dispose d "
        "WHERE NOT EXISTS (SELECT 1 FROM bak_218_ast_dispose b WHERE b.id=d.id);",
        "CREATE TABLE IF NOT EXISTS bak_218_ast_card LIKE ast_asset_card;",
        "INSERT INTO bak_218_ast_card SELECT * FROM ast_asset_card c "
        "WHERE NOT EXISTS (SELECT 1 FROM bak_218_ast_card b WHERE b.id=c.id);",
        "CREATE TABLE IF NOT EXISTS bak_218_ast_use LIKE ast_use;",
        "INSERT INTO bak_218_ast_use SELECT * FROM ast_use u "
        "WHERE NOT EXISTS (SELECT 1 FROM bak_218_ast_use b WHERE b.id=u.id);",
        "CREATE TABLE IF NOT EXISTS bak_218_ast_transfer LIKE ast_transfer;",
        "INSERT INTO bak_218_ast_transfer SELECT * FROM ast_transfer t "
        "WHERE NOT EXISTS (SELECT 1 FROM bak_218_ast_transfer b WHERE b.id=t.id);",
        "CREATE TABLE IF NOT EXISTS bak_218_ast_depreciation LIKE ast_depreciation;",
        "INSERT INTO bak_218_ast_depreciation SELECT * FROM ast_depreciation d "
        "WHERE NOT EXISTS (SELECT 1 FROM bak_218_ast_depreciation b WHERE b.id=d.id);",
        "",
        f"DELETE FROM ast_asset_card WHERE id BETWEEN {GEN_ID_LO} AND {GEN_ID_HI};",
        "",
    ]

    # 1) 762 张 IT 卡片按员工重排：一人一电脑一显示器，全部保持在用
    for i, emp in enumerate(emps):
        org = emp["org_code"]
        dept = org_names.get(org, org)
        for slot, (name, spec) in enumerate((("高性能台式计算机", "i7-12700/32G/1T"),
                                             ("显示器", "27寸 2K"))):
            c = cards[i * 2 + slot]
            lines.append(
                f"UPDATE ast_asset_card SET name={q(name)},category='IT设备',spec={q(spec)},unit='台',"
                f"custodian={q(emp['name'])},dept_name={q(dept)},org_code={q(org)},status='IN_USE',"
                f"updated_at=NOW() WHERE id={c['id']};")
    lines.append("")

    # 2) 引用卡片名称的下游单据同步（card_no 不变）
    for tbl in ("ast_use", "ast_transfer", "ast_depreciation"):
        lines.append(
            f"UPDATE {tbl} x JOIN ast_asset_card c ON c.asset_no=x.card_no "
            f"SET x.asset_name=c.name WHERE x.asset_name<>c.name;")
    lines.append("")

    # 3) 报废单各挂一张独立已报废卡片，挂同组织在职员工
    org_cursor = Counter()
    new_cards = []
    for idx, d in enumerate(dispose):
        spec, unit, category = specs.get(d["name"], ("标准配置", "台", "IT设备"))
        same_org = [e for e in emps if e["org_code"] == d["org"]]
        if same_org:
            emp = same_org[org_cursor[d["org"]] % len(same_org)]
            org_cursor[d["org"]] += 1
            org = d["org"]
        else:
            emp = emps[idx % len(emps)]
            org = emp["org_code"]
        dept = org_names.get(org, org)
        tpl = choose_template(org, d["date"] or "2026-12-06")
        date = (d["date"] or "2026-12-06").replace("-", "")
        seq = 900001 + idx
        no = f"ZC-{date}-{seq:06d}"
        while no in existing_nos:
            seq += 1
            no = f"ZC-{date}-{seq:06d}"
        existing_nos.add(no)
        cid = GEN_ID_LO + idx
        new_cards.append((cid, d, no, d["name"], spec, unit, category,
                          emp, org, dept, tpl))
        lines.append(
            "INSERT INTO ast_asset_card (id,asset_no,name,category,spec,unit,original_value,dept_name,"
            "custodian,status,org_code,source_no,accept_no,contract_no,voucher_no,created_at,updated_at,deleted) VALUES "
            f"({cid},{q(no)},{q(d['name'])},{q(category)},{q(spec)},{q(unit)},{d['val']},"
            f"{q(dept)},{q(emp['name'])},'DISPOSED',{q(org)},{q(tpl['src'])},{q(tpl['accept'])},"
            f"{q(tpl['contract'])},{q(d['voucher'])},{q(d['date']+' 09:00:00')},NOW(),0);")
    lines.append("")

    for cid, d, no, _name, spec, _unit, category, _emp, org, _dept, _tpl in new_cards:
        net = round(float(d["val"] or 0) - float(d["accum"] or 0), 2)
        lines.append(
            f"UPDATE ast_dispose SET card_no={q(no)},asset_name={q(d['name'])},spec={q(spec)},"
            f"original_value={d['val']},accum_dep={d['accum']},amount={net:.2f},"
            f"write_off_amount={net:.2f},released_budget={d['val']},org_code={q(org)},"
            f"cost_center={q(d['cc'])},updated_at=NOW() WHERE id={d['id']};")

    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"employees={len(emps)} it_cards={len(cards)} dispose={len(dispose)} "
          f"new_cards={len(new_cards)} out={out}")


if __name__ == "__main__":
    main()
