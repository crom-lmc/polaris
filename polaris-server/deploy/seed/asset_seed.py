# -*- coding: utf-8 -*-
"""资产中心业务单据造数模块（被 rebuild.py 引入）。"""
import random
import datetime
from decimal import Decimal

# 由 rebuild.py 注入的上下文（函数运行时使用）
ctx = None

def bind(context):
    global ctx
    ctx = context

# ---------------- 领用 / 归还 ----------------
def seed_use(cards):
    """每人入职领用主机+显示器；部分借用后归还。领用单走真实审批。"""
    e = ctx
    emps = e["emps"]
    sql = []
    rows = []  # (id, no, applicant_name, dept, card_no, asset_name, use_date, kind, status, org)
    nid = e["ID_USE"]
    idx = 0
    for emp in emps:
        cc, cc_name, org = e["emp_cc"](emp, idx)
        idx += 1
        # 主机 + 显示器各领用一张（一物一卡）
        own = [c for c in cards if c[8] == emp["name"] and c[2] in ("高性能台式计算机", "显示器")]
        for card in own[:2]:
            nid += 1
            no = f"LY-{card[11].year}-{nid:06d}"
            d = card[11]
            rows.append((nid, no, emp["name"], emp["org_name"], card[1], card[2],
                         e["dstr"](d), "领用", "IN_USE", org, emp["account_id"]))
    # 借用/归还：从公共打印机借用，部分已归还
    idx = 0
    printers = [c for c in cards if c[2] == "打印机"]
    for pr in printers[:40]:
        idx += 1
        emp = emps[idx % len(emps)]
        nid += 1
        y = random.randint(2022, 2025)
        m = random.randint(1, 12)
        d = e["rand_day"](y, m)
        returned = idx % 3 == 0
        ret = e["dstr"](d + datetime.timedelta(days=random.randint(20, 120))) if returned else ""
        rows.append((nid, f"JY-{y}-{nid:06d}", emp["name"], emp["org_name"], pr[1], pr[2],
                     e["dstr"](d), "借用", "RETURNED" if returned else "IN_USE", pr[10], emp["account_id"], ret))
    ins = []
    for r in rows:
        ret = r[11] if len(r) > 11 else ""
        purpose = e["q"]('入职领用' if r[7] == '领用' else '临时借用')
        ins.append(f"INSERT INTO ast_use (id,no,card_no,asset_name,applicant_name,dept_name,use_date,kind,expect_return_date,purpose,remark,return_date,approval_instance_id,status,org_code,created_at,updated_at,deleted) VALUES "
                   f"({r[0]},{e['q'](r[1])},{e['q'](r[4])},{e['q'](r[5])},{e['q'](r[2])},{e['q'](r[3])},{e['q'](r[6])},{e['q'](r[7])},'',{purpose},'',{e['q'](ret)},'',{e['q'](r[8])},{e['q'](r[9])},{e['q'](r[6]+' 09:00:00')},{e['q'](r[6]+' 09:00:00')},0);")
    e["exec_sql"]("polaris_asset", "\n".join(ins), "/tmp/seed_use.sql")
    print(f"[use] {len(rows)} rows")
    return rows

