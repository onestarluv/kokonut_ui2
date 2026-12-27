package org.crebs.coreui.menu.livestock;

import kr.gomsv.kokonutCore.api.livestock.LivestockView.Animal;
import kr.gomsv.kokonutCore.api.livestock.LivestockView.Owned;
import kr.gomsv.kokonutCore.api.livestock.LivestockView.Product;
import kr.gomsv.kokonutCore.api.livestock.LivestockView.Target;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Frames of the livestock screens, built offline with stand-in glyphs. */
class LivestockMenuTest {
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) {
            String id = (String) key;
            boolean single = id.startsWith("item/") || id.startsWith("nexo/");
            return new Glyph(id, 16, 16, 8, 16, single ? 1 << 2 : Glyph.ALL_OFFSETS);
        }
        @Override public boolean containsKey(Object key) { return true; }
    };
    private static final Player PLAYER = (Player) Proxy.newProxyInstance(LivestockMenuTest.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> null);

    private final List<String> calls = new ArrayList<>();
    private final LivestockMenu.AnimalActions actions = new LivestockMenu.AnimalActions() {
        public void share(Player p, boolean shared) { calls.add("share " + shared); }
        public void confirm(Player p, boolean confirm) { calls.add("confirm " + confirm); }
        public void unregister(Player p) { calls.add("unregister"); }
    };

    private CoreMenu animal(Product product, boolean mine, boolean confirm) {
        return LivestockMenu.build(GLYPHS, new Animal(new UUID(0, 1), "cow", "소", "코코넛", 9, 15, true, true, product, false, mine), confirm, actions);
    }

    private static boolean click(CoreMenu menu, int x, int y) {
        for (var element : menu.getElements()) {
            if (!(element instanceof HotspotElement spot)) continue;
            var b = spot.properties().bounds();
            if (x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height()) {
                spot.onClick().accept(PLAYER);
                return true;
            }
        }
        return false;
    }

    private static List<String> texts(CoreMenu menu) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    private static boolean unknownIcon(CoreMenu menu) {
        return menu.getElements().stream().anyMatch(e -> e instanceof GlyphElement g && g.toString().contains("unknown_item"));
    }

    @Test
    void ownerSharesAndConfirmsBeforeUnregistering() {
        var menu = animal(null, true, false);
        assertTrue(texts(menu).contains("호감도 9 / 15"));
        assertTrue(texts(menu).contains("밀집"));
        assertTrue(click(menu, LivestockMenu.LEFT_X + 5, LivestockMenu.BUTTON_Y + 5));
        assertTrue(click(menu, LivestockMenu.RIGHT_X + 5, LivestockMenu.BUTTON_Y + 5));
        var confirm = animal(null, true, true);
        assertTrue(click(confirm, LivestockMenu.RIGHT_X + 5, LivestockMenu.BUTTON_Y + 5));
        assertTrue(click(confirm, LivestockMenu.LEFT_X + 5, LivestockMenu.BUTTON_Y + 5));
        assertEquals(List.of("share true", "confirm true", "confirm false", "unregister"), calls);
    }

    @Test
    void waitingProductBlocksUnregistering() {
        var menu = animal(new Product("송로버섯", "nexo/truffle"), true, false);
        assertFalse(unknownIcon(menu));
        click(menu, LivestockMenu.RIGHT_X + 5, LivestockMenu.BUTTON_Y + 5);
        assertEquals(List.of(), calls);
    }

    @Test
    void othersOnlyLook() {
        assertFalse(click(animal(null, false, false), LivestockMenu.LEFT_X + 5, LivestockMenu.BUTTON_Y + 5));
        assertFalse(click(animal(null, false, false), LivestockMenu.RIGHT_X + 5, LivestockMenu.BUTTON_Y + 5));
    }

    @Test
    void targetIsSetOnlyByTheButton() {
        List<Target> list = new ArrayList<>();
        for (int i = 0; i < 6; i++) list.add(new Target(new UUID(0, i), "pig", "돼지" + i, i, "북 " + i, i == 2 ? new Product("송로버섯", "nexo/truffle") : null));
        var log = new LivestockMenu.TargetActions() {
            public void go(Player p, LivestockMenu.State next) { calls.add("go " + next.chosen().getLeastSignificantBits() + " " + next.scroll()); }
            public void set(Player p, UUID id) { calls.add("set " + id.getLeastSignificantBits()); }
        };
        var menu = LivestockMenu.build(GLYPHS, list, new UUID(0, 0), new LivestockMenu.State(new UUID(0, 2), 99), log);
        assertFalse(unknownIcon(menu));
        assertTrue(texts(menu).contains("돼지5"), "scroll is clamped to the last page");
        click(menu, LivestockMenu.LIST_X + 5, LivestockMenu.LIST_Y + LivestockMenu.ROW_H + 5);
        click(menu, LivestockMenu.RIGHT_X + 5, 113);
        assertEquals(List.of("go 3 2", "set 2"), calls);
        calls.clear();
        click(LivestockMenu.build(GLYPHS, list, new UUID(0, 2), new LivestockMenu.State(new UUID(0, 2), 0), log), LivestockMenu.RIGHT_X + 5, 113);
        assertEquals(List.of(), calls, "the current target cannot be set again");
    }

    @Test
    void ownedListScrollsAndShowsTheChosenAnimal() {
        List<Owned> list = new ArrayList<>();
        for (int i = 0; i < 15; i++) list.add(new Owned(new UUID(0, i), "cow", "소" + i, 1_766_600_000_000L, i == 13 ? "412, 58, -903" : null));
        java.util.function.BiConsumer<Player, LivestockMenu.State> go =
                (p, next) -> calls.add("go " + (next.chosen() == null ? "-" : next.chosen().getLeastSignificantBits()) + " " + next.scroll());
        var first = LivestockMenu.build(GLYPHS, list, 15, new LivestockMenu.State(null, 0), go);
        assertTrue(texts(first).contains("15 / 15마리"));
        assertTrue(texts(first).contains("위치 모름"));
        click(first, LivestockMenu.ARROW_X + 5, LivestockMenu.UP_Y + 5);
        click(first, LivestockMenu.ARROW_X + 5, LivestockMenu.DOWN_Y + 5);
        click(first, LivestockMenu.LIST_X + 5, LivestockMenu.LIST_Y + LivestockMenu.ROW_H + 5);
        assertEquals(List.of("go - 4", "go 1 0"), calls);
        var last = LivestockMenu.build(GLYPHS, list, 15, new LivestockMenu.State(new UUID(0, 13), 99), go);
        assertTrue(texts(last).contains("소14"), "scroll is clamped to the last page");
        assertTrue(texts(last).contains("위치 412, 58, -903"));
        assertTrue(texts(last).contains("2025.12.25 등록"));
    }

    @Test
    void emptyOwnedListExplainsHowToRegister() {
        var menu = LivestockMenu.build(GLYPHS, List.of(), 15, new LivestockMenu.State(null, 0), (p, next) -> calls.add("go"));
        assertTrue(texts(menu).contains("0 / 15마리"));
        assertTrue(texts(menu).contains("등록한 가축이 없습니다."));
        click(menu, LivestockMenu.LIST_X + 5, LivestockMenu.LIST_Y + 5);
        assertEquals(List.of(), calls);
    }
}
