package org.crebs.coreui.menu.skill;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.skill.SkillCatalog.Node;
import org.crebs.coreui.menu.skill.SkillCatalog.Skill;
import org.crebs.coreui.menu.skill.SkillStore.Progress;
import org.crebs.coreui.menu.skill.SkillStore.Status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * Skill (숙련도) screen (prototype), {@code /coreui skill}: one screen for the five skills, laid out top to bottom on
 * one tall sheet that the player scrolls in the dialog. The tabs above the sheet are the skills (농사 · 요리 · 낚시 ·
 * 채광 · 모험, each with its level); the open one is joined to the sheet. Under them: the open skill's level, XP bar
 * and points (left) and the legend with 초기화 (right); then the selected node (icon, description and effect on the
 * left; every requirement with a ✔/✘, the nodes it leads to and the invest button on the right); then the tech tree:
 * the skill at the top, its two branches running down and splitting into brackets. A node's frame shows its state
 * (gold = learned, green = can be learned, grey = locked), the red ring the selection, gold connectors the learned
 * path. Choosing a node reopens the dialog at the top, where its description is.
 * <p>
 * The menu is taller than many screens, so it shows no "화면이 작아요" banner and no hover frames (those are placed
 * for an unscrolled dialog). Layout rules of the tree: node frames are 36 px with the 32 px icon inside, rows 45 px
 * apart from y 198 (9 px for the connectors), columns 30 px per half step. A child sits one row below its parent
 * and at most two columns aside (the root's branches: four); connector glyphs exist for those steps only
 * ({@code tools/dex_glyphs.py}, {@code skill_glyphs}). The sheet's tiles start at node-row tops, so nothing crosses
 * a tile edge (a later tile would paint over it).
 * PROTOTYPE: sample data ({@link SkillCatalog}), progress in server memory ({@link SkillStore}); learned nodes have
 * no effect on the game. The catalog's level rewards, bonuses and XP tables are not shown on this screen.
 */
public final class SkillMenu {
    static final String ID = "kokonut-skill";
    /** Canvas height: within the menu limit (480), the dialog scrolls when the screen is shorter. */
    static final int HEIGHT = 476;
    /** The sheet's tile rows (canvas y and height); the art is {@code skill/ui/sheet_<row>_<column>}. */
    private static final int[][] SHEET = {{20, 178}, {198, 180}, {378, 98}};
    /** Node frame size, the skill at the top (row 0) and the row and half-column steps of the tree. */
    private static final int NODE = 36, ROOT_X = 210, ROOT_Y = 198, ROW_STEP = 45, HALF_STEP = 30;
    /** The right column of the header and detail (the left one is {@link BookCanvas#LEFT}); both 201 px wide. */
    private static final int COL = 240, COL_W = 201, PAGE_END = COL + COL_W;
    /** The selected node's block, under the header line (y 66). */
    private static final int DETAIL_Y = 72;
    /** The skill tabs: 80 px each, 2 px apart, left to right in {@link SkillCatalog#ALL} order (the last ends at 424). */
    private static final int TAB_X = 16, TAB_W = 80, TAB_STEP = 82;
    /**
     * 초기화 fee in kokonut: a skill's tree is only reset as a whole (every node of that skill), never node by node,
     * and each reset costs this much ({@code menu/kokonut/SkillResets}).
     */
    static final long RESET_COST = 50;
    private static final TextColor GOLD = TextColor.color(0x9A6A12), LOCKED_TINT = TextColor.color(0x8C8270),
            TAB_LEVEL = TextColor.color(0xF0E2C0);

    /**
     * {@code skill}: id of the open skill; {@code selected}: node shown on the right page (null: the first one that
     * can be learned); {@code confirmReset}: 초기화 asked once.
     */
    record State(String skill, String selected, boolean confirmReset) {
        static final State START = new State(SkillCatalog.MINING.id(), "deepbreath", false);

        State select(String id) { return new State(skill, id, false); }
        State confirm(boolean ask) { return new State(skill, selected, ask); }
        /** Another skill's tab. */
        State skill(String id) { return new State(id, null, false); }
    }

    interface Actions {
        void go(Player p, State next);
        void invest(Player p, Node node);
        void reset(Player p);
        void close(Player p);
    }

    private SkillMenu() {
    }

    /** False while the glyphs are not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!g.containsKey("skill/ui/sheet_2_1") || !g.containsKey("skill/ui/node_on") || !g.containsKey("skill/ui/edge_on_r120")
                || !g.containsKey("dex/ui/btn_green_100")
                || SkillCatalog.ALL.stream().anyMatch(s -> !g.containsKey(tab(s) + "_off") || !g.containsKey(tab(s) + "_join"))
                || SkillCatalog.ALL.stream().anyMatch(s -> !g.containsKey("skill/icon/" + s.icon()))) return false;
        player.playSound(player, Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.BLOCKS, 0.6f, 1.2f);
        show(coreUi, player, State.START);
        return true;
    }

    private static void show(CoreUi coreUi, Player player, State state) {
        if (!player.isOnline()) return;
        Skill skill = SkillCatalog.byId(state.skill());
        UUID id = player.getUniqueId();
        coreUi.open(player, build(coreUi.getGlyphs().all(), skill, SkillStore.of(id, skill), SkillStore.levels(id), kokonut(coreUi, player), state, new Actions() {
            public void go(Player p, State next) {
                if (!next.skill().equals(state.skill())) p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1.0f);
                show(coreUi, p, next);
            }
            public void invest(Player p, Node node) {
                if (SkillStore.learn(p.getUniqueId(), skill, node)) {
                    feedback(p, "「" + node.name() + "」 기술을 배웠습니다. 남은 포인트 " + SkillStore.of(p.getUniqueId(), skill).points(skill) + " P", true);
                } else feedback(p, "지금은 배울 수 없는 기술입니다.", false);
                show(coreUi, p, state.select(node.id()));
            }
            public void reset(Player p) { SkillMenu.reset(coreUi, p, skill, state); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** The kokonut balance from Core's non-blocking snapshot; -1 when Core is off or the snapshot is still loading. */
    private static long kokonut(CoreUi coreUi, Player player) {
        if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) return -1;
        try {
            return org.crebs.coreui.menu.kokonut.CoreBalance.of(player.getUniqueId())
                    .map(org.crebs.coreui.menu.kokonut.CoreBalance.Balance::kokonut).orElse(-1L);
        } catch (LinkageError olderCore) {
            return -1;
        }
    }

    /**
     * Resets every node of {@code skill} after taking {@link #RESET_COST} kokonut. Nothing to give back → no charge;
     * if the tree was emptied while the payment ran (another click), the fee is refunded.
     */
    private static void reset(CoreUi coreUi, Player player, Skill skill, State state) {
        UUID id = player.getUniqueId();
        if (SkillStore.of(id, skill).spent(skill) == 0) {
            show(coreUi, player, state.confirm(false));
            return;
        }
        if (!coreUi.getServer().getPluginManager().isPluginEnabled("Kokonut-Core")) {
            feedback(player, "재화 플러그인이 꺼져 있어서 지금은 초기화할 수 없습니다.", false);
            return;
        }
        try {
            org.crebs.coreui.menu.kokonut.SkillResets.charge(coreUi, player, RESET_COST, skill.name(), result -> {
                switch (result) {
                    case PAID -> {
                        if (SkillStore.of(id, skill).spent(skill) == 0) {
                            org.crebs.coreui.menu.kokonut.SkillResets.refund(coreUi, id, RESET_COST, skill.name());
                            if (player.isOnline()) feedback(player, "이미 초기화되어 있어서 코코넛을 돌려드렸습니다.", false);
                        } else {
                            int back = SkillStore.reset(id, skill);
                            if (player.isOnline()) feedback(player, skill.name() + " 기술을 모두 초기화하고 " + back + " P를 돌려받았습니다. (-"
                                    + RESET_COST + " 코코넛)", false);
                        }
                    }
                    case SHORT -> { if (player.isOnline()) feedback(player, "코코넛이 부족합니다. 초기화에는 코코넛 " + RESET_COST + "개가 필요합니다.", false); }
                    case ERROR -> { if (player.isOnline()) feedback(player, "결제 중 오류가 났습니다. 잠시 후 다시 시도해 주십시오.", false); }
                    case BUSY -> { return; }
                }
                if (player.isOnline() && coreUi.getSession(player).map(s -> s.getMenu().getId().equals(ID)).orElse(false)) {
                    show(coreUi, player, state.confirm(false));
                }
            });
        } catch (LinkageError olderCore) {
            feedback(player, "재화 플러그인 버전이 맞지 않아 초기화할 수 없습니다.", false);
        }
    }

    private static void feedback(Player p, String message, boolean good) {
        Messages.send(p, "[프로토타입] " + message);
        if (good) p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
        else p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 0.8f);
    }

    /**
     * One frame; pure apart from the callbacks, so offline checks and the preview tool can build it. {@code levels}:
     * every skill's level by id, for the tabs ({@code skill} is the open one, {@code pr} its progress).
     */
    static CoreMenu build(Map<String, Glyph> g, Skill skill, Progress pr, Map<String, Integer> levels, State state, Actions act) {
        return build(g, skill, pr, levels, -1, state, act);
    }

    /** {@code kokonut}: the player's balance for the 초기화 fee, -1 when unknown (then the click asks Core). */
    static CoreMenu build(Map<String, Glyph> g, Skill skill, Progress pr, Map<String, Integer> levels, long kokonut, State state,
                          Actions act) {
        BookCanvas c = new BookCanvas(g, ID, skill.name() + " 숙련도", HEIGHT);
        c.b.noScreenWarning().noHoverFrame();
        for (int row = 0; row < SHEET.length; row++) {
            for (int col = 0; col < 2; col++) c.image("skill/ui/sheet_" + row + "_" + col, col * 228, SHEET[row][0]);
        }
        tabs(c, skill, levels, state, act);
        c.close(act::close);
        header(c, skill, pr, kokonut, state, act);
        Node selected = skill.node(state.selected());
        if (selected == null) selected = skill.nodes().stream().filter(n -> pr.status(n) == Status.OPEN).findFirst().orElse(skill.nodes().getFirst());
        detail(c, skill, pr, selected, state, act);
        tree(c, skill, pr, selected, state, act);
        return c.build();
    }

    /**
     * Above the sheet, one 80 px tab per skill: icon, name and level. The open skill's tab is joined to the sheet; the
     * others are darker and open their skill.
     */
    private static void tabs(BookCanvas c, Skill open, Map<String, Integer> levels, State state, Actions act) {
        int x = TAB_X;
        for (Skill s : SkillCatalog.ALL) {
            boolean active = s.id().equals(open.id());
            String glyph = tab(s);
            Integer level = levels.get(s.id());
            c.image(active ? glyph : glyph + "_off", x, 0);
            c.item(s.icon(), x + 4, 2);
            c.text(s.name(), x + 22, 6, WHITE);
            if (level != null) c.right("Lv." + level, x + TAB_W - 4, 6, active ? WHITE : TAB_LEVEL);
            if (active) c.image(glyph + "_join", x + 1, 20);
            else c.click(x, 0, TAB_W, 20, p -> act.go(p, state.skill(s.id())),
                    HoverEvent.showText(Component.text(s.name() + " 숙련도" + (level == null ? "" : " · Lv. " + level))));
            x += TAB_STEP;
        }
    }

    /** Tab glyph of {@code skill}, one colour per skill ({@code tools/dex_glyphs.py}, {@code skill_glyphs}). */
    private static String tab(Skill skill) {
        return "skill/ui/tab_" + skill.id();
    }

    /**
     * Left: skill and level, XP bar, XP numbers and the point rule. At a promotion level whose quest is not done the
     * bar stays full and says that growth waits for the quest. Right: points to invest, the legend and 초기화: the
     * whole tree of this skill for {@link #RESET_COST} kokonut, asked once more (refused up front when the known
     * balance is short).
     */
    private static void header(BookCanvas c, Skill skill, Progress pr, long kokonut, State state, Actions act) {
        String title = skill.name() + " 숙련도";
        boolean max = pr.level() >= skill.maxLevel(), frozen = pr.promotionPending();
        int points = pr.points(skill);
        c.text(title, LEFT, TOP, INK);
        c.text("Lv. " + pr.level() + " / " + skill.maxLevel(), LEFT + c.width(title) + 6, TOP, GOLD);
        c.image("dex/ui/bar_200", LEFT, 43);
        int amount = max || frozen ? 198 : (int) Math.round(198 * Math.clamp(pr.xpNeed() <= 0 ? 0 : (double) pr.xp() / pr.xpNeed(), 0, 1));
        for (int piece = 128, cursor = LEFT + 1; piece >= 1; piece /= 2) {
            while (amount >= piece) {
                c.image("skill/ui/xp_" + piece, cursor, 44);
                cursor += piece;
                amount -= piece;
            }
        }
        if (frozen) c.text("승급 퀘스트 대기", LEFT, 51, RED);
        else c.text(max ? "최고 레벨" : NUMBER.format(pr.xp()) + " / " + NUMBER.format(pr.xpNeed()) + " XP", LEFT, 51, DIM);
        c.right(skill.levelsPerPoint() + "레벨당 1 P · 투자 " + pr.spent(skill) + " P", LEFT + PAGE, 51, DIM);

        c.text("보유 포인트", COL, TOP, INK);
        c.right(points + " P", PAGE_END, TOP, points > 0 ? GREEN : DIM);
        int spent = pr.spent(skill);
        boolean short_ = kokonut >= 0 && kokonut < RESET_COST;
        if (state.confirmReset() && spent > 0) {
            c.text(spent + " P 모두 초기화", COL, 41, RED);
            c.text("코코넛 " + RESET_COST + (short_ ? " (보유 " + kokonut + ")" : ""), COL, 52, short_ ? RED : DIM);
            c.button("paper", 36, "취소", PAGE_END - 76, 40, INK, p -> act.go(p, state.confirm(false)));
            c.button("paper", 36, "확인", PAGE_END - 36, 40, short_ ? DIM : RED, short_ ? null : act::reset,
                    short_ ? "코코넛이 부족합니다" : "코코넛 " + RESET_COST + "개를 내고 " + skill.name() + " 기술을 모두 초기화합니다");
        } else {
            int x = COL;
            for (String[] key : new String[][]{{"on", "습득"}, {"open", "가능"}, {"locked", "잠김"}}) {
                c.image("skill/ui/key_" + key[0], x, 46);
                c.text(key[1], x + 11, 46, DIM);
                x += 11 + c.width(key[1]) + 8;
            }
            c.button("paper", 52, "초기화", PAGE_END - 52, 40, spent > 0 ? INK : DIM, spent > 0 ? p -> act.go(p, state.confirm(true)) : null,
                    spent > 0 ? skill.name() + " 기술 전체 초기화 · 코코넛 " + RESET_COST : "초기화할 기술이 없습니다");
        }
    }

    private static int nodeX(Node n) { return ROOT_X + HALF_STEP * (n.h() - 6); }
    private static int nodeY(Node n) { return ROOT_Y + ROW_STEP * n.row(); }

    private static String label(Status s) {
        return switch (s) { case LEARNED -> "습득"; case OPEN -> "습득 가능"; case LOCKED -> "잠김"; };
    }

    /**
     * The tree under the detail: branch names with their invested points, connectors (the learned path last, so it
     * lies on top where two meet), the skill, the nodes and the selection ring over the chosen one.
     */
    private static void tree(BookCanvas c, Skill skill, Progress pr, Node selected, State state, Actions act) {
        Map<SkillCatalog.Branch, Integer> spent = pr.branchSpent(skill);
        for (Node n : skill.nodes()) {
            if (!n.requires().contains(SkillCatalog.HUB)) continue;
            String name = n.branch().label() + " · " + spent.getOrDefault(n.branch(), 0) + " P";
            c.centered(name, nodeX(n) - 32, NODE + 64, ROOT_Y + 14, BODY);
        }
        for (boolean lit : new boolean[]{false, true}) {
            for (Node n : skill.nodes()) {
                for (String req : n.requires()) {
                    if ((pr.has(n.id()) && pr.has(req)) == lit) edge(c, skill, n, req, lit ? "on" : "off");
                }
            }
        }
        c.image("skill/ui/hub", ROOT_X, ROOT_Y);
        icon(c, skill.icon(), ROOT_X + 2, ROOT_Y + 2, false);
        c.click(ROOT_X, ROOT_Y, NODE, NODE, p -> { }, HoverEvent.showText(Component.text(skill.name() + " 숙련도 · Lv. " + pr.level())));
        for (Node n : skill.nodes()) {
            Status s = pr.status(n);
            int x = nodeX(n), y = nodeY(n);
            c.image("skill/ui/node_" + switch (s) { case LEARNED -> "on"; case OPEN -> "open"; case LOCKED -> "locked"; }, x, y);
            if (n == selected) c.image("skill/ui/ring", x, y);
            icon(c, n.icon(), x + 2, y + 2, s == Status.LOCKED);
            c.click(x, y, NODE, NODE, p -> act.go(p, state.select(n.id())), HoverEvent.showText(Component.text(n.name() + " · " + label(s))));
        }
    }

    /**
     * The connector from {@code n}'s requirement (the root for {@link SkillCatalog#HUB}) down to {@code n}: straight,
     * or an elbow to the side, centre to centre. The elbows of one parent's children share their top half, which
     * draws the bracket. Gold ({@code on}) when both ends are learned.
     */
    private static void edge(BookCanvas c, Skill skill, Node n, String req, String state) {
        int px, py;
        if (SkillCatalog.HUB.equals(req)) {
            px = ROOT_X;
            py = ROOT_Y;
        } else {
            Node parent = skill.node(req);
            if (parent == null) return;
            px = nodeX(parent);
            py = nodeY(parent);
        }
        int dx = nodeX(n) - px;
        String name = "skill/ui/edge_" + state + "_" + (dx == 0 ? "v" + (nodeY(n) - py - NODE) : (dx > 0 ? "r" : "l") + Math.abs(dx));
        if (c.g.containsKey(name)) c.image(name, Math.min(px, nodeX(n)) + NODE / 2 - 1, py + NODE);
    }

    /** The 32 px icon of a vanilla item (the 16 px one when there is none), darkened when locked. */
    private static void icon(BookCanvas c, String item, int x, int y, boolean locked) {
        Glyph icon = c.g.get("skill/icon/" + item);
        if (icon == null) {
            c.item(item, x + 8, y + 9);
            return;
        }
        if (locked) c.b.glyph("skill-locked-" + x + "-" + y, icon).position(x, y).tint(LOCKED_TINT).add();
        else c.image(icon.id(), x, y);
    }

    /** ✔ or ✘ and one requirement line; returns the next line's y. */
    private static int requirement(BookCanvas c, boolean met, String text, int y) {
        c.image(met ? "skill/ui/check" : "skill/ui/cross", COL, y);
        c.fitted(text, COL + 11, y, COL_W - 11, met ? GREEN : RED);
        return y + 11;
    }

    /**
     * The selected node, under the header. Left: icon, name, branch, state, description and effect. Right: every
     * condition of the invest button with its own mark, the nodes it leads to (icons; the tree below names them) and
     * the invest button.
     */
    private static void detail(BookCanvas c, Skill skill, Progress pr, Node n, State state, Actions act) {
        Status s = pr.status(n);
        boolean affordable = pr.points(skill) >= n.cost();
        int y = DETAIL_Y;
        c.image("menu/ui/well", LEFT, y);
        icon(c, n.icon(), LEFT + 2, y + 2, false);
        c.fitted(n.name(), LEFT + 42, y + 2, PAGE - 42, INK);
        c.text(n.branch().label() + " · " + n.tier() + "단계 · 비용 " + n.cost() + " P", LEFT + 42, y + 14, DIM);
        switch (s) {
            case LEARNED -> c.text("습득 완료", LEFT + 42, y + 26, GOLD);
            case OPEN -> c.text(affordable ? "습득 가능" : "포인트 부족", LEFT + 42, y + 26, affordable ? GREEN : RED);
            case LOCKED -> c.text("잠김", LEFT + 42, y + 26, RED);
        }
        List<String> lines = c.wrap(n.description(), PAGE);
        for (int i = 0; i < lines.size() && i < 3; i++) c.text(lines.get(i), LEFT, y + 42 + i * 11, BODY);
        c.text("효과", LEFT, y + 80, INK);
        lines = c.wrap(n.effect(), PAGE);
        for (int i = 0; i < lines.size() && i < 2; i++) c.text(lines.get(i), LEFT, y + 92 + i * 11, GREEN);

        c.text("요구 조건", COL, y, INK);
        int ry = y + 12;
        for (String req : n.requires()) {
            Node parent = skill.node(req);
            if (parent != null) ry = requirement(c, pr.has(req), "「" + parent.name() + "」 습득", ry);
        }
        if (n.level() > 1) ry = requirement(c, pr.level() >= n.level(), "숙련도 Lv. " + n.level() + " 이상 (현재 " + pr.level() + ")", ry);
        if (s == Status.LEARNED) requirement(c, true, "포인트 " + n.cost() + " P 투자함", ry);
        else requirement(c, affordable, "포인트 " + n.cost() + " P (보유 " + pr.points(skill) + " P)", ry);

        // Next nodes: 20 px slots after the label (row y 126, items on y % 9 == 2).
        String nextLabel = "이어지는 기술";
        c.text(nextLabel, COL, y + 60, INK);
        List<Node> next = skill.children(n);
        if (next.isEmpty()) c.text("마지막 기술", COL + c.width(nextLabel) + 8, y + 60, DIM);
        int sx = COL + c.width(nextLabel) + 8;
        for (Node child : next) {
            Status cs = pr.status(child);
            c.image("dex/ui/slot_normal", sx, y + 54);
            c.item(child.icon(), sx + 2, y + 56);
            c.click(sx, y + 54, 20, 20, p -> act.go(p, state.select(child.id())),
                    HoverEvent.showText(Component.text(child.name() + " · " + label(cs))));
            sx += 23;
        }

        int by = y + 78, bx = PAGE_END - 100;
        String price = n.cost() + " P 투자";
        if (s == Status.LEARNED) {
            c.text("이미 배운 기술입니다", COL, by + 6, DIM);
            c.button("off", 100, "습득 완료", bx, by, DIM, null);
        } else if (s == Status.LOCKED) {
            c.text("요구 조건이 남았습니다", COL, by + 6, RED);
            c.button("off", 100, "잠김", bx, by, DIM, null);
        } else if (!affordable) {
            c.text("포인트가 부족합니다", COL, by + 6, RED);
            c.button("off", 100, price, bx, by, DIM, null);
        } else {
            c.text("보유 " + pr.points(skill) + " P → " + (pr.points(skill) - n.cost()) + " P", COL, by + 6, DIM);
            c.button("green", 100, price, bx, by, WHITE, p -> act.invest(p, n));
        }
    }
}
