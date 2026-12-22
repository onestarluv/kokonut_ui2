import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Offline preview of ShopMenu and QuestMenu: builds real frames with ShopMenu.build (the "silver" shop of shops.yml, sample wallet) and paints the
 * resulting elements to PNG. Bundled glyphs come from src/main/resources/bundled-glyphs, vanilla item icons from the
 * client jar, text from galmuri11.ttf (approximate: the client's TTF rasterizer and line offsets differ slightly).
 * Hotspots are outlined in faint red when the last argument is "hotspots".
 *
 * Build first (gradlew build), then from Kokonut_UI:
 * java -cp "build/classes/java/main;build/resources/main;<compile classpath>" tools/MenuPreview.java
 *      "%APPDATA%/.minecraft/versions/26.3/26.3.jar" docs/shop-preview [hotspots]
 */
public class MenuPreview {
    static final int SCALE = 3;
    static final Path RES = Path.of("src/main/resources");
    static final Map<String, String> VANILLA = new HashMap<>();
    static final Map<String, Integer> HEIGHTS = new HashMap<>(), VANILLA_HEIGHT = new HashMap<>();
    static ZipFile client;
    static Font font;

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) throws Exception {
        client = new ZipFile(args[0]);
        String out = args[1];
        boolean hotspots = args.length > 2 && args[2].equals("hotspots");
        readYaml();
        try (InputStream in = Files.newInputStream(RES.resolve("resource-pack/assets/coreui/font/galmuri11.ttf"))) {
            font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(8f * SCALE);
        }
        Map<String, Glyph> glyphs = new HashMap<>() {
            @Override public Glyph get(Object key) { return glyph((String) key); }
            @Override public boolean containsKey(Object key) { return glyph((String) key) != null; }
        };
        if (List.of(args).contains("smithy")) {  // only the blacksmith: smithy-preview-*.png (needs the Kokonut-Core jar)
            smithy(glyphs, out.replace("shop-preview", "smithy-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("settings")) {  // only the settings screen: settings-preview-*.png
            settings(glyphs, out.replace("shop-preview", "settings-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("nickname")) {  // only the rename form: nickname-preview-*.png (needs the Kokonut-Core jar)
            nickname(glyphs, out.replace("shop-preview", "nickname-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("gem")) {  // only the gem cutting screens: gem-preview-*.png
            gem(glyphs, out.replace("shop-preview", "gem-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("emote")) {  // only the emote wheel and slot editor: emote-preview-*.png
            emote(glyphs, out.replace("shop-preview", "emote-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("waystone")) {  // only the waystone screen: waystone-preview-*.png
            waystone(glyphs, out.replace("shop-preview", "waystone-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("travel")) {  // only the server travel screens: travel-preview-*.png
            travel(glyphs, out.replace("shop-preview", "travel-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("shipping")) {  // only the shipping bin: shipping-preview-*.png
            shipping(glyphs, out.replace("shop-preview", "shipping-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("furniture")) {  // only the furniture workbench: furniture-preview-*.png
            furniture(glyphs, out.replace("shop-preview", "furniture-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("pet")) {  // only the pet screens: pet-preview-*.png
            pet(glyphs, out.replace("shop-preview", "pet-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("skill")) {  // only the skill screens: skill-preview-*.png
            skill(glyphs, out.replace("shop-preview", "skill-preview"), hotspots);
            return;
        }

        Class<?> menu = Class.forName("org.crebs.coreui.menu.shop.ShopMenu");
        Class<?> catalog = Class.forName("org.crebs.coreui.menu.shop.ShopCatalog");
        Class<?> state = Class.forName("org.crebs.coreui.menu.shop.ShopMenu$State");
        Class<?> wallet = Class.forName("org.crebs.coreui.menu.shop.ShopCatalog$Wallet");
        Class<?> actions = Class.forName("org.crebs.coreui.menu.shop.ShopMenu$Actions");
        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(RES.resolve("shops.yml").toFile());
        Map<String, ?> shops = (Map<String, ?>) catalog.getMethod("loadAll", org.bukkit.configuration.ConfigurationSection.class,
                java.util.function.Consumer.class, java.util.function.Predicate.class).invoke(null, yaml,
                (java.util.function.Consumer<String>) System.out::println,
                (java.util.function.Predicate<String>) key -> VANILLA.containsKey("item/" + key));
        Object buyShop = shops.get("silver");
        Constructor<?> newState = state.getDeclaredConstructor(String.class, int.class, String.class, int.class);
        newState.setAccessible(true);
        Object purse = wallet.getConstructor(double.class, long.class, long.class).newInstance(1234.5, 18L, 7L);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        Method build = menu.getDeclaredMethod("build", Map.class, catalog, state, wallet, actions);
        build.setAccessible(true);

        Object poor = wallet.getConstructor(double.class, long.class, long.class).newInstance(320.0, 0L, 0L);
        Object[][] frames = {
                {"buy", buyShop, newState.newInstance("", 0, "orange_sapling#1", 2), purse},
                {"buy-search", buyShop, newState.newInstance("ㅂㅅ", 0, null, 1), purse},
                {"buy-short", buyShop, newState.newInstance("", 0, "kiwi_sapling#3", 1), poor},
        };
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, f[1], f[2], f[3], noop);
            String file = out + "-" + f[0] + ".png";
            render(m, hotspots, new File(file));
            System.out.println("wrote " + file + " (" + m.getElements().size() + " elements)");
        }

        // Quest journal (QuestMenu) and NPC offer (QuestOfferMenu) with the sample catalog: quest-preview-*.png.
        Class<?> qCatalog = Class.forName("org.crebs.coreui.menu.quest.QuestCatalog");
        Class<?> qStatus = Class.forName("org.crebs.coreui.menu.quest.QuestCatalog$Status");
        Class<?> qView = Class.forName("org.crebs.coreui.menu.quest.QuestProgress$View");
        Method viewOf = Class.forName("org.crebs.coreui.menu.quest.QuestProgress").getDeclaredMethod("of", Map.class);
        viewOf.setAccessible(true);
        Object quests = qCatalog.getField("SAMPLE").get(null), progress = viewOf.invoke(null, Map.of());
        String questOut = out.replace("shop-preview", "quest-preview");

        Class<?> jMenu = Class.forName("org.crebs.coreui.menu.quest.QuestMenu");
        Class<?> jState = Class.forName("org.crebs.coreui.menu.quest.QuestMenu$State");
        Class<?> jActions = Class.forName("org.crebs.coreui.menu.quest.QuestMenu$Actions");
        Constructor<?> newJState = jState.getDeclaredConstructor(qStatus, int.class, String.class);
        newJState.setAccessible(true);
        Method jBuild = jMenu.getDeclaredMethod("build", Map.class, qCatalog, jState, qView, jActions);
        jBuild.setAccessible(true);
        Object jNoop = Proxy.newProxyInstance(jMenu.getClassLoader(), new Class<?>[]{jActions}, (p, m, a) -> null);
        Object active = Enum.valueOf((Class) qStatus, "ACTIVE"), done = Enum.valueOf((Class) qStatus, "DONE");
        Object[][] journal = {
                {"journal", newJState.newInstance(active, 0, "crystal")},
                {"journal-complete", newJState.newInstance(active, 0, "cellar")},
                {"journal-done", newJState.newInstance(done, 0, "first")},
        };
        for (Object[] f : journal) {
            CoreMenu m = (CoreMenu) jBuild.invoke(null, glyphs, quests, f[1], progress, jNoop);
            String file = questOut + "-" + f[0] + ".png";
            render(m, hotspots, new File(file));
            System.out.println("wrote " + file + " (" + m.getElements().size() + " elements)");
        }

        Class<?> oMenu = Class.forName("org.crebs.coreui.menu.quest.QuestOfferMenu");
        Class<?> oState = Class.forName("org.crebs.coreui.menu.quest.QuestOfferMenu$State");
        Class<?> oActions = Class.forName("org.crebs.coreui.menu.quest.QuestOfferMenu$Actions");
        Constructor<?> newOState = oState.getDeclaredConstructor(String.class, String.class);
        newOState.setAccessible(true);
        Method oBuild = oMenu.getDeclaredMethod("build", Map.class, qCatalog, oState, qView, oActions);
        oBuild.setAccessible(true);
        Object oNoop = Proxy.newProxyInstance(oMenu.getClassLoader(), new Class<?>[]{oActions}, (p, m, a) -> null);
        Object[][] offers = {
                {"npc-offer", newOState.newInstance("elen", "letter")},
                {"npc-report", newOState.newInstance("bori", "cellar")},
        };
        for (Object[] f : offers) {
            CoreMenu m = (CoreMenu) oBuild.invoke(null, glyphs, quests, f[1], progress, oNoop);
            String file = questOut + "-" + f[0] + ".png";
            render(m, hotspots, new File(file));
            System.out.println("wrote " + file + " (" + m.getElements().size() + " elements)");
        }
        village(glyphs, out.replace("shop-preview", "village-preview"), hotspots);
        colorNick(glyphs, out.replace("shop-preview", "colornick-preview"), hotspots);
        gem(glyphs, out.replace("shop-preview", "gem-preview"), hotspots);
    }

    /** Settings screen with every setting on, then off: settings-preview-on|off.png. */
    static void settings(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> menu = Class.forName("org.crebs.coreui.menu.kokonut.SettingsMenu");
        Class<?> actions = Class.forName("org.crebs.coreui.menu.kokonut.SettingsMenu$Actions");
        Class<?> visual = Class.forName("org.crebs.coreui.menu.kokonut.SettingsMenu$Visual");
        Class<?> entry = Class.forName("org.crebs.coreui.menu.kokonut.VisualEffects$Entry");
        Method build = menu.getDeclaredMethod("build", Map.class, java.util.function.Predicate.class, visual, actions);
        Method buildVisual = menu.getDeclaredMethod("buildVisual", Map.class, visual, int.class, actions);
        build.setAccessible(true);
        buildVisual.setAccessible(true);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        // kokonut_ineteraction 의 항목 이름 (KoreanEntry 기본값과 비슷하게)
        String[][] sample = {{"anvil", "모루"}, {"banner", "현수막"}, {"barrel", "통"}, {"beacon", "신호기"}, {"bee_nest", "벌집"},
                {"beehive", "양봉장"}, {"blast_furnace", "용광로"}, {"brewing_stand", "양조기"}, {"campfire", "모닥불"},
                {"cartography_table", "지도 제작대"}, {"chest", "상자"}, {"conduit", "전달체"}, {"crafter", "제작기"},
                {"crafting_table", "제작대"}, {"dispenser", "발사기"}, {"double_chest", "큰 상자"}, {"dropper", "공급기"},
                {"enchantment_table", "마법 부여대"}, {"ender_chest", "엔더 상자"}, {"furnace", "화로"}, {"grindstone", "숫돌"},
                {"hopper", "깔때기"}, {"item", "떨어진 아이템"}, {"jukebox", "주크박스"}, {"lectern", "독서대"}, {"loom", "베틀"},
                {"shulker_box", "셜커 상자"}, {"smithing_table", "대장장이 작업대"}, {"smoker", "훈연기"},
                {"soul_campfire", "영혼 모닥불"}, {"spawner", "생성기"}, {"stonecutter", "석재 절단기"}, {"villager", "주민"}};
        Constructor<?> newEntry = entry.getDeclaredConstructor(Object.class, String.class, String.class);
        newEntry.setAccessible(true);
        Method icon = Class.forName("org.crebs.coreui.menu.kokonut.VisualEffects").getDeclaredMethod("icon", String.class);
        icon.setAccessible(true);
        List<Object> entries = new ArrayList<>();
        List<Boolean> states = new ArrayList<>();
        for (int i = 0; i < sample.length; i++) {
            entries.add(newEntry.newInstance(sample[i][0], sample[i][1], icon.invoke(null, "interactionvisualizer:" + sample[i][0])));
            states.add(i % 3 != 1);
        }
        Constructor<?> newVisual = visual.getDeclaredConstructor(List.class, List.class, boolean.class);
        newVisual.setAccessible(true);
        Object v = newVisual.newInstance(entries, states, true);
        for (boolean on : new boolean[]{true, false}) {
            java.util.function.Predicate<Object> value = s -> on;
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, value, v, noop);
            String name = out + "-" + (on ? "on" : "off") + ".png";
            render(m, hotspots, new File(name));
            System.out.println("wrote " + name + " (" + m.getElements().size() + " elements)");
        }
        for (int page = 0; page < 3; page++) {
            CoreMenu m = (CoreMenu) buildVisual.invoke(null, glyphs, v, page, noop);
            String name = out + "-visual-" + (page + 1) + ".png";
            render(m, hotspots, new File(name));
            System.out.println("wrote " + name + " (" + m.getElements().size() + " elements)");
        }
    }

    /** Gem cutting (GemMenu) with a fixed roll sequence: gem-preview-{start,cutting,done}.png. */
    /** Rename form (NicknameMenu): empty, a name breaking the rules, checking, free, taken. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void nickname(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> menu = Class.forName("org.crebs.coreui.menu.kokonut.NicknameMenu");
        Class<?> state = Class.forName("org.crebs.coreui.menu.kokonut.NicknameMenu$State");
        Class<?> status = Class.forName("org.crebs.coreui.menu.kokonut.NicknameMenu$Status");
        Class<?> actions = Class.forName("org.crebs.coreui.menu.kokonut.NicknameMenu$Actions");
        Constructor<?> newState = state.getDeclaredConstructor(String.class, String.class, status, String.class);
        newState.setAccessible(true);
        Method build = menu.getDeclaredMethod("build", Map.class, state, actions);
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        Object editing = Enum.valueOf((Class) status, "EDITING"), checking = Enum.valueOf((Class) status, "CHECKING"),
                free = Enum.valueOf((Class) status, "AVAILABLE"), taken = Enum.valueOf((Class) status, "TAKEN");
        Object[][] frames = {
                {"empty", newState.newInstance("핑퐁", "", editing, null)},
                {"bad", newState.newInstance("핑퐁", "코코넛 왕국!", editing, null)},
                {"long", newState.newInstance("핑퐁", "코코넛섬의대장장이님", editing, null)},
                {"checking", newState.newInstance("핑퐁", "코코넛king", checking, null)},
                {"free", newState.newInstance("핑퐁", "코코넛king", free, "사용할 수 있는 이름입니다.")},
                {"taken", newState.newInstance("", "pingpong", taken, "이미 사용 중인 닉네임입니다.")},
        };
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, f[1], noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
    }

    @SuppressWarnings("unchecked")
    /** Server travel with fixed proxy answers: the player's own server, spawn, and a category without servers. */
    /** 감정표현 휠 (기본 칸) 과 슬롯 편집 화면 (전체 첫 쪽, 동작 둘째 쪽). */
    static void emote(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> wheel = Class.forName("org.crebs.coreui.menu.emote.EmoteMenu");
        Class<?> edit = Class.forName("org.crebs.coreui.menu.emote.EmoteEditMenu");
        Class<?> slotsType = Class.forName("org.crebs.coreui.menu.emote.EmoteSlots");
        Class<?> catalog = Class.forName("org.crebs.coreui.menu.emote.EmoteCatalog");
        Class<?> state = Class.forName("org.crebs.coreui.menu.emote.EmoteEditMenu$State");
        Method defaults = slotsType.getDeclaredMethod("defaults");
        defaults.setAccessible(true);
        String[] slots = (String[]) defaults.invoke(null);
        slots[5] = "steve:dab";
        Method buildWheel = wheel.getDeclaredMethod("build", org.crebs.coreui.CoreUi.class, Map.class, String[].class);
        buildWheel.setAccessible(true);
        CoreMenu m = (CoreMenu) buildWheel.invoke(null, null, glyphs, slots);
        render(m, hotspots, new File(out + "-wheel.png"));
        List<?> all = (List<?>) catalog.getMethod("all").invoke(null);
        List<String> categories = (List<String>) catalog.getMethod("categories").invoke(null);
        Method buildEdit = edit.getDeclaredMethod("build", org.crebs.coreui.CoreUi.class, Map.class, String[].class, List.class, int.class, state);
        buildEdit.setAccessible(true);
        Constructor<?> newState = state.getDeclaredConstructor(int.class, int.class, int.class);
        newState.setAccessible(true);
        Object[][] frames = {{"edit-all", -1, 0, 2}, {"edit-steve", 1, 1, 5}};
        for (Object[] f : frames) {
            int category = (int) f[1];
            List<?> list = category < 0 ? all : all.stream().filter(e -> {
                try { return e.getClass().getMethod("category").invoke(e).equals(categories.get(category)); }
                catch (ReflectiveOperationException x) { throw new RuntimeException(x); }
            }).toList();
            int pages = Math.max(1, (list.size() + 19) / 20);
            CoreMenu em = (CoreMenu) buildEdit.invoke(null, null, glyphs, slots, list, pages, newState.newInstance(category, f[2], f[3]));
            render(em, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + em.getElements().size() + " elements)");
        }
    }

    static void travel(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        var menu = org.crebs.coreui.menu.travel.TravelMenu.class;
        var noop = (org.crebs.coreui.menu.travel.TravelMenu.Actions) Proxy.newProxyInstance(menu.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.travel.TravelMenu.Actions.class}, (p, m, a) -> null);
        var network = org.crebs.coreui.menu.travel.TravelCatalog.of(Map.of("spawn", new org.crebs.coreui.menu.travel.TravelCatalog.Live(true, 3, 100), "home1", new org.crebs.coreui.menu.travel.TravelCatalog.Live(true, 7, 100)), true, "home1");
        String[][] frames = {{"current", null, null}, {"spawn", "server", "spawn"}, {"wild", "wild", null}};
        for (String[] f : frames) {
            CoreMenu m = org.crebs.coreui.menu.travel.TravelMenu.build(glyphs, network,
                    new org.crebs.coreui.menu.travel.TravelMenu.State(f[1], f[2], f[1] == null ? -1 : 0), noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** Waystone screen: opened at one (another chosen), the one it was opened at, scrolled down, and only one activated. */
    static void waystone(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        var menu = org.crebs.coreui.menu.waystone.WaystoneMenu.class;
        var noop = (org.crebs.coreui.menu.waystone.WaystoneMenu.Actions) Proxy.newProxyInstance(menu.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.waystone.WaystoneMenu.Actions.class}, (p, m, a) -> null);
        java.util.function.Function<Object[], org.crebs.coreui.menu.waystone.Waystones.Waystone> stone = a ->
                new org.crebs.coreui.menu.waystone.Waystones.Waystone(a[1] + ":" + a[2] + ":" + a[3] + ":" + a[4], (String) a[0],
                        (String) a[1], (int) a[2], (int) a[3], (int) a[4], 0f, null,
                        a.length > 5 ? org.crebs.coreui.menu.waystone.Waystones.Access.valueOf((String) a[5]) : org.crebs.coreui.menu.waystone.Waystones.Access.NORMAL,
                        a.length > 5 && a[5].equals("VILLAGE") ? 7L : 0L,
                        a.length > 5 && a[5].equals("PRIVATE") ? Map.of(java.util.UUID.randomUUID(), "Steve", java.util.UUID.randomUUID(), "Alex") : Map.of());
        List<org.crebs.coreui.menu.waystone.Waystones.Waystone> all = List.of(
                stone.apply(new Object[]{"광산 입구", "world", 412, 58, -903, "PUBLIC"}),
                stone.apply(new Object[]{"낚시터 선착장", "world", -260, 63, 140}),
                stone.apply(new Object[]{"네더 요새 앞", "world_nether", 88, 71, -40}),
                stone.apply(new Object[]{"마을 광장", "world", 12, 70, -8, "VILLAGE"}),
                stone.apply(new Object[]{"벚꽃 언덕 전망대", "world", 1530, 112, 620}),
                stone.apply(new Object[]{"집", "world", -34, 68, 51, "PRIVATE"}));
        var viewer = new org.crebs.coreui.menu.waystone.WaystoneMenu.Viewer("world", 12.5, -6.5);
        String square = all.get(3).key();
        record Frame(String name, List<org.crebs.coreui.menu.waystone.Waystones.Waystone> list,
                     org.crebs.coreui.menu.waystone.WaystoneMenu.State state) {}
        List<Frame> frames = List.of(
                new Frame("list", all, new org.crebs.coreui.menu.waystone.WaystoneMenu.State(square, all.get(1).key(), -1)),
                new Frame("here", all, new org.crebs.coreui.menu.waystone.WaystoneMenu.State(square, square, -1)),
                new Frame("scrolled", all, new org.crebs.coreui.menu.waystone.WaystoneMenu.State(square, all.get(5).key(), 2)),
                new Frame("other-world", all, new org.crebs.coreui.menu.waystone.WaystoneMenu.State(square, all.get(2).key(), -1)),
                new Frame("free", all, new org.crebs.coreui.menu.waystone.WaystoneMenu.State(square, all.get(0).key(), -1)),
                new Frame("public", all, new org.crebs.coreui.menu.waystone.WaystoneMenu.State(square, all.get(0).key(), 0)),
                new Frame("single", List.of(all.get(3)), new org.crebs.coreui.menu.waystone.WaystoneMenu.State(square, null, -1)));
        for (Frame f : frames) {
            var fares = new org.crebs.coreui.menu.waystone.Waystones.Fares(false, List.of("spawn"), 100, 100, 1000);
            CoreMenu m = org.crebs.coreui.menu.waystone.WaystoneMenu.build(glyphs, f.list(), viewer, f.state(), fares, f.name().equals("free"), !f.name().equals("single"), noop);
            render(m, hotspots, new File(out + "-" + f.name() + ".png"));
            System.out.println("wrote " + out + "-" + f.name() + ".png (" + m.getElements().size() + " elements)");
        }
        var sNoop = (org.crebs.coreui.menu.waystone.WaystoneSettingsMenu.Actions) Proxy.newProxyInstance(menu.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.waystone.WaystoneSettingsMenu.Actions.class}, (p, m, a) -> null);
        var back = new org.crebs.coreui.menu.waystone.WaystoneMenu.State(square, null, -1);
        record Settings(String name, org.crebs.coreui.menu.waystone.Waystones.Waystone w, String input, String message, boolean error, boolean op) {}
        // all: 0 광산 입구 (퍼블릭), 1 낚시터, 2 네더, 3 마을 광장 (마을), 4 벚꽃, 5 집 (프라이빗)
        for (Settings f : List.of(
                new Settings("settings", all.get(1), "낚시터 선착장", null, false, false),
                new Settings("settings-village", all.get(3), "마을 광장", "마을 웨이스톤이 되었습니다. 같은 마을 사람은 활성화 없이 무료로 씁니다.", false, false),
                new Settings("settings-private", all.get(5), "집", null, false, false),
                new Settings("settings-op", all.get(0), "광산 입구", "퍼블릭 웨이스톤이 되었습니다. 모두가 활성화 없이 무료로 씁니다.", false, true),
                new Settings("settings-bad", all.get(1), "아주아주아주긴웨이스톤이름입니다요", "이름은 16자까지 쓸 수 있습니다.", true, false))) {
            CoreMenu m = org.crebs.coreui.menu.waystone.WaystoneSettingsMenu.build(glyphs, f.w(),
                    new org.crebs.coreui.menu.waystone.WaystoneSettingsMenu.State(f.w().key(), f.input(), "", f.message(), f.error(), back), f.op(), sNoop);
            render(m, hotspots, new File(out + "-" + f.name() + ".png"));
            System.out.println("wrote " + out + "-" + f.name() + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** Furniture workbench: nothing chosen, a piece the player can pay for, and a scrolled list with too few materials. */
    static void furniture(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        var menu = org.crebs.coreui.menu.furniture.FurnitureMenu.class;
        var noop = (org.crebs.coreui.menu.furniture.FurnitureMenu.Actions) Proxy.newProxyInstance(menu.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.furniture.FurnitureMenu.Actions.class}, (p, m, a) -> null);
        record Frame(String name, org.crebs.coreui.menu.furniture.FurnitureCatalog.Wood wood,
                     org.crebs.coreui.menu.furniture.FurnitureCatalog.Type type, int scroll, Map<String, Integer> items, long kokonut) {}
        var woods = org.crebs.coreui.menu.furniture.FurnitureCatalog.Wood.values();
        var types = org.crebs.coreui.menu.furniture.FurnitureCatalog.Type.values();
        List<Frame> frames = List.of(
                new Frame("start", woods[0], null, 0, Map.of(), 12),
                new Frame("ready", woods[1], types[9], 0, Map.of("spruce_planks", 32, "stick", 16), 12),
                new Frame("short", woods[8], types[20], 3, Map.of("pale_oak_planks", 10, "pale_oak_log", 1), 1));
        for (Frame f : frames) {
            CoreMenu m = org.crebs.coreui.menu.furniture.FurnitureMenu.build(glyphs,
                    new org.crebs.coreui.menu.furniture.FurnitureMenu.State(f.wood(), f.type(), f.scroll()),
                    new org.crebs.coreui.menu.furniture.FurnitureMenu.Stock(f.items(), f.kokonut()), noop);
            render(m, hotspots, new File(out + "-" + f.name() + ".png"));
            System.out.println("wrote " + out + "-" + f.name() + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** Shipping bin with a sample inventory: nothing put in yet, and after putting onions in. */
    static void shipping(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        var noop = (org.crebs.coreui.menu.shipping.ShippingMenu.Actions) Proxy.newProxyInstance(MenuPreview.class.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.shipping.ShippingMenu.Actions.class}, (p, m, a) -> null);
        java.util.function.BiFunction<String, Object[], org.crebs.coreui.menu.shipping.ShippingMenu.Stack> st = (icon, a) ->
                new org.crebs.coreui.menu.shipping.ShippingMenu.Stack(icon, (Integer) a[0], Component.text((String) a[1]), (String) a[2]);
        var inv = new org.crebs.coreui.menu.shipping.ShippingMenu.Stack[36];
        inv[0] = st.apply("item/diamond_pickaxe", new Object[]{1, "다이아몬드 곡괭이", null});
        inv[1] = st.apply("item/iron_sword", new Object[]{1, "철 검", null});
        inv[2] = st.apply("item/bread", new Object[]{12, "빵", null});
        inv[4] = st.apply("nexo/tomato", new Object[]{48, "토마토", "$144"});
        inv[9] = st.apply("item/wheat", new Object[]{64, "밀", "$192"});
        inv[10] = st.apply("item/carrot", new Object[]{40, "당근", "$72"});
        inv[11] = st.apply("nexo/fish_common_01", new Object[]{3, "가문비버들치", "$4.5"});
        inv[12] = st.apply("nexo/fish_common_02", new Object[]{1, "가자미", "$1.5"});
        inv[18] = st.apply("item/oak_log", new Object[]{64, "참나무 원목", null});
        inv[20] = st.apply("item/raw_iron", new Object[]{27, "철 원석", "$54"});
        inv[27] = st.apply("item/cobblestone", new Object[]{64, "조약돌", null});
        var first = inv.clone();
        first[13] = st.apply("nexo/onion", new Object[]{64, "양파", "$192"});
        var frames = new Object[][]{
                {"empty", first, null, 0L, "$0", "$0"},
                {"shipped", inv, st.apply("nexo/onion", new Object[]{64, "양파", "$192"}), 252_000L, "$1,234 · ₩5", "$23,321 · ₩5"}};
        for (Object[] f : frames) {
            CoreMenu m = org.crebs.coreui.menu.shipping.ShippingMenu.build(glyphs, new org.crebs.coreui.menu.shipping.ShippingMenu.View(
                    (org.crebs.coreui.menu.shipping.ShippingMenu.Stack[]) f[1], (org.crebs.coreui.menu.shipping.ShippingMenu.Stack) f[2],
                    (Long) f[3], (String) f[4], (String) f[5], "5분"), noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** Builds blacksmith pages from sample data; also used by SmithyFxPreview, which plays the hammer blow. */
    static final class Blacksmith {
        static final String BASE = "org.crebs.coreui.menu.smithy.SmithyMenu", API = "kr.gomsv.kokonutCore.api.smithy.SmithyService$";
        final Map<String, Glyph> glyphs;
        final Object purse = new org.crebs.coreui.menu.shop.ShopCatalog.Wallet(128_400, 37, 0);
        final Object cores = make(API + "CoreView", List.of(need("아르카늄 조각", "mat_arcanium", 1, 12),
                need("에고스톤", "mat_egostone", 1, 5), need("에테르", "mat_ether", 1, 9)), 5);

        Blacksmith(Map<String, Glyph> glyphs) throws Exception {
            this.glyphs = glyphs;
        }

        static Object make(String type, Object... values) throws Exception {
            Constructor<?> c = Class.forName(type).getDeclaredConstructors()[0];
            c.setAccessible(true);
            return c.newInstance(values);
        }

        static Object need(String name, String icon, int need, int have) throws Exception {
            return make(API + "Need", name, icon, need, have);
        }

        static Object gear(int slot, String icon, String name, int level, String tech, boolean breakable) throws Exception {
            return make(BASE + "$Gear", slot, icon, name, level, tech, breakable);
        }

        /** The player's gear; the pickaxe in slot 0 and the axe in slot 2 can be given another name and level. */
        static List<Object> gear(String pickaxe, int pickaxeLevel, String axe, boolean breakable) throws Exception {
            return new ArrayList<>(List.of(gear(0, "netherite_pickaxe", pickaxe, pickaxeLevel, "오리할콘", false),
                    gear(1, "diamond_sword", "다이아몬드 검", 3, "기본", false), gear(2, "netherite_axe", axe, 5, "기본", breakable),
                    gear(38, "netherite_chestplate", "네더라이트 흉갑", 2, "기본", false),
                    gear(3, "netherite_fishing_rod", "네더라이트 낚싯대", 3, "기본", false), gear(4, "bow", "활", 0, "기본", false),
                    gear(5, "netherite_spear", "네더라이트 창", 2, "기본", false)));
        }

        static Object upgrade(boolean ready, String reason, int level, int cap, String tech, double gauge, int success, int destroy,
                              long silver, int max, int perTier, Object... needs) throws Exception {
            return make(API + "UpgradeView", true, ready, reason, level, cap, tech, gauge, ready ? level + 1 : 0, success, destroy, silver,
                    ready ? 4L : 0L, List.of(needs), max, perTier);
        }

        static Object pickaxe(int level, double gauge, int success, int destroy) throws Exception {
            return upgrade(true, "", level, 10, "오리할콘", gauge, success, destroy, 13_000L, 20, 5,
                    need("오리할콘 주괴", "mat_orichalcum", 8, 21), need("마력 핵", "heart_of_the_sea", 3, 5));
        }

        static Object breakthrough(boolean available, boolean ready, String reason, int level, int cap, String from, String to, long silver,
                                   Object... needs) throws Exception {
            return make(API + "BreakView", available, ready, reason, level, cap, from, to, silver, List.of(needs));
        }

        static Object effect(String kind, String icon, String name) throws Exception {
            return make(BASE + "$Effect", kind, icon, name);
        }

        /** A hammer blow that started at world time {@code start}. */
        static Object strike(String kind, String icon, String name, int tier, long start) throws Exception {
            return make("org.crebs.coreui.menu.smithy.SmithyFx$Strike", kind, effect(kind, icon, name), tier, start);
        }

        /** One page; {@code state} are Session fields by name (mode by its number). */
        CoreMenu page(List<Object> gear, Object upgrade, Object breakthrough, Object wallet, Map<String, ?> state) throws Exception {
            Object session = make(BASE + "$Session");
            for (var field : state.entrySet()) {
                setField(session, field.getKey(), field.getKey().equals("mode")
                        ? Class.forName(BASE + "$Mode").getEnumConstants()[(Integer) field.getValue()] : field.getValue());
            }
            Class<?> actions = Class.forName(BASE + "$Actions"), view = Class.forName(BASE + "$View");
            Object noop = Proxy.newProxyInstance(actions.getClassLoader(), new Class<?>[]{actions}, (px, m, a) -> null);
            Method build = Class.forName(BASE).getDeclaredMethod("build", Map.class, view, actions);
            build.setAccessible(true);
            return (CoreMenu) build.invoke(null, glyphs, make(BASE + "$View", session, gear, upgrade, breakthrough, cores, wallet), noop);
        }
    }

    /** Blacksmith screens with sample gear (smithy-preview-*.png), and after an attempt has died down (-fx-<result>). */
    static void smithy(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Blacksmith b = new Blacksmith(glyphs);
        List<Object> list = Blacksmith.gear("오리할콘 곡괭이", 7, "네더라이트 도끼", true);
        Object upgrade = Blacksmith.pickaxe(7, 37.5, 23, 4);
        Object need128 = Blacksmith.need("황철석", "mat_pyrite", 64, 64);
        Object ready = Blacksmith.breakthrough(true, true, "", 5, 5, "기본", "오리할콘", 50_000L, Blacksmith.need("오리할콘 주괴", "mat_orichalcum", 128, 140), need128);
        Object early = Blacksmith.breakthrough(true, false, "현재 테크의 강화 상한까지 강화해야 돌파할 수 있습니다.", 7, 10, "오리할콘", "미스릴", 200_000L,
                Blacksmith.need("미스릴 주괴", "mat_mythril", 128, 3), need128);
        Object noBreak = Blacksmith.breakthrough(false, false, "돌파할 수 없는 장비입니다.", 3, 0, "기본", null, 0L);
        Object capped = Blacksmith.upgrade(false, "돌파해야 다음 강화를 할 수 있습니다.", 5, 5, "기본", 0.0, 0, 0, 0L, 20, 5);
        Object noCores = Blacksmith.upgrade(true, "", 7, 10, "오리할콘", 37.5, 23, 4, 13_000L, 20, 5,
                Blacksmith.need("오리할콘 주괴", "mat_orichalcum", 8, 21), Blacksmith.need("마력 핵", "heart_of_the_sea", 3, 1));
        Object armour = Blacksmith.upgrade(true, "", 2, 3, "기본", 0.0, 50, 0, 7_000L, 12, 3,
                Blacksmith.need("다이아몬드", "diamond", 12, 40), Blacksmith.need("찬란한 청금석", "mat_radiant_lapis", 4, 6));
        Object bow = Blacksmith.upgrade(true, "", 3, 5, "기본", 100.0, 70, 0, 5_500L, 5, 5, Blacksmith.need("다이아몬드", "diamond", 10, 8));
        Object poor = new org.crebs.coreui.menu.shop.ShopCatalog.Wallet(4_200, 37, 0);
        Object[][] pages = {
                {"upgrade", upgrade, early, b.purse, Map.of("slot", 0)},
                {"break", capped, ready, b.purse, Map.of("mode", 1, "slot", 2, "lit", new boolean[]{true, false, true, false, false})},
                {"core", upgrade, early, b.purse, Map.of("mode", 2, "slot", 0)},
                // Dead ends that lead on: at the cap, below it, cores or silver short, armour, single tier, nothing picked.
                {"capped", capped, ready, b.purse, Map.of("slot", 2)},
                {"break-early", upgrade, early, b.purse, Map.of("mode", 1, "slot", 0)},
                {"no-cores", noCores, early, b.purse, Map.of("slot", 0)},
                {"core-needed", noCores, early, b.purse, Map.of("mode", 2, "slot", 0)},
                {"poor", upgrade, early, poor, Map.of("slot", 0)},
                {"armour", armour, early, b.purse, Map.of("slot", 38)},
                {"single-tier", bow, noBreak, b.purse, Map.of("slot", 3)},
                {"bow", bow, noBreak, b.purse, Map.of("slot", 4)},
                {"none", null, null, b.purse, Map.of("slot", -1)}};
        for (Object[] f : pages) {
            @SuppressWarnings("unchecked") CoreMenu m = b.page(list, f[1], f[2], f[3], (Map<String, ?>) f[4]);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
        for (String kind : List.of("success", "failure", "destroyed", "break", "core")) {
            CoreMenu m = blow(b, kind, 0, true, false);
            render(m, hotspots, new File(out + "-fx-" + kind + ".png"));
            System.out.println("wrote " + out + "-fx-" + kind + ".png");
        }
    }

    /**
     * The page of one attempt that began at world time {@code start}: before ({@code landed} false) or after its result is
     * known, with the hammer blow still {@code playing} or over. The numbers follow Enchants' real tables.
     */
    static CoreMenu blow(Blacksmith b, String kind, long start, boolean landed, boolean playing) throws Exception {
        int mode = kind.equals("break") ? 1 : kind.equals("core") ? 2 : 0;
        String icon = mode == 0 ? "netherite_pickaxe" : mode == 1 ? "netherite_axe" : "heart_of_the_sea";
        String name = mode == 0 ? "오리할콘 곡괭이" : mode == 1 ? "네더라이트 도끼" : "마력 핵 ×5";
        Map<String, Object> state = new HashMap<>(Map.of("mode", mode, "slot", mode == 1 ? 2 : 0, "busy", !landed, "gaugeBefore", 37.5));
        Object pyrite = Blacksmith.need("황철석", "mat_pyrite", 64, 64);
        Object before = Blacksmith.pickaxe(7, 37.5, 23, 4), upgrade = before;
        Object breakthrough = Blacksmith.breakthrough(true, true, "", 5, 5, "기본", "오리할콘", 50_000L, Blacksmith.need("오리할콘 주괴", "mat_orichalcum", 128, 140), pyrite);
        List<Object> gear = Blacksmith.gear("오리할콘 곡괭이", 7, name.endsWith("도끼") ? name : "네더라이트 도끼", true);
        if (mode == 1) state.put("lit", landed ? new boolean[5] : new boolean[]{true, true, true, true, true});
        if (playing) state.put("strike", Blacksmith.strike(kind, icon, name, 1, start));
        if (landed) {
            state.put("effect", Blacksmith.effect(kind, icon, kind.equals("break") ? "오리할콘 도끼" : name));
            Object[] line = switch (kind) {
                case "success" -> new Object[]{"강화 성공", "GOLD"};
                case "failure" -> new Object[]{"강화 실패 · 장인의 기운 49%", "DIM"};
                case "destroyed" -> new Object[]{"장비가 파괴됐습니다 · 장인의 기운 39.5%", "RED"};
                case "break" -> new Object[]{"이제 +10까지 강화할 수 있습니다", "BLUE"};
                default -> new Object[]{"마력 핵 5개를 만들었습니다", "VIOLET"};
            };
            state.put("message", line[0]);
            Field color = Class.forName("org.crebs.coreui.menu.smithy.SmithyCanvas").getDeclaredField((String) line[1]);
            color.setAccessible(true);
            state.put("messageColor", color.get(null));
            switch (kind) {
                case "success" -> {
                    upgrade = Blacksmith.pickaxe(8, 0.0, 22, 5);
                    gear = Blacksmith.gear("오리할콘 곡괭이", 8, "네더라이트 도끼", true);
                }
                case "failure" -> upgrade = Blacksmith.pickaxe(7, 49.0, 23, 4);
                case "destroyed" -> {
                    state.put("broken", before);
                    state.put("slot", -1);  // nothing is picked for the player after a destruction
                    gear.removeFirst();
                    upgrade = breakthrough = null;
                }
                case "break" -> {
                    upgrade = Blacksmith.pickaxe(5, 0.0, 26, 2);
                    breakthrough = Blacksmith.breakthrough(true, false, "현재 테크의 강화 상한까지 강화해야 돌파할 수 있습니다.", 5, 10, "오리할콘", "미스릴", 200_000L,
                            Blacksmith.need("미스릴 주괴", "mat_mythril", 128, 3), pyrite);
                    gear = Blacksmith.gear("오리할콘 곡괭이", 7, "오리할콘 도끼", false);
                }
                default -> { }
            }
        }
        return b.page(gear, upgrade, breakthrough, b.purse, state);
    }

    static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    static void gem(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> menu = Class.forName("org.crebs.coreui.menu.gem.GemMenu");
        Class<?> cutting = Class.forName("org.crebs.coreui.menu.gem.GemCutting");
        Class<?> line = Class.forName("org.crebs.coreui.menu.gem.GemCutting$Line");
        Class<?> actions = Class.forName("org.crebs.coreui.menu.gem.GemMenu$Actions");
        Method build = menu.getDeclaredMethod("build", Map.class, cutting, actions);
        build.setAccessible(true);
        Method cut = cutting.getMethod("cut", line, java.util.random.RandomGenerator.class);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        Object[] lines = line.getEnumConstants();
        java.util.random.RandomGenerator dice = new java.util.Random(7);
        Object start = cutting.getConstructor().newInstance();
        Object mid = cutting.getConstructor().newInstance();
        int[] order = {0, 0, 1, 2, 1, 0, 2, 1, 1, 0, 2, 2, 0, 1};
        for (int i : order) cut.invoke(mid, lines[i], dice);
        Object done = cutting.getConstructor().newInstance();
        for (int round = 0; round < 10; round++) for (Object l : lines) cut.invoke(done, l, dice);
        Object[][] frames = {{"start", start}, {"cutting", mid}, {"done", done}};
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, f[1], noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** Title screen with its 색 닉네임 tab and the tab's own screen: colornick-preview-*.png (needs the Kokonut-Core jar). */
    static void colorNick(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> nick = Class.forName("kr.gomsv.kokonutCore.api.nickname.NickColor");
        Method byId = nick.getMethod("byId", String.class);
        Class<?> menu = Class.forName("org.crebs.coreui.menu.kokonut.ColorNickMenu");
        Class<?> view = Class.forName("org.crebs.coreui.menu.kokonut.ColorNickMenu$View");
        Class<?> actions = Class.forName("org.crebs.coreui.menu.kokonut.ColorNickMenu$Actions");
        Constructor<?> newView = view.getDeclaredConstructors()[0];
        newView.setAccessible(true);
        Method build = menu.getDeclaredMethod("build", Map.class, view, actions);
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        List<?> all = (List<?>) nick.getField("ALL").get(null);
        Object aqua = byId.invoke(null, "aqua"), gold = byId.invoke(null, "gold"), yellow = byId.invoke(null, "yellow"),
                hex = byId.invoke(null, "ff7200"), grad = byId.invoke(null, "gradient5");
        Object[][] frames = {
                {"list", newView.newInstance("핑퐁", null, null, true, false, all, gold, gold, 0)},
                {"page2", newView.newInstance("핑퐁", null, null, true, false, all, gold, aqua, 1)},
                {"hex", newView.newInstance("핑퐁", null, null, true, false, all, hex, hex, 2)},
                {"gradient", newView.newInstance("핑퐁", null, null, true, false, all, grad, grad, 4)},
                {"few", newView.newInstance("핑퐁", null, null, true, false, List.of(gold, aqua, yellow), null, yellow, 0)},
                {"empty", newView.newInstance("핑퐁", null, null, true, false, List.of(), null, null, 0)},
        };
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, f[1], noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }

        Class<?> tMenu = Class.forName("org.crebs.coreui.menu.kokonut.TitleMenu");
        Class<?> tView = Class.forName("org.crebs.coreui.menu.kokonut.TitleMenu$View");
        Class<?> tActions = Class.forName("org.crebs.coreui.menu.kokonut.TitleMenu$Actions");
        Method titleOf = Class.forName("org.crebs.coreui.menu.kokonut.TitleMenu$Title").getDeclaredMethod("of", long.class, String.class, String.class);
        titleOf.setAccessible(true);
        Object first = titleOf.invoke(null, 1L, "<gold>코코넛 수집가", "코코넛을 100개 모았습니다.");
        List<Object> titles = List.of(first, titleOf.invoke(null, 2L, "<aqua>첫 발걸음", "서버에 처음 접속했습니다."));
        Constructor<?> newTView = tView.getDeclaredConstructors()[0];
        newTView.setAccessible(true);
        Method tBuild = tMenu.getDeclaredMethod("build", Map.class, tView, tActions);
        tBuild.setAccessible(true);
        Object tNoop = Proxy.newProxyInstance(tMenu.getClassLoader(), new Class<?>[]{tActions}, (p, m, a) -> null);
        CoreMenu t = (CoreMenu) tBuild.invoke(null, glyphs, newTView.newInstance("핑퐁", null, null, true, false, titles, titles, 1L, first, 0, "", true), tNoop);
        render(t, hotspots, new File(out + "-titles.png"));
        System.out.println("wrote " + out + "-titles.png (" + t.getElements().size() + " elements)");
    }


    /** Village screen (sample village) and the main menu with its 마을 tab: village-preview-*.png. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void village(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> vMenu = Class.forName("org.crebs.coreui.menu.village.VillageMenu");
        Class<?> vStore = Class.forName("org.crebs.coreui.menu.village.VillageStore");
        Class<?> vOverview = Class.forName("org.crebs.coreui.menu.village.VillageStore$Overview");
        Class<?> vState = Class.forName("org.crebs.coreui.menu.village.VillageMenu$State");
        Class<?> vView = Class.forName("org.crebs.coreui.menu.village.VillageMenu$View");
        Class<?> vActions = Class.forName("org.crebs.coreui.menu.village.VillageMenu$Actions");
        Method sample = vStore.getDeclaredMethod("sample", boolean.class);
        sample.setAccessible(true);
        java.lang.reflect.Field ownerField = vStore.getDeclaredField("SAMPLE_OWNER");
        ownerField.setAccessible(true);
        java.util.UUID owner = (java.util.UUID) ownerField.get(null);
        Constructor<?> newState = vState.getDeclaredConstructor(vView, String.class, String.class, String.class, int.class);
        newState.setAccessible(true);
        Method build = vMenu.getDeclaredMethod("build", Map.class, vOverview, java.util.UUID.class, vState, vActions);
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(vMenu.getClassLoader(), new Class<?>[]{vActions}, (p, m, a) -> null);
        Object[][] frames = {
                {"village", true, newState.newInstance(Enum.valueOf((Class) vView, "MAIN"), null, null, null, 0)},
                {"village-members", true, newState.newInstance(Enum.valueOf((Class) vView, "MEMBERS"), new java.util.UUID(0, 3).toString(), "kick", null, 0)},
                {"village-icon", true, newState.newInstance(Enum.valueOf((Class) vView, "ICON"), null, null, "cherry_sapling", 0)},
                {"village-none", false, newState.newInstance(Enum.valueOf((Class) vView, "NONE"), null, null, null, 0)},
                {"village-settings", true, newState.newInstance(Enum.valueOf((Class) vView, "SETTINGS"), null, null, null, 0)},
        };
        for (Object[] f : frames) {
            CoreMenu vm = (CoreMenu) build.invoke(null, glyphs, sample.invoke(null, f[1]), owner, f[2], noop);
            render(vm, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + vm.getElements().size() + " elements)");
        }

        Class<?> main = Class.forName("org.crebs.coreui.menu.kokonut.MainMenu");
        Class<?> info = Class.forName("org.crebs.coreui.menu.kokonut.MainMenu$Info");
        Class<?> link = Class.forName("org.crebs.coreui.menu.kokonut.MainMenu$Link");
        Constructor<?> newLink = link.getDeclaredConstructor(String.class, String.class, String.class, String.class);
        newLink.setAccessible(true);
        List<Object> links = List.of(newLink.newInstance("wiki", "위키", "menu/icon/wiki", null),
                newLink.newInstance("minelist", "마인리스트", "menu/icon/minelist", null),
                newLink.newInstance("discord", "디스코드", "menu/icon/discord", null));
        Constructor<?> newInfo = info.getDeclaredConstructors()[0];
        newInfo.setAccessible(true);
        Object sampleInfo = newInfo.newInstance("핑퐁", net.kyori.adventure.text.Component.text("코코넛 수집가", net.kyori.adventure.text.format.TextColor.color(0xFFD86A)), "world", 3L, 0, 0, 0, null, null, links);
        Method mainBuild = main.getDeclaredMethod("build", Class.forName("org.crebs.coreui.CoreUi"), Map.class, info);
        mainBuild.setAccessible(true);
        CoreMenu m = (CoreMenu) mainBuild.invoke(null, null, glyphs, sampleInfo);
        String file = out + "-main-menu.png";
        render(m, hotspots, new File(file));
        System.out.println("wrote " + file + " (" + m.getElements().size() + " elements)");
    }

    /**
     * Skill screen: the 채광 sample in every state, then each other skill's tree: skill-preview-*.png. Run with a
     * trailing "skill" argument.
     */
    static void skill(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> sMenu = Class.forName("org.crebs.coreui.menu.skill.SkillMenu");
        Class<?> sCatalog = Class.forName("org.crebs.coreui.menu.skill.SkillCatalog");
        Class<?> sSkill = Class.forName("org.crebs.coreui.menu.skill.SkillCatalog$Skill");
        Class<?> sStore = Class.forName("org.crebs.coreui.menu.skill.SkillStore");
        Class<?> sProgress = Class.forName("org.crebs.coreui.menu.skill.SkillStore$Progress");
        Class<?> sState = Class.forName("org.crebs.coreui.menu.skill.SkillMenu$State");
        Class<?> sActions = Class.forName("org.crebs.coreui.menu.skill.SkillMenu$Actions");
        java.util.function.Function<String, Object> skillOf = name -> {
            try {
                var field = sCatalog.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        };
        Object skill = skillOf.apply("MINING");
        Constructor<?> newProgress = sProgress.getDeclaredConstructor(int.class, long.class, long.class, java.util.Set.class, java.util.Set.class);
        newProgress.setAccessible(true);
        Constructor<?> newState = sState.getDeclaredConstructor(String.class, String.class, boolean.class);
        newState.setAccessible(true);
        Method build = sMenu.getDeclaredMethod("build", Map.class, sSkill, sProgress, Map.class, sState, sActions);
        build.setAccessible(true);
        Method sampleOf = sStore.getDeclaredMethod("sample", sSkill);
        sampleOf.setAccessible(true);
        Map<String, Integer> levels = Map.of("mining", 46, "adventure", 23, "fishing", 61, "farming", 12, "cooking", 10);
        Object noop = Proxy.newProxyInstance(sMenu.getClassLoader(), new Class<?>[]{sActions}, (p, m, a) -> null);
        Object sample = newProgress.newInstance(46, 21_540L, 37_188L,
                java.util.Set.of("gemsense", "steady", "thrift", "arm", "focus", "survey"), java.util.Set.of(10));
        Object grown = newProgress.newInstance(100, 0L, 0L, java.util.Set.of("gemsense", "steady", "grain", "master", "thrift",
                "arm", "focus", "deepbreath", "delver", "survey", "hawkeye"), java.util.Set.of(10, 20, 40));
        Constructor<?> pendingProgress = sProgress.getDeclaredConstructor(int.class, long.class, long.class, java.util.Set.class,
                java.util.Set.class, boolean.class);
        pendingProgress.setAccessible(true);
        Object promotion = pendingProgress.newInstance(50, 0L, 42_251L, java.util.Set.of("gemsense", "steady", "grain",
                "thrift", "arm", "focus", "deepbreath", "survey", "hawkeye"), java.util.Set.of(10, 20, 40), true);
        Object[][] frames = {
                {"tree", sample, newState.newInstance("mining", "deepbreath", false)},
                {"tree-learned", sample, newState.newInstance("mining", "gemsense", false)},
                {"tree-locked", sample, newState.newInstance("mining", "delver", false)},
                {"tree-reset", grown, newState.newInstance("mining", "master", true)},
                {"promotion", promotion, newState.newInstance("mining", "survey", false)},
        };
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, skill, f[1], levels, f[2], noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
        // The other skills from their samples, the tree opening on the first node that can be learned.
        Method idOf = sSkill.getDeclaredMethod("id");
        idOf.setAccessible(true);
        for (String name : new String[]{"ADVENTURE", "FISHING", "FARMING", "COOKING"}) {
            Object other = skillOf.apply(name);
            String id = (String) idOf.invoke(other);
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, other, sampleOf.invoke(null, other), levels, newState.newInstance(id, null, false), noop);
            render(m, hotspots, new File(out + "-" + id + ".png"));
            System.out.println("wrote " + out + "-" + id + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** Pet screens (PetMenu) with sample pets: summoned living pet, waiting pet, recovering pet, max tier, empty. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void pet(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> menu = Class.forName("org.crebs.coreui.menu.kokonut.PetMenu");
        Class<?> pet = Class.forName("org.crebs.coreui.menu.kokonut.PetMenu$Pet");
        Class<?> stats = Class.forName("org.crebs.coreui.menu.kokonut.PetMenu$Stats");
        Class<?> view = Class.forName("org.crebs.coreui.menu.kokonut.PetMenu$View");
        Class<?> status = Class.forName("org.crebs.coreui.menu.kokonut.PetMenu$Status");
        Class<?> actions = Class.forName("org.crebs.coreui.menu.kokonut.PetMenu$Actions");
        Constructor<?> newPet = pet.getDeclaredConstructors()[0], newStats = stats.getDeclaredConstructors()[0],
                newView = view.getDeclaredConstructors()[0];
        newPet.setAccessible(true); newStats.setAccessible(true); newView.setAccessible(true);
        Method build = menu.getDeclaredMethod("build", Map.class, view, actions);
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        var legacy = net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection();
        java.util.function.Function<String, Component> tx = legacy::deserialize;
        Object ready = Enum.valueOf((Class) status, "READY"), dead = Enum.valueOf((Class) status, "DEAD");
        List<Component> desc = List.of(tx.apply("§7붓을 휘둘러 멀리 있는 적을"), tx.apply("§7물감으로 공격하는 장난꾸러기 고양이."),
                tx.apply("§7"), tx.apply("§f등급이 오르면 §b공격력 증가"));
        Object rare = newStats.newInstance(tx.apply("Lv.3"), tx.apply("Lv.4"), 72.0, 100.0, 0.12, 200, 0, 100, 820.0, 500.0, 1500.0);
        Object common = newStats.newInstance(tx.apply("Lv.1"), tx.apply("Lv.2"), 80.0, 80.0, 0.1, 0, 0, 0, 120.0, 0.0, 500.0);
        Object mythic = newStats.newInstance(tx.apply("Lv.6"), null, 160.0, 160.0, 0.2, 800, 0, 400, 6200.0, 5000.0, 5000.0);
        Object artist = newPet.newInstance("am_pet_palcat_artist", "wolf_spawn_egg", Component.text("언커먼", net.kyori.adventure.text.format.TextColor.color(0x55FF55)), tx.apply("§b팔캣 화가"), tx.apply("코코"), desc, true, ready, 0, rare, 0,
                true, true, true, false, false);
        Object musician = newPet.newInstance("am_pet_palcat_musician", "wolf_spawn_egg", Component.text("레어", net.kyori.adventure.text.format.TextColor.color(0x5599FF)), tx.apply("§b팔캣 음악가"), null,
                List.of(tx.apply("§7주변 플레이어에게 힘과 성급함을 주는 고양이.")), false, ready, 0, common, 3, true, false, false, false, false);
        Object shoveler = newPet.newInstance("am_pet_palcat_shoveler", "wolf_spawn_egg", Component.text("미스틱", net.kyori.adventure.text.format.TextColor.color(0xFF55AA)), tx.apply("§b팔캣 광부"), null,
                List.of(tx.apply("§7땅을 파서 광물을 찾아 주는 고양이.")), false, dead, 12, mythic, 6, true, false, true, true, true);
        List<Object> all = List.of(artist, musician, shoveler);
        Object[][] frames = {
                {"summoned", all, artist}, {"waiting", all, musician}, {"recovering", all, shoveler},
                {"empty", List.of(), null},
        };
        // Pickup settings screen.
        Class<?> pm = Class.forName("org.crebs.coreui.menu.kokonut.PetPickupMenu");
        Class<?> pEntry = Class.forName("org.crebs.coreui.menu.kokonut.PetPickupMenu$Entry");
        Class<?> pView = Class.forName("org.crebs.coreui.menu.kokonut.PetPickupMenu$View");
        Class<?> pMode = Class.forName("org.crebs.coreui.menu.kokonut.PetPickupMenu$Mode");
        Class<?> pActions = Class.forName("org.crebs.coreui.menu.kokonut.PetPickupMenu$Actions");
        Constructor<?> newEntry = pEntry.getDeclaredConstructors()[0], newPView = pView.getDeclaredConstructors()[0];
        newEntry.setAccessible(true); newPView.setAccessible(true);
        Method pBuild = pm.getDeclaredMethod("build", Map.class, pView, boolean.class, List.class, pActions);
        pBuild.setAccessible(true);
        List<Object> entries = new ArrayList<>();
        for (String id : List.of("cobblestone", "dirt", "rotten_flesh", "bone", "string", "diamond", "iron_ingot", "gold_ingot", "coal"))
            entries.add(newEntry.newInstance("minecraft:" + id, id, Component.text(id)));
        Object pv = newPView.newInstance("am_pet_palcat_shoveler", "팔캣 광부", 6, Enum.valueOf((Class) pMode, "WHITELIST"), entries, 42);
        Object pNoop = Proxy.newProxyInstance(pm.getClassLoader(), new Class<?>[]{pActions}, (p, m, a) -> null);
        render((CoreMenu) pBuild.invoke(null, glyphs, pv, false, List.of(), pNoop), hotspots, new File(out + "-pickup.png"));
        Class<?> pCand = Class.forName("org.crebs.coreui.menu.kokonut.PetPickupMenu$Candidate");
        Constructor<?> newCand = pCand.getDeclaredConstructors()[0];
        newCand.setAccessible(true);
        List<Object> cands = new ArrayList<>();
        for (int k = 0; k < entries.size(); k++) cands.add(newCand.newInstance(entries.get(k), k % 3 == 0));
        render((CoreMenu) pBuild.invoke(null, glyphs, pv, true, cands, pNoop), hotspots, new File(out + "-picker.png"));
        System.out.println("wrote " + out + "-pickup.png");
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, newView.newInstance(f[1], f[2], 0), noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** {@code image} with every pixel's colour multiplied by {@code rgb}, as the client tints a glyph. */
    static BufferedImage tinted(BufferedImage image, int rgb) {
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int p = image.getRGB(x, y);
                int r = (p >> 16 & 255) * (rgb >> 16 & 255) / 255, gr = (p >> 8 & 255) * (rgb >> 8 & 255) / 255, b = (p & 255) * (rgb & 255) / 255;
                out.setRGB(x, y, p & 0xFF000000 | r << 16 | gr << 8 | b);
            }
        }
        return out;
    }

    static void readYaml() throws Exception {
        String key = null;
        for (String table : List.of("bundled-vanilla-items.yml", "bundled-vanilla-glyphs.yml", "bundled-smithy-glyphs.yml", "bundled-nexo-items.yml")) {
            for (String line : Files.readAllLines(RES.resolve(table))) {
                if (line.startsWith("  ") && !line.startsWith("    ") && line.trim().endsWith(":")) key = line.trim().replace(":", "");
                else if (key != null && line.trim().startsWith("texture: ")) VANILLA.put(key, line.trim().substring(9));
                else if (key != null && line.trim().startsWith("height: ")) VANILLA_HEIGHT.put(key, Integer.parseInt(line.trim().substring(8)));
            }
        }
        key = null;
        for (String line : Files.readAllLines(RES.resolve("bundled-glyphs.yml"))) {
            if (line.startsWith("  ") && !line.startsWith("    ")) key = line.trim().replace(":", "");
            else if (key != null && line.trim().startsWith("height: ")) HEIGHTS.put(key, Integer.parseInt(line.trim().substring(8)));
            else if (key != null && line.trim().startsWith("ascent: ")) ASCENTS.put(key, Integer.parseInt(line.trim().substring(8)));
        }
    }

    /** bundled-glyphs.yml ascents (only placement of label art in NativeControls buttons depends on them). */
    static final Map<String, Integer> ASCENTS = new HashMap<>();

    static Glyph glyph(String id) {
        if (id.startsWith("item/")) {  // a bundled PNG (Nexo material icons, rendered 3D gear) wins over the vanilla icon
            if (Files.exists(RES.resolve("bundled-glyphs/" + id + ".png")) || VANILLA.containsKey(id)) return new Glyph(id, 16, 16, 8, 17, 1 << 2);
            return null;
        }
        if (VANILLA.containsKey(id)) {
            int h = VANILLA_HEIGHT.getOrDefault(id, 16);
            return new Glyph(id, h, h, 8, h + 1);
        }
        Path png = RES.resolve("bundled-glyphs/" + id + ".png");
        if (!Files.exists(png)) return null;
        try {
            BufferedImage img = ImageIO.read(png.toFile());
            int h = HEIGHTS.getOrDefault(id, img.getHeight()), w = img.getWidth() * h / img.getHeight();
            return new Glyph(id, w, h, ASCENTS.getOrDefault(id, Math.min(8, h)), w + 1);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static BufferedImage texture(String id) throws Exception {
        Path bundled = RES.resolve("bundled-glyphs/" + id + ".png");
        if (VANILLA.containsKey(id) && !(id.startsWith("item/") && Files.exists(bundled))) {
            String[] t = VANILLA.get(id).split(":", 2);
            var entry = client.getEntry("assets/" + t[0] + "/textures/" + t[1]);
            if (entry == null) {  // Nexo item icons (bundled-nexo-items.yml) point at the Nexo pack, not the client
                Path nexo = Path.of(System.getProperty("nexoPack", "D:/egoverse/home1/plugins/Nexo/pack"), "assets", t[0], "textures", t[1]);
                if (Files.exists(nexo)) {
                    BufferedImage img = ImageIO.read(nexo.toFile());
                    return img.getSubimage(0, 0, img.getWidth(), img.getWidth());
                }
            }
            try (InputStream in = client.getInputStream(entry)) {
                BufferedImage img = ImageIO.read(in);
                return img.getSubimage(0, 0, img.getWidth(), img.getWidth()); // first frame of animated strips
            }
        }
        return ImageIO.read(RES.resolve("bundled-glyphs/" + id + ".png").toFile());
    }

    /** "$" and "₩" are silver and gold coins (8 px, 9 px advance) like in the game's fonts; the rest is Galmuri. */
    static void drawText(Graphics2D g, String text, int x, int top) throws Exception {
        StringBuilder run = new StringBuilder();
        for (int cp : text.codePoints().toArray()) {
            String coin = cp == '$' ? "silver" : cp == 0x20A9 ? "gold" : null;
            if (coin == null) { run.appendCodePoint(cp); continue; }
            g.drawString(run.toString(), x, top + 7 * SCALE);
            x += g.getFontMetrics().stringWidth(run.toString());
            run.setLength(0);
            Path png = Path.of(System.getProperty("nexoPack", "D:/egoverse/home1/plugins/Nexo/pack"), "assets/kokonut/textures/font/" + coin + ".png");
            if (Files.exists(png)) g.drawImage(ImageIO.read(png.toFile()), x, top, 8 * SCALE, 8 * SCALE, null);
            x += 9 * SCALE;
        }
        g.drawString(run.toString(), x, top + 7 * SCALE);
    }

    /** Vanilla text fields (black, grey rim, the initial text) and buttons (their art and centred text) where the client puts them. */
    static void nativeControls(Graphics2D g, CoreMenu m, org.crebs.coreui.menu.NativeControls nc) throws Exception {
        for (int i = 0; i < nc.fields().size(); i++) {
            var f = nc.fields().get(i);
            int x = org.crebs.coreui.menu.NativeControls.menuX(m.getWidth(), f.width()), y = nc.fieldTop(m.getHeight(), i);
            g.setColor(new Color(0xA0A0A0));
            g.fillRect(x * SCALE, y * SCALE, f.width() * SCALE, 20 * SCALE);
            g.setColor(Color.BLACK);
            g.fillRect((x + 1) * SCALE, (y + 1) * SCALE, (f.width() - 2) * SCALE, 18 * SCALE);
            g.setColor(new Color(0xE0E0E0));
            drawText(g, f.initial(), (x + 4) * SCALE, (y + 6) * SCALE);
        }
        int x = org.crebs.coreui.menu.NativeControls.menuX(m.getWidth(), nc.rowWidth()), y = nc.buttonsTop(m.getHeight());
        for (int i = 0; i < nc.buttons().size(); i++) {
            var b = nc.buttons().get(i);
            if (i > 0 && i % nc.columns() == 0) {
                x = org.crebs.coreui.menu.NativeControls.menuX(m.getWidth(), nc.rowWidth());
                y += 20 + org.crebs.coreui.menu.NativeControls.BUTTON_GAP;
            }
            int ax = x + b.artX();
            for (Glyph art : b.art()) {  // ascent 14 = the button's top (see NativeControls.Button)
                g.drawImage(texture(art.id()), ax * SCALE, (y + 14 - art.ascent()) * SCALE, art.width() * SCALE, art.height() * SCALE, null);
                ax += art.width();
            }
            g.setColor(new Color(b.color().value()));
            int w = org.crebs.coreui.menu.render.TextWidths.width(Component.text(b.text()));
            drawText(g, b.text(), (x + b.width() / 2 - w / 2) * SCALE, (y + 6) * SCALE);
            x += b.width() + org.crebs.coreui.menu.NativeControls.BUTTON_GAP;
        }
    }

    static void render(CoreMenu m, boolean hotspots, File file) throws Exception {
        // Menus with vanilla widgets (NativeControls) draw their panel below the canvas, down to the last widget.
        var nc = m.getNativeControls();
        int height = m.getHeight();
        if (nc != null) {
            height = Math.max(height, nc.bottom(m.getHeight()));  // the client clips below the last widget
        }
        BufferedImage img = new BufferedImage(m.getWidth() * SCALE, height * SCALE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0x2B2B2B));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setFont(font);
        List<HotspotElement> spots = new ArrayList<>();
        for (var e : m.getElements()) {
            var b = e.bounds();
            if (e instanceof GlyphElement ge) {
                Glyph gl = ge.glyph();
                if (ge.effect() != null) continue;  // drawn by the text shader: see SmithyFxPreview
                BufferedImage texture = ge.tint() == null ? texture(gl.id()) : tinted(texture(gl.id()), ge.tint().value());
                g.drawImage(texture, b.x() * SCALE, b.y() * SCALE, gl.width() * SCALE, gl.height() * SCALE, null);
            } else if (e instanceof LabelElement le) {
                Component c = le.properties().label();
                String text = PlainTextComponentSerializer.plainText().serialize(c);
                var colour = c.color() == null ? 0x3B2A1A : c.color().value();
                g.setColor(new Color(colour));
                drawText(g, text, b.x() * SCALE, b.y() * SCALE);
            } else if (e instanceof org.crebs.coreui.menu.element.PlayerHeadElement) {
                // The client draws the skin face; the preview shows a stand-in 8x8 square.
                g.setColor(new Color(0x8C6A4A));
                g.fillRect(b.x() * SCALE, b.y() * SCALE, 8 * SCALE, 8 * SCALE);
                g.setColor(new Color(0x3B2A1A));
                g.drawRect(b.x() * SCALE, b.y() * SCALE, 8 * SCALE - 1, 8 * SCALE - 1);
            } else if (e instanceof HotspotElement h) {
                spots.add(h);
            }
        }
        if (nc != null) nativeControls(g, m, nc);
        if (hotspots) {
            g.setColor(new Color(255, 0, 0, 110));
            for (var h : spots) {
                var b = h.bounds();
                g.drawRect(b.x() * SCALE, b.y() * SCALE, b.width() * SCALE - 1, b.height() * SCALE - 1);
            }
        }
        g.dispose();
        file.getParentFile().mkdirs();
        ImageIO.write(img, "png", file);
    }

}
