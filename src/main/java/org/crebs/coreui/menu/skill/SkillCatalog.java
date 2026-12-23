package org.crebs.coreui.menu.skill;

import kr.gomsv.kokonutCore.api.skill.SkillType;

import java.util.ArrayList;
import java.util.List;

/**
 * What the 숙련도 screen draws for each skill: one of two branches (A · B) at Lv. 50 and one of the chosen branch's two
 * skills at Lv. 100 ({@code plan/기획/checklist.md}). The plan has no names or effects yet, so every node is a
 * placeholder; fill them in here, then set {@code choices-open: true} in Core's {@code skills.yml}.
 */
final class SkillCatalog {
    static final String UNDECIDED = "기술 이름과 효과를 준비하고 있습니다.";

    /**
     * {@code option}: the id Core stores (A, B, A1 …). {@code parent}: the option it follows, null for the first
     * choice. {@code row} and {@code h} place it on {@link SkillMenu}'s grid (columns in half steps).
     */
    record Node(String option, String name, String icon, int level, String parent, int row, int h, String description, String effect) {
    }

    /** {@code tab}: name of the tab's art ({@code skill/ui/tab_<tab>}). */
    record Skill(SkillType type, String icon, String tab, List<Node> nodes) {
        String id() { return type.id(); }

        String name() { return type.label(); }

        Node node(String option) {
            for (Node n : nodes) if (n.option().equals(option)) return n;
            return null;
        }

        List<Node> children(Node parent) {
            return nodes.stream().filter(n -> parent.option().equals(n.parent())).toList();
        }
    }

    private static Skill skill(SkillType type, String icon, String tab) {
        List<Node> nodes = new ArrayList<>();
        for (String branch : List.of("A", "B")) {
            int h = branch.equals("A") ? 2 : 10;
            nodes.add(new Node(branch, branch + " 계열", icon, 50, null, 1, h, UNDECIDED, "미정"));
            for (int i = 1; i <= 2; i++)
                nodes.add(new Node(branch + i, branch + " 계열 하위 기술 " + i, "writable_book", 100, branch, 2, i == 1 ? h - 2 : h + 2, UNDECIDED, "미정"));
        }
        return new Skill(type, icon, tab, List.copyOf(nodes));
    }

    /** In tab order. 가공 keeps the art of its former name (요리). */
    static final List<Skill> ALL = List.of(skill(SkillType.FARMING, "wheat", "farming"), skill(SkillType.PROCESSING, "cake", "cooking"),
            skill(SkillType.FISHING, "fishing_rod", "fishing"), skill(SkillType.MINING, "diamond_pickaxe", "mining"),
            skill(SkillType.ADVENTURE, "diamond_sword", "adventure"));

    /** The skill with {@code id}, or the first tab when there is none. */
    static Skill byId(String id) {
        for (Skill s : ALL) if (s.id().equals(id)) return s;
        return ALL.getFirst();
    }

    private SkillCatalog() {
    }
}
