<div align="center">

# Kokonut_UI

플러그인 ID와 JAR 기본 이름은 `Kokonut_UI`입니다. 작성자·설명·사이트는 Core와 같은 `pingpong`·`에고버스 플러그인`·`https://wiki.egoverse.kr`로 통일했습니다. `CoreUi`는 `provides` 호환 별칭으로 유지하며 기존 Java API·명령·권한·팩 이름 `CoreUi.zip`은 유지합니다.

첫 로드 시 `plugins/CoreUi` 데이터를 `plugins/Kokonut_UI`로 이전하며, 두 폴더에 모두 자료가 있으면 덮어쓰지 않고 오류를 알립니다. 교체할 때 기존 `CoreUi-*.jar`와 새 JAR를 함께 설치하지 마세요.

**An Ore UI-style menu library for Paper plugins.**

Create menus with buttons, toggles, sliders, dropdowns and custom images using a Java builder API.

[![Features](https://img.shields.io/badge/Navigation-Features-007ACC?style=for-the-badge)](#features)
[![Requirements](https://img.shields.io/badge/Navigation-Requirements-007ACC?style=for-the-badge)](#requirements)
[![Example](https://img.shields.io/badge/Navigation-Example-007ACC?style=for-the-badge)](#example)
[![Custom Glyphs](https://img.shields.io/badge/Navigation-Custom_Glyphs-007ACC?style=for-the-badge)](#custom-glyphs)
[![Credits](https://img.shields.io/badge/Navigation-Credits-007ACC?style=for-the-badge)](#credits)

</div>

---

## Features

| Feature | Description |
| :--- | :--- |
| **Menus** | Build menus with positioned elements and click callbacks. |
| **Controls** | Add buttons, checkboxes, toggles, sliders and dropdowns. |
| **Themes** | Use light and dark themes with Adventure components and MiniMessage colours. |
| **Custom glyphs** | Display your own PNG images in menus, chat and action bars. |
| **Resource pack** | Generate a ZIP containing fonts, textures, shaders and custom glyphs. |
| **Version overlays** | Include shaders targeting Minecraft 1.21.11 through 26.3 in one pack. |
| **Menu values** | Remember control values during the server session and reset them through the builder. |

## Requirements

| Dependency | Version |
| :--- | :--- |
| Paper | **26.3** |
| Java | **25+** |

---

## Example

### Built-in demo

Install this build on Paper 26.3 with Java 25 or newer, then restart the server.
CoreUi creates `plugins/Kokonut_UI/Pack/CoreUi.zip` and installs the bundled
`plugins/Kokonut_UI/Glyphs/example-arrow.png` without overwriting an existing file.
An empty installation therefore includes one example image glyph as well as the built-in UI assets.

1. Copy the generated `CoreUi.zip` into your Minecraft client's `resourcepacks` folder and enable it. For other players, distribute the pack through your server's resource-pack hosting.
2. Run `/coreui demo` (or `/coreui`) as an operator in-game.
3. Try the toggle, checkbox, slider, theme dropdown, reset button and click button.

Use `/coreui demo light` or `/coreui demo dark` to select the starting theme.
The permission is `coreui.demo` (default: operators). The demo starts with default values each time it is opened.
If you rebuild the pack, update the client's ZIP as well.

<img width="1333" height="872" alt="CoreUi menu example" src="https://github.com/user-attachments/assets/2924085e-00d4-43c9-b841-392f04737c4b" />

<details>
<summary><strong>View example</strong></summary>

```java
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.style.ThemeColour;

public void openSettings(Player player) {
    CoreUi coreUi = JavaPlugin.getPlugin(CoreUi.class);
    CoreMenu menu = CoreMenu.builder("myplugin-settings")
        .title("Settings")
        .header()
        .theme(ThemeColour.DARK)
        .rememberValues()
        .size(300, 180)
        .label("heading", "<gold>Your settings</gold>")
            .position(10, 12)
            .add()
        .toggle("notifications")
            .position(9, 30)
            .label("Notifications")
            .description("Receive server announcements")
            .initialValue(true)
            .onChange((p, enabled) -> p.sendMessage("Notifications: " + enabled))
            .add()
        .slider("volume")
            .position(9, 72)
            .label("Volume")
            .range(0, 100)
            .step(1)
            .initialValue(50)
            .onChange((p, value) -> p.sendMessage("Volume: " + value))
            .add()
        .button("reset")
            .compact()
            .position(9, 130)
            .label("Reset to defaults")
            .resetValues("notifications", "volume")
            .add()
        .build();
    coreUi.open(player, menu);
}
```

</details>

## Usage

Install the CoreUi plugin JAR in your server's `plugins` folder. Depend on its API from your own plugin without bundling CoreUi into your JAR.

### Gradle

Add this to your plugin's `build.gradle.kts`.

```kotlin
repositories {
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("com.github.CrebsTheCoder:CoreUi:1.0.0") {
        isTransitive = false
    }
}
```

Keep your plugin's existing Paper API dependency. CoreUi uses Adventure from Paper.

### Maven

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>com.github.CrebsTheCoder</groupId>
        <artifactId>CoreUi</artifactId>
        <version>1.0.0</version>
        <scope>provided</scope>
        <exclusions>
            <exclusion>
                <groupId>*</groupId>
                <artifactId>*</artifactId>
            </exclusion>
        </exclusions>
    </dependency>
</dependencies>
```

## Resource Pack

CoreUi generates `plugins/Kokonut_UI/Pack/CoreUi.zip` asynchronously on startup. The built-in pack sources are included in the plugin JAR from `src/main/resources/resource-pack`.

| Command | Permission | Description |
| :--- | :--- | :--- |
| `/coreui` or `/coreui demo [light\|dark]` | `coreui.demo` | Open the built-in reference menu in-game. |
| `/coreui reload` | `coreui.reload` | Rebuild the pack and reload custom glyphs. |

The permission defaults to operators. Reloading is also available from the console.

The ZIP contains shared assets and shader overlays for `1.21.11`, `26.1.x`, `26.2.x` and `26.3`. Minecraft selects the matching overlay from one ZIP. Check rendering in-game on each version you deploy.

## 화면 목록

에고버스 화면은 모두 이 플러그인이 그립니다. 규칙과 저장은 대부분 다른 모듈이 맡고, 여기서는 보여 주고 누른 것을 넘깁니다.
권한이 `coreui.demo`인 `/coreui` 하위 명령은 기본 OP 전용이고, 플레이어에게는 메뉴·NPC·Nexo 가구가 열어 줍니다.

| 화면 | 여는 방법 | 코드 (`org.crebs.coreui.menu`) | 규칙·데이터 | 문서 |
| :--- | :--- | :--- | :--- | :--- |
| 메인 메뉴 | `/메뉴`, `/메인메뉴`, Shift+F | `kokonut/MainMenu` | | 아래 절 |
| 설정 | 메인 메뉴 → 설정 | `kokonut/SettingsMenu`, `kokonut/PlayerSettings` | DB `<접두사>ui_settings` | 아래 절 |
| 도감 | `/도감` | `dex/ItemDexMenu` | 샘플 데이터 | 아래 절 |
| 칭호·색 닉네임·데미지 스킨·잔상 | 메인 메뉴 → 꾸미기, `/칭호`, `/별명색` | `kokonut/{TitleMenu,ColorNickMenu,DamageSkinMenu,AfterimageMenu}` | Core, Kokonut_Damage, Kokonut_Model | 아래 절 |
| 닉네임 변경 | `/닉네임` | `kokonut/NicknameMenu` | Core `NicknameRules` | `docs/nickname-preview-*.png` |
| 우편함 | `/우편함` | `kokonut/MailMenu` | Kokonut-Mail | 아래 절 |
| 펫, 자동 줍기 | `/펫` | `kokonut/{PetMenu,PetPickupMenu}` | Kokonut_Pets | 아래 절 |
| 서버 이동 | 메인 메뉴 → 이동, `/coreui travel` | `travel/` | Velocity → Core | `docs/travel-prototype.md` |
| 마을(기금·테크 포함) | `/마을`, 메인 메뉴 마을 탭 | `village/` | Core `village/` | `docs/village-prototype.md` |
| 파티 | 메인 메뉴 파티 탭, `/파티` | `party/PartyMenu` | Core `Parties` | 아래 절 |
| 숙련도 | 메인 메뉴 → 숙련도, `/coreui skill` | `skill/` | Core `skill/` | `docs/skill-prototype.md` |
| 퀘스트 일지, NPC 의뢰 | 메인 메뉴 → 퀘스트, `/coreui quest` | `quest/` | Core `QuestService` | `docs/quest-prototype.md` |
| 상점 | NPC, `/coreui shop <id>` | `shop/`, `kokonut/ShopTrades` | `shops.yml` | `docs/shop-prototype.md` |
| 판매 상자 | Nexo 블록 `sell_box` 우클릭 | `shipping/` | `shops.yml` 시세표 | `docs/shipping-prototype.md` |
| 무역 | NPC 마르코, `/coreui trade` | `trade/` | Kokonut_Contents `trade/` | `docs/trade-prototype.md` |
| 내 가축, 가축 관리, 수집기 대상 | `/가축`, 등록 가축·수집기에 빈손 Shift+우클릭 | `livestock/LivestockMenu` | Kokonut_Contents `livestock/` | 아래 절 |
| 대장간(강화·돌파·마력 핵) | NPC, `/coreui smithy` | `smithy/` | Kokonut-Enchants `upgrade/` | 아래 절 |
| 웨이스톤 | Nexo 가구 `decor_waystone` 우클릭 | `waystone/` | 이 플러그인 `waystones.yml` | 아래 절 |
| 감정표현 휠, 칸 편집 | `/감정표현`, `/감정표현 편집`, G 키 | `emote/` | Kokonut_Model, DB `<접두사>emote_slots` | 아래 절 |
| 가구 제작대 | Nexo 가구 `tmf_worktable` 우클릭, `/coreui furniture` | `furniture/` | | `docs/furniture-prototype.md` |
| 보석 세공(프로토타입) | `/coreui gem` | `gem/` | 연결 안 됨 | `docs/gem-prototype.md` |

## Main Menu (`/메인메뉴`)

`org.crebs.coreui.menu.kokonut.MainMenu`: no window. A bar of nine cells (icon + name) along the bottom of the canvas
(480×292 GUI px): 이동 · 도감 · 숙련도 · 꾸미기 · 퀘스트 · 우편함 · 장비 · 펫 · 설정. Above it the face, equipped title and nickname
on the left and the links (`links.<id>` in config.yml) on the right; at the top the tabs 메인 메뉴 · 마을 · 파티, the balances and
the close button. `/메인메뉴` needs `coreui.mainmenu` (operators by default). Core's `/메뉴` (`/ego`) and Shift+F open the
same screen through the `MainMenuView` this plugin registers.

- The cell under the pointer lights up: its tooltip is the glyph `menu/bar/hover_<id>`, which the text shader puts over
  the cell (`HoverFrame.GlyphHover`). Links, the tabs and the close button use the shared hover frame.
- 우편함 shows a red badge with `MailboxService.unclaimedCount` (memory only, may lag up to Kokonut-Mail's 20 s poll;
  hidden when unknown). Balances come from Core's `CurrencyUtil.snapshot` and are left out while it loads.
- Images: `py -I -X utf8 tools/main_menu_art.py <client jar>` writes `bundled-glyphs/menu/bar/*` and their entries in
  `bundled-glyphs.yml` (rerun after an icon changes and after `tools/dex_glyphs.py`). Icons: `menu/icon/<name>_32`,
  vanilla experience bottle, netherite chestplate and wolf spawn egg, coins from `Kokonut_HUD/art/icons`.
- Previews: `docs/main-preview-*.png` (`tools/MenuPreview.java ... main`, `-Dbackdrop=<png>` puts a game picture behind).

## 파티 (메인 메뉴 파티 탭, `/파티`)

`menu/party/PartyMenu`는 Core `Parties.overview`를 받아 그리고, 버튼은 같은 서비스를 부릅니다. 파티 규칙은 Core에만 있습니다.

| 상태 | 화면 |
| :--- | :--- |
| 파티 없음 | 파티 만들기, 받은 초대(수락·거절) |
| 파티장 | 구성원, 50블록 안 플레이어 초대, 파티 채팅, 해산 |
| 파티원 | 구성원, 파티 채팅, 탈퇴 |

- 메인 메뉴·마을·파티 화면은 왼쪽 위에 같은 탭을 같은 자리에 둡니다(`MainMenu.tabs`). 메인 메뉴 화면이 더 넓어서 `MainMenu.TABS_X`가 그 차이를 더합니다.
- 인원은 `3/4`처럼 표시합니다. 4명이 차면 초대 버튼과 수락 버튼을 누를 수 없습니다.
- 탈퇴와 해산은 한 번 더 확인합니다. 파티장이 나가면 파티가 해산되므로 파티장에게는 해산만 있습니다.
- 목록은 열 때와 `새로고침`을 누를 때 읽습니다. 거리는 초대를 누를 때 Core가 다시 확인합니다.
- 미리보기: `tools/MenuPreview.java ... party`.

## 설정 (메인 메뉴 → 설정)

플레이어마다 켜고 끄는 항목입니다. 줄을 누르면 바로 바뀌고, 접속한 서버와 상관없이 같습니다(MySQL `<접두사>ui_settings`).

| 구역 | 항목 | 확인하는 곳 |
| :--- | :--- | :--- |
| 표시 | 판매가 표시 | `SellPriceLore` |
| 표시 | GUI 비율 알림 | `MenuRenderer.screenWarning` |
| 표시 | 몹 체력바, 플레이어 체력바 | Kokonut_Hpbar |
| 효과 | 숙련도 HUD 표시 | Kokonut_HUD `skill_hud` |
| 효과 | 숙련도 경험치 소리 | Core `CoreSkillService` |
| 효과 | 도약 애니메이션 | Kokonut-Enchants `LeapListener` |
| 효과 | 스킬 HUD 표시(도약·자르반·다중 투척) | Kokonut_HUD |

- 작업 블록 시각 효과는 Kokonut_Interaction의 설정이고, `자세히`에서 항목별로 바꿉니다.
- 항목은 `PlayerSettings.Setting`에 추가합니다. `key`는 저장에 쓰므로 바꾸지 않습니다. 다른 플러그인은 꺼져 있을 때 달리는 메타데이터(`offMetadata`)를 `player.hasMetadata(...)`로 확인합니다.
- 체력바는 2026-12-27에 몹과 플레이어로 나눴습니다. 나누기 전에 끈 값은 두 항목이 모두 이어받습니다.

## 대장간 (`/coreui smithy [플레이어]`)

창 없이 게임 화면 위에 그립니다. 가운데 장비를 단계 고리가 두르고, 왼쪽은 확률, 오른쪽은 비용과 버튼, 아래는 핫바와 장인의 기운(경험치 막대)입니다.

- 규칙과 실제 처리는 Kokonut-Enchants(`SmithyService`)가 합니다. 잔액은 Core의 표시용 값이라 안내에만 씁니다.
- 장비가 파괴된 뒤에는 다른 장비를 자동으로 고르지 않습니다. 이어서 누른 클릭이 다른 장비를 강화하지 않게 하기 위해서입니다.
- 결과는 망치 연출(`SmithyFx`)로 보여 줍니다. 서버는 화면을 세 번만 보내고 움직임은 글자 셰이더가 재생합니다. 시간 상수는 셰이더와 같아야 하고 테스트가 비교합니다.
- 그림: `tools/smithy_art.py`. 미리보기: `docs/smithy-preview-*.png`. 배치 검사: `SmithyLayoutTest`.

## 웨이스톤 (`decor_waystone`)

활성화한 웨이스톤의 목록에서 하나를 고르고 `이동`을 누르면 실버를 내고 옮겨 갑니다. 주인과 오피에게는 `설정`(이름, 공개 범위, 허용 목록)이 보입니다.

- 요금은 `config.yml`의 `waystone`입니다. 기본값은 같은 월드 100칸마다 100실버, 다른 월드 1,000실버이고 `free-servers`(기본 `spawn`)에서는 무료입니다.
- 웨이스톤 목록은 서버마다 `plugins/Kokonut_UI/waystones.yml`에 저장합니다.
- 패널: `tools/waystone_art.py`(가축 화면도 같은 패널). 미리보기: `docs/waystone-preview-*.png`.

## 메뉴 홀로그램 (`menu/hologram/`)

메뉴나 상자·제작대 같은 창을 쓰는 사람 앞에 작은 판이 떠서 주변 사람에게만 보입니다. 누른 자리는 오른손으로 짚고 하얗게 반짝입니다.

- E 인벤토리는 서버에 신호가 오지 않아 뜨지 않습니다.
- 바닐라 창은 닫는 즉시 사라집니다. 다이얼로그를 ESC로 닫으면 서버가 모르므로 이동 키, 시선, 손 휘두르기 같은 행동이 오는 순간 사라집니다. 가만히 서 있으면 남아 있을 수 있습니다.
- 탈것·활공·수영·공중·웅크리기 중이거나 연주·감정표현 중이면 판만 뜨고 손 모션은 없습니다. 관전·투명 상태에서는 뜨지 않습니다.
- 손 모션은 `kokonut-model/ui_user.bbmodel`을 서버 `plugins/Kokonut_Model/players/`에 넣고 `/모델 리로드` 해야 나옵니다. 없으면 판만 뜹니다.
- 설정: `config.yml`의 `ui-hologram` (`enabled`, `hand`, `view-blocks`). 바꾼 뒤에는 서버를 다시 시작합니다.
- 판 그림과 짚는 자리: `tools/hologram_art.py` (모아 보기 `docs/hologram-panels.png`). 손 모델: `tools/hologram_model.py <Kokonut_Music 폴더>`. 새 메뉴의 판은 `HologramPanels.MENUS`에 추가합니다.

## 감정표현 (`/감정표현`, G 키)

8칸 휠에서 고르면 Kokonut_Model의 플레이어 모델 애니메이션을 재생합니다. 빈 칸이나 가운데 `편집`을 누르면 칸을 바꿀 수 있습니다. 권한은 `coreui.emote`(기본 OP)입니다.

- 칸은 플레이어마다 DB `<접두사>emote_slots`에 저장합니다. G 키 휠은 접속할 때 만들어 보내므로 바꾼 칸은 재접속하거나 서버를 옮긴 뒤 G 키에 반영됩니다.
- 목록은 JAR의 `emotes.yml`이고, 그림과 목록은 `tools/emote_art.py`로 만듭니다.

## 가축 (`/가축`)

Kokonut-Contents가 `LivestockView`로 여는 화면 셋입니다. 규칙은 모두 Contents에 있습니다.

- 가축 관리: 호감도, 오늘 쓰다듬었는지, 기다리는 생산품. 주인에게는 주민 수확 허용과 등록 해제가 있습니다.
- 자동 수집기 대상 고르기.
- 내 가축 목록(`/가축`): 등록한 가축 전부를 보기만 합니다.
- 미리보기: `docs/livestock-preview-*.png`.

## Titles and Nickname Colors (`/칭호`, `/별명색`)

With Kokonut-Core installed, CoreUi registers a `TitleView` and a `ColorNickView`, so `/칭호` opens `TitleMenu` and
`/별명색` opens `ColorNickMenu` (same book) instead of Core's chest GUIs. Core keeps ownership, saving and the
chat messages (`TitleCatalog`, `ColorNickCatalog`); Core's chest GUI is the fallback while the glyphs are not loaded.

- 칭호, 색 닉네임, 데미지 스킨 and 잔상 share one layout (`DressingRoom`): the list on the left, on the right the player's own
  3D character (skin and slim/wide arms), drawn by the text shader from the head glyph. A missing plugin hides its title.
- Dark colours get a light edge: eight copies of the text in `0xB4C0C0`+n, moved by the text shader (`coreRim`). The 테두리
  button, shown only while the name is dark, turns it off for that player until the server restarts.
- The colour list is Core's `NickColor.ALL` in its own order: one family per row, pale to deep, 100 on the page.
- Titles are searched by name or initials.
- Tests: `ColorNickMenuTest`, `DressingRoomTest`. Pictures with the character: `tools/SmithyFxPreview.java wear`.

| 칭호 | 색 닉네임 |
| :---: | :---: |
| ![](docs/colornick-preview-titles.png) | ![](docs/colornick-preview-list.png) |

## Pets (`/펫`)

`PetMenu` shows each pet's own model: its face in the list, the whole pet moving in its idle animation on the stage.

- `pack/PetGlyphs` reads `plugins/Kokonut_Pets/Pets/**.yml` and `plugins/Kokonut_Model/models/**.bbmodel` whenever the pack is
  generated and packs boxes, movement and texture into one picture per pet (`pet/model/<id>`, `pet/icon/<id>`), which the text shader
  draws. After adding or changing a pet or its model run `/coreui reload`. A pet without a readable model keeps its spawn egg.
- The models are purchased assets: the pictures exist only in the server's pack, never in this repository.
- Tests: `PetGlyphsTest` (also compares the constants with the shader), `PetMenuTest`. All pets on one sheet:
  `tools/SmithyFxPreview.java pets`.

## Mailbox (`/우편함`)

With Kokonut-Mail installed, CoreUi registers a `MailboxView` on startup, so `/우편함` and the main menu
open `MailMenu` (book layout) instead of the chest GUI. Kokonut-Mail keeps the data, claiming and the
coupon editor; it falls back to its chest GUI when this view cannot open (glyphs not loaded, older plugin).

- Left page: 7 mails per page (oldest first), icon = first attachment (bundle icon for bundles), sender/date, red
  "처리 중" while a claim is locked; 모두 받기. Right page: details and attachments (8×4 per page) with stack sizes.
- Item names are never drawn: hovering a mail or an attachment shows the item's own tooltip (`HotspotBuilder.hover`).
- Item icons come from `bundled-vanilla-items.yml` (`item/<vanilla id>`, 16 px, one per vanilla item), generated by
  `java tools/VanillaItemIcons.java "%APPDATA%/.minecraft/versions/26.3/26.3.jar" src/main/resources/bundled-vanilla-items.yml`.
  To stay light each icon only has the font for text-line offset 2, so draw them where `y % 9 == 2`
  (`Glyph.supportsOffset`). Custom items (Nexo etc.) show their base material's icon; animated or model-only items
  show `menu/ui/unknown_item`. Some block items use a representative face (a chest shows planks).

## Item Dex (`/도감`)

A book-style item collection menu on one wide page with three columns: categories (progress %, next overall reward),
the selected item (picture, name, where / how / price, 최근 등록), and the grid (search by name, initials or place,
못 얻은 것만, pages) over the category's reward track. The 보상 button swaps in the reward lists.
Previews: `docs/dex-preview-*.png` (`tools/MenuPreview.java ... dex`); page art: `py tools/dex_glyphs.py item-dex`;
`ItemDexLayoutTest` checks the page seam (y 234) and text rules.
It still shows **sample data** (`DexCatalog.sample()`), so `coreui.dex` defaults to operators. The fish category lists the
real fish species (`DexFish`, `tools/dex_fish.py`), but which ones a player has registered is sample data too.

- Code: `org.crebs.coreui.menu.dex.ItemDexMenu` (layout, clicks) and `DexCatalog` (data records + sample).
- UI images (book, slots, buttons, tabs, bookmarks): placeholder PNGs in `src/main/resources/bundled-glyphs/dex`,
  generated by `py -3 tools/dex_glyphs.py` together with their ascents in `bundled-glyphs.yml`.
  On startup they are copied to `plugins/Kokonut_UI/Glyphs/dex/` **only when missing**, so edited files are kept.
  To pick up new bundled images, delete that folder and run `/coreui reload`.
- Item icons and portraits are **vanilla textures**: `dex/item/<key>` (16 px) and `dex/portrait/<key>` (64 px).
  Their fonts point at `minecraft:item/...` in the client, so no Minecraft art is shipped. The list is
  `tools/dex_vanilla.txt`; after editing it run
  `java tools/VanillaGlyphs.java "%APPDATA%/.minecraft/versions/26.3/26.3.jar" tools/dex_vanilla.txt src/main/resources/bundled-vanilla-glyphs.yml`
  (it only stores sizes and advances). A PNG with the same id in `Glyphs/` overrides the vanilla texture.
  Not-yet-obtained items are the same glyph tinted dark (`GlyphBuilder.tint`).
- Paint order: CoreUi draws text lines top to bottom, so every dex glyph hangs from the line its top sits on
  (ascent 8; shorter images are padded to 8 px). An image therefore covers only elements whose top line is
  above its own. The lower book tiles start on a line boundary (y = 153); keep content from straddling y = 153.
- The menu is 480 px wide, so it fits a 1080p screen up to GUI scale 3.
- Keep every glyph image at most 256 px wide and tall; the client draws a missing-glyph box for larger bitmaps,
  and the elements after it on the same text line shift left. Tile wide art (the book and the main menu panel are tiled).

## 저장소에 없는 그림

카지노 카드 그림(앞면과 뒷면, `local-assets.txt` 에 적힌 파일)은 출처를 확인하지 못해 이 저장소에 넣지 않습니다.

- 그림을 가진 사람은 `local-assets.txt` 의 경로 그대로(`bundled-glyphs/casino/...`) 한 폴더에 두고, Gradle 설정 `localAssetsDir` 로 그 폴더를 알려 줍니다: `gradlew build -PlocalAssetsDir=<폴더>`. 적지 않으면 이 프로젝트 두 단계 위의 `local-assets/kokonut_ui` 를 봅니다. `src/main/resources/bundled-glyphs/casino/` 에 바로 두어도 되고, git 은 무시합니다.
- 그림이 없어도 컴파일과 테스트는 됩니다. 빠진 이름을 경고로 알리고, JAR 를 `../plugin` 에 모으지 않습니다.
- 서버에 넣을 JAR 는 `-PrequireLocalAssets` 를 붙여 만듭니다. 그림이 하나라도 빠지면 실패합니다.

## Custom Glyphs

1. Add a PNG to `plugins/Kokonut_UI/Glyphs`, such as `heart.png` or `icons/coin.png`.
2. Run `/coreui reload` and wait for the rebuild to finish.
3. Update your hosted resource pack and have players load it.

Glyph IDs are relative paths without `.png`: `heart` and `icons/coin`. Use lowercase letters, numbers, underscores and hyphens. Each glyph has its own font, keeping IDs stable when other images are added or removed.

Optional settings in `plugins/Kokonut_UI/glyphs.yml` control display height and baseline alignment. Width scales proportionally. Defaults use the image height for both values.

```yaml
glyphs:
  heart:
    height: 16
    ascent: 12
```

Height must be between `1` and `256`. Ascent must be between `-256` and the configured height.

<details>
<summary><strong>View example</strong> · Display a custom glyph</summary>

After pack generation has finished, look up the glyph and use its Adventure component:

```java
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;

public void showHeart(Player player) {
    CoreUi coreUi = JavaPlugin.getPlugin(CoreUi.class);
    if (!coreUi.getGlyphs().all().containsKey("heart")) return;
    Glyph heart = coreUi.getGlyphs().get("heart");
    player.sendMessage(Component.text("Health: ").append(heart.component()));
    player.sendActionBar(heart.component());
}
```

To place it in a menu, use the glyph builder before calling `build()`:

```java
builder.glyph("health-icon", heart)
    .position(20, 40)
    .add();
```

Coordinates specify the top-left corner. The element uses the dimensions configured for that glyph.

</details>

`coreUi.getGlyphs().all()` returns the loaded glyphs. `coreUi.reloadPack()` returns a `CompletableFuture<Path>` that completes after the ZIP and registry have been updated. Failed rebuilds preserve the previous pack and registry. Reacquire glyphs and recreate menus after changing their dimensions. Schedule menu operations back onto the server thread after an asynchronous rebuild.

Use glyph elements for menu images; label measurements assume the built-in font. Custom images inside dropdown overlay text are not supported.

## Text Colours

`title`, `header`, `label`, `description` and `indicatorLabel` accept MiniMessage strings. Adventure components are also supported; `Component.text(...)` remains literal text.

```java
builder.label("heading", "<gold>Health</gold> <green>100</green>")
    .position(10, 12)
    .add();
```

Light and dark menus share one text font. Uncoloured text uses the theme's default colour. Animated dropdown overlay text currently uses its existing theme palette.

## Credits

- [Packer](https://github.com/DRAGNIL68/Packer) by **DRAGNIL68** is used to generate the resource-pack ZIP.

Shift+F와 `/메뉴`(`/ego`)는 Kokonut_UI 메인메뉴를 엽니다. 이전 편의기능 UI와 `/메뉴2`는 제거했습니다. 클라이언트 모드는 편의기능 전용 화면을 제공하지 않습니다.

우편함은 Mail의 제한된 조회 캐시를 이용하며, 우편 선택 및 첨부 페이지 이동 시 현재 목록을 재사용합니다. 화면 이동·닫기·새 요청 이후 도착한 이전 응답은 무시합니다.
