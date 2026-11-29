package org.crebs.coreui.menu.emote;

import io.papermc.paper.dialog.Dialog;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.World;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.render.MenuRenderer;
import org.crebs.coreui.menu.session.MenuSession;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * G 키(바닐라 빠른 동작)로 감정표현 휠 열기. 빠른 동작은 레지스트리에 등록된 다이로그만 열 수 있어서, 기본 칸으로 휠을
 * 한 번 그려 데이터팩 {@value #PACK}(월드 datapacks 폴더)의 다이로그 {@code kokonut:emote_wheel} 로 저장하고
 * {@code #minecraft:quick_actions} 태그에 넣는다. 다이로그 레지스트리는 서버가 켜질 때만 읽으므로 데이터팩이 바뀌면 다음
 * 재시작부터 적용된다 (로그로 알림). 플레이어마다 다른 칸은 접속할 때 {@link EmoteDialogSwap} 이 이 항목을 그 플레이어의
 * 휠({@link #playerDialog})로 바꿔 보낸다.
 * <p>
 * 저장한 다이로그는 세션이 없으니 클릭 키를 고정 값 {@code coreui:emote/<칸>}, {@code coreui:emote/edit} 로 바꿔 넣는다
 * ({@link EmoteMenu#quickClick}). 다이로그는 서버 자신의 코덱(Dialog.DIRECT_CODEC)으로 JSON(데이터팩)·NBT(접속 패킷)로
 * 만든다 (리플렉션, Paper 내부 클래스: 서버 버전이 바뀌면 깨질 수 있어 실패해도 로그만 남긴다).
 */
public final class EmoteQuickAction {
    static final String PACK = "kokonut_emote_wheel";
    static final String DIALOG = "emote_wheel";

    private EmoteQuickAction() {
    }

    /** 휠 다이로그(기본 칸)를 데이터팩으로 저장한다 (글리프를 읽은 뒤, 메인 스레드). */
    public static void write(CoreUi coreUi) {
        Map<String, Glyph> g = coreUi.getGlyphs().all();
        if (!EmoteMenu.ready(g)) {
            coreUi.getLogger().warning("감정표현 휠 그림이 없어 G 키 휠 데이터팩을 만들지 않았습니다");
            return;
        }
        try {
            String json = String.valueOf(encode(dialog(coreUi, g, EmoteSlots.defaults()), "com.mojang.serialization.JsonOps"));
            Path pack = levelRoot(coreUi.getServer().getWorlds().getFirst()).resolve("datapacks").resolve(PACK);
            boolean changed = writeIfChanged(pack.resolve("data/kokonut/dialog/" + DIALOG + ".json"), json);
            changed |= writeIfChanged(pack.resolve("data/minecraft/tags/dialog/quick_actions.json"),
                    "{\n  \"values\": [\"kokonut:" + DIALOG + "\"]\n}\n");
            changed |= writeIfChanged(pack.resolve("pack.mcmeta"),
                    "{\n  \"pack\": {\n    \"description\": \"Kokonut 감정표현 휠 (G 키, Kokonut_UI 가 생성)\",\n"
                            + "    \"min_format\": 121,\n    \"max_format\": 200\n  }\n}\n");
            if (changed) {
                coreUi.getLogger().warning("G 키 감정표현 휠 데이터팩을 새로 썼습니다 (" + pack + "). 서버를 다시 켜야 적용됩니다.");
            }
        } catch (ReflectiveOperationException | RuntimeException | IOException e) {
            coreUi.getLogger().log(Level.WARNING, "G 키 감정표현 휠 데이터팩을 만들지 못했습니다", e);
        }
    }

    /**
     * 그 플레이어 칸으로 그린 휠 다이로그의 NBT (net.minecraft.nbt.Tag). 접속 직전 이벤트 스레드에서 부른다.
     * 그림이 없으면 null.
     */
    static Object playerDialog(CoreUi coreUi, String[] slots) throws ReflectiveOperationException {
        Map<String, Glyph> g = coreUi.getGlyphs().all();
        if (!EmoteMenu.ready(g)) return null;
        return encode(dialog(coreUi, g, slots), "net.minecraft.nbt.NbtOps");
    }

    /** 휠을 한 번 그린 다이로그: 클릭 키는 칸 번호·edit 로 고정. */
    static Dialog dialog(CoreUi coreUi, Map<String, Glyph> g, String[] slots) {
        CoreMenu menu = EmoteMenu.build(coreUi, g, slots);
        MenuSession session = new MenuSession(menu);
        Component canvas = new MenuRenderer().renderContent(session, 0);
        Map<Key, Key> keys = new HashMap<>();
        session.clickElementIds().forEach((key, element) -> {
            if (element.startsWith("hit")) keys.put(key, Key.key("coreui", EmoteMenu.QUICK_PREFIX + element.substring(3)));
            else if (element.equals(EmoteMenu.EDIT)) keys.put(key, Key.key("coreui", EmoteMenu.QUICK_PREFIX + EmoteMenu.EDIT));
        });
        return MenuRenderer.dialog(session, rekey(canvas, keys));
    }

    private static Component rekey(Component component, Map<Key, Key> keys) {
        ClickEvent click = component.clickEvent();
        if (click != null && click.payload() instanceof ClickEvent.Payload.Custom custom && keys.containsKey(custom.key())) {
            component = component.clickEvent(ClickEvent.custom(keys.get(custom.key()), custom.nbt()));
        }
        List<Component> children = component.children();
        if (children.isEmpty()) return component;
        List<Component> out = new ArrayList<>(children.size());
        for (Component child : children) out.add(rekey(child, keys));
        return component.children(out);
    }

    /** Paper 다이로그 → 서버 코덱으로 만든 값 ({@code opsClass} 의 INSTANCE: JsonOps 면 JsonElement, NbtOps 면 Tag). */
    static Object encode(Dialog dialog, String opsClass) throws ReflectiveOperationException {
        Object holder = Class.forName("io.papermc.paper.dialog.PaperDialog")
                .getMethod("bukkitToMinecraftHolder", Dialog.class).invoke(null, dialog);
        Object value = Class.forName("net.minecraft.core.Holder").getMethod("value").invoke(holder);
        Object codec = Class.forName("net.minecraft.server.dialog.Dialog").getField("DIRECT_CODEC").get(null);
        Object server = Class.forName("net.minecraft.server.MinecraftServer").getMethod("getServer").invoke(null);
        Object registries = server.getClass().getMethod("registryAccess").invoke(server);
        Class<?> dynamicOps = Class.forName("com.mojang.serialization.DynamicOps");
        Object baseOps = Class.forName(opsClass).getField("INSTANCE").get(null);
        Object ops = Class.forName("net.minecraft.core.HolderLookup$Provider")
                .getMethod("createSerializationContext", dynamicOps).invoke(registries, baseOps);
        Object result = Class.forName("com.mojang.serialization.Encoder")
                .getMethod("encodeStart", dynamicOps, Object.class).invoke(codec, ops, value);
        return Class.forName("com.mojang.serialization.DataResult").getMethod("getOrThrow").invoke(result);
    }

    /** The level folder (holding level.dat and datapacks/); the overworld's own folder sits under dimensions/ since 26.x. */
    static Path levelRoot(World world) {
        Path folder = world.getWorldFolder().toPath().toAbsolutePath().normalize();
        for (Path p = folder; p != null; p = p.getParent()) {
            if (Files.exists(p.resolve("level.dat"))) return p;
        }
        return folder;
    }

    private static boolean writeIfChanged(Path file, String text) throws IOException {
        if (Files.exists(file) && Files.readString(file, StandardCharsets.UTF_8).equals(text)) return false;
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return true;
    }
}
