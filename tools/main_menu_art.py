"""Main menu art (menu/kokonut/MainMenu): no window, a dark fade at the top and bottom of the game picture and a bar of
nine cells along the bottom. Writes PNG glyphs to src/main/resources/bundled-glyphs/menu/bar/ and lists them in
bundled-glyphs.yml. Rerun after an icon changes, and after tools/dex_glyphs.py (it rewrites the whole list without the
sizes set here).

Coordinates in MainMenu are GUI pixels of a 480 x 288 screen with 9 px of head room above it (Skin.HEAD_ROOM). The text shader discards pixels under 10 % alpha, so the
fades dither into that step. hover_<id> is the lit cell the client draws while the pointer is over it (render/HoverFrame
GlyphHover): it covers the cell, so it carries the icon again; hover_mail_<w> leaves the badge of width w free.

usage (from Kokonut_UI): py -I -X utf8 tools/main_menu_art.py <client 26.3 jar>
"""
import os
import re
import shutil
import sys
import zipfile
from io import BytesIO

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
OUT = os.path.join(RES, "bundled-glyphs")
FONT = os.path.join(RES, "resource-pack", "assets", "coreui", "font", "galmuri11.ttf")
COINS = os.path.join(ROOT, "..", "Kokonut_HUD", "art", "icons")  # the coins of the balance HUD
HEAD = 9                               # Skin.HEAD_ROOM: the shades start this much above the menu's y 0
W, H = 480, HEAD + 288
MARGIN = 24                            # MainMenu.MARGIN: the shades fade out beside the 480 px
BOTTOM_Y = HEAD + 126                  # MainMenu.SHADE_Y
CELL_W, CELL_H = 52, 70                # MainMenu.CELL_W, CELL_H
ICON_X, ICON_Y = 10, 11                # 32 px icon in its cell
BADGE_RIGHT, BADGE_Y, BADGE_H = 48, 10, 11
BADGES = (9, 14, 19)                   # one, two digits, "99+"
SHADE, ACCENT, SHADOW = (10, 17, 24), (143, 211, 255), (10, 17, 24)
ICONS = {"move": "menu/icon/warp_32", "dex": "menu/icon/collect_32", "style": "menu/icon/deco_32",
         "quest": "menu/icon/quest_32", "mail": "menu/icon/post_32", "settings": "menu/icon/setting_32",
         "accessory": "item/netherite_chestplate", "pet": "item/wolf_spawn_egg", "skill": "item/experience_bottle"}
BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
entries = {}


def save(img, name, height=None, offsets=None):
    if img.width > 256 or img.height > 256:
        raise ValueError(f"{name}: {img.size} exceeds 256 px")
    if img.height < 8:  # shorter glyphs cannot hang from their line (see dex_glyphs.py)
        pad = Image.new("RGBA", (img.width, 8), (0, 0, 0, 0))
        pad.paste(img, (0, 0))
        img = pad
    img.save(os.path.join(OUT, "menu", "bar", name + ".png"))
    entries["menu/bar/" + name] = (height, offsets)


def visible(alpha, x, y):
    """Alpha the shader keeps: below 10 % it is dithered between nothing and that step."""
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


