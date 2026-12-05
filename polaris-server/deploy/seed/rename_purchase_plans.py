"""把采购计划名从「第N批XX部物资采购计划」改成关联合同名的业务口径。

例：合同 2026年11月存储阵列采购合同（华辰网络）
    计划 2026年11月存储阵列采购计划

规则：取合同名 → 去掉末尾「（供应商/批次）」→ 「采购合同」改「采购计划」。
只更新 title，不动计划号/状态/审批单（审批标题用的是计划号，无需同步）。

用法：
1) 先从线上导出映射（本地临时文件 .workbuddy/tmp_plan_contract.tsv）：
   SELECT p.no,h.name FROM contract_purchase_plan p
     JOIN contract_header h ON h.no=p.contract_no AND h.deleted=0 WHERE p.deleted=0;
2) python rename_purchase_plans.py → 生成 rename_purchase_plans.sql
"""
from __future__ import annotations

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
SRC = ROOT / ".workbuddy" / "tmp_plan_contract.tsv"
OUT = ROOT / "polaris-server" / "deploy" / "seed" / "rename_purchase_plans.sql"


def q(v: str) -> str:
    return "'" + v.replace("\\", "\\\\").replace("'", "''") + "'"


def plan_title(contract_name: str) -> str:
    name = contract_name.strip()
    # 去掉末尾全角括号内容（供应商名 / ·第N批）
    name = re.sub(r"（[^）]*）\s*$", "", name)
    # 合同 → 计划（只替换业务后缀，避免误伤其他位置的「合同」）
    name = re.sub(r"采购合同\s*$", "采购计划", name)
    return name


def main() -> None:
    rows: list[tuple[str, str]] = []
    for line in SRC.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) < 2 or not parts[1].strip():
            continue
        rows.append((parts[0].strip(), plan_title(parts[1])))

    sql = [
        "-- 采购计划名按关联合同名重写（由 deploy/seed/rename_purchase_plans.py 生成）",
        "-- 幂等：重跑得到相同 title；只改 title，不动计划号/状态/审批。",
        "CREATE TABLE IF NOT EXISTS polaris_contract.bak_216_purchase_plan_title AS",
        "SELECT no, title FROM polaris_contract.contract_purchase_plan WHERE 1 = 0;",
        "DELETE FROM polaris_contract.bak_216_purchase_plan_title;",
        "INSERT INTO polaris_contract.bak_216_purchase_plan_title (no, title)",
        "SELECT no, title FROM polaris_contract.contract_purchase_plan WHERE deleted = 0;",
        "",
    ]
    for no, title in rows:
        sql.append(f"UPDATE polaris_contract.contract_purchase_plan SET title = {q(title)} WHERE no = {q(no)} AND deleted = 0;")
    sql += [
        "",
        "SELECT COUNT(*) AS renamed, SUM(title LIKE '%采购计划' AND title NOT LIKE '%第%批%') AS clean FROM polaris_contract.contract_purchase_plan WHERE deleted = 0;",
    ]
    OUT.write_text("\n".join(sql) + "\n", encoding="utf-8", newline="\r\n")
    print(f"generated {len(rows)} updates -> {OUT}")
    print("samples:", rows[:3], rows[-2:])


if __name__ == "__main__":
    main()
