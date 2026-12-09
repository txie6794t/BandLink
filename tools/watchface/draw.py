"""Drawing helpers for watchface layers (supersampled, RGBA)."""
from __future__ import annotations

import math

from PIL import Image, ImageDraw

SS = 4
W, H = 212, 520

BLACK = (0, 0, 0, 255)
WHITE = (255, 255, 255, 255)
RED = (215, 25, 33, 255)
ORANGE = (255, 72, 28, 255)
GREY = (142, 142, 142, 255)
LIGHT = (200, 200, 200, 255)
DARK = (42, 42, 42, 255)
TRACK = (51, 51, 51, 255)
CARD = (28, 28, 28, 255)
DIM = (24, 24, 24, 255)
CLEAR = (0, 0, 0, 0)


class Layer:
    """A transparent w x h image drawn at SS times the size, downsampled by done()."""

    def __init__(self, w: int, h: int, bg=CLEAR):
        self.w, self.h = w, h
        self.img = Image.new("RGBA", (w * SS, h * SS), bg)
        self.d = ImageDraw.Draw(self.img)

    @staticmethod
    def _s(v):
        return v * SS

    def circle(self, cx, cy, r, fill=None, outline=None, width=0):
        s = SS
        self.d.ellipse([(cx - r) * s, (cy - r) * s, (cx + r) * s, (cy + r) * s], fill=fill,
                       outline=outline, width=int(width * s))

    def rect(self, x0, y0, x1, y1, fill=None, radius=0, outline=None, width=0):
        s = SS
        self.d.rounded_rectangle([x0 * s, y0 * s, x1 * s - 1, y1 * s - 1], radius=radius * s, fill=fill,
                                 outline=outline, width=int(width * s))

    def line(self, x0, y0, x1, y1, color, width, round_caps=True):
        s = SS
        self.d.line([x0 * s, y0 * s, x1 * s, y1 * s], fill=color, width=int(width * s))
        if round_caps:
            r = width / 2
            for x, y in ((x0, y0), (x1, y1)):
                self.circle(x, y, r, fill=color)

    def polygon(self, pts, fill):
        self.d.polygon([(x * SS, y * SS) for x, y in pts], fill=fill)

    def arc(self, cx, cy, r, width, start, end, color, caps=True):
        """Arc centred on radius r (stroke straddles it); degrees clockwise from 12 o'clock."""
        if end - start <= 0:
            return
        s = SS
        ro = r + width / 2
        box = [(cx - ro) * s, (cy - ro) * s, (cx + ro) * s, (cy + ro) * s]
        if end - start >= 360:
            self.d.ellipse(box, outline=color, width=int(width * s))
            return
        self.d.arc(box, start - 90, end - 90, fill=color, width=int(width * s))
        if caps:
            for a in (start, end):
                t = math.radians(a - 90)
                self.circle(cx + r * math.cos(t), cy + r * math.sin(t), width / 2, fill=color)

    def paste(self, img: Image.Image, x, y):
        big = img.resize((img.width * SS, img.height * SS), Image.NEAREST)
        self.img.alpha_composite(big, (int(x * SS), int(y * SS)))

    def done(self) -> Image.Image:
        return self.img.resize((self.w, self.h), Image.LANCZOS)


def polar(cx, cy, r, deg):
    t = math.radians(deg - 90)
    return cx + r * math.cos(t), cy + r * math.sin(t)


def hand(size, deg, length, width, color, tail=0) -> Image.Image:
    """A size x size image with a hand from the centre at deg (clockwise from 12)."""
    L = Layer(size, size)
    c = size / 2
    x1, y1 = polar(c, c, length, deg)
    x0, y0 = polar(c, c, -tail, deg)
    L.line(x0, y0, x1, y1, color, width)
    return L.done()


def ring(size, r, width, frac, color, track=None, start=0) -> Image.Image:
    L = Layer(size, size)
    c = size / 2
    if track:
        L.arc(c, c, r, width, 0, 360, track)
    if frac > 0:
        L.arc(c, c, r, width, start, start + 360 * min(1, frac) - (0.01 if frac >= 1 else 0), color)
    return L.done()


