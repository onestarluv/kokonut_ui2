package org.crebs.coreui.menu.smithy;

import kr.gomsv.kokonutCore.api.smithy.SmithyService;

/**
 * The hammer blow: the screen is sent once and the client's text shader plays it at the game's own frame rate
 * (stretch_quads.glsl coreSmithy, quad_paint.glsl coreSmithyPaint; the clock there and here must agree). Each part is a
 * glyph under smithy/fx/ (tools/smithy_art.py strike, gear) whose shadow colour says when the blow started, which part
 * it is and what comes of it. Look at it without the game: tools/SmithyFxPreview.java.
 */
final class SmithyFx {
    /** Ticks after the start: the hammer hits, the result shows, everything has died down (CORE_SMITHY_TICKS). */
    static final int HIT = 4, RESULT = SmithyService.RESULT_DELAY_TICKS, END = 36;
    /** When the word over the gear is gone again (CORE_SMITHY_WORD): it stays 2.5 seconds from the result on. */
    static final int WORD_END = RESULT + 50;
    /** The parts, as the shader numbers them. */
    static final int GEAR = 0, PIECES = 1, AIR = 2, GLOW = 3, HAMMER = 4, PIP = 5, WORD = 6;
    /** The sheet and the hammer hang from the ring's last text line, over everything in it; the shader lifts them. */
    static final int TOP_Y = SmithyMenu.CY - SmithyMenu.RING_R + 158;
    private static final int ALPHA = 246, CLOCK = 24_000;

    /**
     * One blow being played. {@code item}: the gear as it goes under the hammer; {@code kind}: what comes of it;
     * {@code tier} 0-3 colours the embers; {@code start} is the world's game time.
     */
    record Strike(String kind, SmithyMenu.Effect item, int tier, long start) {
        int outcome() {
            return switch (kind) {
                case "success" -> 0;
                case "failure" -> 1;
                case "destroyed" -> 2;
                case "break" -> 3;
                default -> 4;
            };
        }

        /** The shadow colour of one part: alpha 246, start tick (15 bits), part, outcome and an extra number (3 each). */
        int argb(int part, int extra) {
            return ALPHA << 24 | (extra & 7) << 21 | outcome() << 18 | part << 15 | Math.floorMod(start, CLOCK);
        }
    }

    private SmithyFx() {
    }

    /** The flare behind the ring; drawn before it. */
    static void glow(SmithyCanvas c, Strike s) {
        c.effect("smithy/fx/quad", SmithyMenu.CX - SmithyMenu.RING_R, SmithyMenu.CY - SmithyMenu.RING_R, s.argb(GLOW, 0));
    }

    /** The gear under the hammer; one that breaks swaps to its pieces by itself. */
    static void gear(SmithyCanvas c, Strike s) {
        String icon = s.item().icon();
        if (s.outcome() == 2 && c.has("smithy/fx/broken/" + icon))
            c.effect("smithy/fx/broken/" + icon, SmithyMenu.CX - 61, SmithyMenu.CY - 61, s.argb(PIECES, 0));
        if (c.has("smithy/fx/gear/" + icon)) c.effect("smithy/fx/gear/" + icon, SmithyMenu.CX - 41, SmithyMenu.CY - 41, s.argb(GEAR, 0));
        else c.bigItem(icon, SmithyMenu.CX - 40, SmithyMenu.CY - 40);
    }

    /** Light on the pip at (x, y); {@code order} lights several one after another. */
    static void pip(SmithyCanvas c, Strike s, int x, int y, int order) {
        c.effect("smithy/fx/quad", x - 4, y - 4, s.argb(PIP, order));
    }

    /** Sparks, smoke and the hammer; drawn last. */
    static void air(SmithyCanvas c, Strike s) {
        int x = SmithyMenu.CX - SmithyMenu.RING_R;
        c.effect("smithy/fx/hammer", x, TOP_Y, s.argb(HAMMER, 0));
        c.effect("smithy/fx/sheet", x, TOP_Y, s.argb(AIR, s.tier()));
    }

    /**
     * What came of it in one word on a dark band across the gear (smithy/fx/word_&lt;kind&gt;): 성공, 실패, 파괴, 확장. Making
     * magic cores has none. Drawn after {@link #air}, so the sparks fly behind it; the shader lifts it to the ring's centre.
     */
    static void word(SmithyCanvas c, Strike s) {
        String id = "smithy/fx/word_" + s.kind();
        if (c.has(id)) c.effect(id, SmithyMenu.CX - c.g.get(id).width() / 2, TOP_Y, s.argb(WORD, 0));
    }
}
