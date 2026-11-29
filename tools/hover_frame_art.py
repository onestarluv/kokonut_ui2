"""마우스 올림 테두리 조각 (MenuRenderer 공통 hover 강조, menu/render/HoverFrame.java).

조각 = 한 줄짜리 막대. 셰이더(stretch_quads.glsl kind 4)가 툴팁에서 캔버스 자리로 옮긴다.
- 그림 크기 (L+2) x 3 (가로) / 3 x (L+2) (세로). 가장자리 1px 는 비우고 네 모서리 = 표식 (250, 너비-1, 높이-1, 알파 1).
  보이는 막대는 (1,1) 부터 L px. 그래서 HoverFrame 은 보이는 시작점 - 1 을 좌표로 보낸다.
- 길이 L = 1, 2, 4, ... 128, 254 (그림 한 장 256px 제한). 긴 변은 조각을 겹쳐 덮는다.
- 색: w = 흰색 바깥선, d = 어두운 안쪽선 (밝은 배경에서도 보이게).
- 다이얼로그 패킷을 줄이려고 글리프 관리자(글리프마다 폰트 하나) 대신 폰트 coreui:hover_frame 하나에 모은다.
  글자 = U+E000 + 색(w 0, d 1) * 18 + 세로 * 9 + 길이 번호. HoverFrame.LENGTHS 와 맞출 것.
출력: src/main/resources/resource-pack/assets/coreui/{textures/hover_frame/*.png, font/hover_frame.json}
실행: py tools/hover_frame_art.py
"""
import json
import os

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PACK = os.path.join(ROOT, "src", "main", "resources", "resource-pack", "assets", "coreui")
COLORS = [("w", (255, 255, 255, 255)), ("d", (24, 24, 24, 255))]
LENGTHS = [1, 2, 4, 8, 16, 32, 64, 128, 254]


def bar(length, vertical, color):
    w, h = (3, length + 2) if vertical else (length + 2, 3)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for i in range(1, length + 1):
        px[(1, i) if vertical else (i, 1)] = color
    for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        px[x, y] = (250, w - 1, h - 1, 1)
    return img


def main():
    tex = os.path.join(PACK, "textures", "hover_frame")
    os.makedirs(tex, exist_ok=True)
    providers = []
    for ci, (c, color) in enumerate(COLORS):
        for vi, vertical in enumerate((False, True)):
            for li, length in enumerate(LENGTHS):
                name = f"{c}{'v' if vertical else 'h'}{length}"
                img = bar(length, vertical, color)
                img.save(os.path.join(tex, name + ".png"))
                char = chr(0xE000 + ci * 18 + vi * 9 + li)
                providers.append({"type": "bitmap", "file": f"coreui:hover_frame/{name}.png",
                                  "height": img.height, "ascent": img.height, "chars": [char]})
    # 조각 뒤에 붙이는 되돌아가기 공백: U+E100 + 조각 번호, 너비 = -(그림 너비 + 1). 툴팁 폭을 늘리지 않는다.
    advances = {}
    for ci in range(len(COLORS)):
        for vi in range(2):
            for li, length in enumerate(LENGTHS):
                advances[chr(0xE100 + ci * 18 + vi * 9 + li)] = -((3 if vi else length + 2) + 1)
    providers.append({"type": "space", "advances": advances})
    font = os.path.join(PACK, "font")
    os.makedirs(font, exist_ok=True)
    with open(os.path.join(font, "hover_frame.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump({"providers": providers}, f, indent=2)
        f.write("\n")
    print(f"{len(providers)} pieces")


main()
