"""Build the BandLink band apps (Xiaomi Vela JS quick apps) into .rpk files and bundle them into the Android app.

Needs Node.js and aiot-toolkit under .tools/ in the repo root (see docs). For each folder in bandapps/:
  1. draws its icon (our own artwork) to src/common/icon.png,
  2. runs `aiot build` (debug-signed with the toolkit's debug key),
  3. copies dist/*.rpk to android/app/src/main/assets/bandapps/<package>.rpk and writes index.json.

Usage: python tools/bandapps/build.py
"""
from __future__ import annotations

import json
import math
import os
import shutil
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
APPS = ROOT / "bandapps"
TOOLS = ROOT / ".tools"
ASSETS = ROOT / "android" / "app" / "src" / "main" / "assets" / "bandapps"

RED = (215, 25, 33, 255)
WHITE = (255, 255, 255, 255)
GREY = (142, 142, 142, 255)
SS = 4

# folder -> (description shown in BandLink, whether it talks to the phone)
INFO = {
    "weather": ("天氣：BandLink 傳來的目前天氣、接下來幾小時、這幾天。點最下面可以要求更新。", True),
}


def icon(kind: str) -> Image.Image:
    s = 192 * SS
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([0, 0, s - 1, s - 1], fill=(28, 28, 28, 255))
    c = s / 2
    u = s / 192
    if kind == "weather":
        # red sun behind a white cloud
        d.ellipse([c - 8 * u, c - 62 * u, c + 52 * u, c - 2 * u], fill=RED)
        for x, y, r in ((-30, 18, 26), (2, 2, 34), (34, 20, 24)):
            d.ellipse([c + (x - r) * u, c + (y - r) * u, c + (x + r) * u, c + (y + r) * u], fill=WHITE)
        d.rounded_rectangle([c - 56 * u, c + 14 * u, c + 58 * u, c + 44 * u], radius=int(15 * u), fill=WHITE)
    return img.resize((192, 192), Image.LANCZOS)


def run_aiot(app_dir: Path) -> Path:
    env = dict(os.environ)
    env["PATH"] = os.pathsep.join([str(TOOLS / "node"), str(TOOLS / "aiot" / "node_modules" / ".bin"), env["PATH"]])
    aiot = TOOLS / "aiot" / "node_modules" / ".bin" / "aiot.cmd"
    out = subprocess.run([str(aiot), "build"], cwd=app_dir, env=env, capture_output=True, text=True,
                         encoding="utf-8", errors="replace")
    log = out.stdout + out.stderr
    (app_dir / "build.log").write_text(log, encoding="utf-8")
    if out.returncode != 0 or "build success" not in log:
        print(log[-3000:])
        raise SystemExit(f"aiot build failed for {app_dir.name}")
    for line in log.splitlines():
        if "🟠" in line or "error" in line.lower():
            print("   ", line.strip()[:200])
    rpks = sorted((app_dir / "dist").glob("*.rpk"), key=lambda p: p.stat().st_mtime)
    if not rpks:
        raise SystemExit(f"no rpk for {app_dir.name}")
    return rpks[-1]


def main() -> None:
    # toolkit output has emoji; the Windows console (cp950) cannot print them
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    if ASSETS.exists():
        shutil.rmtree(ASSETS)
    ASSETS.mkdir(parents=True)
    index = []
    for name in INFO:
        app_dir = APPS / name
        manifest = json.loads((app_dir / "src" / "manifest.json").read_text(encoding="utf-8"))
        (app_dir / "src" / "common").mkdir(exist_ok=True)
        icon(name).save(app_dir / "src" / "common" / "icon.png")
        rpk = run_aiot(app_dir)
        dest = ASSETS / (manifest["package"] + ".rpk")
        shutil.copyfile(rpk, dest)
        icon(name).save(ASSETS / (manifest["package"] + ".png"))
        desc, talks = INFO[name]
        index.append({"package": manifest["package"], "name": manifest["name"], "versionCode": manifest["versionCode"],
                      "versionName": manifest["versionName"], "description": desc, "phone": talks,
                      "file": dest.name, "icon": manifest["package"] + ".png"})
        print(f"{manifest['package']:22s} {manifest['name']:6s} {dest.stat().st_size / 1024:7.1f} KB")
    (ASSETS / "index.json").write_text(json.dumps(index, ensure_ascii=False, indent=1), encoding="utf-8")


if __name__ == "__main__":
    sys.exit(main())
