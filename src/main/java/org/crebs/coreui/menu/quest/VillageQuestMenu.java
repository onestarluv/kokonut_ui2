package org.crebs.coreui.menu.quest;

import kr.gomsv.kokonutCore.api.village.VillageQuestService;
import kr.gomsv.kokonutCore.api.village.VillageQuestService.Board;
import kr.gomsv.kokonutCore.api.village.VillageQuestService.Entry;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * 마을 tab of the journal: the village's three quests of the week, handed in together. Left page: the quests in progress
 * or done; right page: one quest's goals with a 납품 button each, and the reward. 납품 takes what the player carries, up
 * to what is still missing.
 */
final class VillageQuestMenu {
    static final String ID = "kokonut-village-quest";
    /** Goal rows; icons must sit at y % 9 == 2 and nothing may cross y 153, where the frame's lower half starts. */
    private static final int[] GOAL_Y = {99, 126, 153, 180};
    private static final Set<UUID> IN_FLIGHT = new HashSet<>();

    /** {@code done}: the 완료 filter; {@code selected}: a quest id, null for the first shown. */
    record State(boolean done, String selected) {
        static final State START = new State(false, null);
    }

    /** Whether the 납품 buttons work: {@code PENDING} while an earlier donation is not settled, {@code OFF} by config. */
    enum Donations { ON, PENDING, OFF }

    interface Actions {
        void go(Player p, State next);
        void donate(Player p, State now, String quest, int goal);
        void personal(Player p);
        void close(Player p);
    }

    private VillageQuestMenu() { }

    private static VillageQuestService service(CoreUi ui) {
        return ui.getServer().getServicesManager().load(VillageQuestService.class);
    }

    static void open(CoreUi ui, Player player) {
        open(ui, player, State.START);
    }

    private static void open(CoreUi ui, Player player, State state) {
        try {
            VillageQuestService service = service(ui);
            if (service == null) {
                QuestMenu.feedback(player, "마을 퀘스트를 지원하는 코어가 필요합니다.", false);
                return;
            }
            show(ui, player, null, "불러오는 중…", state);
            var request = ui.getSession(player).orElseThrow();
            service.overview(player.getUniqueId()).whenComplete((board, error) ->
                    onMain(ui, () -> {
                        if (!player.isOnline() || ui.getSession(player).orElse(null) != request) return;
                        if (error != null) show(ui, player, null, "마을 기록을 불러오지 못했습니다.", state);
                        else show(ui, player, board.orElse(null), "가입한 마을이 없습니다.", state);
                    }));
            settle(ui, player, service);
        } catch (LinkageError olderCore) {
            QuestMenu.feedback(player, "마을 퀘스트를 지원하는 코어가 필요합니다.", false);
        }
    }

    private static boolean enabled(CoreUi ui) {
        return ui.getConfig().getBoolean("village-quest.inventory-donations", false);
    }

    private static void show(CoreUi ui, Player player, Board board, String empty, State state) {
        Donations donations = !enabled(ui) ? Donations.OFF : claim(ui, player) != null ? Donations.PENDING : Donations.ON;
        ui.open(player, build(ui.getGlyphs().all(), board, empty, state, donations, new Actions() {
            public void go(Player p, State next) { show(ui, p, board, empty, next); }
            public void donate(Player p, State now, String quest, int goal) { VillageQuestMenu.donate(ui, p, board, now, quest, goal); }
            public void personal(Player p) { QuestMenu.show(ui, p, QuestMenu.State.START); }
            public void close(Player p) { ui.close(p); }
        }));
    }

