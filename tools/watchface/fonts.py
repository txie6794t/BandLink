"""Our own pixel fonts for BandLink watchfaces (no third-party font files).

DOT:   5x7 matrix (same digits as the app's DotFont), plus A-Z and a few symbols.
BLOCK: 3x5 chunky grid for big bold digits.
Glyphs are drawn as round dots, square pixels or solid blocks at any pitch.
"""
from __future__ import annotations

from PIL import Image, ImageDraw

SS = 4  # supersampling

DOT = {
    "0": [".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."],
    "1": ["..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."],
    "2": [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"],
    "3": ["#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."],
    "4": ["...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
    "5": ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
    "6": ["..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."],
    "7": ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."],
    "8": [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
    "9": [".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."],
    "-": [".....", ".....", ".....", "#####", ".....", ".....", "....."],
    ":": [".", ".", "#", ".", "#", ".", "."],
    "%": ["##..#", "##.#.", "...#.", "..#..", ".#...", ".#.##", "#..##"],
    "°": ["###", "#.#", "###", "...", "...", "...", "..."],
    ".": [".", ".", ".", ".", ".", ".", "#"],
    "/": ["....#", "...#.", "...#.", "..#..", ".#...", ".#...", "#...."],
    " ": ["...", "...", "...", "...", "...", "...", "..."],
    "A": [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "B": ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
    "C": [".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."],
    "D": ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."],
    "E": ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
    "F": ["#####", "#....", "#....", "####.", "#....", "#....", "#...."],
    "G": [".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".####"],
    "H": ["#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "I": [".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."],
    "J": ["..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."],
    "K": ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
    "L": ["#....", "#....", "#....", "#....", "#....", "#....", "#####"],
    "M": ["#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"],
    "N": ["#...#", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#"],
    "O": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "P": ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."],
    "Q": [".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"],
    "R": ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
    "S": [".####", "#....", "#....", ".###.", "....#", "....#", "####."],
    "T": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
    "U": ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "V": ["#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."],
    "W": ["#...#", "#...#", "#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."],
    "X": ["#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"],
    "Y": ["#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."],
    "Z": ["#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"],
}

BLOCK = {
    "0": ["###", "#.#", "#.#", "#.#", "###"],
    "1": ["##.", ".#.", ".#.", ".#.", "###"],
    "2": ["###", "..#", "###", "#..", "###"],
    "3": ["###", "..#", ".##", "..#", "###"],
    "4": ["#.#", "#.#", "###", "..#", "..#"],
    "5": ["###", "#..", "###", "..#", "###"],
    "6": ["###", "#..", "###", "#.#", "###"],
    "7": ["###", "..#", "..#", ".#.", ".#."],
    "8": ["###", "#.#", "###", "#.#", "###"],
    "9": ["###", "#.#", "###", "..#", "###"],
    "-": ["...", "...", "###", "...", "..."],
    ":": [".", "#", ".", "#", "."],
}

DIGITS = list("0123456789") + ["-"]


def _rows(font: dict, ch: str):
    return font.get(ch, font.get(" ", font["-"]))


def text_cols(text: str, font: dict = DOT, gap: int = 1) -> int:
    return sum(len(_rows(font, c)[0]) for c in text) + gap * max(0, len(text) - 1)


def render(text: str, pitch: float, color, style: str = "dot", dim=None, font: dict | None = None,
           gap: int = 1, width_cols: int | None = None) -> Image.Image:
    """Render text to a tight RGBA image.

    style: "dot" round dots, "square" square pixels, "block" solid merged cells.
    dim:   colour for unlit cells (LED look); None leaves them transparent.
    width_cols: force the glyph box width (used to make '-' as wide as digits).
    """
    font = font or (BLOCK if style == "block" else DOT)
    rows = len(next(iter(font.values())))
    cols = text_cols(text, font, gap)
    if width_cols is not None:
        cols = max(cols, width_cols)
    w = max(1, round(cols * pitch))
    h = max(1, round(rows * pitch))
    img = Image.new("RGBA", (w * SS, h * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    total = text_cols(text, font, gap)
    cx = (cols - total) / 2  # centre when the box is wider than the text
    for ch in text:
        g = _rows(font, ch)
        for r, row in enumerate(g):
            for c, cell in enumerate(row):
                on = cell == "#"
                if not on and dim is None:
                    continue
                col = color if on else dim
                x0 = (cx + c) * pitch * SS
                y0 = r * pitch * SS
                p = pitch * SS
                if style == "block":
                    d.rectangle([x0, y0, x0 + p - 1, y0 + p - 1], fill=col)
                elif style == "square":
                    m = p * 0.08
                    d.rectangle([x0 + m, y0 + m, x0 + p - m, y0 + p - m], fill=col)
                else:
                    m = p * 0.11
                    d.ellipse([x0 + m, y0 + m, x0 + p - m, y0 + p - m], fill=col)
        cx += len(g[0]) + gap
    return img.resize((w, h), Image.LANCZOS)


def digit_set(pitch: float, color, style: str = "dot", dim=None) -> list:
    """11 same-size images (0-9, minus) for a number widget."""
    font = BLOCK if style == "block" else DOT
    width = max(len(font[c][0]) for c in DIGITS)
    return [render(c, pitch, color, style, dim, width_cols=width) for c in DIGITS]
