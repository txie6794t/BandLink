"""The 20 BandLink watchfaces (212x520, Band 10/11 layout). All artwork is drawn here.

Each builder returns (Face, category, Chinese description). Only static images, number widgets
and image lists are used (the parts band10-toolkit reports as working on real hardware).
Analog hands are image lists: the minute hand moves every minute, the hour hand every hour.
"""
from __future__ import annotations

from PIL import Image

import fonts
from draw import (BLACK, CARD, CLEAR, CORNER, DARK, DIM, GREY, H, LIGHT, ORANGE, RED, TRACK, W, WEATHER_STEPS,
                  WHITE, Layer, stadium_ticks, battery_shape, hand, icon_bolt, icon_flame, icon_heart, icon_steps, polar,
                  ring, weather_icon)
from xface import Face, ImageList, Number, Static

WEEKDAYS = ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"]
MONTHS = ["JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"]

SAMPLE = {"hour": 10, "minute": 8, "day": 9, "month": 12, "weekday": 2, "battery": 80, "steps": 6240,
          "heart": 68, "calories": 156, "step_progress": 62, "calorie_progress": 39, "temperature": 25,
          "temp_max": 28, "temp_min": 19, "sunrise_hour": 6, "sunset_hour": 17, "weather": 1, "stand": 6, "stress": 32}


# ---------------------------------------------------------------- building blocks

def text(s, pitch, color, style="dot", dim=None):
    return fonts.render(s, pitch, color, style, dim)


def centered_x(w):
    return round((W - w) / 2)


def num(x, y, src, ds, count, lz=False, spacing=0):
    return Number(x, y, src, ds, count, leading_zero=lz, spacing=spacing)


def num_w(ds, count, spacing=0):
    return ds[0].width * count + spacing * (count - 1)


def time_row(y, ds_h, ds_m, colon, spacing, gap, x=None):
    """HH : MM on one line, returns elements and total width."""
    hw = num_w(ds_h, 2, spacing)
    total = hw + gap + colon.width + gap + num_w(ds_m, 2, spacing)
    x0 = centered_x(total) if x is None else x
    cy = y + (ds_h[0].height - colon.height) // 2
    return [num(x0, y, "hour", ds_h, 2, True, spacing),
            Static(x0 + hw + gap, cy, colon),
            num(x0 + hw + gap + colon.width + gap, y, "minute", ds_m, 2, True, spacing)], total