# ---------------- 调拨（针对公共打印机，不影响个人电脑） ----------------
def seed_transfer(cards):
    e = ctx
    sql = []
    nid = e["ID_TRANSFER"]
    printers = [c for c in cards if c[2] == "打印机"]
    emps = e["emps"]
    cnt = 0
    for i, pr in enumerate(printers):
        if i % 2 != 0:
            continue
        from_dept = pr[7]
        cc, cc_name, org = e["COST_CENTERS"][i % len(e["COST_CENTERS"])]
        to_cc, to_name, to_org = e["COST_CENTERS"][(i + 3) % len(e["COST_CENTERS"])]
        from_emp = emps[i % len(emps)]
        to_emp = emps[(i + 17) % len(emps)]
        nid += 1
        y = random.randint(2022, 2026)
        d = e["rand_day"](y, random.randint(1, 11))
        sql.append(f"INSERT INTO ast_transfer (id,no,card_no,from_dept,to_dept,custodian,status,org_code,created_at,updated_at,deleted,asset_name,from_custodian,transfer_date,from_cost_center,to_cost_center,org_name) VALUES "
                   f"({nid},{e['q'](f'DB-{y}-{nid:06d}')},{e['q'](pr[1])},{e['q'](from_dept)},{e['q'](to_name)},{e['q'](to_emp['name'])},'CONFIRMED',{e['q'](pr[10])},{e['q'](e['dstr'](d)+' 09:00:00')},{e['q'](e['dstr'](d)+' 09:00:00')},0,{e['q'](pr[2])},{e['q'](from_emp['name'])},{e['q'](e['dstr'](d))},{e['q'](cc)},{e['q'](to_cc)},{e['q'](from_dept)});")
        cnt += 1
    e["exec_sql"]("polaris_asset", "\n".join(sql), "/tmp/seed_transfer.sql")
    print(f"[transfer] {cnt} rows")
    return cnt

# ---------------- 盘点（每月每成本中心一次） ----------------
def seed_check(cards):
    e = ctx
    sql = []
    nid = e["ID_CHECK"]
    nid_item = e["ID_CHECK"] + 500000
    cnt = 0
    for (y, m) in e["MONTHS"]:
        for cc, cc_name, org in e["COST_CENTERS"]:
            nid += 1
            last = (datetime.date(y + (m == 12), (m % 12) + 1, 1) - datetime.timedelta(days=1))
            d = last
            plan = random.randint(8, 20)
            actual = plan - (1 if random.random() < 0.15 else 0)
            profit = max(actual - plan, 0)
            loss = max(plan - actual, 0)
            status = "DONE" if plan == actual else "RECHECK"
            checker = e["emps"][nid % len(e["emps"])]["name"]
            no = f"PD-{y}{m:02d}-{cc[-4:]}"
            dispose_no = f"BF-{y}{m:02d}-{cc[-4:]}" if loss > 0 else ""
            sql.append(f"INSERT INTO ast_check (id,no,check_name,check_date,status,org_code,created_at,updated_at,deleted,scope,checker,plan_count,actual_count,profit_count,loss_count,dispose_no,org_name) VALUES "
                       f"({nid},{e['q'](no)},{e['q'](f'{y}年{m}月{cc_name}盘点')},{e['q'](e['dstr'](d))},{e['q'](status)},{e['q'](org)},{e['q'](e['dstr'](d)+' 09:00:00')},{e['q'](e['dstr'](d)+' 09:00:00')},0,{e['q'](cc_name)},{e['q'](checker)},{plan},{actual},{profit},{loss},{e['q'](dispose_no)},{e['q'](cc_name)});")
            # 明细
            pool = [c for c in cards if c[10] == org][:plan]
            for k, c in enumerate(pool):
                nid_item += 1
                res = "LOSS" if (loss > 0 and k == 0) else ("PROFIT" if (profit > 0 and k == 0) else "NORMAL")
                sql.append(f"INSERT INTO ast_check_item (id,check_id,card_no,result,dispose_no,org_code,created_at,updated_at,deleted) VALUES "
                           f"({nid_item},{nid},{e['q'](c[1])},{e['q'](res)},{e['q'](dispose_no)},{e['q'](org)},{e['q'](e['dstr'](d)+' 09:00:00')},{e['q'](e['dstr'](d)+' 09:00:00')},0);")
            cnt += 1
    e["exec_sql"]("polaris_asset", "\n".join(sql), "/tmp/seed_check.sql")
    print(f"[check] {cnt} rows")
    return cnt

