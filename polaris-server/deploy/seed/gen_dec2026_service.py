#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成 2026-12-05 ~ 2026-12-29 服务台结单数据。

口径：
- 申请人：EHR 在职且有有效 sso_account 的员工（排除服务台专员）。
- 接单人：仅限服务台 5 个部门（西安/北京/上海/广州/人力资源中心服务台）12 名专员，
  按类别与申请人所属公司优先匹配，并用最小负载贪心保证 12 人均匀分布。
- 服务类型：10/11 月实际出现的 19 个 item_code，按历史占比加权。
- 每单必有服务记录（svc_ticket_log 的 NOTE 沟通记录），完整流转
  CREATE -> SUBMIT -> AUTO_ASSIGN -> NOTE(...) -> RESOLVE -> CLOSE，全部 CLOSED，
  并附满意度评价 svc_satisfaction。
- ID 段独立且先删后插，幂等重跑；不触碰线上已有 12/1~12/4 工单。
"""
import json
import random
import shlex
import subprocess
from collections import Counter
from datetime import date, datetime, timedelta
from pathlib import Path

SEED = 20261229
random.seed(SEED)

ROOT = Path(__file__).resolve().parents[1]  # polaris-server
OUT_SQL = ROOT / "sql" / "332-dec2026-service-tickets.sql"
OUT_JSON = Path(__file__).resolve().parent / "dec2026_service_result.json"

TICKET_SEG = (5100000000000000001, 5100000000000001000)
LOG_SEG = (6100000000000000001, 6100000000000010000)
SAT_SEG = (7100000000000000001, 7100000000000001000)

# 服务台 5 个部门 -> 专员（来自 ehr_employee.org_code = 服务台部门）
SERVICE_DESK = {
    "XC000100010009": ("西安", ["赵鹏飞", "钱雅静"]),
    "XC000100020009": ("北京", ["周明远", "吴雨桐"]),
    "XC000100060009": ("上海", ["孙浩然", "李欣怡"]),
    "XC000100070009": ("广州", ["郑思颖", "王俊杰"]),
    "XC000100040009": ("总部", ["冯静怡", "陈志强", "褚晓峰", "卫安然"]),
}
AGENT_ORG = {name: org for org, (_, names) in SERVICE_DESK.items() for name in names}
AGENTS = [n for _, (_, names) in SERVICE_DESK.items() for n in names]
AGENT_USER = {
    "赵鹏飞": "zhaopengfei", "钱雅静": "qianyajing",
    "孙浩然": "sunhaoran", "李欣怡": "lixinyi",
    "周明远": "zhoumingyuan", "吴雨桐": "wuyutong",
    "郑思颖": "zhensiying", "王俊杰": "wangjunjie",
    "冯静怡": "fengjingyi", "陈志强": "chenzhiqiang",
    "褚晓峰": "chuxiaofeng", "卫安然": "weianran",
}

CITY_PREFIX = {
    "XC00010001": "西安", "XC00010002": "北京",
    "XC00010006": "上海", "XC00010007": "广州",
}
HQ_DESK = "XC000100040009"
CITY_DESK = {
    "西安": "XC000100010009", "北京": "XC000100020009",
    "上海": "XC000100060009", "广州": "XC000100070009",
}

# 10/11 月实际权重（按 item_code 统计近似）
ITEM_WEIGHTS = {
    "HR-05": 203, "HR-02": 202, "HR-04": 191,
    "AD-09": 135, "AD-05": 133, "AD-14": 127, "AD-08": 116, "AD-10": 105,
    "IT-17": 65, "IT-13": 60, "IT-09": 56, "IT-07": 55, "IT-10": 55,
    "IT-15": 55, "IT-14": 54, "IT-04": 50, "IT-16": 49, "IT-11": 46, "IT-12": 45,
}

URGENCY_WEIGHTS = [("NORMAL", 78), ("LOW", 12), ("HIGH", 10)]

COMMENT_POOL = [
    "服务到位，一次解决，点赞。",
    "处理及时，问题已解决，服务态度很好。",
    "响应很快，专业高效，满意。",
    "解决彻底，态度友好，感谢。",
    "沟通清晰，跟进及时，体验很好。",
    "受理迅速，处理结果符合预期。",
    "服务规范，问题一次性解决。",
    "耐心细致，帮忙协调得很到位。",
]
TAG_POOL = [
    "专业高效", "态度友好", "跟进到位", "解决彻底", "回复及时", "解答清晰",
]


def q(sql: str):
    out = subprocess.check_output(
        ["ssh", "polaris_106", "/tmp/q.sh " + shlex.quote(sql)],
        text=True, encoding="utf-8",
    )
    return [line.split("\t") for line in out.strip().splitlines() if line.strip()]


def esc(s):
    return str(s).replace("\\", "\\\\").replace("'", "''")


def load_snapshot():
    agents = q(
        "SELECT e.name,o.code FROM ehr.ehr_employee e JOIN ehr.ehr_org_node o ON o.id=e.org_id "
        "WHERE e.account_id BETWEEN 7100000000000000001 AND 7100000000000000012 AND e.deleted=0;"
    )
    agent_org = {name: code for name, code in agents}
    assert set(agent_org) == set(AGENTS), ("服务台专员不符", agent_org)

    employees = q(
        "SELECT e.account_id,e.name,o.name,e.org_code FROM ehr.ehr_employee e "
        "JOIN ehr.ehr_org_node o ON o.id=e.org_id "
        "JOIN sso_ms.sso_account a ON a.id=e.account_id AND a.deleted=0 "
        "WHERE e.deleted=0 AND e.status<>60 AND e.org_code NOT IN "
        "('XC000100010009','XC000100020009','XC000100060009','XC000100070009','XC000100040009') "
        "ORDER BY e.account_id;"
    )
    items = q(
        "SELECT DISTINCT category,item_code,item_name FROM polaris_service.svc_ticket "
        "WHERE created_at>='2026-10-01' AND created_at<'2026-12-01' ORDER BY category,item_code;"
    )
    return agent_org, employees, items


def city_of(org_code):
    for prefix, city in CITY_PREFIX.items():
        if org_code.startswith(prefix):
            return city
    return "总部"


def pick_agent(applicant_org, category, load):
    city = city_of(applicant_org)
    own_desk = CITY_DESK.get(city, HQ_DESK)
    hq = SERVICE_DESK[HQ_DESK][1]
    own = SERVICE_DESK[own_desk][1]
    if own_desk == HQ_DESK:
        pool = hq if category == "HR" else list(dict.fromkeys(hq + SERVICE_DESK["XC000100010009"][1]))
    elif category == "IT":
        pool = list(dict.fromkeys(own + hq))
    elif category == "AD":
        pool = list(dict.fromkeys(hq + own))
    else:  # HR
        pool = list(dict.fromkeys([a for a in hq if a in ("褚晓峰", "卫安然")] + own))
    # 最小负载优先，同负载随机，保证 12 人均衡
    min_load = min(load[a] for a in pool)
    tied = [a for a in pool if load[a] <= min_load + 1]
    return random.choice(tied)


def dt_str(dt):
    return dt.strftime("%Y-%m-%d %H:%M:%S")


def desc_of(item_name, applicant_name, category):
    if category == "IT":
        return f"<p>{applicant_name}反馈：{item_name}，请协助处理，谢谢。</p>"
    if category == "HR":
        return f"<p>申请办理：{item_name}。联系人：{applicant_name}。</p>"
    return f"<p>申请办理：{item_name}，请服务台协助安排。联系人：{applicant_name}。</p>"


def notes_of(item_name, category, handler, applicant_name):
    if category == "IT":
        return [
            (handler, f"<p>您好，已收到{item_name}工单，正在排查相关环境与设备，请稍候。</p>"),
            (handler, f"<p>已定位原因并完成处理，请{applicant_name}确认使用是否正常。</p>"),
            (handler, "<p>已复测确认恢复正常，如有问题可随时再提交。</p>"),
        ]
    if category == "HR":
        return [
            (handler, f"<p>您好，已受理{item_name}申请，正在核对人事信息与材料。</p>"),
            (handler, f"<p>材料已核对完成，{item_name}已办理完毕，请在工作日前往服务台领取/查收。</p>"),
        ]
    return [
        (handler, f"<p>您好，已受理{item_name}申请，正在登记并协调处理。</p>"),
        (handler, f"<p>{item_name}已安排完成，请{applicant_name}确认。</p>"),
        (handler, "<p>现场已处理完毕，感谢配合。</p>"),
    ]


def main():
    agent_org, employees, items = load_snapshot()
    item_rows = [(c, code, name, int(w)) for c, code, name in items for w in [ITEM_WEIGHTS[code]]]
    total_w = sum(x[3] for x in item_rows)
    item_codes = [x[3] for x in item_rows]

    # 12/5 ~ 12/29 工作日（参考 11 月 35~48/日，10 月 918/22≈42，11 月 884/21≈42）
    days = []
    d = date(2026, 12, 5)
    while d <= date(2026, 12, 29):
        if d.weekday() < 5:
            days.append(d)
        d += timedelta(days=1)

    load = {a: 0 for a in AGENTS}
    applicant_counter = Counter()
    item_counter = Counter()
    category_counter = Counter()
    ticket_rows, log_rows, sat_rows = [], [], []

    tid = TICKET_SEG[0]
    lid = LOG_SEG[0]
    sid = SAT_SEG[0]
    for day in days:
        n = random.randint(40, 44)
        # 当日随机且不重复的申请人，尽量分散到不同人
        day_apps = random.sample(employees, min(n, len(employees)))
        while len(day_apps) < n:
            day_apps.append(random.choice(employees))
        random.shuffle(day_apps)
        for app_id, app_name, dept_name, org_code in day_apps:
            cat, code, item_name = random.choices(
                [(c, code, name) for c, code, name, _ in item_rows], weights=item_codes, k=1
            )[0]
            handler = pick_agent(org_code, cat, load)
            load[handler] += 1
            applicant_counter[app_name] += 1
            item_counter[code] += 1
            category_counter[cat] += 1

            city = city_of(org_code)
            title = f"{city}-{item_name}" if city != "总部" else f"{dept_name}-{item_name}"
            urgency = random.choices([u for u, _ in URGENCY_WEIGHTS],
                                     weights=[w for _, w in URGENCY_WEIGHTS], k=1)[0]
            no = f"SD-{day.strftime('%Y%m%d')}-{str(tid)[-6:]}"
            start_h = random.randint(8, 12) if day == date(2026, 12, 29) else random.randint(8, 16)
            created = datetime.combine(day, datetime.min.time()) + timedelta(
                hours=start_h, minutes=random.randint(0, 59)
            )
            t_create = created
            # 时间线严格递增，不跨月；12/29 当天压到 17:45 前，避免出现未来时间
            upper = datetime.combine(day, datetime.min.time()) + timedelta(
                hours=17, minutes=45
            ) if day == date(2026, 12, 29) else datetime.combine(day, datetime.min.time()) + timedelta(hours=21, minutes=59)

            def step(lo, hi):
                nonlocal created
                created = min(created + timedelta(minutes=random.randint(lo, hi)), upper)
                return created

            t_submit = step(2, 10)
            t_assign = step(3, 15)
            note_pool = notes_of(item_name, cat, handler, app_name)
            if random.random() < 0.35:
                note_pool.append((app_name, f"<p>已收到，辛苦{handler}，稍后确认结果。</p>"))
            note_times = [step(15, 90) for _ in note_pool]
            t_resolve = step(20, 120)
            t_close = step(5, 40)
            expect = datetime.combine(day + timedelta(days=2), datetime.min.time())

            ticket_rows.append((
                tid, no, title, cat, code, item_name, "service", urgency,
                desc_of(item_name, app_name, cat), "", app_id, app_name, dept_name,
                org_code, handler, "CLOSED", "", dt_str(expect),
                dt_str(t_create), dt_str(t_close), 0,
            ))

            def add_log(action, operator, note, ts):
                nonlocal lid
                log_rows.append((lid, tid, action, operator, note, "", org_code, dt_str(ts), dt_str(ts), 0))
                lid += 1

            add_log("CREATE", app_name, "创建工单", t_create)
            add_log("SUBMIT", app_name, "提交工单", t_submit)
            add_log("AUTO_ASSIGN", "系统", f"按分派规则自动派单至 {handler}", t_assign)
            for (op, note), ts in zip(note_pool, note_times):
                add_log("NOTE", op, note, ts)
            add_log("RESOLVE", AGENT_USER[handler], "处理完成，等待申请人确认", t_resolve)
            add_log("CLOSE", app_name, "工单已关闭，感谢您的反馈。", t_close)

            score = 5 if random.random() < 0.82 else 4
            tags = ",".join(random.sample(TAG_POOL, 2))
            sat_at = dt_str(min(t_close + timedelta(minutes=random.randint(5, 30)), upper))
            sat_rows.append((
                sid, tid, score, random.choice(COMMENT_POOL), tags, app_name, org_code,
                sat_at, sat_at, 0,
            ))
            sid += 1
            tid += 1

    assert tid - 1 <= TICKET_SEG[1]
    assert lid - 1 <= LOG_SEG[1]
    assert sid - 1 <= SAT_SEG[1]

    def batch_insert(table, cols, rows, chunk=120):
        lines = []
        for i in range(0, len(rows), chunk):
            vals = []
            for r in rows[i:i + chunk]:
                vals.append("(" + ",".join("NULL" if v is None else "'" + esc(v) + "'" for v in r) + ")")
            col_list = cols if isinstance(cols, (list, tuple)) else cols.split(",")
            lines.append(f"INSERT INTO {table} ({','.join(col_list)}) VALUES\n" + ",\n".join(vals) + ";")
        return "\n".join(lines)

    schema = "polaris_service"
    sql = [
        "-- 2026-12 服务台结单数据补录（12/05~12/29），幂等：先删固定 ID 段再插",
        "-- 由 deploy/seed/gen_dec2026_service.py 生成；接单人仅限服务台 5 部门 12 名专员",
        f"DELETE FROM {schema}.svc_satisfaction WHERE id BETWEEN {SAT_SEG[0]} AND {SAT_SEG[1]};",
        f"DELETE FROM {schema}.svc_ticket_log WHERE id BETWEEN {LOG_SEG[0]} AND {LOG_SEG[1]};",
        f"DELETE FROM {schema}.svc_ticket WHERE id BETWEEN {TICKET_SEG[0]} AND {TICKET_SEG[1]};",
        batch_insert(
            f"{schema}.svc_ticket",
            "id,no,title,category,item_code,item_name,kind,urgency,description,file_ids,"
            "applicant_id,applicant_name,dept_name,org_code,handler_name,status,source_no,"
            "expect_date,created_at,updated_at,deleted",
            ticket_rows,
        ),
        batch_insert(
            f"{schema}.svc_ticket_log",
            "id,ticket_id,action,operator_name,note,file_ids,org_code,created_at,updated_at,deleted",
            log_rows,
        ),
        batch_insert(
            f"{schema}.svc_satisfaction",
            "id,ticket_id,score,comment,tags,rater_name,org_code,created_at,updated_at,deleted",
            sat_rows,
        ),
    ]
    OUT_SQL.parent.mkdir(parents=True, exist_ok=True)
    OUT_SQL.write_text("\n".join(sql) + "\n", encoding="utf-8")

    result = {
        "tickets": len(ticket_rows),
        "logs": len(log_rows),
        "satisfactions": len(sat_rows),
        "days": len(days),
        "applicants": len(applicant_counter),
        "items": len(item_counter),
        "categories": dict(category_counter),
        "handler_load": dict(sorted(load.items(), key=lambda x: -x[1])),
        "top_applicants": applicant_counter.most_common(10),
        "id_segments": {"ticket": TICKET_SEG, "log": LOG_SEG, "satisfaction": SAT_SEG},
    }
    OUT_JSON.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
