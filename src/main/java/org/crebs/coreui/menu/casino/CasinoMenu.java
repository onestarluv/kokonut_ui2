package org.crebs.coreui.menu.casino;

import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.entity.Player;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.book.BookCanvas;
import org.crebs.coreui.menu.casino.CasinoView.*;
import org.crebs.coreui.menu.style.Skin;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.crebs.coreui.menu.book.BookCanvas.*;

/** 카지노 화면: 텍사스 홀덤, 블랙잭, 도둑잡기, 칩 창구. 여는 쪽은 Kokonut_Casino, 그림은 {@code tools/casino_art.py}. */
public final class CasinoMenu {
    public static final String ID = "kokonut-casino";
    private static final int W = 425, GAUGE = 62;

    private CasinoMenu() {
    }

    /** 그림을 아직 못 읽었으면 false. */
    public static boolean show(CoreUi coreUi, Player player, CasinoView view, Consumer<Player> close) {
        var g = coreUi.getGlyphs().all();
        if (!Skin.ready(g, Skin.Field.ONE) || !g.containsKey("casino/back_l")) return false;
        coreUi.open(player, build(g, view, close));
        return true;
    }

    /** 이 사람이 마지막으로 연 메뉴가 카지노 화면인가. 그렇다면 10분 만료도 미룬다. */
    public static boolean showing(CoreUi coreUi, Player player) {
        var session = coreUi.getSession(player).filter(open -> open.getMenu().getId().equals(ID));
        session.ifPresent(open -> open.touch());
        return session.isPresent();
    }

    public static CoreMenu build(Map<String, Glyph> g, CasinoView view, Consumer<Player> close) {
        String title = switch (view) {
            case Holdem v -> "텍사스 홀덤";
            case Blackjack v -> "블랙잭";
            case OldMaid v -> "도둑잡기";
            case Counter v -> "칩 창구";
        };
        BookCanvas c = new BookCanvas(g, ID, title);
        c.chrome(Skin.Field.ONE, close, Skin.Tab.open(title));
        switch (view) {
            case Holdem v -> holdem(c, v);
            case Blackjack v -> blackjack(c, v);
            case OldMaid v -> oldMaid(c, v);
            case Counter v -> counter(c, v);
        }
        if (!(view instanceof Counter)) for (int i = 0; i < view.buttons().size(); i++) if (view.buttons().get(i) != null) button(c, 98, view.buttons().get(i), LEFT + i * 109, BUTTON_Y);
        return c.build();
    }

    private static void holdem(BookCanvas c, Holdem v) {
        chips(c, v.chips());
        for (int i = 0; i < v.others().size(); i++) {
            Seat s = v.others().get(i);
            int x = LEFT + i * 144;
            seat(c, s, 137, x, 32);
            c.fitted(s.name(), x + 20, 36, 56, ink(s));
            c.text(s.chips(), x + 8, 49, s.look() == Look.OUT ? DIM : GOLD);
            c.fitted(s.state(), x + 8, 61, 70, s.gold() ? GOLD : DIM);
            cards(c, "s", x + 80, 38, 26, s.cards());
        }
        felt(c, 82, 78);
        if (v.pot() != null) {
            c.text("팟", LEFT + 18, 91, BODY);
            c.big(v.pot(), LEFT + 18, 103, 92, GOLD);
            pile(c, v.pot(), false, LEFT + 18, 151, 4);
        }
        lit(c, 125, 97, 42, v.board(), v.fx());
        if (v.board().isEmpty()) note(c, v.street(), null, 88);
        else c.right(v.street(), LEFT + W - 18, 102, BODY);

        word(c, v.fx(), 336, 117, 90);

        lit(c, LEFT, 178, 40, v.hand(), v.fx());
        int x = v.hand().isEmpty() ? LEFT : LEFT + 90;
        c.fitted(v.rank(), x, 181, 106, INK);
        c.fitted(v.detail(), x, 193, 106, v.gold() ? GOLD : DIM);
        gauge(c, v.time(), x, 214);
        stepper(c, v.stepper());
        for (Flight f : v.fx().flights()) fly(c, f, 60, 125, 60, 144, 52, 55, 238);
    }

