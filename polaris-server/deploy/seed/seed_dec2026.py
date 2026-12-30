# -*- coding: utf-8 -*-
"""2026-12 门户文章与论坛数据生成（走真实业务接口 + 时间线/互动记录回填）。

用法：
  seed_dec2026.py portal   # 20 篇门户文章 + 审批 + 点赞浏览记录
  seed_dec2026.py forum    # 120 篇论坛帖子 + 评论 + 点赞 + 积分经验 + 浏览明细
"""
import json
import random
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
from collections import defaultdict
from datetime import datetime, timedelta
from pathlib import Path

BASE = 'https://polaris-sso.laimengchao.site'
CONTENT_FILE = Path(__file__).with_name('dec2026_content.json')
LOG_FILE = Path(__file__).with_name('dec2026_seed_result.json')
PASSWORD = 'G#191975'
FORUM_APP_ID = '2117000000000000001'
START_MARK = datetime(2026, 12, 29, 17, 10, 0)


def _open(req):
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.loads(r.read().decode('utf-8'))
        except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
            if attempt == 3:
                raise
            time.sleep(1 + attempt * 2)


def post(path, body, token=None):
    data = json.dumps(body, ensure_ascii=False).encode('utf-8')
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    return _open(urllib.request.Request(BASE + path, data=data, headers=headers, method='POST'))


def get(path, token=None):
    headers = {}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    return _open(urllib.request.Request(BASE + path, headers=headers, method='GET'))


def db(sql):
    out = subprocess.check_output(
        ['ssh', '-o', 'BatchMode=yes', '-o', 'ConnectTimeout=10', 'polaris_106', '/tmp/q.sh ' + _q(sql)],
        text=True)
    return [line.split('\t') for line in out.strip().splitlines() if line.strip()]


def db_file(sql_text):
    local = Path(__file__).with_name('_tmp_seed.sql')
    local.write_text(sql_text, encoding='utf-8')
    subprocess.check_call(['scp', '-o', 'BatchMode=yes', str(local), 'polaris_106:/tmp/_tmp_seed.sql'])
    with local.open('rb') as f:
        subprocess.check_call(['ssh', '-o', 'BatchMode=yes', '-o', 'ConnectTimeout=10',
                               'polaris_106', '/tmp/qfile.sh'], stdin=f)
    local.unlink(missing_ok=True)


def _q(s):
    import shlex
    return shlex.quote(s)


def q(s):
    return "'" + str(s).replace('\\', '\\\\').replace("'", "\\'") + "'"


def login(username, password=PASSWORD):
    r = post('/api/auth/login', {'username': username, 'password': password})
    if r.get('code') != 0:
        raise RuntimeError(f'login failed {username}: {r.get("message")}')
    return r['data']['accessToken']


class TokenCache:
    def __init__(self):
        self.tokens = {}

    def app_token(self, username, app):
        key = (username, app)
        if key not in self.tokens:
            t = login(username)
            r = post('/api/auth/oauth/scope-exchange', {'targetApp': app}, t)
            if not r.get('access_token'):
                raise RuntimeError(f'scope-exchange failed {username} {app}: {r}')
            self.tokens[key] = r['access_token']
        return self.tokens[key]


def fmt(dt):
    return dt.strftime('%Y-%m-%d %H:%M:%S')


def rand_time(day, lo=(9, 0), hi=(18, 30)):
    a = day.replace(hour=lo[0], minute=lo[1], second=0, microsecond=0)
    b = day.replace(hour=hi[0], minute=hi[1], second=0, microsecond=0)
    return a + timedelta(seconds=random.randrange(0, int((b - a).total_seconds())))


# ---------------- 门户 ----------------
PORTAL_AUTHORS = ['sujingchao', 'yuleiyan', 'tangfangyan', 'hexiujun', 'jiangjunchao', 'wanghaoran']
PORTAL_DAYS = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 13, 15, 16, 18, 20, 22, 24, 26, 28]


