"""도감 물고기 카테고리 자료 생성기.

Kokonut_Fishing 의 어종 목록(fish.tsv)과 물고기 텍스처를 읽어 두 파일을 만든다.
  - src/main/resources/bundled-dex-fish.yml : 도감 글리프 dex/item/fish_<id>(16px) · dex/portrait/fish_<id>(64px).
    그림은 복사하지 않고 폰트가 텍스처를 바로 가리킨다(커스텀 어종 = Nexo 팩의 kokonut_fishing 텍스처,
    바닐라 4종 = 클라이언트 텍스처). 애니메이션 텍스처(세로로 쌓인 프레임)는 rows 로 첫 프레임만 그린다.
  - src/main/resources/dex/fish.tsv : 도감이 읽는 어종 목록(fish.tsv 의 id·등급·이름·서식지·바닐라 + 6번째 열 = 이름 색,
    Kokonut_Fishing nexo-pack/items/fish.yml 의 fish_<id> itemname 앞 <#RRGGBB>. 도감의 등급 글자가 이 색을 쓴다).
  - 이름 그림 dex/name/fish_<id> (+ 미발견용 dex/name/unknown "???"): 상세 화면의 큰 굵은 이름. 게임 글씨(8px)보다
    크게 보이도록 갈무리11 볼드 12px(픽셀이 딱 맞는 크기)로 흰색 글자를 그려 넣고, 화면에서 잉크색으로 곱한다.
    PNG 는 src/main/resources/resource-pack/assets/coreui/textures/dex/name/ (팩에 그대로 들어감).
  - 그림 칸 dex/portrait_frame: 상세 화면 64px 그림을 두르는 76x76 칸(목록 칸과 같은 모양, 여백 6px).
  - 구분선 dex/rule: 상세 화면 200x2 선(칸 테두리의 어두운 선 + 밝은 선).

실행 (Kokonut_UI 에서):  py tools/dex_fish.py [클라이언트 JAR]
                         기본 JAR = %APPDATA%/.minecraft/versions/26.3/26.3.jar
어종 엑셀·fish.tsv·물고기 텍스처를 바꾸면 다시 돌리고 플러그인을 다시 빌드한다.
"""
import io
import re
import os
import sys
import zipfile

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FISHING = os.path.join(os.path.dirname(ROOT), "Kokonut_Fishing")
TSV = os.path.join(FISHING, "src", "main", "resources", "fish.tsv")
NEXO_FISH = os.path.join(FISHING, "nexo-pack", "items", "fish.yml")
TEXTURES = os.path.join(FISHING, "nexo-pack", "pack", "assets", "kokonut_fishing", "textures", "item", "fish")
OUT_YML = os.path.join(ROOT, "src", "main", "resources", "bundled-dex-fish.yml")
OUT_TSV = os.path.join(ROOT, "src", "main", "resources", "dex", "fish.tsv")
SIZES = (("item", 16), ("portrait", 64))
NL, TAB = chr(10), chr(9)
NAMES = os.path.join(ROOT, "src", "main", "resources", "resource-pack", "assets", "coreui", "textures", "dex", "name")
BOLD = os.path.join(ROOT, "src", "main", "resources", "resource-pack", "assets", "coreui", "font", "galmuri11_bold.ttf")
NAME_SIZE = 12
FRAME = os.path.join(ROOT, "src", "main", "resources", "resource-pack", "assets", "coreui", "textures", "dex",
                     "portrait_frame.png")
RULE = os.path.join(os.path.dirname(FRAME), "rule.png")


def portrait_frame():
    """76x76 picture slot drawn like the dex grid slots (tools/dex_glyphs.py slot): paper fill, dark top/left edge and
    light bottom/right edge, so the 64 px picture sits 6 px inside it."""
    size = 76
    fill, dark, light = (216, 199, 156), (168, 148, 106), (246, 235, 207)
    img = Image.new("RGBA", (size, size), fill + (255,))
    px = img.load()
    for i in range(size):
        px[i, 0] = px[0, i] = dark + (255,)
        if i > 0:
            px[i, size - 1] = px[size - 1, i] = light + (255,)
    return img


def rule():
    """200x8 divider for the detail page: the slot's dark edge over its light edge, like a line pressed into paper.

    Only the top two rows are drawn; the six clear rows below keep the glyph's ascent (8) within its height, which
    the pack generator and Minecraft's bitmap font both require, so the line still sits 8 px above the baseline."""
    img = Image.new("RGBA", (200, 8), (0, 0, 0, 0))
    for x in range(200):
        img.putpixel((x, 0), (168, 148, 106, 255))
        img.putpixel((x, 1), (246, 235, 207, 255))
    return img


def name_images(names):
    """{glyph key: white name image}, all cropped to the same rows so every name sits on one baseline."""
    font = ImageFont.truetype(BOLD, NAME_SIZE)
    drawn = {}
    for key, text in names.items():
        img = Image.new("RGBA", (256, 24), (0, 0, 0, 0))
        draw = ImageDraw.Draw(img)
        draw.fontmode = "1"
        draw.text((0, 0), text, font=font, fill=(255, 255, 255, 255))
        drawn[key] = img
    boxes = [img.getbbox() for img in drawn.values()]
    top, bottom = min(b[1] for b in boxes), max(b[3] for b in boxes)
    return {key: img.crop((0, top, img.getbbox()[2], bottom)) for key, img in drawn.items()}


