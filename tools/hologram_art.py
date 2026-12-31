"""메뉴를 연 사람 앞에 뜨는 홀로그램(menu/hologram/UiHologram)의 판 그림과 아이템 모델.

실행:  py -X utf8 tools/hologram_art.py [26.3 client.jar]   (Kokonut_UI 폴더에서)
결과:  src/main/resources/resource-pack/assets/coreui/{items,models/item,textures/item}/ui_hologram/<판>.*
       src/main/resources/hologram-slots.properties   판마다 짚을 칸 (자리=x,y,너비,높이)
       docs/hologram-panels.png                        판 전체 모아 보기
판은 64x44 px. 스프라이트는 64x64 로 저장한다(높이 44 면 아틀라스의 밉맵 단계가 낮아진다).
"""
import json
import os
import sys
import zipfile
from io import BytesIO
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
PACK = RES / "resource-pack/assets/coreui"
BAR = RES / "bundled-glyphs/menu"
JAR = zipfile.ZipFile(sys.argv[1] if len(sys.argv) > 1 else Path.home() / ".gradle/caches/fabric-loom/26.3/minecraft-client.jar")
W, H = 64, 44
DARK, LINE, WHITE = (14, 19, 28, 205), (143, 211, 255, 235), (255, 255, 255, 235)
CELL, EDGE, GREY = (255, 255, 255, 25), (143, 211, 255, 235), (190, 200, 212, 200)


def glyph(name):
    im = Image.open(BAR / f"{name}.png").convert("RGBA")
    return im if im.width <= 18 else im.resize((16, 16), 0)



def vanilla(path): return Image.open(BytesIO(JAR.read(f"assets/minecraft/textures/{path}.png"))).convert("RGBA").crop((0, 0, 16, 16))


class Panel:
    def __init__(self):
        self.im = Image.new("RGBA", (W, H), DARK); self.d = ImageDraw.Draw(self.im); self.slots = {}
        self.d.rectangle((0, 0, 1, H - 1), fill=LINE)

    def box(self, x, y, w, h, fill, outline=None):
        """바탕 위에 겹쳐 칠한다 (ImageDraw 는 투명도까지 덮어써서 판에 구멍이 난다)"""
        o = Image.new("RGBA", (w, h), fill)
        if outline: ImageDraw.Draw(o).rectangle((0, 0, w - 1, h - 1), outline=outline)
        self.im.alpha_composite(o, (x, y)); return self

    def bar(self, x, y, w, color=GREY, h=2): self.d.rectangle((x, y, x + w - 1, y + h - 1), fill=color); return self

    def icon(self, g, x, y, slot=None):
        self.im.alpha_composite(g, (x, y))
        if slot: self.slots[slot] = (x - 1, y - 1, g.width + 2, g.height + 2)
        return self

    def cell(self, x, y, n, slot=None):
        self.box(x, y, n, n, CELL, EDGE)
        if slot is not None: self.slots[str(slot)] = (x, y, n, n)
        return self

    def arrow(self, x, y):
        self.d.line((x, y, x + 6, y), fill=LINE); self.d.line((x + 4, y - 2, x + 6, y), fill=LINE); self.d.line((x + 4, y + 2, x + 6, y), fill=LINE)
        return self


def ego():
    im = Image.new("RGBA", (16, 16), (240, 240, 240, 255)); im.alpha_composite(glyph("icon/ego")); return im


