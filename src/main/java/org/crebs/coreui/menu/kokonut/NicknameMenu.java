package org.crebs.coreui.menu.kokonut;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import kr.gomsv.kokonutCore.api.nickname.NicknameEditor;
import kr.gomsv.kokonutCore.api.nickname.NicknameRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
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
import org.crebs.coreui.menu.render.TextWidths;
import org.crebs.coreui.menu.style.ThemeColour;

import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

/**
 * 이름 변경 신청서: {@code /닉네임} through Core's {@link kr.gomsv.kokonutCore.api.nickname.NicknameView}. In the main menu's style
 * (red title tab, leather panel, paper and green buttons; art from tools/nickname_art.py, 360 x 198 GUI px) with the rules as chips that turn green or red while the player
 * types, the name field, 취소 and 중복 확인하기 (which becomes 이 이름으로 변경 once Core says the name is free).
 *
 * Dialog screens cannot hold a text field of their own, so the field is a picture: clicking it opens a native input
 * dialog (as the shop and title searches do) and the card comes back with the new text. The checks and the change
 * run in Core ({@link NicknameEditor}); the rules ({@link NicknameRules}) are only mirrored here for the chips.
 * Every click rebuilds the frame from an immutable {@link State}.
 */
public final class NicknameMenu {
    static final String ID = "kokonut-nickname";
    static final int WIDTH = 360, HEIGHT = 198;
    private static final int PANEL_Y = 20, PAD = 14, FIELD_Y = 76, FIELD_W = 332, BUTTON_Y = 118, BUTTON_W = 160;
    /** The main menu's (and shop's) parchment palette. */
    static final TextColor INK = TextColor.color(0x3B2A1A), DIM = TextColor.color(0x7A6446),
            BODY = TextColor.color(0x5A4630), RED = TextColor.color(0xA83A2A), GREEN = TextColor.color(0x3E7A22),
            WHITE = TextColor.color(0xFFFFFF), PAPER = TextColor.color(0xF6ECD0), HINT = TextColor.color(0xA8946A),
            ACCENT = TextColor.color(0x8A4B22);

    enum Status { EDITING, CHECKING, AVAILABLE, TAKEN, SAVING }

    /** {@code message} is shown under the field (Core's answer); {@code current} is "" when the player has no nickname. */
    record State(String current, String input, Status status, String message) {
        static State start(String current) { return new State(current, "", Status.EDITING, null); }
        State typed(String text) { return new State(current, text, Status.EDITING, null); }
        State with(Status next, String text) { return new State(current, input, next, text); }
    }

    interface Actions {
        void edit(Player p);
        void check(Player p);
        void rename(Player p);
        void close(Player p);
    }

    private static final Map<Player, State> SHOWN = new WeakHashMap<>();

    private NicknameMenu() {
    }

    /** Glyphs this screen needs; false (Core falls back to its plain dialog) while the pack is not loaded. */
    static boolean ready(CoreUi coreUi) {
        var g = coreUi.getGlyphs().all();
        for (String id : List.of("nickname/ui/panel_0", "nickname/ui/panel_1", "nickname/ui/field_idle_l", "nickname/ui/btn_green",
                "nickname/chip/idle_l", "nickname/chip/ok_64", "menu/ui/tab", "menu/ui/tab_join", "dex/ui/close"))
            if (!g.containsKey(id)) return false;
        return true;
    }