def date_row(y, ds, dash, gap, x=None):
    w = num_w(ds, 2, gap)
    total = w + gap + dash.width + gap + w
    x0 = centered_x(total) if x is None else x
    return [num(x0, y, "month", ds, 2, True, gap),
            Static(x0 + w + gap, y + (ds[0].height - dash.height) // 2, dash),
            num(x0 + w + gap + dash.width + gap, y, "day", ds, 2, True, gap)], total


def words_list(x, y, src, words, values, pitch, color, style="dot"):
    width = max(fonts.text_cols(w) for w in words)
    imgs = [fonts.render(w, pitch, color, style, width_cols=width) for w in words]
    return ImageList(x, y, src, list(zip(values, imgs))), imgs[0].width


def weekday_list(y, pitch, color, x=None):
    el, w = words_list(0, y, "weekday", WEEKDAYS, range(7), pitch, color)
    el.x = centered_x(w) if x is None else x
    return el


def month_list(x, y, pitch, color):
    return words_list(x, y, "month", MONTHS, range(1, 13), pitch, color)[0]


def progress_list(x, y, src, make, steps=10):
    vals = [round(i * 100 / steps) for i in range(steps + 1)]
    return ImageList(x, y, src, [(v, make(v / 100)) for v in vals])


def ring_list(cx, cy, src, r, width, color, track=TRACK, steps=20):
    size = int(2 * (r + width / 2) + 4)
    el = progress_list(0, 0, src, lambda f: ring(size, r, width, f, color, track), steps)
    el.x, el.y = round(cx - size / 2), round(cy - size / 2)
    return el


def hands(cx, cy, size, hour_len, hour_w, hour_col, min_len, min_w, min_col, tail=0):
    x, y = round(cx - size / 2), round(cy - size / 2)
    hours = ImageList(x, y, "hour", [(h, hand(size, (h % 12) * 30, hour_len, hour_w, hour_col, tail))
                                     for h in range(24)])
    mins = ImageList(x, y, "minute", [(m, hand(size, m * 6, min_len, min_w, min_col, tail)) for m in range(60)])
    return [hours, mins]


def background(draw_fn) -> Static:
    L = Layer(W, H, BLACK)
    draw_fn(L)
    return Static(0, 0, L.done())


def weather_list(x, y, size, color=WHITE, accent=ORANGE):
    cache = {}
    items = []
    for v, kind in WEATHER_STEPS:
        if kind not in cache:
            cache[kind] = weather_icon(kind, size, color, accent)
        items.append((v, cache[kind]))
    return ImageList(x, y, "weather", items)


def label(s, x, y, color=GREY, pitch=2):
    return Static(x, y, text(s, pitch, color))


def label_c(s, y, color=GREY, pitch=2):
    img = text(s, pitch, color)
    return Static(centered_x(img.width), y, img)


# ---------------------------------------------------------------- digital

def f_dot():
    hw = fonts.digit_set(14, WHITE)
    mr = fonts.digit_set(14, RED)
    sm = fonts.digit_set(4, GREY)
    hr = fonts.digit_set(3, WHITE)
    els = [background(lambda L: None)]
    els.append(Static(70, 46, icon_heart(18, RED)))
    els.append(num(96, 46, "heart", hr, 3, False, 3))
    x = centered_x(num_w(hw, 2, 14))
    els += [num(x, 92, "hour", hw, 2, True, 14), num(x, 210, "minute", mr, 2, True, 14)]
    els += date_row(338, sm, text("-", 4, GREY), 4)[0]
    els.append(weekday_list(378, 3, GREY))

    def dots(f):
        L = Layer(150, 10)
        on = round(f * 10)
        for i in range(10):
            col = (RED if on <= 2 else WHITE) if i < on else TRACK
            L.circle(5 + i * 15, 5, 4.5, fill=col)
        return L.done()

    els.append(progress_list(31, 450, "battery", dots))
    return (Face("917000001", "Dot", els), "數字", "點陣大字，小時白、分鐘紅，上方心率、下方日期與電量點。",
            [["♥ 紅心＋數字", "目前心率（次/分）"], ["白色大字", "小時"], ["紅色大字", "分鐘"],
             ["12-09", "月-日"], ["TUE", "星期"], ["底部 10 顆點", "電量，每顆 10%，剩 20% 以下變紅"]])


def f_mono():
    ds = fonts.digit_set(13, WHITE, "square", DIM)
    sm = fonts.digit_set(4, GREY)
    els = [background(lambda L: None)]
    x = centered_x(num_w(ds, 2, 13))
    els += [num(x, 72, "hour", ds, 2, True, 13), num(x, 188, "minute", ds, 2, True, 13)]
    els += date_row(318, sm, text("-", 4, GREY), 4)[0]

    def bar(f):
        L = Layer(120, 4)
        L.rect(0, 0, 120, 4, fill=TRACK, radius=2)
        if f > 0:
            L.rect(0, 0, max(4, 120 * f), 4, fill=RED if f <= 0.2 else WHITE, radius=2)
        return L.done()

    els.append(progress_list(46, 432, "battery", bar))
    els.append(label_c("BATT", 446, GREY, 2))
    return Face("917000002", "Mono", els), "數字", "方格像素數字，暗格微亮像 LED 看板，一條細電量條。"


def f_block():
    hh = fonts.digit_set(15, ORANGE, "block")
    mm = fonts.digit_set(15, LIGHT, "block")
    day = fonts.digit_set(3, WHITE)

    def bg(L):
        L.circle(106, 362, 22, fill=RED)

    els = [background(bg)]
    x = centered_x(num_w(hh, 2, 10))
    els += [num(x, 104, "hour", hh, 2, True, 10), num(x, 196, "minute", mm, 2, True, 10)]
    els.append(weekday_list(300, 4, RED))
    els.append(num(centered_x(num_w(day, 2, 3)), 352, "day", day, 2, True, 3))
    st = fonts.digit_set(3, GREY)
    els.append(Static(centered_x(18), 418, icon_steps(18, GREY)))
    els.append(num(centered_x(num_w(st, 5, 3)), 444, "steps", st, 5, False, 3))
    return Face("917000003", "Block", els), "數字", "粗方塊數字，橘紅小時、淺灰分鐘，紅圓圈裡是日期。"


def f_split():
    hh = fonts.digit_set(16, BLACK, "block")
    mm = fonts.digit_set(16, WHITE, "block")
    sm = fonts.digit_set(3, BLACK)

    def bg(L):
        L.rect(0, 0, W, 258, fill=RED)

    els = [background(bg)]
    x = centered_x(num_w(hh, 2, 12))
    els += [num(x, 140, "hour", hh, 2, True, 12), num(x, 290, "minute", mm, 2, True, 12)]
    els += date_row(84, sm, text("-", 3, BLACK), 3)[0]
    bw = fonts.digit_set(3, GREY)
    els.append(label("BAT", 70, 432))
    els.append(num(110, 430, "battery", bw, 3, False, 3))
    return Face("917000004", "Split", els), "數字", "上半紅、下半黑，小時和分鐘各佔一半。"


def f_minimal():
    hh = fonts.digit_set(9, WHITE)
    mm = fonts.digit_set(9, GREY)
    sm = fonts.digit_set(3, GREY)
    els = [background(lambda L: L.rect(86, 296, 126, 298, fill=RED))]
    els += date_row(60, sm, text("-", 3, GREY), 3)[0]
    x = centered_x(num_w(hh, 2, 9))
    els += [num(x, 110, "hour", hh, 2, True, 9), num(x, 210, "minute", mm, 2, True, 9)]
    els.append(weekday_list(316, 2, GREY))
    bt = fonts.digit_set(2.4, GREY)
    els.append(num(centered_x(num_w(bt, 3, 2)), 440, "battery", bt, 3, False, 2))
    els.append(label_c("BATT", 462, (90, 90, 90, 255)))
    return (Face("917000005", "Minimal", els), "數字", "安靜的大字時間，一條紅線分開，上面日期、下面電量。",
            [["12-09", "月-日"], ["白色", "小時"], ["灰色", "分鐘"], ["紅線下", "星期"], ["底部數字", "電量 %"]])


def f_terminal():
    v = fonts.digit_set(3, WHITE, "square")
    dash = text("-", 3, WHITE, "square")
    colon = text(":", 3, RED, "square")
    rows = ["TIME", "DATE", "STEP", "BPM", "KCAL", "STND", "BATT"]
    y0, dy, vx = 96, 52, 100

    def bg(L):
        L.rect(22, 50, 34, 66, fill=RED)
        L.line(22, 460, 190, 460, TRACK, 1, False)

    els = [background(bg)]
    els.append(Static(42, 52, text("BAND", 2, GREY, "square")))
    for i, name in enumerate(rows):
        els.append(Static(22, y0 + i * dy + 3, text(name, 2, GREY, "square")))
    els += time_row(y0, v, v, colon, 3, 3, x=vx)[0]
    els += date_row(y0 + dy, v, dash, 3, x=vx)[0]
    for i, src, n in ((2, "steps", 5), (3, "heart", 3), (4, "calories", 4), (5, "stand", 2), (6, "battery", 3)):
        els.append(num(vx, y0 + i * dy, src, v, n, False, 3))
    return (Face("917000006", "Terminal", els), "數字", "像終端機的資料列：時間、日期、步數、心率、卡路里、站立、電量。",
            [["TIME", "時間"], ["DATE", "月-日"], ["STEP", "今日步數"], ["BPM", "心率"], ["KCAL", "今日消耗卡路里"],
             ["STND", "今日站立小時數"], ["BATT", "電量 %"], ["左上紅方塊", "裝飾，沒有功能"]])


def f_weather():
    big = fonts.digit_set(8, WHITE)
    tm = fonts.digit_set(4, LIGHT)
    sm = fonts.digit_set(3, GREY)
    els = [background(lambda L: L.line(30, 418, 182, 418, TRACK, 1, False))]
    els.append(weather_list(centered_x(84), 70, 84))
    els.append(num(50, 176, "temperature", big, 2, False, 8))
    els.append(Static(146, 176, _degree(18, 4, ORANGE)))
    els.append(label_c("TEMP C", 246))
    els += time_row(294, tm, tm, text(":", 4, ORANGE), 4, 4)[0]
    els += date_row(348, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(376, 2, GREY))
    els.append(Static(40, 438, icon_heart(16, RED)))
    els.append(num(62, 438, "heart", sm, 3, False, 3))
    els.append(Static(116, 438, icon_bolt(16, WHITE)))
    els.append(num(138, 438, "battery", sm, 3, False, 3))
    return (Face("917000007", "Weather", els), "數字", "天氣圖示和大字溫度，下面時間、日期、心率與電量。",
            [["天氣圖示", "目前天氣（手機送來的）"], ["大數字", "氣溫 °C"], ["10:08", "時間"], ["12-09", "月-日"],
             ["♥", "心率"], ["⚡", "電量 %"]])


def f_capsule():
    hh = fonts.digit_set(10, WHITE)
    mm = fonts.digit_set(10, RED)
    sm = fonts.digit_set(3, GREY)

    def bg(L):
        L.rect(26, 106, 186, 216, outline=WHITE, width=3, radius=55)
        L.rect(26, 232, 186, 342, outline=TRACK, width=3, radius=55)

    els = [background(bg)]
    els += date_row(58, sm, text("-", 3, GREY), 3)[0]
    x = centered_x(num_w(hh, 2, 10))
    els += [num(x, 126, "hour", hh, 2, True, 10), num(x, 252, "minute", mm, 2, True, 10)]
    els.append(progress_list(centered_x(64), 384, "battery",
                             lambda f: battery_shape(60, 24, f, RED if f <= 0.2 else WHITE, GREY)))
    els.append(weekday_list(424, 2, GREY))
    return (Face("917000008", "Capsule", els), "數字", "時間放在兩個膠囊框裡，上方日期、下方電池圖示。",
            [["12-09", "月-日"], ["白框", "小時"], ["灰框紅字", "分鐘"], ["電池圖示", "電量（剩 20% 以下變紅）"],
             ["TUE", "星期"]])


# ---------------------------------------------------------------- analog

def f_theatre():
    cx, cy = 106, 260
    sm = fonts.digit_set(3, WHITE)
    nm = fonts.digit_set(3, GREY)

    def bg(L):
        L.rect(5, 5, W - 5, H - 5, outline=WHITE, width=3, radius=CORNER - 5)
        stadium_ticks(L, cx, cy, 14, CORNER - 14, (90, 90, 90, 255), WHITE)

    els = [background(bg)]
    els.append(Static(centered_x(fonts.render("12", 3, GREY).width), 50, fonts.render("12", 3, GREY)))
    els.append(Static(centered_x(fonts.render("6", 3, GREY).width), 448, fonts.render("6", 3, GREY)))
    els.append(Static(30, cy - 10, fonts.render("9", 3, GREY)))
    els.append(Static(W - 30 - fonts.render("3", 3, GREY).width, cy - 10, fonts.render("3", 3, GREY)))
    els.append(month_list(66, 150, 2, WHITE))
    els.append(num(110, 150, "day", sm, 2, True, 2))
    els.append(weekday_list(350, 2, GREY))
    els += hands(cx, cy, 200, 56, 7, WHITE, 90, 4, GREY)
    els.append(Static(cx - 5, cy - 5, _dot(10, RED)))
    return (Face("917000009", "Theatre", els), "模擬", "沿著螢幕外框一圈刻度的指針錶，上方月份日期、下方星期。",
            [["粗指針", "時針"], ["細灰指針", "分針"], ["外框刻度", "60 分鐘刻度，長的是 5 分鐘"], ["DEC 09", "月份與日期"],
             ["TUE", "星期"], ["紅點", "指針軸心，裝飾"]])


def f_citrus():
    cx, cy = 106, 260
    tm = fonts.digit_set(3, WHITE)
    hr = fonts.digit_set(2.6, WHITE)

    def bg(L):
        stadium_ticks(L, cx, cy, 8, CORNER - 8, (110, 30, 20, 255), ORANGE, 8, 18, 1.4, 3)
        L.circle(62, 352, 20, fill=(90, 20, 16, 255))

    els = [background(bg)]
    els += time_row(122, tm, tm, text(":", 3, WHITE), 2, 2)[0]
    els.append(weekday_list(148, 2, GREY))
    els.append(Static(55, 336, icon_heart(14, RED)))
    els.append(num(48, 354, "heart", hr, 3, False, 2))
    els.append(ring_list(150, 352, "battery", 18, 4, ORANGE, (80, 30, 20, 255)))
    st = fonts.digit_set(2.6, GREY)
    els.append(Static(60, 418, icon_steps(14, GREY)))
    els.append(num(80, 418, "steps", st, 5, False, 2))
    els += hands(cx, cy, 200, 52, 6, WHITE, 88, 4, WHITE, 12)
    els.append(Static(cx - 4, cy - 4, _dot(8, ORANGE)))
    return (Face("917000010", "Citrus", els), "模擬", "沿螢幕邊緣的橘色刻度指針錶，中間小字時間、心率、電量環與步數。",
            [["白色指針", "時針（短）、分針（長）"], ["橘色刻度", "60 分鐘刻度"], ["10:08", "數字時間"], ["TUE", "星期"],
             ["深紅圓裡的 ♥", "心率"], ["橘色小圓環", "電量，滿圈 100%"], ["腳印", "今日步數"]])


def f_mood():
    cx, cy = 106, 250
    sm = fonts.digit_set(3, WHITE)

    def bg(L):
        L.rect(8, 8, W - 8, H - 8, fill=(36, 36, 40, 255), radius=CORNER - 8)
        L.d.rectangle([8 * 4, 8 * 4, 106 * 4, (H - 8) * 4], fill=None)
        half = Layer(W, H)
        half.rect(8, 8, W - 8, H - 8, fill=ORANGE, radius=CORNER - 8)
        left = half.done().crop((0, 0, 106, H))
        L.paste(left, 0, 0)
        L.rect(38, 38, W - 38, H - 38, fill=BLACK, radius=CORNER - 30)

    els = [background(bg)]
    els.append(weekday_list(78, 2, GREY))
    els += hands(cx, cy, 200, 50, 6, WHITE, 86, 3, WHITE)
    els.append(Static(cx - 4, cy - 4, _dot(8, RED)))
    els.append(Static(56, 384, icon_flame(18, ORANGE)))
    els.append(num(82, 386, "calories", sm, 4, False, 3))
    els.append(Static(56, 424, icon_steps(18, WHITE)))
    els.append(num(82, 426, "steps", sm, 5, False, 3))
    return (Face("917000011", "Mood", els), "模擬", "半橘半灰的外框指針錶，上方星期、下方卡路里與步數。",
            [["白色指針", "時針與分針"], ["橘／灰外框", "裝飾，沒有功能"], ["TUE", "星期"], ["火焰", "今日消耗卡路里"],
             ["腳印", "今日步數"]])


def f_track():
    hh = fonts.digit_set(10, WHITE)
    mm = fonts.digit_set(4, RED)
    top, step = 80, 6

    def bg(L):
        for m in range(60):
            y = top + m * step
            w = 16 if m % 15 == 0 else (10 if m % 5 == 0 else 5)
            L.line(196 - w, y, 196, y, GREY if m % 5 else WHITE, 1.4, False)

    def marker(m):
        Lm = Layer(40, 380)
        y = m * step + 10
        Lm.polygon([(0, y - 6), (10, y), (0, y + 6)], fill=RED)
        Lm.line(12, y, 38, y, RED, 2, False)
        return Lm.done()

    els = [background(bg)]
    for v, s in ((0, "00"), (15, "15"), (30, "30"), (45, "45")):
        els.append(Static(150, top + v * step - 4, text(s, 1.5, GREY)))
    els.append(ImageList(152, top - 10, "minute", [(m, marker(m)) for m in range(60)]))
    els.append(num(18, 180, "hour", hh, 2, True, 10))
    els.append(num(22, 268, "minute", mm, 2, True, 4))
    els.append(weekday_list(300, 2, GREY, x=22))
    sm = fonts.digit_set(2.6, GREY)
    els += date_row(88, sm, text("-", 2.6, GREY), 2, x=22)[0]
    els.append(Static(22, 420, icon_bolt(14, GREY)))
    els.append(num(40, 420, "battery", sm, 3, False, 2))
    return Face("917000012", "Track", els), "模擬", "右邊是一小時的刻度尺，紅色指標每分鐘往下走。"


# ---------------------------------------------------------------- multi-function

def f_infohub():
    hh = fonts.digit_set(7, RED)
    mm = fonts.digit_set(7, WHITE)
    v = fonts.digit_set(2.4, WHITE)
    els = [background(lambda L: L.line(20, 236, 192, 236, TRACK, 1, False))]
    els.append(weekday_list(62, 2, GREY))
    els += time_row(96, hh, mm, text(":", 7, RED), 7, 6)[0]
    for x, name, src, n in ((22, "KCAL", "calories", 4), (84, "STEP", "steps", 5), (156, "BPM", "heart", 3)):
        els.append(label(name, x, 180))
        els.append(num(x, 200, src, v, n, False, 2))
    els.append(ring_list(62, 316, "battery", 28, 6, RED, TRACK))
    els.append(Static(54, 306, icon_bolt(16, WHITE)))
    els.append(label("BATT", 44, 360))
    els.append(ring_list(150, 316, "step_progress", 28, 6, WHITE, TRACK))
    els.append(Static(141, 307, icon_steps(18, WHITE)))
    els.append(label("GOAL", 132, 360))
    els.append(weather_list(centered_x(40), 396, 40))
    els.append(num(centered_x(num_w(v, 2, 2)), 444, "temperature", v, 2, False, 2))
    return (Face("917000013", "InfoHub", els), "多功能", "紅白時間加上卡路里、步數、心率、電量環、步數目標環、天氣。",
            [["紅色小時／白色分鐘", "時間"], ["KCAL", "今日卡路里"], ["STEP", "今日步數"], ["BPM", "心率"],
             ["⚡ 紅環", "電量"], ["腳印白環 GOAL", "步數目標進度"], ["天氣圖示＋數字", "目前天氣與氣溫 °C"]])


def f_cirquary():
    tm = fonts.digit_set(5, WHITE)
    kc = fonts.digit_set(3, BLACK)
    tp = fonts.digit_set(4, WHITE)

    def bg(L):
        L.rect(18, 178, 102, 330, fill=WHITE, radius=26)
        L.rect(110, 178, 194, 330, fill=(40, 40, 46, 255), radius=42)

    els = [background(bg)]
    els += time_row(96, tm, tm, text(":", 5, ORANGE), 5, 5)[0]
    els.append(weekday_list(146, 2, GREY))
    els.append(ring_list(60, 222, "calorie_progress", 22, 6, ORANGE, (220, 220, 220, 255)))
    els.append(Static(52, 213, icon_flame(16, ORANGE)))
    els.append(num(30, 270, "calories", kc, 4, False, 3))
    els.append(Static(30, 300, text("KCAL", 2, BLACK)))
    els.append(weather_list(128, 196, 48))
    els.append(num(132, 270, "temperature", tp, 2, False, 4))
    els.append(Static(174, 270, _degree(8, 2, ORANGE)))
    els.append(Static(centered_x(18), 368, icon_steps(18, GREY)))
    st = fonts.digit_set(3, WHITE)
    els.append(num(centered_x(num_w(st, 5, 3)), 394, "steps", st, 5, False, 3))
    els.append(progress_list(centered_x(64), 440, "battery",
                             lambda f: battery_shape(60, 22, f, RED if f <= 0.2 else WHITE, GREY)))
    return (Face("917000014", "Cirquary", els), "多功能", "白色卡路里卡片和深色天氣膠囊，上方時間、下方步數與電量。",
            [["10:08 / TUE", "時間與星期"], ["白卡上的橘環", "卡路里目標進度"], ["白卡數字", "今日卡路里"],
             ["深色膠囊", "天氣圖示與氣溫 °C"], ["腳印", "今日步數"], ["電池圖示", "電量"]])


def f_rings():
    cx, cy = 106, 172
    tm = fonts.digit_set(5, WHITE)
    sm = fonts.digit_set(3, GREY)
    v = fonts.digit_set(2.4, WHITE)
    els = [background(lambda L: None)]
    els.append(ring_list(cx, cy, "step_progress", 88, 12, RED, (60, 16, 18, 255)))
    els.append(ring_list(cx, cy, "calorie_progress", 70, 12, WHITE, (60, 60, 60, 255)))
    els.append(ring_list(cx, cy, "battery", 52, 12, GREY, (34, 34, 34, 255)))
    els += time_row(298, tm, tm, text(":", 5, RED), 5, 5)[0]
    els += date_row(352, sm, text("-", 3, GREY), 3)[0]
    for x, col, src, n in ((24, RED, "steps", 5), (98, WHITE, "calories", 4), (160, GREY, "battery", 3)):
        els.append(Static(x, 408, _dot(8, col)))
        els.append(num(x, 424, src, v, n, False, 2))
    return (Face("917000015", "Rings", els), "多功能", "三圈進度環：步數、卡路里、電量，下面時間和三個數值。",
            [["紅色外圈／紅點", "步數目標進度／今日步數"], ["白色中圈／白點", "卡路里目標進度／今日卡路里"],
             ["灰色內圈／灰點", "電量"], ["10:08", "時間"], ["12-09", "月-日"]])


def f_stack():
    tm = fonts.digit_set(6, WHITE)
    v = fonts.digit_set(3, WHITE)
    tiles = [(16, 160, icon_steps, WHITE, "steps", 5, "STEP"), (110, 160, icon_heart, RED, "heart", 3, "BPM"),
             (16, 290, icon_flame, ORANGE, "calories", 4, "KCAL"), (110, 290, icon_bolt, WHITE, "battery", 3, "BATT")]

    def bg(L):
        for x, y, *_ in tiles:
            L.rect(x, y, x + 86, y + 120, fill=CARD, radius=22)

    els = [background(bg)]
    els += time_row(84, tm, tm, text(":", 6, RED), 6, 6)[0]
    for x, y, icon, col, src, n, name in tiles:
        els.append(Static(x + 14, y + 14, icon(20, col)))
        els.append(num(x + 14, y + 62, src, v, n, False, 2))
        els.append(Static(x + 14, y + 94, text(name, 2, GREY)))
    els.append(weekday_list(432, 2, GREY))
    return Face("917000016", "Stack", els), "多功能", "四格卡片：步數、心率、卡路里、電量，上方時間。"


# ---------------------------------------------------------------- creative

def f_asteroid():
    cx, cy = 106, 260
    tm = fonts.digit_set(3.4, WHITE)
    sm = fonts.digit_set(3, GREY)

    def bg(L):
        L.circle(cx, cy, 96, fill=ORANGE)
        L.circle(cx, cy, 54, fill=(44, 44, 50, 255))

    def dot(m):
        Lm = Layer(200, 200)
        x, y = polar(100, 100, 75, m * 6)
        Lm.circle(x, y, 7, fill=WHITE)
        return Lm.done()

    els = [background(bg)]
    els += date_row(64, sm, text("-", 3, GREY), 3)[0]
    els.append(weekday_list(96, 2, GREY))
    els.append(num(118, 232, "hour", tm, 2, True, 3))
    els.append(num(118, 262, "minute", tm, 2, True, 3))
    els.append(ImageList(cx - 100, cy - 100, "minute", [(m, dot(m)) for m in range(60)]))
    els.append(Static(52, 398, icon_steps(16, GREY)))
    els.append(num(76, 400, "steps", sm, 5, False, 3))
    els.append(Static(52, 436, icon_bolt(16, GREY)))
    els.append(num(76, 438, "battery", sm, 3, False, 3))
    return (Face("917000017", "Asteroid", els), "創意", "大橘色圓盤，白點每分鐘繞一格；上方日期、下方步數與電量。",
            [["白點", "分鐘位置（像分針）"], ["圓盤中數字", "上：小時，下：分鐘"], ["12-09 / TUE", "日期與星期"],
             ["腳印", "今日步數"], ["⚡", "電量 %"]])


def f_progressday():
    cx, cy = 106, 260
    tm = fonts.digit_set(4, WHITE)
    sm = fonts.digit_set(3, GREY)

    def dots(f):
        L = Layer(190, 190)
        lit = round(f * 12)
        for i in range(12):
            x, y = polar(95, 95, 80, i * 30)
            L.circle(x, y, 11, fill=RED if i < lit else (50, 18, 18, 255))
        return L.done()

    vals = [round(i * 100 / 12) for i in range(13)]
    els = [background(lambda L: L.line(cx - 14, cy, cx + 14, cy, GREY, 1.5))]
    els.append(weekday_list(60, 2, GREY))
    els += date_row(86, sm, text("-", 3, GREY), 3)[0]
    els.append(ImageList(cx - 95, cy - 95, "step_progress", [(v, dots(v / 100)) for v in vals]))
    x = centered_x(num_w(tm, 2, 4))
    els += [num(x, cy - 36, "hour", tm, 2, True, 4), num(x, cy + 8, "minute", tm, 2, True, 4)]
    els.append(label_c("STEP GOAL", 380))
    st = fonts.digit_set(3, WHITE)
    els.append(num(centered_x(num_w(st, 5, 3)), 400, "steps", st, 5, False, 3))
    els.append(Static(64, 448, icon_heart(14, RED)))
    els.append(num(86, 448, "heart", sm, 3, False, 3))
    return (Face("917000018", "Progress", els), "創意", "十二顆紅點代表今天的步數目標進度，中間是時間。",
            [["紅點", "步數目標進度，亮一顆 ≈ 8%，全亮 = 達標"], ["中間數字", "上：小時，下：分鐘"], ["上方", "星期與月-日"],
             ["STEP GOAL 下的數字", "今日步數"], ["♥", "心率"]])


def f_glyph():
    tm = fonts.digit_set(5, WHITE)
    bars = [(40, "step_progress", RED, "STP"), (93, "calorie_progress", WHITE, "KCL"), (146, "battery", GREY, "BAT")]

    def bar(color):
        def make(f):
            L = Layer(26, 240)
            L.rect(0, 0, 26, 240, fill=(30, 30, 30, 255), radius=13)
            if f > 0:
                h = max(26, 240 * f)
                L.rect(0, 240 - h, 26, 240, fill=color, radius=13)
            return L.done()
        return make

    els = [background(lambda L: None)]
    els += time_row(92, tm, tm, text(":", 5, RED), 5, 5)[0]
    for x, src, col, name in bars:
        els.append(progress_list(x, 176, src, bar(col)))
        els.append(Static(x + 13 - text(name, 2, GREY).width // 2, 428, text(name, 2, GREY)))
    return Face("917000019", "Glyph", els), "創意", "三根直條燈：步數目標、卡路里目標、電量。"


def f_pulse():
    tm = fonts.digit_set(3, LIGHT)
    hr = fonts.digit_set(10, RED)
    sm = fonts.digit_set(3, WHITE)

    def ecg(bpm):
        L = Layer(184, 120)
        amp = 18 + 40 * min(1, max(0, (bpm - 50) / 110))
        col = WHITE if bpm < 100 else ORANGE if bpm < 140 else RED
        m = 60
        pts = [(0, m), (56, m), (68, m - amp * 0.4), (82, m + amp * 0.6), (96, m - amp), (108, m + amp * 0.3),
               (118, m), (184, m)]
        for a, b in zip(pts, pts[1:]):
            L.line(*a, *b, col, 2)
        return L.done()

    els = [background(lambda L: None)]
    els += time_row(56, tm, tm, text(":", 3, RED), 2, 3)[0]
    els.append(Static(centered_x(36), 106, icon_heart(36, RED)))
    els.append(num(centered_x(num_w(hr, 2, 10)), 166, "heart", hr, 3, False, 10))
    els.append(label_c("BPM", 248))
    els.append(ImageList(14, 270, "heart", [(b, ecg(b)) for b in (0, 60, 70, 80, 90, 100, 110, 120, 140, 160)]))
    els.append(Static(52, 408, icon_steps(16, GREY)))
    els.append(num(76, 410, "steps", sm, 5, False, 3))
    els.append(Static(52, 444, icon_flame(16, ORANGE)))
    els.append(num(76, 446, "calories", sm, 4, False, 3))
    return (Face("917000020", "Pulse", els), "創意", "以心率為主角：大紅數字，心電圖線的高度和顏色跟著心率變。",
            [["大紅數字", "心率（次/分）"], ["心電圖線", "心率越高波越大；白 < 100、橘 < 140、紅 ≥ 140"],
             ["上方小字", "時間"], ["腳印", "今日步數"], ["火焰", "今日卡路里"]])


def _dot(size, color):
    L = Layer(size, size)
    L.circle(size / 2, size / 2, size / 2, fill=color)
    return L.done()


def _degree(size, width, color):
    L = Layer(size, size)
    L.circle(size / 2, size / 2, size / 2 - width / 2, outline=color, width=width)
    return L.done()


def _bar(w, h, color):
    L = Layer(w, h)
    L.rect(0, 0, w, h, fill=color, radius=w / 2)
    return L.done()


ALL = [f_dot, f_mono, f_block, f_split, f_minimal, f_terminal, f_weather, f_capsule,
       f_theatre, f_citrus, f_mood, f_track,
       f_infohub, f_cirquary, f_rings, f_stack,
       f_asteroid, f_progressday, f_glyph, f_pulse]


# ---------------------------------------------------------------- preview renderer

def value_text(v, count, lz):
    s = str(abs(v))
    if lz:
        s = s.zfill(count)
    s = s[-count:]
    return ("-" + s) if v < 0 else s


def render_preview(face: Face, sample=SAMPLE) -> Image.Image:
    """Composite the face the way the firmware is understood to draw it (left-aligned numbers,
    image lists pick the largest value <= current)."""
    img = Image.new("RGBA", (W, H), BLACK)
    for el in face.elements:
        if isinstance(el, Static):
            img.alpha_composite(el.image, (el.x, el.y))
        elif isinstance(el, Number):
            s = value_text(sample[el.source], el.count, el.leading_zero)
            glyphs = [el.digits[10 if c == "-" else int(c)] for c in s]
            width = sum(g.width for g in glyphs) + el.spacing * (len(glyphs) - 1)
            x = el.x - (width if el.align == "right" else width // 2 if el.align == "center" else 0)
            for g in glyphs:
                img.alpha_composite(g, (x, el.y))
                x += g.width + el.spacing
        elif isinstance(el, ImageList):
            v = sample[el.source]
            items = sorted(el.items, key=lambda t: t[0])
            pick = items[0][1]
            for val, im in items:
                if val <= v:
                    pick = im
            img.alpha_composite(pick, (el.x, el.y))
    from draw import pill_mask
    out = Image.new("RGBA", (W, H), BLACK)
    out.paste(img, (0, 0), pill_mask())
    return out


# Legends for builders that return the older 3-tuple.
LEGEND = {
    "917000002": [["上排", "小時"], ["下排", "分鐘"], ["12-09", "月-日"], ["細長條 BATT", "電量，剩 20% 以下變紅"]],
    "917000003": [["橘紅大字", "小時"], ["淺灰大字", "分鐘"], ["紅字", "星期"], ["紅圓圈", "日期（幾號）"], ["腳印", "今日步數"]],
    "917000004": [["紅色上半", "月-日與小時"], ["黑色下半", "分鐘"], ["BAT", "電量 %"]],
    "917000012": [["白色大字", "小時"], ["紅色小字", "分鐘"], ["右邊尺上的紅箭頭", "分鐘位置，每分鐘往下一格"],
                  ["00/15/30/45", "刻度"], ["TUE", "星期"], ["12-09", "月-日"], ["⚡", "電量 %"]],
    "917000016": [["10:08", "時間"], ["腳印格", "今日步數"], ["♥ 格", "心率"], ["火焰格", "今日卡路里"],
                  ["⚡ 格", "電量 %"], ["TUE", "星期"]],
    "917000019": [["10:08", "時間"], ["紅條 STP", "步數目標進度"], ["白條 KCL", "卡路里目標進度"], ["灰條 BAT", "電量"]],
}
