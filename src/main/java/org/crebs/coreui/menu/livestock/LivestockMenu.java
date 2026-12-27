package org.crebs.coreui.menu.livestock;

import kr.gomsv.kokonutCore.api.livestock.LivestockView;
import kr.gomsv.kokonutCore.api.livestock.LivestockView.Animal;
import kr.gomsv.kokonutCore.api.livestock.LivestockView.Owned;
import kr.gomsv.kokonutCore.api.livestock.LivestockView.Product;
import kr.gomsv.kokonutCore.api.livestock.LivestockView.Target;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.vanilla.VanillaCanvas;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

import static org.crebs.coreui.menu.vanilla.VanillaCanvas.HINT;
import static org.crebs.coreui.menu.vanilla.VanillaCanvas.LABEL;

/**
 * Livestock screens in the vanilla container style, opened by Kokonut-Contents through {@link LivestockView}:
 * <ul>
 *   <li>{@link #animal}: one registered animal — affection, petted today, the waiting product. The owner also gets
 *       the villager harvest switch and 등록 해제, which asks once more.</li>
 *   <li>{@link #targets}: the animals an automatic collector can be pointed at; choosing a row selects it, 지정 sets it.</li>
 *   <li>{@link #owned}: every animal the viewer has registered ({@code /가축}); read only.</li>
 * </ul>
 * Contents owns every rule: these screens only show what they were given and hand presses back. The panels are the
 * waystone screen's ({@code tools/waystone_art.py}); coordinates must match them.
 */
public final class LivestockMenu {
    static final String ID = "kokonut-livestock";
    static final int WIDTH = 252, HEIGHT = 90, LIST_HEIGHT = 136;
    static final String PANEL = "waystone/ui/settings_252_90", LIST_PANEL = "waystone/ui/panel_252_136_arrows";
    static final String ROW = "waystone/ui/row_218", SLOT = "furniture/ui/slot";
    /** Vanilla icons only fit where y % 9 == 2. */
    static final int ICON_Y = 20, PRODUCT_Y = 47, TEXT_X = 32;
    static final int RIGHT_X = WIDTH - 8 - VanillaCanvas.BUTTON_W, LEFT_X = RIGHT_X - 2 - VanillaCanvas.BUTTON_W, BUTTON_Y = 64;
    static final int LIST_X = 9, LIST_Y = 19, ROW_W = 218, ROW_H = 18, ROWS = 4;
    static final int ARROW_X = LIST_X + ROW_W + 3, ARROW_W = 14, ARROW_H = 36, UP_Y = LIST_Y - 1, DOWN_Y = UP_Y + ARROW_H + 2;
    static final TextColor BAD = TextColor.color(0xB02020), GOOD = TextColor.color(0x2E7D1F),
            ROW_TEXT = TextColor.color(0x2E2618), ON_TEXT = TextColor.color(0xFFFFFF), ON_DIM = TextColor.color(0xE0CA9F);

    private LivestockMenu() {
    }

    /** False while the glyphs are not loaded. */
    private static boolean ready(Map<String, Glyph> g) {
        for (String id : List.of(PANEL, LIST_PANEL, ROW, ROW + "_on", SLOT, "furniture/ui/button_50", "furniture/ui/button_50_off",
                "waystone/ui/arrow_up", "waystone/ui/arrow_up_off", "waystone/ui/arrow_down", "waystone/ui/arrow_down_off",
                "menu/ui/unknown_item")) {
            if (!g.containsKey(id)) return false;
        }
        return true;
    }

    private static void press(Player player) {
        player.playSound(player, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, .4f, 1f);
    }

    // ---- one animal ----

    /** What the animal screen's buttons do; {@code confirm}: whether 등록 해제 was pressed once. */
    public interface AnimalActions {
        void share(Player p, boolean shared);
        void confirm(Player p, boolean confirm);
        void unregister(Player p);
    }

    public static boolean animal(CoreUi coreUi, Player player, Animal animal, LivestockView.Actions actions) {
        if (!ready(coreUi.getGlyphs().all())) return false;
        show(coreUi, player, animal, actions, false);
        return true;
    }

