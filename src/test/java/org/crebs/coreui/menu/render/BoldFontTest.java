package org.crebs.coreui.menu.render;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Bold text in menus uses Galmuri's bold letters, never the client's doubled ones. */
class BoldFontTest {
    /** Every piece of text with the font and the boldness it ends up with. */
    private static List<String> pieces(Component component) {
        List<String> out = new ArrayList<>();
        pieces(Component.empty().font(Key.key("coreui", "text_4")).append(TextWidths.placed(component, 4)), null, false, out);
        return out;
    }

    private static void pieces(Component component, Key font, boolean bold, List<String> out) {
        if (component.font() != null) font = component.font();
        var own = component.decoration(TextDecoration.BOLD);
        if (own != TextDecoration.State.NOT_SET) bold = own == TextDecoration.State.TRUE;
        if (component instanceof TextComponent text && !text.content().isEmpty()) out.add(text.content() + " " + font.asString() + (bold ? " doubled" : ""));
        for (Component child : component.children()) pieces(child, font, bold, out);
    }

    @Test
    void boldTextTakesTheBoldFontOfItsLine() {
        assertEquals(List.of("불꽃  coreui:bold_4", "대장장이 coreui:bold_4", " Lv.3 coreui:text_4"),
                pieces(MiniMessage.miniMessage().deserialize("<bold><gradient:red:red></gradient><red>불꽃 </red>대장장이</bold> Lv.3")));
        assertEquals(List.of("굵게 coreui:bold_4", "보통 coreui:text_4", "다시 coreui:bold_4"),
                pieces(MiniMessage.miniMessage().deserialize("<bold>굵게<!bold>보통</!bold>다시")));
        assertEquals(List.of("그대로 coreui:text_4"), pieces(Component.text("그대로")));
    }

    @Test
    void largeTextHasItsOwnBoldFont() {
        assertEquals(List.of("칭호 coreui:big_bold_4"), pieces(TextWidths.big(MiniMessage.miniMessage().deserialize("<bold>칭호"))));
        assertEquals(List.of("칭호 coreui:big_4", "옆 coreui:text_4"),
                pieces(Component.empty().append(TextWidths.big(Component.text("칭호"))).append(Component.text("옆"))));
    }

    @Test
    void otherFontsAreLeftAlone() {
        Component glyph = Component.text("x").font(Key.key("nexo", "icons")).decorate(TextDecoration.BOLD);
        assertEquals(List.of("x nexo:icons doubled"), pieces(glyph));
    }

    @Test
    void boldTextIsMeasuredInItsOwnLetters() {
        Component bold = Component.text("Ab 가").decorate(TextDecoration.BOLD);
        assertEquals(5.625f + 5 + 3.125f + 7.5f, TextWidths.exactWidth(bold), 1e-4);
        assertEquals(2 * TextWidths.exactWidth(bold), TextWidths.exactWidth(TextWidths.big(bold)), 1e-4);
        assertEquals(9, TextWidths.exactWidth(Component.text("$").decorate(TextDecoration.BOLD)), 1e-4);
        String json = TextWidths.fontJson(3, true);
        assertTrue(json.indexOf("silver.png") < json.indexOf("galmuri11_bold.ttf") && json.indexOf("galmuri11_bold.ttf") < json.indexOf("galmuri11.ttf"), json);
    }
}
