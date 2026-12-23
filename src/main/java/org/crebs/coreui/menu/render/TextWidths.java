package org.crebs.coreui.menu.render;

import com.google.gson.Gson;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Label fonts and text measurement.
 *
 * Labels use Galmuri by default. Each font is shifted down by its
 * index to place labels at any pixel inside a 9px text line.
 *
 * Vanilla bitmap advances are whole pixels. Galmuri advances are multiples of 1/16 px.
 *
 * Bold text is drawn in Galmuri's own bold letters ({@code bold_<offset>}, {@code big_bold_<offset>}): the client's bold
 * draws every letter twice, one pixel apart, which closes the gaps of a pixel font. Menus only write the decoration.
 */
public final class TextWidths {
    /** Smallest step of an advance at oversample 16. */
    static final int SUBPIXELS = 16;
    /** Same size as the chat font (tools/server_world_fonts); 7.5 x 16 = 12 rasterised px per font pixel, so strokes stay even. */
    static final float SIZE = 7.5f;
    /**
     * Marks text (a label or part of one) drawn at twice the size: screen titles and the name of the chosen thing. The
     * top of its letters is the label's y and they are 13.5 px high. The renderer swaps it for {@code big_<offset>}.
     */
    private static final Key BIG = Key.key("coreui", "big");
    public static final String DEFAULT_VANILLA_CHARS = "";
    private static final Map<Integer, Float> GALMURI = load("/coreui-widths.properties");
    private static final Map<Integer, Float> BOLD = load("/coreui-widths-bold.properties");
    private static final Map<Integer, Float> VANILLA = load("/vanilla-ascii-widths.properties");
    private static volatile Set<Integer> vanillaChars = parse(DEFAULT_VANILLA_CHARS);
    /**
     * Currency signs drawn as coins, the same pictures as Nexo's {@code minecraft:default} font
     * ({@code plugins/Nexo/pack/assets/minecraft/font/default.json}, also used by SellPriceLore): {@code $} = silver,
     * U+20A9 ({@code ₩}) = gold. 16 px textures shown 8 px high, so each advances 9 px. Never colour them.
     */
    static final Map<Integer, String> COINS = Map.of((int) '$', "kokonut:font/silver.png", 0x20A9, "kokonut:font/gold.png");
    static final float COIN_ADVANCE = 9;

    private TextWidths() {
    }

    /** Sets which characters use the vanilla font. Only printable ASCII is accepted. */
    public static void configure(String chars) {
        vanillaChars = parse(chars);
    }

    private static Set<Integer> parse(String chars) {
        Set<Integer> set = new HashSet<>();
        for (int cp : chars.codePoints().toArray()) {
            if (!VANILLA.containsKey(cp)) throw new IllegalArgumentException(
                    "text.vanilla-chars may only contain printable ASCII: U+" + Integer.toHexString(cp));
            set.add(cp);
        }
        return Set.copyOf(set);
    }

    /** Font for a label whose top sits {@code offset} (0..8) pixels into its 9px text line. */
    static Key font(int offset) {
        return Key.key("coreui", "text_" + offset);
    }

    /** Large text, see {@link #BIG}. */
    public static Component big(String value, net.kyori.adventure.text.format.TextColor color) {
        return Component.text(value, color).font(BIG);
    }

    /** {@code component} with its own colours as large text; no part of it may name a font. */
    public static Component big(Component component) {
        return component.font(BIG);
    }

    public static boolean isBig(Component component) {
        return BIG.equals(component.font());
    }

    /** {@code component} with its large and its bold text in the fonts for {@code offset}; other fonts are left alone. */
    static Component placed(Component component, int offset) {
        return placed(component, offset, false, false, font(offset));
    }

    /** {@code around}: the font of the text around it, null inside a font that is not a menu's. */
    private static Component placed(Component component, int offset, boolean inheritedBold, boolean inheritedBig, Key around) {
        boolean bold = bold(component, inheritedBold), big = component.font() == null ? inheritedBig : isBig(component);
        Key font = null;
        Component out = component;
        if (component.font() == null ? around != null : isBig(component)) {
            font = Key.key("coreui", (big ? bold ? "big_bold_" : "big_" : bold ? "bold_" : "text_") + offset);
            out = out.font(font.equals(around) ? null : font).decoration(TextDecoration.BOLD, TextDecoration.State.NOT_SET);
        }
        Key inside = font;
        return out.children().isEmpty() ? out
                : out.children(out.children().stream().map(child -> placed(child, offset, bold, big, inside)).toList());
    }

    private static boolean bold(Component component, boolean inherited) {
        return switch (component.decoration(TextDecoration.BOLD)) {
            case TRUE -> true;
            case FALSE -> false;
            case NOT_SET -> inherited;
        };
    }

    private static float letter(int cp, boolean bold) {
        Float width = bold ? BOLD.get(cp) : null;
        return width != null ? width : GALMURI.getOrDefault(cp, 6f);
    }

    /** Display width rounded to whole GUI pixels, for layout (centering, right alignment). */
    public static int width(Component component) {
        return Math.round(exactWidth(component));
    }

    /** Exact display width in GUI pixels, as the client sums it. */
    public static float exactWidth(Component component) {
        return exactWidth(component, vanillaChars, false, false);
    }

    private static float exactWidth(Component component, Set<Integer> vanilla, boolean inheritedBold, boolean inheritedBig) {
        boolean big = component.font() == null ? inheritedBig : isBig(component);
        boolean bold = bold(component, inheritedBold);
        String value = component instanceof TextComponent text ? text.content() : plain(component.children(List.of()));
        float width = 0;
        for (int cp : value.codePoints().toArray()) {
            width += big ? 2 * letter(cp, bold)
                    : COINS.containsKey(cp) ? COIN_ADVANCE : !bold && vanilla.contains(cp) ? VANILLA.get(cp) : letter(cp, bold);
        }
        for (Component child : component.children()) width += exactWidth(child, vanilla, bold, big);
        return width;
    }