# The Band 10/11 panel is a "capsule": straight sides with a half-ellipse cap at each end, slightly taller
# than a semicircle. Measured from a photo of the user's Band 11 (screen W/H 0.411 = 212/520): the cap
# profile fits a half-ellipse 106 wide (half) by 118 tall within ~1.5% of the width.
CAP = 118
CORNER = 64  # legacy faces only (rounded-rect frames drawn inside the screen)


def screen_half_width(y):
    """Half width of the visible screen at row y (capsule shape)."""
    d = min(y, H - y)
    if d >= CAP:
        return W / 2
    t = 1 - d / CAP
    return W / 2 * math.sqrt(max(0.0, 1 - t * t))


def pill_mask() -> Image.Image:
    m = Image.new("L", (W * SS, H * SS), 0)
    pts = []
    for i in range(0, 181):
        a = math.radians(180 + i)
        pts.append((W / 2 + W / 2 * math.cos(a), CAP + CAP * math.sin(a)))
    for i in range(0, 181):
        a = math.radians(i)
        pts.append((W / 2 + W / 2 * math.cos(a), H - CAP + CAP * math.sin(a)))
    ImageDraw.Draw(m).polygon([(x * SS, y * SS) for x, y in pts], fill=255)
    return m.resize((W, H), Image.LANCZOS)


def in_stadium(x, y, inset, radius):
    """Is (x, y) inside the screen-shaped rounded rectangle shrunk by inset?"""
    x0, y0, x1, y1 = inset, inset, W - inset, H - inset
    cx = min(max(x, x0 + radius), x1 - radius)
    cy = min(max(y, y0 + radius), y1 - radius)
    return (x - cx) ** 2 + (y - cy) ** 2 <= radius ** 2 and x0 <= x <= x1 and y0 <= y <= y1


def stadium_point(cx, cy, deg, inset, radius):
    """Where a ray from (cx, cy) at deg (clockwise from 12) leaves the inset rounded rectangle."""
    t = math.radians(deg - 90)
    dx, dy = math.cos(t), math.sin(t)
    lo, hi = 0.0, 600.0
    for _ in range(40):
        mid = (lo + hi) / 2
        if in_stadium(cx + dx * mid, cy + dy * mid, inset, radius):
            lo = mid
        else:
            hi = mid
    return cx + dx * lo, cy + dy * lo, dx, dy


def stadium_ticks(L, cx, cy, inset, radius, minor, major, minor_len=7, major_len=16, minor_w=1.3, major_w=3,
                  quarter=None):
    """60 minute ticks around the screen edge, each on the ray the minute hand points along."""
    for i in range(60):
        x, y, dx, dy = stadium_point(cx, cy, i * 6, inset, radius)
        big = i % 5 == 0
        col = quarter if (quarter and i % 15 == 0) else (major if big else minor)
        ln = major_len if big else minor_len
        L.line(x - dx * ln, y - dy * ln, x, y, col, major_w if big else minor_w, big)


# ---- small icons (size x size, drawn by us) ----

def icon_heart(size, color):
    L = Layer(size, size)
    r = size / 4
    L.circle(r, r * 1.3, r, fill=color)
    L.circle(3 * r, r * 1.3, r, fill=color)
    L.polygon([(0.1 * r, r * 1.7), (3.9 * r, r * 1.7), (2 * r, size * 0.95)], fill=color)
    return L.done()


def icon_steps(size, color):
    L = Layer(size, size)
    s = size
    for fx, fy in ((0.08, 0.30), (0.54, 0.0)):
        L.d.ellipse([s * fx * SS, s * fy * SS, s * (fx + 0.36) * SS, s * (fy + 0.46) * SS], fill=color)
        L.d.ellipse([s * (fx + 0.06) * SS, s * (fy + 0.52) * SS, s * (fx + 0.30) * SS, s * (fy + 0.70) * SS], fill=color)
    return L.done()


