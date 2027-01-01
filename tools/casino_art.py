"""카지노 화면 그림: 카드 원본 폴더의 도트를 그대로 잘라 2배(24x32)·3배(36x48)로 키우고, 자리·테이블 바탕을 만든다.
테이블 천과 나무 테는 바닐라 양털·판자 그림, 칩은 금액대마다 색이 다른 더미(1~5개).
카드 그림은 저장소에 넣지 않는다 (README "저장소에 없는 그림", .gitignore).
usage: py -I -X utf8 tools/casino_art.py <카드 원본 폴더> [client.jar]"""
import io, os, re, sys, zipfile
from PIL import Image
RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
SRC, OUT = sys.argv[1], os.path.join(RES, "bundled-glyphs", "casino")
os.makedirs(OUT, exist_ok=True)
WHITE, GOLD = (255, 255, 255), (240, 194, 82)
JAR = zipfile.ZipFile(sys.argv[2] if len(sys.argv) > 2 else os.path.expandvars("%APPDATA%/.minecraft/versions/26.3/26.3.jar"))
block = lambda n: Image.open(io.BytesIO(JAR.read(f"assets/minecraft/textures/block/{n}.png"))).convert("RGB")
entries = []
def save(im, n): im.save(os.path.join(OUT, n + ".png")); entries.append("casino/" + n)
def both(im, n): save(im.resize((24, 32), 0), n + "_s"); save(im.resize((36, 48), 0), n + "_l")
names = [s + r for s in "shdc" for r in "a234567890jqk"] + ["joker"]
# 원본의 클로버는 스페이드와 도트 한 줄만 달라 구별되지 않아, 무늬만 세 잎으로 다시 찍는다 (원본 파일은 그대로)
CLUB = ("..###..", "..###..", "##.#.##", "#######", "##.#.##", "...#...")
def club(im):
    paper, ink = im.getpixel((5, 7)), im.getpixel((7, 10))
    im.paste(paper, (4, 8, 10, 14))
    for y, row in enumerate(CLUB):
        for x, c in enumerate(row):
            if c == "#": im.putpixel((3 + x, 8 + y), ink)
    return im
for n in names:
    im = Image.open(f"{SRC}/{n}.png").convert("RGBA").crop((2, 0, 14, 16))
    both(club(im) if n[0] == "c" else im, n)
back = Image.open(f"{SRC}/sa.png").convert("RGBA").crop((18, 0, 30, 16)); both(back, "back")
both_l = lambda im, w, n: save(im.resize((w, 48), 0), n + "_l")
both_l(back, 18, "back_half")
both_l(back.crop((0, 0, 1, 16)), 6, "edge")
def star(px, k):
    im = Image.new("RGBA", (len(px[0]), len(px)))
    for y, row in enumerate(px):
        for x, ch in enumerate(row):
            if ch != ".": im.putpixel((x, y), (255, 246, 200, 255) if ch == "o" else (240, 194, 82, 255))
    return im.resize((im.width * k, im.height * k), 0)
save(star(("..#..", "..#..", "##o##", "..#..", "..#.."), 2), "spark"); save(star((".#.", "#o#", ".#.", "..."), 2), "spark_small")   # 높이는 기준선 8 이상이어야 한다
CHIP = ("..wrrw..", ".rrrrrr.", "wrdddDrw", "rrdggDrr", "rrdggDrr", "wrDDDDrw", ".rrrrrr.", "..wrrw..")
TINT = {"w": (240, 236, 224, 255), "r": (176, 48, 44, 255), "d": (128, 30, 32, 255), "D": (104, 22, 26, 255), "g": (240, 194, 82, 255)}
im = Image.new("RGBA", (8, 8))
for y, row in enumerate(CHIP):
    for x, ch in enumerate(row):
        if ch != ".": im.putpixel((x, y), TINT[ch])
save(im.resize((16, 16), 0), "chip")
def flat(w, h, c, a): return Image.new("RGBA", (w, h), c + (round(255 * a),))
def frame(w, h):
    im = Image.new("RGBA", (w, h)); im.paste(WHITE + (56,), (0, 0, w, h)); im.paste((0, 0, 0, 40), (1, 1, w - 1, h - 1)); return im
save(frame(36, 48), "empty_l")
for w, h in ((137, 44), (209, 50)):
    save(flat(w, h, WHITE, .11), f"seat_{w}"); save(flat(w, h, WHITE, .06), f"seat_off_{w}")
    im = flat(w, h, GOLD, .20); im.paste(GOLD + (255,), (0, 0, 2, h)); save(im, f"seat_on_{w}")
