package org.crebs.coreui.menu.waystone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.NativeControls;
import org.crebs.coreui.menu.vanilla.VanillaCanvas;
import org.crebs.coreui.menu.waystone.Waystones.Access;
import org.crebs.coreui.menu.waystone.Waystones.Waystone;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.crebs.coreui.menu.vanilla.VanillaCanvas.HINT;
import static org.crebs.coreui.menu.vanilla.VanillaCanvas.LABEL;

/**
 * Settings of one waystone, from 설정 on the waystone screen (owner and ops only).
 * <ul>
 *   <li>Top: a vanilla panel with the name, coordinates, the access mode and (프라이빗) the allowed players.</li>
 *   <li>Under it, vanilla dialog widgets ({@link NativeControls}): the name field (and, 프라이빗, a player field), the
 *       four modes 일반 · 프라이빗 · 마을 · 퍼블릭 (the current one marked ▶), then 이름 저장, (프라이빗) 허용 추가 /
 *       허용 제거, and 목록으로.</li>
 * </ul>
 * 퍼블릭 is set, and left, by ops only. 마을 takes the village of the player who sets it. Permissions are checked
 * again on every press (an op may have been de-opped while the screen was open).
 */
public final class WaystoneSettingsMenu {
    static final String ID = "kokonut-waystone-settings";
    static final int WIDTH = 252, HEIGHT = 90;
    static final String PANEL = "waystone/ui/settings_" + WIDTH + "_" + HEIGHT;
    static final String FIELD = "name", PLAYER = "player";
    static final int FIELD_W = 236, BUTTON_W = 58, COLUMNS = 4;
    static final TextColor GREEN = TextColor.color(0x2E7D1F), RED = TextColor.color(0xB02020),
            WHITE = TextColor.color(0xFFFFFF), CURRENT = TextColor.color(0xFFE066);

    /**
     * @param key     the waystone
     * @param input   what the name field shows
     * @param player  what the player field shows (프라이빗)
     * @param message result of the last press (null = the usual hint)
     * @param error   whether {@code message} is a problem
     * @param back    the waystone screen to return to
     */
    public record State(String key, String input, String player, @Nullable String message, boolean error, WaystoneMenu.State back) {
        State say(String text, boolean problem, Map<String, String> typed) {
            return new State(key, typed.getOrDefault(FIELD, input), typed.getOrDefault(PLAYER, player), text, problem, back);
        }
    }

    public interface Actions {
        void rename(Player p, Map<String, String> typed);
        void access(Player p, Access access, Map<String, String> typed);
        void allow(Player p, Map<String, String> typed);
        void disallow(Player p, Map<String, String> typed);
        void back(Player p);
    }

    private WaystoneSettingsMenu() {
    }

    /** False while the glyphs are not loaded, or the waystone is gone / not the player's to edit. */
    static boolean open(CoreUi coreUi, Player player, String key, WaystoneMenu.State back) {
        if (!coreUi.getGlyphs().all().containsKey(PANEL)) return false;
        Waystone w = Waystones.get(key);
        if (w == null || !Waystones.canEdit(player, w)) return false;
        show(coreUi, player, new State(key, w.name(), "", null, false, back));
        return true;
    }

