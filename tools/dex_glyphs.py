"""아이템 도감(ItemDexMenu)용 UI 글리프 PNG 생성기 (책·슬롯·버튼·탭·책갈피 등). 표준 라이브러리만 사용합니다.
아이템 아이콘·초상은 바닐라 텍스처를 그대로 쓰므로 여기서 만들지 않습니다 (tools/dex_vanilla.txt).

실행:  py -3 tools/dex_glyphs.py
결과:  src/main/resources/bundled-glyphs/dex/**.png
       플러그인이 시작할 때 plugins/CoreUi/Glyphs/dex/ 에 없으면 복사하고, 글리프 id는 "dex/ui/slot_normal" 형식입니다.
모든 크기는 GUI 픽셀 기준입니다. 이미지는 시안용 임시 아트이므로 실제 아트로 같은 이름·크기로 교체하면 됩니다.
"""
import os
import shutil
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# Every PNG under bundled-glyphs/ becomes glyph id "<folder>/<path>": dex/ui/... for the dex, menu/ui/... for the main menu.
OUT = os.path.join(ROOT, "src", "main", "resources", "bundled-glyphs")


def hexc(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


CLEAR = (0, 0, 0, 0)


def mix(c, t, k):
    return tuple(round(c[i] + (t[i] - c[i]) * k) for i in range(3)) + (c[3],)


def lighten(c, k):
    return mix(c, (255, 255, 255, 255), k)


def darken(c, k):
    return mix(c, (0, 0, 0, 255), k)


class Img:
    def __init__(self, w, h, fill=CLEAR):
        self.w, self.h = w, h
        self.px = [[fill] * w for _ in range(h)]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def rect(self, x, y, w, h, c):
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                self.set(xx, yy, c)

    def paste(self, o, ox, oy):
        for y in range(o.h):
            for x in range(o.w):
                if o.px[y][x][3]:
                    self.set(ox + x, oy + y, o.px[y][x])

    def crop(self, x, y, w, h):
        out = Img(w, h)
        for yy in range(h):
            out.px[yy] = self.px[y + yy][x:x + w]
        return out

    def scaled(self, k):
        out = Img(self.w * k, self.h * k)
        for y in range(self.h):
            for x in range(self.w):
                out.rect(x * k, y * k, k, k, self.px[y][x])
        return out

    def save(self, rel):
        if self.w > 256 or self.h > 256:  # the client shows a missing-glyph box for larger bitmap glyphs
            raise ValueError(f"{rel}: {self.w}x{self.h} exceeds 256 px; split it into tiles")
        # Glyphs shorter than 8 px cannot get ascent 8 and would land on the previous text line (painted too early);
        # transparent rows below keep every image hanging from the line its top sits on.
        if self.h < 8:
            self.px += [[CLEAR] * self.w for _ in range(8 - self.h)]
            self.h = 8
        path = os.path.join(OUT, (rel if rel.startswith(("menu/", "shop/", "quest/", "skill/", "gem/", "furniture/", "travel/")) else "dex/" + rel) + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        raw = b"".join(b"\x00" + b"".join(bytes(p) for p in row) for row in self.px)

        def chunk(tag, data):
            body = tag + data
            return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

        with open(path, "wb") as f:
            f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", self.w, self.h, 8, 6, 0, 0, 0))
                    + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def bevel(w, h, fill, edge, hi, lo, top=True, right=True, bottom=True, left=True):
    img = Img(w, h, fill)
    if top: img.rect(0, 0, w, 1, edge)
    if bottom: img.rect(0, h - 1, w, 1, edge)
    if left: img.rect(0, 0, 1, h, edge)
    if right: img.rect(w - 1, 0, 1, h, edge)
    x0, y0 = int(left), int(top)
    x1, y1 = w - 1 - int(right), h - 1 - int(bottom)
    img.rect(x0, y0, x1 - x0 + 1, 1, hi)
    img.rect(x0, y0, 1, y1 - y0 + 1, hi)
    img.rect(x0, y1, x1 - x0 + 1, 1, lo)
    img.rect(x1, y0, 1, y1 - y0 + 1, lo)
    return img


# ---------------------------------------------------------------- 8x8 원본 아이콘
SHAPES = {
    "nugget": ["........", "..cccc..", ".cwcccC.", "ccccccCC", "cccccCCC", ".ccCCCC.", "..CCCC..", "........"],
    "gem": ["........", "..wccc..", ".wccccC.", "wccccccC", "cccccCCC", ".cccCCC.", "..cCCC..", "...CC..."],
    "crystal": ["...w....", "...cw..c", ".c.cc.cC", ".cccc.cC", "cccCcccC", "ccCCcCCC", ".CCCCCC.", "........"],
    "block": ["wwwwwwwc", "wccccccC", "wccwcccC", "wccccccC", "wcccccwC", "wccccccC", "wccccccC", "cCCCCCCC"],
    "shard": ["........", "....w...", "...wc...", "...cc...", "..ccC...", "..cCC...", "...C....", "........"],
}


def mineral(shape, w, c, C):
    return {"pal": {"w": w, "c": c, "C": C}, "rows": SHAPES[shape]}


ICONS = {
    "cat_ore": {"pal": {"s": "#8A8A8A", "S": "#6A6A6A", "c": "#55D6E0", "C": "#2A9AA8"}, "rows": ["sSsssSss", "ssccsssS", "sScCssss", "ssssSccs", "Sssssccs", "sccsssSs", "scCssss.", "sssSsssS"]},
    "cat_crop": {"pal": {"y": "#E8C050", "Y": "#B08A2E", "g": "#6A9A3A"}, "rows": ["...y....", "..yYy...", "...yYy..", "..yYy...", "...yYy..", "....g...", "...g....", "..g....."]},
    "cat_plant": {"pal": {"p": "#E05A8A", "y": "#F2D640", "g": "#4E8A2E"}, "rows": ["..p.p...", ".ppypp..", "..ppp...", "...g....", ".g.g....", "..gg....", "...g....", "........"]},
    "cat_fish": {"pal": {"b": "#4F8FD6", "B": "#2F5F9E", "l": "#9CC8F0", "k": "#111111"}, "rows": ["........", "...bb...", ".lbbbb.B", "lkbbbbBB", "lbbbbbBB", ".lbbbb.B", "...bb...", "........"]},
    "cat_relic": {"pal": {"y": "#E8C050", "Y": "#A8802A", "b": "#3EC8C8"}, "rows": ["..YYYY..", ".Y....Y.", ".Y....Y.", "..Y..Y..", "..yyyy..", ".yybbyy.", ".yybbyy.", "..yyyy.."]},
    "cat_misc": {"pal": {"b": "#8A5A2A", "B": "#5E3A18", "y": "#F2C640"}, "rows": ["...BB...", "..B..B..", ".bbbbbb.", "bbbyybbb", "bbbbbbbb", "bbbbbbbb", ".bbbbbb.", "........"]},
    "mark_dex": {"pal": {"b": "#F0E6CC", "B": "#C8B890", "k": "#3B2A1A"}, "rows": ["kkkkkkk.", "kbbbbbbk", "kbBBBBbk", "kbbbbbbk", "kbBBBbbk", "kbbbbbbk", "kkkkkkkk", ".kkkkkk."]},
    "mark_reward": {"pal": {"c": "#A8743A", "C": "#6E4A22", "y": "#E8C850"}, "rows": ["........", ".CCCCCC.", "CccccccC", "CccccccC", "CCCyyCCC", "CccyycCC", "CccccccC", "CCCCCCCC"]},
    "mark_stats": {"pal": {"b": "#F0F0F0"}, "rows": ["........", "......b.", "....b.b.", "..b.b.b.", "b.b.b.b.", "b.b.b.b.", "bbbbbbbb", "........"]},
    "coin": {"pal": {"y": "#F2C640", "Y": "#C8962A", "w": "#FFF0A0"}, "rows": ["..yyyy..", ".ywwyyY.", "yywyyyYY", "yyyyyyYY", "yyyyyyYY", "yyyyyYYY", ".yYYYYY.", "..YYYY.."]},
    "scroll": {"pal": {"p": "#F0E6CC", "b": "#8A6A3A", "k": "#5A4630"}, "rows": ["bb......", "bpppppp.", ".pkkkkp.", ".pppppp.", ".pkkkpp.", ".pppppp.", ".ppppppb", "......bb"]},
    "bag": {"pal": {"b": "#8A5A2A", "B": "#5E3A18", "y": "#F2C640"}, "rows": ["...BB...", "..B..B..", ".bbbbbb.", "bbbyybbb", "bbbbbbbb", "bbbbbbbb", ".bbbbbb.", "........"]},
    "pick": {"pal": {"s": "#B8B8C8", "b": "#8A5A2A"}, "rows": ["..ssss..", ".s..b.s.", "s...b..s", "....b...", "...b....", "...b....", "..b.....", "..b....."]},
    "book": {"pal": {"b": "#F0E6CC", "B": "#C8B890", "k": "#3B2A1A"}, "rows": ["kkkkkkk.", "kbbbbbbk", "kbBBBBbk", "kbbbbbbk", "kbBBBbbk", "kbbbbbbk", "kkkkkkkk", ".kkkkkk."]},
    "trophy": {"pal": {"y": "#E8C050", "Y": "#A8802A"}, "rows": ["yyyyyyyy", "Y.yyyy.Y", "Y.yyyy.Y", ".YyyyyY.", "..YyyY..", "...YY...", "..yyyy..", ".YYYYYY."]},
    "coal": mineral("nugget", "#6A6A6A", "#3A3A3A", "#222222"),
    "copper": mineral("nugget", "#F0A070", "#D8784A", "#A85030"),
    "iron": mineral("nugget", "#F4EEE8", "#D8D0C8", "#A89888"),
    "gold": mineral("nugget", "#FFF0A0", "#F2D640", "#C8A020"),
    "lapis": mineral("gem", "#7A9AF0", "#3050C0", "#1E3080"),
    "emerald": mineral("gem", "#A0F0B8", "#3EC86A", "#1E8A44"),
    "ruby": mineral("gem", "#FFA0B0", "#E0304A", "#9A1A2E"),
    "amethyst": mineral("crystal", "#E8D0FF", "#B07AE0", "#7A4AB0"),
    "sapphire": mineral("gem", "#A0D8FF", "#3A8AE0", "#1E5AA0"),
    "moonstone": mineral("gem", "#FFFFFF", "#D0E0EC", "#98AABC"),
    "obsidian_shard": mineral("shard", "#7A5A9A", "#3A2A50", "#1E1430"),
    "firestone": mineral("crystal", "#FFE0A0", "#F08A30", "#B04A1A"),
    "amethyst_shard": mineral("shard", "#E8D0FF", "#B07AE0", "#7A4AB0"),
    "amethyst_block": mineral("block", "#E8D0FF", "#B07AE0", "#7A4AB0"),
    "golden_wheat": {"pal": {"y": "#F2D24A", "Y": "#C89A2A", "g": "#6A9A3A"}, "rows": ["..y.y...", ".yYyYy..", "..yYyY..", ".yYyYy..", "..yYy...", "...g....", "..g.....", ".g......"]},
    "trout": {"pal": {"b": "#B8C8D8", "B": "#7A8EA4", "l": "#E8F0F8", "k": "#111111", "p": "#E89AA8"}, "rows": ["........", "...bb...", ".lbbbb.B", "lkbppbBB", "lbbbbbBB", ".lbbbb.B", "...bb...", "........"]},
}
ITEMS = ["coal", "copper", "iron", "gold", "lapis", "emerald", "ruby", "amethyst", "sapphire", "moonstone", "obsidian_shard", "firestone"]
EXTRA_ICONS = ["amethyst_shard", "amethyst_block", "coin", "scroll", "bag", "pick", "book", "trophy", "golden_wheat", "trout",
               "cat_ore", "cat_crop", "cat_plant", "cat_fish", "cat_relic", "cat_misc"]
SILHOUETTE = hexc("#5A4630")


def icon8(name, tint=None):
    ic = ICONS[name]
    img = Img(8, 8)
    for y in range(8):
        for x, ch in enumerate((ic["rows"][y] + "........")[:8]):
            if ch != ".":
                img.set(x, y, tint or hexc(ic["pal"][ch]))
    return img


# ---------------------------------------------------------------- 팔레트
OUTLINE = hexc("#1E0E06")
INK = hexc("#3B2A1A")
SLOT, SLOT_DARK, SLOT_LIGHT = hexc("#D8C79C"), hexc("#A8946A"), hexc("#F6EBCF")
RED = hexc("#B03A2E")
BUTTONS = {
    "paper": ("#C9B588", "#3B2A1A", "#E6D6AC", "#9C8658"),
    "dark": ("#6B3A24", "#1E0E06", "#8A5232", "#4A2414"),
    "green": ("#4E8A2E", "#1E0E06", "#7CB856", "#2E5A1A"),
    "off": ("#D8CBA8", "#8C7A5A", "#D8CBA8", "#D8CBA8"),
}
CATS = [("ore", "#6E6E78"), ("crop", "#A8842A"), ("plant", "#B0607A"), ("fish", "#3F6FA8"), ("relic", "#7A5A9A"), ("misc", "#5E6E5A")]
MARKS = [("dex", "#B03A2E"), ("reward", "#C9A23A"), ("stats", "#3F6FA8")]
FRAMES = {"cave": ("#4A3E5E", "#3A3046", "#55486A"), "deep": ("#2E3A4E", "#232C3C", "#3A4860"),
          "field": ("#7FA0C8", "#4E7A36", "#6CA04A"), "sea": ("#3E6A98", "#2A4E74", "#4A7AAA"),
          "lava": ("#5A2E22", "#3E1E16", "#7A3A26"), "locked": ("#3A4650", "#2E363E", "#46525C")}


def book():
    W, H = 456, 272
    img = bevel(W, H, hexc("#6B3A24"), OUTLINE, hexc("#9A5A36"), hexc("#3E1E10"))
    for x0, shade_x in ((7, 221), (232, 232)):
        img.rect(x0, 7, 217, 258, hexc("#EADBB5"))
        img.rect(x0, 263, 217, 2, hexc("#CDB98A"))
        img.rect(shade_x, 7, 3, 256, hexc("#DCCBA0"))
    img.rect(224, 7, 8, 258, hexc("#4A2414"))
    img.rect(227, 7, 1, 258, hexc("#2A1208"))
    return img


QMARK = [".###.", "#...#", "....#", "..##.", "..#..", ".....", "..#.."]


def slot(state):
    img = Img(20, 20, {"normal": SLOT, "selected": hexc("#F4E6B8"), "locked": hexc("#D2C091")}[state])
    img.rect(0, 0, 20, 1, SLOT_DARK)
    img.rect(0, 0, 1, 20, SLOT_DARK)
    img.rect(1, 19, 19, 1, SLOT_LIGHT)
    img.rect(19, 1, 1, 19, SLOT_LIGHT)
    if state == "selected":
        for (x, y, w, h) in ((0, 0, 20, 1), (0, 19, 20, 1), (0, 0, 1, 20), (19, 0, 1, 20)):
            img.rect(x, y, w, h, RED)
    if state == "locked":
        for y, row in enumerate(QMARK):
            for x, ch in enumerate(row):
                if ch == "#":
                    img.set(8 + x, 6 + y, SLOT_DARK)
    return img


def button(kind, w):
    fill, edge, hi, lo = (hexc(c) for c in BUTTONS[kind])
    return bevel(w, 20, fill, edge, hi, lo)


def tab(color, active):
    c = hexc(color) if active else darken(hexc(color), 0.28)
    h = 22 if active else 20
    img = bevel(56, h, c, OUTLINE, lighten(c, 0.35), darken(c, 0.25), bottom=not active)
    if active:
        img.rect(1, h - 2, 54, 2, c)
    return img  # the vanilla item icon is drawn on top by ItemDexMenu


def mark(name, color, active):
    c = hexc(color) if active else darken(hexc(color), 0.25)
    w = 26 if active else 22
    img = bevel(w, 20, c, OUTLINE, lighten(c, 0.35), darken(c, 0.3), left=False)
    return img  # the vanilla item icon is drawn on top by ItemDexMenu


def close():
    img = bevel(20, 20, hexc("#9A2E2E"), OUTLINE, hexc("#C25444"), hexc("#6A1A16"))
    for dx, colour in ((1, hexc("#3A0E0A")), (0, hexc("#FFFFFF"))):
        for i in range(8):
            img.set(6 + i + dx, 6 + i + dx, colour)
            img.set(13 - i + dx, 6 + i + dx, colour)
    return img


def frame(name):
    sky, ground, hi = (hexc(c) for c in FRAMES[name])
    img = Img(200, 88, sky)
    img.rect(0, 66, 200, 22, ground)
    img.rect(0, 66, 200, 1, hi)
    for (x, y, w, h) in ((0, 0, 200, 1), (0, 87, 200, 1), (0, 0, 1, 88), (199, 0, 1, 88)):
        img.rect(x, y, w, h, INK)
    return img


def bar_bg(w):
    img = Img(w, 5, hexc("#CDB98A"))
    for (x, y, ww, h) in ((0, 0, w, 1), (0, 4, w, 1), (0, 0, 1, 5), (w - 1, 0, 1, 5)):
        img.rect(x, y, ww, h, hexc("#5A4630"))
    return img


def bar_piece(w, kind):
    top, body = {"fill": ("#9CD46A", "#6BA83A"), "seen": ("#A8946A", "#A8946A")}[kind]
    img = Img(w, 3, hexc(body))
    img.rect(0, 0, w, 1, hexc(top))
    return img


def pip(on):
    c = hexc("#9A62E0") if on else hexc("#C8B890")
    img = Img(6, 6, c)
    img.rect(1, 5, 5, 1, darken(c, 0.3))
    img.rect(5, 1, 1, 5, darken(c, 0.3))
    return img


def main():
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    # The book is drawn at y=20; splitting at 133 puts the lower tiles' top on a 9px line (y=153), so nothing
    # above that line can be painted over by them (CoreUi paints line by line, each glyph on its top line).
    b = book()
    for r, (y0, h) in enumerate(((0, 133), (133, 139))):
        for c in range(2):
            b.crop(c * 228, y0, 228, h).save(f"ui/page_{r}_{c}")
    for key, color in CATS:  # covers the book's top edge under the active tab
        Img(54, 2, hexc(color)).save(f"ui/tab_{key}_join")
    for s in ("normal", "selected", "locked"):
        slot(s).save(f"ui/slot_{s}")
    close().save("ui/close")
    for kind, widths in {"paper": (20, 24, 36, 52, 98, 100), "dark": (36,), "green": (46, 60, 98, 100), "off": (46, 60, 98, 100)}.items():
        for w in widths:
            button(kind, w).save(f"ui/btn_{kind}_{w}")
    for key, color in CATS:
        tab(color, True).save(f"ui/tab_{key}_on")
        tab(color, False).save(f"ui/tab_{key}_off")
    for name, color in MARKS:
        mark(name, color, True).save(f"ui/bookmark_{name}_on")
        mark(name, color, False).save(f"ui/bookmark_{name}_off")
    for name in FRAMES:
        frame(name).save(f"ui/frame_{name}")
    for w in (200, 100):
        bar_bg(w).save(f"ui/bar_{w}")
    n = 1
    while n <= 128:
        bar_piece(n, "fill").save(f"ui/fill_{n}")
        bar_piece(n, "seen").save(f"ui/seen_{n}")
        n *= 2
    pip(True).save("ui/pip_on")
    pip(False).save("ui/pip_off")
    # Item icons and portraits are vanilla textures (tools/dex_vanilla.txt + VanillaGlyphs.java), not PNGs here.
    menu_glyphs()
    shop_glyphs()
    quest_glyphs()
    item_dex_glyphs()
    skill_glyphs()
    gem_glyphs()
    furniture_glyphs()
    travel_glyphs()
    icon_art()
    write_defaults()
    count = sum(len(f) for _, _, f in os.walk(OUT))
    print(f"{count} glyph PNGs -> {OUT}")


HEIGHTS = {}  # glyph id -> display height when it differs from the PNG (scaled by the client)
OFFSETS = {}  # glyph id -> the only vertical offsets (y % 9) it is drawn at; large icon sets ship one font provider each


def icon_art():
    """Kokonut icons drawn by hand (art/icons/*.png, 16x16; the same files are Nexo items icon_<name>,
    except silver, gold and kokonut: the 8x8 HUD pictures centred with an empty border).
    Each becomes menu/icon/<name> (16 px) and menu/icon/<name>_32 (same image shown at 32 px)."""
    src = os.path.join(ROOT, "art", "icons")
    if not os.path.isdir(src):
        return
    dst = os.path.join(OUT, "menu", "icon")
    os.makedirs(dst, exist_ok=True)
    for fn in sorted(os.listdir(src)):
        if not fn.endswith(".png"):
            continue
        name = fn[:-4]
        shutil.copyfile(os.path.join(src, fn), os.path.join(dst, name + ".png"))
        shutil.copyfile(os.path.join(src, fn), os.path.join(dst, name + "_32.png"))
        HEIGHTS["menu/icon/" + name + "_32"] = 32


def menu_glyphs():
    """Main menu (MainMenu.java): same leather-and-parchment kit as the dex. Sizes in GUI px.
    New sizes get new file names: bundled glyphs are only copied to a server when missing, so reusing a name would
    keep the old image there."""
    W, H = 320, 116
    panel = bevel(W, H, hexc("#6B3A24"), OUTLINE, hexc("#9A5A36"), hexc("#3E1E10"))
    panel.rect(7, 7, W - 14, H - 14, hexc("#EADBB5"))
    panel.rect(7, H - 9, W - 14, 2, hexc("#CDB98A"))
    panel.rect(14, 40, W - 28, 1, hexc("#CDB98A"))  # divider under the profile row
    # The client cannot draw a bitmap glyph wider than 256 px (it shows a missing-glyph box), so wide art is tiled.
    panel.crop(0, 0, 160, H).save(f"menu/ui/panel_{H}_0")
    panel.crop(160, 0, 160, H).save(f"menu/ui/panel_{H}_1")
    c = hexc("#B03A2E")
    tab_img = bevel(88, 22, c, OUTLINE, lighten(c, 0.35), darken(c, 0.25), bottom=False)
    tab_img.rect(1, 20, 86, 2, c)
    tab_img.save("menu/ui/tab")
    Img(86, 2, c).save("menu/ui/tab_join")
    # Inactive title tab (main menu ↔ 마을): the dex's inactive-tab shading of the same red, 20 px with a bottom edge.
    off = darken(c, 0.28)
    bevel(88, 20, off, OUTLINE, lighten(off, 0.35), darken(off, 0.25)).save("menu/ui/tab_off")
    # 마을 tab in green (the main menu is red): active tab + join strip, and the inactive tab for the main menu.
    green = hexc("#4E8A2E")
    gtab = bevel(88, 22, green, OUTLINE, lighten(green, 0.35), darken(green, 0.25), bottom=False)
    gtab.rect(1, 20, 86, 2, green)
    gtab.save("menu/ui/tab_green")
    Img(86, 2, green).save("menu/ui/tab_green_join")
    goff = darken(green, 0.28)
    bevel(88, 20, goff, OUTLINE, lighten(goff, 0.35), darken(goff, 0.25)).save("menu/ui/tab_green_off")
    orange_tabs()
    # Selected state of the 36 px icon well (village icon picker): the well with the dex's red selection border.
    sel = Img(36, 36, hexc("#C9B588"))
    for (x, y, w, h) in ((0, 0, 36, 1), (0, 35, 36, 1), (0, 0, 1, 36), (35, 0, 1, 36)):
        sel.rect(x, y, w, h, RED)
    sel.save("menu/ui/well_selected")
    bevel(40, 54, SLOT, INK, SLOT_LIGHT, SLOT_DARK).save("menu/ui/card_40")  # icon + name only
    # 12x12 frame for the player's 8x8 skin face (client-drawn text object, cannot be scaled).
    bevel(12, 12, SLOT, INK, SLOT_DARK, SLOT_LIGHT).save("menu/ui/head_frame")
    well = Img(36, 36, hexc("#C9B588"))
    well.rect(0, 0, 36, 1, hexc("#A8946A"))
    well.rect(0, 0, 1, 36, hexc("#A8946A"))
    well.save("menu/ui/well")
    for w in (70,):
        chip = Img(w, 16, hexc("#E0CFA4"))
        chip.save(f"menu/ui/chip_{w}")
    unknown = Img(16, 16)  # fallback icon for items without a vanilla icon glyph
    for y, row in enumerate(QMARK):
        for x, ch in enumerate(row):
            if ch == "#":
                unknown.rect(3 + x * 2, 1 + y * 2, 2, 2, SLOT_DARK)
    unknown.save("menu/ui/unknown_item")
    for w in (12, 18):  # unread mail badge: 1-2 digits / "99+"
        bevel(w, 12, RED, OUTLINE, lighten(RED, 0.3), darken(RED, 0.3)).save(f"menu/ui/badge_{w}")
    main_panel_wide()
    title_glyphs()


def main_panel_wide():
    """Main menu at the village/dex book size (456 x 272 under the tabs): one parchment page, divider under the
    profile row (y 40) and above the 장비 · 동료 row (y 122). Tiled 228 px wide and split at y 133 (screen y 153,
    like the book) because the client cannot draw glyphs over 256 px."""
    W, H = 456, 272
    panel = bevel(W, H, hexc("#6B3A24"), OUTLINE, hexc("#9A5A36"), hexc("#3E1E10"))
    panel.rect(7, 7, W - 14, H - 14, hexc("#EADBB5"))
    panel.rect(7, H - 9, W - 14, 2, hexc("#CDB98A"))
    panel.rect(14, 40, W - 28, 1, hexc("#CDB98A"))
    panel.rect(14, 122, W - 28, 1, hexc("#CDB98A"))
    for row, (y, h) in enumerate(((0, 133), (133, H - 133))):
        for col in range(2):
            panel.crop(col * 228, y, 228, h).save(f"menu/ui/panel_{H}_{row}{col}")


def title_glyphs():
    """Title screen (TitleMenu.java), same kit as the dex: the dark search field of the dex concept and the
    vanilla-style name plates (black at 25 %) shown over the head in the detail frame."""
    field = Img(176, 18, INK)
    field.rect(0, 0, 176, 1, OUTLINE)
    field.rect(0, 17, 176, 1, OUTLINE)
    field.rect(0, 0, 1, 18, OUTLINE)
    field.rect(175, 0, 1, 18, OUTLINE)
    field.rect(1, 1, 174, 1, hexc("#2A1C10"))
    field.rect(1, 1, 1, 16, hexc("#2A1C10"))
    field.save("menu/ui/field_176")
    for w in range(24, 201, 8):
        Img(w, 11, (0, 0, 0, 64)).save(f"menu/ui/plate_{w}")
    # Dark backing behind title names (the search field's leather ink): titles use chat colours chosen for a dark
    # chat background, so yellow or pink titles vanish on parchment without it.
    for w in range(8, 201, 8):
        tag = Img(w, 11, INK)
        tag.rect(0, 10, w, 1, OUTLINE)
        tag.save(f"menu/ui/tag_{w}")
    # Main menu profile backing (head, name, title), the colour of the currency chips.
    Img(148, 22, hexc("#E0CFA4")).save("menu/ui/profile_148")
    # Fitted profile backing: 8 px steps, drawn as the largest step plus an 8 px piece over its end (MainMenu).
    for w in range(8, 161, 8):
        Img(w, 22, hexc("#E0CFA4")).save(f"menu/ui/profile_bg_{w}")
    # Player faces drawn from the skin (SkinFaces): one white 2x2 dot per face pixel, tinted with the pixel colour,
    # and a 20x20 frame for the 16 px face. The client's own head object is fixed at 8x8.
    Img(2, 2, (255, 255, 255, 255)).save("menu/ui/px_2")
    bevel(20, 20, SLOT, INK, SLOT_DARK, SLOT_LIGHT).save("menu/ui/head_frame_20")


# Shop (ShopMenu.java): laid out like the title screen, so it reuses the book, title tab, search field, slots and
# buttons; only the wallet chips, quantity field and divider are new. Currency icons are the main menu's 16 px
# menu/icon/<silver|gold|kokonut> (art/icons).
def shop_glyphs():
    Img(64, 16, hexc("#E0CFA4")).save("shop/ui/chip_64")  # wallet chip (chip_70 colour): 16 px currency icon + amount
    bevel(36, 20, SLOT_LIGHT, INK, SLOT_DARK, SLOT_LIGHT).save("shop/ui/qty_36")  # inset quantity field
    divider = Img(200, 1, hexc("#CDB98A"))
    divider.save("shop/ui/divider_200")


# Quest screens (QuestMenu, QuestOfferMenu): only the NPC speech bubble is new; slots, bars and buttons are the dex kit.
def quest_glyphs():
    W, H = 200, 46
    bubble = Img(W, H, SLOT_LIGHT)
    for (x, y, w, h) in ((1, 0, W - 2, 1), (1, H - 1, W - 2, 1), (0, 1, 1, H - 2), (W - 1, 1, 1, H - 2)):
        bubble.rect(x, y, w, h, SLOT_DARK)  # 1 px border, corners left open for a rounded look
    bubble.rect(1, H - 2, W - 2, 1, hexc("#E6D6AC"))  # soft lower shade
    bubble.save("quest/ui/speech_200")
    quest_journal_glyphs()


def quest_journal_glyphs():
    """Journal: status tabs, the list / detail panels (split at y 153 like the book), rows, dots and the progress strip."""
    for kind in ("dark", "paper"):
        button(kind, 64).save(f"ui/btn_{kind}_64")
    face, rim = hexc("#E3D2A4"), hexc("#A8926A")
    for name, h, top, bottom in (("list", 83, True, False), ("detail", 122, True, False), ("bottom", 98, False, True)):
        panel = Img(200, h, face)
        panel.rect(0, 0, 1, h, rim)
        panel.rect(199, 0, 1, h, rim)
        if top:
            panel.rect(0, 0, 200, 1, rim)
        if bottom:
            panel.rect(0, h - 1, 200, 1, rim)
        panel.save(f"quest/ui/panel_{name}")
    Img(194, 13, hexc("#D3BF8C")).save("quest/ui/group_194")
    row = Img(194, 14, hexc("#F4DF9C"))
    for (x, y, w, h) in ((0, 0, 194, 1), (0, 13, 194, 1), (0, 0, 1, 14), (193, 0, 1, 14)):
        row.rect(x, y, w, h, hexc("#B07A1E"))
    row.save("quest/ui/row_194")
    Img(188, 13, SLOT_LIGHT).save("quest/ui/strip_188")
    Img(188, 1, rim).save("quest/ui/rule_188")
    for name, color in (("active", "#C98A1C"), ("ready", "#4E9A2C"), ("offered", "#8A6A48"), ("done", "#A8926A")):
        dot = Img(5, 5, hexc(color))
        for (x, y) in ((0, 0), (4, 0), (0, 4), (4, 4)):
            dot.set(x, y, CLEAR)
        dot.save(f"quest/ui/dot_{name}")


# Skill tree (SkillMenu.java, prototype): node frames per state, the selection ring, connectors drawn in the gaps
# between node rows, the hub medallion, a gold XP fill, check/cross marks and the gold/blue tabs (보상, 정보).
SKILL_NODES = {  # state: (outline, inner border, fill)
    "on": ("#7A5210", "#F2C640", "#F8E9B4"),
    "open": ("#2E5A1A", "#7CB856", "#F6EBCF"),
    "locked": ("#8C7A5A", "#B8A67C", "#C9B88E"),
}
SKILL_EDGES = {"on": "#C0841A", "off": "#C2AE82"}
CHECK = ["........", ".......#", "......##", "#....##.", "##..##..", ".####...", "..##....", "........"]
CROSS = ["........", ".##..##.", ".######.", "..####..", "..####..", ".######.", ".##..##.", "........"]


def skill_node(state):
    """36 px node frame (the 32 px skill icon goes inside at +2): outline, a 2 px border in the state colour, fill."""
    edge, inner, fill = (hexc(c) for c in SKILL_NODES[state])
    img = Img(36, 36, fill)
    for i, c in enumerate((edge, inner, inner)):
        for (x, y, w, h) in ((i, i, 36 - 2 * i, 1), (i, 35 - i, 36 - 2 * i, 1), (i, i, 1, 36 - 2 * i), (35 - i, i, 1, 36 - 2 * i)):
            img.rect(x, y, w, h, c)
    for (x, y) in ((0, 0), (35, 0), (0, 35), (35, 35)):  # open corners: rounder than the square item slots
        img.set(x, y, CLEAR)
    return img


def skill_sheet():
    """The skill screen's tall page (456 x 456, drawn at y 20): leather edge, one parchment sheet, a line under the
    header (y 66) and one above the tree (y 190), both in canvas coordinates."""
    W, H = 456, 456
    img = bevel(W, H, hexc("#6B3A24"), OUTLINE, hexc("#9A5A36"), hexc("#3E1E10"))
    img.rect(7, 7, W - 14, H - 14, hexc("#EADBB5"))
    img.rect(7, H - 9, W - 14, 2, hexc("#CDB98A"))
    for y in (66, 190):
        img.rect(15, y - 20, W - 30, 1, hexc("#CDB98A"))
    return img


def skill_elbow(dx, h, color):
    """2 px connector from the top-left corner down to the bottom-right one ((dx + 2) x h), bent in the middle."""
    img = Img(dx + 2, h)
    mid = h // 2 - 1
    img.rect(0, 0, 2, mid + 2, color)
    img.rect(0, mid, dx + 2, 2, color)
    img.rect(dx, mid, 2, h - mid, color)
    return img


def mirrored(img):
    out = Img(img.w, img.h)
    for y in range(img.h):
        out.px[y] = img.px[y][::-1]
    return out


def skill_glyphs():
    for state in SKILL_NODES:
        skill_node(state).save(f"skill/ui/node_{state}")
        key = Img(8, 8, hexc(SKILL_NODES[state][2]))  # legend swatch
        for (x, y, w, h) in ((0, 0, 8, 1), (0, 7, 8, 1), (0, 0, 1, 8), (7, 0, 1, 8)):
            key.rect(x, y, w, h, hexc(SKILL_NODES[state][0]))
        for (x, y, w, h) in ((1, 1, 6, 1), (1, 6, 6, 1), (1, 1, 1, 6), (6, 1, 1, 6)):
            key.rect(x, y, w, h, hexc(SKILL_NODES[state][1]))
        key.save(f"skill/ui/key_{state}")
    # Selection ring: over the node's outer 2 px, so the inner border still shows the state.
    ring = Img(36, 36)
    for (x, y, w, h) in ((1, 0, 34, 2), (1, 34, 34, 2), (0, 1, 2, 34), (34, 1, 2, 34)):
        ring.rect(x, y, w, h, RED)
    ring.save("skill/ui/ring")
    # Hub medallion (36 px, the 32 px skill icon goes inside): dark leather with a gold rim.
    hub = Img(36, 36, hexc("#4A2414"))
    for i, c in enumerate((OUTLINE, hexc("#E8C050"), hexc("#A8802A"))):
        for (x, y, w, h) in ((i, i, 36 - 2 * i, 1), (i, 35 - i, 36 - 2 * i, 1), (i, i, 1, 36 - 2 * i), (35 - i, i, 1, 36 - 2 * i)):
            hub.rect(x, y, w, h, c)
    for (x, y) in ((0, 0), (35, 0), (0, 35), (35, 35)):
        hub.set(x, y, CLEAR)
    hub.save("skill/ui/hub")
    # Connectors in the 9 px gap between node rows (45 px apart, columns 30 px per half step): v9 straight down,
    # r<dx>/l<dx> an elbow to the lower right/left. Elbows to every child of one node share their top half, so
    # together they draw the bracket of a split (r120/l120: the root's two branches).
    for state, color in SKILL_EDGES.items():
        c = hexc(color)
        Img(2, 9, c).save(f"skill/ui/edge_{state}_v9")
        for dx in (60, 120):
            elbow = skill_elbow(dx, 9, c)
            elbow.save(f"skill/ui/edge_{state}_r{dx}")
            mirrored(elbow).save(f"skill/ui/edge_{state}_l{dx}")
    # The tall page, cut into tiles at node-row tops (y 198 and 378), so no node, ring or connector crosses a tile
    # edge (a tile starting on a later text line would paint over it). Columns: glyphs stay under 256 px.
    sheet = skill_sheet()
    for r, (y0, h) in enumerate(((0, 178), (178, 180), (358, 98))):
        for col in range(2):
            sheet.crop(col * 228, y0, 228, h).save(f"skill/ui/sheet_{r}_{col}")
    # XP bar fill (gold; the dex's green fill means "collected").
    n = 1
    while n <= 128:
        piece = Img(n, 3, hexc("#E2AC2C"))
        piece.rect(0, 0, n, 1, hexc("#F8DC6E"))
        piece.save(f"skill/ui/xp_{n}")
        n *= 2
    for name, rows, color in (("check", CHECK, "#3E7A22"), ("cross", CROSS, "#A83A2A")):
        mark_img = Img(8, 8)
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch == "#":
                    mark_img.set(x, y, hexc(color))
        mark_img.save(f"skill/ui/{name}")
    # Skill tabs above the book (SkillMenu): five 80 px tabs fit between the book's left edge and the close button.
    for name, color in (("farming", "#4E8A2E"), ("cooking", "#C4682A"), ("fishing", "#3F6FA8"),
                        ("mining", "#B8892A"), ("adventure", "#B03A2E")):
        c = hexc(color)
        on = bevel(80, 22, c, OUTLINE, lighten(c, 0.35), darken(c, 0.25), bottom=False)
        on.rect(1, 20, 78, 2, c)
        on.save(f"skill/ui/tab_{name}")
        Img(78, 2, c).save(f"skill/ui/tab_{name}_join")
        off = darken(c, 0.28)
        bevel(80, 20, off, OUTLINE, lighten(off, 0.35), darken(off, 0.25)).save(f"skill/ui/tab_{name}_off")



# Gem cutting (GemMenu.java, prototype): 16 px facets (8x8 pixel art doubled, 14 px visible, 1 px clear margin).
# good (견고함·아름다움 landed, blue), bad (결함 landed, red) and miss (any line, black) are the user's art in
# art/gem/, copied as-is; empty is drawn here in the same blocky diamond so the row lines up.
GEM_ROWS = ((3, 3), (2, 4), (1, 5), (0, 6), (1, 5), (2, 4), (3, 3))  # diamond: first/last 2 px block per row


def gem_glyphs():
    art = os.path.join(ROOT, "art", "gem")
    target = os.path.join(OUT, "gem", "ui")
    os.makedirs(target, exist_ok=True)
    for name in ("good", "bad", "miss"):
        shutil.copyfile(os.path.join(art, f"facet_{name}.png"), os.path.join(target, f"facet_{name}.png"))
    empty = Img(16, 16)
    for row, (a, b) in enumerate(GEM_ROWS):
        for k in range(a, b + 1):
            edge = k in (a, b) or row in (0, len(GEM_ROWS) - 1)
            empty.rect(1 + k * 2, 1 + row * 2, 2, 2, hexc("#8C7A5A") if edge else hexc("#D9C9A3"))
    empty.save("gem/ui/facet_empty")


# ---------------------------------------------------------------- 가구 제작대 (바닐라 컨테이너 스타일)
# 좌표는 menu/furniture/FurnitureMenu 와 같아야 한다 (GUI px).
FURN_W, FURN_H = 226, 135
FURN_WOODS, FURN_WOOD_COLS = 13, 4  # 나무 칸: 한 줄에 4개, 나무 수만큼만 그린다
FURN_ICON_OFFSET = 2  # 가구 그림은 y % 9 == 2 자리에만 그린다 (바닐라 아이템 아이콘과 같은 자리)


def inset(img, x, y, w, h, fill="#8B8B8B", dark="#373737", light="#FFFFFF"):
    """바닐라 슬롯 모양: 위·왼쪽 어두운 선, 아래·오른쪽 밝은 선, 두 색이 만나는 모서리는 바탕색.
    색을 바꾸면 석재 절단기의 조합법 버튼·스크롤 손잡이처럼 볼록한 모양도 같은 규칙으로 그려진다."""
    img.rect(x, y, w, h, hexc(fill))
    img.rect(x, y, w - 1, 1, hexc(dark))
    img.rect(x, y, 1, h - 1, hexc(dark))
    img.rect(x + 1, y + h - 1, w - 1, 1, hexc(light))
    img.rect(x + w - 1, y + 1, 1, h - 1, hexc(light))


def vanilla_panel(w, h):
    """바닐라 컨테이너 배경: 검은 외곽선(모서리 둥글림), 왼쪽·위 흰 2px, 오른쪽·아래 회색 2px."""
    colors = {"K": hexc("#000000"), "W": hexc("#FFFFFF"), "C": hexc("#C6C6C6"), "S": hexc("#555555"), ".": CLEAR}
    img = Img(w, h, colors["C"])
    img.rect(0, 0, w, 1, colors["K"])
    img.rect(0, h - 1, w, 1, colors["K"])
    img.rect(0, 0, 1, h, colors["K"])
    img.rect(w - 1, 0, 1, h, colors["K"])
    img.rect(1, 1, w - 2, 2, colors["W"])
    img.rect(1, 1, 2, h - 2, colors["W"])
    img.rect(w - 3, 1, 2, h - 2, colors["S"])
    img.rect(1, h - 3, w - 2, 2, colors["S"])
    corners = {(0, 0): ("..KK", ".KWW", "KWWW", "KWWW"), (w - 4, 0): ("K...", "WK..", "WCK.", "CSSK"),
               (0, h - 4): ("KWWC", ".KCS", "..KS", "...K"), (w - 4, h - 4): ("SSSK", "SSSK", "SSK.", "KK..")}
    for (cx, cy), rows in corners.items():
        for dy, row in enumerate(rows):
            for dx, ch in enumerate(row):
                img.px[cy + dy][cx + dx] = colors[ch]
    return img


def furniture_glyphs():
    """가구 제작대 화면: 배경 패널(나무 칸, 가구 목록 자리, 스크롤 홈, 미리보기 칸을 함께 그림)과
    조합법 버튼·스크롤 손잡이·재료 칸·제작 버튼. 가구 그림은 tools/furniture_icons.py 가 art/furniture 에 만든다."""
    panel = vanilla_panel(FURN_W, FURN_H)
    for i in range(FURN_WOODS):
        inset(panel, 8 + i % FURN_WOOD_COLS * 18, 19 + i // FURN_WOOD_COLS * 18, 18, 18)
    left = 8 + FURN_WOOD_COLS * 18 + 7                             # 나무 칸 오른쪽 끝에서 7px 띄운다
    inset(panel, left, 18, 66, 74, fill="#51493A", light="#6B614C")  # 조합법 버튼 4x4 (16x18) 자리
    inset(panel, left + 68, 18, 14, 74)                            # 스크롤 홈
    inset(panel, left + 89, 36, 36, 36)                            # 미리보기 칸 (32px 그림)
    # 크기가 바뀌면 이름도 바꾼다 (서버 Glyphs 폴더의 예전 파일은 덮어쓰지 않으므로)
    panel.save(f"furniture/ui/panel_{FURN_W}")

    slot = Img(18, 18)
    inset(slot, 0, 0, 18, 18)
    slot.save("furniture/ui/slot")
    chosen = Img(20, 20, hexc("#FFFFFF"))                          # 고른 나무: 칸보다 1px 큰 흰 테(2px), 그림 위에 덧그린다
    chosen.rect(2, 2, 16, 16, CLEAR)
    chosen.save("furniture/ui/wood_on")

    for name, hi, fill, lo in (("recipe", "#E0CA9F", "#A09172", "#544C3B"), ("recipe_on", "#211D17", "#51493A", "#6B614C")):
        img = Img(16, 18)
        inset(img, 0, 0, 16, 18, fill=fill, dark=hi, light=lo)
        img.save("furniture/ui/" + name)
    scroller = Img(12, 15)
    inset(scroller, 0, 0, 12, 15, fill="#C3C3C3", dark="#FFFFFF", light="#9C9C9C")
    scroller.rect(1, 1, 10, 13, hexc("#E4E4E4"))
    for y in range(2, 14, 2):
        scroller.rect(2, y, 8, 1, hexc("#C3C3C3"))
    scroller.save("furniture/ui/scroller")

    button = Img(50, 20, hexc("#000000"))
    button.rect(1, 1, 48, 18, hexc("#B1B1B1"))
    button.rect(1, 1, 48, 1, hexc("#D5D5D5"))
    button.rect(1, 1, 1, 16, hexc("#D5D5D5"))
    button.rect(1, 17, 48, 2, hexc("#9C9C9C"))
    button.save("furniture/ui/button_50")
    off = Img(50, 20, hexc("#000000"))
    off.rect(1, 1, 48, 18, hexc("#727272"))
    off.save("furniture/ui/button_50_off")

    art = os.path.join(ROOT, "art", "furniture")
    for kind, height in (("icon", 16), ("preview", 32)):       # 원본은 2배 크기(32/64px)라 큰 GUI 배율에서 또렷하다
        src, dst = os.path.join(art, kind), os.path.join(OUT, "furniture", kind)
        if not os.path.isdir(src):
            continue
        os.makedirs(dst, exist_ok=True)
        for fn in sorted(os.listdir(src)):
            if fn.endswith(".png"):
                shutil.copyfile(os.path.join(src, fn), os.path.join(dst, fn))
                HEIGHTS[f"furniture/{kind}/{fn[:-4]}"] = height
                OFFSETS[f"furniture/{kind}/{fn[:-4]}"] = [FURN_ICON_OFFSET]


# ---------------------------------------------------------------- 서버 이동 (바닐라 컨테이너 스타일)
# 좌표는 menu/travel/TravelMenu 와 같아야 한다 (GUI px). 칸·선택 테·스크롤 손잡이·버튼은 furniture/ui 것을 같이 쓴다.
TRAVEL_W, TRAVEL_H = 252, 136
TRAVEL_TAB_W, TRAVEL_ROW_W, TRAVEL_ROWS = 48, 166, 4  # 분류 4개와 서버 줄 4개가 같은 높이로 나란히 선다


def travel_glyphs():
    """서버 이동 화면: 배경 패널(분류 자리, 서버 목록 자리, 스크롤 홈 포함), 분류 버튼과 목록 한 줄(보통·선택),
    현재 위치 표시, 혼잡도 점 4색."""
    panel = vanilla_panel(TRAVEL_W, TRAVEL_H)
    height = TRAVEL_ROWS * 18 + 2
    list_x = 8 + TRAVEL_TAB_W + 2 + 2
    inset(panel, 8, 18, TRAVEL_TAB_W + 2, height, fill="#51493A", light="#6B614C")       # 분류 버튼 4개 (48x18) 자리
    inset(panel, list_x, 18, TRAVEL_ROW_W + 2, height, fill="#51493A", light="#6B614C")  # 서버 줄 4개 (166x18) 자리
    inset(panel, list_x + TRAVEL_ROW_W + 4, 18, 14, height)                              # 스크롤 홈
    panel.save(f"travel/ui/panel_{TRAVEL_W}")
    # 석재 절단기 조합법 버튼과 같은 색: 보통(밝은 황갈색), 선택(어두운 갈색)
    for name, width in (("tab", TRAVEL_TAB_W), ("row", TRAVEL_ROW_W)):
        for suffix, hi, fill, lo in (("", "#E0CA9F", "#A09172", "#544C3B"), ("_on", "#211D17", "#51493A", "#6B614C")):
            img = Img(width, 18)
            inset(img, 0, 0, width, 18, fill=fill, dark=hi, light=lo)
            img.save(f"travel/ui/{name}{suffix}")
    # 현재 위치 표시: 흰 삼각형 (메뉴에서 색을 곱해 쓴다)
    here = Img(4, 7)
    for y, w in enumerate((1, 2, 3, 4, 3, 2, 1)):
        here.rect(0, y, w, 1, hexc("#FFFFFF"))
    here.save("travel/ui/here")
    # 넘길 줄이 없을 때의 스크롤 손잡이 (바닐라처럼 어둡게)
    off = Img(12, 15)
    inset(off, 0, 0, 12, 15, fill="#6A6A6A", dark="#8B8B8B", light="#373737")
    off.rect(1, 1, 10, 13, hexc("#787878"))
    for y in range(2, 14, 2):
        off.rect(2, y, 8, 1, hexc("#6A6A6A"))
    off.save("travel/ui/scroller_off")
    for name, color in (("smooth", "#5FD03A"), ("busy", "#F0B020"), ("full", "#E84A3A"), ("down", "#8A8A8A")):
        dot = Img(6, 6, hexc("#2B2418"))
        dot.rect(1, 1, 4, 4, hexc(color))
        dot.rect(1, 1, 3, 1, lighten(hexc(color), 0.45))
        dot.rect(1, 1, 1, 3, lighten(hexc(color), 0.45))
        for corner in ((0, 0), (5, 0), (0, 5), (5, 5)):
            dot.px[corner[1]][corner[0]] = CLEAR
        dot.save("travel/ui/dot_" + name)


def write_defaults():
    """bundled-glyphs.yml: ascent min(8, height) makes every glyph hang from the text line its top is on, so
    CoreUi's line-by-line painting layers elements top to bottom instead of letting tall images cover earlier lines."""
    lines = ["# Generated by tools/dex_glyphs.py. glyphs.yml entries override these.", "glyphs:"]
    for base, _, files in sorted(os.walk(OUT)):
        for fn in sorted(files):
            path = os.path.join(base, fn)
            with open(path, "rb") as f:
                head = f.read(24)
            height = struct.unpack(">I", head[20:24])[0]
            gid = os.path.relpath(path, OUT).replace(os.sep, "/")[:-4]
            height = HEIGHTS.get(gid, height)
            lines.append(f"  {gid}:")
            if gid in HEIGHTS:
                lines.append(f"    height: {height}")
            lines.append(f"    ascent: {min(8, height)}")
            if gid in OFFSETS:
                lines.append(f"    offsets: [{', '.join(str(o) for o in OFFSETS[gid])}]")
    with open(os.path.join(ROOT, "src", "main", "resources", "bundled-glyphs.yml"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def item_dex_glyphs():
    """Item dex (ItemDexMenu): one wide page with three columns. The page is cut at y 214 (menu y 234), below every
    element that starts above it, because a lower tile is painted over whatever starts on an earlier text line."""
    W, H, CUT = 456, 272, 214
    face, rim, line = hexc("#E3D2A4"), hexc("#A8926A"), hexc("#CDB98A")
    page = bevel(W, H, hexc("#6B3A24"), OUTLINE, hexc("#9A5A36"), hexc("#3E1E10"))
    page.rect(7, 7, W - 14, H - 14, hexc("#EADBB5"))
    page.rect(7, H - 9, W - 14, 2, line)
    page.rect(14, 30, W - 28, 1, line)  # under the title row
    for x in (128, 278):  # between the columns
        page.rect(x, 35, 1, H - 48, line)
    for col in range(2):
        page.crop(col * 228, 0, 228, CUT).save(f"ui/single_0_{col}")
        page.crop(col * 228, CUT, 228, H - CUT).save(f"ui/single_1_{col}")
    for name, w, h in (("138", 138, 72), ("158", 158, 110)):
        frame = Img(w, h, face)
        for (x, y, ww, hh) in ((0, 0, w, 1), (0, h - 1, w, 1), (0, 0, 1, h), (w - 1, 0, 1, h)):
            frame.rect(x, y, ww, hh, rim)
        frame.save(f"ui/frame_{name}")
    row = Img(108, 18, hexc("#F4DF9C"))
    for (x, y, w, h) in ((0, 0, 108, 1), (0, 17, 108, 1), (0, 0, 1, 18), (107, 0, 1, 18)):
        row.rect(x, y, w, h, hexc("#B07A1E"))
    row.save("ui/row_108")
    bevel(158, 18, hexc("#3B2A1A"), OUTLINE, hexc("#2A1C10"), hexc("#5A4630")).save("ui/field_158")
    for w in (108, 158):
        bar_bg(w).save(f"ui/bar_{w}")
    for w in (108, 138):
        Img(w, 1, line).save(f"ui/rule_{w}")


def orange_tabs():
    """퀘스트 일지의 마을 탭(퀘스트 탭은 빨강): 켜진 탭 + 이음새, 꺼진 탭. 빨강·초록 탭과 같은 음영 규칙."""
    orange = hexc("#C8701E")
    otab = bevel(88, 22, orange, OUTLINE, lighten(orange, 0.35), darken(orange, 0.25), bottom=False)
    otab.rect(1, 20, 86, 2, orange)
    otab.save("menu/ui/tab_orange")
    Img(86, 2, orange).save("menu/ui/tab_orange_join")
    ooff = darken(orange, 0.28)
    bevel(88, 20, ooff, OUTLINE, lighten(ooff, 0.35), darken(ooff, 0.25)).save("menu/ui/tab_orange_off")


if __name__ == "__main__":
    import sys
    if sys.argv[1:] == ["orange-tabs"]:  # only the quest journal's 마을 tab art
        orange_tabs()
    elif sys.argv[1:] == ["quest-journal"]:  # only the quest journal art
        quest_journal_glyphs()
    elif sys.argv[1:] == ["item-dex"]:  # only the item dex page art
        item_dex_glyphs()
    else:
        main()
