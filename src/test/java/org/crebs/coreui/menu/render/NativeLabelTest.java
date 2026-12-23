package org.crebs.coreui.menu.render;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.NativeControls;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The label of a vanilla dialog button: the client centres it by its whole advance, so that is 0 and the text sits round the middle. */
class NativeLabelTest {
    private static final Key SPACE = Key.key("coreui", "space");
    private static final Glyph ART = new Glyph("nickname/ui/btn_green", 96, 20, 14, 97, Glyph.ALL_OFFSETS);

    /** Where drawing stands after each piece, and the start and end of the button's text. */
    private static final class Pen {
        float x, start = Float.NaN, end;

        void draw(Component component, Key font, String text) {
            if (component.font() != null) font = component.font();
            if (component instanceof TextComponent piece && !piece.content().isEmpty()) {
                if (SPACE.equals(font)) {
                    for (char c : piece.content().toCharArray()) x += c == '\uE101' ? -1 : 1;
                } else {
                    boolean own = piece.content().equals(text);
                    if (own) start = x;
                    x += TextWidths.exactWidth(Component.text(piece.content()));
                    if (own) end = x;
                }
            }
            for (Component child : component.children()) draw(child, font, text);
        }
    }

    private static void assertCentred(String text) {
        Pen pen = new Pen();
        pen.draw(MenuRenderer.nativeLabel(new NativeControls.Button(text, NamedTextColor.WHITE, (Glyph) null, 58, (p, typed) -> { })), null, text);
        assertEquals(0, pen.x, 1e-4, text + ": the label must advance 0 px");
        assertEquals(0, (pen.start + pen.end) / 2, 0.5, text + ": middle of the text");
    }

    @Test
    void theTextIsCentredWhateverItsWidth() {
        // The buttons there are: waystone settings, then the nickname form.
        for (String text : List.of("일반", "프라이빗", "마을", "퍼블릭", "▶일반", "▶프라이빗", "▶마을", "▶퍼블릭", "이름 저장", "허용 추가", "허용 제거", "목록으로",
                "취소", "중복 확인하기", "확인 중…", "변경 중…", "이 이름으로 변경")) assertCentred(text);
        // Widths that end in every fraction the font has, so the invisible pad after the text takes every length.
        for (int letters = 1; letters <= 12; letters++)
            for (String rest : List.of("", " ", ".", "1", "A", "i", "$")) assertCentred("가".repeat(letters) + rest);
    }

    @Test
    void drawnArtStartsAtTheButtonsLeftEdge() {
        var button = new NativeControls.Button("이 이름으로 변경", NamedTextColor.WHITE, ART, 96, (p, typed) -> { });
        var pieces = MenuRenderer.nativeLabel(button).children();
        assertEquals("\uE101".repeat(48), ((TextComponent) pieces.getFirst()).content());
    }
}
