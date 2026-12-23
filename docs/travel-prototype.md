# 서버 이동 화면 (`/coreui travel`)

서버를 종류별(서버 · 거주 · 야생) 세 칸에 카드로 모두 보여 주고, 카드를 누르면 바로 그 서버로 옮겨 주는 화면입니다. 도착 지점은 없고 **서버만 옮깁니다**(도착 위치는 그 서버가 정함). 메인 메뉴의 **이동** 버튼에서도 열립니다.

서버 상태(켜짐·꺼짐, 접속 인원, 최대 인원)와 실제 이동은 **Velocity → Core → UI**로 연결되어 있습니다.

| 프록시에 spawn·home1만 있을 때 | 모든 서버가 열렸을 때 (예시 인원) |
| :---: | :---: |
| ![](travel-preview-current.png) | ![](travel-preview-busy.png) |

## 여는 방법

- 메인 메뉴(`/메인메뉴`, Shift+F)의 **이동** 버튼
- `/coreui travel` — 지금은 권한 `coreui.demo`(OP). 메인 메뉴도 `coreui.mainmenu`(OP)라서, 일반 플레이어에게 열려면 권한을 풀어야 합니다.

## 화면 (`menu/travel/TravelMenu`)

- **칸 3개**: 위에 아이콘·이름·접속 인원 합계(서버 = 나침반, 거주 = 참나무 문, 야생 = 참나무 묘목), 아래에 그 종류의 서버 카드. 종류마다 5개까지 한 화면에 나오고, 더 많으면 아래에 쪽 넘김이 생깁니다.
- **카드**: 이름, 접속 인원(`7/100`), 상태 점과 글자, 인원 막대(테두리 안 58px, 4등분 눈금, 상태와 같은 색). 누르면 바로 이동합니다. 마우스를 올리면 설명이 나옵니다.
  - 상태: `원활`(초록) · `혼잡`(노랑, 최대 인원의 80% 이상) · `포화`(빨강, 최대 인원) · `점검 중`(회색, 서버 꺼짐) · `준비 중`(회색, 프록시에 아직 등록 안 됨) · `확인 중`(회색, 아직 프록시 보고 없음).
  - 지금 있는 서버는 파란 카드에 `현재 위치`로 나오고 눌리지 않습니다.
  - 포화·점검 중·준비 중인 서버는 흐리게 나오고 눌리지 않습니다. 이유는 마우스를 올리면 나옵니다.

## 서버 목록 (`menu/travel/TravelCatalog.CATEGORIES`)

어느 서버가 어느 분류인지, 표시 이름과 설명은 코드에 고정되어 있습니다. **서버 id는 velocity.toml의 서버 이름과 같아야 합니다.**

| 분류 | 서버 id | 표시 이름 |
| --- | --- | --- |
| 서버 | `lobby` | 로비 |
| 서버 | `spawn` | 스폰 |
| 거주 | `home1` ~ `home5` | 거주 1채널 ~ 5채널 |
| 야생 | `wild1` ~ `wild4` | 야생 1채널 ~ 4채널 |

지금 프록시에는 `spawn`, `home1`만 있으므로 나머지 9개는 `준비 중`으로 나옵니다. Velocity에 등록하면 코드 수정 없이 바로 이동할 수 있게 됩니다.

## 동작 구조

```
Kokonut-velocity  network/ServerDirectory
  5초마다: 모든 서버 ping(켜짐·최대 인원) + 프록시가 센 접속 인원
  → kokonut:bridge "servers" 메시지로 플레이어가 있는 각 서버에 전송 (받는 서버의 이름 포함)
  ← kokonut:bridge "travel" 메시지(플레이어 UUID, 서버)를 받으면 그 플레이어를 이동,
    실패하면 Core 채팅으로 한국어 안내 (서버 없음, 이미 그 서버, 서버 꺼짐 등)

Kokonut-Core  network/NetworkDirectory  (Bukkit 서비스 api/network/NetworkServers)
  "servers" 메시지를 받아 목록·내 서버 이름을 메모리에 보관 (DB 없음, 조회는 막히지 않음)
  travel(player, server) → "travel" 메시지 전송

Kokonut_UI  menu/kokonut/NetworkBridge → menu/travel/TravelMenu
  화면을 그릴 때 Core 서비스에서 목록을 읽고, 카드를 누르면 travel 호출
```

- 메시지 형식은 Velocity `ServerDirectory`와 Core `NetworkDirectory`에 적혀 있고, 양쪽 테스트(`ServerDirectoryTest`, `NetworkDirectoryTest`)가 같은 형식을 확인합니다.
- 최대 인원은 각 백엔드 서버의 `server.properties` `max-players`(ping 응답 값)입니다.
- Core나 Velocity가 이전 버전이면 화면은 모든 서버를 `확인 중`으로 보여 주고, 이동은 "서버 이동 기능을 쓸 수 없어요" 또는 아무 반응이 없습니다.

## 배포할 것

- Velocity: `Kokonut-velocity-cbt-1.0-all.jar` → 프록시 plugins (프록시 재시작)
- Core: `Kokonut-Core-cbt-1.0-all.jar` → 모든 백엔드 서버(spawn, home1)
- UI: `Kokonut_UI-cbt-1.0.jar` → 모든 백엔드 서버 + 리소스 팩 다시 만들기

세 JAR 모두 `core/plugin/`에 모여 있습니다.

## 남은 것 / 정할 것

- 일반 플레이어 권한 열기(`coreui.mainmenu`, `/coreui travel`).
- 이동 대기 시간·전투 중 이동 제한 같은 규칙은 없습니다.
- 서버 목록은 플레이어가 있는 서버에만 전달됩니다(플러그인 메시지는 플레이어 연결로만 오가므로). 서버에 들어온 직후 몇 초는 `확인 중`일 수 있습니다.

## 그림

- `tools/skin_art.py`의 `travel()` — 카드 `travel/card`·`card_on`(현재 위치)·`card_off`(못 들어가는 서버), 칸 제목 밑줄 `travel/line`, 인원 막대 `travel/gauge`(테두리)·`fill_<smooth|busy|full>_<1~32>`(채움 조각)·`end_*`(밝은 끝)·`marks`(눈금). 상태 점은 `skin/dot_*`.
- 막대와 카드는 한 가지 높이(`offsets`)만 폰트에 넣습니다. 카드 위치(`CARD_Y`·`CARD_STEP`)를 9의 배수가 아닌 만큼 옮기면 `offsets`도 함께 바꿔야 합니다(테스트가 확인).

미리보기: `java -cp "build/classes/java/main;build/resources/main;<컴파일 클래스패스>" tools/MenuPreview.java "%APPDATA%/.minecraft/versions/26.3/26.3.jar" docs/shop-preview travel`
