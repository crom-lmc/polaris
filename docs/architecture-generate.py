# -*- coding: utf-8 -*-
"""生成 Polaris 一体化企业平台架构图（docs/architecture.svg 与 docs/architecture.png）。

布局、文案与配色在 SPEC 中单点维护，SVG 与 PNG 共用同一套坐标，改图只需改本脚本后重跑：
    python docs/architecture-generate.py
"""
from __future__ import annotations

import html
import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).resolve().parent
W, H = 1600, 1348
SCALE = 2  # PNG 输出 3200x2380，README 中缩放到 ~1000px 仍清晰

FONT_REG = "C:/Windows/Fonts/msyh.ttc"
FONT_BOLD = "C:/Windows/Fonts/msyhbd.ttc"

C = {
    "bg": "#f6f8fc",
    "white": "#ffffff",
    "navy": "#142347",
    "ink": "#1b2745",
    "muted": "#5b6884",
    "line": "#d7e0f0",
    "arrow": "#9db0d4",
    "blue": "#2f54eb",
    "blue_tint": "#edf2ff",
    "deep": "#1d2b53",
    "deep_tint": "#e8edf9",
    "teal": "#0d9488",
    "teal_tint": "#e7f6f4",
    "indigo": "#4f46e5",
    "indigo_tint": "#eeecff",
    "amber": "#b4690e",
    "amber_tint": "#fdf3e5",
}

# ---------------------------------------------------------------------------
# SPEC：所有卡片 (x, y, w, h, 标题, 副标题/要点行, 主题色, 浅底色)
# ---------------------------------------------------------------------------
SECTIONS = [
    ("① 客户端接入层", 138, C["blue"]),
    ("② 统一接入与网关", 342, C["deep"]),
    ("③ 认证与平台底座（共享能力）", 524, C["teal"]),
    ("④ 业务服务层 · 可扩展业务域", 706, C["indigo"]),
    ("⑤ 数据与基础设施", 1094, C["amber"]),
]

