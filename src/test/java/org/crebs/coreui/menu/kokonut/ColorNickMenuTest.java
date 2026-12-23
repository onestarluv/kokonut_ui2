package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.nickname.NickColor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.render.TextWidths;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.crebs.coreui.menu.kokonut.Frames.*;
import static org.junit.jupiter.api.Assertions.*;

/** Frames of the 색 닉네임 screen, and the title line of the 칭호 screen. */
class ColorNickMenuTest {
    private static final List<NickColor> COLORS = NickColor.ALL;

    private static NickColor c(String id) {
        return NickColor.byId(id);
    }

    /** Records what the clicked hotspots asked for. */
    private static final class Log implements ColorNickMenu.Actions, TitleMenu.Actions {
        final List<String> calls = new ArrayList<>();
        public void select(Player p, NickColor color) { calls.add("select " + color); }
        public void page(Player p, int page) { calls.add("page " + page); }
        public void equip(Player p, NickColor color) { calls.add("equip " + color); }
        public void unequip(Player p) { calls.add("unequip"); }
        public void titles(Player p) { calls.add("titles"); }
        public void close(Player p) { calls.add("close"); }
        public void select(Player p, TitleMenu.Title title) { calls.add("select #" + title.id()); }
        public void search(Player p) { calls.add("search"); }
        public void clearSearch(Player p) { calls.add("clearSearch"); }
        public void equip(Player p, TitleMenu.Title title) { calls.add("equip #" + title.id()); }
        public void colorNick(Player p) { calls.add("colorNick"); }
        public void rim(Player p) { calls.add("rim"); }
        public void damageSkin(Player p) { calls.add("damageSkin"); }
    }

    private static CoreMenu color(List<NickColor> owned, NickColor equipped, NickColor selected, boolean ready, boolean busy, Log log) {
        return ColorNickMenu.build(ALL, new ColorNickMenu.View("코코넛", null, ready, busy, owned, equipped, selected, 0, true, true), log);
    }

    private static CoreMenu title(List<TitleMenu.Title> titles, Long equipped, TitleMenu.Title selected, boolean color, boolean skin, Log log) {
        return TitleMenu.build(ALL, new TitleMenu.View(Component.text("코코넛"), null, true, false, titles, titles, equipped, selected, 0, "", color, skin, true), log);
    }

    /** The swatch of a color: its own hotspot, by the tooltip. */
    private static HotspotElement swatch(CoreMenu menu, NickColor color) {
        return menu.getElements().stream().filter(HotspotElement.class::isInstance).map(HotspotElement.class::cast)
                .filter(h -> h.hover() != null && net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                        .serialize((Component) h.hover().asHoverEvent().value()).startsWith(color.label() + "\n")).findFirst().orElseThrow();
    }

    @Test
    void theTitleLineLeadsToTheOtherScreens() {
        Log log = new Log();
        CoreMenu menu = color(COLORS, null, c("black"), true, false, log);
        assertEquals(ColorNickMenu.ID, menu.getId());
        click(menu, "칭호");
        click(menu, "데미지 스킨");
        assertFalse(clickable(menu, "색 닉네임"), "the open screen is not a button");
        assertFalse(texts(menu).contains("잔상"), "no such plugin");
        assertEquals(List.of("titles", "damageSkin"), log.calls);
    }

    @Test
    void aDarkNameHasALightEdgeThatCanBeTurnedOff() {
        Log log = new Log();
        CoreMenu dark = color(COLORS, null, c("dark_blue"), true, false, log);
        var copies = labels(dark).stream().filter(l -> l.properties().label().color() != null && (l.properties().label().color().value() & 0xFFFFF0) == 0xB4C0C0).toList();
        assertEquals(8, copies.size());
        assertEquals(java.util.stream.IntStream.range(0xB4C0C8, 0xB4C0D0).boxed().toList(), copies.stream().map(l -> l.properties().label().color().value()).toList(), "large: a whole pixel each way");
        copies.forEach(copy -> assertEquals(copies.getFirst().bounds(), copy.bounds()));
        click(dark, "테두리");
        assertEquals(List.of("rim"), log.calls);

        CoreMenu plain = ColorNickMenu.build(ALL, new ColorNickMenu.View("코코넛", null, true, false, COLORS, null, c("dark_blue"), 0, true, false), log);
        assertTrue(labels(plain).stream().noneMatch(l -> l.properties().label().color() != null && (l.properties().label().color().value() & 0xFFFFF0) == 0xB4C0C0));
        assertTrue(clickable(plain, "테두리"), "to turn it on again");
        assertFalse(texts(color(COLORS, null, c("gold"), true, false, log)).contains("테두리"), "nothing dark, nothing to turn off");
        String quads = read(SHADER);
        assertTrue(quads.contains("CORE_RIM = ivec2(180, 192);"));
    }

