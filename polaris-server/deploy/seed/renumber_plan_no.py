#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""补修 contract_header.plan_no：CGJH-YYYY-<雪花> -> CGJH-YYYY-<6位流水>。"""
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
        raise RuntimeError(p.stderr.decode("utf-8", "replace")[:500])
    return [line.split("\t") for line in p.stdout.decode("utf-8", "replace").splitlines() if line]


def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: renumber_plan_no.py <out.sql>")
    rows = query(
        "SELECT id, plan_no FROM polaris_contract.contract_header "
        "WHERE plan_no LIKE 'CGJH-%-%' AND plan_no REGEXP 'CGJH-[0-9]{4}-[0-9]{10,}' ORDER BY id;"
    )
    counters = defaultdict(int)
    pairs = []
    for cid, old in rows:
        year = old.split("-")[1]
        counters[year] += 1
        new = f"CGJH-{year}-{counters[year]:06d}"
        pairs.append((cid, old, new))

    lines = [
        "-- 补修合同表 plan_no 为 CGJH-YYYY-六位流水（幂等前提：仍为雪花格式）",
        "DROP TABLE IF EXISTS settings._plan_no_map;",
        "CREATE TABLE settings._plan_no_map (old_no VARCHAR(80) PRIMARY KEY, new_no VARCHAR(80) NOT NULL) "
        "ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",
        "INSERT INTO settings._plan_no_map (old_no,new_no) VALUES",
        ",\n".join(f"({q(old)},{q(new)})" for _cid, old, new in pairs) + ";",
        "UPDATE polaris_contract.contract_header h JOIN settings._plan_no_map m ON h.plan_no=m.old_no "
        "SET h.plan_no=m.new_no;",
        "UPDATE settings.appr_instance a JOIN settings._plan_no_map m ON a.biz_no=m.old_no "
        "SET a.title=REPLACE(a.title,m.old_no,m.new_no), "
        "a.form_data=REPLACE(a.form_data,m.old_no,m.new_no);",
        f"UPDATE settings.cfg_code_rule SET last_no={counters.get('2026', 0)}, last_period='202612' "
        "WHERE table_name='contract_purchase_plan';",
        "DROP TABLE settings._plan_no_map;",
        "",
    ]
    with open(sys.argv[1], "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(lines))
    print(f"plan_no={len(pairs)} max_2026={counters.get('2026', 0)} sql={sys.argv[1]}")


if __name__ == "__main__":
    main()
