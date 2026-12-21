"""Check every bundled static TTF, including the symbols used in slider and HUD values."""
import sys
from pathlib import Path
from fontTools.ttLib import TTFont

root = Path(__file__).resolve().parents[2]
folder = Path(sys.argv[1]) if len(sys.argv) > 1 else root / "src/main/resources/assets/furrynixclient/font"
required = set(range(0x20, 0x7F)) | set(range(0x410, 0x450)) | set(map(ord, "ЁёҐґ°·—…₽№€−"))
fonts = sorted(folder.glob("*.ttf"))
if not fonts:
    sys.exit(f"No TTFs in {folder}")
for path in fonts:
    with TTFont(path) as font:
        missing = sorted(required - font.getBestCmap().keys())
        name = font["name"].getBestFamilyName()
        if missing or "glyf" not in font or "fvar" in font or not name.startswith("Furrynix Client "):
            sys.exit(f"Invalid static UI font: {path} ({name}), missing: {list(map(hex, missing))}")
        print(path.name, name, font["OS/2"].usWeightClass, path.stat().st_size)
