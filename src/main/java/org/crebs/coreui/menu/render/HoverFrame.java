package org.crebs.coreui.menu.render;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Hover highlight for every click area of a menu: a 1 px white frame with a dark line inside, drawn on the dialog
 * canvas while the pointer is over the area.
 * <p>
 * The client only shows a tooltip on hover, so the frame rides in the tooltip: an item tooltip whose name carries
 * frame pieces (font {@value #FONT_ID}, tools/hover_frame_art.py). The text shader (stretch_quads.glsl kind 4) moves
 * each piece from the mouse to its place on the canvas; its shadow colour carries that place (see {@link #glyph}).
 * Areas without a tooltip get an item tooltip without background ({@link #TOOLTIP_STYLE}) so only the frame shows;
 * text tooltips become a paper item with the text as name and lore; item tooltips ({@link ItemStack}) keep the item
 * with the frame in front of its name. {@link GlyphHover} tooltips (menus that draw their own hover art) are left alone,
 * as are other item / entity tooltips.
 */
public final class HoverFrame {
    static final String FONT_ID = "coreui:hover_frame";
    private static final Key FONT = Key.key(FONT_ID);
    public static final String TOOLTIP_STYLE = "minecraft:kokonut_invisible";
    /** Piece lengths, in font order (tools/hover_frame_art.py LENGTHS). */
    private static final int[] LENGTHS = {1, 2, 4, 8, 16, 32, 64, 128, 254};
    private static final int WHITE = 0, DARK = 1;

    private HoverFrame() {
    }

    /** A tooltip that only draws {@code name} (glyphs placed by {@link #glyph}): no background, nothing else. */
    public record GlyphHover(Component name) implements HoverEventSource<HoverEvent.ShowItem> {
        @Override
        public HoverEvent<HoverEvent.ShowItem> asHoverEvent(UnaryOperator<HoverEvent.ShowItem> op) {
            return invisibleItem(name).asHoverEvent(op);
        }
    }

    /**
     * A glyph to put in a tooltip name: drawn with its top-left at canvas (x, y) instead of next to the mouse.
     * Shadow colour = 247 | x (9 bits) | y (9 bits) | canvas rows (stretch_quads.glsl coreHoverGlyph).
     */
    /** The shader measures from the left edge of a 480 px canvas in the middle of the screen: where a menu this wide starts. */
    public static int left(int menuWidth) {
        return (480 - menuWidth) / 2;
    }

    public static Component glyph(Component glyph, int x, int y, int rows) {
        x = Math.clamp(x, 0, 511);
        y = Math.clamp(y, 0, 511);
        int argb = 247 << 24 | (x & 255) << 16 | (y & 255) << 8 | (y >> 8 & 1) << 7 | (rows & 63) << 1 | (x >> 8 & 1);
        return glyph.shadowColor(ShadowColor.shadowColor(argb));
    }

    /** An item for a glyph-only tooltip: name = glyphs, tooltip style without background. */
    @SuppressWarnings("UnstableApiUsage")
    public static ItemStack invisibleItem(Component name) {
        ItemStack item = ItemStack.of(Material.PAPER);
        item.setData(DataComponentTypes.CUSTOM_NAME, name.decoration(TextDecoration.ITALIC, false));
        item.setData(DataComponentTypes.TOOLTIP_STYLE, Key.key(TOOLTIP_STYLE));
        return item;
    }

    /**
     * Frame pieces for the canvas rectangle (x, y, width, height). Each piece is followed by its own step back
     * (U+E100 + piece, a space in the same font), so the frame takes no room in the tooltip. Empty below 2 x 2.
     */
    static Component frame(int x, int y, int width, int height, int rows) {
        if (width < 2 || height < 2) return Component.empty();
        List<Component> pieces = new ArrayList<>();
        if (width > 2 && height > 2) rect(pieces, DARK, x + 1, y + 1, width - 2, height - 2, rows);
        rect(pieces, WHITE, x, y, width, height, rows);
        return Component.text().font(FONT).color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)
                .append(pieces).build();
    }

    private static void rect(List<Component> out, int color, int x, int y, int w, int h, int rows) {
        line(out, color, false, x, y, w, rows);
        if (h > 1) line(out, color, false, x, y + h - 1, w, rows);
        if (h > 2) {
            line(out, color, true, x, y + 1, h - 2, rows);
            if (w > 1) line(out, color, true, x + w - 1, y + 1, h - 2, rows);
        }
    }

    /** Covers {@code length} px from (x, y) with overlapping pieces (opaque, so overlaps do not show). */
    private static void line(List<Component> out, int color, boolean vertical, int x, int y, int length, int rows) {
        int index = LENGTHS.length - 1;
        while (index > 0 && LENGTHS[index] > length) index--;
        int piece = LENGTHS[index];
        for (int start = 0; ; start += piece) {
            int at = Math.min(start, length - piece);
            int code = color * 18 + (vertical ? 9 : 0) + index;
            // The piece's picture has a 1 px empty border: its visible bar starts one pixel in.
            int px = vertical ? x : x + at, py = vertical ? y + at : y;
            out.add(glyph(Component.text(new String(new char[]{(char) (0xE000 + code), (char) (0xE100 + code)})), px - 1, py - 1, rows));
            if (at + piece >= length) break;
        }
    }

    /** {@code hover} with the frame added (see the class comment); null = frame only. */
    @SuppressWarnings("UnstableApiUsage")
    static @Nullable HoverEventSource<?> framed(@Nullable HoverEventSource<?> hover, Component frame) {
        if (hover instanceof GlyphHover) return hover;
        if (frame.children().isEmpty()) return hover;
        if (hover == null) return new GlyphHover(frame);
        if (hover instanceof ItemStack stack) {
            ItemStack item = stack.clone();
            if (item.hasData(DataComponentTypes.CUSTOM_NAME)) {
                item.setData(DataComponentTypes.CUSTOM_NAME, Component.empty().append(frame)
                        .append(item.getData(DataComponentTypes.CUSTOM_NAME)));
            } else {
                item.setData(DataComponentTypes.ITEM_NAME, Component.empty().append(frame).append(item.effectiveName()));
            }
            return item;
        }
        HoverEvent<?> event = hover.asHoverEvent();
        if (event.action() != HoverEvent.Action.SHOW_TEXT) return hover;
        List<Component> lines = lines((Component) event.value());
        ItemStack item = ItemStack.of(Material.PAPER);
        item.setData(DataComponentTypes.CUSTOM_NAME, plain(Component.empty().append(frame).append(lines.getFirst())));
        if (lines.size() > 1) {
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lines.subList(1, lines.size()).stream().map(HoverFrame::plain).toList()));
        }
        return item;
    }

    /** Text tooltip look (white, upright) for an item name or lore line. */
    private static Component plain(Component line) {
        return Component.text().color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false).append(line).build();
    }

    /** Splits a text tooltip at its line breaks, keeping each piece's inherited style. */
    static List<Component> lines(Component text) {
        List<Component> lines = new ArrayList<>();
        List<Component> current = new ArrayList<>();
        split(text, Style.empty(), lines, current);
        lines.add(Component.empty().children(current));
        return lines;
    }

    private static void split(Component component, Style inherited, List<Component> lines, List<Component> current) {
        Style style = inherited.merge(component.style());
        if (component instanceof TextComponent text) {
            String[] parts = text.content().split("\n", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    lines.add(Component.empty().children(List.copyOf(current)));
                    current.clear();
                }
                if (!parts[i].isEmpty()) current.add(Component.text(parts[i], style));
            }
        } else {
            current.add(component.children(List.of()).style(style));
        }
        for (Component child : component.children()) split(child, style, lines, current);
    }
}
