"""감정표현 그림·목록 (menu/emote): 휠 배경, 칸 강조, 감정표현 실루엣 아이콘, 슬롯 편집 화면 타일, 목록 파일 emotes.yml.

감정표현 = Kokonut_Model 플레이어 모델 네 개(player2·steve·player·smith)의 애니메이션 전부. 모델은 서버의
plugins/Kokonut_Model/players/ 에서 읽는다 (steve 는 저장소 원본과 서버 사본이 달라 서버 것을 쓴다).
실루엣은 tools/emote_pose.py 가 각 애니메이션에서 가장 크게 움직인 순간(ICON_TIME 으로 바꿀 수 있음)을 그린다.

글리프 (src/main/resources/bundled-glyphs/emote/, bundled-glyphs.yml 에 ascent 8 로 등록):
- emote/ui/wheel        휠 배경 200 x 200
- emote/ui/empty        빈 칸 표시 36 x 36,  emote/ui/ring  편집 화면에서 고른 칸 44 x 44
- emote/ui/tile(_on)    편집 화면 목록 칸 40 x 40 (_on = 이미 휠에 넣은 감정표현)
- emote/icon/<모델>/<애니메이션>   작은 실루엣 36 x 36 (휠 칸·목록)
- 마우스 올림(툴팁 이름, 셰이더 stretch_quads.glsl kind 4 가 정해진 자리로 옮김, 네 모서리 픽셀 = 표식 (250, 너비-1, 높이-1, 알파 1),
  오프셋 0 하나만): emote/hover/<칸> 칸 강조 200 x 200, emote/hicon/<id> 작은 실루엣, emote/big/<id> 큰 실루엣 + 이름 100 x 96.
  빈 칸은 emote/hicon/_empty, emote/big/_empty.

usage (Kokonut_UI 에서): py -I tools/emote_art.py
"""
import math
import os
import re
import shutil
import sys

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import emote_pose as P  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
OUT = os.path.join(RES, "bundled-glyphs")
PLAYERS = r"D:\egoverse\home1\plugins\Kokonut_Model\players"
BOLD = os.path.join(ROOT, "src", "main", "resources", "resource-pack", "assets", "coreui", "font", "galmuri11_bold.ttf")

SIZE = 200
R_OUT, R_IN, R_DISC = 99, 57, 54
SLOTS = 8
ICON_RADIUS = 78
SEGMENT = (27, 34, 41, 222)
GAP = (11, 16, 21, 255)
DISC = (17, 23, 29, 240)
ACCENT = (143, 211, 255, 255)
HOVER = (54, 88, 112, 245)
HOVER_EDGE = ACCENT
NAME = (255, 255, 255)
DIM = (169, 180, 190)
ICON = 36                      # 작은 실루엣 칸 (실루엣은 34 안쪽)
BIG_W, BIG_H, BIG_FIG = 100, 96, 74

# (모델, 분류 이름). 목록·편집 화면의 탭 순서.
MODELS = [("player2", "기본"), ("steve", "동작"), ("player", "연주"), ("smith", "대장장이")]

