"""把历史造数服务台工单（SEED_A 段）的申请人/部门/接单人重新均衡分配。

口径：
- 53934 条历史造数单（ID 5000000000000000001~5000000000000053934）原本集中在 16 人（各 ~3400 单）。
- 重分配给 EHR 在职有账号且非服务台专员的 369 名员工，每人 146~147 单（另含 12 月新增 ≤6 单）。
- 接单人仍限定服务台 12 名专员，按新申请人所在城市同城均分。
- 同步切换：applicant_id/name、dept_name、org_code、title 城市前缀、description 内姓名、
  日志 org_code / CREATE,SUBMIT,CLOSE / NOTE,RESOLVE 操作人 / AUTO_ASSIGN 派单文案、
  满意度 rater_name 与 org_code。
- 生成 SQL 幂等（先删后建映射表，UPDATE 按映射表执行，备份表 IF NOT EXISTS）。
"""
import csv
import io
import random
import subprocess
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]  # polaris-server
OUT = ROOT / "sql" / "335-service-ticket-reassign-applicants.sql"
START_ID = 5000000000000000001
END_ID = 5000000000000059999
SERVICE_ORGS = (
    "XC000100010009", "XC000100020009", "XC000100060009",
    "XC000100070009", "XC000100040009",
)


def query(sql):
    out = subprocess.check_output(
        ["ssh", "polaris_106", "/tmp/qfile.sh"],
        input=sql,
        text=True,
        encoding="utf-8",
    )
    return list(csv.DictReader(io.StringIO(out), delimiter="\t"))


def q(s):
    return "'" + s.replace("\\", "\\\\").replace("'", "''") + "'"


