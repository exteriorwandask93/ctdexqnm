#!/usr/bin/env python3
"""Generates the furrynixclient GUI sprites (white RGBA, shape in alpha).

Run: python3 tools/assets/generate_sprites.py
Deterministic: all geometry is analytic and the noise texture uses a fixed seed.
Rendering is done at SS x the final texel grid and box-downsampled (analytic-style coverage).
"""
import json
import math
import os

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "furrynixclient",
                   "textures", "gui", "sprites")
TEX = 4    # texels per logical pixel
SS = 4     # supersampling per texel
SW = 1.25  # icon stroke weight (logical px)


def save(path, alpha, mcmeta=None):
    """alpha: float array 0..1 at texture resolution."""
    full = os.path.join(OUT, path + ".png")
    os.makedirs(os.path.dirname(full), exist_ok=True)
    a = np.clip(np.rint(alpha * 255.0), 0, 255).astype(np.uint8)
    rgba = np.empty(a.shape + (4,), np.uint8)
    rgba[..., :3] = 255
    rgba[..., 3] = a
    Image.fromarray(rgba, "RGBA").save(full, optimize=True)
    if mcmeta is not None:
        with open(full + ".mcmeta", "w") as f:
            json.dump(mcmeta, f, separators=(",", ":"))
            f.write("\n")


def nine_slice(w, h, border):
    return {"gui": {"scaling": {"type": "nine_slice", "width": w, "height": h,
                                "border": border, "stretch_inner": True}}}


