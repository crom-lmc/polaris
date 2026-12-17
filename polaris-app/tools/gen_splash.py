# -*- coding: utf-8 -*-
"""生成 Polaris App 的 Android 自定义启动图（蓝色品牌开屏视觉）。

视觉与 pages/splash/index.vue 保持一致：135° 蓝色渐变 + 径向柔光 + 圆角 logo
+ 「北极星」+ 副标题。用于替换系统原生白色启动窗口，消除白→蓝的突兀过渡。

纯 Pillow 实现，无第三方依赖。输出 4 档竖屏分辨率到 src/static/splash/。
"""
import os
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "src", "static", "splash")
LOGO = os.path.join(ROOT, "src", "static", "logo.png")  # 圆角 logo

FONT_BD = "C:/Windows/Fonts/msyhbd.ttc"  # 微软雅黑 Bold
FONT_RG = "C:/Windows/Fonts/msyh.ttc"    # 微软雅黑 Regular

# 与 splash/index.vue 一致的渐变色（135deg: #2f54eb 0% -> #1d39c4 55% -> #16309e 100%）
C0 = (47, 84, 235)
C1 = (29, 57, 196)
C2 = (22, 48, 158)

SIZES = {
    "splash-hdpi-480x800.png": (480, 800),
    "splash-xhdpi-720x1280.png": (720, 1280),
    "splash-xxhdpi-1080x1920.png": (1080, 1920),
    "splash-xxxhdpi-1440x2560.png": (1440, 2560),
}


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def gradient_stops(stops, n, horizontal=True):
    """生成一条 n 像素的两/三段渐变（1×n 或 n×1）。"""
    row = Image.new("RGB", (n, 1) if horizontal else (1, n))
    px = row.load()
    for i in range(n):
        t = i / (n - 1)
        for k in range(len(stops) - 1):
            p0, c0 = stops[k]
            p1, c1 = stops[k + 1]
            if t <= p1:
                u = (t - p0) / (p1 - p0) if p1 > p0 else 0
                color = lerp(c0, c1, u)
                break
        else:
            color = stops[-1][1]
        if horizontal:
            px[i, 0] = color
        else:
            px[0, i] = color
    return row


def diagonal_gradient(w, h):
    """135° 对角渐变 = 水平渐变与垂直渐变按 0.5 混合（线性插值下等价）。"""
    stops = [(0.0, C0), (0.55, C1), (1.0, C2)]
    # 用小尺寸渐变放大，避免逐像素计算大图
    n = 512
    hgrad = gradient_stops(stops, n, horizontal=True).resize((w, h), Image.BILINEAR)
    vgrad = gradient_stops(stops, n, horizontal=False).resize((w, h), Image.BILINEAR)
    return Image.blend(hgrad, vgrad, 0.5)


def glow(w, h):
    """与开屏页一致的两处径向柔光。"""
    layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    # 右上白色柔光
    cx, cy = int(w * 0.78), int(h * 0.12)
    rmax = int(w * 0.9)
    for i in range(64, 0, -1):
        r = rmax * i / 64
        a = int(255 * 0.13 * (1 - i / 64) ** 1.6)
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(255, 255, 255, a))
    # 左下蓝色柔光
    cx, cy = int(w * 0.1), int(h * 0.9)
    for i in range(64, 0, -1):
        r = rmax * i / 64
        a = int(255 * 0.26 * (1 - i / 64) ** 1.6)
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(99, 179, 237, a))
    return layer.filter(ImageFilter.GaussianBlur(w * 0.02))


def font(path, size):
    try:
        return ImageFont.truetype(path, size)
    except Exception:
        return ImageFont.load_default()


def centered_text(draw, y, text, fnt, w, fill, spacing=0):
    box = draw.textbbox((0, 0), text, font=fnt)
    tw = box[2] - box[0]
    x = (w - tw) / 2
    if spacing:
        # 逐字绘制实现字间距
        total = tw + spacing * (len(text) - 1)
        x = (w - total) / 2
        for ch in text:
            draw.text((x, y), ch, font=fnt, fill=fill)
            cb = draw.textbbox((0, 0), ch, font=fnt)
            x += (cb[2] - cb[0]) + spacing
    else:
        draw.text((x, y), text, font=fnt, fill=fill)


def render(w, h):
    base = diagonal_gradient(w, h).convert("RGBA")
    base.alpha_composite(glow(w, h))

    d = ImageDraw.Draw(base)
    rpx = w / 750.0  # 设计稿 750rpx 对应屏宽

    # brand 组合垂直居中，logo 中心约在组合顶部
    logo_sz = int(176 * rpx)
    name_sz = int(48 * rpx)
    sub_sz = int(26 * rpx)
    name_gap = int(44 * rpx)
    sub_gap = int(16 * rpx)
    brand_h = logo_sz + name_gap + name_sz + sub_gap + sub_sz
    brand_top = int((h - brand_h) / 2)

    logo = Image.open(LOGO).convert("RGBA").resize((logo_sz, logo_sz), Image.LANCZOS)
    base.alpha_composite(logo, (int((w - logo_sz) / 2), brand_top))

    y_name = brand_top + logo_sz + name_gap
    y_sub = y_name + name_sz + sub_gap
    centered_text(d, y_name, "北极星", font(FONT_BD, name_sz), w,
                  (255, 255, 255, 255), spacing=int(4 * rpx))
    centered_text(d, y_sub, "一个账号，通行所有应用", font(FONT_RG, sub_sz), w,
                  (255, 255, 255, 204), spacing=int(2 * rpx))

    return base.convert("RGB")  # 无 alpha，避免部分 ROM 启动图异常


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    for name, (w, h) in SIZES.items():
        im = render(w, h)
        path = os.path.join(OUT_DIR, name)
        im.save(path)
        print("wrote", path, im.size, im.mode)


if __name__ == "__main__":
    main()
