package org.crebs.coreui.menu.quest;

import kr.gomsv.kokonutCore.api.village.VillageQuestService;
import kr.gomsv.kokonutCore.api.village.VillageQuestService.Progress;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import static org.crebs.coreui.menu.book.BookCanvas.*;

final class VillageQuestMenu {
    static final String ID = "kokonut-village-quest";
    private static final Set<UUID> IN_FLIGHT = new HashSet<>();

    private VillageQuestMenu() { }

    private static VillageQuestService service(CoreUi ui) {
        return ui.getServer().getServicesManager().load(VillageQuestService.class);
    }

    static void open(CoreUi ui, Player player) {
        open(ui, player, false);
    }

    /** {@code done}: the 완료 filter (the only village quest shows under 진행 until it is completed). */
    static void open(CoreUi ui, Player player, boolean done) {
        try {
            VillageQuestService service = service(ui);
            if (service == null) {
                QuestMenu.feedback(player, "마을 퀘스트를 지원하는 코어가 필요합니다.", false);
                return;
            }
            show(ui, player, null, "불러오는 중…", done);
            var request = ui.getSession(player).orElseThrow();
            service.overview(player.getUniqueId()).whenComplete((progress, error) ->
                    onMain(ui, () -> {
                        if (!player.isOnline() || ui.getSession(player).orElse(null) != request) return;
                        if (error != null) show(ui, player, null, "마을 기록을 불러오지 못했습니다.", done);
                        else show(ui, player, progress.orElse(null), "가입한 마을이 없습니다.", done);
                    }));
            settle(ui, player, service);
        } catch (LinkageError olderCore) {
            QuestMenu.feedback(player, "마을 퀘스트를 지원하는 코어가 필요합니다.", false);
        }
    }

    private static void show(CoreUi ui, Player player, Progress progress, String empty, boolean done) {
        boolean pending = pending(ui, player) != null;
        boolean enabled = ui.getConfig().getBoolean("village-quest.inventory-donations", false);
        ui.open(player, build(ui.getGlyphs().all(), progress, empty, enabled && !pending, pending, done,
                p -> QuestMenu.show(ui, p, QuestMenu.State.START), ui::close,
                index -> donate(ui, player, progress, index), (p, filter) -> open(ui, p, filter)));
    }

