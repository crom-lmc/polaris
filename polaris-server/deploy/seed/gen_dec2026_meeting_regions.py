#!/usr/bin/env python3
"""生成 2026-12 西安 / 上海 / 广州会议室预约数据（员工城市 = 会议室所在城市）。

补充 331（北京）之后剩余的 3 个城市，频次参考 2026-11 各城市「本地员工约本地会议室」
真实量级：西安 540 / 上海 184 / 广州 162，统一分散到 12/1~12/29 的 21 个工作日。
覆盖签到（COMPLETED/CHECKED_IN + checkin_at）、主动释放（RELEASED/MANUAL）、
爽约（RELEASED/NO_SHOW）、取消（CANCELLED/USER_CANCEL）；同房间时段 0 冲突，
每人每天最多 1 场，参会人明细仅取同城员工。

产出 SQL：deploy/sql/334-dec2026-region-meeting-bookings.sql（固定 ID 段，先删后插，幂等）。
"""
import json
import random
import subprocess
from collections import Counter, defaultdict
from datetime import date, datetime, timedelta
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]  # polaris-server
SQL_OUT = ROOT / "deploy/sql/334-dec2026-region-meeting-bookings.sql"
SSH = "polaris_106"
Q = "/tmp/q.sh"
ID_BASE = 3400000000000000001
ATTENDEE_ID_BASE = 3400000000001000001

# EHR 二级单位 path 片段 -> 城市（与 LeaveCityPolicyServiceImpl.cityOf 口径一致）
CITY_ORG_PATHS = {
    "西安": [
        "%2116787732028043266%", "%2116787733236002819%", "%2117594242719113217%",
        "%2118304758223499265%", "%2900000000000000001%", "%2900000000000000011%",
        "%2910000000000000006%",
    ],
    "上海": ["%2117997570036772865%"],
    "广州": ["%2117997702895546370%"],
}
BUILDINGS = {
    "西安": 2125606374932938753,
    "上海": 2125606942241914881,
    "广州": 2125606799031599105,
}
# 11 月本地员工约本地会议室总量，12 月扣除已有本地量后补齐
TARGET = {"西安": 540, "上海": 184, "广州": 162}

TITLES = [
    "项目周会", "需求评审", "技术方案讨论", "月度复盘", "跨部门协作会",
    "迭代规划", "设计评审", "客户沟通", "工作总结", "架构讨论",
    "站会", "OKR 复盘", "故障复盘", "接口联调", "数据迁移讨论",
    "团队建设讨论", "新人培训", "风险评审", "上线评审", "代码评审",
    "安全合规评审", "头脑风暴", "一对一沟通", "技术分享", "售前技术支持",
    "OKR 对齐", "季度规划", "产品需求沟通", "预算评审", "流程优化讨论",
]


def query(sql: str):
    out = subprocess.check_output(
        ["ssh", SSH, f"{Q} \"{sql}\""], text=True, encoding="utf-8"
    )
    return [line.split("\t") for line in out.strip().splitlines() if line.strip()]


def sql_str(s: str) -> str:
    return "'" + s.replace("\\", "\\\\").replace("'", "''") + "'"


def city_where(city: str) -> str:
    return " OR ".join(f"o.path LIKE '{p}'" for p in CITY_ORG_PATHS[city])


