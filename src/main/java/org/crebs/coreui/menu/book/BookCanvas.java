package org.crebs.coreui.menu.book;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.quest.QuestCatalog.Reward;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.style.ThemeColour;

import java.text.DecimalFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * One two-page frame under construction in the shared look ({@link Skin}): the shop, quests, village, dex, gem, skill and
 * travel screens. Vanilla item icons sit at y % 9 == 2. Nothing may cross a seam of the field ({@link Skin.Field}): the
 * lower tiles are painted later and would cover it. A label's y must not be at y % 9 == 8 (the client clips it there).
 */
public final class BookCanvas {
    public static final int WIDTH = Skin.WIDTH, HEIGHT = Skin.HEIGHT, LEFT = 15, RIGHT = 240, PAGE = 200, TOP = 31, BUTTON_Y = 258;
    public static final TextColor INK = Skin.INK, DIM = Skin.DIM, BODY = Skin.BODY, GREEN = Skin.GREEN, RED = Skin.RED,
            ACCENT = Skin.ACCENT, GOLD = Skin.GOLD, WHITE = Skin.INK;
    public static final DecimalFormat NUMBER = new DecimalFormat("#,##0");

    public final Map<String, Glyph> g;
    public final CoreMenuBuilder b;
    int ids;

    private final int width;

    public BookCanvas(Map<String, Glyph> g, String id, String title) {
        this(g, id, title, WIDTH, HEIGHT);
    }

    /** A frame of another size (the shop, the scrolled skill sheet). */
    public BookCanvas(Map<String, Glyph> g, String id, String title, int width, int height) {
        this.g = g;
        this.width = width;
        this.b = CoreMenu.builder(id).title(Component.text(title)).theme(ThemeColour.DARK).noBackground().size(width, height);
    }

    /** The dark two-page field, the title line (the open screen's name, then the others) and the close cross. */
    public void chrome(Consumer<Player> close, Skin.Tab... tabs) {
        chrome(Skin.Field.TWO, close, tabs);
    }

    public void chrome(Skin.Field field, Consumer<Player> close, Skin.Tab... tabs) {
        Skin.field(b, g, field);
        Skin.tabs(b, g, LEFT, List.of(tabs));
        Skin.close(b, g, RIGHT + PAGE, close);
    }

    /** The chosen row's background, see {@link Skin#picked}. */
    public void picked(int x, int y) {
        Skin.picked(b, g, "img" + ids++, x, y);
    }

    /** An accent line {@code width} px long (3 px high), from the bars' pieces. */
    public void fill(int x, int y, int width) {
        for (int piece = 64; piece >= 1; piece /= 2) for (; width >= piece; width -= piece, x += piece) image("dex/ui/fill_" + piece, x, y);
    }

    public CoreMenu build() {
        return b.build();
    }

