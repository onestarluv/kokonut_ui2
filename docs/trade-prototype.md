# 무역 화면 (`/coreui trade`)

기획은 `core/plan/기획/trade.md`. 규칙·저장·납품은 Kokonut_Contents `trade/`(README "무역")에 있고, 화면은 Core `api/trade/TradeService` 로 받아 그리고 누른 것을 넘깁니다. 오른쪽 위 잔액은 Core 표시용 캐시입니다.

| 무역 목록 | 리롤 | 업그레이드 |
| :---: | :---: | :---: |
| ![](trade-preview-list.png) | ![](trade-preview-reroll.png) | ![](trade-preview-upgrade.png) |

## 여는 방법

- 무역 NPC(마르코, 대화 id `trader`, `Kokonut_Talk`)의 선택지 **무역하기** → 무역 목록. 리롤과 업그레이드는 화면 위 탭으로 갑니다.
- `/coreui trade [list|reroll|upgrade]` (권한 `coreui.demo`), 다른 사람에게 열기 `/coreui trade <화면> <플레이어>` (`coreui.trade.others`, NPC는 콘솔로 실행)

## 코드 (`menu/trade/`)

- `TradeBoard`: 화면에 필요한 한 플레이어의 상태(배·품목·리롤·업그레이드 단계)와 비용표, 막힌 이유(안내용, 실행할 때 Contents가 다시 확인). 비용표는 `TradeService` 와 같은지 테스트가 비교합니다. `sample()` 은 테스트·미리보기용입니다.
- `menu/kokonut/CoreTrade`: `TradeService` 연결. 누를 때마다 결과를 받아 화면을 다시 그립니다.
- `TradeMenu`: 세 화면. 배 줄은 5개가 y 256(바탕 이음매) 위에 들어가도록 44px 간격입니다.
- 줄 높이가 제각각이라 품목 아이콘은 모든 높이에 그릴 수 있어야 합니다. 새 품목은 `TradeBoard.ICONS`에 넣으십시오(물고기 `dex/item/fish_<id>`는 필요 없음).
- 그림: `py -I -X utf8 tools/trade_art.py` → `bundled-glyphs/trade/`. 미리보기: `tools/MenuPreview.java <client jar> docs/shop-preview trade`.
- 테스트: `TradeMenuTest`