def icon_flame(size, color):
    L = Layer(size, size)
    s = size
    L.polygon([(s * 0.5, 0), (s * 0.85, s * 0.45), (s * 0.85, s * 0.7), (s * 0.5, s), (s * 0.15, s * 0.7),
               (s * 0.15, s * 0.45), (s * 0.35, s * 0.3), (s * 0.4, s * 0.55)], fill=color)
    L.circle(s * 0.5, s * 0.68, s * 0.32, fill=color)
    return L.done()


def icon_bolt(size, color):
    L = Layer(size, size)
    s = size
    L.polygon([(s * 0.6, 0), (s * 0.15, s * 0.58), (s * 0.45, s * 0.58), (s * 0.38, s),
               (s * 0.85, s * 0.4), (s * 0.55, s * 0.4)], fill=color)
    return L.done()


def battery_shape(w, h, frac, color, outline=WHITE):
    L = Layer(w + 4, h)
    L.rect(0, 0, w, h, outline=outline, width=2, radius=h / 4)
    L.rect(w, h * 0.3, w + 3, h * 0.7, fill=outline, radius=1)
    if frac > 0:
        L.rect(3, 3, 3 + (w - 6) * frac, h - 3, fill=color, radius=h / 8)
    return L.done()


# ---- weather icons ----

def _cloud(L, x, y, s, color):
    L.circle(x + s * 0.35, y + s * 0.55, s * 0.22, fill=color)
    L.circle(x + s * 0.58, y + s * 0.45, s * 0.28, fill=color)
    L.circle(x + s * 0.78, y + s * 0.6, s * 0.18, fill=color)
    L.rect(x + s * 0.2, y + s * 0.55, x + s * 0.9, y + s * 0.78, fill=color, radius=s * 0.1)


def weather_icon(kind, size, color=WHITE, accent=ORANGE):
    L = Layer(size, size)
    s = size
    if kind in ("sun", "cloudy"):
        cx, cy = (s * 0.5, s * 0.5) if kind == "sun" else (s * 0.35, s * 0.35)
        r = s * (0.2 if kind == "sun" else 0.15)
        L.circle(cx, cy, r, fill=accent)
        for k in range(8):
            a = k * 45
            x0, y0 = polar(cx, cy, r * 1.45, a)
            x1, y1 = polar(cx, cy, r * 1.95, a)
            L.line(x0, y0, x1, y1, accent, s * 0.05)
        if kind == "cloudy":
            _cloud(L, s * 0.12, s * 0.2, s * 0.85, color)
    elif kind == "overcast":
        _cloud(L, s * 0.05, s * 0.1, s * 0.9, color)
    elif kind in ("rain", "thunder", "snow"):
        _cloud(L, s * 0.05, s * 0.0, s * 0.9, color)
        if kind == "rain":
            for k in range(3):
                x = s * (0.3 + k * 0.2)
                L.line(x, s * 0.78, x - s * 0.06, s * 0.95, accent, s * 0.05)
        elif kind == "thunder":
            L.polygon([(s * 0.55, s * 0.68), (s * 0.38, s * 0.86), (s * 0.5, s * 0.86), (s * 0.42, s),
                       (s * 0.64, s * 0.8), (s * 0.52, s * 0.8)], fill=accent)
        else:
            for k in range(3):
                L.circle(s * (0.3 + k * 0.2), s * 0.88, s * 0.05, fill=accent)
    elif kind == "fog":
        for k in range(4):
            y = s * (0.3 + k * 0.14)
            L.line(s * 0.15 + (k % 2) * s * 0.08, y, s * 0.85 - ((k + 1) % 2) * s * 0.08, y, color, s * 0.06)
    else:  # none
        L.line(s * 0.3, s * 0.5, s * 0.7, s * 0.5, GREY, s * 0.06)
    return L.done()


# value -> icon kind, firmware picks the largest value <= current condition code
WEATHER_STEPS = [(0, "sun"), (1, "cloudy"), (2, "overcast"), (3, "rain"), (4, "thunder"), (6, "rain"),
                 (13, "snow"), (18, "fog"), (19, "rain"), (20, "fog"), (21, "rain"), (26, "snow"),
                 (29, "fog"), (33, "snow"), (34, "fog"), (99, "none")]