    /** Opens the card once the current nickname has been read; false when the glyphs or Core's editor are missing. */
    public static boolean open(CoreUi coreUi, Player player) {
        NicknameEditor editor = coreUi.getServer().getServicesManager().load(NicknameEditor.class);
        if (editor == null || !ready(coreUi)) return false;
        editor.current(player).thenAccept(current -> {
            if (!player.isOnline()) return;
            player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 0.6f, 1.2f);
            show(coreUi, editor, player, State.start(current));
        });
        return true;
    }

    private static void show(CoreUi coreUi, NicknameEditor editor, Player player, State state) {
        if (!player.isOnline()) return;
        SHOWN.put(player, state);
        coreUi.open(player, build(coreUi.getGlyphs().all(), state, new Actions() {
            public void edit(Player p) { askName(coreUi, editor, p, state); }
            public void check(Player p) { NicknameMenu.check(coreUi, editor, p, state); }
            public void rename(Player p) { NicknameMenu.rename(coreUi, editor, p, state); }
            public void close(Player p) { coreUi.close(p); }
        }));
    }

    private static void check(CoreUi coreUi, NicknameEditor editor, Player player, State state) {
        if (state.status() == Status.CHECKING || state.status() == Status.SAVING) return;
        if (NicknameRules.problem(state.input()) != null) return;
        if (state.input().equals(state.current())) {
            show(coreUi, editor, player, state.with(Status.TAKEN, "지금 쓰고 있는 이름이에요."));
            return;
        }
        State checking = state.with(Status.CHECKING, null);
        show(coreUi, editor, player, checking);
        editor.check(player, state.input()).thenAccept(result -> {
            if (!stillShowing(coreUi, player, checking)) return;
            player.playSound(player, result.ok() ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.BLOCK_NOTE_BLOCK_BASS,
                    SoundCategory.PLAYERS, 0.5f, result.ok() ? 1.6f : 0.8f);
            show(coreUi, editor, player, checking.with(result.ok() ? Status.AVAILABLE : Status.TAKEN, result.message()));
        });
    }

    private static void rename(CoreUi coreUi, NicknameEditor editor, Player player, State state) {
        if (state.status() != Status.AVAILABLE) return;
        State saving = state.with(Status.SAVING, null);
        show(coreUi, editor, player, saving);
        editor.rename(player, state.input()).thenAccept(result -> {
            if (result.ok()) {
                if (stillShowing(coreUi, player, saving)) coreUi.close(player);
                player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.6f, 1.4f);
                Messages.send(player, result.message());
            } else if (stillShowing(coreUi, player, saving)) {
                show(coreUi, editor, player, saving.with(Status.TAKEN, result.message()));
            } else {
                Messages.send(player, result.message());
            }
        });
    }

    /** Whether the player still looks at this exact frame (a late answer must not reopen a closed card). */
    private static boolean stillShowing(CoreUi coreUi, Player player, State state) {
        return player.isOnline() && SHOWN.get(player) == state
                && coreUi.getSession(player).map(s -> s.getMenu().getId().equals(ID)).orElse(false);
    }

    /** Native dialog with a text field; "입력" brings the card back with the text, "취소" without changes. */
    private static void askName(CoreUi coreUi, NicknameEditor editor, Player player, State state) {
        if (state.status() == Status.CHECKING || state.status() == Status.SAVING) return;
        coreUi.removeSession(player);
        SHOWN.remove(player);
        var once = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();
        ActionButton enter = ActionButton.builder(Component.text("입력")).width(100)
                .action(DialogAction.customClick((response, audience) -> onMain(coreUi, () -> {
                    String text = Objects.requireNonNullElse(response.getText("name"), "").strip();
                    show(coreUi, editor, player, state.typed(text));
                }), once)).build();
        ActionButton cancel = ActionButton.builder(Component.text("취소")).width(100)
                .action(DialogAction.customClick((response, audience) -> onMain(coreUi,
                        () -> show(coreUi, editor, player, state)), once)).build();
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("새 이름 입력"))
                        .canCloseWithEscape(true).pause(false)
                        .afterAction(DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE)
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "한글 2~8자 · 영어 4~16자 · 띄어쓰기와 특수문자 없이\n한글 1자는 영어 2자로 세어 최대 16칸까지예요."), 260)))
                        .inputs(List.of(DialogInput.text("name", Component.text("이름"))
                                .initial(state.input()).maxLength(NicknameRules.MAX_COLUMNS).width(220).build()))
                        .build())
                .type(DialogType.confirmation(enter, cancel))));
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
        boolean busy = s.status() == Status.CHECKING || s.status() == Status.SAVING;

        // Title tab and close button above the panel, as in the main menu (the tab join is painted after the panel).
        c.image("menu/ui/tab", 12, 0);
        c.item("name_tag", 16, 2);
        c.text("이름 변경", 34, 6, WHITE);
        c.image("dex/ui/close", WIDTH - 24, 0);
        c.click(WIDTH - 24, 0, 20, 20, act::close, HoverEvent.showText(Component.text("닫기")));
        c.image("nickname/ui/panel_0", 0, PANEL_Y);
        c.image("nickname/ui/panel_1", WIDTH / 2, PANEL_Y);
        c.image("menu/ui/tab_join", 13, PANEL_Y);

        c.text("다른 플레이어에게도 보이는 이름이니 신중하게 골라 주세요", PAD, 32, BODY);
        c.text(s.current().isEmpty() ? "아직 정한 이름이 없어요" : "지금 이름: " + s.current(), PAD, 44, ACCENT);

        // Rule chips: parchment until something is typed, then green (kept) or red (broken).
        int x = PAD, chipY = 57;
        x = c.chip(x, chipY, "한글 2~8자 · 영어 4~16자", empty ? "idle" : NicknameRules.lengthOk(input) ? "ok" : "bad",
                HoverEvent.showText(Component.text("한글 1자는 영어 2자로 세어요. 섞어서 최대 16칸 (지금 "
                        + NicknameRules.columns(input) + "칸)")));
        x = c.chip(x + 4, chipY, "띄어쓰기 없이", empty ? "idle" : NicknameRules.hasSpace(input) ? "bad" : "ok", null);
        c.chip(x + 4, chipY, "특수문자 없이", empty ? "idle" : NicknameRules.hasSymbol(input) ? "bad" : "ok",
                HoverEvent.showText(Component.text("한글(완성형), 영어, 숫자만 쓸 수 있어요")));

        // Field: a picture whose click opens the native input dialog.
        String problem = empty ? null : NicknameRules.problem(input);
        String field = switch (s.status()) {
            case AVAILABLE -> "ok";
            case TAKEN -> "bad";
            default -> empty ? "idle" : problem != null ? "bad" : "focus";
        };
        c.image("nickname/ui/field_" + field + "_l", PAD, FIELD_Y);
        c.image("nickname/ui/field_" + field + "_r", PAD + FIELD_W / 2, FIELD_Y);
        if (empty) c.text("눌러서 새 이름을 입력하세요", PAD + 7, FIELD_Y + 6, HINT);
        else c.text(input, PAD + 7, FIELD_Y + 6, PAPER);
        c.right(NicknameRules.columns(input) + "/" + NicknameRules.MAX_COLUMNS, PAD + FIELD_W - 7, FIELD_Y + 6,
                NicknameRules.columns(input) > NicknameRules.MAX_COLUMNS ? TextColor.color(0xFF7A66) : HINT);
        c.click(PAD, FIELD_Y, FIELD_W, 20, act::edit, HoverEvent.showText(Component.text("눌러서 이름 입력")));

        // Hint under the field.
        String hint;
        TextColor hintColor;
        switch (s.status()) {
            case CHECKING -> { hint = "중복 확인 중이에요…"; hintColor = BODY; }
            case SAVING -> { hint = "이름을 바꾸는 중이에요…"; hintColor = BODY; }
            case AVAILABLE -> { hint = Objects.requireNonNullElse(s.message(), "사용할 수 있는 이름이에요."); hintColor = GREEN; }
            case TAKEN -> { hint = Objects.requireNonNullElse(s.message(), "사용할 수 없는 이름이에요."); hintColor = RED; }
            default -> {
                hint = problem != null ? problem : "중복 확인을 마치면 확정할 수 있어요";
                hintColor = problem != null ? RED : DIM;
            }
        }
        c.text(c.fit(hint, FIELD_W), PAD, 100, hintColor);

        // Buttons (the main menu's paper and green buttons): 취소 · 중복 확인하기 / 이 이름으로 변경.
        c.image("nickname/ui/btn_paper", PAD, BUTTON_Y);
        c.centered("취소", PAD + BUTTON_W / 2, BUTTON_Y + 6, INK);
        c.click(PAD, BUTTON_Y, BUTTON_W, 20, act::close, null);
        int right = WIDTH - PAD - BUTTON_W, center = right + BUTTON_W / 2;
        if (s.status() == Status.AVAILABLE) {
            c.image("nickname/ui/btn_green", right, BUTTON_Y);
            c.centered("이 이름으로 변경", center, BUTTON_Y + 6, WHITE);
            c.click(right, BUTTON_Y, BUTTON_W, 20, act::rename, HoverEvent.showText(Component.text(input + "(으)로 바꿔요")));
        } else {
            boolean can = !busy && !empty && problem == null && s.status() != Status.TAKEN;
            c.image(can ? "nickname/ui/btn_green" : "nickname/ui/btn_off", right, BUTTON_Y);
            String label = s.status() == Status.CHECKING ? "확인 중…" : s.status() == Status.SAVING ? "변경 중…" : "중복 확인하기";
            c.centered(label, center, BUTTON_Y + 6, can ? WHITE : DIM);
            if (can) c.click(right, BUTTON_Y, BUTTON_W, 20, act::check, null);
        }

        c.text("문제 소지가 있거나 질서에 어긋나는 이름은 경고 없이 바뀌거나", PAD, 160, DIM);
        c.text("서버 이용이 제한될 수 있어요", PAD, 172, DIM);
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
            var spot = b.hotspot("hit" + ids++).position(x, y).size(w, h).onClick(onClick);
            if (hover != null) spot.hover(hover);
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
