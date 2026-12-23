"""설정 화면 아이콘 (SettingsMenu). 줄 바탕은 tools/skin_art.py settings().

결과 (src/main/resources/bundled-glyphs/menu/icon/):
  visual.png   "작업 블록 시각 효과" 줄 아이콘 16px: 바닐라 제작대 윗면 (클라이언트 JAR 에서 읽음)
  hpbar.png    "몬스터 체력바" 줄 아이콘 16px: 테두리 안 초록 체력 + 빨간 피해 잔상 (kokonut_hpbar 모양)

실행: Kokonut_UI 에서 `py tools/settings_art.py` (클라이언트 JAR: %APPDATA%/.minecraft/versions/26.3/26.3.jar)
"""
import os

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "bundled-glyphs", "menu", "icon")


def visual_icon():
    import io
    import zipfile
    jar = os.path.join(os.environ["APPDATA"], ".minecraft", "versions", "26.3", "26.3.jar")
    with zipfile.ZipFile(jar) as z:
        data = z.read("assets/minecraft/textures/block/crafting_table_top.png")
    return Image.open(io.BytesIO(data)).convert("RGBA").crop((0, 0, 16, 16))


def hpbar_icon():
    """16x16: 가운데 16x8 체력바. 어두운 테두리, 초록 체력 7칸, 빨간 잔상 3칸, 나머지 빈 칸."""
    frame, light, empty = (52, 40, 30, 255), (226, 226, 226, 255), (74, 78, 88, 255)
    green, green_hi, red = (98, 196, 86, 255), (150, 226, 132, 255), (176, 66, 66, 255)
    im = Image.new("RGBA", (16, 16))
    x0, y0, x1, y1 = 0, 4, 15, 11
    for x in range(x0 + 1, x1):
        im.putpixel((x, y0), frame)
        im.putpixel((x, y1), frame)
    for y in range(y0 + 1, y1):
        im.putpixel((x0, y), frame)
        im.putpixel((x1, y), frame)
    for y in range(y0 + 1, y1):
        for x in range(x0 + 1, x1):
            im.putpixel((x, y), light)
    for y in range(y0 + 2, y1 - 1):
        for x in range(x0 + 2, x1 - 1):
            i = x - (x0 + 2)
            c = green if i < 7 else red if i < 10 else empty
            if y == y0 + 2 and i < 7:
                c = green_hi
            im.putpixel((x, y), c)
    return im


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, img in (("visual", visual_icon()), ("hpbar", hpbar_icon())):
        path = os.path.join(OUT, name + ".png")
        img.save(path)
        print(path)


if __name__ == "__main__":
    main()
