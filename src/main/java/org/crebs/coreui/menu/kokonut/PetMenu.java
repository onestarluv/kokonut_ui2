package org.crebs.coreui.menu.kokonut;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.render.TextWidths;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.crebs.coreui.menu.style.Skin.*;

/**
 * Kokonut_Pets (MCPets fork) pet screen, opened by {@code /펫} and by right-clicking your own pet ({@link Pets}).
 *
 * Left: the pets you may summon, each row with its face, grade (fixed per pet kind, Core item rarity), level and state.
 * Right: the chosen pet itself, moving ({@link DressingRoom#pet}), between its name on one side and grade, level and state
 * on the other; under it 체력 and 경험치 bars, the four modifiers, auto pickup, the description, the pet's own actions (이름 ·
 * 스킨 · 가방 · 탑승 · 신호봉, usable while summoned) and 소환 / 회수.
 * Everything that changes a pet stays in Kokonut_Pets ({@link Catalog}).
 */
public final class PetMenu {
    static final String ID = "kokonut-pets";
    static final int ROWS = 8, DESC_LINES = 2;
    private static final int LEFT = 15, RIGHT = 240, PAGE = 200, TOP = 31, BUTTON_Y = 258, OPTION_Y = 232;
    private static final int ROW_Y = 41, ROW_H = 27, GROUND = 149, STATS_Y = 169;
    /** For a pet whose model is not in the pack (pack/PetGlyphs). */
    static final String ICON = "wolf_spawn_egg";
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final DecimalFormat NUMBER = new DecimalFormat("#,##0.#");

    enum Status { READY, DEAD, REVOKED }

    /** {@code level}: the level name (Lv.1 …); {@code next} null at the last level. */
    record Stats(Component level, Component next, double health, double maxHealth, double regeneration,
                 int damage, int resistance, int power, double experience, double levelStart, double levelEnd) {
        boolean maxLevel() {
            return next == null;
        }
    }

    /**
     * One pet as drawn. {@code rarity} is the pet's grade label in its Core item rarity colour (same as fish), may be
     * null; {@code nickname} and {@code stats} may be null.
     */
    record Pet(String id, String icon, Component rarity, Component name, Component nickname, List<Component> description, boolean active,
               Status status, int timeLeft, Stats stats, int pickup,
               boolean nameable, boolean skins, boolean inventory, boolean mountable, boolean signals) {
        String plain() {
            return PLAIN.serialize(name);
        }

        /** What the player calls it. */
        String called() {
            return nickname == null ? plain() : PLAIN.serialize(nickname);
        }

        String key() {
            return org.crebs.coreui.pack.PetGlyphs.key(id);
        }
    }

    /** What the screen needs from Kokonut_Pets. Actions on a pet need it summoned; they return false otherwise. */
    interface Catalog {
        List<Pet> pets(Player player);
        /** Summons; Kokonut_Pets reports the outcome in chat. */
        void summon(Player player, String id);
        boolean revoke(Player player, String id);
        /** Sets the name typed in the rename dialog (empty clears it); Kokonut_Pets checks it and reports in chat. */
        boolean setName(Player player, String id, String name);
        /** Longest name Kokonut_Pets accepts. */
        int maxNameLength();
        /** Kokonut_Pets' skin chest. */
        boolean skins(Player player, String id);
        /** The pet's storage chest. */
        boolean inventory(Player player, String id);
        boolean mount(Player player, String id);
        boolean signalStick(Player player, String id);
    }

    record View(List<Pet> pets, Pet selected, int page) {
        int pages() {
            return Math.max(1, (pets.size() + ROWS - 1) / ROWS);
        }
    }

    private record State(int page, String selected) { }

    /** The pet's own actions, in button order. */
    enum Option {
        NAME("이름"), SKIN("스킨"), BAG("가방"), RIDE("탑승"), STICK("신호봉");
        final String label;
        Option(String label) { this.label = label; }

        boolean has(Pet p) {
            return switch (this) {
                case NAME -> p.nameable();
                case SKIN -> p.skins();
                case BAG -> p.inventory();
                case RIDE -> p.mountable();
                case STICK -> p.signals();
            };
        }
    }

    interface Actions {
        void select(Player p, Pet pet);
        void page(Player p, int page);
        void summon(Player p, Pet pet);
        void revoke(Player p, Pet pet);
        void option(Player p, Pet pet, Option option);
        /** The pet's auto pickup settings (mode and item list). */
        void pickup(Player p, Pet pet);
        void close(Player p);
    }

    private PetMenu() {
    }

