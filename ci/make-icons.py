#!/usr/bin/env python3
"""Render PNG icons for the F-Droid repo (CI only; no binaries are committed).

Composites upstream's icons/icon+.color.png onto the M3 launcher background colour
(app/src/custom/res/values/custom_overrides.xml, ic_launcher_background).

Usage: ci/make-icons.py <out.png> [<out2.png> ...] [--preview <og.png>]   (requires Pillow)

--preview also writes the 1200x630 image that chats and forums show for a shared link.
"""
import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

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


def render_preview(icon):
    canvas = Image.new("RGB", (1200, 630), "#E6F1F8")
    small = icon.resize((300, 300), Image.LANCZOS)
    canvas.paste(small, (450, 95), small)
    ImageDraw.Draw(canvas).text((600, 490), "baresip+ M3", fill="#12222E", anchor="mm",
                                font=ImageFont.load_default(size=76))
    return canvas


def main():
    outs = sys.argv[1:]
    preview = None
    if "--preview" in outs:
        i = outs.index("--preview")
        if i + 1 >= len(outs):
            sys.exit(__doc__)
        preview = outs[i + 1]
        del outs[i:i + 2]
    if not outs:
        sys.exit(__doc__)
    icon = render()
    if preview:
        Path(preview).parent.mkdir(parents=True, exist_ok=True)
        render_preview(icon).save(preview, optimize=True)
        print("wrote", preview)
    for out in outs:
        Path(out).parent.mkdir(parents=True, exist_ok=True)
        icon.save(out, optimize=True)
        print("wrote", out)


if __name__ == "__main__":
    main()
