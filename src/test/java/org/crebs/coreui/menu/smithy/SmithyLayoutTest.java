package org.crebs.coreui.menu.smithy;

import kr.gomsv.kokonutCore.api.smithy.SmithyService.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.bukkit.entity.Player;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.element.MenuElement;
import org.crebs.coreui.menu.shop.ShopCatalog.Wallet;
import org.crebs.coreui.menu.smithy.SmithyMenu.*;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Every state of the blacksmith fits around its ring and says what to do next (see {@link SmithyMenu}). */
class SmithyLayoutTest {
    private final Map<String, Glyph> glyphs = new HashMap<>() {
        @Override public Glyph get(Object key) {
            return computeIfAbsent((String) key, id -> {
                if (id.startsWith("item/") || id.startsWith("smithy/icon/")) return new Glyph(id, 16, 16, 8, 17, 1 << 2);
                if (id.startsWith("smithy/big/")) return new Glyph(id, 80, 80, 8, 81);
                try {
                    var image = ImageIO.read(new File("src/main/resources/bundled-glyphs/" + id + ".png"));
                    // The big pictures only have the text offset they are drawn at (tools/smithy_art.py register).
                    int offsets = id.startsWith("smithy/fx/broken/") ? 1 << 7
                            : id.startsWith("smithy/fx/gear/") || id.equals("smithy/fx/hammer") || id.equals("smithy/fx/sheet") || id.startsWith("smithy/fx/word_") ? 1 : Glyph.ALL_OFFSETS;
                    return new Glyph(id, image.getWidth(), image.getHeight(), 8, image.getWidth() + 1, offsets);
                } catch (Exception missing) {
                    throw new AssertionError("missing glyph " + id, missing);
                }
            });
        }

        @Override public boolean containsKey(Object key) {
            return !((String) key).startsWith("smithy/") || ((String) key).startsWith("smithy/big/")
                    || new File("src/main/resources/bundled-glyphs/" + key + ".png").exists();
        }
    };

    private static final Actions NOOP = new Actions() {
        public void select(Player p, int slot) { }
        public void mode(Player p, Mode mode) { }
        public void page(Player p, int delta) { }
        public void upgrade(Player p) { }
        public void light(Player p, int index) { }
        public void craft(Player p, int amount) { }
        public void dismiss(Player p) { }
        public void refresh(Player p) { }
        public void close(Player p) { }
    };

    private static final Gear PICKAXE = new Gear(0, "netherite_pickaxe", "아주아주 긴 이름을 붙인 나의 소중한 솔라리움 곡괭이", 19, "솔라리움", false);
    private static final CoreView CORES = new CoreView(List.of(new Need("아르카늄 조각", "mat_arcanium", 1, 1200),
            new Need("에고스톤", "mat_egostone", 1, 5), new Need("에테르", "mat_ether", 1, 9)), 5);
    private static final BreakView READY = new BreakView(true, true, "", 5, 5, "기본", "오리할콘", 500_000L,
            List.of(new Need("오리할콘 주괴", "mat_orichalcum", 128, 1400), new Need("황철석", "mat_pyrite", 64, 64)));
    private static final BreakView EARLY = new BreakView(true, false, "현재 테크의 강화 상한까지 강화해야 돌파할 수 있습니다.", 3, 5,
            "기본", "오리할콘", 50_000L, READY.needs());
    private static final BreakView DIAMOND = new BreakView(true, false,
            "네더라이트 장비만 돌파할 수 있습니다. 대장장이 작업대로 먼저 업그레이드하십시오.", 3, 5, "기본", null, 0, List.of());
    private static final BreakView NEVER = new BreakView(false, false, "돌파할 수 없는 장비입니다.", 3, 0, "기본", null, 0, List.of());
    private static final Wallet RICH = new Wallet(123_456_789, 99_999, 0), POOR = new Wallet(12.5, 1, 0);

