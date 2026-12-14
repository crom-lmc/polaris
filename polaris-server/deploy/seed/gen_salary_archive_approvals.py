#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""为已生效薪资档案补造审批单（403 条），使「查看审批」有数据且字段与档案一致。

输入：_archives.tsv（从 106 导出，列序见 COLS）
输出：274-seed-salary-archive-approvals.sql（在 106 settings 库执行）

造数口径：
- 1 个 appr_instance（status=1 已通过，两级审批 current_step=2 total_step=2）
- 2 个 appr_task（部门主管 / 人力资源中心，status=1 已通过）
- 3 个 appr_action（SUBMIT + 2×APPROVE）
- form_data 与 cfg_approval_page(31) / buildArchiveStart 字段一一对应，取档案真实值
- 固定高位 ID 段，先 DELETE 幂等，先建备份表
"""
import json
import os

BASE = os.path.dirname(os.path.abspath(__file__))
TSV = os.path.join(BASE, '_archives.tsv')
OUT = os.path.join(BASE, '..', 'sql', '274-seed-salary-archive-approvals.sql')

BIZ_TYPE = 'ehr.salary.archive.approve'
BIZ_NAME = '薪资档案审批'
TPL_ID = 2129170000000000001
TPL_CODE = 'ehr_salary_archive_default'
APPLICANT_ID = 2119703016825098241   # wanghaoran
APPLICANT_NAME = '王浩然'
APPROVER_ID = 2119703016825098241
APPROVER_NAME = '王浩然'
STEP1_NAME = '档案人部门主管审批'
STEP2_NAME = '人力资源中心审批'
NODE1_ID = 2129170000000000011
NODE2_ID = 2129170000000000012

# 固定 ID 段：bigint signed 上限 9223372036854775807；
# 现有最大约 9221500000000016500，取 9000000000000000000 段（9.0e18，安全且不与现有冲突）
I_BASE = 9000000000000000000
T_BASE = 9001000000000000000
A_BASE = 9002000000000000000

COLS = ['id', 'employee_id', 'emp_no', 'name', 'org_code', 'base_salary',
        'position_salary', 'allowance', 'performance_salary', 'seniority_salary',
        'bank_account', 'bank_name', 'bank_branch', 'effective_from', 'change_remark', 'created_at']


def q(v):
    if v is None:
        return 'NULL'
    return "'" + str(v).replace('\\', '\\\\').replace("'", "\\'") + "'"


def load_rows():
    rows = []
    with open(TSV, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if not line.strip():
                continue
            parts = line.split('\t')
            if len(parts) < len(COLS):
                parts += [''] * (len(COLS) - len(parts))
            rows.append(dict(zip(COLS, parts)))
    return rows


def main():
    rows = load_rows()
    print(f'archives: {len(rows)}')
    if not rows:
        return

    lines = []
    lines.append('-- 274 为 403 条已生效薪资档案补造审批单（幂等，可重跑）')
    lines.append('-- 由 deploy/seed/gen_salary_archive_approvals.py 生成，勿手工编辑')
    lines.append('USE settings;')
    lines.append('')
    lines.append('-- 备份目标行')
    lines.append('CREATE TABLE IF NOT EXISTS bak_20261214_salary_archive_appr_instance AS SELECT * FROM appr_instance WHERE 1=0;')
    lines.append('CREATE TABLE IF NOT EXISTS bak_20261214_salary_archive_appr_task AS SELECT * FROM appr_task WHERE 1=0;')
    lines.append('CREATE TABLE IF NOT EXISTS bak_20261214_salary_archive_appr_action AS SELECT * FROM appr_action WHERE 1=0;')
    lines.append('')
    lines.append('INSERT INTO bak_20261214_salary_archive_appr_instance SELECT * FROM appr_instance WHERE biz_type=' + q(BIZ_TYPE) + ' AND biz_id IN (SELECT id FROM ehr.ehr_salary_archive WHERE deleted=0 AND approval_status=\'EFFECTIVE\') AND id NOT IN (SELECT id FROM bak_20261214_salary_archive_appr_instance);')
    lines.append('')
    lines.append('-- 幂等：先删固定段旧造数')
    lines.append(f'DELETE FROM appr_action WHERE id BETWEEN {A_BASE} AND {A_BASE + len(rows) * 3};')
    lines.append(f'DELETE FROM appr_task WHERE id BETWEEN {T_BASE} AND {T_BASE + len(rows) * 2};')
    lines.append(f'DELETE FROM appr_instance WHERE id BETWEEN {I_BASE} AND {I_BASE + len(rows)};')
    lines.append('')

    inst_sql = 'INSERT INTO appr_instance (id,template_id,template_code,template_version,biz_type,biz_name,biz_id,subject_id,biz_id_kind,biz_no,title,applicant_id,applicant_name,org_path,status,current_step,total_step,callback_status,form_data,page_version,deleted,created_at,updated_at,finished_at) VALUES\n'
    inst_rows = []
    task_sql = 'INSERT INTO appr_task (id,instance_id,step_seq,step_name,node_id,node_seq,node_name,approver_id,approver_name,approver_source,delegate_owner_id,delegate_owner_name,task_kind,status,approve_mode,seq_in_node,opinion,acted_at,due_at,deleted,parent_node_id,branch_path,depth,created_at,updated_at) VALUES\n'
    task_rows = []
    act_sql = 'INSERT INTO appr_action (id,instance_id,task_id,step_seq,node_id,node_name,actor_id,actor_name,action,target_id,target_name,opinion,deleted,created_at,updated_at) VALUES\n'
    act_rows = []

    for i, r in enumerate(rows):
        iid = I_BASE + i
        t1 = T_BASE + i * 2
        t2 = T_BASE + i * 2 + 1
        a1 = A_BASE + i * 3
        a2 = A_BASE + i * 3 + 1
        a3 = A_BASE + i * 3 + 2

        form = {
            'archiveId': r['id'], 'employeeId': r['employee_id'],
            'empNo': r['emp_no'], 'name': r['name'], 'orgCode': r['org_code'],
            'baseSalary': float(r['base_salary'] or 0), 'positionSalary': float(r['position_salary'] or 0),
            'allowance': float(r['allowance'] or 0), 'performanceSalary': float(r['performance_salary'] or 0),
            'senioritySalary': float(r['seniority_salary'] or 0),
            'effectiveFrom': r['effective_from'] or None,
            'bankAccount': r['bank_account'], 'bankName': r['bank_name'], 'bankBranch': r['bank_branch'],
            'changeType': '新建', 'changeRemark': r['change_remark'], 'applicantName': APPLICANT_NAME,
        }
        form_json = json.dumps(form, ensure_ascii=False, separators=(',', ':'))
        title = f'薪资档案审批 · {r["name"]} · {r["emp_no"]}'
        created = r['created_at'] or '2026-12-13 22:40:44'
        # 审批单据编号
        biz_no = f'SALARC-{r["id"]}'
        inst_rows.append(
            f'({iid},{TPL_ID},{q(TPL_CODE)},1,{q(BIZ_TYPE)},{q(BIZ_NAME)},{q(r["id"])},{q(r["employee_id"])},'
            f"'DOC',{q(biz_no)},{q(title)},{APPLICANT_ID},{q(APPLICANT_NAME)},NULL,1,2,2,2,{q(form_json)},1,0,"
            f'{q(created)},{q(created)},{q(created)})')

        for tid, seq, sname, nid, nname in [
            (t1, 1, STEP1_NAME, NODE1_ID, '档案人部门负责人'),
            (t2, 2, STEP2_NAME, NODE2_ID, '人力资源中心负责人'),
        ]:
            task_rows.append(
                f'({tid},{iid},{seq},{q(sname)},{nid},1,{q(nname)},{APPROVER_ID},{q(APPROVER_NAME)},'
                f"'USER',{APPLICANT_ID},{q(APPLICANT_NAME)},'APPROVE',1,'ANY',0,'同意',{q(created)},NULL,0,NULL,'',0,{q(created)},{q(created)})")

        act_rows.append(
            f'({a1},{iid},NULL,0,NULL,\'\',{APPLICANT_ID},{q(APPLICANT_NAME)},\'SUBMIT\',NULL,\'\',\'提交审批\',0,{q(created)},{q(created)})')
        for aid, seq, sname, nid, tid in [
            (a2, 1, STEP1_NAME, NODE1_ID, t1),
            (a3, 2, STEP2_NAME, NODE2_ID, t2),
        ]:
            act_rows.append(
                f'({aid},{iid},{tid},{seq},{nid},{q(sname)},{APPROVER_ID},{q(APPROVER_NAME)},\'APPROVE\',NULL,\'\',\'同意\',0,{q(created)},{q(created)})')


    lines.append('')
    lines.append('-- 审批实例')
    lines.append(inst_sql + ',\n'.join(inst_rows) + ';')
    lines.append('')
    lines.append('-- 审批任务（两级）')
    lines.append(task_sql + ',\n'.join(task_rows) + ';')
    lines.append('')
    lines.append('-- 审批动作（提交+两级通过）')
    lines.append(act_sql + ',\n'.join(act_rows) + ';')
    lines.append('')
    lines.append('-- 验证')
    lines.append(f"SELECT 'instance' t,COUNT(*) c FROM appr_instance WHERE biz_type={q(BIZ_TYPE)} UNION ALL SELECT 'task',COUNT(*) FROM appr_task WHERE instance_id BETWEEN {I_BASE} AND {I_BASE + len(rows)} UNION ALL SELECT 'action',COUNT(*) FROM appr_action WHERE instance_id BETWEEN {I_BASE} AND {I_BASE + len(rows)};")

    with open(OUT, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')
    print(f'written: {OUT} ({len(rows)} instances)')


if __name__ == '__main__':
    main()
