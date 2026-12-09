"""BandLink watchfaces 21-40 (212x520, own artwork). Every element shows real band data;
purely decorative shapes are listed as such in the legend.

Each builder returns (Face, category, description, legend) where legend is [[mark, meaning], ...].
"""
from __future__ import annotations

import fonts
from draw import (BLACK, CORNER, GREY, H, LIGHT, ORANGE, RED, TRACK, W, WHITE, Layer, battery_shape, icon_bolt,
                  icon_flame, icon_heart, icon_steps, polar, stadium_point, stadium_ticks)
from faces import (_degree, _dot, background, centered_x, date_row, hands, label, label_c, num, num_w,
                   progress_list, text, time_row, weather_list, weekday_list, words_list)
from xface import Face, ImageList, Static

FULL_DAYS = ["SUNDAY", "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"]
FULL_MONTHS = ["JANUARY", "FEBRUARY", "MARCH", "APRIL", "MAY", "JUNE", "JULY", "AUGUST", "SEPTEMBER",
               "OCTOBER", "NOVEMBER", "DECEMBER"]
FAINT = (70, 70, 70, 255)
DEEP_RED = (60, 14, 16, 255)


# ---------------------------------------------------------------- small helpers

def icon_stand(size, color):
    L = Layer(size, size)
    s = size
    L.circle(s * 0.5, s * 0.16, s * 0.13, fill=color)
    L.line(s * 0.5, s * 0.34, s * 0.5, s * 0.66, color, s * 0.14)
    L.line(s * 0.5, s * 0.66, s * 0.34, s * 0.95, color, s * 0.12)
    L.line(s * 0.5, s * 0.66, s * 0.66, s * 0.95, color, s * 0.12)
    L.line(s * 0.26, s * 0.44, s * 0.74, s * 0.44, color, s * 0.11)
    return L.done()


def icon_wave(size, color):
    L = Layer(size, size)
    s = size
    pts = [(0.05, 0.6), (0.25, 0.6), (0.35, 0.25), (0.5, 0.85), (0.62, 0.4), (0.72, 0.6), (0.95, 0.6)]
    for a, b in zip(pts, pts[1:]):
        L.line(a[0] * s, a[1] * s, b[0] * s, b[1] * s, color, s * 0.1)
    return L.done()


def value_list(x, y, src, values, make):
    return ImageList(x, y, src, [(v, make(v)) for v in values])


def hbar(w, h, color, track=TRACK):
    def make(f):
        L = Layer(w, h)
        L.rect(0, 0, w, h, fill=track, radius=h / 2)
        if f > 0:
            L.rect(0, 0, max(h, w * min(1, f)), h, fill=color, radius=h / 2)
        return L.done()
    return make


SEGMENTS = {  # a b c d e f g
    "0": "abcdef", "1": "bc", "2": "abged", "3": "abgcd", "4": "fgbc", "5": "afgcd", "6": "afgedc",
    "7": "abc", "8": "abcdefg", "9": "abcdfg", "-": "g",
}


def seg_digits(w, h, t, color, dim=None):
    """Our own seven-segment digits (0-9 and minus), w x h with stroke t."""
    out = []
    for ch in list("0123456789") + ["-"]:
        L = Layer(w, h)
        m = h / 2
        g = t * 0.25
        shapes = {
            "a": [(g + t / 2, t / 2), (w - g - t / 2, t / 2)],
            "g": [(g + t / 2, m), (w - g - t / 2, m)],
            "d": [(g + t / 2, h - t / 2), (w - g - t / 2, h - t / 2)],
            "f": [(t / 2, g + t / 2), (t / 2, m - g)],
            "b": [(w - t / 2, g + t / 2), (w - t / 2, m - g)],
            "e": [(t / 2, m + g), (t / 2, h - g - t / 2)],
            "c": [(w - t / 2, m + g), (w - t / 2, h - g - t / 2)],
        }
        for name, (p0, p1) in shapes.items():
            on = name in SEGMENTS[ch]
            if on or dim:
                L.line(p0[0], p0[1], p1[0], p1[1], color if on else dim, t)
        out.append(L.done())
    return out


def centered(img, y):
    return Static(centered_x(img.width), y, img)


# ---------------------------------------------------------------- digital