    /**
     * Invisible glyphs of coreui:pad.ttf (tools/pad_font.py) that pad a label of {@code sixteenths}/16 px up to a whole pixel, so
     * the renderer can step back with whole-pixel spaces. Fractional space-font advances cannot be used: Nexo
     * rewrites space providers with integer advances (−0.0625 becomes 0). TTF advances are computed by the client
     * from the font itself, so they survive any pack merge. U+00A0 = 51/16 and U+2800 = 77/16 px; both odd, so a
     * few of them reach any remainder.
     */
    static String wholePixelPad(int sixteenths) {
        int need = Math.floorMod(-sixteenths, SUBPIXELS);
        if (need == 0) return "";
        int nbsp = padUnit(0x00A0), blank = padUnit(0x2800);
        for (int total = 1; total <= SUBPIXELS; total++) {
            for (int i = 0; i <= total; i++) {
                int j = total - i;
                if (Math.floorMod(i * nbsp + j * blank, SUBPIXELS) == need) return " ".repeat(i) + "⠀".repeat(j);
            }
        }
        throw new IllegalStateException("No pad for " + need + "/16 px");
    }

    /** Exact advance of a pad string in sixteenths of a pixel. */
    static int padSixteenths(String pad) {
        return pad.codePoints().map(TextWidths::padUnit).sum();
    }

    private static int padUnit(int cp) {
        return Math.round(GALMURI.get(cp) * SUBPIXELS);
    }

    /** Width in CoreUi's own bitmap font, still used by the animated dropdown overlay text. */
    static int overlayWidth(Component component) {
        int width = 0;
        for (char character : plain(component).toCharArray()) {
            width += switch (character) {
                case ' ' -> 4;
                case '!', '.', ',', ':', ';', 'i', '|', '\'' -> 2;
                case '`', 'l' -> 3;
                case '"', '*', 'I', '[', ']', 't' -> 4;
                case 'f', 'k', '<', '>', '(', ')', '{', '}' -> 5;
                case '@', '~' -> 7;
                default -> 6;
            };
        }
        return width;
    }

    /** JSON of {@code coreui:text_<offset>} or {@code bold_<offset>}, with each provider shifted by the label offset. */
    public static String fontJson(int offset, boolean bold) {
        Set<Integer> vanilla = bold ? Set.of() : vanillaChars;
        Map<String, Object> ttf = new HashMap<>(Map.of(
                "type", "ttf", "file", "coreui:galmuri11.ttf", "shift", List.of(0, offset - 0.5),
                "size", SIZE, "oversample", 16));
        Gson gson = new Gson();
        // The pad glyphs (see wholePixelPad) win over Galmuri's own blanks.
        List<Map<String, Object>> providers = new ArrayList<>();
        providers.add(Map.of("type", "ttf", "file", "coreui:pad.ttf", "size", 8, "oversample", 16));
        // Coins first: an earlier provider wins, so "$" and "₩" never come from Galmuri. Same top as the ASCII cells.
        COINS.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(coin -> providers.add(Map.of(
                "type", "bitmap", "file", coin.getValue(), "height", 8, "ascent", 8 - offset,
                "chars", List.of(new String(Character.toChars(coin.getKey()))))));
        if (bold) providers.add(Map.of("type", "ttf", "file", "coreui:galmuri11_bold.ttf", "shift", List.of(0, offset - 0.5),
                "size", SIZE, "oversample", 16));  // what it does not have comes from the ordinary one
        if (vanilla.isEmpty()) {
            providers.add(ttf);
            return gson.toJson(Map.of("providers", providers));
        }

        StringBuilder skip = new StringBuilder();
        vanilla.stream().sorted().forEach(skip::appendCodePoint);
        ttf.put("skip", skip.toString());
        providers.add(ttf);
        if (vanilla.contains((int) ' ')) providers.add(Map.of("type", "space", "advances", Map.of(" ", 4)));
        List<String> rows = new ArrayList<>();
        for (int row = 0; row < 16; row++) {
            StringBuilder line = new StringBuilder();
            for (int col = 0; col < 16; col++) {
                int cp = row * 16 + col;
                line.append(cp != ' ' && vanilla.contains(cp) ? (char) cp : '\u0000');
            }
            rows.add(line.toString());
        }
        providers.add(Map.of("type", "bitmap", "file", "minecraft:font/ascii.png", "ascent", 8 - offset, "chars", rows));
        return gson.toJson(Map.of("providers", providers));
    }

    /** JSON of {@code coreui:big_<offset>} or {@code big_bold_<offset>}: twice the text size (the same raster), letters starting {@code offset} px down. */
    public static String bigFontJson(int offset, boolean bold) {
        List<Map<String, Object>> providers = new ArrayList<>();
        for (String file : bold ? List.of("galmuri11_bold", "galmuri11") : List.of("galmuri11")) {
            providers.add(Map.of("type", "ttf", "file", "coreui:" + file + ".ttf",
                    "shift", List.of(0, offset + 6.5), "size", 2 * SIZE, "oversample", 8));
        }
        return new Gson().toJson(Map.of("providers", providers));
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    private static Map<Integer, Float> load(String resource) {
        Properties properties = new Properties();
        try (InputStream input = TextWidths.class.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException(resource + " is missing");
            properties.load(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read " + resource, exception);
        }
        Map<Integer, Float> widths = new HashMap<>();
        properties.forEach((key, value) -> widths.put(Integer.parseInt(key.toString(), 16), Float.parseFloat(value.toString().trim())));
        return Map.copyOf(widths);
    }
}