def shades():
    wide = W + 2 * MARGIN
    side = lambda x: ease(min(x, wide - 1 - x) / 22)
    top = lambda x, y: side(x) * 0.56 * ease(y / 9) * ease((HEAD + 66 - y) / 34)
    bottom = lambda x, y: side(x) * 0.72 * ease((y - BOTTOM_Y) / 42) * ease((H - 1 - y) / 14)
    for i in range(3):
        save(field(wide // 3, HEAD + 66, SHADE, top, i * wide // 3), f"shade_top_{i}", offsets=[0])
        save(field(wide // 3, H - BOTTOM_Y, SHADE, bottom, i * wide // 3, BOTTOM_Y), f"shade_bottom_{i}", offsets=[BOTTOM_Y % 9])


def icon(gid):
    if gid.startswith("item/"):
        with zipfile.ZipFile(sys.argv[1]) as z:
            img = Image.open(BytesIO(z.read(f"assets/minecraft/textures/{gid}.png")))
    else:
        img = Image.open(os.path.join(OUT, gid + ".png"))
    img = img.convert("RGBA")
    return img.crop((0, 0, img.width, img.width)).resize((32, 32), Image.NEAREST)


def shadowed(img):
    """The icon with a soft shadow one pixel down-right (33 x 33)."""
    out = Image.new("RGBA", (img.width + 1, img.height + 1), (0, 0, 0, 0))
    out.paste((0, 0, 0, 90), (1, 1), img.getchannel("A").point(lambda a: 255 if a > 99 else 0))
    out.alpha_composite(img)
    return out


def mark(img):
    """Hover glyph marks: the four corner pixels (250, width - 1, height - 1, alpha 1), see stretch_quads.glsl kind 4."""
    for x, y in ((0, 0), (img.width - 1, 0), (0, img.height - 1), (img.width - 1, img.height - 1)):
        img.putpixel((x, y), (250, img.width - 1, img.height - 1, 1))
    return img


def cells():
    lit = field(CELL_W, CELL_H, ACCENT, lambda x, y: 0.50 - 0.36 * y / CELL_H)
    lit.paste(ACCENT + (255,), (0, 0, CELL_W, 2))
    for name, gid in ICONS.items():
        art = shadowed(icon(gid))
        save(art, "icon_" + name)
        for badge in (0,) + (BADGES if name == "mail" else ()):
            cell = lit.copy()
            cell.alpha_composite(art, (ICON_X, ICON_Y))
            if badge:
                cell.paste((0, 0, 0, 0), (BADGE_RIGHT - badge, BADGE_Y, BADGE_RIGHT, BADGE_Y + BADGE_H))
            hover = Image.new("RGBA", (CELL_W + 2, CELL_H + 2), (0, 0, 0, 0))  # 1 px empty border for the marks
            hover.paste(cell, (1, 1))
            save(mark(hover), "hover_" + name + (f"_{badge}" if badge else ""), offsets=[0])
    for w in BADGES:
        save(Image.new("RGBA", (w, BADGE_H), (224, 82, 74, 255)), f"badge_{w}")


def word(text, color, name, height):
    """A word in the menu font at its own pixel size with a shadow; {@code height}: GUI px of its 12 rows."""
    font = ImageFont.truetype(FONT, 12)
    mask = Image.new("1", (200, 24), 0)
    ImageDraw.Draw(mask).text((4, 4), text, font=font, fill=1)
    mask = mask.crop(mask.getbbox())
    if mask.height != 11:
        raise ValueError(f"{text}: {mask.height} rows")
    img = Image.new("RGBA", (mask.width + 1, 12), (0, 0, 0, 0))
    img.paste(SHADOW + (255,), (1, 1), mask)
    img.paste(color + (255,), (0, 0), mask)
    save(img, name, height=height)


def small():
    save(Image.new("RGBA", (3, 3), (255, 255, 255, 255)), "px_3")
    line = Image.new("RGBA", (234, 1), (255, 255, 255, 87))
    save(line, "line")
    cross = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    for color, d in ((SHADOW, 1), ((255, 255, 255), 0)):
        for i in range(7):
            cross.putpixel((i + d, i + d), color + (255,))
            cross.putpixel((6 - i + d, i + d), color + (255,))
    save(cross, "close")
    for name, file in (("silver", "silver_hud"), ("gold", "gold_hud"), ("kokonut", "kokonut_mini")):
        coin = Image.open(os.path.join(COINS, file + ".png")).convert("RGBA")
        cell = Image.new("RGBA", (9, 9), (0, 0, 0, 0))  # the 8 px coins go bottom right, where the kokonut's picture is
        cell.paste(coin, (9 - coin.width, 9 - coin.height))
        save(cell, "coin_" + name)


def register():
    path = os.path.join(RES, "bundled-glyphs.yml")
    with open(path, encoding="utf-8", newline="") as f:
        text = f.read()
    end = "\r\n" if "\r\n" in text else "\n"
    text = re.sub(r"(?m)^  menu/bar/.*\n(    .*\n)*", "", text.replace("\r\n", "\n"))
    for gid, (height, offsets) in sorted(entries.items()):
        text += f"  {gid}:\n" + (f"    height: {height}\n" if height else "") + "    ascent: 8\n" \
            + (f"    offsets: {offsets}\n" if offsets else "")
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(text.replace("\n", end))


folder = os.path.join(OUT, "menu", "bar")
shutil.rmtree(folder, ignore_errors=True)
os.makedirs(folder)
shades()
cells()
word("메인 메뉴", (255, 255, 255), "title", 15)
word("마을", (169, 180, 190), "village", 12)
small()
register()
print(len(entries), "glyphs")
