package org.crebs.coreui.menu;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemNamesTest {
    @Test
    void vanillaNamesAreKorean() {
        assertEquals("겉날개", ItemNames.vanilla("elytra"));
        assertEquals("다이아몬드 투구", ItemNames.vanilla("diamond_helmet"));
        assertEquals("돌", ItemNames.vanilla("stone"));
        assertNull(ItemNames.own(Component.translatable("item.minecraft.elytra")));
    }

    @Test
    void ownNamesStayAndVanillaPartsInsideThemAreKorean() {
        assertEquals("탐험가 가방", ItemNames.own(Component.text("탐험가 ").append(Component.text("가방"))));
        assertEquals("겉날개", ItemNames.own(Component.empty().append(Component.translatable("item.minecraft.elytra"))));
    }
}