    static CoreMenu build(Map<String, Glyph> glyphs, Progress progress, String empty, boolean enabled,
                          boolean pending, boolean doneFilter, Consumer<Player> personal, Consumer<Player> close,
                          IntConsumer donate, BiConsumer<Player, Boolean> filter) {
        var book = new BookCanvas(glyphs, ID, "퀘스트");
        book.b.noHoverFrame();
        QuestMenu.tabs(book, true, personal, null, close);
        book.text("마을 퀘스트", LEFT, TOP, INK);
        // Same 진행 · 완료 filters as the personal journal.
        book.button(doneFilter ? "paper" : "dark", 36, "진행", LEFT, 43, doneFilter ? INK : PAPER,
                doneFilter ? p -> filter.accept(p, false) : null);
        book.button(doneFilter ? "dark" : "paper", 36, "완료", LEFT + 40, 43, doneFilter ? PAPER : INK,
                doneFilter ? null : p -> filter.accept(p, true));
        if (progress == null) {
            book.centered(empty, LEFT, PAGE, 135, DIM);
            return book.build();
        }
        boolean listed = progress.completed() == doneFilter;
        book.right((listed ? 1 : 0) + "개", LEFT + PAGE, 49, DIM);
        if (!listed) {
            book.centered(doneFilter ? "완료한 마을 퀘스트가 없습니다" : "진행 중인 마을 퀘스트가 없습니다", LEFT, PAGE, 135, DIM);
            book.centered("퀘스트를 고르면 내용이 보여요", RIGHT, PAGE, 140, DIM);
            return book.build();
        }
        // Left page: the quest row in the personal journal's row style.
        boolean completed = progress.completed();
        int total = 0, filled = 0;
        for (int i = 0; i < VillageQuestService.FIRST_GOALS.size(); i++) {
            int need = VillageQuestService.FIRST_GOALS.get(i).required();
            total += need;
            filled += Math.min(progress.counts().get(i), need);
        }
        book.image("dex/ui/slot_selected", LEFT, 72);
        book.item("writable_book", LEFT + 2, 74);
        String status = completed ? "완료" : filled + " / " + total;
        book.right(status, LEFT + PAGE, 78, completed ? GREEN : INK);
        book.fitted(VillageQuestService.FIRST_TITLE, LEFT + 25, 73, PAGE - 29 - book.width(status), GREEN);
        book.text("주민 공동 퀘스트", LEFT + 25, 83, DIM);

        // Right page: same sections as the personal detail (description, 목표, 보상, bottom line).
        String stamp = completed ? "완료" : "진행 중";
        book.right(stamp, RIGHT + PAGE, TOP, completed ? GREEN : DIM);
        book.fitted(VillageQuestService.FIRST_TITLE, RIGHT, TOP, PAGE - book.width(stamp) - 6, INK);
        book.text("주민 공동 퀘스트", RIGHT, 43, DIM);
        book.text("잔치에 필요한 재료를 모아 주세요.", RIGHT, 56, BODY);
        book.text("주민이 낸 재료를 함께 집계합니다.", RIGHT, 67, BODY);
        book.image("shop/ui/divider_200", RIGHT, 80);
        book.text("목표", RIGHT, 85, DIM);
        book.right(filled + " / " + total, RIGHT + PAGE, 85, completed ? GREEN : DIM);
        int[] rows = {99, 126, 153};
        for (int i = 0; i < rows.length; i++) {
            var goal = VillageQuestService.FIRST_GOALS.get(i);
            int count = progress.counts().get(i);
            int y = rows[i];
            boolean done = count >= goal.required();
            book.image(done ? "dex/ui/slot_selected" : "dex/ui/slot_normal", RIGHT, y);
            book.item(goal.item(), RIGHT + 2, y + 2);
            book.text(goal.label(), RIGHT + 25, y + 1, done ? GREEN : INK);
            book.right(Math.min(count, goal.required()) + " / " + goal.required(), RIGHT + 125, y + 1, done ? GREEN : DIM);
            book.bar(RIGHT + 25, y + 12, Math.min(1.0, (double) count / goal.required()));
            final int index = i;
            book.button(done || !enabled ? "off" : "green", 46, done ? "완료" : "납품", RIGHT + PAGE - 46, y,
                    done || !enabled ? DIM : PAPER, done || !enabled ? null : p -> donate.accept(index));
        }
        book.image("shop/ui/divider_200", RIGHT, 178);
        book.text("보상", RIGHT, 184, DIM);
        if (completed) book.right("받음", RIGHT + PAGE, 184, GREEN);
        book.text("마을 경험치 +" + progress.rewardExperience(), RIGHT, 200, GREEN);
        if (pending) book.centered("처리 대기 중 · 다시 열어 확인", RIGHT, PAGE, BUTTON_Y + 6, DIM);
        else if (!enabled && !completed) book.centered("미리보기 · 인벤토리 납품 비활성", RIGHT, PAGE, BUTTON_Y + 6, DIM);
        else if (!completed) book.centered("납품 버튼을 누르면 인벤토리에서 재료를 냅니다", RIGHT, PAGE, BUTTON_Y + 6, DIM);
        return book.build();
    }

    // Store the escrow receipt with the player's own data. Never re-award an uncertain request with a new UUID.
    private static NamespacedKey key(CoreUi ui) { return new NamespacedKey(ui, "village_quest_escrow"); }

    private record Pending(UUID request, long village, String item, int count) {
        String encode() { return request + ";" + village + ";" + item + ";" + count; }
    }

