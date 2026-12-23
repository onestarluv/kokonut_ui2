package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * kokonut_particle move effects, one of the 꾸미기 screens (see {@link TitleMenu}). Permissions ({@code particle.<id>}) and
 * the selection stay in kokonut_particle ({@link Afterimages}); this class only draws.
 *
 * Left: every effect as the particle it leaves, dimmed while locked; right: the player's character walking with the chosen
 * one behind ({@link DressingRoom}).
 */
public final class AfterimageMenu {
    static final String ID = "kokonut-afterimage";
    /** Tiles on a page, three in a row. */
    static final int CELLS = 18;
    private static final int LEFT = DressingRoom.LEFT, PAGE = DressingRoom.PAGE, TOP = DressingRoom.TOP;

    /** One effect as drawn. {@code icon} is a vanilla item key. */
    record Effect(String id, String name, String icon, boolean usable) {}

    interface Catalog {
        List<Effect> effects(Player player);
        /** Selected effect id, or null. */
        String selected(Player player);
        boolean select(Player player, String id);
        void clear(Player player);
    }

    /** Which other tabs exist and what they open; null = no tab. */
    record Tabs(Consumer<Player> titles, Consumer<Player> colorNick, Consumer<Player> damageSkin) {}

    record View(net.kyori.adventure.text.object.PlayerHeadObjectContents head, List<Effect> effects, String selectedId, Effect shown, int page, boolean colorTab, boolean skinTab) {
        int pages() {
            return Math.max(1, (effects.size() + CELLS - 1) / CELLS);
        }
    }

    private record State(int page, String shown) { }

    interface Actions {
        void show(Player p, Effect effect);
        void page(Player p, int page);
        void equip(Player p, Effect effect);
        void unequip(Player p);
        void titles(Player p);
        void colorNick(Player p);
        void damageSkin(Player p);
        void close(Player p);
    }

    private AfterimageMenu() {
    }

    public static boolean open(CoreUi coreUi, Catalog catalog, Player player, Tabs tabs) {
        var g = coreUi.getGlyphs().all();
        if (!DressingRoom.ready(g)) return false;
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1f);
        show(coreUi, catalog, tabs, player, new State(0, null));
        return true;
    }

    private static void show(CoreUi coreUi, Catalog catalog, Tabs tabs, Player player, State state) {
        if (!player.isOnline()) return;
        List<Effect> effects = catalog.effects(player);
        String selected = catalog.selected(player);
        int page = Math.clamp(state.page(), 0, Math.max(1, (effects.size() + CELLS - 1) / CELLS) - 1);
        Effect shown = pick(effects, page, state.shown(), selected);
        var g = coreUi.getGlyphs().all();
        View view = new View(MainMenu.head(player), effects, selected, shown, page,
                tabs.colorNick() != null, tabs.damageSkin() != null);
        State now = new State(page, shown == null ? null : shown.id());
        coreUi.open(player, build(g, view, new Actions() {
            public void show(Player p, Effect effect) { AfterimageMenu.show(coreUi, catalog, tabs, p, new State(now.page(), effect.id())); }
            public void page(Player p, int to) { AfterimageMenu.show(coreUi, catalog, tabs, p, new State(to, null)); }
            public void equip(Player p, Effect effect) {
                if (catalog.select(p, effect.id())) {
                    p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
                    org.crebs.coreui.Messages.send(p, effect.name() + " 잔상을 장착했습니다.");
                } else {
                    p.playSound(p, Sound.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 0.8f, 1f);
                    org.crebs.coreui.Messages.send(p, "이 잔상을 장착할 수 없습니다.");
                }
                AfterimageMenu.show(coreUi, catalog, tabs, p, now);
            }
            public void unequip(Player p) {
                catalog.clear(p);
                p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 0.9f);
                org.crebs.coreui.Messages.send(p, "잔상을 해제했습니다.");
                AfterimageMenu.show(coreUi, catalog, tabs, p, now);
            }
            public void titles(Player p) { tabs.titles().accept(p); }
            public void colorNick(Player p) { if (tabs.colorNick() != null) tabs.colorNick().accept(p); }
            public void damageSkin(Player p) { if (tabs.damageSkin() != null) tabs.damageSkin().accept(p); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** The kept choice, else the equipped effect on this page, else the page's first one. */
    static Effect pick(List<Effect> effects, int page, String wanted, String selected) {
        if (wanted != null) for (Effect e : effects) if (e.id().equals(wanted)) return e;
        List<Effect> rows = effects.subList(Math.min(effects.size(), page * CELLS), Math.min(effects.size(), (page + 1) * CELLS));
        if (selected != null) for (Effect e : rows) if (e.id().equals(selected)) return e;
        return rows.isEmpty() ? null : rows.getFirst();
    }

    static CoreMenu build(Map<String, Glyph> g, View v, Actions act) {
        TitleMenu.Canvas c = new TitleMenu.Canvas(g, ID, "잔상");
        TitleMenu.chrome(c, TitleMenu.Page.AFTERIMAGE, act::titles, v.colorTab() ? act::colorNick : null,
                v.skinTab() ? act::damageSkin : null, null, act::close);

        long usable = v.effects().stream().filter(Effect::usable).count();
        c.text("잔상", LEFT, TOP, INK);
        c.right(usable + " / " + v.effects().size() + "개", LEFT + PAGE, TOP, DIM);
        if (v.effects().isEmpty()) c.centered("등록된 잔상이 없습니다", LEFT, PAGE, 120, DIM);
        int from = v.page() * CELLS;
        for (int i = 0; i < CELLS && from + i < v.effects().size(); i++) {
            Effect e = v.effects().get(from + i);
            // Item icons only exist at y % 9 == 2: the tile's top + 3.
            int x = LEFT + i % 3 * 68, y = 44 + i / 3 * 36;
            boolean on = e.id().equals(v.selectedId());
            DressingRoom.tile(c, "64x32", x, y, v.shown() != null && v.shown().id().equals(e.id()));
            String icon = "wear/icon/" + e.id() + (e.usable() ? "" : "_off");
            if (g.containsKey(icon)) c.image(icon, x + 24, y + 3);
            else c.item(e.icon(), x + 24, y + 3);
            String name = TitleMenu.Canvas.cut(e.name(), 62);
            c.centered(name, x, 64, y + 21, on ? GREEN : e.usable() ? INK : DIM);
            if (on) c.image("wear/worn", x + 53, y + 2);
            c.click(x, y, 64, 32, p -> act.show(p, e), HoverEvent.showText(Component.text(e.name(), INK)
                    .append(Component.text(on ? "\n장착 중" : e.usable() ? "\n보유" : "\n잠김", DIM))));
        }
        DressingRoom.pager(c, v.page(), v.pages(), act::page);

        // The stage: a walk with the chosen effect, the buttons.
        Effect s = v.shown();
        DressingRoom.walk(c, v.head(), s != null ? s.id() : v.selectedId());
        if (s != null) c.centered(s.name(), DressingRoom.CENTRE - PAGE / 2, PAGE, 219, INK);
        boolean on = s != null && s.id().equals(v.selectedId());
        DressingRoom.buttons(c, s == null || on ? null : s.usable() ? "장착" : "잠김", s == null || on || !s.usable() ? null : p -> act.equip(p, s),
                v.selectedId() != null ? act::unequip : null);
        return c.b.build();
    }
}