# 버튼: 위 한 줄 밝게, 아래 두 줄 어둡게
for w in (20, 52, 98, 209):
    im = flat(w, 20, (62, 66, 74), 1); im.paste((86, 91, 100, 255), (0, 0, w, 1)); im.paste((36, 39, 45, 255), (0, 18, w, 20)); save(im, f"btn_{w}")
    save(flat(w, 20, (34, 37, 43), 1), f"btn_off_{w}")
    if w < 98: continue
    im = flat(w, 20, (232, 190, 92), 1); im.paste((248, 218, 140, 255), (0, 0, w, 1)); im.paste((158, 112, 44, 255), (0, 18, w, 20)); save(im, f"btn_gold_{w}")
save(flat(148, 20, (0, 0, 0), .45), "field")
# 테이블: 양털 결의 천과 나무 테. 카드·칩처럼 도트 하나가 2px
def table(w, h, felt):
    wool, plank = block("white_wool"), block("dark_oak_planks"); W, H = (w + 1) // 2, (h + 1) // 2; im = Image.new("RGB", (W, H))
    mean = sum(sum(wool.getpixel((x, y))) / 3 for x in range(16) for y in range(16)) / 256
    for y in range(H):
        for x in range(W):
            d = min(x, y, W - 1 - x, H - 1 - y)
            if d < 3:
                at = (x % 16, y % 16) if min(y, H - 1 - y) <= min(x, W - 1 - x) else (y % 16, x % 16)
                c = tuple(v * (1.35, 1.1, .6)[d] for v in plank.getpixel(at))
            else:
                k = (1 + (sum(wool.getpixel((x % 16, y % 16))) / 3 / mean - 1) * .55) * (.8 if y == 3 else 1)
                c = tuple(v * k for v in felt)
            im.putpixel((x, y), tuple(min(255, round(v)) for v in c))
    return im.resize((W * 2, H * 2), 0).crop((0, 0, w, h)).convert("RGBA")
GREEN, WINE = (38, 92, 62), (104, 38, 44)
def halves(im, n): save(im.crop((0, 0, 213, im.height)), n + "_0"); save(im.crop((213, 0, im.width, im.height)), n + "_1")
for h in (72, 78, 120): halves(table(425, h, GREEN), f"felt_{h}")
halves(table(425, 78, WINE), "felt_bad")
# 칩 더미: 금액대마다 한 색, 1~5개. coin 은 실버
FACE = ("..wLLLLw..", "LLccccccLL", "wLccccccLw", "LLLwwwwLLL")
SIDE = ("wccwwcccww", "wcccwwccww")
def pile(color, mark, n):
    mix = lambda c, k: tuple(min(255, round(v * k)) for v in c) + (255,)
    im = Image.new("RGBA", (10, 4 + 2 * n))
    for y, row in enumerate(FACE):
        for x, ch in enumerate(row):
            if ch != ".": im.putpixel((x, y), {"w": mix(mark, 1), "L": mix(color, 1.25), "c": mix(color, 1)}[ch])
    for i in range(n):
        for x, ch in enumerate(SIDE[(n - i) % 2]):
            c = mark if ch == "w" else color
            im.putpixel((x, 4 + 2 * i), mix(c, .84)); im.putpixel((x, 5 + 2 * i), mix(c, .56))
    for x in (0, 1, 8, 9): im.putpixel((x, 3 + 2 * n), (0, 0, 0, 0))
    return im.resize((20, im.height * 2), 0)
PALE = (238, 234, 222)
COLORS = {"1": ((222, 218, 206), (74, 104, 168)), "10": ((178, 48, 46), PALE), "100": ((52, 88, 168), PALE), "1000": ((46, 46, 54), PALE), "10000": ((116, 62, 150), PALE),
          "100000": ((222, 166, 58), PALE), "coin": ((186, 192, 198), (222, 226, 230))}
for k, (color, mark) in COLORS.items():
    for n in range(1, 6): save(pile(color, mark, n), f"pile_{k}_{n}")

path = os.path.join(RES, "bundled-glyphs.yml")
with open(path, encoding="utf-8", newline="") as f: text = f.read()
end = "\r\n" if "\r\n" in text else "\n"
text = re.sub(r"(?m)^  casino/.*\n(?:    .*\n)*", "", text.replace("\r\n", "\n").rstrip("\n") + "\n")
text += "".join(f"  {gid}:\n    ascent: 8\n" for gid in sorted(entries))
with open(path, "w", encoding="utf-8", newline="") as f: f.write(text.replace("\n", end))
print(len(entries), "glyphs")
