#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""报销单扩量到 6000 张（保留原有 500 张，新增 5500 张）。

口径：
1. 2022-01 ~ 2026-12，59 个月每月 92 张 + 12 月 1~6 日 72 张，共 5500 张；
   与已有 500 张合计 6000 张。日期不越界（今天 2026-12-06）。
2. 申请人取 EHR 真实在职员工（姓名/账号/组织/部门）；类型含差旅费、交通费、
   办公费（办公耗材采购）、业务招待费、培训费、其他费用；金额按类型分档。
3. 每张单：1 条 fin_voucher（EXPENSE/POSTED）+ 1 条 appr_instance（通过）
   + 2 条 appr_task（通过，delegate_owner_id 王浩然保证可见）
   + 3 条 appr_action（SUBMIT/APPROVE/APPROVE）。
4. 12 月前的单据 status=PAID，12 月的保持 POSTED（与批次 218 口径一致）。
5. 幂等：固定 ID 段先备份再 DELETE；字典按 type_code+value 去重；编码规则只增不回退。

用法（在 106 上）：python3 rebuild_expenses.py <out.sql>
"""
import datetime
import json
import random
import subprocess
import sys

random.seed(20261206)
MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD"']

TODAY = datetime.date(2026, 12, 6)
NEW_COUNT = 5500
EXPENSE_BASE = 8300000000000000000
VOUCHER_BASE = 7370000000030000
INSTANCE_BASE = 9220500000000000000
TASK_BASE = 9221000000000000000
ACTION_BASE = 9221500000000000000
BX_SEQ_BASE = 1000
PZ_SEQ_BASE = 970000
SP_SEQ_BASE = 4000
DELEGATE_ID = "2119703016825098241"
DELEGATE_NAME = "王浩然"
TEMPLATE_ID = 9018
TEMPLATE_CODE = "finance_expense_default"

# (类型, 权重, 金额下限, 金额上限, 科目编码, 科目名)
TYPES = [
    ("TRAVEL", 24, 800, 15000, "660102", "差旅费"),
    ("TRANSPORT", 20, 50, 2000, "660102", "差旅费"),
    ("OFFICE", 24, 500, 20000, "660202", "办公费"),
    ("ENTERTAIN", 14, 500, 8000, "660103", "业务招待费"),
    ("TRAIN", 10, 300, 6000, "660205", "培训费"),
    ("OTHER", 8, 100, 3000, "660206", "其他费用"),
]
CITIES = ["北京", "上海", "广州", "深圳", "成都", "西安", "武汉", "杭州", "南京", "重庆", "苏州", "天津"]
TRAININGS = ["项目管理进阶", "财务合规", "数据分析", "安全生产", "团队协作", "公文写作"]


def q(v):
    if v is None:
        return "''"
    return "'" + str(v).replace("\\", "\\\\").replace("'", "\\'") + "'"


def num(v):
    return f"{float(v):.2f}"


def query(db, sql):
    p = subprocess.run(MYSQL, input=("USE " + db + ";\n" + sql),
                       capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError(p.stderr[:800])
    lines = p.stdout.strip().split("\n")
    return [ln.split("\t") for ln in lines[1:]] if len(lines) > 1 else []


def rday(y, m):
    last = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][m - 1]
    if y == 2024 and m == 2:
        last = 29
    if (y, m) >= (TODAY.year, TODAY.month):
        last = TODAY.day
    return datetime.date(y, m, random.randint(1, last))


def reason_of(kind, name):
    if kind == "TRAVEL":
        return f"{name}赴{random.choice(CITIES)}客户现场出差差旅费报销"
    if kind == "TRANSPORT":
        return f"{name}市内公务出行交通费报销"
    if kind == "OFFICE":
        return f"{random.choice(['办公耗材', '键盘鼠标及硒鼓', '文件夹及文具', '打印耗材'])}采购报销"
    if kind == "ENTERTAIN":
        return f"{random.choice(CITIES)}客户业务招待费报销"
    if kind == "TRAIN":
        return f"{random.choice(TRAININGS)}外部培训费报销"
    return "日常办公其他费用报销"


def flush(lines, table, cols, rows):
    if not rows:
        return
    for i in range(0, len(rows), 100):
        chunk = rows[i:i + 100]
        lines.append(f"INSERT INTO {table} ({cols}) VALUES\n"
                     + ",\n".join("(" + ",".join(r) + ")" for r in chunk) + ";")
    rows.clear()


def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: rebuild_expenses.py <out.sql>")
    out = sys.argv[1]

    emps = [dict(name=r[0], account=r[1] or r[0], org=r[2], dept=r[3] or r[2]) for r in query(
        "ehr", "SELECT e.name,e.account_id,e.org_code,COALESCE(o.name,'') FROM ehr_employee e "
               "LEFT JOIN ehr_org_node o ON o.code=e.org_code "
               "WHERE e.status<>60 AND e.deleted=0 AND e.name<>'演示用户' "
               "ORDER BY e.name,e.emp_no;")]
    if len(emps) < 100:
        raise RuntimeError(f"在职员工仅 {len(emps)} 人")

    months = []
    for y in range(2022, 2027):
        for m in range(1, 13):
            n = 72 if (y, m) == (2026, 12) else 92
            months.extend([(y, m)] * n)
    if len(months) != NEW_COUNT:
        raise RuntimeError(f"月份计划 {len(months)} != {NEW_COUNT}")
    random.shuffle(months)

    kinds = [t[0] for t in TYPES]
    weights = [t[1] for t in TYPES]
    by_kind = {t[0]: t for t in TYPES}

    exp_rows, vch_rows, inst_rows, task_rows, act_rows = [], [], [], [], []
    bx_seq, pz_seq, sp_seq = BX_SEQ_BASE, PZ_SEQ_BASE, SP_SEQ_BASE
    eid = EXPENSE_BASE + 1
    vid = VOUCHER_BASE + 1
    iid = INSTANCE_BASE + 1
    tid = TASK_BASE + 1
    aid = ACTION_BASE + 1

    for (y, m) in months:
        d = rday(y, m)
        day = d.isoformat()
        compact = day.replace("-", "")
        stamp = day + " 10:00:00"
        emp = random.choice(emps)
        kind = random.choices(kinds, weights=weights, k=1)[0]
        _, _, lo, hi, code, subject = by_kind[kind]
        amount = round(random.uniform(lo, hi), 2)
        reason = reason_of(kind, emp["name"])
        rate = random.choice([6.0, 9.0])
        tax = round(amount * rate / 100, 2)
        invoice = random.choice(["VAT_NORMAL", "VAT_SPECIAL", "RECEIPT"])
        status = "PAID" if d < datetime.date(2026, 12, 1) else "POSTED"
        bx_no = f"BX-{compact}-{bx_seq:06d}"
        pz_no = f"PZ-{compact}-{pz_seq:06d}"
        sp_no = f"SP-{y}{m:02d}-{sp_seq:06d}"

        exp_rows.append([
            str(eid), q(bx_no), q(emp["name"]), q(kind), q(reason), num(amount),
            q(emp["dept"]), q(subject), q(code), q(reason[:60]), q(invoice),
            str(rate), num(tax), "''", q(status), q(pz_no), q(day),
            q(emp["org"]), q(stamp), q(stamp), "0",
        ])
        vch_rows.append([
            str(vid), q(pz_no), "'JZ'", "'EXPENSE'", q(bx_no), q(reason),
            q(subject), num(amount), "'POSTED'", q(day), q(emp["name"]),
            "'system'", q(emp["name"]), q(emp["dept"]), "NULL", "''",
            q(emp["org"]), "0", q(stamp), q(stamp),
        ])

        fd = {
            "no": bx_no, "dept": emp["dept"], "bizNo": bx_no, "amount": amount,
            "reason": reason, "source": "全量重建(221)", "status": status,
            "bizType": "finance.expense", "fileIds": "", "orgPath": emp["org"],
            "subject": subject, "applicant": emp["name"], "submitter": emp["name"],
            "expenseType": kind,
            "fin_expense.date": day,
            "fin_expense.tax_rate": rate,
            "fin_expense.tax_amount": tax,
            "fin_expense.invoice_type": invoice,
        }
        inst_rows.append([
            str(iid), str(TEMPLATE_ID), q(TEMPLATE_CODE), "1", "'finance.expense'",
            "'费用报销'", q(str(eid)), q(bx_no), q(emp["account"]),
            q(emp["name"]), q(emp["org"]), "1", "2", "2", "2", q(stamp),
            q(json.dumps(fd, ensure_ascii=False)), "0", q(stamp), q(stamp),
        ])
        for step, node, label, node_name in (
                (1, "2000000000000000101", "部门审批", "部门负责人"),
                (2, "2000000000000000202", "财务中心审批", "财务中心负责人")):
            task_rows.append([
                str(tid), str(iid), str(step), q(label), node, str(step),
                q(node_name), q(DELEGATE_ID), q(node_name), "'USER'",
                q(DELEGATE_ID), q(DELEGATE_NAME), "'APPROVE'", "1", "'ANY'",
                q(stamp), "0", q(stamp), q(stamp),
            ])
            tid += 1
        for step, node_name, action in (
                (1, "提交", "SUBMIT"), (2, "部门审批", "APPROVE"), (3, "财务中心审批", "APPROVE")):
            act_rows.append([
                str(aid), str(iid), str(step), q(node_name), q(DELEGATE_ID),
                q(DELEGATE_NAME), q(action), "0", q(stamp), q(stamp),
            ])
            aid += 1

        eid += 1
        vid += 1
        iid += 1
        bx_seq += 1
        pz_seq += 1
        sp_seq += 1

    exp_end = EXPENSE_BASE + NEW_COUNT
    vch_end = VOUCHER_BASE + NEW_COUNT
    inst_end = INSTANCE_BASE + NEW_COUNT
    task_end = TASK_BASE + NEW_COUNT * 2
    act_end = ACTION_BASE + NEW_COUNT * 3

    lines = [
        "-- 批次 221：报销单扩量到 6000 张（新增 5500 张，含审批实例/任务/动作与真实凭证）",
        "-- 固定 ID 段先备份再删除，可幂等重跑；12 月前 PAID，12 月 POSTED。",
        "CREATE TABLE IF NOT EXISTS polaris_finance.bak_221_fin_expense AS SELECT * FROM polaris_finance.fin_expense WHERE 1=0;",
        "CREATE TABLE IF NOT EXISTS polaris_finance.bak_221_fin_voucher AS SELECT * FROM polaris_finance.fin_voucher WHERE 1=0;",
        "CREATE TABLE IF NOT EXISTS settings.bak_221_appr_instance AS SELECT * FROM settings.appr_instance WHERE 1=0;",
        "CREATE TABLE IF NOT EXISTS settings.bak_221_appr_task AS SELECT * FROM settings.appr_task WHERE 1=0;",
        "CREATE TABLE IF NOT EXISTS settings.bak_221_appr_action AS SELECT * FROM settings.appr_action WHERE 1=0;",
        f"INSERT INTO polaris_finance.bak_221_fin_expense SELECT * FROM polaris_finance.fin_expense WHERE id BETWEEN {EXPENSE_BASE+1} AND {exp_end};",
        f"INSERT INTO polaris_finance.bak_221_fin_voucher SELECT * FROM polaris_finance.fin_voucher WHERE id BETWEEN {VOUCHER_BASE+1} AND {vch_end};",
        f"INSERT INTO settings.bak_221_appr_instance SELECT * FROM settings.appr_instance WHERE id BETWEEN {INSTANCE_BASE+1} AND {inst_end};",
        f"INSERT INTO settings.bak_221_appr_task SELECT * FROM settings.appr_task WHERE id BETWEEN {TASK_BASE+1} AND {task_end};",
        f"INSERT INTO settings.bak_221_appr_action SELECT * FROM settings.appr_action WHERE id BETWEEN {ACTION_BASE+1} AND {act_end};",
        f"DELETE FROM settings.appr_action WHERE id BETWEEN {ACTION_BASE+1} AND {act_end};",
        f"DELETE FROM settings.appr_task WHERE id BETWEEN {TASK_BASE+1} AND {task_end};",
        f"DELETE FROM settings.appr_instance WHERE id BETWEEN {INSTANCE_BASE+1} AND {inst_end};",
        f"DELETE FROM polaris_finance.fin_voucher WHERE id BETWEEN {VOUCHER_BASE+1} AND {vch_end};",
        f"DELETE FROM polaris_finance.fin_expense WHERE id BETWEEN {EXPENSE_BASE+1} AND {exp_end};",
        "-- 交通费字典项（幂等）",
        "INSERT INTO settings.cfg_dict_item (id,type_code,value,label,sort,status,built_in,deleted,created_at,updated_at) "
        "SELECT 9222000000000000001,'finance.expense_type','TRANSPORT','交通费',6,1,0,0,NOW(),NOW() FROM DUAL "
        "WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_dict_item WHERE type_code='finance.expense_type' AND value='TRANSPORT');",
        "INSERT INTO settings.cfg_dict_item (id,type_code,value,label,sort,status,built_in,deleted,created_at,updated_at) "
        "SELECT 9222000000000000002,'finance.expense_reason','TRANSPORT','交通费',6,1,0,0,NOW(),NOW() FROM DUAL "
        "WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_dict_item WHERE type_code='finance.expense_reason' AND value='TRANSPORT');",
        "-- 单号流水只增不回退",
        "UPDATE settings.cfg_code_rule SET last_no=6499, last_period='202612' "
        "WHERE table_name='fin_expense' AND last_no<6499;",
    ]

    flush(lines, "polaris_finance.fin_expense",
          "id,no,applicant,expense_type,reason,amount,dept,subject,subject_code,expense_reason,"
          "invoice_type,tax_rate,tax_amount,file_ids,status,voucher_no,date,org_code,created_at,updated_at,deleted",
          exp_rows)
    flush(lines, "polaris_finance.fin_voucher",
          "id,no,voucher_type,source_type,source_no,summary,subject,amount,status,date,creator,"
          "reviewer,poster,dept,contract_no,file_ids,org_code,deleted,created_at,updated_at",
          vch_rows)
    flush(lines, "settings.appr_instance",
          "id,template_id,template_code,template_version,biz_type,biz_name,biz_id,biz_no,"
          "applicant_id,applicant_name,org_path,status,current_step,total_step,callback_status,"
          "finished_at,form_data,deleted,created_at,updated_at",
          inst_rows)
    flush(lines, "settings.appr_task",
          "id,instance_id,step_seq,step_name,node_id,node_seq,node_name,approver_id,approver_name,"
          "approver_source,delegate_owner_id,delegate_owner_name,task_kind,status,approve_mode,"
          "acted_at,deleted,created_at,updated_at",
          task_rows)
    flush(lines, "settings.appr_action",
          "id,instance_id,step_seq,node_name,actor_id,actor_name,action,deleted,created_at,updated_at",
          act_rows)

    lines += [
        "SELECT status,COUNT(*) c FROM polaris_finance.fin_expense WHERE deleted=0 GROUP BY status;",
        "SELECT expense_type,COUNT(*) c FROM polaris_finance.fin_expense WHERE deleted=0 GROUP BY expense_type ORDER BY c DESC;",
        "SELECT COUNT(*) total,COUNT(DISTINCT DATE_FORMAT(date,'%Y-%m')) months,"
        "COUNT(DISTINCT applicant) people FROM polaris_finance.fin_expense WHERE deleted=0;",
        "SELECT COUNT(*) dangling_voucher FROM polaris_finance.fin_expense e "
        "LEFT JOIN polaris_finance.fin_voucher v ON v.no=e.voucher_no AND v.deleted=0 "
        "WHERE e.deleted=0 AND v.no IS NULL;",
        "SELECT COUNT(*) approved FROM settings.appr_instance i "
        "WHERE i.id BETWEEN %d AND %d AND i.status=1;" % (INSTANCE_BASE + 1, inst_end),
        "SELECT COUNT(*) delegated FROM settings.appr_task t "
        "WHERE t.id BETWEEN %d AND %d AND t.status=1 AND t.delegate_owner_id=%s;"
        % (TASK_BASE + 1, task_end, DELEGATE_ID),
    ]

    with open(out, "w", encoding="utf-8", newline="\r\n") as f:
        f.write("\n".join(lines) + "\n")
    print(f"expenses={NEW_COUNT} vouchers={NEW_COUNT} instances={NEW_COUNT} "
          f"tasks={NEW_COUNT*2} actions={NEW_COUNT*3}")
    print(f"-> {out}")


if __name__ == "__main__":
    main()
