"""BandLink watchfaces from 5.3 on (212x520, own artwork).

Five reworked keepers (Dot, Binary, Ladder, Ladder Sky, InfoHub) plus 20 new faces.
Ids 917000041.. are new so a reworked face never looks "already installed" because the old
version with the same id is still on the band.

Each builder returns (Face, category, description, legend) where legend is [[mark, meaning], ...].
"""
from __future__ import annotations

import fonts
from draw import (CARD, GREY, H, LIGHT, ORANGE, RED, TRACK, W, WHITE, Layer, hand, icon_bolt, icon_flame,
                  icon_heart, icon_steps, polar, ring, stadium_point)
from faces import (_degree, _dot, background, centered_x, date_row, hands, label, label_c, num, num_w,
                   progress_list, ring_list, text, time_row, weather_list, weekday_list, words_list, MONTHS)
from faces2 import centered, hbar, seg_digits
from xface import Face, ImageList, Static

FAINT = (70, 70, 70, 255)
OFF = (34, 34, 34, 255)
DIM_RED = (52, 12, 14, 255)


# ---------------------------------------------------------------- helpers

def temp_row(x, y, pitch, color=WHITE):
    """Temperature (2 digits) followed by a degree ring; returns elements and width."""
    ds = fonts.digit_set(pitch, color)
    w = num_w(ds, 2, max(2, round(pitch)))
    deg = _degree(max(6, round(pitch * 2)), max(1.5, pitch * 0.45), color)
    return [num(x, y, "temperature", ds, 2, False, max(2, round(pitch))),
            Static(x + w + max(2, round(pitch * 0.6)), y, deg)], w + max(2, round(pitch * 0.6)) + deg.width


def _arrow(size, up, color):
    L = Layer(size, size)
    pts = [(size / 2, 0), (size, size), (0, size)] if up else [(0, 0), (size, 0), (size / 2, size)]
    L.polygon(pts, fill=color)
    return L.done()


