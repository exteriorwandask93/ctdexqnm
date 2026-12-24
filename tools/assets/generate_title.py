"""Paint the Furrynix title panorama offline; the client only pans the texture."""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

out = Path(__file__).resolve().parents[2] / "src/main/resources/assets/furrynixclient/textures/gui/title.png"
rng = np.random.default_rng(402)
w, h = 1920, 1080
y, x = np.mgrid[:h, :w].astype(np.float32)
x /= w
y /= h
horizon = 0.69
stops = [0, .21, .45, .58, horizon, 1]
palette = [(6, 10, 29), (21, 30, 67), (69, 69, 131), (164, 107, 161), (255, 172, 137), (22, 30, 60)]
rgb = np.stack([np.interp(y, stops, channel) for channel in zip(*palette)], axis=-1)
distance = np.hypot((x - .76) * w/h, y - .32)
rgb += np.exp(-distance[:, :, None] * 7) * [126, 84, 66]
rgb += np.clip((.074 - distance[:, :, None]) * h, 0, 1) * [180, 166, 150]
for freq in [3, 8, 17, 36, 80]:
    cloud = Image.fromarray(rng.random((freq * 5, freq), dtype=np.float32)).resize((w, h), Image.Resampling.BICUBIC)
    rgb += ((np.asarray(cloud) - .5) * 44 / np.sqrt(freq) * y)[:, :, None] * [2, 1.5, 2]
image = Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8))
draw = ImageDraw.Draw(image, "RGBA")
for _ in range(1300):
    px, py = rng.integers([0, 0], [w, int(h*.52)])
    a = int(rng.uniform(60, 245) * (1 - py/(h*.52)))
    draw.point((px, py), (219, 237, 255, a))
    if rng.random() < .07:
        draw.ellipse((px-1, py-1, px+1, py+1), (255, 247, 235, a))

# Receding ridgelines and a still lake broken by wind ripples.
for layer, color in enumerate([(100, 84, 143), (70, 65, 119), (45, 49, 95), (28, 34, 68), (15, 22, 46)]):
    ridge = np.full(w, .53 + layer*.045) - .24 * abs(x[0] - .57)
    for power in range(3, 11):
        n = 2**power
        ridge += np.interp(x[0], np.linspace(0, 1, n), rng.normal(size=n)) * .23/n**.82
    points = list(enumerate((ridge*h).astype(int)))
    draw.polygon([(0, h), *points, (w, h)], fill=color)
    if layer >= 3:
        for px, py in points[::3]:
            size = int(rng.random()**3 * (layer-2) * 11 * (1.1 - x[0, px]))
            draw.polygon([(px-3, py+3), (px, py-size), (px+3, py+3)], fill=color)
cut = round(h*horizon)
rgb = np.asarray(image).astype(np.float32)
for row in range(cut, h):
    delta = row - cut
    mirror = max(0, cut - delta + round(rng.normal() * (.5 + delta/32)))
    reflection = np.roll(rgb[mirror], round(rng.normal()*6), axis=0)
    rgb[row] = reflection * (.85 - .5*delta/(h-cut)) + [7, 11, 26]
    rgb[row] += np.exp(-delta/120) * rng.random() * np.array([18, 17, 30])
vignette = np.clip(1 - 1.1*(x-.5)**2 - 1.35*(y-.46)**2, .25, 1)
image = Image.fromarray((rgb * vignette[:, :, None]).clip(0, 255).astype(np.uint8))
image.save(out, optimize=True)
