"""BandLink watchfaces from 5.4 on (212x520, own artwork).

Three reworked keepers (Binary, Sixty -> month calendar, InfoHub) plus 40 new, more abstract faces.
Ids 917000066.. are new so a reworked face never looks "already installed".

Each builder returns (Face, category, description, legend) where legend is [[mark, meaning], ...].
Only static images, number widgets and image lists are used.
"""
from __future__ import annotations

import math
import random

from PIL import Image

import fonts
from draw import (CARD, GREY, H, LIGHT, ORANGE, RED, TRACK, W, WHITE, Layer, icon_bolt, icon_flame, icon_heart,
                  icon_steps, polar, ring, stadium_point)
from faces import (_degree, _dot, background, centered_x, date_row, label, label_c, num, num_w, progress_list,
                   ring_list, text, time_row, weather_list, weekday_list, words_list, MONTHS)
from faces2 import hbar, seg_digits
from faces3 import column_digit, icon_value, temp_row, vbar, weather_block
from xface import Face, ImageList, Static

FAINT = (70, 70, 70, 255)
OFF = (34, 34, 34, 255)
DIM_RED = (52, 12, 14, 255)
MID = (100, 100, 100, 255)

N = 66  # next id suffix


def _id(k):
    return "9170000%02d" % k if k < 100 else "917000%03d" % k


# ---------------------------------------------------------------- helpers

def small_time(y, pitch=3.5, color=LIGHT, colon=RED, x=None):
    ds = fonts.digit_set(pitch, color)
    sp = max(2, round(pitch * 0.8))
    return time_row(y, ds, ds, text(":", pitch, colon), sp, max(2, round(pitch)), x)[0]


def big_time(y, pitch, hcol=WHITE, mcol=WHITE, colon=RED):
    hd = fonts.digit_set(pitch, hcol)
    md = fonts.digit_set(pitch, mcol)
    sp = max(2, round(pitch * 0.7))
    return time_row(y, hd, md, text(":", pitch, colon), sp, max(2, round(pitch * 0.8)))[0]


def date_c(y, pitch=3.5, color=GREY):
    return date_row(y, fonts.digit_set(pitch, color), text("-", pitch, color), max(2, round(pitch * 0.8)))[0]


def frames(x, y, src, values, make):
    return ImageList(x, y, src, [(v, make(v)) for v in values])


def smart_list(x, y, src, values, state, render):
    """Image list with a key only where state(v) changes (the firmware keeps the last key <= value)."""
    items, last = [], object()
    for v in values:
        s = state(v)
        if s != last:
            items.append((v, render(s)))
            last = s
    return ImageList(x, y, src, items)


def grouped(src, vmax, n, group, box, item_state, draw):
    """Split n items into groups of `group`, one small image list per group.

    box(i) -> (x0, y0, x1, y1) screen box of item i; item_state(i, v) -> hashable state (None = not drawn);
    draw(L, i, s, ox, oy) draws item i in state s on layer L whose top-left is screen (ox, oy).
    """
    out = []
    for g0 in range(0, n, group):
        idx = list(range(g0, min(n, g0 + group)))
        bx = [box(i) for i in idx]
        x0, y0 = math.floor(min(b[0] for b in bx)), math.floor(min(b[1] for b in bx))
        x1, y1 = math.ceil(max(b[2] for b in bx)), math.ceil(max(b[3] for b in bx))
        x0, y0, x1, y1 = max(0, x0), max(0, y0), min(W, x1), min(H, y1)

        def render(states, idx=idx, x0=x0, y0=y0, x1=x1, y1=y1):
            L = Layer(x1 - x0, y1 - y0)
            for i, s in zip(idx, states):
                if s is not None:
                    draw(L, i, s, x0, y0)
            return L.done()

        out.append(smart_list(x0, y0, src, range(vmax + 1), lambda v, idx=idx: tuple(item_state(i, v) for i in idx),
                              render))
    return out


def lit_upto(i, v):
    return True if i <= v else None


def h12(h):
    return h % 12 or 12


def poly_line(L, pts, color, width):
    for a, b in zip(pts, pts[1:]):
        L.line(a[0], a[1], b[0], b[1], color, width)


def text_list(x, y, src, values, fmt, pitch, color, style="dot", center_w=None):
    """Image list where each value is drawn as text (fmt(v)); all images padded to the widest."""
    words = [fmt(v) for v in values]
    cols = max(fonts.text_cols(w) for w in words)
    imgs = [fonts.render(w, pitch, color, style, width_cols=cols) for w in words]
    el = ImageList(x, y, src, list(zip(values, imgs)))
    if center_w is not None:
        el.x = centered_x(imgs[0].width)
    return el, imgs[0].width


def footer(y, battery=True):
    """Date and weekday (and battery) as a small centred block starting at y."""
    els = date_c(y)
    els.append(weekday_list(y + 32, 2.6, GREY))
    if battery:
        els += icon_value(y + 66, icon_bolt(14, GREY), "battery", 3, 3)
    return els


def blank():
    return background(lambda L: None)


# ================================================================ reworked keepers