    private static UpgradeView up(int level, int cap, int max, int perTier, int destroy, int cores) {
        return new UpgradeView(true, true, "", level, cap, "솔라리움", 99.5, level + 1, 1, destroy, 80_000L, 13L,
                List.of(new Need("찬란한 청금석", "mat_radiant_lapis", 10, 1234), new Need("마력 핵", "heart_of_the_sea", 8, cores)), max, perTier);
    }

    private static UpgradeView stop(String message, int level, int cap) {
        return new UpgradeView(true, false, message, level, cap, "기본", 37.5, 0, 0, 0, 0, 0, List.of(), 20, 5);
    }

    private static final List<String> RESULTS = List.of("success", "failure", "destroyed", "break", "core");

    private static SmithyFx.Strike strike(String kind) {
        return new SmithyFx.Strike(kind, new Effect(kind, kind.equals("core") ? SmithyMenu.CORE_ICON : "netherite_pickaxe", PICKAXE.name()), 2, 47_999);
    }

    private List<String> check(Mode mode, UpgradeView up, BreakView br, Wallet wallet, String effect) {
        return check(mode, up, br, wallet, effect, null);
    }

    /** The ring's middle on the canvas, which is larger than the screen by the margin the backdrop fades out in. */
    private static final int CX = SmithyMenu.CX + SmithyCanvas.MARGIN_X, CY = SmithyMenu.CY + SmithyCanvas.MARGIN_Y;

    private List<String> check(Mode mode, UpgradeView up, BreakView br, Wallet wallet, String effect, String blow) {
        Session s = new Session();
        if (blow != null) s.strike = strike(blow);
        s.busy = s.falling();
        s.broken = up(7, 10, 20, 5, 4, 6);
        s.mode = mode;
        s.slot = up == null ? -1 : 0;
        s.gaugeBefore = 88;
        if (effect != null) {
            s.effect = new Effect(effect, "netherite_pickaxe", PICKAXE.name());
            s.message = "장비가 파괴됐습니다! 복원 주문서로 되돌릴 수 있습니다. 장인의 기운 14%";
        }
        CoreMenu menu = SmithyMenu.build(glyphs, new View(s, List.of(PICKAXE), up, br, CORES, wallet), NOOP);
        List<String> texts = new ArrayList<>();
        List<LabelElement> labels = new ArrayList<>();
        for (MenuElement e : menu.getElements()) {
            if (e instanceof GlyphElement g) {
                if (!g.glyph().id().startsWith("smithy/hud/shade")) assertTrue(e.bounds().y() + e.bounds().height() <= SmithyCanvas.HEIGHT + SmithyCanvas.MARGIN_Y, "below the panel: " + e);
                assertTrue(g.glyph().supportsOffset(e.bounds().y() % 9), "no font for this height: " + e);
            }
            if (!(e instanceof LabelElement label) || SmithyCanvas.SHADOW.equals(label.properties().label().color())) continue;
            var b = e.bounds();
            String text = ((TextComponent) label.properties().label()).content();
            String where = mode + " \"" + text + "\" " + b;
            texts.add(text);
            assertTrue(b.y() % 9 < 7, "clipped text or shadow: " + where);
            assertTrue(b.x() >= SmithyCanvas.MARGIN_X + 6 && b.x() + b.width() <= SmithyCanvas.MARGIN_X + SmithyCanvas.WIDTH - 6, "off the screen: " + where);
            if (b.x() + b.width() < CX - 30 || b.x() > CX + 30) {  // beside the ring, not on it
                int near = b.x() > CX ? b.x() - CX : CX - b.x() - b.width();
                int dy = Math.max(0, Math.max(b.y() - CY, CY - b.y() - 8));
                assertTrue(Math.hypot(near, dy) > SmithyMenu.RING_R, "on the ring: " + where);
            }
            for (LabelElement other : labels) {
                var o = other.bounds();
                assertFalse(b.x() < o.x() + o.width() - 1 && o.x() < b.x() + b.width() - 1 && b.y() < o.y() + 8 && o.y() < b.y() + 8,
                        "overlaps \"" + ((TextComponent) other.properties().label()).content() + "\": " + where);
            }
            labels.add(label);
        }
        return texts;
    }