    private static void show(CoreUi coreUi, Player player, State state) {
        if (!player.isOnline()) return;
        Waystone w = Waystones.get(state.key());
        if (w == null) {
            coreUi.close(player);
            WaystoneSounds.refused(player);
            org.crebs.coreui.Messages.send(player, "웨이스톤이 사라졌습니다.");
            return;
        }
        coreUi.open(player, build(coreUi.getGlyphs().all(), w, state, Waystones.isOp(player), new Actions() {
            public void rename(Player p, Map<String, String> typed) {
                Waystone now = editable(p, typed);
                if (now == null) return;
                String name = typed.getOrDefault(FIELD, "");
                String problem = Waystones.nameProblem(name);
                if (problem != null) { refuse(p, state.say(problem, true, typed)); return; }
                if (name.strip().equals(now.name())) { show(coreUi, p, state.say("지금 이름과 같습니다.", false, typed)); return; }
                Waystones.rename(now.key(), name);
                WaystoneSounds.renamed(p);
                show(coreUi, p, state.say("이름을 '" + name.strip() + "'(으)로 바꿨습니다.", false, typed));
            }

            public void access(Player p, Access access, Map<String, String> typed) {
                Waystone now = editable(p, typed);
                if (now == null) return;
                if (now.access() == access) { show(coreUi, p, state.say("이미 " + access.label + " 웨이스톤입니다.", false, typed)); return; }
                boolean op = Waystones.isOp(p);
                if (!op && (access == Access.PUBLIC || now.access() == Access.PUBLIC)) {
                    refuse(p, state.say("퍼블릭은 관리자만 정하거나 풀 수 있습니다.", true, typed));
                    return;
                }
                long village = 0;
                if (access == Access.VILLAGE) {
                    village = Waystones.villageOf(p.getUniqueId());
                    if (village == 0) { refuse(p, state.say("마을에 들어가 있어야 마을 웨이스톤으로 정할 수 있습니다.", true, typed)); return; }
                }
                Waystones.setAccess(now.key(), access, village);
                if (access == Access.VILLAGE) Waystones.learnVillage(p);
                WaystoneSounds.publicToggled(p, access != Access.NORMAL);
                show(coreUi, p, state.say(access.label + " 웨이스톤이 되었습니다. " + access.description + ".", false, typed));
            }

            public void allow(Player p, Map<String, String> typed) {
                Waystone now = editable(p, typed);
                if (now == null) return;
                OfflinePlayer target = find(typed.getOrDefault(PLAYER, ""));
                if (target == null) { refuse(p, state.say("그 별명의 플레이어를 찾지 못했습니다. (접속 중이거나, 이 서버에 접속한 적이 있는 계정명이어야 합니다)", true, typed)); return; }
                // 화면·목록에는 별명(없으면 계정명)을 쓴다.
                String name = displayName(target, typed.get(PLAYER).strip());
                if (target.getUniqueId().equals(now.owner())) { refuse(p, state.say("주인은 따로 허용하지 않아도 됩니다.", true, typed)); return; }
                if (!Waystones.allow(now.key(), target.getUniqueId(), name)) { show(coreUi, p, state.say(name + "님은 이미 허용되어 있습니다.", false, typed)); return; }
                WaystoneSounds.renamed(p);
                show(coreUi, p, state.say(name + "님을 허용했습니다. 우클릭으로 활성화하면 쓸 수 있습니다.", false, clear(typed)));
            }

            public void disallow(Player p, Map<String, String> typed) {
                Waystone now = editable(p, typed);
                if (now == null) return;
                String typedName = typed.getOrDefault(PLAYER, "").strip();
                UUID target = null;
                for (Map.Entry<UUID, String> a : now.allowed().entrySet()) {
                    if (a.getValue().equalsIgnoreCase(typedName)) target = a.getKey();
                }
                if (target == null) {
                    OfflinePlayer found = find(typedName);
                    if (found != null) target = found.getUniqueId();
                }
                if (target == null || !Waystones.disallow(now.key(), target)) {
                    refuse(p, state.say("허용 목록에 없는 이름입니다.", true, typed));
                    return;
                }
                WaystoneSounds.publicToggled(p, false);
                show(coreUi, p, state.say(typedName + "님을 허용 목록에서 뺐습니다.", false, clear(typed)));
            }

            public void back(Player p) {
                WaystoneSounds.scroll(p);
                WaystoneMenu.show(coreUi, p, state.back());
            }

            /** The waystone when {@code p} may still change it; otherwise says why and returns null. */
            private @Nullable Waystone editable(Player p, Map<String, String> typed) {
                Waystone now = Waystones.get(state.key());
                if (now != null && Waystones.canEdit(p, now)) return now;
                refuse(p, state.say("이 웨이스톤을 바꿀 권한이 없습니다.", true, typed));
                return null;
            }

            private void refuse(Player p, State next) {
                WaystoneSounds.refused(p);
                show(coreUi, p, next);
            }
        }));
    }