def f_binary():
    sm = fonts.digit_set(4.5, GREY)
    on_h, on_m = WHITE, RED
    rows_y = [0, 44, 88, 132]
    r = 14

    def column(L, x, value, bits, color):
        for i, w in enumerate((8, 4, 2, 1)):
            if 4 - i > bits:
                continue
            L.circle(x, rows_y[i] + r, r, fill=color if value & w else (36, 36, 36, 255))

    def pair(v, color):
        L = Layer(80, 160)
        column(L, 16, v // 10, 3 if color == on_m else 2, color)
        column(L, 62, v % 10, 4, color)
        return L.done()

    top = 176
    els = [blank()]
    els += date_row(78, sm, text("-", 4.5, GREY), 4)[0]
    els.append(weekday_list(122, 3, GREY))
    els.append(ImageList(16, top, "hour", [(h, pair(h, on_h)) for h in range(24)]))
    els.append(ImageList(116, top, "minute", [(m, pair(m, on_m)) for m in range(60)]))
    for i, w in enumerate(("8", "4", "2", "1")):
        els.append(Static(100, top + rows_y[i] + 9, text(w, 1.6, (90, 90, 90, 255))))
    els.append(Static(44, top + 172, text("H", 2, GREY)))
    els.append(Static(156, top + 172, text("M", 2, GREY)))
    els += big_time(top + 210, 6, LIGHT, LIGHT)
    return (Face(_id(66), "Binary", els), "經典", "二進位時鐘：亮點加起來就是時間；上方日期星期，下方數字時間。",
            [["白點兩欄", "小時的十位、個位"], ["紅點兩欄", "分鐘的十位、個位"],
             ["8 4 2 1", "每列代表的數值，亮的加起來就是那一位數"], ["上方", "月-日與星期"], ["10:08", "一般時間"]])


def f_month():
    sm = fonts.digit_set(3.5, GREY)
    pitch, cols = 27, 7
    gx = centered_x(cols * pitch)

    def row_img(r, upto):
        L = Layer(cols * pitch, pitch)
        for c in range(cols):
            d = r * cols + c + 1
            if d > 31:
                break
            col = (RED if d == upto else WHITE) if d <= upto else OFF
            L.circle(c * pitch + pitch / 2, pitch / 2, 9, fill=col)
        return L.done()

    els = [blank()]
    els += big_time(54, 6, WHITE, WHITE)
    el, w = words_list(0, 118, "month", MONTHS, range(1, 13), 3, RED)
    el.x = centered_x(w)
    els.append(el)
    gy = 160
    for r in range(5):
        lo = r * cols + 1
        hi = min(31, lo + cols - 1)
        items = [] if r == 0 else [(0, row_img(r, 0))]
        items += [(d, row_img(r, d)) for d in range(lo, hi + 1)]
        if hi < 31:
            items.append((hi + 1, row_img(r, 99)))
        els.append(ImageList(gx, gy + r * pitch, "day", items))
    els += date_row(318, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(350, 2.6, GREY))
    els += icon_value(388, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(67), "Month", els), "經典", "點陣是這個月的月曆：一天一顆，亮到今天，紅點是今天。",
            [["10:08", "時間"], ["DEC", "月份"], ["點陣", "本月 1～31 號，由左上往右、一排 7 天；亮到今天"],
             ["紅點", "今天"], ["最後幾顆", "小月份用不到的日子永遠不會亮"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_infohub():
    hh = fonts.digit_set(11, RED)
    mm = fonts.digit_set(11, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    els = [blank()]
    els += date_row(46, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(78, 2.6, GREY))
    x = centered_x(num_w(hh, 2, 11))
    els += [num(x, 106, "hour", hh, 2, True, 11), num(x, 194, "minute", mm, 2, True, 11)]
    els.append(ring_list(62, 324, "calorie_progress", 28, 6, RED, TRACK))
    els.append(Static(53, 314, icon_flame(18, RED)))
    els.append(label("KCAL", 44, 366))
    els.append(ring_list(150, 324, "battery", 28, 6, WHITE, TRACK))
    els.append(Static(141, 315, icon_bolt(18, WHITE)))
    els.append(label("BAT", 137, 366))
    els += weather_block(400, 40, 4)
    return (Face(_id(68), "InfoHub", els), "經典", "上方日期與星期，大字時間；卡路里環、電量環和天氣。",
            [["12-09", "月-日"], ["TUE", "星期"], ["紅色大字", "小時"], ["白色大字", "分鐘"],
             ["火焰紅環 KCAL", "卡路里目標進度"], ["閃電白環 BAT", "電量"], ["天氣圖示＋數字", "目前天氣與氣溫 °C"]])


# ================================================================ 幾何

def f_spiral():
    cx, cy, half = W / 2, 200, 104
    pts = []
    for i in range(60):
        t = i / 59
        pts.append(polar(cx, half, 12 + t * 84, t * 360 * 2.6))

    oy = cy - half
    rr = [2.4 + 3.0 * i / 59 for i in range(60)]

    def bg(L):
        for i, (x, y) in enumerate(pts):
            L.circle(x, y + oy, rr[i], fill=OFF)

    def draw(L, i, s, ox, oy2):
        x, y = pts[i]
        L.circle(x - ox, y + oy - oy2, rr[i], fill=RED if i % 5 == 0 else WHITE)

    els = [background(bg)]
    els += grouped("minute", 59, 60, 5, lambda i: (pts[i][0] - 7, pts[i][1] + oy - 7, pts[i][0] + 7, pts[i][1] + oy + 7),
                   lit_upto, draw)
    els += big_time(336, 6)
    els += footer(406)
    return (Face(_id(69), "Spiral", els), "幾何", "60 顆點排成螺旋，從中心往外一分鐘亮一顆。",
            [["螺旋點", "分鐘：從中心往外數，亮到第幾顆就是第幾分"], ["紅點", "每 5 分鐘"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_sunburst():
    cx, cy = W / 2, 250
    rays = []
    for i in range(60):
        x1, y1, dx, dy = stadium_point(cx, cy, i * 6, 10, 54)
        x0, y0 = polar(cx, cy, 70, i * 6)
        rays.append((x0, y0, x1, y1))

    def bg(L):
        for x0, y0, x1, y1 in rays:
            L.line(x0, y0, x1, y1, OFF, 2)

    def box(i):
        x0, y0, x1, y1 = rays[i]
        return min(x0, x1) - 3, min(y0, y1) - 3, max(x0, x1) + 3, max(y0, y1) + 3

    def draw(L, i, s, ox, oy):
        x0, y0, x1, y1 = rays[i]
        L.line(x0 - ox, y0 - oy, x1 - ox, y1 - oy, RED if i % 5 == 0 else WHITE, 2.6 if i % 5 == 0 else 2)

    hh = fonts.digit_set(7, WHITE)
    mm = fonts.digit_set(3.5, RED)
    els = [background(bg)] + grouped("minute", 59, 60, 5, box, lit_upto, draw)
    els.append(num(centered_x(num_w(hh, 2, 5)), cy - 40, "hour", hh, 2, True, 5))
    els.append(num(centered_x(num_w(mm, 2, 3)), cy + 18, "minute", mm, 2, True, 3))
    return (Face(_id(70), "Sunburst", els), "幾何", "60 道光芒從中心射向螢幕邊緣，一分鐘亮一道。",
            [["光芒", "分鐘：從 12 點方向順時針，亮到第幾道就是第幾分"], ["紅色光芒", "每 5 分鐘"],
             ["中間大字", "小時"], ["中間紅色小字", "分鐘"]])


def _petal(L, cx, cy, ang, r0, r1, wid, col):
    pts = []
    for k in range(13):
        t = k / 12
        u = r0 + (r1 - r0) * t
        v = wid * math.sin(math.pi * t) ** 0.8
        pts.append((u, v))
    pts += [(u, -v) for u, v in reversed(pts)]
    a = math.radians(ang - 90)
    ca, sa = math.cos(a), math.sin(a)
    L.polygon([(cx + u * ca - v * sa, cy + u * sa + v * ca) for u, v in pts], fill=col)


def f_bloom():
    size, c = 208, 104
    cy = 190

    def petals(h):
        n = h12(h)
        L = Layer(size, size)
        for k in range(12):
            col = (RED if k == n - 1 else WHITE) if k < n else OFF
            _petal(L, c, c, (k + 1) * 30, 40, 100, 15, col)
        return L.done()

    els = [blank(), frames(centered_x(size), cy - c, "hour", range(24), petals)]
    els.append(ImageList(centered_x(70), cy - 35, "minute", [(m, ring(70, 28, 5, m / 60, RED, TRACK)) for m in range(60)]))
    mm = fonts.digit_set(3, WHITE)
    els.append(num(centered_x(num_w(mm, 2, 2)), cy - 10, "minute", mm, 2, True, 2))
    els += big_time(324, 5, LIGHT, LIGHT)
    els += footer(384)
    return (Face(_id(71), "Bloom", els), "幾何", "12 片花瓣，開幾片就是幾點；花心的紅環是分鐘。",
            [["花瓣", "小時（12 小時制）：從 1 點方向順時針，亮幾片就是幾點"], ["紅色花瓣", "最新開的那一片"],
             ["花心紅環＋數字", "分鐘"], ["10:08", "時間"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def _square(L, cx, cy, r, ang, color, width, marker=None, mr=6):
    pts = [polar(cx, cy, r, ang + k * 90) for k in range(4)]
    poly_line(L, pts + [pts[0]], color, width)
    if marker:
        L.circle(pts[0][0], pts[0][1], mr, fill=marker)


def f_spin():
    size, c, cy = 208, 104, 200

    def outer(m):
        L = Layer(size, size)
        _square(L, c, c, 92, m * 6, GREY, 3, RED, 8)
        return L.done()

    def inner(h):
        L = Layer(size, size)
        _square(L, c, c, 50, (h % 12) * 30, WHITE, 4, WHITE, 6)
        return L.done()

    els = [blank(), frames(centered_x(size), cy - c, "minute", range(60), outer),
           frames(centered_x(size), cy - c, "hour", range(24), inner)]
    els.append(Static(round(W / 2 - 5), cy - 5, _dot(10, RED)))
    els += big_time(330, 5, LIGHT, LIGHT)
    els += footer(390)
    return (Face(_id(72), "Spin", els), "幾何", "兩個旋轉的方塊：大方塊的紅角是分針，小方塊的白角是時針。",
            [["大方塊紅角", "分鐘方向（像分針）"], ["小方塊白角", "小時方向（像時針）"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_planets():
    size, c, cy = 208, 104, 196

    def bg(L):
        L.circle(W / 2, cy, 50, outline=OFF, width=2)
        L.circle(W / 2, cy, 90, outline=OFF, width=2)
        L.circle(W / 2, cy, 13, fill=WHITE)

    def hour_p(h):
        L = Layer(size, size)
        x, y = polar(c, c, 50, (h % 12) * 30)
        L.circle(x, y, 11, fill=RED)
        return L.done()

    def min_p(m):
        L = Layer(size, size)
        x, y = polar(c, c, 90, m * 6)
        L.circle(x, y, 7, fill=LIGHT)
        return L.done()

    els = [background(bg), frames(centered_x(size), cy - c, "hour", range(24), hour_p),
           frames(centered_x(size), cy - c, "minute", range(60), min_p)]
    els += big_time(330, 5, LIGHT, LIGHT)
    els += footer(390)
    return (Face(_id(73), "Planets", els), "幾何", "兩顆行星繞著中間的星：內圈紅色是小時，外圈白色是分鐘。",
            [["內圈紅星", "小時位置（像時針，12 點在正上方）"], ["外圈白星", "分鐘位置（像分針）"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_slice():
    size, c, cy = 200, 100, 196

    def pie(m):
        L = Layer(size, size)
        L.circle(c, c, 94, fill=OFF)
        if m > 0:
            pts = [(c, c)] + [polar(c, c, 94, a * 0.5) for a in range(0, m * 12 + 1)]
            L.polygon(pts, fill=RED)
        return L.done()

    hh = fonts.digit_set(9, WHITE)
    els = [blank(), frames(centered_x(size), cy - c, "minute", range(60), pie)]
    els.append(num(centered_x(num_w(hh, 2, 6)), cy - 32, "hour", hh, 2, True, 6))
    els += small_time(320, 4)
    els += footer(374)
    return (Face(_id(74), "Slice", els), "幾何", "一塊越切越大的紅色圓餅：切滿一圈是一小時，中間大字是小時。",
            [["紅色扇形", "分鐘：從 12 點方向順時針，滿圈是 60 分"], ["中間大字", "小時"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_ripple():
    size, c, cy = 208, 104, 196

    def bg(L):
        for k in range(12):
            L.circle(W / 2, cy, 10 + k * 7.8, outline=OFF, width=1.5)

    def state(k, h):
        n = h12(h)
        return None if k >= n else ("r" if k == n - 1 else "w")

    def draw(L, k, s, ox, oy):
        L.circle(W / 2 - ox, cy - oy, 10 + k * 7.8, outline=RED if s == "r" else WHITE, width=2.4)

    def box(k):
        r = 10 + k * 7.8 + 3
        return W / 2 - r, cy - r, W / 2 + r, cy + r

    els = [background(bg)] + grouped("hour", 23, 12, 1, box, state, draw)
    els += big_time(330, 5, LIGHT, LIGHT)
    els += footer(390)
    return (Face(_id(75), "Ripple", els), "幾何", "從中心擴散的漣漪，有幾圈就是幾點，最外面那圈是紅的。",
            [["白色圈", "小時（12 小時制）：數有幾圈就是幾點"], ["紅色圈", "最外面那一圈"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_bauhaus():
    def semi(h):
        L = Layer(150, 150)
        a = h * 15
        pts = [(75, 75)] + [polar(75, 75, 68, a + k * 3) for k in range(61)]
        L.polygon(pts, fill=RED)
        return L.done()

    def bar(m):
        L = Layer(140, 190)
        y = 6 + m / 59 * 172
        L.rect(0, y, 140, y + 12, fill=WHITE, radius=6)
        return L.done()

    def disc(f):
        L = Layer(110, 110)
        L.circle(55, 55, 52, outline=TRACK, width=2)
        L.circle(55, 55, max(2, 52 * math.sqrt(f)), fill=GREY)
        return L.done()

    els = [blank(), progress_list(96, 40, "battery", disc), frames(16, 70, "hour", range(24), semi),
           frames(56, 228, "minute", range(60), bar)]
    els.append(Static(30, 236, _bar_v(6, 178, TRACK)))
    els += small_time(440, 4, WHITE)
    return (Face(_id(76), "Bauhaus", els), "幾何", "包浩斯風格的幾何構圖：紅色半圓、白色橫條、灰色圓，都在動。",
            [["紅色半圓", "小時：一天轉一圈（每小時轉 15°）"], ["白色橫條", "分鐘：從上往下滑，到底是 59 分"],
             ["灰色圓", "電量：越大越滿"], ["下方小字", "時間"]])


def _bar_v(w, h, color):
    L = Layer(w, h)
    L.rect(0, 0, w, h, fill=color, radius=w / 2)
    return L.done()


def f_mondrian():
    blocks = {"hour": (16, 40, 128, 250), "battery": (128, 40, 196, 178), "week": (128, 178, 196, 250),
              "minute": (16, 250, 104, 480), "steps": (104, 250, 196, 384), "date": (104, 384, 196, 480)}

    def bg(L):
        for x0, y0, x1, y1 in blocks.values():
            L.rect(x0, y0, x1, y1, outline=MID, width=3)

    def filler(key, color, frac_of):
        x0, y0, x1, y1 = blocks[key]
        w, h = x1 - x0 - 6, y1 - y0 - 6

        def make(v):
            L = Layer(w, h)
            f = frac_of(v)
            if f > 0:
                L.rect(0, h * (1 - f), w, h, fill=color)
            return L.done()
        return x0 + 3, y0 + 3, make

    els = [background(bg)]
    x, y, mk = filler("hour", RED, lambda h: h / 23)
    els.append(frames(x, y, "hour", range(24), mk))
    x, y, mk = filler("minute", LIGHT, lambda m: m / 59)
    els.append(frames(x, y, "minute", range(60), mk))
    x, y, mk = filler("battery", GREY, lambda f: f)
    els.append(progress_list(x, y, "battery", mk))
    x, y, mk = filler("steps", TRACK, lambda f: f)
    els.append(progress_list(x, y, "step_progress", mk))
    hh = fonts.digit_set(6, WHITE)
    mm = fonts.digit_set(5, RED)
    els.append(num(72 - num_w(hh, 2, 4) // 2, 120, "hour", hh, 2, True, 4))
    els.append(num(60 - num_w(mm, 2, 3) // 2, 346, "minute", mm, 2, True, 3))
    el, w = words_list(0, 206, "weekday", ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"], range(7), 2, WHITE)
    el.x = 162 - w // 2
    els.append(el)
    sm = fonts.digit_set(2.4, WHITE)
    els.append(num(150 - num_w(sm, 2, 2) // 2, 406, "month", sm, 2, True, 2))
    els.append(num(150 - num_w(sm, 2, 2) // 2, 436, "day", sm, 2, True, 2))
    return (Face(_id(77), "Mondrian", els), "幾何", "蒙德里安式的方格，每一格由下往上填滿代表不同的東西。",
            [["左上紅格＋白字", "小時：一天填滿一次"], ["左下白格＋紅字", "分鐘：一小時填滿一次"],
             ["右上灰格", "電量"], ["右中灰格", "步數目標進度"], ["TUE", "星期"], ["右下兩個數字", "上：月，下：日"]])


def f_audio():
    rnd = random.Random(11)
    heights = [18 + 70 * abs(math.sin(i * 0.37)) * (0.5 + 0.5 * rnd.random()) for i in range(60)]
    pitch = 3.4
    x0 = (W - 60 * pitch) / 2
    cy = 120

    top = 80

    def xi(i):
        return x0 + i * pitch + pitch / 2

    def bg(L):
        for i, hgt in enumerate(heights):
            L.line(xi(i), top + cy - hgt, xi(i), top + cy + hgt, OFF, 2.2, False)

    def draw(L, i, s, ox, oy):
        hgt = heights[i]
        L.line(xi(i) - ox, top + cy - hgt - oy, xi(i) - ox, top + cy + hgt - oy, RED if i % 5 == 0 else WHITE, 2.2,
               False)

    els = [background(bg)]
    els += grouped("minute", 59, 60, 5, lambda i: (xi(i) - 2, top + cy - heights[i] - 1, xi(i) + 2,
                                                   top + cy + heights[i] + 1), lit_upto, draw)
    els += big_time(352, 6)
    els += footer(418)
    return (Face(_id(78), "Audio", els), "幾何", "像聲音波形的 60 根柱子，從左到右一分鐘亮一根。",
            [["波形柱", "分鐘：亮到第幾根就是第幾分"], ["紅柱", "每 5 分鐘"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


# ================================================================ 自然

def f_tide():
    top_y = 140

    def frame(m):
        h = H - top_y
        L = Layer(W, h)
        level = (440 - m / 59 * 290) - top_y
        pts = [(x, level + 6 * math.sin(x / 18 + m * 0.4)) for x in range(0, W + 1, 4)]
        L.polygon(pts + [(W, h), (0, h)], fill=(26, 26, 30, 255))
        poly_line(L, pts, WHITE, 2.4)
        return L.done()

    hh = fonts.digit_set(10, WHITE)
    mm = fonts.digit_set(4, RED)
    els = [blank(), frames(0, top_y, "minute", range(60), frame)]
    els.append(num(centered_x(num_w(hh, 2, 7)), 36, "hour", hh, 2, True, 7))
    els.append(num(centered_x(num_w(mm, 2, 3)), 112, "minute", mm, 2, True, 3))
    els += date_row(468, fonts.digit_set(3, LIGHT), text("-", 3, LIGHT), 3)[0]
    return (Face(_id(79), "Tide", els), "自然", "潮水一分鐘漲一點，漲到頂就是整點；上面大字是小時。",
            [["水位", "分鐘：從底部漲到頂端是 60 分"], ["白色大字", "小時"], ["紅色小字", "分鐘"], ["最下方", "月-日"]])


def f_hourglass():
    x0, x1, yt, yn, yb = 36, 176, 64, 250, 436
    cx = W / 2

    def bg(L):
        poly_line(L, [(x0, yt), (x1, yt), (cx + 6, yn), (x1, yb), (x0, yb), (cx - 6, yn), (x0, yt)], MID, 3)
        L.line(x0 - 10, yt, x1 + 10, yt, GREY, 5)
        L.line(x0 - 10, yb, x1 + 10, yb, GREY, 5)

    def frame(m):
        L = Layer(W, yb - yt)
        f = m / 60
        hgt = yn - yt
        ht = hgt * math.sqrt(1 - f)  # top sand height measured from the neck
        if ht > 1:
            half = (x1 - x0) / 2 * ht / hgt - 4
            L.polygon([(cx - half, yn - ht - yt + 4), (cx + half, yn - ht - yt + 4), (cx, yn - yt - 2)], fill=LIGHT)
        hb = (yb - yn) * (1 - math.sqrt(1 - f)) if f > 0 else 0
        if hb > 1:
            wb = (x1 - x0) / 2 - 6
            top = yb - yt - hb
            wt = wb * (1 - hb / (yb - yn))
            L.polygon([(cx - wb, yb - yt - 4), (cx + wb, yb - yt - 4), (cx + wt, top), (cx - wt, top)], fill=LIGHT)
        if 0 < m:
            L.line(cx, yn - yt, cx, yb - yt - 4 - hb, RED, 2, False)
        return L.done()

    els = [background(bg), frames(0, yt, "minute", range(60), frame)]
    els.append(weekday_list(26, 2.4, GREY))
    els += small_time(458, 4, WHITE)
    return (Face(_id(80), "Hourglass", els), "自然", "沙漏：上面的沙一分鐘一分鐘流到下面，流完就是整點。",
            [["上面的沙", "這小時還剩多少"], ["下面的沙", "這小時過了多少"], ["紅線", "正在流的沙"],
             ["TUE", "星期"], ["下方小字", "時間"]])


def f_sunrise():
    cx, hy, R = W / 2, 290, 84
    rnd = random.Random(3)
    stars = [(rnd.uniform(24, 188), rnd.uniform(70, 260)) for _ in range(14)]

    def bg(L):
        for k in range(25):
            a = math.pi * k / 24
            L.circle(cx - R * math.cos(a), hy - R * math.sin(a), 1.4, fill=TRACK)
        L.line(14, hy, W - 14, hy, MID, 2)

    def sky(h):
        L = Layer(W, hy)
        if 6 <= h <= 18:
            a = math.pi * (h - 6) / 12
            x, y = cx - R * math.cos(a), hy - R * math.sin(a)
            L.circle(x, y, 17, fill=RED if h in (6, 7, 17, 18) else ORANGE)
        else:
            for x, y in stars:
                L.circle(x, y, 1.6, fill=GREY)
            L.circle(150, 96, 16, fill=LIGHT)
            L.circle(158, 90, 14, fill=(0, 0, 0, 255))
        return L.done()

    els = [background(bg), frames(0, 0, "hour", range(24), sky)]
    els += big_time(318, 6)
    els += date_c(384)
    els += weather_block(420, 34, 3.4)
    return (Face(_id(81), "Sunrise", els), "自然", "太陽隨著時間從左邊升起、右邊落下，晚上換成月亮和星星。",
            [["太陽位置", "小時：6 點從左邊地平線升起，12 點在最高，18 點落下（每小時移一格）"],
             ["月亮與星星", "晚上 19 點到隔天 5 點"], ["10:08", "時間"], ["12-09", "月-日"], ["天氣圖示＋數字", "目前天氣與氣溫 °C"]])


def f_stars():
    rnd = random.Random(42)
    pts = []
    while len(pts) < 60:
        p = (rnd.uniform(22, 190), rnd.uniform(16, 270))
        if all((p[0] - q[0]) ** 2 + (p[1] - q[1]) ** 2 > 18 ** 2 for q in pts):
            pts.append(p)
    path = [pts.pop(0)]
    while pts:
        last = path[-1]
        k = min(range(len(pts)), key=lambda i: (pts[i][0] - last[0]) ** 2 + (pts[i][1] - last[1]) ** 2)
        path.append(pts.pop(k))
    top = 30

    def bg(L):
        for x, y in path:
            L.circle(x, y + top, 1.5, fill=FAINT)

    def box(i):
        a = path[max(0, i - 1)]
        b = path[i]
        return min(a[0], b[0]) - 5, min(a[1], b[1]) + top - 5, max(a[0], b[0]) + 5, max(a[1], b[1]) + top + 5

    def draw(L, i, s, ox, oy):
        x, y = path[i][0] - ox, path[i][1] + top - oy
        if i > 0:
            px, py = path[i - 1][0] - ox, path[i - 1][1] + top - oy
            L.line(px, py, x, y, (90, 90, 90, 255), 1.2)
            pr = 4 if (i - 1) % 5 == 0 else 2.6
            L.circle(px, py, pr, fill=RED if (i - 1) % 5 == 0 else WHITE)
        L.circle(x, y, 4 if i % 5 == 0 else 2.6, fill=RED if i % 5 == 0 else WHITE)

    els = [background(bg)] + grouped("minute", 59, 60, 5, box, lit_upto, draw)
    els += big_time(340, 6)
    els += footer(406)
    return (Face(_id(82), "Stars", els), "自然", "一分鐘點亮一顆星，連成一個每小時重畫的星座。",
            [["亮起的星", "分鐘：亮了幾顆就是幾分（0 分亮第一顆）"], ["紅色大星", "每 5 分鐘"], ["連線", "裝飾"],
             ["10:08", "時間"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_pendulum():
    px, py, ln = W / 2, 36, 230

    def bg(L):
        for k in range(13):
            a = -20 + 40 * k / 12
            x, y = polar(px, py, ln + 26, 180 - a)
            L.circle(x, y, 2.4 if k % 3 == 0 else 1.4, fill=GREY if k % 3 == 0 else TRACK)
        L.circle(px, py, 6, fill=GREY)

    def frame(m):
        L = Layer(W, 300)
        a = -20 + 40 * m / 59
        x, y = polar(px, py, ln, 180 - a)
        L.line(px, py, x, y, LIGHT, 2.4)
        L.circle(x, y, 15, fill=RED)
        return L.done()

    els = [background(bg), frames(0, 0, "minute", range(60), frame)]
    els += big_time(330, 6)
    els += footer(396)
    return (Face(_id(83), "Pendulum", els), "自然", "鐘擺一小時從左擺到右：左邊是 0 分，最右邊是 59 分。",
            [["鐘擺位置", "分鐘：從左擺到右，每個刻度 5 分鐘"], ["10:08", "時間"], ["12-09 / TUE", "月-日與星期"],
             ["⚡", "電量 %"]])


def f_skyline():
    rnd = random.Random(5)
    base, bw, gap = 160, 7, 1
    x0 = (W - 24 * (bw + gap)) / 2
    hts = [rnd.randint(30, 140) for _ in range(24)]

    def frame(h):
        L = Layer(W, base + 4)
        for i, hgt in enumerate(hts):
            x = x0 + i * (bw + gap)
            col = RED if i == h else (LIGHT if i < h else OFF)
            L.rect(x, base - hgt, x + bw, base, fill=col)
        L.line(6, base + 1, W - 6, base + 1, MID, 2, False)
        return L.done()

    oy = 200

    def bg(L):
        for i, hgt in enumerate(hts):
            x = x0 + i * (bw + gap)
            L.rect(x, oy + base - hgt, x + bw, oy + base, fill=OFF)
        L.line(6, oy + base + 1, W - 6, oy + base + 1, MID, 2, False)

    def draw(L, i, s, ox, oy2):
        x = x0 + i * (bw + gap) - ox
        L.rect(x, oy + base - hts[i] - oy2, x + bw, oy + base - oy2, fill=RED if s == "c" else LIGHT)

    sky = grouped("hour", 23, 24, 1,
                  lambda i: (x0 + i * (bw + gap), oy + base - hts[i], x0 + i * (bw + gap) + bw, oy + base),
                  lambda i, h: "c" if i == h else ("p" if i < h else None), draw)
    els = [background(bg)]
    els += big_time(52, 6)
    els += date_c(112)
    els.append(weekday_list(142, 2.6, GREY))
    els += sky
    els += icon_value(392, icon_steps(16, GREY), "steps", 3.5, 5)
    els += weather_block(428, 34, 3.4)
    return (Face(_id(84), "Skyline", els), "自然", "24 棟大樓一棟一小時，過去的亮白、現在這棟紅色。",
            [["大樓", "小時：從左數第幾棟就是幾點（第一棟是 0 點）"], ["紅色大樓", "現在這個小時"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["腳印", "今日步數"], ["天氣圖示＋數字", "目前天氣與氣溫 °C"]])


def f_summit():
    path = [(24, 420), (64, 360), (50, 320), (104, 254), (88, 214), (138, 160), (106, 120)]
    segs = [math.dist(a, b) for a, b in zip(path, path[1:])]
    total = sum(segs)
    top = 100

    def at(f):
        d = f * total
        for (a, b), s in zip(zip(path, path[1:]), segs):
            if d <= s:
                t = d / s
                return a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t
            d -= s
        return path[-1]

    def bg(L):
        L.polygon([(0, 440), (106, 112), (W, 440)], fill=(18, 18, 18, 255))
        for k in range(41):
            x, y = at(k / 40)
            L.circle(x, y, 1.3, fill=TRACK)
        L.line(106, 120, 106, 92, GREY, 2)
        L.polygon([(106, 92), (128, 99), (106, 106)], fill=RED)

    def frame(f):
        L = Layer(W, 340)
        pts = [at(k / 40 * f) for k in range(41)]
        poly_line(L, [(x, y - top) for x, y in pts], LIGHT, 2.4)
        x, y = at(f)
        L.circle(x, y - top, 8, fill=RED)
        return L.done()

    els = [background(bg), progress_list(0, top, "step_progress", frame)]
    els += small_time(34, 4.5, WHITE)
    els += icon_value(454, icon_steps(16, GREY), "steps", 3.5, 5)
    return (Face(_id(85), "Summit", els), "自然", "爬山：走越多步，紅點沿著山路爬越高，到山頂插旗就是達到步數目標。",
            [["紅點與白色山路", "步數目標進度：到山頂旗子 = 100%"], ["上方", "時間"], ["腳印", "今日步數"]])


def f_wave():
    cy, amp = 190, 56

    def wave(h):
        n = h12(h)
        L = Layer(W, 160)
        pts = [(x, 80 - amp * math.sin(2 * math.pi * n * (x - 14) / 184)) for x in range(14, 199, 2)]
        poly_line(L, pts, WHITE, 2.4)
        return L.done()

    def cursor(m):
        L = Layer(W, 200)
        x = 14 + 184 * m / 59
        L.line(x, 0, x, 172, RED, 2, False)
        L.circle(x, 186, 6, fill=RED)
        return L.done()

    def bg(L):
        L.line(14, cy, 198, cy, TRACK, 1, False)
        for k in range(13):
            x = 14 + 184 * k / 12
            L.line(x, cy + 92, x, cy + (100 if k % 3 == 0 else 96), GREY if k % 3 == 0 else TRACK, 2, False)

    els = [background(bg), frames(0, cy - 80, "hour", range(24), wave),
           frames(0, cy - 90, "minute", range(60), cursor)]
    els += big_time(336, 6)
    els += footer(402)
    return (Face(_id(86), "Wave", els), "自然", "波浪有幾個波峰就是幾點，紅色游標從左到右是分鐘。",
            [["白色波浪", "小時（12 小時制）：數有幾個波峰"], ["紅色游標", "分鐘：左邊 0 分，右邊 59 分，刻度每 5 分"],
             ["10:08", "時間"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_seeds():
    size, c, cy = 200, 100, 186

    def bg(L):
        L.line(W / 2, cy + 14, W / 2 + 10, 330, MID, 3)
        L.circle(W / 2, cy, 12, fill=GREY)

    cx = W / 2

    def box(i):
        pts = [polar(cx, cy, r, i * 6 + d) for r in (14, 78, 90) for d in (-8, 0, 8)]
        xs, ys = [p[0] for p in pts], [p[1] for p in pts]
        return min(xs) - 3, min(ys) - 3, max(xs) + 3, max(ys) + 3

    def draw(L, i, s, ox, oy):
        a = i * 6
        x0, y0 = polar(cx - ox, cy - oy, 14, a)
        x1, y1 = polar(cx - ox, cy - oy, 78, a)
        L.line(x0, y0, x1, y1, FAINT, 1)
        col = RED if i % 5 == 0 else WHITE
        for d in (-14, 0, 14):
            x2, y2 = polar(x1, y1, 12, a + d)
            L.line(x1, y1, x2, y2, col, 1.2)

    els = [background(bg)] + grouped("minute", 59, 60, 5, box, lambda i, m: True if i >= m else None, draw)
    els += big_time(354, 6)
    els += footer(418)
    return (Face(_id(87), "Seeds", els), "自然", "蒲公英：每分鐘飛走一根種子，剩下幾根就是還有幾分鐘到整點。",
            [["種子", "還有幾分鐘到整點（從 12 點方向順時針飛走）"], ["紅色種子", "每 5 分鐘"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_ember():
    def flame(f):
        L = Layer(180, 200)
        s = 40 + 140 * f
        L.paste(icon_flame(round(s), RED), 90 - s / 2, 200 - s)
        si = s * 0.55
        L.paste(icon_flame(round(si), ORANGE), 90 - si / 2, 200 - si)
        return L.done()

    big = fonts.digit_set(6, WHITE)
    els = [blank()]
    els += small_time(40, 4.5, WHITE)
    els.append(weekday_list(86, 2.6, GREY))
    els.append(progress_list(centered_x(180), 120, "calorie_progress", flame))
    els.append(num(centered_x(num_w(big, 4, 4)), 342, "calories", big, 4, False, 4))
    els.append(label_c("KCAL", 396, GREY, 2.4))
    els += icon_value(440, icon_heart(16, RED), "heart", 3.5, 3)
    return (Face(_id(88), "Ember", els), "自然", "一團火，燒越旺代表今天消耗越多卡路里。",
            [["火焰大小", "卡路里目標進度：最大 = 達標"], ["大數字 KCAL", "今日卡路里"], ["上方", "時間與星期"], ["♥", "心率"]])


# ================================================================ 密碼

MORSE = ["-----", ".----", "..---", "...--", "....-", ".....", "-....", "--...", "---..", "----."]


def f_morse():
    def code(d, color):
        L = Layer(150, 16)
        x = 2
        for s in MORSE[d]:
            if s == ".":
                L.circle(x + 11, 8, 6, fill=color)
            else:
                L.rect(x, 2, x + 22, 14, fill=color, radius=6)
            x += 28
        return L.done()

    wd = [code(d, WHITE) for d in range(10)]
    rd = [code(d, RED) for d in range(10)]
    sw = fonts.digit_set(2.6, GREY)
    ys = [130, 180, 260, 310]
    els = [blank()]
    els += date_c(52)
    els.append(weekday_list(84, 2.6, GREY))
    for y, src, part, imgs in zip(ys, ["hour", "hour", "minute", "minute"], ["tens", "ones"] * 2, [wd, wd, rd, rd]):
        els.append(column_digit(50, y, src, imgs, part))
        els.append(column_digit(22, y - 1, src, sw, part))
    els.append(Static(22, 228, _bar_h(168, 1, TRACK)))
    els += icon_value(400, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(89), "Morse", els), "密碼", "時間用摩斯電碼寫：四列分別是小時和分鐘的每一位數。",
            [["白色兩列", "小時的十位、個位"], ["紅色兩列", "分鐘的十位、個位"], ["點與長條", "摩斯電碼數字（左邊小字是答案）"],
             ["上方", "月-日與星期"], ["⚡", "電量 %"]])


def _bar_h(w, h, color):
    L = Layer(w, max(1, h))
    L.rect(0, 0, w, max(1, h), fill=color)
    return L.done()


EAN_L = ["0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011"]


def f_barcode():
    mod, hgt = 4, 210

    def bars(bits, color, h=hgt):
        L = Layer(len(bits) * mod, h)
        for i, b in enumerate(bits):
            if b == "1":
                L.rect(i * mod, 0, (i + 1) * mod, h, fill=color)
        return L.done()

    digits = [bars(EAN_L[d], WHITE) for d in range(10)]
    guard = bars("101", RED, hgt + 14)
    mid = bars("01010", RED, hgt + 14)
    dw = 7 * mod
    total = 3 * mod + 2 * dw + 5 * mod + 2 * dw + 3 * mod
    x = centered_x(total)
    y = 110
    els = [blank()]
    els.append(weekday_list(54, 2.6, GREY))
    els.append(Static(x, y, guard))
    x += 3 * mod
    els.append(column_digit(x, y, "hour", digits, "tens"))
    els.append(column_digit(x + dw, y, "hour", digits, "ones"))
    x += 2 * dw
    els.append(Static(x, y, mid))
    x += 5 * mod
    els.append(column_digit(x, y, "minute", digits, "tens"))
    els.append(column_digit(x + dw, y, "minute", digits, "ones"))
    x += 2 * dw
    els.append(Static(x, y, guard))
    els += small_time(y + hgt + 26, 4, WHITE)
    els += date_c(410)
    els += icon_value(446, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(90), "Barcode", els), "密碼", "時間印成條碼，四組條紋各是一位數，下面印著看得懂的數字。",
            [["白色條紋", "小時、分鐘的四位數（每組 7 格條碼）"], ["紅色長條", "條碼頭尾和中間的分隔"],
             ["條碼下的數字", "時間"], ["TUE / 12-09", "星期與月-日"], ["⚡", "電量 %"]])


PIPS = {0: [], 1: [4], 2: [0, 8], 3: [0, 4, 8], 4: [0, 2, 6, 8], 5: [0, 2, 4, 6, 8], 6: [0, 2, 3, 5, 6, 8],
        7: [0, 2, 3, 4, 5, 6, 8], 8: [0, 1, 2, 3, 5, 6, 7, 8], 9: list(range(9))}


def f_domino():
    hw = 84

    def half(d, color):
        L = Layer(hw, hw)
        for p in PIPS[d]:
            r, c = divmod(p, 3)
            L.circle(18 + c * 24, 18 + r * 24, 8, fill=color)
        return L.done()

    def tile(L, x, y):
        L.rect(x, y, x + hw + 4, y + 2 * hw + 8, outline=GREY, width=2.5, radius=12)
        L.line(x + 14, y + hw + 4, x + hw - 10, y + hw + 4, GREY, 2)

    xs, y = (14, 110), 110
    els = [background(lambda L: [tile(L, x, y) for x in xs])]
    wd = [half(d, WHITE) for d in range(10)]
    rd = [half(d, RED) for d in range(10)]
    els.append(column_digit(xs[0] + 2, y + 2, "hour", wd, "tens"))
    els.append(column_digit(xs[0] + 2, y + hw + 6, "hour", wd, "ones"))
    els.append(column_digit(xs[1] + 2, y + 2, "minute", rd, "tens"))
    els.append(column_digit(xs[1] + 2, y + hw + 6, "minute", rd, "ones"))
    els += small_time(52, 4, WHITE)
    els += footer(316 + 40)
    return (Face(_id(91), "Domino", els), "密碼", "兩張骨牌：左邊白點是小時、右邊紅點是分鐘，上半十位、下半個位。",
            [["左骨牌白點", "小時：上半十位、下半個位（數點數）"], ["右骨牌紅點", "分鐘：上半十位、下半個位"],
             ["上方小字", "時間"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_abacus():
    rod_xs = [34, 76, 136, 178]
    top, beam, bot = 70, 160, 390

    def bead(L, x, y, color):
        L.rect(x - 18, y - 10, x + 18, y + 10, fill=color, radius=10)

    def rod(d, color):
        L = Layer(40, bot - top)
        cx = 20
        up = d >= 5
        bead(L, cx, (beam - top - 12) if up else 12, color if up else OFF)
        n = d % 5
        for k in range(4):
            if k < n:
                y = beam - top + 14 + k * 22
                bead(L, cx, y, color)
            else:
                y = bot - top - 12 - (3 - k) * 22
                bead(L, cx, y, OFF)
        return L.done()

    def bg(L):
        L.rect(8, top - 10, W - 8, bot + 10, outline=MID, width=3, radius=10)
        L.line(8, beam, W - 8, beam, MID, 4, False)
        for x in rod_xs:
            L.line(x, top - 8, x, bot + 8, TRACK, 2, False)

    wd = [rod(d, WHITE) for d in range(10)]
    rd = [rod(d, RED) for d in range(10)]
    els = [background(bg)]
    for x, src, part, imgs in zip(rod_xs, ["hour", "hour", "minute", "minute"], ["tens", "ones"] * 2,
                                  [wd, wd, rd, rd]):
        els.append(column_digit(x - 20, top, src, imgs, part))
    els.append(weekday_list(28, 2.4, GREY))
    els += small_time(420, 4.5, WHITE)
    els += date_c(470, 3)
    return (Face(_id(92), "Abacus", els), "密碼", "算盤：四根桿子是時間的四位數，靠近橫樑的珠子才算數。",
            [["白色兩根", "小時的十位、個位"], ["紅色兩根", "分鐘的十位、個位"], ["上面一顆", "靠近橫樑 = 5"],
             ["下面四顆", "靠近橫樑的每顆 = 1"], ["TUE", "星期"], ["下方", "時間與月-日"]])


def f_tally():
    def marks(h):
        L = Layer(184, 210)
        for g in range(5):
            n = min(5, h - g * 5)
            if n <= 0:
                break
            gx, gy = 10 + (g % 2) * 94, 10 + (g // 2) * 72
            for k in range(min(4, n)):
                L.line(gx + k * 16, gy, gx + k * 16, gy + 54, WHITE, 5)
            if n == 5:
                L.line(gx - 8, gy + 44, gx + 58, gy + 10, RED, 5)
        return L.done()

    mm = fonts.digit_set(9, RED)
    els = [blank()]
    els.append(weekday_list(40, 2.6, GREY))
    els += date_c(68)
    els.append(frames(centered_x(184), 110, "hour", range(24), marks))
    els.append(num(centered_x(num_w(mm, 2, 6)), 338, "minute", mm, 2, True, 6))
    els.append(label_c("MIN", 410, GREY, 2.4))
    els += icon_value(450, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(93), "Tally", els), "密碼", "用劃記算小時（正字記號的西方版），紅色大字是分鐘。",
            [["白線", "小時：每條 1 小時"], ["紅色斜線", "劃掉一組 = 5 小時"], ["沒有線", "0 點"], ["紅色大字 MIN", "分鐘"],
             ["上方", "星期與月-日"], ["⚡", "電量 %"]])


BRAILLE = {1: [1], 2: [1, 2], 3: [1, 4], 4: [1, 4, 5], 5: [1, 5], 6: [1, 2, 4], 7: [1, 2, 4, 5], 8: [1, 2, 5],
           9: [2, 4], 0: [2, 4, 5]}
NUMSIGN = [3, 4, 5, 6]


def _braille(dots, color, sp=24, r=8):
    L = Layer(sp * 2, sp * 3)
    for k in range(1, 7):
        c, rr = (0 if k <= 3 else 1), (k - 1) % 3
        on = k in dots
        L.circle(sp / 2 + c * sp, sp / 2 + rr * sp, r if on else 3, fill=color if on else TRACK)
    return L.done()


def f_braille():
    cw = 48
    gap = 16
    total = 3 * cw + 2 * gap
    x0 = centered_x(total)
    wd = [_braille(BRAILLE[d], WHITE) for d in range(10)]
    rd = [_braille(BRAILLE[d], RED) for d in range(10)]
    ns = _braille(NUMSIGN, GREY)
    els = [blank()]
    els.append(weekday_list(48, 2.6, GREY))
    els += date_c(78)
    for row, (y, src, imgs) in enumerate([(140, "hour", wd), (250, "minute", rd)]):
        els.append(Static(x0, y, ns))
        els.append(column_digit(x0 + cw + gap, y, src, imgs, "tens"))
        els.append(column_digit(x0 + 2 * (cw + gap), y, src, imgs, "ones"))
    els += big_time(366, 4.5, LIGHT, LIGHT)
    els += icon_value(430, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(94), "Braille", els), "密碼", "時間用點字寫：上排小時、下排分鐘，前面的灰色格是數字記號。",
            [["白色點字", "小時（兩位數）"], ["紅色點字", "分鐘（兩位數）"], ["灰色格", "點字的數字記號"],
             ["10:08", "時間"], ["上方", "星期與月-日"], ["⚡", "電量 %"]])


def _roman(n):
    if n == 0:
        return "N"
    out = ""
    for v, s in ((50, "L"), (40, "XL"), (10, "X"), (9, "IX"), (5, "V"), (4, "IV"), (1, "I")):
        while n >= v:
            out += s
            n -= v
    return out


def f_roman():
    els = [blank()]
    els.append(weekday_list(56, 2.6, GREY))
    hel, _ = text_list(0, 130, "hour", range(24), _roman, 6, WHITE, center_w=True)
    mel, _ = text_list(0, 214, "minute", range(60), _roman, 3.8, RED, center_w=True)
    els += [hel, mel]
    els.append(Static(centered_x(120), 196, _bar_h(120, 2, TRACK)))
    els += small_time(300, 4, GREY, GREY)
    els += date_c(350)
    els += icon_value(390, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(95), "Roman", els), "密碼", "羅馬數字時鐘：白色是小時（24 小時制）、紅色是分鐘。",
            [["白色羅馬數字", "小時（N = 0 點）"], ["紅色羅馬數字", "分鐘（N = 0 分）"], ["灰色小字", "時間"],
             ["TUE / 12-09", "星期與月-日"], ["⚡", "電量 %"]])


def f_hex():
    els = [blank()]
    els.append(Static(30, 136, text("0X", 3, MID)))
    els.append(Static(30, 236, text("0X", 3, MID)))
    hel, w = text_list(0, 118, "hour", range(24), lambda v: "%02X" % v, 8, WHITE)
    hel.x = 76
    mel, _ = text_list(76, 218, "minute", range(60), lambda v: "%02X" % v, 8, RED)
    els += [hel, mel]
    els += small_time(330, 4, GREY, GREY)
    els += date_c(380)
    els.append(weekday_list(412, 2.6, GREY))
    return (Face(_id(96), "Hex", els), "密碼", "十六進位時鐘：0A 是 10 點、08 是 8 分，3B 是 59。",
            [["白色 0X..", "小時（十六進位）"], ["紅色 0X..", "分鐘（十六進位，A=10 … F=15）"], ["灰色小字", "時間"],
             ["12-09 / TUE", "月-日與星期"]])


def f_punch():
    cols_x = [36, 70, 116, 150]
    top, pitch = 84, 33

    def bg(L):
        L.polygon([(20, 70), (176, 70), (196, 90), (196, 420), (20, 420)], fill=(22, 22, 22, 255))
        for x in cols_x:
            for d in range(10):
                L.paste(text(str(d), 2, FAINT), x + 8, top + d * pitch + 9)

    def hole(d, color):
        L = Layer(28, 10 * pitch)
        L.rect(3, d * pitch + 3, 25, d * pitch + pitch - 3, fill=color, radius=4)
        return L.done()

    wd = [hole(d, WHITE) for d in range(10)]
    rd = [hole(d, RED) for d in range(10)]
    els = [background(bg)]
    for x, src, part, imgs in zip(cols_x, ["hour", "hour", "minute", "minute"], ["tens", "ones"] * 2,
                                  [wd, wd, rd, rd]):
        els.append(column_digit(x, top, src, imgs, part))
    els += small_time(30, 4, WHITE)
    els += date_c(440, 3)
    els.append(weekday_list(470, 2.2, GREY))
    return (Face(_id(97), "Punch", els), "密碼", "打孔卡：四欄是時間的四位數，孔打在哪一列就是那個數字。",
            [["白孔兩欄", "小時的十位、個位"], ["紅孔兩欄", "分鐘的十位、個位"], ["灰色小數字", "每列代表的數字 0～9"],
             ["上方", "時間"], ["下方", "月-日與星期"]])


def f_daygrid():
    cell, gap, cols = 40, 6, 4
    gw = cols * cell + (cols - 1) * gap
    x0 = centered_x(gw)

    def grid(h):
        L = Layer(gw, 6 * cell + 5 * gap)
        for i in range(24):
            r, c = divmod(i, cols)
            x, y = c * (cell + gap), r * (cell + gap)
            if i < h:
                L.rect(x, y, x + cell, y + cell, fill=GREY, radius=8)
            elif i == h:
                L.rect(x, y, x + cell, y + cell, fill=RED, radius=8)
            else:
                L.rect(x, y, x + cell, y + cell, outline=TRACK, width=2, radius=8)
        return L.done()

    def seg(m):
        L = Layer(gw, 10)
        n = m // 5 + 1
        w = (gw - 11 * 4) / 12
        for k in range(12):
            L.rect(k * (w + 4), 0, k * (w + 4) + w, 10, fill=(WHITE if k < n else TRACK), radius=3)
        return L.done()

    gy = 50

    def cell_box(i):
        r, c = divmod(i, cols)
        x, y = x0 + c * (cell + gap), gy + r * (cell + gap)
        return x, y, x + cell, y + cell

    def bg(L):
        for i in range(24):
            x, y, x1, y1 = cell_box(i)
            L.rect(x, y, x1, y1, outline=TRACK, width=2, radius=8)

    def draw(L, i, s, ox, oy):
        x, y, x1, y1 = cell_box(i)
        L.rect(x - ox, y - oy, x1 - ox, y1 - oy, fill=RED if s == "c" else GREY, radius=8)

    els = [background(bg)] + grouped("hour", 23, 24, 1, cell_box,
                                     lambda i, h: "c" if i == h else ("p" if i < h else None), draw)
    els += [
           ImageList(x0, 338, "minute", [(m, seg(m)) for m in range(0, 60, 5)])]
    els += big_time(370, 5, LIGHT, LIGHT)
    els += date_c(428, 3)
    els.append(weekday_list(458, 2.4, GREY))
    return (Face(_id(98), "DayGrid", els), "密碼", "一天 24 格：灰色是過去的小時、紅色是現在；下面一條是 5 分鐘一格。",
            [["方格", "小時：一排 4 格，第一格是 0 點"], ["紅格", "現在這個小時"], ["下方 12 小格", "分鐘，每格 5 分鐘"],
             ["10:08", "時間"], ["12-09 / TUE", "月-日與星期"]])


# ================================================================ 字體

def f_giant():
    big = fonts.digit_set(30, RED, "block")
    x = centered_x(big[0].width)
    els = [blank()]
    els.append(column_digit(x, 34, "hour", big, "tens"))
    els.append(column_digit(x, 194, "hour", big, "ones"))
    mm = fonts.digit_set(7, WHITE)
    els.append(num(centered_x(num_w(mm, 2, 5)), 368, "minute", mm, 2, True, 5))
    els.append(weekday_list(440, 2.6, GREY))
    els += date_c(470, 3)
    return (Face(_id(99), "Giant", els), "字體", "超大方塊小時疊成兩層，分鐘小小地放在下面。",
            [["紅色巨字", "小時（上十位、下個位）"], ["白字", "分鐘"], ["下方", "星期與月-日"]])


def f_overlap():
    hh = fonts.digit_set(13, (110, 110, 110, 255))
    mm = fonts.digit_set(13, RED)
    els = [blank()]
    els.append(num(14, 90, "hour", hh, 2, True, 6))
    els.append(num(62, 150, "minute", mm, 2, True, 6))
    els += date_c(320)
    els.append(weekday_list(352, 2.6, GREY))
    els += icon_value(392, icon_steps(14, GREY), "steps", 3, 5)
    els += icon_value(426, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(100), "Overlap", els), "字體", "灰色小時和紅色分鐘疊在一起，錯開半個字。",
            [["灰色大字（左上）", "小時"], ["紅色大字（右下）", "分鐘"], ["12-09 / TUE", "月-日與星期"], ["腳印", "今日步數"],
             ["⚡", "電量 %"]])


def f_ghost():
    hd = seg_digits(80, 140, 12, WHITE, (24, 24, 24, 255))
    md = seg_digits(80, 140, 12, RED, DIM_RED)
    x = centered_x(num_w(hd, 2, 14))
    els = [blank()]
    els.append(num(x, 50, "hour", hd, 2, True, 14))
    els.append(num(x, 212, "minute", md, 2, True, 14))
    els += footer(380)
    return (Face(_id(101), "Ghost", els), "字體", "大型七段數字，沒亮的筆畫淡淡地留著像殘影。",
            [["白色", "小時"], ["紅色", "分鐘"], ["淡淡的筆畫", "沒亮的部分（裝飾）"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_cascade():
    wd = fonts.digit_set(9, WHITE)
    rd = fonts.digit_set(9, RED)
    pos = [(14, 50), (58, 122), (104, 214), (150, 286)]

    def bg(L):
        L.line(30, 40, 196, 370, OFF, 2)

    els = [background(bg)]
    for (x, y), src, part, imgs in zip(pos, ["hour", "hour", "minute", "minute"], ["tens", "ones"] * 2,
                                       [wd, wd, rd, rd]):
        els.append(column_digit(x, y, src, imgs, part))
    els.append(weekday_list(400, 2.6, GREY, x=24))
    els += date_row(432, fonts.digit_set(3.5, GREY), text("-", 3.5, GREY), 3, x=24)[0]
    els += icon_value(466, icon_bolt(14, GREY), "battery", 3, 3, x=24)
    return (Face(_id(102), "Cascade", els), "字體", "四個數字像樓梯一樣往右下走。",
            [["白色兩個", "小時"], ["紅色兩個", "分鐘"], ["左下", "星期、月-日、電量"]])


def f_sideways():
    def rot(imgs):
        return [im.rotate(-90, expand=True) for im in imgs]

    wd = rot(fonts.digit_set(13, WHITE))
    rd = rot(fonts.digit_set(13, RED))
    w, h = wd[0].size
    x = centered_x(w)
    colon = text(":", 13, RED).rotate(-90, expand=True)
    ys = [30, 30 + h + 8]
    cy = ys[1] + h + 8
    ys += [cy + colon.height + 8, cy + colon.height + 16 + h]
    els = [blank()]
    for y, src, part, imgs in zip(ys, ["hour", "hour", "minute", "minute"], ["tens", "ones"] * 2, [wd, wd, rd, rd]):
        els.append(column_digit(x, y, src, imgs, part))
    els.append(Static(centered_x(colon.width), cy, colon))
    sm = fonts.digit_set(3, GREY)
    els += date_row(ys[3] + h + 20, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(ys[3] + h + 48, 2.4, GREY))
    return (Face(_id(103), "Sideways", els), "字體", "把頭往右歪著看：時間轉了 90° 直直排滿整個螢幕。",
            [["白色", "小時（頭往右歪著讀）"], ["紅色", "分鐘"], ["下方", "月-日與星期"]])


def f_mix():
    a = fonts.digit_set(14, WHITE)                   # dot
    b = fonts.digit_set(14, RED, "square")           # square pixels
    c = fonts.digit_set(20, LIGHT, "block")          # blocky
    d = seg_digits(70, 98, 10, WHITE, (26, 26, 26, 255))
    cells = [(14, 70), (112, 70), (14, 210), (112, 210)]
    els = [blank()]
    for (x, y), src, part, imgs in zip(cells, ["hour", "hour", "minute", "minute"], ["tens", "ones"] * 2, [a, b, c, d]):
        els.append(column_digit(x + (86 - imgs[0].width) // 2, y + (110 - imgs[0].height) // 2, src, imgs, part))
    els.append(Static(centered_x(8), 196, _dot(8, RED)))
    els += footer(360)
    return (Face(_id(104), "Mix", els), "字體", "四個數字四種字體：點陣、像素、方塊、七段。",
            [["上排", "小時（十位、個位）"], ["下排", "分鐘（十位、個位）"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_focus():
    mm = fonts.digit_set(18, RED)
    hh = fonts.digit_set(5, WHITE)
    els = [blank()]
    els.append(num(centered_x(num_w(hh, 2, 4)), 70, "hour", hh, 2, True, 4))
    els.append(label_c("HOUR", 116, GREY, 2))
    els.append(num(centered_x(num_w(mm, 2, 8)), 160, "minute", mm, 2, True, 8))
    els.append(progress_list(centered_x(170), 310, "step_progress", hbar(170, 6, WHITE)))
    els += footer(346)
    return (Face(_id(105), "Focus", els), "字體", "分鐘才是主角：超大紅色分鐘，小時縮在上面。",
            [["白色小字 HOUR", "小時"], ["紅色巨字", "分鐘"], ["白條", "步數目標進度"], ["12-09 / TUE", "月-日與星期"],
             ["⚡", "電量 %"]])


def f_fraction():
    hh = fonts.digit_set(8, WHITE)
    mm = fonts.digit_set(8, RED)
    els = [blank()]
    els.append(num(centered_x(num_w(hh, 2, 5)), 64, "hour", hh, 2, True, 5))
    els.append(Static(centered_x(110), 130, _bar_h(110, 3, LIGHT)))
    els.append(Static(centered_x(text("24", 4, GREY).width), 144, text("24", 4, GREY)))
    els.append(num(centered_x(num_w(mm, 2, 5)), 214, "minute", mm, 2, True, 5))
    els.append(Static(centered_x(110), 280, _bar_h(110, 3, LIGHT)))
    els.append(Static(centered_x(text("60", 4, GREY).width), 294, text("60", 4, GREY)))
    els += footer(366)
    return (Face(_id(106), "Fraction", els), "字體", "時間寫成分數：一天的幾分之幾、一小時的幾分之幾。",
            [["白色 /24", "小時"], ["紅色 /60", "分鐘"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_percent():
    def bar(h):
        L = Layer(184, 14)
        w = (184 - 23 * 2) / 24
        for k in range(24):
            L.rect(k * (w + 2), 0, k * (w + 2) + w, 14, fill=RED if k == h else (WHITE if k < h else TRACK), radius=2)
        return L.done()

    els = [blank()]
    els += big_time(60, 5, LIGHT, LIGHT)
    pel, _ = text_list(0, 170, "hour", range(24), lambda h: "%d%%" % round(h * 100 / 24), 8, WHITE, center_w=True)
    els.append(pel)
    els.append(label_c("OF TODAY", 242, GREY, 2.4))
    els.append(frames(centered_x(184), 280, "hour", range(24), bar))
    els += footer(340)
    return (Face(_id(107), "Percent", els), "字體", "今天已經過了百分之幾（每小時更新），下面一排 24 格是小時。",
            [["大數字 %", "今天過了多少（以整點計）"], ["24 小格", "小時：白色過去、紅色現在"], ["上方", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_left():
    els = [blank()]
    els += small_time(44, 4, GREY, GREY)
    hel, _ = text_list(0, 120, "hour", range(24), lambda h: str(23 - h), 9, WHITE, center_w=True)
    els.append(hel)
    els.append(label_c("HOURS", 192, GREY, 2.4))
    mel, _ = text_list(0, 234, "minute", range(60), lambda m: str(60 - m), 9, RED, center_w=True)
    els.append(mel)
    els.append(label_c("MINUTES LEFT", 306, GREY, 2.4))
    els += footer(360)
    return (Face(_id(108), "Left", els), "字體", "倒數：今天還剩幾小時幾分鐘。",
            [["白色大字 HOURS", "還剩幾個整小時（不含這一小時）"], ["紅色大字 MINUTES LEFT", "這一小時還剩幾分鐘"],
             ["上方小字", "現在時間"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


ALL = [f_binary, f_month, f_infohub,
       f_spiral, f_sunburst, f_bloom, f_spin, f_planets, f_slice, f_ripple, f_bauhaus, f_mondrian, f_audio,
       f_tide, f_hourglass, f_sunrise, f_stars, f_pendulum, f_skyline, f_summit, f_wave, f_seeds, f_ember,
       f_morse, f_barcode, f_domino, f_abacus, f_tally, f_braille, f_roman, f_hex, f_punch, f_daygrid,
       f_giant, f_overlap, f_ghost, f_cascade, f_sideways, f_mix, f_focus, f_fraction, f_percent, f_left]