def main():
    emps = query("""
        SELECT e.account_id, e.name, o.name AS dept_name, e.org_code, o.city
        FROM ehr.ehr_employee e JOIN ehr.ehr_org_node o ON o.id = e.org_id
        WHERE e.deleted = 0 AND e.status <> 60 AND e.account_id IS NOT NULL
          AND EXISTS (SELECT 1 FROM sso_ms.sso_account a
                      WHERE a.id = e.account_id AND a.deleted = 0)
          AND e.org_code NOT IN (%s)
        ORDER BY o.city, e.account_id;
    """ % ",".join(q(x) for x in SERVICE_ORGS))
    handlers = query("""
        SELECT e.name, o.city, e.org_code
        FROM ehr.ehr_employee e JOIN ehr.ehr_org_node o ON o.id = e.org_id
        WHERE e.org_code IN (%s) AND e.deleted = 0 AND e.status <> 60
        ORDER BY o.city, e.name;
    """ % ",".join(q(x) for x in SERVICE_ORGS))
    tickets = query("""
        SELECT id, applicant_name, handler_name,
               LEFT(title, LOCATE('-', title) - 1) AS old_city
        FROM polaris_service.svc_ticket
        WHERE id BETWEEN %d AND %d AND deleted = 0
        ORDER BY id;
    """ % (START_ID, END_ID))

    assert len(emps) == 369, f"员工池数量异常: {len(emps)}"
    assert len(handlers) == 12, f"服务台专员数量异常: {len(handlers)}"
    assert len(tickets) == 53934, f"待重分配工单数量异常: {len(tickets)}"

    handler_by_city = defaultdict(list)
    for h in handlers:
        handler_by_city[h["city"]].append(h["name"])
    for city, names in handler_by_city.items():
        assert len(names) >= 2, f"{city} 服务台专员不足"

    # 轮询计数：城/专员维度均匀分配
    emp_idx = 0
    handler_cursor = defaultdict(int)
    rows = []
    for t in tickets:
        e = emps[emp_idx % len(emps)]
        emp_idx += 1
        city = e["city"]
        hnames = handler_by_city[city]
        h = hnames[handler_cursor[city] % len(hnames)]
        handler_cursor[city] += 1
        rows.append((
            int(t["id"]), t["applicant_name"], t["handler_name"], t["old_city"],
            e["account_id"], e["name"], e["dept_name"], e["org_code"], city, h,
        ))

    # 统计
    per_emp = Counter(r[5] for r in rows)
    per_new_handler = Counter(r[9] for r in rows)
    per_new_city = Counter(r[8] for r in rows)
    print("员工数", len(per_emp), "每人单量", min(per_emp.values()), "~", max(per_emp.values()))
    print("新城市分布", dict(per_new_city))
    print("新接单人分布", dict(per_new_handler))

    lines = [
        "-- 335 历史服务台造数工单申请人/部门/接单人均衡重分配（幂等）",
        "-- 由 deploy/seed/reassign_service_applicants.py 生成；只改 SEED_A 段，"
        "不触碰 12 月新增段 5100... 与真实单 2128867337396224001。",
        "-- 备份关键列，便于回滚；映射表 tmp_335_map 在末尾删除。",
        "",
        "CREATE TABLE IF NOT EXISTS polaris_service.bak_335_svc_ticket AS",
        "SELECT id, no, applicant_id, applicant_name, dept_name, org_code, handler_name, title, description",
        "FROM polaris_service.svc_ticket",
        "WHERE id BETWEEN %d AND %d;" % (START_ID, END_ID),
        "",
        "CREATE TABLE IF NOT EXISTS polaris_service.bak_335_svc_ticket_log AS",
        "SELECT id, ticket_id, action, operator_name, note, org_code",
        "FROM polaris_service.svc_ticket_log",
        "WHERE ticket_id BETWEEN %d AND %d;" % (START_ID, END_ID),
        "",
        "CREATE TABLE IF NOT EXISTS polaris_service.bak_335_svc_satisfaction AS",
        "SELECT id, ticket_id, score, comment, tags, rater_name, org_code",
        "FROM polaris_service.svc_satisfaction",
        "WHERE ticket_id BETWEEN %d AND %d;" % (START_ID, END_ID),
        "",
        "DROP TABLE IF EXISTS polaris_service.tmp_335_map;",
        "CREATE TABLE polaris_service.tmp_335_map (",
        "  ticket_id BIGINT(20) NOT NULL PRIMARY KEY,",
        "  old_app_name VARCHAR(64) NOT NULL,",
        "  old_handler VARCHAR(64) NOT NULL,",
        "  old_city VARCHAR(32) NOT NULL,",
        "  new_app_id VARCHAR(64) NOT NULL,",
        "  new_app_name VARCHAR(64) NOT NULL,",
        "  new_dept_name VARCHAR(100) NOT NULL,",
        "  new_org_code VARCHAR(64) NOT NULL,",
        "  new_city VARCHAR(32) NOT NULL,",
        "  new_handler VARCHAR(64) NOT NULL",
        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",
        "",
    ]
    vals = [
        "(%d,%s,%s,%s,%s,%s,%s,%s,%s,%s)" % (
            tid, q(oan), q(oh), q(oc), q(nai), q(nan), q(ndn), q(noc), q(nc), q(nh)
        )
        for tid, oan, oh, oc, nai, nan, ndn, noc, nc, nh in rows
    ]
    batch_head = (
        "INSERT INTO polaris_service.tmp_335_map",
        "(ticket_id, old_app_name, old_handler, old_city, new_app_id, new_app_name,",
        " new_dept_name, new_org_code, new_city, new_handler) VALUES",
    )
    batch = 800
    for i in range(0, len(vals), batch):
        lines.extend(batch_head)
        lines.append(",\n".join(vals[i:i + batch]) + ";")
    lines += [
        "",
        "-- 1. 工单主表：申请人 / 部门 / 组织 / 接单人 / 标题城市前缀 / 描述内姓名",
        "UPDATE polaris_service.svc_ticket t",
        "JOIN polaris_service.tmp_335_map m ON m.ticket_id = t.id",
        "SET t.applicant_id = m.new_app_id,",
        "    t.applicant_name = m.new_app_name,",
        "    t.dept_name = m.new_dept_name,",
        "    t.org_code = m.new_org_code,",
        "    t.handler_name = m.new_handler,",
        "    t.title = IF(LOCATE('-', t.title) > 0 AND m.old_city <> m.new_city,",
        "                 CONCAT(m.new_city, SUBSTRING(t.title, LOCATE('-', t.title))), t.title),",
        "    t.description = REPLACE(REPLACE(t.description,",
        "        CONCAT('联系人：', m.old_app_name), CONCAT('联系人：', m.new_app_name)),",
        "        CONCAT(m.old_app_name, '反馈：'), CONCAT(m.new_app_name, '反馈：'));",
        "",
        "-- 2. 服务记录：org_code、申请人操作人、接单人操作人、派单文案",
        "UPDATE polaris_service.svc_ticket_log l",
        "JOIN polaris_service.tmp_335_map m ON m.ticket_id = l.ticket_id",
        "SET l.org_code = m.new_org_code,",
        "    l.operator_name = CASE",
        "        WHEN l.operator_name = m.old_app_name THEN m.new_app_name",
        "        WHEN l.operator_name = m.old_handler THEN m.new_handler",
        "        ELSE l.operator_name END,",
        "    l.note = IF(l.action = 'AUTO_ASSIGN', CONCAT('按分派规则自动派单至 ', m.new_handler), l.note);",
        "",
        "-- 3. 满意度评价：评价人 / 组织",
        "UPDATE polaris_service.svc_satisfaction s",
        "JOIN polaris_service.tmp_335_map m ON m.ticket_id = s.ticket_id",
        "SET s.rater_name = m.new_app_name,",
        "    s.org_code = m.new_org_code",
        "WHERE s.rater_name = m.old_app_name;",
        "",
        "DROP TABLE IF EXISTS polaris_service.tmp_335_map;",
        "",
    ]
    OUT.write_text("\n".join(lines), encoding="utf-8", newline="\n")
    print("SQL:", OUT, "大小", OUT.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
