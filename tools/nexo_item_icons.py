"""Nexo 아이템 아이콘 표 (bundled-nexo-items.yml) 생성기.

다이얼로그 화면(판매 상자 등)에 Nexo 아이템을 16px 아이콘으로 그리기 위한 글리프 표를 만든다. 그림을 복사하지 않고
Nexo 팩 안의 텍스처를 폰트가 바로 가리킨다 (CoreUi 팩은 Nexo 팩에 합쳐지므로 클라이언트에 같이 있다).
글리프 id 는 "nexo/<아이템 id>" 이고, 바닐라 아이템 아이콘과 같이 y % 9 == 2 자리에만 그릴 수 있다 (offsets: [2]).

들어가는 아이템: 평면 아이템만 — Pack.texture 가 있거나, Pack.model 이 item/generated(handheld) 를 부모로 하는
layer0 하나짜리 모델. 텍스처는 정사각형이고 애니메이션(.mcmeta)이 없어야 한다. 3D 모델·블록·가구는 빠지고,
화면에서는 바닐라 재료 아이콘이나 "?" 로 그린다.

실행:  py tools/nexo_item_icons.py [Nexo 폴더] [아직 서버에 없는 nexo-pack 폴더...]      # 기본 D:/egoverse/home1/plugins/Nexo
       (뒤 폴더의 아이템·그림이 앞 폴더 것보다 우선한다)
결과:  src/main/resources/bundled-nexo-items.yml        (Nexo 아이템·텍스처를 바꾸면 다시 돌리고 플러그인을 다시 빌드)
"""
import json
import os
import re
import sys

import yaml
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "bundled-nexo-items.yml")
FLAT_PARENTS = {"item/generated", "minecraft:item/generated", "item/handheld", "minecraft:item/handheld"}


def split(ref):
    ns, _, path = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
    return ns, path


def find(assets, *parts):
    """The file in the last pack that has it (assets = list of pack/assets folders), else a missing path."""
    files = [os.path.join(root, *parts) for root in reversed(assets)]
    return next((f for f in files if os.path.isfile(f)), files[0])


def texture_file(assets, ref):
    ns, path = split(ref)
    return find(assets, ns, "textures", path + ".png")


def flat_texture(assets, item):
    """The single texture an item shows in the inventory, or None for 3D models."""
    pack = item.get("Pack") or {}
    if not isinstance(pack, dict):
        return None
    if pack.get("texture"):
        tex = str(pack["texture"])
        return tex[:-4] if tex.endswith(".png") else tex
    textures = pack.get("textures")
    if isinstance(textures, list) and len(textures) == 1:
        return str(textures[0]).removesuffix(".png")
    model = pack.get("model")
    if model:
        return model_texture(assets, str(model))
    # Components.item_model: an item model definition (assets/<ns>/items/<id>.json); the model it shows in the
    # inventory is the "gui" case of a display_context select, else its fallback.
    item_model = (item.get("Components") or {}).get("item_model")
    if item_model:
        ns, path = split(str(item_model))
        file = find(assets, ns, "items", path + ".json")
        if os.path.isfile(file):
            with open(file, encoding="utf-8") as f:
                gui = gui_model(json.load(f).get("model"))
            if gui:
                return model_texture(assets, gui)
    return None


def gui_model(node):
    """The model id an item model definition draws in the inventory, or None when it is not a plain choice."""
    if not isinstance(node, dict):
        return None
    kind = node.get("type", "minecraft:model").removeprefix("minecraft:")
    if kind == "model":
        return node.get("model")
    if kind == "select" and node.get("property", "").removeprefix("minecraft:") == "display_context":
        for case in node.get("cases", []):
            when = case.get("when")
            if when == "gui" or isinstance(when, list) and "gui" in when:
                return gui_model(case.get("model"))
        return gui_model(node.get("fallback"))
    return None


def flat_model(assets, model, depth=0):
    """Whether a model's parent chain ends at item/generated or item/handheld without adding elements."""
    if model in FLAT_PARENTS:
        return True
    if depth > 8:
        return False
    ns, path = split(model)
    file = find(assets, ns, "models", path + ".json")
    if not os.path.isfile(file):
        return False
    with open(file, encoding="utf-8") as f:
        data = json.load(f)
    return not data.get("elements") and bool(data.get("parent")) and flat_model(assets, str(data["parent"]), depth + 1)


def model_texture(assets, model, depth=0):
    """layer0 of a flat model: one whose parent chain (inside the pack) ends at item/generated or item/handheld,
    with no elements and only a layer0 texture. None for 3D models."""
    if depth > 8:
        return None
    ns, path = split(model)
    file = find(assets, ns, "models", path + ".json")
    if not os.path.isfile(file):
        return None
    with open(file, encoding="utf-8") as f:
        data = json.load(f)
    if data.get("elements"):
        return None
    parent = data.get("parent")
    tex = data.get("textures") or {}
    if parent not in FLAT_PARENTS:
        if not parent or not flat_model(assets, str(parent), depth + 1):
            return None
        tex = tex or {"layer0": model_texture(assets, str(parent), depth + 1)}
    if set(tex) != {"layer0"} or not tex["layer0"]:
        return None
    return str(tex["layer0"])


def advance(assets, ref):
    """The advance the client gives this icon, or None when it cannot be an icon.

    A bitmap font glyph is as wide as its rightmost non-transparent column, so an icon with empty columns on the
    right moves everything after it on the same text line. CoreUi must know the same advance (same formula as
    tools/VanillaItemIcons.java)."""
    file = texture_file(assets, ref)
    if not os.path.isfile(file) or os.path.isfile(file + ".mcmeta"):
        return None
    with Image.open(file) as img:
        w, h = img.size
        if w != h or not 16 <= w <= 256:
            return None
        alpha = img.convert("RGBA").getchannel("A")
        box = alpha.getbbox()
    if box is None:
        return None
    right = box[2]
    return int(right * 16 / h + 0.5) + 1


def main():
    packs = sys.argv[1:] or ["D:/egoverse/home1/plugins/Nexo"]
    assets = [os.path.join(pack, "pack", "assets") for pack in packs]
    found, skipped = {}, 0
    for base, _, files in (entry for pack in packs for entry in os.walk(os.path.join(pack, "items"))):
        for fn in sorted(files):
            if not fn.endswith((".yml", ".yaml")):
                continue
            with open(os.path.join(base, fn), encoding="utf-8") as f:
                data = yaml.safe_load(f) or {}
            for item_id, item in data.items():
                if not isinstance(item, dict) or not re.fullmatch(r"[a-z0-9_-]+", str(item_id)):
                    continue
                tex = flat_texture(assets, item)
                adv = None if tex is None else advance(assets, tex)
                if adv is None:
                    skipped += 1
                    continue
                ns, path = split(tex)
                found[str(item_id)] = (f"{ns}:{path}.png", adv)
    lines = ["# Generated by tools/nexo_item_icons.py from the Nexo pack: one 16 px icon per flat Nexo item.",
             "# The fonts point at Nexo's own textures (merged into the same pack). Draw only where y % 9 == 2.",
             "vanilla:"]
    for item_id in sorted(found):
        texture, adv = found[item_id]
        lines += [f"  nexo/{item_id}:", f"    texture: {texture}", "    width: 16", "    height: 16",
                  "    ascent: 8", f"    advance: {adv}", "    offsets: [2]"]
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print(f"{len(found)} Nexo item icons ({skipped} 3D or unusable skipped) -> {OUT}")


if __name__ == "__main__":
    main()
