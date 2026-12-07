#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把项目编码流水从 3 位扩到 6 位，并刷新所有下游引用。

在 106 执行：
    python3 /opt/polaris/seed-rebuild/fix_project_code_6digits.py

映射规则：XM-YYYY-NNN -> XM-YYYY-NNNNNN（不足 6 位左侧补 0）。
覆盖范围：
  - polaris_contract.contract_project.code
  - polaris_contract.contract_header.project_no
  - polaris_contract.bak_209_contract_project.code（历史备份也一并刷掉旧码）
  - settings.appr_instance.biz_no / title / form_data
  - settings.notice_message.content
幂等：执行后无三位旧码，重复执行不再变化。
"""
import re
import sys

sys.path.insert(0, '/opt/polaris/seed-rebuild')
import rebuild_v2 as R

q = R.q
OLD_RE = r'^XM-[0-9]{4}-[0-9]{3}$'


def load_pairs():
    rows = R.query_rows('polaris_contract',
                        "SELECT code FROM contract_project WHERE deleted=0 "
                        "AND code REGEXP '^XM-[0-9]{4}-[0-9]{3}$' ORDER BY code;")
    pairs = []
    for row in rows:
        old = (row[0] if row else '').strip()
        if not old:
            continue
        head, seq = old.rsplit('-', 1)
        pairs.append((old, head + '-' + seq.zfill(6)))
    return pairs


def chain(col, pairs):
    expr = col
    for old, new in pairs:
        expr = f"REPLACE({expr}, {q(old)}, {q(new)})"
    return expr


def main():
    pairs = load_pairs()
    if not pairs:
        print('[skip] no 3-digit project codes found')
        return
    print(f'[map] {len(pairs)} project codes: {pairs[0][0]} -> {pairs[0][1]}, '
          f'{pairs[-1][0]} -> {pairs[-1][1]}')

    R.exec_sql('polaris_contract', f'''
CREATE TABLE IF NOT EXISTS bak_prjcode_20261206_contract_project AS
SELECT * FROM contract_project WHERE deleted=0 AND code REGEXP '{OLD_RE}';

CREATE TABLE IF NOT EXISTS bak_prjcode_20261206_contract_header AS
SELECT * FROM contract_header WHERE deleted=0 AND project_no REGEXP '{OLD_RE}';
''', 'project_code_6_backup_contract')

    R.exec_sql('settings', f'''
CREATE TABLE IF NOT EXISTS bak_prjcode_20261206_appr_instance AS
SELECT * FROM appr_instance WHERE deleted=0
   AND (biz_no REGEXP '{OLD_RE}' OR title LIKE '项目档案 XM-%' OR form_data LIKE '%XM-%');

CREATE TABLE IF NOT EXISTS bak_prjcode_20261206_notice_message AS
SELECT * FROM notice_message WHERE content LIKE '%XM-%';
''', 'project_code_6_backup_settings')

    R.exec_sql('polaris_contract', f'''
UPDATE contract_project SET code={chain('code', pairs)}
 WHERE deleted=0 AND code REGEXP '{OLD_RE}';

UPDATE contract_header SET project_no={chain('project_no', pairs)}
 WHERE deleted=0 AND project_no REGEXP '{OLD_RE}';

UPDATE bak_209_contract_project SET code={chain('code', pairs)}
 WHERE code REGEXP '{OLD_RE}';
''', 'project_code_6_contract')

    R.exec_sql('settings', f'''
UPDATE appr_instance
   SET biz_no={chain('biz_no', pairs)},
       title={chain('title', pairs)},
       form_data={chain('form_data', pairs)}
 WHERE deleted=0
   AND (biz_no REGEXP '{OLD_RE}' OR title LIKE '项目档案 XM-%' OR form_data LIKE '%XM-%');

UPDATE notice_message SET content={chain('content', pairs)}
 WHERE content LIKE '%XM-%';
''', 'project_code_6_settings')

    checks = {
        'project': R.query_rows('polaris_contract',
                                "SELECT COUNT(*) FROM contract_project WHERE deleted=0 "
                                "AND code REGEXP '^XM-[0-9]{4}-[0-9]{3}$';"),
        'header': R.query_rows('polaris_contract',
                               "SELECT COUNT(*) FROM contract_header WHERE deleted=0 "
                               "AND project_no REGEXP '^XM-[0-9]{4}-[0-9]{3}$';"),
        'backup': R.query_rows('polaris_contract',
                               "SELECT COUNT(*) FROM bak_209_contract_project "
                               "WHERE code REGEXP '^XM-[0-9]{4}-[0-9]{3}$';"),
        'appr_bizno': R.query_rows('settings',
                                   "SELECT COUNT(*) FROM appr_instance WHERE deleted=0 "
                                   "AND biz_no REGEXP '^XM-[0-9]{4}-[0-9]{3}$';"),
        'appr_form': R.query_rows('settings',
                                  "SELECT COUNT(*) FROM appr_instance WHERE deleted=0 "
                                  "AND form_data REGEXP 'XM-[0-9]{4}-[0-9]{3}([^0-9]|$)';"),
        'notice': R.query_rows('settings',
                               "SELECT COUNT(*) FROM notice_message "
                               "WHERE content REGEXP 'XM-[0-9]{4}-[0-9]{3}([^0-9]|$)';"),
        'dup_code': R.query_rows('polaris_contract',
                                 "SELECT COUNT(*) FROM (SELECT code FROM contract_project "
                                 "WHERE deleted=0 GROUP BY code HAVING COUNT(*)>1) t;"),
    }
    print('[verify] ' + ', '.join(f'{k}={v[0][0] if v else "ERR"}' for k, v in checks.items()))


if __name__ == '__main__':
    main()
