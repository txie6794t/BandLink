"""BandLink watchfaces from 5.5 on (212x520, own artwork).

Six keepers the user actually wears (Binary, Planets, Sunrise unchanged; Month, InfoHub, Punch reworked
with new ids) plus 34 new faces, one of them a word clock. Ids 917000109.. are new.

Each builder returns (Face, category, description, legend).
"""
from __future__ import annotations

import datetime
import math
import random

from PIL import Image, ImageFilter

import fonts
from draw import (CARD, GREY, H, LIGHT, ORANGE, RED, TRACK, W, WHITE, Layer, icon_bolt, icon_flame, icon_heart,
                  icon_steps, polar, ring, weather_icon)
from faces import (_degree, _dot, background, centered_x, date_row, label, label_c, num, num_w, progress_list,
                   ring_list, text, weather_list, weekday_list, words_list, MONTHS, WEEKDAYS)
from faces2 import hbar, seg_digits
from faces3 import column_digit, hilo, icon_value, temp_row, weather_block
from faces4 import (FAINT, MID, OFF, _bar_h, _bar_v, _id, big_time, blank, date_c, footer, frames, grouped, h12,
                    lit_upto, poly_line, small_time, smart_list, text_list)
import faces
import faces4
from xface import Face, ImageList, Number, Static

BLACK = (0, 0, 0, 255)
GREEN = (60, 200, 100, 255)
AMBER = (245, 180, 40, 255)
BROWN = (120, 66, 30, 255)
NIXIE = (255, 130, 40, 255)
CATS = {"classic": "經典", "words": "文字", "scene": "場景", "meter": "儀表", "digit": "數字"}


def solid(w, h, color, radius=0):
    L = Layer(w, h)
    L.rect(0, 0, w, h, fill=color, radius=radius)
    return L.done()


def centered_text(s, y, pitch, color, style="dot"):
    img = text(s, pitch, color, style)
    return Static(centered_x(img.width), y, img)


def pad(img, p):
    out = Image.new("RGBA", (img.width + 2 * p, img.height + 2 * p), (0, 0, 0, 0))
    out.alpha_composite(img, (p, p))
    return out


# ================================================================ keepers

def _classic(fn):
    def build():
        face, _, desc, legend = fn()
        return face, CATS["classic"], desc, legend
    return build


f_binary = _classic(faces4.f_binary)
f_planets = _classic(faces4.f_planets)
def f_sunrise():
    face, _, desc, legend = faces4.f_sunrise()
    face.id = _id(149)
    return face, CATS["classic"], desc, legend + [["▲ / ▼ 小字", "今天最高 / 最低溫"]]


