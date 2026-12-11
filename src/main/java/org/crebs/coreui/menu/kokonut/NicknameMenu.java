package org.crebs.coreui.menu.kokonut;

import kr.gomsv.kokonutCore.api.nickname.NicknameEditor;
import kr.gomsv.kokonutCore.api.nickname.NicknameRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.CoreMenuBuilder;
import org.crebs.coreui.menu.NativeControls;
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.ThemeColour;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * 이름 변경 신청서: {@code /닉네임} through Core's {@link kr.gomsv.kokonutCore.api.nickname.NicknameView}. In the main menu's style
 * (red title tab, leather panel, paper and green buttons; art from tools/nickname_art.py, 360 x 206 GUI px) with the
 * rules as chips that turn green or red, the name field, 취소 and 중복 확인하기 (which becomes 이 이름으로 변경 once Core
 * says the name is free).
 *
 * The field and the two buttons are vanilla dialog widgets under the canvas ({@link NativeControls}), so the name is
 * typed on the card itself. The client sends the text only with a button, so the chips and the hint show the text of
 * the last click; 중복 확인하기 always reads the field, and 이 이름으로 변경 checks again when the text changed since.
 * The client clips everything below the last widget, so two rows of blank buttons follow and carry the panel's
 * bottom edge and footer text as label art.
 * The checks and the change run in Core ({@link NicknameEditor}); the rules ({@link NicknameRules}) are only mirrored
 * here for the chips. Every click rebuilds the frame from an immutable {@link State}.
 */
public final class NicknameMenu {
    static final String ID = "kokonut-nickname";
    /** Canvas height: everything below it (field, buttons, footer) is native widgets over the panel art. */
    static final int WIDTH = 360, HEIGHT = 90;
    private static final int PANEL_Y = 20, PAD = 14, FIELD_W = 332, BUTTON_W = 165;
    private static final String FIELD = "name";
    /** The main menu's (and shop's) parchment palette. */
    static final TextColor INK = TextColor.color(0x3B2A1A), DIM = TextColor.color(0x7A6446),
            BODY = TextColor.color(0x5A4630), RED = TextColor.color(0xA83A2A), GREEN = TextColor.color(0x3E7A22),
            WHITE = TextColor.color(0xFFFFFF), ACCENT = TextColor.color(0x8A4B22);

    enum Status { EDITING, CHECKING, AVAILABLE, TAKEN, SAVING }

    /** {@code message} is shown above the field (Core's answer); {@code current} is "" when the player has no nickname. */
    record State(String current, String input, Status status, String message) {
        static State start(String current) { return new State(current, "", Status.EDITING, null); }
        State typed(String text) { return new State(current, text, Status.EDITING, null); }
        State with(Status next, String text) { return new State(current, input, next, text); }
        boolean busy() { return status == Status.CHECKING || status == Status.SAVING; }
    }

    /** {@code submit} gets the field's text as the client sent it with the button. */
    interface Actions {
        void submit(Player p, String text);
        /** A click on the blank rows under the buttons: shows the card again with the typed text. */
        void keep(Player p, String text);
        void close(Player p);
    }

    private static final Map<Player, State> SHOWN = new WeakHashMap<>();

    private NicknameMenu() {
    }

    /** Glyphs this screen needs; false (Core falls back to its plain dialog) while the pack is not loaded. */
    static boolean ready(CoreUi coreUi) {
        var g = coreUi.getGlyphs().all();
        for (String id : List.of("nickname/ui/panel_0", "nickname/ui/panel_1", "nickname/ui/btn_green", "nickname/ui/btn_paper",
                "nickname/ui/btn_off", "nickname/ui/foot_0", "nickname/ui/foot_1", "nickname/chip/idle_l", "nickname/chip/ok_64", "menu/ui/tab", "menu/ui/tab_join", "dex/ui/close"))
            if (!g.containsKey(id)) return false;
        return true;
    }

