#!/usr/bin/env python3
"""Generates the menu background particle sprites (white RGBA, shape in alpha).

Run: python3 tools/assets/generate_particles.py
Stdlib only and deterministic. Sprites are tinted at draw time; every shape is supersampled 4x so the edges stay
soft when a particle is drawn only a few GUI pixels wide.
"""
import math
import os
import struct
import zlib

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "furrynixclient",
                   "textures", "gui", "sprites", "particles")
SS = 4


def save(name, size, alpha_fn):
    """alpha_fn takes coordinates in [-1, 1] with (0, 0) at the sprite centre."""
    rows = []
    for py in range(size):
        row = bytearray([0])
        for px in range(size):
            total = 0.0
            for sy in range(SS):
                for sx in range(SS):
                    x = ((px + (sx + 0.5) / SS) / size) * 2.0 - 1.0
                    y = ((py + (sy + 0.5) / SS) / size) * 2.0 - 1.0
                    total += max(0.0, min(1.0, alpha_fn(x, y)))
            row += bytes((255, 255, 255, int(round(total / (SS * SS) * 255))))
        rows.append(bytes(row))
    raw = b"".join(rows)

    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    png = (b"\x89PNG\r\n\x1a\n"
           + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(raw, 9))
           + chunk(b"IEND", b""))
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + ".png"), "wb") as handle:
        handle.write(png)


def smooth(edge0, edge1, value):
    t = max(0.0, min(1.0, (value - edge0) / (edge1 - edge0)))
    return t * t * (3.0 - 2.0 * t)


def soft(x, y):
    """Glow: bright core with a long quadratic falloff."""
    d = math.hypot(x, y)
    if d >= 1.0:
        return 0.0
    halo = (1.0 - d) ** 2
    core = 1.0 - smooth(0.0, 0.34, d)
    return min(1.0, 0.62 * halo + 0.55 * core)


def disc(x, y):
    """Snowflake: nearly solid dot with a feathered rim."""
    return 1.0 - smooth(0.55, 0.95, math.hypot(x, y))


def petal(x, y):
    """Petal: pointed at the stem, round at the tip, with a slightly paler centre line."""
    half = 0.62 * (1.0 - smooth(-0.15, 0.95, y) ** 2) * smooth(-1.0, -0.2, y) ** 0.6
    if half <= 0.0 or abs(y) > 0.96:
        return 0.0
    body = 1.0 - smooth(half - 0.16, half, abs(x))
    vein = 1.0 - 0.10 * (1.0 - smooth(0.0, 0.12, abs(x)))
    return body * vein * (1.0 - smooth(0.80, 0.96, abs(y)))


def spark(x, y):
    """Four-point star: thin crossed rays over a small glow."""
    d = math.hypot(x, y)
    if d >= 1.0:
        return 0.0
    ray = max(math.exp(-(y * 9.0) ** 2) * (1.0 - abs(x)) ** 1.6,
              math.exp(-(x * 9.0) ** 2) * (1.0 - abs(y)) ** 1.6)
    glow = 0.9 * (1.0 - smooth(0.0, 0.42, d))
    return min(1.0, ray + glow) * (1.0 - smooth(0.85, 1.0, d))


if __name__ == "__main__":
    save("soft", 32, soft)
    save("disc", 16, disc)
    save("petal", 32, petal)
    save("spark", 32, spark)
    print("wrote", sorted(os.listdir(OUT)))