    /** The typed text with the player field emptied (after adding or removing someone). */
    private static Map<String, String> clear(Map<String, String> typed) {
        Map<String, String> next = new java.util.HashMap<>(typed);
        next.put(PLAYER, "");
        return next;
    }

    /**
     * An online player by nickname or account name (Kokonut-Core), else one this server has seen by account name
     * (Paper's cache; never a web lookup).
     */
    private static @Nullable OfflinePlayer find(String name) {
        String n = name.strip();
        if (n.isEmpty()) return null;
        Player online = Waystones.findOnline(n);
        if (online != null) return online;
        return Bukkit.getOfflinePlayerIfCached(n);
    }

    /** Nickname when Kokonut-Core knows it, else the account name, else what was typed. */
    private static String displayName(OfflinePlayer target, String typed) {
        String name = Waystones.ownerName(target.getUniqueId());
        if (name != null && !name.isBlank()) return name;
        return target.getName() == null ? typed : target.getName();
    }

    /** One frame; pure apart from the callbacks, so the preview tool can build it. */
    public static CoreMenu build(Map<String, Glyph> g, Waystone w, State s, boolean op, Actions act) {
        VanillaCanvas c = new VanillaCanvas(g, ID, "웨이스톤 설정", WIDTH, HEIGHT);
        c.image(PANEL, 0, 0);
        c.text("웨이스톤 설정", 8, 6, LABEL);
        c.fitted(w.name(), 8, 20, WIDTH - 16, LABEL);
        c.fitted(w.x() + ", " + w.y() + ", " + w.z() + " · " + w.world(), 8, 31, WIDTH - 16, HINT);
        boolean priv = w.access() == Access.PRIVATE;
        c.fitted("모드: " + w.access().label + " — " + w.access().description, 8, 42, WIDTH - 16,
                w.access() == Access.NORMAL ? HINT : GREEN);
        if (priv) {
            String names = w.allowed().isEmpty() ? "없음 (주인만)" : String.join(", ", w.allowed().values());
            c.fitted("허용: " + names, 8, 53, WIDTH - 16, HINT);
        }
        String hint = s.message() != null ? s.message()
                : priv ? "첫 칸: 이름 (" + Waystones.NAME_MAX + "자) · 둘째 칸: 허용할 플레이어 이름"
                : "아래 칸에 새 이름을 적고 이름 저장을 누르십시오 (" + Waystones.NAME_MAX + "자까지)";
        c.fitted(hint, 8, 72, WIDTH - 16, s.message() == null ? HINT : s.error() ? RED : GREEN);

        List<NativeControls.Button> buttons = new ArrayList<>();
        for (Access a : Access.values()) {
            boolean current = a == w.access();
            boolean locked = !op && (a == Access.PUBLIC || w.access() == Access.PUBLIC) && !current;
            buttons.add(new NativeControls.Button((current ? "▶" : "") + a.label, current ? CURRENT : locked ? HINT : WHITE,
                    (Glyph) null, BUTTON_W, (p, typed) -> act.access(p, a, typed)));
        }
        buttons.add(new NativeControls.Button("이름 저장", WHITE, (Glyph) null, BUTTON_W, act::rename));
        if (priv) {
            buttons.add(new NativeControls.Button("허용 추가", WHITE, (Glyph) null, BUTTON_W, act::allow));
            buttons.add(new NativeControls.Button("허용 제거", WHITE, (Glyph) null, BUTTON_W, act::disallow));
        }
        buttons.add(new NativeControls.Button("목록으로", WHITE, (Glyph) null, BUTTON_W, (p, typed) -> act.back(p)));

        List<NativeControls.TextField> fields = new ArrayList<>();
        fields.add(new NativeControls.TextField(FIELD, s.input(), Waystones.NAME_MAX, FIELD_W));
        if (priv) fields.add(new NativeControls.TextField(PLAYER, s.player(), 16, FIELD_W));
        c.b.nativeControls(new NativeControls(fields, buttons, COLUMNS));
        return c.build();
    }
}