    @Test void everyStateFits() {
        List<UpgradeView> ups = List.of(up(19, 20, 20, 5, 30, 8), up(11, 12, 12, 3, 30, 2), up(3, 5, 5, 5, 0, 0),
                stop("네더라이트로 업그레이드한 뒤 돌파해야 다음 강화를 할 수 있습니다.", 5, 5), stop("돌파해야 다음 강화를 할 수 있습니다.", 5, 5),
                stop("이미 최대 강화 단계입니다.", 20, 20));
        for (Mode mode : Mode.values()) for (Wallet wallet : Arrays.asList(null, RICH, POOR)) {
            for (UpgradeView up : ups) for (BreakView br : List.of(READY, EARLY, DIAMOND, NEVER))
                for (String effect : Arrays.asList(null, "success", "failure", "break", "core")) check(mode, up, br, wallet, effect);
            check(mode, null, null, wallet, null);
            check(mode, null, null, wallet, "destroyed");
        }
        // While the hammer falls, and while the sparks fly after it.
        for (UpgradeView up : ups) for (String kind : RESULTS) {
            Mode mode = kind.equals("break") ? Mode.BREAK : kind.equals("core") ? Mode.CORE : Mode.UPGRADE;
            check(mode, up, READY, RICH, null, kind);
            boolean gone = kind.equals("destroyed");
            check(mode, gone ? null : up, gone ? null : EARLY, RICH, kind, kind);
        }
    }

    /**
     * The shader draws the hammer blow away from its glyphs: the glow behind everything on the ring, hammer and sparks over
     * it. As the client paints by text line, that is so only if they hang from the first and the last line used there.
     */
    @Test void theBlowIsPaintedAroundTheRing() {
        int left = CX - SmithyMenu.RING_R, top = CY - SmithyMenu.RING_R, side = SmithyMenu.RING_R * 2 + 1;
        for (String kind : RESULTS) for (boolean landed : new boolean[]{false, true}) {
            Session s = new Session();
            s.mode = kind.equals("break") ? Mode.BREAK : kind.equals("core") ? Mode.CORE : Mode.UPGRADE;
            s.slot = 0;
            s.strike = strike(kind);
            s.broken = up(7, 10, 20, 5, 4, 6);
            if (landed) s.effect = new Effect(kind, "netherite_pickaxe", PICKAXE.name());
            var elements = SmithyMenu.build(glyphs, new View(s, List.of(PICKAXE), up(7, 10, 20, 5, 4, 6), READY, CORES, RICH), NOOP).getElements().stream()
                    .filter(e -> !(e instanceof org.crebs.coreui.menu.element.HotspotElement)).toList();
            int glow = -1, air = -1;
            for (int i = 0; i < elements.size(); i++) if (elements.get(i) instanceof GlyphElement g && g.effect() != null) {
                int part = g.effect() >> 15 & 7;
                if (part == SmithyFx.GLOW) glow = i;
                if (part == SmithyFx.HAMMER && air < 0) air = i;
            }
            assertTrue(glow > 0 && air > glow, kind);
            for (int i = 0; i < elements.size(); i++) {
                var b = elements.get(i).bounds();
                boolean onRing = b.x() < left + side && b.x() + b.width() > left && b.y() < top + side && b.y() + b.height() > top;
                if (!onRing || elements.get(i) instanceof GlyphElement g && g.glyph().id().startsWith("smithy/hud/shade")) continue;
                String where = kind + " " + elements.get(i);
                if (i < glow) assertTrue(b.y() / 9 < top / 9 && b.y() + b.height() <= top + 9, "under the glow: " + where);
                if (i > glow) assertTrue(b.y() / 9 >= top / 9, "behind the glow: " + where);
                if (i < air) assertTrue(b.y() / 9 <= (SmithyFx.TOP_Y + SmithyCanvas.MARGIN_Y) / 9, "over the hammer: " + where);
            }
        }
    }

