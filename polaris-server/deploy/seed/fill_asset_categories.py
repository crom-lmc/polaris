"""补齐资产库缺失的「网络设备 / 专用设备」卡片。

背景：rebuild_v2.py 的 build_cards 只造 IT设备(762) + 办公设备(24)，
前端 category 下拉的「网络设备 / 专用设备」查不到数据。

本脚本不改动存量卡片，按固定 ID 段追加：
- 网络设备 72 张：核心交换机/接入交换机/无线AP/防火墙等，挂在运维人员名下。
- 专用设备 72 张：净水器/AED/会议显示器/投影仪等公共区域设备，挂在
  人力资源中心/总裁办/各公司服务台，保管人挂到 EHR 真实在职员工，会议室类设备挂运营中心人员。

每张卡片都复用同 org_code 的真实入库单，补齐 source_no/accept_no/contract_no/voucher_no，
保证「查看资产/凭证」链路可点开。单号避开线上已有 asset_no。

用法：python fill_asset_categories.py  → 生成 fill_asset_categories.sql
"""
from __future__ import annotations

import random
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
TMP = ROOT / ".workbuddy"

START_ID = 7200000000001001
SEQ_START = 101  # 现有单号每天流水 000001~000010，从 000101 起避开


def q(v) -> str:
    if v is None:
        return "NULL"
    return "'" + str(v).replace("\\", "\\\\").replace("'", "''") + "'"


def load_existing_nos() -> set[str]:
    return {line.strip() for line in (TMP / "tmp_asset_nos.txt").read_text(encoding="utf-8").splitlines() if line.strip()}


def load_inbounds() -> dict[str, list[tuple[str, str, str, str]]]:
    out: dict[str, list[tuple[str, str, str, str]]] = {}
    for line in (TMP / "tmp_inbounds.tsv").read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) < 5:
            continue
        no, accept, contract, voucher, org = parts[:5]
        out.setdefault(org, []).append((no, accept, contract, voucher))
    return out


# org_code -> (部门名, 运维保管人)  —— 来自 ehr.ehr_employee / ehr_org_node
NETWORK_OWNERS = [
    ("XC0001000100010001", "基础平台项目", "吕桂杰"),
    ("XC0001000100010002", "业务中台项目", "朱丽军"),
    ("XC0001000100010003", "质量保障项目", "吕桂杰"),
    ("XC0001000200010001", "研发部", "高洋伟"),
    ("XC0001000200010002", "研发部", "朱洋敏"),
    ("XC0001000200010003", "研发部", "钟铭泽"),
    ("XC0001000600020001", "研发部", "苏桂霞"),
    ("XC0001000600020002", "研发部", "蔡婷"),
    ("XC0001000700010002", "研发部", "苏磊刚"),
    ("XC0001000700010004", "研发部", "陈超洋"),
    ("XC000100010002", "产品部", "吕桂杰"),
    ("XC0001000200010001", "研发部", "蔡睿"),
]

# 名称 / 规格 / 单价 / 单位
NETWORK_ITEMS = [
    ("核心交换机", "H3C S6520X-54QC", "42800.00", "台"),
    ("接入交换机", "华为 S5735-S24T4X", "6800.00", "台"),
    ("无线AP", "锐捷 RG-AP820-L", "1850.00", "台"),
    ("企业级路由器", "深信服 AF-1000", "28600.00", "台"),
    ("下一代防火墙", "深信服 AF-2000", "56800.00", "台"),
    ("网络机柜", "42U 标准机柜", "3200.00", "台"),
    ("负载均衡器", "F5 BIG-IP 2000S", "88500.00", "台"),
    ("无线控制器", "锐捷 RG-WS6008", "21800.00", "台"),
    ("光纤配线架", "24口 LC 单模", "1680.00", "个"),
    ("光模块", "10G SFP+ 双纤", "480.00", "个"),
]

# 公共区域设备：org_code / 部门名 / 保管人（均取 EHR 真实在职员工，不留空）
PUBLIC_AREAS = [
    ("XC00010004", "人力资源中心", "李明"),
    ("XC00010011", "总裁办", "程静涛"),
    ("XC000100010009", "服务台", "赵鹏飞"),
    ("XC000100020009", "服务台", "吴雨桐"),
    ("XC000100060009", "服务台", "孙浩然"),
    ("XC000100070009", "服务台", "王俊杰"),
    ("XC000100010001", "研发部", "谢强强"),
    ("XC000100020001", "研发部", "许华"),
    ("XC000100060002", "研发部", "吴强艳"),
    ("XC000100070001", "研发部", "周艳丽"),
    ("XC00010003", "财务中心", "曾洋伟"),
    ("XC00010009", "销售中心", "陈思远"),
]

# 会议室类设备挂运营中心真实在职人员（会议室由运营中心统一管理）
MEETING_NAMES = {"会议室显示器", "投影仪", "视频会议终端", "白板"}
OPERATIONS_OWNERS = [
    "丁军涛", "于艳秀", "吴娜", "杜超", "杨强涛", "许明娜",
    "冯明娟", "王勇洋", "袁洁", "许艳娜", "魏明敏",
    "何秀军", "余磊艳", "唐芳艳", "苏静超", "蒋军超",
    "余强杰", "张伟丽", "朱楠", "袁芳强", "郑云",
]

