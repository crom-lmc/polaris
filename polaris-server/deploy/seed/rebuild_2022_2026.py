#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
全链条造数：2022-01 ~ 2026-11 资产/合同/财务 + 真实审批单。
在 106 服务器执行（能连本机 MySQL + settings:9007 内部审批 API）。
用法：
  python3 rebuild_2022_2026.py --phase asset      # 只造资产
  python3 rebuild_2022_2026.py --phase contract   # 只造合同+财务
  python3 rebuild_2022_2026.py --phase approval   # 只造审批单（业务单据已存在）
  python3 rebuild_2022_2026.py --phase all        # 清空+全量
  python3 rebuild_2022_2026.py --phase clean      # 只清空业务数据
"""
import os
import sys
import csv
import json
import time
import random
import argparse
import datetime
import subprocess
from decimal import Decimal

# ---------------- 配置 ----------------
# SQL 通过 docker exec 进入 MySQL 容器执行（宿主机无 mysql 客户端）
# 用 subprocess 列表传参，避免 shell 展开 $MYSQL_ROOT_PASSWORD（容器内变量）
MYSQL_CMD = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
             'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']
DB_ASSET = "polaris_asset"
DB_CONTRACT = "polaris_contract"
DB_FINANCE = "polaris_finance"
EMP_FILE = "/opt/polaris/seed-rebuild/emp_list.tsv"
APPROVAL_URL = "http://127.0.0.1:9007/internal/approval"
INTERNAL_TOKEN = "0ad8e9687f6df080a12175b439127af126c40843873af235"
START_DATE = datetime.date(2022, 1, 1)
END_DATE = datetime.date(2026, 11, 30)
SEED = 20261205
random.seed(SEED)

# ID 段（固定前缀，远小于雪花上限）
ID_CARD = 7100000000000000
ID_USE = 7110000000000000
ID_TRANSFER = 7120000000000000
ID_CHECK = 7130000000000000
ID_DEP = 7140000000000000
ID_DISPOSE = 7150000000000000
ID_CONSUMABLE = 7160000000000000
ID_CONSUMABLE_OUT = 7170000000000000
ID_PROJECT = 7200000000000000
ID_PLAN = 7210000000000000
ID_CONTRACT = 7220000000000000
ID_ARAP = 7300000000000000
ID_VOUCHER = 7310000000000000

# 成本中心（12 个 PROJECT）
COST_CENTERS = [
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

def months():
    out = []
    y, m = START_DATE.year, START_DATE.month
    while (y, m) <= (END_DATE.year, END_DATE.month):
        out.append((y, m))
        m += 1
        if m == 13:
            y, m = y + 1, 1
    return out

MONTHS = months()

# ---------------- 工具 ----------------
def q(s):
    """SQL 字符串转义"""
    if s is None:
        return "''"
    return "'" + str(s).replace("\\", "\\\\").replace("'", "\\'") + "'"

def sql_exec(db, sql, batch=None):
    """执行 SQL（写入临时文件后经 docker exec 管道进容器）"""
    path = batch or "/tmp/_seed_sql.sql"
    with open(path, "w", encoding="utf-8") as f:
        f.write("USE " + db + ";\n" + sql)
    with open(path, "rb") as fh:
        p = subprocess.run(MYSQL_CMD, stdin=fh, capture_output=True, text=True)
    if p.returncode != 0:
        print(f"[SQL ERR] {p.stderr[:500]}", file=sys.stderr)
    return p

def load_employees():
    """读取员工清单"""
    emps = []
    with open(EMP_FILE, encoding="utf-8") as f:
        r = csv.DictReader(f, delimiter="\t")
        for row in r:
            emps.append({
                "id": row["id"],
                "name": row["name"],
                "org_code": row["org_code"],
                "org_name": row["org_name"],
                "cost_center": row.get("cost_center", ""),
                "account_id": row["account_id"],
                "username": row["account_username"],
            })
    return emps

def emp_cc(emp, idx=0):
    """按员工 org_code 匹配成本中心，匹配不到按顺序轮转"""
    for code, name, org in COST_CENTERS:
        if emp["org_code"].startswith(org):
            return code, name, org
    c = COST_CENTERS[idx % len(COST_CENTERS)]
    return c[0], c[1], c[2]

def dstr(d):
    return d.strftime("%Y-%m-%d")

def mon_str(y, m):
    return f"{y}-{m:02d}"

def rand_day(y, m):
    last = (datetime.date(y + (m == 12), (m % 12) + 1, 1) - datetime.timedelta(days=1)).day
    return datetime.date(y, m, random.randint(1, last))

# ---------------- 审批 API ----------------
import urllib.request

def api_post(path, body):
    data = json.dumps(body, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(APPROVAL_URL + path, data=data, method="POST",
                                 headers={"Content-Type": "application/json",
                                          "X-Internal-Token": INTERNAL_TOKEN})
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except Exception as e:
        print(f"[API ERR] {path}: {e}", file=sys.stderr)
        return None

def api_get(path):
    req = urllib.request.Request(APPROVAL_URL + path,
                                 headers={"X-Internal-Token": INTERNAL_TOKEN})
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except Exception as e:
        print(f"[API ERR GET] {path}: {e}", file=sys.stderr)
        return None

def approval_start(biz_type, biz_id, biz_no, title, applicant_id, applicant_name,
                   form_data, callback_url="", subject_id=None, biz_id_kind="DOC"):
    """发起真实审批单，返回 instance id"""
    body = {
        "bizType": biz_type, "bizId": str(biz_id), "bizIdKind": biz_id_kind,
        "bizNo": biz_no, "title": title, "applicantId": int(applicant_id),
        "applicantName": applicant_name, "callbackUrl": callback_url,
        "formData": form_data,
    }
    if subject_id is not None:
        body["subjectId"] = str(subject_id)
    resp = api_post("/start", body)
    if resp and resp.get("code") == 0 and resp.get("data"):
        return resp["data"].get("id"), resp["data"]
    return None, resp

def approval_approve_all(instance_id, operator_id, operator_name, opinion="同意"):
    """通过某审批单的全部当前待办任务（可能多级，逐级通过）"""
    inst = api_get(f"/instances/{instance_id}?viewerId={operator_id}")
    if not inst or inst.get("code") != 0 or not inst.get("data"):
        return False
    data = inst["data"]
    # 找到当前待办任务（status=0 的 APPROVE task）
    for t in data.get("tasks", []):
        if t.get("status") == 0 and t.get("taskKind", "APPROVE") == "APPROVE":
            approver_id = t.get("approverId")
            approver_name = t.get("approverName") or operator_name
            r = api_post(f"/tasks/{t['id']}/approve", {
                "operatorId": int(approver_id) if approver_id else int(operator_id),
                "operatorName": approver_name,
                "opinion": opinion,
            })
            if not r or r.get("code") != 0:
                print(f"[APPROVE ERR] task={t['id']}: {r}", file=sys.stderr)
                return False
    return True

# ================= 资产模块 =================
def clean_asset():
    tables = ["ast_asset_card", "ast_use", "ast_transfer", "ast_check", "ast_check_item",
              "ast_depreciation", "ast_dispose", "ast_consumable", "ast_consumable_out",
              "ast_inbound", "ast_reconcile"]
    sql = "SET FOREIGN_KEY_CHECKS=0;\n"
    for t in tables:
        sql += f"DELETE FROM {t};\n"
    sql += "SET FOREIGN_KEY_CHECKS=1;"
    p = sql_exec(DB_ASSET, sql, batch="/tmp/clean_asset.sql")
    print(f"[clean asset] rc={p.returncode} {p.stderr[:200]}")

def seed_asset_cards():
    """每人一台主机+一台显示器，公共打印机若干。全部在账。"""
    emps = load_employees()
    sql = []
    nid = ID_CARD
    cards = []
    for idx, emp in enumerate(emps):
        cc, cc_name, org = emp_cc(emp, idx)
        # 主机
        nid += 1
        created = rand_day(2022, random.randint(1, 12))
        cards.append((nid, f"ZC-SEED-{nid}", "高性能台式计算机", "IT设备",
                      "i7-12700/32G/1T", "台", Decimal("7800.00"),
                      emp["org_name"], emp["name"], "IN_USE", org, created))
        # 显示器
        nid += 1
        cards.append((nid, f"ZC-SEED-{nid}", "显示器", "IT设备",
                      "27寸 2K", "台", Decimal("1580.00"),
                      emp["org_name"], emp["name"], "IN_USE", org, created))
    # 公共打印机（每成本中心 2 台）
    for cc, cc_name, org in COST_CENTERS:
        for k in range(2):
            nid += 1
            cards.append((nid, f"ZC-SEED-{nid}", "打印机", "办公设备",
                          "A4 黑白激光", "台", Decimal("3200.00"),
                          cc_name, "", "IDLE", org, rand_day(2022, random.randint(1, 12))))
    # 生成 INSERT
    for c in cards:
        ts = dstr(c[11]) + " 09:00:00"
        sql.append(f"INSERT INTO ast_asset_card (id,asset_no,name,category,spec,unit,original_value,dept_name,custodian,status,org_code,created_at,updated_at,deleted) VALUES "
                   f"({c[0]},{q(c[1])},{q(c[2])},{q(c[3])},{q(c[4])},{q(c[5])},{c[6]},{q(c[7])},{q(c[8])},{q(c[9])},{q(c[10])},{q(ts)},{q(ts)},0);")
    p = sql_exec(DB_ASSET, "\n".join(sql), batch="/tmp/seed_asset_card.sql")
    print(f"[asset cards] {len(cards)} rows, rc={p.returncode} {p.stderr[:200]}")
    return cards

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--phase", default="all", choices=["all", "clean", "asset", "contract", "approval"])
    args = ap.parse_args()
    print(f"=== phase={args.phase} ===")
    if args.phase in ("all", "clean"):
        clean_asset()
    if args.phase in ("all", "asset"):
        seed_asset_cards()

if __name__ == "__main__":
    main()
