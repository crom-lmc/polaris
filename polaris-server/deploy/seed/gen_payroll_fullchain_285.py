#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成 2022-01 ~ 2026-10 薪资核算全链路造数 SQL（在 106 执行）。

链路：薪资档案 -> ehr_payroll/ehr_payroll_item（按 effective_from 过滤在职）
     -> settings 审批（appr_instance/task/action，两级已通过）
     -> polaris_finance 财务（fin_ar_ap 应付 / fin_payment 付款 / fin_voucher 两张凭证）
     -> 四个单号 + 审批实例号回写 ehr_payroll。

社保口径：按「部门所在城市」匹配 ehr_social_config 城市基础配置，
     个人扣款 = base × (养老+医疗+失业+工伤+生育+公积金 费率之和)，与业务 save() 一致；
     城市归属按 org_code 前缀（二级单位）：XC00010002=北京 / XC00010006=上海 /
     XC00010007=广州 / 其余（含集团、总裁办、职能中心、西安公司）=西安。
     socialDetail 落后端同款字符串「养老480.00+医疗120.00+失业30.00+公积金420.00」，
     费率为 0 的险种（工伤/生育）不输出，供详情页按险种名解析展示分项。

时间口径：period=yyyy-MM 的单据创建时间 = 次月 10 号前后（随机 ±2 天 + 随机时分），
     审批/财务时间在此基础上递进，绝不落在今天。

