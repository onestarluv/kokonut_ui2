"""설정 화면 그림 (SettingsMenu).

결과 (src/main/resources/bundled-glyphs/menu/ui/):
  switch_on.png / switch_off.png   켜기/끄기 스위치 32x18. CoreUi 토글 요소의 부품
                                   (resource-pack/.../glyphs/toggle_on|off, toggle_knob, toggle_*_indicator)을
                                   MenuRenderer.toggle 과 같은 자리에 합쳐 한 장으로 만든다.
  setting_row_0.png / _1.png       설정 한 줄 배경 (왼쪽/오른쪽 절반, 각 214x30, 패널 구분선 x 14~441 과 같은 폭; 256 px 넘는 글리프는 안 그려진다)
  setting_cell.png                 시각 효과 쪽 항목 칸 212x24 (두 칸이 x 14~441 을 채운다)
  paper_3.png                      종이색 3x1: 두 칸 사이 틈으로 보이는 패널 구분선(y 142)을 덮는다
  ../icon/visual.png               "작업 블록 시각 효과" 줄 아이콘 16px: 바닐라 제작대 윗면 (클라이언트 JAR 에서 읽음)

실행: Kokonut_UI 에서 `py tools/settings_art.py` (클라이언트 JAR: %APPDATA%/.minecraft/versions/26.3/26.3.jar)
"""
import os

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PARTS = os.path.join(ROOT, "src", "main", "resources", "resource-pack", "assets", "coreui", "textures", "glyphs")
OUT = os.path.join(ROOT, "src", "main", "resources", "bundled-glyphs", "menu", "ui")

TRACK_W, TRACK_H = 32, 16      # Metrics.TOGGLE_WIDTH, 트랙 높이
KNOB_TRAVEL = 32 - 2 - 12      # Metrics.TOGGLE_TRAVEL
FILL, LINE = (224, 207, 164, 255), (205, 185, 138, 255)   # 메인 메뉴 프로필 칸 · 구분선 색


def part(name):
    return Image.open(os.path.join(PARTS, name + ".png")).convert("RGBA")


def nine_slice(src, w, h, border):
    """src 의 가장자리 border 픽셀은 그대로, 가운데는 늘려서 w x h 로."""
    sw, sh = src.size
    out = Image.new("RGBA", (w, h))
    xs = [(0, border, 0, border), (border, sw - border, border, w - border), (sw - border, sw, w - border, w)]
    ys = [(0, border, 0, border), (border, sh - border, border, h - border), (sh - border, sh, h - border, h)]
    for sx0, sx1, dx0, dx1 in xs:
        for sy0, sy1, dy0, dy1 in ys:
            piece = src.crop((sx0, sy0, sx1, sy1)).resize((dx1 - dx0, dy1 - dy0), Image.NEAREST)
            out.paste(piece, (dx0, dy0))
    return out


def switch(on):
    # MenuRenderer.toggle: 트랙 (trackX, trackY) 32x16, 표시 (trackX + 5|23, trackY + 4),
    # 손잡이 그림 (trackX + 1 + travel - 1, trackY - 2). 손잡이 그림은 22x22 에 2 px 여백.
    canvas = Image.new("RGBA", (TRACK_W + 24, TRACK_H + 8))
    ox, oy = 0, 2
    track = part("toggle_on" if on else "toggle_off").crop((1, 1, 17, 17))  # 18x18 의 바깥 1 px 은 여백
    canvas.alpha_composite(nine_slice(track, TRACK_W, TRACK_H, 3), (ox, oy))
    indicator = part("toggle_on_indicator" if on else "toggle_off_indicator")
    canvas.alpha_composite(indicator, (ox + (5 if on else 23), oy + 4))
    knob = part("toggle_knob")
    canvas.alpha_composite(knob, (ox + (KNOB_TRAVEL if on else 0), oy - 2))
    out = canvas.crop((0, 0, TRACK_W, oy + 18))
    # 토글 부품의 셰이더 표식 픽셀(알파 1, 예: 손잡이 모서리 252,239,1)을 지운다. 그림 모서리에 남으면
    # 셰이더가 이 글리프를 움직이는 손잡이(stretch_quads.glsl kind 2)로 보고 늘려 그린다.
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            if px[x, y][3] <= 1:
                px[x, y] = (0, 0, 0, 0)
    return out


def row_half(left):
    w, h = 214, 30
    im = Image.new("RGBA", (w, h), FILL)
    for x in range(w):
        im.putpixel((x, 0), LINE)
        im.putpixel((x, h - 1), LINE)
    for y in range(h):
        im.putpixel((0 if left else w - 1, y), LINE)
    return im


def cell():
    w, h = 212, 24
    im = Image.new("RGBA", (w, h), FILL)
    for x in range(w):
        im.putpixel((x, 0), LINE)
        im.putpixel((x, h - 1), LINE)
    for y in range(h):
        im.putpixel((0, y), LINE)
        im.putpixel((w - 1, y), LINE)
    return im


def visual_icon():
    import io
    import zipfile
    jar = os.path.join(os.environ["APPDATA"], ".minecraft", "versions", "26.3", "26.3.jar")
    with zipfile.ZipFile(jar) as z:
        data = z.read("assets/minecraft/textures/block/crafting_table_top.png")
    return Image.open(io.BytesIO(data)).convert("RGBA").crop((0, 0, 16, 16))


def main():
    os.makedirs(OUT, exist_ok=True)
    for on in (True, False):
        path = os.path.join(OUT, "switch_on.png" if on else "switch_off.png")
        switch(on).save(path)
        print(path)
    for i, left in enumerate((True, False)):
        path = os.path.join(OUT, f"setting_row_{i}.png")
        row_half(left).save(path)
        print(path)
    path = os.path.join(OUT, "paper_3.png")
    Image.new("RGBA", (3, 1), (234, 219, 181, 255)).save(path)
    print(path)
    path = os.path.join(OUT, "setting_cell.png")
    cell().save(path)
    print(path)
    path = os.path.join(os.path.dirname(OUT), "icon", "visual.png")
    visual_icon().save(path)
    print(path)


if __name__ == "__main__":
    main()
