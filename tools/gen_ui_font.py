"""Builds the font of the "Modern" interface style: Montserrat a little heavier than Medium for text, Lucide icons as extra glyphs.

Usage: python tools/gen_ui_font.py <folder with Montserrat-VF.ttf and OFL.txt> <folder with Lucide SVG files and LICENSE>
Needs fonttools, numpy and Pillow. Fonts are drawn without smoothing, so every GUI scale gets its own size.

Writes, relative to src/client/resources/assets/multitiers:
  font/montserrat.ttf, font/ui_<scale>.json, textures/font/ui/icons_<scale>.png; both licences go to licenses/ of the jar
"""
import json
import math
import pathlib
import shutil
import sys
import xml.etree.ElementTree as ET

import numpy as np
from fontTools import subset
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.svgLib.path import parse_path
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from PIL import Image

FONT_DIR, ICON_DIR = map(pathlib.Path, sys.argv[1:3])
RES = pathlib.Path(__file__).resolve().parent.parent / "src/client/resources/assets/multitiers"
SCALES = range(1, 7)
SIZE = 9
FIRST_CODEPOINT = 0xF100
# The order is the order of UiTheme.Icon. "^" turns the picture upside down.
ICONS = ["monitor", "trophy", "arrow-up-down", "palette", "user-search", "search", "chevron-left",
         "chevron-right", "x", "chevron-down", "^chevron-down", "rotate-ccw", "grip-vertical"]


def build_font():
    font = instancer.instantiateVariableFont(TTFont(FONT_DIR / "Montserrat-VF.ttf"), {"wght": 550})
    options = subset.Options(hinting=False, layout_features=[], name_IDs=["*"])
    subsetter = subset.Subsetter(options)
    subsetter.populate(unicodes=[*range(0x20, 0x7F), *range(0xA0, 0x180), *range(0x400, 0x460), 0x490, 0x491,
                                 *range(0x2010, 0x2027), 0x2030, 0x2039, 0x203A, 0x20AC, 0x20BD, 0x2116, 0x2122, 0x2212])
    subsetter.subset(font)
    font.save(RES / "font/montserrat.ttf")


def polylines(svg):
    """Every shape of a Lucide icon as a list of points in its 24x24 box."""
    for el in ET.parse(svg).getroot().iter():
        a = lambda name: float(el.get(name, 0))
        tag = el.tag.split("}")[-1]
        if tag == "circle":
            yield [(a("cx") + a("r") * math.cos(t), a("cy") + a("r") * math.sin(t)) for t in np.linspace(0, 2 * math.pi, 49)]
            continue
        if tag == "line":
            yield [(a("x1"), a("y1")), (a("x2"), a("y2"))]
            continue
        if tag == "rect":
            x, y, w, h, r = a("x"), a("y"), a("width"), a("height"), a("rx")
            d = (f"M{x + r} {y}h{w - 2 * r}a{r} {r} 0 0 1 {r} {r}v{h - 2 * r}a{r} {r} 0 0 1 {-r} {r}"
                 f"h{2 * r - w}a{r} {r} 0 0 1 {-r} {-r}v{2 * r - h}a{r} {r} 0 0 1 {r} {-r}z")
        elif tag == "path":
            d = el.get("d")
        else:
            continue
        pen = DecomposingRecordingPen(None)
        parse_path(d, pen)
        points = []
        for op, args in pen.value:
            if op == "moveTo":
                if points:
                    yield points
                points = [args[0]]
            elif op == "lineTo":
                points.append(args[0])
            elif op in ("curveTo", "qCurveTo"):
                control = np.array([points[-1], *args])
                n = len(control) - 1
                for t in np.linspace(0, 1, 17)[1:]:
                    points.append(tuple(sum(math.comb(n, i) * t ** i * (1 - t) ** (n - i) * control[i] for i in range(n + 1))))
            elif op == "closePath":
                points.append(points[0])
        if points:
            yield points


def draw_icon(name, scale):
    px = 12 * scale
    unit = px / 24
    ys, xs = np.mgrid[0:px, 0:px] + 0.5
    distance = np.full((px, px), 1e9)
    for line in polylines(ICON_DIR / f"{name.lstrip('^')}.svg"):
        for (x0, y0), (x1, y1) in zip(line, line[1:]):
            x0, y0, x1, y1 = (v * unit for v in (x0, y0, x1, y1))
            dx, dy = x1 - x0, y1 - y0
            length = dx * dx + dy * dy
            t = np.clip(((xs - x0) * dx + (ys - y0) * dy) / length, 0, 1) if length else 0
            distance = np.minimum(distance, np.hypot(xs - x0 - t * dx, ys - y0 - t * dy))
    alpha = np.clip(unit + 0.5 - distance, 0, 1)  # the stroke is 2 of 24 wide, so its half is one unit
    return alpha[::-1] if name.startswith("^") else alpha


def main():
    textures = RES / "textures/font/ui"
    textures.mkdir(parents=True, exist_ok=True)
    build_font()
    for scale in SCALES:
        alpha = np.hstack([draw_icon(name, scale) for name in ICONS])
        pixels = np.full((*alpha.shape, 4), 255, np.uint8)
        pixels[..., 3] = np.round(alpha * 255)
        Image.fromarray(pixels).save(textures / f"icons_{scale}.png", optimize=True)
        providers = [
            {"type": "bitmap", "file": f"multitiers:font/ui/icons_{scale}.png", "ascent": 7, "height": 12,
             "chars": ["".join(chr(FIRST_CODEPOINT + i) for i in range(len(ICONS)))]},
            # Capitals are 6.3 high and vanilla ones 7: lift them by about a third, in whole screen pixels.
            {"type": "ttf", "file": "multitiers:montserrat.ttf", "size": SIZE, "oversample": scale,
             "shift": [0, -round(0.35 * scale) / scale]},
            {"type": "reference", "id": "minecraft:default"},
        ]
        (RES / f"font/ui_{scale}.json").write_text(json.dumps({"providers": providers}, indent=2) + "\n", encoding="utf-8")
    for source, name in ((FONT_DIR / "OFL.txt", "montserrat/OFL.txt"), (ICON_DIR / "LICENSE", "lucide/LICENSE")):
        target = RES.parents[1] / "licenses" / name
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, target)


main()
