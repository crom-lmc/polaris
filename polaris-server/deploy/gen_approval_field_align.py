# -*- coding: utf-8 -*-
"""生成 269 审批单字段对齐 SQL：结构化修改三个薪资审批场景的 JSON，避免手写错。
源 JSON 取生产库 2026-12-14 查询基准；WHERE 用改写前的精确值保证幂等。
"""
import json

def dumps(obj):
    return json.dumps(obj, ensure_ascii=False, separators=(',', ':'))

ENTITY_ORG = {
    "kind": "ENTITY",
    "entity": {
        "appCode": "ehr",
        "table": "ehr_org_node",
        "valueField": "code",
        "labelField": "name",
        "keywordField": "name",
    },
}

# ---------- 生产库基准（改写前）----------
chg_form_old = [{"code": c, "name": n, "dataType": t} for c, n, t in [
    ("changeId", "异动ID", "STRING"), ("employeeId", "异动员工ID", "STRING"),
    ("empNo", "工号", "STRING"), ("name", "姓名", "STRING"),
    ("dept", "所属部门", "STRING"), ("period", "归属月份", "STRING"),
    ("type", "异动类型", "STRING"), ("typeName", "异动类型名称", "STRING"),
    ("reason", "事由", "STRING"), ("amount", "金额", "NUMBER"),
    ("signedAmount", "核算符号金额", "NUMBER"),
]]
chg_field_old = [
    {"code": "empNo", "name": "工号", "source": "FORM", "format": "text"},
    {"code": "name", "name": "姓名", "source": "FORM", "format": "text"},
    {"code": "dept", "name": "所属部门", "source": "FORM", "format": "text"},
    {"code": "period", "name": "归属月份", "source": "FORM", "format": "text"},
    {"code": "typeName", "name": "异动类型", "source": "FORM", "format": "text"},
    {"code": "reason", "name": "事由", "source": "FORM", "format": "text"},
    {"code": "amount", "name": "金额", "source": "FORM", "format": "money"},
    {"code": "applicantName", "name": "申请人", "source": "SYSTEM", "format": "text"},
]
chg_page_old = {
    "renderMode": "SECTIONS", "width": "M", "titleTpl": "{bizName} · {applicantName}", "tipExpr": "",
    "sections": [{"key": "change", "title": "薪资异动信息", "columns": 2, "emphasis": True,
                  "fields": [
        {"key": "empNo", "label": "工号", "source": "FORM", "format": "text"},
        {"key": "name", "label": "姓名", "source": "FORM", "format": "text"},
        {"key": "dept", "label": "所属部门", "source": "FORM", "format": "text"},
        {"key": "period", "label": "归属月份", "source": "FORM", "format": "text"},
        {"key": "typeName", "label": "异动类型", "source": "FORM", "format": "text"},
        {"key": "reason", "label": "事由", "source": "FORM", "format": "text"},
        {"key": "amount", "label": "金额", "source": "FORM", "format": "money"},
        {"key": "applicantName", "label": "申请人", "source": "SYSTEM", "format": "text"},
    ]}],
    "actions": ["APPROVE", "REJECT", "TRANSFER", "ADD_SIGN", "VIEW_LOG"],
}

# ---------- 目标：异动补 3 字段 + dept 中文名 ----------
chg_form_new = [dict(x) for x in chg_form_old]
for f in chg_form_new:
    if f["code"] == "dept":
        f["valueSource"] = ENTITY_ORG
chg_form_new += [
    {"code": "occurrenceDate", "name": "发生日期", "dataType": "STRING"},
    {"code": "sourceNo", "name": "奖项/来源单号", "dataType": "STRING"},
    {"code": "remark", "name": "备注", "dataType": "STRING"},
]
chg_field_new = [dict(x) for x in chg_field_old]
for f in chg_field_new:
    if f["code"] == "dept":
        f["valueSource"] = ENTITY_ORG