    private static final java.nio.file.Path SHADER = java.nio.file.Path.of("src/main/resources/resource-pack/assets/coreui/shaders/include/stretch_quads.glsl");

    private static String read(java.nio.file.Path file) {
        try {
            return java.nio.file.Files.readString(file);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    @Test
    void everyColorHasASwatchOnOnePageAndCanBeTriedOn() {
        Log log = new Log();
        CoreMenu menu = color(COLORS.subList(0, 9), c("dark_blue"), c("dark_blue"), true, false, log);
        assertTrue(texts(menu).contains("9 / " + COLORS.size() + "개"));
        for (NickColor color : COLORS) swatch(menu, color).onClick().accept(PLAYER);
        assertEquals(COLORS.stream().map(color -> "select " + color).toList(), log.calls);
        assertEquals(1, ids(menu).stream().filter("wear/cell_on"::equals).count());
        assertEquals(1, ids(menu).stream().filter("wear/worn"::equals).count());
        assertEquals(COLORS.size() - 9, ids(menu).stream().filter("wear/cell"::equals).count(), "colors the player does not own are small");
        assertTrue(COLORS.size() <= ColorNickMenu.CELLS, "more colors than one page holds: check the pager");
        assertEquals(COLORS.size(), COLORS.stream().map(NickColor::label).distinct().count());
    }

    /** Every letter with its color, however the component is nested. */
    private static List<String> letters(Component component, TextColor inherited) {
        TextColor color = component.color() == null ? inherited : component.color();
        List<String> out = new ArrayList<>();
        if (component instanceof net.kyori.adventure.text.TextComponent text) for (char letter : text.content().toCharArray()) out.add(letter + " " + color);
        for (Component child : component.children()) out.addAll(letters(child, color));
        return out;
    }

    @Test
    void everyColorHasOneCellAndTheGradientsBeginOnARowOfTheirOwn() throws Exception {
        List<NickColor> shown = ColorNickMenu.GRID.stream().filter(java.util.Objects::nonNull).toList();
        assertEquals(NickColor.ALL.size(), shown.size());
        assertEquals(java.util.Set.copyOf(NickColor.ALL), java.util.Set.copyOf(shown));
        int first = ColorNickMenu.GRID.indexOf(shown.stream().filter(NickColor::gradient).findFirst().orElseThrow());
        assertEquals(0, first % 7);
        assertTrue(ColorNickMenu.GRID.subList(first, ColorNickMenu.GRID.size()).stream().allMatch(NickColor::gradient));
        assertEquals("fad3cf", shown.getFirst().id());
        assertEquals(List.of("white", "gray", "dark_gray", "black"), ColorNickMenu.GRID.subList(28, 32).stream().map(NickColor::id).toList());
        org.crebs.coreui.menu.Backdrop.assertSolid(color(COLORS, null, c("aqua"), true, false, new Log()));
    }

    @Test
    void theNameOverTheCharacterIsLargeAndInTheColor() {
        for (NickColor color : List.of(c("aqua"), c("a75a02"), c("gradient1"))) {
            CoreMenu menu = color(COLORS, null, color, true, false, new Log());
            var name = labels(menu).stream().filter(label -> text(label).equals("코코넛")).findFirst().orElseThrow();
            Component shown = name.properties().label();
            assertTrue(TextWidths.isBig(shown));
            assertEquals(letters(color.apply("코코넛"), null), letters(shown, null));
            assertEquals(DressingRoom.CENTRE + org.crebs.coreui.menu.style.Skin.MARGIN, name.bounds().x() + name.bounds().width() / 2, 1);
        }
    }

    @Test
    void aSwatchIsTheColorAndAGradientRunsThroughItsStops() {
        CoreMenu menu = color(COLORS, null, null, true, false, new Log());
        List<TextColor> tints = images(menu).stream().filter(image -> image.glyph().id().startsWith("wear/swatch_")).map(GlyphElement::tint).toList();
        assertTrue(tints.contains(NamedTextColor.AQUA));
        assertTrue(tints.contains(c("a75a02").first()));
        for (NickColor color : COLORS) assertTrue(tints.containsAll(List.of(color.first(), color.stops().getLast())), color.id());
        TextColor black = TextColor.color(0), white = TextColor.color(0xFFFFFF), red = TextColor.color(0xFF0000);
        assertEquals(black, ColorNickMenu.at(List.of(black, red, white), 0));
        assertEquals(red, ColorNickMenu.at(List.of(black, red, white), 0.5f));
        assertEquals(white, ColorNickMenu.at(List.of(black, red, white), 1));
    }

    @Test
    void theButtonsFollowTheSelection() {
        Log log = new Log();
        CoreMenu plain = color(COLORS, null, c("red"), true, false, log);
        click(plain, "장착");
        assertFalse(texts(plain).contains("해제"), "nothing to take off");
        CoreMenu other = color(COLORS, c("gold"), c("red"), true, false, log);
        click(other, "장착");
        click(other, "해제");
        assertEquals(List.of("equip red", "equip red", "unequip"), log.calls);
        CoreMenu on = color(COLORS, c("red"), c("red"), true, false, log);
        assertFalse(texts(on).contains("장착"));
        assertTrue(clickable(on, "해제"));
        CoreMenu locked = color(COLORS.subList(0, 3), c("black"), c("red"), true, false, log);
        assertFalse(clickable(locked, "미보유"), "trying on does not give it");
        assertTrue(clickable(locked, "해제"));
    }

    @Test
    void savingAndLoadingFramesOfferNoChange() {
        CoreMenu busy = color(COLORS, c("gold"), c("red"), true, true, new Log());
        assertTrue(texts(busy).contains("처리 중"));
        assertFalse(clickable(busy, "처리 중"));
        assertFalse(texts(busy).contains("해제"));
        CoreMenu loading = color(List.of(), null, null, false, false, new Log());
        assertTrue(texts(loading).contains("색상 정보를 불러오는 중입니다"));
        assertFalse(texts(loading).contains("장착"));
    }

    @Test
    void whatIsTriedOnStaysThenTheEquippedThenTheFirst() {
        assertEquals(c("white"), ColorNickMenu.pick(COLORS, c("white"), c("black")));
        assertEquals(c("dark_green"), ColorNickMenu.pick(COLORS, null, c("dark_green")));
        assertEquals(c("red"), ColorNickMenu.pick(List.of(c("red")), null, null));
        assertNull(ColorNickMenu.pick(List.of(), null, null));
    }

    @Test
    void titlesListAndWearTheChosenOne() {
        var gold = TitleMenu.Title.of(7, "<gold>개척자", "첫 발걸음");
        var plain = TitleMenu.Title.of(12, "손님", "");
        Log log = new Log();
        CoreMenu menu = title(List.of(gold, plain), 7L, plain, true, true, log);
        assertTrue(texts(menu).containsAll(List.of("2개", "개척자", "장착 중", "손님", "코코넛")));
        click(menu, "개척자");
        click(menu, "장착");
        click(menu, "해제");
        click(menu, "이름 · 초성으로 검색");
        click(menu, "색 닉네임");
        click(menu, "데미지 스킨");
        assertEquals(List.of("select #7", "equip #12", "unequip", "search", "colorNick", "damageSkin"), log.calls);

        CoreMenu worn = title(List.of(gold, plain), 7L, gold, false, false, log);
        assertEquals(2, texts(worn).stream().filter("개척자"::equals).count(), "in the list and over the character");
        assertTrue(texts(worn).contains("첫 발걸음"));
        assertFalse(texts(worn).contains("장착"));
        assertFalse(texts(worn).contains("색 닉네임"));
        assertFalse(texts(worn).contains("데미지 스킨"));

        CoreMenu none = title(List.of(), null, null, true, true, log);
        assertTrue(texts(none).containsAll(List.of("보유한 칭호가 없습니다", "코코넛")));
    }

    @Test
    void aTitleTooWideForTheStageBecomesSmaller() {
        var wide = TitleMenu.Title.of(1, "<gold>" + "아주 긴 칭호 이름 ".repeat(2), "");
        CoreMenu menu = title(List.of(wide), null, wide, true, true, new Log());
        for (var label : labels(menu)) assertTrue(label.bounds().x() >= 0 && label.bounds().x() + label.bounds().width() <= TitleMenu.WIDTH, text(label));
    }
}
