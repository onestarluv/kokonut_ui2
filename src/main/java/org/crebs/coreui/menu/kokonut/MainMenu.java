package org.crebs.coreui.menu.kokonut;

import org.crebs.coreui.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.dex.ItemDexMenu;
import org.crebs.coreui.menu.render.HoverFrame;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.shop.ShopCatalog.Currency;
import org.crebs.coreui.menu.shop.ShopCatalog.Wallet;
import org.crebs.coreui.menu.style.ThemeColour;

import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Consumer;

/**
 * Main menu without a window: a bar of nine cells along the bottom of the game picture, the profile and the link
 * buttons above it, the tabs 메인 메뉴 · 마을 · 파티 and the balances at the top. All sizes are GUI px.
 * Glyphs: {@code menu/bar/...} (tools/main_menu_art.py) and the link icons {@code menu/icon/...}.
 * There is nothing behind the text but the dark fade, so all of it carries a drop shadow. Every glyph hangs from the
 * text line its top is on, so later (lower) elements paint on top.
 */
public final class MainMenu {
    static final int WIDTH = 480, HEIGHT = 292;
    /** Text lines of the canvas, for the hover glyphs ({@link HoverFrame#glyph}). */
    private static final int ROWS = (HEIGHT + 8) / 9;
    /** Left and right end of the bar; the bottom fade starts at SHADE_Y, the bar at BAR_Y. */
    private static final int LEFT = 6, RIGHT = 474, SHADE_Y = 126, BAR_Y = 206;
    /** The shades reach this much further to each side and fade out there. */
    static final int MARGIN = 24;
    static final int CELL_W = 52, CELL_H = 70;
    /** Right end and top of the mail badge in its cell; its top shares the icon's text line, so it paints over it. */
    private static final int BADGE_RIGHT = 48, BADGE_Y = 10;
    private static final TextColor TEXT = TextColor.color(0xD8DFE5), WHITE = TextColor.color(0xFFFFFF),
            SHADOW = TextColor.color(0x0A1118);
    private static final String[] GLYPHS = {"shade_top_0", "shade_top_2", "shade_bottom_0", "shade_bottom_2",
            "close", "line", "px_3", "coin_silver", "coin_gold", "coin_kokonut", "badge_9", "badge_14", "badge_19",
            "hover_mail_9", "hover_mail_14", "hover_mail_19"};

    /**
     * What the menu shows besides its buttons; {@code mail} is the unclaimed mail count from Kokonut-Mail and
     * {@code wallet} Core's display snapshot (both null when unknown).
     */
    record Info(String name, Component title, Long mail, Wallet wallet, PlayerHeadObjectContents head, int[] face,
                List<Link> links) {}

    /** A link button: {@code url} from config.yml {@code links.<id>}, null when it is not set. */
    record Link(String id, String label, String icon, String url) {}

    /** Link buttons above the bar's right end, in this order. */
    private static final String[][] LINKS = {{"wiki", "위키"}, {"minelist", "마인리스트"}, {"discord", "디스코드"}};

    /** A cell of the bar: icon {@code menu/bar/icon_<id>}, lit cell {@code menu/bar/hover_<id>}. */
    record Button(String id, String label, Consumer<Player> action) {}

    /** The screens that share the title line, in its order. */
    public enum Screen { MAIN, VILLAGE, PARTY }

    /** Where the tabs start: the same place on the player's screen as on the narrower book screens. */
    static final int TABS_X = org.crebs.coreui.menu.book.BookCanvas.LEFT + (WIDTH - Skin.WIDTH) / 2;

    private MainMenu() {
    }

    /** 메인 메뉴 · 마을 · 파티 with {@code open} lit; its own click is not used. */
    public static Skin.Tab[] tabs(Screen open, Consumer<Player> main, Consumer<Player> village, Consumer<Player> party) {
        return new Skin.Tab[]{new Skin.Tab("메인 메뉴", open == Screen.MAIN ? null : main),
                new Skin.Tab("마을", open == Screen.VILLAGE ? null : village), new Skin.Tab("파티", open == Screen.PARTY ? null : party)};
    }

    public static void openMain(CoreUi coreUi, Player player) {
        if (!open(coreUi, player)) Messages.send(player, "메인 메뉴를 아직 불러오지 못했습니다.");
    }

    public static void openVillage(CoreUi coreUi, Player player) {
        if (coreUi == null || !org.crebs.coreui.menu.village.VillageMenu.open(coreUi, player)) Messages.send(player, "마을 화면을 아직 불러오지 못했습니다.");
    }