    static CoreMenu build(Map<String, Glyph> glyphs, Board board, String empty, State state, Donations donations, Actions act) {
        var book = new BookCanvas(glyphs, ID, "퀘스트");
        book.b.noHoverFrame();
        QuestMenu.tabs(book, true, act::personal, null, act::close);
        List<Entry> all = board == null ? List.of() : board.quests();
        int finished = (int) all.stream().filter(Entry::completed).count(), going = all.size() - finished;
        QuestMenu.header(book, "마을 퀘스트", "진행 " + going + " · 완료 " + finished, List.of("진행 중 " + going, "완료 " + finished),
                state.done() ? 1 : 0, DIM, (p, i) -> act.go(p, new State(i == 1, null)));
        QuestMenu.frames(book);
        List<Entry> shown = all.stream().filter(e -> e.completed() == state.done()).toList();
        if (shown.isEmpty()) {
            book.centered(board == null ? empty : state.done() ? "완료한 마을 퀘스트가 없습니다" : "진행 중인 마을 퀘스트가 없습니다", LEFT, PAGE, 130, DIM);
            return book.build();
        }
        Entry selected = shown.stream().filter(e -> e.quest().id().equals(state.selected())).findFirst().orElse(shown.getFirst());
        LocalDate end = board.week().plusWeeks(1);
        QuestMenu.group(book, 73, "이번 주 공동 퀘스트", shown.size(), end.getMonthValue() + "월 " + end.getDayOfMonth() + "일 06:00까지");
        for (int i = 0; i < shown.size(); i++) {
            Entry entry = shown.get(i);
            int y = 89 + i * 16;
            QuestMenu.row(book, y, entry.completed() ? "done" : "active", (i + 1) + ". " + entry.quest().title(),
                    entry.completed() ? "완료" : filled(board, entry) + " / " + total(board, entry), entry.completed() ? GREEN : DIM, entry == selected);
            book.click(LEFT + 3, y, PAGE - 6, 14, p -> act.go(p, new State(state.done(), entry.quest().id())), null);
        }

        var quest = selected.quest();
        boolean completed = selected.completed();
        int in = QuestMenu.IN, right = in + QuestMenu.INNER, reached = 0;
        for (int i = 0; i < quest.goals().size(); i++) if (selected.counts().get(i) >= board.required(quest.goals().get(i))) reached++;
        QuestMenu.summary(book, completed ? "done" : "active", (completed ? "완료" : "진행 중") + " · " + quest.difficulty().label(),
                "목표 " + reached + "/" + quest.goals().size(), quest.title(), filled(board, selected), total(board, selected));
        for (int i = 0; i < quest.goals().size(); i++) {
            var goal = quest.goals().get(i);
            int need = board.required(goal), count = Math.min(selected.counts().get(i), need), y = GOAL_Y[i], index = i;
            boolean done = count >= need, open = !done && donations == Donations.ON;
            String progress = count + " / " + need;
            book.image(done ? "dex/ui/slot_selected" : "dex/ui/slot_normal", in, y);
            book.image(icon(glyphs, goal.icon()), in + 2, y + 2);
            book.right(progress, in + 125, y + 1, done ? GREEN : DIM);
            book.fitted(goal.label(), in + 25, y + 1, 96 - book.width(progress), done ? GREEN : INK);
            book.bar(in + 25, y + 12, count / (double) need);
            book.button(open ? "green" : "off", 46, done ? "완료" : "납품", right - 46, y, open ? INK : DIM,
                    open ? p -> act.donate(p, state, quest.id(), index) : null);
        }
        book.image("quest/ui/rule_188", in, 205);
        book.text("보상", in, 211, DIM);
        if (completed) book.right("받음", right, 211, GREEN);
        book.text("마을 경험치 +" + NUMBER.format(board.rewardExperience()), in, 225, GREEN);
        book.text("마을 기금 +" + NUMBER.format(board.silver(quest)) + " 실버", in, 237, GREEN);
        if (donations == Donations.PENDING) book.centered("처리 대기 중 · 다시 열어 확인", RIGHT, PAGE, BUTTON_Y + 6, DIM);
        else if (donations == Donations.OFF && !completed) book.centered("지금은 납품할 수 없습니다", RIGHT, PAGE, BUTTON_Y + 6, DIM);
        return book.build();
    }

    /** A vanilla item, a Nexo item, or a picture made for this screen. */
    static String icon(Map<String, Glyph> glyphs, String name) {
        for (String group : List.of("item/", "nexo/", "quest/icon/")) if (glyphs.containsKey(group + name)) return group + name;
        return "menu/ui/unknown_item";
    }

    private static int filled(Board board, Entry entry) {
        int sum = 0;
        for (int i = 0; i < entry.quest().goals().size(); i++) sum += Math.min(entry.counts().get(i), board.required(entry.quest().goals().get(i)));
        return sum;
    }

    private static int total(Board board, Entry entry) {
        return entry.quest().goals().stream().mapToInt(board::required).sum();
    }

    // Store the escrow receipt with the player's own data. Never re-award an uncertain request with a new UUID.

    /** A donation on its way: the items left the inventory and wait in the player's own data until the village's answer. */
    record Claim(UUID request, long village, LocalDate week, String quest, int goal, int count) {
        String encode() { return request + ";" + village + ";" + week + ";" + quest + ";" + goal + ";" + count; }

        static Claim decode(String raw) {
            String[] parts = raw.split(";", -1);
            return new Claim(UUID.fromString(parts[0]), Long.parseLong(parts[1]), LocalDate.parse(parts[2]), parts[3],
                    Integer.parseInt(parts[4]), Integer.parseInt(parts[5]));
        }
    }