    /** Opens the card once the current nickname has been read; false when the glyphs or Core's editor are missing. */
    public static boolean open(CoreUi coreUi, Player player) {
        NicknameEditor editor = coreUi.getServer().getServicesManager().load(NicknameEditor.class);
        if (editor == null || !ready(coreUi)) return false;
        editor.current(player).thenAccept(current -> onMain(coreUi, () -> {
            if (!player.isOnline()) return;
            player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 0.6f, 1.2f);
            show(coreUi, editor, player, State.start(current));
        }));
        return true;
    }

    private static void show(CoreUi coreUi, NicknameEditor editor, Player player, State state) {
        if (!player.isOnline()) return;
        SHOWN.put(player, state);
        coreUi.open(player, build(coreUi.getGlyphs().all(), state, new Actions() {
            public void submit(Player p, String text) { NicknameMenu.submit(coreUi, editor, p, state, text); }
            public void keep(Player p, String text) {
                if (!stillShowing(coreUi, p, state)) return;
                String name = text.strip();
                show(coreUi, editor, p, state.busy() || name.equals(state.input()) ? state : state.typed(name));
            }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    /** 중복 확인하기 / 이 이름으로 변경: renames when this exact text was found free, else checks the text. */
    private static void submit(CoreUi coreUi, NicknameEditor editor, Player player, State state, String text) {
        if (state.busy() || !stillShowing(coreUi, player, state)) return;
        String name = text.strip();
        if (state.status() == Status.AVAILABLE && name.equals(state.input())) rename(coreUi, editor, player, state);
        else check(coreUi, editor, player, state.typed(name));
    }

    private static void check(CoreUi coreUi, NicknameEditor editor, Player player, State state) {
        if (state.input().isEmpty() || NicknameRules.problem(state.input()) != null) {
            if (!state.input().isEmpty()) player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.5f, 0.8f);
            show(coreUi, editor, player, state);
            return;
        }
        if (state.input().equals(state.current())) {
            show(coreUi, editor, player, state.with(Status.TAKEN, "지금 쓰고 있는 이름입니다."));
            return;
        }
        State checking = state.with(Status.CHECKING, null);
        show(coreUi, editor, player, checking);
        editor.check(player, state.input()).thenAccept(result -> onMain(coreUi, () -> {
            if (!stillShowing(coreUi, player, checking)) return;
            player.playSound(player, result.ok() ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.BLOCK_NOTE_BLOCK_BASS,
                    SoundCategory.PLAYERS, 0.5f, result.ok() ? 1.6f : 0.8f);
            show(coreUi, editor, player, checking.with(result.ok() ? Status.AVAILABLE : Status.TAKEN, result.message()));
        }));
    }

    private static void rename(CoreUi coreUi, NicknameEditor editor, Player player, State state) {
        State saving = state.with(Status.SAVING, null);
        show(coreUi, editor, player, saving);
        editor.rename(player, state.input()).thenAccept(result -> onMain(coreUi, () -> {
            if (result.ok()) {
                if (stillShowing(coreUi, player, saving)) coreUi.close(player);
                player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.6f, 1.4f);
                Messages.send(player, result.message());
            } else if (stillShowing(coreUi, player, saving)) {
                show(coreUi, editor, player, saving.with(Status.TAKEN, result.message()));
            } else {
                Messages.send(player, result.message());
            }
        }));
    }

    /** Whether the player still looks at this exact frame (a late answer must not reopen a closed card). */
    private static boolean stillShowing(CoreUi coreUi, Player player, State state) {
        return player.isOnline() && SHOWN.get(player) == state
                && coreUi.getSession(player).map(s -> s.getMenu().getId().equals(ID)).orElse(false);
    }

    private static void onMain(CoreUi coreUi, Runnable task) {
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(coreUi, task);
    }

    /** One frame; pure apart from the callbacks, so the preview tool can build it with sample data. */
    static CoreMenu build(Map<String, Glyph> g, State s, Actions act) {
        Canvas c = new Canvas(g);
        String input = s.input();
        boolean empty = input.isEmpty();

        // Title tab and close button above the panel, as in the main menu (the tab join is painted after the panel).
        // The panel reaches below the canvas, behind the native field and buttons (the client clips the rest).
        c.image("menu/ui/tab", 12, 0);
        c.item("name_tag", 16, 2);
        c.text("이름 변경", 34, 6, WHITE);
        c.image("dex/ui/close", WIDTH - 24, 0);
        c.click(WIDTH - 24, 0, 20, 20, act::close, HoverEvent.showText(Component.text("닫기")));
        c.image("nickname/ui/panel_0", 0, PANEL_Y);
        c.image("nickname/ui/panel_1", WIDTH / 2, PANEL_Y);
        c.image("menu/ui/tab_join", 13, PANEL_Y);

        c.text("다른 플레이어에게도 보이는 이름이니 신중하게 골라 주십시오", PAD, 32, BODY);
        c.text(s.current().isEmpty() ? "아직 정한 이름이 없습니다" : "지금 이름: " + s.current(), PAD, 44, ACCENT);
        long cost = NicknameRules.renameCost(s.current());
        c.right(cost > 0 ? "변경 비용: 코코넛 " + cost + "개" : "첫 설정은 무료", PAD + FIELD_W, 44, cost > 0 ? ACCENT : GREEN);

        // Rule chips: parchment until a name is sent, then green (kept) or red (broken).
        int x = PAD, chipY = 57;
        x = c.chip(x, chipY, "한글 2~8자 · 영어 4~16자", empty ? "idle" : NicknameRules.lengthOk(input) ? "ok" : "bad",
                HoverEvent.showText(Component.text("한글 1자는 영어 2자로 셉니다. 섞어서 최대 16칸 (지금 "
                        + NicknameRules.columns(input) + "칸)")));
        x = c.chip(x + 4, chipY, "띄어쓰기 없이", empty ? "idle" : NicknameRules.hasSpace(input) ? "bad" : "ok", null);
        c.chip(x + 4, chipY, "특수문자 없이", empty ? "idle" : NicknameRules.hasSymbol(input) ? "bad" : "ok",
                HoverEvent.showText(Component.text("한글(완성형), 영어, 숫자만 쓸 수 있습니다")));

        // Hint above the field (canvas text cannot reach below the canvas), with the length of the last sent name.
        String problem = empty ? null : NicknameRules.problem(input);
        String hint;
        TextColor hintColor;
        switch (s.status()) {
            case CHECKING -> { hint = "중복 확인 중입니다…"; hintColor = BODY; }
            case SAVING -> { hint = "이름을 바꾸는 중입니다…"; hintColor = BODY; }
            case AVAILABLE -> { hint = Objects.requireNonNullElse(s.message(), "사용할 수 있는 이름입니다."); hintColor = GREEN; }
            case TAKEN -> { hint = Objects.requireNonNullElse(s.message(), "사용할 수 없는 이름입니다."); hintColor = RED; }
            default -> {
                hint = problem != null ? problem
                        : empty ? "아래 칸에 새 이름을 적고 중복 확인을 눌러 주십시오" : "중복 확인을 마치면 확정할 수 있습니다";
                hintColor = problem != null ? RED : DIM;
            }
        }
        String count = empty ? "" : NicknameRules.columns(input) + "/" + NicknameRules.MAX_COLUMNS;
        c.text(c.fit(hint, FIELD_W - c.width(count) - 8), PAD, 78, hintColor);
        if (!empty) c.right(count, PAD + FIELD_W, 78, NicknameRules.columns(input) > NicknameRules.MAX_COLUMNS ? RED : DIM);

        // Native field and buttons; the main menu's paper and green buttons are drawn as their labels.
        String right = switch (s.status()) {
            case CHECKING -> "확인 중…";
            case SAVING -> "변경 중…";
            case AVAILABLE -> "이 이름으로 변경";
            default -> "중복 확인하기";
        };
        // Below them two rows of blank buttons, only so the client does not clip the panel: the last one's label is
        // the panel's bottom edge with the footer text (nickname/ui/foot_*, from the buttons' bottom down), drawn
        // over all four. A click on them just takes the typed text (the client rebuilds the screen on every click).
        BiConsumer<Player, Map<String, String>> keep = (p, typed) -> act.keep(p, typed.getOrDefault(FIELD, ""));
        List<NativeControls.Button> buttons = new ArrayList<>(List.of(
                new NativeControls.Button("취소", INK, g.get("nickname/ui/btn_paper"), BUTTON_W, (p, typed) -> act.close(p)),
                new NativeControls.Button(right, s.busy() ? DIM : WHITE, g.get(s.busy() ? "nickname/ui/btn_off" : "nickname/ui/btn_green"),
                        BUTTON_W, (p, typed) -> act.submit(p, typed.getOrDefault(FIELD, "")))));
        for (int i = 0; i < 3; i++) buttons.add(new NativeControls.Button("", INK, null, BUTTON_W, keep));
        int lastX = NativeControls.menuX(WIDTH, 2 * BUTTON_W + NativeControls.BUTTON_GAP) + BUTTON_W + NativeControls.BUTTON_GAP;
        buttons.add(new NativeControls.Button("", INK, List.of(g.get("nickname/ui/foot_0"), g.get("nickname/ui/foot_1")),
                -lastX, BUTTON_W, keep));
        c.b.nativeControls(new NativeControls(
                List.of(new NativeControls.TextField(FIELD, input, NicknameRules.MAX_COLUMNS, FIELD_W)), buttons, 2));
        return c.build();
    }

    /** Drawing helpers on the card (same idea as SmithyCanvas): later elements paint over earlier ones. */
    static final class Canvas {
        final Map<String, Glyph> g;
        final CoreMenuBuilder b;
        private int ids;

        Canvas(Map<String, Glyph> g) {
            this.g = g;
            this.b = CoreMenu.builder(ID).title(Component.text("이름 변경 신청서")).theme(ThemeColour.LIGHT).noBackground()
                    .size(WIDTH, HEIGHT);
        }

        CoreMenu build() { return b.build(); }

        void image(String id, int x, int y) {
            b.glyph("img" + ids++, Objects.requireNonNull(g.get(id), "missing glyph " + id)).position(x, y).add();
        }

        void text(String value, int x, int y, TextColor color) {
            Component text = Component.text(value, color);
            b.label("txt" + ids++, text).position(x, y).size(Math.max(1, Math.min(TextWidths.width(text), WIDTH - x)), 9).add();
        }

        void centered(String value, int centerX, int y, TextColor color) { text(value, centerX - width(value) / 2, y, color); }

        void right(String value, int rightX, int y, TextColor color) { text(value, rightX - width(value), y, color); }

        int width(String value) { return TextWidths.width(Component.text(value)); }

        /** 16 px vanilla item icon; it only exists for y % 9 == 2 (callers place it there), else the Kokonut icon. */
        void item(String key, int x, int y) {
            Glyph icon = g.get("item/" + key);
            if (icon == null || !icon.supportsOffset(Math.floorMod(y, 9))) icon = g.get("menu/icon/ego");
            if (icon != null) b.glyph("img" + ids++, icon).position(x, y).add();
        }

        /** The text cut with "…" so it fits {@code max} px. */
        String fit(String value, int max) {
            if (width(value) <= max) return value;
            String cut = value;
            while (!cut.isEmpty() && width(cut + "…") > max) cut = cut.substring(0, cut.length() - 1);
            return cut + "…";
        }

        void click(int x, int y, int w, int h, Consumer<Player> onClick, HoverEventSource<?> hover) {
            click(x, y, w, h, onClick, hover, false);
        }

        /** {@code button}: shows the shared hover frame around the area (only drawn buttons get it). */
        void click(int x, int y, int w, int h, Consumer<Player> onClick, HoverEventSource<?> hover, boolean button) {
            var spot = b.hotspot("hit" + ids++).position(x, y).size(w, h).onClick(onClick);
            if (hover != null) spot.hover(hover);
            if (button) spot.framed();
            spot.add();
        }

        /** A rule chip (caps + 64..1 px fill pieces around the text); returns its right edge. */
        int chip(int x, int y, String label, String state, HoverEventSource<?> hover) {
            int inner = width(label) + 8, cursor = x + 3, left = inner;
            image("nickname/chip/" + state + "_l", x, y);
            for (int piece = 64; piece >= 1; piece /= 2) {
                while (left >= piece) {
                    image("nickname/chip/" + state + "_" + piece, cursor, y);
                    cursor += piece;
                    left -= piece;
                }
            }
            image("nickname/chip/" + state + "_r", cursor, y);
            TextColor color = switch (state) {
                case "ok" -> GREEN;
                case "bad" -> RED;
                default -> BODY;
            };
            text(label, x + 7, y + 2, color);
            int end = cursor + 3;
            if (hover != null) click(x, y, end - x, 13, p -> { }, hover);
            return end;
        }
    }
}
