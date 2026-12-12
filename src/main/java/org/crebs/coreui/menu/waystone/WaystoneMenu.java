package org.crebs.coreui.menu.waystone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.vanilla.VanillaCanvas;
import org.crebs.coreui.menu.waystone.Waystones.Waystone;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

import static org.crebs.coreui.menu.vanilla.VanillaCanvas.HINT;
import static org.crebs.coreui.menu.vanilla.VanillaCanvas.LABEL;

/**
 * Waystone screen, opened by right-clicking an activated waystone: the player's activated waystones on this server,
 * in the vanilla container style of the server travel screen (without its category column).
 * <ul>
 *   <li>Middle: four rows with up / down buttons on the right — name and distance (or 다른 월드). The waystone it
 *       was opened from has a green arrow.</li>
 *   <li>Bottom: the chosen waystone's name, coordinates and fare, and 이동 (현재 위치 for the one it was opened
 *       from). The owner of the waystone it was opened at, and ops, also get 설정 ({@link WaystoneSettingsMenu}).</li>
 * </ul>
 * Choosing a row only selects it; 이동 pays the fare ({@link Waystones.Fares}) and teleports the player in front of
 * that waystone. Coin signs ($) are bitmap pictures and are always drawn white ({@code ShippingTotals.coins}).
 * <p>The panel ({@code tools/waystone_art.py}) already contains the list area; coordinates here must match it.</p>
 */
public final class WaystoneMenu {
    static final String ID = "kokonut-waystone";
    static final int WIDTH = 252, HEIGHT = 136;
    static final String PANEL = "waystone/ui/panel_" + WIDTH + "_" + HEIGHT + "_arrows";
    static final int GRID_Y = 19, ROW_H = 18, ROWS = 4;
    static final int LIST_X = 9, ROW_W = 218, NAME_X = 12;
    static final String ROW = "waystone/ui/row_" + ROW_W;
    /** Up and down buttons right of the list (14 x 36 each, 2 px apart). */
    static final int ARROW_X = LIST_X + ROW_W + 3, ARROW_W = 14, ARROW_H = 36, UP_Y = GRID_Y - 1, DOWN_Y = UP_Y + ARROW_H + 2;
    static final int INFO_X = 8, INFO_Y = 97;
    static final int BUTTON_X = WIDTH - 8 - VanillaCanvas.BUTTON_W, BUTTON_Y = 108;
    static final int SETTINGS_X = BUTTON_X - 2 - VanillaCanvas.BUTTON_W;
    static final TextColor ROW_TEXT = TextColor.color(0x2E2618), ROW_HERE = TextColor.color(0x1F5A12),
            ON_TEXT = TextColor.color(0xFFFFFF), ON_DIM = TextColor.color(0xE0CA9F), ON_HERE = TextColor.color(0xA6E88A);

    /**
     * @param from   key of the waystone the screen was opened at
     * @param chosen key of the chosen row ({@code null} = the first other waystone)
     * @param scroll first visible row; -1 brings the chosen row into view
     */
    public record State(String from, @Nullable String chosen, int scroll) {
        State choose(String key) { return new State(from, key, scroll); }
        State scroll(int row) { return new State(from, chosen, row); }
    }

    /** Where the player is looking from: world name and position (distances are flat, x and z). */
    public record Viewer(String world, double x, double z) {
        static Viewer of(Location at) {
            return new Viewer(at.getWorld() == null ? "" : at.getWorld().getName(), at.getX(), at.getZ());
        }
    }

    public interface Actions {
        void go(Player p, State next);
        /** {@code fare} is the silver shown on the screen (0 = free). */
        void travel(Player p, Waystone to, long fare);
        /** Settings of the waystone the screen was opened at. */
        void settings(Player p);
    }

    private WaystoneMenu() {
    }