def run_portal():
    data = json.loads(CONTENT_FILE.read_text(encoding='utf-8'))['portal']
    cache = TokenCache()
    # 清理探针文章及其审批痕迹
    db_file("""
DELETE FROM cms.cms_article_version WHERE article_id=3000000000000000130;
DELETE FROM cms.cms_article WHERE id=3000000000000000130;
DELETE FROM settings.appr_callback WHERE instance_id=2137837187282567169;
DELETE FROM settings.appr_action WHERE instance_id=2137837187282567169;
DELETE FROM settings.appr_task WHERE instance_id=2137837187282567169;
DELETE FROM settings.appr_instance WHERE id=2137837187282567169;
""")
    results = []
    for i, item in enumerate(data):
        author = PORTAL_AUTHORS[i % len(PORTAL_AUTHORS)]
        ct = cache.app_token(author, 'cms')
        day = datetime(2026, 12, PORTAL_DAYS[i])
        pub_dt = rand_time(day, (9, 10), (16, 40))
        r = post('/api/cms/articles', {
            'title': item['title'], 'summary': item['summary'],
            'content': item['content'], 'categoryId': item['categoryId'],
        }, ct)
        if r.get('code') != 0:
            raise RuntimeError(f'create article failed: {r}')
        aid = int(r['data']['id'])
        sr = post(f'/api/cms/articles/{aid}/submit', {'note': '按内容发布流程提交审核'}, ct)
        if sr.get('code') != 0:
            raise RuntimeError(f'submit failed {aid}: {sr}')
        # 逐节点审批
        for _ in range(6):
            rows = db(f"SELECT id,approver_id FROM settings.appr_task WHERE instance_id="
                      f"(SELECT approval_instance_id FROM cms.cms_article WHERE id={aid}) "
                      f"AND status=0 ORDER BY step_seq")
            if not rows:
                break
            tid, approver_id = rows[0]
            acc = db(f"SELECT username FROM sso_ms.sso_account WHERE id={approver_id}")
            if not acc:
                raise RuntimeError(f'approver account missing {approver_id}')
            at = login(acc[0][0])
            ar = post(f'/api/accounts/approvals/tasks/{tid}/approve',
                      {'pass': True, 'note': '内容审核通过，同意发布'}, at)
            if ar.get('code') != 0:
                raise RuntimeError(f'approve failed {aid} {acc[0][0]}: {ar}')
        pr = post(f'/api/cms/articles/{aid}/publish', {}, ct)
        if pr.get('code') != 0:
            raise RuntimeError(f'publish failed {aid}: {pr}')
        inst = db(f"SELECT approval_instance_id FROM cms.cms_article WHERE id={aid}")
        results.append(dict(id=aid, author=author, categoryId=item['categoryId'],
                            title=item['title'], chars=item['chars'], pubDt=fmt(pub_dt),
                            instanceId=inst[0][0] if inst and inst[0][0] else 'NULL'))
        print(f'PORTAL {i+1}/20 {aid} {author} {fmt(pub_dt)} {item["chars"]}字', flush=True)

    # 回填 12 月发布日期与审批时间线
    lines = []
    for r in results:
        aid, pub, inst = r['id'], r['pubDt'], r['instanceId']
        d = pub[:10]
        audit = fmt(datetime.strptime(pub, '%Y-%m-%d %H:%M:%S') - timedelta(minutes=40))
        create = fmt(datetime.strptime(pub, '%Y-%m-%d %H:%M:%S') - timedelta(hours=3))
        lines.append(f"UPDATE cms.cms_article SET created_at='{create}', updated_at='{pub}', "
                     f"published_at='{pub}', audit_at='{audit}' WHERE id={aid};")
        lines.append(f"UPDATE cms.cms_article_version SET created_at='{create}' WHERE article_id={aid};")
        if inst != 'NULL':
            lines.append(f"UPDATE settings.appr_instance SET created_at='{create}', finished_at='{audit}' WHERE id={inst};")
            lines.append(f"UPDATE settings.appr_task SET created_at='{create}', acted_at='{audit}' WHERE instance_id={inst};")
            lines.append(f"UPDATE settings.appr_action SET created_at='{audit}' WHERE instance_id={inst};")
            lines.append(f"UPDATE settings.appr_callback SET created_at='{audit}' WHERE instance_id={inst};")
    db_file('\n'.join(lines))

    # 点赞与浏览记录（按不同员工账号分散）
    voters = [r[0] for r in db(
        "SELECT a.username FROM sso_ms.sso_account a JOIN sso_ms.sso_account_role ar ON ar.account_id=a.id "
        "JOIN sso_ms.sso_role_permission rp ON rp.role_id=ar.role_id "
        "JOIN sso_ms.sso_permission p ON p.id=rp.permission_id "
        "WHERE p.code='article:create' AND a.status=1 AND a.deleted=0 "
        "GROUP BY a.id,a.username ORDER BY a.id")]
    voters += [r[0] for r in db("SELECT username FROM sso_ms.sso_account WHERE status=1 AND deleted=0 AND username LIKE 'wang%' LIMIT 5")]
    voters = list(dict.fromkeys(voters))
    acc_ids = {r[1]: int(r[0]) for r in db("SELECT id,username FROM sso_ms.sso_account WHERE deleted=0")}
    like_rows, view_rows = [], []
    for idx, r in enumerate(results):
        pub = datetime.strptime(r['pubDt'], '%Y-%m-%d %H:%M:%S')
        end = min(datetime(2026, 12, 29, 16, 50), pub + timedelta(days=6))
        if end <= pub:
            end = pub + timedelta(hours=2)
        n_likes = random.randint(8, min(26, len(voters)))
        n_views = random.randint(45, 160)
        chosen = random.sample(voters, n_likes)
        span = max(60, int((end - pub).total_seconds()))
        for v in chosen:
            t = pub + timedelta(seconds=random.randrange(0, span))
            like_rows.append(f"({r['id']},{acc_ids[v]},'{fmt(t)}')")
        for k in range(n_views):
            v = random.choice(voters)
            t = pub + timedelta(seconds=random.randrange(0, max(60, int((end - pub).total_seconds()))))
            view_rows.append(f"({r['id']},{acc_ids[v]},'{fmt(t)}')")
        r['likes'] = n_likes
        r['views'] = n_views
    # 分批插入，避免单条 SQL 过大
    for start in range(0, len(like_rows), 100):
        db_file("INSERT IGNORE INTO cms.cms_article_like(article_id,account_id,created_at) VALUES\n" +
                ',\n'.join(like_rows[start:start + 100]) + ';')
    for start in range(0, len(view_rows), 200):
        db_file("INSERT INTO cms.cms_article_view(article_id,account_id,created_at) VALUES\n" +
                ',\n'.join(view_rows[start:start + 200]) + ';')
    upd = []
    for r in results:
        upd.append(f"UPDATE cms.cms_article SET likes_count={r['likes']}, views_count={r['views']} WHERE id={r['id']};")
    db_file('\n'.join(upd))
    LOG_FILE.write_text(json.dumps({'portal': results}, ensure_ascii=False, indent=1), encoding='utf-8')
    print('PORTAL DONE', len(results), 'likes', len(like_rows), 'views', len(view_rows), flush=True)


