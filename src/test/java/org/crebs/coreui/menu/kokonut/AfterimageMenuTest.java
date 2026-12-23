package org.crebs.coreui.menu.kokonut;

import org.bukkit.entity.Player;
import org.crebs.coreui.menu.CoreMenu;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.crebs.coreui.menu.kokonut.Frames.*;
import static org.junit.jupiter.api.Assertions.*;

/** Frames of the 잔상 screen and its name in the title line of the other 꾸미기 screens. */
class AfterimageMenuTest {
    private static final List<AfterimageMenu.Effect> EFFECTS = List.of(
            new AfterimageMenu.Effect("flame", "불꽃", "blaze_powder", true),
            new AfterimageMenu.Effect("heart", "하트", "red_dye", true),
            new AfterimageMenu.Effect("petal_display", "벚꽃 잎", "pink_petals", false));

    private static final class Log implements AfterimageMenu.Actions {
        final List<String> calls = new ArrayList<>();
        public void show(Player p, AfterimageMenu.Effect e) { calls.add("show " + e.id()); }
        public void page(Player p, int page) { calls.add("page " + page); }
        public void equip(Player p, AfterimageMenu.Effect e) { calls.add("equip " + e.id()); }
        public void unequip(Player p) { calls.add("unequip"); }
        public void titles(Player p) { calls.add("titles"); }
        public void colorNick(Player p) { calls.add("colorNick"); }
        public void damageSkin(Player p) { calls.add("damageSkin"); }
        public void close(Player p) { calls.add("close"); }
    }

    private static CoreMenu build(String equipped, AfterimageMenu.Effect shown, Log log) {
        return AfterimageMenu.build(ALL, new AfterimageMenu.View(null, EFFECTS, equipped, shown, 0, true, true), log);
    }

    @Test
    void listsEveryEffectAndLeadsBack() {
        Log log = new Log();
        CoreMenu menu = build("flame", EFFECTS.get(1), log);
        assertTrue(texts(menu).contains("2 / 3개"), texts(menu).toString());
        assertTrue(ids(menu).containsAll(List.of("wear/icon/flame", "wear/icon/heart", "wear/icon/petal_display_off", "wear/trail/heart", "wear/worn")));
        for (String text : List.of("칭호", "색 닉네임", "데미지 스킨", "불꽃", "벚꽃 잎")) click(menu, text);
        assertEquals(List.of("titles", "colorNick", "damageSkin", "show flame", "show petal_display"), log.calls);
    }

    @Test
    void aLockedEffectIsShownButNotEquipped() {
        Log log = new Log();
        CoreMenu locked = build(null, EFFECTS.get(2), log);
        assertTrue(ids(locked).contains("wear/trail/petal_display"));
        assertFalse(clickable(locked, "잠김"));
        CoreMenu usable = build("flame", EFFECTS.get(1), log);
        click(usable, "장착");
        click(usable, "해제");
        assertEquals(List.of("equip heart", "unequip"), log.calls);
        assertFalse(texts(build("heart", EFFECTS.get(1), log)).contains("장착"));
    }

    @Test
    void anEffectWithoutATrailPictureStillHasItsIcon() {
        var unknown = new AfterimageMenu.Effect("snow", "눈꽃", "snowball", true);
        var pack = glyphs(id -> id.contains("/snow") && id.startsWith("wear/") ? null : ALL.get(id));
        CoreMenu menu = AfterimageMenu.build(pack, new AfterimageMenu.View(null, List.of(unknown), null, unknown, 0, false, false), new Log());
        assertTrue(ids(menu).contains("item/snowball"));
        assertTrue(ids(menu).stream().noneMatch(id -> id.startsWith("wear/trail/")));
    }

    @Test
    void theOtherScreensNameItOnlyWhenGiven() {
        List<String> opened = new ArrayList<>();
        var view = new DamageSkinMenu.View(null, true, List.of(), 0, null, null, 0, true);
        DamageSkinMenu.Actions nothing = (DamageSkinMenu.Actions) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{DamageSkinMenu.Actions.class}, (proxy, method, args) -> null);
        assertFalse(texts(DamageSkinMenu.build(ALL, view, nothing)).contains("잔상"));
        click(DamageSkinMenu.build(ALL, view, p -> opened.add("afterimage"), nothing), "잔상");
        assertEquals(List.of("afterimage"), opened);
    }
}