# ---------------- 折旧（每月每成本中心，引用卡片） ----------------
def seed_depreciation(cards):
    e = ctx
    sql = []
    nid = e["ID_DEP"]
    cnt = 0
    for (y, m) in e["MONTHS"]:
        for cc, cc_name, org in e["COST_CENTERS"]:
            pool = [c for c in cards if c[10] == org and c[6] > 0][:3]
            for c in pool:
                nid += 1
                monthly = round(float(c[6]) * 0.95 / 60, 2)
                vno = f"PZ-{y}{m:02d}-{nid:06d}"
                period = f"{y}-{m:02d}"
                sql.append(f"INSERT INTO ast_depreciation (id,card_no,period,amount,voucher_no,org_code,created_at,updated_at,deleted,asset_name,spec,original_value,residual_rate,dep_months,cost_center,subject) VALUES "
                           f"({nid},{e['q'](c[1])},{e['q'](period)},{monthly},{e['q'](vno)},{e['q'](org)},NOW(),NOW(),0,{e['q'](c[2])},{e['q'](c[4])},{c[6]},5.00,60,{e['q'](cc)},'固定资产');")
                cnt += 1
    e["exec_sql"]("polaris_asset", "\n".join(sql), "/tmp/seed_dep.sql")
    print(f"[depreciation] {cnt} rows")
    return cnt

