"""판매 상자 화면(menu/shipping/ShippingMenu) 배경 패널.

바닐라 상자 화면처럼 회색 패널에 칸을 미리 그린다: 제목 아래 판매할 수 있는 아이템 목록 4줄 x 9칸, 그 아래 9px 띄워
"마지막에 넣은 것" 칸 하나.
색과 테두리 규칙은 tools/dex_glyphs.py 의 vanilla_panel·inset 과 같다 (가구 제작대·서버 이동 화면과 같은 모양).
좌표는 ShippingMenu 의 상수와 같아야 한다. 아이템 아이콘은 y % 9 == 2 에만 그릴 수 있어서 칸 윗변이 y % 9 == 1 이다
(18px 줄이라 모든 줄이 같은 자리에 맞는다).

실행:  py tools/shipping_art.py
결과:  src/main/resources/bundled-glyphs/shipping/ui/panel_176_125.png  + bundled-glyphs.yml 의 해당 줄 (있으면 고침)
주의:  tools/dex_glyphs.py 는 bundled-glyphs/ 를 지우고 bundled-glyphs.yml 을 새로 쓰므로, 그 뒤에는 이 도구를 다시 돌린다.
"""
import os
import re

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GLYPHS = os.path.join(ROOT, "src", "main", "resources", "bundled-glyphs")
DEFAULTS = os.path.join(ROOT, "src", "main", "resources", "bundled-glyphs.yml")

W, H = 176, 125
GRID_X, GRID_Y, ROWS = 8, 19, 4        # 판매할 수 있는 아이템 4줄 x 9칸
LAST_X, LAST_Y = 8, 100                # 마지막에 넣은 것 (목록 끝 91 에서 9px 아래)
SLOT = 18

K, WH, C, S = (0, 0, 0, 255), (255, 255, 255, 255), (198, 198, 198, 255), (85, 85, 85, 255)


def rect(img, x, y, w, h, color):
    for yy in range(y, y + h):
        for xx in range(x, x + w):
            img.putpixel((xx, yy), color)


def inset(img, x, y, w, h, fill=(139, 139, 139, 255), dark=(55, 55, 55, 255), light=WH):
    """바닐라 슬롯: 위·왼쪽 어두운 선, 아래·오른쪽 밝은 선, 두 색이 만나는 모서리는 바탕색."""
    rect(img, x, y, w, h, fill)
    rect(img, x, y, w - 1, 1, dark)
    rect(img, x, y, 1, h - 1, dark)
    rect(img, x + 1, y + h - 1, w - 1, 1, light)
    rect(img, x + w - 1, y + 1, 1, h - 1, light)


def vanilla_panel(w, h):
    img = Image.new("RGBA", (w, h), C)
    rect(img, 0, 0, w, 1, K)
    rect(img, 0, h - 1, w, 1, K)
    rect(img, 0, 0, 1, h, K)
    rect(img, w - 1, 0, 1, h, K)
    rect(img, 1, 1, w - 2, 2, WH)
    rect(img, 1, 1, 2, h - 2, WH)
    rect(img, w - 3, 1, 2, h - 2, S)
    rect(img, 1, h - 3, w - 2, 2, S)
    colors = {"K": K, "W": WH, "C": C, "S": S, ".": (0, 0, 0, 0)}
    corners = {(0, 0): ("..KK", ".KWW", "KWWW", "KWWW"), (w - 4, 0): ("K...", "WK..", "WCK.", "CSSK"),
               (0, h - 4): ("KWWC", ".KCS", "..KS", "...K"), (w - 4, h - 4): ("SSSK", "SSSK", "SSK.", "KK..")}
    for (cx, cy), rows in corners.items():
        for dy, row in enumerate(rows):
            for dx, ch in enumerate(row):
                img.putpixel((cx + dx, cy + dy), colors[ch])
    return img


def panel():
    img = vanilla_panel(W, H)
    inset(img, LAST_X, LAST_Y, SLOT, SLOT)
    for row in range(ROWS):
        for col in range(9):
            inset(img, GRID_X + col * SLOT, GRID_Y + row * SLOT, SLOT, SLOT)
    return img


def register(gid, ascent):
    """bundled-glyphs.yml 에 glyph 줄을 넣거나 고친다 (dex_glyphs.py 의 ascent min(8, 높이) 규칙)."""
    with open(DEFAULTS, encoding="utf-8") as f:
        text = f.read()
    entry = f"  {gid}:\n    ascent: {ascent}\n"
    pattern = re.compile(rf"^  {re.escape(gid)}:\n(    .*\n)*", re.M)
    text = pattern.sub(entry, text) if pattern.search(text) else text.rstrip("\n") + "\n" + entry
    with open(DEFAULTS, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


def main():
    out = os.path.join(GLYPHS, "shipping", "ui")
    os.makedirs(out, exist_ok=True)
    # 크기가 바뀌면 이름도 바꾼다 (서버 Glyphs 폴더의 예전 파일은 덮어쓰지 않으므로)
    path = os.path.join(out, f"panel_{W}_{H}.png")
    panel().save(path)
    register(f"shipping/ui/panel_{W}_{H}", min(8, H))
    print(path)


if __name__ == "__main__":
    main()
