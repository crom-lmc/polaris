"""把全部费用报销走到审批终态并生成真实凭证。

现状（2026-12-06）：
- fin_expense 500 张：PAID 439 / POSTED 17 / APPROVED 18 / DRAFT 18 / PENDING 1 / REJECTED 7。
- 456 张填了 voucher_no，但 fin_voucher 里 0 张能按 no 匹配——全是悬空引用。
- appr_instance 482 条（18 张 DRAFT 无实例），其中 status 1=通过 474 / 2=驳回 7 / 3=审批中 1。
- appr_task 全部 delegate_owner_id 为空，当前 demo 账号看不到审批详情。

修复口径（幂等、只补不改历史审批人）：
- 报销单最终状态：DRAFT/PENDING/REJECTED/APPROVED 一律推进到 POSTED（已审批通过并过账生成凭证）；
  随后把 2026-12-01 之前的 POSTED 统一置 PAID（批次 218，12 月单据保持 POSTED）。
- 审批实例：status 2/3 → 1，补 finished_at；18 张 DRAFT 新建实例（biz_id = 报销单 id，与
  ExpenseServiceImpl.approvalInfo 的 latest(bizType, String.valueOf(id)) 对齐）。
- 审批任务：驳回转通过；所有报销任务补 delegate_owner_id=2119703016825098241（王浩然），
  不放宽 requireParticipant，只补委托。
- 凭证：按 (source_type=EXPENSE, source_no=报销单号) 幂等建 POSTED 凭证，回填 voucher_no；
  原 456 个悬空号统一改成新凭证号（备份原值到 bak_217_fin_expense_voucher）。

说明：本脚本只修原始 500 张报销；扩量到 6000 张由 rebuild_expenses.py 负责
（全量重建时由 rebuild_v2.py 的 all 阶段最后调用），本脚本不要删新 ID 段的数据。

用法：
1) 导出 .workbuddy/tmp_expenses.tsv 与 .workbuddy/tmp_expense_appr.tsv
2) python fix_expense_approval_voucher.py → 生成 fix_expense_approval_voucher.sql
"""
from __future__ import annotations

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
TMP = ROOT / ".workbuddy"
OUT = ROOT / "polaris-server" / "deploy" / "seed" / "fix_expense_approval_voucher.sql"

DELEGATE_ID = "2119703016825098241"
DELEGATE_NAME = "王浩然"
TEMPLATE_ID = 9018
TEMPLATE_CODE = "finance_expense_default"
INSTANCE_ID_BASE = 9220000000000010001   # 全表最大 9220000000000000232
TASK_ID_BASE = 9215000000000200001       # 全表最大 9215000000000102436
ACTION_ID_BASE = 9220000000000200001     # 全表最大 9220000000000127168
VOUCHER_ID_BASE = 7370000000010001       # 现有最大 7370000000009112
VOUCHER_SEQ_BASE = 960001                 # 现有凭证 seq 段 000xxx/940xxx/950xxx，用 96xxxx 避让

TERMINAL = {"PAID", "POSTED"}


def q(v) -> str:
    if v is None:
        return "NULL"
    s = str(v)
    return "'" + s.replace("\\", "\\\\").replace("'", "''") + "'"


def num(v, default="0") -> str:
    s = str(v).strip()
    try:
        return f"{float(s):.4f}".rstrip("0").rstrip(".") or "0"
    except ValueError:
        return default


def load_expenses() -> list[dict]:
    out = []
    for line in (TMP / "tmp_expenses.tsv").read_text(encoding="utf-8").splitlines():
        p = line.split("\t")
        if len(p) < 18:
            continue
        out.append(dict(
            id=p[0], no=p[1], applicant=p[2], expense_type=p[3], reason=p[4],
            amount=p[5], dept=p[6], subject=p[7], subject_code=p[8], status=p[9],
            voucher_no=p[10], date=p[11], org_code=p[12], file_ids=p[13],
            expense_reason=p[14], invoice_type=p[15], tax_rate=p[16], tax_amount=p[17]))
    return out


def load_instances() -> dict[str, dict]:
    out = {}
    for line in (TMP / "tmp_expense_appr.tsv").read_text(encoding="utf-8").splitlines():
        p = line.split("\t")
        if len(p) < 12:
            continue
        out[p[1]] = dict(id=p[0], biz_no=p[2], status=p[3], applicant_id=p[4],
                         applicant_name=p[5], template_code=p[6], total_step=p[7],
                         current_step=p[8], created_at=p[9], finished_at=p[10], form_data=p[11])
    return out


def form_data(e: dict) -> str:
    d = {
        "no": e["no"], "dept": e["dept"], "bizNo": e["no"],
        "amount": float(e["amount"]), "reason": e["reason"],
        "source": "审批凭证补齐(217-fix)", "status": "POSTED",
        "bizType": "finance.expense", "fileIds": e["file_ids"],
        "orgPath": e["org_code"], "subject": e["subject"],
        "applicant": e["applicant"], "submitter": e["applicant"],
        "expenseType": e["expense_type"],
        "fin_expense.date": e["date"],
        "fin_expense.tax_rate": float(e["tax_rate"] or 0),
        "fin_expense.tax_amount": float(e["tax_amount"] or 0),
        "fin_expense.invoice_type": e["invoice_type"],
    }
    import json
    return json.dumps(d, ensure_ascii=False, separators=(", ", ": "))