SPECIAL_ITEMS = [
    ("净水器", "美的商用净饮机 JD-1757", "3800.00", "台"),
    ("AED 除颤仪", "飞利浦 HeartStart FRx", "16800.00", "台"),
    ("会议室显示器", "华为智慧屏 SE65", "9800.00", "台"),
    ("投影仪", "爱普生 CB-X06", "4600.00", "台"),
    ("视频会议终端", "华为 CloudLink Box 300", "23000.00", "台"),
    ("碎纸机", "得力 9904", "1200.00", "台"),
    ("考勤机", "海康威视 DS-K1T804", "1800.00", "台"),
    ("门禁一体机", "中控智慧 F7", "2200.00", "台"),
    ("复印机", "理光 MP 2014", "8800.00", "台"),
    ("装订机", "得力 3550", "950.00", "台"),
    ("白板", "得力 90×120cm", "680.00", "块"),
    ("保险柜", "虎牌 60cm 电子密码", "2100.00", "台"),
]


def main() -> None:
    rng = random.Random(20261206)
    existing = load_existing_nos()
    inbounds = load_inbounds()
    used: set[str] = set(existing)
    seq = SEQ_START
    nid = START_ID
    rows: list[str] = []

    def next_no(d: str) -> str:
        nonlocal seq
        while True:
            compact = d.replace("-", "")
            no = f"ZC-{compact}-{seq:06d}"
            seq += 1
            if no not in used:
                used.add(no)
                return no

    def pick_inbound(org: str, day: str):
        cands = inbounds.get(org)
        if not cands:
            # 集团级组织没有自己的入库单，取就近公司主体的，保证链路可点开
            cands = inbounds.get("XC0001000100010001") or next(iter(inbounds.values()))
        limit = day.replace("-", "")
        earlier = [c for c in cands if c[0].split("-")[2] <= limit]
        if not earlier:
            earlier = sorted(cands, key=lambda c: c[0])[:1]
        return earlier[rng.randrange(len(earlier))]

    def add_row(org: str, dept: str, custodian: str, name: str, spec: str,
                value: str, unit: str, category: str, status: str, day: str) -> None:
        nonlocal nid
        no = next_no(day)
        ib = pick_inbound(org, day)
        rows.append(
            f"({nid},{q(no)},{q(name)},{q(category)},{q(spec)},{q(unit)},{value},"
            f"{q(dept)},{q(custodian)},{q(status)},{q(ib[0])},{q(ib[1])},{q(ib[2])},{q(ib[3])},"
            f"{q(org)},{q(day+' 09:00:00')},{q(day+' 09:00:00')},0)"
        )
        nid += 1

    # 网络设备：每个运维组织 6 张，设备种类轮转，分布 2022~2026
    for idx, (org, dept, custodian) in enumerate(NETWORK_OWNERS):
        for k in range(6):
            name, spec, value, unit = NETWORK_ITEMS[(idx + k) % len(NETWORK_ITEMS)]
            year = 2022 + (idx + k) % 5
            month = 4 + (idx * 3 + k) % 9
            day = f"{year}-{month:02d}-{10 + k:02d}"
            status = "IDLE" if (idx + k) % 7 == 0 else "IN_USE"
            add_row(org, dept, custodian, name, spec, value, unit, "NETWORK", status, day)

    # 专用设备：每个公共区域 6 张，设备种类轮转，保管人全部落到真实在职员工；
    # 会议室类设备（显示器/投影仪/视频会议终端/白板）统一挂运营中心人员。
    special_seq = 0
    for idx, (org, dept, custodian) in enumerate(PUBLIC_AREAS):
        for k in range(6):
            name, spec, value, unit = SPECIAL_ITEMS[(idx + k) % len(SPECIAL_ITEMS)]
            year = 2022 + (idx + k) % 5
            month = 4 + (idx * 2 + k) % 9
            day = f"{year}-{month:02d}-{11 + k:02d}"
            owner = OPERATIONS_OWNERS[special_seq % len(OPERATIONS_OWNERS)] \
                if name in MEETING_NAMES else custodian
            add_row(org, dept, owner, name, spec, value, unit, "SPECIAL", "IN_USE", day)
            special_seq += 1

    header = (
        "-- 补齐网络设备 / 专用设备卡片（由 deploy/seed/fill_asset_categories.py 生成）\n"
        "-- 固定 ID 段 7200000000001001 起，不改动存量卡片；单号避开线上已有 asset_no。\n"
        "SET FOREIGN_KEY_CHECKS=0;\n"
    )
    footer = "SET FOREIGN_KEY_CHECKS=1;\n"
    prefix = ("INSERT INTO polaris_asset.ast_asset_card "
              "(id,asset_no,name,category,spec,unit,original_value,dept_name,custodian,status,"
              "source_no,accept_no,contract_no,voucher_no,org_code,created_at,updated_at,deleted) VALUES\n")
    out = header + prefix + ",\n".join(rows) + ";\n" + footer
    target = ROOT / "polaris-server" / "deploy" / "seed" / "fill_asset_categories.sql"
    target.write_text(out, encoding="utf-8", newline="\r\n")
    print(f"generated {len(rows)} rows, id {START_ID}~{nid-1}, seq to {seq-1} -> {target}")


if __name__ == "__main__":
    main()
