package org.crebs.coreui.menu;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Vanilla dialog widgets placed under a menu's canvas: text fields (one per line), then the buttons in a grid. Only
 * real widgets can be typed into, and only a dialog button sends what was typed, so a menu with a text field needs
 * both. The client stacks them below the canvas in a fixed column (DialogScreen: body, inputs, buttons, 10 px apart,
 * centred), which {@link #fieldTop}, {@link #buttonsTop} and {@link #menuX} reproduce so the canvas art can leave
 * room for them. Image glyphs of such a menu may reach below its height to draw the panel behind the widgets.
 *
 * <p>A button's {@code art} glyph (with ascent 14, so it starts at the button's top) is drawn as part of its label
 * and covers the vanilla button; {@code text} is centred on it. Clicks run on the main thread with the typed text
 * of every field by key.
 */
public record NativeControls(List<TextField> fields, List<Button> buttons, int columns) {
    /** DialogScreen's spacing between body, inputs and buttons, and the body text's padding (FocusableTextWidget). */
    public static final int SPACING = 10, BODY_PADDING = 4, FIELD_HEIGHT = 20, BUTTON_HEIGHT = 20, BUTTON_GAP = 2;

    public NativeControls {
        fields = List.copyOf(fields);
        buttons = List.copyOf(buttons);
        if (buttons.isEmpty()) throw new IllegalArgumentException("A dialog with widgets needs at least one button");
        if (columns < 1) throw new IllegalArgumentException("columns must be positive");
    }

    /** Single-line text field without a visible label; {@code initial} keeps the text across re-renders. */
    public record TextField(String key, String initial, int maxLength, int width) {
        public TextField {
            Objects.requireNonNull(key);
            Objects.requireNonNull(initial);
        }
    }

    /**
     * {@code art}: glyphs laid side by side (each moves on by its width), starting {@code artX} px right of the
     * button's left edge; each glyph's ascent sets its top: 14 = the button's top, 14 + n = n px above it. The client
     * does not clip a label that fits, so the art may cover more than the button (later buttons paint over earlier ones).
     */
    public record Button(String text, TextColor color, List<Glyph> art, int artX, int width,
                         BiConsumer<Player, Map<String, String>> onClick) {
        public Button {
            Objects.requireNonNull(text);
            Objects.requireNonNull(color);
            art = List.copyOf(art);
            Objects.requireNonNull(onClick);
        }

        public Button(String text, TextColor color, @Nullable Glyph art, int width, BiConsumer<Player, Map<String, String>> onClick) {
            this(text, color, art == null ? List.of() : List.of(art), 0, width, onClick);
        }
    }

    /** Canvas text lines of a menu of this height (no header). */
    public static int rows(int menuHeight) {
        return (menuHeight + 8) / 9;
    }

    /**
     * How much lower the client puts the widgets than the layout above computes (measured in game, 2026-11-29: about
     * one text line more; the body widget seems to count an extra wrapped line). Art must not depend on it: the panel
     * behind the widgets is plain, and the client clips everything below the last widget, so a menu draws its bottom
     * edge as the art of the last button row (see NicknameMenu).
     */
    public static final int MEASURED_OFFSET = 10;

    /** Menu y of the top of field {@code index}. */
    public int fieldTop(int menuHeight, int index) {
        return rows(menuHeight) * 9 + MEASURED_OFFSET + BODY_PADDING + SPACING + index * (FIELD_HEIGHT + SPACING);
    }

    /** Menu y of the top of the button grid. */
    public int buttonsTop(int menuHeight) {
        return rows(menuHeight) * 9 + MEASURED_OFFSET + BODY_PADDING + SPACING + fields.size() * (FIELD_HEIGHT + SPACING);
    }

    /** Menu y just below the last button row. */
    public int bottom(int menuHeight) {
        int buttonRows = (buttons.size() + columns - 1) / columns;
        return buttonsTop(menuHeight) + buttonRows * BUTTON_HEIGHT + (buttonRows - 1) * BUTTON_GAP;
    }

    /**
     * Menu x of a centred widget {@code width} px wide. The body is canvas + 31 px wide with the canvas line centred
     * in it (4 px padding), and the menu is centred on the canvas, as in MenuRenderer.
     */
    public static int menuX(int menuWidth, int width) {
        int canvas = Math.max(480, menuWidth), body = canvas + 31;
        int lineStart = BODY_PADDING + (body - 2 * BODY_PADDING - canvas) / 2;
        return (body - width) / 2 - lineStart - (canvas - menuWidth) / 2;
    }

    /** Width of one grid row of buttons (the first row; rows are centred). */
    public int rowWidth() {
        int count = Math.min(columns, buttons.size()), width = 0;
        for (int i = 0; i < count; i++) width += buttons.get(i).width();
        return width + (count - 1) * BUTTON_GAP;
    }
}
