package org.crebs.coreui.menu.kokonut;

import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.crebs.coreui.menu.kokonut.Frames.*;
import static org.junit.jupiter.api.Assertions.*;

/** Frames of the 데미지 스킨 screen. */
class DamageSkinMenuTest {
    private static final List<DamageSkinMenu.Skin> SKINS = List.of(new DamageSkinMenu.Skin("breeze", "브리즈"),
            new DamageSkinMenu.Skin("default", "기본"), new DamageSkinMenu.Skin("heart", "하트"));

    /** Every UI glyph exists; the digits only for the skins in {@code withDigits}. */
    private static Map<String, Glyph> pack(Set<String> withDigits) {
        return glyphs(id -> id.startsWith("damage/") && !withDigits.contains(id.split("/")[2]) ? null
                : id.startsWith("damage/pop/") ? new Glyph(id, 22, 34, 8, 23) : new Glyph(id, 16, 16, 8, 16));
    }

    private static final class Log implements DamageSkinMenu.Actions {
        final List<String> calls = new ArrayList<>();
        public void select(Player p, DamageSkinMenu.Skin skin) { calls.add("select " + skin.id()); }
        public void page(Player p, int page) { calls.add("page " + page); }
        public void equip(Player p, DamageSkinMenu.Skin skin) { calls.add("equip " + skin.id()); }
        public void unequip(Player p) { calls.add("unequip"); }
        public void titles(Player p) { calls.add("titles"); }
        public void colorNick(Player p) { calls.add("colorNick"); }
        public void close(Player p) { calls.add("close"); }
    }

    private static CoreMenu build(Set<String> digits, boolean ready, List<DamageSkinMenu.Skin> owned, String equipped, DamageSkinMenu.Skin selected, boolean color, Log log) {
        return DamageSkinMenu.build(pack(digits), new DamageSkinMenu.View(null, ready, owned, 9, equipped, selected, 0, color), log);
    }

    @Test
    void theTitleLineLeadsBack() {
        Log log = new Log();
        CoreMenu menu = build(Set.of("breeze"), true, SKINS, null, SKINS.get(0), true, log);
        assertEquals(DamageSkinMenu.ID, menu.getId());
        assertTrue(texts(menu).containsAll(List.of("보유 스킨", "3 / 9개")));
        click(menu, "칭호");
        click(menu, "색 닉네임");
        assertFalse(clickable(menu, "데미지 스킨"));
        assertEquals(List.of("titles", "colorNick"), log.calls);
        assertFalse(texts(build(Set.of(), true, SKINS, null, null, false, log)).contains("색 닉네임"));
    }

    @Test
    void theNumbersOverTheZombieAreInTheChosenDigits() {
        CoreMenu menu = build(Set.of("breeze", "heart"), true, SKINS, "breeze", SKINS.get(2), false, new Log());
        List<String> popping = ids(menu).stream().filter(id -> id.startsWith("damage/pop/")).toList();
        assertEquals(String.join("", DressingRoom.NUMBERS).chars().mapToObj(digit -> "damage/pop/heart/" + (char) digit).toList(), popping);
        // Each tile shows its own digits; a skin without pictures still has its tile and the blow without a number.
        assertEquals(2 * DamageSkinMenu.PREVIEW.length(), ids(menu).stream().filter(id -> id.startsWith("damage/digit/")).count());
        CoreMenu missing = build(Set.of(), true, SKINS, null, SKINS.get(2), false, new Log());
        assertTrue(ids(missing).contains("wear/zombie"));
        assertTrue(ids(missing).stream().noneMatch(id -> id.startsWith("damage/")));
        assertTrue(texts(missing).contains("하트"));
    }

    @Test
    void theButtonsFollowTheSelection() {
        Log log = new Log();
        CoreMenu other = build(Set.of(), true, SKINS, "heart", SKINS.get(0), false, log);
        click(other, "장착");
        click(other, "해제");
        click(other, "기본");
        assertEquals(List.of("equip breeze", "unequip", "select default"), log.calls);
        CoreMenu on = build(Set.of(), true, SKINS, "breeze", SKINS.get(0), false, log);
        assertFalse(texts(on).contains("장착"));
        assertTrue(clickable(on, "해제"));
        assertEquals(1, ids(on).stream().filter("wear/worn"::equals).count());
        assertFalse(texts(build(Set.of(), true, SKINS, null, SKINS.get(0), false, log)).contains("해제"));
    }

    @Test
    void moreThanOnePageOfSkinsCanBeTurned() {
        List<DamageSkinMenu.Skin> all = new ArrayList<>();
        for (int i = 0; i < 14; i++) all.add(new DamageSkinMenu.Skin("s" + i, "스킨" + i));
        var first = new DamageSkinMenu.View(null, true, all, 14, null, all.get(0), 0, false);
        var second = new DamageSkinMenu.View(null, true, all, 14, null, all.get(12), 1, false);
        assertEquals(2, first.pages());
        assertTrue(clickable(DamageSkinMenu.build(pack(Set.of()), first, new Log()), "스킨11"));
        assertFalse(clickable(DamageSkinMenu.build(pack(Set.of()), first, new Log()), "스킨12"));
        CoreMenu last = DamageSkinMenu.build(pack(Set.of()), second, new Log());
        assertTrue(texts(last).contains("14 / 14개"));
        assertTrue(clickable(last, "스킨13"));
        assertFalse(clickable(last, "스킨11"));
    }

    @Test
    void loadingAndEmptyFramesSaySo() {
        CoreMenu loading = build(Set.of(), false, List.of(), null, null, false, new Log());
        assertTrue(texts(loading).contains("데미지 스킨 정보를 불러오는 중입니다"));
        assertFalse(clickable(loading, "준비 중"));
        assertTrue(texts(build(Set.of(), true, List.of(), null, null, false, new Log())).containsAll(List.of("0 / 9개", "보유한 데미지 스킨이 없습니다")));
    }

    @Test
    void pickKeepsSelectionThenEquippedThenFirst() {
        assertEquals("heart", DamageSkinMenu.pick(SKINS, 0, "heart", "default").id());
        assertEquals("default", DamageSkinMenu.pick(SKINS, 0, null, "default").id());
        assertEquals("breeze", DamageSkinMenu.pick(SKINS, 0, "gone", null).id());
        assertNull(DamageSkinMenu.pick(List.of(), 0, "heart", "heart"));
    }
}
