# -*- coding: utf-8 -*-
"""生成北极星 App logo 的多尺寸 PNG。纯 Pillow 实现，超采样抗锯齿。"""
import math
import os
from PIL import Image, ImageDraw, ImageFilter

OUT_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "src", "static")
SS = 4  # 超采样倍率
BASE = 1024
S = BASE * SS


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def gradient(size, c0, c1):
    """左上到右下的对角线性渐变。"""
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            t = (x + y) / (2 * (size - 1))
            r, g, b = lerp(c0, c1, t)
            px[x, y] = (r, g, b, 255)
    return img


def radial_glow(size):
    """中心偏上的白色径向柔光。"""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cx, cy = size * 0.5, size * 0.42
    steps = 72
    rmax = size * 0.62
    for i in range(steps, 0, -1):
        r = rmax * i / steps
        alpha = int(255 * 0.14 * (1 - i / steps) ** 1.6)
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(255, 255, 255, alpha))
    return img.filter(ImageFilter.GaussianBlur(size * 0.02))


def star_polygon(cx, cy, outer, inner, points=4):
    """四角星光芒：外尖 + 内凹交替。"""
    pts = []
    for i in range(points * 2):
        ang = -math.pi / 2 + i * math.pi / points
        r = outer if i % 2 == 0 else inner
        pts.append((cx + r * math.cos(ang), cy + r * math.sin(ang)))
    return pts


def render():
    img = gradient(S, (74, 130, 255), (22, 48, 158))
    img.alpha_composite(radial_glow(S))

    # 轨道环：单独图层绘制后旋转
    orbit = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    od = ImageDraw.Draw(orbit)
    rx, ry = int(S * 0.392), int(S * 0.184)
    od.ellipse([S / 2 - rx, S / 2 - ry, S / 2 + rx, S / 2 + ry],
               outline=(255, 255, 255, 84), width=int(S * 0.0049))
    orbit = orbit.rotate(-28, resample=Image.BICUBIC, center=(S / 2, S / 2))
    img.alpha_composite(orbit)

    d = ImageDraw.Draw(img)
    # 卫星点
    d.ellipse([S * 0.835 - S * 0.0166, S * 0.352 - S * 0.0166,
               S * 0.835 + S * 0.0166, S * 0.352 + S * 0.0166], fill=(255, 255, 255, 220))
    d.ellipse([S * 0.166 - S * 0.0117, S * 0.648 - S * 0.0117,
               S * 0.166 + S * 0.0117, S * 0.648 + S * 0.0117], fill=(255, 255, 255, 150))

    # 主四角星
    d.polygon(star_polygon(S / 2, S / 2, S * 0.308, S * 0.045), fill=(255, 255, 255, 255))
    # 右上小星
    d.polygon(star_polygon(S * 0.744, S * 0.302, S * 0.071, S * 0.011), fill=(255, 255, 255, 230))

    small = img.resize((BASE, BASE), Image.LANCZOS)

    # 圆角版本（App 内展示）
    mask = Image.new("L", (BASE, BASE), 0)
    md = ImageDraw.Draw(mask)
    md.rounded_rectangle([0, 0, BASE - 1, BASE - 1], radius=int(BASE * 0.219), fill=255)
    rounded = Image.new("RGBA", (BASE, BASE), (0, 0, 0, 0))
    rounded.paste(small, (0, 0), mask)

    return small, rounded


def main():
    square, rounded = render()
    files = {
        "logo.png": rounded,                       # 启动页 / 登录页（圆角）
        "app-icon-1024.png": square,               # 应用商店 / 打包图标（方形）
    }
    for name, im in files.items():
        im.save(os.path.join(OUT_DIR, name))
        print("wrote", os.path.join(OUT_DIR, name), im.size)
    for sz in (180, 120, 60):
        im = rounded.resize((sz, sz), Image.LANCZOS)
        name = "logo-%d.png" % sz
        im.save(os.path.join(OUT_DIR, name))
        print("wrote", os.path.join(OUT_DIR, name), im.size)


if __name__ == "__main__":
    main()
