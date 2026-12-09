"""Build all BandLink watchfaces: previews, .bin files, and the app's asset bundle.

Usage (repo root):  python tools/watchface/build.py
Outputs:
  watchfaces/<slug>/preview.png, watchfaces/<slug>/<slug>.bin
  watchfaces/overview.png
  android/app/src/main/assets/watchfaces/index.json, <id>.bin, <id>.png (preview, half size)
"""
from __future__ import annotations

import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from PIL import Image  # noqa: E402

import faces  # noqa: E402
import faces6  # noqa: E402
import xface  # noqa: E402

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
OUT = os.path.join(ROOT, "watchfaces")
ASSETS = os.path.join(ROOT, "android", "app", "src", "main", "assets", "watchfaces")
OLD = os.path.join(ROOT, "android", "app", "src", "main", "assets", "oldfaces")


def main() -> int:
    os.makedirs(OUT, exist_ok=True)
    # Faces that leave the market keep their preview in assets/oldfaces, so the app can still
    # show them when they are on the band.
    os.makedirs(OLD, exist_ok=True)
    if os.path.isdir(ASSETS):
        for name in os.listdir(ASSETS):
            if name.endswith(".png") and not os.path.exists(os.path.join(OLD, name)):
                shutil.copy(os.path.join(ASSETS, name), os.path.join(OLD, name))
        shutil.rmtree(ASSETS)
    os.makedirs(ASSETS)
    index = []
    previews = []
    for build in faces6.ALL:
        result = build()
        face, category, desc = result[:3]
        legend = result[3] if len(result) > 3 else faces.LEGEND.get(face.id, [])
        preview = faces.render_preview(face, getattr(face, "sample", faces.SAMPLE))
        face.preview = preview
        data = xface.pack(face)
        info = xface.verify(data)
        slug = face.name.lower() if face.name.isascii() else "face" + face.id[-3:]
        d = os.path.join(OUT, slug)
        os.makedirs(d, exist_ok=True)
        preview.convert("RGB").save(os.path.join(d, "preview.png"))
        with open(os.path.join(d, slug + ".bin"), "wb") as f:
            f.write(data)
        with open(os.path.join(ASSETS, face.id + ".bin"), "wb") as f:
            f.write(data)
        preview.resize((106, 260), Image.LANCZOS).convert("RGB").save(os.path.join(ASSETS, face.id + ".png"))
        index.append({"id": face.id, "name": face.name, "category": category, "description": desc,
                      "legend": legend, "size": len(data)})
        previews.append(preview)
        print(f"{face.id} {face.name:10s} {category:4s} {len(data) / 1024:7.1f} KB  defs={info['definitions']}")
    for e in index:  # current faces are not "old"
        stale = os.path.join(OLD, e["id"] + ".png")
        if os.path.exists(stale):
            os.remove(stale)
    with open(os.path.join(ASSETS, "index.json"), "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=1)

    cols, gap, pad = 5, 20, 24
    rows = (len(previews) + cols - 1) // cols
    sheet = Image.new("RGB", (pad * 2 + cols * 212 + (cols - 1) * gap, pad * 2 + rows * 520 + (rows - 1) * gap),
                      (18, 18, 18))
    for i, p in enumerate(previews):
        sheet.paste(p.convert("RGB"), (pad + (i % cols) * (212 + gap), pad + (i // cols) * (520 + gap)))
    sheet.save(os.path.join(OUT, "overview.png"))
    print("total", sum(e["size"] for e in index) // 1024, "KB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
