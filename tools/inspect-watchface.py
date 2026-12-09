"""Print the header fields of Xiaomi watchface .bin/.face files, read-only.

Use it to compare a file made by a watchface tool against a genuine Band 11 face before
installing anything: magic, device flags, id and name must look the same kind.
Header layout from band10-toolkit docs/format.md (reverse engineered, Band 10 "o66"):
  0x00 magic 5A A5 34 12 | 0x10 device flags (u32 LE) | 0x1C face count (u16) |
  0x1E style count (u16) | 0x28 id (ASCII digits) | 0x68 name (60 bytes)

Usage:  python tools/inspect-watchface.py file1.bin [file2.bin ...]
"""
import struct
import sys
import zlib


def cstr(b: bytes, off: int, n: int) -> str:
    raw = b[off:off + n].split(b"\x00", 1)[0]
    if raw[:4] == b"\xff\xff\xff\xff":
        return "(localized / none)"
    return raw.decode("utf-8", "replace")


def inspect(path: str) -> None:
    with open(path, "rb") as f:
        b = f.read()
    print(f"== {path}")
    print(f"   size        {len(b)} bytes, crc32 {zlib.crc32(b):08x}")
    if len(b) < 0xA8:
        print("   too small for a watchface header")
        return
    print(f"   magic       {b[0:4].hex(' ')}"
          + ("  (5A A5 = v2 style, BandLink can install)" if b[0:2] == b"\x5a\xa5" else ""))
    if b[0:8] == bytes([0, 0, 6, 7, 0, 2, 0, 1]):
        print("   format      v3 header (no id; BandLink refuses these)")
        return
    if b[0:2] != b"\x5a\xa5":
        print("   format      unknown, not a watchface BandLink knows")
        return
    flags, = struct.unpack_from("<I", b, 0x10)
    faces, styles = struct.unpack_from("<HH", b, 0x1C)
    print(f"   0x04..0x0F  {b[4:16].hex(' ')}")
    print(f"   dev flags   0x{flags:08x}   (band10-toolkit: Band 10 usually 0x00000800)")
    print(f"   0x14..0x1B  {b[0x14:0x1C].hex(' ')}")
    print(f"   faces/style {faces} / {styles}")
    print(f"   0x20..0x27  {b[0x20:0x28].hex(' ')}")
    print(f"   id          {cstr(b, 0x28, 0x40)!r}")
    print(f"   name        {cstr(b, 0x68, 60)!r}")
    print(f"   0xA4..0xA7  {b[0xA4:0xA8].hex(' ')}")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(1)
    for p in sys.argv[1:]:
        inspect(p)
