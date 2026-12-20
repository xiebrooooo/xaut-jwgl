"""按 48dp 基准网格逐尺寸绘制启动图标（03 章：各尺寸按比例重绘，不缩放糊图）。
用法: python gen_icons.py <输出目录>
"""
import sys, os
from PIL import Image, ImageDraw

# 配色：主色 + 同色相浅阶 + 白色主体，共 3 个色值
BLUE_TOP = (30, 111, 217)    # 1E6FD9
BLUE_BOT = (61, 155, 255)   # 3D9BFF
WHITE = (255, 255, 255)

SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}


def draw_icon(px: int, transparent_bg: bool) -> Image.Image:
    """在 px×px 画布上绘制彩色版。以 48 为基准按比例换算，小尺寸删减细节。"""
    img = Image.new("RGBA", (px, px), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = px / 48.0  # 缩放因子

    def r(v):
        return v * s

    # 背景：120° 同色相渐变（左上深 → 右下浅）
    if not transparent_bg:
        for y in range(px):
            t = y / max(px - 1, 1)
            c = tuple(int(BLUE_TOP[i] + (BLUE_BOT[i] - BLUE_TOP[i]) * t) for i in range(3))
            d.line([(0, y), (px, y)], fill=c + (255,))

    # 主体：课表外框，占画布约 60%（48 基准下 29×29）
    box = [r(10), r(9), r(38), r(39)]
    radius = r(3)
    if px < 40:
        # 小尺寸：只画一个实心圆角块，保留主体可辨识
        d.rounded_rectangle(box, radius=radius, fill=WHITE)
        # 两条蓝色横带表示「课表行」
        d.rectangle([r(14), r(17), r(34), r(21)], fill=BLUE_BOT)
        d.rectangle([r(14), r(27), r(34), r(31)], fill=BLUE_BOT)
    else:
        # 外框用描边而非实心，内部露出渐变底，形成「表格」感
        d.rounded_rectangle(box, radius=radius, fill=WHITE)
        # 表头横带
        d.rectangle([r(10), r(14), r(38), r(19)], fill=BLUE_BOT)
        # 三行课表格子（镂空感：用底色方块表示）
        for row_y in (22, 27, 32):
            d.rectangle([r(14), r(row_y), r(24), r(row_y + 3)], fill=BLUE_BOT)
            d.rectangle([r(27), r(row_y), r(34), r(row_y + 3)], fill=BLUE_BOT)

    return img


def draw_monochrome(px: int, color: tuple) -> Image.Image:
    """单色版（03.5）：纯黑 / 纯白图形，透明底，课表格子镂空。形状与彩色版一致。"""
    img = Image.new("RGBA", (px, px), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = px / 48.0

    def r(v):
        return v * s

    # 外框实心
    d.rounded_rectangle([r(10), r(9), r(38), r(39)], radius=r(3), fill=color + (255,))
    # 表头横带与三行格子：擦成透明，形成镂空。
    # 横带左右各收 2，给外框留出边，否则会把外框的左右两侧擦穿。
    clear = (0, 0, 0, 0)
    d.rectangle([r(13), r(14), r(35), r(19)], fill=clear)
    for row_y in (22, 27, 32):
        d.rectangle([r(14), r(row_y), r(24), r(row_y + 3)], fill=clear)
        d.rectangle([r(27), r(row_y), r(34), r(row_y + 3)], fill=clear)
    return img


def main():
    out = sys.argv[1]
    for dpi, px in SIZES.items():
        ddir = os.path.join(out, f"mipmap-{dpi}")
        os.makedirs(ddir, exist_ok=True)
        draw_icon(px, transparent_bg=False).save(os.path.join(ddir, "ic_launcher.png"))
        draw_icon(px, transparent_bg=False).save(os.path.join(ddir, "ic_launcher_round.png"))

    # 单色版：一份 192px 即可，放在 nodpi，由系统按需缩放
    ndir = os.path.join(out, "drawable-nodpi")
    os.makedirs(ndir, exist_ok=True)
    draw_monochrome(192, (0, 0, 0)).save(os.path.join(ndir, "ic_launcher_mono_black.png"))
    draw_monochrome(192, (255, 255, 255)).save(os.path.join(ndir, "ic_launcher_mono_white.png"))


if __name__ == "__main__":
    main()
