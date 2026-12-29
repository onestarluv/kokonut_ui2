package org.crebs.coreui.menu.kokonut;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import kr.gomsv.kokonutCore.api.title.TitleCatalog;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.style.ThemeColour;

import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import org.crebs.coreui.menu.MenuTasks;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * Kokonut-Core titles as a CoreUi dialog. Data, ownership and saving stay in Core's
 * {@link TitleCatalog}; this class only draws. Only load it after confirming Kokonut-Core is enabled.
 *
 * Left: search field and the owned titles; right: the player's character wearing the chosen one ({@link DressingRoom}),
 * its description and the equip buttons.
 * Search opens a small native dialog with a text field (dialog bodies cannot hold inputs that our canvas clicks
 * would send), then reopens this screen filtered by {@link TitleSearch}.
 * The title line also opens the other 꾸미기 screens: {@link ColorNickMenu}, {@link DamageSkinMenu}, {@link AfterimageMenu}.
 */
public final class TitleMenu {
    static final String ID = "kokonut-title";
    static final int WIDTH = Skin.WIDTH, HEIGHT = Skin.HEIGHT, ROWS = 8, DESC_LINES = 3;
    private static final int LEFT = DressingRoom.LEFT, RIGHT = 240, PAGE = 200, TOP = DressingRoom.TOP, SEARCH_W = 176, ROW_Y = 69, ROW_H = 22;
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    /** One owned title as drawn: tag-free name and description lines (no clicks, hovers or custom fonts). */
    record Title(long id, Component name, String plain, List<Component> lines, String description) {
        static Title of(long id, String title, String description) {
            Component name = parse(title);
            List<Component> lines = new ArrayList<>();
            String text = description == null ? "" : description.replace("\\n", "\n");
            if (!text.isBlank()) for (String line : text.split("\\R", -1)) lines.add(parse(line));
            return new Title(id, name, PLAIN.serialize(name), List.copyOf(lines),
                    String.join(" ", lines.stream().map(PLAIN::serialize).toList()));
        }
    }

    /** What one frame shows; {@code rim}: dark names have a light edge ({@link DressingRoom#rim}). {@code name} is in the player's nickname color; {@code shown} is {@code owned} after the search; {@code equipped} may be null. */
    record View(Component name, net.kyori.adventure.text.object.PlayerHeadObjectContents head, boolean ready, boolean busy,
                List<Title> owned, List<Title> shown, Long equipped, Title selected, int page, String query, boolean colorTab,
                boolean skinTab, boolean rim) {
        int pages() {
            return Math.max(1, (shown.size() + ROWS - 1) / ROWS);
        }

        Title equippedTitle() {
            return equipped == null ? null : owned.stream().filter(t -> t.id() == equipped).findFirst().orElse(null);
        }
    }

    /** Per-player screen state carried between frames. */
    private record State(String query, int page, Long selected) { }

    interface Actions {
        void select(Player p, Title title);
        void page(Player p, int page);
        void search(Player p);
        void clearSearch(Player p);
        void equip(Player p, Title title);
        void unequip(Player p);
        void colorNick(Player p);
        void damageSkin(Player p);
        /** Turns the edge of dark names on or off. */
        void rim(Player p);
        void close(Player p);
    }

    private TitleMenu() {
    }

