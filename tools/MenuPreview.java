import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.HotspotElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.crebs.coreui.menu.element.MenuElement;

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
    static Font font, boldFont;

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) throws Exception {
        client = new ZipFile(args[0]);
        String out = args[1];
        boolean hotspots = args.length > 2 && args[2].equals("hotspots");
        readYaml();
        try (InputStream in = Files.newInputStream(RES.resolve("resource-pack/assets/coreui/font/galmuri11.ttf"))) {
            font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(7.5f * SCALE);
        }
        try (InputStream in = Files.newInputStream(RES.resolve("resource-pack/assets/coreui/font/galmuri11_bold.ttf"))) {
            boldFont = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(7.5f * SCALE);
        }
        Map<String, Glyph> glyphs = new HashMap<>() {
            @Override public Glyph get(Object key) { return glyph((String) key); }
            @Override public boolean containsKey(Object key) { return glyph((String) key) != null; }
        };
        if (List.of(args).contains("smithy")) {  // only the blacksmith: smithy-preview-*.png (needs the Kokonut-Core jar)
            smithy(glyphs, out.replace("shop-preview", "smithy-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("village")) {  // only the village: village-preview-*.png
            village(glyphs, out.replace("shop-preview", "village-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("party")) {  // only the party screen: party-preview-*.png (needs the Kokonut-Core jar)
            party(glyphs, out.replace("shop-preview", "party-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("main")) {  // only the main menu: main-preview-*.png
            mainMenu(glyphs, out.replace("shop-preview", "main-preview"), hotspots);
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
        if (List.of(args).contains("livestock")) {  // only the animal and collector screens: livestock-preview-*.png (needs the Kokonut-Core jar)
            livestock(glyphs, out.replace("shop-preview", "livestock-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("equipment")) {  // only the equipment screen: equipment-preview-*.png
            equipment(glyphs, out.replace("shop-preview", "equipment-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("dex")) {  // only the item dex: dex-preview-*.png
            dex(glyphs, out.replace("shop-preview", "dex-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("trade")) {  // only the trade screens: trade-preview-*.png
            trade(glyphs, out.replace("shop-preview", "trade-preview"), hotspots);
            return;
        }
        if (List.of(args).contains("casino")) {  // only the casino tables and chip counter: casino-preview-*.png
            for (var e : CasinoSamples.all().entrySet()) render(org.crebs.coreui.menu.casino.CasinoMenu.build(glyphs, e.getValue(), p -> { }), hotspots,
                    new File(out.replace("shop-preview", "casino-preview") + "-" + e.getKey() + ".png"));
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
        if (List.of(args).contains("mail")) {  // only the mailbox: mail-preview.png
            mail(glyphs, out, hotspots);
            return;
        }
        if (List.of(args).contains("wear")) {  // only the four 꾸미기 screens, without the moving character: wear-preview-*.png
            for (var e : wear(glyphs).entrySet()) render(e.getValue(), hotspots, new File(out.replace("shop-preview", "wear-preview") + "-" + e.getKey() + ".png"));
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
        onSale = true;
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, f[1], f[2], f[3], noop);
            String file = out + "-" + f[0] + ".png";
            render(m, hotspots, new File(file));
            System.out.println("wrote " + file + " (" + m.getElements().size() + " elements)");
        }

        onSale = false;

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
                {"journal-offered", newJState.newInstance(Enum.valueOf((Class) qStatus, "OFFERED"), 0, "letter")},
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
        // 마을 tab of the journal (VillageQuestMenu): quest-preview-village*.png.
        String vqPkg = "kr.gomsv.kokonutCore.api.village.VillageQuest";
        Method vqOf = Class.forName(vqPkg + "s").getMethod("of", String.class);
        Constructor<?> vqEntry = Class.forName(vqPkg + "Service$Entry").getDeclaredConstructors()[0], vqBoard = Class.forName(vqPkg + "Service$Board").getDeclaredConstructors()[0];
        Class<?> vqMenu = Class.forName("org.crebs.coreui.menu.quest.VillageQuestMenu"), vqActions = Class.forName("org.crebs.coreui.menu.quest.VillageQuestMenu$Actions"),
                vqDonations = Class.forName("org.crebs.coreui.menu.quest.VillageQuestMenu$Donations");
        Constructor<?> vqState = Class.forName("org.crebs.coreui.menu.quest.VillageQuestMenu$State").getDeclaredConstructors()[0];
        vqState.setAccessible(true);
        Method vqBuild = Arrays.stream(vqMenu.getDeclaredMethods()).filter(m -> m.getName().equals("build")).findFirst().orElseThrow();
        vqBuild.setAccessible(true);
        Object vqNoop = Proxy.newProxyInstance(vqMenu.getClassLoader(), new Class<?>[]{vqActions}, (p, m, a) -> null);
        List<Object> vqEntries = new ArrayList<>();
        Object[][] vqSample = {{"port_packing", List.of(24, 96), true}, {"bakery", List.of(72, 11, 2, 0), false}, {"deep_survey", List.of(5, 12, 0), false}};
        for (Object[] s : vqSample) vqEntries.add(vqEntry.newInstance(((Optional<?>) vqOf.invoke(null, s[0])).orElseThrow(), s[1], s[2]));
        Object vqWeek = vqBoard.newInstance(1L, java.time.LocalDate.of(2027, 1, 4), 3, 100L, vqEntries);
        Object[][] vqFrames = {{"", false, null, "ON"}, {"-hard", false, "deep_survey", "ON"}, {"-done", true, null, "ON"}, {"-off", false, null, "OFF"}};
        for (Object[] f : vqFrames) {
            CoreMenu m = (CoreMenu) vqBuild.invoke(null, glyphs, vqWeek, "", vqState.newInstance(f[1], f[2]), Enum.valueOf((Class) vqDonations, (String) f[3]), vqNoop);
            render(m, hotspots, new File(questOut + "-village" + f[0] + ".png"));
        }
        village(glyphs, out.replace("shop-preview", "village-preview"), hotspots);
        gem(glyphs, out.replace("shop-preview", "gem-preview"), hotspots);
    }

    /** Item dex (sample data): dex-preview-{ore,fish,missing,search,reward}.png. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void dex(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        String pkg = "org.crebs.coreui.menu.dex.";
        Class<?> menu = Class.forName(pkg + "ItemDexMenu"), state = Class.forName(pkg + "ItemDexMenu$State"),
                view = Class.forName(pkg + "ItemDexMenu$View"), actions = Class.forName(pkg + "ItemDexMenu$Actions"), catalog = Class.forName(pkg + "DexCatalog");
        Constructor<?> newState = state.getDeclaredConstructors()[0];
        newState.setAccessible(true);
        Method build = menu.getDeclaredMethod("build", Map.class, catalog, state, actions);
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        Object data = catalog.getMethod("sample").invoke(null), items = Enum.valueOf((Class) view, "DEX"), rewards = Enum.valueOf((Class) view, "REWARD");
        Object[][] frames = {
                {"ore", newState.newInstance(items, "ore", "amethyst_shard", false, "", 0, Set.of())},
                {"fish", newState.newInstance(items, "fish", "uncommon_01", false, "", 1, Set.of())},
                {"missing", newState.newInstance(items, "ore", "diamond", true, "", 0, Set.of())},
                {"search", newState.newInstance(items, "fish", "common_01", false, "강", 0, Set.of())},
                {"reward", newState.newInstance(rewards, "fish", "common_01", false, "", 0, Set.of())},
        };
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, data, f[1], noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** Settings screen with every setting on, then off: settings-preview-on|off.png. */
    static void settings(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> menu = Class.forName("org.crebs.coreui.menu.kokonut.SettingsMenu");
        Class<?> actions = Class.forName("org.crebs.coreui.menu.kokonut.SettingsMenu$Actions");
        Class<?> visual = Class.forName("org.crebs.coreui.menu.kokonut.SettingsMenu$Visual");
        Class<?> entry = Class.forName("org.crebs.coreui.menu.kokonut.VisualEffects$Entry");
        Method build = menu.getDeclaredMethod("build", Map.class, java.util.function.Predicate.class, visual, int.class, actions);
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
            for (int page = 0; page < 2; page++) {
                CoreMenu m = (CoreMenu) build.invoke(null, glyphs, value, v, page, noop);
                String name = out + "-" + (on ? "on" : "off") + (page == 0 ? "" : "-" + (page + 1)) + ".png";
                render(m, hotspots, new File(name));
                System.out.println("wrote " + name + " (" + m.getElements().size() + " elements)");
            }
        }
        Method buildLow = menu.getDeclaredMethod("buildLow", Map.class, java.util.function.Predicate.class, boolean.class, actions);
        buildLow.setAccessible(true);
        for (boolean on : new boolean[]{true, false}) {
            java.util.function.Predicate<Object> value = s -> on;
            String name = out + "-low-" + (on ? "on" : "off") + ".png";
            render((CoreMenu) buildLow.invoke(null, glyphs, value, true, noop), hotspots, new File(name));
            Class<?> group = Class.forName("org.crebs.coreui.menu.kokonut.SettingsMenu$Group");
            Method buildGroup = menu.getDeclaredMethod("buildGroup", Map.class, group, java.util.function.Predicate.class, boolean.class, actions);
            buildGroup.setAccessible(true);
            for (Object each : group.getEnumConstants())
                render((CoreMenu) buildGroup.invoke(null, glyphs, each, value, true, noop), hotspots,
                        new File(name.replace("-low-", "-" + each.toString().toLowerCase(Locale.ROOT) + "-")));
            System.out.println("wrote " + name);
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

    /** The three trade screens with the example board, and the reroll with nothing in its way. */
    static void trade(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        var menu = org.crebs.coreui.menu.trade.TradeMenu.class;
        var noop = (org.crebs.coreui.menu.trade.TradeMenu.Actions) Proxy.newProxyInstance(menu.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.trade.TradeMenu.Actions.class}, (p, m, a) -> null);
        var purse = new org.crebs.coreui.menu.shop.ShopCatalog.Wallet(182_400, 18, 7);
        for (var page : org.crebs.coreui.menu.trade.TradeMenu.Page.values()) {
            CoreMenu m = org.crebs.coreui.menu.trade.TradeMenu.build(glyphs, org.crebs.coreui.menu.trade.TradeBoard.sample(), purse, page, noop);
            render(m, hotspots, new File(out + "-" + page.word() + ".png"));
            System.out.println("wrote " + out + "-" + page.word() + ".png (" + m.getElements().size() + " elements)");
        }
    }

    static void travel(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        var menu = org.crebs.coreui.menu.travel.TravelMenu.class;
        var noop = (org.crebs.coreui.menu.travel.TravelMenu.Actions) Proxy.newProxyInstance(menu.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.travel.TravelMenu.Actions.class}, (p, m, a) -> null);
        var network = org.crebs.coreui.menu.travel.TravelCatalog.of(Map.of("spawn", new org.crebs.coreui.menu.travel.TravelCatalog.Live(true, 3, 100), "home1", new org.crebs.coreui.menu.travel.TravelCatalog.Live(true, 7, 100)), true, "home1");
        Map<String, org.crebs.coreui.menu.travel.TravelCatalog.Live> live = new HashMap<>();
        String[] ids = {"lobby", "spawn", "home1", "home2", "home3", "home4", "home5", "wild1", "wild2", "wild3", "wild4"};
        int[][] load = {{12, 100}, {37, 100}, {24, 60}, {51, 60}, {60, 60}, {9, 60}, {0, 0}, {31, 60}, {52, 60}, {4, 60}, {17, 60}};
        for (int i = 0; i < ids.length; i++) live.put(ids[i], new org.crebs.coreui.menu.travel.TravelCatalog.Live(load[i][1] > 0, load[i][0], load[i][1]));
        for (var f : Map.of("current", network, "busy", org.crebs.coreui.menu.travel.TravelCatalog.of(live, true, "home1")).entrySet()) {
            CoreMenu m = org.crebs.coreui.menu.travel.TravelMenu.build(glyphs, f.getValue(), -1, noop);
            render(m, hotspots, new File(out + "-" + f.getKey() + ".png"));
            System.out.println("wrote " + out + "-" + f.getKey() + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** One animal (owner, asking to unregister, crowded, someone else's), the collector's list and the viewer's own animals. */
    static void livestock(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        var menu = org.crebs.coreui.menu.livestock.LivestockMenu.class;
        var animal = (org.crebs.coreui.menu.livestock.LivestockMenu.AnimalActions) Proxy.newProxyInstance(menu.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.livestock.LivestockMenu.AnimalActions.class}, (p, m, a) -> null);
        var target = (org.crebs.coreui.menu.livestock.LivestockMenu.TargetActions) Proxy.newProxyInstance(menu.getClassLoader(),
                new Class<?>[]{org.crebs.coreui.menu.livestock.LivestockMenu.TargetActions.class}, (p, m, a) -> null);
        record Frame(String name, kr.gomsv.kokonutCore.api.livestock.LivestockView.Animal animal, boolean confirm) {}
        var milk = new kr.gomsv.kokonutCore.api.livestock.LivestockView.Product("장인의 우유", "milk_bucket");
        var truffle = new kr.gomsv.kokonutCore.api.livestock.LivestockView.Product("송로버섯", "nexo/truffle");
        UUID id = new UUID(0, 1);
        for (Frame f : List.of(
                new Frame("mine", new kr.gomsv.kokonutCore.api.livestock.LivestockView.Animal(id, "cow", "소", "코코넛", 12, 15, true, false, milk, true, true), false),
                new Frame("confirm", new kr.gomsv.kokonutCore.api.livestock.LivestockView.Animal(id, "sheep", "양", "코코넛", 7, 15, false, false, null, false, true), true),
                new Frame("empty", new kr.gomsv.kokonutCore.api.livestock.LivestockView.Animal(id, "mooshroom", "무시룸", "코코넛", -10, 15, false, true, null, false, true), false),
                new Frame("other", new kr.gomsv.kokonutCore.api.livestock.LivestockView.Animal(id, "pig", "꿀꿀이", "다른사람", 9, 15, true, false, truffle, false, false), false))) {
            render(org.crebs.coreui.menu.livestock.LivestockMenu.build(glyphs, f.animal(), f.confirm(), animal), hotspots, new File(out + "-" + f.name() + ".png"));
        }
        List<kr.gomsv.kokonutCore.api.livestock.LivestockView.Target> list = new ArrayList<>();
        String[][] rows = {{"cow", "소", "동 3 · 북 2"}, {"chicken", "닭", "서 10 · 남 10"}, {"sniffer", "스니퍼", "바로 옆"}, {"goat", "염소", "북 7"}, {"frog", "개구리", "남 9"}};
        for (int i = 0; i < rows.length; i++) list.add(new kr.gomsv.kokonutCore.api.livestock.LivestockView.Target(new UUID(0, i), rows[i][0], rows[i][1], i * 3, rows[i][2], i == 1 ? truffle : null));
        render(org.crebs.coreui.menu.livestock.LivestockMenu.build(glyphs, list, new UUID(0, 0), new org.crebs.coreui.menu.livestock.LivestockMenu.State(new UUID(0, 1), 0), target),
                hotspots, new File(out + "-targets.png"));
        List<kr.gomsv.kokonutCore.api.livestock.LivestockView.Owned> own = new ArrayList<>();
        String[] places = {"412, 58, -903", null, "다른 월드", "-12, 70, 8", null};
        for (int i = 0; i < rows.length; i++) own.add(new kr.gomsv.kokonutCore.api.livestock.LivestockView.Owned(new UUID(0, i), rows[i][0], rows[i][1], 1_766_600_000_000L, places[i]));
        render(org.crebs.coreui.menu.livestock.LivestockMenu.build(glyphs, own, 15, new org.crebs.coreui.menu.livestock.LivestockMenu.State(new UUID(0, 0), 0), (p, next) -> { }),
                hotspots, new File(out + "-owned.png"));
        render(org.crebs.coreui.menu.livestock.LivestockMenu.build(glyphs, List.of(), 15, new org.crebs.coreui.menu.livestock.LivestockMenu.State(null, 0), (p, next) -> { }),
                hotspots, new File(out + "-owned-empty.png"));
    }

    /** Equipment screen: a bag on the back, the stats, and an empty ring slot. It is package-private, hence the reflection. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void equipment(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        String base = "org.crebs.coreui.menu.kokonut.EquipmentMenu";
        Class<?> menu = Class.forName(base), page = Class.forName(base + "$Page"), slot = Class.forName(base + "$Slot"), actions = Class.forName(base + "$Actions");
        Constructor<?> newItem = Class.forName(base + "$Item").getDeclaredConstructors()[0], newStat = Class.forName(base + "$Stat").getDeclaredConstructors()[0],
                newView = Class.forName(base + "$View").getDeclaredConstructors()[0];
        for (var c : List.of(newItem, newStat, newView)) c.setAccessible(true);
        Method build = menu.getDeclaredMethod("build", Map.class, newView.getDeclaringClass(), actions);
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        java.util.function.Function<String, Object> item = text -> {  // "icon|name|stat=value|..."
            try {
                String[] t = text.split("\\|");
                List<Object> stats = new ArrayList<>();
                for (int i = 2; i < t.length; i++) stats.add(newStat.newInstance(t[i].split("=")[0], t[i].split("=")[1], ""));
                return newItem.newInstance(t[0], t[0].contains("leather") ? net.kyori.adventure.text.format.TextColor.color(0xA06540) : null, t[1], stats, null);
            } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
        };
        Map worn = new HashMap();
        String[][] on = {{"HEAD", "item/diamond_helmet|다이아몬드 투구"}, {"CHEST", "item/diamond_chestplate|다이아몬드 흉갑"}, {"WINGS", "item/elytra|겉날개"},
                {"LEGS", "item/diamond_leggings|다이아몬드 레깅스"}, {"FEET", "item/leather_boots|가죽 장화"}, {"BACK_LOOK", "nexo/backpack_explorer|탐험가 가방"},
                {"NECKLACE", "item/iron_nugget|수도자 목걸이"}, {"RING_1", "item/gold_nugget|비취 반지"}, {"RING_2", "item/amethyst_shard|마법의 반지"}, {"ARTIFACT_1", "item/enchanted_book|낡은 마도서"}};
        for (String[] w : on) worn.put(Enum.valueOf((Class) slot, w[0]), item.apply(w[1]));
        List<Object> stats = new ArrayList<>();
        for (String s : "최대 체력=28=+8,체력 회복=1=+1,공격력=3=+2,공격 속도=4=,치명타 확률=15%=+15%,치명타 피해=50%=+20%,이동 속도=90%=-10%,채굴 속도=100%=,크기=1=,농사 행운=5=+5,채광 행운=0=,낚시 행운=10=+10,사냥 행운=0=".split(","))
            stats.add(newStat.newInstance(s.split("=", -1)[0], s.split("=", -1)[1], s.split("=", -1)[2]));
        record Frame(String name, String page, String chosen, List<String> owned, boolean wearing) {}
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 9; i++) many.add("item/diamond_chestplate|장인의 기운이 깃든 아주 긴 이름의 다이아몬드 흉갑 " + i);
        for (Frame f : List.of(
                new Frame("gear", "GEAR", "BACK_LOOK", List.of("nexo/backpack_explorer|탐험가 가방", "nexo/backpack_miner|광부 가방", "nexo/backpack_farmer|농부 가방", "item/elytra|겉날개"), true),
                new Frame("many", "GEAR", "CHEST", many, true), new Frame("empty", "GEAR", "HEAD_LOOK", List.of(), false),
                new Frame("stats", "ACCESSORY", null, List.of(), false),
                new Frame("ring", "ACCESSORY", "RING_3", List.of("item/gold_nugget|그림자 반지|공격 속도=+1", "item/iron_nugget|수도자 반지|최대 체력=+4|체력 회복=+1",
                        "item/emerald|비룡깍지|치명타 확률=+5%|이동 속도=-10%|치명타 피해=+20%|최대 체력=+4"), false))) {
            Object chosen = f.chosen() == null ? null : Enum.valueOf((Class) slot, f.chosen());
            Object view = newView.newInstance(Enum.valueOf((Class) page, f.page()), chosen, worn, Set.of(Enum.valueOf((Class) slot, "BACK_LOOK"), Enum.valueOf((Class) slot, "LEGS_LOOK")),
                    f.name().equals("many") ? Set.of(Enum.valueOf((Class) slot, "RIGHT_LOOK"), Enum.valueOf((Class) slot, "LEFT_LOOK")) : Set.of(),
                    f.owned().stream().map(item).toList(), f.wearing(), 0, stats);
            render((CoreMenu) build.invoke(null, glyphs, view, noop), hotspots, new File(out + "-" + f.name() + ".png"));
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
                new Frame("ready", woods[1], types[9], 0, Map.of("spruce_planks", 32, "stick", 16, "nexo/nm_spruce_sap", 3), 12),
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

    /**
     * The four 꾸미기 screens with sample data, by picture name. The character, its target and the trails are drawn by the
     * text shader: {@code SmithyFxPreview wear} adds them.
     */
    static Map<String, CoreMenu> wear(Map<String, Glyph> glyphs) throws Exception {
        String pkg = "org.crebs.coreui.menu.kokonut.";
        Map<String, CoreMenu> out = new LinkedHashMap<>();
        // The client's own skins (-Dskin of SmithyFxPreview): a UUID whose default skin has the same model.
        var head = net.kyori.adventure.text.object.ObjectContents.playerHead().id(new UUID(0, System.getProperty("skin", "wide/noor").startsWith("slim") ? 1 : 9)).build();

        Method titleOf = Class.forName(pkg + "TitleMenu$Title").getDeclaredMethod("of", long.class, String.class, String.class);
        titleOf.setAccessible(true);
        String[][] sample = {{"<gold>코코넛 수집가", "코코넛을 100개 모았습니다."}, {"<aqua>첫 발걸음", "서버에 처음 접속했습니다."},
                {"<gradient:#ff8fb8:#ffd36b>벚꽃길 산책자", "벚꽃이 피는 봄날\n마을 길을 함께 걸었습니다."}, {"<green>묘목지기", "묘목을 50그루 심었습니다."},
                {"<dark_blue>심해 낚시꾼", "깊은 바다에서 전설 물고기를 낚았습니다."}, {"<gradient:#7de2ff:#a98bff>별을 줍는 사람", ""},
                {"<red><bold>불꽃 대장장이", "강화를 20번 성공했습니다."}, {"<light_purple>악보 수집가", "악보를 30장 모았습니다."}, {"<yellow>새벽 농부", "해가 뜨기 전에 수확했습니다."}};
        // As Core sends them: between brackets.
        Class<?> definition = Class.forName("kr.gomsv.kokonutCore.title.TitleDefinition");
        List<Object> titles = new ArrayList<>();
        for (int i = 0; i < sample.length; i++) titles.add(titleOf.invoke(null, (long) i * 7 + 1, definition.getMethod("shown")
                .invoke(definition.getConstructors()[0].newInstance(1L, sample[i][0], "", "x")), sample[i][1]));
        out.put("title", frame(pkg + "TitleMenu", glyphs, open(pkg + "TitleMenu$View")
                .newInstance(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<gradient:#7de2ff:#a98bff>핑퐁"), head, true, false, titles, titles, 1L, titles.get(2), 0, "", true, true, true)));
        out.put("title-dark", frame(pkg + "TitleMenu", glyphs, open(pkg + "TitleMenu$View")
                .newInstance(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<dark_blue>핑퐁"), head, true, false, titles, titles, 29L, titles.get(4), 0, "", true, true, true)));
        out.put("title-bold", frame(pkg + "TitleMenu", glyphs, open(pkg + "TitleMenu$View")
                .newInstance(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<gold>가나다라마바사아"), head, true, false, titles, titles, 1L, titles.get(6), 0, "", true, true, true)));
        out.put("title-empty", frame(pkg + "TitleMenu", glyphs, open(pkg + "TitleMenu$View")
                .newInstance(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("핑퐁"), head, true, false, List.of(), List.of(), null, null, 0, "", true, true, true)));

        Class<?> nick = Class.forName("kr.gomsv.kokonutCore.api.nickname.NickColor");
        Method byId = nick.getMethod("byId", String.class);
        List<?> all = (List<?>) nick.getField("ALL").get(null);
        Object gold = byId.invoke(null, "gold"), purple = byId.invoke(null, "9a68ff"), blue = byId.invoke(null, "dark_blue");
        Constructor<?> nickView = open(pkg + "ColorNickMenu$View");
        out.put("color", frame(pkg + "ColorNickMenu", glyphs, nickView.newInstance("핑퐁", head, true, false, all, gold, purple, 0, true, true)));
        out.put("color-few", frame(pkg + "ColorNickMenu", glyphs, nickView.newInstance("핑퐁", head, true, false, all.subList(0, 9), gold, blue, 0, true, true)));
        out.put("color-plain", frame(pkg + "ColorNickMenu", glyphs, nickView.newInstance("핑퐁", head, true, false, all.subList(0, 9), gold, blue, 0, true, false)));

        Constructor<?> newSkin = open(pkg + "DamageSkinMenu$Skin");
        List<Object> skins = new ArrayList<>();
        for (String[] s : new String[][]{{"default", "기본"}, {"breeze", "브리즈"}, {"halloween", "할로윈"}, {"heart", "하트"}, {"korean", "한글"},
                {"pumpkin", "호박"}, {"sculk", "스컬크"}, {"soul", "영혼"}, {"tiger", "호랑이"},
                {"cherry", "벚꽃"}, {"amethyst", "자수정"}, {"bee", "꿀벌"}, {"bamboo", "대나무"}, {"christmas", "크리스마스"},
                {"mushroom", "버섯"}, {"bone", "뼈"}, {"lava", "용암"}, {"redstone", "레드스톤"}, {"rainbow", "무지개"},
                {"gold", "황금"}, {"wave", "파도"}, {"sheep", "양"}, {"panda", "판다"}, {"watermelon", "수박"},
                {"starry", "별밤"}, {"cake", "케이크"}, {"tnt", "다이너마이트"}, {"neon", "네온"}, {"stonebrick", "돌벽돌"}}) skins.add(newSkin.newInstance(s[0], s[1]));
        out.put("damage", frame(pkg + "DamageSkinMenu", glyphs, open(pkg + "DamageSkinMenu$View").newInstance(head, true, skins, 29, "breeze", skins.get(3), 0, true)));
        out.put("damage-2", frame(pkg + "DamageSkinMenu", glyphs, open(pkg + "DamageSkinMenu$View").newInstance(head, true, skins, 29, "breeze", skins.get(12), 1, true)));
        out.put("damage-3", frame(pkg + "DamageSkinMenu", glyphs, open(pkg + "DamageSkinMenu$View").newInstance(head, true, skins, 29, "breeze", skins.get(25), 2, true)));

        Constructor<?> newEffect = open(pkg + "AfterimageMenu$Effect");
        List<Object> effects = new ArrayList<>();
        for (String[] e : new String[][]{{"happy_villager", "초록 반짝이"}, {"flame", "불꽃"}, {"heart", "하트"}, {"note", "음표"}, {"cloud", "구름"},
                {"enchant", "마법 문자"}, {"end_rod", "별빛"}, {"pink_dust", "분홍 가루"}, {"petal_display", "벚꽃 잎"}, {"star_display", "별"},
                {"footprint", "발자국"}, {"paw_cat", "고양이 발바닥"}, {"paw_dog", "강아지 발바닥"}, {"paw_bear", "곰 발바닥"}})
            effects.add(newEffect.newInstance(e[0], e[1], "paper", effects.size() < 12));
        for (int i = 0; i < effects.size(); i++)
            out.put("afterimage-" + (String) read(effects.get(i), "id"), frame(pkg + "AfterimageMenu", glyphs,
                    open(pkg + "AfterimageMenu$View").newInstance(head, effects, "flame", effects.get(i), 0, true, true)));
        return out;
    }

    static Object read(Object record, String part) throws Exception {
        Method m = record.getClass().getDeclaredMethod(part);
        m.setAccessible(true);
        return m.invoke(record);
    }

    /** Village screen (sample village): village-preview-*.png. */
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
        Constructor<?> asked = vState.getDeclaredConstructor(vView, String.class, String.class, String.class, int.class, long.class, java.util.UUID.class);
        asked.setAccessible(true);
        Method build = vMenu.getDeclaredMethod("build", Map.class, vOverview, java.util.UUID.class, vState, vActions);
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(vMenu.getClassLoader(), new Class<?>[]{vActions}, (p, m, a) -> null);
        Object[][] frames = {
                {"village", true, newState.newInstance(Enum.valueOf((Class) vView, "MAIN"), null, null, null, 0)},
                {"village-members", true, newState.newInstance(Enum.valueOf((Class) vView, "MEMBERS"), new java.util.UUID(0, 3).toString(), "kick", null, 0)},
                {"village-icon", true, newState.newInstance(Enum.valueOf((Class) vView, "ICON"), null, null, "cherry_sapling", 0)},
                {"village-none", false, newState.newInstance(Enum.valueOf((Class) vView, "NONE"), null, null, null, 0)},
                {"village-fund", true, asked.newInstance(Enum.valueOf((Class) vView, "FUND"), null, "donate", null, 0, 120_000L, null)},
                {"village-tech", true, asked.newInstance(Enum.valueOf((Class) vView, "TECH"), "workshop", "invest", null, 0, 2L, null)},
                {"village-tech-closed", true, asked.newInstance(Enum.valueOf((Class) vView, "TECH"), "feast", "buy", null, 0, 2L, null)},
                {"village-settings", true, newState.newInstance(Enum.valueOf((Class) vView, "SETTINGS"), null, null, null, 0)},
        };
        for (Object[] f : frames) {
            CoreMenu vm = (CoreMenu) build.invoke(null, glyphs, sample.invoke(null, f[1]), owner, f[2], noop);
            render(vm, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + vm.getElements().size() + " elements)");
        }
    }

    /** Party screen: party-preview-*.png. */
    static void party(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> menu = Class.forName("org.crebs.coreui.menu.party.PartyMenu"), state = Class.forName("org.crebs.coreui.menu.party.PartyMenu$State"),
                actions = Class.forName("org.crebs.coreui.menu.party.PartyMenu$Actions");
        Constructor<?> newState = state.getDeclaredConstructor(int.class, int.class, boolean.class);
        newState.setAccessible(true);
        Method build = Arrays.stream(menu.getDeclaredMethods()).filter(m -> m.getName().equals("build")).findFirst().orElseThrow();
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(menu.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        java.util.function.Function<UUID, Object> heads = id -> net.kyori.adventure.text.object.ObjectContents.playerHead().id(id).build();
        List<kr.gomsv.kokonutCore.api.party.Parties.Member> members = new ArrayList<>();
        String[] names = {"핑퐁", "달빛", "모래", "별빛"};
        for (int i = 0; i < names.length; i++) members.add(new kr.gomsv.kokonutCore.api.party.Parties.Member(new UUID(0, i), names[i], i == 0));
        List<kr.gomsv.kokonutCore.api.party.Parties.Nearby> near = new ArrayList<>();
        String[] around = {"도토리", "바람", "하늘", "초코"};
        int[] far = {4, 11, 27, 46};
        for (int i = 0; i < around.length; i++) near.add(new kr.gomsv.kokonutCore.api.party.Parties.Nearby(new UUID(1, i), around[i], far[i], i == 1));
        var invite = new kr.gomsv.kokonutCore.api.party.Parties.Invite(new UUID(2, 0), new UUID(0, 1), "달빛", 3);
        List<kr.gomsv.kokonutCore.api.party.Parties.Member> many = new ArrayList<>();
        List<kr.gomsv.kokonutCore.api.party.Parties.Nearby> crowd = new ArrayList<>();
        for (int i = 0; i < 12; i++) many.add(new kr.gomsv.kokonutCore.api.party.Parties.Member(new UUID(4, i), "Player_With_16ch", i == 0));
        for (int i = 0; i < 9; i++) crowd.add(new kr.gomsv.kokonutCore.api.party.Parties.Nearby(new UUID(5, i), "가나다라마바사아", 5 * i, i == 3));
        Object[][] frames = {
                {"open", new kr.gomsv.kokonutCore.api.party.Parties.Overview(members.subList(0, 3), null, near), new UUID(0, 0), false},
                {"leader", new kr.gomsv.kokonutCore.api.party.Parties.Overview(members, null, near), new UUID(0, 0), false},
                {"member", new kr.gomsv.kokonutCore.api.party.Parties.Overview(members, null, List.of()), new UUID(0, 1), false},
                {"invited", new kr.gomsv.kokonutCore.api.party.Parties.Overview(List.of(), invite, List.of()), new UUID(3, 0), false},
                {"none", new kr.gomsv.kokonutCore.api.party.Parties.Overview(List.of(), null, List.of()), new UUID(3, 0), false},
                {"many", new kr.gomsv.kokonutCore.api.party.Parties.Overview(many, null, crowd), new UUID(4, 0), true},
        };
        for (Object[] f : frames)
            render((CoreMenu) build.invoke(null, glyphs, f[1], f[2], f[3], newState.newInstance(0, 0, false), heads, noop), hotspots, new File(out + "-" + f[0] + ".png"));
    }

    /** Main menu: main-preview-*.png. Run with a trailing "main" argument; {@code -Dbackdrop=<png>} puts the game behind it. */
    static void mainMenu(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        String type = "org.crebs.coreui.menu.kokonut.MainMenu";
        Class<?> main = Class.forName(type), info = Class.forName(type + "$Info"), link = Class.forName(type + "$Link");
        Constructor<?> newLink = link.getDeclaredConstructor(String.class, String.class, String.class, String.class);
        newLink.setAccessible(true);
        List<Object> links = List.of(newLink.newInstance("wiki", "위키", "menu/icon/wiki", null),
                newLink.newInstance("minelist", "마인리스트", "menu/icon/minelist", null),
                newLink.newInstance("discord", "디스코드", "menu/icon/discord", null));
        BufferedImage skin = ImageIO.read(client.getInputStream(client.getEntry("assets/minecraft/textures/entity/player/wide/steve.png")));
        int[] face = new int[64];
        for (int i = 0; i < 64; i++) {
            int hat = skin.getRGB(40 + i % 8, 8 + i / 8);
            face[i] = ((hat >>> 24) != 0 ? hat : skin.getRGB(8 + i % 8, 8 + i / 8)) & 0xFFFFFF;
        }
        Constructor<?> newInfo = info.getDeclaredConstructors()[0];
        newInfo.setAccessible(true);
        Method build = main.getDeclaredMethod("build", Class.forName("org.crebs.coreui.CoreUi"), Map.class, info);
        build.setAccessible(true);
        var title = net.kyori.adventure.text.Component.text("[코코넛 수집가]", net.kyori.adventure.text.format.TextColor.color(0xF7D88A));
        Constructor<?> wallet = Class.forName("org.crebs.coreui.menu.shop.ShopCatalog$Wallet").getConstructor(double.class, long.class, long.class);
        Object[][] frames = {
                {"plain", newInfo.newInstance("핑퐁", title, 3L, wallet.newInstance(1234.5, 18L, 7L), null, face, links), -1},
                {"hover", newInfo.newInstance("핑퐁", title, 3L, wallet.newInstance(1234.5, 18L, 7L), null, face, links), 2},
                {"mail", newInfo.newInstance("핑퐁", null, 120L, wallet.newInstance(123456789.25, 99999L, 99999L), null, face, links), 5},
        };
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, null, glyphs, f[1]);
            File file = new File(out + "-" + f[0] + ".png");
            render(m, hotspots, file);
            if ((int) f[2] >= 0) hover(m, (int) f[2], file);
            System.out.println("wrote " + file + " (" + m.getElements().size() + " elements)");
        }
    }

    /** Draws the hover glyph of the {@code index}-th area that has one, at the place its shadow colour carries (HoverFrame.glyph). */
    static void hover(CoreMenu m, int index, File file) throws Exception {
        var spot = m.getElements().stream().filter(HotspotElement.class::isInstance).map(e -> (HotspotElement) e)
                .filter(e -> e.hover() instanceof org.crebs.coreui.menu.render.HoverFrame.GlyphHover).skip(index).findFirst().orElseThrow();
        Component glyph = ((org.crebs.coreui.menu.render.HoverFrame.GlyphHover) spot.hover()).name();
        int argb = glyph.shadowColor().value(), x = argb >> 16 & 255 | (argb & 1) << 8, y = argb >> 8 & 255 | (argb & 128) << 1;
        x -= org.crebs.coreui.menu.render.HoverFrame.left(m.getWidth());
        BufferedImage art = texture(glyph.font().value().substring("custom/".length())), img = ImageIO.read(file);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(art, x * SCALE, y * SCALE, art.getWidth() * SCALE, art.getHeight() * SCALE, null);
        g.dispose();
        ImageIO.write(img, "png", file);
    }

    /** Skill screen in every state: skill-preview-*.png. Run with a trailing "skill" argument. */
    static void skill(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        Class<?> sMenu = Class.forName("org.crebs.coreui.menu.skill.SkillMenu");
        Class<?> sState = Class.forName("org.crebs.coreui.menu.skill.SkillMenu$State");
        Class<?> sView = Class.forName("org.crebs.coreui.menu.skill.SkillMenu$View");
        Class<?> sActions = Class.forName("org.crebs.coreui.menu.skill.SkillMenu$Actions");
        Constructor<?> newState = sState.getDeclaredConstructor(String.class, String.class, boolean.class, boolean.class);
        Constructor<?> newView = sView.getDeclaredConstructor(Map.class, long.class, boolean.class);
        Method build = sMenu.getDeclaredMethod("build", Map.class, sView, sState, sActions);
        newState.setAccessible(true);
        newView.setAccessible(true);
        build.setAccessible(true);
        Object noop = Proxy.newProxyInstance(sMenu.getClassLoader(), new Class<?>[]{sActions}, (p, m, a) -> null);
        var progress = new EnumMap<kr.gomsv.kokonutCore.api.skill.SkillType, kr.gomsv.kokonutCore.api.skill.SkillProgress>(
                kr.gomsv.kokonutCore.api.skill.SkillType.class);
        progress.put(kr.gomsv.kokonutCore.api.skill.SkillType.FARMING, new kr.gomsv.kokonutCore.api.skill.SkillProgress(52_000, 0, null, null, Set.of(10)));
        progress.put(kr.gomsv.kokonutCore.api.skill.SkillType.PROCESSING, new kr.gomsv.kokonutCore.api.skill.SkillProgress(880_000, 0, null, null, Set.of()));
        progress.put(kr.gomsv.kokonutCore.api.skill.SkillType.FISHING, new kr.gomsv.kokonutCore.api.skill.SkillProgress(1_400_000, 50, null, null, Set.of(10, 20)));
        progress.put(kr.gomsv.kokonutCore.api.skill.SkillType.MINING, kr.gomsv.kokonutCore.api.skill.SkillProgress.EMPTY);
        progress.put(kr.gomsv.kokonutCore.api.skill.SkillType.ADVENTURE, new kr.gomsv.kokonutCore.api.skill.SkillProgress(5_000_000, 100, "B", "B1", Set.of(10, 20, 30)));
        Object[][] frames = {
                {"farming", newState.newInstance("farming", null, false, false), false},
                {"promotion", newState.newInstance("processing", null, false, false), false},
                {"choose", newState.newInstance("fishing", "A", false, false), true},
                {"new", newState.newInstance("mining", "A1", false, false), false},
                {"reset", newState.newInstance("adventure", "A2", true, false), true},
                {"rewards", newState.newInstance("fishing", null, false, true), false},
        };
        for (Object[] f : frames) {
            CoreMenu m = (CoreMenu) build.invoke(null, glyphs, newView.newInstance(progress, 120L, f[2]), f[1], noop);
            render(m, hotspots, new File(out + "-" + f[0] + ".png"));
            System.out.println("wrote " + out + "-" + f[0] + ".png (" + m.getElements().size() + " elements)");
        }
    }

    /** Pet screens (PetMenu) with sample pets: summoned living pet, waiting pet, recovering pet, max tier, empty. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    /** Mailbox with a bundle chosen. */
    static void mail(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        String pkg = "org.crebs.coreui.menu.kokonut.";
        Class<?> kind = Class.forName("kr.gomsv.kokonutMail.api.MailKind"), slot = Class.forName(pkg + "MailMenu$Slot");
        Constructor<?> newMail = Arrays.stream(Class.forName("kr.gomsv.kokonutMail.api.MailEntry").getDeclaredConstructors()).filter(x -> x.getParameterCount() == 9).findFirst().orElseThrow(),
                newSlot = open(pkg + "MailMenu$Slot"), newRow = open(pkg + "MailMenu$Row"), newView = open(pkg + "MailMenu$View");
        long now = System.currentTimeMillis(), day = 86_400_000L;
        Object bundle = kind.getEnumConstants()[0].toString().equals("BUNDLE") ? kind.getEnumConstants()[0] : kind.getEnumConstants()[1];
        Object single = bundle == kind.getEnumConstants()[0] ? kind.getEnumConstants()[1] : kind.getEnumConstants()[0];
        List<Object> mails = List.of(newMail.newInstance(UUID.randomUUID(), "운영팀", bundle, "점검 보상", now - day, 5, false, null, now + 12 * day),
                newMail.newInstance(UUID.randomUUID(), "핑퐁", single, null, now - 2 * day, 1, false, null, now + 5 * day),
                newMail.newInstance(UUID.randomUUID(), "모래", single, null, now - 3 * day, 1, true, null, now + 3 * day));
        List<Object> items = new ArrayList<>(), rows = new ArrayList<>();
        Object[][] sample = {{"diamond", 3}, {"golden_apple", 5}, {"experience_bottle", 64}, {"emerald", 12}, {"cooked_beef", 32}};
        for (Object[] i : sample) items.add(newSlot.newInstance(i[0], i[1], null));
        for (int i = 0; i < mails.size(); i++) rows.add(open(pkg + "MailMenu$Row").newInstance(mails.get(i), i == 0 ? null : items.get(i)));
        Object page = Class.forName("kr.gomsv.kokonutMail.api.MailPage").getDeclaredConstructors()[0].newInstance(mails, 3L, 0, 7);
        render(frame(pkg + "MailMenu", glyphs, newView.newInstance(page, rows, mails.get(0), 0, items)), hotspots, new File(out.replace("shop-preview", "mail-preview") + ".png"));
    }

    static Constructor<?> open(String type) throws Exception {
        Constructor<?> c = Class.forName(type).getDeclaredConstructors()[0];
        c.setAccessible(true);
        return c;
    }

    /** {@code build(glyphs, view, actions)} of a screen, with actions that do nothing. */
    static CoreMenu frame(String menu, Map<String, Glyph> glyphs, Object view) throws Exception {
        Class<?> type = Class.forName(menu), actions = Class.forName(menu + "$Actions");
        Object nothing = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null);
        try {  // the 꾸미기 screens also take what opens the 잔상 tab
            Method full = type.getDeclaredMethod("build", Map.class, view.getClass(), java.util.function.Consumer.class, actions);
            full.setAccessible(true);
            return (CoreMenu) full.invoke(null, glyphs, view, (java.util.function.Consumer<Object>) p -> { }, nothing);
        } catch (NoSuchMethodException plain) { }
        Method build = type.getDeclaredMethod("build", Map.class, view.getClass(), actions);
        build.setAccessible(true);
        return (CoreMenu) build.invoke(null, glyphs, view, Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{actions}, (p, m, a) -> null));
    }

    static void pet(Map<String, Glyph> glyphs, String out, boolean hotspots) throws Exception {
        for (var screen : petScreens(glyphs).entrySet()) {
            render(screen.getValue(), hotspots, new File(out + "-" + screen.getKey() + ".png"));
            System.out.println("wrote " + out + "-" + screen.getKey() + ".png (" + screen.getValue().getElements().size() + " elements)");
        }
    }

    /** The pet screens by picture name; the pets themselves are drawn by the text shader ({@code SmithyFxPreview wear} adds them). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Map<String, CoreMenu> petScreens(Map<String, Glyph> glyphs) throws Exception {
        Map<String, CoreMenu> out = new LinkedHashMap<>();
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
        List<Object> all = new ArrayList<>(List.of(artist, musician, shoveler));
        Object[][] others = {{"baby_polar_bear", "아기 북극곰", "언커먼", 0x55FF55}, {"baby_yeti", "아기 예티", "레어", 0x5599FF}, {"nm_raccoon", "너구리", "레전더리", 0xFFAA00},
                {"bs_cc_frost_footed_fox", "서리발 여우", "에픽", 0xAA55FF}, {"ice_knight", "얼음 기사", "미스틱", 0xFF55AA}};
        for (Object[] o : others) all.add(newPet.newInstance(o[0], "wolf_spawn_egg", Component.text((String) o[2], net.kyori.adventure.text.format.TextColor.color((int) o[3])), Component.text((String) o[1]), null,
                List.of(), false, ready, 0, common, 0, true, true, false, false, false));
        Object[][] frames = {
                {"summoned", all, artist}, {"waiting", all, musician}, {"recovering", all, shoveler}, {"raccoon", all, all.get(5)}, {"fox", all, all.get(6)},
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
        out.put("pickup", (CoreMenu) pBuild.invoke(null, glyphs, pv, false, List.of(), pNoop));
        Class<?> pCand = Class.forName("org.crebs.coreui.menu.kokonut.PetPickupMenu$Candidate");
        Constructor<?> newCand = pCand.getDeclaredConstructors()[0];
        newCand.setAccessible(true);
        List<Object> cands = new ArrayList<>();
        for (int k = 0; k < entries.size(); k++) cands.add(newCand.newInstance(entries.get(k), k % 3 == 0));
        out.put("picker", (CoreMenu) pBuild.invoke(null, glyphs, pv, true, cands, pNoop));
        for (Object[] f : frames) {
            out.put((String) f[0], (CoreMenu) build.invoke(null, glyphs, newView.newInstance(f[1], f[2], 0), noop));
        }
        // Every pet of the server on the stage, under the longest texts beside it.
        digit("");
        for (String id : DIGITS.keySet().stream().filter(id -> id.startsWith("pet/model/")).map(id -> id.substring(10)).sorted().toList()) {
            Object one = newPet.newInstance(id, "wolf_spawn_egg", Component.text("레전더리", net.kyori.adventure.text.format.TextColor.color(0xFFAA00)), Component.text("서리발 여우 대장"),
                    Component.text("코코넛 여우"), List.of(), false, dead, 12, mythic, 6, true, false, true, true, true);
            out.put("each-" + id, (CoreMenu) build.invoke(null, glyphs, newView.newInstance(List.of(one), one, 0), noop));
        }
        return out;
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
        for (String table : List.of("bundled-vanilla-items.yml", "bundled-vanilla-glyphs.yml", "bundled-smithy-glyphs.yml", "bundled-nexo-items.yml", "bundled-armor-items.yml", "bundled-dex-fish.yml")) {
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
            else if (key != null && line.trim().startsWith("offsets: ")) {
                int mask = 0;
                for (String n : line.replaceAll("[^0-9,]", "").split(",")) mask |= 1 << Integer.parseInt(n);
                MASKS.put(key, mask);
            } else if (key != null && line.trim().startsWith("ascent: ")) ASCENTS.put(key, Integer.parseInt(line.trim().substring(8)));
        }
    }

    /** bundled-glyphs.yml ascents (only placement of label art in NativeControls buttons depends on them). */
    static final Map<String, Integer> ASCENTS = new HashMap<>(), MASKS = new HashMap<>();

    /** Set while the shop is drawn: the pack gives goods on sale every offset. */
    static boolean onSale;

    /** Damage digits and pets as the pack build makes them from the server's files (DamageSkinGlyphs, PetGlyphs). */
    static final Map<String, BufferedImage> DIGITS = new HashMap<>();
    static final Map<String, Glyph> DIGIT_GLYPHS = new HashMap<>();

    static Glyph digit(String id) {
        try {
            if (DIGITS.isEmpty()) {
                for (String maker : List.of("DamageSkinGlyphs", "PetGlyphs")) {
                    Method collect = Class.forName("org.crebs.coreui.pack." + maker).getDeclaredMethod("collect", Path.class);
                    collect.setAccessible(true);
                    for (Object e : (List<?>) collect.invoke(null, Path.of(System.getProperty("plugins", "D:/egoverse/home1/plugins")))) {
                        int w = (int) read(e, "width"), h = (int) read(e, "height");
                        String name = (String) read(e, "id");
                        DIGITS.put(name, ImageIO.read(new java.io.ByteArrayInputStream((byte[]) read(e, "png"))));
                        DIGIT_GLYPHS.put(name, new Glyph(name, w, h, 8, w + 1, maker.startsWith("Pet") ? 1 : Glyph.ALL_OFFSETS));
                    }
                }
            }
            return DIGIT_GLYPHS.get(id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static Glyph glyph(String id) {
        if (id.startsWith("damage/") || id.startsWith("pet/")) return digit(id);
        if (id.startsWith("big/")) {  // products on sale and travel categories at 5 times the size (ResourcePackGenerator)
            return id.startsWith("big/null") || texturePath(id.substring(4)) == null ? null
                    : new Glyph(id, 80, 80, 8, 81, 1 << org.crebs.coreui.menu.shop.ShopMenu.PICTURE_Y % 9);
        }
        if (id.startsWith("item/")) {  // a bundled PNG (Nexo material icons, rendered 3D gear) wins over the vanilla icon
            if (Files.exists(RES.resolve("bundled-glyphs/" + id + ".png")) || VANILLA.containsKey(id)) return new Glyph(id, 16, 16, 8, 17, onSale ? Glyph.ALL_OFFSETS : 1 << 2);
            return null;
        }
        if (VANILLA.getOrDefault(id, "").startsWith("coreui:")) {  // the plugin's own pack art (dex/name/...), not square
            try {
                BufferedImage img = texture(id);
                return new Glyph(id, img.getWidth(), img.getHeight(), 8, img.getWidth() + 1);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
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
            return new Glyph(id, w, h, ASCENTS.getOrDefault(id, Math.min(8, h)), w + 1, MASKS.getOrDefault(id, Glyph.ALL_OFFSETS));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static Object texturePath(String id) {
        Path bundled = RES.resolve("bundled-glyphs/" + id + ".png");
        return VANILLA.containsKey(id) ? VANILLA.get(id) : Files.exists(bundled) ? bundled : null;
    }

    static BufferedImage texture(String id) throws Exception {
        if (id.startsWith("damage/") || id.startsWith("pet/")) return DIGITS.get(id);
        if (id.startsWith("big/")) return texture(id.substring(4));
        Path bundled = RES.resolve("bundled-glyphs/" + id + ".png");
        if (VANILLA.containsKey(id) && !(id.startsWith("item/") && Files.exists(bundled))) {
            String[] t = VANILLA.get(id).split(":", 2);
            if (t[0].equals("coreui")) return ImageIO.read(RES.resolve("resource-pack/assets/coreui/textures/" + t[1]).toFile());
            var entry = client.getEntry("assets/" + t[0] + "/textures/" + t[1]);
            if (entry == null) {  // Nexo item icons (bundled-nexo-items.yml) point at the Nexo pack, not the client
                Path nexo = Path.of(System.getProperty("nexoPack", "D:/egoverse/home1/plugins/Nexo/pack"), "assets", t[0], "textures", t[1]);
                if (!Files.exists(nexo)) nexo = Path.of("../Kokonut_Contents/nexo-pack/pack", "assets", t[0], "textures", t[1]);  // not deployed yet
                if (t[0].equals("kokonut_armor")) nexo = Path.of("D:/kokonut/resource/models", t[1].contains("backpack") ? "backpacks" : t[1].contains("winter") ? "winter_set" : t[1].contains("_hand") ? "mobvote/hands" : "mobvote", t[1].substring(t[1].lastIndexOf('/') + 1));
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

    /**
     * What the client would draw wrong: elements are painted by text line (9 px), so a field tile further down covers
     * whatever starts on an earlier line and reaches past the tile's top; text starting at y % 9 == 8 is clipped; a
     * glyph only exists at the text-line offsets of its font.
     */
    /** Texts and pictures standing where the dark backdrop fades out: it is a tenth darker 24 px further in, or 12 px up or down. */
    static void fade(CoreMenu m, String name) {
        int w = m.getWidth(), h = m.getHeight();
        double[] clear = new double[w * h];
        Arrays.fill(clear, 1);
        List<Object> backdrop = new ArrayList<>();
        try {
            for (var e : m.getElements()) {
                if (!(e instanceof GlyphElement ge) || !ge.glyph().id().matches("skin/(two|one|dex|tall|shop)_.*|menu/bar/shade_.*|smithy/hud/shade_.*|nickname/ui/panel_.*")) continue;
                backdrop.add(e);
                BufferedImage img = ImageIO.read(RES.resolve("bundled-glyphs/" + ge.glyph().id() + ".png").toFile());
                for (int y = 0; y < img.getHeight() && e.bounds().y() + y < h; y++) for (int x = 0; x < img.getWidth() && e.bounds().x() + x < w; x++)
                    clear[(e.bounds().y() + y) * w + e.bounds().x() + x] *= 1 - (img.getRGB(x, y) >>> 24) / 255.0;
            }
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        if (backdrop.isEmpty()) return;
        Map<String, Integer> found = new TreeMap<>();
        for (var e : m.getElements()) {
            if (backdrop.contains(e) || e instanceof HotspotElement) continue;
            var b = e.bounds();
            for (int x : new int[]{b.x(), Math.min(w, b.x() + b.width()) - 1}) for (int y : new int[]{b.y(), Math.min(h, b.y() + b.height()) - 1}) {
                double inside = Math.max(x >= w / 4 && x < w - w / 4 ? 0 : 1 - clear[y * w + x + 24 * Integer.signum(w / 2 - x)], 1 - clear[(y + 12 * Integer.signum(h / 2 - y)) * w + x]);
                String what = e instanceof GlyphElement ge ? ge.glyph().id() : e instanceof LabelElement le
                        ? "'" + PlainTextComponentSerializer.plainText().serialize(le.properties().label()) + "'" : e.id();
                if (1 - clear[y * w + x] < 0.9 * inside) found.merge(what, (int) ((1 - clear[y * w + x]) / inside * 100), Math::min);
            }
        }
        System.out.println("FADE " + name + ": " + (found.isEmpty() ? "clear" : found));
    }

    static void check(CoreMenu m, String name) {
        fade(m, name);
        List<GlyphElement> tiles = new ArrayList<>();
        for (var e : m.getElements())
            if (e instanceof GlyphElement ge && ge.glyph().id().matches("skin/(two|one|dex|tall|shop)_.*")) tiles.add(ge);
        if (tiles.isEmpty()) return;
        for (var e : m.getElements()) {
            if (e instanceof HotspotElement || tiles.contains(e)) continue;
            var b = e.bounds();
            String what = e instanceof GlyphElement ge ? ge.glyph().id() : e instanceof LabelElement le
                    ? "'" + PlainTextComponentSerializer.plainText().serialize(le.properties().label()) + "'" : e.toString();
            boolean big = e instanceof LabelElement le && org.crebs.coreui.menu.render.TextWidths.isBig(le.properties().label());
            int bottom = b.y() + (big ? 15 : b.height());
            if (e instanceof GlyphElement ge && ge.effect() != null) bottom -= ge.effect() >> 8 & 255;  // drawn that much higher
            for (var tile : tiles) {
                var t = tile.bounds();
                if (t.y() / 9 > b.y() / 9 && bottom > t.y() && b.x() < t.x() + t.width() && b.x() + b.width() > t.x())
                    System.out.println("SEAM " + name + ": " + what + " " + b);
            }
            if (e instanceof LabelElement && b.y() % 9 == 8) System.out.println("CLIPPED " + name + ": " + what + " " + b);
            if (e instanceof GlyphElement ge && !ge.glyph().supportsOffset(b.y() % 9))
                System.out.println("OFFSET " + name + ": " + what + " " + b);
            if (b.x() < 0 || b.x() + b.width() > m.getWidth()) System.out.println("OUTSIDE " + name + ": " + what + " " + b);
        }
    }

    static void render(CoreMenu m, boolean hotspots, File file) throws Exception {
        BufferedImage img = paint(m, hotspots, file.getName());
        file.getParentFile().mkdirs();
        ImageIO.write(img, "png", file);
    }

    /** A label's letters in their own colours, each where the client's advances put it. */
    static float drawRich(Graphics2D g, Component c, int inherited, boolean big, boolean bold, float x, int y) throws Exception {
        int color = c.color() == null ? inherited : c.color().value();
        big |= org.crebs.coreui.menu.render.TextWidths.isBig(c);
        var weight = c.decoration(net.kyori.adventure.text.format.TextDecoration.BOLD);
        if (weight != net.kyori.adventure.text.format.TextDecoration.State.NOT_SET) bold = weight == net.kyori.adventure.text.format.TextDecoration.State.TRUE;
        if (c instanceof net.kyori.adventure.text.TextComponent text && !text.content().isEmpty()) {
            Component own = Component.text(text.content()).decoration(net.kyori.adventure.text.format.TextDecoration.BOLD, bold);
            g.setColor(new Color(color));
            g.setFont(bold ? boldFont : font);
            var before = g.getTransform();
            if ((color & 0xFFFFF0) == 0xB4C0C0) {  // the light edge of a dark name, moved by the text shader (coreRim)
                int way = (color & 7) + ((color & 7) > 3 ? 1 : 0), reach = (color & 8) != 0 ? SCALE : Math.max(1, SCALE / 2);
                g.translate((way % 3 - 1) * reach, (way / 3 - 1) * reach);
            }
            if (big) {  // twice the size, the letters' top still at y
                g.setFont(g.getFont().deriveFont(15f * SCALE));
                g.drawString(text.content(), x * SCALE, (y + 13.5f) * SCALE);
            } else drawText(g, text.content(), Math.round(x * SCALE), y * SCALE);
            g.setTransform(before);
            g.setFont(font);
            x += org.crebs.coreui.menu.render.TextWidths.exactWidth(big ? org.crebs.coreui.menu.render.TextWidths.big(own) : own);
        }
        for (Component child : c.children()) x = drawRich(g, child, color, big, bold, x, y);
        return x;
    }

    /** The text line (9 px) the client paints {@code e} with. */
    static int line(MenuElement e) {
        return Math.floorDiv(e.bounds().y() + (e instanceof GlyphElement ge ? ge.glyph().ascent() - 8 : 0), 9);
    }

    /** What a page paints, in the client's order: by text line, on one line as built. */
    static List<MenuElement> clientOrder(CoreMenu m) {
        List<MenuElement> all = new ArrayList<>(m.getElements());
        all.removeIf(HotspotElement.class::isInstance);
        all.sort(Comparator.comparingInt(MenuPreview::line));
        return all;
    }

    /** Whether the text shader makes its own picture of {@code e}: only in SmithyFxPreview. */
    static boolean shaderDraws(MenuElement e) {
        return e instanceof GlyphElement ge && ge.effect() != null
                || e instanceof org.crebs.coreui.menu.element.PlayerHeadElement head && head.effect() != null;
    }

    /** Paints everything but what the shader draws itself. */
    static void paintAll(Graphics2D g, List<MenuElement> elements) throws Exception {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setFont(font);
        for (var e : elements) {
            if (shaderDraws(e)) continue;
            var b = e.bounds();
            if (e instanceof GlyphElement ge) {
                Glyph gl = ge.glyph();
                BufferedImage texture = ge.tint() == null ? texture(gl.id()) : tinted(texture(gl.id()), ge.tint().value());
                g.drawImage(texture, b.x() * SCALE, b.y() * SCALE, gl.width() * SCALE, gl.height() * SCALE, null);
            } else if (e instanceof LabelElement le) {
                drawRich(g, le.properties().label(), 0xFFFFFF, false, false, b.x(), b.y());
            } else if (e instanceof org.crebs.coreui.menu.element.PlayerHeadElement) {
                // The client draws the skin face; the preview shows the one of a default skin, another for every player.
                String[] skins = {"steve", "alex", "zuri", "sunny", "noor", "makena", "kai", "efe", "ari"};
                int skinIndex = 0;
                for (MenuElement other : elements) {
                    if (other == e) break;
                    if (other instanceof org.crebs.coreui.menu.element.PlayerHeadElement) skinIndex++;
                }
                BufferedImage skin = ImageIO.read(client.getInputStream(client.getEntry(
                        "assets/minecraft/textures/entity/player/wide/" + skins[skinIndex % skins.length] + ".png")));
                for (int layer : new int[]{8, 40})
                    g.drawImage(skin, b.x() * SCALE, b.y() * SCALE, (b.x() + 8) * SCALE, (b.y() + 8) * SCALE, layer, 8, layer + 8, 16, null);
            }
        }
    }

    static BufferedImage paint(CoreMenu m, boolean hotspots, String name) throws Exception {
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
        String backdrop = System.getProperty("backdrop");  // a picture of the game, for screens without a window
        if (backdrop != null) g.drawImage(ImageIO.read(new File(backdrop)), 0, 0, img.getWidth(), img.getHeight(), null);
        paintAll(g, clientOrder(m));
        if (nc != null) nativeControls(g, m, nc);
        check(m, name);
        if (hotspots) {
            g.setColor(new Color(255, 0, 0, 110));
            for (var h : m.getElements()) {
                if (!(h instanceof HotspotElement)) continue;
                var b = h.bounds();
                g.drawRect(b.x() * SCALE, b.y() * SCALE, b.width() * SCALE - 1, b.height() * SCALE - 1);
            }
        }
        g.dispose();
        return img;
    }

}
