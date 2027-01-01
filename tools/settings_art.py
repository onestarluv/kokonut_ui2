"""설정 화면 아이콘 (SettingsMenu). 줄 바탕은 tools/skin_art.py settings().

결과 (src/main/resources/bundled-glyphs/menu/icon/):
  visual.png   "작업 블록 시각 효과" 줄 아이콘 16px: 바닐라 제작대 윗면 (클라이언트 JAR 에서 읽음)
  hpbar.png    "몹 체력바" 줄 아이콘 16px: 테두리 안 초록 체력 + 빨간 피해 잔상 (kokonut_hpbar 모양)
  hpbar_player.png  "플레이어 체력바" 줄: 사람 얼굴과 어깨 아래 같은 체력바
  skill_xp.png      "숙련도 HUD 표시" 줄: HUD 카드 (하늘색 선 · 글자 줄 · 막대)
  skill_sound.png   "숙련도 경험치 소리" 줄: 연두 경험치 구슬과 소리 물결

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


def pixels(rows, colours):
    im = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                im.putpixel((x, y), colours[c])
    return im


def hpbar_player_icon():
    """위 9줄: 얼굴과 어깨, 아래: 체력바를 한 줄 낮춰 붙인 것."""
    im = pixels([
        "................",
        "....HHHHHHHH....",
        "....HHHHHHHH....",
        "....HSSSSSSH....",
        "....SSSSSSSS....",
        "....SWBSSBWS....",
        "....SSSNNSSS....",
        "....SSMMMMSS....",
    ], {"H": (62, 42, 26, 255), "S": (214, 160, 124, 255), "W": (240, 240, 240, 255), "B": (72, 70, 158, 255),
        "N": (178, 122, 90, 255), "M": (134, 82, 62, 255)})
    im.alpha_composite(hpbar_icon().crop((0, 4, 16, 12)), (0, 8))
    return im


def skill_xp_icon():
    return pixels([
        "................", "................", "................",
        "AADDDDDDDDDDDDDD", "AADDDDDDDDDDDDDD", "AADWWWWDDDDXDDDD", "AADWWWWDDDXXXDDD", "AADDDDDDDDDXDDDD",
        "AADDDDDDDDDDDDDD", "AADXXXXXXXLLLLDD", "AADXXXXXXXLLLLDD", "AADDDDDDDDDDDDDD", "AADDDDDDDDDDDDDD",
    ], {"A": (143, 211, 255, 255), "D": (16, 24, 33, 255), "W": (255, 255, 255, 255), "X": (143, 211, 255, 255), "L": (74, 82, 92, 255)})


def skill_sound_icon():
    return pixels([
        "................", "................", "............W...", "..OOOO.......W..",
        ".OGGGGO...W..W..", "OGHHGGGO...W..W.", "OGHYYGGO...W..W.", "OGGYYYGO...W..W.",
        "OGGGYYGO...W..W.", "OGGGGGGO...W..W.", ".OGGGGO...W..W..", "..OOOO.......W..",
        "............W...",
    ], {"O": (52, 92, 20, 255), "G": (128, 208, 40, 255), "Y": (222, 250, 96, 255), "H": (250, 255, 210, 255), "W": (226, 236, 244, 255)})


def butterfly_icon():
    """"나비·비둘기" 줄: 날개를 편 주황 나비."""
    return pixels([
        "................", "................", "....K......K....", ".KK..K....K..KK.",
        "KOOK..K..K..KOOK", "KOYOK.KKKK.KOYOK", "KOYYOKKBBKKOYYOK", ".KOYYOKBBKOYYOK.",
        ".KKOOOKBBKOOOKK.", "..KKKKKBBKKKKK..", ".KOOOOKBBKOOOOK.", ".KOYYOKBBKOYYOK.",
        ".KOYOK.KK.KOYOK.", "..KKK......KKK..",
    ], {"K": (52, 34, 24, 255), "O": (232, 128, 40, 255), "Y": (255, 206, 92, 255), "B": (96, 66, 44, 255)})


def npc_icon():
    """"NPC 움직임" 줄: 모자 쓴 마을 사람의 상반신."""
    return pixels([
        "................", "....GGGGGGGG....", "....GGGGGGGG....", "..GGGGGGGGGGGG..",
        "....SSSSSSSS....", "....SWBSSBWS....", "....SSSNNSSS....", "....SSMMMMSS....",
        "....SSSSSSSS....", "..CCCCCCCCCCCC..", "..CCCDCCCCDCCC..", "..CCCDCCCCDCCC..",
        "..CCCDCCCCDCCC..", "..SSCDCCCCDCSS..",
    ], {"G": (96, 132, 62, 255), "S": (214, 160, 124, 255), "W": (240, 240, 240, 255), "B": (72, 70, 158, 255),
        "N": (178, 122, 90, 255), "M": (134, 82, 62, 255), "C": (172, 84, 62, 255), "D": (126, 56, 42, 255)})


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, img in (("hpbar", hpbar_icon()), ("hpbar_player", hpbar_player_icon()), ("skill_xp", skill_xp_icon()),
                      ("skill_sound", skill_sound_icon()), ("butterfly", butterfly_icon()), ("npc", npc_icon()), ("visual", visual_icon())):
        path = os.path.join(OUT, name + ".png")
        img.save(path)
        print(path)


if __name__ == "__main__":
    main()
