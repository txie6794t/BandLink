"""BandLink watchfaces from 6.0 on (212x520 capsule screen, own artwork).

The seven faces the user wears (Binary, Month, InfoHub, Planets, Sunrise, Punch, Words), enlarged to fill
the capsule screen, plus InfoHub2 (half-ring arcs along both rounded ends) and two abstract faces
(Strata: the day as 24 bands; Sky: the weather as a full-screen texture). Ids 917000152.. are new.

The screen's ends are half-ellipses 106 x 118 (draw.CAP); draw.screen_half_width(y) gives the usable width.
Each builder returns (Face, category, description, legend).
"""
from __future__ import annotations

import datetime
import math
import random

import fonts
from draw import (GREY, H, LIGHT, ORANGE, RED, TRACK, W, WEATHER_STEPS, WHITE, Layer, icon_bolt, icon_flame,
                  icon_steps, polar, screen_half_width)
from faces import (background, centered_x, date_row, num, num_w, text, weekday_list, words_list, MONTHS,
                   WEEKDAYS)
from faces3 import _arrow, column_digit, hilo, icon_value, temp_row, weather_block
from faces4 import FAINT, MID, OFF, _id, big_time, blank, h12, smart_list, text_list
from faces5 import HOUR_WORDS, MIN_PHRASES, MW, WORD_ROWS, _disc_num, solid
from xface import Face, ImageList, Static

BLACK = (0, 0, 0, 255)
AMBER = (245, 180, 40, 255)
CATS = {"classic": "經典", "new": "新款"}
HL = ["▲ / ▼ 小字", "今天最高 / 最低溫"]


def date_line(y, pitch, color=GREY, wd_color=None):
    """Month-day and weekday on one centred line."""
    ds = fonts.digit_set(pitch, color)
    gap = max(2, round(pitch * 0.8))
    dash = text("-", pitch, color)
    _, dw = date_row(0, ds, dash, gap)
    wl, ww = words_list(0, y, "weekday", WEEKDAYS, range(7), pitch, wd_color or color)
    sep = round(pitch * 3)
    x0 = centered_x(dw + sep + ww)
    wl.x = x0 + dw + sep
    return date_row(y, ds, dash, gap, x=x0)[0] + [wl]


# ================================================================ the seven keepers