    private static void show(CoreUi coreUi, Player player, Animal animal, LivestockView.Actions actions, boolean confirm) {
        if (!player.isOnline()) return;
        coreUi.open(player, build(coreUi.getGlyphs().all(), animal, confirm, new AnimalActions() {
            public void share(Player p, boolean shared) {
                press(p);
                actions.share(p, shared); // Contents opens the screen again with the new value
            }

            public void confirm(Player p, boolean next) {
                press(p);
                show(coreUi, p, animal, actions, next);
            }

            public void unregister(Player p) {
                press(p);
                coreUi.close(p);
                actions.unregister(p);
            }
        }));
    }

    /** One frame; pure apart from the callbacks, so tests and the preview tool can build it. */
    public static CoreMenu build(Map<String, Glyph> g, Animal a, boolean confirm, AnimalActions act) {
        VanillaCanvas c = new VanillaCanvas(g, ID, "가축", WIDTH, HEIGHT);
        c.image(PANEL, 0, 0);
        int owner = c.width(a.owner());
        c.right(a.owner(), WIDTH - 8, 6, HINT);
        c.fitted(a.name(), 8, 6, WIDTH - 24 - owner, LABEL);

        c.image(SLOT, 8, ICON_Y - 1);
        icon(c, a.species() + "_spawn_egg", 9, ICON_Y);
        c.text("호감도 " + a.affection() + " / " + a.limit(), TEXT_X, ICON_Y - 1, a.affection() < 0 ? BAD : LABEL);
        if (a.crowded()) c.right("밀집", WIDTH - 8, ICON_Y - 1, BAD);
        c.text(a.petted() ? "쓰다듬기 완료" : "쓰다듬기 전", TEXT_X, ICON_Y + 9, a.petted() ? GOOD : HINT);

        c.image(SLOT, 8, PRODUCT_Y - 1);
        if (a.product() != null) icon(c, a.product().icon(), 9, PRODUCT_Y);
        c.fitted(a.product() == null ? "생산품 없음" : a.product().name(), TEXT_X, PRODUCT_Y + 4, WIDTH - 8 - TEXT_X, a.product() == null ? HINT : LABEL);

        if (!a.mine()) return c.build();
        if (confirm) {
            c.text("등록을 해제할까요?", 8, BUTTON_Y + 6, BAD);
            c.button("해제", LEFT_X, BUTTON_Y, act::unregister, tip("등록 해제"));
            c.button("취소", RIGHT_X, BUTTON_Y, p -> act.confirm(p, false), tip("취소"));
            return c.build();
        }
        c.text("주민 수확 " + (a.shared() ? "허용" : "차단"), 8, BUTTON_Y + 6, a.shared() ? GOOD : HINT);
        c.button(a.shared() ? "수확 차단" : "수확 허용", LEFT_X, BUTTON_Y, p -> act.share(p, !a.shared()), tip("주민 수확 " + (a.shared() ? "차단" : "허용")));
        c.button("등록 해제", RIGHT_X, BUTTON_Y, a.product() == null ? p -> act.confirm(p, true) : null,
                tip(a.product() == null ? "등록 해제" : "생산품을 먼저 수확해 주세요"));
        return c.build();
    }

    // ---- collector targets ----

    /** {@code chosen}: the highlighted row (null = none); {@code scroll}: first visible row. */
    public record State(@Nullable UUID chosen, int scroll) {
    }

    public interface TargetActions {
        void go(Player p, State next);
        void set(Player p, UUID id);
    }

    public static boolean targets(CoreUi coreUi, Player player, List<Target> targets, @Nullable UUID selected, BiConsumer<Player, UUID> choose) {
        if (!ready(coreUi.getGlyphs().all())) return false;
        int at = 0;
        for (int i = 0; i < targets.size(); i++) if (targets.get(i).id().equals(selected)) at = i;
        show(coreUi, player, List.copyOf(targets), selected, choose, new State(selected, Math.max(0, at - ROWS + 1)));
        return true;
    }

