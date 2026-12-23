# 숙련도 화면 (`/coreui skill`)

숙련도 5종(**농사 · 가공 · 낚시 · 채광 · 모험**)의 레벨, 경험치, 50·100레벨 기술 선택을 보는 화면입니다(`menu/skill/SkillMenu`). **기술**과 **보상** 두 쪽(456×342)으로 나뉘고, 화면보다 길면 다이얼로그 스크롤로 내려 봅니다.
`/coreui skill`로 엽니다(권한 `coreui.demo`, 기본값 OP). 진행도는 Kokonut-Core `SkillService`에서 읽으므로 Core가 꺼져 있으면 열 수 없습니다.

| 농사 (선택 준비 중) | 승급 퀘스트 대기 |
| :---: | :---: |
| ![](skill-preview-farming.png) | ![](skill-preview-promotion.png) |

| 50레벨 선택 (열렸을 때) | 새 플레이어 | 초기화 확인 |
| :---: | :---: | :---: |
| ![](skill-preview-choose.png) | ![](skill-preview-new.png) | ![](skill-preview-reset.png) |

| 보상 |
| :---: |
| ![](skill-preview-rewards.png) |

## 화면

1. **제목 줄**: 왼쪽은 다섯 숙련도의 이름과 레벨(열린 것은 크게), 오른쪽 끝은 `기술`·`보상` 전환. 다른 숙련도로 옮겨도 보던 쪽이 유지됩니다.
2. **머리줄**: 레벨, 경험치 바와 수치(두 쪽 공통). 기술 쪽에는 고른 기술 수(`n / 2`), 범례, `초기화`, 보상 쪽에는 받은 보상 수(`n / 10`)가 붙습니다. 승급을 기다리는 50·100레벨에서는 바가 가득 찬 채 빨간 `승급 퀘스트 대기`가 나옵니다.
3. **선택한 기술**: 설명·효과, 요구 조건(레벨 · 승급 퀘스트 · 앞 계열)마다 ✔/✘, 이어지는 기술, 선택 버튼.
4. **기술 선택**: 50레벨에 A·B 계열 중 하나, 100레벨에 고른 계열의 하위 기술 2개 중 하나. 금색 = 선택, 초록 = 가능, 회색 = 잠김.
5. **보상 쪽**: 10레벨 단위 칸 10개(받음 · 달성 · 잠김). 내용이 정해지지 않아 `보상 내용 준비 중`으로 표시만 합니다.

### 초기화

- 숙련도 하나에서 고른 기술을 모두 지웁니다. 코코넛 50개(`SkillMenu.RESET_COST`)가 들고 한 번 더 확인합니다. 고른 기술이 없으면 결제하지 않습니다.
- `menu/kokonut/SkillResets`가 메인 스레드 밖에서 **결제 → DB 저장 → 저장 실패·지울 기술 없음이면 환불** 순서로 처리합니다(순서 규칙 `SkillResetPayment`). 환불까지 실패하면 서버 로그에 SEVERE로 남깁니다.

### 스크롤과 GUI 비율 알림

- 이 화면은 높이가 342px라 GUI 비율이 크면 화면보다 깁니다. 그대로 다이얼로그 스크롤로 내려 보는 화면이므로 **"화면이 작아요" 알림을 띄우지 않습니다**(`CoreMenuBuilder.noScreenWarning()` → `CoreMenu.showsScreenWarning()`, `MenuRenderer.renderContent`에서 플레이어 설정 "GUI 비율 알림"보다 먼저 봅니다). 다른 화면은 지금처럼 플레이어 설정을 따릅니다.
- 공통 마우스 올림 테두리(`HoverFrame`)도 끕니다(`noHoverFrame()`). 셰이더가 스크롤하지 않은 다이얼로그 자리에 테두리를 그리므로, 내린 상태에서는 엉뚱한 곳에 그려지기 때문입니다. 이름 툴팁은 그대로 나옵니다.
- 메뉴 높이 한도(`CoreMenuBuilder.MAX_HEIGHT` 480) 안에 맞췄습니다.

## 기술 내용을 정했을 때

기술 이름·설명·효과·아이콘은 모두 자리만 있습니다. `SkillCatalog`에 내용을 넣고 Core `plugins/Kokonut-Core/skills.yml`의 `choices-open`을 `true`로 바꾸면 고를 수 있습니다. 고른 기술의 게임 내 효과는 따로 구현해야 합니다.

## 그림

- `skin/tall_*`: 바탕(`tools/skin_art.py`). 타일 경계(y 198)를 넘는 그림은 다음 타일에 덮이므로 넘기지 않습니다.
- `skill/ui/node_*`·`ring`·`hub`: 36px 기술 칸. `edge_<on|off>_<l|r>120`은 50레벨, `_60`은 100레벨 연결선입니다.
- `skill/icon/<아이템>`: 32px 아이콘(`tools/dex_vanilla.txt`). 새 아이콘을 쓰려면 여기에 더합니다(`SkillMenuTest.everyGlyphIsBundled`가 빠진 것을 잡습니다).
- 미리보기: `tools/MenuPreview.java ... skill`.

## 아직 확인하지 않은 것

실제 클라이언트에서의 스크롤과 표시, 서버 이동 뒤의 값은 게임에서 확인하지 않았습니다(테스트와 미리보기만 확인).
