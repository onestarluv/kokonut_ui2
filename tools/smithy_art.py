"""Blacksmith screen art (menu/smithy/SmithyMenu): no window, everything floats over the game. Dark fade behind the
text, level ring (arcs, cut-gem pips), glows, breakthrough orbs and beams, odds digits, the vanilla HUD pieces it
borrows (hotbar, experience bar, boss bar, stone button), and what the text shader animates when the hammer falls
(smithy/fx/, see strike()). The gear is drawn as the inventory shows it, 3D
models of the Nexo pack rendered (see gear()); rerun after those models change. Writes PNG glyphs to
src/main/resources/bundled-glyphs/, adds them to bundled-glyphs.yml (ascent 8), and lists the flat vanilla gear in
bundled-smithy-glyphs.yml (client textures, no PNG).

Coordinates in SmithyMenu are GUI pixels of a 420 x 252 screen. Glyphs must be at most 256 px each way, so the fade is
six tiles. The text shader discards pixels under 10 % alpha: light is drawn with real alpha and stops at that
step (the fade dithers into it).

usage (from Kokonut_UI): py -I tools/smithy_art.py <client 26.3 jar> [<Nexo plugin folder>] [--smithy]
--smithy writes only what the blacksmith alone uses (smithy/), not the item/ icons every screen shares.
"""
import json
import math
import os
import random
import re
import sys
import zipfile
from io import BytesIO

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
OUT = os.path.join(RES, "bundled-glyphs")
ARGS = [a for a in sys.argv[1:] if a != "--smithy"]
JAR = ARGS[0]
NEXO = ARGS[1] if len(ARGS) > 1 else "D:/egoverse/home1/plugins/Nexo"  # its pack/ and items/ feed gear_icons
SMITHY_ONLY = "--smithy" in sys.argv
HAMMER = os.path.join(ROOT, "tools", "smithy_hammer.png")  # copy of resource/smithy.png (Nexo icon_smithy)

W, H = 420, 252
HEAD = 9          # Skin.HEAD_ROOM: extra dark room above the screen
R = 82                          # level ring: outer radius, SmithyMenu.RING_R (centre pixel of a 2R + 1 image)
PIP_R, ORB_R, GEAR_R = 69, 69, 34   # where the pips and the breakthrough orbs sit, and where the beams stop
# Six tones per material tier, deep to bright: the hue of the tier's name on screen, the contrast of its item texture.
TIERS = {"d": ((12, 70, 74), (22, 122, 132), (34, 178, 176), (74, 226, 218), (168, 250, 238), (255, 255, 255)),
         "o": ((92, 38, 22), (154, 72, 38), (214, 118, 62), (244, 164, 98), (255, 214, 150), (255, 248, 226)),
         "m": ((34, 76, 84), (62, 126, 130), (108, 186, 176), (158, 234, 212), (212, 255, 240), (255, 255, 255)),
         "s": ((120, 36, 4), (186, 74, 8), (236, 128, 20), (255, 184, 46), (255, 226, 110), (255, 252, 214))}
RING, RING_OFF, RIM = (138, 106, 72), (90, 80, 72), (16, 12, 10)
DIGITS = {"green": (126, 217, 87), "red": (255, 90, 74), "violet": (196, 160, 255)}
written = []
# 강화 재료 16 px 아이콘 (Kokonut_Enchants upgrade/Ingredient.icon() 이 이 키를 쓴다): Enchants nexo-pack 텍스처의 첫 프레임.
ENCHANTS_TEX = os.path.join(ROOT, "..", "Kokonut_Enchants", "nexo-pack", "pack", "assets", "minecraft", "textures")
MATERIAL_ICONS = {
    "mat_orichalcum": "mine/orichalcum", "mat_mythril": "mine/mythril", "mat_solarium": "mine/solarium",
    "mat_pyrite": "mine/pyrite", "mat_radiant_lapis": "mine/radiant_lapis", "mat_arcanium": "mine/arcanium",
    "mat_egostone": "mine/egostone", "mat_ether": "mine/ether", "restore_scroll": "upgrade/restore_scroll",
}


def save(img, gid):
    if img.width > 256 or img.height > 256:
        raise ValueError(f"{gid}: {img.size} exceeds 256 px")
    if img.height < 8:  # shorter glyphs cannot hang from their line (see dex_glyphs.py)
        pad = Image.new("RGBA", (img.width, 8), (0, 0, 0, 0))
        pad.paste(img, (0, 0))
        img = pad
    path = os.path.join(OUT, gid + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    written.append(gid)


def new(w, h):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    return img, ImageDraw.Draw(img)


def bevel(d, x, y, w, h, fill, light, dark):
    d.rectangle([x, y, x + w - 1, y + h - 1], fill=fill)
    d.line([x, y, x + w - 1, y], fill=light)
    d.line([x, y, x, y + h - 1], fill=light)
    d.line([x, y + h - 1, x + w - 1, y + h - 1], fill=dark)
    d.line([x + w - 1, y, x + w - 1, y + h - 1], fill=dark)


def sprite(name):
    with zipfile.ZipFile(JAR) as z:
        return Image.open(BytesIO(z.read(f"assets/minecraft/textures/gui/sprites/{name}.png"))).convert("RGBA")


BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]