    private static void show(CoreUi coreUi, Player player, List<Target> targets, @Nullable UUID selected, BiConsumer<Player, UUID> choose, State state) {
        if (!player.isOnline()) return;
        coreUi.open(player, build(coreUi.getGlyphs().all(), targets, selected, state, new TargetActions() {
            public void go(Player p, State next) {
                press(p);
                show(coreUi, p, targets, selected, choose, next);
            }

            public void set(Player p, UUID id) {
                press(p);
                coreUi.close(p);
                choose.accept(p, id);
            }
        }));
    }

    public static CoreMenu build(Map<String, Glyph> g, List<Target> targets, @Nullable UUID selected, State state, TargetActions act) {
        VanillaCanvas c = new VanillaCanvas(g, ID + "-targets", "자동 수집기", WIDTH, LIST_HEIGHT);
        c.image(LIST_PANEL, 0, 0);
        c.text("수집할 가축", 8, 6, LABEL);
        c.right(targets.size() + "마리", WIDTH - 8, 6, HINT);
        int max = Math.max(0, targets.size() - ROWS), scroll = Math.clamp(state.scroll(), 0, max);
        Target chosen = null;
        for (Target t : targets) if (t.id().equals(state.chosen())) chosen = t;
        for (int i = 0; i < ROWS && scroll + i < targets.size(); i++) {
            Target t = targets.get(scroll + i);
            boolean on = t == chosen;
            int y = LIST_Y + i * ROW_H, right = LIST_X + ROW_W - 4;
            c.image(on ? ROW + "_on" : ROW, LIST_X, y);
            icon(c, t.species() + "_spawn_egg", LIST_X + 2, y + 1);
            c.right(t.offset(), right, y + 5, on ? ON_DIM : ROW_TEXT);
            String affection = "호감도 " + t.affection();
            c.right(affection, right - 74, y + 5, on ? ON_DIM : ROW_TEXT);
            c.fitted((t.id().equals(selected) ? "▶ " : "") + t.name(), LIST_X + 22, y + 5, right - 74 - c.width(affection) - 6 - LIST_X - 22, on ? ON_TEXT : ROW_TEXT);
            c.click(LIST_X, y, ROW_W, ROW_H, on ? p -> { } : p -> act.go(p, new State(t.id(), scroll)), tip(t.name()));
        }
        arrows(c, scroll, max, (p, next) -> act.go(p, new State(state.chosen(), next)));

        int buttonY = 108;
        if (chosen == null) {
            c.button("지정", RIGHT_X, buttonY, null, tip("가축을 고르세요"));
            return c.build();
        }
        Target t = chosen;
        c.fitted(t.name(), 8, 97, RIGHT_X - 14, LABEL);
        // The icon needs y % 9 == 2.
        if (t.product() != null) icon(c, t.product().icon(), 9, 110);
        c.fitted(t.product() == null ? "생산품 없음" : t.product().name(), t.product() == null ? 8 : 30, 114, RIGHT_X - 36, t.product() == null ? HINT : LABEL);
        boolean same = t.id().equals(selected);
        c.button(same ? "지정됨" : "지정", RIGHT_X, buttonY, same ? null : p -> act.set(p, t.id()), tip(t.name()));
        return c.build();
    }

    // ---- the viewer's own animals ----

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy.MM.dd").withZone(ZoneId.of("Asia/Seoul"));

    public static boolean owned(CoreUi coreUi, Player player, List<Owned> animals, int limit) {
        if (!ready(coreUi.getGlyphs().all())) return false;
        show(coreUi, player, List.copyOf(animals), limit, new State(null, 0));
        return true;
    }

    private static void show(CoreUi coreUi, Player player, List<Owned> animals, int limit, State state) {
        if (!player.isOnline()) return;
        coreUi.open(player, build(coreUi.getGlyphs().all(), animals, limit, state, (p, next) -> {
            press(p);
            show(coreUi, p, animals, limit, next);
        }));
    }