def main_menu():
    p = Panel().bar(5, 3, 16, WHITE).bar(50, 3, 9, LINE)
    for i, n in enumerate(("move", "dex", "skill", "quest", "mail", "settings")):
        p.icon(glyph(f"bar/icon_{n}"), 5 + i % 3 * 19, 7 + i // 3 * 18, n)
    return p


def rows(icon):
    """왼쪽에 큰 아이콘, 오른쪽에 목록"""
    p = Panel().icon(icon, 5, 6).bar(5, 27, 16).bar(5, 32, 11, LINE).bar(28, 6, 18, WHITE)
    for i in range(3): p.box(28, 12 + i * 9, 32, 7, CELL); p.bar(30, 14 + i * 9, 18 - i * 4, GREY, 3).bar(54, 14 + i * 9, 4, LINE, 3)
    return p


def grid(icon):
    """왼쪽에 큰 아이콘, 오른쪽에 칸"""
    p = Panel().icon(icon, 5, 6).bar(5, 27, 16).bar(5, 32, 11, LINE).bar(28, 6, 18, WHITE)
    for i in range(12): p.cell(28 + i % 4 * 8, 12 + i // 4 * 9, 7)
    return p


def chest(n):
    p = Panel(); step = 7 if n <= 4 else 6; top = 6 if n > 4 else (H - n * 7) // 2 + 3
    size = 5; p.bar(5, top - 4, 20, LINE)
    for i in range(n * 9): p.cell(5 + i % 9 * 6, top + 1 + i // 9 * step, size, i)
    return p


def craft():
    p = Panel(); wood = vanilla("block/oak_planks").resize((8, 8), 0)
    for i in range(9): p.cell(5 + i % 3 * 11, 6 + i // 3 * 11, 10, i + 1)
    for i in (0, 1, 3, 4): p.icon(wood, 6 + i % 3 * 11, 7 + i // 3 * 11)
    return p.arrow(39, 21).cell(48, 15, 12, 0)


def machine(*cells, arrow=None, icon=None):
    p = Panel()
    for slot, x, y, n in cells: p.cell(x, y, n, slot)
    if arrow: p.arrow(*arrow)
    if icon: p.icon(vanilla(icon), 5, 3)
    return p.bar(26, 4, 20, LINE)


V = vanilla
PANELS = {
    "main": main_menu(),
    # 플러그인 메뉴
    "village": rows(glyph("icon/vil")), "quest": rows(glyph("bar/icon_quest")), "mail": rows(glyph("bar/icon_mail")),
    "settings": rows(glyph("bar/icon_settings")), "travel": rows(glyph("bar/icon_move")), "waystone": rows(V("item/ender_pearl")),
    "trade": rows(V("item/oak_chest_boat")), "livestock": rows(V("item/wheat")), "nickname": rows(V("item/name_tag")),
    "smithy": rows(Image.open(ROOT / "tools/smithy_hammer.png").convert("RGBA")), "skill": rows(glyph("bar/icon_skill")), "list": rows(V("item/book")),
    "dex": grid(glyph("bar/icon_dex")), "style": grid(glyph("bar/icon_style")), "equipment": grid(glyph("bar/icon_accessory")),
    "pet": grid(glyph("bar/icon_pet")), "shop": grid(V("item/emerald")), "shipping": grid(V("item/bundle")),
    "furniture": grid(V("item/painting")), "gem": grid(V("item/diamond")), "emote": grid(ego()),
    # 바닐라 창: 자리 이름 = 버킷 슬롯 번호
    "craft": craft(), **{f"chest_{n}": chest(n) for n in range(1, 7)},
    "furnace": machine((0, 10, 8, 11), (1, 10, 25, 11), (2, 44, 15, 14), arrow=(30, 22)),
    "anvil": machine((0, 6, 20, 12), (1, 24, 20, 12), (2, 48, 20, 12), arrow=(39, 26), icon=None),
    "smithing": machine((0, 5, 20, 10), (1, 16, 20, 10), (2, 27, 20, 10), (3, 48, 19, 12), arrow=(39, 25)),
    "stonecutter": machine((0, 5, 18, 11), (1, 49, 18, 11)),
    "grindstone": machine((0, 12, 9, 11), (1, 12, 24, 11), (2, 46, 16, 12), arrow=(31, 22)),
    "loom": machine((0, 5, 9, 10), (1, 16, 9, 10), (2, 10, 23, 10), (3, 49, 26, 11)),
    "cartography": machine((0, 5, 9, 11), (1, 5, 24, 11), (2, 49, 16, 11)),
    "brewing": machine((3, 27, 9, 10), (4, 6, 9, 10), (0, 14, 27, 10), (1, 27, 30, 10), (2, 40, 27, 10)),
    "enchanting": machine((0, 5, 26, 10), (1, 16, 26, 10)),
    "hopper": machine(*((i, 5 + i * 11, 17, 10) for i in range(5))),
    "dispenser": machine(*((i, 16 + i % 3 * 11, 9 + i // 3 * 11, 10) for i in range(9))),
    "crafter": machine(*((i, 5 + i % 3 * 11, 9 + i // 3 * 11, 10) for i in range(9)), (9, 48, 18, 12), arrow=(39, 24)),
}
p = PANELS["stonecutter"]
for i in range(9): p.cell(20 + i % 3 * 9, 9 + i // 3 * 10, 8)
p = PANELS["enchanting"]
for i in range(3): p.box(30, 9 + i * 11, 30, 9, CELL, EDGE); p.bar(33, 12 + i * 11, 14 + i * 4, GREY, 3)
p = PANELS["loom"]; p.box(29, 9, 17, 30, CELL, EDGE)
p = PANELS["cartography"]; p.box(22, 9, 23, 26, CELL, EDGE)

for sub in ("items", "models/item", "textures/item"):
    d = PACK / sub / "ui_hologram"; d.mkdir(parents=True, exist_ok=True)
    for f in d.iterdir(): f.unlink()


def write(name, image, uv, z):
    """남쪽 면 = 쓰는 사람이 보는 면, 북쪽 면 = 뒤에서 비쳐 보이는 면(좌우가 뒤집힘)"""
    image.save(PACK / f"textures/item/ui_hologram/{name}.png")
    # 텍스처는 글자로만 적는다. {"sprite", "force_translucent"} 형식은 Nexo 1.29.1 이 다시 쓰지 못해 팩 전체가 만들어지지 않는다.
    model = {"textures": {"0": f"coreui:item/ui_hologram/{name}"},
             "elements": [{"from": [0, 0, z[0]], "to": [16, 16, z[1]], "shade": False,
                           "faces": {"south": {"uv": uv, "texture": "#0"}, "north": {"uv": [uv[2], uv[1], uv[0], uv[3]], "texture": "#0"}}}]}
    (PACK / f"models/item/ui_hologram/{name}.json").write_text(json.dumps(model), encoding="utf8", newline="\n")
    (PACK / f"items/ui_hologram/{name}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"coreui:item/ui_hologram/{name}"}}), encoding="utf8", newline="\n")


lines = ["# tools/hologram_art.py 가 만든 파일. 판.자리=x,y,너비,높이 (판 64x44 px)"]
for name, p in PANELS.items():
    im = Image.new("RGBA", (64, 64)); im.paste(p.im, (0, 0)); write(name, im, [0, 0, 16, 11], (8, 8))
    lines.append(f"{name}=")
    lines += [f"{name}.{k}={','.join(map(str, v))}" for k, v in p.slots.items()]
c = Image.new("RGBA", (16, 16), (255, 255, 255, 120)); ImageDraw.Draw(c).rectangle((0, 0, 15, 15), outline=(255, 255, 255, 255)); write("cell", c, [0, 0, 16, 16], (0, 16))
(RES / "hologram-slots.properties").write_text("\n".join(lines) + "\n", encoding="utf8", newline="\n")

S = 4; n = 7; sheet = Image.new("RGB", (n * (W * S + 12) + 12, -(-len(PANELS) // n) * (H * S + 12) + 12), (92, 104, 84))
for i, p in enumerate(PANELS.values()):
    q = p.im.resize((W * S, H * S), 0); sheet.paste(q, (12 + i % n * (W * S + 12), 12 + i // n * (H * S + 12)), q)
sheet.save(ROOT / "docs/hologram-panels.png")
print(len(PANELS), "판")