    private static void blackjack(BookCanvas c, Blackjack v) {
        chips(c, v.chips());
        felt(c, 32, 72);
        if (v.dealer().isEmpty()) note(c, v.note(), v.stepper() == null ? "0" : v.stepper().value(), 36);
        else {
            c.text("딜러", LEFT + 18, 49, BODY);
            c.big(v.dealerValue(), LEFT + 18, 64, 80, INK);
            cards(c, "l", 115, 44, Math.min(42, 160 / Math.max(1, v.dealer().size() - 1)), v.dealer());
            word(c, v.fx(), 326, 66, 100);
            c.right(v.note(), LEFT + W - 18, 49, BODY);
            if (v.hands().size() == 1 && v.hands().getFirst().detail().startsWith("베팅")) pile(c, v.hands().getFirst().detail(), false, 340, 92, 4);
        }
        for (int i = 0; i < v.others().size(); i++) {
            Seat s = v.others().get(i);
            int x = LEFT + i * 216;
            seat(c, s, 209, x, 111);
            c.fitted(s.name(), x + 20, 117, 84, ink(s));
            c.fitted(s.state(), x + 8, 138, 122, s.gold() ? GOLD : DIM);
            c.right(s.chips(), x + 134, 117, INK);
            cards(c, "s", x + 146, 120, Math.min(28, 32 / Math.max(1, s.cards().size() - 1)), s.cards());
        }
        for (int i = 0; i < v.hands().size(); i++) {
            Hand hand = v.hands().get(i);
            boolean split = v.hands().size() > 1;
            int n = hand.cards().size(), step = Math.min(40, (split ? 54 : 200) / Math.max(1, n - 1)), x = LEFT + i * 180 + hand.dx();
            cards(c, "l", x, 182, step, hand.cards());
            x += (split ? 1 : Math.max(1, n - 1)) * (split ? 40 : step) + (split ? 60 : 52);
            c.big(hand.value(), x, 189, 60, hand.active() ? INK : DIM);
            c.text(hand.detail(), x, 211, hand.detail().contains("+") ? GOLD : DIM);
        }
        gauge(c, v.time(), v.stepper() == null ? LEFT + W - 64 : LEFT, 200);
        stepper(c, v.stepper());
        for (Flight f : v.fx().flights()) fly(c, f, 150, 68, 70, 216, 134, 55, 240);
    }

    private static void oldMaid(BookCanvas c, OldMaid v) {
        chips(c, v.chips());
        c.text(v.pot(), LEFT, 164, GOLD);
        stepper(c, v.stepper());
        for (int i = 0; i < v.others().size(); i++) {
            Seat s = v.others().get(i);
            int x = LEFT + i * 144, n = s.cards().size(), step = n < 2 ? 0 : Math.min(7, 42 / (n - 1));
            seat(c, s, 137, x, 32);
            c.fitted(s.name(), x + 20, 45, 105 - 20 - (n - 1) * step - 4, ink(s));
            c.text(s.state(), x + 8, 58, s.gold() ? GOLD : DIM);
            cards(c, "s", x + 105 - (n - 1) * step, 38, step, s.cards());
        }
        switch (v.felt()) {
            case Note note -> {
                felt(c, 82, 78);
                note(c, note.text(), note.text().startsWith("판돈") ? note.text() : "0", 88);
            }
            case Backs b -> backs(c, b);
            case Reveal r -> reveal(c, r);
        }
        int own = v.hand().size(), step = own < 2 ? 0 : Math.min(42, (W - 36) / (own - 1)) * v.spread() / 100, start = LEFT + (W - (own - 1) * step - 36) / 2;
        for (int i = 0; i < own; i++) c.image("casino/" + v.hand().get(i) + "_l", start + i * step, i == v.raised() ? 174 : 184);
        gauge(c, v.time(), LEFT, v.hand().isEmpty() ? 200 : 264);
    }

    private static void backs(BookCanvas c, Backs b) {
        felt(c, 82, 78);
        c.centered(b.head(), LEFT, W, 86, INK);
        int n = b.count(), step = n < 2 ? 0 : Math.min(46, (W - 28 - 36) / (n - 1)), start = LEFT + (W - (n - 1) * step - 36) / 2;
        for (int i = 0; i < n; i++) c.image("casino/back_l", start + i * step, i == b.lifted() ? 98 - b.lift() : 98);
        if (b.pick() != null) for (int i = 0; i < n; i++) {
            int index = i;
            c.click(start + i * step, 98, i == n - 1 ? 36 : Math.min(36, step), 48, p -> b.pick().accept(p, index), null, true);
        }
        c.centered(b.last(), LEFT, W, 148, BODY);
    }

