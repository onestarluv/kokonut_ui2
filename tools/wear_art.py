"""Pictures of the 꾸미기 dressing room (menu/kokonut/DressingRoom), besides the shared pieces of skin_art.py:

- wear/zombie        the zombie's skin, laid out like a player's (its left limbs mirror the right ones)
- wear/trail/<id>    a move effect of kokonut_particle as eight 16 px pictures: the client's own particle textures, tinted as
                     the game does, and the footprints of its pack. An effect without a sheet shows its icon instead.
- wear/icon/<id>     its first picture for the list, and <id>_off for one the player has not unlocked
- wear/ground        the slab under the character, vanilla smooth stone seen as the text shader sees the body (coreBody)
- wear/shadow        what a body darkens of it
- wear/tile_*, cell*, swatch_*, worn, switch*   flat pieces of the lists, and the button for the edge of dark names
The zombie and the trails carry the corner marks (248, width - 1, height - 1, alpha 1) that let the text shader draw them
(stretch_quads.glsl coreDoll). Run it again after adding an effect to TRAILS, and add its motion to DressingRoom.TRAILS.

usage (from Kokonut_UI): py -I -X utf8 tools/wear_art.py <client jar> <Nexo pack folder>
"""
import io
import math
import os
import re
import sys
import zipfile

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
OUT = os.path.join(RES, "bundled-glyphs")
client, pack = zipfile.ZipFile(sys.argv[1]), sys.argv[2]
written = {}
WHITE, ACCENT, GREEN = (255, 255, 255), (143, 211, 255), (155, 224, 122)
PITCH, SCALE = 0.24, 4.2               # coreBody: how far the view looks down, and the large body's GUI px per skin pixel


def vanilla(path):
    return Image.open(io.BytesIO(client.read(f"assets/minecraft/textures/{path}.png"))).convert("RGBA")


def footprint(name):
    return Image.open(os.path.join(pack, "assets", "kokonut_particle", "textures", "item", name + ".png")).convert("RGBA")


