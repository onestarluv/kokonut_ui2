package org.crebs.coreui.menu.smithy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.ThemeColour;

import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Drawing helpers for the blacksmith's screen (420 x 252 GUI px and a margin for the fade behind it, art from tools/smithy_art.py). It has no window, so
 * all text carries a drop shadow. Elements are painted line by line from the top, so an image covers whatever sits on earlier lines and is covered by later ones.
 */
final class SmithyCanvas {
    static final int WIDTH = 420, HEIGHT = 252;
    /** The dark fade reaches this much further on each side: nothing stands where it runs out. */
    static final int MARGIN_X = 24, MARGIN_Y = 9;
    static final TextColor TEXT = TextColor.color(0xF4E8D8), DIM = TextColor.color(0xB8ACA0), WHITE = TextColor.color(0xFFFFFF),
            OFF = TextColor.color(0xA0A0A0), GOLD = TextColor.color(0xFFD97A), GREEN = TextColor.color(0x8EE06A),
            RED = TextColor.color(0xFF7A68), BLUE = TextColor.color(0x96DCFF), VIOLET = TextColor.color(0xD0B0FF),
            XP = TextColor.color(0x80FF20), SHADOW = TextColor.color(0x17110C);

    final Map<String, Glyph> g;
    final CoreMenuBuilder b;
    private int ids;

    SmithyCanvas(Map<String, Glyph> g, String id, String title) {
        this.g = g;
        this.b = CoreMenu.builder(id).title(Component.text(title)).theme(ThemeColour.DARK).noBackground().size(WIDTH, HEIGHT);
    }

    CoreMenu build() {
        return b.build();
    }

    boolean has(String id) {
        return g.containsKey(id);
    }

    void image(String id, int x, int y) {
        b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y).add();
    }

    /** A glyph the text shader animates; see {@link SmithyFx}. */
    void effect(String id, int x, int y, int argb) {
        b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y).effect(argb).add();
    }

    /** 16 px item icon, the blacksmith's own 3D one if there is one; it only exists for y % 9 == 2, callers place it there. */
    void item(String key, int x, int y) {
        Glyph icon = g.get(has("smithy/icon/" + key) ? "smithy/icon/" + key : "item/" + key);
        if (icon == null || !icon.supportsOffset(Math.floorMod(y, 9))) icon = g.get("menu/ui/unknown_item");
        if (icon != null) b.glyph("img" + ids++, icon).position(x, y).add();
    }

    /** 80 px gear icon (smithy/big/&lt;key&gt;), or the 16 px one in its middle when there is none. */
    void bigItem(String key, int x, int y) {
        if (has("smithy/big/" + key)) image("smithy/big/" + key, x, y);
        else item(key, x + 32, y + 32 + Math.floorMod(2 - (y + 32), 9));
    }

    /** Text with its shadow one pixel down-right, added first. Both must start on the same 9 px line, not on its last pixel. */
    void text(String value, int x, int y, TextColor color) {
        if (Math.floorMod(y, 9) >= 7) throw new IllegalArgumentException("text would be cut off at y " + y + ": " + value);
        label(value, x + 1, y + 1, SHADOW);
        label(value, x, y, color);
    }

    private void label(String value, int x, int y, TextColor color) {
        Component text = Component.text(value, color);
        b.label("txt" + ids++, text).position(x, y).size(Math.max(1, Math.min(TextWidths.width(text), WIDTH - x)), 9).add();
    }

    void centered(String value, int centerX, int y, TextColor color) {
        text(value, centerX - width(value) / 2, y, color);
    }

    void right(String value, int rightX, int y, TextColor color) {
        text(value, rightX - width(value), y, color);
    }

    /** {@code value} cut with "…" to {@code max} px; players can rename gear to anything. */
    String fit(String value, int max) {
        if (width(value) <= max) return value;
        String cut = value;
        while (!cut.isEmpty() && width(cut + "…") > max) cut = cut.substring(0, cut.length() - 1);
        return cut + "…";
    }

    int width(String value) {
        return TextWidths.width(Component.text(value));
    }

    void click(int x, int y, int w, int h, Consumer<Player> onClick, HoverEventSource<?> hover) {
        click(x, y, w, h, onClick, hover, false);
    }

    /** {@code button}: shows the shared hover frame around the area (only drawn buttons get it). */
    void click(int x, int y, int w, int h, Consumer<Player> onClick, HoverEventSource<?> hover, boolean button) {
        var spot = b.hotspot("hit" + ids++).position(x, y).size(w, h).onClick(onClick == null ? p -> { } : onClick);
        if (hover != null) spot.hover(hover);
        if (button && onClick != null) spot.framed();
        spot.add();
    }

    /** Big digits (smithy/num/&lt;colour&gt;_&lt;char&gt;, 16 px tall) from {@code x} on, with a shadow. */
    void bigNumber(String value, String colour, int x, int y) {
        if (Math.floorMod(y, 9) == 8) throw new IllegalArgumentException("the shadow would cover the digits at y " + y);
        for (char ch : value.toCharArray()) {
            String id = digitId(colour, ch);
            if (id != null) {
                b.glyph("img" + ids++, g.get(id)).position(x + 1, y + 1).tint(SHADOW).add();
                image(id, x, y);
            }
            x += digitWidth(colour, ch);
        }
    }

    private int digitWidth(String colour, char ch) {
        String id = digitId(colour, ch);
        return id == null ? 6 : g.get(id).width() + 2;
    }

    private String digitId(String colour, char ch) {
        String name = Character.isDigit(ch) ? String.valueOf(ch) : ch == '%' ? "pct" : ch == '+' ? "plus" : null;
        if (name == null) return null;
        String id = "smithy/num/" + colour + "_" + name;
        return has(id) ? id : null;
    }

    /** The vanilla experience bar (182 px), filled by 10 px pieces and one shorter one to {@code ratio}. */
    void experience(int x, int y, double ratio) {
        image("smithy/hud/xp_bar", x, y);
        int amount = (int) Math.round(180 * Math.clamp(ratio, 0, 1));
        for (int cursor = x + 1; amount > 0; cursor += 10, amount -= 10) image("smithy/hud/xp_" + Math.min(10, amount), cursor, y);
    }
}
