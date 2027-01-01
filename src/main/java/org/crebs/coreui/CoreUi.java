package org.crebs.coreui;

import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.demo.DemoMenu;
import org.crebs.coreui.menu.style.ThemeColour;
import org.crebs.coreui.menu.element.DropdownElement;
import org.crebs.coreui.menu.listener.MenuListener;
import org.crebs.coreui.menu.render.MenuRenderer;
import org.crebs.coreui.menu.session.MenuSession;
import org.crebs.coreui.menu.session.MenuValues;
import java.util.*;
import org.crebs.coreui.glyph.GlyphManager;
import java.util.concurrent.CompletableFuture;
import java.nio.file.Path;

public final class CoreUi extends JavaPlugin {
    private final Map<UUID, MenuSession> sessions = new HashMap<>();
    /** Players whose menu expired; it may still be on their screen, a click on it closes it. */
    private final Set<UUID> expiredMenus = new HashSet<>();
    private final Map<UUID, ThemeColour> themes = new HashMap<>();
    private final Map<UUID, Map<String, MenuValues>> rememberedValues = new HashMap<>();
    private final MenuRenderer renderer = new MenuRenderer();
    private GlyphManager glyphs;
    private org.crebs.coreui.skin.SkinFaces skins;

    /** Players' faces from their skins, for menus that draw the face larger than the 8x8 head object. */
    public org.crebs.coreui.skin.SkinFaces getSkinFaces() {
        return Objects.requireNonNull(skins, "CoreUi is not enabled");
    }

    @Override public void onLoad() {
        try { LegacyPluginData.migrate(getDataFolder().toPath(), "CoreUi"); }
        catch (java.io.IOException failure) { throw new IllegalStateException("기존 CoreUi 설정·팩 데이터 이전 실패", failure); }
    }

    public GlyphManager getGlyphs() {
        return Objects.requireNonNull(glyphs, "CoreUi is not enabled");
    }

