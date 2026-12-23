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
CoreUi creates `plugins/CoreUi/Pack/CoreUi.zip` and installs the bundled
`plugins/CoreUi/Glyphs/example-arrow.png` without overwriting an existing file.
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

CoreUi generates `plugins/CoreUi/Pack/CoreUi.zip` asynchronously on startup. The built-in pack sources are included in the plugin JAR from `src/main/resources/resource-pack`.

| Command | Permission | Description |
| :--- | :--- | :--- |
| `/coreui` or `/coreui demo [light\|dark]` | `coreui.demo` | Open the built-in reference menu in-game. |
| `/coreui reload` | `coreui.reload` | Rebuild the pack and reload custom glyphs. |

The permission defaults to operators. Reloading is also available from the console.

The ZIP contains shared assets and shader overlays for `1.21.11`, `26.1.x`, `26.2.x` and `26.3`. Minecraft selects the matching overlay from one ZIP. Check rendering in-game on each version you deploy.

## Main Menu (`/메인메뉴`)

`org.crebs.coreui.menu.kokonut.MainMenu`: no window. A bar of nine cells (icon + name) along the bottom of the canvas
(480×292 GUI px): 이동 · 도감 · 숙련도 · 꾸미기 · 퀘스트 · 우편함 · 장비 · 펫 · 설정. Above it the face, equipped title and nickname
on the left and the links (`links.<id>` in config.yml) on the right; at the top the title, the 마을 tab, the balances and
the close button. Permission `coreui.mainmenu` (operators while it is a prototype). `/메뉴` stays Kokonut-Core's utility menu.

- The cell under the pointer lights up: its tooltip is the glyph `menu/bar/hover_<id>`, which the text shader puts over
  the cell (`HoverFrame.GlyphHover`). Links, 마을 and the close button use the shared hover frame.
- 우편함 shows a red badge with `MailboxService.unclaimedCount` (memory only, may lag up to Kokonut-Mail's 20 s poll;
  hidden when unknown). Balances come from Core's `CurrencyUtil.snapshot` and are left out while it loads.
- Images: `py -I -X utf8 tools/main_menu_art.py <client jar>` writes `bundled-glyphs/menu/bar/*` and their entries in
  `bundled-glyphs.yml` (rerun after an icon changes and after `tools/dex_glyphs.py`). Icons: `menu/icon/<name>_32`,
  vanilla experience bottle, netherite chestplate and wolf spawn egg, coins from `Kokonut_HUD/art/icons`.
- Previews: `docs/main-preview-*.png` (`tools/MenuPreview.java ... main`, `-Dbackdrop=<png>` puts a game picture behind).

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

With Kokonut-Mail installed, CoreUi registers a `MailboxView` on startup, so `/우편함`, the main menu and Core's
utility menu open `MailMenu` (book layout) instead of the chest GUI. Kokonut-Mail keeps the data, claiming and the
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
It currently shows **sample data** (`DexCatalog.SAMPLE`, minerals only), so `coreui.dex` defaults to operators.

- Code: `org.crebs.coreui.menu.dex.ItemDexMenu` (layout, clicks) and `DexCatalog` (data records + sample).
- UI images (book, slots, buttons, tabs, bookmarks): placeholder PNGs in `src/main/resources/bundled-glyphs/dex`,
  generated by `py -3 tools/dex_glyphs.py` together with their ascents in `bundled-glyphs.yml`.
  On startup they are copied to `plugins/CoreUi/Glyphs/dex/` **only when missing**, so edited files are kept.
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

## Custom Glyphs

1. Add a PNG to `plugins/CoreUi/Glyphs`, such as `heart.png` or `icons/coin.png`.
2. Run `/coreui reload` and wait for the rebuild to finish.
3. Update your hosted resource pack and have players load it.

Glyph IDs are relative paths without `.png`: `heart` and `icons/coin`. Use lowercase letters, numbers, underscores and hyphens. Each glyph has its own font, keeping IDs stable when other images are added or removed.

Optional settings in `plugins/CoreUi/glyphs.yml` control display height and baseline alignment. Width scales proportionally. Defaults use the image height for both values.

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
