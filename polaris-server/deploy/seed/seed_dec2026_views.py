# -*- coding: utf-8 -*-
"""补齐 12 月论坛帖子浏览明细，并使 forum_thread.views_count 与明细数严格一致。"""
import json
import random
import sys
from datetime import datetime, timedelta
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import seed_dec2026 as s

LOG = Path(__file__).with_name('dec2026_seed_result.json')


def main():
    res = json.loads(LOG.read_text(encoding='utf-8'))['forum']
    authors = [int(r[0]) for r in s.db(
        "SELECT account_id FROM sso_ms.sso_account_app WHERE app_id=2117000000000000001 "
        "LIMIT 60")]
    if not authors:
        raise RuntimeError('no forum authors')
    view_rows, upd = [], []
    counts = {}
    for r in res:
        tid, pub = r['id'], r['dt']
        pub_dt = datetime.strptime(pub, '%Y-%m-%d %H:%M:%S')
        end = min(datetime(2026, 12, 29, 16, 50), pub_dt + timedelta(days=7))
        span = max(60, int((end - pub_dt).total_seconds()))
        nv = int(r.get('views') or random.randint(18, 90))
        if r.get('views', 0) == 0:
            for _ in range(nv):
                t = pub_dt + timedelta(seconds=random.randrange(0, span))
                view_rows.append(f"({tid},{random.choice(authors)},'{s.fmt(t)}')")
        counts[tid] = nv
        upd.append(f"UPDATE forum.forum_thread SET views_count={nv} WHERE id={tid};")
    for start in range(0, len(view_rows), 200):
        s.db_file("INSERT INTO forum.forum_view(thread_id,account_id,created_at) VALUES\n" +
                  ',\n'.join(view_rows[start:start + 200]) + ';')
    for start in range(0, len(upd), 60):
        s.db_file('\n'.join(upd[start:start + 60]))
    for r in res:
        r['views'] = counts[r['id']]
    old = json.loads(LOG.read_text(encoding='utf-8'))
    old['forum'] = res
    LOG.write_text(json.dumps(old, ensure_ascii=False, indent=1), encoding='utf-8')
    print('VIEWS DONE', 'inserted', len(view_rows), 'total', sum(counts.values()))


if __name__ == '__main__':
    main()