    public void image(String id, int x, int y) {
        b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y).add();
    }

    /** {@code tint} multiplies the image colours; a dark one turns an item into a silhouette. */
    public void image(String id, int x, int y, TextColor tint) {
        var element = b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y);
        if (tint != null) element.tint(tint);
        element.add();
    }

    public void label(Component text, int x, int y) {
        b.label("txt" + ids++, text).position(x, y).size(Math.max(1, Math.min(TextWidths.width(text), width - x)), 9).add();
    }

    /** Vanilla item icon at offset-2 position, or the "?" icon when there is none. */
    public void item(String key, int x, int y) {
        Glyph icon = key == null ? null : g.get("item/" + key);
        if (icon != null && !icon.supportsOffset(Math.floorMod(y, 9))) icon = null;
        image(icon == null ? "menu/ui/unknown_item" : icon.id(), x, y);
    }

    /** 16 px gold icon with its top at {@code iconY}, the amount beside it (text 4 px lower); returns the width. */
    public int goldRight(long amount, int rightX, int iconY, TextColor color) {
        String value = NUMBER.format(amount);
        int width = 18 + TextWidths.width(Component.text(value));
        image("menu/icon/gold", rightX - width, iconY);
        text(value, rightX - width + 18, iconY + 4, color);
        return width;
    }

    /** The dex's 100 px bar ({@code dex/ui/bar_100}) filled with power-of-two pieces. */
    public void bar(int x, int y, double ratio) {
        image("dex/ui/bar_100", x, y);
        int amount = (int) Math.round(98 * Math.clamp(ratio, 0, 1)), cursor = x + 1;
        for (int piece = 64; piece >= 1; piece /= 2) {
            while (amount >= piece) {
                image("dex/ui/fill_" + piece, cursor, y + 1);
                cursor += piece;
                amount -= piece;
            }
        }
    }

    /**
     * Reward cards from {@code x} in one row: slot with the icon, then the amount beside it ("1,800", "×2"); the
     * tooltip names the reward. Amounts never go inside the 20 px slot, so long numbers cannot overflow it.
     */
    public void rewards(List<Reward> rewards, int x, int slotY, int maxX) {
        int cx = x;
        for (Reward r : rewards) {
            String value = r.kind() == Reward.Kind.ITEM ? "×" + NUMBER.format(r.amount())
                    : r.kind() == Reward.Kind.NOTE ? "본서버" : NUMBER.format(r.amount());
            int w = 22 + width(value);
            if (cx + w > maxX) break;
            image("dex/ui/slot_normal", cx, slotY);
            if (r.kind() == Reward.Kind.GOLD) image("menu/icon/gold", cx + 2, slotY + 2);
            else if (r.kind() == Reward.Kind.SILVER) image("menu/icon/silver", cx + 2, slotY + 2);
            else item(r.item(), cx + 2, slotY + 2);
            text(value, cx + 22, slotY + 6, INK);
            click(cx, slotY, w, 20, p -> { }, HoverEvent.showText(Component.text(r.kind() == Reward.Kind.NOTE ? r.name() + " (본서버 오픈 때 지급)" : r.name() + " " + NUMBER.format(r.amount()))));
            cx += w + 8;
        }
    }

    /** The client-drawn 8x8 skin face; put {@code y} on a 9 px line (y % 9 == 0) so it lands exactly there. */
    public void head(net.kyori.adventure.text.object.PlayerHeadObjectContents head, int x, int y) {
        b.playerHead("head" + ids++, head).position(x, y).add();
    }

    /** Splits {@code text} into lines no wider than {@code max} px (explicit newlines kept, long words cut). */
    public java.util.List<String> wrap(String text, int max) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (String paragraph : (text == null ? "" : text).split("\\R", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ", -1)) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (width(next) <= max) { line.setLength(0); line.append(next); continue; }
                if (!line.isEmpty()) lines.add(line.toString());
                line.setLength(0);
                for (int cp : word.codePoints().toArray()) {
                    String more = line.toString() + Character.toString(cp);
                    if (width(more) > max && !line.isEmpty()) { lines.add(line.toString()); line.setLength(0); }
                    line.appendCodePoint(cp);
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }

    public void click(int x, int y, int w, int h, Consumer<Player> onClick, HoverEventSource<?> hover) {
        click(x, y, w, h, onClick, hover, false);
    }

    /** {@code button}: shows the shared hover frame around the area (only drawn buttons get it). */
    public void click(int x, int y, int w, int h, Consumer<Player> onClick, HoverEventSource<?> hover, boolean button) {
        var spot = b.hotspot("hit" + ids++).position(x, y).size(w, h).onClick(onClick);
        if (hover != null) spot.hover(hover);
        if (button) spot.framed();
        spot.add();
    }

    public void text(String value, int x, int y, TextColor color) {
        Component text = Component.text(value, color);
        b.label("txt" + ids++, text).position(x, y).size(Math.max(1, Math.min(TextWidths.width(text), width - x)), 9).add();
    }

    /** Text at twice the size (13.5 px high letters from {@code y}); at the normal size when it is wider than {@code max}. */
    public void big(String value, int x, int y, int max, TextColor color) {
        Component text = TextWidths.big(value, color);
        if (TextWidths.width(text) <= max) label(text, x, y);
        else fitted(value, x, y + 4, max, color);
    }

    public void fitted(String value, int x, int y, int max, TextColor color) {
        String shown = value == null ? "" : value;
        if (TextWidths.width(Component.text(shown)) > max) {
            while (!shown.isEmpty() && TextWidths.width(Component.text(shown + "…")) > max) shown = shown.substring(0, shown.length() - 1);
            shown += "…";
        }
        text(shown, x, y, color);
    }

    public int width(String value) {
        return TextWidths.width(Component.text(value));
    }

    public void right(String value, int rightX, int y, TextColor color) {
        text(value, rightX - width(value), y, color);
    }

    public void centered(String value, int x, int width, int y, TextColor color) {
        text(value, x + (width - width(value)) / 2, y, color);
    }

    public void button(String kind, int width, String label, int x, int y, TextColor color, Consumer<Player> onClick) {
        image("dex/ui/btn_" + kind + "_" + width, x, y);
        centered(label, x, width, y + 6, onClick == null && kind.equals("paper") ? DIM : Skin.on(kind, color));
        if (onClick != null) click(x, y, width, 20, onClick, null, true);
    }

    /** A button whose explanation shows on mouse-over; a disabled button ({@code onClick} null) still shows it. */
    public void button(String kind, int width, String label, int x, int y, TextColor color, Consumer<Player> onClick, String hover) {
        image("dex/ui/btn_" + kind + "_" + width, x, y);
        centered(label, x, width, y + 6, Skin.on(kind, color));
        click(x, y, width, 20, onClick != null ? onClick : p -> { }, hover == null ? null : HoverEvent.showText(Component.text(hover)), onClick != null);
    }
}
