package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.render.TextWidths;

import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * What the four 꾸미기 screens share: choices on the left, and on the right the player's own character trying the chosen
 * one on. The client has the player's whole skin for a head in text; the text shader draws a 3D body from it (stretch_quads.glsl
 * coreDoll), told what to draw by the shadow colour of the head or of a picture marked for it (tools/wear_art.py, and the
 * digits from pack/DamageSkinGlyphs). It moves by itself on the game clock, so a frame is only sent when something changes.
 */
final class DressingRoom {
    static final int LEFT = 15, PAGE = 200, TOP = 31, BUTTON_Y = 258;
    /** The stage: its left edge, the middle of the character, and the ground under the soles. */
    static final int STAGE = 240, CENTRE = 340, GROUND = 197;
    /** Text line of the character's head object; what must lie behind it goes on an earlier line, what is over it on a later one. */
    private static final int HEAD_Y = 189;

    /** Poses of coreBody and the three sizes: 4.2, 3.3 and 3.8 GUI px per skin pixel. */
    private static final int STAND = 0, STRIKE = 1, STRUCK = 2, WALK = 3, LARGE = 0, PAIR = 1, STRIDE = 2;
    private static final int BODY = 0, TRAIL = 1, NUMBER = 2;
    /** Added to a pose: the arms of a slim (Alex) model. */
    static final int SLIM = 4;
    /** Numbers shown in turn over the struck zombie: every digit once. */
    static final String[] NUMBERS = {"128", "3057", "946"};

    /** How an effect of kokonut_particle moves: 0 stays, 1 rises, 2 falls and spins, 3 footprints; +8: the pictures are one life. */
    private static final Map<String, Integer> TRAILS = Map.ofEntries(Map.entry("happy_villager", 0), Map.entry("flame", 1), Map.entry("heart", 1),
            Map.entry("note", 1), Map.entry("cloud", 8), Map.entry("enchant", 2), Map.entry("end_rod", 9), Map.entry("pink_dust", 8),
            Map.entry("petal_display", 2), Map.entry("star_display", 1), Map.entry("footprint", 3), Map.entry("paw_cat", 3),
            Map.entry("paw_dog", 3), Map.entry("paw_bear", 3));

    private DressingRoom() {
    }

    static boolean ready(Map<String, Glyph> g) {
        return org.crebs.coreui.menu.style.Skin.ready(g, Field.TWO) && g.containsKey("wear/zombie") && g.containsKey("wear/ground");
    }

    /** The shadow colour coreDoll reads. {@code lift}: how far above its own bottom edge the picture is drawn. */
    static int effect(int part, int kind, int variant, int lift) {
        return 245 << 24 | lift << 8 | variant << 6 | kind << 3 | part;
    }

    // ---- the stage

    /** The character standing, with the name plates over it as others see them; {@code title} may be null. */
    static void stand(TitleMenu.Canvas c, PlayerHeadObjectContents head, Component title, Component name) {
        c.image("wear/ground", STAGE, GROUND - 13);
        body(c, head, CENTRE, STAND, LARGE);
        if (title != null) plate(c, TextWidths.big(title), 27);
        plate(c, TextWidths.big(name), title == null ? 40 : 45);
    }

    /** Large or ordinary text over the character; large text too wide for the stage becomes ordinary. */
    private static void plate(TitleMenu.Canvas c, Component text, int y) {
        int width = TextWidths.width(text);
        if (TextWidths.isBig(text) && width > PAGE) {
            plate(c, text.font(null), y + 6);
            return;
        }
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(text);
        if (TextWidths.isBig(text)) c.rimmed(text.colorIfAbsent(INK), CENTRE - width / 2, y);
        else c.named(text.colorIfAbsent(INK), plain, CENTRE - Math.min(PAGE, width) / 2, y, PAGE);
    }

    // ---- the light edge of dark names

    /** Players who want to see dark names as they are. */
    private static final java.util.Set<java.util.UUID> PLAIN = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static boolean rim(Player player) {
        return !PLAIN.contains(player.getUniqueId());
    }

    static void turnRim(Player player) {
        if (!PLAIN.remove(player.getUniqueId())) PLAIN.add(player.getUniqueId());
    }

    /** 테두리 on or off, right of the other buttons; only while a dark name is shown, since nothing else has an edge. */
    static void rimButton(TitleMenu.Canvas c, Consumer<Player> turn) {
        if (!c.dark) return;
        c.image(c.rim ? "wear/switch_on" : "wear/switch", STAGE + PAGE - 40, BUTTON_Y);
        c.centered("테두리", STAGE + PAGE - 40, 42, BUTTON_Y + 6, c.rim ? INK : DIM);
        c.b.hotspot("hit" + c.ids++).position(STAGE + PAGE - 40, BUTTON_Y).size(40, 20).onClick(turn).framed().add();
    }

    // ---- pets (pack/PetGlyphs)

    private static final int PET = 3, ICON = 1;

    /** The pet in the middle of the stage, moving, with its feet at {@code ground}; false = its model is not in the pack. */
    static boolean pet(TitleMenu.Canvas c, String id, int ground) {
        Glyph glyph = c.g.get("pet/model/" + id);
        if (glyph == null) return false;
        c.image("wear/ground", STAGE, ground - 13);
        shadow(c, CENTRE, ground);
        // On a line under the ground's, so that it is painted over it.
        petAt(c, glyph, CENTRE - glyph.width() / 2, ground + 14 - glyph.height(), (ground + 8) / 9 * 9, 0);
        return true;
    }

    /** The pet's face, 24 x 24. */
    static boolean petIcon(TitleMenu.Canvas c, String id, int x, int y) {
        Glyph glyph = c.g.get("pet/icon/" + id);
        if (glyph != null) petAt(c, glyph, x, y, (y + 8) / 9 * 9, ICON);
        return glyph != null;
    }

