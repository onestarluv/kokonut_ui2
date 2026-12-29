package org.crebs.coreui.menu.skill;

import kr.gomsv.kokonutCore.api.skill.SkillProgress;
import kr.gomsv.kokonutCore.api.skill.SkillRules;
import kr.gomsv.kokonutCore.api.skill.SkillService;
import kr.gomsv.kokonutCore.api.skill.SkillType;
import kr.gomsv.kokonutCore.api.skill.Skills;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.style.Skin;
import org.crebs.coreui.menu.skill.SkillCatalog.Node;
import org.crebs.coreui.menu.skill.SkillCatalog.Skill;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/**
 * Skill (숙련도) screen, {@code /coreui skill}. The title line names the five skills with their levels and, at its right
 * end, the two pages of the open skill; both start with its level and XP bar. 기술: 초기화; the selected node with its
 * requirements and the choose button; the two choices (A · B at Lv. 50, one of the chosen branch's two skills at
 * Lv. 100) as a small tree. 보상: the ten level rewards. A frame shows the state (blue = chosen or taken, white rim =
 * can be, plain = locked), the white corners the selection.
 * <p>
 * Progress comes from Kokonut-Core ({@link SkillService}); only load this class while Core is enabled. Choosing waits
 * for {@code choices-open} in Core's {@code skills.yml}, because the skills have no names or effects yet
 * ({@link SkillCatalog}), and chosen skills do not change the game.
 * <p>
 * The menu is taller than the others, so it shows no "화면이 작아요" banner and no hover frames (those are placed
 * for an unscrolled dialog): a small screen scrolls it. Nodes are 36 px with the 32 px icon inside, rows 45 px apart from y 198, columns 30 px per
 * half step; connector glyphs exist for those steps only ({@code tools/dex_glyphs.py}, {@code skill_glyphs}). Nothing
 * may cross the field's seam (y 198): the lower tile would paint over it.
 */
public final class SkillMenu {
    static final String ID = "kokonut-skill";
    /** Canvas height below the head room (342 px with it); the dialog scrolls when the screen is shorter. */
    static final int HEIGHT = 342 - Skin.HEAD_ROOM;
    /** Node frame size, the skill at the top (row 0) and the row and half-column steps of the tree. */
    private static final int NODE = 36, ROOT_X = 210, ROOT_Y = 198, ROW_STEP = 45, HALF_STEP = 30;
    /** The right column of the header and detail (the left one is {@link BookCanvas#LEFT}); both 201 px wide. */
    private static final int COL = 240, COL_W = 201, PAGE_END = COL + COL_W;
    /** The selected node's block or the first rewards, under the header line (y 66). */
    private static final int DETAIL_Y = 72;
    /** Right end of the page names 기술 · 보상 in the title line, left of the close cross. */
    private static final int PAGES_END = 417;
    /** 초기화 fee in kokonut: a skill's choices are only reset together ({@code menu/kokonut/SkillResets}). */
    static final long RESET_COST = 50;
    private static final TextColor LOCKED_TINT = TextColor.color(0x7A828A);

    enum Status { CHOSEN, OPEN, LOCKED }

    /**
     * {@code skill}: id of the open skill; {@code selected}: option shown in the detail (null: the first one that can
     * be chosen); {@code confirmReset}: 초기화 asked once; {@code rewards}: the 보상 page instead of 기술.
     */
    record State(String skill, String selected, boolean confirmReset, boolean rewards) {
        static final State START = new State(SkillCatalog.ALL.getFirst().id(), null, false, false);

        State select(String option) { return new State(skill, option, false, rewards); }
        State confirm(boolean ask) { return new State(skill, selected, ask, rewards); }
        /** Another skill's tab, on the same page. */
        State skill(String id) { return new State(id, null, false, rewards); }
        State page(boolean rewards) { return new State(skill, selected, false, rewards); }
    }

    /** {@code kokonut}: the balance for the 초기화 fee, -1 when unknown; {@code choicesOpen}: skills can be chosen. */
    record View(Map<SkillType, SkillProgress> progress, long kokonut, boolean choicesOpen) {
    }

    interface Actions {
        void go(Player p, State next);
        void choose(Player p, Node node);
        void reset(Player p);
        void close(Player p);
    }

    private SkillMenu() {
    }