幂等：固定高位 ID 段 + 先备份 + 先 DELETE 段内旧造数。
输出：deploy/sql/285-seed-payroll-fullchain-regen.sql
"""
import csv
import json
import os
import random
from datetime import date, datetime, timedelta

BASE = os.path.dirname(os.path.abspath(__file__))
TSV = os.path.join(BASE, '_archives.tsv')
OUT = os.path.join(BASE, '..', 'sql', '285-seed-payroll-fullchain-regen.sql')

random.seed(20261214)

# ---------- 部门所在城市 -> 社保城市配置（与 ehr_social_config 城市基础配置一致）----------
# org_code 前缀映射：二级单位是城市源头，下级按前缀继承（与组织树 resolveCityForVO 同口径）
def city_of_org(org_code):
    c = (org_code or '').strip()
    if c.startswith('XC00010002'):
        return '北京'
    if c.startswith('XC00010006'):
        return '上海'
    if c.startswith('XC00010007'):
        return '广州'
    return '西安'

# city -> (base, 养老, 医疗, 失业, 工伤, 生育, 公积金)，来源 ehr_social_config（个险费率）
SOCIAL_CFG = {
    '西安': (6000.0, 0.08, 0.02, 0.005, 0.0, 0.0, 0.07),
    '北京': (12000.0, 0.08, 0.02, 0.005, 0.0, 0.0, 0.12),
    '广州': (9000.0, 0.08, 0.02, 0.002, 0.0, 0.0, 0.08),
    '上海': (11000.0, 0.08, 0.02, 0.005, 0.0, 0.0, 0.07),
}


def social_of(org_code):
    """按部门所在城市返回 (个人社保合计, social_detail 字符串)。
    格式与后端 SocialConfigServiceImpl.socialDetail() 完全一致：
    「养老480.00+医疗120.00+失业30.00+公积金420.00」，费率为 0 的险种不输出。"""
    city = city_of_org(org_code)
    base, pension, medical, unemployment, injury, maternity, housing = SOCIAL_CFG[city]
    # 与后端 appendPart 一致：逐项 base*rate 保留 2 位，金额为 0 则跳过
    named = [('养老', pension), ('医疗', medical), ('失业', unemployment),
             ('工伤', injury), ('生育', maternity), ('公积金', housing)]
    segs = []
    for name, rate in named:
        v = round(base * rate, 2)
        if v == 0:
            continue
        segs.append(f'{name}{v:.2f}')
    detail = '+'.join(segs)
    total = round(sum(round(base * r, 2) for _, r in named), 2)
    return total, detail

# ---------- 固定 ID 段（已验证为空，均 < 9223372036854775807）----------
ID_PAYROLL = 8100000000000000000
ID_ITEM = 8110000000000000000
ID_INST = 8120000000000000000
ID_TASK = 8130000000000000000
ID_ACTION = 8140000000000000000
ID_ARAP = 8150000000000000000
ID_PAYMENT = 8160000000000000000
ID_VOUCHER = 8170000000000000000

# ---------- 业务主体 ----------
APPLICANT_ID = 2119703016825098241
APPLICANT_NAME = '王浩然'
DEPT = '基础平台项目'
ORG_CODE = 'XC0001000100010001'
STEP1_APPROVER_ID = 2500000000000000037   # 李明 · 人力资源中心负责人
STEP1_APPROVER_NAME = '李明'
STEP2_APPROVER_ID = 2500000000000000031   # 曾洋伟 · 财务中心负责人
STEP2_APPROVER_NAME = '曾洋伟'
TPL_ID = 2129130000000000001
TPL_CODE = 'ehr_payroll_default'
NODE1_ID = 2129130000000000021
NODE2_ID = 2129130000000000022
BIZ_TYPE = 'ehr.payroll.approve'
BIZ_NAME = '薪资核算'

COLS = ['id', 'employee_id', 'emp_no', 'name', 'org_code', 'base_salary',
        'position_salary', 'allowance', 'performance_salary', 'seniority_salary',
        'bank_account', 'bank_name', 'bank_branch', 'effective_from', 'change_remark', 'created_at']


def q(v):
    if v is None:
        return 'NULL'
    return "'" + str(v).replace('\\', '\\\\').replace("'", "\\'") + "'"


def num(v):
    return round(float(v or 0), 2)


def fmt_dt(d):
    return d.strftime('%Y-%m-%d %H:%M:%S')


def load_archives():
    rows = []
    with open(TSV, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if not line.strip():
                continue
            parts = line.split('\t')
            if len(parts) < len(COLS):
                parts += [''] * (len(COLS) - len(parts))
            r = dict(zip(COLS, parts))
            eff = r['effective_from'] or '1970-01-01'
            r['_eff'] = date.fromisoformat(eff)
            rows.append(r)
    return rows


def months():
    out = []
    y, m = 2022, 1
    while (y, m) <= (2026, 10):
        out.append((y, m))
        m += 1
        if m == 13:
            y, m = y + 1, 1
    return out


def add_days(base, days, lo_h=8, hi_h=19):
    d = base + timedelta(days=days)
    return datetime(d.year, d.month, d.day, random.randint(lo_h, hi_h),
                    random.randint(0, 59), random.randint(0, 59))


def main():
    archives = load_archives()
    mons = months()
    print(f'archives={len(archives)} months={len(mons)}')

    # 单据流水（全局递增，避开现有段）
    seq_appr, seq_arap, seq_pay, seq_vou = 800000, 800000, 800000, 700000

    batches = {
        'payroll': [], 'item': [], 'inst': [], 'task': [], 'action': [],
        'arap': [], 'payment': [], 'voucher': [],
    }
    counters = {'payroll': 0, 'item': 0, 'inst': 0, 'task': 0, 'action': 0,
                'arap': 0, 'payment': 0, 'voucher': 0}

    for y, m in mons:
        period = f'{y}-{m:02d}'
        month_end = date(y + (m == 12), (m % 12) + 1, 1) - timedelta(days=1)
        # 在职 = 生效日期 <= 当月末
        active = [a for a in archives if a['_eff'] <= month_end]
        if not active:
            continue

        # 创建时间 = 次月 10 号前后（±2 天）
        ny, nm = (y + 1, 1) if m == 12 else (y, m + 1)
        payday = date(ny, nm, 10)
        created = add_days(payday, random.randint(-2, 2), 9, 18)
        submit_at = created
        approve1_at = add_days(submit_at, 0, 9, 18)
        while approve1_at <= submit_at:
            approve1_at += timedelta(hours=random.randint(3, 8))
        approve2_at = approve1_at + timedelta(hours=random.randint(6, 20))
        finance_at = approve2_at + timedelta(days=random.randint(1, 3),
                                             hours=random.randint(1, 6))

        pid = ID_PAYROLL + counters['payroll']
        no = f'PAY-{y}{m:02d}-0001'
        seq_appr += 1
        seq_arap += 1
        seq_pay += 1
        seq_vou += 2
        appr_no = f'SP-{ny}{nm:02d}-{seq_appr:06d}'
        arap_no = f'YF-{payday.strftime("%Y%m%d")}-{seq_arap:06d}'
        pay_no = f'FK-{payday.strftime("%Y%m%d")}-{seq_pay:06d}'
        wage_no = f'PZ-{payday.strftime("%Y%m%d")}-{seq_vou - 1:06d}'
        ss_no = f'PZ-{payday.strftime("%Y%m%d")}-{seq_vou:06d}'
        iid = ID_INST + counters['inst']

        # 明细 + 汇总
        total_gross = total_deduct = total_net = total_social = 0.0
        for a in active:
            iid_item = ID_ITEM + counters['item']
            base, pos, allow, perf, sen = (num(a['base_salary']), num(a['position_salary']),
                                           num(a['allowance']), num(a['performance_salary']),
                                           num(a['seniority_salary']))
            bonus = round(random.uniform(0, 900), 2) if random.random() < 0.6 else 0.0
            adjust = round(random.uniform(-300, 500), 2) if random.random() < 0.25 else 0.0
            gross = round(base + pos + allow + perf + sen + bonus + adjust, 2)
            # 社保按部门所在城市的社保配置计算（基数×费率之和），与业务口径一致
            social, social_detail = social_of(a['org_code'])
            tax = round(max(0.0, gross - social - 5000) * 0.03, 2)
            other = 0.0
            net = round(gross - social - tax - other, 2)
            total_gross += gross
            total_social += social
            total_deduct += social + tax + other
            total_net += net
            batches['item'].append(
                f'({iid_item},{pid},{a["employee_id"]},{q(a["emp_no"])},{q(a["name"])},{q(a["org_code"])},'
                f'{base},{pos},{allow},{perf},{sen},{bonus},{adjust},{q(a["change_remark"])},'
                f'{gross},{social},{q(social_detail)},{tax},{other},0.00,'
                f'21.75,21.75,0.00,0.00,0,0,0.00,1,{net},'
                f'{q(a["bank_account"])},{q(a["bank_name"])},'
                f"'PAID','CONFIRMED',{q(fmt_dt(approve2_at))},{q(fmt_dt(add_days(payday, -1)))},{q('')},0,"
                f'{q(fmt_dt(created))},{q(fmt_dt(finance_at))})')
            counters['item'] += 1

        total_gross = round(total_gross, 2)
        total_deduct = round(total_deduct, 2)
        total_net = round(total_net, 2)
        head = len(active)
        title = f'{period} 薪资核算'
        summary = f'薪资发放 · {period} · {title}'

        batches['payroll'].append(
            f'({pid},{q(no)},{q(period)},{q(title)},{head},{total_gross},{total_deduct},{total_net},'
            f'{APPLICANT_ID},{q(APPLICANT_NAME)},{q(DEPT)},{q(ORG_CODE)},'
            f"'PAID','SUCCESS','',0,{q(fmt_dt(finance_at))},{q(str(iid))},0,0,"
            f'{q(arap_no)},{q(pay_no)},{q(wage_no)},{q(ss_no)},0,'
            f'{q(fmt_dt(created))},{q(fmt_dt(finance_at))})')
        counters['payroll'] += 1

        # ---------- 审批 ----------
        form = {
            'payrollId': str(pid), 'no': no, 'period': period, 'title': title,
            'dept': DEPT, 'headCount': head, 'totalGross': total_gross,
            'totalDeduct': total_deduct, 'totalNet': total_net, 'submitter': APPLICANT_NAME,
        }
        form_json = json.dumps(form, ensure_ascii=False, separators=(',', ':'))
        batches['inst'].append(
            f'({iid},{TPL_ID},{q(TPL_CODE)},1,{q(BIZ_TYPE)},{q(BIZ_NAME)},'
            f'{q(str(pid))},{q(str(pid))},' f"'DOC',{q(appr_no)},"
            f'{q("薪资核算审批 · " + period + " · " + APPLICANT_NAME)},'
            f'{APPLICANT_ID},{q(APPLICANT_NAME)},NULL,1,2,2,2,{q(form_json)},1,0,'
            f'{q(fmt_dt(submit_at))},{q(fmt_dt(approve2_at))},{q(fmt_dt(approve2_at))})')
        counters['inst'] += 1

        for step, sn, nid, nn, aid, an, at in [
            (1, '人力资源中心审批', NODE1_ID, '人力资源中心负责人', STEP1_APPROVER_ID, STEP1_APPROVER_NAME, approve1_at),
            (2, '财务中心审批', NODE2_ID, '财务中心负责人', STEP2_APPROVER_ID, STEP2_APPROVER_NAME, approve2_at),
        ]:
            tid = ID_TASK + counters['task']
            batches['task'].append(
                f'({tid},{iid},{step},{q(sn)},{nid},1,{q(nn)},{aid},{q(an)},'
                f"'USER',{aid},{q(an)},'APPROVE',1,'ANY',0,'同意',{q(fmt_dt(at))},NULL,0,NULL,'',0,"
                f'{q(fmt_dt(submit_at))},{q(fmt_dt(at))})')
            counters['task'] += 1
            aid_action = ID_ACTION + counters['action']
            batches['action'].append(
                f'({aid_action},{iid},{tid},{step},{nid},{q(nn)},{aid},{q(an)},'
                f"'APPROVE',NULL,'','同意',0,{q(fmt_dt(at))},{q(fmt_dt(at))})")
            counters['action'] += 1
        submit_action = ID_ACTION + counters['action']
        batches['action'].append(
            f'({submit_action},{iid},NULL,0,NULL,{q(APPLICANT_NAME)},'
            f"{APPLICANT_ID},{q(APPLICANT_NAME)},'SUBMIT',NULL,'','提交审批',0,"
            f'{q(fmt_dt(submit_at))},{q(fmt_dt(submit_at))})')
        counters['action'] += 1

        # ---------- 财务 ----------
        # 社保费用按各明细实际社保合计（按部门城市配置），工资费用 = 应发 - 社保
        social_total = round(total_social, 2)
        wage_amount = round(total_gross - social_total, 2)

        aid_arap = ID_ARAP + counters['arap']
        batches['arap'].append(
            f'({aid_arap},{q(arap_no)},{q("薪资-" + APPLICANT_NAME)},'
            f"'AP',{total_gross},{q(no)},NULL,{q(wage_no)},'PAID',{q(str(payday))},"
            f"{q('工资')},{q(summary)},'',NULL,'','',NULL,NULL,"
            f"{q(APPLICANT_NAME)},{q(DEPT)},0,{q(ORG_CODE)},"
            f'{q(fmt_dt(finance_at))},{q(fmt_dt(finance_at))},0)')
        counters['arap'] += 1

        aid_pay = ID_PAYMENT + counters['payment']
        batches['payment'].append(
            f'({aid_pay},{q(pay_no)},{q("PAYROLL")},{q("薪资-" + period)},'
            f"'',{total_net},{q(summary)},NULL,{q(no)},{q(wage_no)},'',"
            f"'PAID',{q(str(payday))},'',{q(ORG_CODE)},"
            f'{q(fmt_dt(finance_at))},{q(fmt_dt(finance_at))},0)')
        counters['payment'] += 1

        for st, subj, amount, vno in [
            ('HR_PAYROLL_WAGE', '工资费用', wage_amount, wage_no),
            ('HR_PAYROLL_SS', '社保费用', social_total, ss_no),
        ]:
            vid = ID_VOUCHER + counters['voucher']
            batches['voucher'].append(
                f'({vid},{q(vno)},' f"'JZ',{q(st)},{q(no)},"
                f'{q(summary + " · " + subj)},{q(subj)},{amount},'
                f"'POSTED',{q(str(payday))},{q(APPLICANT_NAME)},'',{q(APPLICANT_NAME)},"
                f'{q(DEPT)},{q(no)},' f"'',{q(ORG_CODE)},"
                f'{q(fmt_dt(finance_at))},{q(fmt_dt(finance_at))},0)')
            counters['voucher'] += 1

    # ---------- 输出 SQL ----------
    L = []
    L.append('-- 281 薪资核算全链路造数 2022-01 ~ 2026-10（58 个月），由 gen_payroll_fullchain.py 生成，勿手工编辑')
    L.append('-- 社保按部门所在城市匹配 ehr_social_config（基数×费率之和），非应发比例')
    L.append('-- social_detail 为后端同款字符串「养老480.00+医疗120.00+失业30.00+公积金420.00」，费率为0险种不输出')
    L.append('-- 幂等：固定 ID 段 + 备份 + 先删段内旧数据；创建时间按 period 次月 10 号前后分布')
    L.append('-- 强制会话字符集 utf8mb4，避免客户端 latin1 导致中文双重编码乱码')
    L.append('SET NAMES utf8mb4;')
    L.append('')

    # 备份表
    L.append('USE ehr;')
    L.append('CREATE TABLE IF NOT EXISTS bak_20261214_payroll AS SELECT * FROM ehr_payroll WHERE 1=0;')
    L.append('CREATE TABLE IF NOT EXISTS bak_20261214_payroll_item AS SELECT * FROM ehr_payroll_item WHERE 1=0;')
    L.append('INSERT INTO bak_20261214_payroll SELECT * FROM ehr_payroll '
             f'WHERE id BETWEEN {ID_PAYROLL} AND {ID_PAYROLL + counters["payroll"]} '
             'AND id NOT IN (SELECT id FROM bak_20261214_payroll);')
    L.append('INSERT INTO bak_20261214_payroll_item SELECT * FROM ehr_payroll_item '
             f'WHERE id BETWEEN {ID_ITEM} AND {ID_ITEM + counters["item"]} '
             'AND id NOT IN (SELECT id FROM bak_20261214_payroll_item);')
    L.append('USE settings;')
    for t, base, key in [('appr_instance', ID_INST, 'inst'), ('appr_task', ID_TASK, 'task'),
                         ('appr_action', ID_ACTION, 'action')]:
        L.append(f'CREATE TABLE IF NOT EXISTS bak_20261214_payroll_{t} AS SELECT * FROM {t} WHERE 1=0;')
        L.append(f'INSERT INTO bak_20261214_payroll_{t} SELECT * FROM {t} '
                 f'WHERE id BETWEEN {base} AND {base + counters[key]} '
                 f'AND id NOT IN (SELECT id FROM bak_20261214_payroll_{t});')
    L.append('USE polaris_finance;')
    for t, base, key in [('fin_ar_ap', ID_ARAP, 'arap'), ('fin_payment', ID_PAYMENT, 'payment'),
                         ('fin_voucher', ID_VOUCHER, 'voucher')]:
        L.append(f'CREATE TABLE IF NOT EXISTS bak_20261214_payroll_{t} AS SELECT * FROM {t} WHERE 1=0;')
        L.append(f'INSERT INTO bak_20261214_payroll_{t} SELECT * FROM {t} '
                 f'WHERE id BETWEEN {base} AND {base + counters[key]} '
                 f'AND id NOT IN (SELECT id FROM bak_20261214_payroll_{t});')
    L.append('')

    # 幂等删除
    L.append('SET FOREIGN_KEY_CHECKS=0;')
    L.append(f'DELETE FROM settings.appr_action WHERE id BETWEEN {ID_ACTION} AND {ID_ACTION + counters["action"]};')
    L.append(f'DELETE FROM settings.appr_task WHERE id BETWEEN {ID_TASK} AND {ID_TASK + counters["task"]};')
    L.append(f'DELETE FROM settings.appr_instance WHERE id BETWEEN {ID_INST} AND {ID_INST + counters["inst"]};')
    L.append(f'DELETE FROM polaris_finance.fin_voucher WHERE id BETWEEN {ID_VOUCHER} AND {ID_VOUCHER + counters["voucher"]};')
    L.append(f'DELETE FROM polaris_finance.fin_payment WHERE id BETWEEN {ID_PAYMENT} AND {ID_PAYMENT + counters["payment"]};')
    L.append(f'DELETE FROM polaris_finance.fin_ar_ap WHERE id BETWEEN {ID_ARAP} AND {ID_ARAP + counters["arap"]};')
    L.append(f'DELETE FROM ehr.ehr_payroll_item WHERE id BETWEEN {ID_ITEM} AND {ID_ITEM + counters["item"]};')
    L.append(f'DELETE FROM ehr.ehr_payroll WHERE id BETWEEN {ID_PAYROLL} AND {ID_PAYROLL + counters["payroll"]};')
    L.append('SET FOREIGN_KEY_CHECKS=1;')
    L.append('')

    # INSERT（明细分批，避免单条语句过大）
    meta = [
        ('ehr.ehr_payroll', 'payroll',
         'id,no,period,title,head_count,total_gross,total_deduct,total_net,applicant_id,applicant_name,dept,org_code,status,finance_status,finance_error,finance_retry_count,finance_processed_at,approval_instance_id,can_withdraw,can_delete,payable_no,payment_no,voucher_no,voucher_ss_no,deleted,created_at,updated_at'),
        ('ehr.ehr_payroll_item', 'item',
         'id,payroll_id,employee_id,emp_no,name,org_code,base,position,allowance,performance,seniority,bonus,adjustment,change_remark,gross,social,social_detail,tax,other_deduct,attendance_deduct,should_days,actual_days,leave_days,absent_days,absent_minutes,late_minutes,overtime_hours,attendance_confirmed,net,bank_account,bank_name,payment_status,confirm_status,confirmed_at,confirm_notice_at,confirm_remark,deleted,created_at,updated_at'),
        ('settings.appr_instance', 'inst',
         'id,template_id,template_code,template_version,biz_type,biz_name,biz_id,subject_id,biz_id_kind,biz_no,title,applicant_id,applicant_name,org_path,status,current_step,total_step,callback_status,form_data,page_version,deleted,created_at,updated_at,finished_at'),
        ('settings.appr_task', 'task',
         'id,instance_id,step_seq,step_name,node_id,node_seq,node_name,approver_id,approver_name,approver_source,delegate_owner_id,delegate_owner_name,task_kind,status,approve_mode,seq_in_node,opinion,acted_at,due_at,deleted,parent_node_id,branch_path,depth,created_at,updated_at'),
        ('settings.appr_action', 'action',
         'id,instance_id,task_id,step_seq,node_id,node_name,actor_id,actor_name,action,target_id,target_name,opinion,deleted,created_at,updated_at'),
        ('polaris_finance.fin_ar_ap', 'arap',
         'id,no,party,type,amount,contract_no,payment_plan_no,voucher_no,status,date,subject,summary,file_ids,payment_stage,invoice_no,invoice_type,credit_days,due_date,creator,dept,written_off_amount,org_code,created_at,updated_at,deleted'),
        ('polaris_finance.fin_payment', 'payment',
         'id,no,contract_no,party,stage,amount,summary,due_date,source_doc_no,voucher_no,settle_method,status,date,file_ids,org_code,created_at,updated_at,deleted'),
        ('polaris_finance.fin_voucher', 'voucher',
         'id,no,voucher_type,source_type,source_no,summary,subject,amount,status,date,creator,reviewer,poster,dept,contract_no,file_ids,org_code,created_at,updated_at,deleted'),
    ]
    for table, key, cols in meta:
        rows = batches[key]
        if not rows:
            continue
        L.append(f'-- {table}: {len(rows)} rows')
        step = 300 if key == 'item' else 500
        for i in range(0, len(rows), step):
            chunk = rows[i:i + step]
            L.append(f'INSERT INTO {table} ({cols}) VALUES\n' + ',\n'.join(chunk) + ';')
        L.append('')

    # 验证
    L.append("SELECT 'payroll' t, COUNT(*) c FROM ehr.ehr_payroll WHERE id BETWEEN "
             f'{ID_PAYROLL} AND {ID_PAYROLL + counters["payroll"]}')
    L.append('UNION ALL SELECT \'item\', COUNT(*) FROM ehr.ehr_payroll_item WHERE id BETWEEN '
             f'{ID_ITEM} AND {ID_ITEM + counters["item"]}')
    L.append('UNION ALL SELECT \'instance\', COUNT(*) FROM settings.appr_instance WHERE id BETWEEN '
             f'{ID_INST} AND {ID_INST + counters["inst"]}')
    L.append('UNION ALL SELECT \'task\', COUNT(*) FROM settings.appr_task WHERE id BETWEEN '
             f'{ID_TASK} AND {ID_TASK + counters["task"]}')
    L.append('UNION ALL SELECT \'action\', COUNT(*) FROM settings.appr_action WHERE id BETWEEN '
             f'{ID_ACTION} AND {ID_ACTION + counters["action"]}')
    L.append('UNION ALL SELECT \'arap\', COUNT(*) FROM polaris_finance.fin_ar_ap WHERE id BETWEEN '
             f'{ID_ARAP} AND {ID_ARAP + counters["arap"]}')
    L.append('UNION ALL SELECT \'payment\', COUNT(*) FROM polaris_finance.fin_payment WHERE id BETWEEN '
             f'{ID_PAYMENT} AND {ID_PAYMENT + counters["payment"]}')
    L.append('UNION ALL SELECT \'voucher\', COUNT(*) FROM polaris_finance.fin_voucher WHERE id BETWEEN '
             f'{ID_VOUCHER} AND {ID_VOUCHER + counters["voucher"]};')

    with open(OUT, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(L) + '\n')
    print(f'written: {OUT}')
    print('counters:', counters)


if __name__ == '__main__':
    main()
