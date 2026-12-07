#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
一次性数据口径修正：把 2022-01~2026-11 重建批次的合同名称、项目名称改为贴近物料的真实名称，
并把原来无效的 partner_code(P-0..P-5) 指向真实且未拉黑的合作方。
同时同步 settings.appr_instance 中合同审批的 title/form_data.name，保证审批详情与合同一致。

用法：
  python rename_contract_projects_20261205.py <contract_rows.tsv> <out.sql>
输入 TSV 字段：id, no, type, signed_date, old_partner_code, material_name
"""
import sys
from collections import defaultdict

PROJECT_NAMES = {
    "XM-2022-000001": "2022年移动办公终端采购项目",
    "XM-2022-000002": "2022年存储阵列扩容建设项目",
    "XM-2022-000003": "2022年园区网络设备升级项目",
    "XM-2023-000001": "2023年笔记本电脑批量采购项目",
    "XM-2023-000002": "2023年数据中心存储扩容项目",
    "XM-2023-000003": "2023年交换机设备更新改造项目",
    "XM-2024-000001": "2024年办公笔记本替换项目",
    "XM-2024-000002": "2024年统一存储平台建设项目",
    "XM-2024-000003": "2024年核心网络设备迭代项目",
    "XM-2025-000001": "2025年移动办公设备升级项目",
    "XM-2025-000002": "2025年海量存储扩容建设项目",
    "XM-2025-000003": "2025年高速网络设备采购项目",
    "XM-2026-000001": "2026年AI办公终端采购项目",
    "XM-2026-000002": "2026年分布式存储建设项目",
    "XM-2026-000003": "2026年高速交换机采购项目",
}

# 均为 COOPERATING 且未处于 ACTIVE 黑名单的合作方
SUPPLIERS = [
    ("GYS-2026-000321", "秦芯服务器", "西安秦芯服务器科技有限公司"),
    ("GYS-2026-000304", "锐驰外设", "上海锐驰外设科技有限公司"),
    ("GYS-2026-000306", "恒电电源", "成都恒电电源科技有限公司"),
    ("GYS-2026-000325", "华辰网络", "苏州华辰网络系统有限公司"),
    ("GYS-2026-000326", "视界光影", "广州视界光影科技有限公司"),
]
CUSTOMERS = [
    ("GYS-2026-000122", "星辰信息", "西安星辰信息技术股份公司"),
    ("GYS-2026-000123", "汇通网络", "西安汇通网络科技有限公司"),
    ("GYS-2026-000126", "嘉禾网络", "广州嘉禾网络科技股份公司"),
    ("GYS-2026-000127", "腾达网络", "上海腾达网络科技股份公司"),
    ("GYS-2026-000131", "优创信息", "北京优创信息技术股份公司"),
    ("GYS-2026-000134", "信科网络", "成都信科网络科技有限责任公司"),
]


def q(value):
    return "'" + str(value).replace("\\", "\\\\").replace("'", "\\'") + "'"


def main():
    if len(sys.argv) != 3:
        raise SystemExit("usage: rename_contract_projects_20261205.py <rows.tsv> <out.sql>")
    rows_file, out_file = sys.argv[1], sys.argv[2]

    updates = []
    seen = defaultdict(int)
    with open(rows_file, encoding="utf-8") as fh:
        for line in fh:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 6:
                continue
            cid, no, typ, signed, _old_partner, material = parts[:6]
            year, month = signed[:4], int(signed[5:7])
            is_sales = typ == "SALES"
            label = "销售" if is_sales else "采购"
            pool = CUSTOMERS if is_sales else SUPPLIERS
            code, short, party = pool[int(cid) % len(pool)]
            base = f"{year}年{month}月{material}{label}合同（{short}）"
            seen[base] += 1
            if seen[base] > 1:
                name = base[:-1] + f"·第{seen[base]}批）"
            else:
                name = base
            subject = f"{material}{label}业务"
            title = f"{label}合同审批 · {name}"
            updates.append((cid, no, name, code, party, subject, title))

    lines = [
        "-- 2026-12-05 合同/项目名称口径修正（幂等，按固定 ID / biz_no 更新）",
        "-- 来源：deploy/seed/rename_contract_projects_20261205.py",
        "USE polaris_contract;",
        "",
    ]
    for code, name in PROJECT_NAMES.items():
        lines.append(f"UPDATE contract_project SET name={q(name)} WHERE code={q(code)};")
    lines.append("")
    for cid, _no, name, code, _party, subject, _title in updates:
        lines.append(
            f"UPDATE contract_header SET name={q(name)}, partner_code={q(code)}, "
            f"subject={q(subject)} WHERE id={cid};"
        )
    lines.append("")
    lines.append("USE settings;")
    lines.append("")
    for _cid, no, name, _code, _party, _subject, title in updates:
        lines.append(
            f"UPDATE appr_instance SET title={q(title)}, "
            f"form_data=JSON_SET(form_data,'$.name',{q(name)}) "
            f"WHERE biz_no={q(no)} AND biz_type IN ('contract.sales','contract.purchase');"
        )
    lines.append("")
    lines.append("USE polaris_finance;")
    lines.append("")
    for _cid, no, _name, _code, party, _subject, _title in updates:
        lines.append(f"UPDATE fin_ar_ap SET party={q(party)} WHERE contract_no={q(no)};")
    lines.append("")

    with open(out_file, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(lines))

    dup = sum(v - 1 for v in seen.values() if v > 1)
    print(f"contracts={len(updates)} projects={len(PROJECT_NAMES)} duplicate_names_added={dup}")
    print(f"sql={out_file}")


if __name__ == "__main__":
    main()