def main():
    random.seed(20261230)

    # 1. 各城市员工（在职、有有效 SSO 账号）
    employees = {}
    rooms = {}
    for city in CITY_ORG_PATHS:
        rows = query(
            "SELECT e.account_id,e.name,e.org_code FROM ehr.ehr_employee e "
            "JOIN ehr.ehr_org_node o ON o.id=e.org_id "
            "WHERE e.deleted=0 AND e.status<>60 AND e.account_id IS NOT NULL "
            f"AND ({city_where(city)}) "
            "AND EXISTS (SELECT 1 FROM sso_ms.sso_account a WHERE a.id=e.account_id AND a.deleted=0) "
            "ORDER BY e.account_id"
        )
        employees[city] = [{"id": int(a), "name": b, "org": c} for a, b, c in rows]
        rrows = query(
            "SELECT r.id,r.max_capacity FROM polaris_meetingroom.meeting_room r "
            "JOIN polaris_meetingroom.meeting_floor f ON f.id=r.floor_id "
            f"WHERE f.building_id={BUILDINGS[city]} AND r.deleted=0 AND f.deleted=0 "
            "AND r.status='可用' ORDER BY r.id"
        )
        rooms[city] = [{"id": int(a), "cap": int(b)} for a, b in rrows]
        if not employees[city] or not rooms[city]:
            raise RuntimeError(f"{city} 员工或会议室不足")
        print(f"{city}: employees={len(employees[city])} rooms={len(rooms[city])}")

    # 2. 12 月已有预约（含 331 北京），按房间避让 + 单号流水避开
    existing = query(
        "SELECT room_id,start_time,end_time FROM polaris_meetingroom.meeting_booking "
        "WHERE start_time>='2026-12-01' AND start_time<'2027-01-01' AND deleted=0"
    )
    busy = defaultdict(list)
    for rid, st, et in existing:
        busy[int(rid)].append((st, et))

    nos = query(
        "SELECT booking_no FROM polaris_meetingroom.meeting_booking "
        "WHERE start_time>='2026-12-01' AND start_time<'2027-01-01'"
    )
    no_seq = defaultdict(int)
    for (no,) in nos:
        parts = no.rsplit("-", 1)
        if len(parts) == 2 and parts[1].isdigit():
            no_seq[parts[0]] = max(no_seq[parts[0]], int(parts[1]))

    def overlaps(room_id, st: datetime, et: datetime):
        s, e = st.strftime("%Y-%m-%d %H:%M:%S"), et.strftime("%Y-%m-%d %H:%M:%S")
        for bs, be in busy.get(room_id, []):
            if s < be and bs < e:
                return True
        return False

    # 3. 12/1~12/29 工作日
    days = []
    d = date(2026, 12, 1)
    while d <= date(2026, 12, 29):
        if d.weekday() < 5:
            days.append(d)
        d += timedelta(days=1)

    # 4. 按城市排程，目标量按 11 月均匀铺到 21 个工作日
    normal_starts = [540, 570, 600, 630, 840, 870, 900]
    abnormal_starts = [990, 1020]
    normal_durs = [60, 90, 120]
    slots = []
    seq = 0
    for city, target in TARGET.items():
        emps = employees[city]
        rlist = rooms[city]
        per_day = round(target / len(days))
        for day in days:
            pool = emps[:]
            random.shuffle(pool)
            cursor = 0
            room_order = rlist[:]
            random.shuffle(room_order)
            made = 0
            attempts = 0
            while made < per_day and cursor < len(pool) and attempts < per_day * 12:
                attempts += 1
                emp = pool[cursor]
                cursor += 1
                is_abnormal = (made >= round(per_day * 0.75))
                starts = abnormal_starts if is_abnormal else normal_starts
                for room in room_order:
                    sm = random.choice(starts)
                    em = sm + (60 if is_abnormal else random.choice(normal_durs))
                    st = datetime.combine(day, datetime.min.time()) + timedelta(minutes=sm)
                    et = datetime.combine(day, datetime.min.time()) + timedelta(minutes=em)
                    if et.hour > 18 or (et.hour == 18 and et.minute > 0):
                        continue
                    if overlaps(room["id"], st, et):
                        continue
                    busy[room["id"]].append((
                        st.strftime("%Y-%m-%d %H:%M:%S"), et.strftime("%Y-%m-%d %H:%M:%S")
                    ))
                    slots.append({
                        "city": city, "day": day, "room": room, "emp": emp,
                        "start": st, "end": et, "abnormal": is_abnormal, "seq": seq,
                    })
                    seq += 1
                    made += 1
                    break

    if len(slots) < 700:
        raise RuntimeError(f"生成场次过少：{len(slots)}")

    # 5. 状态分配：签到 / 释放 / 爽约 / 取消，比例贴近 11 月各城市
    for s in slots:
        if not s["abnormal"]:
            s["status"], s["reason"] = "COMPLETED", ""
    abnormal = [s for s in slots if s["abnormal"]]
    random.shuffle(abnormal)
    n = len(abnormal)
    n_noshow = round(n * 0.68)
    n_manual = round(n * 0.18)
    statuses = (
        [("RELEASED", "NO_SHOW")] * n_noshow
        + [("RELEASED", "MANUAL")] * n_manual
        + [("CANCELLED", "USER_CANCEL")] * (n - n_noshow - n_manual)
    )
    random.shuffle(statuses)
    for s, (stt, reason) in zip(abnormal, statuses):
        s["status"], s["reason"] = stt, reason

    now = datetime(2026, 12, 29, 17, 40, 0)
    bookings, attendees = [], []
    for s in sorted(slots, key=lambda x: (x["day"], x["start"], x["room"]["id"])):
        bid = ID_BASE + s["seq"]
        st, et = s["start"], s["end"]
        day_key = "MT-" + s["day"].strftime("%Y%m%d")
        no_seq[day_key] += 1
        booking_no = f"{day_key}-{no_seq[day_key]:06d}"
        cap = s["room"]["cap"]
        attendee_count = min(random.randint(2, 6), cap)
        created = st - timedelta(days=random.randint(1, 6), minutes=random.randint(0, 300))
        if created < datetime(2026, 11, 25):
            created = st - timedelta(hours=4)
        if created > now:
            created = st - timedelta(hours=2)
        if s["status"] in ("COMPLETED", "CHECKED_IN"):
            checkin = st + timedelta(minutes=random.randint(1, 12))
            checkin_s = sql_str(checkin.strftime("%Y-%m-%d %H:%M:%S"))
            updated = et
        elif s["reason"] == "NO_SHOW":
            checkin_s = "NULL"
            updated = st + timedelta(minutes=16)
        else:
            checkin_s = "NULL"
            updated = min(created + timedelta(hours=1), st)
        bookings.append(
            "(" + ",".join([
                str(bid), sql_str(booking_no), str(s["room"]["id"]),
                sql_str(random.choice(TITLES)),
                sql_str(st.strftime("%Y-%m-%d %H:%M:%S")),
                sql_str(et.strftime("%Y-%m-%d %H:%M:%S")),
                str(attendee_count), sql_str(s["status"]), checkin_s, sql_str(s["reason"]),
                sql_str(s["city"]), str(s["emp"]["id"]), sql_str(s["emp"]["org"]),
                sql_str(""), sql_str(created.strftime("%Y-%m-%d %H:%M:%S")),
                sql_str(updated.strftime("%Y-%m-%d %H:%M:%S")), "0",
            ]) + ")"
        )
        # 约 30% 场次补同城参会人明细
        if random.random() < 0.30:
            peers = [e for e in employees[s["city"]] if e["id"] != s["emp"]["id"]]
            for j, peer in enumerate(random.sample(peers, min(2, len(peers)))):
                aid = ATTENDEE_ID_BASE + s["seq"] * 10 + j
                attendees.append(
                    "(" + ",".join([
                        str(aid), str(bid), str(peer["id"]), sql_str(peer["org"]),
                        sql_str("INVITED"), "1",
                        sql_str(created.strftime("%Y-%m-%d %H:%M:%S")),
                        sql_str(created.strftime("%Y-%m-%d %H:%M:%S")), "0",
                    ]) + ")"
                )

    lines = [
        "-- ============================================================",
        "-- 334 生成 2026-12 西安 / 上海 / 广州会议室预约记录",
        "-- 口径：员工所在城市 = 会议室所在城市（EHR 二级单位 city 与楼宇 city 一致），",
        "--       量级参考 11 月本地员工约本地会议室：西安 540 / 上海 184 / 广州 162，",
        "--       分散到 12/1~12/29 的 21 个工作日；覆盖签到、主动释放、爽约、取消。",
        "-- 幂等：固定 ID 段先删后插，不触碰线上已有 12 月预约（含 331 北京）。",
        "-- 由 deploy/seed/gen_dec2026_meeting_regions.py 生成，纯数据变更无需重启服务。",
        "-- ============================================================",
        "SET NAMES utf8mb4;",
        f"DELETE FROM polaris_meetingroom.meeting_booking_attendee WHERE id BETWEEN {ATTENDEE_ID_BASE} AND {ATTENDEE_ID_BASE + 99999};",
        f"DELETE FROM polaris_meetingroom.meeting_booking WHERE id BETWEEN {ID_BASE} AND {ID_BASE + 9999};",
        "INSERT INTO polaris_meetingroom.meeting_booking "
        "(`id`,`booking_no`,`room_id`,`title`,`start_time`,`end_time`,`attendee_count`,"
        "`status`,`checkin_at`,`release_reason`,`city`,`creator_id`,`org_code`,`remark`,`created_at`,`updated_at`,`deleted`) VALUES",
        ",\n".join(bookings) + ";",
        "INSERT INTO polaris_meetingroom.meeting_booking_attendee "
        "(`id`,`booking_id`,`account_id`,`org_code`,`status`,`notified`,`created_at`,`updated_at`,`deleted`) VALUES",
        ",\n".join(attendees) + ";",
        "",
    ]
    SQL_OUT.write_text("\n".join(lines), encoding="utf-8")

    print(f"bookings={len(bookings)} attendees={len(attendees)}")
    print("by city:", dict(Counter(s["city"] for s in slots)))
    print("by status:", dict(Counter((s["status"], s["reason"] or "-") for s in slots)))
    print(f"SQL -> {SQL_OUT}")


if __name__ == "__main__":
    main()
