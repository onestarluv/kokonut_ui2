"""The look of every screen except the vanilla-style ones (menu/style/Skin): no window, a dark field that fades out over
the game picture, flat square pieces in white and one light blue accent. The furniture workbench, the shipping bin and
the waystone keep their grey container look (tools/dex_glyphs.py, shipping_art.py, waystone_art.py); the blacksmith and
the main menu have their own scripts.

Run it after tools/dex_glyphs.py: it redraws the shared pieces (buttons, slots,
bars, rows) under the same names and sizes, adds the fields (skin/*) and the shop and travel pieces, and removes the
pictures of the old book look. It then lists its glyphs in bundled-glyphs.yml.

The text shader discards pixels under 10 % alpha (27/255), so fades are dithered into that step (visible()). Glyphs are
at most 256 px each way and at least 8 px high.

usage (from Kokonut_UI): py -I -X utf8 tools/skin_art.py
"""
import math
import os
import re

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
OUT = os.path.join(RES, "bundled-glyphs")
WHITE, SHADE, ACCENT = (255, 255, 255), (10, 17, 24), (143, 211, 255)
DIM, DARK, EDGE = (169, 180, 190), (20, 34, 46), (185, 198, 208)
GREEN, RED, GOLD = (155, 224, 122), (255, 143, 134), (247, 212, 136)
BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
FAINT = 0.11                           # the weakest flat fill the shader keeps
MARGIN = 16                            # Skin.MARGIN: the fields fade out beside the screens' 456 (480) px
FIELD_W, FIELD_H, SHOP_W = 456 + 2 * MARGIN, 292, 480 + 2 * MARGIN
entries = {}