    /** False while the glyphs are not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player, String from) {
        var g = coreUi.getGlyphs().all();
        if (!g.containsKey(PANEL) || !g.containsKey(ROW) || !g.containsKey(ROW + "_on")
                || !g.containsKey("travel/ui/here") || !g.containsKey("waystone/ui/arrow_up")
                || !g.containsKey("waystone/ui/arrow_down_off") || !g.containsKey("furniture/ui/button_50")) return false;
        WaystoneSounds.open(player);
        show(coreUi, player, new State(from, null, -1));
        return true;
    }

    static void show(CoreUi coreUi, Player player, State state) {
        if (!player.isOnline()) return;
        List<Waystone> list = Waystones.usable(player.getUniqueId());
        boolean freeHere = freeHere(coreUi);
        Waystone at = Waystones.get(state.from());
        boolean canEdit = at != null && Waystones.canEdit(player, at);
        coreUi.open(player, build(coreUi.getGlyphs().all(), list, Viewer.of(player.getLocation()), state,
                Waystones.fares(), freeHere, canEdit, new Actions() {
            public void go(Player p, State next) { show(coreUi, p, next); }
            public void settings(Player p) {
                WaystoneSounds.scroll(p);
                if (!WaystoneSettingsMenu.open(coreUi, p, state.from(), state)) {
                    Messages.send(p, "웨이스톤 설정 화면을 아직 불러오는 중입니다. 잠시 후 다시 열어 주십시오.");
                }
            }
            public void travel(Player p, Waystone to, long fare) {
                coreUi.close(p);
                // Checked again: the waystone may have been broken while the screen was open.
                Waystone now = Waystones.get(to.key());
                if (now == null || !Waystones.canUse(p.getUniqueId(), now)) {
                    WaystoneSounds.refused(p);
                    Messages.send(p, "웨이스톤 '" + to.name() + "'이(가) 사라져서 이동할 수 없습니다.");
                    return;
                }
                if (to.block() == null) { // world only: reading blocks here would load the chunk on the main thread
                    WaystoneSounds.refused(p);
                    Messages.send(p, "웨이스톤 '" + to.name() + "'이(가) 있는 월드가 열려 있지 않습니다.");
                    return;
                }
                if (fare <= 0) {
                    teleport(coreUi, p, to, 0);
                    return;
                }
                if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
                    WaystoneSounds.refused(p);
                    Messages.send(p, "요금을 낼 수 없어서 이동할 수 없습니다. (Kokonut-Core 확인 필요)");
                    return;
                }
                org.crebs.coreui.menu.kokonut.WaystoneFares.charge(coreUi, p, fare, "웨이스톤 이동 → " + to.name(), result -> {
                    switch (result) {
                        case PAID -> {
                            if (p.isOnline()) {
                                WaystoneSounds.paid(p);
                                teleport(coreUi, p, to, fare);
                            }
                            else org.crebs.coreui.menu.kokonut.WaystoneFares.refund(coreUi, p.getUniqueId(), fare, "웨이스톤 이동 환불 (접속 종료)");
                        }
                        case SHORT -> {
                            WaystoneSounds.refused(p);
                            Messages.send(p, coins("실버가 부족합니다. 이동 요금은 " + silver(fare) + "입니다."));
                        }
                        case BUSY -> { }
                        case ERROR -> {
                            WaystoneSounds.refused(p);
                            Messages.send(p, "결제 중 오류가 났습니다. 잠시 후 다시 시도해 주십시오.");
                        }
                    }
                });
            }
        }));
    }

    /**
     * Loads the chunks around {@code to} off the main thread (its block and the four sides {@link Waystones#arrival}
     * reads, which may cross a chunk border), then teleports in front of it. Anything that stops the trip on the way
     * (the player left, the waystone or its world is gone, a chunk did not load) gives the paid {@code fare} back.
     */
    private static void teleport(CoreUi coreUi, Player p, Waystone to, long fare) {
        Location base = to.block();
        if (base == null) {
            refund(coreUi, p, fare, "웨이스톤 이동 환불 (월드 없음)");
            WaystoneSounds.refused(p);
            Messages.send(p, "웨이스톤 '" + to.name() + "'이(가) 있는 월드가 열려 있지 않습니다.");
            return;
        }
        World world = base.getWorld();
        List<CompletableFuture<Chunk>> loads = new ArrayList<>();
        for (int cx = (to.x() - 1) >> 4; cx <= (to.x() + 1) >> 4; cx++) {
            for (int cz = (to.z() - 1) >> 4; cz <= (to.z() + 1) >> 4; cz++) loads.add(world.getChunkAtAsync(cx, cz));
        }
        CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new)).whenComplete((loaded, error) -> {
            Runnable next = () -> arrive(coreUi, p, to, fare, error);
            if (Bukkit.isPrimaryThread()) next.run();
            else if (coreUi.isEnabled()) Bukkit.getScheduler().runTask(coreUi, next);
            else refund(coreUi, p, fare, "웨이스톤 이동 환불 (서버 종료)");
        });
    }

    /** The chunks are loaded (or failed to): checks again, then teleports. Main thread. */
    private static void arrive(CoreUi coreUi, Player p, Waystone to, long fare, @Nullable Throwable loadError) {
        if (!p.isOnline()) {
            refund(coreUi, p, fare, "웨이스톤 이동 환불 (접속 종료)");
            return;
        }
        if (loadError != null) {
            coreUi.getLogger().log(Level.WARNING, "Could not load the chunks of waystone " + to.key(), loadError);
            refund(coreUi, p, fare, "웨이스톤 이동 환불 (청크 불러오기 실패)");
            WaystoneSounds.refused(p);
            Messages.send(p, "웨이스톤 '" + to.name() + "'(으)로 이동하지 못했습니다." + (fare > 0 ? " 요금은 돌려드렸습니다." : ""));
            return;
        }
        if (Waystones.get(to.key()) == null) {
            refund(coreUi, p, fare, "웨이스톤 이동 환불 (웨이스톤 사라짐)");
            WaystoneSounds.refused(p);
            Messages.send(p, "웨이스톤 '" + to.name() + "'이(가) 사라져서 이동할 수 없습니다." + (fare > 0 ? " 요금은 돌려드렸습니다." : ""));
            return;
        }
        Location arrival = Waystones.arrival(to);
        if (arrival == null) {
            refund(coreUi, p, fare, "웨이스톤 이동 환불 (월드 없음)");
            WaystoneSounds.refused(p);
            Messages.send(p, "웨이스톤 '" + to.name() + "'이(가) 있는 월드가 열려 있지 않습니다.");
            return;
        }
        WaystoneSounds.leave(p.getLocation());
        p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.4);
        p.teleportAsync(arrival, PlayerTeleportEvent.TeleportCause.PLUGIN).thenAccept(done -> {
            if (!done) {
                refund(coreUi, p, fare, "웨이스톤 이동 환불 (이동 실패)");
                if (p.isOnline()) WaystoneSounds.refused(p);
                if (p.isOnline()) Messages.send(p, "이동하지 못했습니다." + (fare > 0 ? " 요금은 돌려드렸습니다." : ""));
                return;
            }
            if (!p.isOnline()) return;
            WaystoneSounds.arrive(p);
            p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, p.getLocation().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.05);
            Messages.send(p, coins("웨이스톤 '" + to.name() + "'(으)로 이동했습니다." + (fare > 0 ? " (-" + silver(fare) + ")" : "")));
            // 퀘스트: 오피만 만들 수 있는 퍼블릭 웨이스톤만 센다 (플레이어가 같은 이름을 붙여 속일 수 없게).
            if (to.access() == Waystones.Access.PUBLIC)
                org.crebs.coreui.menu.kokonut.QuestHooks.progress(p.getUniqueId(), "waystone_travel:" + to.name(), 1);
        });
    }

    /** Gives a paid fare back; while the plugin is shutting down it can only be logged for an operator. */
    private static void refund(CoreUi coreUi, Player p, long fare, String reason) {
        if (fare <= 0) return;
        if (!coreUi.isEnabled()) {
            coreUi.getLogger().severe("Waystone fare not refunded (plugin disabled), refund by hand: "
                    + p.getName() + " (" + p.getUniqueId() + ") $" + fare + " - " + reason);
            return;
        }
        org.crebs.coreui.menu.kokonut.WaystoneFares.refund(coreUi, p.getUniqueId(), fare, reason);
    }

    /** Free on this server: by config, or the proxy says this is a free server (spawn). */
    private static boolean freeHere(CoreUi coreUi) {
        String server = null;
        if (coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                server = org.crebs.coreui.menu.kokonut.NetworkBridge.currentServer(coreUi.getServer());
            } catch (LinkageError olderCore) {
                // unknown
            }
        }
        return Waystones.fares().freeOn(server);
    }

    /** "$1,200". */
    static String silver(long amount) {
        return String.format("$%,d", amount);
    }

    /** {@code text} with its coin signs white (the rest inherits the message colour). */
    static Component coins(String text) {
        return org.crebs.coreui.menu.shipping.ShippingTotals.coins(text, null);
    }

    /** Canvas text whose coin signs stay white (a coin glyph is multiplied by its text colour). */
    private static void coinText(VanillaCanvas c, String text, int x, int y, TextColor color) {
        Component line = org.crebs.coreui.menu.shipping.ShippingTotals.coins(text, color);
        int w = org.crebs.coreui.menu.render.TextWidths.width(line);
        c.b.label("coin" + x + "_" + y, line).position(x, y).size(Math.max(1, w), 9).add();
    }

    static int maxScroll(List<Waystone> list) {
        return Math.max(0, list.size() - ROWS);
    }

    /** One frame; pure apart from the callbacks, so tests and the preview tool can build it. */
    public static CoreMenu build(Map<String, Glyph> g, List<Waystone> list, Viewer viewer, State state,
                                 Waystones.Fares fares, boolean freeHere, boolean canEdit, Actions act) {
        VanillaCanvas c = new VanillaCanvas(g, ID, "웨이스톤", WIDTH, HEIGHT);
        c.image(PANEL, 0, 0);
        c.text("웨이스톤", 8, 6, LABEL);
        c.right("이동 가능 " + list.size() + "개", WIDTH - 8, 6, HINT);

        Waystone picked = null;
        for (Waystone w : list) if (w.key().equals(state.chosen())) picked = w;
        if (picked == null) for (Waystone w : list) if (!w.key().equals(state.from())) { picked = w; break; }
        if (picked == null && !list.isEmpty()) picked = list.getFirst();
        Waystone chosen = picked;
        Waystone from = null;
        for (Waystone w : list) if (w.key().equals(state.from())) from = w;

        int maxScroll = maxScroll(list);
        int scroll = state.scroll() >= 0 ? Math.clamp(state.scroll(), 0, maxScroll)
                : Math.clamp(chosen == null ? 0 : list.indexOf(chosen) - (ROWS - 1), 0, maxScroll);
        for (int i = 0; i < ROWS && scroll + i < list.size(); i++) {
            Waystone w = list.get(scroll + i);
            int index = scroll + i;
            int y = GRID_Y + i * ROW_H;
            boolean on = w == chosen, here = w.key().equals(state.from());
            c.image(on ? ROW + "_on" : ROW, LIST_X, y);
            if (here) c.image("travel/ui/here", LIST_X + 4, y + 5, on ? ON_HERE : ROW_HERE);
            String distance = distance(w, viewer);
            int right = LIST_X + ROW_W - 4;
            c.right(distance, right, y + 5, on ? ON_DIM : ROW_TEXT);
            c.fitted(w.name(), LIST_X + NAME_X, y + 5, right - c.width(distance) - 6 - (LIST_X + NAME_X), on ? ON_TEXT : ROW_TEXT);
            c.click(LIST_X, y, ROW_W, ROW_H, on ? p -> { } : p -> {
                WaystoneSounds.select(p, index);
                act.go(p, state.choose(w.key()));
            }, rowTip(w, here, distance));
        }
        // Up / down a page; dark when there is nothing more that way.
        boolean up = scroll > 0, down = scroll < maxScroll;
        c.image(up ? "waystone/ui/arrow_up" : "waystone/ui/arrow_up_off", ARROW_X, UP_Y);
        c.image(down ? "waystone/ui/arrow_down" : "waystone/ui/arrow_down_off", ARROW_X, DOWN_Y);
        c.click(ARROW_X, UP_Y, ARROW_W, ARROW_H, up ? p -> {
            WaystoneSounds.scroll(p);
            act.go(p, state.scroll(Math.max(0, scroll - ROWS)));
        } : p -> { }, tip(up ? "위로" : "맨 위입니다"));
        c.click(ARROW_X, DOWN_Y, ARROW_W, ARROW_H, down ? p -> {
            WaystoneSounds.scroll(p);
            act.go(p, state.scroll(Math.min(maxScroll, scroll + ROWS)));
        } : p -> { }, tip(down ? "아래로" : "맨 아래입니다"));

        if (chosen == null) {
            c.text("활성화한 웨이스톤이 없습니다", INFO_X, INFO_Y, HINT);
            c.button("이동", BUTTON_X, BUTTON_Y, null, tip("이동할 웨이스톤이 없습니다"));
            return c.build();
        }
        if (canEdit && from != null) {
            Waystone at = from;
            c.button("설정", SETTINGS_X, BUTTON_Y, act::settings, tip("'" + at.name() + "' 설정 (지금 서 있는 웨이스톤)"));
        }
        int textWidth = (canEdit && from != null ? SETTINGS_X : BUTTON_X) - 6 - INFO_X;
        c.fitted(chosen.name() + (chosen.access() == Waystones.Access.NORMAL ? "" : " (" + chosen.access().label + ")"),
                INFO_X, INFO_Y, textWidth, LABEL);
        c.fitted(chosen.x() + ", " + chosen.y() + ", " + chosen.z() + " · " + chosen.world(), INFO_X, INFO_Y + 12, textWidth, HINT);
        if (chosen.key().equals(state.from())) {
            if (list.size() == 1) c.fitted("다른 웨이스톤을 활성화하면 이동할 수 있습니다", INFO_X, INFO_Y + 23, textWidth, HINT);
            c.button("현재 위치", BUTTON_X, BUTTON_Y, null, tip("지금 이 웨이스톤 앞에 있습니다"));
            return c.build();
        }
        // The fare is measured from the waystone the screen was opened at (always in the list: it is activated).
        long fare = from == null ? (freeHere ? 0 : fares.otherWorld()) : fares.between(from, chosen, freeHere);
        String fareText = fare > 0 ? "요금 " + silver(fare)
                : freeHere ? "요금 무료 (이 서버에서는 무료)" : chosen.free() ? "요금 무료 (" + chosen.access().label + " 웨이스톤)" : "요금 무료";
        coinText(c, fareText, INFO_X, INFO_Y + 23, LABEL);
        c.button("이동", BUTTON_X, BUTTON_Y, p -> act.travel(p, chosen, fare), HoverEvent.showText(
                coins(chosen.name() + "(으)로 이동합니다" + (fare > 0 ? " (" + silver(fare) + ")" : ""))));
        return c.build();
    }

    /** "123m" in the viewer's world, "다른 월드" elsewhere. */
    static String distance(Waystone w, Viewer viewer) {
        if (!viewer.world().equals(w.world())) return "다른 월드";
        double dx = w.x() + 0.5 - viewer.x(), dz = w.z() + 0.5 - viewer.z();
        return Math.round(Math.sqrt(dx * dx + dz * dz)) + "m";
    }

    private static HoverEvent<Component> tip(String text) {
        return HoverEvent.showText(Component.text(text));
    }

    private static final TextColor GREY = TextColor.color(0xAAAAAA);

    private static HoverEvent<Component> rowTip(Waystone w, boolean here, String distance) {
        return HoverEvent.showText(Component.text(w.name() + (here ? " (현재 위치)" : "") + (w.access() == Waystones.Access.NORMAL ? "" : " (" + w.access().label + ")"))
                .append(Component.newline()).append(Component.text(w.x() + ", " + w.y() + ", " + w.z() + " · " + w.world(), GREY))
                .append(Component.newline()).append(Component.text("거리 " + distance, GREY)));
    }
}