def main() -> None:
    expenses = load_expenses()
    instances = load_instances()
    sql: list[str] = [
        "-- 报销全量走完审批并生成凭证（由 deploy/seed/fix_expense_approval_voucher.py 生成）",
        "-- 幂等：只推进非终态报销、只改非通过审批实例、凭证按 (EXPENSE,报销单号) 幂等。",
        "CREATE TABLE IF NOT EXISTS polaris_finance.bak_217_fin_expense_voucher AS",
        "SELECT id, no, status, voucher_no FROM polaris_finance.fin_expense WHERE 1 = 0;",
        "-- 幂等保护：第一次执行已备份原始状态，重跑不覆盖，避免备份变成修复后的状态",
        "SET @bak217 = (SELECT COUNT(*) FROM polaris_finance.bak_217_fin_expense_voucher);",
        "INSERT INTO polaris_finance.bak_217_fin_expense_voucher (id, no, status, voucher_no)",
        "SELECT id, no, status, voucher_no FROM polaris_finance.fin_expense "
        "WHERE deleted = 0 AND @bak217 = 0;",
        "",
    ]

    iid = INSTANCE_ID_BASE
    tid = TASK_ID_BASE
    aid = ACTION_ID_BASE
    vid = VOUCHER_ID_BASE
    vseq = VOUCHER_SEQ_BASE
    new_inst = 0
    fixed_inst = 0
    fixed_task = 0
    new_task = 0
    new_action = 0
    new_voucher = 0
    advanced = 0

    for e in expenses:
        eid, no = e["id"], e["no"]
        status = e["status"]
        day = e["date"] or "2026-12-06"
        finished = day + " 10:00:00"

        # 1) 报销单推进到 POSTED（保留 PAID/POSTED 原状）
        if status not in TERMINAL:
            sql.append(f"UPDATE polaris_finance.fin_expense SET status = 'POSTED', updated_at = NOW() "
                       f"WHERE id = {q(eid)} AND deleted = 0 AND status NOT IN ('PAID','POSTED');")
            advanced += 1

        # 2) 审批实例：已有则修正非通过态；缺失则新建（biz_id = 报销单 id）
        inst = instances.get(eid)
        if inst:
            if inst["status"] != "1":
                sql.append(f"UPDATE settings.appr_instance SET status = 1, current_step = total_step, "
                           f"finished_at = COALESCE(finished_at, {q(finished)}), updated_at = NOW() "
                           f"WHERE id = {q(inst['id'])} AND deleted = 0 AND status <> 1;")
                fixed_inst += 1
                # 该实例下的驳回任务改为通过（不新增审批人）
                sql.append(f"UPDATE settings.appr_task SET status = 1, "
                           f"opinion = CONCAT(COALESCE(opinion,''), ' [217-fix 统一通过]'), "
                           f"acted_at = COALESCE(acted_at, {q(finished)}), updated_at = NOW() "
                           f"WHERE instance_id = {q(inst['id'])} AND deleted = 0 AND status <> 1;")
                sql.append(f"UPDATE settings.appr_action SET action = 'APPROVE', updated_at = NOW() "
                           f"WHERE instance_id = {q(inst['id'])} AND action = 'REJECT' AND deleted = 0;")
                fixed_task += 1
        else:
            fd = form_data(e)
            sql.append(
                "INSERT INTO settings.appr_instance "
                "(id,template_id,template_code,template_version,biz_type,biz_name,biz_id,biz_no,"
                "applicant_id,applicant_name,org_path,status,current_step,total_step,callback_status,"
                "finished_at,form_data,deleted,created_at,updated_at) VALUES "
                f"({iid},{TEMPLATE_ID},{q(TEMPLATE_CODE)},1,'finance.expense','费用报销',"
                f"{q(eid)},{q(no)},{q(DELEGATE_ID)},{q(e['applicant'])},{q(e['org_code'])},"
                f"1,2,2,2,{q(finished)},{q(fd)},0,{q(finished)},{q(finished)});")
            for step, node, name in ((1, "2000000000000000101", "部门负责人"),
                                     (2, "2000000000000000202", "财务中心负责人")):
                sql.append(
                    "INSERT INTO settings.appr_task "
                    "(id,instance_id,step_seq,step_name,node_id,node_seq,node_name,approver_id,"
                    "approver_name,approver_source,delegate_owner_id,delegate_owner_name,task_kind,"
                    "status,approve_mode,acted_at,deleted,created_at,updated_at) VALUES "
                    f"({tid},{iid},{step},{q('部门审批' if step == 1 else '财务中心审批')},"
                    f"{node},{step},{q(name)},{q(DELEGATE_ID)},{q('部门负责人')},'USER',"
                    f"{q(DELEGATE_ID)},{q(DELEGATE_NAME)},'APPROVE',1,'ANY',{q(finished)},0,"
                    f"{q(finished)},{q(finished)});")
                tid += 1
                new_task += 1
            for step, name in ((1, "提交"), (2, "部门审批"), (3, "财务中心审批")):
                sql.append(
                    "INSERT INTO settings.appr_action "
                    "(id,instance_id,step_seq,node_name,actor_id,actor_name,action,deleted,created_at,updated_at) "
                    "VALUES "
                    f"({aid},{iid},{step},{q(name)},{q(DELEGATE_ID)},{q(DELEGATE_NAME)},"
                    f"{q('SUBMIT' if step == 1 else 'APPROVE')},0,{q(finished)},{q(finished)});")
                aid += 1
                new_action += 1
            iid += 1
            new_inst += 1

        # 3) 审批任务补委托：先做一次全量兜底（含已有实例），保证 demo 账号可见
        #    放到脚本末尾统一执行，避免与上面的状态修正互相覆盖。

        # 4) 凭证：按来源幂等生成，回填报销单 voucher_no
        compact = day.replace("-", "")
        vno = f"PZ-{compact}-{vseq:06d}"
        vseq += 1
        sql.append(
            "INSERT INTO polaris_finance.fin_voucher "
            "(id,no,voucher_type,source_type,source_no,summary,subject,amount,status,date,creator,"
            "reviewer,poster,dept,contract_no,file_ids,org_code,deleted,created_at,updated_at) "
            "SELECT " + ",".join([
                str(vid), q(vno), "'JZ'", "'EXPENSE'", q(no), q(e["reason"]), q(e["subject"]),
                num(e["amount"]), "'POSTED'", q(day), q(e["applicant"]), "'system'",
                q(e["applicant"]), q(e["dept"]), "NULL", q(e["file_ids"]), q(e["org_code"]),
                "0", q(finished), q(finished)
            ]) + " FROM DUAL "
            f"WHERE NOT EXISTS (SELECT 1 FROM polaris_finance.fin_voucher "
            f"WHERE source_type = 'EXPENSE' AND source_no = {q(no)} AND deleted = 0);")
        sql.append(
            f"UPDATE polaris_finance.fin_expense e "
            f"JOIN polaris_finance.fin_voucher v ON v.source_type = 'EXPENSE' AND v.source_no = e.no AND v.deleted = 0 "
            f"SET e.voucher_no = v.no, e.updated_at = NOW() "
            f"WHERE e.id = {q(eid)} AND e.deleted = 0 AND e.voucher_no <> v.no;")
        vid += 1
        new_voucher += 1

    # 全量兜底：所有报销审批任务补委托（只填空值，不改审批人）
    sql += [
        "",
        f"UPDATE settings.appr_task t JOIN settings.appr_instance i ON i.id = t.instance_id "
        f"SET t.delegate_owner_id = {q(DELEGATE_ID)}, t.delegate_owner_name = {q(DELEGATE_NAME)}, "
        f"t.updated_at = NOW() "
        f"WHERE i.biz_type IN ('finance.expense','finance.expense.senior') AND t.deleted = 0 "
        f"AND i.deleted = 0 AND (t.delegate_owner_id IS NULL OR t.delegate_owner_id = 0) "
        f"AND t.approver_id <> {q(DELEGATE_ID)};",
        "",
        "-- 批次 218：12 月前的报销单统一已付款（12 月单据保持 POSTED）",
        "UPDATE polaris_finance.fin_expense SET status = 'PAID', updated_at = NOW() "
        "WHERE deleted = 0 AND date < '2026-12-01' AND status = 'POSTED';",
        "SELECT COUNT(*) total, SUM(status IN ('PAID','POSTED')) terminal, "
        "SUM(voucher_no IS NOT NULL AND LENGTH(voucher_no)>0) with_voucher "
        "FROM polaris_finance.fin_expense WHERE deleted = 0;",
        "SELECT COUNT(*) matched FROM polaris_finance.fin_expense e "
        "JOIN polaris_finance.fin_voucher v ON v.no = e.voucher_no AND v.deleted = 0 "
        "WHERE e.deleted = 0;",
        "SELECT status, COUNT(*) c FROM settings.appr_instance "
        "WHERE biz_type LIKE 'finance.expense%' AND deleted = 0 GROUP BY status;",
        "SELECT COUNT(*) delegated FROM settings.appr_task t JOIN settings.appr_instance i "
        "ON i.id = t.instance_id WHERE i.biz_type LIKE 'finance.expense%' AND t.deleted = 0 "
        f"AND t.delegate_owner_id = {q(DELEGATE_ID)};",
    ]

    OUT.write_text("\n".join(sql) + "\n", encoding="utf-8", newline="\r\n")
    print(f"expenses={len(expenses)} instances={len(instances)}")
    print(f"advanced={advanced} new_inst={new_inst} fixed_inst={fixed_inst} "
          f"new_task={new_task} fixed_task={fixed_task} new_action={new_action} new_voucher={new_voucher}")
    print(f"-> {OUT}")


if __name__ == "__main__":
    main()