def visible(alpha, x, y):
    """Alpha the shader keeps: below 10 % it is dithered between nothing and that step."""
    if alpha >= 27:
        return min(255, round(alpha))
    return 27 if alpha / 27 > (BAYER[y % 4][x % 4] + 0.5) / 16 else 0


def shade():
    """The dark fade behind everything, so white text reads over snow as well as over a cave. It runs out beside the screen's
    420 x 252 px (SmithyCanvas.MARGIN_X, MARGIN_Y) and the head room above it."""
    w, h = W + 48, HEAD + H + 18
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    ease = lambda t: (lambda k: k * k * (3 - 2 * k))(max(0.0, min(1.0, t)))
    for y in range(h):
        for x in range(w):
            k = ease(min(x, w - 1 - x) / 32) * ease(min(y + 1, h - y) / 12)
            px[x, y] = (10, 8, 8, visible(162 * k, x, y))
    rows = [0, HEAD, HEAD + 256, h]  # the head room, the screen, and what is below it, where nothing of the screen reaches
    for i in range(6):
        x, y = i % 2 * w // 2, rows[i // 2]
        save(img.crop((x, y, x + w // 2, rows[i // 2 + 1])), f"smithy/hud/shade_{i}")


def light(name, color, r, strength, shape):
    """Light over whatever is behind: colour with alpha strength * shape(dx, dy, distance / r)."""
    size = r * 2 + 1
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for y in range(size):
        for x in range(size):
            d = math.hypot(x - r, y - r) / r
            if d < 1:
                a = visible(strength * min(1.0, max(0.0, shape(x - r, y - r, d))), x, y)
                if a:
                    px[x, y] = color + (a,)
    save(img, "smithy/hud/" + name)


def glow(name, color, r, strength):
    light(name, color, r, strength, lambda dx, dy, d: (1 - d) ** 1.5)


def annulus(size, c, r0, r1, color, a0=0, a1=360):
    """Ring pixels between two radii and two angles (0 = up, clockwise), without smoothing."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for y in range(size):
        for x in range(size):
            if r0 <= math.hypot(x - c, y - c) < r1 and a0 <= math.degrees(math.atan2(x - c, c - y)) % 360 < a1:
                px[x, y] = color + (255,)
    return img


def rim(size, tones, a0=0, a1=360):
    """The coloured outer line of the ring, 3 px: bright outside, deep inside, one tone lighter towards the top left."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for y in range(size):
        for x in range(size):
            dx, dy = x - R, y - R
            d = math.hypot(dx, dy)
            if R - 2.6 <= d < R + 0.6 and a0 <= math.degrees(math.atan2(dx, -dy)) % 360 < a1:
                lit = (-dx - dy) / d / 1.42
                tone = (1 if d < R - 1.6 else 4 if d >= R - 0.4 else 3) + (1 if lit > 0.45 else -1 if lit < -0.55 else 0)
                px[x, y] = tones[max(0, min(5, tone))] + (255,)
    return img


def ring():
    """The empty level ring, and the coloured arcs over it: a quarter per material tier, or the whole ring for gear with
    a single tier. SmithyMenu puts quarter q at the ring image's quadrant (0 = top right, clockwise)."""
    size = R * 2 + 1
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for r0, r1, color in ((R - 6, R - 5, RING), (R - 21, R - 20, RING)):
        img.alpha_composite(annulus(size, R, r0, r1, color))
    for q in range(4):
        img.alpha_composite(annulus(size, R, R - 2, R, RING_OFF, q * 90 + 4, q * 90 + 86))
    save(img, "smithy/hud/ring")
    corners = ((R, 0), (R, R), (0, R), (0, 0))
    for q, (tier, tones) in enumerate(TIERS.items()):
        x, y = corners[q]
        save(rim(size, tones, q * 90 + 3.6, q * 90 + 86.4).crop((x, y, x + R + 1, y + R + 1)), "smithy/hud/arc_" + tier)
    save(rim(size, TIERS["d"]), "smithy/hud/arc_full")


def diamond(d, c, n, fill):
    d.polygon([(c, c - n), (c + n, c), (c, c + n), (c - n, c)], fill=fill)


def gem(tones, state):
    """13 px square cut gem lit from the top left: four facets, a table and a glint. state: on, open (an empty setting in
    the tier's dark tone), lock (grey)."""
    img = new(13, 13)[0]
    px = img.load()
    inside = lambda x, y, r=5.4: (abs(x) + abs(y)) / r
    for j in range(13):
        for i in range(13):
            x, y = i - 6, j - 6
            if inside(x, y) > 1:
                if any(inside(x + k, y + n) <= 1 for k, n in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    px[i, j] = RIM + (255,)
                continue
            lit = (-0.62 * (1 if x >= 0 else -1) - 0.78 * (1 if y >= 0 else -1)) / 2 ** 0.5
            edge, table = inside(x, y, 4.4) > 1, abs(x) + abs(y) <= 2.4
            if state == "on":
                tone = 4 if lit > 0.55 else 3 if lit > 0 else 2 if lit > -0.55 else 1
                if table:
                    tone = 3 if lit < -0.2 else 4
                if edge:
                    tone += 1 if lit > 0.3 else -1 if lit < -0.5 else 0
                px[i, j] = tones[tone] + (255,)
            else:
                line = (74, 66, 58) if state == "lock" else tuple(int(v * 0.62 + 12) for v in tones[1])
                fill = (30, 25, 21) if state == "lock" else tuple(int(v * 0.26 + 12) for v in tones[1])
                px[i, j] = (tuple(int(v * (1.35 if lit > 0.3 else 0.8)) for v in line) if edge else fill) + (255,)
    if state == "on":
        px[5, 4] = (255, 255, 255, 255)
    return img


def pips():
    """Level marks on the ring, 13 px gems: reached, open in this tier, behind a breakthrough. The next level (27 px) is
    the empty setting with a bright gold edge and a soft light around it."""
    save(gem(None, "lock"), "smithy/hud/pip_lock")
    for tier, tones in TIERS.items():
        save(gem(tones, "on"), f"smithy/hud/pip_{tier}_on")
        empty = gem(tones, "open")
        save(empty, f"smithy/hud/pip_{tier}_open")
        img = new(27, 27)[0]
        px = img.load()
        for y in range(27):
            for x in range(27):
                a = visible(210 * max(0.0, 1 - math.hypot(x - 13, y - 13) / 13) ** 0.9, x, y)
                if a:
                    px[x, y] = (255, 206, 120, a)
        lit = Image.new("RGBA", empty.size)
        lit.putdata([(255, 236, 178, 255) if p == RIM + (255,) else p for p in empty.get_flattened_data()])
        img.alpha_composite(lit, (7, 7))
        save(img, f"smithy/hud/pip_{tier}_next")


def orbs():
    for name, rim, core, shine in (("off", (96, 90, 86), (44, 40, 38), None), ("ready", (120, 190, 220), (52, 88, 108), (120, 190, 220)),
                                   ("on", (210, 244, 255), (150, 228, 255), (255, 255, 255))):
        img, d = new(21, 21)
        d.ellipse([0, 0, 20, 20], fill=RIM)
        d.ellipse([1, 1, 19, 19], outline=rim, fill=(26, 22, 20))
        d.ellipse([4, 4, 16, 16], fill=core)
        if shine:
            d.line([7, 7, 9, 7], fill=shine)
            d.point((7, 8), fill=shine)
        save(img, "smithy/hud/orb_" + name)
    size = R * 2 + 1
    for i in range(5):
        a = -math.pi / 2 + i * 2 * math.pi / 5
        img, d = new(size, size)
        d.line([(R + round((ORB_R - 11) * math.cos(a)), R + round((ORB_R - 11) * math.sin(a))),
                (R + round(GEAR_R * math.cos(a)), R + round(GEAR_R * math.sin(a)))], fill=(150, 220, 255), width=2)
        box = img.getbbox()  # cropped: layering goes by the image's top line; SmithyMenu.BEAMS holds the offsets
        save(img.crop(box), f"smithy/hud/beam_{i}")
        BEAMS.append((box[0] - R, box[1] - R))


BEAMS = []


def nine(img, w, h, b):
    out = Image.new("RGBA", (w, h))
    for y in range(h):
        sy = y if y < b else img.height - (h - y) if y >= h - b else b + (y - b) % (img.height - 2 * b)
        for x in range(w):
            sx = x if x < b else img.width - (w - x) if x >= w - b else b + (x - b) % (img.width - 2 * b)
            out.putpixel((x, y), img.getpixel((sx, sy)))
    return out


def borrowed():
    """The player's own HUD: hotbar and its selection, experience bar with 1-10 px fill pieces (its notches repeat every
    10 px), boss bar with 0-5 fifths, stone button."""
    save(sprite("hud/hotbar"), "smithy/hud/hotbar")
    save(sprite("hud/hotbar_selection"), "smithy/hud/hotbar_on")
    save(sprite("hud/experience_bar_background"), "smithy/hud/xp_bar")
    fill = sprite("hud/experience_bar_progress")
    for w in range(1, 11):
        save(fill.crop((11, 0, 11 + w, 5)), f"smithy/hud/xp_{w}")
    back, front = sprite("boss_bar/blue_background"), sprite("boss_bar/blue_progress")
    for n in range(6):
        bar = back.copy()
        bar.paste(front.crop((0, 0, 182 * n // 5, 5)), (0, 0))
        save(bar, f"smithy/hud/light_{n}")
    for name, w in (("button", 104), ("button_half", 50)):
        save(nine(sprite("widget/button"), w, 20, 3), "smithy/hud/" + name)
        save(nine(sprite("widget/button_disabled"), w, 20, 3), f"smithy/hud/{name}_off")


def marks():
    """Tab underline, close cross, the blue "can break through" mark and the sockets of the core page."""
    img, d = new(30, 8)
    d.line([1, 1, 29, 1], fill=RIM)
    d.line([0, 0, 28, 0], fill=(255, 217, 122))
    save(img, "smithy/hud/tab_line")
    img, d = new(10, 10)
    for color, o in ((RIM, 1), ((237, 227, 209), 0)):
        for i in range(8):
            d.rectangle([i + o, i + o, i + o, i + o], fill=color)
            d.rectangle([7 - i + o, i + o, 7 - i + o, i + o], fill=color)
    save(img, "smithy/hud/close")
    img, d = new(9, 9)
    diamond(d, 4, 4, RIM)
    diamond(d, 4, 3, (150, 220, 255))
    save(img, "smithy/hud/mark")
    img, d = new(27, 27)
    d.ellipse([0, 0, 26, 26], fill=RIM)
    d.ellipse([1, 1, 25, 25], outline=(176, 140, 232), fill=(34, 28, 40))
    save(img, "smithy/hud/socket")


def digits():
    """Big odds digits: one hand-drawn 8-row bitmap font (digits 5 cells wide, % 7), every cell doubled to 2x2 px,
    so all characters share the same height, stroke and pixel grain."""
    glyphs = {
        "0": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
        "1": ["..#..", ".##..", "#.#..", "..#..", "..#..", "..#..", "..#..", "#####"],
        "2": [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#....", "#####"],
        "3": [".###.", "#...#", "....#", "..##.", "....#", "....#", "#...#", ".###."],
        "4": ["...#.", "..##.", ".#.#.", "#..#.", "#..#.", "#####", "...#.", "...#."],
        "5": ["#####", "#....", "#....", "####.", "....#", "....#", "#...#", ".###."],
        "6": [".###.", "#....", "#....", "####.", "#...#", "#...#", "#...#", ".###."],
        "7": ["#####", "#...#", "....#", "...#.", "..#..", "..#..", "..#..", "..#.."],
        "8": [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", "#...#", ".###."],
        "9": [".###.", "#...#", "#...#", "#...#", ".####", "....#", "....#", ".###."],
        "pct": [".#...#.", "#.#..#.", ".#..#..", "...#...", "...#...", "..#..#.", ".#..#.#", ".#...#."],
        "plus": [".....", ".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."],
    }
    for name, color in DIGITS.items():
        for gname, rows in glyphs.items():
            img = Image.new("RGBA", (len(rows[0]) * 2, len(rows) * 2), (0, 0, 0, 0))
            for yy, row in enumerate(rows):
                for xx, cell in enumerate(row):
                    if cell == "#":
                        for dx in (0, 1):
                            for dy in (0, 1):
                                img.putpixel((xx * 2 + dx, yy * 2 + dy), color + (255,))
            save(img, f"smithy/num/{name}_{gname}")


# Destroyed gear: the only kinds that can be upgraded (Enchants upgrade/UpgradeRules). Where each breaks along its
# 45 degree handle, in item pixels from the middle towards the head; flat vanilla sprites and 3D renders alike.
BREAKS = {"pickaxe": 1, "shovel": 1, "axe": 1, "hoe": 1, "sword": 3, "spear": 1, "fishing_rod": 1, "trident": -3,
          "mace": -5, "crossbow": 0, "bow": 0}
JAG = [0, 1, 0, -1, 1, 0, -1, 0, 1, 1, 0, -1]


def broken_gear(img, solid, cut):
    """120 px around the 80 px gear: its own pixels cut along pixel steps and pulled apart, weapons and tools in two,
    armour in three, plus a few chips from the break. Nothing is painted on. solid: a 3D render, whose pixels
    lie at 45 degrees."""
    px, part = img.load(), {}
    for y in range(80):
        for x in range(80):
            if px[x, y][3] < 26:
                continue
            cx, cy = x // 5, y // 5
            if cut is None:
                side = cx - 8 + JAG[cy % 12]
                part[x, y] = 0 if side >= 1 + (cy - 7) // 3 else 1 if cy < 9 + JAG[cx % 12] else 2
            elif solid:
                u, v = (x + y - 80) / 2 ** 0.5, (x - y) / 2 ** 0.5
                part[x, y] = 0 if math.floor(v / 5) + JAG[math.floor(u / 5) % 12] >= cut else 1
            else:
                part[x, y] = 0 if cx - cy + JAG[(cx + cy) // 2 % 12] >= cut else 1
    seen, groups = set(), []
    for start in list(part):
        if start in seen:
            continue
        piece, group, near = part[start], [start], {}
        seen.add(start)
        for x, y in group:
            for to in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if to not in part:
                    continue
                if part[to] != piece:
                    near[part[to]] = near.get(part[to], 0) + 1
                elif to not in seen:
                    seen.add(to)
                    group.append(to)
        groups.append((len(group), piece, group, near))
    largest = {piece: max(size for size, of, _, _ in groups if of == piece) for piece in set(part.values())}
    for size, piece, group, near in groups:  # a splinter of a few pixels stays with the piece beside it
        if size < min(130, largest[piece]) and near:
            for at in group:
                part[at] = max(near, key=near.get)
    out = new(120, 120)[0]
    to = out.load()
    moves = [(8, -5), (-6, 5)] if cut is not None else [(8, -2), (-6, -4), (-3, 7)]
    for (x, y), n in part.items():
        to[20 + x + moves[n][0], 20 + y + moves[n][1]] = px[x, y]
    pick = random.Random(3)
    edge = [(x, y) for x, y in part if any(part.get(near, part[x, y]) != part[x, y] for near in ((x + 1, y), (x, y + 1)))]
    for n, (dx, dy) in enumerate(((13, 14), (-3, -15), (20, 22), (5, 24), (-14, -19))):
        x, y = pick.choice(edge)
        s, at = 5 if n < 2 else 3, (20 + x + dx, 20 + y + dy)
        chip = [(at[0] + i, at[1] + j) for i in range(-1, s + 1) for j in range(-1, s + 1)]
        if all(0 <= cx < 120 and 0 <= cy < 120 and to[cx, cy][3] == 0 for cx, cy in chip):  # never onto a piece
            out.paste(px[x, y][:3] + (255,), (*at, at[0] + s, at[1] + s))
    return out


def marked(img):
    """img with a 1 px empty border whose corners tell the text shader what it is and how big (stretch_quads.glsl kind 5:
    r 249, width - 1, height - 1, alpha 1)."""
    out = Image.new("RGBA", (img.width + 2, img.height + 2), (0, 0, 0, 0))
    out.paste(img, (1, 1))
    for x in (0, out.width - 1):
        for y in (0, out.height - 1):
            out.putpixel((x, y), (249, out.width - 1, out.height - 1, 1))
    return out


def strike():
    """What the shader needs besides the gear for the hammer blow (quad_paint.glsl coreSmithyPaint, menu/smithy/SmithyFx):
    the hammer, a sheet of vanilla particles (12 smoke frames, then the hit star; 16 px cells) and an empty quad."""
    save(marked(Image.open(HAMMER).convert("RGBA")), "smithy/fx/hammer")
    sheet = new(13 * 16, 16)[0]
    with zipfile.ZipFile(JAR) as z:
        for i, name in enumerate([f"big_smoke_{n}" for n in range(12)] + ["critical_hit"]):
            cell = Image.open(BytesIO(z.read(f"assets/minecraft/textures/particle/{name}.png"))).convert("RGBA")
            sheet.paste(cell, (i * 16 + (16 - cell.width) // 2, (16 - cell.height) // 2))
    save(marked(sheet), "smithy/fx/sheet")
    save(marked(new(6, 6)[0]), "smithy/fx/quad")


WORD_W, WORD_H = 122, 36
WORDS = {  # the letters' colour and that of their underside; which result says what: menu/smithy/SmithyFx.word
    "success": ("성공", (255, 214, 82), (150, 84, 12)),
    "failure": ("실패", (206, 200, 192), (92, 86, 80)),
    "destroyed": ("파괴", (255, 84, 68), (124, 20, 22)),
    "break": ("확장", (126, 212, 255), (30, 92, 150)),
}


def words():
    """The result in one word on a dark see-through band, laid across the gear by the shader: Galmuri 11 Bold, every font
    pixel doubled like the odds digits, in one colour with a dark rim and 3 px of thickness under each letter's lowest
    edge. The band's ends fade in steps of 3 px."""
    font = ImageFont.truetype(os.path.join(RES, "resource-pack", "assets", "coreui", "font", "galmuri11_bold.ttf"), 12)
    for kind, (word, face, under) in WORDS.items():
        img = new(WORD_W, WORD_H)[0]
        px = img.load()
        for x in range(WORD_W):
            fade = min(1, (min(x, WORD_W - 1 - x) // 3 + 1) / 11)
            for y in range(WORD_H):
                px[x, y] = face + (int(150 * fade),) if y in (0, WORD_H - 1) else (10, 8, 8, int(158 * fade))
        mask = Image.new("L", (80, 24), 0)
        d = ImageDraw.Draw(mask)
        d.fontmode = "1"
        d.text((4, 4), word, font=font, fill=255)
        mask = mask.crop(mask.getbbox())
        ox, oy = (WORD_W - mask.width * 2) // 2, (WORD_H - mask.height * 2) // 2 - 1
        cells = {(ox + 2 * x + i, oy + 2 * y + j) for x in range(mask.width) for y in range(mask.height)
                 if mask.getpixel((x, y)) for i in (0, 1) for j in (0, 1)}
        lowest = {}
        for x, y in cells:
            lowest[x] = max(lowest.get(x, 0), y)
        colours = {(x, y + k): under for x, y in lowest.items() for k in (1, 2, 3)} | dict.fromkeys(cells, face)
        for x, y in colours:
            for i in (-1, 0, 1):
                for j in (-1, 0, 1):
                    if (x + i, y + j) not in colours:
                        px[x + i, y + j] = (18, 13, 11, 255)
        for at, colour in colours.items():
            px[at] = colour + (255,)
        save(marked(img), "smithy/fx/word_" + kind)


def _rot(rx, ry, rz):
    """Quaternionf.rotationXYZ in degrees: R = Rx * Ry * Rz."""
    a, b, c = (math.radians(v) for v in (rx, ry, rz))
    mx = [[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]]
    my = [[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]]
    mz = [[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]]
    mul = lambda p, q: [[sum(p[i][k] * q[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    return mul(mul(mx, my), mz)


def _apply(m, v):
    return [sum(m[i][k] * v[k] for k in range(3)) for i in range(3)]


class NexoPack:
    """Reads models/textures from the Nexo pack folder, then the client jar."""

    def __init__(self, nexo, jar):
        self.root = os.path.join(nexo, "pack")
        self.jar = jar
        self.names = set(jar.namelist())

    def read(self, ref, kind, ext):
        ns, path = ref.split(":", 1) if ":" in ref else ("minecraft", ref)
        local = os.path.join(self.root, "assets", ns, kind, path + ext)
        if os.path.isfile(local):
            with open(local, "rb") as f:
                return f.read()
        name = f"assets/{ns}/{kind}/{path}{ext}"
        return self.jar.read(name) if name in self.names else None

    def model(self, ref):
        raw = self.read(ref, "models", ".json")
        if raw is None:
            return None
        m = json.loads(raw)
        if "parent" in m:
            parent = self.model(m["parent"]) or {}
            textures = dict(parent.get("textures", {}), **m.get("textures", {}))
            display = dict(parent.get("display", {}), **m.get("display", {}))
            parent.update({k: v for k, v in m.items() if k != "parent"})
            parent["textures"], parent["display"] = textures, display
            m = parent
        return m

    def texture(self, ref):
        raw = self.read(ref, "textures", ".png")
        img = Image.open(BytesIO(raw)).convert("RGBA")
        return img.crop((0, 0, img.width, img.width)) if img.height > img.width else img  # first animation frame


def _faces(f, t):
    x1, y1, z1 = f
    x2, y2, z2 = t
    return {  # corners TL, TR, BR, BL seen from outside (uv u1v1, u2v1, u2v2, u1v2)
        "north": [(x2, y2, z1), (x1, y2, z1), (x1, y1, z1), (x2, y1, z1)],
        "south": [(x1, y2, z2), (x2, y2, z2), (x2, y1, z2), (x1, y1, z2)],
        "east": [(x2, y2, z2), (x2, y2, z1), (x2, y1, z1), (x2, y1, z2)],
        "west": [(x1, y2, z1), (x1, y2, z2), (x1, y1, z2), (x1, y1, z1)],
        "up": [(x1, y2, z1), (x2, y2, z1), (x2, y2, z2), (x1, y2, z2)],
        "down": [(x1, y1, z2), (x2, y1, z2), (x2, y1, z1), (x1, y1, z1)],
    }


def render_model(pack, model, size):
    """Draws a 3D item model the way the inventory shows it: its display.gui pose, seen from the front,
    size / 16 px per model unit, nearest texels, back faces culled. Parts outside the 16 x 16 slot are cut off."""
    refs = model.get("textures", {})

    def resolve(key):
        while key.startswith("#"):
            key = refs[key[1:]]
        return key
    gui = model.get("display", {}).get("gui", {})
    pose, move, scale = _rot(*gui.get("rotation", [0, 0, 0])), gui.get("translation", [0, 0, 0]), gui.get("scale", [1, 1, 1])
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    depth = [[-1e9] * size for _ in range(size)]
    k = size / 16
    textures = {}
    for el in model.get("elements", []):
        er = el.get("rotation")
        if er and "axis" in er:
            turn = _rot(*{"x": (er["angle"], 0, 0), "y": (0, er["angle"], 0), "z": (0, 0, er["angle"])}[er["axis"]])
        elif er:
            turn = _rot(er.get("x", 0), er.get("y", 0), er.get("z", 0))
        else:
            turn = None
        origin = (er or {}).get("origin", [8, 8, 8])
        corners = _faces(el["from"], el["to"])
        for side, face in el.get("faces", {}).items():
            pts = []
            for v in corners[side]:
                if turn:
                    v = [a + o for a, o in zip(_apply(turn, [v[i] - origin[i] for i in range(3)]), origin)]
                v = _apply(pose, [(v[i] - 8) * scale[i] for i in range(3)])
                v = [v[i] + move[i] + 8 for i in range(3)]
                pts.append((v[0] * k, (16 - v[1]) * k, v[2]))
            ax, ay = pts[1][0] - pts[0][0], pts[1][1] - pts[0][1]
            bx, by = pts[3][0] - pts[0][0], pts[3][1] - pts[0][1]
            if ax * by - ay * bx <= 0:  # back face
                continue
            ref = resolve(face["texture"])
            if ref not in textures:
                textures[ref] = pack.texture(ref)
            tex = textures[ref]
            tw, th = tex.size
            tpx = tex.load()
            u1, v1, u2, v2 = face.get("uv", [0, 0, 16, 16])
            uvs = [(u1, v1), (u2, v1), (u2, v2), (u1, v2)]
            r = (face.get("rotation", 0) // 90) % 4
            uvs = uvs[r:] + uvs[:r]
            for tri in ((0, 1, 2), (0, 2, 3)):
                (x0, y0, z0), (x1, y1, z1), (x2, y2, z2) = (pts[i] for i in tri)
                area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
                if abs(area) < 1e-9:
                    continue
                ua, ub, uc = (uvs[i] for i in tri)
                for y in range(max(0, int(min(y0, y1, y2))), min(size, int(max(y0, y1, y2)) + 1)):
                    for x in range(max(0, int(min(x0, x1, x2))), min(size, int(max(x0, x1, x2)) + 1)):
                        cx, cy = x + 0.5, y + 0.5
                        w0 = ((x1 - cx) * (y2 - cy) - (x2 - cx) * (y1 - cy)) / area
                        w1 = ((x2 - cx) * (y0 - cy) - (x0 - cx) * (y2 - cy)) / area
                        w2 = 1 - w0 - w1
                        if min(w0, w1, w2) < -1e-6:
                            continue
                        z = w0 * z0 + w1 * z1 + w2 * z2
                        if z <= depth[y][x]:
                            continue
                        u = w0 * ua[0] + w1 * ub[0] + w2 * uc[0]
                        v = w0 * ua[1] + w1 * ub[1] + w2 * uc[1]
                        col = tpx[min(tw - 1, max(0, int(u * tw / 16))), min(th - 1, max(0, int(v * th / 16)))]
                        if col[3] < 26:
                            continue
                        depth[y][x] = z
                        px[x, y] = col[:3] + (255,)
    return img


def nexo_models(pack, nexo):
    """Vanilla item key -> 3D model ref, from the vanilla item definitions the Nexo pack overrides
    (assets/minecraft/items/<key>.json, a plain "minecraft:model"). Only models with elements (real 3D) count."""
    found = {}
    items = os.path.join(pack.root, "assets", "minecraft", "items")
    if os.path.isdir(items):
        for name in os.listdir(items):
            if name.endswith(".json"):
                with open(os.path.join(items, name), encoding="utf-8") as f:
                    definition = json.load(f).get("model", {})
                if definition.get("type", "minecraft:model").endswith("model") and "model" in definition:
                    found[name[:-5]] = definition["model"]
    result = {}
    for key, ref in found.items():
        model = pack.model(ref)
        if model and model.get("elements"):
            result[key] = model
    return result


def gui_model(node):
    """The model ref an item definition shows in the inventory: bow not drawn, rod not cast, spear as its icon."""
    while node:
        kind = node.get("type", "minecraft:model").split(":")[-1]
        if kind == "model":
            return node["model"]
        if kind == "select":
            when = lambda case: case["when"] if isinstance(case["when"], list) else [case["when"]]
            node = next((c["model"] for c in node.get("cases", []) if "gui" in when(c)), node.get("fallback"))
        else:
            node = node.get({"condition": "on_false", "range_dispatch": "fallback"}.get(kind))
    return None


# Upgradable Nexo items drawn as themselves: id -> (kind of break, model). Skins (nebula_*, gilded_*) are left out on
# purpose and show the vanilla tool they are made of.
NEXO_GEAR = {"netherite_fishing_rod": ("fishing_rod", "kokonut:item/tools/netherite_fishing_rod"),
             "cook_diamond_knife": ("sword", "cook:item/diamond_knife"),
             "cook_netherite_knife": ("sword", "cook:item/netherite_knife")}


def gear():
    """Everything Enchants can upgrade as the inventory shows it: smithy/big/<id> (80 px), smithy/icon/<id> (48 px, drawn
    16 px high in the hotbar) and smithy/broken/<id>, the last two sizes again under smithy/fx/ with the shader's marks
    (they glow while the hammer falls). <id> is the vanilla item key or the Nexo id
    (NEXO_GEAR). Items with a 3D model in the Nexo pack are rendered; flat vanilla ones stay the client's own texture
    (font entry in bundled-smithy-glyphs.yml, no PNG)."""
    z = zipfile.ZipFile(JAR)
    if not os.path.isdir(os.path.join(NEXO, "pack")):
        raise SystemExit(f"no Nexo pack at {NEXO}: the 3D tools would fall back to vanilla")
    pack = NexoPack(NEXO, z)
    shown = lambda ref: gui_model(json.loads(pack.read(ref, "items", ".json"))["model"])
    kinds = ["pickaxe", "shovel", "axe", "hoe", "sword", "spear", "helmet", "chestplate", "leggings", "boots"]
    todo = {key: (key.split("_")[-1], shown("minecraft:" + key)) for key in [f"{m}_{k}" for m in ("diamond", "netherite") for k in kinds]
            + ["trident", "mace", "crossbow", "bow", "heart_of_the_sea"]}
    todo.update(NEXO_GEAR)
    lines = ["# Generated by tools/smithy_art.py: 80 px flat gear icons for the blacksmith (menu/smithy/SmithyMenu).",
             "# Textures are the client's own; only fonts are written (see ResourcePackGenerator).", "vanilla:"]
    solid = []
    for gid, (kind, ref) in todo.items():
        model = pack.model(ref)
        is_solid = bool(model.get("elements"))
        if is_solid:
            solid.append(gid)
            img = render_model(pack, model, 80)
            save(render_model(pack, model, 48), "smithy/icon/" + gid)
        else:
            texture = model["textures"]["layer0"]
            flat = pack.texture(texture)
            img = flat.resize((80, 80), Image.NEAREST)
            if gid in NEXO_GEAR:
                save(flat.resize((48, 48), Image.NEAREST), "smithy/icon/" + gid)
        if is_solid or gid in NEXO_GEAR:
            save(img, "smithy/big/" + gid)
        else:
            # The client's bitmap font measures a glyph up to its rightmost non-transparent column; CoreUi steps back by
            # the advance written here, so it must be that same measure or later elements on the line shift.
            advance = int(flat.getchannel("A").getbbox()[2] * 80 / flat.height + 0.5) + 1
            lines += [f"  smithy/big/{gid}:", f"    texture: minecraft:{texture.split(':')[-1]}.png", "    width: 80",
                      "    height: 80", "    ascent: 8", f"    advance: {advance}"]
        save(marked(img), "smithy/fx/gear/" + gid)
        if gid != "heart_of_the_sea":
            broken = broken_gear(img, is_solid, BREAKS.get(kind))
            save(broken, "smithy/broken/" + gid)
            save(marked(broken), "smithy/fx/broken/" + gid)
    with open(os.path.join(RES, "bundled-smithy-glyphs.yml"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print("3D:", " ".join(solid), "| flat:", " ".join(gid for gid in todo if gid not in solid))


def shared_icons():
    """item/<key>, the 16 px icon every screen draws, for the plain tools with a 3D model: a 48 px PNG drawn at height 16
    keeps the model's detail on GUI scale 3 and replaces the vanilla icon of bundled-vanilla-items.yml."""
    pack = NexoPack(NEXO, zipfile.ZipFile(JAR))
    for key, model in nexo_models(pack, NEXO).items():
        save(render_model(pack, model, 48), f"item/{key}")


def material_icons():
    """item/<nexo id>.png for the upgrade materials (animated textures: first 16 x 16 frame)."""
    for key, tex in MATERIAL_ICONS.items():
        img = Image.open(os.path.join(ENCHANTS_TEX, tex + ".png")).convert("RGBA").crop((0, 0, 16, 16))
        save(img, "item/" + key)


def register():
    """Adds the PNG glyphs to bundled-glyphs.yml with ascent 8 (dex_glyphs.py write_defaults does the same). A full run
    owns the smithy/ and item/ entries there, --smithy only the smithy/ ones; item/ and smithy/icon/ ones copy the vanilla icon's
    size (16 px, offsets [2])."""
    path = os.path.join(RES, "bundled-glyphs.yml")
    with open(path, encoding="utf-8", newline="") as f:
        text = f.read()
    end = "\r\n" if "\r\n" in text else "\n"
    owned = "smithy" if SMITHY_ONLY else "(?:smithy|item)"
    text = re.sub(rf"(?m)^  {owned}/.*\n(    .*\n)*", "", text.replace("\r\n", "\n"))
    fixed = {"smithy/fx/gear/": 0, "smithy/fx/broken/": 7, "smithy/fx/hammer": 0, "smithy/fx/sheet": 0, "smithy/fx/word_": 0}  # their y % 9 on screen
    def entry(gid):
        if gid.startswith(("item/", "smithy/icon/")):
            return f"  {gid}:\n    height: 16\n    ascent: 8\n    offsets: [2]\n"
        offset = next((y for start, y in fixed.items() if gid.startswith(start)), None)
        return f"  {gid}:\n    ascent: 8\n" + ("" if offset is None else f"    offsets: [{offset}]\n")
    text = text.rstrip("\n") + "\n" + "".join(entry(gid) for gid in sorted(written))
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(text.replace("\n", end))


shade()
glow("glow_ember", (255, 150, 60), 78, 120)
glow("glow_blue", (120, 200, 255), 78, 120)
glow("glow_violet", (176, 124, 255), 78, 130)
glow("glow_red", (200, 46, 34), 78, 150)
glow("glow_orb", (150, 220, 255), 16, 180)
ring()
pips()
orbs()
borrowed()
marks()
digits()
strike()
words()
gear()
if not SMITHY_ONLY:
    shared_icons()
    material_icons()
register()
print(f"{len(written)} glyphs; beam offsets {BEAMS}")