    private static NamespacedKey key(CoreUi ui) { return new NamespacedKey(ui, "village_quest_claim"); }
    private static NamespacedKey itemsKey(CoreUi ui) { return new NamespacedKey(ui, "village_quest_items"); }
    /** "request;village;item;count" of the one-quest version, which was never switched on. */
    private static NamespacedKey oldKey(CoreUi ui) { return new NamespacedKey(ui, "village_quest_escrow"); }

    private static Claim claim(CoreUi ui, Player player) {
        String raw = player.getPersistentDataContainer().get(key(ui), PersistentDataType.STRING);
        return raw == null ? null : Claim.decode(raw);
    }

    private static void donate(CoreUi ui, Player player, Board board, State state, String questId, int index) {
        var service = service(ui);
        if (!enabled(ui) || service == null || claim(ui, player) != null) return;
        var entry = board.quests().stream().filter(e -> e.quest().id().equals(questId)).findFirst().orElse(null);
        if (entry == null || entry.completed()) return;
        var goal = entry.quest().goals().get(index);
        ItemStack[] contents = player.getInventory().getStorageContents();
        List<ItemStack> items = VillageGoals.take(goal, contents, board.required(goal) - entry.counts().get(index));
        if (items.isEmpty()) {
            QuestMenu.feedback(player, "인벤토리에 " + goal.label() + " 항목으로 낼 아이템이 없습니다.", false);
            return;
        }
        var claim = new Claim(UUID.randomUUID(), board.villageId(), board.week(), questId, index, items.stream().mapToInt(ItemStack::getAmount).sum());
        var data = player.getPersistentDataContainer();
        data.set(itemsKey(ui), PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(items));
        data.set(key(ui), PersistentDataType.STRING, claim.encode());
        player.getInventory().setStorageContents(contents);
        player.saveData();
        show(ui, player, board, "", state);
        settle(ui, player, service);
    }

    private static void settle(CoreUi ui, Player player, VillageQuestService service) {
        returnOld(ui, player);
        var claim = claim(ui, player);
        UUID playerId = player.getUniqueId();
        if (claim == null || !IN_FLIGHT.add(playerId)) return;
        service.recordDonation(claim.request(), playerId, claim.village(), claim.week(), claim.quest(), claim.goal(), claim.count())
                .whenComplete((result, error) -> onMain(ui, () -> {
                    IN_FLIGHT.remove(playerId);
                    if (!player.isOnline() || !claim.equals(claim(ui, player))) return;
                    if (error != null) {
                        QuestMenu.feedback(player, "납품 확인 대기 중입니다. 일지를 다시 열어 주세요.", false);
                        return;
                    }
                    var data = player.getPersistentDataContainer();
                    int refund = claim.count() - result.accepted();
                    if (refund > 0) {
                        var items = Arrays.asList(ItemStack.deserializeItemsFromBytes(data.get(itemsKey(ui), PersistentDataType.BYTE_ARRAY)));
                        if (!giveBack(player, VillageGoals.last(items, refund))) return;
                    }
                    data.remove(key(ui));
                    data.remove(itemsKey(ui));
                    player.saveData();
                    // The whole village hears of a completed quest from Kokonut-Core.
                    QuestMenu.feedback(player, result.accepted() > 0 ? result.accepted() + "개를 납품했습니다." : "납품하지 못한 아이템을 돌려받았습니다.", result.accepted() > 0);
                    if (ui.getSession(player).map(s -> s.getMenu().getId().equals(ID)).orElse(false)) open(ui, player, new State(false, claim.quest()));
                }));
    }

    private static boolean giveBack(Player player, List<ItemStack> items) {
        ItemStack[] filled = VillageGoals.with(player.getInventory().getStorageContents(), items);
        if (filled == null) {
            QuestMenu.feedback(player, "아이템을 돌려받을 칸을 비운 뒤 일지를 다시 열어 주세요.", false);
            return false;
        }
        player.getInventory().setStorageContents(filled);
        return true;
    }

    private static void returnOld(CoreUi ui, Player player) {
        var data = player.getPersistentDataContainer();
        String raw = data.get(oldKey(ui), PersistentDataType.STRING);
        if (raw == null) return;
        String[] parts = raw.split(";", -1);
        Material type = Material.matchMaterial(parts[2]);
        if (type != null && !giveBack(player, List.of(new ItemStack(type, Integer.parseInt(parts[3]))))) return;
        data.remove(oldKey(ui));
    }

    private static void onMain(CoreUi ui, Runnable work) {
        if (ui.isEnabled()) ui.getServer().getScheduler().runTask(ui, work);
    }
}