chg_field_new.insert(-1, {"code": "occurrenceDate", "name": "发生日期", "source": "FORM", "format": "text"})
chg_field_new.insert(-1, {"code": "sourceNo", "name": "奖项/来源单号", "source": "FORM", "format": "text"})
chg_field_new.insert(-1, {"code": "remark", "name": "备注", "source": "FORM", "format": "text"})
chg_page_new = json.loads(json.dumps(chg_page_old))
fs = chg_page_new["sections"][0]["fields"]
idx = next(i for i, f in enumerate(fs) if f["key"] == "applicantName")
fs[idx:idx] = [
    {"key": "occurrenceDate", "label": "发生日期", "source": "FORM", "format": "text"},
    {"key": "sourceNo", "label": "奖项/来源单号", "source": "FORM", "format": "text"},
    {"key": "remark", "label": "备注", "source": "FORM", "format": "text"},
]

# ---------- 档案：orgCode 中文名 ----------
arc_form_old = json.loads('[{"code":"archiveId","name":"档案ID","dataType":"STRING"},{"code":"employeeId","name":"员工ID","dataType":"STRING"},{"code":"empNo","name":"工号","dataType":"STRING"},{"code":"name","name":"姓名","dataType":"STRING"},{"code":"orgCode","name":"部门编码","dataType":"STRING"},{"code":"baseSalary","name":"基本工资","dataType":"NUMBER"},{"code":"positionSalary","name":"岗位工资","dataType":"NUMBER"},{"code":"allowance","name":"补贴","dataType":"NUMBER"},{"code":"performanceSalary","name":"绩效","dataType":"NUMBER"},{"code":"senioritySalary","name":"工龄","dataType":"NUMBER"},{"code":"effectiveFrom","name":"生效日期","dataType":"STRING"},{"code":"bankAccount","name":"工资卡号","dataType":"STRING"},{"code":"bankName","name":"开户行","dataType":"STRING"},{"code":"bankBranch","name":"支行","dataType":"STRING"},{"code":"changeType","name":"类型","dataType":"STRING"},{"code":"changeRemark","name":"变更事由","dataType":"STRING"}]')
arc_field_old = json.loads('[{"code":"empNo","name":"工号","source":"FORM","format":"text"},{"code":"name","name":"姓名","source":"FORM","format":"text"},{"code":"orgCode","name":"部门编码","source":"FORM","format":"text"},{"code":"baseSalary","name":"基本工资","source":"FORM","format":"money"},{"code":"positionSalary","name":"岗位工资","source":"FORM","format":"money"},{"code":"allowance","name":"补贴","source":"FORM","format":"money"},{"code":"performanceSalary","name":"绩效","source":"FORM","format":"money"},{"code":"senioritySalary","name":"工龄","source":"FORM","format":"money"},{"code":"effectiveFrom","name":"生效日期","source":"FORM","format":"text"},{"code":"bankAccount","name":"工资卡号","source":"FORM","format":"text"},{"code":"bankName","name":"开户行","source":"FORM","format":"text"},{"code":"changeType","name":"类型","source":"FORM","format":"text"},{"code":"changeRemark","name":"变更事由","source":"FORM","format":"text"},{"code":"applicantName","name":"申请人","source":"SYSTEM","format":"text"}]')
arc_page_old = json.loads('{"renderMode":"SECTIONS","width":"M","titleTpl":"{bizName} · {name}","tipExpr":"","sections":[{"key":"archive","title":"薪资档案信息","columns":2,"emphasis":true,"fields":[{"key":"empNo","label":"工号","source":"FORM","format":"text"},{"key":"name","label":"姓名","source":"FORM","format":"text"},{"key":"orgCode","label":"部门编码","source":"FORM","format":"text"},{"key":"baseSalary","label":"基本工资","source":"FORM","format":"money"},{"key":"positionSalary","label":"岗位工资","source":"FORM","format":"money"},{"key":"allowance","label":"补贴","source":"FORM","format":"money"},{"key":"performanceSalary","label":"绩效","source":"FORM","format":"money"},{"key":"senioritySalary","label":"工龄","source":"FORM","format":"money"},{"key":"effectiveFrom","label":"生效日期","source":"FORM","format":"text"},{"key":"bankAccount","label":"工资卡号","source":"FORM","format":"text"},{"key":"bankName","label":"开户行","source":"FORM","format":"text"},{"key":"changeType","label":"类型","source":"FORM","format":"text"},{"key":"changeRemark","label":"变更事由","source":"FORM","format":"text"},{"key":"applicantName","label":"申请人","source":"SYSTEM","format":"text"}]}],"actions":["APPROVE","REJECT","TRANSFER","ADD_SIGN","VIEW_LOG"]}')
arc_form_new = json.loads(json.dumps(arc_form_old))
for f in arc_form_new:
    if f["code"] == "orgCode":
        f["name"] = "部门"
        f["valueSource"] = ENTITY_ORG
