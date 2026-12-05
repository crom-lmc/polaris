#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""补齐 XM 项目审批：20261205 全量重建时只建了 PRJ- 老项目审批，
新造的 15 个 XM- 项目没有审批单，点「查看审批」提示「该项目尚未发起审批」。

在 106 服务器执行，走真实审批 API（start_approve），结构与已有 92 个 contract.project 审批一致。
发起人 = 项目负责人，审批人 = 财务中心人员，审批通过后补王浩然委托可见（demo 账号）。
幂等：已有 biz_id 对应审批单的项目跳过。
"""
import sys

sys.path.insert(0, '/opt/polaris/seed-rebuild')
import rebuild_v2 as R

SQL_MISSING = """
SELECT p.id, p.code, p.name, p.type, p.owner, p.org_code, p.team_code,
       p.cost_center_code, p.budget_amount, p.status, p.start_date, p.end_date,
       e.account_id
FROM polaris_contract.contract_project p
LEFT JOIN settings.appr_instance a
  ON a.biz_type = 'contract.project' AND a.biz_id = p.id AND a.deleted = 0
LEFT JOIN ehr.ehr_employee e ON e.name = p.owner AND e.status <> 60
WHERE p.deleted = 0 AND p.code LIKE 'XM-%' AND a.id IS NULL
ORDER BY p.code;
"""


def missing():
    return R.query_rows('settings', SQL_MISSING)


def main():
    rows = missing()
    print(f'[fill] missing projects: {len(rows)}')
    if not rows:
        print('[fill] nothing to do')
        return

    emps = R.load_emps()
    fin = R.finance_people(emps)
    approver = fin[0] if fin else dict(name='曾洋伟', account_id=2500000000000000031)
    aid, aname = approver['account_id'], approver['name']

    ok = 0
    new_ids = []
    for (pid, code, name, typ, owner, org, team, cc, budget,
         status, start, end, account_id) in rows:
        applicant = int(account_id) if account_id else aid
        form = {
            'no': code, 'bizNo': code, 'bizType': 'contract.project',
            'dept': org or '', 'orgPath': org or '', 'applicant': owner,
            'name': name, 'status': status, 'source': 'XM项目补审批(20261206)',
            'fileIds': '', 'remark': '',
            'contract_project.code': code,
            'contract_project.name': name,
            'contract_project.type': typ,
            'contract_project.owner': owner,
            'contract_project.status': status,
            'contract_project.org_code': org or '',
            'contract_project.team_code': team or '',
            'contract_project.cost_center_code': cc or '',
            'contract_project.budget_amount': float(budget or 0),
            'contract_project.start_date': str(start or ''),
            'contract_project.end_date': str(end or ''),
            'contract_project.remark': '',
        }
        iid = R.start_approve(
            'contract.project', pid, code, f'项目档案 {code} {name}',
            applicant, owner, form, aid, aname)
        if iid:
            ok += 1
            new_ids.append(str(iid))
        print(f'  {code} -> {iid}')

    # demo 账号可见：与线上既有口径一致，补王浩然委托人
    if new_ids:
        R.exec_sql('settings',
                   "UPDATE appr_task SET delegate_owner_id=2119703016825098241, "
                   "delegate_owner_name='王浩然' "
                   f"WHERE instance_id IN ({','.join(new_ids)}) AND deleted=0;",
                   'fill_project_appr_delegate')

    left = missing()
    print(f'[fill] created={ok}/{len(rows)}, remaining={len(left)}')
    if left:
        print('[fill] STILL MISSING:')
        for r in left:
            print('  ', '\t'.join(r))


if __name__ == '__main__':
    main()
