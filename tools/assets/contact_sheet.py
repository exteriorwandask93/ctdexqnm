#!/usr/bin/env python3
"""Composites every generated sprite over dark and light backgrounds (output stays outside the repo)."""
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SPR = os.path.join(ROOT, "src/main/resources/assets/furrynixclient/textures/gui/sprites")
OUT = sys.argv[1] if len(sys.argv) > 1 else "/tmp/asset_contact_sheet.png"
BGS = [((0x18, 0x20, 0x2D), (255, 255, 255), (0, 0, 0)), ((0xC9, 0xC2, 0xB0), (0x1A, 0x20, 0x2C), (255, 255, 255))]


def tint(img, rgb, mult=1.0):
    a = img.getchannel("A").point(lambda v: int(v * mult))
    out = Image.new("RGBA", img.size, rgb + (0,))
    out.putalpha(a)
    return out


def main():
    files = []
    for d, _, fs in os.walk(SPR):
        for f in sorted(fs):
            if f.endswith(".png"):
                files.append(os.path.join(d, f))
    files.sort()
    halo = {f for f in files if f.endswith("_halo.png")}
    items = [f for f in files if f not in halo]
    cell = 280
    cols = 5
    rows = (len(items) + cols - 1) // cols
    W = cols * cell * 2
    H = rows * cell
    sheet = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    dr = ImageDraw.Draw(sheet)
    for i, f in enumerate(items):
        r, c = divmod(i, cols)
        img = Image.open(f).convert("RGBA")
        hf = f[:-4] + "_halo.png"
        himg = Image.open(hf).convert("RGBA") if hf in halo else None
        rel = os.path.relpath(f, SPR)[:-4]
        for k, (bg, fg, hl) in enumerate(BGS):
            x0, y0 = (c * 2 + k) * cell, r * cell
            dr.rectangle([x0, y0, x0 + cell - 1, y0 + cell - 1], fill=bg + (255,))
            s = 1
            w, h = img.size
            if rel.startswith("glass/") and "noise" not in rel and "stroke" not in rel and "panel" not in rel:
                pass
            if max(w, h) < 100 and not rel.startswith("glass/"):
                s = 3 if max(w, h) < 60 else 2
            im = img.resize((w * s, h * s), Image.NEAREST)
            col = hl if rel.startswith("glass/shadow") or rel.startswith("glass/glow") else fg
            if "panel" in rel:
                col = fg
            tile = Image.new("RGBA", (cell, cell), (0, 0, 0, 0))
            ox, oy = (cell - im.size[0]) // 2, (cell - im.size[1]) // 2
            if ox < 0 or oy < 0:
                im = im.crop((0, 0, min(cell, im.size[0]), min(cell, im.size[1])))
                ox = oy = 0
            if himg is not None:
                hi = himg.resize(im.size, Image.NEAREST)
                tile.alpha_composite(tint(hi, hl, 0.85), (ox, oy))
            tile.alpha_composite(tint(im, col), (ox, oy))
            sheet.alpha_composite(tile, (x0, y0))
            dr.text((x0 + 4, y0 + 2), f"{rel} {w}x{h}", fill=fg + (255,))
    sheet.convert("RGB").save(OUT)
    print(OUT, sheet.size)


if __name__ == "__main__":
    main()
