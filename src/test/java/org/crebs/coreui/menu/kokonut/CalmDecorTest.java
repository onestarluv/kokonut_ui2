package org.crebs.coreui.menu.kokonut;

import org.crebs.coreui.menu.kokonut.CalmDecor.Kind;
import org.crebs.coreui.menu.kokonut.PlayerSettings.Setting;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CalmDecorTest {
    @Test
    void sortsModelsByName() {
        for (String bird : List.of("scenes_pigeons_fly", "scenes_pigeons_ground", "scenes_pigeon1", "scenes_butterflies",
                "scenes_butterflies_circle", "scene_butterfly_white_static")) {
            assertEquals(Kind.BIRD, CalmDecor.kind(bird, true, false), bird);
            assertEquals(Kind.BIRD, CalmDecor.kind(bird, false, false), bird + " as a mob");
        }
        for (String up : List.of("town_bread", "port_guard", "scene_guards"))
            assertEquals(Kind.STANDING, CalmDecor.kind(up, true, false), up);
        for (String down : List.of("town_ne_sofa", "town_beach_nap", "port_angler", "town_band_drums",
                "hoffman", "agatha", "smith", "trader", "tavern_cook", "helen"))
            assertEquals(Kind.OTHER, CalmDecor.kind(down, true, false), down);
    }

    @Test
    void leavesPlayersPetsAndMobsAlone() {
        assertEquals(Kind.OTHER, CalmDecor.kind("smith", false, true), "a player dancing with the smith model");
        assertEquals(Kind.OTHER, CalmDecor.kind("scenes_butterflies", false, true));
        assertEquals(Kind.OTHER, CalmDecor.kind("mine_golem", false, false));
    }

    @Test
    void lowSpecIsOffAndItsPartsAreOnByDefault() {
        assertFalse(Setting.LOW_SPEC.defaultOn);
        for (Setting s : SettingsMenu.LOW) assertTrue(s.defaultOn, s.key);
        var rows = SettingsMenu.rows(true);
        assertEquals(Setting.LOW_SPEC, rows.getFirst());
        assertNull(rows.getLast());
        for (Setting s : Setting.values()) {
            int places = (rows.contains(s) && SettingsMenu.Group.of(s) == null ? 1 : 0) + (SettingsMenu.LOW.contains(s) ? 1 : 0)
                    + (int) java.util.Arrays.stream(SettingsMenu.Group.values()).filter(g -> g.settings.contains(s) && rows.contains(g.settings.getFirst())).count();
            assertEquals(1, places, s.key + " can be changed in exactly one place");
        }
        var values = PlayerSettings.parse("sell_price=1,low_spec=1,low_birds=0");
        assertEquals(Map.of(Setting.SELL_PRICE, true, Setting.LOW_SPEC, true, Setting.LOW_BIRDS, false), values);
        assertEquals(values, PlayerSettings.parse(PlayerSettings.format(values)));
    }
}