NAMES = {
    "player2": {"emote_wave": "인사", "emote_angry": "화내기", "emote_handstand": "물구나무", "emote_praise": "칭찬하기"},
    "steve": {
        "roll": "구르기", "evil_laugh": "사악한 웃음", "big_brain": "천재", "air_punch": "허공 펀치", "ballerina": "발레",
        "smash_flip": "내려찍기", "drop_it": "드롭잇", "air_guitar": "에어 기타", "head_banger": "헤드뱅잉",
        "no_parachute": "맨몸 낙하", "bring_the_energy": "기운 내", "twerk": "트월킹", "flushed_away": "휩쓸리기",
        "gangnam_style": "강남스타일", "the_force": "포스", "helicopter": "헬리콥터", "high_knees": "제자리 뛰기",
        "sanic_fast": "초고속 달리기", "float": "둥둥", "search": "두리번", "sus": "수상해", "floating_head": "머리 둥둥",
        "bouncy": "통통", "sprinkler": "스프링클러", "slap_spin": "회전 따귀", "facepalm_smash": "이마 쾅",
        "not_today": "오늘은 안 돼", "bull_rage": "황소 돌진", "hands_up": "손들어", "quick_stretch": "기지개",
        "smack": "찰싹", "splits": "다리 찢기", "potty_dance": "화장실 급해", "backflip": "백플립", "bow": "꾸벅",
        "breakdance": "브레이크댄스", "clap": "박수", "clubpenguin": "펭귄 춤", "dab": "댑", "facepalm": "이마 짚기",
        "floss": "플로스", "groove_idle": "리듬 타기", "headscratch": "머리 긁적", "laughing": "웃음",
        "moonstep": "문워크", "shrug": "으쓱", "spiderman": "스파이더맨", "thinking": "생각 중", "wave": "손 흔들기",
        "worm": "웜 댄스", "meditacion": "명상", "shakie": "부들부들", "throwhead": "머리 던지기", "kiss": "뽀뽀",
        "backflip_vanilla": "공중돌기", "death": "쓰러지기", "idk": "몰라", "bless": "축복", "bye": "잘 가",
        "poll": "투표", "booya": "부야", "booya_2": "부야 2", "naruto": "나루토 달리기", "dance": "춤 1",
        "dance_2": "춤 2", "dance_3": "춤 3", "relax": "휴식", "crawl": "기어가기", "disco": "디스코",
        "wave2": "손 흔들기 2", "split": "다리 찢기 2", "push-up": "팔굽혀펴기", "kick": "발차기", "punch": "주먹",
        "dance2": "춤 4", "kiss2": "뽀뽀 2", "salute": "경례", "bow2": "꾸벅 2", "skip": "깡총", "clap2": "박수 2",
        "facepalm2": "이마 짚기 2", "handstand": "물구나무 2", "laugh": "웃음 2", "think": "생각 중 2", "sit": "앉기",
        "yes": "끄덕", "no": "도리도리", "tease": "놀리기", "sit-up": "윗몸일으키기", "hooray": "만세", "yawn": "하품",
        "sad": "슬픔", "cry": "울기"},
    "player": {
        "play_piano": "피아노", "play_guitar_acoustic": "통기타", "play_guitar_electric": "일렉 기타",
        "play_bass": "베이스", "play_harp": "하프", "play_flute": "플루트", "play_violin": "바이올린",
        "play_ocarina": "오카리나", "play_drums": "드럼", "play_clarinet": "클라리넷", "play_music_box": "오르골",
        "play_synth": "신시사이저", "play_strings": "현악", "play_pizzicato": "피치카토", "leap": "도약",
        "leap_land": "착지"},
    "smith": {
        "smith_anvil": "모루 두드리기", "smith_bellows": "풀무질", "smith_torch": "토치 작업", "smith_helmet": "투구 손질",
        "smith_sit": "앉아 쉬기", "smith_sit_interact": "앉아서 손짓", "smith_anvil_talk": "모루 대화",
        "smith_bellows_talk": "풀무 대화", "smith_torch_talk": "토치 대화", "smith_helmet_talk": "투구 대화",
        "smith_sit_talk": "앉아 대화"},
}
# 아이콘으로 쓸 순간 (초). 없으면 가장 크게 움직인 순간.
ICON_TIME = {
    "player2": {"emote_wave": 0.30, "emote_angry": 0.40, "emote_handstand": 2.00, "emote_praise": 0.34},
}

written = {}                   # 글리프 id → "offsets" (None = 전부)


