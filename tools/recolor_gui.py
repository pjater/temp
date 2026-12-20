"""
Recolors the grey vanilla GUI textures (inventory, crafting, furnace, recipe book,
tabs, icons...) into the CoolMenu dark theme. Runs during the GitHub build only.
The textures are read from the official Minecraft client jar and are only used for
your own private build. Do not publish the resulting jar.
"""
import io
import json
import os
import sys
import urllib.request
import zipfile

import numpy as np
from PIL import Image

VERSION = "1.21.11"
OUT = "src/main/resources"
INCLUDE = (
    "assets/minecraft/textures/gui/container/",
    "assets/minecraft/textures/gui/sprites/",
)
EXCLUDE = (
    "assets/minecraft/textures/gui/sprites/hud/",
    "assets/minecraft/textures/gui/sprites/tooltip/",
)

# luminance -> colour ramp for grey pixels (coloured pixels are left alone)
LUMA = [0.0, 0.22, 0.33, 0.55, 0.78, 1.0]
RAMP = [(5, 6, 15), (10, 13, 27), (22, 28, 52), (9, 12, 24), (17, 21, 42), (96, 116, 190)]


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "coolmenu-build"})
    with urllib.request.urlopen(req, timeout=120) as r:
        return r.read()


def remap(img):
    a = np.array(img.convert("RGBA"), dtype=np.float32)
    rgb = a[..., :3]
    gray = (rgb.max(axis=2) - rgb.min(axis=2)) <= 18
    lum = (0.299 * rgb[..., 0] + 0.587 * rgb[..., 1] + 0.114 * rgb[..., 2]) / 255.0
    out = rgb.copy()
    for ch in range(3):
        mapped = np.interp(lum, LUMA, [c[ch] for c in RAMP])
        out[..., ch] = np.where(gray, mapped, rgb[..., ch])
    a[..., :3] = out
    return Image.fromarray(a.clip(0, 255).astype(np.uint8))


def main():
    manifest = json.loads(fetch("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))
    entry = next(v for v in manifest["versions"] if v["id"] == VERSION)
    meta = json.loads(fetch(entry["url"]))
    jar = zipfile.ZipFile(io.BytesIO(fetch(meta["downloads"]["client"]["url"])))

    count = 0
    for name in jar.namelist():
        if not name.endswith(".png"):
            continue
        if not name.startswith(INCLUDE) or name.startswith(EXCLUDE):
            continue
        target = os.path.join(OUT, name)
        if os.path.exists(target):
            continue  # our own hand-made sprite wins
        img = Image.open(io.BytesIO(jar.read(name)))
        os.makedirs(os.path.dirname(target), exist_ok=True)
        remap(img).save(target)
        count += 1

    if count == 0:
        print("no textures recolored")
        sys.exit(1)

    marker = os.path.join(OUT, "assets/coolmenu/recolored.txt")
    os.makedirs(os.path.dirname(marker), exist_ok=True)
    with open(marker, "w") as f:
        f.write("ok\n")
    print("recolored", count, "textures")


if __name__ == "__main__":
    main()
