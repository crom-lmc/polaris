#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
全链条造数 v2：2022-01 ~ 2026-11 资产/合同/财务 + 真实审批单。
在 106 服务器执行。
"""
import os, sys, csv, json, time, random, argparse, datetime, subprocess, re
from collections import defaultdict
from decimal import Decimal

# -------- 配置 --------
MYSQL_CMD = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
             'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']
EMP_FILE = "/opt/polaris/seed-rebuild/emp_list.tsv"
APPROVAL_URL = "http://127.0.0.1:9007/internal/approval"
INTERNAL_TOKEN = "0ad8e9687f6df080a12175b439127af126c40843873af235"
START_Y, START_M = 2022, 1
END_Y, END_M = 2026, 11
random.seed(20261205)

ID = dict(card=7200000000000000, use=7210000000000000, transfer=7220000000000000,
          check=7230000000000000, dep=7240000000000000, dispose=7250000000000000,
          consumable=7260000000000000, conout=7270000000000000, reconcile=7280000000000000,
          project=7300000000000000, plan=7310000000000000, contract=7320000000000000,
          item=7330000000000000, accept=7340000000000000, payplan=7350000000000000,
          arap=7360000000000000, voucher=7370000000000000, budget=7380000000000000,
          dispose_card=7390000000000000)

CC = [
    ("CC-XC0001000100010001", "基础平台项目", "XC0001000100010001"),
    ("CC-XC0001000100010002", "业务中台项目", "XC0001000100010002"),
    ("CC-XC0001000100010003", "质量保障项目", "XC0001000100010003"),
    ("CC-XC0001000200010001", "终端体验项目", "XC0001000200010001"),
    ("CC-XC0001000200010002", "数据智能项目", "XC0001000200010002"),
    ("CC-XC0001000200010003", "架构演进项目", "XC0001000200010003"),
    ("CC-XC0001000600020001", "前端研发项目", "XC0001000600020001"),
    ("CC-XC0001000600020002", "交付保障项目", "XC0001000600020002"),
    ("CC-XC0001000700010001", "创新孵化项目", "XC0001000700010001"),
    ("CC-XC0001000700010002", "基础设施项目", "XC0001000700010002"),
    ("CC-XC0001000700010003", "后端研发项目", "XC0001000700010003"),
    ("CC-XC0001000700010004", "测试交付项目", "XC0001000700010004"),
]

# 项目名称按当年物料主题命名，避免「YYYY年N号建设项目」这种模板名
PROJECT_NAMES = {
    "XM-2022-000001": "2022年移动办公终端采购项目", "XM-2022-000002": "2022年存储阵列扩容建设项目", "XM-2022-000003": "2022年园区网络设备升级项目",
    "XM-2023-000001": "2023年笔记本电脑批量采购项目", "XM-2023-000002": "2023年数据中心存储扩容项目", "XM-2023-000003": "2023年交换机设备更新改造项目",
    "XM-2024-000001": "2024年办公笔记本替换项目", "XM-2024-000002": "2024年统一存储平台建设项目", "XM-2024-000003": "2024年核心网络设备迭代项目",
    "XM-2025-000001": "2025年移动办公设备升级项目", "XM-2025-000002": "2025年海量存储扩容建设项目", "XM-2025-000003": "2025年高速网络设备采购项目",
    "XM-2026-000001": "2026年AI办公终端采购项目", "XM-2026-000002": "2026年分布式存储建设项目", "XM-2026-000003": "2026年高速交换机采购项目",
}
# 均为 COOPERATING 且未被 ACTIVE 黑名单拉黑的真实合作方
SUPPLIERS = [
    ("GYS-2026-000321", "秦芯服务器", "西安秦芯服务器科技有限公司"),
    ("GYS-2026-000304", "锐驰外设", "上海锐驰外设科技有限公司"),
    ("GYS-2026-000306", "恒电电源", "成都恒电电源科技有限公司"),
    ("GYS-2026-000325", "华辰网络", "苏州华辰网络系统有限公司"),
    ("GYS-2026-000326", "视界光影", "广州视界光影科技有限公司"),
]
CUSTOMERS = [
    ("GYS-2026-000122", "星辰信息", "西安星辰信息技术股份公司"),
    ("GYS-2026-000123", "汇通网络", "西安汇通网络科技有限公司"),
    ("GYS-2026-000126", "嘉禾网络", "广州嘉禾网络科技股份公司"),
    ("GYS-2026-000127", "腾达网络", "上海腾达网络科技股份公司"),
    ("GYS-2026-000131", "优创信息", "北京优创信息技术股份公司"),
    ("GYS-2026-000134", "信科网络", "成都信科网络科技有限责任公司"),
]

def months():
    out = []
    y, m = START_Y, START_M
    while (y, m) <= (END_Y, END_M):
        out.append((y, m))
        m += 1
        if m == 13: y, m = y+1, 1
    return out
MONTHS = months()

def q(s):
    if s is None: return "''"
    return "'" + str(s).replace("\\", "\\\\").replace("'", "\\'") + "'"

# 全局流水号计数器：同一前缀 + 同一日期周期内递增，模拟 cfg_code_rule 的 {prefix}-{date}-{6位流水}
SEQ = defaultdict(int)

def next_no(prefix, value, fmt="yyyyMMdd"):
    digits = re.sub(r"\D", "", str(value))
    dpart = digits[:4] if fmt == "yyyy" else digits[:8]
    if fmt == "yyyyMMdd" and len(dpart) == 6:
        dpart += "01"
    SEQ[(prefix, dpart)] += 1
    return f"{prefix}-{dpart}-{SEQ[(prefix, dpart)]:06d}"

def ds(d): return d.strftime("%Y-%m-%d")
def rday(y, m):
    import calendar
    last = calendar.monthrange(y, m)[1]
    return datetime.date(y, m, random.randint(1, last))
def exec_sql(db, sql, tag):
    path = f"/tmp/_seed_{tag}.sql"
    with open(path, "w", encoding="utf-8") as f:
        f.write("USE " + db + ";\n" + sql)
    with open(path, "rb") as fh:
        p = subprocess.run(MYSQL_CMD, stdin=fh, capture_output=True, text=True)
    if p.returncode != 0:
        print(f"[SQL ERR {tag}] {p.stderr[:400]}", file=sys.stderr)
    return p

def load_emps():
    out = []
    with open(EMP_FILE, encoding="utf-8") as f:
        for row in csv.DictReader(f, delimiter="\t"):
            out.append(dict(id=row["id"], name=row["name"], org_code=row["org_code"],
                            org_name=row["org_name"], account_id=row["account_id"]))
    return out

def emp_cc(emp, idx=0):
    for code, name, org in CC:
        if emp["org_code"].startswith(org): return code, name, org
    c = CC[idx % len(CC)]
    return c[0], c[1], c[2]

# -------- 审批 API --------
import urllib.request
def api(method, path, body=None):
    data = json.dumps(body, ensure_ascii=False).encode() if body is not None else None
    h = {"X-Internal-Token": INTERNAL_TOKEN}
    if data: h["Content-Type"] = "application/json"
    req = urllib.request.Request(APPROVAL_URL + path, data=data, method=method, headers=h)
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            return json.loads(r.read().decode())
    except Exception as ex:
        print(f"[API ERR] {method} {path}: {ex}", file=sys.stderr)
        return None

def start_approve(biz_type, biz_id, biz_no, title, applicant_id, applicant_name,
                  form_data, approver_id, approver_name, callback=""):
    resp = api("POST", "/start", dict(
        bizType=biz_type, bizId=str(biz_id), bizIdKind="DOC", bizNo=biz_no,
        title=title, applicantId=int(applicant_id), applicantName=applicant_name,
        callbackUrl=callback, formData=form_data))
    if not resp or resp.get("code") != 0 or not resp.get("data"):
        return None
    inst = resp["data"]
    iid = inst.get("id")
    # 逐级通过所有当前待办
    for _ in range(4):
        detail = api("GET", f"/instances/{iid}?viewerId={applicant_id}")
        tasks = (detail or {}).get("data", {}).get("tasks", []) if detail else inst.get("tasks", [])
        pending = [t for t in tasks if t.get("status") == 0]
        if not pending: break
        for t in pending:
            aid = t.get("approverId") or approver_id
            aname = t.get("approverName") or approver_name
            api("POST", f"/tasks/{t['id']}/approve", dict(
                operatorId=int(aid), operatorName=aname, opinion="同意"))
    return iid

# -------- 人员分组 --------
def finance_people(emps):
    """财务中心人员（org_code 以 XC00010003 开头 或 position 财务）"""
    return [e for e in emps if e["org_code"].startswith("XC00010003")]

def sales_people(emps):
    return [e for e in emps if e["org_code"].startswith("XC00010009")]

# ================= 资产 =================
def clean_asset():
    tables = ["ast_asset_card","ast_use","ast_transfer","ast_check","ast_check_item",
              "ast_depreciation","ast_dispose","ast_consumable","ast_consumable_out",
              "ast_inbound","ast_reconcile"]
    sql = "SET FOREIGN_KEY_CHECKS=0;\n" + "".join(f"DELETE FROM {t};\n" for t in tables) + "SET FOREIGN_KEY_CHECKS=1;"
    exec_sql("polaris_asset", sql, "clean_asset")
    print("[clean asset] done")

def build_cards(emps):
    sql = []; nid = ID["card"]; cards = []
    for idx, emp in enumerate(emps):
        cc, ccn, org = emp_cc(emp, idx)
        d = rday(2022, random.randint(1, 12))
        for name, spec, val in [("高性能台式计算机","i7-12700/32G/1T","7800.00"),("显示器","27寸 2K","1580.00")]:
            nid += 1
            no = next_no("ZC", ds(d))
            sql.append(f"INSERT INTO ast_asset_card (id,asset_no,name,category,spec,unit,original_value,dept_name,custodian,status,org_code,created_at,updated_at,deleted) VALUES "
                       f"({nid},{q(no)},{q(name)},'IT设备',{q(spec)},'台',{val},{q(emp['org_name'])},{q(emp['name'])},'IN_USE',{q(org)},{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
            cards.append(dict(id=nid, no=no, name=name, spec=spec, val=val, custodian=emp["name"], org=org, dept=emp["org_name"], date=ds(d)))
    for cc, ccn, org in CC:
        for k in range(2):
            nid += 1
            d = rday(2022, random.randint(1, 12))
            no = next_no("ZC", ds(d))
            sql.append(f"INSERT INTO ast_asset_card (id,asset_no,name,category,spec,unit,original_value,dept_name,custodian,status,org_code,created_at,updated_at,deleted) VALUES "
                       f"({nid},{q(no)},'打印机','办公设备','A4 黑白激光','台','3200.00',{q(ccn)},'','IDLE',{q(org)},{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
            cards.append(dict(id=nid, no=no, name="打印机", spec="A4 黑白激光", val="3200.00", custodian="", org=org, dept=ccn, date=ds(d)))
    # 网络设备 / 专用设备：前端 category 下拉的四类必须都有数据。
    # 与 deploy/seed/fill_asset_categories.py 同一份清单，防止全量重建后网络/专用两类回到 0。
    net_items = [("核心交换机", "H3C S6520X-54QC", "42800.00", "台"),
                 ("接入交换机", "华为 S5735-S24T4X", "6800.00", "台"),
                 ("无线AP", "锐捷 RG-AP820-L", "1850.00", "台"),
                 ("企业级路由器", "深信服 AF-1000", "28600.00", "台"),
                 ("下一代防火墙", "深信服 AF-2000", "56800.00", "台"),
                 ("网络机柜", "42U 标准机柜", "3200.00", "台"),
                 ("负载均衡器", "F5 BIG-IP 2000S", "88500.00", "台"),
                 ("无线控制器", "锐捷 RG-WS6008", "21800.00", "台")]
    sp_items = [("净水器", "美的商用净饮机 JD-1757", "3800.00", "台"),
                ("AED 除颤仪", "飞利浦 HeartStart FRx", "16800.00", "台"),
                ("会议室显示器", "华为智慧屏 SE65", "9800.00", "台"),
                ("投影仪", "爱普生 CB-X06", "4600.00", "台"),
                ("视频会议终端", "华为 CloudLink Box 300", "23000.00", "台"),
                ("碎纸机", "得力 9904", "1200.00", "台"),
                ("考勤机", "海康威视 DS-K1T804", "1800.00", "台"),
                ("门禁一体机", "中控智慧 F7", "2200.00", "台")]
    net_owners = [("XC0001000100010001", "基础平台项目", "吕桂杰"),
                  ("XC0001000100010002", "业务中台项目", "朱丽军"),
                  ("XC0001000100010003", "质量保障项目", "吕桂杰"),
                  ("XC0001000200010001", "研发部", "高洋伟"),
                  ("XC0001000200010002", "研发部", "朱洋敏"),
                  ("XC0001000200010003", "研发部", "钟铭泽"),
                  ("XC0001000600020001", "研发部", "苏桂霞"),
                  ("XC0001000600020002", "研发部", "蔡婷"),
                  ("XC0001000700010002", "研发部", "苏磊刚"),
                  ("XC0001000700010004", "研发部", "陈超洋")]
    sp_areas = [("XC00010004", "人力资源中心", "李明"), ("XC00010011", "总裁办", "程静涛"),
                ("XC000100010009", "服务台", ""), ("XC000100020009", "服务台", ""),
                ("XC000100060009", "服务台", ""), ("XC000100070009", "服务台", "")]
    extra_cards = []
    for idx, (org, dept, custodian) in enumerate(net_owners):
        for k in range(4):
            name, spec, val = net_items[(idx + k) % len(net_items)][:3]
            d = rday(2022 + (idx + k) % 5, 4 + (idx + k) % 9)
            extra_cards.append((name, "NETWORK", spec, "台", val, dept, custodian,
                                "IDLE" if (idx + k) % 7 == 0 else "IN_USE", org, ds(d)))
    for idx, (org, dept, custodian) in enumerate(sp_areas):
        for k in range(6):
            name, spec, val = sp_items[(idx + k) % len(sp_items)][:3]
            d = rday(2022 + (idx + k) % 5, 4 + (idx + k) % 9)
            extra_cards.append((name, "SPECIAL", spec, "台", val, dept, custodian,
                                "IDLE" if not custodian or (idx + k) % 5 == 0 else "IN_USE", org, ds(d)))
    for name, cat, spec, unit, val, dept, custodian, status, org, day in extra_cards:
        nid += 1
        sql.append(f"INSERT INTO ast_asset_card (id,asset_no,name,category,spec,unit,original_value,dept_name,custodian,status,org_code,created_at,updated_at,deleted) VALUES "
                   f"({nid},{q(next_no('ZC', day))},{q(name)},{q(cat)},{q(spec)},{q(unit)},{val},{q(dept)},{q(custodian)},{q(status)},{q(org)},{q(day+' 09:00:00')},{q(day+' 09:00:00')},0);")
    exec_sql("polaris_asset", "\n".join(sql), "cards")
    print(f"[cards] {len(cards)}")
    return cards

def build_use(cards, emps):
    sql = []; nid = ID["use"]; rows = []
    for idx, emp in enumerate(emps):
        own = [c for c in cards if c["custodian"] == emp["name"] and c["name"] in ("高性能台式计算机","显示器")]
        for c in own:
            nid += 1; d = c["date"]
            rows.append(dict(id=nid, no=next_no("LY", d), card=c["no"], name=c["name"],
                             applicant=emp["name"], dept=emp["org_name"], date=d,
                             kind="领用", status="IN_USE", org=c["org"], aid=emp["account_id"], ret=""))
    printers = [c for c in cards if c["name"] == "打印机"]
    for i, pr in enumerate(printers[:40]):
        emp = emps[i % len(emps)]
        d = rday(random.randint(2022, 2025), random.randint(1, 12))
        returned = i % 3 == 0
        ret = ds(d + datetime.timedelta(days=random.randint(20, 120))) if returned else ""
        nid += 1
        rows.append(dict(id=nid, no=next_no("LY", ds(d)), card=pr["no"], name=pr["name"],
                         applicant=emp["name"], dept=emp["org_name"], date=ds(d),
                         kind="借用", status="RETURNED" if returned else "IN_USE", org=pr["org"],
                         aid=emp["account_id"], ret=ret))
    for r in rows:
        purpose = q("入职领用" if r["kind"] == "领用" else "临时借用")
        sql.append(f"INSERT INTO ast_use (id,no,card_no,asset_name,applicant_name,dept_name,use_date,kind,expect_return_date,purpose,remark,return_date,approval_instance_id,status,org_code,created_at,updated_at,deleted) VALUES "
                   f"({r['id']},{q(r['no'])},{q(r['card'])},{q(r['name'])},{q(r['applicant'])},{q(r['dept'])},{q(r['date'])},{q(r['kind'])},'',{purpose},'',{q(r['ret'])},'',{q(r['status'])},{q(r['org'])},{q(r['date']+' 09:00:00')},{q(r['date']+' 09:00:00')},0);")
    exec_sql("polaris_asset", "\n".join(sql), "use")
    print(f"[use] {len(rows)}")
    return rows

def build_transfer(cards, emps):
    sql = []; nid = ID["transfer"]
    printers = [c for c in cards if c["name"] == "打印机"]
    for i, pr in enumerate(printers):
        if i % 2: continue
        nid += 1; d = rday(random.randint(2022, 2026), random.randint(1, 11))
        from_cc = CC[i % len(CC)]; to_cc = CC[(i+3) % len(CC)]
        fe = emps[i % len(emps)]; te = emps[(i+17) % len(emps)]
        dstamp = ds(d)
        sql.append(f"INSERT INTO ast_transfer (id,no,card_no,from_dept,to_dept,custodian,status,org_code,created_at,updated_at,deleted,asset_name,from_custodian,transfer_date,from_cost_center,to_cost_center,org_name) VALUES "
                   f"({nid},{q(next_no('DB', dstamp))},{q(pr['no'])},{q(pr['dept'])},{q(to_cc[1])},{q(te['name'])},'CONFIRMED',{q(pr['org'])},{q(dstamp+' 09:00:00')},{q(dstamp+' 09:00:00')},0,{q(pr['name'])},{q(fe['name'])},{q(dstamp)},{q(from_cc[0])},{q(to_cc[0])},{q(pr['dept'])});")
    exec_sql("polaris_asset", "\n".join(sql), "transfer")
    print(f"[transfer] {nid - ID['transfer']}")

def build_check(cards, emps):
    sql = []; nid = ID["check"]; ni = ID["check"] + 5000000; check_map = {}
    for (y, m) in MONTHS:
        last = (datetime.date(y + (m==12), (m%12)+1, 1) - datetime.timedelta(days=1))
        for ccidx, (cc, ccn, org) in enumerate(CC):
            nid += 1
            plan = random.randint(8, 20)
            actual = plan - (1 if random.random() < 0.15 else 0)
            profit = max(actual-plan,0); loss = max(plan-actual,0)
            st = "DONE" if plan==actual else "RECHECK"
            checker = emps[nid % len(emps)]["name"]
            cno = next_no("PD", ds(last))
            check_map[(y, m, ccidx + 1)] = cno
            # 报废单号在 build_dispose 中生成，这里不预先占用，避免悬空引用
            dno = ""
            sql.append(f"INSERT INTO ast_check (id,no,check_name,check_date,status,org_code,created_at,updated_at,deleted,scope,checker,plan_count,actual_count,profit_count,loss_count,dispose_no,org_name) VALUES "
                       f"({nid},{q(cno)},{q(f'{y}年{m}月{ccn}盘点')},{q(ds(last))},{q(st)},{q(org)},{q(ds(last)+' 09:00:00')},{q(ds(last)+' 09:00:00')},0,{q(ccn)},{q(checker)},{plan},{actual},{profit},{loss},{q(dno)},{q(ccn)});")
            pool = [c for c in cards if c["org"] == org][:plan]
            for k, c in enumerate(pool):
                ni += 1
                res = "LOSS" if (loss and k==0) else ("PROFIT" if (profit and k==0) else "NORMAL")
                sql.append(f"INSERT INTO ast_check_item (id,check_id,card_no,result,dispose_no,org_code,created_at,updated_at,deleted) VALUES "
                           f"({ni},{nid},{q(c['no'])},{q(res)},{q(dno)},{q(org)},{q(ds(last)+' 09:00:00')},{q(ds(last)+' 09:00:00')},0);")
    exec_sql("polaris_asset", "\n".join(sql), "check")
    print(f"[check] {nid-ID['check']}")
    return check_map

def build_dep(cards):
    sql = []; nid = ID["dep"]
    for (y, m) in MONTHS:
        for cc, ccn, org in CC:
            pool = [c for c in cards if c["org"] == org and float(c["val"])>0][:3]
            for c in pool:
                nid += 1
                monthly = round(float(c["val"])*0.95/60, 2)
                sql.append(f"INSERT INTO ast_depreciation (id,card_no,period,amount,voucher_no,org_code,created_at,updated_at,deleted,asset_name,spec,original_value,residual_rate,dep_months,cost_center,subject) VALUES "
                           f"({nid},{q(c['no'])},{q(f'{y}-{m:02d}')},{monthly},{q(next_no('PZ', f'{y}-{m:02d}-01'))},{q(org)},NOW(),NOW(),0,{q(c['name'])},{q(c['spec'])},{c['val']},5.00,60,{q(cc)},'固定资产');")
    exec_sql("polaris_asset", "\n".join(sql), "dep")
    print(f"[dep] {nid-ID['dep']}")

def build_dispose(cards, check_map, emps):
    # 报废单必须挂独立 DISPOSED 卡片，不能拿在职员工的在用电脑/显示器充数；
    # 每位员工在 build_cards 已有一台电脑 + 一台显示器，报废不会让人丢了办公终端。
    sql = []; nid = ID["dispose"]; cid = ID["dispose_card"]
    items = [("高性能台式计算机", "i7-7700/16G/512G", "7800.00", "IT设备"),
             ("显示器", "24寸 1080P", "1580.00", "IT设备"),
             ("打印机", "A4 黑白激光", "3200.00", "办公设备")]
    for (y, m) in MONTHS:
        for k in range(2):
            nid += 1; cid += 1
            idx = nid + k
            emp = emps[idx % len(emps)]
            cc, ccn, org = emp_cc(emp, idx)
            name, spec, val, category = (items[2] if idx % 20 == 0 else items[(idx // 2) % 2])
            d = rday(y, m)
            card_no = next_no("ZC", ds(d))
            voucher = next_no("PZ", f"{y}-{m:02d}-01")
            accum = round(float(val) * 0.6, 2); net = round(float(val) - accum, 2)
            sql.append(f"INSERT INTO ast_asset_card (id,asset_no,name,category,spec,unit,original_value,dept_name,custodian,status,org_code,source_no,accept_no,contract_no,voucher_no,created_at,updated_at,deleted) VALUES "
                       f"({cid},{q(card_no)},{q(name)},{q(category)},{q(spec)},'台',{val},{q(ccn)},{q(emp['name'])},'DISPOSED',{q(org)},'','','',{q(voucher)},{q(ds(d)+' 09:00:00')},NOW(),0);")
            sql.append(f"INSERT INTO ast_dispose (id,no,card_no,source_check_no,method,amount,write_off_amount,released_budget,voucher_no,status,org_code,created_at,updated_at,deleted,asset_name,spec,original_value,accum_dep,reason,apply_date,cost_center) VALUES "
                       f"({nid},{q(next_no('BF', ds(d)))},{q(card_no)},{q(check_map.get((y,m,(idx % len(CC))+1),''))},'报废',{net},{net},{val},{q(voucher)},'DISPOSED',{q(org)},{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0,{q(name)},{q(spec)},{val},{accum},{q('达到使用年限')},{q(ds(d))},{q(cc[0])});")
    exec_sql("polaris_asset", "\n".join(sql), "dispose")
    print(f"[dispose] {nid-ID['dispose']} cards, {cid-ID['dispose_card']} disposed cards")

def build_consumable():
    # 180 条真实物品目录（18 品类 × 10 品牌型号），禁止回退成「A4纸（标准装）」模板名。
    # 领用/补充记录由 rebuild_consumables.py 统一生成，保持 2022至今高频领用 + 每人鼠标键盘限次。
    from consumable_items import ITEMS as items
    stock_by_kind = {"鼠标": 60, "键盘": 50, "U盘": 80, "移动硬盘": 25,
                     "网线": 150, "HDMI线": 120, "数据线": 200, "插排": 80, "电池": 300,
                     "硒鼓": 45, "粉盒": 45, "墨盒": 60, "墨水": 90,
                     "复印纸": 600, "笔记本": 400, "中性笔": 500, "文件夹": 260, "便利贴": 300}
    sql = []; nid = ID["consumable"]
    for name, cat, spec, unit, kind in items:
        stock = stock_by_kind.get(kind, 100)
        th = max(5, stock // 12)
        nid += 1
        sql.append(f"INSERT INTO ast_consumable (id,name,category,spec,unit,stock,threshold,org_code,created_at,updated_at,deleted) VALUES "
                   f"({nid},{q(name)},{q(cat)},{q(spec)},{q(unit)},{stock},{th},{q(CC[0][2])},NOW(),NOW(),0);")
    exec_sql("polaris_asset", "\n".join(sql), "consumable")
    # 主流程在 asset 阶段结束后调用 rebuild_consumables.py 生成领用/补充记录
    print(f"[consumable] {nid-ID['consumable']}")

def build_asset_inbounds():
    """资产入库单：按采购验收单 1:1 生成，supplier_name 取合同往来单位（与合同/财务同口径）。"""
    rows = query_rows("polaris_contract", """