def f_tall():
    hh = fonts.digit_set(20, WHITE, "block")
    mm = fonts.digit_set(20, ORANGE, "block")
    sm = fonts.digit_set(3, GREY)
    els = [background(lambda L: None)]
    x = centered_x(num_w(hh, 2, 12))
    els += [num(x, 50, "hour", hh, 2, True, 12), num(x, 172, "minute", mm, 2, True, 12)]
    els += date_row(306, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(336, 2, GREY))
    els.append(Static(54, 398, icon_steps(18, WHITE)))
    els.append(num(80, 400, "steps", sm, 5, False, 3))
    els.append(Static(54, 440, icon_bolt(18, WHITE)))
    els.append(num(80, 442, "battery", sm, 3, False, 3))
    return (Face("917000021", "Tall", els), "數字", "上下兩排超大方塊數字，把整個長螢幕撐滿。",
            [["白色大字", "小時"], ["橘色大字", "分鐘"], ["12-09", "月-日"], ["TUE", "星期"], ["腳印", "今日步數"],
             ["⚡", "電量 %"]])


def f_led():
    big = fonts.digit_set(12, ORANGE, "square", (34, 16, 10, 255))
    sm = fonts.digit_set(4, ORANGE, "square", (34, 16, 10, 255))
    els = [background(lambda L: None)]
    x = centered_x(num_w(big, 2, 12))
    els += [num(x, 54, "hour", big, 2, True, 12), num(x, 154, "minute", big, 2, True, 12)]
    els += date_row(258, sm, text("-", 4, ORANGE, "square"), 4)[0]
    rows = (("STEP", "steps", 5, 314), ("BPM", "heart", 3, 366), ("BATT", "battery", 3, 418))
    for name, src, n, y in rows:
        els.append(Static(18, y + 8, text(name, 2, GREY, "square")))
        els.append(num(80, y, src, sm, n, False, 4))
    return (Face("917000022", "LED", els), "數字", "橘色 LED 看板，暗格微亮；時間、日期、步數、心率、電量。",
            [["上排", "小時"], ["下排", "分鐘"], ["12-09", "月-日"], ["STEP", "今日步數"], ["BPM", "心率"],
             ["BATT", "電量 %"]])


def f_words():
    tm = fonts.digit_set(6, WHITE)
    day = fonts.digit_set(9, RED)
    sm = fonts.digit_set(3, GREY)
    wk, wk_w = words_list(0, 58, "weekday", FULL_DAYS, range(7), 3.3, WHITE)
    wk.x = centered_x(wk_w)
    els = [background(lambda L: L.line(40, 230, 172, 230, TRACK, 1, False))]
    els.append(wk)
    els += time_row(120, tm, tm, text(":", 6, RED), 6, 5)[0]
    mo, mo_w = words_list(0, 258, "month", FULL_MONTHS, range(1, 13), 3.3, GREY)
    mo.x = centered_x(mo_w)
    els.append(mo)
    els.append(num(centered_x(num_w(day, 2, 9)), 300, "day", day, 2, True, 9))
    els.append(Static(52, 420, icon_steps(16, GREY)))
    els.append(num(76, 422, "steps", sm, 5, False, 3))
    els.append(Static(52, 456, icon_bolt(16, GREY)))
    els.append(num(76, 458, "battery", sm, 3, False, 3))
    return (Face("917000023", "Words", els), "數字", "用完整英文寫出星期和月份，紅色大字是今天幾號。",
            [["最上面英文", "星期"], ["10:08", "時間"], ["灰色英文", "月份"], ["紅色大字", "日期（幾號）"],
             ["腳印", "今日步數"], ["⚡", "電量 %"]])


def f_night():
    dim_red = (150, 20, 20, 255)
    tm = fonts.digit_set(11, dim_red)
    sm = fonts.digit_set(3, FAINT)
    els = [background(lambda L: None)]
    els.append(weekday_list(62, 2, FAINT))
    x = centered_x(num_w(tm, 2, 11))
    els += [num(x, 110, "hour", tm, 2, True, 11), num(x, 222, "minute", tm, 2, True, 11)]
    els += date_row(350, sm, text("-", 3, FAINT), 3)[0]
    els.append(Static(64, 440, icon_bolt(14, FAINT)))
    els.append(num(84, 440, "battery", sm, 3, False, 3))
    return (Face("917000024", "Night", els), "數字", "睡前用：暗紅色大字、其餘很暗，晚上看不刺眼也比較省電。",
            [["暗紅上排", "小時"], ["暗紅下排", "分鐘"], ["上方", "星期"], ["12-09", "月-日"], ["⚡", "電量 %"]])


