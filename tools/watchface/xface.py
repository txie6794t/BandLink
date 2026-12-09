"""Pack and verify Xiaomi Smart Band 10/11 runtime watchface binaries (magic 5A A5 34 12).

Ported from band10-toolkit (MIT License, (c) utsabfdahal), commit 015545f (2026-11-09):
  builder/nativeCore.ts   -> pack()
  parser/imageEncode.ts   -> encode_image(), encode_image_list()
  parser/rle.ts           -> rle_v2_encode(), rle_v2_decode()
  parser/binary.ts        -> verify() (structural checks only)
The format is reverse engineered from Band 10 ("o66") faces. Band 11 ("q66") is assumed to use
the same runtime format; that is NOT confirmed. Only the subset the toolkit marks as verified on
hardware is emitted: static images, digital numbers and image lists (no progress widgets,
pointers, scripts, AOD).
"""
from __future__ import annotations

import struct
from dataclasses import dataclass, field

from PIL import Image

MAGIC = bytes([0x5A, 0xA5, 0x34, 0x12])
COMPRESSED_MAGIC = bytes([0xE0, 0x21, 0xA5, 0x5A])
MAIN_HEADER_SIZE = 0xA8
FACE_HEADER_SIZE = 0x58
DEFINITION_SIZE = 16
IMAGE_HEADER_SIZE = 12
PALETTE_BYTES = 256 * 4
DEVICE_FLAGS = 0x800  # observed on Band 10 faces
MAX_RUN = 0x7F

# Data source ids (band10-toolkit core/dataSources.ts)
SRC = {
    "hour": "0811", "minute": "1011", "second": "1811",
    "day": "1812", "month": "1012", "year": "0812", "weekday": "2012", "ampm": "0813",
    "weather": "3031", "temperature": "2031",
    # Today's forecast high/low and sunrise/sunset hour: ids from Mi-Create's source lists for Band 8 Pro /
    # Band 9 Pro and Xiaomi Watch S3/S4 (TodayTemperatureMax/Min, CurrentSunRiseHour/SunSetHour; the sun ids are
    # the 3-byte form the watches use, 4-byte forms cannot be packed). The phone fills them from the daily
    # forecast (10/1). Not yet confirmed on Band 11.
    "temp_max": "1832", "temp_min": "2032", "sunrise_hour": "209031", "sunset_hour": "309031",
    "battery": "0841", "bluetooth": "2041",
    "heart": "0822", "steps": "0821", "step_progress": "1021",
    "calories": "0823", "calorie_progress": "1023", "stand": "0824",
    "stress": "0826", "sleep_score": "0828",
}

ALIGN = {"right": 0, "left": 1, "center": 2}


# ---------------------------------------------------------------- elements

@dataclass
class Static:
    x: int
    y: int
    image: Image.Image


@dataclass
class Number:
    x: int
    y: int
    source: str
    digits: list  # 11 images: 0..9 then minus, all the same size
    count: int
    leading_zero: bool = False
    align: str = "left"
    spacing: int = 0
    unit: Image.Image | None = None


@dataclass
class ImageList:
    x: int
    y: int
    source: str
    items: list  # [(value, image)], same size; firmware picks the largest value <= current


@dataclass
class Face:
    id: str  # exactly 9 digits
    name: str
    elements: list = field(default_factory=list)
    preview: Image.Image | None = None


# ---------------------------------------------------------------- RLE + images

def rle_v2_encode(data: bytes) -> bytes:
    out = bytearray()
    n = len(data)
    i = 0
    while i < n:
        rep = 1
        while rep < MAX_RUN and i + rep < n and data[i + rep] == data[i]:
            rep += 1
        if rep >= 3:
            out += bytes((rep, data[i]))
            i += rep
            continue
        start = i
        i += rep
        while i < n and i - start < MAX_RUN:
            nxt = 1
            while nxt < 3 and i + nxt < n and data[i + nxt] == data[i]:
                nxt += 1
            if nxt >= 3:
                break
            i += min(nxt, MAX_RUN - (i - start))
        out.append(0x80 | (i - start))
        out += data[start:i]
    return bytes(out)