CARDS = [
    # ① 客户端（4 行 · 高 148）
    (48, 166, 488, 148, "北极星移动版 App  ·  polaris-app",
     ["uni-app + Vue3 + TS · Android / H5 / 小程序",
      "36 路由 · 41 屏设计规范 · 浅色 / 深色双主题",
      "消息中心五页签 · uni-push 2.0 · 通知栏直达审批",
      "应用内版本检测 → 浏览器下载签名 APK 安装"],
     C["blue"], C["blue_tint"]),
    (556, 166, 488, 148, "Web 前端应用  ·  polaris-web",
     ["Vue 3 + Vite 5 + TypeScript · Ant Design Vue 4",
      "17 个独立应用 · Pinia + vue-router",
      "共享 Cookie 单点登录 · 菜单 / 按钮权限码",
      "同源 /api 代理 → Nginx"],
     C["blue"], C["blue_tint"]),
    (1064, 166, 488, 148, "第三方系统与开放能力",
     ["appCode + appSecret 换取访问令牌",
      "接口级授权 · 限流防重放 · 调用日志审计",
      "出站渠道凭证托管（邮件等）",
      "统一经开放平台暴露，不经业务库直连"],
     C["blue"], C["blue_tint"]),

    # ② 网关（3 行 · 高 126，与 ③ 层统一留白基准）
    (48, 370, 386, 126, "Nginx / 生产域名",
     ["*.laimengchao.site · HTTPS 统一入口",
      "前端 dist 静态资源发布",
      "/api 反向代理 → Gateway"],
     C["deep"], C["deep_tint"]),
    (482, 370, 740, 126, "polaris-sso-gateway  :9080",
     ["RS256 验签 · 令牌吊销检查 · 动态路由 · 注入可信用户头",
      "审计事件异步上报 · 权限拦截前置",
      "App 先经 /api/auth/oauth/scope-exchange 静默换票"],
     C["deep"], C["deep_tint"]),
    (1270, 370, 282, 126, "第三方系统接入",
     ["appCode + appSecret 换取令牌",
      "经 openapi :9010 接口级授权",
      "限流防重放 · 调用日志审计"],
     C["deep"], C["deep_tint"]),

    # ③ 认证与平台底座（3 行 · 高 126，留白基准）
    (48, 552, 358, 126, "sso-auth  :9001",
     ["账号密码 / 邮箱验证码登录",
      "RS256 access / refresh 令牌签发",
      "刷新、吊销与一次性 ticket"],
     C["teal"], C["teal_tint"]),
    (430, 552, 358, 126, "sso-account  :9002",
     ["账号 / 角色 / 权限码体系",
      "应用登记与授权 · 组织树",
      "组织数据范围（org_code）隔离"],
     C["teal"], C["teal_tint"]),
    (812, 552, 358, 126, "settings  :9007",
     ["字典·单号·审批流程·消息与埋点配置",
      "统一待办 / 已办 · App 版本三态分发",
      "uni-push 设备绑定与在线推送"],
     C["teal"], C["teal_tint"]),
    (1194, 552, 358, 126, "file :9011  /  audit :9012",
     ["统一文件服务：签名 URL · 水印 · 下载留痕",
      "统一审计中心：全量审计事件与系统日志",
      "网关异步兜底上报，独立库不受业务分库影响"],
     C["teal"], C["teal_tint"]),

    # ④ 业务服务层 · 第一排（3 行 · 高 124）
    (48, 734, 237, 126, "ehr  :9006",
     ["北极星宿·人事中心",
      "组织 / 档案 / 考勤假勤",
      "转正离职 / 审批 / 公告"],
     C["indigo"], C["indigo_tint"]),
    (301, 734, 237, 126, "cms  :9004",
     ["北极星源·内容管理",
      "文章草稿 / 审批发布",
      "栏目 / 媒体 / 推荐位"],
     C["indigo"], C["indigo_tint"]),
    (554, 734, 237, 126, "portal  :9005",
     ["北极星门·员工门户",
      "聚合公开内容",
      "统一待办 / 招聘展示"],
     C["indigo"], C["indigo_tint"]),
    (807, 734, 237, 126, "job  :9008",
     ["北极星轨·调度中心",
      "任务定义 / Cron",
      "执行器 / 日志与报警"],
     C["indigo"], C["indigo_tint"]),
    (1060, 734, 237, 126, "forum  :9009",
     ["北极星空·员工社区",
      "帖子 / 积分等级徽章",
      "抽奖 / 社区管理后台"],
     C["indigo"], C["indigo_tint"]),
    (1313, 734, 239, 126, "openapi  :9010",
     ["北极星桥·接口中心",
      "换票 / 授权 / 限流",
      "调用日志 / 出站渠道"],
     C["indigo"], C["indigo_tint"]),

    # ④ 业务服务层 · 第二排（3 行 · 高 124）
    (48, 874, 237, 126, "meeting  :9013",
     ["北极星会·会议管理",
      "会议室台账 / 24h 选时",
      "冲突检测 / 签到释放"],
     C["indigo"], C["indigo_tint"]),
    (301, 874, 237, 126, "finance  :9014",
     ["北极星账·财务中心",
      "预算 / 报销 / 凭证过账",
      "应收应付 / 财务报表"],
     C["indigo"], C["indigo_tint"]),
    (554, 874, 237, 126, "contract  :9015",
     ["北极星契·合同平台",
      "采购计划 / 合同台账",
      "验收 / 收付款 / 黑名单"],
     C["indigo"], C["indigo_tint"]),
    (807, 874, 237, 126, "wiki  :9016",
     ["北极星卷·知识库",
      "分类 / 授权 / 模板专辑",
      "富文本 / 评论 / 版本历史"],
     C["indigo"], C["indigo_tint"]),
    (1060, 874, 237, 126, "service  :9017",
     ["北极星驿·服务台",
      "服务目录 / 工单池",
      "自动派单 / SLA / FAQ"],
     C["indigo"], C["indigo_tint"]),
    (1313, 874, 239, 126, "asset  :9018",
     ["北极星仓·资产中心",
      "一物一卡 / 领用调拨",
      "盘点 / 折旧 / 报废"],
     C["indigo"], C["indigo_tint"]),

    # ⑤ 数据与基础设施（4 行 · 高 148）
    (48, 1122, 358, 148, "MySQL 5.7+ · 按域独立库",
     ["sso_ms / ehr / settings / cms / job / forum",
      "polaris_openapi / polaris_file / polaris_audit",
      "polaris_meetingroom / polaris_finance /",
      "polaris_contract / polaris_wiki / polaris_asset"],
     C["amber"], C["amber_tint"]),
    (430, 1122, 358, 148, "Redis",
     ["RS256 令牌吊销名单与会话校验",
      "业务热点缓存 · 分布式锁",
      "开放平台限流与防重放计数",
      "支撑网关与业务服务高频读取"],
     C["amber"], C["amber_tint"]),
    (812, 1122, 358, 148, "Nacos（可选，默认关闭）",
     ["配置集分 local / prod 命名空间",
      "ENC(...) AES-256-GCM 密文注入",
      "私钥、内部令牌、口令仅环境变量或密钥文件",
      "服务发现与配置热更新按需启用"],
     C["amber"], C["amber_tint"]),
    (1194, 1122, 358, 148, "uni-push 2.0（个推）",
     ["设备 clientId 绑定 / 解绑",
      "透传消息 → App 前台组装通知栏",
      "通知栏「去审批 / 稍后处理」直达详情",
      "进程被杀死后仍可直达审批页"],
     C["amber"], C["amber_tint"]),
]

