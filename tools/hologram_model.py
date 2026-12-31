"""메뉴를 고르는 손 모션용 플레이어 모델 kokonut-model/ui_user.bbmodel → 서버 plugins/Kokonut_Model/players/

실행:  py -X utf8 tools/hologram_model.py <Kokonut_Music 폴더>   (Kokonut_UI 폴더에서)
연주 모델 player.bbmodel 의 몸에서 악기·그림자 뼈를 뺀 것. 자세는 menu/hologram/HandPose 가 매 틱 계산한다.
뼈는 키프레임이 바뀔 때만 다시 그려지므로 동작 use 는 모든 뼈에 0.05초마다 0 을 넣은 빈 동작이다 (Kokonut_Riding 과 같은 방식).
"""
import json
import sys
from pathlib import Path

music = Path(sys.argv[1]).resolve() / "music-pack/tools"
sys.path.insert(0, str(music))
import emote_animations as em

model = em.load()[0]
model["name"] = "ui_user"
groups = {g["uuid"]: g for g in model["groups"]}
gone = set()


def drop(n):
    if isinstance(n, dict):
        gone.add(n["uuid"])
        for c in n.get("children", []): drop(c)
    else: gone.add(n)


def prune(nodes):
    for n in list(nodes):
        if isinstance(n, dict):
            if groups[n["uuid"]]["name"] in ("instrument", "shadow"): drop(n); nodes.remove(n)
            else: prune(n.get("children", []))


prune(model["outliner"])
model["groups"] = [g for g in model["groups"] if g["uuid"] not in gone]
model["elements"] = [e for e in model["elements"] if e["uuid"] not in gone]
still = [(round(i / 20, 2), [0, 0, 0]) for i in range(21)]
use = em.animation(model, "ui_user", 1.0, {g["name"]: {"rotation": still} for g in model["groups"]})
use["name"], use["loop"] = "use", "loop"
model["animations"] = [use]
out = Path(__file__).resolve().parent.parent / "kokonut-model/ui_user.bbmodel"
out.parent.mkdir(exist_ok=True)
json.dump(model, open(out, "w", encoding="utf-8", newline="\n"))
print(out.name, len(model["groups"]), "뼈", [g["name"] for g in model["groups"]])
