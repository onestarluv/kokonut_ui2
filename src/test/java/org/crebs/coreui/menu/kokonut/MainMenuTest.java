package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.*;
import org.crebs.coreui.menu.render.HoverFrame;
import org.crebs.coreui.menu.shop.ShopCatalog.Wallet;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The bottom bar menu, built offline with the bundled glyphs (tools/main_menu_art.py) at their registered sizes. */
class MainMenuTest {
    private static final File RES = new File("src/main/resources");
    private static final YamlConfiguration SIZES = YamlConfiguration.loadConfiguration(new File(RES, "bundled-glyphs.yml"));
    private static final Map<String, Glyph> GLYPHS = new HashMap<>() {
        @Override public Glyph get(Object key) {
            return computeIfAbsent((String) key, id -> {
                try {
                    var image = ImageIO.read(new File(RES, "bundled-glyphs/" + id + ".png"));
                    var entry = Objects.requireNonNull(SIZES.getConfigurationSection("glyphs." + id), "not in bundled-glyphs.yml: " + id);
                    int height = entry.getInt("height", image.getHeight()), mask = 0;
                    for (int offset : entry.getIntegerList("offsets")) mask |= 1 << offset;
                    int width = Math.round((float) image.getWidth() * height / image.getHeight());
                    return new Glyph(id, width, height, entry.getInt("ascent"), width + 1, mask == 0 ? Glyph.ALL_OFFSETS : mask);
                } catch (Exception missing) {
                    throw new AssertionError("missing glyph " + id, missing);
                }
            });
        }
    };
    private static final List<MainMenu.Link> LINKS = List.of(new MainMenu.Link("wiki", "위키", "menu/icon/wiki", "https://example.com"),
            new MainMenu.Link("minelist", "마인리스트", "menu/icon/minelist", null), new MainMenu.Link("discord", "디스코드", "menu/icon/discord", null));

    private static CoreMenu build(Component title, String name, Long mail, Wallet wallet) {
        return MainMenu.build(null, GLYPHS, new MainMenu.Info(name, title, mail, wallet, null, new int[64], LINKS));
    }

    private static CoreMenu usual(Long mail) {
        return build(Component.text("코코넛 수집가", NamedTextColor.GOLD), "핑퐁", mail, new Wallet(1234.5, 18, 7));
    }

    private static List<String> texts(CoreMenu menu) {
        return menu.getElements().stream().filter(LabelElement.class::isInstance)
                .map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList();
    }

    private static List<HotspotElement> cells(CoreMenu menu) {
        return menu.getElements().stream().filter(HotspotElement.class::isInstance).map(e -> (HotspotElement) e)
                .filter(e -> e.hover() instanceof HoverFrame.GlyphHover).toList();
    }

    private static Component lit(HotspotElement cell) {
        return ((HoverFrame.GlyphHover) cell.hover()).name();
    }

    @Test
    void everythingFitsTheCanvasAtAnOffsetItsGlyphHas() throws Exception {
        for (CoreMenu menu : List.of(usual(null), usual(3L), usual(42L), usual(500L),
                build(Component.text("아주 길고 긴 칭호를 가진 사람의 정말로 긴 칭호 이름입니다"), "가나다라마바사아", 1L, new Wallet(9_999_999_999.99, 999_999, 999_999)),
                build(null, "Player_With_16ch", null, null))) {
            org.crebs.coreui.menu.Backdrop.assertSolid(menu);
            for (var element : menu.getElements()) {
                var b = element.bounds();
                assertTrue(b.x() >= 0 && b.y() >= 0 && b.x() + b.width() <= menu.getWidth() && b.y() + b.height() <= MainMenu.HEIGHT, element + " leaves the canvas");
                if (element instanceof GlyphElement image)
                    assertTrue(image.glyph().supportsOffset(Math.floorMod(b.y(), 9)), image.glyph().id() + " at y " + b.y());
            }
        }
    }