    /** Pictures the shader draws start at the top of a text line, {@code line}, and are lifted to where they belong. */
    private static void petAt(TitleMenu.Canvas c, Glyph glyph, int x, int y, int line, int variant) {
        c.effect(glyph.id(), x, line, effect(PET, 0, variant, line - y));
    }

    /** The character striking a zombie, and the damage in the skin's digits; without its digits only the blow. */
    static void strike(TitleMenu.Canvas c, PlayerHeadObjectContents head, String skin) {
        c.image("wear/ground", STAGE, GROUND - 13);
        int zombie = CENTRE + 41;
        shadow(c, zombie);
        shadow(c, CENTRE - 37);
        // 66 px high, on the line of the other body: under the ground's, so that it is painted over it, and lifted onto it.
        c.effect("wear/zombie", zombie - 33, HEAD_Y, effect(BODY, STRUCK, PAIR, HEAD_Y + 66 - GROUND));
        figure(c, head, CENTRE - 37, STRIKE, PAIR);
        for (int n = 0; n < NUMBERS.length; n++) {
            int width = 0;
            for (char digit : NUMBERS[n].toCharArray()) {
                Glyph glyph = c.g.get("damage/pop/" + skin + "/" + digit);
                if (glyph == null) { width = -1; break; }
                width += glyph.width() - 1;
            }
            int x = zombie - 4 - width / 2;
            // On a line under the bodies', so that it is painted over them, and lifted to the zombie's head.
            for (char digit : width < 0 ? new char[0] : NUMBERS[n].toCharArray()) {
                c.effect("damage/pop/" + skin + "/" + digit, x, 198, effect(NUMBER, n, 0, 198 - 72));
                x += Objects.requireNonNull(c.g.get("damage/pop/" + skin + "/" + digit)).width() - 1;
            }
        }
    }

    /** The character walking to the left and what the effect leaves behind. */
    static void walk(TitleMenu.Canvas c, PlayerHeadObjectContents head, String effect) {
        c.image("wear/ground", STAGE, GROUND - 13);
        int x = CENTRE - 46;
        Integer motion = TRAILS.get(effect);
        if (motion != null && c.g.containsKey("wear/trail/" + effect))
            c.effect("wear/trail/" + effect, x, 180, effect(TRAIL, motion & 7, motion >> 3, 180 + 18 - GROUND));
        body(c, head, x, WALK, STRIDE);
    }

    private static void body(TitleMenu.Canvas c, PlayerHeadObjectContents head, int centre, int pose, int size) {
        shadow(c, centre);
        figure(c, head, centre, pose, size);
    }

    private static void figure(TitleMenu.Canvas c, PlayerHeadObjectContents head, int centre, int pose, int size) {
        if (head != null) c.b.playerHead("body" + c.ids++, head).position(centre - 4, HEAD_Y)
                .effect(effect(BODY, slim(head) ? pose + SLIM : pose, size, 0)).add();
    }

    /**
     * Whether the skin is made for the slim (Alex) model: said by the profile's textures, and for a player without a skin of
     * their own by the default skin the client picks from the UUID (DefaultPlayerSkin: nine slim ones, then nine wide ones).
     */
    static boolean slim(PlayerHeadObjectContents head) {
        for (var property : head.profileProperties()) {
            if (!property.name().equals("textures")) continue;
            try {
                String json = new String(java.util.Base64.getDecoder().decode(property.value()), java.nio.charset.StandardCharsets.UTF_8);
                var skin = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
                if (skin == null) break;  // only a cape
                return skin.has("metadata") && skin.getAsJsonObject("metadata").get("model").getAsString().equals("slim");
            } catch (RuntimeException unreadable) {
                break;
            }
        }
        return head.id() != null && Math.floorMod(head.id().hashCode(), 18) < 9;
    }

    private static void shadow(TitleMenu.Canvas c, int centre) {
        shadow(c, centre, GROUND);
    }

    private static void shadow(TitleMenu.Canvas c, int centre, int ground) {
        c.image("wear/shadow", centre - 28, ground - 6);
    }

    // ---- the choices

    /** A square or tile of {@code wear/<kind>}: its frame when chosen. */
    static void tile(TitleMenu.Canvas c, String size, int x, int y, boolean chosen) {
        c.image("wear/tile_" + size + (chosen ? "_on" : ""), x, y);
    }

    /** The buttons under the character: {@code main} (null = none) and 해제 (null = nothing to take off). */
    static void buttons(TitleMenu.Canvas c, String main, Consumer<Player> onMain, Consumer<Player> takeOff) {
        int width = (main == null ? 0 : 60) + (takeOff == null ? 0 : 52) + (main != null && takeOff != null ? 4 : 0);
        int x = CENTRE - width / 2;
        if (takeOff != null) {
            c.button("paper", 52, "해제", x, BUTTON_Y, INK, takeOff);
            x += 56;
        }
        if (main != null) c.button(onMain == null ? "off" : "green", 60, main, x, BUTTON_Y, onMain == null ? DIM : INK, onMain);
    }

    /** Page buttons under the list; nothing while one page holds everything. */
    static void pager(TitleMenu.Canvas c, int page, int pages, java.util.function.ObjIntConsumer<Player> turn) {
        if (pages < 2) return;
        c.button("paper", 20, "<", LEFT + 66, BUTTON_Y, INK, page > 0 ? p -> turn.accept(p, page - 1) : null);
        c.centered((page + 1) + "/" + pages, LEFT + 86, 28, BUTTON_Y + 6, INK);
        c.button("paper", 20, ">", LEFT + 114, BUTTON_Y, INK, page + 1 < pages ? p -> turn.accept(p, page + 1) : null);
    }
}
