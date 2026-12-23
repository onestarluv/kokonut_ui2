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

import java.util.Map;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * Server travel screen ({@code /coreui travel} and the main menu's 이동 button). Whether servers are up, their players and
 * the player's own server come from the proxy (Kokonut-velocity → Kokonut-Core {@code NetworkServers}), which also moves
 * the player.
 * <p>
 * One column per kind of server (서버 · 거주 · 야생: icon, name, players), a card for each of its servers: name, players,
 * status (원활 · 혼잡 from 80 % · 포화 at the server's max players · 점검 중 when down · 확인 중 before the first report)
 * and a gauge of how full it is in the status's colour. A click on a card travels there. The card of the server the
 * player is on is lit and says 현재 위치; it and a full or closed server, which is dimmed, do nothing. More than five
 * servers of a kind go on a second page. Travelling only switches server (no arrival points).
 */
public final class TravelMenu {
    static final String ID = "kokonut-travel";
    static final int ROWS = 5, COLUMN_W = 135, COLUMN_STEP = 145, HEAD_Y = 38;
    /** Cards start on a text line and are four lines apart, so the gauge's glyphs need only one height ({@code tools/skin_art.py}). */
    static final int CARD_Y = 63, CARD_STEP = 36, CARD_H = 33, PAGER_Y = 262;
    /** The gauge: 60 px with its frame, so 58 px to fill. */
    static final int GAUGE_X = 67, GAUGE_Y = 20, GAUGE = 58;

    public interface Actions {
        void page(Player p, int page);
        void travel(Player p, Server server);
        void close(Player p);
    }

    private TravelMenu() {
    }

    /** False while the glyphs are not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.ONE) || !g.containsKey("travel/gauge")) return false;
        player.playSound(player, Sound.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 0.6f, 1.1f);
        show(coreUi, player, -1);
        return true;
    }

    private static void show(CoreUi coreUi, Player player, int page) {
        if (!player.isOnline()) return;
        coreUi.open(player, build(coreUi.getGlyphs().all(), catalog(coreUi), page, new Actions() {
            public void page(Player p, int next) { show(coreUi, p, next); }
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

    static int pages(TravelCatalog catalog) {
        return catalog.categories().stream().mapToInt(cat -> (cat.servers().size() + ROWS - 1) / ROWS).reduce(1, Math::max);
    }

    /** One frame; pure apart from the callbacks, so tests and the preview tool can build it. A negative page is the one with the player's server. */
    public static CoreMenu build(Map<String, Glyph> g, TravelCatalog catalog, int page, Actions act) {
        BookCanvas c = new BookCanvas(g, ID, "서버 이동");
        c.chrome(Skin.Field.ONE, act::close, Skin.Tab.open("서버 이동"));
        c.right("전체 접속 " + catalog.online() + "명", RIGHT + PAGE - 24, Skin.CLOSE_Y, BODY);

        int pages = pages(catalog), shown = Math.clamp(page < 0 ? ownPage(catalog) : page, 0, pages - 1);
        for (int i = 0; i < catalog.categories().size(); i++) {
            Category kind = catalog.categories().get(i);
            int x = LEFT + i * COLUMN_STEP;
            c.item(kind.icon(), x, HEAD_Y);
            c.text(kind.name(), x + 21, HEAD_Y + 4, INK);
            c.right(kind.online() + "명", x + COLUMN_W, HEAD_Y + 4, DIM);
            c.image("travel/line", x, HEAD_Y + 19);
            if (kind.servers().isEmpty()) c.text(Status.NOT_READY.label, x + 9, CARD_Y + 6, DIM);
            for (int row = 0; row < ROWS && shown * ROWS + row < kind.servers().size(); row++) {
                Server server = kind.servers().get(shown * ROWS + row);
                card(c, server, server.id().equals(catalog.current()), x, CARD_Y + row * CARD_STEP, act);
            }
        }
        if (pages > 1) {
            c.centered((shown + 1) + " / " + pages, LEFT, RIGHT + PAGE - LEFT, PAGER_Y, BODY);
            int middle = (LEFT + RIGHT + PAGE) / 2;
            if (shown > 0) {
                c.image("skin/prev", middle - 28, PAGER_Y);
                c.click(middle - 35, PAGER_Y - 5, 18, 18, p -> act.page(p, shown - 1), null, true);
            }
            if (shown + 1 < pages) {
                c.image("skin/next", middle + 24, PAGER_Y);
                c.click(middle + 17, PAGER_Y - 5, 18, 18, p -> act.page(p, shown + 1), null, true);
            }
        }
        return c.build();
    }

    private static int ownPage(TravelCatalog catalog) {
        for (Category kind : catalog.categories())
            for (int i = 0; i < kind.servers().size(); i++) if (kind.servers().get(i).id().equals(catalog.current())) return i / ROWS;
        return 0;
    }

    private static void card(BookCanvas c, Server s, boolean here, int x, int y, Actions act) {
        boolean open = s.status().open, lit = open || here;
        c.image(here ? "travel/card_on" : open ? "travel/card" : "travel/card_off", x, y);
        c.fitted(s.name(), x + 9, y + 6, COLUMN_W - 23 - c.width(s.count()), lit ? INK : DIM);
        c.right(s.count(), x + COLUMN_W - 8, y + 6, lit ? BODY : DIM);
        c.image(s.status().dot(), x + 9, y + 21);
        c.text(here ? "현재 위치" : s.status().label, x + 18, y + 19, here ? Skin.ACCENT : lit ? BODY : DIM);
        gauge(c, s, x + GAUGE_X, y + GAUGE_Y);
        if (open && !here) c.click(x, y, COLUMN_W, CARD_H, p -> act.travel(p, s), tip(s, null), true);
        else c.click(x, y, COLUMN_W, CARD_H, p -> { }, tip(s, here ? null : switch (s.status()) {
            case FULL -> "지금은 정원이 가득 찼습니다. 잠시 후 다시 시도해 주십시오.";
            case NOT_READY -> "아직 열리지 않은 서버입니다.";
            default -> "지금은 들어갈 수 없는 서버입니다.";
        }));
    }

    /** How many of the gauge's pixels are filled: none on an empty or closed server, at least one with a player on it. */
    static int filled(Server s) {
        if (s.players() <= 0 || s.maxPlayers() <= 0 || s.status() == Status.DOWN) return 0;
        return (int) Math.min(GAUGE, Math.ceilDiv((long) GAUGE * s.players(), s.maxPlayers()));
    }

    /** Frame, the fill in pieces with its bright end, then the quarter marks over it. */
    private static void gauge(BookCanvas c, Server s, int x, int y) {
        c.image("travel/gauge", x, y);
        int fill = filled(s), end = x + 1 + fill;
        String color = s.status() == Status.BUSY ? "busy" : s.status() == Status.FULL ? "full" : "smooth";
        for (int piece = 32, left = fill; piece >= 1; piece /= 2)
            for (; left >= piece; left -= piece) c.image("travel/fill_" + color + "_" + piece, end - left, y);
        if (fill > 0) c.image("travel/end_" + color, end - 1, y);
        c.image("travel/marks", x, y);
    }

    private static final TextColor GREY = TextColor.color(0xAAAAAA);

    /** The server's name over its description and, on a closed one, why it cannot be entered. */
    private static HoverEvent<Component> tip(Server s, String closed) {
        Component tip = Component.text(s.name());
        for (String line : s.description()) tip = tip.append(Component.newline()).append(Component.text(line, GREY));
        if (closed != null) tip = tip.append(Component.newline()).append(Component.text(closed, Skin.RED));
        return HoverEvent.showText(tip);
    }
}
