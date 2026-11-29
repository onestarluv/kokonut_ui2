"""Rename form art (menu/kokonut/NicknameMenu, 이름 변경 신청서) in the main menu's leather-and-parchment style.

Nothing new is invented where the main menu already has a piece: the panel is cut from menu/ui/panel_272_* (its
leather border and the shaded bottom edge, stretched to 360 x 178), the buttons are dex/ui/btn_{paper,green,off}_98
widened to 160 px, and the title tab, tab join and close button are used as they are (menu/ui/tab, dex/ui/close).
New pieces in the same palette: the dark name field (like menu/ui/field_176, four border states, two halves) and
rule chips (idle / ok / bad: caps and 1..64 px fill pieces).

Writes PNG glyphs to src/main/resources/bundled-glyphs/nickname/ and adds them to bundled-glyphs.yml (ascent 8).
Glyphs must be at most 256 px each way, so the panel is two 180 px tiles and the 332 px field two halves.

usage (from Kokonut_UI): py -I tools/nickname_art.py
"""
import os
import re
import shutil

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
OUT = os.path.join(RES, "bundled-glyphs")

PANEL_W, PANEL_H = 360, 178
EDGE = 10                       # border strip taken from the main menu panel (leather 7 px + parchment shading)
PARCHMENT = (234, 219, 181)
OUTLINE = (30, 14, 6)
FIELD = (59, 42, 26)
FIELD_SHADE = (42, 28, 16)
FIELDS = {"idle": OUTLINE, "focus": (214, 160, 60), "ok": (98, 160, 58), "bad": (190, 62, 44)}
CHIPS = {"idle": ((224, 207, 164), (186, 160, 112)),   # menu/ui/chip_70 colour, darker rim
         "ok": ((204, 226, 164), (122, 168, 84)),
         "bad": ((240, 196, 176), (196, 104, 84))}
CHIP_H, FIELD_W, FIELD_H, BTN_W = 13, 332, 20, 160
written = []


def glyph(gid):
    return Image.open(os.path.join(OUT, gid + ".png")).convert("RGBA")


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


def stretch(src, w, h, edge):
    """Nine-slice: corners kept, edges stretched (they are uniform along their length), centre filled."""
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    sw, sh = src.size
    out.paste(src.crop((edge, edge, sw - edge, sh - edge)).resize((w - 2 * edge, h - 2 * edge), Image.NEAREST), (edge, edge))
    out.paste(src.crop((edge, 0, sw - edge, edge)).resize((w - 2 * edge, edge), Image.NEAREST), (edge, 0))
    out.paste(src.crop((edge, sh - edge, sw - edge, sh)).resize((w - 2 * edge, edge), Image.NEAREST), (edge, h - edge))
    out.paste(src.crop((0, edge, edge, sh - edge)).resize((edge, h - 2 * edge), Image.NEAREST), (0, edge))
    out.paste(src.crop((sw - edge, edge, sw, sh - edge)).resize((edge, h - 2 * edge), Image.NEAREST), (w - edge, edge))
    for x, y in [(0, 0), (sw - edge, 0), (0, sh - edge), (sw - edge, sh - edge)]:
        out.paste(src.crop((x, y, x + edge, y + edge)), (0 if x == 0 else w - edge, 0 if y == 0 else h - edge))
    return out


def panel():
    """The main menu panel (four 228 px tiles) rebuilt at 360 x 192 from its border strips."""
    tl, tr = glyph("menu/ui/panel_272_00"), glyph("menu/ui/panel_272_01")
    bl, br = glyph("menu/ui/panel_272_10"), glyph("menu/ui/panel_272_11")
    full = Image.new("RGBA", (456, tl.height + bl.height))
    full.paste(tl, (0, 0)); full.paste(tr, (228, 0)); full.paste(bl, (0, tl.height)); full.paste(br, (228, tl.height))
    # Only the outer strips are used; clear the inside so the main menu's divider lines do not come along.
    d = ImageDraw.Draw(full)
    d.rectangle([EDGE, EDGE, full.width - EDGE - 1, full.height - EDGE - 1], fill=PARCHMENT + (255,))
    img = stretch(full, PANEL_W, PANEL_H, EDGE)
    d = ImageDraw.Draw(img)
    d.line([14, 132, PANEL_W - 15, 132], fill=(205, 185, 138, 255))   # divider above the footer, as in the main menu
    save(img.crop((0, 0, PANEL_W // 2, PANEL_H)), "nickname/ui/panel_0")
    save(img.crop((PANEL_W // 2, 0, PANEL_W, PANEL_H)), "nickname/ui/panel_1")


def chips():
    for state, (fill, edge) in CHIPS.items():
        img, d = new(3, CHIP_H)
        d.rectangle([1, 0, 2, CHIP_H - 1], fill=edge + (255,))
        d.rectangle([0, 1, 0, CHIP_H - 2], fill=edge + (255,))
        d.rectangle([1, 1, 2, CHIP_H - 2], fill=fill + (255,))
        save(img, f"nickname/chip/{state}_l")
        save(img.transpose(Image.FLIP_LEFT_RIGHT), f"nickname/chip/{state}_r")
        for piece in (1, 2, 4, 8, 16, 32, 64):
            img, d = new(piece, CHIP_H)
            d.rectangle([0, 0, piece - 1, CHIP_H - 1], fill=fill + (255,))
            d.line([0, 0, piece - 1, 0], fill=edge + (255,))
            d.line([0, CHIP_H - 1, piece - 1, CHIP_H - 1], fill=edge + (255,))
            save(img, f"nickname/chip/{state}_{piece}")


def fields():
    """Dark inset field like menu/ui/field_176; the outline shows the state (idle, typing, free, broken/taken)."""
    half = FIELD_W // 2
    for state, rim in FIELDS.items():
        img, d = new(FIELD_W, FIELD_H)
        d.rectangle([0, 0, FIELD_W - 1, FIELD_H - 1], fill=rim + (255,))
        inset = 1 if state == "idle" else 2
        d.rectangle([inset, inset, FIELD_W - 1 - inset, FIELD_H - 1 - inset], fill=FIELD + (255,))
        d.line([inset, inset, FIELD_W - 1 - inset, inset], fill=FIELD_SHADE + (255,))
        d.line([inset, inset, inset, FIELD_H - 1 - inset], fill=FIELD_SHADE + (255,))
        save(img.crop((0, 0, half, FIELD_H)), f"nickname/ui/field_{state}_l")
        save(img.crop((half, 0, FIELD_W, FIELD_H)), f"nickname/ui/field_{state}_r")


def buttons():
    """dex/ui/btn_*_98 widened to 160 px (corners and bevel kept)."""
    for name in ("paper", "green", "off"):
        src = glyph(f"dex/ui/btn_{name}_98")
        save(stretch(src, BTN_W, src.height, 4), f"nickname/ui/btn_{name}")


def register():
    """Adds the PNG glyphs to bundled-glyphs.yml with ascent 8 (dex_glyphs.py write_defaults does the same)."""
    path = os.path.join(RES, "bundled-glyphs.yml")
    with open(path, encoding="utf-8") as f:
        text = f.read()
    text = re.sub(r"(?m)^  nickname/.*\n(    .*\n)*", "", text)
    text = text.rstrip("\n") + "\n" + "".join(f"  {gid}:\n    ascent: 8\n" for gid in sorted(written))
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


shutil.rmtree(os.path.join(OUT, "nickname"), ignore_errors=True)   # drop pieces of earlier versions
panel()
chips()
fields()
buttons()
register()
print(f"{len(written)} glyphs")