    /** {@code go}: opens the list again with another row chosen or scrolled. */
    public static CoreMenu build(Map<String, Glyph> g, List<Owned> animals, int limit, State state, BiConsumer<Player, State> go) {
        VanillaCanvas c = new VanillaCanvas(g, ID + "-owned", "내 가축", WIDTH, LIST_HEIGHT);
        c.image(LIST_PANEL, 0, 0);
        c.text("내 가축", 8, 6, LABEL);
        c.right(animals.size() + " / " + limit + "마리", WIDTH - 8, 6, HINT);
        int max = Math.max(0, animals.size() - ROWS), scroll = Math.clamp(state.scroll(), 0, max);
        Owned chosen = null;
        for (Owned a : animals) if (a.id().equals(state.chosen())) chosen = a;
        for (int i = 0; i < ROWS && scroll + i < animals.size(); i++) {
            Owned a = animals.get(scroll + i);
            boolean on = a == chosen;
            int y = LIST_Y + i * ROW_H, right = LIST_X + ROW_W - 4;
            c.image(on ? ROW + "_on" : ROW, LIST_X, y);
            icon(c, a.species() + "_spawn_egg", LIST_X + 2, y + 1);
            String place = a.place() == null ? "위치 모름" : a.place();
            c.right(place, right, y + 5, on ? ON_DIM : ROW_TEXT);
            c.fitted(a.name(), LIST_X + 22, y + 5, right - c.width(place) - 6 - LIST_X - 22, on ? ON_TEXT : ROW_TEXT);
            c.click(LIST_X, y, ROW_W, ROW_H, on ? p -> { } : p -> go.accept(p, new State(a.id(), scroll)), tip(a.name()));
        }
        arrows(c, scroll, max, (p, next) -> go.accept(p, new State(state.chosen(), next)));
        if (animals.isEmpty()) {
            c.text("등록한 가축이 없습니다.", 8, 97, LABEL);
            c.text("포획망에서 푼 가축을 빈손 Shift+우클릭해 등록하세요.", 8, 114, HINT);
        } else if (chosen == null) {
            c.text("가축을 고르면 자세히 볼 수 있습니다.", 8, 97, HINT);
        } else {
            String day = DAY.format(Instant.ofEpochMilli(chosen.registeredAt())) + " 등록";
            c.right(day, WIDTH - 8, 97, HINT);
            c.fitted(chosen.name(), 8, 97, WIDTH - 24 - c.width(day), LABEL);
            c.text(chosen.place() == null ? "멀리 있거나 포획망에 담겨 있습니다." : "위치 " + chosen.place(), 8, 114, chosen.place() == null ? HINT : LABEL);
        }
        return c.build();
    }

    /** The list's 위로·아래로 buttons, one page at a time; {@code to} gets the new first row. */
    private static void arrows(VanillaCanvas c, int scroll, int max, BiConsumer<Player, Integer> to) {
        boolean up = scroll > 0, down = scroll < max;
        c.image(up ? "waystone/ui/arrow_up" : "waystone/ui/arrow_up_off", ARROW_X, UP_Y);
        c.image(down ? "waystone/ui/arrow_down" : "waystone/ui/arrow_down_off", ARROW_X, DOWN_Y);
        c.click(ARROW_X, UP_Y, ARROW_W, ARROW_H, up ? p -> to.accept(p, Math.max(0, scroll - ROWS)) : p -> { }, tip("위로"));
        c.click(ARROW_X, DOWN_Y, ARROW_W, ARROW_H, down ? p -> to.accept(p, Math.min(max, scroll + ROWS)) : p -> { }, tip("아래로"));
    }

    /** {@code key}: vanilla item key, or {@code nexo/<id>}; "?" when the pack has no such icon at this height. */
    private static void icon(VanillaCanvas c, String key, int x, int y) {
        if (!key.startsWith("nexo/")) {
            c.item(key, x, y);
            return;
        }
        Glyph glyph = c.g.get(key);
        c.image(glyph == null || !glyph.supportsOffset(Math.floorMod(y, 9)) ? "menu/ui/unknown_item" : key, x, y);
    }

    private static HoverEvent<Component> tip(String text) {
        return HoverEvent.showText(Component.text(text, NamedTextColor.WHITE));
    }
}