    private static void reveal(BookCanvas c, Reveal r) {
        if (r.tone() == Tone.BAD) {
            c.image("casino/felt_bad_0", LEFT, 82);
            c.image("casino/felt_bad_1", LEFT + 213, 82);
        } else felt(c, 82, 78);
        c.fitted(r.top(), LEFT + 18, 110, 130, INK);
        c.fitted(r.bottom(), LEFT + 18, 123, 130, BODY);
        for (Sprite s : r.sprites()) {
            boolean spark = s.image().startsWith("spark");
            int width = switch (s.image()) { case "back_half" -> 18; case "edge" -> 6; case "spark" -> 10; case "spark_small" -> 6; default -> 36; };
            c.image("casino/" + s.image() + (spark ? "" : "_l"), LEFT + W / 2 - width / 2 + s.dx(), (spark ? 121 - width / 2 : 97) + s.dy());
        }
        if (!r.word().isEmpty()) c.big(r.word(), LEFT + W / 2 + 74, 112, 128, r.tone() == Tone.GOOD ? GOLD : INK);
    }

    private static void counter(BookCanvas c, Counter v) {
        felt(c, 34, 120);
        purse(c, LEFT + 18, "실버", v.silver(), true, INK);
        purse(c, LEFT + 234, "칩", v.chips(), false, GOLD);
        Stepper s = v.stepper();
        plain(c, 20, "-", LEFT, 170, s.minus());
        c.image("casino/field", LEFT + 22, 170);
        c.centered(s.value(), LEFT + 22, 148, 176, INK);
        plain(c, 20, "+", LEFT + 172, 170, s.plus());
        for (int i = 0; i < s.quick().size(); i++) button(c, 52, s.quick().get(i), LEFT + 205 + i * 56, 170);
        c.centered(v.cost() + " 실버 → " + v.amount() + " 칩", LEFT, 209, 220, INK);
        c.centered("수수료 없음", LEFT, 209, 236, DIM);
        c.centered(v.amount() + " 칩 → " + v.toSilver() + " 실버", LEFT + 216, 209, 220, INK);
        c.centered("수수료 " + v.fee(), LEFT + 216, 209, 236, DIM);
        button(c, 209, v.buy(), LEFT, BUTTON_Y);
        button(c, 209, v.sell(), LEFT + 216, BUTTON_Y);
    }

    private static void purse(BookCanvas c, int x, String name, String amount, boolean coin, TextColor ink) {
        c.text(name, x, 49, BODY);
        c.big(amount, x, 64, 170, ink);
        pile(c, amount, coin, x, 142, 7);
    }

    /** 금액만큼 쌓인 칩. 색 하나가 금액대 하나, 더미 하나에 다섯 개까지. */
    private static int pile(BookCanvas c, String amount, boolean coin, int x, int base, int max) {
        long left = CasinoView.number(amount);
        int stacks = 0;
        for (long unit = coin ? 1_000_000_000_000L : 100_000; unit >= (coin ? 100 : 1) && stacks < max; unit /= 10) {
            long count = left / unit;
            left %= unit;
            if (coin && unit > 100 && count == 0 && stacks == 0) continue;
            for (count = Math.min(count, 10); count > 0 && stacks < max; count -= 5, stacks++) {
                int n = (int) Math.min(5, count);
                if (c != null) c.image("casino/pile_" + (coin ? "coin" : unit) + "_" + n, x + stacks * 22, base - 8 - 4 * n);
            }
        }
        return stacks * 22 - 2;
    }

    /** 테이블이 비었을 때: 걸 칩이나 카드, 그 아래 한 줄. */
    private static void note(BookCanvas c, String text, String amount, int y) {
        if (amount == null) for (int i = 0; i < 2; i++) c.image("casino/back_s", LEFT + W / 2 - 25 + i * 26, y + 5);
        else pile(c, amount, false, LEFT + (W - pile(null, amount, false, 0, 0, 7)) / 2, y + 38, 7);
        c.centered(text, LEFT, W, y + 45, INK);
    }

    private static void stepper(BookCanvas c, Stepper s) {
        if (s == null) return;
        c.text(s.label(), 226, 181, DIM);
        plain(c, 20, "-", 330, 175, s.minus());
        c.centered(s.value(), 352, 66, 181, INK);
        plain(c, 20, "+", 420, 175, s.plus());
        for (int i = 0; i < s.quick().size(); i++) button(c, 52, s.quick().get(i), 226 + i * 54, 206);
    }

    private static void button(BookCanvas c, int width, Button b, int x, int y) {
        if (b.main() && width >= 98 && b.act() != null) key(c, "btn_gold_" + width, width, b.label(), x, y, Skin.DARK, b.act());
        else plain(c, width, b.label(), x, y, b.act());
    }