# ---------------- 报废处置（每月若干，关联独立已报废卡片） ----------------
def seed_dispose(cards):
    # 个人电脑/显示器已在 build_cards 按人配齐；报废单挂独立 DISPOSED 卡片，不占员工在用终端
    e = ctx
    sql = []
    nid = e["ID_DISPOSE"]
    cid = e.get("ID_DISPOSE_CARD", 7390000000000000)
    items = [("高性能台式计算机", "i7-7700/16G/512G", 7800.00, "IT设备"),
             ("显示器", "24寸 1080P", 1580.00, "IT设备"),
             ("打印机", "A4 黑白激光", 3200.00, "办公设备")]
    emps = e["emps"]
    cnt = 0
    for (y, m) in e["MONTHS"]:
        for k in range(2):
            nid += 1
            cid += 1
            cnt += 1
            idx = nid + k
            cc, cc_name, org = e["COST_CENTERS"][idx % len(e["COST_CENTERS"])]
            emp = emps[idx % len(emps)]
            name, spec, val, category = (items[2] if idx % 20 == 0 else items[(idx // 2) % 2])
            d = e["rand_day"](y, m)
            day = e["dstr"](d)
            card_no = f"ZC-{day.replace('-', '')}-9{nid:05d}"
            check_no = f"PD-{y}{m:02d}-{cc[-4:]}"
            accum = round(val * 0.6, 2)
            net = round(val - accum, 2)
            vno = f"PZ-{y}{m:02d}-{nid:06d}"
            sql.append(f"INSERT INTO ast_asset_card (id,asset_no,name,category,spec,unit,original_value,dept_name,custodian,status,org_code,source_no,accept_no,contract_no,voucher_no,created_at,updated_at,deleted) VALUES "
                       f"({cid},{e['q'](card_no)},{e['q'](name)},{e['q'](category)},{e['q'](spec)},'台',{val},{e['q'](cc_name)},{e['q'](emp['name'])},'DISPOSED',{e['q'](org)},'','','',{e['q'](vno)},{e['q'](day+' 09:00:00')},NOW(),0);")
            sql.append(f"INSERT INTO ast_dispose (id,no,card_no,source_check_no,method,amount,write_off_amount,released_budget,voucher_no,status,org_code,created_at,updated_at,deleted,asset_name,spec,original_value,accum_dep,reason,apply_date,cost_center) VALUES "
                       f"({nid},{e['q'](f'BF-{y}-{nid:06d}')},{e['q'](card_no)},{e['q'](check_no)},'报废',{net},{net},{val},{e['q'](vno)},'DISPOSED',{e['q'](org)},{e['q'](day+' 09:00:00')},{e['q'](day+' 09:00:00')},0,{e['q'](name)},{e['q'](spec)},{val},{accum},{e['q']('达到使用年限，性能老化')},{e['q'](day)},{e['q'](cc)});")
            cnt += 1
    e["exec_sql"]("polaris_asset", "\n".join(sql), "/tmp/seed_dispose.sql")
    print(f"[dispose] {cnt} rows")
    return cnt

# ---------------- 低值易耗品库存 + 领用记录 ----------------
def seed_consumable():
    e = ctx
    # 120 条真实物品目录（12 组 × 10 类），与 fix_consumables / rebuild_v2 共用
    from consumable_items import ITEMS as items
    stock_by_cat = {"办公用品": (120, 20), "办公耗材": (60, 10), "IT耗材": (40, 8)}
    sql = []
    nid = e["ID_CONSUMABLE"]
    item_ids = []
    for ci, (cc, cc_name, org) in enumerate(e["COST_CENTERS"]):
        for name, cat, spec, unit in items[ci * 10:(ci + 1) * 10]:
            stock, th = stock_by_cat.get(cat, (40, 8))
            nid += 1
            item_ids.append((nid, name, org, cc))
            sql.append(f"INSERT INTO ast_consumable (id,name,category,spec,unit,stock,threshold,org_code,created_at,updated_at,deleted) VALUES "
                       f"({nid},{e['q'](name)},{e['q'](cat)},{e['q'](spec)},{e['q'](unit)},{stock},{th},{e['q'](org)},NOW(),NOW(),0);")
    e["exec_sql"]("polaris_asset", "\n".join(sql), "/tmp/seed_consumable.sql")
    # 领用记录
    sql2 = []
    nid2 = e["ID_CONSUMABLE_OUT"]
    cnt = 0
    for (y, m) in e["MONTHS"]:
        for item in random.sample(item_ids, min(3, len(item_ids))):
            nid2 += 1
            emp = e["emps"][nid2 % len(e["emps"])]
            d = e["rand_day"](y, m)
            qty = random.randint(1, 20)
            expense = f"FY-{y}{m:02d}-{nid2:06d}"
            vno = f"PZ-{y}{m:02d}-{nid2:06d}"
            sql2.append(f"INSERT INTO ast_consumable_out (id,no,item_id,item_name,qty,applicant_name,dept_name,expense_no,voucher_no,org_code,created_at,updated_at,deleted) VALUES "
                        f"({nid2},{e['q'](f'LYH-{y}-{nid2:06d}')},{item[0]},{e['q'](item[1])},{qty},{e['q'](emp['name'])},{e['q'](emp['org_name'])},{e['q'](expense)},{e['q'](vno)},{e['q'](item[2])},{e['q'](e['dstr'](d)+' 09:00:00')},{e['q'](e['dstr'](d)+' 09:00:00')},0);")
            cnt += 1
    e["exec_sql"]("polaris_asset", "\n".join(sql2), "/tmp/seed_consumable_out.sql")
    print(f"[consumable] {len(item_ids)} items, [consumable_out] {cnt} rows")
    return len(item_ids), cnt

# ---------------- 账实核对 ----------------
def seed_reconcile():
    e = ctx
    sql = []
    nid = e["ID_CARD"] + 9000000
    cnt = 0
    for (y, m) in e["MONTHS"]:
        period = f"{y}-{m:02d}"
        gross = round(random.uniform(800000, 1500000), 2)
        fin = round(gross + random.uniform(-3000, 3000), 2)
        diff = round(fin - gross, 2)
        sql.append(f"INSERT INTO ast_reconcile (id,period,ledger_total,ledger_gross,finance_gross,finance_write_off,clearing_net,diff_amount,status,remark,org_code,created_at,updated_at,deleted) VALUES "
                   f"({nid},{e['q'](period)},{gross},{gross},{fin},0,0,{diff},'DONE','服务端按总额对账',{e['q']('XC0001')},NOW(),NOW(),0);")
        nid += 1
        cnt += 1
    e["exec_sql"]("polaris_asset", "\n".join(sql), "/tmp/seed_reconcile.sql")
    print(f"[reconcile] {cnt} rows")
    return cnt