    /** What the player is sent carries every part of the blow in its shadow colours. (A whole page needs a server for its click frames.) */
    @Test void theBlowReachesTheClient() {
        SmithyCanvas c = new SmithyCanvas(glyphs, "test", "test");
        SmithyFx.Strike blow = strike("destroyed");
        SmithyFx.glow(c, blow);
        SmithyFx.gear(c, blow);
        SmithyFx.pip(c, blow, 200, 40, 3);
        SmithyFx.air(c, blow);
        SmithyFx.word(c, blow);
        Set<Integer> sent = new HashSet<>();
        Deque<Component> open = new ArrayDeque<>(List.of(new org.crebs.coreui.menu.render.MenuRenderer()
                .renderContent(new org.crebs.coreui.menu.session.MenuSession(c.build()), 0)));
        while (!open.isEmpty()) {
            Component part = open.pop();
            open.addAll(part.children());
            if (part.shadowColor() != null && part.shadowColor().alpha() == 246) sent.add(part.shadowColor().value());
        }
        assertEquals(Set.of(blow.argb(SmithyFx.GLOW, 0), blow.argb(SmithyFx.PIECES, 0), blow.argb(SmithyFx.GEAR, 0), blow.argb(SmithyFx.PIP, 3),
                blow.argb(SmithyFx.HAMMER, 0), blow.argb(SmithyFx.AIR, 2), blow.argb(SmithyFx.WORD, 0)), sent);
    }

