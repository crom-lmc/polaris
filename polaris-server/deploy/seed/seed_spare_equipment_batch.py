#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""新项目 + 备用专用设备采购全链路造数（2026-12-05 ~ 2026-12-06）。

在 106 服务器执行：
    python3 /opt/polaris/seed-rebuild/seed_spare_equipment_batch.py

链路：项目档案 -> 采购计划 -> 采购合同 -> 到货验收 -> 4 节点付款计划/应付/凭证
      -> 资产入库单 -> 12 张在库（IDLE）专用设备卡片，未领用、保管人为空。
全部业务单据通过真实审批 API 发起并通过，任务补王浩然委托以便 demo 账号查看。
固定 ID / 单号，可重复执行（先清理本批次数据再重建）。
"""
import sys

sys.path.insert(0, '/opt/polaris/seed-rebuild')
import rebuild_v2 as R

q = R.q

# ---------- 固定 ID ----------
PROJECT_ID = 7300000000000016
PLAN_ID = 7390000000000760
PLAN_ITEM_ID = 7391000000000760
CONTRACT_ID = 7320000000002279
CONTRACT_ITEM_ID = 7330000000002279
ACCEPT_ID = 7340000000002279
PAYPLAN_ID = 7350000000009113
ARAP_ID = 7360000000009113
VOUCHER_ID = 7370000002000119
CARD_ID = 7400000000000119
INBOUND_ID = 7270000000000760

# ---------- 单据号 ----------
PROJECT_NO = 'XM-2026-000004'
PLAN_NO = 'CGJH-2026-000723'
CONTRACT_NO = 'HT-CG-2026-000242'
ACCEPT_NO = 'JD-20261206-000006'
INBOUND_NO = 'ZC-RK-20261206-000002'
PAY_NOS = ['FK-2026-003081', 'FK-2026-003082', 'FK-2026-003083', 'FK-2026-003084']
ARAP_NOS = ['YS-20261206-000001', 'YS-20261206-000002', 'YS-20261206-000003', 'YS-20261206-000004']
VOUCHER_NOS = ['PZ-20261206-980001', 'PZ-20261206-980002', 'PZ-20261206-980003', 'PZ-20261206-980004']
ACCEPT_VOUCHER = 'PZ-20261206-980005'

# ---------- 业务口径 ----------
PROJECT_NAME = '星辰科技（北京）有限公司终端体验项目智能会议设备备件建设专项'
CONTRACT_NAME = '2026年12月智能会议设备备件采购合同（视界光影）'
PLAN_TITLE = '2026年12月智能会议设备备件采购计划'
PARTNER_CODE = 'GYS-2026-000326'
PARTNER_NAME = '广州视界光影科技有限公司'
OWNER = '何丽'
OWNER_ACCOUNT = 7200000000000000047
ORG_CODE = 'XC0001000200010001'       # EHR PROJECT 节点：终端体验项目
DEPT_NAME = '终端体验项目'
COST_CENTER = 'XC00010002'            # 公司主体：星辰科技（北京）有限公司
APPROVER = '曾洋伟'
APPROVER_ACCOUNT = 2500000000000000031
DEMO_ACCOUNT = 2119703016825098241    # 王浩然，审批任务委托可见
BUDGET = 200000.00
D_SIGN = '2026-12-05'
D_DONE = '2026-12-06'
D_NEED = '2026-12-18'

# 物料编码/名称/规格/单位全部取 polaris_contract.contract_material 库内条目
ITEMS = [
    ('视频会议终端', '华为CloudLink Box 300 1080P', '台', 2, 23000.00, '060801000005'),
    ('4K显示器', '27英寸 3840×2160', '台', 4, 9800.00, '060401000003'),
    ('投影仪', '1080P 3600流明', '台', 3, 4600.00, '010202000014'),
    ('人脸识别摄像机', '海康威视DS-2CD7A46 400万 人脸', '台', 3, 2200.00, '060501000020'),
]
STAGES = [('PREPAY', 0.30), ('GOODS', 0.40), ('ACCEPT', 0.20), ('WARRANTY', 0.10)]
ALL_IDS = [PROJECT_ID, PLAN_ID, CONTRACT_ID, ACCEPT_ID, INBOUND_ID] + \
          list(range(PLAN_ITEM_ID, PLAN_ITEM_ID + len(ITEMS))) + \
          list(range(CONTRACT_ITEM_ID, CONTRACT_ITEM_ID + len(ITEMS))) + \
          list(range(PAYPLAN_ID, PAYPLAN_ID + 4)) + \
          list(range(ARAP_ID, ARAP_ID + 4)) + \
          list(range(VOUCHER_ID, VOUCHER_ID + 5)) + \
          list(range(CARD_ID, CARD_ID + 12))


def cleanup():
    """幂等：删除本批次固定业务数据（首次执行为空操作）。"""
    R.exec_sql('polaris_asset',
               f'DELETE FROM ast_asset_card WHERE id BETWEEN {CARD_ID} AND {CARD_ID + 11};\n'
               f'DELETE FROM ast_inbound WHERE id={INBOUND_ID};', 'spare_clean_asset')
    R.exec_sql('polaris_finance',
               f'DELETE FROM fin_ar_ap WHERE id BETWEEN {ARAP_ID} AND {ARAP_ID + 3};\n'
               f'DELETE FROM fin_voucher WHERE id BETWEEN {VOUCHER_ID} AND {VOUCHER_ID + 4};',
               'spare_clean_finance')
    R.exec_sql('polaris_contract',
               f'DELETE FROM contract_payment_plan WHERE id BETWEEN {PAYPLAN_ID} AND {PAYPLAN_ID + 3};\n'
               f'DELETE FROM contract_acceptance WHERE id={ACCEPT_ID};\n'
               f'DELETE FROM contract_item WHERE id BETWEEN {CONTRACT_ITEM_ID} AND {CONTRACT_ITEM_ID + 3};\n'
               f'DELETE FROM contract_purchase_plan_item WHERE id BETWEEN {PLAN_ITEM_ID} AND {PLAN_ITEM_ID + 3};\n'
               f'DELETE FROM contract_header WHERE id={CONTRACT_ID};\n'
               f'DELETE FROM contract_purchase_plan WHERE id={PLAN_ID};\n'
               f'DELETE FROM contract_project WHERE id={PROJECT_ID};', 'spare_clean_contract')
    # 审批按 biz_id 清理，避免重复实例；只命中本批次固定 ID
    # biz_id 是 varchar，表里混有非数字历史值，必须加引号做字符串比较
    biz = ','.join("'" + str(x) + "'" for x in
                   [PROJECT_ID, PLAN_ID, CONTRACT_ID] +
                   list(range(PAYPLAN_ID, PAYPLAN_ID + 4)) +
                   list(range(ARAP_ID, ARAP_ID + 4)))
    R.exec_sql('settings',
               f'DELETE FROM appr_action WHERE instance_id IN '
               f'(SELECT id FROM appr_instance WHERE biz_id IN ({biz}));\n'
               f'DELETE FROM appr_task WHERE instance_id IN '
               f'(SELECT id FROM appr_instance WHERE biz_id IN ({biz}));\n'
               f'DELETE FROM appr_instance WHERE biz_id IN ({biz});', 'spare_clean_appr')


def build_business():
    total = round(sum(qty * price for _, _, _, qty, price, _ in ITEMS), 2)
    ts = D_SIGN + ' 09:00:00'
    td = D_DONE + ' 09:00:00'

    # 项目档案
    R.exec_sql('polaris_contract',
               f"INSERT INTO contract_project (id,code,name,type,org_code,team_code,cost_center_code,owner,budget_amount,start_date,end_date,status,remark,created_at,updated_at,deleted) VALUES "
               f"({PROJECT_ID},{q(PROJECT_NO)},{q(PROJECT_NAME)},'INTERNAL',{q(ORG_CODE)},{q(ORG_CODE)},{q(COST_CENTER)},{q(OWNER)},{BUDGET},'2026-12-01','2026-12-31','ACTIVE',"
               f"'会议终端备件集中采购，验收后作为在库备用设备统一调拨',{q(ts)},{q(ts)},0);", 'spare_project')

    # 采购计划 + 明细
    plan_sql = [f"INSERT INTO contract_purchase_plan (id,no,title,dept,applicant,plan_date,need_date,budget_subject,status,contract_no,org_code,file_ids,created_at,updated_at,deleted) VALUES "
                f"({PLAN_ID},{q(PLAN_NO)},{q(PLAN_TITLE)},{q(DEPT_NAME)},{q(OWNER)},'{D_SIGN}','{D_NEED}','办公设备采购预算','CONVERTED',{q(CONTRACT_NO)},{q(ORG_CODE)},'',{q(ts)},{q(ts)},0);"]
    for i, (name, spec, unit, qty, price, code) in enumerate(ITEMS):
        plan_sql.append(f"INSERT INTO contract_purchase_plan_item (id,plan_no,material_code,material_name,spec,unit,qty,price,amount,org_code,created_at,updated_at,deleted) VALUES "
                        f"({PLAN_ITEM_ID+i},{q(PLAN_NO)},{q(code)},{q(name)},{q(spec)},{q(unit)},{qty},{price},{round(qty*price,2)},{q(ORG_CODE)},{q(ts)},{q(ts)},0);")
    R.exec_sql('polaris_contract', '\n'.join(plan_sql), 'spare_plan')

    # 采购合同 + 明细 + 验收
    c_sql = [f"INSERT INTO contract_header (id,no,type,name,partner_code,project_no,dept,owner,signed_date,effective_date,end_date,status,payment_terms,subject,note,budget_subject,contract_source,plan_no,org_code,file_ids,created_at,updated_at,deleted) VALUES "
             f"({CONTRACT_ID},{q(CONTRACT_NO)},'PURCHASE',{q(CONTRACT_NAME)},{q(PARTNER_CODE)},{q(PROJECT_NO)},{q(DEPT_NAME)},{q(OWNER)},'{D_SIGN}','{D_SIGN}','2027-06-30','COMPLETED',"
             f"'PREPAY 30 / GOODS 40 / ACCEPT 20 / WARRANTY 10','智能会议设备备件','','办公设备采购预算','DIRECT',{q(PLAN_NO)},{q(ORG_CODE)},'',{q(ts)},{q(ts)},0);"]
    i_sql = []
    for i, (name, spec, unit, qty, price, code) in enumerate(ITEMS):
        i_sql.append(f"INSERT INTO contract_item (id,contract_no,line_no,material_code,material_name,spec,unit,qty,price,amount,signed_qty,delivered_qty,remark,org_code,created_at,updated_at,deleted) VALUES "
                     f"({CONTRACT_ITEM_ID+i},{q(CONTRACT_NO)},{i+1},{q(code)},{q(name)},{q(spec)},{q(unit)},{qty},{price},{round(qty*price,2)},{qty},{qty},'',{q(ORG_CODE)},{q(ts)},{q(ts)},0);")
    a_sql = [f"INSERT INTO contract_acceptance (id,no,contract_no,item_id,material_code,qty,date,result,status,voucher_no,org_code,file_ids,created_at,updated_at,deleted) VALUES "
             f"({ACCEPT_ID},{q(ACCEPT_NO)},{q(CONTRACT_NO)},'1',{q(ITEMS[0][5])},12,'{D_DONE}','合格','POSTED',{q(ACCEPT_VOUCHER)},{q(ORG_CODE)},'',{q(td)},{q(td)},0);"]
    R.exec_sql('polaris_contract', '\n'.join(c_sql + i_sql + a_sql), 'spare_contract')

    # 付款计划 + 应付 + 凭证（4 节点），验收凭证单独一张
    pp_sql, arap_sql, vou_sql = [], [], []
    for i, (stage, ratio) in enumerate(STAGES):
        amount = round(total * ratio, 2)
        pp_sql.append(f"INSERT INTO contract_payment_plan (id,no,contract_no,direction,stage,due_date,amount,settled_amount,summary,source_doc_no,voucher_no,status,org_code,file_ids,created_at,updated_at,deleted,term_id,item_ids) VALUES "
                      f"({PAYPLAN_ID+i},{q(PAY_NOS[i])},{q(CONTRACT_NO)},'PURCHASE',{q(stage)},'{D_DONE}',{amount},{amount},{q(stage+'节点')},{q(ACCEPT_NO)},{q(VOUCHER_NOS[i])},'PAID',{q(ORG_CODE)},'',{q(td)},{q(td)},0,0,'');")
        arap_sql.append(f"INSERT INTO fin_ar_ap (id,no,party,type,amount,contract_no,payment_plan_no,voucher_no,status,date,subject,summary,payment_stage,invoice_no,invoice_type,credit_days,due_date,creator,dept,written_off_amount,org_code,created_at,updated_at,deleted) VALUES "
                        f"({ARAP_ID+i},{q(ARAP_NOS[i])},{q(PARTNER_NAME)},'AP',{amount},{q(CONTRACT_NO)},{q(PAY_NOS[i])},{q(VOUCHER_NOS[i])},'PAID','{D_DONE}','1403',"
                        f"{q('2026年12月'+stage+'节点')},{q(stage)},'', '',0,'{D_NEED}',{q(APPROVER)},{q(DEPT_NAME)},{amount},{q(ORG_CODE)},{q(td)},{q(td)},0);")
        vou_sql.append(f"INSERT INTO fin_voucher (id,no,voucher_type,source_type,source_no,summary,subject,amount,status,date,creator,reviewer,poster,dept,contract_no,file_ids,org_code,created_at,updated_at,deleted) VALUES "
                       f"({VOUCHER_ID+i},{q(VOUCHER_NOS[i])},'FK','AP',{q(PAY_NOS[i])},{q(CONTRACT_NO+' '+stage+'节点过账')},'1403',{amount},'POSTED','{D_DONE}',{q(APPROVER)},{q(APPROVER)},{q(APPROVER)},{q(DEPT_NAME)},{q(CONTRACT_NO)},'',{q(ORG_CODE)},{q(td)},{q(td)},0);")
    vou_sql.append(f"INSERT INTO fin_voucher (id,no,voucher_type,source_type,source_no,summary,subject,amount,status,date,creator,reviewer,poster,dept,contract_no,file_ids,org_code,created_at,updated_at,deleted) VALUES "
                   f"({VOUCHER_ID+4},{q(ACCEPT_VOUCHER)},'FK','AP',{q(ACCEPT_NO)},{q(CONTRACT_NO+' 到货验收过账')},'1403',{total},'POSTED','{D_DONE}',{q(APPROVER)},{q(APPROVER)},{q(APPROVER)},{q(DEPT_NAME)},{q(CONTRACT_NO)},'',{q(ORG_CODE)},{q(td)},{q(td)},0);")
    R.exec_sql('polaris_contract', '\n'.join(pp_sql), 'spare_payplan')
    R.exec_sql('polaris_finance', '\n'.join(arap_sql + vou_sql), 'spare_finance')

    # 资产入库单 + 12 张在库专用设备卡片（不领用、无保管人）
    voucher_chain = ','.join(VOUCHER_NOS)
    ap_chain = ','.join(ARAP_NOS)
    R.exec_sql('polaris_asset',
               f"INSERT INTO ast_inbound (id,no,accept_no,contract_no,item_name,spec,unit,qty,amount,supplier_name,status,org_code,created_at,updated_at,deleted,ap_no,voucher_no) VALUES "
               f"({INBOUND_ID},{q(INBOUND_NO)},{q(ACCEPT_NO)},{q(CONTRACT_NO)},'智能会议设备备件','多型号','台',12,{total},{q(PARTNER_NAME)},'INBOUNDED',{q(ORG_CODE)},{q(td)},{q(td)},0,{q(ap_chain)},{q(voucher_chain)});",
               'spare_inbound')
    card_sql = []
    n = 0
    for name, spec, unit, qty, price, code in ITEMS:
        for _ in range(qty):
            n += 1
            card_sql.append(f"INSERT INTO ast_asset_card (id,asset_no,name,category,spec,unit,original_value,dept_name,custodian,status,source_no,accept_no,contract_no,voucher_no,org_code,created_at,updated_at,deleted) VALUES "
                            f"({CARD_ID+n-1},{q(f'ZC-20261206-{n:06d}')},{q(name)},'SPECIAL',{q(spec)},{q(unit)},{price},{q(DEPT_NAME)},'','IDLE',{q(INBOUND_NO)},{q(ACCEPT_NO)},{q(CONTRACT_NO)},{q(voucher_chain)},{q(ORG_CODE)},{q(td)},{q(td)},0);")
    R.exec_sql('polaris_asset', '\n'.join(card_sql), 'spare_cards')

    # 编码规则推进，避免后续生成撞号
    R.exec_sql('settings', '\n'.join([
        "UPDATE cfg_code_rule SET last_no=723,last_period='202612' WHERE id=11408;",
        "UPDATE cfg_code_rule SET last_no=242,last_period='202612' WHERE id=11409;",
        "UPDATE cfg_code_rule SET last_no=6,last_period='20261206' WHERE id=11410;",
        "UPDATE cfg_code_rule SET last_no=3084,last_period='202612' WHERE id=11417;",
        "UPDATE cfg_code_rule SET last_no=4,last_period='20261206' WHERE id=11404;",
        "UPDATE cfg_code_rule SET last_no=980005,last_period='20261206' WHERE id=11405;",
        "UPDATE cfg_code_rule SET last_no=12,last_period='20261206' WHERE id=11802;",
        "UPDATE cfg_code_rule SET last_no=2,last_period='20261206' WHERE id=11803;",
    ]), 'spare_code_rule')
    return total


def build_approvals(total):
    iids = []

    def one(biz_type, biz_id, biz_no, title, form,
            applicant=OWNER_ACCOUNT, applicant_name=OWNER):
        iid = R.start_approve(biz_type, biz_id, biz_no, title, applicant, applicant_name,
                              form, APPROVER_ACCOUNT, APPROVER)
        if not iid:
            print(f'[WARN] approval failed: {biz_type} {biz_no}', file=sys.stderr)
        else:
            iids.append(str(iid))
        return iid

    one('contract.project', PROJECT_ID, PROJECT_NO, f'项目档案 {PROJECT_NO} {PROJECT_NAME}',
        dict(no=PROJECT_NO, bizNo=PROJECT_NO, bizType='contract.project', name=PROJECT_NAME,
             dept=ORG_CODE, orgPath=ORG_CODE, applicant=OWNER, status='ACTIVE',
             **{'contract_project.code': PROJECT_NO, 'contract_project.name': PROJECT_NAME,
                'contract_project.type': 'INTERNAL', 'contract_project.owner': OWNER,
                'contract_project.status': 'ACTIVE', 'contract_project.org_code': ORG_CODE,
                'contract_project.team_code': ORG_CODE, 'contract_project.cost_center_code': COST_CENTER,
                'contract_project.budget_amount': BUDGET, 'contract_project.start_date': '2026-12-01',
                'contract_project.end_date': '2026-12-31', 'contract_project.remark': ''}))

    one('contract.plan', PLAN_ID, PLAN_NO, f'采购计划 · {PLAN_NO}',
        dict(no=PLAN_NO, bizNo=PLAN_NO, title=PLAN_TITLE, contractNo=CONTRACT_NO, dept=DEPT_NAME,
             applicant=OWNER, amount=total))

    one('contract.purchase', CONTRACT_ID, CONTRACT_NO, f'采购合同审批 · {CONTRACT_NAME}',
        dict(no=CONTRACT_NO, bizNo=CONTRACT_NO, name=CONTRACT_NAME, dept=DEPT_NAME, owner=OWNER,
             partner=PARTNER_NAME, projectNo=PROJECT_NO, amount=total))

    for i, (stage, ratio) in enumerate(STAGES):
        amount = round(total * ratio, 2)
        # 部门负责人节点按 FIELD:dept:ORG 解析审批人，必须带真实组织编码；
        # 发起人也用项目所属业务负责人，避免财务中心无部门负责人导致 BLOCK。
        org_form = dict(dept=ORG_CODE, orgPath=ORG_CODE, applicant=OWNER)
        one('contract.payment', PAYPLAN_ID + i, PAY_NOS[i], f'付款计划审批 · {PAY_NOS[i]}',
            dict(no=PAY_NOS[i], bizNo=PAY_NOS[i], stage=stage, amount=amount,
                 contractNo=CONTRACT_NO, **org_form))
        one('finance.ar_ap', ARAP_ID + i, ARAP_NOS[i], f'应付审批 · {PARTNER_NAME}',
            dict(no=ARAP_NOS[i], bizNo=ARAP_NOS[i], type='AP', party=PARTNER_NAME,
                 amount=amount, contractNo=CONTRACT_NO, **org_form))

    if iids:
        R.exec_sql('settings',
                   f'UPDATE appr_task SET delegate_owner_id={DEMO_ACCOUNT}, '
                   f"delegate_owner_name='王浩然' WHERE instance_id IN ({','.join(iids)}) AND deleted=0;",
                   'spare_appr_delegate')
    return iids


def verify(total, iids):
    rows = R.query_rows('polaris_asset',
                        "SELECT status,category,COUNT(*) FROM ast_asset_card WHERE id BETWEEN "
                        f"{CARD_ID} AND {CARD_ID+11} AND deleted=0 GROUP BY status,category;")
    print(f'[verify] cards: {rows}')
    appr = R.query_rows('settings',
                        'SELECT biz_type,appr_no,status FROM appr_instance WHERE id IN '
                        f"({','.join(iids)}) ORDER BY id;" if iids else 'SELECT 1 WHERE 0;')
    print(f'[verify] approvals: {len(appr)}/{len(iids)}')
    for r in appr:
        print('  ', '\t'.join(r))
    print(f'[verify] amount={total} budget={BUDGET} execute_rate={round(total/BUDGET*100,1)}%')


def main():
    print(f'=== spare equipment batch: {PROJECT_NO} / {CONTRACT_NO} ===')
    cleanup()
    total = build_business()
    iids = build_approvals(total)
    verify(total, iids)
    print('=== documents ===')
    print(f'项目: {PROJECT_NO} / {PROJECT_NAME}')
    print(f'采购计划: {PLAN_NO} / {PLAN_TITLE}')
    print(f'采购合同: {CONTRACT_NO} / {CONTRACT_NAME}')
    print(f'验收单: {ACCEPT_NO}')
    print(f'付款计划: {", ".join(PAY_NOS)}')
    print(f'应付单: {", ".join(ARAP_NOS)}')
    print(f'凭证: {", ".join(VOUCHER_NOS + [ACCEPT_VOUCHER])}')
    print(f'入库单: {INBOUND_NO}')
    print(f'资产卡片: ZC-20261206-000001 ~ ZC-20261206-000012 (12 张 IDLE，未领用)')


if __name__ == '__main__':
    main()