def species():
    rows = []
    with open(TSV, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line.strip() or line.startswith("#"):
                continue
            rows.append(line.split("\t"))
    return rows


def name_colours():
    """{fish id: "RRGGBB"} from the Nexo items' itemname colour tag."""
    colours, item = {}, None
    with open(NEXO_FISH, encoding="utf-8") as f:
        for line in f:
            head = re.match(r"^fish_([a-z0-9_]+):\s*$", line)
            if head:
                item = head.group(1)
                continue
            colour = re.match(r'^\s+itemname:\s*"<#([0-9A-Fa-f]{6})>', line)
            if colour and item:
                colours[item] = colour.group(1).upper()
    return colours


def first_frame(image):
    """Square first frame of a vertical animation strip, and how many frames it has."""
    width, height = image.size
    if height % width:
        raise ValueError(f"texture is not a strip of square frames: {image.size}")
    return image.crop((0, 0, width, width)), height // width


def advance(frame, height):
    """Same rule as tools/VanillaGlyphs.java: right-most opaque column, scaled, plus 1."""
    frame = frame.convert("RGBA")
    alpha = frame.getchannel("A")
    right = 0
    for x in range(frame.width - 1, -1, -1):
        if any(alpha.getpixel((x, y)) for y in range(frame.height)):
            right = x + 1
            break
    return int(right * height / frame.height + 0.5) + 1


def main():
    jar_path = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
        os.environ.get("APPDATA", ""), ".minecraft", "versions", "26.3", "26.3.jar")
    rows = species()
    lines = ["# Generated by tools/dex_fish.py from Kokonut_Fishing (fish.tsv, nexo-pack textures): dex fish icons.",
             "# The fonts point at the Nexo pack's kokonut_fishing textures (vanilla fish: the client's own).",
             "# rows > 1: animated strip, only the first frame is drawn.",
             "vanilla:"]
    with zipfile.ZipFile(jar_path) as jar:
        for row in rows:
            fish_id, vanilla = row[0], (row[4] if len(row) > 4 else "").strip()
            if vanilla:
                texture = f"minecraft:item/{vanilla.lower()}.png"
                path = f"assets/minecraft/textures/item/{vanilla.lower()}.png"
                if path + ".mcmeta" in jar.namelist():
                    raise ValueError(f"animated vanilla texture: {path}")
                image = Image.open(io.BytesIO(jar.read(path)))
            else:
                texture = f"kokonut_fishing:item/fish/{fish_id}.png"
                image = Image.open(os.path.join(TEXTURES, fish_id + ".png"))
            frame, frames = first_frame(image)
            for kind, height in SIZES:
                lines += [f"  dex/{kind}/fish_{fish_id}:",
                          f"    texture: {texture}",
                          f"    width: {height}",
                          f"    height: {height}",
                          "    ascent: 8",
                          f"    advance: {advance(frame, height)}"]
                if frames > 1:
                    lines.append(f"    rows: {frames}")
    os.makedirs(NAMES, exist_ok=True)
    for old in os.listdir(NAMES):
        if old.endswith(".png"):
            os.remove(os.path.join(NAMES, old))
    names = {"fish_" + row[0]: row[2] for row in rows}
    names["unknown"] = "???"
    for key, img in name_images(names).items():
        img.save(os.path.join(NAMES, key + ".png"))
        lines += [f"  dex/name/{key}:",
                  f"    texture: coreui:dex/name/{key}.png",
                  f"    width: {img.width}",
                  f"    height: {img.height}",
                  "    ascent: 8",
                  f"    advance: {img.width + 1}"]
    frame = portrait_frame()
    frame.save(FRAME)
    lines += ["  dex/portrait_frame:",
              "    texture: coreui:dex/portrait_frame.png",
              f"    width: {frame.width}",
              f"    height: {frame.height}",
              "    ascent: 8",
              f"    advance: {frame.width + 1}"]
    line = rule()
    line.save(RULE)
    lines += ["  dex/rule:",
              "    texture: coreui:dex/rule.png",
              f"    width: {line.width}",
              f"    height: {line.height}",
              "    ascent: 8",
              f"    advance: {line.width + 1}"]
    with open(OUT_YML, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    os.makedirs(os.path.dirname(OUT_TSV), exist_ok=True)
    colours = name_colours()
    missing = [row[0] for row in rows if row[0] not in colours]
    if missing:
        raise ValueError(f"no itemname colour in {NEXO_FISH}: {missing}")
    with open(OUT_TSV, "w", encoding="utf-8", newline=NL) as dst:
        dst.write("# Written by tools/dex_fish.py from Kokonut_Fishing fish.tsv (+ name colour from nexo-pack/items/fish.yml)." + NL)
        dst.write(TAB.join(["# id", "grade", "name", "habitats", "vanilla", "colour"]) + NL)
        for row in rows:
            cells = (row + [""] * 5)[:5]
            dst.write(TAB.join(cells + [colours[row[0]]]) + NL)
    print(f"{len(rows)} fish -> {os.path.relpath(OUT_YML, ROOT)}, {os.path.relpath(OUT_TSV, ROOT)}")


if __name__ == "__main__":
    main()