def f_seg():
    hh = seg_digits(54, 100, 11, WHITE, (26, 26, 26, 255))
    mm = seg_digits(54, 100, 11, RED, (30, 10, 10, 255))
    sm = fonts.digit_set(3, WHITE)
    els = [background(lambda L: None)]
    x = centered_x(num_w(hh, 2, 16))
    els += [num(x, 54, "hour", hh, 2, True, 16), num(x, 172, "minute", mm, 2, True, 16)]
    els.append(weekday_list(296, 2, GREY))
    els += date_row(322, fonts.digit_set(3, GREY), text("-", 3, GREY), 3)[0]
    for y, icon, src, n in ((376, icon_steps(16, GREY), "steps", 5), (410, icon_heart(16, RED), "heart", 3),
                            (444, icon_flame(16, ORANGE), "calories", 4)):
        els.append(Static(52, y, icon))
        els.append(num(76, y + 1, src, sm, n, False, 3))
    return (Face("917000025", "Seg", els), "數字", "七段顯示器數字（暗段微亮），下面步數、心率、卡路里。",
            [["白色七段", "小時"], ["紅色七段", "分鐘"], ["TUE / 12-09", "星期與月-日"], ["腳印", "今日步數"],
             ["♥", "心率"], ["火焰", "今日卡路里"]])


# ---------------------------------------------------------------- analog

def f_stadium():
    cx, cy = 106, 260
    big = 3.6

    def bg(L):
        stadium_ticks(L, cx, cy, 6, CORNER - 6, (80, 80, 80, 255), WHITE, 8, 20, 1.3, 4, quarter=RED)
        L.rect(138, 246, 182, 274, outline=GREY, width=1.5, radius=6)

    els = [background(bg)]
    for label_s, y in (("12", 44), ("6", 444)):
        img = fonts.render(label_s, big, WHITE)
        els.append(Static(centered_x(img.width), y, img))
    els.append(Static(30, 248, fonts.render("9", big, WHITE)))
    els.append(num(145, 252, "day", fonts.digit_set(2.4, WHITE), 2, True, 2))
    els.append(weekday_list(348, 2, GREY))
    els.append(ImageList(centered_x(40), 150, "battery",
                         [(v, battery_shape(36, 14, v / 100, RED if v <= 20 else LIGHT, GREY))
                          for v in range(0, 101, 10)]))
    els += hands(cx, cy, 200, 58, 7, WHITE, 92, 4, WHITE, 10)
    els.append(Static(cx - 5, cy - 5, _dot(10, RED)))
    return (Face("917000026", "Stadium", els), "模擬", "刻度沿著整個長螢幕排一圈，12/6/9 大數字，右邊日期窗。",
            [["白色指針", "時針（短）、分針（長）"], ["外圈刻度", "分鐘刻度；紅色是 0/15/30/45 分"],
             ["右邊小框", "日期（幾號）"], ["上方電池", "電量"], ["TUE", "星期"]])


def f_railway():
    cx, cy = 106, 260

    def bg(L):
        L.rect(4, 4, W - 4, H - 4, outline=(60, 60, 60, 255), width=1.5, radius=CORNER - 4)
        stadium_ticks(L, cx, cy, 10, CORNER - 10, GREY, WHITE, 6, 6, 1.2, 2.4)
        for h in range(1, 13):
            x, y, dx, dy = stadium_point(cx, cy, h * 30, 34, CORNER - 34)
            img = fonts.render(str(h), 2.2, WHITE)
            L.paste(img, round(x - img.width / 2), round(y - img.height / 2))

    sm = fonts.digit_set(2.6, GREY)
    els = [background(bg)]
    els.append(weekday_list(186, 2, GREY))
    els += date_row(322, sm, text("-", 2.6, GREY), 2)[0]
    els += hands(cx, cy, 200, 56, 5, WHITE, 90, 2.5, RED, 14)
    els.append(Static(cx - 4, cy - 4, _dot(8, WHITE)))
    return (Face("917000027", "Railway", els), "模擬", "鐵路錶風格：沿螢幕邊緣的細刻度與 1 到 12 數字，紅色分針。",
            [["白色指針", "時針"], ["紅色指針", "分針"], ["1–12", "小時數字"], ["TUE", "星期"], ["12-09", "月-日"]])


