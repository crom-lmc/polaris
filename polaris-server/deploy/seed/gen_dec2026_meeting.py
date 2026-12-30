#!/usr/bin/env python3
"""生成 2026-12 北京地区会议室预约数据（北京员工 + 北京会议室，覆盖签到/释放/爽约）。

频次参考 2026-11 北京员工约北京会议室的真实口径（282 条 / 20 天 ≈ 14 条/工作日），
严格校验：creator 城市 = 北京（EHR 二级单位 XC00010002 子树）、room 属于北京楼宇、
同房间时段与线上已有预约无重叠、同一员工每天最多 1 场。
产出 SQL：deploy/sql/331-dec2026-beijing-meeting-bookings.sql（固定 ID 段，先删后插，幂等）。
"""
import json
import random
import subprocess
import sys
from datetime import date, datetime, timedelta
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]  # polaris-server
SQL_OUT = ROOT / "deploy/sql/331-dec2026-beijing-meeting-bookings.sql"
SSH = "polaris_106"
Q = "/tmp/q.sh"
BJ_ORG_PATH = "%2116787732984344578%"
ID_BASE = 3300000000000000001
ATTENDEE_ID_BASE = 3300000000001000001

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


def main():
    random.seed(20261229)

    # 1. 北京在职员工（EHR 二级单位 XC00010002 子树，有 SSO 账号）
    emps = query(
        "SELECT e.account_id,e.name,e.org_code FROM ehr.ehr_employee e "
        f"WHERE e.deleted=0 AND e.status<>60 AND e.account_id IS NOT NULL "
        f"AND EXISTS (SELECT 1 FROM ehr.ehr_org_node o WHERE o.id=e.org_id AND o.path LIKE '{BJ_ORG_PATH}') "
        "ORDER BY e.account_id"
    )
    employees = [{"id": int(a), "name": b, "org": c} for a, b, c in emps]
    if len(employees) < 30:
        raise RuntimeError(f"北京员工不足：{len(employees)}")

    # 2. 北京楼宇下可用会议室
    rooms = query(
        "SELECT r.id,r.max_capacity FROM polaris_meetingroom.meeting_room r "
        "JOIN polaris_meetingroom.meeting_floor f ON f.id=r.floor_id "
        "WHERE f.building_id=2125606730555392002 AND r.deleted=0 AND f.deleted=0 "
        "AND r.status='可用' ORDER BY r.id"
    )
    room_list = [{"id": int(a), "cap": int(b)} for a, b in rooms]
    if len(room_list) < 10:
        raise RuntimeError(f"北京会议室不足：{len(room_list)}")

    # 3. 12 月已有预约（同房间避让）
    existing = query(
        "SELECT room_id,start_time,end_time FROM polaris_meetingroom.meeting_booking "
        "WHERE start_time>='2026-12-01' AND start_time<'2027-01-01' AND deleted=0"
    )
    busy = {}
    for rid, st, et in existing:
        busy.setdefault(int(rid), []).append((st, et))

    def overlaps(room_id, st: datetime, et: datetime):
        s, e = st.strftime("%Y-%m-%d %H:%M:%S"), et.strftime("%Y-%m-%d %H:%M:%S")
        for bs, be in busy.get(room_id, []):
            if s < be and bs < e:
                return True
        return False

    # 4. 排程：12/1~12/29 工作日，参考 11 月约 14 场/工作日
    days = []
    d = date(2026, 12, 1)
    while d <= date(2026, 12, 29):
        if d.weekday() < 5:
            days.append(d)
        d += timedelta(days=1)

    normal_starts = [540, 570, 600, 630, 840, 870, 900]  # 09:00..10:30, 14:00..15:00
    abnormal_starts = [990, 1020]  # 16:30, 17:00
    normal_durs = [60, 90, 120, 150]
    slots = []
    seq = 0
    for day in days:
        pool = employees[:]
        random.shuffle(pool)
        cursor = 0
        used_rooms = set()
        room_order = room_list[:]
        random.shuffle(room_order)

        # 正常会议 12~14 场
        n_normal = random.randint(12, 14)
        for _ in range(n_normal):
            if cursor >= len(pool):
                break
            emp = pool[cursor]
            cursor += 1
            for room in room_order:
                if room["id"] in used_rooms:
                    continue
                sm = random.choice(normal_starts)
                em = sm + random.choice(normal_durs)
                st = datetime.combine(day, datetime.min.time()) + timedelta(minutes=sm)
                et = datetime.combine(day, datetime.min.time()) + timedelta(minutes=em)
                if et.hour > 17 or (et.hour == 17 and et.minute > 30):
                    continue
                if overlaps(room["id"], st, et):
                    continue
                used_rooms.add(room["id"])
                busy.setdefault(room["id"], []).append(
                    (st.strftime("%Y-%m-%d %H:%M:%S"), et.strftime("%Y-%m-%d %H:%M:%S"))
                )
                slots.append({
                    "day": day, "room": room, "emp": emp, "start": st, "end": et,
                    "kind": "normal", "seq": seq,
                })
                seq += 1
                break

        # 12/29 当天 2 场进行中的已签到会议（17:00-18:30，当前 17:40）
        if day == date(2026, 12, 29):
            for _ in range(2):
                if cursor >= len(pool):
                    break
                emp = pool[cursor]
                cursor += 1
                st = datetime.combine(day, datetime.min.time()) + timedelta(minutes=1020)
                et = datetime.combine(day, datetime.min.time()) + timedelta(minutes=1110)
                for room in room_order:
                    if overlaps(room["id"], st, et):
                        continue
                    busy.setdefault(room["id"], []).append(
                        (st.strftime("%Y-%m-%d %H:%M:%S"), et.strftime("%Y-%m-%d %H:%M:%S"))
                    )
                    slots.append({
                        "day": day, "room": room, "emp": emp, "start": st, "end": et,
                        "kind": "ongoing", "seq": seq,
                    })
                    seq += 1
                    break

        # 异常会议 2~3 场（爽约 / 释放 / 取消），时段独立
        for _ in range(random.randint(2, 3)):
            if cursor >= len(pool):
                break
            emp = pool[cursor]
            cursor += 1
            for room in room_order:
                sm = random.choice(abnormal_starts)
                em = sm + 60
                st = datetime.combine(day, datetime.min.time()) + timedelta(minutes=sm)
                et = datetime.combine(day, datetime.min.time()) + timedelta(minutes=em)
                if overlaps(room["id"], st, et):
                    continue
                busy.setdefault(room["id"], []).append(
                    (st.strftime("%Y-%m-%d %H:%M:%S"), et.strftime("%Y-%m-%d %H:%M:%S"))
                )
                slots.append({
                    "day": day, "room": room, "emp": emp, "start": st, "end": et,
                    "kind": "abnormal", "seq": seq,
                })
                seq += 1
                break

    if len(slots) < 240:
        raise RuntimeError(f"生成场次过少：{len(slots)}")

    # 5. 状态分配：覆盖签到（COMPLETED/CHECKED_IN + checkin_at）、释放（MANUAL）、爽约（NO_SHOW）、取消
    now = datetime(2026, 12, 29, 17, 40, 0)
    for s in slots:
        if s["kind"] == "ongoing":
            s["status"], s["reason"] = "CHECKED_IN", ""
        elif s["kind"] == "normal":
            s["status"], s["reason"] = "COMPLETED", ""
    abnormal_slots = [s for s in slots if s["kind"] == "abnormal"]
    random.shuffle(abnormal_slots)

    # 异常池：爽约 NO_SHOW 50%、主动释放 MANUAL 25%、取消 USER_CANCEL 25%
    abnormal_count = len(abnormal_slots)
    n_noshow = round(abnormal_count * 0.50)
    n_manual = round(abnormal_count * 0.25)
    statuses = (
        [("RELEASED", "NO_SHOW")] * n_noshow
        + [("RELEASED", "MANUAL")] * n_manual
        + [("CANCELLED", "USER_CANCEL")] * (abnormal_count - n_noshow - n_manual)
    )
    random.shuffle(statuses)
    for s, (stt, reason) in zip(abnormal_slots, statuses):
        s["status"], s["reason"] = stt, reason

    # 6. 输出 SQL
    bookings = []
    attendees = []
    no_seq = 0
    for s in sorted(slots, key=lambda x: (x["day"], x["start"], x["room"]["id"])):
        no_seq += 1
        bid = ID_BASE + s["seq"]
        st, et = s["start"], s["end"]
        day_s = s["day"].strftime("%Y%m%d")
        booking_no = f"MT-{day_s}-{no_seq:06d}"
        cap = s["room"]["cap"]
        attendee_count = min(random.randint(2, 6), cap)
        created = st - timedelta(days=random.randint(1, 6), minutes=random.randint(0, 300))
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
        title = random.choice(TITLES)
        bookings.append(
            "(" + ",".join([
                str(bid), sql_str(booking_no), str(s["room"]["id"]), sql_str(title),
                sql_str(st.strftime("%Y-%m-%d %H:%M:%S")),
                sql_str(et.strftime("%Y-%m-%d %H:%M:%S")),
                str(attendee_count), sql_str(s["status"]), checkin_s, sql_str(s["reason"]),
                sql_str("北京"), str(s["emp"]["id"]), sql_str(s["emp"]["org"]),
                sql_str(""), sql_str(created.strftime("%Y-%m-%d %H:%M:%S")),
                sql_str(updated.strftime("%Y-%m-%d %H:%M:%S")), "0",
            ]) + ")"
        )
        # 约 1/3 场次补参会人明细，全部取北京员工，避免地区错配
        if random.random() < 0.35:
            peers = [e for e in employees if e["id"] != s["emp"]["id"]]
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
        "-- 331 生成 2026-12 北京地区会议室预约记录",
        "-- 口径：北京员工（EHR 二级单位 XC00010002 子树）预约北京楼宇会议室，",
        "--       频次参考 11 月北京员工 282 条 / 20 个工作日 ≈ 14 条/日；",
        "--       覆盖签到（COMPLETED/CHECKED_IN + checkin_at）、主动释放",
        "--       （RELEASED/MANUAL）、爽约（RELEASED/NO_SHOW）、取消（CANCELLED）。",
        "-- 幂等：固定 ID 段先删后插，不触碰线上已有 12 月预约。",
        "-- 由 deploy/seed/gen_dec2026_meeting.py 生成，纯数据变更无需重启服务。",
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

    # 统计摘要
    from collections import Counter
    cnt = Counter((s["status"], s["reason"]) for s in slots)
    print(f"employees={len(employees)} rooms={len(room_list)} days={len(days)}")
    print(f"bookings={len(bookings)} attendees={len(attendees)}")
    for k, v in sorted(cnt.items(), key=lambda x: -x[1]):
        print(f"  {k[0]}/{k[1] or '-'}: {v}")
    print(f"SQL -> {SQL_OUT}")


if __name__ == "__main__":
    main()
