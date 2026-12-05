#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
补齐派生编号引用：
1) 各业务表 voucher_no: PZ-YYYYMM-<雪花> -> 真实 fin_voucher.no (PZ-YYYYMMDD-六位流水)
2) ast_check/ast_check_item.dispose_no: BF-YYYYMM-NN -> 真实 ast_dispose.no
3) ast_consumable_out.expense_no: FY-YYYYMM-<雪花> -> 真实 fin_expense.no
4) fin_voucher.summary 中旧合同号 -> 新合同号
"""
import re
import subprocess
import sys
from collections import defaultdict

MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql -B -N --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']


def q(v):
    return "'" + str(v).replace("\\", "\\\\").replace("'", "\\'") + "'"


def query(sql):
    p = subprocess.run(MYSQL, input=sql.encode(), stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if p.returncode != 0:
        raise RuntimeError(p.stderr.decode("utf-8", "replace")[:600])
    return [line.split("\t") for line in p.stdout.decode("utf-8", "replace").splitlines() if line]


def ym_of(no):
    digits = re.sub(r"\D", "", no)
    return digits[:6]


def build_map(old_values, targets_by_ym, tag):
    """按年月把旧编号轮换映射到该月真实单据号。"""
    used = defaultdict(int)
    mapping = {}
    for old in sorted(old_values):
        ym = re.sub(r"\D", "", old)[:6]
        pool = targets_by_ym.get(ym) or []
        if not pool:
            raise RuntimeError(f"{tag}: 找不到 {ym} 的目标单据号")
        idx = used[ym] % len(pool)
        used[ym] += 1
        mapping[old] = pool[idx]
    return mapping


def map_sql(table_name, mapping, updates, drop=True):
    if not mapping:
        return
    lines = [
        f"DROP TABLE IF EXISTS settings._{table_name};",
        f"CREATE TABLE settings._{table_name} "
        "(old_no VARCHAR(80) PRIMARY KEY, new_no VARCHAR(80) NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",
        f"INSERT INTO settings._{table_name} (old_no,new_no) VALUES",
        ",\n".join(f"({q(o)},{q(n)})" for o, n in mapping.items()) + ";",
    ]
    for sql in updates:
        lines.append(sql.replace("{map}", f"settings._{table_name}"))
    if drop:
        lines.append(f"DROP TABLE settings._{table_name};")
    lines.append("")
    updates.extend([])
    return lines


def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: fix_derived_no.py <out.sql>")
    out = []
    sections = []

    # 真实单据号按年月分组
    vouchers = defaultdict(list)
    for row in query("SELECT no FROM polaris_finance.fin_voucher WHERE deleted=0 ORDER BY no;"):
        vouchers[ym_of(row[0])].append(row[0])
    disposes = defaultdict(list)
    for row in query("SELECT no FROM polaris_asset.ast_dispose WHERE deleted=0 ORDER BY no;"):
        disposes[ym_of(row[0])].append(row[0])
    expenses = defaultdict(list)
    for row in query("SELECT no FROM polaris_finance.fin_expense WHERE deleted=0 ORDER BY no;"):
        expenses[ym_of(row[0])].append(row[0])

    # 1) voucher_no
    voucher_cols = [
        ("polaris_contract", "contract_acceptance", "voucher_no"),
        ("polaris_contract", "contract_payment_plan", "voucher_no"),
        ("polaris_finance", "fin_ar_ap", "voucher_no"),
        ("polaris_asset", "ast_depreciation", "voucher_no"),
        ("polaris_asset", "ast_dispose", "voucher_no"),
        ("polaris_asset", "ast_consumable_out", "voucher_no"),
    ]
    old_vouchers = set()
    for db, table, col in voucher_cols:
        for row in query(
            f"SELECT DISTINCT `{col}` FROM `{db}`.`{table}` "
            f"WHERE `{col}` REGEXP '^PZ-[0-9]{{6}}-[0-9]{{10,}}$';"
        ):
            old_vouchers.add(row[0])
    vmap = build_map(old_vouchers, vouchers, "voucher")
    vupdates = [
        f"UPDATE `{db}`.`{table}` t JOIN {{map}} m ON t.`{col}`=m.old_no SET t.`{col}`=m.new_no;"
        for db, table, col in voucher_cols
    ]
    sections.append(map_sql("voucher_no_map", vmap, vupdates))

    # 2) check.dispose_no
    d_old = set()
    for table in ("ast_check", "ast_check_item"):
        for row in query(
            f"SELECT DISTINCT dispose_no FROM polaris_asset.{table} "
            "WHERE dispose_no REGEXP '^BF-[0-9]{6}-[0-9]{1,2}$';"
        ):
            d_old.add(row[0])
    dmap = build_map(d_old, disposes, "dispose")
    dupdates = [
        f"UPDATE polaris_asset.{table} t JOIN {{map}} m ON t.dispose_no=m.old_no "
        "SET t.dispose_no=m.new_no;"
        for table in ("ast_check", "ast_check_item")
    ]
    sections.append(map_sql("check_dispose_map", dmap, dupdates))

    # 3) consumable_out.expense_no
    e_old = set()
    for row in query(
        "SELECT DISTINCT expense_no FROM polaris_asset.ast_consumable_out "
        "WHERE expense_no REGEXP '^FY-[0-9]{6}-[0-9]{10,}$';"
    ):
        e_old.add(row[0])
    emap = build_map(e_old, expenses, "expense")
    eupdates = [
        "UPDATE polaris_asset.ast_consumable_out t JOIN {map} m ON t.expense_no=m.old_no "
        "SET t.expense_no=m.new_no;"
    ]
    sections.append(map_sql("expense_no_map", emap, eupdates))

    # 4) fin_voucher.summary 中旧合同号
    cmap = {}
    for cid, typ, new_no in query(
        "SELECT id,type,no FROM polaris_contract.contract_header "
        "WHERE id BETWEEN 7320000000000001 AND 7320000000002278;"
    ):
        year = new_no.split("-")[2]
        prefix = "HT-XS" if typ == "SALES" else "HT-CG"
        cmap[f"{prefix}-{year}-{cid}"] = new_no
    cupdates = [
        "UPDATE polaris_finance.fin_voucher v JOIN {map} m "
        "ON v.summary LIKE CONCAT('%',m.old_no,'%') "
        "SET v.summary=REPLACE(v.summary,m.old_no,m.new_no);"
    ]
    sections.append(map_sql("contract_no_map", cmap, cupdates))

    with open(sys.argv[1], "w", encoding="utf-8", newline="\n") as fh:
        fh.write("-- 派生编号引用补齐（凭证号/报废号/费用单号/摘要合同号）\n")
        for section in sections:
            if section:
                fh.write("\n".join(section))
    print(f"voucher={len(vmap)} dispose={len(dmap)} expense={len(emap)} contract={len(cmap)} sql={sys.argv[1]}")


if __name__ == "__main__":
    main()
