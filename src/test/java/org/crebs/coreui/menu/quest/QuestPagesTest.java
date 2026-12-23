package org.crebs.coreui.menu.quest;

import org.crebs.coreui.menu.quest.QuestCatalog.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class QuestPagesTest {
    private static Quest quest(String giver, int i) {
        return new Quest(giver + i, giver, "의뢰 " + i, "paper", List.of(), List.of(), List.of(), Status.ACTIVE);
    }

    @Test void everyQuestIsListedOnceUnderItsGiver() {
        List<Quest> quests = new ArrayList<>();
        for (String giver : List.of("a", "b", "c")) for (int i = 0; i < 9; i++) quests.add(quest(giver, i));
        var givers = List.of(new Giver("a", "가", "paper", List.of()), new Giver("b", "나", "paper", List.of()), new Giver("c", "다", "paper", List.of()));
        var pages = QuestMenu.pages(new QuestCatalog(givers, quests), quests);
        List<Quest> listed = new ArrayList<>();
        for (var page : pages) {
            assertTrue(page.size() <= 11);
            assertNull(page.getFirst().quest(), "a page starts with a giver header");
            assertNotNull(page.getLast().quest(), "no header is left alone at the bottom");
            Giver giver = null;
            for (var line : page) {
                if (line.quest() == null) giver = line.giver();
                else { assertEquals(giver.id(), line.quest().giver()); listed.add(line.quest()); }
            }
        }
        assertEquals(quests, listed);
    }

    @Test void noQuestsIsOneEmptyPage() {
        assertEquals(List.of(List.of()), QuestMenu.pages(new QuestCatalog(List.of(), List.of()), List.of()));
    }
}
