#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
回填论坛经验流水 forum.forum_experience_log（在 106 服务器执行）。

口径：
- 只处理当前 experience > 0 的会员。
- 按该会员的发帖(+20)/评论(+5)行为，取 created_at 倒序逐条记账，累计到当前经验为止；
  历史规则调整过，按规则全量重算会偏高，因此够数即停，保证明细合计 == 当前 experience。
- 若全部行为计入仍不足当前经验，补一行 rule_key='MAKEUP' 差额，保证合计不低于当前经验。
- 幂等：重跑前先 DELETE rule_key IN ('MIGRATE','MAKEUP') 的历史回填行；实时 grant() 写的 POST/COMMENT 行不动。
- ID 用雪花风格固定段（本脚本专用），不与实际业务 ID 冲突。

用法：
  python3 gen_forum_experience_log.py            # 生成并执行回填
  python3 gen_forum_experience_log.py --dry-run  # 只打印统计，不写库
"""
import argparse
import subprocess
import sys

MYSQL = ["docker", "exec", "-i", "blob-mysql", "sh", "-c",
         'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD" -N -B']

# 本脚本专用 ID 段：与 forum 现有雪花 ID 不重叠。每段会员最多 512 条流水。
ID_BASE = 7400000000000000000
PER_MEMBER = 512
POST_EXP = 20
COMMENT_EXP = 5
MIGRATE = "MIGRATE"
MAKEUP = "MAKEUP"


def sql(query: str) -> str:
    p = subprocess.run(MYSQL, input=query.encode("utf-8"), stdout=subprocess.PIPE,
                       stderr=subprocess.PIPE)
    if p.returncode != 0:
        raise RuntimeError(p.stderr.decode("utf-8", "replace"))
    return p.stdout.decode("utf-8", "replace")


def q(s: str) -> str:
    return s.replace("\\", "\\\\").replace("'", "''")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    # 会员当前经验
    rows = sql(
        "SELECT account_id, experience FROM forum.forum_member WHERE experience>0 ORDER BY account_id"
    ).strip().splitlines()
    members = []
    for line in rows:
        if not line.strip():
            continue
        aid, exp = line.split("\t")[:2]
        members.append((int(aid), int(exp)))
    if not members:
        print("没有经验>0的会员，退出")
        return

    # 全部行为（帖子+评论），按账号分组、时间倒序
    acts = sql(
        "SELECT author_account_id AS aid,'POST' AS kind,CAST(id AS CHAR) AS bid,"
        "DATE_FORMAT(created_at,'%Y-%m-%d %H:%i:%s') AS ts FROM forum.forum_thread WHERE deleted=0 "
        "UNION ALL "
        "SELECT author_account_id AS aid,'COMMENT',CAST(id AS CHAR),"
        "DATE_FORMAT(created_at,'%Y-%m-%d %H:%i:%s') FROM forum.forum_comment WHERE deleted=0 "
        "ORDER BY aid,ts DESC,bid DESC"
    ).strip().splitlines()
    by_account = {}
    for line in acts:
        if not line.strip():
            continue
        aid, kind, biz, created = line.split("\t")[:4]
        by_account.setdefault(int(aid), []).append((kind, int(biz), created))

    inserts = []
    total_rows = 0
    stat_short = 0
    stat_makeup = 0
    for idx, (aid, target) in enumerate(members):
        base = ID_BASE + idx * PER_MEMBER
        remain = target
        seq = 0
        # 先删该会员的历史回填行（幂等，即便表为空也安全）
        inserts.append(f"DELETE FROM forum.forum_experience_log WHERE account_id={aid} AND rule_key IN ('MIGRATE','MAKEUP');")
        for kind, biz, created in by_account.get(aid, []):
            if remain <= 0:
                break
            unit = POST_EXP if kind == "POST" else COMMENT_EXP
            give = unit if remain >= unit else remain
            if give <= 0:
                break
            rule = MIGRATE if give == unit else MAKEUP  # 被截断的尾数按补差标记
            remark = ("历史回填-发布内容" if kind == "POST" else "历史回填-回复评论")
            if rule == MAKEUP:
                remark += "(尾差)"
            created_sql = f"'{q(created)}'" if created and created != "NULL" else "NOW()"
            inserts.append(
                f"INSERT INTO forum.forum_experience_log(id,account_id,rule_key,experience,biz_id,remark,created_at) "
                f"VALUES({base+seq},{aid},'{rule}',{give},'{biz}','{q(remark)}',{created_sql});"
            )
            seq += 1
            remain -= give
        if remain > 0:
            stat_short += 1
            inserts.append(
                f"INSERT INTO forum.forum_experience_log(id,account_id,rule_key,experience,biz_id,remark,created_at) "
                f"VALUES({base+seq},{aid},'{MAKEUP}',{remain},'','历史经验补录',NOW());"
            )
            seq += 1
        total_rows += seq

    print(f"会员数={len(members)} 生成流水行={total_rows} 行为不足需补差会员数={stat_short}")
    print(f"ID段={ID_BASE}~{ID_BASE+len(members)*PER_MEMBER-1}")

    if args.dry_run:
        print("--dry-run：不写库")
        return

    # 一次性事务执行
    payload = "SET autocommit=0;\nSTART TRANSACTION;\n" + "\n".join(inserts) + "\nCOMMIT;\n"
    p = subprocess.run(MYSQL, input=payload.encode("utf-8"), stdout=subprocess.PIPE,
                       stderr=subprocess.PIPE)
    if p.returncode != 0:
        print("回填失败：", p.stderr.decode("utf-8", "replace"), file=sys.stderr)
        sys.exit(1)
    # 校验：每个会员流水合计 == 当前经验
    chk = sql(
        "SELECT COUNT(*) FROM ("
        " SELECT m.account_id FROM forum.forum_member m"
        " JOIN (SELECT account_id,SUM(experience) s FROM forum.forum_experience_log GROUP BY account_id) l"
        "   ON l.account_id=m.account_id AND l.s<>m.experience"
        ") x"
    ).strip()
    print(f"回填完成。合计不一致会员数={chk}")


if __name__ == "__main__":
    main()