def down(mask, factor=SS):
    h, w = mask.shape
    return mask.reshape(h // factor, factor, w // factor, factor).astype(np.float32).mean(axis=(1, 3))


class Grid:
    """Supersampled coordinate grid in logical units."""

    def __init__(self, lw, lh):
        self.n = TEX * SS
        xs = (np.arange(lw * self.n) + 0.5) / self.n
        ys = (np.arange(lh * self.n) + 0.5) / self.n
        self.x, self.y = np.meshgrid(xs, ys)

    def rrect_sdf(self, x0, y0, x1, y1, r):
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        hw, hh = (x1 - x0) / 2, (y1 - y0) / 2
        r = min(r, hw, hh)
        qx = np.abs(self.x - cx) - (hw - r)
        qy = np.abs(self.y - cy) - (hh - r)
        out = np.hypot(np.maximum(qx, 0), np.maximum(qy, 0))
        inn = np.minimum(np.maximum(qx, qy), 0)
        return out + inn - r

    def rrect(self, x0, y0, x1, y1, r):
        return self.rrect_sdf(x0, y0, x1, y1, r) <= 0

    def rrect_outline(self, x0, y0, x1, y1, r, w=SW):
        """Outline of width w on the inside edge of the rounded rect."""
        return self.rrect(x0, y0, x1, y1, r) & ~self.rrect(x0 + w, y0 + w, x1 - w, y1 - w, max(r - w, 0.3))

    def circle(self, cx, cy, r):
        return np.hypot(self.x - cx, self.y - cy) <= r

    def seg_dist(self, a, b):
        ax, ay = a
        bx, by = b
        dx, dy = bx - ax, by - ay
        l2 = dx * dx + dy * dy
        t = ((self.x - ax) * dx + (self.y - ay) * dy) / l2 if l2 else 0.0
        t = np.clip(t, 0, 1)
        return np.hypot(self.x - (ax + t * dx), self.y - (ay + t * dy))

    def stroke(self, pts, w=SW, closed=False):
        pts = list(pts)
        pairs = list(zip(pts[:-1], pts[1:]))
        if closed:
            pairs.append((pts[-1], pts[0]))
        d = None
        for a, b in pairs:
            s = self.seg_dist(a, b)
            d = s if d is None else np.minimum(d, s)
        return d <= w / 2

    def ring(self, cx, cy, r, w=SW):
        return np.abs(np.hypot(self.x - cx, self.y - cy) - r) <= w / 2

    def arc(self, cx, cy, r, a0, a1, w=SW, step=2.0):
        n = max(2, int(abs(a1 - a0) / step) + 1)
        pts = []
        for i in range(n):
            a = math.radians(a0 + (a1 - a0) * i / (n - 1))
            pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
        return self.stroke(pts, w)

    def polygon(self, pts):
        img = Image.new("L", (self.x.shape[1], self.x.shape[0]), 0)
        ImageDraw.Draw(img).polygon([(px * self.n, py * self.n) for px, py in pts], fill=255)
        return np.asarray(img) > 127


def star(cx, cy, r_out, r_in, points, rot=-90.0):
    pts = []
    for i in range(points * 2):
        r = r_out if i % 2 == 0 else r_in
        a = math.radians(rot + i * 180.0 / points)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


# ---------------------------------------------------------------- glass panels
def gen_panels():
    for r in (2, 3, 4, 5, 6, 8, 10):
        L = 2 * r + 4
        g = Grid(L, L)
        outer = g.rrect(0, 0, L, L, r)
        save(f"glass/panel_r{r}", down(outer), nine_slice(L, L, r))

        ring = outer & ~g.rrect(1, 1, L - 1, L - 1, max(r - 1, 0.5))
        a = down(ring)
        h = a.shape[0]
        t = np.arange(h) / (h - 1)
        grad = np.where(t <= 0.5, 1.0 - 0.6 * (t / 0.5), 0.4 - 0.2 * ((t - 0.5) / 0.5))
        save(f"glass/stroke_r{r}", a * grad[:, None], nine_slice(L, L, r))
        # Flat-alpha outline for focus, selection and validation rings.
        save(f"glass/ring_r{r}", a, nine_slice(L, L, r))


def gen_shadows():
    for name, E, r in (("shadow_card", 8, 8), ("shadow_popover", 12, 8),
                       ("shadow_modal", 20, 10), ("glow_r6", 6, 6)):
        S = 2 * (E + r) + 4
        g = Grid(S, S)
        inner = down(g.rrect(E, E, S - E, S - E, r))
        sigma = (E / 2.5) * TEX
        blurred = ndimage.gaussian_filter(inner, sigma, mode="constant", cval=0.0)
        save(f"glass/{name}", blurred * (1.0 - inner), nine_slice(S, S, E + r))


def gen_noise():
    rng = np.random.RandomState(1337)
    cells = rng.randint(0, 256, size=(64, 64)).astype(np.float32) / 255.0
    save("glass/noise", np.kron(cells, np.ones((2, 2), np.float32)),
         {"gui": {"scaling": {"type": "tile", "width": 64, "height": 64}}})


# ----------------------------------------------------------------------- icons
def icon_masks():
    g = Grid(12, 12)
    I = {}
    c = 6.0

    I["appearance"] = g.ring(c, c, 4.4) | (g.circle(c, c, 4.4) & (g.x <= c))

    I["hud"] = (g.rrect_outline(1.0, 2.2, 11.0, 9.8, 1.6) |
                g.stroke([(c, 4.5), (c, 7.5)], 1.0) | g.stroke([(4.5, c), (7.5, c)], 1.0))

    # Sun rising over a horizon: the sky, time-of-day and lighting tab.
    I["visuals"] = ((g.ring(c, 7.4, 2.7) & (g.y <= 7.4)) | g.stroke([(1.3, 7.7), (10.7, 7.7)]) |
                    g.stroke([(3.5, 10.1), (8.5, 10.1)], 1.0) | g.stroke([(c, 1.4), (c, 2.7)], 1.0) |
                    g.stroke([(2.1, 3.2), (3.0, 4.1)], 1.0) | g.stroke([(9.9, 3.2), (9.0, 4.1)], 1.0))

    I["search"] = g.ring(5.0, 5.0, 3.5) | g.stroke([(7.7, 7.7), (10.6, 10.6)])
    I["close"] = g.stroke([(2.9, 2.9), (9.1, 9.1)]) | g.stroke([(9.1, 2.9), (2.9, 9.1)])

    back_ring = g.rrect_outline(4.0, 1.2, 10.8, 8.0, 1.5)
    front_out = g.rrect_sdf(1.2, 4.0, 8.0, 10.8, 1.5)
    I["copy"] = (back_ring & ~(front_out <= 1.0)) | g.rrect_outline(1.2, 4.0, 8.0, 10.8, 1.5)

    I["chevron_down"] = g.stroke([(3.0, 4.5), (6.0, 7.5), (9.0, 4.5)])
    I["check"] = g.stroke([(2.2, 6.4), (4.8, 9.0), (9.8, 3.2)])

    I["warning"] = (g.stroke([(6.0, 1.9), (10.6, 9.9), (1.4, 9.9)], closed=True) |
                    g.stroke([(6.0, 4.6), (6.0, 6.9)]) | g.circle(6.0, 8.5, 0.7))

    I["error"] = g.ring(c, c, 4.4) | g.stroke([(4.4, 4.4), (7.6, 7.6)]) | g.stroke([(7.6, 4.4), (4.4, 7.6)])
    I["info"] = g.ring(c, c, 4.4) | g.circle(c, 3.9, 0.75) | g.stroke([(c, 5.6), (c, 8.4)])
    I["spinner"] = g.arc(c, c, 4.4, 0, 270)

    I["folder"] = g.stroke([(1.5, 2.6), (4.7, 2.6), (5.9, 4.1), (10.5, 4.1), (10.5, 9.6), (1.5, 9.6)],
                           closed=True)

    tray = g.stroke([(1.8, 8.0), (1.8, 10.2), (10.2, 10.2), (10.2, 8.0)])
    I["download"] = g.stroke([(c, 1.5), (c, 6.6)]) | g.stroke([(3.4, 4.2), (c, 6.8), (8.6, 4.2)]) | tray

    I["undo"] = (g.stroke([(2.7, 4.4), (7.0, 4.4)]) | g.arc(7.0, 7.0, 2.6, -90, 90) |
                 g.stroke([(7.0, 9.6), (4.2, 9.6)]) | g.stroke([(4.7, 2.4), (2.5, 4.4), (4.7, 6.4)]))

    # ---- 0.1.7 command bar, sidebar and module icons
    def outline(filled, w=SW):
        return filled & ~ndimage.binary_erosion(filled, iterations=int(round(w * g.n)))

    I["star"] = g.stroke(star(c, 6.3, 4.7, 2.15, 5), 1.05, closed=True)
    I["star_filled"] = g.polygon(star(c, 6.3, 5.1, 2.35, 5))

    sun = g.ring(c, c, 2.3)
    for i in range(8):
        a = math.radians(i * 45.0)
        sun |= g.stroke([(c + 3.8 * math.cos(a), c + 3.8 * math.sin(a)), (c + 5.0 * math.cos(a), c + 5.0 * math.sin(a))], 1.0)
    I["sun"] = sun
    I["moon"] = outline(g.circle(5.6, 6.3, 4.5) & ~g.circle(8.6, 3.9, 4.1), 1.15)


    I["expand"] = (g.stroke([(7.0, 2.1), (9.9, 2.1), (9.9, 5.0)]) | g.stroke([(9.7, 2.3), (6.8, 5.2)]) |
                   g.stroke([(5.0, 9.9), (2.1, 9.9), (2.1, 7.0)]) | g.stroke([(2.3, 9.7), (5.2, 6.8)]))
    I["collapse"] = (g.stroke([(6.9, 2.3), (6.9, 5.1), (9.7, 5.1)]) | g.stroke([(7.1, 4.9), (10.0, 2.0)]) |
                     g.stroke([(5.1, 9.7), (5.1, 6.9), (2.3, 6.9)]) | g.stroke([(4.9, 7.1), (2.0, 10.0)]))
    I["sidebar"] = g.rrect_outline(1.2, 2.0, 10.8, 10.0, 1.7) | g.stroke([(4.7, 2.5), (4.7, 9.5)], 1.0)
    I["grid"] = (g.rrect_outline(1.4, 1.4, 5.3, 5.3, 1.1, 1.1) | g.rrect_outline(6.7, 1.4, 10.6, 5.3, 1.1, 1.1) |
                 g.rrect_outline(1.4, 6.7, 5.3, 10.6, 1.1, 1.1) | g.rrect_outline(6.7, 6.7, 10.6, 10.6, 1.1, 1.1))
    I["interface"] = (g.stroke([(1.6, 3.7), (10.4, 3.7)], 1.0) | g.circle(7.9, 3.7, 1.55) |
                      g.stroke([(1.6, 8.3), (10.4, 8.3)], 1.0) | g.circle(4.1, 8.3, 1.55))
    I["keyboard"] = (g.rrect_outline(1.0, 2.9, 11.0, 9.1, 1.5, 1.1) | g.circle(3.5, 5.1, 0.55) | g.circle(c, 5.1, 0.55) |
                     g.circle(8.5, 5.1, 0.55) | g.stroke([(4.1, 7.1), (7.9, 7.1)], 0.9))
    cloud = (g.circle(3.9, 7.5, 2.5) | g.circle(6.5, 5.5, 3.1) | g.circle(8.9, 7.7, 2.2) |
             g.rrect(3.9, 6.6, 8.9, 10.0, 0.4))
    I["cloud"] = outline(cloud & (g.y <= 10.0), 1.15)
    I["clock"] = g.ring(c, c, 4.6) | g.stroke([(c, 3.5), (c, c), (7.9, 7.2)], 1.0)
    I["sparkle"] = g.polygon(star(5.2, 6.6, 4.6, 1.35, 4)) | g.polygon(star(9.6, 2.9, 2.2, 0.65, 4))
    drop = g.circle(c, 7.3, 3.5) | g.polygon([(c, 1.2), (2.9, 6.0), (9.1, 6.0)])
    I["drop"] = outline(drop, 1.15)
    I["layers"] = (g.stroke([(c, 1.6), (10.6, 4.4), (c, 7.2), (1.4, 4.4)], closed=True) |
                   g.stroke([(1.4, 7.4), (c, 10.2), (10.6, 7.4)]))
    I["play"] = g.polygon([(3, 1.5), (10.5, 6), (3, 10.5)])
    I["pause"] = g.stroke([(4, 2.8), (4, 9.2)], 2.2) | g.stroke([(8, 2.8), (8, 9.2)], 2.2)
    I["next"] = g.polygon([(2, 2), (8, 6), (2, 10)]) | g.stroke([(9.5, 2.8), (9.5, 9.2)], 1.8)
    I["previous"] = np.fliplr(I["next"])
    return I


def gen_icons():
    for name, m in icon_masks().items():
        save(f"icons/{name}", down(m))


def gen_brand():
    # 11x6 grid so the strokes stay sharp even in the compact watermark.
    glyphs = ["11111001111", "11000011000", "11110011000",
              "11000011000", "11000011000", "11000001111"]
    mask = np.array([[int(px) for px in row] for row in glyphs], dtype=np.uint8)
    save("fc", mask.repeat(TEX, axis=0).repeat(TEX, axis=1))
    icon = Image.new("RGBA", (128, 128))
    ImageDraw.Draw(icon).rounded_rectangle((0, 0, 127, 127), 32, "#4168FF")
    icon.paste("white", (20, 40, 108, 88), Image.fromarray(mask * 255).resize((88, 48), Image.Resampling.NEAREST))
    icon.save(os.path.join(OUT, "..", "..", "..", "icon.png"))


def main():
    gen_brand()
    gen_panels()
    gen_shadows()
    gen_noise()
    gen_icons()
    print("sprites written to", OUT)


if __name__ == "__main__":
    main()
