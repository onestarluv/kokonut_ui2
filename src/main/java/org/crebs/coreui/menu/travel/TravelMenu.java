package org.crebs.coreui.menu.travel;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.travel.TravelCatalog.Category;
import org.crebs.coreui.menu.travel.TravelCatalog.Server;
import org.crebs.coreui.menu.travel.TravelCatalog.Status;
import org.crebs.coreui.menu.style.Skin;

import java.util.List;
import java.util.Map;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * Server travel screen ({@code /coreui travel} and the main menu's 이동 button), laid out like the shop. Whether servers
 * are up, their players and the player's own server come from the proxy (Kokonut-velocity → Kokonut-Core
 * {@code NetworkServers}); 이동 asks the proxy to move the player.
 * <ul>
 *   <li>Left: the server categories (전체 · 서버 · 거주 · 야생) in one line, the open one underlined, then its servers,
 *       eight rows and a pager: name, player count and a coloured dot (원활 · 혼잡 from 80 % · 포화 at the server's max
 *       players · 점검 중 when down · 확인 중 before the first report). The server the player is on has an arrow.
 *       Hovering a row shows the server's description. A category without servers says so.</li>
 *   <li>Right: the chosen server with its category's picture, players, description and 이동, which is dark for a full or
 *       closed server and for the server the player is already on.</li>
 * </ul>
 * The screen opens on the player's own category and server. Choosing a category or a server only selects it;
 * nothing moves until 이동 is pressed. Travelling only switches server (no arrival points).
 */
public final class TravelMenu {
    static final String ID = "kokonut-travel";
    static final int ROWS = 8, ROW_Y = 62, ROW_STEP = 24, ROW_H = 22, TAB_Y = 42;
    static final int NAME_X = LEFT + 9, PAGER_Y = 259;
    /** The category's picture (80 px) on its stage; the pack draws it only for these icons ({@link #pictures}). */
    static final int PICTURE_X = RIGHT + 60, PICTURE_Y = 59, INFO_Y = 163;
    static final int GO_X = RIGHT + PAGE - 100;

    /**
     * What is chosen: category id ({@code null} = the current server's), server id ({@code null} = the current
     * server when it is in that category, else the category's first) and the list's page.
     */
    public record State(String category, String server, int page) {
        /** The 전체 tab (the first one) with the player's own server chosen on the page that shows it (page -1). */
        public static final State START = new State(null, null, -1);

        State category(Category c) { return new State(c.id(), null, 0); }
        State server(Category c, Server s) { return new State(c.id(), s.id(), page); }
        State page(int p) { return new State(category, server, p); }
    }

    public interface Actions {
        void go(Player p, State next);
        void travel(Player p, Server server);
        void close(Player p);
    }

    private TravelMenu() {
    }