    public static void openParty(CoreUi coreUi, Player player) {
        boolean opened = false;
        if (coreUi != null && coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                opened = org.crebs.coreui.menu.party.PartyMenu.open(coreUi, player);
            } catch (LinkageError olderCore) {
                opened = false;
            }
        }
        if (!opened) Messages.send(player, "파티 화면을 아직 불러오지 못했습니다.");
    }

    /** Returns false while the menu glyphs are not loaded. */
    public static boolean open(CoreUi coreUi, Player player) {
        var glyphs = coreUi.getGlyphs().all();
        for (String id : GLYPHS) if (!glyphs.containsKey("menu/bar/" + id)) return false;
        if (!glyphs.containsKey("skin/line_1") || !glyphs.containsKey("skin/line_32")) return false;
        for (Button button : buttons(coreUi))
            if (!glyphs.containsKey("menu/bar/icon_" + button.id()) || !glyphs.containsKey("menu/bar/hover_" + button.id())) return false;
        for (String[] link : LINKS) if (!glyphs.containsKey("menu/icon/" + link[0])) return false;
        coreUi.open(player, build(coreUi, glyphs, info(coreUi, player)));
        return true;
    }

    private static Info info(CoreUi coreUi, Player player) {
        Component title = null;
        Wallet wallet = null;
        String name = player.getName();
        if (coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            name = CoreBalance.displayName(player);
            title = CoreBalance.title(coreUi.getServer(), player.getUniqueId()).orElse(null);
            wallet = CoreBalance.wallet(player.getUniqueId()).orElse(null);
        }
        Long mail = null;
        if (coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Mail")) {
            var count = MailBridge.unclaimed(coreUi.getServer(), player.getUniqueId());
            if (count.isPresent()) mail = count.getAsLong();
        }
        return new Info(name, title, mail, wallet, head(player), coreUi.getSkinFaces().face(player), links(coreUi));
    }

    /** {@code links.<id>} from config.yml; anything but an http(s) address counts as not set. */
    private static List<Link> links(CoreUi coreUi) {
        List<Link> links = new ArrayList<>();
        for (String[] link : LINKS) {
            String url = coreUi.getConfig().getString("links." + link[0], "").strip();
            boolean web = url.startsWith("https://") || url.startsWith("http://");
            links.add(new Link(link[0], link[1], "menu/icon/" + link[0], web ? url : null));
        }
        return links;
    }

    /** The player's own skin face; the profile's signed textures are included so the client can draw it right away. */
    public static PlayerHeadObjectContents head(Player player) {
        var head = ObjectContents.playerHead().id(player.getUniqueId()).hat(true);
        if (PlayerHeadObjectContents.isValidName(player.getName())) head.name(player.getName());
        for (var property : player.getPlayerProfile().getProperties()) {
            if (!property.getName().equals("textures")) continue;
            head.profileProperty(property.getSignature() == null
                    ? PlayerHeadObjectContents.property(property.getName(), property.getValue())
                    : PlayerHeadObjectContents.property(property.getName(), property.getValue(), property.getSignature()));
        }
        return head.build();
    }

    /** The bar's cells, left to right. */
    static List<Button> buttons(CoreUi coreUi) {
        return List.of(
                new Button("move", "이동", p -> {
                    // Server travel through the Velocity proxy (TravelMenu).
                    if (!org.crebs.coreui.menu.travel.TravelMenu.open(coreUi, p)) soon(p, "이동");
                }),
                new Button("dex", "도감", p -> {
                    if (!ItemDexMenu.open(coreUi, p)) Messages.send(p, "도감을 아직 불러오지 못했습니다.");
                }),
                new Button("skill", "숙련도", p -> {
                    if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")
                            || !org.crebs.coreui.menu.skill.SkillMenu.open(coreUi, p)) soon(p, "숙련도");
                }),
                new Button("style", "꾸미기", p -> {
                    // 꾸미기 = titles for now (Kokonut-Core); later it can become a hub for titles and cosmetics.
                    if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")
                            || !CoreViews.openTitles(coreUi, p)) soon(p, "꾸미기");
                }),
                new Button("quest", "퀘스트", p -> {
                    // Quest journal: Kokonut-Core quests when present (QuestMenu.source), else the prototype samples.
                    if (!org.crebs.coreui.menu.quest.QuestMenu.open(coreUi, p)) soon(p, "퀘스트");
                }),
                new Button("mail", "우편함", p -> {
                    // Kokonut-Mail's MailboxService opens its own mailbox screen; close this dialog first.
                    if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Mail")) {
                        Messages.send(p, "우편함 플러그인이 꺼져 있습니다.");
                        return;
                    }
                    coreUi.close(p);
                    if (!MailBridge.open(p)) Messages.send(p, "우편함이 아직 준비되지 않았습니다.");
                }),
                new Button("accessory", "장비", p -> {
                    if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Accessories")) {
                        Messages.send(p, "장비 플러그인이 꺼져 있습니다.");
                        return;
                    }
                    if (!AccessoryBridge.open(coreUi, p)) Messages.send(p, "장비 화면이 아직 준비되지 않았습니다.");
                }),
                new Button("pet", "펫", p -> {
                    boolean opened = false;
                    if (coreUi.getServer().getPluginManager().isPluginEnabled(Pets.PLUGIN)) {
                        try {
                            opened = Pets.openScreen(p);
                        } catch (LinkageError olderPetsPlugin) {
                            opened = false;
                        }
                    }
                    if (!opened) Messages.send(p, "펫 플러그인이 꺼져 있습니다.");
                }),
                new Button("settings", "설정", p -> {
                    if (!SettingsMenu.open(coreUi, p)) soon(p, "설정");
                }));
    }

    /** 메인 메뉴 아래 칸의 버튼 이름 (다른 메뉴이거나 아래 칸이 아니면 null). 홀로그램이 짚을 자리를 찾을 때 쓴다. */
    public static @Nullable String buttonAt(CoreMenu menu, org.crebs.coreui.menu.element.Bounds bounds) {
        if (!menu.getId().equals("kokonut-main") || bounds.y() != BAR_Y || bounds.width() != CELL_W || bounds.height() != CELL_H) return null;
        int index = (bounds.x() - MARGIN - LEFT) / CELL_W;
        List<Button> buttons = buttons(null);
        return index >= 0 && index < buttons.size() ? buttons.get(index).id() : null;
    }

    private static void soon(Player player, String name) {
        Messages.send(player, name + " 기능은 준비 중입니다.");
    }

    /** Builds one frame; {@code coreUi} is only used inside click callbacks, so offline checks may pass null. */
    static CoreMenu build(CoreUi coreUi, Map<String, Glyph> g, Info info) {
        Canvas c = new Canvas(g);
        for (int i = 0; i < 3; i++) {
            int x = i * (WIDTH + 2 * MARGIN) / 3;
            c.image("menu/bar/shade_top_" + i, x, 0);
            c.image("menu/bar/shade_bottom_" + i, x, SHADE_Y);
        }
        c.b.inset(MARGIN, 0);
        Skin.tabs(c.b, g, TABS_X, List.of(tabs(Screen.MAIN, null, p -> openVillage(coreUi, p), p -> openParty(coreUi, p))), SHADOW);
        c.image("menu/bar/close", 465, 15);
        c.framed(459, 9, 19, 19).onClick(p -> coreUi.close(p)).add();
        if (info.wallet() != null) balances(c, info.wallet());

        // Profile: face at 24 px (3x) from the skin; until the skin is loaded, the client's 8x8 head object (on a 9 px line).
        if (info.face() != null) c.face(info.face(), 14, 173, 3);
        else if (info.head() != null) c.b.playerHead("head", info.head()).position(22, 180).add();
        int linksLeft = links(c, info.links());
        if (info.title() != null) {
            c.text(info.title().colorIfAbsent(WHITE), 45, 174, linksLeft - 10);
            c.text(Component.text(info.name(), WHITE), 45, 186, linksLeft - 10);
        } else c.text(Component.text(info.name(), WHITE), 45, 180, linksLeft - 10);

        c.image("menu/bar/line", LEFT, BAR_Y);
        c.image("menu/bar/line", LEFT + g.get("menu/bar/line").width(), BAR_Y);
        List<Button> buttons = buttons(coreUi);
        for (int i = 0; i < buttons.size(); i++) cell(c, buttons.get(i), LEFT + i * CELL_W, info.mail());
        return c.b.build();
    }

    /** One cell of the bar. The hover glyph covers the cell, except where the mail badge is. */
    private static void cell(Canvas c, Button button, int x, Long mail) {
        c.image("menu/bar/icon_" + button.id(), x + 10, BAR_Y + 11);
        c.centered(button.label(), x + CELL_W / 2, BAR_Y + 52, TEXT);
        String hover = "menu/bar/hover_" + button.id();
        if (button.id().equals("mail") && mail != null && mail > 0) {
            String count = mail > 99 ? "99+" : String.valueOf(mail);
            int width = 4 + 5 * count.length();
            c.image("menu/bar/badge_" + width, x + BADGE_RIGHT - width, BAR_Y + BADGE_Y);
            c.plainCentered(count, x + BADGE_RIGHT - width, width, BAR_Y + BADGE_Y + 2, WHITE);
            hover += "_" + width;
        }
        // The hover glyph has a 1 px empty border.
        Component lit = HoverFrame.glyph(c.glyph(hover).component(0).decoration(TextDecoration.ITALIC, false), x - 1, BAR_Y - 1, ROWS);
        c.b.hotspot("hit" + c.ids++).position(x, BAR_Y).size(CELL_W, CELL_H).onClick(button.action())
                .hover(new HoverFrame.GlyphHover(lit)).add();
    }

    /** Silver, gold and kokonut, right-aligned left of the close button. */
    private static void balances(Canvas c, Wallet wallet) {
        int x = 450;
        for (Currency currency : new Currency[]{Currency.KOKONUT, Currency.GOLD, Currency.SILVER}) {
            Component amount = Component.text(currency.format(wallet.of(currency)), WHITE);
            x -= TextWidths.width(amount);
            c.text(amount, x, 15, WIDTH);
            x -= 11;
            c.image("menu/bar/coin_" + currency.name().toLowerCase(Locale.ROOT), x, 14);
            x -= 10;
        }
    }

    /** Link buttons (wiki, minelist, discord), right-aligned with the bar. Returns the left end of the first. */
    private static int links(Canvas c, List<Link> links) {
        int x = RIGHT;
        for (Link link : links.reversed()) {
            Component label = Component.text(link.label(), TEXT);
            int width = TextWidths.width(label) + 21;
            x -= width;
            c.image(link.icon(), x, 177);
            c.text(label, x + 21, 181, WIDTH);
            var spot = c.framed(x - 4, 174, width + 8, 22);
            if (link.url() != null) spot.url(link.url()).add();
            else spot.onClick(p -> Messages.send(p, link.label() + " 주소가 아직 준비되지 않았습니다.")).add();
            x -= 16;
        }
        return x + 16;
    }

    private static final class Canvas {
        final Map<String, Glyph> g;
        final CoreMenuBuilder b = CoreMenu.builder("kokonut-main").title(Component.text("메인 메뉴"))
                .theme(ThemeColour.DARK).noBackground().size(WIDTH, HEIGHT);
        int ids;

        Canvas(Map<String, Glyph> g) {
            this.g = g;
        }

        Glyph glyph(String id) {
            return Objects.requireNonNull(g.get(id), "missing glyph " + id);
        }

        void image(String id, int x, int y) {
            b.glyph("img" + ids++, glyph(id)).position(x, y).add();
        }

        /** A click area with the shared hover frame. */
        CoreMenuBuilder.HotspotBuilder framed(int x, int y, int w, int h) {
            return b.hotspot("hit" + ids++).position(x, y).size(w, h).framed();
        }

        /** Text with its shadow one pixel down-right, added first; cut off at {@code right}. Both must start on the same 9 px line. */
        void text(Component text, int x, int y, int right) {
            if (Math.floorMod(y, 9) >= 7) throw new IllegalArgumentException("text would be cut off at y " + y);
            label(recolored(text, SHADOW), x + 1, y + 1, right + 1);
            label(text, x, y, right);
        }

        private void label(Component text, int x, int y, int right) {
            int room = Math.min(right, WIDTH) - x;
            b.label("txt" + ids++, text).position(x, y).size(Math.max(1, Math.min(TextWidths.width(text), room)), 9).add();
        }

        /** The same text in one colour (titles may colour every letter). */
        private static Component recolored(Component text, TextColor color) {
            return text.color(color).children(text.children().stream().map(child -> recolored(child, color)).toList());
        }

        void centered(String value, int centerX, int y, TextColor color) {
            Component text = Component.text(value, color);
            text(text, centerX - TextWidths.width(text) / 2, y, WIDTH);
        }

        /** Without a shadow, for text on a filled area. */
        void plainCentered(String value, int x, int width, int y, TextColor color) {
            Component text = Component.text(value, color);
            label(text, x + (width - TextWidths.width(text) + 1) / 2, y, WIDTH);
        }

        /** A face from {@link org.crebs.coreui.skin.SkinFaces}: one tinted {@code menu/bar/px_<scale>} dot per pixel. */
        void face(int[] colours, int x, int y, int scale) {
            Glyph dot = glyph("menu/bar/px_" + scale);
            for (int i = 0; i < 64; i++) {
                b.glyph("img" + ids++, dot).position(x + (i % 8) * scale, y + (i / 8) * scale)
                        .tint(TextColor.color(colours[i])).add();
            }
        }
    }
}