def f_dual():
    cx, cy = 106, 334
    tm = fonts.digit_set(7, WHITE)
    sm = fonts.digit_set(3, GREY)

    def bg(L):
        for i in range(12):
            x0, y0 = polar(cx, cy, 72, i * 30)
            x1, y1 = polar(cx, cy, 82, i * 30)
            L.line(x0, y0, x1, y1, RED if i % 3 == 0 else GREY, 3 if i % 3 == 0 else 1.6)
        L.line(30, 230, 182, 230, TRACK, 1, False)

    els = [background(bg)]
    els += time_row(56, tm, tm, text(":", 7, RED), 7, 5)[0]
    els += date_row(140, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(176, 2, GREY))
    els += hands(cx, cy, 180, 42, 6, WHITE, 68, 3, LIGHT)
    els.append(Static(cx - 4, cy - 4, _dot(8, RED)))
    els.append(Static(70, 444, icon_heart(14, RED)))
    els.append(num(90, 444, "heart", sm, 3, False, 3))
    return (Face("917000028", "Dual", els), "模擬", "上半數字時間，下半指針錶，兩種都看得到。",
            [["上方大字", "數字時間"], ["12-09 / TUE", "月-日與星期"], ["下方指針", "同一個時間（時針、分針）"],
             ["♥", "心率"]])


# ---------------------------------------------------------------- creative

def f_orbit():
    hh = fonts.digit_set(16, WHITE, "block")
    mm = fonts.digit_set(5, RED)
    sm = fonts.digit_set(3, GREY)
    cx, cy = 106, 260

    def dot(m):
        L = Layer(W, H)
        x, y, *_ = stadium_point(cx, cy, m * 6, 14, CORNER - 14)
        L.circle(x, y, 7, fill=RED if m == 0 else WHITE)
        return L.done()

    def bg(L):
        L.rect(14, 14, W - 14, H - 14, outline=(36, 36, 36, 255), width=2, radius=CORNER - 14)

    els = [background(bg)]
    els += date_row(90, sm, text("-", 3, GREY), 3)[0]
    x = centered_x(num_w(hh, 2, 10))
    els.append(num(x, 170, "hour", hh, 2, True, 10))
    els.append(num(centered_x(num_w(mm, 2, 5)), 270, "minute", mm, 2, True, 5))
    els.append(weekday_list(330, 2, GREY))
    els.append(Static(64, 400, icon_steps(16, GREY)))
    els.append(num(88, 402, "steps", sm, 5, False, 3))
    els.append(ImageList(0, 0, "minute", [(m, dot(m)) for m in range(60)]))
    return (Face("917000029", "Orbit", els), "創意", "白點沿著螢幕邊框跑一圈就是一小時，中間大大的小時。",
            [["邊框上的白點", "分鐘位置（整點時變紅）"], ["方塊大字", "小時"], ["紅色小字", "分鐘"], ["12-09", "月-日"],
             ["TUE", "星期"], ["腳印", "今日步數"]])