    public CompletableFuture<Path> reloadPack() {
        return getGlyphs().reload();
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        applyTextConfig();
        boolean betterHud = hookBetterHud();
        glyphs = new GlyphManager(getDataFolder().toPath(), getFile().toPath(), betterHud);
        org.crebs.coreui.menu.shop.ShopRegistry.load(this);  // before the pack: it draws the products large
        reloadPack().whenComplete((path, error) -> {
            if (error == null) {
                getLogger().info("Resource pack generated: " + path);
                getServer().getScheduler().runTask(this, () -> org.crebs.coreui.menu.emote.EmoteQuickAction.write(this));
            } else getLogger().log(java.util.logging.Level.SEVERE, "Resource pack generation failed", error);
        });
        // 감정표현 휠 칸 (DB) 과 G 키 휠 플레이어별 교체. 이미 접속 중인 플레이어(리로드)는 뒤에서 칸을 읽는다.
        org.crebs.coreui.menu.emote.EmoteSlots.enable(this);
        org.crebs.coreui.menu.emote.EmoteDialogSwap.enable(this);
        // 플레이어 설정 (메인 메뉴 → 설정) 과 인벤토리 판매가 로어 (패킷에만 붙임)
        org.crebs.coreui.menu.kokonut.PlayerSettings.enable(this);
        org.crebs.coreui.menu.kokonut.SellPriceLore.enable(this);
        for (Player online : getServer().getOnlinePlayers()) org.crebs.coreui.menu.emote.EmoteSlots.ensure(online.getUniqueId());
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);
        // 메뉴나 상자·제작대를 쓰는 사람 앞에 뜨는 홀로그램 (주변 사람에게만 보임)
        org.crebs.coreui.menu.hologram.UiHologram.enable(this);
        // 설정에서 끈 사람에게만 나비·비둘기를 숨기고 서 있는 NPC 를 움직이지 않게 한다
        org.crebs.coreui.menu.kokonut.CalmDecor.enable(this);
        // 판매 상자 (Nexo 블록 sell_box): 넣은 아이템이 5분 뒤 팔리고, 상자 위에 판매 대기 금액을 띄운다.
        org.crebs.coreui.menu.shipping.ShippingBins.enable(this);
        if (getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                org.crebs.coreui.menu.shipping.ShippingBins.payout(new org.crebs.coreui.menu.kokonut.ShippingPayout());
            } catch (LinkageError olderCore) {
                getLogger().warning("Kokonut-Core has no currency API; shipping bins stay closed");
            }
        }
        if (getServer().getPluginManager().isPluginEnabled("Nexo")) {
            try {
                org.crebs.coreui.menu.shipping.NexoShippingBins.register(this);
            } catch (LinkageError olderNexo) {
                getLogger().warning("Nexo API mismatch; shipping bins (sell_box) do not open");
            }
        }
        // 웨이스톤 (Nexo 가구 decor_waystone): 우클릭으로 활성화(본인에게만 룬이 보임), 활성화한 웨이스톤 사이 이동.
        org.crebs.coreui.menu.waystone.Waystones.enable(this);
        if (getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                org.crebs.coreui.menu.kokonut.WaystoneFares.registerVillages(this);
            } catch (LinkageError olderCore) {
                getLogger().warning("Kokonut-Core has no village API; village waystones are closed");
            }
        }
        if (getServer().getPluginManager().isPluginEnabled("Nexo")) {
            try {
                org.crebs.coreui.menu.waystone.NexoWaystones.register(this);
            } catch (LinkageError olderNexo) {
                getLogger().warning("Nexo API mismatch; waystones (decor_waystone) do not work");
            }
        }
        skins =new org.crebs.coreui.skin.SkinFaces(this);
        getServer().getPluginManager().registerEvents(skins, this);
        for (Player online : getServer().getOnlinePlayers()) skins.face(online);
        if (getServer().getPluginManager().isPluginEnabled("Kokonut-Mail")) {
            try {
                org.crebs.coreui.menu.kokonut.MailBridge.registerView(this);
                getLogger().info("Kokonut-Mail mailbox now opens as a CoreUi dialog");
            } catch (LinkageError olderMailPlugin) {
                getLogger().warning("Kokonut-Mail is too old for the dialog mailbox; it keeps its chest GUI");
            }
        }
        if (getServer().getPluginManager().isPluginEnabled(org.crebs.coreui.menu.kokonut.Pets.PLUGIN)) {
            try {
                org.crebs.coreui.menu.kokonut.Pets.register(this);
                getLogger().info("Kokonut_Pets /펫 now opens the CoreUi pet screen");
            } catch (LinkageError olderPetsPlugin) {
                getLogger().warning("MCPets has no Kokonut menu hook; /펫 keeps its chest GUI");
            }
        }
        if (getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                org.crebs.coreui.menu.kokonut.CoreViews.register(this);
                // 퀘스트 일지·의뢰 화면: Core 퀘스트(진행 저장·보상)로. 없으면 프로토타입 샘플.
                try {
                    org.crebs.coreui.menu.quest.QuestMenu.source(org.crebs.coreui.menu.kokonut.CoreQuestSource.create());
                } catch (LinkageError noQuests) {
                    getLogger().warning("Kokonut-Core has no quest API; the quest journal shows sample quests");
                }
                getLogger().info("Kokonut-Core /칭호 and Shift+F now open CoreUi screens (title screen, main menu)");
            } catch (LinkageError olderCore) {
                getLogger().warning("Kokonut-Core is too old for CoreUi title/main menu views; it keeps its chest GUIs");
            }
        }
        getLogger().info("CoreUI menus online");
        Objects.requireNonNull(getCommand("coreui")).setExecutor((sender, command, label, args) -> {
            if (args.length == 1 && (args[0].equalsIgnoreCase("sellore-debug") || args[0].equalsIgnoreCase("selllore-debug"))) {
                if (!(sender instanceof Player player) || !sender.hasPermission("coreui.reload")) {
                    Messages.send(sender, "플레이어(관리자)만 쓸 수 있습니다.");
                    return true;
                }
                boolean on = org.crebs.coreui.menu.kokonut.SellPriceLore.toggleDebug(player.getUniqueId());
                Messages.send(sender, on ? "판매가 로어 진단 로그를 켰습니다. 콘솔에 [판매가 진단] 줄이 남습니다." : "판매가 로어 진단 로그를 껐습니다.");
                return true;
            }
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                if (!sender.hasPermission("coreui.reload")) {
                    Messages.send(sender, "You do not have permission to reload CoreUi");
                    return true;
                }
                Messages.send(sender, "Rebuilding CoreUi resource pack...");
                applyTextConfig();
                org.crebs.coreui.menu.shop.ShopRegistry.load(this);
                org.crebs.coreui.menu.kokonut.SellPriceLore.refreshAll();
                reloadPack().whenComplete((path, error) -> {
                    if (!isEnabled()) return;
                    getServer().getScheduler().runTask(this, () -> {
                        if (error == null) Messages.send(sender, "Loaded " + glyphs.all().size() + " glyphs. Pack: " + path);
                        else {
                            Messages.send(sender, "Pack rebuild failed. Check the console for details");
                            getLogger().log(java.util.logging.Level.SEVERE, "Resource pack generation failed", error);
                        }
                    });
                });
                return true;
            }
            if (args.length >= 1 && args[0].equalsIgnoreCase("quest")) {
                // /coreui quest                     : quest journal (prototype, coreui.demo)
                // /coreui quest npc <giver> [player]: NPC quest offer screen, e.g. from a Citizens console command
                boolean npc = args.length >= 3 && args.length <= 4 && args[1].equalsIgnoreCase("npc");
                // /coreui quest <player>: 다른 플레이어의 퀘스트 일지 (콘솔, 퀘스트 NPC 대화의 "퀘스트 일지 보기")
                if (args.length == 2 && !args[1].equalsIgnoreCase("npc")) {
                    if (!sender.hasPermission("coreui.quest.others")) {
                        Messages.send(sender, "You do not have permission to open quest screens for other players");
                        return true;
                    }
                    Player other = org.crebs.coreui.menu.waystone.Waystones.findOnline(args[1]);
                    if (other == null) Messages.send(sender, "플레이어 '" + args[1] + "'이(가) 접속해 있지 않습니다.");
                    else if (!org.crebs.coreui.menu.quest.QuestMenu.open(this, other)) Messages.send(other, "퀘스트 화면을 아직 불러오지 못했습니다. 메인 메뉴에서 다시 열어 주십시오.");
                    return true;
                }
                if (args.length != 1 && !npc) {
                    Messages.send(sender, "Usage: /coreui quest | /coreui quest npc <" + String.join("|", org.crebs.coreui.menu.quest.QuestOfferMenu.givers()) + "> [player]");
                    return true;
                }
                Player target;
                if (npc && args.length == 4) {
                    if (!sender.hasPermission("coreui.quest.others")) {
                        Messages.send(sender, "You do not have permission to open quest screens for other players");
                        return true;
                    }
                    target = org.crebs.coreui.menu.waystone.Waystones.findOnline(args[3]);
                    if (target == null) {
                        Messages.send(sender, "플레이어 '" + args[3] + "'이(가) 접속해 있지 않습니다.");
                        return true;
                    }
                } else if (sender instanceof Player self) {
                    if (!sender.hasPermission("coreui.demo")) {
                        Messages.send(sender, "You do not have permission to open the quest prototype");
                        return true;
                    }
                    target = self;
                } else {
                    Messages.send(sender, "Usage from the console: /coreui quest npc <giver> <player>");
                    return true;
                }
                if (npc && !org.crebs.coreui.menu.quest.QuestOfferMenu.givers().contains(args[2])) {
                    Messages.send(sender, "NPC '" + args[2] + "'이(가) 없습니다: " + String.join(", ", org.crebs.coreui.menu.quest.QuestOfferMenu.givers()));
                    return true;
                }
                boolean opened = npc ? org.crebs.coreui.menu.quest.QuestOfferMenu.open(this, target, args[2])
                        : org.crebs.coreui.menu.quest.QuestMenu.open(this, target);
                if (!opened) Messages.send(sender, "퀘스트 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
                return true;
            }
            if (args.length == 1 && args[0].equalsIgnoreCase("gem")) {
                // /coreui gem : gem cutting (prototype, coreui.demo)
                if (!sender.hasPermission("coreui.demo")) {
                    Messages.send(sender, "You do not have permission to open the gem cutting prototype");
                    return true;
                }
                if (!(sender instanceof Player self)) {
                    Messages.send(sender, "Open the gem cutting prototype in-game: /coreui gem");
                    return true;
                }
                if (!org.crebs.coreui.menu.gem.GemMenu.open(this, self)) {
                    Messages.send(sender, "보석 세공 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
                }
                return true;
            }
            if (args.length >= 1 && args.length <= 2 && args[0].equalsIgnoreCase("smithy")) {
                // /coreui smithy          : blacksmith (tool upgrade, breakthrough, 마력 핵), coreui.demo for now
                // /coreui smithy <player> : open it for someone else; the blacksmith NPC runs this from the console
                //                           (coreui.smithy.others)
                Player target;
                if (args.length == 2) {
                    if (!sender.hasPermission("coreui.smithy.others")) {
                        Messages.send(sender, "You do not have permission to open the blacksmith for other players");
                        return true;
                    }
                    target = org.crebs.coreui.menu.waystone.Waystones.findOnline(args[1]);
                    if (target == null) {
                        Messages.send(sender, "플레이어 '" + args[1] + "'이(가) 접속해 있지 않습니다.");
                        return true;
                    }
                } else if (sender instanceof Player self) {
                    if (!sender.hasPermission("coreui.demo")) {
                        Messages.send(sender, "You do not have permission to open the blacksmith");
                        return true;
                    }
                    target = self;
                } else {
                    Messages.send(sender, "Usage from the console: /coreui smithy <player>");
                    return true;
                }
                if (!getServer().getPluginManager().isPluginEnabled("Kokonut-Core")
                        || !getServer().getPluginManager().isPluginEnabled("Kokonut-Enchants")) {
                    Messages.send(sender, "대장간은 Kokonut-Core와 Kokonut-Enchants가 켜져 있어야 열립니다.");
                    return true;
                }
                if (!org.crebs.coreui.menu.smithy.SmithyMenu.open(this, target)) {
                    Messages.send(sender, "대장간 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
                }
                return true;
            }
            if (args.length >= 1 && args.length <= 2 && args[0].equalsIgnoreCase("furniture")) {
                // /coreui furniture          : furniture workbench (prototype, coreui.demo)
                // /coreui furniture <player> : open it for someone else; the Nexo furniture tmf_worktable runs this
                //                              from the console when it is right-clicked (coreui.furniture.others)
                Player target;
                if (args.length == 2) {
                    if (!sender.hasPermission("coreui.furniture.others")) {
                        Messages.send(sender, "You do not have permission to open the furniture workbench for other players");
                        return true;
                    }
                    target = org.crebs.coreui.menu.waystone.Waystones.findOnline(args[1]);
                    if (target == null) {
                        Messages.send(sender, "플레이어 '" + args[1] + "'이(가) 접속해 있지 않습니다.");
                        return true;
                    }
                } else if (sender instanceof Player self) {
                    if (!sender.hasPermission("coreui.demo")) {
                        Messages.send(sender, "You do not have permission to open the furniture workbench prototype");
                        return true;
                    }
                    target = self;
                } else {
                    Messages.send(sender, "Usage from the console: /coreui furniture <player>");
                    return true;
                }
                if (!org.crebs.coreui.menu.furniture.FurnitureMenu.open(this, target)) {
                    Messages.send(sender, "가구 제작대 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
                }
                return true;
            }
            if (args.length >= 1 && args.length <= 3 && args[0].equalsIgnoreCase("trade")) {
                // /coreui trade [list|reroll|upgrade]          : trade screens (coreui.demo)
                // /coreui trade <list|reroll|upgrade> <player> : for someone else; the trade NPC runs this from the console
                //                                                (coreui.trade.others)
                var page = args.length == 1 ? org.crebs.coreui.menu.trade.TradeMenu.Page.LIST : org.crebs.coreui.menu.trade.TradeMenu.Page.of(args[1]);
                Player target;
                if (page == null || args.length < 3 && !(sender instanceof Player)) {
                    Messages.send(sender, "Usage: /coreui trade <list|reroll|upgrade> [player]");
                    return true;
                }
                if (args.length == 3) {
                    if (!sender.hasPermission("coreui.trade.others")) {
                        Messages.send(sender, "You do not have permission to open the trade screens for other players");
                        return true;
                    }
                    target = org.crebs.coreui.menu.waystone.Waystones.findOnline(args[2]);
                    if (target == null) {
                        Messages.send(sender, "플레이어 '" + args[2] + "'이(가) 접속해 있지 않습니다.");
                        return true;
                    }
                } else {
                    if (!sender.hasPermission("coreui.demo")) {
                        Messages.send(sender, "You do not have permission to open the trade prototype");
                        return true;
                    }
                    target = (Player) sender;
                }
                if (!org.crebs.coreui.menu.trade.TradeMenu.open(this, target, page)) {
                    Messages.send(sender, "무역 화면 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
                }
                return true;
            }
            if (args.length == 1 && args[0].equalsIgnoreCase("travel")) {
                // /coreui travel : server travel screen (coreui.demo until it is opened to everyone)
                if (!sender.hasPermission("coreui.demo")) {
                    Messages.send(sender, "You do not have permission to open the travel prototype");
                    return true;
                }
                if (!(sender instanceof Player self)) {
                    Messages.send(sender, "Open the travel prototype in-game: /coreui travel");
                    return true;
                }
                if (!org.crebs.coreui.menu.travel.TravelMenu.open(this, self)) {
                    Messages.send(sender, "이동 화면 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
                }
                return true;
            }
            if (args.length == 1 && args[0].equalsIgnoreCase("skill")) {
                // /coreui skill : 숙련도 (coreui.demo)
                if (!sender.hasPermission("coreui.demo")) {
                    Messages.send(sender, "You do not have permission to open the skill prototype");
                    return true;
                }
                if (!(sender instanceof Player self)) {
                    Messages.send(sender, "Open the skill prototype in-game: /coreui skill");
                    return true;
                }
                if (!getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
                    Messages.send(sender, "Kokonut-Core가 켜져 있지 않아 숙련도를 볼 수 없습니다.");
                    return true;
                }
                if (!org.crebs.coreui.menu.skill.SkillMenu.open(this, self)) {
                    Messages.send(sender, "숙련도 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
                }
                return true;
            }
            if (args.length >= 1 && args.length <= 3 && args[0].equalsIgnoreCase("shop")) {
                // /coreui shop <id>            : open a shop for yourself (coreui.shop)
                // /coreui shop <id> <player>   : open it for someone else, e.g. a Citizens NPC console command (coreui.shop.others)
                if (args.length == 1) {
                    Messages.send(sender, "Usage: /coreui shop <id> [player] · shops: " + String.join(", ", org.crebs.coreui.menu.shop.ShopRegistry.ids()));
                    return true;
                }
                var shop = org.crebs.coreui.menu.shop.ShopRegistry.get(args[1]).orElse(null);
                if (org.crebs.coreui.menu.shop.ShopRegistry.isPriceList(args[1])) {
                    Messages.send(sender, "'" + args[1] + "'은(는) 상점이 아니라 판매 상자 시세표입니다. 판매는 판매 상자로만 할 수 있습니다.");
                    return true;
                }
                if (shop == null) {
                    Messages.send(sender, "상점 '" + args[1] + "'이(가) shops.yml에 없습니다.");
                    return true;
                }
                Player target;
                if (args.length == 3) {
                    if (!sender.hasPermission("coreui.shop.others")) {
                        Messages.send(sender, "You do not have permission to open shops for other players");
                        return true;
                    }
                    target = org.crebs.coreui.menu.waystone.Waystones.findOnline(args[2]);
                    if (target == null) {
                        Messages.send(sender, "플레이어 '" + args[2] + "'이(가) 접속해 있지 않습니다.");
                        return true;
                    }
                } else if (sender instanceof Player self) {
                    if (!sender.hasPermission("coreui.shop")) {
                        Messages.send(sender, "You do not have permission to open shops");
                        return true;
                    }
                    target = self;
                } else {
                    Messages.send(sender, "Usage from the console: /coreui shop <id> <player>");
                    return true;
                }
                if (!org.crebs.coreui.menu.shop.ShopMenu.open(this, target, shop)) {
                    Messages.send(sender, "상점 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
                }
                return true;
            }
            if (args.length == 0 || args[0].equalsIgnoreCase("demo")) {
                if (!sender.hasPermission("coreui.demo")) {
                    Messages.send(sender, "You do not have permission to open the CoreUi demo");
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    Messages.send(sender, "Open the demo in-game: /coreui demo [light|dark]");
                    return true;
                }
                if (args.length > 2 || args.length == 2
                        && !args[1].equalsIgnoreCase("light") && !args[1].equalsIgnoreCase("dark")) {
                    Messages.send(sender, "Usage: /coreui demo [light|dark]");
                    return true;
                }
                var example = glyphs.all().get("example-arrow");
                if (example == null) {
                    Messages.send(sender, "Demo resources are not ready. Wait for pack generation or run /coreui reload");
                    return true;
                }
                ThemeColour theme = args.length == 2 && args[1].equalsIgnoreCase("light")
                        ? ThemeColour.LIGHT : ThemeColour.DARK;
                open(player, DemoMenu.create(example, theme, this::close, this::setTheme));
                Messages.send(sender, "CoreUi demo opened. Apply plugins/CoreUi/Pack/CoreUi.zip to your client resource packs");
                return true;
            }
            Messages.send(sender, "Usage: /coreui demo [light|dark] | /coreui quest [npc <giver> [player]] | /coreui skill | /coreui gem | /coreui travel | /coreui furniture [player] | /coreui smithy [player] | /coreui trade [list|reroll|upgrade] [player] | /coreui shop <id> [player] | /coreui reload");
            return true;
        });
        Objects.requireNonNull(getCommand("coreui")).setTabCompleter((sender, command, label, args) -> {
            if (args.length == 1) {
                List<String> suggestions = new ArrayList<>();
                if (sender.hasPermission("coreui.demo")) { suggestions.add("demo"); suggestions.add("quest"); suggestions.add("skill"); suggestions.add("gem"); suggestions.add("travel"); }
                if (sender.hasPermission("coreui.demo") || sender.hasPermission("coreui.furniture.others")) suggestions.add("furniture");
                if (sender.hasPermission("coreui.demo") || sender.hasPermission("coreui.smithy.others")) suggestions.add("smithy");
                if (sender.hasPermission("coreui.demo") || sender.hasPermission("coreui.trade.others")) suggestions.add("trade");
                if (sender.hasPermission("coreui.shop") || sender.hasPermission("coreui.shop.others")) suggestions.add("shop");
                if (sender.hasPermission("coreui.reload")) { suggestions.add("reload"); suggestions.add("sellore-debug"); }
                return suggestions.stream().filter(value -> value.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("quest")) {
                return List.of("npc").stream().filter(value -> value.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("quest") && args[1].equalsIgnoreCase("npc")) {
                return org.crebs.coreui.menu.quest.QuestOfferMenu.givers().stream()
                        .filter(value -> value.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("shop") && sender.hasPermission("coreui.shop")) {
                return org.crebs.coreui.menu.shop.ShopRegistry.ids().stream()
                        .filter(value -> value.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("trade") && sender.hasPermission("coreui.demo")) {
                return java.util.Arrays.stream(org.crebs.coreui.menu.trade.TradeMenu.Page.values()).map(org.crebs.coreui.menu.trade.TradeMenu.Page::word)
                        .filter(value -> value.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("demo") && sender.hasPermission("coreui.demo")) {
                return List.of("light", "dark").stream()
                        .filter(value -> value.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            }
            return List.of();
        });
        Objects.requireNonNull(getCommand("메인메뉴")).setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                Messages.send(sender, "플레이어만 사용할 수 있습니다.");
                return true;
            }
            if (!org.crebs.coreui.menu.kokonut.MainMenu.open(this, player)) {
                Messages.send(sender, "메뉴 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
            }
            return true;
        });
        Objects.requireNonNull(getCommand("감정표현")).setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                Messages.send(sender, "플레이어만 사용할 수 있습니다.");
                return true;
            }
            if (args.length >= 1 && args[0].equals("편집")) {
                org.crebs.coreui.menu.emote.EmoteEditMenu.open(this, player, 0);
                return true;
            }
            if (!org.crebs.coreui.menu.emote.EmoteMenu.open(this, player)) {
                Messages.send(sender, "감정표현 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
            }
            return true;
        });
        Objects.requireNonNull(getCommand("도감")).setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                Messages.send(sender, "플레이어만 사용할 수 있습니다.");
                return true;
            }
            if (!org.crebs.coreui.menu.dex.ItemDexMenu.open(this, player)) {
                Messages.send(sender, "도감 이미지를 아직 불러오지 못했습니다. 잠시 후 다시 시도하거나 /coreui reload 하십시오.");
            }
            return true;
        });
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (UUID id : new ArrayList<>(sessions.keySet())) {
                MenuSession session = sessions.get(id);
                if (session != null && session.expired()) {
                    // Forget the menu only. Escape does not tell the server, so by now the player may have another
                    // dialog open (fishing macro check, NPC talk) that must stay; a click on a stale menu closes it.
                    Player player = Bukkit.getPlayer(id);
                    if (player != null) {
                        removeSession(player);
                        expiredMenus.add(id);
                    } else {
                        remember(id);
                        sessions.remove(id);
                    }
                }
            }
        }, 200L, 200L);
    }

    /** Reads which ASCII characters use the vanilla label font. */
    private void applyTextConfig() {
        reloadConfig();
        String chars = getConfig().getString("text.vanilla-chars", org.crebs.coreui.menu.render.TextWidths.DEFAULT_VANILLA_CHARS);
        try {
            org.crebs.coreui.menu.render.TextWidths.configure(chars);
        } catch (IllegalArgumentException exception) {
            getLogger().warning(exception.getMessage() + " - using the default character set");
            org.crebs.coreui.menu.render.TextWidths.configure(org.crebs.coreui.menu.render.TextWidths.DEFAULT_VANILLA_CHARS);
        }
    }

    /** Injects CoreUi's GUI text-shader logic into BetterHud's generated shader when BetterHud is installed. */
    private boolean hookBetterHud() {
        for (String name : List.of("Kokonut_HUD", "BetterHud")) {
            if (!getServer().getPluginManager().isPluginEnabled(name)) continue;
            try {
                org.crebs.coreui.pack.BetterHudShaderHook.register();
                getLogger().info("Injected CoreUi shaders into " + name + "; the 26.3 text shader is left out of CoreUi.zip");
                return true;
            } catch (LinkageError | RuntimeException exception) {
                getLogger().log(java.util.logging.Level.WARNING, "Could not hook " + name + " shaders", exception);
            }
        }
        return false;
    }

    public void open(Player player, CoreMenu menu) {
        org.crebs.coreui.menu.kokonut.MailRequests.invalidate(player);
        requireMainThread();
        remember(player.getUniqueId());
        MenuValues saved = menu.remembersValues() ? rememberedValues.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(menu.getId(), MenuValues.EMPTY) : MenuValues.EMPTY;
        MenuSession session = new MenuSession(menu, saved);
        sessions.put(player.getUniqueId(), session);
        expiredMenus.remove(player.getUniqueId());
        draw(player, session);
    }

    public Optional<MenuSession> getSession(Player player) {
        requireMainThread();
        return Optional.ofNullable(sessions.get(player.getUniqueId()));
    }

    public void refresh(Player player) {
        requireMainThread();
        MenuSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        session.touch();
        draw(player, session);
    }

    private void draw(Player player, MenuSession session) {
        boolean screenWarning = org.crebs.coreui.menu.kokonut.PlayerSettings.on(player.getUniqueId(),
                org.crebs.coreui.menu.kokonut.PlayerSettings.Setting.SCREEN_WARNING);
        player.showDialog(renderer.render(session, player.getWorld().getGameTime(), screenWarning));
        org.crebs.coreui.menu.hologram.UiHologram.menu(player, session.getMenu().getId());
    }

    public void navigate(Player player, String page) {
        requireMainThread();
        MenuSession session = sessions.get(player.getUniqueId());
        if (session != null) {
            session.navigate(page);
            refresh(player);
        }
    }

    public void focus(Player player, String elementId) {
        requireMainThread();
        MenuSession session = sessions.get(player.getUniqueId());
        if (session != null) {
            session.focus(elementId);
            refresh(player);
        }
    }

    public ThemeColour getTheme(Player player) {
        return themes.getOrDefault(player.getUniqueId(), ThemeColour.LIGHT);
    }

    public void setTheme(Player player, ThemeColour theme) {
        requireMainThread();
        themes.put(player.getUniqueId(), Objects.requireNonNull(theme));
        MenuSession session = sessions.get(player.getUniqueId());
        if (session != null) {
            session.setTheme(theme);
        }
    }

    public void close(Player player) {
        org.crebs.coreui.menu.kokonut.MailRequests.invalidate(player);
        requireMainThread();
        removeSession(player);
        player.closeDialog();
        org.crebs.coreui.menu.hologram.UiHologram.menuClosed(player);
    }

    public void removeSession(Player player) {
        org.crebs.coreui.menu.kokonut.MailRequests.invalidate(player);
        requireMainThread();
        remember(player.getUniqueId());
        sessions.remove(player.getUniqueId());
        expiredMenus.remove(player.getUniqueId());
    }

    private void remember(UUID playerId) {
        MenuSession session = sessions.get(playerId);
        if (session != null && session.getMenu().remembersValues()) {
            rememberedValues.computeIfAbsent(playerId, ignored -> new HashMap<>())
                    .put(session.getMenu().getId(), session.snapshot());
        }
    }

    public void handleClick(Player player, Key key) {
        requireMainThread();
        if (key.value().startsWith(org.crebs.coreui.menu.emote.EmoteMenu.QUICK_PREFIX)) {
            // The G-key emote wheel is a dialog saved in a datapack: its clicks have fixed keys, no session
            org.crebs.coreui.menu.emote.EmoteMenu.quickClick(this, player, key);
            return;
        }
        MenuSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            // Only for an expired menu: a late second click after a normal close must not close the next dialog.
            if (expiredMenus.remove(player.getUniqueId())) player.closeDialog();
            return;
        }
        if (session.expired() || key.equals(MenuRenderer.CLOSE)) {
            close(player);
            return;
        }
        if (!session.getPressedId().isEmpty()) {
            return;
        }
        session.renderTick(player.getWorld().getGameTime());
        MenuSession.Interaction interaction = session.consumeClick(key);
        if (interaction == null) {
            return;
        }
        session.press(interaction.elementId(), interaction.part());
        point(player, session.getMenu(), interaction.elementId());
        if (session.getMenu().getElements().stream().anyMatch(element ->
                element.id().equals(interaction.elementId()) && (element instanceof DropdownElement || element instanceof org.crebs.coreui.menu.element.HotspotElement))) {
            release(player, session, interaction);
            return;
        }
        refresh(player);
        getServer().getScheduler().runTaskLater(this, () -> release(player, session, interaction), 2L);
    }

    /** 앞에 뜬 홀로그램에서 누른 자리를 손으로 짚는다. */
    private static void point(Player player, CoreMenu menu, String elementId) {
        for (var element : menu.getElements()) {
            if (!element.id().equals(elementId)) continue;
            var b = element.bounds();
            org.crebs.coreui.menu.hologram.UiHologram.menuClick(player, menu.getId(),
                    org.crebs.coreui.menu.kokonut.MainMenu.buttonAt(menu, b),
                    (b.x() + b.width() / 2f) / menu.getWidth(), (b.y() + b.height() / 2f) / menu.getHeight());
            return;
        }
    }

    private void release(Player player, MenuSession session, MenuSession.Interaction interaction) {
        if (sessions.get(player.getUniqueId()) != session || !player.isOnline()) {
            return;
        }
        if (!session.getPressedId().equals(interaction.elementId())) {
            return;
        }
        session.release();
        try {
            session.renderTick(player.getWorld().getGameTime());
            // Every menu control (buttons, tabs, hotspots) clicks audibly, only for the player who pressed it.
            player.playSound(player, org.bukkit.Sound.UI_BUTTON_CLICK, org.bukkit.SoundCategory.MASTER, 0.4f, 1f);
            interaction.callback().accept(player);
            if (sessions.get(player.getUniqueId()) == session && player.isOnline()) {
                refresh(player);
            }
        } catch (RuntimeException exception) {
            getLogger().log(java.util.logging.Level.SEVERE, "Menu click failed: " + interaction.elementId(), exception);
            if (sessions.get(player.getUniqueId()) == session) {
                close(player);
            }
        }
    }

    private void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("CoreUI requires the server thread");
        }
    }

    @Override
    public void onDisable() {
        // 결제만 되고 물건을 못 준 건을 돌려준다. Core 는 이 플러그인보다 나중에 꺼진다.
        if (getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            try {
                org.crebs.coreui.menu.kokonut.ShopTrades.disable(this);
            } catch (LinkageError olderCore) {
                // nothing was ever bought
            }
        }
        org.crebs.coreui.menu.kokonut.CalmDecor.disable();
        org.crebs.coreui.menu.shipping.ShippingBins.disable();
        if (getServer().getPluginManager().isPluginEnabled("Nexo")) {
            try {
                org.crebs.coreui.menu.waystone.NexoWaystones.unregister(this);
            } catch (LinkageError olderNexo) {
                // never registered
            }
        }
        org.crebs.coreui.menu.waystone.Waystones.disable();
        org.crebs.coreui.menu.emote.EmoteDialogSwap.disable();
        org.crebs.coreui.menu.emote.EmoteSlots.disable();
        org.crebs.coreui.menu.kokonut.SellPriceLore.disable();
        org.crebs.coreui.menu.kokonut.PlayerSettings.disable();
        if (getServer().getPluginManager().isPluginEnabled(org.crebs.coreui.menu.kokonut.Pets.PLUGIN)) {
            try {
                org.crebs.coreui.menu.kokonut.Pets.unregister();
            } catch (LinkageError olderPetsPlugin) {
                // never registered
            }
        }
        org.crebs.coreui.menu.hologram.UiHologram.disable();
        for (UUID id : new ArrayList<>(sessions.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                close(player);
            }
        }
        sessions.clear();
        rememberedValues.clear();
        themes.clear();
    }
}
