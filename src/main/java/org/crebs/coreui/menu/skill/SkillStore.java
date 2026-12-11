package org.crebs.coreui.menu.skill;

import org.crebs.coreui.menu.skill.SkillCatalog.Branch;
import org.crebs.coreui.menu.skill.SkillCatalog.LevelReward;
import org.crebs.coreui.menu.skill.SkillCatalog.Node;
import org.crebs.coreui.menu.skill.SkillCatalog.Skill;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PROTOTYPE: each player's progress in every skill, kept in server memory (gone after a restart). Everyone starts
 * from the same samples ({@link #sample(Skill)}): 농사 Lv. 12, 요리 Lv. 10, 낚시 Lv. 61, 채광 Lv. 46, 모험 Lv. 23, each with a few
 * learned nodes and claimed rewards. There are no promotion quests to finish yet.
 */
final class SkillStore {
    enum Status { LEARNED, OPEN, LOCKED }

    /**
     * Immutable snapshot of one skill; {@code learned} holds node ids, {@code claimed} the levels of claimed rewards.
     * {@code promotionPending}: the level is a promotion level whose quest is not done, so XP is frozen.
     */
    record Progress(int level, long xp, long xpNeed, Set<String> learned, Set<Integer> claimed, boolean promotionPending) {
        Progress {
            learned = Set.copyOf(learned);
            claimed = Set.copyOf(claimed);
        }

        Progress(int level, long xp, long xpNeed, Set<String> learned, Set<Integer> claimed) {
            this(level, xp, xpNeed, learned, claimed, false);
        }

        Progress with(Set<String> learned, Set<Integer> claimed) {
            return new Progress(level, xp, xpNeed, learned, claimed, promotionPending);
        }

        boolean has(String id) {
            return SkillCatalog.HUB.equals(id) || learned.contains(id);
        }

        int earned(Skill skill) {
            return level / skill.levelsPerPoint();
        }

        int spent(Skill skill) {
            return skill.nodes().stream().filter(n -> learned.contains(n.id())).mapToInt(Node::cost).sum();
        }

        /** Points left to invest. */
        int points(Skill skill) {
            return earned(skill) - spent(skill);
        }

        /** OPEN: every requirement is learned and the level is reached (points are checked by {@link #canInvest}). */
        Status status(Node n) {
            if (learned.contains(n.id())) return Status.LEARNED;
            return level >= n.level() && n.requires().stream().allMatch(this::has) ? Status.OPEN : Status.LOCKED;
        }

        boolean canInvest(Skill skill, Node n) {
            return status(n) == Status.OPEN && points(skill) >= n.cost();
        }

        boolean claimable(LevelReward r) {
            return level >= r.level() && !claimed.contains(r.level());
        }

        /** Points invested in each branch, in the skill's branch order. */
        Map<Branch, Integer> branchSpent(Skill skill) {
            Map<Branch, Integer> out = new LinkedHashMap<>();
            for (Branch b : skill.branches()) out.put(b, 0);
            for (Node n : skill.nodes()) if (learned.contains(n.id())) out.merge(n.branch(), n.cost(), Integer::sum);
            return out;
        }
    }

    /** Player → skill id → progress. */
    private static final Map<UUID, Map<String, Progress>> PLAYERS = new ConcurrentHashMap<>();

    private SkillStore() {
    }

    /** The progress every player starts from in {@code skill}. */
    static Progress sample(Skill skill) {
        return switch (skill.id()) {
            case "adventure" -> sample(23, 8_200, Set.of("track", "explorer", "appraise"), Set.of(10));
            case "fishing" -> sample(61, 30_500, Set.of("feel", "calm", "combo", "together", "reel", "tide", "spirit",
                    "pointer", "knot", "bait"), Set.of(10, 20, 40, 50));
            case "farming" -> sample(12, 2_100, Set.of("till"), Set.of());
            case "cooking" -> sample(10, 1_800, Set.of("heat"), Set.of());
            default -> sample(46, 21_540, Set.of("gemsense", "steady", "thrift", "arm", "focus", "survey"), Set.of(10));
        };
    }

    private static Progress sample(int level, long xp, Set<String> learned, Set<Integer> claimed) {
        return new Progress(level, xp, SkillCatalog.xpToNext(level), learned, claimed);
    }

    static Progress of(UUID player, Skill skill) {
        return PLAYERS.computeIfAbsent(player, id -> new ConcurrentHashMap<>()).computeIfAbsent(skill.id(), id -> sample(skill));
    }

    /** Every skill's level, for the skill tabs above the book. */
    static Map<String, Integer> levels(UUID player) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Skill s : SkillCatalog.ALL) out.put(s.id(), of(player, s).level());
        return out;
    }

    private static void put(UUID player, Skill skill, Progress progress) {
        PLAYERS.computeIfAbsent(player, id -> new ConcurrentHashMap<>()).put(skill.id(), progress);
    }

    /** Learns {@code node} when it is open and affordable; false otherwise. */
    static boolean learn(UUID player, Skill skill, Node node) {
        Progress p = of(player, skill);
        if (!p.canInvest(skill, node)) return false;
        Set<String> learned = new HashSet<>(p.learned());
        learned.add(node.id());
        put(player, skill, p.with(learned, p.claimed()));
        return true;
    }

    /** Forgets every node of {@code skill}; returns the points given back. */
    static int reset(UUID player, Skill skill) {
        Progress p = of(player, skill);
        int back = p.spent(skill);
        put(player, skill, p.with(Set.of(), p.claimed()));
        return back;
    }

    /** Marks the reward as claimed when the level is reached and it was not claimed before. */
    static boolean claim(UUID player, Skill skill, LevelReward reward) {
        Progress p = of(player, skill);
        if (!p.claimable(reward)) return false;
        Set<Integer> claimed = new HashSet<>(p.claimed());
        claimed.add(reward.level());
        put(player, skill, p.with(p.learned(), claimed));
        return true;
    }
}