def f_binary():
    on_h, on_m, off = WHITE, RED, (36, 36, 36, 255)
    r, py, xs = 22, 56, (27, 78)
    top = 124

    def column(L, x, value, bits, color):
        for i, w in enumerate((8, 4, 2, 1)):
            if 4 - i > bits:
                continue
            L.circle(x, i * py + r, r, fill=color if value & w else off)

    def pair(v, color, tens_bits):
        L = Layer(106, 3 * py + 2 * r)
        column(L, xs[0], v // 10, tens_bits, color)
        column(L, xs[1], v % 10, 4, color)
        return L.done()

    els = [blank()]
    els += date_line(68, 3.6)
    els.append(ImageList(0, top, "hour", [(h, pair(h, on_h, 2)) for h in range(24)]))
    els.append(ImageList(107, top, "minute", [(m, pair(m, on_m, 3)) for m in range(60)]))
    for i, w in enumerate(("8", "4", "2", "1")):
        t = text(w, 1.6, (90, 90, 90, 255))
        els.append(Static(round(106.5 - t.width / 2), top + i * py + r - t.height // 2, t))
    els.append(Static(48, top + 3 * py + 2 * r + 8, text("H", 2.2, GREY)))
    els.append(Static(155, top + 3 * py + 2 * r + 8, text("M", 2.2, GREY)))
    els += big_time(top + 3 * py + 2 * r + 38, 8, LIGHT, LIGHT)
    els += icon_value(464, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(162), "Binary", els), CATS["classic"], "二進位時鐘：亮點加起來就是時間；上方日期星期，下方數字時間。",
            [["白點兩欄", "小時的十位、個位"], ["紅點兩欄", "分鐘的十位、個位"],
             ["8 4 2 1", "每列代表的數值，亮的加起來就是那一位數"], ["上方", "月-日與星期"], ["10:08", "一般時間"],
             ["⚡", "電量 %"]])


def f_month():
    """Monday-first month calendar (see faces5.f_month for how the three layers combine).

    Rows are shorter than columns are wide (rh < cell); layers get P px of padding top and bottom so
    today's disc (taller than a row) is not cut.
    """
    cell, rh, rows, x0, gy, P = 29, 25, 6, 4, 230, 2
    gw, gh = 7 * cell, rows * rh
    start = datetime.date.today()
    y0, m0 = start.year, start.month
    letters = ["M", "T", "W", "T", "F", "S", "S"]

    def year_of(m):
        return y0 if m >= m0 else y0 + 1

    def center(r, j):
        return j * cell + cell / 2, P + r * rh + rh / 2

    def box(L, r, j):
        L.rect(j * cell, P + r * rh, (j + 1) * cell, P + (r + 1) * rh, fill=BLACK)

    def bg(L):
        for j, ch in enumerate(letters):
            t = text(ch, 2.6, RED if j >= 5 else GREY)
            L.paste(t, x0 + j * cell + (cell - t.width) / 2, gy - 24)

    def dayl(d):
        L = Layer(gw, gh + 2 * P)
        for j in range(7):
            o = (j - (d - 1)) % 7
            rt = (d - 1 + o) // 7
            for r in range(rows):
                if r != rt:
                    L.circle(*center(r, j), 4, fill=GREY)
        img = L.done()
        disc = _disc_num(d, 14, RED, WHITE)
        for j in range(7):
            o = (j - (d - 1)) % 7
            rt = (d - 1 + o) // 7
            if rt < rows:
                cx, cy = center(rt, j)
                img.alpha_composite(disc, (round(cx - disc.width / 2), round(cy - disc.height / 2)))
        return img

    def weekl(wd):
        col = (wd + 6) % 7  # firmware 0 = Sunday; Monday is our first column
        L = Layer(gw, gh + 2 * P)
        for j in range(7):
            if j == col:
                continue
            for r in range(rows):
                box(L, r, j)
                L.circle(*center(r, j), 4, fill=GREY)
        return L.done()

    def monthl(m):
        y = year_of(m)
        o = datetime.date(y, m, 1).weekday()
        n = (datetime.date(y + (m == 12), m % 12 + 1, 1) - datetime.date(y, m, 1)).days
        L = Layer(gw, gh + 2 * P)
        for k in range(rows * 7):
            date = k - o + 1
            if date < 1 or date > n:
                r, j = divmod(k, 7)
                box(L, r, j)
        return L.done()

    warn = text("UPDATE FACE", 1.8, RED)
    ww, wh = warn.width, warn.height
    cover = solid(ww, wh, BLACK)
    empty = Layer(ww, wh).done()

    els = [background(bg)]
    els += big_time(86, 8.2, WHITE, WHITE)
    el, w = words_list(0, 160, "month", MONTHS, range(1, 13), 3.4, RED)
    el.x = centered_x(w)
    els.append(el)
    els.append(ImageList(x0, gy - P, "day", [(d, dayl(d)) for d in range(1, 32)]))
    els.append(ImageList(x0, gy - P, "weekday", [(k, weekl(k)) for k in range(7)]))
    els.append(ImageList(x0, gy - P, "month", [(m, monthl(m)) for m in range(1, 13)]))
    els += weather_block(gy + gh + 22, 40, 4)
    els += icon_value(gy + gh + 84, icon_bolt(14, GREY), "battery", 3.2, 3)
    wx, wy = centered_x(ww), gy + gh + 4  # under the grid's 6th row (only shown once the face is out of date)
    els.append(ImageList(wx, wy, "month", [(m, warn if m >= m0 else empty) for m in range(1, 13)]))
    els.append(ImageList(wx, wy, "year", [(0, cover), (y0 + 1, empty), (y0 + 2, warn)]))
    face = Face(_id(175), "Month", els)
    face.sample = dict(faces_sample(), weekday=datetime.date(2026, 12, 9).isoweekday() % 7, year=2026)
    last = datetime.date(y0 + 1 if m0 != 1 else y0, (m0 - 2) % 12 + 1, 1)
    return (face, CATS["classic"],
            "週一開頭的月曆：一天一個點，今天是紅圈裡寫幾號；下面是天氣和電量。",
            [["10:08", "時間"], ["DEC", "月份"], ["M T W T F S S", "週一到週日（週末紅字）"], ["點", "這個月的每一天"],
             ["紅圈＋數字", "今天，數字是幾號"], ["空白格", "不屬於這個月"], ["天氣圖示＋數字", "目前天氣與氣溫 °C"], HL,
             ["⚡", "電量 %"], ["UPDATE FACE", "月曆排法內建到 %d 年 %d 月，之後要裝新版錶盤" % (last.year, last.month)]])


def faces_sample():
    import faces
    return faces.SAMPLE


def f_infohub():
    hh = fonts.digit_set(13, RED)
    mm = fonts.digit_set(13, WHITE)
    v = fonts.digit_set(3, LIGHT)
    els = [blank()]
    els += date_line(56, 3.8)
    x = centered_x(num_w(hh, 2, 13))
    els += [num(x, 100, "hour", hh, 2, True, 13), num(x, 202, "minute", mm, 2, True, 13)]
    cy = 346
    els.append(ring_list_at(58, cy, "calorie_progress", 31, 9, RED))
    els.append(Static(58 - 9, cy - 9, icon_flame(18, RED)))
    cel = num(58 - num_w(v, 3, 2) // 2, cy + 45, "calories", v, 4, False, 2)
    els.append(cel)
    els.append(ring_list_at(154, cy, "battery", 31, 9, WHITE))
    els.append(Static(154 - 9, cy - 9, icon_bolt(18, WHITE)))
    bel, bw = text_list(0, cy + 45, "battery", range(101), lambda b: "%d%%" % b, 3, LIGHT)
    bel.x = 154 - bw // 2
    els.append(bel)
    els += weather_block(432, 36, 3.6)
    return (Face(_id(164), "InfoHub", els), CATS["classic"], "上方日期與星期，大字時間；卡路里環、電量環下面直接寫數字，和天氣。",
            [["12-09 TUE", "月-日與星期"], ["紅色大字", "小時"], ["白色大字", "分鐘"],
             ["火焰紅環＋數字", "卡路里目標進度與今日卡路里"], ["閃電白環＋數字", "電量 %"],
             ["天氣圖示＋數字", "目前天氣與氣溫 °C"], HL])


def ring_list_at(cx, cy, src, r, width, color):
    from faces import ring_list
    return ring_list(cx, cy, src, r, width, color, TRACK)


def f_planets():
    size, c, cy = 212, 106, 178

    def bg(L):
        L.circle(W / 2, cy, 58, outline=OFF, width=2)
        L.circle(W / 2, cy, 96, outline=OFF, width=2)
        L.circle(W / 2, cy, 16, fill=WHITE)

    def hour_p(h):
        L = Layer(size, size)
        x, y = polar(c, c, 58, (h % 12) * 30)
        L.circle(x, y, 13, fill=RED)
        return L.done()

    def min_p(m):
        L = Layer(size, size)
        x, y = polar(c, c, 96, m * 6)
        L.circle(x, y, 9, fill=LIGHT)
        return L.done()

    els = [background(bg), ImageList(0, cy - c, "hour", [(h, hour_p(h)) for h in range(24)]),
           ImageList(0, cy - c, "minute", [(m, min_p(m)) for m in range(60)])]
    els += big_time(304, 8, LIGHT, LIGHT)
    els += date_line(374, 3.8)
    els += icon_value(428, icon_bolt(16, GREY), "battery", 3.4, 3)
    return (Face(_id(165), "Planets", els), CATS["classic"], "兩顆行星繞著中間的星：內圈紅色是小時，外圈白色是分鐘。",
            [["內圈紅星", "小時位置（像時針，12 點在正上方）"], ["外圈白星", "分鐘位置（像分針）"], ["10:08", "時間"],
             ["12-09 TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_sunrise():
    """Sun by day, moon by night, sharing one half-circle track (left horizon to right horizon).

    Hours 6-17 move the sun from the left horizon (6) over the top to the right horizon (17); hours
    18-5 do the same for the moon. At the two ends the body sits on the horizon and its lower half is
    cut off by the layer edge, so it looks like it is rising or setting. Fixed 6/18 split: no
    sunrise/sunset data needed.
    """
    cx, hy, R = W / 2, 178, 88
    sun_r, moon_r = 15, 14
    lh = hy  # the body layer ends at the horizon: anything below it is hidden
    track = (110, 110, 110, 255)

    def deg(h):  # 12 hours per half circle, first and last hour exactly on the horizon
        return -90 + 180 * ((h - 6) % 12) / 11

    track_dots = [-90 + i * 6 for i in range(31)]
    # Nine hand-placed stars, clear of the track and of each other.
    stars = [(106, 30, 2.2), (40, 64, 1.6), (172, 58, 1.4), (20, 100, 1.3), (190, 96, 1.8),
             (70, 130, 1.3), (128, 122, 2.0), (150, 150, 1.2), (88, 156, 1.5)]

    def bg(L):
        for a in track_dots:
            L.circle(*polar(cx, hy, R, a), 2.2, fill=track)
        L.line(0, hy, W, hy, MID, 2, False)

    def night(_):
        L = Layer(W, lh)
        for x, y, sz in stars:
            L.circle(x, y, sz, fill=(170, 170, 180, 255))
        return L.done()

    def body(h):
        L = Layer(W, lh)
        x, y = polar(cx, hy, R, deg(h))
        if 6 <= h < 18:
            L.circle(x, y, sun_r, fill=RED if h in (6, 17) else ORANGE)
        else:
            L.circle(x, y, moon_r, fill=(235, 235, 225, 255))
            L.circle(x + 9, y + 2, moon_r - 1, fill=(0, 0, 0, 0))  # thick crescent: half still shows at the horizon
        return L.done()

    els = [background(bg), smart_list(0, 0, "hour", range(24), lambda h: h >= 19 or h <= 4,
                                      lambda st: night(st) if st else Layer(W, lh).done()),
           ImageList(0, 0, "hour", [(h, body(h)) for h in range(24)])]
    els += big_time(214, 8.2)
    els += date_line(310, 3.6)
    els += weather_block(380, 40, 4)
    face = Face(_id(176), "Sunrise", els)
    return (face, CATS["classic"],
            "半圓天空：太陽和月亮走同一條軌道。白天 6–18 點太陽從左走到右，晚上 18–6 點換月亮；剛升起和快落下時只露出上半個，晚上有幾顆星星。",
            [["太陽", "白天 6 點（左）→ 中午（正上方）→ 17 點（右），每小時走一格"],
             ["月亮", "晚上 18 點（左）→ 半夜（正上方）→ 5 點（右）"],
             ["地平線上的半個", "6 點日出、17 點日落、18 點月出、5 點月落"],
             ["星星", "晚上 19 點到隔天 4 點"], ["10:08 / 12-09 TUE", "時間、月-日與星期"],
             ["天氣圖示＋數字", "目前天氣與氣溫 °C"], HL])


def f_punch():
    cols_x = [10, 56, 118, 164]
    top, pitch, cw = 72, 37, 38

    def bg(L):
        for x in cols_x:
            for d in range(10):
                t = text(str(d), 2.6, FAINT)
                L.paste(t, x + (cw - t.width) / 2, top + d * pitch + (pitch - t.height) / 2)

    def hole(d, color):
        L = Layer(cw, 10 * pitch)
        L.rect(1, d * pitch + 2, cw - 1, d * pitch + pitch - 2, fill=color, radius=6)
        img = L.done()
        t = text(str(d), 3.6, BLACK)
        img.alpha_composite(t, ((cw - t.width) // 2, d * pitch + (pitch - t.height) // 2))
        return img

    white_holes = [hole(d, WHITE) for d in range(10)]
    red_holes = [hole(d, RED) for d in range(10)]
    els = [background(bg)]
    for x, src, part, imgs in zip(cols_x, ["hour", "hour", "minute", "minute"], ["tens", "ones"] * 2,
                                  [white_holes, white_holes, red_holes, red_holes]):
        els.append(column_digit(x, top, src, imgs, part))
    els += date_line(462, 3)
    return (Face(_id(167), "Punch", els), CATS["classic"], "打孔卡：四欄是時間的四位數，孔裡挖空的數字就是答案。",
            [["白孔兩欄", "小時的十位、個位"], ["紅孔兩欄", "分鐘的十位、個位"], ["孔裡的黑字", "那一位的數字"],
             ["灰色小數字", "每列代表的數字 0～9"], ["下方", "月-日與星期"]])


# Word clock grid: every lit phrase reads left to right on one line (the minutes with FIVE have their own
# FIVE), hours on top, minutes below in rising order. Filler letters are dim decoration.
NUMBER_WORDS = ["", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN", "ELEVEN",
                "TWELVE", "THIRTEEN", "FOURTEEN", "FIFTEEN", "SIXTEEN", "SEVENTEEN", "EIGHTEEN", "NINETEEN"]
_ALL_WORDS = NUMBER_WORDS[1:] + ["TWENTY", "THIRTY", "FORTY", "FIFTY", "OCLOCK"]
# Filler letters are pieces cut from the number words themselves (THIR, EEN, IFT...), never random letters,
# so the dim part of the grid looks like the same vocabulary rather than gibberish.
_FRAG_SOURCE = "".join(_ALL_WORDS)


def _fill(template, keep, rnd):
    """Replace each run of '_' with a slice of the number words. keep: [(col, len)] of the real words; no
    other whole number word may appear in the row (so nothing extra reads as a time)."""
    for _ in range(500):
        out, c = [], 0
        while c < len(template):
            if template[c] != "_":
                out.append(template[c])
                c += 1
                continue
            k = c
            while k < len(template) and template[k] == "_":
                k += 1
            n = k - c
            st = rnd.randrange(0, len(_FRAG_SOURCE) - n)
            out.append(_FRAG_SOURCE[st:st + n])
            c = k
        row = "".join(out)
        ok = True
        for w in _ALL_WORDS:
            at = row.find(w)
            while at >= 0:
                if not any(c0 <= at and at + len(w) <= c0 + ln for c0, ln in keep):
                    ok = False
                at = row.find(w, at + 1)
        if ok:
            return row
    raise ValueError("cannot fill " + template)


_GRID_TEMPLATE = [("IT_IS__TEN", [(7, 3)]),   # IT IS + hour TEN
                  ("ONETWOSIX_", [(0, 3), (3, 3), (6, 3)]),
                  ("THREESEVEN", [(0, 5), (5, 5)]),
                  ("FOURTWELVE", [(0, 4), (4, 6)]),
                  ("FIVEELEVEN", [(0, 4), (4, 6)]),
                  ("EIGHTNINE_", [(0, 5), (5, 4)]),
                  ("OCLOCK____", [(0, 6)]),
                  ("OHTENFORTY", [(2, 3), (5, 5)]),
                  ("TWENTY____", [(0, 6)]),
                  ("THIRTY____", [(0, 6)]),
                  ("FIFTY_____", [(0, 5)])]
_grid_rnd = random.Random(1108)
WORDS_GRID = [_fill(t, keep, _grid_rnd) for t, keep in _GRID_TEMPLATE]
WORDS_HOURS = {1: (1, 0, 3), 2: (1, 3, 3), 6: (1, 6, 3), 3: (2, 0, 5), 7: (2, 5, 5), 4: (3, 0, 4),
               12: (3, 4, 6), 5: (4, 0, 4), 11: (4, 4, 6), 8: (5, 0, 5), 9: (5, 5, 4), 10: (0, 7, 3)}
WORDS_TENS = {"OCLOCK": (6, 0, 6), "OH": (7, 0, 2), "TEN": (7, 2, 3), "FORTY": (7, 5, 5),
              "TWENTY": (8, 0, 6), "THIRTY": (9, 0, 6), "FIFTY": (10, 0, 5)}
# Three slot rows under the grid: each shows one number word among filler pieces. The minute's own word is
# lit in one of them (a different row from minute to minute); the other two hold dim wrong numbers.
# Heart-rate thresholds in the Words face; BandLink swaps them for the wearer's (HeartZones.java).
HR_AEROBIC_PLACEHOLDER, HR_ANAEROBIC_PLACEHOLDER = 60001, 60002


def words_minute(m):
    """(tens word or None, word for a slot row or None): 0 OCLOCK, 7 OH SEVEN, 13 THIRTEEN, 42 FORTY TWO."""
    if m == 0:
        return "OCLOCK", None
    if m < 10:
        return "OH", NUMBER_WORDS[m]
    if m < 20:
        return ("TEN", None) if m == 10 else (None, NUMBER_WORDS[m])
    tens = {2: "TWENTY", 3: "THIRTY", 4: "FORTY", 5: "FIFTY"}[m // 10]
    return tens, (NUMBER_WORDS[m % 10] or None)


def words_slots(m):
    """The three slot rows for minute m: [(word, column, lit)], fixed for that minute."""
    rnd = random.Random(7001 + m * 131)
    _, word = words_minute(m)
    pool = [w for w in NUMBER_WORDS[1:] if w != word]
    rnd.shuffle(pool)
    words = pool[:3]
    lit = -1
    if word is not None:
        lit = rnd.randrange(3)
        words[lit] = word
    out = []
    for k, w in enumerate(words):
        col = rnd.randrange(0, 10 - len(w) + 1)
        row = _fill("_" * col + w + "_" * (10 - col - len(w)), [(col, len(w))], rnd)
        out.append((row, col, len(w), k == lit))
    return out


def f_words():
    cw, rh, gx, gy = 20, 25, 6, 90
    grid_rows, slot_rows = len(WORDS_GRID), 3
    hour_rows = 6
    dim = (46, 46, 46, 255)
    cache = {}

    def glyph(ch, color):
        k = (ch, color)
        if k not in cache:
            cache[k] = fonts.render(ch, 2.8, color, "block", font=fonts.DOT)
        return cache[k]

    def put(L, r, c, ch, color, oy=0):
        g = glyph(ch, color)
        L.paste(g, gx + c * cw + (cw - g.width) / 2, gy + r * rh - oy)

    def bg(L):
        for r, row in enumerate(WORDS_GRID):
            for c, ch in enumerate(row):
                put(L, r, c, ch, WHITE if (r == 0 and c in (0, 1, 3, 4)) else dim)

    hy0, hy1 = round(gy - 2), round(gy + hour_rows * rh)
    ty0, ty1 = round(gy + hour_rows * rh - 2), round(gy + grid_rows * rh)
    sy0, sy1 = round(gy + grid_rows * rh - 2), round(gy + (grid_rows + slot_rows) * rh)

    def hours(n):
        L = Layer(W, hy1 - hy0)
        r, c0, ln = WORDS_HOURS[n]
        for c in range(c0, c0 + ln):
            put(L, r, c, WORDS_GRID[r][c], WHITE, hy0)
        return L.done()

    def tens(word):
        L = Layer(W, ty1 - ty0)
        if word is not None:
            r, c0, ln = WORDS_TENS[word]
            for c in range(c0, c0 + ln):
                put(L, r, c, WORDS_GRID[r][c], RED, ty0)
        return L.done()

    def slots(m):
        L = Layer(W, sy1 - sy0)
        for k, (row, col, ln, lit) in enumerate(words_slots(m)):
            for c, ch in enumerate(row):
                on = lit and col <= c < col + ln
                put(L, grid_rows + k, c, ch, RED if on else dim, sy0)
        return L.done()

    els = [background(bg)]
    els.append(smart_list(0, hy0, "hour", range(24), h12, hours))
    els.append(smart_list(0, ty0, "minute", range(60), lambda m: words_minute(m)[0], tens))
    els.append(smart_list(0, sy0, "minute", range(60), lambda m: m, slots))
    els += date_line(42, 3.2)

    # Heart-rate zone lights under the grid: rest, aerobic, anaerobic, lit up to the current zone.
    # The two thresholds are placeholders the app replaces with the wearer's own (HeartZones) before
    # installing; left unpatched they are never reached, so only "rest" lights.
    dot_r, dot_gap = 6, 34
    dw = 2 * dot_r + 2 * dot_gap

    def zone(n):
        L = Layer(dw, 2 * dot_r)
        for k in range(3):
            L.circle(dot_r + k * dot_gap, dot_r, dot_r, fill=RED if k < n else (60, 60, 60, 255))
        return L.done()

    dy = sy1 + 16
    els.append(ImageList(centered_x(dw), dy, "heart",
                         [(0, zone(0)), (1, zone(1)), (HR_AEROBIC_PLACEHOLDER, zone(2)),
                          (HR_ANAEROBIC_PLACEHOLDER, zone(3))]))
    return (Face(_id(178), "Words", els), CATS["classic"],
            "文字鐘：亮起來的英文字由上到下讀就是時間，精確到分鐘，例如 IT IS TWO FORTY EIGHT。",
            [["IT IS ＋白字", "小時（12 小時制）"],
             ["紅字", "分鐘：十位一個字、個位在下面另一排（OCLOCK = 整點，OH FIVE = 05 分，THIRTEEN = 13 分）"],
             ["最下面三排", "其中一排亮的是分鐘的個位（或 11–19），每分鐘換位置；另外兩排暗的是干擾用的數字"],
             ["下面三個點", "心率區間：休息／有氧／無氧，到哪一區就亮到哪一顆（閾值照「個人資料」的生日算）"],
             ["上方", "月-日與星期"]])


# ================================================================ new

def _ell_arc(L, cx, cy, a, b, t0, t1, top, color, width):
    """Stroke part of a half-ellipse: top runs left -> over the top -> right, bottom left -> under -> right."""
    if t1 <= t0:
        return
    n = max(2, int((t1 - t0) * 120))
    pts = []
    for i in range(n + 1):
        t = t0 + (t1 - t0) * i / n
        th = math.radians(180 + 180 * t) if top else math.radians(180 - 180 * t)
        pts.append((cx + a * math.cos(th), cy + b * math.sin(th)))
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
        L.line(x0, y0, x1, y1, color, width)


def f_infohub2():
    """InfoHub with its two rings opened up into half-ellipse arcs hugging the screen's rounded ends.

    Battery on top (arc only: the band's notification dot sits up there), calories at the bottom.
    """
    a, b, wid = 96, 106, 10
    hh = fonts.digit_set(13, RED)
    mm = fonts.digit_set(13, WHITE)
    v = fonts.digit_set(3.2, LIGHT)

    def arc_img(frac, top, color):
        L = Layer(W, 124)
        cy = 118 if top else 6
        _ell_arc(L, W / 2, cy, a, b, 0, 1, top, TRACK, wid)
        _ell_arc(L, W / 2, cy, a, b, 0, frac, top, color, wid)
        return L.done()

    steps = [i * 5 for i in range(21)]
    els = [blank()]
    els.append(ImageList(0, 0, "battery", [(p, arc_img(p / 100, True, WHITE)) for p in steps]))
    els.append(ImageList(0, H - 124, "calorie_progress", [(p, arc_img(p / 100, False, RED)) for p in steps]))
    x = centered_x(num_w(hh, 2, 13))
    els += [num(x, 84, "hour", hh, 2, True, 13), num(x, 186, "minute", mm, 2, True, 13)]
    els += date_line(296, 3.6)
    els += weather_block(338, 42, 4.2)
    flame = icon_flame(18, RED)
    w = flame.width + 6 + num_w(v, 4, 2)
    x0 = centered_x(w)
    ky = 430
    els += [Static(x0, ky + (round(7 * 3.2) - flame.height) // 2, flame),
            num(x0 + flame.width + 6, ky, "calories", v, 4, False, 2)]
    return (Face(_id(169), "InfoHub2", els), CATS["classic"],
            "InfoHub 第二版：兩個環拉開變成沿著螢幕上下圓邊的半圓弧；上方只畫電量弧，留給手環的通知小紅點。",
            [["上方白弧", "電量（滿弧 = 100%）"], ["下方紅弧＋火焰數字", "卡路里目標進度與今日卡路里"],
             ["紅色大字", "小時"], ["白色大字", "分鐘"], ["12-09 TUE", "月-日與星期"],
             ["天氣圖示＋數字", "目前天氣與氣溫 °C"], HL])


def _band_digits(col_px, row_px, r, color):
    """Dot-matrix digits (DOT font) whose rows line up with Strata's bands: one dot row per band."""
    out = []
    for ch in fonts.DIGITS:
        L = Layer(5 * col_px, round(6 * row_px + 2 * r + 2))
        for ri, row in enumerate(fonts.DOT[ch]):
            for c, cell in enumerate(row):
                if cell == "#":
                    L.circle(c * col_px + col_px / 2, ri * row_px + r + 1, r, fill=BLACK)
                    L.circle(c * col_px + col_px / 2, ri * row_px + r + 1, r - 2.6, fill=color)
        out.append(L.done())
    return out


def f_strata():
    """The day as 24 bands, top to bottom: passed hours red, this hour fills white by the minute.

    The time is a white dot-matrix with a black rim: every dot row sits on one band.
    """
    y0, pitch, bh = 22, 20, 17
    total = 23 * pitch + bh
    past, future, cur = RED, (58, 58, 58, 255), (84, 84, 84, 255)

    def extent(i):
        ya, yb = y0 + i * pitch, y0 + i * pitch + bh
        hw = min(screen_half_width(ya), screen_half_width(yb)) - 6
        return W / 2 - hw, W / 2 + hw

    def minute_img(m):
        L = Layer(W, total)
        for i in range(24):
            xa, xb = extent(i)
            y = i * pitch
            L.rect(xa, y, xb, y + bh, fill=cur, radius=bh / 2)
            if m > 0:
                L.rect(xa, y, max(xa + bh, xa + (xb - xa) * m / 60), y + bh, fill=WHITE, radius=bh / 2)
        return L.done()

    def hour_img(h):
        L = Layer(W, total)
        for i in range(24):
            if i == h:
                continue
            xa, xb = extent(i)
            y = i * pitch
            L.rect(xa, y, xb, y + bh, fill=past if i < h else future, radius=bh / 2)
        return L.done()

    cp, r = 17, 9.2
    big = _band_digits(cp, pitch, r, WHITE)
    dw = big[0].width
    x = centered_x(2 * dw + cp)

    def band_y(i):  # top of a digit image whose first dot row sits on band i
        return round(y0 + i * pitch + bh / 2 - r - 1)

    els = [blank(), smart_list(0, y0, "minute", range(60), lambda m: m // 2 * 2, minute_img),
           ImageList(0, y0, "hour", [(h, hour_img(h)) for h in range(24)]),
           num(x, band_y(4), "hour", big, 2, True, cp), num(x, band_y(13), "minute", big, 2, True, cp)]
    return (Face(_id(170), "Strata", els), CATS["new"],
            "一天是 24 條橫帶，由上往下一小時一條：過去的變紅，這一小時的白條跟著分鐘變長；點陣大字是時間。",
            [["每一條", "一個小時，最上面是 0 點、最下面是 23 點"], ["紅條", "已經過去的小時"],
             ["白色長條", "這一小時過了幾分鐘（滿 = 60 分，每 2 分鐘長一格）"], ["暗條", "還沒到的小時"],
             ["點陣大字", "上面小時、下面分鐘"]])


def f_hourglass():
    """A dot-matrix hourglass for the current hour: the top empties and the bottom fills, a grain per minute or so.

    Weather sits below it, the time across the neck.
    """
    cx = W / 2
    top0, top1 = 62, 198      # upper bulb rows (wide at the top, narrow at the neck)
    bot0, bot1 = 270, 412     # lower bulb rows (narrow at the neck, wide at the bottom)
    pitch, dr = 11, 3.6
    neck = 6

    def bulb(y0, y1, wide_at_top):
        pts = []
        rows = int((y1 - y0) / pitch) + 1
        for ri in range(rows):
            y = y0 + ri * pitch
            t = (y - y0) / (y1 - y0)
            frac = 1 - t if wide_at_top else t
            hw = min(neck + (88 - neck) * frac, screen_half_width(y) - 12)
            n = int(hw * 2 // pitch) + 1
            for ci in range(n):
                x = cx + (ci - (n - 1) / 2) * pitch
                pts.append((x, y))
        return pts

    upper = bulb(top0, top1, True)
    lower = bulb(bot0, bot1, False)
    # Sand leaves the upper bulb from the top row down, and piles up in the lower bulb from the bottom,
    # centre first, so it forms a heap.
    upper_order = sorted(upper, key=lambda p: (p[1], abs(p[0] - cx)))
    lower_order = sorted(lower, key=lambda p: (-p[1] + abs(p[0] - cx) * 0.9))
    n = min(len(upper), len(lower))
    sand, empty = (225, 160, 60, 255), (40, 40, 40, 255)

    def frame(m):
        L = Layer(W, bot1 - top0 + 10)
        gone = round(n * m / 60)
        for p in upper_order[:gone]:
            L.circle(p[0], p[1] - top0 + 5, dr, fill=empty)
        for p in upper_order[gone:]:
            L.circle(p[0], p[1] - top0 + 5, dr, fill=sand)
        for p in lower_order[:gone]:
            L.circle(p[0], p[1] - top0 + 5, dr, fill=sand)
        for p in lower_order[gone:]:
            L.circle(p[0], p[1] - top0 + 5, dr, fill=empty)
        if 0 < m < 59:  # the falling stream through the neck
            for y in range(top1 + 8, bot0 - 4, 7):
                if not 206 <= y <= 262:
                    L.circle(cx, y - top0 + 5, 1.6, fill=sand)
        return L.done()

    els = [blank(), smart_list(0, top0 - 5, "minute", range(60), lambda m: m // 2 * 2, frame)]
    els += date_line(30, 3, GREY)
    els.append(Static(0, 205, solid(W, 58, BLACK)))
    els += big_time(208, 7.5)
    els += weather_block(432, 38, 3.8)
    return (Face(_id(171), "Hourglass", els), CATS["new"],
            "點陣沙漏：每個小時上半部的沙漏完、下半部堆滿；中間是時間，下方是天氣。",
            [["上半部的沙", "這個小時還剩多少（滿 = 整點，空 = 快到下一小時）"], ["下半部的沙", "這個小時過了多少（每 2 分鐘落一點）"],
             ["中間細線", "正在落下的沙"], ["10:08", "時間"], ["上方", "月-日與星期"],
             ["天氣圖示＋數字", "目前天氣與氣溫 °C"], HL])


import faces7  # noqa: E402

ALL = ([f_binary, f_month, f_infohub, f_planets, f_sunrise, f_punch, f_words, f_infohub2]
       + faces7.CLASSIC_ZH + faces7.NEW)
