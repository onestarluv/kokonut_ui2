"""웨이스톤 이동 화면(menu/waystone/WaystoneMenu) 글리프: 배경 패널과 목록 한 줄(보통·선택).

서버 이동 화면(travel)과 같은 바닐라 컨테이너 모양에서 왼쪽 분류 칸을 빼고 목록을 넓혔다.
목록 넘기기는 스크롤 대신 오른쪽 위·아래 버튼(arrow_*). 이동 버튼·현재 위치 표시는 furniture/ui·travel/ui 것을 같이 쓴다.
좌표는 WaystoneMenu 와 같아야 한다 (GUI px).

실행:  py -I tools/waystone_art.py   (Kokonut_UI 폴더에서)
결과:  src/main/resources/bundled-glyphs/waystone/ui/{panel_252_136_arrows,row_218,row_218_on,settings_252_90,
       arrow_up,arrow_up_off,arrow_down,arrow_down_off}.png
       + bundled-glyphs.yml 의 해당 줄 (있으면 고침)
주의:  tools/dex_glyphs.py 는 bundled-glyphs/ 를 지우고 bundled-glyphs.yml 을 새로 쓰므로, 그 뒤에는 이 도구를 다시 돌린다.
"""
import os
import re

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GLYPHS = os.path.join(ROOT, "src", "main", "resources", "bundled-glyphs")
DEFAULTS = os.path.join(ROOT, "src", "main", "resources", "bundled-glyphs.yml")

W, H = 252, 136
LIST_X, LIST_Y, ROW_W, ROWS = 8, 18, 218, 4   # 목록 자리 (안쪽 줄은 x 9, 18px x 4줄)
ARROW_W, ARROW_H = 14, 36                     # 목록 오른쪽 위·아래 버튼 (x 230, y 18 / 56)
SETTINGS_H = 90                               # 설정 화면 패널 높이

K, WH, C, S = (0, 0, 0, 255), (255, 255, 255, 255), (198, 198, 198, 255), (85, 85, 85, 255)


def hexc(value):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def rect(img, x, y, w, h, color):
    for yy in range(y, y + h):
        for xx in range(x, x + w):
            img.putpixel((xx, yy), color)


def inset(img, x, y, w, h, fill="#8B8B8B", dark="#373737", light="#FFFFFF"):
    """바닐라 슬롯: 위·왼쪽 어두운 선, 아래·오른쪽 밝은 선, 두 색이 만나는 모서리는 바탕색."""
    rect(img, x, y, w, h, hexc(fill))
    rect(img, x, y, w - 1, 1, hexc(dark))
    rect(img, x, y, 1, h - 1, hexc(dark))
    rect(img, x + 1, y + h - 1, w - 1, 1, hexc(light))
    rect(img, x + w - 1, y + 1, 1, h - 1, hexc(light))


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
    """목록 자리만 그린다. 오른쪽 위·아래 버튼(arrow_*)은 화면에서 따로 그린다."""
    img = vanilla_panel(W, H)
    height = ROWS * 18 + 2
    inset(img, LIST_X, LIST_Y, ROW_W + 2, height, fill="#51493A", light="#6B614C")  # 웨이스톤 줄 4개 자리
    return img


def settings_panel():
    """설정 화면 위쪽 패널 (입력칸·버튼은 그 아래 바닐라 위젯)."""
    return vanilla_panel(W, SETTINGS_H)


ARROW = ((3, 1), (2, 3), (1, 5), (0, 7))  # (왼쪽 여백, 폭) 위에서 아래로: 위쪽 화살표


def arrow_button(up, on):
    """위·아래 버튼 (14x36): 바닐라 버튼 색, 가운데 흰 삼각형 (끌 때는 어둡게)."""
    w, h = ARROW_W, ARROW_H
    img = Image.new("RGBA", (w, h), K)
    if on:
        rect(img, 1, 1, w - 2, h - 2, hexc("#B1B1B1"))
        rect(img, 1, 1, w - 2, 1, hexc("#D5D5D5"))
        rect(img, 1, 1, 1, h - 3, hexc("#D5D5D5"))
        rect(img, 1, h - 3, w - 2, 2, hexc("#9C9C9C"))
        face, shade = hexc("#FFFFFF"), hexc("#3F3F3F")
    else:
        rect(img, 1, 1, w - 2, h - 2, hexc("#727272"))
        face, shade = hexc("#A0A0A0"), None
    rows = ARROW if up else tuple(reversed(ARROW))
    top = (h - len(rows)) // 2 - 1
    for i, (pad, width) in enumerate(rows):
        x = 3 + pad
        if shade:
            rect(img, x + 1, top + i + 1, width, 1, shade)
    for i, (pad, width) in enumerate(rows):
        rect(img, 3 + pad, top + i, width, 1, face)
    return img


def row(on):
    """석재 절단기 조합법 버튼과 같은 색: 보통(밝은 황갈색), 선택(어두운 갈색). travel/ui/row 와 같은 모양."""
    img = Image.new("RGBA", (ROW_W, 18))
    if on:
        inset(img, 0, 0, ROW_W, 18, fill="#51493A", dark="#211D17", light="#6B614C")
    else:
        inset(img, 0, 0, ROW_W, 18, fill="#A09172", dark="#E0CA9F", light="#544C3B")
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
    out = os.path.join(GLYPHS, "waystone", "ui")
    os.makedirs(out, exist_ok=True)
    # 크기가 바뀌면 이름도 바꾼다 (서버 Glyphs 폴더의 예전 파일은 덮어쓰지 않으므로)
    images = {f"panel_{W}_{H}_arrows": panel(), f"row_{ROW_W}": row(False), f"row_{ROW_W}_on": row(True),
              f"settings_{W}_{SETTINGS_H}": settings_panel()}
    for up in (True, False):
        for on in (True, False):
            images[f"arrow_{'up' if up else 'down'}{'' if on else '_off'}"] = arrow_button(up, on)
    for name, img in images.items():
        img.save(os.path.join(out, name + ".png"))
        register(f"waystone/ui/{name}", min(8, img.height))
        print(os.path.join(out, name + ".png"))


if __name__ == "__main__":
    main()