    private static void plain(BookCanvas c, int width, String label, int x, int y, Consumer<Player> act) {
        key(c, (act == null ? "btn_off_" : "btn_") + width, width, label, x, y, act == null ? DIM : INK, act);
    }

    private static void key(BookCanvas c, String image, int width, String label, int x, int y, TextColor ink, Consumer<Player> act) {
        c.image("casino/" + image, x, y);
        c.centered(label, x, width, y + 6, ink);
        if (act != null) c.click(x, y, width, 20, act, null, true);
    }

    private static void chips(BookCanvas c, String chips) { c.right(chips, 416, 12, GOLD); }

    private static TextColor ink(Seat s) { return s.look() == Look.OUT ? DIM : INK; }

    private static void seat(BookCanvas c, Seat s, int width, int x, int y) {
        c.image("casino/seat_" + switch (s.look()) { case NORMAL -> ""; case OUT -> "off_"; case TURN -> "on_"; } + width, x, y);
        int head = switch (y) { case 32 -> s.chips().isEmpty() ? 45 : 36; default -> 117; };
        c.head(ObjectContents.playerHead().id(s.id()).hat(true).build(), x + 8, head);
    }

    private static void felt(BookCanvas c, int y, int h) {
        c.image("casino/felt_" + h + "_0", LEFT, y);
        c.image("casino/felt_" + h + "_1", LEFT + 213, y);
    }

    private static void cards(BookCanvas c, String size, int x, int y, int step, List<String> cards) {
        for (int i = 0; i < cards.size(); i++) card(c, cards.get(i), size, x + i * step, y);
    }

    private static void lit(BookCanvas c, int x, int y, int step, List<String> cards, Fx fx) {
        for (int i = 0; i < cards.size(); i++) card(c, cards.get(i), "l", x + i * step, fx.lit().contains(cards.get(i)) ? y - 7 : y);
    }

    /** 뒤집히는 중인 카드는 폭이 좁아 제자리 가운데에 놓는다. */
    private static void card(BookCanvas c, String card, String size, int x, int y) {
        c.image("casino/" + card + "_" + size, x + switch (card) { case "back_half" -> 9; case "edge" -> 15; default -> 0; }, y);
    }

    private static void word(BookCanvas c, Fx fx, int x, int y, int max) {
        if (fx.word().isEmpty()) return;
        c.big(fx.word(), x, y, max, fx.tone() == Tone.GOOD ? GOLD : INK);
        if (fx.spark() == 0) return;
        int far = Math.min(6, fx.spark());
        c.image("casino/spark", x + 58 + far * 4, y + 1 - far / 2);
        c.image("casino/spark_small", x + 4 - far, y - 6 - far);
        c.image("casino/spark_small", x + 54 + far * 3, y + 16 + far);
        c.image("casino/spark", x + 12 - far * 2, y + 14 + far);
    }

    /** 칩 셋이 줄지어 날아간다. 자리 {@code i} 는 {@code (LEFT + seatX + i * step, seatY)}. */
    private static void fly(BookCanvas c, Flight f, int tableX, int tableY, int seatX, int step, int seatY, int meX, int meY) {
        int[] from = new int[2], to = new int[2];
        for (int end = 0; end < 2; end++) {
            int who = end == 0 ? f.from() : f.to();
            int[] at = end == 0 ? from : to;
            at[0] = who == CasinoView.TABLE ? tableX : who == CasinoView.ME ? meX : LEFT + seatX + who * step;
            at[1] = who == CasinoView.TABLE ? tableY : who == CasinoView.ME ? meY : seatY;
        }
        for (int i = 2; i >= 0; i--) {
            double t = Math.clamp((f.percent() - i * 14) / 100.0, 0, 1);
            t = t * t * (3 - 2 * t);
            c.image("casino/chip", (int) Math.round(from[0] + (to[0] - from[0]) * t) - 8, (int) Math.round(from[1] + (to[1] - from[1]) * t) - 8 - i * 2);
        }
    }

    /** 게이지가 채워지는 칸 수. 같은 값이면 다시 그릴 필요가 없다. */
    public static int pixels(double time) { return time < 0 ? -1 : (int) Math.round(Math.min(1, time) * GAUGE); }

    private static void gauge(BookCanvas c, double time, int x, int y) {
        int left = pixels(time);
        if (left < 0) return;
        c.image("trade/gauge", x, y);
        int cursor = x + 1;
        for (int piece = 32; piece >= 1; piece /= 2) for (; left >= piece; left -= piece, cursor += piece) c.image("trade/fill_" + piece, cursor, y);
    }
}
