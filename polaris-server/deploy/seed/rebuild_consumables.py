#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""重建低值易耗品：180 条真实物品目录 + 2022至今领用记录 + 库存补充记录。在 106 执行生成 SQL。

口径：
1. 物品 180 条：18 品类 × 10 品牌型号，品类交错，避免首屏全是 A4 纸。
2. 领用记录：381 名真实在职员工，按月生成；鼠标/键盘/U盘 每人合计仅 1~2 次，
   办公用品/耗材按高频领用。报销单/凭证号全部引用 fin_expense 真实单据。
3. 补充记录：每种物品 4~6 条，供应商/经办人真实，覆盖 2022至今。
4. 幂等：固定 ID 段先 DELETE，备份表按主键去重，只写一次。
"""
import datetime
import random
import subprocess
import sys
from collections import defaultdict

from consumable_items import CATALOG, CAT_ORDER, DURABLE_CATS, ITEMS

MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']
ITEM_BASE = 7260000000000000
OUT_BASE = 7270000000000000
OUT_END = 7270000000006000
RESTOCK_BASE = 7290000000000000
RESTOCK_END = 7290000000005000
random.seed(20261206)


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


TODAY = datetime.date(2026, 12, 6)


def rday(y, m):
    last = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][m - 1]
    if y == 2024 and m == 2:
        last = 29
    if (y, m) >= (TODAY.year, TODAY.month):
        last = TODAY.day
    return datetime.date(y, m, random.randint(1, last))


def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: rebuild_consumables.py <out.sql>")
    out = sys.argv[1]

    emps = [dict(name=r[0], org=r[1], dept=r[2]) for r in query(
        "ehr", "SELECT e.name,e.org_code,COALESCE(o.name,'') FROM ehr_employee e "
               "LEFT JOIN ehr_org_node o ON o.code=e.org_code "
               "WHERE e.status<>60 AND e.deleted=0 AND e.name<>'演示用户' "
               "ORDER BY e.name,e.emp_no;")]
    if len(emps) < 100:
        raise RuntimeError(f"在职员工仅 {len(emps)} 人")
    org_names = {r[0]: r[1] for r in query(
        "ehr", "SELECT code,name FROM ehr_org_node WHERE deleted=0;")}

    expenses = [dict(no=r[0], voucher=r[1], day=r[2]) for r in query(
        "polaris_finance", "SELECT no,voucher_no,date FROM fin_expense "
                           "WHERE deleted=0 AND voucher_no<>'' ORDER BY date;")]
    if len(expenses) < 100:
        raise RuntimeError(f"真实报销单仅 {len(expenses)} 条")

    item_ids = {}
    for i, (name, cat, spec, unit, kind) in enumerate(ITEMS, 1):
        item_ids[(i - 1, kind)] = ITEM_BASE + i

    lines = [
        "-- 重建低值易耗品：180 物品 + 2022至今领用 + 库存补充（rebuild_consumables.py 生成）",
        "USE polaris_asset;",
        "CREATE TABLE IF NOT EXISTS bak_220_ast_consumable AS SELECT * FROM ast_consumable WHERE 1=0;",
        "INSERT INTO bak_220_ast_consumable SELECT c.* FROM ast_consumable c "
        "WHERE NOT EXISTS (SELECT 1 FROM bak_220_ast_consumable b WHERE b.id=c.id);",
        "CREATE TABLE IF NOT EXISTS bak_220_ast_consumable_out AS SELECT * FROM ast_consumable_out WHERE 1=0;",
        "INSERT INTO bak_220_ast_consumable_out SELECT o.* FROM ast_consumable_out o "
        "WHERE NOT EXISTS (SELECT 1 FROM bak_220_ast_consumable_out b WHERE b.id=o.id);",
        "CREATE TABLE IF NOT EXISTS bak_220_ast_consumable_restock AS SELECT * FROM ast_consumable_restock WHERE 1=0;",
        "INSERT INTO bak_220_ast_consumable_restock SELECT r.* FROM ast_consumable_restock r "
        "WHERE NOT EXISTS (SELECT 1 FROM bak_220_ast_consumable_restock b WHERE b.id=r.id);",
        f"DELETE FROM ast_consumable_out WHERE id BETWEEN {OUT_BASE+1} AND {OUT_END};",
        f"DELETE FROM ast_consumable_restock WHERE id BETWEEN {RESTOCK_BASE+1} AND {RESTOCK_END};",
        f"DELETE FROM ast_consumable WHERE id BETWEEN {ITEM_BASE+121} AND {ITEM_BASE+180};",
        "-- 1) 物品目录：1~120 原位更新，121~180 新增",
    ]

    stock_of = {}
    for i, (name, cat, spec, unit, kind) in enumerate(ITEMS, 1):
        iid = ITEM_BASE + i
        base = {"鼠标": 60, "键盘": 50, "U盘": 80, "移动硬盘": 25,
                "网线": 150, "HDMI线": 120, "数据线": 200, "插排": 80, "电池": 300,
                "硒鼓": 45, "粉盒": 45, "墨盒": 60, "墨水": 90,
                "复印纸": 600, "笔记本": 400, "中性笔": 500, "文件夹": 260, "便利贴": 300}
        stock = base.get(kind, 100) + random.randint(0, base.get(kind, 100) // 2)
        threshold = max(5, stock // 12)
        stock_of[iid] = stock
        if i <= 120:
            lines.append(f"UPDATE ast_consumable SET name={q(name)},category={q(cat)},spec={q(spec)},"
                         f"unit={q(unit)},stock={stock},threshold={threshold},updated_at=NOW() WHERE id={iid};")
        else:
            lines.append(f"INSERT INTO ast_consumable (id,name,category,spec,unit,stock,threshold,org_code,"
                         f"created_at,updated_at,deleted) VALUES ({iid},{q(name)},{q(cat)},{q(spec)},{q(unit)},"
                         f"{stock},{threshold},{q('XC0001000100010001')},NOW(),NOW(),0);")
    # 2) 领用记录：按月 60 个月，鼠标键盘类每人限 1~2 次
    lines.append("-- 2) 领用记录：办公用品/耗材高频，鼠标键盘U盘每人 1~2 次")
    seq = defaultdict(lambda: 100)
    def next_no(prefix, d):
        day = d.strftime("%Y%m%d")
        seq[(prefix, day)] += 1
        return f"{prefix}-{day}-{seq[(prefix, day)]:06d}"

    durable_used = defaultdict(int)
    durable_items = [iid for (idx, kind), iid in item_ids.items() if kind in DURABLE_CATS]
    normal_items = [iid for (idx, kind), iid in item_ids.items() if kind not in DURABLE_CATS]
    rows = []
    oid = OUT_BASE
    months = [(y, m) for y in range(2022, 2027) for m in range(1, 13)
              if (y, m) <= (2026, 12)]
    for y, m in months:
        n = random.randint(28, 42)
        for _ in range(n):
            d = rday(y, m)
            emp = random.choice(emps)
            # 鼠标键盘U盘：每人对该类合计仅 1~2 次，避免频繁领用
            if random.random() < 0.16:
                used = sum(v for (person, _), v in durable_used.items() if person == emp["name"])
                candidates = [i for i in durable_items if durable_used[(emp["name"], i)] == 0]
                if used >= 2 or not candidates:
                    iid = random.choice(normal_items)
                else:
                    iid = random.choice(candidates)
                    durable_used[(emp["name"], iid)] += 1
            else:
                iid = random.choice(normal_items)
            item_idx = iid - ITEM_BASE - 1
            name, cat, spec, unit, kind = ITEMS[item_idx]
            qty = 1 if kind in DURABLE_CATS else random.randint(1, 12)
            exp = random.choice(expenses)
            oid += 1
            created = d.isoformat() + " 09:00:00"
            rows.append(f"({oid},{q(next_no('FY', d))},{iid},{q(name)},{qty},{q(emp['name'])},"
                        f"{q(emp['dept'] or org_names.get(emp['org'],''))},{q(exp['no'])},{q(exp['voucher'])},"
                        f"{q(emp['org'])},{q(created)},{q(created)},0)")
    lines.append("INSERT INTO ast_consumable_out (id,no,item_id,item_name,qty,applicant_name,dept_name,"
                 "expense_no,voucher_no,org_code,created_at,updated_at,deleted) VALUES")
    lines.append(",\n".join(rows) + ";")

    # 3) 补充记录：每种物品 4~6 条
    lines.append("-- 3) 库存补充记录：每种物品 4~6 条")
    suppliers = ["西安晨光文具商贸有限公司", "得力集团西安分公司", "齐心办公用品西安供应商",
                 "西安秦芯服务器科技有限公司", "上海锐驰外设科技有限公司", "苏州华辰网络系统有限公司",
                 "西安百脑汇数码科技有限公司", "深圳绿联科技有限公司西安经销商"]
    remarks = ["月度常规补货", "库存预警补充", "项目集中领用前备货", "季度盘点后补充", "年度集中采购到货"]
    restock_rows = []
    rid = RESTOCK_BASE
    for i, (name, cat, spec, unit, kind) in enumerate(ITEMS, 1):
        iid = ITEM_BASE + i
        for _ in range(random.randint(4, 6)):
            d = rday(random.randint(2022, 2026), random.randint(1, 12))
            emp = random.choice(emps)
            rid += 1
            created = d.isoformat() + " 10:00:00"
            restock_rows.append(f"({rid},{q(next_no('BK', d))},{iid},{q(name)},"
                                f"{random.randint(20, 200)},{q(random.choice(suppliers))},"
                                f"{q(emp['name'])},{q(random.choice(remarks))},{q(emp['org'])},"
                                f"{q(created)},{q(created)},0)")
    lines.append("INSERT INTO ast_consumable_restock (id,no,item_id,item_name,qty,supplier,operator_name,"
                 "remark,org_code,created_at,updated_at,deleted) VALUES")
    lines.append(",\n".join(restock_rows) + ";")

    last_no = next_no("BK", datetime.date(2026, 12, 1))
    period = "".join(c for c in last_no if c.isdigit())[:8]
    last_seq = int(last_no.rsplit("-", 1)[1])
    lines += [
        "-- 4) BK 单号规则",
        "USE settings;",
        "INSERT IGNORE INTO cfg_code_rule (id,app_code,table_name,remark,prefix,separator_char,seq_length,"
        "pad_zero,start_no,date_format,expr_format,last_no,last_period,deleted) VALUES "
        f"(11806,'asset','ast_consumable_restock','低值易耗品库存补充单','BK','-',6,1,1,'yyyyMMdd',"
        f"'{{prefix}}-{{date}}-{{seq}}',{last_seq},{q(period)},0);",
        f"UPDATE cfg_code_rule SET last_no=GREATEST(last_no,{last_seq}),last_period={q(period)} "
        "WHERE table_name='ast_consumable_restock' AND deleted=0;",
        "-- 5) 复核",
        "SELECT category,COUNT(*) c FROM polaris_asset.ast_consumable WHERE deleted=0 GROUP BY category;",
        "SELECT COUNT(*) items,COUNT(DISTINCT name) names FROM polaris_asset.ast_consumable WHERE deleted=0;",
        "SELECT COUNT(*) outs,SUM(qty) qty FROM polaris_asset.ast_consumable_out WHERE deleted=0;",
        "SELECT COUNT(*) restocks FROM polaris_asset.ast_consumable_restock WHERE deleted=0;",
    ]
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"generated {out}: items={len(ITEMS)}, outs={len(rows)}, restocks={len(restock_rows)}, "
          f"durable_people={len(durable_used)}, last_bk={last_no}")


if __name__ == "__main__":
    main()