SELECT a.no,a.contract_no,i.material_name,i.spec,i.unit,i.qty,i.amount,a.date,h.org_code,p.name
FROM polaris_contract.contract_acceptance a
JOIN polaris_contract.contract_header h ON h.no=a.contract_no AND h.type='PURCHASE'
LEFT JOIN polaris_contract.contract_item i ON i.contract_no=h.no AND i.line_no=1
LEFT JOIN polaris_contract.contract_partner p ON p.code=h.partner_code
WHERE a.deleted=0 AND h.no LIKE 'HT-%' AND h.deleted=0 ORDER BY a.id;
""")
    sql = []; nid = ID["reconout"] if "reconout" in ID else 7270000000000000
    for no, contract_no, material, spec, unit, qty, amount, date, org, partner in rows:
        nid += 1
        sql.append(f"INSERT INTO polaris_asset.ast_inbound (id,no,accept_no,contract_no,item_name,spec,unit,qty,amount,supplier_name,status,org_code,created_at,updated_at,deleted) VALUES "
                   f"({nid},{q(next_no('ZC-RK',date))},{q(no)},{q(contract_no)},"
                   f"{q(material or '办公设备')},{q(spec or '标准')},{q(unit or '台')},"
                   f"{int(float(qty)) if qty else 1},{amount or 0},{q(partner or '')},"
                   f"'INBOUNDED',{q(org)},{q(date+' 09:00:00')},{q(date+' 09:00:00')},0);")
    exec_sql("polaris_asset", "\n".join(sql), "asset_inbounds")
    print(f"[asset_inbound] {len(rows)}")

def build_reconcile():
    sql = []; nid = ID["reconcile"]
    for (y, m) in MONTHS:
        gross = round(random.uniform(800000, 1500000), 2)
        fin = round(gross + random.uniform(-3000, 3000), 2)
        sql.append(f"INSERT INTO ast_reconcile (id,period,ledger_total,ledger_gross,finance_gross,finance_write_off,clearing_net,diff_amount,status,remark,org_code,created_at,updated_at,deleted) VALUES "
                   f"({nid},{q(f'{y}-{m:02d}')},{gross},{gross},{fin},0,0,{round(fin-gross,2)},'DONE','服务端按总额对账','XC0001',NOW(),NOW(),0);")
        nid += 1
    exec_sql("polaris_asset", "\n".join(sql), "reconcile")
    print(f"[reconcile] {nid-ID['reconcile']}")

# ================= 合同 / 财务 =================
def clean_contract_finance():
    ct = ["contract_header","contract_item","contract_purchase_plan","contract_purchase_plan_item",
          "contract_payment_term","contract_acceptance","contract_payment_plan","contract_project"]
    ft = ["fin_ar_ap","fin_voucher","fin_payment"]
    sql = "SET FOREIGN_KEY_CHECKS=0;\n"
    sql += "".join(f"DELETE FROM polaris_contract.{t};\n" for t in ct)
    sql += "".join(f"DELETE FROM polaris_finance.{t};\n" for t in ft)
    sql += "SET FOREIGN_KEY_CHECKS=1;"
    path = "/tmp/_seed_clean_cf.sql"
    with open(path, "w", encoding="utf-8") as f: f.write(sql)
    with open(path, "rb") as fh:
        p = subprocess.run(MYSQL_CMD, stdin=fh, capture_output=True, text=True)
    if p.returncode != 0: print("[SQL ERR clean_cf]", p.stderr[:300], file=sys.stderr)
    print("[clean contract/finance] done")

def build_consumable_records():
    """低值易耗品领用/补充记录：180 物品 + 2022至今高频领用 + 库存补充。"""
    script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "rebuild_consumables.py")
    out = "/tmp/_seed_consumables.sql"
    subprocess.run([sys.executable, script, out], check=True)
    with open(out, "rb") as fh:
        p = subprocess.run(MYSQL_CMD, stdin=fh, capture_output=True, text=True)
    if p.returncode != 0:
        print("[SQL ERR consumables]", p.stderr[:400], file=sys.stderr)
    print("[consumable records] done")


def build_asset_vouchers():
    """资产折旧/清理凭证入财务：必须在 clean_contract_finance 之后调用，避免被清空。"""
    script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "fix_asset_vouchers.py")
    out = "/tmp/_seed_asset_vouchers.sql"
    subprocess.run([sys.executable, script, out], check=True)
    with open(out, "rb") as fh:
        p = subprocess.run(MYSQL_CMD, stdin=fh, capture_output=True, text=True)
    if p.returncode != 0:
        print("[SQL ERR asset_vouchers]", p.stderr[:400], file=sys.stderr)
    print("[asset vouchers] done")


def build_expenses():
    """报销单扩量到 6000 张：独立脚本重建，含真实凭证与审批实例/任务/动作。

    放在 all 阶段最后调用，避免 clean_contract_finance 清理凭证后留下悬空引用。
    """
    import pathlib
    seed_dir = pathlib.Path(__file__).resolve().parent
    out = seed_dir / "expenses_rebuild.sql"
    subprocess.run(["python3", str(seed_dir / "rebuild_expenses.py"), str(out)], check=True)
    sql = out.read_text(encoding="utf-8")
    p = subprocess.run(MYSQL_CMD, input=sql, capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError(p.stderr[:800])
    print("[expenses] 6000 with approvals and vouchers")


def build_spare_batch():
    """新项目 + 备用专用设备采购全链路：与 seed_spare_equipment_batch.py 共用同一份源。"""
    seed_dir = os.path.dirname(os.path.abspath(__file__))
    script = os.path.join(seed_dir, "seed_spare_equipment_batch.py")
    p = subprocess.run([sys.executable, script], capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError((p.stderr or p.stdout)[-800:])
    print("[spare batch] new project + IDLE special equipment, full approval chain")


def growth_factor(y, m):
    """环比上月 + 同比去年的增长系数（累计），体现逐年逐月上升。"""
    idx = (y - START_Y) * 12 + (m - 1)  # 0..58
    # 每月 +1.2%，每年额外 +18%
    return (1.012 ** idx) * (1.18 ** (y - START_Y))

# 物料编码必须用 polaris_contract.contract_material 库内真实编码，禁止 100~999 三位假码。
# 与 deploy/seed/fix_material_codes.py 的 MATERIAL_MAP 保持一致。
MATERIAL_CODES = {
    "服务器":     ("060601000001", "1U双路机架服务器", "2×Xeon Silver/64G/1T SSD", "台"),
    "交换机":     ("060201000001", "千兆交换机", "24口 非网管", "台"),
    "办公电脑":   ("060101000001", "商用台式计算机", "i5/16G/512G SSD", "台"),
    "存储阵列":   ("060301000001", "磁盘阵列", "4盘位 RAID5", "台"),
    "笔记本电脑": ("060102000001", "商务笔记本电脑", "14英寸 i5/16G/512G", "台"),
    "打印机":     ("060901000001", "黑白激光打印机", "A4 40ppm 双面", "台"),
}


def build_projects(emps):
    """每年若干项目：YEARxxxx项目，引用当年。"""
    sql = []; nid = ID["project"]
    fin = finance_people(emps)
    for y in range(START_Y, END_Y + 1):
        for k in range(3):
            nid += 1
            cc = CC[(nid + k) % len(CC)]
            owner = fin[nid % len(fin)]["name"] if fin else "曾洋伟"
            budget = round(500000 * growth_factor(y, 1) * (1 + k * 0.3), 2)
            d = datetime.date(y, 1, 10)
            sql.append(f"INSERT INTO polaris_contract.contract_project (id,code,name,type,org_code,team_code,cost_center_code,owner,budget_amount,start_date,end_date,status,remark,created_at,updated_at,deleted) VALUES "
                       f"({nid},{q(f'XM-{y}-{k+1:06d}')},{q(PROJECT_NAMES[f'XM-{y}-{k+1:06d}'])},'INTERNAL',{q(cc[2])},{q('')},{q(cc[0])},{q(owner)},{budget},{q(ds(d))},{q(f'{y}-12-31')},'EFFECTIVE',{q('')},{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
    exec_sql("polaris_contract", "\n".join(sql), "projects")
    print(f"[projects] {nid-ID['project']}")
    return nid - ID["project"]

def build_contracts(emps):
    """销售合同挂销售中心，采购合同挂财务中心。销售总额>采购。每月量按增长曲线。"""
    sales = sales_people(emps); fin = finance_people(emps)
    if not sales: sales = [dict(name="陈思远", account_id=2700000000000041001, org_name="销售中心")]
    if not fin: fin = [dict(name="曾洋伟", account_id=2500000000000000031, org_name="财务中心")]
    c_sql = []; it_sql = []; ac_sql = []; pp_sql = []  # header/item/accept/payplan
    arap_sql = []; vou_sql = []
    plan_sql = []; plan_item_sql = []  # 采购计划主表/明细（与采购合同 1:1）
    nid_c = ID["contract"]; nid_i = ID["item"]; nid_a = ID["accept"]
    nid_p = ID["payplan"]; nid_ar = ID["arap"]; nid_v = ID["voucher"]
    nid_plan = 7390000000000000; nid_plan_item = 7391000000000000
    materials = [("服务器","台",28000.00),("交换机","台",6500.00),("办公电脑","台",7800.00),("笔记本电脑","台",9200.00),("打印机","台",3200.00),("存储阵列","套",56000.00)]
    name_seen = {}
    total_sales = 0.0; total_purchase = 0.0
    for (y, m) in MONTHS:
        gf = growth_factor(y, m)
        n_sales = max(10, int(round(12 * gf)))   # 销售 10-15 起步，逐月增
        n_purchase = max(5, int(round(6 * gf)))  # 采购 5-10 起步
        for typ, n, people in [("SALES", n_sales, sales), ("PURCHASE", n_purchase, fin)]:
            for k in range(n):
                nid_c += 1
                owner = people[(nid_c + k) % len(people)]
                cc = CC[nid_c % len(CC)]
                d = rday(y, m)
                mat = materials[nid_c % len(materials)]
                label = "销售" if typ == "SALES" else "采购"
                pool = CUSTOMERS if typ == "SALES" else SUPPLIERS
                partner_code, partner_short, partner = pool[nid_c % len(pool)]
                # 单价：销售偏高、采购偏低，保证销售总额>采购
                unit = mat[2]
                qty = random.randint(2, 8)
                amount = round(unit * qty * (gf if typ=="SALES" else gf*0.6), 2)
                if typ == "SALES": total_sales += amount
                else: total_purchase += amount
                no = next_no('HT-XS' if typ == "SALES" else 'HT-CG', y, 'yyyy')
                plan_no = next_no('CGJH', y, 'yyyy')
                status = "COMPLETED"
                cname = f"{y}年{m}月{mat[0]}{label}合同（{partner_short}）"
                name_seen[cname] = name_seen.get(cname, 0) + 1
                if name_seen[cname] > 1:
                    cname = cname[:-1] + f"·第{name_seen[cname]}批）"
                c_sql.append(f"INSERT INTO polaris_contract.contract_header (id,no,type,name,partner_code,project_no,dept,owner,signed_date,effective_date,end_date,status,payment_terms,subject,note,budget_subject,contract_source,plan_no,org_code,file_ids,created_at,updated_at,deleted) VALUES "
                             f"({nid_c},{q(no)},{q(typ)},{q(cname)},{q(partner_code)},{q(f'XM-{y}-{(nid_c%3)+1:06d}')},{q(owner.get('org_name','销售中心'))},{q(owner['name'])},{q(ds(d))},{q(ds(d))},{q(f'{y+1}-12-31')},{q(status)},'PREPAY 30 / GOODS 40 / ACCEPT 20 / WARRANTY 10',{q(f'{mat[0]}{label}业务')},'',{q('职工福利预算')},'DIRECT',{q(plan_no)},{q(cc[2])},'',{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
                # 采购计划：合同与计划 1:1，计划明细复用合同明细口径
                if typ == "PURCHASE":
                    nid_plan += 1
                    # 计划名跟合同同口径：合同「YYYY年M月物资采购合同（供应商）」→「YYYY年M月物资采购计划」
                    ptitle = __import__('re').sub(r'采购合同\s*$', '采购计划', __import__('re').sub(r'（[^）]*）\s*$', '', cname))
                    need_date = ds(d + datetime.timedelta(days=30))
                    plan_sql.append(f"INSERT INTO polaris_contract.contract_purchase_plan (id,no,title,dept,applicant,plan_date,need_date,budget_subject,status,contract_no,org_code,file_ids,created_at,updated_at,deleted) VALUES "
                                    f"({nid_plan},{q(plan_no)},{q(ptitle)},{q(owner.get('org_name','采购中心'))},{q(owner['name'])},{q(ds(d))},{q(need_date)},{q('办公设备采购预算')},'CONVERTED',{q(no)},{q(cc[2])},'',{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
                # 明细 2 行：物料编码/名称/规格/单位一律取 contract_material 库内条目
                last_material_code = ''
                for ki in range(2):
                    nid_i += 1
                    mat = materials[(nid_i) % len(materials)]
                    mcode, mname, mspec, munit = MATERIAL_CODES[mat[0]]
                    last_material_code = mcode
                    line_amt = round(amount/2, 2)
                    it_sql.append(f"INSERT INTO polaris_contract.contract_item (id,contract_no,line_no,material_code,material_name,spec,unit,qty,price,amount,signed_qty,delivered_qty,remark,org_code,created_at,updated_at,deleted) VALUES "
                                  f"({nid_i},{q(no)},{ki+1},{q(mcode)},{q(mname)},{q(mspec)},{q(munit)},{qty},{round(line_amt/qty,2)},{line_amt},{qty},{qty},'',{q(cc[2])},{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
                    if typ == "PURCHASE":
                        nid_plan_item += 1
                        plan_item_sql.append(f"INSERT INTO polaris_contract.contract_purchase_plan_item (id,plan_no,material_code,material_name,spec,unit,qty,price,amount,org_code,created_at,updated_at,deleted) VALUES "
                                             f"({nid_plan_item},{q(plan_no)},{q(mcode)},{q(mname)},{q(mspec)},{q(munit)},{qty},{round(line_amt/qty,2)},{line_amt},{q(cc[2])},{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
                # 验收单
                nid_a += 1
                ac_date = d + datetime.timedelta(days=30)
                ac_no = next_no('JD', ds(ac_date))
                ac_voucher = next_no('PZ', ds(ac_date))
                ac_sql.append(f"INSERT INTO polaris_contract.contract_acceptance (id,no,contract_no,item_id,material_code,qty,date,result,status,voucher_no,org_code,file_ids,created_at,updated_at,deleted) VALUES "
                              f"({nid_a},{q(ac_no)},{q(no)},'1',{q(last_material_code)},{qty},{q(ds(ac_date))},'合格','POSTED',{q(ac_voucher)},{q(cc[2])},'',{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
                # 付款/收款计划 4 节点
                stages = [("PREPAY",0.3),("GOODS",0.4),("ACCEPT",0.2),("WARRANTY",0.1)]
                for stage, ratio in stages:
                    nid_p += 1
                    pay_no = next_no('FK', y, 'yyyy')
                    pay_voucher = next_no('PZ', ds(ac_date))
                    pp_sql.append(f"INSERT INTO polaris_contract.contract_payment_plan (id,no,contract_no,direction,stage,due_date,amount,settled_amount,summary,voucher_no,status,org_code,file_ids,created_at,updated_at,deleted,term_id,item_ids) VALUES "
                                  f"({nid_p},{q(pay_no)},{q(no)},{q('SALES' if typ=='SALES' else 'PURCHASE')},{q(stage)},{q(ds(ac_date))},{round(amount*ratio,2)},{round(amount*ratio,2)},{q(f'{stage}节点')},{q(pay_voucher)},'SETTLED',{q(cc[2])},'',{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0,0,'');")
                    # 应收应付
                    nid_ar += 1
                    arap_no = next_no('YS', ds(d))
                    arap_voucher = next_no('PZ', ds(d))
                    arap_sql.append(f"INSERT INTO polaris_finance.fin_ar_ap (id,no,party,type,amount,contract_no,payment_plan_no,voucher_no,status,date,subject,summary,payment_stage,due_date,creator,dept,written_off_amount,org_code,created_at,updated_at,deleted) VALUES "
                                    f"({nid_ar},{q(arap_no)},{q(partner)},{q('AR' if typ=='SALES' else 'AP')},{round(amount*ratio,2)},{q(no)},{q(pay_no)},{q(pay_voucher)},'SETTLED',{q(ds(d))},{q('6001' if typ=='SALES' else '1403')},{q(f'{y}年{m}月{stage}节点')},{q(stage)},{q(ds(d+datetime.timedelta(days=30)))},{q(owner['name'])},{q(owner.get('org_name',''))},0,{q(cc[2])},{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
                    # 凭证
                    nid_v += 1
                    vou_sql.append(f"INSERT INTO polaris_finance.fin_voucher (id,no,voucher_type,source_type,source_no,summary,subject,amount,status,date,creator,reviewer,poster,dept,contract_no,file_ids,org_code,created_at,updated_at,deleted) VALUES "
                                   f"({nid_v},{q(arap_voucher)},{q('SK' if typ=='SALES' else 'FK')},{q('AR' if typ=='SALES' else 'AP')},{q(pay_no)},{q(f'{no} {stage}节点过账')},{q('1403' if typ=='PURCHASE' else '6001')},{round(amount*ratio,2)},'POSTED',{q(ds(d))},{q(owner['name'])},{q(fin[0]['name'])},{q(fin[0]['name'])},{q(owner.get('org_name',''))},{q(no)},'',{q(cc[2])},{q(ds(d)+' 09:00:00')},{q(ds(d)+' 09:00:00')},0);")
    exec_sql("polaris_contract", "\n".join(c_sql)+"\n"+"\n".join(it_sql)+"\n"+"\n".join(ac_sql)+"\n"+"\n".join(pp_sql)+"\n"+"\n".join(plan_sql)+"\n"+"\n".join(plan_item_sql), "contracts")
    exec_sql("polaris_finance", "\n".join(arap_sql)+"\n"+"\n".join(vou_sql), "finance")
    print(f"[contracts] {nid_c-ID['contract']} sales={round(total_sales)} purchase={round(total_purchase)}")
    print(f"[arap] {nid_ar-ID['arap']}, [voucher] {nid_v-ID['voucher']}")

def build_budget(emps):
    fin = finance_people(emps)
    sql = []; nid = ID["budget"]
    for y in range(START_Y, END_Y + 1):
        for cc, ccn, org in CC:
            nid += 1
            amt = round(300000 * growth_factor(y, 1), 2)
            sql.append(f"INSERT INTO polaris_finance.fin_budget (id,dept,year,amount,history,contract_committed,contract_paid,contract_in_flight,org_code,created_at,updated_at,deleted) VALUES "
                       f"({nid},{q(ccn)},{y},{amt},0,0,0,0,{q(org)},NOW(),NOW(),0);")
    exec_sql("polaris_finance", "\n".join(sql), "budget")
    print(f"[budget] {nid-ID['budget']}")

# ================= 审批单（真实 API） =================
def query_rows(db, sql):
    """执行 SELECT 返回 TSV 行"""
    p = subprocess.run(MYSQL_CMD, input=("USE "+db+";\n"+sql),
                       capture_output=True, text=True)
    if p.returncode != 0:
        print("[QUERY ERR]", p.stderr[:200], file=sys.stderr); return []
    lines = p.stdout.strip().split("\n")
    return [ln.split("\t") for ln in lines[1:]] if len(lines) > 1 else []

def build_approval():
    """为有审批的业务单据生成真实审批单（发起即通过），并回填 instanceId。"""
    fin = finance_people(emps_global)
    approver = fin[0] if fin else dict(name="曾洋伟", account_id=2500000000000000031)
    aid, aname = approver["account_id"], approver["name"]
    total = 0; t0 = time.time()

    # --- 资产领用（asset.use.approve）---
    uses = query_rows("polaris_asset", "SELECT id,no,applicant_name,dept_name,asset_name,org_code,applicant_name,approval_instance_id FROM ast_use WHERE deleted=0 AND (approval_instance_id IS NULL OR approval_instance_id='');")
    # 注意 ast_use 没有 applicant_id，用申请人姓名反查账号
    name2acct = {e["name"]: e["account_id"] for e in emps_global}
    upd = []
    for r in uses[:2000]:  # 控制量，领用单取前2000
        uid, no, applicant, dept, asset, org = r[0], r[1], r[2], r[3], r[4], r[5]
        account = name2acct.get(applicant, aid)
        iid = start_approve("asset.use.approve", uid, no, f"资产领用审批 · {asset}",
                            account, applicant,
                            dict(no=no, dept=dept, assetName=asset, applicant=applicant),
                            aid, aname)
        if iid:
            upd.append(f"UPDATE polaris_asset.ast_use SET approval_instance_id={iid} WHERE id={uid};")
            total += 1
    if upd:
        exec_sql("polaris_asset", "\n".join(upd), "appr_use_upd")

    # --- 资产报废（asset.dispose.approve）---
    disp = query_rows("polaris_asset", "SELECT id,no,asset_name,original_value,accum_dep,reason,apply_date,org_code FROM ast_dispose WHERE deleted=0;")
    disp_upd = []
    for r in disp[:300]:
        did, no, asset, oval, accum, reason, adate, org = r[0],r[1],r[2],r[3],r[4],r[5],r[6],r[7]
        iid = start_approve("asset.dispose.approve", did, no, f"资产报废审批 · {asset}",
                            aid, aname,
                            dict(no=no, assetName=asset, originalValue=oval, accumDep=accum, reason=reason),
                            aid, aname)
        if iid:
            disp_upd.append(f"UPDATE polaris_asset.ast_dispose SET approval_instance_id={iid} WHERE id={did};")
            total += 1
    # ast_dispose 是否有 approval_instance_id 列
    if disp_upd:
        cols = query_rows("polaris_asset", "SHOW COLUMNS FROM ast_dispose LIKE 'approval_instance_id';")
        if cols: exec_sql("polaris_asset", "\n".join(disp_upd), "appr_disp_upd")

    # --- 合同审批（contract.sales / contract.purchase）---
    for typ, bt in [("SALES","contract.sales"),("PURCHASE","contract.purchase")]:
        heads = query_rows("polaris_contract", f"SELECT id,no,name,owner,dept,org_code FROM contract_header WHERE deleted=0 AND type='{typ}';")
        # 不截断：销售合同 1519 份，此前 [:1500] 导致末尾 19 份未发起审批
        for r in heads:
            cid, no, name, owner, dept, org = r[0],r[1],r[2],r[3],r[4],r[5]
            account = name2acct.get(owner, aid)
            iid = start_approve(bt, cid, no, f"{'销售' if typ=='SALES' else '采购'}合同审批 · {name}",
                                account, owner, dict(no=no, name=name, dept=dept, owner=owner),
                                aid, aname)
            if iid: total += 1

    # --- 采购计划审批（contract.plan）---
    plan_rows = query_rows("polaris_contract", "SELECT id,no,title,dept,applicant,contract_no FROM contract_purchase_plan WHERE deleted=0;")
    plan_iids = []
    for r in plan_rows:
        pid, pno, ptitle, pdept, papplicant, pcontract = r[0],r[1],r[2],r[3],r[4],r[5]
        paccount = name2acct.get(papplicant, aid)
        piid = start_approve("contract.plan", pid, pno, f"采购计划 · {pno}",
                             paccount, papplicant,
                             dict(no=pno, title=ptitle, contractNo=pcontract, dept=pdept),
                             aid, aname)
        if piid:
            total += 1
            plan_iids.append(str(piid))
    if plan_iids:
        exec_sql("settings", "UPDATE appr_task SET delegate_owner_id=2119703016825098241, "
                 "delegate_owner_name='王浩然' WHERE instance_id IN (" +
                 ",".join(plan_iids) + ") AND deleted=0;", "plan_appr_delegate")

    # --- 付款/收款计划审批（contract.payment / contract.receipt）---
    plans = query_rows("polaris_contract", "SELECT id,no,direction,stage,amount,contract_no,org_code FROM contract_payment_plan WHERE deleted=0;")
    for r in plans[:4000]:
        pid, no, direction, stage, amount, contract, org = r[0],r[1],r[2],r[3],r[4],r[5],r[6]
        bt = "contract.receipt" if direction=="SALES" else "contract.payment"
        iid = start_approve(bt, pid, no, f"{'收款' if direction=='SALES' else '付款'}计划审批 · {no}",
                            aid, aname, dict(no=no, stage=stage, amount=amount, contractNo=contract),
                            aid, aname)
        if iid: total += 1

    # --- 应收应付审批（finance.ar_ap）---
    araps = query_rows("polaris_finance", "SELECT id,no,type,party,amount,summary,org_code FROM fin_ar_ap WHERE deleted=0;")
    for r in araps[:3000]:
        arid, no, typ, party, amount, summary, org = r[0],r[1],r[2],r[3],r[4],r[5],r[6]
        iid = start_approve("finance.ar_ap", arid, no, f"{'应收' if typ=='AR' else '应付'}审批 · {party}",
                            aid, aname, dict(no=no, type=typ, party=party, amount=amount),
                            aid, aname)
        if iid: total += 1

    print(f"[approval] {total} instances in {time.time()-t0:.1f}s")

emps_global = []

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--phase", default="asset", choices=["asset", "contract", "approval", "all"])
    args = ap.parse_args()
    global emps_global
    emps_global = load_emps()
    print(f"=== phase={args.phase}, emps={len(emps_global)}, months={len(MONTHS)} ===")
    if args.phase in ("asset", "all"):
        clean_asset()
        cards = build_cards(emps_global)
        build_use(cards, emps_global)
        build_transfer(cards, emps_global)
        check_map = build_check(cards, emps_global)
        build_dep(cards)
        build_dispose(cards, check_map, emps_global)
        build_consumable()
        build_consumable_records()
        build_reconcile()
    if args.phase in ("contract", "all"):
        clean_contract_finance()
        build_projects(emps_global)
        build_contracts(emps_global)
        build_budget(emps_global)
        build_asset_inbounds()
    if args.phase == "all":
        build_asset_vouchers()
    if args.phase in ("approval", "all"):
        build_approval()
    if args.phase == "all":
        build_expenses()
        build_spare_batch()

if __name__ == "__main__":
    main()
