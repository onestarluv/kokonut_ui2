package org.crebs.coreui.menu.emote;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 감정표현 목록 (jar 안 emotes.yml, tools/emote_art.py 가 만든다): Kokonut_Model 플레이어 모델 네 개의 애니메이션 전부.
 * id 는 {@code <모델>:<애니메이션>}, 그림은 글리프 emote/icon|hicon|big/&lt;모델&gt;/&lt;애니메이션&gt;.
 */
public final class EmoteCatalog {
    /** 감정표현 하나. {@code category} 는 편집 화면의 탭 이름. */
    public record Emote(String id, String model, String animation, String name, String category) {
        String glyphPath() {
            return model + "/" + animation;
        }
    }

    private static final List<String> CATEGORIES;
    private static final List<Emote> ALL;
    private static final Map<String, Emote> BY_ID;

    static {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream in = EmoteCatalog.class.getClassLoader().getResourceAsStream("emotes.yml")) {
            if (in != null) yaml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("emotes.yml 을 읽지 못했습니다", failure);
        }
        List<Emote> all = new ArrayList<>();
        for (Map<?, ?> row : yaml.getMapList("emotes")) {
            String model = String.valueOf(row.get("model")), animation = String.valueOf(row.get("animation"));
            all.add(new Emote(model + ":" + animation, model, animation, String.valueOf(row.get("name")),
                    String.valueOf(row.get("category"))));
        }
        Map<String, Emote> byId = new LinkedHashMap<>();
        for (Emote e : all) byId.put(e.id(), e);
        CATEGORIES = List.copyOf(yaml.getStringList("categories"));
        ALL = List.copyOf(all);
        BY_ID = Map.copyOf(byId);
    }

    private EmoteCatalog() {
    }

    public static List<Emote> all() {
        return ALL;
    }

    public static List<String> categories() {
        return CATEGORIES;
    }

    public static @Nullable Emote get(@Nullable String id) {
        return id == null ? null : BY_ID.get(id);
    }

    /**
     * 이 플레이어가 쓸 수 있는지. 지금은 모두 사용 가능하다. 보유 여부를 붙일 때는 여기서 퍼미션(예:
     * {@code kokonut.emote.<모델>.<애니메이션>})을 보면 된다: 편집 목록·재생 둘 다 이 메서드를 거친다.
     */
    public static boolean usable(Player player, Emote emote) {
        return true;
    }
}
