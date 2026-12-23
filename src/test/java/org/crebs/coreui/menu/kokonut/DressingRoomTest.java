package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.object.ObjectContents;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.PlayerHeadElement;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.crebs.coreui.menu.kokonut.Frames.*;
import static org.junit.jupiter.api.Assertions.*;

/** The character of the 꾸미기 screens: what the shadow colours say, and that the text shader draws it all on one ground in order. */
class DressingRoomTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final Path SHADERS = RES.resolve("resource-pack/assets/coreui/shaders/include");
    private static final java.util.Map<String, Glyph> PACK = glyphs(id -> {
        if (id.startsWith("damage/")) return new Glyph(id, 22, 34, 8, 23);
        Path png = RES.resolve("bundled-glyphs/" + id + ".png");
        if (!Files.exists(png)) return null;
        try {
            var image = ImageIO.read(png.toFile());
            return new Glyph(id, image.getWidth(), image.getHeight(), 8, image.getWidth() + 1);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    });

    private static TitleMenu.Canvas canvas() {
        return new TitleMenu.Canvas(PACK, "test", "test");
    }

    /** The ground line of a picture that stands on it, as coreDoll computes it. */
    private static int soles(GlyphElement image) {
        return image.bounds().y() + image.bounds().height() - (image.effect() >> 8 & 255);
    }

    private static int line(int y) {
        return y / 9;
    }

    @Test
    void theBlowStandsOnOneGroundWithTheNumbersOnTop() {
        var c = canvas();
        DressingRoom.strike(c, ObjectContents.playerHead().id(new UUID(0, 9)).build(), "heart");
        var menu = c.b.build();
        PlayerHeadElement head = menu.getElements().stream().filter(PlayerHeadElement.class::isInstance).map(PlayerHeadElement.class::cast).findFirst().orElseThrow();
        assertEquals(0, head.bounds().y() % 9, "a head is drawn at the top of its text line");
        assertEquals(DressingRoom.GROUND, head.bounds().y() + 8);
        assertEquals(245 << 24 | 1 << 6 | 1 << 3, head.effect());
        GlyphElement zombie = images(menu).stream().filter(image -> image.glyph().id().equals("wear/zombie")).findFirst().orElseThrow();
        assertEquals(DressingRoom.GROUND, soles(zombie));
        assertEquals(0, zombie.bounds().y() % 9, "drawn with the font of offset 0 only");
        for (GlyphElement digit : images(menu)) {
            if (!digit.glyph().id().startsWith("damage/pop/")) continue;
            assertTrue(line(digit.bounds().y()) > line(head.bounds().y()), "painted over the bodies");
            assertTrue(digit.bounds().x() + digit.bounds().width() <= TitleMenu.WIDTH);
        }
        assertStandsOnTheGround(menu, "wear/zombie", "body");
    }

    @Test
    void theCharacterStandsOnTheGround() {
        var head = ObjectContents.playerHead().id(new UUID(0, 9)).build();
        var c = canvas();
        DressingRoom.stand(c, head, null, net.kyori.adventure.text.Component.text("코코"));
        assertStandsOnTheGround(c.b.build(), "body");
        c = canvas();
        DressingRoom.walk(c, head, "paw_cat");
        assertStandsOnTheGround(c.b.build(), "body");
    }

    /** A head as MainMenu.head builds it, with the textures of a profile. */
    private static net.kyori.adventure.text.object.PlayerHeadObjectContents head(String textures) {
        String value = java.util.Base64.getEncoder().encodeToString(("{\"profileName\":\"a\",\"textures\":" + textures + "}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return ObjectContents.playerHead().id(new UUID(0, 1)).profileProperty(net.kyori.adventure.text.object.PlayerHeadObjectContents.property("textures", value)).build();
    }

    @Test
    void theArmsAreThoseOfTheSkinsModel() {
        assertTrue(DressingRoom.slim(head("{\"SKIN\":{\"url\":\"http://a/b\",\"metadata\":{\"model\":\"slim\"}}}")));
        assertFalse(DressingRoom.slim(head("{\"SKIN\":{\"url\":\"http://a/b\"}}")));
        // No skin of their own: the client's default skin for the UUID, whose number modulo 18 is under 9 for the slim ones.
        for (int n = 0; n < 36; n++)
            assertEquals(n % 18 < 9, DressingRoom.slim(ObjectContents.playerHead().id(new UUID(0, n)).build()), "uuid " + n);
        assertTrue(DressingRoom.slim(head("{}")), "a profile without a skin: uuid 1");
        var c = canvas();
        DressingRoom.walk(c, head("{\"SKIN\":{\"url\":\"http://a/b\",\"metadata\":{\"model\":\"slim\"}}}"), "heart");
        var body = c.b.build().getElements().stream().filter(PlayerHeadElement.class::isInstance).map(PlayerHeadElement.class::cast).findFirst().orElseThrow();
        assertEquals(245 << 24 | 2 << 6 | (3 + DressingRoom.SLIM) << 3, body.effect());
    }

    @Test
    void theTrailLiesBehindTheWalker() {
        var c = canvas();
        DressingRoom.walk(c, ObjectContents.playerHead().id(new UUID(0, 1)).build(), "paw_cat");
        var menu = c.b.build();
        GlyphElement trail = images(menu).stream().filter(image -> image.effect() != null).findFirst().orElseThrow();
        assertEquals("wear/trail/paw_cat", trail.glyph().id());
        assertEquals(DressingRoom.GROUND, soles(trail));
        assertEquals(0, trail.bounds().y() % 9);
        assertEquals(3, trail.effect() >> 3 & 7, "footprints");
        assertTrue(line(trail.bounds().y()) < line(menu.getElements().stream().filter(PlayerHeadElement.class::isInstance).findFirst().orElseThrow().bounds().y()));
    }

    @Test
    void theMarkedPicturesCarryTheirSize() throws IOException {
        try (var files = Files.walk(RES.resolve("bundled-glyphs/wear"))) {
            for (Path png : files.filter(f -> f.toString().matches(".*(zombie|trail.\\w+)\\.png")).toList()) {
                var image = ImageIO.read(png.toFile());
                int w = image.getWidth() - 1, h = image.getHeight() - 1;
                for (int corner = 0; corner < 4; corner++)
                    assertEquals(1 << 24 | 248 << 16 | w << 8 | h, image.getRGB((corner & 1) * w, (corner >> 1) * h), png.toString());
            }
        }
    }

    @Test
    void theShaderAgrees() throws IOException {
        String quads = Files.readString(SHADERS.resolve("stretch_quads.glsl")), paint = Files.readString(SHADERS.resolve("quad_paint.glsl"));
        assertTrue(quads.contains("CORE_DOLL_ALPHA = 245;"));
        assertTrue(quads.contains("CORE_DOLL_HIDDEN = ivec3(1, 2, 3);"), "MenuRenderer.BODY_ONLY");
        assertTrue(quads.contains("CORE_BLOW_TICKS * " + DressingRoom.NUMBERS.length + ".0"), "one blow per number");
        // The two files are included on their own in the vertex and the fragment shader, so they repeat these.
        for (String name : java.util.List.of("int CORE_DOLL_INDEX", "vec2 CORE_DOLL_SIZE", "vec2 CORE_TRAIL_SIZE", "float CORE_DOLL_GROUND", "float CORE_BLOW_TICKS", "float CORE_BLOW_HIT")) {
            String line = quads.lines().filter(l -> l.startsWith("const " + name + " ")).findFirst().orElseThrow();
            assertTrue(paint.lines().anyMatch(line::equals), line);
        }
    }
}