arc_field_new = json.loads(json.dumps(arc_field_old))
for f in arc_field_new:
    if f["code"] == "orgCode":
        f["name"] = "部门"
        f["valueSource"] = ENTITY_ORG
arc_page_new = json.loads(json.dumps(arc_page_old))
for f in arc_page_new["sections"][0]["fields"]:
    if f["key"] == "orgCode":
        f["label"] = "部门"

# ---------- 核算：补 title ----------
pay_form_old = json.loads('[{"code":"payrollId","name":"薪资单ID","dataType":"STRING"},{"code":"no","name":"薪资单号","dataType":"STRING"},{"code":"period","name":"核算月份","dataType":"STRING"},{"code":"dept","name":"制单部门","dataType":"STRING"},{"code":"headCount","name":"人数","dataType":"NUMBER"},{"code":"totalGross","name":"应发合计","dataType":"NUMBER"},{"code":"totalDeduct","name":"扣款合计","dataType":"NUMBER"},{"code":"totalNet","name":"实发合计","dataType":"NUMBER"}]')
pay_field_old = json.loads('[{"code":"no","name":"薪资单号","source":"FORM","format":"text"},{"code":"period","name":"核算月份","source":"FORM","format":"text"},{"code":"dept","name":"制单部门","source":"FORM","format":"text"},{"code":"headCount","name":"人数","source":"FORM","format":"text"},{"code":"totalGross","name":"应发合计","source":"FORM","format":"money"},{"code":"totalDeduct","name":"扣款合计","source":"FORM","format":"money"},{"code":"totalNet","name":"实发合计","source":"FORM","format":"money"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]')
pay_page_old = json.loads('{"renderMode":"SECTIONS","width":"M","titleTpl":"{bizName} · {applicantName}","tipExpr":"","sections":[{"key":"payroll","title":"薪资核算信息","columns":2,"emphasis":true,"fields":[{"key":"no","label":"薪资单号","source":"FORM","format":"text"},{"key":"period","label":"核算月份","source":"FORM","format":"text"},{"key":"dept","label":"制单部门","source":"FORM","format":"text"},{"key":"headCount","label":"人数","source":"FORM","format":"text"},{"key":"totalGross","label":"应发合计","source":"FORM","format":"money"},{"key":"totalDeduct","label":"扣款合计","source":"FORM","format":"money"},{"key":"totalNet","label":"实发合计","source":"FORM","format":"money"},{"key":"submitter","label":"提交人","source":"SYSTEM","format":"text"}]}],"actions":["APPROVE","REJECT","TRANSFER","ADD_SIGN","VIEW_LOG"]}')
pay_form_new = [dict(pay_form_old[1]), {"code": "title", "name": "标题", "dataType": "STRING"}] + pay_form_old[2:]
pay_field_new = [dict(pay_field_old[0]), {"code": "title", "name": "标题", "source": "FORM", "format": "text"}] + pay_field_old[1:]
pay_page_new = json.loads(json.dumps(pay_page_old))
pf = pay_page_new["sections"][0]["fields"]
pf.insert(1, {"key": "title", "label": "标题", "source": "FORM", "format": "text"})

