"""'화면이 작아요' 경고 배너 글리프 (MenuRenderer.screenWarning, 셰이더 stretch_quads.glsl kind 3).

메뉴를 열 때 항상 함께 보내고, 클라이언트 텍스트 셰이더가 GUI 기준 화면이 메뉴보다 작을 때만 화면 왼쪽 위에 그린다.
네 모서리 픽셀은 셰이더 표식(RGBA 251,239,{1 왼위,2 오위,4 왼아래,8 오아래},1)이라 그림을 두지 않는다.
글리프는 256 px 이하여야 하고, 크기를 바꾸면 stretch_quads.glsl 의 CORE_SCREEN_WARNING_SIZE 도 같이 바꾼다.

usage (Kokonut_UI 에서): py -I tools/screen_warning.py
"""
import os

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources", "resource-pack", "assets", "coreui")
FONT = os.path.join(RES, "font", "galmuri11.ttf")      # 크기 10 에서 픽셀이 딱 맞는다
BOLD = os.path.join(ROOT, "src", "main", "resources", "resource-pack", "assets", "coreui", "font", "galmuri11_bold.ttf")  # 크기 12 에서 딱 맞는다
OUT = os.path.join(RES, "textures", "glyphs", "screen_warning.png")

W, H = 216, 44
SLANT = 10                       # 오른쪽 끝을 비스듬히 자른 폭
RED, RED_DARK = (214, 48, 62), (150, 24, 38)
WHITE, PINK = (255, 255, 255), (255, 214, 218)
LINES = ("화면이 작아 메뉴가 잘려 보여요.", "창을 키우거나 GUI 배율을 낮춰 주세요.")
PATH = "설정 > 비디오 설정 > GUI 배율"


def text(draw, xy, value, font, fill):
    draw.text(xy, value, font=font, fill=fill)


def main():
    image = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(image)
    d.fontmode = "1"
    font = ImageFont.truetype(FONT, 10)
    bold = ImageFont.truetype(BOLD, 12)

    # 배너: 그림자 1 px + 본체, 오른쪽 끝 사선
    d.polygon([(1, 1), (W - 2, 1), (W - 2 - SLANT, H - 2), (1, H - 2)], fill=RED_DARK)
    d.polygon([(1, 1), (W - 3, 1), (W - 3 - SLANT, H - 3), (1, H - 3)], fill=RED)

    # 경고 삼각형 (11 px)
    x0, y0 = 6, 5
    d.polygon([(x0 + 5, y0), (x0 + 10, y0 + 10), (x0, y0 + 10)], fill=WHITE)
    d.line([(x0 + 5, y0 + 3), (x0 + 5, y0 + 6)], fill=RED)
    d.point((x0 + 5, y0 + 8), fill=RED)

    text(d, (21, 3), LINES[0], bold, WHITE)
    text(d, (7, 17), LINES[1], font, PINK)

    # 메뉴 경로 상자
    width = int(d.textlength(PATH, font=font)) + 6
    d.rectangle([7, 29, 7 + width, 40], fill=WHITE)
    text(d, (10, 29), PATH, font, RED_DARK)

    # 셰이더 표식 (모서리 픽셀, 알파 1)
    px = image.load()
    for (x, y), bit in (((0, 0), 1), ((W - 1, 0), 2), ((0, H - 1), 4), ((W - 1, H - 1), 8)):
        px[x, y] = (251, 239, bit, 1)
    image.save(OUT)
    print(OUT, image.size)


if __name__ == "__main__":
    main()