def rle_v2_decode(enc: bytes, expected: int) -> bytes:
    out = bytearray()
    i = 0
    while i < len(enc) and len(out) < expected:
        ctl = enc[i]
        i += 1
        cnt = ctl & MAX_RUN
        if cnt == 0:
            raise ValueError("RLE zero-length packet")
        if ctl & 0x80:
            out += enc[i:i + cnt]
            i += cnt
        else:
            out += bytes([enc[i]]) * cnt
            i += 1
    if len(out) != expected:
        raise ValueError(f"RLE produced {len(out)} bytes, expected {expected}")
    return bytes(out)


def to_palette(img: Image.Image) -> Image.Image:
    """Reduce to at most 256 RGBA colours so every image can use the 8-bit palette form."""
    img = img.convert("RGBA")
    if img.getcolors(256) is not None:
        return img
    return img.quantize(256, method=Image.Quantize.FASTOCTREE).convert("RGBA")


def _indexed(img: Image.Image) -> bytes:
    """1024-byte BGRA palette followed by one index byte per pixel."""
    px = img.tobytes()  # RGBA
    palette: dict = {}
    idx = bytearray(len(px) // 4)
    for p in range(len(idx)):
        o = p * 4
        key = px[o:o + 4]
        i = palette.get(key)
        if i is None:
            if len(palette) == 256:
                raise ValueError("more than 256 colours after quantising")
            i = len(palette)
            palette[key] = i
        idx[p] = i
    pal = bytearray(PALETTE_BYTES)
    for key, i in palette.items():
        r, g, b, a = key
        pal[i * 4:i * 4 + 4] = bytes((b, g, r, a))
    return bytes(pal) + bytes(idx)


def _compressed(raw: bytes) -> bytes:
    enc = rle_v2_encode(raw)
    return COMPRESSED_MAGIC + struct.pack("<I", (len(raw) << 4) | 1) + enc


def encode_image(img: Image.Image) -> bytes:
    img = to_palette(img)
    payload = _compressed(_indexed(img))
    hdr = bytearray(IMAGE_HEADER_SIZE)
    hdr[0] = 0x10  # palette + indices
    hdr[1] = 4     # compressed
    struct.pack_into("<HHI", hdr, 4, img.width, img.height, len(payload))
    return bytes(hdr) + payload


def encode_image_list(imgs: list) -> bytes:
    if not 1 <= len(imgs) <= 255:
        raise ValueError("image lists hold 1..255 images")
    w, h = imgs[0].size
    for k, im in enumerate(imgs):
        if im.size != (w, h):
            raise ValueError(f"image list item {k} is {im.size}, expected {(w, h)}")
    payloads = [_compressed(_indexed(to_palette(im))) for im in imgs]
    table = b"".join(struct.pack("<I", len(p)) for p in payloads)
    body = table + b"".join(payloads)
    hdr = bytearray(IMAGE_HEADER_SIZE)
    hdr[0] = 0x10
    hdr[1] = len(imgs)
    hdr[2] = 4
    struct.pack_into("<HHI", hdr, 4, w, h, len(body))
    return bytes(hdr) + body


# ---------------------------------------------------------------- packing

def _src_bytes(src: str) -> bytes:
    hx = SRC.get(src, src)
    if len(hx) % 2:
        hx = "0" + hx
    b = bytes.fromhex(hx)
    if len(b) > 3:
        raise ValueError(f"data source {src} longer than 3 bytes")
    return b


def _image_key(imgs) -> bytes:
    return b"".join(im.tobytes() + struct.pack("<HH", *im.size) for im in imgs)


def pack(face: Face) -> bytes:
    if len(face.id) != 9 or not face.id.isdigit():
        raise ValueError("face id must be exactly 9 digits")
    singles: list = []
    single_idx: dict = {}
    lists: list = []
    list_idx: dict = {}

    def use_single(im):
        k = _image_key([im])
        if k not in single_idx:
            single_idx[k] = len(singles)
            singles.append(im)
        return single_idx[k]

    def use_list(imgs):
        k = _image_key(imgs)
        if k not in list_idx:
            list_idx[k] = len(lists)
            lists.append(imgs)
        return list_idx[k]

    elements = []  # (ref_type, ref_index, x, y)
    widgets = []   # property bytes
    for el in face.elements:
        if isinstance(el, Static):
            elements.append((2, use_single(el.image), el.x, el.y))
            continue
        if isinstance(el, Number):
            if len(el.digits) != 11:
                raise ValueError("number widgets need 11 images (0-9 and minus)")
            prop = bytearray(20)
            sb = _src_bytes(el.source)
            prop[0:len(sb)] = sb
            prop[2] = max(1, el.count)
            prop[3] = 0x10 | ((1 if el.leading_zero else 0) << 2) | (ALIGN[el.align] & 3)
            li = use_list(el.digits)
            prop[8:11] = li.to_bytes(3, "little")
            prop[11] = 3
            prop[13] = el.spacing & 0xFF
            if el.unit is not None:
                si = use_single(el.unit)
                prop[16:19] = si.to_bytes(3, "little")
                prop[19] = 2
        elif isinstance(el, ImageList):
            items = sorted(el.items, key=lambda t: t[0])
            prop = bytearray(16 + 4 * len(items))
            sb = _src_bytes(el.source)
            prop[0:len(sb)] = sb
            prop[3] = 0x20
            li = use_list([im for _, im in items])
            prop[8:11] = li.to_bytes(3, "little")
            prop[11] = 3
            prop[12:15] = (0x200).to_bytes(3, "little")
            for k, (value, _) in enumerate(items):
                struct.pack_into("<H", prop, 16 + 4 * k, value)
        else:
            raise TypeError(el)
        elements.append((7, len(widgets), el.x, el.y))
        widgets.append(bytes(prop))

    single_blocks = [encode_image(im) for im in singles]
    list_blocks = [encode_image_list(imgs) for imgs in lists]
    preview_block = encode_image(face.preview)

    n_defs = len(elements) + len(single_blocks) + len(list_blocks) + len(widgets)
    def_size = n_defs * DEFINITION_SIZE
    prop_size = len(elements) * 16 + sum(len(w) for w in widgets)

    def_start = MAIN_HEADER_SIZE + FACE_HEADER_SIZE
    prop_start = def_start + def_size
    preview_off = prop_start + prop_size
    res_start = preview_off + len(preview_block)

    single_offs, off = [], res_start
    for b in single_blocks:
        single_offs.append(off)
        off += len(b)
    list_offs = []
    for b in list_blocks:
        list_offs.append(off)
        off += len(b)

    # main header
    main = bytearray(MAIN_HEADER_SIZE)
    main[0:4] = MAGIC
    struct.pack_into("<I", main, 0x10, DEVICE_FLAGS)
    struct.pack_into("<HH", main, 0x1C, 1, 1)
    struct.pack_into("<I", main, 0x20, preview_off)
    main[0x28:0x31] = face.id.encode("ascii")
    name = face.name.encode("utf-8")[:60]
    main[0x68:0x68 + len(name)] = name

    # face header: (count, offset) pairs
    fh = bytearray(FACE_HEADER_SIZE)
    struct.pack_into("<I", fh, 4, preview_off)
    o = def_start

    def section(at, count):
        nonlocal o
        struct.pack_into("<II", fh, at, count, o)
        o += count * DEFINITION_SIZE

    section(0x08, len(elements))
    section(0x10, 0)
    section(0x18, len(single_blocks))
    section(0x20, len(list_blocks))
    section(0x28, 0)  # animations
    section(0x30, 0)
    section(0x38, 0)
    section(0x40, len(widgets))
    section(0x48, 0)
    section(0x50, 0)

    # definitions + properties
    data = bytearray(def_size + prop_size)
    d = 0
    p_abs = prop_start

    def definition(index, typ, target, length):
        nonlocal d
        struct.pack_into("<H", data, d, index)
        data[d + 3] = typ
        struct.pack_into("<II", data, d + 8, target, length)
        d += DEFINITION_SIZE

    for k in range(len(elements)):
        definition(k, 0, p_abs, 16)
        p_abs += 16
    for k, b in enumerate(single_blocks):
        definition(k, 2, single_offs[k], len(b))
    for k, b in enumerate(list_blocks):
        definition(k, 3, list_offs[k], len(b))
    for k, w in enumerate(widgets):
        definition(k, 7, p_abs, len(w))
        p_abs += len(w)

    p = def_size
    for typ, ref, x, y in elements:
        data[p:p + 3] = ref.to_bytes(3, "little")
        data[p + 3] = typ
        struct.pack_into("<hh", data, p + 4, x, y)
        p += 16
    for w in widgets:
        data[p:p + len(w)] = w
        p += len(w)

    out = bytes(main) + bytes(fh) + bytes(data) + preview_block + b"".join(single_blocks) + b"".join(list_blocks)
    verify(out)
    return out


# ---------------------------------------------------------------- verification

def decode_image_block(buf: bytes, off: int, length: int) -> list:
    """Decode a single image or image list block back to RGBA images (palette form only)."""
    sign, flag1, flag2 = buf[off], buf[off + 1], buf[off + 2]
    w, h, plen = struct.unpack_from("<HHI", buf, off + 4)
    if IMAGE_HEADER_SIZE + plen != length:
        raise ValueError(f"image block length mismatch at {off:#x}")
    if sign != 0x10:
        raise ValueError(f"unexpected image sign {sign:#x}")
    body = buf[off + IMAGE_HEADER_SIZE: off + length]
    if flag2 == 4:  # list
        n = flag1
        sizes = struct.unpack_from(f"<{n}I", body, 0)
        payloads, q = [], 4 * n
        for s in sizes:
            payloads.append(body[q:q + s])
            q += s
        if q != len(body):
            raise ValueError("image list sizes do not add up")
    else:
        payloads = [body]
    imgs = []
    for pl in payloads:
        if pl[:4] != COMPRESSED_MAGIC:
            raise ValueError("expected compressed payload")
        hdr, = struct.unpack_from("<I", pl, 4)
        raw = rle_v2_decode(pl[8:], hdr >> 4)
        pal, idx = raw[:PALETTE_BYTES], raw[PALETTE_BYTES:]
        if len(idx) != w * h:
            raise ValueError("pixel count mismatch")
        rgba = bytearray(len(idx) * 4)
        for k, i in enumerate(idx):
            b, g, r, a = pal[i * 4:i * 4 + 4]
            rgba[k * 4:k * 4 + 4] = bytes((r, g, b, a))
        imgs.append(Image.frombytes("RGBA", (w, h), bytes(rgba)))
    return imgs


def verify(buf: bytes) -> dict:
    """Structural checks: every table, property and resource stays inside the file and decodes."""
    if buf[:4] != MAGIC:
        raise ValueError("bad magic")
    faces, = struct.unpack_from("<H", buf, 0x1C)
    preview, = struct.unpack_from("<I", buf, 0x20)
    info = {"size": len(buf), "faces": faces, "id": buf[0x28:0x31].decode(), "definitions": 0}
    for f in range(faces):
        fo = MAIN_HEADER_SIZE + f * FACE_HEADER_SIZE
        for at, typ in ((0x08, 0), (0x18, 2), (0x20, 3), (0x28, 4), (0x40, 7)):
            count, toff = struct.unpack_from("<II", buf, fo + at)
            if toff + count * DEFINITION_SIZE > len(buf):
                raise ValueError(f"type-{typ} table outside file")
            for k in range(count):
                do = toff + k * DEFINITION_SIZE
                if buf[do + 3] != typ:
                    raise ValueError(f"section {typ} holds type {buf[do + 3]}")
                target, length = struct.unpack_from("<II", buf, do + 8)
                if target + length > len(buf):
                    raise ValueError(f"type-{typ} definition {k} points outside file")
                if typ in (2, 3):
                    decode_image_block(buf, target, length)
                info["definitions"] += 1
    plen = IMAGE_HEADER_SIZE + struct.unpack_from("<I", buf, preview + 8)[0]
    decode_image_block(buf, preview, plen)
    return info