# ---------- 校验幂等基准串自洽 ----------
assert dumps(chg_form_old) == dumps(json.loads(dumps(chg_form_old)))
assert len([f for f in chg_form_new if f["code"] == "occurrenceDate"]) == 1
assert len([f for f in arc_form_new if f.get("valueSource")]) == 1
assert len([f for f in pay_field_new if f["code"] == "title"]) == 1

def q(s):
    """SQL 单引号转义"""
    return s.replace("'", "''")

out = []
out.append("-- 269 薪资审批单字段对齐业务单据（2026-12-14）")
out.append("-- 需求：薪资管理三个审批业务的审批单字段与原业务单据一致，不一致的调整。")
out.append("--   ① 薪资异动：审批单补「发生日期 / 奖项(来源)单号 / 备注」，部门编码按 ENTITY 显示中文部门名；")
out.append("--   ② 薪资档案：部门编码按 ENTITY 显示中文部门名（label 改「部门」，落库仍编码）；")
out.append("--   ③ 薪资核算：审批单补「标题」。")
out.append("-- 值域方案参考 98-contract-project-org-name-mapping.sql：form_schema 业务点挂 valueSource ENTITY，")
out.append("--   服务端 decorateDisplayValues 把编码翻译成中文写 labels，前端优先显示；无需重启 settings。")
out.append("-- 幂等：WHERE 用改写前 JSON 精确匹配，复跑旧值已不存在影响 0 行；改前备份两表。执行库 settings。")
out.append("")
out.append("USE settings;")
out.append("")
out.append("-- 0) 备份（幂等：表不存在才建，保留首次改写前快照）")
out.append("CREATE TABLE IF NOT EXISTS cfg_biz_scene_bak_20261214_align AS SELECT * FROM cfg_biz_scene WHERE 1=0;")
out.append("INSERT INTO cfg_biz_scene_bak_20261214_align SELECT * FROM cfg_biz_scene WHERE id IN (9333,9334,9335) AND NOT EXISTS (SELECT 1 FROM cfg_biz_scene_bak_20261214_align b WHERE b.id=cfg_biz_scene.id);")
out.append("CREATE TABLE IF NOT EXISTS cfg_approval_page_bak_20261214_align AS SELECT * FROM cfg_approval_page WHERE 1=0;")
out.append("INSERT INTO cfg_approval_page_bak_20261214_align SELECT * FROM cfg_approval_page WHERE id IN (2129130000000000031,2129150000000000031,2129170000000000031) AND NOT EXISTS (SELECT 1 FROM cfg_approval_page_bak_20261214_align b WHERE b.id=cfg_approval_page.id);")
out.append("")
out.append("-- 1) 薪资异动 9334：form_schema 补 3 字段 + dept valueSource")
out.append("UPDATE cfg_biz_scene SET form_schema='%s', updated_at=NOW() WHERE id=9334 AND deleted=0 AND form_schema='%s';" % (q(dumps(chg_form_new)), q(dumps(chg_form_old))))
out.append("-- 1) 薪资异动 9334：field_schema 补 3 字段 + dept valueSource")
out.append("UPDATE cfg_biz_scene SET field_schema='%s', updated_at=NOW() WHERE id=9334 AND deleted=0 AND field_schema='%s';" % (q(dumps(chg_field_new)), q(dumps(chg_field_old))))
out.append("-- 1) 薪资异动 page：补 3 字段")
out.append("UPDATE cfg_approval_page SET config='%s', updated_at=NOW() WHERE id=2129150000000000031 AND deleted=0 AND config='%s';" % (q(dumps(chg_page_new)), q(dumps(chg_page_old))))
out.append("")
out.append("-- 2) 薪资档案 9335：form_schema 的部门编码→部门 + valueSource")
out.append("UPDATE cfg_biz_scene SET form_schema='%s', updated_at=NOW() WHERE id=9335 AND deleted=0 AND form_schema='%s';" % (q(dumps(arc_form_new)), q(dumps(arc_form_old))))
out.append("-- 2) 薪资档案 9335：field_schema 部门编码→部门 + valueSource")
out.append("UPDATE cfg_biz_scene SET field_schema='%s', updated_at=NOW() WHERE id=9335 AND deleted=0 AND field_schema='%s';" % (q(dumps(arc_field_new)), q(dumps(arc_field_old))))
out.append("-- 2) 薪资档案 page：部门编码→部门")
out.append("UPDATE cfg_approval_page SET config='%s', updated_at=NOW() WHERE id=2129170000000000031 AND deleted=0 AND config='%s';" % (q(dumps(arc_page_new)), q(dumps(arc_page_old))))
out.append("")
out.append("-- 3) 薪资核算 9333：form_schema 补标题")
out.append("UPDATE cfg_biz_scene SET form_schema='%s', updated_at=NOW() WHERE id=9333 AND deleted=0 AND form_schema='%s';" % (q(dumps(pay_form_new)), q(dumps(pay_form_old))))
out.append("-- 3) 薪资核算 9333：field_schema 补标题")
out.append("UPDATE cfg_biz_scene SET field_schema='%s', updated_at=NOW() WHERE id=9333 AND deleted=0 AND field_schema='%s';" % (q(dumps(pay_field_new)), q(dumps(pay_field_old))))
out.append("-- 3) 薪资核算 page：补标题")
out.append("UPDATE cfg_approval_page SET config='%s', updated_at=NOW() WHERE id=2129130000000000031 AND deleted=0 AND config='%s';" % (q(dumps(pay_page_new)), q(dumps(pay_page_old))))
out.append("")
out.append("-- 4) 核对")
out.append("SELECT id, JSON_LENGTH(form_schema_json) FROM (SELECT id, CAST(form_schema AS JSON) form_schema_json FROM cfg_biz_scene WHERE id IN (9333,9334,9335)) t;")
out.append("SELECT id, LENGTH(config) cfg_len FROM cfg_approval_page WHERE id IN (2129130000000000031,2129150000000000031,2129170000000000031);")
out.append("SELECT 'change fields' k, JSON_LENGTH(JSON_EXTRACT(config,'$.sections[0].fields')) n FROM cfg_approval_page WHERE id=2129150000000000031")
out.append("UNION ALL SELECT 'archive fields', JSON_LENGTH(JSON_EXTRACT(config,'$.sections[0].fields')) FROM cfg_approval_page WHERE id=2129170000000000031")
out.append("UNION ALL SELECT 'payroll fields', JSON_LENGTH(JSON_EXTRACT(config,'$.sections[0].fields')) FROM cfg_approval_page WHERE id=2129130000000000031;")

sql = "\n".join(out) + "\n"
with open("F:/code/polaris/polaris-server/deploy/sql/269-salary-approval-field-align.sql", "w", encoding="utf-8", newline="\n") as f:
    f.write(sql)
print("written, bytes=", len(sql))
print("--- preview field counts ---")
print("chg_form", len(chg_form_new), "chg_field", len(chg_field_new), "chg_page_fields", len(chg_page_new["sections"][0]["fields"]))
print("arc_form", len(arc_form_new), "arc_field", len(arc_field_new), "arc_page_fields", len(arc_page_new["sections"][0]["fields"]))
print("pay_form", len(pay_form_new), "pay_field", len(pay_field_new), "pay_page_fields", len(pay_page_new["sections"][0]["fields"]))
