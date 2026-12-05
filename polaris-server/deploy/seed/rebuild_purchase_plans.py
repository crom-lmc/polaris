#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""重建采购计划：采购计划主表/明细被清空，按采购合同 1:1 重建并发起真实审批。

在 106 服务器执行。幂等：已有未删除计划时直接跳过。
"""
import sys
import random
from collections import defaultdict

sys.path.insert(0, '/opt/polaris/seed-rebuild')
import rebuild_v2 as R

PLAN_ID_BASE = 7390000000000000
ITEM_ID_BASE = 7391000000000000
WANG_ID = 2119703016825098241


def load_rows():
    heads = R.query_rows('polaris_contract', """
SELECT h.id,h.no,h.name,h.owner,h.dept,h.signed_date,h.org_code,h.plan_no
FROM polaris_contract.contract_header h
WHERE h.type='PURCHASE' AND h.no LIKE 'HT-%' AND h.deleted=0
ORDER BY h.id;
""")
    items = R.query_rows('polaris_contract', """
SELECT i.contract_no,i.material_code,i.material_name,i.spec,i.unit,i.qty,i.price,i.amount,i.org_code
FROM polaris_contract.contract_item i
JOIN polaris_contract.contract_header h ON h.no=i.contract_no AND h.type='PURCHASE'
WHERE h.no LIKE 'HT-%' AND i.deleted=0 ORDER BY i.contract_no,i.line_no;
""")
    by_contract = defaultdict(list)
    for r in items:
        by_contract[r[0]].append(r[1:])
    return heads, by_contract


def main():
    exists = R.query_rows('polaris_contract',
                          'SELECT no FROM contract_purchase_plan WHERE deleted=0 LIMIT 1;')
    if exists:
        print(f'[plan] already exists: {exists[0][0]}, skip')
        return

    heads, items_by_contract = load_rows()
    print(f'[plan] purchase contracts: {len(heads)}, contracts with items: {len(items_by_contract)}')

    emps = R.load_emps()
    name2acct = {e['name']: e['account_id'] for e in emps}
    fin = R.finance_people(emps)
    approver = fin[0] if fin else dict(name='曾洋伟', account_id=2500000000000000031)
    aid, aname = approver['account_id'], approver['name']

    plan_sql, item_sql, delegate_ids = [], [], []
    pid, iid_seq = PLAN_ID_BASE, ITEM_ID_BASE
    created = 0
    for cid, no, name, owner, dept, signed, org, plan_no in heads:
        if not plan_no:
            continue
        pid += 1
        y = plan_no.split('-')[1] if '-' in plan_no else signed[:4]
        seq = plan_no.split('-')[-1]
        # 计划名跟关联合同同一口径：合同「YYYY年M月物资采购合同（供应商）」→「YYYY年M月物资采购计划」
        import re as _re
        title = _re.sub(r'采购合同\s*$', '采购计划', _re.sub(r'（[^）]*）\s*$', '', name or '')) or f'{y}年第{int(seq)}批{dept or "采购中心"}物资采购计划'
        need_date = R.ds(R.datetime.date(int(signed[:4]), int(signed[5:7]), int(signed[8:10])) +
                         R.datetime.timedelta(days=30))
        plan_sql.append(
            'INSERT INTO polaris_contract.contract_purchase_plan '
            '(id,no,title,dept,applicant,plan_date,need_date,budget_subject,status,contract_no,'
            'org_code,file_ids,created_at,updated_at,deleted) VALUES '
            f'({pid},{R.q(plan_no)},{R.q(title)},{R.q(dept or "采购中心")},{R.q(owner)},'
            f'{R.q(signed)},{R.q(need_date)},{R.q("办公设备采购预算")},\'CONVERTED\',{R.q(no)},'
            f'{R.q(org)},\'\',{R.q(signed + " 09:00:00")},{R.q(signed + " 09:00:00")},0);')

        items = items_by_contract.get(no, [])
        if not items:
            items = [('999', name or '办公设备', '标准', '台', '1.0000', '0.00', '0.00', org)]
        for code, mname, spec, unit, qty, price, amount, iorg in items[:2]:
            iid_seq += 1
            item_sql.append(
                'INSERT INTO polaris_contract.contract_purchase_plan_item '
                '(id,plan_no,material_code,material_name,spec,unit,qty,price,amount,org_code,'
                'created_at,updated_at,deleted) VALUES '
                f'({iid_seq},{R.q(plan_no)},{R.q(code)},{R.q(mname)},{R.q(spec)},{R.q(unit)},'
                f'{qty},{price},{amount},{R.q(iorg or org)},'
                f'{R.q(signed + " 09:00:00")},{R.q(signed + " 09:00:00")},0);')

        applicant_id = name2acct.get(owner, aid)
        inst_id = R.start_approve(
            'contract.plan', pid, plan_no, f'采购计划 · {plan_no}',
            applicant_id, owner,
            dict(no=plan_no, title=title, contractNo=no, dept=dept or '采购中心'),
            aid, aname)
        if inst_id:
            delegate_ids.append(str(inst_id))
        created += 1
        if created % 100 == 0:
            print(f'  [plan] {created}/{len(heads)}')

    R.exec_sql('polaris_contract', '\n'.join(plan_sql), 'purchase_plan_main')
    R.exec_sql('polaris_contract', '\n'.join(item_sql), 'purchase_plan_items')
    if delegate_ids:
        R.exec_sql('settings',
                   'UPDATE appr_task SET delegate_owner_id=%d, delegate_owner_name=\'王浩然\' '
                   'WHERE instance_id IN (%s) AND deleted=0;'
                   % (WANG_ID, ','.join(delegate_ids)),
                   'purchase_plan_delegate')

    total = R.query_rows('polaris_contract',
                         'SELECT COUNT(*) FROM contract_purchase_plan WHERE deleted=0;')
    print(f'[plan] created={created}, total={total[0][0] if total else "?"}')


if __name__ == '__main__':
    main()
