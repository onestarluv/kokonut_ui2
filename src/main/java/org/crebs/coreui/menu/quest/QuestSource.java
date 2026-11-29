package org.crebs.coreui.menu.quest;

import org.bukkit.entity.Player;
import org.crebs.coreui.menu.quest.QuestCatalog.Quest;
import org.crebs.coreui.menu.quest.QuestCatalog.Status;

import java.util.List;

/**
 * Where the quest screens get their data. Default: the in-memory prototype ({@link #SAMPLE}); with Kokonut-Core,
 * {@code menu/kokonut/CoreQuestSource} (MySQL progress, rewards). Statuses and objective counts come baked into the
 * catalog for that player, so screens read {@link Quest#status()} directly.
 */
public interface QuestSource {
    QuestCatalog catalog(Player player);

    List<String> giverIds();

    /**
     * Moves the quest (ACTIVE = accept, DONE = report, OFFERED = abandon). Returns the message to show, or null when
     * the source already told the player; {@code ok} false keeps the error tone.
     */
    Outcome move(Player player, Quest quest, Status to);

    record Outcome(boolean ok, String message) {
    }

    QuestSource SAMPLE = new QuestSource() {
        @Override public QuestCatalog catalog(Player player) {
            QuestProgress.View view = QuestProgress.of(player);
            return QuestCatalog.SAMPLE.withStatus(view::status);
        }

        @Override public List<String> giverIds() {
            return QuestCatalog.SAMPLE.givers().stream().map(QuestCatalog.Giver::id).toList();
        }

        @Override public Outcome move(Player player, Quest quest, Status to) {
            QuestProgress.set(player, quest, to);
            return switch (to) {
                case ACTIVE -> new Outcome(true, "'" + quest.name() + "' 의뢰를 수락했습니다. 퀘스트 일지에서 확인하십시오.");
                case DONE -> new Outcome(true, "'" + quest.name() + "' 완료! [프로토타입] 보상은 지급되지 않습니다.");
                case OFFERED -> new Outcome(false, "'" + quest.name() + "' 퀘스트를 포기했습니다. 의뢰인에게 다시 받을 수 있습니다.");
            };
        }
    };
}
