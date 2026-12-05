#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""以真实审批单为模板 clone，补齐付款/收款/应收应付审批单（结构与真实API生成完全一致）。"""
import sys, json, time, subprocess
sys.path.insert(0, '/opt/polaris/seed-rebuild')
import rebuild_v2 as R

samples = json.load(open('/tmp/appr_samples.json'))
# 列顺序: id,template_id,template_code,template_version,biz_name,title,applicant_id,applicant_name,org_path,form_data,snapshot,table_bindings,page_version,callback_url
COL = ['id','template_id','template_code','template_version','biz_name','title','applicant_id',
       'applicant_name','org_path','form_data','snapshot','table_bindings','page_version','callback_url']

def clone_for(biz_type, biz_rows, biz_field_no, prefix):
    """biz_rows: [(biz_id, no, extra...)]，以 samples[biz_type] 为模板 clone。"""
    s = dict(zip(COL, samples[biz_type]))
    inst_sql = []; task_sql = []; act_sql = []
    # 取模板的 task/action 结构
    sid = s['id']
    tasks = R.query_rows('settings', f"SELECT step_seq,step_name,node_id,node_seq,node_name,approver_id,approver_name,approver_source,delegate_owner_id,delegate_owner_name,task_kind,approve_mode,seq_in_node,opinion,acted_at,branch_path,depth FROM appr_task WHERE instance_id={sid} AND deleted=0;")
    acts = R.query_rows('settings', f"SELECT step_seq,node_id,node_name,actor_id,actor_name,action,target_id,target_name,opinion FROM appr_action WHERE instance_id={sid} AND deleted=0;")
    iid = 7800000000000000 + {'contract.payment':0,'contract.receipt':10000000,'finance.ar_ap':20000000}[biz_type]
    tid = 7900000000000000 + {'contract.payment':0,'contract.receipt':10000000,'finance.ar_ap':20000000}[biz_type]
    aid = 7950000000000000 + {'contract.payment':0,'contract.receipt':10000000,'finance.ar_ap':20000000}[biz_type]
    cnt = 0
    for br in biz_rows:
        bid, no = br[0], br[1]
        iid += 1
        # form_data: 替换 no/bizNo 为当前单据号
        try:
            fd = json.loads(s['form_data'])
        except Exception:
            fd = {}
        old_no = fd.get('no', '')
        fd_str = s['form_data'].replace(json.dumps(old_no, ensure_ascii=False), json.dumps(no, ensure_ascii=False))
        title = str(s['title']).replace(old_no, no)
        inst_sql.append(f"INSERT INTO settings.appr_instance (id,template_id,template_code,template_version,biz_type,biz_name,biz_id,subject_id,biz_id_kind,biz_no,appr_no,title,applicant_id,applicant_name,applicant_org_id,org_path,form_data,snapshot,table_bindings,page_version,status,current_step,total_step,callback_status,callback_url,finished_at,deleted,created_at,updated_at) VALUES "
                        f"({iid},{s['template_id']},{R.q(s['template_code'])},{s['template_version']},{R.q(biz_type)},{R.q(s['biz_name'])},{R.q(bid)},{R.q(bid)},'DOC',{R.q(no)},{R.q(f'SP-CLONE-{iid}')},{R.q(title)},{s['applicant_id']},{R.q(s['applicant_name'])},NULL,{R.q(s['org_path'])},{R.q(fd_str)},{R.q(s['snapshot'])},{R.q(s['table_bindings']) if s['table_bindings'] else 'NULL'},{s['page_version'] or 'NULL'},1,1,1,2,'',NOW(),0,NOW(),NOW());")
        for t in tasks:
            tid += 1
            acted = R.q(t[14]) if t[14] else 'NULL'
            task_sql.append(f"INSERT INTO settings.appr_task (id,instance_id,step_seq,step_name,node_id,node_seq,node_name,approver_id,approver_name,approver_source,delegate_owner_id,delegate_owner_name,task_kind,status,approve_mode,seq_in_node,opinion,acted_at,branch_path,depth,deleted,created_at,updated_at) VALUES "
                            f"({tid},{iid},{t[0]},{R.q(t[1])},{t[2] or 'NULL'},{t[3]},{R.q(t[4])},{t[5]},{R.q(t[6])},{R.q(t[7])},{t[8] or 'NULL'},{R.q(t[9])},{R.q(t[10])},1,{R.q(t[11])},{t[12]},{R.q(t[13])},{acted},{R.q(t[15])},{t[16]},0,NOW(),NOW());")
        for a in acts:
            aid += 1
            act_sql.append(f"INSERT INTO settings.appr_action (id,instance_id,task_id,step_seq,node_id,node_name,actor_id,actor_name,action,target_id,target_name,opinion,deleted,created_at,updated_at) VALUES "
                           f"({aid},{iid},NULL,{a[0]},{a[1] or 'NULL'},{R.q(a[2])},{a[3]},{R.q(a[4])},{R.q(a[5])},{a[6] or 'NULL'},{R.q(a[7])},{R.q(a[8])},0,NOW(),NOW());")
        cnt += 1
    # 分批写入
    for name, rows in [('inst',inst_sql),('task',task_sql),('act',act_sql)]:
        if rows:
            path=f'/tmp/_clone_{biz_type}_{name}.sql'
            with open(path,'w',encoding='utf-8') as f: f.write('\n'.join(rows))
            with open(path,'rb') as fh:
                p=subprocess.run(R.MYSQL_CMD,stdin=fh,capture_output=True,text=True)
            print(f"  {biz_type} {name}: {len(rows)} rc={p.returncode} {p.stderr[:100]}")
    return cnt

def main():
    t0=time.time()
    # 付款/收款：取所有 payment_plan
    plans = R.query_rows('polaris_contract','SELECT id,no,direction FROM contract_payment_plan WHERE deleted=0;')
    pay = [(r[0],r[1]) for r in plans if r[2]=='PURCHASE']
    rec = [(r[0],r[1]) for r in plans if r[2]=='SALES']
    araps = R.query_rows('polaris_finance','SELECT id,no FROM fin_ar_ap WHERE deleted=0;')
    arap = [(r[0],r[1]) for r in araps]
    total=0
    total+=clone_for('contract.payment',pay,'no','FK')
    total+=clone_for('contract.receipt',rec,'no','SK')
    total+=clone_for('finance.ar_ap',arap,'no','YS')
    print(f'[clone approval] total={total} in {time.time()-t0:.0f}s')

if __name__=='__main__':
    main()