def tinted(img, color):
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            p = px[x, y]
            px[x, y] = tuple(p[i] * color[i] // 255 for i in range(3)) + (p[3],)
    return out


def write(img, gid, offsets=None):
    path = os.path.join(OUT, gid + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    written[gid] = offsets


def flat(w, h, color, alpha=1.0, edge=None):
    img = Image.new("RGBA", (w, h), color + (round(255 * alpha),))
    if edge:
        for x in range(w):
            for y in range(h):
                if x in (0, w - 1) or y in (0, h - 1):
                    img.putpixel((x, y), edge + (255,))
    return img


def save(img, gid):
    """Adds the marked border and writes the glyph."""
    out = Image.new("RGBA", (img.width + 2, img.height + 2), (0, 0, 0, 0))
    out.paste(img, (1, 1))
    for x in (0, out.width - 1):
        for y in (0, out.height - 1):
            out.putpixel((x, y), (248, out.width - 1, out.height - 1, 1))
    write(out, gid, [0])


def ground(w=200, soles=13, below=9, front=9, top="block/smooth_stone", side="block/smooth_stone_slab_side"):
    """The slab the character stands on, seen as coreBody sees the body; the soles are `soles` px under the picture's top."""
    tops, sides = vanilla(top).load(), vanilla(side).load()
    deep, h = SCALE * math.sin(PITCH), soles + below + front
    out = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            total = [0.0, 0.0, 0.0]
            for k in range(8):                    # the top is seen at a flat angle: average over the pixel's height
                at = y + (k + 0.5) / 8
                across = int((x + 0.5 - w / 2) / SCALE + 800) % 16
                if at < soles + below:
                    p, light = tops[across, int((at - soles) / deep + 800 + 8) % 16], 0.74
                else:
                    p, light = sides[across, int((at - soles - below) / (SCALE * math.cos(PITCH)))], 0.48
                for i, tint in enumerate((0.86, 0.98, 1.10)):       # towards the screens' slate
                    total[i] += p[i] * light * tint / 8
            out.putpixel((x, y), tuple(min(255, round(v)) for v in total) + (255,))
    write(out, "wear/ground")
    shadow = Image.new("RGBA", (56, 11))
    for y in range(11):
        for x in range(56):
            a = 0.5 * max(0.0, 1 - math.hypot((x - 27.5) / 27, (y - 5) / 5.5)) ** 0.7
            shadow.putpixel((x, y), (0, 0, 0, round(255 * a) if a >= 0.11 else 0))
    write(shadow, "wear/shadow")


def pieces():
    for size, (w, h) in {"64x48": (64, 48), "64x32": (64, 32)}.items():
        write(flat(w, h, WHITE, 0.11), f"wear/tile_{size}")
        write(flat(w, h, ACCENT, 0.30, ACCENT), f"wear/tile_{size}_on")
    write(flat(24, 24, WHITE, 0.11), "wear/cell")
    # The color list: a square, the cell of one not owned with its smaller square, and the frame round the chosen one.
    write(flat(18, 18, WHITE, 0.11), "wear/cell_18")
    frame = Image.new("RGBA", (22, 22), WHITE + (255,))
    frame.paste((0, 0, 0, 0), (1, 1, 21, 21))
    write(frame, "wear/cell_on")
    for size in (18, 8):
        write(flat(size, size, WHITE), f"wear/swatch_{size}")
    # A tick on a dark square: the one being worn.
    worn = flat(9, 9, (20, 34, 46))
    for x, y in ((1, 4), (2, 5), (3, 6), (4, 5), (5, 4), (6, 3), (7, 2), (1, 3), (2, 4), (3, 5), (4, 4), (5, 3), (6, 2)):
        worn.putpixel((x, y), GREEN + (255,))
    write(worn, "wear/worn")
    write(flat(40, 20, WHITE, 0.11), "wear/switch")
    lit = Image.new("RGBA", (40, 20))
    for x in range(40):
        for y in range(20):
            lit.putpixel((x, y), ACCENT + (255 if x < 2 else round(255 * (0.44 - 0.14 * x / 40)),))
    write(lit, "wear/switch_on")


def sheet(gid, pictures):
    img = Image.new("RGBA", (128, 16), (0, 0, 0, 0))
    for i in range(8):
        p = pictures[i % len(pictures)]
        scale = max(1, 16 // max(p.size))
        p = p.resize((p.width * scale, p.height * scale), Image.NEAREST) if max(p.size) <= 16 else p.resize((16, 16), Image.NEAREST)
        img.paste(p, (i * 16 + (16 - p.width) // 2, (16 - p.height) // 2))
    save(img, "wear/trail/" + gid)
    icon = max((img.crop((i * 16, 0, i * 16 + 16, 16)) for i in range(8)), key=lambda p: sum(p.getchannel("A").histogram()[1:]))
    write(icon, "wear/icon/" + gid)
    off = icon.convert("LA").convert("RGBA")
    off.putalpha(icon.getchannel("A").point(lambda a: a * 65 // 100))
    write(off, f"wear/icon/{gid}_off")


def zombie():
    skin = vanilla("entity/zombie/zombie")
    out = skin.copy()
    # Limbs of the left side: each face mirrored, and the two sides swapped.
    for (sx, sy), (tx, ty) in (((40, 16), (32, 48)), ((0, 16), (16, 48))):
        for fx, fy, w, h, to in ((4, 0, 4, 4, 4), (8, 0, 4, 4, 8), (0, 4, 4, 12, 8), (4, 4, 4, 12, 4), (8, 4, 4, 12, 0), (12, 4, 4, 12, 12)):
            face = skin.crop((sx + fx, sy + fy, sx + fx + w, sy + fy + h)).transpose(Image.FLIP_LEFT_RIGHT)
            out.paste(face, (tx + to, ty + fy))
    save(out, "wear/zombie")


def note(i):
    """NoteParticle's colour for pitch i of 24."""
    import math
    wave = lambda add: max(0.0, math.sin((i / 24 + add) * math.tau) * 0.65 + 0.35)
    return tuple(round(255 * wave(a)) for a in (0.0, 1 / 3, 2 / 3))


particle = lambda name: vanilla("particle/" + name)
TRAILS = {
    "happy_villager": lambda: [particle("glint")],
    "flame": lambda: [particle("flame")],
    "heart": lambda: [particle("heart")],
    "note": lambda: [tinted(particle("note"), note(i * 3)) for i in range(8)],
    "cloud": lambda: [particle(f"generic_{i}") for i in range(7, -1, -1)],
    "enchant": lambda: [tinted(particle("sga_" + c), (206, 190, 255)) for c in "aeghkmsw"],
    "end_rod": lambda: [tinted(particle(f"glitter_{i}"), (255, 246, 226)) for i in range(7, -1, -1)],
    "pink_dust": lambda: [tinted(particle(f"generic_{i}"), (255, 154, 213)) for i in range(7, -1, -1)],
    "petal_display": lambda: [vanilla("item/pink_petals")],
    "star_display": lambda: [vanilla("item/nether_star")],
    "footprint": lambda: [footprint("footprint")],
    "paw_cat": lambda: [footprint("paw_cat")],
    "paw_dog": lambda: [footprint("paw_dog")],
    "paw_bear": lambda: [footprint("paw_bear")],
}

zombie()
ground()
pieces()
for name, pictures in TRAILS.items():
    sheet(name, pictures())
path = os.path.join(RES, "bundled-glyphs.yml")
with open(path, encoding="utf-8", newline="") as f:
    text = f.read()
end = "\r\n" if "\r\n" in text else "\n"
text = re.sub(r"(?m)^  wear/.*\n(?:    .*\n)*", "", text.replace("\r\n", "\n").rstrip("\n") + "\n")
text += "".join(f"  {g}:\n    ascent: 8\n" + (f"    offsets: {o}\n" if o else "") for g, o in sorted(written.items()))
with open(path, "w", encoding="utf-8", newline="") as f:
    f.write(text.replace("\n", end))
print(len(written), "glyphs")
