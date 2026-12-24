# 무역 화면 (`/coreui trade`)

기획은 `core/plan/기획/trade.md`. **지금은 화면과 NPC만 있고 예시 자료(`TradeBoard.sample()`)를 보여 줍니다.** 보상·칸 열기·리롤·강화 버튼은 재화나 아이템을 건드리지 않고 "무역은 아직 준비 중입니다."만 안내합니다. 오른쪽 위 잔액만 실제 값(Core 표시용 캐시)입니다.

| 무역 목록 | 리롤 | 업그레이드 |
| :---: | :---: | :---: |
| ![](trade-preview-list.png) | ![](trade-preview-reroll.png) | ![](trade-preview-upgrade.png) |

## 여는 방법

- 무역 NPC(마르코, 대화 id `trader`, `Kokonut_Talk`)의 선택지 **무역하기** → 무역 목록. 리롤과 업그레이드는 화면 위 탭으로 갑니다.
- `/coreui trade [list|reroll|upgrade]` (권한 `coreui.demo`), 다른 사람에게 열기 `/coreui trade <화면> <플레이어>` (`coreui.trade.others`, NPC는 콘솔로 실행)

## 코드 (`menu/trade/`)

- `TradeBoard`: 화면에 필요한 한 플레이어의 상태(배·품목·리롤·업그레이드 단계)와 비용표, 막힌 이유. 실제 기능을 붙일 때는 `TradeMenu.show`의 `TradeBoard.sample()`과 `Actions`만 바꿉니다. 화면의 막힌 이유는 안내용이라 실행할 때 서버가 다시 확인해야 합니다.
- `TradeMenu`: 세 화면. 배 줄은 5개가 y 256(바탕 이음매) 위에 들어가도록 44px 간격입니다.
- 줄 높이가 제각각이라 작물 아이콘은 모든 높이에 그릴 수 있어야 합니다. 새 품목의 Nexo 아이콘은 `TradeBoard.CROP_ICONS`에 넣으십시오(물고기 `dex/item/fish_<id>`는 필요 없음).
- 그림: `py -I -X utf8 tools/trade_art.py` → `bundled-glyphs/trade/`. 미리보기: `tools/MenuPreview.java <client jar> docs/shop-preview trade`.
- 테스트: `TradeMenuTest`