def _disc_num(d, r, color, num_color):
    """A disc with the day number drawn inside it."""
    L = Layer(2 * r, 2 * r)
    L.circle(r, r, r, fill=color)
    img = L.done()
    t = fonts.render(str(d), 2.4 if d >= 10 else 2.6, num_color, "block", gap=1)
    img.alpha_composite(t, ((img.width - t.width) // 2, (img.height - t.height) // 2))
    return img


TOP_TIME, TOP_GRID = 80, 188


def f_month():
    """Monday-first month calendar: blanks before the 1st, a dot per day, today in red with its number.

    The firmware gives each layer one value (day, weekday, month or year), so the grid is three layers:
    day (today's disc for every possible column), weekday (covers the other columns) and month (blanks
    the cells outside that month). Month layouts are fixed for the 12 months starting at build time;
    after that an UPDATE note shows (year layer over a month layer).
    """
    cell, rows, x0, gy = 28, 6, 8, TOP_GRID
    gw, gh = 7 * cell, rows * cell
    start = datetime.date.today()
    y0, m0 = start.year, start.month
    letters = ["M", "T", "W", "T", "F", "S", "S"]

    def year_of(m):
        return y0 if m >= m0 else y0 + 1

    def center(r, j):
        return j * cell + cell / 2, r * cell + cell / 2

    def bg(L):
        for j, ch in enumerate(letters):
            t = text(ch, 2.2, RED if j >= 5 else GREY)
            L.paste(t, x0 + j * cell + (cell - t.width) / 2, gy - 22)

    def dayl(d):
        L = Layer(gw, gh)
        img = None
        for j in range(7):
            o = (j - (d - 1)) % 7
            rt = (d - 1 + o) // 7
            for r in range(rows):
                if r != rt:
                    L.circle(*center(r, j), 3.6, fill=GREY)
        img = L.done()
        disc = _disc_num(d, 13, RED, WHITE)
        for j in range(7):
            o = (j - (d - 1)) % 7
            rt = (d - 1 + o) // 7
            if rt < rows:
                img.alpha_composite(disc, (j * cell + 1, rt * cell + 1))
        return img

    def weekl(wd):
        col = (wd + 6) % 7  # firmware 0 = Sunday; Monday is our first column
        L = Layer(gw, gh)
        for j in range(7):
            if j == col:
                continue
            for r in range(rows):
                L.rect(j * cell, r * cell, (j + 1) * cell, (r + 1) * cell, fill=BLACK)
                L.circle(*center(r, j), 3.6, fill=GREY)
        return L.done()

    def monthl(m):
        y = year_of(m)
        o = datetime.date(y, m, 1).weekday()
        n = (datetime.date(y + (m == 12), m % 12 + 1, 1) - datetime.date(y, m, 1)).days
        L = Layer(gw, gh)
        for k in range(rows * 7):
            date = k - o + 1
            if date < 1 or date > n:
                r, j = divmod(k, 7)
                L.rect(j * cell, r * cell, (j + 1) * cell, (r + 1) * cell, fill=BLACK)
        return L.done()

    warn = text("UPDATE FACE", 1.8, RED)
    ww, wh = warn.width, warn.height
    cover = solid(ww, wh, BLACK)
    empty = Layer(ww, wh).done()

    els = [background(bg)]
    els += big_time(TOP_TIME, 6, WHITE, WHITE)
    el, w = words_list(0, TOP_TIME + 56, "month", MONTHS, range(1, 13), 2.6, RED)
    el.x = centered_x(w)
    els.append(el)
    els.append(ImageList(x0, gy, "day", [(d, dayl(d)) for d in range(1, 32)]))
    els.append(ImageList(x0, gy, "weekday", [(k, weekl(k)) for k in range(7)]))
    els.append(ImageList(x0, gy, "month", [(m, monthl(m)) for m in range(1, 13)]))
    wx, wy = centered_x(ww), gy + gh + 114
    els.append(ImageList(wx, wy, "month", [(m, warn if m >= m0 else empty) for m in range(1, 13)]))
    els.append(ImageList(wx, wy, "year", [(0, cover), (y0 + 1, empty), (y0 + 2, warn)]))
    els += weather_block(gy + gh + 18, 36, 3.6)
    els += icon_value(gy + gh + 74, icon_bolt(14, GREY), "battery", 3, 3)
    face = Face(_id(147), "Month", els)
    face.sample = dict(faces.SAMPLE, weekday=datetime.date(2026, 12, 9).isoweekday() % 7, year=2026)
    last = datetime.date(y0 + 1 if m0 != 1 else y0, (m0 - 2) % 12 + 1, 1)
    return (face, CATS["classic"],
            "週一開頭的月曆：一天一個點，今天是紅圈裡寫幾號。",
            [["10:08", "時間"], ["DEC", "月份"], ["M T W T F S S", "週一到週日（週末紅字）"], ["點", "這個月的每一天"],
             ["紅圈＋數字", "今天，數字是幾號"], ["空白格", "不屬於這個月"],
             ["UPDATE FACE", "月曆排法內建到 %d 年 %d 月，之後要裝新版錶盤" % (last.year, last.month)],
             ["天氣圖示＋數字", "目前天氣與氣溫 °C"], ["▲ / ▼ 小字", "今天最高 / 最低溫"], ["⚡", "電量 %"]])


def f_infohub():
    hh = fonts.digit_set(11, RED)
    mm = fonts.digit_set(11, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    v = fonts.digit_set(2.6, LIGHT)
    els = [blank()]
    els += date_row(46, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(78, 2.6, GREY))
    x = centered_x(num_w(hh, 2, 11))
    els += [num(x, 106, "hour", hh, 2, True, 11), num(x, 194, "minute", mm, 2, True, 11)]
    els.append(ring_list(62, 324, "calorie_progress", 28, 6, RED, TRACK))
    els.append(Static(53, 314, icon_flame(18, RED)))
    els.append(num(62 - num_w(v, 3, 2) // 2, 364, "calories", v, 4, False, 2))
    els.append(ring_list(150, 324, "battery", 28, 6, WHITE, TRACK))
    els.append(Static(141, 315, icon_bolt(18, WHITE)))
    bel, bw = text_list(0, 364, "battery", range(101), lambda b: "%d%%" % b, 2.6, LIGHT)
    bel.x = 150 - bw // 2
    els.append(bel)
    els += weather_block(400, 40, 4)
    return (Face(_id(148), "InfoHub", els), CATS["classic"], "上方日期與星期，大字時間；卡路里環、電量環下面直接寫數字，和天氣。",
            [["12-09", "月-日"], ["TUE", "星期"], ["紅色大字", "小時"], ["白色大字", "分鐘"],
             ["火焰紅環＋數字", "卡路里目標進度與今日卡路里"], ["閃電白環＋數字", "電量 %"], ["天氣圖示＋數字", "目前天氣與氣溫 °C"], ["▲ / ▼ 小字", "今天最高 / 最低溫"]])


def f_punch():
    cols_x = [26, 66, 116, 156]
    top, pitch, cw = 52, 37, 32

    def bg(L):
        L.polygon([(14, 38), (176, 38), (198, 60), (198, 438), (14, 438)], fill=(22, 22, 22, 255))
        for x in cols_x:
            for d in range(10):
                t = text(str(d), 2.2, FAINT)
                L.paste(t, x + (cw - t.width) / 2, top + d * pitch + (pitch - t.height) / 2)

    def hole(d, color):
        L = Layer(cw, 10 * pitch)
        L.rect(1, d * pitch + 2, cw - 1, d * pitch + pitch - 2, fill=color, radius=5)
        img = L.done()
        t = text(str(d), 3, (0, 0, 0, 255))
        img.alpha_composite(t, ((cw - t.width) // 2, d * pitch + (pitch - t.height) // 2))
        return img

    wd = [hole(d, WHITE) for d in range(10)]
    rd = [hole(d, RED) for d in range(10)]
    els = [background(bg)]
    for x, src, part, imgs in zip(cols_x, ["hour", "hour", "minute", "minute"], ["tens", "ones"] * 2,
                                  [wd, wd, rd, rd]):
        els.append(column_digit(x, top, src, imgs, part))
    els += date_c(452)
    els.append(weekday_list(484, 2.2, GREY))
    return (Face(_id(111), "Punch", els), CATS["classic"], "打孔卡：四欄是時間的四位數，孔裡挖空的數字就是答案。",
            [["白孔兩欄", "小時的十位、個位"], ["紅孔兩欄", "分鐘的十位、個位"], ["孔裡的黑字", "那一位的數字"],
             ["灰色小數字", "每列代表的數字 0～9"], ["下方", "月-日與星期"]])


# ================================================================ 文字

WORD_ROWS = ["ITLISAMPMX", "ONETWOSIXR", "THREEFOURE", "FIVESEVENT", "EIGHTNINEW", "TENELEVENQ",
             "TWELVEZOHK", "OCLOCKTENU", "FIFTEENSJD", "TWENTYAXGN", "THIRTYFIVE", "FORTYFIFTY"]
HOUR_WORDS = {1: (1, 0, 3), 2: (1, 3, 3), 6: (1, 6, 3), 3: (2, 0, 5), 4: (2, 5, 4), 5: (3, 0, 4), 7: (3, 4, 5),
              8: (4, 0, 5), 9: (4, 5, 4), 10: (5, 0, 3), 11: (5, 3, 6), 12: (6, 0, 6)}
MW = {"OH": (6, 7, 2), "OCLOCK": (7, 0, 6), "TEN": (7, 6, 3), "FIFTEEN": (8, 0, 7), "TWENTY": (9, 0, 6),
      "THIRTY": (10, 0, 6), "FIVE": (10, 6, 4), "FORTY": (11, 0, 5), "FIFTY": (11, 5, 5)}
MIN_PHRASES = [["OCLOCK"], ["OH", "FIVE"], ["TEN"], ["FIFTEEN"], ["TWENTY"], ["TWENTY", "FIVE"], ["THIRTY"],
               ["THIRTY", "FIVE"], ["FORTY"], ["FORTY", "FIVE"], ["FIFTY"], ["FIFTY", "FIVE"]]


def f_words():
    cw, rh, gx, gy = 20, 26, 6, 70
    dim = (46, 46, 46, 255)
    cache = {}

    def glyph(ch, color):
        k = (ch, color)
        if k not in cache:
            cache[k] = text(ch, 2, color)
        return cache[k]

    def put(L, r, c, color, oy=0):
        g = glyph(WORD_ROWS[r][c], color)
        L.paste(g, gx + c * cw + (cw - g.width) / 2, gy + r * rh - oy)

    def bg(L):
        for r, row in enumerate(WORD_ROWS):
            for c in range(len(row)):
                put(L, r, c, WHITE if (r == 0 and c in (0, 1, 3, 4)) else dim)

    hy0, hy1 = gy + rh - 2, gy + 7 * rh
    my0 = gy + 6 * rh - 2

    def hours(n):
        L = Layer(W, hy1 - hy0)
        r, c0, ln = HOUR_WORDS[n]
        for c in range(c0, c0 + ln):
            put(L, r, c, WHITE, hy0)
        return L.done()

    def minutes(k):
        L = Layer(W, gy + 12 * rh - my0)
        for word in MIN_PHRASES[k]:
            r, c0, ln = MW[word]
            for c in range(c0, c0 + ln):
                put(L, r, c, RED, my0)
        return L.done()

    def dots(k):
        L = Layer(80, 10)
        for i in range(4):
            L.circle(10 + i * 20, 5, 4, fill=RED if i < k else OFF)
        return L.done()

    els = [background(bg)]
    els.append(smart_list(0, hy0, "hour", range(24), h12, hours))
    els.append(smart_list(0, my0, "minute", range(60), lambda m: m // 5, minutes))
    els.append(smart_list(centered_x(80), gy + 12 * rh + 10, "minute", range(60), lambda m: m % 5, dots))
    els += date_c(424, 3)
    els.append(weekday_list(454, 2.4, GREY))
    return (Face(_id(112), "Words", els), CATS["words"], "文字鐘：亮起來的英文字就是時間，例如 IT IS TEN OH FIVE。",
            [["IT IS ＋白字", "小時（12 小時制）"], ["紅字", "分鐘，每 5 分鐘換一次（OCLOCK = 整點，OH FIVE = 05 分）"],
             ["四個紅點", "再加幾分鐘（0～4）"], ["下方", "月-日與星期"]])


def f_receipt():
    lab = 2.2
    v = fonts.digit_set(2.6, WHITE)

    def bg(L):
        L.rect(18, 56, W - 18, 450, fill=CARD)
        for k in range(16):
            x = 18 + k * 11
            L.polygon([(x, 56), (x + 5.5, 48), (x + 11, 56)], fill=CARD)
            L.polygon([(x, 449), (x + 5.5, 457), (x + 11, 449)], fill=CARD)
        for y in (108, 152, 372):
            for x in range(30, W - 30, 8):
                L.line(x, y, x + 4, y, MID, 1, False)

    els = [background(bg)]
    els.append(centered_text("BANDLINK", 72, 2.4, WHITE))
    els.append(centered_text("NO.11", 92, 1.6, GREY))
    els += small_time(122, 3.5, WHITE)
    rows = [("DATE", None), ("DAY", None), ("STEPS", ("steps", 5)), ("KCAL", ("calories", 4)), ("BPM", ("heart", 3)),
            ("BATT", ("battery", 3))]
    for i, (name, src) in enumerate(rows):
        y = 170 + i * 32
        els.append(label(name, 32, y + 2, GREY, lab))
        if name == "DATE":
            els += date_row(y, v, text("-", 2.6, WHITE), 2, x=104)[0]
        elif name == "DAY":
            els.append(weekday_list(y, 2.6, WHITE, x=104))
        else:
            els.append(num(104, y, src[0], v, src[1], False, 2))
    els.append(label("TOTAL", 32, 386, WHITE, 2.4))
    els.append(num(104, 385, "steps", fonts.digit_set(2.8, RED), 5, False, 2))
    els.append(centered_text("THANK YOU", 424, 1.8, GREY))
    return (Face(_id(113), "Receipt", els), CATS["words"], "像一張收據：時間、日期、步數、卡路里、心率、電量一行一行列出來。",
            [["上方", "時間"], ["DATE / DAY", "月-日與星期"], ["STEPS", "今日步數"], ["KCAL", "今日卡路里"], ["BPM", "心率"],
             ["BATT", "電量 %"], ["TOTAL", "今日步數（紅字）"]])


def f_shell():
    p = 2.2
    v = fonts.digit_set(2.6, WHITE)

    def cmd(s, y):
        img = Layer(W, 16).done()
        img.alpha_composite(text(">", p, RED), (0, 0))
        img.alpha_composite(text(s, p, GREY), (16, 0))
        return Static(22, y, img)

    els = [blank()]
    els.append(cmd("TIME", 48))
    els += big_time(72, 5.5, WHITE, WHITE)
    els.append(cmd("DATE", 136))
    els += date_row(160, v, text("-", 2.6, WHITE), 2, x=22)[0]
    els.append(weekday_list(160, 2.6, WHITE, x=110))
    els.append(cmd("STEPS", 200))
    els.append(num(22, 224, "steps", v, 5, False, 2))
    els.append(cmd("BPM", 264))
    els.append(num(22, 288, "heart", v, 3, False, 2))
    els.append(cmd("BATT", 328))
    els.append(num(22, 352, "battery", v, 3, False, 2))
    els.append(cmd("", 392))
    els.append(Static(40, 390, solid(12, 18, RED)))
    return (Face(_id(114), "Shell", els), CATS["words"], "終端機畫面：一行指令一行結果。",
            [["> TIME", "時間"], ["> DATE", "月-日與星期"], ["> STEPS", "今日步數"], ["> BPM", "心率"], ["> BATT", "電量 %"],
             ["紅色方塊", "游標（裝飾）"]])


def f_boarding():
    def bg(L):
        L.rect(14, 40, W - 14, 470, fill=CARD, radius=14)
        L.circle(14, 330, 12, fill=BLACK)
        L.circle(W - 14, 330, 12, fill=BLACK)
        for x in range(30, W - 30, 9):
            L.line(x, 330, x + 4, 330, MID, 1.4, False)
        L.rect(14, 40, W - 14, 84, fill=RED, radius=14)
        L.rect(14, 70, W - 14, 84, fill=RED)
        rnd = random.Random(9)
        x = 34
        while x < W - 34:
            w = rnd.choice((2, 2, 3, 5))
            L.rect(x, 360, x + w, 440, fill=LIGHT)
            x += w + rnd.choice((2, 3, 4))

    big = fonts.digit_set(7, WHITE)
    els = [background(bg)]
    els.append(centered_text("BOARDING PASS", 56, 1.8, WHITE))
    els.append(label("FROM", 30, 100, GREY, 1.6))
    els.append(label("TO", 140, 100, GREY, 1.6))
    els.append(label("HOME", 30, 116, WHITE, 2.4))
    els.append(label("BAND", 140, 116, WHITE, 2.4))
    els.append(label("GATE", 30, 158, GREY, 1.6))
    els.append(label("SEAT", 120, 158, GREY, 1.6))
    els.append(num(30, 176, "hour", big, 2, True, 4))
    els.append(num(120, 176, "minute", fonts.digit_set(7, RED), 2, True, 4))
    els.append(label("DATE", 30, 250, GREY, 1.6))
    els.append(label("DAY", 140, 250, GREY, 1.6))
    els += date_row(268, fonts.digit_set(2.6, WHITE), text("-", 2.6, WHITE), 2, x=30)[0]
    els.append(weekday_list(268, 2.6, WHITE, x=140))
    els.append(label("CLASS", 30, 296, GREY, 1.6))
    els.append(num(140, 294, "battery", fonts.digit_set(2.6, WHITE), 3, False, 2))
    els.append(label("BAT", 92, 296, GREY, 1.6))
    return (Face(_id(115), "Boarding", els), CATS["words"], "登機證：GATE 是小時、SEAT 是分鐘。",
            [["GATE", "小時"], ["SEAT（紅）", "分鐘"], ["DATE / DAY", "月-日與星期"], ["BAT", "電量 %"],
             ["條碼", "裝飾（沒有功能）"]])


def f_tear():
    def bg(L):
        L.rect(26, 70, W - 26, 360, fill=CARD, radius=10)
        L.rect(26, 70, W - 26, 140, fill=RED, radius=10)
        L.rect(26, 120, W - 26, 140, fill=RED)
        for x in (66, W - 66):
            L.rect(x - 5, 56, x + 5, 86, fill=LIGHT, radius=5)
        for x in range(34, W - 30, 8):
            L.circle(x, 146, 1.2, fill=BLACK)
        L.line(40, 352, W - 40, 356, (40, 40, 40, 255), 2, False)

    day = fonts.digit_set(13, WHITE)
    els = [background(bg)]
    el, w = words_list(0, 92, "month", MONTHS, range(1, 13), 3.4, WHITE)
    el.x = centered_x(w)
    els.append(el)
    els.append(num(centered_x(num_w(day, 2, 8)), 170, "day", day, 2, False, 8))
    els.append(weekday_list(296, 3, RED))
    els += big_time(390, 5.5)
    els += icon_value(452, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(116), "Tear", els), CATS["words"], "撕頁日曆：紅色月份、大大的日期和星期。",
            [["紅色頁首", "月份"], ["白色大字", "日期（幾號）"], ["紅字", "星期"], ["10:08", "時間"], ["⚡", "電量 %"]])


def f_week():
    cell = 28
    x0 = centered_x(7 * cell)
    letters = ["M", "T", "W", "T", "F", "S", "S"]

    def bg(L):
        for j, ch in enumerate(letters):
            t = text(ch, 2.4, GREY)
            L.paste(t, x0 + j * cell + (cell - t.width) / 2, 292)

    def strip(wd):
        col = (wd + 6) % 7
        L = Layer(7 * cell, 40)
        for j in range(7):
            cx = j * cell + cell / 2
            if j == col:
                L.rect(cx - 11, 0, cx + 11, 40, fill=RED, radius=11)
            else:
                L.circle(cx, 20, 4, fill=WHITE if j < col else OFF)
        return L.done()

    day = fonts.digit_set(16, WHITE)
    els = [background(bg)]
    els += small_time(44, 4.5, WHITE)
    els.append(num(centered_x(num_w(day, 2, 8)), 100, "day", day, 2, False, 8))
    el, w = words_list(0, 230, "month", MONTHS, range(1, 13), 3, RED)
    el.x = centered_x(w)
    els.append(el)
    els.append(ImageList(x0, 318, "weekday", [(k, strip(k)) for k in range(7)]))
    els += icon_value(392, icon_steps(14, GREY), "steps", 3, 5)
    els += icon_value(426, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(117), "Week", els), CATS["words"], "超大日期，下面一排週一到週日，紅色長條是今天。",
            [["上方", "時間"], ["白色大字", "日期（幾號）"], ["DEC", "月份"], ["紅色長條", "今天星期幾（週一開頭）"],
             ["白點／暗點", "這週過去／還沒到的日子"], ["腳印", "今日步數"], ["⚡", "電量 %"]])


# ================================================================ 場景

def f_lighthouse():
    lx, ly = W / 2, 300

    def beam(m):
        L = Layer(W, 330)
        a = m * 6
        p1 = polar(lx, ly, 400, a - 9)
        p2 = polar(lx, ly, 400, a + 9)
        L.polygon([(lx, ly), p1, p2], fill=(70, 62, 40, 255))
        L.polygon([(lx, ly), polar(lx, ly, 400, a - 3), polar(lx, ly, 400, a + 3)], fill=(140, 120, 70, 255))
        return L.done()

    def tower(L):
        L.polygon([(lx - 18, 310), (lx + 18, 310), (lx + 30, 470), (lx - 30, 470)], fill=LIGHT)
        for y0 in (340, 400):
            t0, t1 = (y0 - 310) / 160, (y0 + 30 - 310) / 160
            L.polygon([(lx - 18 - 12 * t0, y0), (lx + 18 + 12 * t0, y0), (lx + 18 + 12 * t1, y0 + 30),
                       (lx - 18 - 12 * t1, y0 + 30)], fill=RED)
        L.rect(lx - 22, 286, lx + 22, 312, fill=MID, radius=3)
        L.circle(lx, ly, 9, fill=AMBER)
        L.polygon([(lx - 24, 288), (lx + 24, 288), (lx, 268)], fill=RED)
        L.rect(0, 470, W, H, fill=(20, 24, 34, 255))
        for k in range(8):
            L.line(10 + k * 26, 480 + (k % 2) * 8, 26 + k * 26, 480 + (k % 2) * 8, (60, 70, 90, 255), 2)

    els = [blank(), frames(0, 0, "minute", range(60), beam), Static(0, 0, _layer_img(tower))]
    els += big_time(52, 6)
    els += date_c(110)
    return (Face(_id(118), "Lighthouse", els), CATS["scene"], "燈塔的光束一分鐘轉一格，轉一圈是一小時。",
            [["光束方向", "分鐘（像分針，正上方是 00 分）"], ["10:08", "時間"], ["12-09", "月-日"]])


def _layer_img(draw_fn):
    L = Layer(W, H)
    draw_fn(L)
    return L.done()


def f_train():
    ty = 300

    def bg(L):
        L.line(0, ty + 40, W, ty + 40, MID, 3, False)
        for x in range(4, W, 12):
            L.line(x, ty + 43, x + 6, ty + 43, TRACK, 3, False)
        for k, lab in enumerate(("00", "15", "30", "45")):
            x = 10 + (W - 74) * (k * 15) / 59 + 25
            L.line(x, ty + 50, x, ty + 58, GREY, 2, False)
            L.paste(text(lab, 1.8, GREY), x - 9, ty + 62)

    def train(m):
        L = Layer(W, 46)
        x = 10 + (W - 74) * m / 59
        L.rect(x, 10, x + 40, 36, fill=RED, radius=4)
        L.rect(x + 28, 0, x + 50, 36, fill=RED, radius=4)
        L.rect(x + 32, 4, x + 46, 14, fill=LIGHT, radius=2)
        L.rect(x + 6, 16, x + 14, 24, fill=LIGHT, radius=1)
        L.rect(x + 18, 16, x + 26, 24, fill=LIGHT, radius=1)
        L.rect(x + 50, 26, x + 56, 36, fill=GREY, radius=1)
        for wx in (x + 10, x + 26, x + 42):
            L.circle(wx, 38, 6, fill=LIGHT)
            L.circle(wx, 38, 2, fill=BLACK)
        L.circle(x - 6, 6, 4, fill=MID)
        return L.done()

    hh = fonts.digit_set(11, WHITE)
    mm = fonts.digit_set(4.5, RED)
    els = [background(bg), frames(0, ty - 4, "minute", range(60), train)]
    els.append(num(centered_x(num_w(hh, 2, 8)), 110, "hour", hh, 2, True, 8))
    els.append(num(centered_x(num_w(mm, 2, 3)), 200, "minute", mm, 2, True, 3))
    els.append(weekday_list(56, 2.6, GREY))
    els += date_c(400)
    els += icon_value(436, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(119), "Train", els), CATS["scene"], "小火車一小時從左開到右，車站刻度是 00/15/30/45 分。",
            [["火車位置", "分鐘：左邊 00 分，右邊 59 分"], ["白色大字", "小時"], ["紅字", "分鐘"], ["TUE", "星期"],
             ["12-09", "月-日"], ["⚡", "電量 %"]])


def f_elevator():
    sx0, sx1, top, bot = 150, 194, 40, 480
    fh = (bot - top) / 24

    def bg(L):
        L.rect(sx0, top, sx1, bot, outline=MID, width=2, radius=4)
        for k in range(1, 24):
            y = bot - k * fh
            L.line(sx0 + 2, y, sx0 + (12 if k % 6 == 0 else 6), y, GREY if k % 6 == 0 else TRACK, 1.4, False)
        L.line((sx0 + sx1) / 2, top + 2, (sx0 + sx1) / 2, bot - 2, (30, 30, 30, 255), 1, False)
        L.rect(14, 60, 132, 210, fill=CARD, radius=12)
        L.polygon([(73, 72), (86, 86), (60, 86)], fill=RED)

    def car(h):
        L = Layer(sx1 - sx0, bot - top)
        y = (bot - top) - (h + 1) * fh
        L.rect(4, y + 1, sx1 - sx0 - 4, y + fh - 1, fill=WHITE, radius=2)
        L.line((sx1 - sx0) / 2, y + 2, (sx1 - sx0) / 2, y + fh - 2, BLACK, 1, False)
        return L.done()

    seg = seg_digits(40, 70, 7, RED, (40, 10, 12, 255))
    els = [background(bg), frames(sx0, top, "hour", range(24), car)]
    els.append(num(73 - num_w(seg, 2, 6) // 2, 100, "hour", seg, 2, True, 6))
    els.append(label("FLOOR", 50, 186, GREY, 1.8))
    els += big_time(250, 4, LIGHT, LIGHT)
    for e in els[-3:]:
        e.x -= 30
    els.append(weekday_list(312, 2.6, GREY, x=24))
    els += date_row(344, fonts.digit_set(3, GREY), text("-", 3, GREY), 3, x=24)[0]
    els += icon_value(380, icon_bolt(14, GREY), "battery", 3, 3, x=24)
    return (Face(_id(120), "Elevator", els), CATS["scene"], "電梯：樓層就是小時，右邊電梯廂每小時往上一層。",
            [["紅色樓層數字", "小時"], ["右邊白色電梯廂", "小時：最底 0 點，最頂 23 點"], ["下方", "時間、星期、月-日、電量"]])


def f_sprout():
    base = 400

    def plant(f):
        L = Layer(W, 300)
        y0 = 300
        hgt = 30 + 210 * f
        L.line(W / 2, y0, W / 2, y0 - hgt, GREEN, 4)
        n = int(round(f * 10))
        for k in range(n):
            y = y0 - 24 - k * 20
            if y < y0 - hgt + 10:
                break
            side = -1 if k % 2 else 1
            L.polygon([(W / 2, y), (W / 2 + side * 34, y - 16), (W / 2 + side * 14, y + 4)], fill=GREEN)
        if f >= 1:
            for a in range(0, 360, 60):
                x, y = polar(W / 2, y0 - hgt, 12, a)
                L.circle(x, y, 9, fill=RED)
            L.circle(W / 2, y0 - hgt, 7, fill=AMBER)
        return L.done()

    def bg(L):
        L.polygon([(60, base), (152, base), (140, 466), (72, 466)], fill=BROWN)
        L.rect(54, base - 6, 158, base + 10, fill=(150, 84, 40, 255), radius=4)

    els = [background(bg), progress_list(0, base - 300 + 2, "step_progress", plant)]
    els += small_time(40, 4.5, WHITE)
    els.append(weekday_list(84, 2.4, GREY))
    els += icon_value(478, icon_steps(14, GREY), "steps", 3, 5)
    return (Face(_id(121), "Sprout", els), CATS["scene"], "盆栽跟著步數長高，達到步數目標就開花。",
            [["植物高度與葉子", "步數目標進度：每 10% 多一片葉子"], ["紅花", "達成步數目標"], ["上方", "時間與星期"],
             ["腳印", "今日步數"]])


def f_rocket():
    y0, y1 = 380, 120
    rnd = random.Random(21)
    stars = [(rnd.uniform(16, 196), rnd.uniform(30, 440)) for _ in range(40)]

    def bg(L):
        for x, y in stars:
            L.circle(x, y, rnd.choice((0.8, 1.2, 1.6)), fill=MID)
        L.circle(W / 2, 64, 34, fill=LIGHT)
        for cx, cy, r in ((96, 56, 6), (118, 74, 5), (104, 82, 3)):
            L.circle(cx, cy, r, fill=GREY)
        for y in range(y1 + 20, y0, 14):
            L.circle(W / 2, y, 1.4, fill=TRACK)

    def rocket(f):
        L = Layer(60, y0 - y1 + 70)
        y = (y0 - y1) * (1 - f) + 10
        L.polygon([(30, y), (42, y + 22), (42, y + 50), (18, y + 50), (18, y + 22)], fill=WHITE)
        L.circle(30, y + 28, 5, fill=RED)
        L.polygon([(18, y + 36), (8, y + 54), (18, y + 50)], fill=RED)
        L.polygon([(42, y + 36), (52, y + 54), (42, y + 50)], fill=RED)
        L.polygon([(22, y + 52), (38, y + 52), (30, y + 68)], fill=AMBER)
        return L.done()

    els = [background(bg), progress_list(round(W / 2 - 30), y1 - 10, "step_progress", rocket)]
    els += small_time(470, 4, WHITE)
    els.append(label("STEP GOAL", 14, 120, FAINT, 1.6))
    return (Face(_id(122), "Rocket", els), CATS["scene"], "火箭照步數往上飛，飛到月亮就是達到步數目標。",
            [["火箭高度", "步數目標進度：到月亮 = 100%"], ["下方", "時間"]])


def f_candle():
    top_max, base = 170, 440

    def candle(h):
        L = Layer(90, base - top_max + 70)
        hgt = 260 - h * 9
        y = (base - top_max + 70) - hgt
        L.rect(20, y, 70, base - top_max + 70, fill=LIGHT, radius=4)
        L.rect(26, y + 6, 32, y + 30 + (h % 3) * 6, fill=WHITE, radius=3)
        L.line(45, y, 45, y - 10, MID, 2)
        L.circle(45, y - 26, 12, fill=ORANGE)
        L.polygon([(33, y - 26), (57, y - 26), (45, y - 58)], fill=ORANGE)
        L.circle(45, y - 22, 6, fill=AMBER)
        return L.done()

    def bg(L):
        L.rect(30, base, W - 30, base + 14, fill=MID, radius=7)

    els = [background(bg), frames(centered_x(90), top_max - 70, "hour", range(24), candle)]
    els += big_time(40, 5.5)
    els += date_c(96)
    els.append(weekday_list(468, 2.4, GREY))
    return (Face(_id(123), "Candle", els), CATS["scene"], "一根蠟燭從半夜開始燒，每小時短一截，燒到底就是一天結束。",
            [["蠟燭長度", "今天過了幾個小時（0 點最長）"], ["10:08", "時間"], ["12-09", "月-日"], ["最下方", "星期"]])


def f_coffee():
    mx0, mx1, my0, my1 = 46, 146, 170, 330

    def bg(L):
        L.rect(mx0, my0, mx1, my1, outline=WHITE, width=5, radius=14)
        L.circle(mx1 + 16, (my0 + my1) / 2, 26, outline=WHITE, width=5)
        L.rect(mx1 - 2, my0 + 30, mx1 + 4, my1 - 30, fill=BLACK)
        L.rect(30, my1 + 8, 176, my1 + 16, fill=MID, radius=4)
        for k, x in enumerate((76, 96, 116)):
            pts = [(x + 5 * math.sin(t / 5 + k), my0 - 16 - t) for t in range(0, 50, 3)]
            poly_line(L, pts, MID, 2)

    def fill(f):
        L = Layer(mx1 - mx0 - 10, my1 - my0 - 10)
        h = (my1 - my0 - 10)
        if f > 0:
            L.rect(0, h * (1 - f), mx1 - mx0 - 10, h, fill=BROWN, radius=8)
            L.line(4, h * (1 - f) + 2, mx1 - mx0 - 14, h * (1 - f) + 2, (180, 120, 70, 255), 2, False)
        return L.done()

    pc = fonts.digit_set(6, WHITE)
    els = [background(bg), progress_list(mx0 + 5, my0 + 5, "battery", fill)]
    els += small_time(44, 4.5, WHITE)
    els.append(weekday_list(90, 2.4, GREY))
    els.append(num(centered_x(num_w(pc, 3, 4)), 370, "battery", pc, 3, False, 4))
    els.append(label_c("BATTERY %", 420, GREY, 2))
    els += date_c(450, 3)
    return (Face(_id(124), "Coffee", els), CATS["scene"], "一杯咖啡：咖啡剩多少就是手環電量剩多少。",
            [["咖啡高度", "電量"], ["大數字", "電量 %"], ["上方", "時間與星期"], ["最下方", "月-日"]])


CAT_FACE = [
    "...#........#...",
    "..###......###..",
    "..####....####..",
    ".##############.",
    ".##############.",
    "################",
    "################",
    "################",
    "################",
    ".##############.",
    "..############..",
    "...##########...",
]


def _cat(mood):
    px = 8
    L = Layer(16 * px, 12 * px)
    for r, row in enumerate(CAT_FACE):
        for c, ch in enumerate(row):
            if ch == "#":
                L.rect(c * px, r * px, (c + 1) * px, (r + 1) * px, fill=LIGHT)
    def blk(c, r, w=1, h=1, col=BLACK):
        L.rect(c * px, r * px, (c + w) * px, (r + h) * px, fill=col)
    if mood == 0:      # sleeping
        blk(3, 6, 3)
        blk(10, 6, 3)
    elif mood == 1:    # awake
        blk(4, 5, 2, 2)
        blk(10, 5, 2, 2)
    else:              # happy
        blk(3, 6)
        blk(4, 5)
        blk(5, 6)
        blk(10, 6)
        blk(11, 5)
        blk(12, 6)
    blk(7, 8, 2, 1, RED)
    blk(6, 9)
    blk(9, 9)
    for c in (1, 2, 13, 14):
        blk(c, 4, 1, 1, LIGHT)
    blk(4, 2, 1, 1, RED)
    blk(11, 2, 1, 1, RED)
    return L.done()


def f_pet():
    def pet(f):
        mood = 0 if f < 0.3 else (1 if f < 1 else 2)
        return _cat(mood)

    def words(f):
        s = "ZZZ" if f < 0.3 else ("WALK MORE" if f < 1 else "YAY!")
        img = text(s, 2.6, RED if f >= 1 else GREY)
        out = Layer(W, 20).done()
        out.alpha_composite(img, ((W - img.width) // 2, 0))
        return out

    els = [blank()]
    els += big_time(52, 6)
    els += date_c(112)
    els.append(progress_list(centered_x(128), 170, "step_progress", pet))
    els.append(progress_list(0, 290, "step_progress", words))
    els.append(progress_list(centered_x(160), 330, "step_progress", hbar(160, 8, WHITE)))
    els += icon_value(356, icon_steps(14, GREY), "steps", 3, 5)
    els.append(weekday_list(400, 2.4, GREY))
    els += icon_value(430, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(125), "Pet", els), CATS["scene"], "像素小貓：走越多牠越有精神，達到步數目標會開心。",
            [["小貓表情", "步數目標進度：30% 以下在睡、還沒達標醒著、達標笑瞇瞇"], ["白條", "步數目標進度"],
             ["10:08 / 12-09", "時間與月-日"], ["腳印", "今日步數"], ["TUE", "星期"], ["⚡", "電量 %"]])


def f_window():
    x0, y0, x1, y1 = 30, 66, 182, 270

    def bg(L):
        L.rect(x0 - 6, y0 - 6, x1 + 6, y1 + 6, outline=LIGHT, width=6, radius=6)
        L.line((x0 + x1) / 2, y0, (x0 + x1) / 2, y1, LIGHT, 4, False)
        L.line(x0, (y0 + y1) / 2, x1, (y0 + y1) / 2, LIGHT, 4, False)
        L.polygon([(x0 - 10, y0 - 12), (x0 + 30, y0 - 12), (x0 + 6, y1 + 10), (x0 - 10, y1 + 10)], fill=RED)
        L.polygon([(x1 + 10, y0 - 12), (x1 - 30, y0 - 12), (x1 - 6, y1 + 10), (x1 + 10, y1 + 10)], fill=RED)
        L.rect(x0 - 16, y1 + 8, x1 + 16, y1 + 16, fill=MID, radius=3)

    els = [background(bg), weather_list(centered_x(110), 112, 110)]
    big = fonts.digit_set(8, WHITE)
    tw = num_w(big, 2, 6)
    deg = _degree(18, 4, WHITE)
    _, hw, hh = hilo(0, 0, 2.6)
    tx = centered_x(tw + 6 + deg.width + 12 + hw)
    els += [num(tx, 306, "temperature", big, 2, False, 6), Static(tx + tw + 6, 306, deg)]
    els += hilo(tx + tw + 6 + deg.width + 12, 306 + (big[0].height - hh) // 2, 2.6)[0]
    els += small_time(384, 4, WHITE)
    els += date_c(426, 3)
    els.append(weekday_list(456, 2.4, GREY))
    return (Face(_id(150), "Window", els), CATS["scene"], "窗外的天氣：手機每小時把天氣送到手環。",
            [["窗外圖案", "目前天氣"], ["大數字", "氣溫 °C"], ["▲ / ▼ 小字", "今天最高 / 最低溫"], ["下方", "時間、月-日、星期"], ["紅色窗簾", "裝飾"]])


def f_trail():
    pts = [(80 if k % 2 == 0 else 132, 420 - k * 34) for k in range(10)]

    def foot(L, x, y, col, left):
        L.d.ellipse([(x - 9) * 4, (y - 14) * 4, (x + 9) * 4, (y + 8) * 4], fill=col)
        L.circle(x + (2 if left else -2), y + 14, 6, fill=col)

    def bg(L):
        for k, (x, y) in enumerate(pts):
            foot(L, x, y, OFF, k % 2 == 0)
        L.line(106, 58, 106, 92, GREY, 2)
        L.polygon([(106, 58), (128, 66), (106, 74)], fill=RED)

    def draw(L, k, s, ox, oy):
        x, y = pts[k]
        foot(L, x - ox, y - oy, WHITE, k % 2 == 0)

    els = [background(bg)]
    els += grouped("step_progress", 100, 10, 1, lambda k: (pts[k][0] - 10, pts[k][1] - 15, pts[k][0] + 10,
                                                          pts[k][1] + 21), lambda k, v: True if v >= (k + 1) * 10 else None,
                   draw)
    els += small_time(24, 3.5, WHITE)
    els += icon_value(470, icon_steps(14, GREY), "steps", 3, 5)
    return (Face(_id(127), "Trail", els), CATS["scene"], "一路往上的腳印，每 10% 步數目標多亮一個，走到旗子就達標。",
            [["白色腳印", "步數目標進度，每個 10%"], ["紅旗", "終點（100%）"], ["上方", "時間"], ["腳印數字", "今日步數"]])


def f_bubbles():
    rnd = random.Random(4)
    slots = []
    while len(slots) < 12:
        p = (rnd.uniform(40, 172), rnd.uniform(70, 340), rnd.uniform(10, 20))
        if all(math.dist(p[:2], q[:2]) > p[2] + q[2] + 6 for q in slots):
            slots.append(p)
    slots.sort(key=lambda p: -p[1])
    small = [(rnd.uniform(30, 182), rnd.uniform(70, 350)) for _ in range(12)]

    def bg(L):
        L.rect(24, 50, W - 24, 380, outline=MID, width=3, radius=20)
        for x, y, r in slots:
            L.circle(x, y, r, outline=(36, 36, 36, 255), width=1.5)

    def draw_big(L, k, s, ox, oy):
        x, y, r = slots[k]
        L.circle(x - ox, y - oy, r, outline=WHITE, width=2.5)
        L.circle(x - ox - r * 0.35, y - oy - r * 0.35, r * 0.2, fill=WHITE)

    def draw_small(L, k, s, ox, oy):
        x, y = small[k]
        L.circle(x - ox, y - oy, 3, fill=RED)

    els = [background(bg)]
    els += grouped("hour", 23, 12, 2, lambda k: (slots[k][0] - slots[k][2] - 2, slots[k][1] - slots[k][2] - 2,
                                                 slots[k][0] + slots[k][2] + 2, slots[k][1] + slots[k][2] + 2),
                   lambda k, h: True if k < h12(h) else None, draw_big)
    els += grouped("minute", 59, 12, 3, lambda k: (small[k][0] - 4, small[k][1] - 4, small[k][0] + 4, small[k][1] + 4),
                   lambda k, m: True if k < m // 5 else None, draw_small)
    els += big_time(400, 5.5)
    els += date_c(460, 3)
    return (Face(_id(128), "Bubbles", els), CATS["scene"], "一杯氣泡水：大泡泡數是幾點，小紅泡數是幾個 5 分鐘。",
            [["白色大泡泡", "小時（12 小時制）：數有幾顆"], ["紅色小泡泡", "分鐘 ÷ 5"], ["10:08", "時間"], ["12-09", "月-日"]])


def f_lava():
    lx0, lx1, ly0, ly1 = 56, 156, 60, 350

    def bg(L):
        L.polygon([(lx0 + 20, ly0), (lx1 - 20, ly0), (lx1, ly1), (lx0, ly1)], fill=(24, 8, 10, 255))
        L.polygon([(lx0 + 14, ly0 - 30), (lx1 - 14, ly0 - 30), (lx1 - 20, ly0), (lx0 + 20, ly0)], fill=MID)
        L.polygon([(lx0, ly1), (lx1, ly1), (lx1 - 10, ly1 + 50), (lx0 + 10, ly1 + 50)], fill=MID)

    def blobs(m):
        L = Layer(lx1 - lx0, ly1 - ly0)
        for k in range(4):
            t = m / 60 * 2 * math.pi
            y = (ly1 - ly0) * (0.5 + 0.4 * math.sin(t * (k + 1) + k * 1.7))
            x = (lx1 - lx0) * (0.5 + 0.18 * math.sin(t * 2 + k))
            r = 14 + 6 * k
            L.circle(x, y, r * 0.8, fill=RED)
            L.circle(x + r * 0.3, y - r * 0.4, r * 0.5, fill=RED)
        L.rect(0, ly1 - ly0 - 14, lx1 - lx0, ly1 - ly0, fill=RED)
        return L.done()

    els = [background(bg), frames(lx0, ly0, "minute", range(60), blobs)]
    # side masks keep the blobs inside the tapered glass
    sm = Layer(W, ly1 - ly0)
    sm.polygon([(0, 0), (lx0 + 20, 0), (lx0, ly1 - ly0), (0, ly1 - ly0)], fill=BLACK)
    sm.polygon([(W, 0), (lx1 - 20, 0), (lx1, ly1 - ly0), (W, ly1 - ly0)], fill=BLACK)
    els.append(Static(0, ly0, sm.done()))
    els += big_time(424, 5.5)
    els += date_c(476, 3)
    return (Face(_id(129), "Lava", els), CATS["scene"], "熔岩燈：紅色的蠟一分鐘變一個樣子，純粹好看。",
            [["熔岩", "裝飾（每分鐘變換）"], ["10:08", "時間"], ["12-09", "月-日"]])


def f_sundial():
    cx, cy, R = W / 2, 250, 90

    def bg(L):
        L.d.pieslice([(cx - R) * 4, (cy - R) * 4, (cx + R) * 4, (cy + R) * 4], 180, 360, fill=CARD)
        for k in range(13):
            a = math.pi * k / 12
            x0, y0 = cx - (R - 4) * math.cos(a), cy - (R - 4) * math.sin(a)
            x1, y1 = cx - (R - 16) * math.cos(a), cy - (R - 16) * math.sin(a)
            L.line(x0, y0, x1, y1, GREY if k % 3 == 0 else TRACK, 2)
        for k, lab in ((0, "6"), (3, "9"), (6, "12"), (9, "15"), (12, "18")):
            a = math.pi * k / 12
            t = text(lab, 1.8, GREY)
            L.paste(t, cx - (R - 28) * math.cos(a) - t.width / 2, cy - (R - 28) * math.sin(a) - t.height / 2)
        L.polygon([(cx - 4, cy), (cx + 4, cy), (cx, cy - 50)], fill=RED)
        L.line(cx - R - 6, cy, cx + R + 6, cy, MID, 3, False)

    def shadow(h):
        L = Layer(W, 130)
        if 6 <= h <= 18:
            a = math.pi * (h - 6) / 12
            ex, ey = cx + (R - 8) * math.cos(a), cy - (R - 8) * math.sin(a)  # opposite the sun
            L.line(cx, 130, ex, ey - (cy - 130), (90, 90, 90, 255), 6)
        else:
            L.circle(cx, 40, 16, fill=LIGHT)
            L.circle(cx + 8, 34, 14, fill=CARD)
        return L.done()

    els = [background(bg), frames(0, cy - 130, "hour", range(24), shadow)]
    els += big_time(296, 6)
    els += date_c(362)
    els.append(weekday_list(394, 2.6, GREY))
    els += icon_value(432, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(130), "Sundial", els), CATS["scene"], "日晷：影子跟著太陽轉，晚上沒有影子、換成月亮。",
            [["灰色影子", "小時：6～18 點，影子指的刻度就是幾點"], ["月亮", "晚上 19 點到隔天 5 點"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


# ================================================================ 儀表

def f_thermo():
    tx, top, bot = 58, 60, 400
    span = bot - 40 - top

    def bg(L):
        L.rect(tx - 12, top - 12, tx + 12, bot, fill=CARD, radius=12)
        L.circle(tx, bot + 6, 28, fill=CARD)
        L.circle(tx, bot + 6, 20, fill=RED)
        L.rect(tx - 6, bot - 40, tx + 6, bot, fill=RED)
        for t in range(0, 41, 5):
            y = bot - 40 - span * t / 40
            L.line(tx + 16, y, tx + (30 if t % 10 == 0 else 24), y, GREY if t % 10 == 0 else TRACK, 2, False)
            if t % 10 == 0:
                L.paste(text(str(t), 1.8, GREY), tx + 34, y - 6)

    def merc(t):
        L = Layer(12, span + 2)
        h = span * min(40, t) / 40
        if h > 0:
            L.rect(0, span + 2 - h, 12, span + 2, fill=RED, radius=6)
        return L.done()

    els = [background(bg), smart_list(tx - 6, top, "temperature", range(41), lambda t: t, merc)]
    els.append(weather_list(116, 70, 70))
    big = fonts.digit_set(6, WHITE)
    tw = num_w(big, 2, 4)
    els += [num(118, 160, "temperature", big, 2, False, 4), Static(118 + tw + 4, 160, _degree(14, 3, WHITE))]
    els += hilo(120, 214, 2.4)[0]
    sm = fonts.digit_set(3, LIGHT)
    els += [num(118, 284, "hour", sm, 2, True, 2), Static(118 + num_w(sm, 2, 2) + 2, 286, text(":", 3, RED)),
            num(118 + num_w(sm, 2, 2) + 10, 284, "minute", sm, 2, True, 2)]
    els += date_row(320, fonts.digit_set(2.6, GREY), text("-", 2.6, GREY), 2, x=118)[0]
    els.append(weekday_list(348, 2.4, GREY, x=118))
    return (Face(_id(151), "Thermo", els), CATS["meter"], "溫度計：紅色水銀柱是氣溫，旁邊是天氣圖示和數字。",
            [["水銀柱", "氣溫 0～40 °C（0 以下顯示到底）"], ["天氣圖示", "目前天氣"], ["大數字", "氣溫 °C"],
             ["▲ / ▼ 小字", "今天最高 / 最低溫"], ["右下", "時間、月-日、星期"]])


def f_radar():
    size, c, cy = 200, 100, 196
    rnd = random.Random(8)
    blips = [polar(W / 2, cy, rnd.uniform(20, 85), rnd.uniform(0, 360)) for _ in range(6)]

    def bg(L):
        for r in (30, 60, 90):
            L.circle(W / 2, cy, r, outline=(30, 44, 34, 255), width=1.5)
        L.line(W / 2 - 92, cy, W / 2 + 92, cy, (30, 44, 34, 255), 1, False)
        L.line(W / 2, cy - 92, W / 2, cy + 92, (30, 44, 34, 255), 1, False)
        for x, y in blips:
            L.circle(x, y, 2.5, fill=(80, 120, 90, 255))

    def sweep(m):
        L = Layer(size, size)
        a = m * 6
        for k in range(10):
            col = (40, 120 - k * 9, 60 - k * 4, 255)
            pts = [(c, c)] + [polar(c, c, 90, a - k * 3 - t) for t in (0, 3)]
            L.polygon(pts, fill=col)
        x, y = polar(c, c, 90, a)
        L.line(c, c, x, y, GREEN, 2.4)
        return L.done()

    els = [background(bg), frames(centered_x(size), cy - c, "minute", range(60), sweep)]
    els += big_time(318, 6)
    els += footer(384)
    return (Face(_id(132), "Radar", els), CATS["meter"], "雷達掃描線一分鐘轉一格，轉一圈是一小時。",
            [["綠色掃描線", "分鐘（像分針，正上方是 00 分）"], ["綠點", "裝飾"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_tuner():
    hw, mw = 40, 6

    def hour_strip(h):
        L = Layer(W, 46)
        for k in range(-4, 5):
            v = (h + k) % 24
            x = W / 2 + k * hw
            L.line(x, 0, x, 12, GREY, 2, False)
            t = text("%02d" % v, 2.6, WHITE if k == 0 else MID)
            L.paste(t, x - t.width / 2, 18)
            L.line(x + hw / 2, 0, x + hw / 2, 6, TRACK, 1.4, False)
        return L.done()

    def min_strip(m):
        L = Layer(W, 46)
        for k in range(-20, 21):
            v = (m + k) % 60
            x = W / 2 + k * mw
            big = v % 5 == 0
            L.line(x, 0, x, 14 if big else 7, GREY if big else TRACK, 1.6 if big else 1.2, False)
            if v % 10 == 0:
                t = text("%02d" % v, 2.2, RED if k == 0 else MID)
                L.paste(t, x - t.width / 2, 20)
        return L.done()

    def bg(L):
        for y in (130, 236):
            L.rect(8, y, W - 8, y + 70, fill=CARD, radius=10)

    def needle(L):
        L.rect(W / 2 - 1.5, 122, W / 2 + 1.5, 314, fill=RED)
        L.polygon([(W / 2 - 7, 116), (W / 2 + 7, 116), (W / 2, 126)], fill=RED)

    els = [background(bg), frames(0, 142, "hour", range(24), hour_strip), frames(0, 248, "minute", range(60), min_strip),
           Static(0, 0, _layer_img(needle))]
    els.append(label("HOUR", 18, 104, GREY, 1.8))
    els.append(label("MIN", 18, 212, GREY, 1.8))
    els += small_time(40, 4.5, WHITE)
    els += footer(350)
    return (Face(_id(133), "Tuner", els), CATS["meter"], "像收音機調頻：刻度尺跟著時間滑動，紅線對到的就是現在。",
            [["上面的尺 HOUR", "小時"], ["下面的尺 MIN", "分鐘（每格 1 分）"], ["紅線", "指著現在"], ["上方", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def _gauge(cx, cy, r, frac, color, a0=-120, a1=120, size=None):
    size = size or int(2 * r + 20)
    L = Layer(size, size)
    c = size / 2
    a = a0 + (a1 - a0) * frac
    x, y = polar(c, c, r - 14, a)
    L.line(c, c, x, y, color, 4)
    L.circle(c, c, 9, fill=color)
    return L.done()


def f_gauge():
    cx, cy, r = W / 2, 200, 90

    def bg(L):
        L.arc(cx, cy, r, 8, -120, 120, TRACK)
        L.arc(cx, cy, r, 8, 72, 120, (80, 20, 24, 255))
        for k in range(11):
            a = -120 + 24 * k
            x0, y0 = polar(cx, cy, r - 10, a)
            x1, y1 = polar(cx, cy, r - (24 if k % 2 == 0 else 18), a)
            L.line(x0, y0, x1, y1, WHITE if k % 2 == 0 else GREY, 2.4 if k % 2 == 0 else 1.4)
            if k % 2 == 0:
                t = text(str(k * 10), 1.8, GREY)
                x, y = polar(cx, cy, r - 40, a)
                L.paste(t, x - t.width / 2, y - t.height / 2)

    size = int(2 * r + 20)
    els = [background(bg), progress_list(round(cx - size / 2), round(cy - size / 2), "step_progress",
                                         lambda f: _gauge(cx, cy, r, f, RED, size=size), 20)]
    st = fonts.digit_set(5, WHITE)
    els.append(num(centered_x(num_w(st, 5, 3)), 270, "steps", st, 5, False, 3))
    els.append(label_c("STEPS", 316, GREY, 2))
    els += small_time(40, 4.5, WHITE)
    els += footer(350)
    return (Face(_id(134), "Gauge", els), CATS["meter"], "儀表板：指針指到哪裡就是步數目標完成幾 %。",
            [["紅色指針", "步數目標進度（0～100%）"], ["大數字 STEPS", "今日步數"], ["上方", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_fuel():
    cx, cy, r = W / 2, 230, 86

    def bg(L):
        L.arc(cx, cy, r, 6, -70, 70, TRACK)
        L.arc(cx, cy, r, 6, -70, -50, RED)
        for k in range(5):
            a = -70 + 35 * k
            x0, y0 = polar(cx, cy, r - 8, a)
            x1, y1 = polar(cx, cy, r - 22, a)
            L.line(x0, y0, x1, y1, WHITE, 2.4)
        for a, s in ((-70, "E"), (0, "1/2"), (70, "F")):
            t = text(s, 2.4, GREY)
            x, y = polar(cx, cy, r - 38, a)
            L.paste(t, x - t.width / 2, y - t.height / 2)
        # pump icon
        L.rect(cx - 12, cy - 30, cx + 6, cy, fill=GREY, radius=2)
        L.rect(cx - 9, cy - 26, cx + 3, cy - 18, fill=BLACK)
        L.line(cx + 6, cy - 24, cx + 12, cy - 18, GREY, 2)

    size = int(2 * r + 20)
    els = [background(bg), progress_list(round(cx - size / 2), round(cy - size / 2), "battery",
                                         lambda f: _gauge(cx, cy, r, f, RED, -70, 70, size), 20)]
    pc = fonts.digit_set(5, WHITE)
    els.append(num(centered_x(num_w(pc, 3, 3)), 270, "battery", pc, 3, False, 3))
    els.append(label_c("BATTERY %", 314, GREY, 2))
    els += big_time(60, 6)
    els += footer(352)
    return (Face(_id(135), "Fuel", els), CATS["meter"], "油表：E 是沒電、F 是滿電。",
            [["紅色指針", "電量（E 空、F 滿）"], ["大數字", "電量 %"], ["10:08", "時間"], ["12-09 / TUE", "月-日與星期"]])


def f_signal():
    def light(b):
        L = Layer(96, 270)
        L.rect(0, 0, 96, 270, fill=CARD, radius=24)
        on = 0 if b <= 20 else (1 if b <= 50 else 2)
        for k, col in enumerate((RED, AMBER, GREEN)):
            y = 46 + k * 88
            L.circle(48, y, 34, fill=col if k == on else (36, 36, 36, 255))
        return L.done()

    pc = fonts.digit_set(4, WHITE)
    els = [blank(), smart_list(centered_x(96), 92, "battery", range(101),
                               lambda b: 0 if b <= 20 else (1 if b <= 50 else 2), lambda s: light([10, 40, 80][s]))]
    els += small_time(40, 4.5, WHITE)
    els.append(num(centered_x(num_w(pc, 3, 3)), 380, "battery", pc, 3, False, 3))
    els.append(label_c("BATTERY %", 418, GREY, 2))
    els += date_c(448, 3)
    els.append(weekday_list(476, 2.2, GREY))
    return (Face(_id(136), "Signal", els), CATS["meter"], "紅綠燈看電量：綠燈有電、黃燈一半、紅燈快沒電。",
            [["綠燈", "電量 51% 以上"], ["黃燈", "21～50%"], ["紅燈", "20% 以下"], ["數字", "電量 %"], ["上方", "時間"],
             ["下方", "月-日與星期"]])


def _gear(L, cx, cy, r, teeth, ang, color, hole=0.35):
    pts = []
    for k in range(teeth * 4):
        a = ang + k * 360 / (teeth * 4)
        rr = r if (k % 4) in (1, 2) else r * 0.82
        pts.append(polar(cx, cy, rr, a))
    L.polygon(pts, fill=color)
    L.circle(cx, cy, r * hole, fill=BLACK)


def f_gears():
    big_c, small_c = (96, 170), (164, 268)

    def big(m):
        L = Layer(180, 180)
        _gear(L, 90, 90, 84, 16, m * 6, MID)
        x, y = polar(90, 90, 64, m * 6)
        L.circle(x, y, 7, fill=RED)
        return L.done()

    def small(m):
        L = Layer(96, 96)
        _gear(L, 48, 48, 42, 8, -m * 12 + 22.5, GREY)
        return L.done()

    def hgear(h):
        L = Layer(80, 80)
        _gear(L, 40, 40, 34, 12, (h % 12) * 30, (70, 20, 24, 255))
        x, y = polar(40, 40, 22, (h % 12) * 30)
        L.circle(x, y, 5, fill=WHITE)
        return L.done()

    els = [blank(), frames(big_c[0] - 90, big_c[1] - 90, "minute", range(60), big),
           frames(small_c[0] - 48, small_c[1] - 48, "minute", range(60), small),
           frames(14, 280, "hour", range(24), hgear)]
    els += big_time(380, 5.5)
    els += date_c(440, 3)
    els.append(weekday_list(468, 2.2, GREY))
    return (Face(_id(137), "Gears", els), CATS["meter"], "齒輪：大齒輪上的紅點是分針，左下暗紅齒輪的白點是時針。",
            [["大齒輪紅點", "分鐘方向（像分針）"], ["小暗紅齒輪白點", "小時方向（像時針）"], ["右邊小齒輪", "跟著轉（裝飾）"],
             ["10:08", "時間"], ["下方", "月-日與星期"]])


def f_earth():
    cx, cy, R = W / 2, 200, 92

    def bg(L):
        L.d.pieslice([(cx - R) * 4, (cy - R) * 4, (cx + R) * 4, (cy + R) * 4], 180, 360, fill=(30, 30, 30, 255))
        L.d.pieslice([(cx - R) * 4, (cy - R) * 4, (cx + R) * 4, (cy + R) * 4], 0, 180, fill=(14, 14, 20, 255))
        for h in range(24):
            a = 180 + h * 15
            x0, y0 = polar(cx, cy, R - 4, a)
            x1, y1 = polar(cx, cy, R - (14 if h % 6 == 0 else 8), a)
            L.line(x0, y0, x1, y1, WHITE if h % 6 == 0 else GREY, 2)
            if h % 6 == 0:
                t = text(str(h), 1.8, GREY)
                x, y = polar(cx, cy, R - 26, a)
                L.paste(t, x - t.width / 2, y - t.height / 2)
        L.circle(cx, cy - R - 14, 6, fill=AMBER)
        L.circle(cx, cy + R + 14, 6, fill=LIGHT)
        L.circle(cx + 3, cy + R + 12, 5, fill=BLACK)

    def hand(h):
        L = Layer(200, 200)
        a = 180 + h * 15
        x, y = polar(100, 100, 80, a)
        L.line(100, 100, x, y, RED, 4)
        L.circle(x, y, 6, fill=RED)
        L.circle(100, 100, 7, fill=WHITE)
        return L.done()

    els = [background(bg), frames(centered_x(200), cy - 100, "hour", range(24), hand)]
    els += big_time(330, 6)
    els += footer(394)
    return (Face(_id(138), "Earth", els), CATS["meter"], "24 小時錶盤：正上方是中午 12 點、正下方是半夜 0 點，一天轉一圈。",
            [["紅色指針", "小時（24 小時制，上半是白天）"], ["太陽／月亮", "中午／半夜方向"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_cassette():
    lc, rc, ry = (64, 222), (148, 222), 222

    def bg(L):
        L.rect(10, 120, W - 10, 300, fill=CARD, radius=12)
        L.rect(30, 132, W - 30, 168, fill=RED, radius=4)
        L.rect(40, 186, W - 40, 258, fill=BLACK, radius=30)
        L.polygon([(50, 300), (162, 300), (154, 280), (58, 280)], fill=(40, 40, 40, 255))
        for x, y in ((24, 134), (W - 24, 134), (24, 286), (W - 24, 286)):
            L.circle(x, y, 3, fill=MID)

    def reel(r):
        L = Layer(100, 100)
        L.circle(50, 50, r, fill=(60, 40, 30, 255))
        L.circle(50, 50, 12, fill=LIGHT)
        for a in range(0, 360, 60):
            x, y = polar(50, 50, 9, a)
            L.circle(x, y, 2.4, fill=BLACK)
        return L.done()

    els = [background(bg)]
    els.append(frames(lc[0] - 50, ry - 50, "minute", range(60), lambda m: reel(42 - 26 * m / 59)))
    els.append(frames(rc[0] - 50, ry - 50, "minute", range(60), lambda m: reel(16 + 26 * m / 59)))
    sm = fonts.digit_set(3, WHITE)
    els.append(Static(40, 142, text("A", 3, WHITE)))
    els += [num(80, 140, "hour", sm, 2, True, 2), Static(80 + num_w(sm, 2, 2) + 3, 142, text(":", 3, WHITE)),
            num(80 + num_w(sm, 2, 2) + 12, 140, "minute", sm, 2, True, 2)]
    els += big_time(330, 5.5)
    els += footer(392)
    return (Face(_id(139), "Cassette", els), CATS["meter"], "錄音帶：帶子一小時從左邊捲到右邊。",
            [["左捲盤", "這小時還剩多少"], ["右捲盤", "這小時過了多少"], ["紅色標籤", "時間"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_vinyl():
    cx, cy = W / 2 - 10, 190
    P, Lr = (196, 70), 150

    def bg(L):
        L.circle(cx, cy, 92, fill=(16, 16, 16, 255))
        for r in range(36, 90, 6):
            L.circle(cx, cy, r, outline=(34, 34, 34, 255), width=1)
        L.circle(cx, cy, 30, fill=RED)
        L.circle(cx, cy, 3, fill=BLACK)
        L.circle(P[0], P[1], 10, fill=MID)

    def arm(m):
        target = 88 - 50 * m / 59
        lo, hi = 90.0, 180.0
        for _ in range(40):
            t = (lo + hi) / 2
            x, y = P[0] + Lr * math.cos(math.radians(t)), P[1] + Lr * math.sin(math.radians(t))
            if math.dist((x, y), (cx, cy)) > target:
                lo = t
            else:
                hi = t
        L = Layer(W, 260)
        L.line(P[0], P[1], x, y, LIGHT, 4)
        L.rect(x - 6, y - 6, x + 6, y + 8, fill=WHITE, radius=2)
        return L.done()

    hh = fonts.digit_set(4, WHITE)
    els = [background(bg), num(round(cx - num_w(hh, 2, 2) / 2), cy - 14, "hour", hh, 2, True, 2),
           frames(0, 0, "minute", range(60), arm)]
    els += big_time(318, 6)
    els += footer(384)
    return (Face(_id(140), "Vinyl", els), CATS["meter"], "黑膠唱片：唱臂一小時從外圈慢慢移到內圈，標籤上是小時。",
            [["唱臂位置", "分鐘：外圈 00 分、內圈 59 分"], ["紅色標籤", "小時"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


# ================================================================ 數字

def f_stack():
    cols, rows, p = 6, 10, 26
    x0, y0 = centered_x(cols * p), 168
    rnd = random.Random(2)
    colors = [rnd.choice((WHITE, LIGHT, RED, GREY)) for _ in range(60)]

    def box(i):
        r, c = divmod(i, cols)
        x = x0 + c * p
        y = y0 + (rows - 1 - r) * p
        return x, y, x + p, y + p

    def bg(L):
        for i in range(60):
            x, y, x1, y1 = box(i)
            L.rect(x + 2, y + 2, x1 - 2, y1 - 2, outline=(30, 30, 30, 255), width=1.2, radius=3)

    def draw(L, i, s, ox, oy):
        x, y, x1, y1 = box(i)
        L.rect(x + 2 - ox, y + 2 - oy, x1 - 2 - ox, y1 - 2 - oy, fill=colors[i], radius=3)

    hh = fonts.digit_set(9, WHITE)
    els = [background(bg)] + grouped("minute", 59, 60, cols, box, lit_upto, draw)
    els.append(num(centered_x(num_w(hh, 2, 6)), 48, "hour", hh, 2, True, 6))
    els += date_c(442, 3)
    els.append(weekday_list(472, 2.2, GREY))
    return (Face(_id(141), "Stack", els), CATS["digit"], "方塊一分鐘疊一塊，疊滿 60 塊就是整點；上面大字是小時。",
            [["方塊", "分鐘：從左下開始一排 6 塊往上疊（0 分是第 1 塊）"], ["白色大字", "小時"], ["下方", "月-日與星期"]])


def f_score():
    seg = seg_digits(36, 64, 7, RED, (40, 10, 12, 255))
    sw = seg_digits(18, 32, 4, AMBER, (40, 30, 10, 255))

    def bg(L):
        L.rect(8, 60, W - 8, 330, fill=CARD, radius=12)
        for x in (16, 110):
            L.rect(x, 104, x + 86, 190, fill=BLACK, radius=6)
        L.rect(36, 236, W - 36, 290, fill=BLACK, radius=6)
        for k in range(9):
            L.circle(24 + k * 20, 70, 3, fill=AMBER if k % 2 else MID)

    els = [background(bg)]
    els.append(label("HOME", 36, 86, WHITE, 2))
    els.append(label("AWAY", 130, 86, WHITE, 2))
    els.append(num(22, 114, "hour", seg, 2, True, 6))
    els.append(num(116, 114, "minute", seg, 2, True, 6))
    els.append(label_c("STEPS", 212, GREY, 1.8))
    els.append(num(centered_x(num_w(sw, 5, 4)), 246, "steps", sw, 5, False, 4))
    els.append(weekday_list(300, 2.2, GREY))
    els += date_c(360)
    els += icon_value(398, icon_heart(14, RED), "heart", 3, 3)
    els += icon_value(430, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face(_id(142), "Score", els), CATS["digit"], "記分板：HOME 是小時、AWAY 是分鐘。",
            [["HOME", "小時"], ["AWAY", "分鐘"], ["STEPS", "今日步數"], ["TUE / 12-09", "星期與月-日"], ["♥", "心率"],
             ["⚡", "電量 %"]])


def _neon_digits(color, core):
    out = []
    for img in seg_digits(64, 112, 8, color):
        p = pad(img, 8)
        halo = p.filter(ImageFilter.GaussianBlur(6))
        a = halo.split()[3].point(lambda v: min(255, v * 2))
        halo.putalpha(a)
        cimg = pad(seg_digits_single(img, core), 8)
        halo.alpha_composite(cimg)
        out.append(halo)
    return out


def seg_digits_single(img, core):
    """Thin bright core over a segment image (keeps its alpha)."""
    a = img.split()[3].filter(ImageFilter.MinFilter(5))
    c = Image.new("RGBA", img.size, core)
    c.putalpha(a)
    return c


def f_neon():
    hd = _neon_digits(RED, (255, 170, 170, 255))
    md = _neon_digits((255, 255, 255, 255), (255, 255, 255, 255))
    x = centered_x(num_w(hd, 2, 0))
    els = [blank()]
    els.append(num(x, 40, "hour", hd, 2, True, 0))
    els.append(num(x, 186, "minute", md, 2, True, 0))
    els += footer(360)
    return (Face(_id(143), "Neon", els), CATS["digit"], "霓虹燈管數字，紅色小時、白色分鐘，帶光暈。",
            [["紅色霓虹", "小時"], ["白色霓虹", "分鐘"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_flap():
    tw, th = 88, 124
    dig = fonts.digit_set(13, WHITE, "square")

    def tile(d, color):
        L = Layer(tw, th)
        L.rect(0, 0, tw, th, fill=(30, 30, 30, 255), radius=10)
        img = L.done()
        g = fonts.digit_set(13, color, "square")[d]
        img.alpha_composite(g, ((tw - g.width) // 2, (th - g.height) // 2))
        L2 = Layer(tw, th)
        L2.rect(0, th / 2 - 1.5, tw, th / 2 + 1.5, fill=BLACK)
        L2.rect(0, th / 2 - 10, 4, th / 2 + 10, fill=(60, 60, 60, 255))
        L2.rect(tw - 4, th / 2 - 10, tw, th / 2 + 10, fill=(60, 60, 60, 255))
        img.alpha_composite(L2.done())
        return img

    wd = [tile(d, WHITE) for d in range(10)]
    rd = [tile(d, RED) for d in range(10)]
    empty = Layer(tw, th).done()
    els = [blank(), num(14, 60, "hour", wd + [empty], 2, True, 8),
           num(14, 196, "minute", rd + [empty], 2, True, 8)]
    els += footer(350)
    return (Face(_id(144), "Flap", els), CATS["digit"], "機場翻牌看板：上排小時、下排紅字分鐘。",
            [["上排白字", "小時"], ["下排紅字", "分鐘"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_nixie():
    tw, th = 88, 150

    def tube(d):
        L = Layer(tw, th)
        L.rect(4, 4, tw - 4, th - 4, outline=(70, 70, 70, 255), width=2, radius=36)
        for x in range(14, tw - 10, 8):
            L.line(x, 16, x, th - 16, (24, 24, 24, 255), 1, False)
        img = L.done()
        g = pad(seg_digits(44, 86, 4, NIXIE)[d], 10)
        halo = g.filter(ImageFilter.GaussianBlur(5))
        halo.putalpha(halo.split()[3].point(lambda v: min(255, v * 2)))
        halo.alpha_composite(g)
        img.alpha_composite(halo, ((tw - halo.width) // 2, (th - halo.height) // 2))
        return img

    t = [tube(d) for d in range(10)] + [Layer(tw, th).done()]
    els = [blank(), num(14, 40, "hour", t, 2, True, 8), num(14, 204, "minute", t, 2, True, 8)]
    els += footer(380)
    return (Face(_id(145), "Nixie", els), CATS["digit"], "輝光管：橘色發光的數字，上排小時、下排分鐘。",
            [["上排", "小時"], ["下排", "分鐘"], ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


ALL = [f_binary, f_month, f_infohub, f_planets, f_sunrise, f_punch,
       f_words, f_receipt, f_shell, f_boarding, f_tear, f_week,
       f_lighthouse, f_train, f_elevator, f_sprout, f_rocket, f_candle, f_coffee, f_pet, f_window, f_trail, f_bubbles,
       f_lava, f_sundial,
       f_thermo, f_radar, f_tuner, f_gauge, f_fuel, f_signal, f_gears, f_earth, f_cassette, f_vinyl,
       f_stack, f_score, f_neon, f_flap, f_nixie]
