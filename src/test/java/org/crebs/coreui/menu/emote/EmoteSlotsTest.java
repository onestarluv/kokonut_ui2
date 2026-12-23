package org.crebs.coreui.menu.emote;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmoteSlotsTest {
    @Test
    void putsSwapsAndClearsWithoutTouchingTheOldSlots() {
        String[] old = {"a", "b", null, null, null, null, null, null};
        assertArrayEquals(new String[]{"a", "b", "c", null, null, null, null, null}, EmoteSlots.with(old, 2, "c"));
        assertArrayEquals(new String[]{"b", "a", null, null, null, null, null, null}, EmoteSlots.with(old, 0, "b"));
        assertArrayEquals(new String[]{null, "b", null, null, null, null, null, null}, EmoteSlots.with(old, 0, null));
        assertArrayEquals(new String[]{"a", "b", null, null, null, null, null, null}, old);
    }
}
