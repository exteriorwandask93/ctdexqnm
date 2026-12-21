#!/usr/bin/env python3
"""Generates the menu background pattern sprites (white RGBA, pattern in alpha).

Run: python3 tools/assets/generate_patterns.py
Stdlib only and deterministic (fixed-seed grain). Patterns are pixel-aligned at one texel per GUI pixel so they
stay crisp at every GUI scale (nearest filtering); each image is one seamless tile.
"""
import os
import random
import struct
import zlib

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "furrynixclient",
                   "textures", "gui", "sprites", "pattern")


def save(name, size, alpha_fn):
    rows = []
    for y in range(size):
        row = bytearray([0])
        for x in range(size):
            a = max(0.0, min(1.0, alpha_fn(x, y)))
            row += bytes((255, 255, 255, int(round(a * 255))))
        rows.append(bytes(row))
    raw = b"".join(rows)

    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9))
    png += chunk(b"IEND", b"")
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + ".png"), "wb") as f:
        f.write(png)


def grain():
    rng = random.Random(0x6E01)
    cells = [[rng.random() for _ in range(64)] for _ in range(64)]
    # Sparse speckle: most texels clear, a few bright, a soft mid layer.
    return lambda x, y: (cells[y][x] ** 6) * 0.9 + (0.12 if cells[(y * 7) % 64][(x * 13) % 64] > 0.82 else 0.0)


def dots():
    def fn(x, y):
        dx, dy = x % 8, y % 8
        if dx == 3 and dy == 3:
            return 1.0
        if (dx, dy) in ((2, 3), (4, 3), (3, 2), (3, 4)):
            return 0.28
        return 0.0
    return fn


def blueprint():
    def fn(x, y):
        if x % 32 == 0 or y % 32 == 0:
            return 1.0
        if x % 8 == 0 or y % 8 == 0:
            return 0.38
        return 0.0
    return fn


def hatch():
    def fn(x, y):
        d = (x + y) % 8
        return 1.0 if d == 0 else 0.3 if d in (1, 7) else 0.0
    return fn


def carbon():
    fibre = [0.30, 0.65, 1.0, 0.55]

    def fn(x, y):
        cx, cy = (x // 4) % 2, (y // 4) % 2
        if cx == cy:
            return fibre[y % 4] * 0.85
        return fibre[x % 4] * 0.55
    return fn


def main():
    save("grain", 64, grain())
    save("dots", 32, dots())
    save("blueprint", 32, blueprint())
    save("hatch", 32, hatch())
    save("carbon", 32, carbon())


if __name__ == "__main__":
    main()
