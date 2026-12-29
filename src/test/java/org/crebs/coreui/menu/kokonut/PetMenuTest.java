package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.pack.PetGlyphs;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.crebs.coreui.menu.kokonut.Frames.*;
import static org.junit.jupiter.api.Assertions.*;

class PetMenuTest {
    private static final PetMenu.Stats STATS = new PetMenu.Stats(Component.text("Lv.3"), Component.text("Lv.4"), 72, 100, 0.12, 200, 0, 100, 820, 500, 1500);

    private static PetMenu.Pet pet(String id, String nickname, boolean everything) {
        return new PetMenu.Pet(id, "wolf_spawn_egg", Component.text("레어", NamedTextColor.BLUE), Component.text("너구리"), nickname == null ? null : Component.text(nickname),
                List.of(Component.text("설명")), true, PetMenu.Status.READY, 0, STATS, everything ? 6 : 0, true, true, everything, everything, everything);
    }

    private static CoreMenu menu(PetMenu.Pet pet) {
        var pack = glyphs(id -> id.contains("other") ? null : id.startsWith("pet/model/") ? new Glyph(id, 120, 124, 8, 121, 1) : id.startsWith("pet/icon/")
                ? new Glyph(id, 20, 24, 8, 21, 1) : new Glyph(id, 16, 16, 8, 16));
        return PetMenu.build(pack, new PetMenu.View(List.of(pet), pet, 0), (PetMenu.Actions) Proxy.newProxyInstance(getClass(pet), new Class<?>[]{PetMenu.Actions.class}, (p, m, a) -> null));
    }

    private static ClassLoader getClass(Object of) {
        return of.getClass().getClassLoader();
    }

    @Test
    void thePetItselfStandsOnTheStageAndItsFaceInTheList() {
        CoreMenu menu = menu(pet("nm_Raccoon", "코코", false));
        var model = images(menu).stream().filter(i -> i.glyph().id().equals("pet/model/nm_raccoon")).findFirst().orElseThrow();
        assertEquals(0, model.bounds().y() % 9, "only drawn at the top of a text line");
        assertEquals(3, model.effect() & 7);
        assertEquals(DressingRoom.CENTRE + org.crebs.coreui.menu.style.Skin.MARGIN, model.bounds().x() + model.glyph().width() / 2);
        var ground = images(menu).stream().filter(i -> i.glyph().id().equals("wear/ground")).findFirst().orElseThrow();
        assertEquals(ground.bounds().y() + 13 + 14, model.bounds().y() + model.glyph().height() - (model.effect() >> 8 & 255), "its feet 14 px over the lower edge");
        assertStandsOnTheGround(menu, "pet/model/nm_raccoon");
        // The texts beside it lie in the corners the pet keeps out of.
        int left = DressingRoom.STAGE + org.crebs.coreui.menu.style.Skin.MARGIN, top = model.bounds().y() - (model.effect() >> 8 & 255);
        for (var label : labels(menu)) {
            var b = label.bounds();
            if (b.x() < left || b.y() < top || b.y() >= top + PetGlyphs.RIGHT_LINES) continue;
            assertTrue(b.x() + b.width() <= left + PetGlyphs.LEFT_TEXT && b.y() + 8 <= top + PetGlyphs.LEFT_LINES
                    || b.x() >= left + PetGlyphs.STAGE_WIDTH - PetGlyphs.RIGHT_TEXT && b.y() + 8 <= top + PetGlyphs.RIGHT_LINES, Frames.text(label));
        }
        var icon = images(menu).stream().filter(i -> i.glyph().id().equals("pet/icon/nm_raccoon")).findFirst().orElseThrow();
        assertEquals(1, icon.effect() >> 6 & 3);
        assertEquals(org.crebs.coreui.menu.style.Skin.HEAD_ROOM + 42, icon.bounds().y() - (icon.effect() >> 8 & 255));
        assertTrue(texts(menu).containsAll(List.of("코코", "너구리", "Lv.3", "소환 중", "72 / 100", "820 / 1,500", "+200%", "설명")));
    }

    @Test
    void aPetWithoutAModelKeepsItsEgg() {
        CoreMenu menu = menu(pet("other", null, false));
        assertEquals(2, ids(menu).stream().filter("item/wolf_spawn_egg"::equals).count());
    }

    @Test
    void everythingAPetCanDoFits() {
        CoreMenu menu = menu(pet("nm_raccoon", null, true));
        assertTrue(texts(menu).containsAll(List.of("이름", "스킨", "가방", "탑승", "신호봉", "회수하기", "반경 6칸")));
        assertFalse(texts(menu).contains("설명"), "no room: shown over the pet");
        labels(menu).forEach(label -> assertNotEquals(8, label.bounds().y() % 9, Frames.text(label) + " would be cut off"));
    }
}
