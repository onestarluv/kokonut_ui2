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
        try {
            VillageQuestService service = service(ui);
            if (service == null) {
                QuestMenu.feedback(player, "마을 퀘스트를 지원하는 코어가 필요합니다.", false);
                return;
            }
            show(ui, player, null, "불러오는 중…");
            var request = ui.getSession(player).orElseThrow();
            service.overview(player.getUniqueId()).whenComplete((progress, error) ->
                    onMain(ui, () -> {
                        if (!player.isOnline() || ui.getSession(player).orElse(null) != request) return;
                        if (error != null) show(ui, player, null, "마을 기록을 불러오지 못했습니다.");
                        else show(ui, player, progress.orElse(null), "가입한 마을이 없습니다.");
                    }));
            settle(ui, player, service);
        } catch (LinkageError olderCore) {
            QuestMenu.feedback(player, "마을 퀘스트를 지원하는 코어가 필요합니다.", false);
        }
    }

    private static void show(CoreUi ui, Player player, Progress progress, String empty) {
        boolean pending = pending(ui, player) != null;
        boolean enabled = ui.getConfig().getBoolean("village-quest.inventory-donations", false);
        ui.open(player, build(ui.getGlyphs().all(), progress, empty, enabled && !pending, pending,
                p -> QuestMenu.show(ui, p, QuestMenu.State.START), ui::close,
                index -> donate(ui, player, progress, index)));
    }

    static CoreMenu build(Map<String, Glyph> glyphs, Progress progress, String empty, boolean enabled,
                          boolean pending, Consumer<Player> personal, Consumer<Player> close, IntConsumer donate) {
        var book = new BookCanvas(glyphs, ID, "퀘스트");
        book.b.noHoverFrame();
        book.chrome("퀘스트", "menu/icon/quest", null, close);
        book.text("퀘스트 일지", LEFT, TOP, INK);
        book.button("paper", 36, "개인", LEFT, 43, INK, personal);
        book.button("dark", 36, "마을", LEFT + 40, 43, PAPER, null);
        if (progress == null) {
            book.centered(empty, LEFT, PAGE, 126, DIM);
            return book.build();
        }
        book.image("dex/ui/slot_selected", LEFT, 72);
        book.item("writable_book", LEFT + 2, 74);
        book.text(VillageQuestService.FIRST_TITLE, LEFT + 25, 73, GREEN);
        book.text("주민 공동 퀘스트", LEFT + 25, 84, DIM);
        book.right(progress.completed() ? "완료" : "진행 중", LEFT + PAGE, 78, progress.completed() ? GREEN : INK);
        book.text("주민이 낸 재료를 함께 집계합니다.", LEFT, 110, DIM);
        book.text(VillageQuestService.FIRST_TITLE, RIGHT, TOP, INK);
        book.text("잔치에 필요한 재료를 모아 주세요.", RIGHT, 49, BODY);
        int[] rows = {72, 108, 162};
        for (int i = 0; i < rows.length; i++) {
            var goal = VillageQuestService.FIRST_GOALS.get(i);
            int count = progress.counts().get(i);
            int y = rows[i];
            boolean done = count >= goal.required();
            book.image(done ? "dex/ui/slot_selected" : "dex/ui/slot_normal", RIGHT, y);
            book.item(goal.item(), RIGHT + 2, y + 2);
            book.text(goal.label(), RIGHT + 24, y + 2, INK);
            book.bar(RIGHT + 25, y + 13, (double) count / goal.required());
            book.right(count + " / " + goal.required(), RIGHT + 146, y + 2, done ? GREEN : DIM);
            final int index = i;
            book.button(done || !enabled ? "off" : "green", 46, done ? "완료" : "납품", RIGHT + 151, y + 3,
                    done || !enabled ? DIM : PAPER, done || !enabled ? null : p -> donate.accept(index));
        }
        book.text("완료 보상", RIGHT, 207, DIM);
        book.text("마을 경험치 +" + progress.rewardExperience(), RIGHT, 224, GREEN);
        if (pending) book.text("처리 대기 중 · 다시 열어 확인", RIGHT, 245, DIM);
        else if (!enabled && !progress.completed()) book.text("미리보기 · 인벤토리 납품 비활성", RIGHT, 245, DIM);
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
        show(ui, player, progress, "");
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
