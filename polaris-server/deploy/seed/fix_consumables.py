#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""DEPRECATED: 低值易耗品修复入口已迁移到 rebuild_consumables.py。

保留旧实现仅供历史追溯，勿再执行；全量重建由 rebuild_v2.py 调用 rebuild_consumables.py。

旧说明（生成 SQL，在 106 执行）：
1) 120 条物品改成真实多样名称/规格/单位（与 consumable_items.py 一致）；
2) 每种物品补齐领用出库记录（每种至少 2 条新记录），出库单 item_name 同步新名称；
3) 新建 ast_consumable_restock 补充记录表，造 2 条/物品的历史补充记录；
4) 登记 BK 单号规则。幂等：固定 ID 段先 DELETE，重建表 IF NOT EXISTS，备份只建一次。
"""
import re
import random
import datetime
from collections import defaultdict
from pathlib import Path
from consumable_items import ITEMS

random.seed(20261206)
OUT = Path(__file__).with_name("fix_consumables.sql")
ITEM_BASE = 7260000000000000
OUT_BASE = 7270000000001000
RESTOCK_BASE = 7290000000000000

CC = [
    ("基础平台项目", "XC0001000100010001"), ("业务中台项目", "XC0001000100010002"),
    ("质量保障项目", "XC0001000100010003"), ("终端体验项目", "XC0001000200010001"),
    ("数据智能项目", "XC0001000200010002"), ("架构演进项目", "XC0001000200010003"),
    ("前端研发项目", "XC0001000600020001"), ("交付保障项目", "XC0001000600020002"),
    ("创新孵化项目", "XC0001000700010001"), ("基础设施项目", "XC0001000700010002"),
    ("后端研发项目", "XC0001000700010003"), ("测试交付项目", "XC0001000700010004"),
]
PEOPLE = ["宋欣妍", "徐敏", "苏明轩", "罗丽", "吴刚娜", "魏涛勇", "高敏", "马丽",
          "郭平芳", "吴磊", "冯超明", "韩磊", "孙静", "陈亮", "何宏远", "李宁",
          "王力强", "周海燕", "郑刚", "刘思远", "赵文博", "黄晓薇", "林志强", "谢雨桐"]
SUPPLIERS = ["西安晨光文具商贸有限公司", "得力集团西安分公司", "齐心办公用品西安供应商",
             "西安秦芯服务器科技有限公司", "上海锐驰外设科技有限公司", "苏州华辰网络系统有限公司"]

# 与历史造数（FY-YYYYMMDD-000001 起）错开：新单号从 000101 起，避免唯一键冲突。
SEQ = defaultdict(lambda: 100)

def q(s):
    return "''" if s is None else "'" + str(s).replace("\\", "\\\\").replace("'", "\\'") + "'"

def next_no(prefix, d):
    key = (prefix, d.strftime("%Y%m%d"))
    SEQ[key] += 1
    return f"{prefix}-{key[1]}-{SEQ[key]:06d}", SEQ[key]

def rday():
    y = random.randint(2022, 2026)
    m = random.randint(1, 12)
    if (y, m) > (2026, 11):
        m = random.randint(1, 11)
    last = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][m - 1]
    return datetime.date(y, m, random.randint(1, last))

def main():
    lines = [
        "USE polaris_asset;",
        "CREATE TABLE IF NOT EXISTS bak_215_ast_consumable AS SELECT * FROM ast_consumable;",
        "CREATE TABLE IF NOT EXISTS bak_215_ast_consumable_out AS SELECT * FROM ast_consumable_out;",
        "CREATE TABLE IF NOT EXISTS ast_consumable_restock (",
        "  id BIGINT(20) NOT NULL PRIMARY KEY,",
        "  no VARCHAR(32) NOT NULL,",
        "  item_id BIGINT(20) NOT NULL,",
        "  item_name VARCHAR(200) NOT NULL,",
        "  qty INT(11) NOT NULL,",
        "  supplier VARCHAR(200) NOT NULL DEFAULT '',",
        "  operator_name VARCHAR(64) NOT NULL DEFAULT '',",
        "  remark VARCHAR(500) NOT NULL DEFAULT '',",
        "  org_code VARCHAR(64) NOT NULL,",
        "  created_at DATETIME NOT NULL,",
        "  updated_at DATETIME DEFAULT NULL,",
        "  deleted TINYINT(1) NOT NULL DEFAULT 0,",
        "  UNIQUE KEY uk_restock_no (no), KEY idx_item (item_id), KEY idx_org (org_code)",
        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='低值易耗品库存补充记录';",
        "-- 幂等：只清本脚本固定 ID 段，不动历史业务数据",
        f"DELETE FROM ast_consumable_out WHERE id BETWEEN {OUT_BASE+1} AND {OUT_BASE+240};",
        f"DELETE FROM ast_consumable_restock WHERE id BETWEEN {RESTOCK_BASE+1} AND {RESTOCK_BASE+240};",
        "-- 1) 物品真实命名",
    ]
    for col, idx in (("name", 0), ("category", 1), ("spec", 2), ("unit", 3)):
        lines.append(f"UPDATE ast_consumable SET {col} = CASE id")
        for i, row in enumerate(ITEMS, 1):
            lines.append(f"  WHEN {ITEM_BASE+i} THEN {q(row[idx])}")
        lines.append(f"  ELSE {col} END WHERE id BETWEEN {ITEM_BASE+1} AND {ITEM_BASE+120};")
    lines += [
        "-- 2) 领用记录物品名同步新名称（按 item_id 回填，保持历史口径一致）",
        "UPDATE ast_consumable_out o JOIN ast_consumable c ON c.id = o.item_id",
        "   SET o.item_name = c.name WHERE o.deleted = 0;",
        "-- 3) 每种物品补 2 条真实领用出库记录",
    ]
    oid = OUT_BASE
    out_rows = []
    for i, item in enumerate(ITEMS, 1):
        item_id = ITEM_BASE + i
        for _ in range(2):
            oid += 1
            d = rday()
            no, _ = next_no("FY", d)
            people = random.choice(PEOPLE)
            dept, org = random.choice(CC)
            qty = random.randint(2, 25)
            day = d.strftime("%Y%m%d")
            expense_no = f"BX-{day}-{random.randint(1, 999):06d}"
            voucher_no = f"PZ-{day}-{random.randint(1, 999):06d}"
            created = d.strftime("%Y-%m-%d") + " 09:00:00"
            out_rows.append(
                f"({oid},{q(no)},{item_id},{q(item[0])},{qty},{q(people)},{q(dept)},"
                f"{q(expense_no)},{q(voucher_no)},{q(org)},{q(created)},{q(created)},0)")
    lines.append("INSERT INTO ast_consumable_out (id,no,item_id,item_name,qty,applicant_name,dept_name,expense_no,voucher_no,org_code,created_at,updated_at,deleted) VALUES")
    lines.append(",\n".join(out_rows) + ";")
    lines.append("-- 4) 每种物品 2 条历史补充记录")
    rid = RESTOCK_BASE
    restock_rows = []
    last_no, last_seq = "", 0
    for i, item in enumerate(ITEMS, 1):
        item_id = ITEM_BASE + i
        for _ in range(2):
            rid += 1
            d = rday()
            no, seq = next_no("BK", d)
            last_no, last_seq = no, seq
            dept, org = random.choice(CC)
            qty = random.randint(40, 300)
            supplier = random.choice(SUPPLIERS)
            operator = random.choice(PEOPLE)
            remark = random.choice(["月度常规补货", "库存预警补充", "项目集中领用前备货", "季度盘点后补充"])
            restock_rows.append(
                f"({rid},{q(no)},{item_id},{q(item[0])},{qty},{q(supplier)},{q(operator)},"
                f"{q(remark)},{q(org)},{q(d.strftime('%Y-%m-%d')+' 10:00:00')},"
                f"{q(d.strftime('%Y-%m-%d')+' 10:00:00')},0)")
    lines.append("INSERT INTO ast_consumable_restock (id,no,item_id,item_name,qty,supplier,operator_name,remark,org_code,created_at,updated_at,deleted) VALUES")
    lines.append(",\n".join(restock_rows) + ";")
    period = re.sub(r"\D", "", last_no)[:8]
    lines += [
        "-- 5) 补充单号规则（与 settings 迁移 141 口径一致）",
        "USE settings;",
        "INSERT IGNORE INTO cfg_code_rule (id,app_code,table_name,remark,prefix,separator_char,seq_length,pad_zero,start_no,date_format,expr_format,last_no,last_period,deleted)",
        f"VALUES (11806,'asset','ast_consumable_restock','低值易耗品库存补充单','BK','-',6,1,1,'yyyyMMdd','{{prefix}}-{{date}}-{{seq}}',{last_seq},{q(period)},0);",
        "UPDATE cfg_code_rule SET last_no = GREATEST(last_no, " + str(last_seq) + "), last_period = " + q(period) +
        " WHERE table_name = 'ast_consumable_restock' AND deleted = 0;",
        "-- 复核",
        "SELECT COUNT(*) items, COUNT(DISTINCT name) names FROM polaris_asset.ast_consumable WHERE deleted=0;",
        "SELECT COUNT(*) outs FROM polaris_asset.ast_consumable_out WHERE deleted=0;",
        "SELECT COUNT(*) restocks FROM polaris_asset.ast_consumable_restock WHERE deleted=0;",
    ]
    OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"generated {OUT} ({len(lines)} lines), out={len(out_rows)}, restock={len(restock_rows)}, last_no={period}/{last_seq}")

if __name__ == "__main__":
    main()
