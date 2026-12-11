#!/usr/bin/env python3
"""Render PNG icons for the F-Droid repo (CI only; no binaries are committed).

Composites upstream's icons/icon+.color.png onto the M3 launcher background colour
(app/src/custom/res/values/custom_overrides.xml, ic_launcher_background).

Usage: ci/make-icons.py <out.png> [<out2.png> ...]   (requires Pillow)
"""
import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SIZE = 512


def background_colour():
    xml = (ROOT / "app/src/custom/res/values/custom_overrides.xml").read_text()
    m = re.search(r'<color name="ic_launcher_background">#([0-9A-Fa-f]{6})</color>', xml)
    if not m:
        sys.exit("ic_launcher_background not found in custom_overrides.xml")
    return "#" + m.group(1)


def render():
    scale = 4  # supersample for smooth corners
    canvas = Image.new("RGBA", (SIZE * scale, SIZE * scale), (0, 0, 0, 0))
    ImageDraw.Draw(canvas).rounded_rectangle(
        (0, 0, SIZE * scale - 1, SIZE * scale - 1), radius=int(SIZE * scale * 0.22), fill=background_colour())
    canvas = canvas.resize((SIZE, SIZE), Image.LANCZOS)
    logo = Image.open(ROOT / "icons/icon+.color.png").convert("RGBA")
    inner = int(SIZE * 0.72)
    logo = logo.resize((inner, inner), Image.LANCZOS)
    off = (SIZE - inner) // 2
    canvas.alpha_composite(logo, (off, off))
    return canvas


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    icon = render()
    for out in sys.argv[1:]:
        Path(out).parent.mkdir(parents=True, exist_ok=True)
        icon.save(out, optimize=True)
        print("wrote", out)


if __name__ == "__main__":
    main()
