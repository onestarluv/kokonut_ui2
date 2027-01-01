package org.crebs.coreui.pack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class NpcSkinsTest {
    private static byte[] png(int size) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }

    private static String model(String texture, byte[] png) {
        return "{\"textures\":[{\"name\":\"bag\",\"source\":\"data:image/png;base64,AA==\"},{\"name\":\"" + texture
                + "\",\"source\":\"data:image/png;base64," + Base64.getEncoder().encodeToString(png) + "\"}]}";
    }

    @Test
    void takesOnlyPlayerSkins(@TempDir Path plugins) throws Exception {
        Path dir = Files.createDirectories(plugins.resolve("Kokonut_Model/models/spawn_scene"));
        byte[] skin = png(64);
        Files.writeString(dir.resolve("town_bread.bbmodel"), model("town_bread_skin.png", skin));
        Files.writeString(dir.resolve("town_small.bbmodel"), model("town_small_skin.png", png(32)));
        Files.writeString(dir.resolve("golem.bbmodel"), model("golem.png", skin));
        Files.writeString(dir.resolve("broken.bbmodel"), "broken_skin.png {");
        var found = NpcSkins.collect(plugins);
        assertEquals(java.util.Set.of("town_bread"), found.keySet());
        assertArrayEquals(skin, found.get("town_bread"));
        assertTrue(NpcSkins.collect(plugins.resolve("none")).isEmpty());
    }
}
