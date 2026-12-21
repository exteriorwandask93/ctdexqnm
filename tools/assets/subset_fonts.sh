#!/usr/bin/env bash
# Run with Python + fontTools. Pin all variable TTFs and OFL texts to the same Google Fonts revision.
set -euo pipefail
cd "$(dirname "$0")/../.."
src=https://raw.githubusercontent.com/google/fonts/ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
for family in Inter Onest Manrope Rubik JetBrainsMono; do
    axes=wght
    if [[ $family == Inter ]]; then axes=opsz,wght; fi
    dir="$(echo "$family" | tr '[:upper:]' '[:lower:]')"
    curl -fSsL --retry 2 "$src/$dir/$family%5B$axes%5D.ttf" -o "$tmp/$family.ttf"
    curl -fSsL --retry 2 "$src/$dir/OFL.txt" | sed 's/[[:space:]]*$//' > "src/main/resources/licenses/OFL-$family.txt"
done

python3 - "$tmp" <<'PY'
import json, sys
from pathlib import Path
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

out = Path("src/main/resources/assets/furrynixclient/font")
ranges = "0020-007E,00A0-017F,0400-045F,0490-0491,2010-2027,2030-203A,20AC,20BD,2116,2190-2195,2212"
options = subset.Options(layout_features=[], hinting=False, name_IDs=["*"], notdef_outline=True)

def save_weight(variable, family, weight, file):
    axes = {a.axisTag: a.defaultValue for a in variable["fvar"].axes}
    font = instantiateVariableFont(variable, dict(axes, wght=weight))
    # Only these subsets receive the UI glyph coverage filter before atlas upload.
    name = "Furrynix Client " + family
    style = {500: "Medium", 600: "SemiBold", 700: "Bold"}[weight]
    ps = f"FurrynixClient{family}-{style}"
    for key, value in {1: name, 2: style, 3: ps, 4: f"{name} {style}", 6: ps, 16: name, 17: style}.items():
        font["name"].setName(value, key, 3, 1, 0x409)
    cutter = subset.Subsetter(options=options)
    cutter.populate(unicodes=subset.parse_unicodes(ranges))
    cutter.subset(font)
    font.save(out / file)

def define(path, file, size, fallback="minecraft:default"):
    dy = -0.167 if path in ("manrope_header", "onest_header") else 0.0
    provider = dict(type="ttf", file="furrynixclient:" + file, size=size, oversample=6.0, shift=[0.0, dy])
    data = dict(providers=[provider, dict(type="reference", id=fallback)])
    (out / (path + ".json")).write_text(json.dumps(data, separators=(",", ":")) + "\n")

for family in ("Inter", "Onest", "Manrope", "Rubik", "JetBrainsMono"):
    variable = TTFont(Path(sys.argv[1]) / (family + ".ttf"), recalcTimestamp=False)
    prefix = "jetbrains_mono" if family == "JetBrainsMono" else family.lower()
    for weight, suffix in ((500, "medium"), (600, "semibold")):
        save_weight(variable, family, weight, prefix + "_" + suffix + ".ttf")
    if family == "Inter":
        save_weight(variable, family, 700, "inter_bold.ttf")
    cap = variable["OS/2"].sCapHeight / variable["head"].unitsPerEm
    for role, size, weight in (("title", 12, "semibold"), ("header", 8, "semibold"),
                               ("body", 9, "medium"), ("caption", 8, "medium"), ("badge", 7, "semibold")):
        # Match Inter's optical height, quantized to FreeType's integer pixel size at 6x.
        size = round(round(6 * size * 0.72754 / cap) / 6, 3)
        base = "ui_" + role
        if family == "Inter":
            define(base, "inter_" + ("bold" if role == "badge" else weight) + ".ttf", size)
        else:
            define(prefix + "_" + role, prefix + "_" + weight + ".ttf", size, "furrynixclient:" + base)

define("ui_mono", "jetbrains_mono_medium.ttf", 8.0)
PY
python3 tools/assets/verify_fonts.py
