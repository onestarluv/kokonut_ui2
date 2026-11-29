"""bbmodel 애니메이션을 읽어 한 순간의 자세를 실루엣 그림으로 그린다 (감정표현 아이콘, tools/emote_art.py 가 쓴다).

플레이어 모델 네 개(player, player2, steve, smith)는 뼈대가 같다 (player_root / p* 뼈). 큐브(겉 레이어 inflate 제외)를
그 순간 자세로 옮겨, 약간 오른쪽 앞에서 내려다본 직교 투영으로 크림색 한 가지에 면 밝기만 달리해 그린다.
변환 규칙은 Kokonut_Music music-pack/tools/emote_animations.py 와 같다 (회전 = 기본 회전 + 키프레임, Z·Y·X 순).
"""
import json
import math

from PIL import Image, ImageDraw

YAW, PITCH = 28.0, 12.0
LIGHT = (-0.45, 0.75, -0.5)
CREAM = (236, 226, 204)
OUTLINE = (58, 50, 42)
# 키프레임 회전 부호 (x, y, z). Blockbench 화면과 BetterModel 재생에 맞춘 값 (tools 미리보기로 확인).
ROT_SIGN = (1, 1, 1)
POS_SIGN = (1, 1, 1)

FACES = (((0, 2, 6, 4), (-1, 0, 0)), ((1, 5, 7, 3), (1, 0, 0)), ((0, 4, 5, 1), (0, -1, 0)),
         ((2, 3, 7, 6), (0, 1, 0)), ((0, 1, 3, 2), (0, 0, -1)), ((4, 6, 7, 5), (0, 0, 1)))


def add(a, b): return [a[i] + b[i] for i in range(3)]
def sub(a, b): return [a[i] - b[i] for i in range(3)]
def mm(A, B): return [[sum(A[i][n] * B[n][j] for n in range(3)) for j in range(3)] for i in range(3)]
def apply(M, v): return [sum(M[i][j] * v[j] for j in range(3)) for i in range(3)]


def norm(v):
    s = math.sqrt(sum(a * a for a in v)) or 1.0
    return [a / s for a in v]


def rot_mat(x, y, z):
    a, b, c = (math.radians(v) for v in (x, y, z))
    X = [[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]]
    Y = [[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]]
    Z = [[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]]
    return mm(mm(Z, Y), X)


def num(v):
    try:
        return float(str(v).strip() or 0)
    except ValueError:
        return 0.0


class Model:
    def __init__(self, path):
        self.data = json.load(open(path, encoding="utf-8"))
        self.groups = {g["uuid"]: g for g in self.data.get("groups", [])}
        self.parent, self.owner = {}, {}

        def walk(nodes, up):
            for n in nodes:
                if isinstance(n, dict):
                    self.parent[n["uuid"]] = up
                    walk(n.get("children", []), n["uuid"])
                else:
                    self.owner[n] = up
        walk(self.data["outliner"], None)
        self.animations = {a["name"]: a for a in self.data.get("animations", [])}

    def hidden(self, gid):
        while gid:
            g = self.groups[gid]
            if g.get("visibility") is False or g["name"] == "shadow":
                return True
            gid = self.parent[gid]
        return False

    @staticmethod
    def _channel(keys, t):
        if not keys:
            return None
        keys = sorted(keys, key=lambda k: k["time"])
        val = lambda k: [num(k["data_points"][0].get(a, 0)) for a in "xyz"]
        if t <= keys[0]["time"]:
            return val(keys[0])
        for i in range(len(keys) - 1):
            k0, k1 = keys[i], keys[i + 1]
            if t <= k1["time"] + 1e-9:
                span = k1["time"] - k0["time"]
                u = 0.0 if span <= 0 else (t - k0["time"]) / span
                a, b = val(k0), val(k1)
                if k0.get("interpolation") == "step":
                    return a
                if "catmullrom" in (k0.get("interpolation"), k1.get("interpolation")):
                    p0 = val(keys[i - 1]) if i > 0 else a
                    p3 = val(keys[i + 2]) if i + 2 < len(keys) else b
                    return [0.5 * (2 * a[j] + (-p0[j] + b[j]) * u + (2 * p0[j] - 5 * a[j] + 4 * b[j] - p3[j]) * u * u
                                   + (-p0[j] + 3 * a[j] - 3 * b[j] + p3[j]) * u ** 3) for j in range(3)]
                return [a[j] + (b[j] - a[j]) * u for j in range(3)]
        return val(keys[-1])

    def pose(self, name, t):
        """뼈 uuid → (회전, 이동, 배율)."""
        out = {}
        anim = self.animations.get(name)
        for gid, an in (anim or {}).get("animators", {}).items():
            if gid not in self.groups:
                continue
            frames = an.get("keyframes", [])
            ch = lambda c: self._channel([k for k in frames if k.get("channel") == c], t)
            out[gid] = (ch("rotation"), ch("position"), ch("scale"))
        return out

    def world(self, pose):
        cache = {}

        def get(gid):
            if gid is None:
                return lambda v: v
            if gid in cache:
                return cache[gid]
            g = self.groups[gid]
            rest = g.get("rotation", [0, 0, 0])
            r, p, s = pose.get(gid, (None, None, None))
            r = [rest[i] + (r[i] * ROT_SIGN[i] if r else 0) for i in range(3)]
            p = [p[i] * POS_SIGN[i] for i in range(3)] if p else [0, 0, 0]
            s = s if s else [1, 1, 1]
            R, o, outer = rot_mat(*r), g["origin"], get(self.parent[gid])
            fn = lambda v, R=R, o=o, p=p, s=s, outer=outer: outer(
                add(add(o, apply(R, [(v[i] - o[i]) * s[i] for i in range(3)])), p))
            cache[gid] = fn
            return fn
        return get

    def cubes(self, name, t):
        """[(꼭짓점 8개)] 그 순간 자세 (모델 좌표)."""
        get = self.world(self.pose(name, t))
        out = []
        for e in self.data["elements"]:
            if e.get("type", "cube") != "cube" or e.get("visibility") is False or e.get("inflate"):
                continue
            gid = self.owner.get(e["uuid"])
            if gid is None or self.hidden(gid):
                continue
            f, to = e["from"], e["to"]
            if all(abs(to[a] - f[a]) < 1e-6 for a in range(3)):
                continue
            pts = [[(f, to)[(i >> a) & 1][a] for a in range(3)] for i in range(8)]
            er = e.get("rotation")
            if er and any(er):
                M, o = rot_mat(*er), e.get("origin", [0, 0, 0])
                pts = [add(o, apply(M, sub(v, o))) for v in pts]
            fn = get(gid)
            moved = [fn(v) for v in pts]
            # 배율 0 으로 숨긴 부위 (점 하나로 줄어든 큐브) 는 뺀다
            size = lambda q: max(max(p[a] for p in q) - min(p[a] for p in q) for a in range(3))
            # 땅속 깊이 내려 숨긴 부위 (예: steve sus 는 몸통을 -128 로 내리고 머리만 올린다) 도 뺀다
            if size(moved) < 0.25 * size(pts) or max(p[1] for p in moved) < -8:
                continue
            out.append(moved)
        return out

    def motion(self, name, t):
        """기본 자세에서 얼마나 벗어났는지 (아이콘 순간 고르기용)."""
        total = 0.0
        for r, p, _ in self.pose(name, t).values():
            if r:
                total += sum(abs(v) for v in r)
            if p:
                total += 4 * sum(abs(v) for v in p)
        return total


