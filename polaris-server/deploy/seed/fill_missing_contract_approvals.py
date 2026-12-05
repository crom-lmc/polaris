#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""补齐合同审批：修复 rebuild_v2.py heads[:1500] 截断导致的尾部销售合同未发起审批。

在 106 服务器执行，走真实审批 API（start_approve），结构与其它合同审批完全一致。
"""
import sys

sys.path.insert(0, '/opt/polaris/seed-rebuild')
import rebuild_v2 as R

SQL_MISSING = """
SELECT h.id, h.no, h.name, h.owner, h.dept, h.type, h.org_code
FROM polaris_contract.contract_header h
LEFT JOIN settings.appr_instance a
  ON a.biz_type IN ('contract.sales','contract.purchase') AND a.biz_id = h.id
WHERE h.deleted = 0 AND h.no LIKE 'HT-%' AND a.id IS NULL
ORDER BY h.id;
"""


def missing():
    return R.query_rows('settings', SQL_MISSING)


def main():
    rows = missing()
    print(f'[fill] missing contracts: {len(rows)}')
    if not rows:
        print('[fill] nothing to do')
        return

    emps = R.load_emps()
    name2acct = {e['name']: e['account_id'] for e in emps}
    fin = R.finance_people(emps)
    approver = fin[0] if fin else dict(name='曾洋伟', account_id=2500000000000000031)
    aid, aname = approver['account_id'], approver['name']

    ok = 0
    new_ids = []
    for cid, no, name, owner, dept, typ, _org in rows:
        bt = 'contract.sales' if typ == 'SALES' else 'contract.purchase'
        account = name2acct.get(owner, aid)
        word = '销售' if typ == 'SALES' else '采购'
        iid = R.start_approve(
            bt, cid, no, f'{word}合同审批 · {name}',
            account, owner, dict(no=no, name=name, dept=dept, owner=owner),
            aid, aname)
        if iid:
            ok += 1
            new_ids.append(str(iid))
        print(f'  {no} -> {iid}')

    # 演示账号可见：与线上既有口径一致，给新审批任务补王浩然委托人
    if new_ids:
        R.exec_sql('settings',
                   "UPDATE appr_task SET delegate_owner_id=2119703016825098241, "
                   "delegate_owner_name='王浩然' "
                   f"WHERE instance_id IN ({','.join(new_ids)}) AND deleted=0;",
                   'fill_contract_appr_delegate')

    left = missing()
    print(f'[fill] created={ok}/{len(rows)}, remaining={len(left)}')
    if left:
        print('[fill] STILL MISSING:')
        for r in left:
            print('  ', '\t'.join(r))


if __name__ == '__main__':
    main()
