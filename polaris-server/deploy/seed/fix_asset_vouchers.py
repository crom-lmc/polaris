#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""修复资产折旧/报废凭证：在财务生成真实凭证并回写资产单据引用。在 106 执行，生成幂等 SQL。

口径：
1. 历史造数把 PZ-YYYYMMDD-NNNNNN 直接从 000001 开始发，和财务 AR/AP 凭证号撞车；
   财务凭证管理里搜到的是应收/应付凭证，不是折旧/清理凭证。
2. 资产侧 2124 条折旧 + 118 条报废各生成一张 POSTED 凭证，使用 9xxxxx 段避让现有号段。
3. source_type 用 DEPRECIATION / DISPOSE，source_no 用资产卡片号 / 报废单号，便于上下游追溯。
4. 已生成的凭证按 (source_type, source_no, date) 复用编号，脚本可重复执行。
"""
import subprocess
import sys
from collections import defaultdict

MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']
DEP_ID_BASE = 7370000001000001
DISPOSE_ID_BASE = 7370000002000001


def q(v):
    if v is None:
        return "''"
    return "'" + str(v).replace("\\", "\\\\").replace("'", "\\'") + "'"


def query(db, sql):
    p = subprocess.run(MYSQL, input=("USE " + db + ";\n" + sql),
                       capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError(p.stderr[:800])
    lines = p.stdout.strip().split("\n")
    return [ln.split("\t") for ln in lines[1:]] if len(lines) > 1 else []


def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: fix_asset_vouchers.py <out.sql>")
    out = sys.argv[1]

    used = {r[0] for r in query("polaris_finance", "SELECT no FROM fin_voucher;")}
    dep_existing = {(r[0], r[1]): r[2] for r in query(
        "polaris_finance",
        "SELECT source_no,DATE_FORMAT(date,'%Y-%m-%d'),no FROM fin_voucher "
        "WHERE source_type='DEPRECIATION';")}
    dispose_existing = {r[0]: r[1] for r in query(
        "polaris_finance",
        "SELECT source_no,no FROM fin_voucher WHERE source_type='DISPOSE';")}

    deps = [dict(id=int(r[0]), card=r[1], period=r[2], amount=r[3], org=r[4],
                 name=r[5], dept=r[6] or '', contract=r[7] or '') for r in query(
        "polaris_asset",
        "SELECT d.id,d.card_no,d.period,d.amount,d.org_code,d.asset_name,"
        "c.dept_name,c.contract_no FROM ast_depreciation d "
        "LEFT JOIN ast_asset_card c ON c.asset_no=d.card_no "
        "WHERE d.deleted=0 ORDER BY d.id;")]
    disposals = [dict(id=int(r[0]), no=r[1], card=r[2], name=r[3], amount=r[4],
                      date=r[5], org=r[6], dept=r[7] or '', contract=r[8] or '') for r in query(
        "polaris_asset",
        "SELECT d.id,d.no,d.card_no,d.asset_name,d.amount,d.apply_date,d.org_code,"
        "c.dept_name,c.contract_no FROM ast_dispose d "
        "LEFT JOIN ast_asset_card c ON c.asset_no=d.card_no "
        "WHERE d.deleted=0 ORDER BY d.id;")]

    def alloc(day):
        seq = 900001
        while True:
            no = f"PZ-{day.replace('-', '')}-{seq:06d}"
            if no not in used:
                used.add(no)
                return no
            seq += 1

    lines = [
        "-- 资产折旧/报废凭证入财务：已执行时幂等，先备份旧引用",
        "CREATE TABLE IF NOT EXISTS polaris_finance.bak_220_fin_voucher AS SELECT * FROM polaris_finance.fin_voucher WHERE 1=0;",
        "INSERT INTO polaris_finance.bak_220_fin_voucher SELECT * FROM polaris_finance.fin_voucher "
        "WHERE source_type IN ('DEPRECIATION','DISPOSE');",
        "CREATE TABLE IF NOT EXISTS polaris_asset.bak_220_ast_dep_voucher AS SELECT id,voucher_no FROM polaris_asset.ast_depreciation WHERE 1=0;",
        "INSERT INTO polaris_asset.bak_220_ast_dep_voucher SELECT d.id,d.voucher_no FROM polaris_asset.ast_depreciation d "
        "WHERE NOT EXISTS (SELECT 1 FROM polaris_asset.bak_220_ast_dep_voucher b WHERE b.id=d.id);",
        "CREATE TABLE IF NOT EXISTS polaris_asset.bak_220_ast_dispose_voucher AS SELECT id,voucher_no FROM polaris_asset.ast_dispose WHERE 1=0;",
        "INSERT INTO polaris_asset.bak_220_ast_dispose_voucher SELECT d.id,d.voucher_no FROM polaris_asset.ast_dispose d "
        "WHERE NOT EXISTS (SELECT 1 FROM polaris_asset.bak_220_ast_dispose_voucher b WHERE b.id=d.id);",
    ]

    for i, d in enumerate(deps):
        date = f"{d['period']}-01"
        key = (d["card"], date)
        no = dep_existing.get(key) or alloc(date)
        ts = date + " 09:00:00"
        lines.append(
            "INSERT IGNORE INTO polaris_finance.fin_voucher (id,no,voucher_type,source_type,source_no,summary,"
            "subject,amount,status,date,creator,reviewer,poster,dept,contract_no,file_ids,"
            "org_code,created_at,updated_at,deleted) VALUES "
            f"({DEP_ID_BASE + i},{q(no)},'JZ','DEPRECIATION',{q(d['card'])},"
            f"{q('计提固定资产折旧 · ' + d['name'] + ' · ' + d['period'])},"
            f"'660203',{d['amount']},'POSTED',{q(date)},'系统','系统','系统',"
            f"{q(d['dept'])},{q(d['contract'])},'',{q(d['org'])},{q(ts)},{q(ts)},0);")
        lines.append(f"UPDATE polaris_asset.ast_depreciation SET voucher_no={q(no)} WHERE id={d['id']};")

    for i, d in enumerate(disposals):
        date = d["date"] or "2026-11-01"
        no = dispose_existing.get(d["no"]) or alloc(date)
        ts = date + " 09:00:00"
        lines.append(
            "INSERT IGNORE INTO polaris_finance.fin_voucher (id,no,voucher_type,source_type,source_no,summary,"
            "subject,amount,status,date,creator,reviewer,poster,dept,contract_no,file_ids,"
            "org_code,created_at,updated_at,deleted) VALUES "
            f"({DISPOSE_ID_BASE + i},{q(no)},'JZ','DISPOSE',{q(d['no'])},"
            f"{q('固定资产报废清理 · ' + d['name'])},"
            f"'1601',{d['amount']},'POSTED',{q(date)},'系统','系统','系统',"
            f"{q(d['dept'])},{q(d['contract'])},'',{q(d['org'])},{q(ts)},{q(ts)},0);")
        lines.append(f"UPDATE polaris_asset.ast_dispose SET voucher_no={q(no)} WHERE id={d['id']};")

    lines.append("SELECT source_type,COUNT(*) cnt FROM polaris_finance.fin_voucher "
                 "WHERE source_type IN ('DEPRECIATION','DISPOSE') GROUP BY source_type;")
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"generated {len(deps)} depreciation + {len(disposals)} disposal vouchers -> {out}")


if __name__ == "__main__":
    main()