CONNECTORS = [
    # (x1, y1, x2, y2, 标签, 虚线)
    # App + Web → Nginx 的汇流总线单独在渲染器中绘制
    (1308, 314, 1308, 370, "", False),  # 第三方系统 → 开放平台接入
    (800, 496, 800, 552, "", False),    # 网关 → 底座层（落在卡片间隙，表示层间分发）
    (800, 678, 800, 734, "", False),    # 底座层 → 业务服务层
    (800, 1066, 800, 1122, "", False),  # 业务服务层 → 数据层
]


def font(size: int, bold: bool = False):
    return ImageFont.truetype(FONT_BOLD if bold else FONT_REG, size)


def hex_rgb(h: str) -> tuple[int, int, int]:
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def without_ports(text: str) -> str:
    """推广页版本隐藏内部服务端口号，仅用于对外宣传图。"""
    return re.sub(r"\s*:\s*9\d{3}", "", text)


def draw_png(path: Path, no_ports: bool = False) -> None:
    cards = (
        [(x, y, w, h, without_ports(title), [without_ports(t) for t in lines], accent, tint)
         for x, y, w, h, title, lines, accent, tint in CARDS]
        if no_ports else CARDS
    )
    im = Image.new("RGB", (W * SCALE, H * SCALE), hex_rgb(C["bg"]))
    d = ImageDraw.Draw(im)
    s = lambda v: int(round(v * SCALE))

    def rect(x, y, w, h, fill, outline=None, radius=0, width=1):
        box = [s(x), s(y), s(x + w), s(y + h)]
        d.rounded_rectangle(box, radius=s(radius), fill=hex_rgb(fill),
                            outline=hex_rgb(outline) if outline else None,
                            width=s(width))

    def text(x, y, value, size, color, bold=False, anchor="la"):
        d.text((s(x), s(y)), value, font=font(s(size), bold),
               fill=hex_rgb(color), anchor=anchor)

    def line(x1, y1, x2, y2, color, width=2, dash=False):
        if dash:
            dist = ((x2 - x1) ** 2 + (y2 - y1) ** 2) ** 0.5
            step = 12
            n = max(1, int(dist // step))
            for i in range(n):
                t0, t1 = i / n, min(1, (i + 0.55) / n)
                d.line([s(x1 + (x2 - x1) * t0), s(y1 + (y2 - y1) * t0),
                        s(x1 + (x2 - x1) * t1), s(y1 + (y2 - y1) * t1)],
                       fill=hex_rgb(color), width=s(width))
        else:
            d.line([s(x1), s(y1), s(x2), s(y2)], fill=hex_rgb(color), width=s(width))

    def arrow_head(x, y, color):
        r = 7
        d.polygon([(s(x), s(y)), (s(x - r), s(y - r * 1.6)), (s(x + r), s(y - r * 1.6))],
                  fill=hex_rgb(color))

    # 标题区
    rect(0, 0, W, 118, C["white"])
    rect(0, 116, W, 2, C["line"])
    text(48, 24, "Polaris 一体化企业平台 · 系统架构", 30, C["navy"], True)
    text(48, 74, "三端统一接入 · SSO 单点登录与 RBAC · 按域解耦可持续横向扩展 · 审批 / 消息 / 文件 / 审计横向贯通", 14, C["muted"])
    rect(1368, 34, 184, 40, C["blue_tint"], C["blue"], radius=20, width=1)
    text(1460, 54, "App v1.0.5 / 105", 14, C["blue"], True, anchor="mm")

    # 分区标题
    for label, y, color in SECTIONS:
        d.ellipse([s(48), s(y + 4), s(60), s(y + 16)], fill=hex_rgb(color))
        text(72, y - 1, label, 15, C["navy"], True)
        line(72 + len(label) * 15 + 18, y + 10, 1552, y + 10, C["line"], 1)

    # App + Web → Nginx 汇流总线（两者均经 HTTPS 域名进入 Nginx）
    line(292, 314, 292, 370, C["arrow"], 2)
    line(800, 314, 800, 360, C["arrow"], 2)
    line(292, 360, 800, 360, C["arrow"], 2)
    arrow_head(292, 370, C["arrow"])

    # Nginx → Gateway 横向流向
    line(434, 433, 476, 433, C["deep"], 2)
    d.polygon([(s(482), s(433)), (s(474), s(428)), (s(474), s(438))], fill=hex_rgb(C["deep"]))

    # 连接线（在卡片下层）
    for x1, y1, x2, y2, label, dash in CONNECTORS:
        line(x1, y1, x2, y2, C["arrow"], 2, dash)
        arrow_head(x2, y2, C["arrow"])
        if label:
            tw = len(label) * 6.2 + 24
            rect((x1 + x2) / 2 - tw / 2, (y1 + y2) / 2 - 13, tw, 26, C["bg"], C["line"], radius=13)
            text((x1 + x2) / 2, (y1 + y2) / 2, label, 11.5, C["muted"], anchor="mm")

    # 卡片
    for x, y, w, h, title, lines, accent, tint in cards:
        rect(x, y, w, h, C["white"], C["line"], radius=12, width=1.5)
        rect(x + 1.5, y + 1.5, 5, h - 3, accent, radius=2)
        rect(x + 16, y + 14, 26, 26, tint, radius=7)
        rect(x + 23, y + 21, 12, 12, accent, radius=3)
        title_size = 16 if h >= 120 else 15
        text(x + 52, y + 16, title, title_size, C["ink"], True)
        line(x + 16, y + 48, x + w - 16, y + 48, C["line"], 1)
        line_h = 20 if h >= 120 else 18
        body_size = 12.5 if h >= 120 else 11.5
        for idx, body in enumerate(lines):
            text(x + 18, y + 57 + idx * line_h, body, body_size, C["muted"])

    # 横向协同条
    rect(48, 1014, 1504, 52, C["deep_tint"], C["line"], radius=10, width=1)
    rect(48, 1014, 6, 52, C["deep"], radius=2)
    text(72, 1032, "横向协同", 13, C["deep"], True)
    text(156, 1032,
         "OpenFeign + X-Internal-Token 内部调用 · 审批回调幂等重试 · 合同 → 财务 → 资产业务闭环 · 公告与待办经 uni-push 直达 App",
         12.5, C["muted"])

    # 底部认证链路说明
    rect(48, 1296, 1504, 34, C["white"], C["line"], radius=8)
    text(64, 1305,
         "统一请求链路：登录 → auth 签发 RS256 令牌 → Gateway 验签 / 查吊销 → 可信用户头 → 业务服务（权限码 + 组织数据范围）→ 审计异步留痕",
         12, C["muted"])

    im.save(path, "PNG", optimize=True)


def draw_svg(path: Path) -> None:
    e = html.escape
    out = [
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" '
        'font-family="Microsoft YaHei, PingFang SC, Hiragino Sans GB, sans-serif">',
        f'<rect width="{W}" height="{H}" fill="{C["bg"]}"/>',
        f'<rect width="{W}" height="118" fill="{C["white"]}"/>',
        f'<rect y="116" width="{W}" height="2" fill="{C["line"]}"/>',
        f'<text x="48" y="56" font-size="30" font-weight="700" fill="{C["navy"]}">Polaris 一体化企业平台 · 系统架构</text>',
        f'<text x="48" y="90" font-size="14" fill="{C["muted"]}">三端统一接入 · SSO 单点登录与 RBAC · 按域解耦可持续横向扩展 · 审批 / 消息 / 文件 / 审计横向贯通</text>',
        f'<rect x="1368" y="34" width="184" height="40" rx="20" fill="{C["blue_tint"]}" stroke="{C["blue"]}"/>',
        f'<text x="1460" y="60" text-anchor="middle" font-size="14" font-weight="700" fill="{C["blue"]}">App v1.0.5 / 105</text>',
    ]
    for label, y, color in SECTIONS:
        label_w = len(label) * 15
        out += [
            f'<circle cx="54" cy="{y + 10}" r="6" fill="{color}"/>',
            f'<text x="72" y="{y + 15}" font-size="15" font-weight="700" fill="{C["navy"]}">{e(label)}</text>',
            f'<line x1="{72 + label_w + 18}" y1="{y + 10}" x2="1552" y2="{y + 10}" stroke="{C["line"]}"/>',
        ]
    out += [
        f'<line x1="292" y1="314" x2="292" y2="370" stroke="{C["arrow"]}" stroke-width="2"/>',
        f'<line x1="800" y1="314" x2="800" y2="360" stroke="{C["arrow"]}" stroke-width="2"/>',
        f'<line x1="292" y1="360" x2="800" y2="360" stroke="{C["arrow"]}" stroke-width="2"/>',
        f'<path d="M292 370 L285 359 L299 359 Z" fill="{C["arrow"]}"/>',
    ]
    out.append(f'<line x1="434" y1="433" x2="476" y2="433" stroke="{C["deep"]}" stroke-width="2"/>')
    out.append(f'<path d="M482 433 L474 428 L474 438 Z" fill="{C["deep"]}"/>')
    for x1, y1, x2, y2, label, dash in CONNECTORS:
        d = ' stroke-dasharray="6 6"' if dash else ""
        out.append(f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2 - 7}" stroke="{C["arrow"]}" stroke-width="2"{d}/>')
        out.append(f'<path d="M{x2} {y2} L{x2 - 7} {y2 - 11} L{x2 + 7} {y2 - 11} Z" fill="{C["arrow"]}"/>')
        if label:
            tw = len(label) * 6.2 + 24
            cx, cy = (x1 + x2) / 2, (y1 + y2) / 2
            out.append(f'<rect x="{cx - tw / 2:.1f}" y="{cy - 13}" width="{tw:.1f}" height="26" rx="13" fill="{C["bg"]}" stroke="{C["line"]}"/>')
            out.append(f'<text x="{cx:.1f}" y="{cy + 4}" text-anchor="middle" font-size="11.5" fill="{C["muted"]}">{e(label)}</text>')
    for x, y, w, h, title, lines, accent, tint in CARDS:
        out += [
            f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="12" fill="{C["white"]}" stroke="{C["line"]}" stroke-width="1.5"/>',
            f'<rect x="{x + 1.5}" y="{y + 1.5}" width="5" height="{h - 3}" rx="2" fill="{accent}"/>',
            f'<rect x="{x + 16}" y="{y + 14}" width="26" height="26" rx="7" fill="{tint}"/>',
            f'<rect x="{x + 23}" y="{y + 21}" width="12" height="12" rx="3" fill="{accent}"/>',
            f'<text x="{x + 52}" y="{y + 35}" font-size="{16 if h >= 120 else 15}" font-weight="700" fill="{C["ink"]}">{e(title)}</text>',
            f'<line x1="{x + 16}" y1="{y + 48}" x2="{x + w - 16}" y2="{y + 48}" stroke="{C["line"]}"/>',
        ]
        for idx, body in enumerate(lines):
            out.append(f'<text x="{x + 18}" y="{y + 69 + idx * (20 if h >= 120 else 18)}" font-size="{12.5 if h >= 120 else 11.5}" fill="{C["muted"]}">{e(body)}</text>')
    out += [
        f'<rect x="48" y="1014" width="1504" height="52" rx="10" fill="{C["deep_tint"]}" stroke="{C["line"]}"/>',
        f'<rect x="48" y="1014" width="6" height="52" rx="2" fill="{C["deep"]}"/>',
        f'<text x="72" y="1045" font-size="13" font-weight="700" fill="{C["deep"]}">横向协同</text>',
        f'<text x="156" y="1045" font-size="12.5" fill="{C["muted"]}">OpenFeign + X-Internal-Token 内部调用 · 审批回调幂等重试 · 合同 → 财务 → 资产业务闭环 · 公告与待办经 uni-push 直达 App</text>',
        f'<rect x="48" y="1296" width="1504" height="34" rx="8" fill="{C["white"]}" stroke="{C["line"]}"/>',
        f'<text x="64" y="1318" font-size="12" fill="{C["muted"]}">统一请求链路：登录 → auth 签发 RS256 令牌 → Gateway 验签 / 查吊销 → 可信用户头 → 业务服务（权限码 + 组织数据范围）→ 审计异步留痕</text>',
        "</svg>",
    ]
    path.write_text("\n".join(out), encoding="utf-8")


if __name__ == "__main__":
    # 默认生成带端口的研发文档版；--no-ports --out <path> 生成对外宣传版
    no_ports = "--no-ports" in sys.argv
    out_path = None
    if "--out" in sys.argv:
        out_path = Path(sys.argv[sys.argv.index("--out") + 1])
    if no_ports or out_path:
        target = out_path or (OUT / "architecture-public.png")
        draw_png(target, no_ports=no_ports)
        print("generated:", target)
    else:
        draw_png(OUT / "architecture.png")
        draw_svg(OUT / "architecture.svg")
        print("generated:", OUT / "architecture.png", OUT / "architecture.svg")
