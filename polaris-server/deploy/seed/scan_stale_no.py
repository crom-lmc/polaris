#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""扫描四个业务库字符列中残留的旧编号格式。"""
import subprocess

MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql -B -N --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']
DBS = ("polaris_contract", "polaris_finance", "polaris_asset", "settings")
PATTERNS = [
    ("snowflake", "(732|734|735|736|737|720|721|722|723|725|727)[0-9]{12,}"),
    ("old_voucher", "PZ-[0-9]{6}-[0-9]{10,}"),
    ("old_check_dispose", "(BF|PD)-[0-9]{6}-[0-9]{1,2}$"),
    ("old_plan_no", "CGJH-[0-9]{4}-[0-9]{10,}"),
]


def query(sql):
    p = subprocess.run(MYSQL, input=sql.encode(), stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if p.returncode != 0:
        raise RuntimeError(p.stderr.decode("utf-8", "replace")[:500])
    return [line.split("\t") for line in p.stdout.decode("utf-8", "replace").splitlines() if line]


cols = query(
    "SELECT TABLE_SCHEMA,TABLE_NAME,COLUMN_NAME FROM information_schema.COLUMNS "
    "WHERE TABLE_SCHEMA IN ('polaris_contract','polaris_finance','polaris_asset','settings') "
    "AND DATA_TYPE IN ('varchar','char','text','tinytext','mediumtext','longtext') "
    "AND TABLE_NAME NOT LIKE 'bak\\_%' AND TABLE_NAME NOT LIKE '\\_renumber\\_%' "
    "ORDER BY TABLE_SCHEMA,TABLE_NAME,ORDINAL_POSITION;"
)
print(f"columns={len(cols)}")
for db, table, col in cols:
    for name, pattern in PATTERNS:
        rows = query(
            f"SELECT COUNT(*) FROM `{db}`.`{table}` WHERE `{col}` REGEXP '{pattern}';"
        )
        n = int(rows[0][0]) if rows else 0
        if n:
            print(f"{db}.{table}.{col}\t{name}\t{n}")
