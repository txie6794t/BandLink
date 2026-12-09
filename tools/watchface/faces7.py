"""BandLink 8.4 watchfaces: Chinese word clock (經典) plus 31 new designs in many styles.

Typography uses Noto Sans TC / Noto Serif TC (SIL Open Font License, installed with Windows); everything else
is drawn here. Each builder returns (Face, category, description, legend).
"""
from __future__ import annotations

import math
import random

from PIL import Image, ImageDraw, ImageFilter, ImageFont

import fonts
from draw import (GREY, H, LIGHT, ORANGE, RED, TRACK, W, WHITE, Layer, icon_bolt, icon_flame, icon_heart,
                  icon_steps, polar, screen_half_width)
from faces import background, centered_x, num, weather_list
from faces4 import _id, h12, smart_list
from xface import Face, ImageList, Number, Static

BLACK = (0, 0, 0, 255)
CLEAR = (0, 0, 0, 0)
SANS = "C:/Windows/Fonts/NotoSansTC-VF.ttf"
SERIF = "C:/Windows/Fonts/NotoSerifTC-VF.ttf"
WEEK_EN = ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"]
WEEK_ZH = ["星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"]
MONTH_EN = ["JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"]
CX, CY = W // 2, H // 2

CATS = {"type": "字體", "hands": "指針", "light": "亮色", "color": "繽紛", "scene": "場景", "data": "數據"}

# ================================================================ helpers

_fcache = {}


def font(size, weight=400, serif=False):
    k = (size, weight, serif)
    if k not in _fcache:
        f = ImageFont.truetype(SERIF if serif else SANS, size)
        f.set_variation_by_axes([max(200 if serif else 100, weight)])
        _fcache[k] = f
    return _fcache[k]


def tt(s, size, color, weight=400, serif=False, stroke=0, stroke_color=None, fill=None):
    """Tight RGBA image of s. stroke draws an outline; fill=CLEAR with a stroke gives hollow letters."""
    f = font(size, weight, serif)
    b = f.getbbox(s, stroke_width=stroke)
    w, h = b[2] - b[0] + 2, b[3] - b[1] + 2
    img = Image.new("RGBA", (max(1, w), max(1, h)), CLEAR)
    ImageDraw.Draw(img).text((1 - b[0], 1 - b[1]), s, font=f, fill=color if fill is None else fill,
                             stroke_width=stroke, stroke_fill=stroke_color or color)
    return img