def save(img, gid, offsets=None):
    if img.width > 256 or img.height > 256:
        raise ValueError(f"{gid}: {img.size} exceeds 256 px")
    path = os.path.join(OUT, gid + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    written[gid] = offsets


def mark(img):
    """마우스 올림 글리프 표식: 네 모서리 픽셀 (250, 너비-1, 높이-1, 알파 1)."""
    px = img.load()
    for x, y in ((0, 0), (img.width - 1, 0), (0, img.height - 1), (img.width - 1, img.height - 1)):
        px[x, y] = (250, img.width - 1, img.height - 1, 1)
    return img


def clean(img, alpha=40):
    px = img.load()
    for x in range(img.width):
        for y in range(img.height):
            if px[x, y][3] < alpha:
                px[x, y] = (0, 0, 0, 0)
    return img


def wheel():
    k = 4
    s = SIZE * k
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = s / 2
    box = lambda r: [c - r * k, c - r * k, c + r * k, c + r * k]
    d.ellipse(box(R_OUT), fill=GAP)
    d.ellipse(box(R_OUT - 1), fill=SEGMENT)
    for i in range(SLOTS):
        a = math.radians(-90 + 22.5 + 45 * i)
        inner = (c + math.cos(a) * R_IN * k, c + math.sin(a) * R_IN * k)
        outer = (c + math.cos(a) * R_OUT * k, c + math.sin(a) * R_OUT * k)
        d.line([inner, outer], fill=GAP, width=3 * k)
    d.ellipse(box(R_IN + 1), fill=GAP)
    d.ellipse(box(R_DISC + 1), fill=ACCENT)
    d.ellipse(box(R_DISC), fill=DISC)
    save(clean(img.resize((SIZE, SIZE), Image.LANCZOS)), "emote/ui/wheel")


def ring(size, color, width, fill=None):
    k = 4
    img = Image.new("RGBA", (size * k, size * k), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([0, 0, size * k - 1, size * k - 1], fill=color)
    d.ellipse([width * k, width * k, (size - width) * k - 1, (size - width) * k - 1], fill=fill or (0, 0, 0, 0))
    return clean(img.resize((size, size), Image.LANCZOS))


def empty_icon():
    img = Image.new("RGBA", (ICON, ICON), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = ICON // 2
    for i in range(16):                      # 점선 원
        a0 = math.radians(i * 22.5)
        if i % 2:
            continue
        d.arc([4, 4, ICON - 5, ICON - 5], math.degrees(a0), math.degrees(a0) + 14, fill=DIM + (255,), width=2)
    d.rectangle([c - 1, c - 6, c, c + 5], fill=DIM + (255,))
    d.rectangle([c - 6, c - 1, c + 5, c], fill=DIM + (255,))
    return img


def tiles():
    for gid, edge, body in (("emote/ui/tile", (255, 255, 255, 40), (255, 255, 255, 40)),
                            ("emote/ui/tile_on", ACCENT, (54, 88, 112, 230))):
        img = Image.new("RGBA", (40, 40), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.rectangle([0, 0, 39, 39], fill=edge)
        d.rectangle([1, 1, 38, 38], fill=body)
        save(img, gid)
    save(ring(44, ACCENT, 2), "emote/ui/ring")
    save(empty_icon(), "emote/ui/empty")


def wedge_mask(k, i, r_in, r_out):
    s = SIZE * k
    mask = Image.new("L", (s, s), 0)
    d = ImageDraw.Draw(mask)
    c = s / 2
    start, end = -90 - 22.5 + 45 * i, -90 + 22.5 + 45 * i
    d.pieslice([c - r_out * k, c - r_out * k, c + r_out * k, c + r_out * k], start, end, fill=255)
    d.ellipse([c - r_in * k, c - r_in * k, c + r_in * k, c + r_in * k], fill=0)
    return mask


def hovers():
    """칸 강조만 (아이콘·이름은 hicon·big 글리프가 따로 얹힌다). 가운데 원판도 덮어 휠의 안내 글씨를 가린다."""
    k = 4
    s = SIZE * k
    for i in range(SLOTS):
        big = Image.new("RGBA", (s, s), (0, 0, 0, 0))
        big.paste(Image.new("RGBA", (s, s), HOVER_EDGE), (0, 0), wedge_mask(k, i, R_IN + 1, R_OUT - 1))
        big.paste(Image.new("RGBA", (s, s), HOVER), (0, 0), wedge_mask(k, i, R_IN + 3, R_OUT - 3))
        c = s / 2
        d = ImageDraw.Draw(big)
        d.ellipse([c - (R_DISC + 1) * k, c - (R_DISC + 1) * k, c + (R_DISC + 1) * k, c + (R_DISC + 1) * k], fill=ACCENT)
        d.ellipse([c - R_DISC * k, c - R_DISC * k, c + R_DISC * k, c + R_DISC * k], fill=DISC[:3] + (255,))
        save(mark(clean(big.resize((SIZE, SIZE), Image.LANCZOS))), f"emote/hover/{i}", [0])
    # 가운데 원판만 (편집 화면에서 목록 칸에 마우스를 올리면 휠 가운데를 덮고 큰 실루엣을 띄운다)
    d_size = (R_DISC + 1) * 2 + 2
    disc = Image.new("RGBA", (d_size * k, d_size * k), (0, 0, 0, 0))
    d = ImageDraw.Draw(disc)
    d.ellipse([k, k, (d_size - 1) * k - 1, (d_size - 1) * k - 1], fill=ACCENT)
    d.ellipse([2 * k, 2 * k, (d_size - 2) * k - 1, (d_size - 2) * k - 1], fill=DISC[:3] + (255,))
    save(mark(clean(disc.resize((d_size, d_size), Image.LANCZOS))), "emote/hover/disc", [0])


def big_card(figure, label):
    font = ImageFont.truetype(BOLD, 12)
    img = Image.new("RGBA", (BIG_W, BIG_H), (0, 0, 0, 0))
    if figure is not None:
        img.alpha_composite(figure, ((BIG_W - figure.width) // 2, 2))
    d = ImageDraw.Draw(img)
    d.fontmode = "1"
    width = d.textlength(label, font=font)
    if width > BIG_W - 4:
        raise ValueError(f"name too wide: {label}")
    d.text((int(BIG_W / 2 - width / 2), BIG_H - 16), label, font=font, fill=NAME + (255,))
    return mark(img)


def emotes():
    catalog = []
    for model_name, category in MODELS:
        model = P.Model(os.path.join(PLAYERS, model_name + ".bbmodel"))
        names = NAMES.get(model_name, {})
        for anim in model.animations:
            if not re.fullmatch(r"[a-z0-9_-]+", anim):
                print("skip (glyph name):", model_name, anim)
                continue
            t = P.best_time(model, anim, ICON_TIME.get(model_name))
            cubes = model.cubes(anim, t)
            gid = f"{model_name}/{anim}"
            label = names.get(anim, anim)
            save(P.render(cubes, ICON, ICON, 1.0), "emote/icon/" + gid)
            save(mark(P.render(cubes, ICON, ICON, 1.0)), "emote/hicon/" + gid, [0])
            save(big_card(P.render(cubes, BIG_FIG, BIG_H - 20, 2.0), label), "emote/big/" + gid, [0])
            catalog.append((model_name, anim, label, category))
    save(mark(empty_icon()), "emote/hicon/_empty", [0])
    save(big_card(None, "빈 칸"), "emote/big/_empty", [0])
    return catalog


def write_catalog(catalog):
    lines = ["# tools/emote_art.py 가 만든다 (손으로 고치지 말 것). 감정표현 = Kokonut_Model 플레이어 모델 애니메이션.",
             "# id = <모델>:<애니메이션>, 그림 = 글리프 emote/icon|hicon|big/<모델>/<애니메이션>.",
             "categories: [" + ", ".join(f'"{c}"' for _, c in MODELS) + "]",
             "emotes:"]
    for model, anim, label, category in catalog:
        lines.append(f'  - {{model: "{model}", animation: "{anim}", name: "{label}", category: "{category}"}}')
    with open(os.path.join(RES, "emotes.yml"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def register():
    path = os.path.join(RES, "bundled-glyphs.yml")
    with open(path, encoding="utf-8") as f:
        text = f.read()
    text = re.sub(r"(?m)^  emote/.*\n(    .*\n)*", "", text)
    entry = lambda gid, off: f"  {gid}:\n    ascent: 8\n" + (f"    offsets: {off}\n" if off else "")
    text = text.rstrip("\n") + "\n" + "".join(entry(g, written[g]) for g in sorted(written))
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


def preview(catalog):
    cols = 16
    rows = (len(catalog) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * 40, rows * 40), (40, 36, 32, 255))
    for i, (model, anim, _, _) in enumerate(catalog):
        sheet.alpha_composite(Image.open(os.path.join(OUT, "emote", "icon", model, anim + ".png")),
                              ((i % cols) * 40 + 2, (i // cols) * 40 + 2))
    out = os.path.join(ROOT, "docs", "emote-icons-preview.png")
    sheet.resize((sheet.width * 2, sheet.height * 2), Image.NEAREST).save(out)
    print("preview", out)


shutil.rmtree(os.path.join(OUT, "emote"), ignore_errors=True)
wheel()
tiles()
hovers()
items = emotes()
write_catalog(items)
register()
preview(items)
print(len(items), "emotes,", len(written), "glyphs")