def view_mat():
    return mm(rot_mat(-PITCH, 0, 0), rot_mat(0, YAW, 0))


def polygons(cubes):
    V = view_mat()
    light = norm(apply(V, norm(LIGHT)))
    polys = []
    for cube in cubes:
        cam = [apply(V, v) for v in cube]
        center = [sum(c[a] for c in cam) / 8 for a in range(3)]
        for idx, _ in FACES:
            q = [cam[i] for i in idx]
            fc = [sum(c[a] for c in q) / 4 for a in range(3)]
            n = norm([fc[a] - center[a] for a in range(3)])
            if n[2] >= -1e-6:
                continue
            shade = 0.62 + 0.38 * max(0.0, sum(n[a] * light[a] for a in range(3)))
            polys.append((fc[2], q, tuple(round(c * shade) for c in CREAM)))
    polys.sort(key=lambda x: -x[0])
    return polys


def render(cubes, box_w, box_h, max_scale):
    """실루엣을 box 안 가운데에 (테두리 1 px 포함) 맞춰 그린다. 배율은 max_scale 이하."""
    polys = polygons(cubes)
    if not polys:
        return Image.new("RGBA", (box_w, box_h), (0, 0, 0, 0))
    xs = [-v[0] for _, q, _ in polys for v in q]
    ys = [-v[1] for _, q, _ in polys for v in q]
    w, h = max(xs) - min(xs), max(ys) - min(ys)
    scale = min(max_scale, (box_w - 2) / max(w, 1e-6), (box_h - 2) / max(h, 1e-6))
    ox = box_w / 2 - (min(xs) + max(xs)) / 2 * scale
    oy = box_h / 2 - (min(ys) + max(ys)) / 2 * scale
    img = Image.new("RGBA", (box_w, box_h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for _, q, color in polys:
        d.polygon([(ox - v[0] * scale, oy - v[1] * scale) for v in q], fill=color + (255,))
    px = img.load()
    solid = [[px[x, y][3] > 0 for y in range(box_h)] for x in range(box_w)]
    for x in range(box_w):
        for y in range(box_h):
            if not solid[x][y] and any(0 <= x + dx < box_w and 0 <= y + dy < box_h and solid[x + dx][y + dy]
                                       for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                px[x, y] = OUTLINE + (255,)
    return img


def best_time(model, name, overrides=None):
    if overrides and name in overrides:
        return overrides[name]
    anim = model.animations[name]
    length = float(anim.get("length", 1) or 1)
    steps = 24
    times = [length * (i + 0.5) / steps for i in range(steps)]
    # 몸이 흩어지거나(이동 키프레임) 날아간 순간은 아이콘이 작아지므로, 몸 크기가 차렷 자세에 가까운 순간 중에서 고른다.
    sizes = {t: extent(model.cubes(name, t)) for t in times}
    smallest = min(sizes.values())
    good = [t for t in times if sizes[t] <= max(smallest * 1.35, 40)]
    return max(good, key=lambda t: model.motion(name, t))


def extent(cubes):
    pts = [v for c in cubes for v in c]
    if not pts:
        return 0.0
    return max(max(p[a] for p in pts) - min(p[a] for p in pts) for a in range(3))
