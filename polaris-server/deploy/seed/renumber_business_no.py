#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
按 settings.cfg_code_rule 的 {prefix}-{date}-{6位流水} 规则重排 2022-01~2026-11 重建批次的业务编号。

只处理固定 ID 段内的新造数据；通过 settings._renumber_map 做全局精确替换，
把所有引用旧编号的字符列（合同、财务、资产、审批）同步改成新编号。
生成 SQL 后人工核对再执行，脚本本身不直接改库。

用法（在 106 上）：
  python3 /opt/polaris/seed-rebuild/renumber_business_no.py /opt/polaris/seed-rebuild/renumber_20261205.sql
"""
import re
import subprocess
import sys
from collections import defaultdict

MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql -B -N --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']
DBS = ("polaris_contract", "polaris_finance", "polaris_asset", "settings")

# (库, 表, 编号列, 规则表名, 日期列, 日期格式, 固定前缀或None=从旧号取, ID下限, ID上限)
PRIMARIES = [
    ("polaris_contract", "contract_header", "no", "contract_header_purchase", "signed_date", "yyyy", None, 7320000000000001, 7320000000002278),
    ("polaris_contract", "contract_acceptance", "no", "contract_acceptance", "date", "yyyyMMdd", "JD", 7340000000000001, 7340000000002278),
    ("polaris_contract", "contract_payment_plan", "no", "contract_payment_plan", "due_date", "yyyy", "FK", 7350000000000001, 7350000000009112),
    ("polaris_finance", "fin_ar_ap", "no", "fin_ar_ap", "date", "yyyyMMdd", "YS", 7360000000000001, 7360000000009112),
    ("polaris_finance", "fin_voucher", "no", "fin_voucher", "date", "yyyyMMdd", "PZ", 7370000000000001, 7370000000009112),
    ("polaris_asset", "ast_asset_card", "asset_no", "ast_asset_card", "created_at", "yyyyMMdd", "ZC", 7200000000000001, 7200000000000786),
    ("polaris_asset", "ast_use", "no", "ast_use", "use_date", "yyyyMMdd", "LY", 7210000000000001, 7210000000000794),
    ("polaris_asset", "ast_check", "no", "ast_check", "check_date", "yyyyMMdd", "PD", 7230000000000001, 7230000000000708),
    ("polaris_asset", "ast_transfer", "no", "ast_transfer", "transfer_date", "yyyyMMdd", "DB", 7220000000000001, 7220000000000012),
    ("polaris_asset", "ast_dispose", "no", "ast_dispose", "apply_date", "yyyyMMdd", "BF", 7250000000000001, 7250000000000118),
    ("polaris_asset", "ast_consumable_out", "no", "ast_consumable_out", "created_at", "yyyyMMdd", "FY", 7270000000000001, 7270000000000177),
]

# reset_monthly=1 的规则，历史数据不在当前周期，下一次取号应从起始号重新开始
RESET_RULES = {"fin_voucher", "ast_dispose"}


def q(v):
    return "'" + str(v).replace("\\", "\\\\").replace("'", "\\'") + "'"


def sql_query(sql):
    p = subprocess.run(MYSQL, input=sql.encode("utf-8"), stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if p.returncode != 0:
        raise RuntimeError(p.stderr.decode("utf-8", "replace")[:600])
    text = p.stdout.decode("utf-8", "replace")
    return [line.split("\t") for line in text.splitlines() if line]


def date_part(value, fmt):
    digits = re.sub(r"\D", "", value or "")
    if fmt == "yyyy":
        return digits[:4]
    if fmt == "yyyyMMdd":
        if len(digits) >= 8:
            return digits[:8]
        if len(digits) == 6:
            return digits + "01"
    raise RuntimeError(f"无法解析日期: {value!r} / {fmt}")


def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: renumber_business_no.py <out.sql>")
    out_path = sys.argv[1]

    seq_counter = defaultdict(int)
    mappings = []  # (db, table, id, old, new, rule_table, seq)
    for db, table, nocol, rule_table, datecol, fmt, prefix, lo, hi in PRIMARIES:
        rows = sql_query(
            f"SELECT id, `{nocol}`, `{datecol}` FROM `{db}`.`{table}` "
            f"WHERE id BETWEEN {lo} AND {hi} ORDER BY id;"
        )
        for rid, old, date_value in rows:
            # 旧合同号形如 HT-XS-2022-732...，只取 HT-XS，年份由日期段提供
            p = prefix if prefix else old.rsplit("-", 2)[0]
            d = date_part(date_value, fmt)
            key = (p, d)
            seq_counter[key] += 1
            seq = seq_counter[key]
            new = f"{p}-{d}-{seq:06d}"
            if p == "HT-CG":
                rule_table = "contract_header_purchase"
            elif p == "HT-XS":
                rule_table = "contract_header_sales"
            mappings.append((db, table, rid, old, new, rule_table, seq))
        print(f"[{db}.{table}] {len(rows)} rows")

    if len({m[3] for m in mappings}) != len(mappings):
        raise RuntimeError("旧编号存在重复，无法建立全局映射表")

    # 目标流水号不能在未重排数据中已存在
    for db, table, _nocol, _rule, _datecol, _fmt, _prefix, lo, hi in PRIMARIES:
        used = sorted({m[4] for m in mappings if m[0] == db and m[1] == table})
        for i in range(0, len(used), 500):
            chunk = ",".join(q(x) for x in used[i:i + 500])
            hit = sql_query(
                f"SELECT COUNT(*) FROM `{db}`.`{table}` "
                f"WHERE `{_nocol}` IN ({chunk}) AND id NOT BETWEEN {lo} AND {hi};"
            )
            if hit and int(hit[0][0]) > 0:
                raise RuntimeError(f"目标编号与存量冲突: {db}.{table} {hit[0][0]}")

    lines = [
        "-- 2026-12-05 业务编号按 cfg_code_rule 重排为 {prefix}-{date}-{6位流水}",
        "-- 由 deploy/seed/renumber_business_no.py 生成，幂等前提：旧编号仍为雪花格式",
        "DROP TABLE IF EXISTS settings._renumber_map;",
        "CREATE TABLE settings._renumber_map ("
        "old_no VARCHAR(80) NOT NULL PRIMARY KEY, new_no VARCHAR(80) NOT NULL, "
        "rule_table VARCHAR(64) NOT NULL, seq INT NOT NULL) ENGINE=InnoDB "
        "DEFAULT CHARSET=utf8mb4;",
        "INSERT INTO settings._renumber_map (old_no,new_no,rule_table,seq) VALUES",
    ]
    vals = [f"({q(old)},{q(new)},{q(rule)},{seq})" for _db, _t, _id, old, new, rule, seq in mappings]
    lines.append(",\n".join(vals) + ";")
    lines.append("")

    # 审批快照：form_data / title 中嵌入的旧编号同步替换
    lines.append("UPDATE settings.appr_instance a "
                 "JOIN settings._renumber_map m ON a.biz_no = m.old_no "
                 "SET a.form_data=REPLACE(a.form_data,m.old_no,m.new_no), "
                 "a.title=REPLACE(a.title,m.old_no,m.new_no);")
    lines.append("")

    # 全库字符列精确替换（包含主键 no 列及各业务表外键引用）
    cols = sql_query(
        "SELECT TABLE_SCHEMA,TABLE_NAME,COLUMN_NAME FROM information_schema.COLUMNS "
        "WHERE TABLE_SCHEMA IN ('polaris_contract','polaris_finance','polaris_asset','settings') "
        "AND DATA_TYPE IN "
        "('varchar','char','text','tinytext','mediumtext','longtext') "
        "AND TABLE_NAME <> '_renumber_map' "
        "ORDER BY TABLE_SCHEMA,TABLE_NAME,ORDINAL_POSITION;"
    )
    for db, table, col in cols:
        lines.append(
            f"UPDATE `{db}`.`{table}` t JOIN settings._renumber_map m ON t.`{col}` = m.old_no "
            f"SET t.`{col}` = m.new_no;"
        )
    lines.append("")

    # 编码规则游标：reset_monthly=1 的规则回到当前周期起始号，其余延续 2026 年最大流水
    for rule_table in sorted({m[5] for m in mappings}):
        if rule_table in RESET_RULES:
            last_no, last_period = 0, "202612"
        else:
            last_no = max(
                (seq for _db, _t, _id, _old, new, rule, seq in mappings
                 if rule == rule_table and "2026" in new),
                default=0,
            )
            last_period = "202612"
        lines.append(
            f"UPDATE settings.cfg_code_rule SET last_no={last_no}, last_period={q(last_period)} "
            f"WHERE table_name={q(rule_table)};"
        )
    lines.append("")
    lines.append("DROP TABLE settings._renumber_map;")
    lines.append("")

    with open(out_path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(lines))

    print(f"mappings={len(mappings)} columns={len(cols)} sql={out_path}")


if __name__ == "__main__":
    main()