def f_binary():
    sm = fonts.digit_set(3, GREY)
    on_h, on_m, off = WHITE, RED, (36, 36, 36, 255)
    rows_y = [0, 44, 88, 132]  # 8 4 2 1
    r = 14

    def column(L, x, value, bits, color):
        for i, w in enumerate((8, 4, 2, 1)):
            if 4 - i > bits:
                continue
            L.circle(x, rows_y[i] + r, r, fill=color if value & w else off)

    def pair(v, color):
        L = Layer(80, 160)
        column(L, 16, v // 10, 3 if color == on_m else 2, color)
        column(L, 62, v % 10, 4, color)
        return L.done()

    els = [background(lambda L: None)]
    els += date_row(56, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(84, 2, GREY))
    els.append(ImageList(16, 136, "hour", [(h, pair(h, on_h)) for h in range(24)]))
    els.append(ImageList(116, 136, "minute", [(m, pair(m, on_m)) for m in range(60)]))
    for i, w in enumerate(("8", "4", "2", "1")):
        els.append(Static(100, 136 + rows_y[i] + 9, text(w, 1.6, (90, 90, 90, 255))))
    els.append(Static(44, 310, text("H", 2, GREY)))
    els.append(Static(156, 310, text("M", 2, GREY)))
    tm = fonts.digit_set(3, LIGHT)
    els += time_row(360, tm, tm, text(":", 3, RED), 2, 3)[0]
    els.append(Static(64, 430, icon_steps(16, GREY)))
    els.append(num(88, 432, "steps", sm, 5, False, 3))
    return (Face("917000030", "Binary", els), "創意", "二進位時鐘：亮點加起來就是時間，下方也有一般數字時間。",
            [["白點兩欄", "小時的十位、個位"], ["紅點兩欄", "分鐘的十位、個位"],
             ["8 4 2 1", "每列代表的數值，亮的加起來就是那一位數"], ["10:08", "一般時間"], ["上方", "月-日與星期"],
             ["腳印", "今日步數"]])


def f_hours():
    tm = fonts.digit_set(6, WHITE)
    sm = fonts.digit_set(3, GREY)
    top, bottom = 56, 464

    def col(count, lit, color, w):
        L = Layer(w, bottom - top)
        pitch = (bottom - top) / count
        for i in range(count):
            y = i * pitch
            L.rect(0, y + 2, w, y + pitch - 2, fill=color if i < lit else (32, 32, 32, 255), radius=3)
        return L.done()

    els = [background(lambda L: None)]
    els.append(ImageList(22, top, "hour", [(h, col(24, h + 1, WHITE, 22)) for h in range(24)]))
    els.append(ImageList(168, top, "minute", [(m, col(12, m // 5 + 1, RED, 22)) for m in range(0, 60, 5)]))
    x = centered_x(num_w(tm, 2, 6))
    els += [num(x, 176, "hour", tm, 2, True, 6), num(x, 236, "minute", tm, 2, True, 6)]
    els.append(weekday_list(314, 2, GREY))
    els += date_row(340, sm, text("-", 2.4, GREY), 2)[0]
    return (Face("917000031", "Hours", els), "創意", "左邊 24 格是一天過了幾小時，右邊 12 格是這小時過了幾個 5 分鐘。",
            [["左邊白格", "今天的小時（由上往下亮，24 格）"], ["右邊紅格", "分鐘，每格 5 分鐘"], ["中間數字", "小時與分鐘"],
             ["TUE / 12-09", "星期與月-日"]])


def f_ladder():
    hh = fonts.digit_set(10, WHITE)
    mm = fonts.digit_set(4, RED)
    sm = fonts.digit_set(3, GREY)
    top, pitch = 60, 6.7

    def rungs(m):
        L = Layer(44, 410)
        for i in range(60):
            y = i * pitch + 2
            w = 44 if i % 5 == 0 else 30
            col = (RED if i % 5 == 0 else WHITE) if i <= m else (34, 34, 34, 255)
            L.rect(44 - w, y, 44, y + 3, fill=col, radius=1.5)
        return L.done()

    els = [background(lambda L: None)]
    els.append(ImageList(152, top, "minute", [(m, rungs(m)) for m in range(60)]))
    els.append(num(20, 140, "hour", hh, 2, True, 10))
    els.append(num(22, 222, "minute", mm, 2, True, 4))
    els.append(weekday_list(276, 2, GREY, x=22))
    els += date_row(302, sm, text("-", 2.4, GREY), 2, x=22)[0]
    els.append(Static(22, 420, icon_bolt(14, GREY)))
    els.append(num(40, 420, "battery", sm, 3, False, 3))
    return (Face("917000032", "Ladder", els), "創意", "右邊 60 階梯每分鐘亮一階，左邊大字小時。",
            [["右邊階梯", "分鐘：亮到第幾階就是第幾分，紅色長階是每 5 分鐘"], ["白色大字", "小時"], ["紅色小字", "分鐘"],
             ["TUE / 12-09", "星期與月-日"], ["⚡", "電量 %"]])


# ---------------------------------------------------------------- health

def f_steps():
    tm = fonts.digit_set(4, LIGHT)
    big = fonts.digit_set(5.4, WHITE)
    sm = fonts.digit_set(3, GREY)

    def segs(f):
        L = Layer(180, 16)
        lit = round(f * 10)
        for i in range(10):
            L.rect(i * 18, 0, i * 18 + 14, 16, fill=RED if i < lit else (44, 20, 20, 255), radius=3)
        return L.done()

    els = [background(lambda L: None)]
    els += time_row(52, tm, tm, text(":", 4, RED), 4, 4)[0]
    els.append(Static(centered_x(30), 118, icon_steps(30, WHITE)))
    els.append(num(centered_x(num_w(big, 5, 4)), 166, "steps", big, 5, False, 4))
    els.append(label_c("STEPS", 216))
    els.append(progress_list(16, 252, "step_progress", segs))
    els.append(label_c("GOAL", 278, (90, 90, 90, 255)))
    els.append(Static(52, 326, icon_flame(16, ORANGE)))
    els.append(num(76, 328, "calories", sm, 4, False, 3))
    els.append(Static(52, 362, icon_stand(16, GREY)))
    els.append(num(76, 364, "stand", sm, 2, False, 3))
    els += date_row(424, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(452, 2, GREY))
    return (Face("917000033", "Steps", els), "健康", "步數放最大，下面十格紅條是步數目標進度。",
            [["大數字", "今日步數"], ["十格紅條 GOAL", "步數目標進度，每格 10%"], ["火焰", "今日卡路里"],
             ["小人", "今日站立小時"], ["上方", "時間"], ["下方", "月-日與星期"]])


def f_energy():
    tm = fonts.digit_set(4, WHITE)
    big = fonts.digit_set(4, ORANGE)
    sm = fonts.digit_set(3, GREY)

    def capsule(f):
        L = Layer(60, 330)
        L.rect(0, 0, 60, 330, fill=(40, 22, 16, 255), radius=30)
        if f > 0:
            h = max(60, 330 * min(1, f))
            L.rect(0, 330 - h, 60, 330, fill=ORANGE, radius=30)
        return L.done()

    els = [background(lambda L: None)]
    els += time_row(52, tm, tm, text(":", 4, ORANGE), 4, 4)[0]
    els.append(progress_list(26, 116, "calorie_progress", capsule, 20))
    els.append(Static(110, 130, icon_flame(26, ORANGE)))
    els.append(num(106, 176, "calories", big, 4, False, 3))
    els.append(label("KCAL", 108, 214))
    els.append(Static(110, 280, icon_heart(16, RED)))
    els.append(num(132, 280, "heart", sm, 3, False, 3))
    els.append(Static(110, 322, icon_steps(16, GREY)))
    els.append(num(132, 322, "steps", fonts.digit_set(2.4, GREY), 5, False, 2))
    els.append(weekday_list(378, 2, GREY, x=110))
    els += date_row(404, fonts.digit_set(2.4, GREY), text("-", 2.4, GREY), 2, x=110)[0]
    return (Face("917000034", "Energy", els), "健康", "左邊的膠囊從下往上裝滿＝卡路里目標達成。",
            [["左邊橘色膠囊", "卡路里目標進度（滿＝達標）"], ["火焰大數字", "今日卡路里"], ["♥", "心率"], ["腳印", "今日步數"],
             ["上方", "時間"], ["右下", "星期與月-日"]])


def f_stand():
    tm = fonts.digit_set(4, WHITE)
    big = fonts.digit_set(8, WHITE)
    sm = fonts.digit_set(3, GREY)

    def pills(n):
        L = Layer(92, 300)
        for i in range(12):
            y = 300 - (i + 1) * 25
            L.rect(0, y + 3, 92, y + 21, fill=(70, 200, 255, 255) if i < n else (30, 36, 40, 255), radius=9)
        return L.done()

    els = [background(lambda L: None)]
    els += time_row(52, tm, tm, text(":", 4, (70, 200, 255, 255)), 4, 4)[0]
    els.append(value_list(18, 112, "stand", range(13), pills))
    els.append(Static(140, 140, icon_stand(30, (70, 200, 255, 255))))
    els.append(num(124, 196, "stand", big, 2, False, 6))
    els.append(label("/12 H", 128, 266))
    els.append(Static(124, 330, icon_steps(16, GREY)))
    els.append(num(124, 352, "steps", fonts.digit_set(2.4, GREY), 5, False, 2))
    els += date_row(434, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(462, 2, GREY))
    return (Face("917000035", "Stand", els), "健康", "十二格藍條，由下往上每站一小時亮一格。",
            [["藍色格子", "今日有站立的小時數（目標 12）"], ["大數字", "站立小時數"], ["腳印", "今日步數"], ["上方", "時間"],
             ["下方", "月-日與星期"]])


def f_stress():
    tm = fonts.digit_set(5, WHITE)
    big = fonts.digit_set(9, WHITE)
    sm = fonts.digit_set(3, GREY)
    zones = [(0, 40, (110, 110, 120, 255)), (40, 60, WHITE), (60, 80, ORANGE), (80, 101, RED)]

    def scale(v):
        L = Layer(180, 34)
        for a, b, col in zones:
            L.rect(a * 1.8 + 1, 18, min(180, b * 1.8) - 1, 28, fill=col, radius=3)
        x = min(176, max(4, v * 1.8))
        L.polygon([(x - 6, 2), (x + 6, 2), (x, 14)], fill=WHITE)
        return L.done()

    els = [background(lambda L: None)]
    els += time_row(54, tm, tm, text(":", 5, RED), 5, 5)[0]
    els.append(Static(centered_x(26), 124, icon_wave(26, WHITE)))
    els.append(num(centered_x(num_w(big, 2, 9)), 168, "stress", big, 2, False, 9))
    els.append(label_c("STRESS", 240))
    els.append(value_list(16, 270, "stress", range(0, 101, 5), scale))
    els.append(Static(16, 312, text("LOW", 1.8, GREY)))
    els.append(Static(166, 312, text("HIGH", 1.8, GREY)))
    els.append(Static(52, 366, icon_heart(16, RED)))
    els.append(num(76, 366, "heart", sm, 3, False, 3))
    els += date_row(430, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(458, 2, GREY))
    return (Face("917000036", "Stress", els), "健康", "大字壓力值，下面色條上的三角形指出現在的壓力程度。",
            [["大數字", "壓力值 0–100（要在手環開壓力監測）"], ["色條＋三角形", "灰＝放鬆、白＝正常、橘＝中等、紅＝高"],
             ["♥", "心率"], ["上方", "時間"], ["下方", "月-日與星期"]])


def f_zone():
    tm = fonts.digit_set(4, WHITE)
    big = fonts.digit_set(9, RED)
    zones = [(0, "REST", (90, 90, 90, 255)), (100, "WARM", (150, 150, 150, 255)), (120, "FAT", WHITE),
             (140, "AERO", ORANGE), (160, "ANAE", (240, 50, 40, 255)), (180, "MAX", RED)]

    def gauge(bpm):
        L = Layer(180, 200)
        cur = max(i for i, (t, *_) in enumerate(zones) if bpm >= t)
        for i, (_, name, col) in enumerate(zones):
            y = 200 - (i + 1) * 33
            on = i <= cur
            L.rect(0, y + 3, 70, y + 29, fill=col if on else (34, 34, 34, 255), radius=6)
            L.paste(fonts.render(name, 2, col if i == cur else (80, 80, 80, 255)), 86, y + 9)
        return L.done()

    els = [background(lambda L: None)]
    els += time_row(52, tm, tm, text(":", 4, RED), 4, 4)[0]
    els.append(Static(centered_x(28), 104, icon_heart(28, RED)))
    els.append(num(centered_x(num_w(big, 3, 9)), 146, "heart", big, 3, False, 9))
    els.append(label_c("BPM", 218))
    els.append(value_list(18, 250, "heart", [z[0] for z in zones], gauge))
    els.append(weekday_list(470, 2, GREY))
    return (Face("917000037", "Zone", els), "健康", "心率區間計：大字心率，下方六格亮到目前的區間。",
            [["大紅數字", "心率（次/分）"], ["REST", "< 100 休息"], ["WARM", "100–119 暖身"], ["FAT", "120–139 燃脂"],
             ["AERO", "140–159 有氧"], ["ANAE", "160–179 無氧"], ["MAX", "≥ 180 極限"],
             ["說明", "區間用固定心率切分，不是依年齡算的"]])


# ---------------------------------------------------------------- multi-function

def f_dash():
    tm = fonts.digit_set(6, WHITE)
    v = fonts.digit_set(2.6, WHITE)
    sm = fonts.digit_set(3, GREY)
    bar = hbar(180, 10, RED)
    bar_w = hbar(180, 10, WHITE)
    bar_b = hbar(180, 10, (70, 200, 255, 255))
    bar_g = hbar(180, 10, GREY)
    els = [background(lambda L: None)]
    els += time_row(52, tm, tm, text(":", 6, RED), 6, 5)[0]
    els += date_row(116, sm, text("-", 3, GREY), 3)[0]
    rows = [("STEP", "steps", 5, ImageList(16, 0, "step_progress", [(p, bar(p / 100)) for p in range(0, 101, 5)])),
            ("KCAL", "calories", 4, ImageList(16, 0, "calorie_progress", [(p, bar_w(p / 100)) for p in range(0, 101, 5)])),
            ("STND", "stand", 2, ImageList(16, 0, "stand", [(n, bar_b(n / 12)) for n in range(13)])),
            ("BATT", "battery", 3, ImageList(16, 0, "battery", [(p, bar_g(p / 100)) for p in range(0, 101, 5)]))]
    y = 172
    for name, src, n, lst in rows:
        els.append(label(name, 16, y))
        els.append(num(110, y - 2, src, v, n, False, 2))
        lst.y = y + 24
        els.append(lst)
        y += 72
    return (Face("917000038", "Dash", els), "多功能", "運動儀表板：四條進度條一次看完今天的活動量。",
            [["STEP 紅條", "今日步數／步數目標進度"], ["KCAL 白條", "今日卡路里／卡路里目標進度"],
             ["STND 藍條", "站立小時（滿 12 格）"], ["BATT 灰條", "電量"], ["上方", "時間與月-日"]])


def f_grid():
    tm = fonts.digit_set(5, WHITE)
    v = fonts.digit_set(3, WHITE)
    tiles = [(16, 112, icon_steps(20, WHITE), "steps", 5, "STEP"), (110, 112, icon_heart(20, RED), "heart", 3, "BPM"),
             (16, 230, icon_flame(20, ORANGE), "calories", 4, "KCAL"),
             (110, 230, icon_stand(20, (70, 200, 255, 255)), "stand", 2, "STND"),
             (16, 348, icon_wave(20, WHITE), "stress", 3, "STRS"), (110, 348, icon_bolt(20, WHITE), "battery", 3, "BATT")]

    def bg(L):
        for x, y, *_ in tiles:
            L.rect(x, y, x + 86, y + 108, fill=(28, 28, 28, 255), radius=20)

    els = [background(bg)]
    els += time_row(52, tm, tm, text(":", 5, RED), 5, 5)[0]
    for x, y, icon, src, n, name in tiles:
        els.append(Static(x + 12, y + 12, icon))
        els.append(num(x + 12, y + 50, src, v, n, False, 2))
        els.append(Static(x + 12, y + 82, text(name, 2, GREY)))
    els.append(weekday_list(470, 2, GREY))
    return (Face("917000039", "Grid", els), "多功能", "六格資訊：步數、心率、卡路里、站立、壓力、電量。",
            [["腳印 STEP", "今日步數"], ["♥ BPM", "心率"], ["火焰 KCAL", "今日卡路里"], ["小人 STND", "站立小時"],
             ["波形 STRS", "壓力值"], ["⚡ BATT", "電量 %"], ["上方／下方", "時間／星期"]])


def f_sky():
    big = fonts.digit_set(7, WHITE)
    tm = fonts.digit_set(4, LIGHT)
    sm = fonts.digit_set(3, GREY)
    els = [background(lambda L: None)]
    els.append(weather_list(centered_x(110), 46, 110))
    els.append(num(54, 172, "temperature", big, 2, False, 7))
    els.append(Static(140, 172, _degree(16, 4, ORANGE)))
    els += time_row(270, tm, tm, text(":", 4, ORANGE), 4, 4)[0]
    els += date_row(318, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(346, 2, GREY))
    els.append(Static(52, 404, icon_heart(16, RED)))
    els.append(num(76, 404, "heart", sm, 3, False, 3))
    els.append(Static(52, 440, icon_steps(16, GREY)))
    els.append(num(76, 440, "steps", sm, 5, False, 3))
    return (Face("917000040", "Sky", els), "多功能", "大天氣圖示放最上面，氣溫、時間、日期、心率和步數依序往下。",
            [["天氣圖示", "目前天氣（手機每小時更新）"], ["大數字", "氣溫 °C"], ["10:08", "時間"],
             ["12-09 / TUE", "月-日與星期"], ["♥", "心率"], ["腳印", "今日步數"]])


ALL = [f_tall, f_led, f_words, f_night, f_seg,
       f_stadium, f_railway, f_dual,
       f_orbit, f_binary, f_hours, f_ladder,
       f_steps, f_energy, f_stand, f_stress, f_zone,
       f_dash, f_grid, f_sky]
