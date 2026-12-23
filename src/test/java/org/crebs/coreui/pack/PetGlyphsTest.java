package org.crebs.coreui.pack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class PetGlyphsTest {
    /** A 4 px body with a head that nods, a flat ear, a hit box, and an effect that only a skill lets appear. */
    private static JsonObject model() throws Exception {
        BufferedImage texture = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) texture.setRGB(i % 16, i / 16, 0xFF000000 | i * 0x010203);
        var png = new ByteArrayOutputStream();
        ImageIO.write(texture, "png", png);
        return JsonParser.parseString("""
                {"meta": {"format_version": "5.0"}, "resolution": {"width": 16, "height": 16},
                 "textures": [{"width": 16, "height": 16, "uv_width": 16, "uv_height": 16, "source": "data:image/png;base64,%s"}],
                 "elements": [%s, %s, %s, %s, %s],
                 "groups": [{"uuid": "g", "name": "body", "origin": [0, 0, 0], "rotation": [0, 0, 0]},
                            {"uuid": "h", "name": "h_head", "origin": [0, 4, 0], "rotation": [0, 0, 0]},
                            {"uuid": "x", "name": "smear", "origin": [0, 0, 0], "rotation": [0, 0, 0]},
                            {"uuid": "b", "name": "hitbox", "origin": [0, 0, 0], "rotation": [0, 0, 0]}],
                 "outliner": [{"uuid": "g", "children": ["body", "under", {"uuid": "h", "children": ["ear"]}, {"uuid": "x", "children": ["smear"]}]},
                              {"uuid": "b", "children": ["box"]}],
                 "animations": [{"name": "skill", "length": 1, "animators": {"x": {"keyframes": [
                                    {"channel": "scale", "time": 0, "interpolation": "linear", "data_points": [{"x": "1", "y": "0", "z": 1}]}]}}},
                                {"name": "idle", "length": 2, "animators": {"h": {"keyframes": [
                                    {"channel": "position", "time": 0, "interpolation": "linear", "data_points": [{"x": 0, "y": 0, "z": 0}]},
                                    {"channel": "position", "time": 1, "interpolation": "linear", "data_points": [{"x": 0, "y": "3", "z": 0}]},
                                    {"channel": "position", "time": 2, "interpolation": "linear", "data_points": [{"x": 0, "y": 0, "z": 0}]}]}}}]}
                """.formatted(Base64.getEncoder().encodeToString(png.toByteArray()), cube("body", "-2, 0, -2", "2, 4, 2"), cube("ear", "-1, 4, 0", "1, 6, 0"),
                cube("smear", "-9, 0, -9", "9, 9, 9"), cube("box", "-20, 0, -20", "20, 40, 20"), cube("under", "-1, -3, -1", "1, -1, 1"))).getAsJsonObject();
    }

    private static String cube(String id, String from, String to) {
        var faces = new StringBuilder();
        for (String face : new String[]{"north", "east", "south", "west", "up", "down"})
            faces.append(faces.isEmpty() ? "" : ", ").append("\"%s\": {\"uv\": [1, 2, 5, 6.5], \"rotation\": 90, \"texture\": 0}".formatted(face));
        return "{\"uuid\": \"%s\", \"from\": [%s], \"to\": [%s], \"origin\": [0, 0, 0], \"faces\": {%s}}".formatted(id, from, to, faces);
    }

    private static int[] texel(BufferedImage sheet, int index) {
        int rgb = sheet.getRGB(1 + index % PetGlyphs.WIDTH, 1 + index / PetGlyphs.WIDTH);
        assertEquals(255, rgb >>> 24, "a number is opaque");
        return new int[]{rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255};
    }

    /** Three numbers of 16 bits. */
    private static double[] three(BufferedImage sheet, int index) {
        int[] a = texel(sheet, index), b = texel(sheet, index + 1);
        return new double[]{a[0] << 8 | a[1], a[2] << 8 | b[0], b[1] << 8 | b[2]};
    }

    @Test
    void aModelBecomesNumbersTheShaderReads() throws Exception {
        var entries = PetGlyphs.entries("test", model());
        assertEquals("pet/model/test", entries.get(0).id());
        assertEquals(PetGlyphs.STAGE_HEIGHT, entries.get(0).height());
        BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(entries.get(0).png()));
        assertEquals(1 << 24 | 248 << 16 | sheet.getWidth() - 1 << 8 | sheet.getHeight() - 1, sheet.getRGB(0, 0), "marked");
        int[] head = texel(sheet, 0);
        assertEquals(2, head[0], "neither hit box, nor effect, nor what is under the ground");
        assertEquals(PetGlyphs.FRAMES, head[1]);
        assertEquals(40, texel(sheet, 1)[1], "ticks");

        // The body's north face: 1, 2, 5, 6.5 in 1/256 px, turned once and present.
        int[] a = texel(sheet, 128), b = texel(sheet, 129), c = texel(sheet, 130);
        assertArrayEquals(new int[]{256, 512, 1280, 1664, 5}, new int[]{a[0] << 8 | a[1], a[2] << 8 | b[0], b[1] << 8 | b[2], c[0] << 8 | c[1], c[2]});
        for (int face = 0; face < 6; face++)
            assertEquals(face == 0 || face == 2 ? 5 : 0, texel(sheet, 128 + 18 + face * 3 + 2)[2], "only front and back of a flat ear");

        int moving = 128 + 2 * 18;
        double[] body = three(sheet, moving + 2), ear = three(sheet, moving + 8 + 2), raised = three(sheet, moving + PetGlyphs.FRAMES / 2 * 16 + 8 + 2);
        assertEquals(2, body[1] / 512 - 64, 0.01);
        assertEquals(5, ear[1] / 512 - 64, 0.01);
        assertEquals(8, raised[1] / 512 - 64, 0.01, "the head's position after a second");
        assertArrayEquals(new double[]{1024, 1024, 1024}, three(sheet, moving + 6), 1, "half its size");

        int row = head[2];
        assertEquals(0xFF000000 | 17 * 0x010203, sheet.getRGB(1 + 1, 1 + row + 1), "the texture");
    }

    @Test
    void anIconIsTheFaceAndNotWiderThanHigh() throws Exception {
        var icon = PetGlyphs.entries("test", model()).get(1);
        assertEquals("pet/icon/test", icon.id());
        assertEquals(PetGlyphs.ICON, icon.height());
        assertTrue(icon.width() <= PetGlyphs.ICON);
        BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(icon.png()));
        assertEquals(1, texel(sheet, 0)[1], "one frame");
        int[] scale = texel(sheet, 2);
        assertTrue((scale[0] << 8 | scale[1]) / 256.0 > 9, "the ear alone fills it");
    }

    @Test
    void aPetKeepsOutOfTheTextsBesideIt() {
        for (double[] point : new double[][]{{-30, 20}, {30, 20}, {-8, 25}, {8, 25}, {40, 2}, {-1, 30}}) {
            double scale = PetGlyphs.clear(point[0], point[1]), x = PetGlyphs.STAGE_WIDTH / 2.0 + point[0] * scale, y = PetGlyphs.STAGE_HEIGHT - PetGlyphs.GROUND - point[1] * scale;
            boolean beside = point[0] < 0 ? x >= PetGlyphs.LEFT_TEXT - 1e-6 : x <= PetGlyphs.STAGE_WIDTH - PetGlyphs.RIGHT_TEXT + 1e-6;
            assertTrue(beside || y >= (point[0] < 0 ? PetGlyphs.LEFT_LINES : PetGlyphs.RIGHT_LINES) - 1e-6, x + ", " + y);
        }
        assertTrue(PetGlyphs.clear(5, -1) > 1e8, "feet are far from them");
    }

    @Test
    void aQuaternionTurnsLikeItsMatrix() {
        double a = 0.7;
        double[] turned = PetGlyphs.turned(PetGlyphs.quaternion(new double[][]{{Math.cos(a), 0, Math.sin(a)}, {0, 1, 0}, {-Math.sin(a), 0, Math.cos(a)}}), new double[]{1, 2, 0});
        assertArrayEquals(new double[]{Math.cos(a), 2, -Math.sin(a)}, turned, 1e-9);
    }

    @Test
    void theShaderAgrees() throws Exception {
        Path shaders = Path.of("src/main/resources/resource-pack/assets/coreui/shaders/include");
        String quads = Files.readString(shaders.resolve("stretch_quads.glsl")), paint = Files.readString(shaders.resolve("quad_paint.glsl"));
        assertTrue(quads.contains("CORE_PET_SIZE = vec2(%d.0, %d.0);".formatted(PetGlyphs.STAGE_WIDTH, PetGlyphs.STAGE_HEIGHT)));
        assertTrue(quads.contains("CORE_PET_ICON = %d.0;".formatted(PetGlyphs.ICON)));
        assertTrue(paint.contains("coreTurnX(%s) * coreTurnY(icon ? %s : %s + %s * sin(time * CORE_TURN / 300.0))".formatted(PetGlyphs.PITCH, PetGlyphs.ICON_YAW,
                "-0.30", PetGlyphs.TURN)));
        assertEquals(-0.30, PetGlyphs.TURN_MIDDLE);
        assertTrue(paint.contains("index & 127, index >> 7") && PetGlyphs.WIDTH == 128);
        assertTrue(paint.contains("int moving = %d + head.r * %d;".formatted(PetGlyphs.HEADER, PetGlyphs.STATIC)));
        assertTrue(paint.contains("(now * head.r + i) * %d;".formatted(PetGlyphs.MOVING)));
    }
}
