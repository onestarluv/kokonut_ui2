package org.crebs.coreui.pack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class BundledGlyphsTest {
    @TempDir Path dir;

    private void install(Map<String, String> bundled) throws IOException {
        Path jar = dir.resolve("plugin.jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (var file : bundled.entrySet()) {
                zip.putNextEntry(new ZipEntry("bundled-glyphs/" + file.getKey()));
                zip.write(file.getValue().getBytes());
            }
        }
        Path glyphs = Files.createDirectories(dir.resolve("Glyphs"));
        try (JarFile file = new JarFile(jar.toFile())) {
            ResourcePackGenerator.installBundledGlyphs(file, glyphs);
        }
    }

    /** One glyph the pack builder refuses leaves the server without any glyph at all. */
    @Test void everyBundledGlyphIsAccepted() throws IOException {
        Path root = Path.of("src/main/resources/bundled-glyphs");
        var sizes = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(Path.of("src/main/resources/bundled-glyphs.yml").toFile());
        try (var files = Files.walk(root)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".png")).toList()) {
                String id = root.relativize(file).toString().replace('\\', '/').replace(".png", "");
                var image = javax.imageio.ImageIO.read(file.toFile());
                int height = sizes.getInt("glyphs." + id + ".height", image.getHeight()), ascent = sizes.getInt("glyphs." + id + ".ascent", height);
                assertTrue(id.matches("[a-z0-9_/-]+"), id);
                assertTrue(image.getWidth() <= 256 && image.getHeight() <= 256, id);
                assertTrue(height >= 1 && height <= 256 && ascent >= -256 && ascent <= height, id + " height " + height + " ascent " + ascent);
            }
        }
    }

    /** A tool icon the new jar dropped goes away; an edited one, an own one and other folders stay. */
    @Test void droppedIconsAreRemoved() throws IOException {
        install(Map.of("item/iron_axe.png", "3d", "item/iron_hoe.png", "3d", "smithy/big/bow.png", "3d", "menu/old.png", "a", "item/kept.png", "a"));
        Path glyphs = dir.resolve("Glyphs");
        Files.writeString(glyphs.resolve("item/iron_hoe.png"), "edited");
        Files.writeString(glyphs.resolve("item/own.png"), "own");
        install(Map.of("item/kept.png", "b"));
        assertFalse(Files.exists(glyphs.resolve("item/iron_axe.png")));
        assertFalse(Files.exists(glyphs.resolve("smithy/big/bow.png")));
        assertEquals("edited", Files.readString(glyphs.resolve("item/iron_hoe.png")));
        assertEquals("own", Files.readString(glyphs.resolve("item/own.png")));
        assertTrue(Files.exists(glyphs.resolve("menu/old.png")));
        assertEquals("b", Files.readString(glyphs.resolve("item/kept.png")));
    }
}