    /** False while the glyphs are not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.TWO) || !g.containsKey("skin/dot_smooth") || !g.containsKey("skin/stage")) return false;
        player.playSound(player, Sound.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 0.6f, 1.1f);
        show(coreUi, player, State.START);
        return true;
    }

    private static void show(CoreUi coreUi, Player player, State state) {
        if (!player.isOnline()) return;
        coreUi.open(player, build(coreUi.getGlyphs().all(), catalog(coreUi), state, new Actions() {
            public void go(Player p, State next) { show(coreUi, p, next); }
            public void travel(Player p, Server server) {
                coreUi.close(p);
                if (!sendTravel(coreUi, p, server)) {
                    Messages.send(p, "서버 이동 기능을 쓸 수 없습니다. (Kokonut-Core 확인 필요)");
                    return;
                }
                p.playSound(p, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.4f, 1.2f);
                Messages.send(p, server.name() + "(으)로 이동합니다.");
            }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** The network from Core, or every server as 확인 중 without Core (or with an older Core). */
    private static TravelCatalog catalog(CoreUi coreUi) {
        if (coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                TravelCatalog catalog = org.crebs.coreui.menu.kokonut.NetworkBridge.catalog(coreUi.getServer());
                if (catalog != null) return catalog;
            } catch (LinkageError olderCore) {
                // falls through
            }
        }
        return TravelCatalog.of(Map.of(), false, null);
    }

    private static boolean sendTravel(CoreUi coreUi, Player player, Server server) {
        if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) return false;
        try {
            return org.crebs.coreui.menu.kokonut.NetworkBridge.travel(coreUi.getServer(), player, server.id());
        } catch (LinkageError olderCore) {
            return false;
        }
    }

    static int pages(Category category) {
        return Math.max(1, (category.servers().size() + ROWS - 1) / ROWS);
    }

    /** Item glyphs the pack also draws at 80 px, one per category ({@code big/<id>}). */
    public static List<String> pictures() {
        return TravelCatalog.CATEGORIES.stream().map(group -> "item/" + group.icon()).toList();
    }

    /** One frame; pure apart from the callbacks, so tests and the preview tool can build it. */
    public static CoreMenu build(Map<String, Glyph> g, TravelCatalog catalog, State state, Actions act) {
        BookCanvas c = new BookCanvas(g, ID, "서버 이동");
        c.chrome(act::close, Skin.Tab.open("서버 이동"));
        c.right("전체 접속 " + catalog.online() + "명", RIGHT + PAGE - 24, Skin.CLOSE_Y, BODY);

        List<Category> categories = catalog.categories();
        Category found = catalog.category(state.category());
        if (found == null) found = catalog.categoryOf(catalog.current());
        if (found == null && !categories.isEmpty()) found = categories.getFirst();
        Category category = found;
        if (category == null) {
            c.text("이동할 수 있는 서버가 없습니다", LEFT, ROW_Y + 7, DIM);
            return c.build();
        }
        Server picked = category.server(state.server());
        if (picked == null && catalog.current() != null) picked = category.server(catalog.current());
        if (picked == null && !category.servers().isEmpty()) picked = category.servers().getFirst();
        Server chosen = picked;

        // Categories in one line, the open one underlined.
        c.image("skin/line_180", LEFT, 55);
        int x = LEFT;
        for (Category cat : categories) {
            boolean on = cat == category;
            int width = c.width(cat.name());
            c.text(cat.name(), x, TAB_Y, on ? INK : DIM);
            if (on) c.fill(x, 54, width);
            c.click(x - 5, TAB_Y - 4, width + 10, 17, on ? p -> { } : p -> act.go(p, state.category(cat)), categoryTip(cat), !on);
            x += width + 16;
        }

        // Its servers. A negative page (on opening) is the one with the chosen server.
        List<Server> servers = category.servers();
        int pages = pages(category);
        int page = Math.clamp(state.page() >= 0 ? state.page() : chosen == null ? 0 : servers.indexOf(chosen) / ROWS, 0, pages - 1);
        for (int i = 0; i < ROWS && page * ROWS + i < servers.size(); i++) {
            Server s = servers.get(page * ROWS + i);
            int y = ROW_Y + i * ROW_STEP;
            boolean on = s == chosen, here = s.id().equals(catalog.current());
            if (on) c.picked(LEFT, y + 1);
            if (here) c.image("skin/here", LEFT, y + 8);
            // From the right edge: status label, its dot, the player count; the name takes what is left.
            int labelX = LEFT + PAGE - 5 - c.width(s.status().label), dotX = labelX - 9, countRight = dotX - 7;
            c.text(s.status().label, labelX, y + 7, on ? BODY : DIM);
            c.image(s.status().dot(), dotX, y + 9);
            c.right(s.count(), countRight, y + 7, on ? BODY : DIM);
            c.fitted(s.name(), NAME_X, y + 7, countRight - c.width(s.count()) - 6 - NAME_X, on ? INK : BODY);
            c.click(LEFT - 6, y, PAGE + 6, ROW_H, on ? p -> { } : p -> act.go(p, new State(category.id(), s.id(), page)), serverTip(s, here));
        }
        if (servers.isEmpty()) c.text("아직 열린 서버가 없습니다", LEFT, ROW_Y + 7, DIM);
        if (pages > 1) {
            c.centered((page + 1) + " / " + pages, LEFT + 80, 40, PAGER_Y, BODY);
            if (page > 0) {
                c.image("skin/prev", LEFT + 75, PAGER_Y);
                c.click(LEFT + 68, PAGER_Y - 5, 18, 18, p -> act.go(p, state.page(page - 1)), null, true);
            }
            if (page + 1 < pages) {
                c.image("skin/next", LEFT + 121, PAGER_Y);
                c.click(LEFT + 114, PAGER_Y - 5, 18, 18, p -> act.go(p, state.page(page + 1)), null, true);
            }
        }

        // The chosen server (or the empty category) and 이동.
        Category place = chosen == null ? category : categories.stream()
                .filter(cat -> !cat.id().equals(TravelCatalog.ALL) && cat.server(chosen.id()) != null).findFirst().orElse(category);
        c.image("skin/stage", PICTURE_X - 26, PICTURE_Y - 18);
        Glyph picture = g.get("big/item/" + place.icon());
        if (picture != null) c.image(picture.id(), PICTURE_X, PICTURE_Y);
        else c.item(place.icon(), PICTURE_X + 32, 92);
        if (chosen == null) {
            c.big(category.name(), RIGHT, INFO_Y, PAGE, INK);
            c.text(category.description(), RIGHT, INFO_Y + 38, BODY);
            c.button("off", 100, "준비 중", GO_X, BUTTON_Y, DIM, null, category.name() + " 서버는 아직 준비 중입니다");
            return c.build();
        }
        boolean here = chosen.id().equals(catalog.current());
        c.big(chosen.name(), RIGHT, INFO_Y, PAGE, INK);
        c.image(chosen.status().dot(), RIGHT, INFO_Y + 21);
        c.text(chosen.status().label, RIGHT + 9, INFO_Y + 19, BODY);
        c.right("접속 " + chosen.count(), RIGHT + PAGE, INFO_Y + 19, BODY);
        c.image("shop/ui/divider_200", RIGHT, INFO_Y + 32);
        for (int i = 0; i < chosen.description().size() && i < 2; i++)
            c.fitted(chosen.description().get(i), RIGHT, INFO_Y + 39 + i * 12, PAGE, BODY);
        if (here) c.button("off", 100, "현재 위치", GO_X, BUTTON_Y, DIM, null, "지금 이 서버에 있습니다");
        else if (chosen.status().open) c.button("green", 100, "이동", GO_X, BUTTON_Y, INK, p -> act.travel(p, chosen), chosen.name() + "(으)로 이동합니다");
        else c.button("off", 100, chosen.status().label, GO_X, BUTTON_Y, DIM, null, switch (chosen.status()) {
            case FULL -> "지금은 정원이 가득 찼습니다. 잠시 후 다시 시도해 주십시오.";
            case NOT_READY -> "아직 열리지 않은 서버입니다.";
            default -> "지금은 들어갈 수 없는 서버입니다.";
        });
        return c.build();
    }

    private static final TextColor GREY = TextColor.color(0xAAAAAA);

    /** The category's name over its description, server count and players. */
    private static HoverEvent<Component> categoryTip(Category cat) {
        return HoverEvent.showText(Component.text(cat.name()).append(Component.newline())
                .append(Component.text(cat.description(), GREY)).append(Component.newline())
                .append(Component.text(cat.servers().isEmpty() ? "준비 중" : "서버 " + cat.servers().size() + "개 · 접속 " + cat.online() + "명", GREY)));
    }

    /** The server's name over its description and player count, like an item tooltip. */
    private static HoverEvent<Component> serverTip(Server s, boolean here) {
        Component tip = Component.text(s.name() + (here ? " (현재 위치)" : ""));
        for (String line : s.description()) tip = tip.append(Component.newline()).append(Component.text(line, GREY));
        return HoverEvent.showText(tip.append(Component.newline())
                .append(Component.text("접속 " + s.count() + " · " + s.status().label, GREY)));
    }
}