    private static Pending pending(CoreUi ui, Player player) {
        String raw = player.getPersistentDataContainer().get(key(ui), PersistentDataType.STRING);
        if (raw == null) return null;
        String[] parts = raw.split(";", -1);
        return new Pending(UUID.fromString(parts[0]), Long.parseLong(parts[1]), parts[2], Integer.parseInt(parts[3]));
    }

    private static void donate(CoreUi ui, Player player, Progress progress, int index) {
        if (!ui.getConfig().getBoolean("village-quest.inventory-donations", false) || pending(ui, player) != null) return;
        var service = service(ui);
        if (service == null || progress == null || progress.completed()) return;
        var goal = VillageQuestService.FIRST_GOALS.get(index);
        var material = Material.matchMaterial(goal.item());
        if (material == null) return;
        var item = new ItemStack(material);
        var inventory = player.getInventory();
        ItemStack[] contents = inventory.getStorageContents();
        int available = 0;
        for (var stack : contents) if (stack != null && stack.isSimilar(item)) available += stack.getAmount();
        int reserved = Math.min(available, goal.required() - progress.counts().get(index));
        if (reserved <= 0) {
            QuestMenu.feedback(player, "납품할 재료가 없거나 이미 목표를 채웠습니다.", false);
            return;
        }
        int remaining = reserved;
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            var stack = contents[i];
            if (stack == null || !stack.isSimilar(item)) continue;
            int taken = Math.min(remaining, stack.getAmount());
            if (taken == stack.getAmount()) contents[i] = null;
            else { contents[i] = stack.clone(); contents[i].setAmount(stack.getAmount() - taken); }
            remaining -= taken;
        }
        var claim = new Pending(UUID.randomUUID(), progress.villageId(), goal.item(), reserved);
        player.getPersistentDataContainer().set(key(ui), PersistentDataType.STRING, claim.encode());
        inventory.setStorageContents(contents);
        player.saveData();
        show(ui, player, progress, "", false);
        settle(ui, player, service);
    }

    private static void settle(CoreUi ui, Player player, VillageQuestService service) {
        var claim = pending(ui, player);
        UUID playerId = player.getUniqueId();
        if (claim == null || !IN_FLIGHT.add(playerId)) return;
        service.recordDonation(claim.request(), playerId, claim.village(), claim.item(), claim.count())
                .whenComplete((result, error) -> onMain(ui, () -> {
                    IN_FLIGHT.remove(playerId);
                    if (!player.isOnline() || !claim.equals(pending(ui, player))) return;
                    if (error != null) {
                        QuestMenu.feedback(player, "납품 확인 대기 중입니다. 일지를 다시 열어 주세요.", false);
                        return;
                    }
                    int refund = claim.count() - result.accepted();
                    if (refund > 0) {
                        var item = new ItemStack(Material.matchMaterial(claim.item()), refund);
                        var contents = player.getInventory().getStorageContents();
                        int room = 0;
                        for (var stack : contents) {
                            if (stack == null || stack.getType().isAir()) room += item.getMaxStackSize();
                            else if (stack.isSimilar(item)) room += stack.getMaxStackSize() - stack.getAmount();
                        }
                        if (room < refund) {
                            QuestMenu.feedback(player, "재료를 돌려받을 칸을 비운 뒤 일지를 다시 열어 주세요.", false);
                            return;
                        }
                        player.getInventory().addItem(item);
                    }
                    player.getPersistentDataContainer().remove(key(ui));
                    player.saveData();
                    String message = result.awardedExperience() > 0 ? "마을 퀘스트 완료! 마을 경험치 +" + result.awardedExperience()
                            : result.accepted() > 0 ? result.accepted() + "개 납품했습니다." : "납품하지 못한 재료를 반환했습니다.";
                    QuestMenu.feedback(player, message, result.accepted() > 0);
                    if (ui.getSession(player).map(s -> s.getMenu().getId().equals(ID)).orElse(false)) open(ui, player);
                }));
    }

    private static void onMain(CoreUi ui, Runnable work) {
        if (ui.isEnabled()) ui.getServer().getScheduler().runTask(ui, work);
    }
}
