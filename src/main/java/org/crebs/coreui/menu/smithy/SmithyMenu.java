package org.crebs.coreui.menu.smithy;

import kr.gomsv.kokonutCore.api.smithy.SmithyService;
import kr.gomsv.kokonutCore.api.smithy.SmithyService.BreakView;
import kr.gomsv.kokonutCore.api.smithy.SmithyService.CoreView;
import kr.gomsv.kokonutCore.api.smithy.SmithyService.Need;
import kr.gomsv.kokonutCore.api.smithy.SmithyService.UpgradeView;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.shop.ShopCatalog.Wallet;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 대장간 (plan/기획/toolupgrade.md 1절): {@code /coreui smithy [player]}, opened by the blacksmith NPC from the console.
 * Rules and the actual work are Kokonut-Enchants' ({@link SmithyService}); this is only the screen.
 * No window: everything floats over the game, in the player's own HUD terms.
 * <ul>
 *   <li>Ring in the middle: the gear, and one pip per level around it, a quarter per material tier.</li>
 *   <li>Hotbar below: the upgradable gear in the inventory (click to pick one; a blue mark = can break through now).
 *       Gear is only picked for the player when the screen opens, never after a destruction: the 강화 button stays
 *       where it was, and the next click must not hit another piece.</li>
 *   <li>강화: odds on the left, cost against what the player has on the right (balances are Core's display snapshot;
 *       Enchants checks the real ones), 장인의 기운 as the experience bar.</li>
 *   <li>A button that cannot work says what is missing, or leads on: 돌파하러 가기 at the tier's cap, 강화하러 가기 below
 *       it, 마력 핵 만들러 가기 when only cores are missing.</li>
 *   <li>돌파: five orbs on the ring, lit one by one in any order; the fifth runs the breakthrough. Leaving the screen or
 *       picking other gear puts the lights out and takes nothing.</li>
 *   <li>마력 핵: the three ingredients on the ring, 1개 / 모두, and exactly the ones the picked gear's next upgrade still
 *       needs.</li>
 *   <li>Every attempt is one hammer blow on the gear in the ring ({@link SmithyFx}): the screen is sent when it starts
 *       (still showing the old numbers), when the result shows and when all has died down; the client's shader moves
 *       everything in between.</li>
 * </ul>
 * Art from tools/smithy_art.py, drawing helpers in {@link SmithyCanvas}, checks in SmithyLayoutTest. 16 px vanilla item
 * icons sit at y % 9 == 2, text never on y % 9 of 7 or 8 (see {@link #clear}).
 */
public final class SmithyMenu {
    static final String ID = "kokonut-smithy";
    static final int LIGHTS = 5;
    static final DecimalFormat NUMBER = new DecimalFormat("#,##0");
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    enum Mode { UPGRADE("강화"), BREAK("돌파"), CORE("마력 핵");
        final String label;
        Mode(String label) { this.label = label; }
    }

    /** One player's screen state; kept in memory while they use it. */
    static final class Session {
        Mode mode = Mode.UPGRADE;
        int slot = -1;
        /** Pick the first gear on the next draw; only when the screen opens. */
        boolean autoPick = true;
        int page;
        /** The gauge before the last attempt, to show what a failure added; -1 = none. */
        double gaugeBefore = -1;
        boolean walletAsked;
        boolean[] lit = new boolean[LIGHTS];
        boolean busy;
        String message;
        TextColor messageColor = SmithyCanvas.DIM;
        /**
         * What the last attempt came to, or null. Destroyed gear and a breakthrough take the ring's place until the next
         * click; the others only colour the page (a failure's gauge, "다시 강화").
         */
        Effect effect;
        /** The hammer blow being played, or null; busy until its result shows. */
        SmithyFx.Strike strike;
        /** The last page drawn: kept on screen while the hammer falls. */
        View shown;
        /** What the gear that was destroyed last had been, for its dark ring. */
        UpgradeView broken;

        /** The hammer is still falling: the page keeps its old numbers and takes no clicks. */
        boolean falling() {
            return strike != null && effect == null;
        }

        /** Puts the last result away, and with it what is left of its hammer blow. */
        void clear() {
            effect = null;
            strike = null;
        }

        void lightsOut() {
            lit = new boolean[LIGHTS];
        }

        int litCount() {
            int n = 0;
            for (boolean b : lit) if (b) n++;
            return n;
        }
    }

    /**
     * A result: {@code kind} is success, failure, destroyed, break or core; icon and name are the item as it is shown
     * (see {@link #icon}).
     */
    record Effect(String kind, String icon, String name) { }

    /** One piece of gear in the list. */
    record Gear(int slot, String icon, String name, int level, String tech, boolean breakable) { }

    /**
     * Everything one frame shows; the views are for the selected gear (null when none). {@code wallet} is Core's
     * display snapshot, null while it is loading.
     */
    record View(Session session, List<Gear> gear, UpgradeView upgrade, BreakView breakthrough, CoreView core, Wallet wallet) { }

    interface Actions {
        void select(Player p, int slot);
        void mode(Player p, Mode mode);
        void page(Player p, int delta);
        void upgrade(Player p);
        void light(Player p, int index);
        void craft(Player p, int amount);
        void dismiss(Player p);
        void refresh(Player p);
        void close(Player p);
    }

    private SmithyMenu() {
    }

    /** False while the glyphs are not loaded or Kokonut-Enchants is not running. */
    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        for (String id : List.of("smithy/hud/shade_0", "smithy/hud/ring", "smithy/hud/hotbar", "smithy/num/green_0",
                "smithy/hud/button", "menu/icon/silver")) {
            if (!g.containsKey(id)) return false;
        }
        if (service(player) == null) return false;
        SESSIONS.put(player.getUniqueId(), new Session());
        player.playSound(player, Sound.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.5f, 1.2f);
        show(coreUi, player);
        return true;
    }

    public static void forget(UUID player) {
        SESSIONS.remove(player);
    }

    static SmithyService service(Player player) {
        return player.getServer().getServicesManager().load(SmithyService.class);
    }

    private static void show(CoreUi coreUi, Player player) {
        if (!player.isOnline()) return;
        Session s = SESSIONS.get(player.getUniqueId());
        SmithyService smithy = service(player);
        if (s == null || smithy == null) return;
        Actions actions = actions(coreUi, smithy, s);
        if (s.falling()) {  // the item in the inventory has already changed: do not tell before the hammer lands
            coreUi.open(player, build(coreUi.getGlyphs().all(), s.shown, actions));
            return;
        }
        List<Gear> gear = gear(coreUi, player, smithy);
        if (gear.stream().noneMatch(x -> x.slot() == s.slot)) {
            s.slot = gear.isEmpty() || !s.autoPick ? -1 : gear.getFirst().slot();
            s.lightsOut();
        }
        s.autoPick = false;
        Wallet wallet = wallet(player);
        if (wallet == null && !s.walletAsked) {  // still loading: draw once more when it is likely there
            s.walletAsked = true;
            coreUi.getServer().getScheduler().runTaskLater(coreUi, () -> {
                if (!s.busy && open(coreUi, player, s)) show(coreUi, player);
            }, 10L);
        }
        View view = new View(s, gear,
                s.slot < 0 ? null : smithy.upgradeView(player, s.slot),
                s.slot < 0 ? null : smithy.breakView(player, s.slot),
                smithy.coreView(player), wallet);
        s.shown = view;
        coreUi.open(player, build(coreUi.getGlyphs().all(), view, actions));
    }

    /** Kokonut-Core is running when this is called: {@link SmithyService} comes from it. */
    private static Wallet wallet(Player player) {
        return org.crebs.coreui.menu.kokonut.CoreBalance.wallet(player.getUniqueId()).orElse(null);
    }

    /** Whether the player is still looking at this session's screen. */
    private static boolean open(CoreUi coreUi, Player p, Session s) {
        return p.isOnline() && SESSIONS.get(p.getUniqueId()) == s
                && coreUi.getSession(p).map(session -> session.getMenu().getId().equals(ID)).orElse(false);
    }

    private static Actions actions(CoreUi coreUi, SmithyService smithy, Session s) {
        return new Actions() {
            public void select(Player p, int slot) {
                if (s.busy) return;
                s.clear();
                if (s.slot != slot) {
                    s.slot = slot;
                    s.lightsOut();
                    s.message = null;
                    p.playSound(p, Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.4f, 1.4f);
                }
                show(coreUi, p);
            }

            public void mode(Player p, Mode mode) {
                if (s.busy) return;
                s.clear();
                if (s.mode != mode) {
                    s.mode = mode;
                    s.lightsOut();
                    s.message = null;
                    p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1f);
                }
                show(coreUi, p);
            }

            public void page(Player p, int delta) {
                if (s.busy) return;
                s.clear();
                s.page += delta;
                show(coreUi, p);
            }

            public void upgrade(Player p) {
                if (s.busy) return;
                s.clear();
                s.message = null;
                s.busy = true;
                ItemStack before = p.getInventory().getItem(s.slot);
                String icon = before == null ? "barrier" : icon(coreUi, before);
                String name = before == null ? "" : name(before);
                UpgradeView old = smithy.upgradeView(p, s.slot);
                s.gaugeBefore = old.gauge();
                s.broken = old;
                show(coreUi, p);
                smithy.upgrade(p, s.slot, result -> {
                    String kind = switch (result.outcome()) {
                        case "SUCCESS" -> "success";
                        case "FAILURE" -> "failure";
                        case "DESTROYED" -> "destroyed";
                        default -> null;
                    };
                    if (kind == null) {
                        refused(coreUi, p, s, result.message());
                        return;
                    }
                    // Enchants' sentence ends with the new gauge when there is one.
                    int gauge = result.message().lastIndexOf("장인의 기운 ");
                    String charged = gauge < 0 ? "" : " · " + result.message().substring(gauge);
                    play(coreUi, p, s, new SmithyFx.Strike(kind, new Effect(kind, icon, name), tier(old, old.level()), now(p)),
                            new Effect(kind, icon, name), switch (kind) {
                                case "success" -> old.guaranteed() ? "장인의 기운으로 강화 성공" : "강화 성공";
                                case "failure" -> "강화 실패" + charged;
                                default -> "장비가 파괴됐습니다" + charged;
                            });
                });
            }

            public void light(Player p, int index) {
                if (s.busy || s.lit[index]) return;
                s.clear();
                s.lit[index] = true;
                int n = s.litCount();
                p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 0.9f, 0.7f + n * 0.15f);
                p.playSound(p, Sound.BLOCK_BEACON_AMBIENT, SoundCategory.BLOCKS, 0.3f + n * 0.1f, 1f + n * 0.1f);
                if (n < LIGHTS) {
                    show(coreUi, p);
                    return;
                }
                s.busy = true;
                show(coreUi, p);
                ItemStack before = p.getInventory().getItem(s.slot);
                Effect lead = before == null ? null : new Effect("break", icon(coreUi, before), name(before));
                smithy.breakthrough(p, s.slot, result -> {
                    ItemStack after = p.getInventory().getItem(s.slot);
                    if (!result.happened() || after == null || lead == null) {
                        refused(coreUi, p, s, result.message());
                        return;
                    }
                    UpgradeView opened = smithy.upgradeView(p, s.slot);
                    play(coreUi, p, s, new SmithyFx.Strike("break", lead, tier(opened, opened.level()), now(p)),
                            new Effect("break", icon(coreUi, after), name(after)), "이제 +" + opened.cap() + "까지 강화할 수 있습니다");
                });
            }

            public void craft(Player p, int amount) {
                if (s.busy) return;
                s.clear();
                int made = smithy.craftCores(p, amount);
                if (made <= 0) {
                    refused(coreUi, p, s, "재료가 부족합니다.");
                    return;
                }
                Effect effect = new Effect("core", CORE_ICON, "마력 핵 ×" + made);
                s.busy = true;
                play(coreUi, p, s, new SmithyFx.Strike("core", effect, 0, now(p)), effect, "마력 핵 " + made + "개를 만들었습니다");
            }

            public void dismiss(Player p) {
                if (s.busy) return;
                s.clear();
                s.message = null;
                show(coreUi, p);
            }

            public void refresh(Player p) {
                s.message = null;
                show(coreUi, p);
            }

            public void close(Player p) {
                forget(p.getUniqueId());
                coreUi.close(p);
            }
        };
    }

    /** Nothing happened and nothing was taken: the page again, with the reason. */
    private static void refused(CoreUi coreUi, Player p, Session s, String message) {
        s.busy = false;
        s.lightsOut();
        s.message = message;
        s.messageColor = SmithyCanvas.RED;
        show(coreUi, p);
    }

    private static long now(Player p) {
        return p.getWorld().getGameTime();
    }

    /**
     * Plays the hammer blow: sent now, again with the result {@link SmithyFx#RESULT} ticks later (when Enchants' result
     * sounds come) and once more when it is over. Stops drawing, but still records the result, if the player left or
     * another menu replaced this one in the meantime; a new attempt or another page takes the place of the last part.
     */
    private static void play(CoreUi coreUi, Player p, Session s, SmithyFx.Strike strike, Effect effect, String message) {
        var scheduler = coreUi.getServer().getScheduler();
        s.strike = strike;
        show(coreUi, p);
        scheduler.runTaskLater(coreUi, () -> {
            if (open(coreUi, p, s)) p.playSound(p, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.BLOCKS, 0.35f, 0.7f);
        }, SmithyFx.HIT - 2L);
        scheduler.runTaskLater(coreUi, () -> {
            if (open(coreUi, p, s)) hitSound(p, strike.kind());
        }, SmithyFx.HIT);
        scheduler.runTaskLater(coreUi, () -> {
            boolean ours = open(coreUi, p, s);
            s.busy = false;
            s.lightsOut();
            s.effect = effect;
            s.message = message;
            s.messageColor = effectColor(effect.kind());
            if (ours) show(coreUi, p);
        }, SmithyFx.RESULT);
        scheduler.runTaskLater(coreUi, () -> {
            if (s.strike != strike) return;
            s.strike = null;
            if (open(coreUi, p, s)) show(coreUi, p);
        }, SmithyFx.END + 2L);
    }

    private static void hitSound(Player p, String kind) {
        p.playSound(p, Sound.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.9f, kind.equals("core") ? 1.3f : 1.0f);
        switch (kind) {
            case "break" -> {
                p.playSound(p, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.BLOCKS, 0.7f, 1.4f);
                p.playSound(p, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, SoundCategory.BLOCKS, 0.9f, 1.2f);
            }
            case "core" -> p.playSound(p, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.BLOCKS, 0.6f, 1.4f);
            default -> p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 0.9f, 1.4f);
        }
    }

    /** The player's gear the blacksmith works on: hotbar first, then the rest of the inventory and armour slots. */
    static List<Gear> gear(CoreUi coreUi, Player player, SmithyService smithy) {
        List<Gear> out = new ArrayList<>();
        var inventory = player.getInventory();
        for (int slot = 0; slot < 41; slot++) {
            if (!smithy.isGear(player, slot)) continue;
            ItemStack stack = inventory.getItem(slot);
            var view = smithy.upgradeView(player, slot);
            out.add(new Gear(slot, icon(coreUi, stack), name(stack), view.level(), view.tech(),
                    smithy.breakView(player, slot).ready()));
        }
        return out;
    }

    /**
     * Which picture the gear has: its Nexo id when tools/smithy_art.py drew that item (NEXO_GEAR: the netherite fishing rod,
     * knives), else the vanilla item key, also for skins.
     */
    private static String icon(CoreUi coreUi, ItemStack stack) {
        String nexo = org.crebs.coreui.menu.shop.ShopGoods.nexoIdOf(stack);
        return nexo != null && coreUi.getGlyphs().all().containsKey("smithy/icon/" + nexo) ? nexo : stack.getType().getKey().getKey();
    }

    /**
     * The name shown in the list: a rename, else the item name set on it (breakthrough gear: "오리할콘 곡괭이"), else the
     * Korean vanilla name. The vanilla name is a translation the client fills in, so as plain text it would be English.
     */
    static String name(ItemStack stack) {
        var meta = stack.getItemMeta();
        if (meta != null && meta.hasCustomName()) return PLAIN.serialize(meta.customName());
        if (meta != null && meta.hasItemName()) return PLAIN.serialize(meta.itemName());
        return korean(stack.getType().name());
    }

    private static final Map<String, String> MATERIALS = Map.of("WOODEN", "나무", "STONE", "돌", "IRON", "철",
            "GOLDEN", "금", "DIAMOND", "다이아몬드", "NETHERITE", "네더라이트", "COPPER", "구리", "LEATHER", "가죽",
            "CHAINMAIL", "사슬");
    private static final Map<String, String> KINDS = Map.ofEntries(Map.entry("PICKAXE", "곡괭이"), Map.entry("SHOVEL", "삽"),
            Map.entry("AXE", "도끼"), Map.entry("HOE", "괭이"), Map.entry("SWORD", "검"), Map.entry("SPEAR", "창"),
            Map.entry("HELMET", "투구"), Map.entry("CHESTPLATE", "흉갑"), Map.entry("LEGGINGS", "레깅스"),
            Map.entry("BOOTS", "부츠"), Map.entry("FISHING_ROD", "낚싯대"), Map.entry("TRIDENT", "삼지창"),
            Map.entry("MACE", "철퇴"), Map.entry("CROSSBOW", "쇠뇌"), Map.entry("BOW", "활"));

    /** Korean vanilla name of a gear material: DIAMOND_PICKAXE -> 다이아몬드 곡괭이, FISHING_ROD -> 낚싯대. */
    static String korean(String material) {
        if (KINDS.containsKey(material)) return KINDS.get(material);
        int cut = material.indexOf('_');
        if (cut > 0) {
            String tier = MATERIALS.get(material.substring(0, cut));
            String kind = KINDS.get(material.substring(cut + 1));
            if (tier != null && kind != null) return tier + " " + kind;
        }
        return material.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** Level ring centre; its images are {@code 2 * RING_R + 1} px wide with the centre pixel in the middle. */
    static final int CX = 210, CY = 104, RING_R = 82;
    /** Where the pips and the breakthrough orbs sit on the ring (tools/smithy_art.py PIP_R, ORB_R). */
    private static final int PIP_R = 69;
    /** beam_i image offsets from the ring centre (printed by tools/smithy_art.py). */
    static final int[][] BEAMS = {{0, -58}, {32, -19}, {19, 27}, {-35, 28}, {-55, -18}};
    /** Text columns beside the ring: odds on the left, cost and button on the right. */
    static final int LEFT = 20, RIGHT = 400, COLUMN = 104;
    /** Under the ring: name, one line about it, the bar, the hotbar (icons at y + 3, on y % 9 == 2). */
    static final int NAME_Y = 190, LINE_Y = 203, BAR_Y = 215, HOTBAR_Y = 224, HOTBAR_X = CX - 91, HOTBAR_SLOTS = 9;
    /** Cost rows: icon tops on y % 9 == 2 (vanilla icons). */
    private static final int COST_Y = 29, COST_ROW = 27, BUTTON_Y = 147, BUTTON_H = 20;
    /** The icon Enchants gives 마력 핵 (upgrade/Ingredient.MAGIC_CORE). */
    static final String CORE_ICON = "heart_of_the_sea";

    /** One frame; pure apart from the callbacks, so the preview tool can build it. */
    static CoreMenu build(Map<String, Glyph> g, View v, Actions act) {
        Session s = v.session();
        SmithyCanvas c = new SmithyCanvas(g, ID, "대장간");
        c.image("smithy/hud/shade_0", 0, 0);
        c.image("smithy/hud/shade_1", 210, 0);
        for (Mode mode : Mode.values()) {
            int x = CX + (mode.ordinal() - 1) * 58;
            boolean on = mode == s.mode;
            c.centered(mode.label, x, 5, on ? SmithyCanvas.GOLD : SmithyCanvas.DIM);
            if (on) c.image("smithy/hud/tab_line", x - 14, 16);
            boolean ready = mode == Mode.BREAK && !on && v.breakthrough() != null && v.breakthrough().ready();
            if (ready) c.image("smithy/hud/mark", x + 12, 4);
            c.click(x - 27, 1, 54, 18, p -> act.mode(p, mode), ready ? HoverEvent.showText(Component.text("고른 장비를 돌파할 수 있습니다")) : null);
        }
        c.image("smithy/hud/close", 392, 5);
        c.click(388, 1, 18, 18, act::close, HoverEvent.showText(Component.text("닫기")));

        Gear selected = null;
        for (Gear x : v.gear()) if (x.slot() == s.slot) selected = x;
        if (s.strike != null) SmithyFx.glow(c, s.strike);
        switch (s.mode) {
            case UPGRADE -> upgradePage(c, s, selected, v, act);
            case BREAK -> breakPage(c, s, selected, v, act);
            case CORE -> corePage(c, s, selected, v, act);
        }
        if (s.strike != null) SmithyFx.air(c, s.strike);
        hotbar(c, s, v.gear(), act);
        return c.build();
    }

    private static void ringImage(SmithyCanvas c, String id) {
        c.image("smithy/hud/" + id, CX - RING_R, CY - RING_R);
    }

    private static void glow(SmithyCanvas c, String id) {
        c.image("smithy/hud/" + id, CX - 78, CY - 78);
    }

    private static void bigItem(SmithyCanvas c, String icon) {
        c.bigItem(icon, CX - 40, CY - 40);
    }

    private static void name(SmithyCanvas c, String name, String after, TextColor color) {
        c.centered(c.fit(name, 200 - c.width(after)) + after, CX, NAME_Y, color);
    }

    /** The line under the name: the last message (a refusal, a result) wins over the page's own hint. */
    private static void line(SmithyCanvas c, Session s, String hint, TextColor color) {
        if (s.message != null) c.centered(c.fit(s.message, 380), CX, LINE_Y, s.messageColor);
        else if (hint != null) c.centered(hint, CX, LINE_Y, color);
    }

    private static TextColor effectColor(String kind) {
        return switch (kind) {
            case "success" -> SmithyCanvas.GOLD;
            case "failure" -> SmithyCanvas.DIM;
            case "destroyed" -> SmithyCanvas.RED;
            case "break" -> SmithyCanvas.BLUE;
            default -> SmithyCanvas.VIOLET;
        };
    }

    /** The gear in the ring, under the hammer while a blow is played. */
    private static void ringItem(SmithyCanvas c, Session s, String icon) {
        if (s.strike != null) SmithyFx.gear(c, s.strike);
        else bigItem(c, icon);
    }

    /** A click on the ring puts a destruction or a breakthrough away. */
    private static void dismissable(SmithyCanvas c, Actions act) {
        c.click(CX - RING_R, CY - RING_R, RING_R * 2 + 1, RING_R * 2 + 1, act::dismiss, HoverEvent.showText(Component.text("눌러서 계속")));
    }

    /** Destroyed gear: its ring with every light out, and its pieces on a dim red glow. */
    private static void destroyedRing(SmithyCanvas c, Session s, Actions act) {
        glow(c, "glow_red");
        UpgradeView was = s.broken;
        levelRing(c, s, 0, 0, false, was == null ? 0 : was.max(), was == null ? 0 : was.perTier());
        String pieces = "smithy/broken/" + s.effect.icon();
        if (s.strike != null) SmithyFx.gear(c, s.strike);
        else if (c.has(pieces)) c.image(pieces, CX - 60, CY - 60);
        else bigItem(c, s.effect.icon());
        name(c, s.effect.name(), "", SmithyCanvas.RED);
        dismissable(c, act);
    }

    /** The gear as the player's own hotbar: icon, level, a blue mark when it can break through; pages of nine. */
    private static void hotbar(SmithyCanvas c, Session s, List<Gear> gear, Actions act) {
        int pages = Math.max(1, (gear.size() + HOTBAR_SLOTS - 1) / HOTBAR_SLOTS);
        s.page = Math.clamp(s.page, 0, pages - 1);
        c.image("smithy/hud/hotbar", HOTBAR_X, HOTBAR_Y);
        if (pages > 1) {
            c.text("◀", HOTBAR_X - 14, HOTBAR_Y + 7, SmithyCanvas.TEXT);
            c.click(HOTBAR_X - 19, HOTBAR_Y, 18, 22, p -> act.page(p, -1), HoverEvent.showText(Component.text("이전 장비")));
            c.text("▶", HOTBAR_X + 187, HOTBAR_Y + 7, SmithyCanvas.TEXT);
            c.click(HOTBAR_X + 183, HOTBAR_Y, 18, 22, p -> act.page(p, 1), HoverEvent.showText(Component.text("다음 장비")));
            c.text((s.page + 1) + " / " + pages, HOTBAR_X + 204, HOTBAR_Y + 7, SmithyCanvas.DIM);
        }
        for (int i = 0; i < HOTBAR_SLOTS && s.page * HOTBAR_SLOTS + i < gear.size(); i++) {  // under every icon and level
            if (gear.get(s.page * HOTBAR_SLOTS + i).slot() == s.slot) c.image("smithy/hud/hotbar_on", HOTBAR_X + i * 20 - 1, HOTBAR_Y - 1);
        }
        for (int i = 0; i < HOTBAR_SLOTS; i++) {
            int index = s.page * HOTBAR_SLOTS + i;
            if (index >= gear.size()) break;
            Gear row = gear.get(index);
            int x = HOTBAR_X + i * 20;
            c.item(row.icon(), x + 3, HOTBAR_Y + 3);
            if (row.breakable()) c.image("smithy/hud/mark", x + 12, HOTBAR_Y + 3);
            String level = "+" + row.level();
            c.text(level, x + 21 - c.width(level), HOTBAR_Y + 12, SmithyCanvas.WHITE);
            Component hover = Component.text(row.name() + " +" + row.level() + (row.tech().equals("기본") ? "" : " · " + row.tech()));
            if (row.breakable()) hover = hover.appendNewline().append(Component.text("돌파할 수 있습니다", SmithyCanvas.BLUE));
            c.click(x + 1, HOTBAR_Y, 20, 22, p -> act.select(p, row.slot()), HoverEvent.showText(hover));
        }
    }

    private static TextColor techColor(String tech) {
        return switch (tech) {
            case "오리할콘" -> TextColor.color(0xFFB27A);
            case "미스릴" -> TextColor.color(0x9FF0D8);
            case "솔라리움" -> TextColor.color(0xFFD24A);
            default -> SmithyCanvas.TEXT;
        };
    }

    private static void noGear(SmithyCanvas c, Session s, View v, Actions act) {
        boolean empty = v.gear().isEmpty();
        if (s.effect != null && s.effect.kind().equals("destroyed")) {
            destroyedRing(c, s, act);
            int y = paragraph(c, "파괴된 장비는 인벤토리에 남아 있습니다.", 36, SmithyCanvas.TEXT);
            paragraph(c, "복원 주문서를 쓰면 강화 직전 상태로 돌아옵니다.", y + 6, SmithyCanvas.TEXT);
            if (!empty) rightParagraph(c, "이어서 하려면 아래에서 장비를 고르십시오.", 36);
        } else {
            ringImage(c, "ring");
            c.centered(empty ? "강화할 수 있는" : "아래 칸에서", CX, 93, SmithyCanvas.TEXT);
            c.centered(empty ? "장비가 없습니다" : "장비를 고르십시오", CX, 105, SmithyCanvas.TEXT);
            paragraph(c, "다이아몬드·네더라이트 도구와 방어구, 네더라이트 낚싯대, 삼지창·철퇴·쇠뇌·활을 강화할 수 있습니다.", 36, SmithyCanvas.DIM);
        }
        line(c, s, null, SmithyCanvas.TEXT);
    }

    /** Lines in the left column; returns the y after the last one. */
    private static int paragraph(SmithyCanvas c, String text, int y, TextColor color) {
        for (String line : wrap(c, text, COLUMN)) {
            c.text(line, LEFT, clear(y), color);
            y += 12;
        }
        return y;
    }

    private static void rightParagraph(SmithyCanvas c, String text, int y) {
        for (String line : wrap(c, text, COLUMN)) {
            c.right(line, RIGHT, clear(y), SmithyCanvas.TEXT);
            y += 12;
        }
    }

    /**
     * Text on the last pixel row of a 9 px line is cut off in game, and its shadow is one lower: both move down to the
     * next line.
     */
    static int clear(int y) {
        return y % 9 >= 7 ? y + 9 - y % 9 : y;
    }

    private static void upgradePage(SmithyCanvas c, Session s, Gear selected, View view, Actions act) {
        UpgradeView v = view.upgrade();
        if (selected == null || v == null) {
            noGear(c, s, view, act);
            return;
        }
        BreakView next = view.breakthrough();
        int limit = limit(v, next);
        boolean canBreak = next != null && next.ready(), done = v.max() > 0 && v.level() >= limit;
        glow(c, "glow_ember");
        levelRing(c, s, v.level(), v.cap(), v.ready(), limit, v.perTier());
        ringItem(c, s, selected.icon());
        name(c, selected.name(), " +" + v.level(), techColor(v.tech()));
        artisan(c, s, v);

        if (!v.ready()) {
            c.text(done ? "강화 완료" : "+" + v.level() + " 달성", LEFT, 36, done ? SmithyCanvas.GREEN : SmithyCanvas.GOLD);
            int y = paragraph(c, v.message(), 54, SmithyCanvas.TEXT);
            if (canBreak) {
                paragraph(c, "돌파하면 +" + (v.cap() + 1) + "부터 이어서 강화합니다.", y + 6, SmithyCanvas.BLUE);
                c.right(next.to() + " 돌파 비용", RIGHT, 18, techColor(next.to()));
                costs(c, view, next.needs(), next.silver(), 0, act);
                button(c, "돌파하러 가기", BUTTON_Y, p -> act.mode(p, Mode.BREAK));
            }
            return;
        }
        odds(c, v);
        costs(c, view, v.needs(), v.silver(), v.gold(), act);
        boolean again = s.effect != null && s.effect.kind().equals("failure");
        if (s.busy) button(c, "강화하는 중…", BUTTON_Y, null);
        else if (!missing(c, view, v.needs(), v.silver(), v.gold(), act))
            button(c, again ? "다시 강화" : "+" + v.target() + " 강화하기", BUTTON_Y, act::upgrade);
    }

    /** Left column: chance of success, of destruction when there is one, and what a failure or success does. */
    private static void odds(SmithyCanvas c, UpgradeView v) {
        if (v.guaranteed()) {
            c.bigNumber("100%", "green", LEFT, 30);
            c.text("확정 성공", LEFT, 49, SmithyCanvas.GREEN);
            paragraph(c, "장인의 기운이 가득 차서 반드시 성공합니다.", 72, SmithyCanvas.GOLD);
            c.text("성공하면 각인 슬롯 +1", LEFT, 102, SmithyCanvas.TEXT);
            return;
        }
        c.bigNumber(v.success() + "%", "green", LEFT, 30);
        c.text("성공", LEFT, 49, SmithyCanvas.GREEN);
        int y = 72, fail = 100 - v.success() - v.destroy();
        if (v.destroy() > 0) {
            c.bigNumber(v.destroy() + "%", "red", LEFT, 70);
            c.text("파괴", LEFT, 90, SmithyCanvas.RED);
            c.click(LEFT - 2, 68, 60, 34, p -> { }, HoverEvent.showText(
                    Component.text("파괴되면 장비를 쓸 수 없게 됩니다").appendNewline()
                            .append(Component.text("복원 주문서로 강화 직전 상태로 되돌릴 수 있습니다"))));
            y = 108;
        }
        if (fail > 0) {
            c.text("실패 " + fail + "%", LEFT, y, SmithyCanvas.TEXT);
            c.text("단계는 그대로", LEFT, y + 12, SmithyCanvas.DIM);
            y += 30;
        }
        c.text("성공하면 각인 슬롯 +1", LEFT, y, SmithyCanvas.TEXT);
    }

    /** The gear's last level: its tier's cap when it cannot break through (netherite fishing rod), else {@code max}. */
    private static int limit(UpgradeView v, BreakView next) {
        return next != null && !next.breakable() ? Math.min(v.cap(), v.max()) : v.max();
    }

    private static final String[] TIER_KEYS = {"d", "o", "m", "s"}, TIER_NAMES = {"기본", "오리할콘", "미스릴", "솔라리움"};
    /** Where quarter t of the ring (clockwise from the top) starts in the ring image, in radii. */
    private static final int[][] QUARTERS = {{1, 0}, {1, 1}, {0, 1}, {0, 0}};

    private static int tier(UpgradeView v, int level) {
        return Math.clamp(level / Math.max(1, v.perTier()), 0, 3);
    }

    /**
     * One pip per level, clockwise from the top: a quarter of the ring per material tier, the whole ring for gear with
     * a single tier. An arc is coloured once its tier is open; hovering the ring names the tiers. {@code ready}: the
     * next level can be tried, so its pip is lit up.
     */
    private static void levelRing(SmithyCanvas c, Session s, int level, int cap, boolean ready, int limit, int perTier) {
        ringImage(c, "ring");
        if (limit <= 0 || perTier <= 0) return;
        int tiers = Math.min(4, (limit + perTier - 1) / perTier);
        if (tiers == 1) {
            if (cap > 0) ringImage(c, "arc_full");
        } else for (int t = 0; t < tiers; t++) {
            if (t * perTier < cap) c.image("smithy/hud/arc_" + TIER_KEYS[t],
                    CX - RING_R + QUARTERS[t][0] * RING_R, CY - RING_R + QUARTERS[t][1] * RING_R);
        }
        // The client paints by text line (y / 9): pips next to each other overlap by their light, so in that order.
        List<Piece> pieces = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            int at = i, tier = Math.min(3, i / perTier);
            double a = Math.toRadians(tiers == 1 ? (i + 0.5) * 360 / limit : tier * 90 + (i % perTier + 0.5) * 90 / perTier);
            int x = CX + (int) Math.round(PIP_R * Math.sin(a)), y = CY - (int) Math.round(PIP_R * Math.cos(a));
            boolean next = i == level && ready;
            String pip = "smithy/hud/pip_" + (i < level ? TIER_KEYS[tier] + "_on" : next ? TIER_KEYS[tier] + "_next"
                    : i < cap ? TIER_KEYS[tier] + "_open" : "lock");
            int half = next ? 13 : 6;
            pieces.add(new Piece(y - half, () -> c.image(pip, x - half, y - half)));
            int order = s.strike == null || s.effect == null ? -1 : switch (s.effect.kind()) {
                case "success" -> at == level - 1 ? 0 : -1;
                case "break" -> at >= cap - perTier && at < cap ? at - (cap - perTier) : -1;
                default -> -1;
            };
            if (order >= 0) pieces.add(new Piece(y - 4, () -> SmithyFx.pip(c, s.strike, x, y, order)));
        }
        paint(pieces);
        if (level <= 0 && cap <= 0) return;
        Component hover = Component.text("+" + level + " / +" + limit, SmithyCanvas.GOLD);
        for (int t = 0; t < tiers && tiers > 1; t++) {
            boolean open = t * perTier < cap;
            hover = hover.appendNewline().append(Component.text(TIER_NAMES[t] + "  +" + (t * perTier + 1) + " ~ +"
                    + Math.min(limit, (t + 1) * perTier) + (open ? "" : "  (돌파 필요)"), open ? techColor(TIER_NAMES[t]) : SmithyCanvas.DIM));
        }
        c.click(CX - 60, CY - 60, 121, 121, p -> { }, HoverEvent.showText(hover));
    }

    /** Something drawn from {@code y} down. */
    private record Piece(int y, Runnable draw) { }

    private static void paint(List<Piece> pieces) {
        pieces.sort(java.util.Comparator.comparingInt(piece -> piece.y() / 9));
        pieces.forEach(piece -> piece.draw().run());
    }

    /** 장인의 기운 as the experience bar; right after a failure the line above says what it added. */
    private static void artisan(SmithyCanvas c, Session s, UpgradeView v) {
        boolean full = v.gauge() >= 100;
        line(c, s, "장인의 기운 " + percent(v.gauge()), full ? SmithyCanvas.GOLD : SmithyCanvas.XP);
        c.experience(HOTBAR_X, BAR_Y, v.gauge() / 100.0);
        Component hover = Component.text("장인의 기운 " + percent(v.gauge()));
        double added = v.gauge() - s.gaugeBefore;
        if (s.effect != null && s.effect.kind().equals("failure") && s.gaugeBefore >= 0 && added > 0) {
            c.text("+" + percent(added), HOTBAR_X + 187, BAR_Y - 2, SmithyCanvas.XP);
            hover = hover.append(Component.text("  +" + percent(added), SmithyCanvas.XP));
        }
        c.click(HOTBAR_X, LINE_Y - 1, 182, 20, p -> { }, HoverEvent.showText(hover.appendNewline()
                .append(Component.text("실패하면 차오르고, 100%가 되면 다음 강화가 반드시 성공합니다"))));
    }

    /** What it takes, right-aligned beside its icon: name over "보유 / 필요". A missing 마력 핵 leads to its page. */
    private static void costs(SmithyCanvas c, View view, List<Need> needs, long silver, long gold, Actions act) {
        int y = COST_Y;
        for (Need need : needs) {
            boolean craft = need.icon().equals(CORE_ICON) && !need.enough();
            c.item(need.icon(), RIGHT - 16, y);
            cost(c, need.name(), need.have(), need.amount(), y, craft ? p -> act.mode(p, Mode.CORE) : null,
                    craft ? "눌러서 마력 핵 만들기" : null);
            y += COST_ROW;
        }
        Wallet w = view.wallet();
        if (silver > 0) {
            c.image("menu/icon/silver", RIGHT - 16, y);
            cost(c, "실버", w == null ? -1 : (long) w.silver(), silver, y, null, null);
            y += COST_ROW;
        }
        if (gold > 0) {
            c.image("menu/icon/gold", RIGHT - 16, y);
            cost(c, "골드", w == null ? -1 : w.gold(), gold, y, null, null);
        }
    }

    /** {@code have} -1 = not known yet: only the needed amount. */
    private static void cost(SmithyCanvas c, String name, long have, long need, int y, java.util.function.Consumer<Player> action, String tip) {
        int x = RIGHT - 20;
        c.right(name, x, y, SmithyCanvas.TEXT);
        String amount = have < 0 ? NUMBER.format(need) : " / " + NUMBER.format(need);
        c.right(amount, x, y + 10, SmithyCanvas.TEXT);
        if (have >= 0) c.right(amount(have), x - c.width(amount), y + 10, have >= need ? SmithyCanvas.GREEN : SmithyCanvas.RED);
        c.click(RIGHT - COLUMN, y - 1, COLUMN, 22, action == null ? p -> { } : action, HoverEvent.showText(Component.text(
                tip != null ? tip : name + " " + NUMBER.format(need) + " 필요" + (have < 0 ? "" : " · " + NUMBER.format(have) + " 보유"))));
    }

    /** From a million on in 만, so a rich player's balance still fits beside the cost. */
    static String amount(long value) {
        return value < 1_000_000 ? NUMBER.format(value) : NUMBER.format(value / 10_000) + "만";
    }

    /** The button in place of the action when something is short: what is missing, or the way to make it. */
    private static boolean missing(SmithyCanvas c, View view, List<Need> needs, long silver, long gold, Actions act) {
        Need core = null;
        for (Need need : needs) {
            if (need.enough()) continue;
            if (need.icon().equals(CORE_ICON) && view.core() != null && view.core().possible() > 0) {
                core = need;
                continue;
            }
            String label = need.name() + " " + NUMBER.format(need.amount() - need.have()) + "개 부족";
            button(c, c.width(label) <= COLUMN - 6 ? label : need.name() + " 부족", BUTTON_Y, null);
            return true;
        }
        if (core != null) {
            button(c, "마력 핵 만들러 가기", BUTTON_Y, p -> act.mode(p, Mode.CORE));
            return true;
        }
        Wallet w = view.wallet();
        if (w == null || w.silver() >= silver && w.gold() >= gold) return false;
        // The balance is a snapshot that may be seconds old, so a click looks again instead of doing nothing.
        String what = w.silver() < silver ? "실버 " + NUMBER.format((long) Math.ceil(silver - w.silver())) : "골드 " + NUMBER.format(gold - w.gold());
        c.image("smithy/hud/button_off", RIGHT - COLUMN, BUTTON_Y);
        c.centered(what + " 부족", RIGHT - COLUMN / 2, BUTTON_Y + 6, SmithyCanvas.RED);
        c.click(RIGHT - COLUMN, BUTTON_Y, COLUMN, BUTTON_H, act::refresh, HoverEvent.showText(Component.text("눌러서 잔액 다시 확인")));
        return true;
    }

    /** The stone button of the right column; {@code action} null = dark and not clickable. */
    private static void button(SmithyCanvas c, String label, int y, java.util.function.Consumer<Player> action) {
        c.image(action != null ? "smithy/hud/button" : "smithy/hud/button_off", RIGHT - COLUMN, y);
        c.centered(label, RIGHT - COLUMN / 2, y + 6, action != null ? SmithyCanvas.WHITE : SmithyCanvas.OFF);
        if (action != null) c.click(RIGHT - COLUMN, y, COLUMN, BUTTON_H, action, null, true);
    }

    private static void breakPage(SmithyCanvas c, Session s, Gear selected, View view, Actions act) {
        BreakView v = view.breakthrough();
        if (selected == null || v == null) {
            noGear(c, s, view, act);
            return;
        }
        boolean rich = view.wallet() == null || view.wallet().silver() >= v.silver();
        boolean can = v.ready() && v.enoughItems() && rich && !s.busy;
        boolean below = v.to() != null && v.level() < v.cap() && view.upgrade() != null && view.upgrade().ready();
        UpgradeView now = view.upgrade();
        if (s.effect != null && s.effect.kind().equals("break") && now != null) {  // the tier it opened, until a click
            glow(c, "glow_blue");
            levelRing(c, s, now.level(), now.cap(), now.ready(), limit(now, v), now.perTier());
            ringItem(c, s, selected.icon());
            name(c, selected.name(), " +" + now.level(), techColor(now.tech()));
            line(c, s, null, SmithyCanvas.BLUE);
            dismissable(c, act);
        } else {
            orbRing(c, s, selected, v, can, act);
            name(c, selected.name(), " +" + v.level(), techColor(v.from()));
            line(c, s, s.busy ? "빛이 모이는 중…" : can ? "구슬 5개를 모두 누르면 돌파합니다"
                    : v.ready() ? "비용이 모이면 구슬에 불이 들어옵니다" : null, can || s.busy ? SmithyCanvas.BLUE : SmithyCanvas.DIM);
        }
        if (v.ready()) c.image("smithy/hud/light_" + s.litCount(), HOTBAR_X, BAR_Y);

        // Left: what becomes of it.
        int y = 36;
        if (v.to() != null) {
            c.text(v.from().equals("기본") ? "네더라이트" : v.from(), LEFT, y, SmithyCanvas.DIM);
            c.text("→ " + v.to(), LEFT, y + 12, techColor(v.to()));
            y = 72;
        }
        if (v.ready()) {
            c.bigNumber("100%", "green", LEFT, y - 2);
            c.text("성공", LEFT, y + 18, SmithyCanvas.GREEN);
            c.text("단계와 각인은 그대로", LEFT, y + 36, SmithyCanvas.TEXT);
            c.text("돌파 후 +" + (v.cap() + 1) + "부터 강화", LEFT, y + 48, SmithyCanvas.TEXT);
            if (can) paragraph(c, "도중에 닫으면 아무것도 쓰지 않습니다.", y + 66, SmithyCanvas.DIM);
        } else if (below) {
            y = paragraph(c, "+" + v.cap() + "까지 강화하면 돌파할 수 있습니다.", y, SmithyCanvas.GOLD);
            c.text("지금 +" + v.level(), LEFT, clear(y + 6), SmithyCanvas.TEXT);
        } else paragraph(c, v.message(), y, SmithyCanvas.GOLD);

        if (v.to() != null) costs(c, view, v.needs(), v.silver(), 0, act);
        if (s.busy) button(c, "돌파하는 중…", BUTTON_Y, null);
        else if (below || s.effect != null && s.effect.kind().equals("break"))
            button(c, below ? "강화하러 가기" : "이어서 강화하기", BUTTON_Y, p -> act.mode(p, Mode.UPGRADE));
        else if (v.ready() && !missing(c, view, v.needs(), v.silver(), 0, act))
            button(c, "모은 빛 " + s.litCount() + " / " + LIGHTS, BUTTON_Y, null);
    }

    /** Five orbs on the ring; each lit one sends a beam into the gear and the glow grows with them. */
    private static void orbRing(SmithyCanvas c, Session s, Gear selected, BreakView v, boolean can, Actions act) {
        int lit = s.litCount();
        ringImage(c, "ring");
        if (can || lit > 0) glow(c, "glow_blue");
        if (lit >= 3) glow(c, "glow_blue");
        // The client paints by text line (y / 9), so beams, gear and orbs are added in that order.
        List<Piece> pieces = new ArrayList<>();
        pieces.add(new Piece(CY - 40, () -> ringItem(c, s, selected.icon())));
        for (int i = 0; i < LIGHTS; i++) {
            int index = i;
            double a = Math.toRadians(i * 72);
            int x = CX + (int) Math.round(PIP_R * Math.sin(a)), y = CY - (int) Math.round(PIP_R * Math.cos(a));
            String orb = "smithy/hud/orb_" + (s.lit[i] ? "on" : can ? "ready" : "off");
            if (s.lit[i]) {
                pieces.add(new Piece(y - 16, () -> c.image("smithy/hud/glow_orb", x - 16, y - 16)));
                pieces.add(new Piece(CY + BEAMS[i][1], () -> c.image("smithy/hud/beam_" + index, CX + BEAMS[index][0], CY + BEAMS[index][1])));
            }
            pieces.add(new Piece(y - 10, () -> c.image(orb, x - 10, y - 10)));
            if (can && !s.lit[i]) c.click(x - 14, y - 14, 29, 29, p -> act.light(p, index), HoverEvent.showText(Component.text("눌러서 빛 모으기")));
        }
        paint(pieces);
    }

    private static void corePage(SmithyCanvas c, Session s, Gear selected, View view, Actions act) {
        CoreView v = view.core();
        int possible = v.possible(), batch = Math.min(64, possible);
        boolean made = s.effect != null && s.effect.kind().equals("core");
        ringImage(c, "ring");
        glow(c, "glow_violet");
        // Three sockets on the ring; centres chosen so the icons land on y % 9 == 2.
        List<Piece> pieces = new ArrayList<>();
        pieces.add(new Piece(CY - 40, () -> ringItem(c, s, CORE_ICON)));
        int[][] sockets = {{CX, 37}, {CX + 60, 136}, {CX - 60, 136}};
        for (int i = 0; i < Math.min(3, v.perCore().size()); i++) {
            Need need = v.perCore().get(i);
            int x = sockets[i][0], y = sockets[i][1];
            pieces.add(new Piece(y - 13, () -> {
                c.image("smithy/hud/socket", x - 13, y - 13);
                c.item(need.icon(), x - 8, y - 8);
            }));
            c.click(x - 13, y - 13, 27, 27, p -> { }, HoverEvent.showText(Component.text(need.name() + " " + NUMBER.format(need.have()) + "개 보유")));
        }
        paint(pieces);
        name(c, made ? s.effect.name() : "마력 핵", "", SmithyCanvas.VIOLET);
        line(c, s, "각 1개씩 모아 마력 핵 1개를 만듭니다", SmithyCanvas.DIM);
        c.bigNumber(String.valueOf(possible), "violet", LEFT, 30);
        c.text("만들 수 있는 개수", LEFT, 49, SmithyCanvas.VIOLET);
        int y = 72;
        for (Need need : v.perCore()) {
            c.text(need.name(), LEFT, y, SmithyCanvas.TEXT);
            c.right(NUMBER.format(need.have()) + "개", LEFT + COLUMN, y, need.have() > 0 ? SmithyCanvas.GREEN : SmithyCanvas.RED);
            y += 12;
        }
        c.text("실버는 들지 않습니다", LEFT, 114, SmithyCanvas.DIM);

        // What the picked gear's next upgrade asks for, so nobody has to remember the number.
        UpgradeView up = view.upgrade();
        Need need = selected == null || up == null || !up.ready() ? null
                : up.needs().stream().filter(n -> n.icon().equals(CORE_ICON)).findFirst().orElse(null);
        if (need == null) rightParagraph(c, "도구를 +6부터 강화할 때 씁니다.", 36);
        else {
            String after = " +" + up.target() + " 재료";
            c.right(c.fit(selected.name(), COLUMN - c.width(after)) + after, RIGHT, 18, techColor(up.tech()));
            c.item(CORE_ICON, RIGHT - 16, COST_Y);
            cost(c, need.name(), need.have(), need.amount(), COST_Y, null, null);
            int lack = need.amount() - need.have();
            if (lack <= 0) button(c, "강화하러 가기", 120, p -> act.mode(p, Mode.UPGRADE));
            else if (lack <= batch && !s.busy) button(c, "부족한 " + lack + "개 만들기", 120, p -> act.craft(p, lack));
            else if (lack > batch) rightParagraph(c, "재료를 더 모아야 합니다.", 63);
        }
        boolean can = possible > 0 && !s.busy;
        small(c, "1개", RIGHT - COLUMN, can ? p -> act.craft(p, 1) : null);
        small(c, possible > 64 ? "64개" : possible > 1 ? "모두 " + possible + "개" : "모두", RIGHT - 50, can ? p -> act.craft(p, batch) : null);
    }

    /** Half-width button on the main button's line. */
    private static void small(SmithyCanvas c, String label, int x, java.util.function.Consumer<Player> action) {
        c.image(action != null ? "smithy/hud/button_half" : "smithy/hud/button_half_off", x, BUTTON_Y);
        c.centered(label, x + 25, BUTTON_Y + 6, action != null ? SmithyCanvas.WHITE : SmithyCanvas.OFF);
        if (action != null) c.click(x, BUTTON_Y, 50, BUTTON_H, action, null, true);
    }

    /** Splits text into lines no wider than {@code max} px, breaking at spaces. */
    static List<String> wrap(SmithyCanvas c, String text, int max) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : (text == null ? "" : text).split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (c.width(next) <= max || line.isEmpty()) {
                line.setLength(0);
                line.append(next);
            } else {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
            }
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }

    static String percent(double value) {
        return value == Math.floor(value) ? (long) value + "%" : String.format(Locale.ROOT, "%.1f%%", value);
    }
}