def hilo(x, y, pitch, color=GREY, up_color=RED, down_color=GREY):
    """Today's high over today's low, each after a small arrow; returns elements, width and height."""
    ds = fonts.digit_set(pitch, color)
    sp = max(1, round(pitch * 0.6))
    dh = ds[0].height
    a = max(5, round(dh * 0.6))
    gap = max(2, round(pitch))
    row = dh + max(3, round(pitch * 1.5))
    nx = x + a + gap
    els = [Static(x, y + (dh - a) // 2, _arrow(a, True, up_color)), num(nx, y, "temp_max", ds, 2, False, sp),
           Static(x, y + row + (dh - a) // 2, _arrow(a, False, down_color)),
           num(nx, y + row, "temp_min", ds, 2, False, sp)]
    return els, a + gap + num_w(ds, 2, sp), row + dh


def weather_block(y, icon, pitch, color=WHITE, hl=True):
    """Weather icon, current temperature and (small, at the side) today's high and low, centred as one row."""
    _, tw = temp_row(0, 0, pitch, color)
    gap = 8
    hp = max(1.6, pitch * 0.48)
    _, hw, hh = hilo(0, 0, hp)
    total = icon + gap + tw + ((gap + hw) if hl else 0)
    x0 = centered_x(total)
    th = round(7 * pitch)
    els = [weather_list(x0, y, icon)]
    els += temp_row(x0 + icon + gap, y + (icon - th) // 2, pitch, color)[0]
    if hl:
        els += hilo(x0 + icon + gap + tw + gap, y + (icon - hh) // 2, hp)[0]
    return els


def icon_value(y, icon_img, src, pitch, count, color=GREY, x=None):
    """Small icon and a number, centred as one row (width assumes all digits shown)."""
    ds = fonts.digit_set(pitch, color)
    sp = max(2, round(pitch))
    w = icon_img.width + 8 + num_w(ds, count, sp)
    x0 = centered_x(w) if x is None else x
    ih = icon_img.height
    th = round(7 * pitch)
    return [Static(x0, y + (th - ih) // 2, icon_img), num(x0 + icon_img.width + 8, y, src, ds, count, False, sp)]


def digit_images(pitch, color, style="dot"):
    return fonts.digit_set(pitch, color, style)


def column_digit(x, y, src, imgs, part):
    """One digit of hour/minute as an image list: part 'tens' or 'ones'."""
    top = 24 if src == "hour" else 60
    if part == "tens":
        items = [(v, imgs[v // 10]) for v in range(0, top, 10)]
    else:
        items = [(v, imgs[v % 10]) for v in range(top)]
    return ImageList(x, y, src, items)


def vbar(w, h, color, track=TRACK):
    def make(f):
        L = Layer(w, h)
        L.rect(0, 0, w, h, fill=track, radius=w / 2)
        if f > 0:
            top = h - max(w, h * min(1, f))
            L.rect(0, top, w, h, fill=color, radius=w / 2)
        return L.done()
    return make


# ================================================================ reworked keepers

def f_dot():
    hw = fonts.digit_set(14, WHITE)
    mr = fonts.digit_set(14, RED)
    sm = fonts.digit_set(4, GREY)
    els = [background(lambda L: None)]
    x = centered_x(num_w(hw, 2, 14))
    els += [num(x, 62, "hour", hw, 2, True, 14), num(x, 176, "minute", mr, 2, True, 14)]
    els += date_row(298, sm, text("-", 4, GREY), 4)[0]
    els.append(weekday_list(338, 3, GREY))
    els += icon_value(390, icon_heart(20, RED), "heart", 3, 3, WHITE)

    def dots(f):
        L = Layer(150, 10)
        on = round(f * 10)
        for i in range(10):
            col = (RED if on <= 2 else WHITE) if i < on else TRACK
            L.circle(5 + i * 15, 5, 4.5, fill=col)
        return L.done()

    els.append(progress_list(31, 448, "battery", dots))
    return (Face("917000041", "Dot", els), "數字", "點陣大字，小時白、分鐘紅；日期、星期在中間，心率移到下方，最底是電量點。",
            [["白色大字", "小時"], ["紅色大字", "分鐘"], ["12-09", "月-日"], ["TUE", "星期"],
             ["♥ 紅心＋數字", "目前心率（次/分）"], ["底部 10 顆點", "電量，每顆 10%，剩 20% 以下變紅"]])


def f_binary():
    sm = fonts.digit_set(3.5, GREY)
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

    els = [background(lambda L: None)]
    els += date_row(52, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(84, 2.4, GREY))
    els.append(ImageList(16, 128, "hour", [(h, pair(h, on_h)) for h in range(24)]))
    els.append(ImageList(116, 128, "minute", [(m, pair(m, on_m)) for m in range(60)]))
    for i, w in enumerate(("8", "4", "2", "1")):
        els.append(Static(100, 128 + rows_y[i] + 9, text(w, 1.6, (90, 90, 90, 255))))
    els.append(Static(44, 300, text("H", 2, GREY)))
    els.append(Static(156, 300, text("M", 2, GREY)))
    tm = fonts.digit_set(5, LIGHT)
    els += time_row(334, tm, tm, text(":", 5, RED), 3, 4)[0]
    els += weather_block(394, 40, 4)
    return (Face("917000042", "Binary", els), "創意", "二進位時鐘：亮點加起來就是時間；下方是較大的數字時間和天氣。",
            [["白點兩欄", "小時的十位、個位"], ["紅點兩欄", "分鐘的十位、個位"],
             ["8 4 2 1", "每列代表的數值，亮的加起來就是那一位數"], ["10:08", "一般時間"], ["上方", "月-日與星期"],
             ["天氣圖示＋數字", "目前天氣與氣溫 °C"]])


def _ladder(face_id, name, with_weather):
    hh = fonts.digit_set(11, WHITE)
    mm = fonts.digit_set(5, RED)
    sm = fonts.digit_set(3.5, GREY)
    top, pitch = 60, 6.7

    def rungs(m):
        L = Layer(44, 410)
        for i in range(60):
            y = (59 - i) * pitch + 2  # minute 0 at the bottom, climbing up
            w = 44 if i % 5 == 0 else 30
            col = (RED if i % 5 == 0 else WHITE) if i <= m else (34, 34, 34, 255)
            L.rect(44 - w, y, 44, y + 3, fill=col, radius=1.5)
        return L.done()

    els = [background(lambda L: None)]
    els.append(ImageList(152, top, "minute", [(m, rungs(m)) for m in range(60)]))
    els.append(num(18, 104, "hour", hh, 2, True, 8))
    els.append(num(20, 196, "minute", mm, 2, True, 5))
    els.append(weekday_list(252, 2.6, GREY, x=20))
    els += date_row(280, sm, text("-", 3.5, GREY), 3, x=20)[0]
    legend = [["右邊階梯", "分鐘：從右下往上爬，亮到第幾階就是第幾分，紅色長階是每 5 分鐘"], ["白色大字", "小時"],
              ["紅色小字", "分鐘"], ["TUE / 12-09", "星期與月-日"]]
    if with_weather:
        els.append(weather_list(20, 338, 40))
        els += temp_row(20, 388, 4)[0]
        legend.append(["天氣圖示＋數字", "目前天氣與氣溫 °C"])
    els += icon_value(436, icon_bolt(16, GREY), "battery", 3.5, 3, GREY, x=20)
    legend.append(["⚡", "電量 %"])
    desc = "右邊 60 階梯從下往上，每分鐘亮一階；左邊大字小時。" + ("加上天氣。" if with_weather else "")
    return Face(face_id, name, els), "創意", desc, legend


def f_ladder():
    return _ladder("917000043", "Ladder", False)


def f_ladder_sky():
    return _ladder("917000044", "LadderSky", True)


def f_infohub():
    hh = fonts.digit_set(11, RED)
    mm = fonts.digit_set(11, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    els = [background(lambda L: None)]
    els += date_row(46, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(78, 2.6, GREY))
    x = centered_x(num_w(hh, 2, 11))
    els += [num(x, 106, "hour", hh, 2, True, 11), num(x, 194, "minute", mm, 2, True, 11)]
    els.append(ring_list(62, 324, "calorie_progress", 28, 6, RED, TRACK))
    els.append(Static(53, 314, icon_flame(18, RED)))
    els.append(label("KCAL", 44, 366))
    els.append(ring_list(150, 324, "step_progress", 28, 6, WHITE, TRACK))
    els.append(Static(141, 315, icon_steps(18, WHITE)))
    els.append(label("GOAL", 132, 366))
    els += weather_block(400, 40, 4)
    return (Face("917000045", "InfoHub", els), "多功能", "上方日期與星期，大字時間；卡路里環、步數目標環和天氣。",
            [["12-09", "月-日"], ["TUE", "星期"], ["紅色大字", "小時"], ["白色大字", "分鐘"],
             ["火焰紅環 KCAL", "卡路里目標進度"], ["腳印白環 GOAL", "步數目標進度"], ["天氣圖示＋數字", "目前天氣與氣溫 °C"]])


# ================================================================ new: digital

def f_pixel():
    big = fonts.digit_set(12, WHITE, "square")
    sm = fonts.digit_set(3.5, GREY, "square")
    x = centered_x(num_w(big, 2, 12))
    els = [background(lambda L: L.rect(x, 254, W - x, 260, fill=RED, radius=3))]
    els += [num(x, 82, "hour", big, 2, True, 12), num(x, 278, "minute", big, 2, True, 12)]
    els += date_row(400, sm, text("-", 3.5, GREY, "square"), 3)[0]
    el, w = words_list(0, 432, "weekday", ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"], range(7), 2.6, GREY,
                       "square")
    el.x = centered_x(w)
    els.append(el)
    return (Face("917000046", "Pixel", els), "數字", "方塊像素大字，上小時下分鐘，中間一條紅線。",
            [["上排大字", "小時"], ["下排大字", "分鐘"], ["紅線", "裝飾（沒有功能）"], ["12-09", "月-日"], ["TUE", "星期"]])


def f_block():
    hr = fonts.digit_set(18, RED, "block")
    mn = fonts.digit_set(18, WHITE, "block")
    sm = fonts.digit_set(3.5, GREY)
    x = centered_x(num_w(hr, 2, 12))
    els = [background(lambda L: None)]
    els += [num(x, 70, "hour", hr, 2, True, 12), num(x, 180, "minute", mn, 2, True, 12)]
    els.append(progress_list(centered_x(170), 300, "step_progress", hbar(170, 10, WHITE)))
    els.append(label("STEP GOAL", 22, 318))
    els += date_row(362, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(396, 2.6, GREY))
    els += icon_value(430, icon_bolt(16, GREY), "battery", 3.5, 3)
    return (Face("917000047", "Block", els), "數字", "粗方塊數字，紅色小時、白色分鐘，下面步數目標條。",
            [["紅色粗字", "小時"], ["白色粗字", "分鐘"], ["白條 STEP GOAL", "步數目標進度"], ["12-09 / TUE", "月-日與星期"],
             ["⚡", "電量 %"]])


def f_column():
    wd = digit_images(9, WHITE)
    rd = digit_images(9, RED)
    sm = fonts.digit_set(3.5, GREY)
    x = centered_x(wd[0].width)
    ys = [56, 130, 214, 288]
    els = [background(lambda L: L.line(x - 10, 202, x + wd[0].width + 10, 202, RED, 3))]
    els.append(column_digit(x, ys[0], "hour", wd, "tens"))
    els.append(column_digit(x, ys[1], "hour", wd, "ones"))
    els.append(column_digit(x, ys[2], "minute", rd, "tens"))
    els.append(column_digit(x, ys[3], "minute", rd, "ones"))
    els += date_row(376, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(408, 2.6, GREY))
    els += icon_value(440, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face("917000048", "Column", els), "數字", "四個數字直直排下來：上兩個白色是小時，下兩個紅色是分鐘。",
            [["上面兩個白字", "小時（十位、個位）"], ["下面兩個紅字", "分鐘（十位、個位）"], ["紅線", "分隔（沒有功能）"],
             ["12-09 / TUE", "月-日與星期"], ["⚡", "電量 %"]])


def f_redseg():
    dg = seg_digits(54, 96, 10, RED, DIM_RED)
    sm = fonts.digit_set(3.5, GREY)
    x = centered_x(num_w(dg, 2, 14))
    els = [background(lambda L: None)]
    els += [num(x, 72, "hour", dg, 2, True, 14), num(x, 186, "minute", dg, 2, True, 14)]
    els += date_row(312, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(344, 2.6, GREY))
    els += icon_value(386, icon_steps(16, GREY), "steps", 3.5, 5)
    els += icon_value(426, icon_bolt(16, GREY), "battery", 3.5, 3)
    return (Face("917000049", "RedSeg", els), "數字", "紅色七段顯示器數字，暗紅底段像老式電子鐘。",
            [["上排紅字", "小時"], ["下排紅字", "分鐘"], ["暗紅格子", "沒亮的筆畫（裝飾）"], ["12-09 / TUE", "月-日與星期"],
             ["腳印", "今日步數"], ["⚡", "電量 %"]])


def f_mini():
    tm = fonts.digit_set(5, WHITE)
    els = [background(lambda L: L.circle(W / 2, 300, 4, fill=RED))]
    els += time_row(234, tm, tm, text(":", 5, RED), 3, 4)[0]
    el, w = words_list(0, 322, "weekday", ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"], range(7), 2, FAINT)
    el.x = centered_x(w)
    els.append(el)
    return (Face("917000050", "Mini", els), "數字", "極簡：螢幕正中間一行小時間，一個紅點和星期。",
            [["10:08", "時間"], ["紅點", "裝飾（沒有功能）"], ["TUE", "星期"]])


# ================================================================ new: analog

def f_marker():
    cx, cy = W / 2, 250

    def bg(L):
        for i in range(12):
            x, y, dx, dy = stadium_point(cx, cy, i * 30, 16, 52)
            L.circle(x - dx * 6, y - dy * 6, 7 if i % 3 == 0 else 4, fill=RED if i == 0 else (WHITE if i % 3 == 0 else GREY))

    sm = fonts.digit_set(3.5, WHITE)
    els = [background(bg)]
    els.append(weekday_list(178, 2.6, GREY))
    els.append(Static(centered_x(50), 304, _box(50, 36)))
    els.append(num(centered_x(num_w(sm, 2, 3)), 312, "day", sm, 2, True, 3))
    els += hands(cx, cy, 200, 52, 9, WHITE, 86, 5, RED, tail=12)
    els.append(Static(round(cx - 7), round(cy - 7), _dot(14, WHITE)))
    els.append(Static(round(cx - 3), round(cy - 3), _dot(6, RED)))
    return (Face("917000051", "Marker", els), "指針", "指針錶，12 個點沿著螢幕邊緣排，紅點是 12 點。",
            [["白色短針", "時針（每小時跳一格）"], ["紅色長針", "分針"], ["外圈點", "時刻：紅點 12 點，大白點 3/6/9 點"],
             ["TUE", "星期"], ["框裡數字", "日期（幾號）"]])


def f_duo():
    cx, cy = W / 2, 168

    def bg(L):
        for i in range(12):
            x0, y0 = polar(cx, cy, 74, i * 30)
            x1, y1 = polar(cx, cy, 84, i * 30)
            L.line(x0, y0, x1, y1, RED if i == 0 else (WHITE if i % 3 == 0 else GREY), 3 if i % 3 == 0 else 2)
        L.line(30, 278, W - 30, 278, TRACK, 1, False)

    tm = fonts.digit_set(5, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    els = [background(bg)]
    els += hands(cx, cy, 170, 44, 8, WHITE, 66, 4, RED, tail=8)
    els.append(Static(round(cx - 6), round(cy - 6), _dot(12, WHITE)))
    els += time_row(300, tm, tm, text(":", 5, RED), 3, 4)[0]
    els += date_row(354, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(386, 2.6, GREY))
    els += icon_value(424, icon_heart(16, RED), "heart", 3.5, 3)
    return (Face("917000052", "Duo", els), "指針", "上半指針、下半數字，兩種一起看。",
            [["白色短針", "時針"], ["紅色長針", "分針"], ["刻度", "時刻，紅色是 12 點"], ["10:08", "數字時間"],
             ["12-09 / TUE", "月-日與星期"], ["♥", "心率"]])


def _box(w, h):
    L = Layer(w, h)
    L.rect(0, 0, w, h, outline=GREY, width=1.5, radius=6)
    return L.done()


# ================================================================ new: creative

def f_calendar():
    day = fonts.digit_set(14, WHITE)
    tm = fonts.digit_set(6, LIGHT)
    sm = fonts.digit_set(3.5, GREY)
    els = [background(lambda L: L.line(40, 282, W - 40, 282, TRACK, 1, False))]
    els.append(weekday_list(64, 5, RED))
    els.append(num(centered_x(num_w(day, 2, 14)), 120, "day", day, 2, True, 14))
    el, w = words_list(0, 236, "month", MONTHS, range(1, 13), 3, GREY)
    el.x = centered_x(w)
    els.append(el)
    els += time_row(306, tm, tm, text(":", 6, RED), 4, 4)[0]
    els += icon_value(388, icon_steps(16, GREY), "steps", 3.5, 5)
    els += icon_value(426, icon_bolt(16, GREY), "battery", 3.5, 3)
    return (Face("917000053", "Calendar", els), "創意", "像日曆：紅色星期、超大日期、月份，下面才是時間。",
            [["紅字", "星期"], ["白色大數字", "日期（幾號）"], ["DEC", "月份"], ["10:08", "時間"], ["腳印", "今日步數"],
             ["⚡", "電量 %"]])


def f_halo():
    hh = fonts.digit_set(10, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    size, r = 196, 88
    els = [background(lambda L: None)]
    els.append(ImageList(centered_x(size), 152 - 0, "minute",
                         [(m, ring(size, r, 8, m / 60, RED, TRACK)) for m in range(60)]))
    els.append(num(centered_x(num_w(hh, 2, 8)), 215, "hour", hh, 2, True, 8))
    els += date_row(372, sm, text("-", 3.5, GREY), 3)[0]
    els += weather_block(410, 36, 3.5)
    els.append(weekday_list(110, 2.6, GREY))
    return (Face("917000054", "Halo", els), "創意", "紅色光環繞一圈是一小時，中間大字是小時。",
            [["紅色光環", "分鐘：繞滿一圈是 60 分"], ["中間大字", "小時"], ["TUE", "星期"], ["12-09", "月-日"],
             ["天氣圖示＋數字", "目前天氣與氣溫 °C"]])


def f_comet():
    cx, cy = W / 2, 260
    pts = [stadium_point(cx, cy, i * 6, 12, 52) for i in range(60)]

    def bg(L):
        for i, (x, y, dx, dy) in enumerate(pts):
            L.circle(x - dx * 4, y - dy * 4, 2 if i % 5 else 3, fill=FAINT)

    def frame(m):
        L = Layer(W, H)
        for k in range(4):
            i = (m - k) % 60
            x, y, dx, dy = pts[i]
            L.circle(x - dx * 4, y - dy * 4, 7 - k * 1.5, fill=RED if k == 0 else (120 - k * 25, 20, 24, 255))
        return L.done()

    hh = fonts.digit_set(13, WHITE)
    mm = fonts.digit_set(4.5, RED)
    sm = fonts.digit_set(3.5, GREY)
    els = [background(bg)]
    els.append(ImageList(0, 0, "minute", [(m, frame(m)) for m in range(60)]))
    els.append(num(centered_x(num_w(hh, 2, 10)), 170, "hour", hh, 2, True, 10))
    els.append(num(centered_x(num_w(mm, 2, 4)), 280, "minute", mm, 2, True, 4))
    els += date_row(340, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(372, 2.6, GREY))
    return (Face("917000055", "Comet", els), "創意", "一顆紅色彗星沿著螢幕邊緣跑，一分鐘走一格，繞一圈是一小時。",
            [["紅色彗星", "分鐘位置（最上面是 00 分，順時針）"], ["外圈小點", "60 分鐘刻度"], ["白色大字", "小時"],
             ["紅色小字", "分鐘"], ["12-09 / TUE", "月-日與星期"]])


def f_sixty():
    hh = fonts.digit_set(8, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    pitch = 24

    def row_img(r, lit):
        L = Layer(6 * pitch, pitch)
        for c in range(6):
            i = r * 6 + c
            col = (RED if i % 5 == 4 else WHITE) if c < lit else OFF
            L.circle(c * pitch + pitch / 2, pitch / 2, 8, fill=col)
        return L.done()

    def grid_rows(x, y):
        # one image list per row (7 states each) instead of 60 full grids
        out = []
        for r in range(10):
            items = [(0, row_img(r, 0))] if r > 0 else []
            items += [(r * 6 + c, row_img(r, c + 1)) for c in range(6)]
            out.append(ImageList(x, y + r * pitch, "minute", items))
        return out

    tm_x = centered_x(num_w(hh, 2, 6))
    els = [background(lambda L: None)]
    els.append(num(tm_x, 52, "hour", hh, 2, True, 6))
    els += grid_rows(centered_x(6 * pitch), 132)
    els += date_row(392, sm, text("-", 3.5, GREY), 3)[0]
    els += icon_value(430, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face("917000056", "Sixty", els), "創意", "60 顆點一分鐘亮一顆，上面大字是小時。",
            [["白色大字", "小時"], ["點陣", "分鐘：由左上往右下，亮幾顆就是第幾分（從 0 分算第 1 顆）"],
             ["紅點", "每 5 分鐘"], ["12-09", "月-日"], ["⚡", "電量 %"]])


# ================================================================ new: health

def f_triple():
    tm = fonts.digit_set(6, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    cx, cy = W / 2, 176
    els = [background(lambda L: None)]
    els.append(ring_list(cx, cy, "step_progress", 84, 10, WHITE, TRACK))
    els.append(ring_list(cx, cy, "calorie_progress", 66, 10, RED, TRACK))
    els.append(ring_list(cx, cy, "battery", 48, 10, GREY, TRACK))
    els.append(Static(round(cx - 12), round(cy - 12), icon_heart(24, RED)))
    els += time_row(290, tm, tm, text(":", 6, RED), 4, 4)[0]
    els.append(weekday_list(350, 2.6, GREY))
    els += icon_value(384, icon_steps(16, WHITE), "steps", 3.5, 5)
    els += icon_value(420, icon_flame(16, RED), "calories", 3.5, 4)
    return (Face("917000057", "Triple", els), "健康", "三圈同心環：外圈步數、中圈卡路里、內圈電量。",
            [["外圈白環", "步數目標進度"], ["中圈紅環", "卡路里目標進度"], ["內圈灰環", "電量"], ["中間紅心", "裝飾（沒有功能）"],
             ["10:08", "時間"], ["TUE", "星期"], ["腳印", "今日步數"], ["火焰", "今日卡路里"]])


def f_bars():
    tm = fonts.digit_set(6, WHITE)
    v = fonts.digit_set(3, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    els = [background(lambda L: None)]
    els += time_row(66, tm, tm, text(":", 6, RED), 4, 4)[0]
    els += date_row(130, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(160, 2.6, GREY))
    rows = [("STEP", "steps", 5, "step_progress", WHITE), ("KCAL", "calories", 4, "calorie_progress", RED),
            ("BATT", "battery", 3, "battery", GREY)]
    for i, (name, src, n, prog, col) in enumerate(rows):
        y = 214 + i * 78
        els.append(label(name, 22, y))
        els.append(num(190 - num_w(v, n, 2), y - 2, src, v, n, False, 2))
        els.append(progress_list(21, y + 26, prog, hbar(170, 12, col)))
    return (Face("917000058", "Bars", els), "健康", "三條進度條：步數、卡路里、電量，各自帶數字。",
            [["10:08", "時間"], ["12-09 / TUE", "月-日與星期"], ["STEP 白條", "今日步數與步數目標進度"],
             ["KCAL 紅條", "今日卡路里與卡路里目標進度"], ["BATT 灰條", "電量 %"]])


def f_heart():
    bpm = fonts.digit_set(9, WHITE)
    tm = fonts.digit_set(4.5, LIGHT)
    els = [background(lambda L: None)]
    els += time_row(56, tm, tm, text(":", 4.5, RED), 3, 4)[0]
    els.append(Static(centered_x(84), 112, icon_heart(84, RED)))
    els.append(num(centered_x(num_w(bpm, 3, 8)), 222, "heart", bpm, 3, False, 8))
    els.append(label_c("BPM", 296, GREY, 2.4))
    els += icon_value(346, icon_steps(16, GREY), "steps", 3.5, 5)
    els += icon_value(382, icon_flame(16, ORANGE), "calories", 3.5, 4)
    els.append(weekday_list(424, 2.6, GREY))
    return (Face("917000059", "Heart", els), "健康", "心率當主角：大紅心和大數字。",
            [["10:08", "時間"], ["大紅心", "裝飾（沒有功能）"], ["大數字 BPM", "心率（次/分）"], ["腳印", "今日步數"],
             ["火焰", "今日卡路里"], ["TUE", "星期"]])


def f_stride():
    tm = fonts.digit_set(6, WHITE)
    st = fonts.digit_set(6, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    els = [background(lambda L: None)]
    els += time_row(62, tm, tm, text(":", 6, RED), 4, 4)[0]
    els += date_row(126, sm, text("-", 3.5, GREY), 3)[0]
    els.append(Static(centered_x(36), 184, icon_steps(36, RED)))
    els.append(num(centered_x(num_w(st, 5, 3)), 238, "steps", st, 5, False, 3))
    els.append(progress_list(centered_x(170), 300, "step_progress", hbar(170, 10, RED)))
    els.append(label_c("STEP GOAL", 318, GREY, 2))
    els += icon_value(362, icon_flame(16, ORANGE), "calories", 3.5, 4)
    els += icon_value(398, icon_heart(16, RED), "heart", 3.5, 3)
    els.append(weekday_list(434, 2.6, GREY))
    return (Face("917000060", "Stride", els), "健康", "步數當主角：大數字和步數目標條。",
            [["10:08", "時間"], ["12-09", "月-日"], ["大數字", "今日步數"], ["紅條 STEP GOAL", "步數目標進度"],
             ["火焰", "今日卡路里"], ["♥", "心率"], ["TUE", "星期"]])


def f_pillars():
    hh = fonts.digit_set(9, WHITE)
    mm = fonts.digit_set(9, RED)
    sm = fonts.digit_set(3.5, GREY)
    els = [background(lambda L: None)]
    els.append(progress_list(20, 84, "step_progress", vbar(12, 352, WHITE)))
    els.append(progress_list(180, 84, "battery", vbar(12, 352, RED)))
    x = centered_x(num_w(hh, 2, 8))
    els += [num(x, 110, "hour", hh, 2, True, 8), num(x, 196, "minute", mm, 2, True, 8)]
    els += date_row(290, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(322, 2.6, GREY))
    els += icon_value(368, icon_steps(14, GREY), "steps", 3, 5)
    els += icon_value(400, icon_bolt(14, GREY), "battery", 3, 3)
    return (Face("917000061", "Pillars", els), "健康", "左右兩根柱子：左邊步數目標、右邊電量，由下往上長。",
            [["左邊白柱", "步數目標進度"], ["右邊紅柱", "電量"], ["白色大字", "小時"], ["紅色大字", "分鐘"],
             ["12-09 / TUE", "月-日與星期"], ["腳印", "今日步數"], ["⚡", "電量 %"]])


# ================================================================ new: multi / weather

def f_cards():
    tm = fonts.digit_set(6, WHITE)
    v = fonts.digit_set(3.2, WHITE)
    sm = fonts.digit_set(3.5, GREY)
    boxes = [(14, 150), (110, 150), (14, 272), (110, 272)]

    def bg(L):
        for x, y in boxes:
            L.rect(x, y, x + 88, y + 112, fill=CARD, radius=16)

    els = [background(bg)]
    els += time_row(64, tm, tm, text(":", 6, RED), 4, 4)[0]
    items = [(icon_steps(22, WHITE), "steps", 5, "STEP"), (icon_heart(22, RED), "heart", 3, "BPM"),
             (icon_flame(22, ORANGE), "calories", 4, "KCAL"), (None, "temperature", 2, "TEMP")]
    for (x, y), (ic, src, n, name) in zip(boxes, items):
        if ic is None:
            els.append(weather_list(x + 30, y + 12, 28))
            els += temp_row(x + 26, y + 52, 3.2)[0]
        else:
            els.append(Static(x + 33, y + 14, ic))
            els.append(num(x + 44 - num_w(v, n, 2) // 2, y + 52, src, v, n, False, 2))
        els.append(Static(x + 44 - text(name, 2, GREY).width // 2, y + 88, text(name, 2, GREY)))
    els += date_row(406, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(438, 2.6, GREY))
    return (Face("917000062", "Cards", els), "多功能", "四張小卡：步數、心率、卡路里、天氣。",
            [["10:08", "時間"], ["STEP", "今日步數"], ["BPM", "心率"], ["KCAL", "今日卡路里"], ["TEMP", "目前天氣與氣溫 °C"],
             ["12-09 / TUE", "月-日與星期"]])


def f_charge():
    tm = fonts.digit_set(5, WHITE)
    pc = fonts.digit_set(6, WHITE)
    sm = fonts.digit_set(3.5, GREY)

    def batt(f):
        w, h = 84, 170
        L = Layer(w, h + 12)
        L.rect(w * 0.32, 0, w * 0.68, 14, fill=GREY, radius=4)
        L.rect(0, 12, w, h + 12, outline=WHITE, width=4, radius=16)
        if f > 0:
            top = 12 + 8 + (h - 16) * (1 - f)
            L.rect(8, top, w - 8, h + 4, fill=RED if f <= 0.2 else WHITE, radius=10)
        return L.done()

    els = [background(lambda L: None)]
    els += time_row(58, tm, tm, text(":", 5, RED), 3, 4)[0]
    els.append(progress_list(centered_x(84), 116, "battery", batt))
    els.append(num(centered_x(num_w(pc, 3, 4)), 316, "battery", pc, 3, False, 4))
    els.append(label_c("BATTERY %", 366, GREY, 2))
    els += date_row(402, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(434, 2.6, GREY))
    return (Face("917000063", "Charge", els), "多功能", "電量當主角：大電池圖和百分比，剩 20% 以下變紅。",
            [["10:08", "時間"], ["電池圖", "電量，剩 20% 以下變紅"], ["大數字", "電量 %"], ["12-09 / TUE", "月-日與星期"]])


def f_lcd():
    seg = seg_digits(34, 62, 7, WHITE, (40, 40, 40, 255))
    v = fonts.digit_set(3, WHITE)

    def bg(L):
        L.rect(14, 74, W - 14, 446, fill=CARD, radius=22)
        L.line(30, 196, W - 30, 196, TRACK, 1, False)

    els = [background(bg)]
    tw = num_w(seg, 2, 6)
    colon = Layer(8, 62)
    colon.circle(4, 20, 4, fill=RED)
    colon.circle(4, 42, 4, fill=RED)
    x0 = centered_x(tw * 2 + 20)
    els += [num(x0, 104, "hour", seg, 2, True, 6), Static(x0 + tw + 6, 104, colon.done()),
            num(x0 + tw + 20, 104, "minute", seg, 2, True, 6)]
    rows = [(icon_steps(16, WHITE), "steps", 5), (icon_heart(16, RED), "heart", 3),
            (icon_flame(16, ORANGE), "calories", 4), (icon_bolt(16, WHITE), "battery", 3)]
    for i, (ic, src, n) in enumerate(rows):
        y = 214 + i * 38
        els.append(Static(34, y + 2, ic))
        els.append(num(178 - num_w(v, n, 2), y, src, v, n, False, 2))
    els.append(weather_list(34, 372, 36))
    els += temp_row(120, 380, 3.5)[0]
    els.append(weekday_list(454, 2.4, FAINT))
    return (Face("917000064", "LCD", els), "多功能", "像液晶面板：七段數字時間，下面一排排步數、心率、卡路里、電量和天氣。",
            [["七段數字", "時間"], ["腳印", "今日步數"], ["♥", "心率"], ["火焰", "今日卡路里"], ["⚡", "電量 %"],
             ["天氣圖示＋數字", "目前天氣與氣溫 °C"], ["最下方", "星期"]])


def f_forecast():
    big = fonts.digit_set(9, WHITE)
    tm = fonts.digit_set(5, LIGHT)
    sm = fonts.digit_set(3.5, GREY)
    els = [background(lambda L: None)]
    els.append(weather_list(centered_x(110), 60, 110))
    tw = num_w(big, 2, 8)
    deg = _degree(18, 4, WHITE)
    x0 = centered_x(tw + 6 + deg.width)
    els += [num(x0, 190, "temperature", big, 2, False, 8), Static(x0 + tw + 6, 190, deg)]
    els += time_row(292, tm, tm, text(":", 5, RED), 3, 4)[0]
    els += date_row(352, sm, text("-", 3.5, GREY), 3)[0]
    els.append(weekday_list(384, 2.6, GREY))
    els += icon_value(424, icon_heart(16, RED), "heart", 3.5, 3)
    return (Face("917000065", "Forecast", els), "天氣", "天氣當主角：大天氣圖示和大氣溫，手機每小時更新。",
            [["天氣圖示", "目前天氣"], ["大數字", "氣溫 °C"], ["10:08", "時間"], ["12-09 / TUE", "月-日與星期"], ["♥", "心率"]])


ALL = [f_dot, f_pixel, f_block, f_column, f_redseg, f_mini,
       f_marker, f_duo,
       f_binary, f_ladder, f_ladder_sky, f_calendar, f_halo, f_comet, f_sixty,
       f_triple, f_bars, f_heart, f_stride, f_pillars,
       f_infohub, f_cards, f_charge, f_lcd,
       f_forecast]