    /** False while the glyphs are not loaded (pack still generating or an older pack on the server). */
    public static boolean open(CoreUi coreUi, Player player) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.TALL) || !g.containsKey("skill/ui/node_on") || !g.containsKey("skill/ui/edge_on_r120")
                || !g.containsKey("dex/ui/btn_green_100")
                || SkillCatalog.ALL.stream().anyMatch(s -> !g.containsKey("skill/icon/" + s.icon()))) return false;
        player.playSound(player, Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.BLOCKS, 0.6f, 1.2f);
        if (!show(coreUi, player, State.START)) feedback(player, "숙련도를 불러오는 중입니다. 잠시 뒤에 다시 열어 주십시오.", false);
        return true;
    }

    /** False when the progress is not loaded (yet). */
    private static boolean show(CoreUi coreUi, Player player, State state) {
        if (!player.isOnline()) return true;
        UUID id = player.getUniqueId();
        SkillService service = Skills.service();
        Optional<Map<SkillType, SkillProgress>> progress = service == null ? Optional.empty() : service.progress(id);
        if (progress.isEmpty()) return false;
        Skill skill = SkillCatalog.byId(state.skill());
        coreUi.open(player, build(coreUi.getGlyphs().all(), new View(progress.get(), kokonut(coreUi, player), service.choicesOpen()), state, new Actions() {
            public void go(Player p, State next) {
                if (!next.skill().equals(state.skill()) || next.rewards() != state.rewards()) p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1.0f);
                show(coreUi, p, next);
            }
            public void choose(Player p, Node node) {
                service.choose(p.getUniqueId(), skill.type(), node.option()).whenComplete((done, error) -> later(coreUi, p, () -> {
                    if (error != null) {
                        coreUi.getLogger().log(java.util.logging.Level.WARNING, "Skill choice failed for " + p.getUniqueId(), error);
                        feedback(p, "선택을 저장하지 못했습니다. 잠시 후 다시 시도해 주십시오.", false);
                    } else if (done) feedback(p, "「" + node.name() + "」을(를) 골랐습니다.", true);
                    else feedback(p, "지금은 고를 수 없는 기술입니다.", false);
                    redraw(coreUi, p, state.select(node.option()));
                }));
            }
            public void reset(Player p) { SkillMenu.reset(coreUi, p, skill, state); }
            public void close(Player p) { coreUi.close(p); }
        }));
        return true;
    }

    private static void later(CoreUi coreUi, Player player, Runnable then) {
        if (coreUi.isEnabled()) Bukkit.getScheduler().runTask(coreUi, () -> { if (player.isOnline()) then.run(); });
    }

    /** After a save: only while this menu is still open. */
    private static void redraw(CoreUi coreUi, Player player, State state) {
        if (coreUi.getSession(player).map(s -> s.getMenu().getId().equals(ID)).orElse(false)) show(coreUi, player, state);
    }

    /** The kokonut balance from Core's non-blocking snapshot; -1 while it is still loading. */
    private static long kokonut(CoreUi coreUi, Player player) {
        return org.crebs.coreui.menu.kokonut.CoreBalance.of(player.getUniqueId())
                .map(org.crebs.coreui.menu.kokonut.CoreBalance.Balance::kokonut).orElse(-1L);
    }

    /**
     * Resets both choices of {@code skill}: {@link #RESET_COST} kokonut is taken first and given back when the reset
     * was not saved. Nothing chosen → no charge.
     */
    private static void reset(CoreUi coreUi, Player player, Skill skill, State state) {
        UUID id = player.getUniqueId();
        SkillService service = Skills.service();
        if (service == null || service.progress(id).map(p -> p.get(skill.type()).chosen() == 0).orElse(true)) {
            show(coreUi, player, state.confirm(false));
            return;
        }
        org.crebs.coreui.menu.kokonut.SkillResets.reset(coreUi, player, RESET_COST, skill.name(), () -> service.reset(id, skill.type()), result -> {
            if (!player.isOnline()) return;
            feedback(player, switch (result.status()) {
                case DONE -> skill.name() + "에서 고른 기술 " + result.points() + "개를 초기화했습니다. (-" + RESET_COST + " 코코넛)";
                case SHORT -> "코코넛이 부족합니다. 초기화에는 코코넛 " + RESET_COST + "개가 필요합니다.";
                case NOTHING -> "이미 초기화되어 있어서 코코넛을 돌려드렸습니다.";
                case PAY_FAILED -> "결제 중 오류가 났습니다. 잠시 후 다시 시도해 주십시오.";
                case SAVE_FAILED -> "초기화를 저장하지 못해 코코넛을 돌려드렸습니다. 잠시 후 다시 시도해 주십시오.";
                case REFUND_FAILED -> "초기화하지 못했고 코코넛도 돌려드리지 못했습니다. 관리자에게 문의해 주십시오.";
            }, false);
            redraw(coreUi, player, state.confirm(false));
        });
    }

    private static void feedback(Player p, String message, boolean good) {
        Messages.send(p, message);
        if (good) p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.5f, 1.2f);
        else p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 0.8f);
    }

    static Status status(SkillProgress pr, Node n) {
        return pr.has(n.option()) ? Status.CHOSEN : pr.canChoose(n.option()) ? Status.OPEN : Status.LOCKED;
    }

    /** One frame; pure apart from the callbacks, so offline checks and the preview tool can build it. */
    static CoreMenu build(Map<String, Glyph> g, View view, State state, Actions act) {
        Skill skill = SkillCatalog.byId(state.skill());
        SkillProgress pr = view.progress().get(skill.type());
        BookCanvas c = new BookCanvas(g, ID, skill.name() + " 숙련도", Skin.WIDTH, HEIGHT);
        c.b.noScreenWarning().noHoverFrame();
        c.chrome(Skin.Field.TALL, act::close, tabs(skill, view.progress(), state, act));
        pages(c, state, act);
        header(c, skill, pr);
        if (state.rewards()) {
            rewards(c, pr);
            return c.build();
        }
        choices(c, skill, pr, view.kokonut(), state, act);
        Node selected = skill.node(state.selected());
        if (selected == null) selected = skill.nodes().stream().filter(n -> status(pr, n) == Status.OPEN).findFirst().orElse(skill.nodes().getFirst());
        detail(c, skill, pr, selected, view.choicesOpen(), state, act);
        tree(c, skill, pr, selected, state, act);
        return c.build();
    }

    /** One name and level per skill in the title line; a click opens that skill. */
    private static Skin.Tab[] tabs(Skill open, Map<SkillType, SkillProgress> progress, State state, Actions act) {
        return SkillCatalog.ALL.stream().map(s -> new Skin.Tab(s.name() + " Lv." + progress.get(s.type()).level(),
                        s.id().equals(open.id()) ? null : p -> act.go(p, state.skill(s.id()))))
                .toArray(Skin.Tab[]::new);
    }

    /** 기술 and 보상 at the right end of the title line; a click opens the other one. */
    private static void pages(BookCanvas c, State state, Actions act) {
        int x = PAGES_END;
        for (boolean rewards : new boolean[]{true, false}) {
            String name = rewards ? "보상" : "기술";
            int width = c.width(name);
            x -= width;
            boolean open = rewards == state.rewards();
            c.text(name, x, Skin.TAB_Y, open ? INK : DIM);
            if (open) Skin.line(c.b, c.g, "pageline", x, Skin.TAB_LINE_Y, width);
            else c.click(x - 5, 8, width + 10, 18, p -> act.go(p, state.page(rewards)), null);
            x -= 14;
        }
    }

    /**
     * Left, on both pages: skill and level, XP bar and numbers. While the promotion quest is not done the bar stays full
     * and says that growth waits for it.
     */
    private static void header(BookCanvas c, Skill skill, SkillProgress pr) {
        String title = skill.name() + " 숙련도";
        boolean max = pr.level() >= SkillRules.MAX_LEVEL, frozen = pr.promotionPending();
        c.text(title, LEFT, TOP, INK);
        c.text("Lv. " + pr.level() + " / " + SkillRules.MAX_LEVEL, LEFT + c.width(title) + 6, TOP, GOLD);
        c.image("dex/ui/bar_200", LEFT, 43);
        int amount = max || frozen ? 198 : (int) Math.round(198 * Math.clamp(pr.xpNeed() <= 0 ? 0 : (double) pr.xpInLevel() / pr.xpNeed(), 0, 1));
        for (int piece = 128, cursor = LEFT + 1; piece >= 1; piece /= 2) {
            while (amount >= piece) {
                c.image("skill/ui/xp_" + piece, cursor, 44);
                cursor += piece;
                amount -= piece;
            }
        }
        if (frozen) c.text("승급 퀘스트 대기", LEFT, 51, RED);
        else c.text(max ? "최고 레벨" : NUMBER.format(pr.xpInLevel()) + " / " + NUMBER.format(pr.xpNeed()) + " XP", LEFT, 51, DIM);
        c.right("승급 " + SkillRules.PROMOTIONS.get(0) + " · " + SkillRules.PROMOTIONS.get(1) + "레벨", LEFT + PAGE, 51, DIM);
    }

    /**
     * Right of the header: how many skills are chosen, the legend and 초기화, asked once more (refused up front when the
     * known balance is short).
     */
    private static void choices(BookCanvas c, Skill skill, SkillProgress pr, long kokonut, State state, Actions act) {
        int chosen = pr.chosen();
        c.text("고른 기술", COL, TOP, INK);
        c.right(chosen + " / 2", PAGE_END, TOP, chosen > 0 ? GREEN : DIM);
        boolean short_ = kokonut >= 0 && kokonut < RESET_COST;
        if (state.confirmReset() && chosen > 0) {
            c.text("기술 " + chosen + "개 초기화", COL, 41, RED);
            c.text("코코넛 " + RESET_COST + (short_ ? " (보유 " + kokonut + ")" : ""), COL, 52, short_ ? RED : DIM);
            c.button("paper", 36, "취소", PAGE_END - 76, 40, INK, p -> act.go(p, state.confirm(false)));
            c.button("paper", 36, "확인", PAGE_END - 36, 40, short_ ? DIM : RED, short_ ? null : act::reset,
                    short_ ? "코코넛이 부족합니다" : "코코넛 " + RESET_COST + "개를 내고 " + skill.name() + " 에서 고른 기술을 모두 초기화합니다");
        } else {
            int x = COL;
            for (String[] key : new String[][]{{"on", "선택"}, {"open", "가능"}, {"locked", "잠김"}}) {
                c.image("skill/ui/key_" + key[0], x, 46);
                c.text(key[1], x + 11, 46, DIM);
                x += 11 + c.width(key[1]) + 8;
            }
            c.button("paper", 52, "초기화", PAGE_END - 52, 40, chosen > 0 ? INK : DIM, chosen > 0 ? p -> act.go(p, state.confirm(true)) : null,
                    chosen > 0 ? skill.name() + " 기술 전체 초기화 · 코코넛 " + RESET_COST : "초기화할 기술이 없습니다");
        }
    }

    private static int nodeX(Node n) { return ROOT_X + HALF_STEP * (n.h() - 6); }
    private static int nodeY(Node n) { return ROOT_Y + ROW_STEP * n.row(); }

    private static String label(Status s) {
        return switch (s) { case CHOSEN -> "선택함"; case OPEN -> "선택 가능"; case LOCKED -> "잠김"; };
    }

    /** The two choices under the detail; the chosen path's connectors last, so they lie on top where two meet. */
    private static void tree(BookCanvas c, Skill skill, SkillProgress pr, Node selected, State state, Actions act) {
        for (Node n : skill.nodes()) if (n.parent() == null) c.centered(n.name(), nodeX(n) - 32, NODE + 64, ROOT_Y + 14, BODY);
        for (boolean lit : new boolean[]{false, true}) {
            for (Node n : skill.nodes()) if (pr.has(n.option()) == lit) edge(c, skill, n, lit ? "on" : "off");
        }
        c.image("skill/ui/hub", ROOT_X, ROOT_Y);
        icon(c, skill.icon(), ROOT_X + 2, ROOT_Y + 2, false);
        c.click(ROOT_X, ROOT_Y, NODE, NODE, p -> { }, HoverEvent.showText(Component.text(skill.name() + " 숙련도 · Lv. " + pr.level())));
        for (int level : SkillRules.PROMOTIONS) c.centered("Lv. " + level, ROOT_X - 12, NODE + 24, ROOT_Y + ROW_STEP * (level / 50) + 14, DIM);
        for (Node n : skill.nodes()) {
            Status s = status(pr, n);
            int x = nodeX(n), y = nodeY(n);
            c.image("skill/ui/node_" + switch (s) { case CHOSEN -> "on"; case OPEN -> "open"; case LOCKED -> "locked"; }, x, y);
            if (n == selected) c.image("skill/ui/ring", x, y);
            icon(c, n.icon(), x + 2, y + 2, s == Status.LOCKED);
            c.click(x, y, NODE, NODE, p -> act.go(p, state.select(n.option())), HoverEvent.showText(Component.text(n.name() + " · " + label(s))));
        }
    }

    /** The 보상 page: a reward every 10 levels, 50 at the foot of the left column. Their contents are not decided, so they are only listed. */
    private static void rewards(BookCanvas c, SkillProgress pr) {
        c.text("받은 보상", COL, TOP, INK);
        c.right(pr.claimed().size() + " / 10", PAGE_END, TOP, pr.claimed().isEmpty() ? DIM : GREEN);
        c.text("보상 내용 준비 중", COL, 46, DIM);
        for (int i = 0; i < 10; i++) {
            int level = (i + 1) * 10, x = i < 5 ? LEFT : COL, y = DETAIL_Y + i % 5 * ROW_STEP;
            boolean claimed = pr.claimed().contains(level), reached = pr.level() >= level;
            c.image("skill/ui/node_" + (claimed ? "on" : reached ? "open" : "locked"), x, y);
            icon(c, "bundle", x + 2, y + 2, !claimed && !reached);
            c.text("Lv. " + level, x + 42, y + 9, INK);
            c.text(claimed ? "받음" : reached ? "달성" : "잠김", x + 42, y + 20, claimed ? GOLD : reached ? GREEN : DIM);
        }
    }

    /** The connector from {@code n}'s parent (the skill itself for a first choice) down to {@code n}, centre to centre. */
    private static void edge(BookCanvas c, Skill skill, Node n, String state) {
        Node parent = skill.node(n.parent());
        int px = parent == null ? ROOT_X : nodeX(parent), py = parent == null ? ROOT_Y : nodeY(parent), dx = nodeX(n) - px;
        c.image("skill/ui/edge_" + state + "_" + (dx > 0 ? "r" : "l") + Math.abs(dx), Math.min(px, nodeX(n)) + NODE / 2 - 1, py + NODE);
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
     * The selected node, under the header. Left: icon, name, state, description and effect. Right: every condition
     * with its own mark, the nodes it leads to and the choose button.
     */
    private static void detail(BookCanvas c, Skill skill, SkillProgress pr, Node n, boolean choicesOpen, State state, Actions act) {
        Status s = status(pr, n);
        int y = DETAIL_Y;
        c.image("menu/ui/well", LEFT, y);
        icon(c, n.icon(), LEFT + 2, y + 2, false);
        c.fitted(n.name(), LEFT + 42, y + 2, PAGE - 42, INK);
        c.text(n.level() + "레벨 선택", LEFT + 42, y + 14, DIM);
        c.text(label(s), LEFT + 42, y + 25, switch (s) { case CHOSEN -> GOLD; case OPEN -> GREEN; case LOCKED -> RED; });
        List<String> lines = c.wrap(n.description(), PAGE);
        for (int i = 0; i < lines.size() && i < 3; i++) c.text(lines.get(i), LEFT, y + 42 + i * 11, BODY);
        c.text("효과", LEFT, y + 79, INK);
        lines = c.wrap(n.effect(), PAGE);
        for (int i = 0; i < lines.size() && i < 2; i++) c.text(lines.get(i), LEFT, y + 92 + i * 11, GREEN);

        c.text("요구 조건", COL, y, INK);
        int ry = requirement(c, pr.level() >= n.level(), "숙련도 Lv. " + n.level() + " 이상 (현재 " + pr.level() + ")", y + 12);
        if (SkillRules.CHOICE_NEEDS_PROMOTION) ry = requirement(c, pr.promoted() >= n.level(), n.level() + "레벨 승급 퀘스트 완료", ry);
        Node parent = skill.node(n.parent());
        if (parent != null) ry = requirement(c, pr.has(parent.option()), "「" + parent.name() + "」 선택", ry);
        Node other = skill.node(parent == null ? pr.first() : pr.second());
        if (other != null && other != n) requirement(c, false, "이미 「" + other.name() + "」을(를) 골랐습니다", ry);

        // Next nodes: 20 px slots after the label (row y 126, items on y % 9 == 2).
        List<Node> next = skill.children(n);
        if (!next.isEmpty()) {
            String nextLabel = "이어지는 기술";
            c.text(nextLabel, COL, y + 60, INK);
            int sx = COL + c.width(nextLabel) + 8;
            for (Node child : next) {
                c.image("dex/ui/slot_normal", sx, y + 54);
                c.item(child.icon(), sx + 2, y + 56);
                c.click(sx, y + 54, 20, 20, p -> act.go(p, state.select(child.option())),
                        HoverEvent.showText(Component.text(child.name() + " · " + label(status(pr, child)))));
                sx += 23;
            }
        }

        int by = y + 78, bx = PAGE_END - 100;
        if (s == Status.CHOSEN) c.button("off", 100, "선택함", bx, by, DIM, null);
        else if (!choicesOpen) c.button("off", 100, "준비 중", bx, by, DIM, null);
        else if (s == Status.LOCKED) c.button("off", 100, "잠김", bx, by, DIM, null);
        else c.button("green", 100, "이 기술 선택", bx, by, WHITE, p -> act.choose(p, n));
    }
}
