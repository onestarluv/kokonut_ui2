"""Pictures of the trade screens (menu/trade/TradeMenu): ship rows, upgrade rows, buttons, the wait gauge, upgrade steps.

Flat square pieces in the colours of tools/skin_art.py, which must not be imported: it rewrites its own pictures when it
is loaded. Writes bundled-glyphs/trade/*.png and lists them at the end of bundled-glyphs.yml; nothing else is touched.

usage (from Kokonut_UI): py -I -X utf8 tools/trade_art.py
"""
import os
import re

from PIL import Image

RES = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "src", "main", "resources")
WHITE, ACCENT, EDGE = (255, 255, 255), (143, 211, 255), (185, 198, 208)
WIDTH, HALF = 425, 213                 # TradeMenu.ROW_W; a glyph is at most 256 px wide
entries = []


def flat(w, h, color, alpha=1.0):
    return Image.new("RGBA", (w, h), color + (round(255 * alpha),))


def lit(w, h):
    """The ship whose reward waits: the accent fading to the right, a bar at the left edge (skin_art.selected)."""
    img = Image.new("RGBA", (w, h))
    for x in range(w):
        img.paste(ACCENT + (round(255 * (0.44 - 0.32 * x / w)),), (x, 0, x + 1, h))
    img.paste(ACCENT + (255,), (0, 0, 2, h))
    return img


def save(img, name):
    os.makedirs(os.path.join(RES, "bundled-glyphs", "trade"), exist_ok=True)
    img.save(os.path.join(RES, "bundled-glyphs", "trade", name + ".png"))
    entries.append("trade/" + name)


def halves(img, name):
    save(img.crop((0, 0, HALF, img.height)), name + "_0")
    save(img.crop((HALF, 0, WIDTH, img.height)), name + "_1")


halves(flat(WIDTH, 41, WHITE, 0.13), "row")
halves(flat(WIDTH, 41, WHITE, 0.11), "row_off")
halves(lit(WIDTH, 41), "row_on")
halves(flat(WIDTH, 64, WHITE, 0.13), "up")
main = flat(64, 20, WHITE)
main.paste(EDGE + (255,), (0, 18, 64, 20))
save(main, "btn_main")
save(flat(64, 20, WHITE, 0.11), "btn_off")

# The wait gauge: the travel screen's (skin_art.travel, "busy" colours), 64 px wide like the buttons, 62 px to fill.
gauge = Image.new("RGBA", (64, 8), (6, 9, 12, 215))
gauge.paste((58, 66, 74, 255), (1, 1, 63, 7))
gauge.paste((40, 47, 54, 255), (1, 1, 63, 2))
save(gauge, "gauge")
marks = Image.new("RGBA", (64, 8), (0, 0, 0, 0))
for x in (16, 32, 47):
    marks.paste((0, 0, 0, 102), (x, 1, x + 1, 7))
save(marks, "marks")
light, base, dark = (255, 236, 170), (240, 194, 82), (170, 122, 38)
for w in (1, 2, 4, 8, 16, 32):
    fill = Image.new("RGBA", (w, 8), (0, 0, 0, 0))
    fill.paste(base + (255,), (0, 1, w, 7))
    fill.paste(light + (255,), (0, 1, w, 2))
    fill.paste(dark + (255,), (0, 5, w, 7))
    save(fill, f"fill_{w}")
tip = Image.new("RGBA", (1, 8), (0, 0, 0, 0))
tip.paste(light + (255,), (0, 1, 1, 5))
save(tip, "end")

save(flat(14, 8, ACCENT), "step_on")
save(flat(14, 8, WHITE, 0.2), "step_off")

path = os.path.join(RES, "bundled-glyphs.yml")
with open(path, encoding="utf-8", newline="") as f:
    text = f.read()
end = "\r\n" if "\r\n" in text else "\n"
text = re.sub(r"(?m)^  trade/.*\n(?:    .*\n)*", "", text.replace("\r\n", "\n").rstrip("\n") + "\n")
text += "".join(f"  {gid}:\n    ascent: 8\n" for gid in sorted(entries))
with open(path, "w", encoding="utf-8", newline="") as f:
    f.write(text.replace("\n", end))
print(len(entries), "glyphs")