    /**
     * {@code /칭호} and the main menu: false (Core's chest GUI) while the glyphs are not loaded.
     * {@code colorTab} opens the nickname color screen; null (no tab) when Core has no color service.
     */
    public static boolean open(CoreUi coreUi, TitleCatalog catalog, Player player, Consumer<Player> colorTab) {
        var g = coreUi.getGlyphs().all();
        if (!g.containsKey("menu/ui/field_176") || !DressingRoom.ready(g)) return false;
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1f);
        show(coreUi, catalog, colorTab, player, new State("", 0, null));
        return true;
    }

    private static void show(CoreUi coreUi, TitleCatalog catalog, Consumer<Player> colorTab, Player player, State state) {
        if (!player.isOnline()) return;
        List<Title> owned = catalog.ready(player)
                ? catalog.owned(player).stream().map(e -> Title.of(e.id(), e.title(), e.description())).toList() : List.of();
        List<Title> shown = TitleSearch.filter(owned, state.query(), t -> new TitleSearch.Target(t.plain(), t.description()));
        Long equipped = catalog.equipped(player).isPresent() ? catalog.equipped(player).getAsLong() : null;
        int pages = Math.max(1, (shown.size() + ROWS - 1) / ROWS);
        int page = Math.clamp(state.page(), 0, pages - 1);
        Title selected = pick(shown, page, state.selected(), equipped);
        View view = new View(CoreViews.coloredName(coreUi, player), MainMenu.head(player), catalog.ready(player), catalog.busy(player), owned, shown, equipped, selected, page, state.query(),
                colorTab != null,
                CoreViews.damageSkinAvailable(coreUi), DressingRoom.rim(player));
        State now = new State(state.query(), page, selected == null ? null : selected.id());
        coreUi.open(player, build(coreUi.getGlyphs().all(), view, CoreViews.afterimageTab(coreUi), new Actions() {
            public void select(Player p, Title title) { show(coreUi, catalog, colorTab, p, new State(now.query(), now.page(), title.id())); }
            public void page(Player p, int to) { show(coreUi, catalog, colorTab, p, new State(now.query(), to, null)); }
            public void search(Player p) { askQuery(coreUi, catalog, colorTab, p, now); }
            public void clearSearch(Player p) { show(coreUi, catalog, colorTab, p, new State("", 0, now.selected())); }
            public void equip(Player p, Title title) { change(coreUi, catalog, colorTab, p, now, title.id()); }
            public void unequip(Player p) { change(coreUi, catalog, colorTab, p, now, null); }
            public void colorNick(Player p) { if (colorTab != null) colorTab.accept(p); }
            public void damageSkin(Player p) { CoreViews.openDamageSkins(coreUi, p); }
            public void rim(Player p) { DressingRoom.turnRim(p); show(coreUi, catalog, colorTab, p, now); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** The kept selection if still listed, else the equipped title on this page, else the page's first row. */
    private static Title pick(List<Title> shown, int page, Long wanted, Long equipped) {
        if (wanted != null) for (Title t : shown) if (t.id() == wanted) return t;
        List<Title> rows = shown.subList(Math.min(shown.size(), page * ROWS), Math.min(shown.size(), (page + 1) * ROWS));
        if (equipped != null) for (Title t : rows) if (t.id() == equipped) return t;
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** Saves through Core (which sends the chat message), shows "처리 중" meanwhile and redraws when it finishes. */
    private static void change(CoreUi coreUi, TitleCatalog catalog, Consumer<Player> colorTab, Player player, State state, Long id) {
        if (catalog.busy(player)) return;
        catalog.equip(player, id, () -> {
            boolean done = id == null ? catalog.equipped(player).isEmpty()
                    : catalog.equipped(player).isPresent() && catalog.equipped(player).getAsLong() == id;
            if (done) player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
            else player.playSound(player, Sound.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 0.8f, 1f);
            if (stillOpen(coreUi, player)) show(coreUi, catalog, colorTab, player, state);
        });
        if (stillOpen(coreUi, player)) show(coreUi, catalog, colorTab, player, state);
    }

    /** The server nickname when set, else the Minecraft name (see {@link CoreBalance#displayName}). */
    static String displayName(Player player) {
        return CoreBalance.displayName(player);
    }

    private static boolean stillOpen(CoreUi coreUi, Player player) {
        return stillOpen(coreUi, player, ID);
    }

    static boolean stillOpen(CoreUi coreUi, Player player, String id) {
        return player.isOnline() && coreUi.getSession(player).map(s -> s.getMenu().getId().equals(id)).orElse(false);
    }

    /** Native dialog with a text field; "검색" reopens the list filtered, "취소" reopens it unchanged. */
    private static void askQuery(CoreUi coreUi, TitleCatalog catalog, Consumer<Player> colorTab, Player player, State state) {
        coreUi.removeSession(player);
        var once = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();
        ActionButton search = ActionButton.builder(Component.text("검색")).width(100)
                .action(DialogAction.customClick((response, audience) -> MenuTasks.onMain(coreUi, () -> {
                    String query = Objects.requireNonNullElse(response.getText("query"), "").strip();
                    show(coreUi, catalog, colorTab, player, new State(query, 0, null));
                }), once)).build();
        ActionButton cancel = ActionButton.builder(Component.text("취소")).width(100)
                .action(DialogAction.customClick((response, audience) -> MenuTasks.onMain(coreUi,
                        () -> show(coreUi, catalog, colorTab, player, state)), once)).build();
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("칭호 검색"))
                        .canCloseWithEscape(true).pause(false)
                        .afterAction(DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE)
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "이름 · 초성"), 240)))
                        .inputs(List.of(DialogInput.text("query", Component.text("검색어"))
                                .initial(state.query()).maxLength(32).width(200).build()))
                        .build())
                .type(DialogType.confirmation(search, cancel))));
    }

    /** The four 꾸미기 screens in the order of the title line. */
    enum Page { TITLE("칭호"), COLOR("색 닉네임"), SKIN("데미지 스킨"), AFTERIMAGE("잔상");
        final String label;
        Page(String label) { this.label = label; }
    }

    /** Field, title line and close cross of a 꾸미기 screen; a null click leaves that screen out (never the open one). */
    static void chrome(Canvas c, Page open, Consumer<Player> title, Consumer<Player> color, Consumer<Player> skin,
                       Consumer<Player> afterimage, Consumer<Player> close) {
        List<Tab> tabs = new ArrayList<>();
        List<Consumer<Player>> clicks = java.util.Arrays.asList(title, color, skin, afterimage);
        for (Page page : Page.values()) {
            if (page == open) tabs.add(Tab.open(page.label));
            else if (clicks.get(page.ordinal()) != null) tabs.add(new Tab(page.label, clicks.get(page.ordinal())));
        }
        c.chrome(close, tabs.toArray(Tab[]::new));
    }

    /** One frame; pure apart from the callbacks, so offline checks can build it with sample data. */
    static CoreMenu build(Map<String, Glyph> g, View v, Actions act) {
        return build(g, v, null, act);
    }

    /** {@code afterimageTab} opens the 잔상 screen; null = no tab. */
    static CoreMenu build(Map<String, Glyph> g, View v, Consumer<Player> afterimageTab, Actions act) {
        Canvas c = new Canvas(g, ID, "칭호");
        c.rim = v.rim();
        chrome(c, Page.TITLE, null, v.colorTab() ? act::colorNick : null, v.skinTab() ? act::damageSkin : null, afterimageTab, act::close);

        boolean searching = !v.query().isEmpty();
        c.text(searching ? "검색 결과" : "보유 칭호", LEFT, TOP, INK);
        c.right(searching ? v.shown().size() + " / " + v.owned().size() + "개" : v.owned().size() + "개", LEFT + PAGE, TOP, DIM);
        c.image("menu/ui/field_176", LEFT, 44);
        if (searching) c.fitted(v.query(), LEFT + 13, 49, SEARCH_W - 18, INK);
        else c.text("이름 · 초성으로 검색", LEFT + 13, 49, DIM);
        // Clicking the search line opens the input dialog.
        c.click(LEFT, 44, SEARCH_W, 18, act::search, null);
        if (searching) c.button("paper", 20, "x", LEFT + PAGE - 20, 43, INK, act::clearSearch);

        if (!v.ready()) c.centered("칭호 정보를 불러오는 중입니다", LEFT, PAGE, 120, DIM);
        else if (v.owned().isEmpty()) c.centered("보유한 칭호가 없습니다", LEFT, PAGE, 120, DIM);
        else if (v.shown().isEmpty()) c.centered("검색 결과가 없습니다", LEFT, PAGE, 120, DIM);
        int from = v.page() * ROWS;
        for (int i = 0; i < ROWS && from + i < v.shown().size(); i++) {
            Title t = v.shown().get(from + i);
            int y = ROW_Y + i * ROW_H;
            boolean on = v.equipped() != null && v.equipped() == t.id();
            if (v.selected() != null && v.selected().id() == t.id()) Skin.picked(c.b, g, "img" + c.ids++, LEFT, y);
            c.named(t.name(), t.plain(), LEFT + 4, y + 6, PAGE - 56);
            if (on) c.right("장착 중", LEFT + PAGE - 4, y + 6, GREEN);
            c.click(LEFT, y, PAGE, 20, p -> act.select(p, t), tooltip(t));
        }
        DressingRoom.pager(c, v.page(), v.pages(), act::page);

        // The stage: the character under the chosen title, its description on the ground, the buttons.
        Title s = v.selected();
        boolean wearing = v.ready() && !v.busy() && v.equipped() != null;
        DressingRoom.stand(c, v.head(), s == null ? null : s.name(), v.name());
        DressingRoom.rimButton(c, act::rim);
        if (s == null) {
            DressingRoom.buttons(c, null, null, wearing ? act::unequip : null);
            return c.b.build();
        }
        int lines = Math.min(DESC_LINES, s.lines().size());
        for (int i = 0; i < lines; i++) {
            Component line = s.lines().get(i);
            String plain = PLAIN.serialize(line);
            if (i == DESC_LINES - 1 && s.lines().size() > DESC_LINES) line = Component.text(plain += " …");
            int width = Math.min(PAGE, TextWidths.width(line));
            c.rich(line, plain, DressingRoom.CENTRE - width / 2, 216 + i * 12, PAGE, BODY);
        }
        if (lines > 0) c.click(RIGHT, 214, PAGE, 38, p -> { }, tooltip(s));
        boolean on = v.equipped() != null && v.equipped() == s.id();
        if (!v.ready() || v.busy()) DressingRoom.buttons(c, v.ready() ? "처리 중" : "준비 중", null, null);
        else DressingRoom.buttons(c, on ? null : "장착", on ? null : p -> act.equip(p, s), wearing ? act::unequip : null);
        return c.b.build();
    }

    /** Full name and description, for names cut with "…" and descriptions longer than the page. */
    private static HoverEventSource<?> tooltip(Title t) {
        Component text = t.name();
        for (Component line : t.lines()) text = text.append(Component.newline()).append(line.colorIfAbsent(TextColor.color(0xAAAAAA)));
        return HoverEvent.showText(text);
    }

    /** MiniMessage from the database without clicks, hovers or fonts (menu text is measured in the menu font). */
    static Component parse(String mini) {
        Component parsed;
        try {
            parsed = MINI.deserialize(mini == null ? "" : mini);
        } catch (RuntimeException malformed) {
            parsed = Component.text(Objects.requireNonNullElse(mini, ""));
        }
        return clean(parsed);
    }

    private static Component clean(Component component) {
        Component out = component.clickEvent(null).hoverEvent(null).insertion(null).font(null);
        return out.children(out.children().stream().map(TitleMenu::clean).toList());
    }

    private static TextColor firstColor(Component component) {
        if (component.color() != null) return component.color();
        for (Component child : component.children()) {
            TextColor color = firstColor(child);
            if (color != null) return color;
        }
        return null;
    }

    /** The frame under construction; shared with {@link ColorNickMenu}. */
    static final class Canvas {
        final Map<String, Glyph> g;
        final CoreMenuBuilder b;
        int ids;
        /** Whether names too dark for the field get a light edge, and whether there has been such a name. */
        boolean rim = true, dark;

        final int width;

        Canvas(Map<String, Glyph> g, String id, String title) {
            this(g, id, title, WIDTH);
        }

        Canvas(Map<String, Glyph> g, String id, String title, int width) {
            this.g = g;
            this.width = width;
            // 꾸미기 화면(칭호·색 닉네임·데미지 스킨·잔상)에는 공통 마우스 올림 테두리가 어울리지 않아 끈다.
            this.b = CoreMenu.builder(id).title(Component.text(title)).theme(ThemeColour.DARK).noBackground().noHoverFrame().size(width, HEIGHT);
        }

        void image(String id, int x, int y) {
            b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y).add();
        }

        /** Vanilla item icon ({@code item/<key>}, offset-2 positions only), or the "?" icon. */
        void item(String key, int x, int y) {
            Glyph icon = g.get("item/" + key);
            if (icon != null && !icon.supportsOffset(Math.floorMod(y, 9))) icon = null;
            image(icon == null ? "menu/ui/unknown_item" : icon.id(), x, y);
        }

        /** A picture the text shader draws in its own way: see {@link DressingRoom}. */
        void effect(String id, int x, int y, int effect) {
            b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y).effect(effect).add();
        }

        void tinted(String id, int x, int y, TextColor tint) {
            b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y).tint(tint).add();
        }

        void chrome(Consumer<Player> close, Tab... tabs) {
            Skin.field(b, g, Field.TWO);
            Skin.tabs(b, g, LEFT, List.of(tabs));
            Skin.close(b, g, RIGHT + PAGE, close);
        }

        /** A list row's slot, over the row's background when it is the chosen one. */
        void slot(boolean chosen, int x, int y) {
            if (chosen) Skin.picked(b, g, "img" + ids++, x, y);
            image(chosen ? "dex/ui/slot_selected" : "dex/ui/slot_normal", x, y);
        }

        void click(int x, int y, int w, int h, Consumer<Player> onClick, HoverEventSource<?> hover) {
            var spot = b.hotspot("hit" + ids++).position(x, y).size(w, h).onClick(onClick);
            if (hover != null) spot.hover(hover);
            spot.add();
        }

        void label(Component text, int x, int y, int width) {
            b.label("txt" + ids++, text).position(x, y).size(Math.max(1, Math.min(width, this.width - x)), 9).add();
        }

        void text(String value, int x, int y, TextColor color) {
            Component text = Component.text(value, color);
            label(text, x, y, TextWidths.width(text));
        }

        /** Text cut with "…" to {@code max} px. */
        void fitted(String value, int x, int y, int max, TextColor color) {
            if (max <= 0) return;
            text(cut(value, max), x, y, color);
        }

        /**
         * Styled text (title colours and gradients) when it fits, else its plain text cut with "…" in its first colour.
         * Returns the drawn width.
         */
        int rich(Component value, String plain, int x, int y, int max, TextColor fallback) {
            int width = TextWidths.width(value);
            if (width <= max) {
                label(value.colorIfAbsent(fallback), x, y, width);
                return width;
            }
            Component text = Component.text(cut(plain, max), Objects.requireNonNullElse(firstColor(value), fallback));
            label(text, x, y, TextWidths.width(text));
            return TextWidths.width(text);
        }

        /**
         * A name at ({@code x}, {@code y}) in its own chat colour, cut to {@code max} like {@link #rich}. Returns the width.
         */
        int named(Component value, String plain, int x, int y, int max) {
            if (TextWidths.width(value) > max) value = Component.text(cut(plain, max), Objects.requireNonNullElse(firstColor(value), WHITE));
            return rimmed(value.colorIfAbsent(WHITE), x, y);
        }

        /**
         * Text whose colour is too dark for the field (black, dark blue, dark red ...) gets a light edge: eight light copies under
         * it, which the text shader moves a little to each side (stretch_quads.glsl coreRim). Returns the width.
         */
        int rimmed(Component value, int x, int y) {
            int width = TextWidths.width(value);
            if (dark(value)) {
                dark = true;
                int first = 0xB4C0C0 + (TextWidths.isBig(value) ? 8 : 0);
                for (int way = 0; rim && way < 8; way++) label(painted(value, TextColor.color(first + way)), x, y, width);
            }
            label(value, x, y, width);
            return width;
        }

        private static Component painted(Component value, TextColor color) {
            return value.color(color).children(value.children().stream().map(child -> painted(child, color)).toList());
        }

        /** Whether the letters are on average too dark to read on the dark field (relative luminance under 0.13). */
        static boolean dark(Component value) {
            double[] sum = new double[2];
            luminance(value, WHITE, sum);
            return sum[1] > 0 && sum[0] / sum[1] < 0.13;
        }

        private static void luminance(Component value, TextColor inherited, double[] sum) {
            TextColor color = Objects.requireNonNullElse(value.color(), inherited);
            if (value instanceof net.kyori.adventure.text.TextComponent text) {
                double light = 0.2126 * Math.pow(color.red() / 255.0, 2.2) + 0.7152 * Math.pow(color.green() / 255.0, 2.2)
                        + 0.0722 * Math.pow(color.blue() / 255.0, 2.2);
                sum[0] += light * text.content().length();
                sum[1] += text.content().length();
            }
            for (Component child : value.children()) luminance(child, color, sum);
        }

        static String cut(String value, int max) {
            String shown = value == null ? "" : value;
            if (TextWidths.width(Component.text(shown)) <= max) return shown;
            while (!shown.isEmpty() && TextWidths.width(Component.text(shown + "…")) > max)
                shown = shown.substring(0, shown.offsetByCodePoints(shown.length(), -1));
            return shown + "…";
        }

        void right(String value, int rightX, int y, TextColor color) {
            text(value, rightX - TextWidths.width(Component.text(value)), y, color);
        }

        void centered(String value, int x, int width, int y, TextColor color) {
            text(value, x + (width - TextWidths.width(Component.text(value))) / 2, y, color);
        }

        void button(String kind, int width, String label, int x, int y, TextColor color, Consumer<Player> onClick) {
            image("dex/ui/btn_" + kind + "_" + width, x, y);
            centered(label, x, width, y + 6, onClick == null && kind.equals("paper") ? DIM : Skin.on(kind, color));
            if (onClick != null) b.hotspot("hit" + ids++).position(x, y).size(width, 20).onClick(onClick).framed().add();
        }
    }
}