    @Test
    void theBarHoldsAllNineMenusSideBySideWithTheSettingsLast() {
        CoreMenu menu = usual(null);
        assertTrue(texts(menu).containsAll(List.of("핑퐁", "코코넛 수집가")));
        assertTrue(texts(menu).stream().noneMatch(text -> text.contains("Shift")), "no filler text");
        List<HotspotElement> cells = cells(menu);
        List<String> names = List.of("이동", "도감", "숙련도", "꾸미기", "퀘스트", "우편함", "장비", "펫", "설정");
        assertEquals(names.size(), cells.size());
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            var cell = cells.get(i).bounds();
            assertTrue(menu.getElements().stream().filter(e -> e instanceof LabelElement
                            && PlainTextComponentSerializer.plainText().serialize(e.properties().label()).equals(name))
                    .allMatch(e -> e.bounds().x() >= cell.x() && e.bounds().x() + e.bounds().width() <= cell.x() + cell.width()), name + " in cell " + i);
            assertTrue(texts(menu).contains(name), name);
        }
        assertEquals(menu.getWidth(), cells.getFirst().bounds().x() + cells.getLast().bounds().x() + cells.getLast().bounds().width(), "the bar is centred");
        for (int i = 1; i < cells.size(); i++) {
            var left = cells.get(i - 1).bounds();
            assertEquals(left.x() + left.width(), cells.get(i).bounds().x(), "cells touch");
        }
    }

    @Test
    void theLitCellIsDrawnExactlyOverItsCell() {
        for (HotspotElement cell : cells(usual(3L))) {
            int argb = Objects.requireNonNull(lit(cell).shadowColor()).value();
            int x = argb >> 16 & 255 | (argb & 1) << 8, y = argb >> 8 & 255 | (argb & 128) << 1;
            assertEquals(cell.bounds().x() + HoverFrame.left(MainMenu.WIDTH + 2 * MainMenu.MARGIN) - 1, x, "measured from the 480 px in the middle");
            assertEquals(cell.bounds().y() - 1, y);
            assertEquals((MainMenu.HEIGHT + 8) / 9, argb >> 1 & 63, "canvas rows");
            Glyph glyph = GLYPHS.get(Objects.requireNonNull(lit(cell).font()).value().substring("custom/".length()));
            assertEquals(cell.bounds().width() + 2, glyph.width());
            assertEquals(cell.bounds().height() + 2, glyph.height());
        }
    }

    @Test
    void theLitMailCellLeavesItsBadgeFree() throws Exception {
        for (var entry : Map.of(3L, "3", 42L, "42", 500L, "99+").entrySet()) {
            CoreMenu menu = usual(entry.getKey());
            assertTrue(texts(menu).contains(entry.getValue()));
            var badge = menu.getElements().stream().filter(GlyphElement.class::isInstance).map(e -> (GlyphElement) e)
                    .filter(e -> e.glyph().id().startsWith("menu/bar/badge_")).findFirst().orElseThrow();
            HotspotElement cell = cells(menu).get(5);
            String id = lit(cell).font().value().substring("custom/".length());
            assertEquals("menu/bar/hover_mail_" + badge.glyph().width(), id);
            var art = ImageIO.read(new File(RES, "bundled-glyphs/" + id + ".png"));
            int left = badge.bounds().x() - cell.bounds().x() + 1, top = badge.bounds().y() - cell.bounds().y() + 1;
            for (int x = 0; x < badge.glyph().width(); x++)
                for (int y = 0; y < badge.glyph().height(); y++) assertEquals(0, art.getRGB(left + x, top + y) >>> 24);
            // Painted after the icon it overlaps: same text line, added later.
            var elements = menu.getElements();
            var icon = elements.stream().filter(e -> e instanceof GlyphElement g && g.glyph().id().equals("menu/bar/icon_mail")).findFirst().orElseThrow();
            assertEquals(icon.bounds().y() / 9, badge.bounds().y() / 9);
            assertTrue(elements.indexOf(badge) > elements.indexOf(icon));
        }
        assertTrue(cells(usual(0L)).stream().allMatch(cell -> !lit(cell).font().value().contains("mail_")));
    }

    /** The same names at the same place on the player's screen as in the 마을 and 파티 screens; canvases are centred. */
    @Test
    void theTabsStandWhereTheOtherScreensHaveThem() {
        var tabs = usual(null).getElements().stream().filter(e -> e.id().matches("tab\\d")).toList();
        assertEquals(List.of("메인 메뉴", "마을", "파티"), tabs.stream().map(e -> PlainTextComponentSerializer.plainText().serialize(e.properties().label())).toList());
        var book = new org.crebs.coreui.menu.book.BookCanvas(GLYPHS, "book", "책");
        book.chrome(p -> { }, MainMenu.tabs(MainMenu.Screen.PARTY, p -> { }, p -> { }, null));
        CoreMenu other = book.build();
        var there = other.getElements().stream().filter(e -> e.id().matches("tab\\d")).toList();
        for (int i = 0; i < 3; i++) {
            assertEquals(there.get(i).bounds().x() * 2 - other.getWidth(), tabs.get(i).bounds().x() * 2 - usual(null).getWidth(), "x from the middle");
            assertEquals(there.get(i).bounds().y(), tabs.get(i).bounds().y());
            assertEquals(there.get(i).bounds().width(), tabs.get(i).bounds().width(), "same size");
        }
    }

    @Test
    void balancesShowOnlyWhenKnown() {
        assertTrue(texts(usual(null)).containsAll(List.of("1,234.5", "18", "7")));
        CoreMenu unknown = build(null, "핑퐁", null, null);
        assertTrue(unknown.getElements().stream().noneMatch(e -> e instanceof GlyphElement g && g.glyph().id().startsWith("menu/bar/coin_")));
    }
}