    /** The shader reads the blow from a shadow colour and plays it by its own clock: both sides must mean the same. */
    @Test void theShaderPlaysWhatTheServerSends() throws Exception {
        int argb = strike("destroyed").argb(SmithyFx.PIP, 4);
        assertEquals(246, argb >>> 24);
        assertEquals(List.of(23_999, SmithyFx.PIP, 2, 4), List.of(argb & 0x7FFF, argb >> 15 & 7, argb >> 18 & 7, argb >> 21 & 7));
        Map<String, Integer> expected = Map.of("CORE_SMITHY_ALPHA", 246, "CORE_SMITHY_TICKS", SmithyFx.END, "CORE_SMITHY_HIT", SmithyFx.HIT,
                "CORE_SMITHY_RESULT", SmithyFx.RESULT, "CORE_SMITHY_WORD", SmithyFx.WORD_END, "CORE_SMITHY_RING", SmithyMenu.RING_R * 2 + 1,
                "CORE_SMITHY_LIFT", SmithyFx.TOP_Y - (SmithyMenu.CY - SmithyMenu.RING_R));
        Set<String> found = new HashSet<>();
        for (String file : List.of("stretch_quads", "quad_paint")) {
            String text = Files.readString(Path.of("src/main/resources/resource-pack/assets/coreui/shaders/include/" + file + ".glsl"));
            var constants = java.util.regex.Pattern.compile("const (?:int|float) (CORE_SMITHY_[A-Z]+) = ([0-9]+)").matcher(text);
            while (constants.find()) {
                assertEquals(expected.get(constants.group(1)), Integer.valueOf(constants.group(2)), file + " " + constants.group(1));
                found.add(constants.group(1));
            }
        }
        assertEquals(expected.keySet(), found);
        try (var files = Files.walk(Path.of("src/main/resources/bundled-glyphs/smithy/fx"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".png")).toList()) {
                var image = ImageIO.read(file.toFile());
                int w = image.getWidth() - 1, h = image.getHeight() - 1;
                for (int[] corner : new int[][]{{0, 0}, {w, 0}, {0, h}, {w, h}})
                    assertEquals(1 << 24 | 249 << 16 | w << 8 | h, image.getRGB(corner[0], corner[1]), "marks of " + file);
            }
        }
    }

    /**
     * The client paints by 9 px text line, not in the order added: two elements whose visible pixels overlap must be
     * added in line order, or the screen looks different from the preview.
     */
    @Test void paintsInTheOrderItIsBuilt() throws Exception {
        UpgradeView up = up(7, 10, 20, 5, 4, 6), capped = stop("돌파해야 다음 강화를 할 수 있습니다.", 5, 5);
        for (Mode mode : Mode.values()) for (String effect : Arrays.asList(null, "success", "failure", "destroyed", "break", "core")) {
            Session s = new Session();
            s.mode = mode;
            s.slot = 0;
            s.lit = new boolean[]{true, true, false, true, false};
            if (effect != null) s.effect = new Effect(effect, "netherite_pickaxe", PICKAXE.name());
            for (UpgradeView v : List.of(up, capped)) {
                var elements = SmithyMenu.build(glyphs, new View(s, List.of(PICKAXE), v, READY, CORES, RICH), NOOP).getElements();
                org.crebs.coreui.menu.Backdrop.assertSolid(SmithyMenu.build(glyphs, new View(s, List.of(PICKAXE), v, READY, CORES, RICH), NOOP));
                for (int j = 1; j < elements.size(); j++) for (int i = 0; i < j; i++) {
                    MenuElement a = elements.get(i), b = elements.get(j);
                    if (a.bounds().y() / 9 > b.bounds().y() / 9) assertFalse(touch(a, b), () -> mode + ": " + a.bounds() + " is painted over " + b.bounds());
                }
            }
        }
    }

    private final Map<String, java.awt.image.BufferedImage> images = new HashMap<>();

    private boolean touch(MenuElement a, MenuElement b) throws Exception {
        var p = a.bounds();
        var q = b.bounds();
        if (a instanceof org.crebs.coreui.menu.element.HotspotElement || b instanceof org.crebs.coreui.menu.element.HotspotElement) return false;
        for (int y = Math.max(p.y(), q.y()); y < Math.min(p.y() + p.height(), q.y() + q.height()); y++)
            for (int x = Math.max(p.x(), q.x()); x < Math.min(p.x() + p.width(), q.x() + q.width()); x++)
                if (visible(a, x - p.x(), y - p.y()) && visible(b, x - q.x(), y - q.y())) return true;
        return false;
    }

    private boolean visible(MenuElement e, int x, int y) throws Exception {
        if (!(e instanceof GlyphElement glyph)) return y < 8;
        String id = glyph.glyph().id();
        if (!images.containsKey(id)) {
            File file = new File("src/main/resources/bundled-glyphs/" + id + ".png");
            images.put(id, file.exists() ? ImageIO.read(file) : null);
        }
        var image = images.get(id);
        return image == null || image.getWidth() != glyph.glyph().width()  // drawn at another size (16 px item icons)
                || x < image.getWidth() && y < image.getHeight() && image.getRGB(x, y) >>> 24 > 25;
    }

    /** Tools are drawn as the inventory shows them: the flat vanilla icon, in the list and in the ring. No PNG may
     *  bring the old 3D render back. The netherite rod is a Nexo item with a flat icon of its own. */
    @Test void toolsAreDrawnFlat() {
        String art = "src/main/resources/bundled-glyphs/";
        List<String> gear = new ArrayList<>(List.of("bow"));
        for (String material : List.of("wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"))
            for (String kind : List.of("pickaxe", "shovel", "axe", "hoe", "sword", "spear")) gear.add(material + "_" + kind);
        for (String icon : gear) for (String id : List.of("item/", "smithy/icon/", "smithy/big/"))
            assertFalse(new File(art + id + icon + ".png").exists(), id + icon);
        for (String id : List.of("icon", "big", "broken", "fx/gear", "fx/broken"))
            assertTrue(new File(art + "smithy/" + id + "/netherite_fishing_rod.png").exists(), id);
        var ids = SmithyMenu.build(glyphs, new View(new Session(), List.of(new Gear(0, "netherite_fishing_rod", "네더라이트 낚싯대", 3, "기본", false)),
                        up(3, 5, 20, 5, 4, 6), READY, CORES, RICH), NOOP).getElements().stream()
                .filter(GlyphElement.class::isInstance).map(e -> ((GlyphElement) e).glyph().id()).toList();
        assertTrue(ids.contains("smithy/icon/netherite_fishing_rod"), ids.toString());
    }

    /** Everything Enchants can destroy (UpgradeRules) has its picture in pieces, not the whole gear under "파괴!". */
    @Test void destroyedGearLiesInPieces() {
        List<String> gear = new ArrayList<>(List.of("netherite_fishing_rod", "trident", "mace", "crossbow", "bow"));
        for (String material : List.of("diamond", "netherite"))
            for (String kind : List.of("pickaxe", "shovel", "axe", "hoe", "sword", "spear", "helmet", "chestplate", "leggings", "boots"))
                gear.add(material + "_" + kind);
        for (String icon : gear) {
            Session s = new Session();
            s.effect = new Effect("destroyed", icon, "장비");
            var ids = SmithyMenu.build(glyphs, new View(s, List.of(PICKAXE), null, null, CORES, RICH), NOOP).getElements().stream()
                    .filter(GlyphElement.class::isInstance).map(e -> ((GlyphElement) e).glyph().id()).toList();
            assertTrue(ids.contains("smithy/broken/" + icon), icon);
            assertFalse(ids.contains("smithy/big/" + icon), icon);
            s.strike = new SmithyFx.Strike("destroyed", s.effect, 0, 0);
            ids = SmithyMenu.build(glyphs, new View(s, List.of(PICKAXE), null, null, CORES, RICH), NOOP).getElements().stream()
                    .filter(GlyphElement.class::isInstance).map(e -> ((GlyphElement) e).glyph().id()).toList();
            assertTrue(ids.containsAll(List.of("smithy/fx/gear/" + icon, "smithy/fx/broken/" + icon)), icon);
        }
    }

    @Test void deadEndsLeadOn() {
        assertTrue(check(Mode.UPGRADE, stop("돌파해야 다음 강화를 할 수 있습니다.", 5, 5), READY, RICH, null).contains("돌파하러 가기"));
        assertTrue(check(Mode.BREAK, up(3, 5, 20, 5, 0, 8), EARLY, RICH, null).contains("강화하러 가기"));
        assertFalse(check(Mode.BREAK, up(3, 5, 20, 5, 0, 8), DIAMOND, RICH, null).contains("강화하러 가기"));
        assertTrue(check(Mode.UPGRADE, up(7, 10, 20, 5, 4, 6), EARLY, RICH, null).contains("마력 핵 만들러 가기"));
        assertTrue(check(Mode.CORE, up(7, 10, 20, 5, 4, 6), EARLY, RICH, null).contains("부족한 2개 만들기"));
        assertTrue(check(Mode.UPGRADE, up(7, 10, 20, 5, 4, 8), EARLY, POOR, null).contains("실버 79,988 부족"));
        assertTrue(check(Mode.UPGRADE, up(7, 10, 20, 5, 4, 8), EARLY, null, null).contains("+8 강화하기"), "unknown balance does not block");
    }

    @Test void nothingCanBeUpgradedRightAfterADestruction() {
        assertTrue(check(Mode.UPGRADE, null, null, RICH, "destroyed").stream().noneMatch(t -> t.contains("강화하기") || t.equals("다시 강화")));
    }

    @Test void everyGlyphIsRegistered() throws Exception {
        everyStateFits();
        String table = Files.readString(Path.of("src/main/resources/bundled-glyphs.yml"));
        for (String id : glyphs.keySet()) if (id.startsWith("smithy/hud/") || id.startsWith("smithy/fx/")) assertTrue(table.contains("  " + id + ":"), id);
    }
}
