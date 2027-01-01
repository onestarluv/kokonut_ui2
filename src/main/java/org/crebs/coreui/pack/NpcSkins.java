package org.crebs.coreui.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * 가만히 서 있는 NPC({@code menu.kokonut.CalmDecor})가 입는 스킨. 마을 NPC 모델({@code Kokonut_Model/models/**.bbmodel})에는
 * 플레이어 스킨 배치(64x64)의 그림이 {@code <모델>_skin.png} 로 들어 있어, 팩을 만들 때마다 그대로 꺼내
 * {@code assets/coreui/textures/npc_skin/<모델>.png} 로 넣는다 (플러그인에는 그림을 담지 않는다).
 */
public final class NpcSkins {
    private static final Logger LOG = Logger.getLogger("CoreUi");
    private static volatile Set<String> names = Set.of();

    private NpcSkins() {
    }

    /** 마지막으로 만든 팩에 스킨이 있는 모델 이름. */
    public static Set<String> names() {
        return names;
    }

    static void loaded(Set<String> models) {
        names = Set.copyOf(models);
    }

    /** 모델 이름 → PNG. 이름 순서라 서버마다 같은 팩이 된다. */
    static Map<String, byte[]> collect(Path plugins) throws IOException {
        Map<String, byte[]> out = new TreeMap<>();
        Path models = plugins.resolve("Kokonut_Model/models");
        if (!Files.isDirectory(models)) return out;
        try (Stream<Path> files = Files.walk(models)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".bbmodel")).sorted().toList()) {
                String name = file.getFileName().toString();
                name = name.substring(0, name.length() - ".bbmodel".length());
                if (!name.matches("[a-z0-9_]+") || out.containsKey(name)) continue;
                try {
                    String text = Files.readString(file);
                    if (!text.contains(name + "_skin.png")) continue;
                    byte[] skin = skin(name, JsonParser.parseString(text).getAsJsonObject());
                    if (skin != null) out.put(name, skin);
                } catch (IOException | RuntimeException unreadable) {
                    LOG.warning("Cannot read the skin of " + file.getFileName() + ": " + unreadable);
                }
            }
        }
        return out;
    }

    /** {@code <모델>_skin.png} 이 64x64 PNG 이면 그 바이트, 없거나 다른 그림이면 null. */
    static byte[] skin(String model, JsonObject json) throws IOException {
        if (!json.has("textures")) return null;
        for (JsonElement element : json.getAsJsonArray("textures")) {
            JsonObject texture = element.getAsJsonObject();
            if (!texture.has("name") || !texture.get("name").getAsString().toLowerCase(Locale.ROOT).equals(model + "_skin.png")) continue;
            String source = texture.get("source").getAsString();
            byte[] png = Base64.getDecoder().decode(source.substring(source.indexOf(',') + 1));
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
            if (image != null && image.getWidth() == 64 && image.getHeight() == 64) return png;
        }
        return null;
    }
}