    /** False while the book glyphs are not loaded (Kokonut_Pets then opens its chest menu). {@code select} may be null. */
    public static boolean open(CoreUi coreUi, Catalog catalog, Player player, String select) {
        var g = coreUi.getGlyphs().all();
        if (!ready(g, Field.TWO) || !g.containsKey("dex/ui/bar_100") || !g.containsKey("wear/ground")) return false;
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.MASTER, 0.6f, 1f);
        int page = 0;
        if (select != null) {
            List<Pet> pets = catalog.pets(player);
            for (int i = 0; i < pets.size(); i++) if (pets.get(i).id().equals(select)) page = i / ROWS;
        }
        show(coreUi, catalog, player, new State(page, select));
        return true;
    }

    private static void show(CoreUi coreUi, Catalog catalog, Player player, State state) {
        if (!player.isOnline()) return;
        List<Pet> pets = catalog.pets(player);
        int page = Math.clamp(state.page(), 0, Math.max(1, (pets.size() + ROWS - 1) / ROWS) - 1);
        Pet selected = pick(pets, page, state.selected());
        State now = new State(page, selected == null ? null : selected.id());
        coreUi.open(player, build(coreUi.getGlyphs().all(), new View(pets, selected, page), new Actions() {
            public void select(Player p, Pet pet) { show(coreUi, catalog, p, new State(now.page(), pet.id())); }
            public void page(Player p, int to) { show(coreUi, catalog, p, new State(to, null)); }
            public void summon(Player p, Pet pet) {
                catalog.summon(p, pet.id());
                later(coreUi, () -> show(coreUi, catalog, p, now));
            }
            public void revoke(Player p, Pet pet) {
                if (!catalog.revoke(p, pet.id())) org.crebs.coreui.Messages.send(p, "이 펫은 소환 중이 아닙니다.");
                later(coreUi, () -> show(coreUi, catalog, p, now));
            }
            public void option(Player p, Pet pet, Option option) {
                if (option == Option.NAME) {
                    if (!pet.active()) { notSummoned(p); return; }
                    askName(coreUi, catalog, p, pet, () -> show(coreUi, catalog, p, now));
                    return;
                }
                switch (option) {
                    case STICK -> {
                        if (!catalog.signalStick(p, pet.id())) notSummoned(p);
                        later(coreUi, () -> show(coreUi, catalog, p, now));
                    }
                    default -> {
                        // Chat input, chests and riding replace the dialog.
                        coreUi.close(p);
                        later(coreUi, () -> {
                            if (!p.isOnline()) return;
                            boolean done = switch (option) {
                                case NAME -> true;
                                case SKIN -> catalog.skins(p, pet.id());
                                case BAG -> catalog.inventory(p, pet.id());
                                case RIDE -> catalog.mount(p, pet.id());
                                case STICK -> true;
                            };
                            if (!done) notSummoned(p);
                        });
                    }
                }
            }
            public void pickup(Player p, Pet pet) {
                if (!(catalog instanceof PetPickupMenu.Catalog settings)) return;
                PetPickupMenu.open(coreUi, settings, p, pet.id(), pet.plain(), pet.pickup(),
                        q -> show(coreUi, catalog, q, now));
            }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** Rename dialog: one text field with the current name; 확인 applies, 취소 goes back to the pet screen. */
    private static void askName(CoreUi coreUi, Catalog catalog, Player player, Pet pet, Runnable back) {
        coreUi.removeSession(player);
        var once = net.kyori.adventure.text.event.ClickCallback.Options.builder().uses(1).lifetime(java.time.Duration.ofMinutes(10)).build();
        String current = pet.nickname() == null ? "" : PLAIN.serialize(pet.nickname());
        int max = Math.max(1, catalog.maxNameLength());
        var confirm = io.papermc.paper.registry.data.dialog.ActionButton.builder(Component.text("확인")).width(100)
                .action(io.papermc.paper.registry.data.dialog.action.DialogAction.customClick((response, audience) -> onMain(coreUi, () -> {
                    String name = java.util.Objects.requireNonNullElse(response.getText("name"), "");
                    catalog.setName(player, pet.id(), name);
                    later(coreUi, back);
                }), once)).build();
        var cancel = io.papermc.paper.registry.data.dialog.ActionButton.builder(Component.text("취소")).width(100)
                .action(io.papermc.paper.registry.data.dialog.action.DialogAction.customClick((response, audience) -> onMain(coreUi, back), once)).build();
        player.showDialog(io.papermc.paper.dialog.Dialog.create(builder -> builder.empty()
                .base(io.papermc.paper.registry.data.dialog.DialogBase.builder(Component.text(pet.plain() + " 이름"))
                        .canCloseWithEscape(true).pause(false)
                        .afterAction(io.papermc.paper.registry.data.dialog.DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(Component.text(
                                "최대 " + max + "자 · 비우면 이름 삭제"), 240)))
                        .inputs(List.of(io.papermc.paper.registry.data.dialog.input.DialogInput.text("name", Component.text("이름"))
                                .initial(current.length() > max ? current.substring(0, max) : current).maxLength(max).width(200).build()))
                        .build())
                .type(io.papermc.paper.registry.data.dialog.type.DialogType.confirmation(confirm, cancel))));
    }

    private static void onMain(CoreUi coreUi, Runnable task) {
        if (org.bukkit.Bukkit.isPrimaryThread()) task.run();
        else org.bukkit.Bukkit.getScheduler().runTask(coreUi, task);
    }

    private static void notSummoned(Player p) {
        org.crebs.coreui.Messages.send(p, "펫을 소환해야 쓸 수 있습니다.");
    }

    /** Next tick: Kokonut_Pets spawns and revokes on the main thread, so the redraw sees the new state. */
    private static void later(CoreUi coreUi, Runnable task) {
        coreUi.getServer().getScheduler().runTask(coreUi, task);
    }

    /** The kept selection if still listed, else the first summoned pet on this page, else the page's first row. */
    static Pet pick(List<Pet> pets, int page, String wanted) {
        if (wanted != null) for (Pet p : pets) if (p.id().equals(wanted)) return p;
        List<Pet> rows = pets.subList(Math.min(pets.size(), page * ROWS), Math.min(pets.size(), (page + 1) * ROWS));
        for (Pet p : rows) if (p.active()) return p;
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** 소환 중 / 대기 / 부활 12초 / 재소환 12초. */
    static String state(Pet p) {
        if (p.status() == Status.DEAD) return "부활 " + p.timeLeft() + "초";
        if (p.status() == Status.REVOKED) return "재소환 " + p.timeLeft() + "초";
        return p.active() ? "소환 중" : "대기";
    }

    private static TextColor stateColor(Pet p) {
        if (p.status() != Status.READY) return RED;
        return p.active() ? GREEN : DIM;
    }

    /** One frame; pure apart from the callbacks, so tests and the offline preview can build it with sample data. */
    static CoreMenu build(Map<String, Glyph> g, View v, Actions act) {
        TitleMenu.Canvas c = new TitleMenu.Canvas(g, ID, "펫");
        c.chrome(act::close, Tab.open("펫"));

        list(c, v, act);
        Pet s = v.selected();
        if (s == null) return c.b.build();
        stage(c, s);
        int y = s.stats() == null ? STATS_Y : stats(c, s.stats());
        if (s.pickup() > 0) {
            pickup(c, s, y, act);
            y += 13;
        }
        description(c, s, rows(s, y));
        options(c, s, act);
        main(c, s, act);
        return c.b.build();
    }

    /** Left: pets with face, grade, level and state. */
    private static void list(TitleMenu.Canvas c, View v, Actions act) {
        long active = v.pets().stream().filter(Pet::active).count();
        c.text("내 펫", LEFT, TOP, INK);
        c.right(active > 0 ? "소환 " + active + " · 전체 " + v.pets().size() : "전체 " + v.pets().size(), LEFT + PAGE, TOP, DIM);
        if (v.pets().isEmpty()) c.centered("아직 함께하는 펫이 없습니다", LEFT, PAGE, 120, DIM);
        int from = v.page() * ROWS;
        for (int i = 0; i < ROWS && from + i < v.pets().size(); i++) {
            Pet pet = v.pets().get(from + i);
            int y = ROW_Y + i * ROW_H;
            if (v.selected() != null && v.selected().id().equals(pet.id())) c.image("skin/row_206_26", LEFT - 6, y);
            c.image("wear/cell", LEFT, y + 1);
            if (!DressingRoom.petIcon(c, pet.key(), LEFT, y + 1)) c.item(pet.icon(), LEFT + 4, y + 6);
            String state = state(pet);
            c.fitted(pet.called(), LEFT + 30, y + 4, PAGE - 38 - TextWidths.width(Component.text(state)), INK);
            c.right(state, LEFT + PAGE - 4, y + 4, stateColor(pet));
            int x = LEFT + 30;
            if (pet.rarity() != null) x += c.named(pet.rarity(), PLAIN.serialize(pet.rarity()), x, y + 15, PAGE - 70) + 4;
            if (pet.stats() != null) c.text(PLAIN.serialize(pet.stats().level()), x, y + 15, DIM);
            else if (pet.rarity() == null) c.text("일반 펫", x, y + 15, DIM);
            c.click(LEFT, y, PAGE, 26, p -> act.select(p, pet), HoverEvent.showText(pet.name()));
        }
        int pages = v.pages();
        c.button("paper", 20, "<", LEFT + 132, BUTTON_Y, INK, v.page() > 0 ? p -> act.page(p, v.page() - 1) : null);
        c.centered((v.page() + 1) + "/" + pages, LEFT + 152, 28, BUTTON_Y + 6, INK);
        c.button("paper", 20, ">", LEFT + 180, BUTTON_Y, INK, v.page() + 1 < pages ? p -> act.page(p, v.page() + 1) : null);
    }

    /** The pet on its stage, its name to the left and what it is to the right. */
    private static void stage(TitleMenu.Canvas c, Pet s) {
        if (!DressingRoom.pet(c, s.key(), GROUND)) {
            c.image("wear/ground", RIGHT, GROUND - 13);
            c.item(s.icon(), RIGHT + (PAGE - 16) / 2, GROUND - 14);
        }
        Component name = TextWidths.big(Component.text(s.called(), INK));
        if (TextWidths.width(name) > PAGE - 50) name = Component.text(TitleMenu.Canvas.cut(s.called(), PAGE - 50), INK);
        c.label(name, RIGHT, 27, PAGE);
        if (s.nickname() != null) c.fitted(s.plain(), RIGHT, 46, 70, DIM);
        int y = TOP;
        if (s.rarity() != null) {
            String grade = PLAIN.serialize(s.rarity());
            c.named(s.rarity(), grade, RIGHT + PAGE - Math.min(60, TextWidths.width(s.rarity())), y, 60);
            y += 12;
        }
        if (s.stats() != null) {
            c.right(PLAIN.serialize(s.stats().level()), RIGHT + PAGE, y, INK);
            y += 12;
        }
        c.right(state(s), RIGHT + PAGE, y, stateColor(s));
    }

    /** 체력 and 경험치 bars and the four modifiers side by side; returns the next free line. */
    private static int stats(TitleMenu.Canvas c, Stats st) {
        int y = STATS_Y;
        c.text("체력", RIGHT, y, DIM);
        bar(c, RIGHT + 34, y + 1, st.maxHealth() <= 0 ? 0 : st.health() / st.maxHealth(), RED);
        c.right(NUMBER.format(Math.floor(st.health())) + " / " + NUMBER.format(st.maxHealth()), RIGHT + PAGE, y, INK);

        double span = st.levelEnd() - st.levelStart();
        double xp = st.maxLevel() ? 1 : span <= 0 ? 0 : (st.experience() - st.levelStart()) / span;
        y += 11;
        c.text("경험치", RIGHT, y, DIM);
        bar(c, RIGHT + 34, y + 1, xp, null);
        c.right(st.maxLevel() ? "최고 레벨" : NUMBER.format(Math.floor(st.experience())) + " / " + NUMBER.format(st.levelEnd()), RIGHT + PAGE, y, INK);

        y += 14;
        modifier(c, "공격", percent(st.damage()), st.damage(), RIGHT, y);
        modifier(c, "방어", percent(st.resistance()), st.resistance(), RIGHT + 50, y);
        modifier(c, "힘", percent(st.power()), st.power(), RIGHT + 100, y);
        modifier(c, "회복", NUMBER.format(st.regeneration()) + " /초", st.regeneration(), RIGHT + 150, y);
        return y + 25;
    }

    /** 자동 줍기 row; the whole row opens the pickup settings. */
    private static void pickup(TitleMenu.Canvas c, Pet s, int y, Actions act) {
        c.text("자동 줍기", RIGHT, y, DIM);
        c.text("반경 " + s.pickup() + "칸", RIGHT + 50, y, GREEN);
        c.right("설정 ›", RIGHT + PAGE, y, GREEN);
        c.click(RIGHT, y - 2, PAGE, 12, p -> act.pickup(p, s),
                HoverEvent.showText(Component.text("줍기 모드와 아이템 목록 설정", WHITE)));
    }

    private static String percent(int value) {
        return (value > 0 ? "+" : "") + value + "%";
    }

    /** What it raises over by how much. */
    private static void modifier(TitleMenu.Canvas c, String label, String value, double amount, int x, int y) {
        c.text(label, x, y, DIM);
        c.text(value, x, y + 11, amount > 0 ? GREEN : amount < 0 ? RED : INK);
    }

    /** A 100 px bar: {@code ratio} of 98 px filled with the skill XP pieces, multiplied by {@code tint} when set. */
    private static void bar(TitleMenu.Canvas c, int x, int y, double ratio, TextColor tint) {
        c.image("dex/ui/bar_100", x, y);
        int amount = (int) Math.round(98 * Math.clamp(ratio, 0, 1));
        String piece = "skill/ui/xp_";
        for (int size = 64, cursor = x + 1; size >= 1; size /= 2) {
            while (amount >= size) {
                Glyph glyph = c.g.get(piece + size);
                if (glyph == null) return;
                var element = c.b.glyph("img" + c.ids++, glyph).position(cursor, y + 1);
                if (tint != null) element.tint(tint);
                element.add();
                cursor += size;
                amount -= size;
            }
        }
    }

    /** Description lines at {@code rows}; the last row ends with "…" when cut, full text on hover. */
    private static void description(TitleMenu.Canvas c, Pet s, int[] rows) {
        List<Component> lines = new ArrayList<>();
        for (Component line : s.description()) if (!PLAIN.serialize(line).isBlank()) lines.add(line);
        if (rows.length == 0 && !lines.isEmpty()) c.click(RIGHT, GROUND - 90, PAGE, 100, p -> { }, tooltip(s));  // no room: over the pet
        if (lines.isEmpty() || rows.length == 0) return;
        int shown = Math.min(rows.length, lines.size());
        for (int i = 0; i < shown; i++) {
            Component line = lines.get(i);
            String plain = PLAIN.serialize(line);
            boolean cut = i == shown - 1 && lines.size() > shown;
            c.fitted(cut ? plain + " …" : plain, RIGHT, rows[i], PAGE, BODY);
        }
        c.click(RIGHT, rows[0] - 2, PAGE, rows[shown - 1] - rows[0] + 12, p -> { }, tooltip(s));
    }

    private static int optionCount(Pet s) {
        int n = 0;
        for (Option option : Option.values()) if (option.has(s)) n++;
        return n;
    }

    /** Up to three actions share the bottom row with 소환하기; more go on their own row above it. */
    private static boolean wrapped(Pet s) {
        return optionCount(s) > 3;
    }

    /** Description rows from {@code first} down to the buttons (12 px apart, never at y % 9 == 8: the client clips text there). */
    static int[] rows(Pet s, int first) {
        int last = wrapped(s) ? OPTION_Y - 12 : BUTTON_Y - 14;
        java.util.List<Integer> rows = new java.util.ArrayList<>();
        for (int y = first; y <= last; y += 12) {
            if (y % 9 == 8) y++;
            if (y <= last) rows.add(y);
        }
        return rows.stream().mapToInt(Integer::intValue).toArray();
    }

    /** The pet's actions; greyed out until it is summoned. Bottom row left of 소환하기, or their own row when wrapped. */
    private static void options(TitleMenu.Canvas c, Pet s, Actions act) {
        int x = RIGHT, y = wrapped(s) ? OPTION_Y : BUTTON_Y;
        for (Option option : Option.values()) {
            if (!option.has(s)) continue;
            boolean usable = s.active();
            c.button(usable ? "paper" : "off", 36, option.label, x, y, usable ? INK : DIM,
                    usable ? p -> act.option(p, s, option) : null);
            if (!usable) c.click(x, y, 36, 20, p -> { },
                    HoverEvent.showText(Component.text("펫을 소환하면 쓸 수 있습니다", WHITE)));
            x += 41;
        }
    }

    /** 소환하기 / 회수하기, or a waiting button while the pet recovers; narrower when three actions share its row. */
    private static void main(TitleMenu.Canvas c, Pet s, Actions act) {
        boolean narrow = optionCount(s) == 3;
        if (s.active()) {
            int w = narrow ? 52 : 100;
            c.button("paper", w, "회수하기", RIGHT + PAGE - w, BUTTON_Y, INK, p -> act.revoke(p, s));
        } else {
            int w = narrow ? 60 : 100;
            if (s.status() != Status.READY) c.button("off", w, state(s), RIGHT + PAGE - w, BUTTON_Y, DIM, null);
            else c.button("green", w, "소환하기", RIGHT + PAGE - w, BUTTON_Y, WHITE, p -> act.summon(p, s));
        }
    }

    /** Full name and description. */
    private static HoverEventSource<?> tooltip(Pet pet) {
        Component text = pet.name();
        for (Component line : pet.description()) text = text.append(Component.newline()).append(line);
        return HoverEvent.showText(text);
    }
}