def uniform(imgs, w=None, h=None):
    """Pad images to one size (centred horizontally, bottom-aligned baseline kept by padding at top)."""
    w = w or max(i.width for i in imgs)
    h = h or max(i.height for i in imgs)
    out = []
    for i in imgs:
        c = Image.new("RGBA", (w, h), CLEAR)
        c.alpha_composite(i, ((w - i.width) // 2, (h - i.height) // 2))
        out.append(c)
    return out


def digits(size, color, weight=400, serif=False, **kw):
    """11 same-size digit images (0-9, minus) cut from one common box so baselines line up."""
    f = font(size, weight, serif)
    stroke = kw.get("stroke", 0)
    chars = list("0123456789-")
    boxes = [f.getbbox(c, stroke_width=stroke) for c in chars]
    top = min(b[1] for b in boxes[:10])
    bot = max(b[3] for b in boxes[:10])
    cw = max(b[2] - b[0] for b in boxes[:10]) + 2
    out = []
    for c, b in zip(chars, boxes):
        img = Image.new("RGBA", (cw, bot - top + 2), CLEAR)
        x = (cw - (b[2] - b[0])) // 2 - b[0]
        ImageDraw.Draw(img).text((x, 1 - top), c, font=f, fill=kw.get("fill", color), stroke_width=stroke,
                                 stroke_fill=kw.get("stroke_color", color))
        out.append(img)
    return out


def glow(img, color, radius=6, strength=2):
    """Neon look: blurred copies of the shape under it."""
    pad = radius * 3
    big = Image.new("RGBA", (img.width + 2 * pad, img.height + 2 * pad), CLEAR)
    big.alpha_composite(img, (pad, pad))
    a = big.getchannel("A").filter(ImageFilter.GaussianBlur(radius))
    halo = Image.new("RGBA", big.size, color[:3] + (0,))
    halo.putalpha(a.point(lambda v: min(255, v * strength)))
    out = Image.new("RGBA", big.size, CLEAR)
    out.alpha_composite(halo)
    out.alpha_composite(big)
    return out


def time_hm(y, ds_h, ds_m, sep=None, gap=4, x=None):
    """HH[sep]MM centred on one line (sep: image or None)."""
    dw = ds_h[0].width
    sw = sep.width + 2 * gap if sep is not None else gap * 2
    total = 2 * dw + sw + 2 * ds_m[0].width
    x0 = centered_x(total) if x is None else x
    els = [num(x0, y, "hour", ds_h, 2, True)]
    if sep is not None:
        els.append(Static(x0 + 2 * dw + gap, y + (ds_h[0].height - sep.height) // 2, sep))
    els.append(num(x0 + 2 * dw + sw, y, "minute", ds_m, 2, True))
    return els, total


def stacked(y, ds_h, ds_m, gap=6):
    hx = centered_x(2 * ds_h[0].width)
    mx = centered_x(2 * ds_m[0].width)
    return [num(hx, y, "hour", ds_h, 2, True), num(mx, y + ds_h[0].height + gap, "minute", ds_m, 2, True)]


def date_line(y, size, color, weight=400, serif=False, week=WEEK_EN, sep_gap=10, wcolor=None):
    """MM-DD  WEEKDAY centred."""
    ds = digits(size, color, weight, serif)
    dash = tt("-", size, color, weight, serif)
    words = uniform([tt(w, size, wcolor or color, weight, serif) for w in week])
    dw = ds[0].width * 2
    total = dw * 2 + dash.width + 6 + sep_gap + words[0].width
    x = centered_x(total)
    h = ds[0].height
    els = [num(x, y, "month", ds, 2, True),
           Static(x + dw + 3, y + (h - dash.height) // 2, dash),
           num(x + dw + dash.width + 6, y, "day", ds, 2, True),
           ImageList(x + 2 * dw + dash.width + 6 + sep_gap, y + (h - words[0].height) // 2, "weekday",
                     list(zip(range(7), words)))]
    return els


def value_row(y, icon, src, count, size, color, weight=400, x=None, unit=None):
    """Icon + number (+ unit) centred."""
    ds = digits(size, color, weight)
    uw = unit.width + 3 if unit is not None else 0
    total = icon.width + 6 + ds[0].width * count + uw
    x0 = centered_x(total) if x is None else x
    h = ds[0].height
    els = [Static(x0, y + (h - icon.height) // 2, icon), num(x0 + icon.width + 6, y, src, ds, count)]
    if unit is not None:
        els.append(Static(x0 + icon.width + 6 + ds[0].width * count + 3, y + h - unit.height, unit))
    return els


def weather_row(y, size, color, icon_size=None, x=None):
    """Weather icon + temperature + degree mark, centred."""
    isz = icon_size or round(size * 1.4)
    ds = digits(size, color, 500)
    deg = tt("°", size, color, 400)
    total = isz + 6 + ds[0].width * 2 + deg.width
    x0 = centered_x(total) if x is None else x
    h = ds[0].height
    return [weather_list(x0, y + (h - isz) // 2, isz),
            num(x0 + isz + 6, y, "temperature", ds, 2),
            Static(x0 + isz + 6 + ds[0].width * 2, y, deg)]


def full(draw_fn, bg=BLACK):
    L = Layer(W, H, bg)
    draw_fn(L)
    return Static(0, 0, L.done())


def solid(color):
    return Static(0, 0, Image.new("RGBA", (W, H), color))


def vgrad(c0, c1, h=H, w=W, steps=None):
    """Vertical gradient image (rows constant: compresses well)."""
    img = Image.new("RGBA", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / (h - 1)
        if steps:
            t = round(t * steps) / steps
        d.line([(0, y), (w, y)], fill=tuple(round(a + (b - a) * t) for a, b in zip(c0, c1)) + (255,))
    return img


def hand_list(src, values, state, size, make):
    """Hand image list over a square dial area centred on (CX, cy)."""
    return smart_list(0, 0, src, values, state, make)


def dial_hands(cy, size, hour_len, hour_w, hour_col, min_len, min_w, min_col, tail=0, hour_tip=None,
               min_tip=None):
    """Hour hand (12 positions, moves on the hour) and minute hand (60) around (CX, cy)."""
    x0, y0 = CX - size // 2, cy - size // 2

    def hand_img(deg, length, width, color, tip):
        L = Layer(size, size)
        c = size / 2
        x1, y1 = polar(c, c, length, deg)
        xt, yt = polar(c, c, -tail, deg)
        L.line(xt, yt, x1, y1, color, width)
        if tip:
            L.circle(x1, y1, tip[0], fill=tip[1])
        return L.done()

    hours = smart_list(x0, y0, "hour", range(24), lambda h: h % 12,
                       lambda s: hand_img(s * 30, hour_len, hour_w, hour_col, hour_tip))
    mins = smart_list(x0, y0, "minute", range(60), lambda m: m,
                      lambda m: hand_img(m * 6, min_len, min_w, min_col, min_tip))
    return [hours, mins]


def ring_img(size, r, width, frac, color, track):
    L = Layer(size, size)
    c = size / 2
    if track:
        L.arc(c, c, r, width, 0, 360, track)
    if frac > 0:
        L.arc(c, c, r, width, 0, 360 * min(1.0, frac) - (0.01 if frac >= 1 else 0), color)
    return L.done()


def progress(x, y, src, steps, make):
    vals = [round(i * 100 / steps) for i in range(steps + 1)]
    return ImageList(x, y, src, [(v, make(v / 100)) for v in vals])


def zone_dots(y, r=6, gap=34, off=(60, 60, 60, 255), on=RED):
    """Heart-zone lights (rest / aerobic / anaerobic), thresholds patched by the app."""
    from faces6 import HR_AEROBIC_PLACEHOLDER as A, HR_ANAEROBIC_PLACEHOLDER as N
    dw = 2 * r + 2 * gap

    def zone(n):
        L = Layer(dw, 2 * r)
        for k in range(3):
            L.circle(r + k * gap, r, r, fill=on if k < n else off)
        return L.done()

    return ImageList(centered_x(dw), y, "heart", [(0, zone(0)), (1, zone(1)), (A, zone(2)), (N, zone(3))])


# ================================================================ 經典: Chinese word clock

ZH_GRID = ["現在是凌晨零",
           "上午中午下午",
           "晚上一兩三四",
           "五六七八九十",
           "十一十二點整",
           "零十二十三十",
           "四十五十六七",
           "一二三四五六",
           "七八九十分鐘"]
ZH_PERIOD = {"凌晨": (0, 3), "上午": (1, 0), "中午": (1, 2), "下午": (1, 4), "晚上": (2, 0)}
ZH_HOUR = {1: [(2, 2)], 2: [(2, 3)], 3: [(2, 4)], 4: [(2, 5)], 5: [(3, 0)], 6: [(3, 1)], 7: [(3, 2)],
           8: [(3, 3)], 9: [(3, 4)], 10: [(3, 5)], 11: [(4, 0), (4, 1)], 12: [(4, 2), (4, 3)]}
ZH_TENS = {0: [(5, 0)], 1: [(5, 1)], 2: [(5, 2), (5, 3)], 3: [(5, 4), (5, 5)], 4: [(6, 0), (6, 1)],
           5: [(6, 2), (6, 3)]}
ZH_UNITS = {1: (7, 0), 2: (7, 1), 3: (7, 2), 4: (7, 3), 5: (7, 4), 6: (7, 5), 7: (8, 0), 8: (8, 1), 9: (8, 2)}
ZH_FEN, ZH_DIAN, ZH_ZHENG = (8, 4), (4, 4), (4, 5)


def zh_period(h):
    if h < 6:
        return "凌晨"
    if h < 12:
        return "上午"
    if h == 12:
        return "中午"
    return "下午" if h < 18 else "晚上"


def zh_minute_cells(m):
    """Cells lit for the minute: 整 at :00, else tens (零 for 01-09) + unit + 分 (十分, 二十分 ...)."""
    if m == 0:
        return [ZH_ZHENG]
    cells = list(ZH_TENS[m // 10]) if m >= 10 else list(ZH_TENS[0])
    if m % 10:
        cells.append(ZH_UNITS[m % 10])
    return cells + [ZH_FEN]


def f_words_zh():
    cw, rh, gx, gy = 33, 38, 7, 88
    dim = (52, 52, 52, 255)
    cache = {}

    def glyph(ch, color):
        k = (ch, color)
        if k not in cache:
            cache[k] = tt(ch, 27, color, 700)
        return cache[k]

    def put(L, r, c, color, oy=0):
        g = glyph(ZH_GRID[r][c], color)
        L.paste(g, gx + c * cw + (cw - g.width) / 2, gy + r * rh + (rh - 32) / 2 - oy)

    def bg(L):
        for r, row in enumerate(ZH_GRID):
            for c in range(len(row)):
                put(L, r, c, WHITE if (r == 0 and c < 3) else dim)

    py0, py1 = gy - 2, gy + 3 * rh
    hy0, hy1 = gy + 2 * rh - 2, gy + 5 * rh
    my0, my1 = gy + 4 * rh - 2, gy + 9 * rh

    def period(p):
        L = Layer(W, py1 - py0)
        r, c0 = ZH_PERIOD[p]
        for c in (c0, c0 + 1):
            put(L, r, c, WHITE, py0)
        return L.done()

    def hour(n):
        L = Layer(W, hy1 - hy0)
        for r, c in ZH_HOUR[n] + [ZH_DIAN]:
            put(L, r, c, WHITE, hy0)
        return L.done()

    def minute(m):
        L = Layer(W, my1 - my0)
        for r, c in zh_minute_cells(m):
            put(L, r, c, RED, my0)
        return L.done()

    els = [background(bg),
           smart_list(0, py0, "hour", range(24), zh_period, period),
           smart_list(0, hy0, "hour", range(24), h12, hour),
           smart_list(0, my0, "minute", range(60), lambda m: m, minute)]
    els += date_line(40, 22, GREY, 400, week=WEEK_ZH, wcolor=GREY)
    els.append(zone_dots(gy + 9 * rh + 18))
    return (Face(_id(179), "字鐘", els), "經典",
            "中文文字鐘：亮起來的字由左到右、由上到下讀就是時間，例如「現在是上午十點零八分」。格子裡只有時間會用到的字。",
            [["白字", "時段與小時（凌晨／上午／中午／下午／晚上，十二小時制）"],
             ["紅字", "分鐘：整點是「整」，01–09 分是「零○分」，其他是「○十○分」"],
             ["下面三個點", "心率區間：休息／有氧／無氧"], ["上方", "月-日與星期"]])


# ================================================================ 字體

def f_serif():
    gold = (222, 190, 120, 255)
    els = [solid(BLACK)]
    els += stacked(92, digits(150, WHITE, 500, True), digits(150, gold, 300, True), gap=0)
    els += date_line(420, 22, GREY, 400, True)
    return (Face(_id(180), "Serif", els), CATS["type"], "大大的襯線字體：白色小時、金色分鐘，像雜誌封面。",
            [["白色大字", "小時"], ["金色大字", "分鐘"], ["下方", "月-日與星期"]])


def f_heavy():
    hot = (255, 92, 36, 255)
    els = [solid(BLACK)]
    els += stacked(70, digits(170, hot, 900), digits(170, WHITE, 900), gap=-10)
    els += value_row(448, icon_bolt(18, GREY), "battery", 3, 20, GREY, 500)
    return (Face(_id(181), "Heavy", els), CATS["type"], "最粗的字重塞滿整個螢幕，一眼就看得到時間。",
            [["橘色", "小時"], ["白色", "分鐘"], ["⚡", "電量 %"]])


def f_thin():
    els = [solid(BLACK)]
    els += stacked(110, digits(140, WHITE, 100), digits(140, (150, 150, 150, 255), 100), gap=6)
    line = Layer(60, 2)
    line.rect(0, 0, 60, 2, fill=RED)
    els.append(Static(centered_x(60), 420, line.done()))
    els += date_line(438, 20, GREY, 200)
    return (Face(_id(182), "Thin", els), CATS["type"], "極細字重、大量留白，安靜的極簡錶盤。",
            [["白色", "小時"], ["灰色", "分鐘"], ["下方", "月-日與星期"]])


def f_outline():
    els = [solid(BLACK)]
    els += stacked(80, digits(160, WHITE, 800, stroke=3, fill=BLACK, stroke_color=WHITE),
                   digits(160, RED, 800), gap=-6)
    els += weather_row(440, 22, LIGHT)
    return (Face(_id(183), "Outline", els), CATS["type"], "空心描邊的小時配實心紅色分鐘。",
            [["空心字", "小時"], ["紅色實心", "分鐘"], ["下方", "天氣與氣溫"]])


def f_column():
    """Four digits in a column, one per row."""
    cols = [WHITE, WHITE, (255, 196, 0, 255), (255, 196, 0, 255)]
    size, rows_y = 110, [40, 152, 264, 376]

    def pair(v, c0, c1):
        a, b = tt(str(v // 10), size, c0, 800), tt(str(v % 10), size, c1, 800)
        return uniform([a, b], 90, 118)

    def make(v, i):
        img = Image.new("RGBA", (90, 112 * 2), CLEAR)
        p = pair(v, cols[i], cols[i + 1])
        img.alpha_composite(p[0], (0, 0))
        img.alpha_composite(p[1], (0, 112))
        return img

    els = [solid(BLACK),
           smart_list(centered_x(90), rows_y[0], "hour", range(24), lambda h: h, lambda h: make(h, 0)),
           smart_list(centered_x(90), rows_y[2], "minute", range(60), lambda m: m, lambda m: make(m, 2))]
    return (Face(_id(184), "Column", els), CATS["type"], "四個數字直直排一排：上兩個是小時、下兩個是分鐘。",
            [["白色兩個", "小時"], ["黃色兩個", "分鐘"]])


ZH_NUM = "零一二三四五六七八九"


def zh_number(n):
    if n < 10:
        return ZH_NUM[n]
    if n < 20:
        return "十" + (ZH_NUM[n % 10] if n % 10 else "")
    return ZH_NUM[n // 10] + "十" + (ZH_NUM[n % 10] if n % 10 else "")


def f_kanji():
    ink = (238, 232, 220, 255)
    seal = (200, 40, 40, 255)

    def hour_img(h):
        return uniform([tt(zh_number(h) + "時", 54, ink, 700, True)], 200, 70)[0]

    def min_img(m):
        s = "整" if m == 0 else (("零" if m < 10 else "") + zh_number(m) + "分")
        return uniform([tt(s, 54, ink, 400, True)], 210, 70)[0]

    def day_img(d):
        return uniform([tt(zh_number(d) + "日", 26, GREY, 400, True)], 110, 34)[0]

    def mon_img(mo):
        return uniform([tt(zh_number(mo) + "月", 26, GREY, 400, True)], 90, 34)[0]

    stamp = Layer(46, 46)
    stamp.rect(0, 0, 46, 46, fill=seal, radius=6)
    s = stamp.done()
    s.alpha_composite(uniform([tt("今", 30, ink, 700, True)], 46, 46)[0])
    els = [solid((12, 10, 8, 255)),
           smart_list(centered_x(200), 150, "hour", range(24), lambda h: h, hour_img),
           smart_list(centered_x(210), 240, "minute", range(60), lambda m: m, min_img),
           ImageList(16, 380, "month", [(m, mon_img(m)) for m in range(1, 13)]),
           ImageList(100, 380, "day", [(d, day_img(d)) for d in range(1, 32)]),
           ImageList(centered_x(110), 420, "weekday",
                     list(zip(range(7), uniform([tt(w, 24, GREY, 400, True) for w in WEEK_ZH], 110, 34)))),
           Static(centered_x(46), 80, s)]
    return (Face(_id(185), "漢字", els), CATS["type"], "用國字寫時間：「十時零八分」，襯線字配一個紅色印章。",
            [["大字", "時與分（24 小時制）"], ["下方", "月、日、星期"], ["紅色印章", "裝飾"]])


def f_split():
    red = (220, 30, 40, 255)

    def bg(L):
        L.rect(0, 0, W, H // 2, fill=red)
        L.rect(0, H // 2, W, H, fill=(245, 245, 240, 255))

    els = [full(bg)]
    dh = digits(150, WHITE, 800)
    dm = digits(150, (20, 20, 20, 255), 800)
    els.append(num(centered_x(2 * dh[0].width), H // 2 - dh[0].height - 20, "hour", dh, 2, True))
    els.append(num(centered_x(2 * dm[0].width), H // 2 + 20, "minute", dm, 2, True))
    return (Face(_id(186), "Split", els), CATS["type"], "上紅下白各佔一半，小時和分鐘各自一個顏色。",
            [["紅色上半", "小時"], ["白色下半", "分鐘"]])


# ================================================================ 指針

DIAL_Y, DIAL_R = 260, 98


def ticks(L, cy, r, color, major=None, n=60, lmin=6, lmaj=14, wmin=1.5, wmaj=4):
    for i in range(n):
        big = i % 5 == 0
        a = i * 360 / n
        x0, y0 = polar(CX, cy, r, a)
        x1, y1 = polar(CX, cy, r - (lmaj if big else lmin), a)
        L.line(x0, y0, x1, y1, major if (big and major) else color, wmaj if big else wmin)


def f_classic():
    def bg(L):
        ticks(L, DIAL_Y, DIAL_R, (120, 120, 120, 255), WHITE)
        for n, a in ((12, 0), (3, 90), (6, 180), (9, 270)):
            g = tt(str(n), 26, WHITE, 400, True)
            x, y = polar(CX, DIAL_Y, DIAL_R - 34, a)
            L.paste(g, x - g.width / 2, y - g.height / 2)

    els = [full(bg)]
    els += dial_hands(DIAL_Y, 200, 52, 7, WHITE, 82, 4, WHITE, tail=12)
    cap = Layer(16, 16)
    cap.circle(8, 8, 7, fill=RED)
    els.append(Static(CX - 8, DIAL_Y - 8, cap.done()))
    els += date_line(80, 20, GREY, 400)
    els += value_row(424, icon_bolt(16, GREY), "battery", 3, 20, GREY)
    return (Face(_id(187), "Classic", els), CATS["hands"], "傳統指針錶：刻度、12／3／6／9 數字、白色指針。",
            [["短針", "小時（整點才跳一格）"], ["長針", "分鐘"], ["上方", "月-日與星期"], ["⚡", "電量"]])


def f_minimal():
    def bg(L):
        L.circle(CX, DIAL_Y - DIAL_R + 6, 4, fill=WHITE)

    els = [full(bg)]
    els += dial_hands(DIAL_Y, 200, 54, 9, WHITE, 90, 5, ORANGE)
    cap = Layer(14, 14)
    cap.circle(7, 7, 6, fill=ORANGE)
    els.append(Static(CX - 7, DIAL_Y - 7, cap.done()))
    return (Face(_id(188), "Minimal", els), CATS["hands"], "只有兩根針和 12 點的一個小點，其他什麼都沒有。",
            [["白色短針", "小時（整點才跳一格）"], ["橘色長針", "分鐘"]])


def f_railway():
    face = (244, 244, 240, 255)
    ink = (20, 20, 20, 255)

    def bg(L):
        L.circle(CX, DIAL_Y, DIAL_R + 4, fill=face)
        ticks(L, DIAL_Y, DIAL_R - 4, ink, ink, lmin=8, lmaj=22, wmin=2.5, wmaj=7)

    els = [full(bg)]
    els += dial_hands(DIAL_Y, 200, 56, 9, ink, 84, 6, ink, tail=18,
                      min_tip=(7, (220, 30, 40, 255)))
    els += date_line(110, 20, LIGHT, 500)
    return (Face(_id(189), "Railway", els), CATS["hands"], "車站時鐘風格：白色錶面、粗黑刻度，分針尖端一顆紅點。",
            [["短針", "小時（整點才跳一格）"], ["長針＋紅點", "分鐘"], ["上方", "月-日與星期"]])


def f_duo():
    cy, r = 150, 70

    def bg(L):
        ticks(L, cy, r, (90, 90, 90, 255), WHITE, n=12, lmaj=10, wmaj=3)

    els = [full(bg)]
    x0 = CX - 72
    for el in dial_hands(cy, 144, 36, 6, WHITE, 58, 3, RED):
        el.x, el.y = x0, cy - 72
        els.append(el)
    ds = digits(68, WHITE, 600)
    colon = tt(":", 56, RED, 600)
    els += time_hm(270, ds, ds, colon, 2)[0]
    els += date_line(392, 20, GREY)
    els += weather_row(436, 20, LIGHT)
    return (Face(_id(190), "Duo", els), CATS["hands"], "上面小指針錶、下面數字時間，兩種一起看。",
            [["指針", "時與分"], ["數字", "時：分"], ["下方", "日期、天氣"]])


def f_pie():
    teal = (40, 200, 180, 255)

    def sector(m):
        L = Layer(2 * DIAL_R, 2 * DIAL_R)
        L.circle(DIAL_R, DIAL_R, DIAL_R, fill=(30, 30, 30, 255))
        if m:
            L.d.pieslice([0, 0, 2 * DIAL_R * 4, 2 * DIAL_R * 4], -90, -90 + m * 6, fill=teal)
        return L.done()

    def hour(h):
        return uniform([tt(str(h), 96, WHITE, 800)], 130, 110)[0]

    disc = Layer(120, 120)
    disc.circle(60, 60, 58, fill=BLACK)
    els = [solid(BLACK),
           smart_list(CX - DIAL_R, DIAL_Y - DIAL_R, "minute", range(60), lambda m: m, sector),
           Static(CX - 60, DIAL_Y - 60, disc.done()),
           smart_list(CX - 65, DIAL_Y - 55, "hour", range(24), lambda h: h, hour)]
    els += date_line(90, 20, GREY)
    els += value_row(410, icon_steps(18, GREY), "steps", 5, 20, GREY)
    return (Face(_id(191), "Pie", els), CATS["hands"], "分鐘是一塊越來越大的扇形，中間是小時數字。",
            [["綠色扇形", "分鐘（滿一圈 = 60 分）"], ["中間數字", "小時"], ["腳印", "今日步數"]])


# ================================================================ 亮色

def f_paper():
    paper = (238, 230, 214, 255)
    ink = (60, 45, 35, 255)
    els = [solid(paper)]
    els += stacked(100, digits(140, ink, 600, True), digits(140, (170, 70, 50, 255), 400, True), gap=0)
    rule = Layer(150, 2)
    rule.rect(0, 0, 150, 2, fill=ink)
    els.append(Static(centered_x(150), 404, rule.done()))
    els += date_line(416, 22, ink, 500, True)
    return (Face(_id(192), "Paper", els), CATS["light"], "米色紙張配深棕色襯線字，像一本書的扉頁。",
            [["深棕大字", "小時"], ["紅棕大字", "分鐘"], ["下方", "月-日與星期"]])


def f_mint():
    bg_c = (214, 240, 228, 255)
    ink = (24, 60, 52, 255)
    card = (255, 255, 255, 255)

    def bg(L):
        for i, y in enumerate((330, 392)):
            L.rect(20, y, 102, y + 52, fill=card, radius=16)
            L.rect(110, y, 192, y + 52, fill=card, radius=16)

    els = [full(bg, bg_c)]
    ds = digits(96, ink, 700)
    els += stacked(80, ds, ds, gap=0)
    els += value_row(345, icon_steps(16, ink), "steps", 5, 17, ink, 600, x=28)
    els += value_row(345, icon_heart(16, (220, 70, 80, 255)), "heart", 3, 17, ink, 600, x=124)
    els += value_row(407, icon_flame(16, (240, 120, 40, 255)), "calories", 4, 17, ink, 600, x=28)
    els += value_row(407, icon_bolt(16, ink), "battery", 3, 17, ink, 600, x=124)
    return (Face(_id(193), "Mint", els), CATS["light"], "薄荷綠底配白色小卡片，資料一格一格排好。",
            [["大字", "時與分"], ["腳印", "步數"], ["♥", "心率"], ["火焰", "卡路里"], ["⚡", "電量"]])


def f_calendar():
    red = (210, 40, 45, 255)
    page = (250, 250, 248, 255)
    ink = (30, 30, 30, 255)

    def bg(L):
        L.rect(16, 60, W - 16, 400, fill=page, radius=18)
        L.rect(16, 60, W - 16, 130, fill=red, radius=18)
        L.rect(16, 110, W - 16, 130, fill=red)
        for x in (60, W - 60):
            L.circle(x, 60, 7, fill=(90, 90, 90, 255))

    months = uniform([tt(m, 34, WHITE, 800) for m in MONTH_EN])
    days = digits(150, ink, 800)
    weeks = uniform([tt(w, 24, red, 700) for w in WEEK_EN])
    els = [full(bg),
           ImageList(centered_x(months[0].width), 76, "month", list(zip(range(1, 13), months))),
           num(centered_x(2 * days[0].width), 150, "day", days, 2, True),
           ImageList(centered_x(weeks[0].width), 350, "weekday", list(zip(range(7), weeks)))]
    ds = digits(30, LIGHT, 500)
    els += time_hm(430, ds, ds, tt(":", 26, RED, 500), 2)[0]
    return (Face(_id(194), "Calendar", els), CATS["light"], "撕頁日曆：紅色月份、超大日期、下面是星期，時間在最下面。",
            [["紅色頁首", "月份"], ["大數字", "今天幾號"], ["紅字", "星期"], ["最下面", "時間"]])


# ================================================================ 繽紛

SKY = [(10, 14, 40), (10, 14, 40), (14, 18, 52), (20, 24, 70), (40, 40, 100), (120, 80, 130), (240, 140, 110),
       (250, 180, 120), (130, 190, 230), (90, 170, 235), (70, 160, 240), (60, 150, 240), (55, 145, 240),
       (60, 150, 240), (70, 160, 240), (90, 170, 235), (130, 170, 220), (240, 150, 100), (220, 90, 90),
       (110, 60, 120), (50, 40, 100), (30, 26, 80), (18, 20, 60), (12, 15, 46)]


def f_sky():
    def frame(h):
        top = SKY[h]
        bot = SKY[(h + 1) % 24]
        return vgrad(tuple(max(0, c - 30) for c in top), bot, steps=26)

    els = [smart_list(0, 0, "hour", range(24), lambda h: h, frame)]
    ds = digits(130, WHITE, 300)
    els += stacked(120, ds, ds, gap=0)
    els += date_line(420, 20, WHITE, 500)
    return (Face(_id(195), "Sky", els), CATS["color"], "整面背景是天空的顏色，跟著時間從深夜藍、日出橘、白天藍到黃昏紅。",
            [["背景顏色", "現在的時段（每小時換）"], ["大字", "時與分"], ["下方", "月-日與星期"]])


def f_neon():
    pink, cyan = (255, 60, 170, 255), (60, 230, 255, 255)
    dh = [glow(i, pink, 7, 3) for i in digits(120, pink, 300)]
    dm = [glow(i, cyan, 7, 3) for i in digits(120, cyan, 300)]
    els = [solid((8, 4, 18, 255))]
    els += stacked(70, dh, dm, gap=-30)
    els += date_line(440, 20, (200, 160, 255, 255), 400)
    return (Face(_id(196), "Neon", els), CATS["color"], "霓虹燈管：粉紅小時、青色分鐘，會發光。",
            [["粉紅", "小時"], ["青色", "分鐘"], ["下方", "月-日與星期"]])


def f_synth():
    def bg(L):
        L.img.alpha_composite(vgrad((20, 6, 40), (120, 30, 100), h=300).resize((W * 4, 300 * 4)), (0, 0))
        sun_y, r = 300, 78
        for i in range(0, 2 * r, 1):
            y = sun_y - r + i
            t = i / (2 * r)
            if y > sun_y - 6:
                continue
            if i > r * 0.9 and (i // 7) % 2:
                continue
            half = math.sqrt(max(0, r * r - (r - i) ** 2))
            c = (255, round(220 - 150 * t), round(80 + 40 * t), 255)
            L.line(CX - half, y, CX + half, y, c, 1.2, round_caps=False)
        L.rect(0, 300, W, H, fill=(14, 4, 30, 255))
        for k in range(1, 12):
            y = 300 + (k ** 1.8) * 2.2
            L.line(0, y, W, y, (255, 50, 200, 255), 1.4, round_caps=False)
        for k in range(-8, 9):
            L.line(CX + k * 10, 300, CX + k * 70, H, (255, 50, 200, 255), 1.4, round_caps=False)

    els = [full(bg)]
    chrome = digits(62, (255, 240, 255, 255), 800, stroke=2, stroke_color=(255, 60, 200, 255))
    els += time_hm(120, chrome, chrome, tt(":", 54, (255, 60, 200, 255), 800), 2)[0]
    els += date_line(70, 18, (255, 170, 230, 255), 500)
    return (Face(_id(197), "Synth", els), CATS["color"], "八零年代合成器浪潮：條紋夕陽、粉紅格線地板。",
            [["大字", "時：分"], ["上方", "月-日與星期"]])


def f_memphis():
    rnd = random.Random(5)
    pal = [(255, 120, 150, 255), (255, 210, 70, 255), (90, 200, 255, 255), (150, 230, 140, 255)]

    def bg(L):
        for _ in range(16):
            x, y = rnd.uniform(0, W), rnd.uniform(20, H - 20)
            c = rnd.choice(pal)
            k = rnd.randrange(4)
            if k == 0:
                L.circle(x, y, rnd.uniform(5, 12), fill=c)
            elif k == 1:
                s = rnd.uniform(10, 18)
                L.polygon([(x, y - s), (x + s, y + s), (x - s, y + s)], c)
            elif k == 2:
                pts = [(x + i * 6, y + (5 if i % 2 else -5)) for i in range(6)]
                for a, b in zip(pts, pts[1:]):
                    L.line(a[0], a[1], b[0], b[1], c, 3)
            else:
                L.circle(x, y, rnd.uniform(8, 13), outline=c, width=3)
        L.rect(20, 150, W - 20, 380, fill=(30, 34, 70, 255), radius=26)

    els = [full(bg, (40, 44, 90, 255))]
    shadow = digits(96, (255, 120, 150, 255), 900)
    ds = digits(96, WHITE, 900)
    for d, off in ((shadow, 5), (ds, 0)):
        for el in stacked(160 + off, d, d, gap=6):
            el.x += off
            els.append(el)
    return (Face(_id(198), "Memphis", els), CATS["color"], "孟菲斯風格：亂撒的彩色三角、圓點、波浪，粗字加粉紅陰影。",
            [["白色粗字", "上面小時、下面分鐘"]])


def f_stripes():
    cols = [(255, 90, 60, 255), (255, 190, 40, 255), (60, 190, 170, 255), (60, 110, 230, 255)]

    def bg(L):
        for k in range(-30, 40):
            c = cols[k % 4]
            x = k * 28
            L.polygon([(x, 0), (x + 28, 0), (x + 28 - H * 0.6, H), (x - H * 0.6, H)], c)
        L.rect(26, 170, W - 26, 350, fill=(16, 16, 16, 255), radius=22)

    els = [full(bg)]
    ds = digits(68, WHITE, 700)
    els += stacked(184, ds, ds, gap=4)
    return (Face(_id(199), "Stripes", els), CATS["color"], "斜斜的彩色條紋，中間一塊黑色放時間。",
            [["上面", "小時"], ["下面", "分鐘"]])


def f_rings():
    size = 200
    cols = [((255, 60, 90, 255), (60, 20, 30, 255), "step_progress", 90),
            ((140, 240, 60, 255), (30, 60, 20, 255), "calorie_progress", 70),
            ((60, 200, 255, 255), (15, 50, 60, 255), "battery", 50)]
    els = [solid(BLACK)]
    for col, track, src, r in cols:
        els.append(progress(CX - size // 2, 200 - size // 2, src, 20,
                            lambda f, col=col, track=track, r=r: ring_img(size, r, 16, f, col, track)))
    ds = digits(30, WHITE, 600)
    els += time_hm(185, ds, ds, tt(":", 26, WHITE, 600), 1)[0]
    els += value_row(330, icon_steps(16, cols[0][0]), "steps", 5, 20, WHITE)
    els += value_row(362, icon_flame(16, cols[1][0]), "calories", 4, 20, WHITE)
    els += value_row(394, icon_bolt(16, cols[2][0]), "battery", 3, 20, WHITE)
    els += date_line(440, 18, GREY)
    return (Face(_id(200), "Rings", els), CATS["color"], "三圈彩色圓環：步數、卡路里、電量，各自走到目標的多少。",
            [["紅圈", "步數目標進度"], ["綠圈", "卡路里目標進度"], ["藍圈", "電量"], ["中間", "時間"]])


def f_bars():
    specs = [("hour", 23, (255, 90, 80, 255), "H"), ("minute", 59, (255, 190, 60, 255), "M"),
             ("step_progress", 100, (90, 210, 140, 255), "S"), ("battery", 100, (80, 160, 255, 255), "B")]
    bw, bh, top = 30, 300, 80
    gap = (W - 4 * bw) // 5
    els = [solid(BLACK)]
    for i, (src, vmax, col, lab) in enumerate(specs):
        x = gap + i * (bw + gap)

        def bar(v, col=col, vmax=vmax):
            L = Layer(bw, bh)
            L.rect(0, 0, bw, bh, fill=(30, 30, 30, 255), radius=bw / 2)
            f = min(1.0, v / vmax)
            if f > 0:
                hh = max(bw, bh * f)
                L.rect(0, bh - hh, bw, bh, fill=col, radius=bw / 2)
            return L.done()

        vals = range(0, vmax + 1) if vmax < 60 else range(0, vmax + 1, 5)
        els.append(smart_list(x, top, src, vals, lambda v: v, bar))
        g = tt(lab, 18, col, 700)
        els.append(Static(x + (bw - g.width) // 2, top + bh + 10, g))
    ds = digits(34, WHITE, 600)
    els += time_hm(430, ds, ds, tt(":", 30, RED, 600), 2)[0]
    return (Face(_id(201), "Bars", els), CATS["color"], "四根直條：小時、分鐘、步數進度、電量，越高越滿。",
            [["H", "小時（0–23）"], ["M", "分鐘（0–59）"], ["S", "步數目標進度"], ["B", "電量"], ["下方", "時間"]])


PIPS = {1: [(1, 1)], 2: [(0, 0), (2, 2)], 3: [(0, 0), (1, 1), (2, 2)], 4: [(0, 0), (2, 0), (0, 2), (2, 2)],
        5: [(0, 0), (2, 0), (1, 1), (0, 2), (2, 2)], 6: [(0, 0), (0, 1), (0, 2), (2, 0), (2, 1), (2, 2)],
        7: [(0, 0), (0, 1), (0, 2), (2, 0), (2, 1), (2, 2), (1, 1)],
        8: [(0, 0), (0, 1), (0, 2), (2, 0), (2, 1), (2, 2), (1, 0), (1, 2)],
        9: [(x, y) for x in range(3) for y in range(3)], 0: []}


def die(n, s, body, pip):
    L = Layer(s, s)
    L.rect(0, 0, s, s, fill=body, radius=s * 0.18)
    for x, y in PIPS[n]:
        L.circle(s * (0.25 + 0.25 * x), s * (0.25 + 0.25 * y), s * 0.085, fill=pip)
    return L.done()


def f_dice():
    s, g = 84, 12

    def pair(v, body, pip):
        img = Image.new("RGBA", (2 * s + g, s), CLEAR)
        img.alpha_composite(die(v // 10, s, body, pip), (0, 0))
        img.alpha_composite(die(v % 10, s, body, pip), (s + g, 0))
        return img

    x = centered_x(2 * s + g)
    els = [solid((10, 60, 40, 255)),
           smart_list(x, 130, "hour", range(24), lambda h: h, lambda h: pair(h, (245, 245, 245, 255), (20, 20, 20, 255))),
           smart_list(x, 250, "minute", range(60), lambda m: m, lambda m: pair(m, (210, 30, 40, 255), WHITE))]
    els += date_line(400, 20, (200, 230, 210, 255))
    return (Face(_id(202), "Dice", els), CATS["color"], "綠色賭桌上的骰子：點數就是數字（空白骰子 = 0，可到 9 點）。",
            [["白骰子", "小時的十位、個位"], ["紅骰子", "分鐘的十位、個位"], ["沒有點", "0"]])


def f_battery():
    def cell(f):
        L = Layer(120, 230)
        L.rect(0, 14, 120, 230, outline=WHITE, width=5, radius=20)
        L.rect(38, 0, 82, 18, fill=WHITE, radius=5)
        if f > 0:
            hh = 200 * f
            col = (80, 220, 110, 255) if f > 0.2 else (230, 50, 50, 255)
            L.rect(12, 222 - hh, 108, 222, fill=col, radius=10)
        return L.done()

    els = [solid(BLACK), progress(centered_x(120), 150, "battery", 20, cell)]
    els += value_row(395, icon_bolt(22, WHITE), "battery", 3, 40, WHITE, 700, unit=tt("%", 24, GREY, 500))
    ds = digits(40, LIGHT, 500)
    els += time_hm(80, ds, ds, tt(":", 34, RED, 500), 2)[0]
    return (Face(_id(203), "Battery", els), CATS["color"], "一顆大電池，裡面的綠色就是手環剩多少電（20% 以下變紅）。",
            [["電池", "電量"], ["上方", "時間"]])


# ================================================================ 場景

def pixel_rect(L, x, y, w, h, c, p=4):
    L.rect(x * p, y * p, (x + w) * p, (y + h) * p, fill=c)


def f_pixel():
    p = 4

    def scene(night):
        L = Layer(W, 260)
        sky = (20, 24, 60, 255) if night else (110, 180, 255, 255)
        L.rect(0, 0, W, 260, fill=sky)
        if night:
            pixel_rect(L, 38, 6, 5, 5, (250, 250, 210, 255))
            pixel_rect(L, 40, 6, 3, 3, sky)
            for sx, sy in ((5, 4), (15, 12), (28, 3), (8, 20), (47, 18), (33, 15)):
                pixel_rect(L, sx, sy, 1, 1, WHITE)
        else:
            pixel_rect(L, 38, 5, 6, 6, (255, 210, 60, 255))
            for cx0, cy0 in ((6, 10), (24, 6)):
                pixel_rect(L, cx0, cy0, 8, 2, WHITE)
                pixel_rect(L, cx0 + 2, cy0 - 1, 4, 1, WHITE)
        m1 = (60, 70, 120, 255) if night else (90, 120, 160, 255)
        m2 = (30, 60, 40, 255) if night else (70, 150, 80, 255)
        for x in range(0, 54):
            h1 = 18 + abs((x % 22) - 11)
            pixel_rect(L, x, 65 - h1, 1, h1, m1)
        for x in range(0, 54):
            h2 = 8 + abs((x % 14) - 7) // 2
            pixel_rect(L, x, 65 - h2, 1, h2, m2)
        return L.done()

    els = [solid(BLACK), smart_list(0, 260, "hour", range(24), lambda h: h < 6 or h >= 18, scene)]
    ds = fonts.digit_set(9, WHITE, "square")
    colon = fonts.render(":", 9, (255, 210, 60, 255), "square")
    els += time_hm(110, ds, ds, colon, 4)[0]
    dd = fonts.digit_set(3.4, (160, 160, 160, 255), "square")
    els += [num(centered_x(4 * dd[0].width + 14), 60, "month", dd, 2, True),
            num(centered_x(4 * dd[0].width + 14) + 2 * dd[0].width + 14, 60, "day", dd, 2, True)]
    return (Face(_id(204), "Pixel", els), CATS["scene"], "八位元像素風：白天藍天太陽、晚上月亮星星，下面是山。",
            [["像素大字", "時：分"], ["上方", "月 日"], ["風景", "18–6 點是夜晚"]])


def f_ocean():
    def bg(L):
        L.img.alpha_composite(vgrad((10, 40, 90), (40, 140, 200), h=300).resize((W * 4, 300 * 4)), (0, 0))
        L.circle(160, 250, 26, fill=(255, 230, 150, 255))
        for k, (col, amp, base) in enumerate((((20, 90, 170, 255), 6, 300), ((15, 70, 140, 255), 8, 340),
                                               ((10, 50, 110, 255), 10, 390), ((6, 32, 80, 255), 12, 440))):
            pts = [(x, base + amp * math.sin(x / 18 + k * 1.3)) for x in range(0, W + 4, 4)]
            L.polygon(pts + [(W, H), (0, H)], col)

    def boat(m):
        L = Layer(W, 40)
        x = 20 + (W - 40) * m / 59
        L.polygon([(x - 16, 24), (x + 16, 24), (x + 10, 32), (x - 10, 32)], (240, 240, 240, 255))
        L.polygon([(x, 2), (x, 22), (x + 12, 22)], (255, 255, 255, 255))
        L.line(x, 2, x, 24, (200, 200, 200, 255), 1.5)
        return L.done()

    els = [full(bg), smart_list(0, 268, "minute", range(60), lambda m: m, boat)]
    ds = digits(70, WHITE, 300)
    els += time_hm(96, ds, ds, tt(":", 58, WHITE, 300), 2)[0]
    els += date_line(52, 18, (200, 230, 255, 255))
    return (Face(_id(205), "Ocean", els), CATS["scene"], "大海和夕陽，小帆船每分鐘往右開一點，一小時開過整片海。",
            [["大字", "時：分"], ["小帆船", "分鐘（左邊 0 分、右邊 59 分）"]])


def f_forest():
    def scene(night):
        L = Layer(W, H)
        top, bot = ((8, 12, 30), (30, 40, 70)) if night else ((120, 190, 230), (220, 235, 220))
        L.img.alpha_composite(vgrad(top, bot).resize((W * 4, H * 4)), (0, 0))
        if night:
            L.circle(150, 120, 22, fill=(245, 240, 210, 255))
            L.circle(160, 114, 20, fill=top + (255,))
        else:
            L.circle(150, 120, 24, fill=(255, 220, 120, 255))
        rnd = random.Random(3)
        for layer, (col, base, hmin, hmax) in enumerate((((40, 70, 60) if night else (110, 160, 120), 360, 60, 110),
                                                        ((20, 45, 35) if night else (60, 120, 80), 410, 80, 140),
                                                        ((8, 22, 16) if night else (30, 80, 50), 470, 100, 170))):
            x = -10
            while x < W + 20:
                hgt = rnd.uniform(hmin, hmax)
                w = hgt * 0.42
                L.polygon([(x, base), (x + w / 2, base - hgt), (x + w, base)], col + (255,))
                x += w * rnd.uniform(0.5, 0.8)
            L.rect(0, base - 2, W, H, fill=col + (255,))
        return L.done()

    els = [smart_list(0, 0, "hour", range(24), lambda h: h < 6 or h >= 18, scene)]
    ds = digits(72, WHITE, 200)
    els += time_hm(196, ds, ds, tt(":", 60, WHITE, 200), 2)[0]
    els += date_line(152, 18, WHITE, 500)
    return (Face(_id(206), "Forest", els), CATS["scene"], "層層的松樹林，白天藍天太陽、晚上深藍月亮。",
            [["大字", "時：分"], ["天空", "18–6 點是夜晚"]])


def f_orbit():
    cy, r = 300, 82
    rnd = random.Random(9)

    def bg(L):
        for _ in range(60):
            L.circle(rnd.uniform(0, W), rnd.uniform(0, H), rnd.uniform(0.4, 1.4), fill=(255, 255, 255, rnd.randrange(80, 255)))
        L.circle(CX, cy, r, outline=(60, 60, 90, 255), width=1.2)
        L.circle(CX, cy, 34, fill=(240, 150, 60, 255))
        L.circle(CX - 8, cy - 8, 12, fill=(250, 190, 110, 255))
        L.d.ellipse([(CX - 58) * 4, (cy - 12) * 4, (CX + 58) * 4, (cy + 12) * 4], outline=(230, 210, 170, 255), width=8)
        L.circle(CX, cy + 8, 26, fill=(240, 150, 60, 255))

    def moon(m):
        L = Layer(2 * r + 20, 2 * r + 20)
        c = r + 10
        x, y = polar(c, c, r, m * 6)
        L.circle(x, y, 8, fill=(200, 220, 255, 255))
        return L.done()

    els = [full(bg), smart_list(CX - r - 10, cy - r - 10, "minute", range(60), lambda m: m, moon)]
    ds = digits(68, WHITE, 300)
    els += time_hm(86, ds, ds, tt(":", 56, (240, 150, 60, 255), 300), 2)[0]
    els += date_line(44, 18, GREY)
    return (Face(_id(207), "Orbit", els), CATS["scene"], "帶光環的行星，一顆小衛星繞著它轉，一小時轉一圈。",
            [["大字", "時：分"], ["小衛星", "分鐘（12 點方向是 0 分）"]])


def f_garden():
    cols = [(255, 120, 150), (255, 200, 60), (180, 140, 255), (255, 150, 80)]

    def flowers(n):
        L = Layer(W, 200)
        for i in range(12):
            x = 14 + i * 16.7
            h = 60 + (i * 37 % 5) * 14
            L.line(x, 200, x, 200 - h, (70, 150, 80, 255), 2.2)
            y = 200 - h
            if i < n:
                c = cols[i % 4] + (255,)
                for a in range(0, 360, 60):
                    px, py = polar(x, y, 6, a)
                    L.circle(px, py, 4.6, fill=c)
                L.circle(x, y, 3.2, fill=(255, 240, 160, 255))
            else:
                L.circle(x, y, 3.5, fill=(90, 160, 90, 255))
        return L.done()

    els = [solid((14, 22, 18, 255)), smart_list(0, 300, "hour", range(24), h12, flowers)]
    ds = digits(70, (240, 240, 230, 255), 300, True)
    els += time_hm(120, ds, ds, tt(":", 60, (255, 150, 170, 255), 300, True), 2)[0]
    els += date_line(70, 18, (160, 190, 160, 255))
    return (Face(_id(208), "Garden", els), CATS["scene"], "一排 12 朵花，現在是幾點就開了幾朵（12 小時制）。",
            [["大字", "時：分"], ["開了幾朵花", "小時（1–12）"]])


# ================================================================ 數據

def f_gauge():
    cy, r = 250, 92

    def bg(L):
        for i in range(41):
            a = -120 + i * 6
            big = i % 5 == 0
            x0, y0 = polar(CX, cy, r, a)
            x1, y1 = polar(CX, cy, r - (14 if big else 7), a)
            col = (230, 60, 50, 255) if i > 32 else WHITE
            L.line(x0, y0, x1, y1, col, 3 if big else 1.5)
        for i, lab in enumerate(("0", "25", "50", "75", "100")):
            g = tt(lab, 14, GREY, 500)
            x, y = polar(CX, cy, r - 30, -120 + i * 60)
            L.paste(g, x - g.width / 2, y - g.height / 2)

    def needle(v):
        L = Layer(2 * r, 2 * r)
        c = r
        a = -120 + 240 * v / 100
        x1, y1 = polar(c, c, r - 12, a)
        L.line(c, c, x1, y1, (255, 80, 40, 255), 4)
        L.circle(c, c, 9, fill=WHITE)
        return L.done()

    els = [full(bg), smart_list(CX - r, cy - r, "step_progress", range(0, 101, 2), lambda v: v, needle)]
    els += value_row(300, icon_steps(18, GREY), "steps", 5, 24, WHITE, 600)
    ds = digits(56, WHITE, 700)
    els += time_hm(80, ds, ds, tt(":", 48, RED, 700), 2)[0]
    els += value_row(380, icon_heart(18, (255, 80, 90, 255)), "heart", 3, 22, WHITE, 500)
    els += value_row(418, icon_flame(18, ORANGE), "calories", 4, 22, WHITE, 500)
    return (Face(_id(209), "Gauge", els), CATS["data"], "跑車儀表板：指針是今天步數達成幾 %，下面是心率和卡路里。",
            [["指針", "步數目標進度（0–100%）"], ["上方", "時間"], ["♥", "心率"], ["火焰", "卡路里"]])


def f_stats():
    card = (26, 26, 28, 255)

    def bg(L):
        L.rect(12, 60, W - 12, 200, fill=card, radius=22)
        for i, y in enumerate((212, 290, 368)):
            L.rect(12, y, CX - 5, y + 70, fill=card, radius=18)
            L.rect(CX + 5, y, W - 12, y + 70, fill=card, radius=18)

    els = [full(bg)]
    ds = digits(70, WHITE, 700)
    els += time_hm(82, ds, ds, tt(":", 60, (90, 200, 255, 255), 700), 1)[0]
    els += date_line(166, 18, GREY)
    items = [(icon_steps(16, (90, 200, 255, 255)), "steps", 5), (icon_heart(16, (255, 80, 90, 255)), "heart", 3),
             (icon_flame(16, ORANGE), "calories", 4), (icon_bolt(16, (120, 230, 120, 255)), "battery", 3)]
    pos = [(12, 212), (CX + 5, 212), (12, 290), (CX + 5, 290)]
    for (icon, src, n), (x, y) in zip(items, pos):
        els.append(Static(x + 12, y + 12, icon))
        d = digits(24, WHITE, 600)
        els.append(num(x + 12, y + 34, src, d, n))
    els += weather_row(388, 24, WHITE, x=24)
    els.append(Number(CX + 5 + 12, 392, "stand", digits(24, WHITE, 600), 2))
    st = tt("站立", 14, GREY, 500)
    els.append(Static(W - 12 - 12 - st.width, 400, st))
    return (Face(_id(210), "Stats", els), CATS["data"], "一張資料卡牆：時間日期、步數、心率、卡路里、電量、天氣、站立。",
            [["藍色腳印", "步數"], ["♥", "心率"], ["火焰", "卡路里"], ["⚡", "電量"], ["天氣", "現在氣溫"],
             ["站立", "今天站立了幾小時"]])


CLASSIC_ZH = [f_words_zh]
NEW = [f_serif, f_heavy, f_thin, f_outline, f_column, f_kanji, f_split,
       f_classic, f_minimal, f_railway, f_duo, f_pie,
       f_paper, f_mint, f_calendar,
       f_sky, f_neon, f_synth, f_memphis, f_stripes, f_rings, f_bars, f_dice, f_battery,
       f_pixel, f_ocean, f_forest, f_orbit, f_garden,
       f_gauge, f_stats]
