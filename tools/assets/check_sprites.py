"""Sanity checks: sizes, mcmeta presence, halo/edge clipping."""
import glob, os
import numpy as np
from PIL import Image

root = os.path.join(os.path.dirname(__file__), "..", "..", "src/main/resources/assets/furrynixclient/textures/gui/sprites")
for f in sorted(glob.glob(root + "/**/*.png", recursive=True)):
    im = Image.open(f); a = np.asarray(im)[..., 3]
    rel = os.path.relpath(f, root)
    edge = max(a[0].max(), a[-1].max(), a[:, 0].max(), a[:, -1].max())
    meta = os.path.exists(f + ".mcmeta")
    print(f"{rel:28s} {im.size[0]:4d}x{im.size[1]:<4d} logical {im.size[0]//4}x{im.size[1]//4} mcmeta={meta} edgeAlphaMax={edge} rgbWhite={bool((np.asarray(im)[..., :3] == 255).all())}")