def save(img, gid, offsets=None, ascent=None):
    if img.width > 256 or img.height > 256:
        raise ValueError(f"{gid}: {img.size} exceeds 256 px")
    if img.height < 8:
        pad = Image.new("RGBA", (img.width, 8), (0, 0, 0, 0))
        pad.paste(img, (0, 0))
        img = pad
    path = os.path.join(OUT, gid + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    entries[gid] = (offsets, ascent)


def visible(alpha, x, y):
    alpha *= 255
    if alpha >= 27:
        return min(255, round(alpha))
    return 27 if alpha / 27 > (BAYER[y % 4][x % 4] + 0.5) / 16 else 0


def ease(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def field(w, h, color, alpha, ox=0, oy=0):
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            px[x, y] = color + (visible(alpha(x + ox, y + oy), x + ox, y + oy),)
    return img


def flat(w, h, color, alpha=1.0):
    return Image.new("RGBA", (w, h), color + (round(255 * alpha),))


def frame(img, color, alpha=1.0, width=1):
    d = ImageDraw.Draw(img)
    for i in range(width):
        d.rectangle([i, i, img.width - 1 - i, img.height - 1 - i], outline=color + (round(255 * alpha),))
    return img


def bits(rows, color, size=None, at=(0, 0)):
    img = Image.new("RGBA", size or (len(rows[0]), len(rows)), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c == "#":
                img.putpixel((x + at[0], y + at[1]), color + (255,))
    return img


# ---- fields (Skin.Field: the seams must match) ----

def edge(i, size, fade):
    return ease(min(i, size - 1 - i) / fade)


def tiles(name, w, seams, h, alpha):
    ys = [0, *seams, h]
    for row in range(len(ys) - 1):
        for col in range(2):
            y, height = ys[row], ys[row + 1] - ys[row]
            save(field(w // 2, height, SHADE, alpha, col * w // 2, y), f"skin/{name}_{row}_{col}", offsets=[y % 9])


def over(a, b):
    return 1 - (1 - a) * (1 - b)


def fields():
    w, h = FIELD_W, FIELD_H
    around = lambda x, y, hh=h: edge(x, w, 14) * edge(y, hh, 6)
    column = lambda x, y, right, hh: ease(x / 14) * ease((MARGIN + right - x) / 26) * edge(y, hh, 6)
    tiles("two", w, [256], h, lambda x, y: over(0.66 * around(x, y), 0.40 * column(x, y, 236, h)))
    tiles("one", w, [256], h, lambda x, y: 0.76 * around(x, y))
    tiles("dex", w, [234], h, lambda x, y: 0.78 * around(x, y))
    tiles("tall", w, [198], 342, lambda x, y: 0.78 * around(x, y, 342))
    tiles("shop", SHOP_W, [256], h, lambda x, y: over(0.58 * edge(x, SHOP_W, 14) * edge(y, h, 6),
                                                      0.52 * ease(x / 14) * ease((MARGIN + 214 - x) / 40) * edge(y, h, 6)))
    tiles("gear", SHOP_W, [256], h, lambda x, y: over(0.66 * edge(x, SHOP_W, 14) * edge(y, h, 6),
                                                      0.40 * ease(x / 14) * ease((MARGIN + 258 - x) / 8) * edge(y, h, 6)))


# ---- shared pieces ----

def buttons():
    for kind, widths in {"paper": (20, 24, 36, 52, 64, 98, 100), "off": (36, 46, 60, 98, 100), "dark": (36, 64),
                         "green": (46, 60, 98, 100)}.items():
        for w in widths:
            save(button(kind, w), f"dex/ui/btn_{kind}_{w}")


def button(kind, w, h=20):
    if kind == "green":                # the main action: white with dark text (Skin.on)
        img = flat(w, h, WHITE)
        img.paste(EDGE + (255,), (0, h - 2, w, h))
        return img
    if kind == "dark":                 # the open one of a group
        img = flat(w, h, ACCENT, 0.30)
        img.paste(ACCENT + (255,), (0, h - 2, w, h))
        return img
    return flat(w, h, WHITE, 0.16 if kind == "paper" else FAINT)


def selected(w, h):
    """A chosen row: the accent fading to the right, with a bar at its left edge."""
    img = field(w, h, ACCENT, lambda x, y: 0.44 - 0.32 * x / w)
    img.paste(ACCENT + (255,), (0, 0, 2, h))
    return img


def hairline(w, alpha=0.40):
    return field(w, 1, WHITE, lambda x, y: max(FAINT, alpha * min(1, (w - x) / (w / 2))))


def bars():
    for w in (100, 108, 158, 200):
        save(flat(w, 5, WHITE, 0.18), f"dex/ui/bar_{w}")
    for piece in (1, 2, 4, 8, 16, 32, 64, 128):
        save(flat(piece, 3, ACCENT), f"dex/ui/fill_{piece}")
        save(flat(piece, 1, WHITE), f"skin/line_{piece}")
        save(flat(piece, 3, WHITE, 0.42), f"dex/ui/seen_{piece}")
        save(flat(piece, 3, GOLD), f"skill/ui/xp_{piece}")


QUESTION = [".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."]
LENS = [".###...", "#...#..", "#...#..", "#...#..", ".###...", "....##.", ".....##"]


def slots():
    save(flat(20, 20, WHITE, 0.12), "dex/ui/slot_normal")
    save(frame(flat(20, 20, ACCENT, 0.32), ACCENT), "dex/ui/slot_selected")
    locked = flat(20, 20, WHITE, 0.12)
    locked.alpha_composite(bits(QUESTION, DIM), (8, 7))
    save(locked, "dex/ui/slot_locked")
    save(flat(36, 36, WHITE, 0.12), "menu/ui/well")
    save(frame(flat(36, 36, ACCENT, 0.32), ACCENT), "menu/ui/well_selected")


def search(w):
    img = Image.new("RGBA", (w, 18), (0, 0, 0, 0))
    img.alpha_composite(bits(LENS, DIM), (1, 5))
    img.alpha_composite(hairline(w, 0.45), (0, 17))
    return img


def panels():
    for gid, w, h in (("quest/ui/panel_list", 200, 83), ("quest/ui/panel_detail", 200, 122), ("quest/ui/panel_bottom", 200, 98),
                      ("dex/ui/frame_138", 138, 72), ("dex/ui/frame_158", 158, 110)):
        save(flat(w, h, (0, 0, 0), 0.24), gid)
    save(flat(200, 46, WHITE, 0.12), "quest/ui/speech_200")
    save(flat(188, 13, WHITE, 0.12), "quest/ui/strip_188")
    save(flat(194, 13, WHITE, 0.12), "quest/ui/group_194")
    save(selected(194, 14), "quest/ui/row_194")
    save(selected(108, 18), "dex/ui/row_108")
    for gid, w in (("dex/ui/rule_108", 108), ("dex/ui/rule_138", 138), ("shop/ui/divider_200", 200), ("quest/ui/rule_188", 188)):
        save(hairline(w), gid)
    save(search(158), "dex/ui/field_158")
    save(search(176), "menu/ui/field_176")
    # The stage behind a worn title, skin or pet: dark with a little light on the ground.
    stage = field(200, 88, (0, 0, 0), lambda x, y: 0.34)
    light = Image.new("RGBA", (200, 88))
    for y in range(88):
        for x in range(200):
            a = 0.30 * max(0.0, 1 - math.hypot((x - 99.5) / 92, (y - 74) / 26)) ** 1.4
            light.putpixel((x, y), ACCENT + (round(255 * a),))
    stage.alpha_composite(light)
    save(stage, "dex/ui/frame_field")
    save(flat(6, 6, WHITE, 0.22), "dex/ui/pip_off")
    save(flat(6, 6, ACCENT), "dex/ui/pip_on")
    for state, color in {"active": GOLD, "ready": GREEN, "offered": WHITE, "done": (110, 122, 132)}.items():
        save(flat(5, 5, color), f"quest/ui/dot_{state}")


def settings():
    """A setting that is on lights its whole row like a chosen row; one that is off stays in the dark."""
    lit = selected(428, 30)
    for half in (0, 1):
        save(lit.crop((214 * half, 0, 214 * half + 214, 30)), f"menu/ui/setting_on_{half}")
        save(flat(214, 30, WHITE, FAINT), f"menu/ui/setting_row_{half}")
    save(selected(212, 24), "menu/ui/setting_cell_on")
    save(flat(212, 24, WHITE, FAINT), "menu/ui/setting_cell")


# ---- skill tree, gem ----

def skill():
    save(bits(["......##", ".....##.", "##..##..", ".####...", "..##...."], GREEN, (8, 8), (0, 1)), "skill/ui/check")
    save(bits(["#....#", ".#..#.", "..##..", "..##..", ".#..#.", "#....#"], RED, (8, 8), (1, 1)), "skill/ui/cross")
    for state, color, alpha in (("off", WHITE, 0.26), ("on", ACCENT, 1.0)):
        fill = color + (round(255 * alpha),)
        for span in (60, 120):
            for side in "lr":          # down from the parent, across, down to the child (2 px wide)
                img = Image.new("RGBA", (span + 2, 9), (0, 0, 0, 0))
                img.paste(fill, (0, 3, span + 2, 5))
                parent, child = (span, 0) if side == "l" else (0, span)
                img.paste(fill, (parent, 0, parent + 2, 3))
                img.paste(fill, (child, 5, child + 2, 9))
                save(img, f"skill/ui/edge_{state}_{side}{span}")
        save(flat(2, 9, color, alpha), f"skill/ui/edge_{state}_v9")
    node = {"on": frame(flat(36, 36, ACCENT, 0.38), ACCENT, width=2), "open": frame(flat(36, 36, WHITE, 0.16), WHITE, 0.75),
            "locked": flat(36, 36, WHITE, 0.12)}
    key = {"on": frame(flat(8, 8, ACCENT, 0.38), ACCENT, width=2), "open": frame(flat(8, 8, WHITE, 0.16), WHITE, 0.75),
           "locked": flat(8, 8, WHITE, 0.16)}
    for state in node:
        save(node[state], f"skill/ui/node_{state}")
        save(key[state], f"skill/ui/key_{state}")
    save(frame(flat(36, 36, ACCENT, 0.20), ACCENT, 0.55), "skill/ui/hub")
    ring = Image.new("RGBA", (36, 36), (0, 0, 0, 0))   # four corners around the node that is shown above
    d = ImageDraw.Draw(ring)
    for x in (0, 35):
        for y in (0, 35):
            dx, dy = (1 if x == 0 else -1), (1 if y == 0 else -1)
            for t in (0, 1):
                d.line([x, y + dy * t, x + dx * 9, y + dy * t], fill=WHITE + (255,))
                d.line([x + dx * t, y, x + dx * t, y + dy * 9], fill=WHITE + (255,))
    save(ring, "skill/ui/ring")


def gem():
    """The empty and the missed facet: the good and bad ones (dex_glyphs.py) read well on dark."""
    for name, rim, fill in (("empty", WHITE + (110,), WHITE + (31,)), ("miss", (120, 130, 140, 255), (44, 52, 60, 255))):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y in range(16):
            for x in range(16):
                r = abs(x - 7.5) + abs(y - 7.5)
                if r <= 5:
                    img.putpixel((x, y), rim if r > 4 else fill)
        save(img, f"gem/ui/facet_{name}")


# ---- shop, travel ----

CHEV = ["#...", ".#..", "..#.", "...#", "..#.", ".#..", "#..."]


def lists():
    """The shop's and the travel screen's pieces."""
    save(selected(190, 22), "skin/row_190")
    save(selected(206, 22), "skin/row_206")
    save(selected(206, 14), "skin/row_206_14")
    save(selected(206, 26), "skin/row_206_26")
    save(bits(LENS, DIM), "skin/lens")
    save(hairline(180, 0.45), "skin/line_180")
    save(hairline(248), "skin/line_248")
    save(bits(CHEV, WHITE), "skin/next")
    save(bits([r[::-1] for r in CHEV], WHITE), "skin/prev")
    for w in (20, 26):
        save(button("paper", w), f"skin/btn_{w}")
        save(button("off", w), f"skin/btn_{w}_off")
    save(button("green", 78, 26), "skin/go_78")
    save(flat(78, 26, WHITE, 0.13), "skin/go_78_off")
    light = field(132, 120, ACCENT, lambda x, y: 0.26 * max(0.0, 1 - math.hypot((x - 65.5) / 66, (y - 59.5) / 60) ** 2))
    ground = Image.new("RGBA", light.size)
    for y in range(120):
        for x in range(132):
            a = 0.62 * max(0.0, 1 - math.hypot((x - 65.5) / 40, (y - 99.5) / 6)) ** 0.8
            ground.putpixel((x, y), (0, 0, 0, round(255 * a)))
    light.alpha_composite(ground)
    px = light.load()
    for y in range(120):
        for x in range(132):
            r, g, b, a = px[x, y]
            px[x, y] = (r, g, b, visible(a / 255, x, y))
    save(light, "skin/stage", offsets=[5])
    for state, color in {"smooth": GREEN, "busy": GOLD, "full": RED, "down": (110, 122, 132)}.items():
        save(flat(5, 5, color), f"skin/dot_{state}")


def travel():
    """The travel screen's cards and the gauge on them (TravelMenu.gauge): frame, fill pieces, bright end, quarter marks."""
    save(hairline(135), "travel/line")
    save(flat(135, 33, WHITE, 0.14), "travel/card", offsets=[0])
    save(flat(135, 33, WHITE, 0.11), "travel/card_off", offsets=[0])
    save(selected(135, 33), "travel/card_on", offsets=[0])
    gauge = Image.new("RGBA", (60, 8), (6, 9, 12, 215))
    gauge.paste((58, 66, 74, 255), (1, 1, 59, 7))
    gauge.paste((40, 47, 54, 255), (1, 1, 59, 2))
    save(gauge, "travel/gauge", offsets=[2])
    marks = Image.new("RGBA", (60, 8), (0, 0, 0, 0))
    for x in (15, 30, 44):
        marks.paste((0, 0, 0, 102), (x, 1, x + 1, 7))
    save(marks, "travel/marks", offsets=[2])
    for state, light, base, dark in (("smooth", (206, 247, 178), (134, 206, 100), (78, 142, 56)),
                                     ("busy", (255, 236, 170), (240, 194, 82), (170, 122, 38)),
                                     ("full", (255, 192, 182), (234, 102, 92), (150, 52, 52))):
        for w in (1, 2, 4, 8, 16, 32):
            img = Image.new("RGBA", (w, 8), (0, 0, 0, 0))
            img.paste(base + (255,), (0, 1, w, 7))
            img.paste(light + (255,), (0, 1, w, 2))
            img.paste(dark + (255,), (0, 5, w, 7))
            save(img, f"travel/fill_{state}_{w}", offsets=[2])
        end = Image.new("RGBA", (1, 8), (0, 0, 0, 0))
        end.paste(light + (255,), (0, 1, 1, 5))
        save(end, f"travel/end_{state}", offsets=[2])


# ---- nickname form: vanilla field and buttons under the canvas (menu/NativeControls) ----

def solid(img):
    """Label art of a vanilla button must hide it: the piece over the dark field, opaque."""
    out = Image.new("RGBA", img.size, (30, 37, 44, 255))
    out.alpha_composite(img)
    return out


def nickname(w=360, menu_h=117):
    bottom = (menu_h + 8) // 9 * 9 + 10 + 4 + 10 + 30 + 20    # NativeControls.bottom(): one field, one button row
    alpha = lambda x, y: 0.80 * edge(x, w, 8) * ease(y / 6) * ease((bottom + 4 - y) / 22)
    for col in (0, 1):
        save(field(w // 2, bottom, SHADE, alpha, col * w // 2), f"nickname/ui/panel_{col}", offsets=[0])
    for kind in ("paper", "off", "green"):
        save(solid(button(kind, 165)), f"nickname/ui/btn_{kind}", offsets=[0], ascent=14)
    for state, color, a in (("idle", WHITE, 0.14), ("ok", GREEN, 0.26), ("bad", RED, 0.28)):
        for side in "lr":
            save(flat(3, 13, color, a), f"nickname/chip/{state}_{side}")
        for piece in (1, 2, 4, 8, 16, 32, 64):
            save(flat(piece, 13, color, a), f"nickname/chip/{state}_{piece}")


# ---- equipment screen (menu/kokonut/EquipmentMenu) ----

BAG = """
................ ......####...... .....#....#..... ....########.... ...#........#... ...#........#... ...#........#... ...##########...
...#...##...#... .###...##...###. .#.#........#.#. .#.#.######.#.#. .#.#.#....#.#.#. .###.#....#.###. ...##########... ................
""".split()
EYE = """
................ ................ ................ ................ ................ ......####...... ....##....##.... ...#...##...#...
...#...##...#... ....##....##.... ......####......
""".split()
SHUT = """
................ ................ ................ ................ ................ ................ ................ ...#........#...
....##....##.... .....######..... ....#..##..#....
""".split()
FAR = (92, 106, 119)


def equipment():
    """Cells, cards, the eye and the outlines of empty slots. The outlines are the accessory screen's
    (../Kokonut_Accessories/nexo-pack), drawn lighter; the wings are the outline of the elytra item (tools/equip_wings.txt)."""
    save(flat(18, 18, WHITE, 0.12), "equip/slot")
    save(flat(18, 18, SHADE, 0.62), "equip/slot_on")
    save(selected(106, 26), "equip/cell_106")
    save(selected(78, 26), "equip/cell_78")
    save(selected(236, 26), "equip/row_236")
    save(flat(206, 33, WHITE, FAINT), "equip/card")
    save(selected(206, 33), "equip/card_on")
    for name, fill, rows, ink in (("open", (96, 146, 78), EYE, WHITE), ("shut", (88, 98, 108), SHUT, (20, 28, 36))):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        img.paste((55, 55, 55, 255), (2, 2, 14, 14))
        img.paste(fill + (255,), (3, 3, 13, 13))
        img.alpha_composite(bits(rows, ink))
        save(img, f"equip/eye_{name}")
    art = os.path.join(ROOT, "..", "Kokonut_Accessories", "nexo-pack", "pack", "assets", "kokonut_accessories", "textures", "item")
    for name in ("head", "chest", "legs", "feet", "right", "left", "necklace", "ring", "artifact", "rune"):
        outline = Image.open(os.path.join(art, f"empty_{name}.png")).convert("RGBA")
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        img.paste(FAR + (255,), (0, 0), outline.getchannel("A").point(lambda a: 255 if a > 127 else 0))
        save(img, f"equip/empty_{name}")
    save(Image.open(os.path.join(art, "lock.png")).convert("RGBA"), "equip/lock")
    save(bits(BAG, FAR), "equip/empty_back")
    with open(os.path.join(ROOT, "tools", "equip_wings.txt"), encoding="utf-8") as f:
        save(bits(f.read().split(), FAR), "equip/empty_wings")


RETIRED = [r"dex/ui/(page|single)_\d_\d", r"dex/ui/(tab|bookmark)_\w+", r"dex/ui/close", r"dex/ui/frame_(cave|deep|lava|locked|sea)",
           r"menu/ui/tab\w*", r"menu/ui/tag_\d+", r"menu/ui/panel_\w+", r"menu/ui/(profile|badge|card|chip|head_frame)\w*", r"menu/ui/(paper_3|switch_\w+)",
           r"shop/ui/(chip_64|qty_36)", r"skill/ui/(sheet|tab)_\w+", r"skin/tall_2_\d", r"nickname/ui/foot_\d",
           r"skin/here", r"travel/ui/(panel_252|row|row_on|tab|tab_on|scroller_off|dot_\w+)"]


def retire():
    """Deletes the pictures only the old book look used."""
    gone = 0
    for folder, _, files in os.walk(OUT):
        for name in files:
            gid = os.path.relpath(os.path.join(folder, name), OUT).replace(os.sep, "/")[:-4]
            if name.endswith(".png") and any(re.fullmatch(p, gid) for p in RETIRED):
                os.remove(os.path.join(folder, name))
                gone += 1
    return gone


def register():
    path = os.path.join(RES, "bundled-glyphs.yml")
    with open(path, encoding="utf-8", newline="") as f:
        text = f.read()
    end = "\r\n" if "\r\n" in text else "\n"

    def keep(m):
        gid = m.group(1)
        return "" if gid in entries or any(re.fullmatch(p, gid) for p in RETIRED) else m.group(0)
    text = re.sub(r"(?m)^  ([a-z0-9_/-]+):.*\n(?:    .*\n)*", keep, text.replace("\r\n", "\n").rstrip("\n") + "\n")
    for gid, (offsets, ascent) in sorted(entries.items()):
        text += f"  {gid}:\n    ascent: {ascent or 8}\n" + (f"    offsets: {offsets}\n" if offsets else "")
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(text.replace("\n", end))


for draw in (fields, buttons, bars, slots, panels, settings, skill, gem, lists, travel, nickname, equipment):
    draw()
print(len(entries), "glyphs,", retire(), "old ones removed")
register()
