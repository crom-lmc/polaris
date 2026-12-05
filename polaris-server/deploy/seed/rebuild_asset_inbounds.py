#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""重建资产入库单：按采购合同验收单 1:1 生成，supplier_name 取合同往来单位。

在 106 服务器执行。幂等：已有未删除入库单时跳过。
"""
import sys

sys.path.insert(0, '/opt/polaris/seed-rebuild')
import rebuild_v2 as R

INBOUND_ID_BASE = 7270000000000000


def main():
    exists = R.query_rows('polaris_asset',
                          'SELECT no FROM ast_inbound WHERE deleted=0 LIMIT 1;')
    if exists:
        print(f'[inbound] already exists: {exists[0][0]}, skip')
        return

    rows = R.query_rows('polaris_contract', """
SELECT a.no,a.contract_no,i.material_name,i.spec,i.unit,i.qty,i.amount,a.date,h.org_code,p.name
FROM polaris_contract.contract_acceptance a
JOIN polaris_contract.contract_header h ON h.no=a.contract_no AND h.type='PURCHASE'
LEFT JOIN polaris_contract.contract_item i ON i.contract_no=h.no AND i.line_no=1
LEFT JOIN polaris_contract.contract_partner p ON p.code=h.partner_code
WHERE a.deleted=0 AND h.no LIKE 'HT-%' AND h.deleted=0
ORDER BY a.id;
""")
    print(f'[inbound] purchase acceptances: {len(rows)}')

    nid = INBOUND_ID_BASE
    sql = []
    for no, contract_no, material, spec, unit, qty, amount, date, org, partner in rows:
        nid += 1
        inbound_no = R.next_no('ZC-RK', date)
        sql.append(
            'INSERT INTO polaris_asset.ast_inbound '
            '(id,no,accept_no,contract_no,item_name,spec,unit,qty,amount,supplier_name,status,'
            'org_code,created_at,updated_at,deleted) VALUES '
            f'({nid},{R.q(inbound_no)},{R.q(no)},{R.q(contract_no)},'
            f'{R.q(material or "办公设备")},{R.q(spec or "标准")},{R.q(unit or "台")},'
            f'{int(float(qty)) if qty else 1},{amount or 0},{R.q(partner or "")},'
            f"'INBOUNDED',{R.q(org)},{R.q(date + ' 09:00:00')},"
            f"{R.q(date + ' 09:00:00')},0);")

    R.exec_sql('polaris_asset', '\n'.join(sql), 'asset_inbounds')
    total = R.query_rows('polaris_asset',
                         'SELECT COUNT(*) c, SUM(supplier_name IS NULL OR supplier_name="") e FROM ast_inbound WHERE deleted=0;')
    print(f'[inbound] created={nid - INBOUND_ID_BASE}, total={total[0][0] if total else "?"}, '
          f'empty_supplier={total[0][1] if total else "?"}')


if __name__ == '__main__':
    main()
