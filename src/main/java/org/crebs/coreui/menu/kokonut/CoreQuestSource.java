package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.quest.QuestDefinition;
import kr.gomsv.kokonutCore.api.quest.QuestService;
import kr.gomsv.kokonutCore.api.quest.QuestState;
import kr.gomsv.kokonutCore.api.quest.QuestStatus;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.crebs.coreui.menu.quest.QuestCatalog;
import org.crebs.coreui.menu.quest.QuestCatalog.Giver;
import org.crebs.coreui.menu.quest.QuestCatalog.Objective;
import org.crebs.coreui.menu.quest.QuestCatalog.Quest;
import org.crebs.coreui.menu.quest.QuestCatalog.Reward;
import org.crebs.coreui.menu.quest.QuestCatalog.Status;
import org.crebs.coreui.menu.quest.QuestSource;

import java.util.*;

/**
 * Quest journal / NPC screens backed by Kokonut-Core's {@link QuestService} (MySQL progress, real rewards). Quests
 * still locked behind earlier ones are left out. Only load after confirming Kokonut-Core is enabled.
 */
public final class CoreQuestSource implements QuestSource {
    /** 의뢰인 초상화 대신 쓰는 아이콘 (화면 왼쪽 위). */
    private static final Map<String, String> ICONS = Map.of("chief", "oak_sapling", "fisher", "fishing_rod", "farmer", "wheat",
            "cook", "bread", "merchant", "emerald", "hanna", "iron_pickaxe");

    private final QuestService quests;

    private CoreQuestSource(QuestService quests) {
        this.quests = quests;
    }

    /** Null when Core runs without the quest service (older Core). */
    public static CoreQuestSource create() {
        QuestService service = Bukkit.getServicesManager().load(QuestService.class);
        return service == null ? null : new CoreQuestSource(service);
    }

    @Override
    public QuestCatalog catalog(Player player) {
        Map<String, Giver> givers = new LinkedHashMap<>();
        for (QuestDefinition q : quests.quests())
            givers.putIfAbsent(q.giver(), new Giver(q.giver(), q.giverName(), ICONS.getOrDefault(q.giver(), "villager_spawn_egg"),
                    List.of("또 왔구나!", "부탁할 일이 있어.")));
        List<Quest> shown = new ArrayList<>();
        for (QuestState s : quests.states(player)) {
            if (s.status() == QuestStatus.LOCKED) continue;
            QuestDefinition q = s.quest();
            List<Objective> objectives = q.objectives().stream().map(o -> new Objective(o.text(), o.icon(), s.done(o), o.total())).toList();
            List<Reward> rewards = q.rewards().stream().map(CoreQuestSource::reward).toList();
            Status status = switch (s.status()) {
                case ACTIVE -> Status.ACTIVE;
                case DONE -> Status.DONE;
                default -> Status.OFFERED;
            };
            shown.add(new Quest(q.id(), q.giver(), q.name(), q.icon(), q.description(), objectives, rewards, status));
        }
        return new QuestCatalog(List.copyOf(givers.values()), shown);
    }

    private static Reward reward(QuestDefinition.Reward r) {
        return switch (r.kind()) {
            case SILVER -> Reward.silver(r.amount());
            case ITEM, COMMAND -> Reward.item(r.item() == null ? "chest" : r.item(), r.name(), r.amount());
            case NOTE -> Reward.note(r.item() == null ? "nether_star" : r.item(), r.name());
        };
    }

    @Override
    public List<String> giverIds() {
        Set<String> ids = new LinkedHashSet<>();
        quests.quests().forEach(q -> ids.add(q.giver()));
        return List.copyOf(ids);
    }

    @Override
    public Outcome move(Player player, Quest quest, Status to) {
        QuestService.Result result = switch (to) {
            case ACTIVE -> quests.accept(player, quest.id());
            case DONE -> quests.complete(player, quest.id());
            case OFFERED -> quests.abandon(player, quest.id());
        };
        if (result == QuestService.Result.OK)
            return to == Status.OFFERED ? new Outcome(false, "'" + quest.name() + "' 퀘스트를 포기했습니다. 의뢰인에게 다시 받을 수 있습니다.") : new Outcome(true, null);
        return new Outcome(false, switch (result) {
            case NOT_LOADED -> "퀘스트 기록을 불러오는 중입니다. 잠시 뒤에 다시 시도해 주십시오.";
            case FULL -> "진행 중인 퀘스트가 가득 찼습니다 (최대 " + QuestService.MAX_ACTIVE + "개).";
            case NOT_COMPLETE -> "아직 목표를 다 채우지 못했습니다.";
            case LOCKED -> "아직 받을 수 없는 의뢰입니다.";
            default -> "지금은 할 수 없습니다.";
        });
    }
}