# ---------------- 论坛 ----------------
def run_forum():
    data = json.loads(CONTENT_FILE.read_text(encoding='utf-8'))['forum']
    cache = TokenCache()
    # 选 48 个已登录且是论坛成员的账号，补齐 forum 应用授权
    members = db("SELECT a.id,a.username,m.nickname FROM forum.forum_member m "
                 "JOIN sso_ms.sso_account a ON a.id=m.account_id "
                 "WHERE a.status=1 AND a.deleted=0 ORDER BY a.id LIMIT 70")
    # 先补齐论坛应用授权（按角色权限反推口径，成员本人即可在社区发帖）
    db_file("INSERT IGNORE INTO sso_ms.sso_account_app(account_id,app_id) VALUES\n" +
            ',\n'.join(f'({m[0]},{FORUM_APP_ID})' for m in members) + ';')
    authors = []
    for aid, username, nick in members:
        try:
            cache.app_token(username, 'forum')
            authors.append((int(aid), username, nick))
        except Exception as e:
            print('SKIP AUTHOR', username, str(e)[:120], flush=True)
            continue
        if len(authors) >= 48:
            break
    print('FORUM AUTHORS', len(authors), flush=True)
    if len(authors) < 20:
        raise RuntimeError('available forum authors too few')

    # 日期分布：12/1~12/29，每天 4 篇左右
    days = [datetime(2026, 12, d) for d in range(1, 30)]
    plan_days = []
    for i in range(120):
        plan_days.append(days[i % len(days)])

    # 支持断点续跑：已创建的帖子按标题对齐，避免重复发帖
    existing = db("SELECT id,title,author_account_id,author_name,views_count FROM forum.forum_thread "
                  "WHERE created_at>='2026-12-29 17:10:00' AND deleted=0 ORDER BY id")
    title_to_data = {x['title']: (i, x) for i, x in enumerate(data)}
    results = []
    seen_titles = set()
    for tid_s, title, acc_id_s, author_name, views_s in existing:
        if title not in title_to_data or title in seen_titles:
            continue
        i0, item = title_to_data[title]
        cc = db(f"SELECT COUNT(*) FROM forum.forum_comment WHERE thread_id={tid_s} AND deleted=0")
        lc = db(f"SELECT COUNT(*) FROM forum.forum_like WHERE target_type='thread' AND target_id={tid_s}")
        results.append(dict(id=int(tid_s), author=author_name, accountId=int(acc_id_s),
                            board=item['board'], boardName=item['boardName'], title=title,
                            chars=item['chars'], dt=None, comments=int(cc[0][0]) if cc else 0,
                            likes=int(lc[0][0]) if lc else 0, views=0))
        seen_titles.add(title)
    start = len(results)
    print('FORUM RESUME FROM', start, flush=True)

    for i in range(start, len(data)):
        item = data[i]
        aid, username, nick = authors[i % len(authors)]
        ft = cache.app_token(username, 'forum')
        dt = rand_time(plan_days[i], (8, 30), (21, 30))
        r = post('/api/forum/threads', {
            'kind': 'article', 'board': item['board'], 'title': item['title'],
            'content': item['content'], 'tags': item['tags'],
        }, ft)
        if r.get('code') != 0:
            raise RuntimeError(f'forum post failed {username}: {r}')
        tid = int(r['data']['id'])

        # 评论 1~3 条（不同账号）
        n_comments = random.randint(1, 3)
        commenters = random.sample([a for a in authors if a[0] != aid], n_comments)
        for caid, cuser, _ in commenters:
            ct = cache.app_token(cuser, 'forum')
            note = random.choice([
                '写得挺实在，尤其是口径和权限边界这块，之前团队里也踩过类似的坑。',
                '收藏了，对照着检查了一下我们这边的字段清单，确实还有两项需要补齐。',
                '同意这个判断，把标准前置成可检查的动作，比事后反复解释省事太多。',
                '补充一个实际场景：组织调整后历史单据的名称同步也容易漏，建议一并纳入核对。',
                '这轮复盘很及时，年底收口正好用得上，期待后续把例外场景也整理出来。',
            ])
            cr = post(f'/api/forum/threads/{tid}/comments', {'content': note}, ct)
            if cr.get('code') != 0:
                raise RuntimeError(f'comment failed {tid} {cuser}: {cr}')

        # 点赞 3~12 个
        n_likes = random.randint(3, 12)
        likers = random.sample([a for a in authors if a[0] != aid], min(n_likes, len(authors) - 1))
        for la_id, luser, _ in likers:
            lt = cache.app_token(luser, 'forum')
            lr = post('/api/forum/likes/toggle', {'targetType': 'thread', 'targetId': str(tid)}, lt)
            if lr.get('code') != 0:
                raise RuntimeError(f'like failed {tid} {luser}: {lr}')

        # 浏览：详情接口会 views_count+1，再加明细表记录
        n_views = random.randint(18, 90)
        get(f'/api/forum/public/threads/{tid}')
        results.append(dict(id=tid, author=username, accountId=aid, board=item['board'],
                            boardName=item['boardName'], title=item['title'], chars=item['chars'],
                            dt=fmt(dt), comments=n_comments, likes=len(likers), views=n_views))
        if (i + 1) % 10 == 0:
            print(f'FORUM {i+1}/120 last={tid} {username} {fmt(dt)}', flush=True)

    # 回填时间线：帖子、评论、点赞、积分/经验流水、通知、浏览明细
    lines = []
    view_rows = []
    for idx, r in enumerate(results):
        if not r.get('dt'):
            r['dt'] = fmt(rand_time(plan_days[idx], (8, 30), (21, 30)))
        tid, pub, nv = r['id'], r['dt'], r['views']
        pub_dt = datetime.strptime(pub, '%Y-%m-%d %H:%M:%S')
        upd = fmt(pub_dt + timedelta(minutes=random.randint(1, 25)))
        lines.append(f"UPDATE forum.forum_thread SET created_at='{pub}', updated_at='{upd}' WHERE id={tid};")
        lines.append(f"UPDATE forum.forum_comment SET created_at='{upd}' WHERE thread_id={tid};")
        # 积分/经验流水按 biz_id 关联
        lines.append(f"UPDATE forum.forum_point_log SET created_at='{upd}' WHERE biz_id='{tid}' AND biz_type='PUBLISH';")
        lines.append(f"UPDATE forum.forum_experience_log SET created_at='{upd}' WHERE biz_id='{tid}' AND rule_key='POST';")
        # 评论流水与通知
        lines.append(f"UPDATE forum.forum_point_log SET created_at='{upd}' WHERE biz_type='COMMENT' AND biz_id IN "
                     f"(SELECT id FROM forum.forum_comment WHERE thread_id={tid});")
        lines.append(f"UPDATE forum.forum_experience_log SET created_at='{upd}' WHERE rule_key='COMMENT' AND biz_id IN "
                     f"(SELECT id FROM forum.forum_comment WHERE thread_id={tid});")
        lines.append(f"UPDATE forum.forum_like SET created_at='{upd}' WHERE target_type='thread' AND target_id={tid};")
        lines.append(f"UPDATE forum.forum_notification SET created_at='{upd}' WHERE thread_id={tid};")
        end = min(datetime(2026, 12, 29, 16, 50), pub_dt + timedelta(days=7))
        span = max(60, int((end - pub_dt).total_seconds()))
        for _ in range(nv):
            acc = random.choice(authors)[0]
            t = pub_dt + timedelta(seconds=random.randrange(0, span))
            view_rows.append(f"({tid},{acc},'{fmt(t)}')")
        lines.append(f"UPDATE forum.forum_thread SET views_count=views_count+{nv-1} WHERE id={tid};")
    for start in range(0, len(lines), 60):
        db_file('\n'.join(lines[start:start + 60]))
    for start in range(0, len(view_rows), 200):
        db_file("INSERT INTO forum.forum_view(thread_id,account_id,created_at) VALUES\n" +
                ',\n'.join(view_rows[start:start + 200]) + ';')
    old = json.loads(LOG_FILE.read_text(encoding='utf-8')) if LOG_FILE.exists() else {}
    old['forum'] = results
    LOG_FILE.write_text(json.dumps(old, ensure_ascii=False, indent=1), encoding='utf-8')
    print('FORUM DONE', len(results), 'views', len(view_rows), flush=True)


if __name__ == '__main__':
    mode = sys.argv[1] if len(sys.argv) > 1 else 'portal'
    if mode == 'portal':
        run_portal()
    elif mode == 'forum':
        run_forum()
    else:
        raise SystemExit('usage: seed_dec2026.py portal|forum')
